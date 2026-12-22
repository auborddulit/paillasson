package fr.auborddulit.paillasson.widgets

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Rect
import android.os.Bundle
import android.util.SizeF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlin.math.abs

class PaillassonWidgetHost(context: Context) : AppWidgetHost(context, HOST_ID) {
    override fun onCreateView(
        context: Context,
        appWidgetId: Int,
        appWidget: AppWidgetProviderInfo?,
    ): AppWidgetHostView = PaillassonWidgetView(context)

    companion object {
        const val HOST_ID = 0x5041
    }
}

/**
 * Vue d'un widget. Les touchers vont au widget (défilement de l'agenda, boutons…) ;
 * un appui long, même sur une zone inactive du widget, déclenche [onLongPress].
 */
class PaillassonWidgetView(context: Context) : AppWidgetHostView(context) {
    var onLongPress: ((view: PaillassonWidgetView, x: Float, y: Float) -> Unit)? = null

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var longPressed = false
    private var lastW = -1
    private var lastH = -1

    /** Sans la marge qu'Android ajoute autour des widgets. */
    var fullWidth = true
        set(v) {
            if (field == v) return
            field = v
            val info = appWidgetInfo
            val r = if (info != null) AppWidgetHostView.getDefaultPaddingForWidget(context, info.provider, null) else Rect()
            setPadding(r.left, r.top, r.right, r.bottom)
        }

    override fun setPadding(left: Int, top: Int, right: Int, bottom: Int) {
        // Appelé par AppWidgetHostView avec la marge par défaut : on l'annule en pleine largeur.
        if (fullWidth) super.setPadding(0, 0, 0, 0) else super.setPadding(left, top, right, bottom)
    }

    private val longPressRunnable = Runnable {
        longPressed = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onLongPress?.invoke(this, downX, downY)
    }

    private fun track(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                longPressed = false
                downX = e.x
                downY = e.y
                removeCallbacks(longPressRunnable)
                // Accueil verrouillé : pas d'appui long, le widget garde tous ses touchers.
                if (onLongPress != null) {
                    postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                }
            }
            MotionEvent.ACTION_MOVE ->
                if (abs(e.x - downX) > slop || abs(e.y - downY) > slop) removeCallbacks(longPressRunnable)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(longPressRunnable)
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        track(ev)
        return longPressed
    }

    // Pas de clic ici : seulement l'appui long, qui ouvre le menu du widget.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // Appelé quand aucun enfant du widget ne prend le toucher : on le garde quand même
        // pour pouvoir détecter l'appui long (et ne pas le laisser à l'accueil).
        if (event.actionMasked != MotionEvent.ACTION_DOWN || !longPressed) track(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            longPressed = false
        }
        return true
    }

    /** Indique au widget sa taille réelle en dp (Android 12+), seulement si elle a changé. */
    fun updateSize(wPx: Int, hPx: Int) {
        if (wPx <= 0 || hPx <= 0 || (wPx == lastW && hPx == lastH)) return
        lastW = wPx
        lastH = hPx
        val density = resources.displayMetrics.density
        post {
            try {
                updateAppWidgetSize(Bundle(), listOf(SizeF(wPx / density, hPx / density)))
            } catch (e: Exception) {
            }
        }
    }
}
