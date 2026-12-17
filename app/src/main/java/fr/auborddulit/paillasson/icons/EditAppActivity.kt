package fr.auborddulit.paillasson.icons

import fr.auborddulit.paillasson.R
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import fr.auborddulit.paillasson.core.dpi
import fr.auborddulit.paillasson.core.toast
import fr.auborddulit.paillasson.data.AppEntry
import fr.auborddulit.paillasson.data.AppRepository
import fr.auborddulit.paillasson.data.Prefs
import fr.auborddulit.paillasson.settings.Themes
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * « Modifier » une app : son nom affiché et son icône (icône du pack, image de la galerie,
 * icône d'origine de l'app, ou automatique). Rien n'est enregistré avant « Enregistrer ».
 */
class EditAppActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var icons: IconProvider
    private lateinit var app: AppEntry
    private lateinit var preview: ImageView
    private lateinit var nameField: EditText

    /** Choix d'icône en cours (format de [Prefs.overrides]) ; null = automatique. */
    private var choice: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(this)
        Themes.apply(this, prefs)
        super.onCreate(savedInstanceState)
        icons = IconProvider(this, prefs).apply { reload() }

        val key = intent.getStringExtra(EXTRA_KEY)
        val serial = intent.getLongExtra(EXTRA_USER, 0L)
        val found = AppRepository(this).loadAll(prefs.labels()).firstOrNull { it.key == key && it.userSerial == serial }
        if (found == null) {
            finish()
            return
        }
        app = found
        choice = savedInstanceState?.getString(STATE_CHOICE) ?: prefs.overrides()[app.key]

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(20f), dpi(16f), dpi(20f), dpi(32f))
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(fr.auborddulit.paillasson.kit.Kit.header(this@EditAppActivity, getString(R.string.edit_title, app.originalLabel)))
            addView(ScrollView(this@EditAppActivity).apply { addView(col) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        })

        // Aperçu sur fond sombre : les icônes d'Arcticons sont blanches.
        preview = ImageView(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dpi(16f).toFloat()
                setColor(0xFF1A1A1A.toInt())
            }
            val pad = dpi(16f)
            setPadding(pad, pad, pad, pad)
        }
        col.addView(preview, LinearLayout.LayoutParams(dpi(96f), dpi(96f)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dpi(16f)
        })
        refreshPreview()

        col.addView(TextView(this).apply { text = getString(R.string.edit_name) })
        nameField = EditText(this).apply {
            hint = app.originalLabel
            setText(prefs.labels()[app.key].orEmpty())
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            isSingleLine = true
        }
        col.addView(nameField, matchWidth())
        col.addView(TextView(this).apply {
            text = getString(R.string.edit_name_help)
            textSize = 12f
            setTextColor(getColor(io.github.auborddulit.kit.base.R.color.kit_texte_secondaire))
            setPadding(0, 0, 0, dpi(16f))
        })

        col.addView(TextView(this).apply { text = getString(R.string.edit_icon) })
        if (icons.packName.isNotEmpty()) {
            button(col, getString(R.string.edit_icon_pack)) {
                startActivityForResult(
                    Intent(this, IconPickerActivity::class.java).putExtra(IconPickerActivity.EXTRA_QUERY, app.originalLabel),
                    REQ_PACK,
                )
            }
        }
        button(col, getString(R.string.edit_icon_gallery)) {
            startActivityForResult(
                Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),
                REQ_IMAGE,
            )
        }
        button(col, getString(R.string.edit_icon_original)) {
            choice = IconProvider.CHOICE_SYSTEM
            refreshPreview()
        }
        button(col, getString(R.string.edit_icon_auto)) {
            choice = null
            refreshPreview()
        }

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dpi(24f), 0, 0)
        }
        actions.addView(Button(this).apply {
            text = getString(R.string.action_cancel)
            isAllCaps = false
            setOnClickListener { finish() }
        })
        actions.addView(Button(this).apply {
            text = getString(R.string.action_save)
            isAllCaps = false
            setOnClickListener { save() }
        })
        col.addView(actions, matchWidth())
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_CHOICE, choice)
    }

    private fun matchWidth() =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private fun button(col: LinearLayout, label: String, onClick: () -> Unit) {
        col.addView(
            Button(this).apply {
                text = label
                isAllCaps = false
                setOnClickListener { onClick() }
            },
            matchWidth(),
        )
    }

    private fun refreshPreview() {
        preview.setImageDrawable(icons.preview(app, choice))
    }

    private fun save() {
        val old = prefs.overrides()[app.key]
        prefs.setLabel(app.key, nameField.text.toString())
        prefs.setOverride(app.key, choice)
        // L'ancienne image de la galerie ne sert plus.
        if (old != null && old != choice && old.startsWith(IconProvider.PREFIX_FILE)) {
            File(IconProvider.iconsDir(this), old.removePrefix(IconProvider.PREFIX_FILE)).delete()
        }
        finish()
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (resultCode != RESULT_OK || data == null) return
        when (requestCode) {
            REQ_PACK -> data.getStringExtra(IconPickerActivity.EXTRA_DRAWABLE)?.let {
                choice = IconProvider.PREFIX_PACK + it
                refreshPreview()
            }
            REQ_IMAGE -> data.data?.let { uri ->
                val name = saveImage(uri)
                if (name == null) {
                    toast(getString(R.string.toast_image_unreadable))
                } else {
                    // Une image choisie puis abandonnée (Annuler) est effacée au prochain choix.
                    choice?.takeIf { it.startsWith(IconProvider.PREFIX_FILE) && it != prefs.overrides()[app.key] }
                        ?.let { File(IconProvider.iconsDir(this), it.removePrefix(IconProvider.PREFIX_FILE)).delete() }
                    choice = IconProvider.PREFIX_FILE + name
                    refreshPreview()
                }
            }
        }
    }

    /** Copie l'image, recadrée au carré (centre) et réduite à 256 px, dans les fichiers de l'app. */
    private fun saveImage(uri: Uri): String? = try {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
            val s = info.size
            val scale = ICON_PX.toFloat() / min(s.width, s.height)
            if (scale < 1f) {
                decoder.setTargetSize(
                    (s.width * scale).roundToInt().coerceAtLeast(1),
                    (s.height * scale).roundToInt().coerceAtLeast(1),
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val side = min(bmp.width, bmp.height)
        val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        val name = app.key.replace(Regex("[^A-Za-z0-9._-]"), "_") + "-" + System.currentTimeMillis() + ".png"
        File(IconProvider.iconsDir(this), name).outputStream().use {
            square.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        name
    } catch (e: Exception) {
        null
    }

    companion object {
        private const val EXTRA_KEY = "app_key"
        private const val EXTRA_USER = "app_user"
        private const val STATE_CHOICE = "choice"
        private const val REQ_PACK = 201
        private const val REQ_IMAGE = 202
        private const val ICON_PX = 256

        fun open(context: Context, app: AppEntry) {
            context.startActivity(
                Intent(context, EditAppActivity::class.java)
                    .putExtra(EXTRA_KEY, app.key)
                    .putExtra(EXTRA_USER, app.userSerial),
            )
        }
    }
}
