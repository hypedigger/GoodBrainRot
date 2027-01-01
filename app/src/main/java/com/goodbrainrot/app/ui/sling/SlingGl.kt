package com.goodbrainrot.app.ui.sling

import com.goodbrainrot.app.ui.Quality
import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.GlLoader
import com.goodbrainrot.app.ui.PacedGlView
import com.goodbrainrot.app.ui.garden.SProg
import com.goodbrainrot.app.ui.island.IMesh
import com.goodbrainrot.app.ui.island.IV
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// Le lance-pastèque — rendu OpenGL ES 3.0.
//
// Une image : 1) carte d'ombre (soleil) des cubes, des fruits et de la fronde ; 2) directement à l'écran, en
// anticrénelage 4× quand l'appareil le propose : décor, sol, herbe, cubes, fruits, ciel au fond, puis ce qui est translucide
// (gelée, glace, ballons, triés) et les vignettes. Tous les cubes d'une matière partent en un seul appel (instances).
// La taille de l'image s'adapte au téléphone ([adapt]). Aucune allocation par image.
// ===========================================================================
internal class SlingGlView(ctx: Context, val renderer: SlingRenderer) : PacedGlView(ctx) {
    private var vw = 0; private var vh = 0
    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(Msaa())
        setPreserveEGLContextOnPause(true)
        setRenderer(renderer)
        renderer.resize = { s -> post { apply(s) } }
        renderMode = RENDERMODE_CONTINUOUSLY
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh); vw = w; vh = h
        if (w > 0 && h > 0) { renderer.firstScale(w, h); apply(renderer.scale) }
    }
    private fun apply(s: Float) { if (vw > 0 && vh > 0) holder.setFixedSize((vw * s).roundToInt().coerceAtLeast(16), (vh * s).roundToInt().coerceAtLeast(16)) }

    /** 8 bits par couleur, profondeur 24 (ou 16), quatre échantillons si possible. */
    private class Msaa : EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, d: EGLDisplay): EGLConfig {
            for ((samples, depth) in listOf(4 to 24, 4 to 16, 2 to 24, 0 to 24, 0 to 16)) {
                val at = intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, depth, EGL10.EGL_RENDERABLE_TYPE, 0x40,
                    EGL10.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL10.EGL_SAMPLES, samples, EGL10.EGL_NONE)
                val n = IntArray(1); val c = arrayOfNulls<EGLConfig>(1)
                if (egl.eglChooseConfig(d, at, c, 1, n) && n[0] > 0) return c[0]!!
            }
            throw IllegalArgumentException("no EGL config")
        }
    }
}

/** Lumières et couleurs d'un décor. */
private class Look(
    sun: FloatArray, val sunC: FloatArray, val zen: FloatArray, val hor: FloatArray, val amb: FloatArray, val gnd: FloatArray, val fog: FloatArray,
    val cloud: Float, val night: Float, val rainbow: Float, val groundY: Float
) {
    val sun: FloatArray = sqrt(sun[0] * sun[0] + sun[1] * sun[1] + sun[2] * sun[2]).let { l -> floatArrayOf(sun[0] / l, sun[1] / l, sun[2] / l) }
}

internal class SlingRenderer(private val game: SlingGame) : GLSurfaceView.Renderer {
    @Volatile var failed = false; private set
    @Volatile var scale = 1f; private set
    /** Vrai dès que la première image complète du décor est à l'écran. */
    @Volatile var shown = false; private set
    @Volatile var workMs = 0f; private set
    var resize: (Float) -> Unit = {}
    @Volatile private var freeX = 0f
    @Volatile private var freeY = 0f
    private var curX = 0f; private var curY = 0f
    /** Place libre pour l'image : son centre (demi-écrans, droite et haut) et sa part de l'écran, en largeur et en hauteur. */
    fun room(x: Float, y: Float, w: Float, h: Float) { freeX = x; freeY = y; game.roomW = w; game.roomH = h }

    private companion object {
        const val TAG = "SlingGl"
        const val SHADOW_N = 1024
        const val INST = 18              // position(3) quaternion(4) demi-côtés(3) couleur+éclat(4) déformation(4)
        const val FAR = 330f
        val LOOKS = arrayOf(
            Look(floatArrayOf(-0.52f, 0.80f, 0.50f), floatArrayOf(1.62f, 1.46f, 1.16f), floatArrayOf(0.03f, 0.27f, 0.98f), floatArrayOf(0.40f, 0.78f, 1.25f), floatArrayOf(0.44f, 0.60f, 0.82f), floatArrayOf(0.20f, 0.30f, 0.10f), floatArrayOf(0.0062f, 30f), 0.75f, 0f, 0f, 0f),
            Look(floatArrayOf(0.50f, 0.86f, 0.42f), floatArrayOf(1.70f, 1.50f, 1.18f), floatArrayOf(0.02f, 0.33f, 1.00f), floatArrayOf(0.44f, 0.88f, 1.25f), floatArrayOf(0.48f, 0.66f, 0.84f), floatArrayOf(0.44f, 0.34f, 0.20f), floatArrayOf(0.0040f, 40f), 0.55f, 0f, 0f, 0f),
            Look(floatArrayOf(-0.46f, 0.62f, 0.62f), floatArrayOf(0.98f, 0.92f, 1.04f), floatArrayOf(0.020f, 0.050f, 0.20f), floatArrayOf(0.20f, 0.26f, 0.58f), floatArrayOf(0.30f, 0.42f, 0.80f), floatArrayOf(0.26f, 0.32f, 0.54f), floatArrayOf(0.0070f, 26f), 0.25f, 1f, 0f, 0f),
            Look(floatArrayOf(-0.66f, 0.52f, 0.52f), floatArrayOf(1.80f, 1.26f, 0.84f), floatArrayOf(0.10f, 0.28f, 1.00f), floatArrayOf(1.35f, 0.80f, 0.66f), floatArrayOf(0.56f, 0.52f, 0.76f), floatArrayOf(0.40f, 0.30f, 0.34f), floatArrayOf(0.0058f, 30f), 0.65f, 0f, 1f, -12f)
        )
    }

    private var w = 1; private var h = 1
    private class Prg(vs: String, fs: String) {
        val p: SProg = SProg(link(vs, fs))
        fun u(n: String) = p.u(n)
        private companion object {
            fun compile(type: Int, src: String): Int {
                val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s)
                val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
                if (ok[0] == 0) { val log = GLES30.glGetShaderInfoLog(s); GLES30.glDeleteShader(s); throw RuntimeException("shader: $log") }
                return s
            }
            fun link(vs: String, fs: String): Int {
                val p = GLES30.glCreateProgram(); val a = compile(GLES30.GL_VERTEX_SHADER, vs); val b = compile(GLES30.GL_FRAGMENT_SHADER, fs)
                GLES30.glAttachShader(p, a); GLES30.glAttachShader(p, b); GLES30.glLinkProgram(p)
                val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
                GLES30.glDeleteShader(a); GLES30.glDeleteShader(b)
                if (ok[0] == 0) throw RuntimeException("link: " + GLES30.glGetProgramInfoLog(p))
                return p
            }
        }
    }
    private lateinit var pBlock: Array<Prg>; private lateinit var pBlockD: Prg
    private lateinit var pMesh: Prg; private lateinit var pMeshD: Prg; private lateinit var pFruit: Prg
    private lateinit var pGround: Prg; private lateinit var pGrass: Prg; private lateinit var pSky: Prg; private lateinit var pRope: Prg; private lateinit var pFx: Prg

    private inner class Block(geo: BlockGeo, val max: Int) {
        val vao: Int; val inst: Int; val count = geo.ix.size
        val f = FloatArray(max * INST); var n = 0
        private val fb: FloatBuffer = buf(f.size)
        init {
            val id = IntArray(3); GLES30.glGenBuffers(3, id, 0); inst = id[2]
            val va = IntArray(1); GLES30.glGenVertexArrays(1, va, 0); vao = va[0]
            GLES30.glBindVertexArray(vao)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, geo.v.size * 4, buf(geo.v.size).apply { put(geo.v); position(0) }, GLES30.GL_STATIC_DRAW)
            for (k in 0 until 3) { GLES30.glEnableVertexAttribArray(k); GLES30.glVertexAttribPointer(k, 3, GLES30.GL_FLOAT, false, BlockGeo.STRIDE * 4, k * 12) }
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, id[1])
            val sb = ByteBuffer.allocateDirect(geo.ix.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); sb.put(geo.ix).position(0)
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, geo.ix.size * 2, sb, GLES30.GL_STATIC_DRAW)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, inst); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, f.size * 4, null, GLES30.GL_DYNAMIC_DRAW)
            var o = 0; var loc = 4
            for (s in intArrayOf(3, 4, 3, 4, 4)) { GLES30.glEnableVertexAttribArray(loc); GLES30.glVertexAttribPointer(loc, s, GLES30.GL_FLOAT, false, INST * 4, o); GLES30.glVertexAttribDivisor(loc, 1); o += s * 4; loc++ }
            GLES30.glBindVertexArray(0)
        }
        fun upload() {
            if (n == 0) return
            fb.position(0); fb.put(f, 0, n * INST); fb.position(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, inst)
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, f.size * 4, null, GLES30.GL_DYNAMIC_DRAW)     // (on n'attend pas la carte graphique)
            GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, n * INST * 4, fb)
        }
        fun draw() { if (n == 0) return; GLES30.glBindVertexArray(vao); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, count, GLES30.GL_UNSIGNED_SHORT, 0, n) }
    }
    private lateinit var bWood: Block; private lateinit var bStud: Block; private lateinit var bEye: Block; private lateinit var bJelly: Block; private lateinit var bIce: Block; private lateinit var bBall: Block

    private var shTex = 0; private var shFbo = 0; private var noiseTex = 0
    private var quad = 0; private var groundVao = 0; private var groundN = 0; private var ropeVao = 0; private var ropeN = 0; private var fxVao = 0; private var fxBuf = 0
    private val fxFb = buf((SlingFx.MAX + 120) * SlingFx.STRIDE)
    private var grassVao = 0; private var grassN = 0; private var grassBuf = 0; private var grassFor = -1

    private val proj = FloatArray(16); private val view = FloatArray(16); private val vp = FloatArray(16); private val lm = FloatArray(16)
    private val lp = FloatArray(16); private val lv = FloatArray(16); private val model = FloatArray(16); private val ident = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private val R = FloatArray(3); private val U = FloatArray(3); private val F = FloatArray(3)
    private var tanX = 1f; private var tanY = 1f
    private var lastNs = 0L; private var look = LOOKS[0]
    private var fade = 1f
    private val order = IntArray(128); private val dist = FloatArray(128)

    private fun buf(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    // ------------------------------------------------------------------ création
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        failed = false; meshVao.clear(); grassFor = -1; lastNs = 0L
        based = false; asked = false; sent.fill(false); loader.clear(); programs()
    }

    /** Tout se prépare un petit pas par image (voir GlLoader) ; le jeu attend. */
    private val loader = GlLoader(TAG)
    /** Programmes et tampons communs prêts : on peut dessiner le ciel. */
    private var based = false
    private var asked = false
    /** Décors déjà envoyés à la carte graphique. */
    private val sent = BooleanArray(Worlds.COUNT)

    private fun programs() {
        val vs = SlingShaders.blockVs(); val blocks = arrayOfNulls<Prg>(4)
        for ((k, n) in arrayOf("WOOD", "JELLY", "ICE", "BALLOON").withIndex()) loader.add { blocks[k] = Prg(vs, SlingShaders.blockFs(n, SHADOW_N)) }
        loader.add { pBlock = Array(4) { blocks[it]!! }; pBlockD = Prg(SlingShaders.blockDepthVs(), SlingShaders.DEPTH_FS) }
        loader.add { pMeshD = Prg(SlingShaders.meshDepthVs(), SlingShaders.MESH_DEPTH_FS) }
        loader.add { pMesh = Prg(SlingShaders.meshVs(), SlingShaders.meshFs(SHADOW_N)) }
        loader.add { pFruit = Prg(SlingShaders.meshVs(), SlingShaders.fruitFs(SHADOW_N)) }
        loader.add { pGround = Prg(SlingShaders.groundVs(), SlingShaders.groundFs(SHADOW_N)) }
        loader.add { pGrass = Prg(SlingShaders.grassVs(SHADOW_N), SlingShaders.grassFs()) }
        loader.add { pSky = Prg(SlingShaders.skyVs(), SlingShaders.skyFs()) }
        loader.add { pRope = Prg(SlingShaders.ropeVs(), SlingShaders.ropeFs(SHADOW_N)) }
        loader.add { pFx = Prg(SlingShaders.fxVs(), SlingShaders.fxFs(SHADOW_N)) }
    }
    /** Ce qui sert à tous les décors, une fois calculé ([SlingMeshes.warm]). */
    private fun shapes() {
        loader.add { bWood = Block(SlingMeshes.wood, 96); bStud = Block(SlingMeshes.stud, 420); bEye = Block(SlingMeshes.bead, 36) }
        loader.add { bJelly = Block(SlingMeshes.jelly, 80); bIce = Block(SlingMeshes.ice, 128); bBall = Block(SlingMeshes.balloon, 80) }
        loader.add { buffers() }
        loader.add { shadowTarget() }
        for (m in SlingMeshes.fruits + listOf(SlingMeshes.grape, SlingMeshes.half, SlingMeshes.sling)) loader.add { upload(m) }
        loader.add { based = true }
    }
    private fun decor(w: Int) {
        val g = SlingMeshes.world(w); val rides = Towers.of(w).flatMap { it.rides }.map { SlingMeshes.ride(it) }
        for (m in g.near + g.far + SlingMeshes.wheel + rides.flatMap { listOfNotNull(it.body, it.fixed) }) loader.add { if (m !in meshVao) upload(m) }
    }

    private fun vbo(d: FloatArray): Int { val id = IntArray(1); GLES30.glGenBuffers(1, id, 0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, d.size * 4, buf(d.size).apply { put(d); position(0) }, GLES30.GL_STATIC_DRAW); return id[0] }
    private fun ibo(d: ShortArray) { val id = IntArray(1); GLES30.glGenBuffers(1, id, 0); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, id[0]); val sb = ByteBuffer.allocateDirect(d.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); sb.put(d).position(0); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, d.size * 2, sb, GLES30.GL_STATIC_DRAW) }
    private fun vao(): Int { val a = IntArray(1); GLES30.glGenVertexArrays(1, a, 0); GLES30.glBindVertexArray(a[0]); return a[0] }

    private fun buffers() {
        quad = vao(); val q = vbo(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        // sol : anneaux de plus en plus larges
        val rings = 14; val seg = 48; val v = FloatArray((rings * (seg + 1) + 1) * 3); var o = 3
        for (i in 0 until rings) { val r = 6f * Math.pow(300.0 / 6.0, i / (rings - 1.0)).toFloat(); for (j in 0..seg) { val a = j * 2f * PI.toFloat() / seg; v[o++] = sin(a) * r; v[o++] = 0f; v[o++] = kotlin.math.cos(a) * r + 4f } }
        v[2] = 4f
        val ix = ArrayList<Short>()
        for (j in 0 until seg) { ix.add(0); ix.add((1 + j).toShort()); ix.add((2 + j).toShort()) }
        for (i in 0 until rings - 1) for (j in 0 until seg) { val a = 1 + i * (seg + 1) + j; val d = a + seg + 1; for (k in intArrayOf(a, d, d + 1, a, d + 1, a + 1)) ix.add(k.toShort()) }
        groundVao = vao(); vbo(v); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0); ibo(ix.toShortArray()); groundN = ix.size
        // corde
        val nt = 20; val na = 8; val rv = FloatArray((nt + 1) * (na + 1) * 2); o = 0
        for (i in 0..nt) for (j in 0..na) { rv[o++] = i / nt.toFloat(); rv[o++] = j / na.toFloat() }
        val ri = ArrayList<Short>(); for (i in 0 until nt) for (j in 0 until na) { val a = i * (na + 1) + j; val d = a + na + 1; for (k in intArrayOf(a, d, d + 1, a, d + 1, a + 1)) ri.add(k.toShort()) }
        ropeVao = vao(); vbo(rv); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0); ibo(ri.toShortArray()); ropeN = ri.size
        // vignettes
        fxVao = vao(); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, q); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        val id = IntArray(2); GLES30.glGenBuffers(2, id, 0); fxBuf = id[0]; grassBuf = id[1]
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fxBuf); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, fxFb.capacity() * 4, null, GLES30.GL_DYNAMIC_DRAW)
        var off = 0; for ((k, s) in intArrayOf(4, 4, 4, 1).withIndex()) { GLES30.glEnableVertexAttribArray(k + 1); GLES30.glVertexAttribPointer(k + 1, s, GLES30.GL_FLOAT, false, SlingFx.STRIDE * 4, off); GLES30.glVertexAttribDivisor(k + 1, 1); off += s * 4 }
        // brin d'herbe
        grassVao = vao(); vbo(floatArrayOf(-1f, 0f, 1f, 0f, -1f, 0.45f, 1f, 0.45f, 0f, 1f)); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, grassBuf); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 32, null, GLES30.GL_STATIC_DRAW)
        for (k in 1..2) { GLES30.glEnableVertexAttribArray(k); GLES30.glVertexAttribPointer(k, 4, GLES30.GL_FLOAT, false, 32, (k - 1) * 16); GLES30.glVertexAttribDivisor(k, 1) }
        GLES30.glBindVertexArray(0)
        val t = IntArray(1); GLES30.glGenTextures(1, t, 0); noiseTex = t[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, noiseTex)
        val nb = ByteBuffer.allocateDirect(SlingMeshes.noise.size); nb.put(SlingMeshes.noise).position(0); val nn = SlingMeshes.NOISE_N
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, nn, nn, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, nb); GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
    }

    private fun shadowTarget() {
        val t = IntArray(1); GLES30.glGenTextures(1, t, 0); shTex = t[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shTex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, SHADOW_N, SHADOW_N, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL)
        for (k in intArrayOf(GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_TEXTURE_MAG_FILTER)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, k, GLES30.GL_LINEAR)
        for (k in intArrayOf(GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_TEXTURE_WRAP_T)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, k, GLES30.GL_CLAMP_TO_EDGE)
        val f = IntArray(1); GLES30.glGenFramebuffers(1, f, 0); shFbo = f[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shTex, 0)
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0); GLES30.glReadBuffer(GLES30.GL_NONE)
        val ok = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        if (!ok) throw RuntimeException("shadow target refused")
    }

    // ------------------------------------------------------------------ taille de l'image
    private var top = 1f; private var frameNo = 0; private var slowN = 0; private var fastN = 0; private var workN = 0; private var acc = 0f; private var rest = 0; private var ups = 0
    /** Départ : 1,5 million de pixels au plus ; la suite se règle sur le temps de calcul mesuré. */
    fun firstScale(vw: Int, vh: Int) { top = min(1f, sqrt(Quality.pixels(1_500_000f) / (vw.toFloat() * vh))); if (scale > top || workN == 0) scale = top }

    /** Même règle que les autres jeux 3D : huit mesures lentes de suite, on descend d'un cran ; huit très rapides, on remonte. */
    private fun adapt(ms: Float) {
        acc += ms; workN++
        if (ms > 12.5f) slowN++; if (ms < 6f) fastN++
        if (workN < 8) return
        workMs = acc / workN
        Log.i(TAG, "frame work ${"%.1f".format(java.util.Locale.US, workMs)} ms, ${w}x$h, contacts ${game.sim.p.points}, awake ${game.sim.p.awakeCount}")
        val slow = slowN >= 6; val fast = fastN == 8
        acc = 0f; workN = 0; slowN = 0; fastN = 0
        if (rest > 0) { rest--; return }
        if (slow && scale > top * 0.55f && !Quality.fine) scale = max(top * 0.55f, scale - top * 0.125f) else if (fast && scale < top && ups < 2) { scale = min(top, scale + top * 0.125f); ups++ } else return
        rest = 1; resize(scale)
    }

    override fun onSurfaceChanged(gl: GL10?, w0: Int, h0: Int) { w = max(w0, 1); h = max(h0, 1); game.aspect = w.toFloat() / h }

    // ------------------------------------------------------------------ une image
    override fun onDrawFrame(gl: GL10?) {
        val now = FramePacer.glTime()
        val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0f, 0.1f)
        lastNs = now
        if (failed) { GLES30.glClearColor(0.5f, 0.8f, 0.95f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        val busy = try { loader.step() } catch (e: Throwable) { Log.e(TAG, "init", e); failed = true; return }
        if (!based) {
            if (!busy && !asked && SlingMeshes.warm) { asked = true; shapes() }
            lastNs = 0L; GLES30.glClearColor(0.5f, 0.8f, 0.95f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return
        }
        val sample = ++frameNo % 20 == 0; var t0 = 0L
        if (sample) { GLES30.glFinish(); t0 = System.nanoTime() }
        try {
            // (le décor se prépare sur un autre fil : en attendant, son ciel)
            val world = game.world; val ready = SlingMeshes.ready(world) && sent[world] && !busy
            if (!sent[world] && SlingMeshes.ready(world)) { sent[world] = true; decor(world) }
            synchronized(game) { game.step(if (ready) dt else 0f); frame(ready) }
            if (ready) shown = true
        } catch (e: Throwable) { Log.e(TAG, "frame", e); failed = true }
        if (sample) { GLES30.glFinish(); adapt((System.nanoTime() - t0) / 1e6f) }
    }

    private fun frame(ready: Boolean) {
        val g = game; look = LOOKS[g.world]
        camera()
        if (ready) { fill(); shadows() }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, w, h)
        GLES30.glDepthMask(true); GLES30.glColorMask(true, true, true, true); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shTex)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, noiseTex)
        if (ready) {
            val geo = SlingMeshes.world(g.world)
            // --- cubes de bois et fruits d'abord : tout ce qu'ils cachent ne coûte rien
            light(pBlock[0]); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glUniform1f(pBlock[0].u("uSoft"), 0f); bWood.draw(); bStud.draw(); bEye.draw()
            GLES30.glDisable(GLES30.GL_CULL_FACE)
            fruits(pFruit, false)
            light(pMesh); GLES30.glUniform1f(pMesh.u("uTime2"), g.time)
            GLES30.glUniform1f(pMesh.u("uNear"), g.clearNear); mesh(pMesh, SlingMeshes.sling, slingModel()); rides(pMesh)
            GLES30.glUniformMatrix4fv(pMesh.u("uModel"), 1, false, ident, 0)
            for (m in geo.near) raw(m); for (m in geo.far) raw(m)
            ropes()
            grass(geo)
            light(pGround); GLES30.glUniform1i(pGround.u("uKind"), g.world); GLES30.glUniform1f(pGround.u("uY"), look.groundY)
            GLES30.glBindVertexArray(groundVao); GLES30.glDrawElements(GLES30.GL_TRIANGLES, groundN, GLES30.GL_UNSIGNED_SHORT, 0)
        }
        light(pSky); GLES30.glUniform3f(pSky.u("uR"), R[0], R[1], R[2]); GLES30.glUniform3f(pSky.u("uU"), U[0], U[1], U[2]); GLES30.glUniform3f(pSky.u("uF"), F[0], F[1], F[2])
        GLES30.glUniform2f(pSky.u("uTan"), tanX, tanY); GLES30.glUniform2f(pSky.u("uShift"), curX, curY); GLES30.glUniform1f(pSky.u("uCloud"), look.cloud); GLES30.glUniform1f(pSky.u("uNight"), look.night); GLES30.glUniform1f(pSky.u("uRainbow"), look.rainbow)
        GLES30.glBindVertexArray(quad); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        if (ready) {
            GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(false); vignettes(g.fx.decal, g.fx.decalN); GLES30.glDepthMask(true)
            GLES30.glEnable(GLES30.GL_CULL_FACE)
            for ((k, b) in arrayOf(bJelly, bIce, bBall).withIndex()) if (b.n > 0) { val p = pBlock[k + 1]; light(p); GLES30.glUniform1f(p.u("uSoft"), if (k == 2) 1f else 0f); b.draw() }
            GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glDepthMask(false)
            vignettes(g.fx.out, g.fx.outN)
            GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND)
        }
        GLES30.glBindVertexArray(0)
        g.project(vp)
    }

    private fun slingModel(): FloatArray { Matrix.setIdentityM(model, 0); Matrix.translateM(model, 0, 0f, 0f, SlingSim.SLING_Z); return model }

    private fun camera() {
        val g = game; val aspect = w.toFloat() / h
        val sh = g.shake; val t = g.time
        val ex = g.camX + sh * sin(t * 61f); val ey = max(g.camY + sh * sin(t * 53f + 1f), 0.7f); val ez = g.camZ
        F[0] = g.tgtX - ex; F[1] = g.tgtY - ey; F[2] = g.tgtZ - ez; norm(F)
        R[0] = -F[2]; R[1] = 0f; R[2] = F[0]; norm(R)
        U[0] = R[1] * F[2] - R[2] * F[1]; U[1] = R[2] * F[0] - R[0] * F[2]; U[2] = R[0] * F[1] - R[1] * F[0]
        eye[0] = ex; eye[1] = ey; eye[2] = ez
        Matrix.perspectiveM(proj, 0, g.fov, aspect, 0.4f, FAR)
        curX += (freeX - curX) * 0.10f; curY += (freeY - curY) * 0.10f; proj[8] = -curX; proj[9] = -curY
        Matrix.setLookAtM(view, 0, ex, ey, ez, ex + F[0], ey + F[1], ez + F[2], 0f, 1f, 0f); Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        tanY = tan(g.fov * PI.toFloat() / 360f); tanX = tanY * aspect
        // soleil : une boîte qui contient la tour, la fronde et l'espace entre les deux
        val s = look.sun; Matrix.setLookAtM(lv, 0, s[0] * 40f, 3f + s[1] * 40f, 5f + s[2] * 40f, 0f, 3f, 5f, 0f, 0f, -1f)
        Matrix.orthoM(lp, 0, -13f, 13f, -14.5f, 14.5f, 14f, 66f); Matrix.multiplyMM(lm, 0, lp, 0, lv, 0)
    }
    private val eye = FloatArray(3)
    private fun norm(v: FloatArray) { val l = max(sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]), 1e-5f); v[0] /= l; v[1] /= l; v[2] /= l }

    private fun light(q: Prg) {
        q.p.use(); val l = look
        GLES30.glUniformMatrix4fv(q.u("uVP"), 1, false, vp, 0); GLES30.glUniformMatrix4fv(q.u("uLM"), 1, false, lm, 0)
        GLES30.glUniform3f(q.u("uEye"), eye[0], eye[1], eye[2]); GLES30.glUniform3fv(q.u("uSun"), 1, l.sun, 0); GLES30.glUniform3fv(q.u("uSunC"), 1, l.sunC, 0)
        GLES30.glUniform3fv(q.u("uZen"), 1, l.zen, 0); GLES30.glUniform3fv(q.u("uHor"), 1, l.hor, 0); GLES30.glUniform3fv(q.u("uAmb"), 1, l.amb, 0); GLES30.glUniform3fv(q.u("uGnd"), 1, l.gnd, 0)
        GLES30.glUniform2f(q.u("uFog"), l.fog[0], l.fog[1]); GLES30.glUniform1f(q.u("uTime"), game.time)
        GLES30.glUniform1i(q.u("uShadow"), 0); GLES30.glUniform1i(q.u("uNoise"), 1)
    }

    // ------------------------------------------------------------------ cubes : du moteur aux instances
    private val pal = FloatArray(SlingGame.BRICK.size * 3) { val c = SlingGame.BRICK[it / 3]; ((c shr (16 - 8 * (it % 3))) and 255) / 255f }

    private fun put(b: Block, i: Int, c: Int, hx: Float, hy: Float, hz: Float, soft: Boolean) {
        if (b.n >= b.max) return
        val g = game; val o = b.n++ * INST; val f = b.f; val s = g.size[i]
        f[o] = g.rx[i]; f[o + 1] = g.ry[i] + g.lift[i]; f[o + 2] = g.rz[i]; f[o + 3] = g.rqx[i]; f[o + 4] = g.rqy[i]; f[o + 5] = g.rqz[i]; f[o + 6] = g.rqw[i]
        // le cube compté fait un petit bond sur place
        val fl = g.flash[i]; if (fl > 0f) { f[o + 1] += sin((1f - fl) * PI.toFloat()) * 0.55f }
        f[o + 7] = hx * s; f[o + 8] = hy * s; f[o + 9] = hz * s
        f[o + 10] = pal[c * 3]; f[o + 11] = pal[c * 3 + 1]; f[o + 12] = pal[c * 3 + 2]; f[o + 13] = fl
        f[o + 14] = if (soft) g.wobS[i] else 0f; f[o + 15] = if (soft) g.wobX[i] else 0f; f[o + 16] = if (soft) g.wobZ[i] else 0f; f[o + 17] = s
    }

    private fun fill() {
        val g = game; val p = g.sim.p
        bWood.n = 0; bStud.n = 0; bEye.n = 0; bJelly.n = 0; bIce.n = 0; bBall.n = 0
        // le translucide se range du plus loin au plus près
        var m = 0
        for (i in 0 until p.n) {
            if (!p.alive[i] || g.size[i] <= 0.01f) continue
            val block = i < g.sim.blocks; if (!block && g.sim.role[i] != SlingSim.R_SHARD) continue
            if (g.sim.mat[i] == Mat.WOOD) { put(bWood, i, g.sim.color[i], p.hx[i], p.hy[i], p.hz[i], false); studs(i, p) }
            else {
                val dx = g.rx[i] - eye[0]; val dy = g.ry[i] - eye[1]; val dz = g.rz[i] - eye[2]; val d = dx * dx + dy * dy + dz * dz
                var k = m++; while (k > 0 && dist[k - 1] < d) { dist[k] = dist[k - 1]; order[k] = order[k - 1]; k-- }; dist[k] = d; order[k] = i
            }
        }
        for (k in 0 until m) { val i = order[k]; put(when (g.sim.mat[i]) { Mat.JELLY -> bJelly; Mat.ICE -> bIce; else -> bBall }, i, g.sim.color[i], p.hx[i], p.hy[i], p.hz[i], g.sim.mat[i] != Mat.ICE) }
        eyes(); bWood.upload(); bStud.upload(); bEye.upload(); bJelly.upload(); bIce.upload(); bBall.upload()
    }

    /** Des yeux qui roulent : droits, ils suivent le fruit qu'on tire ; dès que le cube penche, la pupille tombe vers le bas. */
    private fun eyes() {
        val g = game; val p = g.sim.p
        for (e in g.tower.eyes) {
            val i = e.block; if (i >= g.sim.blocks || !p.alive[i] || g.size[i] <= 0.01f) continue
            val x = g.rqx[i]; val y = g.rqy[i]; val z = g.rqz[i]; val w = g.rqw[i]; val up = 1f - 2f * (x * x + z * z); val loose = ((1f - up) * 5f).coerceIn(0f, 1f)
            val k = if (g.held >= 0) (g.heldX * 0.22f).coerceIn(-0.6f, 0.6f) else 0.25f * sin(g.time * 0.7f)
            var lx = loose * -2f * (x * y + w * z) + (1f - loose) * (k + e.squint); var ly = loose * -up + (1f - loose) * -0.25f; val l = sqrt(lx * lx + ly * ly); if (l > 1f) { lx /= l; ly /= l }
            val r = e.r; val hz = p.hz[i]; bead(i, 7, e.dx, e.dy, hz + 0.02f, r); val px = e.dx + lx * r * 0.42f; val py = e.dy + ly * r * 0.42f; bead(i, 8, px, py, hz + 0.02f + r * 0.36f, r * 0.56f); bead(i, 7, px - r * 0.17f, py + r * 0.20f, hz + 0.02f + r * 0.58f, r * 0.17f)
        }
    }
    private fun bead(i: Int, c: Int, x: Float, y: Float, z: Float, r: Float) { if (bEye.n >= bEye.max) return; val o = bEye.n * INST; put(bEye, i, c, x, y, z, false); bEye.f[o + 17] *= r }

    /** Tenons sur le dessus : un par unité, centrés. Les dominos n'en ont pas (trop minces). */
    private fun studs(i: Int, p: Phys) {
        val hx = p.hx[i]; val hy = p.hy[i]; val hz = p.hz[i]
        if (hx < 0.36f || hz < 0.36f) return
        val nx = max(1, (hx * 2f / 1.05f).roundToInt()); val nz = max(1, (hz * 2f / 1.25f).roundToInt())
        for (a in 0 until nx) for (b in 0 until nz) {
            // (le tenon est repéré par rapport au coin haut du cube : voir le sommet « coin » de sa forme)
            put(bStud, i, game.sim.color[i], hx * ((2f * a + 1f) / nx - 1f), hy, hz * ((2f * b + 1f) / nz - 1f), false)
        }
    }

    // ------------------------------------------------------------------ ombres
    private fun shadows() {
        val g = game
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shFbo); GLES30.glViewport(0, 0, SHADOW_N, SHADOW_N)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(true); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(1.6f, 3f); GLES30.glDisable(GLES30.GL_CULL_FACE)
        pBlockD.p.use(); GLES30.glUniformMatrix4fv(pBlockD.u("uVP"), 1, false, lm, 0); GLES30.glUniform1f(pBlockD.u("uSoft"), 0f)
        bWood.draw(); bJelly.draw(); bIce.draw(); GLES30.glUniform1f(pBlockD.u("uSoft"), 1f); bBall.draw()
        pMeshD.p.use(); GLES30.glUniformMatrix4fv(pMeshD.u("uVP"), 1, false, lm, 0); GLES30.glUniform1f(pMeshD.u("uTime2"), g.time)
        GLES30.glUniform3f(pMeshD.u("uEye"), eye[0], eye[1], eye[2]); GLES30.glUniform1f(pMeshD.u("uNear"), 0f); fruits(pMeshD, true)
        GLES30.glUniform1f(pMeshD.u("uNear"), g.clearNear); mesh(pMeshD, SlingMeshes.sling, slingModel()); rides(pMeshD)
        GLES30.glUniformMatrix4fv(pMeshD.u("uModel"), 1, false, ident, 0); if (g.world != Worlds.SKY) for (m in SlingMeshes.world(g.world).near) raw(m)
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
    }

    // ------------------------------------------------------------------ maillages
    /** Les formes sont partagées par toute l'appli, leurs tampons non : chaque rendu a les siens (on peut quitter le jeu et y revenir). */
    private val meshVao = java.util.IdentityHashMap<IMesh, Int>()
    private fun upload(m: IMesh): Int {
        val a = vao(); vbo(m.v); var o = 0
        for ((k, n) in intArrayOf(3, 3, 4, 4).withIndex()) { GLES30.glEnableVertexAttribArray(k); GLES30.glVertexAttribPointer(k, n, GLES30.GL_FLOAT, false, IV * 4, o); o += n * 4 }
        ibo(m.ix); meshVao[m] = a
        return a
    }
    private fun raw(m: IMesh) { GLES30.glBindVertexArray(meshVao[m] ?: upload(m)); GLES30.glDrawElements(GLES30.GL_TRIANGLES, m.count, GLES30.GL_UNSIGNED_SHORT, 0) }
    private fun mesh(q: Prg, m: IMesh, mm: FloatArray) { GLES30.glUniformMatrix4fv(q.u("uModel"), 1, false, mm, 0); raw(m) }

    private fun fruits(q: Prg, depth: Boolean) {
        val g = game; val p = g.sim.p
        if (!depth) { light(q); GLES30.glUniform1f(q.u("uTime2"), g.time); GLES30.glUniform1f(q.u("uFade"), 1f) }
        val kindU = if (depth) -1 else q.u("uKind")
        if (g.held >= 0 && g.heldS > 0.01f) {
            val r = Fruit.RADIUS[g.held] * g.heldS * (1f + 0.25f * sin(min(g.heldS, 1f) * PI.toFloat()))
            Matrix.setIdentityM(model, 0); Matrix.translateM(model, 0, g.heldX, g.heldY, g.heldZ)
            Matrix.rotateM(model, 0, -g.heldYaw * 57.3f, 0f, 1f, 0f); Matrix.rotateM(model, 0, 14f + g.heldRoll * 57.3f, 0f, 0f, 1f); Matrix.rotateM(model, 0, 18f, 1f, 0f, 0f)
            Matrix.scaleM(model, 0, r, r, r); if (!depth) GLES30.glUniform1i(kindU, g.held); mesh(q, SlingMeshes.fruits[g.held], model)
        }
        for (i in g.sim.blocks until p.n) if (p.alive[i]) {
            val ro = g.sim.role[i]; if (ro == SlingSim.R_SHARD || ro == SlingSim.R_PROP) continue
            pose(i, p.hx[i])
            when (ro) {
                SlingSim.R_GRAPE -> { if (!depth) GLES30.glUniform1i(kindU, Fruit.GRAPES); mesh(q, SlingMeshes.grape, model) }
                SlingSim.R_HALF -> { if (!depth) GLES30.glUniform1i(kindU, Fruit.WATERMELON); if (g.sim.color[i] == 0) Matrix.rotateM(model, 0, 150f, 0f, 1f, 0f); Matrix.scaleM(model, 0, 1.25f, 1.25f, 1.25f); mesh(q, SlingMeshes.half, model) }
                else -> { if (!depth) GLES30.glUniform1i(kindU, g.sim.kind); mesh(q, SlingMeshes.fruits[g.sim.kind], model) }
            }
        }
    }

    /** Matrice d'un corps, à l'échelle [s]. */
    private fun pose(i: Int, s: Float) {
        val g = game; val x = g.rqx[i]; val y = g.rqy[i]; val z = g.rqz[i]; val q = g.rqw[i]; val m = model
        m[0] = (1f - 2f * (y * y + z * z)) * s; m[1] = 2f * (x * y + q * z) * s; m[2] = 2f * (x * z - q * y) * s; m[3] = 0f
        m[4] = 2f * (x * y - q * z) * s; m[5] = (1f - 2f * (x * x + z * z)) * s; m[6] = 2f * (y * z + q * x) * s; m[7] = 0f
        m[8] = 2f * (x * z + q * y) * s; m[9] = 2f * (y * z - q * x) * s; m[10] = (1f - 2f * (x * x + y * y)) * s; m[11] = 0f
        m[12] = g.rx[i]; m[13] = g.ry[i]; m[14] = g.rz[i]; m[15] = 1f
    }

    // ------------------------------------------------------------------ supports mobiles
    /** Ils se montent avant les cubes : tout petits, puis à leur taille ([SlingGame.stage]). */
    private fun rides(q: Prg) {
        val g = game; val s = g.stage; if (s <= 0.01f) return
        for ((k, r) in g.tower.rides.withIndex()) {
            val b = g.sim.rides.body[k]; val geo = SlingMeshes.ride(r); val x = g.rx[b]; val y = g.ry[b] + r.thick / 2; val z = g.rz[b]
            Matrix.setIdentityM(model, 0); Matrix.translateM(model, 0, x, y * s, z); Matrix.scaleM(model, 0, s, s, s); mesh(q, geo.body, model)
            val w = geo.wheels
            for (i in w.indices step 4) {
                // la roue tourne d'exactement ce que le chariot avance
                Matrix.setIdentityM(model, 0); Matrix.translateM(model, 0, x + w[i] * s, (y + w[i + 1]) * s, z + w[i + 2] * s); Matrix.rotateM(model, 0, -x / w[i + 3] * 57.29578f, 0f, 0f, 1f)
                val e = w[i + 3] * s; Matrix.scaleM(model, 0, e, e, e); mesh(q, SlingMeshes.wheel, model)
            }
            geo.fixed?.let { Matrix.setIdentityM(model, 0); Matrix.scaleM(model, 0, 1f, s, 1f); mesh(q, it, model) }
        }
    }
    /** Les cordes des balançoires : de la poutre aux quatre coins de la planche, toujours tendues. */
    private fun hangers() {
        val g = game; if (g.stage < 0.99f) return
        for ((k, r) in g.tower.rides.withIndex()) if (r.kind == Ride.SWING) {
            val b = g.sim.rides.body[k]; val y = g.ry[b] + r.thick / 2
            for (s in -1..1 step 2) for (q in -1..1 step 2) {
                val ox = s * (r.w / 2 - 0.12f); val oz = q * (r.d / 2 - 0.16f); val ax = r.x + ox; val ay = r.beamY + 0.05f; val az = r.z + q * Ride.BEAM * 0.9f
                val cx = g.rx[b] + ox; val cz = g.rz[b] + oz; rope(ax, ay, az, (ax + cx) / 2, (ay + y) / 2, (az + cz) / 2, cx, y - r.thick, cz)
            }
        }
    }

    private fun ropes() {
        val g = game; light(pRope); GLES30.glUniform1f(pRope.u("uRad"), 0.052f)
        GLES30.glBindVertexArray(ropeVao)
        hangers()
        val r = if (g.held >= 0) Fruit.RADIUS[g.held] * g.heldS else 0f
        // la corde passe derrière le fruit : du bout de chaque branche au dos du fruit
        val ca = kotlin.math.cos(g.heldYaw); val sa = sin(g.heldYaw)
        for (s in -1..1 step 2) {
            val ax = s * SlingGame.TIP_X; val ay = SlingGame.TIP_Y; val az = SlingSim.SLING_Z
            // sur le côté du fruit, puis dans son dos
            val sx = g.pouchX + s * r * 0.98f * ca; val sy = g.pouchY; val sz = g.pouchZ + s * r * 0.98f * sa
            val bx = g.pouchX - sa * r * 1.0f; val bz = g.pouchZ + ca * r * 1.0f
            if (r > 0f) { rope(ax, ay, az, (ax + sx) / 2, (ay + sy) / 2 - 0.05f, (az + sz) / 2, sx, sy, sz); rope(sx, sy, sz, sx - sa * r * 0.9f, sy, sz + ca * r * 0.9f, bx, sy, bz) }
            else rope(ax, ay, az, (ax + g.pouchX) / 2, (ay + g.pouchY) / 2 - 0.12f, (az + g.pouchZ) / 2, g.pouchX, g.pouchY, g.pouchZ)
        }
    }
    private fun rope(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, cx: Float, cy: Float, cz: Float) {
        GLES30.glUniform3f(pRope.u("uA"), ax, ay, az); GLES30.glUniform3f(pRope.u("uB"), bx, by, bz); GLES30.glUniform3f(pRope.u("uC"), cx, cy, cz)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, ropeN, GLES30.GL_UNSIGNED_SHORT, 0)
    }

    private fun grass(geo: WorldGeo) {
        if (geo.grass.isEmpty()) return
        if (grassFor != game.world) {
            grassFor = game.world; grassN = geo.grass.size / 8
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, grassBuf); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, geo.grass.size * 4, buf(geo.grass.size).apply { put(geo.grass); position(0) }, GLES30.GL_STATIC_DRAW)
        }
        light(pGrass); GLES30.glBindVertexArray(grassVao)
        // image réduite sur un petit téléphone : un peu moins d'herbe aussi
        val k = if (scale < top * 0.8f) 0.6f else 1f
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 5, (grassN * k).toInt())
    }

    private fun vignettes(d: FloatArray, n: Int) {
        if (n == 0) return
        light(pFx); GLES30.glUniform3f(pFx.u("uR"), R[0], R[1], R[2]); GLES30.glUniform3f(pFx.u("uU"), U[0], U[1], U[2]); GLES30.glUniform3f(pFx.u("uEye2"), eye[0], eye[1], eye[2])
        val c = min(n * SlingFx.STRIDE, fxFb.capacity())
        fxFb.position(0); fxFb.put(d, 0, c); fxFb.position(0)
        GLES30.glBindVertexArray(fxVao); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fxBuf)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, fxFb.capacity() * 4, null, GLES30.GL_DYNAMIC_DRAW); GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, c * 4, fxFb)
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, c / SlingFx.STRIDE)
    }
}
