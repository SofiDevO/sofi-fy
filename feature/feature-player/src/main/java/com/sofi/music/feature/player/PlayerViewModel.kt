package com.sofi.music.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.ui.graphics.toArgb
import com.sofi.music.core.media.PlaybackController
import com.sofi.music.core.media.RepeatModeUi
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.ui.color.ArtworkColorExtractor
import com.sofi.music.core.ui.color.DynamicAccentState
import com.sofi.music.provider.api.AudioMetadata
import com.sofi.music.provider.api.RadioSeed
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Full-screen player state. Commands are thin delegations to the single
 * playback entry point port; nothing here touches ExoPlayer directly.
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val controller: PlaybackController,
    private val libraryRepository: com.sofi.music.core.providers.LibraryRepository,
    private val playlistRepository: com.sofi.music.core.providers.PlaylistRepository,
    private val downloads: com.sofi.music.core.providers.DownloadRepository,
    private val extractor: ArtworkColorExtractor,
    private val accentState: DynamicAccentState,
) : ViewModel() {

    val nowPlaying: StateFlow<PlayableTrack?> = controller.nowPlaying
    val downloadInfos = downloads.downloadInfos
    val isPlaying: StateFlow<Boolean> = controller.isPlaying
    val position: StateFlow<Long> = controller.position
    val duration: StateFlow<Long> = controller.duration
    val queue: StateFlow<List<PlayableTrack>> = controller.queue
    val currentIndex: StateFlow<Int> = controller.currentIndex
    val shuffleEnabled: StateFlow<Boolean> = controller.shuffleEnabled
    val repeatMode: StateFlow<RepeatModeUi> = controller.repeatMode

    init {
        // Symfonium-style: the ACTIVE track's artwork drives the global accent.
        // Only re-extract when the artwork actually changes.
        viewModelScope.launch {
            var lastCover: String? = null
            controller.nowPlaying.collect { track ->
                val url = track?.coverArtUrl
                if (url != lastCover) {
                    lastCover = url
                    val color = extractor.extract(url)
                    // Store it as the playback accent so it survives
                    // screen changes (reset falls back to it).
                    accentState.setPlaybackAccent(color)
                    // The media notification uses the same accent.
                    controller.setAccentArgb(color.toArgb())
                }
            }
        }
    }

    override fun onCleared() {
        accentState.reset()
        super.onCleared()
    }

    fun togglePlayPause() = controller.togglePlayPause()
    fun next() = controller.seekToNext()
    fun previous() = controller.seekToPrevious()
    // Swipe gestures use these — always change track, never restart.
    fun nextTrack() = controller.nextTrack()
    fun previousTrack() = controller.previousTrack()
    // Preview of the real neighbor (shuffle/repeat aware) for the carousel.
    fun peekNextTrack() = controller.peekNextTrack()
    fun peekPreviousTrack() = controller.peekPreviousTrack()
    fun seekTo(positionMs: Long) = controller.seekTo(positionMs)
    fun toggleShuffle() = controller.setShuffleEnabled(!shuffleEnabled.value)
    fun cycleRepeat() = controller.cycleRepeatMode()
    fun playQueueIndex(index: Int) =
        controller.loadMedia(queue.value, index, com.sofi.music.core.model.PlaybackSource.QUEUE_TAP)
    fun removeFromQueue(index: Int) = controller.removeAt(index)

    // ---------- playlists from the NowPlaying action sheet ----------

    val playlists: StateFlow<List<com.sofi.music.core.model.Playlist>> =
        playlistRepository.observePlaylists(respectOffline = false)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addToPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch { playlistRepository.addSongs(playlistId, listOf(trackId)) }
    }

    /** Create a new playlist and add the current track in one step. */
    fun createPlaylistWithSong(name: String, trackId: String) {
        viewModelScope.launch {
            playlistRepository.createPlaylistWithSong(name, trackId)
        }
    }

    /** Optimistic favorite against the Room cache + provider sync. */
    suspend fun isFavorite(trackId: String): Boolean =
        libraryRepository.getSong(trackId)?.isFavorite == true

    fun observeFavorite(trackId: String?): Flow<Boolean> =
        trackId?.let { libraryRepository.observeSong(it).map { song -> song?.isFavorite == true } }
            ?: flowOf(false)

    /** Radio seeded by the given track. True = queue replaced. */
    suspend fun startRadio(trackId: String): Boolean {
        val song = libraryRepository.getSong(trackId) ?: return false
        return libraryRepository.startRadio(RadioSeed.Song(trackId, song.artist)) >= 0
    }

    fun toggleFavorite(trackId: String, favorite: Boolean) {
        viewModelScope.launch {
            libraryRepository.toggleFavorite(trackId, favorite)
        }
    }

    suspend fun rating(trackId: String): Int? = libraryRepository.getSong(trackId)?.rating

    fun setRating(trackId: String, rating: Int?) {
        viewModelScope.launch { libraryRepository.setRating(trackId, rating) }
    }

    // ---------- ficha técnica ----------

    private val _audioMetadata = MutableStateFlow<AudioMetadata?>(null)
    val audioMetadata: StateFlow<AudioMetadata?> = _audioMetadata.asStateFlow()

    /** Fetched on demand; never persisted, so server edits show immediately. */
    fun loadAudioMetadata(songId: String) {
        _audioMetadata.value = null
        viewModelScope.launch { _audioMetadata.value = libraryRepository.getAudioMetadata(songId) }
    }
}
