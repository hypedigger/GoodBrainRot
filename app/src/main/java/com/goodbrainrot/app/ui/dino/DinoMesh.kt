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
 * L'animal entier en un seul maillage à peau souple : peau, collerette, cornes, ongles, écailles ; ou pelage, vêtements, bec.
 * Construit une fois par espèce, hors du fil de l'interface, et gardé pour toute la vie de l'appli. [furry] : combien d'indices, au
 * début de la liste, portent du poil (les couches de poils ne redessinent que ceux-là).
 */
internal class DinoMesh(val v: FloatArray, val w: FloatArray, val ix: ShortArray, val furry: Int = 0) {
    val mesh by lazy { SkinMesh(v, ix, w).also { it.furry = furry } }

    companion object {
        private val done = HashMap<Species, DinoMesh>()
        fun of(s: Species): DinoMesh = synchronized(this) { done.getOrPut(s) { val p = Plan.of(s); if (p.coat == null) Maker(p).make() else Maker(p).dress(p.coat) } }
        /** Un compagnon à poil hors de son jeu : sa peau [coarse] fois moins fine, sans rien garder. */
        fun plain(p: Plan, coarse: Float): DinoMesh = Maker(p).dress(p.coat!!, coarse)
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
                val ax = abs(x); val q = p.bib; hex(p.skin); mix(p.dark, 0.30f * smooth(0.5f, 1f, ny) * smooth(0.30f, 0.05f, ax))
                mix(p.light, 0.92f * smooth(0.20f, 0.75f, -ny + (if (z > 0f) 0.58f * nz else 0f)) * smooth(q[1], q[0], ax) * smooth(q[2], q[3], y) * smooth(q[4], q[5], y))
                gloss = 0.30f; glow = 0f; ao = shade(x, y, z, nx, ny, nz) * (0.72f + 0.28f * smooth(0f, 0.16f, y))
                val i = vertex(x, y, z, nx, ny, nz); Sculpt.weights(p.body, x, y, z, bw, sum); bw[3] = 0f; bw[7] = 1f; System.arraycopy(bw, 0, w, i * 8, 8)
            }
            // ---- tête : un seul volume ; le menton suit la mâchoire en douceur, le visage est dessiné au pixel par le nuanceur
            add(Sculpt.skin({ x, y, z -> blend(p.head, x, y, z) }, Sculpt.box(p.head), 0.0165f)) { _, x, y, z, nx, ny, nz ->
                val q = p.chin; hex(p.skin); mix(p.light, 0.85f * smooth(q[0], q[1], y - q[2] * x * x) * smooth(q[3], q[4], z))
                gloss = 0.30f; glow = 0f; ao = shadeHead(x, y, z, nx, ny, nz); val i = vertex(x, y, z, nx, ny, nz); val j = p.face.jaw(x, y, z)
                one(i, HEAD, 2f); w[i * 8 + 1] = JAW.toFloat(); w[i * 8 + 4] = 1f - j; w[i * 8 + 5] = j
            }

            if (p.frill.isNotEmpty()) add(Sculpt.skin({ x, y, z -> blend(p.frill, x, y, z) }, Sculpt.box(p.frill), 0.021f)) { _, x, y, z, nx, ny, nz ->
                val d = sqrt(x * x + (y - .93f) * (y - .93f)); hex(p.crest); mix(p.crestIn, smooth(.36f, .12f, d)); mix(p.crestEdge, smooth(.40f, .50f, d)); gloss = 0.30f; ao = shadeHead(x, y, z, nx, ny, nz); one(vertex(x, y, z, nx, ny, nz), HEAD) }
            if (p.horns.isNotEmpty()) add(Sculpt.skin({ x, y, z -> blend(p.horns, x, y, z) }, Sculpt.box(p.horns), 0.0145f)) { _, x, y, z, nx, ny, nz ->
                hex(0xFFF4E0); mix(0xF0D8B0, 0.5f * smooth(.05f, 0f, abs(blend(p.head, x, y, z)))); gloss = 0.45f; ao = shadeHead(x, y, z, nx, ny, nz); one(vertex(x, y, z, nx, ny, nz), HEAD) }
            for (t in p.toes) for (s in intArrayOf(1, -1)) { hex(0xFFF4E0); gloss = 0.45f; ao = 0.90f; globe(s * t.a, t.b, t.c, t.d, t.e, t.f, if (s > 0) t.bone else Bones.other(t.bone)) }
            // écailles du dos : chacune suit la peau où elle est plantée
            for (q in p.bumps) { hex(p.crest); gloss = 0.30f; ao = 1f; Sculpt.weights(p.body, 0f, q[0] - 0.02f, q[1], bw, sum); bw[7] = 0f; val from = n
                globe(0f, q[0], q[1], .036f, .052f * q[2], .050f * q[2], 0); for (i in from until n) System.arraycopy(bw, 0, w, i * 8, 8) }

            return DinoMesh(v.copyOf(n * SV), w.copyOf(n * 8), ix.copyOf(ni)).also { check(n < 65535) { "dino mesh too big" } }
        }

        // ---- à poil ou à plumes : les morceaux de [Coat], chacun peint par sa fonction ; les morceaux poilus d'abord
        private fun Part.near(x: Float, y: Float, z: Float): Float {
            // (hors de sa boîte, un morceau est loin : on ne l'évalue pas)
            val px: Float; val py: Float; val pz: Float; val k = if (head) hs else 1f
            if (head) { px = (x - s0[0]) / hs + s0[0]; py = (y - s0[1]) / hs + s0[1]; pz = (z - s0[2]) / hs + s0[2] } else { px = x; py = y; pz = z }
            val dx = max(box[0] - px, px - box[3]); val dy = max(box[1] - py, py - box[4]); val dz = max(box[2] - pz, pz - box[5]); val far = max(dx, max(dy, dz))
            return (if (far > 0.05f) far else field.at(px, py, pz)) * k
        }
        fun dress(c: Coat, coarse: Float = 1f): DinoMesh {
            val bw = FloatArray(8); val sum = FloatArray(Bones.COUNT); val dab = Dab(); val parts = c.parts.sortedBy { !it.furry }; var furry = 0
            for (q in parts) {
                add(q.ready ?: Sculpt.skin(q.field, q.box, q.h * (if (q.h > 0.011f) coarse else 1f))) { _, x, y, z, nx, ny, nz ->
                    dab.gloss = 0.08f; dab.fur = 0f; dab.mark = -1f; dab.band = -0.4f; with(q.tone) { dab.at(x, y, z, nx, ny, nz) }
                    r = dab.r; g = dab.g; b = dab.b; gloss = dab.gloss; glow = dab.mark
                    val k = if (q.head) hs else 1f; val wx = if (q.head) (x - s0[0]) * hs + s0[0] else x; val wy = if (q.head) (y - s0[1]) * hs + s0[1] else y; val wz = if (q.head) (z - s0[2]) * hs + s0[2] else z
                    var far = 9f; var near = 9f; for (o in parts) { far = min(far, o.near(wx + nx * 0.11f, wy + ny * 0.11f, wz + nz * 0.11f)); near = min(near, o.near(wx + nx * 0.035f, wy + ny * 0.035f, wz + nz * 0.035f)) }
                    ao = 0.30f + 0.70f * (0.6f * (far / 0.11f).coerceIn(0f, 1f) + 0.4f * (near / 0.035f).coerceIn(0f, 1f)); if (!q.head) ao *= 0.76f + 0.24f * smooth(0f, 0.16f, wy)
                    val i = vertex(x, y, z, nx, ny, nz); val len = 0.4f * dab.fur.coerceIn(0f, 1f) / k
                    when (q.hold) {
                        Hold.BODY -> { Sculpt.weights(p.body, x, y, z, bw, sum); bw[3] = 0f; bw[7] = if (q.furry) 1f + len else dab.band.coerceIn(-0.4f, 0.4f); System.arraycopy(bw, 0, w, i * 8, 8) }
                        Hold.HEAD -> { Sculpt.weights(p.head, x, y, z, bw, sum); var e = 0f; for (t in 0..2) if (bw[t] >= Bones.EAR) e += bw[4 + t]
                            val j = p.face.jaw(x, y, z) * (1f - e); one(i, HEAD, if (q.furry) 2f + len else dab.band.coerceIn(-0.4f, 0.4f)); val o = i * 8; w[o + 1] = JAW.toFloat(); w[o + 2] = (if (x < 0f) Bones.other(Bones.EAR) else Bones.EAR).toFloat(); w[o + 4] = 1f - j - e; w[o + 5] = j; w[o + 6] = e }
                        Hold.SOFT -> {
                            if (q.face) spine(p, y, bw) else { Sculpt.weights(q.own, x, y, z, bw, sum); bw[3] = 0f; bw[7] = dab.band.coerceIn(-0.4f, 0.4f) }
                            // le visage prend le repère de la tête, et la mâchoire sa part
                            if (q.face) { bw[7] = if (bw[0] == HEAD.toFloat() && z > 0f) 2f else 1f; val j = if (bw[0] == HEAD.toFloat()) p.face.jaw(x, y, z) * smooth(p.face.mouth[1] - 0.30f, p.face.mouth[1] - 0.10f, y) else 0f; if (j > 0f) { bw[2] = JAW.toFloat(); bw[6] = bw[4] * j; bw[4] *= 1f - j } }
                            System.arraycopy(bw, 0, w, i * 8, 8) }
                        Hold.BONE -> one(i, if (x < 0f) Bones.other(q.bone) else q.bone, if (q.furry) 1f + len else dab.band.coerceIn(-0.4f, 0.4f))
                    }
                }
                if (q.furry) furry = ni
            }
            return DinoMesh(v.copyOf(n * SV), w.copyOf(n * 8), ix.copyOf(ni), furry).also { check(n < 65535) { "companion mesh too big: $n" } }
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

/** Un corps tout d'une pièce : à chaque hauteur, l'étage du dessous et celui du dessus, mêlés très doucement. La tête d'abord dès qu'elle compte. */
private fun spine(p: Plan, y: Float, bw: FloatArray) {
    val lo = 0.30f; val hi = p.pivot[1] + 0.09f; val u = ((y - lo) / (hi - lo)).coerceIn(0f, 1f) * 3f; val i = u.toInt().coerceAtMost(2); val k = smooth(0f, 1f, u - i); java.util.Arrays.fill(bw, 0f)
    val a = CHAIN[i].toFloat(); val b = CHAIN[i + 1].toFloat(); if (i == 2 && k > 0f) { bw[0] = b; bw[1] = a; bw[4] = k; bw[5] = 1f - k } else { bw[0] = a; bw[1] = b; bw[4] = 1f - k; bw[5] = k }; bw[2] = bw[1]
}
private val CHAIN = intArrayOf(Bones.HIPS, Bones.CHEST, Bones.NECK, HEAD)
