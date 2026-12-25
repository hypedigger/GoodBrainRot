package com.goodbrainrot.app.ui.dino

import com.goodbrainrot.app.ui.dino.Bones.CHEST
import com.goodbrainrot.app.ui.dino.Bones.EAR
import com.goodbrainrot.app.ui.dino.Bones.HEAD
import com.goodbrainrot.app.ui.dino.Bones.HIPS
import com.goodbrainrot.app.ui.dino.Bones.NECK
import com.goodbrainrot.app.ui.dino.Bones.TAIL
import com.goodbrainrot.app.ui.dino.Bones.TIP
import com.goodbrainrot.app.ui.dino.Bones.WING
import com.goodbrainrot.app.ui.dino.Companions.bodyPart
import com.goodbrainrot.app.ui.dino.Companions.cloth
import com.goodbrainrot.app.ui.dino.Companions.headPart
import com.goodbrainrot.app.ui.dino.Companions.paw
import com.goodbrainrot.app.ui.dino.Companions.piece
import com.goodbrainrot.app.ui.dino.Companions.ring
import com.goodbrainrot.app.ui.dino.Companions.tail
import com.goodbrainrot.app.ui.dino.Companions.v
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Les deux amis qui n'existent que dans les histoires : un bébé dragon framboise, tout en velours ras, et une banane bien vivante
// (deux bras, deux jambes, des yeux, une bouche, des sourcils). Personnages originaux de l'appli, même pâte que les autres.
// ===========================================================================
internal object Fantasy {
    private const val FU = Bones.LEG; private const val FL = FU + 1; private const val FF = FU + 2
    private const val RU = Bones.LEG + 6; private const val RL = RU + 1; private const val RF = RU + 2
    private fun soft(p: List<Prim>, h: Float, f: Field = Field { x, y, z -> blend(p, x, y, z) }, box: FloatArray = Sculpt.box(p), own: List<Prim> = p, face: Boolean = false, t: Tone) = Part(f, box, h, Hold.SOFT, own = own, face = face, tone = t)

    // -------------------------------------------------------------------------------------------------------- le bébé dragon
    /** L'aile, déployée : l'épaule, le coude et le bout de chaque doigt. La toile est tendue entre eux, son bord festonné. */
    private val W = arrayOf(v(0.105f, 0.640f, 0.010f), v(0.300f, 0.860f, -0.060f), v(0.640f, 0.900f, -0.200f), v(0.590f, 0.660f, -0.270f), v(0.400f, 0.520f, -0.250f), v(0.150f, 0.520f, -0.130f))
    private fun web(): Field {
        // le plan de l'aile, et ses points à plat
        val o = W[0]
        fun d(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])
        fun unit(a: FloatArray): FloatArray { val l = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]); return floatArrayOf(a[0] / l, a[1] / l, a[2] / l) }
        fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
        fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
        val u = unit(d(W[2], o)); val n = unit(cross(u, d(W[4], o))); val w = cross(n, u); val px = FloatArray(6) { dot(d(W[it], o), u) }; val py = FloatArray(6) { dot(d(W[it], o), w) }
        return Field { x0, y, z -> val q = floatArrayOf(abs(x0) - o[0], y - o[1], z - o[2]); val a = dot(q, u); val b = dot(q, w)
            // le plan ne passe pas par tous les points : la toile se creuse un peu entre les doigts
            var off = 0f; var sum = 0f; for (i in 0..5) { val e = 1f / ((a - px[i]) * (a - px[i]) + (b - py[i]) * (b - py[i]) + 0.004f); off += e * dot(d(W[i], o), n); sum += e }
            val h = abs(dot(q, n) - off / sum)
            var best = 9f; var inside = false; var j = 5
            for (i in 0..5) { val ex = px[j] - px[i]; val ey = py[j] - py[i]; val wx = a - px[i]; val wy = b - py[i]; val t = ((wx * ex + wy * ey) / (ex * ex + ey * ey)).coerceIn(0f, 1f); val bx = wx - ex * t; val by = wy - ey * t; best = min(best, sqrt(bx * bx + by * by)); if ((py[i] > b) != (py[j] > b) && a < (px[j] - px[i]) * (b - py[i]) / (py[j] - py[i]) + px[i]) inside = !inside; j = i }
            var s = if (inside) -best else best
            for (i in 2..4) { val k = i + 1; val mx = (px[i] + px[k]) / 2f; val my = (py[i] + py[k]) / 2f; val cx = 0.30f; val cy = 0.09f; val l = sqrt((px[k] - px[i]) * (px[k] - px[i]) + (py[k] - py[i]) * (py[k] - py[i])) * 0.62f; val gx = mx - cx; val gy = my - cy; val gl = sqrt(gx * gx + gy * gy); val qx = mx + gx / gl * l * 0.62f; val qy = my + gy / gl * l * 0.62f; s = smax(s, l - sqrt((a - qx) * (a - qx) + (b - qy) * (b - qy)), 0.015f) }
            smax(h - 0.0105f, s, 0.012f) * 0.9f }
    }

    val DRA by lazy {
        val coat = 0xCC5F6BL; val deep = 0x96394FL; val cream = 0xFFE9C9L; val sail = 0xF5AE62L; val sailIn = 0xE27F55L; val horn = 0xFFF3DCL; val plum = 0x7C2B4FL
        val hollow = cup(0.016f, 0.292f, 1.030f, 0.350f, 0.095f, 0.042f, 0.030f, 0f, 24f, 24f)
        val body = listOf(
            ball(HIPS, 0f, 0f, 0.425f, -0.10f, 0.222f, 0.212f, 0.255f), ball(CHEST, 0.14f, 0f, 0.445f, 0.13f, 0.205f, 0.210f, 0.195f), ball(HIPS, 0.12f, 0f, 0.425f, -0.26f, 0.200f, 0.198f, 0.170f),
            roll(NECK, 0.14f, 0f, 0.54f, 0.19f, 0f, 0.71f, 0.29f, 0.148f, 0.145f),
            *tail(0.14f, floatArrayOf(0.44f, -0.36f, 0.335f, -0.56f, 0.260f, -0.76f, 0.280f, -0.96f, 0.400f, -1.10f), floatArrayOf(0.150f, 0.112f, 0.080f, 0.056f, 0.032f)),
            roll(FU, 0.09f, 0.128f, 0.375f, 0.175f, 0.146f, 0.225f, 0.172f, 0.104f, 0.082f), roll(FL, 0.05f, 0.146f, 0.225f, 0.172f, 0.148f, 0.085f, 0.180f, 0.082f, 0.078f),
            roll(RU, 0.10f, 0.126f, 0.375f, -0.245f, 0.150f, 0.230f, -0.200f, 0.140f, 0.098f), roll(RL, 0.05f, 0.150f, 0.230f, -0.200f, 0.152f, 0.085f, -0.255f, 0.090f, 0.078f)) +
            paw(FF, 0.150f, 0.195f, 1.22f) + paw(RF, 0.154f, -0.235f, 1.22f)
        val head = listOf(
            ball(HEAD, 0f, 0f, 0.925f, 0.36f, 0.272f, 0.246f, 0.245f), ball(HEAD, 0.10f, 0.125f, 0.845f, 0.450f, 0.152f, 0.126f, 0.145f), ball(HEAD, 0.10f, 0f, 0.848f, 0.600f, 0.142f, 0.094f, 0.128f),
            ball(HEAD, 0.045f, 0.064f, 0.898f, 0.690f, 0.040f, 0.032f, 0.040f), ball(HEAD, 0.04f, 0f, 0.790f, 0.600f, 0.104f, 0.052f, 0.100f), ball(HEAD, 0.05f, 0.130f, 0.965f, 0.545f, 0.070f, 0.080f, 0.055f),
            // une nageoire de chaque côté, en guise d'oreille
            egg(EAR, 0.040f, 0.272f, 1.020f, 0.320f, 0.145f, 0.070f, 0.038f, 0f, 24f, 24f), hollow)
        val face = Face(
            eye = floatArrayOf(0.132f, 0.972f, 0.590f, 0.12f), axis = floatArrayOf(0.3550f, 0.0500f, 0.9335f), eyeR = floatArrayOf(0.060f, 0.071f), iris = floatArrayOf(0.98f, 0.66f, 0.18f, 0.56f),
            cheek = floatArrayOf(0.218f, 0.868f, 0.560f, 0.052f), nose = floatArrayOf(0.060f, 0.905f, 0.728f, 0.0105f), brow = floatArrayOf(0f, 9f, 0.02f, 4f, 0f, 0.01f),
            mouth = floatArrayOf(0.520f, 0.818f, 0.042f, 1.05f), open = floatArrayOf(0.046f, 19f, 0.070f))
        // des plaques arrondies, du front au bout de la queue
        fun plate(b: Int, y: Float, z: Float, s: Float, lean: Float) = egg(b, 0f, 0f, y, z, 0.021f, 0.072f * s, 0.056f * s, lean)
        val crest = listOf(plate(NECK, 0.790f, 0.105f, 0.85f, -34f), plate(CHEST, 0.690f, 0.010f, 0.95f, -22f), plate(CHEST, 0.660f, -0.110f, 1.0f, -10f), plate(HIPS, 0.645f, -0.235f, 1.0f, -14f), plate(HIPS, 0.590f, -0.355f, 0.92f, -34f), plate(TAIL, 0.500f, -0.475f, 0.82f, -36f), plate(TAIL + 1, 0.410f, -0.600f, 0.72f, -30f), plate(TAIL + 1, 0.350f, -0.720f, 0.62f, -20f), plate(TAIL + 2, 0.325f, -0.840f, 0.52f, -8f))
        val arm = listOf(roll(WING, 0f, W[0][0] - 0.02f, W[0][1] - 0.02f, W[0][2], W[1][0], W[1][1], W[1][2], 0.040f, 0.027f), roll(TIP, 0.012f, W[1][0], W[1][1], W[1][2], W[2][0], W[2][1], W[2][2], 0.026f, 0.010f), roll(TIP, 0.012f, W[1][0], W[1][1], W[1][2], W[3][0], W[3][1], W[3][2], 0.019f, 0.009f), roll(TIP, 0.012f, W[1][0], W[1][1], W[1][2], W[4][0], W[4][1], W[4][2], 0.018f, 0.009f))
        val hang = arm + listOf(roll(WING, 0f, W[0][0], W[0][1], W[0][2], W[5][0], W[5][1], W[5][2], 0.03f, 0.03f)); val sheet = web()
        Plan(Species.DRA, body, head, emptyList(), emptyList(), emptyList(), emptyList(), face, pivot = v(0f, 0.71f, 0.30f), headSize = 1.17f,
            neck = listOf(v(0f, 0.54f, 0.19f)), tail = listOf(v(0f, 0.44f, -0.36f), v(0f, 0.335f, -0.56f), v(0f, 0.260f, -0.76f), v(0f, 0.280f, -0.96f)),
            front = arrayOf(v(0.128f, 0.375f, 0.175f), v(0.146f, 0.225f, 0.172f), v(0.148f, 0.085f, 0.180f)), rear = arrayOf(v(0.126f, 0.375f, -0.245f), v(0.150f, 0.230f, -0.200f), v(0.152f, 0.085f, -0.255f)),
            skin = coat, dark = deep, light = cream, ink = 0x3A1626L, brow = deep, crest = sail, crestIn = sail, crestEdge = sail, shell = 0x8E4A6EL, shellSpot = 0xF3B061L,
            spots = FloatArray(0), bib = FloatArray(0), chin = FloatArray(0), pace = 1.02f, tall = 1.00f,
            rig = Rig(reach = 0.97f, mouth = 0.76f, hips = v(0f, 0.440f, -0.25f), chest = v(0f, 0.460f, 0.04f), ear = v(0.180f, 0.985f, 0.330f), quick = 1.15f, bob = 1.2f, sway = 1.1f, wag = 0.8f, start = 0.46f, low = 0.14f, nap = floatArrayOf(10f, 2f, 0f, 0f), wing = arrayOf(W[0], W[1])),
            coat = Coat(listOf(
                bodyPart(body, 0.0200f) { x, y, z, _, ny, nz ->
                    val ax = abs(x); val w = wave(x, y, z); paint(coat); mix(deep, 0.50f * smooth(0.3f, 1f, ny) + 0.10f * w)
                    // le ventre : de larges plaques crème, de la gorge au bout de la queue
                    val under = -ny + (if (z > 0.08f) 1.05f * nz else 0f); val belly = smooth(0.05f, 0.50f, under) * smooth(0.175f, 0.115f, ax + 0.006f * w) * smooth(0.10f, 0.22f, y + (if (z < -0.4f) 0.3f else 0f)); mix(cream, belly)
                    val run = if (z > 0.08f) y else z; mix(0xE9B98EL, belly * smooth(0.62f, 0.95f, cos(run * 62f)) * 0.75f)
                    mix(cream, smooth(0.050f, 0.030f, y) * 0.5f); gloss = 0.07f; fur = 0.085f * (1f - 0.8f * belly)
                    // quelques écailles rondes sur les flancs
                    var s = -1f; for (q in SCALES) { val dx = ax - q[0]; val dy = y - q[1]; val dz = z - q[2]; s = max(s, q[3] - sqrt(dx * dx + dy * dy + dz * dz)) }; mark = s.coerceAtLeast(-0.05f) },
                headPart(head, 0.0140f) { x, y, z, _, ny, _ ->
                    val ax = abs(x); val w = wave(x, y, z); paint(coat); mix(deep, 0.42f * smooth(0.55f, 1f, ny) + 0.06f * w)
                    val chin = smooth(0.835f, 0.800f, y - 0.9f * ax * ax + 0.004f * w) * smooth(0.36f, 0.48f, z); mix(cream, 0.95f * chin)
                    val inside = smooth(0.012f, 0.002f, abs(hollow.dist(ax, y, z))) * smooth(0.225f, 0.250f, ax); mix(sail, inside)
                    gloss = 0.07f; fur = 0.075f * face.bare(x, y, z) * (1f - inside)
                    var s = -1f; for (q in FRECKLES) { val dx = ax - q[0]; val dy = y - q[1]; val dz = z - q[2]; s = max(s, q[3] - sqrt(dx * dx + dy * dy + dz * dz)) }; mark = s.coerceAtLeast(-0.05f) },
                Part({ x, y, z -> blend(crest, x, y, z) }, Sculpt.box(crest), 0.0125f, Hold.BODY) { _, y, z, _, _, _ -> paint(sail); mix(sailIn, 0.55f * smooth(0.03f, -0.03f, blend(crest, 0f, y, z) + 0.03f)); gloss = 0.08f },
                piece(listOf(egg(TAIL + 3, 0f, 0f, 0.445f, -1.135f, 0.024f, 0.120f, 0.085f, -40f), egg(TAIL + 3, 0.03f, 0f, 0.505f, -1.180f, 0.016f, 0.075f, 0.045f, -40f)), 0.0100f, TAIL + 3, head = false) { _, y, _, _, _, _ -> paint(sail); mix(sailIn, 0.5f * smooth(0.46f, 0.34f, y)); gloss = 0.08f },
                piece(listOf(roll(HEAD, 0f, 0.098f, 1.120f, 0.330f, 0.122f, 1.225f, 0.285f, 0.040f, 0.024f), roll(HEAD, 0.02f, 0.122f, 1.225f, 0.285f, 0.128f, 1.275f, 0.245f, 0.024f, 0.012f)), 0.0095f, HEAD, head = true) { _, y, _, _, _, _ -> paint(horn); mix(0xD9B58CL, 0.55f * smooth(1.19f, 1.14f, y)); gloss = 0.20f },
                piece(listOf(egg(HEAD, 0f, 0f, 1.150f, 0.250f, 0.020f, 0.070f, 0.052f, -38f), egg(HEAD, 0f, 0f, 1.175f, 0.370f, 0.017f, 0.050f, 0.040f, -16f)), 0.0095f, HEAD, head = true) { _, _, _, _, _, _ -> paint(sail); gloss = 0.08f },
                soft(arm, 0.0095f) { _, _, _, _, _, _ -> paint(coat); mix(deep, 0.35f); gloss = 0.08f },
                soft(arm, 0.0110f, sheet, floatArrayOf(-0.70f, 0.46f, -0.34f, 0.70f, 0.96f, 0.06f), own = hang) { x, y, z, _, _, _ -> paint(sail); val d = blend(arm, x, y, z); mix(sailIn, 0.65f * smooth(0.055f, 0.0f, d)); mix(cream, 0.30f * smooth(0.04f, 0.10f, d)); gloss = 0.06f }
            ), long = 0.030f, fine = 150f, lay = 0.6f, mark = plum))
    }
    private val SCALES = listOf(floatArrayOf(0.185f, 0.545f, -0.06f, 0.034f), floatArrayOf(0.200f, 0.490f, -0.16f, 0.028f), floatArrayOf(0.150f, 0.600f, -0.16f, 0.026f), floatArrayOf(0.190f, 0.500f, 0.040f, 0.022f), floatArrayOf(0.170f, 0.560f, -0.280f, 0.030f), floatArrayOf(0.215f, 0.415f, -0.090f, 0.022f), floatArrayOf(0.125f, 0.430f, -0.480f, 0.026f), floatArrayOf(0.100f, 0.385f, -0.580f, 0.020f))
    private val FRECKLES = listOf(floatArrayOf(0.095f, 1.092f, 0.505f, 0.020f), floatArrayOf(0.045f, 1.125f, 0.480f, 0.015f), floatArrayOf(0.145f, 1.080f, 0.465f, 0.014f))

    // ------------------------------------------------------------------------------------------------------------ la banane
    val BAN by lazy {
        val peel = 0xF9CB45L; val ripe = 0xEFAE2EL; val green = 0xA9BE4DL; val bark = 0x7A5230L; val freckle = 0x9A6530L; val cream = 0xFFF6DEL; val coral = 0xEE6B55L; val teal = 0x2F8F94L
        val trunk = listOf(
            roll(HIPS, 0f, 0f, 0.300f, 0.030f, 0f, 0.440f, 0.006f, 0.118f, 0.184f), roll(CHEST, 0.06f, 0f, 0.440f, 0.006f, 0f, 0.630f, -0.004f, 0.184f, 0.206f), roll(NECK, 0.06f, 0f, 0.630f, -0.004f, 0f, 0.830f, 0f, 0.206f, 0.204f),
            roll(HEAD, 0.06f, 0f, 0.830f, 0f, 0f, 1.040f, 0.004f, 0.204f, 0.178f), roll(HEAD, 0.07f, 0f, 1.040f, 0.004f, 0f, 1.190f, 0f, 0.178f, 0.092f), roll(HEAD, 0.07f, 0f, 1.190f, 0f, 0f, 1.300f, -0.022f, 0.070f, 0.040f), roll(HEAD, 0.02f, 0f, 1.300f, -0.022f, 0f, 1.385f, -0.050f, 0.036f, 0.040f),
            roll(HIPS, 0.05f, 0f, 0.270f, 0.036f, 0f, 0.205f, 0.050f, 0.062f, 0.034f))
        // cinq pans doux, comme une vraie banane ; un seul profil lisse, du bout brun jusqu'à la queue
        val ys = floatArrayOf(0.200f, 0.225f, 0.270f, 0.340f, 0.440f, 0.560f, 0.700f, 0.840f, 0.970f, 1.080f, 1.170f, 1.240f, 1.300f, 1.350f, 1.395f); val rs = floatArrayOf(0.030f, 0.046f, 0.092f, 0.146f, 0.186f, 0.206f, 0.211f, 0.205f, 0.190f, 0.158f, 0.110f, 0.066f, 0.043f, 0.037f, 0.043f); val zs = floatArrayOf(0.052f, 0.048f, 0.040f, 0.026f, 0.010f, 0f, -0.004f, -0.002f, 0.002f, 0.003f, 0.001f, -0.006f, -0.020f, -0.036f, -0.052f)
        fun along(v: FloatArray, y: Float): Float { val q = y.coerceIn(ys[0], ys[ys.size - 1]); var i = 0; while (i < ys.size - 2 && q > ys[i + 1]) i++
            fun slope(k: Int) = if (k == 0 || k == ys.size - 1) 0f else (v[k + 1] - v[k - 1]) / (ys[k + 1] - ys[k - 1])
            val h = ys[i + 1] - ys[i]; val u = (q - ys[i]) / h; val u2 = u * u; val u3 = u2 * u
            return (2 * u3 - 3 * u2 + 1) * v[i] + (u3 - 2 * u2 + u) * h * slope(i) + (3 * u2 - 2 * u3) * v[i + 1] + (u3 - u2) * h * slope(i + 1) }
        val fruit = Field { x, y, z -> val c = z - along(zs, y); val a = atan2(abs(x), c); val ridge = 1f - 0.034f * cos(5f * a) * smooth(0.24f, 0.44f, y) * smooth(1.26f, 1.02f, y) * (1f - 0.75f * smooth(0.02f, 0.14f, c) * smooth(0.74f, 0.86f, y))
            smax((sqrt(x * x + c * c) - along(rs, y) * ridge) * 0.80f, max(ys[0] - y, y - ys[ys.size - 1]), 0.018f) }
        val face = Face(
            eye = floatArrayOf(0.072f, 0.985f, 0.180f, 0.02f), axis = floatArrayOf(0.3400f, 0.0700f, 0.9378f), eyeR = floatArrayOf(0.050f, 0.069f), iris = floatArrayOf(0.36f, 0.22f, 0.12f),
            cheek = floatArrayOf(0.140f, 0.890f, 0.150f, 0.044f), nose = floatArrayOf(0f, 9f, 0.200f, 0.008f), brow = floatArrayOf(0.004f, 0.112f, 0.036f, 5.5f, -0.10f, 0.0165f),
            mouth = floatArrayOf(-0.02f, 0.862f, 0.036f, 0.56f), open = floatArrayOf(0.070f, 7f, 0.060f))
        val arm = listOf(roll(FU, 0f, 0.165f, 0.640f, 0.010f, 0.285f, 0.540f, 0.020f, 0.036f, 0.031f), roll(FL, 0.012f, 0.285f, 0.540f, 0.020f, 0.340f, 0.405f, 0.060f, 0.031f, 0.028f),
            ball(FF, 0.030f, 0.348f, 0.368f, 0.072f, 0.040f, 0.048f, 0.044f), roll(FF, 0.016f, 0.330f, 0.350f, 0.098f, 0.322f, 0.312f, 0.112f, 0.018f, 0.016f), roll(FF, 0.016f, 0.350f, 0.342f, 0.092f, 0.350f, 0.298f, 0.102f, 0.018f, 0.016f), roll(FF, 0.016f, 0.368f, 0.348f, 0.076f, 0.374f, 0.306f, 0.080f, 0.018f, 0.016f), roll(FF, 0.018f, 0.318f, 0.378f, 0.084f, 0.290f, 0.362f, 0.106f, 0.018f, 0.015f))
        val leg = listOf(roll(RU, 0f, 0.078f, 0.345f, 0.010f, 0.092f, 0.205f, 0.022f, 0.042f, 0.036f), roll(RL, 0.012f, 0.092f, 0.205f, 0.022f, 0.098f, 0.085f, 0.004f, 0.036f, 0.033f))
        val sock = listOf(roll(RL, 0f, 0.0965f, 0.150f, 0.010f, 0.098f, 0.075f, 0.004f, 0.043f, 0.043f), roll(RL, 0.008f, 0.0962f, 0.158f, 0.011f, 0.0966f, 0.146f, 0.010f, 0.048f, 0.048f))
        val shoe = listOf(ball(RF, 0f, 0.104f, 0.052f, 0.050f, 0.061f, 0.046f, 0.098f), ball(RF, 0.04f, 0.099f, 0.066f, 0.002f, 0.053f, 0.052f, 0.056f))
        val spots = listOf(floatArrayOf(0.13f, 0.745f, 0.150f, 0.013f), floatArrayOf(-0.155f, 0.700f, 0.120f, 0.017f), floatArrayOf(-0.105f, 0.660f, 0.175f, 0.010f), floatArrayOf(0.060f, 0.660f, 0.200f, 0.009f), floatArrayOf(-0.060f, 0.560f, 0.195f, 0.012f), floatArrayOf(0.05f, 1.115f, 0.130f, 0.011f), floatArrayOf(-0.080f, 1.105f, 0.115f, 0.014f), floatArrayOf(0.19f, 0.80f, -0.05f, 0.018f), floatArrayOf(-0.19f, 0.86f, -0.04f, 0.014f), floatArrayOf(0.10f, 0.72f, -0.18f, 0.018f), floatArrayOf(-0.08f, 0.84f, -0.185f, 0.022f), floatArrayOf(-0.13f, 0.58f, -0.15f, 0.016f), floatArrayOf(0.04f, 0.96f, -0.18f, 0.016f), floatArrayOf(-0.17f, 0.50f, 0.05f, 0.013f), floatArrayOf(0.16f, 0.50f, 0.03f, 0.011f))
        // l'autocollant du marchand de fruits, un peu de travers sur la hanche
        val sx = 0.088f; val sy = 0.535f
        fun tag(x: Float, y: Float): FloatArray { val c = cos(0.22f); val s = sin(0.22f); val u = x - sx; val w = y - sy; return floatArrayOf(u * c + w * s, w * c - u * s) }
        val label = Field { x, y, z -> val q = tag(x, y); val e = sqrt((q[0] / 0.062f) * (q[0] / 0.062f) + (q[1] / 0.045f) * (q[1] / 0.045f)); smax(fruit.at(x, y, z) - 0.0045f, max((e - 1f) * 0.050f, 0.05f - z), 0.003f) }
        fun star(u: Float, w: Float): Float { val a = atan2(u, w); val f = 2f * PI.toFloat() / 5f; val b = a - f * kotlin.math.floor(a / f + 0.5f); val r = sqrt(u * u + w * w); return r * (0.72f + 0.95f * abs(b)) - 0.0185f }
        Plan(Species.BAN, trunk, trunk.filter { it.bone == HEAD }, emptyList(), emptyList(), emptyList(), emptyList(), face, pivot = v(0f, 0.830f, 0f), headSize = 1f,
            neck = listOf(v(0f, 0.640f, 0f)), tail = listOf(v(0f, 0.30f, -0.05f), v(0f, 0.29f, -0.06f), v(0f, 0.28f, -0.07f), v(0f, 0.27f, -0.08f)),
            front = arrayOf(v(0.165f, 0.640f, 0.010f), v(0.285f, 0.540f, 0.020f), v(0.340f, 0.405f, 0.060f)), rear = arrayOf(v(0.078f, 0.345f, 0.010f), v(0.092f, 0.205f, 0.022f), v(0.098f, 0.085f, 0.004f)),
            skin = peel, dark = ripe, light = cream, ink = 0x3B2116L, brow = 0x5E3A20L, crest = coral, crestIn = coral, crestEdge = coral, shell = 0xD8AE78L, shellSpot = 0xE8963AL,
            spots = FloatArray(0), bib = FloatArray(0), chin = FloatArray(0), pace = 0.92f, tall = 1.14f,
            rig = Rig(reach = 0.46f, mouth = 0.87f, hips = v(0f, 0.340f, 0.01f), chest = v(0f, 0.450f, 0f), twist = 34f, biped = true, quick = 1.55f, bob = 1.6f, sway = 1.5f, wag = 1f, start = 0.55f, low = 0.05f, arms = true, arc = 11f),
            coat = Coat(listOf(
                soft(trunk, 0.0105f, fruit, floatArrayOf(-0.26f, 0.17f, -0.25f, 0.26f, 1.43f, 0.25f), face = true) { x, y, z, _, _, nz ->
                    val a = atan2(abs(x), z); val w = wave(x * 0.8f, y * 0.5f, z * 0.8f); paint(peel)
                    // plus mûre sur les arêtes et vers le bas, encore verte près de la queue
                    mix(ripe, 0.42f * smooth(0.55f, 1f, cos(5f * a)) * smooth(0.28f, 0.42f, y) * smooth(1.15f, 1.0f, y) + 0.10f * w + 0.20f * smooth(0.45f, 0.28f, y)); mix(green, 0.72f * smooth(1.11f, 1.27f, y + 0.012f * w) + 0.22f * smooth(0.32f, 0.25f, y))
                    mix(bark, smooth(1.352f, 1.372f, y + 0.004f * w)); mix(bark, smooth(0.240f, 0.222f, y + 0.004f * w)); gloss = 0.17f; fur = 0f
                    var s = -1f; for (q in spots) { val dx = x - q[0]; val dy = y - q[1]; val dz = z - q[2]; s = max(s, q[3] * (1f + 0.25f * sin(7f * atan2(dy, dx) + q[0] * 40f)) - sqrt(dx * dx + dy * dy * 0.7f + dz * dz)) }; mark = s.coerceAtLeast(-0.03f) },
                soft(arm, 0.0090f) { _, y, _, _, _, _ -> paint(peel); mix(ripe, 0.35f + 0.25f * smooth(0.42f, 0.34f, y)); gloss = 0.15f },
                soft(leg, 0.0100f) { _, _, _, _, _, _ -> paint(peel); mix(ripe, 0.40f); gloss = 0.15f },
                soft(sock, 0.0075f) { _, y, _, _, _, _ -> paint(cream); mark = 0.010f - abs(y - 0.118f); band = 0.013f - abs(y - 0.154f); gloss = 0.03f },
                soft(shoe, 0.0090f, { x, y, z -> max(blend(shoe, x, y, z), 0.004f - y) }) { _, y, _, _, _, _ -> paint(coral); band = 0.021f - y; gloss = 0.10f },
                Part(label, floatArrayOf(sx - 0.09f, sy - 0.08f, 0.04f, sx + 0.09f, sy + 0.08f, 0.26f), 0.0048f, Hold.BODY) { x, y, _, _, _, _ -> val q = tag(x, y); val e = sqrt((q[0] / 0.062f) * (q[0] / 0.062f) + (q[1] / 0.045f) * (q[1] / 0.045f)); paint(teal); mix(cream, smooth(0.80f, 0.86f, e)); mix(cream, smooth(0.002f, -0.002f, star(q[0], q[1] + 0.001f))); gloss = 0.22f }
            ), long = 0.02f, fine = 120f, lay = 0.5f, mark = freckle, trimA = teal, trimB = cream))
    }
}
