package com.sofi.music.feature.widget

import android.appwidget.AppWidgetManager
import android.widget.RemoteViews
import android.content.ComponentName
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
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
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
import com.sofi.music.core.media.PlayerHolder
import com.sofi.music.core.providers.LibraryRepository
import com.sofi.music.core.common.coverArtCacheKey
import com.sofi.music.core.common.offlineArtUri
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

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
        provideContent {
            // Fase F: read state INSIDE provideContent so it's re-read on each render.
            val holder = entryPoint(context).playerHolder()
            val live = holder.nowPlaying.value
            val last = WidgetLastTrack.load(context)
            val trackId = live?.trackId ?: last?.trackId
            val title = live?.title ?: last?.title ?: "Nada reproduciendo"
            val artist = live?.artist ?: last?.artist
            val url = live?.coverArtUrl ?: last?.coverArtUrl
            val playing = holder.isPlaying.value
            Log.d(TAG, "provideContent: live=${live?.trackId}, playing=$playing, title=$title")
            val density = context.resources.displayMetrics.density
            val artwork = ArtworkCache.artworkOrLoad(url, artPx(72, density), 8f * density, context)
            val showArtwork = WidgetPrefs.showArtwork(context)
            val showControls = WidgetPrefs.showControls(context)
            
            val size = LocalSize.current
            val compact = size.height < 90.dp
            val narrow = size.width < 180.dp
            // v1.2.16: los elementos escalan proporcionalmente con el tamaño
            // real del widget (si crece el widget, crecen textos/caratula/buttons).
            val scale = if (compact) (size.height.value / 50f).coerceIn(0.5f, 2f)
            else (size.height.value / 110f).coerceIn(0.5f, 2f)
            val openPlayer = actionStartActivity(
                Intent(
                    context.packageManager.getLaunchIntentForPackage(context.packageName)
                        ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName),
                ).putExtra("com.sofi.music.extra.OPEN_PLAYER", true),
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
                            .padding(horizontal = if (narrow) 4.dp else 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 1) Carátula CUADRADA (1:1), centrada verticalmente.
                        if (showArtwork && artwork != null) {
                            Image(
                                provider = ImageProvider(artwork),
                                contentDescription = "Carátula",
                                contentScale = ContentScale.Crop,
                                modifier = GlanceModifier
                                    .size(if (narrow) 44.dp else 72.dp)
                                    .clickable(openPlayer),
                            )
                            Spacer(GlanceModifier.width(if (narrow) 6.dp else 8.dp))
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
                                                actionRunCallback<PreviousAction>(), scaled(36.dp, scale),
                                            )
                                            Spacer(GlanceModifier.width(4.dp))
                                        }
                                        GlanceIcon(
                                            if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                                            "Play/Pausa", FOREGROUND, actionRunCallback<PlayPauseAction>(), scaled(44.dp, scale),
                                        )
                                        Spacer(GlanceModifier.width(4.dp))
                                        GlanceIcon(
                                            R.drawable.ic_widget_next, "Siguiente", FOREGROUND,
                                            actionRunCallback<NextAction>(), scaled(36.dp, scale),
                                        )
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
                                        .size(scaled(64.dp, scale))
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
                            }
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        if (showControls) {
                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GlanceIcon(R.drawable.ic_widget_prev, "Anterior", FOREGROUND, actionRunCallback<PreviousAction>(), scaled(46.dp, scale))
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play, "Play/Pausa", FOREGROUND, actionRunCallback<PlayPauseAction>(), scaled(52.dp, scale))
                                Spacer(GlanceModifier.width(10.dp))
                                GlanceIcon(R.drawable.ic_widget_next, "Siguiente", FOREGROUND, actionRunCallback<NextAction>(), scaled(46.dp, scale))
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        /** v1.2.16: escala un Dp por el factor derivado del tamaño del widget. */
        private fun scaled(dp: Dp, factor: Float): Dp = Dp(dp.value * factor)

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
    private val lastRepaintAt = java.util.concurrent.atomic.AtomicLong(0L)

    /**
     * Force an immediate repaint bypassing coalescing. Used by play/pause
     * where the optimistic state must be visible instantly.
     */
    /**
     * Huawei workaround: Glance's update() doesn't re-invoke provideGlance.
     * Use AppWidgetManager directly to force a full re-render.
     */
    /**
     * Huawei workaround: Glance's update() doesn't re-invoke provideGlance.
     * Build fresh RemoteViews manually and send via AppWidgetManager directly.
     */
    suspend fun directUpdate(context: Context) {
        val app = context.applicationContext
        runCatching {
            val manager = GlanceAppWidgetManager(app)
            val ids = manager.getGlanceIds(MusicWidget::class.java)
            Log.d(TAG, "directUpdate: ${ids.size} glance ids found")
            
            // Read current state
            val holder = entryPoint(app).playerHolder()
            val live = holder.nowPlaying.value
            val last = WidgetLastTrack.load(app)
            val title = live?.title ?: last?.title ?: "Nada reproduciendo"
            val artist = live?.artist ?: last?.artist ?: ""
            val playing = holder.isPlaying.value
            
            // Load artwork
            val url = live?.coverArtUrl ?: last?.coverArtUrl
            val density = app.resources.displayMetrics.density
            val artworkBitmap = ArtworkCache.artworkOrLoad(url, (64 * density).toInt(), 8f * density, app)
            
            // Build fresh RemoteViews
            val views = RemoteViews(app.packageName, R.layout.widget_music)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_artist, artist)
            views.setInt(R.id.widget_play_pause, "setImageResource", 
                if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            if (artworkBitmap != null) {
                views.setImageViewBitmap(R.id.widget_artwork, artworkBitmap)
            }
            
            // Click handlers
            val playPauseIntent = android.content.Intent(app, MusicWidgetReceiver::class.java).apply {
                action = "com.sofi.music.widget.PLAY_PAUSE"
            }
            val playPausePending = android.app.PendingIntent.getBroadcast(
                app, 0, playPauseIntent, 
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_play_pause, playPausePending)
            
            val nextIntent = android.content.Intent(app, MusicWidgetReceiver::class.java).apply {
                action = "com.sofi.music.widget.NEXT"
            }
            val nextPending = android.app.PendingIntent.getBroadcast(
                app, 1, nextIntent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_next, nextPending)
            
            val prevIntent = android.content.Intent(app, MusicWidgetReceiver::class.java).apply {
                action = "com.sofi.music.widget.PREV"
            }
            val prevPending = android.app.PendingIntent.getBroadcast(
                app, 2, prevIntent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_prev, prevPending)
            
            // Click on artwork opens the expanded player
            val openPlayerIntent = app.packageManager.getLaunchIntentForPackage(app.packageName)?.apply {
                putExtra("com.sofi.music.extra.OPEN_PLAYER", true)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            if (openPlayerIntent != null) {
                val openPlayerPending = android.app.PendingIntent.getActivity(
                    app, 4, openPlayerIntent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_artwork, openPlayerPending)
            }
            
            // Favorite button
            val favIntent = android.content.Intent(app, MusicWidgetReceiver::class.java).apply {
                action = "com.sofi.music.widget.FAVORITE"
            }
            val favPending = android.app.PendingIntent.getBroadcast(
                app, 3, favIntent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_favorite, favPending)
            
            // Set favorite icon based on current song (fetch from repo)
            val song = live?.trackId?.let { entryPoint(app).libraryRepository().getSong(it) }
            val isFavorite = song?.isFavorite ?: false
            views.setInt(R.id.widget_favorite, "setImageResource",
                if (isFavorite) R.drawable.ic_widget_heart else R.drawable.ic_widget_heart_outline)
            // Red color when favorited (FavoriteRed = 0xFFE63328), white outline otherwise
            views.setInt(R.id.widget_favorite, "setColorFilter",
                if (isFavorite) 0xFFE63328.toInt() else 0xFFFFFFFF.toInt())
            
            // Send via AppWidgetManager directly (bypasses Glance caching)
            val appWidgetManager = AppWidgetManager.getInstance(app)
            val componentIds = appWidgetManager.getAppWidgetIds(
                android.content.ComponentName(app, MusicWidgetReceiver::class.java)
            )
            for (widgetId in componentIds) {
                appWidgetManager.updateAppWidget(widgetId, views)
            }
            Log.d(TAG, "directUpdate: ${componentIds.size} widgets updated via AppWidgetManager")
        }.onFailure { Log.w(TAG, "directUpdate failed", it) }
    }

    fun forceRepaint(context: Context) {
        Log.d(TAG, "forceRepaint CALLED")
        val app = context.applicationContext
        scope.launch {
            // Huawei: use only AppWidgetManager, no Glance update()
            directUpdate(app)
        }
    }

    /**
     * Repinta directo (sin delay) pero serializado: si llegan más peticiones
     * mientras se pinta, se marca `dirty` y se hace una pasada extra al
     * terminar. Nunca se cancela una sesión de Glance en curso (cancelarla
     * era la causa de los datos que tardaban en actualizarse).
     */
    fun request(context: Context) {
        Log.d(TAG, "request CALLED")
        dirty.set(true)
        val app = context.applicationContext
        scope.launch {
            if (!gate.tryLock()) {
                Log.d(TAG, "request: gate locked, skipping")
                return@launch
            }
            try {
                do {
                    dirty.set(false)
                    val holder = EntryPointAccessors
                        .fromApplication(app, WidgetEntryPoint::class.java)
                        .playerHolder()
                    val live = holder.nowPlaying.value
                    val playing = holder.isPlaying.value
                    Log.d(TAG, "request: live=${live?.trackId} playing=$playing")
                    if (live != null) WidgetLastTrack.save(app, live)
                    val url = live?.coverArtUrl ?: WidgetLastTrack.load(app)?.coverArtUrl
                    ArtworkCache.ensureInBackground(url, app)
                    // Dos vías (HwLauncher a veces ignora una): por id y updateAll.
                    val manager = GlanceAppWidgetManager(app)
                    val ids = manager.getGlanceIds(MusicWidget::class.java)
                    Log.d(TAG, "request: ${ids.size} widget(s)")
                    // Huawei workaround: use directUpdate which forces provideGlance
                    directUpdate(context)
                } while (dirty.get())
            } finally {
                gate.unlock()
            }
        }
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

    /**
     * Synchronous artwork load for provideGlance. If not cached, triggers an
     * async load and returns the placeholder for this render pass. The next
     * repaint (triggered by the load completion) will show the real artwork.
     */
    fun artworkOrLoad(url: String?, sizePx: Int, radiusPx: Float, context: Context): Bitmap? {
        if (url.isNullOrBlank()) return artwork(url, sizePx, radiusPx)
        val cached = peek(url)
        if (cached != null) return artwork(url, sizePx, radiusPx)
        // Trigger async load; this render uses placeholder.
        ensureInBackground(url, context)
        return artwork(url, sizePx, radiusPx)
    }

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
        // Fase B: local-first — read the persisted offline copy when available.
        val local = offlineArtUri(context, url)
        val request = ImageRequest.Builder(context)
            .data(local ?: url)
            .memoryCacheKey(k)
            .diskCacheKey(k)
            .size(192, 192)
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
    (dp * density).toInt().coerceAtMost(192).coerceAtLeast(1)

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
    
    override fun onReceive(context: Context, intent: android.content.Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            "com.sofi.music.widget.PLAY_PAUSE" -> {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                    runCatching {
                        withPlayer(context) { holder -> holder.togglePlayPause() }
                        WidgetRefresher.forceRepaint(context)
                    }
                }
            }
            "com.sofi.music.widget.NEXT" -> {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                    runCatching {
                        withPlayer(context) { holder ->
                            holder.seekToNext()
                            if (!holder.isPlaying.value) holder.play()
                        }
                        WidgetRefresher.forceRepaint(context)
                    }
                }
            }
            "com.sofi.music.widget.PREV" -> {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                    runCatching {
                        withPlayer(context) { holder ->
                            holder.seekToPrevious()
                            if (!holder.isPlaying.value) holder.play()
                        }
                        WidgetRefresher.forceRepaint(context)
                    }
                }
            }
            "com.sofi.music.widget.FAVORITE" -> {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                    runCatching {
                        val holder = entryPoint(context).playerHolder()
                        val track = holder.nowPlaying.value
                        if (track != null) {
                            val repo = entryPoint(context).libraryRepository()
                            val song = repo.getSong(track.trackId)
                            if (song != null) {
                                repo.toggleFavorite(track.trackId, !song.isFavorite)
                            }
                        }
                        WidgetRefresher.forceRepaint(context)
                    }
                }
            }
        }
    }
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
 * Huawei: use only AppWidgetManager via WidgetRefresher, no Glance update().
 */
private suspend fun repaint(context: Context, glanceId: GlanceId) {
    WidgetRefresher.request(context)
}

class PlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        runCatching {
            withPlayer(context) { holder ->
                holder.togglePlayPause() // _isPlaying optimista
            }
            // Huawei: use only AppWidgetManager, no Glance update()
            WidgetRefresher.forceRepaint(context)
        }.onFailure { Log.e(TAG, "play/pause action failed", it) }
    }
}

class NextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        runCatching {
            withPlayer(context) { holder ->
                holder.seekToNext()
                if (!holder.isPlaying.value) holder.play()
            }
            WidgetRefresher.forceRepaint(context)
        }.onFailure { Log.e(TAG, "next action failed", it) }
    }
}

class PreviousAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        runCatching {
            withPlayer(context) { holder ->
                holder.seekToPrevious()
                if (!holder.isPlaying.value) holder.play()
            }
            WidgetRefresher.forceRepaint(context)
        }.onFailure { Log.e(TAG, "previous action failed", it) }
    }
}

