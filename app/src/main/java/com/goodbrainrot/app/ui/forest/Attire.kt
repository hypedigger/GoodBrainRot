package com.goodbrainrot.app.ui.forest

import com.goodbrainrot.app.ui.dino.Field
import com.goodbrainrot.app.ui.dino.blend
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import kotlin.math.abs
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
        val a = n.a; val b = MB(); val c = n.pop; val z0 = -0.01f; val puff = 0.013f + 0.045f * a.girth
        // ---- le tour de cou : un pli d'étoffe épais, qui descend devant
        val rows = 64; val seg = 18; val p = FloatArray((rows + 1) * (seg + 1) * 3); val ref = FloatArray(p.size); val cl = FloatArray((rows + 1) * (seg + 1) * 4)
        for (i in 0..rows) { val t = (i % rows) * TAU / rows; val front = (0.5f + 0.5f * cos(t)); val y0 = a.ringY(t); val hh = (0.022f + 0.115f * a.girth) * (1f + 0.25f * front * front - 0.45f * sstep(0.95f, 1f, front))
            for (j in 0..seg) { val e = (j % seg) * TAU / seg; val fold = 1f + 0.13f * sin(e * 4f + 2.2f * sin(t * 2f) + 3f * SN.vn(t * 2f, 1f, 5, 0)); val y = y0 + sin(e) * hh * (0.94f + 0.06f * fold); val r = reach(f, t, y, z0) + puff * (0.55f + 1.0f * max(0f, cos(e)) * fold) + (if (cos(e) < 0f) cos(e) * puff * 0.6f else 0f)
                val o = (i * (seg + 1) + j) * 3; p[o] = sin(t) * r; p[o + 1] = y; p[o + 2] = z0 + cos(t) * r; ref[o] = sin(t) * cos(e); ref[o + 1] = sin(e); ref[o + 2] = cos(t) * cos(e)
                val q = i * (seg + 1) + j; val sh = 0.80f + 0.20f * sstep(0.88f, 1.10f, fold); for (g in 0..2) cl[q * 4 + g] = c[g] * sh; cl[q * 4 + 3] = 0.55f + 0.45f * sstep(-0.6f, 0.5f, cos(e)) } }
        b.wild(CLOTH, 0f) { b.grid(rows + 1, seg + 1, p, FloatArray((rows + 1) * (seg + 1) * 2), ref, cl, true) }
        // ---- le nœud
        val ky = a.ringY(0f) - 0.012f; val kz = z0 + reach(f, 0f, ky, z0) + puff * 1.25f; val s = 0.030f + 0.095f * a.girth; n.knot = kz + s * 0.66f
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
    }

    /** La coiffe, cousue sur la tête : tout vient du sous-bois. */
    fun hat(k: PeltMaker, n: Beast) {
        val a = n.a; val h = n.look.hat; if (h == Hat.NONE && n.growth < 3) return
        val b = MB(); val g = a.girth
        // la peau du crâne : hauteur au-dessus d'un point, avancée devant un point
        fun over(x: Float, z: Float): Float { var y = a.crown + 0.25f; while (y > a.neck[1] && blend(a.head, abs(x), y, z) > 0f) y -= 0.004f; return y }
        fun side(y: Float, z: Float): Float { var x = 0.45f; while (x > 0f && blend(a.head, x, y, z) > 0f) x -= 0.004f; return x }
        fun round(y: Float, t: Float, z0: Float): Float { var r = 0.45f; while (r > 0f && blend(a.head, abs(sin(t) * r), y, z0 + cos(t) * r) > 0f) r -= 0.004f; return r }
        val top = over(0f, a.crownZ)
        /** Couvre-chef posé un peu de côté, son bord bien enfoncé dans le poil. */
        fun cap(sink: Float, tilt: Float, back: Float, block: () -> Unit) { b.push(); b.translate(0f, top - sink, a.crownZ); b.rotate(-back, 1f, 0f, 0f); b.rotate(tilt, 0f, 0f, 1f); block(); b.pop() }
        when (h) {
            Hat.NONE -> {}
            Hat.PARTY -> cap(0.045f, -8f, 4f) { // la cupule de gland, avec sa queue
                val r = g * 0.78f; b.wild(WOOD, 0.05f) { b.turned(floatArrayOf(-0.012f, 0f, r * 0.18f, r * 0.42f, r * 0.60f, r * 0.66f), floatArrayOf(r * 0.90f, r, r * 0.96f, r * 0.72f, r * 0.34f, 0f), 40, 20) { _, _ -> b.paint(rgb(0x7A5636)) } }
                b.wild(WOOD, 0.08f) { for (i in 0 until 104) { val t = (i + 0.5f) / 104f; val an = i * 2.39996f * 57.29578f; val e = t * 1.42f; b.push(); b.rotate(an, 0f, 1f, 0f); b.translate(0f, r * 0.66f * sin(e), r * cos(e) * 0.99f); b.rotate(-e * 57.3f * 0.85f, 1f, 0f, 0f); val q = r * (0.135f - 0.055f * t); b.pebble(0f, 0f, 0f, q, q * 0.80f, q * 0.42f, 6, 9, 2.3f) { _, y, _ -> b.paint(rgb(0x94693F), 0.72f + 0.40f * sstep(-0.8f, 0.8f, -y)) }; b.pop() }
                    b.paint(rgb(0x6B4A2E)); b.rope(floatArrayOf(0f, r * 0.60f, 0f, 0.006f, r * 0.82f, 0f, 0.026f, r * 1.05f, 0.006f), 0.013f, 0.011f, 9, 4) } }
            Hat.BOW -> { val e = 0.10f + 0.30f * g; b.push(); b.translate(side(a.crown - 0.06f, 0f) * 0.72f, over(side(a.crown - 0.06f, 0f) * 0.72f, 0.02f) + 0.018f, 0.03f); b.rotate(-32f, 0f, 0f, 1f); b.rotate(10f, 1f, 0f, 0f); b.wild(CLOTH, 0f) { for (s in intArrayOf(-1, 1)) { b.push(); b.translate(s * e * 0.52f, 0.004f, 0f); b.rotate(s * 14f, 0f, 0f, 1f); b.pebble(0f, 0f, 0f, e * 0.50f, e * 0.36f, e * 0.20f, 16, 26, 2.5f) { x, y, _ -> b.paint(n.pop, 0.74f + 0.30f * (0.5f + 0.5f * sin(y * 8f + s * x * 2f)) * sstep(-1f, 0.4f, s * x)) }; b.pop() }; b.paint(n.pop, 0.90f); b.pebble(0f, 0f, 0.012f, e * 0.16f, e * 0.19f, e * 0.17f, 12, 16, 2.6f) }; b.pop() }
            Hat.CAP -> cap(0.050f, 6f, 2f) { // trois feuilles d'automne qui se chevauchent, la plus grande en visière
                val c = listOf(rgb(0xA9522A), rgb(0xC58A34), rgb(0x8E6B2E)); val r = g * 1.02f
                for (i in 0 until 7) { b.push(); b.rotate(i * 51.4f + 180f, 0f, 1f, 0f); b.translate(0f, r * 0.40f, 0.0f); b.rotate(96f, 1f, 0f, 0f); b.wild(LEAF, 0.15f) { b.paint(c[i % 3], 0.92f + 0.12f * (i % 2)); b.leaf(r * 1.18f, r * 0.50f, 0.18f, -0.42f) }; b.pop() }
                b.push(); b.translate(0f, r * 0.44f, r * 0.05f); b.rotate(97f, 1f, 0f, 0f); b.wild(LEAF, 0.15f) { b.paint(rgb(0xB8642C)); b.leaf(r * 1.75f, r * 0.66f, 0.25f, -0.22f) }; b.pop()
                b.wild(WOOD, 0.05f) { b.paint(rgb(0x6B4A2E)); b.rope(floatArrayOf(0f, r * 0.40f, 0f, 0f, r * 0.52f, 0f, 0.022f, r * 0.64f, 0f), 0.010f, 0.008f, 8, 3) } }
            Hat.GLASSES -> { val e = a.eye; val f = if (n.dress.hat != null) 1.9f else 1f      // une monture de couleur est aussi plus épaisse : elle doit se voir de loin
                val r = e[3] * 1.36f; val z = e[2] + e[3] * 0.80f; b.wild(WOOD, 0.10f) { b.paint(rgb(n.dress.hat ?: 0x8C6242))
                for (s in intArrayOf(-1, 1)) { b.push(); b.translate(s * e[0] * 1.06f, e[1], z); b.rotate(s * a.look[0] * 42f, 0f, 1f, 0f); val p = FloatArray(25 * 3) { val t = (it / 3) * TAU / 24; when (it % 3) { 0 -> sin(t) * r; 1 -> cos(t) * r; else -> 0f } }; b.rope(p, 0.0085f * f, 0.0085f * f, 8, 1); b.pop()
                    val x = side(e[1], 0f) + 0.012f; b.rope(floatArrayOf(s * (e[0] * 1.06f + r * 0.92f), e[1], z - r * 0.5f, s * (x * 1.02f), e[1] + 0.006f, 0.06f, s * x, e[1] + 0.010f, -0.05f), 0.0075f * f, 0.006f * f, 8, 4) }
                b.rope(floatArrayOf(-e[0] * 1.06f + r * 0.92f, e[1] + 0.012f, z + 0.006f, 0f, e[1] + 0.022f, z + 0.030f, e[0] * 1.06f - r * 0.92f, e[1] + 0.012f, z + 0.006f), 0.0080f * f, 0.0080f * f, 8, 4) }
                b.push(); b.translate(e[0] * 1.06f + r * 0.95f, e[1] + r * 0.62f, z - r * 0.35f); b.rotate(-50f, 0f, 0f, 1f); b.wild(LEAF, 0.15f) { b.paint(rgb(0x7FA23A)); b.leaf(0.075f, 0.022f, 0.3f, 0.3f) }; b.pop() }
            Hat.FLOWER -> { val x = side(a.crown - 0.08f, 0f) * 0.74f; b.push(); b.translate(x, over(x, 0.03f) + 0.010f, 0.05f); b.rotate(-38f, 0f, 0f, 1f); b.rotate(34f, 1f, 0f, 0f); val r = g * 0.44f
                b.wild(LEAF, 0.10f) { for (i in 0 until 17) { b.push(); b.rotate(i * 360f / 17f, 0f, 1f, 0f); b.rotate(78f + 5f * (i % 2), 1f, 0f, 0f); b.paint(rgb(0xF6F1E6), 0.94f + 0.06f * (i % 3)); b.leaf(r * (0.98f + 0.08f * (i % 2)), r * 0.155f, 0.25f, 0.20f); b.pop() }; for (s in intArrayOf(-1, 1)) { b.push(); b.translate(0f, -0.012f, 0f); b.rotate(s * 62f + 20f, 0f, 1f, 0f); b.rotate(88f, 1f, 0f, 0f); b.paint(rgb(0x5E8A34)); b.leaf(r * 1.45f, r * 0.34f, 0.3f, 0.3f); b.pop() } }
                b.wild(MOSS, 0f) { b.pebble(0f, 0.008f, 0f, r * 0.30f, r * 0.19f, r * 0.30f, 12, 18) { _, y, _ -> b.paint(rgb(0xE8A92C), 0.80f + 0.30f * sstep(-0.2f, 0.9f, y)) } }; b.pop() }
            Hat.PHONES -> { val y = a.eye[1] - 0.010f; val x = side(y, -0.01f); val up = over(0f, -0.01f) + 0.018f; val p = FloatArray(17 * 3); for (i in 0..16) { val t = (i / 16f - 0.5f) * 3.14159f; val q = cos(t); p[i * 3] = sin(t) * (x + 0.02f); p[i * 3 + 1] = y + (up - y) * q.coerceAtLeast(0f).let { sqrt(it) }; p[i * 3 + 2] = -0.01f }
                b.wild(WOOD, 0.05f) { b.paint(rgb(0x7D5A3E)); b.rope(p, 0.016f, 0.016f, 10, 2) }
                for (s in intArrayOf(-1, 1)) { b.wild(MOSS, 0f) { b.pebble(s * (x + 0.026f), y, -0.01f, 0.048f, g * 0.40f, g * 0.40f, 18, 24) { _, v, _ -> b.paint(rgb(0x7C9A3A), 0.86f + 0.12f * v) } }; b.wild(WOOD, 0.55f) { b.pebble(s * (x + 0.062f), y, -0.01f, 0.026f, g * 0.24f, g * 0.24f, 14, 20) { _, v, _ -> b.paint(rgb(0x6E3A1E), 0.90f + 0.18f * v) } } } }
            Hat.CROWN -> { val y = over(0f, a.crownZ) - 0.052f; for (w in 0..2) b.wild(WOOD, 0.05f) { val m = 40; val p = FloatArray((m + 1) * 3); for (i in 0..m) { val t = i * TAU / m; val r = round(y - 0.012f, t, a.crownZ) + 0.016f + 0.007f * cos(t * 7f + w * 2.1f); p[i * 3] = sin(t) * r; p[i * 3 + 1] = y + 0.012f * sin(t * 7f + w * 2.1f) + 0.012f * sin(t); p[i * 3 + 2] = a.crownZ + cos(t) * r }; b.paint(rgb(if (w == 1) 0x9A7350 else 0x7A573A)); b.rope(p, 0.0095f, 0.0095f, 8, 1) }
                for (i in 0 until 11) { val t = i * TAU / 11f; val r = round(y - 0.012f, t, a.crownZ) + 0.018f; val tall = if (i % 11 == 0) 1.5f else if (i % 2 == 0) 1.1f else 0.8f; b.push(); b.translate(sin(t) * r, y + 0.006f, a.crownZ + cos(t) * r); b.rotate(t * 57.3f, 0f, 1f, 0f); b.rotate(13f, 1f, 0f, 0f); b.wild(LEAF, 0.45f) { b.paint(rgb(0xD9A02E), 0.86f + 0.16f * (i % 2)); b.leaf(0.105f * tall, 0.034f * tall, 0.35f, 0.18f) }; b.pop()
                    if (i % 2 == 1) for (q in 0..1) b.wild(SMOOTH, 0.62f) { b.paint(rgb(0xA5231E)); b.pebble(sin(t + 0.10f * q) * (r + 0.014f), y + 0.004f - 0.022f * q, a.crownZ + cos(t + 0.10f * q) * (r + 0.014f), 0.0155f, 0.0155f, 0.0155f, 10, 12) } } }
            Hat.WIZARD -> cap(0.075f, -7f, -9f) { // une campanule retournée, sa pointe qui retombe
                val r = g * 1.02f; val hh = g * 2.05f; val c0 = rgb(n.dress.hat ?: 0x6C5FB4); val c1 = n.dress.hat?.let { FloatArray(3) { q -> c0[q] * 0.70f } } ?: rgb(0x4B3F8E); b.wild(LEAF, 0.12f) { val rows = 22; val seg = 60; val p = FloatArray((rows + 1) * (seg + 1) * 3); val ref = FloatArray(p.size); val cl = FloatArray((rows + 1) * (seg + 1) * 4)
                    for (i in 0..rows) for (j in 0..seg) { val u = i / rows.toFloat(); val t = (j % seg) * TAU / seg; val five = abs(sin(t * 2.5f)); val flare = sstep(0.24f, 0f, u); val rad = r * (0.96f - 0.50f * sstep(0f, 0.75f, u) - 0.44f * sstep(0.55f, 1f, u)) * (1f - 0.05f * (1f - five) * (1f - u)) + r * 0.36f * flare * (0.65f + 0.35f * five); val bend = u * u; val o = (i * (seg + 1) + j) * 3
                        p[o] = sin(t) * rad + bend * hh * 0.30f; p[o + 1] = hh * u * (1f - 0.20f * bend) - 0.028f * flare * (1f - five); p[o + 2] = cos(t) * rad - bend * hh * 0.16f; ref[o] = sin(t); ref[o + 1] = 0.3f; ref[o + 2] = cos(t); val q = i * (seg + 1) + j; val vein = sstep(0.16f, 0.02f, 1f - five); val dk = 0.72f + 0.30f * u;  for (e in 0..2) cl[q * 4 + e] = (c0[e] + (c1[e] - c0[e]) * vein) * dk; cl[q * 4 + 3] = 1f }
                    b.grid(rows + 1, seg + 1, p, FloatArray((rows + 1) * (seg + 1) * 2), ref, cl, true) }
                b.push(); b.translate(hh * 0.30f, hh * 0.80f, -hh * 0.16f); b.rotate(-40f, 0f, 0f, 1f); b.wild(LEAF, 0.2f) { b.paint(rgb(0x6F9440)); b.pebble(0f, 0f, 0f, 0.020f, 0.017f, 0.020f, 10, 14); b.rope(floatArrayOf(0f, 0f, 0f, 0.012f, 0.040f, 0f, 0.042f, 0.062f, 0f), 0.008f, 0.006f, 8, 4); for (i in 0 until 5) { b.push(); b.rotate(i * 72f, 0f, 1f, 0f); b.rotate(150f, 1f, 0f, 0f); b.leaf(0.062f, 0.012f, 0.3f, 0.2f); b.pop() } }; b.pop() }
            Hat.COOK -> cap(0.095f, 7f, 2f) { b.push(); b.translate(0f, -g * 0.10f, 0f); val r = g * 1.30f; val cream = rgb(0xE8D9BC); val red = rgb(n.dress.hat ?: 0xA83A26)
                b.wild(SMOOTH, 0.05f) { b.lathe(floatArrayOf(r * 0.12f, r * 0.05f, 0.004f, 0f), floatArrayOf(r * 0.3f, r * 0.62f, r * 0.86f, r * 0.96f), 150, null, { u, _ -> val q = 0.5f + 0.5f * cos(u * TAU * 50f); b.paint(cream, 0.55f + 0.30f * q, 0.7f) }) }
                b.wild(SMOOTH, 0.40f) { b.turned(floatArrayOf(0f, r * 0.03f, r * 0.18f, r * 0.42f, r * 0.62f, r * 0.68f), floatArrayOf(r * 0.95f, r, r * 0.97f, r * 0.74f, r * 0.38f, 0f), 56, 24) { u, v -> val q = 0.86f + 0.22f * SN.vn(u * 9f, v * 5f, 3, 9); b.paint(red, q) } }
                b.wild(SMOOTH, 0.08f) { b.paint(rgb(0xF1E6D0)); for (i in 0 until 17) { val an = i * 2.4f; val q = sqrt((i + 0.6f) / 17f) * 0.88f; val y = r * 0.68f * sqrt(max(0f, 1f - q * q * 0.97f)); val s = r * (0.055f + 0.05f * SN.hash(i, 3, 3)); b.pebble(cos(an) * q * r * 0.985f, y * 0.99f, sin(an) * q * r * 0.985f, s, s * 0.45f, s, 6, 10) } }; b.pop() }
        }
        if (b.nv > 0) k.add(b, Bone.HEAD)
        // ---- ce qu'il gagne en grandissant, épinglé sur le nœud : un gland, puis une feuille d'or
        if (n.growth >= 3) { val m = MB(); m.push(); m.translate(0f, a.ringY(0f) - 0.012f, n.knot + 0.008f); if (n.growth == 3) { m.wild(WOOD, 0.45f) { m.paint(rgb(0xB07A3C)); m.pebble(0f, -0.016f, 0f, 0.021f, 0.026f, 0.017f, 12, 16, 2.2f) }; m.wild(WOOD, 0.05f) { m.paint(rgb(0x6E4B2E)); m.pebble(0f, 0.006f, 0f, 0.025f, 0.013f, 0.021f, 10, 16); m.rope(floatArrayOf(0f, 0.014f, 0f, 0.004f, 0.030f, 0f), 0.004f, 0.004f, 6, 2) } }
            else m.wild(LEAF, 0.55f) { m.paint(rgb(0xDDA636)); for (i in 0 until 5) { m.push(); m.rotate((i - 2) * 50f, 0f, 0f, 1f); m.rotate(-12f, 1f, 0f, 0f); m.leaf(0.050f - 0.008f * abs(i - 2), 0.013f, 0.3f, 0.2f); m.pop() }; m.rope(floatArrayOf(0f, 0.004f, 0f, 0f, -0.032f, 0f), 0.0035f, 0.003f, 6, 2) }; m.pop(); k.add(m, Bone.CHEST) }
    }
}
