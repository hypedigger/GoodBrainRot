package com.goodbrainrot.app.ui.dino

import com.goodbrainrot.app.ui.dino.Bones.CHEST
import com.goodbrainrot.app.ui.dino.Bones.EAR
import com.goodbrainrot.app.ui.dino.Bones.HEAD
import com.goodbrainrot.app.ui.dino.Bones.HIPS
import com.goodbrainrot.app.ui.dino.Bones.JAW
import com.goodbrainrot.app.ui.dino.Bones.LOOSE
import com.goodbrainrot.app.ui.dino.Bones.NECK
import com.goodbrainrot.app.ui.dino.Bones.TAIL
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Les compagnons à poil et à plumes : un chiot sauveteur dans sa tenue, un chat tigré gris, un petit manchot bleu à écharpe, un
// bébé tigre. Personnages originaux de l'appli, sculptés comme les dinosaures (même squelette, même visage dessiné au pixel).
// ===========================================================================
internal object Companions {
    private const val FU = Bones.LEG; private const val FL = FU + 1; private const val FF = FU + 2
    private const val RU = Bones.LEG + 6; private const val RL = RU + 1; private const val RF = RU + 2
    private const val TWO_PI = 2f * PI.toFloat()

    fun of(s: Species): Plan = when (s) { Species.PUP -> PUP; Species.CAT -> CAT; Species.PEN -> PEN; else -> TIG }

    private fun v(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)
    private fun bodyPart(p: List<Prim>, h: Float, t: Tone) = Part({ x, y, z -> blend(p, x, y, z) }, Sculpt.box(p), h, Hold.BODY, furry = true, tone = t)
    private fun headPart(p: List<Prim>, h: Float, t: Tone) = Part({ x, y, z -> blend(p, x, y, z) }, Sculpt.box(p), h, Hold.HEAD, furry = true, tone = t)
    private fun piece(p: List<Prim>, h: Float, bone: Int, head: Boolean, furry: Boolean = false, t: Tone) = Part({ x, y, z -> blend(p, x, y, z) }, Sculpt.box(p), h, Hold.BONE, bone, head, furry, tone = t)
    /** Un tissu ou un cuir posé sur la peau : le champ d'en dessous, gonflé de [thick], là où [where] est négatif. */
    private fun cloth(p: List<Prim>, thick: Float, box: FloatArray, h: Float, hold: Hold, where: Field, t: Tone) = Part({ x, y, z -> smax(blend(p, x, y, z) - thick, where.at(x, y, z), 0.022f) }, box, h, hold, tone = t)
    private fun ring(d: Float, period: Float, thr: Float) = (cos(TWO_PI * d / period) - thr) * period / TWO_PI

    /** Une queue tout en courbe par cinq points (y, z) : quatre os, trois boudins chacun. */
    private fun tail(k: Float, p: FloatArray, r: FloatArray): Array<Prim> {
        fun at(i: Int, u: Float, c: Int): Float { fun q(j: Int): Float { return p[j.coerceIn(0, 4) * 2 + c] }
            val a = q(i - 1); val b = q(i); val d = q(i + 1); val e = q(i + 2); return 0.5f * (2f * b + (d - a) * u + (2f * a - 5f * b + 4f * d - e) * u * u + (3f * b - a - 3f * d + e) * u * u * u) }
        return Array(12) { n -> val i = n / 3; val u = (n % 3) / 3f; val w = u + 1f / 3f; roll(TAIL + i, if (n == 0) k else 0.012f, 0f, at(i, u, 0), at(i, u, 1), 0f, at(i, w, 0), at(i, w, 1), r[i] + (r[i + 1] - r[i]) * u, r[i] + (r[i + 1] - r[i]) * w) }
    }

    /** Une patte ronde : la paume et quatre doigts, qui se fondent à peine. */
    private fun paw(b: Int, x: Float, z: Float, s: Float): List<Prim> = listOf(
        ball(b, 0.05f, x, 0.058f * s, z, 0.078f * s, 0.058f * s, 0.095f * s),
        ball(b, 0.016f, x - 0.050f * s, 0.040f * s, z + 0.070f * s, 0.032f * s, 0.040f * s, 0.044f * s), ball(b, 0.014f, x - 0.017f * s, 0.044f * s, z + 0.092f * s, 0.032f * s, 0.044f * s, 0.044f * s),
        ball(b, 0.014f, x + 0.019f * s, 0.044f * s, z + 0.090f * s, 0.032f * s, 0.044f * s, 0.044f * s), ball(b, 0.014f, x + 0.052f * s, 0.040f * s, z + 0.066f * s, 0.032f * s, 0.040f * s, 0.044f * s))

    /** Trois moustaches de chaque côté : des fils qui s'affinent et retombent un peu. */
    private fun whiskers(y: Float, z: Float, x: Float, len: Float): Part {
        val p = (0..2).map { i -> val a = (1 - i) * 0.24f; val y0 = y + (1 - i) * 0.017f; val x0 = x - abs(i - 1) * 0.010f; floatArrayOf(x0, y0, z, x0 + len * 0.52f, y0 + a * len * 0.6f + 0.022f, z + 0.012f, x0 + len, y0 + a * len - 0.020f, z - 0.085f) }
        return Part({ _, _, _ -> 9f }, floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f), 1f, Hold.BONE, HEAD, head = true, ready = Sculpt.threads(p, 0.0030f)) { _, _, _, _, _, _ -> paint(0xFFFFFFL); gloss = 0.16f }
    }

    // ------------------------------------------------------------------------------------------------------------- le chiot
    private val PUP by lazy { pup(true, 1.17f) }
    /** Les deux mêmes chez la mascotte : le chien sans sa tenue, et tous deux la tête un peu moins grosse. */
    val HOUSE_DOG by lazy { pup(false, 1.03f) }
    val HOUSE_CAT by lazy { cat(1.02f) }
    private fun pup(dressed: Boolean, big: Float): Plan {
        val coat = 0xD98E45L; val deep = 0xA85F2AL; val cream = 0xFFF1DAL; val ear = 0x7A4424L; val plum = 0x5A3F7AL; val saffron = 0xF5A93BL; val linen = 0xFFF0D2L
        val body = listOf(
            ball(HIPS, 0f, 0f, 0.430f, -0.10f, 0.205f, 0.195f, 0.250f), ball(CHEST, 0.14f, 0f, 0.450f, 0.13f, 0.215f, 0.225f, 0.205f), ball(HIPS, 0.12f, 0f, 0.440f, -0.25f, 0.195f, 0.195f, 0.175f),
            roll(NECK, 0.14f, 0f, 0.55f, 0.20f, 0f, 0.72f, 0.29f, 0.155f, 0.155f),
            *tail(0.07f, floatArrayOf(0.53f, -0.38f, 0.64f, -0.50f, 0.77f, -0.545f, 0.885f, -0.51f, 0.95f, -0.425f), floatArrayOf(0.058f, 0.056f, 0.057f, 0.050f, 0.026f)),
            roll(FU, 0.09f, 0.125f, 0.385f, 0.185f, 0.142f, 0.230f, 0.180f, 0.098f, 0.074f), roll(FL, 0.05f, 0.142f, 0.230f, 0.180f, 0.145f, 0.085f, 0.190f, 0.074f, 0.068f),
            roll(RU, 0.10f, 0.120f, 0.385f, -0.255f, 0.145f, 0.235f, -0.205f, 0.128f, 0.088f), roll(RL, 0.05f, 0.145f, 0.235f, -0.205f, 0.148f, 0.085f, -0.265f, 0.080f, 0.066f)) +
            paw(FF, 0.147f, 0.205f, 1.10f) + paw(RF, 0.150f, -0.245f, 1.10f)
        val head = listOf(
            ball(HEAD, 0f, 0f, 0.935f, 0.37f, 0.262f, 0.240f, 0.245f), ball(HEAD, 0.10f, 0.115f, 0.850f, 0.46f, 0.150f, 0.125f, 0.145f), ball(HEAD, 0.08f, 0f, 0.860f, 0.585f, 0.112f, 0.090f, 0.130f),
            ball(HEAD, 0.030f, 0.048f, 0.845f, 0.660f, 0.070f, 0.060f, 0.072f), ball(HEAD, 0.030f, 0f, 0.785f, 0.605f, 0.080f, 0.048f, 0.095f), ball(HEAD, 0.05f, 0.118f, 0.955f, 0.555f, 0.066f, 0.076f, 0.055f))
        val face = Face(
            eye = floatArrayOf(0.122f, 0.962f, 0.605f, 0.10f), axis = floatArrayOf(0.3420f, 0.0500f, 0.9384f), eyeR = floatArrayOf(0.053f, 0.066f), iris = floatArrayOf(0.52f, 0.27f, 0.12f),
            cheek = floatArrayOf(0.205f, 0.870f, 0.560f, 0.060f), nose = floatArrayOf(0f, 9f, 0.740f, 0.008f), brow = floatArrayOf(0f, 9f, 0.02f, 4f, 0f, 0.01f),
            mouth = floatArrayOf(0.545f, 0.793f, 0.040f, 1.00f), open = floatArrayOf(0.046f, 19f, 0.056f), lip = 0.022f)
        // ---- la tenue : gilet prune à liserés safran et bande claire, casquette assortie, sac à dos, écusson rond à cœur
        val vest = Field { x, y, z -> max(max(-0.175f - z, 0.262f - y + 0.07f * smooth(0.09f, 0.02f, abs(x))), max((y - 0.55f) * 0.88f + (z - 0.20f) * 0.47f - 0.075f, if (z > 0.16f) (y - 0.470f - 1.05f * abs(x)) * 0.68f else -1f)) }
        val dome = Field { _, y, z -> 1.078f + 0.16f * (z - 0.40f) - y }
        val capTop = listOf(ball(HEAD, 0f, 0f, 0.965f, 0.375f, 0.272f, 0.262f, 0.262f))
        val brim = listOf(egg(HEAD, 0f, 0f, 1.096f, 0.605f, 0.165f, 0.017f, 0.110f, 14f))
        val pack = Field { x, y, z -> val a = box(x, y - 0.735f, z + 0.045f, 0.135f, 0.092f, 0.140f, 0.062f); val c = box(x, y - 0.715f, z + 0.185f, 0.092f, 0.058f, 0.040f, 0.030f); val s = box(abs(x) - 0.140f, y - 0.700f, z + 0.045f, 0.034f, 0.052f, 0.080f, 0.030f); smin(smin(a, c, 0.010f), s, 0.010f) }
        val blanket = listOf(roll(CHEST, 0f, 0f, 0.862f, -0.045f, 0.150f, 0.862f, -0.045f, 0.058f, 0.058f))
        val badge = listOf(egg(CHEST, 0f, 0f, 0.400f, 0.369f, 0.060f, 0.060f, 0.018f, 12f))
        fun heart(u: Float, w: Float): Float { val a = abs(u) / 0.030f; val b = (w + 0.002f) / 0.030f; val e = b - 0.62f * sqrt(min(a, 1.2f)); return (1f - sqrt(a * a + e * e * 1.15f)) * 0.022f }
        return Plan(Species.PUP, body, head, emptyList(), emptyList(), emptyList(), emptyList(), face, pivot = v(0f, 0.72f, 0.30f), headSize = big,
            neck = listOf(v(0f, 0.55f, 0.20f)), tail = listOf(v(0f, 0.53f, -0.38f), v(0f, 0.64f, -0.50f), v(0f, 0.77f, -0.545f), v(0f, 0.885f, -0.51f)),
            front = arrayOf(v(0.125f, 0.385f, 0.185f), v(0.142f, 0.230f, 0.180f), v(0.145f, 0.085f, 0.190f)), rear = arrayOf(v(0.120f, 0.385f, -0.255f), v(0.145f, 0.235f, -0.205f), v(0.148f, 0.085f, -0.265f)),
            skin = coat, dark = deep, light = cream, ink = 0x3A201AL, brow = deep, crest = plum, crestIn = plum, crestEdge = saffron, shell = 0xD9A86CL, shellSpot = plum,
            spots = FloatArray(0), bib = FloatArray(0), chin = FloatArray(0), pace = 1.12f, tall = 0.98f,
            rig = Rig(reach = 0.93f, mouth = 0.76f, hips = v(0f, 0.445f, -0.25f), chest = v(0f, 0.465f, 0.04f), ear = v(0.205f, 1.075f, 0.34f), trot = true, quick = 1.28f, bob = 1.7f, wag = 1.7f, flop = true, start = 0.46f, low = 0.13f, nap = floatArrayOf(84f, 8f, 18f, 0f)),
            coat = Coat(listOf(
                bodyPart(body, 0.0205f) { x, y, z, nx, ny, nz ->
                    val ax = abs(x); paint(coat); mix(deep, 0.45f * smooth(0.55f, 1f, ny) * smooth(0.22f, 0.05f, ax))
                    val belly = smooth(-0.05f, 0.65f, -ny + (if (z > 0.1f) 0.75f * nz else 0f)) * smooth(0.21f, 0.11f, ax); val socks = smooth(0.205f, 0.165f, y + 0.012f * wave(x, y, z)); val tip = smooth(0.80f, 0.86f, y) * smooth(-0.2f, -0.3f, z)
                    mix(cream, max(belly, max(socks, tip))); gloss = 0.05f
                    fur = (0.62f + 0.38f * smooth(-0.40f, -0.52f, z) * smooth(0.55f, 0.65f, y)) * lerp(0.30f, 1f, smooth(0.08f, 0.24f, y)) * (if (dressed) smooth(-0.004f, 0.030f, vest.at(x, y, z)) else 1f)
                },
                headPart(head, 0.0150f) { x, y, z, _, ny, _ ->
                    val ax = abs(x); paint(coat); mix(deep, 0.35f * smooth(0.6f, 1f, ny))
                    val blaze = smooth(0.012f, -0.012f, ax - 0.024f - 0.20f * smooth(1.02f, 0.80f, y) + 0.008f * wave(x, y, z)) * smooth(0.47f, 0.52f, z); val chin = smooth(0.815f, 0.780f, y)
                    mix(cream, max(blaze, chin)); gloss = 0.05f; fur = 0.58f * face.bare(x, y, z) * lerp(0.45f, 1f, smooth(0.66f, 0.50f, z)) * (if (dressed) smooth(-0.004f, 0.022f, dome.at(x, y, z)) else 1f)
                },
                piece(listOf(egg(EAR, 0f, 0.262f, 0.940f, 0.365f, 0.040f, 0.165f, 0.095f, 4f, 0f, 9f), egg(EAR, 0.05f, 0.215f, 1.060f, 0.350f, 0.050f, 0.050f, 0.070f)), 0.0150f, EAR, head = true, furry = true) { x, y, z, nx, _, _ ->
                    paint(ear); mix(0x9A5A30L, 0.5f * smooth(0.95f, 1.08f, y)); if (nx * x < 0f) mix(0xD79A82L, 0.45f); gloss = 0.05f; fur = 0.70f },
                piece(listOf(ball(HEAD, 0f, 0f, 0.893f, 0.722f, 0.043f, 0.030f, 0.030f), ball(HEAD, 0.02f, 0f, 0.872f, 0.728f, 0.018f, 0.020f, 0.020f)), 0.0085f, HEAD, head = true) { _, _, _, _, _, _ -> paint(0x33211FL); gloss = 0.50f },
            ) + if (!dressed) listOf(
                // chez lui : un collier de cuir et sa médaille
                cloth(body, 0.022f, floatArrayOf(-0.26f, 0.46f, 0.06f, 0.26f, 0.86f, 0.54f), 0.0125f, Hold.BODY, { _, y, z -> abs((y - 0.628f) * 0.83f + (z - 0.262f) * 0.55f) - 0.022f }) { _, _, _, _, _, _ -> paint(0x3E8E8AL); gloss = 0.10f },
                piece(listOf(egg(NECK, 0f, 0f, 0.505f, 0.440f, 0.036f, 0.038f, 0.012f, -28f)), 0.0075f, NECK, head = false) { _, _, _, _, _, _ -> paint(0xF2C04AL); gloss = 0.40f }
            ) else listOf(
                cloth(body, 0.026f, floatArrayOf(-0.32f, 0.16f, -0.24f, 0.32f, 0.80f, 0.45f), 0.0165f, Hold.BODY, vest) { x, y, z, _, _, _ ->
                    paint(plum); band = 0.027f - abs(z + 0.030f); mark = vest.at(x, y, z) + 0.020f; gloss = 0.06f },
                cloth(capTop, 0f, floatArrayOf(-0.31f, 0.98f, 0.07f, 0.31f, 1.27f, 0.68f), 0.0150f, Hold.HEAD, dome) { x, y, z, _, _, _ -> paint(plum); band = 0.028f - abs(x); mark = dome.at(x, y, z) + 0.018f; gloss = 0.06f },
                piece(brim, 0.0085f, HEAD, head = true) { x, _, z, _, _, _ -> paint(plum); val u = x / 0.165f; val w = (z - 0.605f) / 0.110f; mark = (sqrt(u * u + w * w) - 0.90f) * 0.12f; gloss = 0.06f },
                piece(listOf(ball(HEAD, 0f, 0f, 1.228f, 0.375f, 0.026f, 0.018f, 0.026f)), 0.0085f, HEAD, head = true) { _, _, _, _, _, _ -> paint(saffron); gloss = 0.08f },
                Part(pack, floatArrayOf(-0.21f, 0.60f, -0.27f, 0.21f, 0.86f, 0.13f), 0.0125f, Hold.BONE, CHEST) { x, y, z, _, _, _ -> paint(plum); mark = if (z < -0.19f) abs(y - 0.735f) - 0.007f else if (abs(x) > 0.137f) abs(y - 0.715f) - 0.006f else abs(z + 0.045f) - 0.014f; gloss = 0.06f },
                piece(blanket, 0.0125f, CHEST, head = false) { x, y, z, _, _, _ -> paint(plum); band = abs(abs(x) - 0.085f) - 0.013f; gloss = 0.05f },
                piece(badge, 0.0045f, CHEST, head = false) { x, y, _, _, _, _ -> paint(0xFFF8E8L); mark = sqrt(x * x + (y - 0.400f) * (y - 0.400f)) - 0.051f; mix(0xE4503FL, smooth(-0.001f, 0.0025f, heart(x, y - 0.400f))); gloss = 0.18f }
            ), long = 0.050f, fine = 96f, lay = 0.95f, mark = deep, trimA = saffron, trimB = linen))
    }

    // -------------------------------------------------------------------------------------------------------------- le chat
    private val CAT by lazy { cat(1.16f) }
    private fun cat(big: Float): Plan {
        val coat = 0x8E9DB0L; val stripe = 0x55647CL; val white = 0xFFFAF2L; val pink = 0xF2A3A0L; val coral = 0xF0705AL; val hollow = cup(0.018f, 0.180f, 1.085f, 0.455f, 0.050f, 0.100f, 0.056f, 0f, 14f, -18f)
        val body = listOf(
            ball(HIPS, 0f, 0f, 0.415f, -0.10f, 0.170f, 0.165f, 0.265f), ball(CHEST, 0.12f, 0f, 0.430f, 0.13f, 0.170f, 0.175f, 0.180f), ball(HIPS, 0.11f, 0f, 0.425f, -0.27f, 0.168f, 0.168f, 0.160f),
            roll(NECK, 0.12f, 0f, 0.51f, 0.20f, 0f, 0.66f, 0.30f, 0.125f, 0.122f),
            *tail(0.06f, floatArrayOf(0.49f, -0.39f, 0.55f, -0.57f, 0.69f, -0.70f, 0.87f, -0.735f, 1.02f, -0.66f), floatArrayOf(0.045f, 0.042f, 0.041f, 0.040f, 0.032f)),
            roll(FU, 0.07f, 0.095f, 0.375f, 0.175f, 0.105f, 0.225f, 0.165f, 0.078f, 0.056f), roll(FL, 0.04f, 0.105f, 0.225f, 0.165f, 0.106f, 0.080f, 0.180f, 0.056f, 0.051f),
            roll(RU, 0.09f, 0.095f, 0.375f, -0.270f, 0.118f, 0.230f, -0.210f, 0.112f, 0.072f), roll(RL, 0.04f, 0.118f, 0.230f, -0.210f, 0.118f, 0.080f, -0.275f, 0.062f, 0.050f)) +
            paw(FF, 0.107f, 0.190f, 0.86f) + paw(RF, 0.120f, -0.258f, 0.86f)
        val head = listOf(
            ball(HEAD, 0f, 0f, 0.875f, 0.39f, 0.262f, 0.218f, 0.222f), ball(HEAD, 0.10f, 0.130f, 0.815f, 0.455f, 0.130f, 0.108f, 0.125f), ball(HEAD, 0.07f, 0f, 0.835f, 0.570f, 0.075f, 0.066f, 0.075f),
            ball(HEAD, 0.030f, 0.046f, 0.798f, 0.605f, 0.062f, 0.050f, 0.054f), ball(HEAD, 0.025f, 0f, 0.752f, 0.580f, 0.056f, 0.036f, 0.056f), ball(HEAD, 0.05f, 0.118f, 0.893f, 0.545f, 0.070f, 0.074f, 0.048f),
            roll(EAR, 0.045f, 0.150f, 1.020f, 0.385f, 0.205f, 1.185f, 0.380f, 0.092f, 0.018f), egg(EAR, 0.03f, 0.160f, 1.060f, 0.370f, 0.080f, 0.090f, 0.045f, 0f, 0f, -16f), hollow)
        val face = Face(
            eye = floatArrayOf(0.122f, 0.895f, 0.590f, 0.16f), axis = floatArrayOf(0.3600f, 0.0500f, 0.9316f), eyeR = floatArrayOf(0.062f, 0.066f), iris = floatArrayOf(0.50f, 0.78f, 0.44f, 0.60f),
            cheek = floatArrayOf(0.205f, 0.820f, 0.550f, 0.052f), nose = floatArrayOf(0f, 9f, 0.660f, 0.008f), brow = floatArrayOf(0f, 9f, 0.02f, 4f, 0f, 0.01f),
            mouth = floatArrayOf(0.535f, 0.763f, 0.024f, 0.78f), open = floatArrayOf(0.036f, 17f, 0.038f), lip = 0.018f)
        fun tabby(x: Float, y: Float, z: Float): Float {
            val ax = abs(x); val w = wave(x, y, z); if (z < -0.40f || (y > 0.60f && z < -0.3f)) { val d = sqrt((y - 0.47f) * (y - 0.47f) + (z + 0.36f) * (z + 0.36f)); return if (d > 0.62f) 0.03f else ring(d + 0.004f * w, 0.125f, 0.25f) }
            if (y < 0.27f) return ring(y + 0.006f * w, 0.085f, 0.55f + 1.2f * smooth(0.16f, 0.10f, y))
            return max(ring(z + 0.18f * (y - 0.45f) + 0.018f * w, 0.120f, lerp(0.35f, 1.15f, smooth(0.50f, 0.34f, y))), 0.022f - ax - 0.4f * max(0f, 0.55f - y))
        }
        return Plan(Species.CAT, body, head, emptyList(), emptyList(), emptyList(), emptyList(), face, pivot = v(0f, 0.66f, 0.31f), headSize = big,
            neck = listOf(v(0f, 0.51f, 0.20f)), tail = listOf(v(0f, 0.49f, -0.39f), v(0f, 0.55f, -0.57f), v(0f, 0.69f, -0.70f), v(0f, 0.87f, -0.735f)),
            front = arrayOf(v(0.095f, 0.375f, 0.175f), v(0.105f, 0.225f, 0.165f), v(0.106f, 0.080f, 0.180f)), rear = arrayOf(v(0.095f, 0.375f, -0.270f), v(0.118f, 0.230f, -0.210f), v(0.118f, 0.080f, -0.275f)),
            skin = coat, dark = stripe, light = white, ink = 0x33242CL, brow = stripe, crest = coral, crestIn = coral, crestEdge = coral, shell = 0xD9A86CL, shellSpot = coral,
            spots = FloatArray(0), bib = FloatArray(0), chin = FloatArray(0), pace = 1f, tall = 0.92f,
            rig = Rig(reach = 0.86f, mouth = 0.71f, hips = v(0f, 0.430f, -0.27f), chest = v(0f, 0.445f, 0.04f), ear = v(0.155f, 1.035f, 0.385f), quick = 1.12f, bob = 0.7f, sway = 0.6f, wag = 0.42f, start = 0.46f, low = 0.15f, nap = floatArrayOf(52f, 12f, 14f, 6f)),
            coat = Coat(listOf(
                bodyPart(body, 0.0190f) { x, y, z, _, ny, nz ->
                    val ax = abs(x); paint(coat); mix(0x6F7F96L, 0.40f * smooth(0.5f, 1f, ny)); val w = wave(x, y, z)
                    val belly = smooth(0.0f, 0.6f, -ny + (if (z > 0.1f) 0.95f * nz else 0f)) * smooth(0.165f, 0.085f, ax + 0.01f * w); val socks = smooth(0.135f, 0.115f, y + 0.012f * w); val lit = max(belly, socks)
                    mix(white, lit); gloss = 0.05f; mark = tabby(x, y, z) - 0.06f * lit; fur = 0.60f * lerp(0.28f, 1f, smooth(0.07f, 0.22f, y))
                },
                headPart(head, 0.0135f) { x, y, z, _, ny, nz ->
                    val ax = abs(x); val w = wave(x, y, z); paint(coat); mix(0x6F7F96L, 0.35f * smooth(0.6f, 1f, ny))
                    val muzzle = smooth(0.012f, -0.012f, sqrt((ax * 0.86f) * (ax * 0.86f) + (y - 0.775f) * (y - 0.775f)) - 0.098f + 0.006f * w) * smooth(0.44f, 0.50f, z); val bridge = smooth(0.010f, -0.008f, ax - 0.020f) * smooth(0.93f, 0.90f, y) * smooth(0.45f, 0.5f, z); val chin = smooth(0.760f, 0.725f, y)
                    val lit = max(muzzle, max(bridge, chin)); mix(white, lit); gloss = 0.05f
                    // le « M » des chats tigrés, puis des rayures en arc, de plus en plus loin du museau
                    val back = smooth(0.42f, 0.22f, z); val d = sqrt(x * x + (y - 0.80f) * (y - 0.80f) + (z - 0.60f) * (z - 0.60f)) + back * 0.62f * (1.03f - y); val m = if (z > 0.40f && y > 0.93f && d < 0.325f) max(stroke(ax, y, 0f, 1.070f, 0f, 0.985f, 0.011f, 0.004f), max(stroke(ax, y, 0.052f, 1.075f, 0.040f, 0.965f, 0.013f, 0.004f), stroke(ax, y, 0.105f, 1.060f, 0.082f, 0.995f, 0.011f, 0.003f))) else -0.02f
                    mark = max(m, if (d > 0.27f) ring(d + 0.010f * w, 0.112f, 0.40f + 1.2f * smooth(0.02f, 0.10f, 0.335f - d) * smooth(0.85f, 0.90f, y)) else -0.02f) - 0.06f * lit
                    val inside = smooth(0.012f, 0.003f, abs(hollow.dist(ax, y, z))) * smooth(1.00f, 1.03f, y); if (inside > 0f) { mix(pink, inside); mark = min(mark, -0.02f * inside) }
                    fur = 0.56f * face.bare(x, y, z) * lerp(0.40f, 1f, smooth(0.60f, 0.48f, z)) * (1f - 0.75f * inside) * lerp(1f, 0.45f, smooth(1.05f, 1.15f, y))
                },
                piece(listOf(egg(HEAD, 0f, 0f, 0.828f, 0.650f, 0.027f, 0.017f, 0.017f), ball(HEAD, 0.015f, 0f, 0.815f, 0.652f, 0.011f, 0.014f, 0.012f)), 0.0065f, HEAD, head = true) { _, _, _, _, _, _ -> paint(0xE98A8AL); gloss = 0.34f },
                whiskers(0.800f, 0.628f, 0.082f, 0.205f),
                // un collier corail et son grelot
                cloth(body, 0.020f, floatArrayOf(-0.22f, 0.44f, 0.08f, 0.22f, 0.80f, 0.48f), 0.0125f, Hold.BODY, { _, y, z -> abs((y - 0.600f) * 0.83f + (z - 0.255f) * 0.55f) - 0.021f }) { _, _, _, _, _, _ -> paint(coral); gloss = 0.12f },
                piece(listOf(ball(NECK, 0f, 0f, 0.505f, 0.405f, 0.036f, 0.036f, 0.036f)), 0.0085f, NECK, head = false) { x, y, z, _, _, _ -> paint(0xF7C548L); if (abs(y - 0.500f) < 0.0045f) paint(0xC08A20L); if (y < 0.500f && abs(x) < 0.0050f && z > 0.40f) paint(0x5A3B12L); gloss = 0.42f }
            ), long = 0.042f, fine = 108f, lay = 1.0f, mark = stripe))
    }

    // ----------------------------------------------------------------------------------------------------- le petit manchot
    private val PEN by lazy {
        val coat = 0x5F83B8L; val deep = 0x3D5C93L; val white = 0xFFFBF2L; val beak = 0xF08A5AL; val feet = 0xF29A62L; val sun = 0xF7BE45L; val teal = 0x2F9C95L
        val body = listOf(
            ball(HIPS, 0f, 0f, 0.385f, 0.00f, 0.290f, 0.310f, 0.262f), ball(CHEST, 0.20f, 0f, 0.560f, 0.010f, 0.232f, 0.230f, 0.212f), roll(NECK, 0.14f, 0f, 0.66f, 0.01f, 0f, 0.80f, 0.02f, 0.175f, 0.165f),
            roll(RU, 0.08f, 0.120f, 0.215f, 0.010f, 0.130f, 0.130f, 0.030f, 0.100f, 0.075f), roll(RL, 0.04f, 0.130f, 0.130f, 0.030f, 0.130f, 0.075f, 0.020f, 0.070f, 0.052f),
            roll(TAIL, 0.10f, 0f, 0.215f, -0.200f, 0f, 0.165f, -0.285f, 0.090f, 0.055f), roll(TAIL + 1, 0.05f, 0f, 0.165f, -0.285f, 0f, 0.140f, -0.345f, 0.055f, 0.022f))
        val head = listOf(
            ball(HEAD, 0f, 0f, 0.985f, 0.030f, 0.248f, 0.226f, 0.232f), ball(HEAD, 0.10f, 0.110f, 0.920f, 0.090f, 0.140f, 0.120f, 0.140f), ball(HEAD, 0.05f, 0.105f, 0.995f, 0.205f, 0.066f, 0.070f, 0.050f),
            roll(HEAD, 0.035f, 0f, 1.195f, 0.010f, 0.006f, 1.285f, -0.045f, 0.030f, 0.007f), roll(HEAD, 0.025f, 0.020f, 1.190f, 0.000f, 0.052f, 1.262f, -0.060f, 0.026f, 0.006f))
        val face = Face(
            eye = floatArrayOf(0.108f, 0.995f, 0.245f, 0.08f), axis = floatArrayOf(0.3700f, 0.0400f, 0.9282f), eyeR = floatArrayOf(0.047f, 0.060f), iris = floatArrayOf(0.30f, 0.34f, 0.62f),
            cheek = floatArrayOf(0.182f, 0.910f, 0.205f, 0.056f), nose = floatArrayOf(0f, 9f, 0.320f, 0.008f), brow = floatArrayOf(0f, 9f, 0.02f, 4f, 0f, 0.01f),
            mouth = floatArrayOf(9f, 0.925f, 0f, 1f), open = floatArrayOf(0.030f, 24f, 0.05f))
        val flipper = listOf(egg(FU, 0f, 0.262f, 0.560f, -0.005f, 0.036f, 0.135f, 0.082f, 0f, 0f, 16f), egg(FL, 0.06f, 0.318f, 0.400f, -0.018f, 0.028f, 0.125f, 0.068f, 6f, 0f, 15f))
        // l'écharpe : un tour de grosse laine, et un bout qui pend devant
        fun knit(a: Float) = 0.0045f * cos(a)
        val scarf = Field { x, y, z -> val a = atan2(x, z - 0.012f); val q = sqrt(x * x + (z - 0.012f) * (z - 0.012f) * 1.08f) - 0.196f; val u = y - 0.742f - 0.016f * cos(a); sqrt(q * q * 1.15f + (u * 0.72f) * (u * 0.72f)) - 0.050f - knit(a * 30f + u * 60f) }
        val end = Field { x, y, z -> val c = 0.105f; val zz = z - 0.232f - 0.10f * smooth(0.74f, 0.52f, y); val fr = if (y < 0.520f) 0.004f * cos(x * 260f) else 0f; box(x - c, y - 0.610f, zz, 0.052f, 0.130f + fr * 3f, 0.019f, 0.017f) - knit(x * 240f) * 0.6f }
        fun Dab.stripes(u: Float, k: Float) { paint(sun); mark = (abs(u - kotlin.math.floor(u) - 0.5f) - 0.31f) / k; gloss = 0.03f }
        val toes = listOf(ball(RF, 0f, 0.130f, 0.034f, 0.070f, 0.066f, 0.034f, 0.090f), roll(RF, 0.030f, 0.115f, 0.030f, 0.10f, 0.082f, 0.026f, 0.205f, 0.030f, 0.024f), roll(RF, 0.030f, 0.132f, 0.032f, 0.10f, 0.136f, 0.028f, 0.225f, 0.031f, 0.025f), roll(RF, 0.030f, 0.150f, 0.030f, 0.10f, 0.190f, 0.026f, 0.198f, 0.030f, 0.024f), roll(RF, 0.03f, 0.130f, 0.050f, 0.030f, 0.130f, 0.095f, 0.022f, 0.042f, 0.038f))
        Plan(Species.PEN, body, head, emptyList(), emptyList(), emptyList(), emptyList(), face, pivot = v(0f, 0.80f, 0.02f), headSize = 1.14f,
            neck = listOf(v(0f, 0.68f, 0.01f)), tail = listOf(v(0f, 0.215f, -0.200f), v(0f, 0.165f, -0.285f), v(0f, 0.150f, -0.320f), v(0f, 0.145f, -0.335f)),
            front = arrayOf(v(0.205f, 0.670f, 0.000f), v(0.292f, 0.470f, -0.010f), v(0.345f, 0.290f, -0.030f)), rear = arrayOf(v(0.120f, 0.215f, 0.010f), v(0.130f, 0.130f, 0.030f), v(0.130f, 0.075f, 0.020f)),
            skin = coat, dark = deep, light = white, ink = 0x232440L, brow = deep, crest = sun, crestIn = sun, crestEdge = teal, shell = 0xF6F1E4L, shellSpot = 0x86A9D6L,
            spots = FloatArray(0), bib = FloatArray(0), chin = FloatArray(0), pace = 0.80f, tall = 1.16f,
            rig = Rig(reach = 0.52f, mouth = 0.93f, hips = v(0f, 0.330f, 0f), chest = v(0f, 0.500f, 0f), hinge = v(0f, 0.945f, 0.200f), loose = v(0.105f, 0.735f, 0.215f), biped = true, quick = 1.9f, bob = 1.1f, sway = 2.6f, wag = 1.2f, start = 0.55f, low = 0.05f),
            coat = Coat(listOf(
                bodyPart(body, 0.0190f) { x, y, z, _, ny, nz ->
                    val ax = abs(x); val w = wave(x, y, z); paint(coat); mix(deep, 0.55f * smooth(0.2f, -0.8f, nz) + 0.2f * smooth(0.5f, 1f, ny))
                    val r = sqrt((ax / 0.225f) * (ax / 0.225f) + ((y - 0.40f) / 0.36f) * ((y - 0.40f) / 0.36f)); mix(white, max(smooth(1.06f, 0.94f, r + 0.02f * w) * smooth(0.02f, 0.10f, z), smooth(-0.55f, -0.85f, ny) * smooth(-0.12f, -0.04f, z)))
                    gloss = 0.05f; fur = 0.72f * lerp(0.40f, 1f, smooth(0.08f, 0.20f, y)) * smooth(0.0f, 0.035f, scarf.at(x, y, z)) },
                headPart(head, 0.0140f) { x, y, z, _, ny, _ ->
                    val ax = abs(x); val w = wave(x, y, z); paint(coat); mix(deep, 0.35f * smooth(0.3f, 1f, ny))
                    // une virgule claire sur chaque joue, et le menton
                    val c = sqrt(((ax - 0.150f) / 0.085f) * ((ax - 0.150f) / 0.085f) + ((y - 0.880f) / 0.080f) * ((y - 0.880f) / 0.080f)); mix(white, max(smooth(1.10f, 0.92f, c + 0.03f * w), smooth(0.875f, 0.845f, y) * smooth(0.14f, 0.08f, ax)) * smooth(0.06f, 0.12f, z))
                    gloss = 0.05f; fur = 0.66f * face.bare(x, y, z) * smooth(0.030f, 0.075f, sqrt(x * x + (y - 0.945f) * (y - 0.945f) + (z - 0.270f) * (z - 0.270f)) - 0.012f) },
                piece(flipper, 0.0140f, FU, head = false, furry = true) { x, y, z, nx, _, _ -> paint(coat); mix(deep, 0.35f); mix(white, if (nx * x < 0f) 0.85f else smooth(-0.045f, -0.070f, z - 0.10f * (y - 0.45f))); gloss = 0.05f; fur = 0.34f },
                piece(toes, 0.0110f, RF, head = false) { _, y, _, _, _, _ -> paint(feet); mix(0xD9774AL, 0.5f * smooth(0.05f, 0.09f, y)); gloss = 0.14f },
                piece(listOf(egg(HEAD, 0f, 0f, 0.950f, 0.268f, 0.058f, 0.034f, 0.095f, 10f), ball(HEAD, 0.02f, 0f, 0.930f, 0.350f, 0.018f, 0.018f, 0.020f)), 0.0085f, HEAD, head = true) { _, _, z, _, _, _ -> paint(beak); mix(0xD96A44L, 0.7f * smooth(0.33f, 0.37f, z)); gloss = 0.26f },
                piece(listOf(egg(JAW, 0f, 0f, 0.920f, 0.255f, 0.046f, 0.020f, 0.078f, 4f)), 0.0085f, JAW, head = true) { _, _, _, _, ny, _ -> paint(0xDF7448L); if (ny > 0.35f) paint(0xC94F55L); gloss = 0.22f },
                Part(scarf, floatArrayOf(-0.30f, 0.62f, -0.29f, 0.30f, 0.86f, 0.30f), 0.0125f, Hold.BONE, CHEST) { x, _, z, _, _, _ -> stripes(abs(atan2(x, z - 0.012f)) / TWO_PI * 12f + 0.25f, 9f) },
                Part(end, floatArrayOf(0.02f, 0.44f, 0.16f, 0.19f, 0.78f, 0.42f), 0.0110f, Hold.BONE, LOOSE) { _, y, _, _, _, _ -> stripes(y * 11f + 0.1f, 11f); if (y < 0.51f) mark = -1f }
            ), long = 0.044f, fine = 88f, lay = 0.8f, mark = deep, trimA = teal))
    }

    // --------------------------------------------------------------------------------------------------------- le bébé tigre
    private val TIG by lazy {
        val coat = 0xF08A38L; val back = 0xD9661EL; val stripe = 0x43241CL; val cream = 0xFFF4E0L; val pink = 0xE99A93L; val hollow = cup(0.018f, 0.226f, 1.098f, 0.474f, 0.060f, 0.062f, 0.046f, 0f, 16f, -26f)
        val body = listOf(
            ball(HIPS, 0f, 0f, 0.430f, -0.11f, 0.215f, 0.200f, 0.275f), ball(CHEST, 0.14f, 0f, 0.450f, 0.15f, 0.225f, 0.220f, 0.205f), ball(HIPS, 0.12f, 0f, 0.440f, -0.29f, 0.205f, 0.200f, 0.180f),
            roll(NECK, 0.15f, 0f, 0.53f, 0.22f, 0f, 0.68f, 0.33f, 0.165f, 0.160f),
            *tail(0.07f, floatArrayOf(0.49f, -0.43f, 0.46f, -0.63f, 0.52f, -0.81f, 0.67f, -0.91f, 0.83f, -0.88f), floatArrayOf(0.056f, 0.052f, 0.050f, 0.050f, 0.045f)),
            roll(FU, 0.09f, 0.130f, 0.385f, 0.205f, 0.150f, 0.230f, 0.195f, 0.112f, 0.090f), roll(FL, 0.05f, 0.150f, 0.230f, 0.195f, 0.152f, 0.085f, 0.205f, 0.090f, 0.084f),
            roll(RU, 0.10f, 0.125f, 0.385f, -0.290f, 0.152f, 0.235f, -0.235f, 0.142f, 0.102f), roll(RL, 0.05f, 0.152f, 0.235f, -0.235f, 0.155f, 0.085f, -0.295f, 0.094f, 0.080f)) +
            paw(FF, 0.154f, 0.220f, 1.34f) + paw(RF, 0.157f, -0.272f, 1.30f)
        val head = listOf(
            ball(HEAD, 0f, 0f, 0.905f, 0.44f, 0.292f, 0.248f, 0.248f), ball(HEAD, 0.10f, 0.155f, 0.840f, 0.500f, 0.152f, 0.128f, 0.140f), ball(HEAD, 0.08f, 0f, 0.850f, 0.645f, 0.100f, 0.080f, 0.100f),
            ball(HEAD, 0.035f, 0.058f, 0.815f, 0.705f, 0.080f, 0.064f, 0.068f), ball(HEAD, 0.030f, 0f, 0.755f, 0.665f, 0.076f, 0.046f, 0.072f), ball(HEAD, 0.05f, 0.130f, 0.932f, 0.625f, 0.070f, 0.074f, 0.052f),
            egg(EAR, 0.045f, 0.212f, 1.090f, 0.410f, 0.092f, 0.092f, 0.044f, 0f, 14f, -26f), hollow)
        val face = Face(
            eye = floatArrayOf(0.130f, 0.932f, 0.672f, 0.12f), axis = floatArrayOf(0.3500f, 0.0450f, 0.9357f), eyeR = floatArrayOf(0.057f, 0.066f), iris = floatArrayOf(0.36f, 0.74f, 0.80f, 0.60f),
            cheek = floatArrayOf(0.222f, 0.852f, 0.625f, 0.044f), nose = floatArrayOf(0f, 9f, 0.775f, 0.008f), brow = floatArrayOf(0f, 9f, 0.02f, 4f, 0f, 0.01f),
            mouth = floatArrayOf(0.610f, 0.768f, 0.030f, 0.86f), open = floatArrayOf(0.044f, 19f, 0.052f), lip = 0.022f)
        fun bands(x: Float, y: Float, z: Float): Float {
            val ax = abs(x); val w = wave(x, y, z); if (z < -0.47f) { val d = sqrt((y - 0.49f) * (y - 0.49f) + (z + 0.40f) * (z + 0.40f)) + max(0f, y - 0.62f) * 0.4f; return if (y > 0.80f) 0.03f else ring(d + 0.006f * w, 0.135f, 0.22f) }
            if (y < 0.26f) return ring(y + 0.012f * w, 0.092f, 0.45f + 1.4f * smooth(0.19f, 0.13f, y))
            val s = z + 0.22f * (y - 0.45f) * (if (z > 0f) -1f else 1f) + 0.026f * w; return ring(s, 0.138f, lerp(0.22f, 1.15f, smooth(0.52f, 0.29f, y - 0.03f * w)))
        }
        Plan(Species.TIG, body, head, emptyList(), emptyList(), emptyList(), emptyList(), face, pivot = v(0f, 0.68f, 0.34f), headSize = 1.15f,
            neck = listOf(v(0f, 0.53f, 0.22f)), tail = listOf(v(0f, 0.49f, -0.43f), v(0f, 0.46f, -0.63f), v(0f, 0.52f, -0.81f), v(0f, 0.67f, -0.91f)),
            front = arrayOf(v(0.130f, 0.385f, 0.205f), v(0.150f, 0.230f, 0.195f), v(0.152f, 0.085f, 0.205f)), rear = arrayOf(v(0.125f, 0.385f, -0.290f), v(0.152f, 0.235f, -0.235f), v(0.155f, 0.085f, -0.295f)),
            skin = coat, dark = stripe, light = cream, ink = 0x33191AL, brow = stripe, crest = coat, crestIn = coat, crestEdge = cream, shell = 0xD9A86CL, shellSpot = 0x5FA85AL,
            spots = FloatArray(0), bib = FloatArray(0), chin = FloatArray(0), pace = 0.98f, tall = 0.98f,
            rig = Rig(reach = 1.00f, mouth = 0.75f, hips = v(0f, 0.445f, -0.29f), chest = v(0f, 0.465f, 0.04f), ear = v(0.190f, 1.050f, 0.41f), quick = 1.05f, bob = 0.9f, sway = 1.1f, wag = 0.50f, start = 0.46f, low = 0.15f, nap = floatArrayOf(26f, 4f, 26f, 9f)),
            coat = Coat(listOf(
                bodyPart(body, 0.0205f) { x, y, z, _, ny, nz ->
                    val ax = abs(x); val w = wave(x, y, z); paint(coat); mix(back, 0.55f * smooth(0.4f, 1f, ny))
                    val belly = smooth(-0.05f, 0.6f, -ny + (if (z > 0.1f) 0.85f * nz else 0f)) * smooth(0.215f, 0.120f, ax + 0.01f * w); val inner = smooth(0.10f, 0.07f, ax) * smooth(0.30f, 0.22f, y); val toes = smooth(0.085f, 0.060f, y)
                    val lit = max(belly, max(inner, toes)); mix(cream, lit); gloss = 0.05f; mark = bands(x, y, z) - 0.05f * lit; fur = 0.62f * lerp(0.30f, 1f, smooth(0.08f, 0.24f, y)) },
                headPart(head, 0.0145f) { x, y, z, _, ny, nz ->
                    val ax = abs(x); val w = wave(x, y, z); paint(coat); mix(back, 0.35f * smooth(0.6f, 1f, ny))
                    val muzzle = smooth(0.012f, -0.012f, sqrt((ax * 0.80f) * (ax * 0.80f) + (y - 0.785f) * (y - 0.785f)) - 0.118f + 0.006f * w) * smooth(0.52f, 0.58f, z); val chin = smooth(0.775f, 0.735f, y)
                    val over = smooth(0.012f, -0.010f, sqrt(((ax - 0.128f) / 1.15f) * ((ax - 0.128f) / 1.15f) + (y - 0.985f) * (y - 0.985f)) - 0.044f) * smooth(0.52f, 0.58f, z); val jowl = smooth(0.19f, 0.235f, ax) * smooth(0.885f, 0.835f, y) * smooth(0.38f, 0.46f, z)
                    val lit = max(max(muzzle, chin), max(over, jowl)); mix(cream, lit); gloss = 0.05f
                    val back = smooth(0.42f, 0.20f, z); val d = sqrt(x * x + (y - 0.83f) * (y - 0.83f) + (z - 0.70f) * (z - 0.70f)) + back * 0.62f * (1.06f - y); var m = -0.02f
                    if (z > 0.44f && y > 0.95f && d < 0.36f) { m = max(stroke(ax, y, 0f, 1.130f, 0f, 1.040f, 0.015f, 0.004f), max(stroke(ax, y, 0f, 1.100f, 0.078f, 1.122f, 0.013f, 0.004f), stroke(ax, y, 0f, 1.052f, 0.060f, 1.070f, 0.012f, 0.003f))); m = max(m, stroke(ax, y, 0.155f, 1.090f, 0.115f, 1.045f, 0.011f, 0.003f)) }
                    if (d > 0.27f) m = max(m, ring(d + 0.014f * w, 0.118f, 0.34f + 0.12f * back + 1.4f * smooth(0.02f, 0.08f, 0.365f - d) * smooth(0.88f, 0.94f, y) + 0.5f * smooth(0.80f, 0.72f, y)))
                    mark = m - 0.05f * max(max(muzzle, chin), over)
                    val inside = smooth(0.014f, 0.004f, abs(hollow.dist(ax, y, z))) * smooth(1.00f, 1.03f, y); val behind = smooth(0.255f, 0.285f, sqrt(ax * ax + (y - 0.90f) * (y - 0.90f))) * smooth(-0.1f, -0.4f, nz)
                    if (inside > 0f) { mix(pink, inside); mark = min(mark, -0.02f * inside) }; if (behind > 0.5f) { mix(cream, behind); mark = sqrt((ax - 0.217f) * (ax - 0.217f) + (y - 1.095f) * (y - 1.095f)) - 0.036f }
                    fur = 0.62f * face.bare(x, y, z) * lerp(0.40f, 1f, smooth(0.69f, 0.55f, z)) * (1f - 0.7f * inside) },
                piece(listOf(egg(HEAD, 0f, 0f, 0.858f, 0.762f, 0.038f, 0.022f, 0.020f), ball(HEAD, 0.018f, 0f, 0.840f, 0.762f, 0.014f, 0.018f, 0.014f)), 0.0075f, HEAD, head = true) { _, _, _, _, _, _ -> paint(0xDD7F7CL); gloss = 0.32f },
                whiskers(0.812f, 0.730f, 0.105f, 0.225f)
            ), long = 0.050f, fine = 98f, lay = 0.95f, mark = stripe))
    }
}
