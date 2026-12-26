package com.sofi.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.providers.ProviderManager
import com.sofi.music.core.model.ProviderType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Decides the very first screen BEFORE the nav graph mounts.
 * Restored providers mean the user is already signed in, so the auth form
 * must never flash on cold start (QA física 2026-11-22).
 */
enum class AppStartState { LOADING, NEEDS_AUTH, READY }

@HiltViewModel
class AppViewModel @Inject constructor(
    providerManager: ProviderManager,
) : ViewModel() {

    /** LAN Jam is only offered when at least one Navidrome server exists. */
    val jamAvailable: StateFlow<Boolean> = combine(
        providerManager.ready,
        providerManager.providers,
    ) { ready, providers ->
        ready && providers.any { it.provider.type == ProviderType.NAVIDROME }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val startState: StateFlow<AppStartState> = combine(
        providerManager.ready,
        providerManager.providers,
    ) { ready, providers ->
        when {
            !ready -> AppStartState.LOADING
            providers.isEmpty() -> AppStartState.NEEDS_AUTH
            else -> AppStartState.READY
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppStartState.LOADING)
}
