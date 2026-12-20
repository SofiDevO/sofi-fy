package com.sofi.music.feature.auth

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.common.Result
import com.sofi.music.core.model.Provider
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.network.HttpClientFactory
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.providers.ProviderManager
import com.sofi.music.core.providers.di.ApplicationScope
import com.sofi.music.provider.jellyfin.JellyfinClient
import com.sofi.music.provider.jellyfin.dto.QuickConnectResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SelectedProvider { NAVIDROME, JELLYFIN, LOCAL }
enum class JellyfinLoginMode { PASSWORD, QUICK_CONNECT }

data class AuthUiState(
    val selectedProvider: SelectedProvider = SelectedProvider.NAVIDROME,
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val apiKey: String = "",
    val useApiKey: Boolean = false,
    val providerName: String = "",
    val jellyfinMode: JellyfinLoginMode = JellyfinLoginMode.PASSWORD,
    val quickConnectCode: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val connectedProvider: Provider? = null,
    /** P0-5: shows "Estamos importando tu biblioteca" while syncing after connect. */
    val isImporting: Boolean = false,
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val providerManager: ProviderManager,
    private val httpClientFactory: HttpClientFactory,
    private val libraryRepository: LibraryRepository,
    // Outlives this screen: the post-connect sync must not die when the auth
    // destination is popped right after navigating Home.
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    // No auto-skip here: the app always starts at Home, and this screen is only
    // reached on purpose (add another server). Pre-setting connectedProvider
    // from an already restored provider closed the form instantly.

    fun selectProvider(provider: SelectedProvider) =
        _uiState.update { it.copy(selectedProvider = provider, errorMessage = null) }

    fun onServerUrlChange(value: String) = _uiState.update { it.copy(serverUrl = value, errorMessage = null) }
    fun onUsernameChange(value: String) = _uiState.update { it.copy(username = value, errorMessage = null) }
    fun onPasswordChange(value: String) = _uiState.update { it.copy(password = value, errorMessage = null) }
    fun onApiKeyChange(value: String) = _uiState.update { it.copy(apiKey = value, errorMessage = null) }
    fun onProviderNameChange(value: String) = _uiState.update { it.copy(providerName = value, errorMessage = null) }
    fun toggleUseApiKey() = _uiState.update { it.copy(useApiKey = !it.useApiKey, errorMessage = null) }
    fun setJellyfinMode(mode: JellyfinLoginMode) =
        _uiState.update { it.copy(jellyfinMode = mode, quickConnectCode = null, errorMessage = null) }

    fun connect() {
        val state = _uiState.value
        if (state.serverUrl.isBlank() && state.selectedProvider != SelectedProvider.LOCAL) {
            _uiState.update { it.copy(errorMessage = "Server URL is required") }
            return
        }
        if (!state.useApiKey && state.selectedProvider == SelectedProvider.NAVIDROME) {
            if (state.username.isBlank() || state.password.isBlank()) {
                _uiState.update { it.copy(errorMessage = "Username and password are required") }
                return
            }
        }

        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            val type = when (state.selectedProvider) {
                SelectedProvider.NAVIDROME -> ProviderType.NAVIDROME
                SelectedProvider.JELLYFIN -> ProviderType.JELLYFIN
                SelectedProvider.LOCAL -> ProviderType.LOCAL
            }
            try {
                when (val result = providerManager.connect(
                    type = type,
                    serverUrl = state.serverUrl.trim(),
                    username = if (state.useApiKey) null else state.username.ifBlank { null },
                    password = if (state.useApiKey) null else state.password.ifBlank { null },
                    apiKey = state.apiKey.takeIf { state.useApiKey }?.ifBlank { null },
                    displayName = state.providerName,
                )) {
                    is Result.Success -> {
                        // P0-12: navigate to Home IMMEDIATELY after auth succeeds.
                        // The library sync runs app-scoped in the background; don't
                        // make the user wait on the login screen for it.
                        _uiState.update {
                            it.copy(isLoading = false, isImporting = false, connectedProvider = result.data, errorMessage = null)
                        }
                        // Kick off sync in the background (non-blocking).
                        syncInBackground()
                    }
                    is Result.Error -> _uiState.update {
                        it.copy(isLoading = false, errorMessage = "Connection failed: ${result.exception.message}")
                    }
                    Result.Loading -> Unit
                }
            } catch (e: Exception) {
                // P0-12: catch ALL exceptions so the button never silently fails.
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = "Connection error: ${e.message ?: "unknown"}")
                }
            }
        }
    }

    /**
     * Local library: the system directory picker already returned a persisted
     * tree grant, so no runtime audio permission is needed. The folder is
     * scanned on the following sync and its songs land in Room.
     */
    fun connectLocalDirectory(uri: Uri) {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            when (val result = providerManager.connectLocalDirectory(uri)) {
                is Result.Success -> {
                    _uiState.update {
                        it.copy(isLoading = false, connectedProvider = result.data, errorMessage = null)
                    }
                    syncInBackground()
                }
                is Result.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = "No se pudo abrir la carpeta: ${result.exception.message}")
                }
                Result.Loading -> Unit
            }
        }
    }

    /** Library refresh after a connection: app-scoped so navigation can't cancel it. */
    private fun syncInBackground() {
        appScope.launch {
            // Sync failure is non-fatal: the provider stays connected.
            runCatching { libraryRepository.syncAll() }
        }
    }

    // ---- Jellyfin Quick Connect ----

    fun startQuickConnect() {
        val state = _uiState.value
        if (state.serverUrl.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Server URL is required for Quick Connect") }
            return
        }
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            val client = JellyfinClient(httpClientFactory.create())
            try {
                // The client has no server URL by default: without this the
                // request went to localhost:80.
                client.updateConnection(state.serverUrl.trimEnd('/'), userId = "", accessToken = null)
                val init = client.quickConnectInit()
                _uiState.update { it.copy(isLoading = false, quickConnectCode = init.Code) }
                // Poll until the user authorizes in their browser
                while (isActive) {
                    delay(3_000)
                    val check = client.quickConnectCheck(init.Secret)
                    if (check.Authenticated) {
                        val auth = client.authenticateWithQuickConnect(init.Secret)
                        val result = providerManager.connect(
                            type = ProviderType.JELLYFIN,
                            serverUrl = state.serverUrl,
                            username = auth.User.Name,
                            password = null,
                            // Quick Connect already produced a session token.
                            apiKey = auth.AccessToken,
                            displayName = state.providerName.ifBlank { "Jellyfin (${auth.User.Name})" },
                        )
                        when (result) {
                            is Result.Success -> {
                                _uiState.update {
                                    it.copy(connectedProvider = result.data, quickConnectCode = null)
                                }
                                syncInBackground()
                            }
                            is Result.Error -> _uiState.update {
                                it.copy(errorMessage = "Quick Connect failed: ${result.exception.message}")
                            }
                            Result.Loading -> Unit
                        }
                        break
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, quickConnectCode = null, errorMessage = e.message)
                }
            }
        }
    }

    fun dismissError() = _uiState.update { it.copy(errorMessage = null) }
}
