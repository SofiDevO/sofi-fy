package com.sofi.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "albums",
    indices = [Index("artistId"), Index("providerId"), Index("isFavorite"), Index("dateAdded"), Index("mergeKey")],
)
data class AlbumEntity(
    @PrimaryKey val id: String,
    val providerId: String,
    val remoteId: String,
    /** Cross-provider identity for the visual merge (see MergeIdentity). */
    @ColumnInfo(defaultValue = "") val mergeKey: String = "",
    val name: String,
    val artist: String,
    val artistId: String?,
    val songCount: Int,
    val duration: Long,
    val year: Int?,
    val genre: String?,
    val coverArtUrl: String?,
    /** P0-28: album overview/notes (Jellyfin Overview / Subsonic notes). */
    val description: String? = null,
    val isFavorite: Boolean = false,
    val rating: Int? = null,
    val dateAdded: Long? = null,
    val syncState: String,
)

@Entity(
    tableName = "followed_artists",
    indices = [Index("providerId"), Index("isFavorite")]
)
data class FollowedArtist(
    @PrimaryKey val artistId: String,
    val providerId: String,
    val remoteId: String,
    val name: String,
    val knownAlbumIds: String = "",
    val notifiedAt: Long = 0L,
    val isFavorite: Boolean = false
)

@Entity(
    tableName = "artists",
    indices = [Index("providerId"), Index("isFavorite"), Index("mergeKey")],
)
data class ArtistEntity(
    @PrimaryKey val id: String,
    val providerId: String,
    val remoteId: String,
    /** Cross-provider identity for the visual merge (see MergeIdentity). */
    @ColumnInfo(defaultValue = "") val mergeKey: String = "",
    val name: String,
    val albumCount: Int,
    val songCount: Int,
    val biography: String?,
    val imageUrl: String?,
    val coverArtUrl: String?,
    val isFavorite: Boolean = false,
    val syncState: String,
)
