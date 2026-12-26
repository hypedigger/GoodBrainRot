package com.goodbrainrot.app.ui.alive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** La course sur la table : toujours faisable, jamais sans fin pour qui ne saute pas, et la même à toutes les cadences d'image. */
class DashTest {
    /** Un joueur correct : il saute quand l'obstacle arrive, et garde le doigt posé [hold] secondes. */
    private fun play(d: Dash, seconds: Float, dt: Float, lead: Float = 0.33f, hold: Float = 0.12f) {
        var t = 0f; var down = 0f
        while (t < seconds && !d.over) {
            val b = d.blocks.filter { it.knocked <= 0f && it.x > d.x }.minByOrNull { it.x }
            if (down > 0f) { down -= dt; if (down <= 0f) d.press(false) } else if (b != null && d.grounded && (b.x - b.kind.half - d.x) / (d.speed + if (b.kind == Bump.CRAYON) 0.75f else 0f) < lead) { d.press(true); down = hold }
            d.step(dt); t += dt
        }
    }

    @Test fun `every track can be run for three minutes without a scratch`() {
        for (level in 0..2) for (seed in 1L..12L) { val d = Dash(level, seed); play(d, 180f, 1f / 60f); assertEquals("level $level seed $seed at ${d.x}", Dash.LIVES, d.left); assertTrue("${d.stars}", d.stars > 60) }
    }

    @Test fun `on a slow device too`() { for (seed in 1L..6L) { val d = Dash(1, seed); play(d, 90f, 1f / 24f); assertEquals("seed $seed at ${d.x}", Dash.LIVES, d.left) } }

    @Test fun `a sloppy player gets some way all the same`() { for (seed in 1L..6L) { val d = Dash(0, seed); play(d, 60f, 1f / 60f, lead = 0.45f, hold = 0.02f); assertTrue("seed $seed at ${d.x}", d.x > 25f) } }

    @Test fun `never jumping ends the race after three bumps`() {
        for (level in 0..2) { val d = Dash(level, 3L); var t = 0f; while (!d.over && t < 60f) { d.step(1f / 60f); t += 1f / 60f }; assertTrue(d.over); assertEquals(0, d.left); assertEquals(3, d.heard.count { it is DashEvent.Hit }); assertEquals(DashEvent.Over, d.heard.last()); assertTrue("too soon: $t", t > 7f); val x = d.x; d.step(0.1f); assertEquals(x, d.x, 0f) }
    }

    @Test fun `the same track whatever the frame rate`() {
        val a = Dash(1, 9L); val b = Dash(1, 9L); repeat(600) { a.step(1f / 60f) }; repeat(100) { b.step(0.1f) }; assertEquals(a.x, b.x, 0.15f); assertEquals(a.left, b.left)
    }

    @Test fun `a finger a little early still counts, holding jumps higher`() {
        fun top(hold: Boolean): Float { val d = Dash(1, 1L); d.step(0.05f); d.press(true); if (!hold) { d.step(0.01f); d.press(false) }; var m = 0f; repeat(60) { d.step(1f / 60f); m = maxOf(m, d.y) }; return m }
        assertTrue(top(true) > top(false) + 0.3f)
        val d = Dash(1, 1L); d.press(true); d.step(0.02f); d.press(false); while (!d.grounded && d.y > 0.35f || d.vy > 0f) d.step(1f / 120f)
        while (d.y > 0.4f) d.step(1f / 120f); d.press(true); d.heard.clear(); repeat(20) { d.step(1f / 60f) }; assertTrue(d.heard.any { it is DashEvent.Jump }); assertFalse(d.grounded)
    }
}
