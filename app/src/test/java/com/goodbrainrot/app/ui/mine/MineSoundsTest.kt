package com.goodbrainrot.app.ui.mine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Le bruit de l'outil : un seul à la fois, muet dès qu'on ne creuse plus, et rien ne reste allumé. */
class MineSoundsTest {
    private class Desk(var ready: Boolean = true) {
        val volume = HashMap<Int, Float>(); val gear = HashMap<Int, Int>(); var next = 1; var starts = 0
        val loop = ToolLoop({ t, v -> if (!ready) 0 else { starts++; volume[next] = v; gear[next] = t; next++ } }, { id, v, r -> assertTrue(id in volume); assertTrue(r in 0.96f..1.04f); volume[id] = v }, { volume.remove(it) })
        val heard get() = volume.filterValues { it > 0f }.keys
    }

    @Test fun `un seul outil a la fois et le silence tout de suite`() {
        val d = Desk(); val rnd = Random(3); var dig = false; var tool = 0
        for (i in 0 until 60_000) {
            if (rnd.nextFloat() < 0.08f) dig = !dig; if (rnd.nextFloat() < 0.01f) tool = rnd.nextInt(5)
            d.loop.follow(i * 16L, dig, tool)
            assertTrue("deux outils ensemble", d.heard.size <= 1); assertTrue("trop de flux", d.volume.size <= 1)
            if (!dig) assertEquals("l'outil tourne dans le vide", 0, d.heard.size)
            for (id in d.heard) { assertEquals(tool, d.gear[id]); assertTrue(d.volume.getValue(id) <= ToolLoop.LEVEL[tool]) }
        }
        d.loop.hush(); assertEquals(0, d.volume.size)
    }

    @Test fun `le bruit part des qu'il est pret et ne repart pas pendant qu'on creuse`() {
        val d = Desk(false); for (i in 0..9) d.loop.follow(i * 16L, true, 2); assertEquals(0, d.starts)
        d.ready = true; for (i in 10..600) d.loop.follow(i * 16L, true, 2); assertEquals(1, d.starts); assertEquals(1, d.heard.size)
        assertTrue("il s'efface un peu", d.volume.getValue(d.heard.first()) < ToolLoop.LEVEL[2] * 0.75f)
    }

    @Test fun `la pause ne laisse rien tourner`() {
        val d = Desk(); d.loop.follow(0L, true, 1); d.loop.hush(); assertEquals(0, d.volume.size)
        d.loop.follow(16L, true, 1); d.loop.follow(32L, false, 1); d.loop.hush(); assertEquals(0, d.volume.size)
    }
}
