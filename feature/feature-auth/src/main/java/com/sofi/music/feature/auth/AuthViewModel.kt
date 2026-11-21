package com.sofi.music.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.common.Result
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val apiKey: String = "",
    val providerName: String = "",
    val authType: AuthTypeSelection = AuthTypeSelection.PASSWORD,
    val isLoading: Boolean = false,
    val isConnected: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
)

enum class AuthTypeSelection {
    PASSWORD,
    API_KEY,
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        // Observe active provider
        viewModelScope.launch {
            authRepository.activeProvider.collect { active ->
                _uiState.update { state ->
                    state.copy(
                        isConnected = active != null,
                        providerName = active?.provider?.name ?: state.providerName,
                    )
                }
            }
        }
    }

    fun onServerUrlChange(value: String) = _uiState.update { it.copy(serverUrl = value, errorMessage = null) }
    fun onUsernameChange(value: String) = _uiState.update { it.copy(username = value, errorMessage = null) }
    fun onPasswordChange(value: String) = _uiState.update { it.copy(password = value, errorMessage = null) }
    fun onApiKeyChange(value: String) = _uiState.update { it.copy(apiKey = value, errorMessage = null) }
    fun onProviderNameChange(value: String) = _uiState.update { it.copy(providerName = value, errorMessage = null) }
    fun onAuthTypeChange(value: AuthTypeSelection) = _uiState.update { it.copy(authType = value, errorMessage = null) }

    fun connect() {
        val state = _uiState.value
        if (state.serverUrl.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Server URL is required") }
            return
        }
        if (state.authType == AuthTypeSelection.PASSWORD) {
            if (state.username.isBlank() || state.password.isBlank()) {
                _uiState.update { it.copy(errorMessage = "Username and password are required") }
                return
            }
        } else {
            if (state.apiKey.isBlank()) {
                _uiState.update { it.copy(errorMessage = "API key is required") }
                return
            }
        }

        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            val result = authRepository.connectToNavidrome(
                serverUrl = state.serverUrl.trim(),
                username = state.username,
                password = state.password,
                apiKey = state.apiKey.takeIf { state.authType == AuthTypeSelection.API_KEY },
                providerName = state.providerName,
            )
            _uiState.update { current ->
                when (result) {
                    is Result.Success -> current.copy(
                        isLoading = false,
                        isConnected = true,
                        successMessage = "Connected to ${result.data.name}",
                        errorMessage = null,
                    )
                    is Result.Error -> current.copy(
                        isLoading = false,
                        isConnected = false,
                        errorMessage = result.exception.message ?: "Connection failed",
                    )
                    Result.Loading -> current.copy(isLoading = true)
                }
            }
        }
    }

    fun disconnect() {
        authRepository.disconnect()
        _uiState.update {
            AuthUiState(providerName = it.providerName)
        }
    }

    fun dismissError() = _uiState.update { it.copy(errorMessage = null) }
    fun dismissSuccess() = _uiState.update { it.copy(successMessage = null) }
}
