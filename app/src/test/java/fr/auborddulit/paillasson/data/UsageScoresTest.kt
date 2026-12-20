package fr.auborddulit.paillasson.data

import org.junit.Assert.assertEquals
import org.junit.Test

class UsageScoresTest {
    @Test
    fun weightHalvesEveryTwoWeeks() {
        assertEquals(1.0, UsageScores.weight(0), 1e-9)
        assertEquals(0.5, UsageScores.weight(UsageScores.HALF_LIFE_MS), 1e-9)
        assertEquals(0.25, UsageScores.weight(2 * UsageScores.HALF_LIFE_MS), 1e-9)
        // Une date dans le futur (horloge changée) ne pèse pas plus qu'une ouverture d'aujourd'hui.
        assertEquals(1.0, UsageScores.weight(-1000), 1e-9)
    }

    @Test
    fun tiersSplitQuarterThenSixtyPercent() {
        // 8 apps : le quart = 2 en couleur, jusqu'à 60 % = 3 de plus à moitié, le reste transparent.
        val pkgs = (1..8).map { "p$it" }
        val scores = pkgs.withIndex().associate { (i, p) -> p to (8 - i).toDouble() }
        val t = UsageScores.tiers(pkgs, scores, emptySet())
        assertEquals(listOf(1f, 1f, .5f, .5f, .5f, 0f, 0f, 0f), pkgs.map { t[it] })
    }

    @Test
    fun neverOpenedIsFaintAndNewAppsStayClear() {
        val t = UsageScores.tiers(listOf("a", "b", "neuve", "jamais"), mapOf("a" to 3.0, "b" to 1.0), setOf("neuve"))
        assertEquals(1f, t["a"])
        assertEquals(1f, t["neuve"])
        assertEquals(0f, t["jamais"])
    }
}
