package fr.auborddulit.paillasson.icons

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DatedIconsTest {

    @Test
    fun namesTryThePlainNumberThenTwoDigits() {
        // Arcticons : calendar_7. Mardi McFly : mardi_mcfly_07.
        assertEquals(listOf("calendar_7", "calendar_07"), DatedIcons.names("calendar_", 7))
        assertEquals(listOf("mardi_mcfly_1", "mardi_mcfly_01"), DatedIcons.names("mardi_mcfly_", 1))
    }

    @Test
    fun namesFromTheTenthHaveOnlyOneForm() {
        assertEquals(listOf("calendar_10"), DatedIcons.names("calendar_", 10))
        assertEquals(listOf("calendar_31"), DatedIcons.names("calendar_", 31))
    }

    @Test
    fun componentKeyReadsThePackFormat() {
        assertEquals(
            "ws.xsoh.etar/com.android.calendar.AllInOneActivity",
            DatedIcons.componentKey("ComponentInfo{ws.xsoh.etar/com.android.calendar.AllInOneActivity}"),
        )
        // Classe abrégée : complétée par le paquet.
        assertEquals("a.b/a.b.Main", DatedIcons.componentKey("ComponentInfo{a.b/.Main}"))
    }

    @Test
    fun componentKeyRejectsOtherForms() {
        assertNull(DatedIcons.componentKey(":CALENDAR"))
        assertNull(DatedIcons.componentKey("ComponentInfo{a.b}"))
        assertNull(DatedIcons.componentKey("ComponentInfo{/a.b.Main}"))
        assertNull(DatedIcons.componentKey("ComponentInfo{a.b/a.b.Main"))
    }

    @Test
    fun millisToNextDayCountsToMidnight() {
        val paris = ZoneId.of("Europe/Paris")
        assertEquals(1_000L, DatedIcons.millisToNextDay(ZonedDateTime.of(2026, 12, 30, 23, 59, 59, 0, paris)))
        assertEquals(24 * 3_600_000L, DatedIcons.millisToNextDay(ZonedDateTime.of(2026, 12, 31, 0, 0, 0, 0, paris)))
    }

    @Test
    fun millisToNextDayFollowsTheClockChange() {
        val paris = ZoneId.of("Europe/Paris")
        // Passage à l'heure d'été : cette nuit-là n'a que 23 heures.
        assertEquals(23 * 3_600_000L, DatedIcons.millisToNextDay(ZonedDateTime.of(2026, 3, 29, 0, 0, 0, 0, paris)))
    }
}
