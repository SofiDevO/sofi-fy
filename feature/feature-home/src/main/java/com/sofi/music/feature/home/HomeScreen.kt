package com.sofi.music.feature.home

import com.sofi.music.core.ui.jam.rememberJamAddAction
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.ActionSheet
import com.sofi.music.core.designsystem.components.SectionHeader
import com.sofi.music.core.designsystem.components.SheetAction
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.Genre
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.OfflineNotice
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onSearch: () -> Unit = {},
    onSeeAll: (com.sofi.music.core.model.HomeSectionType) -> Unit,
    onPlaylistClick: (String) -> Unit = {},
    onDownloadSong: (Song) -> Unit = {},
    onDownloadAlbum: (String) -> Unit = {},
    onAddMusic: () -> Unit = {},
    onGenreClick: (com.sofi.music.core.model.Genre) -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val recentlyAdded by viewModel.recentlyAdded.collectAsStateWithLifecycle()
    val topSongs by viewModel.topSongs.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val favoriteAlbums by viewModel.favoriteAlbums.collectAsStateWithLifecycle()
    val favoriteArtists by viewModel.favoriteArtists.collectAsStateWithLifecycle()
    val randomArtists by viewModel.randomArtists.collectAsStateWithLifecycle()
    val randomAlbums by viewModel.randomAlbums.collectAsStateWithLifecycle()
    val favoriteSongs by viewModel.favoriteSongs.collectAsStateWithLifecycle()
    val topRatedSongs by viewModel.topRatedSongs.collectAsStateWithLifecycle()
    val localSongs by viewModel.localSongs.collectAsStateWithLifecycle()
    val downloadStatuses by viewModel.downloadStatuses.collectAsStateWithLifecycle()
    val downloadInfos by viewModel.downloadInfos.collectAsStateWithLifecycle()
    val downloadedAlbumIds by viewModel.downloadedAlbumIds.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val featuredSlides by viewModel.featuredSlides.collectAsStateWithLifecycle()
    val featuredFallback by viewModel.featuredFallback.collectAsStateWithLifecycle()
    val hasListeningHistory by viewModel.hasListeningHistory.collectAsStateWithLifecycle()
    val recommendedSongs by viewModel.recommendedSongs.collectAsStateWithLifecycle()
    val smartPlaylists by viewModel.smartPlaylists.collectAsStateWithLifecycle()
    val config by viewModel.homeConfig.collectAsStateWithLifecycle()
    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val bottomPadding = LocalPlayerBottomPadding.current
    val adaptive = LocalAdaptiveLayout.current
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val noProviders = providers.isEmpty()

    // Rotate the featured recommendation every 4 s when the user has history.
    var featuredIndex by remember { mutableStateOf(0) }
    LaunchedEffect(featuredSlides) { featuredIndex = 0 }
    LaunchedEffect(featuredSlides, hasListeningHistory) {
        if (hasListeningHistory && featuredSlides.size > 1) {
            while (true) {
                delay(4_000)
                featuredIndex = (featuredIndex + 1) % featuredSlides.size
            }
        }
    }
    val featuredAlbum = if (hasListeningHistory && featuredSlides.isNotEmpty()) {
        featuredSlides[featuredIndex.coerceIn(0, featuredSlides.lastIndex)]
    } else {
        featuredFallback
    }

    // P2-3: discreet smart-cache warm-up for the overview. Wi-Fi only and no
    // UI feedback; a short delay means it only runs if the user stays here.
    LaunchedEffect(Unit) {
        delay(1_500)
        viewModel.cacheOverviewAhead()
    }
    var actionAlbum by remember { mutableStateOf<Album?>(null) }
    var actionArtist by remember { mutableStateOf<Artist?>(null) }
    var actionSong by remember { mutableStateOf<Song?>(null) }
    var actionPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var addSongTarget by remember { mutableStateOf<Song?>(null) }
    var addAlbumTarget by remember { mutableStateOf<Album?>(null) }
    // Sheet targets are cleared on dismiss; the create dialog keeps its own.
    var createSongTarget by remember { mutableStateOf<Song?>(null) }
    var createAlbumTarget by remember { mutableStateOf<Album?>(null) }
    // Per-section visible count for lazy "Ver más".
    val visibleSongCounts = remember { androidx.compose.runtime.mutableStateMapOf<String, Int>() }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val manualOffline by viewModel.manualOffline.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val effectiveOffline by viewModel.effectiveOffline.collectAsStateWithLifecycle()

    Scaffold(modifier = modifier) { padding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding + 24.dp),
        ) {
            item(key = "header") {
                HomeHeader(
                    greeting = viewModel.greeting,
                    userName = userName,
                    offline = effectiveOffline,
                    onToggleOffline = viewModel::toggleOffline,
                    onSearch = onSearch,
                )
            }

            // Offline banner with a shortcut to the downloads manager.
            if (effectiveOffline) {
                item(key = "offline_notice") {
                    OfflineNotice(
                        text = if (!isOnline) {
                            "Sin conexión · solo música descargada"
                        } else {
                            "Modo offline · solo música descargada"
                        },
                        actionLabel = "Gestionar",
                        onAction = onDownloadsClick,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
            }

            // Nothing downloaded yet — point the user at Downloads.
            if (effectiveOffline && recentlyAdded.isEmpty() && topSongs.isEmpty() &&
                favoriteSongs.isEmpty() && playlists.isEmpty() && genres.isEmpty() &&
                featuredAlbum == null && localSongs.isEmpty() && recommendedSongs.isEmpty()
            ) {
                item(key = "offline_empty") {
                    // Simple inline offline-empty state.
                    val colors = LocalBaseThemeColors.current
                    val accent = LocalAccent.current
                    Spacer(modifier = Modifier.height(48.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.LightGray, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                    ) {
                        Row(
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = "↓",
                                style = MaterialTheme.typography.displaySmall,
                                color = accent,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Conecta un servidor o descarga canciones para escucharlas offline.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(onClick = onDownloadsClick) {
                            Text("Ver descargas", color = accent)
                        }
                    }
                    Spacer(modifier = Modifier.height(48.dp))
                }
            }

            // When no providers configured, show prominent "Add music +" card
            if (noProviders) {
                item(key = "add_music") {
                    AddMusicCard(
                        onClick = onAddMusic,
                    )
                }
            }

            config.enabledSections.forEach { section ->
                val key = section.type.name
                when (section.type) {
                    com.sofi.music.core.model.HomeSectionType.FEATURED -> {
                        featuredAlbum?.let { album ->
                            val title = if (hasListeningHistory && featuredSlides.isNotEmpty()) {
                                "Recomendado para ti"
                            } else {
                                section.type.title
                            }
                            item(key = "h-$key") {
                                SectionHeader(
                                    title = title,
                                    onSeeAll = if (hasListeningHistory && featuredSlides.isNotEmpty()) {
                                        { onSeeAll(com.sofi.music.core.model.HomeSectionType.RECOMMENDED) }
                                    } else {
                                        { onSeeAll(section.type) }
                                    },
                                )
                            }
                            item(key = "c-$key-${album.id}") {
                                AlbumBanner(
                                    album = album,
                                    onClick = { onAlbumClick(album.id) },
                                    onPlay = { viewModel.playAlbum(album.id) },
                                )
                            }
                        }
                    }

                    com.sofi.music.core.model.HomeSectionType.CONTINUE_LISTENING ->
                        SectionSongs(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            songs = rememberContinue(recentlyPlayed),
                            onPlayAt = viewModel::playRecentlyPlayedAt,
                            onAlbumClick = onAlbumClick,
                            onSongActions = { actionSong = it },
                            visibleCount = visibleSongCounts[key] ?: 3,
                            onSeeMore = { visibleSongCounts[key] = minOf((visibleSongCounts[key] ?: 3) + 3, 9) },
                            downloadStatuses = downloadStatuses,
                        downloadInfos = downloadInfos,
                        )

                    com.sofi.music.core.model.HomeSectionType.FAVORITE_ARTISTS ->
                        SectionArtists(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            artists = favoriteArtists,
                            onArtistClick = onArtistClick,
                            onPlay = { id -> viewModel.playArtist(id) },
                            onArtistActions = { actionArtist = it },
                        )

                    com.sofi.music.core.model.HomeSectionType.RANDOM_ARTISTS ->
                        SectionArtists(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            artists = randomArtists,
                            onArtistClick = onArtistClick,
                            onPlay = { id -> viewModel.playArtist(id) },
                            onArtistActions = { actionArtist = it },
                        )

                    com.sofi.music.core.model.HomeSectionType.RECENTLY_ADDED ->
                        SectionAlbums(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            albums = recentlyAdded,
                            onAlbumClick = onAlbumClick,
                            onPlay = { id -> viewModel.playAlbum(id) },
                            onAlbumActions = { actionAlbum = it },
                            onSeeAll = { onSeeAll(section.type) },
                            downloadedAlbumIds = downloadedAlbumIds,
                        )

                    com.sofi.music.core.model.HomeSectionType.FAVORITE_ALBUMS ->
                        SectionAlbums(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            albums = favoriteAlbums,
                            onAlbumClick = onAlbumClick,
                            onPlay = { id -> viewModel.playAlbum(id) },
                            onAlbumActions = { actionAlbum = it },
                            onSeeAll = { onSeeAll(section.type) },
                            downloadedAlbumIds = downloadedAlbumIds,
                        )

                    com.sofi.music.core.model.HomeSectionType.RECENTLY_PLAYED ->
                        SectionSongs(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            songs = recentlyPlayed,
                            onPlayAt = viewModel::playRecentlyPlayedAt,
                            onAlbumClick = onAlbumClick,
                            onSongActions = { actionSong = it },
                            visibleCount = visibleSongCounts[key] ?: 3,
                            onSeeMore = { visibleSongCounts[key] = minOf((visibleSongCounts[key] ?: 3) + 3, 9) },
                            downloadStatuses = downloadStatuses,
                        )

                    com.sofi.music.core.model.HomeSectionType.TOP_SONGS ->
                        SectionSongs(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            songs = topSongs,
                            onPlayAt = viewModel::playTopAt,
                            onAlbumClick = onAlbumClick,
                            onSongActions = { actionSong = it },
                            visibleCount = visibleSongCounts[key] ?: 3,
                            onSeeMore = { visibleSongCounts[key] = minOf((visibleSongCounts[key] ?: 3) + 3, 9) },
                            downloadStatuses = downloadStatuses,
                        )

                    com.sofi.music.core.model.HomeSectionType.PLAYLISTS ->
                        SectionPlaylists(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            playlists = playlists,
                            onPlaylistClick = onPlaylistClick,
                            onPlay = { viewModel.playPlaylist(it) },
                            onPlaylistActions = { actionPlaylist = it },
                            onSeeAll = { onSeeAll(section.type) },
                        )

                    com.sofi.music.core.model.HomeSectionType.GENRES ->
                        SectionGenres(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            genres = genres,
                            onGenreClick = { onGenreClick(it) }
                        )

                    com.sofi.music.core.model.HomeSectionType.RANDOM_ALBUMS ->
                        SectionAlbums(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            albums = randomAlbums,
                            onAlbumClick = onAlbumClick,
                            onPlay = { id -> viewModel.playAlbum(id) },
                            onAlbumActions = { actionAlbum = it },
                            onSeeAll = { onSeeAll(section.type) },
                            downloadedAlbumIds = downloadedAlbumIds,
                        )

                    com.sofi.music.core.model.HomeSectionType.FAVORITE_SONGS ->
                        SectionSongs(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            songs = favoriteSongs,
                            onPlayAt = viewModel::playFavoritesAt,
                            onAlbumClick = onAlbumClick,
                            onSongActions = { actionSong = it },
                            visibleCount = visibleSongCounts[key] ?: 3,
                            onSeeMore = { visibleSongCounts[key] = minOf((visibleSongCounts[key] ?: 3) + 3, 9) },
                            downloadStatuses = downloadStatuses,
                        )

                    com.sofi.music.core.model.HomeSectionType.TOP_RATED ->
                        SectionSongs(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            songs = topRatedSongs,
                            onPlayAt = viewModel::playTopRatedAt,
                            onAlbumClick = onAlbumClick,
                            onSongActions = { actionSong = it },
                            visibleCount = visibleSongCounts[key] ?: 3,
                            onSeeMore = { visibleSongCounts[key] = minOf((visibleSongCounts[key] ?: 3) + 3, 9) },
                            downloadStatuses = downloadStatuses,
                        )

                    com.sofi.music.core.model.HomeSectionType.RECOMMENDED ->
                        SectionRecommended(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            songs = recommendedSongs,
                            onPlayAt = viewModel::playRecommendedAt,
                            onAlbumClick = onAlbumClick,
                            onSongActions = { actionSong = it },
                            visibleCount = visibleSongCounts[key] ?: 6,
                            onSeeMore = { visibleSongCounts[key] = minOf((visibleSongCounts[key] ?: 6) + 6, 30) },
                            onSeeAll = { onSeeAll(section.type) },
                            downloadStatuses = downloadStatuses,
                            downloadInfos = downloadInfos,
                        )

                    com.sofi.music.core.model.HomeSectionType.SMART_PLAYLISTS ->
                        SectionSmartPlaylists(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            playlists = smartPlaylists,
                            onPlay = { viewModel.playSmartPlaylist(it) },
                            onActions = { /* smart playlists managed from Playlists screen */ viewModel.playSmartPlaylist(it) },
                            onSeeAll = { onSeeAll(section.type) },
                        )

                    com.sofi.music.core.model.HomeSectionType.LOCAL_MUSIC ->
                        SectionSongs(
                            key = key,
                            adaptive = adaptive,
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            songs = localSongs,
                            onPlayAt = viewModel::playLocalAt,
                            onAlbumClick = onAlbumClick,
                            onSongActions = { actionSong = it },
                            visibleCount = visibleSongCounts[key] ?: 3,
                            onSeeMore = { visibleSongCounts[key] = minOf((visibleSongCounts[key] ?: 3) + 3, 9) },
                            downloadStatuses = downloadStatuses,
                            downloadInfos = downloadInfos,
                        )
                }
            }
        }
        }
    }

    // ---- Long-press / ⋯ action sheets ----
    actionSong?.let { song ->
        val jamAddAction = rememberJamAddAction(song.id, song.providerId)
        ActionSheet(
            visible = true,
            title = song.title,
            onDismissRequest = { actionSong = null },
            actions = listOfNotNull(jamAddAction) + listOf(
                SheetAction("Reproducir", Icons.Default.PlayArrow) { viewModel.playSong(song) },
                SheetAction(
                    if (song.isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
                    if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    tint = com.sofi.music.core.designsystem.theme.FavoriteRed,
                ) {
                    viewModel.toggleSongFavorite(song.id, !song.isFavorite)
                    actionSong = null
                },
                SheetAction("Agregar a la cola", Icons.AutoMirrored.Filled.QueueMusic) {
                    viewModel.addToQueue(song)
                },
                SheetAction("Agregar a playlist", Icons.AutoMirrored.Filled.QueueMusic) {
                    addSongTarget = song
                },
                SheetAction("Descargar", Icons.Default.Download) { onDownloadSong(song) },
                SheetAction("Ir al álbum", Icons.Default.Album, enabled = song.albumId != null) {
                    song.albumId?.let(onAlbumClick)
                },
                SheetAction("Ir al artista", Icons.Default.Person, enabled = song.artistId != null) {
                    song.artistId?.let(onArtistClick)
                },
            ),
        )
    }

    actionAlbum?.let { album ->
        ActionSheet(
            visible = true,
            title = album.name,
            onDismissRequest = { actionAlbum = null },
            actions = listOf(
                SheetAction("Ver álbum", Icons.Default.Album) { onAlbumClick(album.id) },
                SheetAction("Reproducir", Icons.Default.PlayArrow) { viewModel.playAlbum(album.id) },
                SheetAction("Reproducción aleatoria", Icons.Default.Shuffle) {
                    viewModel.playAlbum(album.id, shuffle = true)
                },
                SheetAction("Agregar a la cola", Icons.AutoMirrored.Filled.QueueMusic) {
                    viewModel.addAlbumToQueue(album.id)
                },
                SheetAction("Agregar a playlist", Icons.AutoMirrored.Filled.QueueMusic) {
                    addAlbumTarget = album
                },
                SheetAction("Descargar", Icons.Default.Download) { onDownloadAlbum(album.id) },
                SheetAction("Ir al artista", Icons.Default.Person, enabled = album.artistId != null) {
                    album.artistId?.let(onArtistClick)
                },
            ),
        )
    }

    actionArtist?.let { artist ->
        ActionSheet(
            visible = true,
            title = artist.name,
            onDismissRequest = { actionArtist = null },
            actions = listOf(
                SheetAction("Reproducir", Icons.Default.PlayArrow) { viewModel.playArtist(artist.id) },
                SheetAction("Reproducción aleatoria", Icons.Default.Shuffle) {
                    viewModel.playArtist(artist.id, shuffle = true)
                },
                SheetAction("Ir al artista", Icons.Default.Person) { onArtistClick(artist.id) },
            ),
        )
    }

    actionPlaylist?.let { playlist ->
        ActionSheet(
            visible = true,
            title = playlist.name,
            onDismissRequest = { actionPlaylist = null },
            actions = listOf(
                SheetAction("Reproducir", Icons.Default.PlayArrow) { viewModel.playPlaylist(playlist) },
                SheetAction("Reproducción aleatoria", Icons.Default.Shuffle) {
                    viewModel.playPlaylist(playlist, shuffle = true)
                },
            ),
        )
    }

    addSongTarget?.let { song ->
        ActionSheet(
            visible = true,
            title = "Agregar a playlist",
            // Dropping the picker must also drop a pending create
            // dialog, or the next open jumps straight to it.
            onDismissRequest = {
                addSongTarget = null
                showCreatePlaylist = false
            },
            actions = listOf(
                SheetAction("Crear playlist nueva", Icons.Default.Add, dismissOnClick = false) {
                    createSongTarget = song
                    addSongTarget = null
                    showCreatePlaylist = true
                }
            ) + if (playlists.isEmpty()) {
                listOf(SheetAction("No hay playlists", Icons.AutoMirrored.Filled.QueueMusic, enabled = false) {})
            } else {
                playlists.map { playlist ->
                    SheetAction(playlist.name, Icons.AutoMirrored.Filled.QueueMusic) {
                        viewModel.addToPlaylist(playlist.id, song.id)
                    }
                }
            },
        )
    }

    // Pick playlist for a whole album.
    addAlbumTarget?.let { album ->
        ActionSheet(
            visible = true,
            title = "Agregar álbum a playlist",
            // Dropping the picker must also drop a pending create
            // dialog, or the next open jumps straight to it.
            onDismissRequest = {
                addAlbumTarget = null
                showCreatePlaylist = false
            },
            actions = listOf(
                SheetAction("Crear playlist nueva", Icons.Default.Add, dismissOnClick = false) {
                    createAlbumTarget = album
                    addAlbumTarget = null
                    showCreatePlaylist = true
                }
            ) + if (playlists.isEmpty()) {
                listOf(SheetAction("No hay playlists", Icons.AutoMirrored.Filled.QueueMusic, enabled = false) {})
            } else {
                playlists.map { playlist ->
                    SheetAction(playlist.name, Icons.AutoMirrored.Filled.QueueMusic) {
                        viewModel.addAlbumToPlaylist(playlist.id, album.id)
                        addAlbumTarget = null
                    }
                }
            },
        )
    }

    // Dialog to create a new playlist and add the song/album to it.
    if (showCreatePlaylist && (createSongTarget != null || createAlbumTarget != null)) {
        val song = createSongTarget
        val album = createAlbumTarget
        val dialogAccent = LocalAccent.current
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                showCreatePlaylist = false
                createSongTarget = null
                createAlbumTarget = null
            },
            title = { Text(if (album != null) "Nueva playlist con el álbum" else "Crear playlist nueva") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Nombre de la playlist") },
                    singleLine = true,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    if (newPlaylistName.isNotBlank()) {
                        val name = newPlaylistName.trim()
                        if (album != null) {
                            viewModel.createPlaylistWithAlbum(name, album.id)
                            createAlbumTarget = null
                        } else {
                            song?.let { viewModel.createPlaylistWithSong(name, it.id) }
                            createSongTarget = null
                        }
                        newPlaylistName = ""
                        showCreatePlaylist = false
                    }
                }) { Text("Crear", color = dialogAccent) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showCreatePlaylist = false
                    createSongTarget = null
                    createAlbumTarget = null
                    newPlaylistName = ""
                }) { Text("Cancelar") }
            },
        )
    }
}

private fun rememberContinue(songs: List<Song>): List<Song> = songs

/**
 * Small helper that emits one LazyColumn item. Sections render several items,
 * so this keeps the builder readable.
 */
internal fun androidx.compose.foundation.lazy.LazyListScope.sectionItem(
    key: String,
    content: @Composable () -> Unit,
) {
    item(key = key) { content() }
}
