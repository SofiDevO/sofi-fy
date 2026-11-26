package com.sofi.music.feature.lyrics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.media.PlaybackController
import com.sofi.music.core.model.Lyrics
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.providers.LyricsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Lyrics state for the player (UC-07 / Fase 6).
 *
 * - Resolves the lyrics of the current [PlayableTrack] through the repository
 *   (in-memory cache + fetch-through to the active provider).
 * - Exposes the current line for a playback position, so the UI can highlight
 *   and auto-scroll without recomputing from a wall clock.
 */
@HiltViewModel
class LyricsViewModel @Inject constructor(
    private val controller: PlaybackController,
    private val lyricsRepository: LyricsRepository,
) : ViewModel() {

    val currentTrack: StateFlow<PlayableTrack?> = controller.nowPlaying
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val position: StateFlow<Long> = controller.position
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val lyrics: StateFlow<Lyrics?> = combine(
        currentTrack,
        lyricsRepository.cache,
    ) { track, cache ->
        track?.trackId?.let { cache[it] }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Reload lyrics whenever the active track changes (cache miss or new song).
        viewModelScope.launch {
            currentTrack.collect { track ->
                track?.let { loadLyrics(it.trackId, it.artist, it.title) }
            }
        }
    }

    /** Loads (or reloads from cache) the lyrics of the given track. */
    fun loadLyrics(trackId: String? = null, artist: String? = null, title: String? = null) {
        val track = currentTrack.value
        val id = trackId ?: track?.trackId ?: return
        viewModelScope.launch {
            // v1.1.3: artist/title feed the classic fallback for servers
            // without the `songLyrics` extension.
            lyricsRepository.getLyrics(
                songId = id,
                artist = artist ?: track?.artist,
                title = title ?: track?.title,
            )
        }
    }

    /**
     * 0-based index of the last line already started at [positionMs]; -1 when
     * the track has no synced lyrics (plain text only).
     */
    fun currentLineIndex(positionMs: Long, lyrics: Lyrics?): Int {
        val lines = lyrics?.syncedLines ?: return -1
        if (lines.isEmpty()) return -1
        var index = 0
        for (i in lines.indices) {
            if (lines[i].timestamp <= positionMs) index = i else break
        }
        return index
    }

    fun seekTo(positionMs: Long) = controller.seekTo(positionMs)
}
