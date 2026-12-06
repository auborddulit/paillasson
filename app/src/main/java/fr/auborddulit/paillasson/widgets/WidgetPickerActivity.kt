package fr.auborddulit.paillasson.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.UserManager
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import fr.auborddulit.paillasson.core.dpi
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.settings.Themes
import kotlin.math.roundToInt

/** Liste des widgets installés, triés par app. Renvoie le widget choisi à l'accueil. */
class WidgetPickerActivity : Activity() {

    private class Entry(val info: AppWidgetProviderInfo, val app: String, val label: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(Themes.styleFor(Prefs(this)))
        super.onCreate(savedInstanceState)
        val awm = AppWidgetManager.getInstance(this)
        val pm = packageManager
        val appLabels = HashMap<String, String>()
        fun appLabel(pkg: String) = appLabels.getOrPut(pkg) {
            try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
                pkg
            }
        }
        val entries = getSystemService(UserManager::class.java).userProfiles
            .flatMap { awm.getInstalledProvidersForProfile(it) }
            .map { Entry(it, appLabel(it.provider.packageName), it.loadLabel(pm)) }
            .sortedWith(compareBy<Entry>({ it.app.lowercase() }, { it.label.lowercase() }))

        val list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@WidgetPickerActivity)
            adapter = PickerAdapter(entries)
            fitsSystemWindows = true
            clipToPadding = false
        }
        setContentView(list)
        title = "Ajouter un widget"
    }

    private class Holder(
        val row: LinearLayout,
        val preview: ImageView,
        val text: TextView,
    ) : RecyclerView.ViewHolder(row)

    private inner class PickerAdapter(private val items: List<Entry>) : RecyclerView.Adapter<Holder>() {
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
                setPadding(ctx.dpi(16f), ctx.dpi(12f), ctx.dpi(16f), ctx.dpi(12f))
                minimumHeight = ctx.dpi(72f)
                isClickable = true
                isFocusable = true
                val attrs = ctx.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
                background = attrs.getDrawable(0)
                attrs.recycle()
                addView(preview, LinearLayout.LayoutParams(ctx.dpi(120f), ViewGroup.LayoutParams.WRAP_CONTENT))
                addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            row.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            return Holder(row, preview, text)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val e = items[position]
            val density = resources.displayMetrics.density
            val wDp = (e.info.minWidth / density).roundToInt()
            val hDp = (e.info.minHeight / density).roundToInt()
            holder.preview.setImageDrawable(
                e.info.loadPreviewImage(this@WidgetPickerActivity, 0) ?: e.info.loadIcon(this@WidgetPickerActivity, 0),
            )
            holder.text.text = android.text.SpannableStringBuilder().apply {
                append(e.app, android.text.style.StyleSpan(Typeface.BOLD), 0)
                append("\n").append(e.label)
                append("\n$wDp × $hDp dp")
            }
            holder.row.setOnClickListener {
                setResult(RESULT_OK, Intent().putExtra(WidgetController.EXTRA_INFO, e.info))
                finish()
            }
        }
    }
}
