package com.sofi.music.provider.jellyfin

import com.sofi.music.provider.api.MusicProvider
import com.sofi.music.provider.jellyfin.dto.JellyfinAuthRequest
import com.sofi.music.provider.jellyfin.dto.JellyfinAuthResponse
import com.sofi.music.provider.jellyfin.dto.JellyfinItem
import com.sofi.music.provider.jellyfin.dto.JellyfinItemsResponse
import com.sofi.music.provider.jellyfin.dto.JellyfinViewsResponse
import com.sofi.music.provider.jellyfin.dto.JellyfinPlaybackInfoRequest
import com.sofi.music.provider.jellyfin.dto.JellyfinPlaybackInfoResponse
import com.sofi.music.provider.jellyfin.dto.JellyfinPlaybackProgressInfo
import com.sofi.music.provider.jellyfin.dto.JellyfinPlaybackStartInfo
import com.sofi.music.provider.jellyfin.dto.JellyfinPlaybackStopInfo
import com.sofi.music.provider.jellyfin.dto.JellyfinLyricsResponse
import com.sofi.music.provider.jellyfin.dto.JellyfinPlaylistCreationResult
import com.sofi.music.provider.jellyfin.dto.JellyfinPublicInfo
import com.sofi.music.provider.jellyfin.dto.JellyfinTask
import com.sofi.music.provider.jellyfin.dto.JellyfinUserData
import com.sofi.music.provider.jellyfin.dto.JellyfinUser
import com.sofi.music.provider.jellyfin.dto.JellyfinUserView
import com.sofi.music.provider.jellyfin.dto.QuickConnectResult
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import java.util.UUID

/**
 * Jellyfin REST API client.
 * Docs: https://api.jellyfin.org/
 */
class JellyfinClient(
    private val httpClient: HttpClient,
    private var baseUrl: String = "",
    private var userId: String = "",
    private var accessToken: String? = null,
) {
    private val deviceId = "sofi-fy-" + UUID.randomUUID().toString().take(8)

    fun updateConnection(
        baseUrl: String,
        userId: String,
        accessToken: String?,
    ) {
        this.baseUrl = baseUrl.trimEnd('/')
        this.userId = userId
        this.accessToken = accessToken
    }

    val hasAuth: Boolean get() = accessToken != null && baseUrl.isNotBlank()

    private fun authHeader(): String =
        """MediaBrowser Client="sofi-fy", Device="Android", DeviceId="$deviceId", Version="0.1.0"""" +
            (accessToken?.let { """, Token="$it"""" } ?: "")

    private suspend inline fun <reified T> get(
        path: String,
        params: Map<String, String> = emptyMap(),
    ): T = httpClient.get("$baseUrl$path") {
        header("Authorization", authHeader())
        params.forEach { (k, v) -> parameter(k, v) }
    }.body()

    private suspend inline fun <reified T> post(
        path: String,
        body: Any? = null,
        params: Map<String, String> = emptyMap(),
    ): T = httpClient.post("$baseUrl$path") {
        header("Authorization", authHeader())
        params.forEach { (k, v) -> parameter(k, v) }
        if (body != null) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }.body()

    // ---- Auth ----

    suspend fun authenticate(username: String, password: String): JellyfinAuthResponse {
        val response: JellyfinAuthResponse = post(
            "/Users/AuthenticateByName",
            JellyfinAuthRequest(Username = username, Pw = password),
        )
        baseUrl = baseUrl // unchanged
        updateConnection(baseUrl, response.User.Id, response.AccessToken)
        return response
    }

    // ---- Quick Connect ----

    /** Step 1: initiate — returns the short code the user enters in the web UI. */
    suspend fun quickConnectInit(): QuickConnectResult = try {
        // Jellyfin 12 renamed the route to Initiate.
        post("/QuickConnect/Initiate")
    } catch (e: Exception) {
        // Older servers only expose /Init; rethrow the original if that fails too.
        try {
            post("/QuickConnect/Init")
        } catch (_: Exception) {
            throw e
        }
    }

    /** Step 2: poll until authorized=true with the returned Secret. */
    suspend fun quickConnectCheck(secret: String): QuickConnectResult =
        get("/QuickConnect/Connect", mapOf("secret" to secret))

    /** Step 3: exchange the authorized secret for a session token. */
    suspend fun authenticateWithQuickConnect(secret: String): JellyfinAuthResponse {
        val response: JellyfinAuthResponse =
            post("/Users/AuthenticateWithQuickConnect", QuickConnectSecretDto(Secret = secret))
        updateConnection(baseUrl, response.User.Id, response.AccessToken)
        return response
    }

    // ---- Library ----

    suspend fun getAlbums(limit: Int = 500): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            "/Items",
            mapOf(
                "userId" to userId,
                "IncludeItemTypes" to "MusicAlbum",
                "Recursive" to "true",
                "SortBy" to "SortName",
                "SortOrder" to "Ascending",
                "Limit" to limit.toString(),
                "Fields" to "PrimaryImageAspectRatio,DateCreated,MediaSourceCount",
            ),
        )
        return response.items
    }

    /**
     * Full album listing (every page). The single-page [getAlbums] stays for
     * cheap probes (connection validation with limit = 1).
     */
    suspend fun getAllAlbums(): List<JellyfinItem> = getAllItems(
        "/Items",
        mapOf(
            "userId" to userId,
            "IncludeItemTypes" to "MusicAlbum",
            "Recursive" to "true",
            "SortBy" to "SortName",
            "SortOrder" to "Ascending",
            "Fields" to "PrimaryImageAspectRatio,DateCreated,MediaSourceCount",
        ),
    )

    /** Full song listing (every page). */
    suspend fun getAllSongs(): List<JellyfinItem> = getAllItems(
        "/Items",
        mapOf(
            "userId" to userId,
            "IncludeItemTypes" to "Audio,AudioBook",
            "Recursive" to "true",
            "Fields" to "PrimaryImageAspectRatio,AlbumPrimaryImageTag",
        ),
    )

    /**
     * Walks `/Items`-style listings with StartIndex until the server stops
     * returning full pages (or the reported TotalRecordCount is reached).
     * Without this, large libraries were silently truncated at 500/1000 items.
     */
    private suspend fun getAllItems(
        path: String,
        params: Map<String, String>,
        pageSize: Int = 500,
    ): List<JellyfinItem> {
        val all = mutableListOf<JellyfinItem>()
        var start = 0
        while (true) {
            val response: JellyfinItemsResponse = get(
                path,
                params + mapOf(
                    "StartIndex" to start.toString(),
                    "Limit" to pageSize.toString(),
                ),
            )
            all += response.items
            start += response.items.size
            val total = response.totalRecordCount
            if (response.items.size < pageSize || (total > 0 && all.size >= total)) break
        }
        return all
    }

    suspend fun getArtistIndex(): List<JellyfinItem> = getAllItems(
        "/Artists",
        mapOf(
            "userId" to userId,
            "enableUserData" to "true",
            "Fields" to "PrimaryImageAspectRatio,UserData",
        ),
    )

    suspend fun getArtist(id: String): JellyfinItem? = try {
        get<JellyfinItem>("/Artists/$id")
    } catch (e: Exception) {
        null
    }

    /**
     * Similar artists. `GET /Artists/{id}/Similar` answers a bare
     * BaseItemDto array (same shape as `/ScheduledTasks`), not an
     * ItemsResponse wrapper.
     */
    suspend fun getSimilarArtists(artistId: String, limit: Int = 20): List<JellyfinItem> = get(
        "/Artists/$artistId/Similar",
        mapOf(
            "userId" to userId,
            "Limit" to limit.toString(),
            "Fields" to "PrimaryImageAspectRatio",
        ),
    )

    suspend fun getAlbum(id: String): JellyfinItem? = try {
        get<JellyfinItem>("/Items/$id")
    } catch (e: Exception) {
        null
    }

    /** Full item (BackdropImageTags, Tags, ProviderIds…). */
    suspend fun getItem(id: String): JellyfinItem? = try {
        get<JellyfinItem>("/Items/$id", mapOf("userId" to userId))
    } catch (e: Exception) {
        null
    }

    fun backdropUrl(itemId: String, tag: String): String =
        "$baseUrl/Items/$itemId/Images/Backdrop/0?tag=$tag&maxWidth=1200&quality=90&api_key=$accessToken"

    /** Theme songs of an artist/album (`/Items/{id}/ThemeSongs`). */
    suspend fun themeSongs(itemId: String): List<JellyfinItem> = try {
        val response: JellyfinItemsResponse = get(
            "/Items/$itemId/ThemeSongs",
            mapOf("UserId" to userId),
        )
        response.items
    } catch (e: Exception) {
        emptyList()
    }

    /** `POST /Items/{id}/PlaybackInfo` → MediaSources/MediaStreams. */
    suspend fun playbackInfo(itemId: String): JellyfinPlaybackInfoResponse = post(
        "/Items/$itemId/PlaybackInfo",
        JellyfinPlaybackInfoRequest(UserId = userId),
    )

    suspend fun getItemsOfAlbum(albumId: String): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            "/Items",
            mapOf(
                "userId" to userId,
                "ParentId" to albumId,
                "IncludeItemTypes" to "Audio,AudioBook",
                "Recursive" to "true",
                "SortBy" to "ParentIndexNumber,IndexNumber",
                "Fields" to "PrimaryImageAspectRatio,MediaSourceCount",
            ),
        )
        return response.items
    }

    suspend fun getSongs(limit: Int = 1000): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            "/Items",
            mapOf(
                "userId" to userId,
                "IncludeItemTypes" to "Audio,AudioBook",
                "Recursive" to "true",
                "Limit" to limit.toString(),
                "Fields" to "PrimaryImageAspectRatio,AlbumPrimaryImageTag",
            ),
        )
        return response.items
    }

    suspend fun search(query: String): JellyfinItemsResponse = get(
        "/Items",
        mapOf(
            "userId" to userId,
            "SearchTerm" to query,
            "IncludeItemTypes" to "Audio,AudioBook,MusicAlbum,MusicArtist",
            "Recursive" to "true",
            "Limit" to "50",
            "Fields" to "PrimaryImageAspectRatio,AlbumPrimaryImageTag",
        ),
    )

    // ---- Favorites / rating ----

    suspend fun markFavorite(itemId: String, favorite: Boolean, kind: MusicProvider.FavoriteKind) {
        if (favorite) {
            postRaw("/UserFavoriteItems/$itemId", mapOf("userId" to userId))
        } else {
            httpClient.delete("$baseUrl/UserFavoriteItems/$itemId") {
                header("Authorization", authHeader())
                parameter("userId", userId)
            }
        }
    }

    /** Favorite IDs per type via `GET /Items?Filters=IsFavorite`. */
    suspend fun getFavoriteIds(): MusicProvider.FavoriteIds {
        val response: JellyfinItemsResponse = get(
            "/Items",
            mapOf(
                "userId" to userId,
                "IncludeItemTypes" to "Audio,AudioBook,MusicAlbum,MusicArtist",
                "Recursive" to "true",
                "Filters" to "IsFavorite",
                "EnableTotalRecordCount" to "false",
                "Limit" to "10000",
                "Fields" to "PrimaryImageAspectRatio",
            ),
        )
        val songs = mutableSetOf<String>()
        val albums = mutableSetOf<String>()
        val artists = mutableSetOf<String>()
        response.items.forEach { item ->
            when (item.Type) {
                "Audio", "AudioBook" -> songs.add(item.Id)
                "MusicAlbum" -> albums.add(item.Id)
                "MusicArtist" -> artists.add(item.Id)
            }
        }
        return MusicProvider.FavoriteIds(songs, albums, artists)
    }

    // ---- Playback reporting ----

    /** Dashboard "Now Playing". Single session id per track, generated by the caller. */
    suspend fun reportPlaybackStart(itemId: String, playSessionId: String) {
        post<Unit>(
            "/Sessions/Playing",
            JellyfinPlaybackStartInfo(ItemId = itemId, PlaySessionId = playSessionId),
        )
    }

    /** Periodic progress (10–15 s) and pause. Never blocks playback on failure. */
    suspend fun reportPlaybackProgress(
        itemId: String,
        playSessionId: String,
        positionMs: Long,
        paused: Boolean,
    ) {
        post<Unit>(
            "/Sessions/Playing/Progress",
            JellyfinPlaybackProgressInfo(
                ItemId = itemId,
                PlaySessionId = playSessionId,
                PositionTicks = positionMs * 10_000,
                IsPaused = paused,
            ),
        )
    }

    /**
     * End of playback. Sent on track change / stop — NOT on natural completion,
     * which goes through [markPlayed] instead (single counting path, no doubles).
     */
    suspend fun reportPlaybackStopped(itemId: String, playSessionId: String, positionMs: Long) {
        post<Unit>(
            "/Sessions/Playing/Stopped",
            JellyfinPlaybackStopInfo(
                ItemId = itemId,
                PlaySessionId = playSessionId,
                PositionTicks = positionMs * 10_000,
            ),
        )
    }

    /**
     * Explicit "played" mark for a completed track. The single counting path:
     * natural completion → scrobble → here. Updates play count / last played.
     */
    suspend fun markPlayed(itemId: String) {
        httpClient.post("$baseUrl/UserPlayedItems/$itemId") {
            header("Authorization", authHeader())
            parameter("userId", userId)
        }
    }

    /** Items with a resume position (`UserData.PlaybackPositionTicks`). */
    suspend fun getResumeItems(limit: Int = 100): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            "/UserItems/Resume",
            mapOf("userId" to userId, "Limit" to limit.toString()),
        )
        return response.items
    }

    // ---- InstantMix radio ----

    /**
     * Instant mix for a track, album, artist or genre. Only Audio items are
     * kept — mixes can include the seed album/artist rows themselves.
     */
    suspend fun getInstantMix(path: String, limit: Int): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            path,
            mapOf(
                "userId" to userId,
                "Limit" to limit.toString(),
                "Recursive" to "true",
                "Fields" to "PrimaryImageAspectRatio,AlbumPrimaryImageTag",
            ),
        )
        return response.items.filter { it.Type == "Audio" || it.Type == "AudioBook" }
    }

    private suspend fun postRaw(path: String, params: Map<String, String> = emptyMap()) {
        httpClient.post("$baseUrl$path") {
            header("Authorization", authHeader())
            params.forEach { (k, v) -> parameter(k, v) }
        }
    }

    // ---- Playback ----

    /**
     * ORIGINAL keeps the static/direct universal stream; a bitrate cap
     * switches to the transcoded `stream.mp3` endpoint (the same one downloads
     * use, so a server that can't transcode simply falls back to the source).
     */
    fun streamUrl(itemId: String, maxBitRateKbps: Int? = null): String {
        if (maxBitRateKbps == null) {
            val params = listOf(
                "Static=true",
                "api_key=$accessToken",
                "DeviceId=$deviceId",
            ).joinToString("&")
            // `/stream` is the canonical direct endpoint; the legacy
            // `/universal` answers 401 on Jellyfin 12.1 even with a valid token.
            return "$baseUrl/Audio/$itemId/stream?$params"
        }
        val params = listOf(
            "api_key=$accessToken",
            "DeviceId=$deviceId",
            "MaxStreamingBitrate=${maxBitRateKbps * 1000}",
        ).joinToString("&")
        return "$baseUrl/Audio/$itemId/stream.mp3?$params"
    }

    /**
     * Transcoded download endpoints (Jellyfin Audio stream.<container>).
     * Opus → ogg container at 128k, MP3 at 192k.
     */
    fun downloadUrl(itemId: String, container: String, bitrateKbps: Int): String {
        val params = listOf(
            "api_key=$accessToken",
            "DeviceId=$deviceId",
            "MaxStreamingBitrate=${bitrateKbps * 1000}",
        ).joinToString("&")
        return "$baseUrl/Audio/$itemId/stream.$container?$params"
    }

    fun imageUrl(itemId: String, tag: String?, size: Int = 500): String? {
        if (tag == null) return null
        return "$baseUrl/Items/$itemId/Images/Primary?tag=$tag&maxWidth=$size&quality=90"
    }

    // ---- server administration ----

    fun serverUrl(): String = baseUrl

    /** Jellyfin serves the user's avatar (or its placeholder) at this URL. */
    fun avatarUrl(): String = "$baseUrl/Users/$userId/Images/Primary?api_key=$accessToken"

    suspend fun publicInfo(): JellyfinPublicInfo = get("/System/Info/Public")

    suspend fun currentUser(): JellyfinUser = get("/Users/Me")

    suspend fun scheduledTasks(): List<JellyfinTask> = get("/ScheduledTasks")

    /** Jellyfin 12 uses `POST /ScheduledTasks/Running/{id}` (there is no `/Run` suffix). */
    suspend fun runTask(taskId: String) = postRaw("/ScheduledTasks/Running/$taskId")

    suspend fun userViews(): List<JellyfinUserView> {
        val response: JellyfinViewsResponse = get("/Users/$userId/Views")
        return response.items
    }

    /** Items of one library view (ParentId), without the global recursive scan. */
    suspend fun itemsInFolder(
        folderId: String,
        itemType: String,
        limit: Int = 500,
    ): List<JellyfinItem> = getAllItems(
        "/Items",
        mapOf(
            "userId" to userId,
            "ParentId" to folderId,
            "IncludeItemTypes" to itemType,
            "Recursive" to "true",
            "SortBy" to "SortName",
            "SortOrder" to "Ascending",
        ),
        pageSize = limit,
    )

    // ---- Lyrics ----

    /**
     * Lyrics. ruta canónica `/Audio/{itemId}/Lyrics`
     * (la legacy `/Users/{userId}/Items/{itemId}/Lyrics` murió en Jellyfin 12).
     * Un 404 = sin letra y se propaga como error.
     */
    suspend fun getLyrics(itemId: String): JellyfinLyricsResponse =
        get("/Audio/$itemId/Lyrics")

    /**
     * Server album lists. One code path: `SortBy` per requested order
     * (DateCreated / DatePlayed / PlayCount / Random), always scoped to
     * MusicAlbum. `byGenre`/`byYear` map to the Genres/Years filters; the
     * plain sort is the fallback when the server ignores them.
     */
    suspend fun getAlbumsSorted(sort: String, limit: Int, genre: String? = null, year: Int? = null): List<JellyfinItem> {
        val params = mutableMapOf(
            "userId" to userId,
            "IncludeItemTypes" to "MusicAlbum",
            "Recursive" to "true",
            "Limit" to limit.toString(),
            "SortBy" to sort,
            "SortOrder" to "Descending",
            "Fields" to "PrimaryImageAspectRatio",
        )
        genre?.let { params["Genres"] = it }
        year?.let { params["Years"] = it.toString() }
        val response: JellyfinItemsResponse = get("/Items", params)
        return response.items
    }

    /** Artist Populares — tracks ordered by play count. */
    suspend fun getTopSongsOfArtist(artistId: String, limit: Int): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            "/Items",
            mapOf(
                "userId" to userId,
                "IncludeItemTypes" to "Audio,AudioBook",
                "Recursive" to "true",
                "AlbumArtistIds" to artistId,
                "SortBy" to "PlayCount,SortName",
                "SortOrder" to "Descending",
                "Limit" to limit.toString(),
                "Fields" to "PrimaryImageAspectRatio,AlbumPrimaryImageTag",
            ),
        )
        return response.items
    }

    /** Genre listing straight from the server. */
    suspend fun getSongsByGenre(genre: String, limit: Int): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            "/Items",
            mapOf(
                "userId" to userId,
                "IncludeItemTypes" to "Audio,AudioBook",
                "Recursive" to "true",
                "Genres" to genre,
                "Limit" to limit.toString(),
                "Fields" to "PrimaryImageAspectRatio,AlbumPrimaryImageTag",
            ),
        )
        return response.items
    }

    // ---- Playlists ----

    suspend fun getPlaylists(): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            "/Items",
            mapOf(
                "userId" to userId,
                "IncludeItemTypes" to "Playlist",
                "Recursive" to "true",
                "Limit" to "1000",
                "Fields" to "PrimaryImageAspectRatio",
            ),
        )
        return response.items
    }

    suspend fun createPlaylist(name: String, songIds: List<String>): String {
        val body = """{"Name":${jsonStr(name)},"Ids":[${songIds.joinToString(","){jsonStr(it)}}]}"""
        val response = httpClient.post("$baseUrl/Playlists") {
            header("Authorization", authHeader())
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body<JellyfinPlaylistCreationResult>()
        return response.Id
    }

    suspend fun deletePlaylist(playlistId: String) {
        httpClient.delete("$baseUrl/Items/$playlistId") {
            header("Authorization", authHeader())
        }
    }

    suspend fun addToPlaylist(playlistId: String, songIds: List<String>) {
        httpClient.post("$baseUrl/Playlists/$playlistId/Items?Ids=${songIds.joinToString(",")}") {
            header("Authorization", authHeader())
        }
    }

    /**
     * Jellyfin removes by playlist entry id (`PlaylistItemId`), not by index.
     * Callers must resolve positions with [getPlaylistItems] first.
     */
    suspend fun removeFromPlaylist(playlistId: String, entryIds: List<String>) {
        if (entryIds.isEmpty()) return
        httpClient.delete("$baseUrl/Playlists/$playlistId/Items?entryIds=${entryIds.joinToString(",")}") {
            header("Authorization", authHeader())
        }
    }

    suspend fun getPlaylistItems(playlistId: String): List<JellyfinItem> {
        val response: JellyfinItemsResponse = get(
            "/Playlists/$playlistId/Items",
            mapOf(
                "userId" to userId,
                "enableUserData" to "true",
                "Fields" to "PrimaryImageAspectRatio",
            ),
        )
        return response.items
    }

    /**
     * Renames a playlist through the dedicated playlist endpoint. The generic
     * `POST /Items/{id}` metadata endpoint needs elevation and overwrites many
     * fields with nulls, so it must not be used here. Jellyfin's playlist DTO
     * has no description field — descriptions stay local-only.
     */
    suspend fun renamePlaylist(playlistId: String, name: String) {
        httpClient.post("$baseUrl/Playlists/$playlistId") {
            header("Authorization", authHeader())
            contentType(ContentType.Application.Json)
            setBody("""{"Name":${jsonStr(name)}}""")
        }
    }



    private fun jsonStr(s: String): String = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

@kotlinx.serialization.Serializable
data class QuickConnectSecretDto(val Secret: String)
