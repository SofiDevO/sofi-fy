package com.sofi.music.feature.share

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import com.sofi.music.core.model.PlayableTrack
import com.sofi.music.core.model.Song
import java.io.File
import java.io.FileOutputStream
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
            val file = File(shareDir, "share_${track.trackId}.png")

            val bitmap = Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.BLACK)

            val art = loadArtwork(track.coverArtUrl)
            if (art != null) {
                val size = 820
                val left = (1080 - size) / 2f
                val top = (1080 - size) / 2f
                val paint = Paint().apply { isAntiAlias = true }
                canvas.drawRoundRect(left, top, left + size, top + size, 45f, 45f, paint)
                canvas.drawBitmap(art, left, top, null)
            }

            val textPaint = Paint().apply {
                color = Color.WHITE
                textSize = 58f
                isAntiAlias = true
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val lines = text.split("\n").filter { it.isNotBlank() }
            val lineHeight = 84f
            var y = (1080 - lines.size * lineHeight) / 2f + 60f
            lines.forEach { line ->
                canvas.drawText(line, 540f, y, textPaint)
                y += lineHeight
            }

            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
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
                url.startsWith("http") -> java.net.URL(url).openConnection().getInputStream()
                else -> null
            }
            return stream?.use { BitmapFactory.decodeStream(it) }
        } catch (e: Exception) {
            null
        }
    }

    /** Shares image + text via the system chooser. */
    fun share(imageFile: File, text: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", imageFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Compartir con sofi-fy")
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(chooser)
        } catch (e: ActivityNotFoundException) {
            // No shareable app available; fail silently (no crash).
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
