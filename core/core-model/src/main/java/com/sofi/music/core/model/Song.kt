package com.sofi.music.core.model

import java.time.Instant

data class Song(
    val id: String,
    val providerId: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val album: String,
    val albumId: String?,
    val trackNumber: Int?,
    val discNumber: Int?,
    val duration: Long,
    val year: Int?,
    val genre: String?,
    val bitrate: Int?,
    val sampleRate: Int?,
    val size: Long?,
    val coverArtUrl: String?,
    val path: String?,
    val isFavorite: Boolean,
    val playCount: Int,
    val rating: Int?,                    // 0-5 estrellas (UC-11)
    val lastPlayed: Instant?,
    val dateAdded: Instant?,
    val syncState: SyncState,
    /** Other provider copies merged into this visual entry (never deleted). */
    val copyIds: List<String> = emptyList(),
)
