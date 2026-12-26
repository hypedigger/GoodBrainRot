package com.goodbrainrot.app.ui.jump

import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.random.Random

/** Les sons de la grenouille : jamais deux fois le même saut, des notes justes, peu de flux, et rien ne reste allumé. */
class JumpSoundTest {
    private class Shot(val at: Float, val key: String, val volume: Float, val rate: Float, val loop: Boolean, val id: Int) { var cut = Float.MAX_VALUE }
    private class Desk(var ready: Boolean = true) : JumpDesk {
        var now = 0f; var next = 1; val shots = ArrayList<Shot>(); val loops = HashMap<Int, Float>(); val open = HashMap<Int, String>(); var moves = 0
        override fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean): Int {
            assertTrue("$key $volume", volume in 0f..1f); assertTrue("$key $rate", rate in 0.5f..2f); assertTrue(key, "jp_$key" in FILES)
            if (!ready) return 0
            shots.add(Shot(now, key, volume, rate, loop, next)); if (loop) { loops[next] = volume; assertFalse("$key deux fois", key in open.values); open[next] = key }; return next++
        }
        override fun volume(id: Int, volume: Float) { moves++; if (id in loops) loops[id] = volume }
        override fun rate(id: Int, rate: Float) { moves++; assertTrue(rate in 0.5f..2f) }
        override fun stop(id: Int) { loops.remove(id); open.remove(id); shots.lastOrNull { it.id == id }?.let { it.cut = minOf(it.cut, now) } }
    }
    private class Game(band: AgeBand, seed: Long, val desk: Desk = Desk()) {
        val w = JumpWorld(AgeRules.of(band).jump, seed); val ear = JumpEar(desk, Random(seed)); val air = JumpAir(); var t = 0f; val told = ArrayList<Pair<Float, JumpEvent>>()
        init { ear.start(0f); w.start() }
        fun run(seconds: Float, on: Boolean = true, aim: (JumpWorld) -> Float) { val end = t + seconds; while (t < end) { t += DT; desk.now = t; w.step(DT, aim(w)); while (w.events.isNotEmpty()) { val e = w.events.removeFirst(); told.add(t to e); ear.hear(e, t) }
            air.vy = w.vy; air.height = w.y / w.rules.gap; air.under = w.homeCloud.y - w.y; air.phase = w.phase; ear.frame(t, air, on) } }
    }

    @Test fun a_jump_never_sounds_twice_the_same() {
        for (seed in 1L..10L) { val g = Game(AgeBand.AGE_5_6, seed); g.run(90f) { if (it.clock % 9f < 5f) it.homeCloud.x else it.next?.x ?: it.homeCloud.x }
            for (family in listOf("land_", "push_")) { val l = g.desk.shots.filter { it.key.startsWith(family) }.map { it.key }; assertTrue(l.size > 25); assertTrue(l.zipWithNext().all { (a, b) -> a != b }); assertEquals(6, l.distinct().size) } }
    }

    @Test fun a_harder_fall_lands_louder_and_deeper() {
        fun hit(speed: Float): Shot { val d = Desk(); val e = JumpEar(d, Random(3)); e.hear(JumpEvent.Land(Cloud(1, 0f, 2f, CloudKind.PLAIN, 1.2f, 0f), true, speed, 0.9f), 0f); return d.shots.first { it.key.startsWith("land_") } }
        assertTrue(hit(9f).volume > hit(4f).volume + 0.1f); assertTrue(hit(9f).rate < hit(4f).rate)
    }

    /** Toute note, à toute série, tombe sur la gamme pentatonique de mi bémol, et la transposition reste imperceptible (une quarte au plus, tout en haut). */
    @Test fun every_note_belongs_to_the_music() {
        val roots = intArrayOf(0, 4, 9, 14, 19); val scale = setOf(0, 2, 4, 7, 9)
        val g = Game(AgeBand.AGE_7_PLUS, 5); g.run(120f) { it.next?.x ?: it.homeCloud.x }
        val notes = g.desk.shots.filter { it.key.startsWith("note_") }; assertTrue(notes.size > 60)
        for (s in notes) { val move = 12 * ln(s.rate.toDouble()) / ln(2.0); assertTrue(abs(move - move.roundToInt()) < 0.01); assertTrue("${s.key} $move", abs(move) < 5.1); assertTrue((roots[s.key.last() - '1'] + move.roundToInt()) % 12 in scale) }
        for (n in 1..60) assertTrue(JumpEar.climb(n) in 0..9); for (n in 1..8) assertTrue(JumpEar.climb(n + 1) > JumpEar.climb(n))
    }

    @Test fun a_series_is_rewarded_and_a_fall_ends_it() {
        val d = Desk(); val e = JumpEar(d, Random(1)); for (k in 1..8) e.hear(JumpEvent.Land(Cloud(k, 0f, 2f * k, CloudKind.PLAIN, 1.2f, 0f), true, 5f, 0.1f), k.toFloat())
        assertEquals(8, e.series); assertEquals(listOf("glow_1", "glow_2"), d.shots.filter { it.key.startsWith("glow") }.map { it.key })
        e.hear(JumpEvent.Caught(1), 9f); assertEquals(0, e.series); assertTrue(d.shots.any { it.key == "caught" })
    }

    /** Une oreille de téléphone n'a que vingt flux : même au plus fort de la fusée, il en reste deux ; et le mélangeur n'est pas harcelé. */
    @Test fun few_streams_and_few_orders() {
        for (b in AgeBand.entries) for (seed in 1L..8L) { val g = Game(b, seed); g.run(100f) { if (it.clock % 23f < 2.5f) 4f else it.next?.x ?: it.homeCloud.x }
            var worst = 0; val s = g.desk.shots; for (x in s) worst = maxOf(worst, s.count { !it.loop && it.at <= x.at && it.cut > x.at && it.at + LENGTH.getValue(it.key.substringBefore('_')) / it.rate > x.at })
            assertTrue("$b $seed $worst", worst + 4 <= POOL - 2); assertTrue("${g.desk.moves}", g.desk.moves < 100 * 25) }
    }

    @Test fun rocket_fall_and_moon_all_speak() {
        val keys = HashSet<String>(); for (b in listOf(AgeBand.AGE_3_4, AgeBand.AGE_7_PLUS)) for (seed in 1L..12L) { val g = Game(b, seed); g.run(90f) { if (it.clock in 6f..8.5f) 4f * (if (it.homeCloud.x > 0) -1 else 1) else it.next?.x ?: it.homeCloud.x }; keys.addAll(g.desk.shots.map { it.key }) }
        for (k in listOf("blast", "rush", "spent", "fall", "caught", "moon", "spring_1", "spring_2", "star_5", "station", "meadow", "wind", "shimmer", "frog_5", "puff_1")) assertTrue(k, k in keys)
    }

    @Test fun the_frog_speaks_rarely() {
        val g = Game(AgeBand.AGE_5_6, 2); g.run(120f) { it.next?.x ?: it.homeCloud.x }; assertTrue(g.desk.shots.count { it.key.startsWith("frog_") } < g.desk.shots.count { it.key.startsWith("land_") } / 3)
    }

    @Test fun pause_silences_everything_and_play_brings_it_back() {
        val g = Game(AgeBand.AGE_5_6, 3); g.run(8f) { it.next?.x ?: it.homeCloud.x }; assertTrue(g.desk.loops.isNotEmpty())
        g.run(0.1f, on = false) { it.homeCloud.x }; assertTrue(g.desk.loops.isEmpty())
        g.run(2f) { it.next?.x ?: it.homeCloud.x }; assertTrue(g.desk.loops.isNotEmpty()); g.ear.hush(); assertTrue(g.desk.loops.isEmpty())
    }

    @Test fun sounds_not_loaded_yet_are_simply_missing() {
        val g = Game(AgeBand.AGE_5_6, 4, Desk(ready = false)); g.run(20f) { it.next?.x ?: it.homeCloud.x }; assertTrue(g.desk.shots.isEmpty())
        g.desk.ready = true; g.run(3f) { it.next?.x ?: it.homeCloud.x }; assertTrue(g.desk.loops.isNotEmpty())
    }

    private companion object {
        const val DT = 1f / 60f
        /** Flux du SoundPool, voir Sfx. */
        const val POOL = 20
        val FILES = JumpSound.KEYS.keys
        /** Durée de chaque famille, en secondes. */
        val LENGTH = mapOf("land" to 0.42f, "push" to 0.52f, "note" to 1.35f, "glow" to 2.1f, "star" to 1.9f, "lick" to 0.22f, "frog" to 0.52f, "spring" to 1.7f, "blast" to 1.7f, "spent" to 1.5f, "puff" to 0.42f, "melt" to 0.95f, "drift" to 0.95f, "station" to 3f, "fall" to 2f, "caught" to 3f, "moon" to 6.6f, "chute" to 2.8f, "record" to 3.4f)
    }
}
