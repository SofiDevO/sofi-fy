package com.sofi.music.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.model.DownloadStatus

/**
 * P0-53: small Material badge (no emoji) that tells at a glance whether a
 * song/album is available offline. Spotify-style: a download check mark on a
 * colored disc, or a thin spinner while it is being downloaded.
 */
@Composable
fun DownloadBadge(
    status: DownloadStatus?,
    modifier: Modifier = Modifier,
) {
    when (status) {
        DownloadStatus.COMPLETED -> Box(
            modifier = modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(LocalAccent.current),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.DownloadDone,
                contentDescription = "Descargado",
                tint = Color.White,
                modifier = Modifier.size(11.dp),
            )
        }

        DownloadStatus.PENDING, DownloadStatus.DOWNLOADING ->
            CircularProgressIndicator(
                modifier = modifier.size(14.dp),
                color = LocalAccent.current,
                strokeWidth = 2.dp,
            )

        else -> Unit
    }
}
