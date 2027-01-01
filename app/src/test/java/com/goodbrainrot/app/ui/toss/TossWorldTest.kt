package com.goodbrainrot.app.ui.toss

import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.Rewards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Le grand lancer : mieux on vise l'instant, plus la boule va loin ; un petit ne rate jamais ; rien ne dure trop. */
class TossWorldTest {
    private fun rules(b: AgeBand) = AgeRules.of(b).toss
    private fun drain(w: TossWorld, out: MutableList<TossEvent>) { while (w.events.isNotEmpty()) out.add(w.events.removeFirst()) }

    /** Un lancer, touché [late] secondes après le bon moment ; [puff] : souffle dès que possible. */
    private fun throwOnce(w: TossWorld, late: Float, puff: Boolean = false, out: MutableList<TossEvent> = ArrayList()): Int {
        w.start(); var t = 0f; val n = w.throws.size; var tapped = false
        while (w.throws.size == n && t < 40f) {
            if (!tapped && w.phase == TossPhase.WIND && w.t >= w.sweet + late) { w.tap(); tapped = true }
            if (puff && w.phase == TossPhase.FLY && w.t > 0.8f) w.tap()
            w.step(1f / 60f); t += 1f / 60f; drain(w, out)
        }
        assertTrue("too long", t < 40f); return w.throws.last()
    }

    @Test fun better_timing_goes_farther() {
        for (b in AgeBand.entries) { val r = rules(b)
            // piste sans obstacles : seul le geste compte
            fun at(e: Float) = TossWorld(r, 3).let { it.spots.clear(); throwOnce(it, e * r.window) }
            val perfect = at(0f); assertTrue("$b $perfect", perfect > at(0.5f) && at(0.5f) > at(0.9f)); assertTrue("$b", at(-0.5f) < perfect)
        }
    }

    @Test fun distances_suit_each_age() {
        for (seed in 1L..30L) {
            val small = throwOnce(TossWorld(rules(AgeBand.AGE_3_4), seed), 0f); assertTrue("$seed $small", small in 6..25)
            val big = throwOnce(TossWorld(rules(AgeBand.AGE_7_PLUS), seed), 0f); assertTrue("$seed $big", big in 30..260)
        }
    }

    @Test fun youngest_never_misses() {
        for (k in 1..20) { val w = TossWorld(rules(AgeBand.AGE_3_4), k.toLong()); val out = ArrayList<TossEvent>()
            throwOnce(w, -w.sweet * k / 21f, out = out); assertTrue(out.none { it === TossEvent.Whiff }); assertTrue(out.any { it is TossEvent.Hit && it.quality >= rules(AgeBand.AGE_3_4).floor }) }
    }

    @Test fun a_miss_costs_nothing_and_waiting_is_fine() {
        val w = TossWorld(rules(AgeBand.AGE_7_PLUS), 2); w.start(); while (w.phase != TossPhase.WIND) w.step(1f / 60f); repeat(30) { w.step(1f / 60f) }; w.tap(); val out = ArrayList<TossEvent>(); drain(w, out)
        assertTrue(out.any { it === TossEvent.Whiff }); repeat(60 * 30) { w.step(1f / 60f) }
        assertEquals(TossPhase.WIND, w.phase); assertTrue(w.throws.isEmpty())
    }

    @Test fun the_ball_meets_the_club_at_the_sweet_moment() {
        for (b in AgeBand.entries) { val w = TossWorld(rules(b)); assertEquals(TossWorld.HIT_Y, w.airY(w.sweet), 0.001f); assertTrue(w.airY(w.sweet - 0.1f) > TossWorld.HIT_Y); assertTrue(w.airY(w.sweet + 0.1f) < TossWorld.HIT_Y) }
    }

    @Test fun puffs_help_and_are_counted() {
        val r = rules(AgeBand.AGE_7_PLUS); fun go(p: Boolean, out: MutableList<TossEvent>) = TossWorld(r, 5).let { it.spots.clear(); throwOnce(it, 0f, p, out) }
        val a = ArrayList<TossEvent>(); val b = ArrayList<TossEvent>(); assertTrue(go(true, a) > go(false, b)); assertEquals(r.puffs, a.count { it === TossEvent.Puff }); assertEquals(0, b.count { it === TossEvent.Puff })
    }

    @Test fun posts_are_called_in_order_up_to_the_distance() {
        val w = TossWorld(rules(AgeBand.AGE_3_4), 8); val out = ArrayList<TossEvent>(); val n = throwOnce(w, 0f, out = out)
        assertEquals((1..n).toList(), out.filterIsInstance<TossEvent.Post>().map { it.number })
    }

    @Test fun a_restart_never_starts_the_old_game() {
        val r = rules(AgeBand.AGE_5_6); val old = TossWorld(r, 1); val new = TossWorld(r, 2); val desk = TossDesk()
        desk.load(old, false); assertTrue(desk.take() === old); assertTrue(!desk.go)
        desk.play(); assertTrue(desk.go)
        // l'ancienne partie joue encore quand l'écran en demande une autre
        desk.load(new, true); assertTrue("the old one must not get the start", !desk.go); assertTrue(desk.playing != desk.asked)
        assertTrue(desk.take() === new); assertTrue(desk.go); assertEquals(desk.asked, desk.playing); assertTrue(desk.take() == null)
    }

    @Test fun back_to_the_menu_waits_for_play_and_the_last_request_wins() {
        val r = rules(AgeBand.AGE_5_6); val desk = TossDesk(); val a = TossWorld(r, 1); val b = TossWorld(r, 2)
        desk.load(a, true); desk.load(b, false); assertTrue(desk.take() === b); assertTrue(!desk.go); desk.play(); assertTrue(desk.go)
        // le départ peut être donné avant que le fil de dessin ait pris la partie
        val c = TossWorld(r, 3); desk.load(c, false); desk.play(); assertTrue(!desk.go); assertTrue(desk.take() === c); assertTrue(desk.go)
    }

    /** Entre deux lancers, la boule attend que l'image soit revenue : toucher trop tôt ne compte pas, et tout l'élan reste à voir. */
    @Test fun the_ball_waits_for_the_picture_to_come_back() {
        val w = TossWorld(rules(AgeBand.AGE_7_PLUS), 6); throwOnce(w, 0f); while (w.phase == TossPhase.STOP) w.step(1f / 60f)
        assertEquals(TossPhase.BACK, w.phase); var t = 0f; var there = 0f
        while (w.phase == TossPhase.BACK) { w.tap(); w.step(1f / 60f); t += 1f / 60f; if (w.travel < 1f) there = t; assertEquals(TossWorld.BASE_Y, w.y, 0.001f) }
        assertEquals(TossPhase.WIND, w.phase); assertTrue("$t $there", t - there > 0.4f && t < 2.2f); assertTrue(w.sweet - w.t > 1f); assertTrue(w.whiff < 0f)
    }

    /** Des trampolines sur toutes les pistes, à tout âge, et qui servent. */
    @Test fun trampolines_are_everywhere() {
        for (b in AgeBand.entries) { var bounced = 0
            for (seed in 1L..40L) { val w = TossWorld(rules(b), seed); assertEquals(SpotKind.DRUM, w.spots.first().kind); assertTrue(w.spots.count { it.kind == SpotKind.DRUM } * 2 >= w.spots.size)
                val out = ArrayList<TossEvent>(); throwOnce(w, 0.1f * w.rules.window, out = out); if (out.any { it is TossEvent.Drum }) bounced++ }
            assertTrue("$b $bounced", bounced >= 28) }
    }

    @Test fun play_works_before_any_new_game_was_asked_for() { val desk = TossDesk(); assertTrue(!desk.go); assertTrue(desk.take() == null); desk.play(); assertTrue(desk.go) }

    @Test fun three_throws_then_the_end() {
        val w = TossWorld(rules(AgeBand.AGE_5_6), 4); val out = ArrayList<TossEvent>()
        for (e in listOf(0.2f, 0f, -0.1f)) { throwOnce(w, e * w.rules.window, out = out); repeat(if (w.throws.size < 3) 60 else 200) { w.step(1f / 60f) }; drain(w, out) }
        assertEquals(TossPhase.DONE, w.phase); assertEquals(3, w.throws.size); assertEquals(1, out.count { it === TossEvent.Done })
    }

    @Test fun the_track_repeats_without_a_step_and_is_flat_at_the_start() {
        assertEquals(TossWorld.ground(0f), TossWorld.ground(TossWorld.PERIOD_X), 0.001f); assertTrue(abs(TossWorld.ground(TossWorld.START_X)) < 0.15f)
        assertEquals(TossWorld.ground(7f), TossArt.height(7f, -0.5f), 0.001f)
    }

    @Test fun pay_is_like_a_race_and_a_right_answer_adds_a_little() { assertTrue(Rewards.toss(3, true) > Rewards.toss(3, false)); assertTrue(Rewards.toss(3, true) in 60..110); assertEquals(0, Rewards.toss(0, false)) }
    /** Sur la Lune on va plus loin, sans sortir de la partie décorée ; les autres lieux ne changent rien au jeu. */
    @Test fun the_moon_throws_farther_and_every_place_stays_on_its_track() {
        for (b in AgeBand.entries) for (p in TossPlace.entries) {
            val r = rules(b); var far = 0f; var sum = 0; var snow = 0
            for (seed in 1L..30L) { val w = TossWorld(r, seed, p); sum += throwOnce(w, 0f); far = maxOf(far, w.x); snow += throwOnce(TossWorld(r, seed), 0f) }
            println("$b $p moyenne ${sum / 30} loin $far"); assertTrue("$b $p $far", far < p.long)
            if (p == TossPlace.MOON) assertTrue("$b $sum $snow", sum > snow) else assertEquals("$b $p", snow, sum)
        }
    }
    @Test fun every_place_keeps_its_own_record() {
        val all = TossPlace.entries.flatMap { listOf(it.board(true), it.board(false)) }; assertEquals(all.size, all.toSet().size)
        assertEquals("toss", TossPlace.SNOW.board(false)); assertEquals(TossPlace.SNOW, TossPlace.of("nowhere")); for (p in TossPlace.entries) assertEquals(p, TossPlace.of(p.key))
    }
}
