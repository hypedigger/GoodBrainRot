package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.party.NoSink
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HouseTest {
    @Test fun `a new house already has one thing to use in every room`() {
        val h = House.read(null)
        for (r in Room.entries) assertEquals(r.name, 1, Piece.entries.count { it.room == r && h[it.ordinal] >= 0 })
        assertEquals(24, Piece.entries.size); assertTrue(Piece.entries.all { it.price in 0..300 })
    }
    @Test fun `what was won is read back, and a damaged save loses nothing else`() {
        val h = House.read(null); h[Piece.PIANO.ordinal] = 4; h[Piece.SOFA.ordinal] = 0
        assertArrayEquals(h, House.read(House.write(h)))
        val q = House.read("PIANO:4,NOTHING:2,LAMP:x,RUG:99"); assertEquals(4, q[Piece.PIANO.ordinal]); assertEquals(Piece.LAMP.hue, q[Piece.LAMP.ordinal]); assertEquals(HouseToys.HUES.lastIndex, q[Piece.RUG.ordinal]); assertTrue(q[Piece.BED.ordinal] >= 0)
        assertArrayEquals(intArrayOf(0, 1, 4, 3), House.readWalls("0,,9"))
    }
    /** Touché au milieu, chaque meuble répond, à toutes les tailles d'écran. */
    @Test fun `every piece can be reached by a finger`() {
        for (aspect in floatArrayOf(0.46f, 0.5625f, 0.625f, 1.6f, 1.78f, 2.16f)) for (r in Room.entries) for (owned in booleanArrayOf(true, false)) {
            val hues = House.read(null); if (owned) for (p in Piece.entries) hues[p.ordinal] = p.hue
            for (p in Piece.entries) if (p.room == r) {
                val s = HouseScene(Mascot(3), hues, IntArray(4)); s.shape(aspect, 1200); s.go(r.ordinal); s.update(0.016f); s.shape(aspect, 1200); s.update(0.016f)
                var hit = -1; s.onEvent = { w, k -> if (w == HouseScene.What.PIECE || w == HouseScene.What.GHOST) hit = k }
                val o = s.middle(p); s.touch(o[0], o[1]); assertEquals("${p.name} at $aspect", p.ordinal, hit); assertTrue(p.name, o[0] in 0f..1f && o[1] in 0f..1f)
            }
        }
    }
    @Test fun `the mascot goes where it is asked, by the arch or by a hop upstairs, and never leaves the house`() {
        val hues = House.read(null); for (p in Piece.entries) hues[p.ordinal] = p.hue
        val m = Mascot(3); val s = HouseScene(m, hues, IntArray(4)); m.enter(); s.shape(0.46f, 1200); s.draw(NoSink); val rnd = java.util.Random(2)
        for (k in 0 until 60) { val r = rnd.nextInt(4); s.go(r); repeat(600) { _ -> s.update(1f / 60) }; assertEquals("step $k", r, s.position)
            s.touch(0.1f + 0.8f * rnd.nextFloat(), 0.3f + 0.4f * rnd.nextFloat()); repeat(200) { _ -> s.update(1f / 60) }; s.draw(NoSink) }
        assertTrue(m.presence > 0.9f)
    }
}
