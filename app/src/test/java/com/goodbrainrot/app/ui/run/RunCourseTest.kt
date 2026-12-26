package com.goodbrainrot.app.ui.run

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** La course de la mine : toujours différente, toujours possible, et douce avec les plus jeunes. */
class RunCourseTest {
    private fun run(seed: Int, mode: RunMode, seconds: Int, pilot: Boolean = true, act: (RunSim) -> Unit = {}): RunSim { val s = RunSim(seed, mode, true); s.pilot = pilot; s.running = true; var k = 0; while (k++ < seconds * 60 && !s.caught) { act(s); s.update(1f / 60f) }; return s }

    @Test fun `every course can be run without a single knock`() { for (m in RunMode.ALL) for (seed in 1..30) { val s = run(seed, m, 120); val hits = s.cues.count { it == Cue.HIT || it == Cue.FALL }; assertEquals("mode ${m.id} seed $seed at ${s.s} m", 0, hits) } }

    @Test fun `one seed gives one course and another seed another`() {
        fun plan(seed: Int) = RunCourse(seed, RunMode.ALL[1]).also { it.grow(900f) }.ranks.map { r -> r.at to r.lanes.toList() }
        assertEquals(plan(4), plan(4)); assertTrue(plan(4) != plan(5))
    }

    @Test fun `a lane or a gesture always gets through`() { for (m in RunMode.ALL) for (seed in 1..60) { val c = RunCourse(seed, m); c.grow(2500f); assertTrue(c.ranks.size > 20); for (r in c.ranks) assertTrue("closed at ${r.at}", r.lanes.any { it != Bar.FULL }) } }

    @Test fun `no obstacle inside a sharp turn`() { for (m in RunMode.ALL) for (seed in 1..40) { val c = RunCourse(seed, m); c.grow(2500f); for (t in c.pieces.filter { it.place == Place.TURN }) assertFalse(c.ranks.any { it.end > t.at && it.at < t.at + t.len }) } }

    @Test fun `speed only ever rises, more softly for the youngest`() {
        for (m in RunMode.ALL) { var v = 0f; for (s in 0..6000 step 50) { val n = m.speed(s.toFloat()); assertTrue(n >= v - 1e-4f); v = n } }
        for (s in 0..4000 step 200) { assertTrue(RunMode.ALL[0].speed(s.toFloat()) < RunMode.ALL[1].speed(s.toFloat())); assertTrue(RunMode.ALL[1].speed(s.toFloat()) < RunMode.ALL[2].speed(s.toFloat())) }
    }

    @Test fun `the youngest is never caught, even without a gesture`() { for (seed in 1..10) assertFalse(run(seed, RunMode.ALL[0], 90, pilot = false).caught) }

    @Test fun `an older child who does nothing ends up caught`() { assertTrue((1..10).all { run(it, RunMode.ALL[1], 120, pilot = false).caught }) }
}
