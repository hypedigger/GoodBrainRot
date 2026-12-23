package com.goodbrainrot.app.ui.matter

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Ce que le rendu a besoin de savoir de la grille, rangé en textures : hauteurs, rives, ombres portées, creux. Du calcul
 * pur, sur des tableaux réutilisés d'une image à l'autre.
 */
internal class MatterField(val nx: Int, val nz: Int) {
    val n = nx * nz
    /** Voir l'en-tête de [MatterShaders] pour le contenu de chaque texture. */
    val h = FloatArray(n * 4); val l = FloatArray(n * 4)
    val c = ByteArray(n * 4); val d = ByteArray(n * 4); val s = ByteArray(n * 4); val m = ByteArray(n * 4)
    private val solid = FloatArray(n); private val shade = FloatArray(n)
    private val surf = FloatArray(n); private val ring = ByteArray(n)

    /** Ce qui vient d'être refait : 0 les couleurs, 1 les ombres, -1 tout. */
    var part = -1; private set

    /** [sun] : direction de la lumière. Les hauteurs changent à chaque image ; couleurs et ombres, une fois sur deux ([half]). */
    fun fill(b: MatterBox, sun: FloatArray, half: Int) {
        val q = b.sim; part = half
        val rock = q.rock; val sand = q.sand; val lava = q.lava; val water = q.water; val ice = q.ice; val snow = q.snow; val hot = q.hot; val vx = q.vx; val vz = q.vz
        val h = h; val l = l; val solid = solid
        for (i in 0 until n) {
            val g = rock[i] + sand[i]; val o = i * 4; val c = ice[i]; val s = snow[i]
            solid[i] = g + lava[i] + (if (c > 0f) water[i] + c else 0f) + s
            // la neige posée sur la glace compte avec elle, pas avec le sol
            h[o] = g; h[o + 1] = if (water[i] + c > 0.002f) 0f else s; h[o + 3] = c
            l[o + 1] = hot[i]; l[o + 2] = vx[i]; l[o + 3] = vz[i]
        }
        if (half != 1) colors(q)
        if (half != 0) for (i in 0 until n) {
            val o = i * 4; s[o + 2] = MatterSim.byte(q.glass[i]); s[o + 3] = MatterSim.byte(max(q.stone[i], if (sand[i] < 0.004f && rock[i] > 0.01f && q.glass[i] < 0.3f) 1f else 0f))
        }
        shore(water, if (q.anyLava) lava else null, 0.0012f, h, 2)
        if (q.anyLava) shore(lava, null, 0.0008f, l, 0) else for (i in 0 until n) l[i * 4] = -0.05f
        if (half != 0) { casters(b); shadows(sun) }
    }

    private fun colors(q: MatterSim) {
        val c = c; val d = d; val m = m; val dye = q.anyDye
        for (i in 0 until n) {
            val o = i * 4
            c[o] = MatterSim.byte(q.cr[i]); c[o + 1] = MatterSim.byte(q.cg[i]); c[o + 2] = MatterSim.byte(q.cb[i]); c[o + 3] = MatterSim.byte(q.wet[i])
            if (dye) { d[o] = pig(q.dc[i]); d[o + 1] = pig(q.dm[i]); d[o + 2] = pig(q.dy[i]) }
            d[o + 3] = MatterSim.byte(q.foam[i])
            m[o] = (q.temp[i] * 80f + 128f).toInt().coerceIn(0, 255).toByte(); m[o + 1] = MatterSim.byte(q.stir[i])
            m[o + 2] = MatterSim.byte(if (q.water[i] + q.ice[i] > 0.002f) q.snow[i] * 2.5f else 0f); m[o + 3] = MatterSim.byte(q.hot[i] * 1.6f)
        }
    }

    private fun pig(v: Float): Byte { val a = v * 130f; return MatterSim.byte(a / (1f + a)) }

    /**
     * Profondeur signée d'un liquide : autour de lui, son niveau est prolongé sous le sol sec, si bien que la rive tombe à
     * l'endroit exact où les deux se croisent, entre deux colonnes, au lieu de suivre les carreaux.
     */
    private fun shore(w: FloatArray, under: FloatArray?, eps: Float, out: FloatArray, ch: Int) {
        for (i in 0 until n) {
            val g = h[i * 4] + (under?.get(i) ?: 0f)
            if (w[i] > eps) { ring[i] = 1; surf[i] = g + w[i]; out[i * 4 + ch] = w[i] } else { ring[i] = 0; out[i * 4 + ch] = -0.05f }
        }
        for (pass in 1..2) for (k in 0 until nz) for (i0 in 0 until nx) {
            val i = k * nx + i0
            if (ring[i].toInt() != 0) continue
            // loin de tout liquide : la plupart des colonnes s'arrêtent là
            if (k in 1 until nz - 1 && i0 in 1 until nx - 1 && (ring[i - 1].toInt() or ring[i + 1].toInt() or ring[i - nx].toInt() or ring[i + nx].toInt() or ring[i - nx - 1].toInt() or ring[i - nx + 1].toInt() or ring[i + nx - 1].toInt() or ring[i + nx + 1].toInt()) == 0) continue
            var sum = 0f; var c = 0
            for (b in max(0, k - 1)..min(nz - 1, k + 1)) for (a in max(0, i0 - 1)..min(nx - 1, i0 + 1)) { val j = b * nx + a; val r = ring[j].toInt(); if (r in 1..pass) { sum += surf[j]; c++ } }
            if (c == 0) continue
            val y = sum / c; val g = h[i * 4] + (under?.get(i) ?: 0f)
            ring[i] = (pass + 1).toByte(); surf[i] = min(y, g - 0.0005f)
            out[i * 4 + ch] = max(-0.08f, surf[i] - g)
        }
    }

    /** Les objets font de l'ombre : une bosse à leur place, le temps du calcul. */
    private fun casters(b: MatterBox) {
        System.arraycopy(solid, 0, shade, 0, n)
        for (t in b.toys) dome(t.x, t.z, 0.13f, t.y, 0.40f)
        for (p in b.plants) if (p.grow > 0.3f && p.kind != MatterBox.LILY) dome(p.x, p.z, 0.075f * p.size * p.grow, p.y, 0.25f * p.size * p.grow)
        for (p in b.pebbles) if (p.fall < 1f) dome(p.x, p.z, p.r, p.y, p.r)
    }
    private fun dome(x: Float, z: Float, r: Float, y: Float, tall: Float) {
        val dx = BOX_W / nx; val dz = BOX_D / nz
        for (k in max(0, ((z - r) / dz).toInt())..min(nz - 1, ((z + r) / dz).toInt())) for (i in max(0, ((x - r) / dx).toInt())..min(nx - 1, ((x + r) / dx).toInt())) {
            val a = (i + 0.5f) * dx - x; val b = (k + 0.5f) * dz - z; val q = 1f - (a * a + b * b) / (r * r)
            if (q > 0f) { val o = k * nx + i; shade[o] = max(shade[o], y + tall * sqrt(q)) }
        }
    }

    /** Ombres portées, en un seul balayage depuis le côté de la lumière ; et creux moins éclairés que les bosses. */
    private fun shadows(sun: FloatArray) {
        val sx = sun[0]; val sz = sun[2]; val flat = sqrt(sx * sx + sz * sz); val tan = sun[1] / flat
        val alongX = abs(sx) >= abs(sz)
        val big = if (alongX) nx else nz; val small = if (alongX) nz else nx
        val sBig = if (alongX) sx else sz; val sSmall = if (alongX) sz else sx
        val up = if (sBig > 0f) 1 else -1; val side = if (sSmall > 0f) 1 else -1
        val f = abs(sSmall / sBig); val drop = BOX_W / nx * sqrt(1f + f * f) * tan
        val oBig = (if (alongX) 1 else nx) * up; val oSmall = (if (alongX) nx else 1) * side
        // [surf] sert ici de hauteur de l'ombre
        for (a0 in 0 until big) {
            val a = if (up > 0) big - 1 - a0 else a0
            for (e in 0 until small) {
                val i = if (alongX) e * nx + a else a * nx + e
                var y = 0f
                if (a0 > 0) {
                    val j = i + oBig; val e2 = e + side
                    val p = max(shade[j], surf[j]); val r = if (e2 in 0 until small) max(shade[j + oSmall], surf[j + oSmall]) else p
                    y = p * (1f - f) + r * f - drop
                }
                surf[i] = y
                val o = i * 4; var t = 1f - (y - solid[i] + 0.012f) / 0.055f
                t = if (t < 0f) 0f else if (t > 1f) 1f else t
                s[o] = MatterSim.byte(t * t * (3f - 2f * t))
            }
        }
        val rx = max(2, nx / 28); val rz = rx
        for (k in 0 until nz) for (i0 in 0 until nx) {
            val i = k * nx + i0
            val xa = i - min(rx, i0); val xb = i + min(rx, nx - 1 - i0); val za = i - min(rz, k) * nx; val zb = i + min(rz, nz - 1 - k) * nx
            val y = solid[i]
            // (l'objet lui-même assombrit ce qui le touche)
            val v = (shade[xa] + shade[xb] + shade[za] + shade[zb]) * 0.25f - y
            s[i * 4 + 1] = MatterSim.byte(1f - (v * 3.6f).coerceIn(-0.12f, 0.55f) - 0.12f)
        }
    }
}

/** Le bruit répété sous toutes les matières : grain (r), nuages doux (v), réseau de caustiques (b), hasard pur (a). */
internal fun matterNoise(size: Int): ByteArray {
    val out = ByteArray(size * size * 4); val r = java.util.Random(27)
    val raw = FloatArray(size * size) { r.nextFloat() }
    val w = size - 1
    // nuages : cinq octaves qui se raccordent aux bords
    fun octave(cells: Int): FloatArray = FloatArray(cells * cells) { r.nextFloat() }
    val oct = listOf(4, 8, 16, 32, 64).map { it to octave(it) }
    // caustiques : des points semés, on garde l'arête entre les deux plus proches
    val side = 9; val px = FloatArray(side * side) { (it % side + 0.1f + 0.8f * r.nextFloat()) / side }; val pz = FloatArray(side * side) { (it / side + 0.1f + 0.8f * r.nextFloat()) / side }
    for (y in 0 until size) for (x in 0 until size) {
        val i = y * size + x
        val g = (raw[i] * 4f + raw[y * size + (x + 1 and w)] * 2f + raw[y * size + (x - 1 and w)] * 2f + raw[(y + 1 and w) * size + x] * 2f + raw[(y - 1 and w) * size + x] * 2f) / 12f
        var f = 0f; var amp = 0.5f
        for ((c, o) in oct) {
            val u = x / size.toFloat() * c; val v = y / size.toFloat() * c; val a = u.toInt(); val b = v.toInt(); var s = u - a; var t = v - b; s = s * s * (3 - 2 * s); t = t * t * (3 - 2 * t)
            val a1 = (a + 1) % c; val b1 = (b + 1) % c
            f += amp * ((o[b * c + a] * (1 - s) + o[b * c + a1] * s) * (1 - t) + (o[b1 * c + a] * (1 - s) + o[b1 * c + a1] * s) * t); amp *= 0.5f
        }
        val u = x / size.toFloat(); val v = y / size.toFloat(); val cu = (u * side).toInt(); val cv = (v * side).toInt()
        var d1 = 9f; var d2 = 9f
        for (b in -2..2) for (a in -2..2) {
            val qx = Math.floorMod(cu + a, side); val qy = Math.floorMod(cv + b, side); val j = qy * side + qx
            var dx = abs(px[j] - u); var dy = abs(pz[j] - v); if (dx > 0.5f) dx = 1f - dx; if (dy > 0.5f) dy = 1f - dy
            val q = sqrt(dx * dx + dy * dy) * side
            if (q < d1) { d2 = d1; d1 = q } else if (q < d2) d2 = q
        }
        val ridge = 1f - ((d2 - d1) / 0.34f).coerceIn(0f, 1f)
        val o = i * 4
        out[o] = MatterSim.byte((g - 0.5f) * 1.9f + 0.5f); out[o + 1] = MatterSim.byte((f / 0.97f - 0.5f) * 1.5f + 0.5f); out[o + 2] = MatterSim.byte(ridge * ridge * (3 - 2 * ridge)); out[o + 3] = MatterSim.byte(raw[(i * 7 + 13) % raw.size])
    }
    return out
}
