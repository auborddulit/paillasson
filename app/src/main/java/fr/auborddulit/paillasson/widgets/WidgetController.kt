package fr.auborddulit.paillasson.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log

/**
 * Ajout d'un widget, dans l'ordre imposé par Android :
 * choix → identifiant → autorisation (bind) → configuration éventuelle → placement.
 */
class WidgetController(
    private val activity: Activity,
    val host: PaillassonWidgetHost,
    private val onReady: (id: Int, info: AppWidgetProviderInfo) -> Unit,
    private val onCancel: () -> Unit = {},
) {
    private val awm = AppWidgetManager.getInstance(activity)
    private var pendingId = -1
    private var pendingInfo: AppWidgetProviderInfo? = null
    private var pendingConfigure = true

    fun infoFor(id: Int): AppWidgetProviderInfo? = awm.getAppWidgetInfo(id)

    fun pick() {
        activity.startActivityForResult(Intent(activity, WidgetPickerActivity::class.java), REQ_PICK)
    }

    /**
     * Ajoute un widget : identifiant, autorisation, puis configuration si [configure]
     * (pas pour un widget épinglé depuis une app : elle s'en charge).
     */
    fun add(info: AppWidgetProviderInfo, configure: Boolean = true) {
        val id = host.allocateAppWidgetId()
        pendingId = id
        pendingInfo = info
        pendingConfigure = configure
        val bound = try {
            awm.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)
        } catch (e: Exception) {
            false
        }
        if (bound) {
            configureOrComplete()
            return
        }
        // Première fois pour ce fournisseur : Android demande l'autorisation.
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
        try {
            activity.startActivityForResult(intent, REQ_BIND)
        } catch (e: Exception) {
            Log.w(TAG, "Autorisation de widget impossible", e)
            cancel()
        }
    }

    private fun configureOrComplete() {
        val info = pendingInfo ?: return
        val optional = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (pendingConfigure && info.configure != null && !optional) {
            try {
                host.startAppWidgetConfigureActivityForResult(activity, pendingId, 0, REQ_CONFIGURE, null)
                return
            } catch (e: Exception) {
                Log.w(TAG, "Configuration du widget impossible", e)
            }
        }
        complete()
    }

    private fun complete() {
        val info = pendingInfo ?: return
        val id = pendingId
        clear()
        onReady(id, info)
    }

    private fun cancel() {
        if (pendingId != -1) host.deleteAppWidgetId(pendingId)
        clear()
        onCancel()
    }

    private fun clear() {
        pendingId = -1
        pendingInfo = null
    }

    /** À appeler depuis onActivityResult ; renvoie true si le résultat concernait les widgets. */
    fun handleResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        when (requestCode) {
            REQ_PICK -> {
                if (resultCode == Activity.RESULT_OK) data?.let { infoFrom(it) }?.let { add(it) }
            }
            REQ_BIND -> if (resultCode == Activity.RESULT_OK) configureOrComplete() else cancel()
            REQ_CONFIGURE -> if (resultCode == Activity.RESULT_OK) complete() else cancel()
            REQ_RECONFIGURE -> Unit
            else -> return false
        }
        return true
    }

    /** Le crayon du cadre de redimensionnement (widgets « reconfigurables », Android 12+). */
    fun reconfigure(id: Int) {
        try {
            host.startAppWidgetConfigureActivityForResult(activity, id, 0, REQ_RECONFIGURE, null)
        } catch (e: Exception) {
            Log.w(TAG, "Reconfiguration impossible", e)
        }
    }

    fun delete(id: Int) = host.deleteAppWidgetId(id)

    fun save(out: Bundle) {
        out.putInt(STATE_ID, pendingId)
        out.putBoolean(STATE_CONFIGURE, pendingConfigure)
        out.putParcelable(STATE_INFO, pendingInfo)
    }

    fun restore(state: Bundle?) {
        state ?: return
        pendingId = state.getInt(STATE_ID, -1)
        pendingConfigure = state.getBoolean(STATE_CONFIGURE, true)
        pendingInfo = if (Build.VERSION.SDK_INT >= 33) {
            state.getParcelable(STATE_INFO, AppWidgetProviderInfo::class.java)
        } else {
            @Suppress("DEPRECATION")
            state.getParcelable(STATE_INFO)
        }
    }

    companion object {
        const val EXTRA_INFO = "provider_info"
        private const val TAG = "Paillasson"
        private const val REQ_PICK = 101
        private const val REQ_BIND = 102
        private const val REQ_CONFIGURE = 103
        private const val REQ_RECONFIGURE = 104
        private const val STATE_ID = "pending_widget_id"
        private const val STATE_INFO = "pending_widget_info"
        private const val STATE_CONFIGURE = "pending_widget_configure"

        fun infoFrom(intent: Intent): AppWidgetProviderInfo? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_INFO, AppWidgetProviderInfo::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_INFO)
        }
    }
}
