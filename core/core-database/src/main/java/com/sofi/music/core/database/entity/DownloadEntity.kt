package com.sofi.music.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "downloads",
    indices = [Index("status"), Index("albumId"), Index("lastPlayed"), Index("kind")],
)
data class DownloadEntity(
    /** songId is the PK: one local copy per song, regardless of origin. */
    @PrimaryKey val songId: String,
    val songTitle: String,
    val artist: String,
    val albumId: String?,
    val albumName: String?,
    val coverArtUrl: String?,
    val format: String,               // AudioFormat.name
    @ColumnInfo(defaultValue = "PERMANENT")
    val kind: String = "PERMANENT",   // DownloadKind.name
    val localPath: String,            // file:// path inside app storage
    val fileSize: Long,               // bytes on disk (final)
    val expectedBytes: Long,          // content-length at enqueue (0 = unknown)
    val duration: Long,
    val downloadedBytes: Long = 0,    // progress (partial file size)
    val status: String,               // DownloadStatus.name
    val error: String? = null,
    val downloadDate: Long,
    val lastPlayed: Long? = null,
)
