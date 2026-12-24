package com.goodbrainrot.app.ui.arena

import android.opengl.GLES20
import com.goodbrainrot.app.ui.garden.STex
import com.goodbrainrot.app.ui.toy.ToyProg
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * La forêt peinte derrière la clairière : une image haute et une large, recadrées selon l'écran, leur ligne d'horizon posée sur celle de
 * la caméra. Quand on se déplace, elle glisse un peu moins vite que les vrais arbres.
 */
internal class Backdrop(load: (String) -> STex?, name: String, private val sky: FloatArray) {
    private val tall = load(name + "_p"); private val large = load(name + "_l"); private var buf = 0; private var gen = -1
    val ready get() = tall != null || large != null

    /** [horizon] : hauteur de l'horizon dans l'écran, 0 en haut ; [slide] : glissement, en largeurs d'image. */
    fun draw(p: ToyProg, g: Int, aspect: Float, horizon: Float, slide: Float, tone: FloatArray) {
        val wide = aspect > 0.95f; val t = (if (wide) large ?: tall else tall ?: large) ?: return; val ia = t.w.toFloat() / t.h; val y = if (t === large) sky[1] else sky[0]
        var ch = 0.93f; var cw = ch * aspect / ia; if (cw > 0.93f) { cw = 0.93f; ch = cw * ia / aspect }
        val x0 = (0.5f - cw / 2f + slide).coerceIn(0f, 1f - cw); val y0 = (y - horizon * ch).coerceIn(0f, 1f - ch)
        p.use(); t.bind(g, 1); GLES20.glUniform1i(p.u("uTex"), 1); GLES20.glUniform4f(p.u("uCrop"), x0, y0, cw, ch); GLES20.glUniform3fv(p.u("uTone"), 1, tone, 0); GLES20.glUniform1f(p.u("uDeep"), 0.999999f)
        GLES20.glDepthMask(false); tri(g); GLES20.glDepthMask(true)
    }
    /** Ramène à la profondeur [z] (écran, -1..1) tout ce qui est plus loin : le flou n'ira pas au-delà. */
    fun cap(p: ToyProg, g: Int, z: Float) {
        if (!ready) return
        p.use(); GLES20.glUniform1f(p.u("uDeep"), z); GLES20.glColorMask(false, false, false, false); GLES20.glDepthMask(true); GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthFunc(GLES20.GL_LESS); tri(g); GLES20.glDepthFunc(GLES20.GL_LEQUAL); GLES20.glColorMask(true, true, true, true)
    }
    private fun tri(g: Int) {
        if (gen != g) { val id = IntArray(1); GLES20.glGenBuffers(1, id, 0); buf = id[0]; gen = g; val f = ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asFloatBuffer(); f.put(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f)).position(0); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buf); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, 24, f, GLES20.GL_STATIC_DRAW) }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buf); GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 8, 0)
        for (i in 1..3) GLES20.glDisableVertexAttribArray(i); GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3); for (i in 1..3) GLES20.glEnableVertexAttribArray(i)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }
}
