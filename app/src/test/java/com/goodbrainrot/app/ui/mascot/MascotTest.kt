package com.goodbrainrot.app.ui.mascot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MascotTest {
    private fun Mascot.run(seconds: Float, fps: Int = 60, each: (Int) -> Unit = {}) { for (i in 0 until (seconds * fps).toInt()) { each(i); update(1f / fps) } }
    private fun Mascot.sane() { for (v in cur) assertTrue("$v", v.isFinite() && kotlin.math.abs(v) < 12f) }

    @Test fun everyMoodAndMoveStaysInOnePiece() {
        for (mood in Mascot.Mood.entries) for (act in Mascot.Act.entries) for (fps in intArrayOf(30, 60)) {
            val m = Mascot(3); m.mood = mood; m.enter()
            m.run(1f, fps); m.act(act); m.run(act.seconds + 0.6f, fps) { m.sane() }
            assertEquals(1f, m.presence, 0.01f)
        }
    }

    @Test fun aChildHammeringItNeverBreaksIt() {
        val m = Mascot(4); m.enter()
        m.run(12f) { i -> if (i % 3 == 0) m.poke(0.4f, 0.4f); m.tickle(); m.dance((i % 7) / 7f, 1f); m.look(9f, -9f); m.sane() }
    }

    @Test fun itDancesOnlyWhileTheChildPlays() {
        val m = Mascot(5); m.enter(); m.run(1f)
        m.run(4f) { i -> if (i % 24 == 0) m.dance(0.5f) }
        assertTrue(m.dancing)
        m.run(6f)
        assertTrue(!m.dancing)
    }

    @Test fun leavingHidesIt() {
        val m = Mascot(6); m.enter(); m.run(1f); m.leave(); m.run(0.6f)
        assertEquals(0f, m.presence, 0f)
    }

    @Test fun shapesFitShortIndices() {
        for (n in listOf(MascotDraw.BODY, MascotDraw.BODY_SMALL, MascotDraw.ARM, MascotDraw.LEG, MascotDraw.SHOE) +
            Costume.entries.filter { it.solid }.map { MascotDraw.COSTUME + it.name } + Costume.entries.filter { it.glass }.map { MascotDraw.GLASS + it.name }) {
            val g = MascotDraw.build(n)
            assertTrue(n, g.vertices in 4 until 65536)
            for (f in g.v) assertTrue(n, f.isFinite())
            for (i in g.idx) assertTrue(n, (i.toInt() and 0xFFFF) < g.vertices)
        }
    }
}
