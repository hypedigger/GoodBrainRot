package com.goodbrainrot.app.ui.dragon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Chaque pays se vole en entier, à tout âge, sans jamais perdre ; les portes posent une vraie question. */
class WingSimTest {
    companion object { private val lands = HashMap<Int, Land>(); internal fun land(i: Int) = lands.getOrPut(i) { Land(WingPlans.of(i)) } }

    /** Vole jusqu'au bout ; [play] agit à chaque pas. Rend le temps passé. */
    private fun fly(s: WingSim, play: (WingSim) -> Unit): Float {
        val dt = 1 / 30f; var done = false; var n = 0
        while (!done && n++ < 30 * 260) { play(s); s.step(dt); while (true) { val e = s.poll() ?: break; if (e.type == WingEvent.DONE) done = true }; assertTrue("couloir", abs(s.ox) <= s.plan.half(s.t) + 3.01f || s.state != WingSim.State.FLY) }
        assertTrue("${s.plan.id} se termine", done); return n * dt
    }
    /** Un enfant attentif : il suit la ligne des perles, vise la bonne porte et crache du feu quand le bouton s'allume. */
    private fun good(s: WingSim) {
        if (s.state != WingSim.State.FLY) { if (s.state == WingSim.State.WAIT) s.tap(); return }
        val g = s.gates.firstOrNull { !it.passed && it.t - s.t < 60f }; val o = s.orbs.firstOrNull { it.got == 0f && it.t > s.t + 6f }
        val tx = g?.let { it.xs[it.ask.right] } ?: o?.x ?: 0f; val ty = o?.y ?: 0f; val ex = tx - (s.ox + s.vx * 0.25f); if (abs(ex) > 0.8f) s.drag((ex * 0.012f).coerceIn(-0.03f, 0.03f)); s.holding = s.oy + s.vy * 0.25f < ty; s.fireHeld = s.aim != null
    }

    @Test fun every_level_can_be_flown_with_three_stars() {
        for (i in 0 until WingBook.LEVELS) for (band in 0..2) {
            val s = WingSim(land(i).plan, land(i), band, false, 5 + i); val time = fly(s, ::good); val w = "${s.plan.id} $band : ${s.orbN}/${s.orbs.size} perles, ${s.lightN}/${s.lightAll} feux, ${s.rightN}/${s.gates.size} portes, ${s.bumps} chocs, $time s"; println(w)
            assertEquals(w, 3, s.stars); assertTrue(w, time in 85f..185f); assertEquals(w, s.gates.size, s.rightN); assertTrue(w, s.lightN >= s.lightAll - 1); assertTrue(w, s.bumps <= 3)
        }
    }
    @Test fun a_child_who_does_nothing_arrives_too() {
        for (i in 0 until WingBook.LEVELS) for (band in 0..2) { val s = WingSim(land(i).plan, land(i), band, false, 9); fly(s) { }; assertTrue(s.stars in 1..3); println("${s.plan.id} $band sans rien faire : ${s.stars} étoiles, ${s.bumps} chocs") }
    }
    @Test fun every_level_has_its_goods() {
        for (i in 0 until WingBook.LEVELS) { val c = land(i).course; val w = land(i).plan.id; assertTrue(w, c.orbs.size in 120..420); assertTrue(w, c.hoops.count { !it.hard } >= 6); assertTrue(w, c.hoops.count { it.hard } >= 2); assertTrue(w, c.gateAt.size in 2..4); assertTrue(w, c.targets.count { it.kind == Target.TORCH } >= 5) }
    }
    @Test fun the_doors_ask_a_fair_question() {
        for (band in 0..2) for (seed in 0 until 400) for (l in listOf(WingQuiz.LATIN, WingQuiz.CYRILLIC)) {
            val a = WingQuiz.ask(band, seed, l); val w = "$band $seed ${a.signs}"
            assertEquals(w, a.signs.size, a.signs.toSet().size); assertTrue(w, a.signs.size in 2..3); if (band == 0) { assertEquals(w, 2, a.signs.size); assertEquals(w, Ask.NUMBER, a.kind) }
            when (a.kind) { Ask.NUMBER -> { assertEquals(w, "${a.a}", a.signs[a.right]); assertTrue(w, a.a in 1..10) }; Ask.SUM -> assertEquals(w, "${a.a + a.b}", a.signs[a.right]); else -> assertEquals(w, "${l[a.a]}", a.signs[a.right]) }
            for (c in a.signs) for (ch in c) assertTrue(w, WingRunes.cell(ch) >= 0)
        }
    }
    @Test fun every_dragon_can_be_won() {
        assertEquals(0, WingBook.LOOKS[0]); assertTrue(WingBook.LOOKS.toList().zipWithNext().all { it.first < it.second }); assertTrue(WingBook.LOOKS.last() <= 3 * WingBook.LEVELS)
    }
}
