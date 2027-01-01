package com.goodbrainrot.app.ui.marble

import android.opengl.GLES30
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// « La machine à billes » — le moteur d'image, sans rien d'Android que les appels OpenGL ES 3.0 (il tourne aussi sur un banc).
//
// Une image : 1) la carte d'ombre du soleil ; 2) la scène anticrénelée : bois et métaux, billes, puis les verres et les lueurs ;
// 3) flou de profondeur, halo, étalonnage. La scène ([Frame]) est remplie par le metteur en scène (MarbleStage).
// ===========================================================================

/** Ce qu'il faut dessiner, et d'où on le regarde. */
internal class Frame {
    val eye = floatArrayOf(7f, 10f, 24f); val look = floatArrayOf(7f, 9f, 0f); var fov = 34f; var roll = 0f
    /** Décalage de l'image à l'écran (la boîte à pièces prend de la place) : en fraction d'écran. */
    var shiftX = 0f; var shiftY = 0f
    var focus = 20f; var free = 2f; var blur = 0.1f; var shR = 12f; val shAt = floatArrayOf(7f, 8f, 0f)
    var fade = 0f; var fadeRgb = 0xF4E9D6; var bw = Board.W; var bh = Board.H; var room = true
    class Item { lateinit var look: Look; var what = 0; val m = FloatArray(16); var tint = 0; val glow = FloatArray(4); var alpha = 1f; var cx = 0f; var cy = 0f; var r = 1f }
    val items = ArrayList<Item>(); var ni = 0
    fun item(l: Look, what: Int): Item { if (ni == items.size) items += Item(); val i = items[ni++]; i.look = l; i.what = what; i.tint = 0; i.alpha = 1f; i.glow.fill(0f); Matrix.setIdentityM(i.m, 0); return i }
    class Ball { var x = 0f; var y = 0f; var z = 0f; val q = floatArrayOf(0f, 0f, 0f, 1f); var look = 0; var glow = 0f; var r = BR }
    /** Beaucoup de billes : leurs ombres passent par la carte d'ombre, comme celles des pièces. */
    var many = false
    val balls = ArrayList<Ball>(); var nb = 0
    fun ball(): Ball { if (nb == balls.size) balls += Ball(); return balls[nb++].also { it.glow = 0f; it.r = BR } }
    /** Vignettes : x, y, z, taille, r, g, b, a, sorte, angle, aplatissement. */
    val fx = FloatArray(400 * 12); var nf = 0
    fun spark(x: Float, y: Float, z: Float, s: Float, rgb: Int, a: Float, kind: Float, angle: Float = 0f, flat: Float = 1f) { if (nf >= 400 || a <= 0.003f) return; val o = nf++ * 12; fx[o] = x; fx[o + 1] = y; fx[o + 2] = z; fx[o + 3] = s; fx[o + 4] = (rgb shr 16 and 255) / 255f; fx[o + 5] = (rgb shr 8 and 255) / 255f; fx[o + 6] = (rgb and 255) / 255f; fx[o + 7] = a; fx[o + 8] = kind; fx[o + 9] = angle; fx[o + 10] = flat; fx[o + 11] = 0f }
    fun clear() { ni = 0; nb = 0; nf = 0; fade = 0f; shiftX = 0f; shiftY = 0f; roll = 0f; room = true }
}

/** Les verres : deux couleurs de ruban, teinte du verre, et leur dessin (torsion, nombre, finesse, filets blancs). */
internal object Glass {
    class G(val a: Int, val b: Int, val k: Int, val twist: Float, val vanes: Float, val thin: Float, val lace: Float, val clay: Boolean = false)
    val ALL = arrayOf(
        G(0xE2402E, 0xF6B52C, 0xFFF4EA, 2.6f, 3f, 0.25f, 0.8f), G(0x1E66C8, 0x49C7D8, 0xE6F4FF, 2.2f, 2f, 0.05f, 0.7f), G(0x2C9A4B, 0xE9D43A, 0xEAFFEE, 3.0f, 3f, 0.30f, 0.0f), G(0x8A35B0, 0xF06FA6, 0xF8ECFF, 2.4f, 2f, 0.10f, 0.8f),
        G(0xF07A1E, 0xFFF0D2, 0xFFF3E2, 1.6f, 4f, 0.35f, 0.0f), G(0x12867E, 0xF2F0E2, 0xDCF7F0, 3.4f, 3f, 0.20f, 0.6f), G(0xC92A57, 0x34407E, 0xFFEBF0, 2.0f, 2f, 0.0f, 0.5f), G(0x2B3F9A, 0xF2A93B, 0xEAF0FF, 2.8f, 4f, 0.40f, 0.6f),
        // les mates (terre cuite peinte) : la couleur, et celle de la bande
        G(0xC4513A, 0xEFE3CB, 0xC4513A, 0f, 0f, 0f, 0f, true), G(0x2F6F8F, 0xEBD9B4, 0x2F6F8F, 0f, 0f, 0f, 0f, true), G(0xE0A23A, 0x7A3B2A, 0xE0A23A, 0f, 0f, 0f, 0f, true), G(0x5E8C5A, 0xF0E6D0, 0x5E8C5A, 0f, 0f, 0f, 0f, true), G(0xEADFC8, 0xB5483A, 0xEADFC8, 0f, 0f, 0f, 0f, true), G(0x7C5A94, 0xE9C46A, 0x7C5A94, 0f, 0f, 0f, 0f, true))
}

internal class MarbleEngine(private val say: (String) -> Unit = {}) {
    private class Prog(val id: Int) {
        private val loc = HashMap<String, Int>()
        operator fun get(n: String): Int = loc.getOrPut(n) { GLES30.glGetUniformLocation(id, n) }
        fun use() = GLES30.glUseProgram(id)
        fun f1(n: String, a: Float) = GLES30.glUniform1f(this[n], a)
        fun f2(n: String, a: Float, b: Float) = GLES30.glUniform2f(this[n], a, b)
        fun f3(n: String, a: Float, b: Float, c: Float) = GLES30.glUniform3f(this[n], a, b, c)
        fun f4(n: String, a: Float, b: Float, c: Float, d: Float) = GLES30.glUniform4f(this[n], a, b, c, d)
        fun f4(n: String, a: FloatArray) = GLES30.glUniform4f(this[n], a[0], a[1], a[2], a[3])
        fun m4(n: String, a: FloatArray) = GLES30.glUniformMatrix4fv(this[n], 1, false, a, 0)
        fun i1(n: String, a: Int) = GLES30.glUniform1i(this[n], a)
    }
    private class Gpu(val vao: Int, val vbo: Int, val ibo: Int, val count: Int)

    var tier = 2; private set
    private var viewW = 1; private var viewH = 1; private var fbW = 1; private var fbH = 1; private var ready = false; private val todo = ArrayDeque<() -> Unit>(); private val swap = ArrayDeque<() -> Unit>()
    private lateinit var pSolid: Prog; private lateinit var pGlass: Prog; private lateinit var pBall: Prog; private lateinit var pShadow: Prog; private lateinit var pFx: Prog; private lateinit var pDown: Prog; private lateinit var pBokeh: Prog; private lateinit var pGlow: Prog; private lateinit var pFinal: Prog
    private val gpu = HashMap<Mesh, Gpu>(); private var room: Mesh? = null; private var roomW = 0; private var roomH = 0; private lateinit var ballHi: Mesh; private lateinit var ballLo: Mesh; private var tex = 0; private var quad = 0; private var quadVao = 0; private var fxVbo = 0; private var fxVao = 0
    private var fboMs = 0; private var rbC = 0; private var rbD = 0; private var fboScene = 0; private var texScene = 0; private var rbD1 = 0; private val fboS = IntArray(4); private val texS = IntArray(4); private var fboSh = 0; private var texSh = 0; private var shSize = 1024
    private val vp = FloatArray(16); private val pr = FloatArray(16); private val vi = FloatArray(16); private val sh = FloatArray(16); private val shV = FloatArray(16); private val shP = FloatArray(16); private val idm = FloatArray(16).also { Matrix.setIdentityM(it, 0) }; private val ballV = FloatArray(32); private val ballC = FloatArray(32); private val v4 = FloatArray(4)
    private val fxBuf: FloatBuffer = ByteBuffer.allocateDirect(400 * 48).order(ByteOrder.nativeOrder()).asFloatBuffer(); private val fwd = FloatArray(3)
    val loaded get() = ready

    // ------------------------------------------------------------------ création
    fun create(t: Int) {
        tier = t; ready = false; gpu.clear(); todo.clear(); swap.clear(); fboScene = 0; fboMs = 0; fboSh = 0; room = null; tex = 0
        val q = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().also { it.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).position(0) }; quad = buffer(GLES30.GL_ARRAY_BUFFER, q, 32); fxVbo = buffer(GLES30.GL_ARRAY_BUFFER, null, 400 * 48)
        quadVao = vao(); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        fxVao = vao(); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fxVbo)
        for (i in 0..2) { GLES30.glEnableVertexAttribArray(i + 1); GLES30.glVertexAttribPointer(i + 1, 4, GLES30.GL_FLOAT, false, 48, i * 16); GLES30.glVertexAttribDivisor(i + 1, 1) }; GLES30.glBindVertexArray(0)
        todo += { pShadow = link(MarbleShaders.shadowVs(), MarbleShaders.shadowFs()) }; todo += { pGlass = link(MarbleShaders.solidVs(), MarbleShaders.glassFs()) }; todo += { pFx = link(MarbleShaders.fxVs(), MarbleShaders.fxFs()) }
        todo += { pDown = link(MarbleShaders.QUAD_VS, MarbleShaders.downFs()) }; todo += { pBokeh = link(MarbleShaders.QUAD_VS, MarbleShaders.bokehFs()) }; todo += { pGlow = link(MarbleShaders.QUAD_VS, MarbleShaders.glowFs()) }
        todo += lit(tier); todo += { ballHi = Looks.ball(40, 24); ballLo = Looks.ball(20, 12) }
    }
    private fun lit(t: Int): List<() -> Unit> = listOf({ pSolid = link(MarbleShaders.solidVs(), MarbleShaders.solidFs(t >= 1, t >= 2)) }, { pBall = link(MarbleShaders.ballVs(), MarbleShaders.ballFs(intArrayOf(5, 8, 11, 14)[t], t >= 2)) }, { pFinal = link(MarbleShaders.QUAD_VS, MarbleShaders.finalFs(MSAA[t] == 0, t >= 1)) })
    /** Un petit pas de chargement ; vrai tant qu'il en reste. */
    fun load(budget: Long = 9_000_000L): Boolean {
        if (ready) return false
        val t0 = System.nanoTime()
        while (todo.isNotEmpty()) { todo.removeFirst()(); if (System.nanoTime() - t0 > budget) return true }
        if (tex == 0) { val l = MarbleTextures.layers ?: return true; tex = textures(l); return true }
        ready = true; say("engine ready, tier $tier, ${GLES30.glGetString(GLES30.GL_RENDERER)}"); return false
    }
    fun quality(t: Int) { if (t == tier) return; val old = listOf(pSolid, pBall, pFinal); tier = t; swap.clear(); for (f in lit(t)) swap += f; swap += { for (p in old) GLES30.glDeleteProgram(p.id) }; while (swap.isNotEmpty()) swap.removeFirst()(); targets() }
    private fun compile(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s); val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) throw RuntimeException("shader: ${GLES30.glGetShaderInfoLog(s)}\n" + src.lines().mapIndexed { i, l -> "${i + 1}: ${l.take(110)}" }.joinToString("\n").take(3400)); return s
    }
    private fun link(vs: String, fs: String): Prog { val p = GLES30.glCreateProgram(); val a = compile(GLES30.GL_VERTEX_SHADER, vs); val b = compile(GLES30.GL_FRAGMENT_SHADER, fs); GLES30.glAttachShader(p, a); GLES30.glAttachShader(p, b); GLES30.glLinkProgram(p); val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0); if (ok[0] == 0) throw RuntimeException("link: " + GLES30.glGetProgramInfoLog(p)); GLES30.glDeleteShader(a); GLES30.glDeleteShader(b); return Prog(p) }
    private fun buffer(t: Int, d: java.nio.Buffer?, bytes: Int): Int { val id = IntArray(1); GLES30.glGenBuffers(1, id, 0); GLES30.glBindBuffer(t, id[0]); GLES30.glBufferData(t, bytes, d, if (d == null) GLES30.GL_DYNAMIC_DRAW else GLES30.GL_STATIC_DRAW); return id[0] }
    private fun vao(): Int { val id = IntArray(1); GLES30.glGenVertexArrays(1, id, 0); GLES30.glBindVertexArray(id[0]); return id[0] }
    private fun up(m: Mesh): Gpu = gpu.getOrPut(m) {
        m.verts.position(0); m.index.position(0); val a = vao(); val v = buffer(GLES30.GL_ARRAY_BUFFER, m.verts, m.nv * Mesh.STRIDE); val i = buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.index, m.ni * 4)
        for (k in 0..4) GLES30.glEnableVertexAttribArray(k); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 32, 0); GLES30.glVertexAttribPointer(1, 4, GLES30.GL_BYTE, true, 32, 12); GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, 32, 16); GLES30.glVertexAttribPointer(3, 4, GLES30.GL_UNSIGNED_BYTE, true, 32, 24); GLES30.glVertexAttribPointer(4, 4, GLES30.GL_UNSIGNED_BYTE, true, 32, 28)
        GLES30.glBindVertexArray(0); Gpu(a, v, i, m.ni)
    }
    private fun textures(l: Array<ByteBuffer>): Int {
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, id[0]); GLES30.glTexStorage3D(GLES30.GL_TEXTURE_2D_ARRAY, 10, GLES30.GL_RGBA8, MarbleTextures.T, MarbleTextures.T, MarbleTextures.LAYERS)
        for (k in l.indices) { l[k].position(0); GLES30.glTexSubImage3D(GLES30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, k, MarbleTextures.T, MarbleTextures.T, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, l[k]) }
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D_ARRAY); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        val ext = GLES30.glGetString(GLES30.GL_EXTENSIONS) ?: ""; if (tier >= 1 && ext.contains("texture_filter_anisotropic")) GLES30.glTexParameterf(GLES30.GL_TEXTURE_2D_ARRAY, 0x84FE, 4f); return id[0]
    }
    private fun texture(w: Int, h: Int): Int {
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0]); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        for ((a, b) in arrayOf(GLES30.GL_TEXTURE_WRAP_S to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_WRAP_T to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_MAG_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_MIN_FILTER to GLES30.GL_LINEAR)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, a, b); return id[0]
    }
    private fun target(t: Int): Int { val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, id[0]); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, t, 0); return id[0] }
    private fun rbo(fmt: Int, w: Int, h: Int, samples: Int): Int { val id = IntArray(1); GLES30.glGenRenderbuffers(1, id, 0); GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, id[0]); if (samples > 0) GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, samples, fmt, w, h) else GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, fmt, w, h); return id[0] }
    private fun check(w: String) { val s = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER); if (s != GLES30.GL_FRAMEBUFFER_COMPLETE) throw RuntimeException("$w: 0x${Integer.toHexString(s)}") }

    fun resize(w: Int, h: Int) { viewW = max(1, w); viewH = max(1, h); targets() }
    private fun targets() {
        if (fboScene != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(fboScene), 0); GLES30.glDeleteTextures(1, intArrayOf(texScene), 0); GLES30.glDeleteRenderbuffers(1, intArrayOf(rbD1), 0); GLES30.glDeleteFramebuffers(4, fboS, 0); GLES30.glDeleteTextures(4, texS, 0); GLES30.glDeleteFramebuffers(1, intArrayOf(fboSh), 0); GLES30.glDeleteTextures(1, intArrayOf(texSh), 0); if (fboMs != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(fboMs), 0); GLES30.glDeleteRenderbuffers(2, intArrayOf(rbC, rbD), 0); fboMs = 0 } }
        val k = min(SCALE[tier], sqrt(floatArrayOf(0.8e6f, 1.3e6f, 2.0e6f, 3.2e6f)[tier] / (viewW.toFloat() * viewH))); fbW = max(32, (viewW * k).toInt()); fbH = max(32, (viewH * k).toInt())
        texScene = texture(fbW, fbH); fboScene = target(texScene); rbD1 = rbo(GLES30.GL_DEPTH_COMPONENT24, fbW, fbH, 0); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbD1); check("scene")
        if (MSAA[tier] > 0) { val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); fboMs = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboMs); rbC = rbo(GLES30.GL_RGBA8, fbW, fbH, MSAA[tier]); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, rbC); rbD = rbo(GLES30.GL_DEPTH_COMPONENT24, fbW, fbH, MSAA[tier]); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbD); check("msaa") }
        for (i in 0..3) { val d = if (i < 2) 2 else 8; texS[i] = texture(max(8, fbW / d), max(8, fbH / d)); fboS[i] = target(texS[i]) }
        shSize = SHADOW[tier]; val id = IntArray(1); GLES30.glGenTextures(1, id, 0); texSh = id[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texSh); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, shSize, shSize, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null)
        for ((a, b) in arrayOf(GLES30.GL_TEXTURE_MIN_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_MAG_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_WRAP_S to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_WRAP_T to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_COMPARE_MODE to GLES30.GL_COMPARE_REF_TO_TEXTURE, GLES30.GL_TEXTURE_COMPARE_FUNC to GLES30.GL_LEQUAL)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, a, b)
        GLES30.glGenFramebuffers(1, id, 0); fboSh = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboSh); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, texSh, 0); GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0); check("shadow"); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    // ------------------------------------------------------------------ caméra
    /** Prépare les matrices de [f] pour une image de [w] sur [h] ; sert aussi à viser du doigt. */
    fun lens(f: Frame, asp: Float, out: FloatArray = vp) {
        val e = f.eye; val l = f.look; Matrix.setLookAtM(vi, 0, e[0], e[1], e[2], l[0], l[1], l[2], sn(f.roll), cs(f.roll), 0f); val t = tan(f.fov * 0.5f * PIF / 180f); val th = if (asp < 1f) t / asp * min(1f, asp / 1f) else t; val top = NEAR * th; val sx = -f.shiftX * 2f * top * asp; val sy = -f.shiftY * 2f * top
        Matrix.frustumM(pr, 0, -top * asp + sx, top * asp + sx, -top + sy, top + sy, NEAR, 90f); Matrix.multiplyMM(out, 0, pr, 0, vi, 0)
    }

    // ------------------------------------------------------------------ une image
    fun draw(f: Frame) { lens(f, viewW / viewH.toFloat()); shadows(f); scene(f, if (fboMs != 0) fboMs else fboScene, fbW, fbH, true); if (fboMs != 0) { GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboMs); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fboScene); GLES30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST) }; post(f) }

    private fun shadows(f: Frame) {
        val r = f.shR; Matrix.setLookAtM(shV, 0, f.shAt[0] + SUN[0] * 20f, f.shAt[1] + SUN[1] * 20f, f.shAt[2] + SUN[2] * 20f, f.shAt[0], f.shAt[1], f.shAt[2], 0f, 1f, 0f)
        // l'ombre avance par pas entiers de sa carte : elle ne grouille pas
        val px = 2f * r / shSize; v4[0] = 0f; v4[1] = 0f; v4[2] = 0f; v4[3] = 1f; val o = FloatArray(4); Matrix.multiplyMV(o, 0, shV, 0, v4, 0); val dx = o[0] - Math.round(o[0] / px) * px; val dy = o[1] - Math.round(o[1] / px) * px
        Matrix.orthoM(shP, 0, -r + dx, r + dx, -r + dy, r + dy, 1f, 45f); Matrix.multiplyMM(sh, 0, shP, 0, shV, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboSh); GLES30.glViewport(0, 0, shSize, shSize); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(1.6f, 3f)
        pShadow.use(); pShadow.m4("uVp", sh)
        for (i in 0 until f.ni) { val it = f.items[i]; if (it.alpha < 0.95f) continue; val m = (if (it.what == 0) it.look.solid else it.look.part) ?: continue; if (kotlin.math.hypot(it.cx - f.shAt[0], it.cy - f.shAt[1]) > r * 1.5f + it.r) continue; pShadow.m4("uM", it.m); mesh(m) }
        if (f.many) for (i in 0 until f.nb) { val b = f.balls[i]; one.fill(0f); one[0] = b.r; one[5] = b.r; one[10] = b.r; one[12] = b.x; one[13] = b.y; one[14] = b.z; one[15] = 1f; pShadow.m4("uM", one); mesh(ballLo) }
        if (f.room) { room(f)?.let { pShadow.m4("uM", idm); mesh(it) } }
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
    }
    private fun room(f: Frame): Mesh? { if (room == null || roomW != f.bw || roomH != f.bh) { room?.let { o -> gpu.remove(o)?.let { GLES30.glDeleteBuffers(2, intArrayOf(it.vbo, it.ibo), 0); GLES30.glDeleteVertexArrays(1, intArrayOf(it.vao), 0) } }; room = Looks.room(f.bw, f.bh); roomW = f.bw; roomH = f.bh }; return room }
    private fun mesh(m: Mesh) { val g = up(m); GLES30.glBindVertexArray(g.vao); GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_INT, 0) }

    private fun common(p: Prog, f: Frame) {
        p.use(); p.m4("uVp", vp); p.f3("uEye", f.eye[0], f.eye[1], f.eye[2]); p.f3("uSun", SUN[0], SUN[1], SUN[2]); p.f4("uFocus", fwd[0], fwd[1], fwd[2], f.focus); p.f2("uCoc", f.free, f.blur); p.m4("uSh", sh); p.f4("uShP", 1f / shSize, 2.2f * f.shR / shSize, 0.0006f, 0f); p.f2("uRoom", f.bw.toFloat(), f.bh.toFloat()); p.i1("uShT", 1); p.i1("uTex", 0)
        GLES30.glUniform4fv(p["uBall"], 8, ballV, 0); GLES30.glUniform4fv(p["uBallC"], 8, ballC, 0); p.i1("uBalls", near)
    }
    private var near = 0; private val one = FloatArray(16)
    /** Les billes les plus proches du regard : leur ombre est calculée exactement. */
    private fun nearest(f: Frame) {
        near = 0; if (f.many) return; val most = intArrayOf(3, 4, 6, 8)[tier]; val used = BooleanArray(f.nb)
        repeat(min(most, f.nb)) { var b = -1; var d = 9e9f; for (i in 0 until f.nb) if (!used[i]) { val m = f.balls[i]; val x = m.x - f.look[0]; val y = m.y - f.look[1]; val e = x * x + y * y; if (e < d) { d = e; b = i } }
            if (b >= 0) { used[b] = true; val m = f.balls[b]; val o = near * 4; ballV[o] = m.x; ballV[o + 1] = m.y; ballV[o + 2] = m.z; ballV[o + 3] = BR; val g = Glass.ALL[m.look % Glass.ALL.size]; for (k in 0..2) { val s = 16 - 8 * k; ballC[o + k] = lin(((g.a shr s and 255) * 0.35f + (g.b shr s and 255) * 0.35f + (g.k shr s and 255) * 0.3f) / 255f) }; near++ } }
    }
    private fun lin(c: Float) = c * c * (0.35f + 0.65f * c)

    private fun scene(f: Frame, fbo: Int, w: Int, h: Int, all: Boolean) {
        val dx = f.look[0] - f.eye[0]; val dy = f.look[1] - f.eye[1]; val dz = f.look[2] - f.eye[2]; val l = sqrt(dx * dx + dy * dy + dz * dz); fwd[0] = dx / l; fwd[1] = dy / l; fwd[2] = dz / l; nearest(f)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo); GLES30.glViewport(0, 0, w, h); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_CULL_FACE)
        if (all) GLES30.glClearColor(0.80f, 0.79f, 0.74f, 1f) else GLES30.glClearColor(0f, 0f, 0f, 0f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texSh); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, tex)
        val p = pSolid; common(p, f); p.f1("uAlpha", if (all) 1f else 1f)
        var ghosts = 0
        for (i in 0 until f.ni) { val it = f.items[i]; if (it.alpha < 0.95f) { ghosts++; continue }; val m = (if (it.what == 0) it.look.solid else it.look.part) ?: continue; if (!seen(f, it)) continue; solid(p, it, m) }
        if (f.room) room(f)?.let { p.f4("uGlow", 0f, 0f, 0f, 0f); p.f4("uTint", 0f, 0f, 0f, 0f); p.m4("uM", idm); mesh(it) }
        if (f.nb > 0) balls(f)
        // verres, puis pièces fantômes et lueurs
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glDepthMask(false); GLES30.glBlendFuncSeparate(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA, if (all) GLES30.GL_ZERO else GLES30.GL_ONE, if (all) GLES30.GL_ONE else GLES30.GL_ONE_MINUS_SRC_ALPHA)
        val g = pGlass; common(g, f); g.f4("uTint", 0f, 0f, 0f, 0f); GLES30.glEnable(GLES30.GL_CULL_FACE)
        for (i in 0 until f.ni) { val it = f.items[i]; val m = it.look.glass ?: continue; if (it.what != 0 || !seen(f, it)) continue; val flip = it.m[0] * it.m[5] - it.m[1] * it.m[4] < 0f; g.m4("uM", it.m); g.f4("uGlow", it.glow); g.f1("uAlpha", it.alpha)
            for (side in 0..1) { GLES30.glCullFace(if ((side == 0) != flip) GLES30.GL_FRONT else GLES30.GL_BACK); g.f1("uBack", if (side == 0) 0.55f else 1f); mesh(m) } }
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        if (ghosts > 0) { GLES30.glDepthMask(true); GLES30.glBlendFuncSeparate(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE); common(p, f); for (i in 0 until f.ni) { val it = f.items[i]; if (it.alpha >= 0.95f) continue; val m = (if (it.what == 0) it.look.solid else it.look.part) ?: continue; p.f1("uAlpha", it.alpha); solid(p, it, m) }; GLES30.glDepthMask(false) }
        if (f.nf > 0) {
            GLES30.glBlendFuncSeparate(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE); val q = pFx; q.use(); q.m4("uVp", vp); q.f3("uRt", vi[0], vi[4], vi[8]); q.f3("uUp", vi[1], vi[5], vi[9]); fxBuf.position(0); fxBuf.put(f.fx, 0, f.nf * 12); fxBuf.position(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fxVbo); GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, f.nf * 48, fxBuf); GLES30.glBindVertexArray(fxVao); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, f.nf)
        }
        GLES30.glBindVertexArray(0); GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND)
    }
    private fun solid(p: Prog, it: Frame.Item, m: Mesh) { p.m4("uM", it.m); p.f4("uGlow", it.glow); val c = it.tint; p.f4("uTint", (c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f, if (c != 0) 1f else 0f); mesh(m) }
    private fun balls(f: Frame) {
        val p = pBall; common(p, f)
        for (i in 0 until f.nb) {
            val b = f.balls[i]; if (b.r < 0.01f || !vis(b.x, b.y, b.z, b.r)) continue; val g = Glass.ALL[b.look % Glass.ALL.size]; p.f4("uC", b.x, b.y, b.z, b.r); p.f1("uClay", if (g.clay) 1f else 0f); p.f4("uQ", b.q); p.f3("uA", ch(g.a, 16), ch(g.a, 8), ch(g.a, 0)); p.f3("uB", ch(g.b, 16), ch(g.b, 8), ch(g.b, 0)); p.f3("uK", ch(g.k, 16), ch(g.k, 8), ch(g.k, 0)); p.f4("uType", g.twist, g.vanes, g.thin, g.lace); p.f3("uUnder", 0.62f, 0.42f, 0.25f); p.f4("uGlow", 1f, 0.92f, 0.7f, b.glow)
            val d = sqrt((b.x - f.eye[0]).let { it * it } + (b.y - f.eye[1]).let { it * it } + (b.z - f.eye[2]).let { it * it }); mesh(if (d < 9f) ballHi else ballLo)
        }
    }
    private fun ch(c: Int, s: Int) = lin((c shr s and 255) / 255f)
    private fun seen(f: Frame, i: Frame.Item) = vis(i.cx, i.cy, -0.4f, i.r)
    private fun vis(x: Float, y: Float, z: Float, r: Float): Boolean {
        val w = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]; if (w < -r) return false; val cx = vp[0] * x + vp[4] * y + vp[8] * z + vp[12]; val cy = vp[1] * x + vp[5] * y + vp[9] * z + vp[13]; val kx = sqrt(vp[0] * vp[0] + vp[4] * vp[4] + vp[8] * vp[8]) * r + r; val ky = sqrt(vp[1] * vp[1] + vp[5] * vp[5] + vp[9] * vp[9]) * r + r
        return kotlin.math.abs(cx) < w + kx && kotlin.math.abs(cy) < w + ky
    }

    private fun post(f: Frame) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glBindVertexArray(quadVao); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); val hw = max(8, fbW / 2); val hh = max(8, fbH / 2); val gw = max(8, fbW / 8); val gh = max(8, fbH / 8)
        fun pass(p: Prog, fbo: Int, w: Int, h: Int, t: Int) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo); GLES30.glViewport(0, 0, w, h); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4) }
        pDown.use(); pDown.f2("uPx", 1f / fbW, 1f / fbH); pass(pDown, fboS[0], hw, hh, texScene)
        if (tier >= 1) { pBokeh.use(); pBokeh.f2("uPx", 1f / hw, 1f / hh); pBokeh.f1("uR", hh.coerceAtMost(hw) * 0.030f); pass(pBokeh, fboS[1], hw, hh, texS[0]) }
        pGlow.use(); pGlow.f1("uCut", 0.80f); pGlow.f2("uD", 1.2f / gw, 0f); pass(pGlow, fboS[2], gw, gh, texS[0]); pGlow.f1("uCut", 0.0f); pGlow.f2("uD", 0f, 1.2f / gh); pass(pGlow, fboS[3], gw, gh, texS[2])
        val p = pFinal; p.use(); p.i1("uT", 0); p.i1("uB", 1); p.i1("uG", 2); p.f2("uPx", 1f / fbW, 1f / fbH); p.f1("uAsp", viewW / viewH.toFloat()); p.f4("uFade", (f.fadeRgb shr 16 and 255) / 255f, (f.fadeRgb shr 8 and 255) / 255f, (f.fadeRgb and 255) / 255f, f.fade)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texS[1]); GLES30.glActiveTexture(GLES30.GL_TEXTURE2); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texS[3]); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); pass(p, 0, viewW, viewH, texScene); GLES30.glBindVertexArray(0)
    }

    /** Dessine une petite image à part (une pièce sur fond transparent, ou une machine entière) : octets RGBA, de bas en haut. */
    fun picture(f: Frame, w: Int, h: Int, clear: Boolean): ByteBuffer {
        val s = 2; val t = texture(w * s, h * s); val fbo = target(t); val d = rbo(GLES30.GL_DEPTH_COMPONENT24, w * s, h * s, 0); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, d); check("picture"); val small = texture(w, h); val fbo2 = target(small)
        lens(f, w / h.toFloat()); shadows(f); val keep = f.blur; f.blur = 0f; if (clear) f.free = -1f; val b = f.blur; if (clear) f.blur = 1f; scene(f, fbo, w * s, h * s, !clear); f.blur = b; f.blur = keep
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fbo); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fbo2); GLES30.glBlitFramebuffer(0, 0, w * s, h * s, 0, 0, w, h, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_LINEAR); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo2)
        val o = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder()); GLES30.glReadPixels(0, 0, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, o); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glDeleteFramebuffers(2, intArrayOf(fbo, fbo2), 0); GLES30.glDeleteTextures(2, intArrayOf(t, small), 0); GLES30.glDeleteRenderbuffers(1, intArrayOf(d), 0); o.position(0); return o
    }

    /** Après une petite image : la carte d'ombre et l'optique redeviennent celles de la scène à l'image suivante. */
    fun restore() { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, viewW, viewH) }

    companion object {
        const val NEAR = 0.35f
        val SUN = floatArrayOf(-0.44f, 0.55f, 0.71f).let { a -> val l = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]); floatArrayOf(a[0] / l, a[1] / l, a[2] / l) }
        private val SCALE = floatArrayOf(0.55f, 0.70f, 0.85f, 1f); private val MSAA = intArrayOf(0, 0, 4, 4); private val SHADOW = intArrayOf(1024, 1536, 2048, 2560)
    }
}
