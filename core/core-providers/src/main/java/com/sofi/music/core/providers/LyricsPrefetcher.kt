package com.sofi.music.core.providers

import com.sofi.music.core.media.PlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * v1.1.4 — warms the lyrics cache for the song that is currently playing.
 *
 * Started once from [com.sofi.music.MusicApplication]; network/DB failures are
 * swallowed (the lyrics sheet retries on open). Debounce avoids a request per
 * song when the user skips quickly.
 */
@OptIn(kotlinx.coroutines.FlowPreview::class)
@Singleton
class LyricsPrefetcher @Inject constructor(
    private val controller: PlaybackController,
    private val lyricsRepository: LyricsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            controller.nowPlaying
                .distinctUntilChangedBy { it?.trackId }
                .filterNotNull()
                .debounce(400L)
                .collect { track ->
                    runCatching {
                        lyricsRepository.getLyrics(
                            songId = track.trackId,
                            artist = track.artist,
                            title = track.title,
                        )
                    }
                }
        }
    }
}
