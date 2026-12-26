package com.goodbrainrot.app.ui.boat

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Turbo Bateau — l'île du volcan : orgues de basalte, coulées de lave qui entrent dans la mer en fumant, un tunnel de lave,
 * et le volcan au cœur du circuit. La lave est toujours derrière la ligne d'eau : les bateaux n'y vont jamais.
 */
internal class BoatLava(private val s: BoatShores) {
    private val b = s.b
    private val tr = BoatTrack
    private fun rf() = s.rf()
    private val col = FloatArray(3)

    companion object {
        /** Le volcan : centre, rayon du pied, hauteur, rayon du cratère. */
        const val VX = 72f; const val VZ = 246f; const val VR = 82f; const val VH = 54f; const val CR = 9f
        /** Le tunnel (m depuis le départ). */
        const val T0 = 642f; const val T1 = 692f
        /** Hauteur de la voûte. */
        const val ROOF = 9.4f
        /** Chutes de lave dans la mer : rive (0 gauche, 1 droite), mètre, demi-largeur, hauteur. */
        val FALLS = floatArrayOf(1f, 451f, 5.2f, 9.0f, 0f, 304f, 3.8f, 7.6f, 1f, 738f, 4.2f, 8.2f)
        /** Le bord du cratère est ébréché de ce côté : le lac s'y voit depuis le départ. */
        private const val NOTCH = -1.86f

        /** Lumière d'une chute, au bord de l'eau comme au large. */
        fun fallGlow(sd: Int, m: Float, e: Float): Float {
            var g = 0f; var k = 0
            while (k < FALLS.size) { if (FALLS[k].toInt() == sd) { val u = (m - FALLS[k + 1]) / (FALLS[k + 2] + 3.5f); g = max(g, kotlin.math.exp(-u * u) * (if (e < 0f) kotlin.math.exp(e / 7f) else 1f - smooth(3f, 8f, e))) }; k += 4 }
            return g
        }

        /** Crête (1) ou ravin (0) : un bruit replié, qui donne des arêtes vives. */
        private fun crest(x: Float, y: Float): Float = 1f - abs(2f * BoatTrack.noise(x, y) - 1f)

        private fun smooth(a: Float, b: Float, v: Float): Float { val t = ((v - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

        /** Hauteur du cône à [d] mètres du centre, dans la direction [a]. */
        fun cone(d: Float, a: Float): Float {
            val t = (1f - d / VR).coerceIn(0f, 1f); val ca = cos(a); val sa = sin(a)
            val gully = ridge(d, a) * 11f - 5f + (BoatTrack.noise(ca * 14f, sa * 14f + t * 3f) - 0.5f) * 3f
            // un bord de cratère ébréché : des dents, un flanc plus bas
            var off = a - NOTCH; if (off > PI) off -= 2f * PI.toFloat(); if (off < -PI) off += 2f * PI.toFloat()
            val rim = (0.26f * (BoatTrack.noise(ca * 1.7f + 7f, sa * 1.7f) - 0.5f) + 0.17f * (BoatTrack.noise(ca * 6.5f, sa * 6.5f + 3f) - 0.5f) - 0.17f * kotlin.math.exp(-(off / 0.34f) * (off / 0.34f))) * smooth(0.55f, 0.90f, t)
            val y = VH * (1f + rim) * (0.30f * t + 0.70f * t.pow(2.1f)) + gully * smooth(0f, 0.25f, t) * (1f - 0.75f * smooth(0.72f, 0.92f, t))
            return if (d < CR) y - 6f * (1f - (d / CR) * (d / CR)) else y
        }

        /** Arêtes et ravins du cône, 0..1 : deux échelles, qui descendent en se séparant. */
        fun ridge(d: Float, a: Float): Float { val t = d / VR; val ca = cos(a); val sa = sin(a); return 0.66f * crest(ca * 4.6f + 30f, sa * 4.6f + t * 0.9f) + 0.34f * crest(ca * 10.5f, sa * 10.5f + 9f + t * 1.6f) }

        /** Rougeoiement de la lave en un point de l'eau ou du rivage, 0..1 (pour éclairer les bateaux). */
        fun glowAt(x: Float, z: Float): Float = if (BoatTrack.course.look.lava) BoatTrack.coralAt(x, z) else 0f
    }

    fun build() {
        for (sd in 0..1) { columns(sd); lava(sd); ash(sd) }
        for (m in floatArrayOf(649f, 661f, 674f, 685f)) for (sd in 0..1) spill(sd, m + sd * 5f - 2f, 1.5f + 1.3f * rf(), 5.2f + 2.6f * rf())
        var k = 0; while (k < FALLS.size) { fall(FALLS[k].toInt(), FALLS[k + 1], FALLS[k + 2], FALLS[k + 3]); k += 4 }
        tunnel(); gutter(1); volcano(); smoke(); stacks()
    }

    private fun basalt(k: Float) { val w = k * (0.86f + 0.28f * rf()); col[0] = 0.235f * w; col[1] = 0.225f * w; col[2] = 0.265f * w }

    // ------------------------------------------------------------------ orgues de basalte
    /** Des colonnes à six pans, serrées, en gradins : basses au bord de l'eau, hautes derrière. */
    private fun columns(sd: Int) {
        val side = if (sd == 0) -1f else 1f; val step = 0.96f; var m = 0f; var k = 0
        while (m < tr.length) {
            val i = tr.at(m)
            if (tr.kind[sd][i] == BoatTrack.BASALT) {
                val near = min(run(sd, i, 1), run(sd, i, -1)); val grow = smooth(0f, 9f, near)
                val inside = m > T0 - 4f && m < T1 + 4f
                // (à l'extérieur des virages, les colonnes s'écartent : elles grossissent d'autant)
                s.at(i, sd, 2f); val ax = s.x; val az = s.z; s.at(tr.at(m + 4f), sd, 2f); val size = (kotlin.math.hypot(s.x - ax, s.z - az) / 4f * 0.605f).coerceIn(0.46f, 0.92f)
                for (r in 0 until (if (inside) (if (sd == 1) 0 else 2) else 5)) {
                    val e = 0.78f + r * 0.98f; if (!s.at(tr.at(m + (if (r % 2 == 0) 0f else step * 0.5f)), sd, e)) continue
                    val big = BoatTrack.noise(m * 0.055f + sd * 40f, 3f); val mid = BoatTrack.noise(m * 0.24f, r * 0.7f + sd * 9f)
                    var y = (0.45f + r * (0.55f + 1.35f * big) + 1.3f * (mid - 0.4f) * (0.4f + 0.3f * r)) * (0.30f + 0.70f * grow)
                    // autour d'une chute, les colonnes montent jusqu'à sa lèvre ; devant elle, la place est à la lave
                    var q = 0; var under = false
                    while (q < FALLS.size) {
                        if (FALLS[q].toInt() == sd) { val o = abs(m - FALLS[q + 1]); val lip = FALLS[q + 3] - 0.25f - 1.5f * (1f - r / 4f) - 1.0f * mid; if (o < FALLS[q + 2] * 0.85f && r < 3) under = true; y += max(0f, lip - y) * (1f - smooth(FALLS[q + 2] + 1.5f, FALLS[q + 2] + 9f, o)) }
                        q += 4
                    }
                    if (under) continue
                    y = max(0.35f, (y / 0.42f).toInt() * 0.42f + 0.14f * rf())
                    hex(s.x, s.z, max(y, if (r >= 3) s.h + 0.1f else 0f), size, -tr.tz[i] * side, tr.tx[i] * side)
                }
            }
            m += step; k++
        }
        // blocs tombés au pied
        s.along(sd, BoatTrack.BASALT, 15f) { i -> val r = 0.5f + 0.5f * rf(); if (s.at(i, sd, r * 0.9f)) { s.h = -0.15f; rock(r) } }
    }

    /** Mètres restants du même rivage dans un sens (plafonné). */
    private fun run(sd: Int, i: Int, dir: Int): Float { val k = tr.kind[sd][i]; for (q in 0 until 24) if (tr.kind[sd][(i + dir * q + tr.n) % tr.n] != k) return q * BoatTrack.STEP; return 12f }

    private fun hex(x: Float, z: Float, y: Float, r: Float, ix: Float, iz: Float) {
        basalt(1f); val a0 = 0.35f + 0.10f * rf(); val cr = col[0]; val cg = col[1]; val cb = col[2]; val hot = BoatTrack.coralAt(x, z)
        val lift = 0.55f + 0.10f * rf(); s.anchor(0f); b.flag = 0f
        for (q in 0 until 6) {
            val a = a0 + q * PI.toFloat() / 3f; val c = a + PI.toFloat() / 3f; val mx = cos((a + c) / 2f); val mz = sin((a + c) / 2f)
            val x0 = x + cos(a) * r; val z0 = z + sin(a) * r; val x1 = x + cos(c) * r; val z1 = z + sin(c) * r
            if (mx * ix + mz * iz < 0.55f) {
                fun v(px: Float, py: Float, pz: Float, w: Float, g: Float) = b.v(px, py, pz, mx, 0f, mz, cr * w + 0.55f * g, cg * w + 0.17f * g, cb * w + 0.03f * g)
                val g0 = hot * 0.75f; val g1 = hot * 0.28f
                v(x0, -1.2f, z0, 0.55f, g0); v(x1, -1.2f, z1, 0.55f, g0); v(x1, y, z1, 1.04f, g1); v(x0, -1.2f, z0, 0.55f, g0); v(x1, y, z1, 1.04f, g1); v(x0, y, z0, 1.04f, g1)
            }
            // le dessus, plus clair (cendre et lichen)
            b.v(x, y + 0.05f, z, 0f, 1f, 0f, cr + 0.16f * lift, cg + 0.155f * lift, cb + 0.13f * lift); b.v(x0, y, z0, mx * 0.3f, 0.95f, mz * 0.3f, cr + 0.12f * lift, cg + 0.115f * lift, cb + 0.09f * lift); b.v(x1, y, z1, mx * 0.3f, 0.95f, mz * 0.3f, cr + 0.12f * lift, cg + 0.115f * lift, cb + 0.09f * lift)
        }
    }

    private fun rock(r: Float) { s.anchor(0f); basalt(1f); val g = 0.4f * BoatTrack.coralAt(s.x, s.z); b.crag(s.x, s.h + r * 0.35f, s.z, r * 1.2f, r * 0.85f, r, 8, rf() * 40f, col[0] * 1.15f + 0.3f * g, col[1] * 1.12f + 0.08f * g, col[2] * 1.05f, col[0] * 0.6f + 0.6f * g, col[1] * 0.6f + 0.18f * g, col[2] * 0.6f, -0.1f, 0f) }

    // ------------------------------------------------------------------ les coulées
    private val le = floatArrayOf(-0.35f, 0.02f, 0.45f, 1.2f, 2.4f, 4.2f, 6.5f, 9.5f, 13.5f, 18f)

    /** La lave qui descend jusqu'à l'eau : un front bombé en lobes, puis la coulée qui remonte vers l'intérieur. */
    private fun lava(sd: Int) {
        var i0 = 0; val step = 2; val nr = le.size
        while (i0 < tr.n) {
            if (tr.kind[sd][i0] != BoatTrack.LAVA) { i0++; continue }
            var i1 = i0; while (i1 < tr.n && tr.kind[sd][i1] == BoatTrack.LAVA) i1++
            val nc = (i1 - i0) / step + 1; val p = FloatArray(nc * nr * 3)
            for (c in 0 until nc) for (q in 0 until nr) {
                val i = min(i0 + c * step, tr.n - 1); val m = i * BoatTrack.STEP; val end = smooth(0f, 7f, min(c, nc - 1 - c) * 1f)
                val lobe = BoatTrack.noise(m * 0.42f, sd * 7f) * 0.8f + BoatTrack.noise(m * 1.1f, 4f) * 0.25f
                s.at(i, sd, le[q] + (if (q in 1..3) 0.55f * lobe else 0f) * (1f - q / 5f) + 0.02f)
                val swell = when (q) { 0 -> -0.9f; 1 -> 0.18f; 2 -> 0.62f; 3 -> 0.86f; else -> s.h + 0.16f + 0.35f * BoatTrack.noise(s.x * 0.3f, s.z * 0.3f) }
                val o = (c * nr + q) * 3; p[o] = s.x; p[o + 2] = s.z; p[o + 1] = if (q in 1..3) swell * (0.55f + 0.6f * lobe) * (0.4f + 0.6f * end) else if (q == nr - 1) s.h - 0.4f else swell - 0.5f * (1f - end)
            }
            s.anchor(0f); b.flag = 6f
            b.sheet(p, nc, nr, false, col) { x, y, z, _ ->
                val n = BoatTrack.noise(x * 0.13f, z * 0.13f); val away = 1f - smooth(8f, 17f, tr.edgeAt(x, z))
                col[0] = ((0.22f + 0.46f * n) * (0.40f + 0.60f * away) + (if (y < 0.75f) 0.12f else 0f)).coerceIn(0f, 1f); col[1] = 0f; col[2] = 0f
            }
            b.flag = 0f
            // pierres noires plantées dans le front : la lave s'arrête là, l'eau commence ici
            var m = i0 * BoatTrack.STEP + 1.5f
            while (m < i1 * BoatTrack.STEP) { val r = 0.32f + 0.42f * rf(); if (s.at(tr.at(m), sd, r * 0.55f)) { s.h = -0.12f; rock(r) }; m += 2.6f + 3.4f * rf() }
            i0 = i1
        }
    }

    /** Une vraie chute : la lave sort des orgues, passe la lèvre et tombe droit dans la mer. */
    private fun fall(sd: Int, m: Float, half: Float, top: Float) {
        val ys = floatArrayOf(top + 0.10f, top + 0.06f, top - 0.10f, top - 0.9f, top - 2.6f, top * 0.45f, top * 0.2f, 0.1f, -0.8f); val es = floatArrayOf(5.4f, 3.4f, 2.1f, 1.35f, 1.0f, 0.80f, 0.55f, 0.25f, 0.1f)
        val n = 14; val nr = ys.size; val p = FloatArray((n + 1) * nr * 3)
        for (q in 0..n) for (r in 0 until nr) {
            val u = q / n.toFloat() * 2f - 1f; val w = half * (0.80f + 0.20f * r / nr + 0.22f * (BoatTrack.noise(r * 0.7f + m, if (u < 0f) 3f else 8f) - 0.5f))
            val rib = 0.42f * (BoatTrack.noise(q * 0.75f + m, r * 0.16f) - 0.5f)
            s.at(tr.at(m + u * w), sd, max(0.05f, es[r] - 0.5f * (1f - u * u) * (if (r in 2..7) 1f else 0f) + rib)); val o = (q * nr + r) * 3
            p[o] = s.x; p[o + 1] = ys[r] - (if (abs(u) > 0.98f && r < 3) 0.35f else 0f); p[o + 2] = s.z
        }
        s.at(tr.at(m), sd, 0.8f); val cx = s.x; val cz = s.z; val i = tr.at(m)
        s.anchor(0f); b.flag = 6f
        b.sheet(p, n + 1, nr, false, col) { x, y, z, _ ->
            val u = abs((x - cx) * tr.tx[i] + (z - cz) * tr.tz[i]) / half; col[0] = (0.80f - 0.40f * smooth(0.55f, 1.05f, u) - 0.10f * (y / top)).coerceIn(0f, 1f); col[1] = 1f - smooth(top - 0.5f, top, y); col[2] = 0f
        }
        b.flag = 0f
        for (q in 0 until 9) { val r = 0.45f + 0.5f * rf(); if (s.at(tr.at(m + (rf() * 2f - 1f) * (half + 2.5f)), sd, r * 0.4f - 0.3f)) { s.h = -0.15f; rock(r) } }
    }

    /** Un ruisseau de lave au pied d'une paroi du tunnel, tenu par un rebord de basalte. */
    private fun gutter(sd: Int) {
        val i0 = tr.at(T0 - 1f); val i1 = tr.at(T1 + 1f); val step = 2; val nc = (i1 - i0) / step + 1
        for (part in 0..1) {
            val es = if (part == 0) floatArrayOf(-0.10f, 0.02f, 0.20f, 0.50f, 0.66f) else floatArrayOf(0.42f, 0.70f, 1.3f, 2.0f, 2.8f, 3.8f)
            val ys = if (part == 0) floatArrayOf(-1.3f, 0.30f, 0.74f, 0.84f, 0.40f) else floatArrayOf(0.70f, 0.98f, 1.16f, 1.32f, 1.55f, 1.9f)
            val nr = es.size; val p = FloatArray(nc * nr * 3)
            for (c in 0 until nc) for (r in 0 until nr) {
                val i = min(i0 + c * step, tr.n - 1); val m = i * BoatTrack.STEP; val n = BoatTrack.noise(m * 0.55f, r * 0.8f) - 0.5f
                // par endroits la lave déborde et coule sur le rebord
                val over = if (part == 1) smooth(0.58f, 0.70f, BoatTrack.noise(m * 0.33f, 5f)) else 0f
                s.at(i, sd, es[r] + 0.22f * n - (if (r == 0) 0.60f else if (r == 1) 0.55f else 0f) * over); val o = (c * nr + r) * 3; p[o] = s.x; p[o + 2] = s.z
                p[o + 1] = ys[r] + (if (part == 0 && r in 1..3) 0.55f * n else 0.05f * n) - (if (r == 0) 0.9f * over else 0f) - (if (c == 0 || c == nc - 1) 0.6f else 0f)
            }
            s.anchor(0f); b.flag = if (part == 0) 0f else 6f
            b.sheet(p, nc, nr, false, col) { _, y, _, up -> if (part == 0) { basalt(1f); val g = up * smooth(0.5f, 0.9f, y); col[0] += 0.40f * g; col[1] += 0.13f * g; col[2] += 0.02f * g } else { col[0] = 0.80f; col[1] = 0f; col[2] = 0f } }
        }
        b.flag = 0f
    }

    /** Une langue de lave qui tombe d'une paroi dans l'eau. */
    private fun spill(sd: Int, m: Float, half: Float, top: Float) {
        val n = 8; val ys = floatArrayOf(top, top - 0.15f, top - 1.3f, top * 0.55f, top * 0.26f, 0.15f, -0.7f); val es = floatArrayOf(1.6f, 0.75f, 0.30f, 0.16f, 0.08f, -0.06f, -0.14f)
        val nr = ys.size; val p = FloatArray((n + 1) * nr * 3)
        for (q in 0..n) for (r in 0 until nr) {
            val u = q / n.toFloat() * 2f - 1f; val w = half * (0.50f + 0.50f * r / nr + 0.26f * (BoatTrack.noise(r * 0.9f + m, if (u < 0f) 3f else 8f) - 0.5f))
            s.at(tr.at(m + u * w), sd, es[r] - 0.22f * (1f - u * u)); val o = (q * nr + r) * 3; p[o] = s.x; p[o + 1] = ys[r]; p[o + 2] = s.z
        }
        s.at(tr.at(m), sd, 0f); val cx = s.x; val cz = s.z
        s.anchor(0f); b.flag = 6f
        b.sheet(p, n + 1, nr, false, col) { x, y, z, _ ->
            // le cœur de la coulée est vif, ses bords et le haut sont déjà en croûte
            val u = kotlin.math.hypot(x - cx, z - cz) / half; col[0] = (0.74f - 0.52f * smooth(0.45f, 1.05f, u) - 0.12f * (y / top)).coerceIn(0f, 1f); col[1] = 1f; col[2] = 0f
        }
        b.flag = 0f
    }

    // ------------------------------------------------------------------ plages de sable noir
    private fun ash(sd: Int) {
        // la lave refroidie s'est arrêtée dans l'eau, en gros lobes cordés
        s.along(sd, BoatTrack.ASH, 7.5f) { i -> if (s.at(i, sd, 0.6f + 2.2f * rf())) pillow(1.5f + 1.5f * rf(), 0.55f + 0.45f * rf()) }
        s.along(sd, BoatTrack.ASH, 11f) { i -> if (s.at(i, sd, 4.5f + 4.5f * rf())) pillow(2.0f + 1.8f * rf(), 0.7f + 0.6f * rf()) }
        s.along(sd, BoatTrack.ASH, 9f) { i -> val r = 0.35f + 0.6f * rf(); if (s.at(i, sd, 1.2f + 3f * rf())) rock(r) }
        // des bouquets d'orgues percent le sable
        s.along(sd, BoatTrack.ASH, 24f) { i -> if (s.at(i, sd, 3.2f + 3.2f * rf())) clump(i, sd) }
    }

    /** Lobe de lave cordée (comportement 8 : cordes et fissures rougeoyantes dans le shader). */
    private fun pillow(r: Float, h: Float) {
        s.anchor(0f); b.flag = 8f; val w = 0.9f + 0.2f * rf()
        b.crag(s.x, s.h + h * 0.18f, s.z, r * 1.25f, h, r, 8, rf() * 40f, 0.20f * w, 0.185f * w, 0.205f * w, 0.15f * w, 0.14f * w, 0.155f * w, -0.1f, 8f); b.flag = 0f
    }

    private fun clump(i: Int, sd: Int) {
        val side = if (sd == 0) -1f else 1f; val cx = s.x; val cz = s.z; val g = max(s.h, 0f); val tall = 1.4f + 1.7f * rf(); val a = 0.52f
        for (u in -3..3) for (v in -2..2) {
            val x = cx + (u + 0.5f * (v and 1)) * a * 1.73f; val z = cz + v * a * 1.5f; val d = kotlin.math.hypot(x - cx, z - cz) / 3.4f
            val y = g + tall * (1f - d * d) * (0.55f + 0.7f * rf()); if (d > 1f || y < g + 0.25f) continue
            hex(x, z, y, a, -tr.tz[i] * side, tr.tx[i] * side)
        }
    }

    // ------------------------------------------------------------------ le tunnel
    /** Une voûte de basalte au-dessus du chenal ; dedans, des langues de lave éclairent les parois et l'eau. */
    private fun tunnel() {
        val len = (T1 - T0).toInt(); val na = 22; val p = Array(2) { FloatArray((len + 1) * (na + 1) * 3) }
        for (c in 0..len) {
            val i = tr.at(T0 + c); val rx = -tr.tz[i]; val rz = tr.tx[i]; val fx = tr.tx[i]; val fz = tr.tz[i]
            val mouth = max(0f, 1f - min(c, len - c) / 5f)
            for (a in 0..na) {
                val ph = PI.toFloat() * a / na; val ca = cos(ph); val sa = sin(ph); val w = tr.edge[if (ca < 0f) 0 else 1][i] + 1.6f + (if (ca > 0f) 1.9f * (1f - mouth) * smooth(0f, 0.4f, ca) else 0f)      // (à droite, la place du ruisseau de lave)
                val rough = (BoatTrack.noise(c * 0.21f, a * 0.55f) - 0.5f) * 2.0f + (BoatTrack.noise(c * 0.6f, a * 1.3f + 9f) - 0.5f) * 0.9f
                val sq = 1f / max(abs(ca), abs(sa)).pow(0.42f)
                for (o in 0..1) {
                    val out = if (o == 0) 0f else 2.6f + 2.2f * BoatTrack.noise(c * 0.13f + 40f, a * 0.4f) - 0.8f * mouth
                    val l = ca * ((w + (if (sa < 0.25f) 0f else max(-0.6f, rough))) * sq * 0.96f + out); val y = -1.4f + (ROOF + 1.4f + rough * 0.9f) * sa * sq * 0.90f + out * sa
                    val k = (c * (na + 1) + a) * 3; val push = mouth * mouth * (BoatTrack.noise(a * 0.8f, c * 0.3f) - 0.5f) * 3f
                    p[o][k] = tr.px[i] + rx * l + fx * push; p[o][k + 1] = y; p[o][k + 2] = tr.pz[i] + rz * l + fz * push
                }
            }
        }
        s.anchor(0f); b.flag = 4f
        for (o in 0..1) b.sheet(p[o], len + 1, na + 1, false, col) { x, y, z, up ->
            basalt(1f); if (o == 1) { col[0] += 0.10f * up; col[1] += 0.095f * up; col[2] += 0.08f * up }
            // le rougeoiement des coulées sur la pierre, en bas surtout
            else { val g = BoatTrack.coralAt(x, z) * (1.05f - 0.075f * y).coerceIn(0.15f, 1f) * (0.65f + 0.6f * BoatTrack.noise(x * 0.35f, z * 0.35f + y * 0.3f)); col[0] += 0.46f * g; col[1] += 0.15f * g; col[2] += 0.03f * g }
        }
        // les deux bouches
        for (c in intArrayOf(0, len)) for (a in 0 until na) {
            val k = (c * (na + 1) + a) * 3; val i = tr.at(T0 + c); val sg = if (c == 0) -1f else 1f; val u = p[0]; val v = p[1]
            fun q(f: FloatArray, j: Int, w: Float) = b.v(f[j], f[j + 1], f[j + 2], tr.tx[i] * sg, 0.12f, tr.tz[i] * sg, 0.25f * w, 0.24f * w, 0.28f * w)
            q(u, k, 0.72f); q(u, k + 3, 0.72f); q(v, k + 3, 1.05f); q(u, k, 0.72f); q(v, k + 3, 1.05f); q(v, k, 1.05f)
        }
        b.flag = 0f
        // stalactites
        for (q in 0 until 26) {
            val c = 3 + (rf() * (len - 6)).toInt(); val a = 6 + (rf() * (na - 11)).toInt(); val k = (c * (na + 1) + a) * 3; val l = 0.5f + 1.1f * rf(); basalt(0.9f)
            b.cyl(p[0][k], p[0][k + 1] + 0.3f, p[0][k + 2], p[0][k], p[0][k + 1] - l, p[0][k + 2], 0.26f + 0.12f * rf(), 0.03f, 6, col[0], col[1], col[2], false)
        }
    }

    // ------------------------------------------------------------------ le volcan
    private fun volcano() {
        val nc = 160; val nr = 28; val p = FloatArray(nc * nr * 3)
        for (c in 0 until nc) for (q in 0 until nr) {
            val a = c * 2f * PI.toFloat() / nc; val u = q / (nr - 1f); val d = if (q < 4) CR * q / 3.6f else CR * 1.05f + (VR - CR * 1.05f) * ((q - 4) / (nr - 5f)).pow(1.15f)
            val o = (c * nr + q) * 3; p[o] = VX + cos(a) * d; p[o + 2] = VZ + sin(a) * d; p[o + 1] = if (u == 1f) -0.5f else cone(d, a)
        }
        s.anchor(0f); b.flag = 0f
        b.sheet(p, nc, nr, true, col) { x, y, z, up ->
            val t = (y / VH).coerceIn(0f, 1f); val n = BoatTrack.noise(x * 0.10f, z * 0.10f); val n2 = BoatTrack.noise(x * 0.33f, z * 0.33f); val w = 0.80f + 0.34f * n2
            // basalte sombre en bas, scories rousses vers le sommet, cendre claire sur les replats
            val red = smooth(0.45f, 0.95f, t + 0.35f * (n - 0.5f)); val pale = 0.10f * smooth(0.6f, 0.95f, up) * n
            col[0] = (0.245f + 0.24f * red + pale) * w; col[1] = (0.232f + 0.02f * red + pale) * w; col[2] = (0.272f - 0.05f * red + pale) * w
            val dx = x - VX; val dz = z - VZ; val rd = 0.62f + 0.62f * ridge(sqrt(dx * dx + dz * dz), atan2(dz, dx)); for (q in 0..2) col[q] *= rd * 0.70f
            val inn = 1f - smooth(CR * 0.9f, CR * 2.0f, sqrt(dx * dx + dz * dz)); col[0] += 0.55f * inn; col[1] += 0.15f * inn
        }
        // le lac de lave du cratère
        b.flag = 6f; val y = (0 until 24).minOf { cone(CR, it * PI.toFloat() / 12f) } - 2.2f
        for (q in 0 until 24) { val a = q * PI.toFloat() / 12f; val c = a + PI.toFloat() / 12f; b.v(VX, y, VZ, 0f, 1f, 0f, 1f, 0f, 0f); b.v(VX + cos(a) * CR * 0.8f, y, VZ + sin(a) * CR * 0.8f, 0f, 1f, 0f, 0.9f, 0f, 0f); b.v(VX + cos(c) * CR * 0.8f, y, VZ + sin(c) * CR * 0.8f, 0f, 1f, 0f, 0.9f, 0f, 0f) }
        b.flag = 0f
        // des rivières du cratère à chaque coulée des deux courbes à son pied
        var i0 = 0
        while (i0 < tr.n) {
            if (tr.kind[1][i0] != BoatTrack.LAVA) { i0++; continue }
            var i1 = i0; while (i1 < tr.n && tr.kind[1][i1] == BoatTrack.LAVA) i1++
            val i = (i0 + i1) / 2; if (kotlin.math.hypot(tr.px[i] - VX, tr.pz[i] - VZ) < VR + 65f) river(i, (i1 - i0) * BoatTrack.STEP)
            i0 = i1
        }
    }

    private fun river(i: Int, wide: Float) {
        s.at(i, 1, 6f); val a1 = atan2(s.z - VZ, s.x - VX); val far = sqrt((s.x - VX) * (s.x - VX) + (s.z - VZ) * (s.z - VZ)); val n = 64; val nq = 6; val p = FloatArray((n + 1) * nq * 3)
        for (c in 0..n) {
            val t = c / n.toFloat(); val d = CR * 0.97f + (far - CR * 0.97f) * t; val sway = (0.16f * sin(t * 9f + i) + 0.07f * sin(t * 21f)) * sin(t * PI.toFloat())
            val half = (1.0f + 1.4f * t + (wide * 0.30f - 2.4f).coerceIn(0f, 9f) * smooth(0.72f, 1f, t)) * (0.85f + 0.4f * BoatTrack.noise(t * 14f, i * 0.1f))
            for (q in 0 until nq) {
                val u = q / (nq - 1f) * 2f - 1f; val a = a1 + sway + u * half / d; val x = VX + cos(a) * d; val z = VZ + sin(a) * d
                val o = (c * nq + q) * 3; p[o] = x; p[o + 2] = z; p[o + 1] = max(if (d < VR) cone(d, a) else -9f, tr.groundAt(x, z)) + 0.8f * (1f - u * u) + (if (abs(u) > 0.9f) -0.6f else 0.75f)
            }
        }
        s.anchor(0f); b.flag = 6f; b.sheet(p, n + 1, nq, false, col) { x, y, z, _ -> col[0] = 0.60f + 0.26f * BoatTrack.noise(x * 0.12f, z * 0.12f); col[1] = smooth(3f, 9f, y); col[2] = 0f }; b.flag = 0f
    }

    /** Le panache : de grosses boules mates qui montent en gonflant (l'animation est dans le shader, comportement 7). */
    private fun smoke() {
        val y = cone(CR * 1.05f, 0f); b.flag = 7f; val n = 26
        for (k in 0 until n) { b.ax = k / n.toFloat(); b.az = rf() * 6.28f; val r = 5.2f + 2.6f * rf(); b.ball(VX, y, VZ, r, r * 0.86f, r, 12, 0.50f, 0.44f, 0.45f, 0.24f, rf() * 40f) }
        // (un triangle vide, tendu jusqu'en haut du panache : la boîte de ce morceau du décor contient toute la fumée)
        b.flag = 0f; b.ax = 0f; b.az = 0f; b.tri(VX, y, VZ, VX - 80f, y + 75f, VZ - 30f, VX - 80f, y + 75f, VZ - 30f, 0f, 0f, 0f)
    }

    /** Aiguilles de basalte au large. */
    private fun stacks() {
        val rnd = s.rnd; var n = 0; var tries = 0
        while (n < 24 && tries++ < 900) {
            val x = tr.mapX0 + rnd.nextFloat() * tr.mapSize; val z = tr.mapZ0 + rnd.nextFloat() * tr.mapSize; val dx = x - VX; val dz = z - VZ
            // (rien entre le départ et le volcan)
            if (dz < 0f && abs(dx) < 120f || tr.edgeAt(x, z) < 16f || dx * dx + dz * dz < (VR + 12f) * (VR + 12f) || tr.groundAt(x, z) > 0.2f) continue
            val r = 2.4f + 3.6f * rnd.nextFloat(); basalt(1f); s.anchor(0f)
            b.crag(x, r * 0.5f, z, r, r * (1.2f + 1.3f * rnd.nextFloat()), r * 0.9f, 11, rnd.nextFloat() * 40f, col[0], col[1], col[2], col[0] * 0.6f, col[1] * 0.6f, col[2] * 0.62f, -0.3f, 0f); n++
        }
    }
}
