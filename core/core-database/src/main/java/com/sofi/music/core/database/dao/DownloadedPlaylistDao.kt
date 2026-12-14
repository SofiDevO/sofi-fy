package com.sofi.music.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sofi.music.core.database.entity.DownloadedPlaylistEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadedPlaylistDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(playlist: DownloadedPlaylistEntity)

    @Query("SELECT * FROM downloaded_playlists WHERE playlistId = :playlistId")
    suspend fun get(playlistId: String): DownloadedPlaylistEntity?

    @Query("SELECT playlistId FROM downloaded_playlists")
    fun observePlaylistIds(): Flow<List<String>>

    @Query("DELETE FROM downloaded_playlists WHERE playlistId = :playlistId")
    suspend fun delete(playlistId: String)
}
