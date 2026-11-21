package com.sofi.music.provider.local

import android.content.Context
import android.provider.MediaStore
import com.sofi.music.core.common.Result
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.Genre
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.SyncState
import com.sofi.music.provider.api.FavoriteType
import com.sofi.music.provider.api.MusicProvider
import com.sofi.music.provider.api.ProviderCredentials
import com.sofi.music.provider.api.SearchResult
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local library provider backed by MediaStore (device storage).
 * Songs play directly from file paths — no authentication needed.
 */
@Singleton
class LocalProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : MusicProvider {

    override val type: ProviderType = ProviderType.LOCAL

    override suspend fun authenticate(credentials: ProviderCredentials): Result<Unit> =
        Result.Success(Unit)

    override suspend fun validateConnection(): Result<Boolean> = Result.Success(true)

    override suspend fun getSongs(): Result<List<Song>> =
        try {
            Result.Success(querySongs())
        } catch (e: Exception) {
            Result.Error(e)
        }

    override suspend fun getAlbums(): Result<List<Album>> = try {
        val songs = querySongs()
        val albums = songs.groupBy { it.albumId }.map { (albumId, group) ->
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
                dateAdded = group.mapNotNull { s -> s.dateAdded }.maxByOrNull { s -> s },
                syncState = SyncState.LOCAL_ONLY,
            )
        }
        Result.Success(albums.sortedBy { it.name.lowercase() })
    } catch (e: Exception) {
        Result.Error(e)
    }

    override suspend fun getArtists(): Result<List<Artist>> = try {
        val songs = querySongs()
        val artists = songs.groupBy { it.artist }.map { (artistName, group) ->
            val first = group.first()
            Artist(
                id = "LOCAL_ARTIST_${artistName.lowercase().hashCode()}",
                providerId = PROVIDER_ID,
                name = artistName,
                albumCount = group.mapNotNull { it.albumId }.distinct().size,
                songCount = group.size,
                biography = null,
                imageUrl = null,
                coverArtUrl = first.coverArtUrl,
                isFavorite = false,
                syncState = SyncState.LOCAL_ONLY,
            )
        }
        Result.Success(artists.sortedBy { it.name.lowercase() })
    } catch (e: Exception) {
        Result.Error(e)
    }

    override suspend fun getAlbum(id: String): Result<Album> {
        return when (val result = getAlbums()) {
            is Result.Success -> {
                val album = result.data.find { it.id == id }
                if (album != null) Result.Success(album)
                else Result.Error(IllegalStateException("Album not found"))
            }
            is Result.Error -> Result.Error(result.exception)
            Result.Loading -> Result.Error(IllegalStateException("Unexpected loading state"))
        }
    }

    override suspend fun getArtist(id: String): Result<Artist> {
        return when (val result = getArtists()) {
            is Result.Success -> {
                val artist = result.data.find { it.id == id }
                if (artist != null) Result.Success(artist)
                else Result.Error(IllegalStateException("Artist not found"))
            }
            is Result.Error -> Result.Error(result.exception)
            Result.Loading -> Result.Error(IllegalStateException("Unexpected loading state"))
        }
    }

    override suspend fun getGenres(): Result<List<Genre>> = try {
        val genres = querySongs().mapNotNull { it.genre }.distinct()
        Result.Success(genres.sorted().map { Genre(name = it, songCount = 0, albumCount = 0) })
    } catch (e: Exception) {
        Result.Error(e)
    }

    override suspend fun search(query: String): Result<SearchResult> {
        val q = query.lowercase()
        return when (val result = getSongs()) {
            is Result.Success -> {
                val matches = result.data.filter {
                    it.title.lowercase().contains(q) ||
                        it.artist.lowercase().contains(q) ||
                        it.album.lowercase().contains(q)
                }
                Result.Success(SearchResult(songs = matches))
            }
            is Result.Error -> Result.Error(result.exception)
            Result.Loading -> Result.Error(IllegalStateException("Unexpected loading state"))
        }
    }

    override suspend fun getPlaylists(): Result<List<Playlist>> = Result.Success(emptyList())
    override suspend fun createPlaylist(name: String): Result<Playlist> =
        Result.Error(NotImplementedError("Local playlists arrive in Fase 5"))
    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>): Result<Unit> =
        Result.Error(NotImplementedError("Local playlists arrive in Fase 5"))
    override suspend fun toggleFavorite(id: String, type: FavoriteType): Result<Boolean> =
        Result.Error(NotImplementedError("Favorites for local files arrive in Fase 5"))

    /** Local playback = direct file path. */
    override suspend fun getStreamUrl(songId: String): Result<String> {
        val path = querySongs().find { it.id == songId }?.path
        return if (path != null) {
            Result.Success(path)
        } else {
            Result.Error(IllegalStateException("File not found"))
        }
    }

    private fun querySongs(): List<Song> {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.GENRE,
            MediaStore.Audio.Media.BITRATE,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED,
        )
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
            val genreCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.GENRE)
            val bitrateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.BITRATE)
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
                    genre = cursor.getString(genreCol),
                    bitrate = cursor.getInt(bitrateCol).takeIf { it > 0 },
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
