package com.goodbrainrot.app.ui.dragon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Chaque pays se vole en entier, à tout âge, sans jamais perdre, et jamais deux fois pareil. */
class WingSimTest {
    companion object { private val lands = HashMap<Int, Land>(); internal fun land(i: Int) = lands.getOrPut(i) { Land(WingPlans.of(i)) } }

    /** Vole jusqu'au bout ; [play] agit à chaque pas. Rend le temps passé. */
    private fun fly(s: WingSim, play: (WingSim) -> Unit): Float {
        val dt = 1 / 30f; var done = false; var n = 0
        while (!done && n++ < 30 * 260) { play(s); s.step(dt); while (true) { val e = s.poll() ?: break; if (e.type == WingEvent.DONE) done = true }; assertTrue("couloir", abs(s.ox) <= s.half(s.r) + 3.01f || s.state != WingSim.State.FLY) }
        assertTrue("${s.plan.id} se termine", done); return n * dt
    }
    /** Un enfant attentif : il suit la ligne des perles et crache du feu quand le bouton s'allume. */
    private fun good(s: WingSim) {
        if (s.state != WingSim.State.FLY) { if (s.state == WingSim.State.WAIT) s.tap(); return }
        val o = s.orbs.firstOrNull { it.got == 0f && !it.side && it.t > s.r + 6f }
        val tx = o?.x ?: 0f; val ty = o?.y ?: 0f; val ex = tx - (s.ox + s.vx * 0.25f); if (abs(ex) > 0.8f) s.drag((ex * 0.012f).coerceIn(-0.03f, 0.03f)); s.holding = s.oy + s.vy * 0.25f < ty; s.fireHeld = s.aim != null
    }

    @Test fun every_level_can_be_flown_with_three_stars() {
        for (i in 0 until WingBook.LEVELS) for (band in 0..2) {
            val s = WingSim(land(i).plan, land(i), band, false, 5 + i); val time = fly(s, ::good); val w = "${s.plan.id} $band : ${s.orbN}/${s.orbs.size} perles, ${s.lightN}/${s.lightAll} feux, ${s.kiteN}/${s.kiteAll} cerfs-volants, ${s.score}/${s.par} points, ${s.bumps} chocs, $time s"; println(w)
            assertEquals(w, 3, s.stars); assertTrue(w, time in 85f..185f); assertTrue(w, s.kiteN >= s.kiteAll * 0.7f); assertTrue(w, s.lightN >= s.lightAll - 1); assertTrue(w, s.bumps <= 3)
        }
    }
    @Test fun a_child_who_does_nothing_arrives_too() {
        for (i in 0 until WingBook.LEVELS) for (band in 0..2) { val s = WingSim(land(i).plan, land(i), band, false, 9); fly(s) { }; assertTrue("${s.plan.id} $band ${s.score}/${s.par}", s.stars in 1..2); println("${s.plan.id} $band sans rien faire : ${s.stars} étoiles ${s.score}/${s.par}, ${s.bumps} chocs") }
    }
    /** À 3 ans, le doigt reste souvent posé tout le vol : on ne passe pas au-dessus de tout. */
    @Test fun a_small_finger_that_never_lets_go_still_gathers() {
        for (i in 0 until WingBook.LEVELS) { val s = WingSim(land(i).plan, land(i), 0, false, 9); fly(s) { it.holding = true }; val w = "${s.plan.id} doigt posé : ${s.orbN}/${s.orbs.size} perles, ${s.ringN} anneaux, ${s.score}/${s.par}, ${s.bumps} chocs"; println(w); assertTrue(w, s.orbN >= s.orbs.size * 0.4f); assertTrue(w, s.ringN >= 3) }
    }
    @Test fun every_level_has_its_goods() {
        for (i in 0 until WingBook.LEVELS) for (seed in listOf(3, 777, 54321, 99999)) { val c = land(i).course.vary(seed); val w = "${land(i).plan.id} $seed: ${c.orbs.size} ${c.hoops.count { !it.hard }} ${c.hoops.count { it.hard }} ${c.kites.size}"; assertTrue(w, c.orbs.size in 120..460); assertTrue(w, c.hoops.count { !it.hard } >= 6); assertTrue(w, c.hoops.count { it.hard } >= 2); assertTrue(w, c.kites.size in 8..24); assertTrue(w, c.targets.count { it.kind == Target.TORCH } >= 5) }
    }
    @Test fun no_two_flights_are_alike() {
        for (i in 0 until WingBook.LEVELS) { val a = land(i).course.vary(12); val b = land(i).course.vary(4321); assertTrue(a.orbs.map { it.x } != b.orbs.map { it.x }); assertTrue(a.kites.map { it.way!!.t0 } != b.kites.map { it.way!!.t0 }); assertEquals(a.orbs.map { it.x }, land(i).course.vary(12).orbs.map { it.x }) }
    }
    @Test fun kites_move_burn_and_chain() {
        for (band in 0..2) { val s = WingSim(land(0).plan, land(0), band, false, 21); val k = s.targets.filter { it.way != null }; val x0 = k.map { it.x }; val run = ArrayList<Int>(); var n = 0
            while (s.state == WingSim.State.FLY && n++ < 30 * 200) { good(s); val c = s.chain; s.step(1 / 30f); if (s.chain > c) run += s.chain }; assertTrue(k.zip(x0).any { abs(it.first.x - it.second) > 2f }); assertTrue("band $band chains $run", run.max() >= 3) }
    }
    @Test fun kites_never_touch_the_ground() {
        for (i in 0 until WingBook.LEVELS) { val s = WingSim(land(i).plan, land(i), 1, false, 8); while (s.state == WingSim.State.FLY) { s.step(1 / 20f); for (q in s.targets) if (q.way != null && !q.done && abs(q.t - s.t) < 100f) assertTrue("${s.plan.id} ${q.t}", q.y > land(i).at(q.x, q.t) + 5f) } }
    }
    @Test fun every_dragon_can_be_won() {
        assertEquals(0, WingBook.LOOKS[0]); assertTrue(WingBook.LOOKS.toList().zipWithNext().all { it.first < it.second }); assertTrue(WingBook.LOOKS.last() <= 3 * WingBook.LEVELS)
    }
}
