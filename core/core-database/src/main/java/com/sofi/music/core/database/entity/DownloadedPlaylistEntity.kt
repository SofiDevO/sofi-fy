package com.sofi.music.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A playlist whose future additions should be kept available offline. */
@Entity(tableName = "downloaded_playlists")
data class DownloadedPlaylistEntity(
    @PrimaryKey val playlistId: String,
    val format: String,
    val createdAt: Long,
)
