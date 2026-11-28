package com.sofi.music.feature.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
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
import androidx.glance.layout.fillMaxHeight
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
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "SofiWidget"

/**
 * Fase 8 · Widget Glance.
 *
 * Lección de QA física (Huawei / Android 10): un MediaSession (notificación /
 * lock screen) es un objeto vivo en el mismo proceso; un widget lo dibuja OTRO
 * proceso desde un `RemoteViews` serializado. Spotify / Huawei Music lo hacen
 * simple: un servicio en primer plano llama a `updateAppWidget` directamente
 * en el listener de Media3 con un RemoteViews minúsculo.
 *
 * Por eso aquí:
 * - `SizeMode.Responsive` con 2 tamaños (no 5): el Parcel era minúsculo
 *   incluso así, porque el fondo es un ColorProvider y no un bitmap.
 * - Fondo de COLOR SÓLIDO, sin bitmap de gradiente: cero bitmaps grandes en
 *   el Parcel. El color se deriva del acento de la carátula.
 * - Carátulas desde el disk cache de Coil con clave estable (Subsonic
 *   regenera salt+token en cada URL), copiadas a ARGB_8888 (HARDWARE no se
 *   puede leer ni parcelar).
 * - `WidgetLastTrack`: snapshot persistido para que al morir el proceso el
 *   widget siga mostrando la última canción (equivalente al MediaSession).
 * - Todo el contenido usa vistas estándar: HwLauncher no infla vistas custom.
 */
class MusicWidget : GlanceAppWidget() {

    /**
     * Dos tamaños, no cinco. Con `Single`, HwLauncher reporta un ancho pequeño
     * en las opciones y `LocalSize` entraba en modo "narrow" (ocultando Anterior
     * y corazón) aunque el widget ocupe toda la pantalla. Con 2 variantes el
     * parcel sigue siendo mínimo (fondo de color + 1 bitmap de 128 px) y
     * `LocalSize` da al menos 250 dp.
     */
    override val sizeMode = SizeMode.Responsive(
        setOf(
            androidx.compose.ui.unit.DpSize(250.dp, 50.dp),
            androidx.compose.ui.unit.DpSize(250.dp, 110.dp),
        ),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entry = entryPoint(context)
        val holder = entry.playerHolder()
        val live = holder.nowPlaying.value
        val last = WidgetLastTrack.load(context)
        val trackId = live?.trackId ?: last?.trackId
        val title = live?.title ?: last?.title ?: "Nada reproduciendo"
        val artist = live?.artist ?: last?.artist
        val url = live?.coverArtUrl ?: last?.coverArtUrl
        val playing = holder.isPlaying.value
        val pos = holder.position.value
        val dur = holder.duration.value
        val progress = if (dur > 0L) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val density = context.resources.displayMetrics.density
        // Fondo oscuro translúcido FIJO (como Huawei Music): sin acento
        // dinámico, sin bitmap de degradado, sin cálculo de color. Un único
        // ColorProvider en el Parcel → el launcher lo aplica al instante.
        val artwork = ArtworkCache.artwork(url, artPx(40, density), 8f * density)

        val favorite = trackId?.let { tid ->
            WidgetFavoriteState.get(tid)
                ?: runCatching { entry.libraryRepository().getSong(tid)?.isFavorite }
                    .getOrNull()
                ?: false
        } ?: false
        val showArtwork = WidgetPrefs.showArtwork(context)
        val showProgress = WidgetPrefs.showProgress(context)
        val showFavorite = WidgetPrefs.showFavorite(context)
        val showControls = WidgetPrefs.showControls(context)

        provideContent {
            val size = LocalSize.current
            val compact = size.height < 90.dp
            val narrow = size.width < 180.dp
            val openPlayer = actionStartActivity(
                context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName),
            )

            // Sin clickable en el fondo: un tap junto a un botón no abre la app.
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(ColorProvider(BACKGROUND)),
            ) {
                if (compact) {
                    // Carátula a TODO el alto a la izquierda; a la derecha,
                    // los textos arriba, un separador, y los controles abajo.
                    // Límite de Glance: ≤10 hijos por Row/Column, así que los
                    // botones van en sub-Rows anidados.
                    Row(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .padding(horizontal = if (narrow) 4.dp else 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 1) Carátula a todo el alto.
                        if (showArtwork && artwork != null) {
                            Image(
                                provider = ImageProvider(artwork),
                                contentDescription = "Carátula",
                                contentScale = ContentScale.Crop,
                                modifier = GlanceModifier
                                    .width(if (narrow) 44.dp else 52.dp)
                                    .fillMaxHeight()
                                    .clickable(openPlayer),
                            )
                            Spacer(GlanceModifier.width(if (narrow) 6.dp else 10.dp))
                        }
                        // 2) Columna derecha.
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            if (!narrow) {
                                // Textos arriba (clicables → abren la app).
                                Column(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .clickable(openPlayer),
                                ) {
                                    WidgetTitle(title, FOREGROUND, 14)
                                    if (!artist.isNullOrBlank()) {
                                        Text(
                                            text = artist,
                                            style = TextStyle(
                                                color = ColorProvider(FOREGROUND.copy(alpha = 0.72f)),
                                                fontSize = 11.sp,
                                            ),
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Spacer(GlanceModifier.height(3.dp))
                                Box(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(ColorProvider(SEPARATOR)),
                                ) {}
                                Spacer(GlanceModifier.height(4.dp))
                            }
                            // Empuja los controles al pie de la columna.
                            Spacer(GlanceModifier.defaultWeight())
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (showControls) {
                                        if (!narrow) {
                                            GlanceIcon(
                                                R.drawable.ic_widget_prev, "Anterior", FOREGROUND,
                                                actionRunCallback<PreviousAction>(), 24.dp,
                                            )
                                            Spacer(GlanceModifier.width(4.dp))
                                        }
                                        GlanceIcon(
                                            if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                                            "Play/Pausa", FOREGROUND, actionRunCallback<PlayPauseAction>(), 26.dp,
                                        )
                                        Spacer(GlanceModifier.width(4.dp))
                                        GlanceIcon(
                                            R.drawable.ic_widget_next, "Siguiente", FOREGROUND,
                                            actionRunCallback<NextAction>(), 24.dp,
                                        )
                                    }
                                }
                                if (!narrow) {
                                    Spacer(GlanceModifier.width(8.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (showControls) {
                                            GlanceIcon(R.drawable.ic_widget_shuffle, "Aleatorio", FOREGROUND, actionRunCallback<ShuffleAction>(), 24.dp)
                                            Spacer(GlanceModifier.width(4.dp))
                                            GlanceIcon(R.drawable.ic_widget_repeat, "Repetir", FOREGROUND, actionRunCallback<RepeatAction>(), 24.dp)
                                        }
                                        if (showFavorite) {
                                            if (showControls) Spacer(GlanceModifier.width(8.dp))
                                            GlanceIcon(
                                                if (favorite) R.drawable.ic_widget_heart else R.drawable.ic_widget_heart_outline,
                                                if (favorite) "Quitar de favoritos" else "Añadir a favoritos",
                                                FavoriteRed, actionRunCallback<FavoriteAction>(), 24.dp,
                                            )
                                        }
                                    }
                                }
                            }
                            // En 2x1 centra verticalmente la única fila.
                            if (narrow) Spacer(GlanceModifier.defaultWeight())
                        }
                    }
                } else {
                    Column(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (showArtwork && artwork != null) {
                                Image(
                                    provider = ImageProvider(artwork),
                                    contentDescription = "Carátula",
                                    contentScale = ContentScale.Crop,
                                    modifier = GlanceModifier
                                        .size(64.dp)
                                        .clickable(openPlayer),
                                )
                                Spacer(GlanceModifier.width(12.dp))
                            }
                            Column(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .clickable(openPlayer),
                            ) {
                                WidgetTitle(title, FOREGROUND, 16)
                                if (!artist.isNullOrBlank()) {
                                    Text(
                                        text = artist,
                                        style = TextStyle(
                                            color = ColorProvider(FOREGROUND.copy(alpha = 0.72f)),
                                            fontSize = 12.sp,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                                if (showProgress) {
                                    LinearProgressIndicator(
                                        progress = progress,
                                        modifier = GlanceModifier.fillMaxWidth().height(3.dp),
                                        color = ColorProvider(FOREGROUND),
                                        backgroundColor = ColorProvider(FOREGROUND.copy(alpha = 0.22f)),
                                    )
                                }
                            }
                            if (showFavorite) {
                                Spacer(GlanceModifier.width(12.dp))
                                GlanceIcon(
                                    if (favorite) R.drawable.ic_widget_heart else R.drawable.ic_widget_heart_outline,
                                    if (favorite) "Quitar de favoritos" else "Añadir a favoritos",
                                    FavoriteRed, actionRunCallback<FavoriteAction>(), 36.dp,
                                )
                            }
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        if (showControls) {
                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GlanceIcon(R.drawable.ic_widget_prev, "Anterior", FOREGROUND, actionRunCallback<PreviousAction>(), 36.dp)
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play, "Play/Pausa", FOREGROUND, actionRunCallback<PlayPauseAction>(), 40.dp)
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(R.drawable.ic_widget_next, "Siguiente", FOREGROUND, actionRunCallback<NextAction>(), 36.dp)
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(R.drawable.ic_widget_shuffle, "Aleatorio", FOREGROUND, actionRunCallback<ShuffleAction>(), 36.dp)
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(R.drawable.ic_widget_repeat, "Repetir", FOREGROUND, actionRunCallback<RepeatAction>(), 36.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        /** ~40 % negro, translúcido sobre el wallpaper, como Huawei Music. */
        private val BACKGROUND = Color(0x66000000)
        private val FOREGROUND = Color(0xFFF7F7F7)
        /** Separador entre textos y controles (blanco al 20 %). */
        private val SEPARATOR = Color(0x33FFFFFF)
    }
}

/**
 * Repintado directo, estilo `MediaSession`: sin delay, sin coalescer, sin
 * cancelar sesiones. El RemoteViews ahora es pequeño, así que el launcher lo
 * aplica en cuanto llega.
 */
object WidgetRefresher {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val gate = Mutex()
    private val dirty = AtomicBoolean(false)

    /**
     * Repinta directo (sin delay) pero serializado: si llegan más peticiones
     * mientras se pinta, se marca `dirty` y se hace una pasada extra al
     * terminar. Nunca se cancela una sesión de Glance en curso (cancelarla
     * era la causa de los datos que tardaban en actualizarse).
     */
    fun request(context: Context) {
        dirty.set(true)
        val app = context.applicationContext
        scope.launch {
            if (!gate.tryLock()) return@launch
            try {
                do {
                    dirty.set(false)
                    val holder = EntryPointAccessors
                        .fromApplication(app, WidgetEntryPoint::class.java)
                        .playerHolder()
                    val live = holder.nowPlaying.value
                    if (live != null) WidgetLastTrack.save(app, live)
                    val url = live?.coverArtUrl ?: WidgetLastTrack.load(app)?.coverArtUrl
                    ArtworkCache.ensureInBackground(url, app)
                    MusicWidget().updateAll(app)
                } while (dirty.get())
            } finally {
                gate.unlock()
            }
        }
    }
}

/** Estado optimista del corazón, con rollback si el backend falla. */
private object WidgetFavoriteState {
    private val states = ConcurrentHashMap<String, Boolean>()
    fun get(trackId: String): Boolean? = states[trackId]
    fun set(trackId: String, favorite: Boolean) {
        states[trackId] = favorite
    }
}

/** Caché de carátulas vía Coil (comparte el disk cache de 500 MB de la app). */
private object ArtworkCache {
    private val bitmaps = object : LruCache<String, Bitmap>(12) {}
    private val roundedCache = object : LruCache<String, Bitmap>(16) {}
    private val inFlight = ConcurrentHashMap<String, Job>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun key(url: String) = coverArtCacheKey(url)

    fun peek(url: String?): Bitmap? = url?.let { bitmaps.get(key(it)) }

    /** Siempre devuelve un bitmap: real o placeholder. El layout nunca cambia. */
    fun artwork(url: String?, sizePx: Int, radiusPx: Float): Bitmap? {
        if (sizePx <= 0) return null
        val src = peek(url)
        val cacheKey = "${key(url.orEmpty())}@$sizePx@${radiusPx.toInt()}@${src != null}"
        roundedCache.get(cacheKey)?.let { return it }
        val out = if (src != null) round(src, sizePx, radiusPx) else placeholder(sizePx, radiusPx)
        roundedCache.put(cacheKey, out)
        return out
    }

    suspend fun load(context: Context, url: String): Boolean {
        val k = key(url)
        val request = ImageRequest.Builder(context)
            .data(url)
            .memoryCacheKey(k)
            .diskCacheKey(k)
            .size(128, 128)
            .build()
        val raw = SingletonImageLoader.get(context).execute(request).image?.toBitmap()
            ?: return false
        // HARDWARE no permite getPixel() y no es parcelable hacia RemoteViews.
        val bitmap = if (raw.config == Bitmap.Config.HARDWARE) {
            raw.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            raw
        }
        bitmaps.put(k, bitmap)
        Log.d(TAG, "artwork ready via Coil: key=$k")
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

    /** Placeholder gris oscuro fijo mientras llega la carátula. */
    private fun placeholder(sizePx: Int, radiusPx: Float): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(58, 58, 60)
        }
        Canvas(out).drawRoundRect(
            RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
            radiusPx,
            radiusPx,
            paint,
        )
        return out
    }
}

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
            .padding((size.value * 0.16f).dp)
            .clickable(action),
        colorFilter = ColorFilter.tint(ColorProvider(tint)),
    )
}

private fun artPx(dp: Int, density: Float): Int =
    (dp * density).toInt().coerceAtMost(128).coerceAtLeast(1)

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

/**
 * Repinta por las DOS vías: `update(glanceId)` (widget concreto) y
 * `updateAll` vía WidgetRefresher. HwLauncher a veces ignora una de las dos.
 */
private suspend fun repaint(context: Context, glanceId: GlanceId) {
    runCatching { MusicWidget().update(context, glanceId) }
        .onFailure { Log.e(TAG, "repaint failed", it) }
    WidgetRefresher.request(context)
}

class PlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        runCatching {
            withPlayer(context) { holder ->
                val before = holder.isPlaying.value
                holder.togglePlayPause() // _isPlaying optimista
                withTimeoutOrNull(500) { holder.isPlaying.first { it != before } }
            }
            repaint(context, glanceId)
        }.onFailure { Log.e(TAG, "play/pause action failed", it) }
    }
}

class NextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        runCatching {
            withPlayer(context) { it.seekToNext() }
            repaint(context, glanceId)
        }.onFailure { Log.e(TAG, "next action failed", it) }
    }
}

class PreviousAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        runCatching {
            withPlayer(context) { it.seekToPrevious() }
            repaint(context, glanceId)
        }.onFailure { Log.e(TAG, "previous action failed", it) }
    }
}

class FavoriteAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        runCatching {
            val liveId = withPlayer(context) { it.nowPlaying.value?.trackId }
            val trackId = liveId ?: WidgetLastTrack.load(context)?.trackId
            if (trackId == null) {
                Log.w(TAG, "favorite: no trackId")
                return@runCatching
            }
            val repo = entryPoint(context).libraryRepository()
            val previous = WidgetFavoriteState.get(trackId)
                ?: runCatching { repo.getSong(trackId)?.isFavorite }.getOrNull()
                ?: false
            val next = !previous
            Log.d(TAG, "favorite toggle: $trackId $previous -> $next")

            // 1) Feedback instantáneo.
            WidgetFavoriteState.set(trackId, next)
            repaint(context, glanceId)

            // 2) Backend (Result.Error NO lanza; se inspecciona).
            val success = runCatching { repo.setSongFavoriteWithSync(trackId, next) }
                .onFailure { Log.e(TAG, "favorite sync threw", it) }
                .getOrDefault(false)

            // 3) Rollback si falló.
            if (!success) {
                Log.w(TAG, "favorite sync failed; rollback $next -> $previous")
                WidgetFavoriteState.set(trackId, previous)
                runCatching { repo.revertSongFavoriteLocal(trackId, previous) }
                    .onFailure { Log.e(TAG, "favorite rollback failed", it) }
                repaint(context, glanceId)
            }
        }.onFailure { Log.e(TAG, "favorite action failed", it) }
    }
}

class ShuffleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        runCatching {
            withPlayer(context) { holder -> holder.setShuffleEnabled(!holder.shuffleEnabled.value) }
            repaint(context, glanceId)
        }.onFailure { Log.e(TAG, "shuffle action failed", it) }
    }
}

class RepeatAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        runCatching {
            withPlayer(context) { it.cycleRepeatMode() }
            repaint(context, glanceId)
        }.onFailure { Log.e(TAG, "repeat action failed", it) }
    }
}
