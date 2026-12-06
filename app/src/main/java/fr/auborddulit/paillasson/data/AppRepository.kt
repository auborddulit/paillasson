package fr.auborddulit.paillasson.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import fr.auborddulit.paillasson.core.key
import java.text.Collator
import java.util.Locale

/** Une app lançable (une activité, pour un profil utilisateur). */
class AppEntry(
    val info: LauncherActivityInfo,
    val userSerial: Long,
    /** Nom affiché : celui choisi à la main, sinon celui de l'app. */
    val label: String,
) {
    val component: ComponentName get() = info.componentName
    val user: UserHandle get() = info.user
    val originalLabel: String get() = info.label.toString()

    /** Clé des réglages par app (icône, nom, masquée). */
    val key: String get() = component.key()
}

class AppRepository(private val context: Context) {
    val launcherApps: LauncherApps = context.getSystemService(LauncherApps::class.java)
    val userManager: UserManager = context.getSystemService(UserManager::class.java)

    /**
     * Toutes les apps de tous les profils, triées de A à Z (sans tenir compte des accents),
     * avec les noms choisis à la main ([labels] : clé → nom).
     */
    fun loadAll(labels: Map<String, String> = emptyMap()): List<AppEntry> {
        val collator = Collator.getInstance(Locale.FRENCH).apply { strength = Collator.PRIMARY }
        return userManager.userProfiles.flatMap { user ->
            val serial = userManager.getSerialNumberForUser(user)
            launcherApps.getActivityList(null, user).map {
                AppEntry(it, serial, labels[it.componentName.key()] ?: it.label.toString())
            }
        }
            .filter { it.component.packageName != context.packageName }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    fun serialOf(user: UserHandle): Long = userManager.getSerialNumberForUser(user)

    /** Raccourcis d'app (appui long), comme dans Launcher3. Nécessite d'être le launcher par défaut. */
    fun shortcuts(app: AppEntry): List<ShortcutInfo> {
        return try {
            if (!launcherApps.hasShortcutHostPermission()) return emptyList()
            val query = LauncherApps.ShortcutQuery()
                .setPackage(app.component.packageName)
                .setActivity(app.component)
                .setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST,
                )
            launcherApps.getShortcuts(query, app.user).orEmpty()
                .sortedWith(compareBy<ShortcutInfo>({ if (it.isDeclaredInManifest) 0 else 1 }, { it.rank }))
                .take(MAX_SHORTCUTS)
        } catch (e: Exception) {
            Log.w("Paillasson", "Raccourcis indisponibles", e)
            emptyList()
        }
    }

    // ------------------------------------------------------------------ raccourcis épinglés

    /** Raccourci épinglé par Paillasson, ou null s'il n'existe plus (app désinstallée…). */
    fun pinnedShortcut(packageName: String, id: String, user: UserHandle): ShortcutInfo? = try {
        val query = LauncherApps.ShortcutQuery()
            .setPackage(packageName)
            .setShortcutIds(listOf(id))
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        launcherApps.getShortcuts(query, user)?.firstOrNull()
    } catch (e: Exception) {
        null
    }

    /** Ne garde épinglés, pour ce package, que les raccourcis encore sur l'accueil. */
    fun keepPinned(packageName: String, ids: List<String>, user: UserHandle) {
        try {
            launcherApps.pinShortcuts(packageName, ids, user)
        } catch (e: Exception) {
            Log.w("Paillasson", "Désépinglage impossible", e)
        }
    }

    private companion object {
        const val MAX_SHORTCUTS = 5
    }
}
