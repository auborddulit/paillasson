package fr.auborddulit.paillasson.core

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.widget.Toast
import kotlin.math.roundToInt

/** Clé stable d'une activité : "package/classe complète" (format des packs d'icônes). */
fun ComponentName.key(): String = "$packageName/$className"

fun Context.dp(v: Float): Float = v * resources.displayMetrics.density

fun Context.dpi(v: Float): Int = (v * resources.displayMetrics.density).roundToInt()

/**
 * Message court. Dans un écran visible, c'est un bandeau en bas (kit graphisme) ; sinon (écran sans
 * fenêtre, service), le petit message d'Android.
 */
fun Context.toast(msg: String) {
    val activity = this as? android.app.Activity
    if (activity != null && !activity.isFinishing && activity.window?.decorView?.isAttachedToWindow == true) {
        fr.auborddulit.paillasson.kit.Bandeau.show(activity, msg)
    } else {
        systemToast(msg)
    }
}

/** Le petit message d'Android, pour un écran qui se ferme aussitôt (épinglage). */
fun Context.systemToast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

/** Copie de l'icône à une taille fixe (pour les menus, qui affichent sinon la taille d'origine). */
fun Drawable.sized(context: Context, sizeDp: Float): Drawable {
    val px = context.dpi(sizeDp).coerceAtLeast(1)
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val old = copyBounds()
    setBounds(0, 0, px, px)
    draw(Canvas(bmp))
    bounds = old
    return BitmapDrawable(context.resources, bmp)
}
