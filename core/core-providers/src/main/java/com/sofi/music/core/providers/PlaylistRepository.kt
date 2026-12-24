package com.sofi.music.core.providers

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.sofi.music.core.common.Result
import com.sofi.music.core.database.dao.LibraryDao
import com.sofi.music.core.database.dao.PlaylistDao
import com.sofi.music.core.database.dao.DownloadedPlaylistDao
import com.sofi.music.core.database.entity.DownloadedPlaylistEntity
import com.sofi.music.core.database.entity.PlaylistEntity
import com.sofi.music.core.database.entity.PlaylistSongEntity
import com.sofi.music.core.database.entity.SongEntity
import com.sofi.music.core.database.entity.SyncQueueEntry
import com.sofi.music.core.database.mapper.remotePart
import com.sofi.music.core.database.mapper.toDomain
import com.sofi.music.core.database.mapper.toEntity
import com.sofi.music.core.model.MergeIdentity
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.ProviderIds
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.SyncState
import com.sofi.music.core.model.AudioFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cache-first, optimistic playlist repository.
 *
 * Every mutation writes Room first and returns immediately; the remote replay
 * is a durable `sync_queue` entry drained by [PlaylistSyncWorker]. Local-only
 * playlists never enter the queue. The UI only sees domain [Playlist] objects.
 */
@Singleton
class PlaylistRepository @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val dao: PlaylistDao,
    private val downloadedPlaylistDao: DownloadedPlaylistDao,
    private val libraryDao: LibraryDao,
    private val downloadRepository: DownloadRepository,
    private val providerManager: ProviderManager,
    private val offlineGate: OfflineGate,
    private val offlineMode: OfflineModeManager,
) {
    private val json = Json { ignoreUnknownKeys = true }

    // ---------- Reactive reads ----------

    /**
     * Offline a playlist is visible when at least one of its songs has
     * a completed copy (D4). [respectOffline] = false for management tools.
     */
    fun observePlaylists(respectOffline: Boolean = true): Flow<List<Playlist>> {
        val base = dao.observePlaylists().map { rows -> rows.map { it.toDomain() } }
        if (!respectOffline) return base
        return combine(
            base,
            dao.observeAllPlaylistSongIds(),
            offlineGate.snapshot,
        ) { playlists, rows, snap ->
            if (!snap.active) {
                playlists
            } else {
                val visible = rows.filter { it.songId in snap.songIds }
                    .map { it.playlistId }
                    .toSet()
                playlists.filter { it.id in visible }
            }
        }
    }

    /** Local playlist name search (playlists are local-first). */
    suspend fun searchPlaylists(query: String): List<Playlist> = withContext(Dispatchers.IO) {
        val results = dao.searchPlaylists(query).map { it.toDomain() }
        if (!offlineMode.isOfflineNow()) return@withContext results
        val offlineIds = offlineGate.snapshot.value.songIds
        results.filter { playlist ->
            dao.getPlaylistSongs(playlist.id).any { it.id in offlineIds }
        }
    }

    /**
     * Songs are read through the explicit position-ordered JOIN. Offline only
     * the downloaded songs are returned; header counts stay as server totals.
     */
    fun observePlaylist(
        playlistId: String,
        respectOffline: Boolean = true,
    ): Flow<Playlist?> {
        val base = combine(
            dao.observePlaylist(playlistId),
            dao.observePlaylistSongs(playlistId),
        ) { entity, songs ->
            entity?.toDomain(songs.map { it.toDomain() })
        }
        if (!respectOffline) return base
        return combine(base, offlineGate.snapshot) { playlist, snap ->
            if (playlist == null || !snap.active) {
                playlist
            } else {
                playlist.copy(songs = playlist.songs.filter { it.id in snap.songIds })
            }
        }
    }

    /** Playlist ids that currently contain repeated songs (by visual merge identity). */
    val playlistsWithDuplicates: Flow<Set<String>> = combine(
        dao.observeAllPlaylistSongIds(),
        libraryDao.observeSongs(null),
    ) { rows, songs ->
        val identityById = songs.associate { it.id to it.canonicalKey() }
        rows.groupingBy { row -> row.playlistId to (identityById[row.songId] ?: row.songId) }
            .eachCount()
            .filter { it.value > 1 }
            .keys
            .map { it.first }
            .toSet()
    }

    val pendingSyncCount: Flow<Int> = dao.observePendingCount()
    val failedSyncCount: Flow<Int> = dao.observeFailedCount()

    /** Playlists configured to automatically download future additions. */
    fun observeDownloadedPlaylistIds(): Flow<Set<String>> =
        downloadedPlaylistDao.observePlaylistIds().map { it.toSet() }

    suspend fun isDownloadTracked(playlistId: String): Boolean =
        downloadedPlaylistDao.get(playlistId) != null

    suspend fun trackDownloadedPlaylist(playlistId: String, format: AudioFormat) {
        downloadedPlaylistDao.upsert(
            DownloadedPlaylistEntity(
                playlistId = playlistId,
                format = format.name,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun untrackDownloadedPlaylist(playlistId: String) {
        downloadedPlaylistDao.delete(playlistId)
    }

    // ---------- Remote refresh ----------

    /**
     * Pulls server playlists into Room. Playlists with local pending edits are
     * skipped so a background refresh can never overwrite optimistic state.
     */
    suspend fun refreshPlaylists(): Result<Int> = withContext(Dispatchers.IO) {
        if (offlineMode.isOfflineNow()) {
            return@withContext Result.Error(OfflineException("Sin conexión: no se pueden actualizar las playlists"))
        }
        var imported = 0
        var firstError: Result.Error? = null
        val servers = providerManager.providers.value
            .filter { it.provider.isActive && it.provider.type != ProviderType.LOCAL }

        for (registered in servers) {
            when (val remote = registered.instance.getPlaylists()) {
                is Result.Error -> {
                    // Keep refreshing the remaining servers; report the first error.
                    if (firstError == null) firstError = remote
                }
                is Result.Success -> {
                    val remoteParts = mutableSetOf<String>()
                    for (playlist in remote.data) {
                        val remotePart = playlist.id.remotePart()
                        remoteParts += remotePart

                        // Match by remote id first: an offline-created playlist
                        // keeps its LOCAL_ primary key after the create syncs.
                        val existing = dao.getPlaylistByRemoteId(registered.provider.id, remotePart)
                            ?: dao.getPlaylist(playlist.id)
                        if (existing != null && existing.syncState != SyncState.SYNCED.name) continue

                        val localId = existing?.id ?: playlist.id
                        // null = the song fetch failed; keep local crossings intact
                        // instead of wiping them with a false empty list.
                        val songs: List<com.sofi.music.core.model.Song>? = when (
                            val r = registered.instance.getPlaylistSongs(playlist.id)
                        ) {
                            is Result.Success -> r.data
                            else -> null
                        }
                        val now = System.currentTimeMillis()
                        songs?.forEach { song ->
                            if (libraryDao.getSong(song.id) == null) {
                                libraryDao.upsertSongs(listOf(song.toEntity(song.id.remotePart())))
                            }
                        }
                        // Songs from other providers (local files, another server)
                        // can never travel to this server. Keep them in the local
                        // mirror so the playlist the user built stays intact.
                        val previous = if (songs != null) dao.getPlaylistSongs(localId) else emptyList()
                        val remoteIds = songs?.map { it.id }?.toSet().orEmpty()
                        // One batched lookup instead of a query per crossing.
                        val previousById = libraryDao
                            .getSongsByIds(previous.map { it.id })
                            .associateBy { it.id }
                        val foreign = previous.filter { crossing ->
                            crossing.id !in remoteIds &&
                                previousById[crossing.id]?.providerId
                                    ?.let { it != registered.provider.id } == true
                        }
                        val foreignDuration = foreign.sumOf {
                            previousById[it.id]?.duration ?: 0L
                        }
                        val mirroredIds = if (songs != null) {
                            mergeMirror(
                                remote = songs.map { it.id },
                                foreign = foreign.map { it.id },
                                previous = previous.map { it.id },
                            )
                        } else {
                            emptyList()
                        }
                        val mirroredDuration = (songs?.sumOf { it.duration } ?: 0L) + foreignDuration
                        dao.upsertPlaylist(
                            PlaylistEntity(
                                id = localId,
                                providerId = registered.provider.id,
                                remoteId = remotePart,
                                name = playlist.name,
                                description = playlist.description,
                                songCount = if (songs != null) mirroredIds.size else existing?.songCount ?: 0,
                                duration = if (songs != null) mirroredDuration else existing?.duration ?: 0L,
                                coverArtUrl = playlist.coverArtUrl,
                                isLocalOnly = false,
                                syncState = SyncState.SYNCED.name,
                                createdAt = existing?.createdAt ?: now,
                                updatedAt = now,
                            ),
                        )
                        if (songs != null) {
                            val previousSongIds = previous.map { it.id }.toSet()
                            dao.replaceCrossings(
                                localId,
                                mirroredIds.mapIndexed { index, songId ->
                                    PlaylistSongEntity(localId, songId, index, now + index)
                                },
                            )
                            dao.updateStats(localId, mirroredIds.size, mirroredDuration, now)
                            enqueueNewDownloadedPlaylistSongs(
                                localId,
                                songs.filterNot { it.id in previousSongIds },
                            )
                        }
                        imported++
                    }

                    // Reconcile deletions only on a trustworthy (non-empty)
                    // response, so a partial/transient empty list cannot wipe
                    // the whole local playlist table.
                    if (remote.data.isNotEmpty()) {
                        dao.getServerPlaylistsByProvider(registered.provider.id)
                            .filter { it.syncState == SyncState.SYNCED.name }
                            .filter { it.remoteId != null && it.remoteId !in remoteParts }
                            // Never delete the local mirror just because the
                            // server stopped listing it: a loss on the server
                            // used to propagate to the app (and its songs were
                            // lost with it). Keep it flagged so it can be
                            // re-uploaded from the Playlists page.
                            .forEach {
                                dao.setSyncState(it.id, SyncState.SYNC_FAILED.name)
                            }
                    }
                }
                else -> Unit
            }
        }
        firstError ?: Result.Success(imported)
    }

    /**
     * Drops everything tied to a removed server: its mirrored playlists, their
     * crossings, queued sync operations and download tracking. Local-only
     * playlists are untouched (`isLocalOnly = 0` filter in the DAO).
     */
    suspend fun removeForProvider(providerId: String) = withContext(Dispatchers.IO) {
        val removed = dao.getServerPlaylistsByProvider(providerId)
        if (removed.isEmpty()) return@withContext
        val removedIds = removed.map { it.id }.toSet()
        // sync_queue has no playlist column: the payload embeds the local id.
        dao.getAllPending()
            .filter { entry -> removedIds.any { it in entry.payload } }
            .forEach { dao.deleteEntry(it.id) }
        removed.forEach { playlist ->
            downloadedPlaylistDao.delete(playlist.id)
            dao.deletePlaylistCascade(playlist.id)
        }
    }

    // ---------- Optimistic mutations ----------

    /**
     * Creates a playlist on [providerId] (a connected server), or local-only
     * when it is null and no server exists / it points at the Local provider.
     */
    suspend fun createPlaylist(
        name: String,
        localOnly: Boolean = false,
        providerId: String? = null,
    ): Playlist =
        withContext(Dispatchers.IO) {
            val explicit = providerId
                ?.let { id -> providerManager.providers.value.firstOrNull { it.provider.id == id } }
            val server = when {
                // A valid server id wins.
                explicit != null && explicit.provider.type != ProviderType.LOCAL -> explicit
                // The local library (or "Solo local") means a local-only playlist.
                explicit != null -> null
                // No choice: keep the previous default (first active server).
                else -> providerManager.providers.value.firstOrNull {
                    it.provider.isActive && it.provider.type != ProviderType.LOCAL
                }
            }
            val onlyLocal = localOnly || server == null
            val id = ProviderIds.of(ProviderType.LOCAL, UUID.randomUUID().toString())
            val now = System.currentTimeMillis()
            val entity = PlaylistEntity(
                id = id,
                providerId = if (onlyLocal) null else server.provider.id,
                remoteId = null,
                name = name,
                description = null,
                songCount = 0,
                duration = 0L,
                coverArtUrl = null,
                isLocalOnly = onlyLocal,
                syncState = if (onlyLocal) SyncState.LOCAL_ONLY.name else SyncState.PENDING_SYNC.name,
                createdAt = now,
                updatedAt = now,
            )
            dao.upsertPlaylist(entity)
            if (!onlyLocal) {
                enqueue(
                    PlaylistSyncOps.CREATE,
                    PlaylistSyncPayload.Create(id, server.provider.id, name, null),
                    PlaylistSyncOps.CREATE_PRIORITY,
                )
                scheduleSync()
            }
            entity.toDomain()
        }

    suspend fun updateMetadata(id: String, name: String? = null, description: String? = null) =
        withContext(Dispatchers.IO) {
            val entity = dao.getPlaylist(id) ?: return@withContext
            val nextName = name ?: entity.name
            val nextDescription = description ?: entity.description
            if (nextName == entity.name && nextDescription == entity.description) return@withContext

            dao.updateMetadata(id, nextName, nextDescription, System.currentTimeMillis())
            if (!entity.isLocalOnly) {
                dao.setSyncState(id, SyncState.PENDING_SYNC.name)
                enqueue(
                    PlaylistSyncOps.METADATA,
                    PlaylistSyncPayload.Metadata(id, entity.providerId, name, description),
                    PlaylistSyncOps.METADATA_PRIORITY,
                )
                scheduleSync()
            }
        }

    /**
     * Adds songs to a playlist. Each merged song is retargeted to the copy
     * owned by the playlist's server; songs that server doesn't have (local or
     * another provider) stay in the local mirror and are skipped on sync.
     * Songs already present (by visual merge identity) are ignored silently.
     */
    suspend fun addSongs(playlistId: String, songIds: List<String>) = withContext(Dispatchers.IO) {
        if (songIds.isEmpty()) return@withContext
        val providerId = dao.getPlaylist(playlistId)?.providerId
        val current = dao.getPlaylistSongs(playlistId)
        val seen = current.map { it.canonicalKey() }.toMutableSet()
        val additions = songIds
            .map { resolveCopyForProvider(it, providerId) }
            .mapNotNull { libraryDao.getSong(it) }
            .filter { seen.add(it.canonicalKey()) }
            .map { it.id }
        // Nothing new: no rewrite, no sync, no feedback.
        if (additions.isEmpty()) return@withContext
        rewriteSongs(playlistId, current.map { it.id } + additions)
    }

    /** Removes repeated songs from an old playlist, keeping first occurrence order. */
    suspend fun removeDuplicateSongs(playlistId: String): Int = withContext(Dispatchers.IO) {
        val current = dao.getPlaylistSongs(playlistId)
        val unique = current.distinctBy { it.canonicalKey() }
        val removed = current.size - unique.size
        if (removed > 0) rewriteSongs(playlistId, unique.map { it.id })
        removed
    }

    /** Merge key when available, otherwise the song's own id. */
    private fun SongEntity.canonicalKey(): String = mergeKey.ifBlank { id }

    /**
     * Creates a playlist on the server that owns [songId] (the user's visual
     * song) and adds it. Local-only songs create a local playlist.
     */
    suspend fun createPlaylistWithSong(name: String, songId: String): Playlist =
        withContext(Dispatchers.IO) {
            val ownerId = libraryDao.getSong(songId)?.providerId
            val playlist = createPlaylist(name, providerId = ownerId)
            addSongs(playlist.id, listOf(songId))
            playlist
        }

    /** Same rule for an album: the playlist is created where the album lives. */
    suspend fun createPlaylistWithAlbum(name: String, albumId: String): Playlist =
        withContext(Dispatchers.IO) {
            val ownerId = libraryDao.getAlbum(albumId)?.providerId
            val playlist = createPlaylist(name, providerId = ownerId)
            val tracks = libraryDao.getSongsOfAlbum(albumId).map { it.id }
            if (tracks.isNotEmpty()) addSongs(playlist.id, tracks)
            playlist
        }

    /**
     * The copy of [songId] that belongs to [providerId], or the same id when
     * that server doesn't own any copy (mirror keeps it local-only).
     */
    private suspend fun resolveCopyForProvider(songId: String, providerId: String?): String {
        if (providerId == null) return songId
        val entity = libraryDao.getSong(songId) ?: return songId
        val copies = libraryDao.getSongCopies(entity.mergeKey.ifBlank { entity.id })
            .filter { MergeIdentity.durationCompatible(it.duration, entity.duration) }
        return copies.firstOrNull { it.providerId == providerId }?.id ?: songId
    }

    suspend fun removeSongs(playlistId: String, songIds: Set<String>) = withContext(Dispatchers.IO) {
        val current = dao.getPlaylistSongs(playlistId).map { it.id }
        rewriteSongs(playlistId, current.filterNot { it in songIds })
    }

    suspend fun reorder(playlistId: String, orderedSongIds: List<String>) = withContext(Dispatchers.IO) {
        rewriteSongs(playlistId, orderedSongIds)
    }

    suspend fun deletePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        val entity = dao.getPlaylist(playlistId) ?: return@withContext
        if (!entity.isLocalOnly) {
            // Never synced: cancel the queued CREATE instead of sending a delete
            // with a null id, which would leave an orphan playlist on the server.
            val cancelledCreate = entity.remoteId == null && cancelQueuedCreate(playlistId)
            if (!cancelledCreate) {
                enqueue(
                    PlaylistSyncOps.DELETE,
                    PlaylistSyncPayload.Delete(playlistId, entity.providerId, entity.remoteId),
                    PlaylistSyncOps.DELETE_PRIORITY,
                )
                scheduleSync()
            }
        }
        dao.deletePlaylistCascade(playlistId)
        downloadedPlaylistDao.delete(playlistId)
    }

    /** Manual retry from the sync indicator: re-arms the queue and runs it now. */
    suspend fun retryFailed() = withContext(Dispatchers.IO) {
        dao.getAllPending().forEach { dao.retryEntry(it.id) }
        // Drop the backed-off chain so the retry runs now instead of hours later.
        WorkManager.getInstance(appContext).cancelUniqueWork(PlaylistSyncWorker.UNIQUE_NAME)
        scheduleSync()
    }

    /**
     * Re-creates on the server a playlist whose remote copy disappeared
     * (deleted from another client). Queues the CREATE and, right after, the
     * song push: the REPLACE resolves the fresh remote id when it runs.
     */
    suspend fun resubmit(playlistId: String) = withContext(Dispatchers.IO) {
        val entity = dao.getPlaylist(playlistId) ?: return@withContext
        if (entity.isLocalOnly) return@withContext
        val providerId = entity.providerId ?: return@withContext
        dao.resetForReupload(playlistId)
        enqueue(
            PlaylistSyncOps.CREATE,
            PlaylistSyncPayload.Create(playlistId, providerId, entity.name, entity.description),
            PlaylistSyncOps.CREATE_PRIORITY,
        )
        val songIds = dao.getPlaylistSongs(playlistId).map { it.id }
        if (songIds.isNotEmpty()) {
            enqueue(
                PlaylistSyncOps.REPLACE_SONGS,
                PlaylistSyncPayload.ReplaceSongs(playlistId, providerId, songIds),
                PlaylistSyncOps.SONGS_PRIORITY,
            )
        }
        WorkManager.getInstance(appContext).cancelUniqueWork(PlaylistSyncWorker.UNIQUE_NAME)
        scheduleSync()
    }

    // ---------- Internals ----------

    private suspend fun rewriteSongs(playlistId: String, desiredIds: List<String>) {
        val entity = dao.getPlaylist(playlistId) ?: return
        val previousSongIds = dao.getPlaylistSongs(playlistId).map { it.id }.toSet()
        val resolved = desiredIds.mapNotNull { libraryDao.getSong(it) }.distinctBy { it.canonicalKey() }
        val now = System.currentTimeMillis()
        dao.replaceCrossings(
            playlistId,
            resolved.mapIndexed { index, song ->
                PlaylistSongEntity(playlistId, song.id, index, now + index)
            },
        )
        dao.updateStats(playlistId, resolved.size, resolved.sumOf { it.duration }, now)
        enqueueNewDownloadedPlaylistSongs(
            playlistId,
            resolved.filterNot { it.id in previousSongIds }.map { it.toDomain() },
        )
        if (!entity.isLocalOnly) {
            dao.setSyncState(playlistId, SyncState.PENDING_SYNC.name)
            enqueue(
                PlaylistSyncOps.REPLACE_SONGS,
                PlaylistSyncPayload.ReplaceSongs(playlistId, entity.providerId, resolved.map { it.id }),
                PlaylistSyncOps.SONGS_PRIORITY,
            )
            scheduleSync()
        }
    }

    private suspend fun enqueueNewDownloadedPlaylistSongs(
        playlistId: String,
        songs: List<com.sofi.music.core.model.Song>,
    ) {
        if (songs.isEmpty()) return
        val tracked = downloadedPlaylistDao.get(playlistId) ?: return
        val format = runCatching { AudioFormat.valueOf(tracked.format) }
            .getOrDefault(AudioFormat.OPUS)
        downloadRepository.enqueuePermanent(songs, format)
    }

    /**
     * Removes queued CREATE entries for a playlist that is being deleted before
     * it ever reached the server.
     *
     * @return true when at least one pending CREATE was cancelled.
     */
    private suspend fun cancelQueuedCreate(localPlaylistId: String): Boolean {
        var removed = false
        dao.getAllPending()
            .filter { it.operation == PlaylistSyncOps.CREATE }
            .forEach { entry ->
                val queued = runCatching {
                    json.decodeFromString<PlaylistSyncPayload>(entry.payload)
                }.getOrNull()
                if (queued?.localPlaylistId == localPlaylistId) {
                    dao.deleteEntry(entry.id)
                    removed = true
                }
            }
        return removed
    }

    private suspend fun enqueue(operation: String, payload: PlaylistSyncPayload, priority: Int) {
        dao.enqueue(
            SyncQueueEntry(
                operation = operation,
                payload = json.encodeToString(payload),
                priority = priority,
            ),
        )
    }

    /**
     * Server order first, then foreign (local / other-server) songs back at
     * their old index: a remote refresh must never make them disappear from
     * the local mirror.
     */
    private fun mergeMirror(
        remote: List<String>,
        foreign: List<String>,
        previous: List<String>,
    ): List<String> {
        val merged = remote.toMutableList()
        foreign.forEach { songId ->
            val oldIndex = previous.indexOf(songId).coerceAtLeast(0)
            merged.add(oldIndex.coerceIn(0, merged.size), songId)
        }
        return merged.distinct()
    }

    private fun scheduleSync() {
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            PlaylistSyncWorker.UNIQUE_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<PlaylistSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, java.util.concurrent.TimeUnit.SECONDS)
                .build(),
        )
    }
}
