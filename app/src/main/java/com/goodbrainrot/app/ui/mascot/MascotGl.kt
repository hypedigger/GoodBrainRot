package com.goodbrainrot.app.ui.mascot

import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLES20
import android.opengl.GLSurfaceView.EGLConfigChooser
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

/** Les maillages de la mascotte, calculés une seule fois pour toute l'appli, hors du fil de l'interface. */
internal object MascotMeshes {
    private val ready = ConcurrentHashMap<String, MascotMesh>()
    private val asked = ConcurrentHashMap.newKeySet<String>()
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "mascot-mesh").apply { priority = Thread.NORM_PRIORITY - 1; isDaemon = true } }

    /** Les accessoires des jeux sont sculptés à part, à deux, pour ne pas faire attendre la mascotte. */
    private val helpers = Executors.newFixedThreadPool(2) { r -> Thread(r, "mascot-props").apply { priority = Thread.NORM_PRIORITY - 1; isDaemon = true } }
    /** Où garder les accessoires déjà sculptés d'une visite à l'autre (le cache de l'appli) ; null : on ne garde rien. */
    @Volatile var store: File? = null

    /** Le maillage s'il est prêt ; sinon le met en route et renvoie null. */
    fun get(name: String): MascotMesh? {
        ready[name]?.let { return it }
        if (asked.add(name)) { val prop = MascotDraw.isProp(name); (if (prop) helpers else worker).execute {
            try { ready[name] = if (prop) kept(name) else MascotDraw.build(name) } catch (e: Throwable) { Log.w("Mascot", "mesh $name", e) }
        } }
        return null
    }

    private fun kept(name: String): MascotMesh {
        val f = store?.let { File(it, "$name.mesh") } ?: return MascotDraw.build(name)
        try { if (f.length() > 8) return read(ByteBuffer.wrap(f.readBytes())) } catch (e: Exception) { Log.w("Mascot", "kept $name", e) }
        return MascotDraw.build(name).also { m -> try { f.parentFile?.mkdirs(); val t = File(f.path + "." + Thread.currentThread().id); t.writeBytes(write(m)); t.renameTo(f) } catch (_: Exception) { } }
    }
    internal fun write(m: MascotMesh): ByteArray {
        val b = ByteBuffer.allocate(8 + m.v.size * 4 + m.idx.size * 2); b.putInt(m.v.size).putInt(m.idx.size)
        for (x in m.v) b.putFloat(x); for (x in m.idx) b.putShort(x); return b.array()
    }
    internal fun read(b: ByteBuffer): MascotMesh {
        val n = b.getInt(); val k = b.getInt(); require(n >= 0 && k >= 0 && b.remaining().toLong() == n * 4L + k * 2L)
        return MascotMesh(FloatArray(n) { b.getFloat() }, ShortArray(k) { b.getShort() })
    }

    /** À appeler tôt (écran d'avertissement, accueil) : la mascotte est là dès le premier écran qui la montre. */
    fun prewarm() { for (n in listOf(MascotDraw.QUAD, MascotDraw.BODY_SMALL, MascotDraw.ARM, MascotDraw.LEG, MascotDraw.SHOE)) get(n) }
}

/**
 * Dessine des [Mascot] dans le contexte OpenGL ES 2.0 courant : le sien ([MascotGlView]) ou celui d'une scène de l'appli
 * (la maison, le film…). [create] à chaque nouveau contexte, puis [draw] à chaque image, profondeur déjà effacée.
 * Laisse le test de profondeur actif, l'écriture de profondeur active et le mélange pré-multiplié (ONE, 1 - alpha).
 */
internal open class MascotGl : MascotSink {
    private class Prog(val id: Int) { val loc = HashMap<String, Int>(); fun u(n: String): Int { var l = loc[n]; if (l == null) { l = GLES20.glGetUniformLocation(id, n); loc[n] = l }; return l } }
    private class Buf(val v: Int, val i: Int, val n: Int)

    private val progs = arrayOfNulls<Prog>(10)
    private val bufs = HashMap<String, Buf>()
    private var prog: Prog? = null
    private var bound: Buf? = null
    private val scene = MascotDraw()
    /** Un pilote refuse un programme : rien n'est dessiné. */
    var failed = false; private set
    /** Dans une scène avec un vrai sol : ses ombres passent derrière ce qui est devant elles. */
    protected var inScene = false

    /** Les programmes : numéro, sommets, points. */
    protected open fun programs(): List<Triple<Int, String, String>> = listOf(
        Triple(MascotSink.SOLID, MascotShaders.VERT, MascotShaders.FRAG), Triple(MascotSink.GLASS, MascotShaders.VERT, MascotShaders.GLASS_FRAG),
        Triple(MascotSink.SHADOW, MascotShaders.SHADOW_VERT, MascotShaders.SHADOW_FRAG)
    )
    /** Un genre qui partage le programme d'un autre. */
    protected open fun same(kind: Int) = kind
    protected open fun mesh(name: String): MascotMesh? = MascotMeshes.get(name)
    protected fun unbind() { bound = null }
    /** Où ranger l'uniforme [name] du programme en cours. */
    protected fun place(name: String): Int = prog!!.u(name)

    open fun create() {
        bufs.clear(); prog = null; failed = false
        try {
            for ((k, v, f) in programs()) progs[k] = link(v, f)
        } catch (e: Exception) { failed = true; Log.w("Mascot", "shader", e) }
    }

    /** Tout est-il prêt pour montrer [c] ? (Les maillages manquants se préparent.) */
    open fun ready(c: Mascot, fine: Boolean): Boolean {
        var ok = true
        fun need(n: String) { if (MascotMeshes.get(n) == null) ok = false }
        need(MascotDraw.QUAD); need(MascotDraw.ARM); need(MascotDraw.LEG); need(MascotDraw.SHOE); need(MascotDraw.BODY_SMALL)
        if (fine) MascotMeshes.get(MascotDraw.BODY)
        return ok
    }

    /** Voir [MascotDraw.draw]. */
    fun draw(c: Mascot, vp: FloatArray, ex: Float, ey: Float, ez: Float, px: Float, fine: Boolean, tint: Int = 0xFFFFFF, tintForce: Float = 0f) {
        if (failed) return
        frame { scene.draw(c, this, vp, ex, ey, ez, px, fine && MascotMeshes.get(MascotDraw.BODY) != null, tint, tintForce) }
    }

    /** Prépare OpenGL, laisse [body] dessiner, puis remet tout en ordre. */
    inline fun frame(body: () -> Unit) { begin(); body(); end() }
    fun begin() {
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        for (a in 0..2) GLES20.glEnableVertexAttribArray(a)
        bound = null; prog = null
    }
    fun end() {
        for (a in 0..2) GLES20.glDisableVertexAttribArray(a)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(true); GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    /** Un objet du décor, de la même matière brillante : maillage [mesh], placé par [m]. Après la mascotte (qui pose ses ombres). */
    fun prop(mesh: String, m: FloatArray, colors: FloatArray, vp: FloatArray, ex: Float, ey: Float, ez: Float) { if (!failed) frame {
        program(MascotSink.SOLID); mat("uVP", vp); mat("uM", m); vec("uEye", ex, ey, ez); vec("uAlpha", 1f); vec("uTint", 1f, 1f, 1f, 0f)
        vec("uSkin", 0f); vec("uFace", 0f); vec("uSleeve", 0f); vec("uMode", 2f); palette(colors); draw(mesh)
    } }
    /** Une ombre douce et ovale au sol. */
    fun shadow(x: Float, z: Float, rx: Float, rz: Float, force: Float, vp: FloatArray) { if (!failed) frame {
        program(MascotSink.SHADOW); mat("uVP", vp); vec("uShade", 0.20f, 0.04f, 0.18f, force); vec("uAt", x, z, rx, rz); draw(MascotDraw.QUAD)
    } }

    override fun program(kind: Int) {
        val p = progs[same(kind)]!!; prog = p
        GLES20.glUseProgram(p.id); state(kind)
    }
    protected open fun state(kind: Int) {
        if (kind == MascotSink.SHADOW && !inScene) GLES20.glDisable(GLES20.GL_DEPTH_TEST) else GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(kind == MascotSink.SOLID)
        if (kind == MascotSink.SHADOW && inScene) { GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL); GLES20.glPolygonOffset(-2f, -4f) } else GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
    }
    override fun mat(name: String, m: FloatArray) { val l = prog!!.u(name); if (l >= 0) GLES20.glUniformMatrix4fv(l, 1, false, m, 0) }
    override fun vec(name: String, x: Float, y: Float, z: Float, w: Float) {
        val l = prog!!.u(name); if (l < 0) return
        when (SIZES[name]) { 1 -> GLES20.glUniform1f(l, x); 3 -> GLES20.glUniform3f(l, x, y, z); else -> GLES20.glUniform4f(l, x, y, z, w) }
    }
    override fun palette(p: FloatArray) { val l = prog!!.u("uPal"); if (l >= 0) GLES20.glUniform4fv(l, 8, p, 0) }
    override fun draw(mesh: String) {
        val b = bufs[mesh] ?: upload(mesh) ?: return
        if (bound !== b) {
            bound = b
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, b.v); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, b.i)
            GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 32, 0)
            GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, 32, 12)
            GLES20.glVertexAttribPointer(2, 2, GLES20.GL_FLOAT, false, 32, 24)
        }
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, b.n, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    private fun upload(name: String): Buf? {
        val m = mesh(name) ?: return null
        val ids = IntArray(2); GLES20.glGenBuffers(2, ids, 0)
        val v = ByteBuffer.allocateDirect(m.v.size * 4).order(ByteOrder.nativeOrder()); v.asFloatBuffer().put(m.v)
        val i = ByteBuffer.allocateDirect(m.idx.size * 2).order(ByteOrder.nativeOrder()); i.asShortBuffer().put(m.idx)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0]); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m.v.size * 4, v, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ids[1]); GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, m.idx.size * 2, i, GLES20.GL_STATIC_DRAW)
        bound = null
        return Buf(ids[0], ids[1], m.idx.size).also { bufs[name] = it }
    }

    private fun link(vs: String, fs: String): Prog {
        val p = GLES20.glCreateProgram(); val st = IntArray(1)
        for ((t, src) in listOf(GLES20.GL_VERTEX_SHADER to vs, GLES20.GL_FRAGMENT_SHADER to fs)) {
            val s = GLES20.glCreateShader(t); GLES20.glShaderSource(s, src.trim()); GLES20.glCompileShader(s)
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, st, 0)
            if (st[0] == 0) throw IllegalStateException(GLES20.glGetShaderInfoLog(s))
            GLES20.glAttachShader(p, s)
        }
        GLES20.glBindAttribLocation(p, 0, "aP"); GLES20.glBindAttribLocation(p, 1, "aN"); GLES20.glBindAttribLocation(p, 2, "aX")
        GLES20.glBindAttribLocation(p, 3, "aC"); GLES20.glBindAttribLocation(p, 4, "aBi"); GLES20.glBindAttribLocation(p, 5, "aBw")
        GLES20.glLinkProgram(p); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, st, 0)
        if (st[0] == 0) throw IllegalStateException(GLES20.glGetProgramInfoLog(p))
        return Prog(p)
    }

    private companion object {
        /** Taille des uniformes qui ne sont pas des vec4. */
        val SIZES = HashMap<String, Int>().apply {
            for (n in listOf("uMode", "uSkin", "uFace", "uAlpha", "uFlip", "uAdd", "uZombie")) put(n, 1)
            for (n in listOf("uEye", "uSq", "uBend", "uB0", "uB1", "uB2", "uB3", "uRef", "uInv")) put(n, 3)
        }
    }
}

/** Le cadre de la vue : quelle largeur et quelle hauteur de scène on voit, et où sont les pieds. */
internal class MascotFrame(val height: Float = 3.05f, val width: Float = 3.1f, val floor: Float = 0.09f)

/**
 * La mascotte seule, sur fond transparent, par-dessus l'écran Compose. La vue est à peine plus grande qu'elle, pour lui
 * laisser la place de sauter et de lever les bras.
 */
internal class MascotGlView(ctx: Context, val mascot: Mascot, private val frame: MascotFrame) : PacedGlView(ctx) {
    /** Position de la vue dans la fenêtre (pixels), pour suivre le doigt des yeux. */
    @Volatile var left0 = 0f; @Volatile var top0 = 0f
    @Volatile var followFinger = true

    /** Points calculés par point d'écran, dans chaque sens : 1 quand l'appareil lisse lui-même les bords, sinon plus. */
    @Volatile private var fineness = 1f

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(MascotEgl { samples -> if (samples < 4) post { fineness = 2f; fit() } })
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setZOrderOnTop(true)
        setPreserveEGLContextOnPause(true)
        setRenderer(Scene())
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { super.onSizeChanged(w, h, oldw, oldh); fit() }
    private fun fit() {
        if (width <= 0 || height <= 0) return
        // (de près, jamais plus de points que l'écran n'en montre utilement)
        val k = min(fineness * Thrift.scale, kotlin.math.sqrt(MAX_PX / (width.toFloat() * height)))
        holder.setFixedSize(max(1, (width * k).toInt()), max(1, (height * k).toInt()))
    }

    private inner class Scene : Renderer {
        private val gl = MascotGl(); private val vp = FloatArray(16)
        private var w = 1; private var h = 1; private var last = 0L; private val thrift = Thrift()
        /** Images laissées vides quand la taille change : l'écran n'a pas encore pris la nouvelle. */
        private var skip = 0
        private var ex = 0f; private var ey = 0f; private var ez = 1f; private var px = 0.01f; private var unit = 1f

        override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) { gl.create(); last = 0L }
        override fun onSurfaceChanged(g: GL10?, width: Int, height: Int) {
            w = max(1, width); h = max(1, height); skip = 3
            GLES20.glViewport(0, 0, w, h)
            val aspect = w.toFloat() / h
            // toute la largeur utile OU toute la hauteur utile, selon la forme de la vue
            val tall = max(frame.height, frame.width / aspect)
            val fov = 0.40f; val d = tall / 2f / tan(fov / 2f)
            val mid = tall / 2f - frame.floor * tall
            ex = 0f; ey = mid + d * 0.09f; ez = d
            MascotDraw.camera(vp, fov, aspect, ex, ey, ez, 0f, mid, 0f)
            px = tall / h * 1.25f; unit = 1f / tall
        }
        override fun onDrawFrame(g: GL10?) {
            val now = FramePacer.glTime(); val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0f, 0.05f)
            if (last != 0L && mascot.presence > 0.5f && thrift.tick((now - last) / 1e9f, FramePacer.calm)) post { fit() }
            last = now
            GLES20.glClearColor(0f, 0f, 0f, 0f); GLES20.glDepthMask(true)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            if (skip > 0) { skip--; return }
            val fine = h > 700 && Thrift.fine
            if (!gl.ready(mascot, fine)) return
            if (followFinger && MascotFinger.recent()) {
                // du milieu du visage au doigt, en hauteurs de mascotte
                val k = height * unit
                val cx = left0 + width / 2f; val cy = top0 + height * (1f - frame.floor) - 1.45f * k
                mascot.look((MascotFinger.x - cx) / (2.2f * k), (cy - MascotFinger.y) / (2.2f * k))
            }
            mascot.update(dt)
            gl.draw(mascot, vp, ex, ey, ez, px, fine)
        }
    }

    private companion object { const val MAX_PX = 2_000_000f }
}

/** Fond transparent, profondeur, et bords lissés si l'appareil le permet ; [got] reçoit le nombre de points par point. */
internal class MascotEgl(val got: (Int) -> Unit) : EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
            val v = IntArray(1); val n = IntArray(1)
            for (samples in intArrayOf(4, 2, 0)) for (depth in intArrayOf(24, 16)) {
                val a = intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8, EGL10.EGL_DEPTH_SIZE, depth,
                    EGL10.EGL_RENDERABLE_TYPE, 4, EGL10.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL10.EGL_SAMPLES, samples, EGL10.EGL_NONE)
                if (!egl.eglChooseConfig(display, a, null, 0, n) || n[0] <= 0) continue
                val all = arrayOfNulls<EGLConfig>(n[0]); egl.eglChooseConfig(display, a, all, n[0], n)
                for (c in all) {
                    if (c == null) continue
                    fun get(k: Int): Int { egl.eglGetConfigAttrib(display, c, k, v); return v[0] }
                    if (get(EGL10.EGL_RED_SIZE) == 8 && get(EGL10.EGL_ALPHA_SIZE) == 8) { got(samples); return c }
                }
            }
            throw IllegalArgumentException("no EGL config")
        }
}

/** Le doigt de l'enfant, n'importe où dans l'appli (noté par l'activité) : la mascotte le suit des yeux. */
object MascotFinger {
    @Volatile var x = 0f; private set
    @Volatile var y = 0f; private set
    @Volatile private var at = 0L
    fun onTouch(ev: android.view.MotionEvent) { x = ev.x; y = ev.y; at = ev.eventTime }
    fun recent(): Boolean = android.os.SystemClock.uptimeMillis() - at < 900L
    /** Millisecondes depuis le dernier toucher. */
    fun idle(): Long = android.os.SystemClock.uptimeMillis() - at
}
