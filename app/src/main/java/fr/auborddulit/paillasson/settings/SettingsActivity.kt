package fr.auborddulit.paillasson.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.StringRes
import fr.auborddulit.paillasson.R
import fr.auborddulit.paillasson.backup.Backup
import fr.auborddulit.paillasson.backup.BackupIo
import fr.auborddulit.paillasson.core.dpi
import fr.auborddulit.paillasson.core.toast
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.data.UsageScores
import fr.auborddulit.paillasson.drawer.DrawerEffect
import fr.auborddulit.paillasson.icons.IconProvider
import fr.auborddulit.paillasson.kit.Kit
import fr.auborddulit.paillasson.system.LockService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import io.github.auborddulit.kit.base.R as KitR

/**
 * Réglages (maquettes docs/maquettes/pal-01 et pal-02), dans l'ordre du guide du kit graphisme :
 * les réglages propres à Paillasson, puis Apparence, Langue, Mes données, L'appli et la version.
 * Construits en code (peu d'options : pas besoin de layouts XML). Chaque changement s'applique tout de suite.
 */
class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var col: LinearLayout
    private var lockStatus: TextView? = null
    private var hiddenRow: Kit.Row? = null
    private var usageRow: Kit.Row? = null
    private var scroll: ScrollView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(this)
        Themes.apply(this, prefs)
        super.onCreate(savedInstanceState)
        build()
    }

    /** Construit tout l'écran (aussi après une restauration, pour afficher les nouvelles valeurs). */
    private fun build() {
        val position = scroll?.scrollY ?: 0
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(16f), 0, dpi(16f), dpi(24f))
        }
        scroll = ScrollView(this).apply {
            addView(col)
            post { scrollTo(0, position) }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(Kit.header(this@SettingsActivity, getString(KitR.string.kit_reglages)))
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        })

        // --- Écran d'accueil
        section(R.string.settings_section_home)
        card {
            add(slider(R.string.settings_columns, 3, 10, prefs.cols, ::plain) { prefs.cols = it })
            add(slider(R.string.settings_rows, 6, 20, prefs.rows, ::plain) { prefs.rows = it }, false)
            add(slider(R.string.settings_icon_size, 20, 100, prefs.iconScale, ::percent) { prefs.iconScale = it }, false)
            add(toggle(R.string.settings_show_labels, null, prefs.homeLabels) { prefs.homeLabels = it })
            add(slider(R.string.settings_text_size, 8, 18, prefs.homeLabelSize, ::sp) { prefs.homeLabelSize = it }, false)
            add(toggle(R.string.settings_full_width_widgets, R.string.settings_full_width_widgets_help, prefs.fullWidthWidgets) {
                prefs.fullWidthWidgets = it
            })
            add(toggle(R.string.settings_lock_home, R.string.settings_lock_home_help, prefs.homeLocked) { prefs.homeLocked = it }, false)
            add(toggle(R.string.settings_auto_add, null, prefs.autoAddApps) { prefs.autoAddApps = it }, false)
        }

        // --- Tiroir d'applications
        section(R.string.settings_section_drawer)
        card {
            add(slider(R.string.settings_columns, 3, 10, prefs.drawerCols, ::plain) { prefs.drawerCols = it })
            add(slider(R.string.settings_icon_size, 20, 100, prefs.drawerIconScale, ::percent) { prefs.drawerIconScale = it }, false)
            add(slider(R.string.settings_row_height, 60, 160, prefs.drawerRowHeight, ::percent) { prefs.drawerRowHeight = it }, false)
            add(toggle(R.string.settings_show_labels, null, prefs.drawerLabels) { prefs.drawerLabels = it })
            add(slider(R.string.settings_text_size, 8, 18, prefs.drawerLabelSize, ::sp) { prefs.drawerLabelSize = it }, false)
            hiddenRow = Kit.row(this@SettingsActivity, getString(R.string.settings_hidden_apps)) {
                startActivity(Intent(this@SettingsActivity, HiddenAppsActivity::class.java))
            }
            add(hiddenRow!!.view)
            add(effectRow())
            drawerBackground()
            drawerEmphasis()
        }

        // --- Icônes
        section(R.string.settings_section_icons)
        val installed = IconProvider(this@SettingsActivity, prefs).installedPacks()
        val packs = listOf("" to getString(R.string.settings_system_icons)) + installed
        val fallbacks = listOf("" to getString(R.string.settings_fallback_none)) + installed
        card {
            lateinit var packRow: Kit.Row
            lateinit var fallbackRow: Kit.Row
            // Pack d'icônes : 4 choix ou plus, donc une ligne qui ouvre une liste
            packRow = Kit.row(this@SettingsActivity, getString(R.string.settings_icon_pack)) {
                choose(R.string.settings_icon_pack, packs, prefs.iconPack.orEmpty()) {
                    prefs.iconPack = it
                    packRow.setValue(label(packs, it))
                }
            }
            packRow.setValue(label(packs, prefs.iconPack.orEmpty()))
            add(packRow.view)
            // Pack d'appoint : pour les apps absentes du premier pack (Trait d'Union à côté d'Arcticons)
            fallbackRow = Kit.row(
                this@SettingsActivity, getString(R.string.settings_icon_pack_fallback),
                sub = getString(R.string.settings_icon_pack_fallback_help),
            ) {
                choose(R.string.settings_icon_pack_fallback, fallbacks, prefs.iconPackFallback.orEmpty()) {
                    prefs.iconPackFallback = it
                    fallbackRow.setValue(label(fallbacks, it))
                }
            }
            fallbackRow.setValue(label(fallbacks, prefs.iconPackFallback.orEmpty()))
            add(fallbackRow.view)
            add(toggle(R.string.settings_mono_fallback, R.string.settings_mono_fallback_help, prefs.monoFallback) { prefs.monoFallback = it })
        }
        col.addView(Kit.help(this, getString(R.string.settings_icons_order_help)).apply { setPadding(dpi(10f), dpi(8f), dpi(10f), 0) })

        // --- Gestes
        section(R.string.settings_section_gestures)
        card {
            add(Kit.help(this@SettingsActivity, getString(R.string.settings_gestures_help)).apply {
                setPadding(0, dpi(12f), 0, dpi(4f))
            })
            lockStatus = Kit.help(this@SettingsActivity, "").apply { setPadding(0, 0, 0, dpi(12f)) }
            add(lockStatus!!, false)
            add(Kit.row(this@SettingsActivity, getString(R.string.settings_lock_allow)) {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }.view)
        }

        // --- Téléphone
        section(R.string.settings_section_system)
        card {
            add(Kit.row(this@SettingsActivity, getString(R.string.settings_set_default)) {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            }.view)
            add(Kit.row(this@SettingsActivity, getString(R.string.settings_change_wallpaper)) {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), getString(R.string.menu_wallpaper)))
            }.view)
        }

        // --- Apparence (kit graphisme)
        section(KitR.string.kit_section_apparence)
        card {
            add(title(KitR.string.kit_theme))
            add(Kit.segmented(this@SettingsActivity, Themes.choices.map { it.first to getString(it.second) }, prefs.theme) {
                prefs.theme = it
                // Android redessine les écrans si le mode clair ou sombre change
                Themes.applyNightMode(this@SettingsActivity, prefs)
            }, false)
            add(Kit.help(this@SettingsActivity, getString(R.string.settings_theme_help)), false)
            add(title(KitR.string.kit_accent).apply { setPadding(0, dpi(12f), 0, dpi(4f)) }, false)
            add(Kit.accentSwatches(
                this@SettingsActivity,
                Themes.accents.map { a -> Triple(a.key, getString(a.name), if (a.key == Prefs.ACCENT_SYSTEM) null else getColor(a.color)) },
                prefs.accent,
            ) {
                prefs.accent = it
                recreate()
            }, false)
            add(Kit.help(this@SettingsActivity, getString(KitR.string.kit_accent_aide_systeme)), false)
        }

        // --- Langue (Android 13+)
        if (Themes.languageChoiceAvailable) {
            section(KitR.string.kit_section_langue)
            card {
                add(Kit.segmented(
                    this@SettingsActivity,
                    listOf("" to getString(KitR.string.kit_langue_systeme), "fr" to getString(R.string.language_fr), "en" to getString(R.string.language_en)),
                    Themes.language(this@SettingsActivity),
                ) { Themes.setLanguage(this@SettingsActivity, it) })
                view.setPadding(dpi(16f), dpi(12f), dpi(16f), dpi(12f))
            }
        }

        // --- Mes données
        section(KitR.string.kit_section_mes_donnees)
        card {
            add(Kit.row(this@SettingsActivity, getString(R.string.settings_export), getString(R.string.settings_export_help)) {
                val day = SimpleDateFormat("yyyy-MM-dd", Locale.FRANCE).format(Date())
                @Suppress("DEPRECATION")
                startActivityForResult(
                    Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "paillasson-$day.json"),
                    REQ_EXPORT,
                )
            }.view)
            add(Kit.row(this@SettingsActivity, getString(R.string.settings_import), getString(R.string.settings_import_help)) {
                @Suppress("DEPRECATION")
                startActivityForResult(
                    Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*")
                        .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream")),
                    REQ_IMPORT,
                )
            }.view)
        }
        col.addView(Kit.help(this, getString(R.string.settings_backup_help)).apply { setPadding(dpi(10f), dpi(8f), dpi(10f), 0) })

        // --- L'appli
        section(KitR.string.kit_section_l_appli)
        card {
            add(Kit.row(this@SettingsActivity, getString(KitR.string.kit_a_propos)) {
                startActivity(Intent(this@SettingsActivity, AProposActivity::class.java))
            }.view)
        }

        col.addView(TextView(this).apply {
            text = getString(R.string.settings_footer, AProposActivity.version(this@SettingsActivity))
            textSize = 12f
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(getColor(KitR.color.kit_texte_secondaire))
            setPadding(0, dpi(20f), 0, 0)
        }, Kit.matchWidth())

        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        lockStatus?.text = getString(if (LockService.isRunning) R.string.settings_lock_on else R.string.settings_lock_off)
        hiddenRow?.setValue(prefs.hiddenApps().size.takeIf { it > 0 }?.toString())
        usageRow?.setValue(getString(if (UsageScores(this).hasAccess()) R.string.settings_usage_on else R.string.settings_usage_off))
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
                        // Le thème ou l'accent de la sauvegarde peuvent différer : écran refait si besoin
                        Themes.applyNightMode(this, prefs)
                        build()
                        toast(
                            if (widgets > 0) {
                                resources.getQuantityString(R.plurals.backup_imported_widgets, widgets, widgets)
                            } else {
                                getString(R.string.backup_imported)
                            },
                        )
                    }
                    .setNegativeButton(R.string.action_cancel, null)
                    .show()
            }
        }
    }

    // ------------------------------------------------------------------ éléments

    /** Nom affiché d'un pack (package → nom), ou rien s'il n'est plus installé. */
    private fun label(choices: List<Pair<String, String>>, pkg: String): String? = choices.firstOrNull { it.first == pkg }?.second

    /** Liste à choix unique (4 choix ou plus). Le choix s'applique tout de suite. */
    private fun choose(@StringRes title: Int, choices: List<Pair<String, String>>, current: String, onChoose: (String) -> Unit) {
        val checked = choices.indexOfFirst { it.first == current }.coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle(title)
            .setSingleChoiceItems(choices.map { it.second }.toTypedArray(), checked) { d, which ->
                onChoose(choices[which].first)
                d.dismiss()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun section(@StringRes title: Int) {
        col.addView(Kit.section(this, getString(title)))
    }

    private fun card(block: Kit.Card.() -> Unit) {
        val c = Kit.Card(this)
        c.block()
        col.addView(c.view, Kit.matchWidth())
    }

    private fun title(@StringRes res: Int): TextView = TextView(this).apply {
        text = getString(res)
        textSize = 16f
        setTextColor(getColor(KitR.color.kit_texte))
        setPadding(0, dpi(12f), 0, dpi(8f))
    }

    // Valeurs des curseurs, au format de la langue (« 62 % » en français, « 62% » en anglais).
    private fun plain(v: Int) = v.toString()
    private fun percent(v: Int) = getString(R.string.unit_percent, v)
    private fun sp(v: Int) = getString(R.string.unit_sp, v)

    private fun slider(@StringRes label: Int, min: Int, max: Int, value: Int, format: (Int) -> String, onSet: (Int) -> Unit) =
        Kit.slider(this, getString(label), min, max, value, format, onSet)

    private fun toggle(@StringRes label: Int, @StringRes help: Int?, value: Boolean, onSet: (Boolean) -> Unit) =
        Kit.toggle(this, getString(label), help?.let { getString(it) }, value, onSet)

    /**
     * « Fond » du tiroir : Fond d'écran · Flouté · Couleur, puis les réglages utiles au choix
     * (intensité du flou ; couleur et opacité, qui servent de voile sur le flou).
     */
    private fun Kit.Card.drawerBackground() {
        val help = Kit.help(this@SettingsActivity, "")
        val blur = slider(R.string.settings_blur, 10, 100, prefs.drawerBlur, ::percent) { prefs.drawerBlur = it }
        val blurSeparator = separator()
        val options = LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(separator())
            addView(blur, Kit.matchWidth())
            addView(blurSeparator)
            addView(colorRow(), Kit.matchWidth())
            addView(slider(R.string.settings_bg_opacity, 0, 100, prefs.drawerBgOpacity, ::percent) { prefs.drawerBgOpacity = it }, Kit.matchWidth())
        }
        fun show(mode: String) {
            options.visibility = if (mode == Prefs.DRAWER_BG_WALLPAPER) View.GONE else View.VISIBLE
            val blurred = mode == Prefs.DRAWER_BG_BLUR
            blur.visibility = if (blurred) View.VISIBLE else View.GONE
            blurSeparator.visibility = blur.visibility
            help.text = when (mode) {
                Prefs.DRAWER_BG_WALLPAPER -> getString(R.string.settings_drawer_bg_wallpaper_help)
                Prefs.DRAWER_BG_BLUR -> {
                    val wm = getSystemService(WindowManager::class.java)
                    val text = getString(R.string.settings_drawer_bg_blur_help)
                    if (wm.isCrossWindowBlurEnabled) text else text + " " + getString(R.string.settings_drawer_bg_blur_off)
                }
                else -> getString(R.string.settings_drawer_bg_color_help)
            }
        }
        add(title(R.string.settings_drawer_bg))
        add(Kit.segmented(
            this@SettingsActivity,
            listOf(
                Prefs.DRAWER_BG_WALLPAPER to getString(R.string.settings_drawer_bg_wallpaper),
                Prefs.DRAWER_BG_BLUR to getString(R.string.settings_drawer_bg_blur),
                Prefs.DRAWER_BG_COLOR to getString(R.string.settings_drawer_bg_color),
            ),
            prefs.drawerBgMode,
        ) {
            prefs.drawerBgMode = it
            show(it)
        }, false)
        add(help, false)
        add(options, false)
        show(prefs.drawerBgMode)
    }

    /** « Effet d'ouverture » du tiroir : 5 choix, donc une ligne qui ouvre une liste. */
    private fun effectRow(): View {
        val choices = listOf(
            DrawerEffect.SLIDE to R.string.drawer_effect_slide,
            DrawerEffect.GLITCH to R.string.drawer_effect_glitch,
            DrawerEffect.CRT to R.string.drawer_effect_crt,
            DrawerEffect.HYPER to R.string.drawer_effect_hyper,
            DrawerEffect.SCAN to R.string.drawer_effect_scan,
        ).map { (e, name) -> e.key to getString(name) }
        lateinit var row: Kit.Row
        row = Kit.row(this, getString(R.string.settings_drawer_effect)) {
            choose(R.string.settings_drawer_effect, choices, DrawerEffect.of(prefs.drawerEffect).key) {
                prefs.drawerEffect = it
                row.setValue(label(choices, it))
            }
        }
        row.setValue(label(choices, DrawerEffect.of(prefs.drawerEffect).key))
        return row.view
    }

    /**
     * « Mettre en avant les apps les plus ouvertes » : les apps peu ouvertes deviennent transparentes.
     * Demande l'accès aux données d'utilisation d'Android ; la transparence se règle.
     */
    private fun Kit.Card.drawerEmphasis() {
        val access = Kit.row(this@SettingsActivity, getString(R.string.settings_usage_access), getString(R.string.settings_usage_access_help)) {
            openUsageAccess()
        }
        usageRow = access
        val options = LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(separator())
            addView(access.view, Kit.matchWidth())
            addView(separator())
            addView(slider(R.string.settings_emphasis_fade, 10, 90, prefs.drawerEmphasisFade, ::percent) { prefs.drawerEmphasisFade = it }, Kit.matchWidth())
            visibility = if (prefs.drawerEmphasis) View.VISIBLE else View.GONE
        }
        add(toggle(R.string.settings_emphasis, R.string.settings_emphasis_help, prefs.drawerEmphasis) { on ->
            prefs.drawerEmphasis = on
            options.visibility = if (on) View.VISIBLE else View.GONE
            if (on && !UsageScores(this@SettingsActivity).hasAccess()) openUsageAccess()
        })
        add(options, false)
    }

    /** Page d'Android « Accès aux données d'utilisation », sur Paillasson si possible. */
    private fun openUsageAccess() {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        try {
            startActivity(Intent(intent).setData(Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            try {
                startActivity(intent)
            } catch (e: Exception) {
                toast(getString(R.string.settings_usage_unavailable))
            }
        }
    }

    /** Trait fin entre deux lignes, comme ceux de [Kit.Card]. */
    private fun separator() = View(this).apply {
        setBackgroundColor(getColor(KitR.color.kit_separateur))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpi(1f).coerceAtLeast(1))
    }

    /** « Couleur du fond » du tiroir : pastille de la couleur actuelle, ouvre le choix de couleur. */
    private fun colorRow(): View {
        val swatch = View(this)
        val lead = android.widget.FrameLayout(this).apply {
            addView(swatch, android.widget.FrameLayout.LayoutParams(dpi(28f), dpi(28f), Gravity.CENTER_VERTICAL))
            setPadding(0, 0, dpi(12f), 0)
        }
        lateinit var row: Kit.Row
        fun refresh() {
            val c = prefs.drawerBgColor
            swatch.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF000000.toInt() or c)
                setStroke(dpi(1f), getColor(KitR.color.kit_texte_attenue))
            }
            row.setValue(ColorPickerDialog.hex(c))
        }
        row = Kit.row(this, getString(R.string.settings_bg_color), lead = lead) {
            ColorPickerDialog.show(this, prefs.drawerBgColor) { picked ->
                prefs.drawerBgColor = picked
                refresh()
            }
        }
        refresh()
        return row.view
    }

    private companion object {
        const val REQ_EXPORT = 301
        const val REQ_IMPORT = 302
    }
}
