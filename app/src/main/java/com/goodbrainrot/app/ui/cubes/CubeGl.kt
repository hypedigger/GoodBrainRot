package com.goodbrainrot.app.ui.cubes

import com.goodbrainrot.app.ui.Quality
import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import com.goodbrainrot.app.ui.ball.BallFx
import com.goodbrainrot.app.ui.ball.BallKind
import com.goodbrainrot.app.ui.ball.BallMesh
import com.goodbrainrot.app.ui.ball.BallShaders
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// « Cubidou » — rendu OpenGL ES 3.0.
//
// Une image : 1) les ombres ; 2) la scène anticrénelée : les faces visibles des cubes en deux tracés (instances), les
// toits, les objets par sorte, le ciel, puis l'eau et le verre ; 3) flou de profondeur, halo et netteté finale (les passes de
// Roulacolle). La qualité s'adapte au temps mesuré. Rien ne se calcule ici : les maillages arrivent tout prêts (CubeBaked).
// ===========================================================================
internal class CubeGlView(ctx: Context, val renderer: CubeRenderer) : PacedGlView(ctx) {
    init { setEGLContextClientVersion(3); setEGLConfigChooser(8, 8, 8, 8, 16, 0); setPreserveEGLContextOnPause(true); setRenderer(renderer); renderMode = RENDERMODE_CONTINUOUSLY }
}

internal class CubeRenderer(private val stage: CubeStage, private val avatar: String) : GLSurfaceView.Renderer {
    @Volatile var failed = false; private set
    /** Images des matières, par code de cube ([HERO] : le personnage), et photos des mondes. */
    val icons = ConcurrentHashMap<Int, Bitmap>(); @Volatile var onIcon: ((Int) -> Unit)? = null
    private val iconQueue = ConcurrentLinkedQueue<Int>()
    fun wantIcon(k: Int) { if (!icons.containsKey(k) && !iconQueue.contains(k)) iconQueue.add(k) }
    @Volatile var onPhoto: ((Int, Bitmap) -> Unit)? = null
    private class Shot(val slot: Int, val baked: CubeBaked?)
    private val shots = ConcurrentLinkedQueue<Shot>()
    /** Photographie le monde affiché. */
    fun shoot(slot: Int) { shots.add(Shot(slot, null)) }
    /** Photographie un monde qui n'est pas à l'écran (à appeler hors du fil principal). */
    fun shoot(slot: Int, w: CubeWorld) { shots.add(Shot(slot, CubeBaked(0, emptySet()).bake(w, null, 0f))) }

    private class Prog(val id: Int) {
        private val loc = HashMap<String, Int>()
        operator fun get(n: String): Int = loc.getOrPut(n) { GLES30.glGetUniformLocation(id, n) }
        fun use() = GLES30.glUseProgram(id)
        fun f1(n: String, a: Float) = GLES30.glUniform1f(this[n], a)
        fun f2(n: String, a: Float, b: Float) = GLES30.glUniform2f(this[n], a, b)
        fun f3(n: String, a: Float, b: Float, c: Float) = GLES30.glUniform3f(this[n], a, b, c)
        fun f3(n: String, a: FloatArray) = GLES30.glUniform3f(this[n], a[0], a[1], a[2])
        fun f4(n: String, a: Float, b: Float, c: Float, d: Float) = GLES30.glUniform4f(this[n], a, b, c, d)
        fun m4(n: String, a: FloatArray) = GLES30.glUniformMatrix4fv(this[n], 1, false, a, 0)
        fun i1(n: String, a: Int) = GLES30.glUniform1i(this[n], a)
    }
    private class Gpu(val vbo: Int, val ibo: Int, val count: Int)
    /** Un monde sur la carte graphique. */
    private class Land3(val faces: Int, val roofV: Int, val roofI: Int, val waterV: Int, val waterI: Int, val air: Int) { var of: CubeBaked? = null; var round = 0; var flat = 0; var glass = 0; var roof = 0; var water = 0 }

    companion object {
        const val TAG = "CubeGl"; const val INST = 12; const val MAXI = 1400; const val ICON = 256; const val HERO = 100
        private const val PI_F = PI.toFloat()
        private val SCALE = floatArrayOf(0.50f, 0.62f, 0.75f, 0.90f); private val MSAA = intArrayOf(0, 0, 2, 4); private val SHADOW = intArrayOf(1024, 1280, 1792, 2048)
        @Volatile private var goodTier = 2
        @Volatile private var warm = false; @Volatile private var warmFor = ""
        /** Prépare matières et modèles pendant que l'écran s'ouvre. */
        fun prewarm(avatar: String) { if (warmFor != avatar) warm = false; Thread({ CubeTextures.build(); CubeModels.build(avatar); warmFor = avatar; warm = true }, "cube-prewarm").apply { priority = Thread.NORM_PRIORITY - 1 }.start() }
        private val EMPTY_ROT = floatArrayOf(0f, 0f, 0f, 1f)
        private val LEAVES = intArrayOf(0x72C945, 0x8AD24C, 0x55B85C, 0xA6DB52); private val NEEDLES = intArrayOf(0x3FA05E, 0x4DB069, 0x358F62); private val PALMS = intArrayOf(0x5CC04F, 0x74CC4C)
    }

    private var viewW = 1; private var viewH = 1; private var tier = Quality.tier(goodTier)
    private lateinit var pFace: Prog; private lateinit var pGlass: Prog; private lateinit var pObj: Prog; private lateinit var pWater: Prog; private lateinit var pFaceSh: Prog; private lateinit var pObjSh: Prog; private lateinit var pMark: Prog
    private lateinit var pSpot: Prog; private lateinit var pFx: Prog; private lateinit var pSky: Prog; private lateinit var pDown: Prog; private lateinit var pBlur: Prog; private lateinit var pFinal: Prog; private lateinit var pFinalAa: Prog
    private val near = arrayOfNulls<Gpu>(CubeModels.COUNT); private val far = arrayOfNulls<Gpu>(CubeModels.COUNT); private val mini = arrayOfNulls<Gpu>(CubeModels.COUNT); private val kinds = arrayOfNulls<BallKind>(CubeModels.COUNT)
    private lateinit var fine: Gpu; private lateinit var light: Gpu; private lateinit var plain: Gpu; private lateinit var main: Land3; private lateinit var spare: Land3
    private var loaded = false; private var quad = 0; private var instVbo = 0; private var actVbo = 0; private var one = 0; private var texCol = 0; private var texBmp = 0; private var texClear = 0
    private var fboMs = 0; private var rbC = 0; private var rbD = 0; private var fboScene = 0; private var texScene = 0; private var rbD1 = 0; private var fbW = 1; private var fbH = 1
    private val fboS = IntArray(4); private val texS = IntArray(4); private var fboShadow = 0; private var texShadow = 0; private var shSize = 1024; private var fboIcon = 0; private var texIcon = 0

    private val tmp = FloatArray(MAXI * INST); private val inst = FloatArray(MAXI * INST); private val instBuf: FloatBuffer = ByteBuffer.allocateDirect(MAXI * INST * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val slot = IntArray(MAXI); private var nVis = 0; private val cnt = IntArray(CubeModels.COUNT * 3); private val start = IntArray(CubeModels.COUNT * 3); private val fillAt = IntArray(CubeModels.COUNT * 3)
    private val spots = FloatArray(400 * INST); private var nDark = 0; private val fxArr = FloatArray((BallFx.N + 60) * INST); private var nFx = 0; private val marks = FloatArray(400 * INST); private var nMark = 0
    private val sh = FloatArray(16); private val vpI = FloatArray(16); private val prI = FloatArray(16); private val viI = FloatArray(16); private val tq = FloatArray(4); private var shBias = 0.01f; private val still = CubeFaces()
    private var lastNs = 0L; private var frameNo = 0; private var slow = 0; private var quick = 0; private var ups = 0; private var sampled = 0
    @Volatile var workMs = 0f; private set
    val level get() = tier

    // ------------------------------------------------------------------ création, un petit pas par image
    private val todo = ArrayDeque<() -> Unit>(); private val swap = ArrayDeque<() -> Unit>(); private var loadNs = 0L; private var stepNs = 0L
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        failed = false; loaded = false; lastNs = 0L; fboMs = 0; fboScene = 0; fboShadow = 0; fboIcon = 0; tier = Quality.tier(goodTier); todo.clear(); swap.clear(); loadNs = System.nanoTime(); stepNs = 0L
        try {
            quad = buffer(ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().also { it.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).position(0) }, 32)
            instVbo = buffer(null, 16); actVbo = buffer(null, 16)
            one = buffer(ByteBuffer.allocateDirect(48).order(ByteOrder.nativeOrder()).asFloatBuffer().also { it.put(floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, Float.fromBits(0x3FFFFFFF), 0f, 0f, 0f)).position(0) }, 48)
            todo += { pSky = link(BallShaders.QUAD_VS, BallShaders.skyFs()) }
            todo += lit(tier >= 1)
            todo += listOf<() -> Unit>(
                { pGlass = link(CubeShaders.faceVs(), CubeShaders.glassFs()) }, { pWater = link(CubeShaders.waterVs(), CubeShaders.waterFs()) }, { pFaceSh = link(CubeShaders.faceShadowVs(), BallShaders.EMPTY_FS) }, { pObjSh = link(CubeShaders.objShadowVs(), BallShaders.EMPTY_FS) },
                { pMark = link(CubeShaders.markVs(), CubeShaders.markFs()) }, { pSpot = link(BallShaders.spotVs(), BallShaders.spotFs()) }, { pFx = link(BallShaders.fxVs(), BallShaders.fxFs()) },
                { pDown = link(BallShaders.QUAD_VS, BallShaders.downFs()) }, { pBlur = link(BallShaders.QUAD_VS, BallShaders.blurFs()) }, { pFinal = link(BallShaders.QUAD_VS, BallShaders.finalFs(false)) }, { pFinalAa = link(BallShaders.QUAD_VS, BallShaders.finalFs(true)) },
                { fine = grid(FaceGrid.fine()); light = grid(FaceGrid.light()); plain = grid(FaceGrid.flat()); main = land(); spare = land(); texClear = volume(1, 1, 1, ByteBuffer.allocateDirect(4).also { it.put(byteArrayOf(0, 0, 0, -1)).position(0) }) }
            )
        } catch (e: Throwable) { Log.e(TAG, "init", e); failed = true }
    }
    private fun lit(soft: Boolean): List<() -> Unit> = listOf({ pFace = link(CubeShaders.faceVs(), CubeShaders.faceFs(soft)) }, { pObj = link(CubeShaders.objVs(), CubeShaders.objFs(soft)) })
    private fun soften(soft: Boolean) { swap.clear(); val a = pFace; val b = pObj; swap += lit(soft); swap += { if (a !== pFace) GLES30.glDeleteProgram(a.id); if (b !== pObj) GLES30.glDeleteProgram(b.id) } }
    private fun load(): Boolean {
        if (todo.isEmpty()) {
            if (loaded) return false
            if (!warm || !CubeTextures.ready) return true
            todo += { texCol = layers(); texBmp = layers() }
            for (k in 0 until CubeTextures.LAYERS) todo += { val l = CubeTextures.layers[k]!!; layer(texCol, k, l.color); layer(texBmp, k, l.bump) }
            todo += { for (t in intArrayOf(texCol, texBmp)) { GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, t); GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D_ARRAY) } }
            val all = CubeModels.FIXED + CubeModels.parts!!
            for (c in all.indices.chunked(5)) todo += { for (k in c) { kinds[k] = all[k]; near[k] = mesh(all[k].near); far[k] = mesh(all[k].far); mini[k] = mesh(all[k].mini) } }
            todo += { loaded = true; Log.i(TAG, "loaded in ${(System.nanoTime() - loadNs) / 1_000_000} ms, longest step ${stepNs / 1_000_000} ms, ${GLES30.glGetString(GLES30.GL_RENDERER)}") }
        }
        val t0 = System.nanoTime(); do { todo.removeFirst()() } while (todo.isNotEmpty() && System.nanoTime() - t0 < 8_000_000L); stepNs = max(stepNs, System.nanoTime() - t0)
        return true
    }
    private fun compile(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s); val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) throw RuntimeException("shader: ${GLES30.glGetShaderInfoLog(s)}\n" + src.lines().mapIndexed { i, l -> "${i + 1}: $l" }.joinToString("\n").take(3400))
        return s
    }
    private fun link(vs: String, fs: String): Prog {
        val p = GLES30.glCreateProgram(); GLES30.glAttachShader(p, compile(GLES30.GL_VERTEX_SHADER, vs)); GLES30.glAttachShader(p, compile(GLES30.GL_FRAGMENT_SHADER, fs)); GLES30.glLinkProgram(p)
        val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0); if (ok[0] == 0) throw RuntimeException("link: " + GLES30.glGetProgramInfoLog(p))
        return Prog(p)
    }
    private fun buffer(d: java.nio.Buffer?, bytes: Int): Int { val id = IntArray(1); GLES30.glGenBuffers(1, id, 0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, bytes, d, GLES30.GL_STATIC_DRAW); return id[0] }
    private fun indices(d: java.nio.Buffer?, bytes: Int): Int { val id = IntArray(1); GLES30.glGenBuffers(1, id, 0); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, id[0]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, bytes, d, GLES30.GL_STATIC_DRAW); return id[0] }
    private fun grid(g: FaceGrid) = Gpu(buffer(g.data, g.data.capacity() * 4), indices(g.index, g.count * 2), g.count)
    private fun mesh(m: BallMesh): Gpu { m.data.position(0); m.index.position(0); return Gpu(buffer(m.data, m.verts * BallMesh.STRIDE), indices(m.index, m.count * 2), m.count) }
    private fun land() = Land3(buffer(null, 16), buffer(null, 16), indices(null, 16), buffer(null, 16), indices(null, 16), volume(CubeAir.W, CubeAir.HH, CubeAir.W, null))
    private fun volume(w: Int, h: Int, d: Int, b: ByteBuffer?): Int {
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, id[0]); GLES30.glTexImage3D(GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGBA8, w, h, d, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, b)
        for (p in intArrayOf(GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_TEXTURE_MAG_FILTER)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, p, GLES30.GL_LINEAR); for (p in intArrayOf(GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_TEXTURE_WRAP_R)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, p, GLES30.GL_CLAMP_TO_EDGE)
        return id[0]
    }
    private fun layers(): Int {
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, id[0]); GLES30.glTexStorage3D(GLES30.GL_TEXTURE_2D_ARRAY, 9, GLES30.GL_RGBA8, CubeTextures.T, CubeTextures.T, CubeTextures.LAYERS)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return id[0]
    }
    private fun layer(t: Int, k: Int, b: ByteBuffer) { b.position(0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, t); GLES30.glTexSubImage3D(GLES30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, k, CubeTextures.T, CubeTextures.T, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, b) }
    private fun texture(w: Int, h: Int): Int {
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0]); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        for ((a, b) in arrayOf(GLES30.GL_TEXTURE_WRAP_S to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_WRAP_T to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_MAG_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_MIN_FILTER to GLES30.GL_LINEAR)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, a, b)
        return id[0]
    }
    private fun target(tex: Int): Int { val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, id[0]); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, tex, 0); return id[0] }
    private fun renderbuffer(fmt: Int, w: Int, h: Int, samples: Int): Int { val id = IntArray(1); GLES30.glGenRenderbuffers(1, id, 0); GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, id[0]); if (samples > 0) GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, samples, fmt, w, h) else GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, fmt, w, h); return id[0] }
    private fun check(what: String) { val s = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER); if (s != GLES30.GL_FRAMEBUFFER_COMPLETE) throw RuntimeException("$what: 0x${Integer.toHexString(s)}") }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { viewW = max(1, w); viewH = max(1, h); if (!failed) try { targets() } catch (e: Throwable) { Log.e(TAG, "targets", e); failed = true } }
    private fun targets() {
        if (fboScene != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(fboScene), 0); GLES30.glDeleteTextures(1, intArrayOf(texScene), 0); GLES30.glDeleteRenderbuffers(1, intArrayOf(rbD1), 0)
            GLES30.glDeleteFramebuffers(4, fboS, 0); GLES30.glDeleteTextures(4, texS, 0); GLES30.glDeleteFramebuffers(1, intArrayOf(fboShadow), 0); GLES30.glDeleteTextures(1, intArrayOf(texShadow), 0)
            if (fboMs != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(fboMs), 0); GLES30.glDeleteRenderbuffers(2, intArrayOf(rbC, rbD), 0); fboMs = 0 }
        }
        val k = min(SCALE[tier], sqrt(2_000_000f / (viewW.toFloat() * viewH))); fbW = max(32, (viewW * k).toInt()); fbH = max(32, (viewH * k).toInt())
        texScene = texture(fbW, fbH); fboScene = target(texScene); rbD1 = renderbuffer(GLES30.GL_DEPTH_COMPONENT24, fbW, fbH, 0); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbD1); check("scene")
        if (MSAA[tier] > 0) {
            val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); fboMs = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboMs)
            rbC = renderbuffer(GLES30.GL_RGBA8, fbW, fbH, MSAA[tier]); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, rbC)
            rbD = renderbuffer(GLES30.GL_DEPTH_COMPONENT24, fbW, fbH, MSAA[tier]); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbD); check("msaa")
        }
        for (i in 0..3) { val d = if (i < 2) 4 else 12; texS[i] = texture(max(8, fbW / d), max(8, fbH / d)); fboS[i] = target(texS[i]) }
        shSize = SHADOW[tier]; val id = IntArray(1); GLES30.glGenTextures(1, id, 0); texShadow = id[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texShadow)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, shSize, shSize, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null)
        for ((a, b) in arrayOf(GLES30.GL_TEXTURE_MIN_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_MAG_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_WRAP_S to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_WRAP_T to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_COMPARE_MODE to GLES30.GL_COMPARE_REF_TO_TEXTURE, GLES30.GL_TEXTURE_COMPARE_FUNC to GLES30.GL_LEQUAL)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, a, b)
        GLES30.glGenFramebuffers(1, id, 0); fboShadow = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboShadow); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, texShadow, 0)
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0); check("shadow"); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); slow = 0; quick = 0
    }

    // ------------------------------------------------------------------ une image
    override fun onDrawFrame(gl: GL10?) {
        val now = FramePacer.glTime(); val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0.001f, 0.07f); lastNs = now
        if (failed) { blank(); return }
        try { if (load()) { blank(); return }; swap.removeFirstOrNull()?.invoke() } catch (e: Throwable) { Log.e(TAG, "load", e); failed = true; return }
        val sample = ++frameNo % 20 == 0; var t0 = 0L; if (sample) { GLES30.glFinish(); t0 = System.nanoTime() }
        try {
            stage.w = viewW.toFloat(); stage.h = viewH.toFloat(); stage.step(dt); val b = stage.baked
            repeat(2) { iconQueue.poll()?.let { k -> if (!icons.containsKey(k)) { icon(k); onIcon?.invoke(k) } } }
            if (b == null) { blank(); return }
            sync(main, b)
            shots.poll()?.let { s -> if (s.baked != null) { sync(spare, s.baked); photo(s.slot, spare, s.baked) } else if (stage.slot == s.slot) photo(s.slot, main, b) }
            scene(main, b, stage.night, true, stage.eye, stage.view, stage.proj, stage.vp, stage.sightDist); post()
        } catch (e: Throwable) { Log.e(TAG, "frame", e); failed = true }
        if (sample && stage.baked != null) { GLES30.glFinish(); adapt((System.nanoTime() - t0) / 1e6f) }
    }
    private fun blank() { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, viewW, viewH); GLES30.glColorMask(true, true, true, true); GLES30.glClearColor(0.62f, 0.84f, 0.97f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT) }
    private fun adapt(ms: Float) {
        workMs = if (workMs == 0f) ms else workMs * 0.8f + ms * 0.2f; if (++sampled % 10 == 0) Log.d(TAG, "level $tier, ${fbW}x$fbH, ${workMs} ms")
        if (ms > 13.5f) { slow++; quick = 0 } else if (ms < 6.5f) { quick++; slow = 0 } else { slow = max(0, slow - 1); quick = 0 }
        val to = if (slow >= 5 && tier > 0) tier - 1 else if (quick >= 10 && tier < 3 && ups < 2) { ups++; tier + 1 } else return
        if (!Quality.allows(to)) return
        slow = 0; quick = 0; val was = tier; tier = to; if (Quality.auto) goodTier = to; Log.i(TAG, "quality $was -> $to (${ms} ms)"); if ((was >= 1) != (to >= 1)) soften(to >= 1); targets()
    }

    private fun sync(l: Land3, b: CubeBaked) {
        if (l.of === b) return; l.of = b; val f = b.faces; val d = f.bytes(); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, l.faces); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, max(16, d.limit()), d, GLES30.GL_DYNAMIC_DRAW); l.round = f.round; l.flat = f.flat; l.glass = f.glass
        val r = b.roof; l.roof = r?.count ?: 0
        if (r != null) { r.data.position(0); r.index.position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, l.roofV); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, r.verts * BallMesh.STRIDE, r.data, GLES30.GL_DYNAMIC_DRAW); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, l.roofI); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, r.count * 2, r.index, GLES30.GL_DYNAMIC_DRAW) }
        val w = b.water; l.water = w.ni; if (w.ni > 0) { GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, l.waterV); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, w.nv * CubeWaterMesh.F * 4, w.data, GLES30.GL_DYNAMIC_DRAW); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, l.waterI); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, w.ni * 2, w.index, GLES30.GL_DYNAMIC_DRAW) }
        b.air.bytes.position(0); GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, l.air); GLES30.glTexSubImage3D(GLES30.GL_TEXTURE_3D, 0, 0, 0, 0, CubeAir.W, CubeAir.HH, CubeAir.W, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, b.air.bytes)
    }

    // ------------------------------------------------------------------ lumières
    private val sun = FloatArray(3); private val cSun = FloatArray(3); private val cSky = FloatArray(3); private val cGnd = FloatArray(3); private val cZen = FloatArray(3); private val cHor = FloatArray(3); private val cLamp = FloatArray(3); private val cGlow = FloatArray(3); private var expo = 1f; private var nightK = 0f; private var eyeK = FloatArray(3)
    private fun mixTo(o: FloatArray, a: Int, ka: Float, b: Int, kb: Float, t: Float) { for (i in 0..2) { val p = ((a shr (16 - 8 * i)) and 255) / 255f; val q = ((b shr (16 - 8 * i)) and 255) / 255f; o[i] = p * p * ka * (1f - t) + q * q * kb * t } }
    private fun mood(t: Float) {
        nightK = t; val a = 0.62f + 0.35f * t; val e = 0.82f - 0.10f * t; sun[0] = -sin(a) * cos(e); sun[1] = sin(e); sun[2] = cos(a) * cos(e)
        mixTo(cSun, 0xFFF0D2, 2.45f, 0x9FB4FF, 0.95f, t); mixTo(cSky, 0xBFE0FF, 0.86f, 0x7484E8, 0.98f, t); mixTo(cGnd, 0xE8C9A0, 0.52f, 0x5A4E90, 0.70f, t); mixTo(cZen, 0x3E9DF2, 1f, 0x161B4E, 1f, t); mixTo(cHor, 0xA9DCF8, 1f, 0x4B4A96, 1f, t); mixTo(cLamp, 0xFFC873, 0.55f, 0xFFBE72, 2.5f, t); mixTo(cGlow, 0xFFF0C8, 1f, 0xBFCBFF, 0.7f, t); expo = 1.02f
    }
    private fun lights(p: Prog, vp: FloatArray, eye: FloatArray, sight: Float, air: Int) {
        p.use(); p.f3("uSun", sun); p.f3("uSunC", cSun); p.f3("uSky", cSky); p.f3("uGnd", cGnd); p.f3("uZen", cZen); p.f3("uHor", cHor); p.f3("uEye", eye); p.f4("uFog", cHor[0], cHor[1], cHor[2], 150f); p.f4("uFocus", sight + 9f, sight + 62f, 0.62f, sight * 0.22f)
        p.f3("uLampC", cLamp); p.f1("uExpo", expo); p.f1("uShP", 1f / shSize); p.i1("uShT", 3); p.i1("uAir", 4); p.i1("uCol", 5); p.i1("uBmp", 6); p.m4("uSh", sh); p.f1("uBias", shBias); p.m4("uVP", vp); p.f1("uNight", nightK); p.f1("uFar", 0f); p.f1("uTime", stage.clock)
        GLES30.glUniform4fv(p["uShock[0]"], 3, stage.shock, 0); p.f4("uPop", 1f, 0f, 0f, 0f); p.f1("uPass", 0f); val h = stage.hero; if (h != null && live && hidden) p.f4("uWho", h.x, h.y + 0.55f, h.z, 1.05f) else p.f4("uWho", 0f, 0f, 0f, 0f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE4); GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, air); GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }
    private var live = true
    /** Quelque chose se dresse entre l'œil et le personnage : il faut le dessiner à part, transparent. */
    private var hidden = false
    /** Cherche des cubes dans le cône de vue du personnage (le même que dans le shader, un peu élargi). */
    private fun covered(h: CubeStage.Hero, e: FloatArray): Boolean {
        val w = stage.world ?: return false; val hy = h.y + 0.55f; var ax = h.x - e[0]; var ay = hy - e[1]; var az = h.z - e[2]; val al = sqrt(ax * ax + ay * ay + az * az); if (al < 0.5f) return false; ax /= al; ay /= al; az /= al
        val n = 1f / sqrt(ax * ax + az * az).coerceAtLeast(1e-3f); val rx = -az * n; val rz = ax * n; val ux = -ay * rz; val uy = az * rx * -1f + ax * rz; val uz = ay * rx; var t = al - 0.35f
        while (t > 0f) {
            val r = 1.15f * (0.5f + 0.5f * t / al)
            for (k in 0..16) {
                val q = if (k == 0) 0f else if (k <= 8) r else r * 0.5f; val a = k * PI_F / 4f; val c = cos(a) * q; val s = sin(a) * q; val y = e[1] + ay * t + uy * s; if (y < h.y + 0.08f) continue
                if (w.at(floor(e[0] + ax * t + rx * c + ux * s - CubeWorld.OX).toInt(), floor(y - CubeWorld.OY).toInt(), floor(e[2] + az * t + rz * c + uz * s - CubeWorld.OX).toInt()) != Cube.AIR) return true
            }
            t -= 0.4f
        }
        return false
    }
    /** Ce qui cache le personnage, vraiment transparent : d'abord la profondeur (on ne voit que la première face), puis la couleur. */
    private fun veils(l: Land3, g: Gpu, on: Boolean, vp: FloatArray, eye: FloatArray, sight: Float) {
        instBuf.position(0); instBuf.put(inst, 0, nVis * INST).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, max(1, nVis) * INST * 4, instBuf, GLES30.GL_STREAM_DRAW)
        GLES30.glDepthMask(true); GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        for (pass in 1..2) {
            // (la netteté se mélange en gardant la plus faible : le canal alpha ne sert pas d'opacité)
            if (pass == 1) { GLES30.glBlendEquationSeparate(GLES30.GL_FUNC_ADD, GLES30.GL_MIN); GLES30.glColorMask(false, false, false, true) } else { GLES30.glBlendEquation(GLES30.GL_FUNC_ADD); GLES30.glColorMask(true, true, true, false) }
            lights(pFace, vp, eye, sight, l.air); pFace.f1("uPass", pass.toFloat()); faces(g, l.faces, 0, l.round); faces(plain, l.faces, l.round, l.flat)
            if (on) for ((i, a) in stage.actors.withIndex()) if (a.kind != Cube.GLASS) { pFace.f4("uPop", a.pop[0], a.pop[1], a.pop[2], 0f); faces(g, actVbo, i * 6, 6) }
            lights(pObj, vp, eye, sight, l.air); pObj.f1("uPass", pass.toFloat()); roof(l); objects(false, false)
        }
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
    }

    private fun shadowBox(sight: Float, cx: Float, cy: Float, cz: Float) {
        val span0 = (sight * 0.52f + 2f).coerceIn(6.5f, 14.5f); val span = min(14.5f, 1.12f.pow(ceil(ln(span0) / ln(1.12f)))); val k = ((14.5f - span) / 8f).coerceIn(0f, 1f); val x = cx * k; val y = cy * k; val z = cz * k
        var r0 = sun[2]; var r2 = -sun[0]; val n = 1f / sqrt(r0 * r0 + r2 * r2); r0 *= n; r2 *= n; val ux = sun[1] * r2; val uy = sun[2] * r0 - sun[0] * r2; val uz = -sun[1] * r0; val texel = 2f * span / shSize
        val a = floor((x * r0 + z * r2) / texel) * texel; val b = floor((x * ux + y * uy + z * uz) / texel) * texel; val c = x * sun[0] + y * sun[1] + z * sun[2]; val zr = 30f
        sh[0] = r0 / span; sh[4] = 0f; sh[8] = r2 / span; sh[12] = -a / span; sh[1] = ux / span; sh[5] = uy / span; sh[9] = uz / span; sh[13] = -b / span
        sh[2] = -sun[0] / zr; sh[6] = -sun[1] / zr; sh[10] = -sun[2] / zr; sh[14] = c / zr; sh[3] = 0f; sh[7] = 0f; sh[11] = 0f; sh[15] = 1f; shBias = texel * 1.5f + 0.012f
    }

    // ------------------------------------------------------------------ la scène
    /** [on] : le monde de l'enfant, avec ses habitants ; sinon une simple photo. */
    private fun scene(l: Land3, b: CubeBaked, night: Float, on: Boolean, eye: FloatArray, view: FloatArray, proj: FloatArray, vp: FloatArray, sight: Float) {
        live = on; hidden = on && stage.hero?.let { covered(it, eye) } ?: false; mood(night); eyeK = eye; val look = stage.look; shadowBox(sight, look[0], look[1], look[2]); gather(b, eye, on)
        instBuf.position(0); instBuf.put(inst, 0, nVis * INST).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, max(1, nVis) * INST * 4, instBuf, GLES30.GL_STREAM_DRAW)
        if (on && stage.actors.isNotEmpty()) { still.clear(); for (a in stage.actors) still.single(CubeWorld.x(a.cell), CubeWorld.y(a.cell), CubeWorld.z(a.cell), a.kind, a.glow); val d = still.bytes(); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, actVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, d.limit(), d, GLES30.GL_STREAM_DRAW) }
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glDepthMask(true); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(GLES30.GL_BACK); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glColorMask(true, true, true, true)
        // 1) ombres
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboShadow); GLES30.glViewport(0, 0, shSize, shSize); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(1.6f, 3f)
        pFaceSh.use(); pFaceSh.m4("uSh", sh); pFaceSh.f4("uPop", 1f, 0f, 0f, 0f); faces(plain, l.faces, 0, l.round + l.flat); if (on) for ((i, a) in stage.actors.withIndex()) if (a.kind != Cube.GLASS) { pFaceSh.f4("uPop", a.pop[0], a.pop[1], a.pop[2], 0f); faces(plain, actVbo, i * 6, 6) }
        pObjSh.use(); pObjSh.m4("uSh", sh); objects(true, false); roof(l)
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        // 2) ce qui est opaque
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, if (fboMs != 0) fboMs else fboScene); GLES30.glViewport(0, 0, fbW, fbH); GLES30.glClearColor(cHor[0], cHor[1], cHor[2], 0f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texShadow); GLES30.glActiveTexture(GLES30.GL_TEXTURE5); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, texCol); GLES30.glActiveTexture(GLES30.GL_TEXTURE6); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, texBmp); GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        lights(pFace, vp, eye, sight, l.air); val g = if (tier >= 2) fine else light; faces(g, l.faces, 0, l.round); faces(plain, l.faces, l.round, l.flat)
        if (on) for ((i, a) in stage.actors.withIndex()) if (a.kind != Cube.GLASS) { pFace.f4("uPop", a.pop[0], a.pop[1], a.pop[2], 0f); faces(g, actVbo, i * 6, 6) }
        lights(pObj, vp, eye, sight, l.air); roof(l); objects(false, false); pObj.f1("uFar", 1f); objects(false, true)
        sky(view, proj, on)
        // 3) ce qui est transparent : la netteté n'est pas touchée
        GLES30.glColorMask(true, true, true, false); GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        flat(on, vp, view, false)
        if (l.water > 0) {
            // d'abord sa profondeur, puis sa couleur : une nappe derrière une autre ne s'ajoute pas
            GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_CULL_FACE); lights(pWater, vp, eye, sight, l.air); pWater.f1("uFront", if (on) stage.front else 1e4f); water(l); GLES30.glColorMask(false, false, false, false); draw(l.water); GLES30.glColorMask(true, true, true, false); draw(l.water); GLES30.glDisableVertexAttribArray(1); GLES30.glDisableVertexAttribArray(2); GLES30.glEnable(GLES30.GL_CULL_FACE)
        }
        val vit = on && stage.actors.any { it.kind == Cube.GLASS }
        if (l.glass > 0 || vit) { GLES30.glDepthMask(false); lights(pGlass, vp, eye, sight, l.air)
            // les faces du fond d'abord, puis celles de devant
            for (side in intArrayOf(GLES30.GL_FRONT, GLES30.GL_BACK)) { GLES30.glCullFace(side); pGlass.f4("uPop", 1f, 0f, 0f, 0f); faces(g, l.faces, l.round + l.flat, l.glass); if (vit) for ((i, a) in stage.actors.withIndex()) if (a.kind == Cube.GLASS) { pGlass.f4("uPop", a.pop[0], a.pop[1], a.pop[2], 0f); faces(g, actVbo, i * 6, 6) } }; GLES30.glCullFace(GLES30.GL_BACK) }
        if (hidden) { veils(l, g, on, vp, eye, sight); hidden = false }
        flat(on, vp, view, true)
        GLES30.glColorMask(true, true, true, true); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDepthMask(true)
        if (fboMs != 0) {
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboMs); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fboScene); GLES30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST)
            GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT), 0)
        } else GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, 1, intArrayOf(GLES30.GL_DEPTH_ATTACHMENT), 0)
    }
    private fun draw(n: Int) = GLES30.glDrawElements(GLES30.GL_TRIANGLES, n, GLES30.GL_UNSIGNED_SHORT, 0)

    private fun faces(g: Gpu, vbo: Int, first: Int, n: Int) {
        if (n <= 0) return; val s = CubeFaces.STRIDE; val o = first * s
        for (i in 1..3) GLES30.glDisableVertexAttribArray(i); GLES30.glDisableVertexAttribArray(7); GLES30.glEnableVertexAttribArray(0); for (i in 4..6) { GLES30.glEnableVertexAttribArray(i); GLES30.glVertexAttribDivisor(i, 1) }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo); GLES30.glVertexAttribIPointer(4, 4, GLES30.GL_UNSIGNED_BYTE, s, o); GLES30.glVertexAttribIPointer(5, 4, GLES30.GL_UNSIGNED_BYTE, s, o + 4); GLES30.glVertexAttribPointer(6, 4, GLES30.GL_UNSIGNED_BYTE, true, s, o + 8)
        GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0, n); for (i in 4..6) { GLES30.glVertexAttribDivisor(i, 0); GLES30.glDisableVertexAttribArray(i) }
    }
    private fun modelled(vbo: Int, ibo: Int, ivbo: Int, first: Int, count: Int, n: Int) {
        val s = BallMesh.STRIDE; for (i in 0..7) GLES30.glEnableVertexAttribArray(i); for (i in 4..7) GLES30.glVertexAttribDivisor(i, 1); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, s, 0); GLES30.glVertexAttribPointer(1, 4, GLES30.GL_BYTE, true, s, 12); GLES30.glVertexAttribPointer(2, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 16); GLES30.glVertexAttribPointer(3, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 20)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ivbo); val o = first * INST * 4
        GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, INST * 4, o); GLES30.glVertexAttribPointer(5, 4, GLES30.GL_FLOAT, false, INST * 4, o + 16); GLES30.glVertexAttribPointer(6, 4, GLES30.GL_UNSIGNED_BYTE, true, INST * 4, o + 32); GLES30.glVertexAttribPointer(7, 2, GLES30.GL_FLOAT, false, INST * 4, o + 36)
        GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, count, GLES30.GL_UNSIGNED_SHORT, 0, n); for (i in 4..7) GLES30.glVertexAttribDivisor(i, 0); for (i in 1..7) GLES30.glDisableVertexAttribArray(i)
    }
    private fun roof(l: Land3) { if (l.roof > 0) modelled(l.roofV, l.roofI, one, 0, l.roof, 1) }
    private fun water(l: Land3) { GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, l.waterV); for (i in 0..2) { GLES30.glEnableVertexAttribArray(i); GLES30.glVertexAttribPointer(i, 3, GLES30.GL_FLOAT, false, CubeWaterMesh.F * 4, i * 12) }; GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, l.waterI) }

    /** Repères et taches au sol ([late] faux, avant l'eau), puis particules ([late] vrai). */
    private fun flat(on: Boolean, vp: FloatArray, view: FloatArray, late: Boolean) {
        GLES30.glDepthMask(false)
        if (!late) { GLES30.glDisable(GLES30.GL_CULL_FACE); pSpot.use(); pSpot.m4("uVP", vp); pSpot.f1("uAdd", 0f); quads(spots, nDark); GLES30.glEnable(GLES30.GL_CULL_FACE); return }
        if (on) {
            pMark.use(); pMark.m4("uVP", vp); pMark.f1("uTime", stage.clock); val p = stage.plan
            if (p != null && stage.planOver == 0) {
                if (p.kind == PlanKind.MIRROR) { nMark = 0; for (f in 0..1) mark(0f, 1.75f, 0.5f, f, 0.03f, 1.75f, 1.5f, 0xBFE9FF, 0.9f, 0f); pMark.i1("uKind", 2); GLES30.glDisable(GLES30.GL_CULL_FACE); quads(marks, nMark); GLES30.glEnable(GLES30.GL_CULL_FACE) }
                nMark = 0; val w = stage.world
                if (w != null && p.kind != PlanKind.COUNT) for ((i, k) in p.cells) { val h = w.at(i); if (h == k) continue; if (h == Cube.AIR && !stage.ghosts) { if (CubeWorld.y(i) == CubeWorld.GROUND + 1) mark(stage.cx(i), stage.cy(i) - 0.98f, stage.cz(i), 2, 0.44f, 0.5f, 0.44f, 0xFFFFFF, 0.55f, 0.0004f); continue }
                    val c = tint(k); val e = if (h == Cube.AIR) 0.46f else 0.53f; for (f in 0..5) mark(stage.cx(i), stage.cy(i), stage.cz(i), f, e, e, e, c, if (h == Cube.AIR) 0.9f else 1f, 0f) }
                pMark.i1("uKind", 1); quads(marks, nMark)
            }
            nMark = 0; val i = stage.mark
            if (i >= 0) { if (stage.markFace < 0) for (f in 0..5) mark(stage.cx(i), stage.cy(i), stage.cz(i), f, 0.52f, 0.52f, 0.52f, 0xFF4D5E, 1f, 0.0002f) else mark(stage.cx(i), stage.cy(i), stage.cz(i), stage.markFace, 0.5f, 0.5f, 0.5f, 0xFFFFFF, 1f, 0.0006f) }
            val g = stage.goal; if (g[3] > 0.01f) { val s = 0.30f + 0.04f * sin(stage.clock * 6f); mark(g[0], g[1] - 0.49f, g[2], 2, s, 0.5f, s, 0xFFF3B0, g[3], 0.0008f) }
            pMark.i1("uKind", 0); quads(marks, nMark)
        }
        GLES30.glDisable(GLES30.GL_CULL_FACE); pFx.use(); pFx.m4("uVP", vp); pFx.f3("uRight", view[0], view[4], view[8]); pFx.f3("uUp", view[1], view[5], view[9]); quads(fxArr, nFx); GLES30.glEnable(GLES30.GL_CULL_FACE)
    }
    private fun tint(k: Cube) = if (k.plain) k.tint else when (k) { Cube.WOOD, Cube.DOOR -> 0xE0A566; Cube.STONE -> 0xC4CBDA; Cube.ROOF -> 0xF0593F; Cube.SAND -> 0xFFE2A2; else -> 0xFFFFFF }
    private fun mark(x: Float, y: Float, z: Float, f: Int, ex: Float, ey: Float, ez: Float, c: Int, a: Float, near: Float) {
        if (nMark >= 399) return; val o = nMark++ * INST; marks[o] = x; marks[o + 1] = y; marks[o + 2] = z; marks[o + 3] = f.toFloat(); marks[o + 4] = ex; marks[o + 5] = ey; marks[o + 6] = ez; marks[o + 7] = near; stage.fx.color(marks, o + 8, c, a)
    }
    private fun quads(src: FloatArray, n: Int) {
        if (n <= 0) return; val c = min(n, MAXI); for (i in 1..3) GLES30.glDisableVertexAttribArray(i); GLES30.glDisableVertexAttribArray(7); GLES30.glEnableVertexAttribArray(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        instBuf.position(0); instBuf.put(src, 0, c * INST).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, c * INST * 4, instBuf, GLES30.GL_STREAM_DRAW)
        for (k in 0..2) { GLES30.glEnableVertexAttribArray(4 + k); GLES30.glVertexAttribDivisor(4 + k, 1); GLES30.glVertexAttribPointer(4 + k, 4, GLES30.GL_FLOAT, false, INST * 4, k * 16) }
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, c); for (k in 4..6) { GLES30.glVertexAttribDivisor(k, 0); GLES30.glDisableVertexAttribArray(k) }
    }

    // ------------------------------------------------------------------ objets
    private fun put(kind: Int, x: Float, y: Float, z: Float, s: Float, q: FloatArray, tint: Int, wob: Float, sway: Float) {
        if (nVis >= MAXI || s <= 0.001f) return
        val k = kinds[kind]!!; val dx = eyeK[0] - x; val dy = eyeK[1] - y; val dz = eyeK[2] - z; val lod = if (k.size * s / sqrt(dx * dx + dy * dy + dz * dz) > (if (tier >= 2) 0.016f else 0.030f)) 0 else 1
        val o = nVis * INST; tmp[o] = x; tmp[o + 1] = y; tmp[o + 2] = z; tmp[o + 3] = s; for (i in 0..3) tmp[o + 4 + i] = q[i]
        tmp[o + 8] = Float.fromBits(((tint shr 16) and 255) or (tint and 0xFF00) or ((tint and 255) shl 16) or (0x3F shl 24)); tmp[o + 9] = wob; tmp[o + 10] = sway; tmp[o + 11] = 0f; val b = kind * 3 + lod; slot[nVis++] = b; cnt[b]++
    }
    private fun yaw(a: Float): FloatArray { tq[0] = 0f; tq[2] = 0f; tq[1] = sin(a / 2f); tq[3] = cos(a / 2f); return tq }
    private fun dark(x: Float, y: Float, z: Float, r: Float, a: Float) { if (nDark >= 399) return; val o = nDark++ * INST; spots[o] = x; spots[o + 1] = y + 0.014f; spots[o + 2] = z; spots[o + 3] = 1f; spots[o + 4] = r; spots[o + 5] = r; spots[o + 6] = 1f; spots[o + 7] = 0f; spots[o + 8] = 0.05f; spots[o + 9] = 0.05f; spots[o + 10] = 0.09f; spots[o + 11] = a }

    private fun gather(b: CubeBaked, eye: FloatArray, on: Boolean) {
        nVis = 0; nDark = 0; nFx = 0; cnt.fill(0); val clock = stage.clock; val w = b.world; val up = CubeWorld.N * CubeWorld.N
        for (i in b.props) {
            val k = w.at(i); if (on && stage.world?.at(i) != k) continue
            val x = stage.cx(i); val y = CubeWorld.OY + CubeWorld.y(i).toFloat(); val z = stage.cz(i); val cx = CubeWorld.x(i); val cy = CubeWorld.y(i); val cz = CubeWorld.z(i); val h = CubeWorld.hash(cx, cy, cz); val under = if (i >= up) w.at(i - up) else Cube.AIR
            // il pousse : un petit rebond, comme un ressort
            val t = if (on) clock - stage.popAt[i] else 9f; val pop = if (t > 1.2f) 1f else 1f - exp2(-t * 7f) * cos(t * 15f); val wob = if (t > 1.2f) 0f else -0.22f * exp2(-t * 5f) * sin(t * 15f)
            when (k) {
                Cube.TREE, Cube.FIR -> {
                    val room = if (cy + 1 < CubeWorld.H && w.at(i + up) != Cube.AIR) 0.52f else if (cy + 2 < CubeWorld.H && w.at(i + 2 * up) != Cube.AIR) 0.86f else 1f; val s = pop * room * (0.90f + 0.16f * h)
                    val m = if (k == Cube.FIR) CubeModels.FIR else if (under == Cube.SAND) CubeModels.PALM else CubeModels.TREE; val col = if (k == Cube.FIR) NEEDLES else if (m === CubeModels.PALM) PALMS else LEAVES
                    put(CubeModels.of(m), x, y, z, s, yaw(h * 6.28f), col[(h * 97f).toInt() % col.size], wob, 0.7f); if (under == Cube.SNOW && k == Cube.FIR) put(CubeModels.of(CubeModels.FIR_SNOW), x, y, z, s, yaw(h * 6.28f), 0xFFFFFF, wob, 0.7f); dark(x, y, z, 0.42f * s, 0.5f)
                }
                Cube.FLOWER -> put(CubeModels.of(CubeModels.FLOWER), x, y, z, pop, yaw(h * 6.28f), 0xFFFFFF, wob, 3f)
                Cube.LAMP -> { put(CubeModels.of(CubeModels.LAMP), x, y, z, pop, yaw(0.4f), 0xFFFFFF, wob, 0f); dark(x, y, z, 0.32f, 0.45f); if (nightK > 0.02f && nFx < 50) { val o = nFx++ * INST; fxArr[o] = x; fxArr[o + 1] = y + 0.6f; fxArr[o + 2] = z; fxArr[o + 3] = 1.35f + 0.06f * sin(clock * 3f + h * 9f); fxArr[o + 4] = 5f; fxArr[o + 5] = 0f; fxArr[o + 6] = 1f; fxArr[o + 7] = 0f; stage.fx.color(fxArr, o + 8, 0xFFB04A, 0.62f * nightK) } }
                Cube.FENCE -> { put(CubeModels.of(CubeModels.POST), x, y, z, pop, EMPTY_ROT, 0xFFFFFF, wob, 0f); for (f in intArrayOf(0, 1, 4, 5)) { val n = w.at(cx + CubeWorld.DX[f], cy, cz + CubeWorld.DZ[f]); if (n == Cube.FENCE || n.solid || n == Cube.DOOR) put(CubeModels.of(CubeModels.RAIL), x, y, z, pop, yaw(when (f) { 0 -> 0f; 1 -> PI_F; 4 -> -PI_F / 2f; else -> PI_F / 2f }), 0xFFFFFF, 0f, 0f) } }
                Cube.DOOR -> {
                    val side = (w.at(cx + 1, cy, cz).solid || w.at(cx - 1, cy, cz).solid) || !(w.at(cx, cy, cz + 1).solid || w.at(cx, cy, cz - 1).solid); val a = if (side) 0f else PI_F / 2f
                    put(CubeModels.of(CubeModels.FRAME), x, y, z, pop, yaw(a), 0xFFFFFF, wob, 0f); val open = if (on) stage.door[i] else 0f; val hx = x - 0.37f * cos(a) * pop; val hz = z + 0.37f * sin(a) * pop; put(CubeModels.of(CubeModels.LEAF), hx, y, hz, pop, yaw(a + 1.75f * open), 0xFFFFFF, wob, 0f)
                }
                else -> {}
            }
        }
        for (i in b.tufts) {
            if (on && stage.world?.at(i + up) != Cube.AIR) continue; val x0 = CubeWorld.x(i); val z0 = CubeWorld.z(i); val h = CubeWorld.hash(x0, 9, z0); val h2 = CubeWorld.hash(x0, 21, z0); val x = stage.cx(i) + (h - 0.5f) * 0.55f; val z = stage.cz(i) + (h2 - 0.5f) * 0.55f; val y = CubeWorld.OY + CubeWorld.y(i) + 0.985f
            val m = when (w.at(i)) { Cube.GRASS -> if (h < 0.55f) CubeModels.TUFT else if (h < 0.85f) CubeModels.DAISY else CubeModels.PEBBLE; Cube.SAND -> if (h < 0.5f) CubeModels.SHELL else CubeModels.PEBBLE; else -> CubeModels.PEBBLE }
            if (w.at(i) == Cube.SNOW && h < 0.7f) continue; val col = m.tints[(h2 * 31f).toInt() % m.tints.size]; put(CubeModels.of(m), x, y, z, 0.85f + 0.4f * h2, yaw(h * 20f), col, 0f, if (m === CubeModels.TUFT || m === CubeModels.DAISY) 6f else 0f)
        }
        if (on) {
            for (p in stage.pets) { put(CubeModels.of(com.goodbrainrot.app.ui.ball.BallKinds[CubeStage.petId(p.kind)]), p.x, p.y + p.lift, p.z, p.size, yaw(p.yaw), p.tint, p.wob, 0f); dark(p.x, p.y, p.z, 0.40f * p.size * (1f - 0.4f * p.lift), 0.5f) }
            stage.hero?.let { hero(it) }
            nFx = stage.fx.fill(fxArr, nFx, BallFx.N + 55)
        }
        // le lointain : nuages qui passent, petites îles
        val cloud = CubeModels.of(CubeModels.CLOUD); val col = if (nightK > 0.5f) 0x5C60A8 else 0xFFFFFF
        for (i in 0..8) { val a = i * 0.698f + clock * 0.006f * (1f + 0.3f * (i % 3)); val r = 34f + 11f * (i % 3); val y = floatArrayOf(-9f, 13f, -14f, 5f, -7f, 17f, -11f, 9f, -5f)[i]; put(cloud, cos(a) * r, y + 0.5f * sin(clock * 0.3f + i), sin(a) * r, 2.1f + 0.7f * (i % 3), yaw(-a + PI_F / 2f), col, 0f, 0f) }
        val isle = CubeModels.of(CubeModels.ISLET); for (i in 0..3) { val a = i * 1.571f + 0.95f; val r = 38f + 7f * (i % 2); put(isle, cos(a) * r, -3f + 5f * (i % 3) + 0.4f * sin(clock * 0.5f + i * 2f), sin(a) * r, 1.6f + 0.5f * (i % 2), yaw(i * 1.3f), 0xFFFFFF, 0f, 0f) }
        var a = 0; for (k in cnt.indices) { start[k] = a; fillAt[k] = a; a += cnt[k] }
        for (i in 0 until nVis) { val d = fillAt[slot[i]]++; System.arraycopy(tmp, i * INST, inst, d * INST, INST) }
    }
    private fun exp2(v: Float) = kotlin.math.exp(v)

    /** Le personnage : quatre morceaux, animés à la main. */
    private fun hero(h: CubeStage.Hero) {
        val s = 0.98f; val c = stage.clock; val run = h.walk; val sw = sin(h.stride * 5.2f) * run; val air = if (h.up != 0 && h.t < 1f) sin(h.t * PI_F) else 0f; val idle = (1f - run) * (1f - air); val y = h.y + s * (0.030f * kotlin.math.abs(cos(h.stride * 5.2f)) * run); val m = CubeModels.HERO; val cy = cos(h.yaw); val sy = sin(h.yaw)
        fun part(k: Int, px: Float, py: Float, pz: Float, rx: Float, rz: Float, ry: Float = 0f) {
            // yaw * pitch * roulis
            val a = (h.yaw + ry) / 2f; val b = rx / 2f; val d = rz / 2f; val sa = sin(a); val ca = cos(a); val sb = sin(b); val cb = cos(b); val sd = sin(d); val cd = cos(d)
            tq[0] = ca * sb * cd + sa * cb * sd; tq[1] = sa * cb * cd - ca * sb * sd; tq[2] = ca * cb * sd - sa * sb * cd; tq[3] = ca * cb * cd + sa * sb * sd
            put(m + k, h.x + (px * cy + pz * sy) * s, y + py * s * (1f + h.wob * 0.6f), h.z + (-px * sy + pz * cy) * s, s, tq, 0xFFFFFF, h.wob * 0.6f, 0f)
        }
        val lean = 0.10f * run; part(0, 0f, 0f, 0f, lean, 0.03f * sw)
        part(1, 0f, 0.44f + 0.006f * sin(c * 2.6f), 0.02f * run, lean * 0.4f + 0.04f * sin(c * 1.3f) * idle, 0.05f * sin(c * 0.9f) * idle - 0.03f * sw, 0.35f * sin(c * 0.6f) * idle)
        val lift = 1.9f * air; for (k in intArrayOf(-1, 1)) { part(2, k * 0.155f, 0.385f, 0f, -k * 0.85f * sw - lift, k * (0.35f + 0.5f * air + 0.05f * sin(c * 2.6f))); part(3, k * 0.078f, 0.205f + 0.05f * max(0f, k * sw), 0f, k * 0.80f * sw - 0.5f * air * (if (k > 0) 1f else -0.5f), 0f) }
        dark(h.x, stageFloor(h), h.z, 0.34f, 0.5f)
    }
    private fun stageFloor(h: CubeStage.Hero) = if (h.swim > 0.05f) -99f else h.y - (if (h.up != 0 && h.t < 1f) 0.2f else 0f)

    /** [away] : seulement le lointain, ou seulement le reste. */
    private fun objects(shadow: Boolean, away: Boolean) {
        val cl = CubeModels.of(CubeModels.CLOUD); val isl = CubeModels.of(CubeModels.ISLET)
        for (k in 0 until CubeModels.COUNT) { val b = k * 3; val all = cnt[b] + cnt[b + 1]; if (all == 0 || (k == cl || k == isl) != away) continue
            if (shadow) { val g = mini[k]!!; modelled(g.vbo, g.ibo, instVbo, start[b], g.count, all); continue }
            for (l in 0..1) { val n = cnt[b + l]; if (n == 0) continue; val g = (if (l == 0) near else far)[k]!!; modelled(g.vbo, g.ibo, instVbo, start[b + l], g.count, n) } }
    }

    private fun sky(v: FloatArray, pr: FloatArray, on: Boolean) {
        val p = pSky; p.use(); for (i in 1..7) GLES30.glDisableVertexAttribArray(i); GLES30.glEnableVertexAttribArray(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        // (l'image est décalée pour laisser la place aux boutons : le ciel aussi)
        val tx = 1f / pr[0]; val ty = 1f / pr[5]; val a = pr[8] * tx; val b = pr[9] * ty; p.f3("uFw", -v[2] + v[0] * a + v[1] * b, -v[6] + v[4] * a + v[5] * b, -v[10] + v[8] * a + v[9] * b); p.f3("uRt", v[0], v[4], v[8]); p.f3("uUp", v[1], v[5], v[9]); p.f2("uTan", tx, ty)
        p.f3("uSun", sun); p.f3("uZen", cZen); p.f3("uHor", cHor); p.f3("uGlow", cGlow); p.f1("uSpace", 0f); p.f1("uNight", nightK); p.f1("uTime", stage.clock); p.f1("uBlur", if (on) 0.25f * (1f - nightK) else 0f)
        GLES30.glDepthRangef(1f, 1f); GLES30.glDepthMask(false); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4); GLES30.glDepthMask(true); GLES30.glDepthRangef(0f, 1f)
    }

    private fun post() {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glEnableVertexAttribArray(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0); GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        val w4 = max(8, fbW / 4); val h4 = max(8, fbH / 4); val w12 = max(8, fbW / 12); val h12 = max(8, fbH / 12)
        pass(pDown, texScene, fboS[0], w4, h4, 1f / fbW, 1f / fbH); pass(pBlur, texS[0], fboS[1], w4, h4, 1.15f / w4, 0f); pass(pBlur, texS[1], fboS[0], w4, h4, 0f, 1.15f / h4)
        pass(pDown, texS[0], fboS[2], w12, h12, 0.75f / w4, 0.75f / h4); pass(pBlur, texS[2], fboS[3], w12, h12, 1.1f / w12, 0f); pass(pBlur, texS[3], fboS[2], w12, h12, 0f, 1.1f / h12)
        val p = if (fboMs != 0) pFinal else pFinalAa; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, viewW, viewH); p.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texS[0]); GLES30.glActiveTexture(GLES30.GL_TEXTURE2); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texS[2]); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texScene)
        p.i1("uTex", 0); p.i1("uSoft", 1); p.i1("uWide", 2); p.f2("uPx", 1f / fbW, 1f / fbH); p.f4("uGrade", 0.45f + 0.80f * nightK, 0.30f, 1f, 0f); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4); GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }
    private fun pass(p: Prog, tex: Int, fbo: Int, w: Int, h: Int, px: Float, py: Float) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo); GLES30.glViewport(0, 0, w, h); p.use(); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex); p.i1("uTex", 0); p.f2("uPx", px, py); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4) }

    // ------------------------------------------------------------------ photos et pictogrammes
    private fun photo(who: Int, l: Land3, b: CubeBaked) {
        val e = stage.eye.copyOf(); val lk = stage.look.copyOf(); val v = stage.view.copyOf(); val p = stage.proj.copyOf(); val vp = stage.vp.copyOf()
        stage.photoCam(fbW.toFloat() / fbH); scene(l, b, 0f, false, stage.eye, stage.view, stage.proj, stage.vp, stage.sightDist)
        e.copyInto(stage.eye); lk.copyInto(stage.look); v.copyInto(stage.view); p.copyInto(stage.proj); vp.copyInto(stage.vp)
        val w = min(fbW, fbH * 4 / 3); val h = w * 3 / 4; val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder()); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboScene); GLES30.glReadPixels((fbW - w) / 2, (fbH - h) / 2, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf); buf.position(0)
        val cb = onPhoto ?: return
        Thread({ try { for (i in 3 until w * h * 4 step 4) buf.put(i, -1); val raw = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); raw.copyPixelsFromBuffer(buf); val k = min(1f, 480f / w); cb(who, Bitmap.createBitmap(raw, 0, 0, w, h, android.graphics.Matrix().apply { postScale(k, -k) }, true)) } catch (e: Throwable) { Log.e(TAG, "photo", e) } }, "cube-photo").start()
    }

    private fun icon(key: Int) {
        if (fboIcon == 0) { texIcon = texture(ICON, ICON); fboIcon = target(texIcon); val rb = renderbuffer(GLES30.GL_DEPTH_COMPONENT24, ICON, ICON, 0); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rb); check("icon") }
        val k = Cube.of(key); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboIcon); GLES30.glViewport(0, 0, ICON, ICON); GLES30.glClearColor(0f, 0f, 0f, 0f); GLES30.glColorMask(true, true, true, true); GLES30.glDepthMask(true); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(GLES30.GL_BACK); GLES30.glDisable(GLES30.GL_BLEND)
        val hero = key == HERO; val cube = !hero && k.full; val roof = k == Cube.ROOF; val solo: List<BallKind> = when (k) { Cube.TREE -> listOf(CubeModels.TREE); Cube.FIR -> listOf(CubeModels.FIR); Cube.FLOWER -> listOf(CubeModels.FLOWER); Cube.LAMP -> listOf(CubeModels.LAMP); Cube.DOOR -> listOf(CubeModels.FRAME, CubeModels.LEAF); Cube.FENCE -> listOf(CubeModels.POST, CubeModels.RAIL); else -> emptyList() }
        val cx = if (cube || roof) 0.5f else 0f; val cy = when { hero -> 0.44f; cube -> 0.5f; roof -> 0.72f; k == Cube.TREE || k == Cube.FIR -> 0.98f; k == Cube.FLOWER -> 0.30f; k == Cube.FENCE -> 0.36f; else -> 0.48f }; val rad = when { hero -> 0.60f; cube -> 0.80f; roof -> 0.98f; k == Cube.TREE || k == Cube.FIR -> 1.04f; k == Cube.FLOWER -> 0.42f; k == Cube.FENCE -> 0.62f; else -> 0.60f }
        val d = rad / tan(12f * PI_F / 180f); val a = if (hero || k == Cube.DOOR || k == Cube.FENCE) 0.35f else 0.70f; val pi = if (cube) 0.56f else 0.30f; val e = floatArrayOf(cx + sin(a) * cos(pi) * d, cy + sin(pi) * d, cx + cos(a) * cos(pi) * d)
        Matrix.perspectiveM(prI, 0, 24f, 1f, d * 0.3f, d * 3f); Matrix.setLookAtM(viI, 0, e[0], e[1], e[2], cx, cy, cx, 0f, 1f, 0f); Matrix.multiplyMM(vpI, 0, prI, 0, viI, 0); live = false; mood(0f); eyeK = e
        shadowBox(20f, 0f, 0f, 0f); for (i in 0..15) sh[i] = 0f; sh[12] = 10f; sh[15] = 1f          // (pas d'ombre portée ici)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texShadow); GLES30.glActiveTexture(GLES30.GL_TEXTURE5); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, texCol); GLES30.glActiveTexture(GLES30.GL_TEXTURE6); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, texBmp)
        val keep = stage.shock.copyOf(); stage.shock.fill(0f)
        fun sharp(p: Prog) { p.f4("uFocus", 1e6f, 2e6f, 0f, 0f); p.f4("uFog", 0f, 0f, 0f, 1e9f) }
        if (cube) { still.clear(); still.single(10, CubeWorld.GROUND + 1, 10, k); val b = still.bytes(); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, actVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, b.limit(), b, GLES30.GL_STREAM_DRAW); val p = if (k == Cube.GLASS) pGlass else pFace; lights(p, vpI, e, d, texClear); sharp(p); faces(fine, actVbo, 0, 6) }
        else {
            lights(pObj, vpI, e, d, texClear); pObj.f1("uFar", 1f); sharp(pObj)
            if (roof) { val w = CubeWorld(Land.PLAN); w.set(10, CubeWorld.GROUND + 1, 10, Cube.ROOF); val c = com.goodbrainrot.app.ui.ball.Clay(1f); CubeRoof.one(c, w, 10, CubeWorld.GROUND + 1, 10, 14); val g = mesh(c.bake()); modelled(g.vbo, g.ibo, one, 0, g.count, 1); GLES30.glDeleteBuffers(2, intArrayOf(g.vbo, g.ibo), 0) }
            else {
                nVis = 0; cnt.fill(0)
                if (hero) { for (s in intArrayOf(-1, 1)) { q(0f, 0f, s * 0.45f); put(CubeModels.HERO + 2, s * 0.155f, 0.385f, 0f, 1f, tq, 0xFFFFFF, 0f, 0f); put(CubeModels.HERO + 3, s * 0.078f, 0.205f, 0f, 1f, EMPTY_ROT, 0xFFFFFF, 0f, 0f) }; put(CubeModels.HERO, 0f, 0f, 0f, 1f, EMPTY_ROT, 0xFFFFFF, 0f, 0f); put(CubeModels.HERO + 1, 0f, 0.44f, 0f, 1f, EMPTY_ROT, 0xFFFFFF, 0f, 0f) }
                else for (m in solo) { if (m === CubeModels.RAIL) { put(CubeModels.of(m), 0f, 0f, 0f, 1f, yaw(0f), 0xFFFFFF, 0f, 0f); put(CubeModels.of(m), 0f, 0f, 0f, 1f, yaw(PI_F), 0xFFFFFF, 0f, 0f) } else put(CubeModels.of(m), if (m === CubeModels.LEAF) -0.37f else 0f, 0f, 0f, 1f, EMPTY_ROT, if (m === CubeModels.FIR) NEEDLES[0] else LEAVES[0], 0f, 0f) }
                var s = 0; for (i in cnt.indices) { start[i] = s; fillAt[i] = s; s += cnt[i] }; for (i in 0 until nVis) { val o = fillAt[slot[i]]++; System.arraycopy(tmp, i * INST, inst, o * INST, INST) }
                instBuf.position(0); instBuf.put(inst, 0, nVis * INST).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, nVis * INST * 4, instBuf, GLES30.GL_STREAM_DRAW); objects(false, false)
            }
        }
        keep.copyInto(stage.shock); val buf = ByteBuffer.allocateDirect(ICON * ICON * 4).order(ByteOrder.nativeOrder()); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboIcon); GLES30.glReadPixels(0, 0, ICON, ICON, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf); buf.position(0)
        val raw = Bitmap.createBitmap(ICON, ICON, Bitmap.Config.ARGB_8888); raw.copyPixelsFromBuffer(buf); icons[key] = Bitmap.createBitmap(raw, 0, 0, ICON, ICON, android.graphics.Matrix().apply { postScale(0.6f, -0.6f) }, true); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }
    private fun q(rx: Float, ry: Float, rz: Float) { tq[0] = sin(rx / 2f); tq[1] = sin(ry / 2f); tq[2] = sin(rz / 2f); tq[3] = sqrt(max(0f, 1f - tq[0] * tq[0] - tq[1] * tq[1] - tq[2] * tq[2])) }
}
