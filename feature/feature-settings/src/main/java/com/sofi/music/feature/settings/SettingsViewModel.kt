package com.sofi.music.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.model.DownloadKind
import com.sofi.music.core.providers.DownloadRepository
import com.sofi.music.core.providers.ProviderManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Makes the previously unreachable SettingsStore/DownloadRepository knobs editable. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsStore,
    private val downloads: DownloadRepository,
    private val providerManager: ProviderManager,
) : ViewModel() {

    // ---------- P0-7: múltiples servidores ----------

    /** Connected providers (Subsonic/Jellyfin/Local), shown in Settings. */
    val providers: StateFlow<List<ProviderManager.RegisteredProvider>> =
        providerManager.providers
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Disconnect a server: drops credentials + config, keeps the rest. */
    fun removeProvider(providerId: String) = viewModelScope.launch {
        providerManager.removeProvider(providerId)
    }

    val themeName: StateFlow<String> = settings.observeBaseThemeName()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "Midnight")

    val normalizeVolume: StateFlow<Boolean> = settings.observeNormalizeVolume()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val cacheLimitMb: StateFlow<Int> = settings.observeCacheLimitMb()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsStore.DEFAULT_CACHE_LIMIT_MB)

    val downloadFormat: StateFlow<String> = settings.observeDefaultDownloadFormat()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "OPUS")

    // ---------- Personalización (UC-09 / Fase 7) ----------

    // Glass intensity is fixed by design (decisión #1); the stored preference is
    // kept for compatibility but no longer exposed or applied.
    val highContrast: StateFlow<Boolean> = settings.observeHighContrast()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** V1.1-3: global animations switch (UC-09). */
    val animationsEnabled: StateFlow<Boolean> = settings.observeAnimationsEnabled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** ARGB background used by the Custom base theme. */
    val customBaseColor: StateFlow<Long> = settings.observeCustomBaseColor()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            SettingsStore.DEFAULT_CUSTOM_BASE_COLOR,
        )

    private val _cacheUsedBytes = MutableStateFlow(0L)
    val cacheUsedBytes: StateFlow<Long> = _cacheUsedBytes.asStateFlow()

    init {
        refreshCacheUsage()
    }

    fun setTheme(name: String) = viewModelScope.launch { settings.setBaseThemeName(name) }

    fun setNormalizeVolume(enabled: Boolean) =
        viewModelScope.launch { settings.setNormalizeVolume(enabled) }

    fun setDownloadFormat(format: String) =
        viewModelScope.launch { settings.setDefaultDownloadFormat(format) }

    fun setCacheLimitMb(mb: Int) = viewModelScope.launch {
        downloads.setCacheLimitMb(mb)
        refreshCacheUsage()
    }

    fun setHighContrast(enabled: Boolean) = viewModelScope.launch {
        settings.setHighContrast(enabled)
    }

    /** V1.1-3: global animations switch (UC-09). */
    fun setAnimationsEnabled(enabled: Boolean) = viewModelScope.launch {
        settings.setAnimationsEnabled(enabled)
    }

    fun setCustomBaseColor(argb: Long) = viewModelScope.launch {
        settings.setCustomBaseColor(argb)
        // Choosing a color implies the Custom palette.
        settings.setBaseThemeName("Custom")
    }

    fun clearCache() = viewModelScope.launch {
        downloads.deleteAllOfKind(DownloadKind.CACHE)
        refreshCacheUsage()
    }

    fun refreshCacheUsage() = viewModelScope.launch {
        _cacheUsedBytes.value = downloads.cacheBytes()
    }
}
