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
    const val AUTH = "auth"
    const val HOME = "home"
    const val HOME_LAYOUT = "home_layout"
    const val LIBRARY = "library"
    const val SEE_ALL = "see_all/{type}"
    const val ALBUM_DETAIL = "album/{albumId}"
    const val ARTIST_DETAIL = "artist/{artistId}"
    const val SEARCH = "search"
    const val NOW_PLAYING = "now_playing"
    const val DOWNLOADS = "downloads"
    const val FAVORITES = "favorites"
    const val PLAYLISTS = "playlists"
    const val PLAYLIST_DETAIL = "playlist/{playlistId}"
    const val SETTINGS = "settings"

    fun album(albumId: String) = "album/$albumId"
    fun artist(artistId: String) = "artist/$artistId"
    fun playlist(playlistId: String) = "playlist/$playlistId"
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
