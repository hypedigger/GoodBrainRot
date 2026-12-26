package com.goodbrainrot.app.ui.jelly

import com.goodbrainrot.app.ui.Quality
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.concurrent.thread
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ===========================================================================
// Animaux en gelée — le rendu. Une image = la chambre floue (texture calculée une fois par monde), le plateau de verre,
// les ombres, les gelées (profondeur), la glace, puis les effets. Alpha pré-multiplié partout ; aucune allocation par
// image. Un téléphone à la peine passe à des peaux plus légères et à moins d'éclats.
// ===========================================================================

/** Les maillages, sculptés une seule fois pour toute la vie de l'appli, hors du fil d'affichage. */
internal object JellyModels {
    private const val FINE = 0; private const val PLAY = 1; private const val LIGHT = 2
    private val steps = floatArrayOf(0.026f, 0.042f, 0.060f)
    private val animals = Array(3) { arrayOfNulls<JMesh>(JKind.ANIMALS) }
    private val props = arrayOfNulls<JMesh>(16)
    private var started = false

    @Synchronized fun prewarm() {
        if (started) return
        started = true
        thread(name = "jelly-models", priority = Thread.NORM_PRIORITY - 1) {
            props[JDrawList.M_PUCK] = JellyGeo.block(0.40f, 0.40f, 0.16f, 0.72f, floatArrayOf(1f, 1f, 1f), 28)
            props[JDrawList.M_ICE] = JellyGeo.block(0.475f, 0.475f, 0.40f, 0.35f, null, 28)
            props[JDrawList.M_RING] = JellyGeo.ring(0.47f, 0.036f, 40, floatArrayOf(1f, 1f, 1f))
            props[JDrawList.M_BALLOON] = JellyGeo.balloon(20)
            for (k in 0 until JKind.ANIMALS) animals[PLAY][k] = JellyGeo.animal(k, steps[PLAY])
            props[JDrawList.M_STAR] = JellyGeo.star(0.034f)
            props[JDrawList.M_EGG] = JellyGeo.egg(0.034f)
            props[JDrawList.M_DROP] = JellyGeo.drop(0.034f)
            props[JDrawList.M_BASKET] = JellyGeo.basket(28)
            for (k in 0 until JKind.ANIMALS) animals[FINE][k] = JellyGeo.animal(k, steps[FINE])
            for (k in 0 until JKind.ANIMALS) animals[LIGHT][k] = JellyGeo.animal(k, steps[LIGHT])
        }
    }
    /** Le maillage [id] pour une taille à l'écran de [size] pixels, ou null s'il n'est pas encore prêt. */
    fun mesh(id: Int, size: Float, quality: Int): JMesh? {
        if (id >= JKind.ANIMALS) return props[id]
        val lod = if (size > 260f) FINE else if (quality > 0 || size < 60f) LIGHT else PLAY
        return animals[lod][id] ?: animals[PLAY][id]
    }
    fun slot(id: Int, size: Float, quality: Int): Int {
        if (id >= JKind.ANIMALS) return id
        val lod = if (size > 260f) FINE else if (quality > 0 || size < 60f) LIGHT else PLAY
        return 16 + (if (animals[lod][id] == null) PLAY else lod) * 8 + id
    }
    val ready: Boolean get() = animals[PLAY].all { it != null }
}

internal class JellyGlView(ctx: Context, renderer: JellyRenderer) : PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(Msaa())
        setPreserveEGLContextOnPause(true)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
    /** Bords lissés (4 échantillons) quand le téléphone sait le faire, sinon la configuration habituelle. */
    private class Msaa : EGLConfigChooser {
        override fun chooseConfig(egl: javax.microedition.khronos.egl.EGL10, d: javax.microedition.khronos.egl.EGLDisplay): EGLConfig {
            for (samples in intArrayOf(4, 0)) for (depth in intArrayOf(24, 16)) {
                val spec = intArrayOf(0x3024, 8, 0x3023, 8, 0x3022, 8, 0x3021, 8, 0x3025, depth, 0x3040, 4, 0x3032, if (samples > 0) 1 else 0, 0x3031, samples, 0x3038)
                val out = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
                if (egl.eglChooseConfig(d, spec, out, 1, n) && n[0] > 0) return out[0]!!
            }
            error("no EGL config")
        }
    }
}

internal class JellyRenderer(private val world: JellyWorld, private val font: Typeface?) : GLSurfaceView.Renderer {
    @Volatile var failed = false; private set
    private var vw = 1; private var vh = 1
    private var lastNs = 0L; private var slowT = 0f; private var frames = 0

    private class Piece(val id: Int) {
        private fun u(n: String) = GLES20.glGetUniformLocation(id, n)
        val aPos = GLES20.glGetAttribLocation(id, "aPos"); val aNrm = GLES20.glGetAttribLocation(id, "aNrm"); val aCol = GLES20.glGetAttribLocation(id, "aCol"); val aPar = GLES20.glGetAttribLocation(id, "aPar")
        val view = u("uView"); val p = u("uP"); val s = u("uS"); val t = u("uT"); val w = u("uW"); val r = u("uR"); val fx = u("uFx"); val envT = u("uEnvT"); val envB = u("uEnvB"); val tint = u("uTint")
    }
    private var piece: Piece? = null; private var ice: Piece? = null
    private var room = 0; private var copy = 0; private var tray = 0; private var fx = 0
    private var quad = 0; private var fxVbo = 0; private var fxIbo = 0; private var digits = 0; private var cells = 0
    private val roomTex = IntArray(2); private val roomFbo = IntArray(2); private val roomOf = intArrayOf(-1, -1); private var rw = 1; private var rh = 1
    private val vbo = IntArray(48); private val ibo = IntArray(48); private val count = IntArray(48)

    private val draws = JDrawList(260); private val under = JFxList(420); private val over = JFxList(1100)
    private val fxArr = FloatArray(1100 * 4 * FXV)
    private val fxBuf: FloatBuffer = ByteBuffer.allocateDirect(fxArr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val cellBytes = ByteArray(16 * 16 * 4); private val cellBuf = ByteBuffer.allocateDirect(16 * 16 * 4).order(ByteOrder.nativeOrder())
    private val rot = FloatArray(9); private val envT = FloatArray(3); private val envB = FloatArray(3); private val glass = FloatArray(3)

    // copie prise sous verrou
    private var sRoom = 0; private var sFrom = 0; private var sMix = 1f; private var sPan = 0f; private var sFlash = 0f; private var sDim = 0f; private var sTime = 0f
    private var sMode = 0; private var bx = 0f; private var by = 0f; private var cs = 1f; private var bw = 0; private var bh = 0; private var bIn = 0f

    private companion object { const val FXV = 10; const val TAG = "JellyGl" }

    private fun program(vs: String, fs: String): Int {
        val p = GLES20.glCreateProgram()
        for ((type, src) in listOf(GLES20.GL_VERTEX_SHADER to vs, GLES20.GL_FRAGMENT_SHADER to fs)) {
            val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src.trim()); GLES20.glCompileShader(s)
            val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) { android.util.Log.e(TAG, GLES20.glGetShaderInfoLog(s)); return 0 }
            GLES20.glAttachShader(p, s)
        }
        GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) { android.util.Log.e(TAG, GLES20.glGetProgramInfoLog(p)); return 0 }
        return p
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        lastNs = 0L; vbo.fill(0); ibo.fill(0); roomTex.fill(0); roomFbo.fill(0); roomOf.fill(-1)
        val a = program(JellyShaders.PIECE_VS, JellyShaders.PIECE_FS); val b = program(JellyShaders.PIECE_VS, JellyShaders.ICE_FS)
        room = program(JellyShaders.QUAD_VS, JellyShaders.ROOM_FS); copy = program(JellyShaders.QUAD_VS, JellyShaders.COPY_FS)
        tray = program(JellyShaders.QUAD_VS, JellyShaders.TRAY_FS); fx = program(JellyShaders.FX_VS, JellyShaders.FX_FS)
        if (a == 0 || b == 0 || room == 0 || copy == 0 || tray == 0 || fx == 0) { failed = true; return }
        piece = Piece(a); ice = Piece(b); failed = false
        val ids = IntArray(3); GLES20.glGenBuffers(3, ids, 0); quad = ids[0]; fxVbo = ids[1]; fxIbo = ids[2]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, 32, floats(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)), GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, fxVbo); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, fxArr.size * 4, null, GLES20.GL_DYNAMIC_DRAW)
        val ix = ShortArray(1100 * 6); for (q in 0 until 1100) { val v = q * 4; val o = q * 6; ix[o] = v.toShort(); ix[o + 1] = (v + 1).toShort(); ix[o + 2] = (v + 2).toShort(); ix[o + 3] = (v + 2).toShort(); ix[o + 4] = (v + 1).toShort(); ix[o + 5] = (v + 3).toShort() }
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, fxIbo); GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, ix.size * 2, shorts(ix), GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        digits = digitAtlas(); cells = texture(16, 16, null)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL); GLES20.glCullFace(GLES20.GL_BACK); GLES20.glFrontFace(GLES20.GL_CCW)
    }

    private fun floats(a: FloatArray): FloatBuffer = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(a).also { it.position(0) }
    private fun shorts(a: ShortArray) = ByteBuffer.allocateDirect(a.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().put(a).also { it.position(0) }

    private fun texture(w: Int, h: Int, bmp: Bitmap?): Int {
        val id = IntArray(1); GLES20.glGenTextures(1, id, 0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0])
        if (bmp != null) GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0) else GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        for ((k, v) in listOf(GLES20.GL_TEXTURE_MIN_FILTER to GLES20.GL_LINEAR, GLES20.GL_TEXTURE_MAG_FILTER to GLES20.GL_LINEAR, GLES20.GL_TEXTURE_WRAP_S to GLES20.GL_CLAMP_TO_EDGE, GLES20.GL_TEXTURE_WRAP_T to GLES20.GL_CLAMP_TO_EDGE)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, v)
        return id[0]
    }

    /** Les chiffres : 8 cases de 128 px par rangée ; rangées 0-1 le plein, 2-3 le contour. */
    private fun digitAtlas(): Int {
        val bmp = Bitmap.createBitmap(1024, 512, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); val em = 128f / 1.5f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font ?: Typeface.DEFAULT_BOLD; textSize = em; color = -1; textAlign = Paint.Align.CENTER; strokeJoin = Paint.Join.ROUND; strokeWidth = em * 0.20f }
        val r = android.graphics.Rect(); p.getTextBounds("8", 0, 1, r); val cy = -r.exactCenterY()
        for (i in GLYPHS.indices) for (pass in 0..1) {
            p.style = if (pass == 0) Paint.Style.FILL else Paint.Style.FILL_AND_STROKE
            c.drawText(GLYPHS, i, i + 1, (i % 8 + 0.5f) * 128f, (i / 8 + pass * 2 + 0.5f) * 128f + cy, p)
            world.glyphW[i] = p.measureText(GLYPHS, i, i + 1) / em * 1.03f
        }
        return texture(1024, 512, bmp).also { bmp.recycle() }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        vw = max(1, width); vh = max(1, height); if (Quality.light) world.quality = 1; slowT = 0f; frames = 0
        if (failed) return
        // le décor est flou : 400 px de petit côté suffisent
        val k = min(1f, 400f / min(vw, vh)); rw = max(2, (vw * k).roundToInt()); rh = max(2, (vh * k).roundToInt())
        for (i in 0..1) {
            if (roomTex[i] != 0) { GLES20.glDeleteTextures(1, roomTex, i); GLES20.glDeleteFramebuffers(1, roomFbo, i) }
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0); roomTex[i] = texture(rw, rh, null); GLES20.glGenFramebuffers(1, roomFbo, i)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, roomFbo[i]); GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, roomTex[i], 0)
            if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) failed = true
            roomOf[i] = -1
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = FramePacer.glTime(); val raw = if (lastNs == 0L) 0f else (now - lastNs) / 1e9f; lastNs = now
        val dt = raw.coerceIn(0f, 0.034f)
        if (++frames > 40 && raw < 0.2f && !FramePacer.calm) { slowT = if (raw > 0.022f) slowT + raw else max(0f, slowT - raw * 2f); if (slowT > 1.5f && !Quality.fine) { world.quality = 1; slowT = 0f } }
        synchronized(world) {
            world.update(dt)
            draws.copyFrom(world.draws); under.copyFrom(world.under); over.copyFrom(world.over)
            sRoom = world.room; sFrom = world.roomFrom; sMix = world.roomMix; sPan = world.pan; sFlash = world.flash; sDim = world.dim; sTime = world.time; sMode = world.mode
            val b = world.board
            if (sMode == JellyWorld.PLAY && b != null) {
                val z = world.zoom; val l = world.lay; cs = l.cell * z; bw = b.w; bh = b.h; bIn = world.boardIn
                bx = l.bx + bw * l.cell / 2f + world.shakeX; by = l.by + bh * l.cell / 2f + world.shakeY
                java.util.Arrays.fill(cellBytes, 0)
                for (c in 0 until b.n) if (b.open[c]) { val o = ((b.cy(c) + 1) * 16 + b.cx(c) + 1) * 4; cellBytes[o] = -1
                    val h = world.honeyShow[c]; cellBytes[o + 1] = (min(1f, if (h <= 1f) h * 0.60f else 0.60f + (h - 1f) * 0.4f) * 255f).toInt().toByte(); cellBytes[o + 2] = (min(1f, world.cellGlow[c]) * 255f).toInt().toByte() }
            } else bw = 0
        }
        if (failed) { GLES20.glClearColor(0.4f, 0.27f, 0.56f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); return }
        // les deux décors du moment
        val a = sRoom and 1; val iNow = if (roomOf[0] == sRoom) 0 else if (roomOf[1] == sRoom) 1 else if (roomOf[0] == sFrom && sMix < 1f) 1 else if (roomOf[1] == sFrom && sMix < 1f) 0 else a
        if (roomOf[iNow] != sRoom) paintRoom(iNow, sRoom)
        val iOld = 1 - iNow; if (sMix < 1f && roomOf[iOld] != sFrom) paintRoom(iOld, sFrom)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); GLES20.glViewport(0, 0, vw, vh)
        GLES20.glDepthMask(true); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDisable(GLES20.GL_CULL_FACE)
        if (sMix < 1f) { blit(iOld, 1f); blit(iNow, sMix) } else blit(iNow, 1f)
        val pa = JellyWorld.PALETTES[sRoom]; val pb = JellyWorld.PALETTES[sFrom]
        for (i in 0..2) { envT[i] = mix(pb.low[i], pa.low[i], sMix) * 0.5f + 0.5f; envB[i] = mix(pb.floor[i], pa.floor[i], sMix); glass[i] = mix(pb.glass[i], pa.glass[i], sMix) }
        if (bw > 0 && bIn > 0f) drawTray()
        drawFx(under)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        drawPieces(0)
        GLES20.glDepthMask(false); GLES20.glEnable(GLES20.GL_CULL_FACE); drawPieces(JDrawList.ICE); GLES20.glDisable(GLES20.GL_CULL_FACE); GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        drawFx(over)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }
    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun drawQuad(p: Int, x: Float, y: Float, hw: Float, hh: Float, mx: Float, my: Float, ox: Float, oy: Float) {
        GLES20.glUniform4f(GLES20.glGetUniformLocation(p, "uRect"), x, y, hw, hh); GLES20.glUniform4f(GLES20.glGetUniformLocation(p, "uMap"), mx, my, ox, oy)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad); val a = GLES20.glGetAttribLocation(p, "aPos")
        GLES20.glEnableVertexAttribArray(a); GLES20.glVertexAttribPointer(a, 2, GLES20.GL_FLOAT, false, 8, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4); GLES20.glDisableVertexAttribArray(a)
    }

    private fun paintRoom(slot: Int, which: Int) {
        val p = JellyWorld.PALETTES[which]; val m = min(rw, rh).toFloat(); val hx = rw / m; val hy = rh / m
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, roomFbo[slot]); GLES20.glViewport(0, 0, rw, rh); GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glUseProgram(room)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(room, "uHalf"), hx, hy)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(room, "uTop"), 1, p.top, 0); GLES20.glUniform3fv(GLES20.glGetUniformLocation(room, "uLow"), 1, p.low, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(room, "uFloor"), 1, p.floor, 0); GLES20.glUniform4fv(GLES20.glGetUniformLocation(room, "uMood"), 1, p.mood, 0)
        drawQuad(room, 0f, 0f, 1f, 1f, hx, hy, 0f, 0f)
        roomOf[slot] = which
    }

    private fun blit(slot: Int, alpha: Float) {
        GLES20.glUseProgram(copy); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, roomTex[slot])
        GLES20.glUniform1i(GLES20.glGetUniformLocation(copy, "uTex"), 0); GLES20.glUniform4f(GLES20.glGetUniformLocation(copy, "uFx"), sDim, sFlash, alpha, 0f)
        // sur le chemin, le fond glisse un peu moins vite que les galets
        val wide = if (sMode == JellyWorld.MAP) 0.46f else 0.5f; val slide = if (sMode == JellyWorld.MAP) sin(sPan * 2.2f) * 0.036f else 0f
        if (vw > vh) drawQuad(copy, 0f, 0f, 1f, 1f, wide, 0.5f, 0.5f + slide, 0.5f) else drawQuad(copy, 0f, 0f, 1f, 1f, 0.5f, wide, 0.5f, 0.5f + slide)
    }

    private fun drawTray() {
        GLES20.glUseProgram(tray); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cells)
        cellBuf.position(0); cellBuf.put(cellBytes).position(0)
        GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, 16, 16, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, cellBuf)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(tray, "uCells"), 0); GLES20.glUniform4f(GLES20.glGetUniformLocation(tray, "uInfo"), 1f / 16f, sTime, min(1f, bIn * 1.6f), 1f / cs)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(tray, "uGlass"), 1, glass, 0); GLES20.glUniform3fv(GLES20.glGetUniformLocation(tray, "uShine"), 1, envT, 0)
        val hw = bw / 2f + 1f; val hh = bh / 2f + 1f
        drawQuad(tray, bx / vw * 2f - 1f, 1f - by / vh * 2f, hw * cs * 2f / vw, hh * cs * 2f / vh, hw, -hh, bw / 2f, bh / 2f)
    }

    private fun drawPieces(pass: Int) {
        val p = (if (pass == JDrawList.ICE) ice else piece) ?: return; val f = draws.f; var used = false; var bound = -1
        for (i in 0 until draws.n) {
            val o = i * JDrawList.N; val flags = f[o + 25].toInt(); if (flags and JDrawList.ICE != pass) continue
            val id = f[o].toInt(); val size = f[o + 3]; val slot = JellyModels.slot(id, size, world.quality)
            if (count[slot] == 0 || vbo[slot] == 0) { val m = JellyModels.mesh(id, size, world.quality) ?: continue; upload(slot, m); bound = -1 }
            if (!used) {
                used = true; GLES20.glUseProgram(p.id); GLES20.glUniform4f(p.view, 2f / vw, 2f / vh, vw / 2f, vh / 2f); GLES20.glUniform3fv(p.envT, 1, envT, 0); GLES20.glUniform3fv(p.envB, 1, envB, 0)
                GLES20.glEnableVertexAttribArray(p.aPos); GLES20.glEnableVertexAttribArray(p.aNrm); if (p.aCol >= 0) GLES20.glEnableVertexAttribArray(p.aCol); if (p.aPar >= 0) GLES20.glEnableVertexAttribArray(p.aPar)
            }
            if (bound != slot) {
                bound = slot; GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo[slot]); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo[slot])
                GLES20.glVertexAttribPointer(p.aPos, 3, GLES20.GL_FLOAT, false, JV * 4, 0); GLES20.glVertexAttribPointer(p.aNrm, 3, GLES20.GL_FLOAT, false, JV * 4, 12)
                if (p.aCol >= 0) GLES20.glVertexAttribPointer(p.aCol, 4, GLES20.GL_FLOAT, false, JV * 4, 24); if (p.aPar >= 0) GLES20.glVertexAttribPointer(p.aPar, 4, GLES20.GL_FLOAT, false, JV * 4, 40)
            }
            GLES20.glUniform4f(p.p, f[o + 1], f[o + 2], size, f[o + 4]); GLES20.glUniform4f(p.s, f[o + 5], f[o + 6], f[o + 7], f[o + 8])
            GLES20.glUniform4f(p.t, f[o + 9], f[o + 10], f[o + 11], f[o + 12]); GLES20.glUniform2f(p.w, f[o + 13], f[o + 14])
            matrix(f[o + 15], f[o + 16], f[o + 17], flags and JDrawList.MIRROR != 0); GLES20.glUniformMatrix3fv(p.r, 1, false, rot, 0)
            GLES20.glUniform4f(p.fx, f[o + 18], f[o + 19], f[o + 20], f[o + 21]); GLES20.glUniform3f(p.tint, f[o + 22], f[o + 23], f[o + 24])
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, count[slot], GLES20.GL_UNSIGNED_SHORT, 0)
        }
        if (used) { GLES20.glDisableVertexAttribArray(p.aPos); GLES20.glDisableVertexAttribArray(p.aNrm); if (p.aCol >= 0) GLES20.glDisableVertexAttribArray(p.aCol); if (p.aPar >= 0) GLES20.glDisableVertexAttribArray(p.aPar) }
    }

    private fun upload(slot: Int, m: JMesh) {
        val ids = IntArray(2); GLES20.glGenBuffers(2, ids, 0); vbo[slot] = ids[0]; ibo[slot] = ids[1]; count[slot] = m.ix.size
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0]); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m.v.size * 4, floats(m.v), GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ids[1]); GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, m.ix.size * 2, shorts(m.ix), GLES20.GL_STATIC_DRAW)
    }

    /** Roulis · tangage · lacet, en colonnes ; [mirror] : tête en bas, pour les reflets. */
    private fun matrix(yaw: Float, pitch: Float, roll: Float, mirror: Boolean) {
        val cy = cos(yaw); val sy = sin(yaw); val cx = cos(pitch); val sx = sin(pitch); val cz = cos(roll); val sz = sin(roll)
        val a0 = cy; val a2 = sy; val b0 = sx * sy; val b1 = cx; val b2 = -sx * cy; val c0 = -cx * sy; val c1 = sx; val c2 = cx * cy
        val k = if (mirror) -1f else 1f
        rot[0] = cz * a0 - sz * b0; rot[1] = (sz * a0 + cz * b0) * k; rot[2] = c0
        rot[3] = -sz * b1; rot[4] = cz * b1 * k; rot[5] = c1
        rot[6] = cz * a2 - sz * b2; rot[7] = (sz * a2 + cz * b2) * k; rot[8] = c2
    }

    private fun drawFx(l: JFxList) {
        if (l.n == 0) return
        var w = 0; val f = l.f
        for (i in 0 until l.n) {
            val o = i * JFxList.N; val kind = f[o]; val c = cos(f[o + 6]); val s = sin(f[o + 6]); val hw = f[o + 4]; val hh = f[o + 5]
            val g = f[o + 1].toInt(); val digit = kind.toInt() == JFxList.DIGIT
            for (q in 0..3) {
                val u = if (q and 1 == 0) -1f else 1f; val v = if (q < 2) -1f else 1f
                fxArr[w] = f[o + 2] + c * u * hw - s * v * hh; fxArr[w + 1] = f[o + 3] + s * u * hw + c * v * hh
                if (digit) { val cell = g and 31; fxArr[w + 2] = (cell % 8 + 0.5f + u * 0.5f) / 8f; fxArr[w + 3] = (cell / 8 + (if (g >= 32) 2 else 0) + 0.5f + v * 0.5f) / 4f }
                else { fxArr[w + 2] = u; fxArr[w + 3] = v }
                fxArr[w + 4] = f[o + 7]; fxArr[w + 5] = f[o + 8]; fxArr[w + 6] = f[o + 9]; fxArr[w + 7] = f[o + 10]; fxArr[w + 8] = kind; fxArr[w + 9] = f[o + 1]
                w += FXV
            }
        }
        GLES20.glUseProgram(fx); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, digits)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(fx, "uDigits"), 0); GLES20.glUniform4f(GLES20.glGetUniformLocation(fx, "uView"), 2f / vw, 2f / vh, 0f, 0f)
        fxBuf.position(0); fxBuf.put(fxArr, 0, w).position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, fxVbo); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, w * 4, fxBuf, GLES20.GL_DYNAMIC_DRAW); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, fxIbo)
        val names = FX_ATTR; for (k in names.indices) { val at = GLES20.glGetAttribLocation(fx, names[k]); GLES20.glEnableVertexAttribArray(at); GLES20.glVertexAttribPointer(at, FX_SIZE[k], GLES20.GL_FLOAT, false, FXV * 4, FX_AT[k]) }
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, l.n * 6, GLES20.GL_UNSIGNED_SHORT, 0)
        for (k in names.indices) GLES20.glDisableVertexAttribArray(GLES20.glGetAttribLocation(fx, names[k]))
    }
    private val FX_ATTR = arrayOf("aPos", "aUv", "aCol", "aKind"); private val FX_SIZE = intArrayOf(2, 2, 4, 2); private val FX_AT = intArrayOf(0, 8, 16, 32)
}
