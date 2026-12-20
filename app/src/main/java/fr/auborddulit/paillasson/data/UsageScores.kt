package fr.auborddulit.paillasson.data

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Process
import androidx.annotation.WorkerThread
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.pow

/**
 * Apps les plus ouvertes (réglage « Mettre en avant les apps les plus ouvertes »), d'après les
 * statistiques d'utilisation d'Android. Une ouverture perd la moitié de son poids tous les 14 jours :
 * on garde un seul nombre par app, mis à jour à chaque lecture. Rangé à part (paillasson_usage),
 * hors de l'export JSON et des sauvegardes d'Android : ces chiffres sont propres à ce téléphone.
 */
class UsageScores(private val context: Context) {
    private val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** L'utilisateur a autorisé Paillasson dans « Accès aux données d'utilisation ». */
    fun hasAccess(): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    /**
     * Ajoute les ouvertures faites depuis la dernière lecture, fait vieillir les anciennes,
     * et renvoie le poids de chaque package à l'instant [now].
     */
    @WorkerThread
    fun update(now: Long = System.currentTimeMillis()): Map<String, Double> {
        val ref = sp.getLong(KEY_REF, 0L)
        val scores = HashMap<String, Double>()
        val stored = JSONObject(sp.getString(KEY_SCORES, null) ?: "{}")
        val age = if (ref in 1 until now) weight(now - ref) else 1.0
        for (k in stored.keys()) scores[k] = stored.getDouble(k) * age

        // Première lecture : tout ce qu'Android a encore gardé.
        val from = if (ref > 0) ref else now - FIRST_READ_MS
        var last = sp.getString(KEY_LAST, null)
        val usm = context.getSystemService(UsageStatsManager::class.java)
        val events = usm?.queryEvents(from, now)
        val e = UsageEvents.Event()
        while (events != null && events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType != UsageEvents.Event.ACTIVITY_RESUMED) continue
            val pkg = e.packageName ?: continue
            // Une ouverture = une app qui passe au premier plan après une autre (l'accueil compris).
            if (pkg == last) continue
            last = pkg
            if (pkg == context.packageName) continue
            scores[pkg] = (scores[pkg] ?: 0.0) + weight(now - e.timeStamp)
        }
        scores.values.removeAll { it < FORGET_BELOW }

        val json = JSONObject()
        for ((k, v) in scores) json.put(k, v)
        sp.edit().putString(KEY_SCORES, json.toString()).putLong(KEY_REF, now).putString(KEY_LAST, last).apply()
        return scores
    }

    companion object {
        private const val FILE = "paillasson_usage"
        private const val KEY_SCORES = "scores"
        private const val KEY_REF = "ref"
        private const val KEY_LAST = "last_package"

        /** Une ouverture perd la moitié de son poids en 14 jours. */
        const val HALF_LIFE_MS = 14L * 24 * 3600 * 1000
        private const val FIRST_READ_MS = 4 * HALF_LIFE_MS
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
