package fr.auborddulit.paillasson.settings

import android.app.Activity
import android.app.LocaleManager
import android.app.UiModeManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import android.view.ContextThemeWrapper
import fr.auborddulit.paillasson.R
import fr.auborddulit.paillasson.data.Prefs
import io.github.auborddulit.kit.base.R as KitR

/**
 * Apparence selon le kit graphisme, pour les menus d'appui long, les réglages et les écrans de choix
 * (pas l'accueil, qui reste sur le fond d'écran) : thème Système · Clair · Sombre, couleur d'accent
 * (Système ou un des 6 accents du kit) et langue.
 */
object Themes {
    /** Valeur enregistrée → libellé, dans l'ordre du sélecteur. */
    val choices = listOf(
        Prefs.THEME_SYSTEM to KitR.string.kit_theme_systeme,
        Prefs.THEME_LIGHT to KitR.string.kit_theme_clair,
        Prefs.THEME_DARK to KitR.string.kit_theme_sombre,
    )

    /** Accents du kit, dans l'ordre des pastilles : clé enregistrée, nom, couleur, surcouche. */
    class Accent(val key: String, val name: Int, val color: Int, val style: Int)

    val accents = listOf(
        Accent(Prefs.ACCENT_SYSTEM, KitR.string.kit_accent_systeme, R.color.accent_systeme, R.style.Accent_Systeme),
        Accent("grenat", KitR.string.kit_accent_grenat, KitR.color.kit_grenat, R.style.Accent_Grenat),
        Accent("abricot", KitR.string.kit_accent_abricot, KitR.color.kit_abricot, R.style.Accent_Abricot),
        Accent("genet", KitR.string.kit_accent_genet, KitR.color.kit_genet, R.style.Accent_Genet),
        Accent("sapin", KitR.string.kit_accent_sapin, KitR.color.kit_sapin, R.style.Accent_Sapin),
        Accent("torrent", KitR.string.kit_accent_torrent, KitR.color.kit_torrent, R.style.Accent_Torrent),
        Accent("gentiane", KitR.string.kit_accent_gentiane, KitR.color.kit_gentiane, R.style.Accent_Gentiane),
    )

    fun accent(prefs: Prefs): Accent = accents.firstOrNull { it.key == prefs.accent } ?: accents[0]

    /** À appeler avant super.onCreate() d'un écran : thème du kit et couleur d'accent choisie. */
    fun apply(activity: Activity, prefs: Prefs) {
        activity.setTheme(R.style.Theme_Paillasson)
        activity.theme.applyStyle(accent(prefs).style, true)
    }

    /** Contexte au thème du kit et à l'accent choisi, pour les menus et panneaux ouverts depuis l'accueil. */
    fun wrap(context: Context, prefs: Prefs): Context =
        ContextThemeWrapper(context, R.style.Theme_Paillasson).apply { theme.applyStyle(accent(prefs).style, true) }

    /**
     * Mode clair ou sombre de l'app (Android 12+). Android le garde d'un lancement à l'autre ;
     * on ne le redemande que s'il a changé, pour ne pas redessiner les écrans pour rien.
     */
    fun applyNightMode(context: Context, prefs: Prefs) {
        if (prefs.nightModeApplied == prefs.theme) return
        val mode = when (prefs.theme) {
            Prefs.THEME_LIGHT -> UiModeManager.MODE_NIGHT_NO
            Prefs.THEME_DARK -> UiModeManager.MODE_NIGHT_YES
            else -> UiModeManager.MODE_NIGHT_AUTO
        }
        context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(mode)
        prefs.nightModeApplied = prefs.theme
    }

    /** Le choix de la langue de l'app n'existe qu'à partir d'Android 13. */
    val languageChoiceAvailable: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** Langue de l'app : "" = celle du téléphone, sinon "fr" ou "en". */
    fun language(context: Context): String {
        if (!languageChoiceAvailable) return ""
        val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales ?: return ""
        return if (locales.isEmpty) "" else locales[0].language
    }

    fun setLanguage(context: Context, language: String) {
        if (!languageChoiceAvailable) return
        context.getSystemService(LocaleManager::class.java)?.applicationLocales =
            if (language.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(language)
    }
}
