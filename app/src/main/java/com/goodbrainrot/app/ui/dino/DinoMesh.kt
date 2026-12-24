package com.goodbrainrot.app.ui.dino

import com.goodbrainrot.app.ui.dino.Bones.HEAD
import com.goodbrainrot.app.ui.dino.Bones.JAW
import com.goodbrainrot.app.ui.toy.SkinMesh
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * L'animal entier en un seul maillage à peau souple : peau, collerette, cornes, ongles, yeux, paupières, bouche. Construit une
 * fois par espèce, hors du fil de l'interface, et gardé pour toute la vie de l'appli.
 */
internal class DinoMesh(val v: FloatArray, val w: FloatArray, val ix: ShortArray) {
    val mesh by lazy { SkinMesh(v, ix, w) }

    companion object {
        private val done = HashMap<Species, DinoMesh>()
        fun of(s: Species): DinoMesh = synchronized(this) { done.getOrPut(s) { Maker(Plan.of(s)).make() } }
        /** Direction du regard au repos (œil gauche). */
        val LOOK = floatArrayOf(.6690f, .0400f, .7420f)
        private const val SV = 12
    }

    private class Maker(val p: Plan) {
        private var v = FloatArray(SV * 20000); private var w = FloatArray(8 * 20000); private var n = 0
        private var ix = ShortArray(6 * 24000); private var ni = 0
        private var r = 1f; private var g = 1f; private var b = 1f; private var gloss = 0.6f; private var glow = 0f; private var ao = 1f
        private val s0 = p.pivot; private val hs = p.headSize

        private fun hex(c: Long, k: Float = 1f) { r = ((c shr 16) and 255) / 255f * k; g = ((c shr 8) and 255) / 255f * k; b = (c and 255) / 255f * k }
        private fun mix(c: Long, t: Float) { val k = t.coerceIn(0f, 1f); r += (((c shr 16) and 255) / 255f - r) * k; g += (((c shr 8) and 255) / 255f - g) * k; b += ((c and 255) / 255f - b) * k }

        private fun vertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float): Int {
            if ((n + 1) * SV > v.size) { v = v.copyOf(v.size * 2); w = w.copyOf(w.size * 2) }
            val o = n * SV; v[o] = x; v[o + 1] = y; v[o + 2] = z; v[o + 3] = nx; v[o + 4] = ny; v[o + 5] = nz; v[o + 6] = gloss; v[o + 7] = glow; v[o + 8] = r; v[o + 9] = g; v[o + 10] = b; v[o + 11] = ao
            return n++
        }
        private fun one(i: Int, bone: Int, kind: Float = 0f) { val o = i * 8; w[o] = bone.toFloat(); w[o + 1] = bone.toFloat(); w[o + 2] = bone.toFloat(); w[o + 3] = 0f; w[o + 4] = 1f; w[o + 5] = 0f; w[o + 6] = 0f; w[o + 7] = kind }
        private fun tri(a: Int, b: Int, c: Int) { if (ni + 3 > ix.size) ix = ix.copyOf(ix.size * 2); ix[ni++] = a.toShort(); ix[ni++] = b.toShort(); ix[ni++] = c.toShort() }
        private fun add(s: Skin, each: (Int, Float, Float, Float, Float, Float, Float) -> Unit) {
            val base = n
            for (i in 0 until s.n) { val o = i * 6; each(base + i, s.p[o], s.p[o + 1], s.p[o + 2], s.p[o + 3], s.p[o + 4], s.p[o + 5]) }
            for (k in 0 until s.ix.size / 3) tri(base + s.ix[k * 3], base + s.ix[k * 3 + 1], base + s.ix[k * 3 + 2])
        }

        // l'animal entier au repos, pour savoir ce qui est à l'ombre de quoi
        private fun headAt(x: Float, y: Float, z: Float): Float { var d = blend(p.head, x, y, z); if (p.frill.isNotEmpty()) d = min(d, blend(p.frill, x, y, z)); if (p.horns.isNotEmpty()) d = min(d, blend(p.horns, x, y, z)); return d }
        private fun all(x: Float, y: Float, z: Float) = min(blend(p.body, x, y, z), headAt((x - s0[0]) / hs + s0[0], (y - s0[1]) / hs + s0[1], (z - s0[2]) / hs + s0[2]) * hs)
        private fun shade(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float): Float {
            val a = 0.11f; val c = 0.035f
            val far = (all(x + nx * a, y + ny * a, z + nz * a) / a).coerceIn(0f, 1f); val near = (all(x + nx * c, y + ny * c, z + nz * c) / c).coerceIn(0f, 1f)
            return 0.30f + 0.70f * (0.6f * far + 0.4f * near)
        }
        private fun shadeHead(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) = shade((x - s0[0]) * hs + s0[0], (y - s0[1]) * hs + s0[1], (z - s0[2]) * hs + s0[2], nx, ny, nz)

        fun make(): DinoMesh {
            val bw = FloatArray(8); val sum = FloatArray(Bones.COUNT)
            // ---- corps, cou, queue, pattes : une seule peau
            val bodyField = Field { x, y, z -> blend(p.body, x, y, z) }
            add(Sculpt.skin(bodyField, Sculpt.box(p.body), 0.0225f)) { _, x, y, z, nx, ny, nz ->
                val ax = abs(x); hex(p.skin); mix(p.dark, 0.35f * smooth(0.55f, 1f, ny) * smooth(0.30f, 0.05f, ax))
                mix(p.light, 0.85f * smooth(-0.05f, 0.13f, p.belly(z) - y - 1.2f * max(ax - 0.06f, 0f)) * (1f - smooth(0.11f, 0.20f, ax)) * smooth(0.10f, 0.24f, y) * smooth(0.10f, 0.60f, -ny))
                gloss = 0.62f; glow = 0f; ao = shade(x, y, z, nx, ny, nz) * (0.72f + 0.28f * smooth(0f, 0.16f, y))
                val i = vertex(x, y, z, nx, ny, nz); Sculpt.weights(p.body, x, y, z, bw, sum); bw[3] = 0f; bw[7] = 1f; System.arraycopy(bw, 0, w, i * 8, 8)
            }
            // ---- tête : un seul volume, tranché le long du sourire ; la mâchoire est l'autre morceau
            val box = Sculpt.box(p.head); val mz = p.mouth2[0]
            fun skinOf(lower: Boolean, x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) {
                gloss = 0.66f; glow = 0f
                val i: Int
                if (blend(p.head, x, y, z) < -0.010f) { hex(p.skin); mix(p.lip, smooth(-0.010f, -0.020f, blend(p.head, x, y, z))); mix(0xC2414F, smooth(-0.030f, -0.052f, blend(p.head, x, y, z))); val deep = smooth(-0.035f, -0.060f, blend(p.head, x, y, z)); gloss = 0.05f + 0.6f * deep; ao = 0.40f + 0.35f * deep; i = vertex(x, y, z, nx, ny, nz); one(i, if (lower) JAW else HEAD) }
                else { hex(p.skin); if (lower) mix(p.light, 0.16f); ao = shadeHead(x, y, z, nx, ny, nz); i = vertex(x, y, z, nx, ny, nz); one(i, if (lower) JAW else HEAD, 2f) }
            }
            add(Sculpt.skin({ x, y, z -> smax(blend(p.head, x, y, z), min(p.mouthAt(abs(x), z) + 0.003f - y, z - mz), 0.014f) }, box, 0.0165f)) { _, x, y, z, nx, ny, nz -> skinOf(false, x, y, z, nx, ny, nz) }
            val jb = box.copyOf(); jb[4] = p.mouth[0] + 0.12f; jb[2] = mz - 0.12f
            add(Sculpt.skin({ x, y, z -> smax(smax(blend(p.head, x, y, z) + 0.004f, y - p.mouthAt(abs(x), z) + 0.003f, 0.014f), mz - 0.05f - z, 0.02f) }, jb, 0.0145f)) { _, x, y, z, nx, ny, nz -> skinOf(true, x, y, z, nx, ny, nz) }
            // langue, narines
            val tx = p.nostril[2] - 0.17f; val ty = p.mouth[0]; hex(0xFF8C97); gloss = 0.8f; ao = 0.9f; globe(0f, ty - 0.012f, tx, 0.075f * p.eye[0] / 0.2f, 0.022f, 0.115f, JAW)
            for (s in intArrayOf(-1, 1)) { hex(p.lip); gloss = 0.4f; ao = 1f; globe(s * p.nostril[0], p.nostril[1], p.nostril[2], 0.0165f, 0.0125f, 0.012f, HEAD) }

            if (p.frill.isNotEmpty()) add(Sculpt.skin({ x, y, z -> blend(p.frill, x, y, z) }, Sculpt.box(p.frill), 0.021f)) { _, x, y, z, nx, ny, nz ->
                val d = sqrt(x * x + (y - .93f) * (y - .93f)); hex(p.crest); mix(p.crestIn, smooth(.40f, .10f, d)); mix(0xFFB49A, 0.45f * smooth(.42f, .52f, d)); gloss = 0.5f; ao = shadeHead(x, y, z, nx, ny, nz); one(vertex(x, y, z, nx, ny, nz), HEAD) }
            if (p.horns.isNotEmpty()) add(Sculpt.skin({ x, y, z -> blend(p.horns, x, y, z) }, Sculpt.box(p.horns), 0.0155f)) { _, x, y, z, nx, ny, nz ->
                hex(0xFFF1D8); mix(0xE9CFA6, 0.6f * smooth(1.16f, 1.04f, y) * smooth(0.02f, 0.08f, abs(x)) + 0.6f * smooth(.96f, .89f, y)); gloss = 0.55f; ao = shadeHead(x, y, z, nx, ny, nz); one(vertex(x, y, z, nx, ny, nz), HEAD) }
            for (t in p.toes) for (s in intArrayOf(1, -1)) { hex(0xFFF1D8); gloss = 0.6f; ao = 0.88f; globe(s * t.a, t.b, t.c, t.d, t.e, t.f, if (s > 0) t.bone else Bones.other(t.bone)) }
            // écailles du dos : chacune suit la peau où elle est plantée
            for (q in p.bumps) { hex(p.crest); gloss = 0.55f; ao = 1f; Sculpt.weights(p.body, 0f, q[0] - 0.02f, q[1], bw, sum); bw[7] = 0f; val from = n
                globe(0f, q[0], q[1], .036f, .052f * q[2], .050f * q[2], 0); for (i in from until n) System.arraycopy(bw, 0, w, i * 8, 8) }

            for (side in 0..1) eye(side)
            return DinoMesh(v.copyOf(n * SV), w.copyOf(n * 8), ix.copyOf(ni)).also { check(n < 65535) { "dino mesh too big" } }
        }

        private fun eye(side: Int) {
            val s = if (side == 0) 1f else -1f; val cx = s * p.eye[0]; val cy = p.eye[1]; val cz = p.eye[2]; val rad = p.eye[3]
            val look = floatArrayOf(s * LOOK[0], LOOK[1], LOOK[2]); ao = 1f; gloss = 1f
            dome(cx, cy, cz, look, rad, 0f, 180f, 30, 30, Bones.EYE + side) { a -> when { a < 38f -> hex(0x120D14); a < 46f -> { hex(0x120D14); mix(0x5A3320, smooth(38f, 42f, a)) }; a < 49f -> { hex(0x5A3320); mix(0xFFFFFF, smooth(46f, 49f, a)) }; else -> hex(0xFFFDFA) } }
            // les éclats restent là où est la lumière, quand l'œil tourne ; ils passent sous les paupières
            glow = 0.75f; hex(0xFFFFFF)
            for ((dx, dy, dz, k) in listOf(floatArrayOf(s * .60f, .52f, .61f, .30f), floatArrayOf(s * .86f, -.20f, .47f, .13f))) { val l = sqrt(dx * dx + dy * dy + dz * dz); val q = rad * (1.052f - k); globe(cx + dx / l * q, cy + dy / l * q, cz + dz / l * q, rad * k, rad * k, rad * k, HEAD) }
            glow = 0f
            for (b in intArrayOf(Bones.LID, Bones.LOW)) { gloss = 0.6f; ao = 0.95f
                dome(cx, cy, cz, look, rad * (if (b == Bones.LID) 1.085f else 1.065f), 0f, 90f, 16, 30, b + side) { a -> hex(p.skin); if (a > 82f) mix(p.lip, smooth(82f, 85f, a)) } }
        }

        /** Calotte (ou boule entière) autour de l'axe [axis], de [a0] à [a1] degrés depuis cet axe. */
        private fun dome(cx: Float, cy: Float, cz: Float, axis: FloatArray, rad: Float, a0: Float, a1: Float, rows: Int, cols: Int, bone: Int, paint: (Float) -> Unit) {
            val ul = sqrt(axis[2] * axis[2] + axis[0] * axis[0]); val ux = axis[2] / ul; val uz = -axis[0] / ul     // (perpendiculaire, à plat)
            val wx = axis[1] * uz; val wy = axis[2] * ux - axis[0] * uz; val wz = -axis[1] * ux
            val base = n; val edge = a1 < 179f; val all = rows + (if (edge) 1 else 0)
            for (i in 0..all) for (j in 0..cols) {
                val deg = a0 + (a1 - a0) * min(i, rows) / rows; val a = deg * RAD; val t = j.toFloat() / cols * 2f * PI.toFloat(); val q = if (i > rows) rad * 0.93f else rad
                val c = cos(a); val e = sin(a); val nx = axis[0] * c + (ux * cos(t) + wx * sin(t)) * e; val ny = axis[1] * c + wy * sin(t) * e; val nz = axis[2] * c + (uz * cos(t) + wz * sin(t)) * e
                paint(deg); one(vertex(cx + nx * q, cy + ny * q, cz + nz * q, nx, ny, nz), bone)
            }
            for (i in 0 until all) for (j in 0 until cols) { val a = base + i * (cols + 1) + j; tri(a, a + 1, a + cols + 2); tri(a, a + cols + 2, a + cols + 1) }
        }
        private fun globe(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, bone: Int) {
            val rows = 10; val cols = 14; val base = n
            for (i in 0..rows) for (j in 0..cols) {
                val a = PI.toFloat() * i / rows; val t = 2f * PI.toFloat() * j / cols; val x = sin(a) * cos(t); val y = cos(a); val z = sin(a) * sin(t)
                val nx = x / rx; val ny = y / ry; val nz = z / rz; val l = sqrt(nx * nx + ny * ny + nz * nz); one(vertex(cx + x * rx, cy + y * ry, cz + z * rz, nx / l, ny / l, nz / l), bone)
            }
            for (i in 0 until rows) for (j in 0 until cols) { val a = base + i * (cols + 1) + j; tri(a, a + 1, a + cols + 2); tri(a, a + cols + 2, a + cols + 1) }
        }
    }
}
