package com.goodbrainrot.app.ui.arena

import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.drum
import com.goodbrainrot.app.ui.toy.mat
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = 6.2831853f

/** Tube souple à travers des points (x, y, z à la suite), rayon de [r0] à [r1], bouts ronds. */
internal fun MB.rope(p: FloatArray, r0: Float, r1: Float = r0, seg: Int = 12, sub: Int = 5) {
    val n = p.size / 3 - 1
    fun c(k: Int, i: Int, t: Float): Float {
        fun q(j: Int) = p[j.coerceIn(0, n) * 3 + k]
        val a = q(i - 1); val b = q(i); val d = q(i + 1); val e = q(i + 2)
        return 0.5f * (2f * b + (d - a) * t + (2f * a - 5f * b + 4f * d - e) * t * t + (3f * b - a - 3f * d + e) * t * t * t)
    }
    val rows = n * sub + 1; val cols = seg + 1
    val v = FloatArray(rows * cols * 3); val ref = FloatArray(v.size); val uv = FloatArray(rows * cols * 2)
    var ux = 0f; var uy = 0f; var uz = 1f
    for (i in 0 until rows) {
        val s = min(n - 1, i / sub); val t = i.toFloat() / sub - s; val e = 0.02f
        val x = c(0, s, t); val y = c(1, s, t); val z = c(2, s, t)
        var dx = c(0, s, t + e) - c(0, s, t - e); var dy = c(1, s, t + e) - c(1, s, t - e); var dz = c(2, s, t + e) - c(2, s, t - e)
        val l = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f); dx /= l; dy /= l; dz /= l
        if (i == 0 && abs(dz) > 0.9f) { ux = 1f; uz = 0f }
        // repère transporté le long du tube : pas de torsion
        val k = ux * dx + uy * dy + uz * dz; ux -= k * dx; uy -= k * dy; uz -= k * dz
        val m = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-6f); ux /= m; uy /= m; uz /= m
        val wx = dy * uz - dz * uy; val wy = dz * ux - dx * uz; val wz = dx * uy - dy * ux
        val r = r0 + (r1 - r0) * i / (rows - 1f)
        for (j in 0 until cols) { val a = j * TAU / seg; val o = (i * cols + j) * 3; val ca = cos(a); val sa = sin(a)
            ref[o] = ux * ca + wx * sa; ref[o + 1] = uy * ca + wy * sa; ref[o + 2] = uz * ca + wz * sa
            v[o] = x + ref[o] * r; v[o + 1] = y + ref[o + 1] * r; v[o + 2] = z + ref[o + 2] * r }
    }
    grid(rows, cols, v, uv, ref, null, true)
    pebble(p[0], p[1], p[2], r0, r0, r0, 8, seg, 2f); pebble(p[n * 3], p[n * 3 + 1], p[n * 3 + 2], r1, r1, r1, 8, seg, 2f)
}

/** Plaque bombée de contour quelconque dans le plan xy (cœur, étoile, feuille…) : [edge](angle 0..1) donne le bord. */
internal fun MB.puffy(thick: Float, seg: Int = 48, rings: Int = 7, edge: (Float) -> Pair<Float, Float>) {
    val rows = rings * 2 + 1; val cols = seg + 1
    val v = FloatArray(rows * cols * 3); val ref = FloatArray(v.size); val uv = FloatArray(rows * cols * 2)
    for (i in 0 until rows) { val a = PI.toFloat() * i / (rows - 1); val r = max(0f, sin(a)).pow(0.55f); val z = cos(a) * thick
        for (j in 0 until cols) { val (x, y) = edge(j.toFloat() / seg % 1f); val o = (i * cols + j) * 3; v[o] = x * r; v[o + 1] = y * r; v[o + 2] = z; ref[o] = x * r; ref[o + 1] = y * r; ref[o + 2] = z * 4f } }
    grid(rows, cols, v, uv, ref, null, true)
}
internal fun starEdge(r: Float, inner: Float = 0.52f): (Float) -> Pair<Float, Float> = { u -> val k = abs(((u * 5f) % 1f) - 0.5f) * 2f; val e = r * (inner + (1f - inner) * k.pow(1.25f)); val a = u * TAU + PI.toFloat() / 2f; cos(a) * e to sin(a) * e }
internal fun heartEdge(r: Float): (Float) -> Pair<Float, Float> = { u -> val a = u * TAU; val s = sin(a); r / 16f * 16f * s * s * s * 0.95f to r / 16f * (13f * cos(a) - 5f * cos(2 * a) - 2f * cos(3 * a) - cos(4 * a)) }

/** Un compagnon fabriqué : ses maillages, une fois pour toutes ; la posture vient de [Rig]. */
internal class Toon(val look: Buddy, val growth: Int, detail: Float = 1f) {
    private val c = COATS[look.coat]
    val main = rgb(c.main); val pale = rgb(c.pale); val pop = rgb(c.pop)
    val kind = look.kind
    /** Demi-dimensions de la tête, sa forme, et la place du visage. */
    val rx: Float; val ry: Float; val rz: Float; private val e: Float; private val taper: Float
    val eyeX: Float; val eyeY: Float; val eyeS: Float; val mouthY: Float
    val one = kind == Kind.CYCLO
    val body: SMesh; val head: SMesh; val ear: SMesh?; val crest: SMesh?; val hat: SMesh?; val foam: SMesh
    val ball: SMesh; val pupil: SMesh; val arc: SMesh; val squeeze: SMesh; val spiral: SMesh; val brow: SMesh
    val smile: SMesh; val open: SMesh; val ooh: SMesh; val hand: SMesh; val joint: SMesh; val foot: SMesh; val tail: SMesh?
    val limb: FloatArray get() = main
    val legCol: FloatArray

    /** Tous ses maillages (pour les envoyer d'avance). */
    val all: List<SMesh?> get() = listOf(body, head, ear, crest, hat, foam, ball, pupil, arc, squeeze, spiral, brow, smile, open, ooh, hand, joint, foot, tail)

    /** Surface de la tête devant (x, y). */
    fun surf(x: Float, y: Float): Float { val w = 1f - taper * (y / ry * 0.5f + 0.5f); val k = 1f - abs(x / (rx * w)).pow(e) - abs(y / ry).pow(e); return rz * w * max(0.02f, k).pow(1f / e) }

    init {
        when (kind) {
            Kind.DROP -> { rx = 0.46f; ry = 0.44f; rz = 0.42f; e = 2.1f; taper = 0.42f }
            Kind.PLATES -> { rx = 0.42f; ry = 0.37f; rz = 0.42f; e = 2.5f; taper = 0.05f }
            Kind.CYCLO -> { rx = 0.42f; ry = 0.42f; rz = 0.40f; e = 2.5f; taper = 0.06f }
            Kind.FLOP -> { rx = 0.41f; ry = 0.39f; rz = 0.39f; e = 2.25f; taper = 0.10f }
            Kind.CLOUD -> { rx = 0.38f; ry = 0.36f; rz = 0.37f; e = 2.2f; taper = 0f }
            Kind.ASTRO -> { rx = 0.47f; ry = 0.36f; rz = 0.39f; e = 2.4f; taper = -0.06f }
            Kind.PRANCE -> { rx = 0.44f; ry = 0.375f; rz = 0.39f; e = 2.3f; taper = 0.04f }
            else -> { rx = 0.445f; ry = 0.40f; rz = 0.40f; e = 2.25f; taper = 0.03f }
        }
        eyeS = if (one) 1.62f else if (kind == Kind.ASTRO) 1.12f else 1f; eyeX = if (one) 0f else if (kind == Kind.ASTRO) 0.19f else 0.165f
        eyeY = if (one) 0.07f else if (kind == Kind.DROP) -0.02f else 0.035f; mouthY = if (one) -0.165f else if (kind == Kind.DROP) -0.17f else -0.135f
        legCol = if (kind == Kind.SPROUT || kind == Kind.CREST) pop else main
        val b = MB(); fun n(k: Int) = max(8, (k * detail).toInt())
        fun take(block: () -> Unit): SMesh { b.clear(); block(); return b.build() }
        val white = floatArrayOf(1f, 1f, 1f); val ink = rgb(0x1B1420); val blush = rgb(0xFF6F7D); val gloss = 0.62f

        // ---- corps : petite poire au ventre clair ; une étoile, des pois ou des rayures selon l'espèce
        body = take {
            b.mat(gloss) { b.turned(floatArrayOf(0.09f, 0.11f, 0.20f, 0.36f, 0.52f, 0.67f, 0.79f, 0.84f), floatArrayOf(0f, 0.16f, 0.268f, 0.305f, 0.272f, 0.205f, 0.145f, 0f), n(44), n(36)) { u, v ->
                val z = sin(u * TAU); val x = cos(u * TAU); val y = 0.09f + v * 0.75f
                val belly = sstep(0.30f, 0.60f, z) * (1f - sstep(0.21f, 0.30f, abs(y - 0.38f)))
                b.paintMix(main, pale, belly, 0.55f + 0.45f * sstep(0.02f, 0.30f, v) * (1f - 0.5f * sstep(0.80f, 1f, v)))
                if (kind == Kind.PRANCE && z < 0.3f) { val s = sstep(0.55f, 0.8f, sin(y * 46f)); b.paintMix(floatArrayOf(b.cr, b.cg, b.cb), pop, s * 0.85f, b.ca) }
                if (kind == Kind.CYCLO) { val s = 1f - sstep(0.12f, 0.17f, sqrt(((u * 7f) % 1f - 0.5f).pow(2) + ((v * 4f + (u * 7f).toInt() * 0.5f) % 1f - 0.5f).pow(2)) * 0.5f); b.paintMix(floatArrayOf(b.cr, b.cg, b.cb), pop, s * (1f - belly), b.ca) }
                @Suppress("UNUSED_EXPRESSION") x } }
            if (kind == Kind.PLATES) b.mat(0.5f) { b.paint(pop); for ((y, s) in listOf(0.62f to 0.085f, 0.45f to 0.10f, 0.28f to 0.085f)) b.pebble(0f, y, -0.27f + (y - 0.45f) * 0.25f, 0.03f, s, s, 12, 14, 1.8f) }
            if (kind == Kind.ASTRO) b.mat(0.8f, 0.10f) { b.paint(rgb(0xFFD23F)); b.push(); b.translate(0f, 0.40f, 0.298f); b.rotate(-6f, 1f, 0f, 0f); b.puffy(0.018f, 40, 4, starEdge(0.10f)); b.pop() }
            // les grands ont une ceinture de champion, les très grands une médaille
            if (growth >= 3) b.mat(0.9f) { b.paint(rgb(0xF2F0FF)); b.push(); b.translate(0f, 0.245f, 0f); b.turned(floatArrayOf(-0.035f, -0.03f, 0f, 0.03f, 0.035f), floatArrayOf(0.28f, 0.302f, 0.312f, 0.312f, 0.28f), n(40), 10); b.pop()
                b.paint(rgb(0xFFC42E)); b.push(); b.translate(0f, 0.245f, 0.308f); b.puffy(0.03f, 40, 5, if (growth >= 4) starEdge(0.095f, 0.62f) else { u -> cos(u * TAU) * 0.075f to sin(u * TAU) * 0.06f }); b.pop() }
        }

        // ---- tête
        fun dist(x: Float, y: Float, z: Float, a: Float, p: Float, q: Float) = sqrt((x - a).pow(2) + (y - p).pow(2) + (z - q).pow(2))
        head = take {
            b.mat(gloss) { b.pebble(0f, 0f, 0f, rx, ry, rz, n(52), n(66), e, taper) { x, y, z ->
                var t = 0f; var col = pale
                when (kind) {
                    Kind.TUFT, Kind.FLOP -> t = 1f - sstep(0.38f, 0.50f, dist(x * 0.82f, y, z, 0f, -0.42f, 0.86f))
                    Kind.PRANCE -> { t = 1f - sstep(0.33f, 0.45f, dist(x * 0.8f, y, z, 0f, -0.44f, 0.86f)); if (t < 0.5f && y > 0.35f && z > -0.4f) { val s = sstep(0.45f, 0.75f, cos(x * 13f)); if (s > 0f) { t = s; col = pop } } }
                    Kind.PLATES -> t = sstep(-0.03f, 0.09f, -y - 0.22f) * sstep(0f, 0.2f, z)
                    Kind.CREST -> { val k = min(dist(abs(x), y, z, 0.36f, 0.08f, 0.88f), dist(x, y, z, 0f, -0.3f, 0.95f)); t = 1f - sstep(0.39f, 0.51f, k) }
                    Kind.CYCLO -> { val k = listOf(floatArrayOf(-0.72f, 0.45f, 0.5f), floatArrayOf(0.8f, 0.05f, 0.55f), floatArrayOf(0.45f, 0.82f, 0.2f), floatArrayOf(-0.85f, -0.2f, 0.2f)).minOf { dist(x, y, z, it[0], it[1], it[2]) }; t = 1f - sstep(0.11f, 0.22f, k); col = pop }
                    Kind.DROP -> { t = sstep(0.35f, 0.9f, y) * 0.55f }
                    Kind.ASTRO -> t = 1f - sstep(0.59f, 0.71f, dist(x * 0.78f, y * 1.0f, z, 0f, -0.08f, 0.94f))
                    else -> {}
                }
                b.paintMix(main, col, t, 1f - 0.32f * sstep(0.55f, 1f, -y))
                val k = 1f - sstep(0.06f, 0.20f, dist(abs(x), y, z, 0.68f, -0.24f, 0.68f))
                if (k > 0f) b.col(b.cr + (blush[0] - b.cr) * k * 0.7f, b.cg + (blush[1] - b.cg) * k * 0.7f, b.cb + (blush[2] - b.cb) * k * 0.7f, b.ca)
            } }
            // le nez, selon l'espèce
            when (kind) {
                Kind.TUFT, Kind.FLOP, Kind.PRANCE -> b.mat(0.95f) { b.paint(if (kind == Kind.TUFT) ink else rgb(0xF0506E)); b.pebble(0f, -0.055f, surf(0f, -0.055f) + 0.012f, 0.046f, 0.032f, 0.032f, 10, 14, 2.2f) }
                Kind.CREST -> b.mat(0.8f) { b.paint(rgb(0xFF9A2E)); b.push(); b.translate(0f, -0.045f, surf(0f, -0.05f) - 0.01f); b.rotate(98f, 1f, 0f, 0f); b.pebble(0f, 0.055f, 0f, 0.085f, 0.085f, 0.05f, 14, 18, 2f, 0.7f); b.pop() }
                Kind.PLATES -> b.mat(gloss) { b.paint(main); b.pebble(0f, -0.085f, 0.33f, 0.20f, 0.11f, 0.14f, 20, 26, 2.3f); b.paint(ink, 1.8f); for (s in intArrayOf(-1, 1)) b.pebble(s * 0.055f, -0.035f, 0.452f, 0.014f, 0.018f, 0.012f, 8, 10) }
                else -> {}
            }
            if (kind == Kind.CLOUD) b.mat(0.12f) { // toison : des boules tout autour du visage
                b.paint(white, 0.98f)
                for (k in 0 until 26) { val y = 1f - 2f * (k + 0.5f) / 26f; val r = sqrt(1f - y * y); val a = k * 2.39996f; val x = cos(a) * r; val z = sin(a) * r
                    if (z > 0.30f && y < 0.62f) continue
                    val s = 0.150f + 0.03f * sin(k * 2.1f); b.pebble(x * rx * 0.98f, y * ry * 1.02f, z * rz * 0.98f, s, s, s, n(12), n(14), 2f) }
            }
        }

        // ---- oreilles (droite ; attache à l'origine)
        fun flat(rx: Float, ry: Float, rz: Float, cy: Float, e: Float, tp: Float, inner: Float, k: Float = 1f) = take { b.mat(0.5f) { b.pebble(0f, cy, 0f, rx, ry, rz, n(24), n(28), e, tp) { x, y, z -> b.paintMix(main, if (kind == Kind.FLOP) pop else blush, sstep(0.30f, 0.48f, z) * (1f - sstep(inner, inner + 0.12f, sqrt(x * x + y * y * k))), 0.72f + 0.28f * sstep(-0.8f, 0f, y)) } } }
        ear = when (kind) {
            Kind.TUFT -> flat(0.15f, 0.15f, 0.075f, 0.09f, 2.1f, 0f, 0.60f)
            Kind.PRANCE -> flat(0.155f, 0.20f, 0.075f, 0.11f, 1.9f, 0.72f, 0.60f)
            Kind.FLOP -> flat(0.115f, 0.33f, 0.055f, 0.28f, 2.3f, -0.22f, 0.62f, 0.55f)
            Kind.CLOUD -> flat(0.075f, 0.14f, 0.05f, 0.11f, 2.1f, 0.2f, 0.55f)
            Kind.DROP -> take { b.mat(0.7f) { b.paint(pop); for (q in -1..1) { b.push(); b.rotate(q * 32f, 0f, 0f, 1f); b.pebble(0f, 0.12f - abs(q) * 0.02f, 0f, 0.045f, 0.13f - abs(q) * 0.025f, 0.03f, 14, 14, 2f); b.pop() } } }
            Kind.CYCLO -> take { b.mat(0.8f) { b.paint(rgb(0xFFF1D8)); b.rope(floatArrayOf(0f, -0.02f, 0f, 0.035f, 0.08f, 0f, 0.02f, 0.17f, 0f), 0.062f, 0.022f, 14, 6); b.paint(pop); b.pebble(0f, 0f, 0f, 0.075f, 0.03f, 0.075f, 10, 14) } }
            Kind.ASTRO -> take { b.mat(0.6f) { b.paint(main); b.rope(floatArrayOf(0f, -0.03f, 0f, 0.03f, 0.13f, 0f, 0.10f, 0.25f, 0.02f), 0.026f, 0.018f, 10, 6) }; b.mat(1f, 0.35f) { b.paint(rgb(0xFFD23F)); b.pebble(0.11f, 0.29f, 0.02f, 0.07f, 0.07f, 0.07f, 16, 18, 2f) } }
            else -> null
        }
        // ---- crête : houppette, pousse, plumes, plaques, goutte
        crest = when (kind) {
            Kind.TUFT -> take { b.mat(0.4f) { b.paint(main, 1.04f); for ((a, l) in listOf(-34f to 0.15f, -4f to 0.21f, 28f to 0.16f)) { b.push(); b.rotate(a, 0f, 0f, 1f); b.pebble(0f, l * 0.55f, 0f, 0.052f, l * 0.68f, 0.05f, 14, 14, 2f, 0.7f); b.pop() } } }
            Kind.SPROUT -> take { b.mat(0.5f) { b.paint(rgb(0x4FAE4A)); b.rope(floatArrayOf(0f, -0.04f, 0f, 0.01f, 0.08f, 0f, 0f, 0.17f, 0f), 0.028f, 0.02f, 10, 5); b.paint(rgb(0x6FCB52))
                for (s in intArrayOf(-1, 1)) { b.push(); b.translate(0f, 0.16f, 0f); b.rotate(-s * 62f, 0f, 0f, 1f); b.rotate(s * 14f, 0f, 1f, 0f); b.pebble(0f, 0.13f, 0f, 0.085f, 0.15f, 0.026f, 16, 18, 1.9f); b.pop() } } }
            Kind.CREST -> take { b.mat(0.45f) { for ((k, a) in floatArrayOf(-38f, 0f, 36f).withIndex()) { b.paint(if (k == 1) pop else main); b.push(); b.translate(0f, 0f, -0.02f * abs(k - 1)); b.rotate(a, 0f, 0f, 1f); b.pebble(0f, 0.13f, 0f, 0.062f, if (k == 1) 0.19f else 0.15f, 0.035f, 16, 16, 2.1f); b.pop() } } }
            Kind.PLATES -> take { b.mat(0.5f) { b.paint(pop); for ((a, s) in listOf(22f to 0.09f, -14f to 0.115f, -52f to 0.105f, -88f to 0.085f)) { val r = (PI.toFloat() / 180f) * a; b.pebble(0f, cos(r) * 0.40f - 0.37f, sin(r) * 0.42f, 0.03f, s, s, 14, 16, 1.8f) } } }
            Kind.DROP -> take { b.mat(gloss) { b.paintMix(main, pale, 0.55f); b.rope(floatArrayOf(0f, -0.12f, 0f, 0f, 0.03f, -0.01f, 0.05f, 0.14f, -0.02f, 0.13f, 0.17f, -0.02f, 0.13f, 0.10f, -0.01f), 0.15f, 0.028f, 18, 6) } }
            else -> null
        }
        tail = when (kind) {
            Kind.TUFT, Kind.SPROUT -> take { b.mat(0.5f) { b.paint(pop); b.pebble(0f, 0f, 0f, 0.105f, 0.105f, 0.105f, 16, 18, 2f) } }
            Kind.FLOP, Kind.CLOUD -> take { b.mat(0.15f) { b.paint(white); for (k in 0 until 7) { val a = k * TAU / 6f; val r = if (k == 6) 0f else 0.055f; b.pebble(cos(a) * r, sin(a) * r, if (k == 6) -0.05f else 0f, 0.07f, 0.07f, 0.07f, 10, 12, 2f) } } }
            Kind.CREST -> take { b.mat(0.45f) { for (k in -1..1) { b.paint(if (k == 0) pop else main); b.push(); b.rotate(k * 34f, 0f, 0f, 1f); b.rotate(-50f, 1f, 0f, 0f); b.pebble(0f, 0.12f, 0f, 0.05f, 0.14f, 0.03f, 12, 14); b.pop() } } }
            Kind.CYCLO -> take { b.mat(0.6f) { b.paint(pop); b.push(); b.pebble(0f, 0.04f, 0f, 0.085f, 0.12f, 0.05f, 16, 18, 1.7f, 0.5f); b.pop() } }
            Kind.PRANCE -> take { b.mat(0.45f) { b.paint(pop); b.pebble(0f, 0f, 0f, 0.075f, 0.11f, 0.075f, 14, 16, 2.1f, 0.3f) } }
            else -> null
        }

        // ---- le visage : yeux (chacun à son pivot), sourcils, bouches (pivot sur la lèvre du haut)
        ball = take { b.mat(1f) { b.paint(white); b.pebble(0f, 0f, 0f, 0.098f, 0.122f, 0.045f, n(18), n(24), 2.1f) } }
        pupil = take {
            b.mat(1f) { b.paint(ink); b.pebble(0f, 0f, 0f, 0.066f, 0.086f, 0.024f, n(16), n(22), 2.1f) }
            b.mat(1f, 0.5f) { b.paint(white); b.pebble(0.022f, 0.036f, 0.019f, 0.022f, 0.025f, 0.009f, 8, 12); b.pebble(-0.022f, -0.036f, 0.019f, 0.011f, 0.012f, 0.006f, 8, 10) }
        }
        fun line(p: FloatArray, r: Float) = take { b.mat(0.8f) { b.paint(ink); b.rope(p, r, r, 10, 5) } }
        arc = line(FloatArray(27) { i -> val a = PI.toFloat() * (0.06f + 0.88f * (i / 3) / 8f); when (i % 3) { 0 -> cos(a) * 0.082f; 1 -> sin(a) * 0.080f - 0.03f; else -> 0.012f + 0.02f * sin(a) } }, 0.019f)
        squeeze = line(floatArrayOf(0.065f, 0.065f, 0.0f, 0.0f, 0.032f, 0.016f, -0.06f, 0f, 0.02f, 0f, -0.032f, 0.016f, 0.065f, -0.065f, 0f), 0.019f)
        spiral = line(FloatArray(66) { i -> val k = (i / 3) / 21f; val a = k * TAU * 2.1f; val r = 0.012f + 0.082f * k; when (i % 3) { 0 -> cos(a) * r; 1 -> sin(a) * r; else -> 0.02f } }, 0.013f)
        brow = take { b.mat(0.5f) { b.paintMix(main, ink, 0.55f); b.rope(floatArrayOf(-0.075f, -0.008f, 0f, 0f, 0.012f, 0.012f, 0.075f, -0.008f, 0f), 0.022f, 0.022f, 10, 5) } }
        smile = line(FloatArray(27) { i -> val x = ((i / 3) / 8f - 0.5f) * 2f; when (i % 3) { 0 -> x * 0.085f; 1 -> -0.042f * (1f - x * x); else -> 0.004f - 0.012f * x * x } }, 0.0135f)
        /** Bouche : une plaque qui suit la tête ; haut presque droit, bas rond, langue au fond. */
        fun mouth(w: Float, h: Float, top: Float, teeth: Boolean) = take { b.mat(0.45f) {
            val rows = 7; val cols = 33; val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(p.size); val cl = FloatArray(rows * cols * 4)
            val dark = rgb(0x7E1B2E); val tongue = rgb(0xFF7487); val z0 = surf(0f, mouthY)
            for (i in 0 until rows) for (j in 0 until cols) { val r = i / (rows - 1f); val a = j * TAU / (cols - 1); val k = i * cols + j
                val x = cos(a) * w * r; val sy = sin(a); val y = (if (sy > 0f) sy * top else sy * h) * r
                p[k * 3] = x; p[k * 3 + 1] = y; p[k * 3 + 2] = surf(x, mouthY + y) - z0 + 0.014f - 0.016f * r.pow(6); ref[k * 3 + 2] = 1f; ref[k * 3] = x * 2f
                val t = 1f - sstep(0.75f, 0.95f, sqrt((x / (w * 0.72f)).pow(2) + ((y + h) / (h * 0.62f)).pow(2))); val th = if (teeth && r > 0.55f && sy > 0.05f && abs(x) < w * 0.75f) 1f else 0f
                for (q in 0..2) cl[k * 4 + q] = if (th > 0f) 1f else dark[q] * (1f - 0.35f * r.pow(8)) + (tongue[q] - dark[q]) * t; cl[k * 4 + 3] = 1f }
            b.grid(rows, cols, p, uv, ref, cl, true) } }
        open = mouth(if (one) 0.13f else 0.112f, 0.135f, 0.028f, true); ooh = mouth(0.055f, 0.075f, 0.055f, false)

        hand = take { b.mat(gloss) { b.paint(if (kind == Kind.CLOUD || kind == Kind.PRANCE) pale else main, 1.02f); b.pebble(0f, 0f, 0f, 0.092f, 0.088f, 0.092f, 14, 18) } }
        joint = take { b.mat(gloss) { b.paint(main); b.pebble(0f, 0f, 0f, 0.095f, 0.095f, 0.095f, 12, 16, 2f) } }      // l'épaule, ronde
        foot = take { b.mat(gloss) { b.paint(if (kind == Kind.TUFT || kind == Kind.PRANCE || kind == Kind.FLOP) pale else if (kind == Kind.CLOUD) main else pop, 1f, 0.85f); b.pebble(0f, 0.06f, 0.05f, 0.115f, 0.068f, 0.165f, 16, 22, 2.4f) } }

        hat = hatMesh(b, look.hat, pop); foam = foamMesh(b, look.foam)
    }

    private fun hatMesh(b: MB, h: Hat, pop: FloatArray): SMesh? {
        if (h == Hat.NONE) return null
        b.clear()
        val gold = rgb(0xFFC42E)
        when (h) {
            Hat.PARTY -> b.mat(0.6f) { b.turned(floatArrayOf(-0.03f, 0f, 0.10f, 0.22f, 0.34f), floatArrayOf(0.155f, 0.165f, 0.115f, 0.06f, 0.008f), 32, 30) { u, v -> b.paintMix(rgb(0x8E6CF0), rgb(0xFFE066), sstep(0.45f, 0.55f, sin((u * 3f + v * 2.2f) * TAU) * 0.5f + 0.5f)) }; b.paint(rgb(0xFF6F9F)); for (k in 0..5) { val a = k * TAU / 6f; b.pebble(cos(a) * 0.03f, 0.35f + (k % 2) * 0.03f, sin(a) * 0.03f, 0.04f, 0.04f, 0.04f, 8, 10) } }
            Hat.BOW -> b.mat(0.6f) { b.paint(rgb(0xFF4F7B)); for (s in intArrayOf(-1, 1)) { b.push(); b.translate(s * 0.125f, 0.05f, 0.05f); b.rotate(s * 16f, 0f, 0f, 1f); b.pebble(0f, 0f, 0f, 0.125f, 0.095f, 0.05f, 16, 20, 2.3f); b.pop() }; b.paint(rgb(0xD93264)); b.pebble(0f, 0.045f, 0.075f, 0.048f, 0.055f, 0.045f, 12, 14) }
            Hat.CAP -> b.mat(0.35f) { b.turned(floatArrayOf(-0.05f, 0f, 0.08f, 0.16f, 0.19f), floatArrayOf(0.285f, 0.29f, 0.25f, 0.13f, 0f), 40, 24) { u, _ -> val s = ((u * 6f).toInt()) % 2; b.paint(if (s == 0) rgb(0x2F7DE0) else rgb(0xF4F7FF)) }; b.paint(rgb(0x2F7DE0)); b.pebble(0f, 0.19f, 0f, 0.03f, 0.02f, 0.03f, 8, 10); b.push(); b.translate(0f, -0.03f, 0.30f); b.rotate(12f, 1f, 0f, 0f); b.pebble(0f, 0f, 0f, 0.20f, 0.018f, 0.16f, 12, 26, 2.3f); b.pop() }
            // lunettes : posées devant les yeux (repère du visage)
            Hat.GLASSES -> b.mat(0.9f) { b.paint(rgb(0xFF5A6E)); val r = if (one) 0.215f else 0.135f
                for (s in if (one) intArrayOf(0) else intArrayOf(-1, 1)) { b.push(); b.translate(s * eyeX, eyeY, surf(eyeX, eyeY) + 0.045f); b.rotate(s * 20f, 0f, 1f, 0f); b.rope(FloatArray(75) { i -> val a = (i / 3) / 24f * TAU; when (i % 3) { 0 -> cos(a) * r; 1 -> sin(a) * r * 1.08f; else -> 0f } }, 0.021f, 0.021f, 10, 2); b.pop() }
                for (s in intArrayOf(-1, 1)) b.rope(floatArrayOf(s * (eyeX + r * 0.96f), eyeY + 0.01f, surf(min(rx * 0.75f, eyeX + r * 0.9f), eyeY) + 0.03f, s * rx * 0.98f, eyeY + 0.02f, rz * 0.32f, s * rx * 1.02f, eyeY + 0.02f, -0.02f), 0.017f, 0.015f, 8, 4) }
            Hat.FLOWER -> b.mat(0.5f) { b.paint(rgb(0xFFFFFF)); for (k in 0 until 7) { b.push(); b.translate(0f, 0.06f, 0.08f); b.rotate(k * 360f / 7f, 0f, 0f, 1f); b.pebble(0f, 0.095f, 0f, 0.05f, 0.075f, 0.024f, 12, 14, 2f); b.pop() }; b.paint(rgb(0xFFB81F)); b.pebble(0f, 0.06f, 0.09f, 0.055f, 0.055f, 0.035f, 12, 14) }
            Hat.PHONES -> b.mat(0.8f) { b.paint(rgb(0x3C3550)); b.rope(FloatArray(39) { i -> val a = PI.toFloat() * (i / 3) / 12f; when (i % 3) { 0 -> cos(a) * (rx + 0.05f); 1 -> sin(a) * (ry + 0.06f) + 0.01f; else -> 0f } }, 0.032f, 0.032f, 12, 4); b.paint(rgb(0x2EC4C9)); for (s in intArrayOf(-1, 1)) b.pebble(s * (rx + 0.045f), 0f, 0f, 0.065f, 0.135f, 0.135f, 16, 20, 2.6f) }
            Hat.CROWN -> b.mat(1f) { b.paint(gold); val seg = 60; val rows = 5; val p = FloatArray(rows * (seg + 1) * 3); val ref = FloatArray(p.size); val uv = FloatArray(rows * (seg + 1) * 2)
                for (i in 0 until rows) for (j in 0..seg) { val u = j / seg.toFloat(); val a = u * TAU; val t = i / (rows - 1f); val hh = 0.10f + 0.12f * (1f - abs(((u * 6f) % 1f) - 0.5f) * 2f); val r = 0.21f + 0.03f * t; val o = (i * (seg + 1) + j) * 3; p[o] = cos(a) * r; p[o + 1] = -0.03f + hh * t; p[o + 2] = sin(a) * r; ref[o] = cos(a); ref[o + 2] = sin(a) }
                b.grid(rows, seg + 1, p, uv, ref, null, true)
                for (k in 0 until 6) { val a = (k + 0.5f) / 6f * TAU; b.paint(gold); b.pebble(cos(a) * 0.24f, 0.205f, sin(a) * 0.24f, 0.028f, 0.028f, 0.028f, 10, 12); b.paint(if (k % 2 == 0) rgb(0xFF4F6F) else rgb(0x3FB6F0)); b.pebble(cos(a) * 0.222f, 0.03f, sin(a) * 0.222f, 0.03f, 0.03f, 0.03f, 10, 12) }
                b.paint(rgb(0xD23A55)); b.pebble(0f, 0.02f, 0f, 0.19f, 0.09f, 0.19f, 12, 20) }
            Hat.WIZARD -> b.mat(0.3f) { val c = rgb(0x4B4FC9); b.paint(c); b.pebble(0f, -0.01f, 0f, 0.36f, 0.025f, 0.36f, 10, 36, 2.2f); b.rope(floatArrayOf(0f, 0f, 0f, 0f, 0.16f, -0.01f, 0.03f, 0.32f, -0.05f, 0.12f, 0.42f, -0.10f), 0.225f, 0.03f, 28, 7); b.paint(gold); b.push(); b.translate(0.0f, 0.14f, 0.185f); b.rotate(-22f, 1f, 0f, 0f); b.puffy(0.018f, 40, 4, starEdge(0.075f)); b.pop() }
            Hat.COOK -> b.mat(0.2f) { b.paint(floatArrayOf(1f, 1f, 1f)); b.drum(0f, -0.03f, 0f, 0.225f, 0.14f, 0.02f, 36); for (k in 0..6) { val a = k * TAU / 6f; val r = if (k == 6) 0f else 0.13f; b.pebble(cos(a) * r, 0.18f + (if (k == 6) 0.05f else 0f), sin(a) * r, 0.14f, 0.12f, 0.14f, 14, 16, 2f) } }
            else -> {}
        }
        return b.build()
    }

    companion object {
        /** La mousse, tenue par le manche : elle part vers le haut (+y) depuis la main. */
        fun foamMesh(b: MB, f: Foam): SMesh {
            b.clear()
            val dark = rgb(0x4A3A5C)
            fun grip(l: Float, r: Float = 0.03f) { b.mat(0.5f) { b.paint(dark); b.rope(floatArrayOf(0f, -0.10f, 0f, 0f, 0f, 0f, 0f, l, 0f), r, r, 12, 3) } }
            when (f) {
                Foam.NOODLE -> { grip(0.12f, 0.036f); b.mat(0.42f) { b.push(); b.translate(0f, 0.10f, 0f); b.turned(floatArrayOf(0f, 0.012f, 0.08f, 0.30f, 0.55f, 0.66f, 0.70f), floatArrayOf(0f, 0.075f, 0.094f, 0.108f, 0.122f, 0.105f, 0f), 30, 40) { _, v -> b.paintMix(rgb(0x2E8BEF), rgb(0xFFFFFF), sstep(0.42f, 0.5f, sin(v * 19f) * 0.5f + 0.02f)) }; b.pop() } }
                Foam.PILLOW -> { grip(0.10f, 0.036f); b.mat(0.18f) { b.push(); b.translate(0f, 0.42f, 0f); b.pebble(0f, 0f, 0f, 0.27f, 0.32f, 0.13f, 26, 40, 3.6f) { x, y, _ -> b.paintMix(rgb(0xFF86A8), rgb(0xFFF4F0), sstep(0.45f, 0.55f, sin((x + y) * 9f) * 0.5f + 0.5f)) }; b.paint(rgb(0xFFD23F)); for (x in intArrayOf(-1, 1)) for (y in intArrayOf(-1, 1)) b.pebble(x * 0.235f, y * 0.285f, 0f, 0.04f, 0.04f, 0.04f, 8, 10); b.pop() } }
                Foam.MALLET -> { b.mat(0.5f) { b.paint(rgb(0xFFD23F)); b.rope(floatArrayOf(0f, -0.10f, 0f, 0f, 0.2f, 0f, 0f, 0.5f, 0f), 0.036f, 0.036f, 12, 3) }
                    b.mat(0.5f) { b.push(); b.translate(0f, 0.56f, 0f); b.rotate(90f, 1f, 0f, 0f); b.turned(floatArrayOf(-0.25f, -0.24f, -0.15f, -0.13f, 0f, 0.13f, 0.15f, 0.24f, 0.25f), floatArrayOf(0f, 0.15f, 0.16f, 0.125f, 0.12f, 0.125f, 0.16f, 0.15f, 0f), 32, 48) { _, v -> b.paint(if (v < 0.24f || v > 0.76f) rgb(0xF0483E) else rgb(0xFFE9D2)) }; b.pop() } }
                Foam.HAND -> { grip(0.12f, 0.036f); b.mat(0.3f) { b.paint(rgb(0x3FC46B)); b.push(); b.translate(0f, 0.34f, 0f); b.pebble(0f, 0f, 0f, 0.19f, 0.20f, 0.085f, 20, 26, 2.8f)
                    for ((k, l) in floatArrayOf(0.17f, 0.22f, 0.21f, 0.16f).withIndex()) { val x = (k - 1.5f) * 0.098f; b.rope(floatArrayOf(x, 0.10f, 0f, x * 1.12f, 0.10f + l * 0.6f, 0f, x * 1.2f, 0.10f + l, 0f), 0.055f, 0.05f, 12, 3) }
                    b.rope(floatArrayOf(-0.14f, -0.06f, 0f, -0.23f, 0.0f, 0f, -0.27f, 0.09f, 0f), 0.052f, 0.048f, 12, 3); b.pop() } }
                Foam.LOLLY -> { b.mat(0.6f) { b.paint(rgb(0xFFF6EC)); b.rope(floatArrayOf(0f, -0.10f, 0f, 0f, 0.15f, 0f, 0f, 0.36f, 0f), 0.026f, 0.026f, 10, 3) }
                    b.mat(0.75f) { b.push(); b.translate(0f, 0.58f, 0f); b.pebble(0f, 0f, 0f, 0.25f, 0.25f, 0.08f, 40, 60, 2.4f) { x, y, z -> val r = sqrt(x * x + y * y); val a = kotlin.math.atan2(y, x) / TAU; b.paintMix(rgb(0xFF6FA5), rgb(0xFFFFFF), sstep(0.42f, 0.58f, sin((a * 3f + r * 1.4f * (if (z > 0f) 1f else -1f)) * TAU) * 0.5f + 0.5f)) }; b.pop() } }
                Foam.FISH -> b.mat(0.75f) { val c = rgb(0x39B7D8); val o = rgb(0xFF9A3D)
                    b.push(); b.pebble(0f, 0.40f, 0f, 0.15f, 0.33f, 0.095f, 34, 34, 2f) { x, y, z -> val s = sstep(0.5f, 0.75f, sin(y * 17f) * 0.5f + 0.5f) * sstep(0.35f, 0.25f, y); b.paintMix(c, floatArrayOf(1f, 1f, 1f), max(s * 0.45f, sstep(0.3f, 0.7f, -x) * 0.7f)); @Suppress("UNUSED_EXPRESSION") z }
                    b.paint(o); for (s in intArrayOf(-1, 1)) { b.push(); b.translate(0f, 0.08f, 0f); b.rotate(180f + s * 34f, 0f, 0f, 1f); b.pebble(0f, 0.09f, 0f, 0.06f, 0.13f, 0.03f, 14, 16, 2f); b.pop() }; b.pebble(0.15f, 0.42f, 0f, 0.07f, 0.12f, 0.025f, 14, 16)
                    for (s in intArrayOf(-1, 1)) { b.paint(floatArrayOf(1f, 1f, 1f)); b.pebble(-0.02f, 0.58f, s * 0.075f, 0.045f, 0.045f, 0.022f, 12, 14); b.paint(rgb(0x1B1420)); b.pebble(-0.02f, 0.59f, s * 0.092f, 0.024f, 0.026f, 0.012f, 10, 12) }; b.pop() }
            }
            return b.build()
        }
    }
}
