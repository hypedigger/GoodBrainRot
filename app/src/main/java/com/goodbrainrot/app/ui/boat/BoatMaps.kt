package com.goodbrainrot.app.ui.boat

import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Les images calculées du jeu de bateau (aucun fichier) : trame de détail commune, carte du relief du circuit en place. */
internal object BoatMaps {
    private fun hash(x: Int, y: Int, s: Int): Float {
        var h = x * 374761393 + y * 668265263 + s * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
    }

    /** Bruit de valeur périodique (période [per] cases sur la tuile). */
    private fun pnoise(u: Float, v: Float, per: Int, seed: Int): Float {
        val x = u * per; val y = v * per
        val xi = floor(x).toInt(); val yi = floor(y).toInt()
        val fx = x - xi; val fy = y - yi
        val sx = fx * fx * (3f - 2f * fx); val sy = fy * fy * (3f - 2f * fy)
        val x0 = ((xi % per) + per) % per; val x1 = (x0 + 1) % per; val y0 = ((yi % per) + per) % per; val y1 = (y0 + 1) % per
        val a = hash(x0, y0, seed); val b = hash(x1, y0, seed); val c = hash(x0, y1, seed); val d = hash(x1, y1, seed)
        return a + (b - a) * sx + (c - a) * sy + (a - b - c + d) * sx * sy
    }

    /**
     * Texture de détail 256², raccordable dans les deux sens. R, V : pente des vaguelettes (somme de
     * sinusoïdes à fréquences entières). B : bruit en nuages (écume, nuages, filets de vitesse).
     * A : toile de caustiques (frontières de cellules de Worley).
     */
    fun detail(n: Int): ByteArray {
        val rnd = java.util.Random(91)
        val nc = 30
        val fx = IntArray(nc); val fy = IntArray(nc); val am = FloatArray(nc); val ph = FloatArray(nc)
        for (i in 0 until nc) {
            var x: Int; var y: Int
            do { x = rnd.nextInt(27) - 13; y = rnd.nextInt(27) - 13 } while (x * x + y * y < 4 || x * x + y * y > 180)
            fx[i] = x; fy[i] = y
            am[i] = 1f / sqrt((x * x + y * y).toFloat()).pow(1.15f); ph[i] = rnd.nextFloat() * 6.2832f
        }
        val gx = FloatArray(n * n); val gy = FloatArray(n * n)
        var rms = 0f
        // fréquences entières : chaque sinusoïde se lit dans une table (pas de sinus par pixel)
        val tab = FloatArray(n) { sin(6.2832f * it / n) }
        val off = IntArray(nc) { ((ph[it] / 6.2832f) * n).toInt() }
        for (j in 0 until n) for (i in 0 until n) {
            var sx = 0f; var sy = 0f
            for (k in 0 until nc) {
                val s = tab[(fx[k] * i + fy[k] * j + off[k]) and (n - 1)] * am[k]
                sx -= s * fx[k]; sy -= s * fy[k]
            }
            gx[j * n + i] = sx; gy[j * n + i] = sy; rms += sx * sx + sy * sy
        }
        rms = sqrt(rms / (2f * n * n))
        val np = 44
        val qx = FloatArray(np) { rnd.nextFloat() }; val qy = FloatArray(np) { rnd.nextFloat() }
        // cellules de Worley : chaque pixel ne regarde que les points des cases voisines
        val gridN = 8
        val cellOf = Array(gridN * gridN) { IntArray(np) }; val cellCnt = IntArray(gridN * gridN)
        for (k in 0 until np) { val c = (qy[k] * gridN).toInt().coerceIn(0, gridN - 1) * gridN + (qx[k] * gridN).toInt().coerceIn(0, gridN - 1); cellOf[c][cellCnt[c]++] = k }
        val px = ByteArray(n * n * 4)
        var o = 0
        for (j in 0 until n) for (i in 0 until n) {
            val u = i.toFloat() / n; val v = j.toFloat() / n
            val r = (0.5f + 0.5f * (gx[j * n + i] / (rms * 2.6f)).coerceIn(-1f, 1f))
            val g = (0.5f + 0.5f * (gy[j * n + i] / (rms * 2.6f)).coerceIn(-1f, 1f))
            var b = pnoise(u, v, 4, 1) * 0.50f + pnoise(u, v, 8, 2) * 0.26f + pnoise(u, v, 16, 3) * 0.15f + pnoise(u, v, 32, 4) * 0.09f
            b = ((b - 0.5f) * 1.55f + 0.5f).coerceIn(0f, 1f)
            var f1 = 9f; var f2 = 9f
            val ci = (u * gridN).toInt(); val cj = (v * gridN).toInt()
            for (dj in -2..2) for (di in -2..2) {
                val c = ((cj + dj + gridN) % gridN) * gridN + (ci + di + gridN) % gridN
                for (t in 0 until cellCnt[c]) {
                    val k = cellOf[c][t]
                    var dx = kotlin.math.abs(u - qx[k]); if (dx > 0.5f) dx = 1f - dx
                    var dy = kotlin.math.abs(v - qy[k]); if (dy > 0.5f) dy = 1f - dy
                    val d2 = dx * dx + dy * dy
                    if (d2 < f1) { f2 = f1; f1 = d2 } else if (d2 < f2) f2 = d2
                }
            }
            val a = exp(-(sqrt(f2) - sqrt(f1)) * 26f)
            px[o++] = (r * 255f).toInt().toByte(); px[o++] = (g * 255f).toInt().toByte(); px[o++] = (b * 255f).toInt().toByte(); px[o++] = (a * 255f).toInt().toByte()
        }
        return px
    }

    /** Carte du lagon : R = fond entre -2 et +2 m (précis près de la surface), B = profondeur 0..8 m, V = roche, A = corail. */
    fun ground(): ByteArray {
        val n = BoatTrack.MAP_N
        val px = ByteArray(n * n * 4)
        var o = 0
        for (i in 0 until n * n) {
            val h = BoatTrack.height[i]
            val r = (0.5f + h / 4f).coerceIn(0f, 1f)
            val b = (-h / 8f).coerceIn(0f, 1f)
            val g = BoatTrack.rockMap[i].coerceIn(0f, 1f); val a = BoatTrack.coralMap[i].coerceIn(0f, 1f)
            px[o++] = (r * 255f + 0.5f).toInt().toByte(); px[o++] = (g * 255f + 0.5f).toInt().toByte(); px[o++] = (b * 255f + 0.5f).toInt().toByte(); px[o++] = (a * 255f + 0.5f).toInt().toByte()
        }
        return px
    }
}
