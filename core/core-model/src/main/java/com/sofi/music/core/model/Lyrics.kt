package com.sofi.music.core.model

/**
 * Lyrics for a song (UC-07 / Fase 6). `text` is the plain-text fallback;
 * `syncedLines` carries LRC timestamps when the source provided timing.
 */
data class Lyrics(
    val songId: String,
    val text: String,
    val syncedLines: List<LyricLine>?,
    val source: LyricsSource,
)

data class LyricLine(
    val timestamp: Long,
    val text: String,
)

enum class LyricsSource {
    EMBEDDED,
    SERVER,
    EXTERNAL,
}
