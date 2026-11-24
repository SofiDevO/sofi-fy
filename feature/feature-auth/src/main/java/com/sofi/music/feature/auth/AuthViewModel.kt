package com.sofi.music.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.common.Result
import com.sofi.music.core.model.Provider
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.network.HttpClientFactory
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.providers.ProviderManager
import com.sofi.music.provider.jellyfin.JellyfinClient
import com.sofi.music.provider.jellyfin.dto.QuickConnectResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    // If a provider was restored from a previous session, skip auth
    init {
        viewModelScope.launch {
            providerManager.ready.first { it }
            val restored = providerManager.providers.value.firstOrNull()
            if (restored != null) {
                _uiState.update { it.copy(connectedProvider = restored.provider) }
            }
        }
    }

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
                        // P0-5: show "Estamos importando tu biblioteca" while syncing.
                        _uiState.update { it.copy(isLoading = false, isImporting = true, errorMessage = null) }
                        viewModelScope.launch {
                            try {
                                libraryRepository.syncAll()
                            } catch (e: Exception) {
                                // Sync failure is non-fatal: the provider is connected.
                                _uiState.update { it.copy(errorMessage = "Sync warning: ${e.message}") }
                            } finally {
                                _uiState.update {
                                    it.copy(isImporting = false, connectedProvider = result.data, errorMessage = null)
                                }
                            }
                        }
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
                val init = client.quickConnectInit()
                _uiState.update { it.copy(isLoading = false, quickConnectCode = init.CodeName) }
                // Poll until the user authorizes in their browser
                while (isActive) {
                    delay(3_000)
                    val check = client.quickConnectCheck(init.Secret)
                    if (check.Authorized) {
                        val auth = client.authenticateWithQuickConnect(init.Secret)
                        val result = providerManager.connect(
                            type = ProviderType.JELLYFIN,
                            serverUrl = state.serverUrl,
                            username = auth.User.Name,
                            password = null,
                            apiKey = null,
                            displayName = state.providerName.ifBlank { "Jellyfin (${auth.User.Name})" },
                        )
                        when (result) {
                            is Result.Success -> _uiState.update {
                                it.copy(connectedProvider = result.data, quickConnectCode = null)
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
