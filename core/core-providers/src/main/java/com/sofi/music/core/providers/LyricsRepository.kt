package com.sofi.music.core.providers

import com.sofi.music.core.common.Result
import com.sofi.music.core.database.dao.LyricsDao
import com.sofi.music.core.database.entity.LyricsCacheEntity
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.model.LyricLine
import com.sofi.music.core.model.Lyrics
import com.sofi.music.core.model.LyricsSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lyrics repository — three-tier cache:
 * 1. in-process map (instant, for the current session),
 * 2. Room `lyrics_cache` (survives cold starts, 7-day TTL, max 500 songs),
 * 3. fetch-through to the registered providers.
 *
 * Prefetching the active track happens in [LyricsPrefetcher], so the lyrics
 * sheet usually reads from tier 1/2 instead of waiting for the network.
 */
@Singleton
class LyricsRepository @Inject constructor(
    private val providerManager: ProviderManager,
    private val offlineMode: OfflineModeManager,
    private val lyricsDao: LyricsDao,
    private val settings: SettingsStore,
    private val lrclib: LrclibClient,
) {
    companion object {
        private const val TTL_MS = 7L * 24 * 60 * 60 * 1000
        private const val MAX_ENTRIES = 500
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val cacheMap = ConcurrentHashMap<String, Lyrics>()
    /** One network fetch per song at a time (prefetch + UI can race). */
    private val inflight = ConcurrentHashMap<String, CompletableDeferred<Result<Lyrics>>>()
    private val cacheState = MutableStateFlow<Map<String, Lyrics>>(emptyMap())
    val cache: StateFlow<Map<String, Lyrics>> = cacheState.asStateFlow()

    suspend fun getLyrics(
        songId: String,
        artist: String? = null,
        title: String? = null,
    ): Result<Lyrics> {
        cacheMap[songId]?.let { return Result.Success(it) }

        // Tier 2: disk. Stale rows are dropped so a removed/updated lyric is
        // refetched instead of being shown forever.
        val disk = runCatching { lyricsDao.get(songId) }.getOrNull()
        if (disk != null) {
            if (System.currentTimeMillis() - disk.cachedAt < TTL_MS) {
                val parsed = runCatching { disk.toLyrics() }.getOrNull()
                if (parsed != null) {
                    rememberInMemory(songId, parsed)
                    return Result.Success(parsed)
                }
            }
            runCatching { lyricsDao.delete(songId) }
        }

        // Cached lyrics work offline; uncached ones fail fast.
        if (offlineMode.isOfflineNow()) {
            return Result.Error(java.io.IOException("Sin conexión"))
        }

        val pending = CompletableDeferred<Result<Lyrics>>()
        val existing = inflight.putIfAbsent(songId, pending)
        if (existing != null) return existing.await()

        val result = try {
            fetchFromProviders(songId, artist, title)
        } catch (t: Throwable) {
            Result.Error(t)
        }
        pending.complete(result)
        inflight.remove(songId, pending)
        return result
    }

    private suspend fun fetchFromProviders(
        songId: String,
        artist: String?,
        title: String?,
    ): Result<Lyrics> {
        val instances = providerManager.allInstances()
        val errors = mutableListOf<Throwable>()
        for (instance in instances) {
            when (val result = instance.getLyrics(songId)) {
                is Result.Success -> return remember(songId, result.data)
                is Result.Error -> errors += result.exception
                is Result.Loading -> Unit
            }
        }
        // Classic artist/title fallback for servers without the
        // OpenSubsonic `songLyrics` extension (their by-id call errors out).
        if (!artist.isNullOrBlank() && !title.isNullOrBlank()) {
            for (instance in instances) {
                when (val result = instance.getLyricsByArtistTitle(artist, title)) {
                    is Result.Success -> return remember(songId, result.data)
                    is Result.Error -> errors += result.exception
                    is Result.Loading -> Unit
                }
            }

            // Option A: opt-in online lookup (LRCLIB) for local files and
            // servers without lyrics. Off by default (privacy).
            val onlineEnabled = runCatching {
                settings.observeOnlineLyricsEnabled().first()
            }.getOrDefault(false)
            if (onlineEnabled) {
                lrclib.find(artist, title)
                    ?.let { return remember(songId, it.copy(songId = songId)) }
            }
        }
        return Result.Error(
            errors.firstOrNull() ?: IllegalStateException("No lyrics provider available"),
        )
    }

    private suspend fun remember(songId: String, lyrics: Lyrics): Result<Lyrics> {
        rememberInMemory(songId, lyrics)
        runCatching {
            lyricsDao.upsert(
                LyricsCacheEntity(
                    songId = songId,
                    text = lyrics.text,
                    syncedLinesJson = lyrics.syncedLines?.let {
                        json.encodeToString<List<LyricLine>>(it)
                    },
                    source = lyrics.source.name,
                    cachedAt = System.currentTimeMillis(),
                ),
            )
            lyricsDao.prune(MAX_ENTRIES)
        }
        return Result.Success(lyrics)
    }

    private fun rememberInMemory(songId: String, lyrics: Lyrics) {
        cacheMap[songId] = lyrics
        cacheState.update { it + (songId to lyrics) }
    }

    private fun LyricsCacheEntity.toLyrics(): Lyrics = Lyrics(
        songId = songId,
        text = text,
        syncedLines = syncedLinesJson?.let { json.decodeFromString<List<LyricLine>>(it) },
        source = runCatching { LyricsSource.valueOf(source) }.getOrDefault(LyricsSource.SERVER),
    )

    suspend fun invalidate(songId: String) {
        cacheMap.remove(songId)
        cacheState.update { it - songId }
        runCatching { lyricsDao.delete(songId) }
    }

    /** Batch variant for server removal: one Room delete instead of N. */
    suspend fun invalidateAll(songIds: List<String>) {
        if (songIds.isEmpty()) return
        songIds.forEach { cacheMap.remove(it) }
        val removed = songIds.toSet()
        cacheState.update { it - removed }
        runCatching { lyricsDao.deleteAll(songIds) }
    }

    /** Drop every cached lyrics entry (memory + Room); next read refetches. */
    suspend fun invalidateAll() {
        cacheMap.clear()
        cacheState.update { emptyMap() }
        runCatching { lyricsDao.deleteAll() }
    }
}
