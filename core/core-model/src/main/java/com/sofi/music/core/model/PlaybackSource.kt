package com.sofi.music.core.model

/** Origin discriminator for the single playback entry point. */
enum class PlaybackSource {
    SONG_CLICK,      // play this one song (queue = related context if provided)
    ALBUM,           // play album tracklist from index
    PLAYLIST,        // play playlist from index
    GENRE,           // filtered song list
    SEARCH,          // result list
    RECENTS,         // top/recent rows on home
    QUEUE_TAP,       // tap inside the queue sheet (no re-seed)
    RESTORE,         // restored session — enqueue WITHOUT autoplay
    FAVORITES,       // favorite songs list rows on home
    ARTIST,          // artist discography playback
    TOP_RATED,       // top-rated songs list rows on home
    RADIO,           // Generated mix (radio/autoplay)
    JAM,             // LAN Jam shared queue / experimental guest sync
}
