package fr.auborddulit.paillasson.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import fr.auborddulit.paillasson.R
import fr.auborddulit.paillasson.core.dpi
import fr.auborddulit.paillasson.core.toast
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.kit.Kit
import io.github.auborddulit.kit.base.R as KitR

/**
 * À propos (maquette docs/maquettes/pal-03-a-propos), au modèle commun du kit graphisme : icône,
 * nom et signature, version, ce que l'appli envoie sur Internet (rien), licence, code, auteur,
 * bibliothèques et crédits.
 */
class AProposActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.apply(this, Prefs(this))
        super.onCreate(savedInstanceState)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(16f), 0, dpi(16f), dpi(24f))
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(Kit.header(this@AProposActivity, getString(KitR.string.kit_a_propos)))
            addView(ScrollView(this@AProposActivity).apply { addView(col) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        })

        // Icône, nom (Outfit, couleur d'accent) et signature
        col.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_trait)
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dpi(56f), dpi(56f)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dpi(8f)
        })
        col.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 30f
            typeface = resources.getFont(KitR.font.kit_outfit_bold)
            setTextColor(Kit.accent(this@AProposActivity))
            gravity = Gravity.CENTER_HORIZONTAL
            isAccessibilityHeading = true
        }, Kit.matchWidth())
        col.addView(TextView(this).apply {
            text = getString(R.string.signature)
            textSize = 14f
            setTypeface(typeface, Typeface.ITALIC)
            setTextColor(getColor(KitR.color.kit_texte_secondaire))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dpi(2f), 0, dpi(20f))
        }, Kit.matchWidth())

        // Version et nouveautés
        col.addView(Kit.Card(this)
            .add(Kit.row(this, getString(KitR.string.kit_version), value = version(this)).view)
            .add(Kit.row(this, getString(KitR.string.kit_quoi_de_neuf)) { open("$DEPOT/releases") }.view)
            .view, Kit.matchWidth())

        // Ce que l'appli envoie sur Internet : rien
        col.addView(Kit.section(this, getString(KitR.string.kit_envoi_internet)))
        col.addView(Kit.Card(this).add(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dpi(12f), 0, dpi(10f))
            addView(TextView(this@AProposActivity).apply {
                text = getString(KitR.string.kit_rien_envoye)
                textSize = 15f
                setTextColor(getColor(KitR.color.kit_texte))
            })
            addView(Kit.help(this@AProposActivity, getString(R.string.about_no_internet_permission)))
        }).view, Kit.matchWidth())

        // Licence, code, auteur, bibliothèques
        col.addView(Kit.Card(this)
            .add(Kit.row(this, getString(KitR.string.kit_licence), value = "GPL-3.0") { open(LICENCE) }.view)
            .add(Kit.row(this, getString(KitR.string.kit_code_source), value = "GitHub") { open(DEPOT) }.view)
            .add(Kit.row(this, getString(KitR.string.kit_auteur), value = "auborddulit").view)
            .add(Kit.row(this, getString(KitR.string.kit_bibliotheques), value = LIBRARIES.size.toString()) { showLibraries() }.view)
            .view, Kit.matchWidth().apply { topMargin = dpi(24f) })

        col.addView(TextView(this).apply {
            text = getString(R.string.about_replaces)
            textSize = 12f
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(getColor(KitR.color.kit_texte_secondaire))
            setPadding(0, dpi(16f), 0, 0)
        }, Kit.matchWidth())
    }

    private fun showLibraries() {
        AlertDialog.Builder(this)
            .setTitle(KitR.string.kit_bibliotheques)
            .setMessage(LIBRARIES.joinToString("\n\n") { (name, licence) -> "$name\n$licence" })
            .setPositiveButton(R.string.action_ok, null)
            .show()
    }

    private fun open(address: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
        } catch (e: ActivityNotFoundException) {
            toast(address)
        }
    }

    companion object {
        private const val DEPOT = "https://github.com/auborddulit/paillasson"
        private const val LICENCE = "https://www.gnu.org/licenses/gpl-3.0.html"

        /** Bibliothèques et police incluses dans l'app, avec leur licence. */
        private val LIBRARIES = listOf(
            "AndroidX RecyclerView" to "Apache 2.0",
            "Kit graphisme (auborddulit)" to "MIT",
            "Outfit" to "SIL Open Font License 1.1",
        )

        fun version(context: Context): String = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
        } catch (e: Exception) {
            "?"
        }
    }
}
