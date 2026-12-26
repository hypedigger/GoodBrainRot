package com.goodbrainrot.app.ui.run

import android.opengl.GLES30
import android.opengl.Matrix
import com.goodbrainrot.app.ui.broom.BMesh
import com.goodbrainrot.app.ui.broom.Kind
import com.goodbrainrot.app.ui.broom.PIF
import com.goodbrainrot.app.ui.broom.cs
import com.goodbrainrot.app.ui.broom.sn
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotGl
import com.goodbrainrot.app.ui.mascot.MascotSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// La course — le moteur d'image, sans rien d'Android que les appels OpenGL ES (il tourne aussi sur un banc, sur PC).
//
// Une image : 1) la carte d'ombre autour du héros et du dinosaure ; 2) le monde renversé, en petit, pour le reflet du lac ;
// 3) la scène : héros, dinosaure, objets, roche, eau, fond, duvet, lueurs ; 4) halo et étalonnage. Le metteur en scène
// ([RunStage]) remplit un [RunShot]. Aucune allocation par image, sauf l'arrivée d'un nouveau tronçon.
// ===========================================================================

/** Ce qu'il faut dessiner, et d'où on le regarde. Couleurs en lumière linéaire. */
internal class RunShot {
    val eye = floatArrayOf(0f, 3f, 5f); val look = floatArrayOf(0f, 1f, -4f); var fov = 60f; var roll = 0f; var time = 0f; var fade = 0f; var fadeRgb = 0x05090B; var sway = 0f
    val key = floatArrayOf(0.4f, 0.8f, 0.45f); val keyC = floatArrayOf(1.5f, 1.3f, 1.05f); val sky = floatArrayOf(0.12f, 0.19f, 0.21f); val gnd = floatArrayOf(0.045f, 0.055f, 0.055f); val lake = floatArrayOf(0.03f, 0.42f, 0.38f)
    val fogA = floatArrayOf(0.010f, 0.034f, 0.038f); val fogB = floatArrayOf(0.016f, 0.050f, 0.056f); val fogP = floatArrayOf(9f, 0.020f, 0.25f, RunPath.WATER)
    /** D'où vient la clarté du fond (direction, force) et sa couleur. */
    val glow = floatArrayOf(0f, 0.3f, -1f, 1f); val glowC = floatArrayOf(0.10f, 0.23f, 0.25f)
    val shAt = floatArrayOf(0f, 1f, 0f); var shR = 9f

    val inst = FloatArray(MAX * INST); val kind = IntArray(MAX); var ni = 0
    fun put(k: Kind, x: Float, y: Float, z: Float, s: Float, qx: Float, qy: Float, qz: Float, qw: Float, tint: Int = 0xFFFFFF, stretch: Float = 1f, phase: Float = 0f, glow: Float = 0f, fade: Float = 1f) {
        if (ni >= MAX || s <= 0f || fade <= 0f) return; val o = ni * INST; kind[ni++] = k.index; inst[o] = x; inst[o + 1] = y; inst[o + 2] = z; inst[o + 3] = s; inst[o + 4] = qx; inst[o + 5] = qy; inst[o + 6] = qz; inst[o + 7] = qw
        inst[o + 8] = Float.fromBits(((tint shr 16) and 255) or (tint and 0xFF00) or ((tint and 255) shl 16) or ((fade.coerceIn(0f, 1f) * 126f).toInt() shl 24)); inst[o + 9] = stretch; inst[o + 10] = phase; inst[o + 11] = glow
    }
    fun put(k: Kind, x: Float, y: Float, z: Float, s: Float = 1f, yaw: Float = 0f, tint: Int = 0xFFFFFF, stretch: Float = 1f, phase: Float = 0f, glow: Float = 0f, fade: Float = 1f) = put(k, x, y, z, s, 0f, sn(yaw / 2f), 0f, cs(yaw / 2f), tint, stretch, phase, glow, fade)
    /** Des exemplaires rangés d'avance (le décor d'un tronçon). */
    fun lay(k: IntArray, a: FloatArray, n: Int) { val m = min(n, MAX - ni); if (m <= 0) return; System.arraycopy(k, 0, kind, ni, m); System.arraycopy(a, 0, inst, ni * INST, m * INST); ni += m }

    /** Lampes : place, portée, couleur. */
    val lamp = FloatArray(RunShaders.LAMPS * 7); var nl = 0
    fun light(x: Float, y: Float, z: Float, r: Float, cr: Float, cg: Float, cb: Float) { if (nl >= RunShaders.LAMPS) return; val o = nl++ * 7; lamp[o] = x; lamp[o + 1] = y; lamp[o + 2] = z; lamp[o + 3] = r; lamp[o + 4] = cr; lamp[o + 5] = cg; lamp[o + 6] = cb }
    /** Vignettes : place, taille, couleur, force, sorte, angle, largeur, hasard. */
    val fx = FloatArray(FX * 12); var nf = 0
    fun spark(kind: Int, x: Float, y: Float, z: Float, s: Float, rgb: Int, a: Float, angle: Float = 0f, wide: Float = 1f, seed: Float = 0f) { if (nf >= FX || a <= 0.003f) return; val o = nf++ * 12; fx[o] = x; fx[o + 1] = y; fx[o + 2] = z; fx[o + 3] = s; for (k in 0..2) fx[o + 4 + k] = ((rgb shr (16 - 8 * k)) and 255) / 255f; fx[o + 7] = a; fx[o + 8] = kind.toFloat(); fx[o + 9] = angle; fx[o + 10] = wide; fx[o + 11] = seed }

    val slices = arrayOfNulls<RunSlice>(SLICES); var ns = 0
    /** Le lac proche et l'ouverture du lieu, case par case (voir [RunShaders.GRID]) ; [envNew] : à renvoyer à la carte graphique. */
    val env = ByteBuffer.allocateDirect(RunShaders.GRID * RunShaders.GRID * 4).order(ByteOrder.nativeOrder()); var envNew = true

    /** Le dinosaure : ses os dans le monde, son regard (x, y, -, pupille), le vent dans son duvet ; et l'ombre des corps. */
    val bones = FloatArray(RunShaders.BONES * 16); var dino = false; val gaze = floatArrayOf(0f, 0f, 0f, 0.44f); val drag = FloatArray(4); val balls = FloatArray(24)
    /** Le héros : sa place, son sens (radians, 0 : vers les z négatifs), sa taille, son balancement. */
    var hero: Mascot? = null; val heroAt = FloatArray(3); var heroYaw = 0f; var heroRoll = 0f; var heroPitch = 0f; var heroS = 0.62f; val heroSun = floatArrayOf(1f, 0.9f, 0.76f); var heroBlink = false

    fun clear() { ni = 0; nl = 0; nf = 0; ns = 0 }
    companion object { const val INST = 12; const val MAX = 3000; const val FX = 700; const val SLICES = 16
        const val HALO = 0; const val FLAME = 1; const val STAR = 2; const val DOT = 3; const val DUST = 4; const val HOLE = 5; const val SHAFT = 6 }
}

/** La mascotte dans la lumière de la mine. */
private class HeroGl : MascotGl() {
    val sun = FloatArray(4); val sunC = FloatArray(4); val sky = FloatArray(4); val gnd = FloatArray(4); val rim = FloatArray(4); val rimC = FloatArray(4); private var skip = false
    init { inScene = true }
    override fun programs() = listOf(Triple(MascotSink.SOLID, com.goodbrainrot.app.ui.mascot.MascotShaders.VERT, RunShaders.HERO_FRAG), Triple(MascotSink.GLASS, com.goodbrainrot.app.ui.mascot.MascotShaders.VERT, com.goodbrainrot.app.ui.mascot.MascotShaders.GLASS_FRAG), Triple(MascotSink.SHADOW, com.goodbrainrot.app.ui.mascot.MascotShaders.SHADOW_VERT, com.goodbrainrot.app.ui.mascot.MascotShaders.SHADOW_FRAG))
    override fun state(kind: Int) { super.state(kind); skip = kind == MascotSink.SHADOW; if (kind == MascotSink.SOLID) { v("uSunL", sun); v("uSunC", sunC); v("uSkyA", sky); v("uGndA", gnd); v("uRimL", rim); v("uRimA", rimC) } }
    private fun v(n: String, a: FloatArray) = vec(n, a[0], a[1], a[2], a[3])
    override fun draw(mesh: String) { if (!skip) super.draw(mesh) }
}
/** Sa silhouette seule, pour la carte d'ombre. */
private class HeroShade : MascotGl() {
    private var skip = false
    override fun programs() = listOf(MascotSink.SOLID, MascotSink.GLASS, MascotSink.SHADOW).map { Triple(it, com.goodbrainrot.app.ui.mascot.MascotShaders.VERT, "precision mediump float; void main() { gl_FragColor = vec4(1.0); }") }
    override fun state(kind: Int) { skip = kind != MascotSink.SOLID }
    override fun draw(mesh: String) { if (!skip) super.draw(mesh) }
}

internal class RunEngine(private val say: (String) -> Unit = {}) {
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
    private class Gpu(val vao: Int, val vbo: Int, val ibo: Int, val count: Int)

    var tier = 2; private set
    private var viewW = 1; private var viewH = 1; private var fbW = 1; private var fbH = 1; private var mW = 1; private var mH = 1; private var ready = false; private val todo = ArrayDeque<() -> Unit>()
    private lateinit var pSolid: Prog; private lateinit var pRock: Prog; private lateinit var pWater: Prog; private lateinit var pMSolid: Prog; private lateinit var pMRock: Prog; private lateinit var pShadow: Prog; private lateinit var pDinoSh: Prog; private lateinit var pDino: Prog; private lateinit var pFur: Prog; private lateinit var pFx: Prog; private lateinit var pSky: Prog; private lateinit var pDown: Prog; private lateinit var pBlur: Prog; private lateinit var pFinal: Prog
    private val gpu = HashMap<BMesh, Gpu>(); private val stale = ArrayList<BMesh>(); private var tex = 0; private var texDown = 0; private var texCell = 0; private var texLamp = 0; private var texEnv = 0; private var quadVao = 0; private var instVbo = 0; private var fxVbo = 0; private var fxVao = 0; private var dinoVao = 0; private var dinoN = 0; private var furVao = 0; private var furN = 0
    private var fboMs = 0; private var rbC = 0; private var rbD = 0; private var fboScene = 0; private var texScene = 0; private var rbD1 = 0; private val fboS = IntArray(4); private val texS = IntArray(4); private var fboM = 0; private var texM = 0; private var rbM = 0; private var fboSh = 0; private var texSh = 0; private var shSize = 1024
    private val vp = FloatArray(16); private val vpM = FloatArray(16); private val pr = FloatArray(16); private val vi = FloatArray(16); private val sh = FloatArray(16); private val shV = FloatArray(16); private val shP = FloatArray(16); private val v4 = FloatArray(8); private val fwd = FloatArray(3); private val planes = FloatArray(24); private val eyeM = FloatArray(3); private val hm = FloatArray(16); private val hvp = FloatArray(16); private val hinv = FloatArray(16); private val key = FloatArray(3)
    private fun floats(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val instBuf = floats(RunShot.MAX * RunShot.INST * 2); private val fxBuf = floats(RunShot.FX * 12); private val lampBuf = floats(RunShaders.LAMPS * 8); private val cellBuf = ByteBuffer.allocateDirect(RunShaders.GRID * RunShaders.GRID * 4).order(ByteOrder.nativeOrder()); private val cellA = ByteArray(RunShaders.GRID * RunShaders.GRID * 4); private val cellW = FloatArray(RunShaders.GRID * RunShaders.GRID * 4)
    private val sorted = FloatArray(RunShot.MAX * RunShot.INST * 2); private var cnt = IntArray(0); private var start = IntArray(0); private var fill = IntArray(0); private val slot = IntArray(RunShot.MAX); private val sslot = IntArray(RunShot.MAX)
    private val heroGl = HeroGl(); private val heroSh = HeroShade()
    val loaded get() = ready
    /** Triangles et tracés de la dernière image, pour les mesures. */
    var tris = 0; private set
    var calls = 0; private set
    private val mirror get() = tier >= 2
    private val shells get() = intArrayOf(0, 5, 8, 12)[tier]

    // ------------------------------------------------------------------ création
    fun create(t: Int) {
        tier = t; ready = false; bornNs = System.nanoTime(); gpu.clear(); stale.clear(); todo.clear(); fboScene = 0; fboMs = 0; tex = 0; dinoVao = 0; val n = RunProps.ALL.size; cnt = IntArray(n * 3); start = IntArray(n * 3); fill = IntArray(n * 3)
        val q = floats(8).also { it.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).position(0) }; val quad = buffer(GLES30.GL_ARRAY_BUFFER, q, 32); fxVbo = buffer(GLES30.GL_ARRAY_BUFFER, null, RunShot.FX * 48); instVbo = buffer(GLES30.GL_ARRAY_BUFFER, null, 64)
        fun quads(vbo: Int): Int { val a = vao(); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0); if (vbo != 0) { GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo); for (i in 0..2) { GLES30.glEnableVertexAttribArray(i + 1); GLES30.glVertexAttribPointer(i + 1, 4, GLES30.GL_FLOAT, false, 48, i * 16); GLES30.glVertexAttribDivisor(i + 1, 1) } }; GLES30.glBindVertexArray(0); return a }
        quadVao = quads(0); fxVao = quads(fxVbo); val g = RunShaders.GRID
        texCell = gen(); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8UI, g, g, 0, GLES30.GL_RGBA_INTEGER, GLES30.GL_UNSIGNED_BYTE, null); params(GLES30.GL_NEAREST)
        texLamp = gen(); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA32F, RunShaders.LAMPS, 2, 0, GLES30.GL_RGBA, GLES30.GL_FLOAT, null); params(GLES30.GL_NEAREST)
        texEnv = gen(); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, g, g, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null); params(GLES30.GL_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        val s = RunShaders; todo += { pSky = link(s.QUAD_VS, s.skyFs()) }; todo += { pShadow = link(s.solidVs(true), s.NONE_FS) }; todo += { pDinoSh = link(s.dinoShadowVs(), s.NONE_FS) }; todo += { pFx = link(s.fxVs(), s.fxFs()) }; todo += { pDown = link(s.QUAD_VS, s.downFs()) }; todo += { pBlur = link(s.QUAD_VS, s.blurFs()) }
        todo += { pMSolid = link(s.solidVs(false), s.solidFs(false, false, 2, true)) }; todo += { pMRock = link(s.rockVs(), s.rockFs(false, false, 2, true)) }; todo += { heroGl.create() }; todo += { heroSh.create() }; todo += lit(tier)
    }
    private fun lit(t: Int): List<() -> Unit> { val k = intArrayOf(2, 3, 4, 4)[t]; val s = RunShaders; val soft = t >= 1; val fine = t >= 1; return listOf({ pSolid = link(s.solidVs(false), s.solidFs(soft, fine, k, false)) }, { pRock = link(s.rockVs(), s.rockFs(soft, fine, k, false)) }, { pWater = link(s.waterVs(), s.waterFs(t >= 2, k)) }, { pDino = link(s.dinoVs(false), s.dinoFs(false, soft, k)) }, { pFur = link(s.dinoVs(true), s.dinoFs(true, soft, k).let { if (MSAA[t] == 0) it.replaceFirst("#define SHELL", "#define SHELL\n#define NOCOVER") else it }) }, { pFinal = link(s.QUAD_VS, s.finalFs(MSAA[t] == 0)) }) }
    private fun gen(): Int { val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0]); return id[0] }
    private fun params(f: Int) { GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, f); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, f) }
    private var bornNs = 0L
    /** Un petit pas de chargement ; vrai tant qu'il en reste. */
    fun load(budget: Long = 9_000_000L): Boolean {
        if (ready) return false; val t0 = System.nanoTime()
        while (todo.isNotEmpty()) { todo.removeFirst()(); if (System.nanoTime() - t0 > budget) return true }
        if (tex == 0) { val l = RunTextures.layers ?: return true; tex = textures(l); down(); return true }
        if (dinoVao == 0) { val d = RunDino.near ?: return true; val f = RunDino.far ?: return true; dinoVao = skin(d); dinoN = d.ni; furVao = skin(f); furN = f.ni; return true }
        if (!RunProps.warm()) return true
        while (System.nanoTime() - t0 < budget) { val k = RunProps.ALL.firstOrNull { it.near!! !in gpu || it.far!! !in gpu } ?: break; up(k.near!!); up(k.far!!) }
        if (RunProps.ALL.any { it.far!! !in gpu }) return true
        ready = true; say("engine ready in ${(System.nanoTime() - bornNs) / 1_000_000} ms, tier $tier, ${GLES30.glGetString(GLES30.GL_RENDERER)}"); return false
    }
    fun heroReady(m: Mascot) = heroGl.ready(m, false) && (!m.costume.solid || com.goodbrainrot.app.ui.mascot.MascotMeshes.get(com.goodbrainrot.app.ui.mascot.MascotDraw.COSTUME + m.costume.name) != null)
    fun quality(t: Int) { if (t == tier) return; val old = listOf(pSolid, pRock, pWater, pDino, pFur, pFinal); tier = t; for (f in lit(t)) f(); for (p in old) GLES30.glDeleteProgram(p.id); targets() }
    private fun compile(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s); val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) throw RuntimeException("shader: ${GLES30.glGetShaderInfoLog(s)}\n" + src.lines().mapIndexed { i, l -> "${i + 1}: ${l.take(110)}" }.joinToString("\n").take(3400)); return s
    }
    private fun link(vs: String, fs: String): Prog { val p = GLES30.glCreateProgram(); val a = compile(GLES30.GL_VERTEX_SHADER, vs); val b = compile(GLES30.GL_FRAGMENT_SHADER, fs); GLES30.glAttachShader(p, a); GLES30.glAttachShader(p, b); GLES30.glLinkProgram(p); val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0); if (ok[0] == 0) throw RuntimeException("link: " + GLES30.glGetProgramInfoLog(p)); GLES30.glDeleteShader(a); GLES30.glDeleteShader(b); return Prog(p) }
    private fun buffer(t: Int, d: java.nio.Buffer?, bytes: Int): Int { val id = IntArray(1); GLES30.glGenBuffers(1, id, 0); GLES30.glBindBuffer(t, id[0]); GLES30.glBufferData(t, bytes, d, if (d == null) GLES30.GL_DYNAMIC_DRAW else GLES30.GL_STATIC_DRAW); return id[0] }
    private fun vao(): Int { val id = IntArray(1); GLES30.glGenVertexArrays(1, id, 0); GLES30.glBindVertexArray(id[0]); return id[0] }
    private fun up(m: BMesh): Gpu = gpu.getOrPut(m) {
        m.v.position(0); m.ix.position(0); val a = vao(); val v = buffer(GLES30.GL_ARRAY_BUFFER, m.v, m.nv * BMesh.STRIDE); val i = buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.ix, m.ni * 4)
        for (k in 0..8) GLES30.glEnableVertexAttribArray(k); for (k in 5..8) GLES30.glVertexAttribDivisor(k, 1); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 32, 0); GLES30.glVertexAttribPointer(1, 4, GLES30.GL_BYTE, true, 32, 12); GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, 32, 16); GLES30.glVertexAttribPointer(3, 4, GLES30.GL_UNSIGNED_BYTE, true, 32, 24); GLES30.glVertexAttribPointer(4, 4, GLES30.GL_UNSIGNED_BYTE, true, 32, 28)
        GLES30.glBindVertexArray(0); Gpu(a, v, i, m.ni)
    }
    /** Un tronçon passé rend sa mémoire. */
    fun drop(s: RunSlice) { for (m in arrayOf(s.rock, s.deck)) gpu.remove(m)?.let { GLES30.glDeleteVertexArrays(1, intArrayOf(it.vao), 0); GLES30.glDeleteBuffers(2, intArrayOf(it.vbo, it.ibo), 0) } }
    private fun skin(m: BMesh): Int { m.v.position(0); m.ix.position(0); val a = vao(); buffer(GLES30.GL_ARRAY_BUFFER, m.v, m.nv * 32); buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.ix, m.ni * 4); for (k in 0..5) GLES30.glEnableVertexAttribArray(k); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 32, 0); GLES30.glVertexAttribPointer(1, 4, GLES30.GL_BYTE, true, 32, 12); for (k in 2..4) GLES30.glVertexAttribPointer(k, 4, GLES30.GL_UNSIGNED_BYTE, true, 32, 8 + k * 4); GLES30.glVertexAttribPointer(5, 4, GLES30.GL_BYTE, true, 32, 28); GLES30.glBindVertexArray(0); return a }
    private fun textures(l: Array<ByteBuffer>): Int {
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, id[0]); GLES30.glTexStorage3D(GLES30.GL_TEXTURE_2D_ARRAY, 10, GLES30.GL_RGBA8, RunTextures.T, RunTextures.T, l.size)
        for (k in l.indices) { l[k].position(0); GLES30.glTexSubImage3D(GLES30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, k, RunTextures.T, RunTextures.T, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, l[k]) }
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D_ARRAY); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        val ext = GLES30.glGetString(GLES30.GL_EXTENSIONS) ?: ""; if (tier >= 1 && ext.contains("texture_filter_anisotropic")) GLES30.glTexParameterf(GLES30.GL_TEXTURE_2D_ARRAY, 0x84FE, 4f); return id[0]
    }
    private fun down() { val id = IntArray(1); val d = RunTextures.D; GLES30.glGenTextures(1, id, 0); texDown = id[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, texDown); GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1); GLES30.glTexImage3D(GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RG8, d, d, d, 0, GLES30.GL_RG, GLES30.GL_UNSIGNED_BYTE, RunTextures.down!!.also { it.position(0) }); GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4); GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_3D); GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_NEAREST); GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR) }
    private fun texture(w: Int, h: Int): Int { val id = gen(); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null); params(GLES30.GL_LINEAR); return id }
    private fun target(t: Int): Int { val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, id[0]); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, t, 0); return id[0] }
    private fun rbo(fmt: Int, w: Int, h: Int, samples: Int): Int { val id = IntArray(1); GLES30.glGenRenderbuffers(1, id, 0); GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, id[0]); if (samples > 0) GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, samples, fmt, w, h) else GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, fmt, w, h); return id[0] }
    private fun check(w: String) { val s = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER); if (s != GLES30.GL_FRAMEBUFFER_COMPLETE) throw RuntimeException("$w: 0x${Integer.toHexString(s)}") }
    private fun depth(r: Int) = GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, r)

    fun resize(w: Int, h: Int) { viewW = max(1, w); viewH = max(1, h); targets() }
    private fun targets() {
        if (fboScene != 0) { GLES30.glDeleteFramebuffers(3, intArrayOf(fboScene, fboM, fboSh), 0); GLES30.glDeleteTextures(3, intArrayOf(texScene, texM, texSh), 0); GLES30.glDeleteRenderbuffers(2, intArrayOf(rbD1, rbM), 0); GLES30.glDeleteFramebuffers(4, fboS, 0); GLES30.glDeleteTextures(4, texS, 0); if (fboMs != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(fboMs), 0); GLES30.glDeleteRenderbuffers(2, intArrayOf(rbC, rbD), 0); fboMs = 0 } }
        val k = min(SCALE[tier], sqrt(MOST[tier] / (viewW.toFloat() * viewH))); fbW = max(32, (viewW * k).toInt()); fbH = max(32, (viewH * k).toInt()); mW = max(8, fbW * 2 / 5); mH = max(8, fbH * 2 / 5)
        texScene = texture(fbW, fbH); fboScene = target(texScene); rbD1 = rbo(GLES30.GL_DEPTH_COMPONENT24, if (MSAA[tier] > 0) 8 else fbW, if (MSAA[tier] > 0) 8 else fbH, 0); if (MSAA[tier] == 0) depth(rbD1); check("scene")
        texM = texture(mW, mH); fboM = target(texM); rbM = rbo(GLES30.GL_DEPTH_COMPONENT16, mW, mH, 0); depth(rbM); check("mirror")
        if (MSAA[tier] > 0) { val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); fboMs = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboMs); rbC = rbo(GLES30.GL_RGBA8, fbW, fbH, MSAA[tier]); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, rbC); rbD = rbo(GLES30.GL_DEPTH_COMPONENT24, fbW, fbH, MSAA[tier]); depth(rbD); check("msaa") }
        for (i in 0..3) { val d = if (i < 2) 4 else 16; texS[i] = texture(max(4, fbW / d), max(4, fbH / d)); fboS[i] = target(texS[i]) }
        shSize = SHADOW[tier]; texSh = gen(); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, shSize, shSize, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null); params(GLES30.GL_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL)
        val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); fboSh = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboSh); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, texSh, 0); GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0); check("shadow"); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    // ------------------------------------------------------------------ une image
    private fun lens(f: RunShot) {
        val e = f.eye; val l = f.look; val dx = l[0] - e[0]; val dy = l[1] - e[1]; val dz = l[2] - e[2]; val n = sqrt(dx * dx + dy * dy + dz * dz); fwd[0] = dx / n; fwd[1] = dy / n; fwd[2] = dz / n
        // le roulis tourne le haut autour de l'axe du regard
        val h = max(1e-4f, sqrt(dx * dx + dz * dz)); val c = cs(f.roll); val s = sn(f.roll); Matrix.setLookAtM(vi, 0, e[0], e[1], e[2], l[0], l[1], l[2], -dz / h * s, c, dx / h * s); Matrix.perspectiveM(pr, 0, f.fov, viewW / viewH.toFloat(), NEAR, FAR); Matrix.multiplyMM(vp, 0, pr, 0, vi, 0)
        for (i in 0 until 16) hm[i] = if (i % 5 == 0) 1f else 0f; hm[5] = -1f; hm[13] = 2f * RunPath.WATER; Matrix.multiplyMM(vpM, 0, vp, 0, hm, 0); eyeM[0] = e[0]; eyeM[1] = 2f * RunPath.WATER - e[1]; eyeM[2] = e[2]
        for (i in 0..2) for (j in 0..3) { planes[i * 8 + j] = vp[j * 4 + 3] + vp[j * 4 + i]; planes[i * 8 + 4 + j] = vp[j * 4 + 3] - vp[j * 4 + i] }
        for (i in 0..5) { val k = 1f / sqrt(planes[i * 4] * planes[i * 4] + planes[i * 4 + 1] * planes[i * 4 + 1] + planes[i * 4 + 2] * planes[i * 4 + 2]); for (j in 0..3) planes[i * 4 + j] *= k }
    }
    private fun seen(x: Float, y: Float, z: Float, r: Float): Boolean { for (i in 0..5) if (planes[i * 4] * x + planes[i * 4 + 1] * y + planes[i * 4 + 2] * z + planes[i * 4 + 3] < -r) return false; return true }

    fun draw(f: RunShot) {
        tris = 0; calls = 0; lens(f); sun(f); gather(f); lamps(f); for (i in 0 until f.ns) { val s = f.slices[i]!!; up(s.rock); up(s.deck) }
        shadows(f); bind(); if (mirror) mirrored(f); scene(f)
        if (fboMs != 0) { GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboMs); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fboScene); GLES30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST); GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT), 0) }
        post(f)
    }

    /** Range les exemplaires : trois paquets par sorte — vus de près, vus de loin, et ceux qui portent une ombre. */
    private fun gather(f: RunShot) {
        cnt.fill(0); val r = f.shR * 1.05f
        for (i in 0 until f.ni) {
            val o = i * RunShot.INST; val k = RunProps.ALL[f.kind[i]]; val m = k.near!!; slot[i] = -1; sslot[i] = -1; val x = f.inst[o]; val y = f.inst[o + 1]; val z = f.inst[o + 2]; val rr = m.reach * f.inst[o + 3] * max(1f, f.inst[o + 9]); val dx = x - f.eye[0]; val dy = y - f.eye[1]; val dz = z - f.eye[2]; val d = sqrt(dx * dx + dy * dy + dz * dz)
            if (d - rr < SEE && seen(x, y, z, rr)) { slot[i] = k.index * 3 + (if (d - rr * 0.5f < k.farAt * NEAR_K[tier]) 0 else 1); cnt[slot[i]]++ }
            if (k.cast) { val ex = x - f.shAt[0]; val ey = y - f.shAt[1]; val ez = z - f.shAt[2]; val t = ex * key[0] + ey * key[1] + ez * key[2]; val q = ex * ex + ey * ey + ez * ez - t * t; val b = r + rr; if (q < b * b && t > -20f && t < 14f) { sslot[i] = k.index * 3 + 2; cnt[sslot[i]]++ } }
        }
        var n = 0; for (b in cnt.indices) { start[b] = n; fill[b] = n; n += cnt[b] }
        for (i in 0 until f.ni) { if (slot[i] >= 0) System.arraycopy(f.inst, i * RunShot.INST, sorted, fill[slot[i]]++ * RunShot.INST, RunShot.INST); if (sslot[i] >= 0) System.arraycopy(f.inst, i * RunShot.INST, sorted, fill[sslot[i]]++ * RunShot.INST, RunShot.INST) }
        instBuf.position(0); instBuf.put(sorted, 0, n * RunShot.INST).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, max(1, n) * RunShot.INST * 4, instBuf, GLES30.GL_STREAM_DRAW)
    }
    private fun draw(m: BMesh, first: Int, n: Int) {
        val g = gpu[m] ?: return; GLES30.glBindVertexArray(g.vao); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); val o = first * RunShot.INST * 4; val s = RunShot.INST * 4
        GLES30.glVertexAttribPointer(5, 4, GLES30.GL_FLOAT, false, s, o); GLES30.glVertexAttribPointer(6, 4, GLES30.GL_FLOAT, false, s, o + 16); GLES30.glVertexAttribPointer(7, 4, GLES30.GL_UNSIGNED_BYTE, true, s, o + 32); GLES30.glVertexAttribPointer(8, 3, GLES30.GL_FLOAT, false, s, o + 36)
        GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_INT, 0, n); tris += g.count / 3 * n; calls++
    }

    /** Les lampes, et pour chaque case du sol les quatre qui y comptent le plus. */
    private fun lamps(f: RunShot) {
        val g = RunShaders.GRID; val w = RunShaders.CELL; cellA.fill(-1); cellW.fill(0f); lampBuf.position(0)
        for (i in 0 until f.nl) { lampBuf.put(f.lamp, i * 7, 4) }; lampBuf.position(RunShaders.LAMPS * 4); for (i in 0 until f.nl) { lampBuf.put(f.lamp, i * 7 + 4, 3); lampBuf.put(0f) }
        for (i in 0 until f.nl) {
            val o = i * 7; val x = f.lamp[o]; val z = f.lamp[o + 2]; val r = f.lamp[o + 3]; val e = f.lamp[o + 4] + f.lamp[o + 5] + f.lamp[o + 6]
            for (cz in floor((z - r) / w).toInt()..floor((z + r) / w).toInt()) for (cx in floor((x - r) / w).toInt()..floor((x + r) / w).toInt()) {
                val dx = max(0f, abs(x - (cx + 0.5f) * w) - w * 0.5f); val dz = max(0f, abs(z - (cz + 0.5f) * w) - w * 0.5f); val d2 = dx * dx + dz * dz; val k = 1f - d2 / (r * r); if (k <= 0f) continue; val b = e * k * k / (0.8f + 0.42f * d2); val q = ((cz and (g - 1)) * g + (cx and (g - 1))) * 4; var p = 4; while (p > 0 && cellW[q + p - 1] < b) p--; if (p == 4) continue
                for (j in 3 downTo p + 1) { cellW[q + j] = cellW[q + j - 1]; cellA[q + j] = cellA[q + j - 1] }; cellW[q + p] = b; cellA[q + p] = i.toByte()
            }
        }
        cellBuf.position(0); cellBuf.put(cellA).position(0); lampBuf.position(0); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texCell); GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, g, g, GLES30.GL_RGBA_INTEGER, GLES30.GL_UNSIGNED_BYTE, cellBuf)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texLamp); GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, RunShaders.LAMPS, 2, GLES30.GL_RGBA, GLES30.GL_FLOAT, lampBuf); if (f.envNew) { f.envNew = false; f.env.position(0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texEnv); GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, g, g, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, f.env) }
    }

    private fun sun(f: RunShot) {
        val r = f.shR; val l = sqrt(f.key[0] * f.key[0] + f.key[1] * f.key[1] + f.key[2] * f.key[2]); for (i in 0..2) key[i] = f.key[i] / l
        Matrix.setLookAtM(shV, 0, key[0] * 20f, key[1] * 20f, key[2] * 20f, 0f, 0f, 0f, 0f, 1f, 0f); v4[0] = f.shAt[0]; v4[1] = f.shAt[1]; v4[2] = f.shAt[2]; v4[3] = 1f; Matrix.multiplyMV(v4, 4, shV, 0, v4, 0); val px = 2f * r / shSize; val cx = Math.round(v4[4] / px) * px; val cy = Math.round(v4[5] / px) * px; val cz = -v4[6]
        Matrix.orthoM(shP, 0, cx - r, cx + r, cy - r, cy + r, cz - 14f, cz + 18f); Matrix.multiplyMM(sh, 0, shP, 0, shV, 0)
        // la place du héros
        Matrix.setIdentityM(hm, 0); Matrix.translateM(hm, 0, f.heroAt[0], f.heroAt[1], f.heroAt[2]); Matrix.rotateM(hm, 0, 180f - f.heroYaw * 180f / PIF, 0f, 1f, 0f); if (f.heroPitch != 0f) Matrix.rotateM(hm, 0, f.heroPitch * 180f / PIF, 1f, 0f, 0f); if (f.heroRoll != 0f) Matrix.rotateM(hm, 0, f.heroRoll * 180f / PIF, 0f, 0f, 1f); Matrix.scaleM(hm, 0, f.heroS, f.heroS, f.heroS); Matrix.invertM(hinv, 0, hm, 0)
    }
    private fun hero(f: RunShot, gl: MascotGl, m: FloatArray, eye: FloatArray) { val h = f.hero ?: return; if (f.heroBlink) return
        Matrix.multiplyMM(hvp, 0, m, 0, hm, 0); v4[0] = eye[0]; v4[1] = eye[1]; v4[2] = eye[2]; v4[3] = 1f; Matrix.multiplyMV(v4, 4, hinv, 0, v4, 0); val dx = f.eye[0] - f.heroAt[0]; val dy = f.eye[1] - f.heroAt[1]; val dz = f.eye[2] - f.heroAt[2]
        if (gl === heroGl) { local(key, heroGl.sun, 0.35f); val s = f.heroSun; for (i in 0..2) { heroGl.sunC[i] = s[i] * 0.58f; heroGl.sky[i] = 0.25f + 1.0f * f.sky[i]; heroGl.gnd[i] = 0.17f + 0.9f * f.gnd[i] }; v4[0] = f.glow[0]; v4[1] = 0.55f; v4[2] = f.glow[2]; local(v4, heroGl.rim, 0f); heroGl.rimC[0] = 0.10f; heroGl.rimC[1] = 0.26f; heroGl.rimC[2] = 0.27f; Matrix.multiplyMV(v4, 4, hinv, 0, floatArrayOf(eye[0], eye[1], eye[2], 1f), 0) }
        val ex = v4[4]; val ey = v4[5]; val ez = v4[6]; gl.draw(h, hvp, ex, ey, ez, sqrt(dx * dx + dy * dy + dz * dz) * 2f * tan(f.fov * PIF / 360f) / fbH / f.heroS, false, 0xD4508E, 0.16f); for (k in 0..2) GLES30.glEnableVertexAttribArray(k); for (k in 0..2) GLES30.glDisableVertexAttribArray(k)
    }
    private fun local(d: FloatArray, o: FloatArray, w: Float) { var l = 0f; for (i in 0..2) { val a = hinv[i] * d[0] + hinv[4 + i] * d[1] + hinv[8 + i] * d[2]; o[i] = a; l += a * a }; l = sqrt(l); for (i in 0..2) o[i] /= l; o[3] = w }

    private fun shadows(f: RunShot) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboSh); GLES30.glViewport(0, 0, shSize, shSize); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(1.8f, 3f)
        val p = pShadow; p.use(); p.m4("uVp", sh); p.f1("uSway", f.time); for (k in RunProps.ALL) { val n = cnt[k.index * 3 + 2]; if (n > 0) draw(k.far!!, start[k.index * 3 + 2], n) }
        if (f.dino) { val q = pDinoSh; q.use(); q.m4("uVp", sh); GLES30.glUniformMatrix4fv(q["uBone"], RunShaders.BONES, false, f.bones, 0); GLES30.glBindVertexArray(furVao); GLES30.glDrawElements(GLES30.GL_TRIANGLES, furN, GLES30.GL_UNSIGNED_INT, 0) }
        GLES30.glBindVertexArray(0); hero(f, heroSh, sh, f.eye); GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
    }
    private fun bind() { fun t(u: Int, k: Int, id: Int) { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + u); GLES30.glBindTexture(k, id) }; t(1, GLES30.GL_TEXTURE_2D, texSh); t(2, GLES30.GL_TEXTURE_2D, texCell); t(3, GLES30.GL_TEXTURE_2D, texLamp); t(4, GLES30.GL_TEXTURE_2D, texEnv); t(5, GLES30.GL_TEXTURE_2D, texM); t(6, GLES30.GL_TEXTURE_3D, texDown); t(0, GLES30.GL_TEXTURE_2D_ARRAY, tex) }
    private fun air(p: Prog, f: RunShot, m: FloatArray, eye: FloatArray, clip: Float) { p.use(); p.m4("uVp", m); p.f3("uEye", eye); p.f1("uTime", f.time); p.f3("uFogA", f.fogA); p.f3("uFogB", f.fogB); p.f4("uFogP", f.fogP); val g = f.glow; val l = sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2]); p.f4("uGlowD", g[0] / l, g[1] / l, g[2] / l, g[3]); p.f3("uGlowC", f.glowC); p.f4("uClip", clip, 0f, RunPath.WATER, 0f); p.i1("uTex", 0) }
    private fun lit(p: Prog, f: RunShot, m: FloatArray, eye: FloatArray, clip: Float) {
        air(p, f, m, eye, clip); p.i1("uShT", 1); p.i1("uCell", 2); p.i1("uLamp", 3); p.i1("uEnv", 4); p.m4("uSh", sh); p.f4("uShP", 1f / shSize, 2.4f * f.shR / shSize, 1f / (12f * 12f), 0f); p.f3("uShC", f.shAt); p.f3("uKey", key); p.f3("uKeyC", f.keyC); p.f3("uSkyC", f.sky); p.f3("uGndC", f.gnd); p.f3("uLakeC", f.lake); GLES30.glUniform4fv(p["uBall"], 6, f.balls, 0); p.f1("uSway", f.time)
    }
    private fun rocks(f: RunShot, p: Prog) { for (i in 0 until f.ns) { val s = f.slices[i]!!; if (!seen(s.mid[0], s.mid[1], s.mid[2], s.reach)) continue; val g = gpu[s.rock] ?: continue; GLES30.glBindVertexArray(g.vao); GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_INT, 0); tris += g.count / 3; calls++ }; if (p === pMRock) return }
    /** Les rails et longerons : un seul exemplaire, posé tel quel. */
    private fun decks(f: RunShot) { GLES30.glVertexAttrib4f(5, 0f, 0f, 0f, 1f); GLES30.glVertexAttrib4f(6, 0f, 0f, 0f, 1f); GLES30.glVertexAttrib4f(7, 1f, 1f, 1f, 1f); GLES30.glVertexAttrib4f(8, 1f, 0f, 0f, 0f)
        for (i in 0 until f.ns) { val s = f.slices[i]!!; if (s.deck.ni == 0 || !seen(s.mid[0], 0f, s.mid[2], RunRock.LEN)) continue; val g = gpu[s.deck] ?: continue; GLES30.glBindVertexArray(g.vao); for (k in 5..8) GLES30.glDisableVertexAttribArray(k); GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_INT, 0); for (k in 5..8) GLES30.glEnableVertexAttribArray(k); tris += g.count / 3; calls++ } }

    /** Le monde vu depuis sous l'eau : roche, objets, lueurs, dinosaure, sans détail. */
    private fun mirrored(f: RunShot) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboM); GLES30.glViewport(0, 0, mW, mH); clear(); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(GLES30.GL_FRONT); val c = RunPath.WATER - 0.05f
        lit(pMSolid, f, vpM, eyeM, c); for (k in RunProps.ALL) { val n = cnt[k.index * 3] + cnt[k.index * 3 + 1]; if (n > 0 && k.farAt > 11f) { if (cnt[k.index * 3] > 0) draw(k.far!!, start[k.index * 3], n) else draw(k.far!!, start[k.index * 3 + 1], n) } }; decks(f)
        if (f.dino) dino(f, vpM, eyeM, false)
        lit(pMRock, f, vpM, eyeM, c); rocks(f, pMRock); GLES30.glCullFace(GLES30.GL_BACK); GLES30.glDisable(GLES30.GL_CULL_FACE); sky(f, true); sparks(f, vpM, eyeM, true)
    }
    private fun clear() { GLES30.glDepthMask(true); GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDisable(GLES30.GL_BLEND) }
    private fun dino(f: RunShot, m: FloatArray, eye: FloatArray, fur: Boolean) {
        val p = if (fur) pFur else pDino; lit(p, f, m, eye, 0f); p.i1("uDown", 6); GLES30.glUniformMatrix4fv(p["uBone"], RunShaders.BONES, false, f.bones, 0); p.f4("uDrag", f.drag); p.f1("uShells", max(1, shells).toFloat()); p.f1("uTall", 1f); p.f4("uLook", f.gaze)
        if (fur) { GLES30.glBindVertexArray(furVao); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, furN, GLES30.GL_UNSIGNED_INT, 0, shells); tris += furN / 3 * shells } else { GLES30.glBindVertexArray(dinoVao); GLES30.glDrawElements(GLES30.GL_TRIANGLES, dinoN, GLES30.GL_UNSIGNED_INT, 0); tris += dinoN / 3 }; calls++
    }
    private fun sky(f: RunShot, flip: Boolean) { val s = pSky; air(s, f, vp, f.eye, 0f); val tv = tan(f.fov * PIF / 360f); val k = if (flip) -1f else 1f; s.f3("uFw", fwd[0], fwd[1] * k, fwd[2]); s.f3("uRt", vi[0], vi[4] * k, vi[8]); s.f3("uUp", vi[1], vi[5] * k, vi[9]); s.f2("uTan", tv * viewW / viewH, tv); GLES30.glDepthRangef(1f, 1f); GLES30.glDepthMask(false); GLES30.glBindVertexArray(quadVao); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4); GLES30.glDepthRangef(0f, 1f); calls++ }
    private fun sparks(f: RunShot, m: FloatArray, eye: FloatArray, flip: Boolean) { if (f.nf == 0) return; val q = pFx; val k = if (flip) -1f else 1f; GLES30.glDepthMask(false); GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFuncSeparate(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE); air(q, f, m, eye, 0f); q.f3("uRt", vi[0], vi[4] * k, vi[8]); q.f3("uUp", vi[1] * k, vi[5], vi[9] * k)
        if (!flip) { fxBuf.position(0); fxBuf.put(f.fx, 0, f.nf * 12).position(0) }; GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fxVbo); if (flip || !mirror) { fxBuf.position(0); fxBuf.put(f.fx, 0, f.nf * 12).position(0); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, f.nf * 48, fxBuf, GLES30.GL_STREAM_DRAW) }
        GLES30.glBindVertexArray(fxVao); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, f.nf); calls++; GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND) }

    private fun scene(f: RunShot) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, if (fboMs != 0) fboMs else fboScene); GLES30.glViewport(0, 0, fbW, fbH); clear()
        // les personnages d'abord : ce qu'ils cachent n'est pas calculé
        GLES30.glBindVertexArray(0); hero(f, heroGl, vp, f.eye); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(GLES30.GL_BACK); if (f.dino) dino(f, vp, f.eye, false)
        val p = pSolid; lit(p, f, vp, f.eye, 0f); for (l in 0..1) for (k in RunProps.ALL) { val b = k.index * 3 + l; val n = cnt[b]; if (n > 0) { if (k.thin) GLES30.glDisable(GLES30.GL_CULL_FACE); draw(if (l == 1) k.far!! else k.near!!, start[b], n); if (k.thin) GLES30.glEnable(GLES30.GL_CULL_FACE) } }; decks(f)
        lit(pRock, f, vp, f.eye, 0f); rocks(f, pRock); GLES30.glDisable(GLES30.GL_CULL_FACE)
        val w = pWater; lit(w, f, vp, f.eye, 0f); w.i1("uMirror", 5); w.f2("uView", 1f / fbW, 1f / fbH); GLES30.glBindVertexArray(quadVao); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4); calls++
        sky(f, false); GLES30.glDepthMask(true)
        if (f.dino && shells > 0) { if (MSAA[tier] > 0) GLES30.glEnable(GLES30.GL_SAMPLE_ALPHA_TO_COVERAGE); GLES30.glEnable(GLES30.GL_CULL_FACE); dino(f, vp, f.eye, true); GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glDisable(GLES30.GL_SAMPLE_ALPHA_TO_COVERAGE) }
        sparks(f, vp, f.eye, false); GLES30.glBindVertexArray(0)
    }

    private fun pass(p: Prog, fbo: Int, w: Int, h: Int, t: Int) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo); GLES30.glViewport(0, 0, w, h); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t); p.i1("uT", 0); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4) }
    private fun post(f: RunShot) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glBindVertexArray(quadVao); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); val aw = max(4, fbW / 4); val ah = max(4, fbH / 4); val bw = max(4, fbW / 16); val bh = max(4, fbH / 16)
        pDown.use(); pDown.f1("uCut", 0.62f); pDown.f2("uPx", 1f / fbW, 1f / fbH); pass(pDown, fboS[0], aw, ah, texScene); pBlur.use(); pBlur.f2("uD", 1f / aw, 0f); pass(pBlur, fboS[1], aw, ah, texS[0]); pBlur.f2("uD", 0f, 1f / ah); pass(pBlur, fboS[0], aw, ah, texS[1])
        pDown.use(); pDown.f1("uCut", -1000f); pDown.f2("uPx", 1f / aw, 1f / ah); pass(pDown, fboS[2], bw, bh, texS[0]); pBlur.use(); pBlur.f2("uD", 1f / bw, 0f); pass(pBlur, fboS[3], bw, bh, texS[2]); pBlur.f2("uD", 0f, 1f / bh); pass(pBlur, fboS[2], bw, bh, texS[3])
        val p = pFinal; p.use(); p.i1("uG", 1); p.i1("uW", 2); p.f2("uPx", 1f / fbW, 1f / fbH); p.f1("uAsp", viewW / viewH.toFloat()); p.f1("uTime", f.time); val c = f.fadeRgb; p.f4("uFade", (c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f, f.fade)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texS[0]); GLES30.glActiveTexture(GLES30.GL_TEXTURE2); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texS[2]); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); pass(p, 0, viewW, viewH, texScene); GLES30.glBindVertexArray(0)
    }

    companion object {
        const val NEAR = 0.35f; const val FAR = 190f; private const val SEE = 105f
        private val SCALE = floatArrayOf(0.55f, 0.70f, 0.85f, 1f); private val MSAA = intArrayOf(0, 0, 4, 4); private val SHADOW = intArrayOf(768, 1024, 1536, 2048); private val MOST = floatArrayOf(0.7e6f, 1.0e6f, 1.5e6f, 2.2e6f); private val NEAR_K = floatArrayOf(0.55f, 0.8f, 1f, 1.4f)
    }
}
