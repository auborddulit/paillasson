package fr.auborddulit.paillasson.settings

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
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
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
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

        section("Tiroir d'applications")
        slider("Colonnes", 3, 10, prefs.drawerCols, "") { prefs.drawerCols = it }
        slider("Taille des icônes", 20, 100, prefs.drawerIconScale, " %") { prefs.drawerIconScale = it }
        toggle("Afficher le nom des apps", prefs.drawerLabels) { prefs.drawerLabels = it }
        slider("Assombrir le fond", 0, 90, prefs.drawerDim, " %") { prefs.drawerDim = it }

        section("Icônes")
        iconPackChooser()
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

    private fun iconPackChooser() {
        val packs = listOf("" to "Icônes système") + IconProvider(this, prefs).installedPacks()
        text("Pack d'icônes")
        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, packs.map { it.second })
        spinner.setSelection(packs.indexOfFirst { it.first == prefs.iconPack.orEmpty() }.coerceAtLeast(0))
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val pkg = packs[position].first
                if (pkg != prefs.iconPack.orEmpty()) prefs.iconPack = pkg
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        col.addView(spinner)
    }
}
