package com.sofi.music.core.model

data class Playlist(
    val id: String,
    val providerId: String?,
    val name: String,
    val description: String?,
    val songCount: Int,
    val duration: Long,
    val coverArtUrl: String?,
    val songs: List<Song> = emptyList(),
    val isLocalOnly: Boolean,
    val syncState: SyncState,
)

