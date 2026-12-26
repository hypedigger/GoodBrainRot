package com.goodbrainrot.app.ui.cubes

import com.goodbrainrot.app.audio.Voices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.log2
import kotlin.random.Random

/** Qui sonne et quand, dans Cubidou : chaque matière a ses prises, la lame monte juste, et rien ne lasse. */
class CubeMixTest {
    private class Played(val key: String, var volume: Float, val rate: Float, val loop: Boolean) { var stopped = false }
    private class Tape : Voices {
        val all = ArrayList<Played>()
        override fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean): Int { assertTrue(key, java.io.File("src/main/res/raw/sfx_$key.ogg").exists()); assertTrue(rate in 0.5f..2f && volume in 0f..1f); all += Played(key, volume, rate, loop); return all.size }
        override fun set(id: Int, volume: Float, rate: Float) { all[id - 1].volume = volume }
        override fun stop(id: Int) { all[id - 1].stopped = true }
        fun of(p: String) = all.filter { it.key.startsWith(CubeMix.PREFIX + p) }
    }
    private val tape = Tape(); private val mix = CubeMix(tape, Random(3))

    @Test fun everyMatterAndEveryGroundHasItsSounds() {
        var t = 1000L
        for (k in Cube.entries) repeat(8) { mix.place(t, k, 1 + it); mix.remove(t + 100, k); mix.step(t + 200, k); t += 400 }
        for (n in 1..30) { mix.count(t, n); mix.fits(t, n); mix.frame(t + 80, 0f); t += 200 }
        mix.nope(t); mix.door(t, true); mix.door(t + 100, false); mix.undo(t, true); mix.undo(t + 100, false); mix.hop(t); mix.land(t); mix.splash(t); mix.good(t); mix.win(t); mix.night(t, true); mix.night(t, false); mix.ui(t)
        assertTrue(tape.all.size > 600)
    }

    @Test fun neverTheSameTakeTwiceInARow() {
        for (i in 0 until 60) mix.place(i * 100L, Cube.RED, 1)
        val l = tape.of("block"); assertEquals(60, l.size); for (i in 1 until l.size) assertNotEquals(l[i - 1].key, l[i].key)
    }

    @Test fun theBarRisesWithTheTowerAndStaysInTune() {
        val base = floatArrayOf(0f, 7f, 14f, 21f); val want = listOf(0, 2, 4, 7, 9, 12, 14, 16, 19, 21)
        for (n in 1..10) { val (z, r) = CubeMix.zone(n); assertEquals(want[n - 1].toFloat(), base[z] + 12f * log2(r), 0.01f); assertTrue(abs(12f * log2(r)) <= 3.01f) }
        assertEquals(CubeMix.zone(10), CubeMix.zone(40))
    }

    @Test fun onTheSameFloorTheNoteSteps() {
        mix.place(0, Cube.RED, 1); mix.place(300, Cube.RED, 1); mix.place(600, Cube.RED, 2)
        val v = tape.of("note").map { it.volume }; assertEquals(3, v.size); assertTrue(v[1] < 0.6f * v[0]); assertEquals(v[0], v[2], 0.001f)
        // dans un plan, seule la bonne place fait monter la lame
        mix.place(5000, Cube.RED, 0); assertEquals(3, tape.of("note").size); mix.fits(5000, 4); mix.frame(5070, 0f); assertEquals(4, tape.of("note").size)
    }

    @Test fun theStreamFollowsTheFallsAndLeavesWithThem() {
        assertEquals(0f, CubeMix.stream(0)); assertTrue(CubeMix.stream(200) < 0.55f)
        for (t in 0L..3000L step 16) mix.frame(t, CubeMix.stream(6)); val s = tape.of("stream").single(); assertTrue(s.loop && s.volume > 0.15f)
        for (t in 3000L..6000L step 16) mix.frame(t, 0f); assertTrue(s.stopped)
        mix.frame(6016, 0.3f); mix.frame(6032, 0.3f); mix.quiet(); assertTrue(tape.of("stream").all { it.stopped })
    }
}
