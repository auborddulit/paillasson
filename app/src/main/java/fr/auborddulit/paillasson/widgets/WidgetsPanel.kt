package fr.auborddulit.paillasson.widgets

import fr.auborddulit.paillasson.R
import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Insets
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.UserManager
import android.text.SpannableStringBuilder
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import fr.auborddulit.paillasson.core.dpi
import kotlin.math.roundToInt

/**
 * Liste des widgets installés, en panneau au-dessus de l'accueil (et non dans un écran
 * séparé) : un appui long permet ainsi de glisser le widget directement à sa place.
 * Toucher : première place libre. [context] porte le thème choisi (réglage « Thème »).
 */
@SuppressLint("ViewConstructor")
class WidgetsPanel(context: Context, private val actions: Actions) : FrameLayout(context) {

    interface Actions {
        fun onPick(info: AppWidgetProviderInfo)

        /** Appui long : glisser vers l'accueil. false = impossible (accueil verrouillé). */
        fun startDrag(info: AppWidgetProviderInfo, view: ImageView, preview: Drawable?): Boolean
    }

    private class Entry(val info: AppWidgetProviderInfo, val app: String, val label: String)

    private val list = RecyclerView(context)
    private val adapter = PanelAdapter()
    private val column = LinearLayout(context)

    var isOpen = false
        private set

    init {
        val attrs = context.obtainStyledAttributes(intArrayOf(android.R.attr.colorBackground))
        setBackgroundColor(attrs.getColor(0, 0xFF121212.toInt()))
        attrs.recycle()
        isClickable = true
        visibility = INVISIBLE

        column.orientation = LinearLayout.VERTICAL
        column.addView(TextView(context).apply {
            text = context.getString(R.string.menu_add_widget)
            textSize = 22f
            setPadding(context.dpi(20f), context.dpi(8f), context.dpi(20f), context.dpi(2f))
        })
        column.addView(TextView(context).apply {
            text = context.getString(R.string.widgets_help)
            textSize = 13f
            alpha = 0.7f
            setPadding(context.dpi(20f), 0, context.dpi(20f), context.dpi(8f))
        })
        list.layoutManager = LinearLayoutManager(context)
        list.adapter = adapter
        list.clipToPadding = false
        column.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun setInsets(i: Insets) {
        column.setPadding(i.left, i.top + context.dpi(8f), i.right, 0)
        list.setPadding(0, 0, 0, i.bottom + context.dpi(8f))
    }

    /** Ouvre le panneau, avec la liste à jour (widgets installés depuis la dernière fois). */
    fun open() {
        if (isOpen) return
        isOpen = true
        adapter.submit(loadEntries())
        list.scrollToPosition(0)
        animate().cancel()
        alpha = 0f
        visibility = VISIBLE
        animate().alpha(1f).setDuration(150).start()
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        animate().cancel()
        animate().alpha(0f).setDuration(150).withEndAction { if (!isOpen) visibility = INVISIBLE }.start()
    }

    private fun loadEntries(): List<Entry> {
        val awm = AppWidgetManager.getInstance(context)
        val pm = context.packageManager
        val appLabels = HashMap<String, String>()
        fun appLabel(pkg: String) = appLabels.getOrPut(pkg) {
            try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
                pkg
            }
        }
        return context.getSystemService(UserManager::class.java).userProfiles
            .flatMap { awm.getInstalledProvidersForProfile(it) }
            .map { Entry(it, appLabel(it.provider.packageName), it.loadLabel(pm)) }
            .sortedWith(compareBy<Entry>({ it.app.lowercase() }, { it.label.lowercase() }))
    }

    private class Holder(val row: LinearLayout, val preview: ImageView, val text: TextView) :
        RecyclerView.ViewHolder(row)

    private inner class PanelAdapter : RecyclerView.Adapter<Holder>() {
        private var items: List<Entry> = emptyList()

        @SuppressLint("NotifyDataSetChanged")
        fun submit(entries: List<Entry>) {
            items = entries
            notifyDataSetChanged()
        }

        override fun getItemCount() = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val ctx = parent.context
            val preview = ImageView(ctx).apply {
                adjustViewBounds = true
                maxWidth = ctx.dpi(120f)
                maxHeight = ctx.dpi(96f)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            val text = TextView(ctx).apply {
                textSize = 15f
                setPadding(ctx.dpi(16f), 0, 0, 0)
            }
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(ctx.dpi(20f), ctx.dpi(12f), ctx.dpi(20f), ctx.dpi(12f))
                minimumHeight = ctx.dpi(72f)
                isClickable = true
                isLongClickable = true
                val attrs = ctx.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
                background = attrs.getDrawable(0)
                attrs.recycle()
                addView(preview, LinearLayout.LayoutParams(ctx.dpi(120f), ViewGroup.LayoutParams.WRAP_CONTENT))
                addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            return Holder(row, preview, text)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val e = items[position]
            val density = context.resources.displayMetrics.density
            val wDp = (e.info.minWidth / density).roundToInt()
            val hDp = (e.info.minHeight / density).roundToInt()
            holder.preview.setImageDrawable(
                e.info.loadPreviewImage(context, 0) ?: e.info.loadIcon(context, 0),
            )
            holder.text.text = SpannableStringBuilder().apply {
                append(e.app, StyleSpan(Typeface.BOLD), 0)
                append("\n").append(e.label)
                append("\n$wDp × $hDp dp")
            }
            holder.row.setOnClickListener { actions.onPick(e.info) }
            holder.row.setOnLongClickListener {
                actions.startDrag(e.info, holder.preview, holder.preview.drawable)
                true
            }
        }
    }
}
