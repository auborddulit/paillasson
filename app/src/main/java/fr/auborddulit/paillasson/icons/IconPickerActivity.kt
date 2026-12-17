package fr.auborddulit.paillasson.icons

import fr.auborddulit.paillasson.R
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import fr.auborddulit.paillasson.core.dpi
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.settings.Themes
import java.text.Normalizer

/**
 * Choix d'une icône du pack (Arcticons : ~10 000 dessins). La recherche est pré-remplie
 * avec le nom de l'app ; accents, espaces et tirets sont ignorés.
 */
class IconPickerActivity : Activity() {
    private lateinit var icons: IconProvider
    private lateinit var search: EditText
    private lateinit var count: TextView
    private val adapter = Adapter()

    /** (nom du dessin, nom normalisé pour la recherche) */
    private var all: List<Pair<String, String>> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        val prefs = Prefs(this)
        Themes.apply(this, prefs)
        super.onCreate(savedInstanceState)
        icons = IconProvider(this, prefs).apply { reload() }

        search = EditText(this).apply {
            hint = getString(R.string.icon_search_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = true
            setText(normalize(intent.getStringExtra(EXTRA_QUERY).orEmpty()))
        }
        count = TextView(this).apply {
            textSize = 12f
            alpha = 0.7f
            text = getString(R.string.icon_loading)
        }
        // Fond sombre fixe : les icônes d'Arcticons sont blanches, quel que soit le thème.
        val grid = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@IconPickerActivity, COLUMNS)
            adapter = this@IconPickerActivity.adapter
            setBackgroundColor(0xFF111111.toInt())
            clipToPadding = false
            val pad = dpi(8f)
            setPadding(pad, pad, pad, pad)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            val pad = dpi(16f)
            setPadding(0, 0, 0, 0)
            addView(fr.auborddulit.paillasson.kit.Kit.header(this@IconPickerActivity, getString(R.string.label_icon_picker)))
            addView(LinearLayout(this@IconPickerActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, 0, pad, 0)
                addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(count)
            addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    topMargin = dpi(8f)
                })
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(root)

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = filter()
        })

        // La liste du pack peut être longue à lire : en arrière-plan.
        Thread {
            val names = icons.drawableNames().map { it to normalize(it) }
            runOnUiThread {
                all = names
                filter()
            }
        }.start()
    }

    private fun filter() {
        val q = normalize(search.text.toString())
        val shown = if (q.isEmpty()) all else all.filter { it.second.contains(q) }
        adapter.submit(shown.map { it.first })
        count.text = when {
            all.isEmpty() -> getString(R.string.icon_none_in_pack)
            shown.isEmpty() -> getString(R.string.icon_none_for_query, q)
            else -> resources.getQuantityString(R.plurals.icon_count, shown.size, shown.size)
        }
    }

    private class Holder(val image: ImageView) : RecyclerView.ViewHolder(image)

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        private var items: List<String> = emptyList()

        @android.annotation.SuppressLint("NotifyDataSetChanged")
        fun submit(list: List<String>) {
            items = list
            notifyDataSetChanged()
        }

        override fun getItemCount() = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val size = parent.width.takeIf { it > 0 }?.let { (it - parent.paddingLeft - parent.paddingRight) / COLUMNS }
                ?: dpi(64f)
            val image = ImageView(parent.context).apply {
                val pad = dpi(12f)
                setPadding(pad, pad, pad, pad)
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, size)
                isClickable = true
                isFocusable = true
                val attrs = parent.context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
                foreground = attrs.getDrawable(0)
                attrs.recycle()
            }
            return Holder(image)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val name = items[position]
            holder.image.setImageDrawable(icons.packDrawable(name))
            holder.image.contentDescription = name
            holder.image.setOnClickListener {
                setResult(RESULT_OK, Intent().putExtra(EXTRA_DRAWABLE, name))
                finish()
            }
            holder.image.setOnLongClickListener {
                fr.auborddulit.paillasson.kit.Bandeau.show(this@IconPickerActivity, name)
                true
            }
        }
    }

    companion object {
        const val EXTRA_QUERY = "query"
        const val EXTRA_DRAWABLE = "drawable"
        private const val COLUMNS = 5

        /** "Météo-Ciel " → "meteociel" ; "emoji_beer_mug" → "emojibeermug". */
        fun normalize(s: String): String =
            Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .filter { it.isLetterOrDigit() }
    }
}
