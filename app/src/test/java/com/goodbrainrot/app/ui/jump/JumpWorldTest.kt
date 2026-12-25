package com.goodbrainrot.app.ui.jump

import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.Rewards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Saut vers les étoiles : tout nuage est accessible, la fusée arrive à bon port, et un petit ne perd jamais. */
class JumpWorldTest {
    private fun rules(b: AgeBand) = AgeRules.of(b).jump

    /** Joue en montrant toujours le bon nuage, [seconds] secondes au plus ; renvoie les événements. */
    private fun play(w: JumpWorld, seconds: Float, aim: (JumpWorld) -> Float = { it.next?.x ?: it.homeCloud.x }): List<JumpEvent> {
        val out = ArrayList<JumpEvent>(); w.start(); var t = 0f
        while (t < seconds && w.phase != JumpPhase.OVER) { w.step(1f / 60f, aim(w)); t += 1f / 60f; while (w.events.isNotEmpty()) out.add(w.events.removeFirst()) }
        return out
    }

    @Test fun every_cloud_can_be_reached_at_every_age() {
        for (b in AgeBand.entries) for (seed in 1L..25L) {
            val w = JumpWorld(rules(b), seed); val ev = play(w, 120f)
            assertTrue("$b $seed ${w.best}", w.best >= if (rules(b).goal > 0) rules(b).goal else 40)
            assertTrue("$b $seed", ev.count { it is JumpEvent.Caught } <= 1)
        }
    }

    /** Une fourche : deux chemins qui mènent aussi haut l'un que l'autre, et des étoiles à profusion sur l'un des deux. */
    @Test fun forks_offer_a_treasure_and_never_block() {
        for (seed in 1L..20L) {
            val w = JumpWorld(rules(AgeBand.AGE_5_6), seed); var forks = 0
            for ((step, twins) in w.clouds.groupBy { it.step }) if (twins.size > 1) { forks++; assertTrue("$step", abs(twins[0].x - twins[1].x) > twins[0].half + twins[1].half); assertTrue(w.stars.count { it.y > twins[0].y + 1.6f && it.y < twins[0].y + 2.3f } >= 3) }
            assertTrue(forks > 0)
            for (side in listOf(-1f, 1f)) { val g = JumpWorld(rules(AgeBand.AGE_5_6), seed); play(g, 60f) { q -> if (q.phase == JumpPhase.RIDE) Float.NaN else q.clouds.filter { it.step == (q.next?.step ?: 0) && it.solid }.minByOrNull { it.x * side }?.x ?: q.homeCloud.x }; assertTrue("$seed ${g.best}", g.best > 20) }
        }
        assertTrue(JumpWorld(rules(AgeBand.AGE_3_4), 5).clouds.groupBy { it.step }.all { it.value.size == 1 })
    }

    /** Cinq étoiles et la fusée part ; elle ne saute aucun nuage, dépose la grenouille en sécurité, et ne vole pas la lune. */
    @Test fun five_stars_light_the_rocket() {
        for (b in AgeBand.entries) { var blasts = 0
            for (seed in 1L..25L) { val w = JumpWorld(rules(b), seed); val ev = play(w, 60f); blasts += ev.count { it === JumpEvent.Blast }
                val steps = ev.mapNotNull { if (it is JumpEvent.Zoom) it.step else if (it is JumpEvent.Land && it.fresh) it.cloud.step else null }
                assertEquals("$b $seed", steps.sorted().distinct(), steps)
                val i = ev.indexOfFirst { it === JumpEvent.Blast }; if (i >= 0) { assertTrue(ev.take(i).count { it is JumpEvent.Star } >= JumpWorld.FUEL); val after = ev.drop(i).first { it is JumpEvent.Land || it is JumpEvent.Caught }; assertTrue("$b $seed", after is JumpEvent.Land && after.fresh) }
                if (w.phase == JumpPhase.OVER) assertTrue(ev.last { it is JumpEvent.Land }.let { (it as JumpEvent.Land).cloud.step == rules(b).goal }) }
            assertTrue("$b $blasts", blasts >= 25) }
    }

    @Test fun youngest_is_always_caught_and_ends_on_the_moon() {
        val w = JumpWorld(rules(AgeBand.AGE_3_4), 4)
        // vise à côté pendant longtemps : rattrapé à chaque fois, jamais de fin
        val ev = play(w, 60f) { 3f - 6f * ((it.clock.toInt() / 5) % 2) }
        assertTrue(ev.any { it is JumpEvent.Caught }); assertTrue(ev.none { it is JumpEvent.Over })
        val end = play(w, 120f).filterIsInstance<JumpEvent.Over>()
        assertEquals(1, end.size); assertTrue(end[0].moon); assertEquals(20, w.best)
        assertEquals(CloudKind.MOON, w.homeCloud.kind)
    }

    @Test fun older_children_get_a_short_round_and_keep_their_height() {
        val w = JumpWorld(rules(AgeBand.AGE_7_PLUS), 6)
        play(w, 12f); val high = w.best; assertTrue(high > 5)
        val ev = play(w, 90f) { g ->
            // vise le trou le plus large, pour tomber à coup sûr
            val under = g.clouds.filter { it.solid && it.y <= g.homeCloud.y && it.y > g.homeCloud.y - 4f }
            if (g.phase == JumpPhase.RIDE) Float.NaN else (-25..25).map { it / 10f }.maxByOrNull { x -> under.minOf { abs(x - it.x) - it.half } }!!
        }
        assertEquals(2, ev.count { it is JumpEvent.Caught })
        assertFalse(ev.filterIsInstance<JumpEvent.Over>().single().moon)
        assertTrue(w.best >= high)
    }

    /** Le défaut signalé : après la montgolfière, la grenouille repartait vers le vide et n'atterrissait jamais. */
    @Test fun the_balloon_always_puts_the_frog_back_on_its_cloud() {
        for (b in AgeBand.entries) for (seed in 1L..20L) for (lifted in listOf(true, false)) {
            val w = JumpWorld(rules(b), seed); play(w, 6f); var t = 0f; var side = 0f
            while (w.phase == JumpPhase.PLAY && t < 20f) { if (side == 0f) side = if (w.homeCloud.x > 0f) -4f else 4f; w.step(1f / 60f, side); t += 1f / 60f }
            if (w.phase != JumpPhase.RIDE) continue
            w.events.clear(); val home = w.homeCloud; t = 0f
            while (t < 8f) { w.step(1f / 60f, if (lifted) Float.NaN else side); t += 1f / 60f }
            assertTrue("$b $seed $lifted", w.events.any { it is JumpEvent.Land && it.cloud === home })
            assertTrue("$b $seed $lifted", w.events.none { it is JumpEvent.Caught })
        }
    }

    /** Un petit toucher suffit pour changer de nuage, et lever le doigt ne fait jamais tomber. */
    @Test fun a_tap_is_enough_and_letting_go_is_safe() {
        for (seed in 1L..20L) {
            val w = JumpWorld(rules(AgeBand.AGE_5_6), seed); w.start(); var t = 0f; var told = -1
            while (t < 60f) { val tap = w.best != told && w.since < 0.05f; if (tap) told = w.best; w.step(1f / 60f, if (tap) w.next!!.x else Float.NaN); t += 1f / 60f }
            assertTrue("$seed ${w.best}", w.best > 15); assertTrue(w.events.none { it is JumpEvent.Caught })
        }
    }

    @Test fun the_frog_never_darts_sideways() {
        val w = JumpWorld(rules(AgeBand.AGE_5_6), 2); w.start(); var last = 0f
        repeat(1800) { w.step(1f / 60f, if ((it / 40) % 2 == 0) 2f else -2f); assertTrue(abs(w.vx) <= JumpWorld.MAX_VX + 0.01f); assertTrue(abs(w.vx - last) < 1.1f); last = w.vx }
    }

    @Test fun doing_nothing_is_safe() {
        for (b in AgeBand.entries) { val w = JumpWorld(rules(b), 9); play(w, 60f) { Float.NaN }; assertEquals(JumpPhase.PLAY, w.phase); assertEquals(rules(b).saves, w.saves) }
    }

    @Test fun a_long_pause_never_jumps_ahead() {
        val w = JumpWorld(rules(AgeBand.AGE_5_6), 1); w.start(); w.step(30f, 0f)
        assertTrue(w.clock < 0.2f)
    }

    @Test fun pay_grows_with_height_and_stays_like_a_race() {
        assertEquals(0, Rewards.jump(0, 0))
        assertTrue((0..200).zipWithNext().all { (a, c) -> Rewards.jump(a, 0) <= Rewards.jump(c, 0) })
        assertTrue(Rewards.jump(20, 8) in 70..110); assertTrue(Rewards.jump(500, 500) <= 180)
    }
}
