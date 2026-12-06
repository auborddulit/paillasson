package fr.auborddulit.paillasson.backup

import android.appwidget.AppWidgetManager
import android.content.Context
import android.net.Uri
import fr.auborddulit.paillasson.data.ItemType
import fr.auborddulit.paillasson.data.LayoutStore
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.widgets.PaillassonWidgetHost
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Export et import d'une sauvegarde (fichier choisi par l'utilisateur : Nextcloud, stockage…). */
class BackupIo(private val context: Context) {
    private val prefs = Prefs(context)
    private val store = LayoutStore.get(context)

    fun export(uri: Uri) {
        val version = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        } catch (e: Exception) {
            ""
        }
        val now = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.FRANCE).format(Date())
        val text = Backup.encode(store.toJsonArray(), prefs.exportAll(), version, now)
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Fichier inaccessible")
        out.use { it.write(text.toByteArray()) }
    }

    /** @throws IllegalArgumentException si le fichier n'est pas une sauvegarde Paillasson. */
    fun read(uri: Uri): Backup.Content {
        val input = context.contentResolver.openInputStream(uri) ?: error("Fichier inaccessible")
        return Backup.decode(input.use { it.readBytes().decodeToString() })
    }

    /**
     * Remplace l'accueil et tous les réglages. Un widget dont l'autorisation n'existe plus
     * (autre téléphone, réinstallation) devient « à réactiver ».
     * @return le nombre de widgets à réactiver
     */
    fun apply(content: Backup.Content): Int {
        val awm = AppWidgetManager.getInstance(context)
        val items = store.parseAll(content.layout)
        var toReactivate = 0
        for (item in items) {
            if (item.type != ItemType.WIDGET) continue
            val info = if (item.widgetId >= 0) awm.getAppWidgetInfo(item.widgetId) else null
            if (info == null || info.provider != item.provider) {
                item.widgetId = -1
                toReactivate++
            }
        }
        // Les widgets actuels qui ne font pas partie de la sauvegarde sont libérés.
        val kept = items.filter { it.type == ItemType.WIDGET && it.widgetId >= 0 }.map { it.widgetId }.toSet()
        val host = PaillassonWidgetHost(context.applicationContext)
        store.items
            .filter { it.type == ItemType.WIDGET && it.widgetId >= 0 && it.widgetId !in kept }
            .forEach { host.deleteAppWidgetId(it.widgetId) }

        store.replaceAll(items)
        prefs.importAll(content.prefs)
        return toReactivate
    }
}
