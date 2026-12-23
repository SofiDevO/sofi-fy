package com.sofi.music.core.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import com.sofi.music.core.common.coverArtCacheKey
import com.sofi.music.core.common.offlineArtUri
import com.sofi.music.core.ui.R
import com.sofi.music.core.ui.images.CoverBlurTransformation

/**
 * Album artwork loaded with Coil; rounded per [cornerRadius].
 *
 * Subsonic cover-art URLs include a random salt+token when using
 * password auth, so the URL changes on every call and Coil's cache never
 * hits. We derive a stable cache key from the `id` query parameter so the
 * same artwork is served from disk/memory instantly.
 *
 * A downloaded artwork copy under `filesDir/offline_art` is preferred
 * over the remote URL, so covers render without network even if Coil's disk
 * cache was evicted or cleared.
 */
@Composable
fun CoverImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Int = 12,
    contentScale: ContentScale = ContentScale.Crop,
    // Request a size hint so Coil downsamples large images for small views.
    sizeHint: Int = 0,
    /**
     * Blurs the artwork at the bitmap level (works on API < 31, unlike
     * Modifier.blur). Meant for backgrounds; 0 leaves the image untouched.
     */
    blurRadius: Int = 0,
) {
    val context = LocalContext.current
    // Local-first: always read the persisted offline copy when it exists.
    val local = offlineArtUri(context, url)
    val stableKey = coverArtCacheKey(url)
    // Songs without artwork get the bundled thumbnail. Only as `fallback`
    // (data == null): as a loading placeholder it made every cover flash the
    // disc for a few milliseconds. The blurred background variant stays
    // transparent: a sharp fallback stretched full-screen would fight the
    // lyrics.
    val fallbackPainter = if (blurRadius == 0) {
        painterResource(R.drawable.fallback_music_thumbnail)
    } else {
        null
    }
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(local ?: url)
            // Stable cache key: the artwork id (not the full URL with random salt).
            // The blurred variant needs its own memory key or it would collide
            // with the sharp copy; the disk cache keeps the original key.
            .memoryCacheKey(if (blurRadius > 0) "$stableKey-blur$blurRadius" else stableKey)
            .diskCacheKey(stableKey)
            .apply {
                if (blurRadius > 0) {
                    // The blurred copy is upscaled by the UI: decode small.
                    size(256)
                    transformations(CoverBlurTransformation(blurRadius))
                } else if (sizeHint > 0) {
                    size(sizeHint, sizeHint)
                }
            }
            .build(),
        contentDescription = contentDescription,
        modifier = modifier.clip(RoundedCornerShape(cornerRadius.dp)),
        contentScale = contentScale,
        fallback = fallbackPainter,
    )
}

/**
 * Warms Coil's caches for artwork that is about to be shown (carousel
 * neighbors, next screens…). Uses the same stable cache keys as [CoverImage],
 * so the later render is an instant cache hit.
 */
fun preloadCover(context: android.content.Context, url: String?, sizeHint: Int = 1024) {
    if (url.isNullOrBlank()) return
    val local = offlineArtUri(context, url)
    val key = coverArtCacheKey(url)
    coil3.SingletonImageLoader.get(context).enqueue(
        ImageRequest.Builder(context)
            .data(local ?: url)
            .memoryCacheKey(key)
            .diskCacheKey(key)
            .size(sizeHint, sizeHint)
            .build(),
    )
}
