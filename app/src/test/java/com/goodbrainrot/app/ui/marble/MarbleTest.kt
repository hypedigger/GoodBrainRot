package com.goodbrainrot.app.ui.marble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Les défis se gagnent avec leur solution, et pas sans ; les machines arrivent au bout ; une bille ne reste jamais coincée. */
class MarbleTest {
    private fun run(b: Board, sec: Float): MarbleSim { val m = MarbleSim(b); while (m.t < sec && !m.over) { m.tick(); m.events.clear() }; return m }
    private fun legal(name: String, b: Board) { for ((i, p) in b.pieces.withIndex()) { assertTrue("$name: $p outside", b.inside(p)); for (j in 0 until i) assertTrue("$name: $p over ${b.pieces[j]}", !b.clash(p, b.pieces[j])) } }

    @Test fun puzzles() {
        assertEquals(24, Puzzles.ALL.size)
        for (z in Puzzles.ALL) {
            val s = z.solved(); legal("puzzle ${z.index + 1}", s); assertTrue("puzzle ${z.index + 1} solved", z.won(run(s, 30f)))
            val e = run(z.board(), 40f); assertTrue("puzzle ${z.index + 1} won with nothing", !z.won(e)); assertTrue("puzzle ${z.index + 1} never ends", e.over)
            assertTrue("puzzle ${z.index + 1} box", z.box.isNotEmpty())
        }
    }
    @Test fun machines() {
        for (k in Machines.ALL) { val b = k.board(); legal(k.id, b); val m = run(b, 45f); if (k.id != "endless") assertEquals(k.id, m.balls.size, m.home); else assertTrue("endless stopped", !m.over) }
    }
    @Test fun sameRunTwice() {
        for (k in Machines.ALL) { val a = run(k.board(), 12f); val b = run(k.board(), 12f); for (i in a.balls.indices) { assertEquals(a.balls[i].x, b.balls[i].x, 0f); assertEquals(a.balls[i].y, b.balls[i].y, 0f) } }
    }
    @Test fun savedAndReadBack() {
        for (k in Machines.ALL) { val b = k.board(); val c = Board.decode(b.encode()); assertEquals(b.encode(), c.encode()); assertEquals(b.pieces.size, c.pieces.size) }
        assertEquals(0, Board.decode("nonsense;;s;7,7").pieces.count { it.part == Part.BELL })
    }
    @Test fun undoRedo() { val b = Board.fresh(); val s = b.encode(); b.remember(); b.add(Piece(Part.RAIL, 60, 80)); val t = b.encode(); assertTrue(b.undo()); assertEquals(s, b.encode()); assertTrue(b.redo()); assertEquals(t, b.encode()) }
    /** Où qu'on lâche une pièce sur un panneau presque vide, elle trouve une place permise. */
    @Test fun alwaysAPlace() {
        for (p in Part.entries) for (x in 0..14 step 2) for (y in 0..18 step 3) { val b = Board.fresh(); val s = b.settle(Piece(p, 56, 72), x.toFloat(), y.toFloat(), 1.2f, true); assertNotNull("$p at $x $y", s); assertTrue("$p at $x $y", b.free(s!!.piece)) }
    }
    /** Des machines au hasard : la course se termine toujours, et aucune bille ne s'échappe ni ne devient folle. */
    @Test fun neverStuck() {
        val r = java.util.Random(7); val parts = Part.entries.filter { it != Part.LIFT }
        repeat(400) { n ->
            val b = Board.fresh(); repeat(4 + r.nextInt(12)) { val p = parts[r.nextInt(parts.size)]; b.settle(Piece(p, 56, 72, r.nextInt(p.turns), r.nextInt(p.dials)), r.nextFloat() * 14f, 2f + r.nextFloat() * 15f, 1.2f, true)?.let { b.add(it.piece) } }
            val m = run(b, 90f); assertTrue("random $n still going: ${b.encode()}", m.over); for (q in m.balls) assertTrue("random $n lost: ${b.encode()}", !q.x.isNaN() && !q.y.isNaN() && abs(q.x) < 40f && q.y > -3f && q.y < 30f)
        }
    }
}
