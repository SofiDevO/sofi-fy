package com.sofi.music.provider.api

/**
 * P1-17 — radio seed. Ids are COMPOSITE domain ids (`NAVIDROME_…`,
 * `JELLYFIN_…`), matching [com.sofi.music.core.model.Song.id]; providers
 * strip their prefix before calling the server. [name] is the display name
 * the server needs when it can't address by id (Navidrome `getTopSongs`
 * by artist name, Jellyfin `MusicGenres/{name}/InstantMix`).
 */
sealed interface RadioSeed {
    data class Song(val songId: String, val artistName: String? = null) : RadioSeed
    data class Album(val albumId: String) : RadioSeed
    data class Artist(val artistId: String, val name: String) : RadioSeed
    data class Genre(val name: String) : RadioSeed
}
