package com.sofi.music.feature.widget

import android.content.Context
import android.text.TextUtils
import android.util.AttributeSet
import android.widget.RemoteViews
import android.widget.TextView
import androidx.annotation.Keep

/**
 * Fase 8 · Título con carrusel infinito dentro del widget.
 *
 * Glance no expone marquee y RemoteViews no permite llamar `setSelected`
 * (no es `@RemotableViewMethod`), así que la vista se selecciona sola al
 * inflarse: `TextView` arranca el marquee cuando está seleccionado.
 *
 * `@RemoteViews.RemoteView` es obligatorio para que el launcher pueda inflar
 * una vista propia desde el APK de la app.
 */
@Keep
@RemoteViews.RemoteView
class MarqueeTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.textViewStyle,
) : TextView(context, attrs, defStyleAttr) {

    init {
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.MARQUEE
        marqueeRepeatLimit = -1 // marquee_forever
        // `TextView.setSelected(true)` arranca el marquee (y
        // `onVisibilityAggregated` lo relanza al entrar en pantalla).
        isSelected = true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isSelected = true
    }
}
