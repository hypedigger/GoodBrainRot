package com.goodbrainrot.app.ui.village

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VillageShowTest {
    /** Quoi qu'il se passe dans un tour, l'image finale est exactement le plateau des règles, et rien ne sort du terrain en route. */
    @Test fun everyTurnEndsOnTheRealBoard() {
        for (seed in 1L..40L) {
            val side = if (seed % 2L == 0L) 5 else 6; val v = VillageSim.fresh(side, VillageMode.ALL[2], seed * 104729); val r = java.util.Random(seed)
            while (!v.over) {
                var fit = (0 until v.size).filter { v.fits(it) }; if (fit.isEmpty()) { v.swap(); fit = (0 until v.size).filter { v.fits(it) } }
                val cells = List(v.size) { v.at(it) }; val ids = List(v.size) { v.dog(it) }; val good = fit.filter { v.preview(it).isNotEmpty() }.ifEmpty { fit }
                val show = VillageShow(side, cells, ids, v.play(good[r.nextInt(good.size)])); assertTrue("${show.length}", show.length < 9f && show.ready <= show.length)
                var t = 0f; while (t < show.length) { for (n in show.frame(t)) { assertTrue(n.col in -0.01f..side - 0.99f && n.row in -0.01f..side - 0.99f && n.wide > 0f && n.tall > 0f && n.lift >= -0.001f) }; t += 0.09f }
                val end = show.frame(show.length + 0.5f); assertEquals((0 until v.size).count { v.at(it) != Piece.NONE }, end.size)
                for (n in end) { val c = Math.round(n.row) * side + Math.round(n.col); assertEquals(v.at(c), n.piece); if (n.piece == Piece.DOG) assertEquals(v.dog(c), n.id); assertEquals(1f, n.wide, 0.02f); assertEquals(0f, n.lift, 0.001f); assertEquals(c, n.cell) }
            }
        }
    }

    @Test fun headsOpenOneAfterTheOtherThenItCatchesFire() {
        val s = VillageShow(5, List(25) { if (it == 0) Piece.DOG else Piece.NONE }, List(25) { if (it == 0) 3 else 0 }, listOf(Ev.Sleep(3, 0, true)))
        val open = (0..100).map { i -> s.frame(i * 0.01f).single().rage.count { it >= 1f } }; assertEquals(listOf(0, 1, 2, 3), open.distinct()); assertEquals(Piece.SLEEPER, s.frame(1.2f).single().piece)
    }
}
