package com.goodbrainrot.app.ui.lab

import android.opengl.GLES30
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// « Le petit laboratoire » — le moteur d'image, sans rien d'Android que les appels OpenGL ES 3.0 (il tourne aussi sur un banc, sur PC).
//
// Au départ : la pièce est filmée une fois en cube (fond flou, reflets, lumière des creux). Une image : 1) l'ombre de la lampe ;
// 2) la carte vue de dessous ; 3) la scène anticrénelée : objets, établi, mousse, fond, puis les verres et ce qui vole ; 4) flou
// d'objectif, halo, étalonnage. La scène ([Shot]) est remplie par [LabStage]. Aucune allocation par image.
// ===========================================================================

/** Les images des matières, telles quelles (rouge, vert, bleu). */
internal class Pic(val w: Int, val h: Int, val rgb: ByteBuffer)
internal fun interface LabFiles { fun get(name: String): Pic }

/** Comment un objet se dessine. */
/** MASK : ne se voit pas, mais cache le liquide qui serait derrière (le creux d'un bateau). */
internal enum class How { SOLID, BENCH, GLASS, CLEAR, BEAM, MASK, WATER }

internal class Thing { lateinit var mesh: Mesh; var how = How.SOLID; val m = FloatArray(16); val tint = FloatArray(4); val glow = FloatArray(4); /** Plan de coupe (normale, distance) : ce qui dépasse n'est pas montré ; vu de dos, c'est la surface d'un liquide ou d'une poudre. */ val cut = FloatArray(4); var cast = 1f; var depth = 0f; /** Posée sur l'eau : la surface ne la montre que si elle est derrière. */ var afloat = 0f; /** -1 : le socle et son sable ; 1 : au sec bien que sous le niveau de l'eau (à bord) ; 2 : une coque, sèche en dedans, mouillée au dehors. */ var air = 0f }

/** Ce qu'il faut dessiner, et d'où on le regarde. */
internal class Shot {
    val eye = floatArrayOf(0f, 3.4f, 6.4f); val look = floatArrayOf(0f, 0.6f, 0f); var fov = 40f; var time = 0f; var focus = 6f; var free = 1.0f; var farBlur = 0.20f; var nearBlur = 0.25f; var veil = 0f
    /** Lampe : vers elle, sa couleur ; le milieu de sa flaque. */
    val key = floatArrayOf(-0.66f, 0.66f, 0.30f); val keyC = floatArrayOf(3.00f, 2.28f, 1.54f); val pool = floatArrayOf(0f, 0.2f); val shAt = floatArrayOf(0f, 0.5f, 0.3f); var shR = 3.6f; var dim = 1f; var room = 1f
    val lampP = FloatArray(12); val lampC = FloatArray(12)
    /** L'aquarium : milieu et demi-tailles ; fond, niveau, agitation, présence ; ronds dans l'eau (place, âge, force). Les [deep] premières vignettes sont sous l'eau. */
    val pondA = FloatArray(4); val pondB = FloatArray(4); val rings = FloatArray(48); var deep = 0
    val things = Array(420) { Thing() }; var n = 0
    /** Vignettes : place et taille, couleur et force, sorte / angle / étirement. */
    val bits = FloatArray(MAXB * 12); var nb = 0
    var foam: Foam? = null; var spectrum: Spectrum? = null; /** Des éclats, posés après les verres. */ var spark: Spectrum? = null; var fuzz: Fuzz? = null
    fun clear() { dim = 1f; room = 1f; pondB.fill(0f); rings.fill(0f); deep = 0; n = 0; nb = 0; foam = null; spectrum = null; spark = null; fuzz = null; lampP.fill(0f); lampC.fill(0f) }
    fun put(mesh: Mesh, how: How = How.SOLID, tint: Int = 0xFFFFFF, cast: Float = 1f): Thing { val t = things[min(n, things.size - 1)]; if (n < things.size) n++; t.mesh = mesh; t.how = how; t.cast = cast; for (k in 0..2) t.tint[k] = ((tint shr (16 - 8 * k)) and 255) / 255f; t.tint[3] = 1f; t.glow.fill(0f); t.cut.fill(0f); t.cut[3] = 1f; t.afloat = 0f; t.air = 0f; if (how == How.CLEAR) { t.glow[0] = 1.33f; t.tint[3] = 0.5f }; return t }
    fun lamp(i: Int, x: Float, y: Float, z: Float, reach: Float, r: Float, g: Float, b: Float) { val o = i * 4; lampP[o] = x; lampP[o + 1] = y; lampP[o + 2] = z; lampP[o + 3] = 1f / (reach * reach); lampC[o] = r; lampC[o + 1] = g; lampC[o + 2] = b }
    fun bit(kind: Int, x: Float, y: Float, z: Float, s: Float, rgb: Int, a: Float, angle: Float = 0f, long: Float = 1f, seed: Float = 0f) { if (nb >= MAXB || a <= 0.003f) return; val o = nb++ * 12; bits[o] = x; bits[o + 1] = y; bits[o + 2] = z; bits[o + 3] = s; for (k in 0..2) bits[o + 4 + k] = ((rgb shr (16 - 8 * k)) and 255) / 255f; bits[o + 7] = a; bits[o + 8] = kind.toFloat(); bits[o + 9] = angle; bits[o + 10] = long; bits[o + 11] = seed }
    companion object { const val MAXB = 1600; const val GRAIN = 0; const val DROP = 1; const val BUBBLE = 2; const val HALO = 3; const val FROTH = 4; const val CLOUD = 5; const val AIR = 6; const val WATER = 7 }
}
/** De la lumière qui s'ajoute, en triangles : place (x, y, z), bord (de -1 à 1, la lumière s'éteint vers ±1), couleur, force. */
internal class Spectrum(val max: Int) { val v: java.nio.FloatBuffer = ByteBuffer.allocateDirect(max * 32).order(ByteOrder.nativeOrder()).asFloatBuffer(); var n = 0 }
/** Beaucoup de brindilles semblables : place (x, y, z), largeur, axe (x, y, z), teinte ; [floor] : le papier où tombe leur ombre. */
internal class Fuzz(val max: Int, val floor: Float) { val v: java.nio.FloatBuffer = ByteBuffer.allocateDirect(max * 32).order(ByteOrder.nativeOrder()).asFloatBuffer(); var n = 0 }

internal class LabEngine(private val files: LabFiles, private val say: (String) -> Unit = {}) {
    private class Prog(val id: Int) {
        private val loc = HashMap<String, Int>(); operator fun get(n: String): Int = loc.getOrPut(n) { GLES30.glGetUniformLocation(id, n) }
        fun use() = GLES30.glUseProgram(id); fun i(n: String, a: Int) = GLES30.glUniform1i(this[n], a); fun f1(n: String, a: Float) = GLES30.glUniform1f(this[n], a); fun f2(n: String, a: Float, b: Float) = GLES30.glUniform2f(this[n], a, b); fun f3(n: String, a: Float, b: Float, c: Float) = GLES30.glUniform3f(this[n], a, b, c)
        fun f4(n: String, a: Float, b: Float, c: Float, d: Float) = GLES30.glUniform4f(this[n], a, b, c, d); fun v4(n: String, a: FloatArray, c: Int = 1) { val l = this[n]; if (l >= 0) GLES30.glUniform4fv(l, c, a, 0) }; fun m4(n: String, a: FloatArray) { val l = this[n]; if (l >= 0) GLES30.glUniformMatrix4fv(l, 1, false, a, 0) }
    }
    private class Target(val fb: Int, val tex: Int, val w: Int, val h: Int)
    var gen = 0; private set; var tier = 2; private set; var tris = 0; private set
    private lateinit var pThing: Prog; private lateinit var pBench: Prog; private lateinit var pShadow: Prog; private lateinit var pAo: Prog; private lateinit var pFoam: Prog; private lateinit var pFoamSh: Prog; private lateinit var pGlass: Prog; private lateinit var pClear: Prog; private lateinit var pBack: Prog; private lateinit var pBit: Prog; private lateinit var pHalf: Prog; private lateinit var pLens: Prog; private lateinit var pGlow: Prog; private lateinit var pLast: Prog
    private var tMat = 0; private var tTop = 0; private var tFroth = 0; private var tBillow = 0; private var tTopN = 0; private var tEnv = 0; private var tBack = 0; private var tNone = 0
    private var quad = 0; private var quadVao = 0; private var bitVao = 0; private var bitBuf = 0; private val bitData = ByteBuffer.allocateDirect(Shot.MAXB * 48).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var shFb = 0; private var shTex = 0; private var shSize = 0; private var sampCmp = 0; private var sampRaw = 0
    private lateinit var ao0: Target; private lateinit var ao1: Target; private lateinit var ao2: Target; private lateinit var aoS: Target; private lateinit var aoT: Target
    private var w = 1; private var h = 1; private var msFb = 0; private var msCol = 0; private var msDep = 0; private var samples = 0; private var own: List<Target> = emptyList(); private var scene: Target? = null; private var half: Target? = null; private var lens: Target? = null; private var g1: Target? = null; private var g1b: Target? = null; private var g2: Target? = null; private var g2b: Target? = null
    private val tmp = IntArray(4); private val proj = FloatArray(16); private val view = FloatArray(16); val vp = FloatArray(16); private val inv = FloatArray(16); private val shV = FloatArray(16); private val shP = FloatArray(16); private val shM = FloatArray(16); private val aoM = FloatArray(16); private val face = FloatArray(12); private val sh9 = FloatArray(36); private val fw = FloatArray(3); private val rt = FloatArray(3); private val up = FloatArray(3)
    private val order = arrayOfNulls<Thing>(420); private var no = 0
    private var foamGl: FoamGl? = null; private val gone = intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT)

    // ------------------------------------------------------------------ mise en route
    fun create(tier: Int, room: LabRoom) {
        gen = GENS.incrementAndGet(); live.clear(); texs.clear(); progs.clear(); shown = 0; this.tier = tier; own = emptyList(); scene = null; foamGl = null; val t0 = System.nanoTime()
        programs(); val sh = LabShaders
        pShadow = link(sh.VS, sh.SHADOW_FS); pAo = link(sh.VS, sh.AO_FS); pFoamSh = link(sh.FOAM_VS, sh.SHADOW_FS); pGlass = link(sh.VS_EDGE, sh.glassFs()); pClear = link(sh.VS_EDGE, sh.clearFs()); pBack = link(sh.BACK_VS, sh.BACK_FS); pBit = link(sh.BIT_VS, sh.BIT_FS); pHalf = link(sh.QUAD_VS, sh.HALF_FS); pLens = link(sh.QUAD_VS, sh.LENS_FS); pGlow = link(sh.QUAD_VS, sh.GLOW_FS); pLast = link(sh.QUAD_VS, sh.LAST_FS)
        val q = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()); for (f in floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)) q.putFloat(f); q.flip(); quad = buffer(GLES30.GL_ARRAY_BUFFER, q, 32); quadVao = vao(); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        bitVao = vao(); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0); GLES30.glGenBuffers(1, tmp, 0); bitBuf = tmp[0]; GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bitBuf); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, Shot.MAXB * 48, null, GLES30.GL_DYNAMIC_DRAW); for (k in 0..2) { GLES30.glEnableVertexAttribArray(5 + k); GLES30.glVertexAttribPointer(5 + k, 4, GLES30.GL_FLOAT, false, 48, k * 16); GLES30.glVertexAttribDivisor(5 + k, 1) }; GLES30.glBindVertexArray(0)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        tMat = tex(GLES30.GL_TEXTURE_2D_ARRAY); GLES30.glTexImage3D(GLES30.GL_TEXTURE_2D_ARRAY, 0, GLES30.GL_RGB8, 512, 512, Mat.FILES.size, 0, GLES30.GL_RGB, GLES30.GL_UNSIGNED_BYTE, null); Mat.FILES.forEachIndexed { i, f -> GLES30.glTexSubImage3D(GLES30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, i, 512, 512, 1, GLES30.GL_RGB, GLES30.GL_UNSIGNED_BYTE, files.get(f).rgb) }; GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D_ARRAY); wrap(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_REPEAT, true)
        tFroth = picture("froth"); wrap(GLES30.GL_TEXTURE_2D, GLES30.GL_REPEAT, true); tBillow = picture("billow"); wrap(GLES30.GL_TEXTURE_2D, GLES30.GL_REPEAT, true); tTop = picture("bench"); tTopN = picture("bench_n"); tNone = tex(GLES30.GL_TEXTURE_2D); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, 1, 1, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, ByteBuffer.allocateDirect(4)); wrap(GLES30.GL_TEXTURE_2D, GLES30.GL_CLAMP_TO_EDGE, false)
        GLES30.glGenSamplers(2, tmp, 0); sampCmp = tmp[0]; sampRaw = tmp[1]; for (s in intArrayOf(sampCmp, sampRaw)) { GLES30.glSamplerParameteri(s, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE); GLES30.glSamplerParameteri(s, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE) }
        GLES30.glSamplerParameteri(sampCmp, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR); GLES30.glSamplerParameteri(sampCmp, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR); GLES30.glSamplerParameteri(sampCmp, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE); GLES30.glSamplerParameteri(sampCmp, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL)
        GLES30.glSamplerParameteri(sampRaw, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST); GLES30.glSamplerParameteri(sampRaw, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST); GLES30.glSamplerParameteri(sampRaw, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_NONE)
        shadowMap(); ao0 = target(256, 160); aoT = target(256, 160); ao1 = target(256, 160); aoS = target(64, 40); ao2 = target(64, 40); roomShot(room); say("create ${(System.nanoTime() - t0) / 1000000} ms, tier $tier, ${GLES30.glGetString(GLES30.GL_RENDERER)}")
    }
    private fun programs() { val s = tier >= 1; pThing = link(LabShaders.VS, LabShaders.thingFs(s)); pBench = link(LabShaders.VS, LabShaders.benchFs(s)); pFoam = link(LabShaders.FOAM_VS, LabShaders.foamFs(s)) }
    private fun shadowMap() { shSize = if (tier >= 2) 2048 else 1024; if (shFb == 0 || gen != shGen) { shGen = gen; GLES30.glGenFramebuffers(1, tmp, 0); shFb = tmp[0]; shTex = 0 }; if (shTex != 0) { tmp[0] = shTex; GLES30.glDeleteTextures(1, tmp, 0) }; shTex = tex(GLES30.GL_TEXTURE_2D); GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, GLES30.GL_DEPTH_COMPONENT24, shSize, shSize); wrap(GLES30.GL_TEXTURE_2D, GLES30.GL_CLAMP_TO_EDGE, false); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shFb); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shTex, 0); GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0); GLES30.glReadBuffer(GLES30.GL_NONE); check("shadow") }
    private var shGen = 0
    /** Niveau de qualité : 0 (petit appareil) à 3. */
    fun quality(t: Int) { if (t == tier) return; val soft = (tier >= 1) != (t >= 1); val sh = (tier >= 2) != (t >= 2); tier = t; free(); if (soft) programs(); if (sh) shadowMap(); resize(fullW, fullH) }
    private var fullW = 1; private var fullH = 1
    fun resize(fw: Int, fh: Int) {
        fullW = max(1, fw); fullH = max(1, fh); val cap = intArrayOf(620, 820, 1080, 1440)[tier]; val k = min(1f, cap / min(fullW, fullH).toFloat()); w = max(8, (fullW * k).toInt()); h = max(8, (fullH * k).toInt())
        for (t in own) { tmp[0] = t.fb; GLES30.glDeleteFramebuffers(1, tmp, 0); tmp[0] = t.tex; GLES30.glDeleteTextures(1, tmp, 0) }; if (msFb != 0 && msGen == gen) { tmp[0] = msFb; GLES30.glDeleteFramebuffers(1, tmp, 0); tmp[0] = msCol; tmp[1] = msDep; GLES30.glDeleteRenderbuffers(2, tmp, 0) }; msGen = gen
        samples = if (tier == 0) 2 else 4; GLES30.glGenFramebuffers(1, tmp, 0); msFb = tmp[0]; GLES30.glGenRenderbuffers(2, tmp, 0); msCol = tmp[0]; msDep = tmp[1]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, msFb)
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, msCol); GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, samples, GLES30.GL_RGBA8, w, h); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, msCol)
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, msDep); GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, samples, GLES30.GL_DEPTH_COMPONENT24, w, h); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, msDep); check("scene")
        val a = target(w, h); val b = target(w / 2, h / 2); val c = target(w / 2, h / 2); val d = target(w / 4, h / 4); val e = target(w / 4, h / 4); val f = target(w / 12, h / 12); val g = target(w / 12, h / 12); scene = a; half = b; lens = c; g1 = d; g1b = e; g2 = f; g2b = g; own = listOf(a, b, c, d, e, f, g)
    }
    private var msGen = 0

    // ------------------------------------------------------------------ la pièce en cube
    private val DIR = arrayOf(floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, -1f, 0f), floatArrayOf(-1f, 0f, 0f, 0f, 0f, 1f, 0f, -1f, 0f), floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f), floatArrayOf(0f, -1f, 0f, 1f, 0f, 0f, 0f, 0f, -1f), floatArrayOf(0f, 0f, 1f, 1f, 0f, 0f, 0f, -1f, 0f), floatArrayOf(0f, 0f, -1f, -1f, 0f, 0f, 0f, -1f, 0f))
    private fun cube(size: Int, levels: Int): Int { val t = tex(GLES30.GL_TEXTURE_CUBE_MAP); GLES30.glTexStorage2D(GLES30.GL_TEXTURE_CUBE_MAP, levels, GLES30.GL_RGBA8, size, size); wrap(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_CLAMP_TO_EDGE, levels > 1); return t }
    private fun roomShot(room: LabRoom) {
        val p = link(LabShaders.VS, LabShaders.ROOM_FS); val sm = link(LabShaders.QUAD_VS, LabShaders.SMEAR_FS); val raw = cube(1024, 11); GLES30.glGenFramebuffers(1, tmp, 0); val fb = tmp[0]; GLES30.glGenRenderbuffers(1, tmp, 0); val dep = tmp[0]; GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, dep); GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, 1024, 1024)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fb); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, dep); GLES30.glViewport(0, 0, 1024, 1024); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_CULL_FACE)
        val v = FloatArray(16); val pr = FloatArray(16); val m = FloatArray(16); Matrix.perspectiveM(pr, 0, 90f, 1f, 0.2f, 60f); p.use(); bind(0, GLES30.GL_TEXTURE_2D_ARRAY, tMat); p.i("uMat", 0); p.v4("uRoomP", room.lampP, 6); p.v4("uRoomC", room.lampC, 6); p.f3("uFill", room.fill[0], room.fill[1], room.fill[2])
        for (f in 0..5) { val d = DIR[f]; GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_CUBE_MAP_POSITIVE_X + f, raw, 0); if (f == 0) check("cube"); GLES30.glClearColor(0.05f, 0.05f, 0.06f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            // le regard d'une face : v grandit vers le bas de l'image en mémoire, la vue est donc renversée comme il faut par l'axe donné
            Matrix.setLookAtM(v, 0, 0f, LabRoom.EYE, 0f, d[0], LabRoom.EYE + d[1], d[2], d[6], d[7], d[8]); Matrix.multiplyMM(m, 0, pr, 0, v, 0); p.m4("uVP", m); for (t in room.things) { p.m4("uM", t.m); p.v4("uTint", t.tint); p.v4("uGlow", t.glow); draw(t.mesh) } }
        bind(0, GLES30.GL_TEXTURE_CUBE_MAP, raw); GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_CUBE_MAP); GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, 0)
        fun smear(dst: Int, level: Int, size: Int, r: Float, n: Int, lod: Float, soft: Boolean) { sm.use(); sm.i("uEnv", 0); bind(0, GLES30.GL_TEXTURE_CUBE_MAP, raw); sm.f4("uK", r, n.toFloat(), lod, if (soft) 1f else 0f); GLES30.glViewport(0, 0, size, size); GLES30.glBindVertexArray(quadVao); for (f in 0..5) { val d = DIR[f]; for (a in 0..2) for (k in 0..2) face[a * 4 + k] = d[a * 3 + k]; sm.v4("uFace", face, 3); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_CUBE_MAP_POSITIVE_X + f, dst, level); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4) } }
        tBack = cube(512, 1); smear(tBack, 0, 512, room.blur, 90, 1.5f, false)
        tEnv = cube(256, 6); val rr = floatArrayOf(0.006f, 0.05f, 0.14f, 0.30f, 0.55f, 0.95f); for (l in 0..5) smear(tEnv, l, 256 shr l, rr[l], if (l == 0) 8 else 48, 1.5f + l * 1.0f, true)
        // lumière moyenne de chaque côté : neuf nombres par couleur, lus dans les petites faces
        val px = ByteBuffer.allocateDirect(8 * 8 * 4).order(ByteOrder.nativeOrder()); val c = Array(9) { DoubleArray(3) }; var tot = 0.0
        for (f in 0..5) { GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_CUBE_MAP_POSITIVE_X + f, tEnv, 5); px.position(0); GLES30.glReadPixels(0, 0, 8, 8, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, px); val d = DIR[f]
            for (j in 0..7) for (i in 0..7) { val a = (i + 0.5) / 4 - 1; val b = (j + 0.5) / 4 - 1; var x = d[0] + d[3] * a + d[6] * b; var y = d[1] + d[4] * a + d[7] * b; var z = d[2] + d[5] * a + d[8] * b; val l = sqrt(x * x + y * y + z * z); x /= l; y /= l; z /= l; val wt = 1.0 / (l * l * l); tot += wt
                val bs = doubleArrayOf(0.282095, 0.488603 * y, 0.488603 * z, 0.488603 * x, 1.092548 * x * y, 1.092548 * y * z, 0.315392 * (3 * z * z - 1), 1.092548 * x * z, 0.546274 * (x * x - y * y)); for (k in 0..2) { val s = (px.get((j * 8 + i) * 4 + k).toInt() and 255) / 255.0; val e = s * s * LabShaders.ENV_MAX * wt; for (q in 0..8) c[q][k] += e * bs[q] } } }
        val band = doubleArrayOf(1.0, 2.0 / 3, 2.0 / 3, 2.0 / 3, 0.25, 0.25, 0.25, 0.25, 0.25); val bas = doubleArrayOf(0.282095, 0.488603, 0.488603, 0.488603, 1.092548, 1.092548, 0.315392, 1.092548, 0.546274); for (q in 0..8) for (k in 0..2) sh9[q * 4 + k] = (c[q][k] * 4 * Math.PI / tot * band[q] * bas[q]).toFloat() * room.lift * room.cool[k]
        tmp[0] = raw; GLES30.glDeleteTextures(1, tmp, 0); tmp[0] = fb; GLES30.glDeleteFramebuffers(1, tmp, 0); tmp[0] = dep; GLES30.glDeleteRenderbuffers(1, tmp, 0); GLES30.glDeleteProgram(p.id); GLES30.glDeleteProgram(sm.id); for (t in room.things) { drop(t.mesh); live.remove(t.mesh) }
        say("room light %.3f %.3f %.3f".format(sh9[0], sh9[1], sh9[2]))
    }

    // ------------------------------------------------------------------ une image
    /** Prépare le regard (sert aussi à savoir ce que le doigt touche). */
    fun aim(s: Shot, asp: Float) { camera(s, asp, proj, view, vp) }
    fun draw(s: Shot) {
        val sc = scene ?: return; aim(s, w / h.toFloat()); tris = 0; if (++shown % 60 == 0) sweep(); if (s.foam == null) free()
        for (k in 0..2) { fw[k] = -view[2 + 4 * k]; rt[k] = view[4 * k]; up[k] = view[1 + 4 * k] }
        val kl = 1f / sqrt(s.key[0] * s.key[0] + s.key[1] * s.key[1] + s.key[2] * s.key[2]); val kx = s.key[0] * kl; val ky = s.key[1] * kl; val kz = s.key[2] * kl
        Matrix.setLookAtM(shV, 0, s.shAt[0] + kx * 9f, s.shAt[1] + ky * 9f, s.shAt[2] + kz * 9f, s.shAt[0], s.shAt[1], s.shAt[2], 0f, 0f, -1f); Matrix.orthoM(shP, 0, -s.shR, s.shR, -s.shR, s.shR, 2f, 17f); Matrix.multiplyMM(shM, 0, shP, 0, shV, 0)
        val fg = s.foam?.let { f -> (foamGl?.takeIf { it.foam === f } ?: run { free(); FoamGl(f).also { foamGl = it } }).also { it.send() } }
        val froth = fg != null && fg.foam.live > 0   // sans mousse, rien à dessiner
        // 1. ombre
        GLES30.glDisable(GLES30.GL_BLEND); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glDepthMask(true); GLES30.glColorMask(true, true, true, true); GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shFb); GLES30.glViewport(0, 0, shSize, shSize); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(1.5f, 3f); pShadow.use(); pShadow.m4("uVP", shM)
        for (i in 0 until s.n) { val t = s.things[i]; if (t.cast < 0.9f || t.how == How.GLASS || t.how == How.CLEAR || t.how == How.BEAM || t.how == How.BENCH || t.how == How.MASK || t.how == How.WATER) continue; pShadow.m4("uM", t.m); draw(kind(t.mesh)) }
        if (froth && fg != null) { pFoamSh.use(); pFoamSh.m4("uVP", shM); fg.bindTo(pFoamSh, 8); bind(13, GLES30.GL_TEXTURE_2D, tBillow); pFoamSh.i("uBillow", 13); pFoamSh.f1("uTime", s.time); fg.draw() }; GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        // 2. vue de dessous : l'axe z de la carte est la hauteur, le plus bas gagne
        val ax = s.shAt[0] - AOW / 2; val az = -3.0f; aoM.fill(0f); aoM[0] = 2f / AOW; aoM[12] = -1f - ax * 2f / AOW; aoM[9] = 2f / AOH; aoM[13] = -1f - az * 2f / AOH; aoM[6] = 0.4f; aoM[14] = -0.9f; aoM[15] = 1f
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, ao0.fb); GLES30.glViewport(0, 0, ao0.w, ao0.h); GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glClearColor(0f, 0f, 0f, 0f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendEquation(GLES30.GL_MAX); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE); pAo.use(); pAo.m4("uVP", aoM)
        for (i in 0 until s.n) { val t = s.things[i]; if (t.cast <= 0f || t.how == How.BEAM || t.how == How.BENCH || t.how == How.MASK || t.how == How.WATER || t.m[14] < -1.8f && t.m[13] > 1.5f) continue; pAo.m4("uM", t.m); val g = if (t.how == How.GLASS || t.how == How.CLEAR) 0.45f else 1f; pAo.f4("uTint", t.tint[0], t.tint[1], t.tint[2], t.cast.coerceAtMost(1f) * g); draw(t.mesh.light()) }
        GLES30.glBlendEquation(GLES30.GL_FUNC_ADD); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glBindVertexArray(quadVao); pGlow.use(); pGlow.i("uSrc", 0); pGlow.f1("uCut", 0f); blurA(ao0, aoT, ao1, 1f, 1f); blurA(ao1, aoS, ao2, 2.0f, 2.0f)
        // 3. la scène
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, msFb); GLES30.glViewport(0, 0, w, h); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        bind(0, GLES30.GL_TEXTURE_2D_ARRAY, tMat); bind(1, GLES30.GL_TEXTURE_CUBE_MAP, tEnv); bind(2, GLES30.GL_TEXTURE_2D, shTex); GLES30.glBindSampler(2, sampCmp); bind(3, GLES30.GL_TEXTURE_2D, shTex); GLES30.glBindSampler(3, sampRaw); bind(4, GLES30.GL_TEXTURE_2D, ao1.tex); bind(5, GLES30.GL_TEXTURE_2D, ao2.tex); bind(6, GLES30.GL_TEXTURE_2D, tTop); bind(7, GLES30.GL_TEXTURE_2D, tTopN)
        common(pThing, s, ax, az, kx, ky, kz); foamInto(pThing, fg); for (i in 0 until s.n) { val t = s.things[i]; if (t.how == How.SOLID) one(pThing, t) }
        common(pBench, s, ax, az, kx, ky, kz); foamInto(pBench, fg); pBench.i("uTop", 6); pBench.i("uTopN", 7); for (i in 0 until s.n) { val t = s.things[i]; if (t.how == How.BENCH) one(pBench, t) }
        if (froth && fg != null) { common(pFoam, s, ax, az, kx, ky, kz); fg.bindTo(pFoam, 8); bind(12, GLES30.GL_TEXTURE_2D, tFroth); pFoam.i("uFroth", 12); bind(13, GLES30.GL_TEXTURE_2D, tBillow); pFoam.i("uBillow", 13); pFoam.f4("uFoamK", fg.foam.edge, 0f, 0f, 1f); fg.draw() }
        val th = tan(s.fov * 0.5f * (Math.PI / 180).toFloat()); val asp = w / h.toFloat(); pBack.use(); for (k in 0..2) { face[k] = fw[k]; face[4 + k] = rt[k] * th * asp; face[8 + k] = up[k] * th }; pBack.v4("uFace", face, 3); bind(1, GLES30.GL_TEXTURE_CUBE_MAP, tBack); pBack.i("uEnv", 1); pBack.f3("uEye", s.eye[0], s.eye[1], s.eye[2]); pondTo(pBack, s); pBack.f1("uRoom", s.room); GLES30.glDepthMask(false); GLES30.glBindVertexArray(quadVao); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4); bind(1, GLES30.GL_TEXTURE_CUBE_MAP, tEnv)
        s.fuzz?.let { needles(it, s, ax, az, kx, ky, kz) }
        s.spectrum?.let { rays(it, s, ax, az, kx, ky, kz) }
        if (s.deep > 0) motes(s, 0, s.deep, ax, az, kx, ky, kz); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDepthMask(true)
        // ce qu'on voit au travers
        no = 0; for (i in 0 until s.n) { val t = s.things[i]; if (t.how == How.CLEAR || t.how == How.GLASS) { val dx = t.m[12] - s.eye[0]; val dy = t.m[13] - s.eye[1]; val dz = t.m[14] - s.eye[2]; t.depth = dx * fw[0] + dy * fw[1] + dz * fw[2] - (if (t.how == How.GLASS) 0.01f else 0f); var k = no++; while (k > 0 && order[k - 1]!!.depth < t.depth) { order[k] = order[k - 1]; k-- }; order[k] = t } }
        if (no > 0) {
            var any = false; for (i in 0 until no) if (order[i]!!.how == How.CLEAR) any = true; for (i in 0 until s.n) if (s.things[i].how == How.WATER) any = true
            if (any) { resolve(sc); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, msFb); bind(9, GLES30.GL_TEXTURE_2D, sc.tex); common(pClear, s, ax, az, kx, ky, kz); pClear.i("uScene", 9); parched = dry(sc, s, ax, az, kx, ky, kz); pClear.f1("uDry", if (parched) 1f else 0f) }; common(pGlass, s, ax, az, kx, ky, kz)
            for (i in 0 until s.n) { val t = s.things[i]; if (t.how != How.MASK) continue; GLES30.glColorMask(false, false, false, false); GLES30.glDepthMask(true); one(pGlass, t); GLES30.glColorMask(true, true, true, true) }
            for (i in 0 until s.n) { val t = s.things[i]; if (t.how == How.WATER) water(t, s, ax, az, kx, ky, kz) }
            for (i in 0 until no) { val t = order[i]!!
                if (t.how == How.CLEAR) { GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDepthMask(true); val open = t.cut[1] != 0f || t.cut[0] != 0f; if (!open) { GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(GLES30.GL_BACK) }; pClear.use(); one(pClear, t); GLES30.glDisable(GLES30.GL_CULL_FACE) }
                else { GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA); GLES30.glColorMask(true, true, true, false); GLES30.glDepthMask(false); pGlass.use(); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(GLES30.GL_FRONT); one(pGlass, t); GLES30.glCullFace(GLES30.GL_BACK); one(pGlass, t); GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glColorMask(true, true, true, true) } }
        }
        s.spark?.let { rays(it, s, ax, az, kx, ky, kz) }
        motes(s, s.deep, s.nb - s.deep, ax, az, kx, ky, kz)
        GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDepthMask(true); GLES30.glBindSampler(2, 0); GLES30.glBindSampler(3, 0); resolve(sc); GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, msFb); GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, gone, 0)
        // 4. la photo
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glBindVertexArray(quadVao); val hf = half!!; val ln = lens!!
        pHalf.use(); pHalf.i("uSrc", 0); pHalf.f2("uPx", 1f / w, 1f / h); full(hf, sc.tex)
        pLens.use(); pLens.i("uSrc", 0); val r = 0.020f; pLens.f4("uK", r * h / w * (if (w > h) 0.75f else 0.62f), r * (if (w > h) 0.75f else 0.62f), 0f, 0f); full(ln, hf.tex)
        pGlow.use(); pGlow.i("uSrc", 0); pGlow.f1("uCut", 0.80f); pGlow.f2("uPx", 1f / g1!!.w, 0f); full(g1b!!, ln.tex); pGlow.f1("uCut", 0f); pGlow.f2("uPx", 0f, 1f / g1!!.h); full(g1!!, g1b!!.tex); pGlow.f2("uPx", 1f / g2!!.w, 0f); full(g2b!!, g1!!.tex); pGlow.f2("uPx", 0f, 1f / g2!!.h); full(g2!!, g2b!!.tex)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, fullW, fullH); pLast.use(); bind(0, GLES30.GL_TEXTURE_2D, sc.tex); bind(1, GLES30.GL_TEXTURE_2D, ln.tex); bind(2, GLES30.GL_TEXTURE_2D, g1!!.tex); bind(3, GLES30.GL_TEXTURE_2D, g2!!.tex); pLast.i("uSrc", 0); pLast.i("uLens", 1); pLast.i("uGlow1", 2); pLast.i("uGlow2", 3); pLast.f4("uK", 1f, 0.42f, (s.time * 60f) % 97f, s.veil); pLast.f3("uVeil", 0.115f, 0.075f, 0.050f); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4); GLES30.glBindVertexArray(0)
    }
    // ------------------------------------------------------------------ la limaille
    private var pFuzz: Prog? = null; private var fuzzGen = 0; private var fuzzVao = 0; private var fuzzBuf = 0; private var fuzzMax = 0
    private fun needles(f: Fuzz, s: Shot, ax: Float, az: Float, kx: Float, ky: Float, kz: Float) {
        if (f.n <= 0) return; if (fuzzGen != gen) { fuzzGen = gen; pFuzz = link(LabShaders.FUZZ_VS, LabShaders.FUZZ_FS); fuzzVao = 0; fuzzMax = 0 }
        if (fuzzVao == 0 || fuzzMax < f.max) { fuzzMax = f.max; fuzzVao = vao(); GLES30.glGenBuffers(1, tmp, 0); fuzzBuf = tmp[0]; GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fuzzBuf); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, f.max * 32, null, GLES30.GL_DYNAMIC_DRAW); for (k in 0..1) { GLES30.glEnableVertexAttribArray(k); GLES30.glVertexAttribPointer(k, 4, GLES30.GL_FLOAT, false, 32, k * 16); GLES30.glVertexAttribDivisor(k, 1) } }
        val p = pFuzz!!; common(p, s, ax, az, kx, ky, kz); GLES30.glBindVertexArray(fuzzVao); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fuzzBuf); f.v.position(0); f.v.limit(f.n * 8); GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, f.n * 32, f.v); f.v.clear()
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA); GLES30.glColorMask(true, true, true, false); GLES30.glDepthMask(false); p.f4("uFlat", kx / ky, kz / ky, f.floor, 1f); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 6, f.n)
        GLES30.glColorMask(true, true, true, true); GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND); p.f4("uFlat", 0f, 0f, f.floor, 0f); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 6, f.n); GLES30.glDepthMask(false); tris += f.n * 8
    }
    private fun motes(s: Shot, from: Int, n: Int, ax: Float, az: Float, kx: Float, ky: Float, kz: Float) {
        if (n <= 0) return; GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA); GLES30.glColorMask(true, true, true, false); GLES30.glDepthMask(false); common(pBit, s, ax, az, kx, ky, kz); pBit.f3("uRt", rt[0], rt[1], rt[2]); pBit.f3("uUp", up[0], up[1], up[2]); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bitBuf); bitData.position(0); bitData.put(s.bits, from * 12, n * 12); bitData.position(0); GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, n * 48, bitData); GLES30.glBindVertexArray(bitVao); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, n); GLES30.glColorMask(true, true, true, true)
    }
    // ------------------------------------------------------------------ l'eau de l'aquarium
    private var pWater: Prog? = null; private var waterGen = 0; private var parched = false
    private fun water(t: Thing, s: Shot, ax: Float, az: Float, kx: Float, ky: Float, kz: Float) {
        if (waterGen != gen) { waterGen = gen; pWater = link(LabShaders.WATER_VS, LabShaders.waterFs()) }; val p = pWater!!; GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDepthMask(true); common(p, s, ax, az, kx, ky, kz); p.i("uScene", 9); p.f1("uDry", if (parched) 1f else 0f); draw(t.mesh); pGlass.use()
    }
    // ------------------------------------------------------------------ ce qui dépasse de l'eau
    private var pDry: Prog? = null; private var dryGen = 0
    /** Garde, dans la copie de la scène, la profondeur de ce qui trempe : la surface ne montre que ce qui est derrière elle. */
    private fun dry(sc: Target, s: Shot, ax: Float, az: Float, kx: Float, ky: Float, kz: Float): Boolean {
        var any = false; for (i in 0 until s.n) if (s.things[i].afloat > 0f) any = true; if (!any) return false; if (dryGen != gen) { dryGen = gen; pDry = link(LabShaders.VS, LabShaders.DRY_FS) }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sc.fb); GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glColorMask(false, false, false, true); GLES30.glClearColor(0f, 0f, 0f, 0f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendEquation(GLES30.GL_MAX); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
        val p = pDry!!; common(p, s, ax, az, kx, ky, kz); for (i in 0 until s.n) { val t = s.things[i]; if (t.afloat <= 0f) continue; one(p, t) }; GLES30.glBlendEquation(GLES30.GL_FUNC_ADD); GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glColorMask(true, true, true, true); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, msFb); pClear.use(); return true
    }
    // ------------------------------------------------------------------ les faisceaux
    private var pRays: Prog? = null; private var raysGen = 0; private var raysVao = 0; private var raysBuf = 0
    private fun rays(q: Spectrum, s: Shot, ax: Float, az: Float, kx: Float, ky: Float, kz: Float) {
        if (q.n <= 0) return; if (raysGen != gen) { raysGen = gen; pRays = link(LabShaders.RAYS_VS, LabShaders.RAYS_FS); raysVao = vao(); GLES30.glGenBuffers(1, tmp, 0); raysBuf = tmp[0]; GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, raysBuf); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 9000 * 32, null, GLES30.GL_DYNAMIC_DRAW); for (k in 0..1) { GLES30.glEnableVertexAttribArray(k); GLES30.glVertexAttribPointer(k, 4, GLES30.GL_FLOAT, false, 32, k * 16) } }
        common(pRays!!, s, ax, az, kx, ky, kz); GLES30.glBindVertexArray(raysVao); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, raysBuf); q.v.position(0); q.v.limit(q.n * 8); GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, q.n * 32, q.v); q.v.clear()
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE); GLES30.glColorMask(true, true, true, false); GLES30.glDepthMask(false); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, q.n); GLES30.glColorMask(true, true, true, true); tris += q.n / 3
    }
    private fun resolve(t: Target) { GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, msFb); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, t.fb); GLES30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST) }
    private fun full(t: Target, src: Int) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, t.fb); GLES30.glViewport(0, 0, t.w, t.h); bind(0, GLES30.GL_TEXTURE_2D, src); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4) }
    private lateinit var pSoft: Prog
    private fun blurA(a: Target, m: Target, b: Target, kx: Float, ky: Float) { if (softGen != gen) { softGen = gen; pSoft = link(LabShaders.QUAD_VS, SOFT) }; pSoft.use(); pSoft.i("uSrc", 0); pSoft.f2("uPx", kx / m.w, 0f); full(m, a.tex); pSoft.f2("uPx", 0f, ky / m.h); full(b, m.tex) }
    private var softGen = 0
    private fun foamInto(p: Prog, fg: FoamGl?) { if (fg == null) { p.f4("uFoamK", 9f, 0f, 0f, 0f); bind(8, GLES30.GL_TEXTURE_2D, tNone); p.i("uFoam", 8); p.i("uDye", 8) } else { fg.bindTo(p, 8); p.f4("uFoamK", fg.foam.edge, 0f, 0f, 1f) } }
    private fun common(p: Prog, s: Shot, ax: Float, az: Float, kx: Float, ky: Float, kz: Float) {
        p.use(); p.m4("uVP", vp); p.m4("uSh", shM); p.f3("uEye", s.eye[0], s.eye[1], s.eye[2]); p.f4("uKey", kx, ky, kz, 0f); p.f3("uKeyC", s.keyC[0] * s.dim, s.keyC[1] * s.dim, s.keyC[2] * s.dim); p.f4("uPool", s.pool[0], s.pool[1], 0.21f, 0.020f)
        p.f4("uFocus", fw[0], fw[1], fw[2], s.focus); p.f4("uCoc", s.free, s.farBlur, s.nearBlur, 0f); p.f1("uTime", s.time); p.v4("uLampP", s.lampP, 3); p.v4("uLampC", s.lampC, 3); p.f4("uAoBox", ax, -3.0f, 1f / AOW, 1f / AOH)
        pondTo(p, s); p.f1("uRoom", s.room); p.i("uMat", 0); p.i("uEnv", 1); p.i("uShT", 2); p.i("uShD", 3); p.i("uAoN", 4); p.i("uAoW", 5); val l = p["uSH"]; if (l >= 0) GLES30.glUniform4fv(l, 9, sh9, 0)
    }
    private fun pondTo(p: Prog, s: Shot) { p.v4("uPondB", s.pondB); if (s.pondB[3] > 0.5f) { p.v4("uPondA", s.pondA); p.v4("uRing", s.rings, 12) } }
    private fun one(p: Prog, t: Thing) { p.f1("uAir", t.air); p.m4("uM", t.m); p.v4("uTint", t.tint); p.v4("uGlow", t.glow); p.v4("uCut", t.cut); draw(kind(t.mesh)) }

    // ------------------------------------------------------------------ la mousse sur la carte graphique
    private inner class FoamGl(val foam: Foam) {
        val tH: Int; val tC: Int; val tV: Int; val tB: Int; val v: Int; private val bv: Int; private val bi: Int; val count: Int; private var seen = -1; private var base = -1
        init {
            fun t(): Int { val a = tex(GLES30.GL_TEXTURE_2D); wrap(GLES30.GL_TEXTURE_2D, GLES30.GL_CLAMP_TO_EDGE, false); return a }; tH = t(); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, foam.nx, foam.nz, 0, GLES30.GL_RGBA, GLES30.GL_FLOAT, null); tC = t(); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, foam.nx, foam.nz, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null); tV = t(); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, foam.nx, foam.nz, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null); tB = t()
            val k = if (tier >= 2) 3 else 2; val gx = foam.nx * k / 2; val gz = foam.nz * k / 2; val a = ByteBuffer.allocateDirect((gx + 1) * (gz + 1) * 8).order(ByteOrder.nativeOrder()); for (j in 0..gz) for (i in 0..gx) { a.putFloat(i / gx.toFloat()); a.putFloat(j / gz.toFloat()) }; a.flip(); val e = ByteBuffer.allocateDirect(gx * gz * 24).order(ByteOrder.nativeOrder()); for (j in 0 until gz) for (i in 0 until gx) { val p = j * (gx + 1) + i; e.putInt(p); e.putInt(p + gx + 1); e.putInt(p + 1); e.putInt(p + 1); e.putInt(p + gx + 1); e.putInt(p + gx + 2) }; e.flip()
            v = vao(); bv = buffer(GLES30.GL_ARRAY_BUFFER, a, a.limit()); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0); bi = buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, e, e.limit()); count = gx * gz * 6; GLES30.glBindVertexArray(0)
        }
        fun send() {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + 8); if (base != foam.baseRev) { base = foam.baseRev; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tB); foam.outB.position(0); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, foam.nx, foam.nz, 0, GLES30.GL_RGBA, GLES30.GL_FLOAT, foam.outB) }
            if (seen == foam.rev) return; seen = foam.rev; foam.export(); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tH); GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, foam.nx, foam.nz, GLES30.GL_RGBA, GLES30.GL_FLOAT, foam.outH); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tC); GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, foam.nx, foam.nz, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, foam.outC); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tV); GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, foam.nx, foam.nz, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, foam.outV)
        }
        fun bindTo(p: Prog, at: Int) { bind(at, GLES30.GL_TEXTURE_2D, tH); bind(at + 1, GLES30.GL_TEXTURE_2D, tC); bind(at + 2, GLES30.GL_TEXTURE_2D, tV); bind(at + 3, GLES30.GL_TEXTURE_2D, tB); p.i("uFoam", at); p.i("uDye", at + 1); p.i("uFlow", at + 2); p.i("uBase", at + 3); p.f4("uGrid", foam.x0, foam.z0, 1f / (foam.nx * foam.dx), 1f / (foam.nz * foam.dx)); p.f4("uFoamK", foam.edge, 0f, 0f, 1f) }
        fun draw() { GLES30.glBindVertexArray(v); GLES30.glDrawElements(GLES30.GL_TRIANGLES, count, GLES30.GL_UNSIGNED_INT, 0); tris += count / 3 }
        fun free() { tmp[0] = v; GLES30.glDeleteVertexArrays(1, tmp, 0); tmp[0] = bv; tmp[1] = bi; GLES30.glDeleteBuffers(2, tmp, 0); tmp[0] = tH; tmp[1] = tC; tmp[2] = tV; tmp[3] = tB; GLES30.glDeleteTextures(4, tmp, 0) }
    }

    // ------------------------------------------------------------------ petits outils
    /** Aux deux niveaux du bas, les modèles légers. */
    private fun kind(m: Mesh) = if (tier <= 1) m.light() else m
    private val live = ArrayList<Mesh>(); private var shown = 0
    /** Rend la place de ce que l'expérience d'avant montrait : plus servi depuis quatre secondes. */
    private fun sweep() { var k = 0; for (m in live) if (shown - m.used > 240) drop(m) else live[k++] = m; while (live.size > k) live.removeAt(live.size - 1) }
    private fun free() { foamGl?.free(); foamGl = null }
    private val texs = HashSet<Int>(); private val progs = ArrayList<Int>()
    /** En partant, tout rendre à la main : laisser le contexte s'en charger gardait une dizaine de Mo à chaque ouverture. */
    fun release() {
        for (m in live) drop(m); live.clear(); free(); for (t in own) { tmp[0] = t.fb; GLES30.glDeleteFramebuffers(1, tmp, 0) }; own = emptyList(); scene = null; for (t in texs) { tmp[0] = t; GLES30.glDeleteTextures(1, tmp, 0) }; texs.clear(); for (p in progs) GLES30.glDeleteProgram(p); progs.clear()
        if (msFb != 0 && msGen == gen) { tmp[0] = msFb; GLES30.glDeleteFramebuffers(1, tmp, 0); tmp[0] = msCol; tmp[1] = msDep; GLES30.glDeleteRenderbuffers(2, tmp, 0); msFb = 0 }
        tmp[0] = quad; tmp[1] = bitBuf; tmp[2] = if (fuzzGen == gen) fuzzBuf else 0; tmp[3] = if (raysGen == gen) raysBuf else 0; GLES30.glDeleteBuffers(4, tmp, 0)
    }
    private fun draw(m: Mesh) {
        m.used = shown; if (m.gen != gen) { m.gen = gen; live.add(m); m.vao = vao(); m.v.position(0); m.i.position(0); m.buf[0] = buffer(GLES30.GL_ARRAY_BUFFER, m.v, m.v.limit()); val s = Mesh.STRIDE; for (k in 0..4) GLES30.glEnableVertexAttribArray(k); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, s, 0); GLES30.glVertexAttribPointer(1, 4, GLES30.GL_INT_2_10_10_10_REV, true, s, 12); GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, s, 16); GLES30.glVertexAttribPointer(3, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 24); GLES30.glVertexAttribPointer(4, 4, GLES30.GL_UNSIGNED_BYTE, true, s, 28); m.buf[1] = buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.i, m.i.limit()) }
        GLES30.glBindVertexArray(m.vao); GLES30.glDrawElements(GLES30.GL_TRIANGLES, m.ni, GLES30.GL_UNSIGNED_INT, 0); tris += m.ni / 3
    }
    private fun drop(m: Mesh) { if (m.gen == gen) { tmp[0] = m.vao; GLES30.glDeleteVertexArrays(1, tmp, 0); GLES30.glDeleteBuffers(2, m.buf, 0); m.gen = -1 } }
    private fun vao(): Int { GLES30.glGenVertexArrays(1, tmp, 0); GLES30.glBindVertexArray(tmp[0]); return tmp[0] }
    private fun buffer(t: Int, b: ByteBuffer, n: Int): Int { GLES30.glGenBuffers(1, tmp, 0); GLES30.glBindBuffer(t, tmp[0]); GLES30.glBufferData(t, n, b, GLES30.GL_STATIC_DRAW); return tmp[0] }
    private fun bind(u: Int, t: Int, id: Int) { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + u); GLES30.glBindTexture(t, id) }
    private fun tex(t: Int): Int { GLES30.glGenTextures(1, tmp, 0); GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(t, tmp[0]); texs.add(tmp[0]); return tmp[0] }
    private fun wrap(t: Int, m: Int, mip: Boolean) { GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_WRAP_S, m); GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_WRAP_T, m); GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_MIN_FILTER, if (mip) GLES30.GL_LINEAR_MIPMAP_LINEAR else GLES30.GL_LINEAR); GLES30.glTexParameteri(t, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR) }
    private fun picture(n: String): Int { val p = files.get(n); val t = tex(GLES30.GL_TEXTURE_2D); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGB8, p.w, p.h, 0, GLES30.GL_RGB, GLES30.GL_UNSIGNED_BYTE, p.rgb); GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D); wrap(GLES30.GL_TEXTURE_2D, GLES30.GL_MIRRORED_REPEAT, true); aniso(GLES30.GL_TEXTURE_2D); return t }
    private fun aniso(t: Int) { if (GLES30.glGetString(GLES30.GL_EXTENSIONS)?.contains("texture_filter_anisotropic") == true) GLES30.glTexParameterf(t, 0x84FE, 6f) }
    private fun target(w0: Int, h0: Int): Target { val a = max(1, w0); val b = max(1, h0); val t = tex(GLES30.GL_TEXTURE_2D); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, a, b, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null); wrap(GLES30.GL_TEXTURE_2D, GLES30.GL_CLAMP_TO_EDGE, false); GLES30.glGenFramebuffers(1, tmp, 0); val f = tmp[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, f); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, t, 0); check("target"); return Target(f, t, a, b) }
    private fun check(n: String) { val s = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER); if (s != GLES30.GL_FRAMEBUFFER_COMPLETE) throw IllegalStateException("$n framebuffer 0x${Integer.toHexString(s)}") }
    private fun shader(type: Int, src: String): Int { val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, tmp, 0); if (tmp[0] == 0) throw IllegalStateException("shader: ${GLES30.glGetShaderInfoLog(s)}"); return s }
    private fun link(v: String, f: String): Prog { val p = GLES30.glCreateProgram(); val a = shader(GLES30.GL_VERTEX_SHADER, v); val b = shader(GLES30.GL_FRAGMENT_SHADER, f); GLES30.glAttachShader(p, a); GLES30.glAttachShader(p, b); GLES30.glLinkProgram(p); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, tmp, 0); if (tmp[0] == 0) throw IllegalStateException("link: ${GLES30.glGetProgramInfoLog(p)}"); GLES30.glDeleteShader(a); GLES30.glDeleteShader(b); progs.add(p); return Prog(p) }

    companion object {
        /** Un numéro par contexte, commun à tous les moteurs : les modèles restent en mémoire d'une ouverture à l'autre, leurs numéros sur la carte non. */
        private val GENS = java.util.concurrent.atomic.AtomicInteger()
        /** Largeur et profondeur de la carte vue de dessous. */
        const val AOW = 10f; const val AOH = 6.25f
        private const val SOFT = LabShaders.HEAD + "in vec2 vUv; uniform sampler2D uSrc; uniform vec2 uPx; out vec4 o; void main() { vec4 s = vec4(0.0); float w = 0.0; for (int i = -5; i <= 5; i++) { float g = exp(-float(i * i) * 0.12); s += texture(uSrc, vUv + uPx * float(i)) * g; w += g; } o = s / w; }"
        fun camera(s: Shot, asp: Float, proj: FloatArray, view: FloatArray, vp: FloatArray) { Matrix.perspectiveM(proj, 0, s.fov, asp, 0.3f, 60f); Matrix.setLookAtM(view, 0, s.eye[0], s.eye[1], s.eye[2], s.look[0], s.look[1], s.look[2], 0f, 1f, 0f); Matrix.multiplyMM(vp, 0, proj, 0, view, 0) }
    }
}
