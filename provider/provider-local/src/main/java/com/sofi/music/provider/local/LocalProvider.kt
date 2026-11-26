package com.sofi.music.provider.local

import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.sofi.music.core.common.Result
import com.sofi.music.core.common.resultOf
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.Genre
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.SyncState
import com.sofi.music.provider.api.MusicProvider
import com.sofi.music.provider.api.ProviderCredentials
import com.sofi.music.provider.api.SearchResult
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local library provider backed by MediaStore (device storage).
 * Playback resolves to content:// URIs — no auth, scoped-storage safe.
 */
@Singleton
class LocalProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : MusicProvider {

    override val type: ProviderType = ProviderType.LOCAL

    override suspend fun authenticate(credentials: ProviderCredentials): Result<Unit> =
        Result.Success(Unit)

    override suspend fun validateConnection(): Result<Boolean> = Result.Success(true)

    override suspend fun getSongs(): Result<List<Song>> = resultOf { querySongs() }

    override suspend fun getAlbums(): Result<List<Album>> = resultOf {
        querySongs().groupBy { it.albumId }.map { (albumId, group) ->
            val first = group.first()
            Album(
                id = albumId ?: "LOCAL_singles",
                providerId = PROVIDER_ID,
                name = first.album,
                artist = first.artist,
                artistId = first.artistId,
                songCount = group.size,
                duration = group.sumOf { it.duration },
                year = first.year,
                genre = first.genre,
                coverArtUrl = first.coverArtUrl,
                songs = group.sortedBy { it.trackNumber ?: 0 },
                isFavorite = false,
                rating = null,
                dateAdded = group.mapNotNull { s -> s.dateAdded }.maxOrNull(),
                syncState = SyncState.LOCAL_ONLY,
            )
        }.sortedBy { it.name.lowercase() }
    }

    override suspend fun getArtists(): Result<List<Artist>> = resultOf {
        querySongs().groupBy { it.artist }.map { (artistName, group) ->
            Artist(
                id = "LOCAL_ARTIST_${artistName.lowercase().hashCode()}",
                providerId = PROVIDER_ID,
                name = artistName,
                albumCount = group.mapNotNull { it.albumId }.distinct().size,
                songCount = group.size,
                biography = null,
                imageUrl = null,
                coverArtUrl = group.first().coverArtUrl,
                isFavorite = false,
                syncState = SyncState.LOCAL_ONLY,
            )
        }.sortedBy { it.name.lowercase() }
    }

    override suspend fun getAlbum(id: String): Result<Album> = resultOf {
        (getAlbums() as? Result.Success)?.data?.find { it.id == id } ?: error("Album not found")
    }

    override suspend fun getArtist(id: String): Result<Artist> = resultOf {
        (getArtists() as? Result.Success)?.data?.find { it.id == id } ?: error("Artist not found")
    }

    override suspend fun getGenres(): Result<List<Genre>> = resultOf {
        querySongs().mapNotNull { it.genre }.distinct().sorted()
            .map { Genre(name = it, songCount = 0, albumCount = 0) }
    }

    override suspend fun search(query: String): Result<SearchResult> = resultOf {
        val q = query.lowercase()
        val matches = querySongs().filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
        }
        SearchResult(songs = matches)
    }

    override suspend fun getPlaylists(): Result<List<Playlist>> = Result.Success(emptyList())
    override suspend fun createPlaylist(name: String): Result<Playlist> =
        Result.Error(UnsupportedOperationException("Local playlists are stored in Room"))
    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>): Result<Unit> =
        Result.Error(UnsupportedOperationException("Local playlists are stored in Room"))
    /** Room is the source of truth for local files; the repository writes first. */
    override suspend fun setFavorite(id: String, favorite: Boolean, kind: MusicProvider.FavoriteKind): Result<Unit> = Result.Success(Unit)

    override suspend fun getFavoriteIds(): Result<MusicProvider.FavoriteIds?> = Result.Success(null)
    override suspend fun setRating(id: String, rating: Int): Result<Unit> = Result.Success(Unit)

    /** Local playback: content:// URI readable without extra permissions. */
    override suspend fun getStreamUrl(songId: String): Result<String> = resultOf {
        val mediaId = songId.removePrefix("LOCAL_").toLongOrNull()
            ?: error("Invalid local song id: $songId")
        android.content.ContentUris.withAppendedId(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            mediaId,
        ).toString()
    }

    private fun querySongs(): List<Song> {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        // GENRE/BITRATE columns only exist from API 30; minSdk is 29.
        val supportsApi30 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.YEAR)
            if (supportsApi30) {
                add(MediaStore.Audio.Media.GENRE)
                add(MediaStore.Audio.Media.BITRATE)
            }
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DATA)
            add(MediaStore.Audio.Media.DATE_ADDED)
        }.toTypedArray()
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val songs = mutableListOf<Song>()

        context.contentResolver.query(collection, projection, selection, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val genreCol = if (supportsApi30) cursor.getColumnIndex(MediaStore.Audio.Media.GENRE) else -1
            val bitrateCol = if (supportsApi30) cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE) else -1
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val albumId = cursor.getLong(albumIdCol)
                val rawTrack = cursor.getInt(trackCol)
                val year = cursor.getInt(yearCol)
                songs += Song(
                    id = "LOCAL_$id",
                    providerId = PROVIDER_ID,
                    title = cursor.getString(titleCol),
                    artist = cursor.getString(artistCol)
                        .takeUnless { it == "<unknown>" } ?: "Desconocido",
                    artistId = null,
                    album = cursor.getString(albumCol) ?: "",
                    albumId = "LOCAL_ALBUM_$albumId",
                    trackNumber = if (rawTrack > 1000) rawTrack % 1000 else rawTrack.takeIf { it > 0 },
                    discNumber = if (rawTrack > 1000) rawTrack / 1000 else null,
                    duration = cursor.getLong(durationCol),
                    year = year.takeIf { it > 0 },
                    genre = if (genreCol >= 0) cursor.getString(genreCol) else null,
                    bitrate = if (bitrateCol >= 0) cursor.getInt(bitrateCol).takeIf { it > 0 } else null,
                    sampleRate = null, // not exposed by MediaStore
                    size = cursor.getLong(sizeCol),
                    coverArtUrl = "content://media/external/audio/albumart/$albumId",
                    path = cursor.getString(dataCol),
                    isFavorite = false,
                    playCount = 0,
                    rating = null,
                    lastPlayed = null,
                    dateAdded = Instant.ofEpochSecond(cursor.getLong(dateAddedCol)),
                    syncState = SyncState.LOCAL_ONLY,
                )
            }
        }
        return songs
    }

    companion object {
        const val PROVIDER_ID = "LOCAL"
    }
}
