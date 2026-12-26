package com.goodbrainrot.app.ui.museum

import com.goodbrainrot.app.ui.Quality
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Log
import com.goodbrainrot.app.ui.PacedGlView
import com.goodbrainrot.app.ui.parrot.ParrotGlView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.sqrt

/** La vue du musée : OpenGL ES 3, bords lissés, définition plafonnée. */
internal class MuseumView(ctx: Context, val scene: MuseumScene) : PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(3); setEGLConfigChooser(ParrotGlView.Smooth()); setPreserveEGLContextOnPause(true)
        setRenderer(scene); renderMode = RENDERMODE_CONTINUOUSLY
    }
    override fun onDetachedFromWindow() { scene.leave(); super.onDetachedFromWindow() }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh); if (w <= 0 || h <= 0) return
        val px = w.toFloat() * h; val most = Quality.pixels(MAX_PX); val s = if (px > most) sqrt(most / px) else 1f; holder.setFixedSize(max(1, (w * s).toInt()), max(1, (h * s).toInt()))
    }
    private companion object { const val MAX_PX = 1_900_000f }
}

/** Un programme et ses réglages, relevés une fois. */
internal class MuProg(vert: String, frag: String) {
    val id: Int = GLES30.glCreateProgram(); private val loc = HashMap<String, Int>()
    init {
        for ((t, s) in listOf(GLES30.GL_VERTEX_SHADER to vert, GLES30.GL_FRAGMENT_SHADER to frag)) {
            val h = GLES30.glCreateShader(t); GLES30.glShaderSource(h, s); GLES30.glCompileShader(h); val ok = IntArray(1); GLES30.glGetShaderiv(h, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) { val log = GLES30.glGetShaderInfoLog(h); Log.e("museum", log); error("museum shader: $log") }
            GLES30.glAttachShader(id, h); GLES30.glDeleteShader(h)
        }
        GLES30.glLinkProgram(id); val ok = IntArray(1); GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, ok, 0); if (ok[0] == 0) error("museum link: " + GLES30.glGetProgramInfoLog(id))
    }
    fun u(n: String): Int = loc.getOrPut(n) { GLES30.glGetUniformLocation(id, n) }
    fun use() = GLES30.glUseProgram(id)
    fun f(n: String, a: Float) = GLES30.glUniform1f(u(n), a)
    fun v2(n: String, a: Float, b: Float) = GLES30.glUniform2f(u(n), a, b)
    fun v3(n: String, a: Float, b: Float, c: Float) = GLES30.glUniform3f(u(n), a, b, c)
    fun v3(n: String, a: FloatArray) = GLES30.glUniform3f(u(n), a[0], a[1], a[2])
    fun v4(n: String, a: Float, b: Float, c: Float, d: Float) = GLES30.glUniform4f(u(n), a, b, c, d)
    fun v4s(n: String, a: FloatArray, count: Int) = GLES30.glUniform4fv(u(n), count, a, 0)
    fun m(n: String, a: FloatArray) = GLES30.glUniformMatrix4fv(u(n), 1, false, a, 0)
    fun tex(n: String, unit: Int, t: Int) { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t); GLES30.glUniform1i(u(n), unit) }
}

internal object MuGl {
    fun buffer(target: Int, data: java.nio.Buffer, bytes: Int): Int { val b = IntArray(1); GLES30.glGenBuffers(1, b, 0); GLES30.glBindBuffer(target, b[0]); GLES30.glBufferData(target, bytes, data, GLES30.GL_STATIC_DRAW); return b[0] }
    fun floats(a: FloatArray, n: Int = a.size): Int { val f = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); f.put(a, 0, n).position(0); return buffer(GLES30.GL_ARRAY_BUFFER, f, n * 4) }
    fun shorts(a: ShortArray): Int { val f = ByteBuffer.allocateDirect(a.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); f.put(a).position(0); return buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, f, a.size * 2) }
    fun array(fill: () -> Unit): Int { val a = IntArray(1); GLES30.glGenVertexArrays(1, a, 0); GLES30.glBindVertexArray(a[0]); fill(); GLES30.glBindVertexArray(0); return a[0] }
    /** [wrapS], [wrapT] : répéter, refléter ou s'arrêter au bord. */
    fun texture(b: Bitmap, wrapS: Int, wrapT: Int, sharp: Float = 1f): Int {
        val t = IntArray(1); GLES30.glGenTextures(1, t, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t[0]); GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, b, 0); GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrapS); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrapT)
        if (sharp > 1f && (GLES30.glGetString(GLES30.GL_EXTENSIONS) ?: "").contains("texture_filter_anisotropic")) GLES30.glTexParameterf(GLES30.GL_TEXTURE_2D, 0x84FE, sharp)
        return t[0]
    }
    /** Une image des assets ; [half] : combien de fois la réduire de moitié. */
    fun image(ctx: Context, path: String, half: Int = 0): Bitmap = ctx.assets.open(path).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 1 shl half; inPremultiplied = false; inScaled = false }) } ?: error("image $path")
    /** Une image de creux et de bosses : on y range aussi les pentes (vert, bleu), pour éclairer le grain de la peau. */
    fun pores(b: Bitmap): Bitmap {
        val n = b.width; val m = b.height; val a = IntArray(n * m); b.getPixels(a, 0, n, 0, 0, n, m); b.recycle(); val o = IntArray(n * m)
        for (y in 0 until m) for (x in 0 until n) { fun g(i: Int, j: Int) = (a[((y + j + m) % m) * n + (x + i + n) % n] shr 16) and 255
            val u = (127 + g(1, 0) - g(-1, 0)).coerceIn(0, 255); val v = (127 + g(0, 1) - g(0, -1)).coerceIn(0, 255); o[y * n + x] = (255 shl 24) or (g(0, 0) shl 16) or (u shl 8) or v }
        return Bitmap.createBitmap(o, n, m, Bitmap.Config.ARGB_8888)
    }
    fun drop(textures: IntArray, buffers: IntArray, arrays: IntArray) { GLES30.glDeleteTextures(textures.size, textures, 0); GLES30.glDeleteBuffers(buffers.size, buffers, 0); GLES30.glDeleteVertexArrays(arrays.size, arrays, 0) }
}

/** Une peau sur la carte graphique, avec ses deux images. À créer sur le fil de rendu. */
internal class Hide(val m: Model, col: Bitmap, nor: Bitmap?, pore: Bitmap? = null) {
    private val vb = MuGl.buffer(GLES30.GL_ARRAY_BUFFER, m.vertices, m.nv * Model.STRIDE)
    private var ib = 0
    private val va = MuGl.array {
        ib = MuGl.buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.indices, m.ni * if (m.wide) 4 else 2); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vb); val s = Model.STRIDE
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_SHORT, true, s, 0); GLES30.glVertexAttribPointer(1, 4, GLES30.GL_BYTE, true, s, 8); GLES30.glVertexAttribPointer(2, 2, GLES30.GL_UNSIGNED_SHORT, true, s, 12)
        GLES30.glVertexAttribIPointer(3, 4, GLES30.GL_UNSIGNED_BYTE, s, 16); GLES30.glVertexAttribPointer(4, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 20); GLES30.glVertexAttribPointer(5, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 24)
        for (i in 0..5) GLES30.glEnableVertexAttribArray(i)
    }
    val col = MuGl.texture(col, GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_CLAMP_TO_EDGE, 4f)
    val nor = nor?.let { MuGl.texture(it, GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_CLAMP_TO_EDGE, 2f) } ?: 0
    val pore = pore?.let { MuGl.texture(it, GLES30.GL_REPEAT, GLES30.GL_REPEAT, 2f) } ?: 0
    fun draw(count: Int = m.ni, copies: Int = 1, first: Int = 0) {
        GLES30.glBindVertexArray(va); val t = if (m.wide) GLES30.GL_UNSIGNED_INT else GLES30.GL_UNSIGNED_SHORT; val o = first * if (m.wide) 4 else 2
        if (copies == 1) GLES30.glDrawElements(GLES30.GL_TRIANGLES, count, t, o) else GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, count, t, o, copies)
    }
    fun drop() = MuGl.drop(intArrayOf(col, nor, pore), intArrayOf(vb, ib), intArrayOf(va))
}
