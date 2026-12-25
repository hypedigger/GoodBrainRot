package com.goodbrainrot.app.ui.dragon

import com.goodbrainrot.app.ui.dragon.WingKit.GOLDC
import com.goodbrainrot.app.ui.dragon.WingKit.STONE
import com.goodbrainrot.app.ui.dragon.WingKit.STONE2
import com.goodbrainrot.app.ui.dragon.WingKit.WARM
import com.goodbrainrot.app.ui.dragon.WingKit.beam
import com.goodbrainrot.app.ui.dragon.WingKit.get
import com.goodbrainrot.app.ui.dragon.WingKit.leafRoof
import com.goodbrainrot.app.ui.dragon.WingKit.spire
import com.goodbrainrot.app.ui.dragon.WingKit.window
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Les merveilles des autres pays : arbres géants, glace, salles taillées dans la roche, grandes flèches, bateaux, orgues de
// basalte, îles volantes, baleine des nuages.
// ===========================================================================
internal object WingWorks {
    // ------------------------------------------------------------------ forêt géante
    /** Tronc géant : 120 m, contreforts, grosses branches (le feuillage est fait de vrais arbres posés dessus). */
    fun giant(k: Int): Mesh = get("giant$k") {
        paint(0x6A5442, Mat.BARK, 14); val lean = (chance(k, 1) - 0.5f) * 5f
        tube(11, floatArrayOf(0f, -14f, 0f, 9.5f, 0f, 0f, 0f, 7.6f, 0f, 5f, 0f, 6.0f, lean * 0.1f, 14f, 0f, 5.0f, lean * 0.3f, 34f, 0.6f, 4.5f, lean * 0.6f, 60f, 1f, 3.9f, lean, 88f, 0.4f, 3.0f, lean * 1.3f, 118f, 0f, 1.1f), 90)
        for (j in 0 until 6) { val a = j * TAU_F / 6f + k * 0.5f + 0.4f * chance2(j, k, 2); val r = 15f + 8f * chance2(j, k, 3); val c = cos(a); val s = sin(a); val sw = 0.35f * (chance2(j, k, 4) - 0.5f); tube(7, bend(floatArrayOf(c * 3.2f, 15f, s * 3.2f, 1.6f, c * 5.4f, 7f, s * 5.4f, 2.5f, cos(a + sw) * 9f, 2.4f, sin(a + sw) * 9f, 2.1f, cos(a + sw * 2f) * r * 0.8f, -1.2f, sin(a + sw * 2f) * r * 0.8f, 1.35f, cos(a + sw * 2.6f) * r * 0.98f, -9f, sin(a + sw * 2.6f) * r * 0.98f, 0.95f, cos(a + sw * 2.8f) * r * 1.04f, -22f, sin(a + sw * 2.8f) * r * 1.04f, 0.6f), 3), 100) }
        for ((j, b) in limbs(k).withIndex()) { val y0 = b[1] - 11f - 5f * chance2(j, k, 5); val u = y0 / 118f; tube(8, bend(floatArrayOf(lean * u, y0, 0f, 2.2f, b[0] * 0.40f, y0 + 1.8f, b[2] * 0.40f, 1.9f, b[0] * 0.78f, mix(y0, b[1], 0.38f), b[2] * 0.78f, 1.7f, b[0] * 0.97f, b[1] - 4.2f, b[2] * 0.97f, 1.55f, b[0], b[1] + 1.5f, b[2], 1.25f), 3), 170) }
        // champignons de lumière le long du tronc
        paint(0xFFD98A, Mat.GLOWS); alpha = 60; for (j in 0 until 7) { val a = 0.6f + j * 1.9f + k; val y = 9f + j * 4.4f; val r = 4.75f - y * 0.018f; at(cos(a) * r + lean * y / 118f, y, sin(a) * r, 0f, 0f, 0f, 1f, 0.36f, 1f) { blob(0f, 0f, 0f, 0.95f, 0.8f, 0.95f, 3, 7, 0f, 1, WingNoise(1)) } }; alpha = 0
    }
    /** Bouts des branches d'un géant : x, y, z, taille de l'arbre qui y pousse. */
    fun limbs(k: Int): List<FloatArray> = (0 until 7).map { j -> val a = j * 2.39996f + k * 1.3f; val y = 58f + j * 8.6f; val r = 19f - j * 1.5f + 5f * chance2(j, k, 6); floatArrayOf(cos(a) * r, y, sin(a) * r, 2.5f + 0.8f * chance2(j, k, 7)) }
    /** Racine en arche, 40 m d'ouverture : on passe dessous. */
    fun root(): Mesh = get("root") {
        paint(0x6A5442, Mat.BARK, 14); val q = FloatArray(15 * 4); for (i in 0..14) { val u = i / 14f; val a = PI_F * (1f - u); q[i * 4] = cos(a) * 24f + 2f * sin(u * 9f); q[i * 4 + 1] = if (i == 0 || i == 14) -64f else -26f + max(0f, sin(a)).pow(0.8f) * 45f; q[i * 4 + 2] = 3f * sin(u * 7f); q[i * 4 + 3] = 2.3f + 1.6f * abs(2f * u - 1f) + 0.3f * sin(u * 17f) }; tube(9, bend(q, 2), 110)
        for (s in intArrayOf(-1, 1)) { val e = FloatArray(9 * 4); for (i in 0..8) { val u = i / 8f; e[i * 4] = s * (24f - 13f * u - 5f * u * u); e[i * 4 + 1] = -22f + 39.6f * u.pow(0.7f); e[i * 4 + 2] = 5f - 5.9f * u; e[i * 4 + 3] = 1.6f - 1.0f * u }; tube(6, e, 120) }
        paint(0x5E7A34, Mat.GRASS, 40); for (j in 0 until 9) { val a = PI_F * (0.18f + 0.64f * j / 8f); at(cos(a) * 24f, -26f + max(0f, sin(a)).pow(0.8f) * 45f + 2.2f, 0f, 0f, 0f, a - PI_F / 2f) { blob(0f, 0f, 0f, 3.4f, 0.8f, 2.3f, 3, 8, 0.2f, j, WingNoise(3)) } }
    }
    /** Cage : sept arceaux qui se rejoignent, sur un socle. [m] matière. */
    fun cage(name: String, c: Int, m: Int): Mesh = get("cage$name") {
        paint(c, m, 24); for (j in 0 until 7) { val a = j * TAU_F / 7f; val q = FloatArray(9 * 4); for (i in 0..8) { val u = i / 8f; val r = 4.2f * cos(u * 1.52f).pow(0.8f) + 0.6f * sin(u * PI_F); val tw = a + u * 0.8f; q[i * 4] = cos(tw) * r; q[i * 4 + 1] = -2.2f + 7.8f * u; q[i * 4 + 2] = sin(tw) * r; q[i * 4 + 3] = 0.42f - 0.22f * u }; tube(6, q, 160) }
        lathe(12, floatArrayOf(4.6f, -3.6f, 4.9f, -2.8f, 4.6f, -2.0f, 0.01f, -2.0f), flat = true, foot = 130)
    }
    /** Colonne de roche brute qui porte une cage. */
    fun rock(): Mesh = get("rock") { paint(0xA89C8C, Mat.ROCK, 10); lathe(11, floatArrayOf(15f, -90f, 11f, -50f, 8f, -24f, 6.2f, -10f, 5.6f, -5f, 5.2f, -3.4f, 0.01f, -3.0f), foot = 130, wob = 0.34f, seed = 4) }

    // ------------------------------------------------------------------ glace et rochers
    /** Arche de roche ou de glace, 34 m d'ouverture. */
    fun arch(name: String, c: Int, m: Int): Mesh = get("arch$name") {
        paint(c, m, 9); val nz = WingNoise(12); val n = 32; val k = 16; val grid = Array(n + 1) { IntArray(k + 1) }
        for (i in 0..n) { val u = i / n.toFloat(); val a = PI_F * (1f - u); val cx = cos(a) * 23f; val cy = if (i == 0 || i == n) -70f else -30f + max(0f, sin(a)).pow(0.72f) * 50f; val r = 5.5f + 7f * abs(2f * u - 1f).pow(1.7f) + 1.5f * nz.n(u * 6f, 1f)
            for (j in 0..k) { val b = (j % k) * TAU_F / k; val q = r * (1f + 0.30f * nz.n(cos(b) * 1.6f + u * 9f, sin(b) * 1.6f + 3f)); val rx = cos(a) * cos(b); val ry = sin(a) * cos(b); val rz = sin(b) * 0.85f; grid[i][j] = p(cx + rx * q, cy + ry * q, rz * q, rx, ry, rz, if (cos(b) < -0.3f) 150 else 235) } }
        for (i in 0 until n) for (j in 0 until k) quad(grid[i][j], grid[i][j + 1], grid[i + 1][j + 1], grid[i + 1][j])
    }
    /** Muraille de cristaux de glace : elle barre le passage. */
    fun ice(): Mesh = get("ice") {
        paint(0xC8E8FA, Mat.ICE, 12); for (j in 0 until 26) { val x = -15f + 30f * (j + 0.5f) / 26f + 1.5f * (chance(j, 1) - 0.5f); val h = 26f - abs(x) * 0.55f + 7f * chance(j, 2); val r = 1.5f + 1.4f * chance(j, 3); at(x, -20f, (chance(j, 4) - 0.5f) * 5f, chance(j, 5) * 3f, (chance(j, 6) - 0.5f) * 0.25f, -x * 0.012f + (chance(j, 7) - 0.5f) * 0.22f) { lathe(6, floatArrayOf(r * 1.1f, 0f, r, h * 0.8f, 0.05f, h + r * 1.4f), flat = true, foot = 150) } }
    }
    /** Bouquet de cristaux. */
    fun crystals(): Mesh = get("crystals") { paint(0xBFE4FA, Mat.ICE, 14); for (j in 0 until 11) { val a = j * 2.4f; val t = 0.12f + 0.5f * (j / 11f); val h = 13f * (1f - 0.6f * j / 11f); val r = 1.5f - 0.07f * j; at(cos(a) * j * 0.35f, -2f, sin(a) * j * 0.35f, 0f, sin(a) * t, -cos(a) * t) { lathe(6, floatArrayOf(r, 0f, r * 0.94f, h * 0.78f, 0.05f, h), flat = true, foot = 140) } } }
    /** Orgues de basalte : colonnes à six pans, plus hautes au centre. */
    fun basalt(k: Int): Mesh = get("basalt$k") {
        paint(0x57504E, Mat.ROCK, 14); var j = 0; for (q in -3..3) for (r in -3..3) { val s = -q - r; val d = max(abs(q), max(abs(r), abs(s))); if (d > 3) continue; j++; val x = 3.05f * (q + r / 2f); val z = 2.64f * r; if (d == 3 && chance2(j, k, 1) < 0.35f) continue; val h = 26f - d * 6.5f + 9f * chance2(j, k, 2); val sh = 0.75f + 0.35f * chance2(j, k, 3); val c = (0x57 * sh).toInt(); col = (c shl 16) or ((c * 0.92f).toInt() shl 8) or (c * 0.90f).toInt(); at(x, 0f, z, PI_F / 6f) { lathe(6, floatArrayOf(1.72f, -140f, 1.72f, h - 0.25f, 1.55f, h, 0.01f, h), flat = true, foot = 120) } }
    }

    // ------------------------------------------------------------------ la montagne creuse : la pierre taillée à facettes
    private fun Shaper.side(s: Int, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, x3: Float, y3: Float, z3: Float, a: Int = ao, b: Int = ao) { if (s > 0) face(x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, a, a, b, b) else face(-x3, y3, z3, -x2, y2, z2, -x1, y1, z1, -x0, y0, z0, b, b, a, a) }
    /** Panneau taillé en pointe de diamant ; les coins tournent dans le sens direct vus de l'intérieur ; [d] : creux. */
    private fun Shaper.gem(s: Int, a: FloatArray, b: FloatArray, c: FloatArray, e: FloatArray, d: Float) {
        val m = FloatArray(3) { (a[it] + b[it] + c[it] + e[it]) / 4f }; val ux = c[0] - a[0]; val uy = c[1] - a[1]; val uz = c[2] - a[2]; val wx = e[0] - b[0]; val wy = e[1] - b[1]; val wz = e[2] - b[2]; var nx = uy * wz - uz * wy; var ny = uz * wx - ux * wz; var nz = ux * wy - uy * wx; val l = 1f / sqrt(nx * nx + ny * ny + nz * nz); nx *= l; ny *= l; nz *= l; m[0] -= nx * d; m[1] -= ny * d; m[2] -= nz * d; val q = arrayOf(a, b, c, e)
        for (i in 0..3) { val g = q[i]; val h = q[(i + 1) % 4]; val vx = h[0] - g[0]; val vy = h[1] - g[1]; val vz = h[2] - g[2]; val zx = m[0] - g[0]; val zy = m[1] - g[1]; val zz = m[2] - g[2]; val fx = vy * zz - vz * zy; val fy = vz * zx - vx * zz; val fz = vx * zy - vy * zx; val k = s.toFloat(); val i0 = p(k * g[0], g[1], g[2], k * fx, fy, fz, 225); val i1 = p(k * h[0], h[1], h[2], k * fx, fy, fz, 225); val i2 = p(k * m[0], m[1], m[2], k * fx, fy, fz, 130); if (s > 0) tri(i0, i1, i2) else tri(i1, i0, i2) }
    }
    const val LONG = 30f
    /** Un tronçon de salle, 30 m : canal de métal fondu, quais, piliers, murs et voûte à facettes. y = 0 : hauteur de vol. */
    fun hall(big: Boolean): Mesh = get("hall$big") {
        val w = if (big) 52f else 29f; val hw = if (big) 40f else 20f; val vx = if (big) 32f else 18f; val vy = if (big) 66f else 34f; val top = if (big) 80f else 41f; val sh = if (big) 25f else 12f; val fl = -15f; val z0 = LONG / 2f; val z1 = -LONG / 2f
        for (s in intArrayOf(-1, 1)) {
            paint(0x4C545E, Mat.DARK, 14); side(s, sh, fl, z0, w, fl, z0, w, fl, z1, sh, fl, z1); paint(0x424A54, Mat.DARK, 14); side(s, sh, fl - 12f, z0, sh, fl, z0, sh, fl, z1, sh, fl - 12f, z1, 90, 220)
            paint(GOLDC, Mat.GOLD); side(s, sh + 0.2f, fl + 0.25f, z0, sh + 1.0f, fl + 0.25f, z0, sh + 1.0f, fl + 0.25f, z1, sh + 0.2f, fl + 0.25f, z1); side(s, sh + 0.2f, fl, z0, sh + 0.2f, fl + 0.25f, z0, sh + 0.2f, fl + 0.25f, z1, sh + 0.2f, fl, z1)
            // soubassement, bandeau d'or, mur en pointes de diamant
            paint(0x4A545E, Mat.DARK, 14); val b1 = fl + 9f; side(s, w, fl, z0, w - 1.6f, b1, z0, w - 1.6f, b1, z1, w, fl, z1, 120, 230); paint(GOLDC, Mat.GOLD); side(s, w - 1.6f, b1, z0, w - 1.9f, b1 + 1.0f, z0, w - 1.9f, b1 + 1.0f, z1, w - 1.6f, b1, z1)
            paint(0x66727C, Mat.DARK, 12); val rows = if (big) 4 else 2; for (i in 0 until rows) for (j in 0 until 3) { val y0 = mix(b1 + 1f, hw, i / rows.toFloat()); val y1 = mix(b1 + 1f, hw, (i + 1f) / rows); val za = mix(z0, z1, j / 3f); val zb = mix(z0, z1, (j + 1f) / 3f); val x0 = w - 1.9f; gem(s, floatArrayOf(x0, y0, za), floatArrayOf(x0, y1, za), floatArrayOf(x0, y1, zb), floatArrayOf(x0, y0, zb), if ((i + j) % 2 == 0) 2.0f else -1.3f) }
            // voûte
            paint(0x56626E, Mat.DARK, 12); val x0 = w - 1.9f; for (j in 0 until 3) { val za = mix(z0, z1, j / 3f); val zb = mix(z0, z1, (j + 1f) / 3f); gem(s, floatArrayOf(x0, hw, za), floatArrayOf(vx, vy, za), floatArrayOf(vx, vy, zb), floatArrayOf(x0, hw, zb), 1.8f); gem(s, floatArrayOf(vx, vy, za), floatArrayOf(0f, top, za), floatArrayOf(0f, top, zb), floatArrayOf(vx, vy, zb), if (j == 1) -1.6f else 1.6f) }
            // nervure : trois pans d'une poutre
            paint(0x7E8890, Mat.DARK, 14); val pr = floatArrayOf(x0, b1 + 1f, x0, hw, vx, vy, 0f, top); val qx = { i: Int, d: Float -> pr[i * 2] - d * (if (i < 2) 1f else if (i == 2) 0.8f else 0f) }; val qy = { i: Int, d: Float -> pr[i * 2 + 1] - d * (if (i == 0) 0f else if (i == 1) 0.45f else if (i == 2) 0.75f else 1.1f) }; val d = if (big) 3.4f else 2.2f; val h = if (big) 2.6f else 1.7f
            for (i in 0..2) { side(s, qx(i, d), qy(i, d), h * 0.7f, qx(i + 1, d), qy(i + 1, d), h * 0.7f, qx(i + 1, d), qy(i + 1, d), -h * 0.7f, qx(i, d), qy(i, d), -h * 0.7f); side(s, qx(i, 0f), qy(i, 0f), h, qx(i + 1, 0f), qy(i + 1, 0f), h, qx(i + 1, d), qy(i + 1, d), h * 0.7f, qx(i, d), qy(i, d), h * 0.7f); side(s, qx(i, d), qy(i, d), -h * 0.7f, qx(i + 1, d), qy(i + 1, d), -h * 0.7f, qx(i + 1, 0f), qy(i + 1, 0f), -h, qx(i, 0f), qy(i, 0f), -h) }
            // pilier à huit pans, entaillé, cerclé d'or
            val px = if (big) 36f else 19.5f; val k = if (big) 1.8f else 1f; val ph = if (big) 55f else 30f; at(s * px, fl, 0f, PI_F / 8f) { paint(0x72808A, Mat.DARK, 14); lathe(8, floatArrayOf(3.7f * k, 0f, 3.7f * k, 2.2f * k, 2.6f * k, 4.0f * k, 2.2f * k, ph * 0.45f, 1.7f * k, ph * 0.52f, 2.2f * k, ph * 0.59f, 2.3f * k, ph - 7f * k, 4.6f * k, ph), flat = true, foot = 130); paint(GOLDC, Mat.GOLD); lathe(8, floatArrayOf(1.86f * k, ph * 0.505f, 1.95f * k, ph * 0.52f, 1.86f * k, ph * 0.535f), flat = true); lathe(8, floatArrayOf(2.74f * k, 3.9f * k, 2.86f * k, 4.3f * k, 2.66f * k, 4.7f * k), flat = true) }
            // niches de lumière
            paint(0xFFB65A, Mat.GLOWS); alpha = 60; for (e in intArrayOf(-1, 1)) { val z = e * 9.6f; val yy = b1 + 2.4f; val hh = if (big) 9f else 6f; val x = w - 3.35f; val a = p(s * x, yy, z + 0.9f, -s.toFloat(), 0f, 0f); val b = p(s * x, yy, z - 0.9f, -s.toFloat(), 0f, 0f); val c = p(s * x, yy + hh, z - 0.9f, -s.toFloat(), 0f, 0f); val dd = p(s * x, yy + hh, z + 0.9f, -s.toFloat(), 0f, 0f); val t = p(s * x, yy + hh + 1.5f, z, -s.toFloat(), 0f, 0f); if (s > 0) { tri(a, dd, c); tri(a, c, b); tri(dd, t, c) } else { tri(a, b, c); tri(a, c, dd); tri(dd, c, t) } }; alpha = 0
        }
    }
    /** Grand mur taillé, percé du passage de la petite salle : entrée et sortie de la montagne. Tourné vers +z. */
    fun wall(): Mesh = get("wall") {
        val hole = floatArrayOf(29f, -30f, 29f, 20f, 18f, 34f, 0f, 41f); val out = floatArrayOf(100f, -30f, 100f, 60f, 62f, 122f, 0f, 150f)
        for (s in intArrayOf(-1, 1)) for (i in 0..2) for (k in 0..3) { val a = k / 4f; val b = (k + 1f) / 4f; val fx = { u: Float, j: Int -> mix(hole[j * 2], out[j * 2], u) }; val fy = { u: Float, j: Int -> mix(hole[j * 2 + 1], out[j * 2 + 1], u) }; val z = { u: Float -> -9f * (1f - u) + (if (u > 0.95f) -6f else 0f) }; val n = 3
            for (e in 0 until n) { val c0 = e / n.toFloat(); val c1 = (e + 1f) / n; val pt = { u: Float, c: Float -> floatArrayOf(mix(fx(u, i), fx(u, i + 1), c), mix(fy(u, i), fy(u, i + 1), c), z(u)) }; paint(if (k == 0) 0x8E98A0 else 0x74808A, Mat.DARK, 9); gem(s, pt(a, c0), pt(b, c0), pt(b, c1), pt(a, c1), if ((k + e) % 2 == 0) 2.6f else -2.2f) } }
        // cadre d'or, et le grand soleil taillé au-dessus
        paint(GOLDC, Mat.GOLD); for (s in intArrayOf(-1, 1)) for (i in 0..2) { val x0 = hole[i * 2]; val y0 = hole[i * 2 + 1]; val x1 = hole[i * 2 + 2]; val y1 = hole[i * 2 + 3]; side(s, x0 + 0.2f, y0 + 0.2f, -7.6f, x0 + 2.4f, y0 + 1.6f, -7.0f, x1 + (if (i == 2) 0f else 2.4f), y1 + 2.4f, -7.0f, x1 + (if (i == 2) 0f else 0.2f), y1 + 0.2f, -7.6f) }
        at(0f, 78f, 1f) { for (j in 0 until 16) { val a = j * TAU_F / 16f; val b = (j + 1) * TAU_F / 16f; val m = (a + b) / 2f; val r = if (j % 2 == 0) 21f else 15f; paint(GOLDC, Mat.GOLD); val i0 = p(cos(a) * 8f, sin(a) * 8f, 1.2f, cos(m) * 0.3f, sin(m) * 0.3f, 1f); val i1 = p(cos(b) * 8f, sin(b) * 8f, 1.2f, cos(m) * 0.3f, sin(m) * 0.3f, 1f); val i2 = p(cos(m) * r, sin(m) * r, -0.5f, cos(m) * 0.3f, sin(m) * 0.3f, 1f); tri(i0, i2, i1) }; for (j in 0 until 8) { val a = j * TAU_F / 8f; val b = (j + 1) * TAU_F / 8f; val m = (a + b) / 2f; paint(WARM, Mat.GLOWS); alpha = 80; val i0 = p(cos(a) * 7.4f, sin(a) * 7.4f, 1.4f, 0f, 0f, 1f); val i1 = p(cos(b) * 7.4f, sin(b) * 7.4f, 1.4f, 0f, 0f, 1f); tri(p(0f, 0f, 2.6f, cos(m), sin(m), 1f), i0, i1); alpha = 0 } }
        // la montagne, au-dessus
        paint(0x8A7F74, Mat.ROCK, 6); ao = 225; blob(0f, 128f, -62f, 128f, 96f, 58f, 9, 18, 0.42f, 5, WingNoise(8), 140); ao = 255
    }
    /** Lampe de pierre et d'or pendue à la voûte. */
    fun lamp(): Mesh = get("lamp") { paint(GOLDC, Mat.GOLD); lathe(6, floatArrayOf(0.12f, 2f, 0.12f, 16f), flat = true); lathe(6, floatArrayOf(0.05f, -4.6f, 0.5f, -3.9f, 2.0f, -2.2f, 2.25f, -1.9f), flat = true); lathe(6, floatArrayOf(2.25f, 1.2f, 2.0f, 1.6f, 0.4f, 2.6f, 0.05f, 3.0f), flat = true); for (j in 0 until 6) { val a = j * TAU_F / 6f; tube(4, floatArrayOf(cos(a) * 2.1f, -1.9f, sin(a) * 2.1f, 0.13f, cos(a) * 2.1f, 1.3f, sin(a) * 2.1f, 0.13f)) }; paint(WARM, Mat.GLOWS); alpha = 130; lathe(6, floatArrayOf(1.2f, -2.0f, 1.8f, -0.4f, 1.2f, 1.3f), flat = true); alpha = 0 }
    /** Pilier isolé au milieu de la grande salle. */
    fun pillar(): Mesh = get("pillar") { at(0f, -27f, 0f, PI_F / 8f) { paint(0x72808A, Mat.DARK, 14); lathe(8, floatArrayOf(6.4f, 0f, 6.4f, 9f, 4.6f, 13f, 3.9f, 40f, 3.0f, 46f, 3.9f, 52f, 4.1f, 88f, 8.4f, 106f), flat = true, foot = 130); paint(GOLDC, Mat.GOLD); lathe(8, floatArrayOf(3.2f, 45f, 3.4f, 46f, 3.2f, 47f), flat = true); lathe(8, floatArrayOf(4.8f, 12.6f, 5.0f, 13.4f, 4.7f, 14.2f), flat = true) } }

    // ------------------------------------------------------------------ cités et mer
    /** Grande flèche de pierre claire, 118 m : quatre nervures qui s'enroulent, des balcons, une couronne de pétales. */
    fun keep(): Mesh = get("keep") {
        paint(STONE, Mat.STONE, 20); lathe(18, floatArrayOf(13f, -40f, 11f, 0f, 9f, 6f, 7.4f, 22f, 6.6f, 48f, 5.4f, 74f, 4.6f, 86f, 6.6f, 91f), foot = 140); paint(0xF2ECDD, Mat.STONE, 26); lathe(18, floatArrayOf(6.9f, 91f, 6.9f, 92.6f, 5.8f, 92.6f), sharp = true); paint(STONE, Mat.STONE, 20); lathe(18, floatArrayOf(4.2f, 92f, 3.8f, 101f, 4.8f, 103f)); leafRoof(103f, 5.2f, 20f)
        for (y in floatArrayOf(30f, 60f)) { val r = if (y < 40f) 7.2f else 6.1f; paint(0xF2ECDD, Mat.STONE, 26); lathe(18, floatArrayOf(r, y - 3f, r + 2.6f, y, r + 2.6f, y + 1.1f, r - 0.2f, y + 1.1f)) }
        for (j in 0 until 4) { val q = FloatArray(17 * 4); for (i in 0..16) { val u = i / 16f; val y = -4f + 94f * u; val r = mix(12.4f, 5.2f, u.pow(0.6f)); val a = j * TAU_F / 4f + u * 1.4f; q[i * 4] = cos(a) * r; q[i * 4 + 1] = y; q[i * 4 + 2] = sin(a) * r; q[i * 4 + 3] = 1.1f - 0.6f * u }; tube(6, q, 190) }
        for (k in 0 until 7) for (j in 0 until 6) at(0f, 0f, 0f, j * TAU_F / 6f + k * 0.4f) { window(0f, 10f + k * 11f, floatArrayOf(8.55f, 7.55f, 7.12f, 6.80f, 6.38f, 5.90f, 5.38f)[k], 0.5f, 3.4f) }; for (j in 0 until 7) at(0f, 0f, 0f, j * TAU_F / 7f) { window(0f, 94.4f, 4.12f, 0.6f, 4.6f) }
    }
    /** Phare : une tige claire, une lanterne d'or. */
    fun beacon(): Mesh = get("beacon") {
        paint(0xA89C8C, Mat.ROCK, 10); lathe(12, floatArrayOf(17f, -16f, 13f, -2f, 9f, 3f, 0.01f, 4f), wob = 0.3f, seed = 2, foot = 120); paint(STONE, Mat.STONE, 24); lathe(16, floatArrayOf(6f, 0f, 4.6f, 5f, 3.6f, 20f, 3.1f, 36f, 5.0f, 40f), foot = 150); paint(0xF2ECDD, Mat.STONE, 30); lathe(16, floatArrayOf(5.3f, 40f, 5.3f, 41.2f, 2.6f, 41.2f), sharp = true); paint(WARM, Mat.GLOWS); alpha = 120; lathe(10, floatArrayOf(1.5f, 41.2f, 1.9f, 43.5f, 1.5f, 46f)); alpha = 0; paint(GOLDC, Mat.GOLD); for (j in 0 until 8) { val a = j * TAU_F / 8f; tube(4, floatArrayOf(cos(a) * 2.9f, 41f, sin(a) * 2.9f, 0.14f, cos(a) * 2.6f, 46.4f, sin(a) * 2.6f, 0.14f)) }; leafRoof(46.2f, 3.3f, 8f, sides = 12); for (k in 0..2) at(0f, 0f, 0f, k * 1.3f) { window(0f, 8f + k * 9f, floatArrayOf(4.4f, 3.95f, 3.62f)[k], 0.4f, 2.2f) }
    }
    /** Voilier : coque arrondie, deux voiles gonflées. Avant vers -z. */
    fun boat(): Mesh = get("boat") {
        paint(0x7A4E30, Mat.BARK, 22); val n = 10; val k = 6; for (s in intArrayOf(-1, 1)) { val g = Array(n + 1) { IntArray(k + 1) }; for (i in 0..n) { val u = i / n.toFloat(); val z = mix(-7.5f, 6.2f, u); val w = 2.3f * sin(PI_F * (0.06f + 0.80f * u)).pow(0.7f); val lift = 2.6f * (2f * u - 1f).let { abs(it).pow(2.6f) }; for (j in 0..k) { val v = j / k.toFloat(); val a = v * PI_F / 2f; g[i][j] = p(s * w * max(0f, sin(a)).pow(0.8f), lift * v + 1.5f * v * v - 1.0f + 0.3f * v, z, s * sin(a), -cos(a), (u - 0.5f) * -0.8f, 235) } }
            for (i in 0 until n) for (j in 0 until k) if (s > 0) quad(g[i][j], g[i][j + 1], g[i + 1][j + 1], g[i + 1][j]) else quad(g[i][j], g[i + 1][j], g[i + 1][j + 1], g[i][j + 1]) }
        paint(0xA87A4C, Mat.BARK, 30); face(-1.9f, 0.55f, 5f, 1.9f, 0.55f, 5f, 1.4f, 0.75f, -5.4f, -1.4f, 0.75f, -5.4f); tube(6, floatArrayOf(0f, 0f, -0.6f, 0.22f, 0f, 15f, -0.2f, 0.12f)); tube(5, floatArrayOf(-3.6f, 3.4f, -0.7f, 0.10f, 3.6f, 3.4f, -0.7f, 0.10f)); tube(5, floatArrayOf(-2.3f, 13f, -0.6f, 0.08f, 2.3f, 13f, -0.6f, 0.08f))
        paint(0xF3E2C2, Mat.CLOTH, 30); val sails = arrayOf(floatArrayOf(3.4f, 3.5f, 2.2f, 12.9f)); for (sl in sails) for (f in 0..1) { val m = 8; val g = Array(m + 1) { IntArray(m + 1) }; for (i in 0..m) for (j in 0..m) { val u = i / m.toFloat(); val v = j / m.toFloat(); val x = mix(-1f, 1f, u) * mix(sl[0], sl[2], v); val y = mix(sl[1], sl[3], v); val b = 2.1f * sin(u * PI_F) * sin(v * PI_F).coerceAtLeast(0f).pow(0.7f); g[i][j] = p(x, y, -0.8f - b, if (f == 0) 0.35f * (0.5f - u) else -0.35f * (0.5f - u), 0f, if (f == 0) 1f else -1f, 240, if ((i / 2) % 2 == 0) 0xF6E8CC else 0xE9B36A) }
            for (i in 0 until m) for (j in 0 until m) if (f == 0) quad(g[i][j], g[i + 1][j], g[i + 1][j + 1], g[i][j + 1]) else quad(g[i][j], g[i][j + 1], g[i + 1][j + 1], g[i + 1][j]) }
        paint(WARM, Mat.GLOWS); alpha = 160; blob(0f, 2.9f, 5.6f, 0.34f, 0.45f, 0.34f, 4, 7, 0f, 1, WingNoise(1)); alpha = 0; paint(GOLDC, Mat.GOLD); tube(4, floatArrayOf(0f, 1.0f, 5.6f, 0.08f, 0f, 2.5f, 5.6f, 0.08f))
    }
    /** Ponton de bois. */
    fun pier(): Mesh = get("pier") { paint(0x8A6A4A, Mat.BARK, 26); box(-22f, 1.6f, -2.2f, 22f, 2.1f, 2.2f); for (j in 0 until 8) for (s in intArrayOf(-1, 1)) tube(5, floatArrayOf(-21f + j * 6f, -9f, s * 2f, 0.32f, -21f + j * 6f, 3.0f, s * 2f, 0.28f), 140); for (j in 0 until 4) { val x = -18f + j * 12f; paint(0x5E4834, Mat.BARK, 26); tube(5, floatArrayOf(x, 2f, 2f, 0.12f, x, 5.4f, 2f, 0.10f)); paint(WARM, Mat.GLOWS); alpha = 180; blob(x, 5.7f, 2f, 0.34f, 0.44f, 0.34f, 4, 7, 0f, 1, WingNoise(1)); alpha = 0 } }

    // ------------------------------------------------------------------ ciel
    /** Île volante, 20 m de rayon : pré bombé dessus, roche effilée dessous. */
    fun island(k: Int): Mesh = get("island$k") {
        val nz = WingNoise(20 + k); val seg = 22; val edge = { j: Int -> val a = (j % seg) * TAU_F / seg; 20f * (1f + 0.24f * nz.n(cos(a) * 1.3f + k * 7f, sin(a) * 1.3f)) }
        val ringAt = { pr: Float, y: Float, bump: Float, c: Int, m: Int, up: Float, a0: Int -> paint(c, m, if (m == Mat.GRASS) 22 else 8); IntArray(seg + 1) { j -> val a = (j % seg) * TAU_F / seg; val r = edge(j) * pr * (1f + bump * nz.n(cos(a) * 2.6f + y * 0.21f, sin(a) * 2.6f + k)); p(cos(a) * r, y + bump * 4f * nz.n(cos(a) * 3f + 5f, sin(a) * 3f + y), sin(a) * r, cos(a) * (1f - abs(up)), up, sin(a) * (1f - abs(up)), a0) } }
        fun skin(a: IntArray, b: IntArray) { for (j in 0 until seg) quad(a[j], a[j + 1], b[j + 1], b[j]) }
        val g = 0x7E9A4A; val c = run { paint(g, Mat.GRASS, 22); p(0f, 3.4f, 0f, 0f, 1f, 0f) }; val r1 = ringAt(0.45f, 2.9f, 0.05f, g, Mat.GRASS, 0.97f, 255); for (j in 0 until seg) tri(c, r1[j + 1], r1[j]); val r2 = ringAt(0.85f, 1.2f, 0.05f, g, Mat.GRASS, 0.9f, 255); skin(r1, r2); val r3 = ringAt(1f, -0.6f, 0.02f, 0x6A7E3C, Mat.GRASS, 0.5f, 220); skin(r2, r3)
        val rk = 0x9C8C7C; var pr = ringAt(0.99f, -0.8f, 0.02f, rk, Mat.ROCK, 0f, 190); for ((i, q) in arrayOf(floatArrayOf(0.90f, -5f), floatArrayOf(0.66f, -11f), floatArrayOf(0.44f, -18f), floatArrayOf(0.22f, -27f), floatArrayOf(0.05f, -37f)).withIndex()) { val r = ringAt(q[0], q[1], 0.42f, rk, Mat.ROCK, -0.35f, 200 - i * 12); skin(pr, r); pr = r }
    }
    /** Lanterne volante. */
    fun lantern(): Mesh = get("lantern") { paint(0xFFB45E, Mat.GLOWS); alpha = 110; lathe(8, floatArrayOf(0.55f, -0.9f, 0.85f, -0.2f, 0.95f, 0.5f, 0.70f, 1.1f, 0.02f, 1.3f)); alpha = 0; paint(GOLDC, Mat.GOLD); lathe(8, floatArrayOf(0.58f, -1.0f, 0.62f, -0.9f, 0.55f, -0.85f)) }
    /** La baleine des nuages, tirée de son fichier ; sa queue et ses nageoires ondulent. */
    fun whale(): Mesh = get("whale") {
        val f = WingArt.files?.raw("whale.bin")
        if (f == null) blob(0f, 0f, 0f, 1.2f, 1.1f, 4f, 6, 10, 0f, 1, WingNoise(1)) else { val b = Beast(f); val d = b.data; d.order(java.nio.ByteOrder.nativeOrder()); val q = Beast.STRIDE
            for (i in 0 until b.verts) { val o = i * q; val x = d.getShort(o) / 32767f * b.scale; val y = d.getShort(o + 2) / 32767f * b.scale; val z = d.getShort(o + 4) / 32767f * b.scale; val bl = (d.get(o + 12).toInt() and 255) / 255f; val spot = if (WingNoise(3).n(x * 2.3f, z * 1.7f + y) > 0.45f) 1.35f else 1f; val c = { a: Int, e: Int -> (mix(a.toFloat() * spot, e.toFloat(), bl)).toInt().coerceIn(0, 255) }; col = (c(0x3E, 0xC8) shl 16) or (c(0x58, 0xD2) shl 8) or c(0x8C, 0xE6); mat = Mat.PLAIN; soft = (255f * max(step01(1.0f, 6.4f, z), 0.7f * step01(1.4f, 3.8f, abs(x)))).toInt(); p(x, y, z, d.get(o + 8) / 127f, d.get(o + 9) / 127f, d.get(o + 10) / 127f, d.get(o + 13).toInt() and 255) }
            val ii = b.index.order(java.nio.ByteOrder.nativeOrder()); for (i in 0 until b.count / 3) { val g = { k: Int -> if (b.wide) ii.getInt((i * 3 + k) * 4) else ii.getShort((i * 3 + k) * 2).toInt() and 0xFFFF }; tri(g(0), g(1), g(2)) }; soft = 0 }
    }
    val SWIM = floatArrayOf(0.85f, 1.5f, 0.42f, 2f)
}
