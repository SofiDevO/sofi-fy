package com.sofi.music.provider.navidrome

import com.sofi.music.core.common.Result
import com.sofi.music.core.common.resultOf
import com.sofi.music.core.common.toInstantOrNull
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.AudioFormat
import com.sofi.music.core.model.Lyrics
import com.sofi.music.core.model.LyricLine
import com.sofi.music.core.model.LyricsSource
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.ProviderIds
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.StreamQuality
import com.sofi.music.core.model.SyncState
import com.sofi.music.provider.api.AudioMetadata
import com.sofi.music.provider.api.Bookmark
import com.sofi.music.provider.api.MusicFolder
import com.sofi.music.provider.api.MusicProvider
import com.sofi.music.provider.api.OpenSubsonicExtension
import com.sofi.music.provider.api.PlayQueueSnapshot
import com.sofi.music.provider.api.ProviderCredentials
import com.sofi.music.provider.api.RadioSeed
import com.sofi.music.provider.api.ScanStatus
import com.sofi.music.provider.api.SearchResult
import com.sofi.music.provider.api.ServerCapabilities
import com.sofi.music.provider.api.ServerInfo
import com.sofi.music.provider.api.ShareInfo
import com.sofi.music.provider.navidrome.dto.SubsonicAlbum
import com.sofi.music.provider.navidrome.dto.SubsonicArtist
import com.sofi.music.provider.navidrome.dto.SubsonicArtistInfo2
import com.sofi.music.provider.navidrome.dto.SubsonicPlaylist
import com.sofi.music.provider.navidrome.dto.SubsonicResponse
import com.sofi.music.provider.navidrome.dto.SubsonicScanStatus
import com.sofi.music.provider.navidrome.dto.SubsonicShare
import com.sofi.music.provider.navidrome.dto.SubsonicResponseBody
import com.sofi.music.provider.navidrome.dto.SubsonicSong
import kotlinx.serialization.json.JsonPrimitive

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
        // One extra cheap call at login; failures leave an empty set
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

    override suspend fun getSong(songId: String): Result<Song?> = resultOf {
        client.getSong(remoteId(songId))?.toDomain(providerId)
    }

    override suspend fun getAlbum(id: String): Result<Album> = resultOf {
        client.getAlbum(remoteId(id))?.toDomain(providerId) ?: error("Album not found")
    }

    /** Album notes via getAlbumInfo2 (OpenSubsonic). */
    override suspend fun getAlbumDescription(albumId: String): Result<String?> =
        resultOf { client.getAlbumInfo(remoteId(albumId)) }

    /** Similar artists via OpenSubsonic getArtistInfo2. */
    override suspend fun getSimilarArtists(artistId: String): Result<List<Artist>> =
        resultOf {
            client.getArtistInfo2(remoteId(artistId))
                ?.similarArtist.orEmpty()
                .map { it.toDomain(providerId) }
        }

    // ---- administration (Subsonic core endpoints) ----

    override suspend fun getServerInfo(): Result<ServerInfo> = resultOf {
        // `getUser` is not implemented on every Subsonic server (Navidrome's
        // demo answers 404); the configured username is reliable everywhere.
        val user = client.currentUsername().takeIf { it.isNotBlank() }
        ServerInfo(
            name = "Navidrome",
            version = client.serverVersion(),
            type = ProviderType.NAVIDROME,
            serverUrl = client.serverUrl(),
            userName = user,
            avatarUrl = user?.let(client::avatarUrl),
        )
    }

    override suspend fun getScanStatus(): Result<ScanStatus> = resultOf {
        client.scanStatus()?.toDomain() ?: error("Scan status unavailable")
    }

    override suspend fun startScan(): Result<ScanStatus> = resultOf {
        client.startScan()?.toDomain()
            ?: client.scanStatus()?.toDomain()
            ?: error("Scan status unavailable")
    }

    override suspend fun getMusicFolders(): Result<List<MusicFolder>> = resultOf {
        client.musicFolders().map { MusicFolder(id = it.id, name = it.name ?: it.id) }
    }

    override suspend fun getSongsInFolder(folderId: String): Result<List<Song>> = resultOf {
        client.getAlbumList(size = 500, musicFolderId = folderId)
            .flatMap { client.getSongsByAlbum(it.id) }
            .map { it.toDomain(providerId) }
    }

    override suspend fun getAlbumsInFolder(folderId: String): Result<List<Album>> = resultOf {
        client.getAlbumList(size = 500, musicFolderId = folderId)
            .map { it.toDomain(providerId) }
    }

    override suspend fun getShares(): Result<List<ShareInfo>> = resultOf {
        client.shares().map { it.toDomain() }
    }

    override suspend fun createShare(
        songIds: List<String>,
        description: String?,
        expiresAtMillis: Long?,
    ): Result<ShareInfo> = resultOf {
        client.createShare(songIds.map(::remoteId), description, expiresAtMillis)
            ?.toDomain()
            ?: error("Server did not return the share")
    }

    override suspend fun deleteShare(shareId: String): Result<Unit> = resultOf {
        client.deleteShare(shareId)
    }

    override suspend fun getArtist(id: String): Result<Artist> = resultOf {
        val artist = client.getArtist(remoteId(id))?.toDomain(providerId) ?: error("Artist not found")
        // Biography comes from getArtistInfo2 (same call as similars).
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

    override suspend fun getPlaylists(): Result<List<Playlist>> =
        resultOf {
            val me = client.currentUsername()
            client.getPlaylists()
                // Subsonic returns every playlist visible to the user: their
                // own plus other users' public/shared ones. Keep only ours so
                // the library never mixes accounts. Servers that don't send
                // `owner` (or sessions without a username) can't be filtered.
                .filter { playlist ->
                    val owner = playlist.owner
                    owner.isNullOrBlank() || me.isBlank() ||
                        owner.equals(me, ignoreCase = true)
                }
                .map { it.toDomain(providerId) }
        }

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

    // ---- continuity (public API speaks composite ids) ----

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
                songIds = snapshot.songIds.map { ProviderIds.of(ProviderType.NAVIDROME, it) },
                currentSongId = snapshot.currentSongId?.let {
                    ProviderIds.of(ProviderType.NAVIDROME, it)
                },
            )
        }
    }

    override suspend fun saveBookmark(songId: String, positionMs: Long): Result<Unit> = resultOf {
        client.createBookmark(remoteId(songId), positionMs)
    }

    override suspend fun getBookmarks(): Result<List<Bookmark>> = resultOf {
        client.getBookmarks().map {
            it.copy(songId = ProviderIds.of(ProviderType.NAVIDROME, it.songId))
        }
    }

    override suspend fun deleteBookmark(songId: String): Result<Unit> = resultOf {
        client.deleteBookmark(remoteId(songId))
    }

    // ---- server-driven lists ----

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
            // Prefer the ID variant when advertised; same-name artists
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
     * Song → similar (Last.fm); artist → top songs by name; album/genre →
     * random scoped. Anything missing/empty falls through to `getRandomSongs`,
     * which works without Last.fm. Total failure → empty (repo uses local mix).
     */
    override suspend fun getRadio(seed: RadioSeed, limit: Int): Result<List<Song>> = resultOf {
        val songs: List<SubsonicSong> = when (seed) {
            is RadioSeed.Song -> {
                // OpenSubsonic sonicSimilarity (AudioMuse-AI) wins when present;
                // classic similar songs and mood/BPM-weighted random follow.
                val sonic = runCatching {
                    if (client.supports(OpenSubsonicExtension.SONIC_SIMILARITY)) {
                        client.getSonicSimilarTracks(remoteId(seed.songId), limit)
                    } else {
                        emptyList()
                    }
                }.getOrNull().orEmpty()
                sonic.ifEmpty {
                    runCatching { client.getSimilarSongs2(remoteId(seed.songId), limit) }
                        .getOrNull().orEmpty()
                }.ifEmpty {
                    moodBpmWeightedRandom(remoteId(seed.songId), limit)
                }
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

    /** OpenSubsonic sonic similarity for radio/UI (capability-gated). */
    override suspend fun getSonicSimilarTracks(songId: String, limit: Int): Result<List<Song>> =
        resultOf {
            client.getSonicSimilarTracks(remoteId(songId), limit).map { it.toDomain(providerId) }
        }

    override suspend fun findSonicPath(
        startSongId: String,
        endSongId: String,
        count: Int,
    ): Result<List<Song>> = resultOf {
        client.findSonicPath(remoteId(startSongId), remoteId(endSongId), count)
            .map { it.toDomain(providerId) }
    }

    /**
     * Random pool re-ranked by the seed's moods and BPM proximity. Candidates
     * with no metadata keep their random order so servers without analysis
     * still yield a valid mix.
     */
    private suspend fun moodBpmWeightedRandom(songId: String, limit: Int): List<SubsonicSong> {
        val seed = runCatching { client.getSong(songId) }.getOrNull()
        val seedMoods = seed?.moodNames().orEmpty().map { it.lowercase() }.toSet()
        val seedBpm = seed?.bpm?.takeIf { it > 0 }
        val poolSize = (limit * 2).coerceAtMost(500).coerceAtLeast(limit)
        val candidates = runCatching { client.getRandomSongs(poolSize) }.getOrDefault(emptyList())
        if ((seedMoods.isEmpty() && seedBpm == null) || candidates.isEmpty()) {
            return candidates.take(limit)
        }
        return candidates.sortedWith(
            compareByDescending<SubsonicSong> { candidate ->
                var score = 0
                candidate.moodNames().map { it.lowercase() }.forEach { mood ->
                    if (mood in seedMoods) score += 10
                }
                val bpm = candidate.bpm?.takeIf { it > 0 }
                if (seedBpm != null && bpm != null) {
                    score += (12 - kotlin.math.abs(bpm - seedBpm) / 6).coerceAtLeast(0)
                }
                score
            },
        ).take(limit)
    }

    private fun SubsonicSong.moodNames(): List<String> =
        moods.mapNotNull { (it as? JsonPrimitive)?.content?.takeIf { m -> m.isNotBlank() } }

    private fun SubsonicSong.isAudiobookLike(): Boolean {
        val hay = listOfNotNull(genre, title, album, suffix).joinToString(" ").lowercase()
        return "audiobook" in hay || "audiolibro" in hay || "spoken word" in hay ||
            suffix.equals("m4b", ignoreCase = true)
    }

    override suspend fun setRating(id: String, rating: Int): Result<Unit> = resultOf {
        if (!client.setRating(remoteId(id), rating)) {
            error("Server rejected rating change")
        }
    }

    override suspend fun scrobble(songId: String): Result<Unit> = resultOf {
        client.scrobble(remoteId(songId))
    }

    /**
     * OpenSubsonic playbackReport timeline (`reportPlayback`). Unsupported
     * servers get a silent no-op so playback is never affected.
     */
    override suspend fun reportPlaybackStart(songId: String, playSessionId: String): Result<Unit> =
        resultOf {
            client.reportPlayback(remoteId(songId), positionMs = 0L, state = "starting")
        }

    override suspend fun reportPlaybackProgress(
        songId: String,
        playSessionId: String,
        positionMs: Long,
        paused: Boolean,
    ): Result<Unit> = resultOf {
        client.reportPlayback(
            remoteId(songId),
            positionMs = positionMs,
            state = if (paused) "paused" else "playing",
        )
    }

    override suspend fun reportPlaybackStopped(
        songId: String,
        playSessionId: String,
        positionMs: Long,
    ): Result<Unit> = resultOf {
        client.reportPlayback(remoteId(songId), positionMs = positionMs, state = "stopped")
    }

    override suspend fun getStreamUrl(songId: String): Result<String> =
        resultOf { client.streamUrl(remoteId(songId)) }

    /** Streaming quality (downloads keep their own format). */
    override suspend fun getStreamUrl(songId: String, quality: StreamQuality): Result<String> =
        resultOf { client.streamUrl(remoteId(songId), maxBitRateKbps = quality.maxBitRateKbps) }

    /** `timeOffset` only when the server advertises transcodeOffset. */
    override suspend fun getStreamUrlAt(songId: String, positionMs: Long): Result<String> =
        resultOf { client.streamUrl(remoteId(songId), positionMs) }

    /** Quality + seek offset in the same URL. */
    override suspend fun getStreamUrlAt(
        songId: String,
        positionMs: Long,
        quality: StreamQuality,
    ): Result<String> = resultOf {
        client.streamUrl(remoteId(songId), positionMs, quality.maxBitRateKbps)
    }

    /** Technical sheet from OpenSubsonic `getSong` (empty = hidden). */
    override suspend fun getAudioMetadata(songId: String): Result<AudioMetadata> = resultOf {
        val song = client.getSong(remoteId(songId)) ?: error("Song not found")
        val mbTrackId = song.musicBrainzId?.takeIf { it.isNotBlank() }
        AudioMetadata(
            container = song.suffix?.uppercase(),
            codec = song.contentType?.substringAfter('/')?.uppercase(),
            bitrateKbps = song.bitRate ?: song.bitrate,
            sampleRateHz = song.samplingRate ?: song.sampleRate,
            channels = song.channelCount,
            bitDepth = song.bitDepth?.takeIf { it > 0 },
            moods = song.moodNames(),
            bpm = song.bpm?.takeIf { it > 0 },
            musicBrainzId = mbTrackId,
            musicBrainzTrackId = mbTrackId,
            isAudiobook = song.isAudiobookLike(),
        )
    }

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
        // Only servers advertising `songLyrics` speak getLyricsBySongId;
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
     * Classic `getLyrics?artist=&title=` for servers without the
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
        id = ProviderIds.of(ProviderType.NAVIDROME, id),
        providerId = providerId,
        title = title,
        artist = artist,
        artistId = artistId?.let { ProviderIds.of(ProviderType.NAVIDROME, it) },
        album = album,
        albumId = albumId?.let { ProviderIds.of(ProviderType.NAVIDROME, it) },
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
        id = ProviderIds.of(ProviderType.NAVIDROME, id),
        providerId = providerId,
        name = name,
        artist = artist,
        artistId = artistId?.let { ProviderIds.of(ProviderType.NAVIDROME, it) },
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
        id = ProviderIds.of(ProviderType.NAVIDROME, id),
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
        id = ProviderIds.of(ProviderType.NAVIDROME, id),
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

    private fun SubsonicScanStatus.toDomain() = ScanStatus(
        scanning = scanning,
        count = count,
        lastScan = lastScan,
    )

    private fun SubsonicShare.toDomain() = ShareInfo(
        id = id,
        url = url.orEmpty(),
        description = description,
        expires = expires,
        created = created,
        songIds = entry.map { ProviderIds.of(ProviderType.NAVIDROME, it.id) },
    )

    private fun remoteId(id: String): String = ProviderIds.remote(id, ProviderType.NAVIDROME)

    /**
     * Favorite IDs per type, as reported by the server via `getStarred2`.
     * Default `null` = provider doesn't expose favorites (e.g. LocalProvider).
     * Used by [syncProvider] to restore favorites after reinstall.
     * Return type must be [MusicProvider.FavoriteIds?] to match the interface.
     */
    override suspend fun getFavoriteIds(): Result<MusicProvider.FavoriteIds?> = resultOf {
        val starred2: com.sofi.music.provider.navidrome.dto.SubsonicStarred2? = client.getStarred2()
        if (starred2 == null) {
            null
        } else {
            // Un `toList()` devuelve ArrayList; el `as Set<String>` lanzaba
            // ClassCastException y descartaba todos los favoritos del servidor
            // (la sección de artistas favoritos quedaba vacía tras reinstalar).
            MusicProvider.FavoriteIds(
                songs = starred2.song.map { it.id }.toSet(),
                albums = starred2.album.map { it.id }.toSet(),
                artists = starred2.artist.map { it.id }.toSet(),
            )
        }
    }
}