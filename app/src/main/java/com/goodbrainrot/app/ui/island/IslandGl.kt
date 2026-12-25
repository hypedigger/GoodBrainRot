package com.goodbrainrot.app.ui.island

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.util.Log
import com.goodbrainrot.app.ui.fx.Look
import com.goodbrainrot.app.ui.fx.Feast
import com.goodbrainrot.app.ui.fx.Season
import com.goodbrainrot.app.ui.island.IslandWorld.GRASS
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// L'île aux jeux en 3D — rendu OpenGL ES 2.0.
// Une image : sol et objets (éclairage « pâte à modeler » : lumière chaude,
// ciel/sol, ombres et occlusion cuites, grain de surface, reflet doux, liseré,
// ombres de nuages), puis la mer et le lagon (couleur selon la profondeur,
// caustiques, écume du rivage, ronds autour du bateau, reflets du soleil), les
// ombres douces des objets mobiles, les bulles irisées, les lueurs et
// étincelles. Antialiasing multi-échantillons si possible, définition plafonnée.
// Aucune allocation par image. Si un shader est refusé, [failed] passe à vrai
// et l'écran revient à l'illustration 2D.
// ===========================================================================

internal class IslandGlView(ctx: Context, val renderer: IslandRenderer) : com.goodbrainrot.app.ui.PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(MsaaChooser())
        setPreserveEGLContextOnPause(true)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        // définition plafonnée : l'antialiasing garde des bords nets, le processeur graphique respire
        val px = w.toFloat() * h
        val s = if (px > MAX_PX) sqrt(MAX_PX / px) else 1f
        holder.setFixedSize(max(1, (w * s).toInt()), max(1, (h * s).toInt()))
    }

    companion object { const val MAX_PX = 1_750_000f }
}

/** Configuration avec multi-échantillonnage 4× si l'appareil le permet, sinon la plus proche (profondeur 24 puis 16). */
private class MsaaChooser : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val es2 = 4
        val tries = arrayOf(
            intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 24, EGL10.EGL_RENDERABLE_TYPE, es2, EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, 4, EGL10.EGL_NONE),
            intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_RENDERABLE_TYPE, es2, EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, 4, EGL10.EGL_NONE),
            intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 24, EGL10.EGL_RENDERABLE_TYPE, es2, EGL10.EGL_NONE),
            intArrayOf(EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_RENDERABLE_TYPE, es2, EGL10.EGL_NONE)
        )
        val v = IntArray(1)
        for (attrs in tries) {
            val num = IntArray(1)
            if (!egl.eglChooseConfig(display, attrs, null, 0, num) || num[0] <= 0) continue
            val cfgs = arrayOfNulls<EGLConfig>(num[0])
            egl.eglChooseConfig(display, attrs, cfgs, num[0], num)
            // la première configuration 8-8-8 exacte (le tri d'EGL préfère parfois des formats plus profonds)
            for (c in cfgs) {
                if (c == null) continue
                fun get(a: Int): Int { egl.eglGetConfigAttrib(display, c, a, v); return v[0] }
                if (get(EGL10.EGL_RED_SIZE) == 8 && get(EGL10.EGL_GREEN_SIZE) == 8 && get(EGL10.EGL_BLUE_SIZE) == 8) {
                    Log.i(IslandModel.TAG, "EGL config: depth ${get(EGL10.EGL_DEPTH_SIZE)}, samples ${get(EGL10.EGL_SAMPLES)}")
                    return c
                }
            }
            cfgs.firstOrNull { it != null }?.let { return it }
        }
        throw IllegalArgumentException("no EGL config")
    }
}

/** Programme GLSL et ses emplacements d'uniformes (relevés une fois). */
internal class GProg(val id: Int) {
    private val loc = HashMap<String, Int>()
    init {
        val cnt = IntArray(1); GLES20.glGetProgramiv(id, GLES20.GL_ACTIVE_UNIFORMS, cnt, 0)
        val len = IntArray(1); val size = IntArray(1); val type = IntArray(1); val nameBuf = ByteArray(128)
        for (i in 0 until cnt[0]) {
            GLES20.glGetActiveUniform(id, i, nameBuf.size, len, 0, size, 0, type, 0, nameBuf, 0)
            val name = String(nameBuf, 0, len[0])
            loc[name] = GLES20.glGetUniformLocation(id, name)
        }
    }
    fun u(name: String): Int = loc[name] ?: -1
    fun use() = GLES20.glUseProgram(id)
}

/** Lot de lutins (quads) recalculé à chaque image, dessiné en un appel ; couleurs pré-multipliées. */
private class SpriteBatch(private val maxQuads: Int) {
    private val stride = 9
    private val f = FloatArray(maxQuads * 4 * stride)
    private val fb: FloatBuffer = ByteBuffer.allocateDirect(f.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var n = 0
    private var vbo = 0; private var ibo = 0; private var gen = -1

    private fun put(o: Int, x: Float, y: Float, z: Float, u: Float, v: Float, r: Float, g: Float, b: Float, a: Float) {
        f[o] = x; f[o + 1] = y; f[o + 2] = z; f[o + 3] = u; f[o + 4] = v; f[o + 5] = r; f[o + 6] = g; f[o + 7] = b; f[o + 8] = a
    }
    /** Quad de centre c, demi-axes A (sens u) et B, case [cell] de l'atlas 2 × 2, couleur (r, g, b, a) pré-multipliée. */
    fun quad(cx: Float, cy: Float, cz: Float, ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, cell: Int, r: Float, g: Float, b: Float, a: Float) {
        if (n >= maxQuads) return
        val u0 = (cell % 2) * 0.5f + 0.004f; val v0 = (cell / 2) * 0.5f + 0.004f; val u1 = u0 + 0.492f; val v1 = v0 + 0.492f
        val o = n * 4 * stride
        put(o, cx - ax - bx, cy - ay - by, cz - az - bz, u0, v1, r, g, b, a)
        put(o + stride, cx + ax - bx, cy + ay - by, cz + az - bz, u1, v1, r, g, b, a)
        put(o + stride * 2, cx + ax + bx, cy + ay + by, cz + az + bz, u1, v0, r, g, b, a)
        put(o + stride * 3, cx - ax + bx, cy - ay + by, cz - az + bz, u0, v0, r, g, b, a)
        n++
    }
    fun flush(g: Int) {
        if (gen != g) {
            val ids = IntArray(2); GLES20.glGenBuffers(2, ids, 0); vbo = ids[0]; ibo = ids[1]; gen = g
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, f.size * 4, null, GLES20.GL_DYNAMIC_DRAW)
            val idx = ShortArray(maxQuads * 6)
            for (q in 0 until maxQuads) { val b = q * 4; val o = q * 6
                idx[o] = b.toShort(); idx[o + 1] = (b + 1).toShort(); idx[o + 2] = (b + 2).toShort()
                idx[o + 3] = b.toShort(); idx[o + 4] = (b + 2).toShort(); idx[o + 5] = (b + 3).toShort() }
            val sb = ByteBuffer.allocateDirect(idx.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); sb.put(idx).position(0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, idx.size * 2, sb, GLES20.GL_STATIC_DRAW)
        }
        if (n == 0) return
        val cnt = n * 4 * stride
        fb.position(0); fb.put(f, 0, cnt); fb.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, cnt * 4, fb)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, stride * 4, 0)
        GLES20.glVertexAttribPointer(1, 2, GLES20.GL_FLOAT, false, stride * 4, 12)
        GLES20.glVertexAttribPointer(2, 4, GLES20.GL_FLOAT, false, stride * 4, 20)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, n * 6, GLES20.GL_UNSIGNED_SHORT, 0)
        n = 0
    }
}

internal class IslandRenderer(private val sync: IslandSync) : GLSurfaceView.Renderer {
    @Volatile var failed = false
        private set
    @Volatile private var model: IslandModel? = null
    private var gen = 0
    private var lit: GProg? = null; private var water: GProg? = null; private var bub: GProg? = null; private var spr: GProg? = null
    private var texNoise = 0; private var texHeight = 0; private var texSprite = 0; private var texGen = -1
    private var w = 1; private var h = 1
    private val cam = IslandCam()
    private val region = FloatArray(4)
    private val sprites = SpriteBatch(640)
    private val day = sync.day

    // matrices de travail (aucune allocation par image)
    private val ident = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private val mPlace = Array(IslandWorld.FRAMED) { FloatArray(16) }
    private val m0 = FloatArray(16); private val m1 = FloatArray(16); private val m2 = FloatArray(16); private val m3 = FloatArray(16)
    private val tmp4 = FloatArray(4); private val p3 = FloatArray(3); private val q3 = FloatArray(3)

    // étincelles
    private val PN = 120
    private val px = FloatArray(PN); private val py = FloatArray(PN); private val pz = FloatArray(PN)
    private val pvx = FloatArray(PN); private val pvy = FloatArray(PN); private val pvz = FloatArray(PN)
    private val pLife = FloatArray(PN); private val pMax = FloatArray(PN); private val pSize = FloatArray(PN)
    private val pr = FloatArray(PN); private val pg = FloatArray(PN); private val pb = FloatArray(PN); private val pCell = IntArray(PN)
    private var pNext = 0
    /** L'île d'à côté (nulle tant qu'elle n'est pas prête, ou sans aucun jeu à y mettre). */
    private inner class Dock(val n: Int, val x: Float, val z: Float, val seam: Float, val done: (Int) -> IsleModel?, val make: (Int) -> IsleModel, val stage: (IsleModel) -> IsleScene) {
        var scene: IsleScene? = null
        @Volatile var model: IsleModel? = null
        @Volatile var wanted = 0
        var tex = 0; var texOf: IsleModel? = null; var texGen = -1
        var seen = false
    }
    private val docks = arrayOf(
        Dock(1, EastWorld.X, EastWorld.Z, EastWorld.SEAM, { EastModel.ready(it) }, { EastModel.obtain(it) }, { EastScene(it as EastModel, sync) }),
        Dock(2, WonderWorld.X, WonderWorld.Z, WonderWorld.SEAM, { WonderModel.ready(it) }, { WonderModel.obtain(it) }, { WonderScene(it as WonderModel, sync) }))
    /** La mer en bandes : jusqu'à la première couture, entre les deux, au-delà de la première, au-delà de la seconde. */
    private val seas = arrayOf(floatArrayOf(-70f, EastWorld.SEAM), floatArrayOf(EastWorld.SEAM, WonderWorld.SEAM), floatArrayOf(EastWorld.SEAM, 90f), floatArrayOf(WonderWorld.SEAM, 110f))
        .map { q -> IB().run { flatQuad((q[0] + q[1]) / 2f, 0f, 2f, (q[1] - q[0]) / 2f, 0f, 0f, 70f); build() } }
    private var mainSeen = true
    /** Île la plus proche : 0, 1 ou 2. */
    private fun isle() = (sync.trip + 0.5f).toInt().coerceIn(0, 2)
    private var seed = 1234567

    // bulles du lagon
    private val BN = 5
    private val bx = floatArrayOf(IslandWorld.wx(565f), IslandWorld.wx(510f), IslandWorld.wx(625f), IslandWorld.wx(685f), IslandWorld.wx(525f))
    private val bz = floatArrayOf(IslandWorld.wz(680f), IslandWorld.wz(775f), IslandWorld.wz(800f), IslandWorld.wz(725f), IslandWorld.wz(712f))
    private val br = floatArrayOf(0.37f, 0.45f, 0.4f, 0.29f, 0.13f)
    private val bPop = FloatArray(BN) { -99f }
    private val bOrder = IntArray(BN) { it }
    private val bDepth = FloatArray(BN)
    private var nextPop = 4f
    private var lastTap = 0L

    // mesure
    private var sceneFrames = 0
    private var statFrames = 0; private var statWork = 0L; private var statStart = 0L; private var lastFrame = 0L

    companion object {
        private var genCounter = 0
        val PAINT = arrayOf(floatArrayOf(0.18f, 0.42f, 0.86f), floatArrayOf(0.92f, 0.22f, 0.2f), floatArrayOf(0.97f, 0.78f, 0.1f), floatArrayOf(0.36f, 0.7f, 0.95f))
        val FLY = arrayOf(floatArrayOf(1f, 0.55f, 0.72f), floatArrayOf(1f, 0.83f, 0.3f))
    }

    init {
        Thread({
            try { model = IslandModel.obtain() } catch (t: Throwable) { Log.e(IslandModel.TAG, "scene failed", t); failed = true; sync.failed = true }
        }, "island-build").apply { isDaemon = true; start() }
    }

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        gen = ++genCounter
        lit = null; water = null; bub = null; spr = null
        try {
            lit = link(LIT_VS, PREC + LIT_FS); water = link(WATER_VS, PREC + WATER_FS); bub = link(LIT_VS, PREC + BUB_FS); spr = link(SPR_VS, PREC + SPR_FS)
        } catch (t: Throwable) { Log.e(IslandModel.TAG, "shaders", t) }
        if (lit == null || water == null || bub == null || spr == null) { failed = true; sync.failed = true }
        texGen = -1
    }

    override fun onSurfaceChanged(unused: GL10?, width: Int, height: Int) {
        w = max(1, width); h = max(1, height)
        GLES20.glViewport(0, 0, w, h)
    }

    private fun tex(data: ByteBuffer, n: Int, repeat: Boolean, mip: Boolean): Int {
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        data.position(0)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, n, n, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, data)
        if (mip) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, if (mip) GLES20.GL_LINEAR_MIPMAP_LINEAR else GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        val wr = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wr)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wr)
        return ids[0]
    }

    internal fun rnd(): Float { seed = seed * 1103515245 + 12345; return ((seed ushr 8) and 0xFFFF) / 65535f }

    internal fun emit(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, size: Float, r: Float, g: Float, b: Float, cell: Int) {
        val i = pNext; pNext = (pNext + 1) % PN
        px[i] = x; py[i] = y; pz[i] = z; pvx[i] = vx; pvy[i] = vy; pvz[i] = vz; pLife[i] = life; pMax[i] = life; pSize[i] = size
        pr[i] = r; pg[i] = g; pb[i] = b; pCell[i] = cell
    }

    internal fun burst(x: Float, y: Float, z: Float, count: Int, speed: Float, r: Float, g: Float, b: Float, size: Float) {
        repeat(count) {
            val a = rnd() * 6.2832f; val e = rnd() * 1.2f + 0.2f; val s = speed * (0.5f + rnd())
            emit(x, y, z, cos(a) * cos(e) * s, sin(e) * s + 0.4f, sin(a) * cos(e) * s, 0.45f + rnd() * 0.35f, size * (0.6f + rnd() * 0.6f), r, g, b, 1)
        }
    }

    // ------------------------------------------------------------------ image
    override fun onDrawFrame(unused: GL10?) {
        val t0 = System.nanoTime()
        val now = SystemClock.uptimeMillis()
        val m = model
        // (d'abord l'île où l'on est, puis l'autre : une seule se construit à la fois)
        val dk = if (isle() == 2) docks[1] else docks[0]; val dl = if (dk === docks[0]) docks[1] else docks[0]
        ready(dk, m != null); ready(dl, m != null && (sync.mask(dk.n) == 0 || dk.scene != null))
        val pl = lit; val pw = water; val pbb = bub; val ps = spr
        if (m == null || (isle() > 0 && sync.mask(dk.n) != 0 && dk.scene == null) || failed || pl == null || pw == null || pbb == null || ps == null) {
            GLES20.glClearColor(day[IslandDay.SEA], day[IslandDay.SEA + 1], day[IslandDay.SEA + 2], 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            return
        }
        if (texGen != gen) {
            texNoise = tex(m.noise, IslandModel.NOISE_N, true, true)
            texHeight = tex(m.heights, IslandModel.HMAP_N, false, false)
            texSprite = tex(m.sprites, IslandModel.SPRITE_N, false, true)
            texGen = gen
        }
        // l'entrée démarre quand une image de l'île est réellement à l'écran (la toute première, qui envoie
        // maillages et textures et compile les shaders chez le pilote, peut être longue)
        if (sync.readyAt == 0L && sceneFrames >= 2) sync.readyAt = now
        sceneFrames++
        look = com.goodbrainrot.app.ui.fx.Seasons.look.value
        val t = (now - sync.t0) / 1000f
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1000f).coerceIn(0f, 0.1f)
        lastFrame = now; frameDt = dt
        val intro = sync.intro(now)

        // caméra (même calcul que l'interface)
        val rg = sync.region
        region[0] = rg[0] * w; region[1] = rg[1] * h; region[2] = rg[2] * w; region[3] = rg[3] * h
        cam.update(w.toFloat(), h.toFloat(), region, sync.landscape, t, intro, sync.yaw, sync.pitch, sync.labelPad, sync.reserve, sync.tiltX, sync.tiltY, if (sync.eastMask or sync.wonderMask != 0) sync.trip else 0f)
        mainSeen = cam.sees(0f, 1f, 9.5f); for (d in docks) d.seen = d.scene != null && (cam.sees(d.x, d.z, 7.5f) || cam.sees(d.seam, 0f, 5.5f))

        // lieux : rebond du lieu touché, étincelles au premier passage
        val tapAt = sync.tapAt; val tapIdx = sync.tapPlace
        if (tapAt != lastTap && tapIdx in IslandWorld.PLACES.indices) {
            lastTap = tapAt
            val tp = IslandWorld.PLACES[tapIdx].tip
            burst(tp[0], tp[1] - 0.25f, tp[2], 18, 1.6f, 1f, 0.92f, 0.55f, 0.16f)
            burst(tp[0], tp[1] - 0.25f, tp[2], 8, 1.1f, 1f, 1f, 1f, 0.12f)
        }
        for (i in mPlace.indices) placeMatrix(i, now, mPlace[i])
        for (d in docks) d.scene?.step(this, t, dt, now)
        nightLights(t)

        GLES20.glClearColor(day[IslandDay.SEA], day[IslandDay.SEA + 1], day[IslandDay.SEA + 2], 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthFunc(GLES20.GL_LEQUAL); GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_CULL_FACE); GLES20.glDisable(GLES20.GL_BLEND)
        for (i in 0..7) GLES20.glDisableVertexAttribArray(i)
        for (i in 0..3) GLES20.glEnableVertexAttribArray(i)

        // ---- opaques ----
        pl.use()
        commonLit(pl, t)
        GLES20.glUniform4f(pl.u("uGarden"), 0f, 0f, 0f, 0f)
        if (mainSeen) {
        seasoned(pl, true)
        drawLit(pl, m.ground, ident, 0f, t)
        drawLit(pl, m.lagoonGround, ident, 0f, t)
        drawLit(pl, m.islets, ident, 0f, t)
        drawLit(pl, m.decor, ident, 1f, t)
        seasoned(pl, false)
        GLES20.glUniform4f(pl.u("uGarden"), IslandWorld.ZEN_X, IslandWorld.ZEN_Z, IslandWorld.ZEN_R - 0.03f, 1f)
        drawLit(pl, m.zen, mPlace[3], 0f, t)
        GLES20.glUniform4f(pl.u("uGarden"), 0f, 0f, 0f, 0f)
        seasoned(pl, true)
        for (i in mPlace.indices) m.places[i]?.let { drawLit(pl, it, mPlace[i], if (i == 3 || i == 6) 1f else 0f, t) }
        seasoned(pl, false)
        drawMovers(pl, m, t, now)
        drawFun(pl, m, t, now, dt)
        }
        for (d in docks) if (d.seen) d.scene?.draw(this, pl, t, now)
        seasonThings(pl, m, t)
        drawDolphin(pl, m, t, now)

        // ---- eau ----
        pw.use()
        GLES20.glDisableVertexAttribArray(1); GLES20.glDisableVertexAttribArray(2); GLES20.glDisableVertexAttribArray(3)
        GLES20.glUniformMatrix4fv(pw.u("uVP"), 1, false, cam.vp, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texNoise); GLES20.glUniform1i(pw.u("uNoise"), 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texHeight); GLES20.glUniform1i(pw.u("uHeight"), 1)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform4f(pw.u("uHMap"), IslandModel.HMAP_X0, IslandModel.HMAP_Z0, 1f / IslandModel.HMAP_SX, 1f / IslandModel.HMAP_SZ)
        GLES20.glUniform1f(pw.u("uTime"), t)
        GLES20.glUniform3f(pw.u("uEye"), cam.ex, cam.ey, cam.ez)
        GLES20.glUniform3f(pw.u("uKey"), day.lx, day.ly, day.lz)
        day3(pw, "uSky", IslandDay.WSKY); day3(pw, "uTint", IslandDay.TINT); day3(pw, "uGlint", IslandDay.GLINT)
        GLES20.glUniform3f(pw.u("uFoam"), min(1f, day[0] * 0.6f + day[3]), min(1f, day[1] * 0.6f + day[4]), min(1f, day[2] * 0.6f + day[5]))
        GLES20.glUniform3f(pw.u("uCloud"), t * 0.0055f, t * 0.0028f, day.cloud)
        GLES20.glUniform1f(pw.u("uExpo"), day.expo)
        GLES20.glUniform3f(pw.u("uMist"), t * 0.006f, t * -0.0035f, day.mist)
        nightWater(pw)
        GLES20.glUniform4f(pw.u("uBoat"), boatX, boatZ, 1f, 0f)
        GLES20.glUniform1f(pw.u("uLevel"), 0f); GLES20.glUniform1f(pw.u("uLagoon"), 0f)
        GLES20.glUniformMatrix4fv(pw.u("uModel"), 1, false, ident, 0)
        val e1 = docks[0].scene != null; val e2 = docks[1].scene != null
        GLES20.glUniform1f(pw.u("uWonder"), if (e2) WonderWorld.SEAM else 999f)
        if (!e1 && !e2) { m.sea.bind(gen); m.sea.draw() }
        else {
            // la mer en bandes : chacune connaît le relief de son île
            seas[0].bind(gen); seas[0].draw()
            if (e1) seaOf(pw, docks[0], if (e2) seas[1] else seas[2])
            if (e2) seaOf(pw, docks[1], if (e1) seas[3] else seas[2])
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texHeight); GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glUniform4f(pw.u("uHMap"), IslandModel.HMAP_X0, IslandModel.HMAP_Z0, 1f / IslandModel.HMAP_SX, 1f / IslandModel.HMAP_SZ)
        }
        GLES20.glUniform1f(pw.u("uLevel"), IslandWorld.LAGOON_Y); GLES20.glUniform1f(pw.u("uLagoon"), 1f)
        GLES20.glUniformMatrix4fv(pw.u("uModel"), 1, false, mPlace[4], 0)
        m.lagoonWater.bind(gen); m.lagoonWater.draw()
        GLES20.glEnableVertexAttribArray(1); GLES20.glEnableVertexAttribArray(2); GLES20.glEnableVertexAttribArray(3)

        // ---- transparents ----
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        ps.use()
        GLES20.glUniformMatrix4fv(ps.u("uVP"), 1, false, cam.vp, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texSprite); GLES20.glUniform1i(ps.u("uTex"), 0)
        GLES20.glDisableVertexAttribArray(3)
        if (mainSeen) shadowsAndGlows(t)
        rings(t)
        for (d in docks) if (d.seen) d.scene?.lights(this, t)
        sprites.flush(gen)
        GLES20.glEnableVertexAttribArray(3)
        if (mainSeen) drawBubbles(pbb, m, t)
        // étincelles par-dessus tout
        ps.use()
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texSprite)
        GLES20.glDisableVertexAttribArray(3)
        sparks(dt)
        seasonLights(t)
        if (sync.trip == 0f || (sync.trip == 2f && docks[1].seen)) twinkle(t, now, intro)
        sprites.flush(gen)
        GLES20.glEnableVertexAttribArray(3)
        // montgolfière posée à l'écran, par-dessus la scène
        drawBalloon(pl, ps, m, t, now, intro)
        GLES20.glDepthMask(true); GLES20.glDisable(GLES20.GL_BLEND)
        for (i in 0..3) GLES20.glDisableVertexAttribArray(i)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)

        // mesure : temps de calcul de l'image et intervalle entre images
        val work = System.nanoTime() - t0
        if (statStart == 0L) statStart = now
        statFrames++; statWork += work
        if (now - statStart >= 5000L) {
            Log.i(IslandModel.TAG, "frames %.1f fps, cpu %.2f ms/frame, %dx%d, %d tris".format(statFrames * 1000f / (now - statStart), statWork / 1e6f / statFrames, w, h, m.triangles))
            statFrames = 0; statWork = 0L; statStart = now
        }
    }

    private fun seaOf(pw: GProg, d: Dock, sea: IMesh) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, d.tex); GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform4f(pw.u("uHMap"), d.seam, IslandModel.HMAP_Z0, 1f / IslandModel.HMAP_SX, 1f / IslandModel.HMAP_SZ)
        sea.bind(gen); sea.draw()
    }

    /** Prépare l'île [d] en arrière-plan (après l'île principale), ou la remplace si les jeux présents ont changé. */
    private fun ready(d: Dock, go: Boolean) {
        val mask = sync.mask(d.n)
        fun say(on: Boolean) { if (d.n == 1) sync.eastReady = on else sync.wonderReady = on }
        if (!go || mask == 0) { if (mask == 0 && d.scene != null) { d.scene = null; say(false) }; return }
        var em = d.model
        if (em == null || em.mask != mask) {
            em = d.done(mask); d.model = em
            if (em == null) {
                if (d.wanted != mask) {
                    d.wanted = mask
                    Thread({ try { d.model = d.make(mask) } catch (t: Throwable) { Log.e(IslandModel.TAG, "island ${d.n} failed", t); if (d.n == 1) sync.eastMask = 0 else sync.wonderMask = 0 } }, "island-${d.n}").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1; start() }
                }
                return
            }
        }
        if (d.scene?.model !== em) d.scene = d.stage(em)
        if (d.texOf !== em || d.texGen != gen) { d.tex = tex(em.heights, IslandModel.HMAP_N, false, false); d.texOf = em; d.texGen = gen }
        say(true)
    }

    private fun placeMatrix(i: Int, now: Long, out: FloatArray) {
        Matrix.setIdentityM(out, 0)
        if (sync.tapPlace != i) return
        val d = (now - sync.tapAt) / 1000f
        if (d < 0f || d > 1.2f) return
        val sy = 1f - 0.17f * sin(d * 22f) * exp(-d * 5f)
        val sxz = 1f / sqrt(sy)
        val c = IslandWorld.PLACES[i].bounce
        Matrix.translateM(out, 0, c[0], c[1], c[2])
        Matrix.scaleM(out, 0, sxz, sy, sxz)
        Matrix.translateM(out, 0, -c[0], -c[1], -c[2])
    }

    private fun commonLit(p: GProg, t: Float) {
        GLES20.glUniformMatrix4fv(p.u("uVP"), 1, false, cam.vp, 0)
        GLES20.glUniform3f(p.u("uKey"), day.lx, day.ly, day.lz)
        day3(p, "uKeyCol", IslandDay.KEY); day3(p, "uSky", IslandDay.SKY); day3(p, "uGnd", IslandDay.GND)
        GLES20.glUniform3f(p.u("uEye"), cam.ex, cam.ey, cam.ez)
        GLES20.glUniform3f(p.u("uCloud"), t * 0.0055f, t * 0.0028f, day.cloud)
        GLES20.glUniform1f(p.u("uExpo"), day.expo)
        GLES20.glUniform3f(p.u("uMist"), t * 0.006f, t * -0.0035f, day.mist)
        // lampes, faisceau du phare et vitres éclairées
        GLES20.glUniform1f(p.u("uLampK"), day.lamp * lampFade())
        GLES20.glUniform4fv(p.u("uLamp[0]"), LAMPS, lampP, 0); GLES20.glUniform3fv(p.u("uLampC[0]"), LAMPS, lampC, 0)
        GLES20.glUniform4f(p.u("uBeam"), IslandWorld.LH_X, IslandWorld.LH_Z, cos(beamA), sin(beamA))
        GLES20.glUniform4f(p.u("uWin"), 1.5f, 0.92f, 0.38f, day.lamp)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texNoise); GLES20.glUniform1i(p.u("uNoise"), 0)
        GLES20.glUniform3f(p.u("uPaint"), 1f, 1f, 1f)
        GLES20.glUniform4f(p.u("uMat"), 36f, 0.32f, 0.3f, 0f)
    }

    internal fun drawLit(p: GProg, mesh: IMesh, model: FloatArray, wind: Float, t: Float, emis: Float = 0f) {
        GLES20.glUniformMatrix4fv(p.u("uModel"), 1, false, model, 0)
        GLES20.glUniform3f(p.u("uWind"), t, wind, 0f)
        if (emis != 0f) GLES20.glUniform4f(p.u("uMat"), 36f, 0.32f, 0.3f, emis)
        mesh.bind(gen); mesh.draw()
        if (emis != 0f) GLES20.glUniform4f(p.u("uMat"), 36f, 0.32f, 0.3f, 0f)
    }

    internal fun paint(p: GProg, c: FloatArray) = GLES20.glUniform3f(p.u("uPaint"), c[0], c[1], c[2])

    // ------------------------------------------------------------------ pièces animées
    private val car4 = FloatArray(4); private val car4b = FloatArray(4)
    private val carX = FloatArray(4); private val carZ = FloatArray(4); private val carTx = FloatArray(4); private val carTz = FloatArray(4)
    private var planeX = 0f; private var planeY = 0f; private var planeZ = 0f; private var planeTx = 1f; private var planeTz = 0f
    private var boatX = IslandModel.BOAT_X; private var boatZ = IslandModel.BOAT_Z
    private val gullX = FloatArray(2); private val gullY = FloatArray(2); private val gullZ = FloatArray(2)
    private var beamA = 0f
    private var towerOn = false

    private fun drawMovers(p: GProg, m: IslandModel, t: Float, now: Long) {
        // voitures sur le circuit
        val len = IslandWorld.circuitLen
        val speed = len / 9.5f
        for (k in 0 until 4) {
            val s = t * speed + k * len / 4f + 0.18f * sin(t * 0.7f + k * 1.7f)
            IslandWorld.circuitAt(s, car4); IslandWorld.circuitAt(s + 0.35f, car4b)
            val turn = car4[2] * car4b[3] - car4[3] * car4b[2]   // > 0 : virage d'un côté
            val bob = 0.006f * sin(t * 17f + k * 2f)
            carX[k] = car4[0]; carZ[k] = car4[1]; carTx[k] = car4[2]; carTz[k] = car4[3]
            Matrix.translateM(m0, 0, mPlace[1], 0, car4[0], IslandWorld.ROAD_Y + bob, car4[1])
            Matrix.rotateM(m0, 0, alignDeg(car4[2], car4[3]), 0f, 1f, 0f)
            Matrix.rotateM(m0, 0, (turn * 60f).coerceIn(-7f, 7f), 1f, 0f, 0f)
            Matrix.rotateM(m0, 0, 1.2f * sin(t * 13f + k), 0f, 0f, 1f)
            Matrix.scaleM(m0, 0, IslandModel.CAR_S, IslandModel.CAR_S, IslandModel.CAR_S)
            paint(p, PAINT[k])
            drawLit(p, m.car, m0, 0f, t)
        }
        GLES20.glUniform3f(p.u("uPaint"), 1f, 1f, 1f)

        // avion : au repos, puis décollage, tour de l'île, atterrissage
        val cyc = 17f
        val ct = t % cyc
        val fStart = 6f; val fDur = 10.2f
        val tau = ((ct - fStart) / fDur).coerceIn(0f, 1f)
        val u = tau * tau * (3f - 2f * tau)
        IslandWorld.flightAt(u, p3); IslandWorld.flightAt(min(1f, u + 0.004f), q3)
        var tx = q3[0] - p3[0]; var ty = q3[1] - p3[1]; var tz = q3[2] - p3[2]
        if (u >= 0.996f) { IslandWorld.flightAt(0.99f, q3); tx = p3[0] - q3[0]; ty = p3[1] - q3[1]; tz = p3[2] - q3[2] }
        val hl = sqrt(tx * tx + tz * tz).coerceAtLeast(1e-5f)
        val yaw = alignDeg(tx / hl, tz / hl)
        val pitch = Math.toDegrees(atan2(ty.toDouble(), hl.toDouble())).toFloat()
        // inclinaison dans les virages : variation du cap un peu plus loin
        IslandWorld.flightAt(min(1f, u + 0.02f), m3)
        IslandWorld.flightAt(min(1f, u + 0.026f), tmp4)
        val tx2 = tmp4[0] - m3[0]; val tz2 = tmp4[2] - m3[2]
        val cross = (tx / hl) * tz2 - (tz / hl) * tx2
        val air = ((p3[1] - (GRASS + 0.07f)) / 0.5f).coerceIn(0f, 1f)
        val bank = (cross / max(1e-4f, sqrt(tx2 * tx2 + tz2 * tz2)) * 160f).coerceIn(-38f, 38f) * air
        planeX = p3[0]; planeY = p3[1]; planeZ = p3[2]; planeTx = tx / hl; planeTz = tz / hl
        val hop = if (tau <= 0f || tau >= 1f) 0.004f * sin(t * 9f) else 0f
        Matrix.translateM(m0, 0, mPlace[0], 0, p3[0], p3[1] + 0.205f * IslandModel.PLANE_S + hop, p3[2])
        Matrix.rotateM(m0, 0, yaw, 0f, 1f, 0f)
        Matrix.rotateM(m0, 0, pitch, 0f, 0f, 1f)
        Matrix.rotateM(m0, 0, -bank, 1f, 0f, 0f)
        Matrix.scaleM(m0, 0, IslandModel.PLANE_S, IslandModel.PLANE_S, IslandModel.PLANE_S)
        drawLit(p, m.plane, m0, 0f, t)
        val spin = if (tau > 0f && tau < 1f) 40f else if (ct > fStart - 1.2f && ct < fStart) 22f else 9f
        propAngle += spin * frameDt * 57.3f
        Matrix.translateM(m1, 0, m0, 0, 0.46f, 0f, 0f)
        Matrix.rotateM(m1, 0, propAngle % 360f, 1f, 0f, 0f)
        drawLit(p, m.prop, m1, 0f, t)

        // manche à air : suit le vent, battue par les rafales (balancement du shader)
        val sy0 = IslandWorld.height(IslandModel.SOCK_X, IslandModel.SOCK_Z)
        Matrix.translateM(m0, 0, mPlace[0], 0, IslandModel.SOCK_X, sy0 + IslandModel.SOCK_H - 0.05f, IslandModel.SOCK_Z)
        // (rafale au toucher : la manche se dresse, fait un tour complet et claque au vent)
        val gd = age(IslandFun.I_SOCK, now)
        val gust = if (gd < 2.5f) sin(Math.PI.toFloat() * gd / 2.5f).coerceAtLeast(0f).pow(0.5f) else 0f
        val turn = if (gd < 2.5f) 360f * sstepF(0f, 1.9f, gd) else 0f
        Matrix.rotateM(m0, 0, -25f + 14f * sin(t * 0.43f) + 5f * sin(t * 2.3f) + turn, 0f, 1f, 0f)
        Matrix.rotateM(m0, 0, (-12f + 8f * sin(t * 1.7f)) * (1f - gust) + 4f * gust * sin(t * 11f), 0f, 0f, 1f)
        drawLit(p, m.sock, m0, 3.2f + 7f * gust, t)

        // voyant de la tour (clignote)
        towerOn = (t % 1.3f) < 0.32f
        val ty0 = IslandWorld.height(IslandModel.TOWER_X, IslandModel.TOWER_Z) - 0.02f
        Matrix.translateM(m0, 0, mPlace[0], 0, IslandModel.TOWER_X, ty0 + IslandModel.TOWER_TOP + 0.02f, IslandModel.TOWER_Z)
        Matrix.scaleM(m0, 0, 0.05f, 0.05f, 0.05f)
        GLES20.glUniform3f(p.u("uPaint"), 1f, 0.3f, 0.25f)
        drawLit(p, m.lamp, m0, 0f, t, if (towerOn) 2.2f else 0.15f)
        GLES20.glUniform3f(p.u("uPaint"), 1f, 1f, 1f)

        // coupole qui tourne, lunette qui balaie le ciel
        val domeRot = t * 14f
        Matrix.translateM(m0, 0, mPlace[2], 0, IslandWorld.HILL_X, IslandModel.DOME_Y + IslandModel.DOME_BASE_H * IslandModel.OBS_S, IslandWorld.HILL_Z)
        Matrix.scaleM(m0, 0, IslandModel.OBS_S, IslandModel.OBS_S, IslandModel.OBS_S)
        Matrix.rotateM(m0, 0, domeRot, 0f, 1f, 0f)
        drawLit(p, m.dome, m0, 0f, t)
        Matrix.translateM(m1, 0, m0, 0, 0f, 0.2f, 0f)
        Matrix.rotateM(m1, 0, 38f + 14f * sin(t * 0.55f), 0f, 0f, 1f)
        Matrix.scaleM(m1, 0, 1.15f, 1f, 1f)
        drawLit(p, m.scope, m1, 0f, t)

        // bateau amarré : tangage, roulis, petite dérive
        boatX = IslandModel.BOAT_X + 0.05f * sin(t * 0.31f); boatZ = IslandModel.BOAT_Z + 0.04f * sin(t * 0.23f + 1f)
        Matrix.translateM(m0, 0, mPlace[5], 0, boatX, 0.075f + 0.022f * sin(t * 1.25f), boatZ)
        Matrix.rotateM(m0, 0, alignDeg(1f, 0.14f) + 4f * sin(t * 0.37f), 0f, 1f, 0f)
        Matrix.rotateM(m0, 0, 3.2f * sin(t * 1.05f), 1f, 0f, 0f)
        Matrix.rotateM(m0, 0, 2.2f * sin(t * 1.25f + 0.9f), 0f, 0f, 1f)
        Matrix.scaleM(m0, 0, 1.35f, 1.35f, 1.35f)
        drawLit(p, m.boat, m0, 0f, t)

        // lanterne du phare
        val lgy = IslandWorld.ISLETS[0].h - 0.02f + 2.15f + 0.22f
        Matrix.translateM(m0, 0, mPlace[6], 0, IslandWorld.LH_X, lgy, IslandWorld.LH_Z)
        Matrix.scaleM(m0, 0, 0.13f, 0.12f, 0.13f)
        drawLit(p, m.lamp, m0, 0f, t, 1.4f)

        // goélands (la nuit, ils dorment)
        if (day.mist > 0.03f) morningBirds(p, m, t)
        for (k in 0..1) {
            if (day.birds < 0.03f) break
            val r = if (k == 0) 4.4f else 3.5f
            val wsp = if (k == 0) 0.2f else -0.26f
            val a = t * wsp + k * 2.4f
            val cx = 0.2f; val cz = 1.0f
            val x = cx + cos(a) * r; val z = cz + sin(a) * r * 0.85f; val y = (if (k == 0) 4.3f else 3.7f) + 0.15f * sin(t * 0.8f + k)
            gullX[k] = x; gullY[k] = y; gullZ[k] = z
            val hx = -sin(a) * wsp; val hz = cos(a) * 0.85f * wsp
            val flapOn = sin(t * 0.55f + k * 2f) > 0.1f
            val flap = if (flapOn) 28f * sin(t * 9f + k) else 6f + 2f * sin(t * 2f)
            Matrix.setIdentityM(m0, 0)
            Matrix.translateM(m0, 0, x, y, z)
            Matrix.rotateM(m0, 0, alignDeg(hx, hz), 0f, 1f, 0f)
            Matrix.rotateM(m0, 0, if (wsp > 0f) -16f else 16f, 1f, 0f, 0f)
            val gs = 1.35f * day.birds
            Matrix.scaleM(m0, 0, gs, gs, gs)
            drawLit(p, m.gullBody, m0, 0f, t)
            Matrix.rotateM(m1, 0, m0, 0, -flap, 1f, 0f, 0f)
            drawLit(p, m.gullWing, m1, 0f, t)
            Matrix.scaleM(m2, 0, m0, 0, 1f, 1f, -1f)
            Matrix.rotateM(m2, 0, -flap, 1f, 0f, 0f)
            drawLit(p, m.gullWing, m2, 0f, t)
        }
        // papillons
        for (k in 0..1) {
            if (day.birds < 0.03f) break
            val cx = if (k == 0) -1.05f else 0.9f; val cz = if (k == 0) 0.9f else 4.4f
            val x = cx + 0.9f * sin(t * 0.31f + k * 3f) + 0.25f * sin(t * 1.3f + k)
            val z = cz + 0.6f * sin(t * 0.23f + k * 1.3f + 1f)
            val y = GRASS + 0.55f + 0.18f * sin(t * 1.7f + k) + 0.08f * sin(t * 4.3f)
            val hx = 0.9f * 0.31f * cos(t * 0.31f + k * 3f) + 0.25f * 1.3f * cos(t * 1.3f + k)
            val hz = 0.6f * 0.23f * cos(t * 0.23f + k * 1.3f + 1f)
            val flap = 15f + 55f * abs(sin(t * 13f + k))
            Matrix.setIdentityM(m0, 0); Matrix.translateM(m0, 0, x, y, z)
            Matrix.rotateM(m0, 0, alignDeg(hx, hz), 0f, 1f, 0f)
            Matrix.scaleM(m0, 0, 1.5f * day.birds, 1.5f * day.birds, 1.5f * day.birds)
            paint(p, FLY[k])
            Matrix.rotateM(m1, 0, m0, 0, -flap, 1f, 0f, 0f)
            drawLit(p, m.flyWing, m1, 0f, t)
            Matrix.scaleM(m2, 0, m0, 0, 1f, 1f, -1f)
            Matrix.rotateM(m2, 0, -flap, 1f, 0f, 0f)
            drawLit(p, m.flyWing, m2, 0f, t)
        }
        GLES20.glUniform3f(p.u("uPaint"), 1f, 1f, 1f)
    }
    private var propAngle = 0f; private var frameDt = 0.016f

    internal fun alignDeg(dx: Float, dz: Float) = Math.toDegrees(atan2(-dz.toDouble(), dx.toDouble())).toFloat()

    /** Hauteur où poser une ombre (dessus de la piste, eau du lagon, mer). */
    private fun shadowY(x: Float, z: Float): Float {
        var gy = IslandWorld.height(x, z)
        if (IslandWorld.lagoonE(x, z) < 0f) gy = IslandWorld.LAGOON_Y
        if (gy < 0f) gy = 0f
        // sur la piste ?
        val rx = x - IslandWorld.RW_AX; val rz = z - IslandWorld.RW_AZ
        val along = rx * IslandWorld.RW_DX + rz * IslandWorld.RW_DZ
        val side = rx * IslandWorld.RW_DZ - rz * IslandWorld.RW_DX
        if (along in 0f..IslandWorld.RW_LEN && abs(side) < IslandWorld.RW_HW) gy = GRASS + 0.062f
        return gy + 0.006f
    }

    /** Ombre douce elliptique au sol, projetée selon la lumière depuis un objet à la hauteur [y]. */
    private fun blob(x: Float, y: Float, z: Float, dx: Float, dz: Float, len: Float, wid: Float, alpha: Float) {
        val gy0 = shadowY(x, z)
        val k = ((y - gy0) / IslandModel.LY).coerceAtLeast(0f)
        val sx = x - IslandModel.LX * k; val sz = z - IslandModel.LZ * k
        val gy = shadowY(sx, sz)
        val hgt = (y - gy).coerceAtLeast(0f)
        val spread = 1f + hgt * 0.35f
        val a = alpha / (spread * spread) * (1f - 0.45f * day.lamp)
        sprites.quad(sx, gy, sz, dx * len * spread, 0f, dz * len * spread, -dz * wid * spread, 0f, dx * wid * spread, 0, 0.03f * a, 0.09f * a, 0.16f * a, a)
    }

    /** Ombre ronde et douce posée au sol. */
    internal fun shadowQuad(x: Float, y: Float, z: Float, r: Float, a: Float) = sprites.quad(x, y, z, r, 0f, 0f, 0f, 0f, r, 0, 0.03f * a, 0.09f * a, 0.16f * a, a)

    private fun shadowsAndGlows(t: Float) {
        for (k in 0 until 4) blob(carX[k], IslandWorld.ROAD_Y + 0.1f, carZ[k], carTx[k], carTz[k], 0.3f * IslandModel.CAR_S, 0.19f * IslandModel.CAR_S, 0.42f)
        blob(planeX, planeY + 0.1f, planeZ, planeTx, planeTz, 0.58f * IslandModel.PLANE_S, 0.5f * IslandModel.PLANE_S, 0.32f)
        blob(boatX, 0.1f, boatZ, 1f, 0.14f, 0.67f, 0.33f, 0.22f)
        if (day.birds >= 0.03f) for (k in 0..1) blob(gullX[k], gullY[k], gullZ[k], 1f, 0f, 0.3f, 0.3f, 0.1f * day.birds)
        funShadows(t)
        // bulles : ombre légère sur l'eau du lagon
        for (i in 0 until BN) { val s = bubbleScale(i, t); if (s > 0.05f) blob(bubX(i, t), IslandWorld.LAGOON_Y + 0.05f, bubZ(i, t), 1f, 0f, br[i] * s * 0.9f, br[i] * s * 0.9f, 0.12f) }
        // faisceau du phare et halo de la lanterne
        val lgy = IslandWorld.ISLETS[0].h - 0.02f + 2.15f + 0.22f
        val ca = cos(beamA); val sa = sin(beamA)
        val lx = IslandWorld.LH_X; val lz = IslandWorld.LH_Z
        val face = max(0f, sa).pow(3f)
        for (side in 0..1) {
            val dx = if (side == 0) ca else -ca; val dz = if (side == 0) sa else -sa
            // (en plein jour un petit faisceau ; la nuit il balaie toute la mer)
            val L = 2.6f + 7.4f * day.lamp
            val wd = 0.32f + 0.78f * day.lamp
            val k = (0.32f + 0.2f * day.lamp) * (if (side == 0) 1f else 0.55f)
            sprites.quad(lx + dx * L * 0.5f, lgy, lz + dz * L * 0.5f, dx * L * 0.5f, 0f, dz * L * 0.5f, -dz * wd, 0.05f, dx * wd, 3, 1f * k, 0.93f * k, 0.66f * k, 0f)
        }
        val gl = 0.45f + 0.55f * face
        val r = cam.right; val u = cam.up
        val s = (0.55f + 0.35f * face) * (1f + 0.7f * day.lamp)
        sprites.quad(lx, lgy, lz, r[0] * s, r[1] * s, r[2] * s, u[0] * s, u[1] * s, u[2] * s, 0, 1f * gl * 0.6f, 0.9f * gl * 0.6f, 0.55f * gl * 0.6f, 0f)
        if (towerOn) {
            val ty0 = IslandWorld.height(IslandModel.TOWER_X, IslandModel.TOWER_Z) - 0.02f + IslandModel.TOWER_TOP + 0.02f
            val s2 = 0.22f
            sprites.quad(IslandModel.TOWER_X, ty0, IslandModel.TOWER_Z, r[0] * s2, r[1] * s2, r[2] * s2, u[0] * s2, u[1] * s2, u[2] * s2, 0, 0.9f, 0.25f, 0.18f, 0f)
        }
        if (day.mist > 0.02f) mist(t)
        if (day.lamp > 0.02f) nightGlows(t)
        if (day.flies > 0.02f) fireflies(t)
    }

    // ------------------------------------------------------------------ bulles
    private fun bubX(i: Int, t: Float) = bx[i] + 0.14f * sin(t * 0.29f + i * 1.7f)
    private fun bubZ(i: Int, t: Float) = bz[i] + 0.11f * cos(t * 0.26f + i * 2.3f)
    /** Échelle d'une bulle (éclatement puis renaissance) : 0 = invisible. */
    private fun bubbleScale(i: Int, t: Float): Float {
        val d = t - bPop[i]
        return when {
            d < 0f -> 1f
            d < 0.09f -> 1f + 0.18f * d / 0.09f
            d < 1.7f -> 0f
            d < 2.5f -> { val k = (d - 1.7f) / 0.8f; val e = 1f - (1f - k).pow(3); e * (1f + 0.12f * sin(k * 9f) * (1f - k)) }
            else -> 1f
        }
    }

    private fun drawBubbles(p: GProg, m: IslandModel, t: Float) {
        // un éclatement de temps en temps, jamais deux bulles à la fois
        if (t > nextPop) {
            var i = (rnd() * BN).toInt().coerceIn(0, BN - 1)
            if (i == BN - 1) i = 1
            if (t - bPop[i] > 3f) {
                bPop[i] = t
                val y = IslandWorld.LAGOON_Y + br[i] * 0.95f
                burst(bubX(i, t), y + br[i] * 0.3f, bubZ(i, t), 12, 1.3f, 0.85f, 1f, 1f, 0.13f)
                emit(bubX(i, t), y, bubZ(i, t), 0f, 0f, 0f, 0.35f, br[i] * 1.3f, 0.8f, 0.95f, 1f, 2)
            }
            nextPop = t + 3.8f + rnd() * 3.5f
        }
        p.use()
        GLES20.glUniformMatrix4fv(p.u("uVP"), 1, false, cam.vp, 0)
        GLES20.glUniform3f(p.u("uEye"), cam.ex, cam.ey, cam.ez)
        GLES20.glUniform3f(p.u("uKey"), day.lx, day.ly, day.lz)
        GLES20.glUniform1f(p.u("uTime"), t)
        GLES20.glUniform3f(p.u("uWind"), t, 0f, 0f)
        // de l'arrière vers l'avant
        for (i in 0 until BN) { bOrder[i] = i; bDepth[i] = bubZ(i, t) }
        for (i in 1 until BN) { var j = i; while (j > 0 && bDepth[bOrder[j - 1]] > bDepth[bOrder[j]]) { val s = bOrder[j]; bOrder[j] = bOrder[j - 1]; bOrder[j - 1] = s; j-- } }
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        for (o in 0 until BN) {
            val i = bOrder[o]
            val s = bubbleScale(i, t)
            if (s <= 0.01f) continue
            val r = br[i] * s
            val wob = 0.035f * sin(t * 4.2f + i * 1.3f)
            val y = IslandWorld.LAGOON_Y + r * 0.92f + 0.05f * sin(t * 1.15f + i)
            Matrix.translateM(m0, 0, mPlace[4], 0, bubX(i, t), y, bubZ(i, t))
            Matrix.scaleM(m0, 0, r * (1f + wob), r * (1f - wob), r * (1f + wob))
            GLES20.glUniformMatrix4fv(p.u("uModel"), 1, false, m0, 0)
            val a = if (t - bPop[i] in 0f..0.09f) 1f - (t - bPop[i]) / 0.09f * 0.5f else 1f
            GLES20.glUniform1f(p.u("uAlpha"), a * (1f - 0.4f * day.lamp))
            m.bubble.bind(gen)
            GLES20.glCullFace(GLES20.GL_FRONT); m.bubble.draw()
            GLES20.glCullFace(GLES20.GL_BACK); m.bubble.draw()
        }
        GLES20.glDisable(GLES20.GL_CULL_FACE)
    }

    private fun sparks(dt: Float) {
        val r = cam.right; val u = cam.up
        for (i in 0 until PN) {
            if (pLife[i] <= 0f) continue
            pLife[i] -= dt
            if (pLife[i] <= 0f) continue
            pvy[i] -= 2.2f * dt
            val dk = 1f - min(1f, 2.2f * dt)
            pvx[i] *= dk; pvy[i] *= dk; pvz[i] *= dk
            px[i] += pvx[i] * dt; py[i] += pvy[i] * dt; pz[i] += pvz[i] * dt
            val k = pLife[i] / pMax[i]
            val a = if (pCell[i] == 2) k else min(1f, k * 2.5f)
            val s = if (pCell[i] == 2) pSize[i] * (1.6f - 0.6f * k) else pSize[i] * (0.4f + 0.6f * k)
            sprites.quad(px[i], py[i], pz[i], r[0] * s, r[1] * s, r[2] * s, u[0] * s, u[1] * s, u[2] * s, pCell[i], pr[i] * a, pg[i] * a, pb[i] * a, 0f)
        }
    }

    // ------------------------------------------------------------------ décor touchable (voir IslandFun)
    private fun sstepF(a: Float, b: Float, x: Float): Float { val k = ((x - a) / (b - a)).coerceIn(0f, 1f); return k * k * (3f - 2f * k) }

    /** Secondes depuis la dernière tape sur l'élément [k] de [IslandFun.TAPS] (grand si jamais touché). */
    private fun age(k: Int, now: Long): Float {
        if (k < 0) return 99f
        val at = sync.decorAt[k]
        return if (at == 0L) 99f else ((now - at) / 1000f).coerceAtLeast(0f)
    }

    private val tapSeen = LongArray(IslandFun.TAPS.size)
    private val tapStage = IntArray(IslandFun.TAPS.size)
    private var dolSeen = 0L; private var dolStage = 0
    private val fv = FloatArray(4); private val fo = FloatArray(4)

    // noix de coco (une par palmier)
    private val NP = IslandFun.PALMS.size
    private val coX = FloatArray(NP); private val coY = FloatArray(NP); private val coZ = FloatArray(NP)
    private val coVX = FloatArray(NP); private val coVY = FloatArray(NP); private val coVZ = FloatArray(NP)
    private val coAge = FloatArray(NP) { -1f }; private val coRot = FloatArray(NP); private val coWet = BooleanArray(NP)

    // feuilles qui s'envolent (petits maillages)
    private val LN = 28
    private val lx = FloatArray(LN); private val ly = FloatArray(LN); private val lz = FloatArray(LN)
    private val lvx = FloatArray(LN); private val lvy = FloatArray(LN); private val lvz = FloatArray(LN)
    private val lrot = FloatArray(LN); private val lspin = FloatArray(LN); private val llife = FloatArray(LN); private val lmax = FloatArray(LN)
    private val lcol = Array(LN) { FloatArray(3) }
    private var lNext = 0

    // ronds dans l'eau (éclaboussures du dauphin, noix de coco tombée à la mer)
    private val RN = 10
    private val rgX = FloatArray(RN); private val rgZ = FloatArray(RN); private val rgT = FloatArray(RN) { -99f }; private val rgS = FloatArray(RN)
    private var rgNext = 0

    // scintillement discret d'un élément touchable, de temps en temps
    private var twK = -1; private var twFar = false; private var twT0 = -99f; private var nextTw = 9f

    // goéland perché, crabe : positions courantes (ombres)
    private var pgX = 0f; private var pgY = 0f; private var pgZ = 0f
    private var crX = 0f; private var crZ = 0f

    internal fun ring(x: Float, z: Float, size: Float, t: Float) {
        val i = rgNext; rgNext = (rgNext + 1) % RN
        rgX[i] = x; rgZ[i] = z; rgT[i] = t; rgS[i] = size
    }

    private fun leaves(x: Float, y: Float, z: Float, n: Int, speed: Float, c: Int) {
        val r0 = ((c shr 16) and 255) / 255f; val g0 = ((c shr 8) and 255) / 255f; val b0 = (c and 255) / 255f
        repeat(n) {
            val i = lNext; lNext = (lNext + 1) % LN
            val a = rnd() * 6.2832f; val s = speed * (0.45f + rnd() * 0.7f)
            lx[i] = x + cos(a) * 0.15f; ly[i] = y; lz[i] = z + sin(a) * 0.15f
            lvx[i] = cos(a) * s; lvy[i] = 0.9f + rnd() * 1.1f; lvz[i] = sin(a) * s
            lrot[i] = rnd() * 360f; lspin[i] = (rnd() - 0.5f) * 900f
            lmax[i] = 1.5f + rnd() * 0.7f; llife[i] = lmax[i]
            val k = 0.85f + rnd() * 0.3f
            lcol[i][0] = r0 * k; lcol[i][1] = g0 * k; lcol[i][2] = b0 * k
        }
    }

    /** Première image après une tape : effets ponctuels (feuilles, étincelles). */
    private fun onTap(k: Int, t: Float) {
        val tp = IslandFun.TAPS[k]
        val b = tp.b
        when (tp.kind) {
            IslandFun.K_PALM -> leaves(b[0], b[1] - 0.05f, b[2], 6, 1.1f, 0x5FB43F)
            IslandFun.K_TREE -> { leaves(b[0], b[1], b[2], 10, 1.2f, IslandFun.TREE_COL[tp.inst]); }
            IslandFun.K_MOUND -> {
                burst(b[0], b[1] + IslandFun.MOUNDS[tp.inst][2] * 0.35f, b[2], 12, 1.4f, 1f, 0.95f, 0.6f, 0.13f)
                burst(b[0], b[1] + IslandFun.MOUNDS[tp.inst][2] * 0.35f, b[2], 6, 1.0f, 0.75f, 1f, 0.6f, 0.11f)
            }
            IslandFun.K_GULL -> leaves(IslandFun.STUMP_X, b[1] - 0.05f, IslandFun.STUMP_Z, 3, 0.6f, 0xF4F4F0)
            else -> {}
        }
    }

    private fun drawFun(p: GProg, m: IslandModel, t: Float, now: Long, dt: Float) {
        val taps = IslandFun.TAPS
        for (k in taps.indices) {
            val at = sync.decorAt[k]
            if (at != tapSeen[k]) { tapSeen[k] = at; tapStage[k] = 0; if (at != 0L) onTap(k, t) }
        }
        val PI = Math.PI.toFloat()

        // ---- palmiers : le tronc vacille, les palmes s'agitent, une noix de coco tombe et rebondit ----
        seasoned(p, true)
        for (i in 0 until NP) {
            val k = IslandFun.FIRST_PALM + i
            val d = age(k, now)
            val q = IslandFun.PALMS[i]
            val bx = q[0]; val by = IslandFun.palmBaseY(i); val bz = q[1]
            Matrix.setIdentityM(m0, 0)
            var wind = 1f
            if (d < 2.6f) {
                val a1 = 4.2f * sin(d * 14f) * exp(-2.3f * d)
                val a2 = 2.6f * sin(d * 10.5f + 1.2f) * exp(-2.6f * d)
                Matrix.translateM(m0, 0, bx, by, bz)
                Matrix.rotateM(m0, 0, a1, 1f, 0f, 0.35f)
                Matrix.rotateM(m0, 0, a2, 0.35f, 0f, -1f)
                Matrix.translateM(m0, 0, -bx, -by, -bz)
                wind = 1f + 5.5f * exp(-1.8f * d)
                if (d >= IslandFun.COCO_START && tapStage[k] == 0) {
                    tapStage[k] = 1
                    val ll = sqrt(q[3] * q[3] + q[4] * q[4]).coerceAtLeast(1e-3f)
                    val a = rnd() * 6.2832f
                    coX[i] = IslandFun.palmTopX(i) + cos(a) * 0.1f; coZ[i] = IslandFun.palmTopZ(i) + sin(a) * 0.1f
                    coY[i] = by + q[2] - 0.14f
                    coVX[i] = q[3] / ll * 0.5f + (rnd() - 0.5f) * 0.3f; coVZ[i] = q[4] / ll * 0.5f + (rnd() - 0.5f) * 0.3f; coVY[i] = 0f
                    coAge[i] = 0f; coRot[i] = 0f; coWet[i] = false
                }
            }
            drawLit(p, m.palms[i], m0, wind, t)
        }
        // noix de coco
        seasoned(p, false)
        for (i in 0 until NP) {
            if (coAge[i] < 0f) continue
            coAge[i] += dt
            if (coAge[i] > 3.0f) { coAge[i] = -1f; continue }
            coVY[i] -= IslandFun.COCO_G * dt
            coX[i] += coVX[i] * dt; coY[i] += coVY[i] * dt; coZ[i] += coVZ[i] * dt
            val r = IslandFun.COCO_R
            var gy = IslandWorld.height(coX[i], coZ[i])
            if (gy < 0f) {
                // à la mer : elle s'enfonce avec un rond dans l'eau
                if (!coWet[i] && coY[i] < 0.02f) { coWet[i] = true; ring(coX[i], coZ[i], 0.45f, t); burst(coX[i], 0.03f, coZ[i], 6, 0.8f, 0.85f, 1f, 1f, 0.07f); coVX[i] *= 0.2f; coVZ[i] *= 0.2f; coVY[i] = -0.3f }
                gy = -9f
                if (coWet[i]) coVY[i] = max(coVY[i], -0.35f)
            }
            if (coY[i] - r < gy) {
                coY[i] = gy + r
                if (coVY[i] < -0.7f) { coVY[i] = -coVY[i] * IslandFun.COCO_BOUNCE; coVX[i] *= 0.7f; coVZ[i] *= 0.7f }
                else { coVY[i] = 0f; val f = 1f - min(1f, 2.5f * dt); coVX[i] *= f; coVZ[i] *= f }
            }
            val sp = sqrt(coVX[i] * coVX[i] + coVZ[i] * coVZ[i])
            coRot[i] += sp / r * dt * 57.3f
            val sc = 1f - sstepF(2.5f, 3.0f, coAge[i])
            Matrix.setIdentityM(m0, 0)
            Matrix.translateM(m0, 0, coX[i], coY[i] - r * (1f - sc), coZ[i])
            if (sp > 1e-3f) Matrix.rotateM(m0, 0, coRot[i], -coVZ[i], 0f, coVX[i])
            Matrix.scaleM(m0, 0, sc, sc, sc)
            drawLit(p, m.coconut, m0, 0f, t)
        }

        // ---- arbres ronds : rebond de gelée, feuilles qui volent ----
        seasoned(p, true)
        for (i in IslandFun.TREES.indices) {
            val k = IslandFun.FIRST_TREE + i
            val d = age(k, now)
            val q = IslandFun.TREES[i]; val gy = IslandWorld.height(q[0], q[1])
            Matrix.setIdentityM(m0, 0)
            var wind = 1f
            if (d < 1.6f) {
                val sy = 1f + 0.14f * sin(d * 13f) * exp(-3.2f * d)
                val sxz = 1f / sqrt(sy)
                Matrix.translateM(m0, 0, q[0], gy, q[1])
                Matrix.rotateM(m0, 0, 4f * sin(d * 9f + 0.6f) * exp(-3f * d), 1f, 0f, 0.5f)
                Matrix.scaleM(m0, 0, sxz, sy, sxz)
                Matrix.translateM(m0, 0, -q[0], -gy, -q[1])
                wind = 1f + 3f * exp(-2f * d)
            }
            drawLit(p, m.trees[i], m0, wind, t)
        }
        seasoned(p, false)

        // ---- longue-vue : elle fait un tour d'horizon, lève le nez et souffle une petite étoile ----
        run {
            val k = IslandFun.I_SPY
            val d = age(k, now)
            val gy = IslandWorld.height(IslandFun.SPY_X, IslandFun.SPY_Z)
            val px = IslandFun.SPY_X; val py = gy + 0.39f; val pz = IslandFun.SPY_Z
            Matrix.setIdentityM(m0, 0)
            if (d < 2.3f) {
                val u = (d / 1.5f).coerceIn(0f, 1f)
                val recoil = if (d > 1.5f) 1f + 0.12f * sin((d - 1.5f) * 18f) * exp(-(d - 1.5f) * 6f) else 1f
                Matrix.translateM(m0, 0, px, py, pz)
                Matrix.rotateM(m0, 0, 360f * sstepF(0f, 1f, u), 0f, 1f, 0f)
                Matrix.rotateM(m0, 0, 24f * sin(PI * u), 0f, 0f, 1f)
                Matrix.scaleM(m0, 0, recoil, 1f / sqrt(recoil), 1f / sqrt(recoil))
                Matrix.translateM(m0, 0, -px, -py, -pz)
                if (d >= 1.5f && tapStage[k] == 0) {
                    tapStage[k] = 1
                    fv[0] = px + 0.27f; fv[1] = gy + 0.52f; fv[2] = pz + 0.05f; fv[3] = 1f
                    Matrix.multiplyMV(fo, 0, m0, 0, fv, 0)
                    emit(fo[0], fo[1], fo[2], 0.25f, 1.1f, 0f, 1.0f, 0.3f, 1f, 0.93f, 0.6f, 1)
                    burst(fo[0], fo[1], fo[2], 9, 1.0f, 1f, 0.9f, 0.55f, 0.09f)
                }
            }
            drawLit(p, m.spyTube, m0, 0f, t)
        }

        // ---- souche et goéland perché : envol, grand tour, retour sur la souche ----
        run {
            val k = IslandFun.I_GULL
            val d = age(k, now)
            val sx = IslandFun.STUMP_X; val sz = IslandFun.STUMP_Z
            val sgy = IslandWorld.height(sx, sz)
            val top = sgy - 0.02f + 0.28f
            // la souche s'écrase un peu à l'envol et à l'atterrissage
            Matrix.setIdentityM(m0, 0)
            val e1 = if (d < 0.6f) sin(d * 20f) * exp(-d * 7f) else 0f
            val e2 = if (d in 3.05f..3.8f) sin((d - 3.05f) * 20f) * exp(-(d - 3.05f) * 7f) else 0f
            val sq = 0.1f * (e1 + e2)
            if (sq != 0f) {
                Matrix.translateM(m0, 0, sx, sgy, sz); Matrix.scaleM(m0, 0, 1f / sqrt(1f - sq), 1f - sq, 1f / sqrt(1f - sq)); Matrix.translateM(m0, 0, -sx, -sgy, -sz)
            }
            drawLit(p, m.stump, m0, 0f, t)
            val sy0 = top + 0.055f - sq * 0.28f
            val hx = -0.62f; val hz = 0.78f          // regarde vers le sud-ouest
            var x = sx; var y = sy0; var z = sz; var dirX = hx; var dirZ = hz
            var bank = 0f; var pitchB = 0f
            val fold: Float; var flap = 0f
            if (d < 3.25f) {
                val tau = sstepF(0.12f, 3.05f, d)
                val ph = tau * 2f * PI
                val R = 1.15f
                // boucle : départ vers l'avant, tour par la gauche, retour au perchoir
                val e2x = -hz; val e2z = hx
                x = sx + R * (sin(ph) * hx + (1f - cos(ph)) * e2x)
                z = sz + R * (sin(ph) * hz + (1f - cos(ph)) * e2z)
                y = sy0 + 1.05f * sin(PI * tau).pow(0.75f)
                val tx = cos(ph) * hx + sin(ph) * e2x; val tz = cos(ph) * hz + sin(ph) * e2z
                dirX = tx; dirZ = tz
                bank = 24f * sin(PI * tau)
                pitchB = 10f * cos(PI * tau)
                fold = 1f - sstepF(0f, 0.16f, d) + sstepF(3.0f, 3.25f, d)
                flap = 32f * sin(d * 15f) * (1f - fold.coerceIn(0f, 1f))
            } else {
                fold = 1f
                // petit coup de tête de temps en temps
                val pk = t % 4.3f
                pitchB = if (pk < 0.5f) -14f * sin(PI * pk / 0.5f) else 0f
            }
            pgX = x; pgY = y; pgZ = z
            Matrix.setIdentityM(m0, 0)
            Matrix.translateM(m0, 0, x, y, z)
            Matrix.rotateM(m0, 0, alignDeg(dirX, dirZ), 0f, 1f, 0f)
            Matrix.rotateM(m0, 0, -bank, 1f, 0f, 0f)
            Matrix.rotateM(m0, 0, -pitchB, 0f, 0f, 1f)
            Matrix.scaleM(m0, 0, 1.35f, 1.35f, 1.35f)
            drawLit(p, m.gullBody, m0, 0f, t)
            val fk = fold.coerceIn(0f, 1f)
            Matrix.rotateM(m1, 0, m0, 0, -80f * fk, 0f, 1f, 0f)
            Matrix.rotateM(m1, 0, -flap - 4f * fk, 1f, 0f, 0f)
            drawLit(p, m.gullWing, m1, 0f, t)
            Matrix.scaleM(m2, 0, m0, 0, 1f, 1f, -1f)
            Matrix.rotateM(m2, 0, -80f * fk, 0f, 1f, 0f)
            Matrix.rotateM(m2, 0, -flap - 4f * fk, 1f, 0f, 0f)
            drawLit(p, m.gullWing, m2, 0f, t)
        }

        // ---- crabe : sort de côté, lève les pinces en claquant, revient ----
        run {
            val d = age(IslandFun.I_CRAB, now)
            val a = IslandFun.CRAB_A
            val tx = sin(a); val tz = -cos(a)            // tangente de la plage (x local), l'avant regarde la mer
            var s = 0f; var bob = 0f; var raise = 10f + 6f * sin(t * 2.1f); var snap = 4f * sin(t * 3.3f)
            if (d < 2.7f) {
                when {
                    // (il file vers le ponton, à l'écart de l'étiquette du phare)
                    d < 0.75f -> { s = -0.45f * sstepF(0f, 0.75f, d); bob = 0.018f * abs(sin(d * 26f)); raise = 25f }
                    d < 1.6f -> { s = -0.45f; raise = 48f + 6f * sin(d * 7f); snap = 14f * (if (sin(d * 21f) > 0f) 1f else -0.3f) }
                    else -> { s = -0.45f * (1f - sstepF(1.6f, 2.5f, d)); bob = 0.018f * abs(sin(d * 26f)); raise = 22f }
                }
            } else {
                // petit pas de côté de temps en temps
                val pk = t % 7.3f
                if (pk > 6f) { val u = (pk - 6f) / 1.3f; s = 0.08f * sin(PI * u); bob = 0.012f * abs(sin(pk * 26f)) }
            }
            val x = IslandFun.CRAB_X + tx * s; val z = IslandFun.CRAB_Z + tz * s
            crX = x; crZ = z
            val y = IslandWorld.height(x, z)
            Matrix.setIdentityM(m3, 0)
            Matrix.translateM(m3, 0, x, y + bob, z)
            Matrix.rotateM(m3, 0, alignDeg(tx, tz), 0f, 1f, 0f)
            Matrix.scaleM(m3, 0, 1.3f, 1.3f, 1.3f)
            drawLit(p, m.crab, m3, 0f, t)
            for (side in -1..1 step 2) {
                Matrix.translateM(m1, 0, m3, 0, side * 0.1f, 0.13f, 0.09f)
                if (side < 0) Matrix.scaleM(m1, 0, -1f, 1f, 1f)
                Matrix.rotateM(m1, 0, -raise, 1f, 0f, 0f)
                Matrix.rotateM(m1, 0, -snap, 0f, 1f, 0f)
                drawLit(p, m.crabClaw, m1, 0f, t)
            }
        }

        // ---- buttes de l'îlot : gelée ----
        for (i in IslandFun.MOUNDS.indices) {
            val d = age(IslandFun.FIRST_MOUND + i, now)
            val q = IslandFun.MOUNDS[i]; val gy = IslandWorld.height(q[0], q[1])
            Matrix.setIdentityM(m0, 0)
            if (d < 1.4f) {
                val sy = 1f - 0.3f * sin(d * 17f) * exp(-3.2f * d)
                val sxz = 1f / sqrt(sy)
                Matrix.translateM(m0, 0, q[0], gy, q[1])
                Matrix.rotateM(m0, 0, 3f * sin(d * 13f) * exp(-4f * d), 0f, 0f, 1f)
                Matrix.scaleM(m0, 0, sxz, sy, sxz)
                Matrix.translateM(m0, 0, -q[0], -gy, -q[1])
            }
            drawLit(p, m.mounds[i], m0, 0f, t)
        }

        // ---- galets : bond, pirouette, écrasement à l'atterrissage ----
        for (i in IslandFun.TAP_PEBBLES.indices) {
            val k = IslandFun.FIRST_PEBBLE + i
            val d = age(k, now)
            Matrix.setIdentityM(m0, 0)
            if (d < 1.2f) {
                val pk = IslandFun.TAP_PEBBLES[i]
                val x = IslandWorld.wx(IslandFun.PEBBLES[pk][0]); val z = IslandWorld.wz(IslandFun.PEBBLES[pk][1])
                val gy = IslandWorld.height(x, z)
                var hy = 0f; var sy = 1f; var spin = 0f
                when {
                    d < 0.5f -> { val u = d / 0.5f; hy = 0.42f * 4f * u * (1f - u); spin = 360f * sstepF(0f, 1f, u); sy = 1f + 0.12f * sin(PI * u) }
                    d < 0.62f -> sy = 1f - 0.3f * sin(PI * (d - 0.5f) / 0.12f)
                    d < 0.88f -> { val u = (d - 0.62f) / 0.26f; hy = 0.1f * 4f * u * (1f - u) }
                    d < 0.98f -> sy = 1f - 0.12f * sin(PI * (d - 0.88f) / 0.1f)
                }
                if (d >= 0.5f && tapStage[k] == 0) { tapStage[k] = 1; burst(x, gy + 0.05f, z, 7, 0.9f, 1f, 0.95f, 0.65f, 0.08f) }
                val sxz = 1f / sqrt(sy)
                Matrix.translateM(m0, 0, x, gy + hy, z)
                Matrix.rotateM(m0, 0, spin, 0f, 1f, 0f)
                Matrix.scaleM(m0, 0, sxz, sy, sxz)
                Matrix.translateM(m0, 0, -x, -gy, -z)
            }
            // les jours de fête, un œuf ou une citrouille attend à la place du galet (et saute comme lui)
            val treat = when (look.party) { Feast.EGGS -> m.egg; Feast.PUMPKINS -> m.pumpkin; else -> null }
            if (treat == null) drawLit(p, m.pebbles[i], m0, 0f, t)
            else {
                val pk = IslandFun.PEBBLES[IslandFun.TAP_PEBBLES[i]]; val x = IslandWorld.wx(pk[0]); val z = IslandWorld.wz(pk[1]); val s = 1.35f + 0.3f * hash01(i, 21)
                Matrix.translateM(m1, 0, m0, 0, x, IslandWorld.height(x, z) - 0.02f, z)
                Matrix.rotateM(m1, 0, hash01(i, 22) * 24f - 12f, 0.4f, 0f, 1f); Matrix.scaleM(m1, 0, s, s, s)
                paint(p, PARTY[i % PARTY.size]); drawLit(p, treat, m1, 0f, t); GLES20.glUniform3f(p.u("uPaint"), 1f, 1f, 1f)
            }
        }

        // ---- feuilles qui volent ----
        for (i in 0 until LN) {
            if (llife[i] <= 0f) continue
            llife[i] -= dt
            if (llife[i] <= 0f) continue
            lvy[i] -= 3.2f * dt
            val drag = 1f - min(1f, 2.6f * dt)
            lvx[i] *= drag; lvz[i] *= drag
            if (lvy[i] < -0.55f) lvy[i] = -0.55f
            val flut = sin(t * 7f + i * 1.7f)
            lx[i] += (lvx[i] + flut * 0.25f) * dt; ly[i] += lvy[i] * dt; lz[i] += (lvz[i] + cos(t * 6f + i) * 0.2f) * dt
            val gy = max(IslandWorld.height(lx[i], lz[i]), 0f) + 0.012f
            if (ly[i] < gy) { ly[i] = gy; lvx[i] = 0f; lvz[i] = 0f; lvy[i] = 0f; lspin[i] = 0f }
            lrot[i] += lspin[i] * dt
            val sc = min(1f, llife[i] / 0.35f)
            Matrix.setIdentityM(m0, 0)
            Matrix.translateM(m0, 0, lx[i], ly[i], lz[i])
            Matrix.rotateM(m0, 0, lrot[i], 0f, 1f, 0f)
            Matrix.rotateM(m0, 0, 25f * flut, 1f, 0f, 0f)
            Matrix.scaleM(m0, 0, sc, sc, sc)
            GLES20.glUniform3f(p.u("uPaint"), lcol[i][0], lcol[i][1], lcol[i][2])
            drawLit(p, m.leaf, m0, 0f, t)
        }
        GLES20.glUniform3f(p.u("uPaint"), 1f, 1f, 1f)
    }

    /** Dauphin : saut en arc au-dessus de l'eau touchée. */
    private fun drawDolphin(p: GProg, m: IslandModel, t: Float, now: Long) {
        val PI = Math.PI.toFloat()
        val dat = sync.dolphinAt
        if (dat != dolSeen) { dolSeen = dat; dolStage = 0 }
        if (dat != 0L) {
            val d = (now - dat) / 1000f
            val dur = IslandFun.DOLPHIN_DUR
            if (d in 0f..dur) {
                val u = d / dur
                val dx = sync.dolphinDx; val dz = sync.dolphinDz
                val half = 0.95f
                val x = sync.dolphinX + dx * (u - 0.5f) * 2f * half; val z = sync.dolphinZ + dz * (u - 0.5f) * 2f * half
                val y = -0.3f + 1.25f * 4f * u * (1f - u)
                val pitchD = Math.toDegrees(atan2((1.25f * 4f * (1f - 2f * u)).toDouble(), (2f * half).toDouble())).toFloat()
                if (dolStage == 0 && u > 0.06f) { dolStage = 1; splash(sync.dolphinX - dx * half * 0.8f, sync.dolphinZ - dz * half * 0.8f, t) }
                if (dolStage == 1 && u > 0.9f) { dolStage = 2; splash(sync.dolphinX + dx * half * 0.85f, sync.dolphinZ + dz * half * 0.85f, t) }
                Matrix.setIdentityM(m0, 0)
                Matrix.translateM(m0, 0, x, y, z)
                Matrix.rotateM(m0, 0, alignDeg(dx, dz), 0f, 1f, 0f)
                Matrix.rotateM(m0, 0, pitchD, 0f, 0f, 1f)
                Matrix.rotateM(m0, 0, 12f * sin(PI * u), 1f, 0f, 0f)
                Matrix.scaleM(m0, 0, 1.25f, 1.25f, 1.25f)
                drawLit(p, m.dolphin, m0, 0f, t)
            }
        }
    }

    private fun splash(x: Float, z: Float, t: Float) {
        ring(x, z, 1.0f, t); ring(x, z, 0.6f, t + 0.12f)
        repeat(14) {
            val a = rnd() * 6.2832f; val s = 0.5f + rnd() * 1.1f
            emit(x, 0.05f, z, cos(a) * s, 1.6f + rnd() * 1.4f, sin(a) * s, 0.55f + rnd() * 0.3f, 0.07f + rnd() * 0.05f, 0.8f, 0.97f, 1f, 0)
        }
    }

    /** Ombres des pièces du décor et ronds dans l'eau. */
    private fun funShadows(t: Float) {
        for (i in 0 until NP) if (coAge[i] >= 0f && !coWet[i]) blob(coX[i], coY[i], coZ[i], 1f, 0f, 0.08f, 0.08f, 0.3f)
        blob(pgX, pgY, pgZ, 1f, 0f, 0.22f, 0.18f, 0.12f)
        blob(crX, IslandWorld.height(crX, crZ) + 0.12f, crZ, 1f, 0f, 0.3f, 0.24f, 0.26f)
    }

    /** Ronds dans l'eau (partout sur la mer). */
    private fun rings(t: Float) {
        for (i in 0 until RN) {
            val d = t - rgT[i]
            if (d < 0f || d > 1.1f) continue
            val u = d / 1.1f
            val r = rgS[i] * (0.25f + 0.75f * (1f - (1f - u) * (1f - u)))
            val a = 0.75f * (1f - u) * (1f - u)
            sprites.quad(rgX[i], 0.02f, rgZ[i], r, 0f, 0f, 0f, 0f, r, 2, a, a, a, 0f)
        }
    }

    /** De temps en temps, une petite étoile scintille sur un élément touchable : on devine qu'il réagit. */
    private fun twinkle(t: Float, now: Long, intro: Float) {
        if (intro < 1f) return
        if (twK < 0 && t > nextTw && !sync.dragging) {
            twFar = sync.trip > 1f; val n = (if (twFar) WonderWorld.TAPS else IslandFun.TAPS).size
            val k = (rnd() * n).toInt().coerceIn(0, n - 1)
            if (if (twFar) now - sync.wonderAt[k] > 6000L else age(k, now) > 6f) { twK = k; twT0 = t }
            nextTw = t + 5.5f + rnd() * 5f
        }
        if (twK < 0) return
        val u = (t - twT0) / 1.1f
        if (u >= 1f || twFar != sync.trip > 1f) { twK = -1; return }
        val b = (if (twFar) WonderWorld.TAPS else IslandFun.TAPS)[twK].b
        val s = 0.24f * sin(Math.PI.toFloat() * u)
        val ang = t * 2.2f
        val c = cos(ang); val sn = sin(ang)
        val r = cam.right; val up = cam.up
        val ax = (r[0] * c + up[0] * sn) * s; val ay = (r[1] * c + up[1] * sn) * s; val az = (r[2] * c + up[2] * sn) * s
        val bx = (-r[0] * sn + up[0] * c) * s; val by = (-r[1] * sn + up[1] * c) * s; val bz = (-r[2] * sn + up[2] * c) * s
        val k = 0.95f * sin(Math.PI.toFloat() * u).coerceAtLeast(0f)
        sprites.quad(b[0], b[1] + 0.14f, b[2], ax, ay, az, bx, by, bz, 1, 1f * k, 0.95f * k, 0.72f * k, 0f)
        val g = 0.5f * s
        sprites.quad(b[0], b[1] + 0.14f, b[2], r[0] * g * 2f, r[1] * g * 2f, r[2] * g * 2f, up[0] * g * 2f, up[1] * g * 2f, up[2] * g * 2f, 0, 0.45f * k, 0.4f * k, 0.25f * k, 0f)
    }

    // ------------------------------------------------------------------ montgolfière (posée à l'écran)
    private val hudView = FloatArray(16); private val hudProj = FloatArray(16); private val hudVP = FloatArray(16)
    private val hudTmp = FloatArray(16); private val hudShift = FloatArray(16); private val hudM = FloatArray(16); private val hudF = FloatArray(16)

    private fun drawBalloon(pl: GProg, ps: GProg, m: IslandModel, t: Float, now: Long, intro: Float) {
        if (!sync.balloonOn) return
        val appear = sstepF(0.35f, 1f, intro)
        if (appear <= 0f) return
        val fov = 20f
        val tanH = tan(Math.toRadians(fov / 2.0)).toFloat()
        val bh = sync.bH.coerceAtLeast(0.01f)
        val dist = IslandModel.BALLOON_H / (bh * 2f * tanH)
        val el = Math.toRadians(12.0).toFloat()
        val eyY = dist * sin(el); val eyZ = dist * cos(el)
        Matrix.setLookAtM(hudView, 0, 0f, eyY, eyZ, 0f, 0f, 0f, 0f, 1f, 0f)
        Matrix.perspectiveM(hudProj, 0, fov, w.toFloat() / h, dist * 0.6f, dist * 1.5f)
        Matrix.multiplyMM(hudTmp, 0, hudProj, 0, hudView, 0)
        Matrix.setIdentityM(hudShift, 0); hudShift[12] = sync.bX * 2f - 1f; hudShift[13] = 1f - sync.bY * 2f
        Matrix.multiplyMM(hudVP, 0, hudShift, 0, hudTmp, 0)
        val upp = 2f * dist * tanH
        val ox = sync.bDx * upp; val oy = -sync.bDy * upp
        val hopD = (now - sync.bHopAt) / 1000f
        val hop = if (sync.bHopAt != 0L && hopD in 0f..0.6f) 0.16f * sin(Math.PI.toFloat() * hopD / 0.6f) else 0f
        val enter = (1f - appear) * (1f - appear)
        val y = oy + 0.03f * sin(t * 1.5f) + hop - enter * 1.4f
        val burn = sync.bBurn

        GLES20.glDepthMask(true)
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
        // ombre douce sur l'eau (reste à la surface quand on tire le ballon vers le haut)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA); GLES20.glDepthMask(false)
        ps.use()
        GLES20.glUniformMatrix4fv(ps.u("uVP"), 1, false, hudVP, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texSprite); GLES20.glUniform1i(ps.u("uTex"), 0)
        GLES20.glDisableVertexAttribArray(3)
        val lift = (oy / 0.6f).coerceIn(0f, 1f)
        val sa = 0.22f * appear * (1f - 0.55f * lift)
        val ss = 1f + 0.35f * lift
        val shY = min(-IslandModel.BALLOON_H * 0.5f - 0.18f, y - IslandModel.BALLOON_H * 0.5f - 0.06f)
        sprites.quad(ox, shY, 0f, 0.3f * ss, 0f, 0f, 0f, 0f, 0.3f * ss, 0, 0.02f * sa, 0.1f * sa, 0.14f * sa, sa)
        sprites.flush(gen)

        // ballon
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(true); GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glEnableVertexAttribArray(3)
        pl.use()
        GLES20.glUniformMatrix4fv(pl.u("uVP"), 1, false, hudVP, 0)
        val lk = 1f / sqrt(0.5f * 0.5f + 0.8f * 0.8f + 0.55f * 0.55f)
        GLES20.glUniform3f(pl.u("uKey"), -0.5f * lk, 0.8f * lk, 0.55f * lk)
        day3(pl, "uKeyCol", IslandDay.KEY); day3(pl, "uSky", IslandDay.SKY)
        GLES20.glUniform3f(pl.u("uGnd"), day[IslandDay.GND] * 1.2f, day[IslandDay.GND + 1] * 1.5f, day[IslandDay.GND + 2] * 1.7f)
        GLES20.glUniform1f(pl.u("uLampK"), 0f); GLES20.glUniform3f(pl.u("uMist"), 0f, 0f, 0f)
        GLES20.glUniform3f(pl.u("uEye"), 0f, eyY, eyZ)
        GLES20.glUniform3f(pl.u("uCloud"), 0f, 0f, 0f)
        GLES20.glUniform1f(pl.u("uExpo"), day.expo)
        GLES20.glUniform3f(pl.u("uPaint"), 1f, 1f, 1f)
        GLES20.glUniform4f(pl.u("uMat"), 36f, 0.32f, 0.3f, 0f)
        GLES20.glUniform4f(pl.u("uGarden"), 0f, 0f, 0f, 0f)
        Matrix.setIdentityM(hudM, 0)
        Matrix.translateM(hudM, 0, ox, y, 0f)
        Matrix.rotateM(hudM, 0, sync.bRoll + 2.2f * sin(t * 1.1f), 0f, 0f, 1f)
        Matrix.rotateM(hudM, 0, sync.bTilt + 1.5f * sin(t * 0.9f + 1f), 1f, 0f, 0f)
        Matrix.rotateM(hudM, 0, 20f + 14f * sin(t * 0.3f), 0f, 1f, 0f)
        // (la nuit, la toile s'éclaire de l'intérieur comme un lampion)
        drawLit(pl, m.balloon, hudM, 0f, t, day.lamp * (0.85f + 0.6f * burn + 0.05f * sin(t * 2.3f)))
        // flamme du brûleur
        val fl = 0.035f + 0.075f * burn * (0.85f + 0.15f * sin(t * 37f))
        Matrix.translateM(hudF, 0, hudM, 0, 0f, IslandModel.BURNER_Y + 0.03f + fl * 0.8f, 0f)
        Matrix.scaleM(hudF, 0, 0.024f + 0.012f * burn, fl, 0.024f + 0.012f * burn)
        drawLit(pl, m.lamp, hudF, 0f, t, 1.6f + 1.4f * burn)
        // lueur (additive)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glDepthMask(false)
        ps.use()
        GLES20.glUniformMatrix4fv(ps.u("uVP"), 1, false, hudVP, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texSprite)
        GLES20.glDisableVertexAttribArray(3)
        fv[0] = 0f; fv[1] = IslandModel.BURNER_Y + 0.05f + fl; fv[2] = 0f; fv[3] = 1f
        Matrix.multiplyMV(fo, 0, hudM, 0, fv, 0)
        val gs = 0.07f + 0.13f * burn
        val gk = (0.35f + 0.65f * burn) * appear
        sprites.quad(fo[0], fo[1], fo[2] + 0.2f, gs, 0f, 0f, 0f, gs, 0f, 0, 1f * gk, 0.6f * gk, 0.25f * gk, 0f)
        if (burn > 0.02f) {
            val g2 = 0.28f * burn
            sprites.quad(fo[0], fo[1] + 0.12f, fo[2] + 0.3f, g2, 0f, 0f, 0f, g2 * 1.1f, 0f, 0, 0.35f * burn, 0.18f * burn, 0.06f * burn, 0f)
        }
        sprites.flush(gen)
        GLES20.glEnableVertexAttribArray(3)
    }

    // ------------------------------------------------------------------ la saison et les petites fêtes (voir Seasons)
    private var look = Look(null, null)
    private val PARTY = arrayOf(floatArrayOf(1f, 0.42f, 0.6f), floatArrayOf(0.35f, 0.72f, 0.98f), floatArrayOf(1f, 0.8f, 0.22f), floatArrayOf(0.42f, 0.82f, 0.42f), floatArrayOf(0.72f, 0.52f, 1f))
    private val LEAVES = arrayOf(floatArrayOf(0.93f, 0.45f, 0.2f), floatArrayOf(0.97f, 0.68f, 0.2f), floatArrayOf(0.84f, 0.28f, 0.2f), floatArrayOf(0.98f, 0.8f, 0.32f))
    private val PETAL = arrayOf(floatArrayOf(1f, 0.74f, 0.85f), floatArrayOf(1f, 0.9f, 0.95f))

    /** Le décor fixe prend les couleurs de la saison (jamais les personnages, les jouets ni le jardin ratissé). */
    internal fun seasoned(p: GProg, on: Boolean) {
        val s = if (on) look.season else null
        GLES20.glUniform4f(p.u("uSeas"), if (s == Season.SPRING) 1f else 0f, if (s == Season.AUTUMN) 1f else 0f, if (s == Season.WINTER) 1f else 0f, if (s == null || s == Season.SUMMER) 0f else 1f)
    }

    private fun fallX(i: Int, t: Float, sp: Float) = EastWorld.X * sync.trip - 6.5f + ((hash01(i, 31) * 13f + t * 0.22f * sp + 0.35f * sin(t * 0.9f * sp + i)) % 13f + 13f) % 13f
    private fun fallZ(i: Int, t: Float, sp: Float) = -7f + 15f * hash01(i, 32) + 0.3f * cos(t * 0.8f * sp + i * 1.7f)
    private fun fallY(i: Int, t: Float, v: Float) = 5.2f - ((hash01(i, 33) * 5.4f + t * v) % 5.4f)

    /** Feuilles ou pétales portés par le vent ; ampoules enroulées autour des palmiers et des arbres. */
    private fun seasonThings(p: GProg, m: IslandModel, t: Float) {
        val s = look.season
        if (s == Season.AUTUMN || s == Season.SPRING) {
            val spring = s == Season.SPRING
            for (i in 0 until 16) {
                val sp = 0.75f + 0.5f * hash01(i, 34); val y = fallY(i, t, (if (spring) 0.34f else 0.46f) * sp)
                if (y < 0.08f) continue
                Matrix.setIdentityM(m0, 0); Matrix.translateM(m0, 0, fallX(i, t, sp), y, fallZ(i, t, sp))
                Matrix.rotateM(m0, 0, t * 70f * sp + i * 40f, 0f, 1f, 0f); Matrix.rotateM(m0, 0, 45f * sin(t * 2.2f * sp + i), 1f, 0f, 0.3f)
                val k = (if (spring) 0.95f else 1.5f) * min(1f, (y - 0.08f) * 4f); Matrix.scaleM(m0, 0, k, k, k)
                paint(p, if (spring) PETAL[i % 2] else LEAVES[i % 4]); drawLit(p, m.leaf, m0, 0f, t)
            }
        }
        if (look.lights && mainSeen) for (i in 0 until BULBS) {
            bulb(i); Matrix.setIdentityM(m0, 0); Matrix.translateM(m0, 0, p3[0], p3[1], p3[2]); Matrix.scaleM(m0, 0, 0.05f, 0.06f, 0.05f)
            paint(p, PARTY[i % PARTY.size]); drawLit(p, m.bead, m0, 0f, t, 0.5f + 0.9f * blink(i, t))
        }
        GLES20.glUniform3f(p.u("uPaint"), 1f, 1f, 1f)
    }
    private fun blink(i: Int, t: Float) = 0.5f + 0.5f * sin(t * 2.1f + i * 2.3f)
    /** Place de l'ampoule [i] (dans p3) : en spirale le long des palmiers, puis en couronne sur les arbres ronds. */
    private fun bulb(i: Int) {
        val np = NP * 7
        if (i < np) {
            val q = IslandFun.PALMS[i / 7]; val u = (i % 7 + 0.7f) / 7.4f; val a = u * 11f + i / 7; val r = 0.13f - 0.04f * u
            p3[0] = q[0] + q[3] * u * u * q[2] + cos(a) * r; p3[1] = IslandFun.palmBaseY(i / 7) + u * q[2] * 0.93f; p3[2] = q[1] + q[4] * u * u * q[2] + sin(a) * r
        } else {
            val k = i - np; val q = IslandFun.TREES[k / 9]; val u = (k % 9 + 0.5f) / 9f; val a = u * 12.5f; val c = cos((u - 0.45f) * 2.3f)
            p3[0] = q[0] + cos(a) * q[2] * 1.02f * c; p3[1] = IslandWorld.height(q[0], q[1]) + q[2] * (0.45f + 1.35f * u); p3[2] = q[1] + sin(a) * q[2] * 1.02f * c
        }
    }
    private val BULBS = IslandFun.PALMS.size * 7 + IslandFun.TREES.size * 9

    /** Flocons, halos des guirlandes, citrouilles allumées la nuit, et feux d'artifice de la nouvelle année. */
    private fun seasonLights(t: Float) {
        val r = cam.right; val u = cam.up
        if (look.snowy) for (i in 0 until 90) {
            val sp = 0.75f + 0.5f * hash01(i, 34); val y = fallY(i, t, 0.42f * sp); if (y < 0.02f) continue
            val s = 0.055f + 0.05f * hash01(i, 35); val a = min(1f, y * 3f) * 0.95f
            sprites.quad(fallX(i, t, sp), y, fallZ(i, t, sp), r[0] * s, r[1] * s, r[2] * s, u[0] * s, u[1] * s, u[2] * s, 0, a, a, a, a)
        }
        if (look.lights && mainSeen) for (i in 0 until BULBS) {
            bulb(i); val c = PARTY[i % PARTY.size]; val f = (0.3f + 0.45f * day.lamp) * (0.35f + 0.65f * blink(i, t))
            glow(p3[0], p3[1], p3[2], 0.17f + 0.09f * day.lamp, c[0] * f, c[1] * f, c[2] * f)
        }
        if (look.party == Feast.PUMPKINS && mainSeen && day.lamp > 0.02f) for (i in IslandFun.TAP_PEBBLES.indices) {
            val pk = IslandFun.PEBBLES[IslandFun.TAP_PEBBLES[i]]; val x = IslandWorld.wx(pk[0]); val z = IslandWorld.wz(pk[1]); val f = day.lamp * (0.62f + 0.12f * sin(t * 7f + i * 2f))
            glow(x, IslandWorld.height(x, z) + 0.16f, z, 0.42f, f, f * 0.52f, f * 0.14f)
        }
        if (look.party == Feast.NEW_YEAR && t > nextFire) {
            nextFire = t + 1.1f + 1.6f * rnd(); val c = PARTY[(rnd() * 4.99f).toInt()]
            val x = EastWorld.X * sync.trip - 3.4f + 6.8f * rnd(); val y = 2.6f + 1.2f * rnd(); val z = -4.5f + 6f * rnd()
            for (k in 0 until 26) { val a = k * 0.2417f; val v = if (k % 2 == 0) 2.6f else 1.5f; emit(x, y, z, r[0] * cos(a) * v + u[0] * sin(a) * v, r[1] * cos(a) * v + u[1] * sin(a) * v + 0.3f, r[2] * cos(a) * v + u[2] * sin(a) * v, 0.9f + 0.4f * rnd(), 0.15f, c[0], c[1], c[2], if (k % 2 == 0) 0 else 1) }
        }
    }
    private var nextFire = 2f

    // ------------------------------------------------------------------ l'heure qu'il est (voir IslandDay)
    private fun day3(p: GProg, name: String, k: Int) = GLES20.glUniform3f(p.u(name), day[k], day[k + 1], day[k + 2])

    private val lampP = FloatArray(LAMPS * 4); private val lampC = FloatArray(LAMPS * 3)
    private var lampN = 0
    internal fun lamp(x: Float, y: Float, z: Float, reach: Float, r: Float, g: Float, b: Float) {
        val i = lampN++; val o = i * 4; val c = i * 3
        lampP[o] = x; lampP[o + 1] = y; lampP[o + 2] = z; lampP[o + 3] = reach; lampC[c] = r; lampC[c + 1] = g; lampC[c + 2] = b
    }
    private val lhY = IslandWorld.ISLETS[0].h - 0.02f + 2.15f + 0.22f
    private val towerY = IslandWorld.height(IslandModel.TOWER_X, IslandModel.TOWER_Z) + 1.4f

    /** Lampes qui éclairent vraiment le décor autour d'elles, et angle du phare. */
    private fun nightLights(t: Float) {
        beamA = t * 1.15f
        if (day.lamp <= 0f) return
        lampN = 0
        val es = isle().let { if (it > 0) docks[it - 1].scene else null }
        if (es != null) { es.lamps(this, t); while (lampN < LAMPS) lamp(0f, -99f, 0f, 0.01f, 0f, 0f, 0f); return }
        lamp(IslandModel.TOWER_X, towerY, IslandModel.TOWER_Z, 2.7f, 3.0f, 1.9f, 0.85f)
        lamp(IslandWorld.HILL_X, IslandModel.DOME_Y + 0.45f, IslandWorld.HILL_Z + 0.35f, 2.4f, 2.8f, 1.75f, 0.8f)
        lamp(IslandWorld.LH_X, lhY, IslandWorld.LH_Z, 3.6f, 2.6f, 1.75f, 0.85f)
        lamp(IslandModel.PIER_L[0], 0.85f, IslandModel.PIER_L[1], 1.9f, 2.3f, 1.4f, 0.58f)
        lamp(IslandModel.PIER_L[2], 0.85f, IslandModel.PIER_L[3], 1.9f, 2.3f, 1.4f, 0.58f)
        lamp(IslandWorld.LAG_X, IslandWorld.LAGOON_Y + 0.35f, IslandWorld.LAG_Z, 2.4f, 0.15f, 1.0f, 1.15f)
        // phares des voitures de tête
        for (k in 0..1) {
            val q = k * 2
            lamp(carX[q] + carTx[q] * 0.75f, IslandWorld.ROAD_Y + 0.3f, carZ[q] + carTz[q] * 0.75f, 0.95f, 2.0f, 1.75f, 1.2f)
        }
    }

    /** À mi-chemin entre deux îles, les lampes de l'une s'éteignent et celles de l'autre s'allument. */
    private fun lampFade(): Float { val u = max(0f, sync.trip); return min(1f, abs(u - floor(u) - 0.5f) * 5f) }

    private val moonAt = FloatArray(2); private val moonTo = FloatArray(2)

    /** Étoiles et lune qui se reflètent dans la mer (elles restent à leur place à l'écran), lampes et phare sur l'eau. */
    private fun nightWater(p: GProg) {
        GLES20.glUniform1f(p.u("uStar"), day.stars)
        GLES20.glUniform1f(p.u("uLampK"), day.lamp * lampFade())
        if (day.lamp > 0f) {
            GLES20.glUniform4fv(p.u("uLamp[0]"), 3, lampP, 2 * 4); GLES20.glUniform3fv(p.u("uLampC[0]"), 3, lampC, 2 * 3)
            GLES20.glUniform4f(p.u("uBeam"), IslandWorld.LH_X, IslandWorld.LH_Z, cos(beamA), sin(beamA))
        }
        var rad = 0f
        if (day.moon > 0.01f) {
            // en pleine mer : à droite de l'île (paysage), à gauche de la montgolfière (portrait)
            val r = min(w, h) * (if (sync.landscape) 0.08f else 0.07f)
            val sx = w * (if (sync.landscape) 0.85f else 0.32f)
            val sy = if (sync.landscape) h * 0.32f else min(h * (1f - sync.reserve * 0.42f), h - 1.2f * r)
            if (cam.rayToPlane(sx, sy, w.toFloat(), h.toFloat(), 0f, moonAt) && cam.rayToPlane(sx + r, sy, w.toFloat(), h.toFloat(), 0f, moonTo)) {
                val dx = moonTo[0] - moonAt[0]; val dz = moonTo[1] - moonAt[1]
                rad = sqrt(dx * dx + dz * dz)
                val ex = cam.ex - moonAt[0]; val ez = cam.ez - moonAt[1]
                val sinEl = cam.ey / sqrt(ex * ex + cam.ey * cam.ey + ez * ez)
                GLES20.glUniform4f(p.u("uMoon"), moonAt[0], moonAt[1], rad, day.moon)
                GLES20.glUniform3f(p.u("uMoonA"), dx / rad, dz / rad, sinEl)
            }
        }
        if (rad == 0f) GLES20.glUniform4f(p.u("uMoon"), 0f, 0f, 1f, 0f)
    }

    /** Petit halo tourné vers la caméra (additif). */
    internal fun glow(x: Float, y: Float, z: Float, s: Float, r: Float, g: Float, b: Float, cell: Int = 0) {
        val a = cam.right; val u = cam.up
        sprites.quad(x, y, z, a[0] * s, a[1] * s, a[2] * s, u[0] * s, u[1] * s, u[2] * s, cell, r, g, b, 0f)
    }

    /** La nuit : halos des vitres et des lanternes, balisage de la piste, phares des voitures, feux de l'avion. */
    private fun nightGlows(t: Float) {
        val k = day.lamp
        glow(IslandModel.TOWER_X, towerY, IslandModel.TOWER_Z, 0.75f, 0.55f * k, 0.36f * k, 0.15f * k)
        glow(IslandWorld.HILL_X, IslandModel.DOME_Y + 0.35f, IslandWorld.HILL_Z + 0.5f, 0.95f, 0.36f * k, 0.23f * k, 0.09f * k)
        for (q in IslandModel.LH_WIN) glow(q[0], q[1], q[2], 0.26f, 0.5f * k, 0.31f * k, 0.11f * k)
        for ((i, q) in IslandModel.CAPS.withIndex()) {
            val f = k * (0.9f + 0.1f * sin(t * 3.1f + i * 1.9f))
            glow(q[0], q[1] + 0.02f, q[2], 0.3f, 0.75f * f, 0.46f * f, 0.17f * f)
        }
        // piste : une lumière court le long des bords, verte à l'entrée, rouge au bout
        val n = 9
        for (i in 0 until n) {
            val along = 0.2f + (IslandWorld.RW_LEN - 0.4f) * i / (n - 1)
            val run = (t * 0.45f - i / n.toFloat()); val wave = (1f - (run - kotlin.math.floor(run))).pow(5f)
            val f = k * (0.6f + 0.6f * wave); val s = 0.1f + 0.05f * wave
            for (side in -1..1 step 2) {
                val x = IslandWorld.rwX(along, side * (IslandWorld.RW_HW - 0.02f)); val z = IslandWorld.rwZ(along, side * (IslandWorld.RW_HW - 0.02f))
                when (i) {
                    0 -> glow(x, GRASS + 0.1f, z, s, 0.25f * f, 1f * f, 0.45f * f)
                    n - 1 -> glow(x, GRASS + 0.1f, z, s, 1f * f, 0.3f * f, 0.22f * f)
                    else -> glow(x, GRASS + 0.1f, z, s, 1f * f, 0.86f * f, 0.55f * f)
                }
            }
        }
        for (c in 0 until 4) {
            val tx = carTx[c]; val tz = carTz[c]; val hl = 0.55f; val y = IslandWorld.ROAD_Y + 0.05f
            for (side in -1..1 step 2) {
                val ox = carX[c] - tz * 0.085f * side; val oz = carZ[c] + tx * 0.085f * side
                sprites.quad(ox + tx * (0.3f + hl), y, oz + tz * (0.3f + hl), tx * hl, 0f, tz * hl, -tz * 0.17f, 0f, tx * 0.17f, 3, 0.55f * k, 0.5f * k, 0.36f * k, 0f)
                glow(ox + tx * 0.32f, y + 0.09f, oz + tz * 0.32f, 0.09f, 0.9f * k, 0.82f * k, 0.6f * k)
                glow(ox - tx * 0.31f, y + 0.1f, oz - tz * 0.31f, 0.07f, 0.85f * k, 0.12f * k, 0.08f * k)
            }
        }
        val wing = 0.5f * IslandModel.PLANE_S; val py = planeY + 0.2f * IslandModel.PLANE_S
        glow(planeX - planeTz * wing, py, planeZ + planeTx * wing, 0.13f, 0.2f * k, 1f * k, 0.4f * k)
        glow(planeX + planeTz * wing, py, planeZ - planeTx * wing, 0.13f, 1f * k, 0.22f * k, 0.18f * k)
        if (t % 1.6f < 0.12f) glow(planeX, py + 0.2f, planeZ, 0.4f, k, k, k, 1)
    }

    /** Lucioles : elles flânent au ras de l'herbe et des buissons, chacune s'allume et s'éteint à son rythme. */
    private fun fireflies(t: Float) {
        val k = day.flies
        for (i in 0 until FLIES) {
            val a = hash01(i, 5) * 6.2832f; val home = i % 4
            val d = 0.25f + hash01(i, 6) * (if (home == 0) 1.5f else 1.0f)
            val cx = when (home) { 0 -> IslandWorld.ZEN_X; 1 -> -1.05f; 2 -> 0.9f; else -> IslandWorld.LAG_X }
            val cz = when (home) { 0 -> IslandWorld.ZEN_Z; 1 -> 0.9f; 2 -> 4.2f; else -> IslandWorld.LAG_Z }
            val x = cx + cos(a) * d + 0.32f * sin(t * 0.37f + i) + 0.12f * sin(t * 1.1f + i * 2.1f)
            val z = cz + sin(a) * d + 0.28f * cos(t * 0.31f + i * 1.7f)
            val y = max(IslandWorld.height(x, z), 0.1f) + 0.34f + 0.2f * sin(t * 0.6f + i * 2.7f) + 0.05f * sin(t * 2.3f + i)
            val b = sin(t * (0.9f + 0.5f * hash01(i, 8)) + i * 2.4f).coerceAtLeast(0f); val f = b * b * k
            if (f < 0.02f) continue
            glow(x, y, z, 0.24f, 0.42f * f, 0.5f * f, 0.12f * f)
            glow(x, y, z, 0.07f, 1f * f, 1f * f, 0.6f * f)
        }
    }

    /** Brume du matin : longues nappes qui glissent au ras de l'eau et des pelouses, puis fondent avec le soleil. */
    private fun mist(t: Float) {
        val k = day.mist
        for (i in 0 until 24) {
            val a = i / 24f * 6.2832f + 0.3f * sin(t * 0.05f + i)
            val far = if (i % 3 == 0) 2.6f else IslandWorld.outline(a) + 0.35f
            val x = IslandWorld.CX + cos(a) * far + 0.5f * sin(t * 0.13f + i * 1.3f); val z = IslandWorld.CZ + sin(a) * far
            val y = (if (i % 3 == 0) 0.85f else 0.45f) + 0.2f * hash01(i, 11)
            val s = 1.3f + 0.9f * hash01(i, 12); val th = 0.3f + 0.16f * hash01(i, 13)
            val f = k * (0.62f + 0.2f * sin(t * 0.21f + i * 2.2f))
            val r = cam.right; val u = cam.up
            sprites.quad(x, y, z, r[0] * s, r[1] * s, r[2] * s, u[0] * th, u[1] * th, u[2] * th, 0, 1f * f, 0.95f * f, 0.9f * f, f)
        }
    }

    /** Au lever du jour, une petite bande d'oiseaux en V traverse le ciel de l'île. */
    private fun morningBirds(p: GProg, m: IslandModel, t: Float) {
        val u = (t % 24f) / 15f
        if (u > 1f) return
        for (k in 0 until 5) {
            val row = (k + 1) / 2; val side = if (k % 2 == 0) 1f else -1f
            val x = -9f + 18f * u - row * 0.62f; val z = 1.6f - 3.2f * u + side * row * 0.5f
            val y = 3.3f + 0.12f * sin(t * 1.3f + k)
            val s = 0.95f * min(1f, day.mist * 3f)
            val flap = 30f * sin(t * 8f + k * 0.9f) + 6f
            Matrix.setIdentityM(m0, 0); Matrix.translateM(m0, 0, x, y, z)
            Matrix.rotateM(m0, 0, alignDeg(18f, -3.2f), 0f, 1f, 0f); Matrix.scaleM(m0, 0, s, s, s)
            drawLit(p, m.gullBody, m0, 0f, t)
            Matrix.rotateM(m1, 0, m0, 0, -flap, 1f, 0f, 0f); drawLit(p, m.gullWing, m1, 0f, t)
            Matrix.scaleM(m2, 0, m0, 0, 1f, 1f, -1f); Matrix.rotateM(m2, 0, -flap, 1f, 0f, 0f); drawLit(p, m.gullWing, m2, 0f, t)
        }
    }

    // ------------------------------------------------------------------ shaders
    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
        val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) { Log.e(IslandModel.TAG, "shader compile failed: " + GLES20.glGetShaderInfoLog(s)); GLES20.glDeleteShader(s); return 0 }
        return s
    }
    private fun link(vs: String, fs: String): GProg? {
        val v = compile(GLES20.GL_VERTEX_SHADER, vs); val f = compile(GLES20.GL_FRAGMENT_SHADER, fs)
        if (v == 0 || f == 0) return null
        val p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, v); GLES20.glAttachShader(p, f)
        GLES20.glBindAttribLocation(p, 0, "aPos"); GLES20.glBindAttribLocation(p, 1, "aNrm")
        GLES20.glBindAttribLocation(p, 2, "aCol"); GLES20.glBindAttribLocation(p, 3, "aExt")
        GLES20.glBindAttribLocation(p, 1, "aUV")
        GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        GLES20.glDeleteShader(v); GLES20.glDeleteShader(f)
        if (ok[0] == 0) { Log.e(IslandModel.TAG, "program link failed: " + GLES20.glGetProgramInfoLog(p)); GLES20.glDeleteProgram(p); return null }
        return GProg(p)
    }
}

// (lumières de la scène : voir IslandDay)
/** Lampes qui éclairent le décor la nuit (même nombre dans LIT_VS), lucioles. */
private const val LAMPS = 8
private const val FLIES = 28

private const val PREC = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
"""

private const val LIT_VS = """
uniform mat4 uVP; uniform mat4 uModel; uniform vec3 uWind;
uniform vec4 uLamp[8]; uniform vec3 uLampC[8]; uniform float uLampK; uniform vec4 uBeam;
varying vec3 vLamp;
attribute vec3 aPos; attribute vec3 aNrm; attribute vec4 aCol; attribute vec4 aExt;
varying vec3 vWp; varying vec3 vN; varying vec4 vCol; varying vec4 vExt;
void main() {
    vec4 w = uModel * vec4(aPos, 1.0);
    float s = aExt.y * uWind.y;
    if (s > 0.0) {
        float ph = uWind.x * 1.3 + w.x * 0.55 + w.z * 0.4;
        w.xyz += vec3(sin(ph) * 0.05 + sin(ph * 2.7 + 1.3) * 0.018, sin(ph * 1.9) * 0.012, sin(ph * 0.83 + 2.0) * 0.035) * s;
    }
    vWp = w.xyz;
    vN = mat3(uModel) * aNrm;
    vCol = aCol; vExt = aExt;
    vLamp = vec3(0.0);
    if (uLampK > 0.0) {
        vec3 nn = normalize(vN);
        for (int i = 0; i < 8; i++) {
            vec3 d = uLamp[i].xyz - w.xyz;
            float a = max(1.0 - dot(d, d) / (uLamp[i].w * uLamp[i].w), 0.0);
            vLamp += uLampC[i] * a * a * max(dot(nn, d) / (length(d) + 0.001) * 0.85 + 0.15, 0.0);
        }
        vec2 b = w.xz - uBeam.xy;
        float l = length(b) + 0.001;
        float c = dot(b, uBeam.zw) / l;
        float f = smoothstep(0.975, 0.999, c) + 0.5 * smoothstep(0.975, 0.999, -c);
        vLamp += vec3(1.0, 0.88, 0.6) * f * 0.75 * smoothstep(0.5, 1.5, l) * (1.0 - smoothstep(4.0, 12.0, l));
        vLamp *= uLampK;
    }
    gl_Position = uVP * w;
}
"""

/** Pâte à modeler : grain de surface (relief du bruit), ratissage du jardin zen, lumière chaude + ciel, ombres cuites, nuages. */
private const val LIT_FS = """
uniform vec3 uKey; uniform vec3 uKeyCol; uniform vec3 uSky; uniform vec3 uGnd; uniform vec3 uEye;
uniform sampler2D uNoise; uniform vec3 uCloud; uniform vec4 uMat; uniform vec3 uPaint; uniform vec4 uGarden; uniform float uExpo; uniform vec4 uWin; uniform vec3 uMist; uniform vec4 uSeas;
varying vec3 vWp; varying vec3 vN; varying vec4 vCol; varying vec4 vExt; varying vec3 vLamp;
void main() {
    vec3 n = normalize(vN);
    if (!gl_FrontFacing) n = -n;
    vec3 alb = vCol.rgb;
    if (vExt.w > 0.5) alb *= uPaint;
    float fz = vExt.x;
    if (fz > 0.01) {
        vec2 q = vWp.xz * 2.1 + vec2(vWp.y * 0.9, -vWp.y * 0.7);
        vec3 t1 = texture2D(uNoise, q).rgb;
        vec3 t2 = texture2D(uNoise, q * 2.3 + 0.37).rgb;
        vec2 g = (t1.rg - 0.5) + (t2.rg - 0.5) * 0.7;
        n = normalize(n + vec3(g.x, 0.0, g.y) * 0.85 * fz);
        alb *= 1.0 + (t1.b - 0.5) * 0.2 * min(fz, 1.0);
    }
    if (uGarden.w > 0.5) {
        vec2 dd = vWp.xz - uGarden.xy;
        float d = length(dd);
        float k = (1.0 - smoothstep(uGarden.z - 0.1, uGarden.z, d)) * smoothstep(0.34, 0.46, d);
        float ph = d * 78.0;
        vec2 dir = dd / max(d, 0.001);
        n = normalize(n + vec3(dir.x, 0.0, dir.y) * cos(ph) * 0.6 * k);
        alb *= 1.0 - 0.07 * k * (0.5 - 0.5 * sin(ph));
    }
    if (uSeas.w > 0.5) {   // la saison : seuls les verts changent, et la neige se pose sur ce qui regarde le ciel
        float gr = clamp((min(alb.g - alb.r + 0.05, alb.g - alb.b) - 0.04) * 9.0, 0.0, 1.0);
        float sn = texture2D(uNoise, vWp.xz * 0.23 + vWp.y * 0.13).b;
        float hi = smoothstep(0.60, 0.84, vWp.y);
        if (uSeas.y > 0.5) {
            vec3 au = mix(vec3(0.84, 0.38, 0.18), vec3(0.98, 0.74, 0.28), clamp(alb.r * 1.7 - 0.45 + (sn - 0.5) * 2.2, 0.0, 1.0));
            alb = mix(alb, au * (0.62 + 0.5 * alb.g), gr * mix(0.8, 1.0, hi));
        } else if (uSeas.x > 0.5) {
            alb = mix(alb, alb * vec3(0.98, 1.06, 0.86), gr);
            alb = mix(alb, vec3(1.0, 0.74, 0.85), gr * hi * step(0.03, vExt.y) * smoothstep(0.40, 0.56, sn) * 0.92);
        } else {
            float up = smoothstep(0.30, 0.72, n.y + (sn - 0.5) * 0.5);
            float wh = max(gr * mix(0.93, up, hi), up * max(hi, 0.3 * step(0.75, alb.r)));
            alb = mix(alb, vec3(0.94, 0.965, 1.0), wh * smoothstep(0.02, 0.1, vWp.y));
        }
    }
    alb *= alb;
    float sh = vExt.z;
    float cl = texture2D(uNoise, vWp.xz * 0.045 + uCloud.xy).b;
    float cs = 1.0 - uCloud.z * smoothstep(0.5, 0.68, cl);
    vec3 v = normalize(uEye - vWp);
    float ndl = dot(n, uKey);
    float dif = clamp((ndl + 0.2) / 1.2, 0.0, 1.0);
    vec3 hemi = mix(uGnd, uSky, n.y * 0.5 + 0.5);
    float ao = vCol.a;
    float gl = uMat.x * (1.0 - 0.7 * min(fz, 1.0));
    float sp = pow(max(dot(n, normalize(uKey + v)), 0.0), gl) * uMat.y * (1.0 - 0.85 * min(fz, 1.0));
    float fr = 1.0 - max(dot(n, v), 0.0); fr = fr * fr * fr;
    vec3 c = alb * (uKeyCol * dif * sh * cs + hemi * ao) + uKeyCol * sp * sh * cs + uSky * fr * uMat.z * ao;
    c += alb * (uMat.w + vLamp * (0.35 + 0.65 * ao));
    if (vExt.w < -0.5) c = mix(c, uWin.rgb * (0.8 + 0.2 * max(dot(n, v), 0.0)), uWin.a);   // vitre éclairée
    c = sqrt(1.0 - exp(-c * uExpo));
    if (uMist.z > 0.01) {   // brume du matin : une nappe basse qui dérive, les toits et les arbres en sortent
        float ms = texture2D(uNoise, vWp.xz * 0.055 + uMist.xy).b;
        c = mix(c, vec3(1.0, 0.965, 0.92), smoothstep(0.36, 0.72, ms) * (1.0 - smoothstep(0.35, 1.5, vWp.y)) * 0.72 * uMist.z);
    }
    gl_FragColor = vec4(c, 1.0);
}
"""

private const val WATER_VS = """
uniform mat4 uVP; uniform mat4 uModel;
attribute vec3 aPos;
varying vec3 vWp;
void main() { vec4 w = uModel * vec4(aPos, 1.0); vWp = w.xyz; gl_Position = uVP * w; }
"""

/** Mer et lagon : couleur selon la profondeur (relief du sol), sable visible au bord, caustiques, écume, ronds du bateau, reflets. */
private const val WATER_FS = """
uniform sampler2D uNoise; uniform sampler2D uHeight; uniform vec4 uHMap; uniform float uLevel; uniform float uTime;
uniform vec3 uEye; uniform vec3 uKey; uniform vec3 uSky; uniform vec3 uCloud; uniform vec4 uBoat; uniform float uLagoon; uniform float uExpo;
uniform vec3 uTint; uniform vec3 uGlint; uniform vec3 uFoam; uniform float uStar; uniform vec4 uMoon; uniform vec3 uMoonA;
uniform vec4 uLamp[3]; uniform vec3 uLampC[3]; uniform float uLampK; uniform vec4 uBeam; uniform vec3 uMist; uniform float uWonder;
varying vec3 vWp;
void main() {
    vec2 p = vWp.xz;
    vec2 hu = (p - uHMap.xy) * uHMap.zw;
    vec4 hm = texture2D(uHeight, hu);
    float g = (hm.r + hm.g / 255.0) * 2.0 - 1.0;
    float edge = min(min(hu.x, 1.0 - hu.x), min(hu.y, 1.0 - hu.y));
    g = mix(-1.0, g, smoothstep(0.0, 0.06, edge));
    float depth = uLevel - g;
    vec2 w1 = texture2D(uNoise, p * 0.11 + uTime * vec2(0.011, 0.007)).rg;
    vec2 w2 = texture2D(uNoise, p * 0.23 + uTime * vec2(-0.009, 0.012)).rg;
    vec2 sl = w1 + w2 - 1.0;
    vec3 n = normalize(vec3(sl.x * 0.25, 1.0, sl.y * 0.25));
    vec3 shallow = mix(vec3(0.56, 0.91, 0.86), vec3(0.55, 0.95, 0.95), uLagoon);
    vec3 mid = mix(vec3(0.30, 0.79, 0.80), vec3(0.24, 0.82, 0.88), uLagoon);
    vec3 deep = mix(vec3(0.18, 0.62, 0.72), vec3(0.17, 0.70, 0.82), uLagoon);
    vec3 bed = vec3(0.93, 0.85, 0.66);
    // vers l'île aux merveilles, la mer passe du turquoise au bleu profond, et le sable à la perle
    float wo = smoothstep(uWonder - 6.0, uWonder + 2.5, p.x);
    shallow = mix(shallow, vec3(0.66, 0.90, 0.97), wo); mid = mix(mid, vec3(0.36, 0.67, 0.90), wo); deep = mix(deep, vec3(0.25, 0.44, 0.75), wo); bed = mix(bed, vec3(0.88, 0.84, 0.93), wo);
    float d1 = smoothstep(0.0, 0.45, depth);
    float d2 = smoothstep(0.4, 1.4, depth);
    vec3 col = mix(shallow, mid, d1);
    col = mix(col, deep, d2);
    col = mix(bed, col, smoothstep(0.0, 0.1, depth) * 0.75 + 0.25);
    vec2 cp = p * 0.42 + sl * 0.06;
    float ca = texture2D(uNoise, cp + uTime * vec2(0.013, 0.008)).a;
    float cb = texture2D(uNoise, cp * 1.13 + vec2(0.37, 0.71) - uTime * vec2(0.010, 0.014)).a;
    col += vec3(0.8, 1.0, 1.0) * min(ca, cb) * (1.0 - d2) * 0.5;
    col *= col * uTint;
    float cl = texture2D(uNoise, p * 0.045 + uCloud.xy).b;
    col *= 1.0 - uCloud.z * 0.7 * smoothstep(0.5, 0.68, cl);
    vec3 v = normalize(uEye - vWp);
    float fr = 0.02 + 0.98 * pow(1.0 - max(dot(n, v), 0.0), 5.0);
    col = mix(col, uSky * 1.4, fr * 0.6);
    vec3 r = reflect(-v, n);
    // éclats de soleil ; vers l'île aux merveilles, de petites lueurs rondes et douces, bien plus rares
    float gl = wo < 0.99 ? pow(max(dot(r, uKey), 0.0), 220.0) * (1.0 - wo) : 0.0;
    if (wo > 0.01) {
        float lobe = pow(max(dot(reflect(-v, normalize(vec3(sl.x * 0.07, 1.0, sl.y * 0.07))), uKey), 0.0), 26.0);
        vec2 gq = p * vec2(1.7, 2.1) + sl * 0.8;
        vec2 gc = floor(gq);
        float gh = fract(sin(dot(gc, vec2(12.9898, 78.233))) * 437.585);
        float gd = length((gq - gc - 0.3 - 0.4 * vec2(fract(gh * 91.7), fract(gh * 37.3))) * vec2(0.75, 1.25));
        gl += wo * lobe * (0.012 + 0.10 * smoothstep(0.2, 0.0, gd) * step(0.5, gh) * max(sin(uTime * (0.5 + fract(gh * 53.0)) + gh * 40.0), 0.0));
    }
    col += uGlint * gl;
    if (uStar > 0.01) {
        // étoiles : le ciel, vu dans la mer calme
        vec3 rs = reflect(-v, normalize(vec3(sl.x * 0.03, 1.0, sl.y * 0.03)));
        vec2 q = rs.xz / max(rs.y, 0.2) * 34.0;
        vec2 c0 = floor(q);
        float h1 = fract(sin(dot(c0, vec2(12.9898, 78.233))) * 437.585);
        vec2 o = 0.25 + 0.5 * vec2(fract(h1 * 91.7), fract(h1 * 37.3));
        float st = smoothstep(0.05 + 0.07 * fract(h1 * 17.0), 0.0, length(q - c0 - o)) * step(0.55, h1);
        col += vec3(0.85, 0.93, 1.0) * st * (0.55 + 0.45 * sin(uTime * (0.8 + 2.0 * fract(h1 * 53.0)) + h1 * 40.0)) * uStar * d2;
    }
    if (uMoon.w > 0.01 && uLagoon < 0.5) {
        float open = smoothstep(0.03, 0.25, depth);
        vec2 dm = p - uMoon.xy + sl * uMoon.z * 0.32;
        vec2 lm = vec2(dot(dm, uMoonA.xy), dot(dm, vec2(-uMoonA.y, uMoonA.x)) * uMoonA.z) / uMoon.z;
        float dd = length(lm);
        float disc = 1.0 - smoothstep(0.93, 1.03, dd);
        float spots = texture2D(uNoise, lm * 0.16 + 0.3).b;
        col = mix(col, vec3(0.95, 0.92, 0.80) * (1.25 - 0.75 * smoothstep(0.45, 0.7, spots)), disc * 0.9 * uMoon.w * open);
        col += vec3(0.16, 0.20, 0.30) * exp(-max(dd - 1.0, 0.0) * 1.7) * (1.0 - disc) * uMoon.w * open;
    }
    if (uLampK > 0.01) {
        float wv = 0.75 + 0.7 * smoothstep(-0.45, 0.6, sl.y + sl.x * 0.5);
        // le lagon luit doucement par en dessous
        col += vec3(0.01, 0.17, 0.20) * uLagoon * (0.45 + 1.6 * min(ca, cb)) * smoothstep(0.0, 0.35, depth) * uLampK;
        for (int i = 0; i < 3; i++) {
            // traînée dorée de la lampe dans les vagues, et un peu de lumière à son pied
            vec3 dl = uLamp[i].xyz - vWp;
            float dd = dot(dl, dl); float reach = uLamp[i].w * uLamp[i].w;
            float sp = pow(max(dot(r, dl) / sqrt(dd), 0.0), 18.0) * exp(-dd / (reach * 1.6));
            col += uLampC[i] * vec3(1.0, 0.72, 0.45) * (sp * 0.42 + 0.035 * exp(-dd / (reach * 0.35))) * uLampK;
        }
        vec2 bb = p - uBeam.xy;
        float bl = length(bb) + 0.001;
        float bc = dot(bb, uBeam.zw) / bl;
        float bf = smoothstep(0.975, 0.999, bc) + 0.5 * smoothstep(0.975, 0.999, -bc);
        col += vec3(1.0, 0.74, 0.36) * bf * wv * 0.11 * smoothstep(0.5, 1.5, bl) * (1.0 - smoothstep(4.0, 12.0, bl)) * uLampK;
    }
    float nz = texture2D(uNoise, p * 0.7 + uTime * vec2(0.02, -0.015)).b;
    float shore = 1.0 - smoothstep(0.0, 0.03 + 0.035 * nz, depth);
    float ph = depth * (uLagoon > 0.5 ? 30.0 : 21.0) + uTime * 1.25;
    float crest = pow(0.5 + 0.5 * sin(ph), 14.0) * (1.0 - smoothstep(0.12, uLagoon > 0.5 ? 0.25 : 0.7, depth)) * smoothstep(0.3, 0.62, nz);
    float foam = max(shore, crest * (uLagoon > 0.5 ? 0.5 : 0.85));
    float bd = length(p - uBoat.xy);
    float ring = pow(0.5 + 0.5 * sin(bd * 17.0 - uTime * 2.6), 10.0) * (1.0 - smoothstep(0.45, 1.25, bd)) * smoothstep(0.32, 0.45, bd) * (1.0 - uLagoon);
    foam = max(foam, ring * 0.55 * uBoat.z * smoothstep(0.25, 0.55, nz + 0.2));
    col = mix(col, uFoam, clamp(foam, 0.0, 1.0) * 0.85);
    col = sqrt(1.0 - exp(-col * uExpo));
    if (uMist.z > 0.01) {
        float ms = texture2D(uNoise, p * 0.055 + uMist.xy).b;
        col = mix(col, vec3(1.0, 0.965, 0.92), smoothstep(0.36, 0.72, ms) * 0.8 * uMist.z);
    }
    gl_FragColor = vec4(col, 1.0);
}
"""

/** Bulle de savon : presque transparente au centre, irisée et brillante sur les bords, deux reflets. */
private const val BUB_FS = """
uniform vec3 uEye; uniform vec3 uKey; uniform float uAlpha; uniform float uTime;
varying vec3 vWp; varying vec3 vN; varying vec4 vCol; varying vec4 vExt;
void main() {
    vec3 n = normalize(vN);
    if (!gl_FrontFacing) n = -n;
    vec3 v = normalize(uEye - vWp);
    float ndv = abs(dot(n, v));
    float fr = pow(1.0 - ndv, 2.2);
    vec3 film = 0.55 + 0.45 * cos(6.2832 * (vec3(0.0, 0.33, 0.67) + ndv * 1.5 + vWp.y * 0.7 + uTime * 0.05));
    vec3 r = reflect(-v, n);
    float sp = pow(max(dot(r, uKey), 0.0), 90.0) * 1.6 + pow(max(dot(r, normalize(vec3(0.75, 0.35, 0.55))), 0.0), 26.0) * 0.4;
    float a = clamp(0.05 + fr * 0.75, 0.0, 1.0);
    vec3 c = mix(vec3(0.86, 0.96, 1.0), film, 0.6) * a + vec3(sp);
    gl_FragColor = vec4(c, clamp(a + sp, 0.0, 1.0)) * uAlpha;
}
"""

private const val SPR_VS = """
uniform mat4 uVP;
attribute vec3 aPos; attribute vec2 aUV; attribute vec4 aCol;
varying vec2 vUV; varying vec4 vCol;
void main() { vUV = aUV; vCol = aCol; gl_Position = uVP * vec4(aPos, 1.0); }
"""
private const val SPR_FS = """
uniform sampler2D uTex;
varying vec2 vUV; varying vec4 vCol;
void main() { gl_FragColor = texture2D(uTex, vUV) * vCol; }
"""

