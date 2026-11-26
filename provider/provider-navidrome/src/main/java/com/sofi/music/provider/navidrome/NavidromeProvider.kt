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
import com.sofi.music.provider.api.Bookmark
import com.sofi.music.provider.api.MusicProvider
import com.sofi.music.provider.api.OpenSubsonicExtension
import com.sofi.music.provider.api.PlayQueueSnapshot
import com.sofi.music.provider.api.ProviderCredentials
import com.sofi.music.provider.api.RadioSeed
import com.sofi.music.provider.api.SearchResult
import com.sofi.music.provider.api.ServerCapabilities
import com.sofi.music.provider.navidrome.dto.SubsonicAlbum
import com.sofi.music.provider.navidrome.dto.SubsonicArtist
import com.sofi.music.provider.navidrome.dto.SubsonicArtistInfo2
import com.sofi.music.provider.navidrome.dto.SubsonicGenre
import com.sofi.music.provider.navidrome.dto.SubsonicPlaylist
import com.sofi.music.provider.navidrome.dto.SubsonicResponse
import com.sofi.music.provider.navidrome.dto.SubsonicResponseBody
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
        // P1-19: one extra cheap call at login; failures leave an empty set
        // and every optional endpoint falls back to its safe variant.
        client.loadCapabilities()
    }

    override suspend fun capabilities(): ServerCapabilities =
        ServerCapabilities(client.supportedExtensions())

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

    override suspend fun getGenres(): Result<List<Genre>> = Result.Success(emptyList())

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

    override suspend fun setFavorite(id: String, favorite: Boolean, kind: MusicProvider.FavoriteKind): Result<Unit> = resultOf {
        val ok = if (favorite) client.star(remoteId(id), kind) else client.unstar(remoteId(id), kind)
        if (!ok) error("Server rejected favorite change")
    }

    // ---- P1-16: continuity (public API speaks composite ids) ----

    override suspend fun savePlayQueue(snapshot: PlayQueueSnapshot): Result<Unit> = resultOf {
        client.savePlayQueue(
            snapshot.copy(
                songIds = snapshot.songIds.map(::remoteId),
                currentSongId = snapshot.currentSongId?.let(::remoteId),
            ),
        )
    }

    override suspend fun getPlayQueue(): Result<PlayQueueSnapshot?> = resultOf {
        client.getPlayQueue()?.let { snapshot ->
            snapshot.copy(
                songIds = snapshot.songIds.map(::compositeId),
                currentSongId = snapshot.currentSongId?.let(::compositeId),
            )
        }
    }

    override suspend fun saveBookmark(songId: String, positionMs: Long): Result<Unit> = resultOf {
        client.createBookmark(remoteId(songId), positionMs)
    }

    override suspend fun getBookmarks(): Result<List<Bookmark>> = resultOf {
        client.getBookmarks().map { it.copy(songId = compositeId(it.songId)) }
    }

    override suspend fun deleteBookmark(songId: String): Result<Unit> = resultOf {
        client.deleteBookmark(remoteId(songId))
    }

    // ---- P1-18: server-driven lists ----

    override suspend fun getAlbumsSorted(
        sort: MusicProvider.AlbumSort,
        limit: Int,
        genre: String?,
        year: Int?,
    ): Result<List<Album>> = resultOf {
        val type = when (sort) {
            MusicProvider.AlbumSort.NEWEST -> "newest"
            MusicProvider.AlbumSort.RECENT -> "recent"
            MusicProvider.AlbumSort.FREQUENT -> "frequent"
            MusicProvider.AlbumSort.HIGHEST -> "highest"
            MusicProvider.AlbumSort.RANDOM -> "random"
        }
        // `byGenre`/`byYear` override the sort when a filter is given; some
        // servers only accept them together with a matching sort, so prefer
        // the explicit filter types and fall back to the plain sort.
        val albums = when {
            genre != null -> runCatching {
                client.getAlbumList("byGenre", limit, genre = genre)
            }.getOrNull().orEmpty().ifEmpty {
                client.getAlbumList(type, limit, genre = genre)
            }
            year != null -> runCatching {
                client.getAlbumList("byYear", limit, fromYear = year, toYear = year)
            }.getOrNull().orEmpty().ifEmpty {
                client.getAlbumList(type, limit)
            }
            else -> client.getAlbumList(type, limit)
        }
        albums.map { it.toDomain(providerId) }
    }

    override suspend fun getTopSongsOfArtist(artistId: String, limit: Int): Result<List<Song>> =
        resultOf {
            val remoteArtistId = remoteId(artistId)
            // P1-19: prefer the ID variant when advertised; same-name artists
            // would otherwise return another artist's "Populares".
            val songs = if (client.supports(OpenSubsonicExtension.TOP_SONGS_BY_ARTIST_ID)) {
                runCatching { client.getTopSongsById(remoteArtistId, limit) }
                    .getOrNull().orEmpty().ifEmpty {
                        val name = client.getArtist(remoteArtistId)?.name
                            ?: error("Artist not found on server")
                        client.getTopSongs(name, limit)
                    }
            } else {
                val name = client.getArtist(remoteArtistId)?.name
                    ?: error("Artist not found on server")
                client.getTopSongs(name, limit)
            }
            songs.map { it.toDomain(providerId) }
        }

    override suspend fun getSongsByGenre(genreName: String, limit: Int): Result<List<Song>> =
        resultOf {
            client.getSongsByGenre(genreName, limit).map { it.toDomain(providerId) }
        }

    /**
     * P1-17: song → similar (Last.fm); artist → top songs by name; album/genre →
     * random scoped. Anything missing/empty falls through to `getRandomSongs`,
     * which works without Last.fm. Total failure → empty (repo uses local mix).
     */
    override suspend fun getRadio(seed: RadioSeed, limit: Int): Result<List<Song>> = resultOf {
        val songs: List<SubsonicSong> = when (seed) {
            is RadioSeed.Song -> runCatching {
                client.getSimilarSongs2(remoteId(seed.songId), limit)
            }.getOrNull().orEmpty().ifEmpty {
                runCatching { client.getRandomSongs(limit) }.getOrDefault(emptyList())
            }
            is RadioSeed.Artist -> {
                val artist = client.getArtist(remoteId(seed.artistId))
                val byName = seed.name.ifBlank { artist?.name.orEmpty() }
                runCatching { client.getTopSongs(byName, limit) }.getOrNull().orEmpty().ifEmpty {
                    runCatching { client.getRandomSongs(limit) }.getOrDefault(emptyList())
                }
            }
            is RadioSeed.Album -> {
                val album = runCatching { client.getAlbum(remoteId(seed.albumId)) }.getOrNull()
                val genre = album?.genre
                runCatching { client.getRandomSongs(limit, genre = genre) }
                    .getOrNull().orEmpty().ifEmpty {
                        runCatching { client.getRandomSongs(limit) }.getOrDefault(emptyList())
                    }
            }
            is RadioSeed.Genre -> runCatching {
                client.getRandomSongs(limit, genre = seed.name)
            }.getOrNull().orEmpty().ifEmpty {
                runCatching { client.getRandomSongs(limit) }.getOrDefault(emptyList())
            }
        }
        songs.map { it.toDomain(providerId) }
    }

    override suspend fun setRating(id: String, rating: Int): Result<Unit> = resultOf {
        if (!client.setRating(remoteId(id), rating)) {
            error("Server rejected rating change")
        }
    }

    override suspend fun scrobble(songId: String): Result<Unit> = resultOf {
        client.scrobble(remoteId(songId))
    }

    override suspend fun getStreamUrl(songId: String): Result<String> =
        resultOf { client.streamUrl(remoteId(songId)) }

    /** P1-19: `timeOffset` only when the server advertises transcodeOffset. */
    override suspend fun getStreamUrlAt(songId: String, positionMs: Long): Result<String> =
        resultOf { client.streamUrl(remoteId(songId), positionMs) }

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
        // v1.1.3: only servers advertising `songLyrics` speak getLyricsBySongId;
        // anything else falls back to classic artist/title (repository level).
        if (!client.supports(OpenSubsonicExtension.SONG_LYRICS)) {
            error("songLyrics not supported")
        }
        parseStructuredLyrics(
            client.getLyricsBySongId(remoteId(songId)).subsonicResponse,
            songId,
        )
    }

    /**
     * v1.1.3 — classic `getLyrics?artist=&title=` for servers without the
     * `songLyrics` extension. Always unstructured text (no timings).
     */
    override suspend fun getLyricsByArtistTitle(artist: String, title: String): Result<Lyrics> =
        resultOf {
            val response = client.getLyricsClassic(artist, title).subsonicResponse
            // A server may answer either shape; structured wins when present.
            response.lyricsList?.let {
                runCatching { parseStructuredLyrics(response, "$artist - $title") }.getOrNull()
            }?.let { return@resultOf it }
            val text = response.lyrics?.value?.trim().orEmpty()
            if (text.isBlank()) error("Lyrics not found")
            Lyrics(
                songId = "$artist - $title",
                text = text,
                syncedLines = null,
                source = LyricsSource.SERVER,
            )
        }

    /** Shared structured-lyrics parser (getLyricsBySongId + classic fallback). */
    private fun parseStructuredLyrics(response: SubsonicResponseBody, songId: String): Lyrics {
        val entries = response.lyricsList?.structuredLyrics.orEmpty()
            .filter { it.line.isNotEmpty() }
        val target = entries.firstOrNull { it.synced == true } ?: entries.firstOrNull()
        if (target == null) {
            error("Lyrics not found")
        }
        val synced = target.synced == true
        val lines = target.line.orEmpty()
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
        return Lyrics(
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
        isFavorite = starred != null,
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

    private fun compositeId(id: String): String =
        if (id.startsWith("NAVIDROME_")) id else "NAVIDROME_$id"

    /**
     * Favorite IDs per type, as reported by the server via `getStarred2`.
     * Default `null` = provider doesn't expose favorites (e.g. LocalProvider).
     * Used by [syncProvider] to restore favorites after reinstall.
     * Return type must be [MusicProvider.FavoriteIds?] to match the interface.
     */
    override suspend fun getFavoriteIds(): Result<MusicProvider.FavoriteIds?> = resultOf {
        @Suppress("UNCHECKED_CAST")
        val starred2: com.sofi.music.provider.navidrome.dto.SubsonicStarred2? = client.getStarred2()
        if (starred2 == null) {
            null
        } else {
            @Suppress("UNCHECKED_CAST")
            MusicProvider.FavoriteIds(
                songs = starred2.song.map { it.id }.toSet().toList() as Set<String>,
                albums = starred2.album.map { it.id }.toSet().toList() as Set<String>,
                artists = starred2.artist.map { it.id }.toSet().toList() as Set<String>,
            )
        }
    }
}