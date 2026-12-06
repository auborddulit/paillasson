package fr.auborddulit.paillasson.settings

import android.app.Activity
import android.app.AlertDialog
import androidx.annotation.StringRes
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
import fr.auborddulit.paillasson.R
import fr.auborddulit.paillasson.backup.Backup
import fr.auborddulit.paillasson.backup.BackupIo
import fr.auborddulit.paillasson.core.dpi
import fr.auborddulit.paillasson.core.toast
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.icons.IconProvider
import fr.auborddulit.paillasson.system.LockService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

        heading(getString(R.string.settings_title))

        section(getString(R.string.settings_section_home))
        slider(R.string.settings_columns, 3, 10, prefs.cols, ::plain) { prefs.cols = it }
        slider(R.string.settings_rows, 6, 20, prefs.rows, ::plain) { prefs.rows = it }
        slider(R.string.settings_icon_size, 20, 100, prefs.iconScale, ::percent) { prefs.iconScale = it }
        toggle(R.string.settings_show_labels, prefs.homeLabels) { prefs.homeLabels = it }
        slider(R.string.settings_text_size, 8, 18, prefs.homeLabelSize, ::sp) { prefs.homeLabelSize = it }
        toggle(R.string.settings_full_width_widgets, prefs.fullWidthWidgets) { prefs.fullWidthWidgets = it }
        toggle(R.string.settings_lock_home, prefs.homeLocked) { prefs.homeLocked = it }
        toggle(R.string.settings_auto_add, prefs.autoAddApps) { prefs.autoAddApps = it }

        section(getString(R.string.settings_section_drawer))
        slider(R.string.settings_columns, 3, 10, prefs.drawerCols, ::plain) { prefs.drawerCols = it }
        slider(R.string.settings_icon_size, 20, 100, prefs.drawerIconScale, ::percent) { prefs.drawerIconScale = it }
        slider(R.string.settings_row_height, 60, 160, prefs.drawerRowHeight, ::percent) { prefs.drawerRowHeight = it }
        toggle(R.string.settings_show_labels, prefs.drawerLabels) { prefs.drawerLabels = it }
        slider(R.string.settings_text_size, 8, 18, prefs.drawerLabelSize, ::sp) { prefs.drawerLabelSize = it }
        button(getString(R.string.settings_hidden_apps)) { startActivity(Intent(this, HiddenAppsActivity::class.java)) }
        colorRow()
        slider(R.string.settings_bg_opacity, 0, 100, prefs.drawerBgOpacity, ::percent) { prefs.drawerBgOpacity = it }

        section(getString(R.string.settings_section_appearance))
        choice(getString(R.string.settings_theme), Themes.choices.map { it.first to getString(it.second) }, prefs.theme) {
            prefs.theme = it
            recreate()
        }

        section(getString(R.string.settings_section_icons))
        val packs = listOf("" to getString(R.string.settings_system_icons)) + IconProvider(this, prefs).installedPacks()
        choice(getString(R.string.settings_icon_pack), packs, prefs.iconPack.orEmpty()) { prefs.iconPack = it }
        toggle(R.string.settings_mono_fallback, prefs.monoFallback) { prefs.monoFallback = it }

        section(getString(R.string.settings_section_gestures))
        text(getString(R.string.settings_gestures_help))
        lockStatus = text("")
        button(getString(R.string.settings_lock_allow)) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        section(getString(R.string.settings_section_backup))
        text(getString(R.string.settings_backup_help)).alpha = 0.8f
        button(getString(R.string.settings_export)) {
            val day = SimpleDateFormat("yyyy-MM-dd", Locale.FRANCE).format(Date())
            startActivityForResult(
                Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, "paillasson-$day.json"),
                REQ_EXPORT,
            )
        }
        button(getString(R.string.settings_import)) {
            startActivityForResult(
                Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream")),
                REQ_IMPORT,
            )
        }

        section(getString(R.string.settings_section_system))
        button(getString(R.string.settings_set_default)) {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }
        button(getString(R.string.settings_change_wallpaper)) {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), getString(R.string.menu_wallpaper)))
        }

        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (e: Exception) {
            "?"
        }
        text(getString(R.string.settings_version, version)).alpha = 0.6f
    }

    override fun onResume() {
        super.onResume()
        lockStatus.text = getString(if (LockService.isRunning) R.string.settings_lock_on else R.string.settings_lock_off)
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        val io = BackupIo(this)
        when (requestCode) {
            REQ_EXPORT -> try {
                io.export(uri)
                toast(getString(R.string.backup_exported))
            } catch (e: Exception) {
                toast(getString(R.string.backup_export_failed, e.message.orEmpty()))
            }
            REQ_IMPORT -> {
                val content = try {
                    io.read(uri)
                } catch (e: Backup.BackupException) {
                    toast(
                        getString(
                            when (e.reason) {
                                Backup.BackupException.Reason.NOT_A_BACKUP -> R.string.backup_not_paillasson
                                Backup.BackupException.Reason.TOO_NEW -> R.string.backup_too_new
                            },
                        ),
                    )
                    return
                } catch (e: Exception) {
                    toast(getString(R.string.backup_unreadable))
                    return
                }
                val date = content.exported.replace('T', ' ').ifEmpty { getString(R.string.backup_unknown_date) }
                AlertDialog.Builder(this)
                    .setTitle(R.string.backup_import_title)
                    .setMessage(getString(R.string.backup_import_message, date))
                    .setPositiveButton(R.string.backup_replace) { _, _ ->
                        val widgets = io.apply(content)
                        toast(
                            if (widgets > 0) {
                                resources.getQuantityString(R.plurals.backup_imported_widgets, widgets, widgets)
                            } else {
                                getString(R.string.backup_imported)
                            },
                        )
                        recreate()
                    }
                    .setNegativeButton(R.string.action_cancel, null)
                    .show()
            }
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

    // Valeurs des curseurs, au format de la langue (« 62 % » en français, « 62% » en anglais).
    private fun plain(v: Int) = v.toString()
    private fun percent(v: Int) = getString(R.string.unit_percent, v)
    private fun sp(v: Int) = getString(R.string.unit_sp, v)

    private fun slider(@StringRes labelRes: Int, min: Int, max: Int, value: Int, format: (Int) -> String, onSet: (Int) -> Unit) {
        val label = getString(labelRes)
        val title = text(getString(R.string.settings_value, label, format(value)))
        col.addView(SeekBar(this).apply {
            this.min = min
            this.max = max
            progress = value
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    title.text = getString(R.string.settings_value, label, format(progress))
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) = Unit

                override fun onStopTrackingTouch(seekBar: SeekBar) = onSet(seekBar.progress)
            })
        })
    }

    @Suppress("UseSwitchCompatOrMaterialCode")
    private fun toggle(@StringRes label: Int, value: Boolean, onSet: (Boolean) -> Unit) {
        col.addView(Switch(this).apply {
            setText(label)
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
            label.text = getString(R.string.settings_bg_color, ColorPickerDialog.hex(c))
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

    private companion object {
        const val REQ_EXPORT = 301
        const val REQ_IMPORT = 302
    }
}
