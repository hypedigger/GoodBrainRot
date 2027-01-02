package com.goodbrainrot.app.ui.marble

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Les défis se gagnent avec un vrai doigt : chaque pièce est lâchée à côté de sa place, et seul l'aimant du jeu la pose.
 * (Poser les pièces au millimètre, comme [MarbleTest], ne prouve pas qu'un enfant y arrive.)
 */
class MarbleFingerTest {
    /** Part des essais gagnés quand le doigt tombe jusqu'à [off] cases trop loin. */
    private fun wins(z: Puzzle, off: Float, easy: Boolean, blind: Boolean): Float {
        val r = java.util.Random(z.index * 31L + 5); var won = 0
        repeat(TRIES) {
            val b = z.board()
            for (p in z.script.missing) {
                val a = r.nextFloat() * 6.283f; val d = off * sqrt(r.nextFloat())
                val held = p.copy(turn = if (blind) 0 else p.turn, fixed = false)
                val s = b.settle(held, p.x + cos(a) * d, p.y + sin(a) * d, if (easy) 2.3f else 1.25f, easy) ?: continue
                b.add(s.piece)
            }
            val m = MarbleSim(b); while (m.t < 30f && !m.over) { m.tick(); m.events.clear() }
            if (z.won(m)) won++
        }
        return won / TRIES.toFloat()
    }
    @Test fun aFingerIsEnough() {
        val bad = ArrayList<String>()
        for (z in Puzzles.ALL) {
            val easy = z.stage == 0
            val near = wins(z, 0.5f, easy, false); val far = wins(z, 0.9f, easy, false); val turned = wins(z, 0.5f, true, true)
            println("DOIGT défi ${z.index + 1} âge ${z.stage} pièces ${z.script.missing.size} : près ${(near * 100).toInt()} % loin ${(far * 100).toInt()} % sans tourner, petits ${(turned * 100).toInt()} %")
            if (near < 0.8f) bad += "${z.index + 1} ($near)"
        }
        assertTrue("défis trop durs à poser au doigt : $bad", bad.isEmpty())
    }
    private companion object { const val TRIES = 60 }
}
