package com.goodbrainrot.app.ui.trail

import com.goodbrainrot.app.ui.lab.Mat
import com.goodbrainrot.app.ui.lab.Mesh
import com.goodbrainrot.app.ui.lab.Shaper
import com.goodbrainrot.app.ui.lab.blend
import com.goodbrainrot.app.ui.lab.TAU
import com.goodbrainrot.app.ui.lab.cs
import com.goodbrainrot.app.ui.lab.mixf
import com.goodbrainrot.app.ui.lab.noise
import com.goodbrainrot.app.ui.lab.rnd
import com.goodbrainrot.app.ui.lab.shape
import com.goodbrainrot.app.ui.lab.sn
import com.goodbrainrot.app.ui.lab.ss

/**
 * Les cachettes du jardin : une partie fixe, une partie qui se soulève ou s'ouvre. Chacune dit où est sa charnière ([px], [py], [pz]), de combien
 * elle bascule ([tilt], autour de x ; [turn], autour de y) ou se lève ([rise]), et d'où sort ce qu'elle cache ([outY], [outZ]).
 */
internal class Hide(val base: Mesh?, val lid: Mesh, val px: Float, val py: Float, val pz: Float, val tilt: Float, val turn: Float, val rise: Float, val outY: Float, val outZ: Float)

internal object Hides {
    private fun lz(f: Shaper.() -> Unit) = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { shape(f) }
    // un pot de terre retourné
    private val pot by lz { look(0xB5653D, Mat.CLAY, 0.86f, bump = 0.6f, tile = 0.8f); ao = { x, y, z -> if (x * x + z * z < 0.09f && y < 0.5f) 0.3f else 1f }; move(0f, 0f, 0.42f); lathe(0.40f, 0f, 0.45f, 0.01f, 0.45f, 0.17f, 0.40f, 0.19f, 0.37f, 0.20f, 0.27f, 0.74f, 0.22f, 0.76f, 0.07f, 0.76f, 0.07f, 0.70f, 0.24f, 0.68f, 0.36f, 0.10f, 0.40f, 0f, seg = 44) }
    // un gros cèpe dont le chapeau se soulève
    private val stem by lz { look(0xEBDDC0, Mat.CLAY, 0.92f, bump = 0.6f, tile = 0.8f); lathe(0f, 0f, 0.24f, 0f, 0.29f, 0.09f, 0.25f, 0.26f, 0.19f, 0.46f, 0.18f, 0.58f, 0f, 0.60f, seg = 32) { a, y -> 0.94f + 0.12f * noise(sn(a) * 2f, cs(a) * 2f + y * 3f, 5) } }
    private val cap by lz { look(0xB04A34, Mat.CLAY, 0.60f, bump = 0.3f, tile = 0.8f); paint = { x, y, z -> if (y < 0.03f) 0xEAD9B8 else { var k = 0f; for (i in 0 until 9) { val a = i * 2.4f; val r = 0.10f + 0.045f * i; val dx = x - sn(a) * r; val dz = z - cs(a) * r; k = maxOf(k, ss(0.075f, 0.055f, kotlin.math.sqrt(dx * dx + dz * dz) + 0.02f * noise(x * 20f, z * 20f, 1))) }; blend(0xA9442F, 0xF3E6CB, k) } }
        move(0f, 0f, 0.42f); lathe(0f, 0.05f, 0.18f, 0.02f, 0.50f, -0.02f, 0.58f, 0.01f, 0.585f, 0.06f, 0.52f, 0.19f, 0.38f, 0.31f, 0.20f, 0.37f, 0f, 0.39f, seg = 54) }
    // un nichoir sur son piquet
    private val nest by lz { look(0x7E5434, Mat.WOOD, 0.7f, bump = 0.7f, tile = 0.6f); keep { move(0f, 0.55f, 0f); box(0.13f, 1.12f, 0.13f, 0.03f) }; look(0xA8743F, Mat.WOOD, 0.66f, bump = 0.7f, tile = 0.6f); keep { move(0f, 1.10f, 0f); box(0.86f, 0.07f, 0.66f, 0.02f) }; keep { move(0f, 1.50f, -0.28f); box(0.78f, 0.80f, 0.06f, 0.02f) }; for (s in intArrayOf(-1, 1)) keep { move(s * 0.37f, 1.50f, 0f); box(0.06f, 0.80f, 0.60f, 0.02f) }; for (d in floatArrayOf(-0.28f, 0.26f)) keep { move(0f, 1.87f, d); plate(floatArrayOf(-0.40f, 0f, 0.40f, 0f, 0f, 0.35f), 0.06f, 0.012f) }
        for (s in intArrayOf(-1, 1)) keep { move(s * 0.25f, 2.08f, 0f); rotZ(-s * 0.72f); look(blend(0x4F6F78, 0x6E8E92, 0.5f), Mat.WOOD, 0.75f, bump = 0.8f, tile = 0.6f); box(0.74f, 0.07f, 0.86f, 0.02f) } }
    private val hatch by lz { look(0xC08E55, Mat.WOOD, 0.62f, bump = 0.7f, tile = 0.6f); keep { move(0.35f, 0.40f, 0f); box(0.69f, 0.78f, 0.055f, 0.02f) }; look(0x2B1D15, Mat.DUST, 0.95f); keep { move(0.35f, 0.48f, 0.029f); rotX(kotlin.math.PI.toFloat() / 2); lathe(0f, 0f, 0.145f, 0f, 0.145f, 0.002f, 0f, 0.003f, seg = 30) }; look(0x8A5A34, Mat.WOOD, 0.7f); keep { move(0.35f, 0.48f, 0.03f); rotX(kotlin.math.PI.toFloat() / 2); lathe(0.145f, 0f, 0.185f, 0f, 0.185f, 0.025f, 0.15f, 0.03f, seg = 30) } }
    // un arrosoir qui bascule
    private val can by lz { look(0x6F8F7A, Mat.STEEL, 0.46f, 0.55f, 0.4f, 0.9f); lathe(0f, 0f, 0.40f, 0f, 0.42f, 0.03f, 0.40f, 0.06f, 0.37f, 0.58f, 0.39f, 0.61f, 0.37f, 0.63f, 0.33f, 0.62f, 0.34f, 0.10f, 0f, 0.08f, seg = 44); tube(floatArrayOf(0.34f, 0.18f, 0f, 0.60f, 0.36f, 0f, 0.84f, 0.76f, 0f), 12, 20) { mixf(0.085f, 0.055f, it) }; keep { move(0.87f, 0.81f, 0f); rotZ(-0.75f); lathe(0f, -0.02f, 0.06f, -0.02f, 0.15f, 0.09f, 0.14f, 0.11f, 0f, 0.13f, seg = 26) }; tube(floatArrayOf(-0.36f, 0.16f, 0f, -0.66f, 0.30f, 0f, -0.62f, 0.62f, 0f, -0.30f, 0.80f, 0f, 0.10f, 0.78f, 0f, 0.30f, 0.60f, 0f), 10, 40) { 0.032f } }
    // un panier à couvercle
    private val basket by lz { look(0xB98C54, Mat.FIBRE, 0.9f, bump = 1f, tile = 1.3f); ao = { x, y, z -> if (x * x + z * z < 0.115f && y > 0.06f) 0.3f else 0.9f }; lathe(0f, 0f, 0.36f, 0f, 0.43f, 0.18f, 0.44f, 0.42f, 0.40f, 0.45f, 0.38f, 0.42f, 0.37f, 0.16f, 0f, 0.06f, seg = 72) { a, y -> 1f + 0.022f * sn(a * 18f + (if (((y + 0.02f) * 14f).toInt() % 2 == 0) 0f else 3.14f)) }; ao = null; look(0x9A6E3C, Mat.FIBRE, 0.9f, bump = 1f, tile = 1.6f); tube(FloatArray(48) { val a = (it / 3) * 2 * PIF / 16; when (it % 3) { 0 -> sn(a) * 0.435f; 1 -> 0.44f; else -> cs(a) * 0.435f } }, 8, 64, loop = true) { 0.034f } }
    private val cover by lz { look(0xC59A60, Mat.FIBRE, 0.9f, bump = 1f, tile = 1.3f); keep { move(0f, 0f, 0.42f); lathe(0.44f, 0f, 0.45f, 0.04f, 0.30f, 0.13f, 0.12f, 0.17f, 0f, 0.175f, seg = 72) { a, _ -> 1f + 0.014f * sn(a * 24f) }; look(0x8A5532, Mat.WOOD, 0.6f); move(0f, 0.21f, 0f); ball(0.065f, 0.055f, 0.065f, 18) } }
    // une pierre moussue
    private val rock by lz { look(0x8D877B, Mat.ROCK, 0.92f, bump = 1f, tile = 0.7f); paint = { x, y, z -> blend(0x958F83, 0x6C7B3C, ss(0.18f, 0.40f, y + 0.25f * (noise(x * 4f, z * 4f, 3) - 0.5f))) }; keep { move(0f, 0.20f, 0.36f); ball(0.52f, 0.33f, 0.42f, 34) { x, y, z -> 0.84f + 0.26f * noise(x * 1.9f + 4f, z * 1.9f + y * 1.4f, 6) } } }

    /** Dans l'ordre des numéros tirés par [TrailMaker]. */
    val all by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { listOf(
        Hide(null, pot, 0f, 0f, -0.42f, -1.15f, 0f, 0.10f, 0.42f, 0.10f), Hide(stem, cap, 0f, 0.57f, -0.42f, -0.95f, 0f, 0.10f, 1.02f, 0.10f), Hide(nest, hatch, -0.35f, 1.11f, 0.30f, 0f, -2.0f, 0f, 1.52f, 0.45f),
        Hide(null, can, 0f, 0f, 0f, 0.34f, 0.5f, 0.62f, 0.40f, 0.12f), Hide(basket, cover, 0f, 0.45f, -0.42f, -1.35f, 0f, 0f, 0.86f, 0.12f), Hide(null, rock, 0f, 0f, -0.40f, -0.95f, 0f, 0.06f, 0.44f, 0.12f)) }
    /** L'étiquette de bois où sont peints la forme et le chiffre. */
    val tag by lz { look(0xE2C594, Mat.WOOD, 0.7f, bump = 0.5f, tile = 0.8f); val w = 0.58f; val h = 0.36f; val q = 0.13f; plate(floatArrayOf(-w + q, -h, w - q, -h, w, -h + q, w, h - q, w - q, h, -w + q, h, -w, h - q, -w, -h + q), 0.07f, 0.018f); look(0x8A5A34, Mat.WOOD, 0.7f); keep { move(0f, 0f, 0.036f); box(0.022f, 0.50f, 0.008f, 0.004f, 1) } }

    // ------------------------------------------------------------------ les petites surprises, qui pointent le nez
    val frog by lz { look(0x7FA045, Mat.CLAY, 0.52f, bump = 0.4f, tile = 1f); paint = { _, y, z -> blend(0x7A9C42, 0xE4DDA6, ss(0.02f, -0.10f, y - 0.4f * ss(0.1f, 0.3f, z) * 0.2f)) }; ball(0.26f, 0.19f, 0.24f, 30); look(0x7FA045, Mat.CLAY, 0.52f, bump = 0.4f); for (s in intArrayOf(-1, 1)) { keep { move(s * 0.13f, 0.15f, 0.08f); ball(0.095f, 0.095f, 0.09f, 20) }; keep { move(s * 0.24f, -0.12f, 0.12f); ball(0.07f, 0.05f, 0.09f, 14) } }
        for (s in intArrayOf(-1, 1)) { look(0xE9C247, Mat.DUST, 0.25f, bump = 0f); keep { move(s * 0.135f, 0.165f, 0.125f); ball(0.066f, 0.066f, 0.05f, 18) }; look(0x17130F, Mat.DUST, 0.12f, bump = 0f); keep { move(s * 0.135f, 0.165f, 0.158f); ball(0.044f, 0.030f, 0.024f, 14) } }; look(0x4F6A2A, Mat.DUST, 0.7f); tube(floatArrayOf(-0.16f, 0.015f, 0.185f, -0.08f, -0.035f, 0.226f, 0f, -0.048f, 0.238f, 0.08f, -0.035f, 0.226f, 0.16f, 0.015f, 0.185f), 6, 20) { 0.007f } }
    val snail by lz { look(0xE0C49A, Mat.CLAY, 0.55f, bump = 0.4f); tube(floatArrayOf(-0.34f, -0.13f, 0f, -0.12f, -0.10f, 0f, 0.12f, -0.08f, 0f, 0.26f, 0.05f, 0.02f, 0.30f, 0.14f, 0.03f), 14, 30, flat = 1.2f) { 0.035f + 0.055f * sn(PIF * minOf(1f, it * 0.9f + 0.1f)) }; keep { move(0.31f, 0.16f, 0.03f); ball(0.075f, 0.075f, 0.075f, 18) }; for (s in intArrayOf(-1, 1)) { tube(floatArrayOf(0.33f, 0.20f, 0.03f + s * 0.03f, 0.36f, 0.28f, 0.03f + s * 0.06f, 0.38f, 0.34f, 0.03f + s * 0.07f), 6, 10) { 0.011f }; look(0x17130F, Mat.DUST, 0.12f, bump = 0f); keep { move(0.385f, 0.35f, 0.03f + s * 0.07f); ball(0.032f, 0.032f, 0.032f, 12) }; look(0xE0C49A, Mat.CLAY, 0.55f, bump = 0.4f) }
        look(0xA9643A, Mat.CLAY, 0.42f, bump = 0.5f); paint = { x, y, _ -> blend(0x8E4F30, 0xE0AE6C, 0.5f + 0.5f * sn(38f * kotlin.math.sqrt(x * x + y * y))) }; keep { move(-0.06f, 0.12f, 0f); rotY(0.15f); ball(0.21f, 0.21f, 0.12f, 30); paint = null; look(0xD9975A, Mat.CLAY, 0.40f, bump = 0.4f)
            // la spirale, qui grossit en sortant : c'est elle qui fait reconnaître l'escargot
            val coil = FloatArray(40 * 3) { val t = (it / 3) / 39f; val a = -0.9f - t * 2.15f * TAU; val r = 0.012f + 0.175f * t; when (it % 3) { 0 -> cs(a) * r; 1 -> sn(a) * r; else -> 0.125f - 0.085f * t * t } }; tube(coil, 10, 90) { 0.024f + 0.034f * it } } }
    val chick by lz { look(0xF0C65A, Mat.FIBRE, 0.95f, bump = 0.35f, tile = 2.6f); paint = { _, y, _ -> blend(0xEDBE4E, 0xFBE9B4, ss(0f, -0.18f, y)) }; ball(0.25f, 0.235f, 0.235f, 30) { x, y, z -> 0.99f + 0.02f * noise(x * 7f + z * 5f, y * 7f, 3) }; paint = null; for (s in intArrayOf(-1, 1)) keep { move(s * 0.235f, -0.03f, -0.02f); rotZ(s * 0.35f); ball(0.05f, 0.12f, 0.12f, 16) }; for (k in 0..2) tube(floatArrayOf((k - 1) * 0.02f, 0.21f, 0f, (k - 1) * 0.045f, 0.29f, -0.01f, (k - 1) * 0.09f, 0.33f, -0.03f), 6, 10) { 0.013f * (1.1f - it) }
        look(0xDE8230, Mat.CLAY, 0.5f, bump = 0.2f); keep { move(0f, 0.0f, 0.225f); rotX(PIF / 2); lathe(0f, 0f, 0.052f, 0f, 0.035f, 0.05f, 0f, 0.10f, seg = 16) }; look(0x17110D, Mat.DUST, 0.10f, bump = 0f); for (s in intArrayOf(-1, 1)) keep { move(s * 0.098f, 0.065f, 0.195f); ball(0.032f, 0.036f, 0.022f, 16) } }
    val bug by lz { look(0xB93A28, Mat.DUST, 0.30f, bump = 0f); paint = { x, y, z -> var k = ss(0.012f, 0.006f, kotlin.math.abs(x)); for (i in 0..5) { val s = if (i % 2 == 0) -1 else 1; val a = x - s * (0.07f + 0.02f * (i / 2 % 2)); val b = z + 0.09f - (i / 2) * 0.085f; k = maxOf(k, ss(0.034f, 0.026f, kotlin.math.sqrt(a * a + b * b))) }; blend(0xBB3B28, 0x1C1512, k) }; ball(0.17f, 0.12f, 0.19f, 30); look(0x1C1512, Mat.DUST, 0.35f, bump = 0f); keep { move(0f, -0.005f, 0.17f); ball(0.085f, 0.075f, 0.07f, 18) }; for (s in intArrayOf(-1, 1)) { look(0xF6F0E2, Mat.DUST, 0.2f, bump = 0f); keep { move(s * 0.042f, 0.022f, 0.225f); ball(0.022f, 0.026f, 0.014f, 12) }; look(0x1C1512, Mat.DUST, 0.35f, bump = 0f); tube(floatArrayOf(s * 0.03f, 0.05f, 0.20f, s * 0.06f, 0.12f, 0.24f, s * 0.09f, 0.14f, 0.27f), 5, 10) { 0.007f } } }
    val guests by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { listOf(frog, snail, bug) }
    fun warm() { all; tag; guests; chick }
}
