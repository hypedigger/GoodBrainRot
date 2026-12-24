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

    /** Un morceau de pomme, rayon 1 : la peau rouge d'un côté, la chair claire de l'autre. */
    fun bite(seed: Int): SMesh = MB().also { b ->
        val skin = rgb(0xE8322C); val flesh = rgb(0xFFF1C9)
        b.mat(0.6f) { b.pebble(0f, 0f, 0f, 1f, 0.92f, 0.96f, 72, 72, 2.5f) { x, y, z ->
            val cut = y + 0.18f * sin(x * 4f + seed) + 0.12f * sin(z * 5f + seed * 2f); val s = sstep(0.14f, 0.23f, cut)
            b.paintMix(flesh, skin, s, 0.80f + 0.20f * SN.vn3(x * 5f + seed, y * 5f, z * 5f, 4)) } }
        if (seed == 1) { b.mat(0.6f) { b.paint(rgb(0x5A3420)); for (s in intArrayOf(-1, 1)) { b.push(); b.translate(s * 0.22f, -0.22f, 0.93f); b.rotate(s * 16f, 0f, 0f, 1f); b.pebble(0f, 0f, 0f, 0.10f, 0.17f, 0.06f, 10, 14, 2f, 0.5f); b.pop() } } }
    }.build()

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
