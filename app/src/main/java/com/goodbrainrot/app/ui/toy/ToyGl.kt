package com.goodbrainrot.app.ui.toy

import com.goodbrainrot.app.ui.Quality
import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLContext
import android.opengl.GLES20
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import com.goodbrainrot.app.ui.garden.FxBatch
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.SV
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Vue d'une scène de jouets : OpenGL ES 3, définition plafonnée (l'antialiasing garde des bords nets). */
internal class ToyView(ctx: Context, val scene: ToyScene) : PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 0, 0, 0)
        setPreserveEGLContextOnPause(true)
        setRenderer(scene)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
    override fun onAttachedToWindow() { scene.enter(); super.onAttachedToWindow() }
    override fun onDetachedFromWindow() { scene.leave(); super.onDetachedFromWindow() }
    override fun helper() = scene.helper
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val px = w.toFloat() * h
        val most = Quality.pixels(MAX_PX); val s = if (px > most) sqrt(most / px) else 1f
        holder.setFixedSize(max(1, (w * s).toInt()), max(1, (h * s).toInt()))
    }
    private companion object { const val MAX_PX = 1_700_000f }
}

/** Matière donnée aux sommets ajoutés par [block] : [gloss] brillance (0 mat … 1 verni), [glow] lumière propre. */
internal inline fun MB.mat(gloss: Float, glow: Float = 0f, block: () -> Unit) {
    val s = nv; block()
    for (k in s until nv) { v[k * SV + 6] = gloss; v[k * SV + 7] = glow }
}

/** Maillage à peau souple : pour chaque sommet, trois os et leurs poids, puis la matière (voir ToyShaders.VERT). */
internal open class SkinMesh(v: FloatArray, ix: ShortArray, private val w: FloatArray) : SMesh(v, ix) {
    private var buf = 0; private var at = -1
    override fun bind(g: Int) {
        super.bind(g)
        if (at != g) {
            val id = IntArray(1); GLES20.glGenBuffers(1, id, 0); buf = id[0]; at = g
            val fb = ByteBuffer.allocateDirect(w.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); fb.put(w).position(0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buf); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, w.size * 4, fb, GLES20.GL_STATIC_DRAW)
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buf)
        for (k in 0..1) { GLES20.glEnableVertexAttribArray(5 + k); GLES20.glVertexAttribPointer(5 + k, 4, GLES20.GL_FLOAT, false, 32, k * 16) }
    }
    override fun draw() { super.draw(); GLES20.glDisableVertexAttribArray(5); GLES20.glDisableVertexAttribArray(6) }
    /** Combien d'indices, au début, portent du poil ; [fur] les dessine [layers] fois, [each] règle chaque couche (0 exclu … 1). */
    var furry = 0
    inline fun fur(g: Int, layers: Int, each: (Float) -> Unit) {
        if (furry == 0) return
        bind(g); for (k in 1..layers) { each(k.toFloat() / layers); GLES20.glDrawElements(GLES20.GL_TRIANGLES, furry, GLES20.GL_UNSIGNED_SHORT, 0) }
        GLES20.glDisableVertexAttribArray(5); GLES20.glDisableVertexAttribArray(6)
    }
}

/** Programme et ses uniformes, relevés une fois. */
internal class ToyProg(val id: Int) {
    private val loc = HashMap<String, Int>()
    fun u(n: String): Int = loc.getOrPut(n) { GLES20.glGetUniformLocation(id, n) }
    fun use() = GLES20.glUseProgram(id)
}

/** Éclairage d'une scène ; tout se règle à chaque image. */
internal class ToyLight {
    val keyDir = floatArrayOf(0.35f, 0.8f, 0.5f); val keyCol = floatArrayOf(2.4f, 2.2f, 2.0f)
    val sky = floatArrayOf(0.5f, 0.55f, 0.7f); val ground = floatArrayOf(0.25f, 0.2f, 0.2f); val rim = floatArrayOf(0.2f, 0.2f, 0.3f)
    val fog = floatArrayOf(0.5f, 0.6f, 0.8f); var fogK = 0f; var fogStart = 10f; var expo = 0.62f
    /** Quatre projecteurs : position, direction + cosinus de l'ouverture, couleur (noire = éteint). */
    val spotPos = FloatArray(16); val spotDir = FloatArray(16) { if (it % 4 == 3) 0.9f else 0f }; val spotCol = FloatArray(12)
    /** Boules d'ombre de contact (x, y, z, rayon) ; la première de rayon nul arrête la liste. */
    val balls = FloatArray(40)
    /** Halo, vignette, saturation, fondu ; couleur du fondu. */
    val grade = floatArrayOf(0.9f, 0.25f, 1.08f, 0f); val fade = floatArrayOf(0f, 0f, 0f)
    /** Zone nette : de [focusNear] à [focusFar] ; [blurNear], [blurFar] = flou par mètre au-delà. */
    var focusNear = 0f; var focusFar = 1e4f; var blurNear = 0f; var blurFar = 0f
    /** Flou le plus fort du lointain (0..1). */
    var blurMax = 1f
    fun spot(i: Int, x: Float, y: Float, z: Float, tx: Float, ty: Float, tz: Float, open: Float, r: Float, g: Float, b: Float) {
        var dx = tx - x; var dy = ty - y; var dz = tz - z; val l = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f); dx /= l; dy /= l; dz /= l
        spotPos[i * 4] = x; spotPos[i * 4 + 1] = y; spotPos[i * 4 + 2] = z
        spotDir[i * 4] = dx; spotDir[i * 4 + 1] = dy; spotDir[i * 4 + 2] = dz; spotDir[i * 4 + 3] = cos(open)
        spotCol[i * 3] = r; spotCol[i * 3 + 1] = g; spotCol[i * 3 + 2] = b
    }
    fun set(a: FloatArray, r: Float, g: Float, b: Float) { a[0] = r; a[1] = g; a[2] = b }
}

/**
 * Base d'une scène de jouets. La sous-classe fabrique ses maillages dans [build] (fil d'arrière-plan), puis à chaque image
 * remplit la liste des objets dans [frame] ; ils sont dessinés deux fois (ombres, image), et une troisième fois à l'envers
 * sous un sol verni s'il y en a un ([mirrorY]). Aucune allocation par image. Si le téléphone refuse un programme ou un
 * tampon, [failed] passe à vrai et l'écran montre son dessin de secours.
 *
 * Les programmes sont compilés sur un fil à part, dans un second contexte OpenGL qui partage les siens avec la vue : ni
 * l'interface (qui attend la première image d'une vue) ni le fil de rendu ne se figent pendant le chargement. Un
 * téléphone qui refuse ce partage les compile un par image.
 */
internal abstract class ToyScene(private val tag: String) : GLSurfaceView.Renderer {
    @Volatile var failed = false; private set
    @Volatile var ready = false; private set
    @Volatile private var closed = false
    /** Écran quitté : le chargement en cours s'arrête à la prochaine étape. */
    fun leave() { closed = true }
    fun enter() { closed = false }
    /** Images dessinées depuis que la scène est prête (l'écran lève le voile après quelques-unes). */
    @Volatile var frames = 0; private set
    /** Génération du contexte dont les programmes sont prêts. */
    @Volatile private var linked = -1
    /** Le fil de chargement travaille encore : les images de ce moment ne disent rien de la cadence du téléphone. */
    @Volatile private var busy = false
    /** Le fil de chargement se sert encore des objets du contexte de la vue (voir [aside]). */
    @Volatile internal var helper: Thread? = null; private set
    protected var gen = 0; private set
    var viewW = 1; private set
    var viewH = 1; private set
    val light = ToyLight()
    var clock = 0f; private set

    // ---- à écrire
    protected abstract fun build()
    protected abstract fun frame(dt: Float)
    /** Après les objets : faisceaux, particules. */
    protected open fun glow() {}
    /** Vrai : les programmes savent plier une peau ([Item.bones]) ; à dire avant le premier contexte. */
    protected open val skinned: Boolean get() = false
    /** Programme de matière propre à la scène, à la place du vinyle ; à dire avant le premier contexte. */
    protected open val matter: String? get() = null
    /** Réglages en plus pour ce programme (textures à partir de l'unité 1), programme déjà actif. */
    protected open fun matters(p: ToyProg) {}
    /** Dessins faits par la scène avec ses propres programmes : dans la carte d'ombre (vue de la lumière), puis dans l'image, après les objets opaques. */
    protected open fun casts(sunVP: FloatArray) {}
    protected open fun solids() {}
    /** Avant tout le décor : ce qui en cache une bonne part. */
    protected open fun ahead() {}
    /** Côté de la carte d'ombre, en points. */
    protected open val shadowSize: Int get() = SHADOW
    /** Vrai : un jeu d'adresse ; la finesse baisse dès les premières images en retard, et la visite suivante repart de là. */
    protected open val brisk: Boolean get() = false
    /** Maillages à envoyer d'avance au processeur graphique, deux par image : leur première apparition ne coûte plus rien. */
    private val cold = java.util.concurrent.ConcurrentLinkedQueue<SMesh>()
    fun warm(ms: Collection<SMesh?>) { for (x in ms) if (x != null) cold.add(x) }
    /** Réglages propres à une peau (taches, visage), programme déjà actif. */
    protected open fun skin(p: ToyProg, i: Item) {}
    /** Avant les objets : un décor calculé point par point (ciel, planètes) ; profondeur éteinte, masque des lueurs à zéro. */
    protected open fun backdrop() {}
    /** Programmes propres à la scène (sommets, points), dans l'ordre de [extra]. */
    protected open val sources: List<Pair<String, String>> get() = emptyList()
    protected var extra: Array<ToyProg> = emptyArray(); private set
    /**
     * Programmes prêts : fabriquer des images, un petit pas à la fois. Sur le fil de chargement, ou entre deux images sur le
     * fil de rendu quand le contexte ne se partage pas : chaque pas remet donc en place tout ce dont il a besoin.
     */
    protected open fun bake(progs: Array<ToyProg>): Sequence<Unit> = emptySequence()
    /** Hauteur du sol verni, ou NaN. */
    protected open val mirrorY: Float get() = Float.NaN

    // ---- caméra
    protected val proj = FloatArray(16); protected val view = FloatArray(16); protected val vp = FloatArray(16)
    private val mvp = FloatArray(16); private val mir = FloatArray(16)
    protected val eye = FloatArray(3); protected val right = floatArrayOf(1f, 0f, 0f); protected val up = floatArrayOf(0f, 1f, 0f)
    private var near = 0.3f; private var far = 120f
    protected fun camera(ex: Float, ey: Float, ez: Float, tx: Float, ty: Float, tz: Float, fov: Float, nearZ: Float = 0.3f, farZ: Float = 120f, shiftY: Float = 0f, shiftX: Float = 0f, ux: Float = 0f, uy: Float = 1f, uz: Float = 0f) {
        near = nearZ; far = farZ
        eye[0] = ex; eye[1] = ey; eye[2] = ez
        Matrix.perspectiveM(proj, 0, fov, viewW.toFloat() / max(1, viewH), nearZ, farZ)
        proj[8] = shiftX; proj[9] = shiftY           // décentrement : le sujet se déplace sans changer la perspective
        Matrix.setLookAtM(view, 0, ex, ey, ez, tx, ty, tz, ux, uy, uz)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        for (k in 0..2) { right[k] = view[k * 4]; up[k] = view[k * 4 + 1] }
    }
    /** Caméra donnée par sa matrice de vue (téléphone tenu de travers compris) ; [v] monde -> œil. */
    protected fun camera(v: FloatArray, ex: Float, ey: Float, ez: Float, fov: Float, nearZ: Float, farZ: Float) {
        near = nearZ; far = farZ; eye[0] = ex; eye[1] = ey; eye[2] = ez
        Matrix.perspectiveM(proj, 0, fov, viewW.toFloat() / max(1, viewH), nearZ, farZ)
        System.arraycopy(v, 0, view, 0, 16); Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        for (k in 0..2) { right[k] = view[k * 4]; up[k] = view[k * 4 + 1] }
    }
    private val p4 = FloatArray(4); private val q4 = FloatArray(4)
    /** Point du monde -> fraction de l'écran (x, y vers le bas) ; faux derrière la caméra. */
    fun project(m: FloatArray, x: Float, y: Float, z: Float, out: FloatArray): Boolean {
        p4[0] = x; p4[1] = y; p4[2] = z; p4[3] = 1f
        Matrix.multiplyMV(q4, 0, m, 0, p4, 0)
        if (q4[3] < 0.05f) return false
        out[0] = q4[0] / q4[3] * 0.5f + 0.5f; out[1] = 0.5f - q4[1] / q4[3] * 0.5f; return true
    }

    // ---- ombres : boîte orthographique centrée sur la scène
    private val sVP = FloatArray(16); private val sP = FloatArray(16); private val sV = FloatArray(16)
    protected fun shadowBox(cx: Float, cy: Float, cz: Float, radius: Float) {
        val k = light.keyDir; val l = sqrt(k[0] * k[0] + k[1] * k[1] + k[2] * k[2]); for (i in 0..2) k[i] /= l
        val d = radius * 2.2f
        Matrix.setLookAtM(sV, 0, cx + k[0] * d, cy + k[1] * d, cz + k[2] * d, cx, cy, cz, 0f, if (k[1] > 0.98f) 0f else 1f, if (k[1] > 0.98f) 1f else 0f)
        Matrix.orthoM(sP, 0, -radius, radius, -radius, radius, 0.1f, d * 2f)
        Matrix.multiplyMM(sVP, 0, sP, 0, sV, 0)
    }

    // ---- liste des objets de l'image
    class Item {
        lateinit var mesh: SMesh
        val m = FloatArray(16); val tint = floatArrayOf(1f, 1f, 1f, 1f)
        var gloss = 1f; var glow = 0f; var sss = 0.4f; var kind = 0f
        var hose = false; val h = FloatArray(11)
        val wave = FloatArray(4)
        /** Os d'une peau souple (matrices 4x4 à la suite), ou null. */
        var bones: FloatArray? = null
        /** Couches de poils par-dessus la peau (voir ToyShaders, « COAT ») ; 0 : aucune. */
        var layers = 0
        var casts = true; var mirrored = true; var twoSided = false
        /** Forme fermée : ses faces arrière ne sont pas calculées. */
        var closed = false
    }
    private var items = Array(320) { Item() }
    private var count = 0
    private lateinit var hoseMesh: SMesh

    /** Ajoute un objet ; [m] est recopiée. Les réglages rares se posent sur l'objet renvoyé. */
    fun put(mesh: SMesh, m: FloatArray, sss: Float = 0.4f, casts: Boolean = true, mirrored: Boolean = true): Item {
        if (count == items.size) items = Array(items.size * 2) { if (it < count) items[it] else Item() }
        val i = items[count++]
        i.mesh = mesh; System.arraycopy(m, 0, i.m, 0, 16)
        i.tint[0] = 1f; i.tint[1] = 1f; i.tint[2] = 1f; i.tint[3] = 1f
        i.gloss = 1f; i.glow = 0f; i.sss = sss; i.kind = 0f; i.hose = false; i.wave[0] = 0f; i.casts = casts; i.mirrored = mirrored; i.twoSided = false; i.closed = false; i.bones = null; i.layers = 0
        return i
    }
    /** Tuyau souple de A à C, tiré vers B ; rayons [r0] -> [r1], couleur, brillance. */
    fun hose(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, cx: Float, cy: Float, cz: Float, r0: Float, r1: Float, col: FloatArray, gloss: Float = 0.4f, mirrored: Boolean = true): Item {
        val i = put(hoseMesh, IDENT, mirrored = mirrored)
        val h = i.h; h[0] = ax; h[1] = ay; h[2] = az; h[3] = bx; h[4] = by; h[5] = bz; h[6] = cx; h[7] = cy; h[8] = cz; h[9] = r0; h[10] = r1
        i.hose = true; i.tint[0] = col[0]; i.tint[1] = col[1]; i.tint[2] = col[2]; i.gloss = gloss
        return i
    }

    // ---- programmes, tampons
    private var lit: ToyProg? = null; private var depth: ToyProg? = null; private var beamP: ToyProg? = null; private var waterP: ToyProg? = null; private var fxP: ToyProg? = null
    private var down: ToyProg? = null; private var bright: ToyProg? = null; private var blur: ToyProg? = null; private var fin: ToyProg? = null
    private var quad = 0
    private var fboMs = 0; private var rbC = 0; private var rbD = 0
    private var fbo = 0; private var tCol = 0; private var tDep = 0
    private val sFbo = IntArray(4); private val sTex = IntArray(4)      // 0,1 : quart (flou) ; 2,3 : huitième (halo)
    private var shFbo = 0; private var shTex = 0
    protected var bw = 0; private set
    protected var bh = 0; private set
    private var last = 0L

    protected val solid = FxBatch(700); protected val soft = FxBatch(900)

    protected fun load() {
        Thread({
            try { val t0 = System.nanoTime(); hoseMesh = hoseTube(); build(); ready = true; Log.i(tag, "built in ${(System.nanoTime() - t0) / 1_000_000} ms") }
            catch (t: Throwable) { Log.e(tag, "build failed", t); failed = true }
        }, "$tag-build").apply { isDaemon = true; start() }
    }

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        gen = ++genCounter; bw = 0; bh = 0; shTex = 0; quad = 0; todo = null; slow.clear(); baking = null
        val g = gen; val dpy = EGL14.eglGetCurrentDisplay(); val ctx = EGL14.eglGetCurrentContext()
        helper = Thread({ aside(g, dpy, ctx) }, "$tag-gl").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1; start() }
    }

    private fun variant(s: String): String = if (skinned) ToyShaders.skin(s) else s
    private fun sourceList(): List<Pair<String, String>> = listOf(
        variant(ToyShaders.LIT_VS) to (matter ?: variant(ToyShaders.LIT_FS)), (if (skinned) ToyShaders.skin(ToyShaders.DEPTH_VS) else ToyShaders.DEPTH_VS) to ToyShaders.DEPTH_FS, ToyShaders.LIT_VS to ToyShaders.BEAM_FS, ToyShaders.LIT_VS to ToyShaders.WATER_FS, ToyShaders.FX_VS to ToyShaders.FX_FS,
        ToyShaders.POST_VS to ToyShaders.DOWN_FS, ToyShaders.POST_VS to ToyShaders.BRIGHT_FS, ToyShaders.POST_VS to ToyShaders.BLUR_FS, ToyShaders.POST_VS to ToyShaders.FINAL_FS) + sources

    private fun install(p: List<ToyProg>, g: Int) = synchronized(this) {
        if (g != gen) return@synchronized
        lit = p[0]; depth = p[1]; beamP = p[2]; waterP = p[3]; fxP = p[4]; down = p[5]; bright = p[6]; blur = p[7]; fin = p[8]
        extra = Array(p.size - 9) { p[9 + it] }; linked = g
    }

    /** Le fil de chargement : un contexte partagé avec celui de la vue, sur une surface d'un point. */
    private fun aside(g: Int, dpy: android.opengl.EGLDisplay, share: EGLContext) {
        val t0 = System.nanoTime(); val stop = { closed || g != gen }; busy = true
        var ctx = EGL14.EGL_NO_CONTEXT; var surf = EGL14.EGL_NO_SURFACE; var step = false
        try {
            val cfg = arrayOfNulls<android.opengl.EGLConfig>(1); val n = IntArray(1)
            val want = intArrayOf(EGL14.EGL_RENDERABLE_TYPE, 0x40, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_NONE)
            if (EGL14.eglChooseConfig(dpy, want, 0, cfg, 0, 1, n, 0) && n[0] > 0) {
                ctx = EGL14.eglCreateContext(dpy, cfg[0], share, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
                if (ctx != EGL14.EGL_NO_CONTEXT) surf = EGL14.eglCreatePbufferSurface(dpy, cfg[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
            }
            if (ctx == EGL14.EGL_NO_CONTEXT || surf == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(dpy, surf, surf, ctx)) { Log.w(tag, "no shared context: one program per frame"); todo = ArrayList(sourceList()); todoGen = g; return }
            step = true
            val out = ArrayList<ToyProg>()
            for ((v, f) in sourceList()) { if (stop()) return; out.add(link(v, f)) }
            GLES20.glFinish()
            install(out, g)
            Log.i(tag, "programs ready in ${(System.nanoTime() - t0) / 1_000_000} ms, aside")
            if (!stop()) { for (step in bake(Array(out.size - 9) { out[9 + it] })) if (stop()) break; GLES20.glFinish() }
        } catch (t: Throwable) { if (!stop()) { Log.e(tag, if (step) "shaders" else "shared context", t); failed = true } }
        finally {
            if (g == gen) busy = false
            if (ctx != EGL14.EGL_NO_CONTEXT) { EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); if (surf != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, surf); EGL14.eglDestroyContext(dpy, ctx) }
            EGL14.eglReleaseThread()
        }
    }

    // ---- sans contexte partagé : un programme par image, sur le fil de rendu
    @Volatile private var todo: ArrayList<Pair<String, String>>? = null; @Volatile private var todoGen = -1
    private val slow = ArrayList<ToyProg>()
    private fun oneMore() {
        val q = todo ?: return; if (todoGen != gen) return
        if (slow.size < q.size) { val (v, f) = q[slow.size]; slow.add(link(v, f)) }
        else { install(slow, gen); slow.clear(); todo = null; baking = bake(extra).iterator() }
    }
    private var baking: Iterator<Unit>? = null
    /** Quelques millisecondes de fabrication d'images, puis on rend l'écran. */
    private fun bakeMore(b: Iterator<Unit>) {
        busy = true; val t0 = System.nanoTime()
        do { if (!b.hasNext()) { baking = null; busy = false; break }; b.next() } while (System.nanoTime() - t0 < 5_000_000L)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }
    private fun makeQuad() {
        run {
            val ids = IntArray(1); GLES20.glGenBuffers(1, ids, 0); quad = ids[0]
            val fb = ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asFloatBuffer(); fb.put(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f)).position(0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, 24, fb, GLES20.GL_STATIC_DRAW)
        }
    }
    override fun onSurfaceChanged(unused: GL10?, width: Int, height: Int) { viewW = max(1, width); viewH = max(1, height) }

    override fun onDrawFrame(unused: GL10?) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (!failed && todo != null) try { oneMore() } catch (t: Throwable) { Log.e(tag, "shaders", t); failed = true }
        if (failed || linked != gen || !ready) { GLES20.glClearColor(light.fade[0], light.fade[1], light.fade[2], 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); last = 0L; return }
        baking?.let { try { bakeMore(it) } catch (t: Throwable) { Log.e(tag, "surfaces", t); failed = true; return } }
        val now = FramePacer.glTime()
        if (last != 0L) pace((now - last) / 1e6f)
        val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0f, 0.05f); last = now
        if (quad == 0) makeQuad()
        try { if (bw != max(1, (viewW * sharp).toInt()) || bh != max(1, (viewH * sharp).toInt())) buffers() } catch (t: Throwable) { Log.e(tag, "buffers", t); failed = true; return }
        clock += dt
        count = 0
        for (k in 0..1) (cold.poll() ?: break).bind(gen)
        frame(dt)
        for (i in 0..7) GLES20.glDisableVertexAttribArray(i)
        for (i in 0..3) GLES20.glEnableVertexAttribArray(i)
        GLES20.glDisable(GLES20.GL_BLEND); GLES20.glDisable(GLES20.GL_CULL_FACE); GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthFunc(GLES20.GL_LEQUAL); GLES20.glDepthMask(true)

        // ombres
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, shFbo); GLES20.glViewport(0, 0, shadowSize, shadowSize)
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL); GLES20.glPolygonOffset(1.6f, 3f)
        val d = depth!!; d.use(); GLES20.glUniformMatrix4fv(d.u("uVP"), 1, false, sVP, 0)
        for (k in 0 until count) { val i = items[k]; if (i.casts && i.tint[3] > 0.99f) { shape(d, i); i.mesh.bind(gen); i.mesh.draw() } }
        casts(sVP)
        GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)

        // image
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboMs); GLES20.glViewport(0, 0, bw, bh)
        val f = light.fog; fun g(x: Float) = sqrt((x * light.expo * (2.51f * x * light.expo + 0.03f) / (x * light.expo * (2.43f * x * light.expo + 0.59f) + 0.14f)).coerceIn(0f, 1f))
        GLES20.glClearColor(g(f[0]), g(f[1]), g(f[2]), 0f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(false); backdrop()
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboMs); GLES20.glDisable(GLES20.GL_BLEND); GLES20.glDisable(GLES20.GL_SCISSOR_TEST); GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(true); for (i in 0..3) GLES20.glEnableVertexAttribArray(i)
        val p = lit!!
        if (!mirrorY.isNaN()) {
            // reflet dans le plancher : la même scène, vue d'un œil retourné sous le sol
            Matrix.setIdentityM(mir, 0); mir[5] = -1f; mir[13] = 2f * mirrorY
            Matrix.multiplyMM(mvp, 0, vp, 0, mir, 0)
            lights(p, mvp, 2f * mirrorY - eye[1])
            for (k in 0 until count) { val i = items[k]; if (i.mirrored && i.kind != 1f) draw(p, i) }
        }
        opaque(p)
        if (matter != null) { p.use(); for (i in 0..3) GLES20.glEnableVertexAttribArray(i) }
        // les poils : chaque couche ne couvre qu'une partie des échantillons de l'antialiasing, d'où leurs bords doux ; le masque des lueurs ne change pas
        if (skinned) for (k in 0 until count) { val i = items[k]; val e = i.mesh as? SkinMesh ?: continue; if (i.layers == 0) continue
            GLES20.glEnable(GLES20.GL_SAMPLE_ALPHA_TO_COVERAGE); GLES20.glColorMask(true, true, true, false); prepare(p, i)
            e.fur(gen, i.layers) { h -> hair(p, h) }; hair(p, 0f); GLES20.glColorMask(true, true, true, true); GLES20.glDisable(GLES20.GL_SAMPLE_ALPHA_TO_COVERAGE) }
        // sols vernis et objets translucides : mélangés, sans toucher au masque des lueurs
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE)
        for (k in 0 until count) { val i = items[k]; if (i.kind == 1f) draw(p, i) }
        // une bulle de verre ne montre que sa face avant : sinon ses deux côtés se disputent la place, en dents de scie
        for (k in 0 until count) { val i = items[k]; if (i.tint[3] <= 0.99f && i.kind != 1f) { if (i.kind == 4f) GLES20.glEnable(GLES20.GL_CULL_FACE); draw(p, i); GLES20.glDisable(GLES20.GL_CULL_FACE) } }
        GLES20.glDisable(GLES20.GL_BLEND)
        for (k in 0 until count) { val i = items[k]; if (i.kind == WATER) { val w = waterP!!; lights(w, vp, eye[1]); water(w); draw(w, i) } }
        glow()
        GLES20.glDepthMask(true); GLES20.glDisable(GLES20.GL_BLEND)
        inset()
        post()
        if (frames < 1000) frames++
    }

    private fun opaque(p: ToyProg) {
        ahead(); for (i in 0..3) GLES20.glEnableVertexAttribArray(i)
        lights(p, vp, eye[1])
        for (k in 0 until count) { val i = items[k]; if (i.tint[3] > 0.99f && i.kind != 1f && i.kind != WATER) { if (i.closed) GLES20.glEnable(GLES20.GL_CULL_FACE); draw(p, i); if (i.closed) GLES20.glDisable(GLES20.GL_CULL_FACE) } }
        solids()
    }
    /** Par-dessus l'image, avant le passage final : une vue dans la vue (loupe, portraits). La profondeur peut y être abîmée si rien n'est flou. */
    protected open fun inset() {}
    /** Depuis [inset] : redessine les objets opaques avec la [vp] du moment, que la scène a changée. */
    protected fun anew() { val p = lit ?: return; opaque(p); for (i in 0..3) GLES20.glEnableVertexAttribArray(i) }
    /** Depuis [inset] : un seul maillage, vu par la [vp] du moment, avec la matière de la scène. */
    protected fun stamp(mesh: SMesh, m: FloatArray) { val p = lit ?: return; for (i in 0..3) GLES20.glEnableVertexAttribArray(i); lights(p, vp, eye[1]); val i = extraItem; i.mesh = mesh; System.arraycopy(m, 0, i.m, 0, 16); draw(p, i) }
    private val extraItem by lazy { Item() }

    // ---- finesse : si le téléphone ne tient pas la cadence, l'image est calculée un peu plus petite, puis agrandie
    private var sharp = if (Quality.auto) known[tag] ?: 1f else 1f; private var sum = 0f; private var cnt = 0; private var late = 0; private var reports = 0; private var calm = 0; private var retries = 0
    private var before = 0f; private var wait = 0
    /** Allège la scène d'un cran ; faux s'il ne reste rien à céder avant la finesse de l'image. */
    protected open fun lighten() = false
    /** Rend un cran après un long moment sans retard ; faux s'il n'y a rien à rendre. */
    protected open fun enrich() = false
    private fun pace(ms: Float) {
        if (frames < 60 || busy || ms > 250f || FramePacer.calm || Quality.fine) { sum = 0f; cnt = 0; late = 0; return }
        sum += ms; cnt++; if (ms > 25f) late++
        if (cnt < 90) return
        val mean = sum / cnt; if (reports++ < 40) Log.i(tag, "pace: mean %.1f ms, %d of %d late, %dx%d".format(java.util.Locale.ROOT, mean, late, cnt, bw, bh))
        if (brisk && before > 0f) {
            // une image moins fine n'a rien arrangé (le retard venait d'ailleurs) : on rend la finesse, et on n'y revient pas de sitôt
            if (mean > before * 0.94f) { sharp = min(1f, sharp / 0.86f); wait = 12 } else if (Quality.auto) known[tag] = sharp
            before = 0f
        }
        // d'abord ce qui se voit le moins (couches de poils, poussières) : la finesse de l'image ne cède qu'ensuite
        else if (brisk && (mean > 18.4f || late > 6) && lighten()) { calm = 0; wait = 0 }
        else if (brisk && wait > 0) wait--
        else if (brisk && (mean > 18.4f || late > 6) && sharp > 0.66f) { before = mean; sharp *= 0.86f; calm = 0 }
        else if (!brisk && mean > 24f && sharp > 0.56f) { sharp *= 0.86f; calm = 0 }
        // une gêne passagère (une autre appli, un téléchargement) ne condamne pas toute la visite : on réessaie, trois fois
        else if (mean < 17.4f && sharp < 1f && retries < 3 && ++calm >= 6) { sharp = min(1f, sharp / 0.86f); calm = 0; retries++; if (brisk && Quality.auto) known[tag] = sharp }
        else if (brisk && mean < 17.4f && sharp >= 1f && retries < 3 && ++calm >= 8 && enrich()) { calm = 0; retries++ }
        sum = 0f; cnt = 0; late = 0
    }

    /** Uniformes propres à la mer (îles, couleurs). */
    protected open fun water(p: ToyProg) {}

    private fun shape(p: ToyProg, i: Item) {
        GLES20.glUniformMatrix4fv(p.u("uModel"), 1, false, i.m, 0)
        GLES20.glUniform1f(p.u("uHose"), if (i.hose) 1f else 0f)
        if (i.hose) { GLES20.glUniform3fv(p.u("uH0"), 1, i.h, 0); GLES20.glUniform3fv(p.u("uH1"), 1, i.h, 3); GLES20.glUniform3fv(p.u("uH2"), 1, i.h, 6); GLES20.glUniform2f(p.u("uHR"), i.h[9], i.h[10]) }
        GLES20.glUniform4fv(p.u("uWave"), 1, i.wave, 0)
        if (skinned) { val b = i.bones; GLES20.glUniform1f(p.u("uSkin"), if (b != null) 1f else 0f); if (b != null) { GLES20.glUniformMatrix4fv(p.u("uBone"), b.size / 16, false, b, 0); skin(p, i) } else GLES20.glUniform4f(p.u("uCoat"), 0f, 0f, 0f, 0f) }
    }
    /** Hauteur de la couche de poils qu'on va dessiner (0 : la peau). */
    protected open fun hair(p: ToyProg, h: Float) {}
    private fun draw(p: ToyProg, i: Item) { prepare(p, i); i.mesh.bind(gen); i.mesh.draw() }
    private fun prepare(p: ToyProg, i: Item) {
        shape(p, i)
        GLES20.glUniform4fv(p.u("uTint"), 1, i.tint, 0)
        GLES20.glUniform4f(p.u("uMat"), i.gloss, i.glow, i.sss, if (i.twoSided) 1f else 0f); GLES20.glUniform1f(p.u("uKind"), i.kind)
    }
    protected fun lights(p: ToyProg, m: FloatArray, eyeY: Float) {
        val l = light
        p.use()
        GLES20.glUniformMatrix4fv(p.u("uVP"), 1, false, m, 0); GLES20.glUniformMatrix4fv(p.u("uShadowVP"), 1, false, sVP, 0)
        GLES20.glUniform3f(p.u("uEye"), eye[0], eyeY, eye[2])
        GLES20.glUniform3fv(p.u("uKeyDir"), 1, l.keyDir, 0); GLES20.glUniform3fv(p.u("uKeyCol"), 1, l.keyCol, 0)
        GLES20.glUniform3fv(p.u("uSky"), 1, l.sky, 0); GLES20.glUniform3fv(p.u("uGround"), 1, l.ground, 0); GLES20.glUniform3fv(p.u("uRim"), 1, l.rim, 0)
        GLES20.glUniform4fv(p.u("uSpotPos"), 4, l.spotPos, 0); GLES20.glUniform4fv(p.u("uSpotDir"), 4, l.spotDir, 0); GLES20.glUniform3fv(p.u("uSpotCol"), 4, l.spotCol, 0)
        GLES20.glUniform4fv(p.u("uBall"), 10, l.balls, 0)
        GLES20.glUniform3fv(p.u("uFog"), 1, l.fog, 0); GLES20.glUniform2f(p.u("uFogK"), l.fogK, l.fogStart); GLES20.glUniform1f(p.u("uExpo"), l.expo); GLES20.glUniform1f(p.u("uTime"), clock)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shTex); GLES20.glUniform1i(p.u("uShadow"), 0); GLES20.glUniform1f(p.u("uShadowPx"), 1f / shadowSize)
        if (matter != null) matters(p)
    }

    // ---- faisceaux et particules (depuis [glow])
    protected fun beamsBegin() {
        val p = beamP!!; p.use()
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE); GLES20.glDepthMask(false)
        GLES20.glUniformMatrix4fv(p.u("uVP"), 1, false, vp, 0); GLES20.glUniform3f(p.u("uEye"), eye[0], eye[1], eye[2]); GLES20.glUniform1f(p.u("uTime"), clock)
        GLES20.glUniform1f(p.u("uHose"), 0f); GLES20.glUniform4f(p.u("uWave"), 0f, 0f, 0f, 0f)
    }
    protected fun beam(mesh: SMesh, m: FloatArray, r: Float, g: Float, b: Float, a: Float) {
        val p = beamP!!
        GLES20.glUniformMatrix4fv(p.u("uModel"), 1, false, m, 0); GLES20.glUniform4f(p.u("uTint"), r, g, b, a)
        mesh.bind(gen); mesh.draw()
    }
    /** Envoie [solid] (papiers, pétales) puis [soft] (fumée, lueurs). */
    protected fun drawFx() {
        val p = fxP!!; lights(p, vp, eye[1]); GLES20.glEnableVertexAttribArray(4)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE)
        GLES20.glDepthMask(true); solid.flush(gen)
        GLES20.glDepthMask(false); soft.flush(gen)
        GLES20.glDisableVertexAttribArray(4)
    }
    /** Carte face à la caméra : genre 1 fumée, 2 lueur, 3 étoile. */
    protected fun sprite(x: Float, y: Float, z: Float, s: Float, r: Float, g: Float, b: Float, a: Float, kind: Float, rot: Float = 0f) {
        val c = cos(rot) * s; val n = sin(rot) * s
        soft.quad(x, y, z, right[0] * c + up[0] * n, right[1] * c + up[1] * n, right[2] * c + up[2] * n, up[0] * c - right[0] * n, up[1] * c - right[1] * n, up[2] * c - right[2] * n,
            0f, 1f, 0f, 0f, 0f, 1f, 1f, r, g, b, a, kind)
    }

    // ---- passage final
    private fun post() {
        GLES20.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboMs); GLES20.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fbo)
        GLES30.glBlitFramebuffer(0, 0, bw, bh, 0, 0, bw, bh, GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT, GLES20.GL_NEAREST)
        GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, SPENT, 0)      // l'image suréchantillonnée ne sert plus : inutile de l'écrire en mémoire
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        for (i in 1..4) GLES20.glDisableVertexAttribArray(i)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad); GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0)
        val qw = max(1, bw / 4); val qh = max(1, bh / 4); val ew = max(1, bw / 8); val eh = max(1, bh / 8)
        var p = down!!; p.use(); target(sFbo[0], qw, qh); tex(0, tCol, p, "uTex"); tex(1, tDep, p, "uDepth"); focus(p); GLES20.glUniform2f(p.u("uPx"), 1f / bw, 1f / bh); tri()
        p = bright!!; p.use(); target(sFbo[2], ew, eh); tex(0, tCol, p, "uTex"); GLES20.glUniform2f(p.u("uPx"), 1f / bw, 1f / bh); tri()
        p = blur!!; p.use(); GLES20.glUniform1i(p.u("uTex"), 0)
        blurPass(p, 0, 1, qw, qh, 1f); blurPass(p, 2, 3, ew, eh, 1f); blurPass(p, 2, 3, ew, eh, 2.2f)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); GLES20.glViewport(0, 0, viewW, viewH)
        p = fin!!; p.use(); tex(0, tCol, p, "uTex"); tex(1, tDep, p, "uDepth"); tex(2, sTex[0], p, "uSoft"); tex(3, sTex[2], p, "uGlow"); focus(p)
        GLES20.glUniform4fv(p.u("uGrade"), 1, light.grade, 0); GLES20.glUniform3fv(p.u("uFade"), 1, light.fade, 0); tri()
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }
    private fun blurPass(p: ToyProg, a: Int, b: Int, w: Int, h: Int, k: Float) {
        target(sFbo[b], w, h); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sTex[a]); GLES20.glUniform2f(p.u("uPx"), k / w, 0f); tri()
        target(sFbo[a], w, h); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sTex[b]); GLES20.glUniform2f(p.u("uPx"), 0f, k / h); tri()
    }
    private fun focus(p: ToyProg) { val l = light; GLES20.glUniform2f(p.u("uNearFar"), near, far); GLES20.glUniform4f(p.u("uFocus"), l.focusNear, l.blurNear, l.focusFar, l.blurFar); GLES20.glUniform1f(p.u("uFarMax"), l.blurMax) }
    private fun target(f: Int, w: Int, h: Int) { GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, f); GLES20.glViewport(0, 0, w, h) }
    private fun tex(unit: Int, id: Int, p: ToyProg, name: String) { GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id); GLES20.glUniform1i(p.u(name), unit) }
    private fun tri() = GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
    /** Un triangle qui couvre toute l'image (attribut 0 = position écran), depuis [background]. */
    protected fun fullScreen() {
        for (i in 1..3) GLES20.glDisableVertexAttribArray(i)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad); GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0); tri()
        for (i in 1..3) GLES20.glEnableVertexAttribArray(i)
    }
    /** Un maillage avec un programme de la scène, depuis [background]. */
    protected fun plain(p: ToyProg, mesh: SMesh, m: FloatArray) {
        GLES20.glUniformMatrix4fv(p.u("uModel"), 1, false, m, 0); GLES20.glUniform1f(p.u("uHose"), 0f); GLES20.glUniform4f(p.u("uWave"), 0f, 0f, 0f, 0f)
        mesh.bind(gen); mesh.draw()
    }

    private val one = IntArray(1)
    private fun texture(internal: Int, w: Int, h: Int, fmt: Int, type: Int, filter: Int): Int {
        GLES20.glGenTextures(1, one, 0); val id = one[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        GLES30.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, internal, w, h, 0, fmt, type, null)
        for (q in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, q, filter)
        for (q in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, q, GLES20.GL_CLAMP_TO_EDGE)
        return id
    }
    private fun check(what: String) { val s = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER); check(s == GLES20.GL_FRAMEBUFFER_COMPLETE) { "$what: $s" } }
    private fun buffers() {
        if (bw > 0) {
            GLES20.glDeleteFramebuffers(2, intArrayOf(fboMs, fbo), 0); GLES20.glDeleteRenderbuffers(2, intArrayOf(rbC, rbD), 0)
            GLES20.glDeleteTextures(2, intArrayOf(tCol, tDep), 0); GLES20.glDeleteTextures(4, sTex, 0); GLES20.glDeleteFramebuffers(4, sFbo, 0)
        }
        bw = max(1, (viewW * sharp).toInt()); bh = max(1, (viewH * sharp).toInt())
        if (shTex == 0) {
            shTex = texture(GLES30.GL_DEPTH_COMPONENT24, shadowSize, shadowSize, GLES20.GL_DEPTH_COMPONENT, GLES20.GL_UNSIGNED_INT, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES20.GL_LEQUAL)
            GLES20.glGenFramebuffers(1, one, 0); shFbo = one[0]
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, shFbo)
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_TEXTURE_2D, shTex, 0)
            GLES30.glDrawBuffers(1, intArrayOf(GLES20.GL_NONE), 0); GLES30.glReadBuffer(GLES20.GL_NONE); check("shadow")
        }
        GLES20.glGetIntegerv(GLES30.GL_MAX_SAMPLES, one, 0); val samples = min(4, one[0])
        GLES20.glGenRenderbuffers(1, one, 0); rbC = one[0]; GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, rbC); GLES30.glRenderbufferStorageMultisample(GLES20.GL_RENDERBUFFER, samples, GLES30.GL_RGBA8, bw, bh)
        GLES20.glGenRenderbuffers(1, one, 0); rbD = one[0]; GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, rbD); GLES30.glRenderbufferStorageMultisample(GLES20.GL_RENDERBUFFER, samples, GLES30.GL_DEPTH_COMPONENT24, bw, bh)
        GLES20.glGenFramebuffers(1, one, 0); fboMs = one[0]; GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboMs)
        GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_RENDERBUFFER, rbC); GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, rbD); check("msaa")
        tCol = texture(GLES30.GL_RGBA8, bw, bh, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, GLES20.GL_LINEAR)
        tDep = texture(GLES30.GL_DEPTH_COMPONENT24, bw, bh, GLES20.GL_DEPTH_COMPONENT, GLES20.GL_UNSIGNED_INT, GLES20.GL_NEAREST)
        GLES20.glGenFramebuffers(1, one, 0); fbo = one[0]; GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, tCol, 0); GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_TEXTURE_2D, tDep, 0); check("resolve")
        GLES20.glGenFramebuffers(4, sFbo, 0)
        for (i in 0..3) { val k = if (i < 2) 4 else 8
            sTex[i] = texture(GLES30.GL_RGBA8, max(1, bw / k), max(1, bh / k), GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, GLES20.GL_LINEAR)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sFbo[i]); GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, sTex[i], 0); check("soft$i") }
        Log.i(tag, "buffers ${bw}x$bh, $samples samples")
    }

    /** Dessine le triangle plein écran avec le programme courant (depuis [backdrop]). */
    protected fun fullTri() {
        for (i in 1..4) GLES20.glDisableVertexAttribArray(i); GLES20.glEnableVertexAttribArray(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad); GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0); tri()
    }

    private fun compile(type: Int, src: String): Int {
        val one = IntArray(1); val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, one, 0)
        check(one[0] != 0) { "shader: " + GLES20.glGetShaderInfoLog(s) }
        return s
    }
    /** (l'attribut 0 s'appelle toujours aPos : un programme écrit en ESSL 1, sans « layout », le trouve aussi) */
    private fun link(vs: String, fs: String): ToyProg {
        val v = compile(GLES20.GL_VERTEX_SHADER, vs); val f = compile(GLES20.GL_FRAGMENT_SHADER, fs)
        val one = IntArray(1); val p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, v); GLES20.glAttachShader(p, f); GLES20.glBindAttribLocation(p, 0, "aPos"); GLES20.glLinkProgram(p)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, one, 0); check(one[0] != 0) { "link: " + GLES20.glGetProgramInfoLog(p) }
        GLES20.glDeleteShader(v); GLES20.glDeleteShader(f)
        return ToyProg(p)
    }

    companion object {
        private var genCounter = 1_000_000        // (les maillages de la Tranche comptent leurs propres générations)
        private const val SHADOW = 2048
        private val SPENT = intArrayOf(GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_DEPTH_ATTACHMENT)
        /** Finesse trouvée à la dernière visite d'un jeu d'adresse. */
        private val known = java.util.concurrent.ConcurrentHashMap<String, Float>()
        const val WATER = 9f
        val IDENT = FloatArray(16).also { Matrix.setIdentityM(it, 0) }

        /** Le tuyau des membres : 14 anneaux ouverts (les bouts se cachent dans l'épaule et la main). aPos = (t, cos, sin). */
        private fun hoseTube(): SMesh {
            val b = MB(); val rows = 26; val seg = 12
            for (i in 0..rows) for (j in 0..seg) { val a = j * 6.2831853f / seg; b.vtx(i.toFloat() / rows, cos(a), sin(a), 1f, 0f, 0f, 1f, 0f) }
            for (i in 0 until rows) for (j in 0 until seg) { val a = i * (seg + 1) + j; b.tri(a, a + 1, a + seg + 2); b.tri(a, a + seg + 2, a + seg + 1) }
            return b.build()
        }
    }
}
