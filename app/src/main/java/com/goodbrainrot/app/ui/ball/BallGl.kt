package com.goodbrainrot.app.ui.ball

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.GlLoader
import com.goodbrainrot.app.ui.PacedGlView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// La boule qui ramasse tout — rendu OpenGL ES 3.0.
//
// Une image : 1) les ombres (carte centrée sur la boule, à son échelle) ; 2) la scène, anticrénelée : un seul tracé par sorte
// d'objet, quel que soit le nombre d'exemplaires (instances), la boule, le sol, les taches au sol, le ciel, les
// particules ; 3) flou de profondeur, halo et netteté finale. La qualité s'adapte au temps de calcul mesuré.
// Aucune allocation par image.
// ===========================================================================
internal class BallGlView(ctx: Context, val renderer: BallRenderer) : PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        setPreserveEGLContextOnPause(true)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
}

internal class BallRenderer(private val stage: BallStage) : GLSurfaceView.Renderer {
    @Volatile var failed = false; private set
    /** Petites images d'objets rendues avec le jeu lui-même (pictogrammes de l'écran) : demandées par [wantIcon]. */
    val icons = ConcurrentHashMap<Int, Bitmap>()
    @Volatile var onIcon: ((Int) -> Unit)? = null
    private val iconQueue = ConcurrentLinkedQueue<Int>()
    fun wantIcon(kind: Int) { if (!icons.containsKey(kind) && !iconQueue.contains(kind)) iconQueue.add(kind) }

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

    companion object {
        const val TAG = "BallGl"; const val INST = 12; const val MAXI = 1700; const val ICON = 288
        /** Niveaux de qualité, du plus léger au plus beau : échelle, échantillons, taille des ombres. */
        private val SCALE = floatArrayOf(0.50f, 0.62f, 0.75f, 0.90f); private val MSAA = intArrayOf(0, 0, 2, 4); private val SHADOW = intArrayOf(768, 1024, 1536, 2048)
        /** Taille à l'écran à partir de laquelle on montre le modèle fin, par niveau de qualité ; en dessous de [MINI], le minuscule. */
        private val NEAR = floatArrayOf(0.34f, 0.17f, 0.10f, 0.075f); private const val MINI = 0.042f
        /** Niveau qui convenait à cet appareil la dernière fois. */
        @Volatile private var goodTier = 2
        private val noise: ByteBuffer by lazy { noiseBytes() }
        /** Modèles et matière du sol calculés (hors du fil de rendu). */
        @Volatile private var warm = false

        private fun hash(x: Int, y: Int, s: Int): Float { var h = x * 374761393 + y * 668265263 + s * 1442695041; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 65535f }
        private fun cloud(u: Float, v: Float, per: Int, seed: Int): Float {
            val x = u * per; val y = v * per; val xi = x.toInt(); val yi = y.toInt(); val a = x - xi; val b = y - yi; val sx = a * a * (3f - 2f * a); val sy = b * b * (3f - 2f * b)
            val x0 = xi % per; val x1 = (x0 + 1) % per; val y0 = yi % per; val y1 = (y0 + 1) % per
            val p = hash(x0, y0, seed); val q = hash(x1, y0, seed); val r = hash(x0, y1, seed); val s = hash(x1, y1, seed)
            return p + (q - p) * sx + (r - p) * sy + (p - q - r + s) * sx * sy
        }
        /** Matière du sol, 256², raccordable : R nappes, V grain fin, BA pente d'un relief doux. */
        private fun noiseBytes(): ByteBuffer {
            val n = 256; val hgt = FloatArray(n * n); val px = ByteArray(n * n * 4)
            for (j in 0 until n) for (i in 0 until n) { val u = i.toFloat() / n; val v = j.toFloat() / n; hgt[j * n + i] = cloud(u, v, 24, 5) * 0.6f + cloud(u, v, 48, 6) * 0.4f }
            for (j in 0 until n) for (i in 0 until n) {
                val u = i.toFloat() / n; val v = j.toFloat() / n; val o = (j * n + i) * 4
                val r = cloud(u, v, 5, 1) * 0.5f + cloud(u, v, 11, 2) * 0.28f + cloud(u, v, 23, 3) * 0.22f; val g = cloud(u, v, 64, 4) * 0.55f + hash(i, j, 9) * 0.45f
                val dx = hgt[j * n + (i + 1) % n] - hgt[j * n + (i + n - 1) % n]; val dy = hgt[((j + 1) % n) * n + i] - hgt[((j + n - 1) % n) * n + i]
                px[o] = (((r - 0.5f) * 1.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte(); px[o + 1] = (g.coerceIn(0f, 1f) * 255f).toInt().toByte()
                px[o + 2] = ((0.5f + dx * 1.6f).coerceIn(0f, 1f) * 255f).toInt().toByte(); px[o + 3] = ((0.5f + dy * 1.6f).coerceIn(0f, 1f) * 255f).toInt().toByte()
            }
            return ByteBuffer.allocateDirect(px.size).order(ByteOrder.nativeOrder()).also { it.put(px).position(0) }
        }
        /** Prépare les modèles pendant que l'écran s'ouvre. */
        fun prewarm() { Thread({ BallKinds.build(); noise.capacity(); warm = true }, "ball-prewarm").apply { priority = Thread.NORM_PRIORITY - 1 }.start() }
    }

    private var viewW = 1; private var viewH = 1; private var tier = goodTier
    private lateinit var pObj: Prog; private lateinit var pSee: Prog; private lateinit var pSh: Prog; private lateinit var pBall: Prog; private lateinit var pGround: Prog
    private lateinit var pSpot: Prog; private lateinit var pFx: Prog; private lateinit var pSky: Prog; private lateinit var pDown: Prog; private lateinit var pBlur: Prog; private lateinit var pFinal: Prog; private lateinit var pFinalAa: Prog
    private var near = arrayOfNulls<Gpu>(0); private var far = arrayOfNulls<Gpu>(0); private var mini = arrayOfNulls<Gpu>(0)
    private var quad = 0; private var instVbo = 0; private var instCap = 0; private var texNoise = 0; private var texMap = 0; private var ground: Gpu? = null; private var groundOf: BallScene? = null
    private var fboMs = 0; private var rbC = 0; private var rbD = 0; private var fboScene = 0; private var texScene = 0; private var rbD1 = 0; private var fbW = 1; private var fbH = 1
    private val fboS = IntArray(4); private val texS = IntArray(4); private var fboShadow = 0; private var texShadow = 0; private var shSize = 1024
    private var fboIcon = 0; private var texIcon = 0; private var rbIcon = 0

    private val inst = FloatArray(MAXI * INST); private val instBuf: FloatBuffer = ByteBuffer.allocateDirect(MAXI * INST * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val tmp = FloatArray(MAXI * INST); private val slot = IntArray(MAXI); private var nVis = 0; private var cnt = IntArray(0); private var start = IntArray(0); private var fillAt = IntArray(0)
    private val spots = FloatArray(1300 * INST); private var nDark = 0; private var nGlow = 0; private val fxArr = FloatArray((BallFx.N + 140) * INST); private var nFx = 0

    private val proj = FloatArray(16); private val view = FloatArray(16); private val vp = FloatArray(16); private val sh = FloatArray(16); private val far16 = FloatArray(16).also { it[12] = 10f; it[15] = 1f }
    private val planes = FloatArray(24); private val tq = FloatArray(4); private val tv = FloatArray(3)
    private var lastNs = 0L; private var frameNo = 0; private var slow = 0; private var quick = 0; private var ups = 0
    /** Temps de calcul d'une image (ms) et niveau, pour les mesures. */
    @Volatile var workMs = 0f; private set
    val level get() = tier

    // ------------------------------------------------------------------ création
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        failed = false; lastNs = 0L; groundOf = null; ground = null; fboMs = 0; fboScene = 0; fboShadow = 0; fboIcon = 0; near = arrayOfNulls(0); tier = goodTier
        try {
            prepare()
            val id = IntArray(1); GLES30.glGenBuffers(1, id, 0); quad = id[0]
            val qb = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer(); qb.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).position(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 32, qb, GLES30.GL_STATIC_DRAW)
            GLES30.glGenBuffers(1, id, 0); instVbo = id[0]
        } catch (e: Throwable) { Log.e(TAG, "init", e); failed = true }
    }

    /** Ce qui reste à préparer sur la carte graphique, un petit pas par image. */
    private val loader = GlLoader(TAG)
    /** Programmes à remplacer en cours de partie : l'ancien sert jusqu'à ce que le nouveau soit prêt. */
    private val swap = ArrayDeque<() -> Unit>()

    private fun prepare() {
        loader.clear(); swap.clear()
        loader.add { pSky = link(BallShaders.QUAD_VS, BallShaders.skyFs()) }
        for (s in lit(tier >= 1)) loader.add(s)
        for (s in listOf<() -> Unit>(
            { pSh = link(BallShaders.shadowVs(), BallShaders.EMPTY_FS) }, { pSpot = link(BallShaders.spotVs(), BallShaders.spotFs()) }, { pFx = link(BallShaders.fxVs(), BallShaders.fxFs()) },
            { pDown = link(BallShaders.QUAD_VS, BallShaders.downFs()) }, { pBlur = link(BallShaders.QUAD_VS, BallShaders.blurFs()) }, { pFinal = link(BallShaders.QUAD_VS, BallShaders.finalFs(false)) }, { pFinalAa = link(BallShaders.QUAD_VS, BallShaders.finalFs(true)) }
        )) loader.add(s)
    }
    /** Les quatre programmes éclairés, avec ou sans ombres douces. */
    private fun lit(soft: Boolean): List<() -> Unit> = listOf(
        { pObj = link(BallShaders.objVs(), BallShaders.objFs(soft, false)) }, { pSee = link(BallShaders.objVs(), BallShaders.objFs(soft, true)) },
        { pBall = link(BallShaders.ballVs(), BallShaders.ballFs(soft)) }, { pGround = link(BallShaders.groundVs(), BallShaders.groundFs(soft)) }
    )
    /** Change les ombres sans arrêter le jeu : un programme par image. */
    private fun soften(soft: Boolean) {
        swap.clear(); val old = listOf(pObj, pSee, pBall, pGround); swap += lit(soft)
        swap += { for (p in old) if (p !== pObj && p !== pSee && p !== pBall && p !== pGround) GLES30.glDeleteProgram(p.id) }
    }
    /** Un pas de préparation ; faux quand tout est prêt. */
    private fun load(): Boolean {
        if (loader.step()) return true
        if (near.isNotEmpty()) return false
        if (!warm) return true
        // les modèles calculés : la matière du sol, puis les objets par petits paquets
        val all = BallKinds.ALL; val n = arrayOfNulls<Gpu>(all.size); val f = arrayOfNulls<Gpu>(all.size); val m = arrayOfNulls<Gpu>(all.size)
        loader.add { noise.position(0); texNoise = texture(256, 256, noise, true) }
        for (c in all.indices.chunked(10)) loader.add { for (k in c) { n[k] = mesh(all[k].near); f[k] = mesh(all[k].far); m[k] = mesh(all[k].mini) } }
        loader.add { cnt = IntArray(all.size * 3); start = IntArray(all.size * 3); fillAt = IntArray(all.size * 3); far = f; mini = m; near = n }
        return true
    }
    private fun compile(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s)
        val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) { val log = GLES30.glGetShaderInfoLog(s); throw RuntimeException("shader: $log\n" + src.lines().mapIndexed { i, l -> "${i + 1}: $l" }.joinToString("\n").take(3000)) }
        return s
    }
    private fun link(vs: String, fs: String): Prog {
        val p = GLES30.glCreateProgram(); GLES30.glAttachShader(p, compile(GLES30.GL_VERTEX_SHADER, vs)); GLES30.glAttachShader(p, compile(GLES30.GL_FRAGMENT_SHADER, fs)); GLES30.glLinkProgram(p)
        val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0); if (ok[0] == 0) throw RuntimeException("link: " + GLES30.glGetProgramInfoLog(p))
        return Prog(p)
    }
    private fun texture(w: Int, h: Int, data: ByteBuffer?, repeat: Boolean, filter: Int = GLES30.GL_LINEAR): Int {
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, data)
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, filter); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, if (repeat) GLES30.GL_LINEAR_MIPMAP_LINEAR else filter)
        if (repeat) GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        return id[0]
    }
    private fun target(tex: Int): Int { val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, id[0]); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, tex, 0); return id[0] }
    private fun renderbuffer(fmt: Int, w: Int, h: Int, samples: Int): Int { val id = IntArray(1); GLES30.glGenRenderbuffers(1, id, 0); GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, id[0]); if (samples > 0) GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, samples, fmt, w, h) else GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, fmt, w, h); return id[0] }
    private fun check(what: String) { val s = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER); if (s != GLES30.GL_FRAMEBUFFER_COMPLETE) throw RuntimeException("$what: 0x${Integer.toHexString(s)}") }

    private fun mesh(m: BallMesh): Gpu {
        val id = IntArray(2); GLES30.glGenBuffers(2, id, 0); m.data.position(0); m.index.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, m.verts * BallMesh.STRIDE, m.data, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, id[1]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.count * 2, m.index, GLES30.GL_STATIC_DRAW)
        return Gpu(id[0], id[1], m.count)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { viewW = max(1, w); viewH = max(1, h); if (!failed) try { targets() } catch (e: Throwable) { Log.e(TAG, "targets", e); failed = true } }

    private fun targets() {
        if (fboScene != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(fboScene), 0); GLES30.glDeleteTextures(1, intArrayOf(texScene), 0); GLES30.glDeleteRenderbuffers(1, intArrayOf(rbD1), 0)
            GLES30.glDeleteFramebuffers(4, fboS, 0); GLES30.glDeleteTextures(4, texS, 0); GLES30.glDeleteFramebuffers(1, intArrayOf(fboShadow), 0); GLES30.glDeleteTextures(1, intArrayOf(texShadow), 0)
            if (fboMs != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(fboMs), 0); GLES30.glDeleteRenderbuffers(2, intArrayOf(rbC, rbD), 0); fboMs = 0 }
        }
        // (jamais plus de deux millions de points, même sur une tablette)
        val k = min(SCALE[tier], sqrt(2_000_000f / (viewW.toFloat() * viewH))); fbW = max(32, (viewW * k).toInt()); fbH = max(32, (viewH * k).toInt())
        texScene = texture(fbW, fbH, null, false); fboScene = target(texScene); rbD1 = renderbuffer(GLES30.GL_DEPTH_COMPONENT24, fbW, fbH, 0); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbD1); check("scene")
        if (MSAA[tier] > 0) {
            val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); fboMs = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboMs)
            rbC = renderbuffer(GLES30.GL_RGBA8, fbW, fbH, MSAA[tier]); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, rbC)
            rbD = renderbuffer(GLES30.GL_DEPTH_COMPONENT24, fbW, fbH, MSAA[tier]); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbD); check("msaa")
        }
        for (i in 0..3) { val d = if (i < 2) 4 else 12; texS[i] = texture(max(8, fbW / d), max(8, fbH / d), null, false); fboS[i] = target(texS[i]) }
        shSize = SHADOW[tier]; val id = IntArray(1); GLES30.glGenTextures(1, id, 0); texShadow = id[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texShadow)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, shSize, shSize, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null)
        for ((a, b) in arrayOf(GLES30.GL_TEXTURE_MIN_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_MAG_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_WRAP_S to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_WRAP_T to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_COMPARE_MODE to GLES30.GL_COMPARE_REF_TO_TEXTURE, GLES30.GL_TEXTURE_COMPARE_FUNC to GLES30.GL_LEQUAL)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, a, b)
        GLES30.glGenFramebuffers(1, id, 0); fboShadow = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboShadow); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, texShadow, 0)
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0); check("shadow"); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        slow = 0; quick = 0
    }

    // ------------------------------------------------------------------ une image
    override fun onDrawFrame(gl: GL10?) {
        val now = FramePacer.glTime(); val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0.001f, 0.07f); lastNs = now
        if (failed) { GLES30.glClearColor(0.55f, 0.80f, 0.95f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        try { if (load()) { sky(null); return }; swap.removeFirstOrNull()?.invoke() } catch (e: Throwable) { Log.e(TAG, "load", e); failed = true; return }
        val sample = ++frameNo % 20 == 0; var t0 = 0L
        if (sample) { GLES30.glFinish(); t0 = System.nanoTime() }
        try { frame(dt) } catch (e: Throwable) { Log.e(TAG, "frame", e); failed = true }
        if (sample && stage.scene != null) { GLES30.glFinish(); adapt((System.nanoTime() - t0) / 1e6f) }
    }

    private fun adapt(ms: Float) {
        workMs = if (workMs == 0f) ms else workMs * 0.8f + ms * 0.2f
        if (ms > 13.5f) { slow++; quick = 0 } else if (ms < 6.5f) { quick++; slow = 0 } else { slow = max(0, slow - 1); quick = 0 }
        val to = if (slow >= 5 && tier > 0) tier - 1 else if (quick >= 10 && tier < 3 && ups < 2) { ups++; tier + 1 } else return
        slow = 0; quick = 0; val was = tier; tier = to; goodTier = to; Log.i(TAG, "quality $was -> $to (${ms} ms)")
        if ((was >= 1) != (to >= 1)) soften(to >= 1); targets()
    }

    private fun hex(c: Int, out: FloatArray, k: Float = 1f): FloatArray { for (i in 0..2) { val v = ((c shr (16 - 8 * i)) and 255) / 255f; out[i] = v * v * k }; return out }
    private val c0 = FloatArray(3); private val cSun = FloatArray(3); private val cSky = FloatArray(3); private val cGnd = FloatArray(3); private val cZen = FloatArray(3); private val cHor = FloatArray(3); private val cBall = FloatArray(3)

    private fun lights(p: Prog, m: BallMood, r: Float, focus: Float) {
        p.use(); val a = stage.at
        p.f3("uSun", m.sunDir); p.f3("uSunC", cSun); p.f3("uSky", cSky); p.f3("uGnd", cGnd); p.f3("uZen", cZen); p.f3("uHor", cHor); p.f3("uEye", stage.eye)
        p.f4("uBall", a[0], a[1], a[2], if (stage.showBall) r else 0f); p.f3("uBallC", cBall); p.f4("uFog", cHor[0], cHor[1], cHor[2], if (m.night > 0.5f) 150f else 175f)
        // la boule minuscule du début garde une grande zone nette : on voit ce qu'on peut attraper
        val macro = 1f / (1f + max(r, 2.2f) * 0.35f); val s = (1f - (r - 0.3f) / 1.9f).coerceIn(0f, 1f)
        p.f4("uFocus", focus, 1.35f + 1.05f * s, (0.55f + 0.35f * macro) * (1f - 0.25f * s) * stage.focusK, 0.50f - 0.18f * s); p.f2("uLook", 1f, m.expo); p.f1("uSpace", stage.space)
        p.f4("uShP", 1f / shSize, 0f, 0f, 0f); p.i1("uShT", 3); p.m4("uSh", sh); p.f1("uBias", shBias); p.m4("uVP", vp); p.f1("uNight", m.night)
    }
    private var shBias = 0.01f

    private fun frame(dt: Float) {
        stage.w = viewW.toFloat(); stage.h = viewH.toFloat()
        stage.adopt(); stage.step(dt)
        repeat(2) { iconQueue.poll()?.let { k -> if (!icons.containsKey(k)) { icon(k); onIcon?.invoke(k) } } }
        val s = stage.scene; if (s == null) { sky(null); return }
        if (groundOf !== s) uploadGround(s)
        val m = s.town.mood; val r = stage.rad
        hex(m.sun, cSun, m.sunK * (1f - 0.25f * stage.space)); hex(m.sky, cSky, m.skyK); hex(m.gnd, cGnd, 0.62f); hex(m.zenith, cZen); hex(m.horizon, cHor); hex(m.ball0, cBall)
        if (stage.space > 0f) { val k = stage.space; for (i in 0..2) { cHor[i] = cHor[i] * (1f - k) + k * floatArrayOf(0.10f, 0.07f, 0.24f)[i]; cZen[i] = cZen[i] * (1f - k) + k * 0.05f; cGnd[i] *= 1f - 0.6f * k; cSun[i] = cSun[i] * (1f - k) + k * 2.5f } }
        // ---- caméra
        val e = stage.eye; val l = stage.look; val dist = sqrt((l[0] - e[0]) * (l[0] - e[0]) + (l[1] - e[1]) * (l[1] - e[1]) + (l[2] - e[2]) * (l[2] - e[2])).coerceAtLeast(1e-3f)
        Matrix.perspectiveM(proj, 0, stage.fov, viewW.toFloat() / viewH, dist * 0.06f, max(420f, dist * 6f)); Matrix.setLookAtM(view, 0, e[0], e[1], e[2], l[0], l[1], l[2], 0f, 1f, 0f); Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        for (i in 0..2) for (j in 0..3) { planes[i * 8 + j] = vp[j * 4 + 3] + vp[j * 4 + i]; planes[i * 8 + 4 + j] = vp[j * 4 + 3] - vp[j * 4 + i] }
        for (i in 0..5) { val n = 1f / sqrt(planes[i * 4] * planes[i * 4] + planes[i * 4 + 1] * planes[i * 4 + 1] + planes[i * 4 + 2] * planes[i * 4 + 2]); for (j in 0..3) planes[i * 4 + j] *= n }
        val b = stage.at; val bw = vp[3] * b[0] + vp[7] * b[1] + vp[11] * b[2] + vp[15]
        if (bw > 0f) { stage.ballSX = ((vp[0] * b[0] + vp[4] * b[1] + vp[8] * b[2] + vp[12]) / bw * 0.5f + 0.5f) * viewW; stage.ballSY = (0.5f - (vp[1] * b[0] + vp[5] * b[1] + vp[9] * b[2] + vp[13]) / bw * 0.5f) * viewH }
        // ---- ombres : un carré autour de la boule, à son échelle
        val ld = m.sunDir; val span0 = if (stage.mode == BallStage.Mode.INTRO) max(r * 14f, dist * 1.5f) else r * (if (stage.mode == BallStage.Mode.SHOW) 17f else 14f)
        val span = min(80f, 1.12f.pow(kotlin.math.ceil(ln(span0) / ln(1.12f)))); val rx = floatArrayOf(ld[2], 0f, -ld[0]).also { val n = 1f / sqrt(it[0] * it[0] + it[2] * it[2]); it[0] *= n; it[2] *= n }
        val ux = ld[1] * rx[2]; val uy = ld[2] * rx[0] - ld[0] * rx[2]; val uz = -ld[1] * rx[0]
        val inFx = if (stage.mode == BallStage.Mode.INTRO) l[0] else b[0] + (l[0] - e[0]) / dist * r * 3f; val inFz = if (stage.mode == BallStage.Mode.INTRO) l[2] else b[2] + (l[2] - e[2]) / dist * r * 3f; val texel = 2f * span / shSize; val cyy = if (stage.showTown) 0f else b[1]
        val ca = kotlin.math.floor((inFx * rx[0] + inFz * rx[2]) / texel) * texel; val cb = kotlin.math.floor((inFx * ux + cyy * uy + inFz * uz) / texel) * texel; val cd = inFx * ld[0] + cyy * ld[1] + inFz * ld[2]; val zr = span * 1.5f + 34f
        sh[0] = rx[0] / span; sh[4] = 0f; sh[8] = rx[2] / span; sh[12] = -ca / span; sh[1] = ux / span; sh[5] = uy / span; sh[9] = uz / span; sh[13] = -cb / span
        sh[2] = -ld[0] / zr; sh[6] = -ld[1] / zr; sh[10] = -ld[2] / zr; sh[14] = cd / zr; sh[3] = 0f; sh[7] = 0f; sh[11] = 0f; sh[15] = 1f; shBias = texel * 1.6f
        gather(s, r, span)
        instBuf.position(0); instBuf.put(inst, 0, nVis * INST).position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, max(1, nVis) * INST * 4, instBuf, GLES30.GL_STREAM_DRAW)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glDepthMask(true); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(GLES30.GL_BACK); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glColorMask(true, true, true, true)
        for (i in 0..7) GLES30.glEnableVertexAttribArray(i); for (i in 4..7) GLES30.glVertexAttribDivisor(i, 1)
        // 1) ombres
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboShadow); GLES30.glViewport(0, 0, shSize, shSize); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(1.6f, 3f)
        pSh.use(); pSh.m4("uSh", sh); objects(true, false); if (stage.showBall) ballShadow(r)
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        // 2) scène
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, if (fboMs != 0) fboMs else fboScene); GLES30.glViewport(0, 0, fbW, fbH); GLES30.glClearColor(cHor[0], cHor[1], cHor[2], 0f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texShadow); GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texNoise); GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        val focus = sqrt((b[0] - e[0]) * (b[0] - e[0]) + (b[1] - e[1]) * (b[1] - e[1]) + (b[2] - e[2]) * (b[2] - e[2])).let { if (stage.mode == BallStage.Mode.INTRO) dist else it }
        lights(pBall, m, r, focus); drawBalls(m, r)
        lights(pObj, m, r, focus); objects(false, false); lights(pSee, m, r, focus); objects(false, true)
        if (stage.showTown) { drawGround(s, m, r, focus) }
        drawSky(m, stage.space)
        // taches au sol, particules : le canal de netteté n'est pas touché
        GLES30.glColorMask(true, true, true, false); GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA); GLES30.glDepthMask(false); GLES30.glDisable(GLES30.GL_CULL_FACE)
        for (i in 1..3) GLES30.glDisableVertexAttribArray(i); GLES30.glDisableVertexAttribArray(7)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        if (stage.showTown) { pSpot.use(); pSpot.m4("uVP", vp); pSpot.f1("uAdd", 0f); quads(spots, 0, nDark); if (nGlow > 0) { pSpot.f1("uAdd", 1f); quads(spots, nDark, nGlow) } }
        pFx.use(); pFx.m4("uVP", vp); pFx.f3("uRight", view[0], view[4], view[8]); pFx.f3("uUp", view[1], view[5], view[9]); quads(fxArr, 0, nFx)
        GLES30.glColorMask(true, true, true, true); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDepthMask(true)
        for (i in 4..7) { GLES30.glVertexAttribDivisor(i, 0); GLES30.glDisableVertexAttribArray(i) }
        if (fboMs != 0) {
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboMs); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fboScene); GLES30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST)
            GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT), 0)
        } else GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, 1, intArrayOf(GLES30.GL_DEPTH_ATTACHMENT), 0)
        // 3) flou, halo, écran
        post(m)
    }

    private fun post(m: BallMood) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); val w4 = max(8, fbW / 4); val h4 = max(8, fbH / 4); val w12 = max(8, fbW / 12); val h12 = max(8, fbH / 12)
        pass(pDown, texScene, fboS[0], w4, h4, 1f / fbW, 1f / fbH); pass(pBlur, texS[0], fboS[1], w4, h4, 1.15f / w4, 0f); pass(pBlur, texS[1], fboS[0], w4, h4, 0f, 1.15f / h4)
        pass(pDown, texS[0], fboS[2], w12, h12, 0.75f / w4, 0.75f / h4); pass(pBlur, texS[2], fboS[3], w12, h12, 1.1f / w12, 0f); pass(pBlur, texS[3], fboS[2], w12, h12, 0f, 1.1f / h12)
        val p = if (fboMs != 0) pFinal else pFinalAa; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, viewW, viewH); p.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texS[0]); GLES30.glActiveTexture(GLES30.GL_TEXTURE2); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texS[2]); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texScene)
        p.i1("uTex", 0); p.i1("uSoft", 1); p.i1("uWide", 2); p.f2("uPx", 1f / fbW, 1f / fbH); p.f4("uGrade", 0.55f + 0.75f * m.night, 0.42f, 1f, stage.white)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4); GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }
    private fun pass(p: Prog, tex: Int, fbo: Int, w: Int, h: Int, px: Float, py: Float) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo); GLES30.glViewport(0, 0, w, h); p.use(); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex); p.i1("uTex", 0); p.f2("uPx", px, py); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4) }

    private fun quads(src: FloatArray, from: Int, n: Int) {
        if (n <= 0) return
        // (le même tampon resservi : le pilote en donne un neuf à chaque envoi)
        val c = min(n, MAXI); instBuf.position(0); instBuf.put(src, from * INST, c * INST).position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, c * INST * 4, instBuf, GLES30.GL_STREAM_DRAW)
        for (k in 0..2) GLES30.glVertexAttribPointer(4 + k, 4, GLES30.GL_FLOAT, false, INST * 4, k * 16)
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, c)
    }

    // ------------------------------------------------------------------ objets
    /** [lod] : 0 de près, 1 de loin, 2 minuscule. [stuck] : collé à la boule, il reste plein même devant elle (dit au shader par l'opacité de la teinte). */
    private fun put(kind: Int, lod: Int, x: Float, y: Float, z: Float, s: Float, q: FloatArray, tint: Int, wob: Float, flash: Float, stuck: Boolean = false) {
        if (nVis >= MAXI) return
        val o = nVis * INST; tmp[o] = x; tmp[o + 1] = y; tmp[o + 2] = z; tmp[o + 3] = s; tmp[o + 4] = q[0]; tmp[o + 5] = q[1]; tmp[o + 6] = q[2]; tmp[o + 7] = q[3]
        tmp[o + 8] = Float.fromBits(((tint shr 16) and 255) or (tint and 0xFF00) or ((tint and 255) shl 16) or ((if (stuck) 0x20 else 0x3F) shl 24)); tmp[o + 9] = wob; tmp[o + 10] = flash; tmp[o + 11] = 0f
        val b = kind * 3 + lod; slot[nVis++] = b; cnt[b]++
    }
    private fun seen(x: Float, y: Float, z: Float, r: Float): Boolean { for (i in 0..5) if (planes[i * 4] * x + planes[i * 4 + 1] * y + planes[i * 4 + 2] * z + planes[i * 4 + 3] < -r) return false; return true }

    /** Choisit ce qui se voit, à quelle finesse, et range les exemplaires par sorte. */
    private fun gather(s: BallScene, r: Float, span: Float) {
        nVis = 0; nDark = 0; nGlow = 0; nFx = 0; cnt.fill(0); val sim = s.sim; val o = sim.o; val m = s.town.mood; val e = stage.eye; val at = stage.at; val bq = stage.q; val clock = stage.clock; val playing = stage.mode == BallStage.Mode.PLAY
        val px = 2f / tan(stage.fov * PI_F / 360f); val tiny = 0.0055f; val fine = NEAR[tier]
        val spotLift = 0.0035f * sqrt((at[0] - e[0]) * (at[0] - e[0]) + (at[1] - e[1]) * (at[1] - e[1]) + (at[2] - e[2]) * (at[2] - e[2]))
        for (i in 0 until o.n) {
            val st = o.state[i]; if (st == BallObjects.GONE) continue
            val k = BallKinds.ALL[o.kind[i]]; var sc = o.scale[i]; val size = k.size * sc
            if (st == BallObjects.STUCK) {
                if (!stage.showBall && stage.burst < 0f) continue
                val rel = size / r; val fade = ((rel - 0.022f) / 0.02f).coerceIn(0f, 1f); if (fade <= 0f) continue; sc *= 1f - stage.tidy * ((rel - 0.18f) / 0.35f).coerceIn(0f, 1f)
                val t = o.t[i]; val q4 = i * 4
                rot(bq, o.dx[i], o.dy[i], o.dz[i], tv); val sq = if (o.off[i] > 0f) 0f else stage.squash
                var ox = tv[0] * (r + o.off[i]); var oy = tv[1] * (r + o.off[i]) * (1f + sq); var oz = tv[2] * (r + o.off[i]); val dx = tv[0]; val dy = tv[1]; val dz = tv[2]
                mul(bq[0], bq[1], bq[2], bq[3], o.q[q4], o.q[q4 + 1], o.q[q4 + 2], o.q[q4 + 3], tq); var wob = 0f
                if (stage.burst >= 0f) {
                    // le bouquet : tout s'envole, tournoie et retombe en douceur
                    val u = stage.burst; val v = r * (3.2f + 3.4f * ((i * 37) % 100) / 100f); val go = v * (1f - kotlin.math.exp(-1.6f * u)); ox = dx * (r * 0.5f + go); oy = dy * (r * 0.5f + go) + r * 1.2f * u - r * 0.62f * u * u; oz = dz * (r * 0.5f + go)
                    val a = u * (2f + (i % 5)) * 0.5f; mul(dz * sin(a), 0f, -dx * sin(a), cos(a), tq[0], tq[1], tq[2], tq[3], tq); val n = 1f / sqrt(tq[0] * tq[0] + tq[1] * tq[1] + tq[2] * tq[2] + tq[3] * tq[3]); for (j in 0..3) tq[j] *= n
                    sc *= (1f - (u - 3.4f) / 1.2f).coerceIn(0f, 1f); if (sc <= 0f) continue
                } else if (t < 1f) {
                    val a = 1f - (1f - t) * (1f - t) * (1f - t); rot(bq, o.sx[i], o.sy[i], o.sz[i], tv); ox = tv[0] + (ox - tv[0]) * a; oy = tv[1] + (oy - tv[1]) * a; oz = tv[2] + (oz - tv[2]) * a
                    mul(bq[0], bq[1], bq[2], bq[3], o.sq[q4], o.sq[q4 + 1], o.sq[q4 + 2], o.sq[q4 + 3], q2); val dot = tq[0] * q2[0] + tq[1] * q2[1] + tq[2] * q2[2] + tq[3] * q2[3]; val g = if (dot < 0f) -1f else 1f
                    var n = 0f; for (j in 0..3) { tq[j] = q2[j] * g * (1f - a) + tq[j] * a; n += tq[j] * tq[j] }; n = 1f / sqrt(n); for (j in 0..3) tq[j] *= n
                    sc *= 1f + 0.30f * sin(t * PI_F) * (1f - t); wob = -0.22f * sin(t * 9f) * (1f - t)
                }
                val x = at[0] + ox; val y = at[1] + oy; val z = at[2] + oz; val vx = e[0] - x; val vy = e[1] - y; val vz = e[2] - z; val d = sqrt(vx * vx + vy * vy + vz * vz)
                if (stage.burst < 0f && (vx * dx + vy * dy + vz * dz) / d < -0.30f - rel * 0.8f) continue             // (de l'autre côté de la boule)
                val rr = k.reach * sc; if (!seen(x, y, z, rr)) continue
                val scr = size / d * px; if (scr < tiny) continue
                put(k.index, if (scr > fine) 0 else if (scr > MINI) 1 else 2, x, y, z, sc * fade, tq, o.tint[i], wob, if (t < 0.5f) 0.35f * (1f - 2f * t) else 0f, true); continue
            }
            if (!stage.showTown) continue
            var y = o.y[i]; val x = o.x[i]; val z = o.z[i]; val deco = st == BallObjects.DECO
            val vx = e[0] - x; val vy = e[1] - y; val vz = e[2] - z; val d = sqrt(vx * vx + vy * vy + vz * vz); val scr = size / d * px
            if (scr < tiny) continue
            val fade = if (deco && size > 1f) 1f else ((size / r - 0.03f) / 0.025f).coerceIn(0f, 1f) * ((scr - tiny) / tiny).coerceIn(0f, 1f); if (fade <= 0f) continue; sc *= fade
            val rr = k.reach * sc; val vis = seen(x, y + k.h * sc * 0.5f, z, rr)
            if (!vis && (deco || (x - at[0]) * (x - at[0]) + (z - at[2]) * (z - at[2]) > (span + rr) * (span + rr) || k.h * sc < r * 0.5f)) continue   // (hors champ, mais son ombre peut se voir)
            var flash = 0f; var wob = o.wob[i]
            if (o.hop[i] > 0f && o.hop[i] < 1f) { y += sin(o.hop[i] * PI_F) * size * (if (k.h * sc > 4f) 0.35f else 0.85f); wob += 0.12f * sin(o.hop[i] * TWO_PI) }
            // palier de taille : une vague part de la boule et fait sauter tout ce qu'elle croise
            if (playing && stage.grown < 1.5f) { val u = 1f - abs(sqrt((x - at[0]) * (x - at[0]) + (z - at[2]) * (z - at[2])) - stage.grown * r * 15f) / (r * 2.4f); if (u > 0f) { val h = u * u * (1f - stage.grown / 1.5f); y += min(size * 0.9f, r * 0.8f) * h; wob += 0.10f * h; flash = 0.22f * h } }
            if (playing && o.kind[i] == sim.quest) { val a = 0.5f + 0.5f * sin(clock * 5f + i); flash = 0.10f + 0.22f * a; y += size * 0.12f * a }
            if (playing && (i == sim.hint || (sim.beacon && i == sim.finalIndex))) flash = 0.12f + 0.18f * (0.5f + 0.5f * sin(clock * 6f))
            tq[0] = 0f; tq[2] = 0f; tq[1] = sin(o.yaw[i] / 2f); tq[3] = cos(o.yaw[i] / 2f)
            put(k.index, if (!vis) 2 else if (scr > fine) 0 else if (scr > MINI) 1 else 2, x, y, z, sc, tq, o.tint[i], wob, flash)
            if (deco) continue
            // ombre de contact, douce, sous chaque objet
            if (vis && scr > 0.012f && nDark < 900) { val a = nDark * INST; val c = cos(o.yaw[i]); val n = sin(o.yaw[i]); val g = if (k.boxy) 1.42f else 1.25f; val lift = (o.y[i] - y) / (size + 1e-3f)
                spots[a] = x; spots[a + 1] = spotLift; spots[a + 2] = z; spots[a + 3] = 1f; spots[a + 4] = k.hx * sc * g; spots[a + 5] = k.hz * sc * g; spots[a + 6] = c; spots[a + 7] = n; spots[a + 8] = 0.08f; spots[a + 9] = 0.05f; spots[a + 10] = 0.10f; spots[a + 11] = (0.50f + 0.4f * lift).coerceIn(0.1f, 0.5f) * fade; nDark++ }
        }
        // lumières de la nuit : une flaque au sol, une lueur en l'air
        if (m.night > 0f && stage.showTown) for (i in 0 until o.n) {
            if (o.state[i] != BallObjects.WORLD) continue; val k = BallKinds.ALL[o.kind[i]]; if (k.glow == 0 || k.size * o.scale[i] < 0.05f * r) continue
            val x = o.x[i]; val z = o.z[i]; val rr = k.glowR * o.scale[i]; if (!seen(x, 0f, z, rr) || nDark + nGlow >= 1290) continue
            val a = (nDark + nGlow) * INST; spots[a] = x; spots[a + 1] = spotLift; spots[a + 2] = z; spots[a + 3] = 1f; spots[a + 4] = rr; spots[a + 5] = rr; spots[a + 6] = 1f; spots[a + 7] = 0f; stage.fx.color(spots, a + 8, k.glow, 0.42f * m.night); nGlow++
            if (nFx < 120) { val f = nFx * INST; fxArr[f] = x; fxArr[f + 1] = k.glowY * o.scale[i]; fxArr[f + 2] = z; fxArr[f + 3] = rr * 0.42f; fxArr[f + 4] = 0f; fxArr[f + 5] = 0f; fxArr[f + 6] = 1f; fxArr[f + 7] = 0f; stage.fx.color(fxArr, f + 8, k.glow, 0.20f * m.night); nFx++ }
        }
        if (playing && sim.beacon && sim.finalIndex >= 0 && o.state[sim.finalIndex] == BallObjects.WORLD) { val i = sim.finalIndex; for (j in 0..1) { val f = nFx * INST; fxArr[f] = o.x[i]; fxArr[f + 1] = 18f; fxArr[f + 2] = o.z[i]; fxArr[f + 3] = 34f; fxArr[f + 4] = 5f; fxArr[f + 5] = 0f; fxArr[f + 6] = 0.10f + 0.10f * j; fxArr[f + 7] = 0f; stage.fx.color(fxArr, f + 8, 0xFFD65A, 0.45f + 0.15f * sin(clock * 4f)); nFx++ } }
        for (p in stage.props) if (p.s > 0f) put(p.kind.index, 0, p.p[0], p.p[1], p.p[2], p.s, p.q, p.tint, 0f, 0f)
        nFx = stage.fx.fill(fxArr, nFx, BallFx.N + 130)
        var a = 0; for (b in cnt.indices) { start[b] = a; fillAt[b] = a; a += cnt[b] }
        for (i in 0 until nVis) { val d = fillAt[slot[i]]++; System.arraycopy(tmp, i * INST, inst, d * INST, INST) }
    }
    private val q2 = FloatArray(4)

    private fun attribs(g: Gpu, first: Int) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo); val s = BallMesh.STRIDE
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, s, 0); GLES30.glVertexAttribPointer(1, 4, GLES30.GL_BYTE, true, s, 12); GLES30.glVertexAttribPointer(2, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 16); GLES30.glVertexAttribPointer(3, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 20)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); val o = first * INST * 4
        GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, INST * 4, o); GLES30.glVertexAttribPointer(5, 4, GLES30.GL_FLOAT, false, INST * 4, o + 16); GLES30.glVertexAttribPointer(6, 4, GLES30.GL_UNSIGNED_BYTE, true, INST * 4, o + 32); GLES30.glVertexAttribPointer(7, 2, GLES30.GL_FLOAT, false, INST * 4, o + 36)
    }
    /** [shadow] : silhouettes légères ; [tall] : seulement les grands objets (qui peuvent cacher la boule), ou seulement les autres. */
    private fun objects(shadow: Boolean, tall: Boolean) {
        val limit = stage.rad * 1.6f
        for (k in BallKinds.ALL) {
            val b = k.index * 3; val all = cnt[b] + cnt[b + 1] + cnt[b + 2]; if (all == 0) continue
            if (shadow) { if (k.id == "cloud") continue; val g = mini[k.index]!!; attribs(g, start[b]); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0, all); continue }
            if ((k.h > limit && !k.deco) != tall) continue
            for (l in 0..2) { val n = cnt[b + l]; if (n == 0) continue; val g = (if (l == 0) near else if (l == 1) far else mini)[k.index]!!; attribs(g, start[b + l]); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0, n) }
        }
    }

    // ------------------------------------------------------------------ boule, sol, ciel
    private val sphere = BallKinds["sphere"].index
    private fun bindSphere(fine: Boolean): Gpu { val g = (if (fine) near else far)[sphere]!!; for (i in 1..7) GLES30.glDisableVertexAttribArray(i); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, BallMesh.STRIDE, 0); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo); return g }
    private fun unbindSphere() { for (i in 1..7) GLES30.glEnableVertexAttribArray(i) }

    private fun ballShadow(r: Float) {
        val g = bindSphere(true); val a = stage.at
        for (i in 0..stage.extras) { if (i == 0) GLES30.glVertexAttrib4f(4, a[0], a[1], a[2], r) else { val o = (i - 1) * 5; GLES30.glVertexAttrib4f(4, stage.extra[o], stage.extra[o + 1], stage.extra[o + 2], stage.extra[o + 3]) }; GLES30.glVertexAttrib4f(5, 0f, 0f, 0f, 1f); GLES30.glVertexAttrib4f(7, 0f, 0f, 0f, 0f); GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0) }
        unbindSphere()
    }
    private fun drawBalls(m: BallMood, r: Float) {
        if (!stage.showBall) return
        val g = bindSphere(true); val p = pBall; val a = stage.at; val q = stage.q
        p.f3("uC0", hex(m.ball0, c0)); p.f3("uC1", hex(m.ball1, c0)); p.i1("uTex", 1)
        p.f4("uQ", q[0], q[1], q[2], q[3]); p.f4("uAt", a[0], a[1], a[2], r); p.f1("uSquash", stage.squash); p.f2("uMorph", stage.planet, stage.snow); GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0)
        for (i in 0 until stage.extras) { val o = i * 5; val e = stage.extra; p.f4("uQ", 0f, 0.6f * i, 0f, 0.8f); p.f4("uAt", e[o], e[o + 1], e[o + 2], e[o + 3]); p.f1("uSquash", e[o + 4]); p.f2("uMorph", 0f, 2f); p.f4("uBall", e[o], e[o + 1] - e[o + 3] * 0.2f, e[o + 2], e[o + 3]); GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0) }
        unbindSphere()
    }

    private fun uploadGround(s: BallScene) {
        ground?.let { GLES30.glDeleteBuffers(2, intArrayOf(it.vbo, it.ibo), 0) }; if (texMap != 0 && groundOf != null) GLES30.glDeleteTextures(1, intArrayOf(texMap), 0)
        s.map.position(0); texMap = texture(BallScene.MAP, BallScene.MAP, s.map, false); val id = IntArray(2); GLES30.glGenBuffers(2, id, 0); s.ground.position(0); s.groundIx.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, s.ground.capacity() * 4, s.ground, GLES30.GL_STATIC_DRAW); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, id[1]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, s.groundCount * 2, s.groundIx, GLES30.GL_STATIC_DRAW)
        ground = Gpu(id[0], id[1], s.groundCount); groundOf = s
    }
    private fun drawGround(s: BallScene, m: BallMood, r: Float, focus: Float) {
        val g = ground ?: return; val p = pGround; lights(p, m, r, focus)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texMap); p.i1("uMap", 0); p.i1("uTex", 1); p.f1("uSpan", s.span)
        p.f3("uG0", hex(m.grass0, c0)); p.f3("uG1", hex(m.grass1, c0)); p.f3("uP0", hex(m.pave0, c0)); p.f3("uP1", hex(m.pave1, c0)); p.f3("uRd", hex(m.road, c0)); p.f3("uMk", hex(m.mark, c0)); p.f3("uCb", hex(m.curb, c0)); p.f3("uS0", hex(m.spot0, c0)); p.f3("uS1", hex(m.spot1, c0)); p.f3("uHill", hex(m.hill, c0)); p.f2("uKind", m.sparkle, s.town.radius)
        for (i in 2..7) GLES30.glDisableVertexAttribArray(i); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0); GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo)
        GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0); GLES30.glEnable(GLES30.GL_CULL_FACE); for (i in 2..7) GLES30.glEnableVertexAttribArray(i)
    }

    private fun drawSky(m: BallMood, space: Float) {
        val p = pSky; p.use(); for (i in 1..7) GLES30.glDisableVertexAttribArray(i); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        val tv1 = tan(stage.fov * PI_F / 360f); p.f3("uFw", -view[2], -view[6], -view[10]); p.f3("uRt", view[0], view[4], view[8]); p.f3("uUp", view[1], view[5], view[9]); p.f2("uTan", tv1 * viewW / viewH, tv1)
        p.f3("uSun", m.sunDir); p.f3("uZen", cZen); p.f3("uHor", cHor); p.f3("uGlow", hex(m.glow, c0)); p.f1("uSpace", space); p.f1("uNight", m.night); p.f1("uTime", stage.clock); p.f1("uBlur", 0.3f * (1f - space) * (1f - m.night))
        // le ciel se dessine derrière tout : à la profondeur du fond
        GLES30.glDepthRangef(1f, 1f); GLES30.glDepthMask(false); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4); GLES30.glDepthMask(true); GLES30.glDepthRangef(0f, 1f); for (i in 1..7) GLES30.glEnableVertexAttribArray(i)
    }
    /** En attendant la ville : un ciel uni. */
    private fun sky(@Suppress("UNUSED_PARAMETER") s: BallScene?) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, viewW, viewH); GLES30.glClearColor(0.62f, 0.84f, 0.97f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT) }

    // ------------------------------------------------------------------ pictogrammes
    private fun icon(kind: Int) {
        if (fboIcon == 0) { texIcon = texture(ICON, ICON, null, false); fboIcon = target(texIcon); rbIcon = renderbuffer(GLES30.GL_DEPTH_COMPONENT24, ICON, ICON, 0); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbIcon); check("icon") }
        val k = BallKinds.ALL[kind]; val g = near[kind]!!
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboIcon); GLES30.glViewport(0, 0, ICON, ICON); GLES30.glClearColor(0f, 0f, 0f, 0f); GLES30.glColorMask(true, true, true, true); GLES30.glDepthMask(true); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glDisable(GLES30.GL_BLEND)
        val cy = (k.near.lo[1] + k.near.hi[1]) / 2f; val ex = (k.near.hi[0] - k.near.lo[0]) / 2f; val ez = (k.near.hi[2] - k.near.lo[2]) / 2f; val rad = max(max(k.h * 0.52f, 1e-3f), sqrt(ex * ex + ez * ez) * 0.98f); val d = rad / tan(11f * PI_F / 180f) * 1.04f; val star = k.id == "star"; val flat = star || k.h < 0.4f * max(ex, ez)
        val dx = if (star) 0.12f else 0.50f; val dy = if (star) 2.4f else if (flat) 1.75f else 0.36f; val dz = 0.80f; val l = 1f / sqrt(dx * dx + dy * dy + dz * dz); val e = floatArrayOf(dx * l * d, cy + dy * l * d, dz * l * d)
        Matrix.perspectiveM(proj, 0, 22f, 1f, d * 0.3f, d * 3f); Matrix.setLookAtM(view, 0, e[0], e[1], e[2], 0f, cy, 0f, 0f, 1f, 0f); Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        val p = pObj; p.use(); p.f3("uSun", -0.42f, 0.76f, 0.50f); p.f3("uSunC", 2.3f, 2.1f, 1.8f); p.f3("uSky", 0.62f, 0.78f, 1f); p.f3("uGnd", 0.62f, 0.50f, 0.42f); p.f3("uZen", 0.35f, 0.62f, 0.95f); p.f3("uHor", 0.85f, 0.93f, 1f); p.f3("uEye", e); p.f4("uBall", 0f, -1e4f, 0f, 0f); p.f3("uBallC", 0f, 0f, 0f)
        p.f4("uFog", 0f, 0f, 0f, 1e9f); p.f4("uFocus", 1f, 1f, 0f, 0f); p.f2("uLook", 0f, 1.05f); p.f1("uSpace", 0f); p.f4("uShP", 0f, 0f, 0f, 0f); p.i1("uShT", 3); p.m4("uSh", far16); p.f1("uBias", 0f); p.m4("uVP", vp); p.f1("uNight", 0.5f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texShadow); GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        for (i in 0..3) GLES30.glEnableVertexAttribArray(i); for (i in 4..7) GLES30.glDisableVertexAttribArray(i)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo); val s = BallMesh.STRIDE; GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, s, 0); GLES30.glVertexAttribPointer(1, 4, GLES30.GL_BYTE, true, s, 12); GLES30.glVertexAttribPointer(2, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 16); GLES30.glVertexAttribPointer(3, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 20); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo)
        val t = k.tints[0]; GLES30.glVertexAttrib4f(4, 0f, 0f, 0f, 1f); GLES30.glVertexAttrib4f(5, 0f, 0f, 0f, 1f); GLES30.glVertexAttrib4f(6, ((t shr 16) and 255) / 255f, ((t shr 8) and 255) / 255f, (t and 255) / 255f, 1f); GLES30.glVertexAttrib4f(7, 0f, 0f, 0f, 0f)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0)
        val buf = ByteBuffer.allocateDirect(ICON * ICON * 4).order(ByteOrder.nativeOrder()); GLES30.glReadPixels(0, 0, ICON, ICON, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf); buf.position(0)
        val raw = Bitmap.createBitmap(ICON, ICON, Bitmap.Config.ARGB_8888); raw.copyPixelsFromBuffer(buf); val mx = android.graphics.Matrix().apply { postScale(0.5f, -0.5f) }
        icons[kind] = Bitmap.createBitmap(raw, 0, 0, ICON, ICON, mx, true); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }
}
