package com.goodbrainrot.app.ui.dragon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Le feu sur le rival : la suie, le duel de flammes, la queue en feu, chacun à son tour, sans jamais rien coûter ni gêner la grande créature. */
class WingBurnTest {
    private class Log { val kinds = ArrayList<Int>(); val at = ArrayList<Float>(); val long = ArrayList<Float>(); var coughs = 0; var gave = 0; var fizz = 0; var hoops = 0; var all = 0; var gifts = 0; var rain = 0; var late = false; var rmax = 0f }
    /** Un vol entier ; [play] conduit. */
    private fun fly(level: Int, band: Int, seed: Int, look: (WingSim, Float) -> Unit = { _, _ -> }, play: (WingSim) -> Unit): Pair<WingSim, Log> {
        val l = WingSimTest.land(level); val s = WingSim(l.plan, l, band, false, seed, seed % 2); val g = Log(); var n = 0; var done = false; var was = Burn.NONE; val b = s.burn!!; val orbs = s.orbs.size
        while (!done && n++ < 30 * 260) { play(s); s.step(1 / 30f); look(s, n / 30f)
            if (b.kind != was) { if (was != Burn.NONE) g.long += n / 30f - g.at.last(); if (b.kind != Burn.NONE) { g.kinds += b.kind; g.at += n / 30f }; was = b.kind }
            if (s.r > s.stopAt - 60f && b.kind != Burn.NONE) g.late = true
            while (true) { val e = s.poll() ?: break; when (e.type) { WingEvent.COUGH -> g.coughs++; WingEvent.GAVE -> g.gave++; WingEvent.FIZZ -> g.fizz++; WingEvent.HOOP -> g.hoops++; WingEvent.TRAIL -> g.all++; WingEvent.DONE -> done = true } } }
        g.rain = s.orbs.size - orbs; assertTrue("vol fini", done); return s to g
    }
    /** Un enfant ordinaire : il laisse faire la ligne, souffle dès qu'on lui montre quelque chose, et va vers les cerceaux en feu. */
    private fun kid(s: WingSim, hold: Boolean = true) { if (s.state == WingSim.State.WAIT) { s.tap(); return }; val b = s.burn!!; val f = b.goal; if (f != null) { val ex = f.x - (s.ox + s.vx * 0.25f); if (abs(ex) > 0.8f) s.drag((ex * 0.012f).coerceIn(-0.03f, 0.03f)); s.holding = s.oy + s.vy * 0.25f < f.y } else { s.holding = false; if (s.time % 2f < 0.04f) s.drag(0.002f) }; s.fireHeld = s.band > 0 && s.aim != null && (hold || b.kind != Burn.CLASH) }

    @Test fun the_three_pranks_come_in_turn_the_soot_first() {
        for (level in 0 until WingBook.LEVELS) for (band in 1..2) for (seed in intArrayOf(7, 1234)) { val (s, g) = fly(level, band, seed) { kid(it) }
            println("pays $level âge $band : ${g.kinds} à ${g.at.map { it.toInt() }}, durées ${g.long.map { "%.1f".format(it) }}, toux ${g.coughs}, cédé ${g.gave}, fumée ${g.fizz}, cerceaux ${g.hoops} (tous ${g.all}), perles ${g.rain}, doublé ${s.rival!!.passes}, ${s.score}/${s.par}, chocs ${s.bumps}")
            for ((i, k) in g.kinds.withIndex()) assertEquals(i % 3, k); assertTrue("pays $level : ${g.kinds}", g.kinds.size >= 3); assertTrue("première farce à ${g.at[0]} s", g.at[0] < 14f); assertTrue(g.coughs >= 2); assertTrue(g.gave >= 1); assertEquals(0, g.fizz); assertTrue("cerceaux ${g.hoops}", g.hoops >= 3); assertFalse(g.late); for (d in g.long) assertTrue("$d s", d in 1.5f..16.1f) }
    }
    @Test fun the_youngest_get_soot_and_trail_with_nothing_to_hold() {
        for (level in 0 until WingBook.LEVELS) for (hands in booleanArrayOf(true, false)) { val (s, g) = fly(level, 0, 7) { if (hands) kid(it) else if (it.state == WingSim.State.WAIT) it.tap() }; println("pays $level petits, ${if (hands) "au jeu" else "sans rien faire"} : ${g.kinds} à ${g.at.map { it.toInt() }}, cerceaux ${g.hoops}, ${s.score}/${s.par} ${s.stars}")
            assertFalse(Burn.CLASH in g.kinds); assertEquals(Burn.SOOT, g.kinds[0]); assertTrue("${g.kinds}", g.kinds.size >= 2 && g.kinds[1] == Burn.TRAIL); assertTrue("cerceaux ${g.hoops}", g.hoops >= 4); assertFalse(g.late); assertEquals(0, g.fizz) }
    }
    @Test fun letting_go_ends_in_a_puff_and_costs_nothing() {
        var score = 0; var seen = false; val (_, g) = fly(0, 1, 7, { s, _ -> assertTrue("score", s.score >= score); score = s.score; val b = s.burn!!; if (b.fizzles > 0 && !seen) { seen = true; assertEquals(Burn.NONE, b.kind); assertEquals(Rival.Mood.AHEAD, s.rival!!.mood); assertTrue("ni arrêté ni secoué", s.speed > 15f && s.shake < 0.2f) } }) { kid(it, hold = false) }
        println("sans tenir : ${g.kinds}, fumée ${g.fizz}, cédé ${g.gave}"); assertTrue(seen); assertEquals(0, g.gave); assertTrue(Burn.TRAIL in g.kinds)
    }
    @Test fun he_is_reached_without_aiming() {
        // l'enfant tient le feu et se colle à un bord : le souffle l'atteint quand même
        for (side in floatArrayOf(-1f, 1f)) for (band in 1..2) { val (_, g) = fly(0, band, 1234) { if (it.state == WingSim.State.WAIT) it.tap() else { it.drag(side * 0.05f); it.fireHeld = true } }; println("bord $side âge $band : ${g.kinds}"); assertTrue("${g.kinds}", g.kinds.size >= 2) }
        // et sans feu, rien ne lui arrive
        val (s, g) = fly(0, 2, 7) { if (it.state == WingSim.State.WAIT) it.tap() }; assertTrue(g.kinds.isEmpty() || s.prizeN > 0)
    }
    @Test fun nothing_is_left_when_the_great_creature_wakes() {
        for (level in 0 until WingBook.LEVELS) for (band in 0..2) { var checked = false; fly(level, band, 1234, { s, _ -> val b = s.burn!!; if (s.r > s.stopAt + 5f && s.state == WingSim.State.FLY) { checked = true; assertEquals(Burn.NONE, b.kind); assertFalse(b.open); assertTrue("suie ${b.soot}", b.soot < 0.05f); assertTrue(b.tail < 0.05f); assertTrue(b.flares.none { it.state == 0 }); assertTrue(b.gifts.none { it.state == 0 }); assertTrue(s.aim !== b.mark); assertTrue(s.orbs.none { it.drop > 0f }) } }) { kid(it) }; assertTrue(checked) }
    }
    @Test fun he_comes_back_clean_and_stays_out_of_the_child() {
        for (band in 0..2) { var was = 0f; var clean = 0; var near = 99f; fly(1, band, 7, { s, _ -> val q = s.rival!!; val b = s.burn!!; if (q.mood == Rival.Mood.COMING) assertTrue("propre au retour", b.soot < 0.05f); if (was > 0.5f && b.soot < 0.05f) clean++; if (b.soot > 0.5f || b.soot < 0.05f) was = b.soot; if (abs(q.gap) < 4f && q.mood != Rival.Mood.WAIT && q.mood != Rival.Mood.AWAY) near = minOf(near, kotlin.math.hypot(q.ox - s.ox, q.oy - s.oy)) }) { kid(it) }; println("âge $band : redevenu propre $clean fois, au plus près $near m"); assertTrue(clean >= 1); assertTrue("trop près $near", near > 5f) }
    }
    @Test fun behind_the_child_he_keeps_to_one_side_of_the_camera() {
        for (band in 0..2) { var all = 0; var mid = 0; for (seed in intArrayOf(7, 42, 1234, 5)) fly(0, band, seed, { s, _ -> val q = s.rival!!; if (q.mood != Rival.Mood.WAIT && q.mood != Rival.Mood.AWAY && q.gap in -22f..-5f) { all++; if (abs(q.ox - s.ox) < 5f) mid++ } }) { kid(it) }; println("âge $band : au milieu $mid images sur $all"); assertTrue(all > 0); assertTrue("$mid / $all", mid <= all / 12) }
    }
    @Test fun the_hoops_stand_in_free_air() {
        for (level in 0 until WingBook.LEVELS) for (band in 0..2) { var worst = 99f; var few = 9; var slow = 0L; var kind = Burn.NONE; fly(level, band, 7, { s, _ -> val b = s.burn!!; if (b.kind == Burn.TRAIL && kind != Burn.TRAIL) { few = minOf(few, b.flares.size); for (f in b.flares) { assertTrue("dans un obstacle", s.course.free(f.t, f.x, f.y)); val g = s.plan.py(f.t) + f.y - s.land.at(s.plan.px(f.t) + f.x, f.t); worst = minOf(worst, g - f.r); assertTrue(f.t < s.stopAt - 70f) } }; kind = b.kind }) { s -> val n = System.nanoTime(); kid(s); slow = maxOf(slow, System.nanoTime() - n) }; println("pays $level âge $band : $few cerceaux au moins, bas à $worst m du sol"); assertTrue("cerceaux $few", few >= 3); assertTrue("sol $worst", worst > 0f) }
    }
}
