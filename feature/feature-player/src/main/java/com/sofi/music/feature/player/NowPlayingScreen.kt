package com.sofi.music.feature.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person

import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.RatingStars
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAnimationsEnabled
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.ui.components.CoverImage
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.designsystem.components.WaveformTrack
import com.sofi.music.core.designsystem.components.NeonBorder
import com.sofi.music.feature.lyrics.LyricsScreen
import com.sofi.music.feature.share.ShareSheet

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen(
    onBack: () -> Unit,
    onArtistClick: (String) -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
    onDownloadSong: (String) -> Unit = {},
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
    // P0-19: playlist picker opened from the artwork action sheet.
    var addSongTarget by remember { mutableStateOf<PlayableTrack?>(null) }
    // The sheet clears its target on dismiss; the dialog keeps its own.
    var createSongTarget by remember { mutableStateOf<PlayableTrack?>(null) }
    // P1-17: radio confirmation — never replaces the queue silently.
    var radioSeed by remember { mutableStateOf<PlayableTrack?>(null) }
    var radioFailed by remember { mutableStateOf(false) }
    val radioScope = rememberCoroutineScope()
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()

    val current = track ?: run { onBack(); return }

    // Long-press menu state lives here (not inside the sheet) so the kebab
    // button next to the rating opens the exact same menu.
    var artworkFav by remember(current.trackId) { mutableStateOf(false) }
    LaunchedEffect(current.trackId) { artworkFav = viewModel.isFavorite(current.trackId) }
    val artworkActions = listOf(
        // P0-37: these two replaced the top-bar buttons removed above.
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
            artworkFav = !artworkFav
            viewModel.toggleFavorite(current.trackId, artworkFav)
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
      // P1-9: vertical gradient from the dark base toward the artwork accent,
      // plus a subtle glass panel behind the transport controls.
      // P0-41: drag the whole screen down to minimize the player.
      var minimizeDrag by remember { mutableFloatStateOf(0f) }
      var minimizeDragging by remember { mutableStateOf(false) }
      val minimizeThreshold = with(LocalDensity.current) { 72.dp.toPx() }
      val animationsEnabled = LocalAnimationsEnabled.current
      val minimizeTarget = if (minimizeDragging) minimizeDrag.coerceAtLeast(0f) else 0f
      // V1.1-3: snap without animation when animations are disabled.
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                // Insets applied once: the outer Box used to pad them too,
                // which doubled the empty band at the bottom.
                .padding(padding)
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // P0-70: no top bar row — the collapse chevron floats over the
            // cover's top-left corner below (saves ~60dp of vertical space).

            // ---- artwork (P0-23) ----
            // Simple: horizontal swipe = same as the next/previous buttons.
            var dragOffset by remember { mutableFloatStateOf(0f) }
            val swipeThreshold = with(LocalDensity.current) { 80.dp.toPx() }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .graphicsLayer { translationX = dragOffset * 0.3f }
                        .combinedClickable(
                            onClick = { showLyrics = true },
                            onLongClick = { showArtworkActions = true },
                        )
                        .pointerInput(current.trackId) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    // Swipe left → next, swipe right → previous.
                                    if (dragOffset < -swipeThreshold) viewModel.next()
                                    else if (dragOffset > swipeThreshold) viewModel.previous()
                                    dragOffset = 0f
                                },
                                onDragCancel = { dragOffset = 0f },
                            ) { change, dragAmount ->
                                change.consume()
                                dragOffset += dragAmount
                            }
                        },
                ) {
                    CoverImage(
                        url = current.coverArtUrl,
                        contentDescription = current.album,
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = 18,
                    )
                    // Neon comet traveling around the artwork.
                    NeonBorder(
                        accent = vividAccent,
                        modifier = Modifier
                            .matchParentSize()
                            .padding(1.dp),
                        cornerRadius = 17.dp,
                    )
                    // P0-70: collapse chevron floating over the cover's corner.
                    GlassIconButton(
                        icon = Icons.Default.ExpandMore,
                        contentDescription = "Collapse",
                        onClick = onBack,
                        size = 38,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(top = 6.dp, start = 6.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // ---- title / artist / album / favorite (R2-10: navigable metadata) ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    // P0-37: wider gap so each line is easy to tap separately.
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MarqueeText(
                        text = current.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                    )
                    // Artist line navigates to the artist detail (if known).
                    // Skipped when the server has no artist and the album was
                    // used as its fallback: showing it twice is noise.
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
                    // Album line navigates to the album detail (if known).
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

            // ---- transport controls (P0-37: glass panel removed, compact buttons) ----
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
                // Play / pause: accent disc with a blurred halo behind it.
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

            // ---- quick actions: closes the layout with the actions that
            // used to be reachable only through the kebab / long-press.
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

            Spacer(modifier = Modifier.height(10.dp))
        }
      }
    }

    if (showQueue) {
        val queue by viewModel.queue.collectAsStateWithLifecycle()
        val queueIndex by viewModel.currentIndex.collectAsStateWithLifecycle()
        ModalBottomSheet(
            onDismissRequest = { showQueue = false },
            sheetState = queueSheetState,
            containerColor = colors.surfaceBase,
        ) {
            QueueSheet(
                queue = queue,
                currentIndex = queueIndex,
                onPlayIndex = { index ->
                    viewModel.playQueueIndex(index)
                    showQueue = false
                },
                onRemove = viewModel::removeFromQueue,
            )
        }
    }

    if (showLyrics) {
        ModalBottomSheet(
            onDismissRequest = { showLyrics = false },
            sheetState = lyricsSheetState,
            // The lyrics panel paints its own blurred-cover backdrop and its
            // own drag handle, edge-to-edge under the status bar.
            containerColor = Color.Transparent,
            scrimColor = Color.Black.copy(alpha = 0.45f),
            dragHandle = null,
        ) {
            LyricsScreen()
        }
    }

    if (showShare) {
        ModalBottomSheet(
            onDismissRequest = { showShare = false },
            sheetState = shareSheetState,
            containerColor = colors.surfaceBase,
        ) {
            ShareSheet(
                track = current,
                onDismissRequest = { showShare = false },
            )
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

    // P1-17: radio confirmation — replacing the queue needs consent.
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

    // P1-21: technical sheet — on-demand, hides any field the server omits.
    if (showTechInfo) {
        val rows = remember(audioMetadata) {
            buildList<Pair<String, String>> {
                audioMetadata?.container?.let { add("Contenedor" to it) }
                audioMetadata?.codec?.let { add("Códec" to it) }
                audioMetadata?.bitrateKbps?.let { add("Bitrate" to "$it kbps") }
                audioMetadata?.sampleRateHz?.let { add("Muestreo" to "$it Hz") }
                audioMetadata?.channels?.let { add("Canales" to it.toString()) }
                audioMetadata?.bitDepth?.let { add("Profundidad" to "$it bit") }
                audioMetadata?.bpm?.let { add("BPM" to it.toString()) }
                audioMetadata?.musicBrainzId?.let { add("MusicBrainz" to it) }
                audioMetadata?.moods.orEmpty().takeIf { it.isNotEmpty() }?.let {
                    add("Moods" to it.joinToString(", "))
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

    // P0-19: playlist picker — same flow as Home (P0-13).
    addSongTarget?.let { song ->
        com.sofi.music.core.designsystem.components.ActionSheet(
            visible = true,
            title = "Agregar a playlist",
            onDismissRequest = {
                // P0-62: dropping the picker must also drop a pending create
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

    // P0-19: dialog to create a new playlist and add the current track.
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

@Composable
private fun FavoriteButton(viewModel: PlayerViewModel) {    // Local-first optimistic toggle: Room write, provider sync behind.
    val current by viewModel.nowPlaying.collectAsStateWithLifecycle()
    var favorite by remember { mutableStateOf(false) }
    LaunchedEffect(current?.trackId) {
        current?.let { favorite = viewModel.isFavorite(it.trackId) }
    }
    IconButton(onClick = {
        current?.let {
            favorite = !favorite
            viewModel.toggleFavorite(it.trackId, favorite)
        }
    }) {
        Icon(
            imageVector = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = "Favorite",
            tint = FavoriteRed,
            modifier = Modifier.size(28.dp),
        )
    }
}

/** Rating is optimistic: local Room write first, Subsonic sync behind (UC-11). */
@Composable
private fun RatingControl(viewModel: PlayerViewModel, modifier: Modifier = Modifier) {
    val current by viewModel.nowPlaying.collectAsStateWithLifecycle()
    var rating by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(current?.trackId) {
        current?.let { rating = viewModel.rating(it.trackId) }
    }
    RatingStars(
        rating = rating,
        onRate = { next ->
            rating = next
            current?.let { viewModel.setRating(it.trackId, next) }
        },
        modifier = modifier.then(Modifier.sizeIn(maxWidth = 180.dp)),
    )
}

/**
 * P1-10: thin (3 dp) rounded seek bar with a small thumb. A hand-rolled bar is
 * used instead of the Material slider because M3's track height isn't exposed.
 * The 28 dp tall box keeps the touch target comfortable.
 */
@Composable
private fun SeekRow(viewModel: PlayerViewModel) {
    val position by viewModel.position.collectAsStateWithLifecycle()
    val duration by viewModel.duration.collectAsStateWithLifecycle()
    val track by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val accent = LocalAccent.current
    val colors = LocalBaseThemeColors.current

    val fraction = if (duration > 0) (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
    var barWidthPx by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .onSizeChanged { barWidthPx = it.width }
                .pointerInput(duration) {
                    detectTapGestures { offset ->
                        if (barWidthPx > 0 && duration > 0) {
                            val f = (offset.x / barWidthPx).coerceIn(0f, 1f)
                            viewModel.seekTo((f * duration).toLong())
                        }
                    }
                }
                .pointerInput(duration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            if (barWidthPx > 0) dragFraction = (offset.x / barWidthPx).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            if (duration > 0) viewModel.seekTo((dragFraction * duration).toLong())
                            dragging = false
                        },
                        onDragCancel = { dragging = false },
                    ) { change, _ ->
                        change.consume()
                        if (barWidthPx > 0) dragFraction = (change.position.x / barWidthPx).coerceIn(0f, 1f)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val active = if (dragging) dragFraction else fraction
            // Compact waveform (same visual language as the lyrics timeline).
            WaveformTrack(
                progress = active,
                seed = track?.trackId?.hashCode() ?: 0,
                accent = accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp),
                barWidth = 2.dp,
                gap = 2.dp,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(formatTime(position), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
            Text(formatTime(duration), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
        }
    }
}

@Composable
private fun QueueSheet(
    queue: List<PlayableTrack>,
    currentIndex: Int,
    onPlayIndex: (Int) -> Unit,
    onRemove: (Int) -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    Column(modifier = Modifier.fillMaxWidth().height(480.dp)) {
        Text(
            "Queue",
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            // absolute index comes straight from itemsIndexed (queue-index lesson)
            itemsIndexed(queue, key = { i, t -> "$i-${t.trackId}" }) { index, item ->
                val playing = index == currentIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayIndex(index) }
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverImage(
                        url = item.coverArtUrl,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        cornerRadius = 8,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (playing) accent else colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (playing) "♫ Reproduciendo · ${item.artist}" else item.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (playing) accent else colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                    RemoveButton { onRemove(index) }
                }
            }
        }
    }
}

@Composable
private fun RemoveButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Remove from queue",
            tint = LocalBaseThemeColors.current.textSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Play/pause control: accent disc with a specular border and a blurred
 * accent halo behind it. `Modifier.blur` is real on API 31+; on Android 10
 * the radial gradient still reads as a soft glow.
 */
@Composable
private fun PlayButton(
    isPlaying: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(110.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.75f), Color.Transparent),
                    ),
                )
                .blur(26.dp),
        )
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(accent)
                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            // Specular highlight on the upper half of the disc.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                        ),
                    ),
            )
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.White,
                modifier = Modifier.size(34.dp),
            )
        }
    }
}

/** Compact action for the row under the transport controls. */
@Composable
private fun QuickAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = colors.textSecondary,
        )
    }
}

fun formatTime(ms: Long): String {
    val totalSec = ms / 1000
    val m = totalSec / 60
    val s = totalSec % 60
    return "%d:%02d".format(m, s)
}

/**
 * Single-line title that scrolls horizontally (marquee) only when the text is
 * wider than its container; short titles stay put (P1-6 / R2-10).
 */
@Composable
private fun MarqueeText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    // P0-24: built-in Compose marquee — loops infinitely only when the text
    // overflows the available width, static otherwise. Handles measurement,
    // overflow detection and looping internally (replaces the broken manual
    // implementation whose conditional animateFloat violated Compose rules).
    // V1.1-3: static text when animations are disabled.
    val animationsEnabled = LocalAnimationsEnabled.current
    Text(
        text = text,
        style = style,
        color = color,
        maxLines = 1,
        overflow = if (animationsEnabled) {
            androidx.compose.ui.text.style.TextOverflow.Clip
        } else {
            androidx.compose.ui.text.style.TextOverflow.Ellipsis
        },
        modifier = if (animationsEnabled) {
            modifier.basicMarquee(iterations = Int.MAX_VALUE)
        } else {
            modifier
        },
    )
}
