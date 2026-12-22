package com.sofi.music.feature.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sofi.music.core.common.formatTime
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.Album
import com.sofi.music.core.ui.components.CoverImage

/** Banner with blurred backdrop, avatar, metadata row and stat counts. */
@Composable
internal fun ArtistBanner(
    artistName: String,
    coverUrl: String?,
    songCount: Int,
    albumCount: Int,
    totalDurationMs: Long,
    onBack: () -> Unit,
) {
    val accent = LocalAccent.current
    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed blurred backdrop.
        CoverImage(
            url = coverUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(300.dp),
            contentScale = ContentScale.Crop,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.35f),
                        0.6f to Color.Black.copy(alpha = 0.72f),
                        1f to Color.Black.copy(alpha = 0.95f),
                    ),
                ),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, size = 38)
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // No separate circular avatar — the banner photo IS the artist.
            Text(
                artistName,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            val parts = buildList {
                add("$albumCount álbumes")
                if (songCount > 0) add("$songCount pistas")
                if (totalDurationMs > 0) add(formatTime(totalDurationMs))
            }
            Text(
                parts.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f),
            )
        }
    }
}

/** Minimalist album card matching the Home carousel language. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumMiniCard(
    album: Album,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onActions: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    Column(
        modifier = modifier.combinedClickable(onClick = onClick, onLongClick = onActions),
    ) {
        CoverImage(
            url = album.coverArtUrl,
            contentDescription = album.name,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)),
            cornerRadius = 18,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            album.name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "${album.songCount} pistas",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}
