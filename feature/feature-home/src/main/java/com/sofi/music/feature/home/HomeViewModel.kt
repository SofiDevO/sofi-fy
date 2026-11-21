package com.sofi.music.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Song
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.providers.ProviderManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    repository: LibraryRepository,
    private val providerManager: ProviderManager,
) : ViewModel() {

    val recentlyAdded = repository.observeRecentlyAdded(limit = 12)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val topSongs = repository.observeTopSongs(limit = 10)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyPlayed = repository.observeRecentlyPlayed(limit = 10)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteAlbums = repository.observeFavoriteAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Featured card: the most recently added album. */
    val featuredAlbum = repository.observeRecentlyAdded(limit = 1)
        .map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * User name for the greeting: derived from the first configured provider's
     * account. NEVER hardcode names — the app targets the general public
     * (see 13_PUBLIC_PRODUCT_GUIDELINES).
     */
    val userName = providerManager.providers
        .map { providers ->
            providers.firstNotNullOfOrNull { it.provider.userId?.takeIf { id -> id.isNotBlank() } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val greeting: String
        get() {
            val hour = java.time.LocalTime.now(java.time.ZoneId.systemDefault()).hour
            return when (hour) {
                in 5..11 -> "Good morning"
                in 12..17 -> "Good afternoon"
                in 18..21 -> "Good evening"
                else -> "Good night"
            }
        }
}
