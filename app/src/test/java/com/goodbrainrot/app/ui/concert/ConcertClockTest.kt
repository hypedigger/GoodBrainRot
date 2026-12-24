package com.goodbrainrot.app.ui.concert

import com.goodbrainrot.app.ui.PIANO_SONGS
import com.goodbrainrot.app.ui.XYLOPHONE_SONGS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** L'orchestre suit l'enfant : il attend, ne presse jamais, part avec lui et garde son rythme. */
class ConcertClockTest {
    private val scores = PIANO_SONGS.map { ConcertScore(it) } + XYLOPHONE_SONGS.map { ConcertScore(it, true) }
    private class Sounded(val time: Double, val e: BandEvent, val pressed: Int)

    /** Joue tout le morceau ; [gap](i) = secondes entre la note i-1 et la note i. Renvoie ce qui a sonné et l'heure des notes. */
    private fun play(s: ConcertScore, step: Double = 0.004, gap: (Int, ConcertClock) -> Double): Pair<List<Sounded>, DoubleArray> {
        val c = ConcertClock(s); val out = ArrayList<Sounded>(); val times = DoubleArray(s.notes.size)
        var now = 0.0
        for (i in s.notes.indices) {
            var left = gap(i, c)
            while (left > 1e-9) { val d = minOf(step, left); c.advance(d) { e, late -> out.add(Sounded(now + late, e, i)) }; now += d; left -= d
                assertTrue("${s.song.id} dépasse la note $i", c.pos <= s.at[i] + 1e-6) }
            times[i] = now
            c.press { e, late -> out.add(Sounded(now + late, e, i + 1)) }
        }
        while (!c.finished) { c.advance(step) { e, late -> out.add(Sounded(now + late, e, s.notes.size)) }; now += step; assertTrue(now < 600) }
        return out to times
    }
    private fun beatLen(s: ConcertScore, i: Int) = if (i == 0) 1.0 else (s.at[i] - s.at[i - 1]).toDouble()
    private fun written(s: ConcertScore, x: Sounded) = s.events.any { it === x.e }

    /** L'introduction sonne en entier, en mesure, avant l'enfant ; une touche pressée trop tôt l'interrompt sans rien casser. */
    @Test
    fun the_band_opens_alone() {
        for (s in scores) {
            val c = ConcertClock(s); val out = ArrayList<Pair<Double, BandEvent>>(); var now = 0.0
            c.begin()
            while (c.intro >= 0.0) { c.advance(0.004) { e, late -> out.add(now + late to e) }; now += 0.004 }
            assertEquals(s.song.id, s.intro, out.map { it.second })
            for ((t, e) in out) assertEquals(s.song.id, e.beat / c.bps, t, 1e-6)
            assertEquals(s.song.id, s.introBeats / c.bps, now, 0.005)
            assertEquals(0, c.next); assertEquals(0.0, c.pos, 0.0)
            val d = ConcertClock(s); d.begin(); d.advance(0.5) { _, _ -> }; d.press { _, _ -> }
            assertEquals(1, d.next); assertTrue(d.intro < 0.0)
        }
    }

    /** Rien de ce qui est écrit à partir d'une note ne sonne avant que l'enfant ne la joue, même s'il attend très longtemps. */
    @Test
    fun never_ahead_of_the_child() {
        for (s in scores) {
            val (out, _) = play(s) { i, _ -> if (i % 7 == 3) 9.0 else beatLen(s, i) * 0.6 }
            for (x in out) if (written(s, x) && x.pressed < s.notes.size)
                assertTrue("${s.song.id} temps ${x.e.beat} avant la note ${x.pressed}", x.e.beat < s.at[x.pressed])
        }
    }

    /** Ce qui est écrit sur une note de l'enfant sonne au même instant qu'elle. */
    @Test
    fun hits_land_exactly_on_the_child_note() {
        for (s in scores) {
            val (out, times) = play(s) { i, _ -> beatLen(s, i) * (0.5 + 0.23 * (i % 4)) }
            for (i in s.notes.indices) for (e in s.events) if (abs(e.beat - s.at[i]) < 1e-3f) {
                val x = out.first { it.e === e }
                assertEquals("${s.song.id} note $i", times[i], x.time, 1e-6)
            }
        }
    }

    /** Un enfant régulier entend un accompagnement régulier : chaque son écrit tombe à sa place, à quelques millisecondes. */
    @Test
    fun steady_child_gets_a_steady_band() {
        for (s in scores) for (pace in doubleArrayOf(0.55, 0.8, 1.0)) {
            val spb = 60.0 / s.song.bpm / pace
            val (out, times) = play(s) { i, _ -> beatLen(s, i) * spb }
            // après les premières mesures, le temps que l'orchestre prenne le tempo
            val from = s.at.indexOfFirst { it >= 12f }
            var worst = 0.0; var heard = 0; var due = 0
            for (e in s.events) {
                if (e.beat < s.at[from] || e.beat >= s.at.last()) continue
                due++
                val x = out.firstOrNull { it.e === e } ?: continue
                heard++
                val want = times[from] + (e.beat - s.at[from]) * spb
                worst = maxOf(worst, abs(x.time - want))
            }
            assertTrue("${s.song.id} x$pace : ${(worst * 1000).toInt()} ms", worst < 0.045)
            assertTrue("${s.song.id} x$pace : $heard/$due joués", heard >= due * 0.98)
        }
    }

    /** L'orchestre ne va jamais plus vite que l'enfant (à 5 % près une fois calé), et ne dépasse jamais un tempo de fête. */
    @Test
    fun never_rushes() {
        for (s in scores) for (pace in doubleArrayOf(0.4, 0.6, 0.9, 1.6)) {
            val spb = 60.0 / s.song.bpm / pace
            var c: ConcertClock? = null
            play(s) { i, k -> c = k
                if (i > 14) assertTrue("${s.song.id} x$pace ${k.bps * spb}", k.bps * spb < 1.05)
                assertTrue(k.bps <= s.song.bpm / 60.0 * ConcertClock.FASTEST + 1e-9)
                beatLen(s, i) * spb }
            assertTrue(c!!.finished)
        }
    }

    /** Une hésitation ne ralentit pas le morceau ; l'attente reste accompagnée, tout doucement, puis de plus en plus discrète. */
    @Test
    fun hesitation_keeps_tempo_and_never_goes_silent() {
        for (s in scores) {
            val spb = 60.0 / s.song.bpm
            val stop = s.notes.size / 2
            var before = 0.0; var after = 0.0
            val (out, times) = play(s) { i, c -> if (i == stop) before = c.bps; if (i == stop + 1) after = c.bps; if (i == stop) 12.0 else beatLen(s, i) * spb }
            assertEquals(s.song.id, before, after, 1e-9)
            val soft = out.filter { !written(s, it) && it.time in times[stop - 1]..times[stop] }
            assertTrue(s.song.id, soft.size >= 6)
            assertTrue(s.song.id, soft.all { it.e.vel < 0.35f && it.e.part != Part.CROWD && it.e.note.let { n -> it.e.part == Part.DRUMS || s.chordNear(s.at[stop] - 0.01f).has(n) } })
            val gaps = (listOf(times[stop - 1]) + soft.map { it.time } + times[stop]).zipWithNext { a, b -> b - a }
            assertTrue("${s.song.id} silence de ${gaps.max()} s", gaps.max() < 4.5)
        }
    }
}
