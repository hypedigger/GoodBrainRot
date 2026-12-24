package com.goodbrainrot.app.ui.body

import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SN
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

    /** Le sous-marin : nez vers -z, haut vers +y ; la cabine s'ouvre à l'avant, sous une bulle de verre. */
    fun sub(): SMesh = MB().also { b ->
        val blue = rgb(0x3F9BEF); val light = rgb(0x8ED2FF); val deep = rgb(0x2A6FD6); val white = rgb(0xFFFAF2); val pink = rgb(0xFF7FA0); val gold = rgb(0xFFC23D)
        b.mat(0.95f) { b.pebble(0f, 0f, 0f, 0.80f, 0.70f, 1.12f, 40, 56, 2.15f) { x, y, z -> b.paintMix(blue, light, sstep(-0.35f, -0.62f, y) * 0f + (1f - sstep(-0.62f, -0.42f, y)), 0.72f + 0.28f * sstep(-1f, -0.1f, y)); if (z > 0.62f) b.paint(deep) else if (z > 0.55f) b.paint(white); @Suppress("UNUSED_EXPRESSION") x } }
        // le rebord doré de la cabine
        b.push(); b.translate(0f, 0.50f, -0.28f); b.rotate(-14f, 1f, 0f, 0f); b.mat(0.9f) { b.paint(gold); b.turned(floatArrayOf(-0.03f, 0.02f, 0.10f, 0.13f), floatArrayOf(0.53f, 0.61f, 0.61f, 0.53f), 48, 14) }
        b.mat(0.3f) { b.paint(rgb(0x7A4B3C)); b.drum(0f, 0.02f, 0f, 0.54f, 0.05f, 0.02f, 36) }; b.pop()
        // hublots
        for (s in intArrayOf(-1, 1)) for (k in 0..1) { b.push(); b.translate(s * (0.775f - 0.035f * k), 0.02f, 0.02f + 0.44f * k); b.rotate(-s * (90f - 9f * k), 0f, 0f, 1f)
            b.mat(0.9f) { b.paint(gold); b.drum(0f, -0.05f, 0f, 0.185f, 0.09f, 0.03f, 28) }; b.mat(1f, 0.12f) { b.paint(rgb(0xBDEBFF)); b.pebble(0f, 0.035f, 0f, 0.13f, 0.035f, 0.13f, 8, 22) }; b.pop() }
        // périscope blanc, coudé
        b.mat(0.9f) { b.paint(deep); b.drum(0f, 0.60f, 0.62f, 0.20f, 0.16f, 0.05f, 28); b.paint(white); b.tube(0f, 0.70f, 0.62f, 0f, 1.30f, 0.62f, 0.095f, 0.095f, 20)
            for (k in 0 until 8) { val a = k / 8f * PI.toFloat() / 2; val c = (k + 1) / 8f * PI.toFloat() / 2; b.tube(0f, 1.30f + 0.17f * sin(a), 0.62f - 0.17f * (1 - cos(a)), 0f, 1.30f + 0.17f * sin(c), 0.62f - 0.17f * (1 - cos(c)), 0.095f, 0.095f, 20) }
            b.tube(0f, 1.47f, 0.46f, 0f, 1.47f, 0.24f, 0.095f, 0.125f, 20); b.pebble(0f, 1.47f, 0.25f, 0.125f, 0.125f, 0.04f, 10, 20) }
        b.mat(1f, 0.2f) { b.paint(rgb(0x6FD0FF)); b.pebble(0f, 1.47f, 0.222f, 0.085f, 0.085f, 0.03f, 8, 18) }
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
        val skin = rgb(0xE8322C); val flesh = rgb(0xFFF1C9); val edge = rgb(0xF6E2A0)
        b.mat(0.6f) { b.pebble(0f, 0f, 0f, 1f, 0.92f, 0.96f, 34, 44, 2.5f) { x, y, z ->
            val cut = y + 0.18f * sin(x * 4f + seed) + 0.12f * sin(z * 5f + seed * 2f); val s = sstep(0.16f, 0.22f, cut)
            b.paintMix(flesh, skin, s, 0.80f + 0.20f * SN.vn3(x * 5f + seed, y * 5f, z * 5f, 4)); if (cut in 0.08f..0.16f) b.paint(edge) } }
        if (seed == 1) { b.mat(0.6f) { b.paint(rgb(0x5A3420)); for (s in intArrayOf(-1, 1)) { b.push(); b.translate(s * 0.22f, -0.22f, 0.93f); b.rotate(s * 16f, 0f, 0f, 1f); b.pebble(0f, 0f, 0f, 0.10f, 0.17f, 0.06f, 10, 14, 2f, 0.5f); b.pop() } } }
    }.build()

    /** Une arcade de dents (celle du haut : [up]), gencive comprise ; l'ouverture du fer à cheval regarde vers -z. */
    fun teeth(up: Boolean): SMesh = MB().also { b ->
        val gum = rgb(0xF2738C); val gum2 = rgb(0xFF9BAC); val white = rgb(0xFFFDF6); val d = if (up) -1f else 1f
        fun px(a: Float) = 3.25f * sin(a * 1.45f)
        fun pz(a: Float) = -6.6f * (1f - cos(a * 1.45f)) * 1.06f
        for (k in 0 until 40) { val a = -1f + 2f * k / 40f; val c = -1f + 2f * (k + 1) / 40f; b.mat(0.75f) { b.paintMix(gum, gum2, 0.5f + 0.5f * sin(a * 30f)); b.tube(px(a), 0f, pz(a), px(c), 0f, pz(c), 0.62f, 0.62f, 20) } }
        for (s in intArrayOf(-1, 1)) b.mat(0.75f) { b.paint(gum); b.pebble(px(s.toFloat()), 0f, pz(s.toFloat()), 0.62f, 0.62f, 0.62f, 14, 20) }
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
        for (i in 0..n) { val t = i / n.toFloat() * PI.toFloat(); rs[i] = sin(t); val q = rs[i]; ys[i] = -cos(t).let { if (it < 0) -1f else 1f } * (0.20f + 0.62f * q * q - 0.42f * q.pow(4)) * sqrt((1f - q * q).coerceAtLeast(0f)).let { it.pow(0.8f) } }
        ys[0] = -0.20f; ys[n] = 0.20f
        b.push(); b.rotate(90f, 1f, 0f, 0f); b.mat(0.85f) { b.lathe(ys, rs, 44, color = { u, v -> val e = sstep(0.55f, 0.95f, 1f - abs(v - 0.5f) * 2f); b.paintMix(a, c, 0.25f + 0.75f * e, 0.70f + 0.30f * e); @Suppress("UNUSED_EXPRESSION") u }) }; b.pop() }.build()
    /** Ses yeux ronds (pivot à leur hauteur) et son sourire. */
    fun cellEyes(): SMesh = MB().also { b -> for (s in intArrayOf(-1, 1)) { b.mat(1f) { b.paint(rgb(0xFFFFFF)); b.pebble(s * 0.27f, 0f, 0.36f, 0.225f, 0.25f, 0.17f, 16, 22); b.paint(rgb(0x1C1420)); b.pebble(s * 0.24f, -0.015f, 0.505f, 0.115f, 0.13f, 0.055f, 12, 16) }; b.mat(1f, 0.5f) { b.paint(rgb(0xFFFFFF)); b.pebble(s * 0.24f + 0.04f, 0.045f, 0.553f, 0.036f, 0.04f, 0.016f, 8, 10) } } }.build()
    fun cellSmile(): SMesh = MB().also { b -> b.mat(0.8f) { b.paint(rgb(0x6A0D1C)); b.pebble(0f, 0f, 0f, 0.20f, 0.13f, 0.06f, 12, 20, 2.1f, 0f); b.paint(rgb(0xFF8C94)); b.pebble(0f, -0.055f, 0.035f, 0.11f, 0.055f, 0.03f, 8, 14) } }.build()

    /** Le cœur vu du dehors, environ 3 de rayon, la grosse veine ouverte vers +z au centre ; la forme bat à l'échelle. */
    fun heart(): SMesh = MB().also { b -> val red = rgb(0xE92B45); val dark = rgb(0xA80F33); val blue = rgb(0x5A86E8); val pink = rgb(0xFF8A9A); val fat = rgb(0xFFC27A)
        fun skin(x: Float, y: Float, z: Float) { val v = SN.fbm3(x * 2.2f + 5f, y * 2.2f, z * 2.2f, 3, 7); b.paintMix(dark, red, 0.55f + 0.7f * v, 0.65f + 0.35f * sstep(-0.9f, 0.1f, y)) }
        b.mat(0.95f) {
            b.push(); b.rotate(24f, 0f, 0f, 1f)
            b.pebble(0.15f, -0.55f, 0f, 2.35f, 3.0f, 2.0f, 46, 60, 2.1f, -0.42f) { x, y, z -> skin(x, y, z) }
            b.pebble(1.30f, 1.55f, 0.15f, 1.35f, 1.20f, 1.35f, 30, 40, 2.1f) { x, y, z -> skin(x + 3f, y, z) }
            b.pebble(-1.25f, 1.50f, 0.15f, 1.40f, 1.25f, 1.40f, 30, 40, 2.1f) { x, y, z -> skin(x - 3f, y, z) }
            b.pop()
        }
        // les gros tuyaux : l'artère rouge en crosse, la veine bleue, leurs bouts ouverts
        fun pipe(c: FloatArray, r: Float, p: Array<FloatArray>) { for (k in 0 until p.size - 1) b.mat(0.95f) { b.paint(c); b.tube(p[k][0], p[k][1], p[k][2], p[k + 1][0], p[k + 1][1], p[k + 1][2], r, r, 28); b.pebble(p[k + 1][0], p[k + 1][1], p[k + 1][2], r, r, r, 16, 28, 2f) } }
        fun arch(x0: Float, x1: Float, y0: Float, h: Float, z: Float) = Array(13) { k -> val a = PI.toFloat() * k / 12f; floatArrayOf((x0 + x1) / 2 + (x0 - x1) / 2 * cos(a), y0 + h * sin(a), z) }
        pipe(rgb(0xF23B4E), 0.66f, arrayOf(floatArrayOf(-0.5f, 1.6f, -0.2f)) + arch(-0.5f, 2.3f, 2.9f, 1.5f, -0.3f) + arrayOf(floatArrayOf(2.35f, 1.0f, -0.6f)))
        for (k in 0..2) b.mat(0.95f) { b.paint(rgb(0xF23B4E)); b.tube(0.2f + k * 0.75f, 4.0f, -0.3f, 0.1f + k * 0.95f, 5.4f, -0.4f, 0.27f, 0.25f, 18) }
        pipe(blue, 0.52f, arrayOf(floatArrayOf(-1.9f, 1.2f, 0.2f), floatArrayOf(-2.0f, 3.2f, 0.1f), floatArrayOf(-1.95f, 5.2f, 0f)))
        pipe(blue, 0.50f, arrayOf(floatArrayOf(0.5f, 1.9f, 1.0f), floatArrayOf(0.9f, 2.9f, 0.9f), floatArrayOf(2.0f, 3.2f, 0.5f), floatArrayOf(3.4f, 3.1f, 0.2f)))
        // petits vaisseaux posés sur le muscle
        b.push(); b.rotate(24f, 0f, 0f, 1f)
        for ((q, l) in listOf(floatArrayOf(-0.4f, 1.0f, 0.2f, -2.9f), floatArrayOf(0.9f, 0.7f, 1.3f, -2.3f), floatArrayOf(-1.2f, 0.5f, -1.0f, -2.2f)).withIndex()) { var lx = 0f; var ly = 0f; var lz = 0f
            for (k in 0..14) { val t = k / 14f; val y = l[1] + (l[3] - l[1]) * t; val x = l[0] + (l[2] - l[0]) * t + 0.16f * sin(t * 9f + q); val w = 2.35f * (1f + 0.42f * ((y + 0.55f) / 3.0f * 0.5f + 0.5f)); val e = 1f - (abs((x - 0.15f) / w)).pow(2.1f) - (abs((y + 0.55f) / 3.0f)).pow(2.1f); val z = 2.0f * (w / 2.35f) * e.coerceAtLeast(0f).pow(1 / 2.1f) + 0.02f
                if (k > 0) b.mat(0.95f) { b.paint(if (q == 1) blue else if (q == 0) pink else fat); b.tube(lx, ly, lz, x, y, z, 0.085f * (1.2f - 0.7f * t), 0.085f * (1.15f - 0.7f * t), 10) }; lx = x; ly = y; lz = z } }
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
