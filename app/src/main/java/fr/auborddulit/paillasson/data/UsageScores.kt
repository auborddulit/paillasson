package fr.auborddulit.paillasson.data

import android.content.Context
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.pow

/**
 * Apps les plus ouvertes depuis le tiroir (réglage « Mettre en avant les apps les plus ouvertes ») :
 * Paillasson compte lui-même chaque app lancée depuis le tiroir, sans permission. Une ouverture perd
 * la moitié de son poids tous les 14 jours : on garde un seul nombre par app, ramené à la date [KEY_REF].
 * Rangé à part (paillasson_usage), hors de l'export JSON et des sauvegardes d'Android : ces chiffres
 * sont propres à ce téléphone.
 */
class UsageScores(context: Context) {
    private val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    init {
        // Chiffres de l'ancienne version (statistiques d'Android : alarmes, liens ouverts…) : on les oublie.
        if (OLD_KEYS.any { sp.contains(it) }) sp.edit().apply { OLD_KEYS.forEach { remove(it) } }.apply()
    }

    /** Poids de chaque package à l'instant [now]. */
    fun scores(now: Long = System.currentTimeMillis()): Map<String, Double> {
        val ref = sp.getLong(KEY_REF, 0L)
        val stored = try {
            JSONObject(sp.getString(KEY_SCORES, null) ?: "{}")
        } catch (e: Exception) {
            JSONObject()
        }
        val age = if (ref in 1 until now) weight(now - ref) else 1.0
        val scores = HashMap<String, Double>()
        for (k in stored.keys()) scores[k] = stored.optDouble(k, 0.0) * age
        return scores
    }

    /** Compte une ouverture de [pkg] depuis le tiroir ; renvoie les nouveaux poids. */
    fun record(pkg: String, now: Long = System.currentTimeMillis()): Map<String, Double> {
        val scores = HashMap(scores(now))
        scores[pkg] = (scores[pkg] ?: 0.0) + 1.0
        scores.values.removeAll { it < FORGET_BELOW }
        val json = JSONObject()
        for ((k, v) in scores) json.put(k, v)
        sp.edit().putString(KEY_SCORES, json.toString()).putLong(KEY_REF, now).apply()
        return scores
    }

    companion object {
        private const val FILE = "paillasson_usage"
        private const val KEY_SCORES = "drawer_scores"
        private const val KEY_REF = "drawer_ref"
        private val OLD_KEYS = listOf("scores", "ref", "last_package")

        /** Une ouverture perd la moitié de son poids en 14 jours. */
        const val HALF_LIFE_MS = 14L * 24 * 3600 * 1000
        private const val FORGET_BELOW = 0.01

        /** Une app installée depuis moins de 3 jours reste nette. */
        const val NEW_APP_MS = 3L * 24 * 3600 * 1000

        /** Poids d'une ouverture vieille de [ageMs]. */
        fun weight(ageMs: Long): Double = 0.5.pow(ageMs.coerceAtLeast(0L).toDouble() / HALF_LIFE_MS)

        const val FULL = 1f
        const val HALF = 0.5f
        const val FAINT = 0f

        /**
         * Palier de chaque package du tiroir : [FULL] pour le quart le plus ouvert (et les apps
         * nouvelles), [HALF] jusqu'à 60 %, [FAINT] pour le reste et les apps jamais ouvertes.
         */
        fun tiers(packages: Collection<String>, scores: Map<String, Double>, fresh: Set<String>): Map<String, Float> {
            val all = packages.toSet()
            val ranked = all.filter { it !in fresh && (scores[it] ?: 0.0) > 0.0 }.sortedByDescending { scores[it] }
            val counted = all.count { it !in fresh }
            val top = ceil(counted * 0.25).toInt()
            val mid = ceil(counted * 0.6).toInt()
            val rank = ranked.withIndex().associate { (i, p) -> p to i }
            return all.associateWith { p ->
                val r = rank[p]
                when {
                    p in fresh -> FULL
                    r == null -> FAINT
                    r < top -> FULL
                    r < mid -> HALF
                    else -> FAINT
                }
            }
        }
    }
}
