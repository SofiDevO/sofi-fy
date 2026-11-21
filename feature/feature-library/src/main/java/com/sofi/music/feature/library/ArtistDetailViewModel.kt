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
    extractor: ArtworkColorExtractor,
    accentState: DynamicAccentState,
) : ViewModel() {

    private val artistId: String = savedStateHandle["artistId"] ?: error("artistId required")

    val artist = repository.observeArtist(artistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val albums = repository.observeAlbumsOfArtist(artistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        // Dynamic color from the artist's own image
        viewModelScope.launch {
            repository.observeArtist(artistId).collect { artist ->
                artist?.coverArtUrl?.let { url -> accentState.set(extractor.extract(url)) }
            }
        }
    }
}
