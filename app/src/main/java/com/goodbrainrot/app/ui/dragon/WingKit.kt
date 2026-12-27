package com.goodbrainrot.app.ui.dragon

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Les ouvrages du royaume : ponts, tours, pavillons, portes, arbres géants, îles… Un mètre vaut un. Chaque forme est montée une
// seule fois et gardée.
// ===========================================================================
internal object WingKit {
    private val done = HashMap<String, Mesh>()
    @Synchronized fun get(k: String, f: Shaper.() -> Unit): Mesh = done.getOrPut(k) { Shaper().apply(f).build() }
    const val STONE = 0xE6DECC; const val STONE2 = 0xC9BEA8; const val COPPER = 0x4E8C7C; const val GOLDC = 0xC4924A; const val WARM = 0xFFC873

    // ------------------------------------------------------------------ outils
    /** Une poutre qui suit une courbe dans le plan (x, y), large de 2 [hz], épaisse de th. */
    fun Shaper.beam(n: Int, x: (Float) -> Float, y: (Float) -> Float, th: (Float) -> Float, hz: Float, z: Float = 0f, under: Int = 150) {
        for (i in 0 until n) { val a = i / n.toFloat(); val b = (i + 1f) / n; val xa = x(a); val xb = x(b); val ya = y(a); val yb = y(b); val la = ya - th(a); val lb = yb - th(b)
            face(xa, ya, z + hz, xb, yb, z + hz, xb, yb, z - hz, xa, ya, z - hz); face(xa, la, z + hz, xb, lb, z + hz, xb, yb, z + hz, xa, ya, z + hz, under, under, ao, ao)
            face(xb, lb, z - hz, xa, la, z - hz, xa, ya, z - hz, xb, yb, z - hz, under, under, ao, ao); face(xa, la, z - hz, xb, lb, z - hz, xb, lb, z + hz, xa, la, z + hz, under, under, under, under) }
    }
    /** Ouverture en ogive lumineuse, plaquée devant un mur tourné vers +z. */
    fun Shaper.window(x: Float, y: Float, z: Float, w: Float, h: Float) { val m = mat; val c = col; val al = alpha; paint(WARM, Mat.GLOWS); alpha = 150; val a = p(x - w, y, z, 0f, 0f, 1f); val b = p(x + w, y, z, 0f, 0f, 1f); val d = p(x + w, y + h * 0.62f, z, 0f, 0f, 1f); val e = p(x, y + h, z, 0f, 0f, 1f); val f = p(x - w, y + h * 0.62f, z, 0f, 0f, 1f); tri(a, b, d); tri(a, d, f); tri(f, d, e); mat = m; col = c; alpha = al }
    /** Flèche dorée au sommet d'un toit. */
    fun Shaper.spire(y: Float, h: Float, r: Float) { val c = col; val m = mat; paint(GOLDC, Mat.GOLD); lathe(8, floatArrayOf(r, y, r * 0.5f, y + h * 0.10f, r * 1.25f, y + h * 0.20f, r * 0.35f, y + h * 0.30f, 0.02f, y + h)); col = c; mat = m }
    /** Toit en feuille : creux en bas, pointu en haut. */
    fun Shaper.leafRoof(y: Float, r: Float, h: Float, color: Int = COPPER, sides: Int = 16) { val c = col; val m = mat; val g = grain; paint(color, Mat.ROOF, 80); lathe(sides, floatArrayOf(r * 1.10f, y - h * 0.05f, r * 0.90f, y + h * 0.08f, r * 0.74f, y + h * 0.20f, r * 0.60f, y + h * 0.34f, r * 0.42f, y + h * 0.52f, r * 0.24f, y + h * 0.72f, r * 0.09f, y + h * 0.90f, r * 0.04f, y + h)); paint(0x6E6252, Mat.STONE); lathe(sides, floatArrayOf(r * 0.7f, y - h * 0.04f, r * 1.10f, y - h * 0.05f), foot = 90); spire(y + h * 0.96f, h * 0.55f, r * 0.07f); col = c; mat = m; grain = g }
    /** Colonne fine, évasée en haut comme un arbre. */
    fun Shaper.stem(x: Float, z: Float, y0: Float, y1: Float, r: Float) = at(x, y0, z) { val h = y1 - y0; lathe(8, floatArrayOf(r * 1.7f, 0f, r * 1.5f, h * 0.03f, r, h * 0.08f, r * 0.80f, h * 0.5f, r * 0.95f, h * 0.80f, r * 1.7f, h * 0.93f, r * 2.6f, h), foot = 160) }

    // ------------------------------------------------------------------ vallée des ponts
    /** Pont très fin, de [span] mètres ; tablier à y = 0 au milieu ; [drop] : profondeur de l'arc. */
    fun bridge(span: Float, drop: Float, wide: Float = 2.6f): Mesh = Shaper().apply {
        val h = span / 2f; paint(STONE, Mat.STONE, 30); val n = (span / 3.2f).toInt().coerceAtLeast(12); val rise = span * 0.030f
        val x = { u: Float -> mix(-h, h, u) }; val deck = { u: Float -> val s = 2f * u - 1f; rise * (1f - s * s) - rise }; val low = { u: Float -> val s = abs(2f * u - 1f); deck(u) - 1.5f - (drop - 1.5f) * s.pow(2.3f) }
        beam(n, x, deck, { 0.75f }, wide); beam(n, x, { deck(it) + 0.12f }, { 0.35f }, 0.32f, wide + 0.1f); beam(n, x, { deck(it) + 0.12f }, { 0.35f }, 0.32f, -wide - 0.1f)
        for (s in intArrayOf(-1, 1)) beam(n, x, low, { u -> 1.0f + 1.5f * abs(2f * u - 1f) }, 0.42f, s * (wide - 0.55f)); beam(n, x, { low(it) - 0.2f }, { 0.35f }, wide - 0.5f)
        // fines colonnes entre l'arc et le tablier
        val k = (span / 5.2f).toInt(); for (i in 1 until k) { val u = i / k.toFloat(); val y1 = deck(u) - 0.7f; val y0 = low(u) - 0.2f; if (y1 - y0 > 1.4f) for (s in intArrayOf(-1, 1)) stem(x(u), s * (wide - 0.55f), y0, y1, 0.23f) }
        // garde-corps
        val q = (span / 2.4f).toInt(); paint(0xF2ECDD, Mat.STONE, 40); for (s in intArrayOf(-1, 1)) { val z = s * (wide + 0.1f); beam(n, x, { deck(it) + 1.35f }, { 0.16f }, 0.16f, z); for (i in 0..q) { val u = i / q.toFloat(); val y = deck(u); at(x(u), y, z) { lathe(5, floatArrayOf(0.13f, 0.1f, 0.07f, 0.7f, 0.15f, 1.25f), foot = 170) } } }
        // lanternes
        val m = (span / 30f).toInt().coerceAtLeast(2); for (i in 0..m) { val u = 0.04f + 0.92f * i / m; for (s in intArrayOf(-1, 1)) at(x(u), deck(u), s * (wide + 0.1f)) { paint(0xF2ECDD, Mat.STONE); lathe(6, floatArrayOf(0.22f, 0f, 0.13f, 0.5f, 0.10f, 2.5f, 0.30f, 2.75f), foot = 170); paint(WARM, Mat.GLOWS); alpha = 220; lathe(6, floatArrayOf(0.20f, 2.75f, 0.30f, 3.05f, 0.18f, 3.45f)); alpha = 0; paint(GOLDC, Mat.GOLD); lathe(6, floatArrayOf(0.36f, 3.42f, 0.20f, 3.62f, 0.02f, 4.05f)) } }
        // portes aux deux bouts
        for (s in intArrayOf(-1, 1)) for (z in intArrayOf(-1, 1)) at(s * (h - 1.5f), deck(0f) - 6f, z * (wide + 1.5f)) { paint(STONE, Mat.STONE, 30); lathe(10, floatArrayOf(1.6f, 0f, 1.35f, 6f, 1.15f, 13f, 1.6f, 14.2f, 1.6f, 14.8f), foot = 150); leafRoof(14.8f, 1.7f, 6f, sides = 10); window(0f, 9.6f, 1.32f, 0.28f, 1.6f) }
    }.build()

    /** Tour blanche élancée : [h] mètres. */
    fun tower(): Mesh = get("tower") {
        paint(STONE, Mat.STONE, 26); lathe(16, floatArrayOf(5.2f, -14f, 4.4f, 0f, 3.7f, 3f, 3.2f, 12f, 3.0f, 24f, 3.3f, 28f, 4.6f, 31f), foot = 140); paint(0xF2ECDD, Mat.STONE, 32); lathe(16, floatArrayOf(4.9f, 31f, 4.9f, 32.2f, 4.3f, 32.2f), sharp = true); paint(STONE, Mat.STONE, 26); lathe(16, floatArrayOf(2.9f, 32f, 2.7f, 38f, 3.5f, 39.6f)); leafRoof(39.4f, 3.7f, 12f)
        for (j in 0 until 16) { val a = j * TAU_F / 16f; at(cos(a) * 4.55f, 32.2f, sin(a) * 4.55f) { box(-0.16f, 0f, -0.16f, 0.16f, 1.1f, 0.16f) } }
        for (j in 0 until 6) for (k in 0 until 3) { val a = j * TAU_F / 6f + k * 0.5f; at(sin(a) * 0f, 0f, 0f, a) { window(0f, 7f + k * 7.5f, floatArrayOf(3.52f, 3.18f, 3.06f)[k], 0.36f, 2.3f) } }
        for (j in 0 until 6) at(0f, 0f, 0f, j * TAU_F / 6f) { window(0f, 33.6f, 2.92f, 0.5f, 3.2f) }
    }
    /** Bourgeon de pierre : six nervures courbes qui se rejoignent, une lumière au milieu. */
    fun pavilion(): Mesh = get("pavilion") {
        paint(STONE2, Mat.STONE, 26); lathe(24, floatArrayOf(9.6f, -9f, 9.0f, -0.6f, 9.0f, 0f, 8.2f, 0f, 8.2f, 0.5f, 7.4f, 0.5f, 7.4f, 1f, 0.01f, 1f), sharp = true, foot = 130); paint(STONE, Mat.STONE, 34)
        for (j in 0 until 6) { val a = j * TAU_F / 6f; val n = 14; val q = FloatArray((n + 1) * 4); for (i in 0..n) { val u = i / n.toFloat(); val r = 6.2f * (1f - u.pow(2.2f)) + 2.2f * sin(u * PI_F) ; val tw = a + u * 0.55f; q[i * 4] = cos(tw) * r; q[i * 4 + 1] = 0.8f + 15.5f * u; q[i * 4 + 2] = sin(tw) * r; q[i * 4 + 3] = mix(0.55f, 0.16f, u) }; tube(7, q, 160)
            for (g in intArrayOf(-1, 1)) { val e = FloatArray(9 * 4); for (i in 0..8) { val u = i / 8f; val v = 0.34f + 0.30f * u; val r = 6.2f * (1f - v.pow(2.2f)) + 2.2f * sin(v * PI_F); val t = a + v * 0.55f + g * 0.52f * u; e[i * 4] = cos(t) * r; e[i * 4 + 1] = 0.8f + 15.5f * v + 1.2f * sin(u * PI_F); e[i * 4 + 2] = sin(t) * r; e[i * 4 + 3] = mix(0.26f, 0.12f, u) }; tube(6, e, 200) } }
        spire(15.8f, 4.5f, 0.42f); paint(WARM, Mat.GLOWS); alpha = 230; blob(0f, 4.2f, 0f, 1.0f, 1.3f, 1.0f, 6, 10, 0f, 1, WingNoise(1)); alpha = 0; paint(GOLDC, Mat.GOLD); lathe(12, floatArrayOf(0.9f, 1f, 0.5f, 1.3f, 0.3f, 2.4f, 1.1f, 2.9f, 1.25f, 3.3f, 1.0f, 3.3f))
    }
    /** Maisonnette claire à toit en feuille. */
    fun house(): Mesh = get("house") {
        paint(STONE, Mat.STONE, 30); box(-3.4f, -7f, -2.6f, 3.4f, 4.2f, 2.6f, foot = 140); paint(COPPER, Mat.ROOF, 40)
        val n = 6; for (i in 0 until n) { val a = i / n.toFloat(); val b = (i + 1f) / n; val hw = { u: Float -> 3.3f * (1f - u).pow(1.35f) }; val hy = { u: Float -> 4.0f + 4.6f * u }; for (s in intArrayOf(-1, 1)) { val q = s.toFloat(); if (s > 0) face(-4f, hy(a), hw(a) , 4f, hy(a), hw(a), 4f, hy(b), hw(b), -4f, hy(b), hw(b)) else face(4f, hy(a), -hw(a), -4f, hy(a), -hw(a), -4f, hy(b), -hw(b), 4f, hy(b), -hw(b)); val m = mat; val c = col; paint(STONE, Mat.STONE, 30); val e = q * 3.4f; val w0 = hw(a) - 0.25f; val w1 = hw(b) - 0.2f; if (s > 0) face(e, hy(a), w0, e, hy(a), -w0, e, hy(b), -max(0f, w1), e, hy(b), max(0f, w1)) else face(e, hy(a), -w0, e, hy(a), w0, e, hy(b), max(0f, w1), e, hy(b), -max(0f, w1)); mat = m; col = c } }
        for (x in floatArrayOf(-1.8f, 0f, 1.8f)) window(x, 1.2f, 2.64f, 0.38f, 1.9f); at(0f, 0f, 0f, PI_F) { for (x in floatArrayOf(-1.8f, 1.8f)) window(x, 1.2f, 2.64f, 0.38f, 1.9f) }; at(0f, 0f, 0f, PI_F / 2f) { window(0f, 1f, 3.44f, 0.5f, 2.4f) }; at(0f, 0f, 0f, -PI_F / 2f) { window(0f, 1f, 3.44f, 0.5f, 2.4f) }
    }
    // ------------------------------------------------------------------ jeu
    /** Anneau de lumière : pierre claire et or, gravé. Rayon 1. */
    fun ring(): Mesh = get("ring") {
        paint(GOLDC, Mat.GOLD); val n = 48; for (i in 0 until n) { val a = i * TAU_F / n; val b = (i + 1) * TAU_F / n; val k = 10; for (j in 0 until k) { val u = j * TAU_F / k; val v = (j + 1) * TAU_F / k; fun q(a: Float, u: Float): Int { val r = 0.045f; val sq = 1.5f; val nx = cos(u); val nz = sin(u); return p(cos(a) * (1f + nx * r), sin(a) * (1f + nx * r), nz * r * sq, cos(a) * nx, sin(a) * nx, nz / sq) }; quad(q(a, u), q(b, u), q(b, v), q(a, v)) } }
        paint(0xE8B45A, Mat.GLOWS); alpha = 255; for (i in 0 until 8) { val a = (i + 0.5f) * TAU_F / 8f; at(cos(a), sin(a), 0f, 0f, 0f, a) { box(-0.052f, -0.026f, -0.074f, 0.052f, 0.026f, 0.074f, 1f, 255, true) } }
    }
    /** Pied d'un pilier : un socle à degrés, posé sur le sol ou dans l'eau. */
    fun foot(): Mesh = get("foot") { paint(0xA79D8A, Mat.STONE, 26); ao = 200; box(-3.3f, -9f, -3.3f, 3.3f, 1.3f, 3.3f, 0.5f); box(-2.5f, 1.3f, -2.5f, 2.5f, 2.9f, 2.5f, 0.4f); ao = 255; paint(GOLDC, Mat.GOLD); box(-1.75f, 2.9f, -1.75f, 1.75f, 3.25f, 1.75f) }
    /** Un rond d'écume (le bord est à r = 1 : [ao] y vaut 0). */
    fun foam(): Mesh = get("foam") { paint(0xFFFFFF, Mat.FOAM); val c = p(0f, 0f, 0f, 0f, 1f, 0f, 255); var pr = -1; var f0 = 0; for (i in 0 until 20) { val a = -i * TAU_F / 20f; val q = p(cos(a), 0f, sin(a), 0f, 1f, 0f, 0); if (i > 0) tri(c, pr, q) else f0 = q; pr = q }; tri(c, pr, f0) }
    /** Les toiles des cerfs-volants de fête. */
    private val SAILS = intArrayOf(0xB23A2A, 0x2A7F88, 0xD98E2B, 0x5E3F86); val WIND = floatArrayOf(0.50f, 3.1f, 0.85f, 0f)
    /** Cerf-volant de fête : toile bombée à panneaux, soleil cousu, baguettes, et deux longues traînes. Près de sept mètres de large, face à +z. */
    fun kite(h: Int): Mesh = get("kite$h") {
        val main = SAILS[h]; val pale = 0xF1E2C2; val dark = if (h == 2) 0x8E3222 else 0xE2A53C; val wide = 3.5f; val m = 0.34f; val nu = 14; val nv = 16
        fun w(v: Float) = 0.04f + wide * (if (v < m) (v / m).pow(0.70f) else { val u = (v - m) / (1f - m); (1f - u).pow(0.9f) * (1f - 0.22f * sin(u * PI_F)) })
        fun y(v: Float) = 2.6f - 6.4f * v
        fun z(u: Float, v: Float) = 0.35f * sin(v * PI_F) - 0.85f * u * u * w(v) / wide
        for (j in 0 until nv) for (i in 0 until nu) { val v0 = j / nv.toFloat(); val v1 = (j + 1f) / nv; val u0 = -1f + 2f * i / nu; val u1 = -1f + 2f * (i + 1) / nu; val edge = i == 0 || i == nu - 1; val c = if (edge || j == 11 || j == 13) pale else if (j < 2) dark else main; paint(c, Mat.CLOTH, 40)
            fun q(u: Float, v: Float): Int { soft = (sat(u * u * 0.40f + v * v * 0.25f) * 255).toInt(); return p(u * w(v), y(v), z(u, v), 0.75f * u, 0.12f - 0.25f * v, 1f, 235) }; quad(q(u0, v1), q(u1, v1), q(u1, v0), q(u0, v0)) }
        // le soleil cousu au milieu
        soft = 20; paint(dark, Mat.CLOTH, 40); val yc = y(m + 0.03f); val zc = z(0f, m) + 0.10f; for (k in 0 until 24) { val a = k * TAU_F / 24f; val b = (k + 1) * TAU_F / 24f; val z1 = zc - 0.09f; val d = p(0f, yc, zc, 0f, 0f, 1f); tri(d, p(cos(a) * 0.92f, yc + sin(a) * 0.92f, z1, 0f, 0f, 1f), p(cos(b) * 0.92f, yc + sin(b) * 0.92f, z1, 0f, 0f, 1f)); if (k % 2 == 0) { val e = (a + b) / 2f; tri(p(cos(a - 0.03f) * 1.08f, yc + sin(a - 0.03f) * 1.08f, z1, 0f, 0f, 1f), p(cos(e) * 1.50f, yc + sin(e) * 1.50f, z1 - 0.05f, 0f, 0f, 1f), p(cos(b + 0.03f) * 1.08f, yc + sin(b + 0.03f) * 1.08f, z1, 0f, 0f, 1f)) } }
        // les baguettes, derrière la toile
        soft = 0; paint(0x6E5236, Mat.BARK, 40); tube(6, floatArrayOf(0f, y(0f) + 0.15f, -0.10f, 0.07f, 0f, y(0.5f), 0.18f, 0.08f, 0f, y(1f) - 0.1f, -0.10f, 0.05f)); val bow = FloatArray(9 * 4); for (i in 0..8) { val u = -1f + i / 4f; bow[i * 4] = u * w(m) * 1.02f; bow[i * 4 + 1] = y(m); bow[i * 4 + 2] = z(u, m) - 0.10f; bow[i * 4 + 3] = 0.06f }; tube(6, bow)
        // les traînes : deux longues au pied, une courte à chaque pointe
        fun tail(x0: Float, y0: Float, z0: Float, dx: Float, long: Float, half: Float, sd: Float) { val n = 18; for (i in 0 until n) { val a = i / n.toFloat(); val b = (i + 1f) / n; paint(if (i / 3 % 2 == 0) main else pale, Mat.CLOTH, 40); fun q(u: Float, g: Float): Int { soft = (sat(0.12f + u * 0.95f) * 255).toInt(); val x = x0 + dx * u + 0.35f * sin(u * 7f + sd); val r = half * (1f - 0.55f * u); return p(x + g * r, y0 - long * u, z0 - 1.6f * u * u, 0.25f * sin(u * 9f + sd), 0f, 1f, 235) }; quad(q(b, -1f), q(b, 1f), q(a, 1f), q(a, -1f)) } }
        tail(-0.08f, y(1f) + 0.15f, -0.08f, -1.1f, 7.5f, 0.24f, 0f); tail(0.08f, y(1f) + 0.15f, -0.12f, 1.0f, 6.4f, 0.22f, 2f); for (g in floatArrayOf(-1f, 1f)) tail(g * w(m), y(m), z(1f, m), g * 0.5f, 3.0f, 0.15f, g); soft = 0
    }
    /** Le perchoir de la fin : terrasse ronde, vasque géante. */
    fun perch(): Mesh = get("perch") {
        paint(STONE2, Mat.STONE, 22); lathe(40, floatArrayOf(17f, -60f, 15f, -4f, 16.2f, -1.2f, 16.2f, 0f, 14.6f, 0f, 14.6f, -0.5f, 0.01f, -0.5f), sharp = true, foot = 110)
        paint(STONE, Mat.PLAIN, 30); for (j in 0 until 11) { val a = -PI_F / 2f + (j - 5) * 0.40f; val tall = 15f - 1.5f * abs(j - 5); val q = FloatArray(13 * 4); for (i in 0..12) { val u = i / 12f; val r = 15.2f + 3.6f * sin(u * PI_F * 0.62f) - 3.4f * u * u; q[i * 4] = cos(a) * r; q[i * 4 + 1] = -0.6f + tall * u; q[i * 4 + 2] = sin(a) * r; q[i * 4 + 3] = 0.85f * (1f - u).pow(0.7f) + 0.05f }; tube(8, q, 150)
            at(cos(a) * 15.4f, 0f, sin(a) * 15.4f) { paint(GOLDC, Mat.GOLD); lathe(10, floatArrayOf(1.05f, 0.5f, 1.12f, 0.7f, 1.0f, 0.95f)); paint(STONE, Mat.PLAIN, 30) } }
        paint(GOLDC, Mat.GOLD); for (j in 0 until 3) { val r = 13.6f - j * 4.2f; lathe(48, floatArrayOf(r, -0.46f, r - 0.35f, -0.44f)) }
    }
    /** La grande vasque du perchoir. */
    fun bowl(): Mesh = get("bowl") {
        paint(STONE, Mat.STONE, 30); lathe(16, floatArrayOf(2.6f, 0f, 2.3f, 0.6f, 1.0f, 1.2f, 0.8f, 3.4f, 1.3f, 4.2f), foot = 150); paint(GOLDC, Mat.GOLD); lathe(24, floatArrayOf(1.3f, 4.1f, 2.6f, 4.7f, 3.4f, 5.9f, 3.6f, 6.6f, 3.3f, 6.6f, 2.4f, 5.6f, 0.02f, 5.1f))
    }
    /** Un rocher soulevé par un pas de géant. */
    fun boulder(): Mesh = get("boulder") { paint(0xA8967C, Mat.ROCK, 26); ao = 235; blob(0f, 0f, 0f, 1f, 0.82f, 0.9f, 9, 12, 0.34f, 2, WingNoise(23)) }
    /** Vasque sur pied, pour les feux du chemin. */
    fun brazier(): Mesh = get("brazier") {
        paint(STONE2, Mat.STONE, 32); lathe(10, floatArrayOf(1.0f, -8f, 0.75f, 0f, 0.42f, 0.4f, 0.36f, 2.3f, 0.6f, 2.8f), foot = 150); paint(GOLDC, Mat.GOLD); lathe(14, floatArrayOf(0.6f, 2.7f, 1.15f, 3.0f, 1.5f, 3.6f, 1.35f, 3.6f, 0.9f, 3.25f, 0.02f, 3.1f))
    }
    /** Haute colonne qui porte une vasque. */
    fun plinth(): Mesh = get("plinth") {
        paint(STONE, Mat.STONE, 28); lathe(12, floatArrayOf(5.2f, -170f, 2.6f, -70f, 1.5f, -30f, 1.1f, -8f, 0.8f, 0f, 0.9f, 1.6f, 1.7f, 2.6f, 1.9f, 3f), foot = 140); paint(GOLDC, Mat.GOLD); lathe(16, floatArrayOf(1.2f, 2.9f, 2.0f, 3.2f, 2.5f, 4.0f, 2.3f, 4.0f, 1.6f, 3.5f, 0.02f, 3.4f))
        paint(STONE, Mat.STONE, 34); for (j in 0 until 4) { val a = j * TAU_F / 4f; tube(6, floatArrayOf(cos(a) * 1.0f, -3f, sin(a) * 1.0f, 0.25f, cos(a) * 1.9f, -0.5f, sin(a) * 1.9f, 0.20f, cos(a) * 2.5f, 1.6f, sin(a) * 2.5f, 0.15f, cos(a) * 2.35f, 3.4f, sin(a) * 2.35f, 0.10f), 180) }
    }
    /** Un oiseau blanc : deux ailes qui battent (souplesse au bout). */
    fun bird(): Mesh = get("bird") {
        paint(0xF4F2EC, Mat.PLAIN); ao = 255; blob(0f, 0f, 0f, 0.10f, 0.10f, 0.34f, 4, 6, 0f, 1, WingNoise(1)); paint(0x8A8A90, Mat.PLAIN); blob(0f, 0f, 0.34f, 0.09f, 0.03f, 0.18f, 3, 5, 0f, 1, WingNoise(1)); paint(0xEDEBE6, Mat.PLAIN)
        for (s in floatArrayOf(-1f, 1f)) { val q = Array(4) { IntArray(2) }; for (i in 0..3) { val u = i / 3f; soft = (u * u * 255).toInt(); col = if (i == 3) 0x5A5A62 else 0xEDEBE6; q[i][0] = p(s * u * 0.95f, 0.02f, -0.16f + 0.10f * u * u, 0f, 1f, 0f); q[i][1] = p(s * u * 0.90f, 0.02f, 0.16f - 0.02f * u + 0.10f * u * u, 0f, 1f, 0f) }; soft = 0; for (i in 0..2) { if (s > 0) quad(q[i][1], q[i + 1][1], q[i + 1][0], q[i][0]) else quad(q[i + 1][1], q[i][1], q[i][0], q[i + 1][0]) } }
    }
    /** Fanion étroit, fendu, au vent. */
    fun pennant(): Mesh = get("pennant") {
        paint(0x8A6A42, Mat.BARK); lathe(6, floatArrayOf(0.14f, -3f, 0.10f, 9f)); spire(9f, 1f, 0.12f); paint(0xFFFFFF, Mat.CLOTH); val n = 10; val r = Array(n + 1) { IntArray(3) }
        for (i in 0..n) { val u = i / n.toFloat(); soft = (sat(u * 1.1f) * 255).toInt(); val h = 1.7f * (1f - 0.35f * u); r[i][0] = p(0.1f + u * 6f, 8.8f, 0f, 0f, 0f, 1f); r[i][1] = p(0.1f + u * (if (i == n) 5.0f else 6f), 8.8f - h / 2f, 0f, 0f, 0f, 1f); r[i][2] = p(0.1f + u * 6f, 8.8f - h, 0f, 0f, 0f, 1f) }; soft = 0
        for (i in 0 until n) for (k in 0..1) quad(r[i][k + 1], r[i + 1][k + 1], r[i + 1][k], r[i][k])
    }
}
