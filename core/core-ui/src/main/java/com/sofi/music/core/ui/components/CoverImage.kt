package com.sofi.music.core.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest

/**
 * Album artwork loaded with Coil; rounded per [cornerRadius].
 *
 * P0-11: Subsonic cover-art URLs include a random salt+token when using
 * password auth, so the URL changes on every call and Coil's cache never
 * hits. We derive a stable cache key from the `id` query parameter so the
 * same artwork is served from disk/memory instantly.
 */
@Composable
fun CoverImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Int = 12,
    contentScale: ContentScale = ContentScale.Crop,
    // P0-17: request a size hint so Coil downsamples large images for small views.
    sizeHint: Int = 0,
) {
    val context = LocalContext.current
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(url)
            // Stable cache key: the artwork id (not the full URL with random salt).
            .memoryCacheKey(coverArtCacheKey(url))
            .diskCacheKey(coverArtCacheKey(url))
            .apply {
                if (sizeHint > 0) {
                    size(sizeHint, sizeHint)
                }
            }
            .build(),
        contentDescription = contentDescription,
        modifier = modifier.clip(RoundedCornerShape(cornerRadius.dp)),
        contentScale = contentScale,
    )
}

/**
 * Extracts a stable cache key from a cover-art URL.
 *
 * Subsonic URLs look like:
 *   https://host/rest/getCoverArt?u=user&v=1.16&c=sofi-fy&f=json&t=TOKEN&s=SALT&id=al-123
 *
 * The `id` parameter is stable across calls; the `t`/`s` (token/salt) are not.
 * Falls back to the full URL when no `id` is found (e.g. Jellyfin, local, https).
 *
 * Public so the Glance widget can reuse exactly the same Coil disk cache.
 */
fun coverArtCacheKey(url: String?): String {
    if (url.isNullOrBlank()) return ""
    // The `id` param may appear anywhere in the query, not only as `?id=`.
    val query = url.substringAfter('?', "")
    val idParam = query.split('&')
        .firstOrNull { it.startsWith("id=") }
        ?.substringAfter("id=")
        ?.takeIf { it.isNotEmpty() }
    return idParam ?: url.replace(Regex("[?&][ts]=[^&]*"), "")
}
