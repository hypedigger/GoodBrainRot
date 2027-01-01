package com.goodbrainrot.app.ui.marble

import com.goodbrainrot.app.audio.Voices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/** Qui sonne et quand, dans la machine à billes : une boucle par matière, des notes justes, jamais de bouillie. */
class MarbleMixTest {
    private class Played(val key: String, var volume: Float, var rate: Float, val loop: Boolean, val at: Long) { var stopped = false; val first = volume }
    private class Tape : Voices {
        val all = ArrayList<Played>(); var now = 0L
        override fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean): Int { assertTrue(key, java.io.File("src/main/res/raw/sfx_$key.ogg").exists()); assertTrue(rate in 0.5f..2f && volume in 0f..1f); all += Played(key, volume, rate, loop, now); return all.size }
        override fun set(id: Int, volume: Float, rate: Float) { all[id - 1].volume = volume; all[id - 1].rate = rate }
        override fun stop(id: Int) { all[id - 1].stopped = true }
        fun of(p: String) = all.filter { it.key.startsWith(MarbleMix.PREFIX + p) }
        val live get() = all.filter { it.loop && !it.stopped }
    }
    private val tape = Tape(); private val mix = MarbleMix(tape, Random(3)); private val ear = MarbleEar()
    private fun run(from: Long, to: Long, fill: MarbleEar.() -> Unit) { var t = from; while (t < to) { tape.now = t; ear.clear(); ear.fill(); mix.frame(t, ear); t += 16 } }
    private fun hit(stuff: Stuff, f: Float, a: Int = 0) = Event(Ev.ROLL_HIT, 0, a, f, 0f, 0f, stuff)

    @Test fun tenMarblesMakeOneRollNotTen() {
        run(0, 800) { add(0, MarbleEar.Track.WOOD, 5f, 0f, 0) }; val one = tape.live.single().volume
        run(800, 1600) { for (i in 0 until 10) add(i, MarbleEar.Track.WOOD, 5f, 0f, 0) }
        val many = tape.live.single().volume; assertTrue("$one $many", many >= one && many < 1.5f * one)
        run(1600, 2400) { for (i in 0 until 10) add(i, MarbleEar.Track.entries[i % 5], 6f, 0f, 0) }
        assertEquals(5, tape.live.size); assertTrue(sqrt(tape.live.map { it.volume * it.volume }.sum()) <= MarbleMix.ROLL)
    }

    @Test fun fasterIsHigherAndLouderAndRestIsSilent() {
        run(0, 600) { add(0, MarbleEar.Track.WOOD, 1.5f, 0f, 0) }; val v = tape.live.single().volume; val r = tape.live.single().rate
        run(600, 1200) { add(0, MarbleEar.Track.WOOD, 7f, 0f, 0) }; assertTrue(tape.live.single().volume > 1.5f * v); assertTrue(tape.live.single().rate > 1.2f * r)
        run(1200, 2200) { add(0, null, 0f, 0f, -1) }; assertTrue(tape.live.isEmpty())
    }

    @Test fun theFunnelRisesAsTurnsTighten() {
        run(0, 300) { add(0, MarbleEar.Track.GLASS, 2f, 1f, -1) }; val r = tape.live.single().rate
        run(300, 700) { add(0, MarbleEar.Track.GLASS, 2f, 6f, -1) }; assertTrue(tape.live.single().rate > 1.4f * r)
    }

    @Test fun everyNoteIsInTune() {
        val major = intArrayOf(0, 2, 4, 5, 7, 9, 11, 12); val zone = intArrayOf(0, 4, 7, 12)
        for (a in 0..7) { val (z, r) = MarbleMix.zone(a); assertEquals(2f.pow((major[a] - zone[z]) / 12f), r, 1e-4f); assertTrue(abs(r - 1f) < 0.13f) }
        for (a in 0..7) { mix.event(1000L + a * 300, Event(Ev.NOTE, 0, a, 3f, 0f, 0f), Part.BAR); mix.event(1100L + a * 300, Event(Ev.NOTE, 0, a, 3f, 0f, 0f), Part.BELL) }
        assertEquals(8, tape.of("bar").size); assertEquals(8, tape.of("bell").size)
    }

    @Test fun knocksDependOnMatterAndForceAndNeverRepeat() {
        for ((s, p) in listOf(Stuff.WOOD to "wood", Stuff.METAL to "metal", Stuff.GLASS to "tube", Stuff.RUBBER to "peg", Stuff.TABLE to "table")) {
            for (i in 0 until 20) mix.event(1000L + i * 400, hit(s, 5f), null); val k = tape.of("${p}_"); assertEquals(20, k.size); for (i in 1 until 20) assertNotEquals(k[i - 1].key, k[i].key)
        }
        val a = Tape(); MarbleMix(a, Random(1)).event(0, hit(Stuff.WOOD, 1.5f), null); val b = Tape(); MarbleMix(b, Random(1)).event(0, hit(Stuff.WOOD, 8f), null)
        assertTrue(b.all[0].volume > 1.6f * a.all[0].volume)
        for ((p, k) in listOf(Part.FUNNEL to "bowl", Part.BUCKET to "bowl", Part.LOOP to "wood", Part.BAR to "metal")) { val t = Tape(); MarbleMix(t, Random(1)).event(0, hit(Stuff.METAL, 5f), p); assertTrue("$p", t.all.single().key.startsWith("ma_$k")) }
        mix.event(90_000, hit(Stuff.GLASS, 4f, 2), null); assertEquals(1, tape.of("clink").size); mix.event(90_500, hit(Stuff.GLASS, 4f, 1), null); assertEquals(1, tape.of("pile").size)
    }

    @Test fun aCrowdOfKnocksStaysThin() {
        for (i in 0 until 40) mix.event(1000L + i * 5, hit(Stuff.WOOD, 4f), null)
        assertTrue(tape.all.size <= 5); val v = tape.all.map { it.first }; assertTrue(v.last() < v.first())
    }

    @Test fun railsClickWhereTheyMeet() {
        run(0, 200) { add(0, MarbleEar.Track.WOOD, 4f, 0f, 1) }; assertTrue(tape.of("joint").isEmpty()); run(200, 400) { add(0, MarbleEar.Track.WOOD, 4f, 0f, 2) }; assertEquals(1, tape.of("joint").size)
    }

    /** Les six machines du jeu, jouées en entier : tout sonne, tout s'arrête, rien ne sature. */
    @Test fun wholeMachinesStayClear() {
        for (m in Machines.ALL) {
            val t = Tape(); val x = MarbleMix(t, Random(5)); val s = MarbleSim(m.board()); val e = MarbleEar(); var now = 0L; var most = 0
            while (now < 40_000 && !s.over) { t.now = now; s.advance(1f / 60f); for (v in s.events) x.event(now, v, s.pieces.getOrNull(v.piece)?.part); s.events.clear(); e.read(s); x.frame(now, e); assertTrue(t.live.size <= 5); most = maxOf(most, t.all.count { !it.loop && now - it.at < 200 }); now += 17 }
            assertTrue("${m.id} ${t.all.size}", t.all.count { !it.loop } > 8); assertTrue("${m.id} : $most sons en 200 ms", most <= 12)
            x.quiet(); assertTrue(t.live.isEmpty())
        }
    }

    /** La vraie pluie, de bout en bout : un crépitement clair, jamais plus de seize coups par seconde. */
    @Test fun theRainPattersAndNeverRoars() {
        for (id in listOf("chimes", "fountain", "dominoes")) {
            val t = Tape(); val x = MarbleMix(t, Random(5)); val m = MarbleSim(Machines.ALL.first { it.id == id }.board()); while (!m.over) { m.tick(); m.events.clear() }
            m.pour(40); x.rain = true; var ms = 0L; while (!m.rained) { repeat(4) { m.tick() }; ms += 17; t.now = ms; for (e in m.events) x.event(ms, e, m.pieces.getOrNull(e.piece)?.part); m.events.clear(); ear.read(m); x.frame(ms, ear) }
            val hits = t.all.filter { !it.loop && !it.key.contains("domino") }; var most = 0; for (h in hits) most = maxOf(most, hits.count { it.at in h.at until h.at + 1000 })
            assertTrue("$id: $most in one second", most in 5..16); assertTrue("$id: ${hits.size} in all", hits.size > 25)
            x.quiet(); assertTrue(!x.rain && t.live.isEmpty())
        }
    }
}
