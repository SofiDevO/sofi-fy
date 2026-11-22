package com.sofi.music.feature.share

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.PlayableTrack

/**
 * Share entry point for the player (UC-08 / Fase 6). Generates the cover+text
 * image and fires the system chooser.
 */
@Composable
fun ShareButton(
    viewModel: ShareViewModel = hiltViewModel(),
    track: PlayableTrack,
    modifier: Modifier = Modifier,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    IconButton(
        onClick = { viewModel.share(track) },
        modifier = modifier,
    ) {
        Icon(
            imageVector = Icons.Default.Share,
            contentDescription = "Compartir",
            tint = accent,
        )
    }
}
