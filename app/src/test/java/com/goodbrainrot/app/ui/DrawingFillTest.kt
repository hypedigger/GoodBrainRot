package com.goodbrainrot.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/** Le pot de peinture de l'atelier de dessin et le texte des coloriages. */
class DrawingFillTest {
    private val w = 270
    private val h = 360

    /** Un rond au feutre, avec un trou de [hole] cases à droite. */
    private fun ring(hole: Int, r: Float = 80f) = BooleanArray(w * h) { i ->
        val x = i % w - 135f; val y = i / w - 180f
        abs(hypot(x, y) - r) < 3f && !(x > 0 && abs(y) < hole / 2f)
    }

    private fun at(x: Int, y: Int) = y * w + x

    @Test fun closedRingKeepsTheColourInside() {
        val f = DrawingFill.region(ring(0), w, h, 135, 180)!!
        assertTrue(f[at(135, 180)]); assertTrue(f[at(135 + 74, 180)]); assertFalse(f[at(5, 5)])
    }

    @Test fun smallHoleDoesNotLeak() {
        for (hole in 1..7) {
            val f = DrawingFill.region(ring(hole), w, h, 135, 180)!!
            assertFalse("hole $hole", f[at(5, 5)]); assertFalse("hole $hole", f[at(135 + 100, 180)])
            assertTrue("hole $hole", f[at(135 - 70, 180)])
        }
    }

    @Test fun outsideStaysOutside() {
        val f = DrawingFill.region(ring(5), w, h, 5, 5)!!
        assertTrue(f[at(265, 355)]); assertFalse(f[at(135, 180)])
    }

    @Test fun startingNextToTheLineWorksToo() {
        val f = DrawingFill.region(ring(5), w, h, 135 - 75, 180)!!
        assertTrue(f[at(135, 180)]); assertFalse(f[at(5, 5)])
    }

    @Test fun narrowCornersAreFilled() {
        // un secteur pointu : la pointe est plus étroite que les trous qu'on ignore
        val wall = BooleanArray(w * h) { i ->
            val x = i % w - 40f; val y = i / w - 180f
            val d = abs(y) * 0.970f - x * 0.247f      // distance au bord du secteur, négative dedans
            if (d < 0f) x in 180f..186f else d < 4f && x < 186f
        }
        val f = DrawingFill.region(wall, w, h, 180, 180)!!
        assertTrue(f[at(50, 180)]); assertFalse(f[at(5, 5)])
    }

    @Test fun touchingALineIsNotAFill() = assertNull(DrawingFill.region(ring(0), w, h, 135 + 80, 180))

    @Test fun emptyPageFillsWhole() = assertEquals(w * h, DrawingFill.region(BooleanArray(w * h), w, h, 3, 3)!!.count { it })

    @Test fun colouringPagesAreReadable() {
        assertTrue(COLOURING_PAGES.size >= 12)
        assertEquals(COLOURING_PAGES.size, COLOURING_PAGES.map { it.key }.toSet().size)
        for (p in COLOURING_PAGES) {
            assertTrue("${p.key}: ${p.zones}", p.zones in 8..250)      // (un numéro de zone tient sur un octet)
            var open = 0
            for (l in p.lines) when (l.op) {
                'r', 'i' -> assertTrue("${p.key}: ${l.args}", l.args.startsWith("M") && l.args.endsWith("Z"))
                'l', 't' -> assertTrue(l.args.startsWith("M"))
                'e' -> assertTrue(l.args.split(' ').map { it.toFloat() }.size in 4..5)
                'd', 'c' -> assertEquals(3, l.args.split(' ').map { it.toFloat() }.size)
                'k' -> { open += if (l.args == "-") -1 else 1; assertTrue(open in 0..1) }
                else -> throw AssertionError("${p.key}: ${l.op}")
            }
            assertEquals(p.key, 0, open)
        }
    }
}
