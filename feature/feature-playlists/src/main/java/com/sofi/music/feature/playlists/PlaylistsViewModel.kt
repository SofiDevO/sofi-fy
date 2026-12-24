package com.sofi.music.feature.playlists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.media.PlaybackController
import com.sofi.music.core.model.PlaybackSource
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.SmartPlaylist
import com.sofi.music.core.model.SmartRuleSet
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.toPlayable
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.providers.DownloadRepository
import com.sofi.music.feature.share.ShareManager
import com.sofi.music.core.providers.PlaylistRepository
import com.sofi.music.core.providers.ProviderManager
import com.sofi.music.core.providers.SmartPlaylistEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlaylistsViewModel @Inject constructor(
    private val repository: PlaylistRepository,
    private val smartEngine: SmartPlaylistEngine,
    private val controller: PlaybackController,
    private val libraryRepository: LibraryRepository,
    private val downloads: DownloadRepository,
    private val shareManager: ShareManager,
    private val providerManager: ProviderManager,
) : ViewModel() {

    // Offline badge in the playlist's song rows.
    val downloadStatuses = downloads.downloadStatuses
    val downloadInfos = downloads.downloadInfos

    /** Share the playlist as text (name + numbered songs). */
    fun sharePlaylist(playlist: Playlist) {
        viewModelScope.launch {
            val songs = playlist.songs.ifEmpty {
                repository.observePlaylist(playlist.id, respectOffline = false).first()?.songs.orEmpty()
            }
            shareManager.shareText(shareManager.buildPlaylistShareText(playlist.name, songs))
        }
    }

    val playlists: StateFlow<List<Playlist>> = repository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloadedPlaylistIds: StateFlow<Set<String>> = repository.observeDownloadedPlaylistIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val smartPlaylists: StateFlow<List<SmartPlaylist>> = smartEngine.observeSmartPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlistsWithDuplicates: StateFlow<Set<String>> = repository.playlistsWithDuplicates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val pendingSync: StateFlow<Int> = repository.pendingSyncCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val failedSync: StateFlow<Int> = repository.failedSyncCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Candidate pool for the song picker: the local library cache. */
    val candidates: StateFlow<List<Song>> = libraryRepository.observeSongs(respectOffline = false)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Suggestions for smart-playlist rule inputs (no guessing). */
    val genreSuggestions: StateFlow<List<String>> = libraryRepository.observeGenres()
        .map { genres -> genres.map { it.name.trim() }.filter { it.isNotEmpty() }.distinct().sorted() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artistSuggestions: StateFlow<List<String>> = libraryRepository.observeArtists()
        .map { artists -> artists.map { it.name.trim() }.filter { it.isNotEmpty() }.distinct().sorted() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        // Server playlists must show up when the screen opens, without a
        // manual Refresh. Cache-first: the Room flows above never wait for this
        // sync; it only fills/reconciles the cache once providers are up.
        viewModelScope.launch {
            providerManager.ready.first { it }
            repository.refreshPlaylists()
        }
    }

    // ---------- smart playlists (M8 CRUD UI) ----------

    fun createSmart(name: String, description: String?, rules: SmartRuleSet) {
        viewModelScope.launch {
            smartEngine.createSmartPlaylist(
                name = name.trim(),
                description = description?.trim()?.takeIf { it.isNotEmpty() },
                rules = rules,
            )
        }
    }

    fun updateSmart(id: String, name: String, description: String?, rules: SmartRuleSet) {
        viewModelScope.launch {
            smartEngine.updateSmartPlaylist(
                id = id,
                name = name.trim(),
                description = description?.trim().orEmpty(),
                rules = rules,
            )
        }
    }

    fun deleteSmart(id: String) {
        viewModelScope.launch { smartEngine.deleteSmartPlaylist(id) }
    }

    fun playSmart(smart: SmartPlaylist, shuffle: Boolean = false) {
        if (smart.songs.isEmpty()) return
        viewModelScope.launch {
            if (shuffle) controller.setShuffleEnabled(true)
            val start = if (shuffle) smart.songs.indices.random() else 0
            controller.loadMedia(
                smart.songs.map { it.toPlayable() },
                start,
                PlaybackSource.PLAYLIST,
            )
        }
    }

    fun playlist(id: String): Flow<Playlist?> = repository.observePlaylist(id)

    /** Connected providers, for the playlist destination selector. */
    val providers = providerManager.providers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun create(name: String, providerId: String? = null) = viewModelScope.launch {
        repository.createPlaylist(name, providerId = providerId)
    }

    fun rename(id: String, name: String) = viewModelScope.launch {
        repository.updateMetadata(id, name = name)
    }

    fun remove(id: String) = viewModelScope.launch { repository.deletePlaylist(id) }

    fun removeDuplicates(id: String) = viewModelScope.launch { repository.removeDuplicateSongs(id) }

    /** Re-creates on the server a playlist whose remote copy disappeared. */
    fun resubmit(id: String) = viewModelScope.launch { repository.resubmit(id) }

    fun addSongs(id: String, songIds: List<String>) = viewModelScope.launch {
        repository.addSongs(id, songIds)
    }

    fun addToPlaylist(id: String, songIds: List<String>) = viewModelScope.launch {
        repository.addSongs(id, songIds)
    }

    /** Queue/ favourite helpers used by the playlist song menu. */
    fun addToQueue(song: Song) = controller.addToQueue(listOf(song.toPlayable()))

    fun toggleFavorite(song: Song) {
        viewModelScope.launch { libraryRepository.toggleFavorite(song.id, !song.isFavorite) }
    }

    fun createPlaylistWithSong(name: String, songId: String) {
        viewModelScope.launch { repository.createPlaylistWithSong(name, songId) }
    }

    fun removeSong(id: String, songId: String) = viewModelScope.launch {
        repository.removeSongs(id, setOf(songId))
    }

    /** Move a song one slot; the repository rewrites the whole ordered list. */
    fun moveSong(playlist: Playlist, from: Int, to: Int) {
        if (to !in playlist.songs.indices || from == to) return
        val ids = playlist.songs.map { it.id }.toMutableList()
        val moved = ids.removeAt(from)
        ids.add(to, moved)
        viewModelScope.launch { repository.reorder(playlist.id, ids) }
    }

    fun play(playlist: Playlist, startIndex: Int = 0) {
        viewModelScope.launch {
            // List cards carry metadata only: fetch the songs when needed.
            val songs = playlist.songs.ifEmpty {
                repository.observePlaylist(playlist.id).first()?.songs.orEmpty()
            }
            if (songs.isEmpty()) return@launch
            controller.loadMedia(
                songs.map { it.toPlayable() },
                startIndex.coerceIn(songs.indices),
                PlaybackSource.PLAYLIST,
            )
        }
    }

    fun shuffle(playlist: Playlist) {
        viewModelScope.launch {
            val songs = playlist.songs.ifEmpty {
                repository.observePlaylist(playlist.id).first()?.songs.orEmpty()
            }
            if (songs.isEmpty()) return@launch
            controller.setShuffleEnabled(true)
            controller.loadMedia(
                songs.map { it.toPlayable() },
                songs.indices.random(),
                PlaybackSource.PLAYLIST,
            )
        }
    }

    /** Current track from the player, used for the active-row indicator. */
    val nowPlaying: StateFlow<com.sofi.music.core.model.PlayableTrack?> = controller.nowPlaying

    fun refresh() = viewModelScope.launch { repository.refreshPlaylists() }

    fun retryFailed() = viewModelScope.launch { repository.retryFailed() }
}
