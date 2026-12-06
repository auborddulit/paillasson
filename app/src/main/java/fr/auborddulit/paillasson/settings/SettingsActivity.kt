package fr.auborddulit.paillasson.settings

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import fr.auborddulit.paillasson.core.dp
import fr.auborddulit.paillasson.core.dpi
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.icons.IconProvider
import fr.auborddulit.paillasson.system.LockService

/** Réglages, construits en code (peu d'options : pas besoin de layouts XML). */
class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var col: LinearLayout
    private lateinit var lockStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(this)
        setTheme(Themes.styleFor(prefs))
        super.onCreate(savedInstanceState)
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(20f), dpi(16f), dpi(20f), dpi(32f))
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(col)
        })

        heading("Réglages Paillasson")

        section("Écran d'accueil")
        slider("Colonnes", 3, 10, prefs.cols, "") { prefs.cols = it }
        slider("Lignes", 6, 20, prefs.rows, "") { prefs.rows = it }
        slider("Taille des icônes", 20, 100, prefs.iconScale, " %") { prefs.iconScale = it }
        toggle("Afficher le nom des apps", prefs.homeLabels) { prefs.homeLabels = it }
        slider("Taille du texte", 8, 18, prefs.homeLabelSize, " sp") { prefs.homeLabelSize = it }
        toggle("Widgets pleine largeur (sans marge)", prefs.fullWidthWidgets) { prefs.fullWidthWidgets = it }
        toggle("Verrouiller l'accueil (rien ne bouge)", prefs.homeLocked) { prefs.homeLocked = it }
        toggle("Poser les nouvelles apps sur l'accueil", prefs.autoAddApps) { prefs.autoAddApps = it }

        section("Tiroir d'applications")
        slider("Colonnes", 3, 10, prefs.drawerCols, "") { prefs.drawerCols = it }
        slider("Taille des icônes", 20, 100, prefs.drawerIconScale, " %") { prefs.drawerIconScale = it }
        slider("Hauteur des lignes", 60, 160, prefs.drawerRowHeight, " %") { prefs.drawerRowHeight = it }
        toggle("Afficher le nom des apps", prefs.drawerLabels) { prefs.drawerLabels = it }
        slider("Taille du texte", 8, 18, prefs.drawerLabelSize, " sp") { prefs.drawerLabelSize = it }
        button("Apps masquées…") { startActivity(Intent(this, HiddenAppsActivity::class.java)) }
        colorRow()
        slider("Opacité du fond", 0, 100, prefs.drawerBgOpacity, " %") { prefs.drawerBgOpacity = it }

        section("Apparence")
        choice("Thème des menus et des réglages", Themes.choices, prefs.theme) {
            prefs.theme = it
            recreate()
        }

        section("Icônes")
        val packs = listOf("" to "Icônes système") + IconProvider(this, prefs).installedPacks()
        choice("Pack d'icônes", packs, prefs.iconPack.orEmpty()) { prefs.iconPack = it }
        toggle("Apps absentes du pack : icône monochrome", prefs.monoFallback) { prefs.monoFallback = it }

        section("Gestes")
        text("Glisser vers le haut : tiroir · vers le bas : notifications · double-tap : verrouiller · appui long : menu.")
        lockStatus = text("")
        button("Autoriser le verrouillage par double-tap") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        section("Système")
        button("Choisir Paillasson comme écran d'accueil") {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }
        button("Changer le fond d'écran") {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Fond d'écran"))
        }

        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (e: Exception) {
            "?"
        }
        text("Version $version").alpha = 0.6f
    }

    override fun onResume() {
        super.onResume()
        lockStatus.text = if (LockService.isRunning) {
            "Verrouillage par double-tap : actif ✓"
        } else {
            "Verrouillage par double-tap : à autoriser (Accessibilité → « Paillasson — verrouillage »)"
        }
    }

    // ------------------------------------------------------------------ éléments

    private fun heading(t: String) {
        col.addView(TextView(this).apply {
            text = t
            textSize = 24f
            setPadding(0, 0, 0, dpi(8f))
        })
    }

    private fun section(t: String) {
        col.addView(TextView(this).apply {
            text = t
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            alpha = 0.8f
            setPadding(0, dpi(24f), 0, dpi(8f))
        })
    }

    private fun text(t: String): TextView {
        val v = TextView(this).apply {
            text = t
            textSize = 14f
            setPadding(0, dpi(4f), 0, dpi(4f))
        }
        col.addView(v)
        return v
    }

    private fun slider(label: String, min: Int, max: Int, value: Int, unit: String, onSet: (Int) -> Unit) {
        val title = text("$label : $value$unit")
        col.addView(SeekBar(this).apply {
            this.min = min
            this.max = max
            progress = value
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    title.text = "$label : $progress$unit"
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) = Unit

                override fun onStopTrackingTouch(seekBar: SeekBar) = onSet(seekBar.progress)
            })
        })
    }

    @Suppress("UseSwitchCompatOrMaterialCode")
    private fun toggle(label: String, value: Boolean, onSet: (Boolean) -> Unit) {
        col.addView(Switch(this).apply {
            text = label
            textSize = 14f
            isChecked = value
            setPadding(0, dpi(8f), 0, dpi(8f))
            setOnCheckedChangeListener { _, checked -> onSet(checked) }
        })
    }

    private fun button(label: String, onClick: () -> Unit) {
        col.addView(
            Button(this).apply {
                text = label
                isAllCaps = false
                setOnClickListener { onClick() }
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
    }

    /** Liste déroulante : options = (valeur enregistrée, libellé). */
    private fun choice(label: String, options: List<Pair<String, String>>, current: String, onSet: (String) -> Unit) {
        text(label)
        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, options.map { it.second })
        spinner.setSelection(options.indexOfFirst { it.first == current }.coerceAtLeast(0))
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val value = options[position].first
                if (value != current) onSet(value)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        col.addView(spinner)
    }

    /** « Couleur du fond » : pastille de la couleur actuelle, ouvre le choix de couleur. */
    private fun colorRow() {
        val swatch = View(this)
        val label = TextView(this).apply {
            textSize = 14f
            setPadding(dpi(12f), 0, 0, 0)
        }
        fun refresh() {
            val c = prefs.drawerBgColor
            swatch.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF000000.toInt() or c)
                setStroke(dpi(1f), 0x80808080.toInt())
            }
            label.text = "Couleur du fond : " + ColorPickerDialog.hex(c)
        }
        refresh()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dpi(8f), 0, dpi(8f))
            isClickable = true
            val attrs = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
            background = attrs.getDrawable(0)
            attrs.recycle()
            addView(swatch, LinearLayout.LayoutParams(dpi(28f), dpi(28f)))
            addView(label)
            setOnClickListener {
                ColorPickerDialog.show(this@SettingsActivity, prefs.drawerBgColor) { picked ->
                    prefs.drawerBgColor = picked
                    refresh()
                }
            }
        }
        row.minimumHeight = dp(48f).toInt()
        col.addView(row)
    }
}
