package com.goodbrainrot.app.ui.school

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/** Chaque question a une réponse juste, une seule, dans les bornes du niveau. */
class MathRulesTest {
    private val rnd = Random(7)

    @Test
    fun counting_ranges_and_choices() {
        repeat(600) { i ->
            val level = 1 + i % 3
            val n = MathRules.count(level, rnd)
            assertTrue(n in (when (level) { 1 -> 11..20; 2 -> 21..50; else -> 51..100 }))
            for (k in 3..4) {
                val c = MathRules.near(n, k, rnd, 1, 100)
                assertEquals(k, c.size); assertEquals(k, c.distinct().size); assertTrue(n in c); assertTrue(c.all { it in 1..100 })
                assertTrue("$n $c", c.any { abs(it - n) == 1 })
            }
        }
        for (n in 0..20) assertEquals(4, MathRules.near(n, 4, rnd, 0, 20).distinct().size)
    }

    @Test
    fun comparisons() {
        val signs = HashSet<String>()
        repeat(900) { i ->
            val level = 1 + i % 3
            val q = MathRules.compare(level, i, rnd)
            assertEquals(level == 1, q.pick)
            assertTrue(q.a in 1..100 && q.b in 1..100)
            if (q.pick) assertTrue(q.a != q.b) else signs.add(q.sign)
        }
        assertEquals(setOf("<", "=", ">"), signs)
    }

    @Test
    fun sums_stay_in_range() {
        repeat(900) { i ->
            val level = 1 + i % 3
            val q = MathRules.sum(level, i % 8, rnd)
            assertTrue(q.text(true), q.a >= 1 && q.b >= 1 && q.total >= 0)
            assertTrue(q.text(true), maxOf(q.a, q.b, q.total) <= (if (level == 1) 10 else 20))
            assertTrue(q.answer in 0..20)
            assertTrue("?" in q.text(false)); assertTrue("?" !in q.text(true))
        }
    }

    @Test
    fun clock_choices_are_different_times() {
        repeat(600) { i ->
            val level = 1 + i % 3
            val t = MathRules.time(level, rnd)
            assertTrue(t.h in 1..12 && t.phrase in 0..47)
            val c = MathRules.times(t, level, 4, rnd)
            assertEquals(4, c.distinct().size); assertTrue(t in c); assertTrue(c.all { it.h in 1..12 && it.m in listOf(0, 15, 30, 45) })
        }
    }

    @Test
    fun turning_the_big_hand_moves_the_hours() {
        var t = MathRules.Time(12, 45)
        t = MathRules.drag(t, true, 2f, 15); assertEquals(MathRules.Time(1, 0), t)          // on passe le douze en avant
        t = MathRules.drag(t, true, 272f, 15); assertEquals(MathRules.Time(12, 45), t)       // et en arrière
        // la petite aiguille atteint chaque heure, sans toucher aux minutes
        for (h in 1..12) assertEquals(MathRules.Time(h, 30), MathRules.drag(MathRules.Time(6, 30), false, h % 12 * 30f + 15f, 30))
        // toute heure demandée peut être réglée
        for (h in 1..12) for (m in listOf(0, 15, 30, 45)) {
            var x = MathRules.drag(MathRules.Time(12, 0), true, m * 6f, 15); x = MathRules.drag(x, false, h % 12 * 30f + m * 0.5f, 15)
            assertEquals(MathRules.Time(h, m), x)
        }
    }

    @Test
    fun every_basket_can_be_paid() {
        repeat(600) { i ->
            val level = 1 + i % 3
            val b = MathRules.basket(level, rnd)
            var left = b.total; var coins = 0
            for (c in MathRules.coins(level).sortedDescending()) { coins += left / c; left %= c }
            assertEquals(0, left); assertTrue(coins <= MathRules.MAX_COINS)
            assertTrue(b.total in 3..20)
        }
    }

    @Test
    fun levels_go_up_and_down_gently() {
        assertEquals(2, MathLevels.after(1, 2)); assertEquals(3, MathLevels.after(3, 3)); assertEquals(1, MathLevels.after(2, 1)); assertEquals(1, MathLevels.after(1, 1))
    }
}
