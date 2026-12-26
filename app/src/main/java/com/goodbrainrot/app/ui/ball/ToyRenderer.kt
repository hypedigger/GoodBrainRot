package com.goodbrainrot.app.ui.ball

import com.goodbrainrot.app.ui.Quality
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.GlLoader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// Ce que partagent les jeux de la ville miniature (Roulacolle, Le trou gourmand) : programmes et maillages sur la carte
// graphique, images de travail et qualité qui s'adapte au temps mesuré, exemplaires rangés par sorte d'objet, flou, halo et
// image finale, photos d'objets pour les pictogrammes. Chaque jeu garde sa scène, sa caméra et ses matières.
// ===========================================================================

internal class Prog(val id: Int) {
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
internal class GpuMesh(val vbo: Int, val ibo: Int, val count: Int)

internal abstract class ToyRenderer(private val tag: String) : GLSurfaceView.Renderer {
    @Volatile var failed = false; protected set
    /** Petites images d'objets rendues avec le jeu lui-même (pictogrammes de l'écran) : demandées par [wantIcon]. */
    val icons = ConcurrentHashMap<Int, Bitmap>()
    @Volatile var onIcon: ((Int) -> Unit)? = null
    private val iconQueue = ConcurrentLinkedQueue<Int>()
    fun wantIcon(kind: Int) { if (!icons.containsKey(kind) && !iconQueue.contains(kind)) iconQueue.add(kind) }

    companion object {
        const val INST = 12; const val MAXI = 1700; const val ICON = 288; private const val VEILS = 120
        /** Niveaux de qualité, du plus léger au plus beau : échelle, échantillons, taille des ombres. */
        private val SCALE = floatArrayOf(0.50f, 0.62f, 0.75f, 0.90f); private val MSAA = intArrayOf(0, 0, 2, 4); private val SHADOW = intArrayOf(768, 1024, 1536, 2048)
        /** Taille à l'écran à partir de laquelle on montre le modèle fin, par niveau de qualité ; en dessous de [MINI], le minuscule. */
        val NEAR = floatArrayOf(0.34f, 0.17f, 0.10f, 0.075f); const val MINI = 0.042f
        /** Niveau qui convenait à cet appareil la dernière fois. */
        @Volatile var goodTier = 2
        val noise: ByteBuffer by lazy { noiseBytes() }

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
    }

    protected var viewW = 1; protected var viewH = 1; protected var tier = Quality.tier(goodTier)
    protected val loader = GlLoader(tag)
    /** Programmes à remplacer en cours de partie : l'ancien sert jusqu'à ce que le nouveau soit prêt. */
    protected val swap = ArrayDeque<() -> Unit>()
    protected lateinit var pDown: Prog; protected lateinit var pBlur: Prog; protected lateinit var pFinal: Prog; protected lateinit var pFinalAa: Prog
    /** Un maillage par sorte d'objet : de près, de loin, minuscule. */
    protected var near = arrayOfNulls<GpuMesh>(0); protected var far = arrayOfNulls<GpuMesh>(0); protected var mini = arrayOfNulls<GpuMesh>(0)
    protected var quad = 0; protected var instVbo = 0; protected var texNoise = 0; protected var texMap = 0; protected var ground: GpuMesh? = null; protected var groundOf: ToyGround? = null
    protected var fboMs = 0; private var rbC = 0; private var rbD = 0; protected var fboScene = 0; private var texScene = 0; private var rbD1 = 0; protected var fbW = 1; protected var fbH = 1
    private val fboS = IntArray(4); private val texS = IntArray(4); protected var fboShadow = 0; protected var texShadow = 0; protected var shSize = 1024
    private var fboIcon = 0; private var texIcon = 0; private var rbIcon = 0

    protected val inst = FloatArray(MAXI * INST); protected val instBuf: FloatBuffer = ByteBuffer.allocateDirect(MAXI * INST * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val tmp = FloatArray(MAXI * INST); private val slot = IntArray(MAXI); protected var nVis = 0; protected var cnt = IntArray(0); protected var start = IntArray(0); private var fillAt = IntArray(0)
    protected val proj = FloatArray(16); protected val view = FloatArray(16); protected val vp = FloatArray(16); private val far16 = FloatArray(16).also { it[12] = 10f; it[15] = 1f }
    protected val planes = FloatArray(24)
    /** Le niveau le plus bas ne suffit pas : l'image rétrécit encore. */
    private var spare = false
    private var lastNs = 0L; private var frameNo = 0; private var slow = 0; private var quick = 0; private var ups = 0
    /** Temps de calcul d'une image (ms) et niveau, pour les mesures. */
    @Volatile var workMs = 0f; private set
    val level get() = tier

    // ------------------------------------------------------------------ ce que chaque jeu apporte
    /** Met dans [loader] les programmes du jeu. */
    protected abstract fun prepare()
    /** Un pas de préparation ; faux quand tout est prêt. */
    protected abstract fun load(): Boolean
    protected abstract fun frame(dt: Float)
    /** Une partie est à l'écran : le temps d'une image se mesure. */
    protected abstract val busy: Boolean
    /** Au-delà de 20 ms par image, la qualité baisse trois fois plus vite. */
    protected open val hasty: Boolean get() = false
    /** Change les ombres (douces ou non) sans arrêter le jeu : un programme par image. */
    protected abstract fun soften(soft: Boolean)

    // ------------------------------------------------------------------ création
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        failed = false; lastNs = 0L; groundOf = null; ground = null; fboMs = 0; fboScene = 0; fboShadow = 0; fboIcon = 0; near = arrayOfNulls(0); tier = Quality.tier(goodTier)
        try {
            prepare()
            val id = IntArray(1); GLES30.glGenBuffers(1, id, 0); quad = id[0]
            val qb = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer(); qb.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).position(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 32, qb, GLES30.GL_STATIC_DRAW)
            GLES30.glGenBuffers(1, id, 0); instVbo = id[0]
        } catch (e: Throwable) { Log.e(tag, "init", e); failed = true }
    }

    /** Les programmes de l'image finale. */
    protected fun lastPrograms() = listOf<() -> Unit>(
        { pDown = link(BallShaders.QUAD_VS, BallShaders.downFs()) }, { pBlur = link(BallShaders.QUAD_VS, BallShaders.blurFs()) }, { pFinal = link(BallShaders.QUAD_VS, BallShaders.finalFs(false)) }, { pFinalAa = link(BallShaders.QUAD_VS, BallShaders.finalFs(true)) }
    )
    /** Les maillages de [kinds] calculés, par petits paquets, puis la matière du sol. */
    protected fun upload(kinds: List<BallKind>) {
        val n = arrayOfNulls<GpuMesh>(kinds.size); val f = arrayOfNulls<GpuMesh>(kinds.size); val m = arrayOfNulls<GpuMesh>(kinds.size)
        loader.add { noise.position(0); texNoise = texture(256, 256, noise, true) }
        for (c in kinds.indices.chunked(10)) loader.add { for (k in c) { n[k] = mesh(kinds[k].near); f[k] = mesh(kinds[k].far); m[k] = mesh(kinds[k].mini) } }
        loader.add { cnt = IntArray(kinds.size * 3); start = IntArray(kinds.size * 3); fillAt = IntArray(kinds.size * 3); far = f; mini = m; near = n }
    }
    protected fun compile(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s)
        val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) { val log = GLES30.glGetShaderInfoLog(s); throw RuntimeException("shader: $log\n" + src.lines().mapIndexed { i, l -> "${i + 1}: $l" }.joinToString("\n").take(3000)) }
        return s
    }
    protected fun link(vs: String, fs: String): Prog {
        val p = GLES30.glCreateProgram(); GLES30.glAttachShader(p, compile(GLES30.GL_VERTEX_SHADER, vs)); GLES30.glAttachShader(p, compile(GLES30.GL_FRAGMENT_SHADER, fs)); GLES30.glLinkProgram(p)
        val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0); if (ok[0] == 0) throw RuntimeException("link: " + GLES30.glGetProgramInfoLog(p))
        return Prog(p)
    }
    protected fun texture(w: Int, h: Int, data: ByteBuffer?, repeat: Boolean, filter: Int = GLES30.GL_LINEAR): Int {
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, data)
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, filter); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, if (repeat) GLES30.GL_LINEAR_MIPMAP_LINEAR else filter)
        if (repeat) GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        return id[0]
    }
    protected fun target(tex: Int): Int { val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, id[0]); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, tex, 0); return id[0] }
    protected fun renderbuffer(fmt: Int, w: Int, h: Int, samples: Int): Int { val id = IntArray(1); GLES30.glGenRenderbuffers(1, id, 0); GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, id[0]); if (samples > 0) GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, samples, fmt, w, h) else GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, fmt, w, h); return id[0] }
    protected fun check(what: String) { val s = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER); if (s != GLES30.GL_FRAMEBUFFER_COMPLETE) throw RuntimeException("$what: 0x${Integer.toHexString(s)}") }

    protected fun mesh(m: BallMesh): GpuMesh {
        val id = IntArray(2); GLES30.glGenBuffers(2, id, 0); m.data.position(0); m.index.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, m.verts * BallMesh.STRIDE, m.data, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, id[1]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.count * 2, m.index, GLES30.GL_STATIC_DRAW)
        return GpuMesh(id[0], id[1], m.count)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { viewW = max(1, w); viewH = max(1, h); if (!failed) try { targets() } catch (e: Throwable) { Log.e(tag, "targets", e); failed = true } }

    private fun targets() {
        if (fboScene != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(fboScene), 0); GLES30.glDeleteTextures(1, intArrayOf(texScene), 0); GLES30.glDeleteRenderbuffers(1, intArrayOf(rbD1), 0)
            GLES30.glDeleteFramebuffers(4, fboS, 0); GLES30.glDeleteTextures(4, texS, 0); GLES30.glDeleteFramebuffers(1, intArrayOf(fboShadow), 0); GLES30.glDeleteTextures(1, intArrayOf(texShadow), 0)
            if (fboMs != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(fboMs), 0); GLES30.glDeleteRenderbuffers(2, intArrayOf(rbC, rbD), 0); fboMs = 0 }
        }
        // (jamais plus de deux millions de points, même sur une tablette)
        val k = min(SCALE[tier], sqrt(2_000_000f / (viewW.toFloat() * viewH))) * (if (tier == 0 && spare) 0.78f else 1f); fbW = max(32, (viewW * k).toInt()); fbH = max(32, (viewH * k).toInt())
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
        try { if (load()) { blank(); return }; swap.removeFirstOrNull()?.invoke() } catch (e: Throwable) { Log.e(tag, "load", e); failed = true; return }
        val sample = ++frameNo % 20 == 0; var t0 = 0L
        if (sample) { GLES30.glFinish(); t0 = System.nanoTime() }
        try { frame(dt) } catch (e: Throwable) { Log.e(tag, "frame", e); failed = true }
        if (sample && busy) { GLES30.glFinish(); adapt((System.nanoTime() - t0) / 1e6f) }
    }

    private fun adapt(ms: Float) {
        workMs = if (workMs == 0f) ms else workMs * 0.8f + ms * 0.2f
        if (ms > 13.5f) { slow += if (hasty && ms > 20f) 3 else 1; quick = 0 } else if (ms < 6.5f) { quick++; slow = 0 } else { slow = max(0, slow - 1); quick = 0 }
        // déjà au plus bas et encore trop lent : une image un peu plus petite, une seule fois
        if (hasty && tier == 0 && slow >= 5 && !spare) { spare = true; Log.i(tag, "quality 0 -> smaller ($ms ms)"); targets(); return }
        val to = if (slow >= 5 && tier > 0) tier - 1 else if (quick >= 10 && tier < 3 && ups < 2) { ups++; tier + 1 } else return
        if (!Quality.allows(to)) return
        slow = 0; quick = 0; val was = tier; tier = to; if (Quality.auto) goodTier = to; Log.i(tag, "quality $was -> $to (${ms} ms)")
        if ((was >= 1) != (to >= 1)) soften(to >= 1); targets()
    }

    protected fun hex(c: Int, out: FloatArray, k: Float = 1f): FloatArray { for (i in 0..2) { val v = ((c shr (16 - 8 * i)) and 255) / 255f; out[i] = v * v * k }; return out }

    /** Flou de profondeur, halo ([night] : plus fort), écran ; [white] : éclair blanc. */
    protected fun post(night: Float, white: Float) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); val w4 = max(8, fbW / 4); val h4 = max(8, fbH / 4); val w12 = max(8, fbW / 12); val h12 = max(8, fbH / 12)
        pass(pDown, texScene, fboS[0], w4, h4, 1f / fbW, 1f / fbH); pass(pBlur, texS[0], fboS[1], w4, h4, 1.15f / w4, 0f); pass(pBlur, texS[1], fboS[0], w4, h4, 0f, 1.15f / h4)
        pass(pDown, texS[0], fboS[2], w12, h12, 0.75f / w4, 0.75f / h4); pass(pBlur, texS[2], fboS[3], w12, h12, 1.1f / w12, 0f); pass(pBlur, texS[3], fboS[2], w12, h12, 0f, 1.1f / h12)
        val p = if (fboMs != 0) pFinal else pFinalAa; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, viewW, viewH); p.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texS[0]); GLES30.glActiveTexture(GLES30.GL_TEXTURE2); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texS[2]); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texScene)
        p.i1("uTex", 0); p.i1("uSoft", 1); p.i1("uWide", 2); p.f2("uPx", 1f / fbW, 1f / fbH); p.f4("uGrade", 0.55f + 0.75f * night, 0.42f, 1f, white)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4); GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }
    protected fun pass(p: Prog, tex: Int, fbo: Int, w: Int, h: Int, px: Float, py: Float) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo); GLES30.glViewport(0, 0, w, h); p.use(); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex); p.i1("uTex", 0); p.f2("uPx", px, py); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4) }

    protected fun quads(src: FloatArray, from: Int, n: Int) {
        if (n <= 0) return
        // (le même tampon resservi : le pilote en donne un neuf à chaque envoi)
        val c = min(n, MAXI); instBuf.position(0); instBuf.put(src, from * INST, c * INST).position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, c * INST * 4, instBuf, GLES30.GL_STREAM_DRAW)
        for (k in 0..2) GLES30.glVertexAttribPointer(4 + k, 4, GLES30.GL_FLOAT, false, INST * 4, k * 16)
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, c)
    }

    // ------------------------------------------------------------------ objets
    /** [lod] : 0 de près, 1 de loin, 2 minuscule. [more] : troisième nombre de iFx (-1 : dessiné à part, voir [veil] ; ici, seule son ombre compte). */
    protected fun put(kind: Int, lod: Int, x: Float, y: Float, z: Float, s: Float, q: FloatArray, tint: Int, wob: Float, flash: Float, more: Float = 0f) {
        if (nVis >= MAXI) return
        val o = nVis * INST; tmp[o] = x; tmp[o + 1] = y; tmp[o + 2] = z; tmp[o + 3] = s; tmp[o + 4] = q[0]; tmp[o + 5] = q[1]; tmp[o + 6] = q[2]; tmp[o + 7] = q[3]
        tmp[o + 8] = tinted(tint); tmp[o + 9] = wob; tmp[o + 10] = flash; tmp[o + 11] = more
        val b = kind * 3 + lod; slot[nVis++] = b; cnt[b]++
    }
    private fun tinted(c: Int) = Float.fromBits(((c shr 16) and 255) or (c and 0xFF00) or ((c and 255) shl 16) or (0x3F shl 24))

    // les objets à demi transparents de l'image : exemplaire, sorte et finesse, distance, ordre
    private val veil = FloatArray(VEILS * INST); private val veilB = IntArray(VEILS); private val veilD = FloatArray(VEILS); private val veilO = IntArray(VEILS); protected var nVeil = 0
    /** Un objet qui cache le jeu : dessiné à la fin, transparent. [op] : son opacité ; [depth] : sa distance sur la ligne de vue. Faux s'il n'y a plus de place : il reste plein. */
    protected fun veil(kind: Int, lod: Int, x: Float, y: Float, z: Float, s: Float, q: FloatArray, tint: Int, wob: Float, flash: Float, op: Float, depth: Float): Boolean {
        if (nVeil >= VEILS) return false
        val v = nVeil * INST; veil[v] = x; veil[v + 1] = y; veil[v + 2] = z; veil[v + 3] = s; for (j in 0..3) veil[v + 4 + j] = q[j]
        veil[v + 8] = tinted(tint); veil[v + 9] = wob; veil[v + 10] = flash; veil[v + 11] = op; veilB[nVeil] = kind * 3 + lod; veilD[nVeil] = depth; nVeil++; return true
    }
    /** Le modèle d'une sorte, à la finesse [l]. */
    protected open fun model(k: Int, l: Int) = (if (l == 0) near else if (l == 1) far else mini)[k]!!
    /** Dessine les [veil] avec [p] (déjà réglé), après tout le reste : du plus loin au plus près, d'abord la profondeur (on ne voit que leur face), puis la couleur. */
    protected fun veils(p: Prog) {
        for (i in 0 until nVeil) { var b = i; while (b > 0 && veilD[veilO[b - 1]] < veilD[i]) { veilO[b] = veilO[b - 1]; b-- }; veilO[b] = i }
        instBuf.position(0); instBuf.put(veil, 0, nVeil * INST).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, nVeil * INST * 4, instBuf, GLES30.GL_STREAM_DRAW)
        for (i in 0..7) GLES30.glEnableVertexAttribArray(i); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        for (j in 0 until nVeil) {
            val i = veilO[j]; val g = model(veilB[i] / 3, veilB[i] % 3); attribs(g, i)
            // (la netteté se mélange en gardant la plus faible : le canal alpha ne sert pas d'opacité)
            GLES30.glBlendEquationSeparate(GLES30.GL_FUNC_ADD, GLES30.GL_MIN); GLES30.glColorMask(false, false, false, true); p.f1("uPass", 0f); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0, 1)
            GLES30.glBlendEquation(GLES30.GL_FUNC_ADD); GLES30.glColorMask(true, true, true, false); p.f1("uPass", 1f); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0, 1)
        }
        // (le rectangle de l'image finale reprend sa place : elle se dessine avec lui, sans le redemander)
        for (i in 1..3) GLES30.glDisableVertexAttribArray(i); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
    }
    protected fun seen(x: Float, y: Float, z: Float, r: Float): Boolean { for (i in 0..5) if (planes[i * 4] * x + planes[i * 4 + 1] * y + planes[i * 4 + 2] * z + planes[i * 4 + 3] < -r) return false; return true }
    /** Range les exemplaires vus par sorte d'objet, prêts à être envoyés. */
    protected fun pack() {
        var a = 0; for (b in cnt.indices) { start[b] = a; fillAt[b] = a; a += cnt[b] }
        for (i in 0 until nVis) { val d = fillAt[slot[i]]++; System.arraycopy(tmp, i * INST, inst, d * INST, INST) }
    }

    protected fun attribs(g: GpuMesh, first: Int) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo); val s = BallMesh.STRIDE
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, s, 0); GLES30.glVertexAttribPointer(1, 4, GLES30.GL_BYTE, true, s, 12); GLES30.glVertexAttribPointer(2, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 16); GLES30.glVertexAttribPointer(3, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 20)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); val o = first * INST * 4
        GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, INST * 4, o); GLES30.glVertexAttribPointer(5, 4, GLES30.GL_FLOAT, false, INST * 4, o + 16); GLES30.glVertexAttribPointer(6, 4, GLES30.GL_UNSIGNED_BYTE, true, INST * 4, o + 32); GLES30.glVertexAttribPointer(7, 3, GLES30.GL_FLOAT, false, INST * 4, o + 36)
    }

    protected fun uploadGround(s: ToyGround) {
        ground?.let { GLES30.glDeleteBuffers(2, intArrayOf(it.vbo, it.ibo), 0) }; if (texMap != 0 && groundOf != null) GLES30.glDeleteTextures(1, intArrayOf(texMap), 0)
        s.map.position(0); texMap = texture(ToyGround.MAP, ToyGround.MAP, s.map, false); val id = IntArray(2); GLES30.glGenBuffers(2, id, 0); s.ground.position(0); s.groundIx.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, s.ground.capacity() * 4, s.ground, GLES30.GL_STATIC_DRAW); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, id[1]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, s.groundCount * 2, s.groundIx, GLES30.GL_STATIC_DRAW)
        ground = GpuMesh(id[0], id[1], s.groundCount); groundOf = s
    }

    /** En attendant la ville : un ciel uni. */
    protected fun blank() { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, viewW, viewH); GLES30.glClearColor(0.62f, 0.84f, 0.97f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT) }

    // ------------------------------------------------------------------ pictogrammes
    /** Les photos demandées, deux par image au plus. */
    protected fun photos(book: KindBook, p: Prog) = repeat(2) { iconQueue.poll()?.let { k -> if (!icons.containsKey(k)) { icon(k, book.ALL[k], p); onIcon?.invoke(k) } } }
    protected open fun portrait(kind: Int) = near[kind]!!
    /** Photo de l'objet [k] (son maillage : [kind]) avec le programme [p] du jeu, pour l'écran. */
    private fun icon(kind: Int, k: BallKind, p: Prog) {
        if (fboIcon == 0) { texIcon = texture(ICON, ICON, null, false); fboIcon = target(texIcon); rbIcon = renderbuffer(GLES30.GL_DEPTH_COMPONENT24, ICON, ICON, 0); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbIcon); check("icon") }
        val g = portrait(kind)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboIcon); GLES30.glViewport(0, 0, ICON, ICON); GLES30.glClearColor(0f, 0f, 0f, 0f); GLES30.glColorMask(true, true, true, true); GLES30.glDepthMask(true); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glDisable(GLES30.GL_BLEND)
        val cy = (k.near.lo[1] + k.near.hi[1]) / 2f; val ex = (k.near.hi[0] - k.near.lo[0]) / 2f; val ez = (k.near.hi[2] - k.near.lo[2]) / 2f; val rad = max(max(k.h * 0.52f, 1e-3f), sqrt(ex * ex + ez * ez) * 0.98f); val d = rad / tan(11f * PI_F / 180f) * 1.04f; val star = k.id == "star"; val flat = star || k.h < 0.4f * max(ex, ez)
        val dx = if (star) 0.12f else 0.50f; val dy = if (star) 2.4f else if (flat) 1.75f else 0.36f; val dz = 0.80f; val l = 1f / sqrt(dx * dx + dy * dy + dz * dz); val e = floatArrayOf(dx * l * d, cy + dy * l * d, dz * l * d)
        Matrix.perspectiveM(proj, 0, 22f, 1f, d * 0.3f, d * 3f); Matrix.setLookAtM(view, 0, e[0], e[1], e[2], 0f, cy, 0f, 0f, 1f, 0f); Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        p.use(); p.f3("uSun", -0.42f, 0.76f, 0.50f); p.f3("uSunC", 2.3f, 2.1f, 1.8f); p.f3("uSky", 0.62f, 0.78f, 1f); p.f3("uGnd", 0.62f, 0.50f, 0.42f); p.f3("uZen", 0.35f, 0.62f, 0.95f); p.f3("uHor", 0.85f, 0.93f, 1f); p.f3("uEye", e); p.f4("uBall", 0f, -1e4f, 0f, 0f); p.f3("uBallC", 0f, 0f, 0f)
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
