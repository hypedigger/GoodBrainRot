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
    private val scores = songs.map { ConcertScore(it) }          // (la longueur de la grille est vérifiée à la construction)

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

    @Test
    fun band_plays_only_chord_notes_in_a_comfortable_range() {
        for (s in scores) for (e in s.events) when (e.part) {
            Part.BASS -> { assertTrue("${s.song.id} basse ${e.note}", e.note in 28..45); assertTrue(s.song.id, s.chordNear(e.beat).has(e.note)) }
            Part.GUITAR -> { assertTrue("${s.song.id} guitare ${e.note}", e.note in 40..76); assertTrue("${s.song.id} ${e.beat} ${e.note} ${s.chordNear(e.beat).name}", s.chordNear(e.beat).has(e.note)) }
            else -> assertTrue(s.song.id, e.note in Drum.entries.indices)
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
            for (e in s.events) assertTrue(e.beat in 0f..s.total && e.vel in 0.05f..1f)
        }
    }
}
