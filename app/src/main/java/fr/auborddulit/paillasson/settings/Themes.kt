package fr.auborddulit.paillasson.settings

import android.content.Context
import android.view.ContextThemeWrapper
import fr.auborddulit.paillasson.R
import fr.auborddulit.paillasson.data.Prefs

/** Réglage « Thème » : menus d'appui long, réglages et écrans de choix (pas l'accueil). */
object Themes {
    /** Valeur enregistrée → libellé affiché (texte traduit), dans l'ordre du menu. */
    val choices = listOf(
        "system" to R.string.theme_system,
        "dark" to R.string.theme_dark,
        "light" to R.string.theme_light,
        "wallpaper" to R.string.theme_wallpaper,
    )

    fun styleFor(theme: String): Int = when (theme) {
        "dark" -> R.style.Theme_Paillasson_Dark
        "light" -> R.style.Theme_Paillasson_Light
        "wallpaper" -> R.style.Theme_Paillasson_Wallpaper
        else -> R.style.Theme_Paillasson
    }

    fun styleFor(prefs: Prefs): Int = styleFor(prefs.theme)

    /** Contexte au thème choisi, pour les menus ouverts depuis l'accueil. */
    fun wrap(context: Context, prefs: Prefs): Context = ContextThemeWrapper(context, styleFor(prefs))
}
