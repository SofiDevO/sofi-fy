package com.sofi.music.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sofi.music.core.database.entity.DownloadEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(download: DownloadEntity)

    @Query("SELECT * FROM downloads ORDER BY downloadDate DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE kind = 'PERMANENT' ORDER BY downloadDate DESC")
    fun observePermanent(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE songId = :songId")
    suspend fun byId(songId: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED'")
    suspend fun completed(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE albumId = :albumId")
    suspend fun byAlbum(albumId: String): List<DownloadEntity>

    @Query("SELECT COUNT(*) FROM downloads WHERE albumId = :albumId")
    suspend fun countForAlbum(albumId: String): Int

    @Query("UPDATE downloads SET status = :status WHERE songId = :songId")
    suspend fun setStatus(songId: String, status: String)

    @Query("UPDATE downloads SET status = :status, downloadedBytes = :bytes, error = :error WHERE songId = :songId")
    suspend fun updateProgress(songId: String, status: String, bytes: Long, error: String? = null)

    @Query("UPDATE downloads SET expectedBytes = :bytes WHERE songId = :songId")
    suspend fun setExpectedBytes(songId: String, bytes: Long)

    @Query("UPDATE downloads SET status = 'COMPLETED', fileSize = :bytes, downloadedBytes = :bytes, error = NULL WHERE songId = :songId")
    suspend fun markCompleted(songId: String, bytes: Long)

    @Query("UPDATE downloads SET lastPlayed = :now WHERE songId = :songId")
    suspend fun markPlayed(songId: String, now: Long)

    @Query("DELETE FROM downloads WHERE songId = :songId")
    suspend fun delete(songId: String)

    // ---------- Sizes ----------

    @Query("SELECT SUM(fileSize) FROM downloads WHERE status = 'COMPLETED'")
    suspend fun totalBytes(): Long?

    @Query("SELECT SUM(fileSize) FROM downloads WHERE status = 'COMPLETED' AND kind = :kind")
    suspend fun totalBytesOf(kind: String): Long?

    // ---------- Smart cache (LRU eviction by reserved size) ----------

    @Query("SELECT * FROM downloads WHERE kind = 'CACHE' ORDER BY COALESCE(lastPlayed, downloadDate) ASC")
    suspend fun cacheLruOldestFirst(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE kind = :kind")
    suspend fun byKind(kind: String): List<DownloadEntity>

    /** Upgrade CACHE → PERMANENT ("keep forever") — no re-download needed. */
    @Query("UPDATE downloads SET kind = 'PERMANENT' WHERE songId = :songId")
    suspend fun promoteToPermanent(songId: String)

    // ---------- Fase C: offline mode ----------

    /** Every COMPLETED copy (permanent or smart cache) is playable offline. */
    @Query("SELECT songId FROM downloads WHERE status = 'COMPLETED'")
    fun observeCompletedSongIds(): Flow<List<String>>

    @Query("SELECT DISTINCT albumId FROM downloads WHERE status = 'COMPLETED' AND albumId IS NOT NULL")
    fun observeCompletedAlbumIds(): Flow<List<String>>
}
