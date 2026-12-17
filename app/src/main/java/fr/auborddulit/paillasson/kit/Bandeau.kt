package fr.auborddulit.paillasson.kit

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import fr.auborddulit.paillasson.core.dpi
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.settings.Themes
import io.github.auborddulit.kit.base.R as KitR

/**
 * Bandeau en bas de l'écran, à la place des petits messages d'Android (toasts) : il dit ce qui
 * s'est passé et peut proposer « Annuler ». Couleurs inversées du kit, accent du thème opposé
 * pour le bouton, comme les bandeaux Material.
 */
object Bandeau {
    private const val TAG = "paillasson_bandeau"
    private const val DUREE_MS = 4000L

    fun show(activity: Activity, message: String, actionLabel: String? = null, action: (() -> Unit)? = null) {
        val content = activity.findViewById<ViewGroup>(android.R.id.content) as? FrameLayout ?: return
        content.findViewWithTag<View>(TAG)?.let { content.removeView(it) }

        val fond = activity.getColor(KitR.color.kit_texte)
        val texte = activity.getColor(KitR.color.kit_fond)
        val bar = LinearLayout(activity).apply {
            tag = TAG
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = activity.dpi(48f)
            setPadding(activity.dpi(16f), activity.dpi(8f), activity.dpi(8f), activity.dpi(8f))
            background = GradientDrawable().apply {
                cornerRadius = activity.dpi(12f).toFloat()
                setColor(fond)
            }
            elevation = activity.dpi(6f).toFloat()
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        bar.addView(TextView(activity).apply {
            text = message
            textSize = 14f
            setTextColor(texte)
            setPadding(0, activity.dpi(6f), activity.dpi(8f), activity.dpi(6f))
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val hide = Runnable { content.removeView(bar) }
        if (actionLabel != null && action != null) {
            bar.addView(TextView(activity).apply {
                text = actionLabel
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(accentInverse(activity))
                gravity = Gravity.CENTER
                minWidth = activity.dpi(48f)
                minHeight = activity.dpi(48f)
                setPadding(activity.dpi(12f), 0, activity.dpi(12f), 0)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    bar.removeCallbacks(hide)
                    content.removeView(bar)
                    action()
                }
            })
        }

        val bottomInset = content.rootWindowInsets
            ?.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())?.bottom ?: 0
        content.addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
            val m = activity.dpi(16f)
            setMargins(m, 0, m, m + bottomInset)
        })
        bar.postDelayed(hide, if (action != null) DUREE_MS + 2000L else DUREE_MS)
    }

    /** La couleur d'accent du thème opposé : lisible sur le fond inversé du bandeau. */
    private fun accentInverse(activity: Activity): Int {
        val conf = Configuration(activity.resources.configuration)
        val nuit = (conf.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        conf.uiMode = (conf.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            (if (nuit) Configuration.UI_MODE_NIGHT_NO else Configuration.UI_MODE_NIGHT_YES)
        val oppose = activity.createConfigurationContext(conf)
        return Kit.accent(Themes.wrap(oppose, Prefs(activity)))
    }
}
