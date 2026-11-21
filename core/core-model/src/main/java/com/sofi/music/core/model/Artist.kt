package com.sofi.music.core.model

data class Artist(
    val id: String,
    val providerId: String,
    val name: String,
    val albumCount: Int,
    val songCount: Int,
    val biography: String?,
    val imageUrl: String?,
    val coverArtUrl: String?,
    val albums: List<Album> = emptyList(),
    val isFavorite: Boolean,
    val syncState: SyncState,
)

data class Genre(
    val name: String,
    val songCount: Int,
    val albumCount: Int,
)
