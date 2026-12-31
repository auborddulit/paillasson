package fr.auborddulit.paillasson.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AccentTest {
    @Test
    fun oldAccentsBecomeTheirReplacement() {
        val attendus = mapOf(
            "sarcelle" to "torrent", "bleu" to "gentiane", "prune" to "grenat",
            "cuivre" to "abricot", "ocre" to "genet", "vert" to "sapin",
        )
        attendus.forEach { (ancien, nouveau) -> assertEquals(nouveau, Prefs.accentActuel(ancien)) }
    }

    @Test
    fun currentAccentsAreKept() {
        listOf("systeme", "grenat", "abricot", "genet", "sapin", "torrent", "gentiane")
            .forEach { assertEquals(it, Prefs.accentActuel(it)) }
    }

    @Test
    fun nothingSavedMeansSystem() = assertEquals(Prefs.ACCENT_SYSTEM, Prefs.accentActuel(null))
}
