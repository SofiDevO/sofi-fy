package com.sofi.music.feature.playlists

import com.sofi.music.core.ui.jam.rememberJamAddAction
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.ActionSheet
import com.sofi.music.core.designsystem.components.EqualizerBars
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.SheetAction
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.Song
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.core.ui.components.DownloadBadge

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    onBack: () -> Unit,
    onDownloadSong: (String) -> Unit = {},
    onDownloadPlaylist: (String, String) -> Unit = { _, _ -> },
    onAlbumClick: (String) -> Unit = {},
    onArtistClick: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: PlaylistsViewModel = hiltViewModel(),
) {
    val flow = remember(playlistId) { viewModel.playlist(playlistId) }
    val playlist by flow.collectAsStateWithLifecycle(null)
    val downloadStatuses by viewModel.downloadStatuses.collectAsStateWithLifecycle()
    val downloadInfos by viewModel.downloadInfos.collectAsStateWithLifecycle()
    val downloadedPlaylistIds by viewModel.downloadedPlaylistIds.collectAsStateWithLifecycle()
    val allPlaylists by viewModel.playlists.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val bottomPadding = LocalPlayerBottomPadding.current
    var rename by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var showPicker by remember { mutableStateOf(false) }
    var actionSong by remember { mutableStateOf<Song?>(null) }
    var actionIndex by remember { mutableIntStateOf(-1) }
    var addSongTarget by remember { mutableStateOf<Song?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    // Kept apart from addSongTarget: the action sheet clears that one when it
    // dismisses, and the dialog must survive that (first tap used to be lost).
    var createPlaylistTarget by remember { mutableStateOf<Song?>(null) }
    var newPlaylistName by remember { mutableStateOf("") }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(playlist?.name ?: "Playlist", color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
        },
    ) { padding ->
        val current = playlist ?: return@Scaffold

        val adaptive = LocalAdaptiveLayout.current
        val header: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LocalAdaptiveGutter.current),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                    // Server cover, or a mosaic built from the songs' artwork.
                    PlaylistCover(
                        playlist = current,
                        modifier = Modifier
                            .size(if (LocalAdaptiveLayout.current.isLandscape) 140.dp else 180.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                    Spacer(Modifier.size(12.dp))
                    // Actions moved out of the TopAppBar — they now sit
                    // under the cover, grouped to the right of the play button.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassIconButton(
                            icon = Icons.Default.PlayArrow,
                            contentDescription = "Reproducir playlist",
                            onClick = { viewModel.play(current) },
                            size = 44,
                            filled = true,
                        )
                        Spacer(Modifier.width(10.dp))
                        GlassIconButton(
                            icon = Icons.Default.Shuffle,
                            contentDescription = "Aleatorio",
                            onClick = { viewModel.shuffle(current) },
                            size = 36,
                        )
                        Spacer(Modifier.width(10.dp))
                        val isDownloaded = current.id in downloadedPlaylistIds ||
                            (current.songs.isNotEmpty() && current.songs.all { song ->
                                val info = downloadInfos[song.id]
                                info?.kind == com.sofi.music.core.model.DownloadKind.PERMANENT &&
                                    info.status == com.sofi.music.core.model.DownloadStatus.COMPLETED
                            })
                        GlassIconButton(
                            icon = if (isDownloaded) Icons.Default.DownloadDone else Icons.Default.Download,
                            contentDescription = if (isDownloaded) "Eliminar descarga" else "Descargar playlist",
                            onClick = { onDownloadPlaylist(current.id, current.name) },
                            size = 36,
                        )
                        Spacer(Modifier.width(10.dp))
                        GlassIconButton(
                            icon = Icons.Default.Add,
                            contentDescription = "Añadir canciones",
                            onClick = { showPicker = true },
                            size = 36,
                        )
                        Spacer(Modifier.width(10.dp))
                        GlassIconButton(
                            icon = Icons.Default.Edit,
                            contentDescription = "Renombrar",
                            onClick = { newName = current.name; rename = true },
                            size = 36,
                        )
                        Spacer(Modifier.width(10.dp))
                        GlassIconButton(
                            icon = Icons.Default.Share,
                            contentDescription = "Compartir",
                            onClick = { viewModel.sharePlaylist(current) },
                            size = 36,
                        )
                    }
                    Spacer(Modifier.size(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${current.songCount} canciones",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            " · " + (
                                providers.firstOrNull { it.provider.id == current.providerId }
                                    ?.provider?.name ?: "Solo local"
                                ),
                            color = accent,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.weight(1f))
                        SyncBadge(current.syncState)
                    }
            }
        }
        val body: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
            itemsIndexed(current.songs, key = { index, song -> song.id + index }) { index, song ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { viewModel.play(current, startIndex = index) },
                            onLongClick = { actionSong = song; actionIndex = index },
                        )
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CoverImage(
                        url = song.coverArtUrl,
                        contentDescription = song.title,
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)),
                    )
                    if (nowPlaying?.trackId == song.id) {
                        // Symfonium-style animated equalizer bars instead of the static number.
                        EqualizerBars(
                            modifier = Modifier,
                            barCount = 3,
                            color = accent,
                        )
                    } else {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary,
                            modifier = Modifier.width(26.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            song.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (nowPlaying?.trackId == song.id) accent else colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            song.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val info = downloadInfos[song.id]
                        DownloadBadge(
                            status = info?.status ?: downloadStatuses[song.id],
                            kind = info?.kind,
                        )
                    }
                    GlassIconButton(
                        icon = if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorito",
                        onClick = { viewModel.toggleFavorite(song) },
                        size = 34,
                        iconTint = FavoriteRed,
                    )
                    GlassIconButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = "Más acciones",
                        onClick = { actionSong = song; actionIndex = index },
                        size = 34,
                    )
                }
            }
        }

        if (adaptive.isLandscape) {
            Row(modifier = Modifier.fillMaxSize().padding(padding)) {
                Column(
                    modifier = Modifier
                        .weight(0.40f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = bottomPadding + 24.dp),
                ) { header() }
                Spacer(modifier = Modifier.width(adaptive.gutter))
                Box(modifier = Modifier.weight(0.60f).fillMaxHeight()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
                    ) { body() }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
            ) {
                item(key = "head") { header() }
                body()
            }
        }
    }

    // ---- Song context menu (same sheet style as genre page) ----
    actionSong?.let { song ->
        val jamAddAction = rememberJamAddAction(song.id, song.providerId)
        val count = playlist?.songs?.size ?: 0
        ActionSheet(
            visible = true,
            title = song.title,
            onDismissRequest = { actionSong = null },
            actions = listOfNotNull(jamAddAction) + listOf(
                SheetAction("Reproducir", Icons.Default.PlayArrow) {
                    playlist?.let { viewModel.play(it, startIndex = actionIndex.coerceAtLeast(0)) }
                    actionSong = null
                },
                SheetAction("Agregar a la cola", Icons.AutoMirrored.Filled.QueueMusic) {
                    viewModel.addToQueue(song)
                },
                SheetAction("Agregar a playlist", Icons.AutoMirrored.Filled.QueueMusic) {
                    addSongTarget = song
                    actionSong = null
                },
                SheetAction(
                    if (downloadInfos[song.id]?.kind == com.sofi.music.core.model.DownloadKind.PERMANENT)
                        "Eliminar descarga" else "Descargar",
                    Icons.Default.Download,
                ) { onDownloadSong(song.id) },
                SheetAction(
                    "Mover arriba",
                    Icons.Default.ArrowUpward,
                    enabled = actionIndex > 0,
                ) {
                    playlist?.let { viewModel.moveSong(it, actionIndex, actionIndex - 1) }
                },
                SheetAction(
                    "Mover abajo",
                    Icons.Default.ArrowDownward,
                    enabled = actionIndex in 0 until (count - 1),
                ) {
                    playlist?.let { viewModel.moveSong(it, actionIndex, actionIndex + 1) }
                },
                SheetAction(
                    "Eliminar de la playlist",
                    Icons.Default.Delete,
                ) { viewModel.removeSong(playlistId, song.id) },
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

    // ---- Add to another playlist picker ----
    addSongTarget?.let { song ->
        ActionSheet(
            visible = true,
            title = "Agregar a playlist",
            onDismissRequest = { addSongTarget = null },
            actions = listOf(
                SheetAction("Crear playlist nueva", Icons.Default.Add, dismissOnClick = false) {
                    createPlaylistTarget = song
                    addSongTarget = null
                    showCreatePlaylist = true
                },
            ) + if (allPlaylists.isEmpty()) {
                listOf(SheetAction("No hay playlists", Icons.AutoMirrored.Filled.QueueMusic, enabled = false) {})
            } else {
                allPlaylists.map { target ->
                    SheetAction(target.name, Icons.AutoMirrored.Filled.QueueMusic) {
                        viewModel.addToPlaylist(target.id, listOf(song.id))
                        addSongTarget = null
                    }
                }
            },
        )
    }

    if (showCreatePlaylist && createPlaylistTarget != null) {
        val song = createPlaylistTarget!!
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false; createPlaylistTarget = null },
            title = { Text("Crear playlist nueva", color = colors.textPrimary) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Nombre de la playlist") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newPlaylistName.isNotBlank()) {
                        viewModel.createPlaylistWithSong(newPlaylistName.trim(), song.id)
                        newPlaylistName = ""
                        showCreatePlaylist = false
                        createPlaylistTarget = null
                    }
                }) { Text("Crear", color = accent) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreatePlaylist = false
                    createPlaylistTarget = null
                    newPlaylistName = ""
                }) { Text("Cancelar") }
            },
        )
    }

    if (showPicker) {
        ModalBottomSheet(
            onDismissRequest = { showPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surfaceBase,
        ) {
            SongPickerSheet(
                playlistId = playlistId,
                viewModel = viewModel,
                onDismissRequest = { showPicker = false },
            )
        }
    }

    if (rename) {
        AlertDialog(
            onDismissRequest = { rename = false },
            title = { Text("Renombrar playlist", color = colors.textPrimary) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Nombre") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newName.isNotBlank()) viewModel.rename(playlistId, newName.trim())
                    rename = false
                }) { Text("Guardar", color = accent) }
            },
            dismissButton = { TextButton(onClick = { rename = false }) { Text("Cancelar") } },
        )
    }
}
