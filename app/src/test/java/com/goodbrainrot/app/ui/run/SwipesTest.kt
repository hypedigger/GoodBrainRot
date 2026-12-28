package com.goodbrainrot.app.ui.run

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SwipesTest {
    private val far = 50f
    /** Fait passer le doigt par ces points, en huit pas chacun, et rend les gestes reconnus. */
    private fun draw(vararg way: Pair<Float, Float>, rest: Long = 0L): List<Int> {
        val w = Swipes(far, 0f, 0f, 0L); val out = ArrayList<Int>(); var t = 0L; var x = 0f; var y = 0f
        for ((tx, ty) in way) { for (i in 1..8) { t += 8; w.move(x + (tx - x) * i / 8f, y + (ty - y) * i / 8f, t).let { if (it != Swipes.NONE) out += it } }; x = tx; y = ty; t += rest }
        return out
    }
    @Test fun aLongSwipeCountsOnce() {
        assertEquals(listOf(Swipes.LEFT), draw(-400f to 20f)); assertEquals(listOf(Swipes.RIGHT), draw(400f to -60f))
        assertEquals(listOf(Swipes.UP), draw(30f to -400f)); assertEquals(listOf(Swipes.DOWN), draw(-60f to 400f))
    }
    @Test fun aShortQuickFlickIsEnough() { val w = Swipes(far, 0f, 0f, 0L); assertEquals(Swipes.LEFT, w.move(-60f, 5f, 16L)) }
    @Test fun oneFingerCanTurnWithoutLifting() {
        assertEquals(listOf(Swipes.LEFT, Swipes.UP), draw(-200f to 0f, -200f to -200f)); assertEquals(listOf(Swipes.LEFT, Swipes.RIGHT), draw(-200f to 0f, 0f to 0f))
    }
    @Test fun theSameWayTwiceAfterAShortRest() { assertEquals(listOf(Swipes.LEFT, Swipes.LEFT), draw(-120f to 0f, -240f to 0f, rest = 200L)) }
    @Test fun aRestingThumbDoesNothing() { val w = Swipes(far, 0f, 0f, 0L); for (i in 1..200) assertEquals(Swipes.NONE, w.move((i % 3) * 2f, (i % 2) * 2f, i * 8L)); assertFalse(w.used) }
    /** Un saut ou une glissade demandés pendant le saut précédent ne sont pas perdus. */
    @Test fun gesturesMadeInTheAirAreKept() {
        for (m in RunMode.ALL.drop(1)) { val s = RunSim(3, m); s.running = true; repeat(60) { s.update(1 / 60f) }; s.jump(); s.update(1 / 60f); assertEquals(true, s.jumping); s.slide(); var n = 0; while (!s.sliding && n++ < 60) s.update(1 / 60f); assertEquals("mode ${m.id}", true, s.sliding) }
    }
}
