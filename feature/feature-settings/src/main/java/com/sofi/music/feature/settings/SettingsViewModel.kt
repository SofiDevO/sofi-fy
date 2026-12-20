package com.sofi.music.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.common.getOrThrow
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.media.PlaybackController
import com.sofi.music.core.model.DownloadKind
import com.sofi.music.core.model.StreamQuality
import com.sofi.music.core.providers.AdminRepository
import com.sofi.music.core.providers.DownloadRepository
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.providers.LyricsRepository
import com.sofi.music.core.providers.OfflineModeManager
import com.sofi.music.core.providers.ProviderManager
import com.sofi.music.provider.api.ServerCapabilities
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

/** Makes the previously unreachable SettingsStore/DownloadRepository knobs editable. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsStore,
    private val downloads: DownloadRepository,
    private val providerManager: ProviderManager,
    private val libraryRepository: LibraryRepository,
    private val adminRepository: AdminRepository,
    private val lyricsRepository: LyricsRepository,
    private val offlineMode: OfflineModeManager,
    private val playbackController: PlaybackController,
) : ViewModel() {

    // ---------- Fase D: offline mode ----------

    /** Persisted manual switch (never toggled by connectivity). */
    val manualOffline: StateFlow<Boolean> = offlineMode.manualOffline

    val isOnline: StateFlow<Boolean> = offlineMode.isOnline

    /** `manual || !isOnline`; the library already filters on this value. */
    val effectiveOffline: StateFlow<Boolean> = offlineMode.effectiveOffline

    fun setOfflineMode(enabled: Boolean) {
        viewModelScope.launch { offlineMode.setManualOffline(enabled) }
    }

    // ---------- P0-7: múltiples servidores ----------

    /** Connected providers (Subsonic/Jellyfin/Local), shown in Settings. */
    val providers: StateFlow<List<ProviderManager.RegisteredProvider>> =
        providerManager.providers
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Sign out of a server: drops credentials, config and its cached library. */
    fun removeProvider(providerId: String) = viewModelScope.launch {
        libraryRepository.removeProviderLibrary(providerId)
        providerManager.removeProvider(providerId)
        adminRepository.refresh()
    }

    /** Local folders picked with the system directory picker. */
    val localDirectories: StateFlow<List<String>> = providerManager.localDirectories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addLocalDirectory(uri: android.net.Uri) = viewModelScope.launch {
        providerManager.addLocalDirectory(uri)
        libraryRepository.syncAll()
    }

    fun removeLocalDirectory(uri: String) = viewModelScope.launch {
        providerManager.removeLocalDirectory(uri)
        libraryRepository.syncAll()
    }

    /** Option A: manual rescan of the local library (tags, art, .lrc, folders). */
    private val _localScanStatus = MutableStateFlow<String?>(null)
    val localScanStatus: StateFlow<String?> = _localScanStatus.asStateFlow()

    fun enrichLocalLibrary() = viewModelScope.launch {
        _localScanStatus.value = "Escaneando biblioteca local…"
        providerManager.invalidateLocalLibrary()
        _localScanStatus.value = when (val result = libraryRepository.syncLocal()) {
            is com.sofi.music.core.common.Result.Success ->
                "Biblioteca local actualizada (${result.data} canciones)"
            is com.sofi.music.core.common.Result.Error ->
                "No se pudo escanear: ${result.exception.message}"
            else -> null
        }
    }

    /** Option A: online lyrics fallback (LRCLIB); off by default. */
    val onlineLyricsEnabled: StateFlow<Boolean> = settings.observeOnlineLyricsEnabled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setOnlineLyrics(enabled: Boolean) = viewModelScope.launch {
        settings.setOnlineLyricsEnabled(enabled)
    }

    /**
     * Immediate feedback for the online-lyrics switch: looks the current
     * track up now and reports whether lyrics exist and where they came from.
     */
    private val _onlineLyricsProbe = MutableStateFlow<String?>(null)
    val onlineLyricsProbe: StateFlow<String?> = _onlineLyricsProbe.asStateFlow()

    fun probeOnlineLyrics() = viewModelScope.launch {
        if (!onlineLyricsEnabled.value) {
            _onlineLyricsProbe.value = "Activa «Letras en línea» primero"
            return@launch
        }
        val track = playbackController.nowPlaying.value
        if (track == null) {
            _onlineLyricsProbe.value = "Reproduce una canción primero"
            return@launch
        }
        _onlineLyricsProbe.value = "Buscando letras de «${track.title}»…"
        _onlineLyricsProbe.value = when (
            val result = lyricsRepository.getLyrics(track.trackId, track.artist, track.title)
        ) {
            is com.sofi.music.core.common.Result.Success ->
                "Letras disponibles (${result.data.source.name.lowercase()}) para «${track.title}»"
            is com.sofi.music.core.common.Result.Error ->
                "Sin letras para «${track.title}»: ${result.exception.message ?: "no encontradas"}"
            else -> null
        }
    }

    /**
     * P1-19: OpenSubsonic extensions of the active server. Refreshed whenever
     * the provider list changes (connect/disconnect/re-auth), so the UI never
     * shows stale capabilities. Empty for Jellyfin/Local.
     */
    private val _serverCapabilities = MutableStateFlow(ServerCapabilities())
    val serverCapabilities: StateFlow<ServerCapabilities> = _serverCapabilities.asStateFlow()

    init {
        viewModelScope.launch {
            providerManager.providers.collect {
                _serverCapabilities.value = libraryRepository.serverCapabilities()
            }
        }
    }

    val themeName: StateFlow<String> = settings.observeBaseThemeName()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "Midnight")

    val normalizeVolume: StateFlow<Boolean> = settings.observeNormalizeVolume()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** P1-17: radio autoplay when the queue ends. */
    val radioAutoplay: StateFlow<Boolean> = settings.observeRadioAutoplay()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val cacheLimitMb: StateFlow<Int> = settings.observeCacheLimitMb()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsStore.DEFAULT_CACHE_LIMIT_MB)

    val downloadFormat: StateFlow<String> = settings.observeDefaultDownloadFormat()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "OPUS")

    /** P1-21: streaming quality; downloads are unaffected. */
    val streamQuality: StateFlow<StreamQuality> = settings.observeStreamQuality()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StreamQuality.ORIGINAL)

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

    // ---------- P1-16: continuidad entre dispositivos ----------

    data class ResumePoint(
        val songId: String,
        val title: String,
        val positionMs: Long,
    )

    private val _bookmarks = MutableStateFlow<List<ResumePoint>>(emptyList())
    val bookmarks: StateFlow<List<ResumePoint>> = _bookmarks.asStateFlow()

    private val _continuityStatus = MutableStateFlow<String?>(null)
    val continuityStatus: StateFlow<String?> = _continuityStatus.asStateFlow()

    /** Settings asks for confirmation before overwriting a queue in use. */
    fun hasActiveQueue(): Boolean = libraryRepository.hasActiveQueue()

    fun refreshBookmarks() = viewModelScope.launch {
        _bookmarks.value = libraryRepository.getServerBookmarks().mapNotNull { bookmark ->
            libraryRepository.getSong(bookmark.songId)?.let { song ->
                ResumePoint(bookmark.songId, song.title, bookmark.positionMs)
            }
        }
    }

    fun restoreServerQueue() = viewModelScope.launch {
        val restored = libraryRepository.restoreServerQueue()
        _continuityStatus.value = if (restored >= 0) {
            "Cola del servidor restaurada ($restored canciones)"
        } else {
            "No hay cola guardada en el servidor"
        }
    }

    fun resumeBookmark(songId: String, positionMs: Long) = viewModelScope.launch {
        val ok = libraryRepository.resumeBookmark(songId, positionMs)
        _continuityStatus.value = if (ok) "Reanudando desde ${formatTime(positionMs)}" else
            "Esa canción no está en la biblioteca local"
    }

    private fun formatTime(ms: Long): String {
        val total = ms / 1_000L
        return "%d:%02d".format(total / 60L, total % 60L)
    }

    // ---------- P1-20: server administration ----------

    val adminState: StateFlow<AdminRepository.AdminState> = adminRepository.state

    fun refreshAdmin() = viewModelScope.launch { adminRepository.refresh() }

    fun startServerScan() = viewModelScope.launch {
        adminRepository.startScan()
        adminRepository.refresh()
    }

    fun selectMusicFolder(folderId: String?) = viewModelScope.launch {
        adminRepository.selectFolder(folderId)
    }

    // ---------- P1-22: botón «Sincronizar» (escaneo + biblioteca + letras) ----------

    enum class SyncStatus { Idle, Syncing, Done, Failed }

    private val _syncStatus = MutableStateFlow(SyncStatus.Idle)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    /**
     * Una sola acción: (1) dispara escaneo del servidor (`startScan`, tolera
     * servidores sin soporte) + `LibraryRepository.syncAll()`, y (2) invalida
     * la caché de letras de la biblioteca (memoria + Room `lyrics_cache`) para
     * que se redescargen. Feedback por [syncStatus]; degradación limpia.
     */
    fun synchronize() = viewModelScope.launch {
        // Fase E: no sync while offline.
        if (offlineMode.isOfflineNow()) {
            _syncStatus.value = SyncStatus.Failed
            return@launch
        }
        if (_syncStatus.value == SyncStatus.Syncing) return@launch
        _syncStatus.value = SyncStatus.Syncing
        val ok = runCatching {
            // 1. Escaneo del servidor (si no expone escaneo, no rompe nada).
            runCatching { adminRepository.startScan() }
            // 2. Re-sync de biblioteca.
            libraryRepository.syncAll().getOrThrow()
            // 3. Letras: invalidar caché; se recarga bajo demanda.
            lyricsRepository.invalidateAll()
        }.isSuccess
        _syncStatus.value = if (ok) SyncStatus.Done else SyncStatus.Failed
    }

    fun resetSyncStatus() { _syncStatus.value = SyncStatus.Idle }

    /** Last public link created, consumed by the UI to copy it once. */
    private val _sharedUrl = MutableStateFlow<String?>(null)
    val sharedUrl: StateFlow<String?> = _sharedUrl.asStateFlow()

    fun shareCurrentTrack(description: String?, expiresAtMillis: Long?) =
        viewModelScope.launch {
            val created = adminRepository.shareCurrentTrack(description, expiresAtMillis)
            _sharedUrl.value = created?.url
        }

    fun consumeSharedUrl() { _sharedUrl.value = null }

    fun deleteShare(shareId: String) = viewModelScope.launch {
        adminRepository.deleteShare(shareId)
    }

    init {
        refreshCacheUsage()
        refreshBookmarks()
        refreshAdmin()
    }

    fun setTheme(name: String) = viewModelScope.launch { settings.setBaseThemeName(name) }

    fun setNormalizeVolume(enabled: Boolean) =
        viewModelScope.launch { settings.setNormalizeVolume(enabled) }

    /** P1-17: radio autoplay when the queue ends. */
    fun setRadioAutoplay(enabled: Boolean) =
        viewModelScope.launch { settings.setRadioAutoplay(enabled) }

    fun setDownloadFormat(format: String) =
        viewModelScope.launch { settings.setDefaultDownloadFormat(format) }

    /** P1-21: applies to the next stream URL resolved (never to downloads). */
    fun setStreamQuality(quality: StreamQuality) =
        viewModelScope.launch { settings.setStreamQuality(quality) }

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
