package com.sofi.music.feature.library

import com.sofi.music.core.ui.jam.rememberJamAddAction
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.ActionSheet
import com.sofi.music.core.designsystem.components.GlassChip
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.SheetAction
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Song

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

    // Two-level navigation — categories landing (null) vs content of a
    // category (non-null). saved per destination, so returning from a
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
            // ---- Level 1: Categories landing ----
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
                }

                // Play/shuffle for the song list, same language as the artist
                // and album detail headers.
                if (selectedCategory == LibraryCategory.SONGS && songs.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassIconButton(
                            icon = Icons.Default.PlayArrow,
                            contentDescription = "Reproducir todo",
                            onClick = { viewModel.playSongs(songs, 0) },
                            size = 40,
                            filled = true,
                        )
                        GlassIconButton(
                            icon = Icons.Default.Shuffle,
                            contentDescription = "Aleatorio",
                            onClick = { viewModel.shuffleSongs(songs) },
                            size = 36,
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

    // ---- Long-press / ⋯ action sheets ----
    actionSong?.let { song ->
        val jamAddAction = rememberJamAddAction(song.id, song.providerId)
        ActionSheet(
            visible = true,
            title = song.title,
            onDismissRequest = { actionSong = null },
            actions = listOfNotNull(jamAddAction) + listOf(
                SheetAction("Reproducir", Icons.Default.PlayArrow) {
                    viewModel.playSongs(listOf(song), 0)
                },
                SheetAction(
                    if (song.isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
                    if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    tint = com.sofi.music.core.designsystem.theme.FavoriteRed,
                ) { viewModel.toggleSongFavorite(song.id, !song.isFavorite) },
                SheetAction("Agregar a la cola", Icons.AutoMirrored.Filled.QueueMusic) {
                    viewModel.addToQueue(song)
                },
                SheetAction("Agregar a playlist", Icons.AutoMirrored.Filled.QueueMusic) {
                    addSongTarget = song
                },
                SheetAction("Descargar", Icons.Default.Download) { onDownloadSong(song) },
                // Radio seeded by this track (local fallback, never dead).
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
                // Radio seeded by this album.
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

private fun LibraryTab.label(): String = when (this) {
    LibraryTab.ALBUMS -> "Albums"
    LibraryTab.ARTISTS -> "Artists"
    LibraryTab.SONGS -> "Songs"
    LibraryTab.GENRES -> "Genres"
}
