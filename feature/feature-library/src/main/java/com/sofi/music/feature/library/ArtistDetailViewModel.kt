package com.sofi.music.feature.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.model.Album
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.ui.color.ArtworkColorExtractor
import com.sofi.music.core.ui.color.DynamicAccentState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ArtistDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: LibraryRepository,
    private val extractor: ArtworkColorExtractor,
    private val accentState: DynamicAccentState,
) : ViewModel() {

    private val artistId: String = savedStateHandle["artistId"] ?: error("artistId required")

    val artist = repository.observeArtist(artistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val albums = repository.observeAlbumsOfArtist(artistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        // Dynamic color from the artist's own image; re-extract only on change.
        viewModelScope.launch {
            var lastCover: String? = null
            repository.observeArtist(artistId).collect { artist ->
                val url = artist?.coverArtUrl
                if (url != lastCover) {
                    lastCover = url
                    accentState.set(extractor.extract(url))
                }
            }
        }
    }

    override fun onCleared() {
        accentState.reset()
        super.onCleared()
    }
}
