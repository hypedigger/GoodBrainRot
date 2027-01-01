package com.goodbrainrot.app.ui.sling

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Uniquement le vrai geste du doigt ([SlingSim.aim]) : ce qu'on voit devant soi doit pouvoir être touché. */
class SlingReachTest {
    private fun sim(t: Tower) = SlingSim().also { world = t.world; it.load(t, if (t.world == Worlds.SKY) 9f else 0f) }
    private fun settle(s: SlingSim) { var k = 0; while (k < 480 && (k < 60 || !s.calm())) { s.step(); k++ } }
    private val v = FloatArray(3); private var world = 0
    private fun gesture(s: SlingSim, x: Float, p: Float) { s.near(); SlingSim.aim(x, p, s.height(), v, s.nearD, s.nearY) }

    /** Premier cube touché par un fruit de rayon [r] lâché avec ce geste, -1 si c'est le sol. */
    private fun first(s: SlingSim, x0: Float, pull: Float, r: Float): Int {
        gesture(s, x0, pull); var x = 0f; var y = SlingSim.SLING_Y; var z = SlingSim.SLING_Z; var vy = v[1]; val h = 1f / 120f; val p = s.p
        while (z > -12f) {
            x += v[0] * h; y += vy * h; z += v[2] * h; vy += SlingSim.GRAVITY * h
            for (i in 0 until s.blocks) if (p.alive[i]) {
                val o = i * 9; val a = x - p.px[i]; val b = y - p.py[i]; val c = z - p.pz[i]
                if (abs(p.rot[o] * a + p.rot[o + 3] * b + p.rot[o + 6] * c) < p.hx[i] + r && abs(p.rot[o + 1] * a + p.rot[o + 4] * b + p.rot[o + 7] * c) < p.hy[i] + r && abs(p.rot[o + 2] * a + p.rot[o + 5] * b + p.rot[o + 8] * c) < p.hz[i] + r) return i
            }
            if (y < r && (world != Worlds.SKY || x * x + z * z < 81f)) return -1
        }
        return -1
    }

    @Test fun theNearestBlockCanAlwaysBeHit() {
        val missed = ArrayList<String>()
        for (t in Towers.ALL) {
            val s = sim(t); val front = (0 until s.blocks).maxByOrNull { s.p.pz[it] + s.p.hz[it] }!!; val z = s.p.pz[front] + s.p.hz[front]
            for (f in 0 until Fruit.COUNT) {
                val hit = HashSet<Int>(); for (i in -20..20) for (p in 2..20) hit.add(first(s, i / 20f, p / 20f, Fruit.RADIUS[f]))
                // n'importe lequel des cubes de la première rangée fait l'affaire
                if (hit.none { it >= 0 && s.p.pz[it] + s.p.hz[it] > z - 0.2f }) missed.add("${t.id}/$f")
                if (f == 0) println("%-11s front z %.1f, %d of %d blocks reached first".format(t.id, z, hit.count { it >= 0 }, s.blocks))
            }
        }
        assertTrue("out of reach: $missed", missed.isEmpty())
    }

    /** Les dominos : une traction faible touche le premier, et un seul tir couche toute la file. */
    @Test fun aRealGestureStartsTheWholeChain() {
        val weak = ArrayList<String>()
        for (id in listOf("m_giants", "b_spiral", "s_domino", "s_fan", "k_bridge")) { val t = Towers.byId(id)!!; val line = StringBuilder("%-9s %2d blocks:".format(id, t.blocks.size)); var all = 0
            for (f in 0 until Fruit.COUNT) { var best = 0; var how = ""
                for (i in -3..3) for (p in listOf(0.15f, 0.25f, 0.4f, 0.6f, 0.8f, 1f)) { val s = sim(t); gesture(s, i / 6f, p); s.launch(f, 0f, SlingSim.SLING_Y, SlingSim.SLING_Z, v[0], v[1], v[2]); settle(s); if (s.fallenN > best) { best = s.fallenN; how = "$i/$p" } }
                all = maxOf(all, best); line.append(" $best($how)") }
            println(line); if (all < t.blocks.size * 0.6f) weak.add("$id $all") }
        assertTrue("weak chains: $weak", weak.isEmpty())
    }
}
