package com.sofi.music.feature.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.model.PlaybackSource
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.toPlayable
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.providers.PlaylistRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * P0-21 fix: dedicated genre page (`/genre/{name}`) that lists the songs
 * belonging to that genre — the mobile equivalent of a web `/generos/rock`.
 */
@HiltViewModel
class GenreDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: LibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val controller: com.sofi.music.core.media.PlaybackController,
) : ViewModel() {

    /** Decoded genre name from the route, e.g. "Rock". */
    val genreName: String = savedStateHandle["genreName"] ?: ""

    val songs: StateFlow<List<Song>> = repository
        .observeSongs(genre = genreName)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<com.sofi.music.core.model.Playlist>> =
        playlistRepository.observePlaylists(respectOffline = false)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** P0-31: current track from the player, used for the active-row indicator. */
    val nowPlaying: StateFlow<com.sofi.music.core.model.PlayableTrack?> = controller.nowPlaying

    /** Play the genre list from the tapped index (queue = whole genre). */
    fun playAt(index: Int) {
        val list = songs.value
        if (list.isEmpty()) return
        controller.loadMedia(
            tracks = list.map { it.toPlayable() },
            startIndex = index.coerceIn(0, list.lastIndex),
            source = PlaybackSource.GENRE,
        )
    }

    fun addToQueue(song: Song) = controller.addToQueue(listOf(song.toPlayable()))

    /**
     * P1-17: radio seeded by this genre (song menus use the song seed).
     * Returns false when nothing found (queue untouched).
     */
    suspend fun startGenreRadio(): Boolean =
        repository.startRadio(
            com.sofi.music.provider.api.RadioSeed.Genre(genreName),
        ) >= 0

    suspend fun startSongRadio(song: Song): Boolean =
        repository.startRadio(
            com.sofi.music.provider.api.RadioSeed.Song(song.id, song.artist),
        ) >= 0

    fun toggleFavorite(song: Song) {
        viewModelScope.launch { repository.toggleFavorite(song.id, !song.isFavorite) }
    }

    fun addToPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch { playlistRepository.addSongs(playlistId, listOf(trackId)) }
    }

    fun createPlaylistWithSong(name: String, trackId: String) {
        viewModelScope.launch {
            val playlist = playlistRepository.createPlaylist(name)
            playlistRepository.addSongs(playlist.id, listOf(trackId))
        }
    }
}
