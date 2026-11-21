package com.sofi.music.core.ui.color

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import com.sofi.music.core.designsystem.theme.DefaultAccent
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.utils.io.readRemaining
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray

/**
 * Singleton holding the dynamic accent color of the app.
 * Screens set it from their artwork (album/artist detail) or from the
 * now-playing track; default is the brand violet.
 */
@Singleton
class DynamicAccentState @Inject constructor() {
    private val _accent = MutableStateFlow(DefaultAccent)
    val accent: StateFlow<Color> = _accent.asStateFlow()

    fun set(color: Color) {
        if (color != _accent.value) _accent.value = color
    }

    fun reset() {
        _accent.value = DefaultAccent
    }
}

/**
 * Extracts the dominant/vibrant color from album artwork using Palette API,
 * supporting http(s) URLs (Navidrome/Jellyfin) and content:// URIs (local art).
 */
@Singleton
class ArtworkColorExtractor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    suspend fun extract(url: String?): Color = withContext(Dispatchers.Default) {
        if (url.isNullOrBlank()) return@withContext DefaultAccent
        try {
            val bitmap = when {
                url.startsWith("content://") || url.startsWith("file://") ->
                    context.contentResolver.openInputStream(Uri.parse(url))
                        ?.use { BitmapFactory.decodeStream(it) }

                else -> downloadBytes(url)?.let {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    BitmapFactory.decodeByteArray(it, 0, it.size, opts)
                }
            }
            if (bitmap == null) {
                DefaultAccent
            } else {
                val palette = Palette.from(bitmap).generate()
                val swatch = palette.vibrantSwatch
                    ?: palette.darkVibrantSwatch
                    ?: palette.mutedSwatch
                    ?: palette.dominantSwatch
                swatch?.rgb?.let { rgb ->
                    // Slightly boost saturation for glassmorphism visibility on dark base
                    val color = Color(rgb)
                    enhanceForDarkBackground(color)
                } ?: DefaultAccent
            }
        } catch (e: Exception) {
            DefaultAccent
        }
    }

    private fun downloadBytes(url: String): ByteArray? = try {
        val connection = java.net.URL(url).openConnection()
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        connection.getInputStream().use { input ->
            val out = ByteArrayOutputStream()
            input.copyTo(out)
            out.toByteArray()
        }
    } catch (e: Exception) {
        null
    }

    /** Lighten/saturate so the accent pops over a dark base (WCAG-friendly). */
    private fun enhanceForDarkBackground(color: Color): Color {
        val hsl = color.toHsl()
        val lifted = if (hsl[2] < 0.35f) hsl[2] + 0.25f else hsl[2]
        val saturated = (hsl[1] * 1.25f).coerceAtMost(1f)
        return Color.fromHsl(hsl[0], saturated, lifted.coerceAtMost(0.85f))
    }

    private fun Color.toHsl(): FloatArray {
        val r = red
        val g = green
        val b = blue
        val max = kotlin.math.max(r, kotlin.math.max(g, b))
        val min = kotlin.math.min(r, kotlin.math.min(g, b))
        var h = 0f
        var s = 0f
        val l = (max + min) / 2f
        if (max != min) {
            val d = max - min
            s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
            h = when (max) {
                r -> (g - b) / d + (if (g < b) 6f else 0f)
                g -> (b - r) / d + 2f
                else -> (r - g) / d + 4f
            } / 6f
        }
        return floatArrayOf(h, s, l)
    }

    private fun Color.Companion.fromHsl(h: Float, s: Float, l: Float): Color {
        fun hueToF(p: Float, q: Float, t: Float): Float {
            var tt = t
            if (tt < 0f) tt += 1f
            if (tt > 1f) tt -= 1f
            return when {
                tt < 1f / 6f -> p + (q - p) * 6f * tt
                tt < 1f / 2f -> q
                tt < 2f / 3f -> p + (q - p) * (2f / 3f - tt) * 6f
                else -> p
            }
        }
        val r: Float
        val g: Float
        val b: Float
        if (s == 0f) {
            r = l; g = l; b = l
        } else {
            val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
            val p = 2f * l - q
            r = hueToF(p, q, h + 1f / 3f)
            g = hueToF(p, q, h)
            b = hueToF(p, q, h - 1f / 3f)
        }
        return Color(r, g, b)
    }
}
