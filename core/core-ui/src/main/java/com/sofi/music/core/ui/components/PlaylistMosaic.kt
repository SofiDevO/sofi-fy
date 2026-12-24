package com.sofi.music.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors

/**
 * Shared playlist/smart-playlist artwork: single cover, 2×2 mosaic from up to
 * 4 distinct covers, or a glass placeholder with a playlist icon when no art
 * exists. Used by both the Playlists screen and Home discovery cards.
 */
@Composable
fun PlaylistMosaic(
    name: String,
    covers: List<String>,
    modifier: Modifier = Modifier,
) {
    val cleanCovers = remember(covers) {
        covers.mapNotNull { it.takeIf { url -> url.isNotBlank() } }.distinct().take(4)
    }
    when {
        cleanCovers.isEmpty() -> GlassSurface(modifier = modifier) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = null,
                    tint = LocalBaseThemeColors.current.textSecondary,
                    modifier = Modifier.size(48.dp),
                )
            }
        }

        cleanCovers.size == 1 -> CoverImage(
            url = cleanCovers.first(),
            contentDescription = name,
            modifier = modifier,
        )

        else -> {
            // Repeat the available covers to fill all 4 mosaic cells.
            val cells = List(4) { index -> cleanCovers[index % cleanCovers.size] }
            Column(modifier = modifier) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    CoverImage(cells[0], null, Modifier.weight(1f).fillMaxHeight(), cornerRadius = 0)
                    CoverImage(cells[1], null, Modifier.weight(1f).fillMaxHeight(), cornerRadius = 0)
                }
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    CoverImage(cells[2], null, Modifier.weight(1f).fillMaxHeight(), cornerRadius = 0)
                    CoverImage(cells[3], null, Modifier.weight(1f).fillMaxHeight(), cornerRadius = 0)
                }
            }
        }
    }
}
