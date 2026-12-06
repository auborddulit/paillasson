package fr.auborddulit.paillasson.data

import android.content.ComponentName
import android.content.Context
import android.util.Log
import fr.auborddulit.paillasson.core.Cell
import fr.auborddulit.paillasson.core.GridMath
import fr.auborddulit.paillasson.core.key
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

enum class ItemType { APP, WIDGET, DRAWER, SHORTCUT }

/** Un élément posé sur l'accueil : icône d'app, widget, bouton tiroir ou raccourci épinglé. */
class HomeItem(
    val id: Long,
    val type: ItemType,
    var cell: Cell,
    val component: ComponentName? = null,
    val userSerial: Long = 0L,
    var widgetId: Int = -1,
    /** Fournisseur du widget, pour pouvoir le réactiver après une restauration. */
    val provider: ComponentName? = null,
    /** Raccourci épinglé (« Ajouter à l'écran d'accueil » depuis une app). */
    val shortcutPackage: String? = null,
    val shortcutId: String? = null,
)

/**
 * Disposition de l'accueil, enregistrée en JSON dans les fichiers de l'app.
 * Une seule instance pour toute l'app ([get]) : l'accueil et l'écran d'épinglage
 * écrivent dans la même liste ; [revision] change à chaque enregistrement.
 */
class LayoutStore(private val file: File) {
    val items = mutableListOf<HomeItem>()

    var revision = 0L
        private set

    fun nextId(): Long = (items.maxOfOrNull { it.id } ?: 0L) + 1

    /** Première place libre w × h, sans compter les éléments listés dans [ignore]. */
    fun firstFree(w: Int, h: Int, cols: Int, rows: Int, ignore: (HomeItem) -> Boolean = { false }): Cell? =
        GridMath.findFree(w, h, items.filterNot(ignore).map { it.cell }, cols, rows)

    fun load() {
        items.clear()
        if (file.exists()) {
            try {
                val arr = JSONObject(file.readText()).getJSONArray("items")
                for (i in 0 until arr.length()) parse(arr.getJSONObject(i))?.let(items::add)
            } catch (e: Exception) {
                Log.w(TAG, "Disposition illisible", e)
            }
        }
        revision++
    }

    fun save() {
        val arr = JSONArray()
        items.forEach { arr.put(toJson(it)) }
        val tmp = File(file.path + ".tmp")
        tmp.writeText(JSONObject().put("version", 1).put("items", arr).toString(2))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
        revision++
    }

    /** Éléments de l'accueil en JSON (pour la sauvegarde). */
    fun toJsonArray(): JSONArray = JSONArray().apply { items.forEach { put(toJson(it)) } }

    /** Lit des éléments en JSON (sauvegarde) ; les éléments illisibles sont ignorés. */
    fun parseAll(arr: JSONArray): List<HomeItem> =
        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { o -> try { parse(o) } catch (e: Exception) { null } } }

    /** Remplace tout l'accueil (import d'une sauvegarde). */
    fun replaceAll(newItems: List<HomeItem>) {
        items.clear()
        items.addAll(newItems)
        save()
    }

    private fun parse(o: JSONObject): HomeItem? {
        val type = when (o.optString("type")) {
            "app" -> ItemType.APP
            "widget" -> ItemType.WIDGET
            "drawer" -> ItemType.DRAWER
            "shortcut" -> ItemType.SHORTCUT
            else -> return null
        }
        val cell = Cell(o.getInt("x"), o.getInt("y"), o.optInt("w", 1), o.optInt("h", 1))
        return HomeItem(
            id = o.getLong("id"),
            type = type,
            cell = cell,
            component = o.optString("component").takeIf { it.isNotEmpty() }
                ?.let { ComponentName.unflattenFromString(it) },
            userSerial = o.optLong("user", 0L),
            widgetId = o.optInt("widgetId", -1),
            provider = o.optString("provider").takeIf { it.isNotEmpty() }
                ?.let { ComponentName.unflattenFromString(it) },
            shortcutPackage = o.optString("package").takeIf { it.isNotEmpty() },
            shortcutId = o.optString("shortcutId").takeIf { it.isNotEmpty() },
        )
    }

    private fun toJson(it: HomeItem): JSONObject = JSONObject()
        .put("id", it.id)
        .put(
            "type",
            when (it.type) {
                ItemType.APP -> "app"
                ItemType.WIDGET -> "widget"
                ItemType.DRAWER -> "drawer"
                ItemType.SHORTCUT -> "shortcut"
            },
        )
        .put("x", it.cell.x).put("y", it.cell.y).put("w", it.cell.w).put("h", it.cell.h)
        .apply {
            it.component?.let { c -> put("component", c.key()) }
            if (it.type == ItemType.APP || it.type == ItemType.SHORTCUT) put("user", it.userSerial)
            if (it.type == ItemType.WIDGET) put("widgetId", it.widgetId)
            it.provider?.let { p -> put("provider", p.key()) }
            it.shortcutPackage?.let { p -> put("package", p) }
            it.shortcutId?.let { s -> put("shortcutId", s) }
        }

    companion object {
        private const val TAG = "Paillasson"
        private var instance: LayoutStore? = null

        fun get(context: Context): LayoutStore = instance ?: LayoutStore(
            File(context.applicationContext.filesDir, "layout.json"),
        ).also {
            it.load()
            instance = it
        }
    }
}
