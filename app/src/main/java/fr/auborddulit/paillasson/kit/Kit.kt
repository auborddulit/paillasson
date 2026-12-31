package fr.auborddulit.paillasson.kit

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import fr.auborddulit.paillasson.R
import fr.auborddulit.paillasson.core.dpi
import io.github.auborddulit.kit.base.R as KitR

/**
 * Éléments du kit graphisme dessinés avec les vues de base d'Android (Paillasson n'embarque pas
 * Material) : en-tête d'écran secondaire, titres de section, cartes, lignes, interrupteurs, curseurs,
 * sélecteurs à cases et pastilles d'accent. Toutes les couleurs viennent du kit et de l'accent choisi.
 */
object Kit {
    fun accent(context: Context): Int = attrColor(context, android.R.attr.colorAccent)

    fun onAccent(context: Context): Int = attrColor(context, R.attr.paillassonSurAccent)

    fun color(context: Context, res: Int): Int = context.getColor(res)

    private fun attrColor(context: Context, attr: Int): Int {
        val a = context.obtainStyledAttributes(intArrayOf(attr))
        val c = a.getColor(0, 0)
        a.recycle()
        return c
    }

    private fun ripple(context: Context, mask: GradientDrawable? = null, content: GradientDrawable? = null) =
        RippleDrawable(ColorStateList.valueOf(color(context, KitR.color.kit_separateur)), content, mask)

    private fun rounded(context: Context, fill: Int, radiusDp: Float, strokeColor: Int? = null) = GradientDrawable().apply {
        cornerRadius = context.dpi(radiusDp).toFloat()
        setColor(fill)
        if (strokeColor != null) setStroke(context.dpi(1f).coerceAtLeast(1), strokeColor)
    }

    fun matchWidth() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    /** En-tête d'un écran secondaire : flèche de retour et titre, sur une seule ligne. */
    fun header(activity: Activity, title: CharSequence): View {
        val back = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_retour)
            background = ripple(activity, GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFFFFFFFF.toInt()) })
            contentDescription = activity.getString(KitR.string.kit_retour)
            setOnClickListener { activity.finish() }
        }
        val text = TextView(activity).apply {
            this.text = title
            textSize = 22f
            setTextColor(color(activity, KitR.color.kit_texte))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            isAccessibilityHeading = true
            setPadding(activity.dpi(8f), 0, 0, 0)
        }
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = activity.dpi(64f)
            setPadding(activity.dpi(4f), 0, activity.dpi(16f), 0)
            addView(back, LinearLayout.LayoutParams(activity.dpi(48f), activity.dpi(48f)))
            addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    /** Petit titre gris au-dessus d'une carte. */
    fun section(context: Context, title: String): TextView = TextView(context).apply {
        text = title
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(color(context, KitR.color.kit_texte_secondaire))
        isAccessibilityHeading = true
        setPadding(context.dpi(10f), context.dpi(20f), 0, context.dpi(8f))
    }

    /** Phrase d'explication en gris (sous un réglage ou une carte). */
    fun help(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        textSize = 13f
        setTextColor(color(context, KitR.color.kit_texte_secondaire))
        setPadding(0, context.dpi(4f), 0, context.dpi(8f))
    }

    /**
     * Carte grise aux coins arrondis. Les éléments ajoutés avec [Card.add] sont séparés par un trait fin.
     */
    class Card(val context: Context) {
        val view = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(context, color(context, KitR.color.kit_carte), 16f)
            setPadding(context.dpi(16f), context.dpi(4f), context.dpi(16f), context.dpi(4f))
            clipToOutline = true
        }
        private var count = 0

        fun add(child: View, separator: Boolean = true): Card {
            if (count > 0 && separator) {
                view.addView(View(context).apply { setBackgroundColor(color(context, KitR.color.kit_separateur)) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dpi(1f).coerceAtLeast(1)))
            }
            view.addView(child, matchWidth())
            count++
            return this
        }
    }

    private fun titleView(context: Context, title: String, sub: String?): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply {
                text = title
                textSize = 16f
                setTextColor(color(context, KitR.color.kit_texte))
            })
            if (!sub.isNullOrEmpty()) {
                addView(TextView(context).apply {
                    text = sub
                    textSize = 13f
                    setTextColor(color(context, KitR.color.kit_texte_secondaire))
                    setPadding(0, context.dpi(2f), 0, 0)
                })
            }
        }

    /** Ligne qui ouvre quelque chose (chevron), ou qui affiche seulement une valeur. */
    class Row(val view: LinearLayout, private val valueView: TextView) {
        fun setValue(v: String?) {
            valueView.text = v
            valueView.visibility = if (v.isNullOrEmpty()) View.GONE else View.VISIBLE
        }
    }

    fun row(context: Context, title: String, sub: String? = null, value: String? = null, lead: View? = null, onClick: (() -> Unit)? = null): Row {
        val valueView = TextView(context).apply {
            textSize = 14f
            setTextColor(color(context, KitR.color.kit_texte_secondaire))
            setPadding(context.dpi(12f), 0, 0, 0)
            maxLines = 1
        }
        val v = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.dpi(56f)
            setPadding(0, context.dpi(10f), 0, context.dpi(10f))
            if (lead != null) addView(lead)
            addView(titleView(context, title, sub), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(valueView)
            if (onClick != null) {
                addView(ImageView(context).apply {
                    setImageResource(R.drawable.ic_chevron)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    setPadding(context.dpi(4f), 0, 0, 0)
                })
                isClickable = true
                isFocusable = true
                background = ripple(context, mask = GradientDrawable().apply { setColor(0xFFFFFFFF.toInt()) })
                setOnClickListener { onClick() }
            }
        }
        return Row(v, valueView).also { it.setValue(value) }
    }

    /** L'interrupteur seul, dessiné comme dans le kit : plein quand il est activé, en contour sinon. */
    @Suppress("UseSwitchCompatOrMaterialCode")
    fun switch(context: Context): Switch = Switch(context).apply {
        thumbTintList = null
        trackTintList = null
        trackDrawable = context.getDrawable(R.drawable.kit_interrupteur_piste)
        thumbDrawable = context.getDrawable(R.drawable.kit_interrupteur_pastille)
        switchMinWidth = context.dpi(52f)
        splitTrack = false
        showText = false
    }

    /** Interrupteur oui / non, avec une explication facultative. Toute la ligne se touche. */
    fun toggle(context: Context, title: String, sub: String?, value: Boolean, onSet: (Boolean) -> Unit): View {
        val sw = switch(context).apply {
            isChecked = value
            setOnCheckedChangeListener { _, checked -> onSet(checked) }
            contentDescription = title
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.dpi(56f)
            setPadding(0, context.dpi(10f), 0, context.dpi(10f))
            addView(titleView(context, title, sub), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = context.dpi(12f)
            })
            addView(sw)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setOnClickListener { sw.toggle() }
        }
    }

    /** Curseur : titre et valeur au-dessus, barre à la couleur d'accent. Enregistré au lâcher. */
    fun slider(context: Context, title: String, min: Int, max: Int, value: Int, format: (Int) -> String, onSet: (Int) -> Unit): View {
        val valueView = TextView(context).apply {
            text = format(value)
            textSize = 14f
            setTextColor(color(context, KitR.color.kit_texte_secondaire))
        }
        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(context).apply {
                text = title
                textSize = 16f
                setTextColor(color(context, KitR.color.kit_texte))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(valueView)
        }
        val bar = SeekBar(context).apply {
            this.min = min
            this.max = max
            progress = value
            progressTintList = ColorStateList.valueOf(accent(context))
            thumbTintList = ColorStateList.valueOf(accent(context))
            progressBackgroundTintList = ColorStateList.valueOf(color(context, KitR.color.kit_separateur))
            setPadding(context.dpi(10f), context.dpi(12f), context.dpi(10f), context.dpi(12f))
            contentDescription = title
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    valueView.text = format(progress)
                    stateDescription = format(progress)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) = Unit

                override fun onStopTrackingTouch(seekBar: SeekBar) = onSet(seekBar.progress)
            })
            stateDescription = format(value)
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, context.dpi(12f), 0, context.dpi(2f))
            addView(top)
            addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = -context.dpi(10f)
                marginEnd = -context.dpi(10f)
            })
        }
    }

    /** Sélecteur à cases (2 ou 3 choix) : options = (valeur, libellé). */
    fun segmented(context: Context, options: List<Pair<String, String>>, current: String, onSet: (String) -> Unit): View {
        val group = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(context, color(context, KitR.color.kit_fond), 12f, color(context, KitR.color.kit_separateur))
            val p = context.dpi(4f)
            setPadding(p, p, p, p)
        }
        val cells = ArrayList<TextView>()
        fun refresh(selected: String) {
            options.forEachIndexed { i, (value, _) ->
                val cell = cells[i]
                val on = value == selected
                cell.isSelected = on
                cell.setTextColor(if (on) onAccent(context) else color(context, KitR.color.kit_texte))
                cell.setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                cell.background = ripple(
                    context,
                    mask = rounded(context, 0xFFFFFFFF.toInt(), 9f),
                    content = if (on) rounded(context, accent(context), 9f) else null,
                )
            }
        }
        options.forEach { (value, label) ->
            val cell = TextView(context).apply {
                text = label
                textSize = 14f
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                minHeight = context.dpi(44f)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (!isSelected) {
                        refresh(value)
                        onSet(value)
                    }
                }
            }
            cells.add(cell)
            group.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        refresh(current)
        return group
    }

    /** Pastilles des couleurs d'accent : Système (icône palette) puis les 6 accents du kit. */
    fun accentSwatches(context: Context, accents: List<Triple<String, String, Int?>>, current: String, onSet: (String) -> Unit): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        for ((key, name, fill) in accents) {
            val selected = key == current
            val cell = android.widget.FrameLayout(context).apply {
                isClickable = true
                isFocusable = true
                contentDescription = name
                stateDescription = if (selected) "✓" else null
                isSelected = selected
                setOnClickListener { if (!selected) onSet(key) }
            }
            cell.addView(View(context).apply {
                if (selected) background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setStroke(context.dpi(2f), color(context, KitR.color.kit_texte))
                }
            }, android.widget.FrameLayout.LayoutParams(context.dpi(42f), context.dpi(42f), Gravity.CENTER))
            val dot: View = if (fill == null) {
                ImageView(context).apply {
                    setImageResource(R.drawable.ic_palette)
                    scaleType = ImageView.ScaleType.CENTER
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setStroke(context.dpi(1.5f).coerceAtLeast(1), color(context, KitR.color.kit_texte_attenue))
                    }
                }
            } else {
                View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(fill)
                    }
                }
            }
            cell.addView(dot, android.widget.FrameLayout.LayoutParams(context.dpi(32f), context.dpi(32f), Gravity.CENTER))
            row.addView(cell, LinearLayout.LayoutParams(0, context.dpi(48f), 1f))
        }
        return row
    }
}
