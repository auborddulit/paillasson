package fr.auborddulit.paillasson.pinning

import fr.auborddulit.paillasson.R
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Bundle
import fr.auborddulit.paillasson.core.Cell
import fr.auborddulit.paillasson.core.GridMath
import fr.auborddulit.paillasson.core.key
import fr.auborddulit.paillasson.core.systemToast
import fr.auborddulit.paillasson.data.HomeItem
import fr.auborddulit.paillasson.data.ItemType
import fr.auborddulit.paillasson.data.LayoutStore
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.widgets.PaillassonWidgetHost
import fr.auborddulit.paillasson.widgets.WidgetController

/**
 * « Ajouter à l'écran d'accueil » demandé par une app (raccourci Firefox, contact,
 * conversation, ou widget). Sans fenêtre : l'élément est posé directement dans la
 * première case libre, et on reste dans l'app qui l'a demandé.
 * Accueil verrouillé ou plein : rien n'est ajouté, un message dit pourquoi.
 */
class PinRequestActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var store: LayoutStore
    private var request: LauncherApps.PinItemRequest? = null
    private var widgets: WidgetController? = null
    private var widgetCell: Cell? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        store = LayoutStore.get(this)
        val la = getSystemService(LauncherApps::class.java)
        val req = la.getPinItemRequest(intent)
        if (req == null || !req.isValid) {
            finish()
            return
        }
        request = req
        if (prefs.homeLocked) {
            systemToast(getString(R.string.toast_pin_locked))
            finish()
            return
        }
        when (req.requestType) {
            LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT -> pinShortcut(req)
            LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET -> pinWidget(req, savedInstanceState)
            else -> finish()
        }
    }

    /** Les apps masquées ne prennent pas de place (voir l'accueil). */
    private fun isHidden(item: HomeItem): Boolean =
        item.type == ItemType.APP && item.component?.key() in prefs.hiddenApps()

    private fun pinShortcut(req: LauncherApps.PinItemRequest) {
        val sc = req.shortcutInfo
        val cell = store.firstFree(1, 1, prefs.cols, prefs.rows, ::isHidden)
        when {
            sc == null -> Unit
            cell == null -> systemToast(getString(R.string.toast_home_full))
            req.accept() -> {
                val serial = getSystemService(android.os.UserManager::class.java).getSerialNumberForUser(sc.userHandle)
                store.items += HomeItem(
                    store.nextId(), ItemType.SHORTCUT, cell,
                    userSerial = serial, shortcutPackage = sc.`package`, shortcutId = sc.id,
                )
                store.save()
                systemToast(getString(R.string.toast_pinned, sc.shortLabel ?: ""))
            }
        }
        finish()
    }

    private fun pinWidget(req: LauncherApps.PinItemRequest, state: Bundle?) {
        val info = req.getAppWidgetProviderInfo(this)
        if (info == null) {
            finish()
            return
        }
        // Taille en cases, estimée sur l'écran entier (l'accueil n'est pas affiché ici).
        val metrics = resources.displayMetrics
        val w = GridMath.spanFor(info.minWidth, metrics.widthPixels / prefs.cols.toFloat(), prefs.cols)
        val h = GridMath.spanFor(info.minHeight, metrics.heightPixels / prefs.rows.toFloat(), prefs.rows)
        val cell = store.firstFree(w, h, prefs.cols, prefs.rows, ::isHidden)
        if (cell == null) {
            systemToast(getString(R.string.toast_widget_no_room, w, h))
            finish()
            return
        }
        widgetCell = cell
        val controller = WidgetController(
            this,
            PaillassonWidgetHost(applicationContext),
            onReady = ::placeWidget,
            onCancel = ::finish,
        )
        widgets = controller
        controller.restore(state)
        if (state == null) controller.add(info, configure = false)
    }

    private fun placeWidget(id: Int, info: AppWidgetProviderInfo) {
        val req = request
        val cell = widgetCell
        val extras = Bundle().apply { putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, id) }
        if (req != null && cell != null && req.accept(extras)) {
            store.items += HomeItem(store.nextId(), ItemType.WIDGET, cell, widgetId = id, provider = info.provider)
            store.save()
            systemToast(getString(R.string.toast_widget_pinned))
        } else {
            widgets?.delete(id)
        }
        finish()
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (widgets?.handleResult(requestCode, resultCode, data) != true) {
            super.onActivityResult(requestCode, resultCode, data)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        widgets?.save(outState)
    }
}
