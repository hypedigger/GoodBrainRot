package com.goodbrainrot.app.ui.museum

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * Le cadrage, sur les six formes d'écran : la tête, les oreilles, les ailes, le cou, tout ce qui dépasse, projetés comme à l'écran,
 * ne passent jamais sous la plaque, sous les boutons ni hors de l'image, que l'animal marche, réagisse ou qu'on le tourne.
 */
class MuseumFramingTest {
    private class Screen(val name: String, val w: Float, val h: Float, val tablet: Boolean = false, val small: Boolean = false) { val land = w > h
        /** Haut de la rangée du bas : portraits et boutons, et la barre du téléphone. */
        val low = h - (if (land) 6f else 12f + 24f) - (if (tablet) 84f else if (small) 56f else 64f) - if (land) 6f else (if (tablet) 84f else if (small) 52f else 60f) + 12f
        /** Bas de la plaque : sous la barre d'état, un nom sur deux lignes, ou une phrase de cinq lignes. */
        fun plaque(fact: Boolean) = 28f + 14f + if (fact) 5 * (if (tablet) 25f else 19f) else 2 * (if (tablet) 34f else 27f)
        /** Où commence la plaque : à côté du bouton retour, l'encoche en plus quand le téléphone est couché. */
        val at = 64f + if (land && !tablet) 28f else 0f
        fun room(fact: Boolean) = Room.of(w, h, land, at, plaque(fact), low, 1f)
    }
    private val screens = listOf(Screen("phone", 384f, 832f), Screen("small phone", 360f, 640f, small = true), Screen("phone lying", 832f, 384f), Screen("small phone lying", 640f, 360f, small = true), Screen("tablet lying", 1280f, 800f, true), Screen("tablet", 800f, 1280f, true))

    /** Déroule une scène et rend, image par image, la boîte de l'animal à l'écran (gauche, haut, droite, bas). */
    private fun film(k: Kind, s: Screen, seconds: Float, m: Model, turn: Float, act: Act?, look: (Float, Shot, FloatArray, FloatArray) -> Unit) {
        val l = Life(m, k.manner, 3); val shot = Shot(l, m); val asp = s.w / s.h; val t = tan(0.31f); val tall = if (asp < 1f) t * 1.12f else t * 0.92f; val wide = tall * asp
        val some = (0 until m.nv step 9).toList(); val q = FloatArray(3); val box = FloatArray(4); val head = FloatArray(2); var yaw = k.yaw * if (s.land) 1f else k.turn; val n = (seconds * 30).toInt(); var said = false
        for (i in 0 until n) { val now = i / 30f; if (now > 1.5f && !said) { said = true; if (act == null) l.stroll(k.manner.stride * 3) else l.play(act) }
            l.step(1 / 30f); yaw += turn / 30f; val a = l.yaw + yaw; shot.step(1 / 30f, s.room(now > 2f), a, k.tilt, 1f, wide, tall, if (l.grounded && k.place.ground != null) 0.06f * l.height + 0.03f else -1e9f)
            if (i % 6 != 0 || now < 0.6f) continue
            val cp = cos(k.tilt); val sp = sin(k.tilt); val sq = sin(a); val cq = cos(a)
            fun see(): Pair<Float, Float> { val x = q[0] - shot.eye[0]; val y = q[1] - shot.eye[1]; val z = q[2] - shot.eye[2]; val d = -(x * cp * sq + y * sp + z * cp * cq); assertTrue("${k.id} ${s.name} behind the eye", d > 0f); val u = (x * cq - z * sq) / (d * wide) - shot.offX; val v = (-x * sp * sq + y * cp - z * sp * cq) / (d * tall) - shot.offY; return (u + 1) / 2 to (1 - v) / 2 }
            box[0] = 9f; box[1] = 9f; box[2] = -9f; box[3] = -9f; for (v in some) { Outline.skin(m, l.rig, v, q, 0); val (x, y) = see(); box[0] = min(box[0], x); box[1] = min(box[1], y); box[2] = max(box[2], x); box[3] = max(box[3], y) }
            l.headAt.copyInto(q); val (hx, hy) = see(); head[0] = hx; head[1] = hy; look(now, shot, box, head) }
    }

    @Test fun nothingHidesTheAnimal() {
        for (k in Kind.ANIMALS) { val m = Model(File("src/main/assets/museum/${k.id}.mus").readBytes())
            for (s in screens) for ((turn, act) in listOf(0f to null, 0.9f to k.parts.first().act, -0.5f to Act.CALL)) film(k, s, 7f, m, turn, act) { now, _, b, head ->
                val plaque = s.plaque(now > 2f) / s.h; val side = (s.at + Room.plaque(s.w)) / s.w; val low = s.low / s.h; val name = "${k.id}, ${s.name}, $act, ${"%.1f".format(now)} s: ${b.joinToString { "%.3f".format(it) }}"
                // le bandeau a besoin d'un instant pour s'ouvrir, et l'image pour reculer
                val slack = if (now > 2f && now < 3f) 0.09f else 0f
                if (s.land) assertTrue("under the name: $name", b[0] >= side - slack) else assertTrue("under the name: $name", b[1] >= plaque - slack)
                assertTrue("off the top: $name", b[1] >= 0.02f); assertTrue("off the sides: $name", b[0] >= 0.01f && b[2] <= 0.99f); assertTrue("under the buttons: $name", b[3] <= low + slack / 2)
                assertTrue("head: $name", head[0] in 0.01f..0.99f && head[1] in 0.02f..low && (if (s.land) head[0] >= side - slack else head[1] >= plaque - slack)) } }
    }
    /** Et il est grand : il occupe presque toute la largeur ou presque toute la hauteur libres. */
    @Test fun everyoneFillsTheRoom() {
        for (k in Kind.ANIMALS) { val m = Model(File("src/main/assets/museum/${k.id}.mus").readBytes())
            for (s in screens) { var best = 0f; val r = s.room(false); film(k, s, 1.9f, m, 0f, null) { _, _, b, _ -> best = max(best, max((b[2] - b[0]) / (r.right - r.left), (b[3] - b[1]) / (r.bottom - r.top))) }; assertTrue("${k.id} small on ${s.name}: $best", best > 0.72f) } }
    }
    /** La photo des tailles : personne sous la phrase ni derrière les boutons, jusqu'aux roues côté spectateur, sur chaque écran. */
    @Test fun nothingHidesTheSizes() {
        val all = Kind.entries.map { Guest(it, Model(File("src/main/assets/museum/${it.id}.mus").readBytes()), null, null) }; val q = FloatArray(3)
        for (s in screens) for (k in listOf<Kind?>(null) + Kind.ANIMALS) {
            val cast = if (k == null) all else all.filter { it.kind == k || it.kind.people }; val r = Room.of(s.w, s.h, false, s.at, s.plaque(true), s.low, 1f); val asp = s.w / s.h; val t = tan(0.31f); val tall = (if (asp < 1f) t * 1.12f else t * 0.92f) * 0.24f; val wide = tall * asp
            val fw = r.right - r.left; val fh = r.bottom - r.top; Lineup.set(cast, wide * fw / (tall * fh)); val d = Lineup.far(wide * fw, tall * fh); val sn = sin(Lineup.tilt); val cs = cos(Lineup.tilt)
            for (g in cast) { g.life.stand(g.x, g.z, g.turn); g.life.step(1 / 60f)
                for (v in 0 until g.model.nv step 9) { Outline.skin(g.model, g.life.rig, v, q, 0); val y = q[1] - cs * Lineup.mid; val z = q[2] + sn * Lineup.mid; val n = d - (y * sn + z * cs)
                    val x = (q[0] / (n * wide) + r.left + r.right) / 2f; val h = (r.top + r.bottom - (y * cs - z * sn) / (n * tall)) / 2f; val name = "${g.kind.id} with ${k?.id}, ${s.name}: $x $h"
                    assertTrue("under the sentence: $name", h >= s.plaque(true) / s.h); assertTrue("under the buttons: $name", h <= s.low / s.h); assertTrue("off the sides: $name", x in 0f..1f) } } }
    }
}
