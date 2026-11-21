package com.sofi.music.core.model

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
    val syncState: SyncState,
)
