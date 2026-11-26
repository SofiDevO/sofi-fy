package com.sofi.music.core.providers

import com.sofi.music.core.common.Result
import com.sofi.music.core.model.Lyrics
import com.sofi.music.provider.api.MusicProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lyrics repository (UC-07 / Fase 6). Lyrics have no Room entity by design
 * (documented decision: no migration for `LyricsEntity`), so caching is
 * in-process keyed by song id, with fetch-through to the registered providers.
 */
@Singleton
class LyricsRepository @Inject constructor(
    private val providerManager: ProviderManager,
) {
    private val cacheMap = ConcurrentHashMap<String, Lyrics>()
    private val cacheState = MutableStateFlow<Map<String, Lyrics>>(emptyMap())
    val cache: StateFlow<Map<String, Lyrics>> = cacheState.asStateFlow()

    /** Live lyrics for a song, derived from the cache state. */
    fun observeLyrics(songId: String): Flow<Lyrics?> = cacheState.map { it[songId] }

    suspend fun getLyrics(
        songId: String,
        artist: String? = null,
        title: String? = null,
    ): Result<Lyrics> {
        cacheMap[songId]?.let { return Result.Success(it) }
        val instances = providerManager.allInstances()
        val errors = mutableListOf<Throwable>()
        for (instance in instances) {
            when (val result = instance.getLyrics(songId)) {
                is Result.Success -> {
                    cacheMap[songId] = result.data
                    cacheState.update { it + (songId to result.data) }
                    return result
                }
                is Result.Error -> errors += result.exception
                is Result.Loading -> Unit
            }
        }
        // v1.1.3: classic artist/title fallback for servers without the
        // OpenSubsonic `songLyrics` extension (their by-id call errors out).
        if (!artist.isNullOrBlank() && !title.isNullOrBlank()) {
            for (instance in instances) {
                when (val result = instance.getLyricsByArtistTitle(artist, title)) {
                    is Result.Success -> {
                        cacheMap[songId] = result.data
                        cacheState.update { it + (songId to result.data) }
                        return result
                    }
                    is Result.Error -> errors += result.exception
                    is Result.Loading -> Unit
                }
            }
        }
        return Result.Error(
            errors.firstOrNull() ?: IllegalStateException("No lyrics provider available"),
        )
    }

    fun invalidate(songId: String) {
        cacheMap.remove(songId)
        cacheState.update { it - songId }
    }
}
