package com.goodbrainrot.app.ui.boat

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2

/** L'île du volcan : les pierres s'annoncent, ne tombent jamais n'importe où, secouent sans punir ; la lave reste à terre. */
class BoatLavaTest {
    private val dt = 1f / 60f

    @Before fun defaults() { BoatTuning.apply(0); BoatTuning.scheme = BoatTuning.PAD; BoatTuning.autopilot = false; BoatTrack.ensure(BoatCourses.LAVA) }
    @After fun back() { BoatTuning.autopilot = false; BoatTrack.ensure(BoatCourses.LAGOON) }

    /** Une course entière ; [each] est appelé à chaque pas. auto : pilote automatique, sinon un petit qui vise juste devant lui. */
    private fun race(seed: Long, auto: Boolean, level: Int = BoatRace.FIRST_LEVEL, each: (BoatWorld, Float) -> Unit = { _, _ -> }): BoatWorld {
        val race = BoatRace(seed); race.level = level; val w = BoatWorld(race); BoatTuning.autopilot = auto; val rnd = java.util.Random(seed); var t = 0f; var again = 0f
        while (t < 260f && race.result == 0) {
            if (!auto) {
                again -= dt
                if (again <= 0f) {
                    again = 0.45f + 0.5f * rnd.nextFloat(); val la = (BoatTrack.nearest(w.x, w.z, -1) + 20) % BoatTrack.n
                    val err = BoatWorld.wrap(atan2(BoatTrack.px[la] - w.x, BoatTrack.pz[la] - w.z) - w.vHead)
                    w.input = if (abs(err) < 0.30f || rnd.nextInt(6) == 0) 0 else if (err > 0f) -1 else 1
                }
            }
            w.step(dt); t += dt; each(w, t)
        }
        BoatTuning.autopilot = false; assertTrue("la course finit", race.result in 1..4)
        return w
    }

    @Test fun rocksAreAnnouncedAndFallOnlyWhereTheyMay() {
        var fallen = 0; val was = FloatArray(BoatBombs.MAX) { -1f }
        race(3, true) { w, _ ->
            val v = w.bombs!!
            for (k in 0 until BoatBombs.MAX) {
                if (v.t[k] >= 0f && was[k] < 0f) {
                    val i = BoatTrack.nearest(v.x[k], v.z[k], -1); val m = i * BoatTrack.STEP
                    assertTrue("pas dans le tunnel ($m)", m !in BoatLava.T0 - 10f..BoatLava.T1 + 10f); assertTrue("pas au départ ($m)", m > 40f && m < BoatTrack.length - 25f)
                    assertTrue("dans l'eau", BoatTrack.groundAt(v.x[k], v.z[k]) < -0.3f)
                    // un large passage reste libre d'un côté
                    val lat = BoatTrack.lateral(v.x[k], v.z[k], i); assertTrue("on passe à côté", maxOf(BoatTrack.edge[1][i] - lat, BoatTrack.edge[0][i] + lat) > 9f)
                }
                if (was[k] >= 0f && v.t[k] < 0f && was[k] > 1f) { fallen++; assertTrue("annoncée assez tôt (${was[k]})", was[k] > BoatBombs.FLIGHT - 0.1f) }
                was[k] = v.t[k]
            }
        }
        println("rocks in one race: $fallen"); assertTrue("$fallen", fallen in 12..60)
    }

    @Test fun aRockShakesButDoesNotPunish() {
        var hits = 0; var races = 0; var last = -9f; var n = 0
        for (seed in 1L..8L) {
            last = -9f; n = 0
            race(seed, false) { w, t -> if (w.shaken > n) { n = w.shaken; hits++; assertTrue("jamais deux de suite (${t - last})", t - last > 1.4f); assertTrue("on avance encore (${w.speed})", w.speed > 3f); last = t } }
            races++
        }
        println("hits: $hits in $races races"); assertTrue("$hits", hits in 1..races * 5)
    }

    /** Un enfant de cinq ans : il voit l'ombre, met plus d'une seconde à réagir, puis s'écarte. Il doit presque toujours passer. */
    @Test fun aSlowChildHasTimeToSteerAway() {
        var hits = 0; var faced = 0; var shortest = 99f; val slow = 1.3f
        for (seed in 1L..10L) {
            val race = BoatRace(seed); val w = BoatWorld(race); val v = w.bombs!!; val rnd = java.util.Random(seed); var t = 0f; var again = 0f; val was = FloatArray(BoatBombs.MAX) { -1f }
            while (t < 260f && race.result == 0) {
                again -= dt
                if (again <= 0f) {
                    again = 0.25f + 0.25f * rnd.nextFloat(); val i = BoatTrack.nearest(w.x, w.z, -1); val la = (i + 24) % BoatTrack.n; var side = 0f
                    for (k in 0 until BoatBombs.MAX) if (v.t[k] > slow) {
                        val j = BoatTrack.nearest(v.x[k], v.z[k], -1); val ahead = ((j - i + BoatTrack.n) % BoatTrack.n) * BoatTrack.STEP
                        if (ahead < 45f) { val lat = BoatTrack.lateral(v.x[k], v.z[k], j); side = if (lat > 0f) lat - 6.5f else lat + 6.5f }
                    }
                    val err = BoatWorld.wrap(atan2(BoatTrack.px[la] - BoatTrack.tz[la] * side - w.x, BoatTrack.pz[la] + BoatTrack.tx[la] * side - w.z) - w.vHead)
                    w.input = if (abs(err) < 0.12f) 0 else if (err > 0f) -1 else 1
                }
                w.step(dt); t += dt
                for (k in 0 until BoatBombs.MAX) { if (was[k] < 0f && v.t[k] >= 0f) faced++; if (was[k] > 1f && v.t[k] < 0f) shortest = minOf(shortest, was[k]); was[k] = v.t[k] }
            }
            hits += w.shaken
        }
        println("slow child: $hits hits for $faced rocks, shortest warning $shortest s"); assertTrue("$hits / $faced", hits <= faced / 40)
    }

    /** Touché : un petit saut, un peu d'élan perdu ; comparé à la même course sans la pierre, l'élan revient vite. */
    @Test fun aHitIsOnlyAShortDelay() {
        BoatTuning.autopilot = true
        for (seed in 2L..7L) {
            val a = BoatWorld(BoatRace(seed)); val b = BoatWorld(BoatRace(seed)); var t = 0f
            while ((a.race!!.time < 9f + 2f * seed || a.boost > 0.02f || a.driftDir != 0 || a.race.me.calm > 0f || a.race.me.shield > 0f) && t < 70f) { a.step(dt); b.step(dt); t += dt }
            val n = a.shaken; a.bombs!!.clear(); b.bombs!!.clear()
            a.bombs!!.x[0] = a.x + kotlin.math.sin(a.vHead) * 0.4f; a.bombs!!.z[0] = a.z + kotlin.math.cos(a.vHead) * 0.4f; a.bombs!!.t[0] = BoatBombs.FLIGHT - 0.005f
            a.step(dt); b.step(dt); assertEquals(n + 1, a.shaken); val low = a.speed / b.speed; var back = 0f; var lost = 0f
            while (a.speed < b.speed * 0.92f && back < 6f) { a.step(dt); b.step(dt); back += dt; lost += (b.speed - a.speed) * dt }
            println("hit: x$low at ${b.speed} m/s, back in $back s, $lost m lost"); assertTrue("$low", low > 0.6f); assertTrue("$back", back < 2.2f)
        }
    }

    @Test fun aBeginnerStillWinsHere() {
        var level = BoatRace.FIRST_LEVEL; val places = ArrayList<Int>()
        for (k in 1..12) { val r = race(40L + k, false, level).race!!; places.add(r.result); level = BoatRace.nextLevel(level, r.result, r.gap) }
        println("beginner on the volcano: $places"); assertTrue("$places", places.count { it == 1 } >= 3)
    }

    @Test fun lavaNeverReachesTheChannel() {
        for (i in 0 until BoatTrack.n step 3) for (lat in -9..9 step 3) assertTrue("eau libre", BoatTrack.groundAt(BoatTrack.px[i] - BoatTrack.tz[i] * lat, BoatTrack.pz[i] + BoatTrack.tx[i] * lat) < -0.3f)
        assertTrue("des coulées", (0 until BoatTrack.n).count { BoatTrack.kind[0][it] == BoatTrack.LAVA || BoatTrack.kind[1][it] == BoatTrack.LAVA } > BoatTrack.n / 5)
        assertEquals(4, BoatCourses.ALL.size)
    }

    @Test fun nothingFallsAfterTheFinishNorOnOtherCircuits() {
        val w = race(5, true); for (i in 0 until 600) w.step(dt)
        assertTrue(w.bombs!!.t.all { it < 0f })
        BoatTrack.ensure(BoatCourses.LAGOON); assertEquals(null, BoatWorld(BoatRace(1)).bombs)
    }

    @Test fun `en facile, il faut jouer un peu pour gagner, comme sur les autres circuits`() {
        BoatTrack.ensure(BoatCourses.LAVA); var won = 0
        for (seed in 1L..6L) { BoatTuning.autopilot = false; val r = BoatRace(seed); r.level = BoatRace.PACE_START[0]; val w = BoatWorld(r); w.resetRequested = true; var t = 0f; while (r.result == 0 && t < 260f) { w.step(1f / 60f); t += 1f / 60f }; if (r.result == 1) won++ }
        assertTrue("personne ne touche l'écran : $won victoires sur 6", won <= 2)
    }
}
