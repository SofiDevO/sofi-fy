package com.sofi.music.feature.playlists

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.ActionSheet
import com.sofi.music.core.designsystem.components.GlassChip
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.components.SheetAction
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.SmartPlaylist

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
    var showSmartEditor by remember { mutableStateOf(false) }
    var editingSmart by remember { mutableStateOf<SmartPlaylist?>(null) }
    var actionSmart by remember { mutableStateOf<SmartPlaylist?>(null) }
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
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (tab == PlaylistTab.SMART.ordinal) {
                        editingSmart = null
                        showSmartEditor = true
                    } else {
                        createProviderId = providers.firstOrNull {
                            it.provider.type != com.sofi.music.core.model.ProviderType.LOCAL
                        }?.provider?.id
                        showCreate = true
                    }
                },
                containerColor = accent,
                // Stay above the mini player + bottom bar overlay.
                modifier = Modifier.padding(bottom = bottomPadding + 16.dp),
            ) {
                Icon(
                    Icons.Default.Add,
                    if (tab == PlaylistTab.SMART.ordinal) "Nueva smart playlist" else "New playlist",
                    tint = androidx.compose.ui.graphics.Color.White,
                )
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
                    TextButton(onClick = viewModel::retryFailed) {
                        Text("Retry", color = accent)
                    }
                }
            }

            Spacer(Modifier.size(8.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomPadding + 88.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                when (tab) {
                    PlaylistTab.SERVER.ordinal -> itemsIndexed(
                        playlists.filter { !it.isLocalOnly },
                        key = { _, item -> item.id },
                    ) { _, playlist ->
                        PlaylistGridCard(
                            playlist = playlist,
                            onClick = { onOpenPlaylist(playlist.id) },
                            onPlay = { viewModel.play(playlist) },
                            onActions = { actionPlaylist = playlist },
                        )
                    }
                    PlaylistTab.LOCAL.ordinal -> itemsIndexed(
                        playlists.filter { it.isLocalOnly },
                        key = { _, item -> item.id },
                    ) { _, playlist ->
                        PlaylistGridCard(
                            playlist = playlist,
                            onClick = { onOpenPlaylist(playlist.id) },
                            onPlay = { viewModel.play(playlist) },
                            onActions = { actionPlaylist = playlist },
                        )
                    }
                    else -> itemsIndexed(
                        smart,
                        key = { _, item -> item.id },
                        // Smart playlists keep the full-width row style.
                        span = { _, _ -> GridItemSpan(maxLineSpan) },
                    ) { _, smart ->
                        GlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.playSmart(smart) },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { viewModel.playSmart(smart) },
                                    enabled = smart.songs.isNotEmpty(),
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        "Reproducir ${smart.name}",
                                        tint = accent,
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        smart.name,
                                        color = colors.textPrimary,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        "${smart.songs.size} canción(es) · reglas locales",
                                        color = colors.textSecondary,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                IconButton(onClick = {
                                    editingSmart = smart
                                    showSmartEditor = true
                                }) {
                                    Icon(Icons.Default.Edit, "Editar ${smart.name}", tint = colors.textSecondary)
                                }
                                IconButton(onClick = { actionSmart = smart }) {
                                    Icon(Icons.Default.Delete, "Eliminar ${smart.name}", tint = colors.textSecondary)
                                }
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

    if (showSmartEditor) {
        SmartPlaylistEditorDialog(
            initial = editingSmart,
            onDismiss = {
                showSmartEditor = false
                editingSmart = null
            },
            onSave = { name, description, rules ->
                val target = editingSmart
                if (target == null) {
                    viewModel.createSmart(name, description, rules)
                } else {
                    viewModel.updateSmart(target.id, name, description, rules)
                }
                showSmartEditor = false
                editingSmart = null
            },
        )
    }

    actionSmart?.let { smart ->
        AlertDialog(
            onDismissRequest = { actionSmart = null },
            title = { Text(smart.name, color = colors.textPrimary) },
            text = {
                Column {
                    Text(
                        "${smart.songs.size} canción(es) · reglas locales",
                        color = colors.textSecondary,
                    )
                    smart.description?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.size(8.dp))
                        Text(it, color = colors.textSecondary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSmart(smart.id)
                    actionSmart = null
                }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { actionSmart = null }) { Text("Cancelar") }
            },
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
            ) + if (!playlist.isLocalOnly &&
                playlist.syncState == com.sofi.music.core.model.SyncState.SYNC_FAILED
            ) {
                // The server copy is gone (or its sync failed): upload again.
                listOf(
                    SheetAction("Volver a subir al servidor", Icons.Default.CloudUpload) {
                        viewModel.resubmit(playlist.id)
                    },
                )
            } else {
                emptyList()
            },
        )
    }
}
