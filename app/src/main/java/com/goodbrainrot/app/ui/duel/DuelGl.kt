package com.goodbrainrot.app.ui.duel

import com.goodbrainrot.app.ui.Quality
import android.content.Context
import android.opengl.GLES20
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.GlLoader
import com.goodbrainrot.app.ui.PacedGlView
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.sstep
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TAG = "Duel"
private const val SHADOW = 1024

/** La vue : OpenGL ES 3. L'antialiasage est fait par la scène, dans ses propres images : le même sur tous les appareils. */
internal class DuelView(ctx: Context, val scene: DuelScene) : PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(Choose)
        setPreserveEGLContextOnPause(true)
        setRenderer(scene)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val px = w.toFloat() * h; val most = Quality.pixels(MAX_PX); val s = if (px > most) sqrt(most / px) else 1f
        holder.setFixedSize(max(1, (w * s).toInt()), max(1, (h * s).toInt()))
    }
    private object Choose : GLSurfaceView.EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, dpy: EGLDisplay): EGLConfig {
            val want = intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, 0x3040, 0x40, EGL10.EGL_NONE)
            val n = IntArray(1); val out = arrayOfNulls<EGLConfig>(1)
            if (egl.eglChooseConfig(dpy, want, out, 1, n) && n[0] > 0) out[0]?.let { return it }
            throw IllegalArgumentException("no EGL config")
        }
    }
    private companion object { const val MAX_PX = 2_400_000f }
}

private class Prog(val id: Int) {
    private val loc = HashMap<String, Int>()
    fun u(n: String): Int = loc.getOrPut(n) { GLES20.glGetUniformLocation(id, n) }
    fun use() = GLES20.glUseProgram(id)
}
private fun link(vs: String, fs: String): Prog {
    fun shader(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
        val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { "shader: " + GLES20.glGetShaderInfoLog(s) }
        return s
    }
    val p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs)); GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs)); GLES20.glLinkProgram(p)
    val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0); check(ok[0] != 0) { "link: " + GLES20.glGetProgramInfoLog(p) }
    return Prog(p)
}

/** Quadrilatères de devant (points de la table) : lueurs, étincelles, confettis, bulles. */
private class Cards(private val most: Int) {
    private val f = FloatArray(most * 4 * 10); private val fb = ByteBuffer.allocateDirect(f.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var n = 0; private var vbo = 0; private var ibo = 0; private var gen = -1
    fun add(x: Float, y: Float, ex: Float, ey: Float, rot: Float, r: Float, g: Float, b: Float, a: Float, kind: Float, seed: Float = 0f) {
        if (n >= most || a <= 0f) return
        val c = cos(rot); val s = sin(rot); var o = n * 40
        for (k in 0..3) { val u = if (k == 0 || k == 3) -1f else 1f; val v = if (k < 2) -1f else 1f
            f[o] = x + c * u * ex - s * v * ey; f[o + 1] = y + s * u * ex + c * v * ey; f[o + 2] = u; f[o + 3] = v; f[o + 4] = r; f[o + 5] = g; f[o + 6] = b; f[o + 7] = a; f[o + 8] = kind; f[o + 9] = seed; o += 10 }
        n++
    }
    fun flush(g: Int) {
        if (gen != g) {
            val id = IntArray(2); GLES20.glGenBuffers(2, id, 0); vbo = id[0]; ibo = id[1]; gen = g
            val sb = ByteBuffer.allocateDirect(most * 12).order(ByteOrder.nativeOrder()).asShortBuffer()
            for (q in 0 until most) for (k in intArrayOf(0, 1, 2, 0, 2, 3)) sb.put((q * 4 + k).toShort()); sb.position(0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo); GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, most * 12, sb, GLES20.GL_STATIC_DRAW)
        }
        if (n == 0) return
        fb.position(0); fb.put(f, 0, n * 40).position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, n * 160, fb, GLES20.GL_STREAM_DRAW); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
        for ((k, s) in SIZES.withIndex()) GLES20.glVertexAttribPointer(k, s, GLES20.GL_FLOAT, false, 40, OFFS[k])
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, n * 6, GLES20.GL_UNSIGNED_SHORT, 0); n = 0
    }
    private companion object { val SIZES = intArrayOf(2, 2, 4, 2); val OFFS = intArrayOf(0, 8, 16, 32) }
}

/**
 * Le rendu. Chaque camp est un vrai petit monde calculé à part dans sa propre image (caméra au ras de la prairie, ombres),
 * dans le sens de son joueur ; les deux images sont ensuite assemblées de part et d'autre de la ligne d'énergie, puis les
 * champions, les bulles et les éclats sont dessinés par-dessus.
 */
internal class DuelScene(private val stage: DuelStage) : GLSurfaceView.Renderer {
    @Volatile var failed = false; private set
    @Volatile private var built = false
    /** Images montrées depuis que tout est prêt. */
    @Volatile var frames = 0; private set
    private lateinit var lands: List<DuelLand>; private lateinit var cast: DuelCast; private lateinit var noise: ByteBuffer
    private var gen = 0; private var viewW = 1; private var viewH = 1
    private val loader = GlLoader(TAG); private var loadedFor = -1
    private lateinit var world: Prog; private lateinit var depth: Prog; private lateinit var skyP: Prog; private lateinit var mix: Prog; private lateinit var fx: Prog; private lateinit var copy: Prog
    private var quad = 0; private var tNoise = 0
    private val shFbo = IntArray(2); private val shTex = IntArray(2)
    private val ms = IntArray(1); private val rb = IntArray(2); private val fbo = IntArray(2); private val tex = IntArray(2); private var bw = 0; private var bh = 0
    /** L'image finale, antialiasée, avant l'écran. */
    private val fin = IntArray(2); private val finRb = IntArray(2); private val finTex = IntArray(1); private var finW = 0; private var finH = 0
    private val cards = Cards(1100)

    fun load() {
        Thread({
            try { val t0 = System.nanoTime(); noise = grain(); cast = DuelCast(); lands = listOf(DuelLand(false), DuelLand(true)); built = true; Log.i(TAG, "built in ${(System.nanoTime() - t0) / 1_000_000} ms") }
            catch (t: Throwable) { Log.e(TAG, "build failed", t); failed = true }
        }, "duel-build").apply { isDaemon = true; start() }
    }

    /** Quatre bruits qui se raccordent : fibres fines (r), nuages (g), et deux autres fibres pour la pente du grain. */
    private fun grain(): ByteBuffer {
        val n = 256; val bb = ByteBuffer.allocateDirect(n * n * 4).order(ByteOrder.nativeOrder())
        for (y in 0 until n) for (x in 0 until n) { val u = x / 256f; val v = y / 256f
            val fibre = 0.45f * SN.vn(u * 128f, v * 64f, 3, 128, 64) + 0.35f * SN.vn(u * 64f + 0.3f, v * 128f, 5, 64, 128) + 0.20f * SN.vn(u * 32f, v * 32f, 6, 32, 32)
            val cloud = 0.50f * SN.vn(u * 8f, v * 8f, 7, 8, 8) + 0.27f * SN.vn(u * 16f, v * 16f, 8, 16, 16) + 0.15f * SN.vn(u * 32f, v * 32f, 9, 32, 32) + 0.08f * SN.vn(u * 64f, v * 64f, 10, 64, 64)
            for (q in floatArrayOf(fibre, cloud, 0.6f * SN.vn(u * 64f, v * 64f, 12, 64, 64) + 0.4f * SN.vn(u * 16f, v * 16f, 13, 16, 16), 0.6f * SN.vn(u * 64f, v * 64f, 14, 64, 64) + 0.4f * SN.vn(u * 128f, v * 128f, 15, 128, 128))) bb.put((q * 255f).toInt().coerceIn(0, 255).toByte()) }
        bb.position(0); return bb
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) { gen = ++count; bw = 0; bh = 0; finW = 0; finH = 0; quad = 0; loadedFor = -1; loader.clear(); last = 0L }
    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) { viewW = max(1, width); viewH = max(1, height) }

    private fun queue() {
        loadedFor = gen
        loader.add { world = link(DuelShaders.WORLD_VS, DuelShaders.WORLD_FS) }
        loader.add { depth = link(DuelShaders.DEPTH_VS, DuelShaders.DEPTH_FS) }
        loader.add { skyP = link(DuelShaders.QUAD_VS, DuelShaders.SKY_FS) }
        loader.add { mix = link(DuelShaders.MIX_VS, DuelShaders.MIX_FS) }
        loader.add { fx = link(DuelShaders.FX_VS, DuelShaders.FX_FS) }
        loader.add { copy = link(DuelShaders.QUAD_VS, DuelShaders.COPY_FS) }
        loader.add {
            val ids = IntArray(1); GLES20.glGenBuffers(1, ids, 0); quad = ids[0]
            val fb = ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asFloatBuffer(); fb.put(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f)).position(0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, 24, fb, GLES20.GL_STATIC_DRAW)
            GLES20.glGenTextures(1, ids, 0); tNoise = ids[0]; GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tNoise); noise.position(0)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 256, 256, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, noise); GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
            params(GLES20.GL_LINEAR_MIPMAP_LINEAR, GLES20.GL_REPEAT)
        }
        for (l in lands) for (m in l.solid + l.grass + l.clouds + listOf(l.vane, l.balloon)) loader.add { m.bind(gen) }
        for (k in 0..1) loader.add { shadow(k) }
    }
    private fun params(minF: Int, wrap: Int) {
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, minF); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
    }

    // ------------------------------------------------------------------ ombres : le décor ne bouge pas, une seule fois par monde
    private val sVP = Array(2) { FloatArray(16) }
    private fun shadow(k: Int) {
        val l = lands[k]; val f = IntArray(1); val t = IntArray(1)
        GLES20.glGenTextures(1, t, 0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0])
        GLES30.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, SHADOW, SHADOW, 0, GLES20.GL_DEPTH_COMPONENT, GLES20.GL_UNSIGNED_INT, null)
        params(GLES20.GL_LINEAR, GLES20.GL_CLAMP_TO_EDGE); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES20.GL_LEQUAL)
        GLES20.glGenFramebuffers(1, f, 0); GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, f[0]); GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_TEXTURE_2D, t[0], 0)
        GLES30.glDrawBuffers(1, intArrayOf(GLES20.GL_NONE), 0); GLES30.glReadBuffer(GLES20.GL_NONE)
        shFbo[k] = f[0]; shTex[k] = t[0]
        val v = FloatArray(16); val p = FloatArray(16); val d = l.keyDir; val r = 9.6f; val cz = -3.4f
        Matrix.setLookAtM(v, 0, d[0] * 20f, 1f + d[1] * 20f, cz + d[2] * 20f, 0f, 1f, cz, 0f, 1f, 0f); Matrix.orthoM(p, 0, -r, r, -r, r, 1f, 42f); Matrix.multiplyMM(sVP[k], 0, p, 0, v, 0)
        GLES20.glViewport(0, 0, SHADOW, SHADOW); GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(true); GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT); GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL); GLES20.glPolygonOffset(1.8f, 3f)
        depth.use(); for (i in 0..3) GLES20.glEnableVertexAttribArray(i); GLES20.glUniformMatrix4fv(depth.u("uVP"), 1, false, sVP[k], 0); GLES20.glUniformMatrix4fv(depth.u("uModel"), 1, false, IDENT, 0); GLES20.glUniform1f(depth.u("uSway"), 0f)
        for (m in l.solid) { m.bind(gen); m.draw() }
        GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL); GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    private fun buffers(w: Int, h: Int) {
        if (bw != 0) { GLES20.glDeleteFramebuffers(1, ms, 0); GLES20.glDeleteRenderbuffers(2, rb, 0); GLES20.glDeleteFramebuffers(2, fbo, 0); GLES20.glDeleteTextures(2, tex, 0) }
        bw = w; bh = h
        val most = IntArray(1); GLES20.glGetIntegerv(GLES30.GL_MAX_SAMPLES, most, 0); val n = min(4, most[0])
        GLES20.glGenFramebuffers(1, ms, 0); GLES20.glGenRenderbuffers(2, rb, 0); GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, ms[0])
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, rb[0]); GLES30.glRenderbufferStorageMultisample(GLES20.GL_RENDERBUFFER, n, GLES30.GL_RGBA8, w, h); GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_RENDERBUFFER, rb[0])
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, rb[1]); GLES30.glRenderbufferStorageMultisample(GLES20.GL_RENDERBUFFER, n, GLES30.GL_DEPTH_COMPONENT24, w, h); GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, rb[1])
        check(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE) { "msaa buffer" }
        GLES20.glGenFramebuffers(2, fbo, 0); GLES20.glGenTextures(2, tex, 0); var lv = 1; while ((max(w, h) shr lv) > 0) lv++
        for (k in 0..1) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[k]); GLES30.glTexStorage2D(GLES20.GL_TEXTURE_2D, min(lv, 5), GLES30.GL_RGBA8, w, h); params(GLES20.GL_LINEAR_MIPMAP_LINEAR, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[k]); GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, tex[k], 0)
        }
    }

    private fun finalBuffer() {
        if (finW == viewW && finH == viewH) return
        if (finW != 0) { GLES20.glDeleteFramebuffers(2, fin, 0); GLES20.glDeleteRenderbuffers(2, finRb, 0); GLES20.glDeleteTextures(1, finTex, 0) }
        finW = viewW; finH = viewH
        val most = IntArray(1); GLES20.glGetIntegerv(GLES30.GL_MAX_SAMPLES, most, 0); val n = min(if (finW.toLong() * finH > 3_000_000L) 2 else 4, most[0])
        GLES20.glGenFramebuffers(2, fin, 0); GLES20.glGenRenderbuffers(2, finRb, 0); GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fin[0])
        for ((k, f) in intArrayOf(GLES30.GL_RGBA8, GLES30.GL_DEPTH_COMPONENT24).withIndex()) { GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, finRb[k]); GLES30.glRenderbufferStorageMultisample(GLES20.GL_RENDERBUFFER, n, f, finW, finH); GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, DROP[k], GLES20.GL_RENDERBUFFER, finRb[k]) }
        check(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE) { "final buffer" }
        GLES20.glGenTextures(1, finTex, 0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, finTex[0]); GLES30.glTexStorage2D(GLES20.GL_TEXTURE_2D, 1, GLES30.GL_RGBA8, finW, finH); params(GLES20.GL_LINEAR, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fin[1]); GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, finTex[0], 0)
    }
    /** L'image finale va à l'écran. */
    private fun show() {
        GLES20.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fin[0]); GLES20.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fin[1]); GLES30.glBlitFramebuffer(0, 0, finW, finH, 0, 0, finW, finH, GLES20.GL_COLOR_BUFFER_BIT, GLES20.GL_NEAREST)
        GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, DROP, 0); GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); GLES20.glViewport(0, 0, viewW, viewH)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDisable(GLES20.GL_BLEND); copy.use(); bindTex(0, finTex[0]); GLES20.glUniform1i(copy.u("uImage"), 0); full()
    }

    // ------------------------------------------------------------------ une image
    private var last = 0L; private var front = 0f; private var frontV = 0f; private var powerNow = 0f; private var focusNow = 0f
    private var sharp = 1f; private var sum = 0f; private var cnt = 0
    private val proj = FloatArray(16); private val view = FloatArray(16); private val vp = FloatArray(16); private val m = FloatArray(16); private val table = FloatArray(16); private val cvp = FloatArray(16)
    private val sh = FloatArray(2); private val pt = FloatArray(2)

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); GLES20.glViewport(0, 0, viewW, viewH)
        if (built && !failed && loadedFor != gen) queue()
        val busy = try { !failed && built && loader.step() } catch (t: Throwable) { Log.e(TAG, "gl", t); failed = true; false }
        if (failed || !built || busy) { GLES20.glClearColor(0.10f, 0.12f, 0.26f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT); last = 0L; return }
        val now = FramePacer.glTime(); val t = stage.gl(); val gap = if (last == 0L) 0f else (now - last) / 1e9f; val dt = if (last == 0L) 0.016f else gap.coerceIn(0f, 0.05f); last = now
        if (frames > 60 && gap in 0.001f..0.25f && !FramePacer.calm) { sum += gap; if (++cnt == 90) { val a = sum / 90f * 1000f; if (a > 21f && sharp > 0.6f) sharp *= 0.86f; Log.i(TAG, "pace %.1f ms, %dx%d".format(java.util.Locale.ROOT, a, bw, bh)); sum = 0f; cnt = 0 } }
        try {
            val upright = stage.turn % 180 == 0; val tw = if (upright) viewW else viewH; val th = if (upright) viewH else viewW
            val w = max(1, (tw * sharp).toInt()); val h = max(1, (th * DuelStage.SPAN * sharp).toInt()); if (w != bw || h != bh) buffers(w, h); finalBuffer()
            // la frontière : un ressort, elle dépasse un peu puis revient
            val goal = stage.lead * DuelStage.REACH; frontV += ((goal - front) * 60f - frontV * 8.5f) * dt; front += frontV * dt
            powerNow += (stage.power - powerNow) * min(1f, dt * 5f); focusNow += (stage.focus - focusNow) * min(1f, dt * 4f)
            for (i in 0..7) GLES20.glDisableVertexAttribArray(i)
            for (k in 0..1) half(k, t)
            assemble(t)
            GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
            Matrix.setIdentityM(table, 0); val a = -stage.turn * PI.toFloat() / 180f; val c = cos(a); val s = sin(a)
            // points de la table -> fenêtre
            val sx = 2f / stage.w; val sy = -2f / stage.h; table[0] = c * sx; table[1] = s * sx; table[4] = -s * sy; table[5] = c * sy; table[12] = -c - s; table[13] = -s + c; table[10] = -0.0004f / stage.dp
            behind(t); for (k in 0..1) champion(k, t); before(t, dt); show()
            if (frames < 100000) frames++
        } catch (e: Throwable) { Log.e(TAG, "frame", e); failed = true }
    }

    /** Un monde, dans son image, vu par son joueur. */
    private fun half(k: Int, t: Float) {
        val l = lands[k]; val night = k == 1
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, ms[0]); GLES20.glViewport(0, 0, bw, bh); GLES20.glDisable(GLES20.GL_BLEND); GLES20.glDepthMask(true); GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT or GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST); skyP.use(); GLES20.glUniform1f(skyP.u("uNight"), if (night) 1f else 0f); GLES20.glUniform1f(skyP.u("uTime"), t); GLES20.glUniform1f(skyP.u("uAspect"), bw.toFloat() / bh); bindTex(0, tNoise); GLES20.glUniform1i(skyP.u("uNoise"), 0); full()
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        // l'oeil au ras des fleurs ; une image étroite recule un peu pour garder les deux lisières
        val aspect = bw.toFloat() / bh; val back = 9.0f + 3.2f * (0.86f - aspect).coerceIn(0f, 0.4f); val dx = 0.22f * sin(t * 0.13f)
        Matrix.perspectiveM(proj, 0, 40f, aspect, 0.4f, 60f); Matrix.setLookAtM(view, 0, dx, 3.1f, back, dx * 0.4f, 1.72f, -4f, 0f, 1f, 0f); Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        val p = world; p.use(); for (i in 0..3) GLES20.glEnableVertexAttribArray(i)
        GLES20.glUniformMatrix4fv(p.u("uVP"), 1, false, vp, 0); GLES20.glUniformMatrix4fv(p.u("uShadowVP"), 1, false, sVP[k], 0); GLES20.glUniform3f(p.u("uEye"), dx, 3.1f, back)
        light(p, l); GLES20.glUniform3fv(p.u("uFog"), 1, l.fog, 0); GLES20.glUniform2f(p.u("uFogK"), 0.040f, 12f); GLES20.glUniform1f(p.u("uTime"), t); GLES20.glUniform1f(p.u("uActor"), 0f); GLES20.glUniform1f(p.u("uSway"), 1f); GLES20.glUniform4f(p.u("uTint"), 1f, 1f, 1f, 1f)
        GLES20.glUniform4fv(p.u("uLampPos"), 4, l.lampPos, 0); val flick = 0.94f + 0.06f * sin(t * 5.1f) * sin(t * 2.3f); for (i in 0 until 12) lampNow[i] = l.lampCol[i] * flick; GLES20.glUniform3fv(p.u("uLampCol"), 4, lampNow, 0)
        val g = stage.gust(k, t); if (g in 0f..1.6f) GLES20.glUniform2f(p.u("uGust"), 2.4f * exp(-g * 1.2f), -12f + g * 20f) else GLES20.glUniform2f(p.u("uGust"), 0f, 0f)
        bindTex(0, shTex[k]); GLES20.glUniform1i(p.u("uShadow"), 0); GLES20.glUniform1f(p.u("uShadowPx"), 1f / SHADOW); bindTex(1, tNoise); GLES20.glUniform1i(p.u("uNoise"), 1)
        fun put(mesh: SMesh, mat: FloatArray) { GLES20.glUniformMatrix4fv(p.u("uModel"), 1, false, mat, 0); mesh.bind(gen); mesh.draw() }
        for (x in l.solid) put(x, IDENT); for (x in l.grass) put(x, IDENT)
        if (night) put(l.vane, IDENT) else { Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, l.vaneAt[0], l.vaneAt[1], l.vaneAt[2]); Matrix.rotateM(m, 0, -14f, 0f, 1f, 0f); Matrix.rotateM(m, 0, -t * 22f - 90f * (if (g in 0f..3f) 1f - exp(-g * 2.2f) else if (g >= 3f) 1f else 0f), 0f, 0f, 1f); put(l.vane, m) }
        // le ballon (la nuit, une lanterne volante) et les nuages passent au ras de l'autre ciel
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, if (night) 0.4f + 1.5f * sin(t * 0.05f) else -0.9f + 1.6f * sin(t * 0.045f + 1f), 3.95f + 0.12f * sin(t * 0.6f), -7.5f); Matrix.rotateM(m, 0, 5f * sin(t * 0.7f), 0f, 0f, 1f); Matrix.scaleM(m, 0, 0.95f, 0.95f, 0.95f); put(l.balloon, m)
        for ((i, x) in l.clouds.withIndex()) { val span = 15f; val at = ((i * span / 4f + t * (0.10f + 0.02f * i) + 60f) % span) - span / 2f; Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, if (night) -at else at, 5.6f + 0.85f * (i % 2) + 0.05f * sin(t * 0.5f + i), -9.5f - 0.8f * i); Matrix.scaleM(m, 0, 1.15f, 1.0f, 1f); put(x, m) }
        GLES20.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, ms[0]); GLES20.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fbo[k]); GLES30.glBlitFramebuffer(0, 0, bw, bh, 0, 0, bw, bh, GLES20.GL_COLOR_BUFFER_BIT, GLES20.GL_NEAREST)
        GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, DROP, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[k]); GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
    }
    private val lampNow = FloatArray(12)
    private fun light(p: Prog, l: DuelLand) {
        GLES20.glUniform3fv(p.u("uKeyDir"), 1, l.keyDir, 0); GLES20.glUniform3fv(p.u("uKeyCol"), 1, l.keyCol, 0); GLES20.glUniform3fv(p.u("uSky"), 1, l.sky, 0); GLES20.glUniform3fv(p.u("uGround"), 1, l.ground, 0); GLES20.glUniform1f(p.u("uExpo"), if (l.night) 0.86f else 0.60f)
    }
    private fun bindTex(unit: Int, id: Int) { GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id) }
    private fun full() {
        for (i in 1..3) GLES20.glDisableVertexAttribArray(i); GLES20.glEnableVertexAttribArray(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad); GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 8, 0); GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
    }

    private fun assemble(t: Float) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fin[0]); GLES20.glViewport(0, 0, viewW, viewH); GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        val p = mix; p.use(); val w = stage.w; val h = stage.h; val dp = stage.dp
        // fenêtre -> table : l'inverse du tour du dessin
        val a = stage.turn * PI.toFloat() / 180f; GLES20.glUniform4f(p.u("uTurn"), cos(a), -sin(a), sin(a), cos(a))
        bindTex(0, tex[SUN]); bindTex(1, tex[MOON]); bindTex(2, tNoise); GLES20.glUniform1i(p.u("uSun"), 0); GLES20.glUniform1i(p.u("uMoon"), 1); GLES20.glUniform1i(p.u("uNoise"), 2)
        GLES20.glUniform2f(p.u("uSize"), w, h); GLES20.glUniform1f(p.u("uDp"), dp); GLES20.glUniform1f(p.u("uSpan"), DuelStage.SPAN); GLES20.glUniform1f(p.u("uTime"), t)
        GLES20.glUniform1f(p.u("uFront"), 0.5f - front); GLES20.glUniform1f(p.u("uPower"), powerNow); GLES20.glUniform1f(p.u("uSoft"), focusNow); GLES20.glUniform1f(p.u("uGold"), if (stage.golden) 0.75f else 0f)
        val from = stage.waveFrom; val q = t - stage.waveAt
        if (from >= 0 && q in 0f..1.4f) {
            val reach = (h * 0.62f) / dp; val r = 26f + reach * 1.25f * (1f - exp(-q * 2.6f)); val f = sstep(0f, 0.05f, q) * (1f - sstep(0.35f, 1.0f, q)); val c = if (from == SUN) DuelStage.SUN_COLOR else DuelStage.MOON_COLOR
            GLES20.glUniform4f(p.u("uWave"), stage.ax[from] / dp, stage.ay[from] / dp, r, f); GLES20.glUniform4f(p.u("uHit"), c[0], c[1], c[2], if (from == SUN) 1f else -1f)
        } else { GLES20.glUniform4f(p.u("uWave"), 0f, 0f, 0f, 0f); GLES20.glUniform4f(p.u("uHit"), 1f, 1f, 1f, 1f) }
        stage.shake(SUN, t, sh); GLES20.glUniform2f(p.u("uShakeS"), -sh[0] / w, -sh[1] / h); stage.shake(MOON, t, sh); GLES20.glUniform2f(p.u("uShakeM"), -sh[0] / w, -sh[1] / h)
        full()
    }

    // ------------------------------------------------------------------ les champions
    private val base = FloatArray(16); private val part = FloatArray(16)
    private fun champion(k: Int, t: Float) {
        val r = stage.ar[k]; if (r <= 1f) return
        val p = world; val l = lands[k]; p.use(); for (i in 0..3) GLES20.glEnableVertexAttribArray(i); GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(true); GLES20.glDisable(GLES20.GL_BLEND)
        val mood = stage.mood[k]; val at = t - stage.moodAt[k]; stage.shake(k, t, sh)
        val on = min(1f, frames / 24f); val pop = 1f - (1f - on) * (1f - on)
        // posture : respiration, élan, recul, sauts de joie
        var lift = 0.05f * sin(t * 1.7f + k * 2f); var tilt = 3f * sin(t * 1.1f + k); var turnY = 9f * sin(t * 0.6f + k * 1.4f); var sx = 1f + 0.012f * sin(t * 1.7f + k * 2f + 1.5f); var sy = 2f - sx; var arms = 0.15f + 0.08f * sin(t * 1.7f + k); var nod = 0f
        when (mood) {
            DuelMood.SEND -> if (at in 0f..1.1f) { val a = at / 0.12f; if (a < 1f) { sy = 1f - 0.16f * sin(a * PI.toFloat() / 2f); sx = 2f - sy } else { val b = at - 0.12f; lift += 0.75f * sin((b / 0.55f).coerceAtMost(1f) * PI.toFloat()); val e = 0.20f * exp(-b * 6f) * cos(b * 24f); sy = 1f + e; sx = 1f - e * 0.7f; arms = 1f - sstep(0.6f, 1f, b) * 0.85f; tilt = 0f; nod = -8f } }
            DuelMood.HIT -> if (at in 0f..1.1f) { val e = exp(-at * 4.2f); lift -= 0.35f * e * sin(min(1f, at * 9f) * PI.toFloat() * 0.5f); tilt = 24f * e * sin(at * 21f); val q = 0.16f * exp(-at * 5f) * cos(at * 27f); sy = 1f - q; sx = 1f + q; arms = 0.75f * e; nod = 10f * e }
            DuelMood.READY -> { arms = 0.9f; lift += 0.10f * abs(sin(at * 5f)); tilt = 5f * sin(at * 5f) }
            DuelMood.JOY -> { val b = (at * 1.35f) % 1f; lift += 0.55f * sin(b * PI.toFloat()); val e = 0.10f * exp(-b * 9f); sy = 1f - e + 0.04f * sin(b * PI.toFloat()); sx = 1f + e; arms = 1f; tilt = 7f * sin(at * 4.2f) }
            DuelMood.CHEER -> { lift += 0.12f * abs(sin(at * 3.6f)); arms = 0.62f + 0.38f * sin(at * 7.2f); tilt = 6f * sin(at * 3.6f) }
            else -> {}
        }
        // table (y vers le bas) -> repère du champion (y vers le haut) ; celui de la lune est tête en bas
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, stage.ax[k] + sh[0] * 0.8f, stage.ay[k] + sh[1] * 0.8f, 0f); if (k == MOON) Matrix.rotateM(m, 0, 180f, 0f, 0f, 1f); Matrix.scaleM(m, 0, r * pop, -r * pop, r); Matrix.multiplyMM(cvp, 0, table, 0, m, 0)
        GLES20.glUniformMatrix4fv(p.u("uVP"), 1, false, cvp, 0); GLES20.glUniformMatrix4fv(p.u("uShadowVP"), 1, false, IDENT, 0); GLES20.glUniform1f(p.u("uTime"), t); GLES20.glUniform1f(p.u("uSway"), 0f); GLES20.glUniform1f(p.u("uActor"), 1f); GLES20.glUniform2f(p.u("uGust"), 0f, 0f)
        light(p, l); if (k == MOON) { GLES20.glUniform3f(p.u("uKeyCol"), 1.55f, 1.55f, 2.0f); GLES20.glUniform3f(p.u("uSky"), 0.62f, 0.62f, 1.0f); GLES20.glUniform3f(p.u("uGround"), 0.34f, 0.30f, 0.52f) } else GLES20.glUniform3f(p.u("uGround"), 0.52f, 0.40f, 0.30f)
        for (i in 0 until 16) zero[i] = 0f; GLES20.glUniform4fv(p.u("uLampPos"), 4, zero, 0); bindTex(0, shTex[k]); GLES20.glUniform1i(p.u("uShadow"), 0); bindTex(1, tNoise); GLES20.glUniform1i(p.u("uNoise"), 1); GLES20.glUniform4f(p.u("uTint"), 1f, 1f, 1f, 1f)
        fun put(mesh: SMesh, mat: FloatArray) { GLES20.glUniformMatrix4fv(p.u("uModel"), 1, false, mat, 0); mesh.bind(gen); mesh.draw() }
        val c = cast
        Matrix.setIdentityM(base, 0); Matrix.translateM(base, 0, 0f, 0.03f * sin(t * 1.1f + k), 0.62f); put(if (k == SUN) c.sunSeat else c.moonSeat, base)
        Matrix.setIdentityM(base, 0); Matrix.translateM(base, 0, 0f, lift - 0.72f, 0f); Matrix.rotateM(base, 0, tilt, 0f, 0f, 1f); Matrix.scaleM(base, 0, sx, sy, 1f); Matrix.translateM(base, 0, 0f, 0.72f, 0f)
        if (k == SUN) { Matrix.setIdentityM(part, 0); System.arraycopy(base, 0, part, 0, 16); Matrix.rotateM(part, 0, t * 9f + if (mood == DuelMood.SEND) 110f * (1f - exp(-max(0f, at) * 3f)) else 0f, 0f, 0f, 1f); val q = 1f + 0.03f * sin(t * 2.6f) + if (mood == DuelMood.SEND) 0.22f * exp(-max(0f, at - 0.1f) * 4f) else 0f; Matrix.scaleM(part, 0, q, q, 1f); put(c.rays, part) }
        Matrix.rotateM(base, 0, turnY, 0f, 1f, 0f); Matrix.rotateM(base, 0, nod, 1f, 0f, 0f)
        put(if (k == SUN) c.sun else c.moon, base); if (k == MOON) put(c.cap, base)
        // mains : elles pendent de chaque côté, se lèvent, applaudissent
        for (s in intArrayOf(-1, 1)) { val a = arms.coerceIn(0f, 1f); System.arraycopy(base, 0, part, 0, 16)
            val clap = if (mood == DuelMood.CHEER) 0.5f + 0.5f * sin(at * 7.2f) else 0f; val hx = if (mood == DuelMood.CHEER) 0.30f + 0.34f * clap else 1.02f + 0.06f * a; val hy = if (mood == DuelMood.CHEER) -0.52f else -0.36f + 0.92f * a; val hz = if (mood == DuelMood.CHEER) 0.92f else 0.36f
            Matrix.translateM(part, 0, s * hx, hy, hz); Matrix.rotateM(part, 0, s * -(10f + 26f * a), 0f, 0f, 1f); Matrix.scaleM(part, 0, s.toFloat(), 1f, 1f); put(if (k == SUN) c.sunHand else c.moonHand, part) }
        // visage
        val hurt = mood == DuelMood.HIT && at in 0f..0.75f; val glad = mood == DuelMood.JOY || mood == DuelMood.READY || (mood == DuelMood.CHEER && at % 2.4f < 1.7f) || (mood == DuelMood.SEND && at in 0.1f..1.0f)
        val blinkT = (t * 0.31f + k * 0.47f) % 1f; val blink = if (blinkT > 0.965f) 0.12f else 1f; val talk = stage.talker == k; val lookX = 0.03f * sin(t * 0.8f + k); val lookY = if (stage.talker == 1 - k) 0.03f else 0.0f
        val ey = 0.14f; val ex = 0.33f
        for (s in intArrayOf(-1, 1)) { System.arraycopy(base, 0, part, 0, 16); Matrix.translateM(part, 0, s * ex + lookX, ey + lookY, c.surf(ex, ey) + 0.01f); Matrix.rotateM(part, 0, s * 20f, 0f, 1f, 0f); Matrix.rotateM(part, 0, -8f, 1f, 0f, 0f)
            when { hurt -> { Matrix.scaleM(part, 0, -s.toFloat(), 1f, 1f); put(c.squeeze, part) }; glad -> put(c.joy, part); else -> { Matrix.scaleM(part, 0, 1f, blink, 1f); put(c.eye, part) } } }
        if (!glad) for (s in intArrayOf(-1, 1)) { val by = ey + 0.30f + (if (talk) 0.035f * abs(sin(t * 6f)) else 0f) + if (hurt) 0.03f else 0f; System.arraycopy(base, 0, part, 0, 16); Matrix.translateM(part, 0, s * ex + lookX, by, c.surf(ex, by) + 0.02f); Matrix.rotateM(part, 0, s * (if (hurt) -20f else -6f), 0f, 0f, 1f); Matrix.rotateM(part, 0, s * 20f, 0f, 1f, 0f); Matrix.rotateM(part, 0, -22f, 1f, 0f, 0f); put(c.brow, part) }
        val my = -0.24f; System.arraycopy(base, 0, part, 0, 16); Matrix.translateM(part, 0, 0f, my, c.surf(0f, my) + 0.015f); Matrix.rotateM(part, 0, 12f, 1f, 0f, 0f)
        when { hurt -> put(c.ooh, part); glad -> put(c.open, part); talk -> { val o = 0.35f + 0.65f * abs(sin(t * 11f) * 0.6f + sin(t * 7.3f) * 0.4f); Matrix.scaleM(part, 0, 0.72f, o, 1f); put(c.open, part) }; else -> put(c.smile, part) }
        // la récompense : la coupe d'or au-dessus de la tête, la médaille à côté
        val pz = stage.prize[k]; if (pz != 0) { val e = 1f - exp(-max(0f, at - 0.25f) * 7f) * cos(max(0f, at - 0.25f) * 16f); if (at > 0.25f) { Matrix.setIdentityM(part, 0)
            if (pz == 1) { Matrix.translateM(part, 0, 0f, lift + 1.98f, 0.55f); Matrix.rotateM(part, 0, 18f * sin(t * 1.3f), 0f, 1f, 0f); Matrix.rotateM(part, 0, tilt * 0.7f, 0f, 0f, 1f); Matrix.scaleM(part, 0, 0.98f * e, 0.98f * e, 0.98f * e); put(c.cup, part) }
            else { Matrix.translateM(part, 0, 1.75f, lift * 0.6f + 0.35f, 0.6f); Matrix.rotateM(part, 0, 7f * sin(t * 1.9f), 0f, 0f, 1f); Matrix.rotateM(part, 0, 24f * sin(t * 1.1f), 0f, 1f, 0f); Matrix.scaleM(part, 0, 0.95f * e, 0.95f * e, 0.95f * e); put(c.medal, part) } } }
    }
    private val zero = FloatArray(16)

    // ------------------------------------------------------------------ devant : lucioles, vague, éclats, bulles
    private class Bit { var x = 0f; var y = 0f; var vx = 0f; var vy = 0f; var a = 0f; var life = 0f; var s = 0f; var rot = 0f; var spin = 0f; var kind = 0; var r = 1f; var g = 1f; var b = 1f; var down = 1f; var seed = 0f }
    private val bits = Array(520) { Bit() }; private var nextBit = 0; private val rng = Random(9)
    private fun rnd(a: Float, b: Float) = a + rng.nextFloat() * (b - a)
    private fun bit(kind: Int, x: Float, y: Float, vx: Float, vy: Float, life: Float, s: Float, r: Float, g: Float, b: Float, down: Float) {
        val q = bits[nextBit]; nextBit = (nextBit + 1) % bits.size
        q.kind = kind; q.x = x; q.y = y; q.vx = vx; q.vy = vy; q.a = life; q.life = life; q.s = s; q.r = r; q.g = g; q.b = b; q.down = down; q.rot = rnd(0f, 6.28f); q.spin = rnd(-6f, 6f); q.seed = rnd(0f, 1f)
    }
    private fun fxBegin(t: Float) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(false); GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        fx.use(); for (i in 0..3) GLES20.glEnableVertexAttribArray(i); GLES20.glUniformMatrix4fv(fx.u("uC"), 1, false, table, 0); GLES20.glUniform1f(fx.u("uTime"), t); bindTex(0, tNoise); GLES20.glUniform1i(fx.u("uNoise"), 0)
    }
    /** Sous les champions : lucioles et graines qui flottent, étincelles de la ligne, ombre douce de leur nuage. */
    private fun behind(t: Float) {
        fxBegin(t); val dp = stage.dp; val w = stage.w; val h = stage.h
        for (k in 0..1) for (i in 0 until 14) { val u = SN.hash(i, k, 3); val v = SN.hash(i, k, 4); val x = w * ((u + 0.03f * sin(t * (0.3f + 0.2f * v) + i)) % 1f); val y = 26f * dp + (h / 2f - 60f * dp) * ((v + 0.02f * sin(t * 0.5f + i * 2f) + if (k == 0) 1f - (t * 0.012f * (0.6f + u)) % 1f else 0f) % 1f)
            stage.toTable(k, x, y, pt); if (k == 1) { val a = (0.5f + 0.5f * sin(t * (1.1f + u) + i * 2.4f)); cards.add(pt[0], pt[1], 9f * dp, 9f * dp, 0f, 0.80f, 0.95f, 0.45f, 0.75f * a * a, 0f); cards.add(pt[0], pt[1], 2.4f * dp, 2.4f * dp, 0f, 1f, 1f, 0.8f, a, 0f) } else cards.add(pt[0], pt[1], 2.6f * dp, 2.6f * dp, 0f, 1f, 0.96f, 0.84f, 0.55f, 0f) }
        val y0 = h * (0.5f - front); val n = 10 + (22 * powerNow).toInt()
        for (i in 0 until n) { val u = SN.hash(i, 7, 5); val p = (t * (0.25f + 0.35f * SN.hash(i, 8, 5)) + u) % 1f; val x = w * ((SN.hash(i, 9, 5) + t * 0.02f * (if (i % 2 == 0) 1f else -1f) + 2f) % 1f); val dir = if (i % 2 == 0) 1f else -1f; val a = sin(p * PI.toFloat()); val sun = dir > 0f
            cards.add(x, y0 + dir * (4f + 44f * p) * dp, (3.2f + 3f * u) * dp * a, (3.2f + 3f * u) * dp * a, 0f, if (sun) 1f else 0.6f, if (sun) 0.82f else 0.84f, if (sun) 0.45f else 1f, 0.9f * a, 1f) }
        cards.flush(gen)
    }
    private fun before(t: Float, dt: Float) {
        val dp = stage.dp; val h = stage.h; val w = stage.w
        while (true) { val b = stage.bursts.poll() ?: break; explode(b, dp) }
        fxBegin(t)
        // bulles
        for (k in 0..1) { stage.shake(k, t, sh); for (b in stage.bubbles[k]) { val s = b.size(t); if (s <= 0f) continue; stage.toTable(k, b.x + b.dx(t), b.y + b.dy(t), pt); val rot = if (k == MOON) 0f else PI.toFloat()
            val x = pt[0] + sh[0]; val y = pt[1] + sh[1]; val dn = if (k == SUN) 1f else -1f; cards.add(x, y + dn * b.r * 0.22f, b.r * 1.16f * s, b.r * 1.10f * s, 0f, 0.10f, 0.10f, 0.22f, 0.20f, 5f)
            // (le reflet reste en haut à gauche pour chaque joueur : la case est posée dans son sens)
            val e = b.r * s; cards.add(x, y, -e, e, rot, b.red, b.green, b.blue, if (b.burst != DuelBubble.NONE) 0.6f else 1f, 3f, b.seed) } }
        // traînée de la vague : des étincelles filent vers l'autre camp
        val q = t - stage.waveAt; val from = stage.waveFrom
        if (from >= 0 && q in 0f..0.35f && dt > 0f) { val c = if (from == SUN) DuelStage.SUN_COLOR else DuelStage.MOON_COLOR; val dir = if (from == SUN) -1f else 1f; for (i in 0 until 5) { val a = rnd(-1.15f, 1.15f); val v = rnd(420f, 900f) * dp; bit(1, stage.ax[from] + sin(a) * stage.ar[from], stage.ay[from] + dir * cos(a) * stage.ar[from], sin(a) * v, dir * cos(a) * v, rnd(0.35f, 0.7f), rnd(7f, 15f) * dp, 0.5f + 0.5f * c[0], 0.5f + 0.5f * c[1], 0.5f + 0.5f * c[2], 0f) } }
        for (b in bits) { if (b.a <= 0f) continue; b.a -= dt; if (b.a <= 0f) continue
            val drag = if (b.kind == 2) 1.9f else 2.6f; b.vx *= exp(-drag * dt); b.vy = b.vy * exp(-drag * dt) + b.down * (if (b.kind == 2) 520f else 900f) * dp * dt; b.x += b.vx * dt + if (b.kind == 2) sin(t * 3f + b.seed * 9f) * 14f * dp * dt else 0f; b.y += b.vy * dt; b.rot += b.spin * dt
            if (b.x < -60f * dp || b.x > w + 60f * dp || b.y < -60f * dp || b.y > h + 60f * dp) { b.a = 0f; continue }
            val u = b.a / b.life; val f = min(1f, u * 3.2f); if (b.kind == 2) { val flip = abs(sin(t * (3f + 4f * b.seed) + b.seed * 7f)) * 0.85f + 0.15f; cards.add(b.x, b.y, b.s, b.s * 0.62f * flip, b.rot, b.r, b.g, b.b, f, 2f, b.seed) } else cards.add(b.x, b.y, b.s * (0.4f + 0.6f * u), b.s * (0.4f + 0.6f * u), if (b.kind == 1) b.rot * 0.2f else b.rot, b.r, b.g, b.b, f, b.kind.toFloat(), b.seed) }
        cards.flush(gen); GLES20.glDepthMask(true); GLES20.glDisable(GLES20.GL_BLEND)
    }
    private fun explode(b: DuelStage.Burst, dp: Float) {
        val down = if (b.side == SUN) 1f else -1f
        when (b.kind) {
            0 -> { for (i in 0 until 16) { val a = i * 0.3927f + rnd(-0.15f, 0.15f); val v = rnd(140f, 330f) * dp; bit(4, b.x + cos(a) * b.r * 0.86f, b.y + sin(a) * b.r * 0.86f, cos(a) * v, sin(a) * v, rnd(0.30f, 0.60f), rnd(2.6f, 6.0f) * dp, b.red, b.green, b.blue, down * 0.8f) }; for (i in 0 until 6) { val a = rnd(0f, 6.28f); val v = rnd(60f, 260f) * dp; bit(1, b.x, b.y, cos(a) * v, sin(a) * v, rnd(0.3f, 0.6f), rnd(8f, 15f) * dp, 1f, 1f, 1f, 0f) } }
            1 -> for (i in 0 until 22) { val a = rnd(0f, 6.28f); val v = rnd(160f, 520f) * dp; if (i % 2 == 0) bit(1, b.x + cos(a) * b.r * 0.7f, b.y + sin(a) * b.r * 0.7f, cos(a) * v, sin(a) * v, rnd(0.35f, 0.75f), rnd(8f, 17f) * dp, b.red, b.green, b.blue, 0f) else { val c = PAPERS[rng.nextInt(PAPERS.size)]; bit(2, b.x + cos(a) * b.r * 0.7f, b.y + sin(a) * b.r * 0.7f, cos(a) * v, sin(a) * v, rnd(0.6f, 1.1f), rnd(3.5f, 6.5f) * dp, c[0], c[1], c[2], down) } }
            2 -> for (i in 0 until 60) { val x = rnd(0f, stage.w); val up = if (i % 2 == 0) 1f else -1f; bit(if (i % 3 == 0) 2 else 1, x, b.y, rnd(-90f, 90f) * dp, up * rnd(120f, 560f) * dp, rnd(0.5f, 1.1f), rnd(6f, 14f) * dp * (if (i % 3 == 0) 0.45f else 1f), 1f, rnd(0.75f, 0.95f), rnd(0.35f, 0.8f), up * 0.4f) }
            3 -> for (i in 0 until 34) { val c = PAPERS[rng.nextInt(PAPERS.size)]; val x = rnd(0f, stage.w); bit(2, x, b.y, rnd(-150f, 150f) * dp, down * rnd(-60f, 300f) * dp, rnd(1.6f, 3.0f), rnd(4.5f, 8f) * dp, c[0], c[1], c[2], down * 0.55f) }
            else -> for (i in 0 until 12) { val a = rnd(0f, 6.28f); val v = rnd(60f, 220f) * dp; bit(1, b.x, b.y, cos(a) * v, sin(a) * v, rnd(0.3f, 0.6f), rnd(7f, 13f) * dp, 1f, 0.85f, 0.4f, 0f) }
        }
    }

    private companion object {
        var count = 0
        val IDENT = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
        val DROP = intArrayOf(GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_DEPTH_ATTACHMENT)
        val PAPERS = arrayOf(floatArrayOf(0.96f, 0.45f, 0.42f), floatArrayOf(1f, 0.76f, 0.30f), floatArrayOf(0.42f, 0.74f, 0.96f), floatArrayOf(0.55f, 0.80f, 0.48f), floatArrayOf(0.74f, 0.56f, 0.92f), floatArrayOf(1f, 0.95f, 0.84f))
    }
}
