package com.sofi.music.core.providers

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.sofi.music.core.database.dao.DownloadDao
import com.sofi.music.core.database.entity.DownloadEntity
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.model.AudioFormat
import com.sofi.music.core.model.DownloadDestination
import com.sofi.music.core.model.DownloadKind
import com.sofi.music.core.model.DownloadStatus
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import com.sofi.music.core.providers.DownloadWorker.Companion as W

/**
 * Download queue: rows in Room + unique WorkManager jobs per song.
 * Files live in app-private external storage (no permissions needed on API 29+).
 * REMOTE destination is rejected here until the v2 sink exists (single choke point).
 */
@Singleton
class DownloadRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadDao: DownloadDao,
    private val settingsStore: SettingsStore,
    private val offlineMode: OfflineModeManager,
) {
    private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }

    private val offlineDir: File
        get() = File(context.getExternalFilesDir(null), "offline").apply { mkdirs() }

    // ---------- Queue ----------

    /** Enqueue songs (skips already completed/queued). Returns count enqueued. */
    suspend fun enqueue(
        songs: List<Song>,
        format: AudioFormat,
        destination: DownloadDestination,
        kind: DownloadKind,
    ): Int {
        if (!destination.isSupported()) return 0 // REMOTE: v2 (12_REMOTE_DIRECTORY_ANALYSIS)
        var enqueued = 0
        for (song in songs) {
            if (song.providerId == ProviderType.LOCAL.name) continue // already on device
            val existing = downloadDao.byId(song.id)
            if (existing != null && (
                    existing.status == DownloadStatus.COMPLETED.name ||
                        existing.status == DownloadStatus.DOWNLOADING.name ||
                        existing.status == DownloadStatus.PENDING.name
                )
            ) {
                // A cached copy the user decided to keep becomes permanent in place.
                if (existing.status == DownloadStatus.COMPLETED.name &&
                    existing.kind == DownloadKind.CACHE.name && kind == DownloadKind.PERMANENT
                ) {
                    downloadDao.promoteToPermanent(existing.songId)
                    triggerCacheEviction()
                }
                continue
            }

            val file = File(offlineDir, fileName(song.id, format.extension))
            downloadDao.upsert(
                DownloadEntity(
                    songId = song.id,
                    songTitle = song.title,
                    artist = song.artist,
                    albumId = song.albumId,
                    albumName = song.album,
                    coverArtUrl = song.coverArtUrl,
                    format = format.name,
                    kind = kind.name,
                    localPath = "file://" + file.path,
                    fileSize = 0L,
                    expectedBytes = 0L,
                    duration = song.duration,
                    status = DownloadStatus.PENDING.name,
                    downloadDate = System.currentTimeMillis(),
                ),
            )
            schedule(song.id, format.name)
            enqueued++
        }
        return enqueued
    }

    /** Convenience for the manual flow: permanent, default destination. */
    suspend fun enqueuePermanent(songs: List<Song>, format: AudioFormat) =
        enqueue(songs, format, DownloadDestination.DEVICE, DownloadKind.PERMANENT)

    /**
     * Smart cache hook: after a track finishes playing, silently keep a
     * copy so the next listen works offline. No-ops when the cache is off
     * (limit 0), the track is local, already downloaded/cached, or the
     * song has no provider that can transcode.
     */
    suspend fun cacheAfterPlay(song: Song) {
        if (song.providerId == ProviderType.LOCAL.name) return
        if (cacheLimitBytes() <= 0L) return
        // No ghost PENDING rows while offline.
        if (offlineMode.isOfflineNow()) return
        val existing = downloadDao.byId(song.id)
        if (existing != null && existing.status in setOf(
                DownloadStatus.COMPLETED.name,
                DownloadStatus.PENDING.name,
                DownloadStatus.DOWNLOADING.name,
            )
        ) return
        enqueue(listOf(song), defaultFormat(), DownloadDestination.DEVICE, DownloadKind.CACHE)
    }

    fun observeDownloads(): Flow<List<com.sofi.music.core.model.DownloadItem>> =
        downloadDao.observeAll().map { list -> list.map { it.toDownloadItem() } }

    /**
     * Discreet prefetch for the overview: keeps a small, bounded set of likely
     * next tracks in the smart cache so playback starts instantly.
     *
     * Guards: Wi-Fi only (never spends mobile data), cache enabled, online,
     * non-local songs and no existing row (any status). The LRU cap still
     * applies to everything queued here.
     */
    suspend fun cacheAhead(songs: List<Song>, max: Int = 3): Int {
        if (max <= 0) return 0
        if (cacheLimitBytes() <= 0L) return 0
        if (offlineMode.isOfflineNow()) return 0
        if (!offlineMode.isOnWifiNow()) return 0
        val format = defaultFormat()
        var queued = 0
        for (song in songs) {
            if (queued >= max) break
            if (song.providerId == ProviderType.LOCAL.name) continue
            if (downloadDao.byId(song.id) != null) continue
            queued += enqueue(listOf(song), format, DownloadDestination.DEVICE, DownloadKind.CACHE)
        }
        return queued
    }

    // ---------- offline badges ----------

    private val statusScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Per-song download status for list/cover badges (only PERMANENT + COMPLETED). */
    val downloadStatuses: StateFlow<Map<String, DownloadStatus>> = observeDownloads()
        .map { items -> items.filter { it.kind == DownloadKind.PERMANENT && it.status == DownloadStatus.COMPLETED }.associate { it.songId to it.status } }
        .stateIn(statusScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Per-song download info including kind (for badge display: PERMANENT vs CACHE). */
    data class DownloadInfo(val status: DownloadStatus, val kind: DownloadKind)

    val downloadInfos: StateFlow<Map<String, DownloadInfo>> = observeDownloads()
        .map { items -> 
            items.filter { it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.PENDING }
                .associate { it.songId to DownloadInfo(it.status, it.kind) }
        }
        .stateIn(statusScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Albums with at least one PERMANENT completed offline copy (excludes CACHE). */
    val downloadedAlbumIds: StateFlow<Set<String>> = observeDownloads()
        .map { items -> items.filter { it.kind == DownloadKind.PERMANENT && it.status == DownloadStatus.COMPLETED }.mapNotNull { it.albumId }.toSet() }
        .stateIn(statusScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    // ---------- offline visibility (permanent + cache are playable) ----------

    /** Song IDs with any COMPLETED copy — used by the offline library filter. */
    val offlineSongIds: StateFlow<Set<String>> = downloadDao.observeCompletedSongIds()
        .map { it.toSet() }
        .stateIn(statusScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Album IDs with at least one COMPLETED copy (permanent or cache). */
    val offlineAlbumIds: StateFlow<Set<String>> = downloadDao.observeCompletedAlbumIds()
        .map { it.toSet() }
        .stateIn(statusScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private fun DownloadEntity.toDownloadItem() = com.sofi.music.core.model.DownloadItem(
        songId = songId,
        songTitle = songTitle,
        artist = artist,
        albumId = albumId,
        coverArtUrl = coverArtUrl,
        format = runCatching { AudioFormat.valueOf(format) }.getOrDefault(AudioFormat.OPUS),
        kind = runCatching { DownloadKind.valueOf(kind) }.getOrDefault(DownloadKind.PERMANENT),
        status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.PENDING),
        downloadedBytes = downloadedBytes,
        expectedBytes = expectedBytes,
        fileSize = fileSize,
        error = error,
    )

    suspend fun pause(songId: String) {
        workManager.cancelUniqueWork(W.UNIQUE_PREFIX + songId)
        downloadDao.setStatus(songId, DownloadStatus.PAUSED.name)
    }

    suspend fun resume(songId: String) {
        val entity = downloadDao.byId(songId) ?: return
        val format = runCatching { AudioFormat.valueOf(entity.format) }.getOrDefault(AudioFormat.OPUS)
        downloadDao.setStatus(songId, DownloadStatus.PENDING.name)
        schedule(songId, format.name)
    }

    suspend fun retry(songId: String) = resume(songId)

    suspend fun remove(songId: String) {
        workManager.cancelUniqueWork(W.UNIQUE_PREFIX + songId)
        deleteFileOf(songId)
        downloadDao.delete(songId)
    }

    suspend fun hasDownload(songId: String): Boolean {
        val entity = downloadDao.byId(songId) ?: return false
        return entity.kind == DownloadKind.PERMANENT.name &&
            entity.status in setOf(
                DownloadStatus.COMPLETED.name,
                DownloadStatus.PENDING.name,
                DownloadStatus.DOWNLOADING.name,
            )
    }

    suspend fun hasAllDownloads(songIds: List<String>): Boolean =
        songIds.isNotEmpty() && songIds.all { hasDownload(it) }

    suspend fun removeMany(songIds: Collection<String>): Int {
        var removed = 0
        songIds.distinct().forEach { songId ->
            val entity = downloadDao.byId(songId) ?: return@forEach
            if (entity.kind == DownloadKind.PERMANENT.name) {
                remove(songId)
                removed++
            }
        }
        return removed
    }

    private fun schedule(songId: String, format: String) {
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setInputData(workDataOf(W.KEY_SONG_ID to songId, W.KEY_FORMAT to format))
            .setBackoffCriteria(
                androidx.work.BackoffPolicy.EXPONENTIAL,
                15, TimeUnit.SECONDS,
            )
            .addTag(TAG_DOWNLOADS)
            .build()
        workManager.enqueueUniqueWork(
            W.UNIQUE_PREFIX + songId,
            // REPLACE so a retry actually re-runs a previously failed
            // download (KEEP left the old failed WorkRequest untouched).
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    // ---------- Local-first playback ----------

    /** Completed download file URI for [songId], or null. */
    suspend fun localFileUri(songId: String): String? {
        val entity = downloadDao.byId(songId) ?: return null
        if (entity.status != DownloadStatus.COMPLETED.name) return null
        val file = File(uriPath(entity.localPath))
        return if (file.exists()) entity.localPath else null
    }

    private fun uriPath(localPath: String): String =
        if (localPath.startsWith("file://")) java.net.URI(localPath).path ?: localPath.removePrefix("file://")
        else localPath

    private suspend fun deleteFileOf(songId: String) = withContext(Dispatchers.IO) {
        downloadDao.byId(songId)?.let { runCatching { File(uriPath(it.localPath)).delete() } }
    }

    // ---------- Stats, cache cap and LRU eviction ----------

    suspend fun usedBytes(): Long = downloadDao.totalBytes() ?: 0L
    suspend fun permanentBytes(): Long = downloadDao.totalBytesOf(DownloadKind.PERMANENT.name) ?: 0L
    suspend fun cacheBytes(): Long = downloadDao.totalBytesOf(DownloadKind.CACHE.name) ?: 0L

    /** Called from the playback stats path so cache LRU follows real listening. */
    suspend fun markPlayed(songId: String) {
        downloadDao.markPlayed(songId, System.currentTimeMillis())
    }

    /** Refresh lastPlayed only when a local copy actually exists (any kind). */
    suspend fun markPlayedIfCached(songId: String) {
        val existing = downloadDao.byId(songId) ?: return
        if (existing.status == DownloadStatus.COMPLETED.name) {
            downloadDao.markPlayed(songId, System.currentTimeMillis())
        }
    }

    fun observeDefaultFormat(): Flow<AudioFormat> =
        settingsStore.observeDefaultDownloadFormat().map { runCatching { AudioFormat.valueOf(it) }.getOrDefault(AudioFormat.OPUS) }

    suspend fun setDefaultFormat(format: AudioFormat) =
        settingsStore.setDefaultDownloadFormat(format.name)

    suspend fun defaultFormat(): AudioFormat = observeDefaultFormat().first()

    fun observeCacheLimitBytes(): Flow<Long> =
        settingsStore.observeCacheLimitMb().map { it * 1024L * 1024L }

    suspend fun cacheLimitBytes(): Long = settingsStore.observeCacheLimitMb().first() * 1024L * 1024L

    suspend fun setCacheLimitMb(mb: Int) {
        settingsStore.setCacheLimitMb(mb)
        // Shrinking the cap must take effect immediately.
        evictOverflow()
    }

    /**
     * LRU eviction of the smart cache: while CACHE bytes exceed the
     * reserved cap, drop the least-recently-used (by lastPlayed,
     * falling back to downloadDate). PERMANENT items are untouchable by
     * eviction — only manual deletion removes them.
     */
    suspend fun evictOverflow(): Int {
        val limit = cacheLimitBytes()
        if (limit <= 0L) return deleteAllOfKind(DownloadKind.CACHE) // cache off → purge

        var used = cacheBytes()
        if (used <= limit) return 0
        var evicted = 0
        for (entity in downloadDao.cacheLruOldestFirst()) {
            if (used <= limit) break
            runCatching { File(uriPath(entity.localPath)).delete() }
            used -= entity.fileSize
            downloadDao.delete(entity.songId)
            evicted++
        }
        return evicted
    }

    /** After a download completes or a CACHE item is promoted. */
    suspend fun triggerCacheEviction() {
        withContext(Dispatchers.IO) { evictOverflow() }
    }

    // ---------- Manual deletes (per item or bundle in Settings) ----------

    suspend fun deleteAllOfKind(kind: DownloadKind): Int {
        val items = downloadDao.byKind(kind.name)
        items.forEach { entity ->
            workManager.cancelUniqueWork(W.UNIQUE_PREFIX + entity.songId)
            runCatching { File(uriPath(entity.localPath)).delete() }
            runCatching { File(uriPath(entity.localPath) + ".part").delete() }
            downloadDao.delete(entity.songId)
        }
        return items.size
    }

    /**
     * Deletes every local copy (row, audio file, offline artwork and queued
     * work) of the given songs. Used when a server is removed: its downloads
     * must not survive the account.
     */
    suspend fun removeForSongs(songIds: List<String>) = withContext(Dispatchers.IO) {
        if (songIds.isEmpty()) return@withContext
        val removed = mutableListOf<String>()
        for (songId in songIds) {
            val entity = downloadDao.byId(songId) ?: continue
            workManager.cancelUniqueWork(W.UNIQUE_PREFIX + entity.songId)
            runCatching { File(uriPath(entity.localPath)).delete() }
            runCatching { File(uriPath(entity.localPath) + ".part").delete() }
            entity.coverArtUrl?.let { url ->
                runCatching { com.sofi.music.core.common.offlineArtFile(context, url)?.delete() }
            }
            removed += songId
        }
        // One Room transaction instead of one delete per song.
        if (removed.isNotEmpty()) downloadDao.deleteAll(removed)
    }

    /** "Keep forever": a completed CACHE row becomes PERMANENT in place. */
    suspend fun promoteCacheEntry(songId: String) {
        val entity = downloadDao.byId(songId) ?: return
        if (entity.kind == DownloadKind.CACHE.name) {
            downloadDao.promoteToPermanent(songId)
            evictOverflow()
        }
    }

    fun scheduleCacheMaintenance() {
        val request = PeriodicWorkRequestBuilder<CleanupWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(6, TimeUnit.HOURS)
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_CLEANUP,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    /**
     * One-shot backfill of offline cover art for downloads completed
     * before the local-first artwork feature. `KEEP` = runs at most once.
     */
    fun scheduleArtworkBackfill() {
        val request = OneTimeWorkRequestBuilder<ArtworkBackfillWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        workManager.enqueueUniqueWork(
            UNIQUE_ARTWORK_BACKFILL,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    companion object {
        const val TAG_DOWNLOADS = "sofi_downloads"
        const val UNIQUE_CLEANUP = "sofi_cache_maintenance"
        const val UNIQUE_ARTWORK_BACKFILL = "sofi_artwork_backfill"

        fun fileName(songId: String, extension: String): String =
            "${songId.replace('/', '_').replace("__", "_")}.${extension}"
    }
}
