package com.goodbrainrot.app.ui.lab

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** En quoi est faite une chose : seul le fer est attiré (l'aluminium brille, mais ne colle pas). */
internal enum class Matter { IRON, WOOD, PLASTIC, FOIL, GLASS; val magnetic: Boolean get() = this == IRON }

/** Un aimant en fer à cheval : deux pôles, l'un pousse et l'autre tire, à [GAP] de chaque côté du milieu. Calcul pur. */
internal object Magnet {
    const val GAP = 0.36f; const val G = 30f
    /** À cette distance d'un pôle, un objet en fer pèse exactement ce que l'aimant tire ; ça chute très vite au-delà. */
    const val REACH = 0.62f
    private const val SOFT = 0.02f
    /** Le champ en (x, y, z) pour un aimant dont le milieu des pôles est à l'origine. */
    fun field(x: Float, y: Float, z: Float, o: FloatArray) {
        val a = x + GAP; val b = x - GAP; val p = y * y + z * z + SOFT; val r = a * a + p; val s = b * b + p; val k = 1f / (r * sqrt(r)); val l = 1f / (s * sqrt(s)); o[0] = a * k - b * l; o[1] = y * (k - l); o[2] = z * (k - l)
    }
    /** Ce que l'aimant tire sur un objet en fer : une accélération, vers les pôles. */
    fun pull(x: Float, y: Float, z: Float, o: FloatArray) {
        o.fill(0f, 0, 3); val k0 = G * REACH * REACH * REACH * REACH * REACH; for (s in -1..1 step 2) { val dx = s * GAP - x; val r = max(0.16f, sqrt(dx * dx + y * y + z * z)); val f = min(170f, k0 / (r * r * r * r * r)) / r; o[0] += dx * f; o[1] -= y * f; o[2] -= z * f }
    }
    /** Repère des lignes : il garde la même valeur tout au long d'une ligne de champ. */
    fun line(x: Float, y: Float, z: Float): Float { val p = y * y + z * z + SOFT; val a = x + GAP; val b = x - GAP; return a / sqrt(a * a + p) - b / sqrt(b * b + p) }
}

/** Une chose posée sur l'établi. [q] : son orientation ; [half] : demi-longueur ; [rest] : hauteur de son milieu quand elle est posée. */
internal class Piece(val matter: Matter, val hx: Float, val hz: Float, val half: Float, val rest: Float, val lying: FloatArray, val chain: Boolean = false) {
    enum class At { BENCH, HAND, FLY, STUCK, FALL }
    var at = At.BENCH; var x = hx; var y = rest; var z = hz; var vx = 0f; var vy = 0f; var vz = 0f; val q = lying.clone(); private val want = FloatArray(4); private val tmp = FloatArray(4); private val f = FloatArray(3)
    /** Où elle est collée : le pôle (-1 ou 1), sa place autour, ou la pièce à laquelle elle pend. */
    var pole = 0; var slot = 0; var parent: Piece? = null; var t = 0f; var hop = 0f; private var swX = 0f; private var swZ = 0f; private var wvX = 0f; private var wvZ = 0f; var endX = 0f; var endY = 0f; var endZ = 0f
    val free: Boolean get() = at == At.BENCH || at == At.FALL || at == At.FLY
    /** L'aimant (milieu des pôles en [mx], [my], [mz]) agit ; vrai quand elle arrive au contact. */
    fun drawn(mx: Float, my: Float, mz: Float, dt: Float): Boolean {
        if (!matter.magnetic || !free) return false; Magnet.pull(x - mx, y - my, z - mz, f)
        if (at == At.BENCH) { if (f[1] > Magnet.G) { at = At.FLY; t = 0f; vx = 0f; vy = 0.6f; vz = 0f } else { val h = sqrt(f[0] * f[0] + f[2] * f[2]); val hold = 0.42f * (Magnet.G - max(0f, f[1])); if (h > hold) { val k = min(1.6f, (h - hold) * 0.10f) * dt / h; x += f[0] * k; z += f[2] * k } else hop = max(hop, 0.18f * ss(0.5f, 1f, h / hold)); return false } }
        if (at == At.FALL && t < 0.45f) return false
        if (at == At.FALL) { if (f[1] < Magnet.G * 1.2f) return false; at = At.FLY; t = 0f }
        t += dt; vx += f[0] * dt; vy += (f[1] - Magnet.G) * dt; vz += f[2] * dt; val d = 1f - min(1f, dt * 3f); vx *= d; vy *= d; vz *= d; x += vx * dt; y = max(rest * 0.6f, y + vy * dt); z += vz * dt
        val side = if (x < mx) -1 else 1; val dx = mx + side * Magnet.GAP - x; val r = sqrt(dx * dx + (my - y) * (my - y) + (mz - z) * (mz - z)); if (r < half * 0.6f + 0.16f || t > 0.6f) { pole = side; return true }
        if (r > 1.1f) { at = At.FALL; t = 0f }; return false
    }
    fun stick(p: Int, s: Int, up: Piece?) { at = At.STUCK; pole = p; slot = s; parent = up; t = 0f }
    /** Pend sous son point d'attache ; s'il n'y a pas la place, elle s'écarte. [ax], [az] : l'élan de l'aimant. */
    fun hang(px: Float, py: Float, pz: Float, ax: Float, az: Float, dt: Float) {
        t += dt; val len = 2f * half - 0.05f; val room = py - 0.05f; val lean = kotlin.math.acos((room / len).coerceIn(0f, 1f)) + 0.10f + (if (slot == 0) 0f else 0.10f); val base = if (pole < 0) -PI2 else PI2; val a = parent?.let { base + (it.slot - 1) * 0.72f * -pole } ?: (base + (slot - 1) * 0.72f * -pole)
        wvX += (-60f * swX - 5f * wvX - ax * 0.55f) * dt; wvZ += (-60f * swZ - 5f * wvZ - az * 0.55f) * dt; swX = (swX + wvX * dt).coerceIn(-0.5f, 0.5f); swZ = (swZ + wvZ * dt).coerceIn(-0.5f, 0.5f); val give = 1f - ss(0.35f, 1.1f, lean)
        // son axe : vers le bas, écarté de [lean] dans la direction [a], plus le balancement
        var ux = sn(a) * sn(lean) + swX * give; var uy = -cs(lean); var uz = cs(a) * sn(lean) + swZ * give; val l = 1f / sqrt(ux * ux + uy * uy + uz * uz); ux *= l; uy *= l; uz *= l
        Q.aim(want, -ux, -uy, -uz, a); Q.turn(q, want, 1f - Math.exp(-22.0 * dt).toFloat()); Q.apply(q, 0f, half - 0.03f, 0f, f); val k = 1f - Math.exp(-34.0 * dt).toFloat(); x += (px - f[0] - x) * k; y += (py - f[1] - y) * k; z += (pz - f[2] - z) * k; Q.apply(q, 0f, -half + 0.05f, 0f, f); endX = x + f[0]; endY = y + f[1]; endZ = z + f[2]
    }
    /** Retombe à sa place, en cloche. */
    fun drop() { if (at == At.BENCH) return; parent = null; at = At.FALL; t = 0f; val d = sqrt((hx - x) * (hx - x) + (hz - z) * (hz - z)); val h = 0.3f + 0.22f * d; val up = sqrt(2f * Magnet.G * h); val s = (up + sqrt(max(0.01f, up * up + 2f * Magnet.G * (y - rest)))) / Magnet.G; vx = (hx - x) / s; vz = (hz - z) / s; vy = up; bounce = 0; swX = 0f; swZ = 0f; wvX = 0f; wvZ = 0f }
    private var bounce = 0
    /** Chute, rebond, repos ; rend la force du choc quand elle touche le bois. */
    fun settle(dt: Float): Float {
        hop = max(0f, hop - dt * 1.6f); if (at == At.BENCH) { if (abs(x - hx) + abs(z - hz) > 0.01f && f[1] < 1f) { x = ease(x, hx, 2f, dt); z = ease(z, hz, 2f, dt) }; Q.turn(q, lying, 1f - Math.exp(-12.0 * dt).toFloat()); y = ease(y, rest, 18f, dt); return 0f }
        if (at != At.FALL) return 0f; t += dt; vy -= Magnet.G * dt; x += vx * dt; y += vy * dt; z += vz * dt; Q.turn(q, lying, 1f - Math.exp(-9.0 * dt).toFloat())
        if (y > rest || vy > 0f) return 0f; val hit = min(1f, -vy / 8f); y = rest; if (bounce++ == 0) { vy = -vy * 0.24f; vx = (hx - x) * 3f; vz = (hz - z) * 3f } else { at = At.BENCH; vx = 0f; vy = 0f; vz = 0f }; return hit
    }
    fun still() { f.fill(0f) }
    fun put(o: FloatArray, k: Float = 1f) = Q.mat(q, o, x, y + 0.10f * abs(sn(hop * 22f)) * hop, z, k)
    private companion object { const val PI2 = 1.5708f }
}

/** Orientations, en quatre nombres (x, y, z, w). */
internal object Q {
    fun euler(yaw: Float, pitch: Float = 0f, roll: Float = 0f): FloatArray { val a = floatArrayOf(0f, sn(yaw / 2), 0f, cs(yaw / 2)); val b = floatArrayOf(sn(pitch / 2), 0f, 0f, cs(pitch / 2)); val c = floatArrayOf(0f, 0f, sn(roll / 2), cs(roll / 2)); return mul(mul(a, b), c) }
    fun mul(a: FloatArray, b: FloatArray) = floatArrayOf(a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1], a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0], a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3], a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2])
    /** L'axe y vers (ux, uy, uz), après un tour de [spin] sur lui-même. */
    fun aim(o: FloatArray, ux: Float, uy: Float, uz: Float, spin: Float) {
        // le plus court chemin de (0, 1, 0) vers u
        var x = uz; var z = -ux; var w = 1f + uy; if (w < 1e-3f) { x = 1f; z = 0f; w = 0f }; val l = 1f / sqrt(x * x + z * z + w * w); x *= l; z *= l; w *= l; val s = sn(spin / 2); val c = cs(spin / 2)
        o[0] = x * c - z * s; o[1] = w * s; o[2] = z * c + x * s; o[3] = w * c
    }
    /** Tourne [q] vers [to] de la part [k]. */
    fun turn(q: FloatArray, to: FloatArray, k: Float) { var d = 0f; for (i in 0..3) d += q[i] * to[i]; val s = if (d < 0f) -1f else 1f; var l = 0f; for (i in 0..3) { q[i] += (to[i] * s - q[i]) * k; l += q[i] * q[i] }; l = 1f / sqrt(l); for (i in 0..3) q[i] *= l }
    fun apply(q: FloatArray, x: Float, y: Float, z: Float, o: FloatArray) { val tx = 2 * (q[1] * z - q[2] * y); val ty = 2 * (q[2] * x - q[0] * z); val tz = 2 * (q[0] * y - q[1] * x); o[0] = x + q[3] * tx + q[1] * tz - q[2] * ty; o[1] = y + q[3] * ty + q[2] * tx - q[0] * tz; o[2] = z + q[3] * tz + q[0] * ty - q[1] * tx }
    fun mat(q: FloatArray, o: FloatArray, x: Float, y: Float, z: Float, s: Float = 1f) {
        val a = q[0]; val b = q[1]; val c = q[2]; val w = q[3]
        o[0] = (1 - 2 * (b * b + c * c)) * s; o[1] = 2 * (a * b + c * w) * s; o[2] = 2 * (a * c - b * w) * s; o[3] = 0f; o[4] = 2 * (a * b - c * w) * s; o[5] = (1 - 2 * (a * a + c * c)) * s; o[6] = 2 * (b * c + a * w) * s; o[7] = 0f; o[8] = 2 * (a * c + b * w) * s; o[9] = 2 * (b * c - a * w) * s; o[10] = (1 - 2 * (a * a + b * b)) * s; o[11] = 0f; o[12] = x; o[13] = y; o[14] = z; o[15] = 1f
    }
}

/**
 * La limaille de fer sous sa vitre : [n] grains dans un plateau de [w] x [d]. Chaque grain s'aligne sur le champ et glisse un peu vers
 * la ligne voisine : les lignes apparaissent. L'aimant parti, le dessin reste (les grains frottent) ; une secousse l'efface.
 */
internal class Filings(val n: Int, val w: Float, val d: Float) {
    val x = FloatArray(n); val z = FloatArray(n); val dx = FloatArray(n); val dy = FloatArray(n); val dz = FloatArray(n); val size = FloatArray(n) { 0.020f + 0.032f * rnd(it, 5) * rnd(it, 6) }; private val o = FloatArray(3); private var turn = 0; private var shake = 0f
    /** À quel point le dessin est net, 0 à 1. */
    var drawn = 0f; private set
    init { for (i in 0 until n) { x[i] = (rnd(i, 1) - 0.5f) * w; z[i] = (rnd(i, 2) - 0.5f) * d; val a = rnd(i, 3) * TAU; dx[i] = cs(a); dz[i] = sn(a) } }
    fun shake() { shake = 0.5f; drawn = 0f }
    /** L'aimant est en (mx, my, mz) par rapport au plateau. */
    fun step(mx: Float, my: Float, mz: Float, dt: Float): Boolean {
        if (shake > 0f) { shake -= dt; turn++; val e = 1f - Math.exp(-7.0 * dt).toFloat(); for (i in 0 until n) { x[i] += ((rnd(i, 11) - 0.5f) * w - x[i]) * e; z[i] += ((rnd(i, 12) - 0.5f) * d - z[i]) * e; val a = rnd(i, 13) * TAU; dx[i] += (cs(a) - dx[i]) * e; dy[i] *= 1f - e; dz[i] += (sn(a) - dz[i]) * e }; return true }
        if (my > 1.6f || abs(mx) > w * 0.5f + 1.3f || abs(mz) > d * 0.5f + 1.3f) return false
        turn++; var good = 0f; var seen = 0; var i = turn and 1; val h = dt * 2f
        while (i < n) {
            val px = x[i] - mx; val pz = z[i] - mz; Magnet.field(px, -my, pz, o); val b = sqrt(o[0] * o[0] + o[1] * o[1] + o[2] * o[2]); val k = ss(0.55f, 2.6f, b); if (k > 0f) {
                val l = 1f / b; val s = if (o[0] * dx[i] + o[2] * dz[i] < 0f) -l else l; val e = min(1f, h * 10f * k); dx[i] += (o[0] * s - dx[i]) * e; dy[i] += (abs(o[1]) * l * 0.85f - dy[i]) * e; dz[i] += (o[2] * s - dz[i]) * e
                // vers la ligne la plus proche, puis un rien vers les pôles
                val c = Magnet.line(px, my, pz); val gx = (Magnet.line(px + 0.01f, my, pz) - c) * 100f; val gz = (Magnet.line(px, my, pz + 0.01f) - c) * 100f; val g = sqrt(gx * gx + gz * gz); if (g > 0.05f) { val v = -sn(c / STEP * TAU) * 0.055f * k * h * 6f; val m = v.coerceIn(-STEP / g * 0.12f, STEP / g * 0.12f); x[i] += gx / g * m; z[i] += gz / g * m }
                val q = if (px < 0f) -Magnet.GAP - px else Magnet.GAP - px; val r = sqrt(q * q + pz * pz); if (r > 0.05f) { val v = 0.10f * k * k * h * ss(0.04f, 0.2f, r); x[i] += q / r * v; z[i] += -pz / r * v }
                x[i] = x[i].coerceIn(-w / 2, w / 2); z[i] = z[i].coerceIn(-d / 2, d / 2); good += k; seen++ }
            i += 2 }
        if (seen > n / 10) drawn = min(1f, drawn + dt * 1.1f * good / seen); return seen > 0
    }
    /** L'angle d'un grain, à plat. */
    fun angle(i: Int) = atan2(dz[i], dx[i])
    companion object { /** Écart entre deux lignes dessinées, dans la mesure de [Magnet.line]. */ const val STEP = 0.17f }
}
