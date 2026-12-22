package com.sofi.music.feature.auth

import androidx.compose.runtime.Composable

/**
 * Entry point for the app-level navigation graph. Auth is only opened on
 * purpose (first run or "add server"); saved providers are restored at
 * startup by ProviderManager/AppViewModel.
 */
@Composable
fun AuthRoute(onConnected: () -> Unit, providerType: String? = null) {
    AuthScreen(onConnected = onConnected, providerType = providerType)
}
