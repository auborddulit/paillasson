package fr.auborddulit.paillasson.backup

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Format du fichier de sauvegarde (.json, lisible à la main) :
 *
 * ```
 * { "format": "paillasson", "version": 1, "app": "0.4.12", "exported": "2026-12-06T20:30",
 *   "layout": [ …éléments de l'accueil, comme layout.json… ],
 *   "prefs":  { "cols": { "t": "int", "v": 7 }, "hidden_apps": { "t": "set", "v": [ … ] }, … } }
 * ```
 *
 * Les réglages gardent leur type (entier, texte…) pour être remis tels quels.
 * Les images choisies dans la galerie ne sont pas dans le fichier.
 */
object Backup {
    const val FORMAT = "paillasson"
    const val VERSION = 1

    class Content(val layout: JSONArray, val prefs: Map<String, Any>, val exported: String)

    /** Fichier refusé ; l'écran traduit la raison en message. */
    class BackupException(val reason: Reason) : IllegalArgumentException(reason.name) {
        enum class Reason { NOT_A_BACKUP, TOO_NEW }
    }

    fun encode(layout: JSONArray, prefs: Map<String, *>, appVersion: String, exported: String): String =
        JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("app", appVersion)
            .put("exported", exported)
            .put("layout", layout)
            .put("prefs", encodePrefs(prefs))
            .toString(2)

    /** @throws BackupException si le fichier ne convient pas. */
    fun decode(text: String): Content {
        val o = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw BackupException(BackupException.Reason.NOT_A_BACKUP)
        }
        if (o.optString("format") != FORMAT) throw BackupException(BackupException.Reason.NOT_A_BACKUP)
        if (o.optInt("version", 0) > VERSION) throw BackupException(BackupException.Reason.TOO_NEW)
        return Content(
            layout = o.optJSONArray("layout") ?: JSONArray(),
            prefs = decodePrefs(o.optJSONObject("prefs") ?: JSONObject()),
            exported = o.optString("exported"),
        )
    }

    fun encodePrefs(values: Map<String, *>): JSONObject {
        val o = JSONObject()
        for ((key, v) in values.toSortedMap()) {
            val entry = when (v) {
                is Int -> JSONObject().put("t", "int").put("v", v)
                is Long -> JSONObject().put("t", "long").put("v", v)
                is Boolean -> JSONObject().put("t", "bool").put("v", v)
                is Float -> JSONObject().put("t", "float").put("v", v.toDouble())
                is String -> JSONObject().put("t", "string").put("v", v)
                is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() }.sorted()))
                else -> null
            }
            entry?.let { o.put(key, it) }
        }
        return o
    }

    fun decodePrefs(o: JSONObject): Map<String, Any> {
        val values = LinkedHashMap<String, Any>()
        for (key in o.keys()) {
            val e = o.optJSONObject(key) ?: continue
            val v: Any? = try {
                when (e.optString("t")) {
                    "int" -> e.getInt("v")
                    "long" -> e.getLong("v")
                    "bool" -> e.getBoolean("v")
                    "float" -> e.getDouble("v").toFloat()
                    "string" -> e.getString("v")
                    "set" -> e.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                    else -> null
                }
            } catch (ex: JSONException) {
                null
            }
            if (v != null) values[key] = v
        }
        return values
    }
}
