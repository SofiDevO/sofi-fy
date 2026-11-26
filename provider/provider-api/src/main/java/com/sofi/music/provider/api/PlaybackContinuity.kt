package com.sofi.music.provider.api

/**
 * P1-16 — server-side play queue snapshot.
 *
 * All ids are COMPOSITE domain ids (`NAVIDROME_…`, `JELLYFIN_…`), matching
 * [com.sofi.music.core.model.Song.id]. Providers own the prefix/unprefix dance;
 * the repository only resolves already-composite ids against Room.
 */
data class PlayQueueSnapshot(
    val songIds: List<String> = emptyList(),
    val currentSongId: String? = null,
    val positionMs: Long = 0L,
)

/**
 * P1-16 — resume point of a single track (Navidrome bookmark / Jellyfin
 * `UserData.PlaybackPositionTicks`). [songId] is a COMPOSITE domain id.
 */
data class Bookmark(
    val songId: String,
    val positionMs: Long,
    val createdAt: String? = null,
)
