package com.sofi.music.core.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.theme.LocalAccent

/**
 * 0–5 star rating (UC-11). Tapping the currently selected star clears it (0),
 * which maps to `null` locally and `rating=0` on Subsonic servers.
 */
@Composable
fun RatingStars(
    rating: Int?,
    onRate: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccent.current
    Row(modifier = modifier) {
        (1..5).forEach { star ->
            Icon(
                imageVector = if (rating != null && star <= rating) Icons.Default.Star else Icons.Outlined.StarBorder,
                contentDescription = if (rating != null && star <= rating) "$star stars" else "Rate $star stars",
                tint = if (rating != null && star <= rating) accent else LocalAccent.current.copy(alpha = 0.45f),
                modifier = Modifier
                    .clickable { onRate(if (rating == star) null else star) }
                    .padding(4.dp),
            )
        }
    }
}
