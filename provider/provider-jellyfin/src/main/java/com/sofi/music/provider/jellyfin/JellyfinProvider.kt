package com.sofi.music.provider.jellyfin

import com.sofi.music.core.common.Result
import com.sofi.music.core.common.resultOf
import com.sofi.music.core.common.toInstantOrNull
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.AudioFormat
import com.sofi.music.core.model.Genre
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.SyncState
import com.sofi.music.provider.api.MusicProvider
import com.sofi.music.provider.api.ProviderCredentials
import com.sofi.music.provider.api.SearchResult
import com.sofi.music.provider.api.StarredBundle
import com.sofi.music.provider.jellyfin.dto.JellyfinItem

/**
 * MusicProvider backed by the Jellyfin REST API.
 * All operations funnel through [resultOf] for one uniform error shape.
 */
class JellyfinProvider(
    private val client: JellyfinClient,
    private val providerId: String,
) : MusicProvider {

    override val type: ProviderType = ProviderType.JELLYFIN

    override suspend fun authenticate(credentials: ProviderCredentials): Result<Unit> = resultOf {
        val url = credentials.serverUrl.trimEnd('/')
        if (credentials.apiKey != null) {
            client.updateConnection(url, credentials.username ?: "unknown", credentials.apiKey)
            // probe: one-item fetch validates the key
            client.getAlbums(limit = 1)
        } else {
            client.updateConnection(url, userId = "", accessToken = null)
            val response = client.authenticate(credentials.username.orEmpty(), credentials.password.orEmpty())
            client.updateConnection(url, response.User.Id, response.AccessToken)
        }
    }

    override suspend fun validateConnection(): Result<Boolean> =
        resultOf { client.hasAuth && runCatching { client.getAlbums(limit = 1) }.isSuccess }

    override suspend fun getAlbums(): Result<List<Album>> =
        resultOf { client.getAlbums().map { it.toAlbum(providerId, client) } }

    override suspend fun getArtists(): Result<List<Artist>> =
        resultOf { client.getArtistIndex().map { it.toArtist(providerId, client) } }

    override suspend fun getSongs(): Result<List<Song>> =
        resultOf { client.getSongs().map { it.toSong(providerId, client) } }

    override suspend fun getAlbum(id: String): Result<Album> = resultOf {
        val remote = remoteId(id)
        val album = client.getAlbum(remote) ?: error("Album not found")
        val songs = client.getItemsOfAlbum(remote).map { it.toSong(providerId, client) }
        album.toAlbum(providerId, client).copy(songs = songs)
    }

    override suspend fun getArtist(id: String): Result<Artist> = resultOf {
        client.getArtist(remoteId(id))?.toArtist(providerId, client) ?: error("Artist not found")
    }

    override suspend fun getGenres(): Result<List<Genre>> = resultOf {
        client.getGenres().map {
            Genre(name = it.Name, songCount = it.UserData?.PlayCount ?: 0, albumCount = it.ChildCount ?: 0)
        }
    }

    override suspend fun search(query: String): Result<SearchResult> = resultOf {
        val items = client.search(query).items
        SearchResult(
            songs = items.filter { it.Type == "Audio" }.map { it.toSong(providerId, client) },
            albums = items.filter { it.Type == "MusicAlbum" }.map { it.toAlbum(providerId, client) },
            artists = items.filter { it.Type == "MusicArtist" }.map { it.toArtist(providerId, client) },
        )
    }

    override suspend fun getPlaylists(): Result<List<Playlist>> = resultOf {
        // Jellyfin playlists arrive with full CRUD in Fase 5; empty list for now
        emptyList<Playlist>()
    }

    override suspend fun createPlaylist(name: String): Result<Playlist> =
        Result.Error(NotImplementedError("Jellyfin playlist creation arrives in Fase 5"))

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>): Result<Unit> =
        Result.Error(NotImplementedError("Jellyfin playlist editing arrives in Fase 5"))

    override suspend fun setFavorite(id: String, favorite: Boolean): Result<Unit> = resultOf {
        client.markFavorite(remoteId(id), favorite = favorite)
    }

    override suspend fun setRating(id: String, rating: Int): Result<Unit> = resultOf {
        client.setRating(remoteId(id), rating)
    }

    override suspend fun getStarred(): Result<StarredBundle> = resultOf {
        val items = client.getFavorites().items
        StarredBundle(
            songs = items.filter { it.Type == "Audio" }.map { it.toSong(providerId, client) },
            albums = items.filter { it.Type == "MusicAlbum" }.map { it.toAlbum(providerId, client) },
            artists = items.filter { it.Type == "MusicArtist" }.map { it.toArtist(providerId, client) },
        )
    }

    override suspend fun updatePlaylist(
        playlistId: String,
        name: String?,
        comment: String?,
        songIdsToAdd: List<String>,
        indexesToRemove: List<Int>,
    ): Result<Unit> = resultOf {
        val remoteId = remoteId(playlistId)
        if (name != null && comment == null && songIdsToAdd.isEmpty() && indexesToRemove.isEmpty()) {
            client.renamePlaylist(remoteId, name)
        } else {
            if (songIdsToAdd.isNotEmpty()) client.addToPlaylist(remoteId, songIdsToAdd.map { remoteId(it) })
            if (indexesToRemove.isNotEmpty()) client.removeFromPlaylist(remoteId, indexesToRemove)
            if (name != null) client.renamePlaylist(remoteId, name)
        }
    }

    override suspend fun deletePlaylist(playlistId: String): Result<Unit> = resultOf {
        client.deletePlaylist(remoteId(playlistId))
    }

    override suspend fun getStreamUrl(songId: String): Result<String> =
        resultOf { client.streamUrl(remoteId(songId)) }

    override suspend fun getDownloadUrl(songId: String, format: AudioFormat): Result<String> = resultOf {
        when (format) {
            AudioFormat.OPUS -> client.downloadUrl(remoteId(songId), container = "ogg", bitrateKbps = 128)
            AudioFormat.MP3 -> client.downloadUrl(remoteId(songId), container = "mp3", bitrateKbps = 192)
        }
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
        lastPlayed = UserData?.LastPlayedDate.toInstantOrNull(),
        dateAdded = DateCreated.toInstantOrNull(),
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
        dateAdded = DateCreated.toInstantOrNull(),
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

    private fun remoteId(id: String): String = id.removePrefix("JELLYFIN_")

    companion object {
        private const val TICKS_PER_MILLI = 10_000L
    }
}
