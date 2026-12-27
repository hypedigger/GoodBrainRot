package com.goodbrainrot.app.ui.boa

import android.opengl.GLES30
import android.opengl.Matrix
import com.goodbrainrot.app.ui.broom.BMesh
import com.goodbrainrot.app.ui.broom.Kind
import com.goodbrainrot.app.ui.broom.Loom
import com.goodbrainrot.app.ui.broom.PIF
import com.goodbrainrot.app.ui.broom.cs
import com.goodbrainrot.app.ui.broom.sn
import com.goodbrainrot.app.ui.broom.step01
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotGl
import com.goodbrainrot.app.ui.mascot.MascotShaders
import com.goodbrainrot.app.ui.mascot.MascotSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// « Boa glouton » — le moteur d'image, sans rien d'Android que les appels OpenGL ES 3.0 (il tourne aussi sur un banc, sur PC).
//
// Une image : 1) la trace et l'ombre proche du corps, dessinées à plat dans deux cartes du jardin ; 2) la carte d'ombre ; 3) la scène :
// mascotte, boa, décor, sable ; 4) halo et étalonnage. La scène ([BoaShot]) est remplie par le metteur en scène ([BoaStage]).
// ===========================================================================
internal class BoaShot {
    val eye = floatArrayOf(0f, 13f, 9f); val look = floatArrayOf(0f, 0f, 0f); var fov = 32f; var time = 0f; var fade = 0f; var fadeRgb = 0x2B2018
    val key = floatArrayOf(-0.60f, 0.72f, -0.36f); val keyC = floatArrayOf(2.30f, 1.90f, 1.42f); val sky = floatArrayOf(0.34f, 0.36f, 0.43f); val gnd = floatArrayOf(0.24f, 0.18f, 0.13f); val shAt = floatArrayOf(0f, 0f, 0f); var shR = 11f
    /** Le lieu : couleur du sable, neige, lanternes, teinte des clairs, fond. */
    val sand = floatArrayOf(1f, 1f, 1f); var snow = 0f; val lampC = FloatArray(3); val hi = floatArrayOf(1.04f, 1f, 0.93f); val bg = floatArrayOf(0.10f, 0.09f, 0.06f)
    fun wear(p: BoaPlace) { p.key.copyInto(key); p.keyC.copyInto(keyC); p.sky.copyInto(sky); p.gnd.copyInto(gnd); p.sand.copyInto(sand); snow = p.snow; p.lamp.copyInto(lampC); p.hi.copyInto(hi); p.bg.copyInto(bg); fadeRgb = p.fade }
    /** Une lumière au sol. */
    fun lamp(x: Float, z: Float, r: Float, a: Float) { if (nn >= NEAR || a <= 0f) return; val o = nn++ * 4; near[o] = x; near[o + 1] = z; near[o + 2] = -a; near[o + 3] = r }
    /** Le chemin du corps : quatre rangées de [BoaShaders.RINGS] (voir le shader). [rings] : combien servent. */
    val path = FloatArray(BoaShaders.RINGS * 4 * 4); var rings = 0
    /** Mâchoires (haut, bas), regards, paupière et pupille, éclat posé sur la peau. */
    val see = FloatArray(3); val jaw = FloatArray(4); val gaze = floatArrayOf(-0.3f, 0.35f, 1f, 0f, 0.3f, 0.35f, 1f, 0f); val lid = floatArrayOf(0f, 0.42f, 0f, 0f); val hurt = FloatArray(4)
    /** La trace : des tronçons (x, z, travers, 0) et (sens x, z, force, 0), quatre sommets chacun, à poser cette fois-ci. */
    val rake = FloatArray(RAKE * 32); var nr = 0; var wipe = false
    /** Ronds du corps pour l'ombre proche. */
    val near = FloatArray(NEAR * 4); var nn = 0
    val inst = FloatArray(MAX * INST); val kind = IntArray(MAX); var ni = 0
    fun put(k: Kind, x: Float, y: Float, z: Float, s: Float, qx: Float, qy: Float, qz: Float, qw: Float, tint: Int = 0xFFFFFF, stretch: Float = 1f, phase: Float = 0f, glow: Float = 0f) {
        if (ni >= MAX || s <= 0f) return; val o = ni * INST; kind[ni++] = k.index; inst[o] = x; inst[o + 1] = y; inst[o + 2] = z; inst[o + 3] = s; inst[o + 4] = qx; inst[o + 5] = qy; inst[o + 6] = qz; inst[o + 7] = qw
        inst[o + 8] = Float.fromBits(((tint shr 16) and 255) or (tint and 0xFF00) or ((tint and 255) shl 16) or (126 shl 24)); inst[o + 9] = stretch; inst[o + 10] = phase; inst[o + 11] = glow
    }
    /** Vignettes : place, taille, couleur, force, sorte, angle, largeur, hasard. */
    val fx = FloatArray(FX * 12); var nf = 0
    fun spark(kind: Int, x: Float, y: Float, z: Float, s: Float, rgb: Int, a: Float, angle: Float = 0f, wide: Float = 1f, seed: Float = 0f) { if (nf >= FX || a <= 0.004f) return; val o = nf++ * 12; fx[o] = x; fx[o + 1] = y; fx[o + 2] = z; fx[o + 3] = s; for (k in 0..2) fx[o + 4 + k] = ((rgb shr (16 - 8 * k)) and 255) / 255f; fx[o + 7] = a; fx[o + 8] = kind.toFloat(); fx[o + 9] = angle; fx[o + 10] = wide; fx[o + 11] = seed }
    /** Le héros : son repère complet dans le monde (droite, haut, avant, place). */
    var hero: Mascot? = null; val heroM = FloatArray(16); var heroS = 0.78f
    fun clear() { ni = 0; nf = 0; nr = 0; nn = 0; wipe = false }
    companion object { const val INST = 12; const val MAX = 400; const val FX = 400; const val RAKE = 128; const val NEAR = 420; const val PUFF = 0; const val DROP = 1; const val STAR = 2; const val HALO = 3; const val FLAKE = 4 }
}

private class HeroGl : MascotGl() {
    val sun = FloatArray(4); val sunC = FloatArray(4); val sky = FloatArray(4); val gnd = FloatArray(4); private var skip = false
    init { inScene = true }
    override fun programs() = listOf(Triple(MascotSink.SOLID, MascotShaders.VERT, BoaShaders.HERO_FRAG), Triple(MascotSink.GLASS, MascotShaders.VERT, MascotShaders.GLASS_FRAG), Triple(MascotSink.SHADOW, MascotShaders.SHADOW_VERT, MascotShaders.SHADOW_FRAG))
    override fun state(kind: Int) { super.state(kind); skip = kind == MascotSink.SHADOW; if (kind == MascotSink.SOLID) { v("uSunL", sun); v("uSunC", sunC); v("uSkyA", sky); v("uGndA", gnd) } }
    private fun v(n: String, a: FloatArray) = vec(n, a[0], a[1], a[2], a[3])
    override fun draw(mesh: String) { if (!skip) super.draw(mesh) }
}
private class HeroShade : MascotGl() {
    private var skip = false
    override fun programs() = listOf(MascotSink.SOLID, MascotSink.GLASS, MascotSink.SHADOW).map { Triple(it, MascotShaders.VERT, "precision mediump float; void main() { gl_FragColor = vec4(1.0); }") }
    override fun state(kind: Int) { skip = kind != MascotSink.SOLID }
    override fun draw(mesh: String) { if (!skip) super.draw(mesh) }
}

internal class BoaEngine(private var scene: BoaScene, private val say: (String) -> Unit = {}) {
    private class Prog(val id: Int) {
        private val loc = HashMap<String, Int>()
        operator fun get(n: String): Int = loc.getOrPut(n) { GLES30.glGetUniformLocation(id, n) }
        fun use() = GLES30.glUseProgram(id)
        fun f1(n: String, a: Float) = GLES30.glUniform1f(this[n], a)
        fun f2(n: String, a: Float, b: Float) = GLES30.glUniform2f(this[n], a, b)
        fun f3(n: String, a: Float, b: Float, c: Float) = GLES30.glUniform3f(this[n], a, b, c)
        fun f3(n: String, a: FloatArray) = GLES30.glUniform3f(this[n], a[0], a[1], a[2])
        fun f4(n: String, a: Float, b: Float, c: Float, d: Float) = GLES30.glUniform4f(this[n], a, b, c, d)
        fun f4(n: String, a: FloatArray) = GLES30.glUniform4f(this[n], a[0], a[1], a[2], a[3])
        fun m4(n: String, a: FloatArray) = GLES30.glUniformMatrix4fv(this[n], 1, false, a, 0)
        fun i1(n: String, a: Int) = GLES30.glUniform1i(this[n], a)
    }
    private class Gpu(val vao: Int, val count: Int, val buf: IntArray)
    private var g = scene.garden; private val mapW = 1f / (g.ex1 - g.ex0); private val mapH = 1f / (g.ez1 - g.ez0)
    var tier = 2; private set
    private var viewW = 1; private var viewH = 1; private var fbW = 1; private var fbH = 1; private var ready = false; private val todo = ArrayDeque<() -> Unit>()
    private lateinit var pSolid: Prog; private lateinit var pThin: Prog; private lateinit var pSand: Prog; private lateinit var pBody: Prog; private lateinit var pHead: Prog; private lateinit var pEye: Prog; private lateinit var pShadow: Prog; private lateinit var pBodySh: Prog; private lateinit var pHeadSh: Prog; private lateinit var pEyeSh: Prog; private lateinit var pRake: Prog; private lateinit var pNear: Prog; private lateinit var pFade: Prog; private lateinit var pFx: Prog; private lateinit var pDown: Prog; private lateinit var pBlur: Prog; private lateinit var pFinal: Prog
    private val gpu = HashMap<BMesh, Gpu>(); private var tex = 0; private var texField = 0; private var texTrail = 0; private var fboTrail = 0; private var trW = 1; private var trH = 1; private var texNear = 0; private var fboNear = 0; private var nrW = 1; private var nrH = 1; private var texPath = 0; private var quadVao = 0; private var instVbo = 0; private var fxVbo = 0; private var fxVao = 0; private var nearVbo = 0; private var nearVao = 0; private var rakeVbo = 0; private var rakeVao = 0
    private var bodyVao = 0; private var bodyN = 0; private var headVao = 0; private var eyeVao = 0; private var moss: BMesh? = null
    private var fboMs = 0; private var rbC = 0; private var rbD = 0; private var fboScene = 0; private var texScene = 0; private var rbD1 = 0; private val fboS = IntArray(2); private val texS = IntArray(2); private var fboSh = 0; private var texSh = 0; private var shSize = 1024
    private val vp = FloatArray(16); private val pr = FloatArray(16); private val vi = FloatArray(16); private val sh = FloatArray(16); private val shV = FloatArray(16); private val shP = FloatArray(16); private val v4 = FloatArray(8); private val planes = FloatArray(24); private val hvp = FloatArray(16); private val hinv = FloatArray(16); private val key = FloatArray(3)
    private fun floats(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    // le décor fixe est rangé par sorte ; ce qui bouge vient de l'image
    private var pl = scene.plants; private var total = pl.size + BoaShot.MAX; private var instBuf = floats(total * BoaShot.INST * 2); private var sorted = FloatArray(total * BoaShot.INST * 2); private var slot = IntArray(total); private var sslot = IntArray(total); private var cnt = IntArray(0); private var start = IntArray(0); private var fill = IntArray(0)
    private val fxBuf = floats(BoaShot.FX * 12); private val pathBuf = floats(BoaShaders.RINGS * 16); private val rakeBuf = floats(BoaShot.RAKE * 32); private val nearBuf = floats(BoaShot.NEAR * 4)
    private val heroGl = HeroGl(); private val heroSh = HeroShade(); private var faint = 0f; private var lastT = 0f; private var bornNs = 0L
    val loaded get() = ready
    /** Triangles et tracés de la dernière image, pour les mesures. */
    var tris = 0; private set
    var calls = 0; private set

    // ------------------------------------------------------------------ création
    fun create(t: Int) {
        tier = t; ready = false; bornNs = System.nanoTime(); gpu.clear(); todo.clear(); fboScene = 0; fboMs = 0; tex = 0; headVao = 0; val n = BoaProps.ALL.size; cnt = IntArray(n * 2); start = IntArray(n * 2); fill = IntArray(n * 2)
        val q = floats(8).also { it.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).position(0) }; val quad = buffer(GLES30.GL_ARRAY_BUFFER, q, 32); fxVbo = buffer(GLES30.GL_ARRAY_BUFFER, null, BoaShot.FX * 48); instVbo = buffer(GLES30.GL_ARRAY_BUFFER, null, 64); nearVbo = buffer(GLES30.GL_ARRAY_BUFFER, null, BoaShot.NEAR * 16); rakeVbo = buffer(GLES30.GL_ARRAY_BUFFER, null, BoaShot.RAKE * 128)
        fun quads(vbo: Int, k: Int): Int { val a = vao(); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0); if (vbo != 0) { GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo); for (i in 0 until k) { GLES30.glEnableVertexAttribArray(i + 1); GLES30.glVertexAttribPointer(i + 1, 4, GLES30.GL_FLOAT, false, k * 16, i * 16); GLES30.glVertexAttribDivisor(i + 1, 1) } }; GLES30.glBindVertexArray(0); return a }
        quadVao = quads(0, 0); fxVao = quads(fxVbo, 3); nearVao = quads(nearVbo, 1)
        rakeVao = vao(); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, rakeVbo); for (i in 0..1) { GLES30.glEnableVertexAttribArray(i); GLES30.glVertexAttribPointer(i, 4, GLES30.GL_FLOAT, false, 32, i * 16) }; val six = ByteBuffer.allocateDirect(BoaShot.RAKE * 24).order(ByteOrder.nativeOrder()); for (i in 0 until BoaShot.RAKE) { val b = i * 4; six.putInt(b).putInt(b + 1).putInt(b + 2).putInt(b + 2).putInt(b + 1).putInt(b + 3) }; six.position(0); buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, six, BoaShot.RAKE * 24); GLES30.glBindVertexArray(0)
        body(); maps()
        val s = BoaShaders; todo += { pShadow = link(s.solidShadowVs(), s.NONE_FS) }; todo += { pBodySh = link(s.bodyVs(true), s.NONE_FS); pHeadSh = link(s.headVs(true), s.NONE_FS); pEyeSh = link(s.eyeVs(true), s.NONE_FS) }; todo += { pRake = link(s.trailVs(), s.trailFs()); pNear = link(s.nearVs(), s.nearFs()); pFade = link(s.QUAD_VS, s.fadeFs()) }; todo += { pFx = link(s.fxVs(), s.fxFs()) }; todo += { pDown = link(s.QUAD_VS, s.downFs()); pBlur = link(s.QUAD_VS, s.blurFs()) }; todo += { heroGl.create() }; todo += { heroSh.create() }; todo += lit(tier); todo += { moss = scene.carpet }
    }
    /** Change de jardin, l'écran voilé : le terrain a la même taille, seules les cartes, la mousse et les plantations changent. */
    fun place(s: BoaScene) {
        if (s === scene) return; val old = moss; scene = s; g = s.garden; pl = s.plants; if (pl.size + BoaShot.MAX > total) { total = pl.size + BoaShot.MAX; instBuf = floats(total * BoaShot.INST * 2); sorted = FloatArray(total * BoaShot.INST * 2); slot = IntArray(total); sslot = IntArray(total) }
        val f = s.field; GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texField); GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, f.w, f.h, GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, s.halves)
        old?.let { m -> gpu.remove(m)?.let { q -> GLES30.glDeleteVertexArrays(1, intArrayOf(q.vao), 0); GLES30.glDeleteBuffers(2, q.buf, 0) } }; moss = s.carpet; up(s.carpet)
    }
    private fun lit(t: Int): List<() -> Unit> { val s = BoaShaders; val soft = t >= 1; val fine = t >= 1; return listOf({ pSolid = link(s.solidVs(), s.solidFs(soft, fine, false)) }, { pThin = link(s.solidVs(), s.solidFs(false, fine, true)) }, { pSand = link(s.sandVs(), s.sandFs(soft, fine)) }, { pBody = link(s.bodyVs(false), s.skinFs(soft, fine, false)) }, { pHead = link(s.headVs(false), s.skinFs(soft, fine, true)) }, { pEye = link(s.eyeVs(false), s.eyeFs(soft, fine)) }, { pFinal = link(s.QUAD_VS, s.finalFs(MSAA[t] == 0)) }) }
    private fun gen(): Int { val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0]); return id[0] }
    private fun params(f: Int) { GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, f); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, f) }

    private fun body() {
        val r = BoaShaders.RINGS; val s = BoaShaders.SIDES; val v = floats(r * (s + 1) * 2); for (i in 0 until r) for (k in 0..s) v.put(i.toFloat()).put(2f * PIF * k / s); v.position(0); val x = ByteBuffer.allocateDirect((r - 1) * s * 24).order(ByteOrder.nativeOrder())
        for (i in 0 until r - 1) for (k in 0 until s) { val a = i * (s + 1) + k; val b = a + s + 1; x.putInt(a).putInt(a + 1).putInt(b).putInt(b).putInt(a + 1).putInt(b + 1) }; x.position(0); bodyN = s * 6
        bodyVao = vao(); buffer(GLES30.GL_ARRAY_BUFFER, v, r * (s + 1) * 8); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0); buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, x, (r - 1) * s * 24); GLES30.glBindVertexArray(0)
        texPath = gen(); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA32F, r, 4, 0, GLES30.GL_RGBA, GLES30.GL_FLOAT, null); params(GLES30.GL_NEAREST)
    }
    /** Les cartes du jardin : distances, traces, ombre proche. */
    private fun maps() {
        val f = scene.field; val b = scene.halves; texField = gen(); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, f.w, f.h, 0, GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, b); params(GLES30.GL_LINEAR)
        val w = g.ex1 - g.ex0; val h = g.ez1 - g.ez0; trW = if (tier >= 2) 2048 else 1280; trH = (trW * h / w).toInt(); texTrail = texture(trW, trH); fboTrail = target(texTrail); GLES30.glClearColor(0.5f, 0.5f, 0.5f, 0f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        nrW = 256; nrH = (256 * h / w).toInt(); texNear = texture(nrW, nrH); fboNear = target(texNear)
    }
    /** Un petit pas de chargement ; vrai tant qu'il en reste. */
    fun load(budget: Long = 9_000_000L): Boolean {
        if (ready) return false; val t0 = System.nanoTime()
        while (todo.isNotEmpty()) { todo.removeFirst()(); if (System.nanoTime() - t0 > budget) return true }
        if (tex == 0) { val l = BoaTextures.layers ?: return true; tex = textures(l); return true }
        if (!BoaProps.ready) return true
        moss?.let { if (it !in gpu) { up(it); return true } }; for (k in BoaProps.ALL) { val m = k.near!!; if (m !in gpu) { up(m); if (System.nanoTime() - t0 > budget) return true } }
        if (headVao == 0) {
            headVao = vao(); buffer(GLES30.GL_ARRAY_BUFFER, BoaHead.mesh!!.also { it.position(0) }, BoaHead.mesh!!.capacity()); for (i in 0..2) GLES30.glEnableVertexAttribArray(i); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 32, 0); GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 32, 12); GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, 32, 24); buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, BoaHead.ix!!.also { it.position(0) }, BoaHead.ni * 4); GLES30.glBindVertexArray(0)
            eyeVao = vao(); buffer(GLES30.GL_ARRAY_BUFFER, BoaHead.eye!!.also { it.position(0) }, BoaHead.eye!!.capacity()); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0); buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, BoaHead.eyeIx!!.also { it.position(0) }, BoaHead.ne * 4); GLES30.glBindVertexArray(0)
        }
        ready = true; say("engine ready in ${(System.nanoTime() - bornNs) / 1_000_000} ms, tier $tier, ${GLES30.glGetString(GLES30.GL_RENDERER)}"); return false
    }
    fun heroReady(m: Mascot) = heroGl.ready(m, false)
    fun quality(t: Int) { if (t == tier) return; val old = listOf(pSolid, pThin, pSand, pBody, pHead, pEye, pFinal); tier = t; for (f in lit(t)) f(); for (p in old) GLES30.glDeleteProgram(p.id); targets() }
    private fun compile(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s); val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) throw RuntimeException("shader: ${GLES30.glGetShaderInfoLog(s)}\n" + src.lines().mapIndexed { i, l -> "${i + 1}: ${l.take(110)}" }.joinToString("\n").take(3400)); return s
    }
    private fun link(vs: String, fs: String): Prog { val p = GLES30.glCreateProgram(); val a = compile(GLES30.GL_VERTEX_SHADER, vs); val b = compile(GLES30.GL_FRAGMENT_SHADER, fs); GLES30.glAttachShader(p, a); GLES30.glAttachShader(p, b); GLES30.glLinkProgram(p); val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0); if (ok[0] == 0) throw RuntimeException("link: " + GLES30.glGetProgramInfoLog(p)); GLES30.glDeleteShader(a); GLES30.glDeleteShader(b); return Prog(p) }
    private fun buffer(t: Int, d: java.nio.Buffer?, bytes: Int): Int { val id = IntArray(1); GLES30.glGenBuffers(1, id, 0); GLES30.glBindBuffer(t, id[0]); GLES30.glBufferData(t, bytes, d, if (d == null) GLES30.GL_DYNAMIC_DRAW else GLES30.GL_STATIC_DRAW); return id[0] }
    private fun vao(): Int { val id = IntArray(1); GLES30.glGenVertexArrays(1, id, 0); GLES30.glBindVertexArray(id[0]); return id[0] }
    private fun up(m: BMesh): Gpu = gpu.getOrPut(m) {
        m.v.position(0); m.ix.position(0); val a = vao(); val ids = intArrayOf(buffer(GLES30.GL_ARRAY_BUFFER, m.v, m.nv * BMesh.STRIDE), buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.ix, m.ni * 4))
        for (k in 0..8) GLES30.glEnableVertexAttribArray(k); for (k in 5..8) GLES30.glVertexAttribDivisor(k, 1); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 32, 0); GLES30.glVertexAttribPointer(1, 4, GLES30.GL_BYTE, true, 32, 12); GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, 32, 16); GLES30.glVertexAttribPointer(3, 4, GLES30.GL_UNSIGNED_BYTE, true, 32, 24); GLES30.glVertexAttribPointer(4, 4, GLES30.GL_UNSIGNED_BYTE, true, 32, 28)
        GLES30.glBindVertexArray(0); Gpu(a, m.ni, ids)
    }
    private fun textures(l: Array<ByteBuffer>): Int {
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, id[0]); GLES30.glTexStorage3D(GLES30.GL_TEXTURE_2D_ARRAY, 10, GLES30.GL_RGBA8, BoaTextures.T, BoaTextures.T, l.size)
        for (k in l.indices) { l[k].position(0); GLES30.glTexSubImage3D(GLES30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, k, BoaTextures.T, BoaTextures.T, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, l[k]) }
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D_ARRAY); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR); return id[0]
    }
    private fun texture(w: Int, h: Int): Int { val id = gen(); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null); params(GLES30.GL_LINEAR); return id }
    private fun target(t: Int): Int { val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, id[0]); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, t, 0); return id[0] }
    private fun rbo(fmt: Int, w: Int, h: Int, samples: Int): Int { val id = IntArray(1); GLES30.glGenRenderbuffers(1, id, 0); GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, id[0]); if (samples > 0) GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, samples, fmt, w, h) else GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, fmt, w, h); return id[0] }
    private fun check(w: String) { val s = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER); if (s != GLES30.GL_FRAMEBUFFER_COMPLETE) throw RuntimeException("$w: 0x${Integer.toHexString(s)}") }
    private fun depth(r: Int) = GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, r)

    fun resize(w: Int, h: Int) { viewW = max(1, w); viewH = max(1, h); targets() }
    private fun targets() {
        if (fboScene != 0) { GLES30.glDeleteFramebuffers(2, intArrayOf(fboScene, fboSh), 0); GLES30.glDeleteTextures(2, intArrayOf(texScene, texSh), 0); GLES30.glDeleteRenderbuffers(1, intArrayOf(rbD1), 0); GLES30.glDeleteFramebuffers(2, fboS, 0); GLES30.glDeleteTextures(2, texS, 0); if (fboMs != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(fboMs), 0); GLES30.glDeleteRenderbuffers(2, intArrayOf(rbC, rbD), 0); fboMs = 0 } }
        val k = min(SCALE[tier], sqrt(MOST[tier] / (viewW.toFloat() * viewH))); fbW = max(32, (viewW * k).toInt()); fbH = max(32, (viewH * k).toInt())
        texScene = texture(fbW, fbH); fboScene = target(texScene); rbD1 = rbo(GLES30.GL_DEPTH_COMPONENT24, if (MSAA[tier] > 0) 8 else fbW, if (MSAA[tier] > 0) 8 else fbH, 0); if (MSAA[tier] == 0) depth(rbD1); check("scene")
        if (MSAA[tier] > 0) { val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); fboMs = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboMs); rbC = rbo(GLES30.GL_RGBA8, fbW, fbH, MSAA[tier]); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, rbC); rbD = rbo(GLES30.GL_DEPTH_COMPONENT24, fbW, fbH, MSAA[tier]); depth(rbD); check("msaa") }
        for (i in 0..1) { texS[i] = texture(max(4, fbW / 4), max(4, fbH / 4)); fboS[i] = target(texS[i]) }
        shSize = SHADOW[tier]; texSh = gen(); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, shSize, shSize, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null); params(GLES30.GL_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL)
        val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); fboSh = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboSh); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, texSh, 0); GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0); check("shadow"); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    // ------------------------------------------------------------------ une image
    private fun lens(f: BoaShot) {
        val e = f.eye; val l = f.look; Matrix.setLookAtM(vi, 0, e[0], e[1], e[2], l[0], l[1], l[2], 0f, 1f, 0f); Matrix.perspectiveM(pr, 0, f.fov, viewW / viewH.toFloat(), 2f, 90f); Matrix.multiplyMM(vp, 0, pr, 0, vi, 0)
        for (i in 0..2) for (j in 0..3) { planes[i * 8 + j] = vp[j * 4 + 3] + vp[j * 4 + i]; planes[i * 8 + 4 + j] = vp[j * 4 + 3] - vp[j * 4 + i] }
        for (i in 0..5) { val k = 1f / sqrt(planes[i * 4] * planes[i * 4] + planes[i * 4 + 1] * planes[i * 4 + 1] + planes[i * 4 + 2] * planes[i * 4 + 2]); for (j in 0..3) planes[i * 4 + j] *= k }
        val r = f.shR; val m = sqrt(f.key[0] * f.key[0] + f.key[1] * f.key[1] + f.key[2] * f.key[2]); for (i in 0..2) key[i] = f.key[i] / m
        Matrix.setLookAtM(shV, 0, key[0] * 20f, key[1] * 20f, key[2] * 20f, 0f, 0f, 0f, 0f, 1f, 0f); v4[0] = f.shAt[0]; v4[1] = f.shAt[1]; v4[2] = f.shAt[2]; v4[3] = 1f; Matrix.multiplyMV(v4, 4, shV, 0, v4, 0); val px = 2f * r / shSize; val cx = Math.round(v4[4] / px) * px; val cy = Math.round(v4[5] / px) * px; val cz = -v4[6]
        Matrix.orthoM(shP, 0, cx - r, cx + r, cy - r, cy + r, cz - 16f, cz + 16f); Matrix.multiplyMM(sh, 0, shP, 0, shV, 0); Matrix.invertM(hinv, 0, f.heroM, 0)
    }
    private fun seen(x: Float, y: Float, z: Float, r: Float): Boolean { for (i in 0..5) if (planes[i * 4] * x + planes[i * 4 + 1] * y + planes[i * 4 + 2] * z + planes[i * 4 + 3] < -r) return false; return true }

    fun draw(f: BoaShot) {
        tris = 0; calls = 0; lens(f); gather(f); flat(f); shadows(f); scene(f)
        if (fboMs != 0) { GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboMs); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fboScene); GLES30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST); GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT), 0) }
        post(f)
    }

    /** Range les exemplaires par sorte : ceux qu'on voit, puis ceux qui portent une ombre jusque dans l'image. */
    private fun gather(f: BoaShot) {
        cnt.fill(0); val all = BoaProps.ALL; val n = pl.size; val r = f.shR; val light = tier == 0
        for (i in 0 until n + f.ni) {
            val a = if (i < n) pl[i].a else f.inst; val o = if (i < n) 0 else (i - n) * BoaShot.INST; val k = if (i < n) pl[i].kind else all[f.kind[i - n]]; slot[i] = -1; sslot[i] = -1; val x = a[o]; val y = a[o + 1]; val z = a[o + 2]; val rr = k.near!!.reach * a[o + 3] * max(1f, a[o + 9]); if (light && k.bend == 2 && i % 3 != 0) continue
            if ((i >= n || !pl[i].ghost) && seen(x, y, z, rr)) { slot[i] = k.index * 2; cnt[slot[i]]++ }
            if (k.bend != 2 && k !== BoaProps.pebble) { val ex = x - f.shAt[0]; val ey = y - f.shAt[1]; val ez = z - f.shAt[2]; val t = ex * key[0] + ey * key[1] + ez * key[2]; val q = ex * ex + ey * ey + ez * ez - t * t; val b = r * 1.42f + rr; if (q < b * b && !(k.bend == BoaProps.LEAFY && y < 0.6f) && k !== BoaProps.flame) { sslot[i] = k.index * 2 + 1; cnt[sslot[i]]++ } }
        }
        var c = 0; for (b in cnt.indices) { start[b] = c; fill[b] = c; c += cnt[b] }
        for (i in 0 until n + f.ni) { val a = if (i < n) pl[i].a else f.inst; val o = if (i < n) 0 else (i - n) * BoaShot.INST; if (slot[i] >= 0) System.arraycopy(a, o, sorted, fill[slot[i]]++ * BoaShot.INST, BoaShot.INST); if (sslot[i] >= 0) System.arraycopy(a, o, sorted, fill[sslot[i]]++ * BoaShot.INST, BoaShot.INST) }
        instBuf.position(0); instBuf.put(sorted, 0, c * BoaShot.INST).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, max(1, c) * BoaShot.INST * 4, instBuf, GLES30.GL_STREAM_DRAW)
    }
    private fun draw(m: BMesh, first: Int, n: Int) {
        val q = gpu[m] ?: return; GLES30.glBindVertexArray(q.vao); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); val o = first * BoaShot.INST * 4; val s = BoaShot.INST * 4
        GLES30.glVertexAttribPointer(5, 4, GLES30.GL_FLOAT, false, s, o); GLES30.glVertexAttribPointer(6, 4, GLES30.GL_FLOAT, false, s, o + 16); GLES30.glVertexAttribPointer(7, 4, GLES30.GL_UNSIGNED_BYTE, true, s, o + 32); GLES30.glVertexAttribPointer(8, 3, GLES30.GL_FLOAT, false, s, o + 36)
        GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, q.count, GLES30.GL_UNSIGNED_INT, 0, n); tris += q.count / 3 * n; calls++
    }

    /** À plat dans les cartes du jardin : la trace vieillit, se redessine sous le boa ; puis l'ombre proche. */
    private fun flat(f: BoaShot) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboTrail); GLES30.glViewport(0, 0, trW, trH)
        if (f.wipe) { GLES30.glClearColor(0.5f, 0.5f, 0.5f, 0f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); lastT = f.time }
        faint += (f.time - lastT).coerceIn(0f, 0.1f); lastT = f.time
        if (faint > FADE / 255f) { faint -= FADE / 255f; GLES30.glColorMask(false, false, false, true); GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendEquation(GLES30.GL_FUNC_REVERSE_SUBTRACT); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE); pFade.use(); GLES30.glBindVertexArray(quadVao); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4); GLES30.glBlendEquation(GLES30.GL_FUNC_ADD); GLES30.glColorMask(true, true, true, true) }
        if (f.nr > 0) { GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFuncSeparate(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA); val p = pRake; p.use(); map(p); rakeBuf.position(0); rakeBuf.put(f.rake, 0, f.nr * 32).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, rakeVbo); GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, f.nr * 128, rakeBuf); GLES30.glBindVertexArray(rakeVao); GLES30.glDrawElements(GLES30.GL_TRIANGLES, f.nr * 6, GLES30.GL_UNSIGNED_INT, 0) }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboNear); GLES30.glViewport(0, 0, nrW, nrH); GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendEquation(GLES30.GL_MAX); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
        val p = pNear; p.use(); map(p); nearBuf.position(0); nearBuf.put(f.near, 0, f.nn * 4).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, nearVbo); GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, f.nn * 16, nearBuf); GLES30.glBindVertexArray(nearVao); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, f.nn); GLES30.glBlendEquation(GLES30.GL_FUNC_ADD); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glBindVertexArray(0); calls += 3
        pathBuf.position(0); pathBuf.put(f.path).position(0); GLES30.glActiveTexture(GLES30.GL_TEXTURE5); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texPath); GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, BoaShaders.RINGS, 4, GLES30.GL_RGBA, GLES30.GL_FLOAT, pathBuf); GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    }
    private fun map(p: Prog) = p.f4("uMap", g.ex0, g.ez0, mapW, mapH)

    private fun shadows(f: BoaShot) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboSh); GLES30.glViewport(0, 0, shSize, shSize); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(1.6f, 3f)
        val p = pShadow; p.use(); p.m4("uVp", sh); p.f1("uSway", f.time); for (k in BoaProps.ALL) { val n = cnt[k.index * 2 + 1]; if (n > 0) { p.f1("uThin", if (k.bend == BoaProps.LEAFY) 1f else 0f); draw(k.near!!, start[k.index * 2 + 1], n) } }
        boa(f, pBodySh, pHeadSh, pEyeSh, sh, false); GLES30.glBindVertexArray(0); hero(f, heroSh, sh); GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
    }
    private fun boa(f: BoaShot, b: Prog, h: Prog, e: Prog, m: FloatArray, lit: Boolean) {
        fun set(p: Prog) { if (lit) light(p, f) else p.use(); p.m4("uVp", m); p.i1("uPath", 5); p.f4("uJaw", f.jaw); if (lit) { p.f4("uHurt", f.hurt); val h = BoaShaders.RINGS * 8; val a = f.path[h + BoaShaders.RINGS * 4]; val c = f.path[h + BoaShaders.RINGS * 4 + 1]; p.f4("uMouth", -cs(a) * sn(c), cs(c), -sn(a) * sn(c), max(f.jaw[0], f.jaw[1])) } }
        set(b); GLES30.glBindVertexArray(bodyVao); GLES30.glDrawElements(GLES30.GL_TRIANGLES, bodyN * max(1, f.rings - 1), GLES30.GL_UNSIGNED_INT, 0); set(h); GLES30.glBindVertexArray(headVao); GLES30.glDrawElements(GLES30.GL_TRIANGLES, BoaHead.ni, GLES30.GL_UNSIGNED_INT, 0)
        set(e); e.f4("uEyeAt", BoaHead.EYE); if (lit) { GLES30.glUniform4fv(e["uGaze"], 2, f.gaze, 0); e.f4("uLid", f.lid) }; GLES30.glBindVertexArray(eyeVao); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, BoaHead.ne, GLES30.GL_UNSIGNED_INT, 0, 2); tris += bodyN / 3 * f.rings + BoaHead.ni / 3 + BoaHead.ne * 2 / 3; calls += 3
    }
    private fun light(p: Prog, f: BoaShot) { p.use(); p.m4("uVp", vp); p.f3("uEye", f.eye); p.f1("uTime", f.time); p.f1("uSway", f.time); p.i1("uTex", 0); p.i1("uShT", 1); p.i1("uField", 2); p.i1("uTrail", 3); p.i1("uNear", 4); p.m4("uSh", sh); p.f4("uShP", 1f / shSize, 1.7f * f.shR / shSize, 1.5f * shSize / 2048f + 0.35f, 0f); p.f3("uKey", key); p.f3("uKeyC", f.keyC); p.f3("uSkyC", f.sky); p.f3("uGndC", f.gnd); p.f3("uLampC", f.lampC); p.f1("uSnow", f.snow); map(p) }
    private fun bind() { fun t(u: Int, k: Int, id: Int) { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + u); GLES30.glBindTexture(k, id) }; t(1, GLES30.GL_TEXTURE_2D, texSh); t(2, GLES30.GL_TEXTURE_2D, texField); t(3, GLES30.GL_TEXTURE_2D, texTrail); t(4, GLES30.GL_TEXTURE_2D, texNear); t(5, GLES30.GL_TEXTURE_2D, texPath); t(0, GLES30.GL_TEXTURE_2D_ARRAY, tex) }
    private fun hero(f: BoaShot, gl: MascotGl, m: FloatArray) {
        val h = f.hero ?: return; Matrix.multiplyMM(hvp, 0, m, 0, f.heroM, 0); val dx = f.eye[0] - f.heroM[12]; val dy = f.eye[1] - f.heroM[13]; val dz = f.eye[2] - f.heroM[14]
        if (gl === heroGl) { var l = 0f; for (i in 0..2) { val a = hinv[i] * key[0] + hinv[4 + i] * key[1] + hinv[8 + i] * key[2]; heroGl.sun[i] = a; l += a * a }; l = sqrt(l); val sk = (f.sky[0] + f.sky[1] + f.sky[2]) / 3f; val kc = (f.keyC[0] + f.keyC[1] + f.keyC[2]) / 3f; val cool = if (f.keyC[2] > f.keyC[0]) 0.6f else 0f; for (i in 0..2) { heroGl.sun[i] /= l; heroGl.sunC[i] = 0.13f + (f.keyC[i] + (kc - f.keyC[i]) * cool) * 0.20f; heroGl.sky[i] = 0.46f + 0.42f * (if (f.snow > 0f || cool > 0f) f.sky[i] + (sk - f.sky[i]) * 0.75f else f.sky[i]); heroGl.gnd[i] = 0.26f + 0.62f * f.gnd[i] }; heroGl.sun[3] = 0.35f }
        v4[0] = f.eye[0]; v4[1] = f.eye[1]; v4[2] = f.eye[2]; v4[3] = 1f; Matrix.multiplyMV(v4, 4, hinv, 0, v4, 0); val ex = v4[4]; val ey = v4[5]; val ez = v4[6]
        gl.draw(h, hvp, ex, ey, ez, sqrt(dx * dx + dy * dy + dz * dz) * 2f * tan(f.fov * PIF / 360f) / fbH / f.heroS, false, 0xD4508E, 0.16f); for (k in 0..2) GLES30.glEnableVertexAttribArray(k); for (k in 0..2) GLES30.glDisableVertexAttribArray(k)
    }

    /** La trouée dans le feuillage : autour du cavalier et de la tête. */
    private fun hole(p: Prog, f: BoaShot) { p.f4("uHole", f.see[0], f.see[1], f.see[2], 2.7f); p.f3("uFrom", f.eye) }

    private fun scene(f: BoaShot) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, if (fboMs != 0) fboMs else fboScene); GLES30.glViewport(0, 0, fbW, fbH); GLES30.glDepthMask(true); GLES30.glClearColor(f.bg[0], f.bg[1], f.bg[2], 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_CULL_FACE)
        // de l'avant vers l'arrière : ce qui est caché n'est pas calculé
        GLES30.glBindVertexArray(0); hero(f, heroGl, vp); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(true); bind(); boa(f, pBody, pHead, pEye, vp, true)
        light(pThin, f); hole(pThin, f); for (k in BoaProps.ALL) if (k.thin) { val n = cnt[k.index * 2]; if (n > 0) { pThin.f1("uThin", if (k.bend == BoaProps.LEAFY) 1f else 0f); draw(k.near!!, start[k.index * 2], n) } }
        light(pSolid, f); pSolid.f1("uThin", 0f); hole(pSolid, f); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(GLES30.GL_BACK); for (k in BoaProps.ALL) if (!k.thin) { val n = cnt[k.index * 2]; if (n > 0) { pSolid.f1("uBough", if (k === BoaProps.tree) 1f else 0f); draw(k.near!!, start[k.index * 2], n) } }; pSolid.f1("uBough", 0f); GLES30.glDisable(GLES30.GL_CULL_FACE)
        moss?.let { gpu[it] }?.let { q -> GLES30.glBindVertexArray(q.vao); for (k in 5..8) GLES30.glDisableVertexAttribArray(k); GLES30.glVertexAttrib4f(5, 0f, 0f, 0f, 1f); GLES30.glVertexAttrib4f(6, 0f, 0f, 0f, 1f); GLES30.glVertexAttrib4f(7, 1f, 1f, 1f, 1f); GLES30.glVertexAttrib4f(8, 1f, 0f, 0f, 0f); GLES30.glDrawElements(GLES30.GL_TRIANGLES, q.count, GLES30.GL_UNSIGNED_INT, 0); for (k in 5..8) GLES30.glEnableVertexAttribArray(k); tris += q.count / 3; calls++ }
        light(pSand, f); pSand.f3("uSand", f.sand); GLES30.glBindVertexArray(quadVao); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4); calls++
        if (f.nf > 0) { GLES30.glDepthMask(false); GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFuncSeparate(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE); val q = pFx; q.use(); q.m4("uVp", vp); q.f3("uEye", f.eye); q.i1("uTex", 0); q.f3("uRt", vi[0], vi[4], vi[8]); q.f3("uUp", vi[1], vi[5], vi[9]); fxBuf.position(0); fxBuf.put(f.fx, 0, f.nf * 12).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fxVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, f.nf * 48, fxBuf, GLES30.GL_STREAM_DRAW); GLES30.glBindVertexArray(fxVao); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, f.nf); calls++; GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND) }
        GLES30.glBindVertexArray(0)
    }

    private fun pass(p: Prog, fbo: Int, w: Int, h: Int, t: Int) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo); GLES30.glViewport(0, 0, w, h); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t); p.i1("uT", 0); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4) }
    private fun post(f: BoaShot) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glBindVertexArray(quadVao); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); val aw = max(4, fbW / 4); val ah = max(4, fbH / 4)
        pDown.use(); pDown.f1("uCut", 0.70f); pDown.f2("uPx", 1f / fbW, 1f / fbH); pass(pDown, fboS[0], aw, ah, texScene); pBlur.use(); pBlur.f2("uD", 1f / aw, 0f); pass(pBlur, fboS[1], aw, ah, texS[0]); pBlur.f2("uD", 0f, 1f / ah); pass(pBlur, fboS[0], aw, ah, texS[1])
        val p = pFinal; p.use(); p.i1("uG", 1); p.f2("uPx", 1f / fbW, 1f / fbH); p.f1("uAsp", viewW / viewH.toFloat()); p.f1("uTime", f.time % 60f); p.f3("uHi", f.hi); val c = f.fadeRgb; p.f4("uFade", (c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f, f.fade)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texS[0]); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); pass(p, 0, viewW, viewH, texScene); GLES30.glBindVertexArray(0)
    }

    companion object {
        /** Une trace met ce temps à s'effacer, en secondes. */
        const val FADE = 26f
        private val SCALE = floatArrayOf(0.60f, 0.75f, 0.90f, 1f); private val MSAA = intArrayOf(0, 0, 4, 4); private val SHADOW = intArrayOf(1024, 1536, 2048, 2048); private val MOST = floatArrayOf(0.75e6f, 1.1e6f, 1.7e6f, 2.6e6f)
    }
}
