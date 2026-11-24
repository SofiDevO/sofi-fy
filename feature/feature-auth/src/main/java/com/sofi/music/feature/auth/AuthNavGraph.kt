package com.sofi.music.feature.auth

import androidx.compose.runtime.Composable

/**
 * Exposed entry for app-level navigation graph.
 * Session restore is handled inside AuthViewModel (connects automatically
 * when a provider was saved on a previous run).
 */
@Composable
fun AuthRoute(onConnected: () -> Unit, providerType: String? = null) {
    AuthScreen(onConnected = onConnected, providerType = providerType)
}
