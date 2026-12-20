package com.sofi.music.core.providers

import com.sofi.music.core.model.Lyrics
import com.sofi.music.core.model.LyricsSource
import com.sofi.music.core.model.parseLrc
import com.sofi.music.core.network.HttpClientFactory
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/**
 * Option A: free lyrics lookup against LRCLIB when neither the providers nor
 * a local `.lrc` sidecar have anything. Only called when the user enabled it
 * in Settings (it sends artist/title to a public service).
 */
@Singleton
class LrclibClient @Inject constructor(
    httpClientFactory: HttpClientFactory,
) {
    private val client: HttpClient by lazy { httpClientFactory.create() }

    suspend fun find(artist: String, title: String): Lyrics? = withContext(Dispatchers.IO) {
        runCatching {
            val results = search(mapOf("artist_name" to artist, "track_name" to title))
                // Untagged local files may only have a usable title.
                .ifEmpty { search(mapOf("q" to "$artist $title")) }
            val best = results
                .filter { !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank() }
                .maxByOrNull { result ->
                    (if (result.artistName.equals(artist, ignoreCase = true)) 2 else 0) +
                        (if (result.trackName.equals(title, ignoreCase = true)) 1 else 0) +
                        (if (!result.syncedLyrics.isNullOrBlank()) 1 else 0)
                }
                ?: return@runCatching null
            val synced = best.syncedLyrics
                ?.takeIf { it.isNotBlank() }
                ?.let { parseLrc("", it, LyricsSource.EXTERNAL) }
            if (synced?.syncedLines != null) {
                synced
            } else {
                Lyrics(
                    songId = "",
                    text = best.plainLyrics?.takeIf { it.isNotBlank() }
                        ?: synced?.text.orEmpty(),
                    syncedLines = null,
                    source = LyricsSource.EXTERNAL,
                )
            }
        }.getOrNull()
    }

    private suspend fun search(params: Map<String, String>): List<LrclibResult> =
        client.get(ENDPOINT) {
            header("User-Agent", USER_AGENT)
            params.forEach { (key, value) -> parameter(key, value) }
        }.body()

    @Serializable
    private data class LrclibResult(
        val trackName: String? = null,
        val artistName: String? = null,
        val albumName: String? = null,
        val duration: Double? = null,
        val instrumental: Boolean = false,
        val plainLyrics: String? = null,
        val syncedLyrics: String? = null,
    )

    companion object {
        private const val ENDPOINT = "https://lrclib.net/api/search"
        private const val USER_AGENT =
            "sofi-fy/1.2 (Android; https://github.com/SofiDevO/sofi-fy)"
    }
}
