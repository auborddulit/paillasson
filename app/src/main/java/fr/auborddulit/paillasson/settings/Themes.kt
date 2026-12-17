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
        Accent("sarcelle", KitR.string.kit_accent_sarcelle, KitR.color.kit_sarcelle, R.style.Accent_Sarcelle),
        Accent("bleu", KitR.string.kit_accent_bleu, KitR.color.kit_bleu, R.style.Accent_Bleu),
        Accent("prune", KitR.string.kit_accent_prune, KitR.color.kit_prune, R.style.Accent_Prune),
        Accent("cuivre", KitR.string.kit_accent_cuivre, KitR.color.kit_cuivre, R.style.Accent_Cuivre),
        Accent("ocre", KitR.string.kit_accent_ocre, KitR.color.kit_ocre, R.style.Accent_Ocre),
        Accent("vert", KitR.string.kit_accent_vert, KitR.color.kit_vert, R.style.Accent_Vert),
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
