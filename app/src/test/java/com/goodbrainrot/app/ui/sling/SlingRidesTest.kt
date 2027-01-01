package com.goodbrainrot.app.ui.sling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max

/** Chariots, étagères, cachettes et balançoires : ils bougent doucement, la tour y tient, un choc la fait tomber. */
class SlingRidesTest {
    private val moving = Towers.ALL.filter { it.rides.isNotEmpty() }
    private fun sim(t: Tower) = SlingSim().also { it.load(t, if (t.world == Worlds.SKY) 9f else 0f) }
    private fun settle(s: SlingSim) { var k = 0; while (k < 480 && (k < 60 || !s.calm())) { s.step(); k++ } }

    @Test fun twoMovingTowersInEachSettingAndTheOldOnesStay() {
        for (w in 0 until Worlds.COUNT) assertEquals(2, moving.count { it.world == w })
        // les étoiles sont rangées sous ces noms : aucun ne doit disparaître, et leur ordre ne change pas
        val old = "m_first m_giraffe m_pyramid m_robot m_gate m_cow m_hen m_castle m_giants b_octopus b_wobble b_icecream b_heart b_sand b_crab b_duck b_whale b_spiral s_snowman s_wall s_moon s_penguin s_domino s_cyclops s_mammoth s_palace s_fan k_rocket k_bunch k_alien k_star k_unicorn k_planks k_rainbow k_castle k_bridge".split(" ")
        assertEquals(old, Towers.ALL.filter { it.rides.isEmpty() }.map { it.id })
        for (t in moving) { assertTrue(t.id, t.rides.size <= Rides.MAX); for (r in t.rides) assertTrue(r.count > 0) }
    }

    @Test fun aMinuteWithoutAShotAndNothingFalls() {
        for (t in moving) {
            val s = sim(t); val p = s.p; val n = s.rides.n
            val lo = FloatArray(n) { 1e9f }; val hi = FloatArray(n) { -1e9f }; var fast = 0f; var jerk = 0f; val was = FloatArray(n); var woke = 0; var drift = 0f
            repeat(3600) {
                s.step()
                for (k in 0 until n) {
                    val b = s.rides.body[k]; val r = t.rides[k]; val at = if (r.kind == Ride.LIFT) p.py[b] else p.px[b]; lo[k] = minOf(lo[k], at); hi[k] = max(hi[k], at)
                    val v = if (r.kind == Ride.LIFT) p.vy[b] else p.vx[b]; fast = max(fast, abs(v)); jerk = max(jerk, abs(v - was[k])); was[k] = v
                    // chaque cube est exactement là où son support l'emmène
                    for (i in r.first until r.first + r.count) drift = max(drift, abs(p.px[i] - s.x0[i]) + abs(p.py[i] - s.y0[i]) + abs(p.pz[i] - s.z0[i]))
                }
                if (p.awakeCount > 0) woke++
            }
            println("%-8s fastest %.2f, sharpest %.3f, drift %.4f, awake %d, travel %s".format(t.id, fast, jerk, drift, woke, (0 until n).joinToString { "%.2f".format(hi[it] - lo[it]) }))
            assertEquals("${t.id} falls by itself", 0, s.fallenN); assertTrue("${t.id} drifts $drift", drift < 0.05f); assertEquals("${t.id} wakes up", 0, woke)
            for (k in 0 until n) assertTrue("${t.id} support $k hardly moves", hi[k] - lo[k] > 1.6f * t.rides[k].reach)
            assertTrue("${t.id} too fast: $fast", fast < 1.7f); assertTrue("${t.id} jerks: $jerk", jerk < 0.05f)
        }
    }

    /** Réveillée en pleine course, la tour freine avec son support et reste debout ; puis il repart. */
    @Test fun wokenWhileRollingTheTowerStillStands() {
        for (t in moving) for (at in listOf(150, 330, 510)) {
            val s = sim(t); repeat(at) { s.step() }
            for (i in 0 until s.blocks) s.p.wake(i)
            repeat(900) { s.step() }
            assertEquals("${t.id} woken at $at", 0, s.fallenN)
            var v = 0f; repeat(300) { s.step(); for (k in 0 until s.rides.n) { val b = s.rides.body[k]; v = max(v, abs(s.p.vx[b]) + abs(s.p.vy[b])) } }
            assertTrue("${t.id} never starts again", v > 0.3f)
        }
    }

    /** Un joueur qui attend plus ou moins longtemps avant de viser le milieu de ce qui reste : il gagne avec chaque fruit. */
    @Test fun everyMovingTowerIsWinnable() {
        for (t in moving) { val line = StringBuilder("%-8s %2d blocks:".format(t.id, t.blocks.size))
            for (f in 0 until Fruit.COUNT) for (wait in listOf(40, 200)) {
                val s = sim(t); var throws = 0
                while (s.fallenN < s.need && throws < 9) {
                    repeat(wait) { s.step() }
                    if (s.fallenN >= s.need) break
                    val up = (0 until s.blocks).filter { s.p.alive[it] && !s.fallen[it] }
                    val a = up.minByOrNull { abs(s.p.py[it] - s.height() * 0.55f) + 0.3f * abs(s.p.px[it]) }!!
                    val time = (SlingSim.SLING_Z - 0.7f) / 22f
                    s.launch(f, 0f, SlingSim.SLING_Y, SlingSim.SLING_Z, s.p.px[a] / time, (s.p.py[a] - SlingSim.SLING_Y) / time - SlingSim.GRAVITY * time / 2f, -22f); throws++; settle(s)
                }
                line.append(" $f:$throws"); assertTrue("${t.id} fruit $f: ${s.fallenN}/${s.need} after $throws throws", s.fallenN >= s.need)
                for (k in 0 until s.rides.n) { val b = s.rides.body[k]; assertTrue(s.p.alive[b]); assertTrue(abs(s.p.px[b]) < 7f) }
            }
            println(line) }
    }

    /** La pastèque dans le flanc du chariot le bouscule, et la copie du moteur joue exactement la même suite. */
    @Test fun theWatermelonShovesTheCart() {
        val s = sim(Towers.byId("m_cart")!!); repeat(60) { s.step() }; val c = SlingSim(); c.copyFrom(s)
        val b = s.rides.body[0]; val z = s.p.pz[b]
        for (x in listOf(s, c)) { x.launch(Fruit.WATERMELON, 0f, SlingSim.SLING_Y, SlingSim.SLING_Z, 0f, 1.6f, -24f); repeat(200) { x.step() } }
        assertTrue("pushed ${z - s.p.pz[b]}", z - s.p.pz[b] > 0.15f)
        for (i in 0 until s.p.n) assertEquals(s.p.px[i], c.p.px[i], 0f)
    }
}
