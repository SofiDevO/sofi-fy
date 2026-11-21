package com.sofi.music.core.database.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "playlists",
    indices = [Index("providerId")],
)
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val providerId: String?,
    val remoteId: String?,
    val name: String,
    val description: String?,
    val songCount: Int,
    val duration: Long,
    val coverArtUrl: String?,
    val isLocalOnly: Boolean,
    val syncState: String,
    val createdAt: Long,
    val updatedAt: Long?,
)

@Entity(
    tableName = "playlist_songs",
    primaryKeys = ["playlistId", "songId", "position"],
    indices = [Index("playlistId"), Index("songId")],
)
data class PlaylistSongEntity(
    val playlistId: String,
    val songId: String,
    val position: Int,
    val addedAt: Long,
)

data class PlaylistWithSongs(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = androidx.room.Junction(
            value = PlaylistSongEntity::class,
            parentColumn = "playlistId",
            entityColumn = "songId",
        ),
    )
    val songs: List<SongEntity>,
)

data class AlbumWithSongs(
    @Embedded val album: AlbumEntity,
    @Relation(parentColumn = "id", entityColumn = "albumId")
    val songs: List<SongEntity>,
)
