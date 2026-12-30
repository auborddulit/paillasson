package fr.auborddulit.paillasson.icons

import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Icônes datées des packs (format ADW/Nova) : une ligne
 * `<calendar component="ComponentInfo{paquet/activité}" prefix="calendar_" />` dans appfilter.xml
 * annonce un dessin par jour du mois, nommé préfixe + numéro du jour.
 */
object DatedIcons {

    /**
     * Noms de dessin à essayer pour le jour [day] (1 à 31), dans l'ordre :
     * « calendar_7 » (l'usage, celui d'Arcticons), puis « calendar_07 » (numérotation à deux chiffres).
     */
    fun names(prefix: String, day: Int): List<String> =
        listOf(prefix + day, prefix + day.toString().padStart(2, '0')).distinct()

    /** « ComponentInfo{paquet/.Activité} » → « paquet/paquet.Activité » ; null si la forme est autre. */
    fun componentKey(raw: String): String? {
        if (!raw.startsWith(OPEN) || !raw.endsWith("}")) return null
        val inner = raw.substring(OPEN.length, raw.length - 1)
        val pkg = inner.substringBefore('/')
        var cls = inner.substringAfter('/', "")
        if (cls.startsWith(".")) cls = pkg + cls
        return if (pkg.isNotEmpty() && cls.isNotEmpty()) "$pkg/$cls" else null
    }

    /** Temps restant avant minuit, heure du téléphone (les jours de changement d'heure compris). */
    fun millisToNextDay(now: ZonedDateTime): Long =
        ChronoUnit.MILLIS.between(now, now.toLocalDate().plusDays(1).atStartOfDay(now.zone))

    private const val OPEN = "ComponentInfo{"
}
