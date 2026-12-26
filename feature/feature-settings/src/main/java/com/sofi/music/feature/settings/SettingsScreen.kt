package com.sofi.music.feature.settings

import com.sofi.music.core.common.formatTime
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.theme.BaseTheme
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.StreamQuality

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
    onOpenServerSettings: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onOpenJam: (() -> Unit)? = null,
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
                .padding(horizontal = LocalAdaptiveGutter.current),
            verticalArrangement = Arrangement.spacedBy(if (LocalAdaptiveLayout.current.isCompactHeight) 10.dp else 18.dp),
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

            // ---------- LAN Jam (only with Navidrome configured) ----------
            if (onOpenJam != null) {
                item {
                    SettingsSection(title = "Jam LAN", icon = Icons.Default.Group) {
                        SettingsRow(
                            title = "Jam LAN",
                            subtitle = "Escucha compartida entre dispositivos de la misma red con tu servidor Navidrome",
                            icon = Icons.Default.Group,
                            onClick = onOpenJam,
                        )
                    }
                }
            }

            // ---------- Server ----------
            item {
                SettingsSection(title = "Servidor", icon = Icons.Default.Dns) {
                    SettingsRow(
                        title = "Servidor y administración",
                        subtitle = "Cuentas, sincronización, biblioteca, enlaces públicos y continuidad",
                        icon = Icons.Default.Dns,
                        onClick = onOpenServerSettings,
                    )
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

}

/** Friendly label per provider type. */
internal fun providerTypeLabel(type: ProviderType): String = when (type) {
    ProviderType.NAVIDROME -> "Subsonic / Navidrome"
    ProviderType.JELLYFIN -> "Jellyfin"
    ProviderType.LOCAL -> "Almacenamiento local"
}

private fun cacheLimitLabel(mb: Int): String =
    if (mb == 0) "Off" else formatGb(mb.toLong() * 1024L * 1024L)

private fun formatGb(bytes: Long): String = "%.1f GB".format(bytes / (1024f * 1024f * 1024f))

internal fun formatPosition(ms: Long): String = "Reanudar en ${formatTime(ms)}"
