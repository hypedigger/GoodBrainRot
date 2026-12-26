package com.goodbrainrot.app.ui.forest

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/** Ce que tient un compagnon ne reste jamais devant son visage, quelle que soit la posture. */
class RigTest {
    /** Caméra droite devant la scène, à [d] ; l'œil à hauteur de poitrine. */
    private fun sight(d: Float) = Sight().also { s -> s.eye[0] = 0f; s.eye[1] = 0.9f; s.eye[2] = d; val f = 2.4f; s.vp[0] = f; s.vp[5] = f; s.vp[13] = -0.9f * f; s.vp[10] = -1f; s.vp[11] = -1f; s.vp[15] = d; s.top = 0.8f }

    @Test
    fun what_it_holds_leaves_the_face_clear() {
        for (big in booleanArrayOf(false, true)) for ((i, foam) in Foam.entries.withIndex()) {      // le yéti, le plus large, les essaie toutes
            val n = Beast(Buddy(if (big) Kind.YETI else Kind.entries[(i * 3 + 2) % 10], i, Hat.NONE, foam), 1, 0.5f)
            for (side in intArrayOf(-1, 1)) for (pose in 0..5) {
                val s = sight(5f); val r = Rig(side).also { it.sight = s }
                for (k in 0 until 90) {
                    r.rest(k / 60f); r.x = side * 0.78f; r.yaw = -side * 51f; r.hx = 0.30f + 0.08f * pose; r.hy = 0.55f + 0.09f * pose; r.ha = -40f + 25f * pose; r.solve(n, 1f / 60f)
                }
                // le milieu du visage, puis le point le plus proche de l'axe tenu, vus de l'œil
                val h = Bone.HEAD * 16; val y = (n.a.eye[1] + n.a.mouth[0]) / 2f; val z = n.a.eye[2]; val face = FloatArray(3) { r.bones[h + 4 + it] * y + r.bones[h + 8 + it] * z + r.bones[h + 12 + it] }
                val v = FloatArray(3) { face[it] - s.eye[it] }; val far = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); for (q in 0..2) v[q] /= far
                for (k in 0..8) { val u = n.weapon.from + (n.weapon.len - n.weapon.from) * k / 8f; val b = minOf(3, (u / n.weapon.len * 4f).toInt()) * 16
                    val p = FloatArray(3) { r.grip[b + 4 + it] * u + r.grip[b + 12 + it] - s.eye[it] }; val along = p[0] * v[0] + p[1] * v[1] + p[2] * v[2]; if (along > far) continue
                    var off = 0f; for (q in 0..2) { val e = p[q] - v[q] * along; off += e * e }
                    assertTrue("$foam ${n.look.kind} côté $side posture $pose : à ${sqrt(off)} du visage", sqrt(off) > n.a.girth * 0.75f) }
            }
        }
    }

    @Test
    fun a_scarf_stays_in_front_of_the_belly() {
        for (kind in Kind.entries) { val n = Beast(Buddy(kind, 3, Hat.NONE, Foam.entries[0]), 1, 0.5f); val out = floatArrayOf(0f, n.a.waist, 2f); val far = floatArrayOf(out[0], out[1], out[2])
            assertTrue("$kind : dehors, rien ne bouge", !n.drape(out, 0.045f) && out[2] == far[2])
            for (x in listOf(-0.12f, 0f, 0.12f)) for (k in 1..8) { val p = floatArrayOf(x, n.a.waist * (0.5f + 0.1f * k), 0.05f); if (n.drape(p, 0.045f)) assertTrue("$kind : encore dedans", !n.drape(floatArrayOf(p[0] * 1.001f, p[1], p[2] * 1.001f), 0.045f)) }
        }
    }
}
