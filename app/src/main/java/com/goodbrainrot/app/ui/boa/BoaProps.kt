package com.goodbrainrot.app.ui.boa

import com.goodbrainrot.app.ui.broom.BMesh
import com.goodbrainrot.app.ui.broom.Kind
import com.goodbrainrot.app.ui.broom.Loom
import com.goodbrainrot.app.ui.broom.PIF
import com.goodbrainrot.app.ui.broom.cs
import com.goodbrainrot.app.ui.broom.lerp
import com.goodbrainrot.app.ui.broom.rnd
import com.goodbrainrot.app.ui.broom.sn
import com.goodbrainrot.app.ui.broom.step01
import com.goodbrainrot.app.ui.mascot.MascotGeo
import com.goodbrainrot.app.ui.mascot.MascotMesh
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

// ===========================================================================
// « Boa glouton » — ce qui pousse, ce qui est taillé, ce qui se mange. Tout est modelé par le calcul, hors du fil OpenGL.
// ===========================================================================
internal object BoaProps {
    /** Ce qui volette : feuilles, fleurs, pétales (voir [Kind.bend]). */
    const val LEAFY = 1
    /** Une forme donnée par sa distance : [h] : finesse. La couleur vient de [dye]. */
    private fun Loom.solid(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, h: Float, d: (Float, Float, Float) -> Float) {
        val m = MascotGeo.mesh(object : MascotGeo.Solid { override fun d(x: Float, y: Float, z: Float) = d(x, y, z) }, x0, y0, z0, x1, y1, z1, h); val s = MascotMesh.STRIDE; val b = n
        for (i in 0 until m.v.size / s) { val o = i * s; v(m.v[o], m.v[o + 1], m.v[o + 2], m.v[o + 3], m.v[o + 4], m.v[o + 5], m.v[o] + m.v[o + 2] * 0.7f, m.v[o + 1], 0.35f + 0.65f * m.v[o + 6]) }
        for (i in m.idx.indices step 3) tri(b + (m.idx[i].toInt() and 0xFFFF), b + (m.idx[i + 1].toInt() and 0xFFFF), b + (m.idx[i + 2].toInt() and 0xFFFF))
    }

    /** Rocher : un bloc fendu par des plans, aux arêtes à peine émoussées, rayé de couches. Rayon 1, pied enfoui. */
    private fun rock(id: String, sd: Int, tall: Float, cuts: Int) = Kind(id, farAt = 900f) {
        val n = FloatArray(cuts * 4); for (i in 0 until cuts) { val a = i * 2.39996f + sd; val y = lerp(-0.12f, 0.95f, ((i + 0.5f) / cuts).pow(0.8f)); val r = sqrt(max(0f, 1f - y * y)); n[i * 4] = cs(a) * r; n[i * 4 + 1] = y; n[i * 4 + 2] = sn(a) * r; val e = 0.72f + 0.26f * rnd(i + sd * 31, 3); n[i * 4 + 3] = e * (1f + (tall - 1f) * y * y) }
        val tx = 0.35f * (rnd(sd, 7) - 0.5f); val tz = 0.35f * (rnd(sd, 8) - 0.5f)
        ink(0x605E5A, BoaTex.ROCK, 1.6f, 0.26f, tint = 1f)
        solid(-1.25f, -0.35f, -1.25f, 1.25f, tall + 0.35f, 1.25f, 0.070f) { x, y, z ->
            var d = -9f; var d2 = -9f; for (i in 0 until cuts) { val o = i * 4; val q = (x - tx * y) * n[o] + y * n[o + 1] + (z - tz * y) * n[o + 2] - n[o + 3]; if (q > d) { d2 = d; d = q } else if (q > d2) d2 = q }
            val k = 0.022f; val h = max(k - (d - d2), 0f) / k; d += h * h * k * 0.25f
            val st = Garden.noise((y * 7f + x * 1.6f - z * 1.1f), sd + 3f, 5); val f = Garden.fbm(x * 2.6f + y * 1.1f + sd, z * 2.6f - y * 1.7f, 9, 3) - 0.5f; val g = Garden.noise(x * 8f + z * 3f, y * 8f - z * 5f, 21) - 0.5f
            max(d + 0.050f * f + 0.012f * st + 0.012f * g, -y - 0.28f)
        }
    }
    val rocks = listOf(rock("rock0", 3, 1.15f, 24), rock("rock1", 8, 1.35f, 20), rock("rock2", 14, 0.95f, 22))

    /** Feuille d'érable à sept pointes, dans le plan xz, large de 1. Un pli par lobe. */
    val leaf = Kind("leaf", LEAFY, farAt = 900f, thin = true) {
        val tips = floatArrayOf(0f, 0.86f, -0.86f, 1.62f, -1.62f, 2.42f, -2.42f); val long = floatArrayOf(0.56f, 0.50f, 0.50f, 0.42f, 0.42f, 0.24f, 0.24f); ink(0xFFFFFF, BoaTex.LEAF, 1f, 0.12f, tint = 1f)
        fun p(a: Float, r: Float, y: Float, c: Int, nx: Float, nz: Float): Int = v(sn(a) * r, y, cs(a) * r, nx, 1f, nz, sn(a) * r, cs(a) * r, 1f, c)
        val o = v(0f, 0.015f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0xD8D8D8); val order = tips.indices.sortedBy { tips[it] }
        for ((q, i) in order.withIndex()) {
            val a = tips[i]; val l = long[i]; val la = if (q == 0) a - 0.40f else (a + tips[order[q - 1]]) / 2f; val ra = if (q == order.size - 1) a + 0.40f else (a + tips[order[q + 1]]) / 2f; val nr = l * 0.36f + 0.03f; val fx = cs(a) * 0.30f; val fz = -sn(a) * 0.30f; val w = 0.27f * (0.55f + 0.45f * l / 0.56f)
            val tip = p(a, l, -0.05f * l / 0.5f, 0xE8E8E8, 0f, 0f); val mid = p(a, l * 0.52f, 0.012f, 0xFFFFFF, 0f, 0f)
            val l0 = p(la, nr, -0.012f, 0xC8C8C8, -fx, -fz); val r0 = p(ra, nr, -0.012f, 0xC8C8C8, fx, fz); val l1 = p(a - w, l * 0.62f, -0.006f, 0xE0E0E0, -fx, -fz); val r1 = p(a + w, l * 0.62f, -0.006f, 0xE0E0E0, fx, fz)
            tri(o, l0, mid); tri(o, mid, r0); tri(l0, l1, mid); tri(l1, tip, mid); tri(mid, tip, r1); tri(mid, r1, r0)
        }
        // la queue
        val b = n; v(-0.012f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0xB0A090); v(0.012f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0xB0A090); v(0.02f, -0.05f, -0.36f, 0f, 1f, 0f, 0f, 0f, 1f, 0xB0A090); tri(b, b + 1, b + 2)
    }

    /** Où finissent les branches de l'arbre : place et rayon du bouquet de feuilles (pour le planteur). */
    val BOUGHS = floatArrayOf(-2.3f, 3.5f, 0.5f, 1.25f, -1.1f, 4.4f, -1.5f, 1.3f, 1.2f, 4.7f, -0.8f, 1.35f, 2.6f, 3.9f, 0.4f, 1.2f, 0.4f, 4.1f, 1.5f, 1.15f, -3.3f, 2.9f, -0.7f, 0.9f, 0f, 5.2f, -0.2f, 1.2f, 3.4f, 3.3f, -1.0f, 0.9f)
    val tree = Kind("tree", farAt = 900f) {
        ink(0x7A6353, BoaTex.BARK, 1.5f, 0.06f); dye = { x, y, z, c -> Loom.mix(0x4F5034, c, step01(0.05f, 0.75f, y + 0.3f * sn(x * 9f + z * 7f))) }
        tube(Loom.curve(16, 0f, -0.3f, 0f, -0.12f, 0.6f, 0.05f, 0.18f, 1.5f, -0.05f, -0.05f, 2.4f, 0f, 0.02f, 3.0f, -0.05f), 14) { t -> 0.40f * (1f - 0.52f * t) + 0.24f * (1f - t).pow(7f) + 0.03f * sn(t * 19f) }
        for (i in 0 until 6) { val a = i * 1.047f + 0.4f * rnd(i, 3); val l = 0.85f + 0.55f * rnd(i, 4); tube(Loom.curve(8, cs(a) * 0.20f, 0.62f, sn(a) * 0.20f, cs(a) * 0.52f, 0.20f, sn(a) * 0.52f, cs(a + 0.2f) * l * 0.85f, 0.02f, sn(a + 0.2f) * l * 0.85f, cs(a + 0.1f) * l * 1.2f, -0.18f, sn(a + 0.1f) * l * 1.2f), 7) { t -> 0.20f * (1f - 0.75f * t) } }
        dye = null; val b = BOUGHS; var thick = 0f; flex = { _, _, _ -> thick * 4f }; var call = 0; val note = { r: Float -> if (call > 0 && call % 3 == 1) thick = r; call++; r }   // l'épaisseur voyage avec le sommet, pour que le shader puisse l'effacer (« tube » la demande une fois, puis trois fois par anneau : au milieu, avant, après)
        for (i in 0 until b.size / 4) { val o = i * 4; val y0 = 1.6f + 1.3f * rnd(i, 5); call = 0; tube(Loom.curve(9, 0.05f, y0, 0f, b[o] * 0.35f, lerp(y0, b[o + 1], 0.55f) + 0.1f, b[o + 2] * 0.3f, b[o] * 0.75f, b[o + 1] - 0.15f, b[o + 2] * 0.8f, b[o] * 1.12f, b[o + 1] + 0.1f, b[o + 2] * 1.12f), 7) { t -> note(0.13f * (1f - 0.85f * t)) }
            for (k in 0 until 4) { val a = k * 1.7f + i; val r = b[o + 3] * 0.8f; call = 0; tube(Loom.curve(3, b[o] * 0.7f, b[o + 1] - 0.18f, b[o + 2] * 0.75f, b[o] + cs(a) * r * 0.5f, b[o + 1] + 0.05f, b[o + 2] + sn(a) * r * 0.5f, b[o] + cs(a) * r, b[o + 1] + 0.12f, b[o + 2] + sn(a) * r), 4) { t -> note(0.035f * (1f - 0.7f * t)) } } }; flex = null
    }

    /** Kaki : trapu, assis sur une large base, quatre lobes à peine marqués, un calice en étoile, un bout de tige. Posé au sol, rayon 0,42. */
    val kaki = Kind("kaki", farAt = 900f) {
        ink(0xC9601A, BoaTex.FRUIT, 1.1f, 0.20f); val r = 0.42f; val hy = 0.30f
        dye = { x, y, z, c -> val t = step01(0.55f, 0.02f, y / (2f * hy)); Loom.mix(Loom.mix(c, 0xD27422, step01(0.3f, 0.9f, y / (2f * hy))), 0xB24A14, t * 0.6f) }
        sheet(40, 26, 2.4f, 1.2f) { u, w, o -> val a = u * 2f * PIF; val p = w * PIF; val lobe = 1f + 0.035f * cs(4f * a) * sn(p); val rr = r * max(0f, sn(p)).pow(lerp(0.50f, 0.86f, step01(0.15f, 0.55f, w))) * lobe; o[0] = sn(a) * rr; o[2] = cs(a) * rr; o[1] = hy - hy * cs(p) - 0.075f * step01(0.72f, 1f, w).pow(1.6f) }
        dye = null; val top = 2f * hy - 0.055f; ink(0x7D7340, BoaTex.LEAF, 0.6f, 0.05f)
        for (k in 0..3) at(0f, top, 0f, ay = 90f * k + 45f) { dye = { _, _, z, c -> Loom.mix(Loom.mix(0x4F5428, c, step01(0f, 0.12f, z)), 0x6E4A2A, step01(0.15f, 0.27f, z)) }
            sheet(6, 7, 0.24f, 0.3f, both = true) { u, w, o -> val s = u * 2f - 1f; val wd = 0.115f * max(0f, sn(PIF * (0.24f + 0.76f * w))).pow(0.7f); o[0] = s * wd; o[2] = w * 0.27f; o[1] = 0.022f + 0.012f * s * s - 0.040f * w * w + 0.095f * step01(0.70f, 1f, w) } }
        dye = null; ink(0x5A4326, BoaTex.BARK, 0.4f, 0.04f); tube(floatArrayOf(0f, top, 0f, 0.012f, top + 0.05f, 0.01f, 0.03f, top + 0.10f, 0.02f), 6) { t -> 0.040f - 0.008f * t }
    }

    /** Petit pont en dos d'âne : planches, longerons, garde-corps. Le long de x, 3,5 de long. */
    val bridge = Kind("bridge", farAt = 900f) {
        fun h(x: Float) = 0.52f * (1f - (x / 1.75f) * (x / 1.75f)) + 0.08f
        val c = 0x8A6A4E
        for (i in 0 until 17) { val x = -1.65f + 3.3f * i / 16f; val a = -atan2(-0.52f * 2f * x / (1.75f * 1.75f), 1f) * 57.3f; ink(Loom.mul(c, 0.82f + 0.32f * rnd(i, 3)), BoaTex.WOOD, 0.9f, 0.10f); at(x, h(x), 0f, az = -a) { box(0f, 0f, 0f, 0.092f, 0.035f, 0.60f + 0.012f * rnd(i, 5), 0.014f, along = 2) } }
        for (s in intArrayOf(-1, 1)) { ink(Loom.mul(c, 0.72f), BoaTex.WOOD, 1.1f, 0.10f)
            val p = FloatArray(17 * 3); for (i in 0..16) { val x = -1.78f + 3.56f * i / 16f; p[i * 3] = x; p[i * 3 + 1] = h(x) - 0.09f; p[i * 3 + 2] = s * 0.52f }; tube(p, 6, flat = 0.8f) { 0.075f }
            val q = FloatArray(17 * 3); for (i in 0..16) { val x = -1.80f + 3.60f * i / 16f; q[i * 3] = x; q[i * 3 + 1] = h(x) + 0.52f; q[i * 3 + 2] = s * 0.58f }; ink(c, BoaTex.WOOD, 1.1f, 0.14f); tube(q, 8) { 0.052f }; for (i in 0..16) q[i * 3 + 1] -= 0.24f; tube(q, 6) { 0.030f }
            for (i in 0..6) { val x = -1.68f + 3.36f * i / 6f; val big = i % 3 == 0; ink(Loom.mul(c, 0.9f), BoaTex.WOOD, 0.8f, 0.10f); if (big) { box(x, h(x) + 0.26f, s * 0.58f, 0.060f, 0.42f, 0.060f, 0.015f); at(x, h(x) + 0.70f, s * 0.58f) { lathe(8, 0.075f, -0.03f, 0.080f, 0.01f, 0.050f, 0.06f, 0f, 0.08f) } } else box(x, h(x) + 0.24f, s * 0.58f, 0.030f, 0.28f, 0.030f, 0.008f) } }
    }

    /** Lanterne de pierre. */
    val lantern = Kind("lantern", farAt = 900f) {
        ink(0x8F8C86, BoaTex.ROCK, 1.2f, 0.06f); lathe(6, 0.62f, 0f, 0.62f, 0.16f, 0.62f, 0.16f, 0.44f, 0.24f, 0.44f, 0.24f, 0.21f, 0.34f, 0.19f, 0.85f, 0.21f, 0.98f, 0.21f, 0.98f, 0.46f, 1.10f, 0.46f, 1.10f, 0.46f, 1.22f, 0.46f, 1.22f, 0f, 1.22f)
        for (k in 0..3) at(0f, 1.42f, 0f, ay = 90f * k + 45f) { box(0.25f, 0f, 0.25f, 0.055f, 0.22f, 0.055f, 0.015f) }; ink(0x2A2622, BoaTex.PLASTER, 1f, 0f); box(0f, 1.42f, 0f, 0.20f, 0.20f, 0.20f, 0.01f)
        ink(0x86847E, BoaTex.ROCK, 1.2f, 0.06f); lathe(6, 0.30f, 1.60f, 0.78f, 1.66f, 0.80f, 1.74f, 0.46f, 1.92f, 0.20f, 2.08f, 0.13f, 2.12f, 0.17f, 2.20f, 0.12f, 2.32f, 0f, 2.42f)
    }

    /** Un pan de mur, long de 2, le long de x : pierre, terre crue, petit toit de tuiles. */
    val wall = Kind("wall", farAt = 900f) {
        ink(0x77726C, BoaTex.ROCK, 1.3f, 0.05f); for (i in 0 until 5) box(-0.8f + i * 0.4f, 0.13f, 0f, 0.195f, 0.16f + 0.02f * rnd(i, 3), 0.27f, 0.04f)
        ink(0xB59468, BoaTex.PLASTER, 1.6f, 0.03f); shade = { _, y, _ -> 0.62f + 0.38f * step01(1.02f, 0.80f, y) * step01(0.2f, 0.4f, y) }; box(0f, 0.62f, 0f, 1.0f, 0.42f, 0.20f, 0.002f); shade = null
        ink(0x5A4030, BoaTex.WOOD, 1f, 0.08f); for (s in intArrayOf(-1, 1)) box(0f, 0.99f, s * 0.22f, 1.0f, 0.045f, 0.045f, 0.01f)
        // tuiles : des canaux couchés, un boudin par rang, la tuile faîtière
        for (s in intArrayOf(-1, 1)) for (i in 0 until 8) { val x = -0.875f + i * 0.25f; ink(Loom.mul(0x55585E, 0.86f + 0.26f * rnd(i + s * 9, 5)), BoaTex.ROCK, 1.1f, 0.14f); tube(floatArrayOf(x, 1.36f, s * 0.03f, x, 1.24f, s * 0.24f, x, 1.10f, s * 0.50f), 6) { 0.072f }; ink(0x3F4146, BoaTex.ROCK, 1.1f, 0.10f); at(x + 0.125f, 1.20f, s * 0.25f, ax = s * 29f) { box(0f, 0f, 0f, 0.075f, 0.022f, 0.27f, 0.006f) } }
        ink(0x4E5056, BoaTex.ROCK, 1.1f, 0.12f); tube(floatArrayOf(-1f, 1.40f, 0f, 0f, 1.40f, 0f, 1f, 1.40f, 0f), 10, cap = false) { 0.105f }; box(0f, 1.33f, 0f, 1.0f, 0.045f, 0.13f, 0.01f)
    }

    /** Une touffe d'herbe fine ; et un coussin de mousse. */
    val tuft = Kind("tuft", bend = 2, farAt = 900f, thin = true) {
        ink(0xFFFFFF, BoaTex.LEAF, 0.5f, 0.10f, tint = 1f); flex = { _, y, _ -> (y / 0.34f).coerceIn(0f, 1f) }
        for (i in 0 until 15) { val a = i * 2.4f; val r = 0.075f * sqrt(i / 15f); val l = 0.20f + 0.16f * rnd(i, 3); val o = 0.10f + 0.22f * rnd(i, 4); val x = cs(a) * r; val z = sn(a) * r; val w = 0.011f; val px = -sn(a) * w; val pz = cs(a) * w; val b = n
            for (k in 0..3) { val t = k / 3f; val q = r + o * t * t; val y = l * t * (1f - 0.22f * t); val ww = 1f - t * 0.95f; val c = Loom.mix(0x707060, 0xFFFFFF, t); for (s in intArrayOf(-1, 1)) v(x / max(r, 0.01f) * q * (if (r < 0.01f) 0f else 1f) + px * s * ww, y, z / max(r, 0.01f) * q * (if (r < 0.01f) 0f else 1f) + pz * s * ww, cs(a) * 0.4f, 0.9f, sn(a) * 0.4f, 0f, t, 0.45f + 0.55f * t, c) }
            for (k in 0..2) { val q = b + k * 2; tri(q, q + 1, q + 3); tri(q, q + 3, q + 2) } }
    }
    /** Une feuille de bambou en pointe, pliée le long de sa nervure ; elle part de l'origine vers z, longue de [l]. */
    private fun Loom.lance(a: Float, l: Float, w: Float, dip: Float, c: Int) {
        val co = cs(a); val si = sn(a); fun p(s: Float, t: Float, y: Float, k: Int) = v(si * t * l + co * s * w, y - dip * t * t, co * t * l - si * s * w, co * s * -0.35f, 1f, -si * s * -0.35f, s * 0.2f, t * l, 1f, k)
        val o = p(0f, 0f, 0f, Loom.mul(c, 0.7f)); val m1 = p(0f, 0.30f, 0f, c); val m2 = p(0f, 0.68f, 0f, c); val e = p(0f, 1f, 0f, Loom.mul(c, 0.9f)); val e0 = Loom.mul(c, 0.86f); val l1 = p(-1f, 0.28f, 0.02f, e0); val r1 = p(1f, 0.28f, 0.02f, e0); val l2 = p(-0.72f, 0.66f, 0.015f, e0); val r2 = p(0.72f, 0.66f, 0.015f, e0)
        tri(o, l1, m1); tri(o, m1, r1); tri(l1, l2, m2); tri(l1, m2, m1); tri(m1, m2, r2); tri(m1, r2, r1); tri(l2, e, m2); tri(m2, e, r2)
    }
    val blade = Kind("blade", LEAFY, farAt = 900f, thin = true) { ink(0xFFFFFF, BoaTex.LEAF, 1f, 0.14f, tint = 1f); at(0f, 0f, -0.5f) { lance(0f, 1f, 0.075f, -0.03f, 0xFFFFFF) } }
    /** Un bouquet de feuilles de bambou, au bout d'une brindille. */
    val spray = Kind("spray", LEAFY, farAt = 900f, thin = true) { ink(0xFFFFFF, BoaTex.LEAF, 1f, 0.14f, tint = 1f); for (i in 0 until 6) lance(-1.15f + 0.46f * i + 0.2f * rnd(i, 3), 0.62f + 0.30f * rnd(i, 4), 0.060f + 0.014f * rnd(i, 6), 0.10f + 0.16f * rnd(i, 5), if (i % 2 == 0) 0xFFFFFF else 0xD8DCC8) }
    /** Une fleur de cerisier : cinq pétales échancrés, le cœur plus rose. Large de 1. */
    val blossom = Kind("blossom", LEAFY, farAt = 900f, thin = true) {
        ink(0xFFFFFF, BoaTex.LEAF, 1f, 0.06f, tint = 1f); fun p(a: Float, r: Float, y: Float, k: Int) = v(sn(a) * r, y, cs(a) * r, -sn(a) * 0.35f, 1f, -cs(a) * 0.35f, sn(a) * r, cs(a) * r, 1f, k)
        for (i in 0 until 5) { val a = i * 1.2566f; val o = p(a, 0.02f, 0f, 0xC87890); val l1 = p(a - 0.52f, 0.27f, 0.05f, 0xF4DCE0); val r1 = p(a + 0.52f, 0.27f, 0.05f, 0xF4DCE0); val m = p(a, 0.30f, 0.035f, 0xFFF4F4); val l2 = p(a - 0.30f, 0.48f, 0.085f, 0xFFFFFF); val r2 = p(a + 0.30f, 0.48f, 0.085f, 0xFFFFFF); val t = p(a, 0.43f, 0.07f, 0xFFFFFF); tri(o, l1, m); tri(o, m, r1); tri(l1, l2, m); tri(l2, t, m); tri(m, t, r2); tri(m, r2, r1) }
        ink(0xD8A848, BoaTex.PLASTER, 1f, 0.05f); for (i in 0 until 5) { val a = i * 1.2566f + 0.6f; val b = n; v(sn(a) * 0.12f + 0.025f, 0.06f, cs(a) * 0.12f, 0f, 1f, 0f, 0f, 0f); v(sn(a) * 0.12f - 0.025f, 0.06f, cs(a) * 0.12f, 0f, 1f, 0f, 0f, 0f); v(sn(a) * 0.17f, 0.065f, cs(a) * 0.17f, 0f, 1f, 0f, 0f, 0f); tri(b, b + 1, b + 2) } }
    val petal = Kind("petal", LEAFY, farAt = 900f, thin = true) { ink(0xFFFFFF, BoaTex.LEAF, 1f, 0.06f, tint = 1f); fun p(x: Float, z: Float, y: Float) = v(x, y, z, -x * 0.8f, 1f, 0f, x, z)
        val o = p(0f, -0.40f, 0.02f); val l1 = p(-0.27f, 0.02f, 0.05f); val l2 = p(-0.17f, 0.36f, 0.05f); val t = p(0f, 0.27f, 0f); val r2 = p(0.17f, 0.36f, 0.05f); val r1 = p(0.27f, 0.02f, 0.05f); tri(o, l1, t); tri(l1, l2, t); tri(o, t, r1); tri(t, r2, r1) }
    /** Une canne de bambou, haute de 6 : un nœud tous les 0,6, avec son anneau clair. */
    val cane = Kind("cane", farAt = 900f) {
        ink(0xFFFFFF, BoaTex.WOOD, 1.4f, 0.30f, tint = 1f); dye = { _, y, _, c -> val k = y / 0.6f; val d = abs(k - Math.round(k)) * 0.6f; Loom.mix(Loom.mix(c, 0xF0EED0, step01(0.075f, 0.03f, d) * 0.75f), 0x6A6A48, step01(0.022f, 0.008f, d) * 0.7f) }
        val p = FloatArray(41 * 3); for (i in 0..40) p[i * 3 + 1] = -0.02f + (i / 4) * 0.6f + floatArrayOf(0f, 0.03f, 0.08f, 0.52f)[i % 4]; tube(p, 9) { t -> val i = (t * 40f + 0.5f).toInt(); (0.112f - 0.034f * t) * (if (i % 4 == 1) 0.97f else if (i % 4 == 0) 1.13f else 1f) }; dye = null
    }
    /** La lumière d'une lanterne de pierre : un papier éclairé dans ses fenêtres. */
    val flame = Kind("flame", farAt = 900f) { ink(0xF2C888, BoaTex.PLASTER, 1f, 0f); box(0f, 0f, 0f, 0.215f, 0.185f, 0.215f, 0.01f); ink(0x5A4030, BoaTex.WOOD, 1f, 0f); for (k in 0..3) at(0f, 0f, 0f, ay = 90f * k) { box(0f, 0f, 0.220f, 0.012f, 0.185f, 0.006f, 0.002f); box(0f, 0f, 0.220f, 0.215f, 0.012f, 0.006f, 0.002f) } }
    /** Lanterne de papier pendue sous l'auvent du portail : accrochée en haut, à l'origine. */
    val paper = Kind("paper", farAt = 900f) {
        ink(0x2E2420, BoaTex.WOOD, 1f, 0.1f); tube(floatArrayOf(0f, 0f, 0f, 0f, -0.16f, 0f), 5) { 0.012f }; at(0f, -0.20f, 0f) { lathe(14, 0.10f, 0f, 0.10f, 0.05f, 0.10f, 0.05f, 0f, 0.05f) }; at(0f, -0.74f, 0f) { lathe(14, 0f, 0f, 0.10f, 0f, 0.10f, 0f, 0.10f, 0.05f) }
        ink(0xC9472E, BoaTex.PLASTER, 0.8f, 0.04f); dye = { _, y, _, c -> if (abs(((y + 0.695f) / 0.0544f) % 1f - 0.5f) > 0.38f) Loom.mul(c, 0.66f) else c }; val r = FloatArray(38); for (i in 0..18) { val t = i / 18f; r[i * 2] = 0.095f + 0.125f * max(0f, sn(PIF * t)).pow(0.6f) - (if (i % 2 == 0) 0.008f else 0f); r[i * 2 + 1] = -0.695f + 0.49f * t }; lathe(16, *r); dye = null
    }
    /** Le portail : deux poteaux, une traverse, un auvent de tuiles. Ouvert sur 2 de large, le long de x. */
    val gate = Kind("gate", farAt = 900f) {
        val w = 0x6E4C38; for (s in intArrayOf(-1, 1)) { ink(0x8A867E, BoaTex.ROCK, 1f, 0.05f); box(s * 1.05f, 0.06f, 0f, 0.24f, 0.14f, 0.24f, 0.04f); ink(w, BoaTex.WOOD, 1.1f, 0.10f); box(s * 1.05f, 1.35f, 0f, 0.13f, 1.30f, 0.13f, 0.02f); box(s * 1.05f, 0.95f, -0.62f, 0.09f, 0.90f, 0.09f, 0.02f); box(s * 1.05f, 1.55f, -0.32f, 0.045f, 0.07f, 0.34f, 0.01f); box(s * 1.05f, 2.52f, 0f, 0.09f, 0.08f, 0.78f, 0.015f) }
        ink(Loom.mul(w, 0.92f), BoaTex.WOOD, 1.2f, 0.10f); box(0f, 2.28f, 0f, 1.52f, 0.12f, 0.10f, 0.02f); box(0f, 2.06f, 0f, 1.0f, 0.045f, 0.06f, 0.01f); for (s in intArrayOf(-1, 1)) box(0f, 2.62f, s * 0.70f, 1.62f, 0.05f, 0.05f, 0.01f)
        for (s in intArrayOf(-1, 1)) { ink(Loom.mul(w, 0.8f), BoaTex.WOOD, 1f, 0.06f); at(0f, 2.84f, s * 0.46f, ax = s * 24f) { box(0f, 0f, 0f, 1.70f, 0.030f, 0.54f, 0.01f) }
            for (i in 0 until 14) { val x = -1.625f + i * 0.25f; ink(Loom.mul(0x55585E, 0.86f + 0.26f * rnd(i + s * 9, 5)), BoaTex.ROCK, 1.1f, 0.14f); tube(floatArrayOf(x, 3.13f, s * 0.03f, x, 2.95f, s * 0.44f, x, 2.71f, s * 0.98f), 6) { 0.074f }; if (i < 13) { ink(0x3F4146, BoaTex.ROCK, 1.1f, 0.10f); at(x + 0.125f, 2.915f, s * 0.48f, ax = s * 24f) { box(0f, 0f, 0f, 0.075f, 0.024f, 0.54f, 0.006f) } } } }
        ink(0x4E5056, BoaTex.ROCK, 1.1f, 0.12f); tube(floatArrayOf(-1.78f, 3.20f, 0f, 0f, 3.17f, 0f, 1.78f, 3.20f, 0f), 10) { 0.125f }; box(0f, 3.09f, 0f, 1.72f, 0.055f, 0.15f, 0.01f)
    }
    /** Un vantail : des planches, deux traverses, un anneau. Gonds à l'origine, il s'étend vers x. */
    val door = Kind("door", farAt = 900f) {
        val w = 0x7A5640; for (i in 0 until 5) { ink(Loom.mul(w, 0.80f + 0.34f * rnd(i, 3)), BoaTex.WOOD, 1.0f, 0.10f); box(0.095f + i * 0.184f, 1.04f, 0f, 0.089f, 0.93f, 0.030f, 0.008f, along = 1) }
        ink(Loom.mul(w, 0.70f), BoaTex.WOOD, 1f, 0.10f); for (y in floatArrayOf(0.34f, 1.04f, 1.74f)) for (s in intArrayOf(-1, 1)) box(0.46f, y, s * 0.045f, 0.46f, 0.055f, 0.020f, 0.006f); ink(0x2C2A28, BoaTex.ROCK, 1f, 0.35f); for (s in intArrayOf(-1, 1)) { for (y in floatArrayOf(0.34f, 1.04f, 1.74f)) for (x in floatArrayOf(0.12f, 0.46f, 0.80f)) at(x, y, s * 0.066f, ax = 90f * s) { lathe(7, 0f, -0.01f, 0.028f, -0.01f, 0.024f, 0.014f, 0f, 0.022f) } }
    }
    val pebble = Kind("pebble", farAt = 900f) { ink(0x8C857B, BoaTex.ROCK, 0.7f, 0.12f, tint = 1f); lathe(12, 0.02f, -0.04f, 0.09f, -0.02f, 0.105f, 0.02f, 0.08f, 0.055f, 0.03f, 0.075f, 0f, 0.078f, wob = 0.12f) }
    /** Buisson taillé, sombre, de l'autre côté du mur. */
    val bush = Kind("bush", farAt = 900f) { ink(0xFFFFFF, BoaTex.MOSS, 1.0f, 0.03f, tint = 1f); solid(-1.35f, -0.2f, -1.35f, 1.35f, 1.35f, 1.35f, 0.17f) { x, y, z -> val r = sqrt(x * x + y * y * 1.25f + z * z); max(r - 1.08f - 0.20f * (Garden.fbm(x * 2.2f + y, z * 2.2f - y, 33, 3) - 0.5f) - 0.09f * Garden.noise(x * 6f + y * 4f, z * 6f - y * 3f, 35), -y - 0.1f) } }

    /** Langue fourchue, le long de z, longue de 1. */
    val tongue = Kind("tongue", farAt = 900f) { ink(0x9C1F2C, BoaTex.PLASTER, 0.6f, 0.45f); tube(floatArrayOf(0f, 0f, -0.1f, 0f, 0.01f, 0.35f, 0f, 0f, 0.62f), 6, flat = 0.5f) { 0.050f - 0.010f * it }; for (s in intArrayOf(-1, 1)) tube(Loom.curve(6, 0f, 0f, 0.58f, s * 0.05f, 0f, 0.76f, s * 0.15f, 0.02f, 1.0f), 5, flat = 0.5f) { 0.036f * (1f - 0.75f * it) } }

    val ALL: List<Kind> by lazy { (rocks + listOf(leaf, tree, kaki, bridge, lantern, wall, tuft, pebble, bush, tongue, blade, spray, blossom, petal, cane, flame, paper, gate, door)).also { l -> l.forEachIndexed { i, k -> k.index = i } } }
    @Volatile var ready = false; private set
    @Synchronized fun build() { if (ready) return; val next = java.util.concurrent.atomic.AtomicInteger(); val l = ALL; List(3) { q -> Thread({ while (true) { val i = next.getAndIncrement(); if (i >= l.size) break; l[i].build() } }, "boa-props-$q").apply { priority = Thread.NORM_PRIORITY - 1; start() } }.forEach { it.join() }; BoaHead.build(); ready = true }
}

/** Un exemplaire planté pour de bon. */
internal class Planted(val kind: Kind, val ghost: Boolean, val a: FloatArray)

/** Le décor d'un jardin, planté une fois. [moss] : la nappe de mousse (position, normale, distance au bord). */
internal class BoaScene(val place: BoaPlace) {
    val garden = place.garden(); val field = SandField(garden); val plants = ArrayList<Planted>(); var moss: FloatArray; var mossIx: IntArray
    private fun q(o: FloatArray, ax: Float, ay: Float, az: Float, a: Float) { val s = sn(a / 2f); o[4] = ax * s; o[5] = ay * s; o[6] = az * s; o[7] = cs(a / 2f) }
    fun put(k: Kind, x: Float, y: Float, z: Float, s: Float, yaw: Float = 0f, tint: Int = 0xFFFFFF, stretch: Float = 1f, phase: Float = 0f, ghost: Boolean = false, rot: FloatArray? = null) {
        val o = FloatArray(12); o[0] = x; o[1] = y; o[2] = z; o[3] = s; if (rot != null) System.arraycopy(rot, 0, o, 4, 4) else q(o, 0f, 1f, 0f, yaw); o[8] = Float.fromBits(((tint shr 16) and 255) or (tint and 0xFF00) or ((tint and 255) shl 16) or (126 shl 24)); o[9] = stretch; o[10] = phase; plants.add(Planted(k, ghost, o))
    }
    /** Une feuille tournée n'importe comment, plutôt à plat ([flat] 1). */
    private fun leafy(x: Float, y: Float, z: Float, s: Float, i: Int, flat: Float, ghost: Boolean = false, reds: IntArray = REDS, kind: Kind = BoaProps.leaf) {
        val yaw = 6.28f * rnd(i, 11); val t = (1f - flat) * 1.5f * rnd(i, 12) + 0.06f; val ta = 6.28f * rnd(i, 13); val a = FloatArray(4); val cy = cs(yaw / 2f); val sy = sn(yaw / 2f); val ct = cs(t / 2f); val st = sn(t / 2f); val ux = cs(ta); val uz = sn(ta)
        // bascule (axe couché) après le tour sur elle-même
        a[0] = st * ux * cy - st * uz * sy; a[1] = ct * sy; a[2] = st * uz * cy + st * ux * sy; a[3] = ct * cy
        put(kind, x, y, z, s, tint = Loom.mul(reds[(rnd(i, 14) * reds.size).toInt()], 0.8f + 0.35f * rnd(i, 15)), phase = rnd(i, 16), ghost = ghost, rot = a)
    }

    /** Lumières posées au sol : place, portée, force. */
    val lamps = ArrayList<FloatArray>(); /** Lanternes de pierre allumées : place de la flamme. */ val flames = ArrayList<FloatArray>()
    /** Une touffe de bambous : les cannes autour du centre, penchées vers le dehors, et leurs bouquets de feuilles. */
    private fun canes(l: Lump, y: Float) {
        val n = 7 + (l.size * 4f).toInt(); val rot = FloatArray(4)
        for (i in 0 until n) { val a = i * 2.39996f + l.turn; val r = l.r * 0.86f * sqrt((i + 0.4f) / n); val sd = (l.turn * 100).toInt() + i * 7; val lean = 0.03f + 0.10f * r + 0.05f * rnd(sd, 61); val hi = (0.62f + 0.38f * rnd(sd, 62)) * l.size; val st = sn(lean / 2f); rot[0] = sn(a) * st; rot[1] = 0f; rot[2] = -cs(a) * st; rot[3] = cs(lean / 2f); val x = l.x + cs(a) * r; val z = l.z + sn(a) * r; val s = 0.78f + 0.34f * rnd(sd, 63)
            put(BoaProps.cane, x, y - 0.05f, z, s, tint = Loom.mix(0x66803A, 0xA6A44C, rnd(sd, 64) * rnd(sd, 65)), stretch = hi / s, phase = rnd(sd, 66), rot = rot); val h = 6f * hi
            for (k in 0 until 15) { val q = sd * 31 + k; val t = 0.40f + 0.62f * (k + rnd(q, 67)) / 15f; val b = 6.28f * rnd(q, 68); val o = (0.16f + 0.62f * rnd(q, 69)) * (1.15f - 0.5f * t); leafy(x + cs(a) * h * t * sn(lean) + cs(b) * o, y + h * t * cs(lean) - 0.12f, z + sn(a) * h * t * sn(lean) + sn(b) * o, 0.72f + 0.35f * rnd(q, 70), q, 0.62f, reds = GREENS, kind = BoaProps.spray) } }
    }

    /** Une couleur multipliée par une autre. */
    private fun tint(a: Int, b: Int): Int { var o = 0; for (k in 0..2) { val s = 16 - 8 * k; o = o or (((a shr s and 255) * (b shr s and 255) / 255) shl s) }; return o }
    init {
        val g = garden; val p0 = place; var id = 100
        for (l in g.lumps) { val y = max(0f, g.ground(l.x, l.z)); when (l.kind) {
            Lump.ROCK -> put(BoaProps.rocks[(l.turn * 7f).toInt() % 3], l.x, y - 0.06f, l.z, l.size, l.turn, Loom.mix(0xD8D6DA, 0xF4ECE2, rnd(id++, 2)))
            Lump.LANTERN -> { put(BoaProps.lantern, l.x, y - 0.03f, l.z, l.size, l.turn); if (p0.lit) { flames.add(floatArrayOf(l.x, y - 0.03f + 1.42f * l.size, l.z, l.turn)); lamps.add(floatArrayOf(l.x, l.z, 5.2f, 1f)) } }
            Lump.CANES -> canes(l, y)
            Lump.TRUNK -> { put(BoaProps.tree, l.x, y - 0.05f, l.z, l.size, l.turn); val b = BoaProps.BOUGHS
                if (p0.snow > 0f) for (i in 0 until b.size / 4) for (k in 0..2) { val a = k * 2.1f + i; val r = b[i * 4 + 3] * 0.62f; put(BoaProps.kaki, l.x + (b[i * 4] + cs(a) * r) * cs(l.turn) + (b[i * 4 + 2] + sn(a) * r) * sn(l.turn), y + b[i * 4 + 1] - 0.36f, l.z - (b[i * 4] + cs(a) * r) * sn(l.turn) + (b[i * 4 + 2] + sn(a) * r) * cs(l.turn), 0.62f, a) }
                p0.crown?.let { kind -> for (i in 0 until b.size / 4) { val n = (75 * p0.thick * b[i * 4 + 3] * b[i * 4 + 3]).toInt(); for (k in 0 until n) { val a = k * 2.39996f + i; val r = b[i * 4 + 3] * sqrt((k + 0.5f) / n) * (0.9f + 0.3f * rnd(id, 5)); val h = b[i * 4 + 1] + 0.34f * (rnd(id, 6) - 0.4f) - 0.16f * r * r; leafy(l.x + b[i * 4] + cs(a) * r, y + h, l.z + b[i * 4 + 2] + sn(a) * r, (0.50f + 0.22f * rnd(id, 7)) * p0.leafSize, id++, 0.72f, reds = p0.tints, kind = kind) } } } }
        } }
        if (g.bridge.isNotEmpty()) put(BoaProps.bridge, g.bridge[0], -0.02f, g.bridge[1], 1f, g.bridge[4])
        // l'ombre d'érables qu'on ne voit pas : seules leurs feuilles se posent sur le sable
        val veils = p0.crown ?: if (p0.snow > 0f) null else BoaProps.spray
        if (veils != null) for ((n, p) in arrayOf(floatArrayOf(0.6f, -6.2f, 2.3f), floatArrayOf(-7.2f, 0.2f, 1.7f), floatArrayOf(5.0f, 1.8f, 1.9f), floatArrayOf(-13.5f, 3.4f, 1.8f)).withIndex()) { val c = (30 * p[2]).toInt(); for (k in 0 until c) { val a = k * 2.39996f + n; val r = p[2] * sqrt((k + 0.5f) / c); leafy(p[0] + cs(a) * r * 1.4f, 5.2f + rnd(id, 5), p[1] + sn(a) * r * 0.8f, (0.72f + 0.3f * rnd(id, 7)) * (if (veils === BoaProps.spray) 1.25f else p0.leafSize), id++, 0.9f, ghost = true, kind = veils) }
            put(BoaProps.tongue, p[0] - p[2], 5.2f, p[1] - 0.4f, 1.6f * p[2], 1.35f, ghost = true) }
        // feuilles tombées : beaucoup sous l'arbre, quelques-unes au loin
        val heart = g.lumps.firstOrNull { it.kind == Lump.TRUNK } ?: g.lumps.first()
        p0.fall?.let { kind -> for (i in 0 until p0.litter) { val far = i % 5 == 0 || p0.crown == null; val a = 6.28f * rnd(i, 21); val r = if (far) 6f + 10f * rnd(i, 22) else 4.6f * sqrt(rnd(i, 22)); val x = (if (far) -1f else heart.x + 0.2f) + cs(a) * r * 1.2f; val z = (if (far) 0f else heart.z + 1.3f) + sn(a) * r * 0.9f; if (!g.free(x, z, 0.15f)) continue; leafy(x, max(0f, g.ground(x, z)) + 0.05f, z, (0.26f + 0.12f * rnd(i, 23)) * (if (kind === BoaProps.petal) 0.62f else if (kind === BoaProps.blade) 1.35f else 1f), 5000 + i, 0.92f, reds = if (kind === BoaProps.leaf && i % 9 == 0) BROWNS else p0.tints, kind = kind) } }
        // mousse : des touffes surtout au bord et au pied des pierres
        var n = 0; for (i in 0 until 6000) { val x = lerp(g.x0, g.x1, rnd(i, 31)); val z = lerp(g.z0, g.z1, rnd(i, 32)); val d = g.mossAt(x, z); if (d > -0.06f || !g.free(x, z, -0.05f)) continue; val near = g.lumps.minOf { abs(kotlin.math.hypot(x - it.x, z - it.z) - it.r) }; val w = (if (near < 0.35f) 0.75f else 0.10f) + (if (d > -0.4f) 0.30f else 0.05f); if (rnd(i, 33) > w || n > 900) continue; n++
            put(BoaProps.tuft, x, g.ground(x, z) - 0.02f, z, 0.62f + 0.6f * rnd(i, 34), 6.28f * rnd(i, 35), tint(Loom.mix(0x56602C, 0x8A8448, rnd(i, 36)), p0.moss), 0.8f + 0.5f * rnd(i, 37), rnd(i, 38)) }
        // petits cailloux échoués au bord
        for (i in 0 until 700) { val x = lerp(g.x0, g.x1, rnd(i, 41)); val z = lerp(g.z0, g.z1, rnd(i, 42)); val d = g.mossAt(x, z); if (d < -0.05f || d > 0.35f) continue; put(BoaProps.pebble, x, 0f, z, 0.35f + 0.9f * rnd(i, 43) * rnd(i, 44), 6.28f * rnd(i, 45), Loom.mix(0x9A9288, 0xE0D4C4, rnd(i, 46)), 0.7f + 0.5f * rnd(i, 47)) }
        // le mur, et la nuit verte derrière
        run { // le mur de devant est enfoncé : la tête du boa ne disparaît jamais derrière
            val n = kotlin.math.ceil((g.x1 - g.x0 + 0.6f) / 2f).toInt(); for (i in 0 until n) { val x = (g.x0 + g.x1) / 2f - n + 1f + 2f * i; if (abs(x - g.gate) > 0.5f) put(BoaProps.wall, x, 0f, g.z0 - 0.25f, 1f) else put(BoaProps.gate, g.gate, 0f, g.z0 - 0.25f, 1f); put(BoaProps.wall, x, -0.78f, g.z1 + 0.25f, 1f) }; var z = g.z0 + 0.5f; while (z < g.z1 + 0.6f) { put(BoaProps.wall, g.x0 - 0.25f, 0f, z, 1f, PIF / 2f); put(BoaProps.wall, g.x1 + 0.25f, 0f, z, 1f, PIF / 2f); z += 2f } }
        for (i in 0 until 130) { val u = i / 130f * 2f * ((g.x1 - g.x0) + (g.z1 - g.z0)); val w = g.x1 - g.x0; val h = g.z1 - g.z0; val o = 2.7f + 2.4f * rnd(i, 51); val (x, z) = when { u < w -> g.x0 + u to g.z0 - o; u < w + h -> g.x1 + o to g.z0 + u - w; u < 2 * w + h -> g.x1 - (u - w - h) to g.z1 + o; else -> g.x0 - o to g.z1 - (u - 2 * w - h) }; if (abs(x - g.gate) < 2.1f && z < 0f) continue
            put(BoaProps.bush, x, -0.1f, z, 0.95f + 0.75f * rnd(i, 52), 6.28f * rnd(i, 53), Loom.mix(p0.bushes[0], p0.bushes[1], rnd(i, 54)), 0.8f + 0.5f * rnd(i, 55)) }

        // ---- la nappe de mousse
        val c = 0.19f; val nx = ((g.ex1 - g.ex0) / c).toInt(); val nz = ((g.ez1 - g.ez0) / c).toInt(); val at = IntArray((nx + 1) * (nz + 1)) { -1 }; val d = FloatArray(at.size); var v = FloatArray(1 shl 16); var m = 0; var ix = IntArray(1 shl 16); var ni = 0
        fun edge(x: Float, z: Float) = min(g.mossAt(x, z), max(max(g.x0 - 0.1f - x, x - g.x1 - 0.1f), max(g.z0 - 0.1f - z, z - g.z1 - 0.1f)).let { if (it > 0f) -it - 0.3f else 9f }) + 0.16f * (Garden.fbm(x * 1.7f, z * 1.7f, 71, 3) - 0.5f) + 0.05f * (Garden.noise(x * 7f, z * 7f, 73) - 0.5f)
        fun height(x: Float, z: Float, e: Float) = if (e > 0f) -e * 0.9f else Garden.mound(e) + min(1f, -e * 2.5f) * (0.13f * (Garden.fbm(x * 1.5f, z * 1.5f, 77, 2) - 0.5f) + 0.05f * (Garden.noise(x * 5.5f, z * 5.5f, 79) - 0.3f))
        for (j in 0..nz) for (i in 0..nx) d[j * (nx + 1) + i] = edge(g.ex0 + i * c, g.ez0 + j * c)
        fun vert(i: Int, j: Int): Int { val k = j * (nx + 1) + i; if (at[k] >= 0) return at[k]; val x = g.ex0 + i * c; val z = g.ez0 + j * c; val e = 0.05f; if ((m + 1) * 7 > v.size) v = v.copyOf(v.size * 2); val o = m * 7; val y = height(x, z, d[k]); val gx = (height(x + e, z, edge(x + e, z)) - height(x - e, z, edge(x - e, z))) / (2 * e); val gz = (height(x, z + e, edge(x, z + e)) - height(x, z - e, edge(x, z - e))) / (2 * e); val l = sqrt(gx * gx + gz * gz + 1f)
            v[o] = x; v[o + 1] = y; v[o + 2] = z; v[o + 3] = -gx / l; v[o + 4] = 1f / l; v[o + 5] = -gz / l; v[o + 6] = d[k]; at[k] = m; return m++ }
        for (j in 0 until nz) for (i in 0 until nx) { val k = j * (nx + 1) + i; if (min(min(d[k], d[k + 1]), min(d[k + nx + 1], d[k + nx + 2])) > 0.02f) continue; val a = vert(i, j); val b = vert(i + 1, j); val e = vert(i + 1, j + 1); val f = vert(i, j + 1); if (ni + 6 > ix.size) ix = ix.copyOf(ix.size * 2); ix[ni++] = a; ix[ni++] = f; ix[ni++] = b; ix[ni++] = b; ix[ni++] = f; ix[ni++] = e }
        moss = v.copyOf(m * 7); mossIx = ix.copyOf(ni)
    }
    /** La nappe de mousse, teintée par endroits, avec l'ombre au pied des pierres. */
    val carpet: BMesh by lazy { val m = moss; val g = garden; Loom().apply { ink(0x6A6A2A, BoaTex.MOSS, 2f, 0.02f)
        for (i in 0 until m.size / 7) { val o = i * 7; val x = m[o]; val z = m[o + 2]; var ao = 1f; for (l in g.lumps) { val d = kotlin.math.hypot(x - l.x, z - l.z) - l.r * 0.92f; if (d < 1f) ao = min(ao, 0.42f + 0.58f * step01(-0.15f, 0.75f, d)) }; val a = Garden.fbm(x * 0.55f, z * 0.55f, 171, 3); val b = Garden.fbm(x * 1.4f, z * 1.4f, 173, 3); val e = -m[o + 6]
            var c = Loom.mix(0x4C5428, 0x665A32, step01(0.35f, 0.62f, a)); c = Loom.mix(c, 0x74723A, step01(0.55f, 0.75f, b) * 0.7f); c = Loom.mix(c, 0x563E2A, step01(0.45f, 0.25f, b) * 0.8f); c = Loom.mix(0x4A3826, c, step01(-0.02f, 0.16f, e)); c = tint(c, place.moss); v(x, m[o + 1], z, m[o + 3], m[o + 4], m[o + 5], x, z, ao, c) }
        val ix = mossIx; for (i in ix.indices step 3) tri(ix[i], ix[i + 1], ix[i + 2]) }.build() }
    /** La carte du sable, prête pour la carte graphique. */
    val halves: java.nio.ByteBuffer by lazy { java.nio.ByteBuffer.allocateDirect(field.v.size * 2).order(java.nio.ByteOrder.nativeOrder()).also { b -> for (a in field.v) b.putShort(half(a)); b.position(0) } }
    private fun half(f: Float): Short { val b = f.toRawBits(); val s = (b ushr 16) and 0x8000; val v = (b and 0x7fffffff) + 0x1000; if (v < 0x38800000) return s.toShort(); if (v >= 0x47800000) return (s or 0x7bff).toShort(); return (s or ((v - 0x38000000) ushr 13)).toShort() }
    /** Tout préparer d'avance, hors du fil de rendu. */
    fun warm(): BoaScene { carpet; halves; return this }
    companion object { val REDS = intArrayOf(0xC23A24, 0xA82A20, 0xD04A26, 0x8E2420, 0xB8331F, 0xD9642C); val BROWNS = intArrayOf(0x9A6A3A, 0x7E5430); val GREENS = intArrayOf(0x55703A, 0x4A6636, 0x6C7F42, 0x80884A, 0x5D7540) }
}
