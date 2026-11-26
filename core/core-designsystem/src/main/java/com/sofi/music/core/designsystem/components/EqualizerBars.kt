package com.sofi.music.core.designsystem.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAnimationsEnabled

/**
 * P0-31: Symfonium-style animated equalizer bars used on the currently
 * playing track row (replaces the static track number).
 * V1.1-3: frozen mid-state when animations are disabled.
 */
@Composable
fun EqualizerBars(
    modifier: Modifier = Modifier,
    barCount: Int = 3,
    color: Color = LocalAccent.current,
    maxHeight: Dp = 14.dp,
) {
    val animationsEnabled = LocalAnimationsEnabled.current
    val infiniteTransition = rememberInfiniteTransition(label = "equalizerBars")
    Row(
        modifier = modifier.height(maxHeight),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(barCount) { index ->
            // V1.1-3: static mid-height bars when animations are off.
            val animatedHeight = if (!animationsEnabled) {
                maxHeight * (0.55f + index * 0.1f)
            } else {
                val barAnim by infiniteTransition.animateFloat(
                    initialValue = 0.35f,
                    targetValue = 0.95f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 420 + index * 160, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "equalizerBar-$index",
                )
                with(LocalDensity.current) { (maxHeight.toPx() * barAnim).toDp() }
            }
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(animatedHeight),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .padding(bottom = 1.dp)
                        .background(color = color),
                )
            }
        }
    }
}
