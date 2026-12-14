package com.sofi.music.feature.share

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.model.Song
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Share pipeline (UC-08 / Fase 6).
 *
 * - Builds the shareable text (song + artist, optional album line).
 * - Renders a square PNG (album art + text) with the dynamic accent background.
 * - Shares via `ACTION_SEND` with an image + text payload.
 *
 * No streaming link is shared (the receiver would have no access) — only
 * recommendation text and artwork, per UC-08.
 */
@Singleton
class ShareManager @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context,
) {
    fun buildShareText(
        track: PlayableTrack,
        format: ShareTextFormat = ShareTextFormat.TITLE_ARTIST,
    ): String = when (format) {
        ShareTextFormat.TITLE_ARTIST ->
            if (track.artist.isBlank()) track.title else "${track.title} — ${track.artist}"

        ShareTextFormat.TITLE_ARTIST_ALBUM -> buildList {
            add(track.title)
            if (track.artist.isNotBlank()) add(track.artist)
            if (track.album.isNotBlank()) add(track.album)
        }.joinToString(" · ")

        ShareTextFormat.MULTILINE -> buildList {
            add(track.title)
            if (track.artist.isNotBlank()) add(track.artist)
            if (track.album.isNotBlank()) add(track.album)
        }.joinToString("\n")
    }

    suspend fun generateShareImage(track: PlayableTrack, text: String): File {
        return withContext(Dispatchers.IO) {
            val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
            val id = MessageDigest.getInstance("SHA-256")
                .digest(track.trackId.toByteArray())
                .joinToString("") { "%02x".format(it) }
            val file = File(shareDir, "share_$id.png")

            val bitmap = Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.rgb(12, 14, 18))

            val art = loadArtwork(track.coverArtUrl)
            if (art != null) {
                val size = 800f
                val left = (1080f - size) / 2f
                val top = 72f
                val bounds = RectF(left, top, left + size, top + size)
                val clip = Path().apply { addRoundRect(bounds, 36f, 36f, Path.Direction.CW) }
                val scale = maxOf(size / art.width, size / art.height)
                val sourceWidth = (size / scale).toInt().coerceAtMost(art.width)
                val sourceHeight = (size / scale).toInt().coerceAtMost(art.height)
                val source = Rect(
                    (art.width - sourceWidth) / 2,
                    (art.height - sourceHeight) / 2,
                    (art.width + sourceWidth) / 2,
                    (art.height + sourceHeight) / 2,
                )
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.save()
                canvas.clipPath(clip)
                canvas.drawBitmap(art, source, bounds, paint)
                canvas.restore()
                if (!art.isRecycled) art.recycle()
            }

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 56f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(190, 196, 207)
                textSize = 40f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
            }
            val title = TextUtils.ellipsize(track.title, titlePaint, 940f, TextUtils.TruncateAt.END).toString()
            val artist = TextUtils.ellipsize(track.artist, artistPaint, 940f, TextUtils.TruncateAt.END).toString()
            canvas.drawText(title, 540f, 950f, titlePaint)
            if (artist.isNotBlank()) canvas.drawText(artist, 540f, 1010f, artistPaint)

            val temp = File(shareDir, "share_$id.tmp")
            FileOutputStream(temp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()
            if (file.exists()) file.delete()
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
            file
        }
    }

    private fun loadArtwork(url: String?): Bitmap? {
        return try {
            val stream = when {
                url == null -> null
                url.startsWith("content://") || url.startsWith("file://") ->
                    context.contentResolver.openInputStream(Uri.parse(url))
                url.startsWith("http") -> java.net.URL(url).openConnection().run {
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    getInputStream()
                }
                else -> null
            }
            return stream?.use { BitmapFactory.decodeStream(it) }
        } catch (e: Exception) {
            null
        }
    }

    /** Shares image + text via the system chooser. */
    fun share(imageFile: File, text: String): Boolean {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", imageFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_TITLE, "${imageFile.nameWithoutExtension}")
            clipData = ClipData.newUri(context.contentResolver, "Carátula compartida", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Compartir con sofi-fy")
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(chooser)
            return true
        } catch (e: ActivityNotFoundException) {
            return false
        }
    }

    /** V1.1-2: playlist as text — name + numbered song lines (no streaming link, per UC-08). */
    fun buildPlaylistShareText(name: String, songs: List<Song>): String = buildString {
        appendLine(name.ifBlank { "Playlist" })
        songs.forEachIndexed { index, song ->
            val line = if (song.artist.isBlank()) song.title else "${song.title} — ${song.artist}"
            appendLine("${index + 1}. $line")
        }
    }.trimEnd()

    /** V1.1-2: text-only share (playlists carry no artwork payload). */
    fun shareText(text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(intent, "Compartir con sofi-fy")
        try {
            context.startActivity(chooser)
        } catch (e: ActivityNotFoundException) {
            // No shareable app available; fail silently (no crash).
        }
    }
}
