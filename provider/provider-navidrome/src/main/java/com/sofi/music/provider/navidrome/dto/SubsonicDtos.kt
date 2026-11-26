package com.sofi.music.provider.navidrome.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SubsonicResponse(
    @SerialName("subsonic-response")
    val subsonicResponse: SubsonicResponseBody,
)

@Serializable
data class SubsonicResponseBody(
    val status: String,
    val version: String,
    val error: SubsonicError? = null,
    val albumList2: SubsonicAlbumList2? = null,
    val album: SubsonicAlbum? = null,
    val song: SubsonicSong? = null,
    val searchResult3: SubsonicSearchResult3? = null,
    val playlists: SubsonicPlaylists? = null,
    val playlist: SubsonicPlaylist? = null,
    val starred2: SubsonicStarred2? = null,
    val artists: SubsonicArtists? = null,
    val artist: SubsonicArtist? = null,
    val artistInfo2: SubsonicArtistInfo2? = null,
    val genres: SubsonicGenres? = null,
    val albumInfo: SubsonicAlbumInfo? = null,
    @SerialName("lyricsList") val lyricsList: SubsonicLyricsList? = null,
)

@Serializable
data class SubsonicLyricsList(
    @SerialName("structuredLyrics")
    val structuredLyrics: List<SubsonicStructuredLyric> = emptyList(),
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
