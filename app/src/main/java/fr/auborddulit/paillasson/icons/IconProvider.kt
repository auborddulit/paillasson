package fr.auborddulit.paillasson.icons

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.util.Log
import android.util.LruCache
import fr.auborddulit.paillasson.core.key
import fr.auborddulit.paillasson.data.AppEntry
import fr.auborddulit.paillasson.data.Prefs
import java.io.File
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * Icônes des apps : icônes choisies à la main, sinon pack d'icônes (format ADW/Nova, comme Arcticons),
 * sinon pack d'appoint (Trait d'Union par exemple), sinon icône système (en monochrome si demandé et disponible).
 *
 * Les Drawable du cache sont partagés : les vues fixent leurs bornes juste avant de dessiner.
 */
class IconProvider(private val context: Context, private val prefs: Prefs) {
    private val pm: PackageManager = context.packageManager
    private val cache = LruCache<String, Drawable>(512)

    var packName: String = ""
        private set
    private var packRes: Resources? = null
    private var appFilter: Map<String, String> = emptyMap()
    private var appFilterByPackage: Map<String, String> = emptyMap()
    private var overrides: Map<String, String> = emptyMap()

    /** Pack d'appoint : seulement pour les apps absentes du premier pack. "" = aucun. */
    var fallbackPackName: String = ""
        private set
    private var fallbackRes: Resources? = null
    private var fallbackFilter: Map<String, String> = emptyMap()
    private var fallbackFilterByPackage: Map<String, String> = emptyMap()

    fun reload() {
        cache.evictAll()
        overrides = prefs.overrides()
        packName = prefs.iconPack.orEmpty()
        packRes = null
        appFilter = emptyMap()
        appFilterByPackage = emptyMap()
        loadPack(packName)?.let { (res, map) ->
            packRes = res
            appFilter = map
            appFilterByPackage = byPackage(map)
        }
        // Le même pack choisi deux fois ne sert à rien : on ignore alors le pack d'appoint.
        fallbackPackName = prefs.iconPackFallback.orEmpty().takeIf { it != packName }.orEmpty()
        fallbackRes = null
        fallbackFilter = emptyMap()
        fallbackFilterByPackage = emptyMap()
        loadPack(fallbackPackName)?.let { (res, map) ->
            fallbackRes = res
            fallbackFilter = map
            fallbackFilterByPackage = byPackage(map)
        }
    }

    /** Ressources et table appfilter d'un pack installé ; null si aucun pack ou s'il est illisible. */
    private fun loadPack(name: String): Pair<Resources, Map<String, String>>? {
        if (name.isEmpty()) return null
        return try {
            val res = pm.getResourcesForApplication(name)
            res to parseAppFilter(res, name)
        } catch (e: Exception) {
            Log.w(TAG, "Pack d'icônes $name illisible", e)
            null
        }
    }

    private fun byPackage(map: Map<String, String>): Map<String, String> {
        val byPkg = HashMap<String, String>()
        for ((comp, drawable) in map) byPkg.putIfAbsent(comp.substringBefore('/'), drawable)
        return byPkg
    }

    /** Vrai si [packageName] est l'un des deux packs utilisés (sa mise à jour demande de tout recharger). */
    fun usesPack(packageName: String): Boolean =
        packageName.isNotEmpty() && (packageName == packName || packageName == fallbackPackName)

    /** Oublie les icônes d'un package (mise à jour d'app). */
    fun invalidate(packageName: String?) {
        if (packageName == null) {
            cache.evictAll()
            return
        }
        cache.snapshot().keys.filter { it.startsWith("$packageName/") }.forEach { cache.remove(it) }
    }

    fun icon(app: AppEntry): Drawable {
        val key = app.component.key() + "#" + app.userSerial
        cache.get(key)?.let { return it }
        val d = compute(app.info)
        cache.put(key, d)
        return d
    }

    private fun compute(info: LauncherActivityInfo): Drawable {
        val choice = overrides[info.componentName.key()]
        var d = (if (choice != null) forChoice(info, choice) else null) ?: autoIcon(info)
        if (info.user != Process.myUserHandle()) d = pm.getUserBadgedIcon(d, info.user)
        return d
    }

    /** Icône automatique : celle du pack, sinon celle du pack d'appoint, sinon celle de l'app. */
    private fun autoIcon(info: LauncherActivityInfo): Drawable {
        val comp = info.componentName
        val name = appFilter[comp.key()] ?: appFilterByPackage[comp.packageName]
        name?.let { packDrawable(it) }?.let { return it }
        val other = fallbackFilter[comp.key()] ?: fallbackFilterByPackage[comp.packageName]
        other?.let { drawableFrom(fallbackRes, fallbackPackName, it) }?.let { return it }
        return fallback(info)
    }

    /**
     * Icône d'un choix fait à la main (voir [Prefs.overrides]) ; null si le choix
     * ne donne plus rien (dessin absent du pack, image effacée).
     */
    private fun forChoice(info: LauncherActivityInfo, choice: String): Drawable? = when {
        choice == CHOICE_SYSTEM -> info.getIcon(context.resources.displayMetrics.densityDpi)
        choice.startsWith(PREFIX_FILE) -> fileIcon(choice.removePrefix(PREFIX_FILE))
        choice.startsWith(PREFIX_PACK) -> packDrawable(choice.removePrefix(PREFIX_PACK))
        else -> packDrawable(choice)
    }

    /** Aperçu d'un choix (écran « Modifier ») ; null = icône automatique. */
    fun preview(app: AppEntry, choice: String?): Drawable =
        (if (choice != null) forChoice(app.info, choice) else null) ?: autoIcon(app.info)

    private fun fileIcon(name: String): Drawable? {
        val f = File(iconsDir(context), name)
        if (!f.exists()) return null
        return BitmapFactory.decodeFile(f.path)?.let { BitmapDrawable(context.resources, it) }
    }

    /** Icône d'un raccourci épinglé (fournie par l'app). */
    fun shortcutIcon(shortcut: ShortcutInfo): Drawable? {
        val key = "shortcut:" + shortcut.`package` + "/" + shortcut.id
        cache.get(key)?.let { return it }
        val la = context.getSystemService(LauncherApps::class.java)
        val d = try {
            la.getShortcutIconDrawable(shortcut, context.resources.displayMetrics.densityDpi)
        } catch (e: Exception) {
            null
        } ?: return null
        cache.put(key, d)
        return d
    }

    private fun fallback(info: LauncherActivityInfo): Drawable {
        val base = info.getIcon(context.resources.displayMetrics.densityDpi)
        if (prefs.monoFallback && (packRes != null || fallbackRes != null) && Build.VERSION.SDK_INT >= 33 && base is AdaptiveIconDrawable) {
            base.monochrome?.let { mono ->
                // La couche monochrome fait 108 dp dont ~66 dp utiles : on l'agrandit
                // pour qu'elle ait la même taille que les icônes du pack.
                return ScaledIcon(mono.mutate().apply { setTint(0xFFFFFFFF.toInt()) }, 1.45f)
            }
        }
        return base
    }

    fun packDrawable(name: String): Drawable? = drawableFrom(packRes, packName, name)

    private fun drawableFrom(res: Resources?, pack: String, name: String): Drawable? {
        if (res == null) return null
        @Suppress("DiscouragedApi")
        val id = res.getIdentifier(name, "drawable", pack)
        if (id == 0) return null
        return try {
            res.getDrawable(id, null)
        } catch (e: Exception) {
            null
        }
    }

    /** Tous les dessins du pack (pour choisir une icône à la main). */
    fun drawableNames(): List<String> {
        val res = packRes ?: return emptyList()
        val names = LinkedHashSet<String>()
        try {
            openXml(res, packName, "drawable")?.let { p ->
                forEachItem(p) { names.add(it.getAttributeValue(null, "drawable") ?: return@forEachItem) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "drawable.xml illisible", e)
        }
        if (names.isEmpty()) names.addAll(appFilter.values)
        return names.filter { it.isNotBlank() }.sorted()
    }

    private fun parseAppFilter(res: Resources, pack: String): Map<String, String> {
        val map = HashMap<String, String>()
        val parser = openXml(res, pack, "appfilter") ?: return map
        forEachItem(parser) { p ->
            val comp = p.getAttributeValue(null, "component") ?: return@forEachItem
            val drawable = p.getAttributeValue(null, "drawable") ?: return@forEachItem
            if (comp.startsWith("ComponentInfo{") && comp.endsWith("}")) {
                val inner = comp.substring("ComponentInfo{".length, comp.length - 1)
                val pkg = inner.substringBefore('/')
                var cls = inner.substringAfter('/', "")
                if (cls.startsWith(".")) cls = pkg + cls
                if (pkg.isNotEmpty() && cls.isNotEmpty()) map.putIfAbsent("$pkg/$cls", drawable)
            }
        }
        return map
    }

    /** res/xml/<name>.xml, sinon assets/<name>.xml. */
    private fun openXml(res: Resources, pack: String, name: String): XmlPullParser? {
        @Suppress("DiscouragedApi")
        val id = res.getIdentifier(name, "xml", pack)
        if (id != 0) return res.getXml(id)
        return try {
            val p = XmlPullParserFactory.newInstance().newPullParser()
            p.setInput(res.assets.open("$name.xml"), "UTF-8")
            p
        } catch (e: Exception) {
            null
        }
    }

    private inline fun forEachItem(p: XmlPullParser, block: (XmlPullParser) -> Unit) {
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && p.name == "item") block(p)
            ev = p.next()
        }
    }

    /** Packs d'icônes installés : package → nom. */
    fun installedPacks(): List<Pair<String, String>> {
        val actions = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.gau.go.launcherex.theme",
            "com.teslacoilsw.launcher.THEME",
        )
        return actions.flatMap { action ->
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(Intent(action), PackageManager.GET_META_DATA)
        }
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
    }

    companion object {
        private const val TAG = "Paillasson"
        const val CHOICE_SYSTEM = "system"
        const val PREFIX_PACK = "pack:"
        const val PREFIX_FILE = "file:"

        /** Images choisies dans la galerie, copiées dans les fichiers de l'app. */
        fun iconsDir(context: Context): File = File(context.filesDir, "icons").apply { mkdirs() }
    }
}

/** Dessine un Drawable agrandi d'un facteur [scale] autour du centre, rogné aux bornes. */
class ScaledIcon(private val inner: Drawable, private val scale: Float) : Drawable() {
    override fun onBoundsChange(bounds: Rect) {
        val hw = bounds.width() * scale / 2f
        val hh = bounds.height() * scale / 2f
        inner.setBounds(
            (bounds.exactCenterX() - hw).toInt(),
            (bounds.exactCenterY() - hh).toInt(),
            (bounds.exactCenterX() + hw).toInt(),
            (bounds.exactCenterY() + hh).toInt(),
        )
    }

    override fun draw(canvas: Canvas) {
        val save = canvas.save()
        canvas.clipRect(bounds)
        inner.draw(canvas)
        canvas.restoreToCount(save)
    }

    override fun setAlpha(alpha: Int) {
        inner.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        inner.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
