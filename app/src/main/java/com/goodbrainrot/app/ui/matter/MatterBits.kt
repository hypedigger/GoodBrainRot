package com.goodbrainrot.app.ui.matter

import android.opengl.GLES30 as G
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.random.Random

/** Les genres de particules, tels que les connaît le shader. */
internal object Bit {
    const val GRAIN = 0f; const val DROP = 1f; const val STEAM = 2f; const val FLAKE = 3f; const val SPARK = 4f; const val PETAL = 5f
    const val RAIN = 6f; const val RING = 7f; const val JOY = 8f; const val PUFF = 9f; const val FLAME = 10f; const val GLOW = 11f
}

/** Les particules : une réserve fixe, tout en un seul envoi. Aucune allocation par image. */
internal class MatterBits {
    private val x = FloatArray(MAX); private val y = FloatArray(MAX); private val z = FloatArray(MAX)
    private val vx = FloatArray(MAX); private val vy = FloatArray(MAX); private val vz = FloatArray(MAX)
    private val life = FloatArray(MAX); private val span = FloatArray(MAX); private val size = FloatArray(MAX); private val grow = FloatArray(MAX)
    private val r = FloatArray(MAX); private val g = FloatArray(MAX); private val b = FloatArray(MAX); private val a = FloatArray(MAX)
    private val kind = FloatArray(MAX); private val turn = FloatArray(MAX); private val spin = FloatArray(MAX); private val fall = FloatArray(MAX); private val drag = FloatArray(MAX)
    private var next = 0

    fun add(kd: Float, px: Float, py: Float, pz: Float, ux: Float, uy: Float, uz: Float, secs: Float, big: Float, red: Float, green: Float, blue: Float, alpha: Float = 1f, gravity: Float = 0f, swell: Float = 0f, air: Float = 0f) {
        val i = next; next = (next + 1) % MAX
        x[i] = px; y[i] = py; z[i] = pz; vx[i] = ux; vy[i] = uy; vz[i] = uz; life[i] = secs; span[i] = secs; size[i] = big; grow[i] = swell
        r[i] = red; g[i] = green; b[i] = blue; a[i] = alpha; kind[i] = kd; turn[i] = Random.nextFloat() * 6.28f; spin[i] = (Random.nextFloat() - 0.5f) * 5f; fall[i] = gravity; drag[i] = air
    }

    inline fun burst(n: Int, f: (Float, Float, Float) -> Unit) = repeat(n) { f(Random.nextFloat() * 2f - 1f, Random.nextFloat() * 2f - 1f, Random.nextFloat()) }

    /** [floor] : hauteur de la matière sous un point. */
    inline fun step(dt: Float, floor: (Float, Float) -> Float) {
        for (i in 0 until MAX) {
            if (life[i] <= 0f) continue
            life[i] -= dt
            val k = max(0f, 1f - drag[i] * dt)
            vx[i] *= k; vz[i] *= k; vy[i] = vy[i] * k - fall[i] * dt
            x[i] += vx[i] * dt; y[i] += vy[i] * dt; z[i] += vz[i] * dt; size[i] += grow[i] * dt; turn[i] += spin[i] * dt
            if (fall[i] > 0f && vy[i] < 0f && y[i] < floor(x[i], z[i])) life[i] = 0f
        }
    }

    // --- envoi
    private val f = FloatArray(SHOWN * 4 * STRIDE); private var n = 0
    private val fb: FloatBuffer = ByteBuffer.allocateDirect(f.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var vao = 0; private var vbo = 0

    fun quad(kd: Float, px: Float, py: Float, pz: Float, big: Float, red: Float, green: Float, blue: Float, alpha: Float, extra: Float) {
        if (n >= SHOWN) return
        var o = n * 4 * STRIDE
        for (c in 0..3) {
            f[o] = px; f[o + 1] = py; f[o + 2] = pz; f[o + 3] = big; f[o + 4] = red; f[o + 5] = green; f[o + 6] = blue; f[o + 7] = alpha
            f[o + 8] = if (c == 1 || c == 2) 1f else -1f; f[o + 9] = if (c >= 2) 1f else -1f; f[o + 10] = kd; f[o + 11] = extra
            o += STRIDE
        }
        n++
    }
    /** Ajoute les particules vivantes à l'envoi. */
    fun gather() {
        for (i in 0 until MAX) {
            if (life[i] <= 0f) continue
            val t = life[i] / span[i]
            // naît et meurt en douceur
            val s = a[i] * (if (t < 0.35f) t / 0.35f else 1f) * (if (t > 0.92f) (1f - t) / 0.08f else 1f)
            quad(kind[i], x[i], y[i], z[i], size[i], r[i], g[i], b[i], s, turn[i])
        }
    }
    fun create() {
        val id = IntArray(1); G.glGenVertexArrays(1, id, 0); vao = id[0]; G.glBindVertexArray(vao)
        G.glGenBuffers(1, id, 0); vbo = id[0]; G.glBindBuffer(G.GL_ARRAY_BUFFER, vbo); G.glBufferData(G.GL_ARRAY_BUFFER, f.size * 4, null, G.GL_DYNAMIC_DRAW)
        for (k in 0..2) { G.glEnableVertexAttribArray(k); G.glVertexAttribPointer(k, 4, G.GL_FLOAT, false, STRIDE * 4, k * 16) }
        G.glGenBuffers(1, id, 0); G.glBindBuffer(G.GL_ELEMENT_ARRAY_BUFFER, id[0])
        val ix = ByteBuffer.allocateDirect(SHOWN * 12).order(ByteOrder.nativeOrder()).asShortBuffer()
        for (q in 0 until SHOWN) for (c in intArrayOf(0, 1, 2, 0, 2, 3)) ix.put((q * 4 + c).toShort())
        ix.position(0); G.glBufferData(G.GL_ELEMENT_ARRAY_BUFFER, SHOWN * 12, ix, G.GL_STATIC_DRAW)
        G.glBindVertexArray(0)
    }
    fun draw() {
        if (n == 0) return
        val c = n * 4 * STRIDE; fb.position(0); fb.put(f, 0, c); fb.position(0)
        G.glBindVertexArray(vao); G.glBindBuffer(G.GL_ARRAY_BUFFER, vbo)
        G.glBufferData(G.GL_ARRAY_BUFFER, f.size * 4, null, G.GL_DYNAMIC_DRAW); G.glBufferSubData(G.GL_ARRAY_BUFFER, 0, c * 4, fb)
        G.glDrawElements(G.GL_TRIANGLES, n * 6, G.GL_UNSIGNED_SHORT, 0); G.glBindVertexArray(0)
        n = 0
    }

    companion object { const val MAX = 900; const val SHOWN = 1100; private const val STRIDE = 12 }
}
