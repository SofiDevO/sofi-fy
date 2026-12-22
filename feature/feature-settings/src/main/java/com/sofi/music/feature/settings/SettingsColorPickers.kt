package com.sofi.music.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.theme.BaseTheme
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors

@Composable
internal fun ThemeGrid(
    selectedTheme: String,
    customColor: Long,
    onSelect: (String) -> Unit,
    onSelectCustom: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BaseTheme.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { theme ->
                    ThemeTile(
                        theme = theme,
                        selected = selectedTheme == theme.name,
                        customColor = customColor,
                        onClick = {
                            if (theme == BaseTheme.Custom) onSelectCustom() else onSelect(theme.name)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun ThemeTile(
    theme: BaseTheme,
    selected: Boolean,
    customColor: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(14.dp)
    val background = if (theme == BaseTheme.Custom) Color(customColor.toInt()) else theme.background
    Row(
        modifier = modifier
            .height(50.dp)
            .clip(shape)
            .background(background)
            .border(
                BorderStroke(
                    if (selected) 2.dp else 1.dp,
                    if (selected) accent else Color.White.copy(alpha = 0.16f),
                ),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            theme.displayName,
            style = MaterialTheme.typography.labelLarge,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(Icons.Default.Check, contentDescription = "Seleccionado", tint = accent, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
internal fun CustomColorPicker(
    customColor: Long,
    accent: Color,
    onColorChange: (Long) -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val initialHsv = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(customColor.toInt(), it) }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1]) }
    var brightness by remember { mutableFloatStateOf(initialHsv[2].coerceIn(0.02f, 0.30f)) }

    fun apply(h: Float, s: Float, v: Float) {
        val argb = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)).toLong() and 0xFFFFFFFFL
        onColorChange(argb)
    }

    Column(Modifier.padding(horizontal = 12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(customColor.toInt()))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Vista previa", color = colors.textPrimary, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Así se verá el fondo de la app",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        HsvColorPicker(
            hue = hue,
            saturation = saturation,
            brightness = brightness,
            onColorChange = { h, s, v ->
                hue = h
                saturation = s
                brightness = v
                apply(h, s, v)
            },
        )
        Spacer(Modifier.height(10.dp))
        ColorSlider("Tono", hue, 0f..360f, "${hue.toInt()}°", accent) {
            hue = it
            apply(it, saturation, brightness)
        }
        ColorSlider("Saturación", saturation, 0f..1f, "${(saturation * 100).toInt()}%", accent) {
            saturation = it
            apply(hue, it, brightness)
        }
        ColorSlider("Brillo", brightness, 0.02f..0.30f, "${(brightness * 100).toInt()}%", accent) {
            brightness = it
            apply(hue, saturation, it)
        }
    }
}

/**
 * Visual HSV picker: a saturation/brightness area for the current hue plus a
 * rainbow hue strip. Brightness is capped so the base stays dark enough for
 * the app's light text, and the area is drawn at that cap so what you see is
 * what you get.
 */
@Composable
internal fun HsvColorPicker(
    hue: Float,
    saturation: Float,
    brightness: Float,
    onColorChange: (Float, Float, Float) -> Unit,
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(hue) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown()
                        fun update(position: Offset) {
                            val s = (position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val v = ((1f - position.y / size.height.toFloat()) * BRIGHTNESS_MAX)
                                .coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX)
                            onColorChange(hue, s, v)
                        }
                        update(down.position)
                        var event = awaitPointerEvent()
                        while (event.changes.any { it.pressed }) {
                            event.changes.firstOrNull { it.pressed }?.let { update(it.position) }
                            event = awaitPointerEvent()
                        }
                    }
                }
            },
    ) {
        val hueAtMax = Color(
            android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, BRIGHTNESS_MAX)),
        )
        val grayAtMax = Color(BRIGHTNESS_MAX, BRIGHTNESS_MAX, BRIGHTNESS_MAX)
        drawRect(Brush.horizontalGradient(listOf(grayAtMax, hueAtMax)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))

        val cx = saturation * size.width
        val cy = (1f - (brightness / BRIGHTNESS_MAX).coerceIn(0f, 1f)) * size.height
        val center = Offset(cx, cy)
        drawCircle(
            Color.Black.copy(alpha = 0.45f),
            radius = 10.dp.toPx(),
            center = center,
            style = Stroke(3.dp.toPx()),
        )
        drawCircle(Color.White, radius = 9.dp.toPx(), center = center, style = Stroke(2.dp.toPx()))
    }

    Spacer(Modifier.height(10.dp))

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(50))
            .pointerInput(saturation, brightness) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown()
                        fun update(position: Offset) {
                            val h = (position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f
                            onColorChange(h, saturation, brightness)
                        }
                        update(down.position)
                        var event = awaitPointerEvent()
                        while (event.changes.any { it.pressed }) {
                            event.changes.firstOrNull { it.pressed }?.let { update(it.position) }
                            event = awaitPointerEvent()
                        }
                    }
                }
            },
    ) {
        drawRect(
            Brush.horizontalGradient(
                listOf(
                    Color.Red, Color.Yellow, Color.Green, Color.Cyan,
                    Color.Blue, Color.Magenta, Color.Red,
                ),
            ),
        )
        val marker = Offset((hue / 360f) * size.width, size.height / 2f)
        drawCircle(
            Color.Black.copy(alpha = 0.45f),
            radius = 9.dp.toPx(),
            center = marker,
            style = Stroke(3.dp.toPx()),
        )
        drawCircle(Color.White, radius = 8.dp.toPx(), center = marker, style = Stroke(2.dp.toPx()))
    }
}

@Composable
internal fun ColorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    accent: Color,
    onValueChange: (Float) -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = colors.textPrimary, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.weight(1f))
        Text(valueLabel, color = colors.textSecondary, style = MaterialTheme.typography.bodyMedium)
    }
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = range,
        colors = SliderDefaults.colors(
            thumbColor = accent,
            activeTrackColor = accent,
            inactiveTrackColor = Color.White.copy(alpha = 0.12f),
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

internal const val STEP_MB = 512
internal const val MAX_MB = 8192

/** Base brightness stays low so white text keeps its contrast. */
internal const val BRIGHTNESS_MIN = 0.02f
internal const val BRIGHTNESS_MAX = 0.30f
