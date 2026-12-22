package fr.auborddulit.paillasson.home

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.DragEvent
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import fr.auborddulit.paillasson.core.Cell
import fr.auborddulit.paillasson.core.GridMath
import fr.auborddulit.paillasson.core.dp
import fr.auborddulit.paillasson.data.HomeItem
import fr.auborddulit.paillasson.widgets.PaillassonWidgetView
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * L'écran d'accueil : une seule page, grille cols × rows, éléments posés librement.
 *
 * Gestes sur une zone vide (ou en glissant depuis une icône) : haut → tiroir,
 * bas → notifications, double-tap → verrouiller, appui long → menu.
 * Sur un widget, les gestes vont au widget (pour que l'agenda défile).
 */
@SuppressLint("ViewConstructor") // créée seulement dans le code, avec ses callbacks
class WorkspaceView(context: Context, private val cb: Callbacks) : ViewGroup(context) {

    interface Callbacks {
        fun onSwipeUp()
        fun onSwipeDown()
        fun onDoubleTap()
        fun onEmptyLongPress(x: Float, y: Float)
        fun onEmptyTap(rawX: Float, rawY: Float)
        fun onItemDropped(drag: DragInfo, target: Cell, moved: Boolean)

        /** Le doigt s'est éloigné du point de départ : fermer le tiroir ou le panneau d'où vient l'élément. */
        fun onDragMovedAway(drag: DragInfo) = Unit
    }

    class LP(var cell: Cell) : ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)

    /**
     * Élément en cours de glisser. [item] est déjà sur l'accueil, ou nouveau ([isNew] :
     * venu du tiroir ou du panneau des widgets, pas encore enregistré).
     * L'ombre fait [shadowW] × [shadowH] ; le doigt la tient au point ([offX], [offY]).
     */
    class DragInfo(
        val item: HomeItem,
        val view: View,
        val offX: Float,
        val offY: Float,
        val startX: Float,
        val startY: Float,
        val shadowW: Float,
        val shadowH: Float,
        val isNew: Boolean,
    ) {
        var movedAway = false
    }

    var cols = 7
    var rows = 14

    val cellW: Float get() = (width - paddingLeft - paddingRight).toFloat() / cols
    val cellH: Float get() = (height - paddingTop - paddingBottom).toFloat() / rows

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val swipeDistance = context.dp(48f)

    private var preview: RectF? = null
    private val previewPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dp(2f)
        color = 0x99FFFFFF.toInt()
    }
    private val previewRadius = context.dp(8f)

    // --- état du toucher en cours
    private var downX = 0f
    private var downY = 0f
    private var mayInterceptSwipe = false
    private var emptyGesture = false
    private var swipeHandled = false

    private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            cb.onEmptyTap(e.rawX, e.rawY)
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            cb.onDoubleTap()
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            if (swipeHandled) return
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            cb.onEmptyLongPress(e.x, e.y)
        }
    })

    init {
        setWillNotDraw(false)
        clipChildren = false
        setOnDragListener { _, e -> handleDrag(e) }
    }

    fun cellRect(c: Cell): RectF = RectF(
        paddingLeft + c.x * cellW,
        paddingTop + c.y * cellH,
        paddingLeft + (c.x + c.w) * cellW,
        paddingTop + (c.y + c.h) * cellH,
    )

    /** Cellule sous un point (coordonnées de la vue). */
    fun cellAt(x: Float, y: Float): Cell =
        GridMath.cellAt(x - paddingLeft, y - paddingTop, cellW, cellH, cols, rows)

    // ------------------------------------------------------------------ mise en page

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        val cw = (w - paddingLeft - paddingRight).toFloat() / cols
        val ch = (h - paddingTop - paddingBottom).toFloat() / rows
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val cell = (child.layoutParams as LP).cell
            child.measure(
                MeasureSpec.makeMeasureSpec((cell.w * cw).roundToInt().coerceAtLeast(0), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec((cell.h * ch).roundToInt().coerceAtLeast(0), MeasureSpec.EXACTLY),
            )
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val rect = cellRect((child.layoutParams as LP).cell)
            val left = rect.left.roundToInt()
            val top = rect.top.roundToInt()
            child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
            if (child is PaillassonWidgetView) child.updateSize(child.measuredWidth, child.measuredHeight)
        }
    }

    override fun checkLayoutParams(p: ViewGroup.LayoutParams?): Boolean = p is LP
    override fun generateDefaultLayoutParams(): ViewGroup.LayoutParams = LP(Cell(0, 0, 1, 1))
    override fun generateLayoutParams(p: ViewGroup.LayoutParams?): ViewGroup.LayoutParams = LP(Cell(0, 0, 1, 1))
    override fun shouldDelayChildPressedState(): Boolean = false

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        preview?.let { canvas.drawRoundRect(it, previewRadius, previewRadius, previewPaint) }
    }

    // ------------------------------------------------------------------ gestes

    private fun childUnder(x: Float, y: Float): View? {
        for (i in childCount - 1 downTo 0) {
            val c = getChildAt(i)
            if (c.visibility == VISIBLE && x >= c.left && x < c.right && y >= c.top && y < c.bottom) return c
        }
        return null
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                swipeHandled = false
                emptyGesture = false
                val child = childUnder(ev.x, ev.y)
                // Glisser depuis une icône ouvre aussi le tiroir ; depuis un widget, non.
                mayInterceptSwipe = child != null && child !is PaillassonWidgetView
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (mayInterceptSwipe && abs(dy) > touchSlop && abs(dy) > abs(dx)) return true
            }
        }
        return false
    }

    // Pas de clic sur l'accueil : seulement des gestes (glisser, double-tap, appui long).
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            // Arrive ici seulement si aucun élément n'a pris le toucher : zone vide.
            downX = event.x
            downY = event.y
            swipeHandled = false
            emptyGesture = true
        }
        if (emptyGesture) detector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (!swipeHandled) {
                val dx = event.x - downX
                val dy = event.y - downY
                if (abs(dy) > swipeDistance && abs(dy) > abs(dx) * 1.3f) {
                    swipeHandled = true
                    if (dy < 0) cb.onSwipeUp() else cb.onSwipeDown()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> emptyGesture = false
        }
        return true
    }

    // ------------------------------------------------------------------ glisser-déposer

    fun startDrag(view: View, item: HomeItem, offX: Float, offY: Float) {
        val info = DragInfo(
            item, view, offX, offY, view.left + offX, view.top + offY,
            view.width.toFloat(), view.height.toFloat(), isNew = false,
        )
        val shadow = object : DragShadowBuilder(view) {
            override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
                outShadowSize.set(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1))
                outShadowTouchPoint.set(offX.roundToInt(), offY.roundToInt())
            }
        }
        if (view.startDragAndDrop(null, shadow, info, 0)) {
            view.visibility = INVISIBLE
        }
    }

    /**
     * Glisser un nouvel élément depuis une autre vue (tiroir, panneau des widgets).
     * L'ombre a déjà la taille qu'il aura sur l'accueil ([fraction] : part de la case occupée
     * par le dessin, comme pour les icônes ; 1 pour un widget). La vue source n'est pas cachée.
     */
    fun startNewDrag(source: View, item: HomeItem, drawable: Drawable?, fraction: Float) {
        val w = (item.cell.w * cellW).roundToInt().coerceAtLeast(1)
        val h = (item.cell.h * cellH).roundToInt().coerceAtLeast(1)
        val src = IntArray(2).also { source.getLocationInWindow(it) }
        val me = IntArray(2).also { getLocationInWindow(it) }
        val info = DragInfo(
            item, source, w / 2f, h / 2f,
            (src[0] - me[0] + source.width / 2).toFloat(),
            (src[1] - me[1] + source.height / 2).toFloat(),
            w.toFloat(), h.toFloat(), isNew = true,
        )
        val shadow = object : DragShadowBuilder(source) {
            override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
                outShadowSize.set(w, h)
                outShadowTouchPoint.set(w / 2, h / 2)
            }

            override fun onDrawShadow(canvas: Canvas) {
                val d = drawable ?: return
                // Dessin centré, proportions gardées, à la taille qu'il aura sur l'accueil.
                val iw = d.intrinsicWidth.takeIf { it > 0 } ?: 1
                val ih = d.intrinsicHeight.takeIf { it > 0 } ?: 1
                val box = min(w, h) * fraction
                val scale = if (fraction >= 1f) min(w.toFloat() / iw, h.toFloat() / ih) else box / max(iw, ih)
                val dw = (iw * scale).roundToInt()
                val dh = (ih * scale).roundToInt()
                val l = (w - dw) / 2
                val t = (h - dh) / 2
                val old = d.copyBounds()
                d.setBounds(l, t, l + dw, t + dh)
                d.alpha = 220
                d.draw(canvas)
                d.alpha = 255
                d.bounds = old
            }
        }
        source.startDragAndDrop(null, shadow, info, 0)
    }

    /** Case visée : l'élément est centré sous le centre de l'ombre. */
    private fun target(info: DragInfo, x: Float, y: Float): Cell {
        val cx = x - info.offX + info.shadowW / 2f
        val cy = y - info.offY + info.shadowH / 2f
        return GridMath.snap(
            cx - info.item.cell.w * cellW / 2f - paddingLeft,
            cy - info.item.cell.h * cellH / 2f - paddingTop,
            cellW, cellH, info.item.cell.w, info.item.cell.h, cols, rows,
        )
    }

    private fun handleDrag(e: DragEvent): Boolean {
        val info = e.localState as? DragInfo ?: return false
        when (e.action) {
            DragEvent.ACTION_DRAG_STARTED -> return true
            DragEvent.ACTION_DRAG_LOCATION -> {
                if (!info.movedAway && hypot(e.x - info.startX, e.y - info.startY) > touchSlop * 2) {
                    info.movedAway = true
                    cb.onDragMovedAway(info)
                }
                preview = cellRect(target(info, e.x, e.y))
                invalidate()
            }
            DragEvent.ACTION_DRAG_EXITED -> {
                preview = null
                invalidate()
            }
            DragEvent.ACTION_DROP -> {
                preview = null
                invalidate()
                val moved = info.movedAway || hypot(e.x - info.startX, e.y - info.startY) > touchSlop * 2
                cb.onItemDropped(info, target(info, e.x, e.y), moved)
                return true
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                preview = null
                if (!info.isNew) info.view.visibility = VISIBLE
                invalidate()
            }
        }
        return true
    }
}
