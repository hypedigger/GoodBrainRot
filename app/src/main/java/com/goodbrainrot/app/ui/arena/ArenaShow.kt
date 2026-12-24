package com.goodbrainrot.app.ui.arena

import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.ToyLight
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.mat
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val TAU = 6.2831853f
private const val PIF = 3.1415927f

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
    private var disco = 0f
    private val twins = arrayOf(Rig(-1), Rig(-1)); private val twinsR = arrayOf(Rig(1), Rig(1))
    private val m = FloatArray(16)
    private val rainbow = listOf(0xFF4D5E, 0xFF9A3D, 0xFFD93D, 0x4CCB6B, 0x3F9DF2, 0x9A62EA).map { rgb(it.toLong()) }

    fun reset() { cast = null; wide = 1f; dim = 0f; disco = 0f; tall = 0f }
    fun start(s: ArenaSim, f: Fighter) { cast = f; power = f.cast; level = f.castLevel; pt = 0f; t = 0f; @Suppress("UNUSED_EXPRESSION") s }

    // ================================================================== accessoires
    fun build(b: MB) { b0 = b; prepare(listOf(Power.START)) }
    private fun make(k: String, block: MB.() -> Unit) { if (k in mesh) return; val b = b0!!; b.clear(); b.block(); mesh[k] = b.build().also { g.warm(listOf(it)) } }
    private fun torus(r: Float, q: Float, sides: Int = 0): MB.() -> Unit = { rope(FloatArray((if (sides == 0) 33 else sides * 4 + 1) * 3) { i -> val n = if (sides == 0) 32 else sides * 4; val k = (i / 3) % n
        val (x, y) = if (sides == 0) cos(k * TAU / n) * r to sin(k * TAU / n) * r else { val c = k / 4; val f = (k % 4) / 4f; val a = (c + 0.5f) * TAU / sides - PIF / 2f; val e = (c + 1.5f) * TAU / sides - PIF / 2f; (cos(a) + (cos(e) - cos(a)) * f) * r * 1.2f to (sin(a) + (sin(e) - sin(a)) * f) * r * 1.2f }
        when (i % 3) { 0 -> x; 1 -> 0f; else -> y } }, q, q, 14, if (sides == 0) 2 else 3) }
    /** Grosse lettre ou gros chiffre en mousse, tracé au boudin ; traits séparés par des listes. */
    private fun glyph(k: String, c: FloatArray, vararg strokes: FloatArray) = make(k) { mat(0.55f) { paint(c); for (s in strokes) rope(FloatArray(s.size / 2 * 3) { i -> when (i % 3) { 0 -> s[i / 3 * 2] * 0.36f; 1 -> s[i / 3 * 2 + 1] * 0.36f; else -> 0f } }, 0.105f, 0.105f, 14, 5) } }
    private fun arcOf(cx: Float, cy: Float, rx: Float, ry: Float, a0: Float, a1: Float, n: Int = 8) = FloatArray((n + 1) * 2) { i -> val a = Math.toRadians((a0 + (a1 - a0) * (i / 2) / n).toDouble()).toFloat(); if (i % 2 == 0) cx + cos(a) * rx else cy + sin(a) * ry }

    /** Fabrique ce qu'il faut pour ces pouvoirs (fil d'arrière-plan). */
    fun prepare(ps: List<Power>) {
        val white = floatArrayOf(1f, 1f, 1f); val ink = rgb(0x1B1420)
        for (p in ps) when (p) {
            Power.START, Power.SHOUT -> make("ring") { mat(0.4f) { paint(white); torus(1f, 0.055f)() } }
            Power.LETTERS -> { // les trois premières lettres : A B C, ou А Б В en russe
                glyph("L0", rainbow[0], floatArrayOf(-0.8f, -1f, 0f, 1f), floatArrayOf(0f, 1f, 0.8f, -1f), floatArrayOf(-0.45f, -0.25f, 0.45f, -0.25f))
                val low = arcOf(-0.1f, -0.5f, 0.75f, 0.5f, 90f, -90f); val bar = floatArrayOf(-0.6f, 1f, -0.6f, 0f, -0.6f, -1f); val hi = arcOf(-0.1f, 0.5f, 0.62f, 0.5f, 90f, -90f)
                if (java.util.Locale.getDefault().language == "ru" || com.goodbrainrot.app.audio.Tts.currentLocale().language == "ru") {
                    glyph("L1", rainbow[4], bar, floatArrayOf(-0.6f, 1f, 0.6f, 1f), floatArrayOf(-0.6f, 0f, -0.1f, 0f), low, floatArrayOf(-0.6f, -1f, -0.1f, -1f))
                    glyph("L2", rainbow[3], bar, floatArrayOf(-0.6f, 1f, -0.1f, 1f), hi, floatArrayOf(-0.6f, 0f, -0.1f, 0f), low, floatArrayOf(-0.6f, -1f, -0.1f, -1f))
                } else { glyph("L1", rainbow[4], bar, floatArrayOf(-0.6f, 1f, -0.1f, 1f), hi, floatArrayOf(-0.6f, 0f, -0.1f, 0f), low, floatArrayOf(-0.6f, -1f, -0.1f, -1f)); glyph("L2", rainbow[3], arcOf(0.1f, 0f, 0.85f, 1f, 48f, 312f, 12)) }
            }
            Power.NUMBERS, Power.TWINS -> { glyph("N1", rainbow[1], floatArrayOf(-0.4f, 0.6f, 0.08f, 1f), floatArrayOf(0.08f, 1f, 0.08f, 0f, 0.08f, -1f), floatArrayOf(-0.4f, -1f, 0.55f, -1f))
                glyph("N2", rainbow[4], floatArrayOf(-0.6f, 0.5f, -0.42f, 0.9f, 0.05f, 1.02f, 0.52f, 0.8f, 0.55f, 0.35f, 0.15f, -0.25f, -0.6f, -1f), floatArrayOf(-0.6f, -1f, 0.65f, -1f))
                glyph("N3", rainbow[5], floatArrayOf(-0.55f, 0.75f, -0.1f, 1.02f, 0.42f, 0.85f, 0.45f, 0.35f, -0.05f, 0.05f), floatArrayOf(-0.05f, 0.05f, 0.5f, -0.15f, 0.6f, -0.6f, 0.15f, -1f, -0.6f, -0.75f)) }
            Power.SHAPES -> { make("S0") { mat(0.55f) { paint(rainbow[4]); torus(0.44f, 0.085f)() } }; make("S1") { mat(0.55f) { paint(rainbow[1]); torus(0.44f, 0.085f, 4)() } }; make("S2") { mat(0.55f) { paint(rainbow[3]); torus(0.46f, 0.085f, 3)() } } }
            Power.BUMPER -> make("car") {
                mat(0.95f) { paint(rgb(0xF5473F)); pebble(0f, 0.30f, 0f, 0.44f, 0.24f, 0.62f, 24, 34, 3f); paint(rgb(0xFFF2E0)); pebble(0f, 0.50f, 0.02f, 0.30f, 0.05f, 0.36f, 12, 24, 2.6f) }
                mat(0.45f) { paint(rgb(0x3A3550)); val n = 32; rope(FloatArray((n + 1) * 3) { i -> val a = (i / 3) * TAU / n; when (i % 3) { 0 -> cos(a) * 0.52f; 1 -> 0.20f; else -> sin(a) * 0.70f } }, 0.10f, 0.10f, 14, 2); for (x in intArrayOf(-1, 1)) for (z in intArrayOf(-1, 1)) { push(); translate(x * 0.40f, 0.12f, z * 0.40f); pebble(0f, 0f, 0f, 0.08f, 0.13f, 0.13f, 12, 16, 2.4f); pop() } }
                mat(1f, 0.25f) { paint(rgb(0xFFE680)); for (x in intArrayOf(-1, 1)) pebble(x * 0.22f, 0.36f, 0.56f, 0.075f, 0.075f, 0.05f, 12, 16) }
                mat(0.7f) { paint(rgb(0xFFC42E)); rope(floatArrayOf(0f, 0.3f, -0.5f, 0f, 0.8f, -0.56f, 0f, 1.35f, -0.60f), 0.022f, 0.02f, 8, 3); paint(rgb(0x4C8BF5)); pebble(0f, 1.38f, -0.60f, 0.06f, 0.06f, 0.06f, 10, 12); push(); translate(0f, 1.36f, -0.60f); paint(rgb(0xFFD93D)); for (k in 0..0) { push(); translate(0f, -0.14f, -0.2f); rotate(90f, 0f, 1f, 0f); puffy(0.02f, 40, 4, starEdge(0.17f)); pop() }; pop() }
            }
            Power.DINO -> {
                make("dhead") { mat(0.5f) { val c = rgb(0x5FBF6A); val p2 = rgb(0xCDEFA8); paint(c); pebble(0f, 0f, 0f, 0.34f, 0.32f, 0.36f, 26, 34, 2.3f); pebble(0f, -0.10f, 0.32f, 0.31f, 0.21f, 0.30f, 24, 32, 2.5f) { _, y, _ -> paintMix(c, p2, sstep(0.05f, 0.25f, -y)) }; paint(rgb(0x2F7C48)); for (x in intArrayOf(-1, 1)) pebble(x * 0.10f, 0.02f, 0.59f, 0.026f, 0.030f, 0.02f, 8, 10)
                    paint(rgb(0xFFB03A)); for (k in 0..2) pebble(0f, 0.32f - k * 0.06f, -0.05f - k * 0.16f, 0.035f, 0.11f, 0.10f, 12, 14, 1.8f) }
                    mat(1f) { for (x in intArrayOf(-1, 1)) { paint(white); pebble(x * 0.20f, 0.20f, 0.20f, 0.115f, 0.13f, 0.09f, 14, 18, 2f); paint(ink); pebble(x * 0.205f, 0.19f, 0.268f, 0.066f, 0.082f, 0.034f, 12, 16, 2f); paint(white); pebble(x * 0.205f + 0.022f, 0.225f, 0.298f, 0.021f, 0.024f, 0.01f, 8, 10) } }
                    mat(0.4f) { paint(rgb(0x7E1B2E)); pebble(0f, -0.155f, 0.56f, 0.20f, 0.045f, 0.075f, 12, 24, 2.4f) } }
                make("mound") { mat(0.4f) { paint(rgb(0x5FBF6A)); pebble(0f, -0.1f, 0f, 0.62f, 0.55f, 0.55f, 22, 30, 2.2f); paint(rgb(0xFFB03A)); for (k in 0..2) pebble(0f, 0.44f - k * 0.12f, -0.12f - k * 0.2f, 0.05f, 0.14f, 0.13f, 12, 14, 1.8f) } }
            }
            Power.FLOWER -> { make("petals") { mat(0.45f) { for (k in 0 until 9) { push(); rotate(k * 40f, 0f, 0f, 1f); translate(0f, 0.36f, 0f); rotate(18f, 1f, 0f, 0f); pebble(0f, 0f, 0f, 0.155f, 0.27f, 0.045f, 18, 20, 2.1f) { _, y, _ -> paintMix(rgb(0xFF5FA2), rgb(0xFFC1DC), sstep(-0.4f, 0.8f, y)) }; pop() }; paint(rgb(0xFFC42E)); pebble(0f, 0f, 0.04f, 0.20f, 0.20f, 0.11f, 18, 24, 2.2f); paint(rgb(0xE8992A)); for (k in 0 until 14) { val a = k * 2.4f; val r = 0.045f * kotlin.math.sqrt(k + 0.5f); pebble(cos(a) * r, sin(a) * r, 0.145f - r * r * 1.2f, 0.018f, 0.018f, 0.014f, 6, 8) } } }
                make("leaf") { mat(0.45f) { paint(rgb(0x55B84B)); pebble(0f, 0.24f, 0f, 0.13f, 0.27f, 0.03f, 18, 20, 1.9f) } } }
            Power.DANCE -> make("disco") { mat(1f, 0.10f) { val n = 13; for (i in 0 until n) { val ph = PIF * (i + 0.5f) / n; val c = max(3, (sin(ph) * 26f).toInt()); for (j in 0 until c) { val th = j * TAU / c + i * 0.3f; val q = 0.72f + 0.28f * SN.hash(i, j, 3); paint(floatArrayOf(0.80f * q, 0.86f * q, 1f * q)); push(); rotate(Math.toDegrees(th.toDouble()).toFloat(), 0f, 1f, 0f); rotate(Math.toDegrees(ph.toDouble()).toFloat() - 90f, 1f, 0f, 0f); brick(0f, 0f, 0.405f, 0.041f, 0.041f, 0.012f, 0.008f); pop() } } }; mat(0.5f) { paint(rgb(0x5B5480)); pebble(0f, 0f, 0f, 0.395f, 0.395f, 0.395f, 18, 24, 2f); rope(floatArrayOf(0f, 0.38f, 0f, 0f, 1.5f, 0f, 0f, 4f, 0f), 0.014f, 0.014f, 6, 2) } }
            Power.GLOBE -> make("globe") { mat(0.85f) { val sea = rgb(0x2E8FE8); val land = rgb(0x67C24E); val sand = rgb(0xF4DC8A); pebble(0f, 0f, 0f, 0.66f, 0.66f, 0.66f, 64, 90, 2f) { x, y, z -> val n = SN.fbm3(x * 1.7f + 5f, y * 1.7f + 2f, z * 1.7f + 9f, 4, 7); if (abs(y) > 0.90f) paint(white) else if (n > 0.535f) paint(land, 0.95f + 0.1f * y) else if (n > 0.51f) paint(sand) else paint(sea) } } }
            Power.FOAM -> { make("helmet") { mat(0.9f) { paint(rgb(0xE83B34)); pebble(0f, 0.02f, -0.02f, 0.34f, 0.24f, 0.36f, 20, 30, 2.2f); pebble(0f, -0.05f, 0.02f, 0.42f, 0.03f, 0.50f, 12, 34, 2.2f); paint(rgb(0xFFC42E)); push(); translate(0f, 0.10f, 0.33f); rotate(-20f, 1f, 0f, 0f); puffy(0.03f, 40, 4, starEdge(0.10f, 0.65f)); pop() } }
                make("nozzle") { mat(0.8f) { paint(rgb(0xFFC42E)); push(); rotate(90f, 1f, 0f, 0f); lathe(floatArrayOf(-0.02f, 0f, 0.10f, 0.26f, 0.38f, 0.40f, 0.40f), floatArrayOf(0f, 0.05f, 0.055f, 0.045f, 0.075f, 0.08f, 0.0f), 24); pop() } }
                make("suds") { mat(0.35f) { for (k in 0 until 30) { val y = 1f - 2f * (k + 0.5f) / 30f; val r = kotlin.math.sqrt(1f - y * y); val a = k * 2.39996f; val s = 0.15f + 0.05f * SN.hash(k, 3, 1); paint(white, 0.97f + 0.03f * SN.hash(k, 1, 2)); if (sin(a) * r > 0.55f && y > 0.05f) continue; pebble(cos(a) * r * 0.44f, 0.62f + y * 0.60f, sin(a) * r * 0.42f, s, s, s, 10, 12, 2f) } } } }
            Power.LULLABY -> { make("moon") { mat(0.7f, 0.30f) { paint(rgb(0xFFE58A)); for (s in intArrayOf(-1, 1)) rope(FloatArray(27) { i -> val a = PIF + s * (i / 3) / 8f * 2.2f; when (i % 3) { 0 -> cos(a) * 0.36f + 0.1f; 1 -> sin(a) * 0.36f; else -> 0f } }, 0.175f, 0.03f, 16, 4) } }
                make("cap") { mat(0.25f) { paint(rgb(0x5F7BEA)); rope(floatArrayOf(0f, 0f, 0f, 0.02f, 0.16f, -0.02f, 0.14f, 0.27f, -0.06f, 0.32f, 0.20f, -0.05f, 0.38f, 0.02f, -0.02f), 0.24f, 0.03f, 24, 6); paint(white); val n = 24; rope(FloatArray((n + 1) * 3) { i -> val a = (i / 3) * TAU / n; when (i % 3) { 0 -> cos(a) * 0.24f; 1 -> -0.01f; else -> sin(a) * 0.24f } }, 0.055f, 0.055f, 10, 2); pebble(0.39f, -0.03f, -0.02f, 0.07f, 0.07f, 0.07f, 12, 14) } } }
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
        dim += ((if (dark) 1f else 0f) - dim) * min(1f, dt * 5f); disco += ((if (dark) 1f else 0f) - disco) * min(1f, dt * 4f)
        wide += ((if (busy && (power == Power.GIANT || power == Power.DINO || power == Power.RAINBOW || power == Power.FLOWER)) 1.16f else if (busy) 1.05f else 1f) - wide) * min(1f, dt * 4f)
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
        if (!hit && !(o.act == Act.HOP)) { T.mood = Mood.WOW; T.eyeWide = 1.12f; T.gazeX = d * 0.8f; T.leanTo = -7f; T.hy = 0.62f; T.oy = 0.62f }
        else if (hit && !soft) { T.mood = if (h < 0.18f) Mood.OUCH else Mood.LAUGH }
        when (power) {
            Power.START -> { // toupie : il tourne, tourne, et l'autre s'y met aussi
                if (t < 0.35f) { C.squashTo = 0.78f; C.twistTo = sd * 40f; C.mood = Mood.FIERCE } else { val k = e(0.35f, 1.6f); C.spin = d * 360f * 5f * k; C.x = cx + d * 1.0f * e(0.45f, 1.0f) - d * 1.0f * e(1.45f, 1.9f); C.y = 0.10f * arc(0.4f, 1.6f); C.hx = 0.66f; C.ox = 0.66f; C.hy = 0.6f; C.oy = 0.6f; C.ha = 88f; C.hout = 80f; C.mood = Mood.LAUGH; C.squashTo = 1.10f }
                if (at(0.4f)) g.snd("gz_swish_4", 0.8f, 0.8f); if (at(0.8f)) g.snd("gz_swish_5", 0.8f, 1f)
                val w = arc(0.4f, 1.7f); if (w > 0.02f) for (k in 0..2) prop("ring", casts = false) { mv(C.x, 0.25f + k * 0.42f, 0f); rot(t * 700f + k * 60f, 0f, 1f, 0f); rot(9f, 1f, 0f, 0f); scl((0.62f + 0.12f * k) * w, 0.7f) }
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
                    if (grow - a > 0.02f) g.hose(p0x, p0y, z, mxx, myy, z, p2x, p2y, z, 0.075f, 0.075f, rainbow[k], 0.7f, false).casts = false }
                if (at(0.12f)) g.snd("vv_star", 0.6f, 0.9f); if (at(0.6f)) g.snd("gz_swish_5", 0.7f, 0.8f)
                if (t < 0.55f) { C.squashTo = 0.76f; C.mood = Mood.GLAD } else if (t < power.hit) { C.x = bz(ax, (ax + bx) / 2f, bx, u); C.y = bz(0f, top, 0.9f, u) + 0.02f; C.leanTo = -16f + 40f * u; C.tuck = 1f; C.hy = 1.1f; C.oy = 1.1f; C.hx = 0.55f; C.ox = 0.55f; C.mood = Mood.LAUGH; C.squashTo = 1.06f; if (pt < t && u > 0.1f) g.glow(C.x - d * 0.2f, C.y + 0.1f, 0.2f, 0.13f, rainbow[(t * 30f).toInt() % 6][0], rainbow[(t * 30f).toInt() % 6][1], rainbow[(t * 30f).toInt() % 6][2], 0f, -0.4f, 0f, 0.5f) }
                else { val q = ((t - power.hit) / 0.62f).coerceIn(0f, 1f); C.x = bx + (cx - bx) * q; C.y = 0.9f * (1f - q) + 1.15f * 4f * q * (1f - q) * 0.8f; C.flip = -360f * q; C.tuck = 1f - q; C.mood = Mood.LAUGH; if (at(power.hit + 0.62f)) { C.squash.v = 0.68f; g.snd("vv_land", 0.5f) } }
                if (at(power.hit) && !soft) { ouch(T, 0.42f, 1.4f); g.snd("vv_bump", 0.9f, 0.9f); g.snd("br_squeeze", 0.5f, 0.9f) }; if (hit && !soft) { T.mood = Mood.DIZZY; T.hx = 0.6f; T.ox = 0.6f; T.rollTo = 8f * sin(t * 12f); if (h < 0.10f) T.squashTo = 0.5f }
            }
            Power.SHAPES -> { // le rond, le carré et le triangle : trois anneaux de mousse qui l'emprisonnent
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
                C.mood = if (t < 1.1f) Mood.WOW else Mood.LAUGH; C.hx = 0.62f; C.ox = 0.62f; C.hy = 0.62f; C.oy = 0.62f; C.y = 0.22f * abs(arc(0.95f, 1.2f)); if (at(1.2f)) { g.jolt(0.16f); g.snd("vv_thud", 0.8f, 0.7f); C.squash.v = 0.8f; g.puffs(cx, 0.05f, 0f, 16, 2.2f) }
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
            Power.DINO -> { // un grand dino en peluche passe la tête… et lèche
                val up = pop(0.15f, 0.6f) * (1f - e(2.05f, 2.45f)); C.hy = 1.0f; C.ha = 10f; C.oy = 1.05f; C.mood = if (hit) Mood.LAUGH else Mood.GLAD; C.y = 0.12f * abs(sin(t * 9f)) * (1f - e(0.6f, 0.9f)); if (at(0.2f)) { g.snd("vv_thud", 0.7f, 0.7f); g.jolt(0.12f); g.puffs(tx + d * 0.5f, 0.1f, -1.1f, 14, 1.4f) }; if (at(0.65f)) g.snd("vv_roar", 0.4f, 1.7f)
                val bx = tx + d * 0.30f; val bz = -1.35f; val bend = e(0.85f, 1.25f) * (1f - e(1.85f, 2.1f)); val hx = bx - d * 0.05f - d * 0.10f * bend; val lick = e(1.32f, 1.72f); val hy = (0.2f + 2.95f * up) - 0.95f * bend + 0.45f * lick * bend; val hz = bz + 0.15f + 0.60f * bend
                prop("mound") { mv(bx, -0.9f + 1.0f * up, bz - 0.1f); scl(1.15f) }
                g.hose(bx, -0.4f + 0.9f * up, bz, bx + d * 0.42f, 0.4f + 1.9f * up, bz - 0.25f, hx, hy - 0.05f, hz - 0.22f, 0.40f, 0.21f, rgb(0x5FBF6A), 0.5f, false)
                prop("dhead") { mv(hx, hy, hz); rot(6f * sin(t * 5f), 0f, 0f, 1f); rot(38f * bend - 26f * lick * bend, 1f, 0f, 0f); scl(1.05f * big) }
                if (t in 1.20f..1.95f) { val q = min(e(1.20f, 1.36f), 1f - e(1.80f, 1.95f)); val y1 = 0.72f + 0.85f * lick; g.hose(hx, hy - 0.26f, hz + 0.55f, hx, hy - 0.55f + 0.2f * lick, hz + 0.95f, hx + (T.x - hx) * q, hy - 0.26f + (y1 - hy + 0.26f) * q, hz + 0.55f + (0.42f - hz - 0.55f) * q, 0.10f, 0.13f * q + 0.01f, rgb(0xFF7487), 0.95f, false) }
                if (at(1.32f)) g.snd("gz_splat_2", 0.6f, 0.8f); if (hit && !soft) { T.headNod = -20f; T.squashTo = 1.12f; T.y = 0.16f * arc(1.4f, 1.9f); T.mood = Mood.LAUGH; T.hy = 0.85f; T.oy = 0.85f; T.rollTo = 6f * sin(t * 26f); if (at(1.5f)) for (k in 0 until 8) g.part(ArenaScene.FOAM, T.x, 1.3f, 0.35f, g.rf(0.03f, 0.055f), g.rf(-1f, 1f), g.rf(0.8f, 2f), g.rf(0f, 0.8f), 0.7f, 6f, 0f, 0.65f, 0.88f, 1f) } else if (t > 0.6f && !hit) { T.headTurn = 0f; T.headNod = -22f; T.gazeY = 1f }
            }
            Power.FLOWER -> { // une fleur géante, du pollen… atchoum !
                val up = pop(0.12f, 0.6f) * (1f - e(2.35f, 2.65f)); val open = pop(0.5f, 0.45f); val bx = tx + d * 0.42f; val nod = e(0.85f, 1.1f) * (1f - e(1.7f, 2.0f)); val hx = tx + d * 0.06f - d * 0.05f * sin(t * 3f); val hy = 2.45f * up - 0.20f * nod; C.hy = 0.95f; C.ha = 20f + 16f * sin(t * 14f); C.oy = 0.9f; C.mood = Mood.GLAD; if (at(0.14f)) g.snd("gz_newbush", 0.6f, 1.1f); if (at(0.5f)) g.snd("gz_watered", 0.5f, 1.2f)
                g.hose(bx, -0.1f, -0.62f, bx + d * 0.50f, 1.5f * up, -0.72f, hx, hy, -0.34f, 0.085f, 0.065f, rgb(0x55B84B), 0.4f, false); for (k in 0..1) prop("leaf") { mv(bx + d * (0.10f + 0.06f * k), (0.35f + 0.5f * k) * up, -0.63f); rot((if (k == 0) 62f else -58f), 0f, 0f, 1f); scl(0.9f * up) }
                prop("petals") { mv(hx, hy, -0.28f); rot(48f * nod, 1f, 0f, 0f); rot(t * 30f, 0f, 0f, 1f); scl((1.25f * big * open * up.coerceAtMost(1f)).coerceAtLeast(0.01f)) }
                if (t in 0.9f..1.8f && pt < t) { g.glow(hx + g.rf(-0.35f, 0.35f), hy - 0.1f, 0.1f + g.rf(-0.1f, 0.3f), 0.075f, 1f, 0.82f, 0.25f, g.rf(-0.2f, 0.2f), -1.1f, 0.1f, 1f); if ((t * 60f).toInt() % 3 == 0) g.part(ArenaScene.PETAL, hx + g.rf(-0.5f, 0.5f), hy, 0.1f, 0.07f, g.rf(-0.4f, 0.4f), -0.2f, 0.3f, 1.8f, 1.1f, 1.2f, 1f, 0.45f, 0.68f) }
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
                val nx = cx + d * 0.55f + (C.x - cx); val ny = 0.72f; val nz = 0.28f; if (on > 0.05f) { g.hose(cx - d * 1.6f, 0.06f, 0.75f, cx - d * 0.2f, 0.02f, 1.0f, nx - d * 0.18f, ny - 0.05f, nz, 0.06f, 0.055f, rgb(0xE83B34), 0.6f, false); prop("nozzle") { mv(nx - d * 0.2f, ny - 0.04f, nz); rot(d * 84f, 0f, 1f, 0f); rot(-16f, 1f, 0f, 0f); scl(1.1f * on) } }
                if (t in 0.5f..1.75f && pt < t) for (k in 0..1) g.part(ArenaScene.FOAM, nx + d * 0.2f, ny + 0.08f, nz, g.rf(0.05f, 0.10f), d * g.rf(2.6f, 3.4f), g.rf(1.2f, 1.9f), g.rf(-0.55f, -0.15f), 0.62f, 5f)
                if (t > 0.95f && !soft) { suds(T, e(0.95f, 1.75f) * big, t); T.hy = 0.8f; T.oy = 0.8f; T.mood = if (t < power.hit + 0.2f) Mood.OUCH else Mood.LAUGH; T.leanTo = -10f; T.x = tx + d * 0.12f * arc(0.9f, 2.4f) }
            }
            Power.HUG -> { // le gros câlin : tout le monde fond
                val go = e(0.30f, 0.95f); val back = e(1.75f, 2.15f); C.x = cx + d * 0.98f * (go - back); C.y = 0.14f * abs(sin(t * 13f)) * (1f - e(0.8f, 0.95f)) + 0.2f * arc(1.75f, 2.15f); C.armed = back > 0.6f; val sq = e(0.85f, power.hit) * (1f - back); C.hx = 0.62f - 0.42f * sq; C.ox = 0.62f - 0.42f * sq; C.hz = 0.36f + 0.18f * sq; C.oz = 0.36f + 0.18f * sq; C.hy = 0.62f; C.oy = 0.62f; C.mood = Mood.LAUGH; C.headTilt = -sd * 14f * sq; C.rollTo = 5f * sin(t * 6f) * sq; if (at(0.3f)) g.snd("vv_yahoo", 0.4f, 1.3f); if (at(power.hit)) { g.snd("vv_star", 0.6f, 0.9f); g.hearts((C.x + T.x) / 2f, 1.3f, 0.2f, 12); C.squash.v = 0.85f }; if (hit && pt < t && t < 1.8f && (t * 60f).toInt() % 6 == 0) g.hearts((C.x + T.x) / 2f, 1.3f, 0.2f, 1)
                if (!hit) { T.hy = 0.6f; T.mood = Mood.WOW } else if (!soft) { T.mood = Mood.LAUGH; T.armed = back > 0.6f; T.hx = 0.2f; T.ox = 0.2f; T.hz = 0.5f; T.oz = 0.5f; T.hy = 0.6f; T.oy = 0.6f; T.headTilt = sd * 14f * sq; T.rollTo = 5f * sin(t * 6f) * sq; T.squashTo = 1f - 0.07f * sq; T.bodySway(t, sq) }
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
    private fun dancing(r: Rig, t: Float) { val b = t * 11f; r.mood = Mood.LAUGH; r.y = 0.10f * abs(sin(b)); r.rollTo = 14f * sin(b); r.twistTo = 20f * sin(b); r.hy = 0.72f + 0.34f * sin(b); r.oy = 0.72f - 0.34f * sin(b); r.hx = 0.52f; r.ox = 0.52f; r.stepL = max(0f, sin(b)) * 0.7f; r.stepR = max(0f, -sin(b)) * 0.7f; r.headTilt = -12f * sin(b); r.squashTo = 1f + 0.07f * cos(b * 2f); r.quick = 26f; r.spin = 360f * sstep(0.75f, 1f, (t * 0.7f) % 1f) }
    private fun sneeze(r: Rig, h: Float, x: Float) { val u = (h % 0.85f) / 0.85f; val back = sstep(0f, 0.6f, u); val go = sstep(0.64f, 0.70f, u); r.headNod = -26f * back + 58f * go; r.leanTo = -12f * back + 34f * go; r.puff = 1f + 0.12f * back * (1f - go); r.mood = if (go > 0.1f) Mood.OUCH else Mood.SLEEP; r.talk = if (go > 0.1f) 0.9f else 0.6f * back; r.oy = 0.80f; r.oz = 0.42f; r.ox = 0.14f; r.quick = 34f; r.y = 0.16f * sin(PIF * sstep(0.64f, 1f, u)); if (u in 0.66f..0.71f) { g.puffs(x - r.hs * 0.0f + (if (r.yaw > 0f) 0.45f else -0.45f), 1.0f, 0.35f, 3, 1.3f); r.squash.d -= 2f; if (u < 0.685f) g.snd("vv_splash", 0.35f, 1.6f) } }
    private fun suds(r: Rig, k: Float, t: Float) { if (k <= 0.02f) return; prop("suds") { mv(r.x + 0.015f * sin(t * 22f), r.y - 0.02f, 0f); rot(r.yaw, 0f, 1f, 0f); scl((0.55f + 0.5f * k) * min(1f, k * 3f)) } }
    private fun asleep(r: Rig, h: Float, x: Float) { r.mood = Mood.SLEEP; r.armed = true; r.ha = 130f; r.hy = 0.34f; r.oy = 0.34f; r.hz = 0.2f; r.leanTo = 10f + 4f * sin(h * 3f); r.headNod = 16f + 6f * sin(h * 3f); r.headTilt = 18f; r.rollTo = 5f * sin(h * 1.7f); r.squashTo = 0.92f + 0.05f * sin(h * 3f); r.quick = 6f
        if (has("cap") != null) { System.arraycopy(r.head, 0, m, 0, 16); mv(0f, 0.34f, -0.02f); rot(-10f, 1f, 0f, 0f); scl(1.12f * sstep(0f, 0.25f, h)); g.put(has("cap")!!, m, 0.4f, true, false) }; if ((h * 60f).toInt() % 34 == 0) g.part(ArenaScene.ZED, x + 0.35f, 1.55f, 0.25f, 0.11f, 0.22f, 0.55f, 0f, 1.3f, 0f, 0f) }
    private fun night(x: Float, k: Float) { if (k > 0.01f) prop("moon", 0f, false) { mv(x * 0.55f, 4.4f - 1.75f * k, -0.7f); rot(10f * sin(g.time() * 1.6f), 0f, 0f, 1f); rot(24f, 0f, 0f, 1f); scl(1.1f) } }
    private fun mirror(k: Float) { if (k > 0.01f) prop("disco", 0f, false) { mv(0f, 4.6f - 1.75f * k, -0.6f); rot(g.time() * 70f, 0f, 1f, 0f); scl(1.0f) } }
    private fun note(x: Float, y: Float, d: Int) { val c = rainbow[(t * 10f).toInt() % 6]; g.part(ArenaScene.NOTE, x, y, 0.35f, 0.12f, d * g.rf(0.3f, 1f), g.rf(0.6f, 1.2f), 0.1f, 1.2f, 0f, 0.4f, c[0], c[1], c[2]) }

    /** Posture de celui qui est encore occupé ; [t] secondes depuis la fin du numéro. */
    fun held(f: Fighter, r: Rig, t: Float) {
        val x = f.side * ArenaScene.MARK; r.quick = 18f
        when (f.held) {
            Power.SHAPES -> pinned(r, t)
            Power.DANCE -> dancing(r, t)
            Power.FLOWER -> sneeze(r, t, x)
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
        if (disco < 0.02f) return
        val moon = power == Power.LULLABY; val t = g.time()
        if (moon) { l.spot(0, 0f, 5f, 2f, 0f, 0.4f, 0f, 0.7f, 0.9f * disco, 1.0f * disco, 1.7f * disco); return }
        for (k in 0..3) { val a = t * (1.1f + 0.2f * k) + k * TAU / 4f; val c = rainbow[(k * 2 + (t * 1.5f).toInt()) % 6]; l.spot(k, cos(a) * 2f, 5.2f, 1.6f + sin(a), cos(a + 1.6f) * 1.1f, 0.4f, sin(a * 1.3f) * 0.7f, 0.33f, 5f * c[0] * c[0] * disco, 5f * c[1] * c[1] * disco, 5f * c[2] * c[2] * disco) }
    }
}
