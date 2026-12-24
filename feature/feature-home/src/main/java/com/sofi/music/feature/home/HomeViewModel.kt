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
import com.sofi.music.core.providers.DownloadRepository
import com.sofi.music.core.providers.OfflineModeManager
import com.sofi.music.core.providers.PlaylistRepository
import com.sofi.music.core.providers.ProviderManager
import com.sofi.music.core.providers.RecommendationEngine
import com.sofi.music.core.providers.SmartPlaylistEngine
import com.sofi.music.core.model.SmartPlaylist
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
    private val downloads: DownloadRepository,
    private val offlineMode: OfflineModeManager,
    private val recommendations: RecommendationEngine,
    private val smartEngine: SmartPlaylistEngine,
    providerManager: ProviderManager,
) : ViewModel() {

    // ---------- offline mode ----------

    val manualOffline: StateFlow<Boolean> = offlineMode.manualOffline
    val isOnline: StateFlow<Boolean> = offlineMode.isOnline
    val effectiveOffline: StateFlow<Boolean> = offlineMode.effectiveOffline

    fun toggleOffline() {
        viewModelScope.launch { offlineMode.toggleManualOffline() }
    }

    /**
     * P2-3: discreet smart-cache warm-up for the overview. Runs once per
     * ViewModel; the Wi-Fi/cache/online guards live in [DownloadRepository].
     */
    private var overviewCacheAhead = false

    fun cacheOverviewAhead() {
        if (overviewCacheAhead) return
        overviewCacheAhead = true
        viewModelScope.launch {
            downloads.cacheAhead(recentlyPlayed.first(), max = 3)
        }
    }

    // Offline availability for song rows / album covers.
    val downloadStatuses = downloads.downloadStatuses
    val downloadInfos = downloads.downloadInfos
    val downloadedAlbumIds = downloads.downloadedAlbumIds

    val recentlyAdded = repository.observeRecentlyAdded(limit = 12)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val topSongs = repository.observeTopSongs(limit = 50)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyPlayed = repository.observeRecentlyPlayed(limit = 50)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteAlbums = repository.observeFavoriteAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteArtists = repository.observeFavoriteArtists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Increments on every pull-to-refresh so `RANDOM_ARTISTS` and `FEATURED`
     * reshuffle even when the underlying Room flows emit nothing new.
     */
    private val _refreshTick = MutableStateFlow(0)
    val refreshTick: StateFlow<Int> = _refreshTick.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val allSongs = repository.observeSongs(null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Native taste profile: favorites + play counts + ratings + recency. */
    val recommendedSongs = kotlinx.coroutines.flow.combine(
        allSongs, favoriteAlbums, favoriteArtists, refreshTick,
    ) { songs, albums, artists, tick ->
        recommendations.recommendSongs(
            songs = songs,
            favoriteAlbums = albums,
            favoriteArtists = artists,
            limit = 30,
            seed = tick.toLong() + 101L,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Local smart playlists, shown as a Home section when any exist. */
    val smartPlaylists = smartEngine.observeSmartPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun playRecommendedAt(index: Int) {
        val songs = recommendedSongs.value
        if (songs.isEmpty()) return
        controller.loadMedia(songs.map { it.toPlayable() }, index, PlaybackSource.RECENTS)
    }

    fun playSmartPlaylist(smart: SmartPlaylist, shuffle: Boolean = false) {
        if (smart.songs.isEmpty()) return
        val start = if (shuffle) smart.songs.indices.random() else 0
        controller.loadMedia(smart.songs.map { it.toPlayable() }, start, PlaybackSource.PLAYLIST)
        if (shuffle) controller.setShuffleEnabled(true)
    }

    /** Play the taste-ranked list starting at [index] (spotlight CTA). */
    fun playRecommendedFrom(index: Int = 0) = playRecommendedAt(index.coerceAtLeast(0))

    /** Rotating selection: reshuffles on subscription and on every refresh. */
    val randomArtists = kotlinx.coroutines.flow.combine(
        repository.observeArtists(),
        _refreshTick,
    ) { artists, _ -> artists.shuffled().take(12) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Rotating random albums, reshuffled on refresh. */
    val randomAlbums = kotlinx.coroutines.flow.combine(
        repository.observeAlbums(),
        _refreshTick,
    ) { albums, _ -> albums.shuffled().take(12) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteSongs = repository.observeFavoriteSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Songs from the device/local library; the Home section hides when empty. */
    val localSongs = repository.observeSongs(providerId = com.sofi.music.core.model.ProviderType.LOCAL.name)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists = playlistRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Top rated from the local rating (servers may not support it). */
    val topRatedSongs = repository.observeTopRatedSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Play an arbitrary highly-rated song from the Home queue. */
    fun playTopRatedAt(index: Int) {
        val songs = topRatedSongs.value
        if (songs.isEmpty()) return
        controller.loadMedia(songs.map { it.toPlayable() }, index, PlaybackSource.TOP_RATED)
    }

    val genres = repository.observeGenres()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** True once the user has favorites, plays, ratings or listening timestamps. */
    val hasListeningHistory: StateFlow<Boolean> = kotlinx.coroutines.flow.combine(
        allSongs, favoriteAlbums, favoriteArtists,
    ) { songs, albums, artists ->
        albums.isNotEmpty() || artists.isNotEmpty() || songs.any {
            it.isFavorite || it.playCount > 0 || it.lastPlayed != null || (it.rating ?: 0) > 0
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /**
     * Featured banner slides: taste-ranked albums from the native engine when
     * the user already has history (HomeScreen rotates them every 4 s).
     * Empty for a new user, who gets [featuredFallback] instead.
     */
    val featuredSlides = kotlinx.coroutines.flow.combine(
        allSongs,
        repository.observeAlbums(),
        favoriteAlbums,
        favoriteArtists,
        refreshTick,
    ) { songs, albums, favorite, artists, tick ->
        val hasHistory = favorite.isNotEmpty() || artists.isNotEmpty() || songs.any {
            it.isFavorite || it.playCount > 0 || it.lastPlayed != null || (it.rating ?: 0) > 0
        }
        if (!hasHistory) emptyList()
        else recommendations.recommendAlbums(
            songs = songs,
            albums = albums,
            favoriteAlbums = favorite,
            favoriteArtists = artists,
            limit = 6,
            seed = tick.toLong() + 7L,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** New-user featured album: random from recent + favorites (legacy behavior). */
    val featuredFallback = kotlinx.coroutines.flow.combine(
        repository.observeRecentlyAdded(limit = 20),
        favoriteAlbums,
        refreshTick,
    ) { recent, favorite, _ ->
        val pool = (recent + favorite).distinctBy { it.id }
        if (pool.isEmpty()) null else pool.randomOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Pull-to-refresh: resync providers and reroll the rotating sections. */
    fun refresh() {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        viewModelScope.launch {
            try {
                repository.syncAll()
            } finally {
                // Give Room a beat to emit the refreshed rows before rerolling.
                kotlinx.coroutines.delay(400)
                _refreshTick.value += 1
                _isRefreshing.value = false
            }
        }
    }

    // ---------- Home layout ----------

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

    /**
     * The Home can never be left with zero visible sections — ignore the
     * toggle when this is the last enabled one.
     */
    fun toggleSection(type: HomeSectionType) {
        val current = _homeConfig.value
        val target = current.sections.firstOrNull { it.type == type } ?: return
        if (target.enabled && current.sections.count { it.enabled } <= 1) return
        persist(current.update(type) { it.copy(enabled = !it.enabled) })
    }

    fun setSectionStyle(type: HomeSectionType, style: HomeSectionStyle) =
        persist(_homeConfig.value.update(type) { it.copy(style = style) })

    fun setSectionSize(type: HomeSectionType, size: com.sofi.music.core.model.HomeSectionSize) =
        persist(_homeConfig.value.update(type) { it.copy(size = size) })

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

    /** Play an arbitrary favorite song from the Home FAVORITE_SONGS queue. */
    fun playFavoritesAt(index: Int) {
        val songs = favoriteSongs.value
        if (songs.isEmpty()) return
        controller.loadMedia(songs.map { it.toPlayable() }, index, PlaybackSource.FAVORITES)
    }

    fun playRecentlyPlayedAt(index: Int) {
        val songs = recentlyPlayed.value
        if (songs.isEmpty()) return
        controller.loadMedia(songs.map { it.toPlayable() }, index, PlaybackSource.RECENTS)
    }

    /** Local music section: play the device library from [index]. */
    fun playLocalAt(index: Int) {
        val songs = localSongs.value
        if (songs.isEmpty()) return
        controller.loadMedia(songs.map { it.toPlayable() }, index, PlaybackSource.RECENTS)
    }

    /** Plays the featured album's full tracklist from track one. */
    fun playFeatured() {
        val album = featuredSlides.value.firstOrNull() ?: featuredFallback.value ?: return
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
        viewModelScope.launch {
            // Rows from the overview carry metadata only: load songs on demand.
            val songs = playlist.songs.ifEmpty {
                playlistRepository.observePlaylist(playlist.id).first()?.songs.orEmpty()
            }
            if (songs.isEmpty()) return@launch
            val tracks = songs.map { it.toPlayable() }
            val start = if (shuffle) tracks.indices.random() else 0
            controller.loadMedia(tracks, start, PlaybackSource.PLAYLIST)
            if (shuffle) controller.setShuffleEnabled(true)
        }
    }

    fun toggleSongFavorite(songId: String, favorite: Boolean) {
        viewModelScope.launch { repository.toggleFavorite(songId, favorite) }
    }

    fun toggleShuffle(on: Boolean) = controller.setShuffleEnabled(on)

    // ---------- Context-menu actions ----------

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

    /** Create a new playlist and add a song to it in one step. */
    fun createPlaylistWithSong(name: String, songId: String) {
        viewModelScope.launch {
            playlistRepository.createPlaylistWithSong(name, songId)
        }
    }

    /** Add every track of an album to an existing playlist. */
    fun addAlbumToPlaylist(playlistId: String, albumId: String) {
        viewModelScope.launch {
            val tracks = repository.observeAlbumWithSongs(albumId).first()?.second.orEmpty()
            if (tracks.isNotEmpty()) playlistRepository.addSongs(playlistId, tracks.map { it.id })
        }
    }

    /** Create a playlist containing all tracks of an album. */
    fun createPlaylistWithAlbum(name: String, albumId: String) {
        viewModelScope.launch {
            playlistRepository.createPlaylistWithAlbum(name, albumId)
        }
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

    /** Exposed for the "Add music +" empty state. */
    val providers = providerManager.providers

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
