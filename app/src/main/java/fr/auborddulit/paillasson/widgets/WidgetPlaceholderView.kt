package fr.auborddulit.paillasson.widgets

import fr.auborddulit.paillasson.R
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.TextView
import fr.auborddulit.paillasson.core.dp

/**
 * Widget à réactiver : après une restauration (import, Seedvault, nouveau téléphone),
 * Android a oublié l'autorisation du widget. Il garde sa place ; le toucher relance l'ajout.
 */
@SuppressLint("ViewConstructor")
class WidgetPlaceholderView(context: Context, label: String) : FrameLayout(context) {

    /** Dernier point touché, pour que le cadre glissé reste sous le doigt. */
    var lastDownX = 0f
        private set
    var lastDownY = 0f
        private set

    init {
        background = GradientDrawable().apply {
            cornerRadius = context.dp(12f)
            setColor(0x66000000)
            setStroke(context.dp(1.5f).toInt(), 0xAAFFFFFF.toInt(), context.dp(6f), context.dp(4f))
        }
        addView(
            TextView(context).apply {
                text = context.getString(R.string.widget_reactivate, label)
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = 13f
                setShadowLayer(context.dp(2f), 0f, context.dp(1f), 0xAA000000.toInt())
            },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        isClickable = true
        isLongClickable = true
        contentDescription = context.getString(R.string.widget_reactivate_description, label)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            lastDownX = ev.x
            lastDownY = ev.y
        }
        return super.dispatchTouchEvent(ev)
    }
}
