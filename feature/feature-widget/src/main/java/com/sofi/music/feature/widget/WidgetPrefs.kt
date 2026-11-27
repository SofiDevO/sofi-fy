package com.sofi.music.feature.widget

import android.content.Context

/** Fase 8: opciones del widget (long-press → "Editar widget"). */
object WidgetPrefs {
    private const val NAME = "sofi_widget_prefs"
    const val KEY_ARTWORK = "show_artwork"
    const val KEY_PROGRESS = "show_progress"
    const val KEY_FAVORITE = "show_favorite"
    const val KEY_CONTROLS = "show_controls"

    private fun prefs(context: Context) = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun showArtwork(context: Context) = prefs(context).getBoolean(KEY_ARTWORK, true)
    fun showProgress(context: Context) = prefs(context).getBoolean(KEY_PROGRESS, true)
    fun showFavorite(context: Context) = prefs(context).getBoolean(KEY_FAVORITE, true)
    fun showControls(context: Context) = prefs(context).getBoolean(KEY_CONTROLS, true)

    fun set(context: Context, key: String, value: Boolean) {
        prefs(context).edit().putBoolean(key, value).apply()
    }
}
