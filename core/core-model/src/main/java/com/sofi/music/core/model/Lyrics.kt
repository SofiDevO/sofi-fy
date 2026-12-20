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

/** `[mm:ss]`, `[mm:ss.xx]` or `[mm:ss:xxx]` timestamps of an LRC file. */
private val LRC_TIMESTAMP = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

/**
 * Parses LRC content into the domain model. Lines without timestamps are
 * kept as plain text; multiple timestamps on one line produce one entry each.
 * Fraction digits are centiseconds (2) or milliseconds (3).
 */
fun parseLrc(
    songId: String,
    raw: String,
    source: LyricsSource = LyricsSource.EMBEDDED,
): Lyrics {
    val synced = mutableListOf<LyricLine>()
    val plain = mutableListOf<String>()
    raw.lineSequence().forEach { line ->
        val matches = LRC_TIMESTAMP.findAll(line).toList()
        val text = LRC_TIMESTAMP.replace(line, "").trim()
        if (text.isEmpty()) return@forEach
        plain += text
        matches.forEach { match ->
            val minutes = match.groupValues[1].toLongOrNull() ?: 0L
            val seconds = match.groupValues[2].toLongOrNull() ?: 0L
            val fraction = match.groupValues[3].let { digits ->
                when (digits.length) {
                    1 -> (digits.toLongOrNull() ?: 0L) * 100
                    2 -> (digits.toLongOrNull() ?: 0L) * 10
                    3 -> digits.toLongOrNull() ?: 0L
                    else -> 0L
                }
            }
            synced += LyricLine(
                timestamp = minutes * 60_000L + seconds * 1_000L + fraction,
                text = text,
            )
        }
    }
    return Lyrics(
        songId = songId,
        text = plain.joinToString("\n"),
        syncedLines = synced.sortedBy { it.timestamp }.takeIf { it.isNotEmpty() },
        source = source,
    )
}
