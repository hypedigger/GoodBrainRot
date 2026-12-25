package com.goodbrainrot.app.ui.dragon

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Ce qui est posé dans un niveau : ouvrages (une forme, plusieurs exemplaires), cascades, foyers qui éclairent.
// ===========================================================================

/** Une forme et ses exemplaires : x, y, z, taille, quaternion, teinte, part de soleil. */
internal class Row(val mesh: Mesh, val reach: Float, val shadow: Boolean, val wave: FloatArray) {
    var a = FloatArray(N * 4); var n = 0; var gpu: Gpu? = null
    companion object { const val N = 12; val STILL = floatArrayOf(0f, 0f, 0f, 0f) }
    fun move(i: Int, x: Float, y: Float, z: Float) { val o = i * N; a[o] = x; a[o + 1] = y; a[o + 2] = z }
    fun size(i: Int, s: Float) { a[i * N + 3] = s }
    fun turn(i: Int, yaw: Float, pitch: Float = 0f, roll: Float = 0f) = Q.euler(yaw, pitch, roll, a, i * N + 4)
    /** À l'abri du soleil. */
    fun shade(i: Int) { a[i * N + 11] = 0f }
    fun tint(i: Int, r: Float, g: Float, b: Float) { val o = i * N; a[o + 8] = r; a[o + 9] = g; a[o + 10] = b }
}

/** Une flamme (brasero, lanterne, phare) ; [lit] : 0 éteinte, 1 allumée. */
internal class Hearth(val x: Float, val y: Float, val z: Float, val size: Float, val color: FloatArray, var lit: Float, val reach: Float) { val lit0 = lit; var glow = lit }

/** Le pied d'une cascade : sa brume. */
internal class Mist(val x: Float, val y: Float, val z: Float, val width: Float)

internal class WingSet {
    val rows = ArrayList<Row>(); private val byMesh = HashMap<Mesh, Row>()
    val hearths = ArrayList<Hearth>(); val mists = ArrayList<Mist>()
    /** Rubans d'eau : x, y, z, travers (-1 à 1), longueur parcourue, force. */
    var falls = FloatArray(6 * 256); var nFall = 0
    var land: Land? = null

    fun row(m: Mesh, reach: Float = 1600f, shadow: Boolean = true, wave: FloatArray = Row.STILL): Row = byMesh.getOrPut(m) { Row(m, reach, shadow, wave).also { rows += it } }
    fun put(r: Row, x: Float, y: Float, z: Float, yaw: Float = 0f, s: Float = 1f, pitch: Float = 0f, roll: Float = 0f, tint: Int = 0xFFFFFF, glow: Float = 1f): Int {
        if ((r.n + 1) * Row.N > r.a.size) r.a = r.a.copyOf(r.a.size * 2); val o = r.n * Row.N; r.a[o] = x; r.a[o + 1] = y; r.a[o + 2] = z; r.a[o + 3] = s; Q.euler(yaw, pitch, roll, r.a, o + 4)
        val c = if (tint == 0xFFFFFF) WHITE else lin(tint); for (k in 0..2) r.a[o + 8 + k] = c[k] * glow; r.a[o + 11] = land?.let { sunAt(it, x, y + r.mesh.hi[1] * s * 0.55f, -z) } ?: 1f; return r.n++
    }
    fun put(m: Mesh, x: Float, y: Float, z: Float, yaw: Float = 0f, s: Float = 1f, tint: Int = 0xFFFFFF): Int = put(row(m), x, y, z, yaw, s, 0f, 0f, tint)
    /** Un foyer, allumé ou non ; rend son numéro. */
    fun fire(x: Float, y: Float, z: Float, size: Float = 1f, color: FloatArray = FIRE, lit: Float = 1f, reach: Float = 26f): Int { hearths += Hearth(x, y, z, size, color, lit, reach); return hearths.size - 1 }

    /** Le soleil atteint-il ce point, par-dessus les montagnes ? */
    private fun sunAt(l: Land, x: Float, y: Float, t: Float): Float {
        val s = l.plan.mood.sun; val hz = sqrt(s[0] * s[0] + s[2] * s[2]).coerceAtLeast(1e-3f); val dx = s[0] / hz; val dt = -s[2] / hz; val up = s[1] / hz; var vis = 1f; var d = 14f
        for (k in 0 until 26) { val g = l.at(x + dx * d, t + dt * d) - (y + 1.5f + up * d); vis = min(vis, 0.5f - g / (2f + d * 0.09f)); d = d * 1.21f + 2f }; return sat(vis)
    }

    private fun fp(x: Float, y: Float, z: Float, u: Float, v: Float, k: Float) { if (nFall * 6 + 6 > falls.size) falls = falls.copyOf(falls.size * 2); val o = nFall++ * 6; falls[o] = x; falls[o + 1] = y; falls[o + 2] = z; falls[o + 3] = u; falls[o + 4] = v; falls[o + 5] = k }
    /** L'eau part de (x, t), roule sur la pente et saute dans le vide ; elle s'arrête à l'eau [foot]. */
    /** Vrai si une cascade passe à moins de [r] mètres de ce point. */
    fun splash(x: Float, t: Float, r: Float): Boolean { var i = 0; while (i < nFall) { val a = falls[i * 6] - x; val b = -falls[i * 6 + 2] - t; if (a * a + b * b < r * r) return true; i++ }; return false }
    fun cascade(l: Land, x0: Float, t0: Float, dirX: Float, dirT: Float, width: Float, foot: Float, top: Float = 0f) {
        var x = x0; var t = t0; var y = l.at(x, t) + 0.5f + top; var vx = dirX * 5f; var vt = dirT * 5f; var vy = 0f; val pts = ArrayList<FloatArray>(); val sl = FloatArray(2); val dt = 0.05f; var len = 0f; var steps = 0; var since = 9f
        while (steps++ < 900 && y > foot + 0.1f) {
            if (since > 2.2f) { pts += floatArrayOf(x, y, t, vx, vt, len); since = 0f }
            vy -= 14f * dt; val nx = x + vx * dt; val nt = t + vt * dt; var ny = y + vy * dt; val g = l.at(nx, nt) + 0.45f
            if (ny < g) { l.slope(nx, nt, sl); val k = 1f / sqrt(1f + sl[0] * sl[0] + sl[1] * sl[1]); vx += (-sl[0] * 15f * k - vx * 0.35f) * dt; vt += (-sl[1] * 15f * k - vt * 0.35f) * dt; val sp = sqrt(vx * vx + vt * vt); if (sp < 3f) { vx += dirX * 6f * dt; vt += dirT * 6f * dt }; if (sp > 16f) { vx *= 16f / sp; vt *= 16f / sp }; ny = g; vy = max(vy, -7f) }
            val d = sqrt((nx - x) * (nx - x) + (ny - y) * (ny - y) + (nt - t) * (nt - t)); len += d; since += d; x = nx; y = ny; t = nt
            if (len > 420f) break
        }
        pts += floatArrayOf(x, y, t, vx, vt, len); val n = pts.size; if (n < 3) return
        // trois voiles côte à côte, pour l'épaisseur
        for (layer in 0..1) for (i in 0 until n - 1) {
            fun c(k: Int, u: Float, o: FloatArray) { val p = pts[k]; val a = pts[max(0, k - 1)]; val b = pts[min(n - 1, k + 1)]; var sx = -(b[2] - a[2]); var st = b[0] - a[0]; val q = 1f / sqrt(sx * sx + st * st + 0.02f); sx *= q; st *= q; val w = width * (0.72f + 0.55f * k / n) * (if (layer == 0) 1f else 0.62f) * 0.5f; val lift = layer * 0.7f + 0.35f * sin(k * 0.9f + u); o[0] = p[0] + sx * u * w + st * 0.02f + (b[0] - a[0]) * q * lift; o[1] = p[1] + lift * 0.4f; o[2] = -(p[2] + st * u * w + (b[2] - a[2]) * q * lift); o[3] = sat(k / 3f) * (if (layer == 0) 1f else 0.8f) * sat((a[1] - b[1]) / (b[5] - a[5] + 0.01f) * 2.4f).coerceAtLeast(0.10f) * sat((n - 1 - k) / 3f) }
            // la nappe épouse la roche sur toute sa largeur
            val a = FloatArray(4); val b = FloatArray(4); val c = FloatArray(4); val d = FloatArray(4); val v0 = pts[i][5] + layer * 7f; val v1 = pts[i + 1][5] + layer * 7f; val m = (width / 5f).toInt().coerceIn(2, 8)
            fun g(k: Int, u: Float, o: FloatArray) { c(k, u, o); val q0 = pts[max(0, k - 1)]; val q1 = pts[min(n - 1, k + 1)]; val ex = q1[0] - q0[0]; val et = q1[2] - q0[2]; val e = 1.3f / sqrt(ex * ex + et * et + 0.02f); val hx = ex * e; val ht = et * e // et passe devant les pointes de rocher
                val g = max(l.at(o[0], -o[2]), max(l.at(o[0] - hx, -o[2] - ht), max(l.at(o[0] - hx - ht, -o[2] - ht + hx), l.at(o[0] - hx + ht, -o[2] - ht - hx)))); o[1] = max(max(o[1] - 3f, foot), g + 0.4f + layer * 0.5f + 0.5f * (1f - u * u)) }
            for (j in 0 until m) { val u0 = -1f + 2f * j / m; val u1 = -1f + 2f * (j + 1) / m; g(i, u0, a); g(i, u1, b); g(i + 1, u0, c); g(i + 1, u1, d)
                fp(a[0], a[1], a[2], u0, v0, a[3]); fp(b[0], b[1], b[2], u1, v0, b[3]); fp(c[0], c[1], c[2], u0, v1, c[3]); fp(b[0], b[1], b[2], u1, v0, b[3]); fp(d[0], d[1], d[2], u1, v1, d[3]); fp(c[0], c[1], c[2], u0, v1, c[3]) }
        }
        mists += Mist(x, max(y, foot), -t, width); if (y < foot + 0.6f) put(row(WingKit.foam(), 600f, false), x + dirX * 2f, foot + 0.2f, -t, 0f, width * 0.85f)
    }
    /** L'eau (ou la roche fondue : [hot]) saute d'un bord et tombe droit jusqu'à [foot], ou s'évapore en route ([fade]). */
    fun spout(x: Float, y: Float, t: Float, dx: Float, dt: Float, width: Float, foot: Float, hot: Boolean = false, fade: Boolean = false) {
        val n = 16; val pts = ArrayList<FloatArray>(); val h = y - foot; val v = 3.5f; for (i in 0..n) { val u = i / n.toFloat(); val d = h * u * u; val s = v * sqrt(2f * d / 14f); pts += floatArrayOf(x + dx * (s + 0.6f * u), y - d, t + dt * (s + 0.6f * u)) }
        for (layer in 0..1) for (i in 0 until n) { fun c(k: Int, u: Float, o: FloatArray) { val p = pts[k]; val w = width * (0.80f + 0.35f * k / n) * (if (hot) 0.8f + 0.4f * chance(k, (x * 3f).toInt()) else 1f) * (if (layer == 0) 1f else 0.6f) * 0.5f; o[0] = p[0] - dt * u * w + dx * layer * 0.5f; o[1] = p[1]; o[2] = -(p[2] + dx * u * w + dt * layer * 0.5f); o[3] = (if (fade) 1f - k / n.toFloat() else if (hot) sat(k / 2f) else 1f) + (if (hot) 2f else 0f) }
            val a = FloatArray(4); val b = FloatArray(4); val c = FloatArray(4); val d = FloatArray(4); c(i, -1f, a); c(i, 1f, b); c(i + 1, -1f, c); c(i + 1, 1f, d); val v0 = (y - pts[i][1]) + layer * 7f; val v1 = (y - pts[i + 1][1]) + layer * 7f
            fp(a[0], a[1], a[2], -1f, v0, a[3]); fp(b[0], b[1], b[2], 1f, v0, b[3]); fp(c[0], c[1], c[2], -1f, v1, c[3]); fp(b[0], b[1], b[2], 1f, v0, b[3]); fp(d[0], d[1], d[2], 1f, v1, d[3]); fp(c[0], c[1], c[2], -1f, v1, c[3]) }
        if (!hot && !fade) mists += Mist(pts[n][0], foot, -pts[n][2], width)
    }
    /** Une coulée de lave qui suit la pente depuis ([x], [t]). */
    fun flow(l: Land, x: Float, t: Float, dx: Float, dt: Float, width: Float, n: Int, step: Float, up: Float) {
        val q = ArrayList<FloatArray>(); for (i in 0..n) { val w = sin(i * 0.30f + x) * step * 0.9f; val a = x + dx * i * step - dt * w; val b = t + dt * i * step + dx * w; q += floatArrayOf(a, l.at(a, b) + up, b) }; for (k in 0..2) for (i in 1 until n) q[i][1] = maxOf(q[i][1], 0.5f * (q[i - 1][1] + q[i + 1][1])); var v = 0f
        for (i in 0 until n) { val a = q[i]; val b = q[i + 1]; val wa = width * (1f - 0.75f * i / n) * (0.85f + 0.3f * chance(i, 3)); val wb = width * (1f - 0.75f * (i + 1) / n) * (0.8f + 0.4f * chance(i + 1, 3)); val ka = if (i == 0) 2.02f else 3f; val kb = if (i + 1 == n) 2.02f else 3f; val v1 = v + step * 0.35f
            fp(a[0] - dt * wa, a[1], -(a[2] + dx * wa), 1f, v, ka); fp(a[0] + dt * wa, a[1], -(a[2] - dx * wa), -1f, v, ka); fp(b[0] - dt * wb, b[1], -(b[2] + dx * wb), 1f, v1, kb); fp(a[0] + dt * wa, a[1], -(a[2] - dx * wa), -1f, v, ka); fp(b[0] + dt * wb, b[1], -(b[2] - dx * wb), -1f, v1, kb); fp(b[0] - dt * wb, b[1], -(b[2] + dx * wb), 1f, v1, kb); v = v1 }
    }
    /** Haute colonne de pierre qui porte un feu, avec son socle et son écume quand elle sort de l'eau. */
    fun pillar(x: Float, y: Float, t: Float, water: Float, wet: Boolean, tint: Int = 0xFFFFFF) { put(WingKit.plinth(), x, y, -t, 0f, 1f, tint); if (wet && y > water + 4f) { put(WingKit.foot(), x, water, -t, 0f, 0.95f, tint); put(row(WingKit.foam(), 600f, false), x, water + 0.22f, -t, 0f, 8f) } }
    /** Depuis le chemin, vers la gauche (-1) ou la droite (+1) : premier point où le sol dépasse [y]. */
    fun rim(l: Land, t: Float, side: Float, y: Float, from: Float = 0f, far: Float = 260f): Float { var d = from; val c = l.plan.px(t); while (d < far) { if (l.at(c + side * d, t) > y) return c + side * d; d += 2f }; return Float.NaN }

    companion object { val WHITE = floatArrayOf(1f, 1f, 1f); val FIRE = floatArrayOf(1f, 0.55f, 0.20f); val GOLDEN = floatArrayOf(1f, 0.74f, 0.34f); val COOL = floatArrayOf(0.45f, 0.85f, 1f) }
}

/** Les petites images toujours tournées vers la caméra : lueurs, fumées, étincelles, flammes, perles de lumière, signes. */
internal class Sprites(val cap: Int) {
    val a = FloatArray(cap * N); var n = 0
    companion object { const val N = 12; const val GLOW = 0f; const val SMOKE = 1f; const val SPARK = 2f; const val LEAF = 3f; const val DOT = 4f; const val FLAME = 5f; const val PEARL = 6f; const val RUNE = 7f; const val HALO = 8f; const val STAR = 9f; const val BOLT = 10f; const val FAN = 11f }
    fun clear() { n = 0 }
    /** Couleur déjà développée ; [alpha] 0 : pure lumière, 1 : couvre ce qui est derrière. */
    fun add(x: Float, y: Float, z: Float, size: Float, r: Float, g: Float, b: Float, k: Float, alpha: Float, kind: Float, rot: Float = 0f, extra: Float = 0f) {
        if (n >= cap || k <= 0.004f) return; val o = n++ * N; a[o] = x; a[o + 1] = y; a[o + 2] = z; a[o + 3] = size; a[o + 4] = r * k; a[o + 5] = g * k; a[o + 6] = b * k; a[o + 7] = alpha * min(1f, k); a[o + 8] = rot; a[o + 9] = kind; a[o + 10] = extra; a[o + 11] = 1f
    }
    fun stretch(k: Float) { if (n > 0) a[(n - 1) * N + 11] = k }
}

/** Les signes gravés dans les portes : chiffres et lettres (les cyrilliques dessinées comme les latines partagent leur case). */
internal object WingRunes {
    const val ALL = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZБГДЖЗИЛПУФЦЧШЭЮЯ"
    fun cell(c: Char): Int { val k = "АВЕКМНОРСТУХ".indexOf(c); return ALL.indexOf(if (k >= 0) "ABEKMHOPCTYX"[k] else c).coerceAtLeast(0) }
    /** D'un dessin plein (0 ou 255) à une carte de distance : 0,5 au bord, puis un halo. */
    fun halo(a: ByteArray): ByteArray {
        val n = 512; val o = ByteArray(n * n); val r = 11
        Land.rows(n) { y -> for (x in 0 until n) { val v = a[y * n + x].toInt() and 255; val cx = x / 64; val cy = y / 64; val inside = v >= 128; var best = (r * r).toFloat(); for (dy in -r..r) for (dx in -r..r) { val q = dx * dx + dy * dy; if (q >= best) continue; val u = x + dx; val w = y + dy; if (u < cx * 64 || w < cy * 64 || u >= cx * 64 + 64 || w >= cy * 64 + 64) continue; if (((a[w * n + u].toInt() and 255) >= 128) != inside) best = q.toFloat() }
            val d = sqrt(best) - 0.5f; val k = if (inside) 0.5f + d / 14f + (v - 191) / 1400f else 0.5f - d / (2f * r - 1f); o[y * n + x] = (sat(k) * 255f).toInt().toByte() } }
        return o
    }
}
