package com.sofi.music.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sofi.music.core.database.entity.PlaylistEntity
import com.sofi.music.core.database.entity.PlaylistWithSongs
import com.sofi.music.core.database.entity.SmartPlaylistEntity
import com.sofi.music.core.database.entity.SyncQueueEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSongCrossings(crossings: List<com.sofi.music.core.database.entity.PlaylistSongEntity>)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun deleteCrossings(playlistId: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Query("SELECT * FROM playlists ORDER BY name COLLATE NOCASE ASC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    fun observePlaylist(playlistId: String): Flow<PlaylistEntity?>

    @Query("SELECT * FROM playlists WHERE isLocalOnly = 0 ORDER BY name COLLATE NOCASE ASC")
    fun observeServerPlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE isLocalOnly = 1 ORDER BY name COLLATE NOCASE ASC")
    fun observeLocalPlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE isLocalOnly = 0 AND providerId = :providerId ORDER BY name COLLATE NOCASE ASC")
    fun observeProviderPlaylists(providerId: String): Flow<List<PlaylistEntity>>

    @androidx.room.Transaction
    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    fun observePlaylistWithSongs(playlistId: String): Flow<PlaylistWithSongs?>

    @Query("UPDATE playlists SET syncState = :state WHERE id = :playlistId")
    suspend fun setSyncState(playlistId: String, state: String)

    // ---- Smart playlists ----

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSmartPlaylist(sp: SmartPlaylistEntity)

    @Query("DELETE FROM smart_playlists WHERE id = :id")
    suspend fun deleteSmartPlaylist(id: String)

    @Query("SELECT * FROM smart_playlists ORDER BY name COLLATE NOCASE ASC")
    fun observeSmartPlaylists(): Flow<List<SmartPlaylistEntity>>

    @Query("SELECT * FROM smart_playlists WHERE id = :id")
    suspend fun getSmartPlaylist(id: String): SmartPlaylistEntity?

    // ---- Sync queue ----

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(entry: SyncQueueEntry)

    @Query(
        """
        UPDATE sync_queue
        SET status = 'SYNCING', attempts = attempts + 1, updatedAt = :now
        WHERE id = :id
        """,
    )
    suspend fun markSyncing(id: Long, now: Long = System.currentTimeMillis())

    @Query(
        """
        UPDATE sync_queue
        SET status = 'PENDING', error = :error, updatedAt = :now
        WHERE id = :id
        """,
    )
    suspend fun markFailed(id: Long, error: String?, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM sync_queue WHERE id = :id")
    suspend fun deleteEntry(id: Long)

    @Query("DELETE FROM sync_queue")
    suspend fun clearAll()

    @Query(
        """
        SELECT * FROM sync_queue
        WHERE status = 'PENDING' OR status = 'FAILED'
        ORDER BY priority ASC, createdAt ASC
        LIMIT 1
        """,
    )
    suspend fun nextPending(): SyncQueueEntry?

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status = 'PENDING' OR status = 'FAILED'")
    fun observePendingCount(): Flow<Int>
}
