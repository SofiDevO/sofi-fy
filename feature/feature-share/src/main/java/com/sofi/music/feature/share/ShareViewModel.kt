package com.sofi.music.feature.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sofi.music.core.model.PlayableTrack
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ShareViewModel @Inject constructor(
    private val shareManager: ShareManager,
) : ViewModel() {

    /** Builds the share image and launches the system share chooser. */
    fun share(track: PlayableTrack) {
        viewModelScope.launch {
            val text = shareManager.buildShareText(track)
            val imageFile = shareManager.generateShareImage(track, text)
            shareManager.share(imageFile, text)
        }
    }
}
