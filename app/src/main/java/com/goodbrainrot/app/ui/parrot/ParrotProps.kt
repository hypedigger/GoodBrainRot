package com.goodbrainrot.app.ui.parrot

import com.goodbrainrot.app.ui.mascot.Costume
import com.goodbrainrot.app.ui.mascot.Disguise
import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotExtra
import com.goodbrainrot.app.ui.mascot.MascotGeo
import com.goodbrainrot.app.ui.mascot.MascotGeo.Solid
import com.goodbrainrot.app.ui.mascot.MascotGeo.capsule
import com.goodbrainrot.app.ui.mascot.MascotGeo.ell
import com.goodbrainrot.app.ui.mascot.MascotGeo.len
import com.goodbrainrot.app.ui.mascot.MascotGeo.len2
import com.goodbrainrot.app.ui.mascot.MascotGeo.smax
import com.goodbrainrot.app.ui.mascot.MascotGeo.smin
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Les objets du petit studio et le costume de perroquet, sculptés par le calcul comme la mascotte elle-même.
 * Brillance d'une matière : au-delà de 2,6, du métal poli ; négative, une lampe allumée (voir MascotShaders).
 */
internal object ParrotProps {
    const val MIC = "pr_mic"; const val SPEAKER = "pr_speaker"
    private const val PHONES = "pr_phones"; private const val CREST = "pr_crest"; private const val WINGS = "pr_wings"; private const val TAIL = "pr_tail"

    init {
        MascotDraw.learn(PHONES) { Costume.HEADPHONES.cloth() }
        MascotDraw.learn(MIC) { MascotGeo.mesh(Mic, -0.66f, -0.02f, -0.50f, 0.66f, 2.16f, 0.50f, 0.021f) }
        MascotDraw.learn(SPEAKER) { MascotGeo.mesh(Speaker, -0.48f, -0.03f, -0.42f, 0.48f, 1.12f, 0.46f, 0.024f) }
        MascotDraw.learn(CREST) { MascotGeo.mesh(Crest, -0.62f, -0.16f, -0.46f, 0.62f, 1.86f, 1.42f, 0.0235f) }
        MascotDraw.learn(WINGS) { MascotGeo.mesh(Wings, -1.86f, -0.86f, -0.62f, 1.86f, 0.46f, 0.10f, 0.0245f) }
        MascotDraw.learn(TAIL) { MascotGeo.mesh(Tail, -0.10f, -0.98f, -1.36f, 1.98f, 0.30f, -0.62f, 0.0225f) }
    }

    /** Tous les maillages, dans l'ordre où l'on en a besoin. */
    val ALL = listOf(PHONES, CREST, WINGS, MIC, TAIL, SPEAKER)

    // ------------------------------------------------------------------ couleurs
    private fun pal(vararg c: Pair<Int, Float>): FloatArray {
        val o = FloatArray(32)
        for ((i, x) in c.withIndex()) { o[i * 4] = (x.first shr 16 and 255) / 255f; o[i * 4 + 1] = (x.first shr 8 and 255) / 255f; o[i * 4 + 2] = (x.first and 255) / 255f; o[i * 4 + 3] = x.second }
        return o
    }

    /** Casque : coques d'acier sombre, coussins noirs, et une pastille qui s'allume avec la voix (matière 2). */
    fun phones() = pal(0x7C7F96 to 3f, 0x26222F to 0.7f, 0x5BE0C0 to 0.8f)
    /** Micro : acier, creux noirs, bague lumineuse (matière 2), socle. */
    fun mic() = pal(0xD9D6E4 to 3f, 0x1B1622 to 0.5f, 0x5BE0C0 to 0.8f, 0x3A3548 to 1.5f)
    val SPEAKER_COLORS = pal(0x5A3F8C to 1.2f, 0x201A2E to 0.8f, 0xB9A6E8 to 1.4f, 0xC9C4DA to 3f)

    /** Plumes de perroquet, mates : rouge, jaune, bleu ; le bec d'ambre, un peu plus luisant. */
    private val FEATHERS = pal(0xE8433F to 0.10f, 0xFFC23C to 0.10f, 0x2F86D8 to 0.10f, 0xF2A02E to 0.8f, 0x36AE72 to 0.10f)

    /** Le costume : le casque ([phones], sa palette vivante), la huppe et le petit bec, les ailes, la queue. */
    fun suit(phones: FloatArray) = Disguise(arrayOf(MascotExtra(PHONES, phones), MascotExtra(CREST, FEATHERS), MascotExtra(WINGS, FEATHERS), MascotExtra(TAIL, FEATHERS)))

    // ------------------------------------------------------------------ les formes
    private fun box(x: Float, y: Float, z: Float, a: Float, b: Float, c: Float, r: Float): Float {
        val qx = abs(x) - a + r; val qy = abs(y) - b + r; val qz = abs(z) - c + r
        return len(max(qx, 0f), max(qy, 0f), max(qz, 0f)) + min(max(qx, max(qy, qz)), 0f) - r
    }
    /** Cylindre debout aux arêtes rondes. */
    private fun disc(x: Float, y: Float, z: Float, radius: Float, half: Float, r: Float): Float {
        val a = len2(x, z) - radius + r; val b = abs(y) - half + r
        return min(max(a, b), 0f) + len2(max(a, 0f), max(b, 0f)) - r
    }

    /** Le micro des vieux studios : une grosse tête à fentes, un étrier, un pied rond. */
    private object Mic : Solid {
        private const val C = 1.52f                                   // centre de la tête
        private fun head(x: Float, y: Float, z: Float): Float { val v = y - C; val q = max(abs(v) - 0.22f, 0f); return len(x, q, z * 1.10f) - 0.36f }
        /** Fentes couchées, creusées dans la grille ; la bande du milieu reste pleine. */
        private fun slot(x: Float, y: Float, z: Float): Float {
            val v = y - C; val w = ((v / 0.108f + 20.5f) % 1f - 0.5f) * 0.108f
            return max(max(abs(w) - 0.026f, abs(abs(v) - 0.27f) - 0.245f), 0.075f - abs(x))
        }
        private fun grille(x: Float, y: Float, z: Float): Float { val h = head(x, y, z); return smax(h, -max(slot(x, y, z), -(h + 0.055f)), 0.012f) }
        private fun spine(x: Float, y: Float, z: Float) = max(abs(head(x, y, z) - 0.004f) - 0.022f, abs(x) - 0.055f)
        private fun ring(x: Float, y: Float, z: Float): Float { val q = max(abs(y - C) - 0.022f, 0f); return len2(len2(x, z * 1.10f) - 0.365f, q) - 0.036f }
        private fun yoke(x: Float, y: Float, z: Float): Float {
            // un U : deux branches et un arc, puis le mât
            val v = y - C; val a = if (v > 0f) len2(max(abs(abs(x) - 0.49f), 0f), max(v - 0.10f, 0f)) else abs(len2(x, v) - 0.49f)
            val u = len2(a, max(abs(z) - 0.045f, 0f)) - 0.034f
            val pin = capsule(abs(x), v, z, 0.36f, 0.04f, 0f, 0.55f, 0.04f, 0f, 0.055f)
            return min(u, pin)
        }
        private fun stand(x: Float, y: Float, z: Float) = min(capsule(x, y, z, 0f, 0.10f, 0f, 0f, 1.02f, 0f, 0.046f), disc(x, y - 0.62f, z, 0.075f, 0.055f, 0.02f))
        private fun foot(x: Float, y: Float, z: Float) = smin(disc(x, y - 0.055f, z, 0.43f, 0.055f, 0.045f), disc(x, y - 0.13f, z, 0.17f, 0.05f, 0.04f), 0.09f)
        override fun d(x: Float, y: Float, z: Float) = min(min(min(grille(x, y, z), spine(x, y, z)), min(ring(x, y, z), yoke(x, y, z))), min(stand(x, y, z), foot(x, y, z)))
        override fun mat(x: Float, y: Float, z: Float): Int {
            val g = grille(x, y, z); val o = min(min(spine(x, y, z), yoke(x, y, z)), stand(x, y, z)); val r = ring(x, y, z); val f = foot(x, y, z)
            return if (r < min(g, min(o, f))) 2 else if (f < min(g, o)) 3 else if (g < o && head(x, y, z) < -0.022f) 1 else 0
        }
    }

    /** L'enceinte : un caisson rond, deux membranes. */
    private object Speaker : Solid {
        private fun shell(x: Float, y: Float, z: Float): Float {
            val b = box(x, y - 0.54f, z, 0.42f, 0.53f, 0.32f, 0.10f)
            return smax(b, -min(len(x, y - 0.38f, z - 0.42f) - 0.29f, len(x, y - 0.84f, z - 0.38f) - 0.15f), 0.02f)
        }
        private fun rims(x: Float, y: Float, z: Float) = min(len2(len2(x, y - 0.38f) - 0.29f, z - 0.32f) - 0.030f, len2(len2(x, y - 0.84f) - 0.145f, z - 0.32f) - 0.022f)
        private fun domes(x: Float, y: Float, z: Float) = min(ell(x, y - 0.38f, z - 0.17f, 0.12f, 0.12f, 0.09f), ell(x, y - 0.84f, z - 0.25f, 0.06f, 0.06f, 0.05f))
        override fun d(x: Float, y: Float, z: Float) = min(shell(x, y, z), min(rims(x, y, z), domes(x, y, z)))
        override fun mat(x: Float, y: Float, z: Float): Int {
            val s = shell(x, y, z); val r = rims(x, y, z); val o = domes(x, y, z)
            return if (r < min(s, o)) 3 else if (o < s) 2 else if (z < 0.31f && z > 0f && (len2(x, y - 0.38f) < 0.27f || len2(x, y - 0.84f) < 0.13f)) 1 else 0
        }
    }

    /** Une plume : du pied (a) à la pointe (b), large au milieu, plate dans l'épaisseur, un sillon le long de la tige. */
    private class Plume(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, private val wide: Float, val mat: Int, private val thick: Float = 0.052f) {
        private val o = floatArrayOf((ax + bx) / 2f, (ay + by) / 2f, (az + bz) / 2f); private val l = len(bx - ax, by - ay, bz - az)
        private val u = floatArrayOf((bx - ax) / l, (by - ay) / l, (bz - az) / l)
        /** Le plat de la plume regarde l'enfant. */
        private val v: FloatArray; private val n: FloatArray
        init { val k = len2(u[1], u[0]); v = floatArrayOf(u[1] / k, -u[0] / k, 0f); n = floatArrayOf(u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]) }
        fun d(x: Float, y: Float, z: Float): Float {
            val a = x - o[0]; val b = y - o[1]; val c = z - o[2]
            val s = a * u[0] + b * u[1] + c * u[2]; val w = a * v[0] + b * v[1] + c * v[2]; val h = a * n[0] + b * n[1] + c * n[2] + 0.9f * w * w
            return ell(s, w / (1f + 0.45f * s / l), h, l * 0.54f, wide, thick) * 0.85f + 0.007f * max(0f, 1f - abs(w) / 0.022f)
        }
    }
    private abstract class Plumes(private val p: List<Plume>, private val k: Float) : Solid {
        override fun d(x: Float, y: Float, z: Float): Float { var d = 9f; for (q in p) d = smin(d, q.d(x, y, z), k); return d }
        override fun mat(x: Float, y: Float, z: Float): Int { var d = 9f; var m = 0; for (q in p) { val e = q.d(x, y, z); if (e < d) { d = e; m = q.mat } }; return m }
    }

    /** La huppe, en éventail au sommet du crâne, et un petit bec crochu au-dessus de la bouche. */
    private object Crest : Solid {
        private val fan = object : Plumes(listOf(
            Plume(0f, 0.80f, 0.16f, 0f, 1.76f, 0.02f, 0.150f, 0), Plume(-0.05f, 0.80f, 0.20f, -0.30f, 1.58f, 0.14f, 0.130f, 1), Plume(0.05f, 0.80f, 0.20f, 0.30f, 1.58f, 0.14f, 0.130f, 2),
            Plume(-0.08f, 0.80f, 0.22f, -0.50f, 1.30f, 0.22f, 0.110f, 4), Plume(0.08f, 0.80f, 0.22f, 0.50f, 1.30f, 0.22f, 0.110f, 4)), 0.012f) {}
        private fun beak(x: Float, y: Float, z: Float): Float {
            val t = ((0.115f - y) / 0.19f).coerceIn(0f, 1f); val cz = 1.10f + 0.17f * t - 0.10f * t * t
            return smax(len(x, y - 0.115f + 0.19f * t, z - cz) - (0.105f - 0.075f * t * t), abs(x) - 0.10f, 0.04f)
        }
        override fun d(x: Float, y: Float, z: Float) = min(fan.d(x, y, z), beak(x, y, z))
        override fun mat(x: Float, y: Float, z: Float) = if (z > 0.75f) 3 else fan.mat(x, y, z)
    }
    /** Deux petites ailes ouvertes derrière les bras : trois rangs de plumes. */
    private object Wings : Solid {
        private val side = object : Plumes(listOf(
            Plume(0.92f, 0.10f, -0.34f, 1.74f, 0.16f, -0.46f, 0.150f, 2), Plume(0.92f, 0.04f, -0.36f, 1.72f, -0.16f, -0.48f, 0.150f, 2), Plume(0.90f, -0.02f, -0.38f, 1.58f, -0.46f, -0.50f, 0.145f, 2), Plume(0.88f, -0.08f, -0.40f, 1.36f, -0.70f, -0.50f, 0.135f, 2),
            Plume(0.90f, 0.12f, -0.27f, 1.50f, 0.10f, -0.36f, 0.140f, 1), Plume(0.90f, 0.04f, -0.28f, 1.46f, -0.18f, -0.38f, 0.140f, 1), Plume(0.88f, -0.04f, -0.30f, 1.32f, -0.42f, -0.40f, 0.130f, 1),
            Plume(0.86f, 0.14f, -0.20f, 1.30f, 0.12f, -0.28f, 0.140f, 0), Plume(0.86f, 0.02f, -0.21f, 1.24f, -0.16f, -0.30f, 0.135f, 0)), 0.010f) {}
        override fun d(x: Float, y: Float, z: Float) = side.d(abs(x), y, z)
        override fun mat(x: Float, y: Float, z: Float) = side.mat(abs(x), y, z)
    }
    /** Une longue queue qui dépasse d'un côté. */
    private object Tail : Plumes(listOf(
        Plume(0.10f, -0.36f, -0.84f, 1.88f, -0.62f, -1.10f, 0.125f, 0), Plume(0.10f, -0.42f, -0.88f, 1.70f, -0.86f, -1.16f, 0.120f, 2), Plume(0.10f, -0.30f, -0.80f, 1.66f, -0.38f, -1.04f, 0.115f, 1)), 0.012f)
}
