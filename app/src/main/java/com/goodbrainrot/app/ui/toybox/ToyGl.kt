package com.goodbrainrot.app.ui.toybox

import com.goodbrainrot.app.ui.Quality
import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executors
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// Atelier de jouets — moteur de rendu (OpenGL ES 3.0). Une image : ombre portée, lointain flou (petite définition),
// scène nette (4 échantillons), lueurs, assemblage. Rien n'est partagé sous verrou avec l'interface : les shaders se
// compilent par petites étapes, une ou deux par image, et les maillages se construisent sur d'autres fils. Mettre en
// pause ou tourner l'appareil pendant le chargement n'attend donc jamais plus d'une étape.
// ===========================================================================

internal class ToyView(ctx: Context, val renderer: ToyRenderer) : PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 0, 0, 0)
        setPreserveEGLContextOnPause(true)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val s = sqrt(Quality.pixels(MAX_PX) / (w.toFloat() * h)).coerceAtMost(1f)
        holder.setFixedSize(max(1, (w * s).toInt()), max(1, (h * s).toInt()))
    }
    private companion object { const val MAX_PX = 1_600_000f }
}

/** Ce qu'un jeu fournit : ses maillages, sa mise en scène, son dessin. Tout est appelé sur le fil OpenGL, sauf [build]. */
internal interface ToyScene {
    /** Une tâche par maillage ; chacune tourne sur un fil de fond. */
    fun build(): List<() -> ToyMesh>
    /** Les maillages sont prêts, dans l'ordre de [build]. */
    fun ready(m: List<ToyMesh>)
    fun update(dt: Float, aspect: Float, g: ToyGfx)
    /** Objets qui portent une ombre. */
    fun casters(g: ToyGfx)
    /** Lointain, flou. */
    fun far(g: ToyGfx)
    fun main(g: ToyGfx)
}

internal class ToyCam {
    val eye = floatArrayOf(0f, 0f, 10f); val at = FloatArray(3); var fov = 40f; var near = 0.3f; var far = 220f; var roll = 0f
    val vp = FloatArray(16); private val v = FloatArray(16); private val p = FloatArray(16)
    val r = FloatArray(3); val u = FloatArray(3); val f = FloatArray(3); var aspect = 1f; var tanV = 1f
    fun solve(a: Float) {
        aspect = a; tanV = tan(fov * Math.PI.toFloat() / 360f)
        Matrix.setLookAtM(v, 0, eye[0], eye[1], eye[2], at[0], at[1], at[2], sin(roll), cos(roll), 0f)
        for (i in 0..2) { r[i] = v[i * 4]; u[i] = v[i * 4 + 1]; f[i] = -v[i * 4 + 2] }
        Matrix.perspectiveM(p, 0, fov, a, near, far); Matrix.multiplyMM(vp, 0, p, 0, v, 0)
    }
}

/** Lumière et ciel d'une image ; couleurs linéaires. */
internal class ToyLight {
    val key = floatArrayOf(0.4f, 0.75f, 0.55f); val keyCol = floatArrayOf(2.4f, 2.2f, 2f)
    val rim = floatArrayOf(-0.6f, 0.3f, -0.6f); val rimCol = floatArrayOf(1f, 1f, 1f)
    val sky = floatArrayOf(0.6f, 0.7f, 1f); val gnd = floatArrayOf(0.5f, 0.4f, 0.5f); val fog = floatArrayOf(0f, 0f, 0f, 0f)
    var expo = 0.8f; var shadowDark = 0.12f
    // ciel (déjà en couleurs d'écran)
    val top = FloatArray(3); val mid = FloatArray(3); val low = FloatArray(3); var horizon = 0f
    val halo = floatArrayOf(0f, 0f, -1f, 30f); val haloCol = FloatArray(4); val veil = FloatArray(4)
    // ombre portée : centre et demi-largeur de la zone couverte
    val focus = FloatArray(3); var reach = 6f
    var glow1 = 0.9f; var glow2 = 0.9f; var vignette = 0.35f
    val flash = FloatArray(4)
}

internal class ToyRenderer(private val scene: ToyScene, private val cache: ToyCache? = null) : GLSurfaceView.Renderer {
    /** Finesse de la scène, voir [ToyLevel] : elle suit le temps de dessin mesuré, et l'appareil la retrouve à la visite suivante. */
    @Volatile var level = 0
    private var slow = 0; private var quick = 0; private var ups = 0; private var frameNo = 0; private var sharpen = false
    @Volatile var failed = false; private set
    /** Vrai dès que des images complètes sont à l'écran. */
    @Volatile var ready = false; private set
    @Volatile var frozen = false
    private var w = 1; private var h = 1
    private val gfx = ToyGfx()
    @Volatile private var built: List<ToyMesh>? = null
    private var steps: ArrayDeque<() -> Boolean>? = null
    private var shown = 0; private var last = 0L; private var given = false
    private var stN = 0; private var stT = 0L; private var born = 0L
    private var sizing: ArrayDeque<() -> Unit>? = null; private var backAt = 0L

    @Volatile private var closed = false
    private val pool: java.util.concurrent.ExecutorService
    /** On ne reviendra pas : la préparation en cours s'arrête et les modèles sont rendus. */
    fun close() { closed = true; pool.shutdownNow(); built = null }

    init {
        val jobs = scene.build()
        pool = Executors.newFixedThreadPool(3) { r -> Thread(r, "toy-build").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }
        val out = arrayOfNulls<ToyMesh>(jobs.size); val left = java.util.concurrent.atomic.AtomicInteger(jobs.size); val t0 = System.nanoTime()
        fun sculpt() = jobs.forEachIndexed { i, job -> pool.execute {
            if (closed) return@execute
            try { out[i] = job() } catch (t: Throwable) { Log.e(TAG, "mesh $i", t); failed = true }
            if (closed) return@execute
            if (left.decrementAndGet() == 0 && !failed) {
                built = out.map { it!! }
                Log.i(TAG, "meshes ${jobs.size}, ${out.sumOf { it!!.count } / 3} triangles, ${(System.nanoTime() - t0) / 1_000_000} ms")
                cache?.write(built!!)
            }
            if (left.get() == 0) pool.shutdown()
        } }
        // les jouets d'une visite précédente, sinon on les sculpte
        pool.execute { val old = cache?.read(jobs.size); if (closed) Unit else if (old == null) try { sculpt() } catch (_: java.util.concurrent.RejectedExecutionException) { } else { built = old; Log.i(TAG, "meshes from cache, ${(System.nanoTime() - t0) / 1_000_000} ms"); pool.shutdown() } }
    }

    override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) { Log.i(TAG, "new graphics context"); sizing = null; ready = false; shown = 0; steps = gfx.begin(); given = false; last = 0L; born = System.nanoTime() }
    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        // au retour dans l'appli, la surface revient à la même taille : les images de travail sont encore là, on les garde
        if (gfx.sized && width == w && height == h) return
        w = max(1, width); h = max(1, height); gfx.sized = false; sizing = null
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = FramePacer.glTime()
        val q = steps
        if (failed || q == null) { clear(); return }
        val meshes = built
        if (q.isNotEmpty() || !given) {
            clear()
            try {
                val t0 = System.nanoTime()
                while (q.isNotEmpty() && System.nanoTime() - t0 < 5_000_000L) { if (!q.first()()) break; q.removeFirst() }
                if (q.isEmpty() && !given && meshes != null) { for (m in meshes) q.addLast { m.upload(); true }; scene.ready(meshes); given = true }
            } catch (t: Throwable) { Log.e(TAG, "load", t); failed = true }
            return
        }
        try {
            if (last != 0L && now - last > 1_000_000_000L && backAt == 0L) backAt = System.nanoTime()
            if (!gfx.sized) {
                // nouvelle taille : une image de travail à la fois, jamais plus de quelques millisecondes d'affilée ;
                // simple changement de finesse en jeu : d'un coup, pour ne pas montrer d'image vide
                val all = sharpen; val t0 = System.nanoTime(); val s = sizing ?: gfx.resize(w, h, level).also { sizing = it }
                while (s.isNotEmpty() && (all || System.nanoTime() - t0 < 5_000_000L)) s.removeFirst()()
                if (s.isNotEmpty()) { clear(); return }
                sizing = null; sharpen = false
            }
            val dt = if (last == 0L || frozen) 0f else ((now - last) / 1e9f).coerceIn(0f, 0.05f)
            if (now - last > 1_000_000_000L) { stN = 0; stT = now }      // (retour de pause : la cadence se mesure à neuf)
            last = now
            gfx.time += dt
            scene.update(dt, w.toFloat() / h, gfx)
            // une image sur vingt, on attend la carte graphique pour connaître le vrai temps de travail
            val probe = shown > 20 && ++frameNo % 20 == 0; var t0 = 0L
            if (probe) { GLES30.glFinish(); t0 = System.nanoTime() }
            gfx.frame(scene, dt)
            if (probe) { GLES30.glFinish(); adapt((System.nanoTime() - t0) / 1e6f) }
            if (backAt != 0L) { Log.i(TAG, "back after a pause: first image drawn in ${(System.nanoTime() - backAt) / 1_000_000} ms"); backAt = 0L }
        } catch (t: Throwable) { Log.e(TAG, "frame", t); failed = true }
        if (++shown == 3) { ready = true; Log.i(TAG, "ready ${(System.nanoTime() - born) / 1_000_000} ms after the surface") }
        stN++; if (stT == 0L) stT = now
        if (now - stT > 5_000_000_000L) {
            val fps = stN * 1e9f / (now - stT); Log.i(TAG, "%.1f fps %dx%d x%.2f, objects %s, thousands of triangles %s (shadow, far, scene)".format(java.util.Locale.ROOT, fps, w, h, ToyLevel.SCALE[level], gfx.draws.joinToString("+"), gfx.tris.joinToString("+") { "${it / 1000}" })); stN = 0; stT = now
        }
    }
    /** Moins d'une seconde trop lente suffit pour alléger ; il faut plusieurs secondes très à l'aise pour affiner, et une seule fois. */
    private fun adapt(ms: Float) {
        if (ms > 14f) { slow += if (ms > 24f) 2 else 1; quick = 0 } else if (ms < 6.5f) { quick++; slow = 0 } else { slow = max(0, slow - 1); quick = 0 }
        val to = if (slow >= 3 && level < ToyLevel.worst) level + 1 else if (quick >= 12 && level > 0 && ups < 1) { ups++; level - 1 } else return
        if (Quality.level(to, ToyLevel.LAST) != to) return
        Log.i(TAG, "level $level -> $to ($ms ms)"); slow = 0; quick = 0; level = to; sharpen = true; gfx.sized = false
    }
    private fun clear() { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glClearColor(0.13f, 0.12f, 0.3f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT) }

    companion object { const val TAG = "Toy" }
}

/** Les niveaux de finesse, du plus beau au plus léger ; celui qui convenait à cet appareil est gardé d'une visite à l'autre, et l'on retente un cran de mieux à chaque visite. */
internal object ToyLevel {
    val SCALE = floatArrayOf(1f, 0.86f, 0.76f, 0.68f, 0.60f, 0.50f)
    /** Le lissage des bords coûte peu sur un téléphone : seul le dernier recours s'en passe. */
    val SAMPLES = intArrayOf(4, 4, 4, 4, 4, 0)
    /** Part des coques de fourrure dessinées. */
    val FUR = floatArrayOf(1f, 0.88f, 0.76f, 0.64f, 0.55f, 0.45f)
    const val LAST = 5
    private fun modest(c: Context): Boolean { val a = c.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager ?: return false; val i = android.app.ActivityManager.MemoryInfo(); a.getMemoryInfo(i); return a.isLowRamDevice || i.totalMem < 4_300_000_000L }
    private fun prefs(c: Context) = c.getSharedPreferences("toybox", Context.MODE_PRIVATE)
    /** Le plus bas permis ici : un appareil correct garde toujours des bords lisses. */
    @Volatile var worst = LAST; private set
    fun recall(c: Context): Int { worst = if (modest(c)) LAST else LAST - 1; return prefs(c).getInt("level", -1).let { Quality.level(if (it in 0..LAST) (it - 1).coerceIn(0, worst) else if (modest(c)) 2 else 0, LAST) } }
    fun keep(c: Context, level: Int) { if (Quality.auto) prefs(c).edit().putInt("level", level).apply() }
}

private class Prog(val id: Int) {
    private val loc = HashMap<String, Int>()
    fun u(n: String): Int = loc.getOrPut(n) { GLES30.glGetUniformLocation(id, n) }
    fun use() = GLES30.glUseProgram(id)
}

/** Le pinceau donné aux scènes : programmes, passes, objets, lutins et particules. */
internal class ToyGfx {
    val cam = ToyCam(); val light = ToyLight(); val fx = ToyFx(); var time = 0f; var sized = false
    private val farCam = FloatArray(16)
    private val progs = arrayOfNulls<Prog>(P_N)
    private var noise = 0; private var shadowTex = 0; private var shadowFb = 0
    private var w = 1; private var h = 1; private var fullW = 1; private var fullH = 1; private var samples = 4
    private val fbs = IntArray(8); private val tex = IntArray(8); private val rbs = IntArray(4); private val tw = IntArray(8); private val th = IntArray(8)
    private var blank = 0
    private var pass = PASS_MAIN; private var vp = cam.vp; private var bound: Prog? = null; private var epoch = 0
    private val setAt = IntArray(P_N)
    private val lp = FloatArray(16); private val lv = FloatArray(16); private val lvp = FloatArray(16)
    private val sprites = Sprites(900)
    private val k3 = FloatArray(3)
    /** Objets et triangles dessinés dans la dernière image, par passe : ombre, lointain, scène. */
    val draws = IntArray(3); val tris = IntArray(3)
    private fun put(m: ToyMesh) { m.draw(); draws[pass]++; tris[pass] += m.count / 3 }

    // -------------------------------------------------------------- chargement, étape par étape
    fun begin(): ArrayDeque<() -> Boolean> {
        val q = ArrayDeque<() -> Boolean>()
        for (i in progs.indices) progs[i] = null
        sized = false; bound = null; sprites.reset()
        java.util.Arrays.fill(fbs, 0); java.util.Arrays.fill(tex, 0); java.util.Arrays.fill(rbs, 0)
        var parallel = false
        q.addLast { val e = GLES30.glGetString(GLES30.GL_EXTENSIONS) ?: ""; parallel = "parallel_shader_compile" in e; true }
        val v = ToyShaders
        val src = arrayOf(
            v.toyVs(false, false, false) to v.toyFs(false), v.toyVs(true, false, false) to v.toyFs(false), v.toyVs(true, true, false) to v.toyFs(true),
            v.toyVs(false, false, true) to v.DEPTH_FS, v.toyVs(true, false, true) to v.DEPTH_FS,
            v.QUAD_VS to v.SKY_FS, v.SPRITE_VS to v.SPRITE_FS, v.QUAD_VS to v.DOWN_FS, v.QUAD_VS to v.BLUR_FS, v.QUAD_VS to v.COPY_FS, v.QUAD_VS to v.FINAL_FS
        )
        val sh = IntArray(P_N * 2); val pr = IntArray(P_N); val st = IntArray(1)
        var since = 0L
        /** Le pilote compile encore ? S'il ne sait pas répondre, ou ne répond jamais oui, on cesse de lui demander. */
        fun waiting(obj: Int, program: Boolean): Boolean {
            if (!parallel) return false
            st[0] = -1
            if (program) GLES30.glGetProgramiv(obj, COMPLETION, st, 0) else GLES30.glGetShaderiv(obj, COMPLETION, st, 0)
            val err = GLES30.glGetError(); val now = System.nanoTime(); if (since == 0L) since = now
            if (st[0] < 0 || err != 0 || now - since > 2_500_000_000L) { Log.i(ToyRenderer.TAG, "compile status unusable (${st[0]}, $err)"); parallel = false; return false }
            return st[0] == 0
        }
        for (i in 0 until P_N) {
            fun compile(k: Int, type: Int, s: String) = q.addLast { sh[k] = GLES30.glCreateShader(type); GLES30.glShaderSource(sh[k], s); GLES30.glCompileShader(sh[k]); true }
            compile(i * 2, GLES30.GL_VERTEX_SHADER, src[i].first); compile(i * 2 + 1, GLES30.GL_FRAGMENT_SHADER, src[i].second)
        }
        for (i in 0 until P_N) {
            q.addLast {
                if (waiting(sh[i * 2], false) || waiting(sh[i * 2 + 1], false)) false else {
                    for (k in 0..1) { GLES30.glGetShaderiv(sh[i * 2 + k], GLES30.GL_COMPILE_STATUS, st, 0); check(st[0] != 0) { "shader $i.$k: " + GLES30.glGetShaderInfoLog(sh[i * 2 + k]) } }
                    pr[i] = GLES30.glCreateProgram(); GLES30.glAttachShader(pr[i], sh[i * 2]); GLES30.glAttachShader(pr[i], sh[i * 2 + 1]); GLES30.glLinkProgram(pr[i]); true
                }
            }
        }
        for (i in 0 until P_N) q.addLast {
            if (waiting(pr[i], true)) false else {
                GLES30.glGetProgramiv(pr[i], GLES30.GL_LINK_STATUS, st, 0); check(st[0] != 0) { "program $i: " + GLES30.glGetProgramInfoLog(pr[i]) }
                progs[i] = Prog(pr[i]); GLES30.glDeleteShader(sh[i * 2]); GLES30.glDeleteShader(sh[i * 2 + 1]); true
            }
        }
        q.addLast { noise = noiseTex(); true }
        q.addLast {
            val a = IntArray(1); GLES30.glGenVertexArrays(1, a, 0); blank = a[0]
            GLES30.glGenTextures(1, a, 0); shadowTex = a[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
            GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, GLES30.GL_DEPTH_COMPONENT24, SH, SH)
            filt(GLES30.GL_TEXTURE_2D, GLES30.GL_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL)
            GLES30.glGenFramebuffers(1, a, 0); shadowFb = a[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFb)
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shadowTex, 0)
            GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0); full(); true
        }
        return q
    }
    private fun full() { val s = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER); check(s == GLES30.GL_FRAMEBUFFER_COMPLETE) { "framebuffer $s" } }
    private fun filt(t: Int, f: Int) {
        GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_MIN_FILTER, f); GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE); GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }
    /** Bruit 3D qui se répète : r nuageux, g grains, b brins (cellules rondes, pour la fourrure). */
    private fun noiseTex(): Int {
        val n = 32; val b = ByteBuffer.allocateDirect(n * n * n * 4); val rnd = java.util.Random(7)
        val c = 4; val lat = FloatArray(c * c * c) { rnd.nextFloat() }; val lat2 = FloatArray(512) { rnd.nextFloat() }
        fun v(l: FloatArray, s: Int, x: Float, y: Float, z: Float): Float {
            val i = x.toInt(); val j = y.toInt(); val k = z.toInt(); fun e(t: Float) = t * t * (3f - 2f * t)
            val fx = e(x - i); val fy = e(y - j); val fz = e(z - k); fun g(a: Int, bb: Int, d: Int) = l[((i + a) % s) + ((j + bb) % s) * s + ((k + d) % s) * s * s]
            fun m(a: Float, d: Float, t: Float) = a + (d - a) * t
            return m(m(m(g(0, 0, 0), g(1, 0, 0), fx), m(g(0, 1, 0), g(1, 1, 0), fx), fy), m(m(g(0, 0, 1), g(1, 0, 1), fx), m(g(0, 1, 1), g(1, 1, 1), fx), fy), fz)
        }
        for (z in 0 until n) for (y in 0 until n) for (x in 0 until n) {
            val a = v(lat, 4, x / 8f, y / 8f, z / 8f) * 0.65f + v(lat2, 8, x / 4f, y / 4f, z / 4f) * 0.35f
            b.put((a * 255).toInt().toByte()); b.put(rnd.nextInt(256).toByte())
            // un brin par bloc de 2 : lisse d'un bloc à l'autre, jamais aligné
            b.put(rnd.nextInt(256).toByte()); b.put(-1)
        }
        b.position(0)
        val t = IntArray(1); GLES30.glGenTextures(1, t, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, t[0])
        GLES30.glTexImage3D(GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGBA8, n, n, n, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, b)
        for (p in intArrayOf(GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_TEXTURE_WRAP_R)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, p, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        return t[0]
    }

    /** Niveau de finesse en cours (voir [ToyLevel]) : une scène peut alléger ses objets avec lui. */
    var level = 0; private set
    /** Seul l'assemblage final est à la taille de l'écran. */
    fun resize(nw: Int, nh: Int, lv: Int): ArrayDeque<() -> Unit> { val q = ArrayDeque<() -> Unit>(); q.addLast {
        level = lv; val k = ToyLevel.SCALE[lv]
        fullW = nw; fullH = nh; w = max(2, (nw * k).toInt()); h = max(2, (nh * k).toInt())
        if (fbs[0] != 0) { GLES30.glDeleteFramebuffers(8, fbs, 0); GLES30.glDeleteTextures(8, tex, 0); GLES30.glDeleteRenderbuffers(4, rbs, 0) }
        GLES30.glGenFramebuffers(8, fbs, 0); GLES30.glGenTextures(8, tex, 0); GLES30.glGenRenderbuffers(4, rbs, 0)
        // 0 net (multi-échantillonné), 1 net résolu, 2-3 lointain, 4-5 lueur proche, 6-7 lueur large
        val dv = intArrayOf(1, 1, 3, 3, 4, 4, 12, 12)
        val m = IntArray(1); GLES30.glGetIntegerv(GLES30.GL_MAX_SAMPLES, m, 0); samples = m[0].coerceAtMost(ToyLevel.SAMPLES[lv])
        for (i in 0..7) { tw[i] = max(2, w / dv[i]); th[i] = max(2, h / dv[i]) }
        }
        for (i in 0..7) q.addLast {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbs[i])
            if (i == 0) {
                rb(0, GLES30.GL_RGBA8, GLES30.GL_COLOR_ATTACHMENT0, samples, 0); rb(1, GLES30.GL_DEPTH_COMPONENT24, GLES30.GL_DEPTH_ATTACHMENT, samples, 0)
            } else {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[i]); GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, GLES30.GL_RGBA8, tw[i], th[i]); filt(GLES30.GL_TEXTURE_2D, GLES30.GL_LINEAR)
                GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, tex[i], 0)
                if (i == 2) rb(2, GLES30.GL_DEPTH_COMPONENT24, GLES30.GL_DEPTH_ATTACHMENT, 0, 2)
            }
            full()
        }
        q.addLast { sized = true }; return q
    }
    private fun rb(i: Int, fmt: Int, at: Int, s: Int, t: Int) {
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, rbs[i]); GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, s, fmt, tw[t], th[t])
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, at, GLES30.GL_RENDERBUFFER, rbs[i])
    }

    // -------------------------------------------------------------- une image
    fun frame(s: ToyScene, dt: Float) {
        epoch++; bound = null; java.util.Arrays.fill(draws, 0); java.util.Arrays.fill(tris, 0)
        norm(light.key); norm(light.rim)
        GLES30.glDisable(GLES30.GL_BLEND); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_CULL_FACE)
        // ombre
        val f = light.focus; val k = light.key; val d = 30f; val r = light.reach
        Matrix.setLookAtM(lv, 0, f[0] + k[0] * d, f[1] + k[1] * d, f[2] + k[2] * d, f[0], f[1], f[2], 0f, if (k[1] > 0.95f) 0f else 1f, if (k[1] > 0.95f) 1f else 0f)
        // calée sur la grille de la carte : l'ombre ne fourmille pas quand la caméra avance
        val tx = 2f * r / SH; lv[12] = Math.round(lv[12] / tx) * tx; lv[13] = Math.round(lv[13] / tx) * tx
        Matrix.orthoM(lp, 0, -r, r, -r, r, 1f, 60f); Matrix.multiplyMM(lvp, 0, lp, 0, lv, 0)
        pass = PASS_SHADOW; vp = lvp
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFb); GLES30.glViewport(0, 0, SH, SH); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(1.5f, 3f)
        s.casters(this); GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        // lointain
        pass = PASS_FAR; vp = cam.vp; epoch++
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbs[2]); GLES30.glViewport(0, 0, tw[2], th[2]); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        sky(); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(true); s.far(this); flush()
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(false)
        blur(2, 3, 1f)
        // scène
        pass = PASS_MAIN; epoch++
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbs[0]); GLES30.glViewport(0, 0, w, h); GLES30.glDepthMask(true); GLES30.glClearColor(0f, 0f, 0f, 0f); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT or GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glDepthMask(false); post(P_COPY, tex[2]); tri()
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(true); bound = null
        s.main(this); fx.draw(this, dt); flush()
        // lueurs et assemblage
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(false)
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fbs[0]); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fbs[1])
        GLES30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST)
        GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT), 0)
        down(1, 4, 0f); blur(4, 5, 1f); down(4, 6, 1f); blur(6, 7, 1f); blur(6, 7, 1f)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, fullW, fullH)
        val p = post(P_FINAL, tex[1]); bindTex(1, tex[4], p, "uB1"); bindTex(2, tex[6], p, "uB2")
        GLES30.glUniform3f(p.u("uK"), light.glow1, light.glow2, light.vignette); GLES30.glUniform4fv(p.u("uFlash"), 1, light.flash, 0); tri()
        GLES30.glBindVertexArray(0)
    }
    private fun norm(v: FloatArray) { val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-6f); v[0] /= l; v[1] /= l; v[2] /= l }
    private fun tri() { GLES30.glBindVertexArray(blank); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3) }
    private fun bindTex(unit: Int, t: Int, p: Prog, name: String) { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t); GLES30.glUniform1i(p.u(name), unit); GLES30.glActiveTexture(GLES30.GL_TEXTURE0) }
    private fun post(i: Int, t: Int): Prog { val p = progs[i]!!; p.use(); bound = null; bindTex(0, t, p, "uTex"); return p }
    private fun down(a: Int, b: Int, keep: Float) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbs[b]); GLES30.glViewport(0, 0, tw[b], th[b])
        val p = post(P_DOWN, tex[a]); GLES30.glUniform2f(p.u("uPx"), 1f / tw[a], 1f / th[a]); GLES30.glUniform1f(p.u("uKeep"), keep); tri()
    }
    private fun blur(a: Int, b: Int, k: Float) {
        GLES30.glViewport(0, 0, tw[a], th[a])
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbs[b]); var p = post(P_BLUR, tex[a]); GLES30.glUniform2f(p.u("uPx"), k / tw[a], 0f); tri()
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbs[a]); p = post(P_BLUR, tex[b]); GLES30.glUniform2f(p.u("uPx"), 0f, k / th[a]); tri()
    }
    private fun sky() {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(false)
        val p = progs[P_SKY]!!; p.use(); bound = null; val c = cam; val tv = c.tanV; val thz = tv * c.aspect; val l = light
        GLES30.glUniform3f(p.u("uR"), c.r[0] * thz, c.r[1] * thz, c.r[2] * thz); GLES30.glUniform3f(p.u("uU"), c.u[0] * tv, c.u[1] * tv, c.u[2] * tv); GLES30.glUniform3fv(p.u("uF"), 1, c.f, 0)
        GLES30.glUniform3fv(p.u("uTop"), 1, l.top, 0); GLES30.glUniform3fv(p.u("uMid"), 1, l.mid, 0); GLES30.glUniform3fv(p.u("uLow"), 1, l.low, 0)
        GLES30.glUniform4fv(p.u("uHalo"), 1, l.halo, 0); GLES30.glUniform4fv(p.u("uHaloCol"), 1, l.haloCol, 0); GLES30.glUniform4fv(p.u("uVeil"), 1, l.veil, 0); GLES30.glUniform1f(p.u("uHor"), l.horizon)
        noiseAt(p, 2); tri()
    }
    private fun noiseAt(p: Prog, unit: Int) { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit); GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, noise); GLES30.glUniform1i(p.u("uNoise"), unit); GLES30.glActiveTexture(GLES30.GL_TEXTURE0) }

    /** Un objet de rayon [r] à la hauteur [y] ou à l'abscisse [x], profondeur [z], entre-t-il dans l'image ? (caméra peu inclinée) */
    fun seesY(y: Float, z: Float, r: Float): Boolean { val c = cam; val k = (c.eye[2] - z) / (c.eye[2] - c.at[2]).coerceAtLeast(0.1f); return kotlin.math.abs(y - (c.eye[1] + (c.at[1] - c.eye[1]) * k)) < (c.eye[2] - z) * c.tanV * 1.04f + r }
    fun seesX(x: Float, z: Float, r: Float): Boolean { val c = cam; val k = (c.eye[2] - z) / (c.eye[2] - c.at[2]).coerceAtLeast(0.1f); return kotlin.math.abs(x - (c.eye[0] + (c.at[0] - c.eye[0]) * k)) < (c.eye[2] - z) * c.tanV * c.aspect * 1.06f + r }

    // -------------------------------------------------------------- objets
    /** Réglages du prochain dessin, remis à zéro après lui. */
    val tint = floatArrayOf(1f, 1f, 1f, 1f); var glow = 0f; var glowGain = 0f
    val eye = FloatArray(4); val lid = floatArrayOf(0f, 0f, 0f, 2f)
    /** Grain de surface : force, échelle, échelle et force des paillettes (reste en place jusqu'à changement). */
    val grain = FloatArray(4)
    val sway = FloatArray(3)

    fun tint(rgb: Int, k: Float = 1f): ToyGfx { tint[0] = ((rgb shr 16) and 255) / 255f * k; tint[1] = ((rgb shr 8) and 255) / 255f * k; tint[2] = (rgb and 255) / 255f * k; return this }
    fun glow(g: Float, gain: Float = 0f): ToyGfx { glow = g; glowGain = gain; return this }

    private fun begin(i: Int): Prog {
        val p = progs[i]!!
        if (bound !== p) { p.use(); bound = p }
        if (setAt[i] != epoch) {
            setAt[i] = epoch; GLES30.glUniformMatrix4fv(p.u("uVP"), 1, false, vp, 0)
            if (pass != PASS_SHADOW) {
                val l = light
                GLES30.glUniform3fv(p.u("uKey"), 1, l.key, 0); GLES30.glUniform3fv(p.u("uKeyCol"), 1, l.keyCol, 0); GLES30.glUniform3fv(p.u("uRim"), 1, l.rim, 0); GLES30.glUniform3fv(p.u("uRimCol"), 1, l.rimCol, 0)
                GLES30.glUniform3fv(p.u("uSky"), 1, l.sky, 0); GLES30.glUniform3fv(p.u("uGnd"), 1, l.gnd, 0); GLES30.glUniform3fv(p.u("uEyeP"), 1, cam.eye, 0); GLES30.glUniform4fv(p.u("uFog"), 1, l.fog, 0); GLES30.glUniform1f(p.u("uExpo"), l.expo)
                GLES30.glUniformMatrix4fv(p.u("uShadowM"), 1, false, lvp, 0); GLES30.glUniform3f(p.u("uShadowP"), 1f / SH, l.reach * 0.004f, l.shadowDark)
                bindTex(1, shadowTex, p, "uShadow"); noiseAt(p, 2)
            }
        }
        return p
    }
    private fun look(p: Prog) {
        GLES30.glUniform4fv(p.u("uTint"), 1, tint, 0); GLES30.glUniform2f(p.u("uGlow"), glow, glowGain); GLES30.glUniform4fv(p.u("uEye"), 1, eye, 0); GLES30.glUniform4fv(p.u("uLid"), 1, lid, 0); GLES30.glUniform4fv(p.u("uGrain"), 1, grain, 0)
    }
    private fun rest() { tint[0] = 1f; tint[1] = 1f; tint[2] = 1f; glow = 0f; glowGain = 0f; eye[3] = 0f }

    fun draw(m: ToyMesh, model: FloatArray) {
        val p = begin(if (pass == PASS_SHADOW) P_DEPTH else P_TOY)
        GLES30.glUniformMatrix4fv(p.u("uModel"), 1, false, model, 0)
        if (pass != PASS_SHADOW) look(p)
        put(m); rest()
    }
    fun draw(m: ToyMesh, model: FloatArray, rig: ToyRig) {
        val p = begin(if (pass == PASS_SHADOW) P_DEPTH_SKIN else P_SKIN)
        GLES30.glUniformMatrix4fv(p.u("uModel"), 1, false, model, 0); GLES30.glUniform4fv(p.u("uBone"), rig.n * 3, rig.rows, 0)
        if (pass != PASS_SHADOW) look(p)
        put(m); rest()
    }
    /** Fourrure : [layers] coques de plus en plus clairsemées ; la longueur vient de la matière de chaque point. */
    fun fur(m: ToyMesh, model: FloatArray, rig: ToyRig, length: Float, layers: Int, scale: Float, droop: Float) {
        if (pass == PASS_SHADOW) { draw(m, model, rig); return }
        val p = begin(P_FUR)
        GLES30.glUniformMatrix4fv(p.u("uModel"), 1, false, model, 0); GLES30.glUniform4fv(p.u("uBone"), rig.n * 3, rig.rows, 0)
        look(p); GLES30.glUniform1f(p.u("uFurScale"), scale); GLES30.glUniform3fv(p.u("uSway"), 1, sway, 0)
        val n = max(5, Math.round(layers * ToyLevel.FUR[level]))
        for (i in 0..n) { GLES30.glUniform4f(p.u("uShell"), i / n.toFloat(), length, 0f, droop); put(m) }
        rest()
    }

    // -------------------------------------------------------------- lutins
    /** Lutin face à la caméra ; [add] 0 = couvrant, 1 = lumière ajoutée. */
    fun sprite(x: Float, y: Float, z: Float, s: Float, kind: Int, r: Float, g: Float, b: Float, a: Float, add: Float = 1f, rot: Float = 0f, sx: Float = 1f) {
        val c = cos(rot) * s; val n = sin(rot) * s; val u = cam.u; val q = cam.r
        sprites.quad(x, y, z, (q[0] * c + u[0] * n) * sx, (q[1] * c + u[1] * n) * sx, (q[2] * c + u[2] * n) * sx, -q[0] * n + u[0] * c, -q[1] * n + u[1] * c, -q[2] * n + u[2] * c, kind, r * a, g * a, b * a, a * (1f - add))
    }
    /** Lutin posé à plat, ou couché sur une pente : [dx] et [dz], ce que le sol monte par mètre vers la droite et vers l'oeil. */
    fun decal(x: Float, y: Float, z: Float, sx: Float, sz: Float, kind: Int, r: Float, g: Float, b: Float, a: Float, add: Float = 0f, dx: Float = 0f, dz: Float = 0f) =
        sprites.quad(x, y, z, sx, sx * dx, 0f, 0f, -sz * dz, -sz, kind, r * a, g * a, b * a, a * (1f - add))
    fun flush() {
        if (sprites.n == 0) return
        val p = progs[P_SPRITE]!!; p.use(); bound = null; GLES30.glUniformMatrix4fv(p.u("uVP"), 1, false, vp, 0)
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFuncSeparate(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE); GLES30.glDepthMask(false)
        sprites.flush(); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDepthMask(true)
    }

    private companion object {
        const val COMPLETION = 0x91B1; const val SH = 1280
        const val PASS_SHADOW = 0; const val PASS_FAR = 1; const val PASS_MAIN = 2
        const val P_TOY = 0; const val P_SKIN = 1; const val P_FUR = 2; const val P_DEPTH = 3; const val P_DEPTH_SKIN = 4; const val P_SKY = 5; const val P_SPRITE = 6
        const val P_DOWN = 7; const val P_BLUR = 8; const val P_COPY = 9; const val P_FINAL = 10; const val P_N = 11
    }
}

private class Sprites(private val max: Int) {
    var n = 0; private var vao = 0; private var vbo = 0
    private val f = FloatArray(max * 40)
    private val fb: FloatBuffer = ByteBuffer.allocateDirect(f.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    fun reset() { vao = 0; n = 0 }
    private fun put(o: Int, x: Float, y: Float, z: Float, u: Float, v: Float, k: Float, r: Float, g: Float, b: Float, a: Float) {
        f[o] = x; f[o + 1] = y; f[o + 2] = z; f[o + 3] = u; f[o + 4] = v; f[o + 5] = k; f[o + 6] = r; f[o + 7] = g; f[o + 8] = b; f[o + 9] = a
    }
    fun quad(x: Float, y: Float, z: Float, ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, kind: Int, r: Float, g: Float, b: Float, a: Float) {
        if (n >= max) return
        val o = n++ * 40; val k = kind.toFloat()
        put(o, x - ax - bx, y - ay - by, z - az - bz, -1f, -1f, k, r, g, b, a); put(o + 10, x + ax - bx, y + ay - by, z + az - bz, 1f, -1f, k, r, g, b, a)
        put(o + 20, x + ax + bx, y + ay + by, z + az + bz, 1f, 1f, k, r, g, b, a); put(o + 30, x - ax + bx, y - ay + by, z - az + bz, -1f, 1f, k, r, g, b, a)
    }
    fun flush() {
        if (vao == 0) {
            val a = IntArray(2); GLES30.glGenVertexArrays(1, a, 0); vao = a[0]; GLES30.glGenBuffers(2, a, 0); vbo = a[0]
            GLES30.glBindVertexArray(vao); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, f.size * 4, null, GLES30.GL_DYNAMIC_DRAW)
            for (i in 0..2) GLES30.glEnableVertexAttribArray(i)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 40, 0); GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 40, 12); GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, 40, 24)
            val ix = ShortArray(max * 6); for (q in 0 until max) { val o = q * 6; val b = q * 4; ix[o] = b.toShort(); ix[o + 1] = (b + 1).toShort(); ix[o + 2] = (b + 2).toShort(); ix[o + 3] = b.toShort(); ix[o + 4] = (b + 2).toShort(); ix[o + 5] = (b + 3).toShort() }
            val sb = ByteBuffer.allocateDirect(ix.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); sb.put(ix).position(0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, a[1]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, ix.size * 2, sb, GLES30.GL_STATIC_DRAW)
        }
        fb.position(0); fb.put(f, 0, n * 40); fb.position(0)
        GLES30.glBindVertexArray(vao); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo); GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, n * 160, fb)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, n * 6, GLES30.GL_UNSIGNED_SHORT, 0); n = 0
    }
}

/** Particules : étincelles, bouffées, confettis, anneaux. */
internal class ToyFx {
    private val n = 420; private val p = FloatArray(n * 14); private val kind = IntArray(n); private var next = 0; private var seed = 77L
    fun rnd(): Float { seed = seed * 6364136223846793005L + 1442695040888963407L; return ((seed ushr 40) and 0xFFFFFF) / 16777216f }
    fun rnd(a: Float, b: Float) = a + (b - a) * rnd()
    /** [grow] : taille gagnée par seconde ; [add] : 1 lumière, 0 matière. */
    fun emit(k: Int, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, size: Float, r: Float, g: Float, b: Float, add: Float = 1f, grav: Float = 0f, grow: Float = 0f) {
        val i = next; next = (next + 1) % n; val o = i * 14; kind[i] = k
        p[o] = x; p[o + 1] = y; p[o + 2] = z; p[o + 3] = vx; p[o + 4] = vy; p[o + 5] = vz; p[o + 6] = life; p[o + 7] = life; p[o + 8] = size; p[o + 9] = r; p[o + 10] = g; p[o + 11] = b; p[o + 12] = grav; p[o + 13] = if (add > 0.5f) grow + 100f else grow
    }
    fun burst(count: Int, x: Float, y: Float, z: Float, speed: Float, size: Float, r: Float, g: Float, b: Float, k: Int = 1, grav: Float = 3f, add: Float = 1f, life: Float = 0.9f) = repeat(count) {
        val a = rnd() * 6.2832f; val s = speed * rnd(0.4f, 1f)
        emit(k, x, y, z, cos(a) * s, sin(a) * s + speed * 0.25f, rnd(-0.5f, 0.5f) * s, life * rnd(0.6f, 1.2f), size * rnd(0.6f, 1.3f), r, g, b, add, grav)
    }
    fun confetti(count: Int, x: Float, y: Float, z: Float, speed: Float, size: Float) = repeat(count) {
        val c = CONF[(rnd() * CONF.size).toInt().coerceAtMost(CONF.size - 1)]; val a = rnd(0.5f, 2.64f); val s = speed * rnd(0.4f, 1f)
        emit(4, x, y, z, cos(a) * s, sin(a) * s, rnd(-0.4f, 0.4f) * s, rnd(1.4f, 2.6f), size * rnd(0.7f, 1.2f), c[0], c[1], c[2], 0f, 5f)
    }
    fun draw(g: ToyGfx, dt: Float) {
        for (i in 0 until n) {
            val o = i * 14; if (p[o + 6] <= 0f) continue
            p[o + 6] -= dt; val t = (p[o + 6] / p[o + 7]).coerceIn(0f, 1f); val add = if (p[o + 13] > 50f) 1f else 0f; val grow = p[o + 13] - add * 100f
            val drag = 1f - dt * (if (kind[i] == 4) 1.6f else 1.1f); p[o + 3] *= drag; p[o + 5] *= drag; p[o + 4] = p[o + 4] * drag - p[o + 12] * dt
            p[o] += p[o + 3] * dt; p[o + 1] += p[o + 4] * dt; p[o + 2] += p[o + 5] * dt; p[o + 8] += grow * dt
            val a = if (kind[i] == 3) t * 0.8f else minOf(1f, t * 2.2f); val s = p[o + 8] * (if (kind[i] == 1 || kind[i] == 0) 0.35f + 0.65f * t else 1f)
            val spin = (i * 1.7f + t * (4f + i % 5)) * (if (kind[i] == 4) 1f else 0.25f)
            g.sprite(p[o], p[o + 1], p[o + 2], s, kind[i], p[o + 9], p[o + 10], p[o + 11], a, add, spin, if (kind[i] == 4) 0.25f + 0.75f * kotlin.math.abs(cos(spin * 1.7f)) else 1f)
        }
    }
    private companion object {
        val CONF = arrayOf(floatArrayOf(1f, 0.42f, 0.55f), floatArrayOf(1f, 0.8f, 0.25f), floatArrayOf(0.37f, 0.83f, 0.54f), floatArrayOf(0.35f, 0.7f, 1f), floatArrayOf(0.7f, 0.53f, 1f))
    }
}
