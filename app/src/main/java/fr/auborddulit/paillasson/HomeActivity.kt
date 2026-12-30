package fr.auborddulit.paillasson

import android.app.Activity
import android.app.ActivityOptions
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Insets
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import fr.auborddulit.paillasson.core.Cell
import fr.auborddulit.paillasson.core.GridMath
import fr.auborddulit.paillasson.core.dp
import fr.auborddulit.paillasson.core.key
import fr.auborddulit.paillasson.core.toast
import fr.auborddulit.paillasson.data.AppEntry
import fr.auborddulit.paillasson.data.AppRepository
import fr.auborddulit.paillasson.data.HomeItem
import fr.auborddulit.paillasson.data.ItemType
import fr.auborddulit.paillasson.data.LayoutStore
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.data.UsageScores
import fr.auborddulit.paillasson.drawer.DrawerEffect
import fr.auborddulit.paillasson.drawer.DrawerView
import fr.auborddulit.paillasson.home.AppIconView
import fr.auborddulit.paillasson.home.ItemMenus
import fr.auborddulit.paillasson.home.MenuEntry
import fr.auborddulit.paillasson.home.WorkspaceView
import fr.auborddulit.paillasson.icons.DatedIcons
import fr.auborddulit.paillasson.icons.EditAppActivity
import fr.auborddulit.paillasson.icons.IconProvider
import fr.auborddulit.paillasson.settings.SettingsActivity
import fr.auborddulit.paillasson.settings.Themes
import fr.auborddulit.paillasson.system.LockService
import fr.auborddulit.paillasson.system.SystemActions
import fr.auborddulit.paillasson.widgets.PaillassonWidgetHost
import fr.auborddulit.paillasson.widgets.PaillassonWidgetView
import fr.auborddulit.paillasson.widgets.ResizeOverlay
import fr.auborddulit.paillasson.widgets.WidgetController
import fr.auborddulit.paillasson.widgets.WidgetPlaceholderView
import fr.auborddulit.paillasson.widgets.WidgetsPanel
import java.time.ZonedDateTime
import java.util.function.Consumer
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * L'écran d'accueil. Cette activité relie les modules entre eux (grille, tiroir, widgets,
 * menus) ; la logique est dans les dossiers home/, drawer/, widgets/, icons/, data/.
 */
class HomeActivity : Activity(), WorkspaceView.Callbacks {

    private lateinit var prefs: Prefs
    private lateinit var store: LayoutStore
    private lateinit var repo: AppRepository
    private lateinit var icons: IconProvider
    private lateinit var widgets: WidgetController
    private lateinit var menus: ItemMenus

    private lateinit var root: FrameLayout
    private lateinit var workspace: WorkspaceView
    private lateinit var drawer: DrawerView
    private var resize: ResizeOverlay? = null
    private var panel: WidgetsPanel? = null
    private var panelTheme: String? = null
    private var lastInsets: Insets? = null

    /** Widget en attente d'autorisation : case visée (glissé) ou élément à réactiver. */
    private var pendingCell: Cell? = null
    private var pendingReplaceId = -1L

    /** Widget glissé depuis le panneau (pas encore ajouté). */
    private var draggedWidget: AppWidgetProviderInfo? = null

    private var apps: List<AppEntry> = emptyList()
    private var appliedVersion = Long.MIN_VALUE
    private var appliedRevision = Long.MIN_VALUE
    private var hidden: Set<String> = emptySet()
    private val widgetViews = HashMap<Int, PaillassonWidgetView>()

    // Mise en avant des apps les plus ouvertes : ouvertures comptées depuis le tiroir.
    private lateinit var usage: UsageScores

    // Fond du tiroir (réglage « Fond ») : effet appliqué à l'accueil selon la position du tiroir.
    private var drawerBgMode = Prefs.DRAWER_BG_COLOR
    private var drawerBlurPx = 0f
    private var windowBlurAllowed = false
    private var appliedWindowBlur = 0
    private var appliedViewBlur = 0
    private val windowBlurListener = Consumer<Boolean> { allowed ->
        windowBlurAllowed = allowed
        applyDrawerBackdrop(drawer.progress)
    }

    // Icônes datées (calendriers) : au changement de jour, elles montrent le nouveau numéro.
    private val dayHandler = Handler(Looper.getMainLooper())
    private val dayTick = Runnable { checkDay() }
    private val dayReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = checkDay()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT < 35) {
            // Android 15+ (targetSdk 35) est déjà bord à bord.
            @Suppress("DEPRECATION")
            window.setDecorFitsSystemWindows(false)
        }

        prefs = Prefs(this)
        // Mode clair ou sombre des menus et réglages (réglage « Thème »), demandé une fois à Android
        Themes.applyNightMode(this, prefs)
        repo = AppRepository(this)
        icons = IconProvider(this, prefs)
        store = LayoutStore.get(this)
        widgets = WidgetController(
            this,
            PaillassonWidgetHost(applicationContext),
            onReady = ::placeWidget,
            onCancel = {
                pendingCell = null
                pendingReplaceId = -1L
            },
        )
        widgets.restore(savedInstanceState)
        savedInstanceState?.let { state ->
            pendingReplaceId = state.getLong(STATE_REPLACE, -1L)
            state.getIntArray(STATE_CELL)?.takeIf { it.size == 4 }?.let { pendingCell = Cell(it[0], it[1], it[2], it[3]) }
        }
        menus = ItemMenus(this, repo, prefs)
        usage = UsageScores(this)

        root = FrameLayout(this)
        workspace = WorkspaceView(this, this)
        drawer = DrawerView(this, icons, drawerActions)
        drawer.onProgress = ::applyDrawerBackdrop
        root.addView(workspace, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(drawer, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)

        root.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            workspace.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            drawer.setInsets(bars)
            panel?.setInsets(bars)
            lastInsets = bars
            resize?.let { overlay -> overlay.post { overlay.sync() } }
            insets
        }

        firstRun()
        repo.launcherApps.registerCallback(appsCallback, Handler(Looper.getMainLooper()))
    }

    /** Premier lancement : pack Arcticons s'il est installé, bouton tiroir en bas à droite. */
    private fun firstRun() {
        if (prefs.firstRunDone) return
        if (prefs.iconPack == null) {
            prefs.iconPack = if (isInstalled(ARCTICONS)) ARCTICONS else ""
        }
        if (store.items.isEmpty()) {
            store.items += HomeItem(store.nextId(), ItemType.DRAWER, Cell(prefs.cols - 1, prefs.rows - 1, 1, 1))
            store.save()
        }
        prefs.firstRunDone = true
    }

    private fun isInstalled(pkg: String): Boolean = try {
        packageManager.getPackageInfo(pkg, 0)
        true
    } catch (e: Exception) {
        false
    }

    override fun onStart() {
        super.onStart()
        // Le téléphone peut couper le flou des fenêtres (économie d'énergie…) : appelé tout de suite, puis à chaque changement.
        windowManager.addCrossWindowBlurEnabledListener(windowBlurListener)
        try {
            widgets.host.startListening()
        } catch (e: Exception) {
            // Rare (TransactionTooLarge…) : les widgets se mettront à jour au prochain retour.
        }
        // Date, heure ou fuseau changés pendant que l'accueil est affiché.
        val dayChanges = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(dayReceiver, dayChanges, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(dayReceiver, dayChanges)
        }
        // Le jour a pu changer pendant que l'accueil était caché.
        checkDay()
    }

    override fun onResume() {
        super.onResume()
        if (prefs.version != appliedVersion) {
            appliedVersion = prefs.version
            applyPrefs()
        } else if (store.revision != appliedRevision) {
            // Élément ajouté ailleurs (raccourci ou widget épinglé depuis une app).
            rebuildWorkspace()
        }
        applyEmphasis()
        // Une seule page : fond d'écran centré.
        workspace.post {
            workspace.windowToken?.let { token ->
                try {
                    WallpaperManager.getInstance(this).setWallpaperOffsets(token, 0.5f, 0.5f)
                } catch (e: Exception) {
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(dayReceiver)
        dayHandler.removeCallbacks(dayTick)
        windowManager.removeCrossWindowBlurEnabledListener(windowBlurListener)
        try {
            widgets.host.stopListening()
        } catch (e: Exception) {
        }
        exitResize()
        drawer.close(animated = false)
        panel?.close()
    }

    override fun onDestroy() {
        repo.launcherApps.unregisterCallback(appsCallback)
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Bouton Accueil alors qu'on est déjà sur l'accueil.
        if (intent.action == Intent.ACTION_MAIN) {
            exitResize()
            panel?.close()
            if (drawer.isOpen) drawer.close(animated = true)
        }
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        // Un launcher ne se ferme jamais : Retour ferme seulement le tiroir ou le cadre.
        when {
            resize != null -> exitResize()
            panel?.isOpen == true -> panel?.close()
            drawer.isOpen -> drawer.close(animated = true)
        }
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!widgets.handleResult(requestCode, resultCode, data)) {
            super.onActivityResult(requestCode, resultCode, data)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        widgets.save(outState)
        outState.putLong(STATE_REPLACE, pendingReplaceId)
        pendingCell?.let { outState.putIntArray(STATE_CELL, intArrayOf(it.x, it.y, it.w, it.h)) }
    }

    // ------------------------------------------------------------------ construction

    private fun applyPrefs() {
        icons.reload()
        workspace.cols = prefs.cols
        workspace.rows = prefs.rows
        drawer.configure(
            cols = prefs.drawerCols,
            iconScale = prefs.drawerIconScale / 100f,
            showLabels = prefs.drawerLabels,
            labelSizeSp = prefs.drawerLabelSize.toFloat(),
            rowHeight = prefs.drawerRowHeight / 100f,
            onePage = prefs.drawerOnePage,
            bgColor = prefs.drawerBgColor,
            opacityPercent = prefs.drawerBgOpacity,
            withBackground = prefs.drawerBgMode != Prefs.DRAWER_BG_WALLPAPER,
            effect = DrawerEffect.of(prefs.drawerEffect),
        )
        drawerBgMode = prefs.drawerBgMode
        drawerBlurPx = prefs.drawerBlur / 100f * dp(MAX_BLUR_DP)
        applyDrawerBackdrop(drawer.progress)
        reloadApps()
    }

    private fun reloadApps() {
        hidden = prefs.hiddenApps()
        apps = repo.loadAll(prefs.labels())
        drawer.setApps(apps.filter { it.key !in hidden })
        applyEmphasis()
        rebuildWorkspace()
    }

    /** Met les icônes datées au jour d'aujourd'hui, puis se donne rendez-vous à minuit. */
    private fun checkDay() {
        if (icons.refreshDay()) {
            for (item in store.items) {
                if (item.type != ItemType.APP) continue
                val view = viewFor(item) as? AppIconView ?: continue
                findApp(item)?.let { view.icon = icons.icon(it) }
            }
            drawer.refreshIcons()
        }
        dayHandler.removeCallbacks(dayTick)
        dayHandler.postDelayed(dayTick, DatedIcons.millisToNextDay(ZonedDateTime.now()) + DAY_MARGIN_MS)
    }

    /** Opacité de chaque app du tiroir selon son palier ; toutes nettes sans le réglage. */
    private fun applyEmphasis() {
        if (!prefs.drawerEmphasis) {
            drawer.setEmphasis(null)
            return
        }
        val scores = usage.scores()
        val shown = apps.filter { it.key !in hidden }
        val now = System.currentTimeMillis()
        val fresh = shown.filter { now - it.info.firstInstallTime < UsageScores.NEW_APP_MS }.map { it.component.packageName }.toSet()
        val fade = prefs.drawerEmphasisFade / 100f
        drawer.setEmphasis(
            UsageScores.tiers(shown.map { it.component.packageName }, scores, fresh).mapValues { (_, level) -> 1f - fade * (1f - level) },
        )
    }

    /** Une app masquée disparaît aussi de l'accueil ; sa case n'est pas comptée comme prise. */
    private fun isHidden(item: HomeItem): Boolean =
        item.type == ItemType.APP && item.component?.key() in hidden

    /** Applique tout de suite un réglage changé depuis l'accueil (masquer une app…). */
    private fun applyNow() {
        appliedVersion = prefs.version
        applyPrefs()
    }

    private fun rebuildWorkspace() {
        exitResize()
        workspace.removeAllViews()
        val cols = prefs.cols
        val rows = prefs.rows
        val placed = ArrayList<Cell>()
        var moved = false
        for (item in store.items) {
            if (isHidden(item)) continue
            var cell = item.cell
            // Après un changement de grille, un élément qui ne rentre plus est replacé.
            if (!GridMath.isFree(cell, placed, cols, rows)) {
                cell = GridMath.findFree(min(cell.w, cols), min(cell.h, rows), placed, cols, rows) ?: continue
                item.cell = cell
                moved = true
            }
            val view = createView(item) ?: continue
            view.tag = item.id
            workspace.addView(view, WorkspaceView.LP(cell))
            placed += cell
        }
        if (moved) store.save()
        appliedRevision = store.revision
    }

    private fun createView(item: HomeItem): View? {
        val locked = prefs.homeLocked
        return when (item.type) {
            ItemType.APP -> findApp(item)?.let { app ->
                homeIcon().apply {
                    icon = icons.icon(app)
                    label = app.label
                    setOnClickListener { launch(app, this) }
                    setOnLongClickListener {
                        // Verrouillé : pas de déplacement, seulement le menu de l'app.
                        if (locked) {
                            menus.showApp(this, app, appActions(app, item))
                        } else {
                            workspace.startDrag(this, item, lastDownX, lastDownY)
                        }
                        true
                    }
                }
            }
            ItemType.DRAWER -> homeIcon().apply {
                icon = getDrawable(R.drawable.ic_drawer_button)
                label = getString(R.string.drawer_button)
                setOnClickListener { openDrawer() }
                setOnLongClickListener {
                    if (!locked) workspace.startDrag(this, item, lastDownX, lastDownY)
                    true
                }
            }
            ItemType.SHORTCUT -> shortcutFor(item)?.let { sc ->
                homeIcon().apply {
                    icon = icons.shortcutIcon(sc) ?: getDrawable(android.R.drawable.sym_def_app_icon)
                    label = (sc.shortLabel ?: sc.longLabel ?: "").toString()
                    setOnClickListener { launchShortcut(sc, this) }
                    setOnLongClickListener {
                        if (!locked) workspace.startDrag(this, item, lastDownX, lastDownY)
                        true
                    }
                }
            }
            ItemType.WIDGET -> (if (item.widgetId >= 0) widgets.infoFor(item.widgetId) else null)?.let { info ->
                val view = widgetViews.getOrPut(item.widgetId) {
                    widgets.host.createView(this, item.widgetId, info) as PaillassonWidgetView
                }
                (view.parent as? ViewGroup)?.removeView(view)
                view.fullWidth = prefs.fullWidthWidgets
                view.onLongPress = null
                if (!locked) view.onLongPress = { v, x, y -> workspace.startDrag(v, item, x, y) }
                view
            } ?: placeholderFor(item, locked)
        }
    }

    /** Widget sans autorisation (restauré) : cadre « Touche pour réactiver », à la même place. */
    private fun placeholderFor(item: HomeItem, locked: Boolean): View {
        val label = item.provider?.packageName?.let { pkg ->
            try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
                pkg
            }
        } ?: getString(R.string.widget_generic)
        return WidgetPlaceholderView(this, label).apply {
            setOnClickListener { reactivate(item) }
            setOnLongClickListener {
                if (!locked) workspace.startDrag(this, item, lastDownX, lastDownY)
                true
            }
        }
    }

    private fun reactivate(item: HomeItem) {
        val provider = item.provider
        val awm = AppWidgetManager.getInstance(this)
        val info = provider?.let { p ->
            repo.userManager.userProfiles.flatMap { awm.getInstalledProvidersForProfile(it) }.firstOrNull { it.provider == p }
        }
        if (info == null) {
            toast(getString(R.string.toast_widget_app_missing))
            return
        }
        pendingReplaceId = item.id
        pendingCell = null
        widgets.add(info)
    }

    /** Icône de l'accueil avec les réglages d'affichage (taille, libellé). */
    private fun homeIcon() = AppIconView(this).apply {
        iconFraction = prefs.iconScale / 100f
        showLabel = prefs.homeLabels
        labelSizeSp = prefs.homeLabelSize.toFloat()
    }

    private fun shortcutFor(item: HomeItem): ShortcutInfo? {
        val pkg = item.shortcutPackage ?: return null
        val id = item.shortcutId ?: return null
        val user = repo.userManager.getUserForSerialNumber(item.userSerial) ?: return null
        return repo.pinnedShortcut(pkg, id, user)
    }

    private fun findApp(item: HomeItem): AppEntry? =
        apps.firstOrNull { it.component == item.component && it.userSerial == item.userSerial }

    private fun viewFor(item: HomeItem): View? {
        for (i in 0 until workspace.childCount) {
            val v = workspace.getChildAt(i)
            if (v.tag == item.id) return v
        }
        return null
    }

    // ------------------------------------------------------------------ actions

    /** Lance [app] ; false si Android a refusé. */
    private fun launch(app: AppEntry, view: View): Boolean {
        val bounds = Rect()
        view.getGlobalVisibleRect(bounds)
        val opts = ActivityOptions.makeScaleUpAnimation(view, 0, 0, view.width, view.height).toBundle()
        return try {
            repo.launcherApps.startMainActivity(app.component, app.user, bounds, opts)
            true
        } catch (e: Exception) {
            toast(getString(R.string.toast_cannot_open, app.label))
            false
        }
    }

    private fun launchShortcut(sc: ShortcutInfo, view: View) {
        if (!sc.isEnabled) {
            toast(sc.disabledMessage?.toString() ?: getString(R.string.toast_shortcut_disabled))
            return
        }
        val bounds = Rect()
        view.getGlobalVisibleRect(bounds)
        val opts = ActivityOptions.makeScaleUpAnimation(view, 0, 0, view.width, view.height).toBundle()
        try {
            repo.launcherApps.startShortcut(sc, bounds, opts)
        } catch (e: Exception) {
            toast(getString(R.string.toast_shortcut_unavailable))
        }
    }

    /**
     * Actions du menu d'une app, selon l'endroit ([item] : sur l'accueil, null : dans le tiroir)
     * et le verrouillage de l'accueil.
     */
    private fun appActions(app: AppEntry, item: HomeItem?): List<MenuEntry> = buildList {
        val editable = !prefs.homeLocked
        if (item == null && editable) add(MenuEntry(getString(R.string.menu_add_home), R.drawable.ic_menu_add_home) { addToHome(app) })
        add(MenuEntry(getString(R.string.menu_edit), R.drawable.ic_menu_edit) { EditAppActivity.open(this@HomeActivity, app) })
        if (item == null || editable) add(MenuEntry(getString(R.string.menu_hide), R.drawable.ic_menu_hide) { hideApp(app) })
        add(
            MenuEntry(getString(R.string.menu_app_info), R.drawable.ic_menu_info) {
                repo.launcherApps.startAppDetailsActivity(app.component, app.user, null, null)
            },
        )
        if (item != null) {
            if (editable) add(MenuEntry(getString(R.string.menu_remove), R.drawable.ic_menu_remove) { removeItem(item) })
        } else {
            add(
                MenuEntry(getString(R.string.menu_uninstall), R.drawable.ic_menu_uninstall, danger = true) {
                    startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.component.packageName, null)))
                },
            )
        }
    }

    private fun hideApp(app: AppEntry) {
        prefs.setHidden(app.key, true)
        applyNow()
        fr.auborddulit.paillasson.kit.Bandeau.show(
            this,
            getString(R.string.toast_app_hidden, app.label),
            getString(io.github.auborddulit.kit.base.R.string.kit_annuler),
        ) {
            prefs.setHidden(app.key, false)
            applyNow()
        }
    }

    /**
     * Ce qu'on voit derrière le tiroir, selon sa position [p] (0 = fermé, 1 = ouvert) :
     * Fond d'écran : l'accueil s'efface. Flouté : l'accueil (dans cette fenêtre) et le fond d'écran
     * (derrière la fenêtre) se floutent. Couleur : rien, l'accueil reste visible sous le fond du tiroir.
     * L'accueil n'est jamais rendu invisible : il doit recevoir le glisser d'une app depuis le tiroir.
     */
    private fun applyDrawerBackdrop(p: Float) {
        workspace.alpha = if (drawerBgMode == Prefs.DRAWER_BG_WALLPAPER) 1f - p else 1f
        val radius = if (drawerBgMode == Prefs.DRAWER_BG_BLUR) (drawerBlurPx * p).roundToInt() else 0
        if (radius != appliedViewBlur) {
            appliedViewBlur = radius
            workspace.setRenderEffect(
                if (radius > 0) RenderEffect.createBlurEffect(radius.toFloat(), radius.toFloat(), Shader.TileMode.DECAL) else null,
            )
        }
        val windowRadius = if (windowBlurAllowed) radius else 0
        if (windowRadius != appliedWindowBlur) {
            appliedWindowBlur = windowRadius
            val lp = window.attributes
            lp.flags = if (windowRadius > 0) {
                lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            } else {
                lp.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            }
            lp.blurBehindRadius = windowRadius
            window.attributes = lp
        }
    }

    private fun openDrawer() {
        exitResize()
        drawer.open()
    }

    private fun addItem(item: HomeItem) {
        store.items += item
        store.save()
        rebuildWorkspace()
    }

    private fun occupied(except: HomeItem? = null): List<Cell> =
        store.items.filter { it !== except && !isHidden(it) }.map { it.cell }

    private fun addToHome(app: AppEntry) {
        val cell = GridMath.findFree(1, 1, occupied(), prefs.cols, prefs.rows)
        if (cell == null) {
            toast(getString(R.string.toast_home_full))
            return
        }
        addItem(HomeItem(store.nextId(), ItemType.APP, cell, app.component, app.userSerial))
        drawer.close(animated = true)
    }

    private fun addDrawerButton(at: Cell) {
        val cell = at.takeIf { GridMath.isFree(it, occupied(), prefs.cols, prefs.rows) }
            ?: GridMath.findFree(1, 1, occupied(), prefs.cols, prefs.rows)
        if (cell == null) {
            toast(getString(R.string.toast_home_full))
            return
        }
        addItem(HomeItem(store.nextId(), ItemType.DRAWER, cell))
    }

    /**
     * Appelé quand un widget est autorisé et configuré : il réactive un widget restauré,
     * ou prend la case visée en le glissant, sinon la première place libre.
     */
    private fun placeWidget(id: Int, info: AppWidgetProviderInfo) {
        val replace = store.items.firstOrNull { it.id == pendingReplaceId && it.type == ItemType.WIDGET }
        pendingReplaceId = -1L
        if (replace != null) {
            widgetViews.remove(replace.widgetId)
            replace.widgetId = id
            store.save()
            rebuildWorkspace()
            return
        }
        val aimed = pendingCell?.takeIf { GridMath.isFree(it, occupied(), prefs.cols, prefs.rows) }
        pendingCell = null
        if (aimed != null) {
            addItem(HomeItem(store.nextId(), ItemType.WIDGET, aimed, widgetId = id, provider = info.provider))
            return
        }
        val cw = workspace.cellW.takeIf { it > 0f } ?: (resources.displayMetrics.widthPixels / prefs.cols.toFloat())
        val ch = workspace.cellH.takeIf { it > 0f } ?: (resources.displayMetrics.heightPixels / prefs.rows.toFloat())
        val w = GridMath.spanFor(info.minWidth, cw, prefs.cols)
        val h = GridMath.spanFor(info.minHeight, ch, prefs.rows)
        val cell = GridMath.findFree(w, h, occupied(), prefs.cols, prefs.rows)
        if (cell == null) {
            widgets.delete(id)
            toast(getString(R.string.toast_widget_no_room, w, h))
            return
        }
        addItem(HomeItem(store.nextId(), ItemType.WIDGET, cell, widgetId = id, provider = info.provider))
    }

    private fun removeItem(item: HomeItem) {
        exitResize()
        if (item.type == ItemType.WIDGET && item.widgetId >= 0) {
            widgets.delete(item.widgetId)
            widgetViews.remove(item.widgetId)
        }
        store.items.remove(item)
        store.save()
        if (item.type == ItemType.SHORTCUT) unpinIfUnused(item)
        rebuildWorkspace()
    }

    /** Désépingle un raccourci retiré, s'il n'est plus nulle part sur l'accueil. */
    private fun unpinIfUnused(removed: HomeItem) {
        val pkg = removed.shortcutPackage ?: return
        val user = repo.userManager.getUserForSerialNumber(removed.userSerial) ?: return
        val keep = store.items
            .filter { it.type == ItemType.SHORTCUT && it.shortcutPackage == pkg && it.userSerial == removed.userSerial }
            .mapNotNull { it.shortcutId }
            .distinct()
        repo.keepPinned(pkg, keep, user)
    }

    private fun moveItem(item: HomeItem, target: Cell): Boolean {
        if (!GridMath.isFree(target, occupied(except = item), prefs.cols, prefs.rows)) return false
        item.cell = target
        (viewFor(item)?.layoutParams as? WorkspaceView.LP)?.cell = target
        store.save()
        appliedRevision = store.revision
        workspace.requestLayout()
        return true
    }

    // ------------------------------------------------------------------ cadre de redimensionnement

    private fun enterResize(item: HomeItem) {
        exitResize()
        val overlay = ResizeOverlay(this, workspace, item, widgets.infoFor(item.widgetId), resizeListener)
        root.addView(overlay, FrameLayout.LayoutParams(MATCH, MATCH))
        resize = overlay
    }

    private fun exitResize() {
        resize?.let { root.removeView(it) }
        resize = null
    }

    private val resizeListener = object : ResizeOverlay.Listener {
        override fun onResizeCommit(item: HomeItem, cell: Cell): Boolean = moveItem(item, cell)
        override fun onReconfigure(item: HomeItem) = widgets.reconfigure(item.widgetId)
        override fun onRemove(item: HomeItem) = removeItem(item)
        override fun onDismiss() = exitResize()
    }

    // ------------------------------------------------------------------ gestes de l'accueil

    override fun onSwipeUp() = openDrawer()

    override fun onSwipeDown() = SystemActions.expandNotifications(this)

    override fun onDoubleTap() {
        if (!LockService.lock()) {
            toast(getString(R.string.toast_enable_lock))
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    override fun onEmptyLongPress(x: Float, y: Float) {
        val cell = workspace.cellAt(x, y)
        val wallpaper = MenuEntry(getString(R.string.menu_wallpaper), R.drawable.ic_menu_wallpaper) {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), getString(R.string.menu_wallpaper)))
        }
        val settings = MenuEntry(getString(R.string.menu_settings), R.drawable.ic_menu_settings) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        val entries = if (prefs.homeLocked) {
            listOf(
                MenuEntry(getString(R.string.menu_unlock_home), R.drawable.ic_menu_unlock) { setLocked(false) },
                wallpaper,
                settings,
            )
        } else {
            listOf(
                MenuEntry(getString(R.string.menu_add_widget), R.drawable.ic_menu_widget) { openWidgets() },
                MenuEntry(getString(R.string.menu_add_drawer_button), R.drawable.ic_menu_drawer) { addDrawerButton(cell) },
                MenuEntry(getString(R.string.menu_lock_home), R.drawable.ic_menu_lock) { setLocked(true) },
                wallpaper,
                settings,
            )
        }
        menus.showAt(root, x, y, entries)
    }

    private fun setLocked(locked: Boolean) {
        prefs.homeLocked = locked
        appliedVersion = prefs.version
        rebuildWorkspace()
        toast(getString(if (locked) R.string.toast_home_locked else R.string.toast_home_unlocked))
    }

    override fun onEmptyTap(rawX: Float, rawY: Float) {
        // Transmis au fond d'écran animé (certains réagissent au toucher).
        try {
            WallpaperManager.getInstance(this).sendWallpaperCommand(
                workspace.windowToken, WallpaperManager.COMMAND_TAP, rawX.toInt(), rawY.toInt(), 0, null,
            )
        } catch (e: Exception) {
        }
    }

    override fun onItemDropped(drag: WorkspaceView.DragInfo, target: Cell, moved: Boolean) {
        if (drag.isNew) {
            dropNew(drag, target, moved)
            return
        }
        drag.view.visibility = View.VISIBLE
        val item = drag.item
        if (moved) {
            moveItem(item, target)
            return
        }
        // Appui long sans bouger : menu de l'élément (ou cadre pour un widget).
        when (item.type) {
            ItemType.APP -> findApp(item)?.let { app -> menus.showApp(drag.view, app, appActions(app, item)) }
            ItemType.SHORTCUT -> menus.show(
                drag.view,
                listOf(MenuEntry(getString(R.string.menu_remove), R.drawable.ic_menu_remove) { removeItem(item) }),
            )
            ItemType.WIDGET -> if (item.widgetId >= 0 && widgets.infoFor(item.widgetId) != null) {
                enterResize(item)
            } else {
                menus.show(
                    drag.view,
                    listOf(
                        MenuEntry(getString(R.string.menu_reactivate), R.drawable.ic_menu_widget) { reactivate(item) },
                        MenuEntry(getString(R.string.menu_remove), R.drawable.ic_menu_remove) { removeItem(item) },
                    ),
                )
            }
            ItemType.DRAWER -> menus.show(
                drag.view,
                listOf(MenuEntry(getString(R.string.menu_remove), R.drawable.ic_menu_remove) { removeItem(item) }),
            )
        }
    }

    override fun onDragMovedAway(drag: WorkspaceView.DragInfo) {
        // L'élément vient du tiroir ou du panneau : on les ferme pour voir l'accueil.
        if (!drag.isNew) return
        drawer.close(animated = true)
        panel?.close()
    }

    /** Élément nouveau lâché sur l'accueil (venu du tiroir ou du panneau des widgets). */
    private fun dropNew(drag: WorkspaceView.DragInfo, target: Cell, moved: Boolean) {
        val item = drag.item
        if (!moved) {
            // Appui long sans bouger dans le tiroir : le menu de l'app, comme avant.
            if (item.type == ItemType.APP) findApp(item)?.let { menus.showApp(drag.view, it, appActions(it, null)) }
            return
        }
        if (!GridMath.isFree(target, occupied(), prefs.cols, prefs.rows)) {
            toast(getString(R.string.toast_no_room_here))
            return
        }
        when (item.type) {
            ItemType.APP -> addItem(HomeItem(store.nextId(), ItemType.APP, target, item.component, item.userSerial))
            ItemType.WIDGET -> draggedWidget?.let { info ->
                pendingCell = target
                pendingReplaceId = -1L
                widgets.add(info)
            }
            else -> Unit
        }
        draggedWidget = null
    }

    // ------------------------------------------------------------------ panneau des widgets

    private fun openWidgets() {
        exitResize()
        // Recréé si le thème a changé depuis la dernière ouverture.
        if (panel == null || panelTheme != prefs.theme + prefs.accent) {
            panel?.let { root.removeView(it) }
            val p = WidgetsPanel(Themes.wrap(this, prefs), panelActions)
            root.addView(p, FrameLayout.LayoutParams(MATCH, MATCH))
            lastInsets?.let { p.setInsets(it) }
            panel = p
            panelTheme = prefs.theme + prefs.accent
        }
        panel?.open()
    }

    private val panelActions = object : WidgetsPanel.Actions {
        override fun onPick(info: AppWidgetProviderInfo) {
            panel?.close()
            pendingCell = null
            pendingReplaceId = -1L
            widgets.add(info)
        }

        override fun startDrag(info: AppWidgetProviderInfo, view: ImageView, preview: Drawable?): Boolean {
            if (prefs.homeLocked) return false
            val w = GridMath.spanFor(info.minWidth, workspace.cellW, prefs.cols)
            val h = GridMath.spanFor(info.minHeight, workspace.cellH, prefs.rows)
            draggedWidget = info
            val item = HomeItem(NEW_ITEM, ItemType.WIDGET, Cell(0, 0, w, h), provider = info.provider)
            workspace.startNewDrag(view, item, preview, 1f)
            return true
        }
    }

    // ------------------------------------------------------------------ tiroir

    private val drawerActions = object : DrawerView.Actions {
        override fun launch(app: AppEntry, view: AppIconView) {
            // Seules les ouvertures depuis le tiroir comptent pour la mise en avant (l'accueil, non).
            if (this@HomeActivity.launch(app, view)) usage.record(app.component.packageName)
        }

        override fun showMenu(app: AppEntry, view: AppIconView) = menus.showApp(view, app, appActions(app, null))

        override fun startDrag(app: AppEntry, view: AppIconView): Boolean {
            if (prefs.homeLocked) return false
            val item = HomeItem(NEW_ITEM, ItemType.APP, Cell(0, 0, 1, 1), app.component, app.userSerial)
            workspace.startNewDrag(view, item, icons.icon(app), prefs.iconScale / 100f)
            return true
        }
    }

    // ------------------------------------------------------------------ apps installées / retirées

    private val appsCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            val serial = repo.serialOf(user)
            val removed = store.items.removeAll {
                it.userSerial == serial &&
                    (
                        (it.type == ItemType.APP && it.component?.packageName == packageName) ||
                            (it.type == ItemType.SHORTCUT && it.shortcutPackage == packageName)
                        )
            }
            if (removed) store.save()
            refresh(packageName)
        }

        override fun onPackageAdded(packageName: String, user: UserHandle) {
            refresh(packageName)
            if (prefs.autoAddApps && !prefs.homeLocked) autoAdd(packageName, repo.serialOf(user))
        }

        override fun onPackageChanged(packageName: String, user: UserHandle) = refresh(packageName)

        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            refresh(null)

        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            refresh(null)
    }

    /** Pose les activités d'une app nouvellement installée dans les premières cases libres. */
    private fun autoAdd(packageName: String, serial: Long) {
        var added = false
        for (app in apps) {
            if (app.component.packageName != packageName || app.userSerial != serial) continue
            if (store.items.any { it.type == ItemType.APP && it.component == app.component && it.userSerial == serial }) continue
            val cell = GridMath.findFree(1, 1, occupied(), prefs.cols, prefs.rows) ?: break
            store.items += HomeItem(store.nextId(), ItemType.APP, cell, app.component, serial)
            added = true
        }
        if (added) {
            store.save()
            rebuildWorkspace()
        }
    }

    private fun refresh(packageName: String?) {
        // Mise à jour de l'un des packs d'icônes lui-même : tout recharger.
        if (packageName != null && icons.usesPack(packageName)) icons.reload() else icons.invalidate(packageName)
        reloadApps()
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

        /** Flou le plus fort (curseur à 100 %), en dp. */
        const val MAX_BLUR_DP = 48f
        const val ARCTICONS = "com.donnnno.arcticons"

        /** Petit délai après minuit, pour être sûr d'être passé au jour suivant. */
        const val DAY_MARGIN_MS = 500L
        const val NEW_ITEM = -1L
        const val STATE_CELL = "pending_widget_cell"
        const val STATE_REPLACE = "pending_widget_replace"
    }
}
