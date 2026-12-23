package com.goodbrainrot.app.ui.kart

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import com.goodbrainrot.app.ui.garden.MB
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

// ===========================================================================
// Vroum 3D — LE RENDU (OpenGL ES 2.0).
//
// Une image : la scène dans une texture (route, décor, karts, ciel, effets, bulles), une réduction floutée au quart, puis
// l'image finale (bords lissés, lointain flou, halo). L'alpha de la scène garde la part de flou de chaque pixel.
//
// Rien ne bloque l'interface : programmes et maillages sont envoyés par PETITS PAS, un par image ([steps]) ; l'écran de
// chargement s'efface quand [ready] passe à vrai. La qualité suit l'appareil : voir [adapt].
// ===========================================================================
internal class KartGlView(ctx: Context, val renderer: KartRenderer) : PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        setPreserveEGLContextOnPause(true)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
}

/** Tout ce qu'il faut pour une course, préparé hors du fil d'affichage. */
internal class KartScene(val world: KartWorld, val game: KartGame, val models: List<KartModel>)

internal class KartRenderer : GLSurfaceView.Renderer {
    companion object {
        const val TAG = "KartGl"
        private const val NEAR = 0.35f; private const val FAR = 620f
        private const val FXV = 10; private const val MAXQ = 700
        /** les petits objets communs à tous les circuits */
        class Props(val coin: KMesh, val mark: KMesh, val gum: List<KMesh>, val ball: KMesh, val ramp: KMesh, val star: KMesh, val sphere: KMesh)
        val props: Props by lazy { buildProps() }
        private fun mesh(b: MB.() -> Unit) = MB().also { it.b() }.pack()
        private fun buildProps() = Props(
            coin = mesh { push(); rotate(90f, 1f, 0f, 0f); gloss(1f) { rgb(0xFFC21E); spin(floatArrayOf(-0.075f, 0f, -0.075f, 0.36f, -0.11f, 0.40f, -0.10f, 0.47f, -0.04f, 0.50f, 0.04f, 0.50f, 0.10f, 0.47f, 0.11f, 0.40f, 0.075f, 0.36f, 0.075f, 0f), 24) }; pop(); gloss(1f) { rgb(0xFFE88A); star(0f, 0f, 0f, 0.30f, 0.13f) } },
            // le point d'interrogation en volume, au milieu de sa bulle
            mark = mesh { gloss(1f) { rgb(0xFFFFFF); path(floatArrayOf(-0.24f, 0.20f, 0f, 0.105f, -0.22f, 0.36f, 0f, 0.11f, -0.10f, 0.47f, 0f, 0.115f, 0.08f, 0.48f, 0f, 0.115f, 0.22f, 0.38f, 0f, 0.115f, 0.24f, 0.22f, 0f, 0.115f, 0.14f, 0.09f, 0f, 0.115f, 0.03f, -0.01f, 0f, 0.115f, 0.01f, -0.16f, 0f, 0.11f), 12); rgb(0xFF5FA8); ball(0.01f, -0.42f, 0f, 0.135f) } },
            gum = listOf(0xFF5C8A, 0x37C871, 0xFFB02E).map { c -> mesh { gloss(0.95f) { rgb(c); spin(floatArrayOf(0f, 0.74f, 0.06f, 0.80f, 0.30f, 0.76f, 0.62f, 0.62f, 0.86f, 0.42f, 0.98f, 0.20f, 1.0f, 0f), 24) }; gloss(0.2f) { rgb(0xFFFFFF); for (i in 0 until 46) { val a = i * 2.4f; val t = i / 46f; val y = 0.08f + 0.86f * t; val r = 0.80f * sqrt(1f - t * t * 0.9f); ball(cos(a) * r, y, sin(a) * r, 0.035f, lat = 3, lon = 5) } } } },
            ball = mesh { gloss(1f) { val lat = 14; val lon = 24; val base = nv; for (i in 0..lat) { val ph = i / lat.toFloat() * PI.toFloat(); for (j in 0..lon) { val th = j / lon.toFloat() * 6.2832f; val dx = sin(ph) * cos(th); val dy = -cos(ph); val dz = sin(ph) * sin(th); rgb(if (abs(dy) > 0.86f) 0xFFFFFF else if ((j * 6 / lon) % 2 == 0) 0xFF3D6E else 0xFFE23C); vtx(dx * 0.62f, dy * 0.62f, dz * 0.62f, dx, dy, dz, 0f, 0f) } }; quads(base, lat + 1, lon + 1) } },
            // tremplin : un coin bombé à rayures, flèches lumineuses
            ramp = mesh { gloss(0.9f) { val rows = 14; val w = 1.5f; val base = nv; for (i in 0..rows) { val t = i / rows.toFloat(); val y = 1.05f * t * t * (1.6f - 0.6f * t) + 0.02f; val sl = 1.05f * (3.2f * t - 1.8f * t * t) / 3.2f; rgb(if ((i / 2) % 2 == 0) 0xFF5FA8 else 0xFFFFFF); for (x in floatArrayOf(-w, -w * 0.5f, 0f, w * 0.5f, w)) vtx(x, y, 1.6f - 3.2f * t, 0f, 1f, sl, 0f, 0f) }; quads(base, rows + 1, 5)
                for (s in listOf(-1f, 1f)) { val b2 = nv; rgb(0x8A3FF0); for (i in 0..rows) { val t = i / rows.toFloat(); val y = 1.05f * t * t * (1.6f - 0.6f * t) + 0.02f; vtx(s * w, y, 1.6f - 3.2f * t, s, 0f, 0f, 0f, 0f); vtx(s * (w + 0.05f), 0f, 1.6f - 3.2f * t, s, 0f, 0f, 0f, 0f) }; quads(b2, rows + 1, 2); rgb(0xFFD23C); path(FloatArray(8 * 4) { i -> val t = (i / 4) / 7f; when (i % 4) { 0 -> s * w; 1 -> 1.05f * t * t * (1.6f - 0.6f * t) + 0.03f; 2 -> 1.6f - 3.2f * t; else -> 0.09f } }, 8) }
                rgb(0x8A3FF0); rbox(0f, 0.52f, -1.56f, w, 0.52f, 0.05f, 0.04f) } },
            star = mesh { rgb(0xFFD84A, 1.35f); star(0f, 0f, 0f, 0.5f, 0.18f) },
            sphere = mesh { ball(0f, 0f, 0f, 1f, lat = 16, lon = 24) })
    }

    /** Course affichée. En changer relance un chargement par petits pas. */
    @Volatile private var pending: KartScene? = null
    private var scene: KartScene? = null
    @Volatile var ready = false; private set
    @Volatile var failed = false; private set
    @Volatile var workMs = 0f; private set
    @Volatile var tier = 0; private set
    @Volatile var drawn = 0; private set
    fun show(s: KartScene) { ready = false; pending = s }

    private var gen = 0                                   // change à chaque contexte GL : tout est à renvoyer
    private val steps = ArrayDeque<() -> Unit>()
    private var viewW = 1; private var viewH = 1; private var fbW = 0; private var fbH = 0
    private var fbo = 0; private var tex = 0; private var depth = 0; private val sf = IntArray(2); private val st = IntArray(2); private var sw = 1; private var sh = 1
    private var depth24 = false; private var quad = 0; private var fxVbo = 0

    private class Prog(vs: String, fs: String) {
        val id: Int = GLES20.glCreateProgram(); private val u = HashMap<String, Int>(); private val a = HashMap<String, Int>()
        init {
            for ((t, src) in listOf(GLES20.GL_VERTEX_SHADER to vs, GLES20.GL_FRAGMENT_SHADER to fs)) { val s = GLES20.glCreateShader(t); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s); val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0); if (ok[0] == 0) throw RuntimeException("shader: " + GLES20.glGetShaderInfoLog(s)); GLES20.glAttachShader(id, s); GLES20.glDeleteShader(s) }
            GLES20.glLinkProgram(id); val ok = IntArray(1); GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, ok, 0); if (ok[0] == 0) throw RuntimeException("link: " + GLES20.glGetProgramInfoLog(id))
        }
        fun u(n: String) = u.getOrPut(n) { GLES20.glGetUniformLocation(id, n) }
        fun a(n: String) = a.getOrPut(n) { GLES20.glGetAttribLocation(id, n) }
    }
    private lateinit var pLit: Prog; private lateinit var pRoad: Prog; private lateinit var pSky: Prog; private lateinit var pFx: Prog; private lateinit var pBub: Prog; private lateinit var pDown: Prog; private lateinit var pBlur: Prog; private lateinit var pOut: Prog

    private val proj = FloatArray(16); private val view = FloatArray(16); private val vp = FloatArray(16); private val m = FloatArray(16); private val m2 = FloatArray(16); private val km = FloatArray(16)
    private val ident = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private val planes = FloatArray(24)
    private var cam: KartCam? = null
    private var ex = 0f; private var ey = 0f; private var ez = 0f; private val rx = FloatArray(3); private val ux = FloatArray(3); private val fw = FloatArray(3)
    private val fr = KFrame()
    private var lastNs = 0L; private var time = 0f; private var speedFx = 0f; private var flash = 0f; private var flashCol = 0xFFFFFF; private var dtNow = 0.016f

    // ------------------------------------------------------------------ chargement par petits pas
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        gen++; fbo = 0; failed = false; ready = false; lastNs = 0L; steps.clear()
        depth24 = (GLES20.glGetString(GLES20.GL_EXTENSIONS) ?: "").contains("GL_OES_depth24")
        steps += { quad = vbo(floats(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)), 32); val id = IntArray(1); GLES20.glGenBuffers(1, id, 0); fxVbo = id[0]; GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, fxVbo); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, MAXQ * 6 * FXV * 4, null, GLES20.GL_DYNAMIC_DRAW) }
        steps += { pSky = Prog(KartShaders.SKY_VS, KartShaders.SKY_FS) }; steps += { pLit = Prog(KartShaders.LIT_VS, KartShaders.LIT_FS) }; steps += { pRoad = Prog(KartShaders.ROAD_VS, KartShaders.ROAD_FS) }
        steps += { pFx = Prog(KartShaders.FX_VS, KartShaders.FX_FS) }; steps += { pBub = Prog(KartShaders.BUB_VS, KartShaders.BUB_FS) }; steps += { pDown = Prog(KartShaders.QUAD_VS, KartShaders.DOWN_FS) }; steps += { pBlur = Prog(KartShaders.QUAD_VS, KartShaders.BLUR_FS) }; steps += { pOut = Prog(KartShaders.QUAD_VS, KartShaders.OUT_FS) }
        (pending ?: scene)?.let { pending = it }
    }

    private fun queue(s: KartScene) {
        val old = scene; scene = s
        if (old != null && old !== s) steps += { release(old, s) }
        val p = props
        steps += { for (k in listOf(p.coin, p.mark, p.ball, p.ramp, p.star, p.sphere) + p.gum) send(k) }
        steps += { send(s.world.road) }
        for (c in s.world.chunks) steps += { send(c) }
        for (f in s.world.floats) steps += { send(f.mesh) }
        for (k in s.models) steps += { send(k.body); send(k.driver); send(k.wheel) }
        steps += { cam = KartCam(s.world.track); fx.clear(); flash = 0f; speedFx = 0f; if (fbo == 0) target() }
        // une première image dessinée sous l'écran de chargement : les pilotes finissent là leur travail caché
        steps += { frame(s, 0.0001f) }
        steps += { ready = true }
    }

    /** Rend la mémoire de la course d'avant (sauf ce que la nouvelle partage). */
    private fun release(o: KartScene, s: KartScene) {
        fun drop(k: KMesh) { if (k.gen == gen && k.vbo != 0) { GLES20.glDeleteBuffers(2, intArrayOf(k.vbo, k.ibo), 0); k.vbo = 0; k.gen = -1 } }
        for (k in o.models) if (s.models.none { it === k }) { drop(k.body); drop(k.driver); drop(k.wheel) }
        if (o.world !== s.world) { for (c in o.world.chunks) drop(c); for (f in o.world.floats) drop(f.mesh); val r = o.world.road; if (r.gen == gen) { GLES20.glDeleteBuffers(2, intArrayOf(r.vbo, r.ibo), 0); r.gen = -1 } }
    }

    private fun floats(f: FloatArray) = ByteBuffer.allocateDirect(f.size * 4).order(ByteOrder.nativeOrder()).also { it.asFloatBuffer().put(f) }
    private fun vbo(b: java.nio.Buffer, bytes: Int, target: Int = GLES20.GL_ARRAY_BUFFER): Int { val id = IntArray(1); GLES20.glGenBuffers(1, id, 0); GLES20.glBindBuffer(target, id[0]); b.position(0); GLES20.glBufferData(target, bytes, b, GLES20.GL_STATIC_DRAW); GLES20.glBindBuffer(target, 0); return id[0] }
    private fun send(k: KMesh) { if (k.gen == gen) return; k.vbo = vbo(k.v, k.v.capacity()); k.ibo = vbo(k.i, k.count * 2, GLES20.GL_ELEMENT_ARRAY_BUFFER); k.gen = gen }
    private fun send(k: KRoadMesh) { if (k.gen == gen) return; k.vbo = vbo(k.v, k.v.capacity()); k.ibo = vbo(k.i, k.count * 2, GLES20.GL_ELEMENT_ARRAY_BUFFER); k.gen = gen }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { viewW = max(1, w); viewH = max(1, h); skip = 2; if (fbo != 0) try { target() } catch (e: Throwable) { Log.e(TAG, "target", e); failed = true } }

    // ------------------------------------------------------------------ qualité
    /** Échelle de rendu : on ne dessine jamais plus de 1,5 million de pixels ; chaque cran de [tier] allège encore. */
    private fun scale(): Float = min(1f, sqrt(1_500_000f / (viewW.toFloat() * viewH))) * floatArrayOf(1f, 0.84f, 0.70f, 0.58f)[tier]
    private val soft: Boolean get() = tier < 2

    private fun target() {
        if (fbo != 0) { GLES20.glDeleteFramebuffers(3, intArrayOf(fbo, sf[0], sf[1]), 0); GLES20.glDeleteTextures(3, intArrayOf(tex, st[0], st[1]), 0); GLES20.glDeleteRenderbuffers(1, intArrayOf(depth), 0); fbo = 0 }
        val k = scale(); fbW = max(16, (viewW * k).toInt()); fbH = max(16, (viewH * k).toInt()); sw = max(4, fbW / 4); sh = max(4, fbH / 4)
        val id = IntArray(1)
        fun make(w: Int, h: Int): Int { GLES20.glGenTextures(1, id, 0); val t = id[0]; GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t); GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            for (p in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_CLAMP_TO_EDGE); for (p in intArrayOf(GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_TEXTURE_MIN_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_LINEAR); return t }
        fun bind(t: Int): Int { GLES20.glGenFramebuffers(1, id, 0); val f = id[0]; GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, f); GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, t, 0); return f }
        for (i in 0..1) { st[i] = make(sw, sh); sf[i] = bind(st[i]) }
        tex = make(fbW, fbH); val f = bind(tex); GLES20.glGenRenderbuffers(1, id, 0); depth = id[0]; var ok = false
        for (fmt in if (depth24) intArrayOf(0x81A6, GLES20.GL_DEPTH_COMPONENT16) else intArrayOf(GLES20.GL_DEPTH_COMPONENT16)) { GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, depth); GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, fmt, fbW, fbH); GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, depth); GLES20.glGetError(); if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE) { ok = true; break } }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); if (!ok) throw RuntimeException("scene target refused"); fbo = f
    }

    private var frameNo = 0; private var skip = 2; private var acc = 0f; private var cnt = 0; private var slow = 0
    /** Une image sur quinze est chronométrée, travail de la carte graphique compris. Six mesures trop longues : un cran de moins, pour toute la partie. */
    private fun adapt(ms: Float) {
        if (skip > 0) { skip--; return }
        acc += ms; cnt++; if (ms > 12f) slow++
        if (cnt < 6) return
        workMs = acc / cnt; Log.i(TAG, "frame ${"%.1f".format(java.util.Locale.US, workMs)} ms, tier $tier, ${fbW}x$fbH, $drawn triangles"); val s = slow; acc = 0f; cnt = 0; slow = 0
        if (s >= 5 && tier < 3) { tier++; skip = 2; target() }
    }

    // ------------------------------------------------------------------ une image
    override fun onDrawFrame(gl: GL10?) {
        val now = FramePacer.glTime(); val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0.0005f, 0.05f); lastNs = now
        try {
            if (failed) { clear(); return }
            pending?.let { pending = null; ready = false; queue(it) }
            if (steps.isNotEmpty()) { val t0 = System.nanoTime(); steps.removeFirst().invoke(); val ms = (System.nanoTime() - t0) / 1000000; if (ms > 30) Log.i(TAG, "load step $ms ms, ${steps.size} left"); if (!ready) { GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); clear() }; return }
            val s = scene ?: run { clear(); return }
            val sample = ++frameNo % 15 == 0; var t0 = 0L
            if (sample) { GLES20.glFinish(); t0 = System.nanoTime() }
            s.game.update(dt); frame(s, if (s.game.paused) 0f else dt)
            if (sample) { GLES20.glFinish(); adapt((System.nanoTime() - t0) / 1e6f) }
        } catch (e: Throwable) { Log.e(TAG, "frame", e); failed = true }
    }
    private fun clear() { GLES20.glClearColor(0.55f, 0.80f, 0.98f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT) }

    private fun lin(c: Int, k: Float = 1f): FloatArray { val f = FloatArray(3); for (i in 0..2) { val v = ((c shr (16 - i * 8)) and 255) / 255f; f[i] = v * v * k }; return f }
    private fun light(p: Prog, md: KMood) {
        GLES20.glUseProgram(p.id); GLES20.glUniform3f(p.u("uCam"), ex, ey, ez); GLES20.glUniform3fv(p.u("uSun"), 1, md.sun, 0)
        GLES20.glUniform3fv(p.u("uSunCol"), 1, lin(md.sunCol, 1.15f), 0); GLES20.glUniform3fv(p.u("uZen"), 1, lin(md.zenith), 0); GLES20.glUniform3fv(p.u("uHor"), 1, lin(md.horizon), 0); GLES20.glUniform3fv(p.u("uUpC"), 1, lin(md.ambUp), 0); GLES20.glUniform3fv(p.u("uDnC"), 1, lin(md.ambDown, 0.8f), 0)
        GLES20.glUniform4f(p.u("uFar"), 34f, 1f / 110f, 60f, 0.0042f)
    }

    private fun frame(s: KartScene, dt: Float) {
        val g = s.game; val w = s.world; val c = cam ?: return; val me = g.me; time += dt; dtNow = dt; drawn = 0
        val wide = fbW > fbH
        c.update(me, max(dt, 0.0001f), wide, if (g.started) 0f else (g.countT / KartGame.COUNT_S).coerceIn(0f, 1f), g.overT)
        ex = c.ex; ey = c.ey; ez = c.ez
        fw[0] = c.lx - ex; fw[1] = c.ly - ey; fw[2] = c.lz - ez; norm(fw)
        cross(fw, c.ux, c.uy, c.uz, rx); norm(rx); cross(rx, fw[0], fw[1], fw[2], ux)
        val asp = fbW.toFloat() / fbH; Matrix.perspectiveM(proj, 0, c.fov, asp, NEAR, FAR); Matrix.setLookAtM(view, 0, ex, ey, ez, ex + fw[0], ey + fw[1], ez + fw[2], ux[0], ux[1], ux[2]); Matrix.multiplyMM(vp, 0, proj, 0, view, 0); cull()
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo); GLES20.glViewport(0, 0, fbW, fbH); GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthFunc(GLES20.GL_LEQUAL); GLES20.glDepthMask(true); GLES20.glDisable(GLES20.GL_BLEND); GLES20.glEnable(GLES20.GL_CULL_FACE); GLES20.glCullFace(GLES20.GL_BACK)
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)

        // --- karts d'abord (ils cachent le reste), puis décor, objets, route, ciel
        light(pLit, w.mood); GLES20.glUniformMatrix4fv(pLit.u("uVP"), 1, false, vp, 0)
        for (n in 0..2) GLES20.glEnableVertexAttribArray(pLit.a(arrayOf("aPos", "aNrm", "aCol")[n]))
        fx.begin()
        for (k in g.karts) kart(s, k)
        objects(s)
        lit(1f); place(ident, 1f, 1f, 1f)
        for (k in w.chunks) if (visible(k.cx, k.cy, k.cz, k.r)) draw(k)
        for (f in w.floats) { Matrix.setIdentityM(m, 0); val b = sin(time * f.rate + f.x); Matrix.translateM(m, 0, f.x, f.y + (if (f.hop) abs(b) * f.amp else b * f.amp), f.z); if (f.turn != 0f) Matrix.rotateM(m, 0, time * f.turn, 0f, 1f, 0f); if (f.size != 1f) Matrix.scaleM(m, 0, f.size, f.size, f.size); if (visible(f.x + f.mesh.cx * f.size, f.y + f.mesh.cy * f.size, f.z + f.mesh.cz * f.size, f.mesh.r * f.size + 1f)) { place(m, 1f, 1f, 1f); draw(f.mesh) } }
        for (n in arrayOf("aPos", "aNrm", "aCol")) GLES20.glDisableVertexAttribArray(pLit.a(n))

        light(pRoad, w.mood); GLES20.glUniformMatrix4fv(pRoad.u("uVP"), 1, false, vp, 0); GLES20.glUniform1f(pRoad.u("uTime"), time % 1000f); GLES20.glUniform1f(pRoad.u("uHalf"), KartTrack.HALF)
        val r = w.road; GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, r.vbo); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, r.ibo); GLES20.glDisable(GLES20.GL_CULL_FACE)
        val ra = intArrayOf(pRoad.a("aPos"), pRoad.a("aNrm"), pRoad.a("aLs"), pRoad.a("aCol")); for (a in ra) GLES20.glEnableVertexAttribArray(a)
        GLES20.glVertexAttribPointer(ra[0], 3, GLES20.GL_FLOAT, false, KRoadMesh.STRIDE, 0); GLES20.glVertexAttribPointer(ra[1], 4, GLES20.GL_BYTE, true, KRoadMesh.STRIDE, 12); GLES20.glVertexAttribPointer(ra[2], 2, GLES20.GL_FLOAT, false, KRoadMesh.STRIDE, 16); GLES20.glVertexAttribPointer(ra[3], 4, GLES20.GL_UNSIGNED_BYTE, true, KRoadMesh.STRIDE, 24)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, r.count, GLES20.GL_UNSIGNED_SHORT, 0); drawn += r.count / 3
        for (a in ra) GLES20.glDisableVertexAttribArray(a); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)

        light(pSky, w.mood); val th = tan(c.fov * PI.toFloat() / 360f); GLES20.glUniform3f(pSky.u("uR"), rx[0] * th * asp, rx[1] * th * asp, rx[2] * th * asp); GLES20.glUniform3f(pSky.u("uU"), ux[0] * th, ux[1] * th, ux[2] * th); GLES20.glUniform3f(pSky.u("uF"), fw[0], fw[1], fw[2])
        GLES20.glUniform4f(pSky.u("uBow"), 0.30f, -0.16f, -0.94f, w.mood.rainbow); GLES20.glUniform1f(pSky.u("uTime"), time % 1000f); GLES20.glUniform1f(pSky.u("uStars"), w.mood.stars); GLES20.glDepthMask(false); fullscreen(pSky)

        // --- transparences : couleurs pré-multipliées, l'alpha de la scène (le flou) n'est pas touché
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE)
        fx.live(dt); fx.flush()
        GLES20.glEnable(GLES20.GL_CULL_FACE); bubbles(s); GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDisable(GLES20.GL_BLEND); GLES20.glDisable(GLES20.GL_DEPTH_TEST)

        // --- flou et image finale
        if (soft) {
            GLES20.glViewport(0, 0, sw, sh); GLES20.glUseProgram(pDown.id); GLES20.glUniform1i(pDown.u("uT"), 0); GLES20.glUniform2f(pDown.u("uPx"), 1f / fbW, 1f / fbH); pass(sf[0], tex, pDown)
            GLES20.glUseProgram(pBlur.id); GLES20.glUniform1i(pBlur.u("uT"), 0); GLES20.glUniform2f(pBlur.u("uPx"), 1f / sw, 0f); pass(sf[1], st[0], pBlur); GLES20.glUniform2f(pBlur.u("uPx"), 0f, 1f / sh); pass(sf[0], st[1], pBlur)
        }
        val want = if (me.boostT > 0f || me.starT > 0f) 1f else if (me.padT > 0f) 0.7f else 0f; speedFx += (want - speedFx) * min(1f, dt * 5f); flash = max(0f, flash - dt * 2.6f)
        GLES20.glViewport(0, 0, viewW, viewH); GLES20.glUseProgram(pOut.id); GLES20.glUniform1i(pOut.u("uT"), 0); GLES20.glUniform1i(pOut.u("uB"), 1); GLES20.glUniform2f(pOut.u("uPx"), 1f / fbW, 1f / fbH); GLES20.glUniform4f(pOut.u("uFx"), speedFx, flash * 0.45f, if (soft) 1f else 0f, time % 100f); GLES20.glUniform1f(pOut.u("uAsp"), viewW.toFloat() / viewH)
        GLES20.glUniform3f(pOut.u("uFlash"), ((flashCol shr 16) and 255) / 255f, ((flashCol shr 8) and 255) / 255f, (flashCol and 255) / 255f)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, st[0]); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); pass(0, tex, pOut)
    }
    private fun pass(target: Int, from: Int, p: Prog) { GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, from); fullscreen(p) }
    private fun fullscreen(p: Prog) { val a = p.a("aPos"); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad); GLES20.glEnableVertexAttribArray(a); GLES20.glVertexAttribPointer(a, 2, GLES20.GL_FLOAT, false, 8, 0); GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4); GLES20.glDisableVertexAttribArray(a) }

    private fun norm(v: FloatArray) { val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-6f); v[0] /= l; v[1] /= l; v[2] /= l }
    private fun cross(a: FloatArray, x: Float, y: Float, z: Float, o: FloatArray) { o[0] = a[1] * z - a[2] * y; o[1] = a[2] * x - a[0] * z; o[2] = a[0] * y - a[1] * x }
    private fun cull() { for (i in 0..5) { val r = i / 2; val s = if (i % 2 == 0) 1f else -1f; val a = vp[3] + s * vp[r]; val b = vp[7] + s * vp[4 + r]; val c = vp[11] + s * vp[8 + r]; val d = vp[15] + s * vp[12 + r]; val l = sqrt(a * a + b * b + c * c); planes[i * 4] = a / l; planes[i * 4 + 1] = b / l; planes[i * 4 + 2] = c / l; planes[i * 4 + 3] = d / l } }
    private fun visible(x: Float, y: Float, z: Float, r: Float): Boolean { for (i in 0..5) if (planes[i * 4] * x + planes[i * 4 + 1] * y + planes[i * 4 + 2] * z + planes[i * 4 + 3] < -r) return false; return true }

    private fun lit(k: Float, r: Float = 0f, g: Float = 0f, b: Float = 0f, a: Float = 0f) { GLES20.glUniform1f(pLit.u("uLit"), k); GLES20.glUniform4f(pLit.u("uTint"), r, g, b, a) }
    /** Place le prochain maillage ; [sx]… : étirements contenus dans la matrice (pour garder des normales justes). */
    private fun place(mm: FloatArray, sx: Float, sy: Float, sz: Float) { GLES20.glUniformMatrix4fv(pLit.u("uM"), 1, false, mm, 0); GLES20.glUniform3f(pLit.u("uNs"), 1f / (sx * sx), 1f / (sy * sy), 1f / (sz * sz)) }
    private fun draw(k: KMesh) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, k.vbo); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, k.ibo)
        GLES20.glVertexAttribPointer(pLit.a("aPos"), 3, GLES20.GL_FLOAT, false, KMesh.STRIDE, 0); GLES20.glVertexAttribPointer(pLit.a("aNrm"), 4, GLES20.GL_BYTE, true, KMesh.STRIDE, 12); GLES20.glVertexAttribPointer(pLit.a("aCol"), 4, GLES20.GL_UNSIGNED_BYTE, true, KMesh.STRIDE, 16)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, k.count, GLES20.GL_UNSIGNED_SHORT, 0); drawn += k.count / 3
    }

    /** Matrice d'une chose posée sur la route : repère de la route, écart [lat], hauteur [h]. */
    private fun onRoad(t: KartTrack, s: Float, lat: Float, h: Float, o: FloatArray) {
        t.at(s, fr); o[0] = fr.rx; o[1] = fr.ry; o[2] = fr.rz; o[3] = 0f; o[4] = fr.ux; o[5] = fr.uy; o[6] = fr.uz; o[7] = 0f; o[8] = -fr.tx; o[9] = -fr.ty; o[10] = -fr.tz; o[11] = 0f; o[12] = fr.px(lat, h); o[13] = fr.py(lat, h); o[14] = fr.pz(lat, h); o[15] = 1f
    }

    private val roll = FloatArray(KartGame.KARTS); private val steer = FloatArray(KartGame.KARTS); private val pitch = FloatArray(KartGame.KARTS); private val lean = FloatArray(KartGame.KARTS); private val lastV = FloatArray(KartGame.KARTS); private val emit = FloatArray(KartGame.KARTS)
    private fun kart(s: KartScene, k: Kart) {
        val t = s.world.track; val md = s.models[k.id]; val i = k.id; val dt = dtNow; val e = { r: Float -> 1f - exp(-r * dt) }
        roll[i] = (roll[i] + k.v * dt) % 1000f
        steer[i] += ((k.latV * 0.055f).coerceIn(-0.42f, 0.42f) + k.drift * 0.16f - steer[i]) * e(12f)
        lean[i] += ((-k.latV * 0.020f).coerceIn(-0.16f, 0.16f) - k.drift * 0.05f - lean[i]) * e(8f)
        val acc = if (dt > 0.001f) ((k.v - lastV[i]) / dt).coerceIn(-25f, 25f) else 0f; lastV[i] = k.v; pitch[i] += (acc * 0.0045f + (if (k.air) (k.vh * 0.028f).coerceIn(-0.30f, 0.32f) else 0f) - pitch[i]) * e(7f)
        onRoad(t, k.s, k.lat, k.h, km)
        if (!visible(km[12], km[13] + 0.7f, km[14], 2.4f)) return
        val deg = 57.29578f
        val sp = if (k.spinT > 0f) { val u = 1f - k.spinT / k.spinMax; (1f - (1f - u) * (1f - u)) * 720f } else 0f
        val tr = if (k.trickOn) { val u = k.trick; u * u * (3f - 2f * u) * 360f } else 0f
        Matrix.rotateM(km, 0, -steer[i] * 0.85f * deg - k.drift * 11f + sp, 0f, 1f, 0f)
        Matrix.rotateM(km, 0, pitch[i] * deg, 1f, 0f, 0f); Matrix.rotateM(km, 0, lean[i] * deg, 0f, 0f, 1f)
        if (tr != 0f) { Matrix.translateM(km, 0, 0f, 0.7f, 0f); Matrix.rotateM(km, 0, tr, 0f, 1f, 0f); Matrix.rotateM(km, 0, sin(tr / deg / 2f) * 20f, 0f, 0f, 1f); Matrix.translateM(km, 0, 0f, -0.7f, 0f) }
        val hum = sin(time * 46f + i) * 0.006f * min(1f, k.v / 10f); val sq = 1f - 0.16f * k.squash + hum; val big = if (k.starT > 0f) 1.06f else 1f; Matrix.scaleM(km, 0, big / sqrt(sq), big * sq, big / sqrt(sq))
        val shade = lightAt(s.world, k.s, k.lat)
        if (k.starT > 0f) { val h = KartWorld.hsv(time * 420f + i * 40f, 0.55f, 1f); lit(shade, ((h shr 16) and 255) / 255f, ((h shr 8) and 255) / 255f, (h and 255) / 255f, 0.38f) } else lit(shade)
        place(km, 1f, 1f, 1f); draw(md.body)
        for (w in md.wheels) { System.arraycopy(km, 0, m, 0, 16); Matrix.translateM(m, 0, w.x, w.y, w.z); if (w.steer) Matrix.rotateM(m, 0, -steer[i] * 1.7f * deg, 0f, 1f, 0f); Matrix.rotateM(m, 0, -roll[i] / w.r * deg % 360f, 1f, 0f, 0f); Matrix.scaleM(m, 0, w.w, w.r, w.r); place(m, w.w, w.r, w.r); draw(md.wheel) }
        // le pilote : il se penche dans les virages, se retourne vers ce qu'il double, lève la tête en l'air
        System.arraycopy(km, 0, m, 0, 16); Matrix.translateM(m, 0, 0f, 0.55f + md.seat, 0.20f); Matrix.rotateM(m, 0, -lean[i] * 1.9f * deg + k.drift * -7f, 0f, 0f, 1f); Matrix.rotateM(m, 0, -pitch[i] * 0.9f * deg + sin(time * 9f + i * 2f) * 1.2f, 1f, 0f, 0f); Matrix.rotateM(m, 0, -steer[i] * 0.7f * deg, 0f, 1f, 0f)
        val b2 = 1f + 0.05f * k.squash; Matrix.scaleM(m, 0, b2, 1f / b2, b2); place(m, 1f, 1f, 1f); draw(md.driver); lit(1f)
        trail(k, md, i, dt)
    }

    private fun lightAt(w: KartWorld, s: Float, lat: Float): Float { val i = Math.floorMod(s.toInt(), w.track.n); val c = ((lat + KartTrack.HALF) / (2f * KartTrack.HALF) * 5f).toInt().coerceIn(0, 5); return 0.35f + 0.65f * (w.road.v.get((i * 6 + c) * KRoadMesh.STRIDE + 24).toInt() and 255) / 255f }

    /** Flammes, étincelles de glissade, poussière, étoiles : à partir de la matrice du kart. */
    private fun at(x: Float, y: Float, z: Float, o: FloatArray) { for (q in 0..2) o[q] = km[q] * x + km[4 + q] * y + km[8 + q] * z + km[12 + q] }
    private val p3 = FloatArray(3)
    private fun trail(k: Kart, md: KartModel, i: Int, dt: Float) {
        if (dt <= 0f) return
        emit[i] += dt * 60f; val n = emit[i].toInt().coerceAtMost(3); emit[i] -= emit[i].toInt()
        for (q in 0 until n) for (s in intArrayOf(-1, 1)) {
            val vx = fr.tx * k.v; val vy = fr.ty * k.v; val vz = fr.tz * k.v
            if (k.fast) { at(s * 0.43f, 0.80f + md.seat, 1.38f, p3); val star = k.starT > 0f; val c = if (star) KartWorld.hsv(time * 500f + s * 60f, 0.7f, 1f) else if (rnd.nextFloat() < 0.5f) 0xFFC93A else 0xFF7A1A
                fx.spawn(1, p3, vx * 0.72f, vy * 0.72f + rnd.nextFloat() * 0.6f, vz * 0.72f, 0.20f, 0.34f, 0.05f, c, 0f, 0f); if (rnd.nextFloat() < 0.35f) fx.spawn(1, p3, vx * 0.8f, vy * 0.8f, vz * 0.8f, 0.10f, 0.20f, 0.1f, 0xFFF6D0, 0f, 0f)
                if (star && rnd.nextFloat() < 0.4f) fx.spawn(2, p3, vx * 0.3f + rf(2f), vy * 0.3f + 1.5f + rf(1f), vz * 0.3f + rf(2f), 0.7f, 0.20f, 0.06f, c, 1f, -2f) }
            if (abs(k.drift) > 0.35f && !k.air) { at(s * 0.80f, 0.06f, 0.95f, p3); if (rnd.nextFloat() < 0.6f) fx.spawn(3, p3, vx * 0.55f + rf(2.2f) + fr.ux * 2f, vy * 0.55f + fr.uy * 2.4f, vz * 0.55f + rf(2.2f) + fr.uz * 2f, 0.28f, 0.12f, 0.02f, if (abs(k.drift) > 0.75f) 0xFFB030 else 0x59D0FF, 0f, -9f) }
            val dust = if (k.squash > 0.4f) 0.9f else 0.10f + abs(k.drift) * 0.25f
            if (!k.air && k.v > 6f && dust > rnd.nextFloat()) { at(s * 0.80f, 0.12f, 1.0f, p3); fx.spawn(6, p3, vx * 0.35f + rf(0.8f), vy * 0.35f + 0.8f, vz * 0.35f + rf(0.8f), 0.55f, 0.16f, 0.62f, if (fr.sky > 0.5f) KartWorld.hsv(rnd.nextFloat() * 360f, 0.22f, 1f) else 0xF4ECE4, 0.55f, 0.5f) }
        }
        // toupie : quelques étoiles tournent au-dessus de la tête
        if (k.spinT > 0f) for (q in 0..2) { val a = time * 7f + q * 2.094f; at(cos(a) * 0.55f, 1.95f, sin(a) * 0.55f, p3); fx.now(2, p3, 0.19f, 0xFFD23C, 1f) }
        // ombre : quatre bandes qui épousent la route, plus légère et plus large quand le kart est en l'air
    }
    private fun rf(a: Float) = (rnd.nextFloat() * 2f - 1f) * a
    private val rnd = Random(5)

    // ------------------------------------------------------------------ objets de la piste
    private val shown = FloatArray(4 * 64); private var nBub = 0
    private fun objects(s: KartScene) {
        val g = s.game; val t = s.world.track; val p = props; nBub = 0; val base = g.me.s
        for (k in g.karts) { val d = k.s - base; if (d < -14f || d > 130f) continue; val f = 1f + k.h * 0.10f; fx.strip(t, k.s - 1.45f * f, k.s + 1.38f * f, k.lat - 1.08f * f, k.lat + 1.08f * f, 0.035f, 0, 0x181030, (0.62f / (1f + k.h * 0.5f))) }
        for (o in g.objs) {
            var d = (o.s - base) % t.n; if (d < -t.n / 2f) d += t.n; if (d > t.n / 2f) d -= t.n
            if (d < -9f || d > 150f) continue
            when (o.kind) {
                KObj.PAD -> fx.strip(t, o.s - 2.1f, o.s + 2.1f, o.lat - 1.35f, o.lat + 1.35f, 0.03f, 4, 0xFF7A1A, 0.95f)
                KObj.RAMP -> { onRoad(t, o.s, o.lat, 0f, m); if (visible(m[12], m[13], m[14], 2.5f)) { lit(lightAt(s.world, o.s, o.lat)); place(m, 1f, 1f, 1f); draw(p.ramp) }; fx.strip(t, o.s - 1.9f, o.s + 2.0f, o.lat - 1.8f, o.lat + 1.8f, 0.03f, 0, 0x181030, 0.5f) }
                KObj.COIN -> { if (o.off > 0f || d > 85f) continue; onRoad(t, o.s, o.lat, o.h, m); if (!visible(m[12], m[13], m[14], 1f)) continue; Matrix.rotateM(m, 0, time * 170f + o.s * 24f, 0f, 1f, 0f); lit(lightAt(s.world, o.s, o.lat)); place(m, 1f, 1f, 1f); draw(p.coin); if (o.h < 1.2f && d < 45f) fx.strip(t, o.s - 0.45f, o.s + 0.45f, o.lat - 0.45f, o.lat + 0.45f, 0.03f, 1, 0x181030, 0.34f) }
                KObj.BOX -> { if (o.off > 0f) continue; val b = 0.10f * sin(time * 2.6f + o.lat); onRoad(t, o.s, o.lat, o.h + 0.12f + b, m); if (!visible(m[12], m[13], m[14], 1.4f)) continue; val q = 1f - o.pop * 0.7f
                    if (nBub < 60) { val a = nBub++ * 4; shown[a] = m[12]; shown[a + 1] = m[13]; shown[a + 2] = m[14]; shown[a + 3] = 0.98f * q }
                    Matrix.rotateM(m, 0, sin(time * 1.8f + o.lat) * 32f, 0f, 1f, 0f); Matrix.scaleM(m, 0, q * 1.12f, q * 1.12f, q * 1.12f); lit(1f); place(m, 1f, 1f, 1f); draw(p.mark); fx.strip(t, o.s - 1f, o.s + 1f, o.lat - 1f, o.lat + 1f, 0.03f, 1, 0x302060, 0.45f) }
                KObj.GUM -> { val gone = o.off > 0f; if (gone && o.pop <= 0f) continue; onRoad(t, o.s, o.lat, 0f, m); if (!visible(m[12], m[13], m[14], 1.5f)) continue; val j = 1f + 0.05f * sin(time * 5f + o.s); val q = 1f - o.pop; Matrix.scaleM(m, 0, q / j, q * j, q / j); lit(lightAt(s.world, o.s, o.lat)); place(m, 1f, 1f, 1f); draw(p.gum[o.s.toInt() % 3]); fx.strip(t, o.s - 1.2f, o.s + 1.2f, o.lat - 1.2f, o.lat + 1.2f, 0.03f, 1, 0x181030, 0.6f) }
                KObj.JELLY -> { val q = 1f - o.pop * 0.6f; fx.strip(t, o.s - 1.35f * q, o.s + 1.35f * q, o.lat - 1.35f * q, o.lat + 1.35f * q, 0.045f, 7, 0x3BCB6A, 0.92f) }
            }
        }
        for (b in g.balls) { onRoad(t, b.s, b.lat, b.h, m); if (!visible(m[12], m[13], m[14], 1f)) continue; Matrix.rotateM(m, 0, -b.t * 900f % 360f, 1f, 0f, 0f); lit(1f); place(m, 1f, 1f, 1f); draw(p.ball); fx.strip(t, b.s - 0.7f, b.s + 0.7f, b.lat - 0.7f, b.lat + 0.7f, 0.035f, 1, 0x181030, 0.55f); p3[0] = m[12]; p3[1] = m[13]; p3[2] = m[14]; if (dtNow > 0f) fx.spawn(1, p3, 0f, 0f, 0f, 0.35f, 0.42f, 0.05f, 0xFF7FA8, 0f, 0f) }
        for (k in g.karts) if (k.bubbleT > 0f && nBub < 60) { onRoad(t, k.s, k.lat, k.h + 0.85f, m); val a = nBub++ * 4; val blink = if (k.bubbleT < 2f) 0.94f + 0.06f * sin(time * 22f) else 1f; shown[a] = m[12]; shown[a + 1] = m[13]; shown[a + 2] = m[14]; shown[a + 3] = 1.72f * blink }
    }

    private fun bubbles(s: KartScene) {
        light(pBub, s.world.mood); GLES20.glUniformMatrix4fv(pBub.u("uVP"), 1, false, vp, 0); GLES20.glUniform1f(pBub.u("uTime"), time % 1000f)
        val k = props.sphere; val a = pBub.a("aPos"); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, k.vbo); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, k.ibo); GLES20.glEnableVertexAttribArray(a); GLES20.glVertexAttribPointer(a, 3, GLES20.GL_FLOAT, false, KMesh.STRIDE, 0)
        GLES20.glUniform4f(pBub.u("uCol"), 0.95f, 0.55f, 1.0f, 1f)
        for (i in 0 until nBub) { GLES20.glUniform4f(pBub.u("uB"), shown[i * 4], shown[i * 4 + 1], shown[i * 4 + 2], shown[i * 4 + 3]); GLES20.glDrawElements(GLES20.GL_TRIANGLES, k.count, GLES20.GL_UNSIGNED_SHORT, 0) }
        GLES20.glUniform4f(pBub.u("uCol"), 0.65f, 0.85f, 1.0f, 0.8f)
        for ((i, b) in s.world.soap.withIndex()) { val y = b[1] + sin(time * 0.7f + i) * 0.5f; if (!visible(b[0], y, b[2], b[3])) continue; val dx = b[0] - ex; val dz = b[2] - ez; if (dx * dx + dz * dz > 8100f) continue; GLES20.glUniform4f(pBub.u("uB"), b[0], y, b[2], b[3]); GLES20.glDrawElements(GLES20.GL_TRIANGLES, k.count, GLES20.GL_UNSIGNED_SHORT, 0) }
        GLES20.glDisableVertexAttribArray(a); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    /** Réactions visuelles aux événements du jeu (appelées depuis l'interface, prises en compte à l'image suivante). */
    fun react(e: KEvent) { when (e) { KEvent.HIT -> { flashCol = 0xFFC0D8; flash = 0.8f; burst = 14 }; KEvent.ROCKET, KEvent.STAR -> { flashCol = 0xFFF0B0; flash = 0.8f; burst = 18 }; KEvent.TRICK -> burst = 16; KEvent.COIN -> sparkle = 3; KEvent.POP -> burst = 10; KEvent.FINISH -> burst = 40; else -> {} } }
    @Volatile private var burst = 0; @Volatile private var sparkle = 0

    // ------------------------------------------------------------------ étincelles et marques
    private val fx = Fx()
    private inner class Fx {
        private val buf = ByteBuffer.allocateDirect(MAXQ * 6 * FXV * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); private val arr = FloatArray(MAXQ * 6 * FXV); private var q = 0
        // particules : genre, x y z, vx vy vz, vie, durée, taille de départ et d'arrivée, r g b, opacité, chute
        private val P = 16; private val maxP = 420; private val d = FloatArray(maxP * P); private var np = 0
        private val f2 = KFrame()
        fun clear() { np = 0; q = 0 }
        fun begin() { q = 0 }
        fun spawn(kind: Int, p: FloatArray, vx: Float, vy: Float, vz: Float, life: Float, s0: Float, s1: Float, c: Int, a: Float, g: Float) {
            if (np >= maxP) return; val o = np++ * P; d[o] = kind.toFloat(); d[o + 1] = p[0]; d[o + 2] = p[1]; d[o + 3] = p[2]; d[o + 4] = vx; d[o + 5] = vy; d[o + 6] = vz; d[o + 7] = 0f; d[o + 8] = life; d[o + 9] = s0; d[o + 10] = s1; d[o + 11] = ((c shr 16) and 255) / 255f; d[o + 12] = ((c shr 8) and 255) / 255f; d[o + 13] = (c and 255) / 255f; d[o + 14] = a; d[o + 15] = g }
        private fun vert(o: Int, x: Float, y: Float, z: Float, u: Float, v: Float, k: Float, r: Float, g: Float, b: Float, a: Float) { arr[o] = x; arr[o + 1] = y; arr[o + 2] = z; arr[o + 3] = u; arr[o + 4] = v; arr[o + 5] = k; arr[o + 6] = r; arr[o + 7] = g; arr[o + 8] = b; arr[o + 9] = a }
        private fun board(kind: Float, x: Float, y: Float, z: Float, s: Float, rot: Float, r: Float, g: Float, b: Float, a: Float, sy: Float = 1f) {
            if (q >= MAXQ) return; val o = q++ * 6 * FXV; val c = cos(rot) * s; val n = sin(rot) * s
            for (i in 0..5) { val u = if (i == 0 || i == 3 || i == 5) -1f else 1f; val v = if (i == 0 || i == 1 || i == 3) -1f else 1f; val uu = if (i == 1 || i == 2 || i == 4) 1f else -1f; val vv = if (i == 2 || i == 4 || i == 5) 1f else -1f; val a1 = uu * c - vv * n * sy; val b1 = uu * n + vv * c * sy
                vert(o + i * FXV, x + rx[0] * a1 + ux[0] * b1, y + rx[1] * a1 + ux[1] * b1, z + rx[2] * a1 + ux[2] * b1, uu, vv, kind, r, g, b, a); if (u == v) continue } }
        fun now(kind: Int, p: FloatArray, s: Float, c: Int, a: Float) = board(kind.toFloat(), p[0], p[1], p[2], s, 0f, ((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f, a)
        /** Marque qui épouse la route, de [s0] à [s1], en quatre bandes. */
        fun strip(t: KartTrack, s0: Float, s1: Float, l0: Float, l1: Float, h: Float, kind: Int, c: Int, a: Float) {
            val n = 4; if (q + n > MAXQ) return; val r = ((c shr 16) and 255) / 255f * a; val g = ((c shr 8) and 255) / 255f * a; val b = (c and 255) / 255f * a
            t.at(s0, f2); var ax = f2.px(l0, h); var ay = f2.py(l0, h); var az = f2.pz(l0, h); var bx = f2.px(l1, h); var by = f2.py(l1, h); var bz = f2.pz(l1, h); var v = -1f
            for (i in 1..n) { t.at(s0 + (s1 - s0) * i / n, f2); val cx = f2.px(l0, h); val cy = f2.py(l0, h); val cz = f2.pz(l0, h); val dx = f2.px(l1, h); val dy = f2.py(l1, h); val dz = f2.pz(l1, h); val w = i * 2f / n - 1f; val o = q++ * 6 * FXV; val k = kind.toFloat()
                vert(o, ax, ay, az, -1f, v, k, r, g, b, a); vert(o + FXV, bx, by, bz, 1f, v, k, r, g, b, a); vert(o + 2 * FXV, dx, dy, dz, 1f, w, k, r, g, b, a); vert(o + 3 * FXV, ax, ay, az, -1f, v, k, r, g, b, a); vert(o + 4 * FXV, dx, dy, dz, 1f, w, k, r, g, b, a); vert(o + 5 * FXV, cx, cy, cz, -1f, w, k, r, g, b, a)
                ax = cx; ay = cy; az = cz; bx = dx; by = dy; bz = dz; v = w }
        }
        fun live(dt: Float) {
            val s = scene ?: return; val me = s.game.me
            if (burst > 0 || sparkle > 0) { onRoad(s.world.track, me.s, me.lat, me.h + 0.8f, m2); p3[0] = m2[12]; p3[1] = m2[13]; p3[2] = m2[14]; val n = burst; val c = sparkle; burst = 0; sparkle = 0
                for (i in 0 until n) spawn(2, p3, fr0(me, 0) + rf(5f), fr0(me, 1) + 3f + rf(3f), fr0(me, 2) + rf(5f), 0.9f, 0.22f, 0.08f, KartWorld.hsv(rnd.nextFloat() * 360f, 0.6f, 1f), 1f, -8f)
                for (i in 0 until c) spawn(2, p3, fr0(me, 0) + rf(2f), fr0(me, 1) + 2.5f + rf(1f), fr0(me, 2) + rf(2f), 0.45f, 0.16f, 0.04f, 0xFFE27A, 1f, -4f) }
            var i = 0
            while (i < np) { val o = i * P; d[o + 7] += dt; if (d[o + 7] >= d[o + 8]) { np--; System.arraycopy(d, np * P, d, o, P); continue }
                d[o + 5] += d[o + 15] * dt; d[o + 1] += d[o + 4] * dt; d[o + 2] += d[o + 5] * dt; d[o + 3] += d[o + 6] * dt
                val u = d[o + 7] / d[o + 8]; val z = d[o + 9] + (d[o + 10] - d[o + 9]) * u; val al = (1f - u) * min(1f, u * 8f + 0.3f); val k = d[o]; val pre = if (d[o + 14] > 0f) d[o + 14] * al else al
                board(k, d[o + 1], d[o + 2], d[o + 3], z, if (k == 2f) d[o + 7] * 5f + i else if (k == 3f) kotlin.math.atan2(-(d[o + 4] * rx[0] + d[o + 5] * rx[1] + d[o + 6] * rx[2]), d[o + 4] * ux[0] + d[o + 5] * ux[1] + d[o + 6] * ux[2]) else 0f, d[o + 11] * pre, d[o + 12] * pre, d[o + 13] * pre, d[o + 14] * al, if (k == 3f) 3f else 1f); i++ }
        }
        private fun fr0(k: Kart, i: Int): Float = -m2[8 + i] * k.v * 0.85f
        fun flush() {
            if (q == 0) return; buf.clear(); buf.put(arr, 0, q * 6 * FXV).position(0)
            GLES20.glUseProgram(pFx.id); GLES20.glUniformMatrix4fv(pFx.u("uVP"), 1, false, vp, 0); GLES20.glUniform1f(pFx.u("uTime"), time % 100f); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, fxVbo); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, MAXQ * 6 * FXV * 4, null, GLES20.GL_DYNAMIC_DRAW); GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, q * 6 * FXV * 4, buf)
            val a = pFx.a("aPos"); val b = pFx.a("aUv"); val c = pFx.a("aCol"); GLES20.glEnableVertexAttribArray(a); GLES20.glEnableVertexAttribArray(b); GLES20.glEnableVertexAttribArray(c); GLES20.glVertexAttribPointer(a, 3, GLES20.GL_FLOAT, false, FXV * 4, 0); GLES20.glVertexAttribPointer(b, 3, GLES20.GL_FLOAT, false, FXV * 4, 12); GLES20.glVertexAttribPointer(c, 4, GLES20.GL_FLOAT, false, FXV * 4, 24)
            GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL); GLES20.glPolygonOffset(-1f, -2f); GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, q * 6); GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL); GLES20.glDisableVertexAttribArray(a); GLES20.glDisableVertexAttribArray(b); GLES20.glDisableVertexAttribArray(c); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        }
    }
}
