package com.sofi.music.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * v1.1.4 — persistent lyrics cache. Supersedes the old "no Room entity" decision:
 * the in-process cache was empty after every cold start, so opening lyrics
 * always waited for a network round-trip. `syncedLinesJson` is the serialized
 * `List<LyricLine>` (null = plain text only).
 */
@Entity(tableName = "lyrics_cache")
data class LyricsCacheEntity(
    @PrimaryKey val songId: String,
    val text: String,
    val syncedLinesJson: String?,
    val source: String,
    val cachedAt: Long,
)
