package com.sofi.music.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.theme.LocalAccent
import kotlinx.coroutines.launch

private sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data class Available(val info: AppUpdateInfo) : UpdateUiState
    data class Downloading(val info: AppUpdateInfo, val percent: Int) : UpdateUiState
    data class Failed(val info: AppUpdateInfo, val message: String) : UpdateUiState
    data class NeedsPermission(val info: AppUpdateInfo) : UpdateUiState
}

/**
 * Comprueba actualizaciones al abrir la app y ofrece instalarlas.
 *
 * El diálogo aparece solo si el manifiesto público declara una `version_code`
 * mayor que la instalada; el usuario puede posponer (no se vuelve a preguntar
 * en esa sesión).
 */
@Composable
fun AppUpdateHost(
    manager: AppUpdateManager,
) {
    var state by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        val info = manager.check() ?: return@LaunchedEffect
        state = UpdateUiState.Available(info)
    }

    when (val current = state) {
        UpdateUiState.Idle -> Unit
        is UpdateUiState.Available -> AlertDialog(
            onDismissRequest = { state = UpdateUiState.Idle },
            title = { Text("Nueva versión disponible") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "sofi-fy ${current.info.versionName} (código ${current.info.versionCode})",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    current.info.releaseNotes?.takeIf { it.isNotBlank() }?.let { notes ->
                        Text(
                            notes,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    state = UpdateUiState.Downloading(current.info, 0)
                    scope.launch {
                        runCatching {
                            manager.download(current.info) { percent ->
                                state = UpdateUiState.Downloading(current.info, percent)
                            }
                        }.onSuccess { apk ->
                            if (manager.canRequestInstall()) {
                                context.startActivity(manager.installIntent(apk))
                                state = UpdateUiState.Idle
                            } else {
                                state = UpdateUiState.NeedsPermission(current.info)
                            }
                        }.onFailure { error ->
                            state = UpdateUiState.Failed(
                                current.info,
                                error.message ?: "No se pudo descargar la actualización",
                            )
                        }
                    }
                }) { Text("Actualizar") }
            },
            dismissButton = {
                TextButton(onClick = { state = UpdateUiState.Idle }) { Text("Más tarde") }
            },
        )
        is UpdateUiState.Downloading -> AlertDialog(
            onDismissRequest = { },
            title = { Text("Descargando ${current.info.versionName}") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = LocalAccent.current)
                    Text(
                        "${current.percent}%",
                        modifier = Modifier.padding(top = 10.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = { },
        )
        is UpdateUiState.NeedsPermission -> AlertDialog(
            onDismissRequest = { state = UpdateUiState.Idle },
            title = { Text("Permiso necesario") },
            text = {
                Text(
                    "Android necesita tu permiso para instalar apps desconocidas " +
                        "antes de actualizar sofi-fy.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    context.startActivity(manager.installPermissionSettingsIntent())
                    state = UpdateUiState.Idle
                }) { Text("Abrir ajustes") }
            },
            dismissButton = {
                TextButton(onClick = { state = UpdateUiState.Idle }) { Text("Cancelar") }
            },
        )
        is UpdateUiState.Failed -> AlertDialog(
            onDismissRequest = { state = UpdateUiState.Idle },
            title = { Text("No se pudo actualizar") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(current.message, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Puedes descargarla manualmente desde la página de releases.",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Start,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { state = UpdateUiState.Idle }) { Text("Cerrar") }
            },
        )
    }
}
