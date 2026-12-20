package com.sofi.music.feature.playlists

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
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
import com.sofi.music.core.designsystem.components.GlassChip
import com.sofi.music.core.designsystem.components.SheetAction
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.SyncState
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.core.ui.components.DownloadBadge

private enum class PlaylistTab { SERVER, LOCAL, SMART }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    onBack: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onDownloadPlaylist: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    viewModel: PlaylistsViewModel = hiltViewModel(),
) {
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val downloadedPlaylistIds by viewModel.downloadedPlaylistIds.collectAsStateWithLifecycle()
    val smart by viewModel.smartPlaylists.collectAsStateWithLifecycle()
    val pending by viewModel.pendingSync.collectAsStateWithLifecycle()
    val failed by viewModel.failedSync.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current

    var tab by remember { mutableIntStateOf(PlaylistTab.SERVER.ordinal) }
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    // null = local-only; otherwise the server the playlist is tied to.
    var createProviderId by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }
    var renameName by remember { mutableStateOf("") }
    var actionPlaylist by remember { mutableStateOf<Playlist?>(null) }
    val bottomPadding = LocalPlayerBottomPadding.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Playlists", color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = colors.textPrimary)
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refresh) {
                        Icon(Icons.Default.Refresh, "Refresh", tint = colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
        },
        floatingActionButton = {
            if (tab != PlaylistTab.SMART.ordinal) {
                FloatingActionButton(
                    onClick = {
                        createProviderId = providers.firstOrNull {
                            it.provider.type != com.sofi.music.core.model.ProviderType.LOCAL
                        }?.provider?.id
                        showCreate = true
                    },
                    containerColor = accent,
                    // P0-3: stay above the mini player + bottom bar overlay.
                    modifier = Modifier.padding(bottom = bottomPadding + 16.dp),
                ) {
                    Icon(Icons.Default.Add, "New playlist", tint = androidx.compose.ui.graphics.Color.White)
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlaylistTab.entries.forEach { entry ->
                    GlassChip(
                        label = entry.name.lowercase().replaceFirstChar { it.uppercase() },
                        selected = tab == entry.ordinal,
                        onClick = { tab = entry.ordinal },
                    )
                }
            }

            if (pending > 0) {
                Spacer(Modifier.size(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Sync, "Pending sync", tint = accent, modifier = Modifier.size(18.dp))
                    Text(
                        "$pending change(s) waiting to sync",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    if (failed > 0) {
                        TextButton(onClick = viewModel::retryFailed) {
                            Text("Retry", color = accent)
                        }
                    }
                }
            }

            Spacer(Modifier.size(8.dp))
            LazyColumn(
                contentPadding = PaddingValues(bottom = bottomPadding + 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (tab) {
                    PlaylistTab.SERVER.ordinal -> itemsIndexed(
                        playlists.filter { !it.isLocalOnly },
                        key = { _, item -> item.id },
                    ) { _, playlist ->
                        PlaylistRow(
                            playlist = playlist,
                            onClick = { onOpenPlaylist(playlist.id) },
                            onActions = { actionPlaylist = playlist },
                        )
                    }
                    PlaylistTab.LOCAL.ordinal -> itemsIndexed(
                        playlists.filter { it.isLocalOnly },
                        key = { _, item -> item.id },
                    ) { _, playlist ->
                        PlaylistRow(
                            playlist = playlist,
                            onClick = { onOpenPlaylist(playlist.id) },
                            onActions = { actionPlaylist = playlist },
                        )
                    }
                    else -> itemsIndexed(smart, key = { _, item -> item.id }) { _, smart ->
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text(smart.name, color = colors.textPrimary, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${smart.songs.size} song(s) · local rules",
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("New playlist", color = colors.textPrimary) },
            text = {
                Column {
                    Text("Saved instantly, synced in background.", color = colors.textSecondary)
                    androidx.compose.material3.OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Name") },
                        singleLine = true,
                    )
                    Spacer(Modifier.size(12.dp))
                    Text("¿Dónde guardarla?", color = colors.textSecondary)
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        providers
                            .filter {
                                it.provider.type != com.sofi.music.core.model.ProviderType.LOCAL
                            }
                            .forEach { registered ->
                                GlassChip(
                                    label = registered.provider.name,
                                    selected = createProviderId == registered.provider.id,
                                    onClick = { createProviderId = registered.provider.id },
                                )
                            }
                        GlassChip(
                            label = "Solo local",
                            selected = createProviderId == null,
                            onClick = { createProviderId = null },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newName.isNotBlank()) viewModel.create(newName.trim(), createProviderId)
                    newName = ""
                    showCreate = false
                }) { Text("Create", color = accent) }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } },
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Renombrar playlist", color = colors.textPrimary) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = renameName,
                    onValueChange = { renameName = it },
                    label = { Text("Nombre") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (renameName.isNotBlank()) viewModel.rename(target.id, renameName.trim())
                    renameTarget = null
                }) { Text("Guardar", color = accent) }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancelar") } },
        )
    }

    actionPlaylist?.let { playlist ->
        ActionSheet(
            visible = true,
            title = playlist.name,
            onDismissRequest = { actionPlaylist = null },
            actions = listOf(
                SheetAction("Reproducir", Icons.Default.PlayArrow) { viewModel.play(playlist) },
                SheetAction("Aleatorio", Icons.Default.Shuffle) { viewModel.shuffle(playlist) },
                SheetAction(
                    if (playlist.id in downloadedPlaylistIds) "Eliminar descarga" else "Descargar",
                    if (playlist.id in downloadedPlaylistIds) Icons.Default.DownloadDone else Icons.Default.Download,
                    enabled = playlist.songCount > 0,
                ) { onDownloadPlaylist(playlist.id, playlist.name) },
                SheetAction("Renombrar", Icons.Default.Edit) {
                    renameName = playlist.name
                    renameTarget = playlist
                },
                SheetAction("Compartir", Icons.Default.Share) {
                    viewModel.sharePlaylist(playlist)
                    actionPlaylist = null
                },
                SheetAction("Eliminar", Icons.Default.Delete) { viewModel.remove(playlist.id) },
            ),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
    onActions: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onActions,
            ),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(52.dp)) {
                CoverImage(
                    url = playlist.coverArtUrl,
                    contentDescription = playlist.name,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 12,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    playlist.name,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${playlist.songCount} song(s)",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            SyncBadge(playlist.syncState)
            IconButton(onClick = onActions) {
                Icon(Icons.Default.MoreVert, "Más acciones", tint = colors.textSecondary)
            }
        }
    }
}

@Composable
private fun SyncBadge(state: SyncState) {
    val accent = LocalAccent.current
    when (state) {
        SyncState.PENDING_SYNC -> Icon(Icons.Default.CloudOff, "Waiting to sync", tint = accent, modifier = Modifier.size(18.dp))
        SyncState.SYNCING -> Icon(Icons.Default.Sync, "Syncing", tint = accent, modifier = Modifier.size(18.dp))
        SyncState.SYNC_FAILED -> Icon(Icons.Default.CloudOff, "Sync failed", tint = androidx.compose.ui.graphics.Color.Red, modifier = Modifier.size(18.dp))
        SyncState.SYNCED, SyncState.LOCAL_ONLY -> Unit
    }
}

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

        // P0-34: same visual language as GenreDetailScreen.
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
        ) {
            item(key = "head") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // P0-35: server cover, or a mosaic built from the songs' artwork.
                    PlaylistCover(
                        playlist = current,
                        modifier = Modifier
                            .size(180.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                    Spacer(Modifier.size(12.dp))
                    // P0-38: actions moved out of the TopAppBar — they now sit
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
                        // P0-31: Symfonium-style animated equalizer bars instead of the static number.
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
    }

    // ---- Song context menu (P0-34: same sheet style as genre page) ----
    actionSong?.let { song ->
        val count = playlist?.songs?.size ?: 0
        ActionSheet(
            visible = true,
            title = song.title,
            onDismissRequest = { actionSong = null },
            actions = listOf(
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

/**
 * P0-35: playlist artwork.
 *  - Uses the server-provided cover when available.
 *  - Otherwise builds a 2×2 mosaic from the songs' artwork (up to 4 distinct).
 *  - Falls back to a glass placeholder with a playlist icon when no art exists.
 */
@Composable
private fun PlaylistCover(playlist: Playlist, modifier: Modifier = Modifier) {
    val serverCover = playlist.coverArtUrl?.takeIf { it.isNotBlank() }
    if (serverCover != null) {
        CoverImage(
            url = serverCover,
            contentDescription = playlist.name,
            modifier = modifier,
        )
        return
    }

    val covers = remember(playlist.songs) {
        playlist.songs.mapNotNull { it.coverArtUrl }
            .filter { it.isNotBlank() }
            .distinct()
            .take(4)
    }

    when {
        covers.isEmpty() -> GlassSurface(modifier = modifier) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = null,
                    tint = LocalBaseThemeColors.current.textSecondary,
                    modifier = Modifier.size(48.dp),
                )
            }
        }

        covers.size == 1 -> CoverImage(
            url = covers.first(),
            contentDescription = playlist.name,
            modifier = modifier,
        )

        else -> {
            // Repeat the available covers to fill all 4 mosaic cells.
            val cells = List(4) { index -> covers[index % covers.size] }
            Column(modifier = modifier) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    CoverImage(cells[0], null, Modifier.weight(1f).fillMaxHeight(), cornerRadius = 0)
                    CoverImage(cells[1], null, Modifier.weight(1f).fillMaxHeight(), cornerRadius = 0)
                }
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    CoverImage(cells[2], null, Modifier.weight(1f).fillMaxHeight(), cornerRadius = 0)
                    CoverImage(cells[3], null, Modifier.weight(1f).fillMaxHeight(), cornerRadius = 0)
                }
            }
        }
    }
}
