package fr.auborddulit.paillasson.drawer

import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RenderEffect
import android.view.View
import android.view.animation.PathInterpolator
import fr.auborddulit.paillasson.core.dp
import fr.auborddulit.paillasson.home.AppIconView
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Effets d'ouverture et de fermeture du tiroir (réglage « Effet d'ouverture »).
 * Glissement : le tiroir monte, comme avant. Les autres jouent sur place, tout en blanc.
 */
enum class DrawerEffect(val key: String) {
    SLIDE("slide"),
    GLITCH("glitch"),
    CRT("crt"),
    HYPER("hyper"),
    SCAN("scan");

    /** L'animation de cet effet, ou null pour le glissement (géré par le tiroir lui-même). */
    internal fun create(drawer: DrawerView, opening: Boolean): EffectAnim? = when (this) {
        SLIDE -> null
        GLITCH -> GlitchAnim(drawer, opening)
        CRT -> CrtAnim(drawer, opening)
        HYPER -> HyperAnim(drawer, opening)
        SCAN -> ScanAnim(drawer, opening)
    }

    companion object {
        fun of(key: String?): DrawerEffect = entries.firstOrNull { it.key == key } ?: SLIDE
    }
}

/**
 * Une ouverture ou une fermeture : [apply] reçoit t, le temps écoulé de 0 à 1 (linéaire) ;
 * [draw] dessine par-dessus les apps ; [reset] remet tout comme au repos.
 */
internal abstract class EffectAnim(protected val drawer: DrawerView, protected val opening: Boolean) {
    /** Durée de base, en ms ; le tiroir la joue deux fois plus vite (EFFECT_SPEED). */
    abstract val durationMs: Long

    /** true : le fond du tiroir apparaît (ou disparaît) en fondu. false : l'effet le transforme lui-même. */
    open val fadesBackground = true

    protected val list get() = drawer.list
    protected fun dp(v: Float) = drawer.context.dp(v)

    abstract fun apply(t: Float)
    open fun draw(canvas: Canvas) {}
    abstract fun reset()

    /** Les apps visibles du tiroir. */
    protected inline fun forEachItem(block: (View) -> Unit) {
        for (i in 0 until list.childCount) block(list.getChildAt(i))
    }

    protected fun resetItems() = forEachItem {
        it.translationX = 0f
        it.translationY = 0f
        it.scaleX = 1f
        it.scaleY = 1f
        it.alpha = 1f
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun clamp01(v: Float) = v.coerceIn(0f, 1f)
private val decelerate = PathInterpolator(0.2f, 0.7f, 0.2f, 1f)
private val accelerate = PathInterpolator(0.5f, 0f, 0.9f, 0.6f)

// ---------------------------------------------------------------------- télé cathodique

/**
 * Ouverture : une ligne blanche s'étire, puis s'ouvre en écran. Fermeture : l'image s'écrase
 * en ligne, puis en point, qui s'éteint.
 */
internal class CrtAnim(drawer: DrawerView, opening: Boolean) : EffectAnim(drawer, opening) {
    override val durationMs = if (opening) 420L else 460L
    override val fadesBackground = false
    private val paint = Paint().apply { color = Color.WHITE }
    private var flash = 0f

    override fun apply(t: Float) {
        val line = (dp(3f) / drawer.height.coerceAtLeast(1)).coerceAtMost(1f)
        val dot = (dp(6f) / drawer.width.coerceAtLeast(1)).coerceAtMost(1f)
        var sx = 1f
        var sy = 1f
        var alpha = 1f
        if (opening) {
            if (t < 0.3f) {
                sx = decelerate.getInterpolation(t / 0.3f).coerceAtLeast(0.001f)
                sy = line
                flash = 1f
            } else {
                val u = decelerate.getInterpolation((t - 0.3f) / 0.7f)
                sy = lerp(line, 1f, u)
                flash = 1f - u
            }
        } else {
            when {
                t < 0.45f -> {
                    val u = accelerate.getInterpolation(t / 0.45f)
                    sy = lerp(1f, line, u)
                    flash = u
                }
                t < 0.8f -> {
                    sy = line
                    sx = lerp(1f, dot, accelerate.getInterpolation((t - 0.45f) / 0.35f))
                    flash = 1f
                }
                else -> {
                    sy = line
                    sx = dot
                    flash = 1f
                    alpha = 1f - (t - 0.8f) / 0.2f
                }
            }
        }
        drawer.scaleX = sx
        drawer.scaleY = sy
        drawer.alpha = alpha
    }

    override fun draw(canvas: Canvas) {
        if (flash <= 0f) return
        paint.alpha = (flash * 255).roundToInt()
        canvas.drawRect(0f, 0f, drawer.width.toFloat(), drawer.height.toFloat(), paint)
    }

    override fun reset() {
        drawer.scaleX = 1f
        drawer.scaleY = 1f
        drawer.alpha = 1f
        flash = 0f
    }
}

// ---------------------------------------------------------------------- glitch

/**
 * Le tiroir arrive en tranches décalées, avec un léger dédoublement blanc, comme un signal
 * brouillé, puis se stabilise d'un coup. La fermeture brouille l'image puis l'écrase.
 * Volontairement discret : peu d'images, des tranches larges et des reflets pâles, pour éviter
 * l'effet stroboscope.
 */
internal class GlitchAnim(drawer: DrawerView, opening: Boolean) : EffectAnim(drawer, opening) {
    override val durationMs = 400L

    private class Frame(val dx: Float, val dy: Float, val top: Float, val bottom: Float, val sliced: Boolean, val left: Float, val right: Float, val alpha: Float)

    private val frames = List(FRAMES) { i ->
        val top = Random.nextFloat() * 0.3f
        Frame(
            dx = (Random.nextFloat() - 0.5f) * dp(20f),
            dy = (Random.nextFloat() - 0.5f) * dp(4f),
            top = top,
            bottom = min(1f, top + 0.55f + Random.nextFloat() * 0.35f),
            sliced = i % 2 == 1,
            left = dp(2f) + Random.nextFloat() * dp(3f),
            right = dp(2f) + Random.nextFloat() * dp(3f),
            // Pas d'image vide au milieu : l'image monte (ou descend) d'un cran à chaque palier.
            alpha = if (opening) (i + 1f) / FRAMES else 1f - i.toFloat() / FRAMES,
        )
    }
    private var shown = -1
    private val bars = Paint().apply { color = Color.WHITE }

    override fun apply(t: Float) {
        val i = if (t >= 1f) FRAMES else (t * FRAMES).toInt()
        if (i == shown) return
        shown = i
        if (i >= FRAMES) {
            clear()
            if (!opening) {
                list.alpha = 0f
                list.scaleY = 0.02f
            }
            return
        }
        val f = frames[i]
        list.translationX = f.dx
        list.translationY = f.dy
        list.alpha = f.alpha
        list.clipBounds = if (f.sliced) Rect(0, (f.top * list.height).roundToInt(), list.width, (f.bottom * list.height).roundToInt()) else null
        list.setRenderEffect(ghosts(f.left, f.right))
    }

    /** Deux copies blanches, décalées à gauche et à droite, sous l'image. */
    private fun ghosts(left: Float, right: Float): RenderEffect {
        val white = BlendModeColorFilter(0x4DFFFFFF, BlendMode.SRC_IN)
        val l = RenderEffect.createOffsetEffect(-left, 0f, RenderEffect.createColorFilterEffect(white))
        val r = RenderEffect.createOffsetEffect(right, 0f, RenderEffect.createColorFilterEffect(white))
        return RenderEffect.createBlendModeEffect(
            RenderEffect.createBlendModeEffect(l, r, BlendMode.SRC_OVER),
            RenderEffect.createOffsetEffect(0f, 0f),
            BlendMode.SRC_OVER,
        )
    }

    override fun draw(canvas: Canvas) {
        if (shown !in 0 until FRAMES) return
        // Parasites : quelques traits blancs, tirés au hasard à chaque image.
        repeat(2) {
            bars.alpha = 15 + Random.nextInt(25)
            val y = Random.nextFloat() * drawer.height
            canvas.drawRect(0f, y, drawer.width.toFloat(), y + dp(1f) + Random.nextFloat() * dp(4f), bars)
        }
    }

    private fun clear() {
        list.translationX = 0f
        list.translationY = 0f
        list.alpha = 1f
        list.scaleY = 1f
        list.clipBounds = null
        list.setRenderEffect(null)
    }

    override fun reset() {
        shown = -1
        clear()
    }

    private companion object {
        const val FRAMES = 6
    }
}

// ---------------------------------------------------------------------- hyperespace

/**
 * Ouverture : les apps jaillissent du centre dans des traînées d'étoiles et se posent à leur place.
 * Fermeture : saut en avant, tout file vers les bords.
 */
internal class HyperAnim(drawer: DrawerView, opening: Boolean) : EffectAnim(drawer, opening) {
    override val durationMs = if (opening) 530L else 430L
    private val travel = if (opening) 460f else 380f
    private val ease = if (opening) PathInterpolator(0.15f, 0.85f, 0.25f, 1f) else PathInterpolator(0.6f, 0f, 0.9f, 0.4f)

    private class Star(val angle: Float, val speed: Float, val alpha: Float)

    private val stars = List(70) { Star(Random.nextFloat() * 6.2832f, 0.6f + Random.nextFloat() * 0.8f, if (Random.nextInt(3) == 0) 0.6f else 1f) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = dp(1.2f)
        strokeCap = Paint.Cap.ROUND
    }
    private var ms = 0f

    override fun apply(t: Float) {
        ms = t * durationMs
        val cx = list.width / 2f
        val cy = list.height / 2f
        forEachItem { c ->
            val pos = list.getChildAdapterPosition(c).coerceAtLeast(0)
            val x = c.left + c.width / 2f
            val y = c.top + c.height / 2f
            val delay = (pos * 37 % (if (opening) 71 else 51)).toFloat()
            val e = ease.getInterpolation(clamp01((ms - delay) / travel))
            if (opening) {
                c.translationX = (cx - x) * (1f - e)
                c.translationY = (cy - y) * (1f - e)
                val s = 0.05f + 0.95f * e
                c.scaleX = s
                c.scaleY = s
                c.alpha = clamp01((ms - delay) / travel / 0.3f)
            } else {
                c.translationX = (x - cx) * 1.6f * e
                c.translationY = (y - cy) * 1.6f * e
                val s = 1f + 0.8f * e
                c.scaleX = s
                c.scaleY = s
                c.alpha = 1f - e
            }
        }
    }

    override fun draw(canvas: Canvas) {
        val k = clamp01(ms / travel)
        if (k >= 1f) return
        val cx = drawer.width / 2f
        val cy = drawer.height / 2f
        val far = hypot(cx, cy) * 1.3f
        val e = if (opening) k else k * k
        val fade = if (opening) 1f - k else min(1f, k * 2f) * (1f - k * 0.5f)
        for (s in stars) {
            val r1 = e * far * s.speed
            val r0 = r1 * (if (opening) 0.35f else 0.15f)
            val dx = cos(s.angle)
            val dy = sin(s.angle)
            paint.alpha = (fade * s.alpha * 255).roundToInt()
            canvas.drawLine(cx + dx * r0, cy + dy * r0, cx + dx * r1, cy + dy * r1, paint)
        }
    }

    override fun reset() = resetItems()
}

// ---------------------------------------------------------------------- scanner

/**
 * Un trait blanc lumineux balaie l'écran de bas en haut : les apps apparaissent d'abord
 * en fil de fer, puis pleines. Fermeture : le balayage redescend et les efface.
 */
internal class ScanAnim(drawer: DrawerView, opening: Boolean) : EffectAnim(drawer, opening) {
    private val sweep = if (opening) 520f else 420f
    private val itemMs = if (opening) 300f else 240f
    override val durationMs = (sweep * 0.92f + itemMs).toLong()

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        setShadowLayer(dp(10f), 0f, 0f, Color.WHITE)
    }
    private val wirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
        setShadowLayer(dp(5f), 0f, 0f, Color.WHITE)
    }
    private val dashPaint = Paint(wirePaint).apply { pathEffect = DashPathEffect(floatArrayOf(dp(3f), dp(2f)), 0f) }
    private val icon = Rect()
    private var ms = 0f

    /** Fil de fer de chaque app, de 0 à 1, dans l'ordre des vues. */
    private var wires = FloatArray(0)

    override fun apply(t: Float) {
        ms = t * durationMs
        val h = drawer.height.coerceAtLeast(1).toFloat()
        if (wires.size < list.childCount) wires = FloatArray(list.childCount)
        var i = 0
        forEachItem { c ->
            (c as? AppIconView)?.iconBounds(icon) ?: icon.set(0, 0, c.width, c.width)
            val y = (c.top + icon.exactCenterY()) / h
            val delay = if (opening) (1f - y) * sweep * 0.92f - 30f else y * sweep * 0.92f - 20f
            val q = (ms - delay) / itemMs
            wires[i++] = when {
                q <= 0f || q >= 1f -> 0f
                opening -> if (q < 0.15f) q / 0.15f else if (q < 0.5f) 1f else 1f - (q - 0.5f) / 0.5f
                else -> if (q < 0.3f) q / 0.3f else 1f - (q - 0.3f) / 0.7f
            }
            c.alpha = if (opening) clamp01((q - 0.4f) / 0.6f) else if (q <= 0f) 1f else clamp01(1f - q / 0.3f)
        }
    }

    override fun draw(canvas: Canvas) {
        val h = drawer.height.toFloat()
        val w = drawer.width.toFloat()
        var i = 0
        forEachItem { c ->
            val a = wires.getOrElse(i++) { 0f }
            if (a <= 0f) return@forEachItem
            (c as? AppIconView)?.iconBounds(icon) ?: icon.set(0, 0, c.width, c.width)
            val x = list.left + c.left + icon.exactCenterX()
            val y = list.top + c.top + icon.exactCenterY()
            val r = icon.width() / 2f
            wirePaint.alpha = (a * 255).roundToInt()
            dashPaint.alpha = wirePaint.alpha
            canvas.drawCircle(x, y, r, wirePaint)
            val ly = y + r + dp(9f)
            canvas.drawLine(x - r - dp(6f), ly, x + r + dp(6f), ly, dashPaint)
        }
        // Le trait qui balaie
        val k = ms / (sweep * 0.92f)
        val y = if (opening) (1f - clamp01(k)) * h else clamp01(k) * h
        val a = if (k <= 1f) 1f else clamp01(1f - (ms - sweep * 0.92f) / (sweep * 0.08f))
        if (a <= 0f) return
        linePaint.alpha = (a * 255).roundToInt()
        canvas.drawRect(0f, y - dp(1f), w, y + dp(1f), linePaint)
    }

    override fun reset() = resetItems()
}
