package com.goodbrainrot.app.ui.boat

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Turbo Bateau — le décor propre aux gorges et au fjord des glaces (le lagon a le sien dans [BoatShores]). */
internal class BoatSites(private val s: BoatShores) {
    private val b = s.b
    private val tr = BoatTrack
    private fun rf() = s.rf()

    companion object {
        // couches de grès : ocre, rouge, crème, brun, de bas en haut
        private val LAYERS = floatArrayOf(
            0.50f, 0.33f, 0.25f, 0.62f, 0.40f, 0.28f, 0.74f, 0.55f, 0.39f, 0.64f, 0.38f, 0.26f, 0.80f, 0.64f, 0.47f,
            0.70f, 0.45f, 0.31f, 0.58f, 0.34f, 0.24f, 0.76f, 0.54f, 0.37f, 0.84f, 0.70f, 0.53f, 0.68f, 0.45f, 0.31f
        )
        fun strata(x: Float, y: Float, z: Float, out: FloatArray) {
            val wob = (BoatTrack.noise(x * 0.05f, z * 0.05f) - 0.5f) * 2.6f + (BoatTrack.noise(x * 0.4f, z * 0.4f) - 0.5f) * 0.5f
            val v = max(0f, (y + wob + 2f) * 0.86f); val n = LAYERS.size / 3
            val i = v.toInt(); val f = ((v - i) * 3f - 1f).coerceIn(0f, 1f)
            val a = (i % n) * 3; val c = ((i + 1) % n) * 3
            val dark = if (y < 0.5f) 0.62f else 1f                          // pied mouillé
            for (k in 0 until 3) out[k] = (LAYERS[a + k] + (LAYERS[c + k] - LAYERS[a + k]) * f) * dark
        }
    }

    private val col = FloatArray(3)

    // ------------------------------------------------------------------ les gorges
    private val wallE = floatArrayOf(0.0f, 0.25f, 0.55f, 0.95f, 2.0f, 2.2f, 2.5f, 3.6f, 3.8f, 4.1f, 5.2f, 6.6f)
    private val wallY = floatArrayOf(-1.5f, 0.9f, 2.2f, 3.3f, 3.8f, 5.4f, 6.7f, 7.2f, 8.8f, 10.0f, 10.5f, 0f)

    fun canyon() {
        for (sd in 0..1) {
            s.cliffFace(sd, BoatTrack.CANYON, wallE, wallY)
            // éboulis au pied, sur le haut-fond
            s.along(sd, BoatTrack.CANYON, 10f) { i -> val r = 0.6f + 1.0f * rf(); if (s.at(i, sd, r * 0.95f)) { s.h = -0.1f; rock(r) } }
            // sapins et buissons accrochés aux gradins, puis sur le plateau
            s.along(sd, BoatTrack.CANYON, 13f) { i -> if (s.at(i, sd, 1.5f)) { s.h = 3.5f; shrub(0.45f + 0.35f * rf()) } }
            s.along(sd, BoatTrack.CANYON, 9f) { i -> if (s.at(i, sd, 5.3f + 1.2f * rf())) { s.h = max(s.h, 9.6f); pine(2.6f + 2.4f * rf(), 0f) } }
            s.along(sd, BoatTrack.CANYON, 8f) { i -> if (s.at(i, sd, 8f + 6f * rf())) pine(3.2f + 2.8f * rf(), 0f) }
        }
        fall(1, 86f, 3.4f); fall(0, 236f, 2.6f); fall(1, 238f, 2.0f); fall(0, 452f, 3.0f); fall(1, 610f, 2.4f)
        bridge(150f); bridge(520f)
        mill(1, 14f)
        for (m in floatArrayOf(6f, 24f)) if (s.at(tr.at(m), 0, 8f)) cabin(atan2(tr.px[tr.at(m)] - s.x, tr.pz[tr.at(m)] - s.z), 0.62f, 0.34f, 0.22f, 0.32f, 0.42f, 0.34f)
        mesas()
    }

    private fun rock(r: Float) {
        s.anchor(0f); strata(s.x, 2f + 3f * rf(), s.z, col); val k = 0.80f + 0.2f * rf()
        b.crag(s.x, s.h + r * 0.35f, s.z, r * 1.25f, r * 0.85f, r, 9, rf() * 40f, col[0] * k, col[1] * k, col[2] * k, col[0] * 0.55f, col[1] * 0.55f, col[2] * 0.55f, -0.25f)
    }

    private fun shrub(r: Float) {
        s.anchor(2f); val g = 0.85f + 0.3f * rf()
        b.ball(s.x, s.h + r * 0.4f, s.z, r, r * 0.75f, r, 8, 0.36f * g, 0.40f * g, 0.18f * g, 0.22f, rf() * 30f, 0.24f * g, 0.27f * g, 0.13f * g, -0.1f)
    }

    /** Sapin : jupes superposées aux bords irréguliers ; [snow] : part de neige sur le dessus. */
    fun pine(hgt: Float, snow: Float) {
        s.anchor(2f)
        val x = s.x; val z = s.z; val y = s.h - 0.2f; val g = 0.82f + 0.32f * rf(); val t = 0.22f * hgt
        b.cyl(x, y, z, x, y + t + 0.3f, z, 0.05f * hgt, 0.04f * hgt, 6, 0.36f, 0.25f, 0.18f, false)
        val tiers = 4; val n = 9; val spin = rf() * 6f
        for (k in 0 until tiers) {
            val y0 = y + t + (hgt - t) * k * 0.21f; val y1 = y0 + (hgt - t) * 0.40f; val r = hgt * (0.30f - 0.055f * k)
            for (q in 0 until n) {
                val a0 = spin + k * 0.4f + q * 6.2832f / n; val a1 = a0 + 6.2832f / n; val am = (a0 + a1) / 2f
                val r1 = r * (0.86f + 0.24f * BoatTrack.noise(q * 1.7f + k * 5f, spin)); val dip = 0.05f * hgt
                val gr = 0.17f * g; val gg = 0.31f * g; val gb = 0.20f * g
                // dessus de la jupe (neige ou vert), puis dessous sombre
                val w = snow * (0.55f + 0.45f * BoatTrack.noise(q * 2.3f, k * 3f + spin))
                val cr = gr + (0.90f - gr) * w; val cg = gg + (0.94f - gg) * w; val cb = gb + (0.99f - gb) * w
                val ex = x + cos(am) * r1; val ez = z + sin(am) * r1; val ey = y0 - dip
                val lx = x + cos(a0) * r1 * 0.72f; val lz = z + sin(a0) * r1 * 0.72f; val rx = x + cos(a1) * r1 * 0.72f; val rz = z + sin(a1) * r1 * 0.72f
                b.tri(x, y1, z, lx, y0 + dip * 0.4f, lz, ex, ey, ez, cr, cg, cb); b.tri(x, y1, z, ex, ey, ez, rx, y0 + dip * 0.4f, rz, cr * 0.94f, cg * 0.94f, cb * 0.96f)
                b.tri(x, y0 + dip * 1.6f, z, lx, y0 + dip * 0.4f, lz, ex, ey, ez, gr * 0.5f, gg * 0.5f, gb * 0.55f); b.tri(x, y0 + dip * 1.6f, z, ex, ey, ez, rx, y0 + dip * 0.4f, rz, gr * 0.5f, gg * 0.5f, gb * 0.55f)
            }
        }
    }

    /** Cascade : un rideau d'eau du haut de la paroi jusqu'à la rivière, bouillon d'écume et rochers au pied. */
    private fun fall(sd: Int, m: Float, half: Float) {
        val n = 7; val ys = floatArrayOf(10.9f, 10.6f, 8.6f, 5.5f, 2.6f, 0.2f, -0.6f); val es = floatArrayOf(6.2f, 4.6f, 3.0f, 1.9f, 0.55f, -0.25f, -0.5f)
        val px = Array(ys.size) { FloatArray(n + 1) }; val pz = Array(ys.size) { FloatArray(n + 1) }
        for (r in ys.indices) for (q in 0..n) {
            val w = half * (0.72f + 0.28f * r / ys.size); s.at(tr.at(m + (q / n.toFloat() * 2f - 1f) * w), sd, es[r] - 0.25f * sin(PI.toFloat() * q / n)); px[r][q] = s.x; pz[r][q] = s.z
        }
        s.at(tr.at(m), sd, 0f)
        val nx = tr.px[tr.at(m)] - s.x; val nz = tr.pz[tr.at(m)] - s.z; val l = sqrt(nx * nx + nz * nz)
        b.ax = 0f; b.az = 0f; b.flag = 3f
        for (r in 0 until ys.size - 1) for (q in 0 until n) {
            fun v(a: Int, c: Int) = b.v(px[a][c], ys[a], pz[a][c], nx / l * 0.8f, 0.6f, nz / l * 0.8f, 0.48f, 0.72f, 0.72f)
            v(r, q); v(r + 1, q); v(r + 1, q + 1); v(r, q); v(r + 1, q + 1); v(r, q + 1)
        }
        for (k in 0 until 12) {
            val a = -1f + 2f * k / 11f
            if (s.at(tr.at(m + a * half * 1.15f), sd, -0.55f - 0.5f * rf())) { s.anchor(0f); val r = 0.32f + 0.32f * rf(); b.ball(s.x, 0.12f, s.z, r * 1.2f, r * 0.75f, r * 1.2f, 7, 0.95f, 0.97f, 0.97f, 0.25f, rf() * 20f) }
        }
        for (e in -1..1 step 2) if (s.at(tr.at(m + e * (half + 0.7f)), sd, 0.7f)) { s.h = 0f; rock(1.1f + 0.4f * rf()) }
    }

    /** Pont de corde au-dessus de la rivière, d'un bord à l'autre du plateau. */
    private fun bridge(m: Float) {
        val i = tr.at(m)
        s.at(i, 0, 3.7f); val x0 = s.x; val z0 = s.z; s.at(i, 1, 3.7f); val x1 = s.x; val z1 = s.z
        val dx = x1 - x0; val dz = z1 - z0; val l = sqrt(dx * dx + dz * dz); val ux = dx / l; val uz = dz / l; val yaw = atan2(ux, uz)
        s.anchor(0f); val n = 34; val top = 9.6f; val sag = 2.1f
        fun y(t: Float) = top - sag * 4f * t * (1f - t)
        for (k in 0 until n) {
            val t = (k + 0.5f) / n; val w = 0.82f + 0.2f * rf()
            b.box(x0 + dx * t, y(t), z0 + dz * t, 0.95f, 0.06f, l / n * 0.42f, yaw + 0.03f * (rf() - 0.5f), 0.56f * w, 0.38f * w, 0.23f * w)
        }
        for (e in -1..1 step 2) {
            val ox = -uz * e * 0.95f; val oz = ux * e * 0.95f
            for (k in 0 until 16) {
                val t0 = k / 16f; val t1 = (k + 1) / 16f
                b.cyl(x0 + dx * t0 + ox, y(t0) + 1.0f, z0 + dz * t0 + oz, x0 + dx * t1 + ox, y(t1) + 1.0f, z0 + dz * t1 + oz, 0.05f, 0.05f, 5, 0.80f, 0.66f, 0.44f, false)
                b.cyl(x0 + dx * t0 + ox, y(t0), z0 + dz * t0 + oz, x0 + dx * t0 + ox, y(t0) + 1.0f, z0 + dz * t0 + oz, 0.03f, 0.03f, 4, 0.80f, 0.66f, 0.44f, false)
            }
            for (q in 0..1) b.cyl(x0 + dx * q + ox, 8.2f, z0 + dz * q + oz, x0 + dx * q + ox, 11.4f, z0 + dz * q + oz, 0.17f, 0.14f, 7, 0.44f, 0.30f, 0.20f)
        }
        // fanions
        val flag = floatArrayOf(0.84f, 0.30f, 0.20f, 0.94f, 0.86f, 0.70f, 0.20f, 0.50f, 0.48f)
        for (k in 1 until 16) { val t = k / 16f; val c = (k % 3) * 3; val ox = -uz * -0.98f; val oz = ux * -0.98f; val yy = y(t) + 0.95f
            b.tri(x0 + dx * (t - 0.018f) + ox, yy, z0 + dz * (t - 0.018f) + oz, x0 + dx * (t + 0.018f) + ox, yy, z0 + dz * (t + 0.018f) + oz, x0 + dx * t + ox, yy - 0.75f, z0 + dz * t + oz, flag[c], flag[c + 1], flag[c + 2]) }
    }

    fun cabin(yaw: Float, r: Float, g: Float, bl: Float, tr0: Float, tg: Float, tb: Float, snow: Boolean = false) {
        s.anchor(0f); val x = s.x; val z = s.z; val y = s.h - 0.15f; val c = cos(yaw); val si = sin(yaw)
        for (k in 0 until 6) { val w = if (k % 2 == 0) 1f else 0.88f; b.box(x, y + 0.28f + 0.42f * k, z, 1.75f, 0.215f, 1.45f, yaw, r * w, g * w, bl * w) }
        b.box(x + si * 1.47f - c * 0.6f, y + 1.0f, z + c * 1.47f + si * 0.6f, 0.42f, 0.85f, 0.04f, yaw, 0.92f, 0.86f, 0.74f)
        b.box(x + si * 1.47f + c * 0.75f, y + 1.35f, z + c * 1.47f - si * 0.75f, 0.46f, 0.38f, 0.04f, yaw, 0.95f, 0.90f, 0.78f)
        b.box(x + si * 1.50f + c * 0.75f, y + 1.35f, z + c * 1.50f - si * 0.75f, 0.36f, 0.28f, 0.03f, yaw, 1.0f, 0.78f, 0.40f)
        val y0 = y + 2.45f; val y1 = y + 4.0f; val ex = c * 2.15f; val ez = -si * 2.15f; val fx = si * 1.85f; val fz = c * 1.85f
        for (q in 0..1) { val o = if (q == 1) 0.20f else 0f; if (q == 1 && !snow) continue
            val cr = if (q == 1) 0.95f else tr0; val cg = if (q == 1) 0.97f else tg; val cb = if (q == 1) 1f else tb
            b.quad(x - ex - fx, y0 + o, z - ez - fz, x - ex + fx, y0 + o, z - ez + fz, x + fx, y1 + o, z + fz, x - fx, y1 + o, z - fz, cr, cg, cb)
            b.quad(x + ex + fx, y0 + o, z + ez + fz, x + ex - fx, y0 + o, z + ez - fz, x - fx, y1 + o, z - fz, x + fx, y1 + o, z + fz, cr, cg, cb)
            if (q == 1) for (e in -1..1 step 2) { val gx = fx * e; val gz = fz * e
                b.quad(x - ex + gx, y0, z - ez + gz, x - ex + gx, y0 + o, z - ez + gz, x + gx, y1 + o, z + gz, x + gx, y1, z + gz, 0.86f, 0.90f, 0.97f); b.quad(x + ex + gx, y0, z + ez + gz, x + ex + gx, y0 + o, z + ez + gz, x + gx, y1 + o, z + gz, x + gx, y1, z + gz, 0.86f, 0.90f, 0.97f) } }
        for (e in -1..1 step 2) { val gx = si * 1.45f * e; val gz = c * 1.45f * e
            b.tri(x - c * 1.75f + gx, y0 - 0.02f, z + si * 1.75f + gz, x + c * 1.75f + gx, y0 - 0.02f, z - si * 1.75f + gz, x + gx, y1 - 0.24f, z + gz, r * 0.94f, g * 0.94f, bl * 0.94f) }
        b.box(x - c * 0.9f, y + 3.9f, z + si * 0.9f, 0.24f, 0.65f, 0.24f, yaw, 0.52f, 0.42f, 0.38f)
    }

    /** Moulin au bord de la rivière : cabane et roue à aubes. */
    private fun mill(sd: Int, m: Float) {
        val i = tr.at(m)
        if (!s.at(i, sd, 3.0f)) return
        val yaw = atan2(tr.tx[i], tr.tz[i]); s.h = 0.4f
        val px = s.x; val pz = s.z
        s.at(i, sd, 0.75f); val x = s.x; val z = s.z; val fx = tr.tx[i]; val fz = tr.tz[i]; val rx = -tr.tz[i]; val rz = tr.tx[i]; s.anchor(0f)
        for (k in 0 until 14) {
            val a = k * 6.2832f / 14f; val a1 = (k + 1) * 6.2832f / 14f; val c = cos(a) * 2.3f; val si = sin(a) * 2.3f
            for (e in -1..1 step 2) { val ox = rx * 0.45f * e; val oz = rz * 0.45f * e
                b.cyl(x + ox, 2.0f, z + oz, x + fx * c + ox, 2.0f + si, z + fz * c + oz, 0.055f, 0.055f, 5, 0.50f, 0.34f, 0.21f, false)
                b.cyl(x + fx * c + ox, 2.0f + si, z + fz * c + oz, x + fx * cos(a1) * 2.3f + ox, 2.0f + sin(a1) * 2.3f, z + fz * cos(a1) * 2.3f + oz, 0.085f, 0.085f, 5, 0.58f, 0.40f, 0.25f, false) }
            b.box(x + fx * c * 0.98f, 2.0f + si * 0.98f, z + fz * c * 0.98f, 0.50f, 0.05f + 0.22f * abs(sin(a)), 0.05f + 0.22f * abs(cos(a)), yaw, 0.64f, 0.46f, 0.29f)
        }
        s.x = px + rx * (if (sd == 1) 1f else -1f) * 0.4f; s.z = pz + rz * (if (sd == 1) 1f else -1f) * 0.4f
        cabin(yaw - (if (sd == 1) 1f else -1f) * PI.toFloat() / 2f, 0.72f, 0.60f, 0.46f, 0.50f, 0.22f, 0.15f)
    }

    /** Buttes au loin, hors de la carte : elles dépassent du plateau. */
    private fun mesas() {
        val cx = tr.mapX0 + tr.mapSize / 2f; val cz = tr.mapZ0 + tr.mapSize / 2f
        for (k in 0 until 15) {
            val a = k * 6.2832f / 15f + 0.25f * rf(); val d = tr.mapSize * 0.52f + 60f + 170f * rf(); val r = 22f + 30f * rf(); val hh = 34f + 44f * rf()
            val x = cx + cos(a) * d; val z = cz + sin(a) * d; val n = 26; val rows = floatArrayOf(0f, 0.25f, 0.42f, 0.44f, 0.70f, 0.73f, 0.97f, 1f); val rad = floatArrayOf(1.55f, 1.22f, 1.10f, 1.0f, 0.95f, 0.86f, 0.82f, 0.70f)
            s.anchor(0f)
            fun v(q: Int, w: Int) { val an = (w % n) * 6.2832f / n; val nn = 1f + 0.34f * (BoatTrack.noise(cos(an) * 2.2f + k * 7f, sin(an) * 2.2f) - 0.5f) * 2f; val rr = r * rad[q] * nn; val y = rows[q] * hh
                strata(x * 0.1f, y * 0.35f, z * 0.1f, col); b.v(x + cos(an) * rr, y, z + sin(an) * rr, cos(an) * 0.92f, 0.38f, sin(an) * 0.92f, col[0], col[1], col[2]) }
            for (q in 0 until rows.size - 1) for (w in 0 until n) { v(q, w); v(q, w + 1); v(q + 1, w + 1); v(q, w); v(q + 1, w + 1); v(q + 1, w) }
            for (w in 0 until n) { v(rows.size - 1, w); v(rows.size - 1, w + 1); b.v(x, hh * 1.01f, z, 0f, 1f, 0f, 0.62f, 0.50f, 0.28f) }
        }
    }

    // ------------------------------------------------------------------ le fjord des glaces
    private val iceE = floatArrayOf(0.0f, 0.10f, 0.30f, 0.45f, 0.75f, 1.5f, 3.6f)
    private val iceY = floatArrayOf(-1.7f, 0.55f, 1.5f, 2.4f, 2.95f, 3.2f, 0f)

    fun ice() {
        for (sd in 0..1) {
            s.cliffFace(sd, BoatTrack.ICE, iceE, iceY)
            s.along(sd, BoatTrack.SNOW, 7f) { i -> if (s.at(i, sd, 6f + 7f * rf()) && s.h > 0.9f) pine(3.4f + 2.8f * rf(), 0.8f) }
            s.along(sd, BoatTrack.SNOW, 9f) { i -> val r = 0.6f + 0.7f * rf(); if (s.at(i, sd, 1.1f + rf())) snowRock(r) }
            s.along(sd, BoatTrack.ICE, 21f) { i -> if (s.at(i, sd, 7f + 3f * rf())) berg(s.x, s.h - 0.8f, s.z, 2.4f + 2.2f * rf(), false) }
            s.along(sd, BoatTrack.ICE, 5.5f) { i -> if (s.at(i, sd, -0.4f + 0.5f * rf())) floe(0.7f + 0.8f * rf()) }
        }
        // village de pêcheurs sur la rive du départ
        var k = 0
        for (m in floatArrayOf(-26f, -8f, 10f, 27f, 43f)) {
            val i = tr.at(tr.length + m); val sd = if (k % 2 == 0) 0 else 1
            for (sd2 in intArrayOf(sd, 1 - sd)) if (s.at(i, sd2, 7.5f + 2f * rf())) { val c = CAB[(k + sd2) % 4]; cabin(atan2(tr.px[i] - s.x, tr.pz[i] - s.z), c[0], c[1], c[2], 0.30f, 0.32f, 0.38f, true) }
            k++
        }
        // icebergs au large, à l'écart du chenal
        val rnd = s.rnd; var n = 0; var tries = 0
        while (n < 26 && tries++ < 900) {
            val x = tr.mapX0 + rnd.nextFloat() * tr.mapSize; val z = tr.mapZ0 + rnd.nextFloat() * tr.mapSize
            if (tr.edgeAt(x, z) < 15f || tr.groundAt(x, z) > 0.2f) continue
            berg(x, -0.9f, z, 4f + 6f * rnd.nextFloat(), true); n++
        }
        ridges()
    }

    private val CAB = arrayOf(floatArrayOf(0.62f, 0.16f, 0.12f), floatArrayOf(0.70f, 0.52f, 0.28f), floatArrayOf(0.62f, 0.16f, 0.12f), floatArrayOf(0.24f, 0.36f, 0.42f))

    private fun snowRock(r: Float) {
        s.anchor(0f); val k = 0.8f + 0.25f * rf()
        b.crag(s.x, s.h + r * 0.3f, s.z, r * 1.25f, r * 0.9f, r, 9, rf() * 40f, 0.92f, 0.95f, 1f, 0.36f * k, 0.37f * k, 0.42f * k, 0.42f)
    }

    /** Iceberg à facettes : arêtes franches, flancs bleutés, dessus neigeux. */
    private fun berg(x: Float, y: Float, z: Float, r: Float, blue: Boolean) {
        s.anchor(0f); val n = 9; val rows = 5; val sd = rf() * 50f; val lx = (rf() - 0.5f) * 0.9f; val lz = (rf() - 0.5f) * 0.9f; val tall = 0.8f + 0.9f * rf()
        fun p(q: Int, w: Int, o: FloatArray) {
            val t = q / (rows - 1f); val an = (w % n) * 6.2832f / n + q * 0.33f; val rr = r * (1f - 0.72f * t * t) * (0.72f + 0.6f * BoatTrack.noise(cos(an) * 1.7f + sd, sin(an) * 1.7f + q * 0.7f))
            o[0] = x + cos(an) * rr + lx * t * r; o[1] = y + r * tall * t * (0.75f + 0.5f * BoatTrack.noise(cos(an) + sd, sin(an) + 9f)); o[2] = z + sin(an) * rr + lz * t * r
        }
        val a = FloatArray(3); val c = FloatArray(3); val d = FloatArray(3); val e = FloatArray(3)
        for (q in 0 until rows) for (w in 0 until n) {
            p(q, w, a); p(q, w + 1, c)
            if (q == rows - 1) { d[0] = x + lx * r; d[1] = y + r * tall * 1.08f; d[2] = z + lz * r; b.tri(a[0], a[1], a[2], d[0], d[1], d[2], c[0], c[1], c[2], 0.93f, 0.96f, 1f); continue }
            p(q + 1, w + 1, d); p(q + 1, w, e)
            val t = (q + 0.4f * rf()) / rows; val k = if (blue) 1f else 0.6f
            val cr = 0.93f - 0.50f * k * (1f - t); val cg = 0.96f - 0.24f * k * (1f - t); val cb = 1f - 0.10f * k * (1f - t)
            b.tri(a[0], a[1], a[2], d[0], d[1], d[2], c[0], c[1], c[2], cr, cg, cb); b.tri(a[0], a[1], a[2], e[0], e[1], e[2], d[0], d[1], d[2], cr * 0.97f, cg * 0.98f, cb)
        }
    }

    /** Plaque de glace qui flotte (elle suit la houle). */
    private fun floe(r: Float) {
        s.anchor(1f); val n = 7; val sp = rf() * 6f; val px = FloatArray(n) { val a = sp + it * 6.2832f / n; s.x + cos(a) * r * (0.75f + 0.4f * rf()) }; val pz = FloatArray(n) { val a = sp + it * 6.2832f / n; s.z + sin(a) * r * (0.75f + 0.4f * rf()) }
        for (k in 0 until n) { val j = (k + 1) % n
            b.tri(s.x, 0.30f, s.z, px[j], 0.24f, pz[j], px[k], 0.24f, pz[k], 0.95f, 0.97f, 1f)
            b.quad(px[k], 0.24f, pz[k], px[j], 0.24f, pz[j], px[j], -0.3f, pz[j], px[k], -0.3f, pz[k], 0.46f, 0.74f, 0.86f) }
    }

    /** Chaînes de montagnes enneigées, sur trois plans de plus en plus pâles. */
    private fun ridges() {
        val cx = tr.mapX0 + tr.mapSize / 2f; val cz = tr.mapZ0 + tr.mapSize / 2f; s.anchor(0f)
        for (layer in 0..1) {
            val d0 = tr.mapSize * 0.55f + 90f + 190f * layer; val n = 150; val rows = 7; val hh = 62f + 60f * layer
            fun p(w: Int, q: Int, o: FloatArray) {
                val an = (w % n) * 6.2832f / n; val nx = cos(an); val nz = sin(an); val t = q / (rows - 1f)
                val big = BoatTrack.noise(nx * 3.1f + layer * 9f + 20f, nz * 3.1f); val peak = 1f - abs(BoatTrack.noise(nx * 8f + 5f, nz * 8f + layer * 4f) - 0.5f) * 2f
                val top = hh * (0.25f + 0.95f * big * peak + 0.2f * BoatTrack.noise(nx * 24f, nz * 24f))
                val y = -4f + (top + 4f) * t; val d = d0 + 80f * t * (0.8f + 0.5f * BoatTrack.noise(nx * 14f + q * 0.9f, nz * 14f)) + 18f * (BoatTrack.noise(nx * 30f, nz * 30f + q) - 0.5f)
                o[0] = cx + nx * d; o[1] = y + (if (q in 1 until rows - 1) 7f * (BoatTrack.noise(nx * 40f + q * 3f, nz * 40f) - 0.5f) else 0f); o[2] = cz + nz * d
            }
            val a = FloatArray(3); val c = FloatArray(3); val d = FloatArray(3); val e = FloatArray(3)
            for (w in 0 until n) for (q in 0 until rows - 1) {
                p(w, q, a); p(w + 1, q, c); p(w + 1, q + 1, d); p(w, q + 1, e)
                val y = (a[1] + d[1]) / 2f; val sn = ((y - 10f) / 26f + 0.7f * (BoatTrack.noise(w * 0.7f, q * 1.3f) - 0.5f)).coerceIn(0f, 1f)
                val r = 0.30f + 0.62f * sn; val g = 0.32f + 0.62f * sn; val bl = 0.40f + 0.58f * sn
                b.tri(a[0], a[1], a[2], d[0], d[1], d[2], c[0], c[1], c[2], r, g, bl); b.tri(a[0], a[1], a[2], e[0], e[1], e[2], d[0], d[1], d[2], r * 0.96f, g * 0.96f, bl * 0.98f)
            }
        }
    }
}
