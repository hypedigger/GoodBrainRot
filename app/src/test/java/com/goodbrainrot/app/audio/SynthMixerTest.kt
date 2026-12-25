package com.goodbrainrot.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class SynthMixerTest {
    private fun tone(n: Int, amp: Double = 0.5) = ShortArray(n) { (sin(2 * PI * 440 * it / 44100) * amp * 32767).toInt().toShort() }
    private fun peak(b: FloatArray) = b.maxOf { abs(it) }

    @Test fun `every note of a fast slide is heard`() {
        val m = SynthMixer(48000); val b = FloatArray(384)
        // quinze touches en moins d'une demi-seconde, chacune d'une seconde
        repeat(15) { m.play(tone(44100), 44100, 1f); repeat(8) { m.render(b, 192) }; assertEquals(it + 1, m.sounding) }
    }

    @Test fun `loud together never clips`() {
        val m = SynthMixer(48000); val b = FloatArray(384)
        repeat(24) { m.play(tone(44100, 0.9), 44100, 1f) }
        repeat(100) { m.render(b, 192); assertTrue(peak(b) <= 0.99f) }
    }

    @Test fun `the oldest note leaves when there are too many, and silence stops everything`() {
        val m = SynthMixer(48000); val b = FloatArray(384)
        repeat(60) { m.play(tone(44100), 44100, 1f); m.render(b, 192) }
        assertEquals(SynthMixer.VOICES, m.sounding)
        m.silence(); repeat(12) { m.render(b, 192) }
        assertFalse(m.busy); assertEquals(0f, peak(b), 0f)
    }

    @Test fun `a sound ends by itself`() {
        val m = SynthMixer(48000); val b = FloatArray(384)
        m.play(tone(4410), 4410, 1f); assertTrue(m.busy)
        repeat(30) { m.render(b, 192) }   // 120 ms
        assertFalse(m.busy)
    }
}
