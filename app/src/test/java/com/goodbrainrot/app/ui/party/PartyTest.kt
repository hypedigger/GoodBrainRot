package com.goodbrainrot.app.ui.party

import com.goodbrainrot.app.ui.mascot.Mascot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.sin

class PartyTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun `the day comes once a year, even for a child born on a 29th of February`() {
        assertTrue(Birthday.isDay(d("2021-05-14"), d("2026-05-14"))); assertFalse(Birthday.isDay(d("2021-05-14"), d("2026-05-15")))
        assertFalse("the day of birth is not a birthday", Birthday.isDay(d("2026-05-14"), d("2026-05-14")))
        assertTrue(Birthday.isDay(d("2020-02-29"), d("2025-02-28"))); assertTrue(Birthday.isDay(d("2020-02-29"), d("2028-02-29"))); assertFalse(Birthday.isDay(d("2020-02-29"), d("2028-02-28")))
    }
    @Test fun `as many candles as the age of the next party`() {
        assertEquals(5, Birthday.turning(d("2021-05-14"), d("2026-05-14"))); assertEquals(5, Birthday.turning(d("2021-05-14"), d("2026-01-02"))); assertEquals(6, Birthday.turning(d("2021-05-14"), d("2026-05-15")))
        assertEquals(d("2023-02-28"), Birthday.safe(31, 2, 2023)); assertNull(Birthday.parse("hello"))
    }

    private fun scene(n: Int) = PartyScene(Mascot(3), n).also { it.shape(0.46f, 1600); it.draw(NoSink); repeat(420) { _ -> it.update(1f / 60) }; assertTrue(it.ready) }
    @Test fun `a real breath puts every candle out, a faint one only bends the flames`() {
        for (n in 1..10) {
            val s = scene(n); assertEquals(n, s.left)
            s.breath = 0.2f; repeat(600) { _ -> s.update(1f / 60) }; assertEquals("faint breath, $n candles", n, s.left)
            s.breath = 0.8f; var t = 0; while (s.left > 0 && t < 600) { s.update(1f / 60); t++ }
            assertEquals("$n candles", 0, s.left); assertTrue("$n candles in ${t / 60f} s", t in 15..300)
            s.breath = 0f; s.relight(); assertEquals(n, s.left)
        }
    }
    @Test fun `a finger over the flames puts them out too`() {
        for (n in intArrayOf(1, 5, 10)) for (aspect in floatArrayOf(0.46f, 1.6f, 2.1f)) {
            val s = scene(n); s.shape(aspect, 1000); var sweeps = 0
            while (s.left > 0 && sweeps < 12) { for (y in 40..75 step 3) { s.swipe(0.2f, y / 100f, true); for (x in 20..80) { s.swipe(x / 100f, y / 100f, false); s.update(1f / 60) }; s.release() }; sweeps++ }
            assertEquals("$n candles, $aspect", 0, s.left)
        }
    }

    // --------------------------------------------------------------- le micro
    private fun hear(seconds: Float, f: (Int) -> Float): Float {
        val s = BreathSense(16000); val r = java.util.Random(1); val buf = ShortArray(640); var top = 0f
        (0 until 16000 step 640).forEach { _ -> for (i in buf.indices) buf[i] = (r.nextGaussian() * 40).toInt().toShort(); s.feed(buf, buf.size) }
        var i = 0; while (i < seconds * 16000) { for (k in buf.indices) buf[k] = (f(i++) * 32767).toInt().coerceIn(-32768, 32767).toShort(); s.feed(buf, buf.size); top = maxOf(top, s.level) }
        return top
    }
    @Test fun `it hears a breath, not a voice nor the piano`() {
        val r = java.util.Random(5); var low = 0f
        // un souffle : du bruit, surtout grave, qui monte et descend
        val blow = hear(1.2f) { i -> low += (r.nextGaussian().toFloat() - low) * 0.10f; low * 0.7f * (0.6f + 0.4f * sin(i / 900f)) }
        assertTrue("breath $blow", blow > 0.6f)
        // une voix : une note et ses harmoniques, qui tremble un peu (la phase s'additionne d'un point au suivant)
        fun voice(f0: Float): Float { var phase = 0.0; return hear(1.2f) { i -> phase += 2 * PI * f0 * (1 + 0.03 * sin(i / 16000.0 * 30)) / 16000; var x = 0f; for (h in 1..8) x += sin(phase * h).toFloat() / h; x * 0.25f } }
        for (f in floatArrayOf(120f, 180f, 260f, 330f, 420f)) assertTrue("voice at $f Hz: ${voice(f)}", voice(f) < 0.25f)
        assertTrue(hear(1.2f) { r.nextGaussian().toFloat() * 0.002f } < 0.05f)
    }
}
