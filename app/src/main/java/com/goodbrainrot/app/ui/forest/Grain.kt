package com.goodbrainrot.app.ui.forest

import android.opengl.GLES20
import android.opengl.GLES30
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.STex
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sqrt

/** Les deux grains dont toute la forêt est faite, calculés une fois au chargement. */
internal class Grain {
    /** R nuages, G grain fin, B fibres le long de v, A distance au bord des cellules ; se raccorde dans les deux sens. */
    val noise: STex = run {
        val n = 256; val b = ByteBuffer.allocateDirect(n * n * 4).order(ByteOrder.nativeOrder())
        fun put(x: Float) { b.put((x.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()) }
        for (y in 0 until n) for (x in 0 until n) { val u = (x + 0.5f) / n; val v = (y + 0.5f) / n
            put((SN.fbm(u * 5f, v * 5f, 4, 11, 5, 5) - 0.5f) * 1.7f + 0.5f)
            put((SN.fbm(u * 28f, v * 28f, 3, 41, 28, 28) - 0.5f) * 1.6f + 0.5f)
            val w = SN.fbm(u * 5f, v * 4f, 2, 71, 5, 4) - 0.5f; val r = 1f - abs(2f * SN.fbm(u * 22f + w * 2.4f + 22f, v * 5f, 3, 83, 22, 5) - 1f) * 2.1f
            put(r * 0.75f + 0.25f * SN.vn(u * 64f, v * 9f, 97, 64, 9))
            put(cells(u * 9f, v * 9f, 9)) }
        b.position(0); STex(n, n, b, true)
    }
    private fun cells(x: Float, y: Float, p: Int): Float {
        val xi = floor(x).toInt(); val yi = floor(y).toInt(); var a = 9f; var c = 9f
        for (j in -1..1) for (i in -1..1) { val gx = Math.floorMod(xi + i, p); val gy = Math.floorMod(yi + j, p); val dx = xi + i + 0.1f + 0.8f * SN.hash(gx, gy, 5) - x; val dy = yi + j + 0.1f + 0.8f * SN.hash(gx, gy, 6) - y; val d = sqrt(dx * dx + dy * dy); if (d < a) { c = a; a = d } else c = min(c, d) }
        return (c - a) * 1.25f
    }

    /** Le poil : un cube de grains (R : 1 au cœur du poil, 0 entre deux ; G : numéro du poil), qui se raccorde dans les trois sens. */
    private val fur: ByteBuffer = run {
        val n = N; val g = CELLS; val b = ByteBuffer.allocateDirect(n * n * n * 2).order(ByteOrder.nativeOrder()); val k = n / g
        val px = FloatArray(g * g * g * 3); val id = FloatArray(g * g * g); val r = kotlin.random.Random(7)
        for (i in id.indices) { px[i * 3] = 0.12f + 0.76f * r.nextFloat(); px[i * 3 + 1] = 0.12f + 0.76f * r.nextFloat(); px[i * 3 + 2] = 0.12f + 0.76f * r.nextFloat(); id[i] = r.nextFloat() }
        for (z in 0 until n) for (y in 0 until n) for (x in 0 until n) {
            val fx = (x + 0.5f) / k; val fy = (y + 0.5f) / k; val fz = (z + 0.5f) / k; val xi = fx.toInt(); val yi = fy.toInt(); val zi = fz.toInt(); var best = 9f; var who = 0
            for (c in -1..1) for (d in -1..1) for (e in -1..1) { val q = (Math.floorMod(zi + c, g) * g + Math.floorMod(yi + d, g)) * g + Math.floorMod(xi + e, g)
                val dx = xi + e + px[q * 3] - fx; val dy = yi + d + px[q * 3 + 1] - fy; val dz = zi + c + px[q * 3 + 2] - fz; val l = dx * dx + dy * dy + dz * dz; if (l < best) { best = l; who = q } }
            b.put(((1f - sqrt(best) / 0.80f).coerceIn(0f, 1f) * 255f).toInt().toByte()); b.put((id[who] * 255f).toInt().toByte())
        }
        b.position(0); b
    }
    private var tex = 0; private var gen = -1
    fun bindFur(g: Int, unit: Int) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
        if (gen != g) {
            val one = IntArray(1); GLES20.glGenTextures(1, one, 0); tex = one[0]; gen = g; val t = GLES30.GL_TEXTURE_3D
            GLES20.glBindTexture(t, tex); fur.position(0); GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
            GLES30.glTexImage3D(t, 0, GLES30.GL_RG8, N, N, N, 0, GLES30.GL_RG, GLES20.GL_UNSIGNED_BYTE, fur); GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4); GLES20.glGenerateMipmap(t)
            GLES20.glTexParameteri(t, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_NEAREST); GLES20.glTexParameteri(t, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            for (w in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T, GLES30.GL_TEXTURE_WRAP_R)) GLES20.glTexParameteri(t, w, GLES20.GL_REPEAT)
        } else GLES20.glBindTexture(GLES30.GL_TEXTURE_3D, tex)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }
    private companion object { const val N = 64; const val CELLS = 16 }
}
