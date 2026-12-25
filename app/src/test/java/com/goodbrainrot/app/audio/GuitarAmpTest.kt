package com.goodbrainrot.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

class GuitarAmpTest {
    private val string = ShortArray(44100 * 2) { (sin(2 * PI * 196 * it / 44100) * exp(-it / 22050.0) * 20000).toInt().toShort() }
    private fun run(amp: GuitarAmp, seconds: Double): FloatArray {
        val out = FloatArray((seconds * 48000).toInt() / 192 * 384); val b = FloatArray(384)
        for (i in out.indices step 384) { amp.render(b, 192); b.copyInto(out, i) }
        return out
    }
    private fun played(vararg fx: Pair<AmpEffect, Float>, pickup: Float = 0f): FloatArray {
        val amp = GuitarAmp(48000); for ((e, v) in fx) amp.set(e, v); amp.pickup = pickup
        run(amp, 0.3); amp.pluck(0, string, 44100, 1.0); return run(amp, 1.0)
    }

    @Test fun `each knob changes the sound and stays within bounds`() {
        val plain = played()
        for (e in AmpEffect.entries) for (v in listOf(0.33f, 1f)) {
            val a = played(e to v)
            assertTrue("$e finite", a.all { it.isFinite() && abs(it) <= 1f })
            val diff = a.indices.sumOf { abs(a[it] - plain[it]).toDouble() } / a.size
            assertTrue("$e at $v is heard: $diff", diff > 0.004)
        }
        for (p in listOf(-1f, 1f)) assertTrue(played(pickup = p).indices.sumOf { abs(played(pickup = p)[it] - plain[it]).toDouble() } / plain.size > 0.004)
    }

    @Test fun `all knobs up with six strings stays finite and ends in silence`() {
        val amp = GuitarAmp(48000); for (e in AmpEffect.entries) amp.set(e, 1f)
        repeat(20) { for (s in 0 until 6) amp.pluck(s, string, 44100, 1.0 + s * 0.12); assertTrue(run(amp, 0.1).all { it.isFinite() && abs(it) <= 1f }) }
        run(amp, 12.0)
        assertFalse(amp.sounding)
    }

    @Test fun `a dated note starts at its sample`() {
        val amp = GuitarAmp(48000); run(amp, 0.1)
        amp.pluck(0, string, 44100, 1.0, at = amp.time + 4800)
        val a = run(amp, 0.3)
        val first = a.indices.first { abs(a[it]) > 1e-4f } / 2
        assertEquals(4800.0, first.toDouble(), 12.0)
    }

    @Test fun `silence is quick`() {
        val amp = GuitarAmp(48000); amp.set(AmpEffect.ECHO, 1f); amp.pluck(0, string, 44100, 1.0); run(amp, 0.5)
        amp.silence(); run(amp, 0.2)
        assertTrue(run(amp, 0.1).all { abs(it) < 0.002f })
    }
}
