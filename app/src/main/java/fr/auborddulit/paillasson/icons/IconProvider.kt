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
import java.time.LocalDate
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * Icônes des apps : icônes choisies à la main, sinon pack d'icônes (format ADW/Nova, comme Arcticons),
 * sinon pack d'appoint (Trait d'Union par exemple), sinon icône système (en monochrome si demandé et disponible).
 *
 * Un pack peut annoncer une icône datée (voir [DatedIcons]) : l'app montre alors le dessin du jour,
 * et [refreshDay] fait oublier celui de la veille.
 *
 * Les Drawable du cache sont partagés : les vues fixent leurs bornes juste avant de dessiner.
 */
class IconProvider(private val context: Context, private val prefs: Prefs) {
    private val pm: PackageManager = context.packageManager
    private val cache = LruCache<String, Drawable>(512)

    /** Un pack installé : ses ressources et ce que dit son appfilter.xml. */
    private class Pack(
        val name: String,
        val res: Resources,
        /** Activité (« paquet/classe ») → dessin. */
        val items: Map<String, String>,
        /** Activité → préfixe des dessins datés (ligne « calendar »). */
        val dated: Map<String, String>,
    ) {
        val itemsByPackage = byPackage(items)
        val datedByPackage = byPackage(dated)

        private fun byPackage(map: Map<String, String>): Map<String, String> {
            val byPkg = HashMap<String, String>()
            for ((comp, value) in map) byPkg.putIfAbsent(comp.substringBefore('/'), value)
            return byPkg
        }
    }

    var packName: String = ""
        private set
    private var pack: Pack? = null
    private var overrides: Map<String, String> = emptyMap()

    /** Pack d'appoint : seulement pour les apps absentes du premier pack. "" = aucun. */
    var fallbackPackName: String = ""
        private set
    private var fallbackPack: Pack? = null

    /** Jour du mois montré par les icônes datées, et clés de cache de ces icônes. */
    private var day = today()
    private val datedKeys = HashSet<String>()

    fun reload() {
        cache.evictAll()
        datedKeys.clear()
        day = today()
        overrides = prefs.overrides()
        packName = prefs.iconPack.orEmpty()
        pack = loadPack(packName)
        // Le même pack choisi deux fois ne sert à rien : on ignore alors le pack d'appoint.
        fallbackPackName = prefs.iconPackFallback.orEmpty().takeIf { it != packName }.orEmpty()
        fallbackPack = loadPack(fallbackPackName)
    }

    /** Un pack installé ; null si aucun pack ou s'il est illisible. */
    private fun loadPack(name: String): Pack? {
        if (name.isEmpty()) return null
        return try {
            parsePack(name, pm.getResourcesForApplication(name))
        } catch (e: Exception) {
            Log.w(TAG, "Pack d'icônes $name illisible", e)
            null
        }
    }

    /**
     * À appeler quand la date a pu changer (minuit, réglage de l'heure, retour sur l'accueil) :
     * oublie les icônes datées de la veille. Vrai s'il y en a à redessiner.
     */
    fun refreshDay(): Boolean {
        val now = today()
        if (now == day) return false
        day = now
        if (datedKeys.isEmpty()) return false
        datedKeys.forEach { cache.remove(it) }
        datedKeys.clear()
        return true
    }

    private fun today(): Int = LocalDate.now().dayOfMonth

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
        val info = app.info
        val choice = overrides[info.componentName.key()]
        var d = (if (choice != null) forChoice(info, choice) else null)
            ?: autoIcon(info) { datedKeys += key }
        if (info.user != Process.myUserHandle()) d = pm.getUserBadgedIcon(d, info.user)
        cache.put(key, d)
        return d
    }

    /**
     * Icône automatique : celle du pack, sinon celle du pack d'appoint, sinon celle de l'app.
     * [onDated] est appelé si c'est le dessin du jour d'une icône datée.
     */
    private inline fun autoIcon(info: LauncherActivityInfo, onDated: () -> Unit = {}): Drawable {
        for (p in listOfNotNull(pack, fallbackPack)) {
            datedDrawable(p, info)?.let {
                onDated()
                return it
            }
            val comp = info.componentName
            val name = p.items[comp.key()] ?: p.itemsByPackage[comp.packageName]
            name?.let { drawableFrom(p, it) }?.let { return it }
        }
        return fallback(info)
    }

    /** Dessin du jour, si [p] annonce une icône datée pour cette app et qu'il a bien ce dessin. */
    private fun datedDrawable(p: Pack, info: LauncherActivityInfo): Drawable? {
        val comp = info.componentName
        // Une icône fixe déclarée pour cette activité précise passe avant le calendrier d'une autre activité de l'app.
        val prefix = p.dated[comp.key()]
            ?: p.datedByPackage[comp.packageName].takeIf { comp.key() !in p.items }
            ?: return null
        return DatedIcons.names(prefix, day).firstNotNullOfOrNull { drawableFrom(p, it) }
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
        if (prefs.monoFallback && (pack != null || fallbackPack != null) && Build.VERSION.SDK_INT >= 33 && base is AdaptiveIconDrawable) {
            base.monochrome?.let { mono ->
                // La couche monochrome fait 108 dp dont ~66 dp utiles : on l'agrandit
                // pour qu'elle ait la même taille que les icônes du pack.
                return ScaledIcon(mono.mutate().apply { setTint(0xFFFFFFFF.toInt()) }, 1.45f)
            }
        }
        return base
    }

    fun packDrawable(name: String): Drawable? = pack?.let { drawableFrom(it, name) }

    private fun drawableFrom(p: Pack, name: String): Drawable? {
        @Suppress("DiscouragedApi")
        val id = p.res.getIdentifier(name, "drawable", p.name)
        if (id == 0) return null
        return try {
            p.res.getDrawable(id, null)
        } catch (e: Exception) {
            null
        }
    }

    /** Tous les dessins du pack (pour choisir une icône à la main). */
    fun drawableNames(): List<String> {
        val p = pack ?: return emptyList()
        val names = LinkedHashSet<String>()
        try {
            openXml(p.res, p.name, "drawable")?.let { xml ->
                forEachTag(xml) { if (it.name == "item") it.getAttributeValue(null, "drawable")?.let(names::add) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "drawable.xml illisible", e)
        }
        if (names.isEmpty()) names.addAll(p.items.values)
        return names.filter { it.isNotBlank() }.sorted()
    }

    /** Lit appfilter.xml : les lignes « item » (icône fixe) et « calendar » (icône datée). */
    private fun parsePack(name: String, res: Resources): Pack {
        val items = HashMap<String, String>()
        val dated = HashMap<String, String>()
        openXml(res, name, "appfilter")?.let { xml ->
            forEachTag(xml) { p ->
                val (into, attribute) = when (p.name) {
                    "item" -> items to "drawable"
                    "calendar" -> dated to "prefix"
                    else -> return@forEachTag
                }
                val comp = p.getAttributeValue(null, "component")?.let(DatedIcons::componentKey) ?: return@forEachTag
                val value = p.getAttributeValue(null, attribute)?.takeIf { it.isNotEmpty() } ?: return@forEachTag
                into.putIfAbsent(comp, value)
            }
        }
        return Pack(name, res, items, dated)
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

    private inline fun forEachTag(p: XmlPullParser, block: (XmlPullParser) -> Unit) {
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) block(p)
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
