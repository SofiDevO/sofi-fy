package com.sofi.music.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.GlassChip
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.BaseTheme
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.StreamQuality
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.ui.components.CoverImage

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
    val accent = LocalAccent.current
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
    var showRestoreConfirm by remember { mutableStateOf(false) }
    val bottomPadding = LocalPlayerBottomPadding.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = bottomPadding + 16.dp),
        ) {
            item {
                // Fase D: offline switch before anything else (it changes what
                // every other screen shows).
                Section(title = "Conexión", icon = Icons.Default.Dns) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Modo offline", color = colors.textPrimary)
                            Text(
                                when {
                                    !isOnline -> "Sin conexión: modo offline automático."
                                    manualOffline -> "Ocultando todo lo que no esté descargado."
                                    else -> "Muestra solo música descargada cuando quieras."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Switch(
                            checked = manualOffline || !isOnline,
                            onCheckedChange = viewModel::setOfflineMode,
                            enabled = isOnline,
                            colors = SwitchDefaults.colors(checkedTrackColor = accent),
                        )
                    }
                }
            }

            item {
                Section(title = "Servidores", icon = Icons.Default.Dns) {
                    if (providers.isEmpty()) {
                        Text(
                            "Sin servidores conectados.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                    providers.forEach { registered ->
                        val provider = registered.provider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(provider.name, color = colors.textPrimary)
                                Text(
                                    buildString {
                                        append(providerTypeLabel(provider.type))
                                        provider.serverUrl?.let { url ->
                                            append(" · ")
                                            append(url)
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(onClick = { viewModel.removeProvider(provider.id) }) {
                                Text("Desconectar", color = accent)
                            }
                        }
                    }
                    // P1-19: detected OpenSubsonic extensions (hidden when the
                    // server doesn't advertise any — no dead info row).
                    if (serverCapabilities.names.isNotEmpty()) {
                        Spacer(Modifier.size(6.dp))
                        Text(
                            "Extensiones: " + serverCapabilities.names.sorted().joinToString(", ") {
                                com.sofi.music.provider.api.ServerCapabilities.label(it)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                    Spacer(Modifier.size(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onAddServer)
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Agregar servidor", color = accent)
                    }
                }
            }

            // P1-20: administración del servidor activo.
            item {
                Section(title = "Administración", icon = Icons.Default.Dns) {
                    val info = admin.serverInfo
                    if (info == null) {
                        Text(
                            "Sin datos del servidor.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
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
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    val scan = admin.scanStatus
                    if (scan != null) {
                        Spacer(Modifier.size(12.dp))
                        Text(
                            if (scan.scanning) {
                                "Escaneo en curso"
                            } else {
                                "Último escaneo: ${scan.lastScan ?: "desconocido"} · ${scan.count} canciones"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        TextButton(
                            onClick = viewModel::startServerScan,
                            enabled = !admin.busy,
                        ) { Text("Escanear ahora", color = accent) }
                    }

                    // P1-22: «Sincronizar» = escaneo + sync biblioteca + letras.
                    Spacer(Modifier.size(8.dp))
                    TextButton(
                        onClick = viewModel::synchronize,
                        enabled = syncStatus != SettingsViewModel.SyncStatus.Syncing,
                    ) {
                        Text(
                            when (syncStatus) {
                                SettingsViewModel.SyncStatus.Syncing -> "Sincronizando…"
                                SettingsViewModel.SyncStatus.Done -> "Sincronizado ✓"
                                SettingsViewModel.SyncStatus.Failed -> "Fallo al sincronizar · reintentar"
                                SettingsViewModel.SyncStatus.Idle -> "Sincronizar"
                            },
                            color = accent,
                        )
                    }

                    // Multi-library only when the server actually exposes folders.
                    if (admin.folders.size > 1) {
                        Spacer(Modifier.size(8.dp))
                        Text("Biblioteca", color = colors.textPrimary)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlassChip(
                                label = "Todas",
                                selected = admin.selectedFolderId == null,
                                onClick = { viewModel.selectMusicFolder(null) },
                            )
                            admin.folders.forEach { folder ->
                                GlassChip(
                                    label = folder.name,
                                    selected = admin.selectedFolderId == folder.id,
                                    onClick = { viewModel.selectMusicFolder(folder.id) },
                                )
                            }
                        }
                    }

                    // Subsonic public links; Jellyfin/Local hide the whole block.
                    if (info?.type == ProviderType.NAVIDROME) {
                        Spacer(Modifier.size(12.dp))
                        Text("Enlaces públicos", color = colors.textPrimary)
                        var shareExpiry by remember { mutableStateOf(0) }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(0, 1, 7).forEach { days ->
                                GlassChip(
                                    label = if (days == 0) "Sin caducidad" else "$days d",
                                    selected = shareExpiry == days,
                                    onClick = { shareExpiry = days },
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                val expires = if (shareExpiry == 0) null else {
                                    System.currentTimeMillis() + shareExpiry * 24L * 60 * 60 * 1_000
                                }
                                viewModel.shareCurrentTrack(null, expires)
                            },
                            enabled = !admin.busy,
                        ) { Text("Compartir canción actual", color = accent) }

                        admin.shares.forEach { share ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        share.description ?: "Enlace público",
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        share.url,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    )
                                }
                                TextButton(onClick = { viewModel.deleteShare(share.id) }) {
                                    Text("Revocar", color = accent)
                                }
                            }
                        }
                    }

                    if (admin.status != null) {
                        Spacer(Modifier.size(8.dp))
                        Text(
                            admin.status.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                }
            }

            // P1-16: continuidad — la confirmación evita pisar una cola local activa.
            item {
                Section(title = "Continuidad", icon = Icons.Default.Refresh) {
                    Text(
                        "Pausa en un dispositivo y continúa en otro con la misma cola.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.size(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (viewModel.hasActiveQueue()) showRestoreConfirm = true
                                else viewModel.restoreServerQueue()
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Restaurar cola del servidor", color = accent)
                            Text(
                                "Navidrome guarda la cola; Jellyfin ofrece puntos de reanudación.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Text("›", color = accent, style = MaterialTheme.typography.titleLarge)
                    }

                    if (continuityStatus != null) {
                        Text(
                            continuityStatus.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }

                    if (bookmarks.isNotEmpty()) {
                        Spacer(Modifier.size(12.dp))
                        Text("Puntos de reanudación", color = colors.textPrimary)
                        bookmarks.take(5).forEach { point ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.resumeBookmark(point.songId, point.positionMs) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        point.title,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        formatPosition(point.positionMs),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                                Text("›", color = accent, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                }
            }

            item {
                Section(title = "Inicio", icon = Icons.AutoMirrored.Filled.QueueMusic) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenHomeLayout)
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Página de inicio", color = colors.textPrimary)
                            Text(
                                "Activar, ocultar y reordenar secciones del Home",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Text("›", color = accent, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }

            item {
                Section(title = "Appearance", icon = Icons.Default.Palette) {
                    Text(
                        "Base color (the accent still follows the artwork)",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.size(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BaseTheme.entries.forEach { theme ->
                            GlassChip(
                                label = theme.displayName,
                                selected = themeName == theme.name,
                                onClick = { viewModel.setTheme(theme.name) },
                            )
                        }
                    }

                    if (themeName == BaseTheme.Custom.name) {
                        Spacer(Modifier.size(14.dp))
                        Text("Color de fondo", color = colors.textPrimary)
                        Spacer(Modifier.size(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CustomBasePresets.forEach { argb ->
                                val selected = customColor == argb
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb.toInt()))
                                        .border(
                                            width = 2.dp,
                                            color = if (selected) accent else Color.White.copy(alpha = 0.18f),
                                            shape = CircleShape,
                                        )
                                        .clickable { viewModel.setCustomBaseColor(argb) },
                                )
                            }
                        }
                        Spacer(Modifier.size(12.dp))
                        var hue by remember { mutableFloatStateOf(220f) }
                        Text(
                            "Ajustar tono",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Slider(
                            value = hue,
                            onValueChange = {
                                hue = it
                                val argb = Color.hsl(it, 0.35f, 0.09f).toArgb().toLong() and 0xFFFFFFFFL
                                viewModel.setCustomBaseColor(argb)
                            },
                            valueRange = 0f..360f,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item {
                Section(title = "Playback", icon = Icons.AutoMirrored.Filled.VolumeUp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Normalize volume", color = colors.textPrimary)
                            Text(
                                "ReplayGain for Navidrome/Subsonic streams",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Switch(
                            checked = normalize,
                            onCheckedChange = viewModel::setNormalizeVolume,
                            colors = SwitchDefaults.colors(checkedThumbColor = accent),
                        )
                    }
                    // P1-21: streaming quality. Downloads keep their own format.
                    Spacer(Modifier.size(12.dp))
                    Text("Calidad de streaming", color = colors.textPrimary)
                    Text(
                        "Se aplica al reproducir; no afecta las descargas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.size(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StreamQuality.entries.forEach { quality ->
                            GlassChip(
                                label = quality.label,
                                selected = streamQuality == quality,
                                onClick = { viewModel.setStreamQuality(quality) },
                            )
                        }
                    }

                    // P1-17: radio autoplay when the queue ends.
                    Spacer(Modifier.size(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Radio automática", color = colors.textPrimary)
                            Text(
                                "Al terminar la cola, sigue con música similar",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Switch(
                            checked = radioAutoplay,
                            onCheckedChange = viewModel::setRadioAutoplay,
                            colors = SwitchDefaults.colors(checkedThumbColor = accent),
                        )
                    }
                }
            }

            item {
                Section(title = "Downloads", icon = Icons.Default.Download) {
                    Text("Default format", color = colors.textPrimary)
                    Spacer(Modifier.size(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("OPUS", "MP3").forEach { option ->
                            GlassChip(
                                label = if (option == "OPUS") "Opus (recommended)" else "MP3",
                                selected = format == option,
                                onClick = { viewModel.setDownloadFormat(option) },
                            )
                        }
                    }

                    Spacer(Modifier.size(16.dp))
                    Text("Smart cache limit", color = colors.textPrimary)
                    Text(
                        "Used: ${formatGb(usedBytes)} · Reserved: ${cacheLimitLabel(cacheLimit)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.size(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                            modifier = Modifier.width(90.dp),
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
                            Text("Clear cache", color = accent)
                        }
                    }

                    Spacer(Modifier.size(12.dp))
                    // D1: entry point to the downloads manager
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenDownloads)
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Gestionar descargas", color = accent, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            item {
                Section(title = "Accesibilidad", icon = Icons.Default.BlurOn) {
                    // Ronda 2: glass intensity is fixed by design (decisión #1),
                    // so only the high-contrast toggle remains here.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Alto contraste", color = colors.textPrimary)
                            Text(
                                "Más opacidad y bordes para mejorar la legibilidad.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Switch(
                            checked = highContrast,
                            onCheckedChange = viewModel::setHighContrast,
                            colors = SwitchDefaults.colors(checkedThumbColor = accent),
                        )
                    }
                    // V1.1-3: global animations switch (UC-09).
                    Spacer(Modifier.size(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Animaciones", color = colors.textPrimary)
                            Text(
                                "Marquesinas, ecualizador y transiciones de letras.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Switch(
                            checked = animationsEnabled,
                            onCheckedChange = viewModel::setAnimationsEnabled,
                            colors = SwitchDefaults.colors(checkedThumbColor = accent),
                        )
                    }
                }
            }

            // V1.1-4: open-source licenses (AboutLibraries).
            item {
                Section(title = "Acerca de", icon = Icons.Default.Info) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenLicenses),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Licencias open-source", color = colors.textPrimary)
                            Text(
                                "Dependencias usadas por sofi-fy y sus licencias.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = colors.textSecondary,
                        )
                    }
                }
            }

            item {
                Text(
                    "sofi-fy · private build",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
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

@Composable
private fun Section(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    GlassSurface(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            }
            Spacer(Modifier.size(12.dp))
            content()
        }
    }
}

private const val STEP_MB = 512
private const val MAX_MB = 8192

/** P0-7: friendly label per provider type. */
private fun providerTypeLabel(type: ProviderType): String = when (type) {
    ProviderType.NAVIDROME -> "Subsonic / Navidrome"
    ProviderType.JELLYFIN -> "Jellyfin"
    ProviderType.LOCAL -> "Almacenamiento local"
}

/** Dark, app-safe backgrounds for the Custom theme (ARGB). */
private val CustomBasePresets = listOf(
    0xFF0D1117L, 0xFF000000L, 0xFF0A1128L, 0xFF0B1E17L,
    0xFF1A0E1BL, 0xFF101820L, 0xFF14121AL, 0xFF1B1410L,
)

private fun cacheLimitLabel(mb: Int): String =
    if (mb == 0) "Off" else "%.1f GB".format(mb / 1024f)

private fun formatGb(bytes: Long): String = "%.1f GB".format(bytes / (1024f * 1024f * 1024f))

private fun formatPosition(ms: Long): String {
    val total = ms / 1_000L
    return "Reanudar en %d:%02d".format(total / 60L, total % 60L)
}
