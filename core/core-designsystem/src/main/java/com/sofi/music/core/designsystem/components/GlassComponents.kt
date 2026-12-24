package com.sofi.music.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.GlassSettings
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalGlassSettings
import com.sofi.music.core.designsystem.theme.LocalHazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

data class GlassStyle(
    val cornerRadius: Int = 24,
    val tintOpacity: Float = 0.06f,
    val borderOpacity: Float = 0.12f,
)

object GlassPresets {
    // Unified radii — artwork 8–12dp, container cards 20dp, sheets/pills 28dp.
    val Card = GlassStyle(cornerRadius = 20, tintOpacity = 0.06f, borderOpacity = 0.12f)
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
    /**
     * Real backdrop blur (Haze) for floating overlays (mini player, bottom bar).
     * Never enable inside scrolling lists: capturing a layer per card is costly.
     */
    blurBackdrop: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(style.cornerRadius.dp)
    val base = LocalBaseThemeColors.current
    val glass = LocalGlassSettings.current
    val haze = LocalHazeState.current
    // User-facing knobs: intensity scales the glass; high contrast
    // lifts opacity further so text stays legible over artwork.
    val boost = glass.intensity * (if (glass.highContrast) GlassSettings.HIGH_CONTRAST_BOOST else 1f)
    val tint = (style.tintOpacity * boost).coerceIn(0f, 0.9f)
    val border = (style.borderOpacity * boost).coerceIn(0f, 0.6f)
    val blurred = blurBackdrop && haze != null

    // When Haze renders the backdrop, keep only a light accent wash on top so
    // the blurred content still reads through the glass.
    val tintAlpha = if (blurred) tint * 0.5f else tint

    val backdrop = if (blurred) {
        Modifier.hazeEffect(
            state = haze!!,
            style = HazeStyle(
                backgroundColor = Color.Transparent,
                tints = listOf(
                    HazeTint(
                        // Legibility over light artwork: enough base tint to
                        // keep white text readable even if the blur output is
                        // unavailable (Haze falls back to the tint).
                        base.glassTint.copy(alpha = (0.40f * boost).coerceIn(0f, 0.85f)),
                    ),
                ),
                // Reduce blur from 26dp to 16dp — significant GPU savings
                // with minimal visual difference on glass surfaces.
                blurRadius = (16 * boost).dp,
                noiseFactor = 0.07f,
                // Nearly opaque: if blur is unavailable (no RenderScript,
                // user disabled it…) Haze paints this scrim instead and text
                // must stay legible.
                fallbackTint = HazeTint(
                    base.surfaceBase.copy(alpha = 0.94f),
                ),
            ),
        ) {
            // On API < 31 the default is false (scrim only). Force the real
            // blur: RenderScript on Android 10/11, RenderEffect on 12+.
            blurEnabled = true
            // The effect lives outside the source's layout (floating overlays),
            // so clamping the layer to the source areas can leave it empty.
            clipToAreasBounds = false
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .then(backdrop)
            .background(
                Brush.verticalGradient(
                    // With Haze the blur is meant to provide the body, but its
                    // output can be empty (e.g. RenderScript on API 29 in some
                    // screens), taking its tints with it. Keep a uniform,
                    // legible fill either way instead of a near-transparent top.
                    colors = if (blurred) {
                        listOf(
                            Color.White.copy(alpha = 0.08f),
                            accent.copy(alpha = 0.10f),
                            base.glassTint.copy(alpha = 0.62f),
                        )
                    } else {
                        listOf(
                            Color.White.copy(alpha = (tintAlpha + 0.03f).coerceIn(0f, 0.9f)),
                            accent.copy(alpha = tintAlpha * 0.5f),
                            base.glassTint.copy(alpha = 0.35f),
                        )
                    },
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
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else LocalBaseThemeColors.current.textSecondary,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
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
    /** Overrides the icon tint in both states (e.g. fixed red heart). */
    iconTint: Color? = null,
    /** Shows an indeterminate progress ring while retaining the same target. */
    loading: Boolean = false,
) {
    val accent = LocalAccent.current
    Surface(
        onClick = onClick,
        modifier = modifier.size(size.dp),
        shape = CircleShape,
        color = when {
            // Custom-tinted buttons (e.g. the red heart) keep their emphasis
            // with a muted fill of the same hue instead of the accent.
            filled && iconTint != null -> iconTint.copy(alpha = 0.18f)
            filled -> accent
            else -> Color.White.copy(alpha = 0.07f)
        },
        border = if (filled) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size((size * 0.45f).dp),
                    color = accent,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = iconTint ?: if (filled) Color.White else tint,
                    modifier = Modifier.size((size * 0.45f).dp),
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    onSeeAll: (() -> Unit)? = null,
) {
    val gutter = LocalAdaptiveGutter.current
    val compactHeight = LocalAdaptiveLayout.current.isCompactHeight
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = gutter, vertical = if (compactHeight) 2.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = if (compactHeight) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
            color = LocalBaseThemeColors.current.textPrimary,
        )
        if (onSeeAll != null) {
            // Symfonium-style affordance: a chevron, not a text button.
            // Expanded 48dp touch target keeps accessibility on small screens.
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClick = onSeeAll),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "See all",
                    tint = LocalBaseThemeColors.current.textSecondary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}
