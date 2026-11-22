package com.sofi.music.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.media.PlaybackController
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.model.PlaybackSource
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.toPlayable
import com.sofi.music.provider.api.SearchResult
import com.sofi.music.core.providers.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/**
 * Dedicated global search (Fase 2 carry-over). Results are a queue —
 * tapping a row plays through the whole result list (single entry point).
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: LibraryRepository,
    private val controller: PlaybackController,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val results: StateFlow<SearchResult?> = _query
        .debounce(300)
        .flatMapLatest { q: String ->
            if (q.length < 2) flowOf<SearchResult?>(null)
            else flow { emit(repository.searchEverywhere(q)) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val isSearching: StateFlow<Boolean> = _query.map { it.length >= 2 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun onQueryChange(value: String) = _query.update { value }

    fun playResult(index: Int) {
        val songs: List<Song> = results.value?.songs ?: return
        controller.loadMedia(songs.map { it.toPlayable() }, index, PlaybackSource.SEARCH)
    }
}
