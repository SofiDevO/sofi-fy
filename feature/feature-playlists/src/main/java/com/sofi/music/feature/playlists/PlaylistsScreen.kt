package com.sofi.music.feature.playlists

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.ContextMenuItem
import com.sofi.music.core.designsystem.components.GlassChip
import com.sofi.music.core.designsystem.components.GlassDropdownMenu
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.SyncState
import com.sofi.music.core.ui.components.CoverImage

private enum class PlaylistTab { SERVER, LOCAL, SMART }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    onBack: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlaylistsViewModel = hiltViewModel(),
) {
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val smart by viewModel.smartPlaylists.collectAsStateWithLifecycle()
    val pending by viewModel.pendingSync.collectAsStateWithLifecycle()
    val failed by viewModel.failedSync.collectAsStateWithLifecycle()
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current

    var tab by remember { mutableIntStateOf(PlaylistTab.SERVER.ordinal) }
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }
    var renameName by remember { mutableStateOf("") }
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
                    onClick = { showCreate = true },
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
                            onPlay = { viewModel.play(playlist) },
                            onShuffle = { viewModel.shuffle(playlist) },
                            onDownload = { viewModel.download(playlist) },
                            onRename = { renameName = playlist.name; renameTarget = playlist },
                            onRemove = { viewModel.remove(playlist.id) },
                        )
                    }
                    PlaylistTab.LOCAL.ordinal -> itemsIndexed(
                        playlists.filter { it.isLocalOnly },
                        key = { _, item -> item.id },
                    ) { _, playlist ->
                        PlaylistRow(
                            playlist = playlist,
                            onClick = { onOpenPlaylist(playlist.id) },
                            onPlay = { viewModel.play(playlist) },
                            onShuffle = { viewModel.shuffle(playlist) },
                            onDownload = { viewModel.download(playlist) },
                            onRename = { renameName = playlist.name; renameTarget = playlist },
                            onRemove = { viewModel.remove(playlist.id) },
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
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newName.isNotBlank()) viewModel.create(newName.trim())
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    var menu by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { menu = true },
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
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, "Más acciones", tint = colors.textSecondary)
                }
            }
        }

        GlassDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            ContextMenuItem(
                "Reproducir", Icons.Default.PlayArrow,
                onClick = { menu = false; onPlay() },
            )
            ContextMenuItem(
                "Aleatorio", Icons.Default.Shuffle,
                onClick = { menu = false; onShuffle() },
            )
            ContextMenuItem(
                "Descargar para offline", Icons.Default.Download,
                enabled = playlist.songCount > 0,
                onClick = { menu = false; onDownload() },
            )
            ContextMenuItem(
                "Renombrar", Icons.Default.Edit,
                onClick = { menu = false; onRename() },
            )
            ContextMenuItem(
                "Eliminar", Icons.Default.Delete,
                onClick = { menu = false; onRemove() },
            )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlaylistsViewModel = hiltViewModel(),
) {
    val flow = remember(playlistId) { viewModel.playlist(playlistId) }
    val playlist by flow.collectAsStateWithLifecycle(null)
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val bottomPadding = LocalPlayerBottomPadding.current
    var rename by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var showPicker by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(playlist?.name ?: "Playlist", color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = colors.textPrimary)
                    }
                },
                actions = {
                    IconButton(onClick = { playlist?.let(viewModel::shuffle) }) {
                        Icon(Icons.Default.Shuffle, "Aleatorio", tint = colors.textPrimary)
                    }
                    IconButton(onClick = { playlist?.let(viewModel::download) }) {
                        Icon(Icons.Default.Download, "Descargar offline", tint = colors.textPrimary)
                    }
                    IconButton(onClick = { showPicker = true }) {
                        Icon(Icons.Default.Add, "Add songs", tint = colors.textPrimary)
                    }
                    IconButton(onClick = { newName = playlist?.name.orEmpty(); rename = true }) {
                        Icon(Icons.Default.Edit, "Rename", tint = colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
        },
    ) { padding ->
        val current = playlist ?: return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(
                    icon = Icons.Default.PlayArrow,
                    contentDescription = "Play playlist",
                    onClick = { viewModel.play(current) },
                    filled = true,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "${current.songCount} song(s)",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.weight(1f))
                SyncBadge(current.syncState)
            }
            Spacer(Modifier.size(12.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
            ) {
                itemsIndexed(current.songs, key = { index, song -> song.id + index }) { index, song ->
                    GlassSurface(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${index + 1}.",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(song.title, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artist, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { viewModel.moveSong(current, index, index - 1) }) {
                                Icon(Icons.Default.ArrowUpward, "Move up", tint = colors.textSecondary)
                            }
                            IconButton(onClick = { viewModel.moveSong(current, index, index + 1) }) {
                                Icon(Icons.Default.ArrowDownward, "Move down", tint = colors.textSecondary)
                            }
                            IconButton(onClick = { viewModel.removeSong(current.id, song.id) }) {
                                Icon(Icons.Default.Delete, "Remove song", tint = colors.textSecondary)
                            }
                        }
                    }
                }
            }
        }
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
            title = { Text("Rename playlist", color = colors.textPrimary) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newName.isNotBlank()) viewModel.rename(playlistId, newName.trim())
                    rename = false
                }) { Text("Save", color = accent) }
            },
            dismissButton = { TextButton(onClick = { rename = false }) { Text("Cancel") } },
        )
    }
}
