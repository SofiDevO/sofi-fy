package com.sofi.music

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.hilt.navigation.compose.hiltViewModel
import com.sofi.music.core.designsystem.components.GlassPresets
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.AuroraBackground
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.media.PlayerHolder
import com.sofi.music.feature.auth.AuthRoute
import com.sofi.music.feature.downloads.DownloadSheet
import com.sofi.music.feature.downloads.DownloadSheetViewModel
import com.sofi.music.feature.downloads.DownloadsScreen
import com.sofi.music.feature.favorites.FavoritesScreen
import com.sofi.music.feature.home.HomeScreen
import com.sofi.music.feature.library.AlbumDetailScreen
import com.sofi.music.feature.library.ArtistDetailScreen
import com.sofi.music.feature.library.LibraryScreen
import com.sofi.music.feature.library.SearchScreen
import com.sofi.music.feature.player.MiniPlayer
import com.sofi.music.feature.player.NowPlayingScreen
import com.sofi.music.feature.playlists.PlaylistDetailScreen
import com.sofi.music.feature.playlists.PlaylistsScreen
import com.sofi.music.navigation.TopLevelDestination
import com.sofi.music.navigation.Routes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicApp(holder: PlayerHolder) {
    val navController = rememberNavController()
    val downloadSheetVm: DownloadSheetViewModel = hiltViewModel()
    val downloadSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val topLevelRoutes = TopLevelDestination.entries.map { it.route }.toSet()
    val showBottomBar = currentDestination?.hierarchy?.any {
        it.route in topLevelRoutes
    } == true

    val nowPlaying by holder.nowPlaying.collectAsStateWithLifecycle()
    val isPlaying by holder.isPlaying.collectAsStateWithLifecycle()
    val onAuthScreen = currentDestination?.hierarchy?.any { it.route == Routes.AUTH } == true
    val onNowPlaying = currentDestination?.route == Routes.NOW_PLAYING

    // POST_NOTIFICATIONS: contextual request on first real playback (API 33+)
    val context = LocalContext.current
    var askedOnce by remember { mutableStateOf(false) }
    val notificationsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(isPlaying, askedOnce) {
        if (isPlaying && !askedOnce && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            askedOnce = true
            notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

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
                        onSeeAllAlbums = { navigateTab(navController, Routes.LIBRARY) },
                    )
                }

                composable(Routes.LIBRARY) {
                    LibraryScreen(
                        onAlbumClick = { albumId -> navController.navigate(Routes.album(albumId)) },
                        onArtistClick = { artistId -> navController.navigate(Routes.artist(artistId)) },
                        onDownloadsClick = { navController.navigate(Routes.DOWNLOADS) },
                        onPlaylistsClick = { navController.navigate(Routes.PLAYLISTS) },
                    )
                }

                composable(Routes.SEARCH) {
                    SearchScreen(
                        onBack = { navController.popBackStack() },
                        onAlbumClick = { albumId -> navController.navigate(Routes.album(albumId)) },
                    )
                }

                composable(Routes.NOW_PLAYING) {
                    NowPlayingScreen(onBack = { navController.popBackStack() })
                }

                composable(
                    route = Routes.ALBUM_DETAIL,
                    arguments = listOf(navArgument("albumId") { nullable = false }),
                ) {
                    val albumId = backStackEntry?.arguments?.getString("albumId").orEmpty()
                    AlbumDetailScreen(
                        albumId = albumId,
                        onBack = { navController.popBackStack() },
                        onDownloadAlbum = { downloadSheetVm.openAlbum(albumId, "", "") },
                        onDownloadSong = downloadSheetVm::openSong,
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

                composable(Routes.DOWNLOADS) {
                    DownloadsScreen(onBack = { navController.popBackStack() })
                }

                composable(Routes.FAVORITES) {
                    FavoritesScreen(
                        onBack = { navController.popBackStack() },
                        onOpenAlbum = { albumId -> navController.navigate(Routes.album(albumId)) },
                        onOpenArtist = { artistId -> navController.navigate(Routes.artist(artistId)) },
                    )
                }

                composable(Routes.PLAYLISTS) {
                    PlaylistsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenPlaylist = { id -> navController.navigate(Routes.playlist(id)) },
                    )
                }

                composable(
                    route = Routes.PLAYLIST_DETAIL,
                    arguments = listOf(navArgument("playlistId") { nullable = false }),
                ) {
                    val playlistId = backStackEntry?.arguments?.getString("playlistId").orEmpty()
                    PlaylistDetailScreen(
                        playlistId = playlistId,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(Routes.SETTINGS_SOON) {
                    SoonScreen("Settings", "Personalization arrives in Fase 7")
                }
            }

            // ---- Mini player + floating glass bottom nav ----
            AnimatedVisibility(
                visible = !onAuthScreen,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (nowPlaying != null && !onNowPlaying) {
                        MiniPlayer(
                            onExpand = { navController.navigate(Routes.NOW_PLAYING) },
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    if (showBottomBar) {
                        GlassBottomBar(
                            currentRoute = currentDestination?.hierarchy
                                ?.first { dest -> topLevelRoutes.contains(dest.route) }
                                ?.route,
                            onNavigate = { route -> navigateTab(navController, route) },
                        )
                    }
                }
            }

            // ---- Download sheet (shared by every download entry point) ----
            DownloadSheet(
                viewModel = downloadSheetVm,
                onDismiss = downloadSheetVm::dismiss,
                sheetState = downloadSheetState,
            )
        }
    }
}

private fun navigateTab(
    navController: androidx.navigation.NavHostController,
    route: String,
) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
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
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
