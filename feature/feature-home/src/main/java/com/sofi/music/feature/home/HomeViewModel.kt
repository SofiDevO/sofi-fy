package com.sofi.music.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.media.PlaybackController
import com.sofi.music.core.model.PlaybackSource
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.toPlayable
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.providers.ProviderManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: LibraryRepository,
    private val controller: PlaybackController,
    providerManager: ProviderManager,
) : ViewModel() {

    val recentlyAdded = repository.observeRecentlyAdded(limit = 12)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val topSongs = repository.observeTopSongs(limit = 10)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyPlayed = repository.observeRecentlyPlayed(limit = 10)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Featured card: the most recently added album. */
    val featuredAlbum = repository.observeRecentlyAdded(limit = 1)
        .map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ---------- Playback origins (single entry point; per-source seeding) ----------

    fun playTopAt(index: Int) {
        val songs = topSongs.value
        if (songs.isEmpty()) return
        controller.loadMedia(songs.map { it.toPlayable() }, index, PlaybackSource.RECENTS)
    }

    fun playRecentlyPlayedAt(index: Int) {
        val songs = recentlyPlayed.value
        if (songs.isEmpty()) return
        controller.loadMedia(songs.map { it.toPlayable() }, index, PlaybackSource.RECENTS)
    }

    /** Plays the featured album's full tracklist from track one. */
    fun playFeatured() {
        val album = featuredAlbum.value ?: return
        viewModelScope.launch {
            val pair = repository.observeAlbumWithSongs(album.id).first() ?: return@launch
            controller.loadMedia(
                tracks = pair.second.map { it.toPlayable() },
                startIndex = 0,
                source = PlaybackSource.ALBUM,
            )
        }
    }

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
