package com.sofi.music.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

object Routes {
    const val AUTH = "auth?providerType={providerType}"
    const val ADD_MUSIC = "add_music"
    const val HOME = "home"
    const val HOME_LAYOUT = "home_layout"
    const val LIBRARY = "library"
    const val SEE_ALL = "see_all/{type}"
    const val ALBUM_DETAIL = "album/{albumId}"
    const val ARTIST_DETAIL = "artist/{artistId}"
    const val GENRE_DETAIL = "genre/{genreName}"
    const val SEARCH = "search"
    const val NOW_PLAYING = "now_playing"
    const val JAM = "jam"
    const val DOWNLOADS = "downloads"
    const val FAVORITES = "favorites"
    const val PLAYLISTS = "playlists"
    const val PLAYLIST_DETAIL = "playlist/{playlistId}"
    const val SETTINGS = "settings"
    const val SERVER_SETTINGS = "server_settings"
    const val LICENSES = "licenses"

    fun album(albumId: String) = "album/$albumId"
    fun artist(artistId: String) = "artist/$artistId"
    fun genre(genreName: String) = "genre/" + android.net.Uri.encode(genreName)
    fun playlist(playlistId: String) = "playlist/$playlistId"
    fun auth(providerType: String) = "auth?providerType=$providerType"

    /** Every "Ver más ›" opens the dedicated full list for its section. */
    fun seeAll(sectionType: com.sofi.music.core.model.HomeSectionType): String =
        when (sectionType) {
            com.sofi.music.core.model.HomeSectionType.FAVORITE_ALBUMS,
            com.sofi.music.core.model.HomeSectionType.FEATURED,
            -> "see_all/albums"
            com.sofi.music.core.model.HomeSectionType.RECENTLY_ADDED -> "see_all/recently_added"
            com.sofi.music.core.model.HomeSectionType.FAVORITE_ARTISTS -> "see_all/artists"
            com.sofi.music.core.model.HomeSectionType.RANDOM_ARTISTS -> "see_all/random_artists"
            com.sofi.music.core.model.HomeSectionType.PLAYLISTS -> "see_all/playlists"
            com.sofi.music.core.model.HomeSectionType.TOP_SONGS -> "see_all/top_songs"
            com.sofi.music.core.model.HomeSectionType.RECENTLY_PLAYED -> "see_all/recently_played"
            com.sofi.music.core.model.HomeSectionType.RANDOM_ALBUMS -> "see_all/random_albums"
            com.sofi.music.core.model.HomeSectionType.FAVORITE_SONGS -> "see_all/favorite_songs"
            com.sofi.music.core.model.HomeSectionType.TOP_RATED -> "see_all/top_rated"
            com.sofi.music.core.model.HomeSectionType.RECOMMENDED -> "see_all/recommended"
            com.sofi.music.core.model.HomeSectionType.SMART_PLAYLISTS -> "see_all/smart_playlists"
            else -> "see_all/albums"
        }
}

enum class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    HOME(Routes.HOME, "Home", Icons.Default.Home),
    LIBRARY(Routes.LIBRARY, "Library", Icons.Default.LibraryMusic),
    SEARCH(Routes.SEARCH, "Search", Icons.Default.Search),
    FAVORITES(Routes.FAVORITES, "Favorites", Icons.Default.Favorite),
    PLAYLISTS(Routes.PLAYLISTS, "Playlists", Icons.AutoMirrored.Filled.QueueMusic),
    SETTINGS(Routes.SETTINGS, "Settings", Icons.Default.Settings),
}
