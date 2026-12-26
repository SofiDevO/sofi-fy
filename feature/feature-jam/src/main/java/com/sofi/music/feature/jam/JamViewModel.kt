package com.sofi.music.feature.jam

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.common.Result as CoreResult
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.Song
import com.sofi.music.core.providers.ProviderManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class JamViewModel @Inject constructor(
    private val manager: JamManager,
    private val providerManager: ProviderManager,
) : ViewModel() {

    val state: StateFlow<JamUiState> = manager.state

    /** Only Navidrome registrations with a resolvable canonical fingerprint. */
    val providers: StateFlow<List<JamProviderOption>> = combine(
        providerManager.ready,
        providerManager.providers,
    ) { ready, list ->
        if (!ready) return@combine emptyList()
        list.filter { it.provider.type == ProviderType.NAVIDROME }.mapNotNull { registered ->
            val url = registered.provider.serverUrl?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val fingerprint = ServerFingerprint.fromUrl(ProviderType.NAVIDROME, url)
                ?: return@mapNotNull null
            JamProviderOption(
                providerId = registered.provider.id,
                name = registered.provider.name,
                serverUrl = url,
                fingerprint = fingerprint,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _searchResults = MutableStateFlow<List<JamSearchResult>>(emptyList())
    val searchResults: StateFlow<List<JamSearchResult>> = _searchResults.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    fun startHost(providerId: String, displayName: String) {
        manager.startHost(providerId, displayName)
    }

    fun startDiscovery(providerId: String) {
        manager.startDiscovery(providerId)
    }

    fun stopDiscovery() = manager.stopDiscovery()

    fun joinHost(providerId: String, address: String, pin: String, displayName: String) {
        _searchResults.value = emptyList()
        manager.joinHost(providerId, address, pin, displayName)
    }

    fun approveGuest(pendingId: String) = manager.approveGuest(pendingId)
    fun rejectGuest(pendingId: String) = manager.rejectGuest(pendingId)
    fun kickGuest(guestId: String) = manager.kickGuest(guestId)
    fun setGuestAddAllowed(allowed: Boolean) = manager.setGuestAddAllowed(allowed)
    fun setVoteSkipAllowed(allowed: Boolean) = manager.setVoteSkipAllowed(allowed)
    fun setVoteSkipThresholdPercent(percent: Int) = manager.setVoteSkipThresholdPercent(percent)
    fun hostSkipCurrent() = manager.hostSkipCurrent()
    fun guestAddTrack(remoteSongId: String) = manager.guestAddTrack(remoteSongId)
    fun guestVoteSkip() = manager.guestVoteSkip()
    fun setExperimentalListening(enabled: Boolean) = manager.setExperimentalListening(enabled)
    fun leaveOrEndSession() = manager.leaveOrEndSession()
    fun reset() = manager.reset()

    fun searchGuestLibrary(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _searchResults.value = emptyList()
            _searching.value = false
            return
        }
        val providerId = state.value.guestProviderId
        if (providerId == null) {
            _searchResults.value = emptyList()
            return
        }
        val instance = providerManager.providers.value
            .firstOrNull { it.provider.id == providerId }
            ?.instance
        if (instance == null) {
            _searchResults.value = emptyList()
            return
        }
        _searching.value = true
        viewModelScope.launch {
            val found = when (val result = runCatching { instance.search(trimmed) }.getOrNull()) {
                is CoreResult.Success -> result.data.songs
                else -> emptyList()
            }
            _searching.value = false
            _searchResults.value = found
                .asSequence()
                .filter { it.providerId == providerId }
                .map { it.toJamSearchResult() }
                .distinctBy { it.remoteSongId }
                .take(30)
                .toList()
        }
    }

    fun clearSearch() {
        _searchResults.value = emptyList()
    }

    private fun Song.toJamSearchResult(): JamSearchResult = JamSearchResult(
        remoteSongId = com.sofi.music.core.model.ProviderIds.remote(
            id,
            ProviderType.NAVIDROME,
        ),
        title = title,
        artist = artist,
        album = album,
        durationMs = duration,
    )
}

data class JamSearchResult(
    val remoteSongId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
)
