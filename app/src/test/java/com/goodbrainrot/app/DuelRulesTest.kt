package com.goodbrainrot.app

import com.goodbrainrot.app.ui.duel.DuelContent
import com.goodbrainrot.app.ui.duel.DuelGame
import com.goodbrainrot.app.ui.duel.DuelLevel
import com.goodbrainrot.app.ui.duel.DuelTable
import com.goodbrainrot.app.ui.duel.DuelTap
import com.goodbrainrot.app.ui.duel.DuelTask
import com.goodbrainrot.app.ui.duel.MOON
import com.goodbrainrot.app.ui.duel.SUN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class DuelRulesTest {
    private val content = DuelContent(List(8) { "c$it" }, List(30) { "a$it" }, List(26) { "${'A' + it}" }, listOf("car", "apple"))
    private fun game(a: DuelLevel, b: DuelLevel, seed: Int = 1) = DuelGame(listOf(a, b), content, Random(seed))

    /** Joue une manche gagnée par [who] ; renvoie le résultat. */
    private fun win(g: DuelGame, who: Int, at: Long = 1000L) = run {
        val r = g.next(); g.show(0L)
        assertEquals(DuelTap.RIGHT, g.tap(who, r.sides[who].right, at + r.sides[who].wait))
        g.settle(at + r.sides[who].wait + 500L)!!
    }

    @Test fun everyRoundIsFairAndPlayable() {
        for (a in DuelLevel.entries) for (b in DuelLevel.entries) {
            val g = game(a, b, a.ordinal * 7 + b.ordinal)
            for (task in DuelTask.entries) repeat(60) {
                val r = g.compose(task)
                for ((s, h) in r.sides.withIndex()) {
                    assertTrue(h.right in h.choices.indices); assertTrue(h.choices.size >= 2); assertTrue(h.wait >= 0)
                    if (task != DuelTask.ODD) assertEquals("no double answers", h.choices.size, h.choices.toSet().size)
                    else assertEquals("one odd one", 1, h.choices.count { it == h.choices[h.right] })
                    if (task.heard) assertEquals(r.asked, h.choices[h.right])
                    h.sum?.let { q -> assertEquals("${q.result}", h.choices[h.right]); assertTrue(q.result in 1..100) }
                    if (task == DuelTask.COUNT) { assertEquals("${h.count}", h.choices[h.right]); assertTrue(h.count in g.levels[s].counts); assertTrue(h.choices.all { it.toInt() >= 1 }) }
                }
            }
        }
    }

    @Test fun askedThingIsKnownByTheYoungest() {
        val g = game(DuelLevel.GROWN, DuelLevel.TINY)
        repeat(80) {
            assertTrue(g.compose(DuelTask.NUMBER).asked.toInt() in 1..5)
            assertTrue(g.compose(DuelTask.ANIMAL).asked in content.animals.take(9))
            assertTrue(g.compose(DuelTask.LETTER).asked in content.letters.take(8))
        }
    }

    @Test fun theYoungestStartsFirst() {
        val g = game(DuelLevel.TINY, DuelLevel.GROWN); val r = g.next(); g.show(100L)
        assertEquals(0, r.sides[SUN].wait); assertEquals(1000, r.sides[MOON].wait)
        assertTrue(g.open(SUN, 100L)); assertFalse(g.open(MOON, 1000L)); assertTrue(g.open(MOON, 1100L))
        assertEquals(DuelTap.IGNORED, g.tap(MOON, r.sides[MOON].right, 900L))
        // deux joueurs du même niveau partent ensemble
        val same = game(DuelLevel.BIG, DuelLevel.BIG).next(); assertEquals(0, same.sides[0].wait); assertEquals(0, same.sides[1].wait)
    }

    @Test fun mistakePausesOnlyThatSide() {
        val g = game(DuelLevel.SMALL, DuelLevel.SMALL); val r = g.next(); g.show(0L)
        val bad = r.sides[SUN].choices.indices.first { it != r.sides[SUN].right }
        assertEquals(DuelTap.WRONG, g.tap(SUN, bad, 500L))
        assertTrue(g.paused(SUN, 900L)); assertFalse(g.paused(MOON, 900L))
        assertEquals(DuelTap.IGNORED, g.tap(SUN, r.sides[SUN].right, 900L))
        assertNull(g.settle(900L))
        assertEquals(DuelTap.IGNORED, g.tap(SUN, bad, 1600L))                                     // déjà essayée
        assertEquals(DuelTap.RIGHT, g.tap(SUN, r.sides[SUN].right, 1600L))
        assertEquals(SUN, g.settle(1800L)!!.winner); assertEquals(1, g.lead)
    }

    @Test fun fastestFingerWinsWhateverTheOrderOfEvents() {
        val g = game(DuelLevel.SMALL, DuelLevel.SMALL); val r = g.next(); g.show(0L)
        assertEquals(DuelTap.RIGHT, g.tap(MOON, r.sides[MOON].right, 700L))
        assertNull("waits for a finger of the same instant", g.settle(740L))
        assertEquals(DuelTap.IGNORED, g.tap(SUN, r.sides[SUN].right, 790L))
        val e = g.settle(800L)!!; assertEquals(MOON, e.winner); assertEquals(-1, e.lead)
        assertNull(g.tap(SUN, r.sides[SUN].right, 900L).takeIf { it != DuelTap.IGNORED })
    }

    @Test fun sameInstantIsSharedByBoth() {
        val g = game(DuelLevel.SMALL, DuelLevel.SMALL); val r = g.next(); g.show(0L)
        g.tap(SUN, r.sides[SUN].right, 700L); assertEquals(DuelTap.RIGHT, g.tap(MOON, r.sides[MOON].right, 750L))
        val e = g.settle(751L)!!; assertEquals(-1, e.winner); assertEquals(0, e.lead); assertEquals(1, g.waves[0]); assertEquals(1, g.waves[1])
    }

    @Test fun endsAtFiveGroundsOrAtTheFirstWaveAfterATie() {
        val g = game(DuelLevel.TINY, DuelLevel.BIG); var e = win(g, SUN); repeat(4) { assertFalse(e.over); e = win(g, SUN) }
        assertTrue(e.over); assertEquals(SUN, g.winner); assertEquals(DuelGame.GOAL, g.lead)
        val t = game(DuelLevel.SMALL, DuelLevel.SMALL); repeat(DuelGame.ROUNDS) { assertFalse(win(t, it % 2).over) }
        assertTrue(t.golden); assertTrue(win(t, MOON).over); assertEquals(MOON, t.winner)
    }

    @Test fun aSideFarBehindGetsAHand() {
        val g = game(DuelLevel.BIG, DuelLevel.BIG); val full = g.choicesOf(MOON)
        repeat(3) { win(g, SUN) }
        assertEquals(full - 1, g.choicesOf(MOON)); assertEquals(full, g.choicesOf(SUN))
        assertEquals(0, g.waitOf(MOON)); assertEquals(2 * DuelGame.CATCH_UP, g.waitOf(SUN))
    }

    @Test fun neverTheSameTaskTwiceAndAllOfThemComeUp() {
        val g = game(DuelLevel.SMALL, DuelLevel.BIG, 5); val seen = HashSet<DuelTask>(); var last: DuelTask? = null
        for (k in 0 until DuelGame.ROUNDS) { win(g, k % 2); val t = g.round!!.task; assertNotEquals(last, t); last = t; seen.add(t) }
        assertEquals(DuelTask.entries.size, seen.size)
    }

    @Test fun missingContentRemovesOnlyItsTask() {
        val g = DuelGame(listOf(DuelLevel.SMALL, DuelLevel.SMALL), DuelContent(content.colours, content.animals, emptyList(), content.things), Random(2))
        repeat(DuelGame.ROUNDS) { win(g, it % 2); assertNotEquals(DuelTask.LETTER, g.round!!.task) }
    }

    @Test fun playersStayAtTheirEndOfThePhone() {
        // téléphone : debout, puis tourné par le système
        assertEquals(0, DuelTable.turn(0, tall = true, tallAtRest = true)); assertEquals(-90, DuelTable.turn(1, tall = false, tallAtRest = true))
        assertEquals(180, DuelTable.turn(2, tall = true, tallAtRest = true)); assertEquals(90, DuelTable.turn(3, tall = false, tallAtRest = true))
        // tablette couchée au repos
        assertEquals(-90, DuelTable.turn(0, tall = false, tallAtRest = false)); assertEquals(180, DuelTable.turn(1, tall = true, tallAtRest = false))
        // fenêtre partagée : le grand côté l'emporte toujours
        for (r in 0..3) for (tall in listOf(true, false)) for (rest in listOf(true, false)) assertEquals(tall, abs(DuelTable.turn(r, tall, rest)) % 180 == 0)
    }

    @Test fun cardsFillTheirPlace() {
        assertEquals(2 to 2, DuelTable.grid(4, 360f, 300f, 10f).let { it.first to it.second })
        assertEquals(1 to 4, DuelTable.grid(4, 360f, 80f, 10f).let { it.first to it.second })
        for (n in 2..9) { val (r, c, s) = DuelTable.grid(n, 340f, 210f, 8f); assertTrue(r * c >= n); assertTrue(s * c + 8f * (c - 1) <= 340.5f); assertTrue(s * r + 8f * (r - 1) <= 210.5f) }
    }
}
