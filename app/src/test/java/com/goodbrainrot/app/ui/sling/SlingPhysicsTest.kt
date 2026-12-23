package com.goodbrainrot.app.ui.sling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/** Le moteur du lance-pastèque : piles stables, frottement, sommeil, pas de traversée, déterminisme, énergie sage. */
class SlingPhysicsTest {
    private fun Phys.run(steps: Int) { repeat(steps) { step() } }

    @Test fun aBoxFallsAndRestsOnTheGround() {
        val p = Phys(); val b = p.box(0f, 5f, 0f, 0.6f, 0.5f, 0.6f, 1f)
        p.run(240)
        assertEquals(0.5f, p.py[b], 0.02f); assertFalse("asleep", p.awake[b]); assertEquals(1f, p.rot[4], 0.01f)
    }

    @Test fun aTallStackStandsStillThenSleeps() {
        val p = Phys(); val n = 12
        val b = IntArray(n) { p.box(0f, 0.5f + it, 0f, 0.6f, 0.5f, 0.6f, 1f) }
        p.run(600)
        for (i in 0 until n) {
            // (douze cubes empilés se tassent d'un demi pour cent en se posant, puis plus rien ne bouge)
            assertEquals("height $i", 0.5f + i, p.py[b[i]], 0.09f)
            assertTrue("drift $i ${p.px[b[i]]}", abs(p.px[b[i]]) < 0.02f && abs(p.pz[b[i]]) < 0.02f)
            assertFalse("asleep $i", p.awake[b[i]])
        }
    }

    @Test fun aBlockSlidesOnIceButNotOnWood() {
        fun slide(f: Float): Float {
            val p = Phys(); p.groundFriction = f
            val b = p.box(0f, 0.5f, 0f, 0.5f, 0.5f, 0.5f, 1f); p.friction[b] = f; p.vx[b] = 6f
            p.run(300); return p.px[b]
        }
        val wood = slide(0.6f); val ice = slide(0.05f)
        // v² / (2 µ g) : 2,3 unités sur le bois
        assertEquals(36f / (2f * 0.6f * 13f), wood, 0.35f); assertTrue("ice $ice", ice > wood * 6f)
    }

    @Test fun aFastFruitNeverTunnels() {
        for (speed in intArrayOf(20, 35, 55)) {
            val p = Phys(); p.gy = 0f
            val wall = p.box(0f, 2f, 0f, 3f, 2f, 0.1f, 0f)
            val f = p.ball(0.2f, 2f, 8f, 0.3f, 4f); p.linDamp[f] = 0f; p.vz[f] = -speed.toFloat()
            p.run(120)
            assertTrue("speed $speed z ${p.pz[f]}", p.pz[f] > 0.2f); assertTrue(p.alive[wall])
        }
    }

    @Test fun aBallBouncesAsMuchAsItsMaterial() {
        val p = Phys(); p.groundBounce = 0f
        val b = p.ball(0f, 5.5f, 0f, 0.5f, 1f); p.bounce[b] = 0.8f; p.linDamp[b] = 0f
        var low = false; var up = 0f
        repeat(150) { p.step(); if (p.py[b] < 0.7f) low = true; if (low && p.vy[b] > 0f && p.py[b] > up) up = p.py[b] }
        assertEquals(0.5f + 5f * 0.64f, up, 0.45f)
    }

    @Test fun aHitWakesTheWholePileAndRemovingASupportToo() {
        val p = Phys()
        val b = IntArray(5) { p.box(0f, 0.5f + it, 0f, 0.5f, 0.5f, 0.5f, 1f) }
        p.sleepAll(); p.run(120)
        assertTrue(b.none { p.awake[it] }); assertEquals(4.5f, p.py[b[4]], 0f)
        p.remove(b[0]); assertTrue(p.awake[b[4]])
        p.run(200); assertEquals(3.5f, p.py[b[4]], 0.1f)
    }

    @Test fun energyNeverExplodes() {
        // un tas lâché en vrac, cubes enfoncés les uns dans les autres : ça se range, ça ne saute pas
        val p = Phys()
        for (i in 0 until 40) {
            val b = p.box(SlingSim.rnd(i, 1) * 3f, 1f + SlingSim.rnd(i, 2) * 8f, SlingSim.rnd(i, 3) * 3f, 0.5f, 0.4f, 0.9f, 1f)
            p.orient(b, SlingSim.rnd(i, 4), SlingSim.rnd(i, 5), SlingSim.rnd(i, 6), 1f)
        }
        var fastest = 0f
        repeat(900) { p.step(); for (i in 0 until p.n) fastest = maxOf(fastest, sqrt(p.vx[i] * p.vx[i] + p.vy[i] * p.vy[i] + p.vz[i] * p.vz[i])) }
        assertTrue("fastest $fastest", fastest < 20f)
        for (i in 0 until p.n) assertTrue("below ground ${p.py[i]}", p.py[i] > 0.3f)
        assertTrue("still awake ${p.awakeCount}", p.awakeCount <= 3)
    }

    @Test fun twoRunsAreIdenticalToTheLastBit() {
        fun run(copyAt: Int): Long {
            var s = SlingSim(); s.load(Towers.byId("m_castle")!!, 0f)
            s.launch(Fruit.WATERMELON, 0f, 2.3f, 15f, 0.4f, 7f, -22f)
            for (k in 0 until 360) {
                if (k == copyAt) { val c = SlingSim(); c.p.box(1f, 1f, 1f, 1f, 1f, 1f, 1f); c.step(); c.copyFrom(s); s = c }
                s.step()
            }
            var h = 17L
            for (i in 0 until s.p.n) if (s.p.alive[i]) for (v in floatArrayOf(s.p.px[i], s.p.py[i], s.p.pz[i], s.p.qw[i], s.p.vx[i])) h = h * 31 + v.toRawBits()
            return h * 31 + s.fallenN
        }
        val a = run(-1)
        assertEquals(a, run(-1)); assertEquals("copied before the hit", a, run(20)); assertEquals("copied in the middle of the collapse", a, run(75))
    }
}
