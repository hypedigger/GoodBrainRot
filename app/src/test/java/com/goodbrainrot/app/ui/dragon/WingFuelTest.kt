package com.goodbrainrot.app.ui.dragon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** La réserve de feu : on ne souffle plus du début à la fin, mais on a toujours de quoi allumer ce qu'il faut. */
class WingFuelTest {
    private class Flight(val lit: Int, val supers: Int, val dry: Int, val burning: Float, val stars: Int, val score: Int)
    private var longest = 0
    /** Suit la ligne des perles, comme un enfant qui les veut toutes. */
    private fun chase(s: WingSim) { val o = s.orbs.firstOrNull { !it.side && !it.taken && it.got == 0f && it.drop <= 0f && it.t > s.r + 2f } ?: run { s.holding = false; return }; val ex = o.x - (s.ox + s.vx * 0.25f); if (kotlin.math.abs(ex) > 0.8f) s.drag((ex * 0.012f).coerceIn(-0.03f, 0.03f)); s.holding = s.oy + s.vy * 0.25f < o.y }
    private fun fly(level: Int, band: Int, seed: Int, easy: Boolean, press: (WingSim) -> Boolean): Flight {
        val l = WingSimTest.land(level); val s = WingSim(l.plan, l, band, false, seed, seed % 2, easy); var supers = 0; var dry = 0; var on = 0; var n = 0; var all = 0; var done = false; var best = 0
        while (!done && n++ < 30 * 400) { s.fireHeld = press(s); s.step(1 / 30f); best = maxOf(best, s.row); if (s.state == WingSim.State.FLY) { all++; if (s.fire > 0.4f) on++ }; assertTrue(s.fuel in 0f..1f)
            while (true) { val e = s.poll() ?: break; when (e.type) { WingEvent.SUPER -> supers++; WingEvent.EMPTY -> dry++; WingEvent.DONE -> done = true } } }
        assertTrue("arrivé", done); longest = maxOf(longest, best); return Flight(s.lightN, supers, dry, on / all.toFloat(), s.stars, s.score)
    }
    @Test fun holding_all_the_time_runs_dry() {
        for (level in intArrayOf(0, 1, 4)) for (band in 1..2) { val a = fly(level, band, 42, false) { true }; val b = fly(level, band, 42, true) { true }; println("pays $level âge $band : jauge ${a.burning} à sec ${a.dry} super ${a.supers} ; à volonté ${b.burning}"); assertTrue("${a.burning}", a.burning < 0.62f); assertTrue(a.dry >= 2); assertTrue("${b.burning}", b.burning > 0.95f); assertEquals(0, b.dry) }
    }
    /** Courir après les perles donne la super flamme une ou plusieurs fois par vol, sans en faire l'ordinaire. */
    @Test fun a_streak_of_pearls_earns_the_super_flame() {
        for (band in 1..2) { var all = 0; for (level in 0..7) { longest = 0; val a = fly(level, band, 42, false) { chase(it); it.aim != null }; all += a.supers; println("pays $level âge $band : série la plus longue $longest, super ${a.supers}, à sec ${a.dry}") }; assertTrue("âge $band : $all", all in 8..64) }
    }
    /** Qui ne souffle que lorsque le bouton s'allume ne manque presque jamais de feu. */
    @Test fun aiming_well_is_enough() {
        for (level in 0..7) for (band in 1..2) { val a = fly(level, band, 777, false) { it.aim != null }; val b = fly(level, band, 777, true) { it.aim != null }; println("pays $level âge $band : feux ${a.lit}/${b.lit} à sec ${a.dry} super ${a.supers} points ${a.score}/${b.score} étoiles ${a.stars}/${b.stars}"); assertTrue("pays $level $band ${a.lit} ${b.lit}", a.lit >= b.lit - 1); assertTrue("${a.score} ${b.score}", a.score > b.score * 0.85f) }
    }
}
