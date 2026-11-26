package com.sofi.music.provider.navidrome

import com.sofi.music.core.common.Result
import com.sofi.music.core.common.resultOf
import com.sofi.music.core.common.toInstantOrNull
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.AudioFormat
import com.sofi.music.core.model.Genre
import com.sofi.music.core.model.Lyrics
import com.sofi.music.core.model.LyricLine
import com.sofi.music.core.model.LyricsSource
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.SyncState
import com.sofi.music.provider.api.MusicProvider
import com.sofi.music.provider.api.ProviderCredentials
import com.sofi.music.provider.api.SearchResult
import com.sofi.music.provider.navidrome.dto.SubsonicAlbum
import com.sofi.music.provider.navidrome.dto.SubsonicArtist
import com.sofi.music.provider.navidrome.dto.SubsonicPlaylist
import com.sofi.music.provider.navidrome.dto.SubsonicSong

/**
 * MusicProvider backed by the Subsonic API (Navidrome).
 * Every operation funnels through [resultOf] — one error shape, no per-method
 * try/catch boilerplate.
 */
class NavidromeProvider(
    private val client: NavidromeClient,
    private val providerId: String,
) : MusicProvider {

    override val type: ProviderType = ProviderType.NAVIDROME

    override suspend fun authenticate(credentials: ProviderCredentials): Result<Unit> = resultOf {
        client.updateCredentials(
            baseUrl = credentials.serverUrl,
            username = credentials.username.orEmpty(),
            password = credentials.password.orEmpty(),
            apiKey = credentials.apiKey,
        )
        if (!client.ping()) error("Authentication failed")
    }

    override suspend fun validateConnection(): Result<Boolean> = resultOf { client.ping() }

    override suspend fun getAlbums(): Result<List<Album>> =
        resultOf { client.getAlbumList().map { it.toDomain(providerId) } }

    override suspend fun getArtists(): Result<List<Artist>> =
        resultOf { client.getArtists().map { it.toDomain(providerId) } }

    /**
     * Subsonic has no "all songs" endpoint: fetch via album list and flatten.
     * getAlbumList(size=500) covers typical libraries; deep pagination is a
     * post-v1 improvement (documented limitation, not a silent gap).
     */
    override suspend fun getSongs(): Result<List<Song>> = resultOf {
        client.getAlbumList(size = 500)
            .flatMap { client.getSongsByAlbum(it.id) }
            .map { it.toDomain(providerId) }
    }

    override suspend fun getAlbum(id: String): Result<Album> = resultOf {
        client.getAlbum(remoteId(id))?.toDomain(providerId) ?: error("Album not found")
    }

    /** P0-28: album notes via getAlbumInfo2 (OpenSubsonic). */
    override suspend fun getAlbumDescription(albumId: String): Result<String?> =
        resultOf { client.getAlbumInfo(remoteId(albumId)) }

    /** P0-57: similar artists via OpenSubsonic getArtistInfo2. */
    override suspend fun getSimilarArtists(artistId: String): Result<List<Artist>> =
        resultOf {
            client.getArtistInfo2(remoteId(artistId))
                ?.similarArtist.orEmpty()
                .map { it.toDomain(providerId) }
        }

    override suspend fun getArtist(id: String): Result<Artist> = resultOf {
        val artist = client.getArtist(remoteId(id))?.toDomain(providerId) ?: error("Artist not found")
        // V1.1-1: biography comes from getArtistInfo2 (same call as similars).
        val bio = client.getArtistInfo2(remoteId(id))?.biography?.takeIf { it.isNotBlank() }
        if (bio != null) artist.copy(biography = bio) else artist
    }

    override suspend fun search(query: String): Result<SearchResult> = resultOf {
        val (songs, albums, artists) = client.search(query)
        SearchResult(
            songs = songs.map { it.toDomain(providerId) },
            albums = albums.map { it.toDomain(providerId) },
            artists = artists.map { it.toDomain(providerId) },
        )
    }

    override suspend fun getGenres(): Result<List<Genre>> =
        resultOf { client.getGenres().map { Genre(name = it, songCount = 0, albumCount = 0) } }

    override suspend fun getPlaylists(): Result<List<Playlist>> =
        resultOf { client.getPlaylists().map { it.toDomain(providerId) } }

    override suspend fun createPlaylist(name: String): Result<Playlist> = resultOf {
        client.createPlaylist(name)?.toDomain(providerId) ?: error("Failed to create playlist")
    }

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>): Result<Unit> = resultOf {
        val ok = client.updatePlaylist(
            playlistId = remoteId(playlistId),
            songIdsToAdd = songIds.map { remoteId(it) },
        )
        if (!ok) error("Failed to add to playlist")
    }

    /** Subsonic getPlaylists has no entries; the detail endpoint does. */
    override suspend fun getPlaylistSongs(playlistId: String): Result<List<Song>> = resultOf {
        client.getPlaylist(remoteId(playlistId))?.entry.orEmpty().map { it.toDomain(providerId) }
    }

    override suspend fun setFavorite(id: String, favorite: Boolean): Result<Unit> = resultOf {
        val ok = if (favorite) client.star(remoteId(id)) else client.unstar(remoteId(id))
        if (!ok) error("Server rejected favorite change")
    }

    override suspend fun setRating(id: String, rating: Int): Result<Unit> = resultOf {
        // OpenSubsonic setRating; 0 clears the rating. Not every server
        // implements it — the failure is surfaced, local value stands (UC-11).
        if (!client.setRating(remoteId(id), rating)) {
            error("Server rejected rating change")
        }
    }

    override suspend fun scrobble(songId: String): Result<Unit> = resultOf {
        client.scrobble(remoteId(songId))
    }

    override suspend fun getStreamUrl(songId: String): Result<String> =
        resultOf { client.streamUrl(remoteId(songId)) }

    /**
     * Opus → /rest/stream?format=opus, MP3 → format=mp3&maxBitRate=192
     * (Navidrome transcodes via ffmpeg).
     */
    override suspend fun getDownloadUrl(songId: String, format: AudioFormat): Result<String> = resultOf {
        when (format) {
            AudioFormat.OPUS -> client.downloadUrl(remoteId(songId), "opus", null)
            AudioFormat.MP3 -> client.downloadUrl(remoteId(songId), "mp3", 192)
        }
    }

    override suspend fun getLyrics(songId: String): Result<Lyrics> = resultOf {
        val response = client.getLyricsBySongId(id = remoteId(songId))
        val entries = response.subsonicResponse.lyricsList?.structuredLyrics.orEmpty()
            .filter { it.line.isNotEmpty() }
        val target = entries.firstOrNull { it.synced == true } ?: entries.firstOrNull()
        if (target == null) {
            error("Lyrics not found")
        }
        val synced = target.synced == true
        val lines = target.line
            .orEmpty()
            .mapNotNull { line ->
                line.value?.takeIf { it.isNotBlank() }?.let { text ->
                    LyricLine(timestamp = (line.start ?: 0L).toLong(), text = text)
                }
            }
        val text = target.line.orEmpty()
            .mapNotNull { it.value }
            .orEmpty()
            .filter { !it.isNullOrBlank() }
            .joinToString("\n")
        Lyrics(
            songId = remoteId(songId),
            text = text,
            syncedLines = if (synced) lines else null,
            source = LyricsSource.SERVER,
        )
    }

    override suspend fun updatePlaylist(
        playlistId: String,
        name: String?,
        comment: String?,
        songIdsToAdd: List<String>,
        indexesToRemove: List<Int>,
    ): Result<Unit> = resultOf {
        val ok = client.updatePlaylist(
            playlistId = remoteId(playlistId),
            name = name,
            comment = comment,
            songIdsToAdd = songIdsToAdd.map { remoteId(it) },
            songIndexesToRemove = indexesToRemove,
        )
        if (!ok) error("Server rejected playlist update")
    }

    override suspend fun deletePlaylist(playlistId: String): Result<Unit> = resultOf {
        if (!client.deletePlaylist(remoteId(playlistId))) {
            error("Server rejected playlist deletion")
        }
    }

    // ---- Mappers ----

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
        rating = userRating?.takeIf { it in 1..5 },
        lastPlayed = null,
        dateAdded = created.toInstantOrNull(),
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
        rating = userRating?.takeIf { it in 1..5 },
        dateAdded = created.toInstantOrNull(),
        syncState = SyncState.SYNCED,
    )

    private fun SubsonicArtist.toDomain(providerId: String) = Artist(
        id = "NAVIDROME_$id",
        providerId = providerId,
        name = name,
        albumCount = albumCount,
        songCount = 0,
        biography = null,
        imageUrl = artistImageUrl,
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
