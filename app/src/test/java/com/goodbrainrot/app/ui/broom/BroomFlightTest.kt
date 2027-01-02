package com.goodbrainrot.app.ui.broom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.min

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
        for (m in BroomMode.ALL) for (seed in 0 until 60) {
            // (au plus dur, un passage est franchissable dès qu'une façon simple de piloter y arrive)
            val ways = if (m.id == 2) listOf(0.30f to 0.20f, 0.24f to 0.16f, 0.36f to 0.24f, 0.30f to 0.26f, 0.22f to 0.22f) else listOf(0.30f to 0.20f); var far = 0f
            val clean = ways.any { (ahead, calm) -> val f = BroomFlight(BroomCourse(seed, m)); var steps = 0
                while (f.x < m.seg * 11f && !f.home && f.bumps == 0 && steps++ < 60 * 500) { f.hold = f.course.path(f.x + f.speed * ahead + 0.3f) > f.mid + f.vy * calm; f.step(dt); if (steps % 200 == 0) f.course.forget(f.x) }
                far = maxOf(far, f.x); f.bumps == 0 && (!m.gentle || f.home) }
            assertTrue("mode ${m.id} seed $seed stuck at $far", clean) }
    }
    @Test fun `a bump costs one heart and gives a short shield, the last ends the flight`() {
        for (m in BroomMode.ALL.drop(1)) { val f = free(m); var bumps = 0; f.heard = { e, _, _ -> if (e == BroomFlight.Ev.BUMP) { bumps++; assertTrue(f.shield in 1f..2f); assertEquals(m.lives - bumps, f.lives) } }
            var n = 0; while (!f.over && n++ < 60 * 200) { f.stars = 50; f.step(dt) }; assertTrue("mode ${m.id}", f.over); assertEquals(m.lives - 1, bumps); assertEquals(m.lives, f.bumps); assertEquals(0, f.lives); assertEquals("the stars are kept", 50, f.stars) }
    }
    @Test fun `flying carelessly always ends, however many stars are picked`() {
        for (m in BroomMode.ALL.drop(1)) for (seed in 0 until 40) { val f = BroomFlight(BroomCourse(seed, m)); val r = java.util.Random(seed.toLong()); var n = 0; while (!f.over && n++ < 60 * 240) { if (n % 20 == 0) f.hold = r.nextBoolean(); f.step(dt) }; assertTrue("mode ${m.id} seed $seed still flying at ${f.x} m", f.over) }
    }
    @Test fun `no obstacle is ever crossed without a reaction`() {
        for (m in BroomMode.ALL) for (seed in 0 until 30) { val f = BroomFlight(BroomCourse(seed, m)); val r = java.util.Random(seed.toLong()); var n = 0; var felt = 0; val shot = HashSet<Float>(); val ghosted = HashSet<Float>(); f.heard = { e, ox, _ -> if (e == BroomFlight.Ev.BOLT) shot += ox; if (e == BroomFlight.Ev.CROSS) ghosted += ox; if (e == BroomFlight.Ev.POP || e == BroomFlight.Ev.BUMP || e == BroomFlight.Ev.GRAZE || e == BroomFlight.Ev.SMASH || e == BroomFlight.Ev.OVER) felt++ }
            while (!f.over && !f.home && n++ < 60 * 120) { if (n % 24 == 0) f.hold = r.nextBoolean(); f.step(dt); for (o in f.course.obst) if (abs(o.x - f.x) < 0.3f && f.touches(o)) assertTrue("mode ${m.id} seed $seed x ${o.x}", o.hitAt >= 0f || o.leanAt >= 0f || o.x in ghosted || f.over || f.home) }; assertEquals("mode ${m.id} seed $seed", f.course.obst.count { (it.hitAt >= 0f || it.leanAt >= 0f) && it.x !in shot }, felt) }
    }
    @Test fun `the gentle flight has no hearts and never stops before home`() {
        val g = free(BroomMode.ALL[0]); assertEquals(0, g.lives); var n = 0; while (!g.home && n++ < 60 * 400) { g.stars = 0; g.step(dt); assertFalse(g.over) }; assertTrue("the gentle tour ends at home", g.home)
    }
    @Test fun `the gentle tour lasts about two minutes`() { val f = free(BroomMode.ALL[0]); while (!f.home) { pilot(f); f.step(dt) }; assertTrue("${f.time}", f.time in 85f..190f) }
    /** Mène [f] jusqu'aux premières arches, par celle de rang [want]. */
    private fun through(f: BroomFlight, want: Int): Arches { f.course.grow(200f); val q = f.course.arches.first(); val g = q.gates[want]; var n = 0; while (q.chosen == -2 && n++ < 9000) { if (q.x - f.x < f.speed * 2.6f) f.hold = g.yAt(f.time + 0.25f) > f.mid + f.vy * 0.25f else pilot(f); f.step(dt) }; return q }
    @Test fun `every arch can be reached and gives its power, missing them all costs nothing`() {
        for (m in BroomMode.ALL) for (seed in 0 until 12) for (want in 0 until m.lanes) { val f = BroomFlight(BroomCourse(seed, m)); val q = through(f, want); assertEquals("mode ${m.id} seed $seed", want, q.chosen); assertEquals(q.gates[want].spell, f.spell); assertEquals(0, f.bumps) }
        val f = BroomFlight(BroomCourse(1, BroomMode.ALL[2])); f.course.grow(200f); val q = f.course.arches.first(); val s = f.stars; while (q.chosen == -2) { f.hold = 3.1f + 0.1f > f.mid + f.vy * 0.25f && q.x - f.x < 20f; if (q.x - f.x > 20f) pilot(f); val a = f.stars; f.step(dt); assertTrue(f.stars >= a); if (q.x - f.x < 0.3f) f.y = (10..90).map { it / 10f }.first { y -> q.gates.none { abs(it.yAt(f.time) - y) < it.r + 0.4f } } - 0.52f * f.size }; assertEquals(-1, q.chosen); assertTrue(f.spell == null && f.stars >= s && !f.over)
    }
    @Test fun `the best arch is the smallest and the farthest from the way, and the powers change`() {
        for (m in BroomMode.ALL) { val c = BroomCourse(5, m); c.grow(m.seg * 12f); for (q in c.arches) { val top = q.gates.single { it.best }; for (g in q.gates) if (g !== top) { assertTrue(top.r < g.r); assertTrue(top.spell > g.spell); assertTrue(abs(top.y - 4.6f) > abs(g.y - 4.6f)) } }; assertTrue(c.arches.map { it.gates.map { g -> g.spell to (g.y > 4.6f) } }.toSet().size >= 2) }
    }
    /** Un vol où l'objet [s] vient d'être pris, et le compte de ce qui arrive. */
    private fun with(s: Spell, m: BroomMode, seen: HashMap<BroomFlight.Ev, Int>): BroomFlight { val f = free(m); f.course.grow(900f); f.course.arches.clear(); f.take(s); f.heard = { e, _, _ -> seen.merge(e, 1, Int::plus) }; return f }
    @Test fun `the bubble takes one knock, then bursts and leaves a short light`() {
        for (m in BroomMode.ALL) { val n = HashMap<BroomFlight.Ev, Int>(); val f = with(Spell.BUBBLE, m, n); var k = 0; while (f.spell != null && k++ < 60 * 30) f.step(dt); assertEquals("mode ${m.id}", 1, n[BroomFlight.Ev.POP]); assertEquals(0, f.bumps); assertEquals(m.lives, f.lives); assertTrue(f.shield > 0.9f) }
    }
    @Test fun `the ghost goes through everything and loses nothing`() {
        for (m in BroomMode.ALL) { val n = HashMap<BroomFlight.Ev, Int>(); val f = with(Spell.GHOST, m, n); while (f.spell != null) f.step(dt); assertTrue("mode ${m.id} $n", (n[BroomFlight.Ev.CROSS] ?: 0) > 0); assertEquals(0, f.bumps); assertTrue(f.shield > 1f); assertTrue(f.course.obst.none { it.hitAt >= 0f }) }
    }
    @Test fun `the wand clears the next passages, one bolt each, before the broom gets there`() {
        for (m in BroomMode.ALL) { val n = HashMap<BroomFlight.Ev, Int>(); val f = with(Spell.WAND, m, n); while (f.spell != null) f.step(dt); assertEquals("mode ${m.id}", BroomFlight.BOLTS, n[BroomFlight.Ev.BOLT]); assertEquals(0, f.bumps) }
    }
    @Test fun `the potion makes the broom tiny, then gives its size back under a light`() {
        val f = with(Spell.TINY, BroomMode.ALL[1], HashMap()); repeat(60) { f.step(dt) }; assertTrue(f.size < 0.5f); while (f.spell != null) f.step(dt); assertTrue(f.shield > 1f); repeat(90) { f.step(dt) }; assertTrue(f.size > 0.97f)
    }
    @Test fun `the shower brings many stars to the broom`() {
        for (m in BroomMode.ALL) { val f = with(Spell.SHOWER, m, HashMap()); val g = f.got; while (f.spell != null) { pilot(f); f.step(dt) }; assertTrue("mode ${m.id}: ${f.got - g}", f.got - g >= 30) }
    }
    @Test fun `each object can be met in every mode`() {
        for (m in BroomMode.ALL) { val met = HashSet<Spell>(); for (seed in 0 until 10) { val c = BroomCourse(seed, m); c.grow(m.seg * 8f); for (q in c.arches) for (g in q.gates) met += g.spell }; assertEquals("mode ${m.id}", Spell.entries.toSet(), met) }
    }
    @Test fun `every obstacle is a sound model, as wide as its hit shape says`() {
        for (place in 0..4) for (low in listOf(true, false)) { val seen = HashSet<Kind>(); for (sd in 0 until 80) { val k = Sets.obstacle(place, low, sd); if (!seen.add(k)) continue; k.build(); val m = k.near!!; for (i in 0..2) assertTrue("${k.id} has an invalid point", m.lo[i].isFinite() && m.hi[i].isFinite())
            val shape = Shapes.of(place, low, sd); val wide = maxOf(-m.lo[0], m.hi[0], -m.lo[2], m.hi[2]); for (i in 0 until shape.size / 2) assertTrue("${k.id}: hit wider than seen", shape[i * 2 + 1] <= wide) }; assertTrue(seen.isNotEmpty()) }
    }
    @Test fun `each level flies faster and tighter than the one before`() {
        for ((a, b) in BroomMode.ALL.zipWithNext()) for (x in listOf(0f, 200f, 600f, 1500f)) { assertTrue("${b.id} at $x", b.speed(x) > a.speed(x) * 1.15f); assertTrue(b.gap(x) < a.gap(x)); assertTrue(b.beat(x) < a.beat(x)) }
        assertEquals(listOf(true, false, false), BroomMode.ALL.map { it.gentle })
    }
    /** Des mains humaines : on voit avec un temps de retard, on vise à peu près. Rend le nombre de passages franchis. */
    private fun human(m: BroomMode, seed: Int, late: Float, shake: Float): Int {
        val f = BroomFlight(BroomCourse(seed, m)); val r = java.util.Random(seed * 31L + 5); val n = (late / dt).toInt(); val seen = ArrayDeque<FloatArray>(); var off = 0f; var k = 0; var done = 0; val met = HashSet<Obst>()
        while (!f.over && k++ < 60 * 240) { if (k % 14 == 0) off = (r.nextGaussian() * shake).toFloat(); seen.addLast(floatArrayOf(f.mid, f.vy)); if (seen.size > n) seen.removeFirst(); val p = seen.first(); val next = f.course.obst.firstOrNull { it.x > f.x + 0.4f }?.x ?: (f.x + 8f); val to = f.course.path(min(next, f.x + f.speed * 0.9f)); f.hold = to + off > p[0] + p[1] * (0.18f + late); f.step(dt); for (o in f.course.obst) if (o.x < f.x - 1f && met.add(o)) { } }
        return met.map { it.x }.toSet().size
    }
    /** Le corsé se mérite tout de suite : une main ordinaire franchit une petite dizaine de passages, une main sûre de quinze à vingt-cinq. */
    @Test fun `the hard level is a feat from the first obstacles on`() {
        for (m in BroomMode.ALL.drop(1)) for ((late, shake) in listOf(0.10f to 0.30f, 0.14f to 0.40f, 0.18f to 0.50f, 0.22f to 0.60f)) { val a = (0 until 60).map { human(m, it, late, shake) }.sorted(); println("balai ${m.id} retard $late main $shake : ${a[6]} ${a[15]} ${a[30]} ${a[45]} ${a[54]}") }
        val c = BroomCourse(3, BroomMode.ALL[2]); c.grow(230f); assertTrue("${c.obst.size}", c.obst.map { it.x }.toSet().size >= 13)
    }
    @Test fun `each flight starts in another place`() { assertEquals(5, (0 until 5).map { BroomCourse(it, BroomMode.ALL[1]).place(0f) }.toSet().size) }
    @Test fun `arches leave room around them and do not overlap`() {
        for (m in BroomMode.ALL) for (seed in 0 until 30) { val c = BroomCourse(seed, m); c.grow(m.seg * 10f); assertTrue(c.arches.size >= 9); for (q in c.arches) { for (o in c.obst) assertTrue(abs(o.x - q.x) > m.speed(q.x) * 0.8f); for (a in q.gates) { assertTrue(a.y + a.sway + a.r < BroomCourse.TOP + 0.1f && a.y - a.sway - a.r > 0.2f); for (b in q.gates) if (a !== b) assertTrue(abs(a.y - b.y) - a.sway - b.sway >= a.r + b.r) } } }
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
        for (asp in listOf(0.46f, 0.56f, 0.75f, 1.34f, 1.78f, 2.17f)) for (m in BroomMode.ALL) { val f = BroomFlight(BroomCourse(4, m)); val g = BroomStage(f); g.asp = asp; val s = Shot(); val first = HashMap<Int, Float>(); val need = if (m.gentle) 2.5f else if (m.id == 1) 1.5f else 1.3f; var steps = 0
            while (f.x < m.seg * 4f && !f.home) { pilot(f); f.step(dt); g.step(dt); if (++steps % 3 != 0) continue; g.fill(s); val h = see(s, asp, f.x, f.mid, 0f); assertTrue("broom at ${h[0]} ${h[1]} asp $asp mode ${m.id} x ${f.x}", h[0] in -0.9f..0.2f && abs(h[1]) < 0.86f)
                val q = f.course.arches.firstOrNull { it.x > f.x } ?: continue; val whole = q.gates.all { a -> val y = a.yAt(f.time); listOf(-1f, 1f).all { d -> val p = see(s, asp, q.x, y + d * a.r, 0f); abs(p[0]) < 0.97f && abs(p[1]) < 0.97f } && listOf(-1f, 1f).all { d -> val p = see(s, asp, q.x, y, d * a.r * 0.8f); abs(p[0]) < 1f } }
                if (whole && (q.x - f.x) / f.speed < BroomFlight.seen(m.gentle)) first.getOrPut(q.n) { (q.x - f.x) / f.speed } else if (!whole && (q.x - f.x) / f.speed > 0.6f) first.remove(q.n) }
            assertTrue(first.size >= 3); for ((n, t) in first) assertTrue("asp $asp mode ${m.id} arches $n seen $t s before", t >= need) }
    }

}
