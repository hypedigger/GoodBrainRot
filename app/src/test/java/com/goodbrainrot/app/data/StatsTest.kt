package com.goodbrainrot.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Temps d'écran : chaque jour ne compte que ses propres minutes. */
class StatsTest {
    @Test
    fun a_session_within_the_day_counts_for_today() {
        assertEquals(listOf(600L), splitByDay(600, sinceMidnight = 50_000))
        assertEquals(listOf(600L), splitByDay(600, sinceMidnight = 600))
    }

    @Test
    fun a_session_across_midnight_is_shared_between_both_days() {
        // 23 h 50 → 0 h 20
        assertEquals(listOf(1200L, 600L), splitByDay(1800, sinceMidnight = 1200))
        // relevé à minuit pile : tout revient à la veille
        assertEquals(listOf(0L, 600L), splitByDay(600, sinceMidnight = 0))
    }

    @Test
    fun a_very_long_session_never_gives_a_day_more_than_a_day() {
        val parts = splitByDay(200_000, sinceMidnight = 3_600)
        assertEquals(listOf(3_600L, 86_400L, 86_400L, 23_600L), parts)
        assertEquals(200_000L, parts.sum())
    }
}
