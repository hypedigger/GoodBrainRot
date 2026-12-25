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
    /** Place à l'écran (-1..1) d'un point de la scène, vu par la caméra du jeu. */
    private fun see(s: Shot, asp: Float, x: Float, y: Float, z: Float): FloatArray {
        fun unit(v: FloatArray) { val l = kotlin.math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); v[0] /= l; v[1] /= l; v[2] /= l }
        val f = FloatArray(3) { s.look[it] - s.eye[it] }; unit(f); val r = floatArrayOf(-f[2], 0f, f[0]); unit(r); val u = floatArrayOf(r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0])
        val d = floatArrayOf(x - s.eye[0], y - s.eye[1], z - s.eye[2]); fun dot(a: FloatArray) = a[0] * d[0] + a[1] * d[1] + a[2] * d[2]
        val k = kotlin.math.tan(s.fov * 0.5f * 0.0174533f) * dot(f); return floatArrayOf(dot(r) / (k * asp), dot(u) / k)
    }
    @Test fun `every arch is seen whole long before the choice, and the broom never leaves the picture`() {
        for (asp in listOf(0.46f, 0.56f, 0.75f, 1.34f, 1.78f, 2.17f)) for (m in BroomMode.ALL) { val f = BroomFlight(BroomCourse(4, m)); f.heard = { e, _, _ -> if (e == BroomFlight.Ev.ASK) f.course.arches.first { it.chosen == -2 }.good = 0 }; val g = BroomStage(f); g.asp = asp; val s = Shot(); val first = HashMap<Int, Float>(); val need = if (m.gentle) 2.5f else 1.5f; var steps = 0
            while (f.x < m.seg * 4f && !f.home) { pilot(f); f.step(dt); g.step(dt); if (++steps % 3 != 0) continue; g.fill(s); val h = see(s, asp, f.x, f.mid, 0f); assertTrue("broom at ${h[0]} ${h[1]} asp $asp mode ${m.id} x ${f.x}", h[0] in -0.9f..0.2f && abs(h[1]) < 0.86f)
                val q = f.course.arches.firstOrNull { it.x > f.x } ?: continue; val whole = q.ys.all { y -> listOf(-1f, 1f).all { d -> val p = see(s, asp, q.x, y + d * q.r, 0f); abs(p[0]) < 0.97f && abs(p[1]) < 0.97f } && listOf(-1f, 1f).all { d -> val p = see(s, asp, q.x, y, d * q.r * 0.8f); abs(p[0]) < 1f } }
                if (whole && (q.x - f.x) / f.speed < BroomFlight.seen(m.gentle)) first.getOrPut(q.n) { (q.x - f.x) / f.speed } else if (!whole && (q.x - f.x) / f.speed > 0.6f) first.remove(q.n) }
            assertTrue(first.size >= 3); for ((n, t) in first) assertTrue("asp $asp mode ${m.id} arches $n seen $t s before", t >= need) }
    }

    /** Les calculs du vol : toujours du niveau de l'enfant, toujours connus de la voix, et assez variés. */
    @Test fun sumsAreAllSpoken() {
        val listed = (BroomSums.PLUS + " " + BroomSums.MINUS + " " + BroomSums.HOLE).split(" "); assertEquals(listed.size, listed.toSet().size)
        val seen = HashSet<String>()
        for (level in 1..3) { val rnd = kotlin.random.Random(level); val last = ArrayDeque<String>(); val here = HashSet<String>()
            repeat(3000) { i -> val before = last.toList(); val k = BroomSums.key(BroomSums.next(level, i, last, rnd)); assertTrue(k, k in listed && k !in before); here += k }
            assertTrue("level $level: ${here.size}", here.size >= 20); seen += here }
        assertEquals(listed.toSet(), seen)
    }
}
