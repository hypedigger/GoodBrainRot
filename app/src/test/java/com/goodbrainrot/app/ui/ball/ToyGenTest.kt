package com.goodbrainrot.app.ui.ball

import com.goodbrainrot.app.ui.hole.HoleKinds
import com.goodbrainrot.app.ui.hole.HoleTown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Les lieux tirés au sort : quelle que soit la graine, un lieu crédible, sans chevauchement, qu'on peut finir. */
class ToyGenTest {
    private class Place(val name: String, val plan: ToyPlan, val o: BallObjects) { val all = plan.book.ALL }
    private fun each(seeds: Int, act: (Place) -> Unit) {
        for (seed in 1..seeds) { for (t in 0 until BallTown.COUNT) { val p = BallTown.of(t, seed * 977); act(Place("ball ${p.id} $seed", p, p.objects())) }; for (t in 0 until HoleTown.COUNT) { val p = HoleTown.of(t, seed * 977); act(Place("hole ${p.id} $seed", p, p.objects())) } }
    }
    private fun real(p: Place) = (0 until p.o.n).filter { p.o.state[it] == BallObjects.WORLD && p.o.lapR[it] <= 0f }

    @Test fun nothingOverlapsNorBlocksTheTraffic() {
        val bad = ArrayList<String>()
        each(SEEDS) { p ->
            val o = p.o; val l = real(p); val probe = Placer(p.plan); val lapped = (0 until o.n).filter { o.lapR[it] > 0f }
            for (i in l) assertTrue(p.name + " outside", o.x[i] * o.x[i] + o.z[i] * o.z[i] < p.plan.radius * p.plan.radius && o.y[i] == 0f)
            // par cases de 4 m, pour ne comparer que des voisins
            val cells = l.groupBy { ((o.x[it] + 100f) / 4f).toInt() * 1000 + ((o.z[it] + 100f) / 4f).toInt() }
            for (i in l) {
                val k = p.all[o.kind[i]]; val a = max(k.hx, k.hz) * o.scale[i]; val far = ((a * 1.42f + 6f) / 4f).toInt() + 1; val cx = ((o.x[i] + 100f) / 4f).toInt(); val cz = ((o.z[i] + 100f) / 4f).toInt()
                for (u in cx - far..cx + far) for (v in cz - far..cz + far) for (j in cells[u * 1000 + v] ?: continue) if (j < i && between(probe, p, i, j) < 0f) bad += "${p.name}: ${k.id} and ${p.all[o.kind[j]].id} at ${o.x[i]}, ${o.z[i]}"
                for (r in lapped.map { o.lapR[it] }.distinct()) { val d = abs(sqrt((o.x[i] - p.plan.lapX).pow(2) + (o.z[i] - p.plan.lapZ).pow(2)) - r); if (d < 1.4f) bad += "${p.name}: ${k.id} on the road" }
            }
        }
        assertTrue("${bad.size}: ${bad.take(12)}", bad.isEmpty())
    }
    private fun between(q: Placer, p: Place, i: Int, j: Int): Float {
        // (le même calcul que le jeu, sur une scène d'un seul objet)
        val o = p.o; q.o.n = 0; q.o.add(p.all[o.kind[j]], o.x[j], o.z[j], o.yaw[j], o.scale[j], 0); return q.gap(p.all[o.kind[i]], o.x[i], o.z[i], o.yaw[i], o.scale[i], 0) + 1e-3f
    }

    @Test fun everythingIsWhereItBelongs() {
        each(SEEDS) { p ->
            val o = p.o; val w = p.plan
            for (i in 0 until o.n) {
                val id = p.all[o.kind[i]].id
                if (id == "boat") { if (o.state[i] == BallObjects.DECO) assertTrue(p.name + " boat on land", w.soil(o.x[i], o.z[i]) > 3f) else assertTrue(p.name + " boat far from the shore", w.soil(o.x[i], o.z[i]) in -6f..0f) }
                if (o.state[i] != BallObjects.WORLD || o.lapR[i] > 0f) continue
                if (id in listOf("house", "shop", "bighouse", "chalet", "barn", "church", "tree", "bigtop", "cow", "bench")) assertTrue("${p.name}: $id in the street", w.road(o.x[i], o.z[i]) > 0f)
                if (id == "corn") assertTrue("${p.name}: corn out of its field", w.soil(o.x[i], o.z[i]) > 0f)
                if (w is HoleTown && w.id == "beach") assertTrue("${p.name}: $id in the sea", w.soil(o.x[i], o.z[i]) < 0f)
            }
        }
    }

    @Test fun sameSeedSameTownOtherSeedOtherTown() {
        for (g in 0..1) for (t in 0..2) {
            fun make(s: Int): ToyPlan = if (g == 0) BallTown.of(t, s) else HoleTown.of(t, s)
            val p = make(5); val a = p.objects(); val b = make(5).objects(); val c = make(6).objects(); assertEquals(a.n, b.n); for (i in 0 until a.n) { assertEquals(a.kind[i], b.kind[i]); assertEquals(a.x[i], b.x[i], 0f); assertEquals(a.z[i], b.z[i], 0f); assertEquals(a.tint[i], b.tint[i]) }
            assertTrue("same place for two seeds", (0 until min(a.n, c.n)).count { a.state[it] == BallObjects.WORLD && a.kind[it] == c.kind[it] && abs(a.x[it] - c.x[it]) + abs(a.z[it] - c.z[it]) < 0.3f } < 30); assertNotEquals(p.startX + p.startZ, make(6).let { it.startX + it.startZ })
        }
    }

    /** De quoi grossir à chaque taille, et le plus petit tout près du départ. */
    @Test fun thereIsAlwaysEnoughToGrow() {
        val worst = HashMap<String, Float>(); var most = 0; var rares = 0; var places = 0
        each(SEEDS) { p ->
            val o = p.o; val w = p.plan; val l = (0 until o.n).filter { o.state[it] == BallObjects.WORLD }; most = max(most, o.n); assertTrue(p.name + " ${o.n} objects", o.n < 1400); assertTrue("${p.name}: only ${l.size}", l.size > 640)
            val steps = if (w is BallTown) w.steps else (w as HoleTown).steps; for ((k, s) in steps.withIndex()) { val c = l.count { o.kind[it] == s }; assertTrue("${p.name}: $c ${p.all[s].id}", c >= if (k == steps.size - 1) 1 else 4) }
            places++; rares += w.rares.count { it >= 0 }; for (i in w.rares) if (i >= 0) assertTrue(o.state[i] == BallObjects.WORLD)
            fun near(i: Int, d: Float) = (o.x[i] - w.startX).pow(2) + (o.z[i] - w.startZ).pow(2) < d * d
            if (w is BallTown) {
                fun need(i: Int) = p.all[o.kind[i]].need * o.scale[i]
                fun size(i: Int) = p.all[o.kind[i]].size * o.scale[i]
                val tiny = l.count { need(it) <= 0.13f && near(it, 4f) }; val small = l.count { need(it) in 0.13f..0.26f && near(it, 8f) }; val medium = l.count { need(it) in 0.26f..0.6f && near(it, 16f) }
                assertTrue("${p.name}: start $tiny $small $medium", tiny >= 80 && small >= 45 && medium >= 50)
                // sans l'élastique et en laissant la moitié des objets, la boule atteint la taille du monument
                var r = BallSim.START_R; val left = l.filter { size(it) > 0f }.sortedBy { need(it) }.filterIndexed { i, _ -> i % 2 == 0 }; for (i in left) { if (need(i) > r) break; r *= 1f + (w.gain * (size(i) / r).pow(1.5f)).coerceAtMost(0.10f) }
                val goal = p.all[steps.last()].need; worst["ball " + w.id] = min(worst["ball " + w.id] ?: 99f, r / goal)
            } else {
                val h = w as HoleTown; fun fit(i: Int) = HoleKinds.shapes[o.kind[i]].fit * o.scale[i]
                val c = (0..6).map { k -> l.count { fit(it) in h.radii[k] * 0.45f..h.radii[k] } }; assertTrue("${p.name}: $c", c.all { it >= 10 }); worst["hole " + h.id] = min(worst["hole " + h.id] ?: 99f, c.min().toFloat())
                assertTrue("${p.name}: start", l.count { fit(it) < h.radii[0] && near(it, 3.5f) } >= 40)
            }
        }
        println("worst growth $worst, at most $most objects, ${rares * 1f / places} rare finds per place"); for ((k, v) in worst) if (k.startsWith("ball")) assertTrue("$k grows to $v of its monument", v > 0.62f); assertTrue("$rares rares in $places", rares >= places * 2.9f)
    }

    /** La boule va partout : entre les maisons, une boule de chaque taille rejoint presque tout ce qu'elle sait ramasser. */
    @Test fun everythingCanBeReached() {
        for (seed in 1..SEEDS / 4) for (t in 0 until BallTown.COUNT) {
            val w = BallTown.of(t, seed * 977); val o = w.objects(); val l = (0 until o.n).filter { o.state[it] == BallObjects.WORLD && o.lapR[it] <= 0f }; fun need(i: Int) = BallKinds.ALL[o.kind[i]].need * o.scale[i]
            for (r in floatArrayOf(0.3f, 0.6f, 1.1f, 1.8f, 2.8f)) {
                val walls = l.filter { need(it) > 1.8f * r || BallKinds.ALL[o.kind[it]].boxy && need(it) > r }; val m = 260; val cell = 2f * w.radius / m; val shut = BooleanArray(m * m)
                for (i in walls) { val k = BallKinds.ALL[o.kind[i]]; val s = o.scale[i]; val e = max(k.hx, k.hz) * s * 1.42f + r; val c = cos(o.yaw[i]); val q = sin(o.yaw[i])
                    for (v in max(0, ((o.z[i] - e + w.radius) / cell).toInt())..min(m - 1, ((o.z[i] + e + w.radius) / cell).toInt())) for (u in max(0, ((o.x[i] - e + w.radius) / cell).toInt())..min(m - 1, ((o.x[i] + e + w.radius) / cell).toInt())) {
                        val px = (u + 0.5f) * cell - w.radius - o.x[i]; val pz = (v + 0.5f) * cell - w.radius - o.z[i]
                        if (k.boxy) { val a = max(0f, abs(px * c - pz * q) - k.hx * s * 0.93f); val b = max(0f, abs(px * q + pz * c) - k.hz * s * 0.93f); if (a * a + b * b < r * r) shut[v * m + u] = true } else if (px * px + pz * pz < (k.foot * s + r).pow(2)) shut[v * m + u] = true
                    } }
                val seen = BooleanArray(m * m); val todo = ArrayDeque<Int>(); fun at(x: Float) = ((x + w.radius) / cell).toInt().coerceIn(0, m - 1)
                val from = at(w.startZ) * m + at(w.startX); seen[from] = true; todo.add(from)
                while (todo.isNotEmpty()) { val c = todo.removeFirst(); val u = c % m; val v = c / m; for ((a, b) in listOf(u - 1 to v, u + 1 to v, u to v - 1, u to v + 1)) { if (a !in 0 until m || b !in 0 until m) continue; val j = b * m + a; val x = (a + 0.5f) * cell - w.radius; val z = (b + 0.5f) * cell - w.radius; if (seen[j] || shut[j] || x * x + z * z > (w.radius - 0.6f * r).pow(2)) continue; seen[j] = true; todo.add(j) } }
                val food = l.filter { need(it) in 0.3f * r..r }; var lost = 0
                for (i in food) { val e = r + BallKinds.ALL[o.kind[i]].foot * o.scale[i] + cell; var ok = false; for (v in at(o.z[i] - e)..at(o.z[i] + e)) for (u in at(o.x[i] - e)..at(o.x[i] + e)) if (seen[v * m + u] && ((u + 0.5f) * cell - w.radius - o.x[i]).pow(2) + ((v + 0.5f) * cell - w.radius - o.z[i]).pow(2) < e * e) ok = true; if (!ok) lost++ }
                assertTrue("${w.id} seed $seed r=$r: $lost of ${food.size} out of reach", lost <= 0.04f * food.size)
            }
        }
    }

    /** Les plans vus d'en haut, dans build/towns : on les regarde côte à côte. */
    @Test fun maps() {
        val dir = File("build/towns").apply { mkdirs() }
        for (g in 0..1) for (t in 0..2) for (seed in 1..3) { val w: ToyPlan = if (g == 0) BallTown.of(t, seed * 977) else HoleTown.of(t, seed * 977); draw(w, File(dir, "${if (g == 0) "ball" else "hole"}_${t}_$seed.ppm")) }
    }
    private fun draw(w: ToyPlan, f: File) {
        val m = 420; val half = w.radius + 4f; val px = ByteArray(m * m * 3); val o = w.objects(); val c = 2f * half / m
        fun set(u: Int, v: Int, rgb: Int, k: Float = 1f) { if (u in 0 until m && v in 0 until m) for (a in 0..2) px[(v * m + u) * 3 + a] = (((rgb shr (16 - 8 * a)) and 255) * k).toInt().coerceIn(0, 255).toByte() }
        for (v in 0 until m) for (u in 0 until m) { val x = (u + 0.5f) * c - half; val z = (v + 0.5f) * c - half; val md = w.mood; set(u, v, if (x * x + z * z > w.radius * w.radius) md.hill else if (w.soil(x, z) > 0f) (if (w is HoleTown && w.ground == 1) 0x3FA6C0 else 0x8A6244) else if (w.road(x, z) < 0f) md.road else if (w.spot(x, z) > 0f) md.spot0 else if (w.pave(x, z) > 0f) md.pave0 else md.grass0) }
        for (i in (0 until o.n).sortedBy { w.book.ALL[o.kind[it]].h * o.scale[it] }) {
            val k = w.book.ALL[o.kind[i]]; if (k.id == "grass" || k.id == "cloud" || k.id.startsWith("hill")) continue; val s = o.scale[i]; val a = cos(o.yaw[i]); val b = sin(o.yaw[i]); val e = max(k.hx, k.hz) * s * 1.42f; val leaf = k.id in Placer.LEAFY
            val rare = w.rares.contains(i); val rgb = if (rare) 0xFF00FF else if (leaf) 0x2F8F3C else if (k.boxy) 0xE8604A else if (k.hop) 0xFFFFFF else if (o.lapR[i] > 0f) 0x1030FF else if (o.tint[i] != 0xFFFFFF) o.tint[i] else 0xE0A040
            for (v in ((o.z[i] - e + half) / c).toInt()..((o.z[i] + e + half) / c).toInt()) for (u in ((o.x[i] - e + half) / c).toInt()..((o.x[i] + e + half) / c).toInt()) { val x = (u + 0.5f) * c - half - o.x[i]; val z = (v + 0.5f) * c - half - o.z[i]; val lx = x * a - z * b; val lz = x * b + z * a; val hx = k.hx * s; val hz = k.hz * s; if (if (k.boxy) abs(lx) < hx && abs(lz) < hz else (lx / max(hx, c)).pow(2) + (lz / max(hz, c)).pow(2) < 1f) set(u, v, rgb, if (k.boxy && lz > hz * 0.7f) 0.6f else 1f) }
        }
        for (d in -5..5) { val u = ((w.startX + half) / c).toInt(); val v = ((w.startZ + half) / c).toInt(); set(u + d, v, 0); set(u, v + d, 0) }
        f.outputStream().use { it.write("P6 $m $m 255\n".toByteArray()); it.write(px) }
    }

    private companion object { const val SEEDS = 40 }
}
