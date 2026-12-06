package fr.auborddulit.paillasson.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridMathTest {

    @Test
    fun overlaps() {
        val a = Cell(0, 0, 5, 3)
        assertTrue(a.overlaps(Cell(4, 2, 2, 2)))
        assertFalse(a.overlaps(Cell(5, 0, 2, 2)))   // collé à droite
        assertFalse(a.overlaps(Cell(0, 3, 7, 1)))   // collé en dessous
    }

    @Test
    fun findFreeSkipsOccupiedCells() {
        val others = listOf(Cell(0, 0, 5, 3), Cell(5, 0, 1, 1))
        assertEquals(Cell(6, 0, 1, 1), GridMath.findFree(1, 1, others, 7, 14))
        assertEquals(Cell(5, 1, 2, 2), GridMath.findFree(2, 2, others, 7, 14))
        assertEquals(Cell(0, 3, 7, 1), GridMath.findFree(7, 1, others, 7, 14))
    }

    @Test
    fun findFreeReturnsNullWhenFull() {
        assertNull(GridMath.findFree(1, 1, listOf(Cell(0, 0, 7, 14)), 7, 14))
        assertNull(GridMath.findFree(8, 1, emptyList(), 7, 14))
    }

    @Test
    fun isFreeRejectsOutOfGrid() {
        assertFalse(GridMath.isFree(Cell(6, 0, 2, 1), emptyList(), 7, 14))
        assertFalse(GridMath.isFree(Cell(0, 13, 1, 2), emptyList(), 7, 14))
        assertTrue(GridMath.isFree(Cell(6, 13, 1, 1), emptyList(), 7, 14))
    }

    @Test
    fun snapRoundsAndClamps() {
        // cellules de 100 × 150 px
        assertEquals(Cell(1, 2, 2, 2), GridMath.snap(140f, 260f, 100f, 150f, 2, 2, 7, 14))
        assertEquals(Cell(0, 0, 2, 2), GridMath.snap(-80f, -30f, 100f, 150f, 2, 2, 7, 14))
        assertEquals(Cell(5, 12, 2, 2), GridMath.snap(900f, 5000f, 100f, 150f, 2, 2, 7, 14))
    }

    @Test
    fun spanFor() {
        assertEquals(1, GridMath.spanFor(0, 100f, 7))
        assertEquals(3, GridMath.spanFor(250, 100f, 7))
        assertEquals(2, GridMath.spanFor(203, 100f, 7))   // tolérance de 5 %
        assertEquals(7, GridMath.spanFor(2000, 100f, 7))
    }

    @Test
    fun cellAt() {
        assertEquals(Cell(2, 3, 1, 1), GridMath.cellAt(250f, 480f, 100f, 150f, 7, 14))
        assertEquals(Cell(6, 13, 1, 1), GridMath.cellAt(5000f, 5000f, 100f, 150f, 7, 14))
    }
}
