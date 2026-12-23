package com.goodbrainrot.app.ui.bubbles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** L'embellissement du décor : il ne fait que monter, à tous les niveaux, et ne dépend que des bulles éclatées. */
class BubblesWonderTest {
    private fun world() = BubblesWorld(2f).also { it.noTreasure = true; it.resize(720f, 1280f) }
    private fun BubblesWorld.wait(s: Float) { repeat((s * 60).toInt()) { update(1f / 60f) } }

    /** Touche une bulle visible ; renvoie vrai si elle a éclaté. */
    private fun BubblesWorld.popOne(): Boolean {
        val b = bubbles.firstOrNull { it.kind == Bubble.KIND_GAME && it.active && it.r > 0f && it.delayMs <= 0f && it.y < h && it.y > 0f } ?: return false
        return tap(b.x, b.y).let { it == BubblesWorld.HIT_NORMAL || it == BubblesWorld.HIT_GIANT }
    }

    @Test
    fun the_scene_only_ever_gets_richer() {
        for (level in 0..2) {
            val w = world(); w.startGame(level, 1f)
            var before = 0; var pops = 0
            while (pops < 60) {
                w.wait(0.1f)
                if (w.popOne()) pops++
                w.tap(-500f, -500f)                                  // un toucher dans le vide ne coûte rien
                assertTrue(w.wonderLevel >= before); before = w.wonderLevel
            }
            assertEquals(BubblesWorld.WONDER_MAX, w.wonderLevel)
            // une longue pause ne coûte rien non plus
            w.wait(30f)
            assertEquals(BubblesWorld.WONDER_MAX, w.wonderLevel)
            assertTrue(w.wonder > 4.9f)
            // et les parades continuent
            val seen = w.milestoneSeq
            while (pops < 160) { w.wait(0.1f); if (w.popOne()) pops++ }
            assertTrue(w.milestoneSeq >= seen + 3)
        }
    }

    @Test
    fun the_first_milestone_comes_quickly_and_a_new_game_starts_afresh() {
        val w = world(); w.startGame(1, 1f)
        var pops = 0
        while (pops < 5) { w.wait(0.1f); if (w.popOne()) pops++ }
        assertTrue(w.wonderLevel >= 1)
        w.startGame(1, 1f)
        assertEquals(0, w.wonderLevel)
        assertTrue(w.guests.none { it.active })
    }

    @Test
    fun bubbles_popped_in_a_row_are_counted_and_a_rest_starts_again_from_one() {
        val w = world(); w.startGame(2, 1.7f)
        w.wait(3f)
        var pops = 0
        while (pops < 4) { w.wait(0.05f); if (w.popOne()) pops++ }
        assertTrue(w.run >= 3)
        w.wait(2.5f)
        while (!w.popOne()) w.wait(0.05f)
        assertEquals(1, w.run)
    }
}
