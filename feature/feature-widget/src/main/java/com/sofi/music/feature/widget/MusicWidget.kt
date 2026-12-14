package com.sofi.music.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import android.util.LruCache
import android.view.View
import android.widget.RemoteViews
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.toBitmap
import com.sofi.music.core.common.coverArtCacheKey
import com.sofi.music.core.common.offlineArtUri
import com.sofi.music.core.media.PlayerHolder
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.providers.LibraryRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val ACTION_PLAY_PAUSE = "com.sofi.music.widget.PLAY_PAUSE"
private const val ACTION_PREVIOUS = "com.sofi.music.widget.PREV"
private const val ACTION_NEXT = "com.sofi.music.widget.NEXT"
private const val ACTION_FAVORITE = "com.sofi.music.widget.FAVORITE"
private const val EXTRA_OPEN_PLAYER = "com.sofi.music.extra.OPEN_PLAYER"

/** Native AppWidgetProvider/RemoteViews implementation; there is one renderer and one action path. */
class MusicWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        WidgetRefresher.request(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        WidgetRefresher.request(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in WIDGET_ACTIONS) {
            val pendingResult = goAsync()
            actionScope.launch {
                try {
                    runCatching { performAction(context.applicationContext, intent.action.orEmpty()) }
                    WidgetRefresher.directUpdate(context.applicationContext)
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    private suspend fun performAction(context: Context, action: String) {
        val entry = widgetEntryPoint(context)
        val holder = entry.playerHolder()
        when (action) {
            ACTION_PLAY_PAUSE -> withContext(Dispatchers.Main.immediate) {
                holder.restoreIfIdle()
                holder.togglePlayPause()
            }
            ACTION_NEXT -> withContext(Dispatchers.Main.immediate) {
                holder.restoreIfIdle()
                holder.seekToNext()
                if (!holder.isPlaying.value) holder.play()
            }
            ACTION_PREVIOUS -> withContext(Dispatchers.Main.immediate) {
                holder.restoreIfIdle()
                holder.seekToPrevious()
                if (!holder.isPlaying.value) holder.play()
            }
            ACTION_FAVORITE -> withContext(Dispatchers.Main.immediate) {
                holder.restoreIfIdle()
                val track = holder.nowPlaying.value ?: return@withContext
                val song = entry.libraryRepository().getSong(track.trackId) ?: return@withContext
                entry.libraryRepository().toggleFavorite(track.trackId, !song.isFavorite)
            }
        }
    }

    companion object {
        private val WIDGET_ACTIONS = setOf(
            ACTION_PLAY_PAUSE,
            ACTION_PREVIOUS,
            ACTION_NEXT,
            ACTION_FAVORITE,
        )
        private val actionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }
}

/** All widget state is rendered through AppWidgetManager, including option changes. */
object WidgetRefresher {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Mutex()

    fun request(context: Context) {
        scope.launch { directUpdate(context.applicationContext) }
    }

    fun forceRepaint(context: Context) {
        scope.launch { directUpdate(context.applicationContext) }
    }

    suspend fun directUpdate(context: Context) {
        val app = context.applicationContext
        lock.withLock { renderAll(app) }
    }

    private suspend fun renderAll(context: Context) {
        runCatching {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, MusicWidgetReceiver::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val entry = widgetEntryPoint(context)
            val holder = entry.playerHolder()
            val liveTrack = holder.nowPlaying.value
            liveTrack?.let { WidgetLastTrack.save(context, it) }
            val snapshot = WidgetLastTrack.load(context)
            val trackId = liveTrack?.trackId ?: snapshot?.trackId
            val title = liveTrack?.title ?: snapshot?.title ?: "Nada reproduciendo"
            val artist = liveTrack?.artist ?: snapshot?.artist.orEmpty()
            val coverUrl = liveTrack?.coverArtUrl ?: snapshot?.coverArtUrl
            val playing = holder.isPlaying.value
            val song = trackId?.let { entry.libraryRepository().getSong(it) }
            val favorite = song?.isFavorite == true
            val duration = holder.duration.value
            val progress = if (duration > 0L) {
                (holder.position.value * 100L / duration).toInt().coerceIn(0, 100)
            } else {
                0
            }

            ids.forEach { id ->
                val options = manager.getAppWidgetOptions(id)
                val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                val wide = minWidth >= WIDE_WIDGET_MIN_WIDTH_DP
                val layout = if (wide) R.layout.widget_music else R.layout.widget_music_compact
                val views = RemoteViews(context.packageName, layout)
                views.setTextViewText(R.id.widget_title, title)
                views.setTextViewText(R.id.widget_artist, artist)
                views.setInt(
                    R.id.widget_play_pause,
                    "setImageResource",
                    if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                )
                views.setInt(
                    R.id.widget_favorite,
                    "setImageResource",
                    if (favorite) R.drawable.ic_widget_heart else R.drawable.ic_widget_heart_outline,
                )
                views.setInt(
                    R.id.widget_favorite,
                    "setColorFilter",
                    if (favorite) FAVORITE_RED else Color.WHITE,
                )
                views.setViewVisibility(
                    R.id.widget_artwork,
                    if (WidgetPrefs.showArtwork(context)) View.VISIBLE else View.GONE,
                )
                views.setViewVisibility(
                    R.id.widget_favorite,
                    if (wide && WidgetPrefs.showFavorite(context)) View.VISIBLE else View.GONE,
                )
                views.setViewVisibility(
                    R.id.widget_prev,
                    if (wide && WidgetPrefs.showControls(context)) View.VISIBLE else View.GONE,
                )
                views.setViewVisibility(
                    R.id.widget_play_pause,
                    if (WidgetPrefs.showControls(context)) View.VISIBLE else View.GONE,
                )
                views.setViewVisibility(
                    R.id.widget_next,
                    if (WidgetPrefs.showControls(context)) View.VISIBLE else View.GONE,
                )
                if (wide) {
                    views.setViewVisibility(
                        R.id.widget_progress,
                        if (WidgetPrefs.showProgress(context)) View.VISIBLE else View.GONE,
                    )
                    views.setProgressBar(R.id.widget_progress, 100, progress, false)
                }

                val density = context.resources.displayMetrics.density
                val artworkSize = if (wide) 56 else 42
                val bitmap = ArtworkCache.artworkOrLoad(
                    coverUrl,
                    (artworkSize * density).toInt(),
                    8f * density,
                    context,
                )
                bitmap?.let { views.setImageViewBitmap(R.id.widget_artwork, it) }
                bindActions(context, views)
                bindOpenPlayer(context, views)
                manager.updateAppWidget(id, views)
            }
        }.onFailure { android.util.Log.e("SofiWidget", "Widget update failed", it) }
    }

    private fun bindActions(context: Context, views: RemoteViews) {
        views.setOnClickPendingIntent(R.id.widget_play_pause, actionIntent(context, ACTION_PLAY_PAUSE, 1))
        views.setOnClickPendingIntent(R.id.widget_prev, actionIntent(context, ACTION_PREVIOUS, 2))
        views.setOnClickPendingIntent(R.id.widget_next, actionIntent(context, ACTION_NEXT, 3))
        views.setOnClickPendingIntent(R.id.widget_favorite, actionIntent(context, ACTION_FAVORITE, 4))
    }

    private fun actionIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MusicWidgetReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun bindOpenPlayer(context: Context, views: RemoteViews) {
        val intent = Intent().apply {
            component = ComponentName(context.packageName, "com.sofi.music.MainActivity")
            putExtra(EXTRA_OPEN_PLAYER, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pending = PendingIntent.getActivity(
            context,
            5,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_artwork, pending)
        views.setOnClickPendingIntent(R.id.widget_title, pending)
    }

    private const val WIDE_WIDGET_MIN_WIDTH_DP = 270
    private const val FAVORITE_RED = 0xFFE63328.toInt()
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun playerHolder(): PlayerHolder
    fun libraryRepository(): LibraryRepository
}

private fun widgetEntryPoint(context: Context): WidgetEntryPoint =
    EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)

private object ArtworkCache {
    private val bitmaps = object : LruCache<String, Bitmap>(12) {}
    private val rounded = object : LruCache<String, Bitmap>(20) {}
    private val inFlight = ConcurrentHashMap<String, Job>()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun artworkOrLoad(url: String?, sizePx: Int, radiusPx: Float, context: Context): Bitmap? {
        if (sizePx <= 0) return null
        if (!url.isNullOrBlank() && bitmaps.get(coverArtCacheKey(url)) == null) {
            ensureLoaded(url, context.applicationContext)
        }
        val key = "${url?.let(::coverArtCacheKey) ?: "empty"}-$sizePx-${radiusPx.toInt()}"
        return rounded.get(key) ?: run {
            val source = url?.let { bitmaps.get(coverArtCacheKey(it)) }
            if (source != null) {
                makeRounded(source, sizePx, radiusPx).also { rounded.put(key, it) }
            } else {
                // Never cache the placeholder under the artwork key; once the
                // async load completes the next refresh must paint the real cover.
                placeholder(sizePx, radiusPx)
            }
        }
    }

    private fun ensureLoaded(url: String, context: Context) {
        val key = coverArtCacheKey(url)
        if (inFlight.containsKey(key)) return
        synchronized(inFlight) {
            if (inFlight.containsKey(key)) return
            // LAZY: register the job before it can finish and remove itself.
            val job = ioScope.launch(start = CoroutineStart.LAZY) {
                val local = offlineArtUri(context, url)
                val request = ImageRequest.Builder(context)
                    .data(local ?: url)
                    .memoryCacheKey(key)
                    .diskCacheKey(key)
                    .size(192, 192)
                    .build()
                val loaded = runCatching {
                    SingletonImageLoader.get(context).execute(request).image?.toBitmap()
                }.getOrNull()
                loaded?.let { raw ->
                    val usable = if (raw.config == Bitmap.Config.HARDWARE) {
                        raw.copy(Bitmap.Config.ARGB_8888, false)
                    } else raw
                    usable?.let { bitmaps.put(key, it) }
                    if (usable !== raw && !raw.isRecycled) raw.recycle()
                }
                inFlight.remove(key)
                if (loaded != null) WidgetRefresher.request(context)
            }
            inFlight[key] = job
            job.start()
        }
    }

    private fun makeRounded(source: Bitmap, size: Int, radius: Float): Bitmap {
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = maxOf(size.toFloat() / source.width, size.toFloat() / source.height)
        shader.setLocalMatrix(
            Matrix().apply {
                setScale(scale, scale)
                postTranslate(
                    (size - source.width * scale) / 2f,
                    (size - source.height * scale) / 2f,
                )
            },
        )
        Canvas(output).drawRoundRect(
            RectF(0f, 0f, size.toFloat(), size.toFloat()),
            radius,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader },
        )
        return output
    }

    private fun placeholder(size: Int, radius: Float): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawRoundRect(
            RectF(0f, 0f, size.toFloat(), size.toFloat()),
            radius,
            radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(58, 58, 62) },
        )
        return bitmap
    }
}
