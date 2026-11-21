package com.sofi.music

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.runtime.DisposableEffect
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sofi.music.core.designsystem.components.GlassPresets
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.AuroraBackground
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.feature.auth.AuthRoute
import com.sofi.music.feature.home.HomeScreen
import com.sofi.music.feature.library.AlbumDetailScreen
import com.sofi.music.feature.library.ArtistDetailScreen
import com.sofi.music.feature.library.LibraryScreen
import com.sofi.music.navigation.TopLevelDestination
import com.sofi.music.navigation.Routes

@Composable
fun MusicApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val topLevelRoutes = TopLevelDestination.entries.map { it.route }.toSet()
    val showBottomBar = currentDestination?.hierarchy?.any { it.route in topLevelRoutes } == true

    AuroraBackground {
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = Routes.AUTH,
                modifier = Modifier.fillMaxSize(),
            ) {
                composable(Routes.AUTH) {
                    AuthRoute(onConnected = {
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.AUTH) { inclusive = true }
                        }
                    })
                }

                composable(Routes.HOME) {
                    HomeScreen(
                        onAlbumClick = { albumId -> navController.navigate(Routes.album(albumId)) },
                        onSeeAllAlbums = {
                            navController.navigate(Routes.LIBRARY) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                            }
                        },
                    )
                }

                composable(Routes.LIBRARY) {
                    LibraryScreen(
                        onAlbumClick = { albumId -> navController.navigate(Routes.album(albumId)) },
                        onArtistClick = { artistId -> navController.navigate(Routes.artist(artistId)) },
                    )
                }

                composable(
                    route = Routes.ALBUM_DETAIL,
                    arguments = listOf(navArgument("albumId") { nullable = false }),
                ) {
                    AlbumDetailScreen(
                        albumId = backStackEntry?.arguments?.getString("albumId").orEmpty(),
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(
                    route = Routes.ARTIST_DETAIL,
                    arguments = listOf(navArgument("artistId") { nullable = false }),
                ) {
                    ArtistDetailScreen(
                        onBack = { navController.popBackStack() },
                        onAlbumClick = { albumId -> navController.navigate(Routes.album(albumId)) },
                    )
                }

                composable(Routes.SEARCH_SOON) {
                    SoonScreen("Search", "Global search arrives with the player in Fase 3")
                }
                composable(Routes.FAVORITES_SOON) {
                    SoonScreen("Favorites", "Favorites view arrives in Fase 5")
                }
                composable(Routes.SETTINGS_SOON) {
                    SoonScreen("Settings", "Personalization arrives in Fase 7")
                }
            }

            // ---- Floating glass bottom nav pill (approved mockups pattern) ----
            AnimatedVisibility(
                visible = showBottomBar,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 10.dp),
            ) {
                GlassBottomBar(
                    currentRoute = currentDestination?.hierarchy
                        ?.first { dest -> topLevelRoutes.contains(dest.route) }
                        ?.route,
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun GlassBottomBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
) {
    val accent = LocalAccent.current
    GlassSurface(
        style = GlassPresets.Pill,
        modifier = Modifier.padding(horizontal = 24.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopLevelDestination.entries.forEach { dest ->
                val selected = currentRoute == dest.route
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 46.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (selected) accent.copy(alpha = 0.22f) else Color.Transparent,
                        )
                        .clickable { onNavigate(dest.route) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = dest.icon,
                        contentDescription = dest.label,
                        tint = if (selected) accent else Color(0xFF8B949E),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SoonScreen(title: String, subtitle: String) {
    androidx.compose.material3.Scaffold(
        topBar = {
            androidx.compose.material3.CenterAlignedTopAppBar(
                title = { androidx.compose.material3.Text(title) },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Text(
                text = subtitle,
                color = Color(0xFF8B949E),
                style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
