package com.goodbrainrot.app.ui.boat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

/**
 * Glissade dirigée de « Turbo Glisse » : rayons (croix dedans / neutre / dehors), côté qui ne s'inverse jamais, vitesse de
 * charge, puis de vrais tours de lagon sur la simulation complète.
 */
class BoatDriftTest {
    private val dt = 1f / 60f

    @Before fun defaults() { BoatTuning.apply(0); BoatTuning.scheme = BoatTuning.PAD; BoatTuning.autopilot = false }

    private fun radius(s: Float) = 1f / BoatDrift.curvature(s, BoatTuning.radius, BoatTuning.driftIn, BoatTuning.driftOut)

    @Test fun radiiAreClearlyDifferentInEveryPreset() {
        for (p in BoatTuning.PRESET_NAMES.indices) {
            BoatTuning.apply(p)
            val i = radius(1f); val m = radius(0f); val o = radius(-1f)
            println("${BoatTuning.PRESET_NAMES[p]}: in %.1f m, neutral %.1f m, out %.1f m".format(i, m, o))
            assertTrue(i < m * 0.62f); assertTrue(o > m * 3f); assertEquals(BoatTuning.radius, m, 0.01f)
        }
        BoatTuning.apply(0)
        assertTrue(radius(1f) in 13f..15f); assertTrue(radius(-1f) > 100f)
    }

    @Test fun sideNeverFlips() {
        var s = 0f
        // croix qui passe sans arrêt d'un côté à l'autre, puis tenue dehors : la courbure garde le signe du côté choisi
        for (k in 0 until 1200) {
            s = BoatDrift.ramp(s, if (k > 600) -1f else if ((k / 7) % 2 == 0) 1f else -1f, dt)
            assertTrue(s in -1f..1f)
            assertTrue(BoatDrift.curvature(s, 24f, 1.7f, 0.2f) > 0f)
            assertTrue(BoatDrift.curvature(s, 24f, 1.7f, 0f) > 0f)
        }
    }

    @Test fun steeringAnswersAtOnceAndSmoothly() {
        val first = BoatDrift.ramp(0f, 1f, dt)
        assertTrue("dès la première image", first > 0.05f)
        assertTrue("sans à-coup", first < 0.15f)
        var s = -1f; var t = 0f
        while (s < 1f) { s = BoatDrift.ramp(s, 1f, dt); t += dt }
        assertTrue("d'un bord à l'autre en ~0,35 s ($t)", t in 0.28f..0.40f)
    }

    @Test fun chargeIsFasterWhenSteeringIn() {
        val i = BoatDrift.chargeRate(1f, 0.55f); val m = BoatDrift.chargeRate(0f, 0.55f); val o = BoatDrift.chargeRate(-1f, 0.55f)
        println("charge: in %.2f, neutral %.2f, out %.2f levels/s".format(i, m, o))
        assertTrue(i > m && m > o && o > 0f)
    }

    /** Fait tourner la simulation en eau libre [t] secondes, croix tenue sur [side] ; rend le rayon mesuré sur la trajectoire. */
    private fun measured(side: Int): Float {
        val w = BoatWorld()
        repeat(200) { w.step(dt) }                   // départ lancé (ligne droite du début)
        w.input = 1; w.inputDrift = true
        w.step(dt)
        assertEquals(1, w.driftDir)
        w.input = side
        repeat(26) { w.step(dt) }                    // saut et mise en place
        val h0 = w.vHead; var len = 0f; var x = w.x; var z = w.z
        repeat(14) { w.step(dt); len += kotlin.math.hypot(w.x - x, w.z - z); x = w.x; z = w.z; assertEquals("côté verrouillé", 1, w.driftDir) }
        return len / abs(BoatWorld.wrap(w.vHead - h0))
    }

    @Test fun measuredOnTheWater() {
        val i = measured(1); val m = measured(0); val o = measured(-1)
        println("measured: in %.1f m, neutral %.1f m, out %.1f m".format(i, m, o))
        assertTrue(i < m * 0.75f); assertTrue(o > m * 2.5f)
    }

    /** Glisser tenu du début à la fin : la glissade ne s'arrête que sur un vrai choc ; rien ne la coupe, même croix tenue dedans. */
    @Test fun holdingTheDriftIsNeverCutByTheChannel() {
        val w = BoatWorld()
        repeat(200) { w.step(dt) }
        w.inputDrift = true; w.input = -1
        repeat(60 * 20) { w.step(dt); assertTrue("jamais à contresens", abs(BoatWorld.wrap(w.vHead - BoatTrack.heading(BoatTrack.nearest(w.x, w.z, -1)))) < 0.6f * PI) }
    }

    /** Un joueur habile tient UNE seule glissade à gauche dans la grande courbe, la passe en S puis l'angle droit (270 m). */
    @Test fun oneDriftThroughTheBigBendTheSAndTheCorner() {
        val w = BoatWorld()
        var t = 0f
        while (BoatTrack.nearest(w.x, w.z, -1) < BoatTrack.at(74f) && t < 20f) { w.step(dt); t += dt }
        w.inputDrift = true; w.input = -1; w.step(dt)
        var held = 0f; var i = 0; var worst = -99f
        while (i < BoatTrack.at(346f) && held < 30f) {
            i = BoatTrack.nearest(w.x, w.z, -1)
            // il vise l'axe 24 m devant, sauf avant le S : il se place à droite pour le traverser d'un trait
            val la = (i + 48) % BoatTrack.n; val m = la * BoatTrack.STEP
            val lat = if (m > 150f && m < 270f) 10f else 0f
            val gx = BoatTrack.px[la] - BoatTrack.tz[la] * lat - w.x; val gz = BoatTrack.pz[la] + BoatTrack.tx[la] * lat - w.z
            val err = BoatWorld.wrap(kotlin.math.atan2(gx, gz) - w.vHead)
            val want = 2f * kotlin.math.sin(err) / kotlin.math.hypot(gx, gz) * BoatTuning.radius
            w.input = if (want > 1.2f) -1 else if (want < 0.75f) 1 else 0
            w.step(dt); held += dt
            val l = BoatTrack.lateral(w.x, w.z, i); worst = maxOf(worst, abs(l) - BoatTrack.edge[if (l < 0) 0 else 1][i])
            assertEquals("la glissade tient (m ${i * BoatTrack.STEP}, écart $l)", -1, w.driftDir)
        }
        println("one drift: %.1f s, 3 levels: ${w.level}, closest to the shore %.1f m".format(held, worst))
        assertTrue(held > 9f); assertEquals(3, w.level)
    }

    @Test fun autopilotLaps() {
        BoatTuning.autopilot = true
        for (p in BoatTuning.PRESET_NAMES.indices) for (scheme in 0..2) {
            BoatTuning.apply(p); BoatTuning.scheme = scheme
            val w = BoatWorld()
            var t = 0f; var longest = 0f; var cur = 0f; var drift = 0f; var over = -99f
            while (w.lap < 3 && t < 240f) {
                w.step(dt); t += dt
                if (w.driftDir != 0) { cur += dt; drift += dt; longest = maxOf(longest, cur) } else cur = 0f
                val i = BoatTrack.nearest(w.x, w.z, -1); val lat = BoatTrack.lateral(w.x, w.z, i)
                over = maxOf(over, BoatTrack.groundAt(w.x, w.z))
            }
            println("${BoatTuning.PRESET_NAMES[p]} scheme $scheme: 3 laps in %.1f s, last %.1f s, stars %d, drifting %.0f %%, longest %.1f s, shallowest ground %.2f m".format(t, w.lastLap, w.lastStars, 100 * drift / t, longest, over))
            assertEquals("tours bouclés", 3, w.lap)
            assertTrue("jamais sur la terre", over < 0.1f)
        }
        BoatTuning.autopilot = false; defaults()
    }
}
