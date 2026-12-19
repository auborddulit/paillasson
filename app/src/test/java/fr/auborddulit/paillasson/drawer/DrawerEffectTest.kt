package fr.auborddulit.paillasson.drawer

import org.junit.Assert.assertEquals
import org.junit.Test

class DrawerEffectTest {
    @Test
    fun readsSavedKeys() {
        for (e in DrawerEffect.entries) assertEquals(e, DrawerEffect.of(e.key))
    }

    @Test
    fun unknownOrMissingFallsBackToSlide() {
        assertEquals(DrawerEffect.SLIDE, DrawerEffect.of(null))
        assertEquals(DrawerEffect.SLIDE, DrawerEffect.of("matrix"))
    }
}
