package com.goodbrainrot.app.ui.bubbles

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Ce que la caméra voit, déjà droit et en miroir, prêt à être dessiné derrière les bulles. Une seule image vit ici : la suivante
 * l'écrase. Rien n'est enregistré ni envoyé.
 */
internal class HandsImage {
    /** Clarté [w] × [h], teintes [w]/2 × [h]/2 (deux octets par point), et la lueur des mains sur la petite grille [gw] × [gh]. */
    var w = 0; private set
    var h = 0; private set
    var gw = 0; private set
    var gh = 0; private set
    var luma: ByteBuffer = ByteBuffer.allocateDirect(4); private set
    var chroma: ByteBuffer = ByteBuffer.allocateDirect(4); private set
    var glow: ByteBuffer = ByteBuffer.allocateDirect(4); private set
    /** Clartés les plus sombre et la plus vive de l'image (0..1), en douceur : une pièce sombre reste lisible. */
    var dark = 0.1f; var bright = 0.8f
    var count = 0; private set
    fun size(nw: Int, nh: Int, ngw: Int, ngh: Int) {
        if (nw == w && nh == h && ngw == gw && ngh == gh) return
        w = nw; h = nh; gw = ngw; gh = ngh
        luma = ByteBuffer.allocateDirect(w * h).order(ByteOrder.nativeOrder()); chroma = ByteBuffer.allocateDirect(w / 2 * (h / 2) * 2).order(ByteOrder.nativeOrder()); glow = ByteBuffer.allocateDirect(gw * gh).order(ByteOrder.nativeOrder())
    }
    fun filled() { count++ }
    fun wipe() { for (b in listOf(luma, glow)) { b.clear(); while (b.hasRemaining()) b.put(0) }; chroma.clear(); while (chroma.hasRemaining()) chroma.put(128.toByte()); count = 0 }

    companion object {
        /** Partie de l'image visible sur un écran [vw] × [vh] : origine puis étendue (0..1), sans déformer ; le surplus dépasse. */
        fun crop(w: Int, h: Int, vw: Float, vh: Float, out: FloatArray) {
            val a = w.toFloat() / h; val b = vw / vh
            val sx = if (b < a) b / a else 1f; val sy = if (b < a) 1f else a / b
            out[0] = (1f - sx) / 2f; out[1] = (1f - sy) / 2f; out[2] = sx; out[3] = sy
        }
    }
}

/** Façon de montrer l'enfant : la pièce telle quelle, son reflet dans la vitre du monde des bulles, ou ses seules mains en lumière. */
internal enum class HandsLook { ROOM, GLASS, LIGHT }

/** La vitre : l'image de la caméra dessinée dans le décor (les bulles la déforment et la reflètent comme le reste). */
internal class HandsGlass(private val program: (String, String) -> Int) {
    var id = 0; private set
    private var aPos = 0; private var uNoise = 0; private var uY = 0; private var uC = 0; private var uG = 0; private var uCrop = 0; private var uFx = 0; private var uLo = 0; private var uHi = 0; private var uCell = 0
    private val tex = IntArray(3); private var tw = 0; private var th = 0; private var seen = -1; private val crop = FloatArray(4)

    fun load() {
        id = program(VS, FS); tw = 0; seen = -1; if (id == 0) return
        aPos = GLES20.glGetAttribLocation(id, "aPos"); uNoise = GLES20.glGetUniformLocation(id, "uNoise"); uY = GLES20.glGetUniformLocation(id, "uY"); uC = GLES20.glGetUniformLocation(id, "uC"); uG = GLES20.glGetUniformLocation(id, "uG")
        uCrop = GLES20.glGetUniformLocation(id, "uCrop"); uFx = GLES20.glGetUniformLocation(id, "uFx"); uLo = GLES20.glGetUniformLocation(id, "uLo"); uHi = GLES20.glGetUniformLocation(id, "uHi"); uCell = GLES20.glGetUniformLocation(id, "uCell")
        GLES20.glGenTextures(3, tex, 0)
        for (t in tex) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }
    }

    private fun send(i: Int, format: Int, w: Int, h: Int, b: ByteBuffer, fresh: Boolean) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + 2 + i); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[i]); b.position(0)
        if (fresh) GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, format, w, h, 0, format, GLES20.GL_UNSIGNED_BYTE, b) else GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, w, h, format, GLES20.GL_UNSIGNED_BYTE, b)
    }

    /** Dessine dans le rectangle courant ; le bruit est déjà en unité 0 et le rectangle dans le tampon courant. [fade] : 0 → 1. */
    fun draw(im: HandsImage, look: HandsLook, scene: Int, w: Float, h: Float, time: Float, fade: Float) {
        if (id == 0 || im.w == 0 || im.count == 0) return
        synchronized(im) {
            if (seen != im.count) {
                val fresh = tw != im.w || th != im.h; GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
                send(0, GLES20.GL_LUMINANCE, im.w, im.h, im.luma, fresh); send(1, GLES20.GL_LUMINANCE_ALPHA, im.w / 2, im.h / 2, im.chroma, fresh); send(2, GLES20.GL_LUMINANCE, im.gw, im.gh, im.glow, fresh)
                GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4); tw = im.w; th = im.h; seen = im.count
            } else for (i in 0..2) { GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + 2 + i); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[i]) }
        }
        GLES20.glUseProgram(id); GLES20.glUniform1i(uNoise, 0); GLES20.glUniform1i(uY, 2); GLES20.glUniform1i(uC, 3); GLES20.glUniform1i(uG, 4)
        HandsImage.crop(im.w, im.h, w, h, crop); GLES20.glUniform4f(uCrop, crop[0], crop[1], crop[2], crop[3])
        GLES20.glUniform4f(uFx, time, look.ordinal.toFloat(), fade, w / h); GLES20.glUniform4f(uCell, 1f / im.gw, 1f / im.gh, im.dark, im.bright)
        val a = LOW[scene]; val b = HIGH[scene]; GLES20.glUniform3f(uLo, a[0], a[1], a[2]); GLES20.glUniform3f(uHi, b[0], b[1], b[2])
        GLES20.glEnableVertexAttribArray(aPos); GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 8, 0); GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4); GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    private companion object {
        /** Teintes du reflet dans chaque monde : ombres, lumières. */
        val LOW = arrayOf(floatArrayOf(0.02f, 0.16f, 0.30f), floatArrayOf(0.22f, 0.09f, 0.26f), floatArrayOf(0.02f, 0.06f, 0.20f), floatArrayOf(0.40f, 0.14f, 0.36f), floatArrayOf(0.04f, 0.03f, 0.16f))
        val HIGH = arrayOf(floatArrayOf(0.84f, 0.99f, 0.96f), floatArrayOf(1.00f, 0.90f, 0.74f), floatArrayOf(0.74f, 0.96f, 1.00f), floatArrayOf(1.00f, 0.93f, 0.95f), floatArrayOf(0.86f, 0.86f, 1.00f))

        const val VS = """
attribute vec2 aPos;
varying vec2 vUv;
void main() { vUv = aPos * 0.5 + 0.5; gl_Position = vec4(aPos, 0.0, 1.0); }
"""
        const val FS = BubblesShaders.PRECISION + """
uniform sampler2D uNoise; uniform sampler2D uY; uniform sampler2D uC; uniform sampler2D uG;
uniform vec4 uCrop; uniform vec4 uFx; uniform vec4 uCell; uniform vec3 uLo; uniform vec3 uHi;
varying vec2 vUv;
// la petite grille des mains, agrandie sans qu'on voie ses cases
float hot(vec2 p) {
    vec2 q = uCell.xy; float s = texture2D(uG, p).r * 0.28;
    s += (texture2D(uG, p + vec2(q.x, 0.0)).r + texture2D(uG, p - vec2(q.x, 0.0)).r + texture2D(uG, p + vec2(0.0, q.y)).r + texture2D(uG, p - vec2(0.0, q.y)).r) * 0.11;
    s += (texture2D(uG, p + q * 1.6).r + texture2D(uG, p - q * 1.6).r + texture2D(uG, p + vec2(q.x, -q.y) * 1.6).r + texture2D(uG, p + vec2(-q.x, q.y) * 1.6).r) * 0.07;
    return s;
}
float soft(vec2 p, vec2 e) { return texture2D(uY, p).r * 0.36 + (texture2D(uY, p + e).r + texture2D(uY, p - e).r + texture2D(uY, p + vec2(e.x, -e.y)).r + texture2D(uY, p + vec2(-e.x, e.y)).r) * 0.16; }
void main() {
    float t = uFx.x; vec2 v = vec2(vUv.x, 1.0 - vUv.y); vec2 p = uCrop.xy + v * uCrop.zw; vec2 a = vec2(uFx.w, 1.0);
    vec2 n = vec2(texture2D(uNoise, v * a * 0.55 + vec2(t * 0.013, -t * 0.021)).r, texture2D(uNoise, v * a * 0.55 + vec2(-t * 0.017, t * 0.015)).g) - 0.5;
    float g = hot(p + n * 0.02);
    // la trace des mains : une lueur dorée, plus chaude au coeur, posée sur l'image sans la brûler
    float f = texture2D(uNoise, v * a * 0.9 + n * 0.3 + vec2(0.0, t * 0.06)).r; float body = smoothstep(0.03, 0.85, g) * (0.72 + 0.28 * f); float core = smoothstep(0.45, 1.0, g);
    vec3 lit = mix(vec3(1.0, 0.74, 0.34), vec3(1.0, 0.93, 0.74), core) * body;
    vec4 o;
    if (uFx.y < 0.5) {
        // la pièce : ses vraies couleurs, un peu relevées
        float y = texture2D(uY, p).r; vec2 c = texture2D(uC, p).ra - 0.502; float k = clamp((y - uCell.z) / max(0.15, uCell.w - uCell.z), 0.0, 1.0); y = mix(y, pow(k, 0.9), 0.65);
        vec3 col = y + vec3(1.402 * c.y, -0.344 * c.x - 0.714 * c.y, 1.772 * c.x) * 1.12; float r = distance(vUv, vec2(0.5)); col = max(col, 0.0) * (0.94 - 0.30 * smoothstep(0.32, 0.80, r));
        o = vec4(1.0 - (1.0 - clamp(col, 0.0, 1.0)) * (1.0 - lit * 0.55), 1.0);
    } else if (uFx.y < 1.5) {
        // le reflet : l'enfant et la pièce, à la lumière du monde, sur une vitre qui ondule où passent les mains
        vec2 q = p + n * (0.010 + 0.050 * g); vec2 e = vec2(0.0035, 0.0045); float y = soft(q, e); vec2 c = texture2D(uC, q).ra - 0.502;
        float k = clamp((y - uCell.z) / max(0.15, uCell.w - uCell.z), 0.0, 1.0); k = k * k * (3.0 - 2.0 * k);
        vec3 col = mix(uLo, uHi, k) + vec3(1.402 * c.y, -0.344 * c.x - 0.714 * c.y, 1.772 * c.x) * 0.50;
        float m = 0.66 + 0.10 * k; vec2 s = smoothstep(vec2(0.0), vec2(0.10, 0.16), v) * smoothstep(vec2(0.0), vec2(0.10, 0.16), 1.0 - v); m *= 0.45 + 0.55 * s.x * s.y;
        vec3 l = lit * 0.50; float c1 = body * 0.40; o = vec4(clamp(col, 0.0, 1.0) * m * (1.0 - l) + l, m + (1.0 - m) * c1);
    } else {
        // les mains seules : de la lumière dans l'eau
        float halo = 0.0; for (int i = 0; i < 6; i++) { float an = float(i) * 1.0472 + 0.4; halo += hot(p + vec2(cos(an), sin(an)) * uCell.xy * 4.2); } halo = (halo / 6.0 + g) * 0.5;
        float heart = smoothstep(0.22, 0.95, halo); float veil = smoothstep(0.0, 0.62, halo); float flow = 0.80 + 0.40 * (f - 0.5);
        vec3 col = vec3(1.0, 0.66, 0.22) * veil * veil * 0.62 * flow + vec3(1.0, 0.86, 0.52) * heart * 0.50;
        o = vec4(min(col, 1.0), heart * 0.45 + veil * veil * 0.10);
    }
    gl_FragColor = o * uFx.z;
}
"""
    }
}
