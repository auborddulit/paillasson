package fr.auborddulit.paillasson.settings

import fr.auborddulit.paillasson.R
import android.app.AlertDialog
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import fr.auborddulit.paillasson.core.dpi

/** Choix d'une couleur (sans transparence) : palette + code hexadécimal. */
object ColorPickerDialog {

    /** Palette : le noir de ton Neo en premier, puis des teintes sombres et quelques vives. */
    private val palette = intArrayOf(
        0x040404, 0x000000, 0x121212, 0x212121, 0x37474F, 0x263238,
        0x1B5E20, 0x004D40, 0x0D47A1, 0x311B92, 0x4A148C, 0x880E4F,
        0x3E2723, 0xB71C1C, 0xE65100, 0xFFB300, 0x9E9E9E, 0xFFFFFF,
    )

    fun hex(rgb: Int): String = "#" + (rgb and 0xFFFFFF).toString(16).uppercase().padStart(6, '0')

    /** "#1b5e20", "1B5E20" ou "#fff" → couleur RVB, sinon null. */
    fun parse(text: String): Int? {
        var t = text.trim().removePrefix("#")
        if (t.length == 3) t = t.map { "$it$it" }.joinToString("")
        if (t.length != 6 || !t.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        return t.toInt(16)
    }

    fun show(context: Context, current: Int, onPicked: (Int) -> Unit) {
        var selected = current and 0xFFFFFF
        val preview = View(context)
        val field = EditText(context).apply {
            setText(hex(selected))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            filters = arrayOf(InputFilter.LengthFilter(7))
            isSingleLine = true
        }

        fun showPreview() {
            preview.background = GradientDrawable().apply {
                cornerRadius = context.dpi(8f).toFloat()
                setColor(0xFF000000.toInt() or selected)
                setStroke(context.dpi(1f), 0x80808080.toInt())
            }
        }
        showPreview()

        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                parse(s?.toString().orEmpty())?.let {
                    selected = it
                    showPreview()
                }
            }
        })

        val size = context.dpi(40f)
        val margin = context.dpi(4f)
        val grid = GridLayout(context).apply { columnCount = 6 }
        for (c in palette) {
            grid.addView(
                View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(0xFF000000.toInt() or c)
                        setStroke(context.dpi(1f), 0x80808080.toInt())
                    }
                    contentDescription = hex(c)
                    setOnClickListener {
                        selected = c
                        field.setText(hex(c))
                        showPreview()
                    }
                },
                GridLayout.LayoutParams().apply {
                    width = size
                    height = size
                    setMargins(margin, margin, margin, margin)
                },
            )
        }

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = context.dpi(20f)
            setPadding(pad, context.dpi(12f), pad, 0)
            addView(grid)
            addView(field, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = context.dpi(12f)
            })
            addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, context.dpi(36f)).apply {
                topMargin = context.dpi(8f)
            })
        }

        AlertDialog.Builder(context)
            .setTitle(R.string.color_title)
            .setView(content)
            .setPositiveButton(R.string.action_ok) { _, _ -> onPicked(selected) }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }
}
