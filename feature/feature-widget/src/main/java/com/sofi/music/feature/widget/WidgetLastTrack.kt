package com.sofi.music.feature.widget

import android.content.Context
import com.sofi.music.core.model.PlayableTrack

/**
 * Última reproducción persistida para el widget.
 *
 * Un `MediaSession` (notificación / lock screen) vive en el mismo proceso y
 * SystemUI ya tiene un observador registrado: ve el cambio al instante. Un
 * widget, en cambio, lo dibuja OTRO proceso (el launcher) a partir de un
 * RemoteViews serializado. Si el proceso de la app muere, no queda ningún
 * `StateFlow` que leer y el widget se queda vacío.
 *
 * Este snapshot en SharedPreferences es la fuente de verdad del widget: se
 * guarda en cada refresco con la pista en vivo y el render de `RemoteViews`
 * lo usa como fallback cuando `PlayerHolder.nowPlaying` está vacío. Así, al
 * cerrar la app, el widget nativo sigue mostrando la última canción (mismo
 * comportamiento que el mini player del home, que restaura desde
 * `PlaybackPersistence`).
 *
 * Deliberadamente mínimo: solo lo que se pinta. Sin acento (el fondo es fijo),
 * sin cola, sin estado del player.
 */
internal object WidgetLastTrack {

    private const val PREFS = "sofi_widget_last"
    private const val KEY_ID = "track_id"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_COVER = "cover_url"

    data class Snapshot(
        val trackId: String,
        val title: String,
        val artist: String,
        val coverArtUrl: String?,
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Se llama en cada refresco con la pista en vivo; no bloquea (apply()). */
    fun save(context: Context, track: PlayableTrack) {
        prefs(context).edit()
            .putString(KEY_ID, track.trackId)
            .putString(KEY_TITLE, track.title)
            .putString(KEY_ARTIST, track.artist)
            .putString(KEY_COVER, track.coverArtUrl)
            .apply()
    }

    /** Lectura síncrona y barata para construir un RemoteViews sin bloquear por red. */
    fun load(context: Context): Snapshot? {
        val p = prefs(context)
        val id = p.getString(KEY_ID, null) ?: return null
        return Snapshot(
            trackId = id,
            title = p.getString(KEY_TITLE, null) ?: return null,
            artist = p.getString(KEY_ARTIST, "") ?: "",
            coverArtUrl = p.getString(KEY_COVER, null),
        )
    }
}
