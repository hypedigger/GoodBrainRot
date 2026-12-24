package com.goodbrainrot.app.ui.broom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BroomFlightTest {
    private val dt = 1f / 60f
    /** Un pilote tout simple : le doigt posé quand le bon chemin, un peu plus loin, est au-dessus de là où le balai va. */
    private fun pilot(f: BroomFlight) { f.hold = f.course.path(f.x + f.speed * 0.30f + 0.3f) > f.mid + f.vy * 0.20f }
    private fun free(mode: BroomMode) = BroomFlight(BroomCourse(1, mode))

    @Test fun `holding climbs, releasing glides down, both with weight`() {
        for (m in BroomMode.ALL) { val f = free(m); f.hold = true; f.step(dt); assertTrue("no jump of speed", f.vy < m.up * 0.2f); repeat(20) { f.step(dt) }; assertTrue(f.vy > 1f); assertTrue(f.pitch > 0f); val top = f.vy; f.hold = false; f.step(dt); assertTrue("still rising just after release", f.vy > top * 0.5f); repeat(60) { f.step(dt) }; assertTrue(f.vy < 0f) }
    }
    @Test fun `the broom stays in the air, whatever the finger does`() {
        for (m in BroomMode.ALL) for (h in listOf(true, false)) { val f = free(m); f.hold = h; repeat(600) { f.step(dt); assertTrue(f.y in 0.9f..BroomCourse.TOP) } }
    }
    @Test fun `flight does not depend on the frame rate`() {
        val a = free(BroomMode.ALL[2]); val b = free(BroomMode.ALL[2]); a.hold = true; b.hold = true; repeat(60) { a.step(1 / 120f) }; repeat(15) { b.step(1 / 30f) }; assertEquals(a.y, b.y, 0.12f); assertEquals(a.x, b.x, 0.05f)
    }
    @Test fun `every passage can be flown without a bump, in every mode`() {
        for (m in BroomMode.ALL) for (seed in 0 until 60) { val f = BroomFlight(BroomCourse(seed, m)); var steps = 0; while (f.x < m.seg * 11f && !f.home && steps++ < 60 * 500) { pilot(f); f.step(dt); assertEquals("mode ${m.id} seed $seed x ${f.x} y ${f.y} path ${f.course.path(f.x)}", 0, f.bumps); if (steps % 200 == 0) f.course.forget(f.x) }; if (m.gentle) assertTrue(f.home) }
    }
    @Test fun `a bump costs stars and gives a shield, never the game while stars are left`() {
        val f = free(BroomMode.ALL[1]); f.stars = 20; var bumps = 0; f.heard = { e, _, _ -> if (e == BroomFlight.Ev.BUMP) { bumps++; assertTrue(f.shield > 2f) } }; var n = 0; while (bumps == 0 && n++ < 9000) f.step(dt); assertEquals(1, bumps); assertTrue(f.stars in 8..16); assertFalse(f.over)
    }
    @Test fun `no star left, a bump ends the run, but never in gentle mode`() {
        val f = free(BroomMode.ALL[2]); var n = 0; while (!f.over && n++ < 60 * 400) { f.stars = 0; f.step(dt) }; assertTrue(f.over)
        val g = free(BroomMode.ALL[0]); n = 0; while (!g.home && n++ < 60 * 400) { g.stars = 0; g.step(dt); assertFalse(g.over) }; assertTrue("the gentle tour ends at home", g.home)
    }
    @Test fun `the gentle tour lasts about two minutes`() { val f = free(BroomMode.ALL[0]); while (!f.home) { pilot(f); f.step(dt) }; assertTrue("${f.time}", f.time in 85f..190f) }
    @Test fun `the right arch gives a spell, a wrong one nothing and costs nothing`() {
        for (m in BroomMode.ALL) for (want in 0 until m.lanes) { val f = free(m); f.heard = { e, _, _ -> if (e == BroomFlight.Ev.ASK) f.course.arches.first { it.chosen == -2 }.good = 0 }; f.course.grow(200f); val q = f.course.arches.first(); var n = 0
            while (q.chosen == -2 && n++ < 9000) { val near = q.x - f.x < f.speed * 2.6f; if (near) f.hold = q.ys[want] > f.mid + f.vy * 0.25f else pilot(f); val s = f.stars; f.step(dt); assertTrue(f.stars >= s) }
            assertEquals("mode ${m.id}", want, q.chosen); assertEquals(if (want == 0) 1 else 0, f.right); assertEquals(want == 0, f.spell != null); assertEquals(0, f.bumps) }
    }
    @Test fun `arches leave room around them and do not overlap`() {
        for (m in BroomMode.ALL) for (seed in 0 until 30) { val c = BroomCourse(seed, m); c.grow(m.seg * 10f); assertTrue(c.arches.size >= 9); for (q in c.arches) { for (o in c.obst) assertTrue(abs(o.x - q.x) > m.speed(q.x) * 0.8f); for (i in 1 until q.ys.size) assertTrue(q.ys[i - 1] - q.ys[i] >= q.r * 2f) } }
    }
    @Test fun `moving obstacles never enter the passage`() {
        for (seed in 0 until 20) { val m = BroomMode.ALL[2]; val c = BroomCourse(seed, m); c.grow(1500f); assertTrue(c.obst.any { it.sway > 0f }); for (o in c.obst) for (i in 0 until 40) { val t = o.tipAt(i * 0.37f); val p = c.path(o.x); if (o.low) assertTrue(p - t >= m.gap(o.x) - 0.01f) else assertTrue(t - p >= m.gap(o.x) - 0.01f) } }
    }
    @Test fun `the surprise zones are free of obstacles`() { for (m in BroomMode.ALL) { val c = BroomCourse(3, m); c.grow(m.seg * 6f); for (o in c.obst) { val s = c.surpriseAt(o.x); assertFalse("${o.x}", o.x > s && o.x < s + c.surpriseLong) } } }
    @Test fun `same seed, same course`() { val a = BroomCourse(9, BroomMode.ALL[1]); val b = BroomCourse(9, BroomMode.ALL[1]); a.grow(400f); b.grow(100f); b.grow(400f); assertEquals(a.obst.map { it.x to it.tip }, b.obst.map { it.x to it.tip }) }
}
