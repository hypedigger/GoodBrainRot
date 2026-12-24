package com.goodbrainrot.app.ui.arena

import com.goodbrainrot.app.ui.dino.Field
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.pebble
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = 6.2831853f

/** Ce que portent les compagnons : l'écharpe nouée de chacun, et la coiffe choisie. Tout est cousu dans le maillage de l'animal. */
internal object Attire {
    /** Rayon de la peau autour du cou, à la hauteur [y], dans la direction [a] (0 : devant). */
    private fun reach(f: Field, a: Float, y: Float, z0: Float): Float { var r = 0.03f; for (i in 0 until 60) { val d = f.at(sin(a) * r, y, z0 + cos(a) * r); if (d > -0.0008f) break; r += max(0.0015f, -d * 0.7f) }; return r }

    fun scarf(k: PeltMaker, n: Beast, f: Field) {
        val a = n.a; val b = MB(); val c = n.pop; val z0 = -0.01f; val puff = 0.020f + 0.06f * a.girth
        fun ringY(t: Float) = a.scarfY + 0.012f - a.scarfDrop * (0.5f + 0.5f * cos(t)).let { it * it }
        // ---- le tour de cou : un pli d'étoffe épais, qui descend devant
        val rows = 64; val seg = 18; val p = FloatArray((rows + 1) * (seg + 1) * 3); val ref = FloatArray(p.size); val cl = FloatArray((rows + 1) * (seg + 1) * 4)
        for (i in 0..rows) { val t = (i % rows) * TAU / rows; val front = (0.5f + 0.5f * cos(t)); val y0 = ringY(t); val hh = (0.050f + 0.10f * a.girth) * (1f + 0.25f * front * front - 0.45f * sstep(0.95f, 1f, front))
            for (j in 0..seg) { val e = (j % seg) * TAU / seg; val fold = 1f + 0.13f * sin(e * 4f + 2.2f * sin(t * 2f) + 3f * SN.vn(t * 2f, 1f, 5, 0)); val y = y0 + sin(e) * hh * (0.94f + 0.06f * fold); val r = reach(f, t, y, z0) + puff * (0.55f + 1.0f * max(0f, cos(e)) * fold) + (if (cos(e) < 0f) cos(e) * puff * 0.6f else 0f)
                val o = (i * (seg + 1) + j) * 3; p[o] = sin(t) * r; p[o + 1] = y; p[o + 2] = z0 + cos(t) * r; ref[o] = sin(t) * cos(e); ref[o + 1] = sin(e); ref[o + 2] = cos(t) * cos(e)
                val q = i * (seg + 1) + j; val sh = 0.80f + 0.20f * sstep(0.88f, 1.10f, fold); for (g in 0..2) cl[q * 4 + g] = c[g] * sh; cl[q * 4 + 3] = 0.55f + 0.45f * sstep(-0.6f, 0.5f, cos(e)) } }
        b.wild(CLOTH, 0f) { b.grid(rows + 1, seg + 1, p, FloatArray((rows + 1) * (seg + 1) * 2), ref, cl, true) }
        // ---- le nœud
        val ky = ringY(0f) - 0.012f; val kz = z0 + reach(f, 0f, ky, z0) + puff * 1.25f; val s = 0.030f + 0.095f * a.girth
        b.wild(CLOTH, 0f) { b.paint(c, 0.96f); b.push(); b.translate(0f, ky, kz); b.pebble(0f, 0f, 0f, s * 0.92f, s * 0.86f, s * 0.66f, 14, 22, 2.5f) { x, y, _ -> b.paint(c, 0.82f + 0.18f * (0.5f + 0.5f * sin(x * 9f + y * 3f))) }; b.pop() }
        k.add(b, Bone.CHEST) { _, y, _, w -> val q = 0.30f * sstep(a.scarfY - 0.03f, a.scarfY + 0.07f, y); w[0] = Bone.CHEST.toFloat(); w[1] = Bone.HEAD.toFloat(); w[4] = 1f - q; w[5] = q; w[6] = 0f }
        // ---- les deux pans, portés chacun par quatre os
        for (q in 0..1) { b.clear(); val sg = if (q == 0) -1f else 1f; val len = 0.115f + 0.82f * a.girth - q * 0.02f; val dx = sg * 0.42f; val dy = -0.88f; val dz = 0.22f
            for (i in 0..4) { val o = (q * 5 + i) * 3; val t = i / 4f; n.scarf[o] = dx * len * t; n.scarf[o + 1] = ky - 0.004f + dy * len * t; n.scarf[o + 2] = kz + 0.006f + q * 0.010f + dz * len * t * 0.4f }
            val o = q * 15; val nx = -dy; val ny = dx; val nl = sqrt(nx * nx + ny * ny); val ax = nx / nl; val ay = ny / nl
            for (face in 0..1) b.wild(CLOTH, 0f) { b.sheet(17, 11, floatArrayOf(0f, 0.2f, if (face == 0) 1f else -1f), { u, v, r -> val w = s * (0.34f + 1.25f * sstep(0f, 0.55f, u)) * (if (u > 0.82f) 1f else 1f); val cut = 1f - 0.16f * (0.5f + 0.5f * v * sg) * sstep(0.6f, 1f, u); val uu = u * cut; val ripple = 0.16f * w * sin(v * 5.2f + 1.3f * q) * sstep(0f, 0.3f, u) + s * 0.20f * (1f - u) * (1f - v * v)
                val bx = n.scarf[o] + (n.scarf[o + 12] - n.scarf[o]) * uu; val by = n.scarf[o + 1] + (n.scarf[o + 13] - n.scarf[o + 1]) * uu; val bz = n.scarf[o + 2] + (n.scarf[o + 14] - n.scarf[o + 2]) * uu
                r[0] = bx + ax * w * v; r[1] = by + ay * w * v; r[2] = bz + ripple + (if (face == 0) 0.0045f else -0.0045f) * (1f - v * v * v * v) }) { u, v -> b.paint(c, (0.80f + 0.20f * (0.5f + 0.5f * sin(v * 5.2f + 1.3f * q))) * (1f - 0.10f * sstep(0.86f, 0.9f, kotlin.math.abs(v))), 0.72f + 0.28f * u) } }
            val len2 = n.scarf[o + 13] - n.scarf[o + 1]
            k.add(b, Bone.SCARF) { _, y, _, w -> val t = ((y - n.scarf[o + 1]) / len2 * 4f).coerceIn(0f, 3.999f) - 0.5f; val i = max(0, kotlin.math.floor(t).toInt()).coerceAtMost(2); val e = (t - i).coerceIn(0f, 1f); w[0] = (Bone.SCARF + q * 4 + i).toFloat(); w[1] = w[0] + 1f; w[2] = w[0]; w[4] = 1f - e; w[5] = e; w[6] = 0f } }
        @Suppress("UNUSED_EXPRESSION") PI
    }

    fun hat(k: PeltMaker, n: Beast) { @Suppress("UNUSED_EXPRESSION") k; @Suppress("UNUSED_EXPRESSION") n }
}
