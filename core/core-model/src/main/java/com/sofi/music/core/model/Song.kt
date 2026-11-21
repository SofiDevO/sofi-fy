package com.sofi.music.core.model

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
    val syncState: SyncState,
)
