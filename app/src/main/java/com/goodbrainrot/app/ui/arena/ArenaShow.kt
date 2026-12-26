package com.goodbrainrot.app.ui.arena

import com.goodbrainrot.app.ui.forest.*
import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.ToyLight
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
import kotlin.math.sin

private const val TAU = 6.2831853f
private const val PIF = 3.1415927f
/** Combien de temps on reste bonhomme de neige. */
private const val THAW = 0.80f
/** Matière d'un tuyau souple (voir ForestShaders : genre négatif). */
private const val SKIN_SMOOTH = -1f - SMOOTH; private const val SKIN_HIDE = -1f - HIDE

/**
 * Les numéros : un par pouvoir, chacun avec ses accessoires géants. [draw] est appelé à chaque image après la posture ordinaire ;
 * il corrige celle des deux compagnons et pose les accessoires. [held] : ce que fait celui qui en subit la suite.
 */
internal class ArenaShow(private val g: ArenaScene) {
    private val mesh = HashMap<String, SMesh>()
    private var b0: MB? = null
    /** Recul de la caméra et pénombre demandés par le numéro. */
    var wide = 1f; private set
    var dim = 0f; private set
    /** Hauteur à garder dans l'image pendant le numéro (0 : cadrage ordinaire) : géant, dino, fleur, lune… ne sont jamais coupés. */
    var tall = 0f; private set
    private var pt = 0f; private var t = 0f; private var cast: Fighter? = null; private var power = Power.START; private var level = 1
    private var glade = 0f
    private val twins = arrayOf(Rig(-1), Rig(-1)); private val twinsR = arrayOf(Rig(1), Rig(1))
    private val m = FloatArray(16)
    private val rainbow = listOf(0xC9493C, 0xDB8A34, 0xE2BC48, 0x74A344, 0x4B86B4, 0x7E64AC).map { rgb(it.toLong()) }

    fun reset() { cast = null; wide = 1f; dim = 0f; glade = 0f; tall = 0f }
    fun start(s: ArenaSim, f: Fighter) { cast = f; power = f.cast; level = f.castLevel; pt = 0f; t = 0f; @Suppress("UNUSED_EXPRESSION") s }

    // ================================================================== accessoires
    fun build(b: MB) { b0 = b; prepare(listOf(Power.START)) }
    private fun make(k: String, block: MB.() -> Unit) { if (k in mesh) return; val b = b0!!; b.clear(); b.block(); mesh[k] = b.build().also { g.warm(listOf(it)) } }
    /** Cerceau de sarments tressés, garni de feuilles [c] ; [sides] : 0 rond, 4 carré, 3 triangle. */
    private fun hoopOf(r: Float, q: Float, sides: Int, c: FloatArray): MB.() -> Unit = {
        val n = if (sides == 0) 48 else sides * 12
        fun at(k: Int, o: FloatArray) { val i = k % n; if (sides == 0) { o[0] = cos(i * TAU / n) * r; o[1] = sin(i * TAU / n) * r } else { val e = n / sides; val j = i / e; val f = (i % e) / e.toFloat(); val a = (j + 0.5f) * TAU / sides - PIF / 2f; val b = a + TAU / sides; o[0] = (cos(a) + (cos(b) - cos(a)) * f) * r * 1.2f; o[1] = (sin(a) + (sin(b) - sin(a)) * f) * r * 1.2f } }
        val o = FloatArray(2)
        for (w in 0..2) wild(WOOD, 0.05f) { paint(rgb(if (w == 1) 0x8E6844 else 0x6F4F34)); rope(FloatArray((n + 1) * 3) { i -> at(i / 3, o); val a = (i / 3) * TAU * (if (sides == 0) 6 else sides * 2) / n + w * TAU / 3f; val l = kotlin.math.sqrt(o[0] * o[0] + o[1] * o[1]); val e = 1f + q * 0.55f * cos(a) / l; when (i % 3) { 0 -> o[0] * e; 1 -> q * 0.55f * sin(a); else -> o[1] * e } }, q * 0.52f, q * 0.52f, 8, 1) }
        wild(LEAF, 0.15f) { val m = n / 2; for (k in 0 until m) { at(k * 2, o); val a = k * 2.39996f; push(); translate(o[0], q * 0.6f * sin(a), o[1]); rotate(k * 137.5f, 0f, 1f, 0f); rotate(58f + 40f * SN.hash(k, 2, 5), 1f, 0f, 0f); paint(c, 0.78f + 0.40f * SN.hash(k, 4, 1)); leaf(0.12f + 0.05f * SN.hash(k, 1, 1), 0.036f, 0.3f, 0.25f); pop() } }
    }
    /** Ronde de feuilles emportées par le vent, rayon 1. */
    private fun gust(n: Int, big: Float, cs: List<FloatArray>): MB.() -> Unit = { wild(LEAF, 0.15f) { for (k in 0 until n) { val a = (k + 0.5f * SN.hash(k, 1, 7)) * 360f / n; push(); rotate(a, 0f, 1f, 0f); translate(0f, 0.20f * (SN.hash(k, 3, 7) - 0.5f), 1f + 0.12f * (SN.hash(k, 5, 7) - 0.5f)); rotate(90f, 0f, 0f, 1f); rotate(80f * (SN.hash(k, 6, 7) - 0.5f), 1f, 0f, 0f); rotate(70f * (SN.hash(k, 9, 7) - 0.5f), 0f, 1f, 0f); paint(cs[k % cs.size], 0.86f + 0.24f * SN.hash(k, 8, 7)); val s = big * (0.7f + 0.6f * SN.hash(k, 2, 7)); leaf(s, s * 0.30f, 0.3f, 0.35f); pop() } } }
    /** Grande lettre ou grand chiffre de mousse, comme un buisson taillé, semé de petites fleurs ; traits séparés par des listes. */
    private fun glyph(k: String, c: FloatArray, vararg strokes: FloatArray) = make(k) {
        fun pts(s: FloatArray) = FloatArray(s.size / 2 * 3) { i -> when (i % 3) { 0 -> s[i / 3 * 2] * 0.36f; 1 -> s[i / 3 * 2 + 1] * 0.36f; else -> 0f } }
        var id = 0
        for (s in strokes) { wild(MOSS, 0f) { paint(c, 0.62f); rope(pts(s), 0.082f, 0.082f, 12, 5) }
            for (i in 0 until s.size / 2 - 1) { val x0 = s[i * 2] * 0.36f; val y0 = s[i * 2 + 1] * 0.36f; val x1 = s[i * 2 + 2] * 0.36f; val y1 = s[i * 2 + 3] * 0.36f; val l = kotlin.math.hypot(x1 - x0, y1 - y0); val n = max(2, (l * 150f).toInt())
                for (j in 0..n) { val u = j / n.toFloat(); val a = id * 2.39996f; val nx = -(y1 - y0) / l; val ny = (x1 - x0) / l; val r = 0.072f; val x = x0 + (x1 - x0) * u + nx * cos(a) * r; val y = y0 + (y1 - y0) * u + ny * cos(a) * r; val z = sin(a) * r; val q = 0.024f + 0.010f * SN.hash(id, 1, 5)
                    wild(MOSS, 0f) { paint(c, 0.80f + 0.32f * SN.hash(id, 2, 5)); pebble(x, y, z, q, q, q, 7, 10) }
                    if (id % 9 == 4 && z > 0f) { wild(SMOOTH, 0.05f) { paint(rgb(0xF6F0E2)); for (h in 0..4) pebble(x + 0.020f * cos(h * TAU / 5f), y + 0.020f * sin(h * TAU / 5f), z + 0.030f, 0.013f, 0.013f, 0.006f, 5, 7); paint(rgb(0xE8AE30)); pebble(x, y, z + 0.034f, 0.010f, 0.010f, 0.007f, 5, 7) } }
                    id++ } } }
    }
    private fun arcOf(cx: Float, cy: Float, rx: Float, ry: Float, a0: Float, a1: Float, n: Int = 8) = FloatArray((n + 1) * 2) { i -> val a = Math.toRadians((a0 + (a1 - a0) * (i / 2) / n).toDouble()).toFloat(); if (i % 2 == 0) cx + cos(a) * rx else cy + sin(a) * ry }

    /** Fabrique ce qu'il faut pour ces pouvoirs (fil d'arrière-plan). */
    fun prepare(ps: List<Power>) {
        val white = floatArrayOf(1f, 1f, 1f)
        for (p in ps) when (p) {
            Power.START -> make("whirl", gust(26, 0.30f, listOf(rgb(0xD9862C), rgb(0xE8B23C), rgb(0xB4512A), rgb(0x9AA83C))))
            Power.SHOUT -> make("ring", gust(20, 0.20f, listOf(rgb(0xB9CF6A), rgb(0x8FB348), rgb(0xE3D27A))))
            Power.LETTERS -> { // les trois premières lettres : A B C, ou А Б В en russe
                glyph("L0", rgb(0xC4603A), floatArrayOf(-0.8f, -1f, 0f, 1f), floatArrayOf(0f, 1f, 0.8f, -1f), floatArrayOf(-0.45f, -0.25f, 0.45f, -0.25f))
                val low = arcOf(-0.1f, -0.5f, 0.75f, 0.5f, 90f, -90f); val bar = floatArrayOf(-0.6f, 1f, -0.6f, 0f, -0.6f, -1f); val hi = arcOf(-0.1f, 0.5f, 0.62f, 0.5f, 90f, -90f)
                if (java.util.Locale.getDefault().language == "ru" || com.goodbrainrot.app.audio.Tts.currentLocale().language == "ru") {
                    glyph("L1", rgb(0xD8A636), bar, floatArrayOf(-0.6f, 1f, 0.6f, 1f), floatArrayOf(-0.6f, 0f, -0.1f, 0f), low, floatArrayOf(-0.6f, -1f, -0.1f, -1f))
                    glyph("L2", rgb(0x86A840), bar, floatArrayOf(-0.6f, 1f, -0.1f, 1f), hi, floatArrayOf(-0.6f, 0f, -0.1f, 0f), low, floatArrayOf(-0.6f, -1f, -0.1f, -1f))
                } else { glyph("L1", rgb(0xD8A636), bar, floatArrayOf(-0.6f, 1f, -0.1f, 1f), hi, floatArrayOf(-0.6f, 0f, -0.1f, 0f), low, floatArrayOf(-0.6f, -1f, -0.1f, -1f)); glyph("L2", rgb(0x86A840), arcOf(0.1f, 0f, 0.85f, 1f, 48f, 312f, 12)) }
            }
            Power.NUMBERS, Power.TWINS -> { glyph("N1", rgb(0xD8A636), floatArrayOf(-0.4f, 0.6f, 0.08f, 1f), floatArrayOf(0.08f, 1f, 0.08f, 0f, 0.08f, -1f), floatArrayOf(-0.4f, -1f, 0.55f, -1f))
                glyph("N2", rgb(0x86A840), floatArrayOf(-0.6f, 0.5f, -0.42f, 0.9f, 0.05f, 1.02f, 0.52f, 0.8f, 0.55f, 0.35f, 0.15f, -0.25f, -0.6f, -1f), floatArrayOf(-0.6f, -1f, 0.65f, -1f))
                glyph("N3", rgb(0xC4603A), floatArrayOf(-0.55f, 0.75f, -0.1f, 1.02f, 0.42f, 0.85f, 0.45f, 0.35f, -0.05f, 0.05f), floatArrayOf(-0.05f, 0.05f, 0.5f, -0.15f, 0.6f, -0.6f, 0.15f, -1f, -0.6f, -0.75f)) }
            Power.SHAPES -> { make("S0", hoopOf(0.44f, 0.065f, 0, rgb(0x7FA63A))); make("S1", hoopOf(0.44f, 0.065f, 4, rgb(0xE0A234))); make("S2", hoopOf(0.46f, 0.065f, 3, rgb(0xC2562C))) }
            Power.BUMPER -> make("car") { // un chariot taillé dans une bûche, roues en rondelles, pare-chocs de mousse
                val end = rgb(0xC79A66)
                push(); translate(0f, 0.36f, 0f); rotate(90f, 1f, 0f, 0f)
                wild(BARK, 0.02f) { paint(rgb(0x8A6748)); turned(floatArrayOf(-0.60f, -0.58f, 0f, 0.58f, 0.60f), floatArrayOf(0.275f, 0.30f, 0.315f, 0.30f, 0.275f), 40, 20) }
                for (s in intArrayOf(-1, 1)) wild(WOOD, 0.06f) { push(); translate(0f, s * 0.592f, 0f); pebble(0f, 0f, 0f, 0.278f, 0.018f, 0.278f, 10, 44, 3f) { x, _, z -> val r = kotlin.math.sqrt(x * x + z * z); paint(end, 0.74f + 0.22f * (0.5f + 0.5f * sin(r * 46f))) }; pop() }
                pop()
                wild(MOSS, 0f) { for (k in 0 until 26) { val a = k * 2.39996f; val q = kotlin.math.sqrt((k + 0.5f) / 26f); paint(rgb(0x6F9034), 0.8f + 0.35f * SN.hash(k, 2, 4)); pebble(cos(a) * q * 0.20f, 0.655f - 0.05f * q, sin(a) * q * 0.42f, 0.085f, 0.045f, 0.095f, 9, 12) }
                    for (k in 0 until 13) { val t = (k / 12f - 0.5f) * 2f; paint(rgb(0x7B9C3A), 0.82f + 0.3f * SN.hash(k, 6, 4)); pebble(t * 0.33f, 0.31f + 0.02f * SN.hash(k, 1, 4), 0.63f - 0.09f * t * t, 0.075f, 0.085f, 0.075f, 9, 12) } }
                for (x in intArrayOf(-1, 1)) for (z in intArrayOf(-1, 1)) { push(); translate(x * 0.345f, 0.155f, z * 0.38f); rotate(90f, 0f, 0f, 1f)
                    wild(BARK, 0.02f) { paint(rgb(0x7A5A40)); turned(floatArrayOf(-0.048f, -0.044f, 0.044f, 0.048f), floatArrayOf(0.142f, 0.155f, 0.155f, 0.142f), 30, 8) }
                    wild(WOOD, 0.06f) { pebble(0f, -x * 0.045f, 0f, 0.140f, 0.012f, 0.140f, 8, 30, 3f) { a, _, b -> val r = kotlin.math.sqrt(a * a + b * b); paint(end, 0.74f + 0.22f * (0.5f + 0.5f * sin(r * 34f))) }; paint(rgb(0x6B4A2E)); pebble(0f, -x * 0.055f, 0f, 0.030f, 0.024f, 0.030f, 8, 12) }; pop() }
                wild(WOOD, 0.05f) { paint(rgb(0x7D5A3E)); rope(floatArrayOf(0f, 0.55f, -0.50f, 0.015f, 0.9f, -0.54f, -0.01f, 1.42f, -0.58f), 0.022f, 0.013f, 8, 4) }
                wild(LEAF, 0.18f) { for (k in 0..2) { push(); translate(0f, 1.38f - 0.05f * k, -0.58f); rotate(190f, 0f, 1f, 0f); rotate(74f + 26f * (k - 1), 1f, 0f, 0f); paint(rgb(if (k == 1) 0xD98A2E else 0xB9582A)); leaf(0.36f - 0.04f * abs(k - 1), 0.11f, 0.3f, 0.3f); pop() } }
            }
            Power.DINO -> {
                val c = rgb(0x6F8F4A); val belly = rgb(0xCDBE88); val spine = rgb(0xA8643A)
                make("dhead") {
                    wild(HIDE, 0.22f) {
                        fun skin(x: Float, y: Float, z: Float) { paintMix(c, belly, sstep(0.05f, 0.45f, -y)); paint(floatArrayOf(cr, cg, cb), 0.82f + 0.30f * SN.vn(x * 4f + 7f, y * 4f + 3f, 5, 3) - 0.12f * sstep(0.2f, 0.9f, y) + 0.05f * z) }
                        pebble(0f, 0f, 0f, 0.31f, 0.29f, 0.36f, 26, 34, 2.1f) { x, y, z -> skin(x, y, z) }
                        pebble(0f, -0.02f, 0.36f, 0.25f, 0.165f, 0.32f, 24, 32, 2.35f) { x, y, z -> skin(x, y * 0.6f + 0.15f, z) }
                        pebble(0f, -0.155f, 0.30f, 0.225f, 0.085f, 0.34f, 18, 30, 2.4f) { _, y, _ -> paint(belly, 0.86f + 0.10f * y) }
                        for (x in intArrayOf(-1, 1)) { paint(c, 0.86f); pebble(x * 0.185f, 0.225f, 0.14f, 0.110f, 0.060f, 0.12f, 14, 18); pebble(x * 0.115f, 0.085f, 0.60f, 0.052f, 0.040f, 0.055f, 12, 14) }
                    }
                    wild(SMOOTH, 0.10f) { paint(rgb(0x241A14)); for (x in intArrayOf(-1, 1)) pebble(x * 0.118f, 0.092f, 0.650f, 0.018f, 0.014f, 0.010f, 8, 10) }
                    wild(HIDE, 0.12f) { paint(spine); for (k in 0..4) pebble(0f, 0.30f - k * k * 0.018f, 0.10f - k * 0.125f, 0.030f, 0.095f - 0.006f * k, 0.080f, 12, 14, 1.7f) }
                    wild(SMOOTH, 0.92f) { for (x in intArrayOf(-1, 1)) { push(); translate(x * 0.215f, 0.165f, 0.215f); rotate(x * 38f, 0f, 1f, 0f); pebble(0f, 0f, 0f, 0.082f, 0.086f, 0.075f, 20, 28, 2f) { a, b, z -> val r = kotlin.math.sqrt(a * a + b * b); if (z < 0f || r > 0.80f) paint(rgb(0xEFE6D2)) else if (r > 0.42f) paint(rgb(0xD08A24), 0.70f + 0.5f * r) else paint(rgb(0x120C0A)) }; pop() } }
                    wild(SMOOTH, 0.96f, 0.6f) { paint(white); for (x in intArrayOf(-1, 1)) pebble(x * 0.236f, 0.205f, 0.286f, 0.012f, 0.012f, 0.008f, 6, 8) }
                    wild(SMOOTH, 0.20f) { paint(rgb(0x4A2A24)); rope(FloatArray(13 * 3) { i -> val t = ((i / 3) / 12f - 0.5f) * 2f; val a = t * 1.75f; when (i % 3) { 0 -> sin(a) * 0.244f; 1 -> -0.105f + 0.045f * t * t; else -> 0.33f + cos(a) * 0.335f } }, 0.009f, 0.009f, 6, 3) }
                }
                make("mound") { wild(HIDE, 0.15f) { pebble(0f, -0.1f, 0f, 0.62f, 0.55f, 0.55f, 22, 30, 2.2f) { x, y, _ -> paint(c, 0.78f + 0.3f * SN.vn(x * 3f + 9f, y * 3f + 9f, 5, 3)) }; paint(spine); for (k in 0..2) pebble(0f, 0.42f - k * 0.12f, -0.12f - k * 0.2f, 0.045f, 0.13f, 0.12f, 12, 14, 1.8f) }
                    wild(LEAF, 0.1f) { for (k in 0 until 26) { val a = k * TAU / 26f; push(); translate(cos(a) * 0.60f, -0.05f + 0.10f * SN.hash(k, 1, 3), sin(a) * 0.54f); rotate(k * 97f, 0f, 1f, 0f); rotate(50f + 40f * SN.hash(k, 4, 3), 1f, 0f, 0f); paint(listOf(rgb(0xB4602C), rgb(0xD59A34), rgb(0x7E8E36))[k % 3]); leaf(0.17f, 0.055f, 0.3f, 0.3f); pop() } } }
            }
            Power.FLOWER -> { make("petals") {
                    wild(LEAF, 0.12f, 0.13f) { for (r in 0..1) for (k in 0 until 9) { push(); rotate(k * 40f + r * 20f, 0f, 0f, 1f); translate(0f, 0.09f, 0.012f * r); rotate(10f + 14f * r + 5f * SN.hash(k, r, 3), 1f, 0f, 0f); val s0 = nv; paint(rgb(if (r == 0) 0xE88AAE else 0xF2AFC6), 0.93f + 0.10f * SN.hash(k, r, 9)); leaf(0.56f - 0.08f * r, 0.155f - 0.02f * r, 0.16f, 0.12f)
                        for (q in s0 until nv) { val o = q * com.goodbrainrot.app.ui.garden.SV; val d = kotlin.math.sqrt(v[o] * v[o] + v[o + 1] * v[o + 1]); val e = sstep(0.30f, 0.12f, d); v[o + 8] *= 1f - 0.10f * e; v[o + 9] *= 1f - 0.45f * e; v[o + 10] *= 1f - 0.30f * e }; pop() } }
                    wild(MOSS, 0f) { paint(rgb(0xE6A62A)); pebble(0f, 0f, 0.030f, 0.150f, 0.150f, 0.085f, 16, 24, 2.2f) }
                    wild(SMOOTH, 0.10f) { for (k in 0 until 60) { val a = k * 2.39996f; val r = 0.0195f * kotlin.math.sqrt(k + 0.5f); paint(rgb(if (k < 22) 0xC97E1E else 0xF3C648)); pebble(cos(a) * r, sin(a) * r, 0.112f - r * r * 1.6f, 0.0095f, 0.0095f, 0.012f, 5, 6) } } }
                make("leaf") { wild(LEAF, 0.18f) { paint(rgb(0x5F8F34)); leaf(0.62f, 0.15f, 0.30f, 0.45f) } } }
            Power.DANCE -> make("disco") { // une boule d'osier pleine de lucioles, pendue à sa liane
                for (w in 0 until 11) { push(); rotate(w * 47f, 0f, 1f, 0f); rotate(w * 71f + 20f, 1f, 0f, 0f); wild(WOOD, 0.06f) { paint(rgb(if (w % 3 == 0) 0xA67C4E else 0x7A5738)); val r = 0.385f + 0.010f * (w % 3); rope(FloatArray(33 * 3) { i -> val a = (i / 3) * TAU / 32; when (i % 3) { 0 -> cos(a) * r; 1 -> 0.012f * sin(a * 4f + w); else -> sin(a) * r } }, 0.0125f, 0.0125f, 7, 1) }; pop() }
                wild(SMOOTH, 0.05f, 0.85f) { for (k in 0 until 26) { val y = 1f - 2f * (k + 0.5f) / 26f; val r = kotlin.math.sqrt(1f - y * y); val a = k * 2.39996f; val q = 0.30f * (0.5f + 0.5f * SN.hash(k, 3, 3)); paint(rgb(if (k % 3 == 0) 0xFFF2B0 else 0xFFD46A)); val s = 0.022f + 0.014f * SN.hash(k, 1, 3); pebble(cos(a) * r * q, y * q, sin(a) * r * q, s, s, s, 8, 10) } }
                wild(WOOD, 0.05f) { paint(rgb(0x6C5636)); rope(floatArrayOf(0f, 0.38f, 0f, 0.02f, 1.5f, 0.01f, -0.02f, 2.6f, 0f, 0f, 4f, 0f), 0.013f, 0.013f, 7, 4) }
                wild(LEAF, 0.15f) { for (k in 0 until 12) { push(); translate(0f, 0.42f + 0.26f * k, 0f); rotate(k * 137.5f, 0f, 1f, 0f); rotate(100f + 20f * (k % 2), 1f, 0f, 0f); paint(rgb(if (k % 4 == 3) 0xD0912E else 0x6F9A38)); leaf(0.17f, 0.050f, 0.3f, 0.4f); pop() } }
            }
            Power.GLOBE -> make("globe") { // un gros galet rond : l'eau est de la pierre bleue, les terres sont de mousse
                val sea = rgb(0x5E93AE); val sand = rgb(0xC9B27E)
                fun land(x: Float, y: Float, z: Float) = SN.fbm3(x * 1.7f + 5f, y * 1.7f + 2f, z * 1.7f + 9f, 4, 7)
                wild(SMOOTH, 0.28f) { pebble(0f, 0f, 0f, 0.655f, 0.655f, 0.655f, 60, 84, 2f) { x, y, z -> val n = land(x, y, z); if (abs(y) > 0.90f) paint(rgb(0xE9E6DC)) else if (n > 0.522f) paint(rgb(0x4F6B2A)) else paintMix(sea, sand, sstep(0.490f, 0.515f, n)); paint(floatArrayOf(cr, cg, cb), 0.86f + 0.20f * SN.vn(x * 6f + 9f, y * 6f + 9f, 5, 3)) } }
                wild(MOSS, 0f) { val m = 900; for (k in 0 until m) { val y = 1f - 2f * (k + 0.5f) / m; if (abs(y) > 0.88f) continue; val r = kotlin.math.sqrt(1f - y * y); val a = k * 2.39996f; val x = cos(a) * r; val z = sin(a) * r; val n = land(x, y, z); if (n < 0.522f) continue; val s = 0.058f + 0.022f * sstep(0.52f, 0.60f, n) + 0.014f * SN.hash(k, 1, 1); val q = 0.622f; paint(rgb(0x5F7E30), 0.86f + 0.26f * SN.vn(x * 5f + 9f, y * 5f + z * 3f + 9f, 5, 3)); pebble(x * q, y * q, z * q, s, s, s, 7, 9) } }
            }
            Power.FOAM -> { make("helmet") { // un casque de cuir, sa jugulaire de liane et sa feuille d'or
                    wild(CLOTH, 0.10f) { paint(rgb(0x7E3324)); pebble(0f, 0.02f, -0.02f, 0.34f, 0.24f, 0.36f, 22, 34, 2.2f); paint(rgb(0x6E2C20)); pebble(0f, -0.05f, 0.02f, 0.42f, 0.026f, 0.50f, 12, 40, 2.2f); for (k in 0..2) { push(); rotate(k * 60f, 0f, 1f, 0f); rope(FloatArray(15 * 3) { i -> val a = PIF * (i / 3) / 14f; when (i % 3) { 0 -> cos(a) * 0.350f; 1 -> 0.02f + sin(a) * 0.250f; else -> -0.02f } }, 0.012f, 0.012f, 7, 2); pop() } }
                    wild(LEAF, 0.55f) { paint(rgb(0xDDA636)); push(); translate(0f, 0.06f, 0.345f); rotate(-20f, 1f, 0f, 0f); for (i in 0 until 5) { push(); rotate((i - 2) * 46f, 0f, 0f, 1f); leaf(0.135f - 0.022f * abs(i - 2), 0.034f, 0.3f, 0.1f); pop() }; pop() } }
                make("nozzle") { push(); rotate(90f, 1f, 0f, 0f); wild(WOOD, 0.20f) { paint(rgb(0xC9B061)); lathe(floatArrayOf(-0.02f, 0f, 0.10f, 0.115f, 0.13f, 0.26f, 0.275f, 0.29f, 0.40f, 0.40f, 0.30f), floatArrayOf(0f, 0.052f, 0.052f, 0.060f, 0.052f, 0.054f, 0.062f, 0.054f, 0.060f, 0.046f, 0.040f), 24) }; pop() }
                make("suds") { wild(SMOOTH, 0.35f) { for (k in 0 until 46) { val y = 1f - 2f * (k + 0.5f) / 46f; val r = kotlin.math.sqrt(1f - y * y); val a = k * 2.39996f; val s = 0.105f + 0.075f * SN.hash(k, 3, 1); paint(rgb(0xF3F1E8), 0.93f + 0.07f * SN.hash(k, 1, 2)); if (sin(a) * r > 0.55f && y > 0.05f) continue; pebble(cos(a) * r * 0.44f, 0.62f + y * 0.60f, sin(a) * r * 0.42f, s, s, s, 10, 14, 2f) } } } }
            Power.LULLABY -> { make("moon") { wild(SMOOTH, 0.05f, 0.42f) { val rows = 28; val seg = 20; val pts = FloatArray((rows + 1) * (seg + 1) * 3); val ref = FloatArray(pts.size); val cl = FloatArray((rows + 1) * (seg + 1) * 4)
                        for (i in 0..rows) for (j in 0..seg) { val t = (i / rows.toFloat() - 0.5f) * 2f; val a = PIF + t * 2.15f; val w = 0.180f * max(0f, 1f - t * t) + 0.004f; val b = (j % seg) * TAU / seg; val cxx = cos(a) * 0.36f + 0.1f; val cyy = sin(a) * 0.36f; val o = (i * (seg + 1) + j) * 3; ref[o] = cos(a) * cos(b); ref[o + 1] = sin(a) * cos(b); ref[o + 2] = sin(b); pts[o] = cxx + ref[o] * w; pts[o + 1] = cyy + ref[o + 1] * w; pts[o + 2] = ref[o + 2] * w * 0.72f
                            val n = SN.vn(pts[o] * 9f + 9f, pts[o + 1] * 9f + 9f, 5, 3); val q = 0.80f + 0.26f * n; val e = (i * (seg + 1) + j) * 4; cl[e] = 0.97f * q; cl[e + 1] = 0.80f * q; cl[e + 2] = 0.48f * q; cl[e + 3] = 1f }
                        grid(rows + 1, seg + 1, pts, FloatArray((rows + 1) * (seg + 1) * 2), ref, cl, true) } }
                make("cap") { wild(CLOTH, 0f) { paint(rgb(0x56679E)); rope(floatArrayOf(0f, 0f, 0f, 0.02f, 0.16f, -0.02f, 0.14f, 0.27f, -0.06f, 0.32f, 0.20f, -0.05f, 0.38f, 0.02f, -0.02f), 0.24f, 0.03f, 28, 6) }
                    wild(MOSS, 0f) { paint(rgb(0xE9E0CC)); val n = 24; rope(FloatArray((n + 1) * 3) { i -> val a = (i / 3) * TAU / n; when (i % 3) { 0 -> cos(a) * 0.24f; 1 -> -0.01f; else -> sin(a) * 0.24f } }, 0.050f, 0.050f, 10, 2); pebble(0.39f, -0.03f, -0.02f, 0.066f, 0.066f, 0.066f, 12, 14) } } }
            Power.SNOW -> { val snow = rgb(0xE6ECF5); val hollow = rgb(0xA3B6D6)
                // une boule de neige tassée à la main : une seule surface cabossée, bleutée dans les creux ; [y0] : fond aplati
                fun MB.lumps(cy: Float, rx: Float, ry: Float, dent: Float, seed: Int, rows: Int = 44, cols: Int = 65) { val v = FloatArray(rows * cols * 3); val ref = FloatArray(v.size); val uv = FloatArray(rows * cols * 2); val c = FloatArray(rows * cols * 4)
                    for (i in 0 until rows) for (j in 0 until cols) { val p = PIF * i / (rows - 1); val a = TAU * (j % (cols - 1)) / (cols - 1); val x = sin(p) * cos(a); val y = -cos(p); val z = sin(p) * sin(a); val o = i * cols + j
                        val big = SN.fbm3(x * 2.1f + seed, y * 2.1f, z * 2.1f, 2, seed); val fine = SN.fbm3(x * 6.5f, y * 6.5f + seed, z * 6.5f, 2, seed + 5); val r = 1f + dent * (big - 0.5f) + dent * 0.42f * (fine - 0.5f)
                        v[o * 3] = x * r * rx; v[o * 3 + 1] = cy + y * r * ry; v[o * 3 + 2] = z * r * rx; ref[o * 3] = x / rx; ref[o * 3 + 1] = y / ry; ref[o * 3 + 2] = z / rx; val k = sstep(0.28f, 0.56f, big * 0.55f + fine * 0.45f); for (q in 0..2) c[o * 4 + q] = hollow[q] + (snow[q] - hollow[q]) * (0.35f + 0.65f * k); c[o * 4 + 3] = 0.86f + 0.14f * k }
                    wild(CLOTH, 0f) { for (o in 0 until rows * cols) { uv[o * 2] = CLOTH.toFloat() }; grid(rows, cols, v, uv, ref, c, true) } }
                fun MB.stray(n: Int, cy: Float, rx: Float, ry: Float, seed: Int) = wild(LEAF, 0.15f) { for (k in 0 until n) { val y = 0.8f - 1.6f * (k + 0.5f) / n; val r = kotlin.math.sqrt(1f - y * y); val a = k * 2.39996f + seed; push(); translate(cos(a) * r * rx * 1.02f, cy + y * ry * 1.02f, sin(a) * r * rx * 1.02f); rotate(90f - a * 57.3f, 0f, 1f, 0f); rotate(28f, 1f, 0f, 0f); rotate(k * 77f, 0f, 0f, 1f); paint(rgb(if (k % 3 == 0) 0xB4602C else if (k % 3 == 1) 0xD59A34 else 0x8E7A36)); leaf(0.20f * rx, 0.055f * rx, 0.3f, 0.2f); pop() } }
                make("snowball") { lumps(0f, 1f, 1f, 0.30f, 1); stray(7, 0f, 1f, 1f, 2) }
                make("snowman") { lumps(0.35f, 0.56f, 0.37f, 0.20f, 3); lumps(0.77f, 0.504f, 0.31f, 0.16f, 4); stray(4, 0.35f, 0.56f, 0.36f, 5)
                    wild(WOOD, 0.30f) { for (k in 0..2) { paint(rgb(0x4A3020)); pebble(0f, 0.42f + 0.20f * k, floatArrayOf(0.552f, 0.448f, 0.495f)[k], 0.039f, 0.040f, 0.028f, 10, 14) } } }
                make("snowcap") { lumps(0.02f, 0.86f, 0.40f, 0.26f, 6, 28, 45) }
                make("carrot") { push(); rotate(90f, 1f, 0f, 0f); wild(SMOOTH, 0.12f) { paint(rgb(0xDD7426)); turned(floatArrayOf(-0.02f, 0f, 0.05f, 0.09f, 0.14f, 0.19f, 0.215f), floatArrayOf(0.030f, 0.041f, 0.037f, 0.031f, 0.021f, 0.010f, 0f), 18, 20) { _, v -> paint(rgb(0xDD7426), 0.86f + 0.16f * sin(v * 46f)) } }; pop() } }
            else -> {}
        }
    }
    private fun has(k: String) = mesh[k]
    private inline fun prop(k: String, sss: Float = 0.4f, casts: Boolean = true, place: () -> Unit) { val q = has(k) ?: return; Matrix.setIdentityM(m, 0); place(); g.put(q, m, sss, casts, false) }
    private fun mv(x: Float, y: Float, z: Float) = Matrix.translateM(m, 0, x, y, z)
    private fun rot(a: Float, x: Float, y: Float, z: Float) = Matrix.rotateM(m, 0, a, x, y, z)
    private fun scl(s: Float, y: Float = s) = Matrix.scaleM(m, 0, s, y, s)

    // ================================================================== déroulé
    private fun at(x: Float) = pt < x && t >= x
    private fun e(a: Float, b: Float) = sstep(a, b, t)
    /** Rebond : part de 0, dépasse 1, s'y pose. */
    private fun pop(a: Float, d: Float = 0.35f): Float { val u = ((t - a) / d).coerceIn(0f, 1f) - 1f; return if (t < a) 0f else 1f + 2.7f * u * u * u + 1.7f * u * u }
    private fun arc(a: Float, b: Float) = sin(PIF * ((t - a) / (b - a)).coerceIn(0f, 1f))

    fun draw(dt: Float, s: ArenaSim) {
        val f = cast; val busy = f != null && f.act == Act.CAST && f.t < f.cast.dur
        val dark = (busy && (power == Power.DANCE || power == Power.LULLABY)) || arrayOf(s.me, s.foe).any { it.act == Act.HELD && (it.held == Power.DANCE || it.held == Power.LULLABY) }
        dim += ((if (dark) 1f else 0f) - dim) * min(1f, dt * 5f); glade += ((if (dark) 1f else 0f) - glade) * min(1f, dt * 4f)
        wide += ((if (busy && (power == Power.GIANT || power == Power.DINO || power == Power.RAINBOW || power == Power.FLOWER || power == Power.SHOUT)) 1.22f else if (busy) 1.13f else 1f) - wide) * min(1f, dt * 4f)
        tall = if (busy && f!!.t < f.cast.dur - 0.45f) when (power) { Power.GIANT -> 0.35f + 2.0f * (1.95f + 0.12f * level); Power.RAINBOW -> 4.6f; Power.DINO -> 4.1f; Power.FLOWER -> 3.6f; Power.DANCE, Power.LULLABY -> 3.5f; Power.SHAPES -> 3.2f; else -> 0f } else if (dark) 3.5f else 0f
        if (busy) { t = f!!.t; val o = s.other(f); play(f, rig(f), o, rig(o)); pt = t }
        for (x in arrayOf(s.me, s.foe)) if (x.act == Act.HELD) leftover(x, rig(x), x.t)
    }
    private fun rig(f: Fighter) = if (f.side < 0) g.meRig else g.foeRig
    private fun ouch(r: Rig, sq: Float = 0.55f, big: Float = 1f) { r.squash.v = sq; r.squash.d = 0f; g.jolt(0.10f * big); g.stars(r.x, r.y + 1.2f, 0.25f, (6 * big).toInt(), 1.8f); g.puffs(r.x, 0.1f, 0f, 8, 1.4f) }

    private fun play(c: Fighter, C: Rig, o: Fighter, T: Rig) {
        val sd = c.side; val d = -sd; val cx = sd * ArenaScene.MARK; val tx = -cx; val big = 0.92f + 0.10f * level; val hit = t >= power.hit; val h = t - power.hit
        val soft = o.act != Act.TAKEN && hit                                     // il a sauté à temps : le numéro passe dessous
        C.quick = 20f; T.quick = if (soft) T.quick else 20f
        if (ARENA_SOUNDS_NEW && t > pt) { val p = power; val a = pt; val b = t; ArenaSound.say { power(it, p, if (a <= 0f) -1f else a, b, !soft) } }
        if (!hit && !(o.act == Act.HOP)) { T.mood = Mood.WOW; T.eyeWide = 1.12f; T.gazeX = d * 0.8f; T.leanTo = -7f; T.hy = 0.62f; T.oy = 0.62f }
        else if (hit && !soft) { T.mood = if (h < 0.18f) Mood.OUCH else Mood.LAUGH }
        when (power) {
            Power.START -> { // toupie : il tourne, tourne, et l'autre s'y met aussi
                if (t < 0.35f) { C.squashTo = 0.78f; C.twistTo = sd * 40f; C.mood = Mood.FIERCE } else { val k = e(0.35f, 1.6f); C.spin = d * 360f * 5f * k; C.x = cx + d * 1.0f * e(0.45f, 1.0f) - d * 1.0f * e(1.45f, 1.9f); C.y = 0.10f * arc(0.4f, 1.6f); C.hx = 0.66f; C.ox = 0.66f; C.hy = 0.6f; C.oy = 0.6f; C.ha = 88f; C.hout = 80f; C.mood = Mood.LAUGH; C.squashTo = 1.10f }
                if (at(0.4f)) g.snd("gz_swish_4", 0.8f, 0.8f); if (at(0.8f)) g.snd("gz_swish_5", 0.8f, 1f)
                val w = arc(0.4f, 1.7f); if (w > 0.02f) for (k in 0..2) prop("whirl", casts = false) { mv(C.x, 0.25f + k * 0.42f, 0f); rot(t * 700f + k * 60f, 0f, 1f, 0f); rot(9f, 1f, 0f, 0f); scl((0.62f + 0.12f * k) * w, 0.7f) }
                if (hit && !soft) { if (at(power.hit)) ouch(T, 0.7f); T.spin = -d * 720f * e(1.1f, 1.95f); T.x = tx + d * 0.22f * arc(1.1f, 2.0f); T.y = 0.28f * arc(1.1f, 1.6f); T.hx = 0.6f; T.ox = 0.6f; T.mood = Mood.DIZZY }
            }
            Power.LETTERS -> { // il crie l'alphabet : A, B et C lui sortent de la bouche
                C.puff = 1f + 0.22f * e(0.1f, 0.4f) - 0.22f * e(0.45f, 1.1f); C.headSize = 1f + 0.16f * arc(0.4f, 1.3f); C.leanTo = if (t < 0.45f) -16f else 14f; C.oy = 0.92f; C.ox = 0.30f; C.oz = 0.30f; C.mood = Mood.GLAD
                for (k in 0..2) { val t0 = 0.50f + 0.21f * k; val t1 = power.hit - 0.42f + 0.21f * k; if (at(t0)) { g.snd("vv_pick${k + 1}", 0.7f, 1f); C.squash.d += 4f }; if (t in t0..t0 + 0.14f) C.talk = 1.1f
                    val u = ((t - t0) / (t1 - t0)); if (u <= 0f) continue
                    if (at(t1) && !soft) { ouch(T, 0.62f, 0.7f); g.snd("vv_bump", 0.6f, 1.1f + 0.15f * k) }
                    val q = t - t1; val s = big * min(1f, u * 2.2f) * (1f - e(2.05f, 2.35f)); if (s <= 0.01f) continue
                    prop("L$k") { if (u < 1f) mv(cx + d * 0.35f + (tx - cx - d * 0.35f) * u, 1.10f + 0.62f * sin(PIF * u) - 0.05f * k + 0.12f * u, 0.18f * (1 - k)) else { val y = 1.25f + 2.2f * q - 5.2f * q * q; mv(tx + d * (k - 1) * 0.75f * q - d * 0.35f * q, if (y > 0.36f) y else 0.36f + 0.16f * abs(sin(q * 9f)) * max(0f, 1.1f - q), 0.30f + 0.55f * q) }; rot(-d * 14f + (if (u < 1f) 300f * u * d else 60f * (k - 1) * min(1f, q * 2f)), 0f, 0f, 1f); scl(s) } }
                if (t > power.hit - 0.42f && !soft) { T.leanTo = -14f; T.hy = 0.95f; T.oy = 0.95f; T.y = 0.10f * abs(sin(t * 12f)); T.x = tx + d * 0.14f * arc(0.95f, 2.2f); T.mood = if (hit) Mood.LAUGH else Mood.OUCH }
            }
            Power.NUMBERS -> { // 3, 2, 1… les chiffres pleuvent sur la tête
                C.oy = 1.15f; C.ox = 0.36f; C.oz = 0.10f; C.headNod = -14f; C.gazeY = 1f; C.mood = if (hit) Mood.LAUGH else Mood.GLAD; C.y = 0.10f * arc(0.05f, 0.35f)
                for (k in 0..2) { val n = 3 - k; val t1 = power.hit - 1.0f + 0.5f * k; val fall = 0.38f; if (t < t1 - fall) continue; val u = (t - t1 + fall) / fall; val q = t - t1; val s = big * 1.12f * (1f - e(2.2f, 2.45f))
                    if (at(t1 - fall)) g.snd("gz_swish_2", 0.4f, 0.8f + 0.12f * k); if (at(t1)) { g.snd("vv_thud", 0.6f, 1.25f - 0.1f * k); g.snd("vv_tick", 0.5f, 1f + 0.2f * k); if (!soft) ouch(T, 0.52f, 0.9f) }
                    prop("N$n") { if (u < 1f) mv(tx, 1.95f + 4f * (1f - u * u), 0f) else { val y = 1.95f + 2.4f * q - 6f * q * q; mv(tx + (k - 1) * 0.62f * min(1f, q * 1.7f) + d * 0.1f, if (y > 0.40f) y else 0.40f + 0.20f * abs(sin(q * 8f)) * max(0f, 1.2f - q), 0.75f * min(1f, q * 1.6f)) }; rot(if (u < 1f) 0f else (k - 1) * 14f * min(1f, q * 2f), 0f, 0f, 1f); scl(s) } }
                if (t > power.hit - 1.0f && !soft) { T.headNod = 8f; T.hy = 1.0f; T.oy = 1.0f; T.hx = 0.44f; T.ox = 0.44f; T.mood = if (hit && h > 0.2f) Mood.LAUGH else Mood.OUCH; T.rollTo = 5f * sin(t * 15f) } else if (!hit) { T.headNod = -16f; T.gazeY = 1f }
            }
            Power.RAINBOW -> { // il glisse sur un arc-en-ciel et atterrit en plein sur l'autre
                val grow = e(0.10f, 0.62f); val fade = 1f - e(1.75f, 2.2f); val u = ((t - 0.55f) / (power.hit - 0.55f)).coerceIn(0f, 1f); val ax = cx - d * 0.55f; val bx = tx + d * 0.05f; val top = 4.4f
                for (k in 0 until 6) { val r = 0.105f * k; val y0 = -0.1f; val x1 = ax + d * r; val x3 = bx + d * 0.35f - d * r; val yc = top - r * 2f; val z = -0.12f
                    // tronçon [0, grow] d'une courbe de Bézier ; en fin de numéro, c'est le début qui s'efface
                    val a = 1f - fade; val p0x = bz(x1, (x1 + x3) / 2f, x3, a); val p0y = bz(y0, yc, y0, a); val p2x = bz(x1, (x1 + x3) / 2f, x3, grow); val p2y = bz(y0, yc, y0, grow); val mxx = ((1 - a) * (1 - grow) * x1 + ((1 - a) * grow + a * (1 - grow)) * (x1 + x3) / 2f + a * grow * x3); val myy = ((1 - a) * (1 - grow) * y0 + ((1 - a) * grow + a * (1 - grow)) * yc + a * grow * y0)
                    if (grow - a > 0.02f) g.hose(p0x, p0y, z, mxx, myy, z, p2x, p2y, z, 0.075f, 0.075f, rainbow[k], 0.05f, false).also { it.casts = false; it.kind = SKIN_SMOOTH; it.glow = 0.16f } }
                if (at(0.12f)) g.snd("vv_star", 0.6f, 0.9f); if (at(0.6f)) g.snd("gz_swish_5", 0.7f, 0.8f)
                if (t < 0.55f) { C.squashTo = 0.76f; C.mood = Mood.GLAD } else if (t < power.hit) { C.x = bz(ax, (ax + bx) / 2f, bx, u); val v = ((C.x - ax) / (bx + d * 0.35f - ax)).coerceIn(0f, 1f); C.y = max(bz(-0.1f, top, -0.1f, v) + 0.06f, 0.9f * sstep(0.5f, 1f, u)); C.leanTo = -16f + 40f * u; C.tuck = 1f; C.hy = 1.1f; C.oy = 1.1f; C.hx = 0.55f; C.ox = 0.55f; C.mood = Mood.LAUGH; C.squashTo = 1.06f; if (pt < t && u > 0.1f) g.glow(C.x - d * 0.2f, C.y + 0.1f, 0.2f, 0.13f, rainbow[(t * 30f).toInt() % 6][0], rainbow[(t * 30f).toInt() % 6][1], rainbow[(t * 30f).toInt() % 6][2], 0f, -0.4f, 0f, 0.5f) }
                else { val q = ((t - power.hit) / 0.62f).coerceIn(0f, 1f); C.x = bx + (cx - bx) * q; C.y = 0.9f * (1f - q) + 1.15f * 4f * q * (1f - q) * 0.8f; C.flip = -360f * q; C.tuck = 1f - q; C.mood = Mood.LAUGH; if (at(power.hit + 0.62f)) { C.squash.v = 0.68f; g.snd("vv_land", 0.5f) } }
                if (at(power.hit) && !soft) { ouch(T, 0.42f, 1.4f); g.snd("vv_bump", 0.9f, 0.9f); g.snd("br_squeeze", 0.5f, 0.9f) }; if (hit && !soft) { T.mood = Mood.DIZZY; T.hx = 0.6f; T.ox = 0.6f; T.rollTo = 8f * sin(t * 12f); if (h < 0.10f) T.squashTo = 0.5f }
            }
            Power.SHAPES -> { // le rond, le carré et le triangle : trois cerceaux de sarments qui l'emprisonnent
                C.hy = 1.15f; C.hx = 0.30f; C.ha = 0f; C.hout = 0f; C.mood = Mood.GLAD; if (t > 0.75f) { C.hz = 0.5f; C.ha = 55f }
                for (k in 0..2) { val t0 = 0.70f + 0.10f * k; val t1 = power.hit - 0.20f + 0.10f * k; val a = t * 9f + k * TAU / 3f; val s = big * pop(0.1f + 0.08f * k); val u = e(t0, t1); if (at(0.1f + 0.08f * k)) g.snd("vv_pick1", 0.5f, 1f + 0.2f * k); if (at(t1)) { g.snd("vv_bump", 0.5f, 1.2f + 0.2f * k); if (!soft) { T.squash.v = 0.78f; g.puffs(tx, 0.4f, 0.1f, 4, 0.8f) } }
                    val sx = cx + cos(a) * 0.55f; val sy = 1.95f + 0.16f * sin(a * 2f); val sz = sin(a) * 0.45f
                    if (t < t1) prop("S$k") { mv(sx + (tx - sx) * u, sy + (0.24f + 0.24f * k - sy) * u * u + 1.1f * arc(t0, t1), sz * (1f - u)); rot(60f * (1f - u) * cos(a), 1f, 0f, 0f); rot(t * 260f, 0f, 1f, 0f); scl(s) } else if (o.act == Act.TAKEN) hoop(k, T, big, t) else prop("S$k") { mv(tx, 0.09f + 0.16f * k, 0f); scl(big) } }
                if (hit && !soft) pinned(T, t)
            }
            Power.TWINS -> { // un, deux, trois : il se compte en triple et chacun donne son coup
                val rs = if (sd < 0) twins else twinsR; val n = g.toonOf(c)
                for (k in 0..1) { val r = rs[k]; val t0 = 0.30f + 0.18f * k; if (t < t0) continue; if (at(t0)) { g.puffs(cx - d * (0.2f + 0.2f * k), 0.5f, if (k == 0) -0.7f else 0.75f, 10, 0.8f); g.snd("vv_count", 0.7f, 1f + 0.2f * k); r.squash.v = 0.4f }
                    r.rest(t + k); val z = if (k == 0) -0.72f else 0.72f; val go = power.hit - 0.42f + 0.21f * k; val u = e(go - 0.22f, go); val back = e(go + 0.05f, go + 0.45f); r.x = cx - d * (0.10f + 0.12f * k) + (tx - cx - d * 0.45f) * (u - back) ; r.z = z * (1f - 0.62f * (u - back)); r.y = 0.35f * arc(go - 0.22f, go) + 0.3f * arc(go + 0.05f, go + 0.45f); r.yaw = d * (ArenaScene.FACE + (if (k == 0) 0f else 24f)); r.mood = Mood.GLAD; r.quick = 26f; r.size = 0.92f * (1f - e(2.15f, 2.4f)).coerceAtLeast(0.02f)
                    if (t < go - 0.05f) { r.hy = 1.0f; r.ha = -50f; r.hz = -0.1f } else if (t < go + 0.2f) { r.ha = 105f; r.hz = 0.5f; r.hx = 0.2f; r.quick = 50f }
                    if (at(go) && !soft) { ouch(T, 0.66f, 0.7f); g.snd("vv_bump", 0.65f, 1.1f + 0.15f * k) }; if (at(2.2f)) g.puffs(r.x, 0.6f, r.z, 8, 0.8f)
                    if (t < 2.4f) { r.solve(n, max(0.0001f, t - pt)); r.draw(g, n); val s = pop(t0 + 0.02f) * (1f - e(go + 0.1f, go + 0.3f)); if (s > 0.02f) prop("N${k + 1}") { mv(r.x, r.y + 1.95f, r.z); rot(8f * sin(t * 6f + k), 0f, 0f, 1f); scl(0.55f * s) } } }
                if (at(0.66f)) g.snd("vv_count", 0.7f, 1.4f); val go = power.hit; val u = e(go - 0.24f, go); val back = e(go + 0.05f, go + 0.5f); C.x = cx + (tx - cx - d * 0.55f) * (u - back); C.y = 0.45f * arc(go - 0.24f, go) + 0.35f * arc(go + 0.05f, go + 0.5f); if (t < go - 0.05f) { C.hy = 1.02f; C.ha = -60f; C.hz = -0.15f; C.mood = Mood.FIERCE } else if (t < go + 0.2f) { C.ha = 110f; C.hz = 0.55f; C.quick = 55f; C.mood = Mood.LAUGH } else C.mood = Mood.LAUGH
                val s = pop(0.66f) * (1f - e(go + 0.1f, go + 0.3f)); if (s > 0.02f) prop("N3") { mv(C.x, C.y + 2.0f, 0f); rot(8f * sin(t * 6f + 2f), 0f, 0f, 1f); scl(0.62f * s) }
                if (at(power.hit) && !soft) { ouch(T, 0.5f, 1.2f); g.snd("vv_bump", 0.8f, 0.9f) }; if (t > power.hit - 0.42f && !soft) { T.mood = if (h > 0.2f) Mood.LAUGH else Mood.OUCH; T.hy = 0.9f; T.oy = 0.9f; T.x = tx + d * 0.30f * arc(power.hit, 2.5f); T.leanTo = -16f }
            }
            Power.SHOUT -> { // un cri énorme : les anneaux de son décoiffent l'autre
                val inn = e(0.15f, 0.85f); val go = e(0.92f, 1.0f); C.puff = 1f + 0.34f * inn * (1f - go); C.leanTo = -20f * inn + 42f * go * (1f - e(1.7f, 2.0f)); C.headSize = 1f + 0.10f * inn + 0.30f * go * (1f - e(1.6f, 1.95f)); C.mood = if (t < 0.92f) Mood.WOW else Mood.FIERCE; C.talk = if (t in 0.92f..1.7f) 1.35f + 0.15f * sin(t * 60f) else 0f; C.hy = 0.55f; C.hz = -0.1f; C.oz = -0.1f; C.rollTo = go * (1f - e(1.6f, 1.8f)) * 2f * sin(t * 70f)
                if (at(0.2f)) g.snd("gz_swish_3", 0.5f, 0.6f); if (at(0.92f)) { g.snd("vv_roar", 0.75f, 1.35f); g.jolt(0.10f) }
                for (k in 0 until 6) { val t0 = 0.94f + 0.12f * k; val u = (t - t0) / 0.55f; if (u in 0f..1f) { prop("ring", casts = false) { mv(cx + d * (0.45f + 2.0f * u), 1.02f - 0.1f * u, 0.12f * (1f - u)); rot(90f, 0f, 0f, 1f); rot(d * 16f, 1f, 0f, 0f); val s = 0.16f + 0.72f * u; Matrix.scaleM(m, 0, s, 1.1f * (1f - u * 0.8f), s) } } }
                if (hit && !soft) { val q = arc(power.hit, 2.1f); T.x = tx + d * 0.42f * q; T.leanTo = -26f * q; T.hy = 0.85f; T.oy = 0.85f; T.hz = -0.2f; T.oz = -0.2f; T.headNod = -18f * q; T.rollTo = 3f * sin(t * 60f); T.eyeWide = 1.2f; T.mood = if (h < 0.6f) Mood.WOW else Mood.LAUGH; if (at(power.hit)) g.jolt(0.12f) }
            }
            Power.GIANT -> { // il gonfle, gonfle… et donne un grand coup de ventre
                val up = if (t < 0.25f) 0f else pop(0.25f, 0.65f); val k = up * (1f - e(1.95f, 2.45f)); C.size = 1f + (0.95f + 0.12f * level) * k; if (at(0.25f)) { g.snd("br_squeeze", 0.8f, 0.55f); g.snd("powerup", 0.5f, 0.7f) }
                C.mood = if (t < 1.1f) Mood.WOW else Mood.LAUGH; C.ha = 34f; C.hout = 74f; C.hx = 0.62f; C.ox = 0.62f; C.hy = 0.62f; C.oy = 0.62f; C.y = 0.22f * abs(arc(0.95f, 1.2f)); if (at(1.2f)) { g.jolt(0.16f); g.snd("vv_thud", 0.8f, 0.7f); C.squash.v = 0.8f; g.puffs(cx, 0.05f, 0f, 16, 2.2f) }
                val u = e(1.28f, power.hit); C.x = cx - d * 0.20f * arc(1.05f, 1.35f) + d * 0.55f * u * (1f - e(1.65f, 2.1f)); C.leanTo = if (t < 1.28f) 10f else -18f * u * (1f - e(1.7f, 2f)); if (at(2.0f)) g.snd("br_squeeze", 0.6f, 1.5f); if (t > 1.95f) C.rollTo = 10f * sin(t * 30f) * (1f - e(2.2f, 2.6f))
                if (at(power.hit) && !soft) { ouch(T, 0.45f, 1.6f); g.snd("vv_bump", 1f, 0.7f) }; if (hit && !soft) { val q = ((t - power.hit) / 0.95f).coerceIn(0f, 1f); T.x = tx + d * 0.75f * sin(PIF * min(1f, q * 0.5f + 0.0f)) * (1f - e(2.4f, 2.7f)); T.y = 1.25f * 4f * q * (1f - q); T.flip = -360f * q; T.tuck = if (q < 1f) 1f else 0f; T.hx = 0.6f; T.ox = 0.6f; T.mood = Mood.LAUGH; if (at(power.hit + 0.95f)) { T.squash.v = 0.6f; g.snd("vv_land", 0.6f); g.puffs(T.x, 0.05f, 0f, 10, 1.3f) } }
            }
            Power.BUMPER -> { // en voiture tamponneuse
                val drop = e(0.05f, 0.35f); val rev = e(0.65f, 1.05f); val go = e(1.12f, power.hit); val back = e(1.65f, 2.3f); val x = cx - d * 0.42f * rev + d * 0.92f * go - d * 0.5f * back; val s = 1f - e(2.32f, 2.55f); val y = 2.6f * (1f - drop * drop) + 0.12f * arc(0.35f, 0.55f); val nose = 10f * arc(1.05f, 1.3f) - 12f * arc(power.hit, 1.8f)
                if (at(0.05f)) g.snd("gz_swish_2", 0.5f, 0.8f); if (at(0.35f)) { g.snd("vv_land", 0.7f); g.puffs(cx, 0.05f, 0f, 10, 1.4f) }; if (at(0.55f)) g.snd("vv_horn", 0.8f, 1.2f); if (at(1.12f)) g.snd("vv_turbo", 0.45f, 1.3f); if (at(2.4f)) g.puffs(x, 0.4f, 0f, 14, 1f)
                prop("car") { mv(x, y, 0f); rot(d * (ArenaScene.FACE + 14f), 0f, 1f, 0f); rot(-nose, 1f, 0f, 0f); scl(1.12f * big * s) }
                C.x = x - d * 0.05f; C.y = if (t < 0.35f) 0.55f * arc(0.05f, 0.62f) + 0.28f * drop else y + 0.42f * s; C.yaw = d * (ArenaScene.FACE + 14f); C.tuck = 0.8f * s; C.leanTo = -8f * rev + 20f * go * (1f - back); C.hy = 0.62f; C.hz = 0.42f; C.hx = 0.18f; C.oy = 0.62f; C.oz = 0.42f; C.ox = 0.18f; C.armed = s < 0.1f; C.mood = if (t < 1.1f) Mood.GLAD else Mood.LAUGH; if (t in 0.6f..1.5f) C.y += 0.012f * sin(t * 80f)
                if (go > 0.1f && t < power.hit && pt < t) g.puffs(x - d * 0.6f, 0.08f, 0.1f, 2, 0.7f)
                if (at(power.hit) && !soft) { ouch(T, 0.55f, 1.4f); g.snd("vv_bump", 1f, 0.8f) }; if (hit && !soft) { val q = (h / 0.85f).coerceIn(0f, 1f); T.y = 1.15f * 4f * q * (1f - q); T.wheel = d * -360f * q; T.x = tx + d * 0.30f * sin(PIF * q * 0.5f) * (1f - e(2.4f, 2.6f)); T.tuck = if (q < 1f) 1f else 0f; T.mood = Mood.LAUGH; T.hx = 0.62f; T.ox = 0.62f; if (at(power.hit + 0.85f)) { T.squash.v = 0.6f; g.snd("vv_land", 0.6f) } }
            }
            Power.DINO -> { // un grand dino passe la tête… et lèche
                val up = pop(0.15f, 0.6f) * (1f - e(2.05f, 2.45f)); C.hy = 1.0f; C.ha = 10f; C.oy = 1.05f; C.mood = if (hit) Mood.LAUGH else Mood.GLAD; C.y = 0.12f * abs(sin(t * 9f)) * (1f - e(0.6f, 0.9f)); if (at(0.2f)) { g.snd("vv_thud", 0.7f, 0.7f); g.jolt(0.12f); g.puffs(tx + d * 0.5f, 0.1f, -1.1f, 14, 1.4f) }; if (at(0.65f)) g.snd("vv_roar", 0.4f, 1.7f)
                val bx = tx + d * 0.30f; val bz = -1.35f; val bend = e(0.85f, 1.25f) * (1f - e(1.85f, 2.1f)); val hx = bx - d * 0.05f - d * 0.10f * bend; val lick = e(1.32f, 1.72f); val hy = (0.2f + 2.95f * up) - 0.95f * bend + 0.45f * lick * bend; val hz = bz + 0.15f + 0.60f * bend
                prop("mound") { mv(bx, -0.9f + 1.0f * up, bz - 0.1f); scl(1.15f) }
                g.hose(bx, -0.4f + 0.9f * up, bz, bx + d * 0.42f, 0.4f + 1.9f * up, bz - 0.25f, hx, hy - 0.05f, hz - 0.22f, 0.40f, 0.21f, rgb(0x6F8F4A), 0.15f, false).kind = SKIN_HIDE
                prop("dhead") { mv(hx, hy, hz); rot(6f * sin(t * 5f), 0f, 0f, 1f); rot(38f * bend - 26f * lick * bend, 1f, 0f, 0f); scl(1.05f * big) }
                if (t in 1.20f..1.95f) { val q = min(e(1.20f, 1.36f), 1f - e(1.80f, 1.95f)); val y1 = 0.72f + 0.85f * lick; g.hose(hx, hy - 0.26f, hz + 0.55f, hx, hy - 0.55f + 0.2f * lick, hz + 0.95f, hx + (T.x - hx) * q, hy - 0.26f + (y1 - hy + 0.26f) * q, hz + 0.55f + (0.42f - hz - 0.55f) * q, 0.10f, 0.13f * q + 0.01f, rgb(0xD9737A), 0.60f, false).kind = SKIN_SMOOTH }
                if (at(1.32f)) g.snd("gz_splat_2", 0.6f, 0.8f); if (hit && !soft) { T.headNod = -20f; T.squashTo = 1.12f; T.y = 0.16f * arc(1.4f, 1.9f); T.mood = Mood.LAUGH; T.hy = 0.85f; T.oy = 0.85f; T.rollTo = 6f * sin(t * 26f); if (at(1.5f)) for (k in 0 until 8) g.part(ForestScene.FOAM, T.x, 1.3f, 0.35f, g.rf(0.03f, 0.055f), g.rf(-1f, 1f), g.rf(0.8f, 2f), g.rf(0f, 0.8f), 0.7f, 6f, 0f, 0.65f, 0.88f, 1f) } else if (t > 0.6f && !hit) { T.headTurn = 0f; T.headNod = -22f; T.gazeY = 1f }
            }
            Power.FLOWER -> { // une fleur géante, du pollen… atchoum !
                val up = pop(0.12f, 0.6f) * (1f - e(2.35f, 2.65f)); val open = pop(0.5f, 0.45f); val bx = tx + d * 0.42f; val nod = e(0.85f, 1.1f) * (1f - e(1.7f, 2.0f)); val hx = tx + d * 0.06f - d * 0.05f * sin(t * 3f); val hy = 2.45f * up - 0.20f * nod; C.hy = 0.95f; C.ha = 20f + 16f * sin(t * 14f); C.oy = 0.9f; C.mood = Mood.GLAD; if (at(0.14f)) g.snd("gz_newbush", 0.6f, 1.1f); if (at(0.5f)) g.snd("gz_watered", 0.5f, 1.2f)
                g.hose(bx, -0.1f, -0.62f, bx + d * 0.50f, 1.5f * up, -0.72f, hx, hy, -0.34f, 0.085f, 0.065f, rgb(0x6C9A3C), 0.15f, false).kind = SKIN_SMOOTH; for (k in 0..1) prop("leaf") { mv(bx + d * (0.10f + 0.06f * k), (0.35f + 0.5f * k) * up, -0.63f); rot((if (k == 0) 62f else -58f), 0f, 0f, 1f); scl(0.9f * up) }
                prop("petals") { mv(hx, hy, -0.28f); rot(48f * nod, 1f, 0f, 0f); rot(t * 30f, 0f, 0f, 1f); scl((1.25f * big * open * up.coerceAtMost(1f)).coerceAtLeast(0.01f)) }
                if (t in 0.9f..1.8f && pt < t) { g.glow(hx + g.rf(-0.35f, 0.35f), hy - 0.1f, 0.1f + g.rf(-0.1f, 0.3f), 0.075f, 1f, 0.82f, 0.25f, g.rf(-0.2f, 0.2f), -1.1f, 0.1f, 1f); if ((t * 60f).toInt() % 3 == 0) g.part(ForestScene.PETAL, hx + g.rf(-0.5f, 0.5f), hy, 0.1f, 0.07f, g.rf(-0.4f, 0.4f), -0.2f, 0.3f, 1.8f, 1.1f, 1.2f, 1f, 0.45f, 0.68f) }
                if (hit && !soft) sneeze(T, h, tx)
            }
            Power.DANCE -> { // la boule descend, la musique part : impossible de ne pas danser
                C.hy = 0.52f; C.hz = 0.36f; C.hx = 0.10f; C.ha = 62f; C.hout = -58f; C.oy = 0.50f + 0.10f * sin(t * 22f); C.oz = 0.42f; C.ox = 0.12f; C.y = 0.10f * abs(sin(t * 11f)); C.rollTo = 8f * sin(t * 11f); C.mood = Mood.LAUGH; C.headNod = 10f * sin(t * 11f)
                if (at(0.05f)) g.snd("vv_yahoo", 0.6f, 1.1f); for (k in 0..5) if (at(0.15f + k * 0.27f)) g.snd("mn_music_${1 + k % 7}", 0.6f, 1f); mirror(e(0f, 0.4f)); if (hit && !soft) dancing(T, t)
                if (pt < t && (t * 60f).toInt() % 9 == 0) note(C.x + d * 0.2f, 1.1f, d)
            }
            Power.GLOBE -> { // le globe roule, et l'autre devient tout plat
                val y0 = 0.66f * big; val roll = e(0.62f, 2.15f); val x = cx + d * 0.10f + d * (3.4f * ((t - 0.70f) / (2.2f - 0.70f)).coerceIn(0f, 1f)) - d * 0.30f * (1f - e(0.6f, 0.8f)) * e(0.45f, 0.6f); val drop = e(0.05f, 0.42f); val y = y0 + 3.2f * (1f - drop * drop) + 0.22f * arc(0.42f, 0.62f); if (at(0.42f)) { g.snd("vv_thud", 0.8f, 0.75f); g.jolt(0.14f); g.puffs(cx + d * 0.4f, 0.05f, 0f, 12, 1.4f) }; if (at(0.75f)) g.snd("gz_swish_5", 0.6f, 0.6f)
                val gx = x + d * 0.55f; val over = 0.34f * max(0f, 1f - abs(gx - tx) / 0.7f) * (if (soft) 0f else 1f); val out = e(2.1f, 2.5f); prop("globe") { mv(gx, y + over - 0.8f * out, 0.05f - 1.8f * out); rot(-d * (gx - cx) / 0.66f * 57.3f, 0f, 0f, 1f); rot(23f, 1f, 0f, 0f); scl(big * (1f - e(2.3f, 2.6f)).coerceAtLeast(0.01f)) }
                C.x = cx - d * 0.18f + d * 0.40f * arc(0.55f, 1.3f); C.hz = 0.52f; C.oz = 0.52f; C.hy = 0.68f; C.oy = 0.68f; C.hx = 0.24f; C.ox = 0.24f; C.leanTo = 22f * arc(0.5f, 1.3f); C.mood = if (t < 0.7f) Mood.FIERCE else Mood.LAUGH; C.stepL = max(0f, sin(t * 20f)) * arc(0.6f, 1.3f); C.stepR = max(0f, -sin(t * 20f)) * arc(0.6f, 1.3f); @Suppress("UNUSED_EXPRESSION") roll
                if (at(power.hit) && !soft) { g.snd("br_squeeze", 0.8f, 0.8f); ouch(T, 0.45f, 1.1f) }; if (hit && !soft) { val flat = 1f - e(power.hit + 0.50f, power.hit + 0.62f); T.squashTo = if (flat > 0.5f) 0.45f else 1f; if (at(power.hit + 0.56f)) { g.snd("vv_jump", 0.7f, 1.3f); T.squash.d = 14f }; T.y = 0.5f * arc(power.hit + 0.56f, power.hit + 1.0f); T.mood = if (flat > 0.5f) Mood.DIZZY else Mood.LAUGH; T.hx = 0.62f; T.ox = 0.62f }
            }
            Power.FOAM -> { // casque de pompier et grande lance à mousse
                val on = pop(0.05f, 0.3f) * (1f - e(2.2f, 2.45f)); C.armed = false; C.hy = 0.60f; C.hz = 0.46f; C.hx = 0.16f; C.oy = 0.54f; C.oz = 0.34f; C.ox = 0.14f; C.leanTo = 10f - 16f * arc(0.55f, 1.9f); C.mood = if (t < 0.5f) Mood.FIERCE else Mood.GLAD; C.x = cx - d * 0.10f * arc(0.5f, 1.9f) + 0.012f * sin(t * 70f) * arc(0.5f, 1.9f); if (at(0.05f)) g.snd("vv_pick1", 0.6f); if (at(0.5f)) g.snd("vv_splash", 0.6f, 1.1f); if (at(1.1f)) g.snd("vv_splash", 0.5f, 1.3f)
                if (has("helmet") != null) { System.arraycopy(C.head, 0, m, 0, 16); mv(0f, 0.36f, 0f); scl(max(0.01f, on)); g.put(has("helmet")!!, m, 0.4f, true, false) }
                val nx = cx + d * 0.55f + (C.x - cx); val ny = 0.72f; val nz = 0.28f; if (on > 0.05f) { g.hose(cx - d * 1.6f, 0.06f, 0.75f, cx - d * 0.2f, 0.02f, 1.0f, nx - d * 0.18f, ny - 0.05f, nz, 0.06f, 0.055f, rgb(0x6F7F38), 0.12f, false).kind = SKIN_SMOOTH; prop("nozzle") { mv(nx - d * 0.2f, ny - 0.04f, nz); rot(d * 84f, 0f, 1f, 0f); rot(-16f, 1f, 0f, 0f); scl(1.1f * on) } }
                if (t in 0.5f..1.75f && pt < t) for (k in 0..1) g.part(ForestScene.FOAM, nx + d * 0.2f, ny + 0.08f, nz, g.rf(0.05f, 0.10f), d * g.rf(2.6f, 3.4f), g.rf(1.2f, 1.9f), g.rf(-0.55f, -0.15f), 0.62f, 5f)
                if (t > 0.95f && !soft) { suds(T, e(0.95f, 1.75f) * big, t); T.hy = 0.8f; T.oy = 0.8f; T.mood = if (t < power.hit + 0.2f) Mood.OUCH else Mood.LAUGH; T.leanTo = -10f; T.x = tx + d * 0.12f * arc(0.9f, 2.4f) }
            }
            Power.HUG -> { // le gros câlin : tout le monde fond
                val go = e(0.30f, 0.95f); val back = e(1.75f, 2.15f); C.x = cx + d * 0.98f * (go - back); C.y = 0.14f * abs(sin(t * 13f)) * (1f - e(0.8f, 0.95f)) + 0.2f * arc(1.75f, 2.15f); C.armed = back > 0.6f; val sq = e(0.85f, power.hit) * (1f - back); C.hx = 0.62f - 0.42f * sq; C.ox = 0.62f - 0.42f * sq; C.hz = 0.36f + 0.18f * sq; C.oz = 0.36f + 0.18f * sq; C.hy = 0.62f; C.oy = 0.62f; C.mood = Mood.LAUGH; C.headTilt = -sd * 14f * sq; C.rollTo = 5f * sin(t * 6f) * sq; if (at(0.3f)) g.snd("vv_yahoo", 0.4f, 1.3f); if (at(power.hit)) { g.snd("vv_star", 0.6f, 0.9f); g.hearts((C.x + T.x) / 2f, 1.3f, 0.2f, 12); C.squash.v = 0.85f }; if (hit && pt < t && t < 1.8f && (t * 60f).toInt() % 6 == 0) g.hearts((C.x + T.x) / 2f, 1.3f, 0.2f, 1)
                if (!hit) { T.hy = 0.6f; T.mood = Mood.WOW } else if (!soft) { T.mood = Mood.LAUGH; T.armed = back > 0.6f; T.hx = 0.2f; T.ox = 0.2f; T.hz = 0.5f; T.oz = 0.5f; T.hy = 0.6f; T.oy = 0.6f; T.headTilt = sd * 14f * sq; T.rollTo = 5f * sin(t * 6f) * sq; T.squashTo = 1f - 0.07f * sq; T.bodySway(t, sq) }
            }
            Power.SNOW -> { // il tasse une boule, la pousse ; elle grossit en roulant, et l'autre se retrouve bonhomme de neige
                val pack = e(0.10f, 0.60f); val push = e(0.72f, 0.88f); val x0 = cx + d * 0.62f; val u = ((t - 0.76f) / (power.hit - 0.76f)).coerceIn(0f, 1f); val go = u * u * (0.55f + 0.45f * u)
                C.armed = t > 1.5f; C.quick = 24f; C.leanTo = if (t < 0.60f) 24f * e(0f, 0.18f) else if (t < 0.74f) -10f else 30f * push * (1f - e(1.15f, 1.45f)); C.crouch = 0.12f * arc(0f, 0.75f); C.hx = 0.17f; C.ox = 0.17f; C.x = cx + d * 0.12f * push * (1f - e(1.3f, 1.7f))
                if (t < 0.62f) { C.hy = 0.34f + 0.08f * sin(t * 26f); C.oy = 0.34f - 0.08f * sin(t * 26f); C.hz = 0.52f; C.oz = 0.52f; C.mood = Mood.GLAD; C.headNod = 16f } else if (t < 1.25f) { C.hy = 0.52f; C.oy = 0.52f; C.hz = 0.30f + 0.32f * push; C.oz = 0.30f + 0.32f * push; C.mood = Mood.FIERCE; C.stepR = 0.6f * arc(0.70f, 1.05f) } else { C.hx = 0.50f; C.ox = 0.50f; C.hy = 0.98f + 0.08f * sin(t * 17f); C.oy = 0.98f - 0.08f * sin(t * 17f); C.mood = Mood.LAUGH; C.y = 0.10f * abs(sin((t - 1.25f) * 9f)) }
                if (t in 0.08f..0.62f && pt < t) for (k in 0..1) { val a = g.rf(0f, TAU); flake(x0 + cos(a) * 0.5f, g.rf(0.05f, 0.9f), 0.12f + sin(a) * 0.4f, -cos(a) * 1.5f, g.rf(-0.7f, 0.3f), -sin(a) * 1.1f) }
                val r0 = 0.30f * pack; val r1 = 0.60f * big; val end = if (soft) (h / 0.42f).coerceIn(0f, 1f) else 0f; val bx = if (u < 1f) x0 + (tx - x0) * go else tx + d * 1.35f * end; val r = (r0 + (r1 - 0.30f) * go) * (1f - 0.10f * end)
                if (r > 0.02f && (!hit || soft && end < 1f)) { prop("snowball") { mv(bx, r + 0.05f * abs(sin(go * 9f)) * u, 0.12f - 0.12f * go - 0.9f * end); rot(-d * ((bx - x0) / 0.44f + (if (t < 0.7f) 0.5f * sin(t * 13f) else 0f)) * 57.3f, 0f, 0f, 1f); rot(20f, 0f, 1f, 0f); scl(r) }
                    if (u > 0f && pt < t) { flake(bx - d * r * 0.6f, 0.08f, 0.1f, -d * g.rf(0.2f, 1.2f), g.rf(0.6f, 1.6f), g.rf(-0.2f, 0.9f)); if ((t * 60f).toInt() % 3 == 0) powder(bx - d * r * 0.5f, 0.08f, 0.15f, 1, 0.4f) } }
                if (soft && at(power.hit + 0.42f)) { powder(bx, 0.35f, -0.9f, 14, 1.5f); for (k in 0 until 12) flake(bx, 0.4f, -0.9f, g.rf(-1.6f, 1.6f), g.rf(0.8f, 2.6f), g.rf(-0.4f, 1.2f)) }
                if (!hit) { if (u > 0.2f) { T.leanTo = -12f; T.stepL = max(0f, sin(t * 26f)) * 0.5f; T.stepR = max(0f, -sin(t * 26f)) * 0.5f } } else if (!soft) { if (at(power.hit)) { ouch(T, 0.62f, 0.8f); powder(tx, 0.6f, 0.2f, 14, 1.6f) }; frozen(o, T, h, tx) }
            }
            Power.LULLABY -> { // la lune descend, une petite musique, et voilà qu'il dort
                val k = e(0f, 0.55f) * (1f - e(1.7f, 2.0f)); night(tx, k); C.hy = 0.92f + 0.10f * sin(t * 5f); C.hx = 0.42f + 0.10f * cos(t * 5f); C.ha = 30f * sin(t * 5f); C.oy = 0.85f - 0.10f * sin(t * 5f); C.rollTo = 6f * sin(t * 5f); C.mood = if (sin(t * 5f) > 0f) Mood.GLAD else Mood.LAUGH; for (q in 0..3) if (at(0.1f + q * 0.36f)) g.snd("mn_home_${1 + q}", 0.55f, 0.9f); if (pt < t && (t * 60f).toInt() % 11 == 0) note(C.x + d * 0.3f, 1.2f, d)
                if (!hit) { val q = e(0.4f, 1.1f); T.mood = if (q > 0.35f) Mood.SLEEP else Mood.CALM; T.headNod = -16f * arc(0.5f, 1.0f) + 10f * q; T.oy = 0.5f + 0.5f * arc(0.5f, 1.05f); T.ox = 0.2f; T.oz = 0.42f; T.hy = 0.4f; T.leanTo = 2f; T.eyeWide = 1f } else if (!soft) asleep(T, h, tx)
            }
        }
    }
    private fun bz(a: Float, b: Float, c: Float, u: Float) = (1 - u) * (1 - u) * a + 2 * u * (1 - u) * b + u * u * c
    private fun Rig.bodySway(t: Float, k: Float) { leanTo = 6f * k; headNod = 4f * sin(t * 6f) * k }

    // ------------------------------------------------------------------ ce qui dure après le numéro
    private fun hoop(k: Int, r: Rig, s: Float, t: Float) = prop("S$k") { mv(r.x + 0.02f * sin(t * 9f + k), r.y + (0.24f + 0.23f * k) * (0.9f + 0.05f * k), 0.01f * cos(t * 7f)); rot(6f * sin(t * 9f + k * 2f), 0f, 0f, 1f); rot(5f * cos(t * 8f + k), 1f, 0f, 0f); rot(k * 40f, 0f, 1f, 0f); scl(s) }
    private fun pinned(r: Rig, t: Float) { r.hx = 0.20f; r.ox = 0.20f; r.hy = 0.40f; r.oy = 0.40f; r.hz = 0.16f; r.oz = 0.16f; r.ha = 8f; r.hout = 0f; r.rollTo = 10f * sin(t * 13f); r.twistTo = 14f * sin(t * 17f); r.mood = if (sin(t * 5f) > 0f) Mood.WOW else Mood.LAUGH; r.stepL = max(0f, sin(t * 13f)) * 0.4f; r.stepR = max(0f, -sin(t * 13f)) * 0.4f }
    private fun dancing(r: Rig, t: Float) { val b = t * 11f; r.mood = Mood.LAUGH; r.y = 0.10f * abs(sin(b)); r.rollTo = 14f * sin(b); r.twistTo = 20f * sin(b); r.hy = 0.72f + 0.34f * sin(b); r.oy = 0.72f - 0.34f * sin(b); r.hx = 0.52f; r.ox = 0.52f; r.ha = -8f + 10f * sin(b); r.hz = 0.04f; r.hout = 16f; r.stepL = max(0f, sin(b)) * 0.7f; r.stepR = max(0f, -sin(b)) * 0.7f; r.headTilt = -12f * sin(b); r.squashTo = 1f + 0.07f * cos(b * 2f); r.quick = 26f; r.spin = 360f * sstep(0.75f, 1f, (t * 0.7f) % 1f) }
    private fun sneeze(r: Rig, h: Float, x: Float) { val u = (h % 0.85f) / 0.85f; val back = sstep(0f, 0.6f, u); val go = sstep(0.64f, 0.70f, u); r.headNod = -26f * back + 58f * go; r.leanTo = -12f * back + 34f * go; r.puff = 1f + 0.12f * back * (1f - go); r.mood = if (go > 0.1f) Mood.OUCH else Mood.SLEEP; r.talk = if (go > 0.1f) 0.9f else 0.6f * back; r.oy = 0.80f; r.oz = 0.42f; r.ox = 0.14f; r.quick = 34f; r.y = 0.16f * sin(PIF * sstep(0.64f, 1f, u)); if (u in 0.66f..0.71f) { g.puffs(x - r.hs * 0.0f + (if (r.yaw > 0f) 0.45f else -0.45f), 1.0f, 0.35f, 3, 1.3f); r.squash.d -= 2f; if (u < 0.685f) { g.snd("vv_splash", 0.35f, 1.6f); val sd = if (x < 0f) -1 else 1; ArenaSound.say { sneeze(it, sd) } } } }
    private fun suds(r: Rig, k: Float, t: Float) { if (k <= 0.02f) return; prop("suds") { mv(r.x + 0.015f * sin(t * 22f), r.y - 0.02f, 0f); rot(r.yaw, 0f, 1f, 0f); scl((0.55f + 0.5f * k) * min(1f, k * 3f)) } }
    /** Un grumeau et un nuage de neige. */
    private fun flake(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, s: Float = g.rf(0.012f, 0.032f)) { g.part(ForestScene.FOAM, x, y, z, s, vx, vy, vz, 0.8f, 6f, 0.4f, 0.95f, 0.97f, 1f) }
    private fun powder(x: Float, y: Float, z: Float, n: Int, v: Float) { for (k in 0 until n) { val a = k * TAU / n + g.rf(0f, 1f); g.part(ForestScene.PUFF, x + cos(a) * 0.16f, y, z + sin(a) * 0.12f, g.rf(0.11f, 0.19f), cos(a) * v * g.rf(0.5f, 1.1f), g.rf(0.1f, 0.7f), sin(a) * v * 0.6f, g.rf(0.5f, 0.9f), 0f, 2.2f, 0.93f, 0.96f, 1f) } }
    /** Bonhomme de neige, tout raide, [h] secondes durant ; puis il se secoue et tout s'envole. */
    private fun frozen(f: Fighter, r: Rig, h: Float, x: Float) { val n = g.toonOf(f).let { it.a to it.look }; val a = n.first; val off = THAW; val was = h - (t - pt)
        if (h < off) { val shake = sstep(off - 0.32f, off, h); r.mood = if (h < 0.20f) Mood.OUCH else if (shake > 0f) Mood.FIERCE else Mood.WOW; r.leanTo = 0f; r.rollTo = 0f; r.squashTo = 1f; r.quick = 40f; r.hx = 0.86f; r.ox = 0.86f; r.hy = 0.70f; r.oy = 0.70f; r.hz = 0.10f; r.oz = 0.10f; r.ha = -4f; r.hout = 4f; r.polite = 0f; r.gazeX = sin(h * 9f) * 0.9f; r.gazeY = -0.2f; r.headTurn = 0f; r.headNod = 0f; r.headTilt = 0f
            r.wheel = 7f * sin(h * 12f) * (1f - shake); r.spin = 13f * sin(h * 62f) * shake; r.x = x + 0.018f * sin(h * 75f) * shake
            val u = (h / 0.20f).coerceIn(0f, 1f) - 1f; val k = 1f + 2.7f * u * u * u + 1.7f * u * u; val w = (a.body[0].d + 0.15f) * k * (1f + 0.04f * shake * sin(h * 50f))
            has("snowman")?.let { System.arraycopy(r.root, 0, m, 0, 16); Matrix.scaleM(m, 0, w / 0.56f, (a.scarfY - 0.03f) * k, w / 0.56f); g.put(it, m, 0.4f, true, false) }
            if (n.second.hat == Hat.NONE || n.second.hat == Hat.GLASSES) has("snowcap")?.let { System.arraycopy(r.head, 0, m, 0, 16); mv(0f, 0.31f, 0f); scl(a.girth * 1.10f * k); g.put(it, m, 0.4f, true, false) }
            has("carrot")?.let { System.arraycopy(r.bones, Bone.HEAD * 16, m, 0, 16); mv(0f, a.nose[0], a.nose[1] + a.nose[4] * 0.6f); rot(-6f, 1f, 0f, 0f); scl(k * (0.7f + a.girth)); g.put(it, m, 0.3f, true, false) }
            if (shake > 0f && pt < t) flake(x + g.rf(-0.4f, 0.4f), g.rf(0.3f, 1.1f), 0.35f, g.rf(-2f, 2f), g.rf(0.4f, 2f), g.rf(0f, 1f))
        } else { r.wheel = 0f; r.mood = Mood.LAUGH; r.twistTo = 26f * sin(h * 34f) * sstep(off + 0.45f, off, h); r.y = 0.26f * sin(PIF * ((h - off) / 0.42f).coerceIn(0f, 1f)); r.hy = 0.92f; r.oy = 0.92f; r.hx = 0.6f; r.ox = 0.6f; r.quick = 28f
            if (was < off) { r.squash.v = 1.35f; powder(x, 0.65f, 0.1f, 18, 2.0f); for (k in 0 until 34) { val q = g.rf(0f, TAU); flake(x + cos(q) * 0.35f, g.rf(0.2f, 1.2f), 0.1f + sin(q) * 0.3f, cos(q) * g.rf(1f, 3f), g.rf(0.8f, 3.2f), sin(q) * 0.7f, g.rf(0.014f, 0.046f)) } }
            has("carrot")?.let { val q = h - off; if (q < 0.8f) { Matrix.setIdentityM(m, 0); mv(x + (if (x < 0f) -0.5f else 0.5f) * q, 1.15f + 2.4f * q - 4.6f * q * q, 0.55f + 0.5f * q); rot(q * 620f, 1f, 0.3f, 0f); g.put(it, m, 0.3f, true, false) } } } }
    private fun asleep(r: Rig, h: Float, x: Float) { r.mood = Mood.SLEEP; r.armed = true; r.ha = 130f; r.hy = 0.34f; r.oy = 0.34f; r.hz = 0.2f; r.leanTo = 10f + 4f * sin(h * 3f); r.headNod = 16f + 6f * sin(h * 3f); r.headTilt = 18f; r.rollTo = 5f * sin(h * 1.7f); r.squashTo = 0.92f + 0.05f * sin(h * 3f); r.quick = 6f; val q = h * 3f / TAU % 1f; if (q < 0.10f || q in 0.36f..0.46f) ArenaSound.say { snore(it, q > 0.3f) }
        if (has("cap") != null) { System.arraycopy(r.head, 0, m, 0, 16); mv(0f, 0.34f, -0.02f); rot(-10f, 1f, 0f, 0f); scl(1.12f * sstep(0f, 0.25f, h)); g.put(has("cap")!!, m, 0.4f, true, false) }; if ((h * 60f).toInt() % 34 == 0) g.part(ForestScene.ZED, x + 0.35f, 1.55f, 0.25f, 0.11f, 0.22f, 0.55f, 0f, 1.3f, 0f, 0f) }
    private fun night(x: Float, k: Float) { if (k > 0.01f) prop("moon", 0f, false) { mv(x * 0.55f, 4.4f - 1.75f * k, -0.7f); rot(10f * sin(g.time() * 1.6f), 0f, 0f, 1f); rot(24f, 0f, 0f, 1f); scl(1.1f) } }
    private fun mirror(k: Float) { if (k > 0.01f) prop("disco", 0f, false) { mv(0f, 4.6f - 1.75f * k, -0.6f); rot(g.time() * 70f, 0f, 1f, 0f); scl(1.0f) } }
    private fun note(x: Float, y: Float, d: Int) { val c = rainbow[(t * 10f).toInt() % 6]; g.part(ForestScene.NOTE, x, y, 0.35f, 0.12f, d * g.rf(0.3f, 1f), g.rf(0.6f, 1.2f), 0.1f, 1.2f, 0f, 0.4f, c[0], c[1], c[2]) }

    /** Posture de celui qui est encore occupé ; [t] secondes depuis la fin du numéro. */
    fun held(f: Fighter, r: Rig, t: Float) {
        val x = f.side * ArenaScene.MARK; r.quick = 18f
        when (f.held) {
            Power.SHAPES -> pinned(r, t)
            Power.DANCE -> dancing(r, t)
            Power.FLOWER -> sneeze(r, t, x)
            Power.SNOW -> { r.mood = if (t < 0.45f) Mood.GLAD else Mood.LAUGH; r.rollTo = 3f * sin(t * 42f); r.twistTo = 5f * sin(t * 47f); r.hx = 0.14f; r.ox = 0.14f; r.hy = 0.56f; r.oy = 0.56f; r.hz = 0.40f; r.oz = 0.40f; r.crouch = 0.04f }      // brrr
            Power.FOAM -> { r.mood = Mood.LAUGH; r.rollTo = 9f * sin(t * 24f); r.twistTo = 16f * sin(t * 24f); r.hy = 0.7f; r.oy = 0.7f }
            Power.LULLABY -> { r.mood = Mood.SLEEP }
            else -> { r.mood = Mood.DIZZY; r.rollTo = 12f * sin(t * 7f); r.leanTo = 8f * cos(t * 7f); r.headTilt = 16f * sin(t * 7f + 1f); r.hx = 0.55f; r.ox = 0.55f; r.stepL = max(0f, sin(t * 7f)) * 0.4f; r.stepR = max(0f, -sin(t * 7f)) * 0.4f }
        }
    }
    private fun leftover(f: Fighter, r: Rig, t: Float) {
        val x = f.side * ArenaScene.MARK
        when (f.held) {
            Power.SHAPES -> for (k in 0..2) hoop(k, r, 1f, t)
            Power.DANCE -> { mirror(1f); if ((t * 60f).toInt() % 14 == 0) note(x, 1.2f, -f.side) }
            Power.FOAM -> suds(r, 1f - 0.5f * sstep(f.hold * 0.6f, f.hold, t), t)
            Power.LULLABY -> { night(x, 1f - sstep(f.hold - 0.4f, f.hold, t)); asleep(r, t, x) }
            Power.START, Power.RAINBOW, Power.SHOUT, Power.DINO -> for (k in 0..3) { val a = t * 5f + k * TAU / 4f; orbit(r, a) }
            else -> {}
        }
    }
    private fun orbit(r: Rig, a: Float) = g.halo(r.top[0] + cos(a) * 0.44f, r.top[1] + 0.12f, r.top[2] + sin(a) * 0.40f, 0.085f, a)

    fun lights(l: ToyLight) {
        if (glade < 0.02f) return
        val moon = power == Power.LULLABY; val t = g.time()
        if (moon) { l.spot(0, 0f, 5f, 2f, 0f, 0.4f, 0f, 0.7f, 0.9f * glade, 1.0f * glade, 1.7f * glade); return }
        for (k in 0..3) { val a = t * (1.1f + 0.2f * k) + k * TAU / 4f; val c = rainbow[(k * 2 + (t * 1.5f).toInt()) % 6]; l.spot(k, cos(a) * 2f, 5.2f, 1.6f + sin(a), cos(a + 1.6f) * 1.1f, 0.4f, sin(a * 1.3f) * 0.7f, 0.33f, (1.2f + 2.6f * c[0] * c[0]) * glade, (0.9f + 2.6f * c[1] * c[1]) * glade, (0.5f + 2.6f * c[2] * c[2]) * glade) }
    }
}
