package com.sofi.music.provider.navidrome.dto

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/**
 * Subsonic JSON is inconsistent: musicFolder.id is a number on Navidrome but
 * a string on other servers. Accept both without losing the id.
 */
object FlexibleIdSerializer : KSerializer<String> {
    override val descriptor = PrimitiveSerialDescriptor("FlexibleId", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: String) =
        encoder.encodeString(value)

    override fun deserialize(decoder: Decoder): String =
        JsonPrimitive.serializer().deserialize(decoder).content
}

@Serializable
data class SubsonicResponse(
    @SerialName("subsonic-response")
    val subsonicResponse: SubsonicResponseBody,
)

@Serializable
data class SubsonicResponseBody(
    val status: String,
    val version: String,
    @SerialName("serverVersion") val serverVersion: String? = null,
    val error: SubsonicError? = null,
    /** P1-19: `getOpenSubsonicExtensions` — a JSON array of named extensions. */
    @SerialName("openSubsonicExtensions") val openSubsonicExtensions: List<SubsonicExtension>? = null,
    /** P1-20: administration endpoints. */
    @SerialName("scanStatus") val scanStatus: SubsonicScanStatus? = null,
    @SerialName("shares") val shares: SubsonicShares? = null,
    @SerialName("musicFolders") val musicFolders: SubsonicMusicFolders? = null,
    val albumList2: SubsonicAlbumList2? = null,
    val album: SubsonicAlbum? = null,
    val song: SubsonicSong? = null,
    val searchResult3: SubsonicSearchResult3? = null,
    val playlists: SubsonicPlaylists? = null,
    val playlist: SubsonicPlaylist? = null,
    val starred2: SubsonicStarred2? = null,
    /** P1-17: `getSimilarSongs2` result. */
    val similarSongs2: SubsonicSimilarSongs2? = null,
    /** P1-17: `getRandomSongs` result. */
    val randomSongs: SubsonicRandomSongs? = null,
    /** P1-17: `getTopSongs` result. */
    val topSongs: SubsonicTopSongs? = null,
    /** P1-18: `getSongsByGenre` result. */
    val songsByGenre: SubsonicSongsByGenre? = null,
    /** P1-16: saved play queue (entries are full songs, `current` is an id string). */
    val playQueue: SubsonicPlayQueue? = null,
    /** P1-16: bookmarks (long tracks / audiobooks). */
    val bookmarks: SubsonicBookmarks? = null,
    val artists: SubsonicArtists? = null,
    val artist: SubsonicArtist? = null,
    val artistInfo2: SubsonicArtistInfo2? = null,
    val genres: SubsonicGenres? = null,
    val albumInfo: SubsonicAlbumInfo? = null,
    @SerialName("lyricsList") val lyricsList: SubsonicLyricsList? = null,
    /**
     * v1.1.3 — classic Subsonic `getLyrics` shape (`lyrics.value`); also
     * what Navidrome answers when a song has no lyrics. Parsed as fallback
     * so an empty/missing `lyricsList` doesn't mean "no lyrics ever".
     */
    @SerialName("lyrics") val lyrics: SubsonicLyrics? = null,
)

// --- P1-19: OpenSubsonic capabilities (JSON shape: array of {name, versions}) ---

@Serializable
data class SubsonicExtension(
    val name: String,
    val versions: List<Int> = emptyList(),
)

@Serializable
data class SubsonicLyricsList(
    @SerialName("structuredLyrics")
    val structuredLyrics: List<SubsonicStructuredLyric> = emptyList(),
)

/** Classic Subsonic `lyrics` element: artist/title attrs + text chardata. */
@Serializable
data class SubsonicLyrics(
    val artist: String? = null,
    val title: String? = null,
    val value: String? = null,
)

@Serializable
data class SubsonicStructuredLyric(
    @SerialName("displayArtist") val displayArtist: String? = null,
    @SerialName("displayTitle") val displayTitle: String? = null,
    val lang: String? = null,
    val offset: Int? = null,
    val synced: Boolean? = null,
    val line: List<SubsonicLyricLine> = emptyList(),
)

@Serializable
data class SubsonicLyricLine(
    val start: Int? = null,
    val end: Int? = null,
    val value: String? = null,
)

@Serializable
data class SubsonicError(
    val code: Int,
    val message: String,
)

// P0-28: OpenSubsonic getAlbumInfo2 payload (album overview/notes).
@Serializable
data class SubsonicAlbumInfo(
    val notes: String? = null,
    val musicBrainzId: String? = null,
    val lastFmUrl: String? = null,
)

// --- Albums ---

@Serializable
data class SubsonicAlbumList2(
    val album: List<SubsonicAlbum> = emptyList(),
)

@Serializable
data class SubsonicAlbum(
    val id: String,
    val name: String,
    val artist: String,
    @SerialName("artistId") val artistId: String? = null,
    @SerialName("songCount") val songCount: Int = 0,
    val duration: Int = 0,
    val year: Int? = null,
    val genre: String? = null,
    @SerialName("coverArt") val coverArt: String? = null,
    val created: String? = null,
    val starred: String? = null,
    @SerialName("userRating") val userRating: Int? = null,
    val song: List<SubsonicSong> = emptyList(),
)

// --- Songs ---

@Serializable
data class SubsonicSong(
    val id: String,
    val title: String,
    val artist: String,
    @SerialName("artistId") val artistId: String? = null,
    val album: String,
    @SerialName("albumId") val albumId: String? = null,
    val track: Int? = null,
    @SerialName("discNumber") val discNumber: Int? = null,
    val duration: Int = 0,
    val year: Int? = null,
    val genre: String? = null,
    val bitrate: Int? = null,
    @SerialName("sampleRate") val sampleRate: Int? = null,
    val size: Long? = null,
    @SerialName("coverArt") val coverArt: String? = null,
    val path: String? = null,
    @SerialName("playCount") val playCount: Int = 0,
    /** P1-21: real field names on Navidrome are bitRate/samplingRate. */
    @SerialName("bitRate") val bitRate: Int? = null,
    @SerialName("samplingRate") val samplingRate: Int? = null,
    @SerialName("channelCount") val channelCount: Int? = null,
    @SerialName("bitDepth") val bitDepth: Int? = null,
    @SerialName("suffix") val suffix: String? = null,
    @SerialName("bpm") val bpm: Int? = null,
    /** Some servers send strings, others objects — parse leniently upstream. */
    @SerialName("moods") val moods: List<JsonElement> = emptyList(),
    @SerialName("musicBrainzId") val musicBrainzId: String? = null,
    val created: String? = null,
    val starred: String? = null,
    @SerialName("contentType") val contentType: String? = null,
    /** OpenSubsonic user rating (0–5), present on Navidrome. */
    @SerialName("userRating") val userRating: Int? = null,
)

// --- Artists ---

@Serializable
data class SubsonicArtists(
    val index: List<SubsonicArtistIndex> = emptyList(),
)

@Serializable
data class SubsonicArtistIndex(
    val name: String,
    val artist: List<SubsonicArtist> = emptyList(),
)

@Serializable
data class SubsonicArtist(
    val id: String,
    val name: String,
    @SerialName("albumCount") val albumCount: Int = 0,
    @SerialName("coverArt") val coverArt: String? = null,
    @SerialName("artistImageUrl") val artistImageUrl: String? = null,
    @SerialName("starred") val starred: String? = null,
    @SerialName("userRating") val userRating: Int? = null,
)

/** P0-57: getArtistInfo2 → similarArtist + biography. */
@Serializable
data class SubsonicArtistInfo2(
    val biography: String? = null,
    @SerialName("similarArtist") val similarArtist: List<SubsonicArtist> = emptyList(),
)

// --- Search ---

@Serializable
data class SubsonicSearchResult3(
    val song: List<SubsonicSong> = emptyList(),
    val album: List<SubsonicAlbum> = emptyList(),
    val artist: List<SubsonicArtist> = emptyList(),
)

// --- Playlists ---

@Serializable
data class SubsonicPlaylists(
    val playlist: List<SubsonicPlaylist> = emptyList(),
)

@Serializable
data class SubsonicPlaylist(
    val id: String,
    val name: String,
    val owner: String? = null,
    val public: Boolean? = null,
    @SerialName("songCount") val songCount: Int = 0,
    val duration: Int = 0,
    @SerialName("coverArt") val coverArt: String? = null,
    val comment: String? = null,
    val created: String? = null,
    val allowedUser: List<String> = emptyList(),
    val entry: List<SubsonicSong> = emptyList(),
)

// --- P1-16: play queue / bookmarks ---

@Serializable
data class SubsonicPlayQueue(
    /** Minimal DTO: some servers return only ids; full Song fields are optional. */
    val entry: List<SubsonicPlayQueueEntry> = emptyList(),
    val current: String? = null,
    /** Seconds (Subsonic contract). */
    val position: Long = 0L,
)

@Serializable
data class SubsonicPlayQueueEntry(
    val id: String,
)

@Serializable
data class SubsonicBookmarks(
    val bookmark: List<SubsonicBookmark> = emptyList(),
)

@Serializable
data class SubsonicBookmark(
    val id: String,
    /** Seconds. */
    val position: Long = 0L,
    val created: String? = null,
    val comment: String? = null,
)

// --- P1-17: radio ---

@Serializable
data class SubsonicSimilarSongs2(
    val song: List<SubsonicSong> = emptyList(),
)

@Serializable
data class SubsonicRandomSongs(
    val song: List<SubsonicSong> = emptyList(),
)

@Serializable
data class SubsonicTopSongs(
    val song: List<SubsonicSong> = emptyList(),
)

@Serializable
data class SubsonicSongsByGenre(
    val song: List<SubsonicSong> = emptyList(),
)

// --- Starred / Favorites ---

@Serializable
data class SubsonicStarred2(
    val song: List<SubsonicSong> = emptyList(),
    val album: List<SubsonicAlbum> = emptyList(),
    val artist: List<SubsonicArtist> = emptyList(),
)

// --- Genres ---

@Serializable
data class SubsonicGenres(
    val genre: List<SubsonicGenre> = emptyList(),
)

@Serializable
data class SubsonicGenre(
    val value: String,
    @SerialName("songCount") val songCount: Int = 0,
    @SerialName("albumCount") val albumCount: Int = 0,
)

// --- P1-20: administration ---

@Serializable
data class SubsonicScanStatus(
    val scanning: Boolean = false,
    val count: Long = 0L,
    @SerialName("lastScan") val lastScan: String? = null,
)

@Serializable
data class SubsonicMusicFolders(
    @SerialName("musicFolder") val musicFolder: List<SubsonicMusicFolder> = emptyList(),
)

@Serializable
data class SubsonicMusicFolder(
    @Serializable(with = FlexibleIdSerializer::class) val id: String,
    val name: String? = null,
)

@Serializable
data class SubsonicShares(
    @SerialName("share") val share: List<SubsonicShare> = emptyList(),
)

@Serializable
data class SubsonicShare(
    val id: String,
    val url: String? = null,
    val description: String? = null,
    val created: String? = null,
    val expires: String? = null,
    @SerialName("entry") val entry: List<SubsonicShareEntry> = emptyList(),
)

@Serializable
data class SubsonicShareEntry(
    val id: String,
)


