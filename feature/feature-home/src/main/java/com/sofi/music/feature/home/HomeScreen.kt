package com.sofi.music.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.ActionSheet
import com.sofi.music.core.designsystem.components.SheetAction
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.GlassPresets
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.components.SectionHeader
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.Genre
import com.sofi.music.core.model.DownloadStatus
import com.sofi.music.core.model.HomeSectionStyle
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.core.ui.components.DownloadBadge
import com.sofi.music.core.providers.DownloadRepository.DownloadInfo
import com.sofi.music.core.model.DownloadKind
import com.sofi.music.core.ui.components.OfflineNotice
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton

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
    val featured by viewModel.featuredAlbum.collectAsStateWithLifecycle()
    val config by viewModel.homeConfig.collectAsStateWithLifecycle()
    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val bottomPadding = LocalPlayerBottomPadding.current
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val noProviders = providers.isEmpty()
    var actionAlbum by remember { mutableStateOf<Album?>(null) }
    var actionArtist by remember { mutableStateOf<Artist?>(null) }
    var actionSong by remember { mutableStateOf<Song?>(null) }
    var actionPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var addSongTarget by remember { mutableStateOf<Song?>(null) }
    var addAlbumTarget by remember { mutableStateOf<Album?>(null) }
    // Sheet targets are cleared on dismiss; the create dialog keeps its own.
    var createSongTarget by remember { mutableStateOf<Song?>(null) }
    var createAlbumTarget by remember { mutableStateOf<Album?>(null) }
    // P0-25: per-section visible count for lazy "Ver más".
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

            // Fase D: offline banner with a shortcut to the downloads manager.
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

            // Fase D: nothing downloaded yet — point the user at Downloads.
            if (effectiveOffline && recentlyAdded.isEmpty() && topSongs.isEmpty() &&
                favoriteSongs.isEmpty() && playlists.isEmpty() && genres.isEmpty() &&
                featured == null && localSongs.isEmpty()
            ) {
                item(key = "offline_empty") {
                    // Simple inline offline-empty state (Fase D).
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

            // P0-8: when no providers configured, show prominent "Add music +" card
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
                        featured?.let { album ->
                            item(key = "h-$key") { SectionHeader(title = section.type.title, onSeeAll = { onSeeAll(section.type) }) }
                            item(key = "c-$key") {
                                AlbumBanner(
                                    album = album,
                                    onClick = { onAlbumClick(album.id) },
                                    onPlay = viewModel::playFeatured,
                                )
                            }
                        }
                    }

                    com.sofi.music.core.model.HomeSectionType.CONTINUE_LISTENING ->
                        SectionSongs(
                            key = key,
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
                            title = section.type.title,
                            style = section.style,
                            size = section.size,
                            genres = genres,
                            onGenreClick = { onGenreClick(it) }
                        )

                    com.sofi.music.core.model.HomeSectionType.RANDOM_ALBUMS ->
                        SectionAlbums(
                            key = key,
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

                    com.sofi.music.core.model.HomeSectionType.LOCAL_MUSIC ->
                        SectionSongs(
                            key = key,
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

    // ---- Long-press / ⋯ action sheets (R2-5) ----
    actionSong?.let { song ->
        ActionSheet(
            visible = true,
            title = song.title,
            onDismissRequest = { actionSong = null },
            actions = listOf(
                SheetAction("Reproducir", Icons.Default.PlayArrow) { viewModel.playSong(song) },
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
            // P0-62: dropping the picker must also drop a pending create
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

    // P0-27: pick playlist for a whole album.
    addAlbumTarget?.let { album ->
        ActionSheet(
            visible = true,
            title = "Agregar álbum a playlist",
            // P0-62: dropping the picker must also drop a pending create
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

    // P0-13 / P0-27: dialog to create a new playlist and add the song/album to it.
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

// ---------------------------------------------------------------------------
// Header
// ---------------------------------------------------------------------------

@Composable
private fun HomeHeader(
    greeting: String,
    userName: String?,
    offline: Boolean,
    onToggleOffline: () -> Unit,
    onSearch: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                greeting,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
            Text(
                userName?.take(18) ?: "there",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Fase D: quick offline toggle (mirrors Settings → Conexión).
        GlassIconButton(
            icon = if (offline) Icons.Default.CloudOff else Icons.Default.Cloud,
            contentDescription = "Modo offline",
            onClick = onToggleOffline,
            size = 42,
            filled = offline,
        )
        Spacer(Modifier.width(8.dp))
        // Editor moved to Settings → "Página de inicio" (R2-9).
        GlassIconButton(
            icon = Icons.Default.Search,
            contentDescription = "Search",
            onClick = onSearch,
            size = 42,
        )
    }
}

// ---------------------------------------------------------------------------
// Sections
// ---------------------------------------------------------------------------

private fun androidx.compose.foundation.lazy.LazyListScope.SectionAlbums(
    key: String,
    title: String,
    style: HomeSectionStyle,
    size: com.sofi.music.core.model.HomeSectionSize,
    albums: List<Album>,
    onAlbumClick: (String) -> Unit,
    onPlay: (String) -> Unit,
    onAlbumActions: (Album) -> Unit,
    onSeeAll: (() -> Unit)? = null,
    downloadedAlbumIds: Set<String> = emptySet(),
) {
    // P0-14: hide empty sections completely (product decision).
    // Only show when there's data; user-enabled state is checked by the caller.
    if (albums.isEmpty()) return
    when (style) {
        HomeSectionStyle.BANNER -> {
            // First album as a wide banner, the rest as a carousel.
            sectionItem(key) { SectionHeader(title = title, onSeeAll = onSeeAll) }
            sectionItem(key = "$key-banner") {
                AlbumBanner(
                    album = albums.first(),
                    onClick = { onAlbumClick(albums.first().id) },
                    onPlay = { onPlay(albums.first().id) },
                )
            }
            val rest = albums.drop(1)
            if (rest.isNotEmpty()) {
                sectionItem(key = "$key-carousel") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(rest, key = { it.id }) { album ->
                            AlbumCard(
                                album = album,
                                modifier = Modifier.width(size.cardWidthDp.dp),
                                onClick = { onAlbumClick(album.id) },
                                onPlay = { onPlay(album.id) },
                                onActions = { onAlbumActions(album) },
                                downloaded = album.id in downloadedAlbumIds,
                            )
                        }
                    }
                }
            }
        }

        HomeSectionStyle.CAROUSEL -> {
            sectionItem(key) { SectionHeader(title = title, onSeeAll = onSeeAll) }
            sectionItem(key = "$key-row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(albums, key = { it.id }) { album ->
                        AlbumCard(
                            album = album,
                            modifier = Modifier.width(size.cardWidthDp.dp),
                            onClick = { onAlbumClick(album.id) },
                            onPlay = { onPlay(album.id) },
                            onActions = { onAlbumActions(album) },
                            downloaded = album.id in downloadedAlbumIds,
                        )
                    }
                }
            }
        }

        HomeSectionStyle.GRID -> {
            sectionItem(key) { SectionHeader(title = title, onSeeAll = onSeeAll) }
            sectionItem(key = "$key-grid") {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    albums.take(6).chunked(size.gridColumns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEach { album ->
                                AlbumCard(
                                    album = album,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onAlbumClick(album.id) },
                                    onPlay = { onPlay(album.id) },
                                    onActions = { onAlbumActions(album) },
                                    downloaded = album.id in downloadedAlbumIds,
                                )
                            }
                            repeat(size.gridColumns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }

        HomeSectionStyle.WIDE -> {
            sectionItem(key) { SectionHeader(title = title, onSeeAll = onSeeAll) }
            sectionItem(key = "$key-wide") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(albums, key = { it.id }) { album ->
                        WideMediaCard(
                            title = album.name,
                            subtitle = album.artist,
                            coverUrl = album.coverArtUrl,
                            widthDp = (size.cardWidthDp * 1.7f).toInt().coerceAtMost(300),
                            onClick = { onAlbumClick(album.id) },
                            onPlay = { onPlay(album.id) },
                            onActions = { onAlbumActions(album) },
                        )
                    }
                }
            }
        }

        HomeSectionStyle.ROUND, HomeSectionStyle.LIST -> {
            sectionItem(key) { SectionHeader(title = title, onSeeAll = onSeeAll) }
            albums.take(8).forEach { album ->
                sectionItem(key = "$key-${album.id}") {
                    AlbumRow(
                        album = album,
                        onClick = { onAlbumClick(album.id) },
                        onPlay = { onPlay(album.id) },
                        onActions = { onAlbumActions(album) },
                        coverSizeDp = size.rowCoverDp,
                        downloaded = album.id in downloadedAlbumIds,
                    )
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.SectionArtists(
    key: String,
    title: String,
    style: HomeSectionStyle,
    size: com.sofi.music.core.model.HomeSectionSize,
    artists: List<Artist>,
    onArtistClick: (String) -> Unit,
    onPlay: (String) -> Unit,
    onArtistActions: (Artist) -> Unit,
) {
    // P0-14: hide empty sections completely.
    if (artists.isEmpty()) return
    sectionItem(key) { SectionHeader(title = title) }
    when (style) {
        HomeSectionStyle.ROUND -> sectionItem(key = "$key-round") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                items(artists, key = { it.id }) { artist ->
                    ArtistCircleCard(
                        artist = artist,
                        onClick = { onArtistClick(artist.id) },
                        onPlay = { onPlay(artist.id) },
                        onActions = { onArtistActions(artist) },
                        bubbleSizeDp = size.circleDp,
                    )
                }
            }
        }

        HomeSectionStyle.CAROUSEL, HomeSectionStyle.WIDE -> sectionItem(key = "$key-wide") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(artists, key = { it.id }) { artist ->
                    WideArtistCard(
                        artist = artist,
                        onClick = { onArtistClick(artist.id) },
                        onPlay = { onPlay(artist.id) },
                        onActions = { onArtistActions(artist) },
                    )
                }
            }
        }

        else -> artists.take(8).forEach { artist ->
            sectionItem(key = "$key-${artist.id}") {
                ArtistRow(
                    artist = artist,
                    onClick = { onArtistClick(artist.id) },
                    onPlay = { onPlay(artist.id) },
                    onActions = { onArtistActions(artist) },
                    coverSizeDp = size.rowCoverDp,
                )
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.SectionSongs(
    key: String,
    title: String,
    style: HomeSectionStyle,
    size: com.sofi.music.core.model.HomeSectionSize,
    songs: List<Song>,
    onPlayAt: (Int) -> Unit,
    onAlbumClick: (String) -> Unit,
    onSongActions: (Song) -> Unit,
    visibleCount: Int = 5,
    onSeeMore: (() -> Unit)? = null,
    downloadStatuses: Map<String, DownloadStatus> = emptyMap(),
    downloadInfos: Map<String, com.sofi.music.core.providers.DownloadRepository.DownloadInfo> = emptyMap(),
) {
    // P0-14: hide empty sections completely.
    if (songs.isEmpty()) return
    sectionItem(key) { SectionHeader(title = title) }
    if (style == HomeSectionStyle.WIDE) {
        sectionItem(key = "$key-wide") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(songs.take(visibleCount), key = { it.id }) { song ->
                    WideMediaCard(
                        title = song.title,
                        subtitle = song.artist,
                        coverUrl = song.coverArtUrl,
                        widthDp = (size.cardWidthDp * 1.7f).toInt().coerceAtMost(300),
                        onClick = { onPlayAt(songs.indexOf(song)) },
                        onPlay = { onPlayAt(songs.indexOf(song)) },
                        onActions = { onSongActions(song) },
                    )
                }
            }
        }
    } else if (style == HomeSectionStyle.CAROUSEL) {
        sectionItem(key = "$key-row") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(songs.take(visibleCount), key = { it.id }) { song ->
                    Box {
                        SongCard(
                            song = song,
                            onPlay = { onPlayAt(songs.indexOf(song)) },
                            onActions = { onSongActions(song) },
                            widthDp = size.cardWidthDp,
                        )
                        val info = downloadInfos[song.id]
                        DownloadBadge(
                            status = info?.status ?: downloadStatuses[song.id],
                            kind = info?.kind,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                        )
                    }
                }
            }
        }
    } else {
        songs.take(visibleCount).forEach { song ->
            sectionItem(key = "$key-${song.id}") {
                val rowInfo = downloadInfos[song.id]
                SongRow(
                    song = song,
                    onPlay = { onPlayAt(songs.indexOf(song)) },
                    onActions = { onSongActions(song) },
                    coverSizeDp = size.rowCoverDp,
                    downloadStatus = rowInfo?.status ?: downloadStatuses[song.id],
                    downloadKind = rowInfo?.kind,
                )
            }
        }
        // P0-25: small "Ver más" legend that lazily reveals more rows inline.
        if (songs.size > visibleCount && onSeeMore != null) {
            sectionItem(key = "$key-more") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSeeMore() }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Ver más",
                        style = MaterialTheme.typography.labelLarge,
                        color = LocalAccent.current,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = LocalAccent.current,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.SectionPlaylists(
    key: String,
    title: String,
    style: HomeSectionStyle,
    size: com.sofi.music.core.model.HomeSectionSize,
    playlists: List<Playlist>,
    onPlaylistClick: (String) -> Unit,
    onPlay: (Playlist) -> Unit,
    onPlaylistActions: (Playlist) -> Unit,
    onSeeAll: (() -> Unit)? = null,
) {
    // P0-14: hide empty sections completely.
    if (playlists.isEmpty()) return
    sectionItem(key) { SectionHeader(title = title, onSeeAll = onSeeAll) }
    when (style) {
        HomeSectionStyle.GRID -> sectionItem(key = "$key-grid") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                playlists.take(6).chunked(size.gridColumns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { playlist ->
                            PlaylistCard(
                                playlist = playlist,
                                modifier = Modifier.weight(1f),
                                onClick = { onPlaylistClick(playlist.id) },
                                onPlay = { onPlay(playlist) },
                                onActions = { onPlaylistActions(playlist) },
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        HomeSectionStyle.LIST -> playlists.take(8).forEach { playlist ->
            sectionItem(key = "$key-${playlist.id}") {
                PlaylistRow(
                    playlist = playlist,
                    onClick = { onPlaylistClick(playlist.id) },
                    onPlay = { onPlay(playlist) },
                    onActions = { onPlaylistActions(playlist) },
                    coverSizeDp = size.rowCoverDp,
                )
            }
        }

        HomeSectionStyle.WIDE -> sectionItem(key = "$key-wide") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    WideMediaCard(
                        title = playlist.name,
                        subtitle = "${playlist.songCount} canciones",
                        coverUrl = playlist.coverArtUrl,
                        widthDp = (size.cardWidthDp * 1.7f).toInt().coerceAtMost(300),
                        onClick = { onPlaylistClick(playlist.id) },
                        onPlay = { onPlay(playlist) },
                        onActions = { onPlaylistActions(playlist) },
                    )
                }
            }
        }

        else -> sectionItem(key = "$key-row") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    PlaylistCard(
                        playlist = playlist,
                        modifier = Modifier.width(size.cardWidthDp.dp),
                        onClick = { onPlaylistClick(playlist.id) },
                        onPlay = { onPlay(playlist) },
                        onActions = { onPlaylistActions(playlist) },
                    )
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.SectionGenres(
    key: String,
    title: String,
    style: HomeSectionStyle,
    size: com.sofi.music.core.model.HomeSectionSize,
    genres: List<Genre>,
    onGenreClick: (Genre) -> Unit = {},
) {
    // P0-14: hide empty sections completely.
    if (genres.isEmpty()) return
    sectionItem(key) { SectionHeader(title = title) }
    when (style) {
        HomeSectionStyle.GRID -> sectionItem(key = "$key-grid") {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                genres.take(8).chunked(size.gridColumns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { genre -> GenreTile(genre, Modifier.weight(1f), onGenreClick) }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        HomeSectionStyle.CAROUSEL -> sectionItem(key = "$key-row") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(genres, key = { it.name }) { genre ->
                    GenreTile(genre, Modifier.width(size.cardWidthDp.dp), onGenreClick)
                }
            }
        }

        else -> genres.take(8).forEach { genre ->
            sectionItem(key = "$key-${genre.name}") { GenreRow(genre, onGenreClick) }
        }
    }
}

// ---------------------------------------------------------------------------
// Cards
// ---------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumCard(
    album: Album,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    downloaded: Boolean = false,
) {
    val colors = LocalBaseThemeColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onActions,
            ),
    ) {
        Box {
            ArtworkPlayable(
                coverUrl = album.coverArtUrl,
                title = album.name,
                onPlay = onPlay,
            )
            if (downloaded) {
                DownloadBadge(
                    status = DownloadStatus.COMPLETED,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            album.name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            album.artist,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AlbumBanner(
    album: Album,
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    val accent = LocalAccent.current
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .aspectRatio(1.55f)
            .clickable(onClick = onClick),
    ) {
        CoverImage(
            url = album.coverArtUrl,
            contentDescription = album.name,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp)),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.35f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.78f),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                "Para ti",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.75f),
            )
            Text(
                album.name,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${album.artist} · ${album.songCount} canciones",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 1,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    "Reproducir álbum",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtistCircleCard(
    artist: Artist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    bubbleSizeDp: Int = 104,
) {
    val colors = LocalBaseThemeColors.current
    Column(
        modifier = Modifier
            .width(bubbleSizeDp.dp)
            .combinedClickable(onClick = onClick, onLongClick = onActions),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CoverImage(
            url = artist.coverArtUrl ?: artist.imageUrl,
            contentDescription = artist.name,
            modifier = Modifier
                .size((bubbleSizeDp - 8).dp)
                .clip(CircleShape),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            artist.name,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WideArtistCard(
    artist: Artist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(220.dp)
            .height(108.dp)
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = onActions),
    ) {
        CoverImage(
            url = artist.coverArtUrl ?: artist.imageUrl,
            contentDescription = artist.name,
            modifier = Modifier.fillMaxSize(),
            cornerRadius = 20,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                    ),
                ),
        )
        Text(
            artist.name,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumRow(
    album: Album,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    coverSizeDp: Int = 52,
    downloaded: Boolean = false,
) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onActions)
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = album.coverArtUrl,
            contentDescription = album.name,
            modifier = Modifier
                .size(coverSizeDp.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        if (downloaded) DownloadBadge(status = DownloadStatus.COMPLETED)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                album.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${album.artist} · ${album.songCount} canciones",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtistRow(
    artist: Artist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    coverSizeDp: Int = 52,
) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onActions)
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = artist.coverArtUrl ?: artist.imageUrl,
            contentDescription = artist.name,
            modifier = Modifier
                .size(coverSizeDp.dp)
                .clip(CircleShape),
            cornerRadius = 26,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                artist.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${artist.albumCount} álbumes",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongRow(
    song: Song,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    coverSizeDp: Int = 48,
    downloadStatus: DownloadStatus? = null,
    downloadKind: DownloadKind? = null,
) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onPlay, onLongClick = onActions)
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = song.coverArtUrl,
            contentDescription = null,
            modifier = Modifier
                .size(coverSizeDp.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            formatDuration(song.duration),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Spacer(Modifier.width(8.dp))
        DownloadBadge(status = downloadStatus, kind = downloadKind)
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = onActions) {
            Icon(Icons.Default.MoreVert, "Más acciones", tint = colors.textSecondary)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongCard(
    song: Song,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    widthDp: Int = 150,
) {
    val colors = LocalBaseThemeColors.current
    Column(
        modifier = Modifier
            .width(widthDp.dp)
            .combinedClickable(onClick = onPlay, onLongClick = onActions),
    ) {
        ArtworkPlayable(coverUrl = song.coverArtUrl, title = song.title, onPlay = onPlay)
        Spacer(Modifier.height(8.dp))
        Text(
            song.title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            song.artist,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistCard(
    playlist: Playlist,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onActions),
    ) {
        ArtworkPlayable(coverUrl = playlist.coverArtUrl, title = playlist.name, onPlay = onPlay)
        Spacer(Modifier.height(8.dp))
        Text(
            playlist.name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "${playlist.songCount} canciones",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
    coverSizeDp: Int = 52,
) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onActions)
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = playlist.coverArtUrl,
            contentDescription = playlist.name,
            modifier = Modifier
                .size(coverSizeDp.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                playlist.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${playlist.songCount} canciones",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        IconButton(onClick = onActions) {
            Icon(Icons.Default.MoreVert, "Más acciones", tint = colors.textSecondary)
        }
    }
}

@Composable
private fun GenreTile(genre: Genre, modifier: Modifier = Modifier, onClick: (Genre) -> Unit = {}) {
    val colors = LocalBaseThemeColors.current
    GlassSurface(modifier = modifier.clickable(onClick = { onClick(genre) })) {
        Column(Modifier.padding(16.dp)) {
            Text(
                genre.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${genre.songCount} canciones",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun GenreRow(genre: Genre, onGenreClick: (Genre) -> Unit = {}) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            genre.name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${genre.songCount}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

/** Square artwork with a floating play affordance (Symfonium-style cards). */
@Composable
private fun ArtworkPlayable(
    coverUrl: String?,
    title: String,
    onPlay: () -> Unit,
) {
    val accent = LocalAccent.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp)),
    ) {
        CoverImage(
            url = coverUrl,
            contentDescription = title,
            modifier = Modifier.fillMaxSize(),
            cornerRadius = 18,
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = "Reproducir",
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * P0-48: wide (landscape) card with artwork, gradient scrim and overlaid
 * title/subtitle — the Symfonium "Continuar escuchando" look.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WideMediaCard(
    title: String,
    subtitle: String,
    coverUrl: String?,
    widthDp: Int,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onActions: () -> Unit,
) {
    val accent = LocalAccent.current
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .height((widthDp * 0.56f).dp)
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onActions),
    ) {
        CoverImage(
            url = coverUrl,
            contentDescription = title,
            modifier = Modifier.fillMaxSize(),
            cornerRadius = 18,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.30f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.80f),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = "Reproducir",
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0) return ""
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

/**
 * Small helper that emits one LazyColumn item. Sections render several items,
 * so this keeps the builder readable.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.sectionItem(
    key: String,
    content: @Composable () -> Unit,
) {
    item(key = key) { content() }
}

/** P0-8: "Add music +" card shown when no providers are configured. */
@Composable
private fun AddMusicCard(
    onClick: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .background(
                Color.White.copy(alpha = 0.06f),
                androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            )
            .border(
                1.dp,
                Color.White.copy(alpha = 0.12f),
                androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(40.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Agregar música +",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Conecta un servidor o tu biblioteca local para comenzar.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}
