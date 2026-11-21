package com.sofi.music.provider.navidrome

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
import com.sofi.music.provider.navidrome.dto.SubsonicAlbum
import com.sofi.music.provider.navidrome.dto.SubsonicArtist
import com.sofi.music.provider.navidrome.dto.SubsonicPlaylist
import com.sofi.music.provider.navidrome.dto.SubsonicSong

class NavidromeProvider(
    private val client: NavidromeClient,
    private val providerId: String,
) : MusicProvider {

    override val type: ProviderType = ProviderType.NAVIDROME

    override suspend fun authenticate(credentials: ProviderCredentials): Result<Unit> {
        return try {
            client.updateCredentials(
                baseUrl = credentials.serverUrl,
                username = credentials.username.orEmpty(),
                password = credentials.password.orEmpty(),
                apiKey = credentials.apiKey,
            )
            val ok = client.ping()
            if (ok) {
                Result.Success(Unit)
            } else {
                Result.Error(IllegalStateException("Authentication failed"))
            }
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun validateConnection(): Result<Boolean> {
        return try {
            Result.Success(client.ping())
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun getAlbums(): Result<List<Album>> {
        return try {
            val albums = client.getAlbumList().map { it.toDomain(providerId) }
            Result.Success(albums)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun getArtists(): Result<List<Artist>> {
        return try {
            val artists = client.getArtists().map { it.toDomain(providerId) }
            Result.Success(artists)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun getSongs(): Result<List<Song>> {
        return try {
            // Subsonic doesn't have a "get all songs" endpoint;
            // fetch via album list and flatten. This is Fase 1 baseline.
            val albums = client.getAlbumList(size = 500)
            val songs = albums.flatMap { album ->
                client.getSongsByAlbum(album.id).map { it.toDomain(providerId) }
            }
            Result.Success(songs)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun getAlbum(id: String): Result<Album> {
        return try {
            val album = client.getAlbum(remoteId(id))
                ?: return Result.Error(IllegalStateException("Album not found"))
            Result.Success(album.toDomain(providerId))
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun search(query: String): Result<SearchResult> {
        return try {
            val (songs, albums, artists) = client.search(query)
            Result.Success(
                SearchResult(
                    songs = songs.map { it.toDomain(providerId) },
                    albums = albums.map { it.toDomain(providerId) },
                    artists = artists.map { it.toDomain(providerId) },
                ),
            )
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun getPlaylists(): Result<List<Playlist>> {
        return try {
            val playlists = client.getPlaylists().map { it.toDomain(providerId) }
            Result.Success(playlists)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun createPlaylist(name: String): Result<Playlist> {
        return try {
            val playlist = client.createPlaylist(name)
                ?: return Result.Error(IllegalStateException("Failed to create playlist"))
            Result.Success(playlist.toDomain(providerId))
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>): Result<Unit> {
        return try {
            val remoteSongIds = songIds.map { remoteId(it) }
            val ok = client.updatePlaylist(
                playlistId = remoteId(playlistId),
                songIdsToAdd = remoteSongIds,
            )
            if (ok) {
                Result.Success(Unit)
            } else {
                Result.Error(IllegalStateException("Failed to add to playlist"))
            }
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun toggleFavorite(id: String, type: FavoriteType): Result<Boolean> {
        return try {
            val remoteId = remoteId(id)
            val ok = when (type) {
                FavoriteType.SONG, FavoriteType.ALBUM, FavoriteType.ARTIST -> client.star(remoteId)
            }
            Result.Success(ok)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun getStreamUrl(songId: String): Result<String> {
        return try {
            Result.Success(client.streamUrl(remoteId(songId)))
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun getGenres(): Result<List<Genre>> {
        return try {
            val genres = client.getGenres().map { Genre(name = it, songCount = 0, albumCount = 0) }
            Result.Success(genres)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun getArtist(id: String): Result<Artist> {
        return try {
            val artist = client.getArtist(remoteId(id))
                ?: return Result.Error(IllegalStateException("Artist not found"))
            Result.Success(artist.toDomain(providerId))
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    private fun parseSubsonicDate(value: String): java.time.Instant? = try {
        java.time.OffsetDateTime.parse(value).toInstant()
    } catch (e: Exception) {
        null
    }

    // --- Mappers ---

    private fun SubsonicSong.toDomain(providerId: String) = Song(
        id = "NAVIDROME_$id",
        providerId = providerId,
        title = title,
        artist = artist,
        artistId = artistId?.let { "NAVIDROME_$it" },
        album = album,
        albumId = albumId?.let { "NAVIDROME_$it" },
        trackNumber = track,
        discNumber = discNumber,
        duration = duration * 1000L,
        year = year,
        genre = genre,
        bitrate = bitrate,
        sampleRate = sampleRate,
        size = size,
        coverArtUrl = coverArt?.let { client.coverArtUrl(it) },
        path = path,
        isFavorite = starred != null,
        playCount = playCount,
        rating = null,
        lastPlayed = null,
        dateAdded = created?.let { parseSubsonicDate(it) },
        syncState = SyncState.SYNCED,
    )

    private fun SubsonicAlbum.toDomain(providerId: String) = Album(
        id = "NAVIDROME_$id",
        providerId = providerId,
        name = name,
        artist = artist,
        artistId = artistId?.let { "NAVIDROME_$it" },
        songCount = songCount,
        duration = duration * 1000L,
        year = year,
        genre = genre,
        coverArtUrl = coverArt?.let { client.coverArtUrl(it) },
        songs = song.map { it.toDomain(providerId) },
        isFavorite = starred != null,
        rating = null,
        dateAdded = created?.let { parseSubsonicDate(it) },
        syncState = SyncState.SYNCED,
    )

    private fun SubsonicArtist.toDomain(providerId: String) = Artist(
        id = "NAVIDROME_$id",
        providerId = providerId,
        name = name,
        albumCount = albumCount,
        songCount = 0,
        biography = null,
        imageUrl = artistImageUrl?.let { client.avatarUrl(it) },
        coverArtUrl = coverArt?.let { client.coverArtUrl(it) },
        isFavorite = false,
        syncState = SyncState.SYNCED,
    )

    private fun SubsonicPlaylist.toDomain(providerId: String) = Playlist(
        id = "NAVIDROME_$id",
        providerId = providerId,
        name = name,
        description = comment,
        songCount = songCount,
        duration = duration * 1000L,
        coverArtUrl = coverArt?.let { client.coverArtUrl(it) },
        songs = entry.map { it.toDomain(providerId) },
        isLocalOnly = false,
        syncState = SyncState.SYNCED,
    )

    private fun remoteId(id: String): String = id.removePrefix("NAVIDROME_")
}
