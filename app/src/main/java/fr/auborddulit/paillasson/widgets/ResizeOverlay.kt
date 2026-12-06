package fr.auborddulit.paillasson.widgets

import android.annotation.SuppressLint
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import fr.auborddulit.paillasson.R
import fr.auborddulit.paillasson.core.Cell
import fr.auborddulit.paillasson.core.GridMath
import fr.auborddulit.paillasson.core.dp
import fr.auborddulit.paillasson.data.HomeItem
import fr.auborddulit.paillasson.home.WorkspaceView
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Cadre de redimensionnement d'un widget (comme dans Neo) : poignées sur les bords,
 * crayon pour reconfigurer (si le widget le permet), corbeille pour le retirer.
 * Toucher en dehors du cadre le ferme.
 */
@SuppressLint("ViewConstructor")
class ResizeOverlay(
    context: Context,
    private val ws: WorkspaceView,
    private val item: HomeItem,
    info: AppWidgetProviderInfo?,
    private val listener: Listener,
) : View(context) {

    interface Listener {
        /** Renvoie false si la nouvelle taille chevauche autre chose. */
        fun onResizeCommit(item: HomeItem, cell: Cell): Boolean
        fun onReconfigure(item: HomeItem)
        fun onRemove(item: HomeItem)
        fun onDismiss()
    }

    private enum class Handle { NONE, LEFT, TOP, RIGHT, BOTTOM }
    private enum class Button { NONE, EDIT, DELETE }

    private val rect = RectF()
    private val handleR = context.dp(9f)
    private val hitR = context.dp(28f)
    private val btnR = context.dp(22f)

    private val canH = info == null || info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0
    private val canV = info == null || info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0
    private val reconfigurable = info?.configure != null &&
        info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0

    private val minW: Int
    private val minH: Int
    private val maxW: Int
    private val maxH: Int

    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dp(2f)
        color = 0xFFFFFFFF.toInt()
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val btnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE0E0E0.toInt() }
    private val editIcon = context.getDrawable(R.drawable.ic_edit)
    private val deleteIcon = context.getDrawable(R.drawable.ic_delete)

    private var active = Handle.NONE
    private var pressed = Button.NONE
    private var lastX = 0f
    private var lastY = 0f

    init {
        val cw = ws.cellW
        val ch = ws.cellH
        fun span(px: Int, cell: Float, max: Int) = if (px <= 0) 1 else GridMath.spanFor(px, cell, max)
        val minWpx = info?.let { if (it.minResizeWidth > 0) it.minResizeWidth else it.minWidth } ?: 0
        val minHpx = info?.let { if (it.minResizeHeight > 0) it.minResizeHeight else it.minHeight } ?: 0
        minW = min(span(minWpx, cw, ws.cols), item.cell.w)
        minH = min(span(minHpx, ch, ws.rows), item.cell.h)
        maxW = info?.maxResizeWidth?.takeIf { it > 0 }?.let { max(span(it, cw, ws.cols), item.cell.w) } ?: ws.cols
        maxH = info?.maxResizeHeight?.takeIf { it > 0 }?.let { max(span(it, ch, ws.rows), item.cell.h) } ?: ws.rows
        sync()
    }

    /** Recale le cadre sur la position enregistrée du widget. */
    fun sync() {
        rect.set(ws.cellRect(item.cell))
        rect.offset(ws.left.toFloat(), ws.top.toFloat())
        invalidate()
    }

    private fun handles(): List<Pair<Handle, PointF>> = buildList {
        if (canH) {
            add(Handle.LEFT to PointF(rect.left, rect.centerY()))
            add(Handle.RIGHT to PointF(rect.right, rect.centerY()))
        }
        if (canV) {
            add(Handle.TOP to PointF(rect.centerX(), rect.top))
            add(Handle.BOTTOM to PointF(rect.centerX(), rect.bottom))
        }
    }

    private fun editCenter() = PointF(rect.right - btnR * 1.5f, rect.bottom - btnR * 1.5f)
    private fun deleteCenter() = PointF(rect.right - btnR * 1.5f, rect.top + btnR * 1.5f)
    private fun near(p: PointF, x: Float, y: Float, r: Float) = hypot(p.x - x, p.y - y) < r

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(rect, framePaint)
        for ((_, p) in handles()) canvas.drawCircle(p.x, p.y, handleR, fillPaint)
        drawButton(canvas, deleteCenter(), deleteIcon)
        if (reconfigurable) drawButton(canvas, editCenter(), editIcon)
    }

    private fun drawButton(canvas: Canvas, c: PointF, icon: android.graphics.drawable.Drawable?) {
        canvas.drawCircle(c.x, c.y, btnR, btnPaint)
        icon ?: return
        val half = (btnR * 0.55f).roundToInt()
        icon.setBounds(c.x.roundToInt() - half, c.y.roundToInt() - half, c.x.roundToInt() + half, c.y.roundToInt() + half)
        icon.draw(canvas)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.x
                lastY = e.y
                active = handles().firstOrNull { near(it.second, e.x, e.y, hitR) }?.first ?: Handle.NONE
                pressed = when {
                    active != Handle.NONE -> Button.NONE
                    near(deleteCenter(), e.x, e.y, btnR * 1.3f) -> Button.DELETE
                    reconfigurable && near(editCenter(), e.x, e.y, btnR * 1.3f) -> Button.EDIT
                    else -> Button.NONE
                }
                if (active == Handle.NONE && pressed == Button.NONE && !rect.contains(e.x, e.y)) {
                    listener.onDismiss()
                }
            }
            MotionEvent.ACTION_MOVE -> if (active != Handle.NONE) {
                val dx = e.x - lastX
                val dy = e.y - lastY
                val minPxW = ws.cellW * 0.6f
                val minPxH = ws.cellH * 0.6f
                when (active) {
                    Handle.LEFT -> rect.left = (rect.left + dx).coerceAtMost(rect.right - minPxW)
                    Handle.RIGHT -> rect.right = (rect.right + dx).coerceAtLeast(rect.left + minPxW)
                    Handle.TOP -> rect.top = (rect.top + dy).coerceAtMost(rect.bottom - minPxH)
                    Handle.BOTTOM -> rect.bottom = (rect.bottom + dy).coerceAtLeast(rect.top + minPxH)
                    Handle.NONE -> Unit
                }
                lastX = e.x
                lastY = e.y
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                if (active != Handle.NONE) {
                    commit()
                } else if (pressed == Button.DELETE && near(deleteCenter(), e.x, e.y, btnR * 1.3f)) {
                    listener.onRemove(item)
                } else if (pressed == Button.EDIT && near(editCenter(), e.x, e.y, btnR * 1.3f)) {
                    listener.onReconfigure(item)
                }
                active = Handle.NONE
                pressed = Button.NONE
            }
            MotionEvent.ACTION_CANCEL -> {
                active = Handle.NONE
                pressed = Button.NONE
                sync()
            }
        }
        return true
    }

    /** Arrondit le cadre à la grille, applique les tailles mini/maxi du widget. */
    private fun commit() {
        val ox = ws.left + ws.paddingLeft
        val oy = ws.top + ws.paddingTop
        val old = item.cell
        var x = ((rect.left - ox) / ws.cellW).roundToInt()
        var y = ((rect.top - oy) / ws.cellH).roundToInt()
        val r = ((rect.right - ox) / ws.cellW).roundToInt()
        val b = ((rect.bottom - oy) / ws.cellH).roundToInt()
        val w = (r - x).coerceIn(minW, maxW)
        val h = (b - y).coerceIn(minH, maxH)
        // Si on a tiré le bord gauche/haut, c'est le bord opposé qui reste fixe.
        if (active == Handle.LEFT) x = old.x + old.w - w
        if (active == Handle.TOP) y = old.y + old.h - h
        x = x.coerceIn(0, (ws.cols - w).coerceAtLeast(0))
        y = y.coerceIn(0, (ws.rows - h).coerceAtLeast(0))
        listener.onResizeCommit(item, Cell(x, y, w, h))
        sync()
    }
}
