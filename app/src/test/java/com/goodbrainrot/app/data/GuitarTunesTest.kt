package com.goodbrainrot.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuitarTunesTest {
    @Test fun `every guitar has two tunes of a sensible length`() {
        for (t in GuitarTypes.ALL) {
            val tunes = GuitarTunes.of(t.id)
            assertEquals(t.id, 2, tunes.size)
            for (u in tunes) assertTrue("${u.id} ${u.seconds(u.length)}", u.seconds(u.length) in 10.0..40.0)
        }
    }

    @Test fun `melodies fall on the default neck`() {
        for (t in GuitarTypes.ALL) for (u in GuitarTunes.of(t.id)) {
            val open = t.stringNotes(if (t.id == "ukulele" || t.id == "bass") 4 else 6)
            val f = TuneFingering(u, open, 11)
            u.notes.forEachIndexed { i, n -> if (f.fret[i] >= 0) assertEquals(n.midi, open[f.string[i]] + f.fret[i]) }
            val lost = f.fret.count { it < 0 }
            assertTrue("${u.id}: $lost of ${u.notes.size} off the neck", lost <= u.notes.size / 20)
        }
    }

    @Test fun `notes struck together use different strings`() {
        for (t in GuitarTypes.ALL) for (n in 4..6) for (u in GuitarTunes.of(t.id)) {
            val f = TuneFingering(u, t.stringNotes(n), 5)
            for ((_, g) in u.notes.indices.groupBy { u.notes[it].beat }) if (g.size <= n) assertEquals(u.id, g.size, g.map { f.string[it] }.toSet().size)
        }
    }
}
