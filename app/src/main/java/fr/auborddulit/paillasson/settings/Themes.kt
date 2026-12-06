package fr.auborddulit.paillasson.settings

import android.content.Context
import android.view.ContextThemeWrapper
import fr.auborddulit.paillasson.R
import fr.auborddulit.paillasson.data.Prefs

/** Réglage « Thème » : menus d'appui long, réglages et écrans de choix (pas l'accueil). */
object Themes {
    /** Valeur enregistrée → libellé affiché, dans l'ordre du menu. */
    val choices = listOf(
        "system" to "Système (clair ou sombre)",
        "dark" to "Sombre",
        "light" to "Clair",
        "wallpaper" to "Couleurs du fond d'écran",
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
