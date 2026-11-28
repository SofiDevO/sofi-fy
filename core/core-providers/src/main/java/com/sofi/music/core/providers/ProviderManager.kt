package com.sofi.music.core.providers

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sofi.music.core.common.Result
import com.sofi.music.core.datastore.CredentialStore
import com.sofi.music.core.model.Credentials
import com.sofi.music.core.model.Provider
import com.sofi.music.core.model.ProviderType
import com.sofi.music.provider.api.MusicProvider
import com.sofi.music.provider.api.ProviderCredentials
import com.sofi.music.provider.jellyfin.JellyfinClient
import com.sofi.music.provider.jellyfin.JellyfinProvider
import com.sofi.music.provider.local.LocalProvider
import com.sofi.music.provider.navidrome.NavidromeClient
import com.sofi.music.provider.navidrome.NavidromeProvider
import com.sofi.music.core.network.HttpClientFactory
import com.sofi.music.core.providers.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Ver nota de corrupción en `PlaybackPersistence`: mismo patrón en los 3 stores. */
private val Context.providerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "providers",
    corruptionHandler = ReplaceFileCorruptionHandler {
        Log.w("SofiDataStore", "providers corrupto; se reinicia vacío")
        emptyPreferences()
    },
)

/**
 * Registry of configured music providers.
 * Persists provider config (DataStore) + credentials (EncryptedSharedPreferences),
 * and restores active providers on app start.
 */

@Singleton
class ProviderManager @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: Context,
    private val credentialStore: CredentialStore,
    private val httpClientFactory: HttpClientFactory,
    private val localProvider: LocalProvider,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val configKey = stringPreferencesKey("provider_configs")

    private val _providers = MutableStateFlow<List<RegisteredProvider>>(emptyList())
    val providers: StateFlow<List<RegisteredProvider>> = _providers.asStateFlow()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    data class RegisteredProvider(
        val provider: Provider,
        val instance: MusicProvider,
    )

    init {
        restoreProviders()
    }

    /** Load saved providers from DataStore + CredentialStore at startup. */
    private fun restoreProviders() {
        appScope.launch {
            try {
                val prefs = appContext.providerDataStore.data.firstOrNull()
                val configs = prefs?.get(configKey)
                    ?.let { raw -> runCatching { json.decodeFromString<List<PersistedProvider>>(raw) }.getOrNull() }
                    .orEmpty()

                val registered = configs.mapNotNull { config ->
                    val instance = instantiate(config.type, config.id) ?: return@mapNotNull null
                    val credentials = credentialStore.getCredentials(config.id)
                    if (credentials != null && config.type != ProviderType.LOCAL) {
                        // Re-authenticate silently (token restore for Subsonic = recompute, Jellyfin needs relogin if token invalid)
                        instance.authenticate(
                            ProviderCredentials(
                                serverUrl = credentials.serverUrl.orEmpty(),
                                username = credentials.username,
                                password = credentials.password,
                                apiKey = credentials.apiKey,
                            ),
                        )
                    }
                    RegisteredProvider(
                        provider = Provider(
                            id = config.id,
                            type = config.type,
                            name = config.name,
                            serverUrl = config.serverUrl,
                            userId = config.userId,
                            isActive = true,
                        ),
                        instance = instance,
                    )
                }
                // Merge instead of clobber: a provider connected while this
                // startup coroutine was in flight must not be lost. Existing
                // (newer) entries win over the restored snapshot.
                _providers.update { existing ->
                    (registered + existing).associateBy { it.provider.id }.values.toList()
                }
            } finally {
                _ready.value = true
            }
        }
    }

    suspend fun connect(
        type: ProviderType,
        serverUrl: String,
        username: String?,
        password: String?,
        apiKey: String?,
        displayName: String,
    ): Result<Provider> {
        val providerId = "${type.name}_${UUID.randomUUID()}"
        val instance = instantiate(type, providerId)
            ?: return Result.Error(IllegalStateException("Unknown provider type"))

        val credentials = ProviderCredentials(
            serverUrl = serverUrl,
            username = username?.ifBlank { null },
            password = password?.ifBlank { null },
            apiKey = apiKey?.ifBlank { null },
        )

        return when (val auth = instance.authenticate(credentials)) {
            is Result.Success<Unit> -> {
                val provider = Provider(
                    id = providerId,
                    type = type,
                    name = displayName.ifBlank { type.name },
                    serverUrl = serverUrl.takeIf { type != ProviderType.LOCAL },
                    userId = username?.ifBlank { null },
                    isActive = true,
                )
                if (type != ProviderType.LOCAL) {
                    credentialStore.saveCredentials(
                        providerId,
                        Credentials(
                            providerId = providerId,
                            serverUrl = serverUrl,
                            username = credentials.username,
                            password = credentials.password,
                            apiKey = credentials.apiKey,
                            authType = if (credentials.apiKey != null) {
                                com.sofi.music.core.model.AuthType.API_KEY
                            } else {
                                com.sofi.music.core.model.AuthType.PASSWORD
                            },
                        ),
                    )
                }
                _providers.update { it + RegisteredProvider(provider, instance) }
                persistConfigs()
                Result.Success(provider)
            }
            is Result.Error -> auth
            else -> Result.Error(IllegalStateException("Unexpected auth state"))
        }
    }

    suspend fun removeProvider(providerId: String) {
        credentialStore.deleteCredentials(providerId)
        _providers.update { list -> list.filterNot { it.provider.id == providerId } }
        persistConfigs()
    }

    fun instanceFor(providerId: String): MusicProvider? =
        _providers.value.find { it.provider.id == providerId }?.instance

    fun allInstances(): List<MusicProvider> = _providers.value.map { it.instance }

    private suspend fun persistConfigs() {
        val configs = _providers.value.map {
            PersistedProvider(
                id = it.provider.id,
                type = it.provider.type,
                name = it.provider.name,
                serverUrl = it.provider.serverUrl,
                userId = it.provider.userId,
            )
        }
        appContext.providerDataStore.edit { prefs ->
            prefs[configKey] = json.encodeToString<List<PersistedProvider>>(configs)
        }
    }

    private fun instantiate(type: ProviderType, providerId: String): MusicProvider? = when (type) {
        ProviderType.NAVIDROME -> NavidromeProvider(NavidromeClient(httpClientFactory.create()), providerId)
        ProviderType.JELLYFIN -> JellyfinProvider(JellyfinClient(httpClientFactory.create()), providerId)
        ProviderType.LOCAL -> localProvider
    }

    @Serializable
    private data class PersistedProvider(
        val id: String,
        val type: ProviderType,
        val name: String,
        val serverUrl: String?,
        val userId: String?,
    )
}
