package com.sofi.music.provider.jellyfin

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
import com.sofi.music.provider.api.ProviderCredentials
import com.sofi.music.provider.api.RadioSeed
import com.sofi.music.provider.api.ScanStatus
import com.sofi.music.provider.api.SearchResult
import com.sofi.music.provider.api.ServerInfo
import com.sofi.music.provider.jellyfin.dto.JellyfinItem
import com.sofi.music.provider.jellyfin.dto.JellyfinTask
import kotlin.math.roundToInt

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
            // Token/API-key login (also used by Quick Connect): the token is
            // valid, but calls need the real user UUID, not the display name.
            client.updateConnection(url, credentials.username.orEmpty(), credentials.apiKey)
            val me = runCatching { client.currentUser() }.getOrNull()
            client.updateConnection(
                url,
                me?.Id ?: credentials.username.orEmpty(),
                credentials.apiKey,
            )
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

    // ---- administration (Jellyfin has no public share links) ----

    override suspend fun getServerInfo(): Result<ServerInfo> = resultOf {
        val info = client.publicInfo()
        val user = client.currentUser()
        ServerInfo(
            name = info.ServerName ?: "Jellyfin",
            version = info.Version,
            type = ProviderType.JELLYFIN,
            serverUrl = client.serverUrl(),
            userName = user.Name,
            avatarUrl = client.avatarUrl(),
            isAdmin = user.Policy?.IsAdministrator,
        )
    }

    private suspend fun scanTask(): JellyfinTask =
        client.scheduledTasks().firstOrNull { task ->
            val name = task.Name.orEmpty()
            name.contains("scan", ignoreCase = true) || name.contains("refresh", ignoreCase = true)
        } ?: error("No library scan task exposed by Jellyfin")

    override suspend fun getScanStatus(): Result<ScanStatus> = resultOf {
        val task = scanTask()
        ScanStatus(
            scanning = task.State.equals("Running", ignoreCase = true),
            lastScan = task.LastExecutionTime,
        )
    }

    override suspend fun startScan(): Result<ScanStatus> = resultOf {
        val task = scanTask()
        client.runTask(task.Id)
        ScanStatus(scanning = true, lastScan = task.LastExecutionTime)
    }

    override suspend fun getMusicFolders(): Result<List<MusicFolder>> = resultOf {
        val views = client.userViews()
        val music = views.filter { it.CollectionType.equals("music", ignoreCase = true) }
        (music.ifEmpty { views }).map { MusicFolder(id = it.Id, name = it.Name) }
    }

    override suspend fun getSongsInFolder(folderId: String): Result<List<Song>> = resultOf {
        client.itemsInFolder(folderId, "Audio,AudioBook").map { it.toSong(providerId, client) }
    }

    override suspend fun getAlbumsInFolder(folderId: String): Result<List<Album>> = resultOf {
        client.itemsInFolder(folderId, "MusicAlbum").map { it.toAlbum(providerId, client) }
    }

    override suspend fun getAlbums(): Result<List<Album>> =
        resultOf { client.getAllAlbums().map { it.toAlbum(providerId, client) } }

    override suspend fun getArtists(): Result<List<Artist>> =
        resultOf { client.getArtistIndex().map { it.toArtist(providerId, client) } }

    override suspend fun getSimilarArtists(artistId: String): Result<List<Artist>> = resultOf {
        client.getSimilarArtists(remoteId(artistId)).map { it.toArtist(providerId, client) }
    }

    override suspend fun getSongs(): Result<List<Song>> =
        resultOf { client.getAllSongs().map { it.toSong(providerId, client) } }

    override suspend fun getAlbum(id: String): Result<Album> = resultOf {
        val remote = remoteId(id)
        val album = client.getAlbum(remote) ?: error("Album not found")
        val songs = client.getItemsOfAlbum(remote).map { it.toSong(providerId, client) }
        album.toAlbum(providerId, client).copy(songs = songs)
    }

    override suspend fun getArtist(id: String): Result<Artist> = resultOf {
        client.getArtist(remoteId(id))?.toArtist(providerId, client) ?: error("Artist not found")
    }

    override suspend fun search(query: String): Result<SearchResult> = resultOf {
        val items = client.search(query).items
        SearchResult(
            songs = items.filter { it.Type == "Audio" || it.Type == "AudioBook" }
                .map { it.toSong(providerId, client) },
            albums = items.filter { it.Type == "MusicAlbum" }.map { it.toAlbum(providerId, client) },
            artists = items.filter { it.Type == "MusicArtist" }.map { it.toArtist(providerId, client) },
        )
    }

    override suspend fun getPlaylists(): Result<List<Playlist>> = resultOf {
        client.getPlaylists().map { it.toPlaylist(providerId, client) }
    }

    override suspend fun createPlaylist(name: String): Result<Playlist> = resultOf {
        val id = client.createPlaylist(name, emptyList())
        Playlist(
            id = ProviderIds.of(ProviderType.JELLYFIN, id),
            providerId = providerId,
            name = name,
            description = null,
            songCount = 0,
            duration = 0L,
            coverArtUrl = null,
            songs = emptyList(),
            isLocalOnly = false,
            syncState = SyncState.SYNCED,
        )
    }

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>): Result<Unit> = resultOf {
        client.addToPlaylist(remoteId(playlistId), songIds.map { remoteId(it) })
    }

    override suspend fun getPlaylistSongs(playlistId: String): Result<List<Song>> = resultOf {
        client.getPlaylistItems(remoteId(playlistId)).map { it.toSong(providerId, client) }
    }

    override suspend fun setFavorite(id: String, favorite: Boolean, kind: MusicProvider.FavoriteKind): Result<Unit> = resultOf {
        client.markFavorite(remoteId(id), favorite = favorite, kind = kind)
    }

    override suspend fun getFavoriteIds(): Result<MusicProvider.FavoriteIds?> = resultOf {
        client.getFavoriteIds()
    }

    /**
     * Jellyfin has no server play queue; its continuity primitive is the
     * resume position in `UserData.PlaybackPositionTicks` (100 ns per tick).
     * `saveBookmark` is already handled live by /Sessions/Playing/Progress.
     */
    override suspend fun getBookmarks(): Result<List<Bookmark>> = resultOf {
        client.getResumeItems().mapNotNull { item ->
            item.UserData?.PlaybackPositionTicks
                ?.takeIf { it > 0L }
                ?.let {
                    Bookmark(
                        songId = ProviderIds.of(ProviderType.JELLYFIN, item.Id),
                        positionMs = it / 10_000L,
                    )
                }
        }
    }

    /**
     * InstantMix per seed type. Genre mixes address by name
     * (`/MusicGenres/{name}/InstantMix`); everything else by remote id.
     * Empty (no mix / server without support) → repo falls back to local mix.
     */
    override suspend fun getRadio(seed: RadioSeed, limit: Int): Result<List<Song>> = resultOf {
        val path = when (seed) {
            is RadioSeed.Song -> "/Items/${remoteId(seed.songId)}/InstantMix"
            is RadioSeed.Album -> "/Albums/${remoteId(seed.albumId)}/InstantMix"
            is RadioSeed.Artist -> "/Artists/${remoteId(seed.artistId)}/InstantMix"
            is RadioSeed.Genre -> "/MusicGenres/${seed.name}/InstantMix"
        }
        client.getInstantMix(path, limit).map { it.toSong(providerId, client) }
    }

    // ---- server-driven lists ----

    override suspend fun getAlbumsSorted(
        sort: MusicProvider.AlbumSort,
        limit: Int,
        genre: String?,
        year: Int?,
    ): Result<List<Album>> = resultOf {
        val sortBy = when (sort) {
            MusicProvider.AlbumSort.NEWEST -> "DateCreated"
            MusicProvider.AlbumSort.RECENT -> "DatePlayed"
            MusicProvider.AlbumSort.FREQUENT,
            MusicProvider.AlbumSort.HIGHEST,
            -> "PlayCount"
            MusicProvider.AlbumSort.RANDOM -> "Random"
        }
        client.getAlbumsSorted(sortBy, limit, genre = genre, year = year)
            .map { it.toAlbum(providerId, client) }
    }

    override suspend fun getTopSongsOfArtist(artistId: String, limit: Int): Result<List<Song>> =
        resultOf {
            client.getTopSongsOfArtist(remoteId(artistId), limit).map { it.toSong(providerId, client) }
        }

    override suspend fun getSongsByGenre(genreName: String, limit: Int): Result<List<Song>> =
        resultOf {
            client.getSongsByGenre(genreName, limit).map { it.toSong(providerId, client) }
        }

    /**
     * Single counting path — natural completion → here → `markPlayed`.
     * Session Start/Progress/Stopped (dashboard + resume) are reported live by
     * the playback service; Stopped is never sent on natural completion so the
     * play count can't double.
     */
    override suspend fun scrobble(songId: String): Result<Unit> = resultOf {
        client.markPlayed(remoteId(songId))
    }

    override suspend fun reportPlaybackStart(songId: String, playSessionId: String): Result<Unit> =
        resultOf { client.reportPlaybackStart(remoteId(songId), playSessionId) }

    override suspend fun reportPlaybackProgress(
        songId: String,
        playSessionId: String,
        positionMs: Long,
        paused: Boolean,
    ): Result<Unit> = resultOf {
        client.reportPlaybackProgress(remoteId(songId), playSessionId, positionMs, paused)
    }

    override suspend fun reportPlaybackStopped(
        songId: String,
        playSessionId: String,
        positionMs: Long,
    ): Result<Unit> = resultOf {
        client.reportPlaybackStopped(remoteId(songId), playSessionId, positionMs)
    }

    /**
     * Jellyfin's public API only exposes a boolean "like" (favorites), not a
     * numeric user rating. Stars stay local for Jellyfin;
     * silently posting to a non-existent endpoint would be worse.
     */
    override suspend fun setRating(id: String, rating: Int): Result<Unit> =
        Result.Error(UnsupportedOperationException("Jellyfin has no numeric user rating API"))

    override suspend fun updatePlaylist(
        playlistId: String,
        name: String?,
        comment: String?,
        songIdsToAdd: List<String>,
        indexesToRemove: List<Int>,
    ): Result<Unit> = resultOf {
        val remote = remoteId(playlistId)

        // Positions refer to the server list before any additions.
        if (indexesToRemove.isNotEmpty()) {
            val items = client.getPlaylistItems(remote)
            val entryIds = indexesToRemove.map { index ->
                items.getOrNull(index)?.PlaylistItemId
                    ?: error("Playlist entry $index not found on server")
            }
            client.removeFromPlaylist(remote, entryIds)
        }
        if (songIdsToAdd.isNotEmpty()) {
            client.addToPlaylist(remote, songIdsToAdd.map { remoteId(it) })
        }
        if (name != null) {
            client.renamePlaylist(remote, name)
        }
        // Jellyfin's playlist DTO has no description field. `comment` stays a
        // local-only note; the dedicated endpoint also needs no admin rights.
    }

    override suspend fun deletePlaylist(playlistId: String): Result<Unit> = resultOf {
        client.deletePlaylist(remoteId(playlistId))
    }

    override suspend fun getStreamUrl(songId: String): Result<String> =
        resultOf { client.streamUrl(remoteId(songId)) }

    /** Streaming quality; downloads keep their own format. */
    override suspend fun getStreamUrl(songId: String, quality: StreamQuality): Result<String> =
        resultOf { client.streamUrl(remoteId(songId), quality.maxBitRateKbps) }

    /** Jellyfin seeks via HTTP Range, so the offset stays ignored. */
    override suspend fun getStreamUrlAt(
        songId: String,
        positionMs: Long,
        quality: StreamQuality,
    ): Result<String> = getStreamUrl(songId, quality)

    /** Technical sheet from PlaybackInfo + item tags/backdrops. */
    override suspend fun getAudioMetadata(songId: String): Result<AudioMetadata> = resultOf {
        val id = remoteId(songId)
        val item = client.getItem(id)
        val playback = runCatching { client.playbackInfo(id) }.getOrNull()
        val source = playback?.mediaSources?.firstOrNull()
        val audio = source?.mediaStreams?.firstOrNull { stream ->
            stream.Type.equals("Audio", ignoreCase = true)
        }
        val providerIds = item?.providerIds.orEmpty()
        val mbTrack = providerIds["MusicBrainzTrack"]?.takeIf { it.isNotBlank() }
        val mbAlbum = providerIds["MusicBrainzAlbum"]?.takeIf { it.isNotBlank() }
        val mbArtist = providerIds["MusicBrainzArtist"]?.takeIf { it.isNotBlank() }
        val mbReleaseGroup = providerIds["MusicBrainzReleaseGroup"]?.takeIf { it.isNotBlank() }
        AudioMetadata(
            container = source?.Container ?: item?.Container,
            codec = (audio?.Codec ?: item?.Container)?.uppercase(),
            bitrateKbps = audio?.BitRate?.let { it / 1000 }
                ?: source?.Bitrate?.let { it / 1000 }
                ?: item?.Bitrate,
            sampleRateHz = audio?.SampleRate,
            channels = audio?.Channels,
            bitDepth = audio?.BitDepth,
            moods = item?.tags.orEmpty(),
            bpm = null,
            musicBrainzId = mbTrack ?: mbAlbum ?: mbArtist,
            musicBrainzTrackId = mbTrack,
            musicBrainzAlbumId = mbAlbum,
            musicBrainzArtistId = mbArtist,
            musicBrainzReleaseGroupId = mbReleaseGroup,
            isAudiobook = item?.Type.equals("AudioBook", ignoreCase = true),
            backdropUrl = item?.backdropImageTags?.firstOrNull()?.let { tag ->
                client.backdropUrl(id, tag)
            },
        )
    }

    /** Full-bleed banner for artist/album pages. */
    override suspend fun getBackdropUrl(itemId: String): Result<String?> = resultOf {
        val id = remoteId(itemId)
        client.getItem(id)?.backdropImageTags?.firstOrNull()?.let { tag ->
            client.backdropUrl(id, tag)
        }
    }

    /** Artist/album theme, playable through the normal queue. */
    override suspend fun getThemeSong(itemId: String): Result<Song?> = resultOf {
        val id = remoteId(itemId)
        client.themeSongs(id)
            .firstOrNull { it.Type.equals("Audio", ignoreCase = true) }
            ?.toSong(providerId, client)
    }

    override suspend fun getDownloadUrl(songId: String, format: AudioFormat): Result<String> = resultOf {
        when (format) {
            AudioFormat.OPUS -> client.downloadUrl(remoteId(songId), container = "ogg", bitrateKbps = 128)
            AudioFormat.MP3 -> client.downloadUrl(remoteId(songId), container = "mp3", bitrateKbps = 192)
        }
    }

    override suspend fun getLyrics(songId: String): Result<Lyrics> = resultOf {
        val itemId = remoteId(songId)
        val response = client.getLyrics(itemId)
        val lyrics = response.lyrics
        if (lyrics.isEmpty()) {
            error("Lyrics not found")
        }
        val lines = lyrics.mapNotNull { lyric ->
            lyric.Text.takeIf { it.isNotBlank() }?.let { text ->
                LyricLine(
                    timestamp = (lyric.Start / 10_000L).coerceAtLeast(0L),
                    text = text,
                )
            }
        }
        val text = lyrics.map { it.Text }.orEmpty()
            .filter { !it.isNullOrBlank() }
            .joinToString("\n")
        Lyrics(
            songId = itemId,
            text = text,
            syncedLines = if (lyrics.any { it.Start > 0 }) lines else null,
            source = LyricsSource.SERVER,
        )
    }

    // ---- Mappers ----

    private fun JellyfinItem.toSong(providerId: String, client: JellyfinClient) = Song(
        id = ProviderIds.of(ProviderType.JELLYFIN, Id),
        providerId = providerId,
        title = Name,
        artist = Artist ?: ArtistItems?.firstOrNull()?.Name ?: AlbumArtist ?: "",
        artistId = ArtistItems?.firstOrNull()?.let {
            ProviderIds.of(ProviderType.JELLYFIN, it.Id)
        },
        album = Album ?: "",
        albumId = AlbumId?.let { ProviderIds.of(ProviderType.JELLYFIN, it) },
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
        rating = UserData?.Rating?.div(2.0)?.roundToInt()?.takeIf { it in 1..5 },
        lastPlayed = UserData?.LastPlayedDate.toInstantOrNull(),
        dateAdded = DateCreated.toInstantOrNull(),
        syncState = SyncState.SYNCED,
    )

    private fun JellyfinItem.toAlbum(providerId: String, client: JellyfinClient) = Album(
        id = ProviderIds.of(ProviderType.JELLYFIN, Id),
        providerId = providerId,
        name = Name,
        artist = Artist ?: ArtistItems?.firstOrNull()?.Name ?: "",
        artistId = ArtistItems?.firstOrNull()?.let {
            ProviderIds.of(ProviderType.JELLYFIN, it.Id)
        },
        songCount = ChildCount ?: 0,
        duration = (RunTimeTicks ?: 0) / TICKS_PER_MILLI,
        year = ProductionYear,
        genre = Genres?.firstOrNull(),
        coverArtUrl = client.imageUrl(Id, imageTags?.get("Primary")),
        description = Overview, //
        isFavorite = UserData?.IsFavorite == true,
        rating = UserData?.Rating?.div(2.0)?.roundToInt()?.takeIf { it in 1..5 },
        dateAdded = DateCreated.toInstantOrNull(),
        syncState = SyncState.SYNCED,
    )

    private fun JellyfinItem.toArtist(providerId: String, client: JellyfinClient) = Artist(
        id = ProviderIds.of(ProviderType.JELLYFIN, Id),
        providerId = providerId,
        name = Name,
        albumCount = ChildCount ?: 0,
        songCount = 0,
        // Jellyfin exposes the artist bio as Overview, like albums.
        biography = Overview?.takeIf { it.isNotBlank() },
        imageUrl = client.imageUrl(Id, imageTags?.get("Primary")),
        coverArtUrl = client.imageUrl(Id, imageTags?.get("Primary")),
        isFavorite = UserData?.IsFavorite == true,
        syncState = SyncState.SYNCED,
    )

    private fun JellyfinItem.toPlaylist(providerId: String, client: JellyfinClient) = Playlist(
        id = ProviderIds.of(ProviderType.JELLYFIN, Id),
        providerId = providerId,
        name = Name,
        description = Overview,
        songCount = ChildCount ?: 0,
        duration = (RunTimeTicks ?: 0) / TICKS_PER_MILLI,
        coverArtUrl = client.imageUrl(Id, imageTags?.get("Primary")),
        songs = emptyList(),
        isLocalOnly = false,
        syncState = SyncState.SYNCED,
    )

    private fun remoteId(id: String): String = ProviderIds.remote(id, ProviderType.JELLYFIN)

    companion object {
        private const val TICKS_PER_MILLI = 10_000L
    }
}
