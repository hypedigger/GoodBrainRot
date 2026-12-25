package com.goodbrainrot.app.ui.sling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Qui sonne et quand, dans Badaboum Pastèque : écarts, couches, grondement, creux autour des gros coups. */
class SlingMixTest {
    private class Played(val id: Int, val key: String, val volume: Float, val rate: Float, val priority: Int, val loop: Boolean) { var now = volume; var stopped = false }
    private class Tape : SlingVoices {
        val all = ArrayList<Played>()
        override fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean): Int { all += Played(all.size + 1, key, volume, rate, priority, loop); return all.size }
        override fun set(id: Int, volume: Float, rate: Float) { all[id - 1].now = volume }
        override fun stop(id: Int) { all[id - 1].stopped = true }
        fun of(p: String) = all.filter { it.key.startsWith(SlingMix.PREFIX + p) }
        fun live(p: String) = of(p).filter { it.loop && !it.stopped }
    }
    private val tape = Tape(); private val mix = SlingMix(tape, Random(3))
    private fun run(from: Long, to: Long, s: SlingScene) { var t = from; while (t < to) { mix.frame(t, s); t += 16 } }

    @Test fun neverTheSameTakeTwiceRunning() {
        for (m in 0..3) for (i in 0 until 60) mix.hit(1000L + i * 200, m, 0.4f, 1f)
        for (f in listOf("wood_", "jelly_", "ice_", "rub_")) { val k = tape.of(f).map { it.key }; assertTrue(f, k.toSet().size >= 5); for (i in 1 until k.size) assertNotEquals(k[i - 1], k[i]) }
    }

    @Test fun thirtyBlocksAtOnceAreNotThirtySounds() {
        for (i in 0 until 30) mix.hit(1000L + i, Mat.WOOD, 0.3f, 1f)
        assertTrue(tape.all.size <= 2)
        mix.hit(1031, Mat.WOOD, 1f, 1f)                       // un choc bien plus fort passe quand même
        assertTrue(tape.of("wood").last().volume > 0.7f * SlingMix.MASTER)
    }

    @Test fun strongerThrowsAddLayers() {
        fun layers(k: Float): Pair<Int, Float> { val t = Tape(); SlingMix(t, Random(1)).first(1000, k, Fruit.WATERMELON, Mat.WOOD); return t.all.size to t.all.map { it.volume }.sum() }
        val a = layers(0.25f); val b = layers(0.55f); val c = layers(0.95f)
        assertTrue(a.first < b.first && b.first < c.first); assertTrue(a.second < b.second && b.second < c.second)
        assertTrue(SlingMix.power(0.1f, 0.3f) < SlingMix.LIGHT); assertTrue(SlingMix.power(0.95f, 0.2f) > SlingMix.STRONG)
    }

    @Test fun bigBlocksAreLower() {
        assertTrue(SlingMix.pitch(4f) < SlingMix.pitch(1f)); assertTrue(SlingMix.pitch(1f) < SlingMix.pitch(0.3f))
        mix.hit(1000, Mat.WOOD, 0.5f, 3f); assertEquals(1, tape.of("beam").size)
    }

    @Test fun rumbleFollowsWhatMoves() {
        assertEquals(0f, SlingMix.level(40f, 0.5f), 0f); assertEquals(0f, SlingMix.level(1f, 6f), 0f)
        assertTrue(SlingMix.level(30f, 5f) < SlingMix.level(90f, 5f)); assertTrue(SlingMix.level(60f, 2f) < SlingMix.level(60f, 5f))
        val s = SlingScene(); s.stir[Mat.WOOD] = 90f; s.crowd = 8f; run(0, 500, s)
        val loud = tape.live("rumble").single().now; assertTrue(loud > 0.8f * SlingMix.MASTER)
        s.stir[Mat.WOOD] = 12f; s.crowd = 3f; run(500, 1100, s); assertTrue(tape.live("rumble").single().now < 0.5f * loud)
        s.stir[Mat.WOOD] = 0f; s.crowd = 0f; run(1100, 2600, s)
        assertTrue(tape.live("rumble").isEmpty()); assertEquals(1, tape.of("settle").size); assertEquals(1, tape.of("dust").size)
    }

    @Test fun strongHitMakesRoomThenGivesItBack() {
        val s = SlingScene(); run(0, 3000, s); val before = tape.live("amb").single().now
        mix.first(3000, 0.95f, Fruit.WATERMELON, Mat.WOOD); mix.frame(3010, s)
        assertTrue(tape.live("amb").single().now < 0.5f * before)
        run(3016, 4000, s); assertEquals(before, tape.live("amb").single().now, 0.02f)
    }

    @Test fun creaksOnlyWhileTheFingerMoves() {
        val s = SlingScene(); s.pulling = true; var t = 0L
        for (i in 0..60) { s.pull = i / 60f; mix.frame(t, s); t += 16 }
        val n = tape.of("pull").size; assertTrue("$n", n in 9..20)
        assertTrue(tape.of("pull").last().rate > tape.of("pull").first().rate); assertEquals(1, tape.live("taut").size)
        run(t, t + 1000, s); assertEquals(n, tape.of("pull").size)
        mix.launch(t + 1000, 1f, 0); assertTrue(tape.live("taut").isEmpty()); s.pulling = false; run(t + 1016, t + 1200, s); assertEquals(0, tape.of("slack").size)
    }

    @Test fun lettingGoSoftlyIsNotAThrow() {
        val s = SlingScene(); s.pulling = true; s.pull = 0.4f; run(0, 100, s); s.pulling = false; run(100, 300, s)
        assertEquals(1, tape.of("slack").size); assertEquals(0, tape.of("throw").size)
    }

    @Test fun nothingKeepsPlayingWhenHushed() {
        val s = SlingScene(); s.pulling = true; s.pull = 1f; s.speed = 25f; s.spin = 20f; s.stir[0] = 90f; s.stir[2] = 90f; s.crowd = 9f; s.beaten = true
        run(0, 400, s); assertTrue(tape.all.count { it.loop && !it.stopped } >= 5)
        s.quiet = true; mix.frame(416, s); assertTrue(tape.all.none { it.loop && !it.stopped })
        assertTrue(tape.of("swell").all { it.stopped })
    }

    @Test fun theSwellLeavesUnderTheFanfare() {
        val s = SlingScene(); s.beaten = true; run(0, 500, s); assertEquals(1, tape.of("swell").size)
        mix.party(500); run(500, 1600, s); assertTrue(tape.of("swell").single().stopped); assertEquals(1, tape.of("win").size); assertEquals(1, tape.of("swell").size)
    }
}
