package com.goodbrainrot.app.ui.toss

import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.random.Random

/** Les sons du yéti : le souffle avant le choc, des prises qui changent, des notes justes, peu de flux, et rien ne reste allumé. */
class TossSoundTest {
    private class Shot(val at: Float, val key: String, val volume: Float, val rate: Float, val loop: Boolean)
    private class Out(var ready: Boolean = true) : TossOut {
        var now = 0f; var next = 1; val shots = ArrayList<Shot>(); val open = HashMap<Int, String>(); var orders = 0
        override fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean): Int {
            assertTrue("$key $volume", volume in 0f..1f); assertTrue("$key $rate", rate in 0.5f..2f); assertTrue(key, "yt_$key" in FILES)
            if (!ready) return 0
            shots.add(Shot(now, key, volume, rate, loop)); if (loop) { assertFalse(key, key in open.values); open[next] = key }; return next++
        }
        override fun volume(id: Int, volume: Float) { orders++ }
        override fun rate(id: Int, rate: Float) { orders++; assertTrue(rate in 0.5f..2f) }
        override fun stop(id: Int) { open.remove(id) }
    }
    private class Game(band: AgeBand, seed: Long, val out: Out = Out()) {
        val rules = AgeRules.of(band).toss; val w = TossWorld(rules, seed); val ear = TossEar(out, Random(seed)); val air = TossAir(); var t = 0f; val told = ArrayList<Pair<Float, TossEvent>>()
        init { ear.start(0f); w.start() }
        fun run(seconds: Float, on: Boolean = true, tap: (TossWorld) -> Boolean = { it.phase == TossPhase.WIND && abs(it.t - it.sweet) < 0.02f }) {
            val end = t + seconds
            while (t < end && w.phase != TossPhase.DONE) { t += DT; out.now = t; if (tap(w)) w.tap(); w.step(DT)
                air.speed = kotlin.math.hypot(w.vx, w.vy); air.roll = w.rolling; air.radius = w.radius; air.pops = w.pops; air.down = w.down; air.missed = w.whiff >= 0f; air.phase = w.phase
                while (w.events.isNotEmpty()) { val e = w.events.removeFirst(); told.add(t to e); ear.hear(e, if (e is TossEvent.Post) e.number / rules.posts - 1 else 0, t) }; ear.frame(t, air, on) }
        }
    }

    /** Le plus fort du souffle est à 115 ms du début du fichier : lancé au départ du geste, il tombe sur le choc. */
    @Test fun the_club_is_heard_before_it_strikes() {
        for (b in AgeBand.entries) { val g = Game(b, 3); g.run(80f); val hits = g.told.filter { it.second is TossEvent.Hit }; assertEquals(g.rules.throws, hits.size)
            for ((at, _) in hits) { val s = g.out.shots.last { it.key.startsWith("swing_") && it.at <= at }; assertEquals(0.13f, at - s.at, 0.03f); assertTrue(g.out.shots.any { it.at == at && (it.key.startsWith("hit_") || it.key.startsWith("perfect_")) }) } }
    }
    @Test fun a_perfect_strike_makes_the_yeti_happy() {
        for ((q, k) in listOf(1f to "perfect_", 0.4f to "hit_")) { val o = Out(); val e = TossEar(o, Random(1)); e.hear(TossEvent.Hit(q), 0, 0f); assertTrue(o.shots.single().key.startsWith(k)); e.frame(0.1f, TossAir(), true); e.frame(0.3f, TossAir(), true); assertEquals(q > TossEar.PERFECT, o.shots.any { it.key.startsWith("joy_") }) }
    }
    @Test fun never_the_same_take_twice_in_a_row() {
        val o = Out(); val e = TossEar(o, Random(5)); repeat(200) { e.hear(TossEvent.Bounce(0f, 0f, 0.5f), 0, it.toFloat()) }
        val k = o.shots.map { it.key }; assertTrue(k.zipWithNext().all { (a, b) -> a != b }); assertEquals(5, k.distinct().size)
    }
    @Test fun a_harder_and_bigger_ball_is_louder_and_deeper() {
        fun hit(force: Float, radius: Float): Shot { val o = Out(); val e = TossEar(o, Random(3)); e.frame(0f, TossAir().also { it.radius = radius }, true); e.hear(TossEvent.Bounce(0f, 0f, force), 0, 1f); return o.shots.last() }
        assertTrue(hit(0.9f, 0.5f).volume > hit(0.2f, 0.5f).volume + 0.2f); assertTrue(hit(0.5f, TossWorld.R1).rate < hit(0.5f, TossWorld.R0).rate - 0.08f)
    }
    /** Chaque panneau dépassé est une note de la gamme de sol, plus haute que la précédente. */
    @Test fun posts_climb_the_scale() {
        val roots = intArrayOf(0, 7, 14, 21); val o = Out(); val e = TossEar(o, Random(1)); for (n in 0..40) e.hear(TossEvent.Post(n), n, n.toFloat())
        val notes = o.shots.map { val move = 12 * ln(it.rate.toDouble()) / ln(2.0); assertTrue(abs(move - move.roundToInt()) < 0.01); assertTrue("${it.key} $move", abs(move) < 4.1); roots[it.key.last() - '1'] + move.roundToInt() }
        assertTrue(notes.all { it % 12 in setOf(0, 2, 4, 7, 9) }); for (n in 0..8) assertTrue(notes[n + 1] > notes[n]); assertTrue(notes.zipWithNext().all { (a, b) -> a != b })
    }
    @Test fun nobody_taps_and_it_gets_quieter() {
        val g = Game(AgeBand.AGE_5_6, 2); g.run(25f) { false }; val s = g.out.shots.filter { it.key.startsWith("spring_") }; assertTrue(s.size > 6); assertTrue(s.last().volume < s.first().volume * 0.6f)
        assertTrue(g.out.shots.any { it.key.startsWith("plop_") }); assertTrue(g.out.shots.none { it.key.startsWith("swing_") })
    }
    @Test fun a_miss_swings_and_the_ball_falls_back() {
        val g = Game(AgeBand.AGE_7_PLUS, 2); g.run(4.5f) { it.phase == TossPhase.WIND && it.t in 0.3f..0.33f }
        for (k in listOf("swing_", "oops_", "plop_")) assertTrue(k, g.out.shots.any { it.key.startsWith(k) }); assertTrue(g.out.shots.none { it.key.startsWith("hit_") })
    }
    /** Trois lancers : moyen, le meilleur, puis un faible. */
    @Test fun every_moment_speaks_and_the_mixer_is_left_in_peace() {
        val keys = HashSet<String>()
        for (b in AgeBand.entries) for (seed in 1L..12L) { val g = Game(b, seed); g.run(120f) { (it.phase == TossPhase.WIND && abs(it.t - it.sweet + floatArrayOf(0.10f, 0f, 0.12f)[it.throws.size.coerceAtMost(2)]) < 0.02f) || (it.phase == TossPhase.FLY && it.vy < -4f) }
            keys.addAll(g.out.shots.map { it.key }); assertTrue("${g.out.orders}", g.out.orders < g.t * 25)
            val s = g.out.shots.filter { !it.loop }; for (x in s) assertTrue(s.count { it.at <= x.at && it.at + (if (it.key.startsWith("stop")) 2.4f else 1f) > x.at } + 4 <= 18) }
        for (k in listOf("start", "air", "rush", "roll", "glide", "drum_1", "drum_2", "drum_3", "drift_1", "puff_1", "post_1", "stop_1", "stop_2", "stop_3")) assertTrue(k, k in keys)
    }
    @Test fun pause_silences_everything_and_play_brings_it_back() {
        val g = Game(AgeBand.AGE_5_6, 3); g.run(6f); assertTrue(g.out.open.isNotEmpty()); g.run(0.1f, on = false); assertTrue(g.out.open.isEmpty())
        g.run(1f); assertTrue(g.out.open.isNotEmpty()); g.ear.hush(); assertTrue(g.out.open.isEmpty())
    }
    @Test fun sounds_not_loaded_yet_are_simply_missing() {
        val g = Game(AgeBand.AGE_5_6, 4, Out(ready = false)); g.run(5f); assertTrue(g.out.shots.isEmpty()); g.out.ready = true; g.run(2f); assertTrue(g.out.open.isNotEmpty())
    }
    /** Tant que le propriétaire n'a pas accepté ces sons, l'appli ne les charge pas. */
    @Test fun nothing_is_loaded_until_accepted() { assertEquals(if (YETI_SOUNDS_NEW) FILES.size else 0, TossSound.entries().size) }

    private companion object { const val DT = 1f / 60f; val FILES = TossSound.KEYS.keys }
}
