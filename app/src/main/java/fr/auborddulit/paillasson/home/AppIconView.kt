package fr.auborddulit.paillasson.home

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import fr.auborddulit.paillasson.core.dp
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Icône (et libellé facultatif), centrée dans sa cellule.
 * Le Drawable peut être partagé avec d'autres vues : on fixe ses bornes à chaque dessin.
 */
class AppIconView(context: Context) : View(context) {
    var icon: Drawable? = null
        set(v) {
            field = v
            invalidate()
        }
    var label: String = ""
        set(v) {
            field = v
            contentDescription = v
            invalidate()
        }
    var showLabel = false
        set(v) {
            field = v
            invalidate()
        }

    /** Taille du texte du libellé, en sp. */
    var labelSizeSp = 11f
        set(v) {
            field = v
            textPaint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
            invalidate()
        }

    /** Taille de l'icône en fraction de la plus petite dimension de la vue (accueil) … */
    var iconFraction = 0.55f
    /** … ou en pixels fixes (tiroir), si > 0. */
    var iconSizePx = 0

    /** Opacité de l'app entière (icône et nom), 1 = nette. Sert à la mise en avant du tiroir. */
    var dim = 1f
        set(v) {
            if (field == v) return
            field = v
            invalidate()
        }

    /** Dernier point touché, pour que l'icône glissée reste sous le doigt. */
    var lastDownX = 0f
        private set
    var lastDownY = 0f
        private set

    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = context.dp(11f)
        textAlign = Paint.Align.CENTER
        setShadowLayer(context.dp(2f), 0f, context.dp(1f), 0xAA000000.toInt())
    }
    private val labelGap = context.dp(4f)

    init {
        isClickable = true
        isLongClickable = true
        isHapticFeedbackEnabled = true
    }

    // On note seulement le point touché : le clic (performClick) reste géré par super.onTouchEvent.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            lastDownX = event.x
            lastDownY = event.y
        }
        return super.onTouchEvent(event)
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        alpha = if (isPressed) 0.55f else 1f
    }

    /** Place de l'icône dans la vue (sans le libellé). Sert aussi aux effets du tiroir. */
    fun iconBounds(out: Rect) {
        val textH = if (showLabel) labelGap + textPaint.textSize * 1.25f else 0f
        val wanted = if (iconSizePx > 0) iconSizePx else (min(width, height) * iconFraction).roundToInt()
        // Avec un libellé, l'icône rétrécit si besoin pour que tout tienne dans la case.
        val size = min(wanted, (height - textH).roundToInt()).coerceAtLeast(1)
        val left = (width - size) / 2
        val top = ((height - size - textH) / 2f).roundToInt().coerceAtLeast(0)
        out.set(left, top, left + size, top + size)
    }

    private val bounds = Rect()

    override fun onDraw(canvas: Canvas) {
        val d = icon ?: return
        // Une seule couche pour l'icône et le nom : ils pâlissent ensemble, sans se voir l'un à travers l'autre.
        val layer = if (dim < 1f) canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (dim * 255).roundToInt()) else -1
        iconBounds(bounds)
        d.bounds = bounds
        d.draw(canvas)
        if (showLabel && label.isNotEmpty()) {
            val text = TextUtils.ellipsize(label, textPaint, width - context.dp(4f), TextUtils.TruncateAt.END)
            canvas.drawText(text, 0, text.length, width / 2f, bounds.bottom + labelGap + textPaint.textSize, textPaint)
        }
        if (layer >= 0) canvas.restoreToCount(layer)
    }
}
