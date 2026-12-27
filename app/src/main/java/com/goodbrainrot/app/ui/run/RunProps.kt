package com.goodbrainrot.app.ui.run

import com.goodbrainrot.app.ui.broom.Kind
import com.goodbrainrot.app.ui.broom.Loom
import com.goodbrainrot.app.ui.broom.PIF
import com.goodbrainrot.app.ui.broom.cs
import com.goodbrainrot.app.ui.broom.lerp
import com.goodbrainrot.app.ui.broom.rnd
import com.goodbrainrot.app.ui.broom.sn
import com.goodbrainrot.app.ui.broom.step01
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

// ===========================================================================
// La course — tout ce qui est posé dans la mine : traverses, lanternes, étais, cristaux, blocs, wagonnets, cabanes. Taillé et tourné
// à la main par le calcul ; une seule fois par sorte, dessiné autant de fois qu'on veut. Le dessus des traverses est à zéro.
// ===========================================================================
internal object RunProps {
    val ALL = ArrayList<Kind>()
    private fun kind(id: String, cast: Boolean = true, farAt: Float = 14f, farQ: Float = 0.5f, thin: Boolean = false, make: Loom.() -> Unit): Kind = Kind(id, 0, cast, false, farAt, farQ, thin, make).also { it.index = ALL.size; ALL += it }

    private const val OAK = 0x6A5644; private const val PINE = 0x80684E; private const val GREY = 0x6C5F52; private const val IRON = 0x3B3633; private const val BRASS = 0x7A5A34

    private fun Loom.wood(c: Int = OAK, size: Float = 1.3f) = ink(c, TexR.WOOD, size, 0.14f)
    private fun Loom.iron(c: Int = IRON) = ink(c, TexR.METAL, 0.5f, 0.55f)
    /** Une pièce de bois équarrie, de A à B dans le plan x-y. */
    private fun Loom.beam(ax: Float, ay: Float, bx: Float, by: Float, z: Float, hw: Float, hz: Float) { val dx = bx - ax; val dy = by - ay; val l = sqrt(dx * dx + dy * dy); at((ax + bx) / 2f, (ay + by) / 2f, z, az = kotlin.math.atan2(dy, dx) * 180f / PIF) { box(0f, 0f, 0f, l / 2f, hw, hz, 0.025f, 0) } }

    // ------------------------------------------------------------------ la voie
    val sleepers = List(3) { v -> kind("sleeper$v", cast = false, farAt = 11f, farQ = 0.4f) {
        val c = intArrayOf(0x6F5B49, 0x5E4C3D, 0x7A6754)[v]; ink(c, TexR.WOOD, 0.95f, 0.10f); shade = { _, y, _ -> if (y < -0.1f) 0.45f else 1f }
        dye = { x, _, z, k -> val w = Haze.fbm(x * 1.3f + v * 9f, 3f, z * 7f, 3); val e = step01(1.55f, 2.15f, abs(x) + 0.25f * w); Loom.mix(Loom.mul(k, 0.55f + 0.85f * w), 0x3A342B, 0.45f * e) }
        val hz = 0.175f - 0.020f * v; val hx = 2.10f + 0.07f * v
        // une planche usée : le dessus creusé, les arêtes mangées, les bouts fendus
        if (fine) sheet(26, 12, hx * 2f, 0.62f, flip = true) { u, w, o -> val x = (u * 2f - 1f) * hx; val a = w * 2f * PIF; val ca = cs(a); val sa = sn(a); val e = 0.32f; val nz = (if (ca < 0f) -1f else 1f) * Math.pow(abs(ca).toDouble(), e.toDouble()).toFloat(); val ny = (if (sa < 0f) -1f else 1f) * Math.pow(abs(sa).toDouble(), e.toDouble()).toFloat(); val n1 = Haze.fbm(x * 1.1f + v * 5f, ny * 1.5f, nz * 2f, 3) - 0.5f; val end = step01(hx * 0.90f, hx, abs(x)); o[0] = x + end * 0.10f * (Haze.noise(nz * 3f + v, ny * 2f, sn(x)) - 0.5f); o[1] = -0.075f + ny * 0.075f * (1f + 0.30f * n1) + 0.022f * n1; o[2] = nz * hz * (1f + 0.26f * n1 - 0.10f * end) }
        else box(0f, -0.075f, 0f, hx, 0.075f, hz, 0.028f, 0)
        if (fine) for (s in intArrayOf(-1, 1)) box(s * (hx - 0.04f), -0.078f, 0f, 0.022f, 0.064f, hz * 0.86f, 0.01f, 2)
        dye = null; shade = null
        if (fine) for (sd in intArrayOf(-1, 1)) { iron(0x4E3B2E); box(sd * RunRock.RAIL, 0.010f, 0f, 0.15f, 0.012f, 0.10f, 0.006f); for (q in intArrayOf(-1, 1)) box(sd * RunRock.RAIL + q * 0.115f, 0.03f, 0.03f * q, 0.022f, 0.022f, 0.022f, 0.012f) } } }

    // ------------------------------------------------------------------ lanternes
    /** Le corps d'une lampe-tempête : pied posé en y = 0, verre centré à 0,33, haute de 0,72. */
    private fun Loom.lamp() {
        iron(0x4A3F36); lathe(22, 0f, 0f, 0.150f, 0f, 0.165f, 0.012f, 0.165f, 0.030f, 0.150f, 0.045f, 0.150f, 0.085f, 0.158f, 0.095f, 0.150f, 0.118f, 0.085f, 0.140f, 0.085f, 0.165f, 0.100f, 0.172f, 0.100f, 0.186f, 0.070f, 0.190f)
        ink(0xFFFFFF, TexR.LAMP, 1f, 0.9f); lathe(20, 0.082f, 0.186f, 0.108f, 0.225f, 0.126f, 0.285f, 0.128f, 0.330f, 0.114f, 0.400f, 0.084f, 0.462f)
        iron(BRASS); lathe(20, 0.082f, 0.455f, 0.112f, 0.462f, 0.112f, 0.480f, 0.070f, 0.495f, 0.070f, 0.530f, 0.106f, 0.540f, 0.100f, 0.560f, 0.050f, 0.585f, 0.050f, 0.612f, 0.070f, 0.620f, 0.0f, 0.640f)
        if (fine) { iron(0x4A3F36); for (s in intArrayOf(-1, 1)) tube(Loom.curve(12, s * 0.13f, 0.10f, 0f, s * 0.185f, 0.14f, 0f, s * 0.200f, 0.33f, 0f, s * 0.175f, 0.52f, 0f, s * 0.085f, 0.555f, 0f), 7) { 0.0135f }
            for (k in 0..1) { val y = 0.265f + 0.11f * k; val r = if (k == 0) 0.131f else 0.130f; tube(Loom.curve(16, *ring(r, y, 9)), 5) { 0.006f } }
            for (k in 0..3) { val a = k * PIF / 2f + 0.78f; tube(Loom.curve(6, sn(a) * 0.09f, 0.19f, cs(a) * 0.09f, sn(a) * 0.134f, 0.31f, cs(a) * 0.134f, sn(a) * 0.09f, 0.46f, cs(a) * 0.09f), 4) { 0.006f } } }
        iron(0x3E3630); tube(Loom.curve(14, -0.19f, 0.34f, 0f, -0.205f, 0.56f, 0.01f, -0.12f, 0.70f, 0.015f, 0f, 0.745f, 0.015f, 0.12f, 0.70f, 0.015f, 0.205f, 0.56f, 0.01f, 0.19f, 0.34f, 0f), 6) { 0.009f }
    }
    private fun ring(r: Float, y: Float, n: Int): FloatArray { val o = FloatArray((n + 1) * 3); for (i in 0..n) { val a = i / n.toFloat() * 2f * PIF; o[i * 3] = sn(a) * r; o[i * 3 + 1] = y; o[i * 3 + 2] = cs(a) * r }; return o }
    val lantern = kind("lantern", farAt = 16f, farQ = 0.45f) { lamp() }
    /** Un billot cerclé au bout des traverses, où se pose une lanterne (dessus à 0,34). */
    val stump = kind("stump", farAt = 16f) { wood(0x5A4736); box(0f, -0.02f, 0f, 0.25f, 0.36f, 0.25f, 0.03f, 1); wood(GREY); box(0f, 0.355f, 0f, 0.29f, 0.03f, 0.29f, 0.015f); iron(); box(0f, 0.02f, 0f, 0.258f, 0.025f, 0.258f, 0.008f); wood(0x5E4630); box(-0.2f, -0.22f, 0f, 0.42f, 0.07f, 0.12f, 0.02f, 0) }
    /** Un poteau à potence : la lanterne pend en (-0,62 ; 1,62). */
    val gallows = kind("gallows", farAt = 18f) { wood(0x6A4C33); box(0f, 1.05f, 0f, 0.085f, 1.55f, 0.085f, 0.02f, 1); beam(0.12f, 2.38f, -0.78f, 2.44f, 0f, 0.06f, 0.06f); beam(-0.02f, 1.92f, -0.48f, 2.40f, 0f, 0.045f, 0.045f); iron(); box(0f, 2.41f, 0f, 0.10f, 0.03f, 0.10f, 0.01f); tube(floatArrayOf(-0.62f, 2.40f, 0f, -0.62f, 2.33f, 0f), 5) { 0.012f } }

    // ------------------------------------------------------------------ charpentes
    /** Une palée du viaduc, du dessous des longerons au fond de l'eau. */
    val trestle = kind("trestle", farAt = 26f, farQ = 0.4f) { flexOff(); shade = { _, y, _ -> lerp(0.55f, 1f, step01(-0.4f, -1.6f, y)) }
        for (s in intArrayOf(-1, 1)) { wood(0x5D4431, 1.6f); beam(s * 1.55f, -0.42f, s * 2.35f, -6.4f, 0f, 0.17f, 0.17f); wood(0x684C36, 1.6f); beam(s * 0.62f, -0.42f, s * 0.78f, -6.4f, 0f, 0.14f, 0.14f) }
        wood(0x6F533B, 1.6f); box(0f, -0.60f, 0f, 2.25f, 0.16f, 0.20f, 0.03f, 0); beam(-2.0f, -1.95f, 2.0f, -1.95f, 0.19f, 0.10f, 0.05f); beam(-1.75f, -0.9f, 1.95f, -1.95f, -0.20f, 0.085f, 0.045f); beam(1.75f, -0.9f, -1.95f, -1.95f, 0.21f, 0.085f, 0.045f); shade = null }
    /** Un cadre de galerie : deux montants, un chapeau, deux jambes de force. La lanterne pend au milieu, à 3,35. */
    val frame = kind("frame", farAt = 22f, farQ = 0.4f) {
        for (s in intArrayOf(-1, 1)) { wood(0x6B4E37, 1.5f); beam(s * 2.72f, -0.4f, s * 2.52f, 3.86f, 0f, 0.17f, 0.18f); wood(0x7A5B40, 1.5f); beam(s * 2.50f, 2.75f, s * 1.62f, 3.82f, 0f, 0.09f, 0.10f); iron(); box(s * 2.55f, 3.52f, 0f, 0.20f, 0.05f, 0.205f, 0.01f); wood(0x4F3B2C); box(s * 2.74f, -0.3f, 0f, 0.30f, 0.12f, 0.30f, 0.04f) }
        wood(0x76563C, 1.5f); box(0f, 4.02f, 0f, 3.05f, 0.19f, 0.20f, 0.045f, 0); iron(); for (s in intArrayOf(-1, 1)) tube(floatArrayOf(s * 1.72f, 3.84f, 0f, s * 1.72f, 3.42f, 0f), 5) { 0.014f } }
    /** Planches de calage entre les cadres, sur les flancs et le ciel de la galerie. */
    val lagging = kind("lagging", farAt = 16f, farQ = 0.4f) { for (s in intArrayOf(-1, 1)) for (k in 0..3) { wood(Loom.mix(0x5B4431, 0x7D6147, rnd(k + 7 * s, 3)), 1.6f); at(s * (2.95f - 0.045f * k), 0.75f + 0.86f * k + 0.1f * rnd(k, s + 5), 0f, az = s * 2.7f, ax = (rnd(k, s + 9) - 0.5f) * 5f) { box(0f, 0f, 0f, 0.045f, 0.14f + 0.05f * rnd(k, 2), 1.55f, 0.015f, 2) } }
        for (k in 0..4) { wood(Loom.mix(0x5B4431, 0x7D6147, rnd(k, 21)), 1.6f); box(-2.0f + 1.0f * k + 0.2f * rnd(k, 23), 4.26f, 0f, 0.16f + 0.05f * rnd(k, 2), 0.04f, 1.6f, 0.015f, 2) } }

    // ------------------------------------------------------------------ cristaux, blocs, plantes
    private fun Loom.gem(x: Float, z: Float, r: Float, h: Float, tilt: Float, dir: Float, c: Int, sd: Int) = at(x, -0.15f, z, ay = dir, ax = tilt) {
        val n = 6; ink(c, TexR.GEM, 1.2f, 0.8f); val rr = FloatArray(n) { r * (0.80f + 0.36f * rnd(it, sd)) }; val top = FloatArray(n) { h * (0.74f + 0.10f * rnd(it, sd + 3)) }; val tx = r * 0.5f * (rnd(1, sd) - 0.5f); val tz = r * 0.5f * (rnd(2, sd) - 0.5f)
        for (k in 0 until n) { val a = (k / 6f + 0.02f * rnd(k, sd + 5)) * 2f * PIF; val b = ((k + 1) / 6f + 0.02f * rnd((k + 1) % n, sd + 5)) * 2f * PIF; val j = (k + 1) % n; val m = (a + b) / 2f; val x0 = sn(a) * rr[k]; val z0 = cs(a) * rr[k]; val x1 = sn(b) * rr[j]; val z1 = cs(b) * rr[j]; val nx = sn(m); val nz = cs(m); val f = rnd(k, sd + 11)
            val i = v(x0 * 0.86f, 0f, z0 * 0.86f, nx, 0f, nz, a * r, 0f, 1f); v(x1 * 0.86f, 0f, z1 * 0.86f, nx, 0f, nz, b * r, 0f, 1f); v(x1, top[j], z1, nx, 0.05f, nz, b * r, top[j], 0.38f + 0.2f * f); v(x0, top[k], z0, nx, 0.05f, nz, a * r, top[k], 0.38f + 0.2f * f); quad(i, i + 1, i + 2, i + 3)
            val t = v(x0, top[k], z0, nx * 0.8f, 0.6f, nz * 0.8f, a * r, 0f, 0.5f); v(x1, top[j], z1, nx * 0.8f, 0.6f, nz * 0.8f, b * r, 0f, 0.5f); v(tx, h, tz, nx * 0.8f, 0.6f, nz * 0.8f, m * r, r, 0.72f); tri(t, t + 1, t + 2) } }
    /** Trois gerbes ; la teinte de l'exemplaire n'y touche pas. */
    val gems = List(3) { v -> kind("gems$v", farAt = 60f) { val n = intArrayOf(9, 7, 11)[v]; for (k in 0 until n) { val a = k * 2.4f + v; val d = if (k == 0) 0f else 0.16f + 0.30f * rnd(k, v + 31); val big = if (k == 0) 1f else 0.38f + 0.46f * rnd(k, v + 33); gem(sn(a) * d, cs(a) * d, 0.150f * (0.6f + 0.55f * big), 1.5f * big, if (k == 0) 5f else 14f + 34f * d, a * 180f / PIF, Loom.mix(0x3FC9B8, 0x7BE8DA, rnd(k, v + 35)), k * 13 + v) } } }
    /** Un bloc cabossé, aux arêtes cassées. */
    private fun Loom.lump(rx: Float, ry: Float, rz: Float, sd: Int, rough: Float = 0.5f, c: Int = 0x6E645C) { ink(c, TexR.CRAG, 2.4f, 0.12f); sheet(22, 14, 2f * PIF * rx, 3f * ry, flip = true) { u, w, o -> val a = (if (u >= 1f) 0f else u) * 2f * PIF; val b = w * PIF; val x = sn(b) * cs(a); val y = -cs(b); val z = sn(b) * sn(a); val n = Haze.ridge(x * 1.1f + sd * 7.7f, y * 1.1f, z * 1.1f + sd, 3) - 0.45f; val q = (Haze.fbm(x * 1.7f + sd * 3.1f, y * 1.7f + 5f, z * 1.7f, 2) - 0.5f); val k = 1f + rough * (n * 0.8f + q * 1.1f); o[0] = x * rx * k; o[1] = y * ry * k; o[2] = z * rz * k } }
    val boulders = List(3) { v -> kind("boulder$v", farAt = 12f, farQ = 0.6f) { shade = { _, y, _ -> step01(-0.8f, 0.4f, y) * 0.6f + 0.4f }; lump(0.9f, 0.62f, 0.75f, v + 1, 0.62f); shade = null } }
    /** Une dent de pierre d'un mètre, pointe en haut ; à l'envers, elle pend de la voûte. */
    val fang = kind("fang", farAt = 24f, farQ = 0.6f) { ink(0x6B625C, TexR.CRAG, 2.2f, 0.18f); sheet(18, 14, 2.2f, 1f, flip = true) { u, w, o -> val a = (if (u >= 1f) 0f else u) * 2f * PIF; val r = 0.30f * (1f - w) * (1f - w) + 0.085f * (1f - w); val k = 1f + 0.5f * (Haze.ridge(sn(a) * 1.3f, w * 1.6f, cs(a) * 1.3f, 2) - 0.4f); o[0] = sn(a) * r * k + 0.04f * sn(w * 5f); o[1] = w; o[2] = cs(a) * r * k } }
    /** Une touffe d'herbe rase et de fougère. */
    val tuft = kind("tuft", cast = false, farAt = 9f, farQ = 0.5f, thin = true) { flex = { _, y, _ -> (y * 1.6f).coerceIn(0f, 1f) }; for (k in 0 until (if (fine) 26 else 12)) { val a = rnd(k, 51) * 6.283f; val d = 0.26f * sqrt(rnd(k, 52)); val h = 0.22f + 0.30f * rnd(k, 53); val out = 0.10f + 0.26f * rnd(k, 54); ink(Loom.mix(0x2F3D18, 0x6F7F34, rnd(k, 55)), TexR.MOSS, 0.6f, 0.05f)
        val x = sn(a) * d; val z = cs(a) * d; val w = 0.016f + 0.012f * rnd(k, 56); var p = -1; for (i in 0..3) { val t = i / 3f; val cx = x + sn(a) * out * t * t; val cz = z + cs(a) * out * t * t; val cy = h * (t - 0.25f * t * t) - 0.02f; val ww = w * (1f - t * 0.92f); val b = v(cx + cs(a) * ww, cy, cz - sn(a) * ww, sn(a) * -0.3f, 0.95f, cs(a) * -0.3f, 0f, t * h, 0.35f + 0.65f * t); v(cx - cs(a) * ww, cy, cz + sn(a) * ww, sn(a) * -0.3f, 0.95f, cs(a) * -0.3f, 0.05f, t * h, 0.35f + 0.65f * t); if (p >= 0) quad(p, p + 1, b + 1, b); p = b } }; flex = null }
    /** Une racine qui descend le long de la paroi, haute de trois mètres. */
    val root = kind("root", farAt = 14f, farQ = 0.5f) { for (k in 0..3) { ink(Loom.mix(0x4A3828, 0x6B5239, rnd(k, 61)), TexR.WOOD, 0.8f, 0.08f); val x = (rnd(k, 62) - 0.5f) * 0.9f; tube(Loom.curve(14, x * 0.4f, 3.4f, -0.3f, x * 0.7f + 0.1f, 2.4f, 0.10f, x, 1.5f + 0.2f * k, 0.02f, x * 1.5f - 0.1f, 0.7f, 0.16f, x * 2.2f, -0.2f, 0.30f), 8) { t -> 0.085f - 0.045f * t - 0.012f * k } } }

    // ------------------------------------------------------------------ ce qui barre la route
    /** La barrière basse : on passe dessous. Une lampe y pend, à (0 ; 0,95). */
    val barrier = kind("barrier", farAt = 40f) {
        for (s in intArrayOf(-1, 1)) { wood(0x7A583B, 1.2f); box(s * 2.18f, 0.55f, 0f, 0.125f, 0.92f, 0.125f, 0.03f, 1); iron(); box(s * 2.18f, 1.18f, 0f, 0.14f, 0.045f, 0.14f, 0.01f); wood(0x5E4531); beam(s * 2.62f, -0.12f, s * 2.24f, 0.72f, 0f, 0.06f, 0.06f) }
        ink(0xA98A62, TexR.WOOD, 1.0f, 0.10f); dye = { x, y, z, c -> Loom.mul(c, 0.70f + 0.55f * Haze.fbm(x * 1.6f, y * 5f, z * 5f, 3)) }; tube(Loom.curve(16, -2.62f, 1.15f, 0.01f, -1.2f, 1.19f, -0.01f, 0.3f, 1.16f, 0.02f, 1.4f, 1.20f, 0f, 2.60f, 1.17f, 0.01f), 9) { t -> 0.128f * (1f + 0.10f * sn(t * 23f)) }; dye = null
        iron(); for (s in intArrayOf(-1, 1)) box(s * 2.18f, 1.16f, 0.13f, 0.06f, 0.06f, 0.02f, 0.01f) }
    /** Deux rondins et des planches cassées en travers : on saute. */
    val logs = kind("logs", farAt = 40f) {
        fun log(y: Float, z: Float, r: Float, l: Float, sd: Int, yaw: Float) = at(0f, y, z, ay = yaw) { ink(0x7D5B3D, TexR.WOOD, 0.9f, 0.10f); dye = { x, y1, _, c -> Loom.mix(c, 0x4C5524, step01(0.52f, 0.72f, Haze.fbm(x * 1.4f + sd, y1 * 2f + 3f, 2f, 2) + y1 * 0.4f) * 0.8f) }; tube(Loom.curve(10, -l, 0f, 0.02f, -l * 0.3f, 0.02f, -0.03f, l * 0.4f, -0.01f, 0.03f, l, 0.01f, 0f), 14) { t -> r * (1f + 0.07f * sn(t * 9f + sd)) }; dye = null; for (s in intArrayOf(-1, 1)) { ink(0xC9A06C, TexR.WOOD, 0.5f, 0.10f); at(s * (l + 0.03f), 0f, 0f, az = -s * 90f) { lathe(14, r * 0.93f, 0f, 0f, 0.012f) } } }
        log(0.20f, 0.18f, 0.215f, 2.15f, 1, 1.5f); log(0.19f, -0.24f, 0.19f, 1.98f, 4, -2f); log(0.50f, -0.02f, 0.18f, 2.02f, 7, 2.5f)
        iron(0x6B5A4B); for (s in intArrayOf(-1, 1)) tube(Loom.curve(18, *FloatArray(30) { i -> val a = i / 3 / 9f * 2f * PIF; when (i % 3) { 0 -> s * 1.25f; 1 -> 0.33f + 0.375f * cs(a); else -> -0.02f + 0.44f * sn(a) } }), 5) { 0.022f } }
    /** Un wagonnet plein de cailloux : on le contourne. */
    val cart = kind("cart", farAt = 40f) {
        iron(0x55483E); val f = floatArrayOf(0.50f, 0.42f, 0.66f, 1.12f); // bas, y bas, haut, y haut
        for (s in intArrayOf(-1, 1)) { sheet(1, 1, 1.5f, 0.7f, flip = s < 0) { u, w, o -> val r = lerp(f[0], f[2], w); o[0] = s * r; o[1] = lerp(f[1], f[3], w); o[2] = lerp(0.86f, 1.02f, w) * (1f - 2f * u) * s }; sheet(1, 1, 1.2f, 0.7f, flip = s < 0) { u, w, o -> val r = lerp(f[0], f[2], w); o[0] = r * (2f * u - 1f) * s; o[1] = lerp(f[1], f[3], w); o[2] = s * lerp(0.86f, 1.02f, w) }
            iron(0x74604C); box(s * 0.665f, 1.13f, 0f, 0.035f, 0.04f, 1.06f, 0.015f); box(0f, 1.13f, s * 1.03f, 0.69f, 0.04f, 0.035f, 0.015f); for (k in intArrayOf(-1, 0, 1)) at(s * 0.59f, 0.77f, k * 0.62f, az = -s * 12.8f) { box(0f, 0f, 0f, 0.02f, 0.36f, 0.045f, 0.01f) }; for (k in intArrayOf(-1, 1)) at(k * 0.34f, 0.77f, s * 0.95f, ax = s * 12.8f) { box(0f, 0f, 0f, 0.045f, 0.36f, 0.02f, 0.01f) }; iron(0x55483E) }
        iron(0x3A3330); box(0f, 0.40f, 0f, 0.42f, 0.05f, 0.80f, 0.02f); for (s in intArrayOf(-1, 1)) for (k in intArrayOf(-1, 1)) at(s * RunRock.RAIL * 0.86f, 0.24f, k * 0.52f, az = 90f) { lathe(18, 0f, -0.05f, 0.21f, -0.05f, 0.21f, -0.05f, 0.21f, 0.03f, 0.17f, 0.045f, 0.17f, 0.045f, 0.06f, 0.03f, 0.05f, 0.07f, 0f, 0.07f) }
        for (k in 0 until 11) at((rnd(k, 71) - 0.5f) * 0.86f, 1.10f + 0.16f * rnd(k, 72), (rnd(k, 73) - 0.5f) * 1.45f, ay = 90f * rnd(k, 74)) { lump(0.26f, 0.20f, 0.23f, k + 20, 0.6f, 0x5C534C) }
        at(0f, 1.02f, 0f) { for (k in 0..2) gem((rnd(k, 81) - 0.5f) * 0.6f, (rnd(k, 82) - 0.5f) * 0.9f, 0.06f, 0.56f - 0.08f * k, 10f, 130f * k, 0x57D8C8, k + 90) } }
    /** Le bord d'un trou : bouts de rails tordus et planches cassées, vers -z (devant). */
    val broken = kind("broken", farAt = 30f) { for (s in intArrayOf(-1, 1)) { iron(0x7A6353); tube(Loom.curve(8, s * 0.80f, 0.09f, 0.25f, s * 0.80f, 0.09f, -0.05f, s * 0.84f, 0.02f, -0.38f, s * 0.95f, -0.26f, -0.66f), 7) { t -> 0.062f - 0.012f * t } }; for (k in 0..5) { val x = -1.9f + 0.76f * k + 0.2f * rnd(k, 91); wood(Loom.mix(0x6C4C33, 0x9A7750, rnd(k, 92))); at(x, -0.10f - 0.05f * rnd(k, 93), -0.05f - 0.16f * rnd(k, 94), ax = -14f - 40f * rnd(k, 95), ay = 24f * (rnd(k, 96) - 0.5f)) { box(0f, 0f, -0.1f, 0.10f + 0.05f * rnd(k, 97), 0.04f, 0.30f + 0.14f * rnd(k, 98), 0.015f, 2) } } }
    /** Le panneau d'un virage : une flèche de bois peinte, la première vers la gauche, l'autre vers la droite. */
    val arrows = List(2) { v -> kind("arrow$v", farAt = 40f) { val d = if (v == 0) -1f else 1f; wood(0x5E4531, 1.2f); for (s in intArrayOf(-1, 1)) box(s * 1.35f, 1.0f, -0.12f, 0.10f, 1.5f, 0.10f, 0.02f, 1); wood(0x7A5A3D, 1.3f); for (k in 0..3) box(0f, 1.10f + 0.36f * k, 0f, 2.05f - 0.03f * k, 0.165f, 0.045f, 0.015f, 0)
        ink(0xE8B04A, TexR.WOOD, 1.1f, 0.14f, 0.10f); for (q in 0..2) for (h in intArrayOf(-1, 1)) at(d * (-0.98f + 0.98f * q), 1.64f + 0.27f * h, 0.06f, az = -d * h * 42f) { box(0f, 0f, 0f, 0.44f, 0.125f, 0.018f, 0.01f, 0) } } }

    // ------------------------------------------------------------------ pépites, cabanes
    val nugget = kind("nugget", farAt = 9f, farQ = 0.6f) { ink(0xD9A038, TexR.GOLD, 0.8f, 0.8f); sheet(16, 10, 1f, 0.6f, flip = true) { u, w, o -> val a = (if (u >= 1f) 0f else u) * 2f * PIF; val b = w * PIF; val x = sn(b) * cs(a); val y = -cs(b); val z = sn(b) * sn(a); val k = 1f + 0.55f * (Haze.ridge(x * 1.4f + 3f, y * 1.4f, z * 1.4f, 2) - 0.42f) + 0.35f * (Haze.fbm(x * 2.2f, y * 2.2f + 8f, z * 2.2f, 2) - 0.5f); o[0] = x * 0.215f * k; o[1] = y * 0.165f * k; o[2] = z * 0.17f * k } }
    // ------------------------------------------------------------------ les pouvoirs, et ce qui vole en éclats
    val gifts = listOf(
        kind("magnet", farAt = 60f) { ink(0xB23A2C, TexR.METAL, 0.6f, 0.30f); tube(Loom.curve(26, -0.24f, 0.44f, 0f, -0.25f, 0.24f, 0f, -0.19f, 0.07f, 0f, 0f, 0f, 0f, 0.19f, 0.07f, 0f, 0.25f, 0.24f, 0f, 0.24f, 0.44f, 0f), 12) { 0.098f }; ink(0xC4C0B6, TexR.METAL, 0.5f, 0.55f); for (s in intArrayOf(-1, 1)) tube(floatArrayOf(s * 0.24f, 0.43f, 0f, s * 0.236f, 0.60f, 0f), 12) { 0.102f }; for (s in intArrayOf(-1, 1)) at(s * 0.236f, 0.60f, 0f) { lathe(12, 0.102f, 0f, 0.09f, 0.012f, 0f, 0.014f) } },
        kind("helmet", farAt = 60f) { iron(0xC08A26); lathe(26, 0.36f, 0.00f, 0.375f, 0.012f, 0.36f, 0.030f, 0.285f, 0.045f, 0.280f, 0.10f, 0.262f, 0.19f, 0.215f, 0.275f, 0.13f, 0.33f, 0f, 0.35f); tube(Loom.curve(12, 0f, 0.05f, 0.292f, 0f, 0.20f, 0.268f, 0f, 0.33f, 0.14f, 0f, 0.36f, 0f, 0f, 0.33f, -0.14f, 0f, 0.20f, -0.268f, 0f, 0.05f, -0.292f), 7) { 0.022f }
            iron(0x4A3F36); at(0f, 0.165f, 0.25f, ax = 90f) { lathe(18, 0f, 0f, 0.092f, 0f, 0.105f, 0.03f, 0.105f, 0.09f, 0.088f, 0.10f) }; ink(0xFFFFFF, TexR.LAMP, 1f, 0.9f); at(0f, 0.165f, 0.335f, ax = 90f) { lathe(16, 0.088f, 0f, 0.07f, 0.022f, 0f, 0.034f) } },
        kind("gold", farAt = 60f) { ink(0xE0A63A, TexR.GOLD, 0.7f, 0.8f); for (k in 0..2) at(if (k == 2) 0f else (k * 2 - 1) * 0.145f, if (k == 2) 0.245f else 0.08f, 0f, ay = if (k == 2) 14f else (k * 2 - 1) * 4f) { box(0f, 0f, 0f, 0.125f, 0.075f, 0.27f, 0.028f, 2) } },
        kind("acorn", farAt = 60f) { ink(0x9C6B34, TexR.WOOD, 0.7f, 0.35f); lathe(26, 0f, -0.02f, 0.035f, 0.02f, 0.13f, 0.075f, 0.205f, 0.18f, 0.232f, 0.30f, 0.222f, 0.40f); ink(0x5C4329, TexR.MOSS, 0.35f, 0.08f); lathe(26, 0.215f, 0.375f, 0.272f, 0.385f, 0.285f, 0.43f, 0.255f, 0.51f, 0.17f, 0.58f, 0f, 0.61f); tube(Loom.curve(8, 0f, 0.59f, 0f, 0.015f, 0.67f, 0f, 0.06f, 0.74f, 0.01f), 8) { t -> 0.036f - 0.008f * t } })
    /** Un éclat de planche. */
    val splinter = kind("splinter", farAt = 30f) { ink(0x9A7750, TexR.WOOD, 0.8f, 0.10f); at(0f, 0f, 0f, az = 4f) { box(0f, 0f, 0f, 0.42f, 0.035f, 0.085f, 0.012f, 0) } }

    /** Une cabane de mineurs sur sa plate-forme, face à +z, fenêtres allumées. */
    val huts = List(2) { v -> kind("hut$v", farAt = 200f) { val w = if (v == 0) 1.5f else 1.1f; val h = if (v == 0) 1.9f else 2.7f
        wood(0x5A4331, 2f); box(0f, -0.15f, 0.2f, w + 0.6f, 0.12f, 1.7f, 0.03f, 0); for (s in intArrayOf(-1, 1)) for (z in intArrayOf(0, 1)) beam(s * (w + 0.35f), -0.2f, s * (w - 0.1f), -3.2f, 1.6f - z * 2f, 0.11f, 0.11f); val rows = (h / 0.3f).toInt()
        for (r in 0 until rows) { wood(Loom.mix(0x5E4936, 0x7E664C, rnd(r, v + 101)), 2f); val y = 0.13f + 0.3f * r; box(0f, y, 1.0f, w, 0.145f, 0.05f, 0.015f, 0); for (s in intArrayOf(-1, 1)) box(s * w, y, 0f, 0.05f, 0.145f, 1.0f, 0.015f, 2) }
        ink(0xFFFFFF, TexR.LAMP, 1f, 0.9f); box(-w * 0.45f, h * 0.55f, 1.04f, 0.26f, 0.32f, 0.03f, 0.01f); if (v == 1) box(w * 0.35f, h * 0.78f, 1.04f, 0.22f, 0.26f, 0.03f, 0.01f); wood(0x3E2F24); for (q in intArrayOf(-1, 0, 1)) box(-w * 0.45f + q * 0.28f, h * 0.55f, 1.08f, 0.03f, 0.36f, 0.03f, 0.01f, 1); box(-w * 0.45f, h * 0.55f, 1.08f, 0.30f, 0.025f, 0.03f, 0.01f, 0); box(-w * 0.45f, h * 0.55f - 0.36f, 1.10f, 0.36f, 0.035f, 0.07f, 0.01f, 0)
        wood(0x4B3728); box(w * 0.45f, 0.72f, 1.05f, 0.34f, 0.70f, 0.04f, 0.015f, 1); for (s in intArrayOf(-1, 1)) at(0f, h + 0.28f, 0f, az = -s * 33f) { for (k in 0..4) { wood(Loom.mix(0x4A3A2E, 0x6A5644, rnd(k, s + v + 111)), 2f); box(s * (0.2f + 0.36f * k * (w / 1.5f)), 0.02f * (k % 2), 0f, 0.20f, 0.035f, 1.28f, 0.01f, 2) } } } }

    fun warm() = ALL.all { it.near != null }
    @Volatile private var begun = false
    /** Taille tout, à plusieurs ; ce qui est déjà fait ne l'est pas deux fois. */
    @Synchronized fun build() { if (begun) return; begun = true; val next = java.util.concurrent.atomic.AtomicInteger()
        val th = List(max(2, minOf(4, Runtime.getRuntime().availableProcessors() - 2))) { k -> Thread({ while (true) { val i = next.getAndIncrement(); if (i >= ALL.size) break; ALL[i].build() } }, "run-props-$k").apply { priority = Thread.NORM_PRIORITY - 1; start() } }; th.forEach { it.join() } }
    private fun Loom.flexOff() { flex = null }
}
