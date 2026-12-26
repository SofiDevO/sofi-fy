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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalHazeState
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.designsystem.theme.NavigationMode
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.sofi.music.core.media.PlayerHolder
import com.sofi.music.feature.auth.AddMusicScreen
import com.sofi.music.feature.auth.AuthRoute
import com.sofi.music.feature.downloads.DownloadSheet
import com.sofi.music.feature.downloads.DownloadSheetViewModel
import com.sofi.music.feature.downloads.DownloadsScreen
import com.sofi.music.feature.favorites.FavoritesScreen
import com.sofi.music.feature.home.HomeLayoutScreen
import com.sofi.music.feature.home.HomeScreen
import com.sofi.music.feature.jam.JamScreen
import com.sofi.music.feature.home.SeeAllScreen
import com.sofi.music.feature.library.AlbumDetailScreen
import com.sofi.music.feature.library.ArtistDetailScreen
import com.sofi.music.feature.library.GenreDetailScreen
import com.sofi.music.feature.library.LibraryScreen
import com.sofi.music.feature.library.SearchScreen
import com.sofi.music.feature.player.MiniPlayer
import com.sofi.music.feature.player.NowPlayingScreen
import com.sofi.music.feature.playlists.PlaylistDetailScreen
import com.sofi.music.feature.playlists.PlaylistsScreen
import com.sofi.music.feature.settings.LicensesScreen
import com.sofi.music.feature.settings.ServerSettingsScreen
import com.sofi.music.feature.settings.SettingsScreen
import com.sofi.music.navigation.TopLevelDestination
import com.sofi.music.navigation.Routes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicApp(
    holder: PlayerHolder,
    authenticated: Boolean = false,
    openPlayerOnStart: Boolean = false,
    onOpenPlayerConsumed: () -> Unit = {},
    jamAvailable: Boolean = false,
) {
    // First screen is always Home. When no providers are configured,
    // Home shows an "Add music +" button that opens AddMusicScreen.
    val startDestination = remember { Routes.HOME }
    val navController = rememberNavController()
    val adaptive = LocalAdaptiveLayout.current
    LaunchedEffect(adaptive) {
        if (BuildConfig.DEBUG) {
            android.util.Log.d(
                "AdaptiveLayout",
                "${adaptive.widthDp}x${adaptive.heightDp} landscape=${adaptive.isLandscape} " +
                    "width=${adaptive.widthSize} height=${adaptive.heightSize} " +
                    "nav=${adaptive.navigationMode} pane=${adaptive.paneMode} gutter=${adaptive.gutter}",
            )
        }
    }

    LaunchedEffect(openPlayerOnStart, authenticated) {
        if (openPlayerOnStart && authenticated) {
            navController.navigate(Routes.NOW_PLAYING) { launchSingleTop = true }
            onOpenPlayerConsumed()
        }
    }
    // Real backdrop blur source (Haze): the nav content is blurred behind the
    // floating mini player and bottom bar. blurEnabled = true is what turns on
    // the RenderScript fallback on API < 31 (Android 10/11); on 31+ Haze uses
    // RenderEffect anyway.
    val hazeState = rememberHazeState(blurEnabled = true)
    val downloadSheetVm: DownloadSheetViewModel = hiltViewModel()
    val downloadSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val topLevelRoutes = TopLevelDestination.entries.map { it.route }.toSet()
    val activeTopLevelRoute = currentDestination?.hierarchy?.firstNotNullOfOrNull { destination ->
        destination.route?.takeIf { it in topLevelRoutes }
    }
    var selectedTopLevelRoute by rememberSaveable { mutableStateOf(Routes.HOME) }
    LaunchedEffect(activeTopLevelRoute) {
        activeTopLevelRoute?.let { selectedTopLevelRoute = it }
    }
    val currentRoute = currentDestination?.route.orEmpty()
    val showDetailBottomBar = currentRoute.startsWith("album/") || currentRoute.startsWith("artist/")
    val useRail = adaptive.navigationMode != NavigationMode.BOTTOM_BAR
    val showBottomBar = !useRail && (activeTopLevelRoute != null || showDetailBottomBar)

    val nowPlaying by holder.nowPlaying.collectAsStateWithLifecycle()
    val isPlaying by holder.isPlaying.collectAsStateWithLifecycle()
    val queueSize by holder.queue.collectAsStateWithLifecycle()
    val onAuthScreen = currentDestination?.hierarchy?.any { it.route == Routes.AUTH } == true
    val onNowPlaying = currentDestination?.route == Routes.NOW_PLAYING
    // The Jam screen has its own host playback card; hiding the floating
    // mini player here keeps the full Jam UI visible instead of covering
    // its bottom controls (join button, permissions, guest add/search).
    val onJamScreen = currentDestination?.route == Routes.JAM

    // Only show the mini player when there's an active playback session
    // (media items loaded), not just a stale nowPlaying reference.
    val hasActivePlayback = nowPlaying != null && queueSize.isNotEmpty()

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

    val hasMiniPlayer = hasActivePlayback && !onNowPlaying && !onJamScreen
    // Keeps the last scroll item above the floating player/nav overlay.
    // Rail mode: only the compact mini player sits at the bottom.
    val bottomPadding = if (useRail) {
        if (hasMiniPlayer) 68.dp else 0.dp
    } else {
        when {
            hasMiniPlayer && showBottomBar -> 196.dp
            hasMiniPlayer -> 104.dp
            showBottomBar -> 122.dp
            else -> 0.dp
        }
    }

    AuroraBackground {
        CompositionLocalProvider(
            LocalPlayerBottomPadding provides bottomPadding,
            LocalHazeState provides hazeState,
        ) {
        val navHostContent: @Composable () -> Unit = {
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState),
            ) {
                composable(
                    route = Routes.AUTH,
                    arguments = listOf(
                        androidx.navigation.navArgument("providerType") {
                            type = androidx.navigation.NavType.StringType
                            nullable = true
                        },
                    ),
                ) { navBackStackEntry ->
                    // Use the route's own NavBackStackEntry, not the global one.
                    val providerType = navBackStackEntry.arguments?.getString("providerType")
                    AuthRoute(
                        onConnected = {
                            // Return to the existing Home instead of stacking a
                            // second one (add-server starts from Settings).
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.HOME) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        providerType = providerType,
                    )
                }

                composable(Routes.ADD_MUSIC) {
                    AddMusicScreen(
                        onAddServer = { type ->
                            navController.navigate(Routes.auth(type.name)) {
                                popUpTo(Routes.ADD_MUSIC) { inclusive = true }
                            }
                        },
                        onSkip = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.ADD_MUSIC) { inclusive = true }
                            }
                        },
                    )
                }

                composable(Routes.HOME) {
                    HomeScreen(
                        onAlbumClick = { albumId -> navController.navigate(Routes.album(albumId)) },
                        onArtistClick = { artistId -> navController.navigate(Routes.artist(artistId)) },
                        onSearch = { navController.navigate(Routes.SEARCH) },
                        onSeeAll = { type -> navController.navigate(Routes.seeAll(type)) },
                        onPlaylistClick = { id -> navController.navigate(Routes.playlist(id)) },
                        onDownloadSong = { song -> downloadSheetVm.openSong(song.id) },
                        onDownloadAlbum = { albumId -> downloadSheetVm.openAlbum(albumId, "", "") },
                        onGenreClick = { genre -> navController.navigate(Routes.genre(genre.name)) },
                        onAddMusic = { navController.navigate(Routes.ADD_MUSIC) },
                    )
                }

                composable(Routes.HOME_LAYOUT) {
                    HomeLayoutScreen(onBack = { navController.popBackStack() })
                }

                composable(Routes.LIBRARY) {
                    LibraryScreen(
                        onBack = { navController.popBackStack() },
                        onAlbumClick = { albumId -> navController.navigate(Routes.album(albumId)) },
                        onArtistClick = { artistId -> navController.navigate(Routes.artist(artistId)) },
                        onDownloadsClick = { navController.navigate(Routes.DOWNLOADS) },
                        onPlaylistsClick = { navController.navigate(Routes.PLAYLISTS) },
                        onDownloadSong = { song -> downloadSheetVm.openSong(song.id) },
                        onDownloadAlbum = { albumId -> downloadSheetVm.openAlbum(albumId, "", "") },
                        onGenreClick = { genreName -> navController.navigate(Routes.genre(genreName)) },
                    )
                }

                composable(Routes.SEARCH) {
                    SearchScreen(
                        onBack = { navController.popBackStack() },
                        onAlbumClick = { albumId -> navController.navigate(Routes.album(albumId)) },
                        onArtistClick = { artistId -> navController.navigate(Routes.artist(artistId)) },
                        onPlaylistClick = { id -> navController.navigate(Routes.playlist(id)) },
                    )
                }

                composable(Routes.NOW_PLAYING) {
                    NowPlayingScreen(
                        onBack = { navController.popBackStack() },
                        onArtistClick = { artistId -> navController.navigate(Routes.artist(artistId)) },
                        onAlbumClick = { albumId -> navController.navigate(Routes.album(albumId)) },
                        onDownloadSong = { trackId -> downloadSheetVm.openSong(trackId) },
                        onOpenJam = if (jamAvailable) {
                            { navController.navigate(Routes.JAM) }
                        } else {
                            null
                        },
                    )
                }

                composable(Routes.JAM) {
                    JamScreen(onBack = { navController.popBackStack() })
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
                        onAlbumClick = { id -> navController.navigate(Routes.album(id)) },
                        onArtistClick = { id -> navController.navigate(Routes.artist(id)) },
                    )
                }

                composable(
                    route = Routes.GENRE_DETAIL,
                    arguments = listOf(navArgument("genreName") { nullable = false }),
                ) {
                    GenreDetailScreen(
                        onBack = { navController.popBackStack() },
                        onAlbumClick = { id -> navController.navigate(Routes.album(id)) },
                        onArtistClick = { id -> navController.navigate(Routes.artist(id)) },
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
                        onArtistClick = { id -> navController.navigate(Routes.artist(id)) },
                        onDownloadSong = downloadSheetVm::openSong,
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

                composable(route = Routes.SEE_ALL) { navBackStackEntry ->
                    SeeAllScreen(
                        navController = navController,
                        entry = navBackStackEntry,
                        onAlbumClick = { albumId -> navController.navigate(Routes.album(albumId)) },
                        onArtistClick = { artistId -> navController.navigate(Routes.artist(artistId)) },
                        onPlaylistClick = { id -> navController.navigate(Routes.playlist(id)) },
                        onDownloadSong = { song -> downloadSheetVm.openSong(song.id) },
                        onDownloadAlbum = { albumId -> downloadSheetVm.openAlbum(albumId, "", "") },
                    )
                }

                composable(Routes.PLAYLISTS) {
                    PlaylistsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenPlaylist = { id -> navController.navigate(Routes.playlist(id)) },
                        onDownloadPlaylist = { id, name -> downloadSheetVm.openPlaylist(id, name) },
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
                        onDownloadSong = downloadSheetVm::openSong,
                        onDownloadPlaylist = { id, name -> downloadSheetVm.openPlaylist(id, name) },
                        onAlbumClick = { id -> navController.navigate(Routes.album(id)) },
                        onArtistClick = { id -> navController.navigate(Routes.artist(id)) },
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenHomeLayout = { navController.navigate(Routes.HOME_LAYOUT) },
                        onOpenServerSettings = { navController.navigate(Routes.SERVER_SETTINGS) },
                        onOpenLicenses = { navController.navigate(Routes.LICENSES) },
                        onOpenDownloads = { navController.navigate(Routes.DOWNLOADS) },
                        onOpenJam = if (jamAvailable) {
                            { navController.navigate(Routes.JAM) }
                        } else {
                            null
                        },
                    )
                }

                composable(Routes.SERVER_SETTINGS) {
                    ServerSettingsScreen(
                        onBack = { navController.popBackStack() },
                        onAddServer = { navController.navigate(Routes.ADD_MUSIC) },
                    )
                }

                // Open-source licenses of every dependency.
                composable(Routes.LICENSES) {
                    LicensesScreen(onBack = { navController.popBackStack() })
                }
            }

        }

        Box(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                Row(modifier = Modifier.fillMaxSize()) {
                    AdaptiveNavigationRail(
                        currentRoute = activeTopLevelRoute ?: selectedTopLevelRoute,
                        onNavigate = { route -> navigateTab(navController, route) },
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        navHostContent()
                        // Rail mode: compact mini player only. It stays a
                        // sibling of the haze source, as in portrait.
                        if (hasMiniPlayer && !onAuthScreen) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.navigationBars)
                                    .padding(bottom = 8.dp),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                MiniPlayer(onExpand = { navController.navigate(Routes.NOW_PLAYING) })
                            }
                        }
                    }
                }
            } else {
                navHostContent()
                // ---- Portrait: mini player + floating glass bottom nav ----
                AnimatedVisibility(
                    visible = !onAuthScreen,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (hasMiniPlayer) {
                            MiniPlayer(
                                onExpand = { navController.navigate(Routes.NOW_PLAYING) },
                                // Snug against the bottom bar: the bar adds its own
                                // top padding (6 dp total between both pills).
                                modifier = Modifier.padding(bottom = 2.dp),
                            )
                        }
                        if (showBottomBar) {
                            GlassBottomBar(
                                currentRoute = activeTopLevelRoute ?: selectedTopLevelRoute,
                                onNavigate = { route -> navigateTab(navController, route) },
                            )
                        }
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
}

private fun navigateTab(
    navController: androidx.navigation.NavHostController,
    route: String,
) {
    navController.navigate(route) {
        // HOME is the real root once auth is popped. Every bottom-bar item
        // must land on its section's root screen: pop everything above HOME
        // and do NOT save/restore state, otherwise the previously stacked
        // detail screens are restored instead of the root.
        popUpTo(Routes.HOME) { saveState = false }
        launchSingleTop = true
        restoreState = false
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
        blurBackdrop = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopLevelDestination.entries.forEach { dest ->
                val selected = currentRoute == dest.route
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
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




/** Vertical navigation rail used in landscape and on wide screens. */
@Composable
private fun AdaptiveNavigationRail(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
) {
    val accent = LocalAccent.current
    val colors = LocalBaseThemeColors.current
    GlassSurface(
        style = GlassPresets.Sheet,
        blurBackdrop = true,
        modifier = Modifier
            .fillMaxHeight()
            .width(84.dp)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(vertical = 8.dp, horizontal = 6.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TopLevelDestination.entries.forEach { dest ->
                val selected = currentRoute == dest.route
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent)
                        .clickable { onNavigate(dest.route) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = dest.icon,
                        contentDescription = dest.label,
                        tint = if (selected) accent else colors.textSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        dest.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) accent else colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
