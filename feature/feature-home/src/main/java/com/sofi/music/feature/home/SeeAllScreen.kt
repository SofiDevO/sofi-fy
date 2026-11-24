package com.sofi.music.feature.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.sofi.music.core.model.HomeSectionType

/** Screen shown when the user taps "Ver más ›" on a Home section.
 * Displays the full content of that section (all albums, all artists, etc.)
 * instead of navigating to the generic Library screen.
 *
 * Route: see_all/{type} where type is a HomeSectionType string.
 */
@Composable
fun SeeAllScreen(
    navController: NavHostController,
    entry: NavBackStackEntry?,
) {
    val entrySafe = entry ?: return
    val routePath = entrySafe.destination.route
    val type = when {
        routePath != null && routePath.contains("/albums") -> HomeSectionType.FAVORITE_ALBUMS
        routePath != null && routePath.contains("/artists") -> HomeSectionType.FAVORITE_ARTISTS
        routePath != null && routePath.contains("/recently_added") -> HomeSectionType.RECENTLY_ADDED
        routePath != null && routePath.contains("/playlists") -> HomeSectionType.PLAYLISTS
        routePath != null && routePath.contains("/top_songs") -> HomeSectionType.TOP_SONGS
        routePath != null && routePath.contains("/recently_played") -> HomeSectionType.RECENTLY_PLAYED
        else -> HomeSectionType.FAVORITE_ALBUMS
    }

    Column(
        modifier = Modifier,
    ) {
        Text(
            text = "Ver más - ${type.title}",
            style = MaterialTheme.typography.titleLarge,
        )
        IconButton(onClick = { navController.popBackStack() }) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
        }
        Text(
            text = "Sección: ${type.title}",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}