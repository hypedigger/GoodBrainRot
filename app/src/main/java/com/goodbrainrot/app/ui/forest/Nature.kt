package com.goodbrainrot.app.ui.forest

import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.SV
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Ce que l'on ramasse en forêt : fougère, pissenlit géant, champignon, grande feuille, pomme de pin, bâton moussu… et les
// outils pour tresser, plier et planter. Matières : voir ForestShaders.matter.
// ===========================================================================
internal const val SMOOTH = 0; internal const val WOOD = 1; internal const val STONE = 2; internal const val LEAF = 3; internal const val CLOTH = 4; internal const val BARK = 5; internal const val MOSS = 6; internal const val HIDE = 7
private const val TAU = 6.2831853f

/** Matière des sommets ajoutés par [block] : genre, brillance (0 mat … 0,9 humide), lueur. */
internal inline fun MB.wild(kind: Int, gloss: Float = 0.12f, glow: Float = 0f, block: () -> Unit) { val s = nv; block(); for (k in s until nv) { v[k * SV + 6] = kind + gloss.coerceIn(0.03f, 0.95f); v[k * SV + 7] = glow } }

/** Triangle isolé, normale donnée. */
internal fun MB.blade(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, cx: Float, cy: Float, cz: Float, nx: Float, ny: Float, nz: Float) { val a = vtx(ax, ay, az, nx, ny, nz, 0f, 0f); val b = vtx(bx, by, bz, nx, ny, nz, 0f, 0f); val c = vtx(cx, cy, cz, nx, ny, nz, 0f, 0f); tri(a, b, c) }

/** Nappe mince (feuille, pan d'étoffe) : [at](u, v) donne le point, u de 0 à 1 le long, v de -1 à 1 en travers. */
internal fun MB.sheet(rows: Int, cols: Int, ref: FloatArray, at: (Float, Float, FloatArray) -> Unit, color: ((Float, Float) -> Unit)? = null) {
    val p = FloatArray(rows * cols * 3); val r = FloatArray(p.size); val uv = FloatArray(rows * cols * 2); val cl = if (color != null) FloatArray(rows * cols * 4) else null; val q = FloatArray(3)
    for (i in 0 until rows) for (j in 0 until cols) { val u = i / (rows - 1f); val w = j / (cols - 1f) * 2f - 1f; val k = i * cols + j; at(u, w, q); for (c in 0..2) { p[k * 3 + c] = q[c]; r[k * 3 + c] = ref[c] }
        if (cl != null) { color!!(u, w); cl[k * 4] = cr; cl[k * 4 + 1] = cg; cl[k * 4 + 2] = cb; cl[k * 4 + 3] = ca } }
    grid(rows, cols, p, uv, r, cl, false)
}

/**
 * Fronde de fougère dans le plan xy, tige à l'origine, longue de [len], arquée vers -z et vers x ([bow], [side]) ; [pairs] paires de
 * folioles, chacune dentée de [teeth] lobes.
 */
internal fun MB.frond(len: Float, wide: Float, pairs: Int, teeth: Int, bow: Float, side: Float, light: FloatArray, dark: FloatArray, bare: Float = 0.18f, stem: Float = 0.011f, seed: Int = 1, fat: Float = 0.24f) {
    fun cx(t: Float): Float = side * t * t * len
    fun cy(t: Float): Float = t * len * (1f - 0.18f * abs(side) * t)
    fun cz(t: Float): Float = -bow * t * t * len
    val pts = 7; wild(LEAF, 0.15f) { paintMix(dark, light, 0.75f); rope(FloatArray(pts * 3) { i -> val t = (i / 3) / (pts - 1f); when (i % 3) { 0 -> cx(t); 1 -> cy(t); else -> cz(t) } }, stem, stem * 0.18f, 6, 3) }
    wild(LEAF, 0.18f) {
        for (k in 0 until pairs) for (s in intArrayOf(-1, 1)) {
            val t = bare + (1f - bare) * (k + (if (s > 0) 0.45f else 0f)) / pairs; val q = (t - bare) / (1f - bare); val l = wide * (sstep(-0.10f, 0.24f, q) * (1f - q).pow(0.78f) + 0.02f) * (0.94f + 0.12f * SN.hash(k, s, seed)); if (l < 0.006f) continue
            val e = 0.012f; val tx = cx(t + e) - cx(t - e); val ty = cy(t + e) - cy(t - e); val tz = cz(t + e) - cz(t - e); val tl = sqrt(tx * tx + ty * ty + tz * tz); val ax = tx / tl; val ay = ty / tl; val az = tz / tl
            // la foliole part de côté, un peu vers la pointe, et retombe
            val up = 0.34f + 0.30f * q; var dx = s * ay + ax * up; var dy = -s * ax + ay * up; var dz = az * up + 0.10f; val dl = sqrt(dx * dx + dy * dy + dz * dz); dx /= dl; dy /= dl; dz /= dl
            val w = l * fat * (1f - 0.25f * q); val n0 = teeth; val droop = 0.20f * l; val m0 = nv
            for (i in 0..n0 * 2) { val u = i / (n0 * 2f); val x = cx(t) + dx * l * u; val y = cy(t) + dy * l * u; val z = cz(t) + dz * l * u - droop * u * u + 0.004f; val ww = w * (1f - u).pow(0.70f) * (if (i % 2 == 1) 1f else 0.60f) + 0.0008f
                // en travers de la foliole
                var px = -dy; var py = dx; val pl = sqrt(px * px + py * py); px /= pl; py /= pl; val f = if (i % 2 == 1) 0.16f * w else 0f
                paintMix(light, dark, 0.15f + 0.35f * u, 1f); vtx(x, y, z, 0f, 0.1f, 1f, 0f, 0f)
                for (c in intArrayOf(-1, 1)) { paintMix(light, dark, 0.35f + 0.55f * u + 0.10f * SN.hash(k, i, seed), 0.92f); vtx(x + c * px * ww + dx * f, y + c * py * ww + dy * f, z - 0.25f * ww, c * px * 0.45f, c * py * 0.45f, 0.9f, 0f, 0f) } }
            for (i in 0 until n0 * 2) { val a = m0 + i * 3; tri(a, a + 3, a + 1); tri(a + 1, a + 3, a + 4); tri(a, a + 2, a + 3); tri(a + 2, a + 5, a + 3) }
        }
    }
}

/** Boule de pissenlit : un cœur brun et des aigrettes de poils blancs. */
internal fun MB.puffball(x: Float, y: Float, z: Float, r: Float, seeds: Int, hairs: Int) {
    wild(SMOOTH, 0.05f) { paint(rgb(0x6B4A2E)); pebble(x, y, z, r * 0.17f, r * 0.17f, r * 0.17f, 8, 10) }
    wild(SMOOTH, 0.0f, 0.045f) {
        for (i in 0 until seeds) { val h = 1f - 2f * (i + 0.5f) / seeds; val q = sqrt(1f - h * h); val a = i * 2.39996f; val dx = cos(a) * q; val dy = h; val dz = sin(a) * q; if (h < -0.93f) continue
            var ux = -dz; var uz = dx; val ul = sqrt(ux * ux + uz * uz).coerceAtLeast(1e-4f); ux /= ul; uz /= ul; val vx = dy * uz; val vy = dz * ux - dx * uz; val vz = -dy * ux
            val r0 = r * (0.62f + 0.10f * SN.hash(i, 1, 3)); val w = r * 0.007f
            paint(rgb(0xB9A98E)); blade(x + dx * r * 0.12f + ux * w, y + dy * r * 0.12f, z + dz * r * 0.12f + uz * w, x + dx * r * 0.12f - ux * w, y + dy * r * 0.12f, z + dz * r * 0.12f - uz * w, x + dx * r0, y + dy * r0, z + dz * r0, dx, dy, dz)
            for (k in 0 until hairs) { val b = k * TAU / hairs + SN.hash(i, k, 9); val sp = r * (0.17f + 0.05f * SN.hash(k, i, 4)); val ca = cos(b); val sa = sin(b); val ox = (ux * ca + vx * sa); val oy = vy * sa; val oz = (uz * ca + vz * sa); val rr = r * (0.94f + 0.08f * SN.hash(i, k, 6)); val tx = x + dx * rr + ox * sp; val ty = y + dy * rr + oy * sp; val tz = z + dz * rr + oz * sp
                val sx = (ux * -sa + vx * ca) * w * 1.25f; val sy = vy * ca * w * 1.25f; val sz = (uz * -sa + vz * ca) * w * 1.25f
                paint(floatArrayOf(1f, 0.99f, 0.96f)); val m = nv; vtx(x + dx * r0, y + dy * r0, z + dz * r0, dx, dy, dz, 0f, 0f); vtx(tx + sx, ty + sy, tz + sz, dx, dy, dz, 0f, 0f); vtx(tx - sx, ty - sy, tz - sz, dx, dy, dz, 0f, 0f); tri(m, m + 1, m + 2) } }
    }
}

/** Champignon posé à l'origine : pied, lamelles, chapeau. */
/** Petite feuille du décor : la même que [MB.leaf], en douze triangles. */
internal fun MB.leaflet(len: Float, width: Float, fold: Float, curl: Float) {
    val ws = floatArrayOf(0.08f, 0.86f, 0.80f, 0f); val p = FloatArray(36); val ref = FloatArray(36) { if (it % 3 == 2) 1f else 0f }
    for (i in 0..3) for (j in 0..2) { val t = floatArrayOf(0f, 0.28f, 0.68f, 1f)[i]; val s = j - 1f; val k = (i * 3 + j) * 3; p[k] = s * width * ws[i]; p[k + 1] = t * len; p[k + 2] = abs(s) * width * ws[i] * fold - curl * t * t * len }
    grid(4, 3, p, FloatArray(24), ref, null, false)
}
/** Un champignon ; [seg] sous 20 : un petit du décor, à peu de facettes. */
internal fun MB.shroom(h: Float, r: Float, cap: FloatArray, dots: Boolean, seg: Int = 32, stem: Float = 1f) {
    val pale = rgb(0xE9DBC2)
    wild(WOOD, 0.05f) { paint(pale, 0.96f); turned(floatArrayOf(0f, h * 0.05f, h * 0.35f, h * 0.7f, h), floatArrayOf(r * 0.10f * stem, r * 0.34f * stem, r * 0.27f * stem, r * 0.22f * (0.4f + 0.6f * stem), r * 0.25f), max(8, seg / 2), if (seg < 20) 5 else 12) }
    push(); translate(0f, h * 0.88f, 0f)
    wild(SMOOTH, 0.05f) { lathe(floatArrayOf(r * 0.20f, r * 0.06f, r * 0.02f, 0f), floatArrayOf(r * 0.2f, r * 0.55f, r * 0.8f, r * 0.96f), seg * (if (seg < 20) 2 else 3), null, { u, _ -> val g = 0.5f + 0.5f * cos(u * TAU * seg * 0.75f); paint(pale, 0.55f + 0.30f * g, 0.65f) }) }
    wild(CLOTH, 0.03f) { turned(floatArrayOf(0f, r * 0.03f, r * 0.16f, r * 0.40f, r * 0.58f, r * 0.64f), floatArrayOf(r * 0.95f, r, r * 0.97f, r * 0.72f, r * 0.36f, 0f), seg, if (seg < 20) 8 else 18) { u, v -> paintMix(cap, pale, 0.35f * sstep(0.10f, 0f, v)); paint(floatArrayOf(cr, cg, cb), 0.86f + 0.22f * SN.vn(u * 9f, v * 5f, 3, 9)) } }
    if (dots) wild(SMOOTH, 0.05f) { paint(rgb(0xF3E7D2)); for (i in 0 until 13) { val a = i * 2.4f; val q = sqrt((i + 0.6f) / 13f) * 0.86f; val y = r * 0.64f * sqrt(max(0f, 1f - q * q * 0.98f)); val s = r * (0.075f + 0.05f * SN.hash(i, 3, 3)); pebble(cos(a) * q * r * 0.98f, y * 0.99f, sin(a) * q * r * 0.98f, s, s * 0.45f, s, if (seg < 20) 4 else 6, if (seg < 20) 6 else 9) } }
    pop()
}

/** Feuille plate de contour quelconque, creusée et nervurée ; pétiole à l'origine, vers +y. [edge](angle 0 = pointe) donne le rayon autour de ([0, cy]). */
internal fun MB.blot(cy: Float, seg: Int, rings: Int, cup: Float, light: FloatArray, dark: FloatArray, vein: FloatArray, veins: FloatArray, edge: (Float) -> Float) {
    val p = FloatArray(rings * (seg + 1) * 3); val ref = FloatArray(p.size); val cl = FloatArray(rings * (seg + 1) * 4)
    for (i in 0 until rings) for (j in 0..seg) { val a = (j % seg) * TAU / seg - PI.toFloat(); val q = i / (rings - 1f); val r = edge(a) * q; val k = i * (seg + 1) + j; val x = sin(a) * r; val y = cos(a) * r
        var near = 9f; for (w in veins) { var d = a - w; if (d > PI) d -= TAU; if (d < -PI) d += TAU; near = minOf(near, abs(d) * r + (if (cos(d) < 0f) 9f else 0f)) }
        val nv0 = sstep(0.011f * (1.2f - q), 0.002f, near); val pleat = sstep(0f, 0.05f, near)
        p[k * 3] = x; p[k * 3 + 1] = cy + y; p[k * 3 + 2] = -cup * r * r * 3.2f + 0.014f * pleat; ref[k * 3 + 2] = 1f
        paintMix(light, dark, 0.25f * q + 0.5f * SN.vn(x * 14f + 5f, y * 14f + 5f, 5) * q); val c0 = floatArrayOf(cr, cg, cb); paintMix(c0, vein, nv0 * 0.7f); cl[k * 4] = cr; cl[k * 4 + 1] = cg; cl[k * 4 + 2] = cb; cl[k * 4 + 3] = 1f }
    grid(rings, seg + 1, p, FloatArray(rings * (seg + 1) * 2), ref, cl, true)
}

/** Ce que l'on tient à la main, du manche (origine) vers +y : quatre os le font ployer. */
internal class Weapon(val mesh: PeltMesh, val len: Float, val soft: Float, val flat: Boolean, /** Ce qui cache la vue : à partir de quelle hauteur, et sur quelle demi-largeur. */ val from: Float, val wide: Float) {
    companion object {
        private val done = HashMap<Foam, Weapon>()
        /** Os k : attache à la hauteur k * len / 4. */
        fun of(f: Foam): Weapon = synchronized(done) { done.getOrPut(f) { make(f) } }
        private fun make(f: Foam): Weapon {
            val b = MB(); var len = 1f; var soft = 0.3f; var flat = false
            when (f) {
                Foam.NOODLE -> { len = 1.12f; soft = 1f; flat = true; b.push(); b.translate(0f, -0.16f, 0f); b.frond(1.28f, 0.37f, 14, 8, 0.12f, 0.26f, rgb(0x86B23C), rgb(0x3F7230), 0.24f, 0.015f, 1, 0.205f); b.pop() }
                Foam.PILLOW -> { len = 1.0f; soft = 0.65f; b.wild(LEAF, 0.3f) { b.paint(rgb(0x9CC552)); b.rope(floatArrayOf(-0.01f, -0.20f, 0f, 0f, 0f, 0f, 0.012f, 0.35f, 0f, 0f, 0.80f, 0f), 0.017f, 0.014f, 9, 5) }; b.puffball(0f, 0.86f, 0f, 0.235f, 230, 9) }
                Foam.MALLET -> { len = 0.85f; soft = 0.10f; b.push(); b.translate(0f, -0.16f, 0f); b.shroom(0.80f, 0.27f, rgb(0x9E4A26), true, 40, 0.52f); b.pop() }
                Foam.HAND -> { len = 1.09f; soft = 0.75f; flat = true; b.wild(LEAF, 0.2f) { b.paint(rgb(0xB98A4A)); b.rope(floatArrayOf(0f, -0.18f, 0f, 0f, 0.1f, 0f, 0f, 0.56f, 0f), 0.015f, 0.011f, 8, 4) }
                    val tips = floatArrayOf(0f, 0.95f, -0.95f, 1.85f, -1.85f); b.wild(LEAF, 0.22f) { b.blot(0.62f, 110, 12, 0.35f, rgb(0xD08A30), rgb(0xA84A22), rgb(0xEBC070), tips) { a -> var r = 0.13f; for ((i, w) in tips.withIndex()) { val d = abs(a - w); r = max(r, (if (i == 0) 0.44f else if (i < 3) 0.38f else 0.25f) * max(0f, 1f - (d / 0.52f).pow(0.95f)).pow(0.85f) + 0.12f) }; r * (1f + 0.10f * abs(((a * 7.2f + 50f) % 1f) - 0.5f)) } } }
                Foam.LOLLY -> { len = 0.85f; soft = 0.10f; b.wild(BARK, 0.02f) { b.paint(rgb(0x8A6A4C)); b.rope(floatArrayOf(-0.015f, -0.18f, 0f, 0f, 0f, 0f, 0.01f, 0.25f, 0f, 0f, 0.45f, 0f), 0.022f, 0.017f, 9, 4) }; b.push(); b.translate(0f, 0.40f, 0f); b.cone(0.46f, 0.165f); b.pop() }
                Foam.FISH -> { len = 0.95f; soft = 0.06f; b.wild(BARK, 0.02f) { b.paint(rgb(0x8C6C50)); b.rope(floatArrayOf(0.01f, -0.20f, 0f, 0f, 0f, 0f, -0.03f, 0.30f, 0.01f, 0.02f, 0.62f, 0f, -0.01f, 0.95f, 0f), 0.036f, 0.055f, 12, 7); b.rope(floatArrayOf(0f, 0.52f, 0f, 0.10f, 0.64f, 0.02f, 0.13f, 0.74f, 0.02f), 0.030f, 0.015f, 9, 5) }
                    // un manchon de mousse : des coussinets plats qui se chevauchent d'un seul côté, plus clairsemés vers les bords
                    b.wild(MOSS, 0f) { for (i in 0 until 58) { val t = i / 57f; val y = 0.34f + 0.60f * t; val a = 0.9f + 1.5f * sin(i * 2.39996f) * (0.55f + 0.45f * sin(t * 9f)); val s = 0.75f + 0.55f * SN.hash(i, 4, 2)
                        b.paint(rgb(0x5C7630), 0.72f + 0.45f * SN.hash(i, 2, 2)); b.push(); b.translate(if (y > 0.5f) 0.006f else -0.014f, y, 0f); b.rotate(-Math.toDegrees(a.toDouble()).toFloat(), 0f, 1f, 0f); b.pebble(0.043f, 0f, 0f, 0.016f * s, 0.040f * s, 0.030f * s, 6, 9); b.pop() } }
                    for (s in intArrayOf(-1, 1)) { b.push(); b.translate(0.13f, 0.74f, 0.02f); b.rotate(-s * 48f, 0f, 0f, 1f); b.wild(LEAF, 0.2f) { b.paint(rgb(0x9CCB4B)); b.leaf(0.15f, 0.042f, 0.3f, 0.25f) }; b.pop() }; b.push(); b.translate(-0.045f, 0.60f, 0.025f); b.rotate(58f, 0f, 0f, 1f); b.shroom(0.09f, 0.045f, rgb(0xD88A3C), false, 14); b.pop() }
            }
            val k = PeltMaker(); k.add(b, 0) { _, y, _, w -> val t = (y / len * 4f).coerceIn(0f, 3f); val i = t.toInt().coerceAtMost(2); val q = t - i; w[0] = i.toFloat(); w[1] = i + 1f; w[2] = 0f; w[4] = 1f - q; w[5] = q; w[6] = 0f }
            val (from, wide) = when (f) { Foam.NOODLE -> 0.10f to 0.20f; Foam.PILLOW -> 0.80f to 0.24f; Foam.MALLET -> 0.62f to 0.26f; Foam.HAND -> 0.40f to 0.32f; Foam.LOLLY -> 0.50f to 0.17f; Foam.FISH -> 0.30f to 0.10f }
            return Weapon(k.build(), len, soft, flat, from, wide)
        }
    }
}

/** Pomme de pin : des écailles de bois en spirale, l'attache en bas. */
internal fun MB.cone(h: Float, r: Float) {
    wild(WOOD, 0.05f) { paint(rgb(0x5E3E27)); pebble(0f, h * 0.48f, 0f, r * 0.72f, h * 0.48f, r * 0.72f, 10, 14) }
    wild(WOOD, 0.12f) { val n = 92; for (i in 0 until n) { val t = (i + 0.5f) / n; val a = i * 2.39996f * 57.29578f; val q = r * (sin(PI.toFloat() * (0.10f + 0.86f * t.pow(0.80f)))).pow(0.8f)
        push(); translate(0f, h * (0.05f + 0.90f * t), 0f); rotate(a, 0f, 1f, 0f); translate(0f, 0f, q * 0.80f); rotate(-34f - 34f * t, 1f, 0f, 0f); val s = 0.35f + 0.65f * sin(PI.toFloat() * (0.2f + 0.7f * t))
        pebble(0f, 0f, r * 0.10f, r * 0.24f * s, r * 0.070f, r * 0.30f * s, 6, 10, 2.4f) { _, _, z -> paintMix(rgb(0x6E472B), rgb(0xC79A66), sstep(0.2f, 0.95f, z), 0.6f + 0.4f * sstep(-0.5f, 0.6f, z)) }; pop() } }
}
