package com.sofi.music.feature.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Fase 8 · Long-press → "Editar widget". Android no permite long-press en hijos
 * de RemoteViews, así que las opciones viven aquí (reconfigurable).
 * Opciones: carátula, barra de progreso, corazón de favoritos, controles.
 * Las acciones (cola/playlist/descargar/álbum/artista) se exponen desde la app.
 */
class WidgetConfigurationActivity : Activity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        root.addView(TextView(this).apply {
            text = "Opciones del widget"
            textSize = 20f
            gravity = Gravity.START
        })

        val artwork = check("Mostrar carátula", WidgetPrefs.showArtwork(this))
        val progress = check("Mostrar barra de progreso", WidgetPrefs.showProgress(this))
        val favorite = check("Mostrar corazón de favoritos", WidgetPrefs.showFavorite(this))
        val controls = check("Mostrar controles", WidgetPrefs.showControls(this))
        listOf(artwork, progress, favorite, controls).forEach { root.addView(it) }

        root.addView(Button(this).apply {
            text = "Guardar"
            setOnClickListener {
                WidgetPrefs.set(this@WidgetConfigurationActivity, WidgetPrefs.KEY_ARTWORK, artwork.isChecked)
                WidgetPrefs.set(this@WidgetConfigurationActivity, WidgetPrefs.KEY_PROGRESS, progress.isChecked)
                WidgetPrefs.set(this@WidgetConfigurationActivity, WidgetPrefs.KEY_FAVORITE, favorite.isChecked)
                WidgetPrefs.set(this@WidgetConfigurationActivity, WidgetPrefs.KEY_CONTROLS, controls.isChecked)
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    MusicWidget().updateAll(this@WidgetConfigurationActivity)
                }
                val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                setResult(RESULT_OK, result)
                finish()
            }
        })
        root.addView(Button(this).apply {
            text = "Cancelar"
            setOnClickListener { finish() }
        })
        setContentView(root)
    }

    private fun check(label: String, checked: Boolean) = CheckBox(this).apply {
        text = label
        isChecked = checked
    }
}
