package com.goodbrainrot.app.ui.island

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.util.Log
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
private class GProg(val id: Int) {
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
    private val sprites = SpriteBatch(320)

    // matrices de travail (aucune allocation par image)
    private val ident = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private val mPlace = Array(7) { FloatArray(16) }
    private val m0 = FloatArray(16); private val m1 = FloatArray(16); private val m2 = FloatArray(16); private val m3 = FloatArray(16)
    private val tmp4 = FloatArray(4); private val p3 = FloatArray(3); private val q3 = FloatArray(3)

    // étincelles
    private val PN = 120
    private val px = FloatArray(PN); private val py = FloatArray(PN); private val pz = FloatArray(PN)
    private val pvx = FloatArray(PN); private val pvy = FloatArray(PN); private val pvz = FloatArray(PN)
    private val pLife = FloatArray(PN); private val pMax = FloatArray(PN); private val pSize = FloatArray(PN)
    private val pr = FloatArray(PN); private val pg = FloatArray(PN); private val pb = FloatArray(PN); private val pCell = IntArray(PN)
    private var pNext = 0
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
        const val SEA_R = 0.30f; const val SEA_G = 0.74f; const val SEA_B = 0.78f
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

    private fun rnd(): Float { seed = seed * 1103515245 + 12345; return ((seed ushr 8) and 0xFFFF) / 65535f }

    private fun emit(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, size: Float, r: Float, g: Float, b: Float, cell: Int) {
        val i = pNext; pNext = (pNext + 1) % PN
        px[i] = x; py[i] = y; pz[i] = z; pvx[i] = vx; pvy[i] = vy; pvz[i] = vz; pLife[i] = life; pMax[i] = life; pSize[i] = size
        pr[i] = r; pg[i] = g; pb[i] = b; pCell[i] = cell
    }

    private fun burst(x: Float, y: Float, z: Float, count: Int, speed: Float, r: Float, g: Float, b: Float, size: Float) {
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
        val pl = lit; val pw = water; val pbb = bub; val ps = spr
        if (m == null || failed || pl == null || pw == null || pbb == null || ps == null) {
            GLES20.glClearColor(SEA_R, SEA_G, SEA_B, 1f)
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
        val t = (now - sync.t0) / 1000f
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1000f).coerceIn(0f, 0.1f)
        lastFrame = now; frameDt = dt
        val intro = sync.intro(now)

        // caméra (même calcul que l'interface)
        val rg = sync.region
        region[0] = rg[0] * w; region[1] = rg[1] * h; region[2] = rg[2] * w; region[3] = rg[3] * h
        cam.update(w.toFloat(), h.toFloat(), region, sync.landscape, t, intro, sync.yaw, sync.pitch, sync.labelPad, sync.reserve)

        // lieux : rebond du lieu touché, étincelles au premier passage
        val tapAt = sync.tapAt; val tapIdx = sync.tapPlace
        if (tapAt != lastTap && tapIdx in 0..6) {
            lastTap = tapAt
            val tp = IslandWorld.PLACES[tapIdx].tip
            burst(tp[0], tp[1] - 0.25f, tp[2], 18, 1.6f, 1f, 0.92f, 0.55f, 0.16f)
            burst(tp[0], tp[1] - 0.25f, tp[2], 8, 1.1f, 1f, 1f, 1f, 0.12f)
        }
        for (i in 0 until 7) placeMatrix(i, now, mPlace[i])

        GLES20.glClearColor(SEA_R, SEA_G, SEA_B, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthFunc(GLES20.GL_LEQUAL); GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_CULL_FACE); GLES20.glDisable(GLES20.GL_BLEND)
        for (i in 0..7) GLES20.glDisableVertexAttribArray(i)
        for (i in 0..3) GLES20.glEnableVertexAttribArray(i)

        // ---- opaques ----
        pl.use()
        commonLit(pl, t)
        GLES20.glUniform4f(pl.u("uGarden"), 0f, 0f, 0f, 0f)
        drawLit(pl, m.ground, ident, 0f, t)
        drawLit(pl, m.lagoonGround, ident, 0f, t)
        drawLit(pl, m.islets, ident, 0f, t)
        drawLit(pl, m.decor, ident, 1f, t)
        GLES20.glUniform4f(pl.u("uGarden"), IslandWorld.ZEN_X, IslandWorld.ZEN_Z, IslandWorld.ZEN_R - 0.03f, 1f)
        drawLit(pl, m.zen, mPlace[3], 0f, t)
        GLES20.glUniform4f(pl.u("uGarden"), 0f, 0f, 0f, 0f)
        for (i in 0 until 7) m.places[i]?.let { drawLit(pl, it, mPlace[i], if (i == 3 || i == 6) 1f else 0f, t) }
        drawMovers(pl, m, t, now)
        drawFun(pl, m, t, now, dt)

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
        GLES20.glUniform3f(pw.u("uKey"), IslandModel.LX, IslandModel.LY, IslandModel.LZ)
        GLES20.glUniform3f(pw.u("uSky"), SKY[0], SKY[1], SKY[2])
        GLES20.glUniform3f(pw.u("uCloud"), t * 0.0055f, t * 0.0028f, CLOUD_K)
        GLES20.glUniform1f(pw.u("uExpo"), EXPO)
        GLES20.glUniform4f(pw.u("uBoat"), boatX, boatZ, 1f, 0f)
        GLES20.glUniform1f(pw.u("uLevel"), 0f); GLES20.glUniform1f(pw.u("uLagoon"), 0f)
        GLES20.glUniformMatrix4fv(pw.u("uModel"), 1, false, ident, 0)
        m.sea.bind(gen); m.sea.draw()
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
        shadowsAndGlows(t)
        sprites.flush(gen)
        GLES20.glEnableVertexAttribArray(3)
        drawBubbles(pbb, m, t)
        // étincelles par-dessus tout
        ps.use()
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texSprite)
        GLES20.glDisableVertexAttribArray(3)
        sparks(dt)
        twinkle(t, now, intro)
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
        GLES20.glUniform3f(p.u("uKey"), IslandModel.LX, IslandModel.LY, IslandModel.LZ)
        GLES20.glUniform3f(p.u("uKeyCol"), KEY[0], KEY[1], KEY[2])
        GLES20.glUniform3f(p.u("uSky"), SKY[0], SKY[1], SKY[2])
        GLES20.glUniform3f(p.u("uGnd"), GND[0], GND[1], GND[2])
        GLES20.glUniform3f(p.u("uEye"), cam.ex, cam.ey, cam.ez)
        GLES20.glUniform3f(p.u("uCloud"), t * 0.0055f, t * 0.0028f, CLOUD_K)
        GLES20.glUniform1f(p.u("uExpo"), EXPO)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texNoise); GLES20.glUniform1i(p.u("uNoise"), 0)
        GLES20.glUniform3f(p.u("uPaint"), 1f, 1f, 1f)
        GLES20.glUniform4f(p.u("uMat"), 36f, 0.32f, 0.3f, 0f)
    }

    private fun drawLit(p: GProg, mesh: IMesh, model: FloatArray, wind: Float, t: Float, emis: Float = 0f) {
        GLES20.glUniformMatrix4fv(p.u("uModel"), 1, false, model, 0)
        GLES20.glUniform3f(p.u("uWind"), t, wind, 0f)
        if (emis != 0f) GLES20.glUniform4f(p.u("uMat"), 36f, 0.32f, 0.3f, emis)
        mesh.bind(gen); mesh.draw()
        if (emis != 0f) GLES20.glUniform4f(p.u("uMat"), 36f, 0.32f, 0.3f, 0f)
    }

    private fun paint(p: GProg, c: FloatArray) = GLES20.glUniform3f(p.u("uPaint"), c[0], c[1], c[2])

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
        beamA = t * 1.15f

        // goélands
        for (k in 0..1) {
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
            Matrix.scaleM(m0, 0, 1.35f, 1.35f, 1.35f)
            drawLit(p, m.gullBody, m0, 0f, t)
            Matrix.rotateM(m1, 0, m0, 0, -flap, 1f, 0f, 0f)
            drawLit(p, m.gullWing, m1, 0f, t)
            Matrix.scaleM(m2, 0, m0, 0, 1f, 1f, -1f)
            Matrix.rotateM(m2, 0, -flap, 1f, 0f, 0f)
            drawLit(p, m.gullWing, m2, 0f, t)
        }
        // papillons
        for (k in 0..1) {
            val cx = if (k == 0) -1.05f else 0.9f; val cz = if (k == 0) 0.9f else 4.4f
            val x = cx + 0.9f * sin(t * 0.31f + k * 3f) + 0.25f * sin(t * 1.3f + k)
            val z = cz + 0.6f * sin(t * 0.23f + k * 1.3f + 1f)
            val y = GRASS + 0.55f + 0.18f * sin(t * 1.7f + k) + 0.08f * sin(t * 4.3f)
            val hx = 0.9f * 0.31f * cos(t * 0.31f + k * 3f) + 0.25f * 1.3f * cos(t * 1.3f + k)
            val hz = 0.6f * 0.23f * cos(t * 0.23f + k * 1.3f + 1f)
            val flap = 15f + 55f * abs(sin(t * 13f + k))
            Matrix.setIdentityM(m0, 0); Matrix.translateM(m0, 0, x, y, z)
            Matrix.rotateM(m0, 0, alignDeg(hx, hz), 0f, 1f, 0f)
            Matrix.scaleM(m0, 0, 1.5f, 1.5f, 1.5f)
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

    private fun alignDeg(dx: Float, dz: Float) = Math.toDegrees(atan2(-dz.toDouble(), dx.toDouble())).toFloat()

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
        val a = alpha / (spread * spread)
        sprites.quad(sx, gy, sz, dx * len * spread, 0f, dz * len * spread, -dz * wid * spread, 0f, dx * wid * spread, 0, 0.03f * a, 0.09f * a, 0.16f * a, a)
    }

    private fun shadowsAndGlows(t: Float) {
        for (k in 0 until 4) blob(carX[k], IslandWorld.ROAD_Y + 0.1f, carZ[k], carTx[k], carTz[k], 0.3f * IslandModel.CAR_S, 0.19f * IslandModel.CAR_S, 0.42f)
        blob(planeX, planeY + 0.1f, planeZ, planeTx, planeTz, 0.58f * IslandModel.PLANE_S, 0.5f * IslandModel.PLANE_S, 0.32f)
        blob(boatX, 0.1f, boatZ, 1f, 0.14f, 0.67f, 0.33f, 0.22f)
        for (k in 0..1) blob(gullX[k], gullY[k], gullZ[k], 1f, 0f, 0.3f, 0.3f, 0.1f)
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
            val L = 2.6f
            val k = 0.32f * (if (side == 0) 1f else 0.55f)
            sprites.quad(lx + dx * L * 0.5f, lgy, lz + dz * L * 0.5f, dx * L * 0.5f, 0f, dz * L * 0.5f, -dz * 0.32f, 0.05f, dx * 0.32f, 3, 1f * k, 0.93f * k, 0.66f * k, 0f)
        }
        val gl = 0.45f + 0.55f * face
        val r = cam.right; val u = cam.up
        val s = 0.55f + 0.35f * face
        sprites.quad(lx, lgy, lz, r[0] * s, r[1] * s, r[2] * s, u[0] * s, u[1] * s, u[2] * s, 0, 1f * gl * 0.6f, 0.9f * gl * 0.6f, 0.55f * gl * 0.6f, 0f)
        if (towerOn) {
            val ty0 = IslandWorld.height(IslandModel.TOWER_X, IslandModel.TOWER_Z) - 0.02f + IslandModel.TOWER_TOP + 0.02f
            val s2 = 0.22f
            sprites.quad(IslandModel.TOWER_X, ty0, IslandModel.TOWER_Z, r[0] * s2, r[1] * s2, r[2] * s2, u[0] * s2, u[1] * s2, u[2] * s2, 0, 0.9f, 0.25f, 0.18f, 0f)
        }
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
        GLES20.glUniform3f(p.u("uKey"), IslandModel.LX, IslandModel.LY, IslandModel.LZ)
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
            GLES20.glUniform1f(p.u("uAlpha"), a)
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
    private var twK = -1; private var twT0 = -99f; private var nextTw = 9f

    // goéland perché, crabe : positions courantes (ombres)
    private var pgX = 0f; private var pgY = 0f; private var pgZ = 0f
    private var crX = 0f; private var crZ = 0f

    private fun ring(x: Float, z: Float, size: Float, t: Float) {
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
            drawLit(p, m.pebbles[i], m0, 0f, t)
        }

        // ---- dauphin : saut en arc au-dessus de l'eau touchée ----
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
            val n = IslandFun.TAPS.size
            val k = (rnd() * n).toInt().coerceIn(0, n - 1)
            if (age(k, now) > 6f) { twK = k; twT0 = t }
            nextTw = t + 5.5f + rnd() * 5f
        }
        if (twK < 0) return
        val u = (t - twT0) / 1.1f
        if (u >= 1f) { twK = -1; return }
        val b = IslandFun.TAPS[twK].b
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
        GLES20.glUniform3f(pl.u("uKeyCol"), KEY[0], KEY[1], KEY[2])
        GLES20.glUniform3f(pl.u("uSky"), SKY[0], SKY[1], SKY[2])
        GLES20.glUniform3f(pl.u("uGnd"), GND[0] * 1.2f, GND[1] * 1.5f, GND[2] * 1.7f)
        GLES20.glUniform3f(pl.u("uEye"), 0f, eyY, eyZ)
        GLES20.glUniform3f(pl.u("uCloud"), 0f, 0f, 0f)
        GLES20.glUniform1f(pl.u("uExpo"), EXPO)
        GLES20.glUniform3f(pl.u("uPaint"), 1f, 1f, 1f)
        GLES20.glUniform4f(pl.u("uMat"), 36f, 0.32f, 0.3f, 0f)
        GLES20.glUniform4f(pl.u("uGarden"), 0f, 0f, 0f, 0f)
        Matrix.setIdentityM(hudM, 0)
        Matrix.translateM(hudM, 0, ox, y, 0f)
        Matrix.rotateM(hudM, 0, sync.bRoll + 2.2f * sin(t * 1.1f), 0f, 0f, 1f)
        Matrix.rotateM(hudM, 0, sync.bTilt + 1.5f * sin(t * 0.9f + 1f), 1f, 0f, 0f)
        Matrix.rotateM(hudM, 0, 20f + 14f * sin(t * 0.3f), 0f, 1f, 0f)
        drawLit(pl, m.balloon, hudM, 0f, t)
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

// lumières de la scène (linéaires)
private val KEY = floatArrayOf(1.08f, 1.0f, 0.88f)
private val SKY = floatArrayOf(0.40f, 0.52f, 0.64f)
private val GND = floatArrayOf(0.30f, 0.33f, 0.22f)
private const val EXPO = 1.55f
private const val CLOUD_K = 0.2f

private const val PREC = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
"""

private const val LIT_VS = """
uniform mat4 uVP; uniform mat4 uModel; uniform vec3 uWind;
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
    gl_Position = uVP * w;
}
"""

/** Pâte à modeler : grain de surface (relief du bruit), ratissage du jardin zen, lumière chaude + ciel, ombres cuites, nuages. */
private const val LIT_FS = """
uniform vec3 uKey; uniform vec3 uKeyCol; uniform vec3 uSky; uniform vec3 uGnd; uniform vec3 uEye;
uniform sampler2D uNoise; uniform vec3 uCloud; uniform vec4 uMat; uniform vec3 uPaint; uniform vec4 uGarden; uniform float uExpo;
varying vec3 vWp; varying vec3 vN; varying vec4 vCol; varying vec4 vExt;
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
    c += alb * uMat.w;
    c = 1.0 - exp(-c * uExpo);
    gl_FragColor = vec4(sqrt(c), 1.0);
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
    float d1 = smoothstep(0.0, 0.45, depth);
    float d2 = smoothstep(0.4, 1.4, depth);
    vec3 col = mix(shallow, mid, d1);
    col = mix(col, deep, d2);
    col = mix(vec3(0.93, 0.85, 0.66), col, smoothstep(0.0, 0.1, depth) * 0.75 + 0.25);
    vec2 cp = p * 0.42 + sl * 0.06;
    float ca = texture2D(uNoise, cp + uTime * vec2(0.013, 0.008)).a;
    float cb = texture2D(uNoise, cp * 1.13 + vec2(0.37, 0.71) - uTime * vec2(0.010, 0.014)).a;
    col += vec3(0.8, 1.0, 1.0) * min(ca, cb) * (1.0 - d2) * 0.5;
    col *= col;
    float cl = texture2D(uNoise, p * 0.045 + uCloud.xy).b;
    col *= 1.0 - uCloud.z * 0.7 * smoothstep(0.5, 0.68, cl);
    vec3 v = normalize(uEye - vWp);
    float fr = 0.02 + 0.98 * pow(1.0 - max(dot(n, v), 0.0), 5.0);
    col = mix(col, uSky * 1.4, fr * 0.6);
    vec3 r = reflect(-v, n);
    col += vec3(1.0, 0.97, 0.9) * pow(max(dot(r, uKey), 0.0), 220.0) * 2.2;
    float nz = texture2D(uNoise, p * 0.7 + uTime * vec2(0.02, -0.015)).b;
    float shore = 1.0 - smoothstep(0.0, 0.03 + 0.035 * nz, depth);
    float ph = depth * (uLagoon > 0.5 ? 30.0 : 21.0) + uTime * 1.25;
    float crest = pow(0.5 + 0.5 * sin(ph), 14.0) * (1.0 - smoothstep(0.12, uLagoon > 0.5 ? 0.25 : 0.7, depth)) * smoothstep(0.3, 0.62, nz);
    float foam = max(shore, crest * (uLagoon > 0.5 ? 0.5 : 0.85));
    float bd = length(p - uBoat.xy);
    float ring = pow(0.5 + 0.5 * sin(bd * 17.0 - uTime * 2.6), 10.0) * (1.0 - smoothstep(0.45, 1.25, bd)) * smoothstep(0.32, 0.45, bd) * (1.0 - uLagoon);
    foam = max(foam, ring * 0.55 * uBoat.z * smoothstep(0.25, 0.55, nz + 0.2));
    col = mix(col, vec3(1.0), clamp(foam, 0.0, 1.0) * 0.85);
    col = 1.0 - exp(-col * uExpo);
    gl_FragColor = vec4(sqrt(col), 1.0);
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

