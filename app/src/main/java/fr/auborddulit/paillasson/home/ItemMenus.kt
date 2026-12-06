package fr.auborddulit.paillasson.home

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.view.View
import android.widget.FrameLayout
import android.widget.PopupMenu
import androidx.annotation.DrawableRes
import fr.auborddulit.paillasson.R
import fr.auborddulit.paillasson.core.sized
import fr.auborddulit.paillasson.core.toast
import fr.auborddulit.paillasson.data.AppEntry
import fr.auborddulit.paillasson.data.AppRepository
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.settings.Themes

/** Une ligne de menu : libellé, icône (trait fin, res/drawable/ic_menu_*), action. */
class MenuEntry(val title: String, @DrawableRes val icon: Int, val action: () -> Unit)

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
        val ctx = themed()
        val popup = PopupMenu(ctx, anchor)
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
        val actions = buildList<MenuEntry> {
            if (!onHome && editable) add(MenuEntry("Ajouter à l'accueil", R.drawable.ic_menu_add_home, onAddToHome))
            add(
                MenuEntry("Infos de l'appli", R.drawable.ic_menu_info) {
                    repo.launcherApps.startAppDetailsActivity(app.component, app.user, null, null)
                },
            )
            if (onHome) {
                if (editable) add(MenuEntry("Retirer de l'accueil", R.drawable.ic_menu_remove, onRemove))
            } else {
                add(
                    MenuEntry("Désinstaller", R.drawable.ic_menu_uninstall) {
                        activity.startActivity(
                            Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.component.packageName, null)),
                        )
                    },
                )
            }
        }
        addAll(ctx, popup, actions)
        popup.show()
    }

    /** Menu simple ancré sur une vue. */
    fun show(anchor: View, entries: List<MenuEntry>) {
        val ctx = themed()
        val popup = PopupMenu(ctx, anchor)
        popup.setForceShowIcon(true)
        addAll(ctx, popup, entries)
        popup.show()
    }

    /** Menu à l'endroit touché (appui long sur l'accueil vide). */
    fun showAt(root: FrameLayout, x: Float, y: Float, entries: List<MenuEntry>) {
        val anchor = View(activity)
        root.addView(anchor, FrameLayout.LayoutParams(1, 1).apply {
            leftMargin = x.toInt()
            topMargin = y.toInt()
        })
        anchor.post {
            val ctx = themed()
            val popup = PopupMenu(ctx, anchor)
            popup.setForceShowIcon(true)
            addAll(ctx, popup, entries)
            popup.setOnDismissListener { root.removeView(anchor) }
            popup.show()
        }
    }

    /** Les icônes sont chargées avec le contexte du thème : elles prennent la couleur du texte. */
    private fun addAll(ctx: Context, popup: PopupMenu, entries: List<MenuEntry>) {
        for (e in entries) {
            val item = popup.menu.add(e.title)
            ctx.getDrawable(e.icon)?.let { item.setIcon(it) }
            item.setOnMenuItemClickListener {
                e.action()
                true
            }
        }
    }
}
