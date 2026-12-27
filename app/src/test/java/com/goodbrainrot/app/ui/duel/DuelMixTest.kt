package com.goodbrainrot.app.ui.duel

import com.goodbrainrot.app.audio.Voices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Qui sonne et quand, dans « Soleil contre Lune » : chaque camp a sa voix, elle monte quand il gagne de suite. */
class DuelMixTest {
    private class Played(val key: String, var volume: Float, val rate: Float) { val first = volume }
    private class Tape : Voices {
        val all = ArrayList<Played>()
        override fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean): Int { assertTrue(key, java.io.File("src/main/res/raw/sfx_$key.ogg").exists()); assertTrue(rate in 0.5f..2f && volume in 0f..1f && !loop); all += Played(key, volume, rate); return all.size }
        override fun set(id: Int, volume: Float, rate: Float) { all[id - 1].volume = volume }
        override fun stop(id: Int) {}
        fun of(p: String) = all.filter { it.key.startsWith(DuelMix.PREFIX + p) }
    }
    private val tape = Tape(); private val mix = DuelMix(tape, Random(5))

    @Test fun everyMomentHasItsSound() {
        for (k in 0 until 12) { val t = k * 1000L; mix.age(t); mix.ready(t, k % 2 == 0); mix.count(t); mix.go(t); mix.golden(t); mix.ask(t, k % 2 == 0); mix.hint(t); mix.wrong(t); mix.right(t, k % 2, k % 3 == 0); mix.send(t, k % 2); mix.hit(t); mix.both(t); mix.star(t, k); mix.frame(t + 80); mix.away(t); mix.win(t); mix.confetti(t) }
        assertTrue(tape.all.size > 190)
    }

    @Test fun eachSideKeepsItsVoiceAndItRisesWithTheStreak() {
        val top = floatArrayOf(72f, 76f, 79f); fun pitch(p: Played) = top[p.key.last() - '1'] + 12f * kotlin.math.log2(p.rate)
        for (k in 0 until 7) { mix.right(k * 1000L, SUN, true); mix.send(k * 1000L + 100, SUN) }
        val s = tape.of("sun_").filter { "wave" !in it.key }.map(::pitch); assertEquals(listOf(72f, 74f, 76f, 79f, 84f, 84f, 84f), s.map { Math.round(it).toFloat() })
        // l'autre camp prend la main : il part d'en bas, et la série du premier est finie
        mix.right(9000, MOON, false); mix.send(9100, MOON); mix.right(10000, SUN, true)
        assertEquals("du_moon_1", tape.of("moon_").first { "wave" !in it.key }.key); assertEquals(72f, pitch(tape.of("sun_").last { "wave" !in it.key }), 0.01f)
        mix.right(11000, MOON, true); mix.fresh(); mix.right(12000, MOON, true); assertEquals(1f, tape.of("moon_").last { "wave" !in it.key }.rate, 0f)
    }

    @Test fun theWaveMakesRoomAndTheStarComesAfterIt() {
        mix.frame(0); mix.right(100, SUN, true); mix.send(200, SUN); mix.frame(210); mix.hit(440); mix.star(440, 1)
        assertTrue(tape.of("sun_wave").single().volume < 0.5f * tape.of("sun_wave").single().first); val h = tape.of("hit").single(); assertEquals(h.first, h.volume, 0f)
        assertTrue(tape.of("star").isEmpty()); for (t in 450L..1200L step 16) mix.frame(t)
        assertEquals("du_star_1", tape.of("star").single().key); assertEquals(tape.of("sun_wave").single().first, tape.of("sun_wave").single().volume, 0.01f)
    }
}
