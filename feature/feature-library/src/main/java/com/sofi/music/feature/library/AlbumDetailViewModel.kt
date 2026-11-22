package com.sofi.music.feature.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.toPlayable
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.ui.color.ArtworkColorExtractor
import com.sofi.music.core.ui.color.DynamicAccentState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AlbumDetailState(
    val album: Album? = null,
)

@HiltViewModel
class AlbumDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: LibraryRepository,
    private val controller: com.sofi.music.core.media.PlaybackController,
    private val extractor: ArtworkColorExtractor,
    private val accentState: DynamicAccentState,
) : ViewModel() {

    private val albumId: String = savedStateHandle["albumId"] ?: error("albumId required")

    private val _state = MutableStateFlow(AlbumDetailState())
    val state: StateFlow<AlbumDetailState> = _state.asStateFlow()

    val songs: StateFlow<List<Song>> = repository
        .observeAlbumWithSongs(albumId)
        .map { it?.second ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            var lastCover: String? = null
            repository.observeAlbumWithSongs(albumId).collect { pair ->
                _state.value = AlbumDetailState(album = pair?.first)
                // Dynamic color: extract only when the cover changes, not on
                // every Room emission (favorite toggles used to re-download art).
                val url = pair?.first?.coverArtUrl
                if (url != lastCover) {
                    lastCover = url
                    accentState.set(extractor.extract(url))
                }
            }
        }
    }

    override fun onCleared() {
        accentState.reset() // never let one screen's accent leak into the next
        super.onCleared()
    }

    /** Album tracklist as queue — the canonical ALBUM origin. */
    fun playAt(index: Int) {
        val songs = songs.value
        if (songs.isEmpty()) return
        controller.loadMedia(
            tracks = songs.map { it.toPlayable() },
            startIndex = index,
            source = com.sofi.music.core.model.PlaybackSource.ALBUM,
        )
    }

    fun toggleFavorite() {
        val album = _state.value.album ?: return
        viewModelScope.launch {
            repository.toggleAlbumFavorite(album.id, !album.isFavorite)
        }
    }

    fun toggleSongFavorite(songId: String) {
        viewModelScope.launch {
            val song = repository.getSong(songId) ?: return@launch
            repository.toggleFavorite(songId, !song.isFavorite)
        }
    }

    fun setAlbumRating(rating: Int?) {
        viewModelScope.launch { repository.setAlbumRating(albumId, rating) }
    }
}
