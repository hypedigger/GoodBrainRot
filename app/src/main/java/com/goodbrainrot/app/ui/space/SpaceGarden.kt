package com.goodbrainrot.app.ui.space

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
import kotlin.math.cos
import kotlin.math.sin

/** Les objets du voyage : le jardin d'où l'on part, et la fusée. Tout est modelé ici, au chargement. */
internal object SpaceGarden {
    private fun arc(k: Int, n: Int) = 2f * PI.toFloat() * k / n

    fun lawn(): SMesh = MB().also { b ->
        val a = rgb(0x7DB84A); val c = rgb(0x9BCB57)
        b.mat(0.12f) { b.lathe(floatArrayOf(-0.16f, -0.02f, 0.03f, 0.05f, 0.05f), floatArrayOf(17.5f, 16.4f, 11f, 5f, 0f), 56, disp = { u, v -> 1f + 0.035f * sin(u * 31.4f) * (1f - v) }, color = { u, v ->
            b.paintMix(a, c, SN.fbm(cos(u * 6.283f) * (1f - v) * 3f + 9f, sin(u * 6.283f) * (1f - v) * 3f + 9f, 3, 5), 1f - 0.25f * (1f - sstep(0f, 0.12f, v))) }) }
    }.build()

    /** Tout ce qui ne bouge pas : haie, barrière, maison, pommier, fleurs, dalles, aire de lancement. */
    fun scenery(): SMesh = MB().also { b ->
        val leafA = rgb(0x4E9A3C); val leafB = rgb(0x86C24E)
        // haie ronde, ouverte devant
        for (k in 0 until 40) { val t = arc(k, 40); val z = sin(t); if (z > 0.55f) continue
            val r = 9.5f + 0.35f * sin(k * 2.7f); val s = 0.62f + 0.24f * SN.hash(k, 3, 1)
            b.mat(0.16f) { b.pebble(cos(t) * r, s * 0.62f, z * r, s * 1.15f, s, s, 12, 16, 2.1f) { x, y, w -> b.paintMix(leafA, leafB, 0.25f + 0.55f * sstep(-0.2f, 0.9f, y) + 0.25f * SN.vn3(x * 4f + k, y * 4f, w * 4f, 7), 0.45f + 0.55f * sstep(-0.9f, 0.1f, y)) } } }
        // barrière blanche au fond
        val white = rgb(0xFFF8EC)
        for (k in 0..30) { val t = PI.toFloat() * (1.10f + 0.80f * k / 30f); val x = cos(t) * 8.4f; val z = sin(t) * 8.4f
            b.push(); b.translate(x, 0.46f, z); b.rotate(-t * 57.2958f + 90f, 0f, 1f, 0f)
            b.mat(0.30f) { b.paint(white, 1f, 0.9f); b.brick(0f, 0f, 0f, 0.10f, 0.42f, 0.035f, 0.03f); b.pebble(0f, 0.44f, 0f, 0.10f, 0.10f, 0.035f, 8, 10) }; b.pop()
            if (k < 30) { val t2 = PI.toFloat() * (1.10f + 0.80f * (k + 1) / 30f); for (h in floatArrayOf(0.30f, 0.66f)) b.mat(0.30f) { b.paint(white, 0.94f); b.tube(x, h, z, cos(t2) * 8.4f, h, sin(t2) * 8.4f, 0.045f, 0.045f, 6) } } }
        // maison
        b.push(); b.translate(-3.7f, 0f, -4.2f); b.rotate(24f, 0f, 1f, 0f)
        b.mat(0.22f) { b.paint(rgb(0xFFE9C4)); b.brick(0f, 1.05f, 0f, 1.65f, 1.05f, 1.25f, 0.12f); }
        // pignons : un prisme de briques qui rapetissent, sous le toit
        b.mat(0.22f) { b.paint(rgb(0xFFE9C4)); for (k in 0 until 7) b.brick(0f, 2.10f + k * 0.17f, 0f, 1.5f - k * 0.02f, 0.11f, 1.18f - k * 0.165f, 0.03f) }
        for (s in intArrayOf(-1, 1)) { b.push(); b.translate(0f, 2.62f, s * 0.70f); b.rotate(s * 45f, 1f, 0f, 0f)
            for (r in 0 until 5) b.mat(0.42f) { b.paintMix(rgb(0xE4573D), rgb(0xF0764F), (r % 2).toFloat()); b.brick(0f, 0.03f * (4 - r) * 0.25f, s * (-0.80f + r * 0.40f), 1.92f, 0.10f, 0.23f, 0.05f) }; b.pop() }
        b.mat(0.42f) { b.paint(rgb(0xD94A34)); b.tube(-1.95f, 3.36f, 0f, 1.95f, 3.36f, 0f, 0.13f, 0.13f, 12); b.paint(rgb(0xC9705A)); b.brick(0.95f, 3.35f, -0.45f, 0.20f, 0.55f, 0.20f, 0.04f); b.paint(rgb(0xFFF3DF)); b.brick(0.95f, 3.92f, -0.45f, 0.26f, 0.07f, 0.26f, 0.03f) }
        b.mat(0.5f) { b.paint(rgb(0x3F8FA8)); b.brick(0.72f, 0.72f, 1.24f, 0.40f, 0.70f, 0.06f, 0.05f); b.pebble(0.72f, 1.42f, 1.24f, 0.40f, 0.30f, 0.06f, 10, 18); b.paint(rgb(0xFFC83D)); b.pebble(0.98f, 0.76f, 1.32f, 0.05f, 0.05f, 0.05f, 8, 10) }
        b.mat(0.35f) { b.paint(rgb(0xFFFFFF)); b.brick(-0.72f, 1.25f, 1.25f, 0.55f, 0.46f, 0.05f, 0.04f) }; b.mat(1f) { b.paint(rgb(0x7CC4E8)); b.brick(-0.72f, 1.25f, 1.29f, 0.45f, 0.36f, 0.03f, 0.02f) }
        b.mat(0.35f) { b.paint(rgb(0xFFFFFF)); b.brick(-0.72f, 1.25f, 1.325f, 0.45f, 0.03f, 0.02f, 0.01f); b.brick(-0.72f, 1.25f, 1.325f, 0.03f, 0.36f, 0.02f, 0.01f); b.paint(rgb(0xE98A4A)); b.brick(-0.72f, 0.72f, 1.36f, 0.58f, 0.10f, 0.13f, 0.04f) }
        for (k in 0 until 5) b.mat(0.4f) { b.paint(if (k % 2 == 0) rgb(0xFF7FA6) else rgb(0xFFE066)); b.pebble(-1.10f + k * 0.19f, 0.92f, 1.38f, 0.10f, 0.10f, 0.10f, 8, 10) }
        b.pop()
        // pommier
        b.push(); b.translate(4.9f, 0f, -3.9f)
        b.mat(0.18f) { b.paint(rgb(0x9A6A43)); b.tube(0f, -0.1f, 0f, 0.1f, 1.9f, 0f, 0.30f, 0.20f, 14, 6, 0.12f); b.tube(0.05f, 1.3f, 0f, 0.85f, 2.3f, 0.2f, 0.14f, 0.08f, 10); b.tube(0.05f, 1.4f, 0f, -0.75f, 2.4f, 0.1f, 0.13f, 0.08f, 10) }
        val crowns = arrayOf(floatArrayOf(0f, 3.05f, 0f, 1.25f), floatArrayOf(-0.95f, 2.65f, 0.15f, 0.90f), floatArrayOf(1.0f, 2.62f, 0.10f, 0.92f), floatArrayOf(0.15f, 2.55f, 0.85f, 0.88f), floatArrayOf(0.1f, 2.6f, -0.8f, 0.9f))
        for ((k, q) in crowns.withIndex()) b.mat(0.18f) { b.pebble(q[0], q[1], q[2], q[3], q[3] * 0.86f, q[3], 20, 26, 2.1f) { x, y, z -> b.paintMix(rgb(0x3F8F3A), rgb(0x8CCB52), 0.15f + 0.6f * sstep(-0.5f, 0.9f, y) + 0.3f * SN.vn3(x * 5f + k, y * 5f, z * 5f, 3), 0.5f + 0.5f * sstep(-0.9f, 0.2f, y)) } }
        for (k in 0 until 11) { val q = crowns[k % 5]; val t = k * 2.4f; val e = -0.25f + 0.09f * (k % 7); val c = cos(e)
            b.mat(0.85f) { b.paint(rgb(0xE8382F)); b.pebble(q[0] + cos(t) * c * q[3] * 0.98f, q[1] + sin(e) * q[3] * 0.85f, q[2] + sin(t) * c * q[3] * 0.98f, 0.13f, 0.12f, 0.13f, 12, 14) } }
        b.pop()
        // dalles et fleurs
        for (k in 0 until 7) b.mat(0.25f) { b.paint(rgb(0xE9DFCB), 0.94f + 0.05f * (k % 2)); b.pebble(1.55f + 0.24f * sin(k * 1.9f), 0.05f, 1.35f + k * 0.92f, 0.44f, 0.06f, 0.33f, 8, 18, 2.6f) }
        val petals = longArrayOf(0xFF6F91, 0xFFD447, 0xFFFFFF, 0xB58CF0, 0xFF9A4D)
        for (k in 0 until 46) { val t = k * 2.399f; val r = 3.2f + 5.0f * SN.hash(k, 9, 2); val x = cos(t) * r; val z = sin(t) * r * 0.9f
            if (x in 0.4f..3.0f && z > -2.2f || x in -6.2f..-1.4f && z < -2.2f || x in -2.2f..0.4f && z > 0f && z < 3f) continue
            val h = 0.26f + 0.16f * SN.hash(k, 4, 3); val col = rgb(petals[k % 5])
            b.mat(0.2f) { b.paint(rgb(0x5DA544)); b.tube(x, 0f, z, x + 0.03f, h, z, 0.018f, 0.014f, 5); b.pebble(x + 0.07f, h * 0.4f, z, 0.08f, 0.02f, 0.035f, 6, 8) }
            b.mat(0.4f) { b.paint(col); for (q in 0 until 5) { val a = q * 1.2566f + k; b.pebble(x + 0.03f + cos(a) * 0.062f, h + 0.01f, z + sin(a) * 0.062f, 0.052f, 0.026f, 0.052f, 6, 8) }; b.paint(if (k % 5 == 1) rgb(0xF08A24) else rgb(0xFFC22E)); b.pebble(x + 0.03f, h + 0.025f, z, 0.042f, 0.032f, 0.042f, 6, 8) } }
        // aire de lancement
        b.push(); b.translate(PAD_X, 0f, PAD_Z); val or = rgb(0xFF8A3D); val cr = rgb(0xFFF6E3)
        b.mat(0.45f) { b.drum(0f, 0f, 0f, 1.42f, 0.20f, 0.03f, 48) { u, _ -> b.paint(if ((u * 16).toInt() % 2 == 0) or else cr) }; b.paint(rgb(0xDADCE6)); b.drum(0f, 0.19f, 0f, 1.12f, 0.06f, 0.02f, 40) }
        for (k in 0 until 3) { val t = arc(k, 3) + 0.5f; b.mat(0.5f) { b.paint(rgb(0xB9BECE)); b.tube(cos(t) * 1.02f, 0.2f, sin(t) * 1.02f, cos(t) * 0.80f, 0.62f, sin(t) * 0.80f, 0.07f, 0.05f, 8) } }
        b.pop()
    }.build()

    /** La fusée : nez vers +y, tuyère à l'origine, avant (où regarde le lapin) vers +z. */
    fun rocket(): SMesh = MB().also { b ->
        val white = rgb(0xFFF9EF); val red = rgb(0xF0503C); val gold = rgb(0xFFC23D)
        b.mat(0.85f) {
            b.turned(floatArrayOf(0.16f, 0.24f, 0.55f, 1.00f, 1.45f, 1.80f, 1.98f, 2.02f), floatArrayOf(0.30f, 0.46f, 0.68f, 0.80f, 0.78f, 0.67f, 0.60f, 0.52f), 48, 44) { _, v -> b.paint(if (v in 0.28f..0.40f) red else if (v in 0.42f..0.45f) gold else white, 1f, 0.75f + 0.25f * sstep(0f, 0.15f, v)) }
            b.paint(red); b.turned(floatArrayOf(1.93f, 1.97f, 2.05f, 2.09f), floatArrayOf(0.60f, 0.70f, 0.70f, 0.60f), 48, 12)
        }
        b.mat(0.7f) { b.paint(rgb(0x8E96AD)); b.turned(floatArrayOf(-0.10f, -0.08f, 0.08f, 0.20f), floatArrayOf(0.30f, 0.38f, 0.30f, 0.28f), 32, 16) { _, v -> b.paint(rgb(0x8E96AD), 0.6f + 0.5f * v) } }
        for (k in 0 until 3) { b.push(); b.rotate(k * 120f + 60f, 0f, 1f, 0f); b.translate(0.86f, 0.42f, 0f); b.rotate(-24f, 0f, 0f, 1f)
            b.mat(0.8f) { b.pebble(0f, 0f, 0f, 0.30f, 0.62f, 0.085f, 18, 20, 2.3f, 0.35f) { _, y, _ -> b.paintMix(red, rgb(0xFF7A55), sstep(-0.6f, 0.8f, y)) } }; b.pop() }
        // hublot rond, sur l'avant
        b.push(); b.translate(0f, 1.36f, 0.775f); b.rotate(84f, 1f, 0f, 0f)
        b.mat(0.8f) { b.paint(gold); b.drum(0f, -0.05f, 0f, 0.27f, 0.09f, 0.03f, 28) }; b.mat(1f, 0.10f) { b.paint(rgb(0x5AB8E8)); b.pebble(0f, 0.03f, 0f, 0.19f, 0.045f, 0.19f, 10, 22) }; b.pop()
        b.mat(0.3f) { b.paint(rgb(0xB9543F)); b.drum(0f, 1.70f, 0f, 0.50f, 0.12f, 0.04f, 28) }
    }.build()

    /** Bulle de verre : [rx], [ry], [rz]. */
    fun bubble(rx: Float, ry: Float, rz: Float): SMesh = MB().also { b -> b.mat(1f) { b.col(0.86f, 0.94f, 1f); b.pebble(0f, 0f, 0f, rx, ry, rz, 30, 40, 2.05f) } }.build()

    /** Le sac à dos et le col de la combinaison, dans le repère du corps. */
    fun pack(): SMesh = MB().also { b ->
        b.mat(0.5f) { b.paint(rgb(0xE9EDF5)); b.brick(0f, 0.50f, -0.29f, 0.19f, 0.21f, 0.09f, 0.06f); b.paint(rgb(0xFF8A3D)); b.brick(0f, 0.50f, -0.385f, 0.11f, 0.06f, 0.012f, 0.01f) }
        b.mat(0.7f) { b.paint(rgb(0xFF8A3D)); b.turned(floatArrayOf(0.715f, 0.725f, 0.785f, 0.80f), floatArrayOf(0.17f, 0.225f, 0.225f, 0.17f), 32, 12)
            b.paint(rgb(0x4AA3E0)); b.brick(0f, 0.47f, 0.283f, 0.10f, 0.065f, 0.02f, 0.018f) }
        b.mat(0.9f, 0.5f) { b.paint(rgb(0xFF6A5A)); b.pebble(-0.05f, 0.47f, 0.305f, 0.022f, 0.022f, 0.012f, 6, 8); b.paint(rgb(0xFFE066)); b.pebble(0.0f, 0.47f, 0.305f, 0.022f, 0.022f, 0.012f, 6, 8); b.paint(rgb(0x8CF08C)); b.pebble(0.05f, 0.47f, 0.305f, 0.022f, 0.022f, 0.012f, 6, 8) }
    }.build()

    const val PAD_X = 1.55f; const val PAD_Z = -0.75f; const val PAD_Y = 0.36f
}
