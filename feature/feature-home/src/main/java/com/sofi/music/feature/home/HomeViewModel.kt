package com.sofi.music.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.media.PlaybackController
import com.sofi.music.core.model.HomeSectionConfig
import com.sofi.music.core.model.HomeSectionStyle
import com.sofi.music.core.model.HomeSectionType
import com.sofi.music.core.model.PlaybackSource
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.toPlayable
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.providers.PlaylistRepository
import com.sofi.music.core.providers.ProviderManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: LibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val controller: PlaybackController,
    private val settingsStore: SettingsStore,
    providerManager: ProviderManager,
) : ViewModel() {

    val recentlyAdded = repository.observeRecentlyAdded(limit = 12)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val topSongs = repository.observeTopSongs(limit = 10)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyPlayed = repository.observeRecentlyPlayed(limit = 10)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteAlbums = repository.observeFavoriteAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteArtists = repository.observeFavoriteArtists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Rotating selection keeps the row fresh between sessions. */
    val randomArtists = repository.observeArtists()
        .map { artists -> artists.shuffled().take(12) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists = playlistRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val genres = repository.observeGenres()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Featured card: the most recently added album. */
    val featuredAlbum = repository.observeRecentlyAdded(limit = 1)
        .map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ---------- Home layout (Fase 7) ----------

    private val _homeConfig = MutableStateFlow(HomeSectionConfig.defaults)
    val homeConfig: StateFlow<HomeSectionConfig> = _homeConfig.asStateFlow()

    init {
        viewModelScope.launch {
            settingsStore.observeHomeSections().collect { raw ->
                _homeConfig.value = HomeSectionConfig.decode(raw)
            }
        }
    }

    fun moveSection(index: Int, delta: Int) = persist(_homeConfig.value.move(index, delta))

    fun toggleSection(type: HomeSectionType) =
        persist(_homeConfig.value.update(type) { it.copy(enabled = !it.enabled) })

    fun setSectionStyle(type: HomeSectionType, style: HomeSectionStyle) =
        persist(_homeConfig.value.update(type) { it.copy(style = style) })

    fun resetLayout() = persist(HomeSectionConfig.defaults)

    private fun persist(config: HomeSectionConfig) {
        _homeConfig.value = config
        viewModelScope.launch { settingsStore.setHomeSections(config.encode()) }
    }

    // ---------- Playback origins (single entry point) ----------

    fun playTopAt(index: Int) {
        val songs = topSongs.value
        if (songs.isEmpty()) return
        controller.loadMedia(songs.map { it.toPlayable() }, index, PlaybackSource.RECENTS)
    }

    fun playRecentlyPlayedAt(index: Int) {
        val songs = recentlyPlayed.value
        if (songs.isEmpty()) return
        controller.loadMedia(songs.map { it.toPlayable() }, index, PlaybackSource.RECENTS)
    }

    /** Plays the featured album's full tracklist from track one. */
    fun playFeatured() {
        val album = featuredAlbum.value ?: return
        playAlbum(album.id, shuffle = false)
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
        val songs: List<Song> = playlist.songs
        if (songs.isEmpty()) return
        val tracks = songs.map { it.toPlayable() }
        val start = if (shuffle) tracks.indices.random() else 0
        controller.loadMedia(tracks, start, PlaybackSource.PLAYLIST)
        if (shuffle) controller.setShuffleEnabled(true)
    }

    fun toggleShuffle(on: Boolean) = controller.setShuffleEnabled(on)

    // ---------- Context-menu actions (R2-5) ----------

    fun playSong(song: Song) =
        controller.loadMedia(listOf(song.toPlayable()), 0, PlaybackSource.SONG_CLICK)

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

    /**
     * User name for the greeting: derived from the first configured provider's
     * account. NEVER hardcode names — the app targets the general public.
     */
    val userName = providerManager.providers
        .map { providers ->
            providers.firstNotNullOfOrNull { it.provider.userId?.takeIf { id -> id.isNotBlank() } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val greeting: String
        get() {
            val hour = java.time.LocalTime.now(java.time.ZoneId.systemDefault()).hour
            return when (hour) {
                in 5..11 -> "Good morning"
                in 12..17 -> "Good afternoon"
                in 18..21 -> "Good evening"
                else -> "Good night"
            }
        }
}
