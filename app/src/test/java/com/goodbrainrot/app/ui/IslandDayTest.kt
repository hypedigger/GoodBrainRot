package com.goodbrainrot.app.ui

import com.goodbrainrot.app.ui.island.IslandDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Lumière de l'île selon l'heure : rien ne change en plein jour, tout est allumé la nuit, et jamais de saut. */
class IslandDayTest {
    private fun at(h: Float) = IslandDay().also { it.set(h) }

    @Test fun middayLooksLikeBefore() {
        for (h in listOf(9.2f, 12f, 16.7f)) {
            val d = at(h)
            assertEquals(1.08f, d[IslandDay.KEY], 1e-4f); assertEquals(0.64f, d[IslandDay.SKY + 2], 1e-4f)
            assertEquals(1f, d[IslandDay.TINT], 1e-4f); assertEquals(1.55f, d.expo, 1e-4f)
            assertEquals(0f, d.lamp, 1e-4f); assertEquals(0f, d.stars, 1e-4f); assertEquals(1f, d.birds, 1e-4f)
        }
    }

    @Test fun nightIsLit() {
        for (h in listOf(22f, 0f, 3f, 24f, -1f)) {
            val d = at(h)
            assertEquals(1f, d.lamp, 1e-4f); assertEquals(1f, d.stars, 1e-4f); assertEquals(0f, d.birds, 1e-4f)
        }
        assertTrue(at(7.4f).mist > 0.95f); assertTrue(at(19.5f).sun > 0.95f)
    }

    @Test fun neverJumps() {
        val a = at(0f)
        var last = FloatArray(IslandDay.SIZE) { a[it] }
        for (m in 1..(24 * 60)) {
            val d = at(m / 60f)
            for (k in last.indices) assertTrue("k=$k at ${m / 60f} h", abs(d[k] - last[k]) < 0.09f)
            assertEquals(1f, d.lx * d.lx + d.ly * d.ly + d.lz * d.lz, 1e-3f)
            last = FloatArray(IslandDay.SIZE) { d[it] }
        }
    }
}
