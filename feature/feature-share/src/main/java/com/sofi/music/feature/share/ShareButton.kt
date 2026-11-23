package com.sofi.music.feature.share

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sofi.music.core.designsystem.theme.LocalAccent

/**
 * Share entry point for the player (UC-08 / Fase 6): opens the share sheet,
 * where the format is chosen and the image is generated.
 */
@Composable
fun ShareButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccent.current
    IconButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        Icon(
            imageVector = Icons.Default.Share,
            contentDescription = "Compartir",
            tint = accent,
        )
    }
}
