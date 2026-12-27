package com.goodbrainrot.app.ui.arena

import com.goodbrainrot.app.ui.forest.*
import com.goodbrainrot.app.audio.Mixer
import com.goodbrainrot.app.audio.Voices
import com.goodbrainrot.app.ui.forest.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Qui sonne et quand, dans l'arène des copains : chaque pouvoir calé sur son image, une voix par animal, une assemblée discrète. */
class ArenaMixTest {
    private class Played(val key: String, val volume: Float, val rate: Float, val loop: Boolean, val at: Long) { var now = volume; var stopped = false }
    private class Tape : Voices {
        val all = ArrayList<Played>(); var now = 0L
        override fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean): Int { assertTrue(key, java.io.File("src/main/res/raw/sfx_$key.ogg").exists()); assertTrue(rate in 0.5f..2f && volume in 0f..1f); all += Played(key, volume, rate, loop, now); return all.size }
        override fun set(id: Int, volume: Float, rate: Float) { all[id - 1].now = volume }
        override fun stop(id: Int) { all[id - 1].stopped = true }
        fun of(p: String) = all.filter { it.key.startsWith(ArenaMix.PREFIX + p) }
    }
    private val tape = Tape(); private val mix = ArenaMix(tape, Random(3)); private val air = ArenaAir()
    private fun run(from: Long, to: Long, each: (Long) -> Unit = {}) { var t = from; while (t < to) { tape.now = t; each(t); mix.frame(t, air); t += 16 } }
    private fun cast(p: Power, touched: Boolean): Tape { val t = Tape(); val m = ArenaMix(t, Random(2)); var now = 0L; var was = -1f; while (now <= (p.dur * 1000).toLong()) { t.now = now; val s = now / 1000f; m.power(now, p, was, s, touched || s < p.hit); m.frame(now, air); was = s; now += 17 }; return t }

    @Test fun everyPowerSoundsOnceAtItsPlace() {
        for (p in Power.entries) {
            val cues = ArenaMix.CUES.getValue(p); assertTrue("$p", cues.isNotEmpty()); assertTrue("$p", cues.all { it.at in 0f..p.dur })
            val hit = cast(p, true); val soft = cast(p, false); assertEquals("$p", cues.count { it.whom != ArenaMix.MISSED }, hit.all.count { !it.loop })
            if (cues.any { it.whom == ArenaMix.TOUCHED && it.at >= p.hit }) assertTrue("$p", soft.all.size < hit.all.size + cues.count { it.whom == ArenaMix.MISSED })
            // quelque chose se fait entendre dès la première demi-seconde, et sur la touche
            assertTrue("$p", cues.first().at <= 0.5f); if (p != Power.FLOWER && p != Power.DANCE && p != Power.LULLABY) assertTrue("$p", cues.any { it.at in p.hit - 0.25f..p.hit + 0.10f })
        }
    }

    @Test fun eachFriendHasItsOwnVoice() {
        for (k in Kind.entries) { val t = Tape(); val m = ArenaMix(t, Random(1)); m.voice(0, -1, k, 3, 1f); m.voice(2000, 1, k, 0, 1f); assertEquals(2, t.of(k.key).size) }
        for (i in 0 until 30) mix.event(1000L + 1500 * i, ArenaEvent(Ev.BONK, -1, 0.1f), Kind.PRANCE, Kind.TUFT)
        val h = tape.of("hit_").map { it.key }; assertEquals(30, h.size); for (i in 1 until h.size) assertNotEquals(h[i - 1], h[i])
        run(1000, 46_000); assertTrue(tape.of("tuft").isEmpty())
    }

    @Test fun lightAndHeavyStepDifferently() { mix.step(0, -1, Kind.FLOP); mix.step(500, 1, Kind.TUFT); assertEquals(1, tape.of("light").size); assertEquals(1, tape.of("heavy").size); mix.step(520, 1, Kind.TUFT); assertEquals(2, tape.all.size) }

    @Test fun theCrowdStaysDiscreet() {
        for (i in 0 until 20) mix.crowd(1000L + i * 200, 0.12f); assertTrue(tape.all.isEmpty())
        for (i in 0 until 20) mix.crowd(10_000L + i * 200, 0.6f); assertTrue(tape.all.size in 1..2); assertTrue(tape.all.all { it.volume < 0.6f })
        mix.crowd(14_500, 1.6f); assertEquals(1, tape.of("clap").size)
    }

    @Test fun bigHitsMakeRoomAndTheClearingComesBack() {
        run(0, 4000); val calm = tape.of("amb_day").single().now; mix.power(4000, Power.GIANT, 1.45f, 1.52f, true); run(4001, 4020); assertTrue(tape.of("amb_day").single().now < 0.6f * calm)
        run(4020, 5500); assertEquals(calm, tape.of("amb_day").single().now, 0.03f)
        air.place = ArenaScene.GARDEN; run(5500, 5600); assertTrue(tape.of("amb_day").single().stopped); assertEquals(1, tape.of("amb_dusk").size); mix.hush(); assertTrue(tape.all.filter { it.loop }.all { it.stopped })
    }

    /** Un match entier : jamais une bouillie, jamais plus de flux que le SoundPool n'en a. */
    @Test fun aWholeMatchStaysClear() {
        val s = ArenaSim(Boxer(0.7f, 1f, 1f, 1.4f, listOf(Power.RAINBOW to 3, Power.GIANT to 2), 0.4f), Boxer(0.7f, 1f, 1f, 1.2f, listOf(Power.BUMPER to 2, Power.NUMBERS to 2), 0.3f, 0.6f), 5L); var now = 0L; var most = 0; val was = floatArrayOf(-1f, -1f)
        while (!s.done && now < 70_000) { tape.now = now; s.step(1f / 60f); while (true) mix.event(now, s.events.removeFirstOrNull() ?: break, Kind.PRANCE, Kind.TUFT)
            for ((i, f) in s.both.withIndex()) if (f.act == Act.CAST) { mix.power(now, f.cast, was[i], f.t, true); was[i] = f.t } else was[i] = -1f
            mix.frame(now, air); most = maxOf(most, tape.all.count { !it.loop && now - it.at < 250 }); now += 17 }
        assertTrue("$most", most in 3..9); assertTrue(tape.of("tuft").isNotEmpty() && tape.of("prance").isNotEmpty())
        assertTrue(Mixer.P_LOOP > Mixer.P_BIG)
    }
}
