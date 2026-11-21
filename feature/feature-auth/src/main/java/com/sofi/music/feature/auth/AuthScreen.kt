package com.sofi.music.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun AuthScreen(
    onConnected: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.connectedProvider) {
        if (uiState.connectedProvider != null) onConnected()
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
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0D1117),
                            Color(0xFF161B22),
                            Color(0xFF0D1117),
                        ),
                    ),
                )
                .padding(padding),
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
                    color = Color(0xFF8B5CF6),
                )
                Text(
                    text = "Your music, anywhere",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFF8B949E),
                )

                Spacer(modifier = Modifier.height(28.dp))

                // ---- Provider type selector ----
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
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = Color(0xFF8B5CF6),
            selectedLabelColor = Color.White,
        ),
    )
}

@Composable
private fun LocalProviderCard(viewModel: AuthViewModel) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(24.dp))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Local library", style = MaterialTheme.typography.titleMedium, color = Color(0xFFE6EDF3))
        Text(
            "Play the music stored on this device. sofi-fy reads your MediaStore audio library automatically.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF8B949E),
        )
        Button(
            onClick = { viewModel.connect() },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
        ) {
            Text("Add local library", fontSize = 15.sp)
        }
    }
}

@Composable
private fun ServerCard(uiState: AuthUiState, viewModel: AuthViewModel) {
    var passwordVisible by remember { mutableStateOf(false) }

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
            color = Color(0xFFE6EDF3),
        )

        GlassField(
            value = uiState.serverUrl,
            onValueChange = viewModel::onServerUrlChange,
            label = "Server URL",
            placeholder = "https://music.example.com",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )

        if (uiState.selectedProvider == SelectedProvider.NAVIDROME) {
            // Password or API key toggle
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
                modifier = Modifier.fillMaxWidth(),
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
            // Login mode tabs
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

        when {
            uiState.selectedProvider == SelectedProvider.JELLYFIN &&
                uiState.jellyfinMode == JellyfinLoginMode.QUICK_CONNECT &&
                uiState.quickConnectCode == null -> {
                Button(
                    onClick = viewModel::startQuickConnect,
                    enabled = !uiState.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
                ) {
                    if (uiState.isLoading) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("Get Quick Connect code", fontSize = 15.sp)
                    }
                }
            }

            uiState.quickConnectCode != null -> {
                QuickConnectPanel(code = uiState.quickConnectCode!!)
            }

            else -> {
                Button(
                    onClick = viewModel::connect,
                    enabled = !uiState.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
                ) {
                    if (uiState.isLoading) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("Connect", fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickConnectPanel(code: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF6D28D9).copy(alpha = 0.15f), RoundedCornerShape(16.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Enter this code in your browser", color = Color(0xFF8B949E), style = MaterialTheme.typography.bodyMedium)
        Text(
            text = code,
            style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold, fontSize = 40.sp),
            color = Color.White,
        )
        Text(
            "Waiting for authorization…",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF8B949E),
        )
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            color = Color(0xFF8B5CF6),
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
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(14.dp),
        colors = glassFieldColors(),
    )
}

@Composable
private fun glassFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White.copy(alpha = 0.05f),
    unfocusedContainerColor = Color.White.copy(alpha = 0.03f),
    focusedBorderColor = Color(0xFF8B5CF6),
    unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
    focusedTextColor = Color(0xFFE6EDF3),
    unfocusedTextColor = Color(0xFFE6EDF3),
    focusedLabelColor = Color(0xFF90CAF9),
    unfocusedLabelColor = Color(0xFF8B949E),
)
