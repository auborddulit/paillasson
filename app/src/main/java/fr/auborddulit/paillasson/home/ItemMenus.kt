package fr.auborddulit.paillasson.home

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.view.View
import android.widget.FrameLayout
import android.widget.PopupMenu
import fr.auborddulit.paillasson.core.sized
import fr.auborddulit.paillasson.core.toast
import fr.auborddulit.paillasson.data.AppEntry
import fr.auborddulit.paillasson.data.AppRepository
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.settings.Themes

/** Menus d'appui long : sur une app (raccourcis + actions), sur l'accueil vide, etc. */
class ItemMenus(
    private val activity: Activity,
    private val repo: AppRepository,
    private val prefs: Prefs,
) {
    /** Les menus suivent le réglage « Thème » (l'accueil, lui, garde son propre thème). */
    private fun themed(): Context = Themes.wrap(activity, prefs)

    /**
     * Menu d'une app : ses raccourcis (Ouvrir le panier, conversations…), puis les actions.
     * [editable] = false (accueil verrouillé) : ni « Ajouter à l'accueil » ni « Retirer ».
     */
    fun showApp(
        anchor: View,
        app: AppEntry,
        onHome: Boolean,
        editable: Boolean,
        onAddToHome: () -> Unit,
        onRemove: () -> Unit,
    ) {
        val popup = PopupMenu(themed(), anchor)
        popup.setForceShowIcon(true)
        val density = activity.resources.displayMetrics.densityDpi
        for (s in repo.shortcuts(app)) {
            val item = popup.menu.add(s.shortLabel ?: s.longLabel ?: s.id)
            repo.launcherApps.getShortcutIconDrawable(s, density)?.let { item.setIcon(it.sized(activity, 24f)) }
            item.setOnMenuItemClickListener {
                val r = Rect()
                anchor.getGlobalVisibleRect(r)
                try {
                    repo.launcherApps.startShortcut(s, r, null)
                } catch (e: Exception) {
                    activity.toast("Raccourci indisponible")
                }
                true
            }
        }
        val actions = buildList<Pair<String, () -> Unit>> {
            if (!onHome && editable) add("Ajouter à l'accueil" to onAddToHome)
            add("Infos de l'appli" to { repo.launcherApps.startAppDetailsActivity(app.component, app.user, null, null) })
            if (onHome) {
                if (editable) add("Retirer de l'accueil" to onRemove)
            } else {
                add(
                    "Désinstaller" to {
                        activity.startActivity(
                            Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.component.packageName, null)),
                        )
                    },
                )
            }
        }
        addAll(popup, actions)
        popup.show()
    }

    /** Menu simple ancré sur une vue. */
    fun show(anchor: View, entries: List<Pair<String, () -> Unit>>) {
        val popup = PopupMenu(themed(), anchor)
        addAll(popup, entries)
        popup.show()
    }

    /** Menu à l'endroit touché (appui long sur l'accueil vide). */
    fun showAt(root: FrameLayout, x: Float, y: Float, entries: List<Pair<String, () -> Unit>>) {
        val anchor = View(activity)
        root.addView(anchor, FrameLayout.LayoutParams(1, 1).apply {
            leftMargin = x.toInt()
            topMargin = y.toInt()
        })
        anchor.post {
            val popup = PopupMenu(themed(), anchor)
            addAll(popup, entries)
            popup.setOnDismissListener { root.removeView(anchor) }
            popup.show()
        }
    }

    private fun addAll(popup: PopupMenu, entries: List<Pair<String, () -> Unit>>) {
        for ((title, action) in entries) {
            popup.menu.add(title).setOnMenuItemClickListener {
                action()
                true
            }
        }
    }
}
