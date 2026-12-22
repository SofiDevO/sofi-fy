package com.sofi.music.core.common

/**
 * Time/byte formatting shared by every feature and repository.
 * Keeping these in one place avoids per-screen helper copies drifting apart.
 */

/** Elapsed or total time as `m:ss` (or `h:mm:ss` from one hour on); 0:00 when unknown. */
fun formatTime(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    val h = totalSec / 3_600L
    val m = (totalSec % 3_600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Track duration label: same as [formatTime], but empty when the duration is unknown. */
fun formatDuration(ms: Long): String = if (ms <= 0L) "" else formatTime(ms)

/** Compact total duration for albums/playlists: `1h 5m` or `42m`. */
fun formatTotalDuration(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    val h = totalSec / 3_600L
    val m = (totalSec % 3_600L) / 60L
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

/** Human-readable byte size (decimal units, like Android storage settings). */
fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> "%.1f GB".format(bytes / 1_000_000_000.0)
    bytes >= 1_000_000L -> "%.0f MB".format(bytes / 1_000_000.0)
    bytes >= 1_000L -> "%.0f KB".format(bytes / 1_000.0)
    else -> "$bytes B"
}

/**
 * Providers (Subsonic `getAlbumInfo2` / Jellyfin `Overview`) may return notes
 * with HTML markup. Strip tags, turn `<br>` into line breaks and decode the
 * basic entities so the UI never shows raw markup.
 */
fun String.stripHtmlTags(): String =
    replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]*>"), "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .trim()
