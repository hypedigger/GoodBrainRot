package com.goodbrainrot.app.ui.dragon

import android.opengl.GLES30
import android.opengl.Matrix
import android.util.Log
import java.nio.Buffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// « Ailes de braise » — le moteur (OpenGL ES 3.0).
//
// Une image : 1) les ombres autour du dragon ; 2) le reflet dans l'eau ; 3) la scène anticrénelée : dragon, ouvrages, arbres,
// sol, ciel, eau, puis ce qui est transparent ; 4) les nuages en volume, à petite taille ; 5) halo, rayons, étalonnage.
// Le sol est un seul quadrillage dessiné à toutes les finesses (de 4 m à 256 m), qui lit les cartes de hauteur du pays : rien
// n'est chargé en route. La qualité suit le temps de calcul mesuré. Aucune allocation par image.
// ===========================================================================

/** Les images des matières : rouge et vert = pente, bleu = relief. */
internal interface WingFiles { fun rgb(name: String): ByteBuffer; fun raw(name: String): ByteBuffer }

internal class Prog(val id: Int) {
    private val loc = HashMap<String, Int>()
    operator fun get(n: String): Int = loc.getOrPut(n) { GLES30.glGetUniformLocation(id, n) }
    fun use() = GLES30.glUseProgram(id)
    fun f1(n: String, a: Float) = GLES30.glUniform1f(this[n], a)
    fun f2(n: String, a: Float, b: Float) = GLES30.glUniform2f(this[n], a, b)
    fun f3(n: String, a: Float, b: Float, c: Float) = GLES30.glUniform3f(this[n], a, b, c)
    fun f4(n: String, a: Float, b: Float, c: Float, d: Float) = GLES30.glUniform4f(this[n], a, b, c, d)
    fun v4(n: String, a: FloatArray, c: Int) = GLES30.glUniform4fv(this[n], c, a, 0)
    fun m4(n: String, a: FloatArray) = GLES30.glUniformMatrix4fv(this[n], 1, false, a, 0)
    fun i1(n: String, a: Int) = GLES30.glUniform1i(this[n], a)
}
internal class Gpu(val vbo: Int, val ibo: Int, val count: Int, val type: Int)

internal class WingEngine(val stage: WingStage, private val files: WingFiles) {
    init { WingArt.files = files }
    companion object {
        const val TAG = "WingGl"; const val PATCH = 32
        /** Paliers de qualité : échelle, échantillons, ombres, reflet, nuages (pas), portée des arbres. */
        val SCALE = floatArrayOf(0.50f, 0.62f, 0.75f, 0.90f); val MSAA = intArrayOf(0, 0, 2, 4); val SHADOW = intArrayOf(768, 1024, 1536, 2048); val WOODS = floatArrayOf(420f, 600f, 850f, 1100f); val PUFF = intArrayOf(12, 16, 24, 32); val FINE_TREE = floatArrayOf(45f, 70f, 110f, 160f); val MID_TREE = floatArrayOf(110f, 180f, 300f, 460f)
        @Volatile var goodTier = 2
        val LAYERS = arrayOf("rock", "grass", "snow", "stone", "scale", "skin", "bark", "roof", "leaf", "frond", "hide") + (if (Riders.which > 0) arrayOf("engrave") else emptyArray())
        fun direct(n: Int): ByteBuffer = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())
        fun floats(n: Int): FloatBuffer = direct(n * 4).asFloatBuffer()
    }

    var tier = goodTier; private set
    private var w = 1; private var h = 1; private var fbW = 1; private var fbH = 1
    private lateinit var pLand: Prog; private lateinit var pSky: Prog; private lateinit var pTree: Prog; private lateinit var pTreeSh: Prog; private lateinit var pWater: Prog; private lateinit var pWaterM: Prog
    private lateinit var pDown: Prog; private lateinit var pBlur: Prog; private lateinit var pRays: Prog; private lateinit var pFinal: Prog; private lateinit var pFinalAa: Prog
    private var ubo = 0; private var quad = 0; private var dyn = 0; private var texMat = 0
    private lateinit var pBeast: Prog; private lateinit var pBeastSh: Prog; private var pRider: Prog? = null; private var pRiderSh: Prog? = null; private val riderB = floats(K.ALL * 4); private lateinit var pGiant: Prog; private lateinit var pGiantSh: Prog; private val bodies = HashMap<Beast, Gpu>(); private var uboBones = 0; private val boneB = floats(B.COUNT * 12); private val hide = FloatArray(40)
    private lateinit var pProp: Prog; private lateinit var pPropSh: Prog; private lateinit var pFall: Prog; private lateinit var pSprite: Prog; private lateinit var pCloud: Prog; private lateinit var pMix: Prog
    private var texVol = 0; private var vboFall = 0; private var nFall = 0; private val shapes = HashMap<Mesh, Gpu>(); private var instA = FloatArray(12 * 512); private var instB = floats(12 * 512); private var sprB = floats(8)
    private val frameA = FloatArray(WingShaders.FRAME); private val frameB = floats(WingShaders.FRAME)
    private var patch: Gpu? = null; private var trees: Array<Gpu> = emptyArray()
    // pays chargé
    private var landOf: Land? = null; private var texH = 0; private var texN = 0; private var texHF = 0; private var texNF = 0; private var vboTrees = 0; private val soil = FloatArray(36)
    // cibles
    private var fboMs = 0; private var rbC = 0; private var rbD = 0; private var fbo = 0; private var tex = 0; private var rbD1 = 0; private var fboSh = 0; private var texSh = 0; private var shSize = 1024; private var fboMir = 0; private var texMir = 0; private var rbMir = 0; private var mirW = 1; private var mirH = 1
    private val fboS = IntArray(6); private val texS = IntArray(6)

    private val proj = FloatArray(16); private val view = FloatArray(16); private val vp = FloatArray(16); private val sh = FloatArray(16); private val vpM = FloatArray(16); private val refl = FloatArray(16)
    private val planes = FloatArray(24); private val nodes = FloatArray(260 * 6); private var nNodes = 0; private val nodeB = floats(260 * 6)

    val loader = Steps(TAG)
    /** Prépare tout, un pas à la fois. */
    fun create() {
        landOf = null; fbo = 0; fboSh = 0; zoom = 1f; want = tier; patch = null; shapes.clear(); bodies.clear(); nFall = 0; vboFall = 0; stage.land?.set?.rows?.forEach { it.gpu = null }; loader.clear()
        loader.add {
            val id = IntArray(3); GLES30.glGenBuffers(3, id, 0); ubo = id[0]; quad = id[1]; dyn = id[2]
            val q = floats(8); q.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 32, q, GLES30.GL_STATIC_DRAW)
            pSky = link(WingShaders.SKY_VS, WingShaders.SKY_FS)
        }
        loader.add { pLand = link(WingShaders.LAND_VS, WingShaders.landFs(tier >= 1)) }
        loader.add { pTree = link(WingShaders.treeVs(false), WingShaders.TREE_FS); pTreeSh = link(WingShaders.treeVs(true), WingShaders.TREE_SHADOW_FS) }
        loader.add { pBeast = link(WingShaders.beastVs(false), WingShaders.BEAST_FS); pBeastSh = link(WingShaders.beastVs(true), WingShaders.SHADOW_FS) }
        pRider = null; pRiderSh = null; val who = Riders.which; if (who > 0) { loader.add { pRider = link(RiderShaders.vs(false), RiderShaders.fs(who)); pRiderSh = link(RiderShaders.vs(true), WingShaders.SHADOW_FS) }; loader.add { val b = stage.riderBody ?: Beast(files.raw("rider$who.bin")).also { stage.riderBody = it }; body(b) } }
        loader.add { pGiant = link(WingShaders.giantVs(false), WingShaders.GIANT_FS); pGiantSh = link(WingShaders.giantVs(true), WingShaders.SHADOW_FS) }
        loader.add { val b = stage.beast ?: Beast(files.raw("dragon.bin")).also { stage.beast = it }; body(b); val id = IntArray(1); GLES30.glGenBuffers(1, id, 0); uboBones = id[0] }
        loader.add { pWater = link(WingShaders.WATER_VS, WingShaders.waterFs(false)) }; loader.add { pWaterM = link(WingShaders.WATER_VS, WingShaders.waterFs(true)) }
        loader.add { pProp = link(WingShaders.propVs(false), WingShaders.propFs(tier >= 2)); pPropSh = link(WingShaders.propVs(true), WingShaders.SHADOW_FS) }
        loader.add { pFall = link(WingShaders.FALL_VS, WingShaders.FALL_FS); pSprite = link(WingShaders.SPRITE_VS, WingShaders.SPRITE_FS) }
        loader.add { pCloud = link(WingShaders.QUAD_VS, WingShaders.cloudFs(PUFF[tier])); pMix = link(WingShaders.MIX_VS, WingShaders.MIX_FS) }
        loader.add { val id = IntArray(1); GLES30.glGenTextures(1, id, 0); texVol = id[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, texVol); GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1); val b = WingArt.puffs; b.position(0); GLES30.glTexImage3D(GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RG8, 64, 64, 64, 0, GLES30.GL_RG, GLES30.GL_UNSIGNED_BYTE, b); par(GLES30.GL_TEXTURE_3D, GLES30.GL_LINEAR, GLES30.GL_LINEAR, GLES30.GL_REPEAT); GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_REPEAT) }
        loader.add { pDown = link(WingShaders.QUAD_VS, WingShaders.DOWN_FS); pBlur = link(WingShaders.QUAD_VS, WingShaders.BLUR_FS); pRays = link(WingShaders.QUAD_VS, WingShaders.RAYS_FS) }
        loader.add { pFinal = link(WingShaders.QUAD_VS, WingShaders.finalFs(false)); pFinalAa = link(WingShaders.QUAD_VS, WingShaders.finalFs(true)) }
        loader.add { val id = IntArray(1); GLES30.glGenTextures(1, id, 0); texMat = id[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, texMat); GLES30.glTexImage3D(GLES30.GL_TEXTURE_2D_ARRAY, 0, GLES30.GL_RGB8, 512, 512, LAYERS.size, 0, GLES30.GL_RGB, GLES30.GL_UNSIGNED_BYTE, null) }
        for ((i, n) in LAYERS.withIndex()) loader.add { val b = files.rgb(n); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, texMat); GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1); GLES30.glTexSubImage3D(GLES30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, i, 512, 512, 1, GLES30.GL_RGB, GLES30.GL_UNSIGNED_BYTE, b) }
        loader.add { GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, texMat); GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D_ARRAY); par(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_LINEAR_MIPMAP_LINEAR, GLES30.GL_LINEAR, GLES30.GL_REPEAT) }
        loader.add { makePatch(); trees = Array(6) { upload(WingArt.trees[it]) } }
    }

    // ------------------------------------------------------------------ outils
    private fun compile(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s); val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) { val log = GLES30.glGetShaderInfoLog(s); val bad = Regex("0:(\\d+)").findAll(log).map { it.groupValues[1].toInt() }.toSet(); throw RuntimeException("shader: $log\n" + src.lines().withIndex().filter { it.index + 1 in bad }.joinToString("\n") { "${it.index + 1}: ${it.value}" }) }; return s
    }
    private fun link(vs: String, fs: String): Prog {
        val p = GLES30.glCreateProgram(); GLES30.glAttachShader(p, compile(GLES30.GL_VERTEX_SHADER, vs)); GLES30.glAttachShader(p, compile(GLES30.GL_FRAGMENT_SHADER, fs)); GLES30.glLinkProgram(p)
        val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0); if (ok[0] == 0) throw RuntimeException("link: " + GLES30.glGetProgramInfoLog(p))
        val b = GLES30.glGetUniformBlockIndex(p, "Frame"); if (b >= 0) GLES30.glUniformBlockBinding(p, b, 0); val b1 = GLES30.glGetUniformBlockIndex(p, "Bones"); if (b1 >= 0) GLES30.glUniformBlockBinding(p, b1, 1)
        val r = Prog(p); r.use(); for ((i, n) in arrayOf("uMat", "uShT", "uN", "uNF", "uH", "uHF", "uMir", "uVol").withIndex()) if (r[n] >= 0) r.i1(n, i + 4); return r
    }
    private fun par(t: Int, mi: Int, ma: Int, wr: Int) { GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_MIN_FILTER, mi); GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_MAG_FILTER, ma); GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_WRAP_S, wr); GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_WRAP_T, wr) }
    private fun texture(inner: Int, tw: Int, th: Int, fmt: Int, type: Int, data: Buffer?, mi: Int, ma: Int): Int {
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0]); GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, inner, tw, th, 0, fmt, type, data)
        if (mi == GLES30.GL_LINEAR_MIPMAP_LINEAR) GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D); par(GLES30.GL_TEXTURE_2D, mi, ma, GLES30.GL_CLAMP_TO_EDGE); return id[0]
    }
    private fun rgba(tw: Int, th: Int) = texture(GLES30.GL_RGBA8, tw, th, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null, GLES30.GL_LINEAR, GLES30.GL_LINEAR)
    private fun target(t: Int): Int { val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, id[0]); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, t, 0); return id[0] }
    private fun rb(fmt: Int, tw: Int, th: Int, s: Int): Int { val id = IntArray(1); GLES30.glGenRenderbuffers(1, id, 0); GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, id[0]); if (s > 0) GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, s, fmt, tw, th) else GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, fmt, tw, th); return id[0] }
    private fun check(s: String) { val r = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER); if (r != GLES30.GL_FRAMEBUFFER_COMPLETE) throw RuntimeException("$s: 0x${Integer.toHexString(r)}") }
    fun upload(m: Mesh): Gpu {
        val id = IntArray(2); GLES30.glGenBuffers(2, id, 0); m.data.position(0); m.index.position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, m.verts * Mesh.STRIDE, m.data, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, id[1]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.count * (if (m.wide) 4 else 2), m.index, GLES30.GL_STATIC_DRAW); return Gpu(id[0], id[1], m.count, if (m.wide) GLES30.GL_UNSIGNED_INT else GLES30.GL_UNSIGNED_SHORT)
    }
    private fun uploadBeast(b: Beast): Gpu { val id = IntArray(2); GLES30.glGenBuffers(2, id, 0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, b.verts * Beast.STRIDE, b.data, GLES30.GL_STATIC_DRAW); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, id[1]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, b.count * (if (b.wide) 4 else 2), b.index, GLES30.GL_STATIC_DRAW); return Gpu(id[0], id[1], b.count, if (b.wide) GLES30.GL_UNSIGNED_INT else GLES30.GL_UNSIGNED_SHORT) }
    private fun body(b: Beast): Gpu = bodies.getOrPut(b) { uploadBeast(b) }
    private fun beast(f: Flight, hd: Hide, shadow: Boolean, sun: Float, bare: Boolean = false) {
        val g = body(f.m); val p = if (shadow) pBeastSh else pBeast; boneB.position(0); boneB.put(f.bones.out).position(0); GLES30.glBindBuffer(GLES30.GL_UNIFORM_BUFFER, uboBones); GLES30.glBufferData(GLES30.GL_UNIFORM_BUFFER, B.COUNT * 48, boneB, GLES30.GL_STREAM_DRAW); GLES30.glBindBufferBase(GLES30.GL_UNIFORM_BUFFER, 1, uboBones); p.use(); p.f4("uBody", f.m.scale, 1f, sun, hd.glow)
        if (!shadow) { val c = arrayOf(hd.back, hd.side, hd.belly, hd.horn, hd.skin, hd.iris, hd.cloak, BLACK, hd.sheen, hd.sheen); for (i in 0..9) { for (k in 0..2) hide[i * 4 + k] = c[i][k]; hide[i * 4 + 3] = if (i == 0) hd.spots else if (i == 1) hd.bands else 0f }; p.v4("uHide", hide, 10); p.f4("uLive", f.blink, f.gaze, 0f, if (f === stage.rival) stage.rivalSoot else 0f) }
        trace(g, if (bare || Riders.which > 0 && f === stage.dragon) f.m.parts[f.m.parts.size - 2] else g.count)
    }
    /** Le cavalier : ses propres os, sa cape, ses matières. */
    private fun rider(r: Rider, shadow: Boolean, sun: Float) {
        val p = (if (shadow) pRiderSh else pRider) ?: return; val g = body(r.m); riderB.position(0); riderB.put(r.out).position(0); GLES30.glBindBuffer(GLES30.GL_UNIFORM_BUFFER, uboBones); GLES30.glBufferData(GLES30.GL_UNIFORM_BUFFER, B.COUNT * 48, null, GLES30.GL_STREAM_DRAW); GLES30.glBufferSubData(GLES30.GL_UNIFORM_BUFFER, 0, r.out.size * 4, riderB); GLES30.glBindBufferBase(GLES30.GL_UNIFORM_BUFFER, 1, uboBones); p.use(); p.f4("uBody", r.m.scale, r.cut.long, sun, 0f); p.f4("uCut", r.cut.folds, r.cut.depth, 0f, 0f)
        if (!shadow) { p.v4("uPal", Riders.COATS[r.kind - 1], 16); p.v4("uCape", Riders.cape(r.kind, stage.look1), 2) }; trace(g, g.count)
    }
    private fun trace(g: Gpu, n: Int) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo); val s = Beast.STRIDE; for (i in 0..4) GLES30.glEnableVertexAttribArray(i); GLES30.glVertexAttribPointer(0, 4, GLES30.GL_SHORT, true, s, 0); GLES30.glVertexAttribPointer(1, 4, GLES30.GL_BYTE, true, s, 8); GLES30.glVertexAttribPointer(2, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 12); GLES30.glVertexAttribIPointer(3, 4, GLES30.GL_UNSIGNED_BYTE, s, 16); GLES30.glVertexAttribPointer(4, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 20); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo)
        GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glDrawElements(GLES30.GL_TRIANGLES, n, g.type, 0); GLES30.glEnable(GLES30.GL_CULL_FACE); for (i in 1..4) GLES30.glDisableVertexAttribArray(i)
    }
    /** La grande créature : même squelette souple, autres matières. */
    private fun giant(g: Giant, shadow: Boolean, sun: Float) {
        val b = body(g.m); val p = if (shadow) pGiantSh else pGiant; boneB.position(0); boneB.put(g.bones.out).position(0); GLES30.glBindBuffer(GLES30.GL_UNIFORM_BUFFER, uboBones); GLES30.glBufferData(GLES30.GL_UNIFORM_BUFFER, B.COUNT * 48, boneB, GLES30.GL_STREAM_DRAW); GLES30.glBindBufferBase(GLES30.GL_UNIFORM_BUFFER, 1, uboBones); p.use(); p.f4("uBody", g.m.scale, g.foe.scale, sun, 0f)
        if (!shadow) { p.v4("uHide", g.coat, 10); p.f4("uLive", g.blink, g.gazeX, g.gazeY, g.glow) }; trace(b, b.count)
    }
    private val BLACK = FloatArray(3)
    private fun beasts(shadow: Boolean, l: Land, mirror: Boolean = false) {
        val r = stage.rival; if (r != null && stage.rivalOn && seen(r.pos.x, r.pos.y, r.pos.z, 9f)) beast(r, Hides.RIVALS[stage.rivalLook], shadow, mix(0.35f, 1f, l.sunny(r.pos.x, -r.pos.z)))
        val g = stage.giant; if (g != null && stage.giantOn && (!shadow || tier >= 1) && (!mirror || tier >= 3) && seen(g.pos.x, g.pos.y + 5f * g.foe.scale, g.pos.z, g.radius)) giant(g, shadow, 1f)
        val f = stage.dragon ?: return; val lit = mix(0.35f, 1f, l.sunny(f.pos.x, -f.pos.z)); beast(f, Hides.ALL[stage.look1], shadow, lit); stage.rider?.let { rider(it, shadow, lit) }; val p = stage.pal; if (p != null && stage.palOn > 0f && seen(p.pos.x, p.pos.y, p.pos.z, 5f)) beast(p, Hides.PAL, shadow, mix(0.35f, 1f, l.sunny(p.pos.x, -p.pos.z)), true) }
    /** Ouvrages : chaque forme en un seul tracé, avec les exemplaires visibles. */
    /** [veil] : seconde passe, en transparence, pour ce qui s'efface entre l'œil et le dragon. */
    private fun props(l: Land, shadow: Boolean, mirror: Boolean = false, veil: Boolean = false) {
        val p = if (shadow) pPropSh else pProp; p.use(); if (!shadow) { p.v4("uC", soil, 9); p.f1("uVeil", if (veil) 1f else 0f) }; val e = stage.eye; val N = Row.N
        // tout ce qui se voit part en un seul envoi ; ensuite, un dessin par forme
        val rows = l.set.rows; var n = 0; if (batch.size < rows.size * 2) batch = IntArray(rows.size * 2)
        for (ri in rows.indices) { val r = rows[ri]; val m0 = n; batch[ri * 2] = n
            if (r.gpu != null && r.n > 0 && !(shadow && !r.shadow)) { if ((n + r.n) * N > instA.size) { instA = instA.copyOf((n + r.n) * N * 3 / 2); instB = floats(instA.size) }; val reach = if (shadow) 230f else if (mirror) r.reach * 0.5f else r.reach; val rad = r.mesh.radius
                for (i in 0 until r.n) { val o = i * N; val s = r.a[o + 3]; if (s <= 0f) continue; val x = r.a[o]; val y = r.a[o + 1]; val z = r.a[o + 2]; val dx = x - e.x; val dy = y - e.y; val dz = z - e.z; val d = sqrt(dx * dx + dy * dy + dz * dz); val q = rad * s; if (veil && d - q > stage.thin || d - q > reach || q < d * (if (mirror) 0.010f else 0.0028f)) continue; if (!shadow && !seen(x, y, z, q)) continue; System.arraycopy(r.a, o, instA, n * N, N); n++ } }
            batch[ri * 2 + 1] = n - m0 }
        if (n > 0) { instB.position(0); instB.put(instA, 0, n * N).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, dyn); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, n * N * 4, instB, GLES30.GL_STREAM_DRAW)
            for (ri in rows.indices) { val k = batch[ri * 2 + 1]; if (k == 0) continue; val r = rows[ri]; val g = r.gpu!!; solid(g); p.v4("uWave", r.wave, 1); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, dyn); inst(N * 4, 3, batch[ri * 2] * N * 4); val soft = r.wave[0] != 0f; if (soft) GLES30.glDisable(GLES30.GL_CULL_FACE)
                GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, g.type, 0, k); calls++; if (soft) GLES30.glEnable(GLES30.GL_CULL_FACE) }
            uninst(3) }
        for (i in 1..3) GLES30.glDisableVertexAttribArray(i)
    }
    /** Dessins envoyés pendant la dernière image. */
    var calls = 0; private set
    private var batch = IntArray(0)
    private fun inst(stride: Int, k: Int, at: Int = 0) { for (i in 0 until k) { GLES30.glEnableVertexAttribArray(4 + i); GLES30.glVertexAttribPointer(4 + i, 4, GLES30.GL_FLOAT, false, stride, at + i * 16); GLES30.glVertexAttribDivisor(4 + i, 1) } }
    private fun uninst(k: Int) { for (i in 0 until k) { GLES30.glVertexAttribDivisor(4 + i, 0); GLES30.glDisableVertexAttribArray(4 + i) } }
    private fun falls() {
        if (nFall == 0) return; pFall.use(); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboFall); GLES30.glEnableVertexAttribArray(0); GLES30.glEnableVertexAttribArray(1); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0); GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12)
        GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glDepthMask(false); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, nFall); GLES30.glDepthMask(true); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glDisableVertexAttribArray(1)
    }
    private fun sprites() {
        val s = stage.sprites; if (s.n == 0) return; if (sprB.capacity() < s.a.size) sprB = floats(s.a.size); sprB.position(0); sprB.put(s.a, 0, s.n * Sprites.N).position(0); val p = pSprite; p.use(); p.f3("uRight", view[0], view[4], view[8]); p.f3("uTop", view[1], view[5], view[9])
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, dyn); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, s.n * Sprites.N * 4, sprB, GLES30.GL_STREAM_DRAW); inst(Sprites.N * 4, 3)
        GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glDepthMask(false); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, s.n); GLES30.glDepthMask(true); GLES30.glEnable(GLES30.GL_CULL_FACE); uninst(3)
    }
    /** Nuages : calculés à petite taille, jusqu'à la distance de chaque point de l'image, puis posés dessus. */
    private fun puffs() {
        val w4 = max(8, fbW / 4); val h4 = max(8, fbH / 4); GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glDisable(GLES30.GL_CULL_FACE); pass(pDown, tex, fboS[0], w4, h4, 1f / fbW, 1f / fbH)
        val tv = tan(stage.fov * PI_F / 360f); val tu = tv * w / h; val p = pCloud; p.use(); p.i1("uTex", 0); p.f3("uFw", -view[2], -view[6], -view[10]); p.f3("uRt", view[0] * tu, view[4] * tu, view[8] * tu); p.f3("uUp", view[1] * tv, view[5] * tv, view[9] * tv)
        bind(11, GLES30.GL_TEXTURE_3D, texVol); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboS[5]); GLES30.glViewport(0, 0, w4, h4); bind(0, GLES30.GL_TEXTURE_2D, texS[0]); quadDraw()
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFuncSeparate(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE_MINUS_SRC_ALPHA); pMix.use(); pMix.f1("uZ", (proj[10] * -45f + proj[14]) / 45f); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(false); pass(pMix, texS[5], fbo, fbW, fbH, 1f / w4, 1f / h4); GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glDisable(GLES30.GL_BLEND)
    }
    private fun makePatch() {
        val n = PATCH + 1; val v = floats(n * n * 2); for (j in 0 until n) for (i in 0 until n) { v.put(i.toFloat()); v.put(j.toFloat()) }; v.position(0)
        val ix = direct(PATCH * PATCH * 12).asShortBuffer(); for (j in 0 until PATCH) for (i in 0 until PATCH) { val a = j * n + i; for (k in intArrayOf(a, a + 1, a + n + 1, a, a + n + 1, a + n)) ix.put(k.toShort()) }; ix.position(0)
        val id = IntArray(2); GLES30.glGenBuffers(2, id, 0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, n * n * 8, v, GLES30.GL_STATIC_DRAW); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, id[1]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, PATCH * PATCH * 12, ix, GLES30.GL_STATIC_DRAW)
        patch = Gpu(id[0], id[1], PATCH * PATCH * 6, GLES30.GL_UNSIGNED_SHORT)
    }

    fun resize(vw: Int, vh: Int) { w = max(1, vw); h = max(1, vh); targets() }
    fun quality(t: Int) { if (t == tier) return; val fine = tier >= 1; tier = t; goodTier = t; if (fine != (t >= 1)) loader.add { pLand = link(WingShaders.LAND_VS, WingShaders.landFs(t >= 1)) }; loader.add { pProp = link(WingShaders.propVs(false), WingShaders.propFs(t >= 2)); pCloud = link(WingShaders.QUAD_VS, WingShaders.cloudFs(PUFF[t])) }; targets() }

    /** Finesse de l'image dans le palier présent (1 : la sienne). Elle bouge par petits pas qui ne se voient pas ; le reste ne change que caché. */
    var zoom = 1f; private set
    fun zoom(z: Float) { val q = z.coerceIn(0.70f, 1f); if (q == zoom || fbo == 0) return; zoom = q; scene() }
    /** Palier voulu : pris au prochain moment où la scène est cachée. */
    @Volatile var want = tier
    /** Des programmes ou des textures se préparent : garder la scène cachée. */
    val busy: Boolean get() = loader.busy
    /** Le pays présent est sur la carte graphique, prêt à être dessiné. */
    val landed: Boolean get() = landOf != null && landOf === stage.land && !loader.busy
    fun settle() { if (want != tier && !loader.busy) { val now = SCALE[tier] * zoom; quality(want); zoom((now / SCALE[tier]).coerceIn(0.85f, 1f)) } }

    private fun targets() {
        if (fboSh != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(fboSh), 0); GLES30.glDeleteTextures(1, intArrayOf(texSh), 0) }
        val D24 = GLES30.GL_DEPTH_COMPONENT24; shSize = SHADOW[tier]; texSh = texture(D24, shSize, shSize, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null, GLES30.GL_LINEAR, GLES30.GL_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL)
        val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); fboSh = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboSh); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, texSh, 0); GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0); check("ombres"); scene()
    }
    /** Tout ce qui a la taille de l'image. */
    private fun scene() {
        if (fbo != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0); GLES30.glDeleteTextures(1, intArrayOf(tex), 0); GLES30.glDeleteRenderbuffers(1, intArrayOf(rbD1), 0); GLES30.glDeleteFramebuffers(6, fboS, 0); GLES30.glDeleteTextures(6, texS, 0)
            GLES30.glDeleteFramebuffers(1, intArrayOf(fboMir), 0); GLES30.glDeleteTextures(1, intArrayOf(texMir), 0); GLES30.glDeleteRenderbuffers(1, intArrayOf(rbMir), 0); if (fboMs != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(fboMs), 0); GLES30.glDeleteRenderbuffers(2, intArrayOf(rbC, rbD), 0); fboMs = 0 }
        }
        val k = min(SCALE[tier], sqrt(2_000_000f / (w.toFloat() * h))) * zoom; fbW = max(32, (w * k).toInt()); fbH = max(32, (h * k).toInt()); val D24 = GLES30.GL_DEPTH_COMPONENT24
        tex = rgba(fbW, fbH); fbo = target(tex); rbD1 = rb(D24, fbW, fbH, 0); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbD1); check("scene")
        if (MSAA[tier] > 0) { val id = IntArray(1); GLES30.glGenFramebuffers(1, id, 0); fboMs = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboMs); rbC = rb(GLES30.GL_RGBA8, fbW, fbH, MSAA[tier]); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, rbC); rbD = rb(D24, fbW, fbH, MSAA[tier]); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbD); check("msaa") }
        for (i in 0..5) { val d = if (i < 2 || i >= 4) 4 else 12; texS[i] = rgba(max(8, fbW / d), max(8, fbH / d)); fboS[i] = target(texS[i]) }
        val q = if (tier >= 3) 2 else 3; mirW = max(16, fbW / q); mirH = max(16, fbH / q); texMir = rgba(mirW, mirH); fboMir = target(texMir); rbMir = rb(D24, mirW, mirH, 0); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbMir); check("reflet"); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun adopt(l: Land) {
        if (landOf != null) { GLES30.glDeleteTextures(4, intArrayOf(texH, texN, texHF, texNF), 0); GLES30.glDeleteBuffers(1, intArrayOf(vboTrees), 0) }
        texH = texture(GLES30.GL_RG32F, Land.NX, Land.NT, GLES30.GL_RG, GLES30.GL_FLOAT, l.hBuf, GLES30.GL_NEAREST, GLES30.GL_NEAREST); texHF = texture(GLES30.GL_RG32F, Land.FX, Land.FT, GLES30.GL_RG, GLES30.GL_FLOAT, l.farBuf, GLES30.GL_NEAREST, GLES30.GL_NEAREST)
        texN = texture(GLES30.GL_RGBA8, Land.NX, Land.NT, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, l.nBuf, GLES30.GL_LINEAR_MIPMAP_LINEAR, GLES30.GL_LINEAR); texNF = texture(GLES30.GL_RGBA8, Land.FX, Land.FT, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, l.farN, GLES30.GL_LINEAR_MIPMAP_LINEAR, GLES30.GL_LINEAR)
        val id = IntArray(1); GLES30.glGenBuffers(1, id, 0); vboTrees = id[0]; val b = floats(max(8, l.trees.size)); b.put(l.trees).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboTrees); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, max(8, l.trees.size) * 4, b, GLES30.GL_STATIC_DRAW)
        val s = l.plan.soil; val c = arrayOf(s.grass0, s.grass1, s.rock0, s.rock1, s.snow, s.shore, s.leaf0, s.water0, s.leaf1); for (i in 0..8) { for (k in 0..2) soil[i * 4 + k] = c[i][k]; soil[i * 4 + 3] = if (i < 3) s.water1[i] else 0f }
        // les ouvrages et les cascades
        val old = shapes.keys.filter { m -> l.set.rows.none { it.mesh === m } }; for (m in old) { val g = shapes.remove(m)!!; GLES30.glDeleteBuffers(2, intArrayOf(g.vbo, g.ibo), 0) }
        for (r in l.set.rows) r.gpu = shapes.getOrPut(r.mesh) { upload(r.mesh) }
        nFall = l.set.nFall; if (nFall > 0) { if (vboFall == 0) { GLES30.glGenBuffers(1, id, 0); vboFall = id[0] }; val f = floats(nFall * 6); f.put(l.set.falls, 0, nFall * 6).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboFall); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, nFall * 24, f, GLES30.GL_STATIC_DRAW) }
        landOf = l
    }

    // ------------------------------------------------------------------ une image
    /** [out] : où dessiner le résultat (0 : l'écran). Rend faux tant que rien n'est prêt. */
    fun draw(out: Int = 0): Boolean {
        if (stage.hidden) settle(); calls = 0
        val l = stage.land; if (loader.step() || l == null || fbo == 0) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, out); GLES30.glViewport(0, 0, w, h); GLES30.glClearColor(0.80f, 0.86f, 0.92f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return false }
        if (landOf !== l) adopt(l) else for (r in l.set.rows) if (r.gpu == null) r.gpu = shapes.getOrPut(r.mesh) { upload(r.mesh) }
        val m = l.plan.mood; val e = stage.eye; val k = stage.look
        Matrix.perspectiveM(proj, 0, stage.fov, w.toFloat() / h, 0.7f, 14000f); Matrix.setLookAtM(view, 0, e.x, e.y, e.z, k.x, k.y, k.z, stage.up.x, stage.up.y, stage.up.z); Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(GLES30.GL_BACK); GLES30.glFrontFace(GLES30.GL_CCW); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glColorMask(true, true, true, true); GLES30.glDepthMask(true)
        bind(4, GLES30.GL_TEXTURE_2D_ARRAY, texMat); bind(6, GLES30.GL_TEXTURE_2D, texN); bind(7, GLES30.GL_TEXTURE_2D, texNF); bind(8, GLES30.GL_TEXTURE_2D, texH); bind(9, GLES30.GL_TEXTURE_2D, texHF); bind(5, GLES30.GL_TEXTURE_2D, 0)
        // 1) ombres
        shadowBox(m); frameUp(l, vp, e.x, e.y, e.z, -1e6f, false); cull(vp)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboSh); GLES30.glViewport(0, 0, shSize, shSize); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(1.8f, 3f)
        beasts(true, l); props(l, true); woods(l, true); GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        // 2) reflet
        val water = l.plan.water; val mirror = tier >= 2 && l.plan.soil.lava < 0.5f && water > -900f && e.y - water < 260f; bind(5, GLES30.GL_TEXTURE_2D, texSh)
        if (mirror) {
            Matrix.setIdentityM(refl, 0); refl[5] = -1f; refl[13] = 2f * water; Matrix.multiplyMM(vpM, 0, vp, 0, refl, 0); frameUp(l, vpM, e.x, 2f * water - e.y, e.z, water - 0.4f, false); cull(vpM)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboMir); GLES30.glViewport(0, 0, mirW, mirH); GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glFrontFace(GLES30.GL_CW)
            beasts(false, l, true); props(l, false, true); land(l, 1); woods(l, false, true); sky(true); GLES30.glFrontFace(GLES30.GL_CCW)
        }
        // 3) scène
        frameUp(l, vp, e.x, e.y, e.z, -1e6f, true); cull(vp)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, if (fboMs != 0) fboMs else fbo); GLES30.glViewport(0, 0, fbW, fbH); GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        beasts(false, l); props(l, false); woods(l, false); land(l, 0); sky(false)
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFuncSeparate(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE)
        if (water > -900f) { bind(10, GLES30.GL_TEXTURE_2D, texMir); val p = if (mirror) pWaterM else pWater; p.use(); p.v4("uC", soil, 9); p.f2("uPx", 1f / fbW, 1f / fbH); GLES30.glDisable(GLES30.GL_CULL_FACE); quadDraw(); GLES30.glEnable(GLES30.GL_CULL_FACE) }
        falls(); if (stage.thin > 0f) { GLES30.glDepthMask(false); props(l, false, veil = true); GLES30.glDepthMask(true) }; GLES30.glDisable(GLES30.GL_BLEND)
        if (fboMs != 0) { GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboMs); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fbo); GLES30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT, GLES30.GL_NEAREST); GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT), 0) }
        if (m.sea[2] > 0f) puffs()
        // orbes, feux et brume après les nuages, sinon ils pâlissent ; la profondeur sert jusque-là
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo); GLES30.glViewport(0, 0, fbW, fbH); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFuncSeparate(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE); sprites(); GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, 1, intArrayOf(GLES30.GL_DEPTH_ATTACHMENT), 0)
        post(m, out); return true
    }
    private fun bind(u: Int, t: Int, id: Int) { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + u); GLES30.glBindTexture(t, id) }

    private fun frameUp(l: Land, m: FloatArray, ex: Float, ey: Float, ez: Float, clip: Float, main: Boolean) {
        val a = frameA; val d = l.plan.mood; System.arraycopy(m, 0, a, 0, 16); System.arraycopy(sh, 0, a, 16, 16); val s = l.plan.soil
        fun v(i: Int, x: Float, y: Float, z: Float, q: Float) { val o = 32 + i * 4; a[o] = x; a[o + 1] = y; a[o + 2] = z; a[o + 3] = q }
        fun c(i: Int, x: FloatArray, q: Float) = v(i, x[0], x[1], x[2], q)
        v(0, ex, ey, ez, stage.clock % 3600f); c(1, d.sun, d.expo); c(2, d.sunC, d.night); c(3, d.skyC, d.aurora); c(4, d.gndC, d.stars); val dg = stage.dragon?.pos; val gx = (dg?.x ?: ex) - ex; val gy = (dg?.y ?: ey) - ey; val gz = (dg?.z ?: (ez - 1f)) - ez; val gn = 1f / sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(0.01f); c(5, d.zenith, gx * gn); c(6, d.horizon, gy * gn); c(7, d.glow, gz * gn)
        v(8, d.air[0], d.air[1], d.air[2], d.air[3]); v(9, d.clouds[0], d.clouds[1], 0f, 0f); v(10, 1f / shSize, 1f, shBias, 1f)
        v(11, Land.X0, Land.T0, 1f / Land.CELL, if (main) stage.thin else 0f); v(12, Land.FX0, Land.FT0, 1f / Land.FAR, clip); v(13, l.plan.water, s.lava, s.snowLine, s.snowSoft)
        for (i in 0..3) { val o = i * 8; val f = stage.fires; v(14 + i, f[o], f[o + 1], f[o + 2], f[o + 3]); v(18 + i, f[o + 4], f[o + 5], f[o + 6], 0f) }
        v(22, d.sea[0], d.sea[1], d.sea[2], 0f); v(23, stage.flash[0], stage.flash[1], stage.flash[2], stage.flash[3]); frameB.position(0); frameB.put(a).position(0)
        GLES30.glBindBuffer(GLES30.GL_UNIFORM_BUFFER, ubo); GLES30.glBufferData(GLES30.GL_UNIFORM_BUFFER, a.size * 4, frameB, GLES30.GL_STREAM_DRAW); GLES30.glBindBufferBase(GLES30.GL_UNIFORM_BUFFER, 0, ubo)
    }
    private var shBias = 0.1f
    /** Un carré d'ombres devant la caméra, calé sur ses propres points pour ne pas trembler. */
    private fun shadowBox(m: WingMood) {
        val span = if (tier >= 2) 85f else 70f; val d = m.sun; var rx = -d[2]; var rz = d[0]; val n = 1f / sqrt(rx * rx + rz * rz).coerceAtLeast(1e-4f); rx *= n; rz *= n; val ux = -d[1] * rz; val uy = d[0] * rz - d[2] * rx; val uz = d[1] * rx   // u = d × r ... repère de la lumière
        val e = stage.eye; val k = stage.look; val fx = k.x - e.x; val fy = k.y - e.y; val fz = k.z - e.z; val q = 1f / sqrt(fx * fx + fy * fy + fz * fz); val cx = e.x + fx * q * span * 0.86f; val cy = e.y + fy * q * span * 0.86f; val cz = e.z + fz * q * span * 0.86f; val tx = 2f * span / shSize
        val a = floor((cx * rx + cz * rz) / tx) * tx; val b = floor((cx * ux + cy * uy + cz * uz) / tx) * tx; val c = cx * d[0] + cy * d[1] + cz * d[2]; val zr = 260f
        sh[0] = rx / span; sh[4] = 0f; sh[8] = rz / span; sh[12] = -a / span; sh[1] = ux / span; sh[5] = uy / span; sh[9] = uz / span; sh[13] = -b / span; sh[2] = -d[0] / zr; sh[6] = -d[1] / zr; sh[10] = -d[2] / zr; sh[14] = c / zr; sh[3] = 0f; sh[7] = 0f; sh[11] = 0f; sh[15] = 1f; shBias = tx * 1.7f
    }
    private fun cull(m: FloatArray) {
        for (i in 0..2) for (j in 0..3) { planes[i * 8 + j] = m[j * 4 + 3] + m[j * 4 + i]; planes[i * 8 + 4 + j] = m[j * 4 + 3] - m[j * 4 + i] }
        for (i in 0..5) { val n = 1f / sqrt(planes[i * 4] * planes[i * 4] + planes[i * 4 + 1] * planes[i * 4 + 1] + planes[i * 4 + 2] * planes[i * 4 + 2]); for (j in 0..3) planes[i * 4 + j] *= n }
    }
    fun seen(x: Float, y: Float, z: Float, r: Float): Boolean { for (i in 0..5) if (planes[i * 4] * x + planes[i * 4 + 1] * y + planes[i * 4 + 2] * z + planes[i * 4 + 3] < -r) return false; return true }
    private fun boxSeen(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float): Boolean { for (i in 0..5) { val a = planes[i * 4]; val b = planes[i * 4 + 1]; val c = planes[i * 4 + 2]; if (a * (if (a > 0f) x1 else x0) + b * (if (b > 0f) y1 else y0) + c * (if (c > 0f) z1 else z0) + planes[i * 4 + 3] < 0f) return false }; return true }

    // ------------------------------------------------------------------ sol
    private fun pick(l: Land, x: Float, t: Float, lod: Int, bias: Int) {
        val size = 128f * (1 shl lod); val lo = l.lowest(x, t, size); if (!boxSeen(x, l.loY, -t - size, x + size, l.hiY, -t) || lo > 1e8f) return
        val ex = stage.eye.x; val et = -stage.eye.z; val dx = max(0f, max(x - ex, ex - x - size)); val dt = max(0f, max(t - et, et - t - size)); val d = sqrt(dx * dx + dt * dt)
        if (lod > bias && d < range(lod - 1, bias)) { val s = size / 2f; pick(l, x, t, lod - 1, bias); pick(l, x + s, t, lod - 1, bias); pick(l, x, t + s, lod - 1, bias); pick(l, x + s, t + s, lod - 1, bias); return }
        if (nNodes >= 260) return; val o = nNodes++ * 6; nodes[o] = x; nodes[o + 1] = t; nodes[o + 2] = size / PATCH; nodes[o + 3] = lod.toFloat(); val r = range(lod, bias); nodes[o + 4] = if (lod >= 6) 1e9f else r * 0.70f; nodes[o + 5] = 1f / (r * 0.26f)
    }
    private fun range(lod: Int, bias: Int): Float = 128f * (1 shl lod) * (if (bias > 0) 1.5f else if (tier >= 3) 2.7f else if (tier == 2) 2.3f else 1.9f)

    private fun land(l: Land, bias: Int) {
        nNodes = 0; val s = 128f * 64f; for (j in -1..1) for (i in -1..0) pick(l, i * s, j * s, 6, bias); if (nNodes == 0) return
        nodeB.position(0); nodeB.put(nodes, 0, nNodes * 6).position(0); val p = pLand; p.use(); p.v4("uC", soil, 9); p.f1("uReach", WOODS[tier] * (if (bias > 0) 0.6f else 1f)); val g = patch!!
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, dyn); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, nNodes * 24, nodeB, GLES30.GL_STREAM_DRAW)
        GLES30.glEnableVertexAttribArray(4); GLES30.glEnableVertexAttribArray(5); GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, 24, 0); GLES30.glVertexAttribPointer(5, 2, GLES30.GL_FLOAT, false, 24, 16); GLES30.glVertexAttribDivisor(4, 1); GLES30.glVertexAttribDivisor(5, 1)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, g.type, 0, nNodes); GLES30.glVertexAttribDivisor(4, 0); GLES30.glVertexAttribDivisor(5, 0); GLES30.glDisableVertexAttribArray(4); GLES30.glDisableVertexAttribArray(5)
    }

    // ------------------------------------------------------------------ arbres
    private fun solid(g: Gpu) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo); val s = Mesh.STRIDE; for (i in 0..3) GLES30.glEnableVertexAttribArray(i); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, s, 0); GLES30.glVertexAttribPointer(1, 4, GLES30.GL_BYTE, true, s, 12); GLES30.glVertexAttribPointer(2, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 16); GLES30.glVertexAttribPointer(3, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 20); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo)
    }
    private fun woods(l: Land, shadow: Boolean, mirror: Boolean = false) {
        if (l.trees.isEmpty()) return
        val p = if (shadow) pTreeSh else pTree; p.use(); if (!shadow) p.v4("uC", soil, 9)
        val ex = stage.eye.x; val et = -stage.eye.z; val reach = if (shadow) 170f else if (mirror) WOODS[tier] * 0.6f else WOODS[tier]; val fine = if (shadow || mirror) 0f else FINE_TREE[tier]; val mid = if (mirror) 0f else MID_TREE[tier]; GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glEnableVertexAttribArray(4); GLES30.glEnableVertexAttribArray(5); GLES30.glVertexAttribDivisor(4, 1); GLES30.glVertexAttribDivisor(5, 1)
        for (kind in 0..1) for (lod in 0..2) {
            val near = if (lod == 0) 0f else if (lod == 1) fine else mid; val away = if (lod == 0) fine else if (lod == 1) mid else 1e9f; if (away <= near || near > reach) continue; if (lod == 2) GLES30.glEnable(GLES30.GL_CULL_FACE) else GLES30.glDisable(GLES30.GL_CULL_FACE); val g = trees[kind * 3 + lod]; solid(g); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboTrees)
            p.f4("uFade", reach * 0.86f, reach, near, away)
            val i0 = max(0, ((ex - reach - Land.X0) / Land.TILE).toInt()); val i1 = min(Land.TX - 1, ((ex + reach - Land.X0) / Land.TILE).toInt()); val j0 = max(0, ((et - reach - Land.T0) / Land.TILE).toInt()); val j1 = min(Land.TT - 1, ((et + reach - Land.T0) / Land.TILE).toInt())
            val f = l.first[kind]; var from = 0; var to = 0
            fun flush() { if (to > from) { val o = from * 32; GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, 32, o); GLES30.glVertexAttribPointer(5, 4, GLES30.GL_FLOAT, false, 32, o + 16); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, g.type, 0, to - from); calls++ } }
            for (j in j0..j1) for (i in i0..i1) {
                val id = j * Land.TX + i; val q0 = f[id]; val q1 = f[id + 1]; if (q0 == q1) continue; val x = Land.X0 + i * Land.TILE; val t = Land.T0 + j * Land.TILE
                val dx = max(0f, max(x - ex, ex - x - Land.TILE)); val dt = max(0f, max(t - et, et - t - Land.TILE)); val d = sqrt(dx * dx + dt * dt); if (d > reach || d > away || d + 92f < near) continue
                if (!shadow && !boxSeen(x - 6f, l.tileLo[id] - 2f, -t - Land.TILE - 6f, x + Land.TILE + 6f, l.tileHi[id], -t + 6f)) continue
                if (q0 != to) { flush(); from = q0 }; to = q1
            }
            flush()
        }
        GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glVertexAttribDivisor(4, 0); GLES30.glVertexAttribDivisor(5, 0); GLES30.glDisableVertexAttribArray(4); GLES30.glDisableVertexAttribArray(5); for (i in 1..3) GLES30.glDisableVertexAttribArray(i)
    }

    // ------------------------------------------------------------------ ciel et image finale
    private fun quadDraw() { GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4) }
    private fun sky(mirror: Boolean) {
        val tv = tan(stage.fov * PI_F / 360f); val tu = tv * w / h; val y = if (mirror) -1f else 1f; val p = pSky; p.use()
        p.f3("uFw", -view[2], -view[6] * y, -view[10]); p.f3("uRt", view[0] * tu, view[4] * tu * y, view[8] * tu); p.f3("uUp", view[1] * tv, view[5] * tv * y, view[9] * tv)
        GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glDepthMask(false); quadDraw(); GLES30.glDepthMask(true); GLES30.glEnable(GLES30.GL_CULL_FACE)
    }
    private fun post(m: WingMood, out: Int) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glDisable(GLES30.GL_CULL_FACE); val w4 = max(8, fbW / 4); val h4 = max(8, fbH / 4); val w12 = max(8, fbW / 12); val h12 = max(8, fbH / 12)
        pass(pDown, tex, fboS[0], w4, h4, 1f / fbW, 1f / fbH)
        // rayons, si le soleil est dans l'image ou tout près
        val s = m.sun; val e = stage.eye; val x = e.x + s[0] * 1000f; val y = e.y + s[1] * 1000f; val z = e.z + s[2] * 1000f; val cw = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]; var ray = 0f; var sx = 0.5f; var sy = 0.5f
        if (cw > 0f && tier >= 1) { sx = (vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / cw * 0.5f + 0.5f; sy = (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / cw * 0.5f + 0.5f; val o = max(abs(sx - 0.5f), abs(sy - 0.5f)); ray = (1f - step01(0.55f, 1.0f, o)) * (if (m.night > 0.5f) 0.25f else 1f) }
        if (ray > 0f) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboS[4]); GLES30.glViewport(0, 0, w4, h4); pRays.use(); pRays.i1("uTex", 0); pRays.f4("uAt", sx, sy, 1f, w.toFloat() / h); bind(0, GLES30.GL_TEXTURE_2D, texS[0]); quadDraw() }
        pass(pBlur, texS[0], fboS[1], w4, h4, 1.15f / w4, 0f); pass(pBlur, texS[1], fboS[0], w4, h4, 0f, 1.15f / h4); pass(pDown0(), texS[0], fboS[2], w12, h12, 0f, 0f); pass(pBlur, texS[2], fboS[3], w12, h12, 1.2f / w12, 0f); pass(pBlur, texS[3], fboS[2], w12, h12, 0f, 1.2f / h12)
        val p = if (fboMs != 0) pFinal else pFinalAa; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, out); GLES30.glViewport(0, 0, w, h); p.use(); bind(3, GLES30.GL_TEXTURE_2D, texS[4]); bind(2, GLES30.GL_TEXTURE_2D, texS[2]); bind(1, GLES30.GL_TEXTURE_2D, texS[0]); bind(0, GLES30.GL_TEXTURE_2D, tex)
        p.i1("uTex", 0); p.i1("uHalo", 1); p.i1("uWide", 2); p.i1("uRays", 3); p.f2("uPx", 1f / fbW, 1f / fbH); val g = m.grade; p.f4("uGrade", g[0], g[1], g[2], g[3]); val c = m.glow; val mx = max(c[0], max(c[1], c[2])).coerceAtLeast(1e-3f); p.f4("uRayC", sqrt(c[0] / mx), sqrt(c[1] / mx), sqrt(c[2] / mx), ray * 0.55f); p.f4("uMix", 0.85f, stage.fadeTone, stage.fade, 0f)
        quadDraw(); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glEnable(GLES30.GL_CULL_FACE)
    }
    private fun pDown0() = pBlur
    private fun pass(p: Prog, t: Int, f: Int, tw: Int, th: Int, px: Float, py: Float) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, f); GLES30.glViewport(0, 0, tw, th); p.use(); bind(0, GLES30.GL_TEXTURE_2D, t); p.i1("uTex", 0); p.f2("uPx", px, py); quadDraw() }
}

/** Petits pas de préparation, un ou deux par image (voir GlLoader). */
internal class Steps(private val tag: String) {
    private val todo = ArrayDeque<() -> Unit>(); private var t0 = 0L; private var worst = 0L
    fun clear() = todo.clear(); val busy: Boolean get() = todo.isNotEmpty()
    fun add(f: () -> Unit) { if (todo.isEmpty()) { t0 = System.nanoTime(); worst = 0L }; todo.addLast(f) }
    fun step(): Boolean {
        if (todo.isEmpty()) return false; val a = System.nanoTime()
        do todo.removeFirst()() while (todo.isNotEmpty() && System.nanoTime() - a < 8_000_000L)
        val b = System.nanoTime(); worst = max(worst, b - a); if (todo.isEmpty()) Log.i(tag, "ready in ${(b - t0) / 1_000_000} ms, longest step ${worst / 1_000_000} ms"); return true
    }
}

/** Les formes, construites une seule fois. */
internal object WingArt {
    @Volatile var files: WingFiles? = null
    val trees: Array<Mesh> by lazy { WingTrees.all() }
    /** Ouate des nuages : 64³ points qui se raccordent ; rouge : masses rondes, vert : bourgeons. */
    val puffs: ByteBuffer by lazy {
        val n = 64; val o = WingEngine.direct(n * n * n * 2)
        fun cells(x: Float, y: Float, z: Float, f: Int, s: Int): Float { val a = x * f; val b = y * f; val c = z * f; val i = floor(a).toInt(); val j = floor(b).toInt(); val k = floor(c).toInt(); var m = 9f
            for (dk in -1..1) for (dj in -1..1) for (di in -1..1) { val u = Math.floorMod(i + di, f); val v = Math.floorMod(j + dj, f); val w = Math.floorMod(k + dk, f); val h = u + v * 37 + w * 1291; val px = i + di + chance(h, s) - a; val py = j + dj + chance(h, s + 1) - b; val pz = k + dk + chance(h, s + 2) - c; m = min(m, px * px + py * py + pz * pz) }; return 1f - sat(sqrt(m)) }
        fun soft(x: Float, y: Float, z: Float, f: Int, s: Int): Float { val a = x * f; val b = y * f; val c = z * f; val i = floor(a).toInt(); val j = floor(b).toInt(); val k = floor(c).toInt(); val h = { q: Float -> q * q * (3f - 2f * q) }; val u = h(a - i); val v = h(b - j); val w = h(c - k); var r = 0f
            for (dk in 0..1) for (dj in 0..1) for (di in 0..1) r += chance(Math.floorMod(i + di, f) + Math.floorMod(j + dj, f) * 37 + Math.floorMod(k + dk, f) * 1291, s) * (if (di == 0) 1f - u else u) * (if (dj == 0) 1f - v else v) * (if (dk == 0) 1f - w else w); return r }
        Land.rows(n) { k -> for (j in 0 until n) for (i in 0 until n) { val x = i / 64f; val y = j / 64f; val z = k / 64f; val w = cells(x, y, z, 4, 1) * 0.60f + cells(x, y, z, 8, 5) * 0.28f + cells(x, y, z, 16, 9) * 0.12f; val p = soft(x, y, z, 4, 21) * 0.5f + soft(x, y, z, 8, 23) * 0.3f + soft(x, y, z, 16, 25) * 0.2f
            val a = sat((w * 0.62f + p * 0.62f - 0.28f) * 1.45f); val d = 1f - (cells(x, y, z, 6, 31) * 0.6f + cells(x, y, z, 12, 35) * 0.4f); val q = (k * n * n + j * n + i) * 2; o.put(q, (a * 255f).toInt().toByte()); o.put(q + 1, (sat(d) * 255f).toInt().toByte()) } }
        o.position(0); o
    }
}
