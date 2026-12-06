package fr.auborddulit.paillasson.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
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
import kotlin.math.roundToInt

/**
 * L'écran d'accueil : une seule page, grille cols × rows, éléments posés librement.
 *
 * Gestes sur une zone vide (ou en glissant depuis une icône) : haut → tiroir,
 * bas → notifications, double-tap → verrouiller, appui long → menu.
 * Sur un widget, les gestes vont au widget (pour que l'agenda défile).
 */
class WorkspaceView(context: Context, private val cb: Callbacks) : ViewGroup(context) {

    interface Callbacks {
        fun onSwipeUp()
        fun onSwipeDown()
        fun onDoubleTap()
        fun onEmptyLongPress(x: Float, y: Float)
        fun onEmptyTap(rawX: Float, rawY: Float)
        fun onItemDropped(drag: DragInfo, target: Cell, moved: Boolean)
    }

    class LP(var cell: Cell) : ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)

    class DragInfo(
        val item: HomeItem,
        val view: View,
        val offX: Float,
        val offY: Float,
        val startX: Float,
        val startY: Float,
    )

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
        val info = DragInfo(item, view, offX, offY, view.left + offX, view.top + offY)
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

    private fun target(info: DragInfo, x: Float, y: Float): Cell = GridMath.snap(
        x - info.offX - paddingLeft,
        y - info.offY - paddingTop,
        cellW, cellH, info.item.cell.w, info.item.cell.h, cols, rows,
    )

    private fun handleDrag(e: DragEvent): Boolean {
        val info = e.localState as? DragInfo ?: return false
        when (e.action) {
            DragEvent.ACTION_DRAG_STARTED -> return true
            DragEvent.ACTION_DRAG_LOCATION -> {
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
                val moved = hypot(e.x - info.startX, e.y - info.startY) > touchSlop * 2
                cb.onItemDropped(info, target(info, e.x, e.y), moved)
                return true
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                preview = null
                info.view.visibility = VISIBLE
                invalidate()
            }
        }
        return true
    }
}
