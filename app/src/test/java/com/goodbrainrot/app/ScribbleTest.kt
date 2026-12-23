package com.goodbrainrot.app

import com.goodbrainrot.app.ui.History
import com.goodbrainrot.app.ui.scribblePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gribouillis : enlever et remettre un trait, et le dessin qui reste collé à la vitre quand on tourne l'appareil. */
class ScribbleTest {
    private fun history(vararg s: String) = History<String> { it.first().code }.apply { s.forEach { add(it) } }

    @Test fun undo_then_redo_gives_the_same_drawing() {
        val h = history("a", "b", "c")
        h.undo(); h.undo()
        assertEquals(listOf("a"), h.done)
        h.redo(); h.redo()
        assertEquals(listOf("a", "b", "c"), h.done)
        assertFalse(h.canRedo)
    }

    @Test fun a_long_stroke_goes_away_in_one_press() {
        val h = history("a", "b1", "c", "b2")      // b : un long trait en deux morceaux, un autre doigt entre les deux
        assertEquals(listOf("b1", "b2"), h.undo())
        assertEquals(listOf("a", "c"), h.done)
    }

    @Test fun a_new_stroke_forgets_the_removed_ones() {
        val h = history("a", "b")
        h.undo(); h.add("c")
        assertFalse(h.canRedo)
        assertTrue(h.redo().isEmpty())
        assertEquals(listOf("a", "c"), h.done)
        repeat(5) { h.undo() }
        assertFalse(h.canUndo)
    }

    @Test fun the_corners_of_the_glass_keep_their_place_in_every_direction() {
        // le coin en haut à gauche de l'appareil tenu droit (100 x 200), vu dans chaque sens
        assertEquals(0f to 0f, scribblePoint(0f, 0f, 100f, 200f, 0))
        assertEquals(0f to 0f, scribblePoint(0f, 100f, 200f, 100f, 1))
        assertEquals(0f to 0f, scribblePoint(100f, 200f, 100f, 200f, 2))
        assertEquals(0f to 0f, scribblePoint(200f, 0f, 200f, 100f, 3))
    }
}
