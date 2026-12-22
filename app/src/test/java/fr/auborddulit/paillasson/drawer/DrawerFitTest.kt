package fr.auborddulit.paillasson.drawer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerFitTest {
    // Case normale : icône 100 + nom 30 + écart 10 = contenu 140, case 180.
    private fun fit(rows: Int, avail: Float) = DrawerFit.fit(rows, normal = 180f, icon = 100f, label = 30f, gap = 10f, avail = avail, minGap = 4f)

    /** Du haut de la première icône au bas du dernier nom. */
    private fun span(rows: Int, r: DrawerFit.Result) = (rows - 1) * r.item + r.scale * 130f + 10f

    @Test
    fun keepsNormalRowsWhenEverythingFits() {
        // 5 lignes : 4 × 180 + 140 = 860.
        val r = fit(5, 900f)
        assertEquals(180f, r.item)
        assertEquals(1f, r.scale)
        assertTrue(r.fits)
    }

    @Test
    fun tightensRowsBeforeShrinkingIcons() {
        val r = fit(5, 800f)
        assertEquals(1f, r.scale)
        assertTrue(r.item < 180f && r.item >= 144f)
        assertTrue(span(5, r) <= 800f)
    }

    @Test
    fun shrinksIconsWhenRowsAreAsTightAsPossible() {
        // Serrées au plus : 9 × 144 + 140 = 1436 > 1000.
        val r = fit(10, 1000f)
        assertTrue(r.scale < 1f)
        assertTrue(r.fits)
        assertTrue(span(10, r) <= 1000.5f)
    }

    @Test
    fun scrollsWhenEvenTheSmallestIconsDoNotFit() {
        val r = fit(60, 1000f)
        assertEquals(DrawerFit.MIN_SCALE, r.scale)
        assertFalse(r.fits)
    }

    @Test
    fun lowRowHeightKeepsRowsWhenTheyFit() {
        // Hauteur des lignes à 60 % : case 110.6 plus basse que son contenu 142.3 ; 20 lignes tiennent dans 2242.
        val r = DrawerFit.fit(20, normal = 110.6f, icon = 100f, label = 32.3f, gap = 10f, avail = 2242f, minGap = 5f)
        assertEquals(110.6f, r.item)
        assertEquals(1f, r.scale)
        assertTrue(r.fits)
    }

    @Test
    fun rowsNeverGrowTallerThanNormal() {
        val r = DrawerFit.fit(25, normal = 110.6f, icon = 100f, label = 32.3f, gap = 10f, avail = 2242f, minGap = 5f)
        assertTrue(r.item <= 110.6f)
        assertTrue(r.scale < 1f)
        assertTrue(r.fits)
    }

    @Test
    fun emptyDrawerFits() {
        assertTrue(fit(0, 100f).fits)
    }
}
