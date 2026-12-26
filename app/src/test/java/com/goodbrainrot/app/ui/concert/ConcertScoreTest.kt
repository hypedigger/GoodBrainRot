package com.goodbrainrot.app.ui.concert

import com.goodbrainrot.app.ui.LearnSong
import com.goodbrainrot.app.ui.PIANO_SONGS
import com.goodbrainrot.app.ui.XYLOPHONE_SONGS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** L'harmonie : chaque morceau a sa grille, elle tombe juste sous la mélodie, et l'accompagnement reste dans l'accord. */
class ConcertScoreTest {
    private val songs: List<LearnSong> = PIANO_SONGS + XYLOPHONE_SONGS
    private val scores = Colour.entries.flatMap { c -> PIANO_SONGS.map { ConcertScore(it, false, c) } + XYLOPHONE_SONGS.map { ConcertScore(it, true, c) } }          // (la longueur de la grille est vérifiée à la construction)

    @Test
    fun every_song_has_its_own_chart() { for (s in songs) assertTrue(s.id, ConcertScore.hasChart(s.id)) }

    /** Une note tenue (un temps ou plus), ou posée sur un début de mesure, appartient à l'accord qui sonne. */
    @Test
    fun long_notes_belong_to_their_chord() {
        for (s in scores) {
            var ok = 0; var all = 0; var first = 0; var firstOk = 0; val off = ArrayList<String>()
            for (i in s.notes.indices) {
                val ch = s.chordAt(s.at[i]) ?: continue
                val len = s.song.beats[i % s.song.size]
                val strong = s.bars.any { kotlin.math.abs(it.start - s.at[i]) < 1e-3f }
                if (len < 1f && !strong) continue
                all++; if (strong) first++
                if (ch.has(s.notes[i])) { ok++; if (strong) firstOk++ } else {
                    off.add("${s.at[i]}:${s.notes[i]}/${ch.name}")
                    // hors de l'accord, seulement de passage : jamais tenue plus d'un temps et demi, suivie d'un pas
                    assertTrue("${s.song.id} ${off.last()}", len <= 1.5f)
                    if (i + 1 < s.notes.size) assertTrue("${s.song.id} ${off.last()} saute", kotlin.math.abs(s.notes[i + 1] - s.notes[i]) <= 2)
                }
            }
            println("${s.song.id}: $ok/$all in chord, passing $off")
            // les mélodies d'enfants marchent par degrés : des notes de passage, oui, mais jamais sur le premier temps
            // (sauf la broderie de « Joyeux anniversaire », deux fois sur huit)
            assertTrue("${s.song.id} $ok/$all", ok >= all * 0.7)
            assertTrue("${s.song.id} premiers temps $firstOk/$first", if (s.song.id == "birthday") first - firstOk <= 2 else firstOk == first)
        }
    }

    /** La fin se pose sur la tonique, avec la dernière note de la mélodie dans l'accord. */
    @Test
    fun songs_end_at_home() {
        for (s in scores) {
            val last = s.spans.last().chord!!
            assertTrue(s.song.id, last.has(s.notes.last()))
            assertEquals(s.song.id, s.notes.last() % 12, last.root)
        }
    }

    /** Cordes et clochettes restent dans l'accord ; la basse aussi, sauf un pas de passage qui mène à la note suivante. */
    @Test
    fun band_plays_chord_notes_in_a_comfortable_range() {
        for (s in scores) {
            val bass = s.events.filter { it.part == Part.BASS }
            for ((k, e) in bass.withIndex()) {
                assertTrue("${s.song.id} basse ${e.note}", e.note in 28..48)
                if (e.beat >= s.total || s.chordNear(e.beat).has(e.note)) continue
                assertTrue("${s.song.id} ${e.beat} basse ${e.note} hors de l'accord sur un temps fort", s.chordAt(e.beat) != null && s.spans.none { it.start == e.beat })
                val next = bass[k + 1]
                assertTrue("${s.song.id} ${e.beat} basse ${e.note} puis ${next.note}", kotlin.math.abs(next.note - e.note) <= 2 && next.beat - e.beat <= 1f)
            }
            for (e in s.events) if (e.beat < s.total) when (e.part) {
                Part.GUITAR -> { assertTrue("${s.song.id} cordes ${e.note}", e.note in 40..76); assertTrue("${s.song.id} ${e.beat} ${e.note} ${s.chordNear(e.beat - 0.06f).name}", s.chordNear(e.beat - 0.06f).has(e.note) || s.chordNear(e.beat).has(e.note)) }
                Part.CHIME -> assertTrue("${s.song.id} ${e.beat}", s.chordNear(e.beat).has(e.note) || s.chordNear(e.beat - 1f).has(e.note))
                Part.DRUMS, Part.CROWD -> assertTrue(s.song.id, e.note in Drum.entries.indices)
                else -> {}
            }
        }
    }

    /** Le contre-chant ne frotte jamais longtemps contre la mélodie, et se pose dans l'accord. */
    @Test
    fun the_answer_sings_with_the_melody() {
        for (s in scores) {
            val up = if (s.xylophone) 12 else 0
            var long = 0; var ok = 0
            for (e in s.events) if (e.part == Part.WIND && e.beat < s.total) {
                assertTrue("${s.song.id} ${e.note}", e.note in 50..79)
                if (e.len >= 0.9f) { long++; if (s.chordNear(e.beat).has(e.note)) ok++ }
                for (i in s.notes.indices) {
                    val a = maxOf(s.at[i], e.beat); val b = minOf(if (i + 1 < s.at.size) s.at[i + 1] else s.total, e.beat + e.len)
                    val d = kotlin.math.abs(s.notes[i] + up - e.note) % 12
                    if (b - a > 1.05f) assertTrue("${s.song.id} temps $a : ${s.notes[i] + up} contre ${e.note}", d != 1 && d != 11)
                }
            }
            println("${s.song.id}: contre-chant $ok/$long dans l'accord")
            assertTrue("${s.song.id} $ok/$long", ok >= long * 0.7)
        }
    }

    /** L'introduction est courte, tombe sur la mesure de la levée, et compte la dernière mesure aux baguettes. */
    @Test
    fun the_intro_leads_to_the_first_note() {
        for (s in scores) {
            val lift = if (s.bars.first().len < s.meter) s.bars.first().len else 0f
            assertEquals(s.song.id, 0f, (s.introBeats + lift) % s.meter, 1e-3f)
            assertTrue(s.song.id, s.introBeats / s.song.bpm * 60 / ConcertClock.START_PACE < 7.0)
            assertTrue(s.song.id, s.intro.all { it.beat >= -1e-3f && it.beat < s.introBeats })
            assertTrue(s.song.id, s.intro.any { it.part == Part.WIND } && s.intro.any { it.part == Part.BASS } && s.intro.count { it.part == Part.DRUMS && it.note == Drum.RIM.ordinal } >= 3)
        }
    }

    /** L'orchestre s'étoffe : jamais moins de monde à la fin qu'au début, et le public ne tape qu'une fois lancé. */
    @Test
    fun the_band_builds_up() {
        for (s in scores) {
            val lv = (0 until s.phrases).map { s.levelOf(it) }
            assertEquals(s.song.id, lv.sorted(), lv)
            assertEquals(s.song.id, 0, lv.first()); assertEquals(s.song.id, 2, lv.last())
            assertTrue(s.song.id, s.events.any { it.part == Part.CROWD })
            assertTrue(s.song.id, s.events.filter { it.part == Part.CROWD }.minOf { it.beat } > 0f)
        }
    }

    @Test
    fun events_are_sorted_and_inside_the_song() {
        for (s in scores) {
            for (k in 1 until s.events.size) assertTrue(s.events[k].beat >= s.events[k - 1].beat)
            for (e in s.events) assertTrue(e.beat in 0f..s.end + 2f && e.vel in 0.05f..1f)
        }
    }
}
