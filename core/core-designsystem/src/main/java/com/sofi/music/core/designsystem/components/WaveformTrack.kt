package com.sofi.music.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Decorative waveform whose filled portion follows [progress] (0..1).
 *
 * The bars are stylistic, not decoded audio: their heights are deterministic
 * from [seed], so the same song always draws the same shape. The bar count is
 * derived from the available width, so the same composable works for the big
 * lyrics timeline and the compact player one.
 *
 * Pure drawing: callers own gestures (seek on tap/drag) by wrapping it in a
 * pointer-aware Box.
 */
@Composable
fun WaveformTrack(
    progress: Float,
    seed: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    barWidth: Dp = 3.dp,
    gap: Dp = 3.dp,
    inactiveColor: Color = Color.White.copy(alpha = 0.25f),
) {
    Canvas(modifier = modifier) {
        val barPx = barWidth.toPx()
        val gapPx = gap.toPx()
        val count = ((size.width + gapPx) / (barPx + gapPx)).toInt().coerceAtLeast(1)
        val radius = CornerRadius(barPx / 2)
        for (index in 0 until count) {
            val barHeight = (size.height * amplitude(seed, index)).coerceAtLeast(barPx)
            val x = index * (barPx + gapPx)
            val y = (size.height - barHeight) / 2
            val played = (index + 0.5f) / count <= progress
            if (played) {
                // Neon glow: two soft tubes behind the crisp bar.
                val glow = barPx * 2.4f
                drawRoundRect(
                    color = accent.copy(alpha = 0.20f),
                    topLeft = Offset(x - glow / 2, y - glow / 2),
                    size = Size(barPx + glow, barHeight + glow),
                    cornerRadius = CornerRadius((barPx + glow) / 2),
                )
                drawRoundRect(
                    color = accent.copy(alpha = 0.45f),
                    topLeft = Offset(x - barPx * 0.5f, y - barPx * 0.5f),
                    size = Size(barPx * 2f, barHeight + barPx),
                    cornerRadius = CornerRadius(barPx),
                )
            }
            drawRoundRect(
                color = if (played) accent else inactiveColor,
                topLeft = Offset(x, y),
                size = Size(barPx, barHeight),
                cornerRadius = radius,
            )
        }
    }
}

/**
 * Deterministic pseudo-random amplitude in [0.15, 1] for bar [index].
 * A small integer hash keeps it stable across runs and devices.
 */
private fun amplitude(seed: Int, index: Int): Float {
    var x = seed + index * 0x9E3779B9.toInt()
    x = x xor (x ushr 16)
    x *= 0x7FEB352D
    x = x xor (x ushr 15)
    x *= 0x846CA68B.toInt()
    x = x xor (x ushr 16)
    val unit = ((x ushr 8) and 0xFFFF) / 65535f
    return 0.15f + unit * 0.85f
}
