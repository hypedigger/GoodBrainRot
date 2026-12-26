package com.goodbrainrot.app.ui.sleuth

import android.opengl.Matrix
import com.goodbrainrot.app.ui.forest.BARK
import com.goodbrainrot.app.ui.forest.CLOTH
import com.goodbrainrot.app.ui.forest.Actor
import com.goodbrainrot.app.ui.forest.Bone
import com.goodbrainrot.app.ui.forest.ForestScene
import com.goodbrainrot.app.ui.forest.LEAF
import com.goodbrainrot.app.ui.forest.MOSS
import com.goodbrainrot.app.ui.forest.Mood
import com.goodbrainrot.app.ui.forest.Rig
import com.goodbrainrot.app.ui.forest.SMOOTH
import com.goodbrainrot.app.ui.forest.STONE
import com.goodbrainrot.app.ui.forest.WOOD
import com.goodbrainrot.app.ui.forest.frond
import com.goodbrainrot.app.ui.forest.heartEdge
import com.goodbrainrot.app.ui.forest.leaflet
import com.goodbrainrot.app.ui.forest.puffy
import com.goodbrainrot.app.ui.forest.rope
import com.goodbrainrot.app.ui.forest.sheet
import com.goodbrainrot.app.ui.forest.shroom
import com.goodbrainrot.app.ui.forest.wild
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.ToyLight
import com.goodbrainrot.app.ui.toy.ToyScene
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.drum
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

import kotlin.math.min

private const val TAU = 6.2831853f

// ------------------------------------------------------------------ 2. les carottes croquées
/** Six carottes sur un plateau : cric, crac, il n'en reste que les fanes. Personne ne les mange : ce sont des flûtes. */
internal class CarrotTale(b: MB, p: Place) : Tale(b, p) {
    private val tray: SMesh; private val carrot: SMesh; private val tops: SMesh; private val flute: SMesh; override val trace: SMesh; override val all: List<SMesh>
    override val look = floatArrayOf(-0.62f, 0.94f, -0.4f, 2.5f, 1.45f); override val show = 2.6f; override val span = 5.0f; override val shock = 1.5f
    private val orange = rgb(0xDE7428)
    private fun MB.root(holes: Boolean) { wild(SMOOTH, 0.16f) { spun(FloatArray(16) { 0.30f - 0.30f * it / 15f }.also { it.reverse() }, FloatArray(16) { val t = it / 15f; 0.046f * (0.16f + 0.84f * t.pow(0.62f)) * (if (it == 15) 0.55f else 1f) }, 28, { u, v -> 1f + 0.05f * (SN.vn(u * 4f, v * 26f, 3, 4) - 0.5f) }) { _, v -> val ring = if (SN.vn(v * 34f, 2f, 4) > 0.70f) 0.80f else 1f; paint(orange, (0.84f + 0.20f * v) * ring) }
            if (holes) { paint(rgb(0x5A2A12)); for (i in 0..4) pebble(0f, 0.085f + i * 0.036f, 0.036f + 0.0012f * i, 0.0095f, 0.0095f, 0.006f, 8, 12); paint(rgb(0x8A4418)); drum(0f, 0.298f, 0f, 0.020f, 0.006f, 0.002f, 16) } } }
    private fun MB.fane(k: Int) { val l = rgb(0x8DB04A); val d = rgb(0x3E6E30); for (i in 0 until 6) { push(); translate(0f, 0.295f, 0f); rotate(i * 60f + k * 17f, 0f, 1f, 0f); rotate(16f + 16f * SN.hash(i, k, 3), 1f, 0f, 0f); frond(0.15f + 0.05f * SN.hash(i, k, 4), 0.055f, 7, 1, 0.35f, 0f, l, d, 0.30f, 0.0045f, i + k); pop() } }
    init {
        tray = take { board(0f, 0.012f, 0f, 0.265f, 0.012f, 0.165f, honey, 0.008f); for (s in intArrayOf(-1, 1)) { board(s * 0.265f, 0.045f, 0f, 0.012f, 0.045f, 0.175f, oak, 0.006f); board(0f, 0.045f, s * 0.170f, 0.265f, 0.045f, 0.012f, oak, 0.006f) }; wild(MOSS, 0f) { paint(rgb(0x6A4A30)); pebble(0f, 0.030f, 0f, 0.250f, 0.036f, 0.155f, 8, 24, 3f) } }
        carrot = take { root(false); fane(1) }; tops = take { fane(2) }
        flute = take { root(true); wild(LEAF, 0.1f) { for (s in intArrayOf(-1, 1)) { push(); translate(0.018f * s, 0.285f, -0.016f); rotate(s * -46f, 0f, 0f, 1f); paint(rgb(0x7FA53E)); leaflet(0.075f, 0.016f, 0.3f, 0.3f); pop() } } }
        trace = take { wild(SMOOTH, 0.12f) { for (i in 0 until 5) { val a = i * 2.4f; val r = 0.014f + 0.018f * i; push(); translate(sin(a) * r, 0.012f, cos(a) * r); rotate(i * 70f, 0f, 1f, 0f); paint(orange, 0.9f + 0.1f * (i % 2)); hoop(0.016f, 0f, 0.0045f, 6, 12); pop() } } }
        all = listOf(tray, carrot, tops, flute, trace)
    }
    override fun intro(g: SleuthScene, t: Float, was: Float, friends: List<Actor>) { for (i in 0 until 6) if (hit(was, t, WHEN + i * 0.42f)) { g.snd(if (i % 2 == 0) "gz_chew" else "gz_chew_2", 0.7f, 1.05f + 0.06f * i); for (k in 0..4) g.part(ForestScene.PETAL, hx + X[i], hy + 0.25f, hz + Z[i], g.rf(0.014f, 0.024f), g.rf(-0.6f, 0.6f), g.rf(0.4f, 1.1f), g.rf(0f, 0.7f), 0.9f, 3.4f, 0.4f, 0.90f, 0.48f, 0.16f); if (i == 0 || i == 3) friends.forEach { it.startle() } }; if (hit(was, t, 4.2f)) g.snd("vv_pick2", 0.5f, 0.8f) }
    override fun draw(g: SleuthScene, ph: Phase, t: Float, from: FloatArray?) { tray.show(g, set { mv(hx, hy, hz) })
        when (ph) {
            Phase.BEFORE, Phase.GONE -> { for (i in 0 until 6) { val u = if (ph == Phase.GONE) 9f else t - WHEN - i * 0.42f; val gone = (u / 0.24f).coerceIn(0f, 1f); if (gone < 1f) carrot.show(g, set { mv(hx + X[i], hy - 0.165f - 0.30f * gone * gone + (if (u > -0.18f && u < 0f) 0.05f * sin((u + 0.18f) / 0.18f * 3.14f) else 0f), hz + Z[i]); turn(LEAN[i], 0f, 0f, 1f); turn(i * 50f, 0f, 1f, 0f); scl(1.15f) })
                else { val fall = min(1f, (u - 0.24f) / 0.3f); tops.show(g, set { mv(hx + X[i], hy + 0.055f + 0.14f * (1f - fall * fall), hz + Z[i]); turn(LEAN[i] * 5f * fall, 0f, 0f, 1f); turn(i * 50f, 0f, 1f, 0f); mv(0f, -0.295f, 0f) }) } } }
            Phase.HOME -> { val out = ease(t, 2.35f, 2.75f); if (out < 1f) { val f = fly(t, from, hx, hy + 0.06f, hz); for (i in 0 until 5) flute.show(g, set { mv(f[0], f[1] + 0.35f * out, f[2]); turn(200f * f[3], 0f, 1f, 0f); mv((i - 2) * 0.062f, 0f, 0.02f * (i % 2)); turn((2 - i) * 9f, 0f, 0f, 1f); scl(f[4] * (1f - out)) }) } } }
    }
    override fun party(g: SleuthScene, t: Float, was: Float, guests: List<Actor>) { if (hit(was, t, HOME)) { g.snd("vv_land", 0.4f, 1.2f); g.puffs(hx, 0.85f, hz, 6, 0.6f) }
        // chacun a sa flûte ; les notes s'envolent de celui qui joue
        val s = pop(t, 2.5f); if (s > 0f) for (a in guests) if (a.beast != null) { val w = face(a, 0f, -0.055f, 0.045f); System.arraycopy(w, 0, m, 0, 16); turn(-52f, 1f, 0f, 0f); mv(0f, -0.30f * 1.2f * s, 0f); scl(1.2f * s); flute.show(g, m) }
        play(g, was, t, 3.1f, 0.34f, MOON, "eq_concert") { i -> val a = guests[i % guests.size]; g.part(ForestScene.NOTE, a.rig.skull[0], a.rig.skull[1] + 0.30f, a.rig.skull[2] + 0.15f, g.rf(0.10f, 0.14f), g.rf(-0.25f, 0.25f), g.rf(0.6f, 0.9f), 0.1f, 1.5f, 0f, 0.4f, 1f, 0.80f, 0.35f) } }
    override fun pose(g: SleuthScene, a: Actor, i: Int, r: Rig, t: Float) { if (t < show - 0.2f) return; r.hx = 0.09f; r.ox = 0.09f; val y = a.beast?.a?.nose?.get(0) ?: 0.9f; r.hy = y - 0.26f; r.oy = y - 0.36f + 0.02f * sin(t * 11f + i); r.hz = 0.42f; r.oz = 0.46f; r.armed = false; r.headTilt = 7f * sin(t * 2.6f + i); r.rollTo = 3f * sin(t * 2.6f + i); r.headNod = -4f; r.mood = Mood.GLAD; r.gazeY = -0.15f }
    private companion object { const val WHEN = 1.5f; val X = floatArrayOf(-0.17f, -0.06f, 0.06f, 0.17f, -0.11f, 0.11f); val Z = floatArrayOf(-0.05f, -0.07f, -0.05f, -0.07f, 0.06f, 0.05f); val LEAN = floatArrayOf(8f, 3f, -4f, -9f, 6f, -6f) }
}

// ------------------------------------------------------------------ 9. la lettre sans nom
/** Une grande lettre tombe du ciel : de belles lignes, un cœur, et pas de nom. Le farceur signe enfin, et chacun reçoit la sienne. */
internal class LetterTale(b: MB, p: Place) : Tale(b, p) {
    private val sheet0: SMesh; private val sign: SMesh; private val pen: SMesh; private val post: SMesh; override val trace: SMesh; override val all: List<SMesh>
    override val look = floatArrayOf(-0.42f, 1.10f, -0.6f, 2.9f, 2.1f); override val shock = 2.6f; override val span = 4.6f; override val show = 3.4f
    private val ink = rgb(0x3B4668); private val paper = rgb(0xF6ECD4)
    private fun MB.scrawl(x0: Float, x1: Float, y: Float, k: Int) { val n = 34; val q = FloatArray((n + 1) * 3); for (i in 0..n) { val u = i / n.toFloat(); q[i * 3] = x0 + (x1 - x0) * u; q[i * 3 + 1] = y + 0.012f * sin(u * (x1 - x0) * 190f + k) * (0.6f + 0.6f * SN.hash(i / 3, k, 3)); q[i * 3 + 2] = 0.011f }; rope(q, 0.0032f, 0.0032f, 5, 1) }
    init {
        sheet0 = take { for (f in intArrayOf(-1, 1)) wild(CLOTH, 0f) { sheet(12, 12, floatArrayOf(0f, 0f, f.toFloat()), { u, v, r -> r[0] = v * 0.25f; r[1] = 0.62f * (1f - u); r[2] = 0.004f * f + 0.020f * (v * v) - 0.018f * sin(u * 3.14f) + 0.020f }) { u, v -> val fold = sstep(0.018f, 0.0f, abs(u - 0.34f)) + sstep(0.018f, 0f, abs(u - 0.67f)); paint(paper, 1f - 0.10f * fold - 0.05f * sstep(0.85f, 1f, max(abs(v), abs(u * 2f - 1f)))) } }
            push(); translate(0f, 0f, 0.012f); wild(SMOOTH, 0f) { paint(ink); for (i in 0 until 4) scrawl(-0.19f, if (i == 3) 0.05f else 0.19f, 0.46f - i * 0.062f, i) }; wild(SMOOTH, 0.05f) { paint(rgb(0xB8322A)); val e = heartEdge(0.052f); push(); translate(0f, 0.550f, 0.008f); puffy(0.007f, 40, 4, e); pop() }; wild(SMOOTH, 0.22f) { paint(rgb(0xA8342C)); pebble(0.165f, 0.075f, 0.016f, 0.034f, 0.034f, 0.010f, 10, 20) { x, y, _ -> paint(rgb(0xA8342C), if (x * x + y * y < 0.35f) 0.82f else 1f) } }; pop() }
        sign = take { push(); translate(0f, 0f, 0.016f); wild(SMOOTH, 0f) { paint(ink); val q = FloatArray(45 * 3); for (i in 0 until 45) { val u = i / 44f; q[i * 3] = -0.17f + 0.26f * u; q[i * 3 + 1] = 0.115f + 0.034f * sin(u * 20f) * (1f - 0.5f * u); q[i * 3 + 2] = 0.010f }; rope(q, 0.0050f, 0.0035f, 6, 1); scrawl(-0.17f, 0.11f, 0.062f, 9) }; pop() }
        // un gros crayon bleu, sa gomme et sa mine
        pen = take { wild(WOOD, 0.22f) { spun(floatArrayOf(0.075f, 0.080f, 0.34f), floatArrayOf(0.026f, 0.028f, 0.028f), 6) { u, _ -> paint(rgb(0x3568B4), 0.86f + 0.14f * ((u * 6f).toInt() % 2)) } }; wild(WOOD, 0.05f) { paint(pale); spun(floatArrayOf(0.022f, 0.078f), floatArrayOf(0.008f, 0.027f), 24) }; wild(SMOOTH, 0.2f) { paint(ink); spun(floatArrayOf(0f, 0.024f), floatArrayOf(0.001f, 0.0085f), 14); paint(rgb(0xC9CDD2)); spun(floatArrayOf(0.335f, 0.34f, 0.368f, 0.372f), floatArrayOf(0.027f, 0.030f, 0.030f, 0.027f), 24); paint(rgb(0xD98A86)); pebble(0f, 0.385f, 0f, 0.027f, 0.026f, 0.027f, 10, 16) } }
        // une enveloppe et son cachet
        post = take { for (f in intArrayOf(-1, 1)) wild(CLOTH, 0f) { paint(paper); push(); translate(0f, 0f, 0.004f * f); brick(0f, 0f, 0f, 0.105f, 0.070f, 0.004f, 0.003f); pop() }; wild(SMOOTH, 0f) { paint(rgb(0xC9B48C)); rope(floatArrayOf(-0.103f, 0.068f, 0.010f, 0f, -0.012f, 0.011f, 0.103f, 0.068f, 0.010f), 0.0022f, 0.0022f, 5, 1); rope(floatArrayOf(-0.103f, -0.068f, 0.009f, -0.030f, 0.004f, 0.009f), 0.0016f, 0.0016f, 5, 1); rope(floatArrayOf(0.103f, -0.068f, 0.009f, 0.030f, 0.004f, 0.009f), 0.0016f, 0.0016f, 5, 1) }; wild(SMOOTH, 0.22f) { paint(rgb(0xB8322A)); push(); translate(0f, -0.004f, 0.014f); puffy(0.007f, 32, 4, heartEdge(0.024f)); pop() } }
        trace = take { wild(SMOOTH, 0.05f) { paint(rgb(0xD98A86)); pebble(0f, 0.018f, 0f, 0.034f, 0.018f, 0.022f, 8, 14, 3f); paint(rgb(0xD98A86), 0.9f); for (i in 0 until 7) { val a = i * 2.4f; pebble(sin(a) * 0.055f, 0.005f, cos(a) * 0.05f, 0.008f, 0.004f, 0.005f, 5, 7) } } }
        all = listOf(sheet0, sign, pen, post, trace)
    }
    override fun intro(g: SleuthScene, t: Float, was: Float, friends: List<Actor>) { if (hit(was, t, 0.4f)) g.snd("gz_swish", 0.5f, 0.8f); if (hit(was, t, 1.3f)) g.snd("gz_swish", 0.4f, 1.0f); if (hit(was, t, 2.55f)) { g.snd("rl_paper_1", 0.7f, 1f); friends.forEach { it.startle() }; g.puffs(hx, hy + 0.05f, hz, 6, 0.5f) }; for (a in friends) if (t < 2.5f) a.lookAt(hx + 0.8f * sin(t * 2.6f), hy + 2.2f - 0.8f * t, hz) }
    private fun page(g: SleuthScene, t: Float, x: Float, y: Float, z: Float, rx: Float, rz: Float, signed: Float) { for (k in 0..1) { if (k == 1 && signed <= 0f) continue; val it = (if (k == 0) sheet0 else sign).show(g, set { mv(x, y, z); turn(rz, 0f, 0f, 1f); turn(rx, 1f, 0f, 0f); scl(1.18f) }); if (k == 1) it.tint[3] = 1f } }
    override fun draw(g: SleuthScene, ph: Phase, t: Float, from: FloatArray?) { val stand = -9f + 0.8f * sin(g.time() * 1.7f)
        if (ph == Phase.BEFORE) { val u = ease(t, 0.2f, 2.6f); val sw = (1f - u); page(g, t, hx + 0.80f * sin(t * 2.6f) * sw, hy + 1.9f * (1f - u) + 0.02f, hz + 0.06f + 0.4f * sw, stand - 62f * sw * abs(cos(t * 2.6f)), 34f * sin(t * 2.6f + 0.8f) * sw, 0f); return }
        val signed = if (ph == Phase.HOME) ease(t, 1.8f, 3.0f) else 0f; page(g, t, hx, hy + 0.02f, hz + 0.06f, stand, 0f, if (t > 2.7f) signed else 0f)
        if (ph == Phase.HOME) { val f = fly(t, from, hx - 0.17f, hy + 0.17f, hz + 0.13f); val w = ease(t, 1.7f, 2.0f) * (1f - ease(t, 2.9f, 3.2f)); val u = ease(t, 1.8f, 2.9f); val away = ease(t, 2.9f, 3.5f)
            pen.show(g, set { mv(f[0] + 0.30f * u + 0.18f * away, f[1] + 0.034f * sin(u * 20f) * w - 0.12f * away, f[2] + 0.04f + 0.10f * away); turn(-34f + 200f * (1f - f[3]) - 50f * away, 0f, 0f, 1f); turn(24f, 1f, 0f, 0f); scl(f[4] * 1.15f) }) }
    }
    override fun party(g: SleuthScene, t: Float, was: Float, guests: List<Actor>) { if (hit(was, t, 1.8f)) g.snd("rl_paper_2", 0.6f, 1.2f); if (hit(was, t, 2.9f)) { g.snd("vv_star", 0.5f, 1.2f); g.stars(hx, hy + 0.4f, hz + 0.2f, 6, 0.8f) }
        // une enveloppe pour chacun, qui part de la grande lettre
        for ((i, a) in guests.withIndex()) if (a.beast != null) { val at = 3.3f + i * 0.16f; if (hit(was, t, at + 0.55f)) { g.snd("rl_paper_3", 0.35f, 1f + 0.1f * i); g.hearts(a.rig.skull[0], a.rig.skull[1] + 0.25f, a.rig.skull[2] + 0.1f, 3) }; val u = ease(t, at, at + 0.6f); if (u <= 0f) continue; val r = a.rig; val yaw = Math.toRadians(a.yaw.toDouble()).toFloat(); val ex = r.chest[0] + sin(yaw) * 0.36f * a.size / 0.7f; val ez = r.chest[2] + cos(yaw) * 0.36f * a.size / 0.7f; val ey = r.chest[1] + 0.03f
            post.show(g, set { mv(hx + (ex - hx) * u, hy + 0.35f + (ey - hy - 0.35f) * u + 0.45f * 4f * u * (1f - u), hz + 0.1f + (ez - hz - 0.1f) * u); turn(a.yaw + 360f * (1f - u), 0f, 1f, 0f); turn(-14f, 1f, 0f, 0f); turn(4f * sin(t * 2f + i), 0f, 0f, 1f); scl(0.4f + 0.6f * u) }) } }
    override fun pose(g: SleuthScene, a: Actor, i: Int, r: Rig, t: Float) { if (t < show + 0.2f) return; r.hx = 0.13f; r.ox = 0.13f; r.hy = 0.50f; r.oy = 0.50f; r.hz = 0.42f; r.oz = 0.42f; r.armed = false; r.headNod = 9f + 4f * sin(t * 1.4f + i); r.gazeY = -0.6f; r.headTilt = 5f * sin(t * 1.1f + i); r.mood = Mood.GLAD }
}

// ------------------------------------------------------------------ le bonhomme de neige, pour deux affaires
internal abstract class SnowTale(b: MB, p: Place) : Tale(b, p) {
    protected val white = rgb(0xF4F6FA); private val top: SMesh; private val body: SMesh; protected val man get() = listOf(top, body)
    override val look = floatArrayOf(-0.42f, 0.86f, -0.4f, 2.8f, 1.9f)
    protected fun MB.ball(y: Float, r: Float, c: FloatArray, k: Float = 1f) = wild(CLOTH, 0f) { val q = nv; pebble(0f, y, 0f, r * k, r * 0.92f * k, r * k, 22, 34, 2.05f) { _, d, _ -> paint(c, 0.96f + 0.04f * d, 0.72f + 0.28f * sstep(-0.9f, 0.1f, d)) }; for (i in q until nv) { val o = i * 12; val n = SN.fbm3(v[o] * 5f, v[o + 1] * 5f, v[o + 2] * 5f, 3, 4) - 0.5f; for (e in 0..2) v[o + e] += v[o + 3 + e] * n * 0.022f } }
    init {
        body = take { ball(0.245f, 0.300f, white); ball(0.615f, 0.215f, white); wild(SMOOTH, 0.18f) { paint(rgb(0x2C2A2E)); for ((y, z) in listOf(0.69f to 0.196f, 0.61f to 0.213f, 0.53f to 0.200f)) pebble(0f, y, z, 0.022f, 0.022f, 0.014f, 8, 12) }
            // deux bras de branche
            wild(BARK, 0.02f) { paint(rgb(0x7A5A44)); for (s in intArrayOf(-1, 1)) { rope(floatArrayOf(s * 0.17f, 0.66f, 0.02f, s * 0.34f, 0.72f, 0.06f, s * 0.50f, 0.86f, 0.08f), 0.017f, 0.011f, 8, 4); rope(floatArrayOf(s * 0.42f, 0.79f, 0.07f, s * 0.46f, 0.90f, 0.10f), 0.010f, 0.005f, 6, 2); rope(floatArrayOf(s * 0.44f, 0.80f, 0.07f, s * 0.55f, 0.82f, 0.10f), 0.010f, 0.005f, 6, 2) } } }
        top = take { ball(0.930f, 0.170f, white); wild(SMOOTH, 0.40f) { paint(rgb(0x201E22)); for (s in intArrayOf(-1, 1)) pebble(s * 0.062f, 0.972f, 0.146f, 0.021f, 0.025f, 0.013f, 10, 14); for (i in -3..3) pebble(i * 0.024f, 0.868f + 0.0032f * i * i, 0.148f - 0.0022f * i * i, 0.0095f, 0.0095f, 0.007f, 6, 9) }; wild(SMOOTH, 0.40f) { paint(rgb(0xFFFFFF)); for (s in intArrayOf(-1, 1)) pebble(s * 0.062f + 0.006f, 0.982f, 0.157f, 0.006f, 0.007f, 0.004f, 5, 8) }
            wild(SMOOTH, 0.16f) { push(); translate(0f, 0.928f, 0.155f); rotate(94f, 1f, 0f, 0f); spun(floatArrayOf(0f, 0.04f, 0.10f, 0.165f), floatArrayOf(0.028f, 0.024f, 0.015f, 0.002f), 18) { _, v -> paint(rgb(0xDE7428), 0.88f + 0.12f * sin(v * 30f)) }; pop() }
            // un vieux chapeau de feutre
            wild(CLOTH, 0f) { push(); translate(0.01f, 1.065f, -0.01f); rotate(-7f, 0f, 0f, 1f); spun(floatArrayOf(0f, 0.006f, 0.020f, 0.022f, 0.15f, 0.165f, 0.168f), floatArrayOf(0.12f, 0.190f, 0.192f, 0.128f, 0.122f, 0.108f, 0f), 40) { _, v -> paint(rgb(0x4A4650), 0.88f + 0.2f * v) }; paint(rgb(0xB8443A)); spun(floatArrayOf(0.024f, 0.026f, 0.054f, 0.056f), floatArrayOf(0.126f, 0.131f, 0.130f, 0.124f), 40); pop() } }
    }
    protected fun man(g: SleuthScene, nod: Float = 0f, lean: Float = 0f) { body.show(g, set { mv(hx, 0f, hz); turn(8f, 0f, 1f, 0f); turn(lean, 0f, 0f, 1f) }); top.show(g, set { mv(hx, 0f, hz); turn(8f, 0f, 1f, 0f); turn(lean, 0f, 0f, 1f); mv(0f, 0.78f, 0f); turn(nod, 0f, 0f, 1f); mv(0f, -0.78f, 0f) }) }
    /** Écharpe tricotée autour du cou, deux pans devant. */
    protected fun MB.scarf(c: FloatArray, d: FloatArray) { wild(CLOTH, 0f) { val n = 56; val q = FloatArray((n + 1) * 3); for (i in 0..n) { val a = i * TAU / n; q[i * 3] = sin(a) * 0.150f; q[i * 3 + 1] = 0.790f - 0.022f * cos(a); q[i * 3 + 2] = cos(a) * 0.150f }; val k = nv; rope(q, 0.046f, 0.046f, 12, 1); for (i in k until nv) { val a = atan2(v[i * 12], v[i * 12 + 2]); val e = if ((a / TAU * 14f + 20f).toInt() % 2 == 0) c else d; val rib = 0.86f + 0.14f * sin(a * 60f); for (z in 0..2) v[i * 12 + 8 + z] = e[z] * rib }
            for ((s, l) in listOf(-0.045f to 0.27f, 0.055f to 0.21f)) sheet(18, 9, floatArrayOf(0f, 0.2f, 1f), { u, w, r -> r[0] = s + w * 0.043f + s * 0.5f * u; r[1] = 0.775f - l * u; r[2] = 0.186f + 0.040f * sin(u * 2.2f) - 0.006f * w * w }) { u, _ -> val e = if ((u * 6f).toInt() % 2 == 0) c else d; paint(e, 0.90f + 0.10f * sin(u * 80f)) } } }
}

// ------------------------------------------------------------------ 3. l'écharpe perdue
/** Un coup de vent, et l'écharpe du bonhomme s'envole. Trois oisillons avaient froid : elle leur tient chaud. */
internal class ScarfTale(b: MB, p: Place) : SnowTale(b, p) {
    private val red: SMesh; private val blue: SMesh; private val snug: SMesh; private val chick: SMesh; override val trace: SMesh; override val all: List<SMesh>
    override val shock = 1.9f; override val span = 4.4f
    init { val r = rgb(0xB5302A); val y = rgb(0xE8C46A); red = take { scarf(r, y) }; blue = take { scarf(rgb(0x2C5FA6), rgb(0xE9DDC2)) }
        // l'écharpe nouée autour du nid, un pan qui pend
        snug = take { wild(CLOTH, 0f) { val n = 50; val q = FloatArray((n + 1) * 3); for (i in 0..n) { val a = i * TAU / n; q[i * 3] = sin(a) * 0.150f; q[i * 3 + 1] = -0.005f + 0.012f * sin(a * 3f); q[i * 3 + 2] = cos(a) * 0.150f }; val k = nv; rope(q, 0.040f, 0.040f, 12, 1); for (i in k until nv) { val a = atan2(v[i * 12], v[i * 12 + 2]); val e = if ((a / TAU * 14f + 20f).toInt() % 2 == 0) r else y; for (z in 0..2) v[i * 12 + 8 + z] = e[z] * (0.86f + 0.14f * sin(a * 60f)) }
            sheet(16, 9, floatArrayOf(0f, 0.2f, 1f), { u, w, o -> o[0] = 0.05f + w * 0.040f + 0.03f * u; o[1] = 0.0f - 0.24f * u; o[2] = 0.180f + 0.020f * sin(u * 2.4f) }) { u, _ -> paint(if ((u * 6f).toInt() % 2 == 0) r else y, 0.90f + 0.10f * sin(u * 80f)) } } }
        chick = take { val f = rgb(0x8FB4C8); wild(CLOTH, 0f) { pebble(0f, 0.045f, 0f, 0.050f, 0.052f, 0.048f, 14, 18, 2.05f) { _, d, z -> paintMix(f, rgb(0xF2EADA), sstep(0.35f, -0.4f, d - z * 0.5f)) }; paint(f, 0.9f); for (i in -1..1) rope(floatArrayOf(i * 0.004f, 0.094f, 0f, i * 0.010f, 0.112f, -0.006f, i * 0.018f, 0.122f, -0.014f), 0.004f, 0.0015f, 5, 2) }; wild(SMOOTH, 0.3f) { paint(rgb(0xE8A23A)); pebble(0f, 0.052f, 0.052f, 0.013f, 0.007f, 0.016f, 7, 10); paint(rgb(0xD98A2A)); pebble(0f, 0.043f, 0.049f, 0.011f, 0.005f, 0.012f, 6, 9); paint(rgb(0x1A1816)); for (s in intArrayOf(-1, 1)) pebble(s * 0.021f, 0.064f, 0.040f, 0.0075f, 0.0085f, 0.005f, 7, 9) } }
        trace = take { wild(CLOTH, 0f) { paint(r); val q = FloatArray(30 * 3); for (i in 0 until 30) { val a = i * 0.62f; val w = 0.018f + 0.0022f * i; q[i * 3] = sin(a) * w; q[i * 3 + 1] = 0.008f + 0.004f * (i % 3); q[i * 3 + 2] = cos(a) * w }; rope(q, 0.0055f, 0.0045f, 6, 2) } }
        all = man + listOf(red, blue, snug, chick, trace) }
    override fun intro(g: SleuthScene, t: Float, was: Float, friends: List<Actor>) { if (hit(was, t, 1.0f)) g.snd("bv_wind", 0.8f, 1f); if (hit(was, t, 1.9f)) { g.snd("gz_swish", 0.6f, 0.8f); friends.forEach { it.startle() } }
        if (t in 1.0f..3.0f && g.rf(0f, 1f) < 0.55f) g.part(ForestScene.PUFF, -2.4f, g.rf(0.2f, 1.7f), g.rf(-0.8f, 0.8f), g.rf(0.02f, 0.06f), g.rf(3.2f, 4.6f), g.rf(-0.1f, 0.3f), 0f, 1.3f, 0f, 0f, 1f, 1f, 1f); if (t > 1.9f) friends.forEach { it.lookAt(hx + (t - 1.9f) * 3f, 1f + (t - 1.9f) * 0.6f, 0f) } }
    override fun draw(g: SleuthScene, ph: Phase, t: Float, from: FloatArray?) { val c = g.time()
        when (ph) {
            Phase.BEFORE -> { val w = ease(t, 1.0f, 1.7f) * (1f - ease(t, 2.4f, 3.2f)); man(g, -4f * w + 2f * w * sin(t * 20f), -2.5f * w); val u = max(0f, t - 1.9f); if (u < 2f) red.show(g, set { mv(hx + 1.1f * u + 1.6f * u * u, 0.75f * u + 0.18f * sin(u * 5f), hz + 0.4f * u); mv(0f, 0.78f, 0f); turn(-9f * w - 150f * u, 0f, 0f, 1f); turn(120f * u, 0f, 1f, 0f); mv(0f, -0.78f, 0f) }) }
            Phase.GONE -> man(g, 1.5f * sin(c * 0.9f))
            Phase.HOME -> { man(g, 3f * sin(c * 2.4f)); val n = p.spot(Spot.NEST); snug.show(g, set { mv(n[0], n[1] - 0.03f, n[2]) }); for (i in 0..2) { val up = pop(t, 0.35f + 0.18f * i); if (up > 0f) chick.show(g, set { mv(n[0] + (i - 1) * 0.068f, n[1] - 0.06f + 0.05f * up + 0.012f * abs(sin(c * 7f + i * 1.3f)), n[2] + 0.03f - 0.03f * abs(i - 1f)); turn((i - 1) * 22f + 14f * sin(c * 1.7f + i), 0f, 1f, 0f); scl(0.95f * up) }) }
                // une autre écharpe pour le bonhomme : le farceur l'a tricotée
                val u = ease(t, 2.0f, 2.8f); if (u > 0f) blue.show(g, set { val q = p.marks.feast; val x = q[0] + (hx - q[0]) * u; val z = q[1] + (hz - q[1]) * u; mv(x, -0.25f * (1f - u) + 0.55f * 4f * u * (1f - u), z); mv(0f, 0.78f, 0f); turn(8f + 360f * (1f - u), 0f, 1f, 0f); scl(min(1f, u * 5f)); mv(0f, -0.78f, 0f) }) } }
    }
    override fun party(g: SleuthScene, t: Float, was: Float, guests: List<Actor>) { val n = p.spot(Spot.NEST); if (hit(was, t, 0.6f)) { g.snd("bv_bird", 0.7f, 1.2f); g.hearts(n[0], n[1] + 0.15f, n[2] + 0.1f, 5) }; if (hit(was, t, 2.8f)) { g.snd("vv_star", 0.5f, 1.1f); g.stars(hx, 1.1f, hz + 0.1f, 8, 0.9f) }; if (hit(was, t, 5.5f)) g.snd("bv_bird", 0.4f, 1.35f) }
}

// ------------------------------------------------------------------ 7. le bonhomme vert
/** Splatch ! Le bonhomme de neige est vert des pieds au cou. C'est un manteau de printemps ; il n'y manquait que les fleurs. */
internal class GreenTale(b: MB, p: Place) : SnowTale(b, p) {
    private val coat: List<SMesh>; private val bloom: SMesh; private val bunch: SMesh; private val sprout: SMesh; override val trace: SMesh; override val all: List<SMesh>
    override val shock = 1.4f; override val span = 4.6f
    private val green = rgb(0x5E8F45)
    /** Une couche de peinture épaisse, qui coule en langues vers le bas ; ouverte devant sur les boutons. */
    private fun MB.paintcoat(y: Float, r: Float, top: Float, low: Float, k: Int) = wild(SMOOTH, 0.30f) { val n = 72; val rows = 12; sheet(rows + 1, n + 1, floatArrayOf(0f, 0.3f, 0f), { u, w, q -> // la hauteur, puis l'épaisseur
         val a = (w + 1f) * 3.14159f; val drip = 0.10f * SN.vn((w + 1f) * 7f, k.toFloat(), 6, 14) + 0.07f * abs(sin(a * 5f + k)); val h = top + (low - drip - top) * u; val s = h.coerceIn(-0.995f, 0.995f); val c = sqrt(max(0f, 1f - s * s)); val fat = 1.050f + 0.026f * sstep(0.70f, 0.94f, u) - 0.090f * sstep(0.95f, 1f, u); q[0] = sin(a) * c * r * fat; q[1] = y + s * r * 0.92f * fat; q[2] = cos(a) * c * r * fat }) { u, w -> paint(green, 0.90f + 0.14f * SN.vn((w + 1f) * 9f, u * 5f, 3)) } }
    private fun MB.daisy(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, s: Float, c: FloatArray) { push(); translate(x, y, z); rotate(atan2(nx, nz) * 57.3f, 0f, 1f, 0f); rotate(90f - atan2(ny, sqrt(nx * nx + nz * nz)) * 57.3f, 1f, 0f, 0f); wild(LEAF, 0.08f) { for (i in 0 until 7) { push(); rotate(i * 360f / 7f, 0f, 1f, 0f); translate(0f, 0.004f, s * 0.52f); rotate(-12f, 1f, 0f, 0f); paint(c, 0.94f + 0.06f * (i % 2)); pebble(0f, 0f, 0f, s * 0.24f, s * 0.07f, s * 0.42f, 6, 10); pop() } }; wild(SMOOTH, 0.05f) { paint(rgb(0xE8A92E)); pebble(0f, s * 0.12f, 0f, s * 0.24f, s * 0.15f, s * 0.24f, 7, 10) }; pop() }
    init { val hues = hue(0xF4E9F0, 0xE98BA4, 0xF0C24A, 0xB79AE0)
        coat = listOf(take { paintcoat(0.245f, 0.300f, 0.86f, -0.45f, 1) }, take { paintcoat(0.615f, 0.215f, 0.80f, -0.75f, 2); wild(SMOOTH, 0.18f) { paint(cream); for ((y, z) in listOf(0.69f to 0.205f, 0.61f to 0.224f, 0.53f to 0.212f)) pebble(0f, y, z, 0.026f, 0.026f, 0.014f, 8, 12) } })
        bloom = take { var i = 0; while (i < 30) { val a = i * 2.39996f; val low = i % 5 < 3; val h = if (low) -0.15f + 0.85f * SN.hash(i, 1, 7) else -0.45f + 1.05f * SN.hash(i, 2, 7); val c = sqrt(max(0f, 1f - h * h)); val r = if (low) 0.310f else 0.224f; val y0 = if (low) 0.245f else 0.615f; val nx = sin(a) * c; val nz = cos(a) * c; i++; if (nz < -0.3f || (!low && abs(nx) < 0.22f && nz > 0f)) continue; daisy(nx * r, y0 + h * r * 0.92f, nz * r, nx, h, nz, 0.034f + 0.010f * SN.hash(i, 3, 7), hues[i % 4]) } }
        bunch = take { for (i in 0 until 9) { val a = i * 2.4f; val r = 0.026f * sqrt(i.toFloat()); val x = sin(a) * r; val z = cos(a) * r; wild(LEAF, 0.05f) { paint(rgb(0x5E8A3C)); rope(floatArrayOf(x * 0.2f, -0.12f, z * 0.2f, x, 0.10f, z), 0.005f, 0.004f, 5, 2) }; daisy(x, 0.10f + 0.02f * (i % 3), z, x * 5f, 1f, z * 5f + 0.4f, 0.040f, hues[i % 4]) }; wild(CLOTH, 0f) { paint(rgb(0xB8443A)); push(); translate(0f, -0.03f, 0f); hoop(0.026f, 0f, 0.010f, 7, 18); pop() } }
        sprout = take { for (i in 0 until 26) { val a = i * 2.4f; val r = 0.42f + 0.055f * i % 0.9f + 0.10f * SN.hash(i, 1, 2); val x = sin(a) * r; val z = cos(a) * r * 0.8f; wild(LEAF, 0.08f) { paint(rgb(0x6E9A3C)); rope(floatArrayOf(x, 0f, z, x + 0.006f, 0.07f, z), 0.005f, 0.004f, 5, 2); for (s in intArrayOf(-1, 1)) { push(); translate(x, 0.012f, z); rotate(s * 70f, 0f, 0f, 1f); leaflet(0.06f, 0.014f, 0.3f, 0.3f); pop() } }; daisy(x + 0.006f, 0.075f, z, 0.1f, 1f, 0.5f, 0.030f, hues[i % 4]) } }
        trace = take { wild(SMOOTH, 0.35f) { paint(green); for (q in listOf(floatArrayOf(0f, 0f, 0.060f), floatArrayOf(0.075f, 0.03f, 0.026f), floatArrayOf(-0.060f, 0.055f, 0.020f), floatArrayOf(0.02f, 0.085f, 0.014f))) pebble(q[0], 0.004f, q[1], q[2], 0.007f, q[2] * 0.8f, 6, 18) } }
        all = man + coat + listOf(bloom, bunch, sprout, trace) }
    override fun intro(g: SleuthScene, t: Float, was: Float, friends: List<Actor>) { for ((k, x) in floatArrayOf(1.4f, 1.9f).withIndex()) if (hit(was, t, x)) { g.snd(if (k == 0) "gz_splat" else "gz_splat_2", 0.6f, 1.1f - 0.1f * k); friends.forEach { it.startle() }; for (i in 0 until 16) g.part(ForestScene.PETAL, hx, 0.35f + 0.35f * k, hz + 0.25f, g.rf(0.014f, 0.034f), g.rf(-1.7f, 1.7f), g.rf(0.2f, 1.8f), g.rf(0.2f, 1.2f), 1.0f, 4.5f, 0.3f, 0.40f, 0.68f, 0.28f) }; if (hit(was, t, 2.8f)) g.snd("vv_pick2", 0.5f, 0.8f) }
    override fun draw(g: SleuthScene, ph: Phase, t: Float, from: FloatArray?) { val c = g.time(); val sq = if (ph == Phase.BEFORE) 3f * sin(c * 30f) * max(0f, 1f - abs(t - 1.65f) / 0.5f) else 0f; val nod = if (ph == Phase.HOME) 4f * sin(c * 2.6f) else 1.5f * sin(c * 0.9f); man(g, nod, sq)
        for ((k, q) in coat.withIndex()) { val u = if (ph == Phase.BEFORE) ease(t, 1.4f + 0.5f * k, 1.65f + 0.5f * k) else 1f; if (u > 0f) q.show(g, set { mv(hx, 0f, hz); turn(8f, 0f, 1f, 0f); turn(sq, 0f, 0f, 1f); val y = if (k == 0) 0.245f else 0.615f; mv(0f, y, 0f); val z = 0.86f + 0.14f * u; scl(z, z * (0.5f + 0.5f * u), z); mv(0f, -y, 0f) }) }
        if (ph == Phase.HOME) { val f = fly(t, from, hx, 0.95f, hz + 0.32f); val go = ease(t, 1.55f, 1.85f); if (go < 1f) bunch.show(g, set { mv(f[0], f[1] - 0.3f * go, f[2] - 0.2f * go); turn(30f * sin(t * 5f), 0f, 0f, 1f); scl(f[4] * 1.35f * (1f - go)) }); val u = pop(t, 1.75f, 0.6f); if (u > 0f) { bloom.show(g, set { mv(hx, 0f, hz); turn(8f, 0f, 1f, 0f); mv(0f, 0.4f, 0f); scl(0.80f + 0.20f * u); mv(0f, -0.4f, 0f) }); sprout.show(g, set { mv(hx, -0.10f + 0.10f * u, hz + 0.05f); scl(0.7f + 0.3f * u, u, 0.7f + 0.3f * u) }) } }
    }
    override fun party(g: SleuthScene, t: Float, was: Float, guests: List<Actor>) { if (hit(was, t, 1.8f)) { g.snd("vv_land", 0.4f, 1.2f); g.snd("rl_grow", 0.5f, 1.1f); g.stars(hx, 0.8f, hz + 0.2f, 10, 1.1f) }; if (t > 2f && g.rf(0f, 1f) < 0.10f) g.part(ForestScene.PETAL, hx + g.rf(-0.9f, 0.9f), 2.2f, hz + g.rf(-0.3f, 0.7f), g.rf(0.022f, 0.036f), g.rf(-0.2f, 0.2f), -0.4f, 0f, 4f, 0.05f, 0.5f, 0.96f, 0.72f, 0.80f) }
}
