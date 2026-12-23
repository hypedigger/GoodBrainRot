package com.goodbrainrot.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/** Les lèvres de la mascotte : fermées dans les silences, ouvertes sur la voix, rondes dans le grave, étirées dans l'aigu. */
class VoiceShapeTest {
    private val rate = 24_000
    private fun VoiceShape.tone(hz: Double, ms: Int, gain: Double) { for (i in 0 until rate * ms / 1000) add((gain * sin(2 * PI * hz * i / rate)).toFloat()) }

    @Test fun silenceClosesTheMouthBetweenWords() {
        val s = VoiceShape(rate, 1)
        s.tone(700.0, 240, 0.4); s.tone(700.0, 240, 0.0); s.tone(700.0, 240, 0.4)
        assertTrue(s.openAt(120f) > 0.8f)
        assertTrue(s.openAt(400f) < 0.05f)
        assertTrue(s.openAt(600f) > 0.8f)
        assertEquals(0f, s.openAt(5_000f), 0f)
        assertEquals(0f, s.openAt(-10f), 0f)
    }

    @Test fun quietClipsOpenAsMuchAsLoudOnes() {
        val quiet = VoiceShape(rate, 1).apply { tone(700.0, 300, 0.06) }
        val loud = VoiceShape(rate, 1).apply { tone(700.0, 300, 0.8) }
        assertEquals(loud.openAt(150f), quiet.openAt(150f), 0.05f)
    }

    @Test fun lowIsRoundAndHighIsWide() {
        val low = VoiceShape(rate, 1).apply { tone(260.0, 300, 0.4) }
        val high = VoiceShape(rate, 1).apply { tone(3200.0, 300, 0.4) }
        assertTrue(low.wideAt(150f) < -0.3f)
        assertTrue(high.wideAt(150f) > 0.5f)
    }

    @Test fun stereoLastsAsLongAsMono() {
        val s = VoiceShape(rate, 2); repeat(rate * 2) { s.add(0.1f) }
        assertEquals(1000 / VoiceShape.HOP_MS, s.count)
    }
}
