package com.sofi.music.feature.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.model.DownloadItem
import com.sofi.music.core.designsystem.components.GlassChip
import com.sofi.music.core.designsystem.components.GlassPresets
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.AudioFormat
import com.sofi.music.core.model.DownloadKind
import com.sofi.music.core.model.DownloadStatus
import com.sofi.music.core.ui.components.CoverImage

/** Filtros de vista para la pantalla de Descargas. */
enum class DownloadsFilter { ALL, PERMANENT, CACHE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DownloadsViewModel = hiltViewModel(),
) {
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val storage by viewModel.storage.collectAsStateWithLifecycle()
    val cacheLimit by viewModel.cacheLimitMb.collectAsStateWithLifecycle()
    val defaultFormat by viewModel.defaultFormat.collectAsStateWithLifecycle()
    val colors = LocalBaseThemeColors.current
    val bottomPadding = LocalPlayerBottomPadding.current

    var confirmClearPermanent by remember { mutableStateOf(false) }
    var filter: DownloadsFilter = DownloadsFilter.ALL

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Descargas", color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = bottomPadding + 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ---- Storage overview ----
            item {
                StorageCard(
                    usedBytes = storage.usedBytes,
                    permanentBytes = storage.permanentBytes,
                    cacheBytes = storage.cacheBytes,
                )
            }

            // ---- Filtro de descargas (Todo / Permanente / Caché) ----
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassChip(
                        label = "Todo",
                        selected = filter == DownloadsFilter.ALL,
                        onClick = { filter = DownloadsFilter.ALL },
                    )
                    GlassChip(
                        label = "Descargas",
                        selected = filter == DownloadsFilter.PERMANENT,
                        onClick = { filter = DownloadsFilter.PERMANENT },
                    )
                    GlassChip(
                        label = "Caché",
                        selected = filter == DownloadsFilter.CACHE,
                        onClick = { filter = DownloadsFilter.CACHE },
                    )
                }
            }

            // ---- Cache controls (the "reserve memory" setting) ----
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Smart cache size",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CacheLimitOptions.forEach { mb ->
                            GlassChip(
                                label = if (mb == 0) "Off" else if (mb >= 1024) "${mb / 1024} GB" else "$mb MB",
                                selected = cacheLimit == mb,
                                onClick = { viewModel.setCacheLimit(mb) },
                            )
                        }
                    }

                    Text(
                        "Default format",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioFormat.entries.forEach { format ->
                            GlassChip(
                                label = format.label + if (format == AudioFormat.OPUS) " ★" else "",
                                selected = defaultFormat == format,
                                onClick = { viewModel.setDefaultFormat(format) },
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextButton(onClick = { confirmClearPermanent = true }) {
                            Text("Delete all downloads", color = colors.textSecondary)
                        }
                        TextButton(onClick = viewModel::purgeCache) {
                            Text("Purge cache", color = colors.textSecondary)
                        }
                    }
                }
            }

            // Mostrar mensaje vacío según el filtro actual
            when (filter) {
                DownloadsFilter.ALL -> {
                    if (downloads.isEmpty()) {
                        item {
                            Text(
                                "No downloads yet. Use the download action on an album or song.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    }
                }
                DownloadsFilter.PERMANENT -> {
                    if (downloads.filter { it.kind == DownloadKind.PERMANENT }.isEmpty()) {
                        item {
                            Text(
                                "No tienes descargas permanentes. Descarga un álbum o una canción para tenerla siempre.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    }
                }
                DownloadsFilter.CACHE -> {
                    if (downloads.filter { it.kind == DownloadKind.CACHE }.isEmpty()) {
                        item {
                            Text(
                                "La caché inteligente está vacía. Se llena sola al reproducir si el límite es > 0.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    }
                }
            }

            // Renderizar items según el filtro
            val visibleDownloads = when (filter) {
                DownloadsFilter.ALL -> downloads
                DownloadsFilter.PERMANENT -> downloads.filter { it.kind == DownloadKind.PERMANENT }
                DownloadsFilter.CACHE -> downloads.filter { it.kind == DownloadKind.CACHE }
            }

            items(visibleDownloads, key = { it.songId }) { entity ->
                DownloadRow(
                    entity = entity,
                    onPause = { viewModel.pause(entity.songId) },
                    onResume = { viewModel.resume(entity.songId) },
                    onRetry = { viewModel.retry(entity.songId) },
                    onRemove = { viewModel.remove(entity.songId) },
                    onKeepForever = { viewModel.keepForever(entity.songId) },
                )
            }

            item { Spacer(modifier = Modifier.height(96.dp)) }
        }
    }

    if (confirmClearPermanent) {
        AlertDialog(
            onDismissRequest = { confirmClearPermanent = false },
            title = { Text("Delete all permanent downloads?") },
            text = { Text("The music stays safe on your server. This only removes local copies.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearPermanent = false
                    viewModel.clearAllPermanent()
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearPermanent = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun StorageCard(usedBytes: Long, permanentBytes: Long, cacheBytes: Long) {
    val colors = LocalBaseThemeColors.current
    GlassSurface(style = GlassPresets.Card, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Storage used", style = MaterialTheme.typography.titleMedium, color = colors.textSecondary)
            Text(formatBytes(usedBytes), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(top = 6.dp)) {
                Text("Downloads · ${formatBytes(permanentBytes)}", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                Text("Cache · ${formatBytes(cacheBytes)}", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            }
        }
    }
}

@Composable
private fun DownloadRow(
    entity: DownloadItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onKeepForever: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val status = entity.status
    val kind = entity.kind

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            url = entity.coverArtUrl,
            contentDescription = null,
            modifier = Modifier.size(44.dp),
            cornerRadius = 8,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                entity.songTitle,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "${entity.artist} · ${entity.format.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
                when (kind) {
                    DownloadKind.PERMANENT -> {
                        Icon(
                            Icons.Default.Bolt,
                            contentDescription = "descarga permanente",
                            tint = accent,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    DownloadKind.CACHE -> {
                        Icon(
                            Icons.Default.Bolt,
                            contentDescription = "caché inteligente",
                            tint = accent,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
            if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.PENDING) {
                val fraction = if (entity.expectedBytes > 0) {
                    entity.downloadedBytes.toFloat() / entity.expectedBytes.toFloat()
                } else 0f
                if (fraction > 0f) {
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .height(3.dp),
                        color = accent,
                        trackColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f),
                    )
                }
            }
        }

        when (status) {
            DownloadStatus.DOWNLOADING -> IconButton(onClick = onPause) {
                Icon(Icons.Default.Pause, "Pause", tint = colors.textSecondary)
            }
            DownloadStatus.PAUSED, DownloadStatus.PENDING -> IconButton(onClick = onResume) {
                Icon(Icons.Default.PlayArrow, "Resume", tint = accent)
            }
            DownloadStatus.FAILED -> IconButton(onClick = onRetry) {
                Icon(Icons.Default.Refresh, "Retry", tint = MaterialTheme.colorScheme.error)
            }
            DownloadStatus.COMPLETED -> {
                // Mostrar ícono según el kind: 💾 permanente, ⚡ caché
                // La acción "Conservar para siempre" para caché ahora usa Save
                if (kind == DownloadKind.CACHE) {
                    IconButton(onClick = onKeepForever) {
                        Icon(Icons.Default.Bolt, "Keep forever", tint = accent)
                    }
                } else if (kind == DownloadKind.PERMANENT) {
                    IconButton(onClick = onKeepForever) {
                        Icon(Icons.Default.Bolt, "Keep forever", tint = accent)
                    }
                }
            }
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Default.Delete, "Delete local copy", tint = colors.textSecondary)
        }
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1_000_000_000.0)
    bytes >= 1_000_000 -> "%.0f MB".format(bytes / 1_000_000.0)
    bytes >= 1_000 -> "%.0f KB".format(bytes / 1_000.0)
    else -> "$bytes B"
}
