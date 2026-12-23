package com.sofi.music.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.sofi.music.core.database.entity.PlaylistEntity
import com.sofi.music.core.database.entity.PlaylistSongEntity
import com.sofi.music.core.database.entity.SmartPlaylistEntity
import com.sofi.music.core.database.entity.SongEntity
import com.sofi.music.core.database.entity.SyncQueueEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSongCrossings(crossings: List<PlaylistSongEntity>)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun deleteCrossings(playlistId: String)

    /**
     * Optimistic edits always rewrite the full ordered list in one transaction:
     * a partial update can leave duplicate positions or a transient empty list
     * in the UI. PlaylistSongEntity's key includes position, so REPLACE alone
     * cannot express a reorder.
     */
    @Transaction
    suspend fun replaceCrossings(playlistId: String, crossings: List<PlaylistSongEntity>) {
        deleteCrossings(playlistId)
        if (crossings.isNotEmpty()) upsertSongCrossings(crossings)
    }

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Transaction
    suspend fun deletePlaylistCascade(playlistId: String) {
        deleteCrossings(playlistId)
        deletePlaylist(playlistId)
    }

    @Query("SELECT * FROM playlists ORDER BY name COLLATE NOCASE ASC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    /** Local playlist name search. */
    @Query("SELECT * FROM playlists WHERE name LIKE '%' || :query || '%' ORDER BY name COLLATE NOCASE ASC")
    suspend fun searchPlaylists(query: String): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    fun observePlaylist(playlistId: String): Flow<PlaylistEntity?>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    suspend fun getPlaylist(playlistId: String): PlaylistEntity?

    /**
     * A playlist created offline keeps its `LOCAL_` primary key after syncing.
     * Matching by (providerId, remoteId) prevents a refresh from inserting a
     * duplicate row under the server-side id.
     */
    @Query(
        "SELECT * FROM playlists WHERE providerId = :providerId AND remoteId = :remoteId AND isLocalOnly = 0 LIMIT 1",
    )
    suspend fun getPlaylistByRemoteId(providerId: String, remoteId: String): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE providerId = :providerId AND isLocalOnly = 0")
    suspend fun getServerPlaylistsByProvider(providerId: String): List<PlaylistEntity>

    /**
     * Playback order comes from playlist_songs.position. A plain @Relation
     * cannot order children, so the JOIN is explicit.
     */
    @Query(
        """
        SELECT s.* FROM songs s
        INNER JOIN playlist_songs ps ON s.id = ps.songId
        WHERE ps.playlistId = :playlistId
        ORDER BY ps.position ASC
        """,
    )
    fun observePlaylistSongs(playlistId: String): Flow<List<SongEntity>>

    @Query(
        """
        SELECT s.* FROM songs s
        INNER JOIN playlist_songs ps ON s.id = ps.songId
        WHERE ps.playlistId = :playlistId
        ORDER BY ps.position ASC
        """,
    )
    suspend fun getPlaylistSongs(playlistId: String): List<SongEntity>

    @Query("UPDATE playlists SET syncState = :state WHERE id = :playlistId")
    suspend fun setSyncState(playlistId: String, state: String)

    @Query("UPDATE playlists SET remoteId = :remoteId, syncState = :state, updatedAt = :now WHERE id = :playlistId")
    suspend fun setRemoteId(playlistId: String, remoteId: String, state: String, now: Long)

    /** Clears the remote link so the playlist can be uploaded again. */
    @Query("UPDATE playlists SET remoteId = NULL, syncState = 'PENDING_SYNC', updatedAt = :now WHERE id = :playlistId")
    suspend fun resetForReupload(playlistId: String, now: Long = System.currentTimeMillis())

    @Query(
        """
        UPDATE playlists
        SET songCount = :songCount, duration = :duration, updatedAt = :now
        WHERE id = :playlistId
        """,
    )
    suspend fun updateStats(playlistId: String, songCount: Int, duration: Long, now: Long)

    @Query("UPDATE playlists SET name = :name, description = :description, updatedAt = :now WHERE id = :playlistId")
    suspend fun updateMetadata(playlistId: String, name: String, description: String?, now: Long)

    /** Songs can disappear after a library resync; keep crossings consistent. */
    @Query("DELETE FROM playlist_songs WHERE songId NOT IN (SELECT id FROM songs)")
    suspend fun pruneOrphanCrossings()

    /** Recompute denormalised counters from the ordered crossings. */
    @Query(
        """
        UPDATE playlists SET
            songCount = (SELECT COUNT(*) FROM playlist_songs ps WHERE ps.playlistId = playlists.id),
            duration = COALESCE((
                SELECT SUM(s.duration) FROM playlist_songs ps
                INNER JOIN songs s ON s.id = ps.songId
                WHERE ps.playlistId = playlists.id
            ), 0)
        WHERE EXISTS (SELECT 1 FROM playlist_songs ps WHERE ps.playlistId = playlists.id)
        """,
    )
    suspend fun refreshPlaylistStats()

    /**
     * Playlists emptied by `pruneOrphanCrossings()` fall outside the EXISTS
     * guard of [refreshPlaylistStats]; zero their counters explicitly.
     */
    @Query(
        """
        UPDATE playlists SET songCount = 0, duration = 0, updatedAt = :now
        WHERE NOT EXISTS (SELECT 1 FROM playlist_songs ps WHERE ps.playlistId = playlists.id)
        """,
    )
    suspend fun resetEmptyPlaylistStats(now: Long = System.currentTimeMillis())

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
        SET status = 'FAILED', error = :error, updatedAt = :now
        WHERE id = :id
        """,
    )
    suspend fun markFailed(id: Long, error: String?, now: Long = System.currentTimeMillis())

    /** Manual retry: clears the error and backoff ceiling and re-arms the entry. */
    @Query("UPDATE sync_queue SET status = 'PENDING', error = NULL, attempts = 0, updatedAt = :now WHERE id = :id")
    suspend fun retryEntry(id: Long, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM sync_queue WHERE id = :id")
    suspend fun deleteEntry(id: Long)

    /** Rewrites the payload, e.g. to resolve the remoteId of a queued delete. */
    @Query("UPDATE sync_queue SET payload = :payload, updatedAt = :now WHERE id = :id")
    suspend fun updatePayload(id: Long, payload: String, now: Long = System.currentTimeMillis())

    @Query(
        """
        SELECT * FROM sync_queue
        WHERE (status = 'PENDING' OR status = 'FAILED') AND attempts < :maxAttempts
        ORDER BY priority ASC, createdAt ASC
        LIMIT 1
        """,
    )
    suspend fun nextPending(maxAttempts: Int): SyncQueueEntry?

    @Query("SELECT * FROM sync_queue WHERE status = 'PENDING' OR status = 'FAILED' ORDER BY priority ASC, createdAt ASC")
    suspend fun getAllPending(): List<SyncQueueEntry>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status = 'PENDING' OR status = 'FAILED'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status = 'FAILED'")
    fun observeFailedCount(): Flow<Int>

    /**
     * A worker killed mid-operation leaves rows in SYNCING forever. Reset
     * stale ones to PENDING before draining the queue.
     */
    @Query(
        """
        UPDATE sync_queue
        SET status = 'PENDING', updatedAt = :now
        WHERE status = 'SYNCING' AND updatedAt < :cutoff
        """,
    )
    suspend fun resetStaleSyncing(cutoff: Long, now: Long = System.currentTimeMillis())

    // ---- offline visibility ----

    /** Playlist ↔ song pairs; combined with the offline snapshot in memory. */
    @Query("SELECT playlistId, songId FROM playlist_songs")
    fun observeAllPlaylistSongIds(): Flow<List<PlaylistSongRow>>
}

/** Projection for [PlaylistDao.observeAllPlaylistSongIds]. */
data class PlaylistSongRow(
    val playlistId: String,
    val songId: String,
)
