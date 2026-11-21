package com.sofi.music.feature.auth

import com.sofi.music.core.common.Result
import com.sofi.music.core.datastore.CredentialStore
import com.sofi.music.core.model.AuthType
import com.sofi.music.core.model.Credentials
import com.sofi.music.core.model.Provider
import com.sofi.music.core.model.ProviderType
import com.sofi.music.provider.api.MusicProvider
import com.sofi.music.provider.api.ProviderCredentials
import com.sofi.music.provider.navidrome.NavidromeClient
import com.sofi.music.provider.navidrome.NavidromeProvider
import dagger.hilt.android.scopes.ViewModelScoped
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import javax.inject.Inject

data class ActiveProvider(
    val provider: Provider,
    val providerInstance: MusicProvider,
)

@ViewModelScoped
class AuthRepository @Inject constructor(
    private val credentialStore: CredentialStore,
    private val httpClientProvider: HttpClientProvider,
) {
    private val _activeProvider = MutableStateFlow<ActiveProvider?>(null)
    val activeProvider: StateFlow<ActiveProvider?> = _activeProvider.asStateFlow()

    suspend fun connectToNavidrome(
        serverUrl: String,
        username: String,
        password: String,
        apiKey: String?,
        providerName: String,
    ): Result<Provider> {
        val providerId = "NAVIDROME_${UUID.randomUUID()}"
        val credentials = ProviderCredentials(
            serverUrl = serverUrl,
            username = username.ifBlank { null },
            password = password.ifBlank { null },
            apiKey = apiKey?.ifBlank { null },
        )

        val instance = NavidromeProvider(
            com.sofi.music.provider.navidrome.NavidromeClient(httpClientProvider.create()),
            providerId,
        )
        return when (val result = instance.authenticate(credentials)) {
            is Result.Success<Unit> -> {
                val provider = Provider(
                    id = providerId,
                    type = ProviderType.NAVIDROME,
                    name = providerName.ifBlank { "Navidrome" },
                    serverUrl = serverUrl,
                    userId = username.ifBlank { null },
                    isActive = true,
                )
                credentialStore.saveCredentials(
                    providerId,
                    Credentials(
                        providerId = providerId,
                        serverUrl = serverUrl,
                        username = credentials.username,
                        password = credentials.password,
                        apiKey = credentials.apiKey,
                        authType = if (credentials.apiKey != null) AuthType.API_KEY else AuthType.PASSWORD,
                    ),
                )
                _activeProvider.value = ActiveProvider(provider, instance)
                Result.Success(provider)
            }
            is Result.Error -> result
            Result.Loading -> Result.Loading
        }
    }

    fun setActiveProvider(activeProvider: ActiveProvider?) {
        _activeProvider.value = activeProvider
    }

    fun disconnect() {
        _activeProvider.value?.let { active ->
            credentialStore.deleteCredentials(active.provider.id)
        }
        _activeProvider.value = null
    }
}
