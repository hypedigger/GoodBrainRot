package com.goodbrainrot.app.ui.mine

import android.opengl.GLES30
import android.opengl.Matrix
import com.goodbrainrot.app.ui.ball.BallFx
import com.goodbrainrot.app.ui.ball.BallShaders
import com.goodbrainrot.app.ui.ball.GpuMesh
import com.goodbrainrot.app.ui.ball.PI_F
import com.goodbrainrot.app.ui.ball.Prog
import com.goodbrainrot.app.ui.ball.TWO_PI
import com.goodbrainrot.app.ui.ball.ToyRenderer
import com.goodbrainrot.app.ui.ball.mul
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// « Mine de rien » — rendu OpenGL ES 3.0, sur le moteur des jeux de la ville miniature (ToyRenderer).
//
// Une image : 1) les ombres de la grande lumière, puis celles du faisceau du casque ; 2) les objets, un tracé par sorte, le sol et la
// masse de roche, le faisceau dans la poussière, les particules, puis ce qui cachait le mineur, transparent ; 3) flou, halo, image finale.
// ===========================================================================
internal class MineRenderer(private val stage: MineStage) : ToyRenderer("MineGl") {
    companion object {
        /** Prépare modèles et matières pendant que l'écran s'ouvre. */
        fun prewarm() {
            fun work(name: String, job: () -> Unit) = Thread({ val t0 = System.nanoTime(); job(); android.util.Log.i("MineGl", "$name in ${(System.nanoTime() - t0) / 1_000_000} ms") }, "mine-$name").apply { start() }
            val first = work("textures") { MineTextures.build() }; val models = work("models") { MineKinds.build(); noise.capacity() }
            work("details") { first.join(); models.join(); MineTextures.refine() }
        }
        private const val WHITE = 0xFFFFFF; private const val IVORY = 0xE0CBA0; private const val HEAD = 640
    }
    private lateinit var pObj: Prog; private lateinit var pSee: Prog; private lateinit var pLand: Prog; private lateinit var pSh: Prog; private lateinit var pBeam: Prog; private lateinit var pFx: Prog
    private var texArr = 0; private var texOcc = 0; private var fboHead = 0; private var texHead = 0; private var land: GpuMesh? = null; private var landOf: MineScene? = null; private var nLamps = MineShaders.LAMPS
    private val fxArr = FloatArray((BallFx.N + 60) * INST); private var nFx = 0; private val sh = FloatArray(16); private val hsh = FloatArray(16); private val hp = FloatArray(16); private val hv = FloatArray(16); private val tq = FloatArray(4); private val rx = FloatArray(3)
    private val lampP = FloatArray(32); private val lampC = FloatArray(24); private val c0 = FloatArray(3); private val cKey = FloatArray(3); private val cSky = FloatArray(3); private val cGnd = FloatArray(3); private val cFog = FloatArray(3); private val cVein = FloatArray(3)
    private val key = floatArrayOf(0.46f, 0.80f, 0.40f).also { val l = 1f / sqrt(it[0] * it[0] + it[1] * it[1] + it[2] * it[2]); for (i in 0..2) it[i] *= l }
    private var big = BooleanArray(0)
    private val headSize get() = if (tier >= 2) HEAD else if (tier == 1) 448 else 320
    override val busy get() = stage.scene != null; override val hasty get() = true

    // ------------------------------------------------------------------ création
    override fun prepare() {
        loader.clear(); swap.clear(); landOf = null; land = null; texOcc = 0; fboHead = 0; texArr = 0
        for (s in lit(tier >= 1)) loader.add(s)
        for (s in listOf<() -> Unit>({ pSh = link(MineShaders.shadowVs(), MineShaders.EMPTY_FS) }, { pBeam = link(MineShaders.beamVs(), MineShaders.beamFs()) }, { pFx = link(BallShaders.fxVs(), BallShaders.fxFs()) }, { headTarget() }) + lastPrograms()) loader.add(s)
    }
    private fun lit(soft: Boolean): List<() -> Unit> { val n = if (soft) MineShaders.LAMPS else 5; return listOf({ pObj = link(MineShaders.objVs(false), MineShaders.objFs(soft, n, false)) }, { pSee = link(MineShaders.objVs(true), MineShaders.objFs(soft, n, true)) }, { pLand = link(MineShaders.landVs(), MineShaders.landFs(soft, n)); nLamps = n }) }
    override fun soften(soft: Boolean) { swap.clear(); val old = listOf(pObj, pSee, pLand); swap += lit(soft); swap += { for (p in old) if (p !== pObj && p !== pSee && p !== pLand) GLES30.glDeleteProgram(p.id) } }
    private var asked = false; private var texOf: Array<ByteBuffer>? = null
    private fun mips() { GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, texArr); GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D_ARRAY) }
    override fun load(): Boolean {
        if (loader.step()) { asked = false; return true }
        if (near.isNotEmpty()) {
            // les matières définitives remplacent les premières, une par image
            val n = MineTextures.layers; if (n != null && n !== texOf && swap.isEmpty()) { for (k in n.indices) swap += { layer(n, k) }; swap += { mips(); texOf = n } }; return false
        }
        val l = MineTextures.layers; if (!asked && l != null && MineKinds.ready) { asked = true; big = BooleanArray(MineKinds.ALL.size) { MineKinds.ALL[it].id.let { id -> id.startsWith("bed") || id.startsWith("sill") || id.startsWith("rock") || id.startsWith("hard") || id.startsWith("vein") || id.startsWith("ore") } }; loader.add { array(l) }; for (k in 1 until l.size) loader.add { layer(l, k) }; loader.add { mips(); texOf = l }; upload(MineKinds.ALL) }
        return true
    }
    private fun array(l: Array<ByteBuffer>) {
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); texArr = id[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, texArr); GLES30.glTexStorage3D(GLES30.GL_TEXTURE_2D_ARRAY, 10, GLES30.GL_RGBA8, MineTextures.T, MineTextures.T, l.size); layer(l, 0)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
    }
    private fun layer(l: Array<ByteBuffer>, k: Int) { l[k].position(0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, texArr); GLES30.glTexSubImage3D(GLES30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, k, MineTextures.T, MineTextures.T, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, l[k]) }
    /** L'ombre portée par la lampe du casque. */
    private fun headTarget() {
        val id = IntArray(1); GLES30.glGenTextures(1, id, 0); texHead = id[0]; GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texHead); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, HEAD, HEAD, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null)
        for ((a, b) in arrayOf(GLES30.GL_TEXTURE_MIN_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_MAG_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_WRAP_S to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_WRAP_T to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_COMPARE_MODE to GLES30.GL_COMPARE_REF_TO_TEXTURE, GLES30.GL_TEXTURE_COMPARE_FUNC to GLES30.GL_LEQUAL)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, a, b)
        GLES30.glGenFramebuffers(1, id, 0); fboHead = id[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboHead); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, texHead, 0); GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0); check("head"); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }
    private fun place(s: MineScene) {
        land?.let { GLES30.glDeleteBuffers(2, intArrayOf(it.vbo, it.ibo), 0) }; val id = IntArray(2); GLES30.glGenBuffers(2, id, 0); s.land.position(0); s.landIx.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, s.land.capacity() * 4, s.land, GLES30.GL_STATIC_DRAW); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, id[1]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, s.landCount * 2, s.landIx, GLES30.GL_STATIC_DRAW); land = GpuMesh(id[0], id[1], s.landCount); landOf = s; s.mapDirty = true
    }

    // ------------------------------------------------------------------ une image
    private fun lights(p: Prog, s: MineScene) {
        p.use(); val d = 1f - stage.fade; p.m4("uVP", vp); p.f3("uEye", stage.eye); p.f4("uFog", cFog[0], cFog[1], cFog[2], stage.focus * 1.12f); p.f4("uFocus", stage.focus, if (s.hall) 1.22f else 1.16f, if (s.hall) 1.3f else 1.9f, 0.74f); p.f2("uLook", 1f, 1.12f * d * d)
        p.i1("uTex", 1); p.i1("uOcc", 2); p.i1("uShT", 3); p.i1("uHShT", 4); p.f4("uGrid", s.x0, s.z0, 1f / s.span, 1f / s.span); p.f3("uKey", key); p.f3("uKeyC", cKey); p.f3("uSkyC", cSky); p.f3("uGndC", cGnd); p.m4("uSh", sh); p.f4("uShP", 1f / shSize, 3.2f * stage.span / shSize + 0.012f, headSize / HEAD.toFloat(), 0f)
        GLES30.glUniform4fv(p["uLampP"], nLamps, lampP, 0); GLES30.glUniform3fv(p["uLampC"], nLamps, lampC, 0)
        val m = stage.miner; val on = s.sim != null; p.f4("uHeadP", m.lamp[0], m.lamp[1], m.lamp[2], if (on) 9.5f else 0f); p.f4("uHeadD", m.beam[0], m.beam[1], m.beam[2], 0.80f); p.f3("uHeadC", 1.0f, 0.86f, 0.60f); p.m4("uHSh", hsh)
        hex(stage.pulseColor, c0); p.f4("uPulse", stage.pulse[0], stage.pulse[1], stage.pulse[2], stage.pulse[3]); p.f3("uPulseC", c0); p.f3("uVein", cVein); val v = s.look.vein; p.f3("uVeinS", ((v shr 16) and 255) / 255f, ((v shr 8) and 255) / 255f, (v and 255) / 255f); p.f3("uGold", 1.0f, 0.62f, 0.16f); p.f1("uTime", stage.clock)
        val o = s.sim?.openT ?: -1f; p.f4("uWave", s.sim?.exitX ?: 0f, s.sim?.exitZ ?: 0f, MineDoor.waveAt(o), MineDoor.wave(o))
    }
    override fun frame(dt: Float) {
        stage.w = viewW.toFloat(); stage.h = viewH.toFloat(); stage.step(dt); val s = stage.scene; if (s == null) { black(); return }
        if (landOf !== s) place(s); GLES30.glActiveTexture(GLES30.GL_TEXTURE2); if (s.mapDirty) { s.mapDirty = false; val b = s.mapBytes(); if (texOcc == 0) texOcc = texture(MineScene.MAP, MineScene.MAP, b, false) else { GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texOcc); GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, MineScene.MAP, MineScene.MAP, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, b) } }; GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        val l = s.look; hex(l.key, cKey, l.keyK); hex(l.sky, cSky, l.skyK); hex(l.sky, cGnd, l.skyK * 0.42f); cGnd[0] *= 1.35f; hex(l.fog, cFog, 0.55f); hex(l.vein, cVein)
        // ---- caméra
        val e = stage.eye; val k = stage.look; Matrix.perspectiveM(proj, 0, stage.fov, viewW.toFloat() / viewH, stage.focus * 0.25f, stage.focus * 2.4f + 8f); Matrix.setLookAtM(view, 0, e[0], e[1], e[2], k[0], k[1], k[2], 0f, 1f, 0f); Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        for (i in 0..2) for (j in 0..3) { planes[i * 8 + j] = vp[j * 4 + 3] + vp[j * 4 + i]; planes[i * 8 + 4 + j] = vp[j * 4 + 3] - vp[j * 4 + i] }
        for (i in 0..5) { val n = 1f / sqrt(planes[i * 4] * planes[i * 4] + planes[i * 4 + 1] * planes[i * 4 + 1] + planes[i * 4 + 2] * planes[i * 4 + 2]); for (j in 0..3) planes[i * 4 + j] *= n }
        s.sim?.let { m -> screen(m.x, 0.6f, m.z); stage.manX = ox; stage.manY = oy; val b = m.hint ?: m.closest(); if (b != null) { screen(b.x, 0.7f, b.z); stage.goalX = ox; stage.goalY = oy } else { screen(m.exitX, 0.4f, m.exitZ); stage.goalX = ox; stage.goalY = oy }; screen(m.exitX, 1.1f, m.exitZ + 0.6f); stage.doorX = ox; stage.doorY = oy; stage.doorOpen = m.opened && !m.done }
        // ---- ombres : un carré autour de ce qu'on voit, calé sur ses points
        val span = stage.span * 1.12f; val rn = 1f / sqrt(key[2] * key[2] + key[0] * key[0]); rx[0] = key[2] * rn; rx[2] = -key[0] * rn; val ux = key[1] * rx[2]; val uy = key[2] * rx[0] - key[0] * rx[2]; val uz = -key[1] * rx[0]; val texel = 2f * span / shSize; val fx = k[0]; val fz = k[2] - 0.8f
        val ca = floor((fx * rx[0] + fz * rx[2]) / texel) * texel; val cb = floor((fx * ux + fz * uz) / texel) * texel; val cd = fx * key[0] + fz * key[2]; val zr = span * 1.4f + 9f
        sh[0] = rx[0] / span; sh[4] = 0f; sh[8] = rx[2] / span; sh[12] = -ca / span; sh[1] = ux / span; sh[5] = uy / span; sh[9] = uz / span; sh[13] = -cb / span; sh[2] = -key[0] / zr; sh[6] = -key[1] / zr; sh[10] = -key[2] / zr; sh[14] = cd / zr; sh[3] = 0f; sh[7] = 0f; sh[11] = 0f; sh[15] = 1f
        val m = stage.miner; if (s.sim != null) { Matrix.perspectiveM(hp, 0, 76f, 1f, 0.12f, 10f); Matrix.setLookAtM(hv, 0, m.lamp[0], m.lamp[1], m.lamp[2], m.lamp[0] + m.beam[0], m.lamp[1] + m.beam[1], m.lamp[2] + m.beam[2], 0f, 1f, 0f); Matrix.multiplyMM(hsh, 0, hp, 0, hv, 0) }
        lamps(s); gather(s)
        instBuf.position(0); instBuf.put(inst, 0, nVis * INST).position(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, max(1, nVis) * INST * 4, instBuf, GLES30.GL_STREAM_DRAW)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glDepthMask(true); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(GLES30.GL_BACK); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glColorMask(true, true, true, true)
        for (i in 0..7) GLES30.glEnableVertexAttribArray(i); for (i in 4..7) GLES30.glVertexAttribDivisor(i, 1)
        // 1) ombres
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(2f, 4f); pSh.use(); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboShadow); GLES30.glViewport(0, 0, shSize, shSize); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); pSh.m4("uSh", sh); objects(true)
        if (s.sim != null) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboHead); GLES30.glViewport(0, 0, headSize, headSize); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); pSh.m4("uSh", hsh); objects(true, true) }
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        // 2) scène
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, if (fboMs != 0) fboMs else fboScene); GLES30.glViewport(0, 0, fbW, fbH); GLES30.glClearColor(0f, 0f, 0f, 0f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE4); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texHead); GLES30.glActiveTexture(GLES30.GL_TEXTURE3); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texShadow); GLES30.glActiveTexture(GLES30.GL_TEXTURE2); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texOcc); GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D_ARRAY, texArr); GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        lights(pObj, s); objects(false); drawLand(s)
        // faisceau et particules : le canal de netteté n'est pas touché
        GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glColorMask(true, true, true, false); GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA); GLES30.glDepthMask(false)
        for (i in 1..7) GLES30.glDisableVertexAttribArray(i); GLES30.glEnableVertexAttribArray(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        val d = 1f - stage.fade
        s.sim?.let { q -> beam(m.lamp[0], m.lamp[1], m.lamp[2], 0.07f, m.lamp[0] + m.beam[0] * 3.6f, m.lamp[1] + m.beam[1] * 3.6f, m.lamp[2] + m.beam[2] * 3.6f, 1.45f, 0.36f * d)
            // la lumière du tunnel, dans la poussière, dès que la porte est ouverte
            val k = MineDoor.light(q.openT); if (k > 0f) beam(q.exitX, 1.50f, q.exitZ - 0.5f, 0.50f, q.exitX, 0.25f, q.exitZ + 3.9f, 1.55f, 0.34f * k * d) }
        for (i in 4..6) GLES30.glEnableVertexAttribArray(i); if (d > 0.4f) { pFx.use(); pFx.m4("uVP", vp); pFx.f3("uRight", view[0], view[4], view[8]); pFx.f3("uUp", view[1], view[5], view[9]); quads(fxArr, 0, nFx) }; GLES30.glDepthMask(true)
        if (nVeil > 0) { lights(pSee, s); veils(pSee) }
        GLES30.glColorMask(true, true, true, true); GLES30.glDisable(GLES30.GL_BLEND); for (i in 4..7) { GLES30.glVertexAttribDivisor(i, 0); GLES30.glDisableVertexAttribArray(i) }
        if (fboMs != 0) { GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboMs); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fboScene); GLES30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST); GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, gone2, 0) } else GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, 1, gone1, 0)
        // 3) flou, halo, écran
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0); post(0.65f, 0f)
    }
    private val gone1 = intArrayOf(GLES30.GL_DEPTH_ATTACHMENT); private val gone2 = intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT)
    private fun black() { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glClearColor(0.04f, 0.03f, 0.025f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT) }
    private var ox = 0f; private var oy = 0f
    private fun screen(x: Float, y: Float, z: Float) { val w = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]; if (w <= 0f) return; ox = ((vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / w * 0.5f + 0.5f) * viewW; oy = (0.5f - (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / w * 0.5f) * viewH }

    private fun beam(ax: Float, ay: Float, az: Float, wa: Float, bx: Float, by: Float, bz: Float, wb: Float, k: Float) { val p = pBeam; p.use(); p.m4("uVP", vp); p.f3("uEye", stage.eye); p.f4("uA", ax, ay, az, wa); p.f4("uB", bx, by, bz, wb); p.f4("uCol", 1f, 0.84f, 0.55f, k); p.i1("uTex", 1); p.f1("uTime", stage.clock); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4) }

    /** Ce qu'une lumière donne en ce moment : rien si son bloc a sauté ou si la porte est encore fermée. */
    private var gateK = 0f
    private fun power(g: Glow) = if (g.gate) gateK else if (g.of?.alive == false) 0f else 1f
    /** Les lumières les plus proches de ce qu'on regarde ; une lointaine s'éteint avant de céder sa place. */
    private val near8 = IntArray(MineShaders.LAMPS + 1); private val dist8 = FloatArray(MineShaders.LAMPS + 1)
    private fun lamps(s: MineScene) {
        val n = nLamps; dist8.fill(1e9f); near8.fill(-1); val fx = stage.look[0]; val fz = stage.look[2] - 0.6f
        gateK = MineDoor.light(s.sim?.openT ?: -1f)
        for (i in s.glows.indices) { val g = s.glows[i]; if (power(g) <= 0f) continue; val d = sqrt((g.x - fx) * (g.x - fx) + (g.z - fz) * (g.z - fz)) * (if (g.gate) 0.4f else 1f); var b = n; if (d >= dist8[b]) continue; while (b > 0 && dist8[b - 1] > d) { dist8[b] = dist8[b - 1]; near8[b] = near8[b - 1]; b-- }; dist8[b] = d; near8[b] = i }
        val lim = dist8[n]
        for (k in 0 until n) { val i = near8[k]; if (i < 0) { for (j in 0..2) lampC[k * 3 + j] = 0f; lampP[k * 4 + 3] = 1f; lampP[k * 4 + 1] = -99f; continue }
            val g = s.glows[i]; val w = if (lim > 1e8f) 1f else ((lim - dist8[k]) / (0.22f * lim)).coerceIn(0f, 1f); hex(g.color, c0, g.k * w * flick(g, i) * power(g)); for (j in 0..2) lampC[k * 3 + j] = c0[j]; lampP[k * 4] = g.x; lampP[k * 4 + 1] = g.y; lampP[k * 4 + 2] = g.z; lampP[k * 4 + 3] = 1f / (g.r * g.r) }
    }
    private fun flick(g: Glow, i: Int) = 1f - g.flick * (0.5f + 0.5f * sin(stage.clock * 7.3f + i * 2.1f) * sin(stage.clock * 11.9f + i))

    // ------------------------------------------------------------------ objets
    private var pxk = 1f
    private fun add(kind: Int, x: Float, y: Float, z: Float, s: Float, q: FloatArray, tint: Int, wob: Float = 0f, fx: Float = 0f, role: Float = 0f, cast: Boolean = true, always: Boolean = false) {
        val b = MineKinds.ALL[kind]; val r = b.reach * s; if (!seen(x, y, z, r) && !(cast && seen(x - key[0] * 2f, y, z - key[2] * 2f, r + 2f))) return
        val e = stage.eye; val d = sqrt((e[0] - x) * (e[0] - x) + (e[1] - y) * (e[1] - y) + (e[2] - z) * (e[2] - z)); val scr = b.size * s / d * pxk; if (scr < 0.0035f) return
        val lod = if (always || scr > NEAR[tier] || (scr > 0.022f && near[kind]!!.count < 2600)) 0 else if (scr > MINI || big[kind]) 1 else 2
        put(kind, lod, x, y, z, s, q, tint, wob, fx, role)
    }
    private fun part(id: Int, j: Joint, tint: Int = WHITE, wob: Float = 0f) = add(id, j.x, j.y, j.z, j.s, j.q, tint, wob, 0f, 3f, always = true)
    private val K = MineKinds
    private val iRock = K.many("rock", MineKinds.ROCKS); private val iHard = K.many("hard", 2); private val iVein = K.many("vein", 2); private val iOre = K.ix("ore0"); private val iChunk = K.many("chunk", MineKinds.CHUNKS); private val iGem = K.many("gem", MineKinds.GEMS); private val iNugget = K.ix("nugget"); private val iTool = K.many("tool", MineKinds.TOOLS); private val iTip = K.many("tip", MineKinds.TOOLS); private val iFossil = K.many("fossil", MineKinds.FOSSILS)
    private val iTorso = K.ix("torso"); private val iHead = K.ix("head"); private val iEyes = K.ix("eyes"); private val iUp = K.ix("uparm"); private val iLo = K.ix("loarm"); private val iLeg = K.ix("leg"); private val iBoot = K.ix("boot"); private val iWheel = K.ix("mwheel"); private val iBase = K.ix("wagbase"); private val iBox = K.ix("wagbox"); private val iWag = K.ix("wagwheel"); private val iChest = K.ix("chest"); private val iLid = K.ix("lid"); private val iLeaf = K.many("leaf", 2); private val iPad = K.ix("padlock"); private val iLamp = K.ix("lantern"); private val iOut = K.ix("lampout"); private val lock = FloatArray(4)
    private val slot = FloatArray(3); private val rail = FloatArray(4)
    private fun yaw(a: Float): FloatArray { tq[0] = 0f; tq[1] = sin(a / 2f); tq[2] = 0f; tq[3] = cos(a / 2f); return tq }
    private fun tumble(a: Float, k: Float): FloatArray { val c = cos(a / 2f); val s = sin(a / 2f); val u = sin(k * 6f); val v = 0.45f; val w = cos(k * 6f); val l = s / sqrt(u * u + v * v + w * w); tq[0] = u * l; tq[1] = v * l; tq[2] = w * l; tq[3] = c; return tq }
    private val JEWELS = intArrayOf(0xF0242C, 0xFF9A1C, 0x32B4F4, 0x38D070, 0xC060F0, 0xFFD23C)

    // ---- ce qui se dresse entre l'œil et le mineur, le wagonnet ou un coffre ouvert s'efface en douceur, et revient de même
    private var seenOf: MineScene? = null; private var plain = FloatArray(0); private var fadeK = 0f; private var fadeT = 0f; private val aim = FloatArray(8 * 5); private var nAim = 0; private var camC = 0.7f; private var camS = 0.7f
    private fun targets(s: MineScene, sim: MineSim?) {
        val dt = (stage.clock - fadeT).coerceIn(0f, 0.1f); fadeT = stage.clock; fadeK = dt / 0.26f; nAim = 0; if (sim == null) return
        if (seenOf !== s) { seenOf = s; plain = FloatArray(s.props.size + sim.blocks.size) { 1f }; fadeK = 9f }
        run { val dy = stage.look[1] - stage.eye[1]; val dz = stage.look[2] - stage.eye[2]; val l = sqrt(dy * dy + dz * dz); camS = -dy / l; camC = -dz / l }
        fun goal(x: Float, y: Float, z: Float, r: Float) { if (nAim >= 8) return; val o = nAim++ * 5; val e = stage.eye; val dx = x - e[0]; val dy = y - e[1]; val dz = z - e[2]; val l = sqrt(dx * dx + dy * dy + dz * dz); aim[o] = dx / l; aim[o + 1] = dy / l; aim[o + 2] = dz / l; aim[o + 3] = l; aim[o + 4] = r }
        goal(sim.x, 0.70f, sim.z, if (sim.tool == 4) 0.62f else 0.46f); if (sim.cartSeen > 0.3f) goal(sim.cartX, 0.55f, sim.cartZ, 0.44f); for (f in sim.finds) if (f.hide == Hide.CHEST) goal(f.x, 0.40f, f.z, 0.42f) else goal(f.x, 1.2f, f.z, 0.40f)
    }
    /** Ce qu'on voit de l'objet [i] (1 : tout), dont le milieu est en (x, y, z), large de [r] et haut de [hh] de part et d'autre. */
    private fun clear(i: Int, x: Float, y: Float, z: Float, r: Float, hh: Float, level: Int = 0): Float {
        // un bloc posé sur un autre qui s'efface le suit : rien ne reste suspendu
        val was = plain[i]; var hides = false; for (k in 0..level) if (hides(x, y - k * MinePlan.STEP, z, r, hh, if (was < 0.9f) 0.10f else 0f)) { hides = true; break }
        val to = if (hides) 0.13f else 1f; val v = if (to > was) min(to, was + fadeK) else max(to, was - fadeK); plain[i] = v; return v
    }
    private fun hides(x: Float, y: Float, z: Float, r: Float, hh: Float, m: Float): Boolean {
        val e = stage.eye; val ax = x - e[0]; val ay = y - e[1]; val az = z - e[2]
        for (k in 0 until nAim) {
            val o = k * 5; val t = ax * aim[o] + ay * aim[o + 1] + az * aim[o + 2]; if (t > aim[o + 3] - 0.25f) continue
            // les deux silhouettes à l'écran : il s'efface s'il en cache une bonne part, pas s'il n'en frôle que les pieds (le bloc qu'on creuse)
            val sy = ay - aim[o + 1] * t; val sz = az - aim[o + 2] * t; val u = abs(ax - aim[o] * t); val v = abs(sy * camC - sz * camS)
            if (u < r + aim[o + 4] * 0.65f - 0.15f + m && v < hh * camC + r * camS + aim[o + 4] - 0.38f + m) return true
        }
        return false
    }
    /** Dessine un objet à demi effacé ; son ombre reste. */
    private fun ghost(kind: Int, x: Float, y: Float, z: Float, s: Float, q: FloatArray, tint: Int, wob: Float, fx: Float, role: Int, op: Float, cast: Boolean = true): Boolean {
        val e = stage.eye; val k = stage.look; val dx = k[0] - e[0]; val dy = k[1] - e[1]; val dz = k[2] - e[2]; val d = ((x - e[0]) * dx + (y - e[1]) * dy + (z - e[2]) * dz) / stage.focus
        if (!seen(x, y, z, K.ALL[kind].reach * s)) return !cast; val a = op.coerceIn(0f, 1f); if (!veil(kind, 0, x, y, z, s, q, tint, wob, fx, max(0, role) + 0.99f * a * a * (3f - 2f * a), d)) return false; if (cast) add(kind, x, y, z, s, q, tint, wob, fx, -1f); return true
    }
    /** Le wagonnet et ce qu'il porte, qui s'effacent ensemble quand il change de côté. */
    private var cartOp = 1f
    private fun cart(kind: Int, x: Float, y: Float, z: Float, s: Float, q: FloatArray, tint: Int) { if (cartOp >= 0.995f) add(kind, x, y, z, s, q, tint) else if (cartOp > 0.01f) ghost(kind, x, y, z, s, q, tint, 0f, 0f, 0, cartOp, cartOp > 0.5f) }

    private fun gather(s: MineScene) {
        stage.rich = if (tier >= 2) 1f else if (tier == 1) 0.7f else 0.45f; nVis = 0; nVeil = 0; nFx = 0; cnt.fill(0); pxk = 2f / tan(stage.fov * PI_F / 360f); val sim = s.sim
        targets(s, sim); val np = s.props.size
        for ((i, p) in s.props.withIndex()) {
            if (sim != null) { val b = K.ALL[p.kind]; if (b.h * p.s + p.y > 0.75f) { val op = clear(i, p.x, p.y + b.h * p.s * 0.5f, p.z, max(b.hx, b.hz) * p.s, b.h * p.s * 0.5f); if (op < 0.995f && ghost(p.kind, p.x, p.y, p.z, p.s, p.q, p.tint, 0f, 0f, 0, op)) continue } }
            add(p.kind, p.x, p.y, p.z, p.s, p.q, p.tint, role = p.more, cast = p.s > 0.3f)
        }
        val c = stage.clock; if (sim != null) gallery(s, sim, c, np) else hall(s, c)
        for (h in stage.chips) if (h.life > 0f) { val k = min(1f, h.life / h.full * 3f); add(if (h.kind == 1) iGem[2] else iChunk[(h.w * 10f).toInt().and(1)], h.x, h.y, h.z, h.s * k, tumble(h.a, h.w), h.tint, cast = false) }
        for ((i, g) in s.glows.withIndex()) if (g.halo > 0f && power(g) > 0f) { val f = nFx * INST; fxArr[f] = g.x; fxArr[f + 1] = g.y; fxArr[f + 2] = g.z; fxArr[f + 3] = g.halo; fxArr[f + 4] = 5f; fxArr[f + 5] = 0f; fxArr[f + 6] = 1f; fxArr[f + 7] = 0f; stage.fx.color(fxArr, f + 8, g.color, 0.30f * flick(g, i) * min(1.6f, power(g)) * (1f - stage.fade)); nFx++; if (nFx > 40) break }
        if (sim != null) { val m = stage.miner; val f = nFx * INST; fxArr[f] = m.lamp[0] + m.beam[0] * 0.05f; fxArr[f + 1] = m.lamp[1]; fxArr[f + 2] = m.lamp[2] + m.beam[2] * 0.05f; fxArr[f + 3] = 0.42f; fxArr[f + 4] = 5f; fxArr[f + 5] = 0f; fxArr[f + 6] = 1f; fxArr[f + 7] = 0f; stage.fx.color(fxArr, f + 8, 0xFFE2A8, 0.55f * (1f - stage.fade)); nFx++ }
        nFx = stage.fx.fill(fxArr, nFx, BallFx.N + 50); pack()
    }
    private fun gallery(s: MineScene, sim: MineSim, c: Float, np: Int) {
        for ((bi, b) in sim.blocks.withIndex()) {
            if (!b.alive) continue; val k = when (b.spot.rock) { Rock.STONE -> iRock[b.look % iRock.size]; Rock.HARD -> iHard[b.look % 2]; Rock.VEIN -> iVein[b.look % 2]; Rock.ORE -> iOre }
            val j = b.shake * b.shake * 0.014f; val x = b.x + j * sin(c * 91f + b.look); val z = b.z + j * sin(c * 83f + b.look * 2f); val shade = 0.86f + 0.24f * b.shade; val tint = tone(if (b.spot.rock == Rock.HARD) s.look.hard else s.look.rock, shade)
            val role = if (b.spot.hide != Hide.NONE || b.spot.rock == Rock.ORE) 2f else if (b.spot.rock == Rock.VEIN) 1f else 0f; val fx = floor(b.seam * 60f) + min(0.95f, b.flash * 0.5f + (if (b === sim.hint) 0.10f + 0.10f * sin(c * 6f) else 0f))
            val op = clear(np + bi, b.x, b.y + 0.58f, b.z, 0.60f * b.size, 0.56f, b.level); if (op < 0.995f && ghost(k, x, b.y, z, b.size, yaw(b.yaw), tint, 0f, fx, role.toInt(), op)) continue
            add(k, x, b.y, z, b.size, yaw(b.yaw), tint, 0f, fx, role)
        }
        door(s, sim, c)
        miner(sim)
        // le wagonnet, son chargement et ce qui vole vers lui
        val p = sim.plan; p.railAt(sim.cart, rail); val yw = kotlin.math.atan2(rail[2], rail[3]); val bob = 0.012f * sin(sim.cart * 9f) * min(1f, abs(sim.cartV)); val y0 = 0.166f; cartOp = sim.cartSeen; cart(iBase, rail[0], y0 - 0.03f + bob, rail[1], 1f, yaw(yw), WHITE)
        for (i in 0..3) { val f = if (i < 2) 0.36f else -0.36f; val r = if (i % 2 == 0) 0.36f else -0.36f; val wx = rail[0] + rail[2] * f + rail[3] * r; val wz = rail[1] + rail[3] * f - rail[2] * r; val a = sim.cart / 0.188f; val o = yw + (if (r < 0f) PI_F else 0f); val roll = if (r < 0f) -a else a; mul(0f, sin(o / 2f), 0f, cos(o / 2f), sin(roll / 2f), 0f, 0f, cos(roll / 2f), tq); cart(iWag, wx, y0 + 0.188f, wz, 1f, tq, WHITE) }
        // la caisse bascule du côté de la trémie : au nord des rails
        val tilt = sim.tilt * 1.05f; val sg = if (-rail[2] < 0f) 1f else -1f; val by = 0.52f + bob - 0.012f * sim.bump; val pv = 0.34f * sg
        mul(0f, sin(yw / 2f), 0f, cos(yw / 2f), 0f, 0f, sin(-sg * tilt / 2f), cos(tilt / 2f), tq); val ca = cos(tilt); val sa = sin(tilt)
        // (le pivot est au bord bas de la caisse)
        val lx = pv - pv * ca; val ly = pv * sa * sg
        cart(iBox, rail[0] + rail[3] * lx, by + ly, rail[1] - rail[2] * lx, 1f + 0.03f * sim.bump, tq, WHITE)
        for (q in sim.pieces) {
            if (q.state == Piece.NONE || (q.state == Piece.POUR && q.t < 0f)) continue; var x = q.x; var y = q.y; var z = q.z
            if (q.state == Piece.IN) { if (sim.tilt > 0.02f) { MineSim.slot(q.slot, slot); val ax = slot[0] - pv; val ay = slot[1]; val rx1 = pv + ax * ca + ay * sa * sg; val ry1 = -ax * sa * sg + ay * ca; x = rail[0] + rail[3] * rx1 + rail[2] * slot[2]; z = rail[1] - rail[2] * rx1 + rail[3] * slot[2]; y = by + ry1 } else { MineSim.slot(q.slot, slot); x = rail[0] + rail[3] * slot[0] + rail[2] * slot[2]; z = rail[1] - rail[2] * slot[0] + rail[3] * slot[2]; y = by + slot[1] } }
            val kind = when (q.kind) { Piece.STONE -> iChunk[q.look]; Piece.GOLD -> iNugget; Piece.GEM -> iGem[q.look]; else -> iGem[q.look % 2] }; val tint = when (q.kind) { Piece.STONE -> tone(s.look.rock, 0.9f + 0.3f * q.tint); Piece.GEM -> s.look.vein; Piece.JEWEL -> JEWELS[(q.tint * 5.99f).toInt()]; else -> WHITE }; val grow = if (q.state == Piece.FLY) min(1f, q.t * 9f) else 1f
            val sz = q.size * (if (q.kind == Piece.STONE) 1.25f else 1.15f) * grow; if (q.state == Piece.IN) cart(kind, x, y, z, sz, tumble(q.ang, q.tint), tint) else add(kind, x, y, z, sz, tumble(q.ang, q.tint), tint)
        }
        for (f in sim.finds) find(s, sim, f, c)
    }
    /** La porte : ses battants et son cadenas, qui tremblent juste avant de céder ; ses deux lanternes, et celle du tunnel qui se balance. */
    private fun door(s: MineScene, sim: MineSim, c: Float) {
        val t = sim.openT; val x = sim.exitX; val z = sim.exitZ + MinePlan.C * 0.42f; val a = MineDoor.leaf(t) + (if (sim.clear && t < 0f) 0.035f * abs(sin(c * 34f)) else 0f)
        for (i in 0..1) add(iLeaf[i], x + (if (i == 0) -0.685f else 0.685f), 0f, z, 1f, yaw(if (i == 0) a else -a), WHITE)
        MineDoor.lock(t, lock); if (lock[3] > 0.02f) { val r = lock[2] + (if (sim.clear && t < 0f) 0.16f * sin(c * 38f) else 0f); mul(0f, 0f, sin(r * 0.12f), cos(r * 0.12f), sin(r / 2f), 0f, 0f, cos(r / 2f), tq); add(iPad, x, lock[0], z + 0.150f + lock[1], lock[3], tq, WHITE) }
        val on = t > 0.12f; val lamp = if (on) iLamp else iOut
        for (i in intArrayOf(-1, 1)) { val r = if (on) 0.10f * sin(c * 1.9f + i) + 0.55f * kotlin.math.exp(-t * 1.6f) * sin(t * 7f) else 0f; tq[0] = sin(r / 2f); tq[1] = 0f; tq[2] = 0f; tq[3] = cos(r / 2f); add(lamp, x + i * 0.80f, MineScene.LAMP_Y, z + MineScene.LAMP_Z + 0.10f, 1f, tq, WHITE) }
        if (on) { val r = 0.16f * sin(c * 1.5f); tq[0] = 0f; tq[1] = 0f; tq[2] = sin(r / 2f); tq[3] = cos(r / 2f); add(iLamp, x, 2.42f, sim.exitZ - 0.55f, 1.05f, tq, WHITE) }
    }
    private fun tone(c: Int, k: Float): Int { val r = min(255, (((c shr 16) and 255) * k).toInt()); val g = min(255, (((c shr 8) and 255) * k).toInt()); val b = min(255, ((c and 255) * k).toInt()); return (r shl 16) or (g shl 8) or b }
    private fun ease(a: Float): Float { val k = a.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }
    private fun pop(v: Float): Float { val u = v.coerceIn(0f, 1f) - 1f; return (1f + 2.7f * u * u * u + 1.7f * u * u).coerceAtLeast(0f) }
    private fun find(s: MineScene, sim: MineSim, f: Find, c: Float) {
        if (f.hide == Hide.CHEST) {
            val g = pop(f.t / 0.35f) * (1f - ease((f.t - 2.9f) / 0.45f)) * 1.12f; if (g < 0.02f) return; val yw = 0.25f; add(iChest, f.x, 0f, f.z, g, yaw(yw), WHITE, role = 0f); val a = 1.95f * ease((f.t - 0.62f) / 0.22f); val hy = 0.435f * g; val hz = -0.29f * g
            mul(0f, sin(yw / 2f), 0f, cos(yw / 2f), sin(-a / 2f), 0f, 0f, cos(a / 2f), tq); add(iLid, f.x + sin(yw) * hz, hy, f.z + cos(yw) * hz, g, tq, WHITE); return
        }
        // un os ou un fossile monte, tourne doucement, puis rejoint le sac du mineur
        val kind = if (f.hide == Hide.BONE) K.ALL[MineBones.kind(f.what / MineBones.PARTS, f.what % MineBones.PARTS).index] else K.ALL[iFossil[f.what]]; val b = kind.near; val ex = max(b.hi[0] - b.lo[0], max(b.hi[1] - b.lo[1], b.hi[2] - b.lo[2])); val u = ease(f.t / 0.6f); val v = ease((f.t - 2.5f) / 0.8f); val sc = 1.35f / ex * pop(f.t / 0.5f) * (1f - 0.93f * v)
        val x = f.x + (sim.x - f.x) * v; val y = 0.35f + 1.45f * u + 0.05f * sin(c * 2.6f) - 0.9f * v; val z = f.z + (sim.z - f.z) * v; val a = 0.6f + c * 0.9f; val tilt = if (f.hide == Hide.FOSSIL) 0.95f else 0.1f; mul(sin(tilt / 2f), 0f, 0f, cos(tilt / 2f), 0f, sin(a / 2f), 0f, cos(a / 2f), tq)
        // (le milieu du morceau, pas son repère, est au bout du chemin)
        val mx = -(b.hi[0] + b.lo[0]) / 2f * sc; val my = -(b.hi[1] + b.lo[1]) / 2f * sc; val mz = -(b.hi[2] + b.lo[2]) / 2f * sc; val q = tq; val tx = q[1] * mz - q[2] * my + q[3] * mx; val ty = q[2] * mx - q[0] * mz + q[3] * my; val tz = q[0] * my - q[1] * mx + q[3] * mz
        add(kind.index, x + mx + 2f * (q[1] * tz - q[2] * ty), y + my + 2f * (q[2] * tx - q[0] * tz), z + mz + 2f * (q[0] * ty - q[1] * tx), sc, tq, if (f.hide == Hide.FOSSIL) tone(s.look.rock, 1.05f) else IVORY, always = true)
    }
    private fun miner(sim: MineSim) {
        val m = stage.miner; val g = m.gear; part(iTorso, m.torso); part(iHead, m.head); part(iEyes, m.eyes, wob = m.blink); for (i in 0..1) { part(iUp, m.upper[i]); part(iLo, m.lower[i]); part(iLeg, m.leg[i]); part(iBoot, m.boot[i]) }
        part(iTool[g], m.tool); part(iTip[g], m.tip); if (g == 4) for (w in m.wheel) part(iWheel, w)
    }

    // ------------------------------------------------------------------ la salle des trouvailles
    private fun hall(s: MineScene, c: Float) {
        val d = stage.dino; val had = stage.bones[d]; val arr = stage.arriving; val af = stage.arrivingFossils
        for (p in 0 until MineBones.PARTS) {
            val k = MineBones.kind(d, p).index; var there = had shr p and 1 == 1; var lift = 0f; var turn = 0f
            for ((i, a) in arr.withIndex()) if (a % MineBones.PARTS == p) { val u = stage.arrival(i); if (u < 0f) there = false else if (u < 1f) { val v = 1f - u; lift = v * v * 2.6f; turn = v * v * 2.2f } }
            if (!there || lift > 0f) add(k, s.boneX, 0f, s.boneZ, s.boneS, yaw(s.boneYaw), 0x4A3626, role = 4f)
            if (there) add(k, s.boneX, lift, s.boneZ + lift * 0.5f, s.boneS * (1f + 0.0015f), yaw(s.boneYaw + turn), IVORY, always = true)
        }
        for (i in 0 until MineKinds.FOSSILS) { if (stage.fossils shr i and 1 == 0) continue; val p = s.shelf[i]; var lift = 0f; for ((j, a) in af.withIndex()) if (a == i) { val u = stage.arrival(arr.size + j); if (u < 0f) lift = -1f else if (u < 1f) lift = (1f - u) * (1f - u) * 2f }; if (lift < 0f) continue
            val q = quat(0.15f * (i % 3 - 1), 0.62f); add(iFossil[i], p[0], p[1] + lift, p[2], 0.86f, q, 0xB09A80, always = true) }
    }

    // ------------------------------------------------------------------ tracés
    /** [shadow] : silhouettes ; [head] : vues de la lampe du casque, sans le mineur lui-même. */
    private fun objects(shadow: Boolean, head: Boolean = false) {
        for (k in MineKinds.ALL) {
            val b = k.index * 3; val all = cnt[b] + cnt[b + 1] + cnt[b + 2]; if (all == 0) continue
            if (shadow) { if (head && own(k.index)) continue; val g = (if (tier >= 1) far else mini)[k.index]!!; attribs(g, start[b]); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0, all); continue }
            for (l in 0..2) { val n = cnt[b + l]; if (n == 0) continue; val g = model(k.index, l); attribs(g, start[b + l]); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0, n) }
        }
    }
    private fun own(k: Int) = k == iHead || k == iEyes || k == iTorso || k == iUp || k == iLo || k == iLeg || k == iBoot || k == iWheel || iTool.contains(k) || iTip.contains(k)
    private fun drawLand(s: MineScene) {
        val g = land ?: return; val p = pLand; lights(p, s); val l = s.look; p.f3("uDirt0", hex(l.dirt0, c0)); p.f3("uDirt1", hex(l.dirt1, c0)); p.f3("uRock", hex(if (s.hall) l.wall else l.bed, c0, 0.8f)); p.f1("uBed", if (s.hall) 0f else 1f); p.f4("uDoor", s.sim?.exitX ?: 0f, s.sim?.exitZ ?: 0f, MineDoor.light(s.sim?.openT ?: -1f), 0f); p.f3("uRub", hex(l.rub, c0))
        for (i in 2..7) GLES30.glDisableVertexAttribArray(i); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0); GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo); GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0)
    }
}
