package com.goodbrainrot.app.ui.bubbles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** À deux : les moitiés d'écran se touchent sans se chevaucher, et chaque côté est un monde à part. */
class BubblesDuoTest {
    private val screens = listOf(1080f to 2340f, 720f to 1280f, 1600f to 2560f, 1081f to 2341f)

    @Test
    fun the_two_halves_cover_the_screen_exactly() {
        for ((a, b) in screens) for ((w, h) in listOf(a to b, b to a)) {
            val p = halfOf(0, w, h); val q = halfOf(1, w, h)
            assertEquals(w * h, p[2] * p[3] + q[2] * q[3], 0.5f)
            if (w > h) { assertEquals(p[0] + p[2], q[0], 0f); assertEquals(1f, q[4], 0f) }     // côte à côte, tous les deux à l'endroit
            else { assertEquals(q[1] + q[3], p[1], 0f); assertEquals(1f, p[4], 0f); assertEquals(-1f, q[4], 0f) }     // face à face
        }
    }

    @Test
    fun a_half_plays_alone_with_fewer_bubbles_on_a_phone() {
        val a = BubblesWorld(2f); val b = BubblesWorld(2f)
        for (w in listOf(a, b)) { w.noTreasure = true; w.resize(720f, 640f); w.startHalf(1, 1f, 3) }
        repeat(600) { a.update(1f / 60f); b.update(1f / 60f) }
        assertEquals(BubblesWorld.HALF_SLOTS, a.bubbles.count { it.kind == Bubble.KIND_GAME && it.active })
        assertEquals(3, a.scene)
        assertEquals(0f, a.veil, 0f)
        // on éclate d'un côté : l'autre ne bouge pas
        var pops = 0
        while (pops < 6) {
            val t = a.bubbles.firstOrNull { it.kind == Bubble.KIND_GAME && it.active && it.r > 0f && it.delayMs <= 0f && it.y in 0f..640f }
            if (t != null && a.tap(t.x, t.y).let { it == BubblesWorld.HIT_NORMAL || it == BubblesWorld.HIT_GIANT }) pops++
            a.update(1f / 60f); b.update(1f / 60f)
        }
        assertTrue(a.wonderLevel >= 1)
        assertEquals(0, b.wonderLevel)
    }

    @Test
    fun the_end_opens_on_the_richest_scenery_reached() {
        val w = BubblesWorld(2f); w.resize(720f, 1280f)
        w.openEnd(4, 3)
        assertEquals(BubblesWorld.MODE_OVER, w.mode)
        assertEquals(4, w.scene); assertEquals(3, w.wonderLevel)
        assertFalse(w.bubbles.any { it.kind == Bubble.KIND_GAME && it.active })
        repeat(120) { w.update(1f / 60f) }
        assertEquals(0f, w.veil, 0f)
    }

    @Test
    fun the_total_faces_each_child_in_turn() {
        assertEquals(0f, turn(-1f), 0f); assertEquals(0f, turn(1f), 0f)
        assertEquals(180f, turn(4f), 0f); assertEquals(0f, turn(7f), 0f)
        assertTrue(listOf(6, 9, 69, 90, 186).all { readsUpsideDown(it) })
        assertFalse(listOf(0, 8, 10, 53, 95).any { readsUpsideDown(it) })
    }
}
