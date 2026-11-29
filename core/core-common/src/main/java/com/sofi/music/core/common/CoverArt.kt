package com.sofi.music.core.common

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Stable cover-art helpers shared by UI (Coil), downloads and the widget.
 *
 * Fase B (offline mode refinements): the artwork of a downloaded album must be
 * readable without network even when Coil's opportunistic disk cache has been
 * evicted or cleared. We persist an explicit copy under `filesDir/offline_art`
 * using a deterministic name derived from the stable cache key, so no Room
 * migration is needed and every consumer can resolve the same file.
 */

/** Directory (app-private) where offline artwork copies live. */
private const val OFFLINE_ART_DIR = "offline_art"

/**
 * Extracts a stable cache key from a cover-art URL.
 *
 * Subsonic URLs look like:
 *   https://host/rest/getCoverArt?u=user&v=1.16&c=sofi-fy&f=json&t=TOKEN&s=SALT&id=al-123
 *
 * The `id` parameter is stable across calls; the `t`/`s` (token/salt) are not.
 * Falls back to the full URL minus volatile auth params (e.g. Jellyfin, local).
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

/**
 * File name for the offline artwork copy: `sha256(stableKey) + ".img"`.
 *
 * SHA-256 keeps the name filesystem-safe (`/`, `?`, `:` are removed) and fixed
 * length. One file per artwork, shared by every song of the same album.
 * Returns `null` for blank URLs or non-http sources (e.g. `content://`).
 */
fun offlineArtFileName(url: String?): String? {
    if (url.isNullOrBlank()) return null
    if (!url.startsWith("http", ignoreCase = true)) return null
    val key = coverArtCacheKey(url)
    if (key.isBlank()) return null
    val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) } + ".img"
}

/**
 * Offline artwork file for [url] inside `filesDir/offline_art`, or `null` when
 * the URL cannot produce a local file (blank / non-http).
 */
fun offlineArtFile(context: Context, url: String?): File? {
    val name = offlineArtFileName(url) ?: return null
    return File(File(context.filesDir, OFFLINE_ART_DIR), name)
}

/**
 * `file://` URI of an existing, non-empty offline artwork copy, or `null`.
 * Callers can use it as a local-first image source.
 */
fun offlineArtUri(context: Context, url: String?): String? {
    val file = offlineArtFile(context, url) ?: return null
    return if (file.exists() && file.length() > 0) "file://${file.absolutePath}" else null
}
