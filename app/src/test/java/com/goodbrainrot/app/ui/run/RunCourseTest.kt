package com.goodbrainrot.app.ui.run

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** La course de la mine : toujours différente, toujours possible, et douce avec les plus jeunes. */
class RunCourseTest {
    private fun run(seed: Int, mode: RunMode, seconds: Int, pilot: Boolean = true, act: (RunSim) -> Unit = {}): RunSim { val s = RunSim(seed, mode, true); s.pilot = pilot; s.running = true; var k = 0; while (k++ < seconds * 60 && !s.over) { act(s); s.update(1f / 60f) }; return s }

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

    @Test fun `powers come regularly, always on a free lane, never in a turn`() { for (m in RunMode.ALL) for (seed in 1..40) { val c = RunCourse(seed, m); c.grow(2500f); assertTrue("${c.gifts.size}", c.gifts.size in 12..34); assertEquals(Power.entries.toSet(), c.gifts.map { it.power }.toSet())
        for (g in c.gifts) { assertTrue(c.pieceAt(g.at).place != Place.TURN); assertFalse(c.ranks.any { g.at > it.at - 1.5f && g.at < it.end + 1.5f }); if (g.power == Power.RIDE) assertTrue(c.clear(g.at) - g.at > m.speed(g.at) * 4f) } } }

    /** Joue jusqu'à tenir ce pouvoir. */
    private fun holding(p: Power, m: RunMode = RunMode.ALL[1]): RunSim { for (seed in 1..40) { val s = RunSim(seed, m); s.pilot = true; s.running = true; var k = 0; while (k++ < 120 * 60) { s.update(1f / 60f); if (s.power == p) { s.cues.clear(); return s } } }; error("no $p") }

    @Test fun `riding the dinosaur smashes everything and never ends in a narrow place`() { var broke = 0; for (seed in 1..20) { val s = RunSim(seed, RunMode.ALL[1]); s.pilot = true; s.running = true; for (k in 0 until 150 * 60) { val was = s.riding; s.update(1f / 60f); if (s.riding) assertTrue("${s.s}", s.course.pieceAt(s.s).place.let { it == Place.LEDGE || it == Place.VIADUCT }); if (was) assertFalse(s.cues.contains(Cue.HIT)) }; broke += s.smashed }; assertTrue("$broke", broke > 15) }

    @Test fun `the helmet takes one knock instead of BrainRot`() { val s = holding(Power.HELMET); s.pilot = false; var k = 0; while (s.power == Power.HELMET && k++ < 25 * 60) s.update(1f / 60f); assertTrue(s.cues.contains(Cue.CLANG)); assertFalse(s.cues.contains(Cue.HIT)); assertFalse(s.over) }

    @Test fun `gold counts double and the magnet reaches every lane`() {
        val g = holding(Power.GOLD); val c0 = g.coins; val n0 = g.course.nuggets.count { it.got >= 0f }; var k = 0; while (g.power == Power.GOLD && k++ < 5 * 60) g.update(1f / 60f); val n = g.cues.count { it == Cue.NUGGET }; assertTrue("$n0", n > 3); assertEquals(c0 + 2 * n, g.coins)
        val m = holding(Power.MAGNET); val a = m.s + 1f; k = 0; while (m.power == Power.MAGNET && k++ < 5 * 60) m.update(1f / 60f); assertTrue(m.course.nuggets.filter { it.at > a && it.at < m.s - 1f }.all { it.got >= 0f })
    }

    @Test fun `the youngest game has an end, after a minute and a half or two`() { for (seed in 1..10) { val s = run(seed, RunMode.ALL[0], 200, pilot = false); assertTrue(s.home); assertTrue("${s.time}", s.time in 80f..150f) } }

    @Test fun `a power never lasts for ever`() { for (seed in 1..10) { val s = RunSim(seed, RunMode.ALL[2]); s.pilot = true; s.running = true; var held = 0f; var p: Power? = null; for (k in 0 until 120 * 60) { s.update(1f / 60f); if (s.power == p && p != null) held += 1f / 60f else { p = s.power; held = 0f }; if (p != null) assertTrue(held < p!!.secs + 27f) } } }
}
