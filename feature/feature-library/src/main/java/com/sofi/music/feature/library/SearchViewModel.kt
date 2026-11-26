package com.sofi.music.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.media.PlaybackController
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.model.PlaybackSource
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.toPlayable
import com.sofi.music.provider.api.SearchResult
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.providers.PlaylistRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * P0-59: global search with persisted recents, loading/empty states and
 * playlist matching. Tapping a row saves the query to recents and plays (songs)
 * or navigates (albums/artists/playlists) via the queue-as-list pattern.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: LibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val settingsStore: SettingsStore,
    private val controller: PlaybackController,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val recents: StateFlow<List<String>> = settingsStore.observeRecentSearches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    data class SearchData(
        val result: SearchResult,
        val playlists: List<Playlist>,
    )

    private val trimmed: StateFlow<String> = _query
        .map { it.trim() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    private val _searching = MutableStateFlow(false)

    val results: StateFlow<SearchData?> = trimmed
        .debounce(300)
        .flatMapLatest { q: String ->
            if (q.length < 2) flowOf<SearchData?>(null)
            else flow {
                _searching.value = true
                try {
                    emit(
                        SearchData(
                            result = repository.searchEverywhere(q),
                            playlists = playlistRepository.searchPlaylists(q),
                        ),
                    )
                } finally {
                    _searching.value = false
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val isSearching: StateFlow<Boolean> = combine(trimmed, _searching) { q, searching ->
        searching || (q.length >= 2 && results.value == null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun onQueryChange(value: String) = _query.update { value }

    /** Submit (IME search or row tap): persist to recents, debounced by length. */
    fun submitSearch(query: String = _query.value) {
        viewModelScope.launch { settingsStore.addRecentSearch(query) }
    }

    fun playResult(index: Int) {
        val songs: List<Song> = results.value?.result?.songs ?: return
        submitSearch()
        controller.loadMedia(songs.map { it.toPlayable() }, index, PlaybackSource.SEARCH)
    }

    fun openRecent(query: String) = onQueryChange(query)

    fun removeRecent(query: String) {
        viewModelScope.launch { settingsStore.removeRecentSearch(query) }
    }

    fun clearRecents() {
        viewModelScope.launch { settingsStore.clearRecentSearches() }
    }

    fun currentTracks(): List<PlayableTrack> =
        results.value?.result?.songs?.map { it.toPlayable() }.orEmpty()
}
