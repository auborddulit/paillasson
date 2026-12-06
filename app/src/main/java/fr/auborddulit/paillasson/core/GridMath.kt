package fr.auborddulit.paillasson.core

import kotlin.math.ceil
import kotlin.math.roundToInt

/** Rectangle de cellules sur la grille de l'accueil (x, y = coin haut-gauche). */
data class Cell(val x: Int, val y: Int, val w: Int, val h: Int) {
    fun overlaps(o: Cell): Boolean =
        x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h
}

/** Calculs de grille, sans dépendance Android (testés en JVM). */
object GridMath {

    fun fits(c: Cell, cols: Int, rows: Int): Boolean =
        c.x >= 0 && c.y >= 0 && c.w >= 1 && c.h >= 1 && c.x + c.w <= cols && c.y + c.h <= rows

    fun isFree(c: Cell, others: List<Cell>, cols: Int, rows: Int): Boolean =
        fits(c, cols, rows) && others.none { it.overlaps(c) }

    /** Première place libre de taille w × h, ligne par ligne, de gauche à droite. */
    fun findFree(w: Int, h: Int, others: List<Cell>, cols: Int, rows: Int): Cell? {
        if (w > cols || h > rows) return null
        for (y in 0..rows - h) for (x in 0..cols - w) {
            val c = Cell(x, y, w, h)
            if (isFree(c, others, cols, rows)) return c
        }
        return null
    }

    /** Cellule la plus proche d'un coin haut-gauche exprimé en pixels (relatif à la grille). */
    fun snap(leftPx: Float, topPx: Float, cellW: Float, cellH: Float, w: Int, h: Int, cols: Int, rows: Int): Cell {
        val x = (leftPx / cellW).roundToInt().coerceIn(0, (cols - w).coerceAtLeast(0))
        val y = (topPx / cellH).roundToInt().coerceIn(0, (rows - h).coerceAtLeast(0))
        return Cell(x, y, w, h)
    }

    /** Nombre de cellules pour couvrir sizePx (avec 5 % de tolérance), entre 1 et max. */
    fun spanFor(sizePx: Int, cellPx: Float, max: Int): Int {
        if (sizePx <= 0 || cellPx <= 0f) return 1
        return ceil(sizePx / cellPx - 0.05f).toInt().coerceIn(1, max.coerceAtLeast(1))
    }

    /** Cellule touchée par un point (en pixels, relatif à la grille). */
    fun cellAt(xPx: Float, yPx: Float, cellW: Float, cellH: Float, cols: Int, rows: Int): Cell =
        Cell(
            (xPx / cellW).toInt().coerceIn(0, cols - 1),
            (yPx / cellH).toInt().coerceIn(0, rows - 1),
            1, 1,
        )
}
