package com.goodbrainrot.app.ui.matter

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Les objets de la boîte, fabriqués par calcul : trois jouets, cinq fleurs, une graine, un caillou, un petit feu de camp.
// Sommet : position ouverte (3), normale (3), position fermée (3, bouton de fleur), couleur (4 ; a = part de la teinte propre à l'objet).
// ===========================================================================

internal const val MESH_STRIDE = 13

internal class MeshData(val v: FloatArray, val ix: ShortArray)

private class Shape {
    private var v = FloatArray(4096); private var vn = 0
    private var ix = ShortArray(4096); private var n = 0
    val count get() = vn / MESH_STRIDE

    fun vert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, cx: Float, cy: Float, cz: Float, rgb: Int, own: Float, shade: Float = 1f): Int {
        if (vn + MESH_STRIDE > v.size) v = v.copyOf(v.size * 2)
        val l = 1f / max(1e-6f, sqrt(nx * nx + ny * ny + nz * nz))
        v[vn] = x; v[vn + 1] = y; v[vn + 2] = z; v[vn + 3] = nx * l; v[vn + 4] = ny * l; v[vn + 5] = nz * l; v[vn + 6] = cx; v[vn + 7] = cy; v[vn + 8] = cz
        v[vn + 9] = (rgb shr 16 and 255) / 255f * shade; v[vn + 10] = (rgb shr 8 and 255) / 255f * shade; v[vn + 11] = (rgb and 255) / 255f * shade; v[vn + 12] = own
        vn += MESH_STRIDE
        return count - 1
    }
    fun tri(a: Int, b: Int, c: Int) { if (n + 3 > ix.size) ix = ix.copyOf(ix.size * 2); ix[n++] = a.toShort(); ix[n++] = b.toShort(); ix[n++] = c.toShort() }

    /** Ellipsoïde, tourné de [lean] autour de z et de [nod] autour de x. */
    fun ball(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, rgb: Int, own: Float = 0f, seg: Int = 18, lean: Float = 0f, nod: Float = 0f, bump: (Float, Float, Float) -> Float = { _, _, _ -> 1f }) {
        val first = count; val rings = seg / 2 + 1
        val cl = cos(lean); val sl = sin(lean); val cn = cos(nod); val sn = sin(nod)
        for (r in 0..rings) for (s in 0..seg) {
            val a = r / rings.toFloat() * PI.toFloat(); val b = s / seg.toFloat() * 2f * PI.toFloat()
            val ux = sin(a) * cos(b); val uy = cos(a); val uz = sin(a) * sin(b); val k = bump(ux, uy, uz)
            var px = ux * rx * k; var py = uy * ry * k; var pz = uz * rz * k; var qx = ux / rx; var qy = uy / ry; var qz = uz / rz
            var t = py * cn - pz * sn; pz = py * sn + pz * cn; py = t; t = qy * cn - qz * sn; qz = qy * sn + qz * cn; qy = t
            t = px * cl - py * sl; py = px * sl + py * cl; px = t; t = qx * cl - qy * sl; qy = qx * sl + qy * cl; qx = t
            vert(cx + px, cy + py, cz + pz, qx, qy, qz, cx + px, cy + py, cz + pz, rgb, own)
        }
        for (r in 0 until rings) for (s in 0 until seg) { val o = first + r * (seg + 1) + s; tri(o, o + 1, o + seg + 1); tri(o + 1, o + seg + 2, o + seg + 1) }
    }

    /** Tube courbe suivant [path] (x, y, z, rayon), de [n] points. */
    fun tube(n: Int, rgb: Int, seg: Int = 7, own: Float = 0f, rgb2: Int = rgb, path: (Float) -> FloatArray) {
        val first = count
        for (i in 0 until n) {
            val t = i / (n - 1f); val p = path(t); val a = path(max(0f, t - 0.02f)); val b = path(min(1f, t + 0.02f))
            var dx = b[0] - a[0]; var dy = b[1] - a[1]; var dz = b[2] - a[2]; val l = 1f / sqrt(dx * dx + dy * dy + dz * dz); dx *= l; dy *= l; dz *= l
            // un repère perpendiculaire
            var ux = dy; var uy = -dx; var uz = 0f; if (ux * ux + uy * uy < 0.01f) { ux = 1f; uy = 0f; uz = 0f }
            val m = 1f / sqrt(ux * ux + uy * uy + uz * uz); ux *= m; uy *= m; uz *= m
            val wx = dy * uz - dz * uy; val wy = dz * ux - dx * uz; val wz = dx * uy - dy * ux
            for (s in 0..seg) {
                val c = cos(s / seg.toFloat() * 6.28319f); val q = sin(s / seg.toFloat() * 6.28319f)
                val nx = ux * c + wx * q; val ny = uy * c + wy * q; val nz = uz * c + wz * q
                val x = p[0] + nx * p[3]; val y = p[1] + ny * p[3]; val z = p[2] + nz * p[3]
                vert(x, y, z, nx, ny, nz, x, y, z, if (t < 0.5f) rgb else rgb2, own)
            }
        }
        for (i in 0 until n - 1) for (s in 0 until seg) { val o = first + i * (seg + 1) + s; tri(o, o + seg + 1, o + 1); tri(o + 1, o + seg + 1, o + seg + 2) }
    }

    /**
     * Pétale ou feuille : une lame accrochée à [hinge] de l'axe, dans la direction [turn]. [open] et [shut] : son angle avec
     * l'horizontale, fleur ouverte et fermée ; [curl] la courbe vers le bas en allant vers la pointe ; [tip] : 0 rond, 1 pointu.
     */
    fun blade(y: Float, turn: Float, hinge: Float, len: Float, width: Float, open: Float, shut: Float, curl: Float, tip: Float, inner: Int, outer: Int, own: Float, cup: Float = 0.25f, rows: Int = 6) {
        fun point(t: Float, s: Float, pitch: Float, bend: Float, out: FloatArray) {
            // on avance le long de la lame, qui s'incurve
            var r = hinge; var h = y; val k = 6
            for (j in 0 until k) { val a = pitch - bend * t * (j + 0.5f) / k; r += cos(a) * len * t / k; h += sin(a) * len * t / k }
            val round = sqrt(max(0f, 1f - (2f * t - 1f) * (2f * t - 1f))); val sharp = sin(PI.toFloat() * min(1f, t * 0.92f + 0.08f)) * (1f - 0.45f * t)
            val w = width * (round * (1 - tip) + sharp * tip) * 0.5f + 0.0015f
            h += cup * w * s * s
            out[0] = r * cos(turn) - s * w * sin(turn); out[1] = h; out[2] = r * sin(turn) + s * w * cos(turn)
        }
        val first = count; val a = FloatArray(3); val b = FloatArray(3); val c = FloatArray(3); val d = FloatArray(3)
        for (i in 0..rows) for (j in -2..2) {
            val t = i / rows.toFloat(); val s = j / 2f
            point(t, s, open, curl, a); point(min(1f, t + 0.03f), s, open, curl, b); point(t, s + 0.05f, open, curl, c)
            if (t > 0.98f) point(t - 0.03f, s, open, curl, d)
            val ux = if (t > 0.98f) a[0] - d[0] else b[0] - a[0]; val uy = if (t > 0.98f) a[1] - d[1] else b[1] - a[1]; val uz = if (t > 0.98f) a[2] - d[2] else b[2] - a[2]
            val wx = c[0] - a[0]; val wy = c[1] - a[1]; val wz = c[2] - a[2]
            var nx = wy * uz - wz * uy; var ny = wz * ux - wx * uz; var nz = wx * uy - wy * ux
            if (nx * nx + ny * ny + nz * nz < 1e-14f) { nx = 0f; ny = 1f; nz = 0f }
            point(t, s, shut, curl * 0.3f - 0.5f, b)
            val m = t * t * (3 - 2 * t); fun mix(sh: Int) = ((inner shr sh and 255) * (1 - m) + (outer shr sh and 255) * m).toInt().coerceIn(0, 255) shl sh
            vert(a[0], a[1], a[2], nx, ny, nz, b[0], b[1], b[2], mix(16) or mix(8) or mix(0), own * (0.25f + 0.75f * m), 0.86f + 0.14f * (1f - s * s))
        }
        for (i in 0 until rows) for (j in 0 until 4) { val o = first + i * 5 + j; tri(o, o + 5, o + 1); tri(o + 1, o + 5, o + 6) }
    }
    fun ring(n: Int, y: Float, hinge: Float, len: Float, width: Float, open: Float, shut: Float, curl: Float, tip: Float, inner: Int, outer: Int, own: Float = 1f, shift: Float = 0f, cup: Float = 0.25f) {
        for (i in 0 until n) blade(y, (i + shift) / n * 6.28319f, hinge, len, width, open, shut, curl, tip, inner, outer, own, cup)
    }
    fun done() = MeshData(v.copyOf(vn), ix.copyOf(n))
}

internal object MatterMeshes {
    const val BUNNY = 0; const val BEAR = 1; const val DUCK = 2
    const val FLOWER = 3        // + l'espèce (0..4)
    const val SEED = 8; const val PEBBLE = 9; const val CAMP = 10
    const val COUNT = 11

    fun build(): Array<MeshData> = Array(COUNT) {
        when (it) {
            BUNNY -> bunny(); BEAR -> bear(); DUCK -> duck()
            FLOWER -> tulip(); FLOWER + 1 -> daisy(); FLOWER + 2 -> poppy(); FLOWER + 3 -> dahlia(); FLOWER + 4 -> lily()
            SEED -> Shape().apply { ball(0f, 0.012f, 0f, 0.013f, 0.013f, 0.021f, 0x8A5A34, seg = 8); ball(0f, 0.016f, 0.004f, 0.006f, 0.011f, 0.012f, 0xD9AE74, seg = 6) }.done()
            PEBBLE -> Shape().apply { ball(0f, 0.30f, 0f, 1f, 0.72f, 0.88f, 0xFFFFFF, 1f, 22, bump = { x, y, z -> 1f + 0.05f * sin(x * 3.1f + 1f) * cos(z * 2.7f) + 0.035f * sin(y * 4.3f + z * 2f) }) }.done()
            else -> camp()
        }
    }

    private const val INK = 0x2B2233
    private fun Shape.face(y: Float, z: Float, gap: Float, r: Float) {
        for (s in floatArrayOf(-1f, 1f)) {
            ball(s * gap, y, z, r, r * 1.22f, r * 0.7f, INK, seg = 10)
            ball(s * gap - r * 0.28f, y + r * 0.45f, z + r * 0.52f, r * 0.34f, r * 0.34f, r * 0.24f, 0xFFFFFF, seg = 6)
            ball(s * gap * 1.62f, y - r * 1.7f, z - r * 0.55f, r * 1.0f, r * 0.62f, r * 0.4f, 0xFF8FA6, seg = 8)
        }
    }

    private fun bunny() = Shape().apply {
        val fur = 0xF7A8C9; val light = 0xFFE9F1
        ball(0f, 0.115f, 0f, 0.112f, 0.120f, 0.100f, fur); ball(0f, 0.110f, 0.040f, 0.076f, 0.086f, 0.070f, light)
        ball(0f, 0.285f, 0.008f, 0.122f, 0.108f, 0.106f, fur, seg = 22)
        for (s in floatArrayOf(-1f, 1f)) {
            ball(s * 0.052f, 0.425f, -0.005f, 0.030f, 0.088f, 0.022f, fur, lean = -s * 0.16f, seg = 14); ball(s * 0.053f, 0.425f, 0.011f, 0.017f, 0.066f, 0.012f, 0xFF7FAE, lean = -s * 0.16f, seg = 12)
            ball(s * 0.105f, 0.145f, 0.040f, 0.030f, 0.052f, 0.032f, fur, lean = s * 0.5f, seg = 12)
            ball(s * 0.062f, 0.030f, 0.075f, 0.040f, 0.030f, 0.052f, fur, seg = 12); ball(s * 0.062f, 0.030f, 0.118f, 0.022f, 0.018f, 0.012f, 0xFFC4DA, seg = 8)
        }
        ball(0f, 0.255f, 0.096f, 0.046f, 0.032f, 0.026f, light, seg = 12); ball(0f, 0.272f, 0.121f, 0.013f, 0.009f, 0.008f, 0xF0507E, seg = 8)
        ball(0f, 0.10f, -0.105f, 0.036f, 0.036f, 0.030f, 0xFFFFFF, seg = 10)
        face(0.300f, 0.098f, 0.050f, 0.0135f)
    }.done()

    private fun bear() = Shape().apply {
        val fur = 0xD9572E; val light = 0xFFD9B0
        ball(0f, 0.120f, 0f, 0.122f, 0.125f, 0.106f, fur); ball(0f, 0.112f, 0.042f, 0.084f, 0.090f, 0.074f, light)
        ball(0f, 0.292f, 0.006f, 0.130f, 0.112f, 0.110f, fur, seg = 22)
        for (s in floatArrayOf(-1f, 1f)) {
            ball(s * 0.095f, 0.385f, -0.005f, 0.042f, 0.042f, 0.028f, fur, seg = 14); ball(s * 0.095f, 0.385f, 0.016f, 0.026f, 0.026f, 0.014f, light, seg = 10)
            ball(s * 0.118f, 0.150f, 0.040f, 0.034f, 0.056f, 0.036f, fur, lean = s * 0.55f, seg = 12)
            ball(s * 0.072f, 0.034f, 0.080f, 0.044f, 0.036f, 0.052f, fur, seg = 12); ball(s * 0.072f, 0.036f, 0.124f, 0.026f, 0.022f, 0.012f, light, seg = 8)
        }
        ball(0f, 0.262f, 0.096f, 0.054f, 0.040f, 0.034f, light, seg = 14); ball(0f, 0.284f, 0.126f, 0.019f, 0.013f, 0.011f, INK, seg = 10)
        face(0.312f, 0.100f, 0.052f, 0.0135f)
    }.done()

    private fun duck() = Shape().apply {
        val fur = 0xFFCF33; val light = 0xFFF3C4
        ball(0f, 0.105f, -0.010f, 0.120f, 0.108f, 0.130f, fur); ball(0f, 0.100f, 0.050f, 0.082f, 0.080f, 0.074f, light)
        ball(0f, 0.275f, 0.022f, 0.116f, 0.108f, 0.106f, fur, seg = 22)
        ball(0f, 0.155f, -0.138f, 0.046f, 0.030f, 0.046f, fur, nod = -0.6f, seg = 12)
        for (s in floatArrayOf(-1f, 1f)) {
            ball(s * 0.115f, 0.115f, -0.005f, 0.026f, 0.056f, 0.076f, 0xFFB81F, lean = s * 0.28f, seg = 14)
            ball(s * 0.052f, 0.014f, 0.070f, 0.040f, 0.014f, 0.052f, 0xFF8A2B, seg = 12)
        }
        ball(0f, 0.262f, 0.126f, 0.048f, 0.017f, 0.044f, 0xFF8A2B, seg = 14); ball(0f, 0.248f, 0.120f, 0.036f, 0.012f, 0.034f, 0xE56F18, seg = 12)
        for (i in -1..1) ball(i * 0.020f, 0.392f + (1 - i * i) * 0.012f, 0.012f, 0.012f, 0.030f, 0.012f, fur, lean = -i * 0.5f, seg = 8)
        face(0.300f, 0.108f, 0.053f, 0.0135f)
    }.done()

    private const val LEAF = 0x49A84E; private const val LEAF2 = 0x8BD45F
    private fun Shape.stem(h: Float, sway: Float = 0.018f, r: Float = 0.0075f) = tube(7, 0x3F9A4A, rgb2 = 0x63B84F) { t -> floatArrayOf(sway * sin(t * 2.6f), h * t, 0f, r * (1f - 0.25f * t)) }
    private fun Shape.leaves(y: Float, n: Int, len: Float, width: Float, turn: Float = 0.6f) { for (i in 0 until n) blade(y, turn + i * 6.28319f / n, 0.004f, len, width, 0.95f, 1.35f, 1.5f, 1f, LEAF, LEAF2, 0f, cup = 0.5f) }

    private fun tulip() = Shape().apply {
        stem(0.20f); leaves(0.01f, 3, 0.15f, 0.046f)
        ring(3, 0.195f, 0.006f, 0.098f, 0.072f, 1.18f, 1.52f, -0.35f, 0.45f, 0xFFF0C0, 0xFFFFFF, cup = 0.5f)
        ring(3, 0.193f, 0.012f, 0.094f, 0.076f, 1.02f, 1.48f, -0.30f, 0.45f, 0xFFE9B0, 0xF2F2F2, shift = 0.5f, cup = 0.5f)
    }.done()

    private fun daisy() = Shape().apply {
        stem(0.21f, -0.016f); leaves(0.02f, 4, 0.10f, 0.034f)
        ring(12, 0.212f, 0.018f, 0.074f, 0.032f, 0.30f, 1.35f, 0.55f, 0.15f, 0xFFFFFF, 0xFFFFFF)
        ring(12, 0.208f, 0.018f, 0.068f, 0.032f, 0.10f, 1.30f, 0.45f, 0.15f, 0xEDEDED, 0xF4F4F4, shift = 0.5f)
        ball(0f, 0.217f, 0f, 0.028f, 0.018f, 0.028f, 0xFFC21F, seg = 14); for (i in 0 until 9) ball(0.017f * cos(i * 0.698f), 0.229f, 0.017f * sin(i * 0.698f), 0.005f, 0.005f, 0.005f, 0xFFE27A, seg = 5)
    }.done()

    private fun poppy() = Shape().apply {
        stem(0.185f, 0.022f); leaves(0.015f, 3, 0.115f, 0.040f, 1.4f)
        ring(5, 0.186f, 0.010f, 0.088f, 0.100f, 0.62f, 1.45f, 0.30f, 0f, 0xE8E0E8, 0xFFFFFF, cup = 0.35f)
        ball(0f, 0.200f, 0f, 0.017f, 0.020f, 0.017f, 0x7DBB4A, seg = 12); for (i in 0 until 10) { val a = i * 0.628f; tube(3, 0x5B3A2E, seg = 4, rgb2 = 0xFFD24A) { t -> floatArrayOf(cos(a) * (0.012f + 0.018f * t), 0.198f + 0.026f * t, sin(a) * (0.012f + 0.018f * t), 0.0024f + 0.0025f * t * t) } }
    }.done()

    private fun dahlia() = Shape().apply {
        stem(0.20f, -0.02f); leaves(0.02f, 4, 0.12f, 0.048f, 0.2f)
        ring(10, 0.200f, 0.010f, 0.084f, 0.036f, 0.18f, 1.35f, 0.25f, 0.8f, 0xD8C8D8, 0xFFFFFF, cup = 0.7f)
        ring(9, 0.206f, 0.008f, 0.070f, 0.032f, 0.55f, 1.42f, 0.25f, 0.8f, 0xDCCCDC, 0xF8F8F8, shift = 0.5f, cup = 0.7f)
        ring(7, 0.210f, 0.004f, 0.054f, 0.028f, 0.95f, 1.48f, 0.2f, 0.8f, 0xE8D8E0, 0xFFFFFF, shift = 0.2f, cup = 0.7f)
        ball(0f, 0.216f, 0f, 0.012f, 0.016f, 0.012f, 0xFFD75A, seg = 8)
    }.done()

    private fun lily() = Shape().apply {
        // la feuille ronde, entaillée, posée sur l'eau
        for ((cx, cz, r, a0) in listOf(listOf(0f, 0f, 0.150f, 0.4f), listOf(0.155f, 0.075f, 0.082f, 2.6f))) {
            val c = vert(cx, 0.010f, cz, 0f, 1f, 0f, cx, 0.010f, cz, 0x9CDB6A, 0f); val seg = 26; val first = count
            for (i in 0..seg) { val a = a0 + 0.22f + i / seg.toFloat() * (6.28319f - 0.44f); for (q in 1..2) { val k = r * q / 2f; vert(cx + cos(a) * k, 0.010f + (if (q == 2) 0.007f else 0f), cz + sin(a) * k, -cos(a) * 0.25f * (q - 1), 1f, -sin(a) * 0.25f * (q - 1), cx + cos(a) * k, 0.010f + (if (q == 2) 0.007f else 0f), cz + sin(a) * k, if (i % 3 == 0) 0x86CB5C else if (q == 2) 0x3E9A4B else 0x5DB553, 0f) } }
            for (i in 0 until seg) { val o = first + i * 2; tri(c, o + 2, o); tri(o, o + 2, o + 1); tri(o + 1, o + 2, o + 3) }
        }
        ring(9, 0.018f, 0.010f, 0.092f, 0.042f, 0.42f, 1.40f, -0.25f, 0.75f, 0xFFF3FA, 0xFFFFFF, cup = 0.8f)
        ring(8, 0.022f, 0.008f, 0.080f, 0.038f, 0.80f, 1.46f, -0.20f, 0.75f, 0xFFF0F8, 0xFFFFFF, shift = 0.5f, cup = 0.8f)
        ring(6, 0.024f, 0.004f, 0.062f, 0.032f, 1.12f, 1.50f, -0.10f, 0.75f, 0xFFF3D0, 0xFFFFFF, shift = 0.2f, cup = 0.8f)
        ball(0f, 0.036f, 0f, 0.014f, 0.016f, 0.014f, 0xFFC933, seg = 10)
    }.done()

    private fun camp() = Shape().apply {
        for (i in 0 until 4) { val a = i * 0.785f + 0.3f; val y = 0.020f + 0.014f * (i % 2); tube(4, 0x8A5530, seg = 9, rgb2 = 0x73442A) { t -> floatArrayOf((t - 0.5f) * 0.20f * cos(a), y + 0.012f * i * 0.5f, (t - 0.5f) * 0.20f * sin(a), 0.017f) }
            for (e in floatArrayOf(-0.1f, 0.1f)) ball(e * cos(a), y + 0.012f * i * 0.5f, e * sin(a), 0.0165f, 0.0165f, 0.0165f, 0xE3B27A, seg = 8) }
        for (i in 0 until 9) { val a = i * 0.698f; ball(0.135f * cos(a), 0.012f, 0.135f * sin(a), 0.030f, 0.024f, 0.026f, if (i % 2 == 0) 0xA9A1B5 else 0x8F889E, lean = a, seg = 9) }
    }.done()
}
