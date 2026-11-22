package com.sofi.music.feature.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.model.DownloadItem
import com.sofi.music.core.model.AudioFormat
import com.sofi.music.core.model.DownloadStatus
import com.sofi.music.core.model.DownloadKind
import com.sofi.music.core.providers.DownloadRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Cache cap options shown in the Downloads settings (MB; 0 = cache off). */
val CacheLimitOptions = listOf(0, 512, 1024, 2048, 4096, 8192)

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val downloadRepository: DownloadRepository,
) : ViewModel() {

    val downloads: StateFlow<List<DownloadItem>> = downloadRepository.observeDownloads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val defaultFormat: StateFlow<AudioFormat> = downloadRepository.observeDefaultFormat()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AudioFormat.OPUS)

    val cacheLimitMb: StateFlow<Int> = downloadRepository.observeCacheLimitBytes()
        .map { (it / (1024L * 1024L)).toInt() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 2048)

    val storage: StateFlow<StorageStats> = downloadRepository.observeDownloads()
        .map { list ->
            val total = list.filter { it.status == DownloadStatus.COMPLETED }.sumOf { it.fileSize }
            val permanent = list.filter { it.status == DownloadStatus.COMPLETED && it.kind == DownloadKind.PERMANENT }.sumOf { it.fileSize }
            StorageStats(usedBytes = total, permanentBytes = permanent, cacheBytes = total - permanent)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StorageStats())

    data class StorageStats(
        val usedBytes: Long = 0L,
        val permanentBytes: Long = 0L,
        val cacheBytes: Long = 0L,
    )

    fun pause(songId: String) = viewModelScope.launch { downloadRepository.pause(songId) }
    fun resume(songId: String) = viewModelScope.launch { downloadRepository.resume(songId) }
    fun retry(songId: String) = viewModelScope.launch { downloadRepository.retry(songId) }
    fun remove(songId: String) = viewModelScope.launch { downloadRepository.remove(songId) }

    fun keepForever(songId: String) = viewModelScope.launch {
        downloadRepository.promoteCacheEntry(songId)
    }

    fun setCacheLimit(mb: Int) = viewModelScope.launch { downloadRepository.setCacheLimitMb(mb) }
    fun setDefaultFormat(format: AudioFormat) = viewModelScope.launch { downloadRepository.setDefaultFormat(format) }

    fun clearAllPermanent() = viewModelScope.launch { downloadRepository.deleteAllOfKind(DownloadKind.PERMANENT) }
    fun purgeCache() = viewModelScope.launch { downloadRepository.deleteAllOfKind(DownloadKind.CACHE) }
}
