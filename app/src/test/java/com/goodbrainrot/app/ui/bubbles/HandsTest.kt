package com.goodbrainrot.app.ui.bubbles

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** « Sans toucher l'écran » : la caméra remise droite, ce qui compte comme une main, et la mise en place. */
class HandsTest {
    // ---- l'image du capteur
    @Test fun uprightAndMirrored() {
        // 3 × 2 : 1 2 3 / 4 5 6
        val from = byteArrayOf(1, 2, 3, 4, 5, 6); val to = ByteArray(6)
        HandsUpright.turn(from, 3, 2, 0, to); assertArrayEquals(byteArrayOf(3, 2, 1, 6, 5, 4), to)
        HandsUpright.turn(from, 3, 2, 180, to); assertArrayEquals(byteArrayOf(4, 5, 6, 1, 2, 3), to)
        // un quart de tour à droite donne 4 1 / 5 2 / 6 3, puis le miroir
        HandsUpright.turn(from, 3, 2, 90, to); assertArrayEquals(byteArrayOf(1, 4, 2, 5, 3, 6), to)
        // un quart de tour à gauche donne 3 6 / 2 5 / 1 4, puis le miroir
        HandsUpright.turn(from, 3, 2, 270, to); assertArrayEquals(byteArrayOf(6, 3, 5, 2, 4, 1), to)
        assertEquals(2, HandsUpright.width(3, 2, 90)); assertEquals(3, HandsUpright.width(3, 2, 180))
    }
    @Test fun colourPairsStayTogether() {
        val from = byteArrayOf(1, 11, 2, 12, 3, 13, 4, 14); val to = ByteArray(8)
        HandsUpright.turn(from, 2, 2, 90, to, 2); assertArrayEquals(byteArrayOf(1, 11, 3, 13, 2, 12, 4, 14), to)
    }
    @Test fun shrinkAveragesUnsignedBytes() {
        val from = byteArrayOf(0, 100, 200.toByte(), 200.toByte(), 100, 0, 200.toByte(), 200.toByte()); val to = FloatArray(2)
        HandsUpright.shrink(from, 4, 2, to, 2, 1); assertArrayEquals(floatArrayOf(50f, 200f), to, 0.01f)
    }
    @Test fun cropFillsTheScreen() {
        val c = FloatArray(4)
        HandsImage.crop(80, 60, 2400f, 1080f, c); assertEquals(1f, c[2], 1e-4f); assertEquals(0.6f, c[3], 1e-3f); assertEquals(0.2f, c[1], 1e-3f)
        HandsImage.crop(60, 80, 1080f, 2400f, c); assertEquals(1f, c[3], 1e-4f); assertEquals(0.6f, c[2], 1e-3f); assertEquals(0.2f, c[0], 1e-3f)
    }

    // ---- ce qui éclate une bulle, ce qui n'en éclate pas
    private fun trial(land: Boolean, light: Float, secs: Float = 6f, set: HandScenes.() -> Unit) = HandTrial(HandScenes(land, if (light < 1f) 15 else 30, light, 41L).apply(set), secs, 5L).run()
    private fun everywhere(secs: Float = 6f, set: HandScenes.() -> Unit) = listOf(true to 1f, false to 1f, true to 0.25f, false to 0.25f).map { (l, b) -> trial(l, b, secs, set) }
    private fun HandScenes.waving(v: Float) { hands = { t -> val a = t * v / 0.13f; floatArrayOf(sw * 0.5f - 0.18f + 0.11f * cos(a * 0.6f), sh * 0.44f + 0.15f * sin(a * 0.8f), sw * 0.5f + 0.19f + 0.10f * sin(a * 0.7f), sh * 0.40f + 0.16f * sin(a * 0.9f)) } }

    @Test fun nothingBurstsInAnEmptyRoom() { for (r in everywhere { child = false }) assertEquals(0, r.pops) }
    @Test fun nothingBurstsWhenTheChildOnlyStands() { for (r in everywhere { sway = 0.005f }) assertEquals(0, r.pops) }
    @Test fun nothingBurstsWhenTheLightChanges() { for (r in everywhere { lamp = { t -> if (t > 3f) 0.6f else 1f } }) assertEquals(0, r.pops) }
    @Test fun aNudgedPhoneFreezesTheHands() {
        for (r in everywhere { feels = true; phone = { t -> val q = t - 3f; if (q < 0f || q > 0.6f) FloatArray(3) else floatArrayOf(0.02f * sin(q * 30f), 0.012f * sin(q * 41f), 0f) } }) { assertTrue(r.frozen > 0); assertTrue("${r.pops}", r.pops <= 1) }
    }
    @Test fun aParentWalkingBehindBurstsAlmostNothing() {
        val all = everywhere { parent = { t -> val q = (t - 1.8f) * 0.33f - 0.15f; if (q < -0.15f || q > sw + 0.15f) Float.NaN else q } }
        assertTrue(all.any { it.passer > 0 }); assertTrue("${all.map { it.pops }}", all.sumOf { it.pops } <= 3)
    }
    @Test fun wavingHandsBurstMostBubbles() {
        val all = everywhere(8f) { waving(0.5f) }; val aimed = all.sumOf { it.reached }; val got = all.sumOf { it.caught }
        assertTrue("$aimed", aimed >= 15); assertTrue("$got / $aimed", got >= aimed * 0.75f)
    }

    // ---- la mise en place
    private fun world(w: Float = 1080f, h: Float = 2340f) = BubblesWorld(3f).apply { noTreasure = true; resize(w, h) }
    private fun BubblesWorld.run(secs: Float) { var t = 0f; while (t < secs) { update(1f / 60f); t += 1f / 60f } }
    @Test fun twoBubblesWaitOnEitherSide() {
        for ((w, h) in listOf(1080f to 2340f, 2340f to 1080f)) {
            val g = world(w, h); g.startPlacing(0, 0); g.run(12f)
            val a = g.bubbles[0]; val b = g.bubbles[1]; assertTrue(a.active && b.active); assertFalse(g.placed); assertTrue(a.x < w * 0.4f && b.x > w * 0.6f)
            for (o in listOf(a, b)) assertTrue(o.y > o.r && o.y < h * 0.6f)
            assertTrue((2 until BubblesWorld.SLOTS).none { g.bubbles[it].active })
            g.tap(a.x, a.y); assertFalse(g.placed); g.tap(b.x, b.y); assertTrue(g.placed)
            g.startGame(0, 1f, 0); assertFalse(g.placing); assertFalse(g.placed)
        }
    }
    @Test fun bubblesAreBiggerForHands() {
        fun mean(on: Boolean): Float { var s = 0f; var n = 0; for (k in 0 until 12) { val g = world(); g.hands = on; g.startGame(0, 1f, 0); g.run(2f); for (b in g.bubbles) if (b.active && !b.giant) { s += b.r; n++ } }; return s / n }
        assertTrue(mean(true) > mean(false) * 1.1f)
    }
}
