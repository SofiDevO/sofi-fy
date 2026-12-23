package com.sofi.music.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.sofi.music.core.database.entity.LyricsCacheEntity

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics_cache WHERE songId = :songId")
    suspend fun get(songId: String): LyricsCacheEntity?

    @Upsert
    suspend fun upsert(entity: LyricsCacheEntity)

    @Query("DELETE FROM lyrics_cache WHERE songId = :songId")
    suspend fun delete(songId: String)

    @Query("DELETE FROM lyrics_cache")
    suspend fun deleteAll()

    /** Batch delete when a whole server is removed. */
    @Query("DELETE FROM lyrics_cache WHERE songId IN (:songIds)")
    suspend fun deleteAll(songIds: List<String>)

    /** Keep the cache bounded (oldest entries first). */
    @Query(
        """
        DELETE FROM lyrics_cache WHERE songId NOT IN (
            SELECT songId FROM lyrics_cache ORDER BY cachedAt DESC LIMIT :keep
        )
        """,
    )
    suspend fun prune(keep: Int)
}
