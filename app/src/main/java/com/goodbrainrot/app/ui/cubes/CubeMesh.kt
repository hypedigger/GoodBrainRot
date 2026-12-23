package com.goodbrainrot.app.ui.cubes

import com.goodbrainrot.app.ui.ball.BallMesh
import com.goodbrainrot.app.ui.ball.Clay
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Cubidou » — du monde aux triangles (calcul pur).
//
// Les cubes : une « face » visible = 12 octets, posée par la carte graphique (instances). Ses quatre bords disent s'ils
// s'arrondissent (rien à côté), se touchent (un sillon) ou butent contre un mur : les cubes voisins fondent ensemble, et
// une face entourée de voisines ne coûte que deux triangles. Les toits et l'eau ont leur maillage à eux.
// ===========================================================================

/** Faces visibles, rangées : arrondies d'abord ([round]), puis plates ; les vitres à part. */
internal class CubeFaces {
    companion object {
        const val STRIDE = 12
        const val CONVEX = 0; const val FLUSH = 1; const val WALL = 2
        /** Axes de chaque face : à droite (u) et en haut (v), vus de dehors. */
        val U = arrayOf(intArrayOf(0, 0, -1), intArrayOf(0, 0, 1), intArrayOf(1, 0, 0), intArrayOf(1, 0, 0), intArrayOf(1, 0, 0), intArrayOf(-1, 0, 0))
        val V = arrayOf(intArrayOf(0, 1, 0), intArrayOf(0, 1, 0), intArrayOf(0, 0, -1), intArrayOf(0, 0, 1), intArrayOf(0, 1, 0), intArrayOf(0, 1, 0))
        private fun groove(k: Cube): Int = when (k) { Cube.GRASS -> 60; Cube.SAND, Cube.SNOW -> 50; Cube.EARTH -> 90; Cube.BRICK -> 130; Cube.ROCK, Cube.STONE, Cube.WOOD, Cube.ROOF -> 190; else -> 255 }

        fun skin(k: Cube, f: Int, covered: Boolean): Int = when (k) {
            Cube.GRASS -> if (f == 2) CubeTextures.GRASS else if (f == 3 || covered) CubeTextures.EARTH else CubeTextures.GRASS_SIDE
            Cube.SNOW -> if (f == 2) CubeTextures.SNOW else if (f == 3 || covered) CubeTextures.EARTH else CubeTextures.SNOW_SIDE
            Cube.EARTH -> CubeTextures.EARTH; Cube.ROCK -> CubeTextures.ROCK; Cube.SAND -> CubeTextures.SAND; Cube.STONE -> CubeTextures.STONE; Cube.WOOD -> CubeTextures.WOOD
            Cube.BRICK -> CubeTextures.BRICK; Cube.ROOF -> if (f == 3) CubeTextures.WOOD else CubeTextures.TILES
            else -> CubeTextures.PLAIN
        }
    }
    private var a = ByteArray(STRIDE * 2048); private var b = ByteArray(STRIDE * 2048); private var g = ByteArray(STRIDE * 128)
    var round = 0; private set; var flat = 0; private set; var glass = 0; private set
    private var buf: ByteBuffer = ByteBuffer.allocateDirect(STRIDE * 5000).order(ByteOrder.nativeOrder())

    private fun put(o: ByteArray, n: Int, x: Int, y: Int, z: Int, f: Int, k: Cube, layer: Int, flags: Int) {
        val i = n * STRIDE; val t = k.tint
        o[i] = x.toByte(); o[i + 1] = y.toByte(); o[i + 2] = z.toByte(); o[i + 3] = f.toByte(); o[i + 4] = layer.toByte(); o[i + 5] = flags.toByte(); o[i + 6] = groove(k).toByte(); o[i + 7] = (CubeWorld.hash(x, y, z) * 255f).toInt().toByte()
        o[i + 8] = (t shr 16).toByte(); o[i + 9] = (t shr 8).toByte(); o[i + 10] = t.toByte(); o[i + 11] = 0
    }

    /** Tout le monde, sauf les cases de [skip] (elles sont en train de sauter à leur place). */
    fun build(w: CubeWorld, skip: Set<Int>) {
        round = 0; flat = 0; glass = 0
        fun hides(x: Int, y: Int, z: Int) = w.hides(x, y, z) && (skip.isEmpty() || !CubeWorld.inside(x, y, z) || CubeWorld.ix(x, y, z) !in skip)
        for (y in 0 until CubeWorld.H) for (z in 0 until CubeWorld.N) for (x in 0 until CubeWorld.N) {
            val i = CubeWorld.ix(x, y, z); val k = Cube.of(w.c[i].toInt()); if (!k.solid || i in skip) continue
            val vit = k == Cube.GLASS; val whole = k.full || w.roofFull(x, y, z)
            for (f in 0..5) {
                if (!whole && f != 3) continue                            // (un toit nu : seulement son plafond)
                val nx = CubeWorld.DX[f]; val ny = CubeWorld.DY[f]; val nz = CubeWorld.DZ[f]
                if (hides(x + nx, y + ny, z + nz) || (vit && w.at(x + nx, y + ny, z + nz) == Cube.GLASS)) continue
                if (y + ny < 0 && f == 3 && !k.solid) continue
                var flags = 0; var soft = false; val u = U[f]; val v = V[f]
                for (e in 0..3) {
                    val s = if (e % 2 == 0) 1 else -1; val d = if (e < 2) u else v; val sx = x + d[0] * s; val sy = y + d[1] * s; val sz = z + d[2] * s
                    val t = if (vit) { if (w.at(sx, sy, sz) == Cube.GLASS) FLUSH else CONVEX } else if (hides(sx + nx, sy + ny, sz + nz)) WALL else if (hides(sx, sy, sz)) FLUSH else CONVEX
                    if (t == CONVEX) soft = true; flags = flags or (t shl (2 * e))
                }
                val layer = skin(k, f, w.hides(x, y + 1, z))
                if (vit) { if ((glass + 1) * STRIDE > g.size) g = g.copyOf(g.size * 2); put(g, glass++, x, y, z, f, k, layer, flags) }
                else if (soft) { if ((round + 1) * STRIDE > a.size) a = a.copyOf(a.size * 2); put(a, round++, x, y, z, f, k, layer, flags) }
                else { if ((flat + 1) * STRIDE > b.size) b = b.copyOf(b.size * 2); put(b, flat++, x, y, z, f, k, layer, flags) }
            }
        }
    }
    fun clear() { round = 0; flat = 0; glass = 0 }
    /** Ajoute un cube tout seul, ses six faces arrondies ; [glow] : 0..1. */
    fun single(x: Int, y: Int, z: Int, k: Cube, glow: Float = 0f) { if ((round + 6) * STRIDE > a.size) a = a.copyOf(a.size * 2); for (f in 0..5) { put(a, round, x, y, z, f, k, skin(k, f, false), 0); a[round * STRIDE + 11] = (glow * 255f).toInt().toByte(); round++ } }

    /** Tout à la suite : arrondies, plates, vitres. */
    fun bytes(): ByteBuffer {
        val n = (round + flat + glass) * STRIDE; if (buf.capacity() < n) buf = ByteBuffer.allocateDirect(n * 3 / 2).order(ByteOrder.nativeOrder())
        buf.clear(); buf.put(a, 0, round * STRIDE); buf.put(b, 0, flat * STRIDE); buf.put(g, 0, glass * STRIDE); buf.flip()
        return buf
    }
}

/** Le dessin d'une face : points de la grille (côté et enroulement de chaque axe), plus un fond qui bouche les petits trous des angles. */
internal class FaceGrid(rolls: FloatArray) {
    val data: FloatBuffer; val index: ShortBuffer; val count: Int
    init {
        // [rolls] : de -1 (bord gauche, enroulé) à 1 ; 0,001 garde le signe des points intérieurs
        val n = rolls.size; val f = ArrayList<Float>(); val ix = ArrayList<Short>()
        for (j in 0 until n) for (i in 0 until n) { f.add(rolls[i]); f.add(rolls[j]); f.add(0f) }
        for (j in 0 until n - 1) for (i in 0 until n - 1) { val a = j * n + i; for (k in intArrayOf(a, a + 1, a + n + 1, a, a + n + 1, a + n)) ix.add(k.toShort()) }
        val b = n * n; for (j in 0..1) for (i in 0..1) { f.add(if (i == 0) -1f else 1f); f.add(if (j == 0) -1f else 1f); f.add(1f) }
        for (k in intArrayOf(b, b + 1, b + 3, b, b + 3, b + 2)) ix.add(k.toShort())
        count = ix.size
        data = ByteBuffer.allocateDirect(f.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().also { o -> for (v in f) o.put(v); o.position(0) }
        index = ByteBuffer.allocateDirect(count * 2).order(ByteOrder.nativeOrder()).asShortBuffer().also { o -> for (v in ix) o.put(v); o.position(0) }
    }
    companion object {
        private const val E = 0.001f
        fun fine() = FaceGrid(floatArrayOf(-1f, -0.66f, -0.33f, -E, E, 0.33f, 0.66f, 1f)); fun light() = FaceGrid(floatArrayOf(-1f, -0.5f, -E, E, 0.5f, 1f)); fun flat() = FaceGrid(floatArrayOf(-1f, 1f))
    }
}

// ------------------------------------------------------------------ les toits
internal object CubeRoof {
    private fun tile(x: Int, z: Int, y: Int): Int = when ((CubeWorld.hash(x, y, z) * 5f).toInt()) { 0 -> 0xF0593F; 1 -> 0xE24B38; 2 -> 0xFA7350; 3 -> 0xEB5540; else -> 0xF4654A }
    /** Tous les toits nus du monde, en un maillage (null s'il n'y en a pas) ; [skip] : cases en train de sauter en place. */
    fun build(w: CubeWorld, skip: Set<Int>): BallMesh? {
        val cells = ArrayList<Int>(); for (i in 0 until CubeWorld.CELLS) if (w.c[i].toInt() == Cube.ROOF.code && i !in skip && !w.roofFull(CubeWorld.x(i), CubeWorld.y(i), CubeWorld.z(i))) cells.add(i)
        if (cells.isEmpty()) return null
        val n = if (cells.size < 60) 18 else if (cells.size < 220) 9 else if (cells.size < 700) 5 else 3
        val c = Clay(1f); for (i in cells) { if (c.nv > 62000) break; one(c, w, CubeWorld.x(i), CubeWorld.y(i), CubeWorld.z(i), n) }
        return c.bake()
    }

    fun one(c: Clay, w: CubeWorld, x: Int, y: Int, z: Int, n: Int) {
        val lx = !w.roofOn(x - 1, y, z); val hx = !w.roofOn(x + 1, y, z); val lz = !w.roofOn(x, y, z - 1); val hz = !w.roofOn(x, y, z + 1); val spire = lx && hx && lz && hz
        fun raw(a: Float, b: Float) = w.roofHeight(x, y, z, a.coerceIn(0f, 1f), b.coerceIn(0f, 1f)) + min(0f, min(a, min(b, min(1f - a, 1f - b))))
        // tuiles rondes en rangs, chaque rang posé sur le précédent
        fun rowAt(h: Float) = floor(h * 2.5f + 0.6f)
        fun high(a: Float, b: Float): Float {
            val h = raw(a, b); if (h > 0.985f && !spire) return h
            val ex = min(if (lx) a else 9f, if (hx) 1f - a else 9f); val ez = min(if (lz) b else 9f, if (hz) 1f - b else 9f); val along = if (ex < ez) z + b else x + a
            val lobe = cos(along * 2f * 6.2832f); val t0 = h * 2.5f + 0.6f + 0.13f * lobe; val t = t0 - floor(t0); val r0 = min(1f, t / 0.34f); val rise = r0 * r0 * (3f - 2f * r0)
            return h + 0.085f * rise * (1f - 0.75f * t) + 0.022f * lobe
        }
        val base = c.nv; val ox = CubeWorld.OX + x; val oy = CubeWorld.OY + y; val oz = CubeWorld.OX + z; val o = 0.11f
        fun edge(i: Int, low: Boolean, up: Boolean) = if (i == 0 && low) -o else if (i == n && up) 1f + o else i.toFloat() / n
        for (j in 0..n) for (i in 0..n) {
            val a = edge(i, lx, hx); val b = edge(j, lz, hz); val h = high(a, b); val e = 0.035f
            val dx = (high(a + e, b) - high(a - e, b)) / (2f * e); val dz = (high(a, b + e) - high(a, b - e)) / (2f * e)
            val r = raw(a, b); val ex = min(if (lx) a else 9f, if (hx) 1f - a else 9f); val ez = min(if (lz) b else 9f, if (hz) 1f - b else 9f); val row = rowAt(r).toInt(); val col = floor((if (ex < ez) z + b else x + a) * 2f + 0.5f).toInt()
            val t = (r * 2.5f + 0.6f) - rowAt(r); c.c(tile(col, row, if (ex < ez) 3 else 5), 0.80f + 0.20f * min(1f, t / 0.35f)); c.mat(0.62f, 0.50f); c.ao = 1f
            c.vtx(ox + a, oy + h, oz + b, -dx.coerceIn(-2.2f, 2.2f), 1f, -dz.coerceIn(-2.2f, 2.2f))
        }
        for (j in 0 until n) for (i in 0 until n) { val p = base + j * (n + 1) + i; c.tri(p, p + 1, p + n + 2); c.tri(p, p + n + 2, p + n + 1) }
        // l'épaisseur du bord
        for (s in 0..3) {
            if (!(if (s == 0) lx else if (s == 1) hx else if (s == 2) lz else hz)) continue
            val nx = if (s == 0) -1f else if (s == 1) 1f else 0f; val nz = if (s == 2) -1f else if (s == 3) 1f else 0f; val b0 = c.nv; c.c(0xC93F30).mat(0.7f, 0.5f)
            for (i in 0..n) {
                val a = if (s == 0) -o else if (s == 1) 1f + o else edge(i, lx, hx); val b = if (s == 2) -o else if (s == 3) 1f + o else edge(i, lz, hz); val h = high(a, b)
                c.vtx(ox + a, oy + h, oz + b, nx, 0.3f, nz); c.vtx(ox + a, oy + h - 0.10f, oz + b, nx, -0.4f, nz); c.vtx(ox + a - nx * 0.16f, oy + h - 0.10f, oz + b - nz * 0.16f, 0f, -1f, 0f)
            }
            for (i in 0 until n) for (k in 0..1) { val p = b0 + i * 3 + k; c.tri(p, p + 3, p + 4); c.tri(p, p + 4, p + 1) }
        }
        if (spire) { c.c(0xFFCF3F).mat(1f, 1f); c.ball(ox + 0.5f, oy + 1.50f, oz + 0.5f, 0.12f, lat = 8, lon = 12) }
    }
}

// ------------------------------------------------------------------ l'eau
/** Sommet : position, normale, chute (0 nappe, 1 cascade), moment d'arrivée (en pas d'eau), écume. */
internal class CubeWaterMesh {
    companion object { const val F = 9; const val DEEP = 9 }
    private var v = FloatArray(F * 2048); var nv = 0; private set
    private var ix = ShortArray(8192); var ni = 0; private set
    var data: FloatBuffer = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder()).asFloatBuffer(); private set
    var index: ShortBuffer = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder()).asShortBuffer(); private set

    private fun vtx(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, fall: Float, step: Float, foam: Float): Int {
        if ((nv + 1) * F > v.size) v = v.copyOf(v.size * 2); val l = 1f / sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f); val o = nv * F
        v[o] = x; v[o + 1] = y; v[o + 2] = z; v[o + 3] = nx * l; v[o + 4] = ny * l; v[o + 5] = nz * l; v[o + 6] = fall; v[o + 7] = step; v[o + 8] = foam; return nv++
    }
    private fun tri(a: Int, b: Int, c: Int) { if (ni + 3 > ix.size) ix = ix.copyOf(ix.size * 2); ix[ni++] = a.toShort(); ix[ni++] = b.toShort(); ix[ni++] = c.toShort() }

    fun build(w: CubeWorld, q: CubeWorld.Water, born: FloatArray) {
        nv = 0; ni = 0; val n = CubeWorld.N
        fun wet(x: Int, y: Int, z: Int) = q.wet(x, y, z)
        /** Hauteur et écume au coin (cx, cz) d'une nappe de la couche y. */
        val hf = FloatArray(2)
        fun corner(cx: Int, y: Int, cz: Int) {
            var s = 0f; var k = 0; var foam = 0f; var tall = false; var pour = false; var edge = false
            for (a in -1..0) for (b in -1..0) { val x = cx + a; val z = cz + b
                if (wet(x, y, z)) { if (!q.fall[CubeWorld.ix(x, y, z)] && !wet(x, y + 1, z) && wet(x, y - 1, z)) pour = true; val i = CubeWorld.ix(x, y, z); if (wet(x, y + 1, z)) { tall = true; foam = 1f; s += 0.86f; k++ } else if (q.fall[i]) { s += 0.62f; k++ } else { val out = !w.at(x, y - 1, z).solid && !wet(x, y - 1, z); s += if (out) 0.7f else q.depth[i]; k++ } }
                else if (!w.at(x, y, z).solid) { s += 0.03f; k++; edge = true } }
            hf[0] = if (k == 0) 0.8f else s / k; hf[1] = foam; if (tall) hf[0] = max(hf[0], 0.55f)
            if (pour && edge) hf[0] = 0f                        // (elle passe le bord : la nappe rejoint le haut de la cascade)
        }
        val ch = FloatArray(4); val cf = FloatArray(4)
        for (i in 0 until CubeWorld.CELLS) {
            if (q.depth[i] <= 0f || nv > 60000) continue
            val x = CubeWorld.x(i); val y = CubeWorld.y(i); val z = CubeWorld.z(i); val ox = (CubeWorld.OX + x).toFloat(); val oy = (CubeWorld.OY + y).toFloat(); val oz = (CubeWorld.OX + z).toFloat(); val st = born[i]; val above = wet(x, y + 1, z)
            // (au pied d'une cascade, la nappe continue sous elle)
            if (!above || w.at(x, y - 1, z).solid) {
                for (k in 0..3) { corner(x + (k and 1), y, z + (k shr 1)); ch[k] = hf[0]; cf[k] = hf[1] }
                val g = 4; val base = nv
                fun hgt(a: Float, b: Float): Float { val sa = a * a * (3f - 2f * a); val sb = b * b * (3f - 2f * b); return (ch[0] * (1f - sa) + ch[1] * sa) * (1f - sb) + (ch[2] * (1f - sa) + ch[3] * sa) * sb }
                for (b in 0..g) for (a in 0..g) { val u = a.toFloat() / g; val t = b.toFloat() / g; val e = 0.05f; val dx = (hgt(min(1f, u + e), t) - hgt(max(0f, u - e), t)) / (2f * e); val dz = (hgt(u, min(1f, t + e)) - hgt(u, max(0f, t - e))) / (2f * e)
                    vtx(ox + u, oy + hgt(u, t), oz + t, -dx, 1f, -dz, 0f, st, (cf[0] * (1f - u) + cf[1] * u) * (1f - t) + (cf[2] * (1f - u) + cf[3] * u) * t) }
                for (b in 0 until g) for (a in 0 until g) { val p = base + b * (g + 1) + a; tri(p, p + g + 1, p + g + 2); tri(p, p + g + 2, p + 1) }
            }
            // une colonne qui tombe
            if (q.fall[i] || above) {
                val foot = w.at(x, y - 1, z).solid
                for (f in intArrayOf(0, 1, 4, 5)) { val a = x + CubeWorld.DX[f]; val b = z + CubeWorld.DZ[f]; if (w.at(a, y, b).solid || (wet(a, y, b) && (q.fall[CubeWorld.ix(a, y, b)] || !q.fall[i]))) continue
                    val top = if (above) 1f else { val u = CubeFaces.U[f]; fun hc(s: Int): Float { val px = 0.5f + 0.5f * CubeWorld.DX[f] + 0.5f * s * u[0]; val pz = 0.5f + 0.5f * CubeWorld.DZ[f] + 0.5f * s * u[2]; return ch[(if (px > 0.5f) 1 else 0) + (if (pz > 0.5f) 2 else 0)] }; min(hc(-1), hc(1)) }
                    val lo = if (wet(a, y, b)) q.depth[CubeWorld.ix(a, y, b)] * 0.8f else 0f
                    if (top > lo) side(ox, oy, oz, f, lo, top, joined(q, x, y, z, f, -1), joined(q, x, y, z, f, 1), st, if (foot) 1f else 0f) }
            }
        }
        // au bord du monde : la cascade se perd dans la brume
        for (col in q.void) { val x = col % n; val z = col / n; val st = born[CubeWorld.ix(x, 0, z)]
            for (d in 1..DEEP) for (f in intArrayOf(0, 1, 4, 5)) { if (nv > 64000) continue; val a = x + CubeWorld.DX[f]; val b = z + CubeWorld.DZ[f]; if (a in 0 until n && b in 0 until n && (b * n + a) in q.void) continue
                val u = CubeFaces.U[f]; fun on(s: Int): Boolean { val p = x + u[0] * s; val r = z + u[2] * s; return p in 0 until n && r in 0 until n && (r * n + p) in q.void }
                side((CubeWorld.OX + x).toFloat(), (CubeWorld.OY - d).toFloat(), (CubeWorld.OX + z).toFloat(), f, 0f, 1f, on(-1), on(1), st + d, 0f) } }
        if (data.capacity() < nv * F) data = ByteBuffer.allocateDirect(nv * F * 6).order(ByteOrder.nativeOrder()).asFloatBuffer(); if (index.capacity() < ni) index = ByteBuffer.allocateDirect(ni * 3).order(ByteOrder.nativeOrder()).asShortBuffer()
        data.clear(); data.put(v, 0, nv * F).flip(); index.clear(); index.put(ix, 0, ni).flip()
    }
    private fun joined(q: CubeWorld.Water, x: Int, y: Int, z: Int, f: Int, s: Int): Boolean { val u = CubeFaces.U[f]; val a = x + u[0] * s; val b = z + u[2] * s; return q.wet(a, y, b) && q.fall[CubeWorld.ix(a, y, b)] }
    /** Un pan de cascade, bombé aux bords libres. */
    private fun side(ox: Float, oy: Float, oz: Float, f: Int, lo: Float, hi: Float, left: Boolean, right: Boolean, st: Float, foam: Float) {
        val u = CubeFaces.U[f]; val nx = CubeWorld.DX[f].toFloat(); val nz = CubeWorld.DZ[f].toFloat(); val base = nv; val cols = 5; val rows = 2
        for (j in 0..rows) for (i in 0..cols) {
            val t = i.toFloat() / cols; val s0 = if (left) -0.5f else -0.42f; val s1 = if (right) 0.5f else 0.42f; val s = s0 + (s1 - s0) * t; val bl = if (left) 0f else max(0f, 1f - t * 2.6f); val br = if (right) 0f else max(0f, 1f - (1f - t) * 2.6f); val bend = bl * bl + br * br
            val out = 0.475f - 0.20f * bend; val turn = (br - bl) * 0.95f; val h = lo + (hi - lo) * j / rows
            vtx(ox + 0.5f + nx * out + u[0] * s, oy + h, oz + 0.5f + nz * out + u[2] * s, nx + u[0] * turn, 0.12f, nz + u[2] * turn, 1f, st, if (foam > 0f && j == 0) 1f else 0f)
        }
        for (j in 0 until rows) for (i in 0 until cols) { val p = base + j * (cols + 1) + i; tri(p, p + 1, p + cols + 2); tri(p, p + cols + 2, p + cols + 1) }
    }
}

// ------------------------------------------------------------------ la lumière qui remplit l'espace
/**
 * Une image à trois dimensions du monde, une case par point : ce qui est plein (R), son voisinage flou (G), la lueur des
 * lampes (B), le ciel visible (A). La carte graphique l'adoucit entre les cases : ombres de contact partout, pour rien.
 */
internal class CubeAir {
    companion object { const val P = 2; const val W = CubeWorld.N + 2 * P; const val HH = CubeWorld.H + 2 * P; const val REACH = 7 }
    val bytes: ByteBuffer = ByteBuffer.allocateDirect(W * W * HH * 4).order(ByteOrder.nativeOrder())
    private val occ = FloatArray(W * W * HH); private val soft = FloatArray(W * W * HH); private val lamp = FloatArray(W * W * HH); private val sky = FloatArray(W * W * HH); private val tmp = FloatArray(W * W * HH); private val raw = ByteArray(W * W * HH * 4)
    private fun ix(x: Int, y: Int, z: Int) = ((z + P) * HH + y + P) * W + x + P
    /** Couches rangées x, puis y, puis z (comme la texture). */
    fun build(w: CubeWorld) {
        occ.fill(0f); lamp.fill(0f); sky.fill(1f); val q = ArrayDeque<Int>(); val n = CubeWorld.N; val h = CubeWorld.H
        for (z in 0 until n) for (x in 0 until n) { var open = 1f
            for (y in h - 1 downTo 0) { val k = w.at(x, y, z); val i = ix(x, y, z)
                sky[i] = open
                if (k == Cube.GLASS) { occ[i] = 0.15f; open *= 0.9f } else if (k == Cube.ROOF && !w.roofFull(x, y, z)) { occ[i] = 0.4f; open = 0f } else if (k.solid) { occ[i] = 1f; open = 0f; sky[i] = 0f }
                else if (k == Cube.TREE || k == Cube.FIR) { occ[i] = 0.25f; open *= 0.7f }
                if (k == Cube.LAMP) { lamp[i] = 1f; q.addLast(CubeWorld.ix(x, y, z)) } } }
        while (q.isNotEmpty()) { val i = q.removeFirst(); val x = CubeWorld.x(i); val y = CubeWorld.y(i); val z = CubeWorld.z(i); val l = lamp[ix(x, y, z)] - 1f / REACH; if (l <= 0f) continue
            for (f in 0..5) { val a = x + CubeWorld.DX[f]; val b = y + CubeWorld.DY[f]; val c = z + CubeWorld.DZ[f]; if (!CubeWorld.inside(a, b, c) || w.hides(a, b, c)) continue; val j = ix(a, b, c); if (lamp[j] < l - 0.001f) { lamp[j] = l; q.addLast(CubeWorld.ix(a, b, c)) } } }
        // (dans un cube plein, la lueur est celle de ses voisins : pas de bord noir à ras des murs)
        for (z in 0 until n) for (y in 0 until h) for (x in 0 until n) { val i = ix(x, y, z); if (occ[i] < 1f) continue; var m = 0f; for (f in 0..5) m = max(m, lamp[ix(x + CubeWorld.DX[f], y + CubeWorld.DY[f], z + CubeWorld.DZ[f])]); tmp[i] = m }
        for (z in 0 until n) for (y in 0 until h) for (x in 0 until n) { val i = ix(x, y, z); if (occ[i] >= 1f) lamp[i] = tmp[i] * 0.8f }
        System.arraycopy(occ, 0, soft, 0, occ.size); blur(soft); blur(sky)
        for (i in occ.indices) { raw[i * 4] = (occ[i] * 255f).toInt().toByte(); raw[i * 4 + 1] = (soft[i] * 255f).toInt().toByte(); raw[i * 4 + 2] = (lamp[i] * 255f).toInt().toByte(); raw[i * 4 + 3] = (sky[i] * 255f).toInt().toByte() }
        bytes.clear(); bytes.put(raw).flip()
    }
    /** Flou 3 x 3 x 3 ; les bords restent tels quels. */
    private fun blur(a: FloatArray) { for (s in intArrayOf(1, W, W * HH)) { System.arraycopy(a, 0, tmp, 0, a.size); for (i in s until a.size - s) a[i] = 0.25f * tmp[i - s] + 0.5f * tmp[i] + 0.25f * tmp[i + s] } }
}
