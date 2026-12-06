package fr.auborddulit.paillasson.data

import android.content.ComponentName
import android.util.Log
import fr.auborddulit.paillasson.core.Cell
import fr.auborddulit.paillasson.core.key
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

enum class ItemType { APP, WIDGET, DRAWER }

/** Un élément posé sur l'accueil : icône d'app, widget ou bouton tiroir. */
class HomeItem(
    val id: Long,
    val type: ItemType,
    var cell: Cell,
    val component: ComponentName? = null,
    val userSerial: Long = 0L,
    val widgetId: Int = -1,
    /** Fournisseur du widget, pour pouvoir le réactiver après une restauration. */
    val provider: ComponentName? = null,
)

/** Disposition de l'accueil, enregistrée en JSON dans les fichiers de l'app. */
class LayoutStore(private val file: File) {
    val items = mutableListOf<HomeItem>()

    fun nextId(): Long = (items.maxOfOrNull { it.id } ?: 0L) + 1

    fun load() {
        items.clear()
        if (!file.exists()) return
        try {
            val arr = JSONObject(file.readText()).getJSONArray("items")
            for (i in 0 until arr.length()) parse(arr.getJSONObject(i))?.let(items::add)
        } catch (e: Exception) {
            Log.w(TAG, "Disposition illisible", e)
        }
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
    }

    private fun parse(o: JSONObject): HomeItem? {
        val type = when (o.optString("type")) {
            "app" -> ItemType.APP
            "widget" -> ItemType.WIDGET
            "drawer" -> ItemType.DRAWER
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
            },
        )
        .put("x", it.cell.x).put("y", it.cell.y).put("w", it.cell.w).put("h", it.cell.h)
        .apply {
            it.component?.let { c -> put("component", c.key()) }
            if (it.type == ItemType.APP) put("user", it.userSerial)
            if (it.type == ItemType.WIDGET) put("widgetId", it.widgetId)
            it.provider?.let { p -> put("provider", p.key()) }
        }

    private companion object {
        const val TAG = "Paillasson"
    }
}
