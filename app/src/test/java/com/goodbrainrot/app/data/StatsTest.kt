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

    private val week = (20..24).map { "2026-12-$it" }

    @Test
    fun the_curve_carries_the_last_total_forward_and_ends_on_today() {
        val snaps = listOf("2026-12-10" to 4, "2026-12-21" to 9, "2026-12-23" to 12)
        assertEquals(listOf(4, 9, 9, 12, 12), learnedCurve(snaps, week, now = 12).map { it.second })
        assertEquals(week, learnedCurve(snaps, week, now = 12).map { it.first })
        assertEquals(listOf(0, 0, 0, 0, 0), learnedCurve(emptyList(), week, now = 0).map { it.second })
    }

    /** Horloge avancée, trois mots appris, horloge remise à l'heure : ces mots comptent tout de suite. */
    @Test
    fun words_learned_with_the_clock_ahead_still_count_today() {
        val snaps = listOf("2026-12-21" to 9, "2027-03-01" to 12)
        assertEquals(12, learnedCurve(snaps, week, now = 12).last().second)
        // le jour où l'on rattrape cette date, le relevé d'alors ne fait pas redescendre la courbe
        val later = listOf("2027-02-27" to 20, "2027-03-01" to 12)
        assertEquals(listOf(20, 20, 20, 21), learnedCurve(later, listOf("2027-02-27", "2027-02-28", "2027-03-01", "2027-03-02"), now = 21).map { it.second })
    }
}
