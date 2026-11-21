package com.sofi.music.core.model

import java.time.Instant

data class Album(
    val id: String,
    val providerId: String,
    val name: String,
    val artist: String,
    val artistId: String?,
    val songCount: Int,
    val duration: Long,
    val year: Int?,
    val genre: String?,
    val coverArtUrl: String?,
    val songs: List<Song> = emptyList(),
    val isFavorite: Boolean,
    val rating: Int?,                    // 0-5 estrellas (UC-11)
    val dateAdded: Instant?,
    val syncState: SyncState,
)
