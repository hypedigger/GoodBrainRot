package com.goodbrainrot.app.ui.mirror

import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotGeo
import com.goodbrainrot.app.ui.mascot.MascotGeo.Solid
import com.goodbrainrot.app.ui.mascot.MascotGeo.ell
import com.goodbrainrot.app.ui.mascot.MascotGeo.len
import com.goodbrainrot.app.ui.mascot.MascotGeo.len2
import com.goodbrainrot.app.ui.mascot.MascotGeo.smax
import com.goodbrainrot.app.ui.mascot.MascotGeo.smin
import com.goodbrainrot.app.ui.mirror.BeastForms.horn
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Les quatre dinosaures : 0 peau, 1 ventre, 2 cornes et griffes, 3 crête, 4 dessins sombres. */
internal object BeastDinos {
    /** Jusqu'où monte le cou du long-cou, et d'où il part. */
    const val LONG = 0.56f; const val LONG_FROM = 0.95f

    fun learn() {
        fun l(n: String, s: Solid, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, h: Float) = MascotDraw.learn(n) { MascotGeo.mesh(s, x0, y0, z0, x1, y1, z1, h) }
        l("mi_trex_head", RexHead, -0.70f, -0.70f, -0.68f, 0.70f, 0.84f, 1.00f, 0.0205f); l("mi_trex_body", REX_BODY, -0.66f, -0.02f, -0.60f, 0.66f, 1.40f, 0.66f, 0.0230f)
        l("mi_tri_head", TriHead, -0.64f, -0.68f, -0.64f, 0.64f, 1.06f, 1.02f, 0.0205f); l("mi_tri_frill", Frill, -1.20f, -0.80f, -0.52f, 1.20f, 1.22f, 0.20f, 0.0235f); l("mi_tri_body", TRI_BODY, -0.70f, -0.02f, -0.62f, 0.70f, 1.40f, 0.66f, 0.0235f)
        l("mi_stego_head", StegoHead, -0.66f, -0.62f, -0.62f, 0.66f, 0.60f, 0.94f, 0.0195f); l("mi_stego_plates", Plates, -1.24f, -0.72f, -0.66f, 1.24f, 1.36f, 0.06f, 0.0220f); l("mi_stego_body", STEGO_BODY, -0.68f, -0.02f, -0.62f, 0.68f, 1.40f, 0.66f, 0.0230f); l("mi_stego_tail", DinoTail(true), -0.32f, -0.34f, -0.34f, 1.42f, 1.00f, 0.34f, 0.0225f)
        l("mi_long_head", LongHead, -0.60f, -0.54f, -0.56f, 0.60f, 0.62f, 0.80f, 0.0185f); l("mi_long_body", LongBody, -0.74f, -0.02f, -0.64f, 0.74f, 2.04f, 0.68f, 0.0250f)
        l("mi_dino_tail", DinoTail(false), -0.32f, -0.34f, -0.34f, 1.42f, 1.00f, 0.34f, 0.0225f)
    }

    /** Des rayures qui descendent du dos. */
    private fun stripes(x: Float, y: Float, z: Float, top: Float) = z < 0.30f && y > top + 0.16f * sin(z * 17f + x * 3f) && sin(z * 17f + x * 3f) < 0.15f

    // ------------------------------------------------------------------ le T-Rex
    private object RexHead : Solid {
        private fun skin(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = ell(x, y - 0.12f, z + 0.03f, 0.575f, 0.49f, 0.54f)
            d = smin(d, ell(ax - 0.30f, y + 0.16f, z - 0.10f, 0.28f, 0.27f, 0.34f), 0.13f)
            d = smin(d, ell(ax - 0.12f, y + 0.055f, z - 0.42f, 0.315f, 0.235f, 0.42f), 0.12f)                 // le museau, large et carré
            d = smin(d, ell(x, y + 0.36f, z - 0.32f, 0.375f, 0.200f, 0.42f), 0.055f)                          // la mâchoire
            d = smin(d, ell(ax - 0.300f, y - 0.395f, z - 0.300f, 0.185f, 0.080f, 0.190f), 0.055f)             // les arcades
            d = smin(d, ell(ax - 0.125f, y - 0.095f, z - 0.690f, 0.085f, 0.065f, 0.085f), 0.045f)
            return smax(d, -hole(ax, y, z), 0.015f)
        }
        private fun hole(ax: Float, y: Float, z: Float) = ell(ax - 0.130f, y - 0.100f, z - 0.785f, 0.030f, 0.022f, 0.05f)
        /** Une crête de petites pointes, du front à la nuque. */
        private fun crest(x: Float, y: Float, z: Float): Float { var d = 9f; for (i in 0..3) { val a = 0.12f + i * 0.40f; val s = sin(a); val c = cos(a); d = min(d, horn(x, y, z, 0f, 0.12f + 0.44f * c, -0.03f - 0.46f * s + 0.16f, 0f, 0.12f + (0.66f - 0.03f * i) * c, -0.10f - 0.66f * s + 0.12f, 0.095f, 0.022f)) }; return d }
        override fun d(x: Float, y: Float, z: Float) = smin(skin(x, y, z), crest(x, y, z), 0.03f)
        override fun mat(x: Float, y: Float, z: Float): Int {
            val ax = abs(x); if (crest(x, y, z) < 0.006f && y > 0.4f || z < -0.1f && crest(x, y, z) < 0.006f) return 3
            if (z > 0.6f && hole(ax, y, z) < 0.012f) return 4
            if (y < -0.215f - 0.10f * max(0f, 0.2f - z)) return 1
            return if (stripes(x, y, z, 0.12f)) 4 else if (ell(ax - 0.300f, y - 0.415f, z - 0.300f, 0.185f, 0.070f, 0.190f) < 0.010f) 4 else 0
        }
    }
    private val REX_BODY = BeastForms.Torso(floatArrayOf(0.455f, 0.44f, 0.42f, 0.62f), floatArrayOf(0.345f, 0.38f, 0.32f, 0.97f), BeastForms.Foot.CLAW, 0.285f, 0.200f, floatArrayOf(0.30f, 0.46f, 0.76f), bands = true,
        more = { x, y, z -> ell(abs(x) - 0.36f, y - 0.42f, z + 0.02f, 0.235f, 0.280f, 0.285f) }, coat = { x, y, z -> if (stripes(x, y, z - 0.10f, 0.86f)) 4 else 0 })

    // ------------------------------------------------------------------ le tricératops
    private object TriHead : Solid {
        private fun skin(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = ell(x, y - 0.05f, z, 0.545f, 0.49f, 0.52f)
            d = smin(d, ell(ax - 0.29f, y + 0.18f, z - 0.16f, 0.28f, 0.25f, 0.30f), 0.13f)
            d = smin(d, ell(x, y + 0.115f, z - 0.42f, 0.285f, 0.215f, 0.33f), 0.13f)
            d = smin(d, ell(x, y + 0.385f, z - 0.31f, 0.265f, 0.165f, 0.30f), 0.08f)
            return smin(d, horn(ax, y, z, 0.27f, 0.36f, 0.26f, 0.29f, 0.46f, 0.30f, 0.135f, 0.115f), 0.07f)
        }
        private fun beak(x: Float, y: Float, z: Float) = smax(horn(x, y, z, 0f, -0.055f, 0.62f, 0f, -0.235f, 0.745f, 0.165f, 0.070f), abs(x) - 0.165f, 0.05f)
        private fun horns(x: Float, y: Float, z: Float): Float {
            val ax = abs(x); val a = min(horn(ax, y, z, 0.285f, 0.42f, 0.29f, 0.385f, 0.70f, 0.44f, 0.098f, 0.066f), horn(ax, y, z, 0.385f, 0.70f, 0.44f, 0.420f, 0.96f, 0.50f, 0.066f, 0.018f))
            return min(a, horn(x, y, z, 0f, 0.075f, 0.60f, 0f, 0.260f, 0.760f, 0.090f, 0.020f))
        }
        override fun d(x: Float, y: Float, z: Float) = min(smin(skin(x, y, z), beak(x, y, z), 0.02f), smin(horns(x, y, z), skin(x, y, z), 0.02f))
        override fun mat(x: Float, y: Float, z: Float): Int {
            val s = skin(x, y, z); if (min(beak(x, y, z), horns(x, y, z)) < s - 0.002f) return 2
            return if (y < -0.265f - 0.10f * max(0f, 0.2f - z)) 1 else 0
        }
    }
    /** La collerette : un grand éventail creux, bordé de petites pointes, avec des taches. */
    private object Frill : Solid {
        private fun edge(a: Float) = 0.92f + 0.05f * cos(a * 2f)
        private val stud = List(13) { i -> val a = (-32f + i * 20.4f) * (PI / 180).toFloat(); val r = edge(a - PI.toFloat() / 2f); floatArrayOf(cos(a) * r, sin(a) * r) }
        private fun studs(x: Float, y: Float, z: Float): Float {
            // (loin du bord ou de sa pointe, une distance grossière suffit)
            var d = 9f; for (s in stud) { val far = len2(x - s[0] * 1.10f, y - 0.10f - s[1] * 1.07f); d = min(d, if (far > 0.35f) far - 0.2f else horn(x, y, z, s[0] * 1.03f, 0.10f + s[1], -0.17f, s[0] * 1.17f, 0.10f + s[1] * 1.13f, -0.13f, 0.092f, 0.030f)) }; return d
        }
        private fun fan(x: Float, y: Float, z: Float): Float {
            val u = x / 1.03f; val v = y - 0.10f; val r = len2(u, v); val w = z + 0.30f - 0.16f * r * r; val e = edge(kotlin.math.atan2(v, u) - PI.toFloat() / 2f)
            var d = smax(r - e, abs(w) - 0.075f, 0.09f); d = smin(d, len2(r - e + 0.02f, w) - 0.082f, 0.05f)
            return smax(d, -0.52f - v, 0.24f)
        }
        override fun d(x: Float, y: Float, z: Float) = smin(fan(x, y, z), studs(x, y, z), 0.025f) * 0.9f
        override fun mat(x: Float, y: Float, z: Float): Int {
            if (studs(x, y, z) < fan(x, y, z) - 0.002f) return 2
            val v = y - 0.10f; val r = len2(x, v); if (z + 0.30f - 0.16f * r * r < -0.02f) return 0
            for (i in 0..4) { val a = (10f + i * 40f) * (PI / 180).toFloat(); if (len2((x - cos(a) * 0.745f) / 0.105f, (v - sin(a) * 0.720f) / 0.105f) < 1f) return 4 }
            return if (r < 0.915f) 3 else 0
        }
    }
    private val TRI_BODY = BeastForms.Torso(floatArrayOf(0.50f, 0.45f, 0.44f, 0.62f), floatArrayOf(0.40f, 0.38f, 0.35f, 0.97f), BeastForms.Foot.STUMP, 0.280f, 0.205f, floatArrayOf(0.33f, 0.44f, 0.72f), bands = true)

    // ------------------------------------------------------------------ le stégosaure
    private object StegoHead : Solid {
        private fun hole(ax: Float, y: Float, z: Float) = ell(ax - 0.085f, y - 0.020f, z - 0.745f, 0.022f, 0.017f, 0.05f)
        override fun d(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = ell(x, y - 0.04f, z, 0.555f, 0.475f, 0.51f)
            d = smin(d, ell(ax - 0.29f, y + 0.17f, z - 0.16f, 0.30f, 0.25f, 0.31f), 0.13f)
            d = smin(d, ell(x, y + 0.105f, z - 0.42f, 0.320f, 0.225f, 0.355f), 0.12f); d = smin(d, ell(x, y + 0.335f, z - 0.32f, 0.285f, 0.170f, 0.32f), 0.08f)
            return smax(d, -hole(ax, y, z), 0.012f)
        }
        override fun mat(x: Float, y: Float, z: Float): Int {
            val ax = abs(x); if (z > 0.6f && hole(ax, y, z) < 0.010f) return 4
            if (y < -0.235f - 0.10f * max(0f, 0.2f - z)) return 1
            for (s in SPOTS) if (len(x - s[0], y - s[1], z - s[2]) < s[3]) return 4
            return 0
        }
        private val SPOTS = arrayOf(floatArrayOf(0f, 0.47f, 0.18f, 0.085f), floatArrayOf(0.17f, 0.50f, 0.02f, 0.070f), floatArrayOf(-0.18f, 0.49f, 0.06f, 0.075f), floatArrayOf(-0.03f, 0.36f, 0.36f, 0.050f), floatArrayOf(0.53f, 0.12f, 0.02f, 0.075f), floatArrayOf(-0.54f, 0.08f, 0.06f, 0.080f), floatArrayOf(0.46f, 0.30f, 0.02f, 0.055f))
    }
    /** Les plaques du dos, en éventail derrière la tête : deux rangs décalés, épaisses au pied, minces au bord. */
    private object Plates : Solid {
        private val P = List(5) { i -> val a = (90f + (i - 2) * 37f) * (PI / 180).toFloat(); floatArrayOf(cos(a), sin(a), 0.60f, floatArrayOf(0.34f, 0.52f, 0.68f, 0.52f, 0.34f)[i], floatArrayOf(0.130f, 0.165f, 0.200f, 0.165f, 0.130f)[i], -0.22f) } +
            List(4) { i -> val a = (90f + (i - 1.5f) * 37f) * (PI / 180).toFloat(); floatArrayOf(cos(a), sin(a), 0.58f, floatArrayOf(0.40f, 0.60f, 0.60f, 0.40f)[i], floatArrayOf(0.150f, 0.195f, 0.195f, 0.150f)[i], -0.46f) }
        private fun plate(x: Float, y: Float, z: Float, p: FloatArray): Float {
            val u = x * p[0] + y * p[1] - p[2] + 0.10f; val v = abs(-x * p[1] + y * p[0]); val l = p[3] + 0.10f; if (u < -0.6f || u > l + 0.5f || v > 0.9f) return 0.4f
            // un losange arrondi : large au tiers, pointu en haut
            val k = (u / l); val up = l - 0.36f * l; val e = if (k > 0.36f) (v * up + (u - 0.36f * l) * p[4] - p[4] * up) / len2(up, p[4]) else (v * 0.55f * l + (0.36f * l - u) * p[4] * 0.45f - p[4] * 0.55f * l) / len2(0.55f * l, p[4] * 0.45f)
            return smax(smax(e, -u - 0.10f, 0.05f), abs(z - p[5]) - 0.072f + 0.030f * k.coerceIn(0f, 1f), 0.06f) - 0.022f
        }
        override fun d(x: Float, y: Float, z: Float): Float { var d = ell(x, y + 0.05f, z + 0.38f, 0.56f, 0.56f, 0.22f); for (p in P) d = min(d, plate(x, y, z, p)); return d * 0.9f }
        override fun mat(x: Float, y: Float, z: Float): Int { var b = ell(x, y + 0.05f, z + 0.38f, 0.56f, 0.56f, 0.22f); var m = 0
            for (p in P) { val d = plate(x, y, z, p); if (d < b) { b = d; val u = x * p[0] + y * p[1] - p[2] + 0.10f; m = if (u > (p[3] + 0.10f) * 0.74f) 5 else if (p[5] < -0.3f) 6 else 3 } }; return m }
    }
    private val STEGO_BODY = BeastForms.Torso(floatArrayOf(0.48f, 0.45f, 0.43f, 0.62f), floatArrayOf(0.37f, 0.38f, 0.34f, 0.97f), BeastForms.Foot.STUMP, 0.270f, 0.195f, floatArrayOf(0.31f, 0.44f, 0.72f), bands = true,
        coat = { x, y, z -> if (len(abs(x) - 0.47f, y - 0.70f, z - 0.10f) < 0.075f || len(x - 0.40f, y - 0.92f, z - 0.06f) < 0.065f || len(x + 0.40f, y - 0.52f, z - 0.24f) < 0.060f) 4 else 0 })

    // ------------------------------------------------------------------ le long-cou
    private object LongHead : Solid {
        private fun hole(ax: Float, y: Float, z: Float) = ell(ax - 0.080f, y - 0.315f, z - 0.300f, 0.026f, 0.030f, 0.05f)
        override fun d(x: Float, y: Float, z: Float): Float {
            val ax = abs(x)
            var d = ell(x, y - 0.01f, z, 0.475f, 0.415f, 0.45f)
            d = smin(d, ell(x, y - 0.33f, z - 0.06f, 0.250f, 0.200f, 0.280f), 0.14f)                          // la bosse du nez
            d = smin(d, ell(ax - 0.24f, y + 0.15f, z - 0.16f, 0.26f, 0.22f, 0.28f), 0.12f)
            d = smin(d, ell(ax - 0.09f, y + 0.120f, z - 0.36f, 0.290f, 0.200f, 0.32f), 0.12f); d = smin(d, ell(x, y + 0.310f, z - 0.27f, 0.285f, 0.150f, 0.30f), 0.08f)
            return smax(d, -hole(ax, y, z), 0.014f)
        }
        override fun mat(x: Float, y: Float, z: Float): Int {
            val ax = abs(x); if (z > 0.2f && hole(ax, y, z) < 0.010f) return 4
            if (y < -0.225f - 0.10f * max(0f, 0.2f - z)) return 1
            return if (len(x - 0.40f, y - 0.20f, z - 0.04f) < 0.075f || len(x + 0.42f, y - 0.16f, z - 0.06f) < 0.065f || len(x + 0.30f, y - 0.32f, z + 0.02f) < 0.060f || len(x - 0.24f, y - 0.42f, z + 0.06f) < 0.065f) 4 else 0
        }
    }
    private object LongBody : Solid {
        private val SPOTS = arrayOf(floatArrayOf(0.17f, 1.18f, 0.12f, 0.070f), floatArrayOf(-0.18f, 1.34f, 0.08f, 0.065f), floatArrayOf(0.15f, 1.52f, 0.08f, 0.060f), floatArrayOf(-0.42f, 0.90f, 0.14f, 0.085f), floatArrayOf(0.50f, 0.74f, 0.14f, 0.095f), floatArrayOf(-0.54f, 0.60f, 0.12f, 0.080f))
        private val neck = BeastForms.bend(floatArrayOf(0f, 0.92f, 0f, 0f, 1.22f, 0.01f, 0f, 1.56f, 0.01f, 0f, 1.88f, 0.02f), floatArrayOf(0.315f, 0.225f, 0.185f, 0.185f))
        private val torso = BeastForms.Torso(floatArrayOf(0.53f, 0.44f, 0.46f, 0.60f), floatArrayOf(0.40f, 0.34f, 0.35f, 0.90f), BeastForms.Foot.STUMP, 0.295f, 0.215f, floatArrayOf(0.33f, 0.42f, 0.70f), bands = true,
            more = { x, y, z -> BeastForms.tube(x, y, z, neck, 0.02f) },
            coat = { x, y, z -> if (SPOTS.any { s -> len(x - s[0], y - s[1], z - s[2]) < s[3] }) 4 else 0 })
        override fun d(x: Float, y: Float, z: Float) = torso.d(x, y, z)
        // (le devant du cou reste clair jusqu'en haut)
        override fun mat(x: Float, y: Float, z: Float): Int { val m = torso.mat(x, y, z); return if (y > 0.95f && z > 0.02f && abs(x) < 0.115f + 0.20f * max(0f, 1.15f - y)) 1 else m }
    }

    /** Une queue épaisse qui se relève ; celle du stégosaure finit par quatre piques. */
    private class DinoTail(val spikes: Boolean) : Solid {
        private val c = BeastForms.bend(floatArrayOf(0f, 0f, 0f, 0.30f, -0.08f, 0f, 0.62f, -0.06f, 0f, 0.92f, 0.14f, 0f, 1.12f, 0.44f, 0f, 1.20f, 0.74f, 0f), floatArrayOf(0.235f, 0.215f, 0.170f, 0.120f, 0.075f, 0.030f))
        private fun pike(x: Float, y: Float, z: Float): Float = min(horn(x, y, abs(z), 1.08f, 0.40f, 0.05f, 1.30f, 0.36f, 0.24f, 0.052f, 0.014f), horn(x, y, abs(z), 1.17f, 0.62f, 0.04f, 1.36f, 0.68f, 0.22f, 0.048f, 0.014f))
        override fun d(x: Float, y: Float, z: Float): Float { val d = BeastForms.tube(x, y, z, c, 0.03f); return if (spikes) min(d, pike(x, y, z)) else d }
        override fun mat(x: Float, y: Float, z: Float): Int {
            val d = BeastForms.tube(x, y, z, c, 0.03f); if (spikes && pike(x, y, z) < d) return 2
            return if (sin(x * 17f - y * 9f) < -0.45f && y > -0.05f + 0.6f * max(0f, x - 0.7f)) 4 else 0
        }
    }
}
