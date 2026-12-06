package fr.auborddulit.paillasson.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ColorPickerDialogTest {

    @Test
    fun parse() {
        assertEquals(0x1B5E20, ColorPickerDialog.parse("#1b5e20"))
        assertEquals(0x1B5E20, ColorPickerDialog.parse(" 1B5E20 "))
        assertEquals(0xFFFFFF, ColorPickerDialog.parse("#fff"))
        assertEquals(0x040404, ColorPickerDialog.parse("#040404"))
        assertNull(ColorPickerDialog.parse("#12345"))
        assertNull(ColorPickerDialog.parse("#GG0000"))
        assertNull(ColorPickerDialog.parse(""))
    }

    @Test
    fun hex() {
        assertEquals("#040404", ColorPickerDialog.hex(0x040404))
        assertEquals("#FFB300", ColorPickerDialog.hex(0xFFFFB300.toInt()))
        assertEquals("#000000", ColorPickerDialog.hex(0))
    }
}
