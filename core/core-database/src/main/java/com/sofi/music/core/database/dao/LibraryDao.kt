package com.sofi.music.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.sofi.music.core.database.entity.AlbumEntity
import com.sofi.music.core.database.entity.AlbumWithSongs
import com.sofi.music.core.database.entity.ArtistEntity
import com.sofi.music.core.database.entity.SongEntity
import com.sofi.music.core.database.entity.FollowedArtist
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {

    // ---- Albums ----

    @Query("SELECT * FROM albums ORDER BY name COLLATE NOCASE ASC")
    fun observeAlbums(): Flow<List<AlbumEntity>>

    @Query(
        """
        SELECT * FROM albums
        WHERE (:providerId IS NULL OR providerId = :providerId)
        ORDER BY
          CASE WHEN :sort = 'NAME' THEN name COLLATE NOCASE END ASC,
          CASE WHEN :sort = 'YEAR' THEN year END ASC,
          CASE WHEN :sort = 'DATE_ADDED' THEN dateAdded END ASC,
          CASE WHEN :sort = 'ARTIST' THEN artist COLLATE NOCASE END ASC
        """,
    )
    fun observeAlbumsSorted(providerId: String?, sort: String): Flow<List<AlbumEntity>>

    @Query(
        """
        SELECT * FROM albums
        WHERE (:providerId IS NULL OR providerId = :providerId)
        ORDER BY
          CASE WHEN :sort = 'NAME' THEN name COLLATE NOCASE END DESC,
          CASE WHEN :sort = 'YEAR' THEN year END DESC,
          CASE WHEN :sort = 'DATE_ADDED' THEN dateAdded END DESC,
          CASE WHEN :sort = 'ARTIST' THEN artist COLLATE NOCASE END DESC
        """,
    )
    fun observeAlbumsSortedDesc(providerId: String?, sort: String): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums ORDER BY dateAdded DESC LIMIT :limit")
    fun observeRecentlyAddedAlbums(limit: Int = 10): Flow<List<AlbumEntity>>

    @Transaction
    @Query("SELECT * FROM albums WHERE id = :albumId")
    fun observeAlbumWithSongs(albumId: String): Flow<AlbumWithSongs?>

    @Transaction
    @Query("SELECT * FROM albums WHERE id = :albumId")
    suspend fun getAlbumWithSongs(albumId: String): AlbumWithSongs?

    @Query("SELECT * FROM albums WHERE id = :albumId")
    suspend fun getAlbum(albumId: String): AlbumEntity?

    // ---- Visual merge: every provider copy sharing a mergeKey ----

    @Query("SELECT * FROM albums WHERE mergeKey = :mergeKey")
    suspend fun getAlbumCopies(mergeKey: String): List<AlbumEntity>

    @Query("SELECT * FROM albums WHERE mergeKey = :mergeKey")
    fun observeAlbumCopies(mergeKey: String): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums WHERE id = :albumId")
    fun observeAlbum(albumId: String): Flow<AlbumEntity?>

    @Query("SELECT * FROM albums WHERE artistId IN (:artistIds)")
    fun observeAlbumsOfArtists(artistIds: List<String>): Flow<List<AlbumEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlbums(albums: List<AlbumEntity>)

    @Query("DELETE FROM albums WHERE providerId = :providerId")
    suspend fun deleteAlbumsOfProvider(providerId: String)

    // ---- Artists ----

    @Query("SELECT * FROM artists ORDER BY name COLLATE NOCASE ASC")
    fun observeArtists(): Flow<List<ArtistEntity>>

    @Query("SELECT * FROM artists ORDER BY name COLLATE NOCASE ASC")
    suspend fun getArtists(): List<ArtistEntity>

    @Query("SELECT * FROM artists WHERE (:providerId IS NULL OR providerId = :providerId) ORDER BY name COLLATE NOCASE ASC")
    fun observeArtistsFiltered(providerId: String?): Flow<List<ArtistEntity>>

    @Query("SELECT * FROM artists WHERE id = :artistId")
    fun observeArtist(artistId: String): Flow<ArtistEntity?>

    @Query("SELECT * FROM artists WHERE id = :artistId")
    suspend fun getArtist(artistId: String): ArtistEntity?

    @Query("SELECT * FROM artists WHERE mergeKey = :mergeKey")
    suspend fun getArtistCopies(mergeKey: String): List<ArtistEntity>

    @Query("SELECT * FROM albums WHERE artistId = :artistId ORDER BY name COLLATE NOCASE ASC")
    fun observeAlbumsOfArtist(artistId: String): Flow<List<AlbumEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtists(artists: List<ArtistEntity>)

    @Query("DELETE FROM artists WHERE providerId = :providerId")
    suspend fun deleteArtistsOfProvider(providerId: String)

    // ---- Songs ----

    @Query("SELECT * FROM songs WHERE (:providerId IS NULL OR providerId = :providerId) ORDER BY title COLLATE NOCASE ASC")
    fun observeSongs(providerId: String?): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE albumId = :albumId ORDER BY discNumber, trackNumber")
    suspend fun getSongsOfAlbum(albumId: String): List<SongEntity>

    @Query("SELECT * FROM songs WHERE id = :songId")
    suspend fun getSong(songId: String): SongEntity?

    // ---- Visual merge: every provider copy sharing a mergeKey ----

    @Query("SELECT * FROM songs WHERE mergeKey = :mergeKey")
    suspend fun getSongCopies(mergeKey: String): List<SongEntity>

    @Query("SELECT * FROM songs WHERE id IN (:songIds)")
    suspend fun getSongsByIds(songIds: List<String>): List<SongEntity>

    @Query("SELECT * FROM songs WHERE albumId IN (:albumIds)")
    fun observeSongsOfAlbums(albumIds: List<String>): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE ASC")
    suspend fun getAllSongs(): List<SongEntity>

    @Query(
        """
        SELECT * FROM songs
        WHERE (:providerId IS NULL OR providerId = :providerId)
          AND (:genre IS NULL OR genre = :genre)
        ORDER BY title COLLATE NOCASE ASC
        """,
    )
    fun observeSongsFiltered(providerId: String?, genre: String?): Flow<List<SongEntity>>

    @Query("SELECT DISTINCT genre FROM songs WHERE genre IS NOT NULL ORDER BY genre")
    fun observeGenres(): Flow<List<String>>

    @Query(
        """
        SELECT genre AS name, COUNT(*) AS songCount, COUNT(DISTINCT albumId) AS albumCount
        FROM songs WHERE genre IS NOT NULL
        GROUP BY genre ORDER BY genre
        """,
    )
    fun observeGenreStats(): Flow<List<GenreRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSongs(songs: List<SongEntity>)

    @Query("DELETE FROM songs WHERE providerId = :providerId")
    suspend fun deleteSongsOfProvider(providerId: String)

    // ---- Search (database-first, Symfonium-style) ----

    @Query(
        """
        SELECT * FROM songs WHERE title LIKE '%' || :query || '%'
           OR artist LIKE '%' || :query || '%'
           OR album LIKE '%' || :query || '%'
        LIMIT 50
        """,
    )
    suspend fun searchSongs(query: String): List<SongEntity>

    @Query(
        """
        SELECT * FROM albums WHERE name LIKE '%' || :query || '%'
           OR artist LIKE '%' || :query || '%'
        LIMIT 20
        """,
    )
    suspend fun searchAlbums(query: String): List<AlbumEntity>

    @Query("SELECT * FROM artists WHERE name LIKE '%' || :query || '%' LIMIT 20")
    suspend fun searchArtists(query: String): List<ArtistEntity>

    // ---- Favorites / ratings ----

    @Query("UPDATE songs SET isFavorite = :favorite WHERE id = :songId")
    suspend fun setSongFavorite(songId: String, favorite: Boolean)

    @Query("UPDATE albums SET isFavorite = :favorite WHERE id = :albumId")
    suspend fun setAlbumFavorite(albumId: String, favorite: Boolean)

    @Query("UPDATE artists SET isFavorite = :favorite WHERE id = :artistId")
    suspend fun setArtistFavorite(artistId: String, favorite: Boolean)

    /** V1.1-1: cache the server biography fetched on demand. */
    @Query("UPDATE artists SET biography = :biography WHERE id = :artistId")
    suspend fun setArtistBiography(artistId: String, biography: String?)

    @Query("UPDATE songs SET rating = :rating WHERE id = :songId")
    suspend fun setSongRating(songId: String, rating: Int?)

    @Query("UPDATE albums SET rating = :rating WHERE id = :albumId")
    suspend fun setAlbumRating(albumId: String, rating: Int?)

    /** P0-28: cache the album overview fetched on demand. */
    @Query("UPDATE albums SET description = :description WHERE id = :albumId")
    suspend fun setAlbumDescription(albumId: String, description: String?)

    @Query("SELECT * FROM songs WHERE isFavorite = 1 ORDER BY title")
    fun observeFavoriteSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM albums WHERE isFavorite = 1 ORDER BY name")
    fun observeFavoriteAlbums(): Flow<List<AlbumEntity>>

    /** P0-58: top rated songs/albums (local rating; servers may not support it). */
    @Query("SELECT * FROM songs WHERE rating >= :minRating ORDER BY rating DESC, title COLLATE NOCASE ASC")
    fun observeTopRatedSongs(minRating: Int = 4): Flow<List<SongEntity>>

    @Query("SELECT * FROM albums WHERE rating >= :minRating ORDER BY rating DESC, name COLLATE NOCASE ASC")
    fun observeTopRatedAlbums(minRating: Int = 4): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM artists WHERE isFavorite = 1 ORDER BY name COLLATE NOCASE ASC")
    fun observeFavoriteArtists(): Flow<List<ArtistEntity>>

    // ---- Playback stats ----

    @Query("UPDATE songs SET playCount = playCount + 1, lastPlayed = :now WHERE id = :songId")
    suspend fun recordPlayback(songId: String, now: Long)

    @Query("SELECT * FROM songs ORDER BY playCount DESC LIMIT :limit")
    fun observeTopSongs(limit: Int = 10): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs ORDER BY lastPlayed DESC LIMIT :limit")
    fun observeRecentlyPlayed(limit: Int = 10): Flow<List<SongEntity>>

    // ---- Counts / sync state ----

    @Query("SELECT COUNT(*) FROM albums WHERE providerId = :providerId")
    suspend fun albumCount(providerId: String): Int

    @Query("DELETE FROM albums")
    suspend fun clearAlbums()

    @Query("DELETE FROM artists")
    suspend fun clearArtists()

    @Query("DELETE FROM songs")
    suspend fun clearSongs()

    // ---- Followed Artists (P1-15) ----

    @Query("SELECT * FROM followed_artists WHERE providerId = :providerId ORDER BY name COLLATE NOCASE ASC")
    fun observeFollowedArtists(providerId: String?): Flow<List<FollowedArtist>>

    @Query("SELECT * FROM followed_artists WHERE artistId = :artistId AND providerId = :providerId")
    fun observeFollowedArtist(artistId: String, providerId: String): Flow<FollowedArtist?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFollowedArtists(followedArtists: List<FollowedArtist>)

    @Query("DELETE FROM followed_artists WHERE providerId = :providerId")
    suspend fun deleteFollowedArtistsOfProvider(providerId: String)

    @Query("DELETE FROM followed_artists")
    suspend fun clearFollowedArtists()

    @Query("UPDATE followed_artists SET notifiedAt = :now WHERE artistId = :artistId AND providerId = :providerId")
    suspend fun setFollowedArtistNotified(artistId: String, providerId: String, now: Long)

    // ---- Fase C: offline visibility (joins downloads; Room observes both) ----

    @Query(
        """
        SELECT DISTINCT s.artistId FROM songs s
        INNER JOIN downloads d ON d.songId = s.id
        WHERE d.status = 'COMPLETED' AND s.artistId IS NOT NULL
        """,
    )
    fun observeOfflineArtistIds(): Flow<List<String>>

    @Query(
        """
        SELECT DISTINCT s.genre FROM songs s
        INNER JOIN downloads d ON d.songId = s.id
        WHERE d.status = 'COMPLETED' AND s.genre IS NOT NULL
        """,
    )
    fun observeOfflineGenres(): Flow<List<String>>
}

data class GenreRow(
    val name: String,
    val songCount: Int,
    val albumCount: Int,
)
