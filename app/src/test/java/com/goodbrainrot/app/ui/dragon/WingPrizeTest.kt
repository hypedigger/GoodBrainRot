package com.goodbrainrot.app.ui.dragon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Les trésors des bords : souvent, des deux côtés, toujours à portée, jamais pris sans le vouloir. */
class WingPrizeTest {
    companion object {
        /** Un enfant attentif qui veut les trésors : celui du côté [side], et sinon la ligne des perles. [late] : à combien de mètres il se décide. */
        internal fun line(s: WingSim, side: Float, late: Float) {
            if (s.state != WingSim.State.FLY) { if (s.state == WingSim.State.WAIT) s.tap(); return }
            val a = s.prizes.firstOrNull { it.t > s.r - 1f && it.t < s.r + late }?.fork; val q = s.prizes.filter { it.fork == a && it.state == 0 }.let { l -> l.firstOrNull { it.x * side > 0f } ?: l.firstOrNull() }; val o = s.orbs.firstOrNull { it.got == 0f && !it.side && it.t > s.r + 6f }
            val tx = q?.x ?: o?.x ?: 0f; val ty = q?.y ?: o?.y ?: 0f; val ex = tx - (s.ox + s.vx * 0.25f); if (abs(ex) > 0.8f) s.drag((ex * 0.012f).coerceIn(-0.03f, 0.03f)); s.holding = s.oy + s.vy * 0.25f < ty; s.fireHeld = s.aim != null
        }
    }
    private val lands = 0 until WingBook.LEVELS
    private fun course(i: Int, seed: Int) = WingSimTest.land(i).course.vary(seed)

    /** Dans chaque pays, pour deux cents tirages : dans le couloir, au-dessus du sol et de l'eau, loin de la ligne et des obstacles, chemin compris. */
    @Test fun they_are_always_in_reach_whatever_the_draw() {
        for (i in lands) { var n = 0; var two = 0; var gap = 0f; var gaps = 0; var forks = 0; val kinds = IntArray(Prize.KINDS)
            for (k in 0 until 200) { val c = course(i, k * 499 + 7); val p = c.plan; val l = c.land; val by = c.prizes.groupBy { it.fork }; forks += by.size; two += by.values.count { it.size == 2 }; val at = by.values.map { it[0].t }.sorted()
                for (j in 1 until at.size) { gap = max(gap, at[j] - at[j - 1]); gaps++ }; assertTrue("${p.id} $k fourches ${at.size}", at.size >= 6); for (g in by.values) if (g.size == 2) { assertTrue(g[0].kind != g[1].kind); assertTrue((g[0].x - c.lx(g[0].t)) * (g[1].x - c.lx(g[1].t)) < 0f) }
                for (q in c.prizes) { n++; kinds[q.kind]++; val w = "${p.id} tirage $k à ${q.t} (${q.x}, ${q.y}) ${q.kind}"; assertTrue(w, abs(q.x) <= p.half(q.t) && abs(q.y) <= p.lift(q.t)); assertTrue(w, abs(q.x - c.lx(q.t)) >= Prize.CLEAR); assertTrue(w, q.t < c.stop - 40f)
                    var u = q.t - 48f; while (u <= q.t + 14f) { val a = mix(c.lx(u), q.x, step01(q.t - 48f, q.t - 10f, u)); assertTrue("$w obstacle à $u", c.free(u, a, q.y)); u += 2f }
                    val g = l.at(p.px(q.t) + q.x, q.t); assertTrue("$w sol $g", p.py(q.t) + q.y > max(g, p.water) + 4f)
                    if (q.kind == Prize.RUSH) assertTrue("$w vent dans un pilier", c.blocks.none { it.t - q.t in 0f..185f && abs(it.x - p.px(it.t)) < it.rx + 8f }) } }
            assertTrue("${WingSimTest.land(i).plan.id} : $gap m sans fourche", gap < 460f); println("TRESORS ${WingSimTest.land(i).plan.id} : ${forks / 200f} fourches par vol, ${100 * two / forks} % à deux côtés, écart moyen ${"%.0f".format((WingSimTest.land(i).course.stop - 190f) / (forks / 200f))} m, le plus grand $gap m, sortes ${kinds.toList()}"); assertTrue("deux côtés", two > forks * 0.4f); assertTrue("sortes ${WingSimTest.land(i).plan.id}", kinds.withIndex().all { (k, v) -> v > (if (k == Prize.RUSH) 0 else n / 6) }) /* (le coup de vent demande une longue place sans colonne : rare dans les salles) */ }
    }
    /** Rien de ce qui est dessiné (ponts, colonnes, troncs, arches, rochers) ne touche un trésor : distance aux vrais triangles. */
    @Test fun nothing_drawn_ever_touches_them() {
        for (i in lands) { val l = WingSimTest.land(i); val set = l.set; val pts = ArrayList<FloatArray>(); for (k in 0 until 40) for (q in course(i, k * 911 + 3).prizes) pts += floatArrayOf(l.plan.px(q.t) + q.x, l.plan.py(q.t) + q.y, -q.t); val worst = HashMap<Mesh, Pair<Float, FloatArray>>()
            val near = ArrayList<FloatArray>(); val r = FloatArray(3)
            for (row in set.rows) { val m = row.mesh; val v = FloatArray(m.verts * 3); for (a in 0 until m.verts) for (b in 0..2) v[a * 3 + b] = m.data.getFloat(a * Mesh.STRIDE + b * 4)
                for (j in 0 until row.n) { val o = j * Row.N; val s = row.a[o + 3]; if (s <= 0f) continue; near.clear(); for (p in pts) if (sqrt((p[0] - row.a[o]).let { it * it } + (p[1] - row.a[o + 1]).let { it * it } + (p[2] - row.a[o + 2]).let { it * it }) < m.radius * s + 3f) near += p; if (near.isEmpty()) continue
                    val t = FloatArray(m.verts * 3); for (a in 0 until m.verts) { Q.rot(row.a, o + 4, v[a * 3] * s, v[a * 3 + 1] * s, v[a * 3 + 2] * s, r, 0); for (b in 0..2) t[a * 3 + b] = r[b] + row.a[o + b] }
                    for (f in 0 until m.count / 3) { val a = index(m, f * 3) * 3; val b = index(m, f * 3 + 1) * 3; val c = index(m, f * 3 + 2) * 3; for (p in near) { val d = triangle(p, t, a, b, c); if (d < (worst[m]?.first ?: 3f)) worst[m] = Pair(d, p + floatArrayOf(p[0] - row.a[o], p[1] - row.a[o + 1], p[2] - row.a[o + 2], s)) } } } }
            // les arbres, triangle par triangle, avec l'allure que l'image leur donne
            var leaf = 99f; var lp: FloatArray? = null
            for (k in 0..1) { val m = WingArt.trees[k * 3]; val top = m.hi[1]; val out = maxOf(m.hi[0], -m.lo[0], m.hi[2], -m.lo[2]) * 1.42f; for (e in l.first[k][0] until l.first[k][Land.TX * Land.TT]) { val o = e * Land.TREE; val a = l.trees; val s = a[o + 3]; if (s <= 0f) continue; val w = s * Solids.wide(a, o); val h = s * Solids.tall(a, o)
                near.clear(); for (p in pts) if (abs(p[0] - a[o]) < out * w + 3f && abs(p[2] - a[o + 2]) < out * w + 3f && p[1] > a[o + 1] - 3f && p[1] < a[o + 1] + top * h + 3f) near += p; if (near.isEmpty()) continue
                val c = cos(a[o + 4]); val n = sin(a[o + 4]); val t = FloatArray(m.verts * 3); for (v in 0 until m.verts) { val x = m.data.getFloat(v * Mesh.STRIDE) * w; val y = m.data.getFloat(v * Mesh.STRIDE + 4) * h; val z = m.data.getFloat(v * Mesh.STRIDE + 8) * w; t[v * 3] = c * x + n * z + a[o]; t[v * 3 + 1] = y + a[o + 1]; t[v * 3 + 2] = -n * x + c * z + a[o + 2] }
                for (f in 0 until m.count / 3) for (p in near) { val d = triangle(p, t, index(m, f * 3) * 3, index(m, f * 3 + 1) * 3, index(m, f * 3 + 2) * 3); if (d < leaf) { leaf = d; lp = p } } } }
            println("PRES ${l.plan.id} : " + worst.entries.joinToString(" ; ") { "forme ${it.key.verts} pts rayon ${it.key.radius} à ${"%.1f".format(it.value.first)} m de ${it.value.second.toList()} (écart ${it.value.second[0] - l.plan.px(-it.value.second[2])}, ${it.value.second[1] - l.plan.py(-it.value.second[2])})" } + " ; arbres $leaf ${lp?.toList()}")
            assertTrue("${l.plan.id} : une forme touche un trésor", worst.values.all { it.first >= 3f }); assertTrue("${l.plan.id} : une branche à $leaf m", leaf >= 2.5f)
        }
    }
    private fun index(m: Mesh, k: Int): Int = when (val b = m.index) { is java.nio.ShortBuffer -> b.get(k).toInt() and 0xFFFF; is java.nio.IntBuffer -> b.get(k); is java.nio.ByteBuffer -> if (m.wide) b.getInt(k * 4) else b.getShort(k * 2).toInt() and 0xFFFF; else -> throw IllegalStateException() }
    /** Distance d'un point à un triangle (sommets et plan). */
    private fun triangle(p: FloatArray, v: FloatArray, a: Int, b: Int, c: Int): Float {
        val ux = v[b] - v[a]; val uy = v[b + 1] - v[a + 1]; val uz = v[b + 2] - v[a + 2]; val wx = v[c] - v[a]; val wy = v[c + 1] - v[a + 1]; val wz = v[c + 2] - v[a + 2]; val px = p[0] - v[a]; val py = p[1] - v[a + 1]; val pz = p[2] - v[a + 2]
        if (abs(px) > 60f + abs(ux) + abs(wx)) return 99f; var best = 99f; for (i in 0..6) for (j in 0..6 - i) { val s = i / 6f; val t = j / 6f; val x = px - ux * s - wx * t; val y = py - uy * s - wy * t; val z = pz - uz * s - wz * t; best = min(best, x * x + y * y + z * z) }; return sqrt(best)
    }

    private fun fly(s: WingSim, play: (WingSim) -> Unit) { var n = 0; var done = false; while (!done && n++ < 30 * 260) { play(s); s.step(1 / 30f); while (true) { val e = s.poll() ?: break; if (e.type == WingEvent.DONE) done = true } }; assertTrue(done) }
    @Test fun a_child_who_wants_them_gets_them() {
        for (band in 0..2) { var got = 0; var all = 0; for (i in lands) for (seed in intArrayOf(3, 777, 54321)) for (side in floatArrayOf(-1f, 1f)) { val l = WingSimTest.land(i); val s = WingSim(l.plan, l, band, false, seed); fly(s) { line(it, side, if (band == 0) 60f else 70f) }; val n = s.prizes.map { it.fork }.distinct().size; got += s.prizes.filter { it.state == 1 }.map { it.fork }.distinct().size; all += n; assertEquals("${l.plan.id} $band $seed", 3, s.stars); assertTrue("${l.plan.id} $band $seed chocs ${s.bumps}", s.bumps <= 4); if (seed == 3) println("${l.plan.id} âge $band côté $side : ${s.prizeN}/$n trésors, ${s.score}/${s.par}, ${s.bumps} chocs") }
            println("VISES âge $band : $got/$all"); assertTrue("âge $band $got/$all", got >= all * (if (band == 2) 0.95f else 0.97f)) }
    }
    /** Un tout petit coup de doigt vers le trésor, puis plus rien : à 3 ans, l'aide finit le chemin. */
    @Test fun one_push_is_enough_for_the_youngest() {
        var got = 0; var all = 0; for (i in lands) for (seed in intArrayOf(5, 999)) { val l = WingSimTest.land(i); val s = WingSim(l.plan, l, 0, false, seed); val pushed = HashSet<Int>(); val miss = StringBuilder()
            fly(s) { for (z in it.prizes) if (z.state == 0 && z.fork in pushed && z.t in it.r - it.speed / 30f..it.r) if (s.prizes.none { p -> p.fork == z.fork && p.state == 1 }) miss.append(" (${(z.t).toInt()} : ${(z.x - it.ox).toInt()}, ${(z.y - it.oy).toInt()} pick ${it.pick != null} half ${it.half(it.r)})"); val q = it.prizes.firstOrNull { q -> q.state == 0 && q.t > it.r && q.t < it.r + 62f }; if (q != null && pushed.add(q.fork)) for (k in 0 until 1) it.drag(if (q.x > 0f) 0.12f else -0.12f); if (it.state == WingSim.State.WAIT) it.tap() }; got += s.prizeN; all += pushed.size; println("  ${l.plan.id} $seed manqués : ${miss}") }
        println("UN COUP DE DOIGT : $got/$all"); assertTrue("$got/$all", got >= all * 0.9f)
    }
    /** L'aide ne ramasse rien sur les bords, même le doigt posé tout le vol. */
    @Test fun help_never_takes_one_by_itself() {
        for (i in lands) for (band in 0..2) for (seed in intArrayOf(1, 42, 3131, 88888)) for (hold in booleanArrayOf(false, true)) { val l = WingSimTest.land(i); val s = WingSim(l.plan, l, band, false, seed); fly(s) { it.holding = hold; if (it.state == WingSim.State.WAIT) it.tap() }; assertEquals("${l.plan.id} $band $seed $hold ${s.prizes.filter { it.state == 1 }.map { listOf(it.t, it.x, it.y) }} chocs ${s.bumps}", 0, s.prizeN); assertTrue("perles ${l.plan.id} $band $seed $hold", s.orbs.count { it.side && it.taken } <= s.bumps) }
    }
    /** Chaque trésor fait ce qu'il promet, tout de suite. */
    @Test fun each_one_does_something() {
        val l = WingSimTest.land(0); for (kind in 0 until Prize.KINDS) { var seen = false; for (seed in 1..40) { if (seen) break; val s = WingSim(l.plan, l, 1, false, seed); val q = s.prizes.firstOrNull { it.kind == kind } ?: continue; s.r = q.t - 1f; s.ox = q.x; s.oy = q.y; s.drag(0.001f); val a = s.score; val n = s.orbs.size; val v = s.speed; s.step(1 / 30f); if (q.state != 1) continue; seen = true
            assertTrue(s.score - a >= Prize.POINTS); when (kind) { Prize.MAGNET -> { assertTrue(s.orbs.size > n + 8); val b = s.orbN; repeat(150) { s.step(1 / 30f) }; assertTrue("aimant ${s.orbN - b}", s.orbN - b >= 10) }; Prize.BLAZE -> { assertEquals(Prize.BLAZE_T, s.blaze); repeat(60) { s.step(1 / 30f) }; assertEquals("elle attend", Prize.BLAZE_T, s.blaze); s.fireHeld = true; s.step(1 / 30f); assertTrue(s.strong); repeat(200) { s.step(1 / 30f) }; assertEquals(0f, s.blaze) }; Prize.RUSH -> { repeat(30) { s.step(1 / 30f) }; assertTrue("${s.speed} $v", s.speed > v + 15f) }; else -> assertEquals(Prize.GOLD, s.score - a) } }; assertTrue("sorte $kind", seen) }
    }
}
