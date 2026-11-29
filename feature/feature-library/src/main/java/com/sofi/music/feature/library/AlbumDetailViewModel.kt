package com.sofi.music.feature.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.toPlayable
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.ui.color.ArtworkColorExtractor
import com.sofi.music.core.ui.color.DynamicAccentState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AlbumDetailState(
    val album: Album? = null,
)

@HiltViewModel
class AlbumDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: LibraryRepository,
    private val playlistRepository: com.sofi.music.core.providers.PlaylistRepository,
    private val controller: com.sofi.music.core.media.PlaybackController,
    private val extractor: ArtworkColorExtractor,
    private val accentState: DynamicAccentState,
) : ViewModel() {

    private val albumId: String = savedStateHandle["albumId"] ?: error("albumId required")

    private val _state = MutableStateFlow(AlbumDetailState())
    val state: StateFlow<AlbumDetailState> = _state.asStateFlow()

    val songs: StateFlow<List<Song>> = repository
        .observeAlbumWithSongs(albumId)
        .map { it?.second ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** P1-14: other albums from the same artist (for "More from artist"). */
    val moreAlbums: StateFlow<List<Album>> = repository
        .observeAlbumWithSongs(albumId)
        .map { pair ->
            val artistId = pair?.first?.artistId ?: return@map emptyList()
            repository.observeAlbumsOfArtist(artistId).first()
                .filter { it.id != albumId }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** P0-31: current track from the player, used for the active-row indicator. */
    val nowPlaying: StateFlow<PlayableTrack?> = controller.nowPlaying

    /**
     * P0-67: suggested albums from OTHER artists sharing this album's genre.
     * Hidden when the album has no genre or nothing else matches.
     */
    val suggestedAlbums: StateFlow<List<Album>> = combine(
        repository.observeAlbums(),
        state,
    ) { all, current ->
        val album = current.album ?: return@combine emptyList()
        val genre = album.genre?.trim()?.takeIf { it.isNotBlank() } ?: return@combine emptyList()
        all.filter {
            it.id != album.id &&
                it.artistId != album.artistId &&
                it.genre?.equals(genre, ignoreCase = true) == true
        }.take(10)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            var lastCover: String? = null
            // P0-28: fetch the overview at most once when the cache is empty.
            var descriptionRequested = false
            repository.observeAlbumWithSongs(albumId).collect { pair ->
                _state.value = AlbumDetailState(album = pair?.first)
                // Dynamic color: extract only when the cover changes, not on
                // every Room emission (favorite toggles used to re-download art).
                val url = pair?.first?.coverArtUrl
                if (url != lastCover) {
                    lastCover = url
                    accentState.set(extractor.extract(url))
                }
                if (!descriptionRequested && pair?.first?.description.isNullOrBlank()) {
                    descriptionRequested = true
                    repository.refreshAlbumDescription(albumId)
                }
            }
        }
    }

    override fun onCleared() {
        accentState.reset() // never let one screen's accent leak into the next
        super.onCleared()
    }

    /** Album tracklist as queue — the canonical ALBUM origin. */
    fun playAt(index: Int) {
        val songs = songs.value
        if (songs.isEmpty()) return
        controller.loadMedia(
            tracks = songs.map { it.toPlayable() },
            startIndex = index,
            source = com.sofi.music.core.model.PlaybackSource.ALBUM,
        )
    }

    /** P1-14: shuffle the album (random start + shuffle mode on). */
    fun shufflePlay() {
        val songs = songs.value
        if (songs.isEmpty()) return
        val start = songs.indices.random()
        controller.loadMedia(
            tracks = songs.map { it.toPlayable() },
            startIndex = start,
            source = com.sofi.music.core.model.PlaybackSource.ALBUM,
        )
        controller.setShuffleEnabled(true)
    }

    /** P1-14: play a single song (from the track action sheet). */
    fun playSong(song: Song) {
        controller.loadMedia(
            tracks = listOf(song.toPlayable()),
            startIndex = 0,
            source = com.sofi.music.core.model.PlaybackSource.SONG_CLICK,
        )
    }

    /** P1-14: append a song to the current queue. */
    fun addToQueue(song: Song) {
        controller.addToQueue(listOf(song.toPlayable()))
    }

    /**
     * P1-17: radio seeded by a track (song menu) or by this album
     * (cover menu). True = queue replaced.
     */
    suspend fun startSongRadio(song: Song): Boolean =
        repository.startRadio(
            com.sofi.music.provider.api.RadioSeed.Song(song.id, song.artist),
        ) >= 0

    suspend fun startAlbumRadio(): Boolean =
        repository.startRadio(com.sofi.music.provider.api.RadioSeed.Album(albumId)) >= 0

    /** P0-65: append every track of this album to the current queue. */
    fun addAlbumToQueue() {
        viewModelScope.launch {
            val tracks = repository.observeAlbumWithSongs(albumId).first()?.second.orEmpty()
            if (tracks.isNotEmpty()) controller.addToQueue(tracks.map { it.toPlayable() })
        }
    }

    fun toggleFavorite() {
        val album = _state.value.album ?: return
        viewModelScope.launch {
            repository.toggleAlbumFavorite(album.id, !album.isFavorite)
        }
    }

    fun toggleSongFavorite(songId: String) {
        viewModelScope.launch {
            val song = repository.getSong(songId) ?: return@launch
            repository.toggleFavorite(songId, !song.isFavorite)
        }
    }

    fun setAlbumRating(rating: Int?) {
        viewModelScope.launch { repository.setAlbumRating(albumId, rating) }
    }

    // ---------- P0-27: playlists from action sheets ----------

    val playlists: StateFlow<List<com.sofi.music.core.model.Playlist>> =
        playlistRepository.observePlaylists(respectOffline = false)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addToPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch { playlistRepository.addSongs(playlistId, listOf(trackId)) }
    }

    fun createPlaylistWithSong(name: String, trackId: String) {
        viewModelScope.launch {
            val playlist = playlistRepository.createPlaylist(name)
            playlistRepository.addSongs(playlist.id, listOf(trackId))
        }
    }

    /** P0-27: add EVERY track of this album to an existing playlist. */
    fun addAlbumToPlaylist(playlistId: String, targetAlbumId: String = albumId) {
        viewModelScope.launch {
            val tracks = repository.observeAlbumWithSongs(targetAlbumId, respectOffline = false).first()?.second.orEmpty()
            if (tracks.isNotEmpty()) {
                playlistRepository.addSongs(playlistId, tracks.map { it.id })
            }
        }
    }

    /** P0-27: create a new playlist containing all tracks of this album. */
    fun createPlaylistWithAlbum(name: String, targetAlbumId: String = albumId) {
        viewModelScope.launch {
            val tracks = repository.observeAlbumWithSongs(targetAlbumId).first()?.second.orEmpty()
            val playlist = playlistRepository.createPlaylist(name)
            if (tracks.isNotEmpty()) {
                playlistRepository.addSongs(playlist.id, tracks.map { it.id })
            }
        }
    }
}
