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

    /** Couleur du fond du tiroir (RVB, sans transparence). Par défaut : celle de ton Neo. */
    var drawerBgColor: Int
        get() = sp.getInt("drawer_bg_color", 0x040404)
        set(v) = edit { putInt("drawer_bg_color", v and 0xFFFFFF) }

    /** Opacité du fond du tiroir, en %. 0 = transparent (comme dans ton Neo). */
    var drawerBgOpacity: Int
        get() = sp.getInt("drawer_bg_opacity", 0)
        set(v) = edit { putInt("drawer_bg_opacity", v) }

    // ------------------------------------------------------------------ apparence

    /** Thème des menus, réglages et écrans de choix : system, dark, light ou wallpaper. */
    var theme: String
        get() = sp.getString("theme", null) ?: "system"
        set(v) = edit { putString("theme", v) }

    // ------------------------------------------------------------------ icônes

    /** Package du pack d'icônes ; null = jamais choisi, "" = icônes système. */
    var iconPack: String?
        get() = sp.getString("icon_pack", null)
        set(v) = edit { putString("icon_pack", v) }

    /** Apps absentes du pack : utiliser la version monochrome de leur icône (Android 13+). */
    var monoFallback: Boolean
        get() = sp.getBoolean("mono_fallback", true)
        set(v) = edit { putBoolean("mono_fallback", v) }

    /** Icônes choisies à la main : clé d'activité → nom du dessin dans le pack. */
    fun overrides(): Map<String, String> {
        val o = JSONObject(sp.getString(KEY_OVERRIDES, null) ?: "{}")
        return o.keys().asSequence().associateWith { o.getString(it) }
    }

    fun setOverride(key: String, drawable: String?) {
        val o = JSONObject(sp.getString(KEY_OVERRIDES, null) ?: "{}")
        if (drawable == null) o.remove(key) else o.put(key, drawable)
        edit { putString(KEY_OVERRIDES, o.toString()) }
    }

    var firstRunDone: Boolean
        get() = sp.getBoolean("first_run_done", false)
        set(v) = edit { putBoolean("first_run_done", v) }

    private companion object {
        const val KEY_VERSION = "version"
        const val KEY_OVERRIDES = "icon_overrides"
    }
}
