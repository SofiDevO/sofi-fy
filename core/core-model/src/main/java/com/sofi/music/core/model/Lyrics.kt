package com.sofi.music.core.model

import kotlinx.serialization.Serializable

/**
 * Lyrics for a song (UC-07 / Fase 6). `text` is the plain-text fallback;
 * `syncedLines` carries LRC timestamps when the source provided timing.
 * Serializable since v1.1.4 so the Room lyrics cache can store synced lines.
 */
@Serializable
data class Lyrics(
    val songId: String,
    val text: String,
    val syncedLines: List<LyricLine>?,
    val source: LyricsSource,
)

@Serializable
data class LyricLine(
    val timestamp: Long,
    val text: String,
)

@Serializable
enum class LyricsSource {
    EMBEDDED,
    SERVER,
    EXTERNAL,
}
