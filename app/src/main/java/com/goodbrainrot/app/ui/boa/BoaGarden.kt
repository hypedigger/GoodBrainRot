package com.goodbrainrot.app.ui.boa

import com.goodbrainrot.app.ui.broom.cs
import com.goodbrainrot.app.ui.broom.lerp
import com.goodbrainrot.app.ui.broom.rnd
import com.goodbrainrot.app.ui.broom.sn
import com.goodbrainrot.app.ui.broom.step01
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// « Boa glouton » — le plan du jardin de sable : des îlots de mousse, des rochers, un petit pont, un mur tout autour. Du calcul pur :
// la partie s'y cogne, le sable s'y ratisse, le décor s'y plante. Unité : la largeur du boa. x vers la droite, z vers l'enfant.
// ===========================================================================

/** Une chose dure et ronde. [tall] : hauteur, pour l'ombre et les étoiles d'un choc. */
internal class Lump(val x: Float, val z: Float, val r: Float, val kind: Int, val size: Float = r, val turn: Float = 0f, val tall: Float = 1f) {
    companion object { const val ROCK = 0; const val TRUNK = 1; const val LANTERN = 2; const val CANES = 3 }
}

/** [gate] : milieu du portail, dans le mur du fond. */
internal class Garden(val x0: Float, val z0: Float, val x1: Float, val z1: Float, private val moss: FloatArray, val lumps: List<Lump>, val bridge: FloatArray, val gate: Float) {
    /** Bords de ce qui est dessiné autour du terrain de jeu. */
    val ex0 = x0 - RIM; val ez0 = z0 - RIM; val ex1 = x1 + RIM; val ez1 = z1 + RIM

    /** Distance au bord de la mousse la plus proche (négative dedans) : des ronds fondus les uns dans les autres, au bord irrégulier. */
    fun mossAt(x: Float, z: Float): Float {
        var d = 99f; for (i in moss.indices step 3) d = blend(d, hypot(x - moss[i], z - moss[i + 1]) - moss[i + 2], 0.9f)
        return d
    }
    /** Distance à ce que le râteau contourne : mousse, rochers seuls, lanterne, pieds du pont, murs. */
    fun rakeAt(x: Float, z: Float): Float {
        var d = mossAt(x, z); for (l in lumps) if (l.kind != Lump.TRUNK) d = blend(d, hypot(x - l.x, z - l.z) - l.r * 0.95f, 0.5f)
        return d
    }
    /** Hauteur du sol : le sable est plat, la mousse bombe. */
    fun ground(x: Float, z: Float): Float { val d = mossAt(x, z); return if (d >= 0f) 0f else mound(d) }

    /** Distance au mur, positive dedans ; les coins sont ronds : on y glisse, on n'y reste pas coincé. [n] reçoit la direction qui s'en éloigne. */
    fun wallAt(x: Float, z: Float, n: FloatArray): Float {
        val hx = (x1 - x0) / 2f - ROUND; val hz = (z1 - z0) / 2f - ROUND; val px = x - (x0 + x1) / 2f; val pz = z - (z0 + z1) / 2f; val qx = abs(px) - hx; val qz = abs(pz) - hz; val sx = if (px < 0f) 1f else -1f; val sz = if (pz < 0f) 1f else -1f
        if (qx > 0f && qz > 0f) { val l = max(1e-5f, hypot(qx, qz)); n[0] = sx * qx / l; n[1] = sz * qz / l; return ROUND - l }
        if (qx > qz) { n[0] = sx; n[1] = 0f; return ROUND - qx }; n[0] = 0f; n[1] = sz; return ROUND - qz
    }
    /**
     * Distance à tout ce qui est dur, d'un seul tenant : rochers, pont et mur, leurs creux comblés par un arrondi de rayon [SOFT], plus large que
     * le virage du boa. Entre un rocher et le mur il n'y a donc jamais d'entonnoir : on y glisse et on en ressort.
     */
    fun solid(x: Float, z: Float): Float {
        var near = 99f; var sum = 0f; fun add(d: Float) { near = min(near, d); val q = SOFT - d; if (q > 0f) sum += q * q }
        for (l in lumps) add(hypot(x - l.x, z - l.z) - l.r); add(bridgeAt(x, z)); add(wallAt(x, z, un) - 0.15f)
        return if (near >= SOFT) near else SOFT - sqrt(sum)
    }
    private val un = FloatArray(2)
    /** Comme [solid] ; [n] reçoit en plus la direction qui s'en éloigne. */
    fun solidAt(x: Float, z: Float, n: FloatArray): Float { val e = 0.04f; val gx = solid(x + e, z) - solid(x - e, z); val gz = solid(x, z + e) - solid(x, z - e); val l = max(1e-6f, hypot(gx, gz)); n[0] = gx / l; n[1] = gz / l; return solid(x, z) }
    fun inside(x: Float, z: Float, m: Float) = x > x0 + m && x < x1 - m && z > z0 + m && z < z1 - m
    /** Place libre pour un fruit : loin des choses dures et du mur. */
    fun free(x: Float, z: Float, m: Float): Boolean { if (!inside(x, z, m + 0.5f)) return false; for (l in lumps) if (hypot(x - l.x, z - l.z) < l.r + m) return false; return bridgeAt(x, z) > m && !(z < z0 + 3.2f && abs(x - gate) < 2.2f) }
    /** Sous le feuillage, vu d'en haut : on n'y pose pas de fruit. */
    fun hidden(x: Float, z: Float) = lumps.any { it.kind == Lump.TRUNK && abs(x - it.x) < 4.2f && z < it.z + 3f }
    /** Distance au tablier du pont : centre, demi-longueur, demi-largeur, angle. */
    fun bridgeAt(x: Float, z: Float): Float {
        val b = bridge; if (b.isEmpty()) return 99f; val c = cs(b[4]); val s = sn(b[4]); val dx = x - b[0]; val dz = z - b[1]; val u = abs(dx * c - dz * s) - b[2]; val v = abs(dx * s + dz * c) - b[3]
        return hypot(max(u, 0f), max(v, 0f)) + min(max(u, v), 0f)
    }

    companion object {
        const val RIM = 5f; const val ROUND = 3.2f; const val SOFT = 2.25f
        /** Le bombé de la mousse, à [d] (négatif) du bord. */
        fun mound(d: Float) = 0.36f * (1f - exp(d * 1.25f))
        fun blend(a: Float, b: Float, k: Float): Float { val h = max(k - abs(a - b), 0f) / k; return min(a, b) - h * h * k * 0.25f }

        /** Le premier jardin. */
        fun first(): Garden {
            val m = floatArrayOf(5.6f, -6.4f, 1.9f, 8.0f, -6.0f, 2.3f, 10.6f, -5.4f, 2.0f, -10.8f, -0.6f, 1.7f, -9.6f, 0.7f, 1.5f, -11.4f, 1.4f, 1.6f, -2.6f, -8.4f, 1.5f, -0.6f, -8.8f, 1.7f, 1.2f, -8.7f, 1.2f, -6.2f, 7.8f, 1.5f, -7.8f, 8.4f, 1.6f, 9.8f, 5.6f, 1.6f, 11.2f, 4.6f, 1.5f, 10.8f, 6.9f, 1.7f, 1.9f, 8.9f, 1.3f, -11.8f, -8.3f, 1.4f)
            val l = listOf(
                Lump(5.3f, -6.0f, 1.12f, Lump.ROCK, 1.25f, 0.4f, 1.3f), Lump(10.7f, -5.5f, 1.25f, Lump.ROCK, 1.42f, 2.1f, 1.7f), Lump(8.1f, -6.9f, 0.62f, Lump.TRUNK, 1f, 0f, 4f),
                Lump(-10.9f, -0.2f, 1.30f, Lump.ROCK, 1.50f, 1.2f, 1.8f), Lump(-10.6f, 1.7f, 0.55f, Lump.ROCK, 0.62f, 3.3f, 0.7f),
                Lump(-0.7f, -8.9f, 1.02f, Lump.ROCK, 1.15f, 5.0f, 1.4f), Lump(1.3f, -8.6f, 0.45f, Lump.ROCK, 0.50f, 0.8f, 0.5f),
                Lump(-7.1f, 8.2f, 1.18f, Lump.ROCK, 1.32f, 2.7f, 1.4f), Lump(10.6f, 5.7f, 1.12f, Lump.ROCK, 1.25f, 4.2f, 1.3f), Lump(9.3f, 6.6f, 0.45f, Lump.ROCK, 0.52f, 1.9f, 0.5f), Lump(-11.9f, -8.2f, 0.62f, Lump.LANTERN, 1f, 0.3f, 2.2f))
            return Garden(-13.5f, -10.5f, 13.5f, 10.5f, m, l, floatArrayOf(-8.0f, -5.6f, 1.75f, 0.62f, 0.32f), -5f)
        }
        /** La bambouseraie : des touffes serrées au fond et sur les côtés, deux îlots au milieu. */
        fun bamboo(): Garden {
            val m = floatArrayOf(-11.6f, -7.8f, 2.6f, -9.4f, -8.8f, 1.9f, -12.2f, -5.2f, 1.7f, 8.4f, -8.6f, 1.8f, 10.8f, -7.6f, 2.5f, 12.3f, -5.0f, 1.8f, -12.3f, 5.4f, 2.0f, -11.2f, 7.8f, 2.4f, -9.0f, 9.2f, 1.6f, 12.2f, 6.4f, 1.9f, 10.8f, 8.6f, 2.1f, -4.2f, 1.9f, 1.5f, -3.0f, 2.7f, 1.3f, -5.2f, 3.0f, 1.1f, 6.0f, 1.2f, 1.4f, 7.3f, 0.5f, 1.2f, -1.2f, -9.0f, 1.4f, 0.6f, 9.4f, 1.5f, 2.2f, 9.2f, 1.1f)
            val l = listOf(
                Lump(-11.4f, -7.7f, 1.05f, Lump.CANES, 1.10f, 0.3f, 6f), Lump(-9.2f, -9.0f, 0.75f, Lump.CANES, 0.92f, 2.0f, 6f), Lump(8.5f, -8.9f, 0.75f, Lump.CANES, 0.95f, 1.1f, 6f), Lump(11.0f, -7.6f, 1.05f, Lump.CANES, 1.12f, 4.0f, 6f),
                Lump(-11.6f, 7.4f, 0.95f, Lump.CANES, 0.84f, 5.2f, 5f), Lump(11.2f, 8.2f, 0.95f, Lump.CANES, 0.86f, 3.0f, 5f), Lump(-4.1f, 2.3f, 0.80f, Lump.CANES, 0.74f, 0.9f, 4f),
                Lump(6.4f, 0.9f, 1.05f, Lump.ROCK, 1.20f, 3.7f, 1.3f), Lump(-1.1f, -9.1f, 0.90f, Lump.ROCK, 1.02f, 1.6f, 1.2f), Lump(1.3f, 9.3f, 0.80f, Lump.ROCK, 0.92f, 5.5f, 1.0f), Lump(-12.2f, -4.9f, 0.62f, Lump.LANTERN, 1f, 0.2f, 2.2f), Lump(12.2f, -4.8f, 0.55f, Lump.ROCK, 0.64f, 2.6f, 0.8f))
            return Garden(-13.5f, -10.5f, 13.5f, 10.5f, m, l, floatArrayOf(4.6f, -4.9f, 1.75f, 0.62f, -0.30f), 3f)
        }
        /** Le jardin de nuit : un vieux cerisier et des lanternes allumées. */
        fun night(): Garden {
            val m = floatArrayOf(-8.6f, -6.0f, 2.3f, -10.8f, -6.8f, 2.1f, -6.6f, -6.6f, 1.6f, 11.4f, -8.2f, 1.9f, 12.2f, -6.2f, 1.3f, 11.6f, 1.6f, 1.6f, 10.6f, 2.7f, 1.3f, -12.0f, 2.2f, 1.6f, -10.2f, 8.4f, 1.9f, -8.4f, 9.2f, 1.4f, 2.6f, 2.6f, 1.6f, 3.9f, 1.9f, 1.3f, 5.8f, 9.0f, 1.6f, 7.4f, 9.2f, 1.2f, -0.6f, -9.2f, 1.2f)
            val l = listOf(
                Lump(-8.7f, -6.6f, 0.62f, Lump.TRUNK, 1f, 0f, 4f), Lump(-11.0f, -6.6f, 1.05f, Lump.ROCK, 1.20f, 2.4f, 1.3f), Lump(11.6f, -8.2f, 0.62f, Lump.LANTERN, 1f, 0.4f, 2.2f), Lump(11.4f, 1.9f, 1.10f, Lump.ROCK, 1.26f, 1.0f, 1.5f),
                Lump(-12.0f, 2.2f, 0.62f, Lump.LANTERN, 1f, 1.1f, 2.2f), Lump(-9.8f, 8.7f, 1.05f, Lump.ROCK, 1.18f, 4.4f, 1.2f), Lump(3.1f, 2.4f, 0.62f, Lump.LANTERN, 1f, 0.2f, 2.2f), Lump(6.3f, 9.1f, 0.62f, Lump.LANTERN, 1f, 0.7f, 2.2f), Lump(-0.6f, -9.3f, 0.75f, Lump.ROCK, 0.86f, 5.9f, 0.9f))
            return Garden(-13.5f, -10.5f, 13.5f, 10.5f, m, l, floatArrayOf(-4.6f, 5.4f, 1.75f, 0.62f, 0.45f), 5f)
        }
        /** Le jardin sous la neige. */
        fun snow(): Garden {
            val m = floatArrayOf(-11.2f, -7.4f, 2.0f, -9.6f, -8.4f, 1.6f, 7.8f, -6.2f, 2.0f, 9.8f, -6.8f, 2.2f, 11.6f, -7.6f, 1.6f, -3.6f, -1.6f, 1.4f, -2.4f, -0.9f, 1.2f, 12.0f, 3.6f, 1.7f, 11.6f, 5.2f, 1.5f, -12.0f, 6.0f, 1.7f, -10.8f, 7.4f, 1.6f, 3.4f, 9.2f, 1.6f, 5.0f, 8.8f, 1.3f, 5.2f, 3.4f, 1.2f)
            val l = listOf(
                Lump(8.6f, -7.0f, 0.62f, Lump.TRUNK, 1f, 2.2f, 4f), Lump(10.9f, -6.8f, 1.00f, Lump.ROCK, 1.15f, 0.7f, 1.2f), Lump(-10.8f, -7.6f, 1.25f, Lump.ROCK, 1.42f, 3.5f, 1.7f), Lump(-3.1f, -1.3f, 1.10f, Lump.ROCK, 1.24f, 1.9f, 1.3f), Lump(11.9f, 4.4f, 1.05f, Lump.ROCK, 1.20f, 5.1f, 1.3f),
                Lump(-11.5f, 6.6f, 0.62f, Lump.LANTERN, 1f, 0.5f, 2.2f), Lump(4.0f, 9.2f, 1.05f, Lump.ROCK, 1.18f, 2.8f, 1.2f), Lump(5.2f, 3.4f, 0.62f, Lump.LANTERN, 1f, 0.9f, 2.2f))
            return Garden(-13.5f, -10.5f, 13.5f, 10.5f, m, l, floatArrayOf(-7.2f, 2.6f, 1.75f, 0.62f, -0.5f), -3f)
        }
        val ALL: List<() -> Garden> = listOf(::first, ::bamboo, ::night, ::snow)

        // ------------------------------------------------------------------ hasard doux, pour le décor
        fun hash(x: Int, y: Int, s: Int): Float = rnd(x * 7919 + y * 104729, s)
        fun noise(x: Float, y: Float, s: Int): Float { val ix = floor(x).toInt(); val iy = floor(y).toInt(); val fx = x - ix; val fy = y - iy; val u = fx * fx * (3 - 2 * fx); val v = fy * fy * (3 - 2 * fy); return lerp(lerp(hash(ix, iy, s), hash(ix + 1, iy, s), u), lerp(hash(ix, iy + 1, s), hash(ix + 1, iy + 1, s), u), v) }
        fun fbm(x: Float, y: Float, s: Int, o: Int = 3): Float { var a = 0f; var k = 0.5f; var w = 0f; var f = 1f; for (i in 0 until o) { a += k * noise(x * f + i * 17.3f, y * f - i * 9.1f, s + i); w += k; k *= 0.5f; f *= 2.03f }; return a / w }
    }
}

/** Ce que le sable sait de son jardin, point par point : distance au plus proche obstacle du râteau, sa pente (x, z), force des sillons. */
internal class SandField(g: Garden) {
    val w = ((g.ex1 - g.ex0) * PER).toInt(); val h = ((g.ez1 - g.ez0) * PER).toInt(); val v = FloatArray(w * h * 4)
    init {
        val e = 0.06f
        for (j in 0 until h) for (i in 0 until w) {
            val x = g.ex0 + (i + 0.5f) / w * (g.ex1 - g.ex0); val z = g.ez0 + (j + 0.5f) / h * (g.ez1 - g.ez0); val o = (j * w + i) * 4
            val d = g.rakeAt(x, z); val gx = (g.rakeAt(x + e, z) - g.rakeAt(x - e, z)) / (2f * e); val gz = (g.rakeAt(x, z + e) - g.rakeAt(x, z - e)) / (2f * e); val l = sqrt(gx * gx + gz * gz)
            v[o] = d; v[o + 1] = gx; v[o + 2] = gz
            // des anneaux près des îlots ; ailleurs, à peine une trace ; rien là où deux dessins se rencontrent
            val wide = 1.5f + 0.7f * Garden.noise(x * 0.16f, z * 0.16f, 91); v[o + 3] = lerp(0.05f, 1f, step01(wide + 0.25f, wide - 0.1f, d)) * step01(0.62f, 0.95f, l)
        }
    }
    companion object { const val PER = 8f }
}
