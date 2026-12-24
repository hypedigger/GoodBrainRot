package com.goodbrainrot.app.ui.body

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class BodyTripTest {
    private fun main(s: Float): Int { val z = FloatArray(9); BodyTrip.zones(s, z); return z.indices.maxByOrNull { z[it] }!! }

    @Test fun `the apple goes through the body in the true order`() {
        assertEquals(listOf(Place.MOUTH, Place.THROAT, Place.STOMACH, Place.INTESTINE, Place.BLOOD, Place.HEART, Place.LUNGS, Place.BRAIN), Place.entries.sortedBy { it.s })
        // chaque étape s'arrête bien dans son organe (le cœur se regarde d'abord du dehors, depuis la poitrine)
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 7, 8), Place.entries.map { main(it.s) })
    }

    @Test fun `the corridor is always open and never jumps`() {
        var s = -12f; var last = BodyTrip.radius(s)
        while (s < BodyTrip.END) { val r = BodyTrip.radius(s); assertTrue("closed at $s: $r", r > 1.4f); assertTrue("wall jumps at $s", abs(r - last) < 0.9f); last = r; s += 0.1f }
    }

    @Test fun `the path gives a straight frame everywhere`() {
        val f = FloatArray(12)
        for (k in -100..3000) { BodyTrip.frame(k / 10f, f)
            for (a in 0..2) { val o = 3 + a * 3; assertEquals(1f, sqrt(f[o] * f[o] + f[o + 1] * f[o + 1] + f[o + 2] * f[o + 2]), 1e-3f) }
            assertEquals(0f, f[3] * f[6] + f[4] * f[7] + f[5] * f[8], 1e-3f); assertEquals(0f, f[3] * f[9] + f[4] * f[10] + f[5] * f[11], 1e-3f) }
    }

    @Test fun `every ride starts and ends softly and never goes back`() {
        for (a in Place.entries) for (b in Place.entries) if (a != b) {
            assertEquals(a.s, BodyTrip.ride(a.s, b.s, 0f), 1e-3f); assertEquals(b.s, BodyTrip.ride(a.s, b.s, 1f), 1e-3f)
            var last = a.s; val way = if (b.s > a.s) 1f else -1f
            for (i in 1..400) { val s = BodyTrip.ride(a.s, b.s, i / 400f); assertTrue("$a -> $b", (s - last) * way >= -1e-3f); last = s }
            assertTrue(BodyTrip.seconds(a.s, b.s) in 3f..12f)
        }
    }

    @Test fun `the heart beats boum-boum and rests`() {
        val v = List(200) { BodyTrip.beat(it / 200f) }
        assertTrue(v.all { it in 0f..1f }); assertTrue(v.max() > 0.95f); assertEquals(0f, v.last(), 1e-3f)
        assertEquals("two thumps", 2, (1 until 199).count { v[it] > 0.3f && v[it] > v[it - 1] && v[it] >= v[it + 1] })
        assertEquals(BodyTrip.beat(0.2f), BodyTrip.beat(7.2f), 1e-3f)
    }

    @Test fun `blood turns bright in the lungs`() { assertEquals(0f, BodyTrip.fresh(Place.HEART.s), 0f); assertEquals(1f, BodyTrip.fresh(Place.BRAIN.s), 0f) }

    @Test fun `the reward waits for every place`() {
        val all = Place.entries.map { it.name }.toSet()
        assertTrue(BodyTrip.complete(all)); for (p in all) assertFalse(BodyTrip.complete(all - p))
    }
}
