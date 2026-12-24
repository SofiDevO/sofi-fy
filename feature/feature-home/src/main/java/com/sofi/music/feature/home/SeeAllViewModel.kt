package com.sofi.music.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.media.PlaybackController
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.sofi.music.core.model.PlaybackSource
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.toPlayable
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.providers.PlaylistRepository
import com.sofi.music.core.providers.RecommendationEngine
import com.sofi.music.core.providers.SmartPlaylistEngine
import com.sofi.music.core.model.SmartPlaylist
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Backs [SeeAllScreen]: exposes the *full* collection behind each Home section,
 * instead of the limited slices shown in the carousels/grids.
 */
@HiltViewModel
class SeeAllViewModel @Inject constructor(
    private val repository: LibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val controller: PlaybackController,
    private val recommendations: RecommendationEngine,
    private val smartEngine: SmartPlaylistEngine,
) : ViewModel() {

    /** Full lists (no limit); "see all" must show everything. */
    val favoriteAlbums = repository.observeFavoriteAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyAdded = repository.observeRecentlyAdded(limit = 200)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteArtists = repository.observeFavoriteArtists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val randomArtists = repository.observeArtists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val topSongs = repository.observeTopSongs(limit = 200)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** "Ver más" for the top-rated home section. */
    val topRatedSongs = repository.observeTopRatedSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteSongs = repository.observeFavoriteSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyPlayed = repository.observeRecentlyPlayed(limit = 200)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists = playlistRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val randomAlbums = repository.observeAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recommendedSongs = combine(
        repository.observeSongs(null),
        favoriteAlbums,
        favoriteArtists,
    ) { songs, albums, artists ->
        recommendations.recommendSongs(
            songs = songs,
            favoriteAlbums = albums,
            favoriteArtists = artists,
            limit = 60,
            seed = 101L,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val smartPlaylists = smartEngine.observeSmartPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun playSmartPlaylist(smart: SmartPlaylist, shuffle: Boolean = false) {
        if (smart.songs.isEmpty()) return
        val start = if (shuffle) smart.songs.indices.random() else 0
        controller.loadMedia(smart.songs.map { it.toPlayable() }, start, PlaybackSource.PLAYLIST)
        if (shuffle) controller.setShuffleEnabled(true)
    }

    // ---------- playback ----------

    fun playSongs(songs: List<Song>, index: Int) {
        if (songs.isEmpty()) return
        controller.loadMedia(songs.map { it.toPlayable() }, index, PlaybackSource.RECENTS)
    }

    fun playAlbum(albumId: String, shuffle: Boolean = false) {
        viewModelScope.launch {
            val pair = repository.observeAlbumWithSongs(albumId).first() ?: return@launch
            val tracks = pair.second.map { it.toPlayable() }
            if (tracks.isEmpty()) return@launch
            val start = if (shuffle) tracks.indices.random() else 0
            controller.loadMedia(tracks, start, PlaybackSource.ALBUM)
            if (shuffle) controller.setShuffleEnabled(true)
        }
    }

    fun playArtist(artistId: String, shuffle: Boolean = false) {
        viewModelScope.launch {
            val albums = repository.observeAlbumsOfArtist(artistId).first()
            val songs = albums.flatMap { album ->
                repository.observeAlbumWithSongs(album.id).first()?.second.orEmpty()
            }
            if (songs.isEmpty()) return@launch
            val tracks = songs.map { it.toPlayable() }
            val start = if (shuffle) tracks.indices.random() else 0
            controller.loadMedia(tracks, start, PlaybackSource.GENRE)
            if (shuffle) controller.setShuffleEnabled(true)
        }
    }

    fun playPlaylist(playlist: Playlist, shuffle: Boolean = false) {
        val songs = playlist.songs
        if (songs.isEmpty()) return
        val tracks = songs.map { it.toPlayable() }
        val start = if (shuffle) tracks.indices.random() else 0
        controller.loadMedia(tracks, start, PlaybackSource.PLAYLIST)
        if (shuffle) controller.setShuffleEnabled(true)
    }
}
