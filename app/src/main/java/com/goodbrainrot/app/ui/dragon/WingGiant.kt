package com.goodbrainrot.app.ui.dragon

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Le corps des grandes créatures : la peau vient de scripts/make_dragon_giants.py ; ici, leur poids, leur souffle et leur regard. Tout est lent :
// rien de ce qui pèse une montagne ne sursaute.
// ===========================================================================

/** Les corps déjà lus, partagés entre les vols. */
internal object Herd {
    private val kept = HashMap<String, Beast>(); val RIVALS = arrayOf("rival1.bin", "rival2.bin")
    @Synchronized fun get(name: String): Beast? = kept[name] ?: WingArt.files?.let { f -> Beast(f.raw(name)).also { kept[name] = it } }
}

/** Couleurs d'une créature : peau sombre, peau claire, visage, griffes, plaque sombre, iris, plaque claire, lueur, mousse, feuillage. */
internal object Coats {
    private fun coat(vararg c: FloatArray) = FloatArray(40).also { o -> for ((i, q) in c.withIndex()) for (k in 0..2) o[i * 4 + k] = q[k] }
    val ALL: Array<FloatArray> by lazy { arrayOf(coat(lin(0x5C4A3C, 0.62f), lin(0xA58E78, 0.62f), lin(0xC9B878, 0.62f), lin(0xBFA27C, 0.6f), lin(0x6E5C50, 0.55f), lin(0x6E7C8C, 0.8f), lin(0xB8A592, 0.62f), lin(0xFFC060), lin(0x7FA030, 0.62f), lin(0x23503C, 0.6f)),
        coat(lin(0x0E3A3C, 0.8f), lin(0x2E7A68, 0.72f), lin(0xD8B45C, 0.62f), lin(0xE8D8A0, 0.66f), lin(0x8A4A22, 0.75f), lin(0xE08A2C, 0.9f), lin(0xE8A050, 0.75f), lin(0x8CF0E0, 0.8f), lin(0xB8442E, 0.62f), lin(0x2E7A68, 0.6f)),
        coat(lin(0x3A4668, 0.75f), lin(0x8494B8, 0.66f), lin(0xF2EEE4, 0.66f), lin(0x4A4650, 0.8f), lin(0x3A4668, 0.7f), lin(0xF0A81E), lin(0xC8CCD8, 0.66f), lin(0xFFE27A, 1.6f), lin(0xE8E4DC, 0.7f), lin(0x3A4668, 0.6f)),
        // la tortue du volcan : basalte et braise ; celle de la montagne creuse : pierre pâle et bronze
        coat(lin(0x3A3230, 0.62f), lin(0x7A6A60, 0.62f), lin(0xB89468, 0.62f), lin(0x8A7460, 0.6f), lin(0x352E30, 0.6f), lin(0xFFA040, 0.9f), lin(0x6E625E, 0.62f), lin(0xFF7A2C, 1.3f), lin(0x8A7A34, 0.55f), lin(0x4A4424, 0.6f)),
        coat(lin(0x4A4C54, 0.62f), lin(0x9A96A0, 0.62f), lin(0xC8AE7C, 0.62f), lin(0xB08A58, 0.62f), lin(0x5C5A64, 0.58f), lin(0x4A8C9C, 0.9f), lin(0xA8A2A0, 0.62f), lin(0xFFB050, 1.1f), lin(0x7A8A54, 0.6f), lin(0x34503C, 0.6f))) }
}

internal class Giant(val m: Beast, val foe: Foe, val ring: Ring) {
    val bones = Bones(m); val pos = Vec(); private val rq = FloatArray(4); val coat = Coats.ALL[foe.coat]
    /** Paupières (1 : fermées), regard, lueur des sillons quand elle est apaisée. */
    var blink = 1f; private set
    var gazeX = 0f; private set
    var gazeY = 0f; private set
    var glow = 0f; private set
    val radius: Float get() = 11.5f * foe.scale
    private val rest = PI.toFloat() - ring.turn; var yaw = rest; private set
    private val coil = if (foe.kind == Foe.SERPENT) Coil() else null; private val pt = FloatArray(9); private var climb = 0f; private var wing = 0f
    private var clock = 0f; private var hx = 0f; private var hy = 0f; private var jaw = 0f; private val legs = FloatArray(4); private var sway = 0f; private var lean = 0f; private var next = 3f; private val v = Vec()
    companion object { const val HOVER = 60f; private const val NECK = 1; private const val HEAD = 5; private const val JAW = 6; private const val TAIL = 7; private val UP = intArrayOf(9, 12, 15, 18) }

    fun step(d: Duel, s: WingSim, dt: Float) {
        clock += dt; val e = d.rise; val up = e * e * (3f - 2f * e); val calm = if (d.calm) step01(0f, 2.5f, d.calmT) else 0f
        // où est l'enfant, vu d'elle
        val dx = s.x - ring.cx; val dt0 = s.t - foe.t; val c = cos(ring.turn); val n = sin(ring.turn); val lx = -(dx * c - dt0 * n) / foe.scale; val lz = (dx * n + dt0 * c) / foe.scale; val ly = (s.y - foe.y) / foe.scale
        val tall = when (foe.kind) { Foe.SERPENT -> 6.4f; Foe.OWL -> HOVER / foe.scale; else -> 6.7f }
        val want = atan2(-lx, -lz - 5f).coerceIn(-1.05f, 1.05f) * (1f - 0.75f * calm); val far = sqrt(lx * lx + lz * lz); val high = atan2(ly - tall, max(far - 7f, 4f)).coerceIn(-0.35f, 0.45f)
        hx = approach(hx, if (abs(lx) < 1.5f && lz > 0f) 0f else want, 0.9f, dt); hy = approach(hy, if (d.calm) 0.22f else high, 0.9f, dt); jaw = approach(jaw, d.breath + 0.12f * calm, 3f, dt)
        gazeX = approach(gazeX, (want - hx).coerceIn(-1f, 1f), 3f, dt); gazeY = approach(gazeY, (high - hy).coerceIn(-1f, 1f), 3f, dt); glow = approach(glow, if (foe.kind == Foe.OWL) (1f - d.lit / d.lamps.size.toFloat()) * (0.45f + 0.55f * step01(0.2f, 0.9f, sin(clock * 2.3f) * sin(clock * 3.7f + 1f))) else calm * (0.34f + 0.10f * sin(clock * 1.4f)), if (foe.kind == Foe.OWL) 7f else 1.5f, dt)
        next -= dt; if (next < 0f) next = 3.5f + 3f * chance((clock * 10f).toInt(), 4); val shut = if (next < 0.5f) 1f - abs(next - 0.25f) / 0.25f else 0f; blink = max(max(shut, 1f - step01(0.45f, 0.75f, e)), 0.52f * calm)
        legs.fill(0f); for (q in d.stomps) legs[q.leg] = max(legs[q.leg], q.lift); val l = (legs[0] + legs[1]) - (legs[2] + legs[3]); sway = approach(sway, l, 2.4f, dt); lean = approach(lean, (legs[0] + legs[2]) - (legs[1] + legs[3]), 2.4f, dt)
        when (foe.kind) { Foe.SERPENT -> swim(up, calm); Foe.OWL -> hover(up, calm, atan2(-dx, dt0), dt); else -> walk(e, up, calm) }
        // les lanternes suivent le corps
        for ((i, p) in spots.withIndex()) { val q = d.lamps[i]; if (p[0] < 0f) { val cc = foe.scale; val rx = -p[1] * cc; val rt = p[3] * cc; q.x = ring.cx + rx * c + rt * n; q.t = foe.t - rx * n + rt * c; q.y = foe.y + p[2] * cc + LAMP_H + 0.9f * sin(clock * 0.7f + i * 1.7f) } else { bones.world(p[0].toInt(), p[1], p[2], p[3], v); q.x = v.x; q.y = v.y + LAMP_H; q.t = -v.z } }
    }
    private val spots = Giants.lamps(foe.kind)
    private fun walk(e: Float, up: Float, calm: Float) {
        val b = bones; b.rest(); val br = sin(clock * 0.9f); val br2 = sin(clock * 0.9f - 0.8f)
        for (i in 0..3) { b.turn(NECK + i, 1f, 0f, 0f, hy * 0.20f + 0.012f * br2 - (1f - up) * (if (i < 2) 0.42f else 0.20f) - 0.05f * jaw + 0.018f * sin(clock * 0.55f + i)); b.turn(NECK + i, 0f, 1f, 0f, hx * 0.21f + 0.014f * sin(clock * 0.4f + i * 0.7f) + 0.03f * calm * sin(clock * 0.8f)) }
        b.turn(HEAD, 1f, 0f, 0f, hy * 0.25f + 0.02f * br + 0.10f * jaw + 0.08f * calm); b.turn(HEAD, 0f, 1f, 0f, hx * 0.18f); b.turn(HEAD, 0f, 0f, 1f, 0.05f * sin(clock * 0.6f) * (0.4f + calm)); b.turn(JAW, 1f, 0f, 0f, -0.42f * jaw - 0.015f * br)
        b.turn(TAIL, 0f, 1f, 0f, 0.16f * sin(clock * 0.8f)); b.turn(TAIL + 1, 0f, 1f, 0f, 0.22f * sin(clock * 0.8f - 0.9f))
        for (k in 0..3) { val a = legs[k]; val front = k % 2 == 0; b.turn(UP[k], 1f, 0f, 0f, (if (front) 0.46f else 0.38f) * a - lean * 0.02f); b.turn(UP[k] + 1, 1f, 0f, 0f, -0.62f * a); b.turn(UP[k] + 2, 1f, 0f, 0f, 0.26f * a); if (a < 0.05f) b.turn(UP[k], 0f, 0f, 1f, sway * 0.02f) }
        Q.euler(rest, lean * 0.014f + 0.004f * br, -sway * 0.022f + 0.10f * (1f - up) * sin(clock * 5f) * e * 0.25f, rq); val s0 = foe.scale; pos.set(ring.cx, foe.y - 3.35f * s0 * (1f - up) + 0.035f * s0 * br - 0.05f * s0 * abs(sway), -foe.t); b.solve(pos.x, pos.y, pos.z, rq, s0)
    }
    /** Le serpent : son tracé, puis la tête qui se tourne vers l'enfant. */
    private fun swim(up: Float, calm: Float) {
        val k = coil!!; k.shape(clock, up, legs, 2.5f * hx); val o = bones.out; val s = foe.scale; val cy = cos(yaw); val sy = sin(yaw); pos.set(ring.cx, foe.y, -foe.t); var ux = 0f; var uy = 0f; var uz = 0f
        for (i in 0 until m.bones - 2) {
            val d = i * Coil.GAP; k.at(d, pt); val px = pt[0]; val py = pt[1]; val pz = pt[2]; k.at(d + 0.6f, pt); var ax = pt[0]; var ay = pt[1]; var az = pt[2]; k.at(max(0f, d - 0.6f), pt); ax -= pt[0]; ay -= pt[1]; az -= pt[2]; var l = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(1e-5f); ax /= l; ay /= l; az /= l
            if (i == 0) { ux = az; uy = 0f; uz = -ax }; val e = ux * ax + uy * ay + uz * az; ux -= ax * e; uy -= ay * e; uz -= az * e; l = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-5f); ux /= l; uy /= l; uz /= l
            lay(o, 2 + i, ux, uy, uz, ay * uz - az * uy, az * ux - ax * uz, ax * uy - ay * ux, ax, ay, az, px, py, pz, s, cy, sy)
        }
        // la tête : vers l'enfant, sans jamais se tordre
        k.at(0f, pt); val p = hy + 0.10f - 0.20f * calm; val f = cos(p); val fx = -sin(hx) * f; val fy = sin(p); val fz = -cos(hx) * f; var rx = -fz; var rz = fx; val l = sqrt(rx * rx + rz * rz).coerceAtLeast(1e-5f); rx /= l; rz /= l; val zx = -fx; val zy = -fy; val zz = -fz; val hx0 = pt[0]; val hy0 = pt[1]; val hz0 = pt[2]
        val yx = zy * rz; val yy = zz * rx - zx * rz; val yz = -zy * rx; lay(o, 0, rx, 0f, rz, yx, yy, yz, zx, zy, zz, hx0, hy0, hz0, s, cy, sy)
        // la mâchoire tourne autour de sa charnière
        val g = 0.42f * jaw; val cg = cos(g); val sg = sin(g); val jy = m.joint[4]; val jz = m.joint[5]; lay(o, 1, rx, 0f, rz, yx * cg - zx * sg, yy * cg - zy * sg, yz * cg - zz * sg, yx * sg + zx * cg, yy * sg + zy * cg, yz * sg + zz * cg, hx0 + yx * jy + zx * jz, hy0 + yy * jy + zy * jz, hz0 + yz * jy + zz * jz, s, cy, sy)
    }
    /** Pose l'os [i] : ses trois axes (en unités du modèle), l'endroit où va son articulation, puis la place de la bête dans le monde. */
    private fun lay(o: FloatArray, i: Int, ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, cx: Float, cy0: Float, cz: Float, px: Float, py: Float, pz: Float, s: Float, cy: Float, sy: Float) {
        val jx = m.joint[i * 3]; val jy = m.joint[i * 3 + 1]; val jz = m.joint[i * 3 + 2]; val tx = px - (ax * jx + bx * jy + cx * jz); val ty = py - (ay * jx + by * jy + cy0 * jz); val tz = pz - (az * jx + bz * jy + cz * jz); val r = i * 12
        o[r] = (cy * ax + sy * az) * s; o[r + 1] = (cy * bx + sy * bz) * s; o[r + 2] = (cy * cx + sy * cz) * s; o[r + 3] = (cy * tx + sy * tz) * s + pos.x
        o[r + 4] = ay * s; o[r + 5] = by * s; o[r + 6] = cy0 * s; o[r + 7] = ty * s + pos.y
        o[r + 8] = (cy * az - sy * ax) * s; o[r + 9] = (cy * bz - sy * bx) * s; o[r + 10] = (cy * cz - sy * cx) * s; o[r + 11] = (cy * tz - sy * tx) * s + pos.z
    }
    /** Le harfang : il plane sur place, de très grands coups d'ailes, et pivote lentement pour suivre l'enfant. */
    private fun hover(up: Float, calm: Float, to: Float, dt: Float) {
        var w = to; while (w - yaw > PI_F) w -= TAU_F; while (w - yaw < -PI_F) w += TAU_F; val turn = ((w - yaw) * 0.6f).coerceIn(-0.40f, 0.40f) * up * (1f - 0.7f * calm); yaw += turn * dt
        val hit = max(max(legs[0], legs[1]), max(legs[2], legs[3])); wing += dt * (2.3f + 0.9f * (1f - up) - 0.5f * calm); climb = approach(climb, 16f * calm, 0.6f, dt); val a = 0.62f + 0.45f * hit + 0.25f * (1f - up) - 0.10f * calm; val s1 = sin(wing); val s2 = sin(wing - 0.7f); val s3 = sin(wing - 1.4f); val b = bones; b.rest()
        b.turn(1, 0f, 1f, 0f, hx * 0.5f * (1f - step01(0.4f, 1.6f, abs(w - yaw))) + 0.05f * sin(clock * 0.5f)); b.turn(1, 1f, 0f, 0f, -0.30f + hy * 0.5f + 0.10f * jaw); b.turn(1, 0f, 0f, 1f, 0.10f * sin(clock * 0.37f) + 0.12f * calm); b.turn(2, 1f, 0f, 0f, 0.08f * s3)
        for (j in 0..1) { val g = if (j == 0) 1f else -1f; val o = j * 9; b.turn(5 + o, 0f, 0f, 1f, g * (0.12f + 0.55f * s1 * a)); b.turn(6 + o, 0f, 0f, 1f, g * (-0.06f + 0.30f * s2 * a)); b.turn(7 + o, 0f, 0f, 1f, g * (0.04f + 0.28f * s3 * a)); b.turn(8 + o, 0f, 0f, 1f, g * 0.10f * s2 * a); b.turn(9 + o, 0f, 0f, 1f, g * 0.14f * s3 * a); b.turn(10 + o, 0f, 0f, 1f, g * 0.12f * s3 * a); b.turn(11 + o, 0f, 0f, 1f, g * 0.22f * s3 * a); b.turn(3 + o, 1f, 0f, 0f, 0.5f) }
        Q.euler(yaw, 0.10f * (1f - up) + 0.03f * s2, -turn * 0.35f, rq); pos.set(ring.cx, foe.y + HOVER + climb + 105f * (1f - up) - 1.9f * s2 * a, -foe.t); b.solve(pos.x, pos.y, pos.z, rq, foe.scale)
    }
    /** Le dessous d'une patte (0 à 3), dans le monde. */
    fun foot(k: Int, o: Vec): Vec = if (foe.kind != Foe.TORTOISE) { val p = Giants.foot(k); val x = p[1] * foe.scale; val z = p[3] * foe.scale; o.set(pos.x + cos(rest) * x + sin(rest) * z, foe.y, pos.z - sin(rest) * x + cos(rest) * z) } else bones.world(UP[k] + 2, m.joint[(UP[k] + 2) * 3], 0f, m.joint[(UP[k] + 2) * 3 + 2], o)
    fun mouth(o: Vec): Vec = when (foe.kind) { Foe.SERPENT -> bones.world(0, 0f, -0.1f, -3.2f, o); Foe.OWL -> bones.world(1, 0f, 0.4f, -3.4f, o); else -> bones.world(HEAD, 0f, 6.55f, -9.5f, o) }
}
/** Hauteur de la flamme au-dessus du pied d'une lanterne. */
internal const val LAMP_H = 5.6f
