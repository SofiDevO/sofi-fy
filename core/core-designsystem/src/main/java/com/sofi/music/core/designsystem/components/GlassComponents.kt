package com.sofi.music.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.GlassSettings
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalGlassSettings

data class GlassStyle(
    val cornerRadius: Int = 24,
    val tintOpacity: Float = 0.06f,
    val borderOpacity: Float = 0.12f,
)

object GlassPresets {
    val Card = GlassStyle(cornerRadius = 24, tintOpacity = 0.06f, borderOpacity = 0.12f)
    val Sheet = GlassStyle(cornerRadius = 28, tintOpacity = 0.09f, borderOpacity = 0.14f)
    val Pill = GlassStyle(cornerRadius = 28, tintOpacity = 0.08f, borderOpacity = 0.10f)
    val Chip = GlassStyle(cornerRadius = 14, tintOpacity = 0.05f, borderOpacity = 0.12f)
    val Button = GlassStyle(cornerRadius = 18, tintOpacity = 0.07f, borderOpacity = 0.12f)
}

/**
 * Core glass surface: translucent tinted background + subtle gradient
 * + hairline border. Blur comes from the content behind (AuroraBackground)
 * since RenderEffect blur of *backdrop* isn't supported pre-12 in Compose;
 * the mockups' look is achieved with tinted translucency + gradient glow.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    style: GlassStyle = GlassPresets.Card,
    accent: Color = LocalAccent.current,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(style.cornerRadius.dp)
    val base = LocalBaseThemeColors.current
    val glass = LocalGlassSettings.current
    // User-facing knobs (Fase 7): intensity scales the glass; high contrast
    // lifts opacity further so text stays legible over artwork.
    val boost = glass.intensity * (if (glass.highContrast) GlassSettings.HIGH_CONTRAST_BOOST else 1f)
    val tint = (style.tintOpacity * boost).coerceIn(0f, 0.9f)
    val border = (style.borderOpacity * boost).coerceIn(0f, 0.6f)

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (tint + 0.03f).coerceIn(0f, 0.9f)),
                        accent.copy(alpha = tint * 0.5f),
                        base.glassTint.copy(alpha = 0.35f),
                    ),
                ),
            )
            .border(BorderStroke(1.dp, Color.White.copy(alpha = border)), shape),
        content = content,
    )
}

/** Glass pill button (rounded rect, accent-tinted when selected). */
@Composable
fun GlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(GlassPresets.Chip.cornerRadius.dp)
    val glass = LocalGlassSettings.current
    val boost = glass.intensity * (if (glass.highContrast) GlassSettings.HIGH_CONTRAST_BOOST else 1f)
    val tint = (GlassPresets.Chip.tintOpacity * boost).coerceIn(0f, 0.9f)
    val border = (0.12f * boost).coerceIn(0f, 0.6f)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                if (selected) accent else Color.White.copy(alpha = tint),
            )
            .border(
                BorderStroke(1.dp, if (selected) accent else Color.White.copy(alpha = border)),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else LocalBaseThemeColors.current.textSecondary,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** Circular glass icon button. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 44,
    filled: Boolean = false,
    tint: Color = LocalBaseThemeColors.current.textPrimary,
) {
    val accent = LocalAccent.current
    Surface(
        onClick = onClick,
        modifier = modifier.size(size.dp),
        shape = CircleShape,
        color = if (filled) accent else Color.White.copy(alpha = 0.07f),
        border = if (filled) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (filled) Color.White else tint,
                modifier = Modifier.size((size * 0.45f).dp),
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    onSeeAll: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = LocalBaseThemeColors.current.textPrimary,
        )
        if (onSeeAll != null) {
            TextButton(onClick = onSeeAll) {
                Text(
                    "See all",
                    color = LocalBaseThemeColors.current.textSecondary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
