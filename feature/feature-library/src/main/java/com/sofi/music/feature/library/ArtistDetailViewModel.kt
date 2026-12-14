package com.sofi.music.feature.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.media.PlaybackController
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.PlaybackSource
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.toPlayable
import com.sofi.music.core.providers.DownloadRepository
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.providers.PlaylistRepository
import com.sofi.music.core.ui.color.ArtworkColorExtractor
import com.sofi.music.core.ui.color.DynamicAccentState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ArtistDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: LibraryRepository,
    private val playlistRepo: PlaylistRepository,
    private val downloads: DownloadRepository,
    private val controller: PlaybackController,
    private val extractor: ArtworkColorExtractor,
    private val accentState: DynamicAccentState,
) : ViewModel() {

    private val artistId: String = savedStateHandle["artistId"] ?: error("artistId required")

    /** Pista en reproducción, para marcar la canción activa en "Populares". */
    val nowPlaying: StateFlow<com.sofi.music.core.model.PlayableTrack?> = controller.nowPlaying
    val downloadInfos = downloads.downloadInfos

    val artist = repository.observeArtist(artistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val albums = repository.observeAlbumsOfArtist(artistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists = playlistRepo.observePlaylists(respectOffline = false)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    data class ArtistStats(val albums: Int, val tracks: Int, val durationMs: Long)
    val stats = repository.observeAlbumsOfArtistSongs(artistId)
        .map { songs -> ArtistStats(songs.map { it.albumId }.toSet().size, songs.size, songs.sumOf { it.duration }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArtistStats(0, 0, 0))

    /** P0-57: similar artists from the server; the UI section hides when empty. */
    val similarArtists: StateFlow<List<Artist>> = repository.observeArtist(artistId)
        .map { artist -> artist?.let { repository.getSimilarArtists(it.id) }.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** P1-18: "Populares" — server-computed top songs; hidden when empty. */
    val topSongs: StateFlow<List<Song>> = flow {
        emit(repository.getArtistTopSongs(artistId))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** P1-21: Jellyfin backdrop for the banner; null falls back to cover art. */
    val backdropUrl: StateFlow<String?> = flow {
        emit(repository.getBackdropUrl(artistId))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** P1-21: artist theme song, only offered when the server has one. */
    val themeSong: StateFlow<Song?> = flow {
        emit(repository.getThemeSong(artistId))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun playTheme() {
        val song = themeSong.value ?: return
        controller.loadMedia(
            listOf(song.toPlayable()),
            0,
            PlaybackSource.ARTIST,
        )
    }

    /** Play a Populares row (queue = the top list). */
    fun playTopSongAt(index: Int) {
        val songs = topSongs.value
        if (songs.isEmpty()) return
        controller.loadMedia(
            songs.map { it.toPlayable() },
            index.coerceIn(0, songs.lastIndex),
            com.sofi.music.core.model.PlaybackSource.ARTIST,
        )
    }

    // ---------- actions ----------

    /** P0-56: favorite toggle persisted to Room + server. */
    fun toggleFavorite() {
        val current = artist.value ?: return
        viewModelScope.launch {
            val next = !current.isFavorite
            repository.toggleArtistFavorite(current.id, next)
        }
    }

    fun toggleAlbumFavorite(albumId: String, favorite: Boolean) {
        viewModelScope.launch { repository.toggleAlbumFavorite(albumId, favorite) }
    }

    fun playTop() {
        viewModelScope.launch {
            val all = repository.observeAlbumsOfArtistSongs(artistId).first()
            controller.loadMedia(all.map { it.toPlayable() }, 0, PlaybackSource.ARTIST)
        }
    }

    fun playShuffle() {
        viewModelScope.launch {
            val all = repository.observeAlbumsOfArtistSongs(artistId).first()
            if (all.isEmpty()) return@launch
            controller.setShuffleEnabled(true)
            controller.loadMedia(all.map { it.toPlayable() }, all.indices.random(), PlaybackSource.ARTIST)
        }
    }

    fun playAlbum(albumId: String) {
        viewModelScope.launch {
            val pair = repository.observeAlbumWithSongs(albumId).first() ?: return@launch
            controller.loadMedia(pair.second.map { it.toPlayable() }, 0, PlaybackSource.ALBUM)
        }
    }

    /**
     * P1-17: radio seeded by this artist. Returns false when nothing found
     * (the screen shows a notice; the queue is untouched).
     */
    suspend fun startArtistRadio(): Boolean {
        val name = artist.value?.name ?: return false
        return repository.startRadio(
            com.sofi.music.provider.api.RadioSeed.Artist(artistId, name),
        ) >= 0
    }

    fun addAlbumToQueue(albumId: String) {
        viewModelScope.launch {
            val pair = repository.observeAlbumWithSongs(albumId).first() ?: return@launch
            controller.addToQueue(pair.second.map { it.toPlayable() })
        }
    }

    // ---- Populares: acciones por canción (menú contextual) ----

    fun addSongToQueue(song: Song) = controller.addToQueue(listOf(song.toPlayable()))

    fun toggleSongFavorite(song: Song) {
        viewModelScope.launch { repository.toggleFavorite(song.id, !song.isFavorite) }
    }

    suspend fun startSongRadio(song: Song): Boolean =
        repository.startRadio(
            com.sofi.music.provider.api.RadioSeed.Song(song.id, song.artist),
        ) >= 0

    fun addToPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch { playlistRepo.addSongs(playlistId, listOf(trackId)) }
    }

    fun createPlaylistWithSong(name: String, trackId: String) {
        viewModelScope.launch {
            val playlist = playlistRepo.createPlaylist(name)
            playlistRepo.addSongs(playlist.id, listOf(trackId))
        }
    }

    fun downloadSong(song: Song) {
        viewModelScope.launch {
            downloads.enqueuePermanent(listOf(song), downloads.defaultFormat())
        }
    }

    fun downloadAlbum(albumId: String) {
        viewModelScope.launch {
            val pair = repository.observeAlbumWithSongs(albumId, respectOffline = false).first() ?: return@launch
            val songs = pair.second
            if (songs.isEmpty()) return@launch
            // Removal lives in album detail, where the download state is shown;
            // this menu entry always says "Descargar", so never remove here.
            downloads.enqueuePermanent(songs, downloads.defaultFormat())
        }
    }

    init {
        // Dynamic color from the artist's own image; re-extract only on change.
        viewModelScope.launch {
            var lastCover: String? = null
            repository.observeArtist(artistId).collect { artist ->
                val url = artist?.coverArtUrl
                if (url != lastCover) {
                    lastCover = url
                    accentState.set(extractor.extract(url))
                }
            }
        }
        // V1.1-1: biography is server-fetched on demand and cached in Room;
        // the observeArtist flow above re-emits once it lands.
        viewModelScope.launch { repository.refreshArtistBiography(artistId) }
    }

    override fun onCleared() {
        accentState.reset()
        super.onCleared()
    }
}
