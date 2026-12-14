package com.sofi.music.feature.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.model.AudioFormat
import com.sofi.music.core.model.DownloadDestination
import com.sofi.music.core.model.DownloadKind
import com.sofi.music.core.providers.DownloadRepository
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.providers.PlaylistRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Download Sheet state (UC-04): item(s) → format → destination → kind.
 * One VM instance is hosted at app level and opened with a request.
 */
data class DownloadSheetState(
    val visible: Boolean = false,
    val title: String = "",
    val subtitle: String = "",
    val songIds: List<String> = emptyList(),
    val albumId: String? = null,
    val playlistId: String? = null,
    val isRemoval: Boolean = false,
    val format: AudioFormat = AudioFormat.OPUS,
    val destination: DownloadDestination = DownloadDestination.DEVICE,
    val kind: DownloadKind = DownloadKind.PERMANENT,
    val defaultFormat: AudioFormat = AudioFormat.OPUS,
    val busy: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class DownloadSheetViewModel @Inject constructor(
    private val downloadRepository: DownloadRepository,
    private val libraryRepository: LibraryRepository,
    private val playlistRepository: PlaylistRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(DownloadSheetState())
    val state: StateFlow<DownloadSheetState> = _state.asStateFlow()

    val cacheEnabled: StateFlow<Boolean> = downloadRepository.observeCacheLimitBytes()
        .map { it > 0L }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    init {
        viewModelScope.launch {
            downloadRepository.observeDefaultFormat().collect { f ->
                _state.update { it.copy(defaultFormat = f) }
            }
        }
    }

    /** Open for a single song. */
    fun openSong(songId: String) {
        viewModelScope.launch {
            val song = libraryRepository.getSong(songId) ?: return@launch
            val isRemoval = downloadRepository.hasDownload(songId)
            _state.update {
                it.copy(
                    visible = true,
                    title = song.title,
                    subtitle = song.artist,
                    songIds = listOf(songId),
                    albumId = song.albumId,
                    playlistId = null,
                    isRemoval = isRemoval,
                    format = it.defaultFormat,
                    kind = DownloadKind.PERMANENT,
                    message = null,
                )
            }
        }
    }

    /** Open for an album: all its tracklist resolved from the Room cache. */
    fun openAlbum(albumId: String, title: String, artist: String) {
        viewModelScope.launch {
            val pair = libraryRepository.observeAlbumWithSongs(albumId, respectOffline = false).first()
            val songs = pair?.second.orEmpty()
            if (songs.isEmpty()) {
                _state.update { it.copy(visible = true, message = "Album not cached yet — open it first") }
                return@launch
            }
            val isRemoval = downloadRepository.hasAllDownloads(songs.map { it.id })
            _state.update {
                it.copy(
                    visible = true,
                    title = title.ifBlank { songs.first().album },
                    subtitle = "${songs.size} songs · ${artist.ifBlank { songs.first().artist }}",
                    songIds = songs.map { s -> s.id },
                    albumId = albumId,
                    playlistId = null,
                    isRemoval = isRemoval,
                    format = it.defaultFormat,
                    kind = DownloadKind.PERMANENT,
                    message = null,
                )
            }
        }
    }

    /** P0-52: open the same sheet for a playlist (full song list from Room). */
    fun openPlaylist(playlistId: String, title: String) {
        viewModelScope.launch {
            val songs = playlistRepository.observePlaylist(playlistId, respectOffline = false).first()?.songs.orEmpty()
            if (songs.isEmpty()) {
                _state.update { it.copy(visible = true, message = "Playlist not cached yet — open it first") }
                return@launch
            }
            val isRemoval = playlistRepository.isDownloadTracked(playlistId) ||
                downloadRepository.hasAllDownloads(songs.map { it.id })
            _state.update {
                it.copy(
                    visible = true,
                    title = title.ifBlank { "Playlist" },
                    subtitle = "${songs.size} songs",
                    songIds = songs.map { s -> s.id },
                    playlistId = playlistId,
                    isRemoval = isRemoval,
                    format = it.defaultFormat,
                    kind = DownloadKind.PERMANENT,
                    message = null,
                )
            }
        }
    }

    fun setFormat(format: AudioFormat) = _state.update { it.copy(format = format) }
    fun setKind(kind: DownloadKind) = _state.update { it.copy(kind = kind) }
    fun setDestination(destination: DownloadDestination) = _state.update { it.copy(destination = destination) }
    fun dismiss() = _state.update { it.copy(visible = false) }
    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun confirm() {
        val s = _state.value
        if (s.songIds.isEmpty() || s.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val resultMessage: String
            if (s.isRemoval) {
                val removed = downloadRepository.removeMany(s.songIds)
                s.playlistId?.let { playlistRepository.untrackDownloadedPlaylist(it) }
                resultMessage = "Descargas eliminadas: $removed"
            } else {
                val songs = s.songIds.mapNotNull { libraryRepository.getSong(it) }
                val enqueued = downloadRepository.enqueue(songs, s.format, s.destination, s.kind)
                if (s.playlistId != null && s.kind == DownloadKind.PERMANENT &&
                    s.destination == DownloadDestination.DEVICE
                ) {
                    playlistRepository.trackDownloadedPlaylist(s.playlistId, s.format)
                }
                resultMessage = "$enqueued añadidas a Descargas"
            }
            _state.update {
                it.copy(
                    busy = false,
                    visible = false,
                    isRemoval = false,
                    message = resultMessage,
                )
            }
        }
    }
}
