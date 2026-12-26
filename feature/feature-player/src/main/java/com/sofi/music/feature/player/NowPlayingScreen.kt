package com.sofi.music.feature.player

import com.sofi.music.core.ui.jam.rememberJamAddAction
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.NeonBorder
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalAnimationsEnabled
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.feature.lyrics.LyricsScreen
import com.sofi.music.feature.share.ShareSheet
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen(
    onBack: () -> Unit,
    onArtistClick: (String) -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
    onDownloadSong: (String) -> Unit = {},
    onOpenJam: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val track by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val shuffle by viewModel.shuffleEnabled.collectAsStateWithLifecycle()
    val repeat by viewModel.repeatMode.collectAsStateWithLifecycle()
    val downloadInfos by viewModel.downloadInfos.collectAsStateWithLifecycle()
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    // Slightly lightened accent: the raw artwork color can be too dark to
    // read over the player's dark backdrop.
    val vividAccent = remember(accent) { lerp(accent, Color.White, 0.18f) }

    var showQueue by remember { mutableStateOf(false) }
    val queueSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showLyrics by remember { mutableStateOf(false) }
    val lyricsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showShare by remember { mutableStateOf(false) }
    val shareSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showTechInfo by remember { mutableStateOf(false) }
    val audioMetadata by viewModel.audioMetadata.collectAsStateWithLifecycle()
    var showArtworkActions by remember { mutableStateOf(false) }
    // Playlist picker opened from the artwork action sheet.
    var addSongTarget by remember { mutableStateOf<PlayableTrack?>(null) }
    // The sheet clears its target on dismiss; the dialog keeps its own.
    var createSongTarget by remember { mutableStateOf<PlayableTrack?>(null) }
    // Radio confirmation — never replaces the queue silently.
    var radioSeed by remember { mutableStateOf<PlayableTrack?>(null) }
    var radioFailed by remember { mutableStateOf(false) }
    val radioScope = rememberCoroutineScope()
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()

    val current = track ?: run { onBack(); return }

    // Long-press menu state lives here (not inside the sheet) so the kebab
    // button next to the rating opens the exact same menu.
    val artworkFav by viewModel.observeFavorite(current.trackId).collectAsStateWithLifecycle(initialValue = false)
    val artworkActions = listOfNotNull(
        rememberJamAddAction(current.trackId),
        // These two replaced the top-bar buttons removed above.
        com.sofi.music.core.designsystem.components.SheetAction(
            "Ver cola",
            Icons.AutoMirrored.Filled.QueueMusic,
        ) {
            showArtworkActions = false
            showQueue = true
        },
        com.sofi.music.core.designsystem.components.SheetAction(
            "Agregar a playlist",
            Icons.AutoMirrored.Filled.QueueMusic,
        ) {
            showArtworkActions = false
            addSongTarget = current
        },
        com.sofi.music.core.designsystem.components.SheetAction(
            if (downloadInfos[current.trackId]?.kind == com.sofi.music.core.model.DownloadKind.PERMANENT)
                "Eliminar descarga" else "Descargar",
            Icons.Default.Download,
        ) { onDownloadSong(current.trackId) },
        com.sofi.music.core.designsystem.components.SheetAction(
            if (artworkFav) "Quitar de favoritos" else "Añadir a favoritos",
            if (artworkFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            tint = FavoriteRed,
        ) {
            showArtworkActions = false
            viewModel.toggleFavorite(current.trackId, !artworkFav)
        },
        com.sofi.music.core.designsystem.components.SheetAction(
            "Iniciar radio",
            Icons.Default.Radio,
        ) {
            showArtworkActions = false
            radioSeed = current
        },
        com.sofi.music.core.designsystem.components.SheetAction(
            "Ir al álbum",
            Icons.Default.Album,
            enabled = current.albumId != null,
        ) { current.albumId?.let(onAlbumClick) },
        com.sofi.music.core.designsystem.components.SheetAction(
            "Ir al artista",
            Icons.Default.Person,
            enabled = current.artistId != null,
        ) { current.artistId?.let(onArtistClick) },
        com.sofi.music.core.designsystem.components.SheetAction(
            "Compartir",
            Icons.Default.Share,
        ) { showShare = true },
        onOpenJam?.let { openJam ->
            com.sofi.music.core.designsystem.components.SheetAction(
                "Jam LAN",
                Icons.Default.Groups,
            ) {
                showArtworkActions = false
                openJam()
            }
        },
        com.sofi.music.core.designsystem.components.SheetAction(
            "Letra",
            Icons.AutoMirrored.Filled.MenuBook,
        ) {
            showArtworkActions = false
            showLyrics = true
        },
        com.sofi.music.core.designsystem.components.SheetAction(
            "Ficha técnica",
            Icons.Default.Info,
        ) {
            showArtworkActions = false
            showTechInfo = true
            viewModel.loadAudioMetadata(current.trackId)
        },
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
    ) { padding ->
      // Vertical gradient from the dark base toward the artwork accent,
      // plus a subtle glass panel behind the transport controls.
      // Drag the whole screen down to minimize the player.
      var minimizeDrag by remember { mutableFloatStateOf(0f) }
      var minimizeDragging by remember { mutableStateOf(false) }
      val minimizeThreshold = with(LocalDensity.current) { 72.dp.toPx() }
      val animationsEnabled = LocalAnimationsEnabled.current
      val minimizeTarget = if (minimizeDragging) minimizeDrag.coerceAtLeast(0f) else 0f
      // Snap without animation when animations are disabled.
      val minimizeTranslation by if (animationsEnabled) {
          animateFloatAsState(targetValue = minimizeTarget, label = "minimizeTranslation")
      } else {
          remember(minimizeTarget) { mutableFloatStateOf(minimizeTarget) }
      }
      Box(
          modifier = Modifier
              .fillMaxSize()
              .background(colors.background)
              .graphicsLayer { translationY = minimizeTranslation * 0.6f }
              .pointerInput(Unit) {
                  detectVerticalDragGestures(
                      onDragEnd = {
                          minimizeDragging = false
                          // Down past threshold minimizes; up past threshold
                          // opens the queue (discoverable, no hint needed).
                          if (minimizeDrag > minimizeThreshold) onBack()
                          else if (minimizeDrag < -minimizeThreshold) showQueue = true
                          minimizeDrag = 0f
                      },
                      onDragCancel = {
                          minimizeDragging = false
                          minimizeDrag = 0f
                      },
                  ) { change, dragAmount ->
                      change.consume()
                      minimizeDrag += dragAmount
                      minimizeDragging = true
                  }
              },
      ) {
        // ---- backdrop: blurred cover artwork + accent/dark gradient ----
        // Bitmap-level blur (works on API 29) instead of relying on the
        // artwork being visible behind a translucent scrim.
        if (current.coverArtUrl != null) {
            CoverImage(
                url = current.coverArtUrl,
                contentDescription = null,
                cornerRadius = 0,
                blurRadius = 30,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = 0.55f },
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to accent.copy(alpha = 0.15f),
                        0.15f to Color.Transparent,
                        0.45f to colors.background.copy(alpha = 0.55f),
                        0.75f to colors.background.copy(alpha = 0.92f),
                        1.0f to colors.background,
                    ),
                ),
        )

        val adaptive = LocalAdaptiveLayout.current
        val artwork: @Composable (Modifier) -> Unit = { mod ->
            Box(modifier = mod, contentAlignment = Alignment.Center) {
                CoverCarousel(
                    current = current,
                    isPlaying = isPlaying,
                    accent = vividAccent,
                    shuffleEnabled = shuffle,
                    peekNext = viewModel::peekNextTrack,
                    peekPrevious = viewModel::peekPreviousTrack,
                    onNext = viewModel::next,
                    onPrevious = viewModel::previous,
                    onClick = { showLyrics = true },
                    onLongClick = { showArtworkActions = true },
                    overlay = {
                        // Collapse chevron floating over the cover's corner.
                        GlassIconButton(
                            icon = Icons.Default.ExpandMore,
                            contentDescription = "Collapse",
                            onClick = onBack,
                            size = 38,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(top = 6.dp, start = 6.dp),
                        )
                    },
                )
            }
        }

        val details: @Composable () -> Unit = {
            // ---- title / artist / album / favorite (navigable metadata) ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MarqueeText(
                        text = current.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                    )
                    val artistLine = current.artist.takeIf {
                        it.isNotBlank() && !it.equals(current.album, ignoreCase = true)
                    }
                    if (artistLine != null) {
                        Text(
                            artistLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (current.artistId != null) vividAccent else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = (if (current.artistId != null) {
                                Modifier.clickable { onArtistClick(current.artistId!!) }
                            } else {
                                Modifier
                            }).fillMaxWidth(),
                        )
                    }
                    if (current.album.isNotBlank()) {
                        Text(
                            current.album,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (current.albumId != null) vividAccent else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = (if (current.albumId != null) {
                                Modifier.clickable { onAlbumClick(current.albumId!!) }
                            } else {
                                Modifier
                            }).fillMaxWidth(),
                        )
                    }
                }
                FavoriteButton(viewModel)
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Rating row: centered stars (the kebab moved to the bottom row).
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                RatingControl(viewModel)
            }

            Spacer(modifier = Modifier.height(14.dp))

            // ---- seek bar (leaf-scoped state) ----
            SeekRow(viewModel)

            // ---- transport controls (glass panel removed, compact buttons) ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                IconButton(onClick = viewModel::toggleShuffle) {
                    Icon(
                        Icons.Default.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (shuffle) vividAccent else colors.textSecondary,
                    )
                }
                IconButton(onClick = viewModel::previous) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Previous",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(30.dp),
                    )
                }
                PlayButton(
                    isPlaying = isPlaying,
                    accent = vividAccent,
                    onClick = viewModel::togglePlayPause,
                )
                IconButton(onClick = viewModel::next) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(30.dp),
                    )
                }
                IconButton(onClick = viewModel::cycleRepeat) {
                    Icon(
                        imageVector = if (repeat == com.sofi.music.core.media.RepeatModeUi.ONE)
                            Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = "Repeat: ${repeat.name.lowercase()}",
                        tint = if (repeat == com.sofi.music.core.media.RepeatModeUi.OFF)
                            colors.textSecondary else vividAccent,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // ---- quick actions reachable without long-press ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickAction(Icons.AutoMirrored.Filled.MenuBook, "Letra") { showLyrics = true }
                QuickAction(Icons.AutoMirrored.Filled.QueueMusic, "Cola") { showQueue = true }
                QuickAction(Icons.Default.Share, "Compartir") { showShare = true }
                QuickAction(Icons.Default.MoreVert, "Más") { showArtworkActions = true }
            }
        }

        if (adaptive.isLandscape) {
            // Landscape: two-pane (cover left · metadata & controls right).
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = adaptive.gutter),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    artwork(Modifier.fillMaxSize())
                }
                Spacer(modifier = Modifier.width(adaptive.gutter))
                Column(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    details()
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // Insets applied once: the outer Box used to pad them too,
                    // which doubled the empty band at the bottom.
                    .padding(padding)
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    artwork(Modifier.fillMaxSize())
                }
                Spacer(modifier = Modifier.height(18.dp))
                details()
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
      }
    }

    if (showQueue) {
        val queue by viewModel.queue.collectAsStateWithLifecycle()
        val queueIndex by viewModel.currentIndex.collectAsStateWithLifecycle()
        val queueContent: @Composable (Modifier) -> Unit = { mod ->
            QueueSheet(
                queue = queue,
                currentIndex = queueIndex,
                onPlayIndex = { index ->
                    viewModel.playQueueIndex(index)
                    showQueue = false
                },
                onRemove = viewModel::removeFromQueue,
                modifier = mod,
            )
        }
        if (LocalAdaptiveLayout.current.isLandscape) {
            AdaptiveOverlayDialog(onDismiss = { showQueue = false }) { mod ->
                queueContent(mod)
                CloseOverlayButton(onClick = { showQueue = false }, modifier = Modifier.align(Alignment.TopEnd))
            }
        } else {
            ModalBottomSheet(
                onDismissRequest = { showQueue = false },
                sheetState = queueSheetState,
                containerColor = colors.surfaceBase,
            ) {
                queueContent(Modifier.fillMaxWidth().height(480.dp))
            }
        }
    }

    if (showLyrics) {
        val lyricsScope = rememberCoroutineScope()
        val lyricsContent: @Composable () -> Unit = {
            LyricsScreen(
                onCollapse = {
                    lyricsScope.launch {
                        lyricsSheetState.hide()
                        showLyrics = false
                    }
                },
            )
        }
        if (LocalAdaptiveLayout.current.isLandscape) {
            AdaptiveOverlayDialog(
                onDismiss = { showLyrics = false },
                containerColor = Color.Transparent,
                contentPadding = 0.dp,
            ) {
                lyricsContent()
            }
        } else {
            ModalBottomSheet(
                onDismissRequest = { showLyrics = false },
                sheetState = lyricsSheetState,
                // The lyrics panel paints its own blurred-cover backdrop and its
                // own drag handle, edge-to-edge under the status bar.
                containerColor = Color.Transparent,
                scrimColor = Color.Black.copy(alpha = 0.45f),
                dragHandle = null,
            ) {
                lyricsContent()
            }
        }
    }

    if (showShare) {
        val shareContent: @Composable () -> Unit = {
            ShareSheet(track = current, onDismissRequest = { showShare = false })
        }
        if (LocalAdaptiveLayout.current.isLandscape) {
            AdaptiveOverlayDialog(onDismiss = { showShare = false }) {
                shareContent()
                CloseOverlayButton(onClick = { showShare = false }, modifier = Modifier.align(Alignment.TopEnd))
            }
        } else {
            ModalBottomSheet(
                onDismissRequest = { showShare = false },
                sheetState = shareSheetState,
                containerColor = colors.surfaceBase,
            ) {
                shareContent()
            }
        }
    }

    if (showArtworkActions) {
        com.sofi.music.core.designsystem.components.ActionSheet(
            visible = true,
            title = current.title,
            onDismissRequest = { showArtworkActions = false },
            actions = artworkActions,
        )
    }

    // Radio confirmation — replacing the queue needs consent.
    radioSeed?.let { seed ->
        val dialogAccent = LocalAccent.current
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { radioSeed = null },
            title = { Text("Iniciar radio") },
            text = { Text("Reemplazar la cola actual con música similar a \"${seed.title}\"?") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    radioSeed = null
                    radioScope.launch {
                        val ok = viewModel.startRadio(seed.trackId)
                        if (!ok) radioFailed = true
                    }
                }) { Text("Iniciar", color = dialogAccent) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { radioSeed = null }) {
                    Text("Cancelar", color = colors.textSecondary)
                }
            },
        )
    }

    if (radioFailed) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { radioFailed = false },
            title = { Text("Sin música similar") },
            text = { Text("No se encontró música para iniciar la radio.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { radioFailed = false }) {
                    Text("OK", color = accent)
                }
            },
        )
    }

    // Technical sheet — on-demand, hides any field the server omits.
    if (showTechInfo) {
        val rows = remember(audioMetadata) {
            buildList<Pair<String, String>> {
                audioMetadata?.let { meta ->
                    meta.container?.let { add("Contenedor" to it) }
                    meta.codec?.let { add("Códec" to it) }
                    meta.bitrateKbps?.let { add("Bitrate" to "$it kbps") }
                    meta.sampleRateHz?.let { add("Muestreo" to "$it Hz") }
                    meta.channels?.let { add("Canales" to it.toString()) }
                    meta.bitDepth?.let { add("Profundidad" to "$it bit") }
                    meta.bpm?.let { add("BPM" to it.toString()) }
                    if (meta.isAudiobook) add("Tipo" to "Audiolibro")
                    val hasSpecificMb = listOf(
                        meta.musicBrainzTrackId,
                        meta.musicBrainzAlbumId,
                        meta.musicBrainzArtistId,
                        meta.musicBrainzReleaseGroupId,
                    ).any { !it.isNullOrBlank() }
                    if (hasSpecificMb) {
                        meta.musicBrainzTrackId?.let { add("MusicBrainz pista" to it) }
                        meta.musicBrainzAlbumId?.let { add("MusicBrainz álbum" to it) }
                        meta.musicBrainzArtistId?.let { add("MusicBrainz artista" to it) }
                        meta.musicBrainzReleaseGroupId?.let { add("MusicBrainz release group" to it) }
                    } else {
                        meta.musicBrainzId?.let { add("MusicBrainz" to it) }
                    }
                    meta.moods.takeIf { it.isNotEmpty() }?.let {
                        add("Moods" to it.joinToString(", "))
                    }
                }
            }
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showTechInfo = false },
            title = { Text("Ficha técnica") },
            text = {
                Column {
                    when {
                        audioMetadata == null -> Text(
                            "Consultando al servidor…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                        rows.isEmpty() -> Text(
                            "Este servidor no expone detalles técnicos para esta pista.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                        else -> rows.forEach { (label, value) ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(label, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    value,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { showTechInfo = false }) {
                    Text("Cerrar", color = accent)
                }
            },
        )
    }

    // Playlist picker — same flow as Home.
    addSongTarget?.let { song ->
        com.sofi.music.core.designsystem.components.ActionSheet(
            visible = true,
            title = "Agregar a playlist",
            onDismissRequest = {
                // Dropping the picker must also drop a pending create
                // dialog, or the next open jumps straight to it.
                addSongTarget = null
                showCreatePlaylist = false
            },
            actions = listOf(
                com.sofi.music.core.designsystem.components.SheetAction(
                    "Crear playlist nueva",
                    Icons.Default.Add,
                    dismissOnClick = false,
                ) {
                    createSongTarget = song
                    addSongTarget = null
                    showCreatePlaylist = true
                },
            ) + if (playlists.isEmpty()) {
                listOf(
                    com.sofi.music.core.designsystem.components.SheetAction(
                        "No hay playlists",
                        Icons.AutoMirrored.Filled.QueueMusic,
                        enabled = false,
                    ) {},
                )
            } else {
                playlists.map { playlist ->
                    com.sofi.music.core.designsystem.components.SheetAction(
                        playlist.name,
                        Icons.AutoMirrored.Filled.QueueMusic,
                    ) {
                        viewModel.addToPlaylist(playlist.id, song.trackId)
                        addSongTarget = null
                    }
                }
            },
        )
    }

    // Dialog to create a new playlist and add the current track.
    if (showCreatePlaylist && createSongTarget != null) {
        val song = createSongTarget!!
        val dialogAccent = LocalAccent.current
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showCreatePlaylist = false; createSongTarget = null },
            title = { Text("Crear playlist nueva") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Nombre de la playlist") },
                    singleLine = true,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    if (newPlaylistName.isNotBlank()) {
                        viewModel.createPlaylistWithSong(newPlaylistName.trim(), song.trackId)
                        newPlaylistName = ""
                        showCreatePlaylist = false
                        createSongTarget = null
                    }
                }) { Text("Crear", color = dialogAccent) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showCreatePlaylist = false
                    createSongTarget = null
                }) { Text("Cancelar", color = dialogAccent) }
            },
        )
    }
}


/** Landscape replacement for bottom sheets: a bounded dialog that keeps
 * controls visible in compact-height windows instead of clipping them. */
@Composable
private fun AdaptiveOverlayDialog(
    onDismiss: () -> Unit,
    containerColor: Color = LocalBaseThemeColors.current.surfaceBase,
    contentPadding: androidx.compose.ui.unit.Dp = 16.dp,
    content: @Composable BoxScope.(Modifier) -> Unit,
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(contentPadding),
        ) {
            val inner = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp))
                .background(containerColor)
            Box(modifier = inner) {
                content(Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun BoxScope.CloseOverlayButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.material3.IconButton(
        onClick = onClick,
        modifier = modifier.padding(8.dp).size(48.dp),
    ) {
        Icon(
            Icons.Default.Close,
            contentDescription = "Cerrar",
            tint = LocalBaseThemeColors.current.textPrimary,
        )
    }
}
