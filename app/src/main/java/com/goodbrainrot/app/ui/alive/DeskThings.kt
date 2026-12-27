package com.goodbrainrot.app.ui.alive

import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.toy.ToyScene
import com.goodbrainrot.app.ui.toy.mat
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Ce qu'il y a sur la table : le bois, le bloc de papier ([w] sur [h], haut de [pad]), les crayons gras, et ce que la course y
 * ajoute (gomme, tas de crayons, pot, feuilles de couleur, étoiles de papier). Tout est mat : cire, caoutchouc, papier.
 */
internal class DeskThings(private val w: Float, h: Float, pad: Float) {
    private val desk: SMesh; private val top: SMesh; private val block: SMesh; private val wall: SMesh
    private val around: SMesh; private val crayons: List<SMesh>; private val rubber: SMesh; private val pile: SMesh; private val pot: SMesh; private val leaf: SMesh; private val star: SMesh

    init {
        val b = MB(); fun done(): SMesh { val s = b.build(); b.clear(); return s }
        b.col(1f, 1f, 1f); quad(b, floatArrayOf(-40f, 0f, -40f, -40f, 0f, 14f, 40f, 0f, 14f, 40f, 0f, -40f), 0f, 1f, 0f); desk = done()
        quad(b, floatArrayOf(-60f, -5f, -39f, 60f, -5f, -39f, 60f, 50f, -39f, -60f, 50f, -39f), 0f, 0f, 1f); wall = done()
        val x = w / 2; val z = h / 2; quad(b, floatArrayOf(-x, pad, -z, -x, pad, z, x, pad, z, x, pad, -z), 0f, 1f, 0f); top = done()
        b.col(1f, 1f, 1f, 0.85f); for (s in 0..3) { val nx = floatArrayOf(0f, 1f, 0f, -1f)[s]; val nz = floatArrayOf(1f, 0f, -1f, 0f)[s]; val cx = nx * x; val cz = nz * z; val l = if (nx == 0f) x else z; val tx = nz * l; val tz = -nx * l
            quad(b, floatArrayOf(cx - tx, 0f, cz - tz, cx + tx, 0f, cz + tz, cx + tx, pad, cz + tz, cx - tx, pad, cz - tz), nx, 0f, nz) }
        block = done()
        fun lying(cx: Float, cz: Float, turn: Float, c: Int, roll: Float) { b.push(); b.translate(cx, R, cz); b.rotate(turn, 0f, 1f, 0f); b.rotate(roll, 1f, 0f, 0f); crayon(b, c, R, 1.35f); b.pop() }
        lying(-x - 0.95f, -0.75f, 72f, 0, 0f); lying(-x - 0.62f, 0.55f, 104f, 1, 40f); lying(-x - 1.42f, 0.70f, 38f, 2, 80f); lying(x + 1.5f, -2.0f, 128f, 3, 120f); around = done()
        // ceux de la course : plus gros, et couchés en travers du chemin
        crayons = COLOURS.indices.map { b.rotate(90f, 0f, 1f, 0f); crayon(b, it, BIG, 1.5f); b.identity(); done() }
        val r = BIG; for ((k, p) in listOf(floatArrayOf(-r * 0.98f, r), floatArrayOf(r * 0.98f, r), floatArrayOf(0f, r * 2.70f)).withIndex()) { b.push(); b.translate(p[0], p[1], 0.06f * (k - 1)); b.rotate(90f + 4f * (k - 1), 0f, 1f, 0f); b.rotate(50f * k, 1f, 0f, 0f); crayon(b, (k * 2 + 1) % 4, r, 1.4f); b.pop() }; pile = done()
        b.mat(0.02f) { b.push(); b.translate(0f, 0.19f, 0f); b.col(0.93f, 0.93f, 0.90f); brick(b, 0.24f, 0.19f, 0.42f, 0.055f, 0f, 0f, 0f); b.col(0.24f, 0.42f, 0.68f); brick(b, 0.248f, 0.198f, 0.22f, 0.03f, 0f, 0f, -0.14f); b.pop() }; rubber = done()
        b.mat(0.04f) { b.col(0.86f, 0.83f, 0.76f); lathe(b, floatArrayOf(0f, 0f, 0.42f, 0f, 0.45f, 0.03f, 0.47f, 0.95f, 0.45f, 0.97f, 0.42f, 0.95f, 0.40f, 0.10f, 0f, 0.10f)) }
        for (k in 0..4) { b.push(); b.translate(0.17f * cos(k * 1.35f), 0.78f + 0.09f * (k % 3), 0.17f * sin(k * 1.35f)); b.rotate(k * 77f, 0f, 1f, 0f); b.rotate(83f - 3f * (k % 3), 0f, 0f, 1f); crayon(b, k % 4, R, 1.35f); b.pop() }; pot = done()
        b.mat(0.01f) { b.col(1f, 1f, 1f); b.push(); b.translate(0f, 0.012f, 0f); brick(b, 0.85f, 0.012f, 0.62f, 0.006f, 0f, 0f, 0f); b.pop() }; leaf = done()
        b.mat(0.03f) { fold(b) }; star = done()
    }

    /** Le bois, le dessus du bloc, sa tranche, le fond de la pièce : la scène les peint avec sa propre matière. */
    fun plane(k: Int) = when (k) { 0 -> desk; 1 -> top; 2 -> block; else -> wall }

    /** Pose sur la table ce qui se voit ; [m] sert de brouillon. [z] : la piste de la course, [side] : le sens où l'on court. */
    fun show(s: ToyScene, m: FloatArray, camX: Float, race: Boolean, dash: Dash?, side: Float, z: Float) {
        if (abs(camX) < 9f) s.put(around, IDENT, sss = 0.1f)
        if (!race || dash == null) return
        // au fond, de quoi sentir qu'on avance ; toujours pareil au même endroit
        val from = floor((camX - 9f) / STEP).toInt()
        for (k in from..from + (18f / STEP).toInt()) {
            val a = hash(k, 1); val x = (k + 0.7f * a) * STEP; val far = z - 1.5f - 3.4f * hash(k, 2); if (abs(x) < w / 2 + 2.2f) continue
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, x, 0f, far); val turn = 360f * hash(k, 4)
            when (Math.floorMod(k * 2 + (hash(k, 3) * 2f).toInt(), 6)) {
                0, 3 -> { Matrix.translateM(m, 0, 0f, R, 0f); Matrix.scaleM(m, 0, R / BIG, R / BIG, R / BIG); Matrix.rotateM(m, 0, turn, 0f, 1f, 0f); s.put(crayons[(a * 3.99f).toInt()], m, sss = 0.1f) }
                2 -> { Matrix.translateM(m, 0, 0f, 0f, -0.9f); Matrix.rotateM(m, 0, turn, 0f, 1f, 0f); s.put(pot, m, sss = 0.1f) }
                5 -> { Matrix.rotateM(m, 0, turn, 0f, 1f, 0f); s.put(rubber, m, sss = 0.1f) }
                else -> { Matrix.rotateM(m, 0, turn, 0f, 1f, 0f); val c = LEAVES[(a * 4.99f).toInt()]; s.put(leaf, m, sss = 0f).also { it.tint[0] = c[0]; it.tint[1] = c[1]; it.tint[2] = c[2] } }
            }
        }
        for (b in dash.blocks) {
            Matrix.setIdentityM(m, 0); val t = b.knocked
            // bousculé, il part en l'air vers le fond et sort du jeu
            Matrix.translateM(m, 0, side * (b.x + 1.6f * t), max(0f, 3.2f * t - 4.5f * t * t) * (if (t > 0f) 1f else 0f), z - 1.9f * t); val spin = 300f * min(t, 0.72f)
            when (b.kind) {
                Bump.CRAYON -> { Matrix.translateM(m, 0, 0f, BIG, 0f); Matrix.rotateM(m, 0, spin * 0.6f, 0f, 1f, 0f); Matrix.rotateM(m, 0, side * b.turn * 57.3f, 0f, 0f, 1f); s.put(crayons[b.tint], m, sss = 0.1f) }
                Bump.RUBBER -> { Matrix.rotateM(m, 0, spin, 0f, 1f, 0.2f); s.put(rubber, m, sss = 0.1f) }
                Bump.PILE -> { Matrix.rotateM(m, 0, spin * 0.7f, 0f, 1f, 0f); s.put(pile, m, sss = 0.1f) }
            }
        }
        for (q in dash.loot) {
            val t = max(0f, q.taken); val k = if (q.taken < 0f) 1f else max(0f, 1f + 1.6f * t - 6.5f * t * t); if (k <= 0.02f) continue
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, side * q.x, q.y + 1.5f * t + 0.03f * sin(s.clock * 2.6f + q.x), z); Matrix.rotateM(m, 0, 34f * sin(s.clock * 1.8f + q.x * 1.3f) + 700f * t, 0f, 1f, 0f); Matrix.scaleM(m, 0, k, k, k); s.put(star, m, sss = 0.2f)
        }
    }

    private companion object {
        val IDENT = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
        const val R = 0.105f; const val BIG = 0.14f; const val STEP = 2.1f
        val COLOURS = arrayOf(floatArrayOf(0.86f, 0.30f, 0.24f), floatArrayOf(0.25f, 0.50f, 0.80f), floatArrayOf(0.95f, 0.72f, 0.22f), floatArrayOf(0.36f, 0.66f, 0.38f))
        val LEAVES = arrayOf(floatArrayOf(0.95f, 0.93f, 0.88f), floatArrayOf(0.90f, 0.62f, 0.55f), floatArrayOf(0.62f, 0.78f, 0.86f), floatArrayOf(0.95f, 0.84f, 0.52f), floatArrayOf(0.72f, 0.84f, 0.62f))
        fun hash(k: Int, n: Int): Float { var v = k * 374761393 + n * 668265263; v = (v xor (v ushr 13)) * 1274126177; return ((v xor (v ushr 16)) and 0xFFFF) / 65536f }

        fun quad(b: MB, p: FloatArray, nx: Float, ny: Float, nz: Float) { val u = floatArrayOf(0f, 0f, 0f, 1f, 1f, 1f, 1f, 0f); val o = b.nv; for (k in 0..3) b.vtx(p[k * 3], p[k * 3 + 1], p[k * 3 + 2], nx, ny, nz, u[k * 2], u[k * 2 + 1]); b.tri(o, o + 1, o + 2); b.tri(o, o + 2, o + 3) }

        /** Une forme tournée autour de l'axe des x : [prof] = abscisse, rayon, clarté de sa couleur [c]. */
        fun turned(b: MB, prof: FloatArray, l: Float, r: Float, c: FloatArray, seg: Int = 20) {
            for (k in 0 until prof.size / 3 - 1) {
                val i = k * 3; if (prof[i] == prof[i + 3] && prof[i + 1] == prof[i + 4]) continue
                val dx = (prof[i + 3] - prof[i]) * l; val dr = (prof[i + 4] - prof[i + 1]) * r; val n = max(1e-5f, sqrt(dx * dx + dr * dr)); val nx = -dr / n; val nr = dx / n; val base = b.nv
                for (e in 0..1) { val o = i + e * 3; val q = prof[o + 2]; b.col(min(1f, c[0] * q), min(1f, c[1] * q), min(1f, c[2] * q)); for (j in 0..seg) { val a = j * 6.2831853f / seg; b.vtx((prof[o] - 0.5f) * l, cos(a) * prof[o + 1] * r, sin(a) * prof[o + 1] * r, nx, cos(a) * nr, sin(a) * nr, 0f, 0f) } }
                for (j in 0 until seg) { val a = base + j; val d = a + seg + 1; b.tri(a, d, a + 1); b.tri(a + 1, d, d + 1) }
            }
        }
        /** Un crayon gras : bout taillé, papier mat autour. */
        fun crayon(b: MB, colour: Int, r: Float, l: Float) = b.mat(0.03f) {
            turned(b, floatArrayOf(0f, 0f, 1f, 0f, 0.96f, 1f, 0.02f, 1f, 1f, 0.10f, 1f, 1f, 0.10f, 1.05f, 0.72f, 0.16f, 1.05f, 0.72f, 0.16f, 1.05f, 1.12f, 0.72f, 1.05f, 1.12f, 0.72f, 1.05f, 0.72f, 0.78f, 1.05f, 0.72f, 0.78f, 1f, 1f, 0.84f, 1f, 1f, 0.985f, 0.36f, 1f, 1f, 0.24f, 1f, 1.004f, 0f, 1f), l, r, COLOURS[colour])
        }
        /** Un pot : [p] = rayon, hauteur, de l'axe au fond jusqu'à l'intérieur ; la couleur courante. */
        fun lathe(b: MB, p: FloatArray, seg: Int = 28) {
            for (k in 0 until p.size / 2 - 1) {
                val r0 = p[k * 2]; val y0 = p[k * 2 + 1]; val r1 = p[k * 2 + 2]; val y1 = p[k * 2 + 3]; val dr = r1 - r0; val dy = y1 - y0; val n = max(1e-5f, sqrt(dr * dr + dy * dy)); val base = b.nv
                for (e in 0..1) { val r = if (e == 0) r0 else r1; val y = if (e == 0) y0 else y1; for (j in 0..seg) { val a = j * 6.2831853f / seg; b.vtx(cos(a) * r, y, sin(a) * r, cos(a) * dy / n, -dr / n, sin(a) * dy / n, 0f, 0f) } }
                for (j in 0 until seg) { val a = base + j; val d = a + seg + 1; b.tri(a, d, a + 1); b.tri(a + 1, d, d + 1) }
            }
        }
        /** Un pavé aux arêtes arrondies (demi-côtés, rayon), son milieu en ([cx], [cy], [cz]). */
        fun brick(b: MB, hx: Float, hy: Float, hz: Float, r: Float, cx: Float, cy: Float, cz: Float) {
            val h = floatArrayOf(hx, hy, hz); val cut = floatArrayOf(0f, 0.35f, 0.7f, 1f)
            fun along(s: Float) = FloatArray(8) { if (it < 4) -s + r * cut[it] else s - r * cut[7 - it] }
            val p = FloatArray(3); val n = FloatArray(3)
            for (ax in 0..2) for (sg in intArrayOf(-1, 1)) {
                val u = (ax + 1) % 3; val v = (ax + 2) % 3; val us = along(h[u]); val vs = along(h[v]); val base = b.nv
                for (i in 0..7) for (j in 0..7) {
                    p[ax] = sg * h[ax]; p[u] = us[i]; p[v] = vs[j]; var d = 0f
                    for (k in 0..2) { val inner = p[k].coerceIn(-(h[k] - r), h[k] - r); n[k] = p[k] - inner; d += n[k] * n[k]; p[k] = inner }
                    d = max(1e-6f, sqrt(d)); for (k in 0..2) { n[k] /= d; p[k] += n[k] * r }
                    b.vtx(p[0] + cx, p[1] + cy, p[2] + cz, n[0], n[1], n[2], 0f, 0f)
                }
                for (i in 0..6) for (j in 0..6) { val a = base + i * 8 + j; if (sg > 0) { b.tri(a, a + 8, a + 9); b.tri(a, a + 9, a + 1) } else { b.tri(a, a + 9, a + 8); b.tri(a, a + 1, a + 9) } }
            }
        }
        /** Une étoile de papier plié : cinq branches, une arête au milieu de chacune. */
        fun fold(b: MB) {
            val q = FloatArray(20) { val k = it / 2; val r = if (k % 2 == 0) 0.215f else 0.098f; val a = 1.5707963f + k * 0.62831853f; if (it % 2 == 0) r * cos(a) else r * sin(a) }
            for (f in intArrayOf(1, -1)) for (k in 0..9) {
                val j = (k + 1) % 10; val ax = q[k * 2]; val ay = q[k * 2 + 1]; val bx = q[j * 2]; val by = q[j * 2 + 1]; val z = 0.062f * f
                // (le pli : une facette sur deux est un peu plus claire)
                val c = if (k % 2 == 0) 1f else 0.90f; b.col(0.97f * c, 0.76f * c, 0.26f * c)
                var nx = z * (ay - by); var ny = z * (bx - ax); var nz = ax * by - ay * bx; val n = sqrt(nx * nx + ny * ny + nz * nz) * (if (nz * f < 0f) -1f else 1f); nx /= n; ny /= n; nz /= n
                val o = b.vtx(0f, 0f, z, nx, ny, nz, 0f, 0f); b.vtx(ax, ay, 0f, nx, ny, nz, 0f, 0f); b.vtx(bx, by, 0f, nx, ny, nz, 0f, 0f); if (f > 0) b.tri(o, o + 1, o + 2) else b.tri(o, o + 2, o + 1)
            }
        }
    }
}
