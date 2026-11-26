package com.sofi.music.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** P0-54: rating stars are the one fixed-color element in the app. */
private val RatingGold = Color(0xFFFFC93C)

/**
 * P0-32: 5-star rating with horizontal swipe support and half-star values.
 * P0-41: compact stars grouped and centered (no longer stretched full width).
 */
@Composable
fun RatingStars(
    rating: Int?,
    onRate: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    starSize: Dp = 26.dp,
) {
    var value by remember { mutableStateOf(rating?.toFloat() ?: 0f) }
    var dragValue by remember { mutableStateOf<Float?>(null) }
    var rowWidth by remember { mutableStateOf(0f) }

    LaunchedEffect(rating) {
        value = rating?.toFloat() ?: 0f
    }

    fun commit(newValue: Float) {
        val stars = newValue.roundToInt().coerceIn(0, 5)
        onRate(if (stars > 0) stars else null)
    }

    fun valueFromPosition(x: Float): Float =
        (x / rowWidth.coerceAtLeast(1f) * 5f).coerceIn(0f, 5f)

    val gap = 6.dp
    // Fixed slot width keeps the whole group compact; +10 dp gives each star
    // a comfortable tap target without stretching the row across the screen.
    val slotWidth = starSize + 10.dp

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .width(slotWidth * 5 + gap * 4)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            dragValue?.let { commit(it) }
                            dragValue = null
                        },
                        onDragCancel = { dragValue = null },
                    ) { change, _ ->
                        dragValue = valueFromPosition(change.position.x)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val newValue = valueFromPosition(offset.x)
                        if (newValue == (rating?.toFloat() ?: 0f)) onRate(null) else commit(newValue)
                    }
                }
                .onGloballyPositioned { rowWidth = it.size.width.toFloat() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            for (index in 0 until 5) {
                val star = index + 1
                val v = dragValue ?: value
                val filledFull = v >= star - 0.001f
                val isHalf = !filledFull && v > (star - 1).toFloat() && v < star && (v - (star - 1).toFloat()) >= 0.5f
                val showStar = filledFull || isHalf
                val alpha = if (filledFull) 1f else if (isHalf) 0.5f else 0.35f
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (showStar) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Rate $star stars",
                        tint = RatingGold.copy(alpha = alpha),
                        modifier = Modifier.size(starSize),
                    )
                }
            }
        }
    }
}
