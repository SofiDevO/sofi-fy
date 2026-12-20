package com.sofi.music.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.DownloadKind
import com.sofi.music.core.model.DownloadStatus
import com.sofi.music.core.model.GridSize
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.ViewMode
import com.sofi.music.core.designsystem.components.ActionSheet
import com.sofi.music.core.designsystem.components.SheetAction
import com.sofi.music.core.designsystem.components.GlassChip
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.GlassPresets
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.core.ui.components.DownloadBadge
import com.sofi.music.provider.api.MusicFolder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onBack: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onDownloadsClick: () -> Unit = {},
    onPlaylistsClick: () -> Unit = {},
    onDownloadSong: (Song) -> Unit = {},
    onDownloadAlbum: (String) -> Unit = {},
    onGenreClick: (String) -> Unit = {},
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val message by remember { derivedStateOf { uiState.message } }
    LaunchedEffect(message) {
        if (message != null) {
            kotlinx.coroutines.delay(3_000)
            viewModel.clearMessage()
        }
    }
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val downloadStatuses by viewModel.downloadStatuses.collectAsStateWithLifecycle()
    val downloadInfos by viewModel.downloadInfos.collectAsStateWithLifecycle()
    val downloadedAlbumIds by viewModel.downloadedAlbumIds.collectAsStateWithLifecycle()
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val playlistsForSheet by viewModel.playlistsForSheet.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val selectedFolderId by viewModel.selectedFolderId.collectAsStateWithLifecycle()
    val bottomPadding = LocalPlayerBottomPadding.current
    var actionSong by remember { mutableStateOf<Song?>(null) }
    var actionAlbum by remember { mutableStateOf<Album?>(null) }
    var addSongTarget by remember { mutableStateOf<Song?>(null) }
    var addAlbumTarget by remember { mutableStateOf<Album?>(null) }
    // The sheet clears its target on dismiss; the dialog keeps its own so the
    // FIRST tap on "Crear playlist nueva" opens the name input.
    var createSongTarget by remember { mutableStateOf<Song?>(null) }
    var createAlbumTarget by remember { mutableStateOf<Album?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    // P1-12: two-level navigation — categories landing (null) vs content of a
    // category (non-null). P1-21: saved per destination, so returning from a
    // genre/album/artist detail (or switching tabs) restores the category
    // instead of jumping back to "My Library". Stored as a name to keep the
    // saver trivial (no enum serialization concerns).
    var selectedCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCategory = remember(selectedCategoryName) {
        selectedCategoryName?.let { name ->
            runCatching { LibraryCategory.valueOf(name) }.getOrNull()
        }
    }

    // Intercept system back: return to categories instead of leaving the screen
    BackHandler(enabled = selectedCategory != null) {
        selectedCategoryName = null
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = {
            uiState.message?.let { msg ->
                Snackbar(
                    modifier = Modifier.padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 16.dp,
                        bottom = bottomPadding + 16.dp,
                    ),
                ) { Text(msg) }
            }
        },
    ) { padding ->
        if (selectedCategory == null) {
            // ---- Level 1: Categories landing (P1-12) ----
            LibraryCategories(
                modifier = Modifier.fillMaxSize().padding(padding),
                onCategoryClick = { selectedCategoryName = it.name },
                onDownloadsClick = onDownloadsClick,
                onPlaylistsClick = onPlaylistsClick,
                albumsCount = albums.size,
                artistsCount = artists.size,
                genresCount = genres.size,
                songsCount = songs.size,
                playlistsCount = playlists.size,
                librariesCount = folders.size,
                bottomPadding = bottomPadding,
            )
        } else {
            // ---- Level 2: Content of the selected category ----
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                // Top bar: back + category title
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = { selectedCategoryName = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = selectedCategory!!.label,
                        style = MaterialTheme.typography.headlineMedium,
                        color = LocalBaseThemeColors.current.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // La vista de cada categoría es fija: no hay toggle Grid/List.
                        GlassIconButton(
                            icon = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = "Cycle sort (${uiState.sort.name})",
                            onClick = viewModel::cycleSort,
                            size = 38,
                        )
                        GlassIconButton(
                            icon = Icons.Default.Refresh,
                            contentDescription = "Sync",
                            onClick = { viewModel.sync() },
                            size = 38,
                            filled = uiState.isSyncing,
                        )
                    }
                }

                // Source filter chips
                if (uiState.providers.size > 1) {
                    val labels = listOf<Pair<String, String?>>("All" to null) +
                        uiState.providers.map { it.name to it.id }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(labels, key = { it.second ?: "ALL" }) { (label, id) ->
                            GlassChip(
                                label = label,
                                selected = id == uiState.activeProviderId,
                                onClick = { viewModel.setProviderFilter(id) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Spacer(modifier = Modifier.height(12.dp))

                PullToRefreshBox(
                    isRefreshing = uiState.isSyncing,
                    onRefresh = { viewModel.sync() },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when (selectedCategory) {
                        LibraryCategory.ALBUMS -> AlbumGrid(
                            albums = albums,
                            gridSize = uiState.gridSize,
                            bottomPadding = bottomPadding,
                            onClick = onAlbumClick,
                            onActions = { actionAlbum = it },
                            downloadedAlbumIds = downloadedAlbumIds,
                        )
                        LibraryCategory.ARTISTS -> ArtistList(
                            artists = artists,
                            bottomPadding = bottomPadding,
                            onClick = onArtistClick,
                        )
                        LibraryCategory.SONGS -> SongList(
                            songs = songs,
                            bottomPadding = bottomPadding,
                            nowPlayingTrackId = nowPlaying?.trackId,
                            onPlayAt = { index -> viewModel.playSongs(songs, index) },
                            onActions = { actionSong = it },
                            onFavorite = { song, fav -> viewModel.toggleSongFavorite(song.id, fav) },
                            downloadStatuses = downloadStatuses,
                            downloadInfos = downloadInfos,
                        )
                        LibraryCategory.GENRES -> GenreList(
                            genres = genres,
                            bottomPadding = bottomPadding,
                            onGenreClick = { genre -> onGenreClick(genre.name) }
                        )
                        LibraryCategory.PLAYLISTS -> {
                            // Navigate to dedicated playlists screen instead of inline content
                            Box(modifier = Modifier.fillMaxSize()) {
                                Text(
                                    text = "Playlists",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = LocalBaseThemeColors.current.textSecondary,
                                )
                            }
                        }
                        LibraryCategory.LIBRARIES -> FolderList(
                            folders = folders,
                            selectedId = selectedFolderId,
                            onSelect = viewModel::selectFolder,
                            bottomPadding = bottomPadding,
                        )
                        else -> Unit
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
                SheetAction("Reproducir", Icons.Default.PlayArrow) {
                    viewModel.playSongs(listOf(song), 0)
                },
                SheetAction("Agregar a la cola", Icons.AutoMirrored.Filled.QueueMusic) {
                    viewModel.addToQueue(song)
                },
                SheetAction("Agregar a playlist", Icons.AutoMirrored.Filled.QueueMusic) {
                    addSongTarget = song
                },
                SheetAction("Descargar", Icons.Default.Download) { onDownloadSong(song) },
                // P1-17: radio seeded by this track (local fallback, never dead).
                SheetAction("Iniciar radio", Icons.Default.Radio) {
                    viewModel.startSongRadio(song)
                    actionSong = null
                },
                SheetAction(
                    "Ir al álbum",
                    Icons.Default.Album,
                    enabled = song.albumId != null,
                ) { song.albumId?.let(onAlbumClick) },
                SheetAction(
                    "Ir al artista",
                    Icons.Default.Person,
                    enabled = song.artistId != null,
                ) { song.artistId?.let(onArtistClick) },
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
                // P1-17: radio seeded by this album.
                SheetAction("Iniciar radio", Icons.Default.Radio) {
                    viewModel.startAlbumRadio(album.id)
                    actionAlbum = null
                },
                SheetAction(
                    "Ir al artista",
                    Icons.Default.Person,
                    enabled = album.artistId != null,
                ) { album.artistId?.let(onArtistClick) },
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
            ) + if (playlistsForSheet.isEmpty()) {
                listOf(SheetAction("No hay playlists", Icons.AutoMirrored.Filled.QueueMusic, enabled = false) {})
            } else {
                playlistsForSheet.map { playlist ->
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
            ) + if (playlistsForSheet.isEmpty()) {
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

// ---------------------------------------------------------------------------
// Level 1: Categories landing grid (P1-12)
// ---------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryCategories(
    modifier: Modifier = Modifier,
    onCategoryClick: (LibraryCategory) -> Unit,
    onDownloadsClick: () -> Unit = {},
    onPlaylistsClick: () -> Unit = {},
    albumsCount: Int,
    artistsCount: Int,
    genresCount: Int,
    songsCount: Int,
    playlistsCount: Int,
    librariesCount: Int,
    bottomPadding: Dp = 0.dp,
) {
    val colors = LocalBaseThemeColors.current

    Column(modifier = modifier) {
        Text(
            text = "My Library",
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 12.dp),
        )

        // Downloads has its own screen; surface it here instead of inside
        // every category toolbar where it read as "download this item".
        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            GlassChip(
                label = "Descargas",
                selected = false,
                onClick = onDownloadsClick,
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                CategoryCard(
                    category = LibraryCategory.ALBUMS,
                    label = LibraryCategory.ALBUMS.label,
                    subtitle = "Álbumes · $albumsCount",
                    onClick = { onCategoryClick(LibraryCategory.ALBUMS) },
                )
            }
            item {
                CategoryCard(
                    category = LibraryCategory.ARTISTS,
                    label = LibraryCategory.ARTISTS.label,
                    subtitle = "Artistas · $artistsCount",
                    onClick = { onCategoryClick(LibraryCategory.ARTISTS) },
                )
            }
            item {
                CategoryCard(
                    category = LibraryCategory.GENRES,
                    label = LibraryCategory.GENRES.label,
                    subtitle = "Géneros · $genresCount",
                    onClick = { onCategoryClick(LibraryCategory.GENRES) },
                )
            }
            item {
                CategoryCard(
                    category = LibraryCategory.SONGS,
                    label = LibraryCategory.SONGS.label,
                    subtitle = "Pistas · $songsCount",
                    onClick = { onCategoryClick(LibraryCategory.SONGS) },
                )
            }
            item {
                CategoryCard(
                    category = LibraryCategory.PLAYLISTS,
                    label = LibraryCategory.PLAYLISTS.label,
                    subtitle = "Listas · $playlistsCount",
                    onClick = onPlaylistsClick,
                )
            }
            item {
                CategoryCard(
                    category = LibraryCategory.LIBRARIES,
                    label = LibraryCategory.LIBRARIES.label,
                    subtitle = "Bibliotecas · $librariesCount",
                    onClick = { onCategoryClick(LibraryCategory.LIBRARIES) },
                )
            }
        }
    }
}

@Composable
private fun CategoryCard(
    category: LibraryCategory,
    label: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val icon = when (category) {
        LibraryCategory.ALBUMS -> Icons.Default.Album
        LibraryCategory.ARTISTS -> Icons.Default.Person
        LibraryCategory.GENRES -> Icons.Default.Palette
        LibraryCategory.SONGS -> Icons.Default.MusicNote
        LibraryCategory.PLAYLISTS -> Icons.AutoMirrored.Filled.QueueMusic
        LibraryCategory.LIBRARIES -> Icons.Default.Folder
    }
    GlassSurface(
        style = GlassPresets.Card,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.85f)
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = LocalAccent.current,
                modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Existing content components (unchanged)
// ---------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumGrid(
    albums: List<Album>,
    gridSize: GridSize,
    bottomPadding: Dp,
    onClick: (String) -> Unit,
    onActions: (Album) -> Unit,
    downloadedAlbumIds: Set<String> = emptySet(),
) {
    // Rediseño: siempre 2 columnas → cards más grandes, mismo tamaño de texto.
    val columns = 2
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(albums, key = { it.id }) { album ->
            // P0-45: same minimalist card language as the Home carousels —
            // square cover with rounded corners + title/artist, no glass box.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onClick(album.id) },
                        onLongClick = { onActions(album) },
                    ),
            ) {
                Box {
                    CoverImage(
                        url = album.coverArtUrl,
                        contentDescription = album.name,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .border(width = 6.dp, color = MaterialTheme.colorScheme.outline),
                        cornerRadius = 18,
                    )
                    if (album.id in downloadedAlbumIds) {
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = LocalBaseThemeColors.current.textPrimary,
                )
                Text(
                    album.artist,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = LocalBaseThemeColors.current.textSecondary,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumList(
    albums: List<Album>,
    bottomPadding: Dp,
    onClick: (String) -> Unit,
    onActions: (Album) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(albums, key = { it.id }) { album ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onClick(album.id) },
                        onLongClick = { onActions(album) },
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(
                    url = album.coverArtUrl,
                    contentDescription = album.name,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        album.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = LocalBaseThemeColors.current.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${album.artist} · ${album.songCount} songs",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBaseThemeColors.current.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistList(artists: List<Artist>, bottomPadding: Dp, onClick: (String) -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(artists, key = { it.id }) { artist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClick(artist.id) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (artist.coverArtUrl != null) {
                        CoverImage(
                            url = artist.coverArtUrl,
                            contentDescription = artist.name,
                            modifier = Modifier.size(52.dp),
                            cornerRadius = 26,
                        )
                    } else {
                        Icon(Icons.Default.Person, null, tint = LocalBaseThemeColors.current.textSecondary)
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        artist.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = LocalBaseThemeColors.current.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${artist.albumCount} albums",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBaseThemeColors.current.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongGrid(
    songs: List<Song>,
    bottomPadding: Dp,
    onPlayAt: (Int) -> Unit,
    onActions: (Song) -> Unit,
    onDownload: (Song) -> Unit = {},
    downloadStatuses: Map<String, DownloadStatus> = emptyMap(),
    downloadInfos: Map<String, com.sofi.music.core.providers.DownloadRepository.DownloadInfo> = emptyMap(),
) {
    val colors = LocalBaseThemeColors.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 132.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(songs, key = { _, s -> s.id }) { index, song ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onPlayAt(index) },
                        onLongClick = { onActions(song) },
                    ),
            ) {
                Box {
                    CoverImage(
                        url = song.coverArtUrl,
                        contentDescription = song.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(18.dp)),
                        cornerRadius = 18,
                    )
                    val info = downloadInfos[song.id]
                    val status = info?.status ?: downloadStatuses[song.id]
                    status?.let {
                        DownloadBadge(
                            status = it,
                            kind = info?.kind,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                        )
                    }
                    IconButton(
                        onClick = { onDownload(song) },
                        modifier = Modifier.align(Alignment.BottomEnd),
                    ) {
                        Icon(
                            Icons.Default.Download,
                            "Descargar ${song.title}",
                            tint = LocalAccent.current,
                        )
                    }
                }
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
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongList(
    songs: List<Song>,
    bottomPadding: Dp,
    onPlayAt: (Int) -> Unit,
    onActions: (Song) -> Unit,
    nowPlayingTrackId: String? = null,
    onFavorite: (Song, Boolean) -> Unit = { _, _ -> },
    onDownload: (Song) -> Unit = {},
    downloadStatuses: Map<String, DownloadStatus> = emptyMap(),
    downloadInfos: Map<String, com.sofi.music.core.providers.DownloadRepository.DownloadInfo> = emptyMap(),
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(songs, key = { _, s -> s.id }) { index, song ->
            // Misma fila que AlbumList: portada 56dp, título titleMedium y ⋯.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onPlayAt(index) },
                        onLongClick = { onActions(song) },
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(
                    url = song.coverArtUrl,
                    contentDescription = song.title,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        song.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (song.id == nowPlayingTrackId) accent else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (song.id == nowPlayingTrackId) "♫ Reproduciendo · ${song.artist}" else "· ${song.artist}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (song.id == nowPlayingTrackId) accent else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val info = downloadInfos[song.id]
                DownloadBadge(
                    status = info?.status ?: downloadStatuses[song.id],
                    kind = info?.kind,
                )
                Spacer(Modifier.width(4.dp))
                // Corazón (favorito) y menú de tres puntos, igual que en la lista de álbumes.
                IconButton(onClick = { onFavorite(song, !song.isFavorite) }) {
                    Icon(
                        if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (song.isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
                        tint = FavoriteRed,
                    )
                }
                IconButton(onClick = { onActions(song) }) {
                    Icon(Icons.Default.MoreVert, "Más acciones", tint = colors.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun GenreList(genres: List<com.sofi.music.core.model.Genre>, bottomPadding: Dp, onGenreClick: (com.sofi.music.core.model.Genre) -> Unit = {}) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 140.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(genres, key = { it.name }) { genre ->
            GlassSurface(
                modifier = Modifier
                    .height(80.dp)
                    .fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                        .clickable(onClick = { onGenreClick(genre) }),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        genre.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = LocalBaseThemeColors.current.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${genre.songCount} songs",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBaseThemeColors.current.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * P1-21: replaces the empty "Archivos / Compositores" placeholder with the
 * libraries the server actually exposes (Navidrome musicFolders / Jellyfin
 * user views). Selecting one scopes the next library sync.
 */
@Composable
private fun FolderList(
    folders: List<MusicFolder>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    bottomPadding: Dp,
) {
    if (folders.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Este servidor no expone bibliotecas.",
                style = MaterialTheme.typography.bodyMedium,
                color = LocalBaseThemeColors.current.textSecondary,
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "ALL") {
            FolderRow(
                name = "Todas las bibliotecas",
                subtitle = "Sin filtro de carpeta",
                selected = selectedId == null,
                onClick = { onSelect(null) },
            )
        }
        items(folders, key = { it.id }) { folder ->
            FolderRow(
                name = folder.name,
                subtitle = "Biblioteca del servidor",
                selected = selectedId == folder.id,
                onClick = { onSelect(folder.id) },
            )
        }
    }
}

@Composable
private fun FolderRow(
    name: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    GlassSurface(
        style = GlassPresets.Card,
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Folder,
                contentDescription = null,
                tint = if (selected) accent else colors.textSecondary,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            if (selected) {
                Text(
                    "Activa",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                )
            }
        }
    }
}

private fun LibraryTab.label(): String = when (this) {
    LibraryTab.ALBUMS -> "Albums"
    LibraryTab.ARTISTS -> "Artists"
    LibraryTab.SONGS -> "Songs"
    LibraryTab.GENRES -> "Genres"
}
