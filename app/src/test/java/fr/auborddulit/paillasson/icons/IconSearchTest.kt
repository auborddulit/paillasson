package fr.auborddulit.paillasson.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconSearchTest {

    @Test
    fun normalizeIgnoresCaseAccentsAndSeparators() {
        assertEquals("meteociel", IconPickerActivity.normalize("Météo-Ciel "))
        assertEquals("emojibeermug", IconPickerActivity.normalize("emoji_beer_mug"))
        assertEquals("af2weather", IconPickerActivity.normalize("AF 2 Weather!"))
        assertEquals("", IconPickerActivity.normalize("  -_- "))
    }

    @Test
    fun appNameFindsPackDrawable() {
        // Nom d'app → nom de dessin Arcticons, comme dans le choix d'icône.
        assertTrue(IconPickerActivity.normalize("open_sudoku").contains(IconPickerActivity.normalize("OpenSudoku")))
        assertTrue(IconPickerActivity.normalize("afweatherwidget").contains(IconPickerActivity.normalize("AF Weather")))
    }
}
