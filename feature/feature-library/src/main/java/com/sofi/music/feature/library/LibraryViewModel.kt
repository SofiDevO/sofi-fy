package com.sofi.music.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.model.Provider
import com.sofi.music.core.model.SortOption
import com.sofi.music.core.model.SortOrder
import com.sofi.music.core.model.ViewMode
import com.sofi.music.core.media.PlaybackController
import com.sofi.music.core.model.PlaybackSource
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.toPlayable
import com.sofi.music.provider.api.RadioSeed
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.providers.AdminRepository
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.providers.DownloadRepository
import com.sofi.music.core.providers.PlaylistRepository
import com.sofi.music.core.providers.ProviderManager
import com.sofi.music.provider.api.MusicFolder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import javax.inject.Inject

enum class LibraryTab {
    ALBUMS, ARTISTS, SONGS, GENRES
}

/** Top-level categories shown in the minimalist library landing (P1-12). */
enum class LibraryCategory(val label: String) {
    ALBUMS("Álbumes"),
    ARTISTS("Artistas"),
    GENRES("Géneros"),
    SONGS("Pistas"),
    PLAYLISTS("Listas"),
    /** Replaces the empty "Archivos / Compositores" with real server libraries. */
    LIBRARIES("Bibliotecas"),
}

data class LibraryUiState(
    val tab: LibraryTab = LibraryTab.ALBUMS,
    val viewMode: ViewMode = ViewMode.GRID,
    val gridSize: com.sofi.music.core.model.GridSize = com.sofi.music.core.model.GridSize.SMALL,
    val sort: SortOption = SortOption.NAME,
    val order: SortOrder = SortOrder.ASCENDING,
    val activeProviderId: String? = null,      // null = All (source filter)
    val providers: List<Provider> = emptyList(),
    val isSyncing: Boolean = false,
    val message: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: LibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val controller: PlaybackController,
    private val downloads: DownloadRepository,
    private val settings: SettingsStore,
    private val adminRepository: AdminRepository,
    providerManager: ProviderManager,
) : ViewModel() {

    // P0-53: offline availability for song rows / album covers.
    val downloadStatuses = downloads.downloadStatuses
    val downloadInfos = downloads.downloadInfos
    val downloadedAlbumIds = downloads.downloadedAlbumIds

    private val uiStateInternal = MutableStateFlow(LibraryUiState())

    val albums = uiStateInternal.flatMapLatest { state ->
        repository.observeAlbums(state.activeProviderId, state.sort, state.order)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artists = uiStateInternal.flatMapLatest { state ->
        repository.observeArtists(state.activeProviderId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val songs = uiStateInternal.flatMapLatest { state ->
        repository.observeSongs(state.activeProviderId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val genres = repository.observeGenres()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** P1-21: server-provided libraries (Navidrome folders / Jellyfin views). */
    private val _folders = MutableStateFlow<List<MusicFolder>>(emptyList())
    val folders: StateFlow<List<MusicFolder>> = _folders.asStateFlow()

    val selectedFolderId: StateFlow<String?> = settings.observeMusicFolderId()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun selectFolder(folderId: String?) = viewModelScope.launch {
        adminRepository.selectFolder(folderId)
        sync() // the next sync is scoped to the chosen library
    }

    private suspend fun refreshFolders() {
        _folders.value = runCatching { repository.getMusicFolders() }.getOrDefault(emptyList())
    }

    /** Library tile count — follows the offline filter. */
    val playlists: StateFlow<List<Playlist>> = playlistRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Targets for the "add to playlist" action sheet (management tool: unfiltered). */
    val playlistsForSheet: StateFlow<List<Playlist>> =
        playlistRepository.observePlaylists(respectOffline = false)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val uiState: StateFlow<LibraryUiState> = combine(
        uiStateInternal,
        providerManager.providers,
    ) { state, providers ->
        state.copy(providers = providers.map { it.provider })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    init {
        // Initial sync if providers are ready (cache-first: reads never wait)
        viewModelScope.launch {
            providerManager.ready.first { it }
            if (providerManager.providers.value.isNotEmpty()) {
                refreshFolders()
                sync(silent = true)
            }
        }
    }

    fun selectTab(tab: LibraryTab) =
        uiStateInternal.update { it.copy(tab = tab) }

    fun toggleViewMode() = uiStateInternal.update {
        it.copy(viewMode = if (it.viewMode == ViewMode.GRID) ViewMode.LIST else ViewMode.GRID)
    }

    fun cycleGridSize() = uiStateInternal.update {
        val next = com.sofi.music.core.model.GridSize.entries[
            (it.gridSize.ordinal + 1) % com.sofi.music.core.model.GridSize.entries.size
        ]
        it.copy(gridSize = next)
    }

    fun cycleSort() = uiStateInternal.update {
        val next = SortOption.entries[(it.sort.ordinal + 1) % SortOption.entries.size]
        it.copy(sort = next)
    }

    fun toggleOrder() = uiStateInternal.update {
        it.copy(order = if (it.order == SortOrder.ASCENDING) SortOrder.DESCENDING else SortOrder.ASCENDING)
    }

    /** Source filter: set a specific provider (null = All). */
    fun setProviderFilter(providerId: String?) =
        uiStateInternal.update { it.copy(activeProviderId = providerId) }

    fun sync(silent: Boolean = false) {
        if (uiStateInternal.value.isSyncing) return
        uiStateInternal.update { it.copy(isSyncing = true, message = null) }
        viewModelScope.launch {
            // P1-21-fix: always clear the spinner, even if syncAll throws or the
            // coroutine is cancelled while leaving the screen (previously the
            // loader stayed pinned over the songs forever).
            try {
                withTimeout(30_000) {
                    when (val result = repository.syncAll()) {
                        is com.sofi.music.core.common.Result.Success ->
                            if (!silent) {
                                uiStateInternal.update { it.copy(message = "Synced ${result.data} songs") }
                            }
                        is com.sofi.music.core.common.Result.Error ->
                            uiStateInternal.update { it.copy(message = "Sync failed: ${result.exception.message}") }
                        else -> Unit
                    }
                }
            } catch (e: TimeoutCancellationException) {
                uiStateInternal.update { it.copy(message = "Sync timed out — showing cached library") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                uiStateInternal.update { it.copy(message = "Sync failed: ${e.message ?: "unknown error"}") }
            } finally {
                withContext(NonCancellable) {
                    uiStateInternal.update { it.copy(isSyncing = false) }
                }
            }
        }
    }

    /** Called by the Snackbar's auto-dismiss effect so messages don't stick. */
    fun clearMessage() = uiStateInternal.update { it.copy(message = null) }

    /** Single entry point: play a visible song list as the queue. */
    fun playSongs(songs: List<Song>, index: Int) {
        if (songs.isEmpty()) return
        controller.loadMedia(
            tracks = songs.map { it.toPlayable() },
            startIndex = index,
            source = PlaybackSource.SONG_CLICK,
        )
    }

    /** Play/shuffle an album from a card long-press menu. */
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

    /** Pista en reproducción, para el indicador de "now playing" en las listas. */
    val nowPlaying: StateFlow<com.sofi.music.core.model.PlayableTrack?> = controller.nowPlaying

    /** Favorito optimista (Room primero, proveedor detrás), igual que en el reproductor. */
    fun toggleSongFavorite(songId: String, favorite: Boolean) {
        viewModelScope.launch { repository.toggleFavorite(songId, favorite) }
    }

    /** Context-menu actions shared by songs and albums. */
    fun addToQueue(song: Song) = controller.addToQueue(listOf(song.toPlayable()))

    fun addAlbumToQueue(albumId: String) {
        viewModelScope.launch {
            val pair = repository.observeAlbumWithSongs(albumId).first() ?: return@launch
            controller.addToQueue(pair.second.map { it.toPlayable() })
        }
    }

    fun addToPlaylist(playlistId: String, songId: String) {
        viewModelScope.launch { playlistRepository.addSongs(playlistId, listOf(songId)) }
    }

    /** P0-13: create a new playlist and add a song to it in one step. */
    fun createPlaylistWithSong(name: String, songId: String) {
        viewModelScope.launch {
            val playlist = playlistRepository.createPlaylist(name)
            playlistRepository.addSongs(playlist.id, listOf(songId))
        }
    }

    /** P0-27: add every track of an album to an existing playlist. */
    fun addAlbumToPlaylist(playlistId: String, albumId: String) {
        viewModelScope.launch {
            val tracks = repository.observeAlbumWithSongs(albumId).first()?.second.orEmpty()
            if (tracks.isNotEmpty()) playlistRepository.addSongs(playlistId, tracks.map { it.id })
        }
    }

    /** P0-27: create a playlist containing all tracks of an album. */
    fun createPlaylistWithAlbum(name: String, albumId: String) {
        viewModelScope.launch {
            val tracks = repository.observeAlbumWithSongs(albumId).first()?.second.orEmpty()
            val playlist = playlistRepository.createPlaylist(name)
            if (tracks.isNotEmpty()) playlistRepository.addSongs(playlist.id, tracks.map { it.id })
        }
    }

    fun dismissMessage() = uiStateInternal.update { it.copy(message = null) }

    // ---------- P1-17: radio (never a dead button: empty mix → message) ----------

    fun startSongRadio(song: Song) = viewModelScope.launch {
        val count = repository.startRadio(RadioSeed.Song(song.id, song.artist))
        if (count < 0) flash("Sin música similar para \"${song.title}\"")
    }

    fun startAlbumRadio(albumId: String) = viewModelScope.launch {
        val count = repository.startRadio(RadioSeed.Album(albumId))
        if (count < 0) flash("Sin música similar para este álbum")
    }

    private suspend fun flash(msg: String) {
        uiStateInternal.update { it.copy(message = msg) }
        kotlinx.coroutines.delay(2_500)
        uiStateInternal.update { state -> if (state.message == msg) state.copy(message = null) else state }
    }
}
