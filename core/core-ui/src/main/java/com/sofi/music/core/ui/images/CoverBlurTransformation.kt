package com.sofi.music.core.ui.images

import android.graphics.Bitmap
import coil3.size.Size
import coil3.transform.Transformation

/**
 * Blurs artwork at the bitmap level for use as a background (lyrics panel,
 * ambient headers…).
 *
 * Why not `Modifier.blur()`: it is a no-op below API 31, and this app supports
 * Android 10 (API 29). A stacked box blur on a small bitmap runs once per image
 * load on Coil's background dispatcher and works on every supported version.
 *
 * The bitmap is downscaled to [MAX_DIMENSION] first (the result is upscaled by
 * the UI anyway), which keeps the blur cheap and smooth.
 */
class CoverBlurTransformation(
    private val radius: Int = DEFAULT_RADIUS,
) : Transformation() {

    override val cacheKey: String = "coverBlur:$radius"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        // Defensive: getPixels() throws on hardware bitmaps. Coil normally
        // disables them when a transformation is present, but never crash the
        // image pipeline over it.
        val source = if (input.config == Bitmap.Config.HARDWARE) {
            input.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            input
        }
        val scale = MAX_DIMENSION.toFloat() / maxOf(source.width, source.height)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            source
        }
        val width = scaled.width
        val height = scaled.height
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        val blurred = boxBlur(pixels, width, height, radius.coerceIn(1, MAX_RADIUS), passes = 3)
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(blurred, 0, width, 0, 0, width, height)
        }
    }

    companion object {
        const val DEFAULT_RADIUS = 14

        /** Small working size: enough for a soft background, tiny to blur. */
        private const val MAX_DIMENSION = 160

        /** Larger radii stop adding anything at this size. */
        private const val MAX_RADIUS = 25
    }
}

/**
 * Separable box blur repeated [passes] times (≈ Gaussian).
 *
 * Each pass is horizontal → vertical, sliding a window of `2 * radius + 1`
 * pixels with edge clamping. Operates on ARGB_8888 packed ints.
 */
private fun boxBlur(
    pixels: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    passes: Int,
): IntArray {
    val buffer = IntArray(pixels.size)
    var src = pixels
    var dst = buffer
    repeat(passes) {
        horizontalPass(src, dst, width, height, radius)
        verticalPass(dst, src, width, height, radius)
    }
    return src
}

private fun horizontalPass(src: IntArray, dst: IntArray, width: Int, height: Int, radius: Int) {
    val divisor = 2 * radius + 1
    for (y in 0 until height) {
        val row = y * width
        var a = 0
        var r = 0
        var g = 0
        var b = 0
        for (i in -radius..radius) {
            val c = src[row + i.coerceIn(0, width - 1)]
            a += c ushr 24
            r += (c shr 16) and 0xFF
            g += (c shr 8) and 0xFF
            b += c and 0xFF
        }
        for (x in 0 until width) {
            dst[row + x] = ((a / divisor) shl 24) or
                ((r / divisor) shl 16) or
                ((g / divisor) shl 8) or
                (b / divisor)
            val out = src[row + (x - radius).coerceIn(0, width - 1)]
            val incoming = src[row + (x + radius + 1).coerceIn(0, width - 1)]
            a += (incoming ushr 24) - (out ushr 24)
            r += ((incoming shr 16) and 0xFF) - ((out shr 16) and 0xFF)
            g += ((incoming shr 8) and 0xFF) - ((out shr 8) and 0xFF)
            b += (incoming and 0xFF) - (out and 0xFF)
        }
    }
}

private fun verticalPass(src: IntArray, dst: IntArray, width: Int, height: Int, radius: Int) {
    val divisor = 2 * radius + 1
    for (x in 0 until width) {
        var a = 0
        var r = 0
        var g = 0
        var b = 0
        for (i in -radius..radius) {
            val c = src[i.coerceIn(0, height - 1) * width + x]
            a += c ushr 24
            r += (c shr 16) and 0xFF
            g += (c shr 8) and 0xFF
            b += c and 0xFF
        }
        for (y in 0 until height) {
            dst[y * width + x] = ((a / divisor) shl 24) or
                ((r / divisor) shl 16) or
                ((g / divisor) shl 8) or
                (b / divisor)
            val out = src[(y - radius).coerceIn(0, height - 1) * width + x]
            val incoming = src[(y + radius + 1).coerceIn(0, height - 1) * width + x]
            a += (incoming ushr 24) - (out ushr 24)
            r += ((incoming shr 16) and 0xFF) - ((out shr 16) and 0xFF)
            g += ((incoming shr 8) and 0xFF) - ((out shr 8) and 0xFF)
            b += (incoming and 0xFF) - (out and 0xFF)
        }
    }
}
