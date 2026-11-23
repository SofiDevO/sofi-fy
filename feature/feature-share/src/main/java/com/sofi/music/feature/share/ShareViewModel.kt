package com.sofi.music.feature.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.datastore.SettingsStore
import com.sofi.music.core.model.PlayableTrack
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ShareViewModel @Inject constructor(
    private val shareManager: ShareManager,
    private val settingsStore: SettingsStore,
) : ViewModel() {

    /** Persisted choice (UC-08 "personalizar formato del texto compartido"). */
    val shareTextFormat: StateFlow<ShareTextFormat> = settingsStore.observeShareTextFormat()
        .map { ShareTextFormat.from(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShareTextFormat.TITLE_ARTIST)

    fun setShareTextFormat(format: ShareTextFormat) = viewModelScope.launch {
        settingsStore.setShareTextFormat(format.name)
    }

    /** Preview text rendered by the share sheet (same builder used to share). */
    fun previewText(
        track: PlayableTrack,
        format: ShareTextFormat = shareTextFormat.value,
    ): String = shareManager.buildShareText(track, format)

    /** Builds the share image and launches the system share chooser. */
    fun share(track: PlayableTrack) {
        viewModelScope.launch {
            val text = shareManager.buildShareText(track, shareTextFormat.value)
            val imageFile = shareManager.generateShareImage(track, text)
            shareManager.share(imageFile, text)
        }
    }
}
