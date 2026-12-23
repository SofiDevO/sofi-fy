package com.sofi.music.core.providers

import com.sofi.music.core.datastore.SettingsStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn

/**
 * Single source of truth for the effective offline state.
 *
 * `effectiveOffline = manualOffline || !isOnline`.
 *
 * The manual switch is NEVER written when the network drops: connectivity
 * returning restores content automatically without the user touching a switch.
 */
@Singleton
class OfflineModeManager @Inject constructor(
    private val settings: SettingsStore,
    private val connectivity: ConnectivityObserver,
) {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val manualOffline: StateFlow<Boolean> = settings.observeOfflineMode()
        .stateIn(appScope, SharingStarted.Eagerly, false)

    val isOnline: StateFlow<Boolean> = connectivity.isOnline

    /**
     * During the first frame the persisted manual value may not have been read
     * yet; the startup screen already waits for the providers, so a brief
     * unfiltered frame is acceptable (documented in the spec).
     */
    val effectiveOffline: StateFlow<Boolean> =
        combine(manualOffline, isOnline) { manual, online -> manual || !online }
            .distinctUntilChanged()
            .stateIn(
                appScope,
                SharingStarted.Eagerly,
                !connectivity.isCurrentlyOnline(),
            )

    suspend fun setManualOffline(enabled: Boolean) = settings.setOfflineMode(enabled)

    suspend fun toggleManualOffline() {
        settings.setOfflineMode(!settings.observeOfflineMode().first())
    }

    /** Suspend snapshot for guards (search, radio, sync, lyrics, downloads). */
    suspend fun isOfflineNow(): Boolean =
        settings.observeOfflineMode().first() || !connectivity.isCurrentlyOnline()

    /** Wi-Fi check for discretionary work (prefetch must not spend mobile data). */
    fun isOnWifiNow(): Boolean = connectivity.isCurrentlyOnWifi()
}

/** Thrown/returned by guarded operations while the app is in offline mode. */
class OfflineException(message: String = "Sin conexión") : Exception(message)
