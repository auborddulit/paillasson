package fr.auborddulit.paillasson.settings

import fr.auborddulit.paillasson.R
import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import fr.auborddulit.paillasson.core.dpi
import fr.auborddulit.paillasson.data.AppEntry
import fr.auborddulit.paillasson.data.AppRepository
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.icons.IconProvider

/** Apps masquées : toutes les apps, avec un interrupteur « masquée ». Les masquées d'abord. */
class HiddenAppsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var icons: IconProvider

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(this)
        setTheme(Themes.styleFor(prefs))
        super.onCreate(savedInstanceState)
        icons = IconProvider(this, prefs).apply { reload() }

        val hidden = prefs.hiddenApps()
        val apps = AppRepository(this).loadAll(prefs.labels()).sortedBy { if (it.key in hidden) 0 else 1 }

        val title = TextView(this).apply {
            text = getString(R.string.label_hidden_apps)
            textSize = 22f
            setPadding(dpi(20f), dpi(16f), dpi(20f), dpi(4f))
        }
        val hint = TextView(this).apply {
            text = getString(R.string.hidden_help)
            textSize = 13f
            alpha = 0.7f
            setPadding(dpi(20f), 0, dpi(20f), dpi(8f))
        }
        val list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@HiddenAppsActivity)
            adapter = Adapter(apps)
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(title)
            addView(hint)
            addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        })
    }

    @Suppress("UseSwitchCompatOrMaterialCode")
    private class Holder(val row: LinearLayout, val icon: ImageView, val label: TextView, val toggle: Switch) :
        RecyclerView.ViewHolder(row)

    private inner class Adapter(private val apps: List<AppEntry>) : RecyclerView.Adapter<Holder>() {
        override fun getItemCount() = apps.size

        @Suppress("UseSwitchCompatOrMaterialCode")
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val ctx = parent.context
            // Pastille sombre : les icônes d'Arcticons sont blanches, même en thème clair.
            val icon = ImageView(ctx).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0xFF1A1A1A.toInt())
                }
                val pad = dpi(6f)
                setPadding(pad, pad, pad, pad)
            }
            val label = TextView(ctx).apply {
                textSize = 16f
                setPadding(dpi(16f), 0, dpi(8f), 0)
            }
            val toggle = Switch(ctx)
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpi(20f), dpi(8f), dpi(20f), dpi(8f))
                minimumHeight = dpi(56f)
                addView(icon, LinearLayout.LayoutParams(dpi(40f), dpi(40f)))
                addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(toggle)
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            return Holder(row, icon, label, toggle)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val app = apps[position]
            holder.icon.setImageDrawable(icons.icon(app))
            holder.label.text = app.label
            holder.toggle.setOnCheckedChangeListener(null)
            holder.toggle.isChecked = app.key in prefs.hiddenApps()
            holder.toggle.contentDescription = getString(R.string.hidden_toggle_description, app.label)
            holder.toggle.setOnCheckedChangeListener { _, checked -> prefs.setHidden(app.key, checked) }
            holder.row.setOnClickListener { holder.toggle.toggle() }
        }
    }
}
