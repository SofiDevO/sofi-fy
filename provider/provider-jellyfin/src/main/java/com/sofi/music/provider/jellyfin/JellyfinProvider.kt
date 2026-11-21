package com.sofi.music.provider.jellyfin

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
import com.sofi.music.provider.jellyfin.dto.JellyfinItem

/**
 * MusicProvider backed by the Jellyfin REST API.
 */
class JellyfinProvider(
    private val client: JellyfinClient,
    private val providerId: String,
) : MusicProvider {

    override val type: ProviderType = ProviderType.JELLYFIN

    override suspend fun authenticate(credentials: ProviderCredentials): Result<Unit> {
        return try {
            val url = credentials.serverUrl.trimEnd('/')
            if (credentials.apiKey != null) {
                // API key as access token with the default user id fetched from /Users
                client.updateConnection(url, userId = credentials.username ?: "unknown", accessToken = credentials.apiKey)
                val ok = runCatching { client.getAlbums(limit = 1) }.isSuccess
                if (ok) Result.Success(Unit) else Result.Error(IllegalStateException("API key rejected"))
            } else {
                client.updateConnection(url, userId = "", accessToken = null)
                val response = client.authenticate(credentials.username.orEmpty(), credentials.password.orEmpty())
                client.updateConnection(url, response.User.Id, response.AccessToken)
                Result.Success(Unit)
            }
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun validateConnection(): Result<Boolean> {
        return try {
            Result.Success(client.hasAuth && runCatching { client.getAlbums(limit = 1) }.isSuccess)
        } catch (e: Exception) {
            Result.Error(e)
        }
    }

    override suspend fun getAlbums(): Result<List<Album>> {
        return runCatchingSafe { client.getAlbums().map { it.toAlbum(providerId, client) } }
    }

    override suspend fun getArtists(): Result<List<Artist>> {
        return runCatchingSafe { client.getArtistIndex().map { it.toArtist(providerId, client) } }
    }

    override suspend fun getSongs(): Result<List<Song>> {
        return runCatchingSafe { client.getSongs().map { it.toSong(providerId, client) } }
    }

    override suspend fun getAlbum(id: String): Result<Album> {
        return runCatchingSafe {
            val remote = remoteId(id)
            val album = client.getAlbum(remote) ?: error("Album not found")
            val songs = client.getItemsOfAlbum(remote).map { it.toSong(providerId, client) }
            album.toAlbum(providerId, client).copy(songs = songs)
        }
    }

    override suspend fun getArtist(id: String): Result<Artist> {
        return runCatchingSafe {
            val remote = remoteId(id)
            client.getArtist(remote)?.toArtist(providerId, client) ?: error("Artist not found")
        }
    }

    override suspend fun getGenres(): Result<List<Genre>> {
        return runCatchingSafe {
            client.getGenres().map {
                Genre(name = it.Name, songCount = it.UserData?.PlayCount ?: 0, albumCount = it.ChildCount ?: 0)
            }
        }
    }

    override suspend fun search(query: String): Result<SearchResult> {
        return runCatchingSafe {
            val items = client.search(query).items
            SearchResult(
                songs = items.filter { it.Type == "Audio" }.map { it.toSong(providerId, client) },
                albums = items.filter { it.Type == "MusicAlbum" }.map { it.toAlbum(providerId, client) },
                artists = items.filter { it.Type == "MusicArtist" }.map { it.toArtist(providerId, client) },
            )
        }
    }

    override suspend fun getPlaylists(): Result<List<Playlist>> {
        return runCatchingSafe {
            client.search("") // playlists need dedicated endpoint — v1 minimal
            emptyList<Playlist>()
        }
    }

    override suspend fun createPlaylist(name: String): Result<Playlist> {
        return Result.Error(NotImplementedError("Jellyfin playlist creation arrives in Fase 5"))
    }

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>): Result<Unit> {
        return Result.Error(NotImplementedError("Jellyfin playlist editing arrives in Fase 5"))
    }

    override suspend fun toggleFavorite(id: String, type: FavoriteType): Result<Boolean> {
        return runCatchingSafe {
            client.markFavorite(remoteId(id), favorite = true)
            true
        }
    }

    override suspend fun setRating(id: String, rating: Int): Result<Unit> {
        return runCatchingSafe {
            client.setRating(remoteId(id), rating)
            Unit
        }
    }

    override suspend fun getStreamUrl(songId: String): Result<String> {
        return runCatchingSafe { client.streamUrl(remoteId(songId)) }
    }

    // ---- Mappers ----

    private fun JellyfinItem.toSong(providerId: String, client: JellyfinClient) = Song(
        id = "JELLYFIN_$Id",
        providerId = providerId,
        title = Name,
        artist = Artist ?: Album ?: "",
        artistId = ArtistItems?.firstOrNull()?.let { "JELLYFIN_${it.Id}" },
        album = Album ?: "",
        albumId = AlbumId?.let { "JELLYFIN_$it" },
        trackNumber = IndexNumber,
        discNumber = ParentIndexNumber,
        duration = (RunTimeTicks ?: 0) / TICKS_PER_MILLI,
        year = ProductionYear,
        genre = Genres?.firstOrNull(),
        bitrate = Bitrate?.div(1000)?.takeIf { it > 0 },
        sampleRate = null,
        size = null,
        coverArtUrl = client.imageUrl(AlbumId ?: Id, AlbumPrimaryImageTag ?: imageTags?.get("Primary")),
        path = Path,
        isFavorite = UserData?.IsFavorite == true,
        playCount = UserData?.PlayCount ?: 0,
        rating = UserData?.Rating?.div(20)?.takeIf { it in 1..5 },
        lastPlayed = UserData?.LastPlayedDate?.let { parseDate(it) },
        dateAdded = parseDate(DateCreated),
        syncState = SyncState.SYNCED,
    )

    private fun JellyfinItem.toAlbum(providerId: String, client: JellyfinClient) = Album(
        id = "JELLYFIN_$Id",
        providerId = providerId,
        name = Name,
        artist = Artist ?: ArtistItems?.firstOrNull()?.Name ?: "",
        artistId = ArtistItems?.firstOrNull()?.let { "JELLYFIN_${it.Id}" },
        songCount = ChildCount ?: 0,
        duration = (RunTimeTicks ?: 0) / TICKS_PER_MILLI,
        year = ProductionYear,
        genre = Genres?.firstOrNull(),
        coverArtUrl = client.imageUrl(Id, imageTags?.get("Primary")),
        isFavorite = UserData?.IsFavorite == true,
        rating = UserData?.Rating?.div(20)?.takeIf { it in 1..5 },
        dateAdded = parseDate(DateCreated),
        syncState = SyncState.SYNCED,
    )

    private fun JellyfinItem.toArtist(providerId: String, client: JellyfinClient) = Artist(
        id = "JELLYFIN_$Id",
        providerId = providerId,
        name = Name,
        albumCount = ChildCount ?: 0,
        songCount = 0,
        biography = null,
        imageUrl = client.imageUrl(Id, imageTags?.get("Primary")),
        coverArtUrl = client.imageUrl(Id, imageTags?.get("Primary")),
        isFavorite = UserData?.IsFavorite == true,
        syncState = SyncState.SYNCED,
    )

    private fun parseDate(value: String?): java.time.Instant? = value?.let {
        runCatching { java.time.OffsetDateTime.parse(it).toInstant() }.getOrNull()
    }

    private fun remoteId(id: String): String = id.removePrefix("JELLYFIN_")

    private inline fun <T> runCatchingSafe(block: () -> T): Result<T> = try {
        Result.Success(block())
    } catch (e: Exception) {
        Result.Error(e)
    }

    companion object {
        private const val TICKS_PER_MILLI = 10_000L
    }
}
