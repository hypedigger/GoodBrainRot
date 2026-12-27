package com.goodbrainrot.app.ui.boat

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.math.tan

/** Le podium au quai : un vrai quai sur chaque circuit, chacun à sa place, l'enfant toujours à l'image. */
class BoatPodiumTest {
    private val dt = 1f / 60f

    @Before fun defaults() { BoatTuning.apply(0); BoatTuning.scheme = BoatTuning.PAD; BoatTuning.autopilot = false }
    @After fun back() { BoatTuning.autopilot = false; BoatTrack.ensure(BoatCourses.LAGOON) }

    /** Où tombe un point dans l'image, -1..1 sur chaque axe (l'optique du rendu : 50° couché, 66° debout). */
    private fun seen(p: BoatPodium, x: Float, y: Float, z: Float, aspect: Float): Pair<Float, Float> {
        val c = p.cam; var fx = c[3] - c[0]; var fy = c[4] - c[1]; var fz = c[5] - c[2]; val l = sqrt(fx * fx + fy * fy + fz * fz); fx /= l; fy /= l; fz /= l
        val h = hypot(fx, fz); val rx = -fz / h; val rz = fx / h; val ux = -rz * fy; val uy = rz * fx - rx * fz; val uz = rx * fy
        val dx = x - c[0]; val dy = y - c[1]; val dz = z - c[2]; val d = dx * fx + dy * fy + dz * fz; val th = tan(Math.toRadians((if (aspect < 1f) 33.0 else 25.0) + p.fov / 2.0)).toFloat()
        assertTrue("devant la caméra", d > 3f)
        return (dx * rx + dz * rz) / (d * th * aspect) to (dx * ux + dy * uy + dz * uz) / (d * th)
    }

    @Test fun `chaque circuit a un quai pose sur l'eau, contre la rive, avec du recul`() {
        for (c in BoatCourses.ALL) {
            BoatTrack.ensure(c); val p = BoatPodium(); p.start(1, intArrayOf(1, 2, 3))
            for (lx in listOf(-6.6f, 0f, 6.6f)) for (lz in listOf(2.75f, 7f, 12f)) {
                val g = BoatTrack.groundAt(p.wx(lx, lz), p.wz(lx, lz)); assertTrue("${c.id} : de l'eau devant le quai ($lx, $lz) $g", g < 0f)
            }
            assertEquals(0f, p.lx(p.wx(3f, 4f), p.wz(3f, 4f)) - 3f, 0.01f); assertEquals(4f, p.lz(p.wx(3f, 4f), p.wz(3f, 4f)), 0.01f)
            assertTrue("${c.id} : les vagues passent sous le plancher", 0.68f * c.look.swell < BoatPodium.DECK)
        }
    }

    @Test fun `trois sur les marches, le quatrieme a flot, l'enfant toujours bien visible`() {
        for (c in BoatCourses.ALL) for (place in 1..4) for (aspect in listOf(2.17f, 1.6f, 1.33f, 0.75f, 0.56f, 0.45f)) {
            BoatTrack.ensure(c); val p = BoatPodium(); p.start(place, intArrayOf(2, 3, 1))
            assertEquals(0, p.order[place - 1]); assertEquals(4, p.order.toSet().size)
            assertArrayEquals(intArrayOf(2, 3, 1), p.order.filter { it != 0 }.toIntArray())
            var time = 40f; val who = "${c.id}, place $place, $aspect"
            while (p.t < BoatPodium.DUR + 3f) {
                p.step(dt, time, aspect); time += dt; val k = place - 1
                for (i in 0 until 4) assertTrue(who, (p.x[i] + p.y[i] + p.z[i] + p.yaw[i] + p.pitch[i] + p.roll[i]).isFinite())
                if (p.t > 1.5f) {
                    val (sx, sy) = seen(p, p.x[k], p.y[k] + 0.9f, p.z[k], aspect)
                    assertTrue("$who : à l'image à ${p.t} s ($sx, $sy)", abs(sx) < 0.86f && abs(sy) < 0.80f)
                }
                // au bouquet, les trois marches tiennent dans l'image, même debout sur un écran étroit
                if (abs(p.t - BoatPodium.CHEER) < 0.02f) for (i in 0 until 3) assertTrue("$who : la marche ${i + 1} à l'image", abs(seen(p, p.x[i], p.y[i], p.z[i], aspect).first) < 0.98f)
                if (p.t > BoatPodium.CHEER + 0.1f) for (i in 0 until 4) {
                    if (i < 3) assertTrue("$who : sur sa marche", p.y[i] >= p.plan.top[i] && p.y[i] < p.plan.top[i] + 1.4f && abs(p.lz(p.x[i], p.z[i]) - p.plan.stepZ[i]) < 1f)
                    else assertTrue("$who : à flot", p.y[i] < 1.7f && BoatTrack.groundAt(p.x[i], p.z[i]) < 0.1f)
                }
            }
            if (place < 4) { val (sx, _) = seen(p, p.x[place - 1], p.y[place - 1], p.z[place - 1], aspect); assertTrue("$who : au milieu", abs(sx) < 0.5f) }
        }
    }

    @Test fun `debout, le podium remplit l'image et aucun bateau n'est coupe`() {
        for (c in BoatCourses.ALL) for (place in 1..4) for (aspect in listOf(0.75f, 0.625f, 0.56f, 0.45f)) {
            BoatTrack.ensure(c); val p = BoatPodium(); p.start(place, intArrayOf(2, 3, 1)); while (p.t < 6f) p.step(dt, 40f + p.t, aspect)
            assertEquals(BoatPodium.TALL, p.plan); val who = "${c.id}, place $place, $aspect"
            // le quatrième aussi : étrave et poupe dans l'image
            for (e in listOf(-2f, 2f)) { val (sx, sy) = seen(p, p.x[3] + kotlin.math.sin(p.yaw[3]) * e, p.y[3], p.z[3] + kotlin.math.cos(p.yaw[3]) * e, aspect); assertTrue("$who : le quatrième entier ($sx, $sy)", abs(sx) < 1f && abs(sy) < 1f) }
            // les marches, sur presque toute la longueur d'un bateau
            for (k in 0 until 3) for (e in listOf(-1.75f, 1.75f)) assertTrue("$who : la marche ${k + 1} entière", abs(seen(p, p.wx(p.plan.stepX[k] + e, p.plan.stepZ[k]), p.y[k], p.wz(p.plan.stepX[k] + e, p.plan.stepZ[k]), aspect).first) < 1f)
            val quay = seen(p, p.wx(0f, p.plan.halfZ), 0f, p.wz(0f, p.plan.halfZ), aspect).second; val flag = seen(p, p.wx(0f, p.plan.poles[4]), p.plan.poles[5], p.wz(0f, p.plan.poles[4]), aspect).second
            assertTrue("$who : haut d'un tiers de l'image au moins ($quay..$flag)", flag - quay > 0.66f && flag < 0.98f); assertTrue("$who : pas la moitié d'eau ($quay)", quay < -0.15f)
        }
    }

    @Test fun `le vainqueur monte en dernier et tout est en place avant la fete`() {
        val p = BoatPodium(); assertTrue(p.landing(2) < p.landing(1) && p.landing(1) < p.landing(0)); assertTrue(p.landing(0) <= BoatPodium.CHEER); assertTrue(BoatPodium.DUR in 5.5f..6.5f)
    }

    @Test fun `le podium ne vient qu'apres l'arrivee, et rejouer remet tout le monde sur la grille`() {
        BoatTrack.ensure(BoatCourses.CANYON); BoatTuning.autopilot = true
        val race = BoatRace(3); val w = BoatWorld(race)
        w.podiumRequested = true; w.step(dt); assertFalse("pas avant l'arrivée", w.podium.on)
        var t = 0f; while (race.result == 0 && t < 260f) { w.step(dt); t += dt }
        assertTrue(race.result > 0); w.podiumRequested = true; val result = race.result; val time = race.me.finish
        t = 0f; while (t < 9f) { w.step(dt); t += dt; assertTrue(w.podium.on) }
        assertEquals("l'arrivée ne change plus", result, race.result); assertEquals(time, race.me.finish, 0f)
        assertEquals(result - 1, w.podium.child); assertEquals(w.podium.x[result - 1], w.x, 0.001f)
        w.resetRequested = true; w.step(dt); assertFalse(w.podium.on); assertEquals(0, race.result)
        assertTrue("sur la grille", abs(BoatTrack.lateral(w.x, w.z, BoatTrack.nearest(w.x, w.z, -1))) < BoatTrack.HALF_W); assertTrue(w.y < 1.2f)
    }
}
