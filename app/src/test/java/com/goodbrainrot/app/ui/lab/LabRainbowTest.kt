package com.goodbrainrot.app.ui.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.sin
import kotlin.math.sqrt

class LabRainbowTest {
    private fun ray(o: Optic, t: Float, z: Float): Path { o.place(); return Path().also { Light.trace(o, t, -3f, z, 1f, 0f, 0f, 0f, 3f, it) } }
    private fun bend(p: Path) = acos(p.dx.toDouble().coerceIn(-1.0, 1.0)).toFloat()
    /** Le rayon entre par un côté et sort par l'autre, comme dans les livres : jamais moins dévié que le minimum. */
    @Test fun prismBendsAtLeastTheMinimum() { val o = Optic(false); val n = o.index(0f); val least = 2 * asin(n * sin(Math.PI / 6)) - Math.PI / 3; var low = 9f; for (k in 0 until 720) { o.turn = k * TAU / 720; val p = ray(o, 0f, 0f); if (p.n == 4 && p.power > 0.3f) low = minOf(low, bend(p)) }; assertEquals(least.toFloat(), low, 0.01f) }
    @Test fun violetBendsMoreThanRed() { val o = Optic(false); var seen = 0; for (k in 0 until 360) { o.turn = k * TAU / 360; val r = ray(o, 0f, 0f); val v = ray(o, 1f, 0f); if (r.n == 4 && v.n == 4 && r.power > 0.3f && v.power > 0.3f) { seen++; assertTrue(bend(v) > bend(r)) } }; assertTrue(seen > 20) }
    @Test fun lightNeverGrows() { for (round in listOf(true, false)) { val o = Optic(round); for (k in 0 until 200) { o.turn = k * 0.05f; val p = ray(o, 0.5f, (k % 9 - 4) * 0.1f); assertTrue(p.power in 0f..1f); assertEquals(1f, sqrt(p.dx * p.dx + p.dz * p.dz), 1e-3f) } } }
    @Test fun raysEndOnTheScreen() { val o = Optic(false); for (k in 0 until 100) { o.turn = k * 0.07f; val p = ray(o, 0.3f, 0.05f); val x = p.x[p.n - 1]; val z = p.z[p.n - 1]; assertEquals(3f, sqrt(x * x + z * z), 0.01f) } }
    @Test fun middleOfTheGlassDoesNotBend() { val p = ray(Optic(true), 0.5f, 0f); assertEquals(0f, bend(p), 1e-3f); assertTrue(p.power > 0.9f) }
    @Test fun edgeOfTheGlassSplitsColoursLessThanThePrism() {
        val g = Optic(true); val a = abs(bend(ray(g, 1f, 0.37f)) - bend(ray(g, 0f, 0.37f))); val o = Optic(false); var best = 0f
        for (k in 0 until 360) { o.turn = k * TAU / 360; val r = ray(o, 0f, 0f); val v = ray(o, 1f, 0f); if (r.n == 4 && v.n == 4 && v.power > 0.3f) best = maxOf(best, bend(v) - bend(r)) }; assertTrue(a > 0.05f); assertTrue(best > 1.5f * a)
    }
    @Test fun allColoursTogetherMakeWhite() { val f = Fan(28, 3); for (k in 0..2) assertEquals(1f, (0 until 28).map { f.tints[it * 3 + k] }.sum(), 1e-3f) }
    @Test fun rainbowGoesFromRedToViolet() { val o = FloatArray(3); Light.hue(0f, o); assertTrue(o[0] > 0.9f && o[1] < 0.1f && o[2] < 0.1f); Light.hue(0.28f, o); assertTrue(o[0] > 0.7f && o[1] > 0.7f && o[2] < 0.1f); Light.hue(1f, o); assertTrue(o[2] > 0.7f && o[0] > 0.3f && o[1] < 0.05f) }
    @Test fun lampsAddUp() { assertEquals(0xFFFF00, Light.mix(3)); assertEquals(0xFF00FF, Light.mix(5)); assertEquals(0x00FFFF, Light.mix(6)); assertEquals(0xFFFFFF, Light.mix(7)) }
    @Test fun spotsMeetOnlyWhenTheyOverlap() { val x = floatArrayOf(0f, 0.3f, 0.15f); val y = floatArrayOf(0f, 0f, 0.25f); assertTrue(Spots.meet(x, y, 0.4f, 7)); assertTrue(Spots.meet(x, y, 0.4f, 3)); x[2] = 1.5f; assertFalse(Spots.meet(x, y, 0.4f, 7)); assertTrue(Spots.meet(x, y, 0.4f, 3)); assertFalse(Spots.meet(x, y, 0.4f, 0)) }
    @Test fun whiteNeedsARealOverlap() { val x = floatArrayOf(0f, 0.6f, 0.3f); val y = floatArrayOf(0f, 0f, 0.5f); assertTrue(Spots.meet(x, y, 0.42f, 7, 0.86f)); assertFalse(Spots.meet(x, y, 0.42f, 7, 0.60f)) }
}
