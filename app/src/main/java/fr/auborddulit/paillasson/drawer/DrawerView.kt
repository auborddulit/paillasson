package fr.auborddulit.paillasson.drawer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Insets
import android.util.TypedValue
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import fr.auborddulit.paillasson.core.dp
import fr.auborddulit.paillasson.core.dpi
import fr.auborddulit.paillasson.data.AppEntry
import fr.auborddulit.paillasson.home.AppIconView
import fr.auborddulit.paillasson.icons.IconProvider
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Tiroir d'applications : liste A→Z en grille, fond transparent par défaut.
 * S'ouvre par le bas ; on le referme en tirant vers le bas quand la liste est en haut.
 */
@SuppressLint("ViewConstructor")
class DrawerView(
    context: Context,
    private val icons: IconProvider,
    private val actions: Actions,
) : FrameLayout(context) {

    interface Actions {
        fun launch(app: AppEntry, view: AppIconView)
        fun showMenu(app: AppEntry, view: AppIconView)

        /** Appui long : glisser l'app vers l'accueil. false = impossible (accueil verrouillé). */
        fun startDrag(app: AppEntry, view: AppIconView): Boolean
    }

    private val list = RecyclerView(context)
    private val layoutManager = GridLayoutManager(context, 7)
    private val adapter = Adapter()

    private var cols = 7
    private var iconScale = 0.62f
    private var showLabels = true
    private var labelSizeSp = 11f
    private var rowHeight = 1f
    private var iconPx = 0
    private var itemHeight = 0

    var isOpen = false
        private set

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downRawY = 0f
    private var lastRawY = 0f
    private var lastTime = 0L
    private var velocity = 0f
    private var dragging = false

    init {
        list.layoutManager = layoutManager
        list.adapter = adapter
        list.clipToPadding = false
        list.overScrollMode = OVER_SCROLL_NEVER
        list.itemAnimator = null
        addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        visibility = INVISIBLE
        isClickable = true
    }

    /**
     * @param rowHeight hauteur des lignes, 1 = normale
     * @param bgColor couleur du fond (RVB) ; @param opacityPercent 0 = transparent
     */
    fun configure(
        cols: Int,
        iconScale: Float,
        showLabels: Boolean,
        labelSizeSp: Float,
        rowHeight: Float,
        bgColor: Int,
        opacityPercent: Int,
    ) {
        this.cols = cols
        this.iconScale = iconScale
        this.showLabels = showLabels
        this.labelSizeSp = labelSizeSp
        this.rowHeight = rowHeight
        layoutManager.spanCount = cols
        val alpha = (opacityPercent * 255 / 100).coerceIn(0, 255)
        setBackgroundColor(Color.argb(alpha, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor)))
        computeSizes()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun setApps(apps: List<AppEntry>) {
        adapter.items = apps
        adapter.notifyDataSetChanged()
    }

    fun setInsets(i: Insets) {
        list.setPadding(i.left, i.top + context.dpi(24f), i.right, i.bottom + context.dpi(16f))
        computeSizes()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeSizes()
        if (!isOpen) translationY = h.toFloat()
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun computeSizes() {
        val inner = width - list.paddingLeft - list.paddingRight
        if (inner <= 0) return
        val colW = inner.toFloat() / cols
        iconPx = (colW * iconScale).roundToInt()
        val labelPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, labelSizeSp, resources.displayMetrics)
        val base = if (showLabels) iconPx + context.dp(4f) + labelPx * 1.25f + context.dp(16f) else colW * 0.95f
        itemHeight = (base * rowHeight).roundToInt()
        adapter.notifyDataSetChanged()
    }

    fun open() {
        if (isOpen) return
        isOpen = true
        animate().cancel()
        list.scrollToPosition(0)
        visibility = VISIBLE
        if (translationY == 0f) translationY = (if (height > 0) height else resources.displayMetrics.heightPixels).toFloat()
        animateTo(0f)
    }

    fun close(animated: Boolean) {
        if (!isOpen && visibility != VISIBLE) return
        isOpen = false
        animate().cancel()
        val target = (if (height > 0) height else resources.displayMetrics.heightPixels).toFloat()
        if (!animated) {
            translationY = target
            visibility = INVISIBLE
            return
        }
        animate().translationY(target).setDuration(200).setInterpolator(AccelerateInterpolator())
            .withEndAction { if (!isOpen) visibility = INVISIBLE }
            .start()
    }

    private fun animateTo(y: Float) {
        animate().translationY(y).setDuration(250).setInterpolator(DecelerateInterpolator(2f)).start()
    }

    // ------------------------------------------------------------------ tirer pour fermer

    private fun track(ev: MotionEvent) {
        val dt = (ev.eventTime - lastTime).coerceAtLeast(1L)
        velocity = (ev.rawY - lastRawY) / dt * 1000f
        lastRawY = ev.rawY
        lastTime = ev.eventTime
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawY = ev.rawY
                lastRawY = ev.rawY
                lastTime = ev.eventTime
                velocity = 0f
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                track(ev)
                if (!dragging && ev.rawY - downRawY > slop && !list.canScrollVertically(-1)) {
                    dragging = true
                    downRawY = ev.rawY
                }
            }
        }
        return dragging
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawY = ev.rawY
                lastRawY = ev.rawY
                lastTime = ev.eventTime
                velocity = 0f
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                track(ev)
                if (!dragging && ev.rawY - downRawY > slop) {
                    dragging = true
                    downRawY = ev.rawY
                }
                if (dragging) translationY = max(0f, ev.rawY - downRawY)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    if (translationY > height * 0.2f || velocity > context.dp(900f)) close(true) else animateTo(0f)
                }
                dragging = false
            }
        }
        return true
    }

    // ------------------------------------------------------------------ liste

    private class Holder(val view: AppIconView) : RecyclerView.ViewHolder(view)

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        var items: List<AppEntry> = emptyList()

        override fun getItemCount() = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(AppIconView(parent.context))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val app = items[position]
            val v = holder.view
            v.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, itemHeight.coerceAtLeast(1))
            v.iconSizePx = iconPx
            v.showLabel = showLabels
            v.labelSizeSp = labelSizeSp
            v.label = app.label
            v.icon = icons.icon(app)
            v.setOnClickListener { actions.launch(app, v) }
            // Appui long : on glisse vers l'accueil ; sans bouger, le menu s'ouvre au lâcher.
            v.setOnLongClickListener {
                if (!actions.startDrag(app, v)) actions.showMenu(app, v)
                true
            }
        }
    }
}
