package com.sofi.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "songs",
    indices = [
        Index("albumId"),
        Index("artistId"),
        Index("genre"),
        Index("providerId"),
        Index("isFavorite"),
        Index("rating"),
        Index("lastPlayed"),
        Index("mergeKey"),
    ],
)
data class SongEntity(
    @PrimaryKey val id: String,
    val providerId: String,
    val remoteId: String,
    /** Cross-provider identity for the visual merge (see MergeIdentity). */
    @ColumnInfo(defaultValue = "") val mergeKey: String = "",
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
    val localPath: String?,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val rating: Int? = null,
    val lastPlayed: Long? = null,
    val dateAdded: Long? = null,
    val syncState: String,
)
