package com.goodbrainrot.app.ui.popup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** La géométrie du livre animé : la page suit le doigt, ne traverse rien et ne saute jamais. */
class PopMathTest {
    @Test fun `a bent page never goes through the book and keeps its length`() {
        val o = FloatArray(3); val p = FloatArray(3)
        for (it in 0..20) for (l in -4..4) for (tw in -1..1) {
            val s = Sheet().apply { t = it / 20f; lead = l / 4f; twist = tw.toFloat() }
            for (z in floatArrayOf(-PAGE_Z, 0f, PAGE_Z)) {
                var len = 0f; s.point(0f, z, p)
                for (k in 1..40) { s.point(k / 40f, z, o); len += hypot(o[0] - p[0], o[1] - p[1]); o.copyInto(p); assertTrue("under the book: ${o[1]}", o[1] > -0.003f) }
                assertEquals(1f, len, 0.03f)
            }
        }
    }

    @Test fun `a page left alone always lands on the side it leans to`() {
        for (at in listOf(0.1f, 0.3f, 0.48f, 0.52f, 0.7f, 0.95f)) {
            val t = Turner(); t.grab(0, 0.5f); t.pull(at); repeat(240) { t.step(1 / 60f) }
            assertEquals(at, t.t, 0.01f)                    // tenue par le doigt, elle reste où il est
            t.release(0f); var side = -1; var n = 0
            while (side < 0 && n++ < 600) side = t.step(1 / 60f)
            assertEquals(if (at > 0.5f) 1 else 0, side); assertTrue("too long: $n", n < 150); assertTrue(!t.active)
        }
    }

    @Test fun `a flick turns the page from anywhere`() {
        val t = Turner(); t.grab(0, 0f); t.pull(0.12f); repeat(20) { t.step(1 / 60f) }; t.release(3f); var side = -1; var n = 0
        while (side < 0 && n++ < 600) side = t.step(1 / 60f)
        assertEquals(1, side)
    }

    @Test fun `nothing jumps whatever the finger does`() {
        val r = Random(4); val s = Sheet(); val t = Turner(); val o = FloatArray(3); var px = 0f; var py = 0f; var has = false; var finger = 0f
        repeat(20000) {
            when (r.nextInt(40)) { 0 -> if (!t.held) t.grab(if (t.t > 0.5f) 1 else 0, r.nextFloat() * 2 - 1); 1 -> t.release(r.nextFloat() * 6 - 3); 2 -> if (!t.held) t.auto(if (t.t > 0.5f) 0 else 1) }
            if (t.held) { finger = (finger + (r.nextFloat() - 0.5f) * 0.3f).coerceIn(0f, 1f); t.pull(finger) } else finger = t.t
            val wasActive = t.active; t.step(1 / 60f)
            s.t = t.t; s.lead = t.lead; s.twist = t.twist; s.point(1f, 0f, o)
            if (has && wasActive && t.active) assertTrue("jump ${hypot(o[0] - px, o[1] - py)}", hypot(o[0] - px, o[1] - py) < 0.45f)
            px = o[0]; py = o[1]; has = t.active
            assertTrue(t.t in 0f..1f && abs(t.lead) <= 1.01f)
        }
    }

    @Test fun `the calm pace takes longer but still arrives`() {
        fun time(p: Float): Int { val t = Turner(); t.pace = p; t.auto(1); var n = 0; while (t.step(1 / 60f) < 0 && n < 2000) n++; return n }
        assertTrue(time(1f) in 30..110); assertTrue(time(0.5f) > time(1f) * 3 / 2); assertTrue(time(0.5f) < 400)
    }

    @Test fun `scenes lie flat when the book is shut and stand when it is open`() {
        assertEquals(PIF / 2f, vFoldTilt(0f, 0.6f), 0.01f); assertEquals(0f, vFoldTilt(PIF, 0.6f), 0.01f)
        var last = 9f; for (i in 0..60) { val a = vFoldTilt(PIF * i / 60f, 0.6f); assertTrue(a <= last + 1e-4f); last = a }
        for (d in 0..5) { assertEquals(0f, standRise(0f, d / 5f), 0f); assertEquals(1f, standRise(PIF, d / 5f), 0f) }
    }

    @Test fun `every cut shape is filled without a hole`() {
        val shapes = listOf(Cut.star(0f, 0f, 1f), Cut.cloud(0f, 0f, 1f, 0.6f, 5, 3), Cut.arch(-1f, 0f, 1f, 2f), Cut.roundRect(-1f, -1f, 1f, 1f, 0.2f), Cut.ellipse(0f, 0f, 1f, 0.5f), Cut.poly(0f, 0f, 2f, 0f, 2f, 2f, 1f, 0.4f, 0f, 2f), Cut.stroke(Cut.line(0f, 0f, 0.5f, 0.6f, 1f, 0f, 1.6f, 0.5f), 0.1f))
        for ((k, p) in shapes.withIndex()) { val t = Cut.triangles(p); var a = 0f
            for (i in 0 until t.size / 3) { val (x, y, z) = Triple(t[i * 3] * 2, t[i * 3 + 1] * 2, t[i * 3 + 2] * 2); a += abs((p[y] - p[x]) * (p[z + 1] - p[x + 1]) - (p[y + 1] - p[x + 1]) * (p[z] - p[x])) / 2f }
            assertEquals("shape $k", abs(Cut.area(p)), a, abs(Cut.area(p)) * 0.02f + 1e-4f) }
    }
}
