package com.goodbrainrot.app.ui.ball

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le score : la taille, la chaîne, les trouvailles, et le double des dix dernières secondes. */
class ToyScoreTest {
    @Test fun biggerIsWorthMore() { var was = 0; for (n in floatArrayOf(0.08f, 0.35f, 0.6f, 1.4f, 3.5f, 7.6f)) { val v = ToyScore.value(n); assertTrue("$n: $v", v > was); was = v }; assertEquals(1, ToyScore.value(0.02f)) }

    @Test fun calmPlayNeverMultiplies() { val s = ToyScore(false); repeat(60) { s.pick(0.35f, 0.5f, -1, false) }; assertEquals(60 * ToyScore.value(0.35f), s.points); assertEquals(1, s.times); assertFalse(s.tick(500f, true, 500f)) }

    @Test fun chainClimbsThenSlipsOneStepAtATime() {
        val s = ToyScore(true); repeat(ToyScore.LINK * 2) { s.pick(0.35f, 0.5f, -1, false) }; assertEquals(3, s.times)
        repeat(200) { s.pick(0.35f, 0.5f, -1, false) }; assertEquals(ToyScore.TOP, s.times)
        s.tick(0.01f, true, 1f); s.tick(ToyScore.HOLD, true, 3f); assertTrue(s.times >= 3); repeat(300) { s.tick(0.1f, true, 9f) }; assertEquals(1, s.times)
        val n = s.chain; s.pick(0.08f, 0.02f, -1, false); assertEquals("a crumb does not hold the chain", n, s.chain)
    }

    @Test fun theClockWaitsForTheFirstMove() {
        val s = ToyScore(true); s.tick(1f, false, 1f); assertEquals(ToyScore.RACE_T, s.left, 0f); s.tick(1f, true, 2f); assertEquals(ToyScore.RACE_T - 1f, s.left, 1e-3f)
        s.tick(ToyScore.RACE_T - 6f, false, 100f); assertTrue(s.last); val was = s.points; assertEquals(2 * (ToyScore.value(1f) + 300), s.pick(1f, 0.05f, 2, false)); assertTrue(s.points > was && s.rare[2]); assertTrue(s.tick(9f, false, 120f))
    }

    @Test fun everyModeHasItsOwnBoard() { assertEquals(3, setOf("ball_sunny", ToyScore.key("ball_sunny", false), ToyScore.key("ball_sunny", true)).size) }
}
