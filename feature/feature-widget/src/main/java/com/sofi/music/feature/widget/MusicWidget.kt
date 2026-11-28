package com.sofi.music.feature.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.sofi.music.core.media.PlayerHolder
import com.sofi.music.core.providers.LibraryRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Fase 8 · Widget Glance. Control rápido + favorito. Estado desde [PlayerHolder]
 * (single entry point de `core-media`, no se toca ExoPlayer). UI glass tonal:
 * gradiente sobre [PlayerHolder.accentArgb]; blur emulado (RemoteViews sin blur).
 */
class MusicWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(
        setOf(
            androidx.compose.ui.unit.DpSize(110.dp, 50.dp), // compacto 2x1
            androidx.compose.ui.unit.DpSize(250.dp, 50.dp), // mediano 4x1
            androidx.compose.ui.unit.DpSize(250.dp, 110.dp), // grande 4x2
        ),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entry = entryPoint(context)
        val holder = entry.playerHolder()
        val track = holder.nowPlaying.value
        val playing = holder.isPlaying.value
        val pos = holder.position.value
        val dur = holder.duration.value
        val progress = if (dur > 0L) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val accent = holder.accentArgb.value ?: DEFAULT_ACCENT
        // `provideGlance` se re-ejecuta en cada `updateAll` (la posición cambia
        // cada ~400 ms al reproducir): sin caché se descargaría la carátula
        // continuamente. Se cachea por URL en memoria.
        val artwork = track?.coverArtUrl?.let { ArtworkCache.get(it) }
        val favorite = track?.let { entry.libraryRepository().getSong(it.trackId)?.isFavorite } ?: false
        val showArtwork = WidgetPrefs.showArtwork(context)
        val showProgress = WidgetPrefs.showProgress(context)
        val showFavorite = WidgetPrefs.showFavorite(context)
        val showControls = WidgetPrefs.showControls(context)
        val (bg, fg) = glassTonal(accent)

        provideContent {
            val openPlayer = actionStartActivity(
                context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName),
            )
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .appWidgetBackground()
                    .background(ColorProvider(bg))
                    .cornerRadius(16.dp)
                    .padding(12.dp)
                    .clickable(openPlayer),
            ) {
                if (showArtwork && artwork != null) {
                    Image(
                        provider = ImageProvider(artwork),
                        contentDescription = "Carátula",
                        modifier = GlanceModifier.width(36.dp).padding(bottom = 4.dp),
                    )
                }
                Text(
                    text = track?.title ?: "Nada reproduciendo",
                    style = TextStyle(color = ColorProvider(fg), fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Text(
                    text = track?.artist.orEmpty(),
                    style = TextStyle(color = ColorProvider(fg.copy(alpha = 0.75f))),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.defaultWeight())
                if (showProgress) {
                    // Barra de progreso (pista grande); Glance LinearProgressIndicator.
                    androidx.glance.appwidget.LinearProgressIndicator(
                        progress = progress,
                        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 4.dp),
                        color = ColorProvider(fg),
                        backgroundColor = ColorProvider(fg.copy(alpha = 0.25f)),
                    )
                }
                if (showControls) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlanceIcon(icon = R.drawable.ic_widget_prev, contentDescription = "Anterior", tint = fg, action = actionRunCallback<PreviousAction>())
                    Spacer(GlanceModifier.width(8.dp))
                    GlanceIcon(icon = if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play, contentDescription = "Play/Pausa", tint = fg, action = actionRunCallback<PlayPauseAction>())
                    Spacer(GlanceModifier.width(8.dp))
                    GlanceIcon(icon = R.drawable.ic_widget_next, contentDescription = "Siguiente", tint = fg, action = actionRunCallback<NextAction>())
                    Spacer(GlanceModifier.width(8.dp))
                    GlanceIcon(icon = R.drawable.ic_widget_shuffle, contentDescription = "Aleatorio", tint = fg, action = actionRunCallback<ShuffleAction>())
                    Spacer(GlanceModifier.width(8.dp))
                    GlanceIcon(icon = R.drawable.ic_widget_repeat, contentDescription = "Repetir", tint = fg, action = actionRunCallback<RepeatAction>())
                    if (showFavorite) {
                        Spacer(GlanceModifier.defaultWeight())
                        GlanceIcon(
                            icon = if (favorite) R.drawable.ic_widget_heart else R.drawable.ic_widget_heart_outline,
                            contentDescription = if (favorite) "Quitar de favoritos" else "Añadir a favoritos",
                            tint = fg,
                            action = actionRunCallback<FavoriteAction>(),
                        )
                    }
                }
                }
            }
        }
    }

    companion object {
        const val OPEN_PLAYER_ACTION = "com.sofi.music.widget.OPEN_PLAYER"
        const val DEFAULT_ACCENT = 0xFF8B949E.toInt()
        // Identificadores de icono (resueltos contra R.drawable en app; ver nota).
    }
}

/** Caché en memoria de carátulas (8 pistas); evita red en cada actualización. */
private object ArtworkCache {
    private val cache = object : LruCache<String, Bitmap>(8) {}

    suspend fun get(url: String): Bitmap? = withContext(Dispatchers.IO) {
        cache.get(url) ?: runCatching {
            URL(url).openStream().use { BitmapFactory.decodeStream(it) }
        }.getOrNull()?.also { cache.put(url, it) }
    }
}

@Composable
private fun GlanceIcon(icon: Int, contentDescription: String, tint: Color, action: Action) {
    Image(
        provider = ImageProvider(icon),
        contentDescription = contentDescription,
        modifier = GlanceModifier.padding(4.dp).clickable(action),
        colorFilter = ColorFilter.tint(ColorProvider(tint)),
    )
}

/** GLASS TONAL: fondo = acento atenuado hacia oscuro; fg por luminancia. */
private fun glassTonal(accent: Int): Pair<Color, Color> {
    val a = Color(accent)
    val bg = Color(
        red = a.red * 0.35f,
        green = a.green * 0.35f,
        blue = a.blue * 0.35f,
        alpha = 0.92f,
    )
    val luminance = 0.299f * a.red + 0.587f * a.green + 0.114f * a.blue
    val fg = if (luminance > 0.6f) Color(0xFF111111) else Color(0xFFF5F5F5)
    return bg to fg
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun playerHolder(): PlayerHolder
    fun libraryRepository(): LibraryRepository
}

private fun entryPoint(context: Context): WidgetEntryPoint =
    EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)

private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

class MusicWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MusicWidget()
}

class PlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: androidx.glance.action.ActionParameters) {
        entryPoint(context).playerHolder().togglePlayPause()
        MusicWidget().update(context, glanceId)
    }
}

class NextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: androidx.glance.action.ActionParameters) {
        entryPoint(context).playerHolder().seekToNext()
        MusicWidget().update(context, glanceId)
    }
}

class PreviousAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: androidx.glance.action.ActionParameters) {
        entryPoint(context).playerHolder().seekToPrevious()
        MusicWidget().update(context, glanceId)
    }
}

class FavoriteAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: androidx.glance.action.ActionParameters) {
        val holder = entryPoint(context).playerHolder()
        val trackId = holder.nowPlaying.value?.trackId ?: return
        val repo = entryPoint(context).libraryRepository()
        val current = repo.getSong(trackId)?.isFavorite ?: false
        // Corazón: toggle real (sync con servidor P0-73).
        widgetScope.launch { repo.toggleFavorite(trackId, !current) }
        MusicWidget().update(context, glanceId)
    }
}


class ShuffleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: androidx.glance.action.ActionParameters) {
        val holder = entryPoint(context).playerHolder()
        holder.setShuffleEnabled(!holder.shuffleEnabled.value)
        MusicWidget().update(context, glanceId)
    }
}

class RepeatAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: androidx.glance.action.ActionParameters) {
        entryPoint(context).playerHolder().cycleRepeatMode()
        MusicWidget().update(context, glanceId)
    }
}
