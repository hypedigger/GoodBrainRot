package com.goodbrainrot.app.ui.jelly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.random.Random

/** Les sons des Gommimaux : une cascade qui monte juste, des prises qui changent, et jamais de mitraille. */
class JellyEarTest {
    private class Shot(val at: Float, val key: String, val volume: Float, val rate: Float)
    private class Bench(seed: Long = 1) {
        var now = 0f; val shots = ArrayList<Shot>()
        val ear = JellyEar(Random(seed)) { k, v, r, _ -> assertTrue("$k $v", v in 0f..1f); assertTrue("$k $r", r in 0.5f..2f); assertTrue(k, "gm_$k" in JellySfx.KEYS); shots.add(Shot(now, k, v, r)) }
        fun say(type: Int, a: Int = 0, b: Int = 0, wait: Float = 0f) { now += wait; ear.hear(JEvent(type, a, b), now) }
    }
    private fun half(s: Shot): Int { val move = 12 * ln(s.rate.toDouble()) / ln(2.0); assertTrue(abs(move - move.roundToInt()) < 0.01); assertTrue("${s.key} $move", abs(move) < 5.1); return intArrayOf(0, 4, 9, 14, 19)[s.key.last() - '1'] + move.roundToInt() }

    @Test fun each_cascade_climbs_one_step_of_the_scale() {
        val b = Bench(); val first = ArrayList<Int>()
        for (c in 1..14) { b.say(JEvent.BURST, c, 0, 0.6f); first.add(half(b.shots.last { it.key.startsWith("note_") })) }
        for (c in 0..6) assertTrue(first[c + 1] > first[c]); assertTrue(first.all { it % 12 in setOf(0, 2, 4, 7, 9) }); assertTrue(first.zipWithNext().all { (x, y) -> x != y })
    }
    @Test fun a_wave_fades_instead_of_rattling() {
        val b = Bench(); repeat(30) { b.say(JEvent.BURST, 1, 0, 0.02f) }; val s = b.shots.filter { it.key.startsWith("burst_") }
        assertTrue(s.size <= 13); assertTrue(s.zipWithNext().all { (x, y) -> x.volume >= y.volume && x.key != y.key }); assertTrue(s.last().volume < 0.35f); assertTrue(b.shots.count { it.key.startsWith("note_") } <= 2)
        b.say(JEvent.BURST, 1, 0, 1f); assertTrue(b.shots.last { it.key.startsWith("burst_") }.volume > 0.85f)
    }
    @Test fun every_event_has_its_sound() {
        val want = mapOf(JEvent.GRAB to "grab_", JEvent.SWAP to "swap_", JEvent.REFUSE to "refuse_", JEvent.HONEY to "honey_", JEvent.BALLOON to "balloon_", JEvent.EGG to "egg", JEvent.GOAL_DONE to "goal", JEvent.PARTY to "party",
            JEvent.SHUFFLE to "shuffle", JEvent.POKE to "poke_", JEvent.NODE to "node", JEvent.LOCKED to "locked", JEvent.LAND to "land_", JEvent.GOAL_TICK to "tick_")
        for ((e, k) in want) { val b = Bench(); b.say(e, 1, 5, 1f); assertTrue(k, b.shots.any { it.key.startsWith(k) }) }
        for ((p, k) in listOf(JPower.ROW to "dash_", JPower.COL to "dash_", JPower.PUFF to "boom", JPower.STAR to "star")) { val b = Bench(); b.say(JEvent.BLAST, p); assertTrue(b.shots.single().key.startsWith(k)) }
        for ((left, k) in listOf(0 to "thaw_", 1 to "ice_")) { val b = Bench(); b.say(JEvent.ICE, left); assertTrue(b.shots.single().key.startsWith(k)) }
        for (c in 2..12) { val b = Bench(); b.say(JEvent.COMBO, c); assertEquals("bloom_${minOf(4, c - 1)}", b.shots.single().key) }
        for (e in listOf(JEvent.READY, JEvent.COUNT, JEvent.WON, JEvent.CRY)) { val b = Bench(); b.say(e, 1, 1); assertTrue(b.shots.isEmpty()) }
    }
    @Test fun a_goal_fills_up_the_scale() {
        val b = Bench(); for (k in 1..14) b.say(JEvent.GOAL_TICK, k, 15, 0.1f); val n = b.shots.filter { it.key.startsWith("note_") }.map { half(it) }; assertEquals(14, n.size); assertTrue(n.zipWithNext().all { (x, y) -> y >= x }); assertTrue(n.last() > n.first() + 8)
    }
    @Test fun landings_vary_and_stay_soft() {
        val b = Bench(); repeat(120) { b.say(JEvent.LAND, 0, 0, 0.03f) }; val s = b.shots; assertTrue(s.size <= 61); assertTrue(s.zipWithNext().all { (x, y) -> x.key != y.key }); assertEquals(5, s.map { it.key }.distinct().size); assertTrue(s.all { it.volume < 0.45f })
    }
    /** Tant que le propriétaire n'a pas accepté ces sons, l'appli ne les charge pas. */
    @Test fun nothing_is_loaded_until_accepted() { assertEquals(if (JELLY_SOUNDS_NEW) JellySfx.KEYS.size else 0, JellySfx.entries().size) }
}
