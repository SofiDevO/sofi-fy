package com.sofi.music.feature.settings

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.BaseTheme
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.StreamQuality
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.provider.api.ShareInfo
import kotlinx.coroutines.launch

/**
 * Settings hub. One scrollable page grouped by intent: connection, look &
 * feel, playback, downloads, accessibility, home, servers and about. Every
 * group uses the same row anatomy so the eye can scan it quickly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenHomeLayout: () -> Unit = {},
    onOpenLicenses: () -> Unit = {},
    onAddServer: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val colors = LocalBaseThemeColors.current
    val themeName by viewModel.themeName.collectAsStateWithLifecycle()
    val manualOffline by viewModel.manualOffline.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val normalize by viewModel.normalizeVolume.collectAsStateWithLifecycle()
    val radioAutoplay by viewModel.radioAutoplay.collectAsStateWithLifecycle()
    val cacheLimit by viewModel.cacheLimitMb.collectAsStateWithLifecycle()
    val format by viewModel.downloadFormat.collectAsStateWithLifecycle()
    val streamQuality by viewModel.streamQuality.collectAsStateWithLifecycle()
    val highContrast by viewModel.highContrast.collectAsStateWithLifecycle()
    val animationsEnabled by viewModel.animationsEnabled.collectAsStateWithLifecycle()
    val customColor by viewModel.customBaseColor.collectAsStateWithLifecycle()
    val usedBytes by viewModel.cacheUsedBytes.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val serverCapabilities by viewModel.serverCapabilities.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val continuityStatus by viewModel.continuityStatus.collectAsStateWithLifecycle()
    val admin by viewModel.adminState.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val sharedUrl by viewModel.sharedUrl.collectAsStateWithLifecycle()
    var showRestoreConfirm by remember { mutableStateOf(false) }
    val bottomPadding = LocalPlayerBottomPadding.current

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // A newly created public link is copied right away; without this the URL
    // was just text the user could neither copy nor select.
    LaunchedEffect(sharedUrl) {
        val url = sharedUrl ?: return@LaunchedEffect
        clipboard.setText(AnnotatedString(url))
        snackbarHostState.showSnackbar("Enlace copiado al portapapeles")
        viewModel.consumeSharedUrl()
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
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = bottomPadding + 8.dp),
            )
        },
        topBar = {
            TopAppBar(
                title = { Text("Settings", color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = colors.textPrimary)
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
            // ---------- Connection ----------
            item {
                SettingsSection(title = "Conexión", icon = Icons.Default.Dns) {
                    SettingsSwitchRow(
                        title = "Modo offline",
                        subtitle = when {
                            !isOnline -> "Sin conexión: modo offline automático."
                            manualOffline -> "Ocultando todo lo que no esté descargado."
                            else -> "Muestra solo música descargada cuando quieras."
                        },
                        checked = manualOffline || !isOnline,
                        onCheckedChange = viewModel::setOfflineMode,
                        enabled = isOnline,
                    )
                }
            }

            // ---------- Home layout (near the top: it is the main entry point) ----------
            item {
                SettingsSection(title = "Inicio", icon = Icons.AutoMirrored.Filled.QueueMusic) {
                    SettingsRow(
                        title = "Página de inicio",
                        subtitle = "Activar, ocultar, reordenar y dar estilo a las secciones del Home",
                        onClick = onOpenHomeLayout,
                    )
                }
            }

            // ---------- Appearance ----------
            item {
                SettingsSection(title = "Appearance", icon = Icons.Default.Palette) {
                    SettingsRow(
                        title = "Color base",
                        subtitle = "El acento sigue la carátula de la canción.",
                    )
                    Spacer(Modifier.height(6.dp))
                    ThemeGrid(
                        selectedTheme = themeName,
                        customColor = customColor,
                        onSelect = viewModel::setTheme,
                        onSelectCustom = { viewModel.setCustomBaseColor(customColor) },
                    )
                    if (themeName == BaseTheme.Custom.name) {
                        Spacer(Modifier.height(10.dp))
                        CustomColorPicker(
                            customColor = customColor,
                            accent = LocalAccent.current,
                            onColorChange = viewModel::setCustomBaseColor,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }

            // ---------- Playback ----------
            item {
                SettingsSection(title = "Playback", icon = Icons.AutoMirrored.Filled.VolumeUp) {
                    SettingsSwitchRow(
                        title = "Normalize volume",
                        subtitle = "ReplayGain for Navidrome/Subsonic streams",
                        checked = normalize,
                        onCheckedChange = viewModel::setNormalizeVolume,
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "Calidad de streaming",
                        subtitle = "Se aplica al reproducir; no afecta las descargas.",
                    )
                    SettingsChipGroup {
                        StreamQuality.entries.forEach { quality ->
                            SettingsChip(
                                label = quality.label,
                                selected = streamQuality == quality,
                                onClick = { viewModel.setStreamQuality(quality) },
                            )
                        }
                    }
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = "Radio automática",
                        subtitle = "Al terminar la cola, sigue con música similar",
                        checked = radioAutoplay,
                        onCheckedChange = viewModel::setRadioAutoplay,
                    )
                }
            }

            // ---------- Downloads ----------
            item {
                SettingsSection(title = "Downloads", icon = Icons.Default.Download) {
                    SettingsRow(title = "Default format")
                    SettingsChipGroup {
                        listOf("OPUS", "MP3").forEach { option ->
                            SettingsChip(
                                label = if (option == "OPUS") "Opus (recommended)" else "MP3",
                                selected = format == option,
                                onClick = { viewModel.setDownloadFormat(option) },
                            )
                        }
                    }
                    SettingsDivider()
                    SettingsRow(
                        title = "Smart cache limit",
                        subtitle = "Used: ${formatGb(usedBytes)} · Reserved: ${cacheLimitLabel(cacheLimit)}",
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassIconButton(
                            icon = Icons.Default.Remove,
                            contentDescription = "Decrease cache limit",
                            onClick = {
                                viewModel.setCacheLimitMb((cacheLimit - STEP_MB).coerceAtLeast(0))
                            },
                            tint = colors.textPrimary,
                        )
                        Text(
                            cacheLimitLabel(cacheLimit),
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(92.dp),
                        )
                        GlassIconButton(
                            icon = Icons.Default.Add,
                            contentDescription = "Increase cache limit",
                            onClick = {
                                viewModel.setCacheLimitMb((cacheLimit + STEP_MB).coerceAtMost(MAX_MB))
                            },
                            tint = colors.textPrimary,
                        )
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = viewModel::clearCache) {
                            Text("Clear cache", color = LocalAccent.current)
                        }
                    }
                    SettingsDivider()
                    SettingsRow(
                        title = "Gestionar descargas",
                        subtitle = "Ver, borrar y administrar lo guardado en el dispositivo",
                        icon = Icons.Default.Download,
                        onClick = onOpenDownloads,
                    )
                }
            }

            // ---------- Accessibility ----------
            item {
                SettingsSection(title = "Accesibilidad", icon = Icons.Default.BlurOn) {
                    SettingsSwitchRow(
                        title = "Alto contraste",
                        subtitle = "Más opacidad y bordes para mejorar la legibilidad.",
                        checked = highContrast,
                        onCheckedChange = viewModel::setHighContrast,
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = "Animaciones",
                        subtitle = "Marquesinas, ecualizador y transiciones de letras.",
                        checked = animationsEnabled,
                        onCheckedChange = viewModel::setAnimationsEnabled,
                    )
                }
            }

            // ---------- Servers ----------
            item {
                SettingsSection(title = "Servidores", icon = Icons.Default.Dns) {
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
                                TextButton(onClick = { viewModel.removeProvider(provider.id) }) {
                                    Text("Desconectar", color = LocalAccent.current)
                                }
                            },
                        )
                    }
                    if (serverCapabilities.names.isNotEmpty()) {
                        SettingsDivider()
                        SettingsRow(
                            title = "Extensiones del servidor",
                            subtitle = serverCapabilities.names.sorted().joinToString(", ") {
                                com.sofi.music.provider.api.ServerCapabilities.label(it)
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
                    if (scan != null) {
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

                    SettingsDivider()
                    SettingsRow(
                        title = when (syncStatus) {
                            SettingsViewModel.SyncStatus.Syncing -> "Sincronizando…"
                            SettingsViewModel.SyncStatus.Done -> "Sincronizado"
                            SettingsViewModel.SyncStatus.Failed -> "Fallo al sincronizar · reintentar"
                            SettingsViewModel.SyncStatus.Idle -> "Sincronizar"
                        },
                        subtitle = "Escaneo del servidor, biblioteca y letras",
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

            // ---------- About ----------
            item {
                SettingsSection(title = "Acerca de", icon = Icons.Default.Info) {
                    SettingsRow(
                        title = "Licencias open-source",
                        subtitle = "Dependencias usadas por sofi-fy y sus licencias.",
                        onClick = onOpenLicenses,
                    )
                }
            }

            item { SettingsFooter() }
        }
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
                }) { Text("Restaurar", color = LocalAccent.current) }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirm = false }) {
                    Text("Cancelar", color = colors.textSecondary)
                }
            },
        )
    }
}

// ---------------------------------------------------------------------------
// Building blocks
// ---------------------------------------------------------------------------

@Composable
private fun SettingsSection(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp),
                color = colors.textSecondary,
            )
        }
        GlassSurface(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textPrimary,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }
        }
        when {
            trailing != null -> {
                Spacer(Modifier.width(10.dp))
                trailing()
            }
            onClick != null -> {
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                colors = settingsSwitchColors(),
            )
        },
    )
}

/** Thumb and track never share a color, and the off state stays visible. */
@Composable
private fun settingsSwitchColors(): SwitchColors {
    val accent = LocalAccent.current
    val colors = LocalBaseThemeColors.current
    return SwitchDefaults.colors(
        checkedThumbColor = Color.White,
        checkedTrackColor = accent,
        checkedBorderColor = accent,
        uncheckedThumbColor = colors.textSecondary,
        uncheckedTrackColor = Color.White.copy(alpha = 0.10f),
        uncheckedBorderColor = Color.White.copy(alpha = 0.35f),
        disabledUncheckedThumbColor = colors.textSecondary.copy(alpha = 0.4f),
        disabledUncheckedTrackColor = Color.White.copy(alpha = 0.05f),
    )
}

@Composable
private fun SettingsDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.07f)),
    )
}

@Composable
private fun SettingsChipGroup(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
private fun SettingsChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val accent = LocalAccent.current
    val colors = LocalBaseThemeColors.current
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) accent else Color.White.copy(alpha = 0.07f))
            .border(
                1.dp,
                if (selected) accent else Color.White.copy(alpha = 0.20f),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            label,
            color = if (selected) contentColorOn(accent) else colors.textPrimary,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

/** Black or white, whichever stays readable on [background]. */
private fun contentColorOn(background: Color): Color =
    if (background.luminance() > 0.45f) Color.Black else Color.White

@Composable
private fun ThemeGrid(
    selectedTheme: String,
    customColor: Long,
    onSelect: (String) -> Unit,
    onSelectCustom: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BaseTheme.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { theme ->
                    ThemeTile(
                        theme = theme,
                        selected = selectedTheme == theme.name,
                        customColor = customColor,
                        onClick = {
                            if (theme == BaseTheme.Custom) onSelectCustom() else onSelect(theme.name)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ThemeTile(
    theme: BaseTheme,
    selected: Boolean,
    customColor: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(14.dp)
    val background = if (theme == BaseTheme.Custom) Color(customColor.toInt()) else theme.background
    Row(
        modifier = modifier
            .height(50.dp)
            .clip(shape)
            .background(background)
            .border(
                BorderStroke(
                    if (selected) 2.dp else 1.dp,
                    if (selected) accent else Color.White.copy(alpha = 0.16f),
                ),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            theme.displayName,
            style = MaterialTheme.typography.labelLarge,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(Icons.Default.Check, contentDescription = "Seleccionado", tint = accent, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun CustomColorPicker(
    customColor: Long,
    accent: Color,
    onColorChange: (Long) -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val initialHsv = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(customColor.toInt(), it) }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1]) }
    var brightness by remember { mutableFloatStateOf(initialHsv[2].coerceIn(0.02f, 0.30f)) }

    fun apply(h: Float, s: Float, v: Float) {
        val argb = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)).toLong() and 0xFFFFFFFFL
        onColorChange(argb)
    }

    Column(Modifier.padding(horizontal = 12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(customColor.toInt()))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Vista previa", color = colors.textPrimary, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Así se verá el fondo de la app",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        HsvColorPicker(
            hue = hue,
            saturation = saturation,
            brightness = brightness,
            onColorChange = { h, s, v ->
                hue = h
                saturation = s
                brightness = v
                apply(h, s, v)
            },
        )
        Spacer(Modifier.height(10.dp))
        ColorSlider("Tono", hue, 0f..360f, "${hue.toInt()}°", accent) {
            hue = it
            apply(it, saturation, brightness)
        }
        ColorSlider("Saturación", saturation, 0f..1f, "${(saturation * 100).toInt()}%", accent) {
            saturation = it
            apply(hue, it, brightness)
        }
        ColorSlider("Brillo", brightness, 0.02f..0.30f, "${(brightness * 100).toInt()}%", accent) {
            brightness = it
            apply(hue, saturation, it)
        }
    }
}

/**
 * Visual HSV picker: a saturation/brightness area for the current hue plus a
 * rainbow hue strip. Brightness is capped so the base stays dark enough for
 * the app's light text, and the area is drawn at that cap so what you see is
 * what you get.
 */
@Composable
private fun HsvColorPicker(
    hue: Float,
    saturation: Float,
    brightness: Float,
    onColorChange: (Float, Float, Float) -> Unit,
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(hue) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown()
                        fun update(position: Offset) {
                            val s = (position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val v = ((1f - position.y / size.height.toFloat()) * BRIGHTNESS_MAX)
                                .coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX)
                            onColorChange(hue, s, v)
                        }
                        update(down.position)
                        var event = awaitPointerEvent()
                        while (event.changes.any { it.pressed }) {
                            event.changes.firstOrNull { it.pressed }?.let { update(it.position) }
                            event = awaitPointerEvent()
                        }
                    }
                }
            },
    ) {
        val hueAtMax = Color(
            android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, BRIGHTNESS_MAX)),
        )
        val grayAtMax = Color(BRIGHTNESS_MAX, BRIGHTNESS_MAX, BRIGHTNESS_MAX)
        drawRect(Brush.horizontalGradient(listOf(grayAtMax, hueAtMax)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))

        val cx = saturation * size.width
        val cy = (1f - (brightness / BRIGHTNESS_MAX).coerceIn(0f, 1f)) * size.height
        val center = Offset(cx, cy)
        drawCircle(
            Color.Black.copy(alpha = 0.45f),
            radius = 10.dp.toPx(),
            center = center,
            style = Stroke(3.dp.toPx()),
        )
        drawCircle(Color.White, radius = 9.dp.toPx(), center = center, style = Stroke(2.dp.toPx()))
    }

    Spacer(Modifier.height(10.dp))

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(50))
            .pointerInput(saturation, brightness) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown()
                        fun update(position: Offset) {
                            val h = (position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f
                            onColorChange(h, saturation, brightness)
                        }
                        update(down.position)
                        var event = awaitPointerEvent()
                        while (event.changes.any { it.pressed }) {
                            event.changes.firstOrNull { it.pressed }?.let { update(it.position) }
                            event = awaitPointerEvent()
                        }
                    }
                }
            },
    ) {
        drawRect(
            Brush.horizontalGradient(
                listOf(
                    Color.Red, Color.Yellow, Color.Green, Color.Cyan,
                    Color.Blue, Color.Magenta, Color.Red,
                ),
            ),
        )
        val marker = Offset((hue / 360f) * size.width, size.height / 2f)
        drawCircle(
            Color.Black.copy(alpha = 0.45f),
            radius = 9.dp.toPx(),
            center = marker,
            style = Stroke(3.dp.toPx()),
        )
        drawCircle(Color.White, radius = 8.dp.toPx(), center = marker, style = Stroke(2.dp.toPx()))
    }
}

@Composable
private fun ColorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    accent: Color,
    onValueChange: (Float) -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = colors.textPrimary, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.weight(1f))
        Text(valueLabel, color = colors.textSecondary, style = MaterialTheme.typography.bodyMedium)
    }
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = range,
        colors = SliderDefaults.colors(
            thumbColor = accent,
            activeTrackColor = accent,
            inactiveTrackColor = Color.White.copy(alpha = 0.12f),
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ShareLinkRow(
    share: ShareInfo,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onRevoke: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                share.description ?: "Enlace público",
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            SelectionContainer {
                Text(
                    share.url,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = { onCopy(share.url) }) {
            Icon(Icons.Default.ContentCopy, "Copiar enlace", tint = accent, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = { onShare(share.url) }) {
            Icon(Icons.Default.Share, "Compartir enlace", tint = accent, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = onRevoke) {
            Icon(Icons.Default.Delete, "Revocar enlace", tint = colors.textSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SettingsFooter() {
    val colors = LocalBaseThemeColors.current
    val context = LocalContext.current
    val version = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "v${info.versionName} (${info.longVersionCode})"
        }.getOrDefault("")
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "sofi-fy · private build",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        if (version.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(
                version,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        }
    }
}

private const val STEP_MB = 512
private const val MAX_MB = 8192

/** Base brightness stays low so white text keeps its contrast. */
private const val BRIGHTNESS_MIN = 0.02f
private const val BRIGHTNESS_MAX = 0.30f

/** P0-7: friendly label per provider type. */
private fun providerTypeLabel(type: ProviderType): String = when (type) {
    ProviderType.NAVIDROME -> "Subsonic / Navidrome"
    ProviderType.JELLYFIN -> "Jellyfin"
    ProviderType.LOCAL -> "Almacenamiento local"
}

private fun cacheLimitLabel(mb: Int): String =
    if (mb == 0) "Off" else "%.1f GB".format(mb / 1024f)

private fun formatGb(bytes: Long): String = "%.1f GB".format(bytes / (1024f * 1024f * 1024f))

private fun formatPosition(ms: Long): String {
    val total = ms / 1_000L
    return "Reanudar en %d:%02d".format(total / 60L, total % 60L)
}
