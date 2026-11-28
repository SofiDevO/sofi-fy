package com.sofi.music.feature.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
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
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.toBitmap
import com.sofi.music.core.designsystem.theme.FavoriteRed
import com.sofi.music.core.media.PlayerHolder
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.ui.components.coverArtCacheKey
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "SofiWidget"

/**
 * Fase 8 · Widget Glance.
 *
 * Reglas aprendidas en QA física (Huawei / Android 10, API 29):
 * - Solo vistas estándar de RemoteViews: HwLauncher no infla vistas custom.
 * - `provideGlance` NUNCA hace red ni lanza repintados: pinta solo con caché.
 * - Toda actualización pasa por [WidgetRefresher] (coalescente) para no
 *   cancelar sesiones de Glance entre sí (causa de los delays de 30/50 s).
 * - Las carátulas se cargan con Coil usando `coverArtCacheKey`, la MISMA clave
 *   estable que [com.sofi.music.core.ui.components.CoverImage]: Subsonic
 *   regenera `t`/`s` en cada URL, así que la URL completa nunca sirve de clave.
 * - Siempre se pinta una carátula (real o placeholder) para que el layout no
 *   cambie entre repintados y ningún control "desaparezca".
 */
class MusicWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(
        setOf(
            androidx.compose.ui.unit.DpSize(110.dp, 50.dp),
            androidx.compose.ui.unit.DpSize(250.dp, 50.dp),
            androidx.compose.ui.unit.DpSize(360.dp, 50.dp),
            androidx.compose.ui.unit.DpSize(250.dp, 110.dp),
            androidx.compose.ui.unit.DpSize(360.dp, 110.dp),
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

        // Solo caché. La descarga la gestiona WidgetRefresher en background.
        val accent = ArtworkCache.accentFor(url)
            ?: holder.accentArgb.value
            ?: DEFAULT_ACCENT
        val artSmall = ArtworkCache.artwork(url, accent, artPx(38, density), 8f * density)
        val artMedium = ArtworkCache.artwork(url, accent, artPx(52, density), 8f * density)
        val artLarge = ArtworkCache.artwork(url, accent, artPx(64, density), 10f * density)

        val favorite = track?.let { t ->
            WidgetFavoriteState.get(t.trackId)
                ?: runCatching { entry.libraryRepository().getSong(t.trackId)?.isFavorite }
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
            val widthPx = ((size.width.value * density) / 2f).toInt().coerceAtLeast(1)
            val heightPx = ((size.height.value * density) / 2f).toInt().coerceAtLeast(1)
            val gradient = GradientCache.get(accent, widthPx, heightPx, 4f * density)
            val openPlayer = actionStartActivity(
                context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName),
            )

            // IMPORTANTE: sin `clickable` en el Box raíz. Si el fondo captura
            // toques, un tap unos milímetros al lado de un botón abre la app.
            // Solo la carátula y el bloque de texto abren el reproductor.
            Box(modifier = GlanceModifier.fillMaxSize()) {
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
                                horizontal = if (narrow) 2.dp else 6.dp,
                                vertical = 0.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val artwork = if (narrow) artSmall else artMedium
                        if (showArtwork && artwork != null) {
                            Image(
                                provider = ImageProvider(artwork),
                                contentDescription = "Carátula",
                                contentScale = ContentScale.Crop,
                                modifier = GlanceModifier
                                    .size(if (narrow) 38.dp else 52.dp)
                                    .clickable(openPlayer),
                            )
                            Spacer(GlanceModifier.width(if (narrow) 2.dp else 8.dp))
                        }
                        if (!narrow) {
                            Column(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .clickable(openPlayer),
                            ) {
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
                            GlanceIcon(
                                icon = if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                                contentDescription = "Play/Pausa",
                                tint = fg,
                                action = actionRunCallback<PlayPauseAction>(),
                                size = if (narrow) 30.dp else 44.dp,
                            )
                            Spacer(GlanceModifier.width(if (narrow) 4.dp else 10.dp))
                            GlanceIcon(
                                icon = R.drawable.ic_widget_next,
                                contentDescription = "Siguiente",
                                tint = fg,
                                action = actionRunCallback<NextAction>(),
                                size = if (narrow) 30.dp else 44.dp,
                            )
                            if (!narrow && showFavorite) {
                                // Gap claramente mayor entre controles y corazón.
                                Spacer(GlanceModifier.width(20.dp))
                                GlanceIcon(
                                    icon = if (favorite) R.drawable.ic_widget_heart else R.drawable.ic_widget_heart_outline,
                                    contentDescription = if (favorite) "Quitar de favoritos" else "Añadir a favoritos",
                                    tint = FavoriteRed,
                                    action = actionRunCallback<FavoriteAction>(),
                                    size = 44.dp,
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (showArtwork && artLarge != null) {
                                Image(
                                    provider = ImageProvider(artLarge),
                                    contentDescription = "Carátula",
                                    contentScale = ContentScale.Crop,
                                    modifier = GlanceModifier
                                        .size(64.dp)
                                        .clickable(openPlayer),
                                )
                                Spacer(GlanceModifier.width(10.dp))
                            }
                            Column(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .clickable(openPlayer),
                            ) {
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
                                // La barra vive dentro del bloque de texto: así
                                // no consume una fila extra y cabe en 110 dp.
                                if (showProgress) {
                                    LinearProgressIndicator(
                                        progress = progress,
                                        modifier = GlanceModifier.fillMaxWidth().height(3.dp),
                                        color = ColorProvider(fg),
                                        backgroundColor = ColorProvider(fg.copy(alpha = 0.22f)),
                                    )
                                }
                            }
                            if (showFavorite) {
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(
                                    icon = if (favorite) R.drawable.ic_widget_heart else R.drawable.ic_widget_heart_outline,
                                    contentDescription = if (favorite) "Quitar de favoritos" else "Añadir a favoritos",
                                    tint = FavoriteRed,
                                    action = actionRunCallback<FavoriteAction>(),
                                    size = 44.dp,
                                )
                            }
                        }
                        // Sin Spacer(defaultWeight()): era el "acolchado" en eje Y.
                        Spacer(GlanceModifier.height(2.dp))
                        if (showControls) {
                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GlanceIcon(R.drawable.ic_widget_prev, "Anterior", fg, actionRunCallback<PreviousAction>(), 44.dp)
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play, "Play/Pausa", fg, actionRunCallback<PlayPauseAction>(), 44.dp)
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(R.drawable.ic_widget_next, "Siguiente", fg, actionRunCallback<NextAction>(), 44.dp)
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(R.drawable.ic_widget_shuffle, "Aleatorio", fg, actionRunCallback<ShuffleAction>(), 44.dp)
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(R.drawable.ic_widget_repeat, "Repetir", fg, actionRunCallback<RepeatAction>(), 44.dp)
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
 * ÚNICA fuente de repintados. Coalesce ráfagas (estado + progreso + acciones +
 * fin de descarga) en una sola sesión de Glance, evitando que se cancelen
 * entre sí y produzcan renders parciales a los 30/50 s.
 */
object WidgetRefresher {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pending: Job? = null

    fun request(context: Context) {
        val app = context.applicationContext
        synchronized(this) {
            pending?.cancel()
            pending = scope.launch {
                delay(60) // agrupa las emisiones que llegan juntas
                val holder = EntryPointAccessors
                    .fromApplication(app, WidgetEntryPoint::class.java)
                    .playerHolder()
                val url = holder.nowPlaying.value?.coverArtUrl
                // Lanza la carga sin bloquear; si ya está en caché no hace nada.
                ArtworkCache.ensureInBackground(url, app)
                MusicWidget().updateAll(app)
            }
        }
    }
}

/** Estado optimista del corazón: el icono cambia al instante. */
private object WidgetFavoriteState {
    private val states = ConcurrentHashMap<String, Boolean>()
    fun get(trackId: String): Boolean? = states[trackId]
    fun set(trackId: String, favorite: Boolean) {
        states[trackId] = favorite
    }
}

/**
 * Caché de carátulas compartida con la app vía Coil.
 *
 * La clave es [coverArtCacheKey] (el `id` de la URL), NO la URL completa:
 * Subsonic genera `salt = UUID.randomUUID()` y `token = md5(pwd+salt)` en cada
 * `buildUrl`, así que la URL cambia en cada lectura y una caché por URL nunca
 * acierta → bucle de descargas → carátula que nunca aparece.
 */
private object ArtworkCache {
    private val bitmaps = object : LruCache<String, Bitmap>(12) {}
    private val roundedCache = object : LruCache<String, Bitmap>(24) {}
    private val accents = object : LruCache<String, Int>(12) {}
    private val inFlight = ConcurrentHashMap<String, Job>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun key(url: String) = coverArtCacheKey(url)

    fun peek(url: String?): Bitmap? = url?.let { bitmaps.get(key(it)) }
    fun accentFor(url: String?): Int? = url?.let { accents.get(key(it)) }

    /** Siempre devuelve un bitmap: real o placeholder. El layout nunca cambia. */
    fun artwork(url: String?, accent: Int, sizePx: Int, radiusPx: Float): Bitmap? {
        if (sizePx <= 0) return null
        val src = peek(url)
        val cacheKey = "${key(url.orEmpty())}@$sizePx@${radiusPx.toInt()}@${src != null}"
        roundedCache.get(cacheKey)?.let { return it }
        val out = if (src != null) {
            round(src, sizePx, radiusPx)
        } else {
            placeholder(accent, sizePx, radiusPx)
        }
        roundedCache.put(cacheKey, out)
        return out
    }

    /** Descarga con Coil: reutiliza el disk cache de 500 MB de la app. */
    suspend fun load(context: Context, url: String): Boolean {
        val k = key(url)
        val request = ImageRequest.Builder(context)
            .data(url)
            .memoryCacheKey(k)
            .diskCacheKey(k)
            .size(256, 256)
            .build()
        val result = SingletonImageLoader.get(context).execute(request)
        val bitmap = result.image?.toBitmap() ?: return false
        bitmaps.put(k, bitmap)
        accents.put(k, dominantColor(bitmap))
        Log.d(TAG, "artwork ready via Coil: key=$k, accent=${accents.get(k)}")
        return true
    }

    fun ensureInBackground(url: String?, appContext: Context) {
        if (url.isNullOrBlank()) return
        val k = key(url)
        if (peek(url) != null) return
        synchronized(inFlight) {
            if (inFlight.containsKey(k)) return
            inFlight[k] = scope.launch {
                val ok = runCatching { load(appContext, url) }
                    .onFailure { Log.w(TAG, "Coil artwork failed: $k", it) }
                    .getOrDefault(false)
                inFlight.remove(k)
                if (ok) WidgetRefresher.request(appContext)
            }
        }
    }

    private fun round(src: Bitmap, sizePx: Int, radiusPx: Float): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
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
        Canvas(out).drawRoundRect(
            RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
            radiusPx,
            radiusPx,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader },
        )
        return out
    }

    /** Placeholder tonal mientras llega la carátula: nunca un hueco vacío. */
    private fun placeholder(accent: Int, sizePx: Int, radiusPx: Float): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val base = Color(accent)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, sizePx.toFloat(), sizePx.toFloat(),
                intArrayOf(
                    blend(base, Color.White, 0.25f).toArgb(),
                    blend(base, Color.Black, 0.55f).toArgb(),
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        Canvas(out).drawRoundRect(
            RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
            radiusPx,
            radiusPx,
            paint,
        )
        return out
    }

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
        return if (bestScore > 0.15f) {
            best or 0xFF000000.toInt()
        } else {
            AndroidColor.rgb((rSum / n).toInt(), (gSum / n).toInt(), (bSum / n).toInt())
        }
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
        val base = Color(accent)
        val rect = RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, widthPx.toFloat(), heightPx.toFloat(),
                intArrayOf(
                    blend(base, Color.White, 0.22f).toArgb(),
                    blend(base, Color.Black, 0.30f).toArgb(),
                    blend(base, Color.Black, 0.82f).toArgb(),
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
        val highlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                widthPx * 0.18f, 0f, widthPx * 0.9f,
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
}

private fun blend(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = 1f,
)

/** Título con `Text` nativo de Glance (TextView estándar, seguro en HwLauncher). */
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
 * Botón con área táctil grande y feedback `state_pressed`.
 * El padding interior deja el icono legible sin reducir el target.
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

/** Carátula en px con tope para no inflar el RemoteViews. */
private fun artPx(dp: Int, density: Float): Int =
    (dp * density).toInt().coerceAtMost(192).coerceAtLeast(1)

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

/** Glance corre en Dispatchers.Default; Media3 exige el hilo principal. */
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
        runCatching {
            withPlayer(context) { holder ->
                val before = holder.isPlaying.value
                holder.togglePlayPause()
                // PlayerHolder actualiza _isPlaying de forma optimista, pero
                // esperamos la confirmación del listener por si acaso.
                withTimeoutOrNull(500) { holder.isPlaying.first { it != before } }
            }
            WidgetRefresher.request(context)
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
            WidgetRefresher.request(context)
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
            WidgetRefresher.request(context)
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
                Log.w(TAG, "favorite: no trackId")
                return@runCatching
            }
            val repo = entryPoint(context).libraryRepository()
            val current = runCatching { repo.getSong(trackId)?.isFavorite }.getOrNull()
                ?: WidgetFavoriteState.get(trackId)
                ?: false
            val next = !current
            Log.d(TAG, "favorite toggle: $trackId $current -> $next")
            WidgetFavoriteState.set(trackId, next)
            // Room primero; el sync remoto puede fallar y no debe impedir
            // el repintado ni tumbar el receiver.
            runCatching { repo.toggleFavorite(trackId, next) }
                .onFailure { Log.e(TAG, "favorite: remote sync failed", it) }
            WidgetRefresher.request(context)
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
            WidgetRefresher.request(context)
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
            WidgetRefresher.request(context)
        }.onFailure { Log.e(TAG, "repeat action failed", it) }
    }
}
