package com.sofi.music.feature.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.Log
import android.util.LruCache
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
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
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
import androidx.glance.text.FontWeight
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
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "SofiWidget"

/**
 * Fase 8 · Widget Glance.
 *
 * Reglas duras aprendidas en QA física (Huawei / Android 10, API 29):
 * - Solo vistas estándar de RemoteViews: HwLauncher no infla vistas custom.
 * - `provideGlance` NUNCA debe hacer red: la sesión de Glance se cancela y el
 *   widget se queda con la pista anterior durante decenas de segundos.
 * - El acento se deriva de la propia carátula descargada, no de
 *   `PlayerHolder.accentArgb` (ese solo se actualiza con el reproductor abierto).
 */
class MusicWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(
        setOf(
            androidx.compose.ui.unit.DpSize(110.dp, 50.dp), // 2x1
            androidx.compose.ui.unit.DpSize(250.dp, 50.dp), // 4x1
            androidx.compose.ui.unit.DpSize(360.dp, 50.dp), // 4x1 ancho
            androidx.compose.ui.unit.DpSize(250.dp, 110.dp), // 4x2
            androidx.compose.ui.unit.DpSize(360.dp, 110.dp), // 4x2 ancho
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
        val density = context.resources.displayMetrics.density
        val url = track?.coverArtUrl

        // Solo caché en memoria. Si no está, se lanza la descarga en background
        // y se repintará al terminar: provideGlance no se bloquea nunca.
        val source = url?.let { ArtworkCache.peek(it) }
        ArtworkCache.ensureLoaded(url, context.applicationContext)

        val accent = ArtworkCache.accentFor(url)
            ?: holder.accentArgb.value
            ?: DEFAULT_ACCENT

        val artSmall = url?.let { u ->
            source?.let { ArtworkCache.rounded(u, it, artPx(40, density), 8f * density) }
        }
        val artMedium = url?.let { u ->
            source?.let { ArtworkCache.rounded(u, it, artPx(52, density), 8f * density) }
        }
        val artLarge = url?.let { u ->
            source?.let { ArtworkCache.rounded(u, it, artPx(72, density), 10f * density) }
        }

        val favorite = track?.let { t ->
            WidgetFavoriteState.get(t.trackId)
                ?: runCatching { entry.libraryRepository().getSong(t.trackId)?.isFavorite }
                    .onFailure { Log.w(TAG, "getSong failed for ${t.trackId}", it) }
                    .getOrNull()
                ?: false
        } ?: false
        val showArtwork = WidgetPrefs.showArtwork(context)
        val showProgress = WidgetPrefs.showProgress(context)
        val showFavorite = WidgetPrefs.showFavorite(context)
        val showControls = WidgetPrefs.showControls(context)
        val fg = foregroundFor(accent)

        provideContent {
            val size = LocalSize.current
            val compact = size.height < 90.dp
            val narrow = size.width < 180.dp
            val wide = size.width >= 300.dp
            // Gradiente a media resolución: el ImageView lo escala con
            // FillBounds, evitando superar el límite de 1 MB del Binder.
            val widthPx = ((size.width.value * density) / 2f).toInt().coerceAtLeast(1)
            val heightPx = ((size.height.value * density) / 2f).toInt().coerceAtLeast(1)
            val gradient = GradientCache.get(accent, widthPx, heightPx, 4f * density)
            val openPlayer = actionStartActivity(
                context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName),
            )

            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(openPlayer),
            ) {
                Image(
                    provider = ImageProvider(gradient),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = GlanceModifier.fillMaxSize(),
                )

                if (compact) {
                    Row(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .padding(
                                horizontal = if (narrow) 2.dp else 8.dp,
                                vertical = 2.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val artwork = if (narrow) artSmall else artMedium
                        if (showArtwork && artwork != null) {
                            Image(
                                provider = ImageProvider(artwork),
                                contentDescription = "Carátula",
                                contentScale = ContentScale.Crop,
                                modifier = GlanceModifier.size(if (narrow) 40.dp else 52.dp),
                            )
                            Spacer(GlanceModifier.width(if (narrow) 3.dp else 10.dp))
                        }
                        if (!narrow) {
                            Column(modifier = GlanceModifier.defaultWeight()) {
                                WidgetTitle(
                                    text = track?.title ?: "Nada reproduciendo",
                                    color = fg,
                                    sizeSp = 14,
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
                            Spacer(GlanceModifier.width(8.dp))
                        } else {
                            Spacer(GlanceModifier.defaultWeight())
                        }
                        if (showControls) {
                            if (wide) {
                                GlanceIcon(
                                    icon = R.drawable.ic_widget_prev,
                                    contentDescription = "Anterior",
                                    tint = fg,
                                    action = actionRunCallback<PreviousAction>(),
                                    size = 34.dp,
                                )
                                Spacer(GlanceModifier.width(8.dp))
                            }
                            GlanceIcon(
                                icon = if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                                contentDescription = "Play/Pausa",
                                tint = fg,
                                action = actionRunCallback<PlayPauseAction>(),
                                size = if (narrow) 30.dp else 38.dp,
                            )
                            Spacer(GlanceModifier.width(if (narrow) 6.dp else 8.dp))
                            GlanceIcon(
                                icon = R.drawable.ic_widget_next,
                                contentDescription = "Siguiente",
                                tint = fg,
                                action = actionRunCallback<NextAction>(),
                                size = if (narrow) 30.dp else 34.dp,
                            )
                            if (!narrow && showFavorite) {
                                // Gap mayor entre el conjunto de controles y el corazón.
                                Spacer(GlanceModifier.width(18.dp))
                                GlanceIcon(
                                    icon = if (favorite) R.drawable.ic_widget_heart else R.drawable.ic_widget_heart_outline,
                                    contentDescription = if (favorite) "Quitar de favoritos" else "Añadir a favoritos",
                                    tint = FavoriteRed,
                                    action = actionRunCallback<FavoriteAction>(),
                                    size = 36.dp,
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (showArtwork && artLarge != null) {
                                Image(
                                    provider = ImageProvider(artLarge),
                                    contentDescription = "Carátula",
                                    contentScale = ContentScale.Crop,
                                    modifier = GlanceModifier.size(72.dp),
                                )
                                Spacer(GlanceModifier.width(12.dp))
                            }
                            Column(modifier = GlanceModifier.defaultWeight()) {
                                WidgetTitle(
                                    text = track?.title ?: "Nada reproduciendo",
                                    color = fg,
                                    sizeSp = 16,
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
                                Spacer(GlanceModifier.width(12.dp))
                                GlanceIcon(
                                    icon = if (favorite) R.drawable.ic_widget_heart else R.drawable.ic_widget_heart_outline,
                                    contentDescription = if (favorite) "Quitar de favoritos" else "Añadir a favoritos",
                                    tint = FavoriteRed,
                                    action = actionRunCallback<FavoriteAction>(),
                                    size = 40.dp,
                                )
                            }
                        }
                        Spacer(GlanceModifier.defaultWeight())
                        if (showProgress) {
                            LinearProgressIndicator(
                                progress = progress,
                                modifier = GlanceModifier.fillMaxWidth().padding(vertical = 1.dp),
                                color = ColorProvider(fg),
                                backgroundColor = ColorProvider(fg.copy(alpha = 0.22f)),
                            )
                        }
                        if (showControls) {
                            Spacer(GlanceModifier.height(4.dp))
                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GlanceIcon(R.drawable.ic_widget_prev, "Anterior", fg, actionRunCallback<PreviousAction>(), 36.dp)
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play, "Play/Pausa", fg, actionRunCallback<PlayPauseAction>(), 42.dp)
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(R.drawable.ic_widget_next, "Siguiente", fg, actionRunCallback<NextAction>(), 36.dp)
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(R.drawable.ic_widget_shuffle, "Aleatorio", fg, actionRunCallback<ShuffleAction>(), 36.dp)
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(R.drawable.ic_widget_repeat, "Repetir", fg, actionRunCallback<RepeatAction>(), 36.dp)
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
 * Estado optimista del corazón. El toggle remoto (`LibraryRepository`) puede
 * fallar o tardar; guardamos el último valor pulsado para que el icono cambie
 * al instante, y Room sigue siendo la fuente de verdad al reiniciar proceso.
 */
private object WidgetFavoriteState {
    private val states = ConcurrentHashMap<String, Boolean>()

    fun get(trackId: String): Boolean? = states[trackId]

    fun set(trackId: String, favorite: Boolean) {
        states[trackId] = favorite
    }
}

/** Caché de carátulas: lectura síncrona + descarga en background con repintado. */
private object ArtworkCache {
    private val sourceCache = object : LruCache<String, Bitmap>(8) {}
    private val roundedCache = object : LruCache<String, Bitmap>(16) {}
    private val accents = object : LruCache<String, Int>(8) {}
    private val inFlight = ConcurrentHashMap<String, Job>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Solo caché: jamás bloquea `provideGlance`. */
    fun peek(url: String): Bitmap? = sourceCache.get(url)

    fun accentFor(url: String?): Int? = url?.let { accents.get(it) }

    /** Dispara la descarga una sola vez por URL y repinta al terminar. */
    fun ensureLoaded(url: String?, appContext: Context) {
        if (url.isNullOrBlank() || peek(url) != null) return
        synchronized(inFlight) {
            if (inFlight.containsKey(url)) return
            val job = scope.launch {
                val bitmap = runCatching { download(url) }
                    .onFailure { Log.w(TAG, "artwork download failed: $url", it) }
                    .getOrNull()
                inFlight.remove(url)
                if (bitmap != null) {
                    sourceCache.put(url, bitmap)
                    accents.put(url, dominantColor(bitmap))
                    Log.d(TAG, "artwork ready: $url, accent=${accentFor(url)}")
                    withContext(Dispatchers.Main.immediate) {
                        MusicWidget().updateAll(appContext)
                    }
                }
            }
            inFlight[url] = job
        }
    }

    fun rounded(url: String, src: Bitmap, sizePx: Int, radiusPx: Float): Bitmap? {
        if (sizePx <= 0) return null
        val key = "$url@$sizePx@${radiusPx.toInt()}"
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

    private fun download(url: String): Bitmap? {
        val connection = URL(url).openConnection().apply {
            connectTimeout = 5_000
            readTimeout = 5_000
        }
        return connection.getInputStream().use { BitmapFactory.decodeStream(it) }
            ?.let { downscale(it) }
    }

    /** Color representativo de la carátula para el degradado del widget. */
    private fun dominantColor(src: Bitmap): Int {
        val small = Bitmap.createScaledBitmap(src, 24, 24, true)
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var best = 0
        var bestScore = -1f
        for (y in 0 until small.height) {
            for (x in 0 until small.width) {
                val c = small.getPixel(x, y)
                val r = AndroidColor.red(c)
                val g = AndroidColor.green(c)
                val b = AndroidColor.blue(c)
                val max = maxOf(r, g, b)
                val min = minOf(r, g, b)
                val sat = if (max == 0) 0f else (max - min).toFloat() / max
                val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                val score = sat * (1f - abs(lum - 0.5f))
                if (score > bestScore) {
                    bestScore = score
                    best = c
                }
                rSum += r
                gSum += g
                bSum += b
            }
        }
        val n = small.width * small.height
        val average = AndroidColor.rgb(
            (rSum / n).toInt(),
            (gSum / n).toInt(),
            (bSum / n).toInt(),
        )
        return if (bestScore > 0.15f) best or 0xFF000000.toInt() else average
    }

    private fun downscale(src: Bitmap): Bitmap {
        val max = 256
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

/** Fondo degradado del acento con esquinas redondeadas. */
private object GradientCache {
    private val cache = object : LruCache<String, Bitmap>(8) {}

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
            Path().apply { addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW) },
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

/**
 * Título con `Text` nativo de Glance (TextView estándar = seguro en cualquier
 * launcher). `maxLines = 1` trunca con ellipsis; el marquee no es viable en
 * RemoteViews sobre HwLauncher.
 */
@Composable
private fun WidgetTitle(text: String, color: Color, sizeSp: Int) {
    Text(
        text = text,
        style = TextStyle(
            color = ColorProvider(color),
            fontSize = sizeSp.sp,
            fontWeight = FontWeight.Bold,
        ),
        maxLines = 1,
        modifier = GlanceModifier.fillMaxWidth(),
    )
}

/**
 * Botón con feedback visual de pulsación: el `selector` drawable de fondo
 * reacciona a `state_pressed` cuando RemoteViews aplica el PendingIntent.
 */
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
        modifier = GlanceModifier
            .size(size)
            .background(ImageProvider(R.drawable.widget_button_bg))
            .padding((size.value * 0.20f).dp)
            .clickable(action),
        colorFilter = ColorFilter.tint(ColorProvider(tint)),
    )
}

/** Carátula en px, con tope para no inflar el RemoteViews. */
private fun artPx(dp: Int, density: Float): Int =
    (dp * density).toInt().coerceAtMost(192).coerceAtLeast(1)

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
 * hilo principal. Además se restaura la cola si el proceso estaba muerto.
 */
private suspend fun <T> withPlayer(
    context: Context,
    block: suspend (PlayerHolder) -> T,
): T = withContext(Dispatchers.Main.immediate) {
    val holder = entryPoint(context).playerHolder()
    holder.restoreIfIdle()
    block(holder)
}

/** Repinta el widget y registra cualquier fallo, sin ocultarlo. */
private suspend fun repaint(context: Context, glanceId: GlanceId, what: String) {
    runCatching { MusicWidget().update(context, glanceId) }
        .onFailure { Log.e(TAG, "repaint failed after $what", it) }
}

class PlayPauseAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        runCatching {
            withPlayer(context) { holder ->
                val before = holder.isPlaying.value
                holder.togglePlayPause()
                // `_isPlaying` lo actualiza el listener de Media3 de forma
                // asíncrona: esperamos a que cambie para no repintar el icono
                // viejo (bug: play no cambiaba a pause).
                withTimeoutOrNull(800) { holder.isPlaying.first { it != before } }
            }
            repaint(context, glanceId, "play/pause")
        }.onFailure { Log.e(TAG, "play/pause action failed", it) }
    }
}

class NextAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        runCatching {
            withPlayer(context) { it.seekToNext() }
            repaint(context, glanceId, "next")
        }.onFailure { Log.e(TAG, "next action failed", it) }
    }
}

class PreviousAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        runCatching {
            withPlayer(context) { it.seekToPrevious() }
            repaint(context, glanceId, "previous")
        }.onFailure { Log.e(TAG, "previous action failed", it) }
    }
}

class FavoriteAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        runCatching {
            val trackId = withPlayer(context) { it.nowPlaying.value?.trackId }
            if (trackId == null) {
                Log.w(TAG, "favorite: no trackId (player empty)")
                return@runCatching
            }
            val repo = entryPoint(context).libraryRepository()
            val current = runCatching { repo.getSong(trackId)?.isFavorite }
                .onFailure { Log.w(TAG, "favorite: getSong failed", it) }
                .getOrNull()
                ?: WidgetFavoriteState.get(trackId)
                ?: false
            val next = !current
            Log.d(TAG, "favorite toggle: $trackId $current -> $next")

            // Estado optimista ANTES de escribir: el icono cambia siempre,
            // incluso si el proveedor remoto falla.
            WidgetFavoriteState.set(trackId, next)
            // `toggleFavorite` hace Room primero y sync al servidor después; el
            // sync puede lanzar. No debe impedir el repintado ni tumbar el
            // receiver, así que se captura y se registra por separado.
            runCatching { repo.toggleFavorite(trackId, next) }
                .onFailure { Log.e(TAG, "favorite: remote sync failed (Room write likely done)", it) }
            repaint(context, glanceId, "favorite")
        }.onFailure { Log.e(TAG, "favorite action failed", it) }
    }
}

class ShuffleAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        runCatching {
            withPlayer(context) { holder ->
                holder.setShuffleEnabled(!holder.shuffleEnabled.value)
            }
            repaint(context, glanceId, "shuffle")
        }.onFailure { Log.e(TAG, "shuffle action failed", it) }
    }
}

class RepeatAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        runCatching {
            withPlayer(context) { it.cycleRepeatMode() }
            repaint(context, glanceId, "repeat")
        }.onFailure { Log.e(TAG, "repeat action failed", it) }
    }
}
