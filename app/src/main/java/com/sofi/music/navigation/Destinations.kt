package com.sofi.music.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

object Routes {
    const val AUTH = "auth"
    const val HOME = "home"
    const val LIBRARY = "library"
    const val ALBUM_DETAIL = "album/{albumId}"
    const val ARTIST_DETAIL = "artist/{artistId}"
    const val SEARCH = "search"
    const val NOW_PLAYING = "now_playing"
    const val DOWNLOADS = "downloads"
    const val FAVORITES_SOON = "favorites_soon"
    const val SETTINGS_SOON = "settings_soon"

    fun album(albumId: String) = "album/$albumId"
    fun artist(artistId: String) = "artist/$artistId"
}

enum class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    HOME(Routes.HOME, "Home", Icons.Default.Home),
    LIBRARY(Routes.LIBRARY, "Library", Icons.Default.LibraryMusic),
    SEARCH(Routes.SEARCH, "Search", Icons.Default.Search),
    FAVORITES(Routes.FAVORITES_SOON, "Favorites", Icons.Default.Favorite),
    SETTINGS(Routes.SETTINGS_SOON, "Settings", Icons.Default.Settings),
}
