package com.sofi.music.feature.widget

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.media.PlayerHolder
import com.sofi.music.core.providers.LibraryRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Fase 8 · Widget Glance. Control rápido + favorito. Estado desde [PlayerHolder]
 * (single entry point de `core-media`, no se toca ExoPlayer). UI glass tonal:
 * degradado generado desde [PlayerHolder.accentArgb] (mismo acento que la
 * notificación y la pantalla de bloqueo) con esquinas redondeadas de 8 dp.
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
        val density = context.resources.displayMetrics.density

        // `provideGlance` se re-ejecuta en cada `updateAll`: la carátula se
        // cachea por URL y se recorta una sola vez por tamaño.
        val url = track?.coverArtUrl
        val source = url?.let { ArtworkCache.get(it) }
        val artSmall = url?.let { u ->
            source?.let { ArtworkCache.rounded(u, it, (38 * density).toInt(), 8f * density) }
        }
        val artMedium = url?.let { u ->
            source?.let { ArtworkCache.rounded(u, it, (42 * density).toInt(), 8f * density) }
        }
        val artLarge = url?.let { u ->
            source?.let { ArtworkCache.rounded(u, it, (64 * density).toInt(), 10f * density) }
        }

        val favorite = track?.let { t ->
            runCatching { entry.libraryRepository().getSong(t.trackId)?.isFavorite }.getOrNull()
        } ?: false
        val showArtwork = WidgetPrefs.showArtwork(context)
        val showProgress = WidgetPrefs.showProgress(context)
        val showFavorite = WidgetPrefs.showFavorite(context)
        val showControls = WidgetPrefs.showControls(context)
        val fg = foregroundFor(accent)

        provideContent {
            val size = LocalSize.current
            // 2x1/4x1 rondan 50-70 dp de alto: una columna no cabe (el padding
            // y la carátula ya la desbordaban y ocultaban texto/controles).
            val compact = size.height < 90.dp
            val narrow = size.width < 180.dp
            val widthPx = (size.width.value * density).toInt().coerceAtLeast(1)
            val heightPx = (size.height.value * density).toInt().coerceAtLeast(1)
            val gradient = GradientCache.get(accent, widthPx, heightPx, 8f * density)
            val openPlayer = actionStartActivity(
                context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName),
            )

            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(openPlayer),
            ) {
                // Fondo degradado (acento → negro) con esquinas 8 dp horneadas
                // en el bitmap: `background(ImageProvider(bitmap))` no soporta
                // bitmaps en Glance, así que va como Image de fondo.
                Image(
                    provider = ImageProvider(gradient),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = GlanceModifier.fillMaxSize(),
                )

                if (compact) {
                    // 2x1 / 4x1: carátula + texto + controles en una sola fila.
                    Row(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .padding(
                                horizontal = if (narrow) 4.dp else 10.dp,
                                vertical = 4.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val artwork = if (narrow) artSmall else artMedium
                        if (showArtwork && artwork != null) {
                            Image(
                                provider = ImageProvider(artwork),
                                contentDescription = "Carátula",
                                contentScale = ContentScale.Crop,
                                modifier = GlanceModifier.size(if (narrow) 38.dp else 42.dp),
                            )
                            Spacer(GlanceModifier.width(if (narrow) 3.dp else 8.dp))
                        }
                        if (!narrow) {
                            Column(modifier = GlanceModifier.defaultWeight()) {
                                MarqueeTitle(
                                    context = context,
                                    text = track?.title ?: "Nada reproduciendo",
                                    color = fg,
                                    sizeSp = 14f,
                                )
                                if (!track?.artist.isNullOrBlank()) {
                                    Text(
                                        text = track.artist,
                                        style = TextStyle(
                                            color = ColorProvider(fg.copy(alpha = 0.72f)),
                                            fontSize = 11.sp,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                        } else {
                            Spacer(GlanceModifier.defaultWeight())
                        }
                        if (showControls) {
                            if (!narrow) {
                                GlanceIcon(
                                    icon = R.drawable.ic_widget_prev,
                                    contentDescription = "Anterior",
                                    tint = fg,
                                    action = actionRunCallback<PreviousAction>(),
                                    size = 26.dp,
                                )
                                Spacer(GlanceModifier.width(2.dp))
                            }
                            GlanceIcon(
                                icon = if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                                contentDescription = "Play/Pausa",
                                tint = fg,
                                action = actionRunCallback<PlayPauseAction>(),
                                size = if (narrow) 28.dp else 30.dp,
                            )
                            Spacer(GlanceModifier.width(2.dp))
                            GlanceIcon(
                                icon = R.drawable.ic_widget_next,
                                contentDescription = "Siguiente",
                                tint = fg,
                                action = actionRunCallback<NextAction>(),
                                size = if (narrow) 28.dp else 26.dp,
                            )
                            if (!narrow && showFavorite) {
                                Spacer(GlanceModifier.width(2.dp))
                                GlanceIcon(
                                    icon = if (favorite) R.drawable.ic_widget_heart else R.drawable.ic_widget_heart_outline,
                                    contentDescription = if (favorite) "Quitar de favoritos" else "Añadir a favoritos",
                                    tint = FavoriteRed,
                                    action = actionRunCallback<FavoriteAction>(),
                                    size = 24.dp,
                                )
                            }
                        }
                    }
                } else {
                    // 4x2: columna completa con progreso y los cinco controles.
                    Column(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .padding(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (showArtwork && artLarge != null) {
                                Image(
                                    provider = ImageProvider(artLarge),
                                    contentDescription = "Carátula",
                                    contentScale = ContentScale.Crop,
                                    modifier = GlanceModifier.size(64.dp),
                                )
                                Spacer(GlanceModifier.width(12.dp))
                            }
                            Column(modifier = GlanceModifier.defaultWeight()) {
                                MarqueeTitle(
                                    context = context,
                                    text = track?.title ?: "Nada reproduciendo",
                                    color = fg,
                                    sizeSp = 16f,
                                )
                                if (!track?.artist.isNullOrBlank()) {
                                    Text(
                                        text = track.artist,
                                        style = TextStyle(
                                            color = ColorProvider(fg.copy(alpha = 0.72f)),
                                            fontSize = 12.sp,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (showFavorite) {
                                GlanceIcon(
                                    icon = if (favorite) R.drawable.ic_widget_heart else R.drawable.ic_widget_heart_outline,
                                    contentDescription = if (favorite) "Quitar de favoritos" else "Añadir a favoritos",
                                    tint = FavoriteRed,
                                    action = actionRunCallback<FavoriteAction>(),
                                    size = 28.dp,
                                )
                            }
                        }
                        Spacer(GlanceModifier.defaultWeight())
                        if (showProgress) {
                            LinearProgressIndicator(
                                progress = progress,
                                modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
                                color = ColorProvider(fg),
                                backgroundColor = ColorProvider(fg.copy(alpha = 0.22f)),
                            )
                        }
                        if (showControls) {
                            Spacer(GlanceModifier.height(6.dp))
                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GlanceIcon(R.drawable.ic_widget_prev, "Anterior", fg, actionRunCallback<PreviousAction>(), 28.dp)
                                Spacer(GlanceModifier.width(6.dp))
                                GlanceIcon(if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play, "Play/Pausa", fg, actionRunCallback<PlayPauseAction>(), 32.dp)
                                Spacer(GlanceModifier.width(6.dp))
                                GlanceIcon(R.drawable.ic_widget_next, "Siguiente", fg, actionRunCallback<NextAction>(), 28.dp)
                                Spacer(GlanceModifier.width(6.dp))
                                GlanceIcon(R.drawable.ic_widget_shuffle, "Aleatorio", fg, actionRunCallback<ShuffleAction>(), 28.dp)
                                Spacer(GlanceModifier.width(6.dp))
                                GlanceIcon(R.drawable.ic_widget_repeat, "Repetir", fg, actionRunCallback<RepeatAction>(), 28.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val DEFAULT_ACCENT = 0xFF8B949E.toInt()
    }
}

/**
 * Precalienta la carátula antes de `updateAll` para que la sesión de Glance no
 * se quede esperando red y sea cancelada por la siguiente actualización.
 */
suspend fun preloadWidgetArtwork(url: String?) {
    if (!url.isNullOrBlank()) ArtworkCache.get(url)
}

/** Caché en memoria de carátulas (8 pistas) + versiones redondeadas por tamaño. */
private object ArtworkCache {
    private val sourceCache = object : LruCache<String, Bitmap>(8) {}
    private val roundedCache = object : LruCache<String, Bitmap>(12) {}

    suspend fun get(url: String): Bitmap? = withContext(Dispatchers.IO) {
        sourceCache.get(url) ?: runCatching {
            val connection = URL(url).openConnection().apply {
                connectTimeout = 5_000
                readTimeout = 5_000
            }
            connection.getInputStream().use { BitmapFactory.decodeStream(it) }
        }.getOrNull()?.let { downscale(it) }?.also { sourceCache.put(url, it) }
    }

    fun rounded(url: String, src: Bitmap, sizePx: Int, radiusPx: Float): Bitmap? {
        if (sizePx <= 0) return null
        val key = "$url@$sizePx"
        roundedCache.get(key)?.let { return it }
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = maxOf(sizePx.toFloat() / src.width, sizePx.toFloat() / src.height)
        shader.setLocalMatrix(
            Matrix().apply {
                setScale(scale, scale)
                postTranslate(
                    (sizePx - src.width * scale) / 2f,
                    (sizePx - src.height * scale) / 2f,
                )
            },
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
        canvas.drawRoundRect(
            RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
            radiusPx,
            radiusPx,
            paint,
        )
        roundedCache.put(key, out)
        return out
    }

    private fun downscale(src: Bitmap): Bitmap {
        val max = 512
        if (src.width <= max && src.height <= max) return src
        val scale = max.toFloat() / maxOf(src.width, src.height)
        val out = Bitmap.createScaledBitmap(
            src,
            (src.width * scale).toInt().coerceAtLeast(1),
            (src.height * scale).toInt().coerceAtLeast(1),
            true,
        )
        if (out !== src) src.recycle()
        return out
    }
}

/** Fondo degradado del acento con esquinas redondeadas (8 dp por defecto). */
private object GradientCache {
    private val cache = object : LruCache<String, Bitmap>(6) {}

    fun get(accent: Int, widthPx: Int, heightPx: Int, radiusPx: Float): Bitmap {
        val key = "$accent@${widthPx}x$heightPx@${radiusPx.toInt()}"
        cache.get(key)?.let { return it }
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val accentColor = Color(accent)
        val top = blend(accentColor, Color.White, 0.22f)
        val middle = blend(accentColor, Color.Black, 0.30f)
        val bottom = blend(accentColor, Color.Black, 0.82f)
        val rect = RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat())

        val base = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                widthPx.toFloat(),
                heightPx.toFloat(),
                intArrayOf(top.toArgb(), middle.toArgb(), bottom.toArgb()),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, radiusPx, radiusPx, base)

        val highlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                widthPx * 0.18f,
                0f,
                widthPx * 0.9f,
                intArrayOf(
                    Color.White.copy(alpha = 0.14f).toArgb(),
                    Color.Transparent.toArgb(),
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.save()
        canvas.clipPath(
            Path().apply {
                addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW)
            },
        )
        canvas.drawRect(rect, highlight)
        canvas.restore()

        cache.put(key, bitmap)
        return bitmap
    }

    private fun blend(a: Color, b: Color, t: Float): Color = Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
        alpha = 1f,
    )
}

/** Título con marquee infinito (RemoteViews + TextView propio). */
@SuppressLint("RemoteViewLayout") // MarqueeTextView lleva @RemoteViews.RemoteView.
@Composable
private fun MarqueeTitle(
    context: Context,
    text: String,
    color: Color,
    sizeSp: Float,
) {
    val remoteViews = RemoteViews(context.packageName, R.layout.widget_marquee_title).apply {
        setTextViewText(R.id.widget_marquee_title, text)
        setTextColor(R.id.widget_marquee_title, color.toArgb())
        setTextViewTextSize(R.id.widget_marquee_title, TypedValue.COMPLEX_UNIT_SP, sizeSp)
    }
    AndroidRemoteViews(
        remoteViews = remoteViews,
        modifier = GlanceModifier.fillMaxWidth(),
    )
}

@Composable
private fun GlanceIcon(
    icon: Int,
    contentDescription: String,
    tint: Color,
    action: Action,
    size: Dp,
) {
    Image(
        provider = ImageProvider(icon),
        contentDescription = contentDescription,
        modifier = GlanceModifier.size(size).clickable(action),
        colorFilter = ColorFilter.tint(ColorProvider(tint)),
    )
}

/** fg por luminancia del acento (el fondo ya está oscurecido). */
private fun foregroundFor(accent: Int): Color {
    val a = Color(accent)
    val luminance = 0.299f * a.red + 0.587f * a.green + 0.114f * a.blue
    return if (luminance > 0.62f) Color(0xFF111111) else Color(0xFFF7F7F7)
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun playerHolder(): PlayerHolder
    fun libraryRepository(): LibraryRepository
}

private fun entryPoint(context: Context): WidgetEntryPoint =
    EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)

class MusicWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MusicWidget()
}

/**
 * Los callbacks de Glance corren en `Dispatchers.Default`; Media3 exige el
 * hilo principal. Además, si el proceso estaba muerto el reproductor arranca
 * vacío: restauramos la cola persistida antes de tocar nada.
 */
private suspend fun <T> withPlayer(
    context: Context,
    block: suspend (PlayerHolder) -> T,
): T = withContext(Dispatchers.Main.immediate) {
    val holder = entryPoint(context).playerHolder()
    holder.restoreIfIdle()
    block(holder)
}

class PlayPauseAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        withPlayer(context) { it.togglePlayPause() }
        MusicWidget().update(context, glanceId)
    }
}

class NextAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        withPlayer(context) { it.seekToNext() }
        MusicWidget().update(context, glanceId)
    }
}

class PreviousAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        withPlayer(context) { it.seekToPrevious() }
        MusicWidget().update(context, glanceId)
    }
}

class FavoriteAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val trackId = withPlayer(context) { it.nowPlaying.value?.trackId } ?: return
        val repo = entryPoint(context).libraryRepository()
        val current = repo.getSong(trackId)?.isFavorite ?: false
        // Corazón: toggle real (sync con servidor P0-73). Se espera la
        // escritura local antes de repintar para que el icono no quede viejo.
        repo.toggleFavorite(trackId, !current)
        MusicWidget().update(context, glanceId)
    }
}

class ShuffleAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        withPlayer(context) { holder ->
            holder.setShuffleEnabled(!holder.shuffleEnabled.value)
        }
        MusicWidget().update(context, glanceId)
    }
}

class RepeatAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        withPlayer(context) { it.cycleRepeatMode() }
        MusicWidget().update(context, glanceId)
    }
}
