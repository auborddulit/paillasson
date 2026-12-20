package fr.auborddulit.paillasson.drawer

import kotlin.math.floor

/**
 * Réglage « Tout sur une page » : hauteur des lignes et taille des icônes pour que toutes les
 * lignes du tiroir tiennent dans [avail] pixels. Une ligne garde sa hauteur normale si tout tient ;
 * sinon les lignes se resserrent jusqu'à [minGap] entre deux apps, puis icônes et noms rétrécissent.
 *
 * Le contenu d'une case (icône, puis nom) fait `scale × (icon + label) + gap` ; il est centré dans la case.
 * Du haut de la première icône au bas du dernier nom : `(rows − 1) × item + contenu`.
 */
internal object DrawerFit {
    /** En dessous, les icônes ne rétrécissent plus : le tiroir défile. */
    const val MIN_SCALE = 0.35f

    /**
     * @param item hauteur d'une case ; @param scale facteur des icônes et des noms (1 = taille réglée)
     * @param fits false : même au plus petit, tout ne tient pas
     */
    data class Result(val item: Float, val scale: Float, val fits: Boolean)

    /**
     * @param rows nombre de lignes ; @param normal hauteur normale d'une case
     * @param icon taille de l'icône ; @param label hauteur du nom (0 sans nom) ; @param gap écart icône–nom (0 sans nom)
     */
    fun fit(rows: Int, normal: Float, icon: Float, label: Float, gap: Float, avail: Float, minGap: Float): Result {
        fun content(s: Float) = s * (icon + label) + gap
        fun span(item: Float, s: Float) = (rows - 1) * item + content(s)
        if (rows <= 0 || span(normal, 1f) <= avail) return Result(normal, 1f, true)
        if (rows == 1) {
            val s = ((avail - gap) / (icon + label)).coerceIn(MIN_SCALE, 1f)
            return Result(normal, s, content(s) <= avail)
        }
        // Lignes resserrées, icônes à leur taille.
        val tight = floor((avail - content(1f)) / (rows - 1))
        if (tight >= content(1f) + minGap) return Result(tight, 1f, true)
        // Lignes serrées au plus ; icônes et noms rétrécissent.
        val s = ((avail - (rows - 1) * minGap - rows * gap) / (rows * (icon + label))).coerceIn(MIN_SCALE, 1f)
        val c = content(s)
        val item = floor((avail - c) / (rows - 1)).coerceAtLeast(c + minGap)
        return Result(item, s, span(item, s) <= avail + 0.5f)
    }
}
