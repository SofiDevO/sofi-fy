package com.sofi.music.core.providers

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn

/**
 * Network availability for the offline mode.
 *
 * Uses `NET_CAPABILITY_INTERNET` (the network is configured for internet), NOT
 * `NET_CAPABILITY_VALIDATED`: the user's Navidrome/Jellyfin may live on the LAN
 * without real internet access, and `VALIDATED` would declare the app offline
 * with local Wi-Fi working. A false "online" is acceptable — requests fail
 * softly and the manual switch is still available.
 */
@Singleton
class ConnectivityObserver @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val cm: ConnectivityManager? =
        context.getSystemService(ConnectivityManager::class.java)

    // Application scope: the observer lives as long as the process.
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val isOnline: StateFlow<Boolean> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(isCurrentlyOnline()) }
            override fun onLost(network: Network) { trySend(isCurrentlyOnline()) }
            override fun onCapabilitiesChanged(
                network: Network,
                caps: NetworkCapabilities,
            ) {
                trySend(isCurrentlyOnline())
            }
        }
        trySend(isCurrentlyOnline())
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
        awaitClose { runCatching { cm?.unregisterNetworkCallback(callback) } }
    }
        .distinctUntilChanged()
        .stateIn(appScope, SharingStarted.Eagerly, isCurrentlyOnline())

    fun isCurrentlyOnline(): Boolean {
        val manager = cm ?: return true // no service: assume online, let requests fail
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** True only on Wi-Fi (prefetch must never spend mobile data). */
    fun isCurrentlyOnWifi(): Boolean {
        val manager = cm ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }
}
