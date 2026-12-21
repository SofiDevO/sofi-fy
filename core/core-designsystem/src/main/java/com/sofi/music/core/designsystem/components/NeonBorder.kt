package com.sofi.music.core.designsystem.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.theme.LocalAnimationsEnabled

/** Seconds for the comet to complete one lap around the border. */
private const val ORBIT_SECONDS = 3.5f

/**
 * Neon rim with a bright light "comet" traveling along its perimeter.
 *
 * Lay it over the container it should outline (e.g.
 * `Modifier.matchParentSize()` on square artwork). The comet follows the
 * rounded-rect path (dashed strokes with an animated phase), so it never
 * leaves the edge or spins the border itself.
 *
 * The phase is driven by our own frame loop instead of
 * `rememberInfiniteTransition`: when the system "animator duration scale" is
 * 0 (common on tweaked/old devices) Compose freezes infinite animations.
 * The app's own animations switch ([LocalAnimationsEnabled]) still wins.
 */
@Composable
fun NeonBorder(
    accent: Color,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    strokeWidth: Dp = 1.5.dp,
) {
    val animationsEnabled = LocalAnimationsEnabled.current
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animationsEnabled) {
        if (!animationsEnabled) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                phase.floatValue = ((now - start) / 1_000_000_000f / ORBIT_SECONDS) % 1f
            }
        }
    }

    Spacer(
        modifier = modifier.drawWithCache {
            val stroke = strokeWidth.toPx()
            val outline = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = 0f,
                        right = size.width,
                        bottom = size.height,
                        cornerRadius = CornerRadius(cornerRadius.toPx()),
                    ),
                )
            }
            val perimeter = PathMeasure().apply { setPath(outline, false) }.length
            // Tail layers: long and faint → short and bright, all ending at
            // the same head so they overlap into a comet.
            val tail = listOf(
                0.22f to 0.20f,
                0.16f to 0.35f,
                0.11f to 0.55f,
                0.06f to 0.80f,
            )
            onDrawBehind {
                // Always-on neon tube.
                drawPath(outline, color = accent.copy(alpha = 0.30f), style = Stroke(stroke))
                if (perimeter <= 0f) return@onDrawBehind
                // Inverted direction: the comet travels counter-clockwise.
                val head = perimeter * (1f - phase.floatValue)
                tail.forEach { (lengthFraction, alpha) ->
                    val dash = lengthFraction * perimeter
                    drawPath(
                        path = outline,
                        color = accent.copy(alpha = alpha),
                        style = Stroke(
                            width = stroke,
                            pathEffect = PathEffect.dashPathEffect(
                                intervals = floatArrayOf(dash, perimeter - dash),
                                // The dash ends at the head → tail behind it.
                                phase = dash - head,
                            ),
                        ),
                    )
                }
                // White-hot core at the head.
                val core = 0.02f * perimeter
                drawPath(
                    path = outline,
                    color = Color.White,
                    style = Stroke(
                        width = stroke * 1.5f,
                        pathEffect = PathEffect.dashPathEffect(
                            intervals = floatArrayOf(core, perimeter - core),
                            phase = core - head,
                        ),
                    ),
                )
            }
        },
    )
}
