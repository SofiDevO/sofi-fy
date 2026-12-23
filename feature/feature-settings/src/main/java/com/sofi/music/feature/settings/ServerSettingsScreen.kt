package com.sofi.music.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.Provider
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.provider.api.ServerCapabilities
import kotlinx.coroutines.launch

/**
 * Everything server-related lives here: connected accounts (with sign-out),
 * local folders, the administration panel and cross-device continuity. The
 * main Settings page only links to this screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerSettingsScreen(
    onBack: () -> Unit,
    onAddServer: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val serverCapabilities by viewModel.serverCapabilities.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val continuityStatus by viewModel.continuityStatus.collectAsStateWithLifecycle()
    val admin by viewModel.adminState.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val sharedUrl by viewModel.sharedUrl.collectAsStateWithLifecycle()
    val localDirectories by viewModel.localDirectories.collectAsStateWithLifecycle()
    val localScanStatus by viewModel.localScanStatus.collectAsStateWithLifecycle()
    val onlineLyrics by viewModel.onlineLyricsEnabled.collectAsStateWithLifecycle()
    val onlineLyricsProbe by viewModel.onlineLyricsProbe.collectAsStateWithLifecycle()
    val removalStatus by viewModel.removalStatus.collectAsStateWithLifecycle()

    var showRestoreConfirm by remember { mutableStateOf(false) }
    var pendingDisconnect by remember { mutableStateOf<Provider?>(null) }
    val bottomPadding = LocalPlayerBottomPadding.current

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // SAF picker for local music folders: the grant is persisted by the provider.
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        uri?.let(viewModel::addLocalDirectory)
    }

    // A newly created public link is copied right away.
    LaunchedEffect(sharedUrl) {
        val url = sharedUrl ?: return@LaunchedEffect
        clipboard.setText(AnnotatedString(url))
        snackbarHostState.showSnackbar("Enlace copiado al portapapeles")
        viewModel.consumeSharedUrl()
    }

    // Removing a server purges a lot of data: keep the user informed.
    LaunchedEffect(removalStatus) {
        val message = removalStatus ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        viewModel.consumeRemovalStatus()
    }

    fun copyLink(url: String) {
        clipboard.setText(AnnotatedString(url))
        scope.launch { snackbarHostState.showSnackbar("Enlace copiado al portapapeles") }
    }

    fun sendLink(url: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        context.startActivity(Intent.createChooser(send, "Compartir enlace"))
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = bottomPadding + 8.dp),
            )
        },
        topBar = {
            TopAppBar(
                title = { Text("Servidor", color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 24.dp),
        ) {
            // ---------- Connected accounts ----------
            item {
                SettingsSection(title = "Cuentas conectadas", icon = Icons.Default.Dns) {
                    if (providers.isEmpty()) {
                        SettingsRow(
                            title = "Sin servidores conectados",
                            subtitle = "Agrega tu biblioteca para empezar",
                        )
                    }
                    providers.forEachIndexed { index, registered ->
                        val provider = registered.provider
                        if (index > 0) SettingsDivider()
                        SettingsRow(
                            title = provider.name,
                            subtitle = buildString {
                                append(providerTypeLabel(provider.type))
                                provider.serverUrl?.let { url ->
                                    append(" · ")
                                    append(url)
                                }
                            },
                            trailing = {
                                TextButton(onClick = { pendingDisconnect = provider }) {
                                    Text(
                                        if (provider.type == ProviderType.LOCAL) "Quitar" else "Cerrar sesión",
                                        color = accent,
                                    )
                                }
                            },
                        )
                    }
                    if (serverCapabilities.names.isNotEmpty()) {
                        SettingsDivider()
                        SettingsRow(
                            title = "Extensiones del servidor",
                            subtitle = serverCapabilities.names.sorted().joinToString(", ") {
                                ServerCapabilities.label(it)
                            },
                        )
                    }
                    SettingsDivider()
                    SettingsRow(
                        title = "Agregar servidor",
                        subtitle = "Navidrome, Subsonic, Jellyfin o música local",
                        icon = Icons.Default.Add,
                        onClick = onAddServer,
                    )
                }
            }

            // ---------- Local folders ----------
            item {
                SettingsSection(title = "Carpetas locales", icon = Icons.Default.Folder) {
                    if (localDirectories.isEmpty()) {
                        SettingsRow(
                            title = "Sin carpetas elegidas",
                            subtitle = "Se muestra la biblioteca de audio del dispositivo",
                        )
                    }
                    localDirectories.forEachIndexed { index, uri ->
                        if (index > 0) SettingsDivider()
                        SettingsRow(
                            title = folderLabel(uri),
                            subtitle = "Escaneada en cada sincronización",
                            trailing = {
                                IconButton(onClick = { viewModel.removeLocalDirectory(uri) }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        "Quitar carpeta",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            },
                        )
                    }
                    SettingsDivider()
                    SettingsRow(
                        title = "Agregar carpeta",
                        subtitle = "Elige una carpeta con música de este dispositivo",
                        icon = Icons.Default.Add,
                        onClick = { folderPicker.launch(null) },
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "Mejorar biblioteca local",
                        subtitle = localScanStatus
                            ?: "Reescanea metadatos, carátulas y letras (.lrc)",
                        icon = Icons.Default.Refresh,
                        onClick = viewModel::enrichLocalLibrary,
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = "Letras en línea",
                        subtitle = "Se consulta LRCLIB al abrir la letra de una canción sin letras locales o del servidor (envía artista y título; no descarga la biblioteca entera)",
                        checked = onlineLyrics,
                        onCheckedChange = viewModel::setOnlineLyrics,
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "Probar con la canción actual",
                        subtitle = onlineLyricsProbe
                            ?: "Comprueba ahora si hay letras para lo que estás escuchando",
                        icon = Icons.Default.Refresh,
                        onClick = viewModel::probeOnlineLyrics,
                    )
                }
            }

            // ---------- Server administration ----------
            item {
                SettingsSection(title = "Administración", icon = Icons.Default.Dns) {
                    val info = admin.serverInfo
                    if (info == null) {
                        SettingsRow(title = "Sin datos del servidor")
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!info.avatarUrl.isNullOrBlank()) {
                                CoverImage(
                                    url = info.avatarUrl,
                                    contentDescription = "Avatar de ${info.userName ?: "usuario"}",
                                    modifier = Modifier.size(40.dp),
                                    cornerRadius = 50,
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(info.name, color = colors.textPrimary)
                                Text(
                                    buildString {
                                        append(providerTypeLabel(info.type))
                                        info.version?.let { append(" · v$it") }
                                        info.userName?.let { append(" · $it") }
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    val scan = admin.scanStatus
                    // Admin-gated actions stay hidden for non-admin accounts
                    // (Jellyfin answers 401/403 on /ScheduledTasks).
                    if (scan != null && info?.isAdmin != false) {
                        SettingsDivider()
                        SettingsRow(
                            title = "Escanear ahora",
                            subtitle = if (scan.scanning) {
                                "Escaneo en curso"
                            } else {
                                "Último escaneo: ${scan.lastScan ?: "desconocido"} · ${scan.count} canciones"
                            },
                            icon = Icons.Default.Refresh,
                            onClick = { viewModel.startServerScan() },
                        )
                    }
                    if (info?.isAdmin == false) {
                        SettingsDivider()
                        SettingsRow(
                            title = "Solo administradores",
                            subtitle = "Tu cuenta no puede gestionar el servidor (escaneo, bibliotecas).",
                        )
                    }

                    SettingsDivider()
                    SettingsRow(
                        title = when (syncStatus) {
                            SettingsViewModel.SyncStatus.Syncing -> "Sincronizando…"
                            SettingsViewModel.SyncStatus.Done -> "Sincronizado"
                            SettingsViewModel.SyncStatus.Failed -> "Fallo al sincronizar · reintentar"
                            SettingsViewModel.SyncStatus.Idle -> "Sincronizar"
                        },
                        subtitle = "Actualiza la biblioteca y las letras desde el servidor",
                        icon = Icons.Default.Sync,
                        onClick = viewModel::synchronize,
                    )

                    if (admin.folders.size > 1) {
                        SettingsDivider()
                        SettingsRow(title = "Biblioteca")
                        SettingsChipGroup {
                            SettingsChip(
                                label = "Todas",
                                selected = admin.selectedFolderId == null,
                                onClick = { viewModel.selectMusicFolder(null) },
                            )
                            admin.folders.forEach { folder ->
                                SettingsChip(
                                    label = folder.name,
                                    selected = admin.selectedFolderId == folder.id,
                                    onClick = { viewModel.selectMusicFolder(folder.id) },
                                )
                            }
                        }
                    }

                    // Public links; Jellyfin/Local hide the whole block.
                    if (info?.type == ProviderType.NAVIDROME) {
                        SettingsDivider()
                        SettingsRow(
                            title = "Enlaces públicos",
                            subtitle = "Crea un enlace temporal de la canción actual",
                        )
                        var shareExpiry by remember { mutableStateOf(0) }
                        SettingsChipGroup {
                            listOf(0, 1, 7).forEach { days ->
                                SettingsChip(
                                    label = if (days == 0) "Sin caducidad" else "$days d",
                                    selected = shareExpiry == days,
                                    onClick = { shareExpiry = days },
                                )
                            }
                        }
                        SettingsRow(
                            title = "Compartir canción actual",
                            subtitle = "El enlace se copia al portapapeles",
                            icon = Icons.Default.Share,
                            onClick = {
                                val expires = if (shareExpiry == 0) null else {
                                    System.currentTimeMillis() + shareExpiry * 24L * 60 * 60 * 1_000
                                }
                                viewModel.shareCurrentTrack(null, expires)
                            },
                        )
                        admin.shares.forEach { share ->
                            SettingsDivider()
                            ShareLinkRow(
                                share = share,
                                onCopy = ::copyLink,
                                onShare = ::sendLink,
                                onRevoke = { viewModel.deleteShare(share.id) },
                            )
                        }
                    }

                    if (admin.status != null) {
                        SettingsDivider()
                        SettingsRow(
                            title = "Estado",
                            subtitle = admin.status.orEmpty(),
                        )
                    }
                }
            }

            // ---------- Continuity ----------
            item {
                SettingsSection(title = "Continuidad", icon = Icons.Default.Refresh) {
                    SettingsRow(
                        title = "Restaurar cola del servidor",
                        subtitle = "Navidrome guarda la cola; Jellyfin ofrece puntos de reanudación.",
                        onClick = {
                            if (viewModel.hasActiveQueue()) showRestoreConfirm = true
                            else viewModel.restoreServerQueue()
                        },
                    )
                    if (continuityStatus != null) {
                        SettingsDivider()
                        SettingsRow(
                            title = "Estado",
                            subtitle = continuityStatus.orEmpty(),
                        )
                    }
                    if (bookmarks.isNotEmpty()) {
                        SettingsDivider()
                        SettingsRow(title = "Puntos de reanudación")
                        bookmarks.take(5).forEach { point ->
                            SettingsRow(
                                title = point.title,
                                subtitle = formatPosition(point.positionMs),
                                onClick = { viewModel.resumeBookmark(point.songId, point.positionMs) },
                            )
                        }
                    }
                }
            }
        }
    }

    // Sign-out confirmation: it stops syncing and drops the cached library.
    pendingDisconnect?.let { provider ->
        val isLocal = provider.type == ProviderType.LOCAL
        AlertDialog(
            onDismissRequest = { pendingDisconnect = null },
            title = { Text(if (isLocal) "Quitar biblioteca local" else "Cerrar sesión") },
            text = {
                Text(
                    if (isLocal) {
                        "Se dejarán de mostrar las carpetas locales y su música saldrá de la biblioteca. Los archivos del dispositivo no se borran."
                    } else {
                        "\"${provider.name}\" dejará de sincronizarse y su música saldrá de la biblioteca de la app. Los datos en el servidor no se modifican."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeProvider(provider.id)
                    pendingDisconnect = null
                }) { Text(if (isLocal) "Quitar" else "Cerrar sesión", color = accent) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDisconnect = null }) {
                    Text("Cancelar", color = colors.textSecondary)
                }
            },
        )
    }

    if (showRestoreConfirm) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirm = false },
            title = { Text("Reemplazar la cola actual") },
            text = {
                Text(
                    "Tienes una cola en reproducción. ¿Descartarla y cargar la cola guardada en el servidor?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showRestoreConfirm = false
                    viewModel.restoreServerQueue()
                }) { Text("Restaurar", color = accent) }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirm = false }) {
                    Text("Cancelar", color = colors.textSecondary)
                }
            },
        )
    }
}

/** Reads a SAF tree URI as a short folder name ("primary:Music" → "Music"). */
private fun folderLabel(uri: String): String {
    val decoded = runCatching { Uri.decode(uri) }.getOrDefault(uri)
    val tree = decoded.substringAfterLast("/tree/", decoded)
    return tree.substringAfter(':', tree)
}
