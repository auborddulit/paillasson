package fr.auborddulit.paillasson.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Réglages. Les valeurs par défaut reprennent ta config Neo Launcher :
 * grille 7 × 14, pas de libellés sur l'accueil, tiroir 7 colonnes transparent.
 * Chaque modification change [version] : l'accueil se reconstruit au retour.
 */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("paillasson", Context.MODE_PRIVATE)
    private val device: SharedPreferences =
        context.getSharedPreferences("paillasson_appareil", Context.MODE_PRIVATE)

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        sp.edit().apply(block).putLong(KEY_VERSION, System.nanoTime()).apply()
    }

    val version: Long
        get() = sp.getLong(KEY_VERSION, 0L)

    // ------------------------------------------------------------------ accueil

    var cols: Int
        get() = sp.getInt("cols", 7)
        set(v) = edit { putInt("cols", v) }

    var rows: Int
        get() = sp.getInt("rows", 14)
        set(v) = edit { putInt("rows", v) }

    /** Taille des icônes de l'accueil, en % de la cellule. */
    var iconScale: Int
        get() = sp.getInt("icon_scale", 55)
        set(v) = edit { putInt("icon_scale", v) }

    var homeLabels: Boolean
        get() = sp.getBoolean("home_labels", false)
        set(v) = edit { putBoolean("home_labels", v) }

    /** Taille du texte des libellés de l'accueil, en sp. */
    var homeLabelSize: Int
        get() = sp.getInt("home_label_size", 11)
        set(v) = edit { putInt("home_label_size", v) }

    /** Sans la marge qu'Android ajoute autour des widgets (comme dans ton Neo). */
    var fullWidthWidgets: Boolean
        get() = sp.getBoolean("full_width_widgets", true)
        set(v) = edit { putBoolean("full_width_widgets", v) }

    /** Accueil verrouillé : rien ne peut être déplacé, redimensionné, retiré ni ajouté. */
    var homeLocked: Boolean
        get() = sp.getBoolean("home_locked", false)
        set(v) = edit { putBoolean("home_locked", v) }

    /** Poser les apps nouvellement installées sur l'accueil (première case libre). */
    var autoAddApps: Boolean
        get() = sp.getBoolean("auto_add_apps", false)
        set(v) = edit { putBoolean("auto_add_apps", v) }

    // ------------------------------------------------------------------ tiroir

    var drawerCols: Int
        get() = sp.getInt("drawer_cols", 7)
        set(v) = edit { putInt("drawer_cols", v) }

    /** Taille des icônes du tiroir, en % de la largeur d'une colonne. */
    var drawerIconScale: Int
        get() = sp.getInt("drawer_icon_scale", 62)
        set(v) = edit { putInt("drawer_icon_scale", v) }

    var drawerLabels: Boolean
        get() = sp.getBoolean("drawer_labels", true)
        set(v) = edit { putBoolean("drawer_labels", v) }

    /** Taille du texte des noms d'apps du tiroir, en sp. */
    var drawerLabelSize: Int
        get() = sp.getInt("drawer_label_size", 11)
        set(v) = edit { putInt("drawer_label_size", v) }

    /** Hauteur des lignes du tiroir, en % de la hauteur normale. */
    var drawerRowHeight: Int
        get() = sp.getInt("drawer_row_height", 100)
        set(v) = edit { putInt("drawer_row_height", v) }

    /** Tiroir sans défilement : les lignes se resserrent (puis les icônes rétrécissent) pour tout faire tenir. */
    var drawerOnePage: Boolean
        get() = sp.getBoolean("drawer_one_page", false)
        set(v) = edit { putBoolean("drawer_one_page", v) }

    /** Couleur du fond du tiroir (RVB, sans transparence). Par défaut : celle de ton Neo. */
    var drawerBgColor: Int
        get() = sp.getInt("drawer_bg_color", 0x040404)
        set(v) = edit { putInt("drawer_bg_color", v and 0xFFFFFF) }

    /** Opacité du fond du tiroir, en %. 0 = transparent (comme dans ton Neo). */
    var drawerBgOpacity: Int
        get() = sp.getInt("drawer_bg_opacity", 0)
        set(v) = edit { putInt("drawer_bg_opacity", v) }

    /**
     * Fond du tiroir : [DRAWER_BG_WALLPAPER] (fond d'écran net, l'accueil s'efface),
     * [DRAWER_BG_BLUR] (fond d'écran et accueil floutés, couleur et opacité en voile)
     * ou [DRAWER_BG_COLOR] (couleur et opacité, l'accueil reste visible dessous : comme avant).
     */
    var drawerBgMode: String
        get() = when (val m = sp.getString("drawer_bg_mode", null)) {
            DRAWER_BG_WALLPAPER, DRAWER_BG_BLUR -> m
            else -> DRAWER_BG_COLOR
        }
        set(v) = edit { putString("drawer_bg_mode", v) }

    /** Effet d'ouverture du tiroir : slide (glissement), glitch, crt, hyper ou scan. */
    var drawerEffect: String
        get() = sp.getString("drawer_effect", null) ?: "slide"
        set(v) = edit { putString("drawer_effect", v) }

    /** Tiroir : les apps peu ouvertes depuis le tiroir deviennent transparentes (comptées par Paillasson). */
    var drawerEmphasis: Boolean
        get() = sp.getBoolean("drawer_emphasis", false)
        set(v) = edit { putBoolean("drawer_emphasis", v) }

    /** Transparence des apps les moins ouvertes, en % ; les apps moyennes en prennent la moitié. */
    var drawerEmphasisFade: Int
        get() = sp.getInt("drawer_emphasis_fade", 60)
        set(v) = edit { putInt("drawer_emphasis_fade", v) }

    /** Intensité du flou derrière le tiroir, en % du flou le plus fort. */
    var drawerBlur: Int
        get() = sp.getInt("drawer_blur", 60)
        set(v) = edit { putInt("drawer_blur", v) }

    // ------------------------------------------------------------------ apparence

    /**
     * Thème des menus, réglages et écrans de choix : system, light ou dark (kit graphisme).
     * L'ancien choix « wallpaper » (couleurs du fond d'écran) devient system, avec l'accent Système.
     */
    var theme: String
        get() = when (val t = sp.getString("theme", null)) {
            THEME_LIGHT, THEME_DARK -> t
            else -> THEME_SYSTEM
        }
        set(v) = edit { putString("theme", v) }

    /**
     * Couleur d'accent du kit : systeme (couleur du téléphone) ou grenat, abricot, genet, sapin, torrent, gentiane.
     * Un accent de l'ancienne palette (réglage ou sauvegarde d'avant) donne celui qui le remplace.
     */
    var accent: String
        get() = accentActuel(sp.getString("accent", null))
        set(v) = edit { putString("accent", v) }

    /**
     * Dernier thème demandé à Android (mode clair ou sombre de l'app). Propre à ce téléphone :
     * rangé à part, pour ne pas partir dans les sauvegardes.
     */
    var nightModeApplied: String?
        get() = device.getString("night_mode_applied", null)
        set(v) = device.edit().putString("night_mode_applied", v).apply()

    // ------------------------------------------------------------------ icônes

    /** Package du pack d'icônes ; null = jamais choisi, "" = icônes système. */
    var iconPack: String?
        get() = sp.getString("icon_pack", null)
        set(v) = edit { putString("icon_pack", v) }

    /**
     * Pack d'appoint : package du pack où chercher les apps absentes du premier pack
     * (par exemple Trait d'Union à côté d'Arcticons). "" ou null = aucun.
     */
    var iconPackFallback: String?
        get() = sp.getString("icon_pack_fallback", null)
        set(v) = edit { putString("icon_pack_fallback", v) }

    /** Apps absentes des packs : utiliser la version monochrome de leur icône (Android 13+). */
    var monoFallback: Boolean
        get() = sp.getBoolean("mono_fallback", true)
        set(v) = edit { putBoolean("mono_fallback", v) }

    // ------------------------------------------------------------------ apps (clé = "package/classe")

    /**
     * Icônes choisies à la main : clé d'activité → choix.
     * Choix : "pack:<dessin>" (pack actuel), "system" (icône d'origine), "file:<fichier>" (image).
     */
    fun overrides(): Map<String, String> = readMap(KEY_OVERRIDES)

    fun setOverride(key: String, choice: String?) = writeMap(KEY_OVERRIDES, key, choice)

    /** Noms choisis à la main : clé d'activité → nom affiché. */
    fun labels(): Map<String, String> = readMap(KEY_LABELS)

    fun setLabel(key: String, label: String?) = writeMap(KEY_LABELS, key, label?.trim()?.takeIf { it.isNotEmpty() })

    /** Apps masquées (tiroir et accueil). */
    fun hiddenApps(): Set<String> = sp.getStringSet(KEY_HIDDEN, null)?.toSet() ?: emptySet()

    fun setHidden(key: String, hidden: Boolean) {
        val set = hiddenApps().toMutableSet()
        if (hidden) set.add(key) else set.remove(key)
        edit { putStringSet(KEY_HIDDEN, set) }
    }

    private fun readMap(prefKey: String): Map<String, String> {
        val o = JSONObject(sp.getString(prefKey, null) ?: "{}")
        return o.keys().asSequence().associateWith { o.getString(it) }
    }

    private fun writeMap(prefKey: String, key: String, value: String?) {
        val o = JSONObject(sp.getString(prefKey, null) ?: "{}")
        if (value == null) o.remove(key) else o.put(key, value)
        edit { putString(prefKey, o.toString()) }
    }

    // ------------------------------------------------------------------ sauvegarde

    /** Tous les réglages, pour la sauvegarde (sans les marqueurs internes). */
    fun exportAll(): Map<String, Any?> = sp.all.filterKeys { it != KEY_VERSION && it != KEY_FIRST_RUN }

    /** Remplace tous les réglages par ceux d'une sauvegarde. */
    fun importAll(values: Map<String, Any>) {
        val e = sp.edit().clear()
        for ((k, v) in values) {
            when (v) {
                is Int -> e.putInt(k, v)
                is Long -> e.putLong(k, v)
                is Boolean -> e.putBoolean(k, v)
                is Float -> e.putFloat(k, v)
                is String -> e.putString(k, v)
                is Set<*> -> e.putStringSet(k, v.filterIsInstance<String>().toSet())
            }
        }
        e.putBoolean(KEY_FIRST_RUN, true).putLong(KEY_VERSION, System.nanoTime()).apply()
    }

    var firstRunDone: Boolean
        get() = sp.getBoolean(KEY_FIRST_RUN, false)
        set(v) = edit { putBoolean(KEY_FIRST_RUN, v) }

    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
        const val ACCENT_SYSTEM = "systeme"

        /** Accents de l'ancienne palette du kit → ceux qui les remplacent (guide de style du kit, § 3). */
        private val ANCIENS_ACCENTS = mapOf(
            "sarcelle" to "torrent",
            "bleu" to "gentiane",
            "prune" to "grenat",
            "cuivre" to "abricot",
            "ocre" to "genet",
            "vert" to "sapin",
        )

        /** Accent enregistré → accent d'aujourd'hui. Rien d'enregistré : Système. */
        fun accentActuel(enregistre: String?): String =
            if (enregistre == null) ACCENT_SYSTEM else ANCIENS_ACCENTS[enregistre] ?: enregistre

        const val DRAWER_BG_WALLPAPER = "wallpaper"
        const val DRAWER_BG_BLUR = "blur"
        const val DRAWER_BG_COLOR = "color"

        private const val KEY_VERSION = "version"
        private const val KEY_FIRST_RUN = "first_run_done"
        private const val KEY_OVERRIDES = "icon_overrides"
        private const val KEY_LABELS = "app_labels"
        private const val KEY_HIDDEN = "hidden_apps"
    }
}
