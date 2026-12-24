package com.goodbrainrot.app.ui.body

import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.SV
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.drum
import com.goodbrainrot.app.ui.toy.mat
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Les jouets du voyage : le sous-marin, la pomme, les dents, le cœur, les globules. Tout est modelé ici, au chargement. */
internal object BodyToys {
    private const val TAU = 6.2831855f

    /** Un boudin d'un seul tenant le long de [path] (t 0..1 -> x, y, z, rayon), bouts arrondis ; [color](t) règle la couleur. */
    private fun MB.sweep(n: Int, seg: Int, color: (Float) -> Unit, path: (Float) -> FloatArray) {
        val pts = Array(n + 1) { path(it / n.toFloat()) }; val cap = 6; val rows = n + 1 + 2 * cap; val cols = seg + 1
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
        var qx = 0.31f; var qy = 0.87f; var qz = 0.38f
        for (i in 0 until rows) {
            val k = (i - cap).coerceIn(0, n); val a = pts[maxOf(0, k - 1)]; val b = pts[minOf(n, k + 1)]; val c = pts[k]
            var tx = b[0] - a[0]; var ty = b[1] - a[1]; var tz = b[2] - a[2]; val l = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-6f); tx /= l; ty /= l; tz /= l
            // le repère suit la courbe sans se tordre
            val d = qx * tx + qy * ty + qz * tz; qx -= d * tx; qy -= d * ty; qz -= d * tz; val m = sqrt(qx * qx + qy * qy + qz * qz).coerceAtLeast(1e-6f); qx /= m; qy /= m; qz /= m
            val wx = ty * qz - tz * qy; val wy = tz * qx - tx * qz; val wz = tx * qy - ty * qx
            val out = if (i < cap) -(cap - i) / cap.toFloat() else if (i > cap + n) (i - cap - n) / cap.toFloat() else 0f; val e = sin(out * PI.toFloat() / 2); val r = c[3] * cos(out * PI.toFloat() / 2)
            color(k / n.toFloat())
            for (j in 0 until cols) { val h = j / seg.toFloat() * TAU; val u = cos(h); val v = sin(h); val o = (i * cols + j) * 3; val nx = qx * u + wx * v; val ny = qy * u + wy * v; val nz = qz * u + wz * v
                p[o] = c[0] + tx * e * c[3] + nx * r; p[o + 1] = c[1] + ty * e * c[3] + ny * r; p[o + 2] = c[2] + tz * e * c[3] + nz * r
                ref[o] = nx * (1.001f - abs(e)) + tx * e; ref[o + 1] = ny * (1.001f - abs(e)) + ty * e; ref[o + 2] = nz * (1.001f - abs(e)) + tz * e
                val q = (i * cols + j) * 4; cl[q] = cr; cl[q + 1] = cg; cl[q + 2] = cb; cl[q + 3] = ca }
        }
        grid(rows, cols, p, FloatArray(rows * cols * 2), ref, cl, true)
    }
    /** Une courbe douce passant par ces points. */
    private fun curve(p: Array<FloatArray>, r: Float): (Float) -> FloatArray = { t -> val x = t * (p.size - 1); val i = x.toInt().coerceAtMost(p.size - 2); val f = x - i; val a = p[maxOf(0, i - 1)]; val b = p[i]; val c = p[i + 1]; val d = p[minOf(p.size - 1, i + 2)]
        FloatArray(4) { k -> if (k == 3) r else 0.5f * (2f * b[k] + (c[k] - a[k]) * f + (2f * a[k] - 5f * b[k] + 4f * c[k] - d[k]) * f * f + (3f * b[k] - a[k] - 3f * c[k] + d[k]) * f * f * f) } }

    /** Le sous-marin : nez vers -z, haut vers +y ; la cabine s'ouvre à l'avant, sous une bulle de verre. */
    fun sub(): SMesh = MB().also { b ->
        val blue = rgb(0x3F9BEF); val light = rgb(0x8ED2FF); val deep = rgb(0x2A6FD6); val white = rgb(0xFFFAF2); val pink = rgb(0xFF7FA0); val gold = rgb(0xFFC23D)
        b.mat(0.95f) { b.pebble(0f, 0f, 0f, 0.80f, 0.70f, 1.12f, 40, 56, 2.15f) { x, y, z -> b.paintMix(blue, light, 1f - sstep(-0.62f, -0.36f, y), 0.72f + 0.28f * sstep(-1f, -0.1f, y)); @Suppress("UNUSED_EXPRESSION") (x + z) } }
        // le rebord doré de la cabine
        b.push(); b.translate(0f, 0.50f, -0.28f); b.rotate(-14f, 1f, 0f, 0f); b.mat(0.9f) { b.paint(gold); b.turned(floatArrayOf(-0.03f, 0.02f, 0.10f, 0.13f), floatArrayOf(0.53f, 0.61f, 0.61f, 0.53f), 48, 14) }
        b.mat(0.3f) { b.paint(rgb(0x7A4B3C)); b.drum(0f, 0.02f, 0f, 0.54f, 0.05f, 0.02f, 36) }; b.pop()
        // hublots
        for (s in intArrayOf(-1, 1)) for (k in 0..1) { b.push(); b.translate(s * (0.775f - 0.035f * k), 0.02f, 0.02f + 0.44f * k); b.rotate(-s * (90f - 9f * k), 0f, 0f, 1f)
            b.mat(0.9f) { b.paint(gold); b.drum(0f, -0.05f, 0f, 0.185f, 0.09f, 0.03f, 28) }; b.mat(1f, 0.12f) { b.paint(rgb(0xBDEBFF)); b.pebble(0f, 0.035f, 0f, 0.13f, 0.035f, 0.13f, 8, 22) }; b.pop() }
        // périscope blanc, coudé
        b.mat(0.9f) { b.paint(deep); b.drum(0f, 0.60f, 0.62f, 0.20f, 0.16f, 0.05f, 28); b.sweep(48, 22, { b.paint(white) }) { t -> val a = ((t - 0.5f) / 0.25f).coerceIn(0f, 1f) * PI.toFloat() / 2; val up = 0.70f + 0.60f * (t / 0.5f).coerceAtMost(1f); val on = ((t - 0.75f) / 0.25f).coerceAtLeast(0f)
            floatArrayOf(0f, up + 0.17f * sin(a), 0.62f - 0.17f * (1 - cos(a)) - 0.20f * on, 0.095f + 0.03f * on) } }
        b.mat(1f, 0.2f) { b.paint(rgb(0x6FD0FF)); b.pebble(0f, 1.47f, 0.142f, 0.090f, 0.090f, 0.03f, 8, 18) }
        // nageoires, phare
        for (s in intArrayOf(-1, 1)) { b.push(); b.translate(s * 0.80f, -0.20f, 0.10f); b.rotate(s * -22f, 0f, 0f, 1f); b.mat(0.85f) { b.paint(deep); b.pebble(s * 0.20f, 0f, 0.08f, 0.34f, 0.075f, 0.21f, 12, 20, 2.3f) }; b.pop() }
        b.mat(0.85f) { b.paint(pink); b.pebble(0f, 0.52f, 0.98f, 0.065f, 0.34f, 0.24f, 14, 18, 2.2f); b.pebble(0f, -0.48f, 0.98f, 0.065f, 0.28f, 0.22f, 14, 18, 2.2f) }
        b.push(); b.translate(0f, -0.10f, -1.07f); b.rotate(-90f, 1f, 0f, 0f); b.mat(0.9f) { b.paint(gold); b.drum(0f, -0.06f, 0f, 0.20f, 0.12f, 0.03f, 28) }; b.mat(1f, 0.9f) { b.paint(rgb(0xFFF3C4)); b.pebble(0f, 0.06f, 0f, 0.15f, 0.05f, 0.15f, 8, 20) }; b.pop()
        b.mat(0.8f) { b.paint(gold); b.push(); b.translate(0f, 0f, 1.10f); b.rotate(90f, 1f, 0f, 0f); b.drum(0f, 0f, 0f, 0.13f, 0.22f, 0.04f, 20); b.pop() }
    }.build()

    /** L'hélice : axe z, à l'origine. */
    fun screw(): SMesh = MB().also { b ->
        for (k in 0 until 3) { b.push(); b.rotate(k * 120f, 0f, 0f, 1f); b.translate(0f, 0.30f, 0f); b.rotate(26f, 0f, 1f, 0f); b.mat(0.85f) { b.paint(rgb(0xFF7FA0)); b.pebble(0f, 0f, 0f, 0.17f, 0.27f, 0.045f, 14, 18, 2.2f) }; b.pop() }
        b.mat(0.9f) { b.paint(rgb(0xFFC23D)); b.pebble(0f, 0f, 0.03f, 0.10f, 0.10f, 0.13f, 12, 16) }
    }.build()

    fun dome(): SMesh = MB().also { b -> b.mat(1f) { b.col(0.86f, 0.94f, 1f); b.pebble(0f, 0f, 0f, 0.60f, 1.02f, 0.60f, 30, 40, 2.05f) } }.build()

    /**
     * Une bouchée de pomme, rayon 1 : une fine peau rouge sur le côté bombé (en haut), la chair crème partout où l'on a
     * mordu, sur des faces presque plates marquées par les dents ; deux pépins sur la première.
     */
    fun bite(seed: Int): SMesh = MB().also { b ->
        val red = rgb(0xD9362B); val blush = rgb(0xE8743A); val flesh = rgb(0xFFF0C8); val core = rgb(0xF3DCA0); val lat = 84; val lon = 96
        val cuts = when (seed) { 1 -> arrayOf(floatArrayOf(0f, -0.62f, 0.78f, 0.30f), floatArrayOf(0f, -0.70f, -0.71f, 0.34f), floatArrayOf(0.93f, -0.36f, 0.05f, 0.66f), floatArrayOf(-0.95f, -0.30f, 0f, 0.72f))
            2 -> arrayOf(floatArrayOf(0.25f, -0.90f, 0.35f, 0.18f), floatArrayOf(-0.75f, -0.10f, 0.65f, 0.48f), floatArrayOf(0.70f, 0f, -0.71f, 0.52f), floatArrayOf(0.88f, -0.2f, 0.43f, 0.62f))
            else -> arrayOf(floatArrayOf(-0.30f, -0.80f, 0.52f, 0.26f), floatArrayOf(0.62f, -0.55f, 0.56f, 0.42f), floatArrayOf(-0.2f, -0.45f, -0.87f, 0.40f), floatArrayOf(-0.96f, 0.05f, 0.28f, 0.60f)) }
        for (c in cuts) { val l = sqrt(c[0] * c[0] + c[1] * c[1] + c[2] * c[2]); c[0] /= l; c[1] /= l; c[2] /= l }
        val cols = lon + 1; val p = FloatArray((lat + 1) * cols * 3); val ref = FloatArray(p.size); val cl = FloatArray((lat + 1) * cols * 4); val skin = FloatArray((lat + 1) * cols)
        for (i in 0..lat) for (j in 0..lon) { val ph = i / lat.toFloat() * PI.toFloat(); val th = j / lon.toFloat() * TAU; val x = sin(ph) * cos(th); val y = -cos(ph); val z = sin(ph) * sin(th)
            // la face mordue la plus proche dans cette direction ; de petites vagues : les dents
            var near = 9f; for (c in cuts) { val d = x * c[0] + y * c[1] + z * c[2]; if (d > 0.02f) { val r = c[3] / d; near = minOf(near, r + 0.035f * sin((x * c[1] - y * c[0] + z) * r * 11f + seed)) } }
            val far = 1f + 0.02f * sin(x * 3f + seed); val k = 0.05f; val h = (0.5f + 0.5f * (far - near) / k).coerceIn(0f, 1f); val r = far + (near - far) * h - k * h * (1f - h)
            val o = i * cols + j; p[o * 3] = x * r; p[o * 3 + 1] = y * r; p[o * 3 + 2] = z * r; ref[o * 3] = x; ref[o * 3 + 1] = y; ref[o * 3 + 2] = z
            val s = 1f - sstep(0.35f, 0.65f, h); skin[o] = s; val v = SN.vn3(x * 3f + seed, y * 9f, z * 3f, 4); val w = SN.vn3(x * r * 7f, y * r * 7f, z * r * 7f, 9)
            for (q in 0..2) { val f = flesh[q] + (core[q] - flesh[q]) * (0.75f * w * sstep(0.9f, 0.3f, r)); val u = red[q] + (blush[q] - red[q]) * sstep(0.55f, 0.95f, v); cl[o * 4 + q] = f + (u - f) * s }; cl[o * 4 + 3] = 0.86f + 0.14f * w }
        val s0 = b.nv; b.grid(lat + 1, cols, p, FloatArray((lat + 1) * cols * 2), ref, cl, true)
        for (k in s0 until b.nv) { b.v[k * SV + 6] = 0.06f + 0.26f * skin[k - s0]; b.v[k * SV + 7] = 0f }
        if (seed == 1) b.mat(0.35f) { val c = cuts[0]; b.paint(rgb(0x54301C)); for (s in intArrayOf(-1, 1)) { b.push(); b.translate(c[0] * 0.31f + s * 0.20f, c[1] * 0.31f + 0.02f, c[2] * 0.31f + 0.02f); b.rotate(38f, 1f, 0f, 0f); b.rotate(s * 24f, 0f, 0f, 1f); b.pebble(0f, 0f, 0f, 0.075f, 0.135f, 0.045f, 12, 16, 2f, 0.55f); b.pop() } }
    }.build()

    /** La pomme malaxée : une petite noix de compote crème, molle, avec quelques miettes de peau. */
    fun mush(seed: Int): SMesh = MB().also { b -> val cream = rgb(0xFBE3AC); val tan = rgb(0xE9BE78); val bit = rgb(0xD0503A)
        b.mat(0.22f) { b.blob(0f, 0f, 0f, 1f, 0.78f, 0.92f, seed * 7, 0.42f, 34, 44) { x, y, z, n -> val q = SN.vn3(x * 5f + seed, y * 5f, z * 5f, 3); b.paintMix(cream, tan, 0.9f * q, 0.62f + 0.55f * n); if (SN.vn3(x * 6f, y * 6f + seed, z * 6f, 8) > 0.80f) b.paint(bit) } } }.build()

    /** Le relief d'une moitié de cerveau, dans la direction donnée : de gros plis en serpentins. 0 au creux, 1 sur le dos. */
    private fun gyri(x: Float, y: Float, z: Float, side: Int): Float { val g = SN.fbm3(x * 1.55f + side * 7f, y * 1.55f + 3f, z * 1.35f, 2, 21); val q = abs(sin(g * 21f + 1.4f * z)); return q / sqrt(q * q + 0.10f) * 1.05f }
    /** Un point de la surface du cerveau ([side] -1 ou 1), dans la direction unitaire donnée. */
    private fun half(x: Float, y: Float, z: Float, side: Int, fold: Float): FloatArray { val r = 0.90f + 0.12f * fold; val inner = x * side < 0f
        return floatArrayOf(side * 0.40f + x * r * (if (inner) 0.36f else 1.02f), y * r * (if (y < 0f) 0.92f else 1.14f) + 0.10f * (1f - z * z), z * r * 1.45f) }

    /** Le cerveau entier vu de dehors, large d'environ 2,8 : deux moitiés roses, leur sillon, le cervelet et la tige dessous. Un organe, sans visage. */
    fun brain(): SMesh = MB().also { b -> val pink = rgb(0xFF9CBE); val pale = rgb(0xFFC6D8); val deep = rgb(0xC43C78); val lat = 104; val lon = 132; val cols = lon + 1
        for (side in intArrayOf(-1, 1)) { val p = FloatArray((lat + 1) * cols * 3); val ref = FloatArray(p.size); val cl = FloatArray((lat + 1) * cols * 4)
            for (i in 0..lat) for (j in 0..lon) { val ph = i / lat.toFloat() * PI.toFloat(); val th = j % lon / lon.toFloat() * TAU; val x = sin(ph) * cos(th); val y = -cos(ph); val z = sin(ph) * sin(th); val f = gyri(x, y, z, side).coerceAtMost(1f); val o = i * cols + j
                half(x, y, z, side, f).copyInto(p, o * 3); ref[o * 3] = x; ref[o * 3 + 1] = y; ref[o * 3 + 2] = z
                val e = sstep(0.15f, 0.85f, f); val hi = sstep(0.80f, 1f, f) * 0.6f; for (q in 0..2) { val c = deep[q] + (pink[q] - deep[q]) * e; cl[o * 4 + q] = c + (pale[q] - c) * hi }; cl[o * 4 + 3] = 0.40f + 0.60f * e }
            b.mat(0.55f) { b.grid(lat + 1, cols, p, FloatArray((lat + 1) * cols * 2), ref, cl, true) } }
        for (s in intArrayOf(-1, 1)) b.mat(0.5f) { b.pebble(s * 0.40f, -0.86f, 0.92f, 0.56f, 0.40f, 0.44f, 60, 40, 2f) { _, y, _ -> b.paintMix(deep, pink, 0.35f + 0.65f * (0.5f + 0.5f * sin(y * 26f)), 0.6f + 0.4f * (0.5f + 0.5f * sin(y * 26f))) } }
        b.mat(0.5f) { b.sweep(24, 28, { b.paint(rgb(0xFFB3C8)) }) { t -> floatArrayOf(0f, -0.70f - 1.15f * t, 0.42f + 0.22f * t, 0.27f - 0.08f * t) } }
    }.build()

    /** Les chemins des idées : des points posés sur les plis, [n] par fil, [threads] fils (x, y, z). */
    fun thoughts(threads: Int, n: Int): FloatArray { val o = FloatArray(threads * n * 3)
        for (t in 0 until threads) { val side = if (t % 2 == 0) -1 else 1; val a = 0.55f + 0.55f * (t / 2); for (k in 0 until n) { val u = k / (n - 1f); var x = side * (0.15f + 0.85f * sin(u * PI.toFloat() * 0.5f)); var y = 0.95f * cos(u * 2.2f) + 0.25f * sin(a * 5f + u * 7f); var z = 1.1f - a * 0.55f + 0.45f * sin(u * 5f + a * 3f); val l = sqrt(x * x + y * y + z * z); x /= l; y /= l; z /= l
            half(x, y, z, side, 1.12f).copyInto(o, (t * n + k) * 3) } }
        return o }

    /** Une arcade de dents (celle du haut : [up]), gencive comprise ; l'ouverture du fer à cheval regarde vers -z. */
    fun teeth(up: Boolean): SMesh = MB().also { b ->
        val gum = rgb(0xF2738C); val gum2 = rgb(0xFF9BAC); val white = rgb(0xFFFDF6); val d = if (up) -1f else 1f
        fun px(a: Float) = 3.25f * sin(a * 1.45f)
        fun pz(a: Float) = -6.6f * (1f - cos(a * 1.45f)) * 1.06f
        b.mat(0.75f) { b.sweep(140, 30, { t -> b.paintMix(gum, gum2, 0.5f - 0.5f * cos((2f * t - 1f) / 0.147f * TAU)) }) { t -> val a = 2f * t - 1f; floatArrayOf(px(a), 0f, pz(a), 0.60f - 0.035f * cos(a / 0.147f * TAU)) } }
        val n = 14
        for (k in 0 until n) { val a = -0.955f + 1.91f * k / (n - 1); val m = abs(a); val back = sstep(0.45f, 0.62f, m)
            b.push(); b.translate(px(a), d * 0.62f, pz(a)); b.rotate(-Math.toDegrees(kotlin.math.atan2((pz(a + 0.01f) - pz(a - 0.01f)).toDouble(), (px(a + 0.01f) - px(a - 0.01f)).toDouble())).toFloat(), 0f, 1f, 0f)
            val w = 0.30f + 0.10f * back; val h = 0.62f - 0.12f * back; val t = 0.20f + 0.24f * back
            b.mat(1f) { b.pebble(0f, 0f, 0f, w, h, t, 22, 26, 3.1f) { _, y, _ -> b.paint(white, 1f, 0.72f + 0.28f * sstep(-0.7f, 0.2f, d * y)) } }; b.pop() }
    }.build()

    /** La langue, posée au fond, pointe vers +z. */
    fun tongue(): SMesh = MB().also { b -> val a = rgb(0xFF5F7E); val c = rgb(0xFF8FA3)
        b.mat(0.7f) { b.pebble(0f, 0f, 0f, 2.0f, 0.85f, 4.6f, 34, 48, 2.3f) { x, y, z -> b.paintMix(a, c, 0.35f + 0.5f * sstep(0f, 0.9f, y) * sstep(0f, 0.12f, abs(x)) + 0.2f * SN.vn3(x * 14f, y * 14f, z * 26f, 5)) } } }.build()

    /** La luette : la petite goutte rose au fond de la bouche, attachée en haut. */
    fun drop(): SMesh = MB().also { b -> b.mat(0.9f) { b.paint(rgb(0xFF6F8C)); b.turned(floatArrayOf(-1.35f, -1.33f, -1.10f, -0.80f, -0.45f, 0f, 0.3f), floatArrayOf(0f, 0.12f, 0.30f, 0.32f, 0.22f, 0.26f, 0.6f), 28, 30) } }.build()

    /** Un globule rouge : un petit coussin creusé des deux côtés, face vers +z, rayon 1. */
    fun cell(): SMesh = MB().also { b -> val a = rgb(0xF0202E); val c = rgb(0xFF5A54); val n = 30
        val ys = FloatArray(n + 1); val rs = FloatArray(n + 1)
        for (i in 0..n) { val t = i / n.toFloat() * PI.toFloat(); rs[i] = sin(t); val q = rs[i]; ys[i] = -cos(t).let { if (it < 0) -1f else 1f } * (0.10f + 1.05f * q * q - 0.65f * q.pow(4)) * sqrt((1f - q * q).coerceAtLeast(0f)).let { it.pow(0.8f) } }
        ys[0] = -0.10f; ys[n] = 0.10f
        b.push(); b.rotate(90f, 1f, 0f, 0f); b.mat(0.85f) { b.lathe(ys, rs, 44, color = { u, v -> val e = sstep(0.55f, 0.95f, 1f - abs(v - 0.5f) * 2f); b.paintMix(a, c, 0.10f + 0.90f * e, 0.55f + 0.45f * e); @Suppress("UNUSED_EXPRESSION") u }) }; b.pop()
        b.mat(0.6f) { b.paint(rgb(0xFF9C98)); for (s in intArrayOf(-1, 1)) b.pebble(s * 0.53f, -0.12f, 0.295f, 0.15f, 0.10f, 0.045f, 10, 18) } }.build()
    /** Ses yeux ronds (pivot à leur hauteur) et son sourire. */
    fun cellEyes(): SMesh = MB().also { b -> for (s in intArrayOf(-1, 1)) { b.mat(1f) { b.paint(rgb(0xFFFFFF)); b.pebble(s * 0.27f, 0f, 0.29f, 0.225f, 0.25f, 0.17f, 16, 22); b.paint(rgb(0x1C1420)); b.pebble(s * 0.24f, -0.015f, 0.435f, 0.115f, 0.13f, 0.055f, 12, 16) }; b.mat(1f, 0.5f) { b.paint(rgb(0xFFFFFF)); b.pebble(s * 0.24f + 0.04f, 0.045f, 0.483f, 0.036f, 0.04f, 0.016f, 8, 10) } } }.build()
    fun cellSmile(): SMesh = MB().also { b -> b.mat(0.8f) { b.paint(rgb(0x5C0A18)); b.pebble(0f, 0f, 0f, 0.27f, 0.25f, 0.06f, 28, 36, 2.1f, 0f)
        // une demi-lune : le haut s'aplatit, les coins remontent
        for (k in 0 until b.nv) { val o = k * SV; val x = b.v[o] / 0.27f; if (b.v[o + 1] > 0f) b.v[o + 1] *= 0.10f; b.v[o + 1] += 0.075f * x * x }
        b.paint(rgb(0xFF8C94)); b.pebble(0f, -0.155f, 0.030f, 0.13f, 0.065f, 0.042f, 10, 18) } }.build()

    /** Le cœur vu du dehors, environ 3 de rayon, la grosse veine ouverte vers +z au centre ; la forme bat à l'échelle. */
    fun heart(): SMesh = MB().also { b -> val red = rgb(0xFF2E1C); val dark = rgb(0xC41414); val blue = rgb(0x5A86E8); val pink = rgb(0xFF8A9A); val fat = rgb(0xFFB85C)
        fun skin(x: Float, y: Float, z: Float) { val v = SN.fbm3(x * 2.2f + 5f, y * 2.2f, z * 2.2f, 3, 7); b.paintMix(dark, red, 0.55f + 0.7f * v, 0.65f + 0.35f * sstep(-0.9f, 0.1f, y)) }
        b.mat(0.95f) {
            b.push(); b.rotate(24f, 0f, 0f, 1f)
            b.pebble(0.15f, -0.55f, 0f, 2.35f, 3.0f, 2.0f, 46, 60, 2.1f, -0.42f) { x, y, z -> skin(x, y, z) }
            b.pebble(1.30f, 1.55f, 0.15f, 1.35f, 1.20f, 1.35f, 30, 40, 2.1f) { x, y, z -> skin(x + 3f, y, z) }
            b.pebble(-1.25f, 1.50f, 0.15f, 1.40f, 1.25f, 1.40f, 30, 40, 2.1f) { x, y, z -> skin(x - 3f, y, z) }
            b.pop()
        }
        // les gros tuyaux : l'artère rouge en crosse, la veine bleue, leurs bouts ouverts
        fun pipe(c: FloatArray, r: Float, p: Array<FloatArray>) = b.mat(0.95f) { b.sweep(12 * (p.size - 1).coerceAtMost(8), 28, { b.paint(c) }, curve(p, r)) }
        fun arch(x0: Float, x1: Float, y0: Float, h: Float, z: Float) = Array(13) { k -> val a = PI.toFloat() * k / 12f; floatArrayOf((x0 + x1) / 2 + (x0 - x1) / 2 * cos(a), y0 + h * sin(a), z) }
        pipe(rgb(0xFF4030), 0.66f, arrayOf(floatArrayOf(-0.5f, 1.6f, -0.2f)) + arch(-0.5f, 2.3f, 2.9f, 1.5f, -0.3f) + arrayOf(floatArrayOf(2.35f, 1.0f, -0.6f)))
        for (k in 0..2) b.mat(0.95f) { b.sweep(8, 20, { b.paint(rgb(0xFF4030)) }) { t -> floatArrayOf(0.2f + k * 0.75f + t * (0.2f * k - 0.1f), 4.0f + 1.3f * t, -0.3f - 0.1f * t, 0.26f) } }
        pipe(blue, 0.52f, arrayOf(floatArrayOf(-1.9f, 1.2f, 0.2f), floatArrayOf(-2.0f, 3.2f, 0.1f), floatArrayOf(-1.95f, 5.2f, 0f)))
        pipe(blue, 0.50f, arrayOf(floatArrayOf(0.5f, 1.9f, 1.0f), floatArrayOf(0.9f, 2.9f, 0.9f), floatArrayOf(2.0f, 3.2f, 0.5f), floatArrayOf(3.4f, 3.1f, 0.2f)))
        // petits vaisseaux posés sur le muscle
        b.push(); b.rotate(24f, 0f, 0f, 1f)
        for ((q, l) in listOf(floatArrayOf(-0.10f, 0.62f, -0.04f, -0.86f), floatArrayOf(0.42f, 0.50f, 0.34f, -0.72f), floatArrayOf(-0.52f, 0.42f, -0.30f, -0.70f)).withIndex())
            b.mat(0.95f) { b.sweep(40, 12, { b.paint(if (q == 1) blue else if (q == 0) pink else fat) }) { t -> var x = l[0] + (l[2] - l[0]) * t + 0.07f * sin(t * 9f + q); var y = l[1] + (l[3] - l[1]) * t; var z = sqrt((1f - x * x - y * y).coerceAtLeast(0.02f)); val d = sqrt(x * x + y * y + z * z); x /= d; y /= d; z /= d
                val f = (abs(x).pow(2.1f) + abs(y).pow(2.1f) + abs(z).pow(2.1f)).pow(-1f / 2.1f); val w = 1f + 0.42f * (y * 0.5f + 0.5f); floatArrayOf(0.15f + x * f * 2.35f * w, -0.55f + y * f * 3.0f, z * f * 2.0f * w, 0.10f * (1.15f - 0.75f * t)) } }
        b.pop()
    }.build()

    /** L'entrée du cœur : un gros tuyau bleu, ouvert vers +z, rouge à l'intérieur ; l'oreillette autour. */
    fun pipe(): SMesh = MB().also { b -> val blue = rgb(0x5A86E8); val pale = rgb(0x9DBBFF); val inside = rgb(0xC2183A)
        b.push(); b.rotate(90f, 1f, 0f, 0f)
        b.mat(0.95f) { b.lathe(floatArrayOf(-5.2f, -2.2f, 0f, 1.6f, 2.3f, 2.55f, 2.62f, 2.55f, 2.3f), floatArrayOf(1.42f, 1.42f, 1.42f, 1.46f, 1.60f, 1.66f, 1.56f, 1.42f, 1.32f), 48, color = { _, v -> b.paintMix(blue, pale, sstep(0.84f, 0.92f, v)) })
            b.paint(inside); b.lathe(floatArrayOf(-5.2f, -2f, 1.6f, 2.32f), floatArrayOf(1.24f, 1.24f, 1.26f, 1.33f), 40) }
        b.pop()
    }.build()

    /** Un tiers de porte du cœur : une petite voile nacrée attachée au bord (+y), pointe au centre. */
    fun leaf(): SMesh = MB().also { b -> b.mat(0.9f) { b.pebble(0f, -0.95f, 0f, 1.25f, 1.02f, 0.13f, 20, 26, 2.0f, -0.55f) { _, y, _ -> b.paintMix(rgb(0xFFC9CF), rgb(0xFF7F92), sstep(-0.2f, 1f, y)) } } }.build()

    fun ball(): SMesh = MB().also { b -> b.mat(1f) { b.col(1f, 1f, 1f); b.pebble(0f, 0f, 0f, 1f, 1f, 1f, 16, 24, 2f) } }.build()
}
