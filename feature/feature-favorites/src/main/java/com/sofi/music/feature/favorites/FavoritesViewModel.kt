package com.sofi.music.feature.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.media.PlaybackController
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.PlaybackSource
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.toPlayable
import com.sofi.music.core.providers.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val repository: LibraryRepository,
    private val controller: PlaybackController,
) : ViewModel() {

    val songs: StateFlow<List<Song>> = repository.observeFavoriteSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val albums: StateFlow<List<Album>> = repository.observeFavoriteAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artists: StateFlow<List<Artist>> = repository.observeFavoriteArtists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun playSongs(from: Int = 0) {
        val list = songs.value
        if (list.isEmpty()) return
        controller.loadMedia(
            list.map { it.toPlayable() },
            from.coerceIn(list.indices),
            PlaybackSource.SONG_CLICK,
        )
    }

    fun toggleSong(song: Song) = viewModelScope.launch {
        repository.toggleFavorite(song.id, false)
    }

    fun toggleAlbum(album: Album) = viewModelScope.launch {
        repository.toggleAlbumFavorite(album.id, false)
    }

    fun toggleArtist(artist: Artist) = viewModelScope.launch {
        repository.toggleArtistFavorite(artist.id, false)
    }
}
