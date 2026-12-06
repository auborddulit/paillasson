package fr.auborddulit.paillasson.system

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log

object SystemActions {

    /**
     * Ouvre le volet des notifications : par le service d'accessibilité s'il est actif,
     * sinon par StatusBarManager.expandNotificationsPanel (API cachée, permission EXPAND_STATUS_BAR),
     * comme le font Lawnchair ou Kvaesitso.
     */
    @SuppressLint("WrongConstant", "PrivateApi")
    fun expandNotifications(context: Context) {
        if (LockService.openNotifications()) return
        try {
            val sbm = context.getSystemService("statusbar") ?: return
            sbm.javaClass.getMethod("expandNotificationsPanel").invoke(sbm)
        } catch (e: Exception) {
            Log.w("Paillasson", "Volet des notifications inaccessible", e)
        }
    }
}
