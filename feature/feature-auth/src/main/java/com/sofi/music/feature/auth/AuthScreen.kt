package com.sofi.music.feature.auth

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    onConnected: () -> Unit,
    providerType: String? = null,
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current

    // P0-8: preselect the provider chip when arriving from AddMusicScreen.
    LaunchedEffect(providerType) {
        if (providerType != null) {
            val selected = when (providerType) {
                "NAVIDROME" -> SelectedProvider.NAVIDROME
                "JELLYFIN" -> SelectedProvider.JELLYFIN
                "LOCAL" -> SelectedProvider.LOCAL
                else -> null
            }
            selected?.let { viewModel.selectProvider(it) }
        }
    }

    LaunchedEffect(uiState.connectedProvider) {
        if (uiState.connectedProvider != null && !uiState.isImporting) onConnected()
    }

    // P0-5: overlay while importing library after connect.
    if (uiState.isImporting) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background.copy(alpha = 0.92f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(
                    modifier = Modifier.size(48.dp),
                    color = accent,
                    strokeWidth = 4.dp,
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "Estamos importando tu biblioteca",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Esto puede tardar unos minutos…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { snackbarHostState.showSnackbar(it) }
        viewModel.dismissError()
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(padding)
                .imePadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(40.dp))

                Text(
                    text = "sofi-fy",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 48.sp,
                    ),
                    color = accent,
                )
                Text(
                    text = "Your music, anywhere",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary,
                )

                Spacer(modifier = Modifier.height(28.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProviderChip("Navidrome", uiState.selectedProvider == SelectedProvider.NAVIDROME) {
                        viewModel.selectProvider(SelectedProvider.NAVIDROME)
                    }
                    ProviderChip("Jellyfin", uiState.selectedProvider == SelectedProvider.JELLYFIN) {
                        viewModel.selectProvider(SelectedProvider.JELLYFIN)
                    }
                    ProviderChip("Local", uiState.selectedProvider == SelectedProvider.LOCAL) {
                        viewModel.selectProvider(SelectedProvider.LOCAL)
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (uiState.selectedProvider == SelectedProvider.LOCAL) {
                    LocalProviderCard(viewModel)
                } else {
                    ServerCard(uiState, viewModel)
                }
            }
        }
    }
}

@Composable
private fun ProviderChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val accent = LocalAccent.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accent,
            selectedLabelColor = Color.White,
        ),
    )
}

@Composable
private fun LocalProviderCard(viewModel: AuthViewModel) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var denied by remember { mutableStateOf(false) }

    // SAF directory picker: the per-folder grant is persisted by the provider,
    // so no runtime audio permission is needed to read the user's selection.
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) viewModel.connectLocalDirectory(uri)
    }

    // Symfonium-style "audio permission" path: index what MediaStore already
    // knows about the device instead of picking a folder.
    val permissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.all { it }) viewModel.connect() else denied = true
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(24.dp))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Local library", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Text(
            "Elige la carpeta donde guardas tu música o usa la biblioteca de audio del dispositivo. sofi-fy escanea las canciones y las agrega a tu biblioteca.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        if (denied) {
            Text(
                "Permiso de audio denegado. Actívalo en Ajustes del sistema para usar la biblioteca del dispositivo.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFFF6B6B),
            )
        }
        Button(
            onClick = { folderPicker.launch(null) },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accent),
        ) {
            Text("Elegir carpeta de música", fontSize = 15.sp)
        }
        TextButton(
            onClick = {
                val granted = permissions.all {
                    context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
                }
                if (granted) viewModel.connect() else permissionLauncher.launch(permissions)
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Usar la biblioteca del dispositivo", color = colors.textSecondary)
        }
    }
}

@Composable
private fun ServerCard(uiState: AuthUiState, viewModel: AuthViewModel) {
    var passwordVisible by remember { mutableStateOf(false) }
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(24.dp))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = if (uiState.selectedProvider == SelectedProvider.NAVIDROME)
                "Connect to Navidrome"
            else
                "Connect to Jellyfin",
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )

        if (uiState.selectedProvider == SelectedProvider.JELLYFIN) {
            Text(
                text = "Se requiere Jellyfin 12 o superior.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFFFB74D),
            )
        }

        GlassField(
            value = uiState.serverUrl,
            onValueChange = viewModel::onServerUrlChange,
            label = "Server URL",
            placeholder = "https://music.example.com",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )

        if (uiState.selectedProvider == SelectedProvider.NAVIDROME) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProviderChip("Password", !uiState.useApiKey) { viewModel.toggleUseApiKey() }
                ProviderChip("API Key", uiState.useApiKey) { viewModel.toggleUseApiKey() }
            }
        }

        if (uiState.selectedProvider == SelectedProvider.NAVIDROME && uiState.useApiKey) {
            GlassField(uiState.username, viewModel::onUsernameChange, "Username", null)
            GlassField(uiState.apiKey, viewModel::onApiKeyChange, "API Key", null)
        } else {
            GlassField(uiState.username, viewModel::onUsernameChange, "Username", null)

            OutlinedTextField(
                value = uiState.password,
                onValueChange = viewModel::onPasswordChange,
                label = { Text("Password") },
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus(),
                singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = glassFieldColors(),
            )
        }

        GlassField(uiState.providerName, viewModel::onProviderNameChange, "Display name (optional)", "My server")

        if (uiState.selectedProvider == SelectedProvider.JELLYFIN) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProviderChip("Password", uiState.jellyfinMode == JellyfinLoginMode.PASSWORD) {
                    viewModel.setJellyfinMode(JellyfinLoginMode.PASSWORD)
                }
                ProviderChip("Quick Connect", uiState.jellyfinMode == JellyfinLoginMode.QUICK_CONNECT) {
                    viewModel.setJellyfinMode(JellyfinLoginMode.QUICK_CONNECT)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        val quickConnect = uiState.selectedProvider == SelectedProvider.JELLYFIN &&
            uiState.jellyfinMode == JellyfinLoginMode.QUICK_CONNECT

        when {
            quickConnect && uiState.quickConnectCode == null -> PrimaryButton(
                enabled = !uiState.isLoading,
                onClick = viewModel::startQuickConnect,
                loading = uiState.isLoading,
                label = "Get Quick Connect code",
            )

            quickConnect && uiState.quickConnectCode != null ->
                QuickConnectPanel(code = uiState.quickConnectCode.orEmpty())

            else -> PrimaryButton(
                enabled = !uiState.isLoading,
                onClick = viewModel::connect,
                loading = uiState.isLoading,
                label = "Connect",
            )
        }
    }
}

/**
 * P0-2: keeps a focused field visible above the IME — the scroll container is
 * resized by [imePadding], and this scrolls the field into the visible area.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.bringIntoViewOnFocus(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    return this
        .bringIntoViewRequester(requester)
        .onFocusChanged { if (it.isFocused) scope.launch { requester.bringIntoView() } }
}

/** One button shape for all primary actions (DRY). */
@Composable
private fun PrimaryButton(
    enabled: Boolean,
    loading: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = LocalAccent.current),
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
        } else {
            Text(label, fontSize = 15.sp)
        }
    }
}

@Composable
private fun QuickConnectPanel(code: String) {
    val colors = LocalBaseThemeColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LocalAccent.current.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Enter this code in your browser", color = colors.textSecondary, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = code,
            style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold, fontSize = 40.sp),
            color = colors.textPrimary,
        )
        Text(
            "Waiting for authorization…",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            color = LocalAccent.current,
            strokeWidth = 3.dp,
        )
    }
}

@Composable
private fun GlassField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String?,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewOnFocus(),
        singleLine = true,
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(14.dp),
        colors = glassFieldColors(),
    )
}

/** One field color set — shared by all auth inputs (DRY, token-based). */
@Composable
private fun glassFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White.copy(alpha = 0.05f),
    unfocusedContainerColor = Color.White.copy(alpha = 0.03f),
    focusedBorderColor = LocalAccent.current,
    unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
    focusedTextColor = LocalBaseThemeColors.current.textPrimary,
    unfocusedTextColor = LocalBaseThemeColors.current.textPrimary,
    focusedLabelColor = LocalAccent.current,
    unfocusedLabelColor = LocalBaseThemeColors.current.textSecondary,
)
