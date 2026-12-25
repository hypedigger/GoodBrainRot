package com.goodbrainrot.app.ui.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** La dose décide de tout : ce qui sort, combien, et si ça tient. */
class LabVolcanoTest {
    private fun run(m: VolcanoMix, seconds: Float = 30f): Float { var top = 0f; repeat((seconds * 60).toInt()) { m.step(1 / 60f); top = maxOf(top, m.rate) }; return top }

    @Test fun nothingHappensWithOnlyOneOfTheTwo() {
        val a = VolcanoMix().apply { addSoda(2f); addSoap(1f) }; run(a); assertEquals(0f, a.made, 0f); assertEquals(2f, a.soda, 0f)
        val b = VolcanoMix().apply { addVinegar(2f) }; run(b); assertEquals(VolcanoMix.Size.NONE, b.size)
    }
    @Test fun theDoseChangesTheEruption() {
        fun size(d: Float, soap: Float) = VolcanoMix().apply { addSoda(d); addVinegar(d); addSoap(soap) }.also { run(it) }.size
        assertEquals(VolcanoMix.Size.BURP, size(0.25f, 1f)); assertEquals(VolcanoMix.Size.VOLCANO, size(0.55f, 1f)); assertEquals(VolcanoMix.Size.FLOOD, size(1.6f, 1f))
        assertEquals("without soap the gas escapes", VolcanoMix.Size.BURP, size(0.55f, 0f))
    }
    @Test fun moreSprayFasterEruption() { val a = VolcanoMix().apply { addSoda(0.5f); addVinegar(0.5f); addSoap(1f) }; val b = VolcanoMix().apply { addSoda(2f); addVinegar(2f); addSoap(1f) }; assertTrue(run(b) > 3f * run(a)) }
    @Test fun theScarcerOneStopsItAndMoreStartsItAgain() {
        val m = VolcanoMix().apply { addSoda(2f); addVinegar(0.5f); addSoap(1f) }; run(m, 60f); val first = m.made; assertEquals(1.5f, m.soda, 0.02f); assertFalse(m.busy); m.addVinegar(0.5f); run(m, 60f); assertEquals(2f * first, m.made, 0.03f)
    }
    @Test fun dosesAreCapped() { val m = VolcanoMix(); repeat(100) { m.addSoda(1f); m.addSoap(1f) }; assertEquals(VolcanoMix.MAX, m.soda, 0f); assertTrue(m.body <= 1f); assertTrue(m.level <= 1f) }
    @Test fun twoColoursMix() { val m = VolcanoMix(); m.addDye(0xFF0000, 1f); m.addDye(0xFFFF00, 1f); val g = (m.rgb shr 8) and 255; assertTrue("orange, g=$g", g in 90..165); m.reset(); assertFalse(m.coloured) }

    private fun foam() = Foam(100, 100, 0.06f, -3f, -3f, 2f) { x, z -> Cone.height(x - Cone.X, z - Cone.Z) }
    private fun pour(f: Foam, vol: Float, seconds: Float = 4f) { val n = (seconds * 60).toInt(); f.busy = true; repeat(n) { f.well(vol / n, 0xFFFFFF); f.step(1 / 60f) }; f.busy = false }
    @Test fun aBigDoseCoversMoreThanASmallOne() { val a = foam(); pour(a, 0.1f); val b = foam(); pour(b, 1.6f); assertTrue("${a.covered()} ${b.covered()}", b.covered() > 4 * a.covered()) }
    @Test fun foamIsNeitherCreatedNorNegative() { val f = foam(); pour(f, 0.6f); assertTrue("volume ${f.volume}", f.volume in 0.3f..0.7f); for (h in f.h) assertTrue(h >= 0f && h < 1.5f) }
    @Test fun withoutSoapItGoesDownWithSoapItStays() { val a = foam().apply { body = 0f }; pour(a, 0.4f); val b = foam(); pour(b, 0.4f); val v = b.volume; repeat(360) { a.step(1 / 60f); b.step(1 / 60f) }; assertTrue("thin ${a.volume}", a.volume < 0.12f); assertTrue("soapy ${b.volume} / $v", b.volume > 0.6f * v) }
    @Test fun itSinksBackIntoTheCrater() { val f = foam(); pour(f, 0.8f); val high = f.top(Cone.X, Cone.Z); repeat(60 * 14) { f.step(1 / 60f) }; assertTrue("$high -> ${f.top(Cone.X, Cone.Z)}", f.top(Cone.X, Cone.Z) < Cone.TOP) }
    @Test fun theSpongeCleans() { val f = foam(); pour(f, 0.6f); val v = f.volume; repeat(20) { f.wipe(Cone.X, Cone.Z + 0.9f, 0.6f, 0.5f) }; assertTrue(f.volume < v); assertTrue(f.at(Cone.X, Cone.Z + 0.9f) < 0.01f); f.clear(); f.step(0.02f); assertEquals(0f, f.volume, 0f) }

    @Test fun aTiltedVesselPoursOnlyWhenTheSurfacePassesTheLip() {
        val v = Props.carafe; val m = FloatArray(16); val lip = FloatArray(3); fun head(roll: Float, fill: Float): Float { M4.set(m, 0f, 0f, 0f, 1f, 0f, 0f, -roll); M4.apply(m, v.lipX, v.lipY, 0f, lip); return v.surface(m, fill) - lip[1] }
        assertTrue(head(0f, 0.66f) < 0f); assertTrue(head(1.85f, 0.66f) > 0f); assertTrue("less liquid, more tilt", head(1.2f, 0.2f) < head(1.2f, 0.66f))
    }
}
