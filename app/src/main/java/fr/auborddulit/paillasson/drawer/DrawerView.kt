package fr.auborddulit.paillasson.drawer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Insets
import android.util.TypedValue
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import fr.auborddulit.paillasson.core.dp
import fr.auborddulit.paillasson.core.dpi
import fr.auborddulit.paillasson.data.AppEntry
import fr.auborddulit.paillasson.home.AppIconView
import fr.auborddulit.paillasson.icons.IconProvider
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Tiroir d'applications : liste A→Z en grille, fond transparent par défaut.
 * S'ouvre par le bas, ou sur place avec un des [DrawerEffect] ; on le referme en tirant vers le bas
 * quand la liste est en haut. [onProgress] suit sa position (0 = fermé, 1 = ouvert) : l'accueil s'en sert pour s'effacer ou se flouter.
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

    internal val list = RecyclerView(context)
    /** false : « Tout sur une page » et tout tient, la liste ne défile pas. */
    private var scrollable = true
    private val layoutManager = object : GridLayoutManager(context, 7) {
        override fun canScrollVertically() = scrollable && super.canScrollVertically()
    }
    private val adapter = Adapter()

    private var cols = 7
    private var iconScale = 0.62f
    private var showLabels = true
    private var labelSizeSp = 11f
    private var rowHeight = 1f
    private var onePage = false
    private var insets = Insets.NONE
    private var iconPx = 0
    private var itemLabelSp = 11f
    private var itemHeight = 0

    var isOpen = false
        private set

    /** Appelé à chaque changement de position, avec [progress]. */
    var onProgress: ((Float) -> Unit)? = null
    private var reported = -1f

    private var effect = DrawerEffect.SLIDE
    private var fx: EffectAnim? = null
    private var fxAnimator: ValueAnimator? = null

    /** Avancée de l'effet en cours (1 hors effet) ; la position du tiroir compte en plus. */
    private var shown = 1f

    /** Couleur du fond avec l'opacité réglée ; un effet peut la faire apparaître en fondu. */
    private var bgArgb = Color.TRANSPARENT

    /** Part du tiroir à l'écran : 0 = fermé, 1 = ouvert. */
    val progress: Float
        get() = if (visibility != VISIBLE || height <= 0) 0f else (shown * (1f - translationY / height)).coerceIn(0f, 1f)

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
     * @param onePage tout sur une page : les lignes se resserrent si besoin (voir [DrawerFit])
     * @param bgColor couleur du fond (RVB) ; @param opacityPercent 0 = transparent
     * @param withBackground false : aucun fond (mode « Fond d'écran »)
     * @param effect effet d'ouverture et de fermeture
     */
    fun configure(
        cols: Int,
        iconScale: Float,
        showLabels: Boolean,
        labelSizeSp: Float,
        rowHeight: Float,
        onePage: Boolean = false,
        bgColor: Int,
        opacityPercent: Int,
        withBackground: Boolean = true,
        effect: DrawerEffect = DrawerEffect.SLIDE,
    ) {
        this.effect = effect
        this.cols = cols
        this.iconScale = iconScale
        this.showLabels = showLabels
        this.labelSizeSp = labelSizeSp
        this.rowHeight = rowHeight
        this.onePage = onePage
        layoutManager.spanCount = cols
        val alpha = if (withBackground) (opacityPercent * 255 / 100).coerceIn(0, 255) else 0
        bgArgb = Color.argb(alpha, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor))
        setBackgroundColor(bgArgb)
        computeSizes()
    }

    /** Opacité par package (mise en avant des apps les plus ouvertes) ; null = toutes nettes. */
    private var emphasis: Map<String, Float>? = null

    @SuppressLint("NotifyDataSetChanged")
    fun setEmphasis(alphaByPackage: Map<String, Float>?) {
        if (alphaByPackage == emphasis) return
        emphasis = alphaByPackage
        adapter.notifyDataSetChanged()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun setApps(apps: List<AppEntry>) {
        adapter.items = apps
        // Le nombre de lignes compte pour « Tout sur une page ».
        computeSizes()
        adapter.notifyDataSetChanged()
    }

    /** Les icônes ont changé (icônes datées, à minuit) : les redemander. */
    @SuppressLint("NotifyDataSetChanged")
    fun refreshIcons() = adapter.notifyDataSetChanged()

    fun setInsets(i: Insets) {
        insets = i
        computeSizes()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeSizes()
        if (!isOpen) translationY = h.toFloat()
        report()
    }

    private fun place(y: Float) {
        translationY = y
        report()
    }

    private fun report() {
        val p = progress
        if (p == reported) return
        reported = p
        onProgress?.invoke(p)
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun computeSizes() {
        val i = insets
        val inner = width - i.left - i.right
        if (inner <= 0) return
        val colW = inner.toFloat() / cols
        val icon = colW * iconScale
        val labelPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, labelSizeSp, resources.displayMetrics)
        val label = if (showLabels) labelPx * 1.25f else 0f
        val gap = if (showLabels) context.dp(4f) else 0f
        val normal = (if (showLabels) icon + gap + label + context.dp(16f) else colW * 0.95f) * rowHeight
        // Haut de la première icône : juste sous la barre d'état.
        val top = i.top + context.dp(TOP_GAP_DP)
        val rows = (adapter.items.size + cols - 1) / cols
        val fit = if (onePage && height > 0) {
            DrawerFit.fit(rows, normal, icon, label, gap, height - top - i.bottom - context.dp(BOTTOM_GAP_DP), context.dp(2f))
        } else {
            DrawerFit.Result(normal, 1f, false)
        }
        iconPx = (icon * fit.scale).roundToInt()
        itemLabelSp = labelSizeSp * fit.scale
        itemHeight = fit.item.toInt().coerceAtLeast(1)
        // Le contenu est centré dans sa case : on remonte la liste de la moitié du vide.
        val content = min(iconPx + gap + label * fit.scale, itemHeight.toFloat())
        val padTop = (top - (itemHeight - content) / 2f).roundToInt().coerceAtLeast(0)
        val onScreen = onePage && fit.fits
        val padBottom = if (onScreen) (height - padTop - rows * itemHeight).coerceAtLeast(0) else i.bottom + context.dpi(16f)
        scrollable = !onScreen
        if (onScreen) list.scrollToPosition(0)
        list.setPadding(i.left, padTop, i.right, padBottom)
        adapter.notifyDataSetChanged()
    }

    private val closedY: Float
        get() = (if (height > 0) height else resources.displayMetrics.heightPixels).toFloat()

    fun open() {
        if (isOpen) return
        isOpen = true
        stopAnimations()
        list.scrollToPosition(0)
        visibility = VISIBLE
        if (effect != DrawerEffect.SLIDE) {
            translationY = 0f
            play(opening = true)
            return
        }
        if (translationY == 0f) translationY = closedY
        report()
        animateTo(0f)
    }

    fun close(animated: Boolean) {
        if (!isOpen && visibility != VISIBLE) return
        isOpen = false
        stopAnimations()
        val target = closedY
        if (!animated) {
            translationY = target
            hide()
            report()
            return
        }
        if (effect != DrawerEffect.SLIDE) {
            // Tiré vers le bas ou non : l'effet de fermeture se joue là où est le tiroir.
            play(opening = false)
            return
        }
        animate().translationY(target).setDuration(200).setInterpolator(AccelerateInterpolator())
            .setUpdateListener { report() }
            .withEndAction {
                if (!isOpen) hide()
                report()
            }
            .start()
    }

    /** Fermé : caché, et revenu en haut pour la prochaine ouverture (un effet part des cases du haut). */
    private fun hide() {
        visibility = INVISIBLE
        list.scrollToPosition(0)
    }

    private fun stopAnimations() {
        animate().cancel()
        fxAnimator?.cancel()
    }

    /** Joue l'ouverture ou la fermeture de l'effet choisi. */
    private fun play(opening: Boolean) {
        val anim = effect.create(this, opening) ?: return
        fx = anim
        step(anim, 0f, opening)
        fxAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            // Les effets sont écrits en temps « de démo » ; ils jouent [EFFECT_SPEED] fois plus vite.
            duration = anim.durationMs / EFFECT_SPEED
            interpolator = LinearInterpolator()
            addUpdateListener { step(anim, it.animatedValue as Float, opening) }
            addListener(object : AnimatorListenerAdapter() {
                // Aussi appelé si l'effet est interrompu (fermé pendant l'ouverture…).
                override fun onAnimationEnd(animation: Animator) {
                    anim.reset()
                    if (fx === anim) fx = null
                    if (fxAnimator === animation) fxAnimator = null
                    shown = 1f
                    setBackgroundColor(bgArgb)
                    if (!opening && !isOpen) {
                        hide()
                        translationY = closedY
                    }
                    invalidate()
                    report()
                }
            })
            start()
        }
    }

    private fun step(anim: EffectAnim, t: Float, opening: Boolean) {
        anim.apply(t)
        if (anim.fadesBackground) {
            val ms = t * anim.durationMs
            setBackgroundAlpha(if (opening) (ms / 260f).coerceAtMost(1f) else 1f - ((ms - 140f) / 260f).coerceIn(0f, 1f))
        }
        shown = if (opening) t else 1f - t
        invalidate()
        report()
    }

    private fun setBackgroundAlpha(f: Float) {
        setBackgroundColor(Color.argb((Color.alpha(bgArgb) * f).roundToInt(), Color.red(bgArgb), Color.green(bgArgb), Color.blue(bgArgb)))
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        fx?.draw(canvas)
    }

    private fun animateTo(y: Float) {
        animate().translationY(y).setDuration(250).setInterpolator(DecelerateInterpolator(2f))
            .setUpdateListener { report() }
            .start()
    }

    // ------------------------------------------------------------------ tirer pour fermer

    private fun track(ev: MotionEvent) {
        val dt = (ev.eventTime - lastTime).coerceAtLeast(1L)
        velocity = (ev.rawY - lastRawY) / dt * 1000f
        lastRawY = ev.rawY
        lastTime = ev.eventTime
    }

    // En cours de fermeture : on avale le toucher. Tirer à nouveau annulait la fermeture et laissait
    // le tiroir à l'écran, marqué fermé (Retour et Accueil ne le fermaient plus).
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean = if (!isOpen) true else super.dispatchTouchEvent(ev)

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
                    downRawY = ev.rawY - translationY
                    stopAnimations()
                }
                if (dragging) place(max(0f, ev.rawY - downRawY))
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

        // Un effet transforme les cases à l'écran ; une case qui en sort (cache, recyclage) doit revenir normale.
        override fun onViewDetachedFromWindow(holder: Holder) {
            holder.view.apply {
                alpha = 1f
                scaleX = 1f
                scaleY = 1f
                translationX = 0f
                translationY = 0f
            }
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val app = items[position]
            val v = holder.view
            v.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, itemHeight.coerceAtLeast(1))
            v.iconSizePx = iconPx
            v.showLabel = showLabels
            v.labelSizeSp = itemLabelSp
            v.label = app.label
            v.icon = icons.icon(app)
            v.dim = emphasis?.get(app.component.packageName) ?: 1f
            v.setOnClickListener { actions.launch(app, v) }
            // Appui long : on glisse vers l'accueil ; sans bouger, le menu s'ouvre au lâcher.
            v.setOnLongClickListener {
                if (!actions.startDrag(app, v)) actions.showMenu(app, v)
                true
            }
        }
    }

    private companion object {
        /** Vitesse des effets (sauf le glissement) : 2 = deux fois plus vite que leur temps de base. */
        const val EFFECT_SPEED = 2L

        /** Écart entre la barre d'état et le haut des premières icônes, en dp. */
        const val TOP_GAP_DP = 4f

        /** « Tout sur une page » : écart minimal en bas, au-dessus de la barre de navigation, en dp. */
        const val BOTTOM_GAP_DP = 8f
    }
}
