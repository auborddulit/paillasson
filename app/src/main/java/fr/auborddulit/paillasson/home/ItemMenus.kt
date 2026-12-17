package fr.auborddulit.paillasson.home

import fr.auborddulit.paillasson.R
import android.app.Activity
import android.content.Context
import android.graphics.Rect
import android.view.View
import android.widget.FrameLayout
import android.widget.PopupMenu
import androidx.annotation.DrawableRes
import fr.auborddulit.paillasson.core.sized
import fr.auborddulit.paillasson.core.toast
import fr.auborddulit.paillasson.data.AppEntry
import fr.auborddulit.paillasson.data.AppRepository
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.settings.Themes

/** Une ligne de menu : libellé, icône (trait fin, res/drawable/ic_menu_*), action. */
class MenuEntry(val title: String, @DrawableRes val icon: Int, val danger: Boolean = false, val action: () -> Unit)

/** Menus d'appui long : sur une app (raccourcis + actions), sur l'accueil vide, etc. */
class ItemMenus(
    private val activity: Activity,
    private val repo: AppRepository,
    private val prefs: Prefs,
) {
    /** Les menus suivent le réglage « Thème » (l'accueil, lui, garde son propre thème). */
    private fun themed(): Context = Themes.wrap(activity, prefs)

    /**
     * Menu d'une app : ses raccourcis (Ouvrir le panier, conversations…), puis [actions]
     * (préparées par l'accueil : elles dépendent de l'endroit et du verrouillage).
     */
    fun showApp(anchor: View, app: AppEntry, actions: List<MenuEntry>) {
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
                    activity.toast(activity.getString(R.string.toast_shortcut_unavailable))
                }
                true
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
            // « Désinstaller » en rouge d'erreur du kit : ce qui ne se défait pas se voit
            val title: CharSequence = if (e.danger) {
                android.text.SpannableString(e.title).apply {
                    setSpan(android.text.style.ForegroundColorSpan(ctx.getColor(io.github.auborddulit.kit.base.R.color.kit_erreur)),
                        0, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            } else {
                e.title
            }
            val item = popup.menu.add(title)
            ctx.getDrawable(e.icon)?.let { item.setIcon(it) }
            if (e.danger) item.iconTintList = android.content.res.ColorStateList.valueOf(ctx.getColor(io.github.auborddulit.kit.base.R.color.kit_erreur))
            item.setOnMenuItemClickListener {
                e.action()
                true
            }
        }
    }
}
