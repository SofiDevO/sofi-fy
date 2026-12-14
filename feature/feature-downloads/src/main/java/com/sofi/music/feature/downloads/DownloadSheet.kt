package com.sofi.music.feature.downloads

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.AudioFormat
import com.sofi.music.core.model.DownloadDestination
import com.sofi.music.core.model.DownloadKind

/**
 * Download Sheet (UC-04): format picker recommending the default (Opus),
 * kind picker (Permanent vs Smart cache) and destination (Server disabled
 * until the v2 sink exists).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadSheet(
    viewModel: DownloadSheetViewModel,
    onDismiss: () -> Unit,
    sheetState: SheetState,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val cacheOn by viewModel.cacheEnabled.collectAsStateWithLifecycle()
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current

    if (!state.visible) return

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = colors.surfaceBase) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(state.title, style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(state.subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)

            if (state.isRemoval) {
                Text(
                    "Se eliminarán las copias descargadas de este elemento del dispositivo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            } else {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Format", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            AudioFormat.entries.forEach { format ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickableRow { viewModel.setFormat(format) },
                ) {
                    RadioButton(selected = state.format == format, onClick = { viewModel.setFormat(format) })
                    Column {
                        Text(
                            buildString {
                                append(format.label)
                                if (format == state.defaultFormat) append("  (recomendado)")
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        Text(format.detail, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text("Keep as", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            DownloadKind.entries.forEach { kind ->
                val enabled = kind == DownloadKind.PERMANENT || cacheOn
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickableRow(enabled) { viewModel.setKind(kind) },
                ) {
                    RadioButton(
                        selected = state.kind == kind,
                        enabled = enabled,
                        onClick = { if (enabled) viewModel.setKind(kind) },
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            kind.label(),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (enabled) colors.textPrimary else colors.textSecondary.copy(alpha = 0.5f),
                        )
                        Text(kind.description(), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text("Save to", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            DownloadDestination.entries.forEach { dest ->
                val enabled = dest.isSupported()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickableRow(enabled) { if (enabled) viewModel.setDestination(dest) },
                ) {
                    RadioButton(selected = state.destination == dest, enabled = enabled, onClick = { if (enabled) viewModel.setDestination(dest) })
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dest.label(), style = MaterialTheme.typography.titleMedium, color = if (enabled) colors.textPrimary else colors.textSecondary.copy(alpha = 0.5f))
                        if (!enabled) Text("Disponible en v2 (servidor)", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                    }
                }
            }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = viewModel::confirm,
                enabled = !state.busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
            ) {
                if (state.busy) {
                    CircularProgressIndicator(Modifier.height(20.dp).width(20.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text(
                        if (state.isRemoval) "Eliminar descarga" else "Descargar (${state.songIds.size})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Cancel", color = colors.textSecondary)
            }
        }
    }
}

private fun Modifier.clickableRow(enabled: Boolean = true, onClick: () -> Unit): Modifier =
    if (enabled) this.clickable(onClick = onClick) else this

private fun DownloadKind.label(): String = when (this) {
    DownloadKind.PERMANENT -> "Descarga permanente"
    DownloadKind.CACHE -> "Caché inteligente"
}

private fun DownloadKind.description(): String = when (this) {
    DownloadKind.PERMANENT -> "Funciona offline · la borras tú (por canción, álbum o en bloque)"
    DownloadKind.CACHE -> "Se autogestiona: se sobresale/elimina al superar el tamaño de caché reservado"
}

private fun DownloadDestination.label(): String = when (this) {
    DownloadDestination.DEVICE -> "Dispositivo"
    DownloadDestination.REMOTE -> "Servidor (remoto)"
}
