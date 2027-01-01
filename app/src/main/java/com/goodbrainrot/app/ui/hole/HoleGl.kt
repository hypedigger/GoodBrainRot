package com.goodbrainrot.app.ui.hole

import android.opengl.GLES30
import android.opengl.Matrix
import com.goodbrainrot.app.ui.ball.BallFx
import com.goodbrainrot.app.ui.ball.BallMood
import com.goodbrainrot.app.ui.ball.BallObjects
import com.goodbrainrot.app.ui.ball.BallShaders
import com.goodbrainrot.app.ui.ball.GpuMesh
import com.goodbrainrot.app.ui.ball.PI_F
import com.goodbrainrot.app.ui.ball.Prog
import com.goodbrainrot.app.ui.ball.TWO_PI
import com.goodbrainrot.app.ui.ball.ToyRenderer
import com.goodbrainrot.app.ui.ball.mul
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// « Le trou gourmand » — rendu OpenGL ES 3.0, sur le moteur de Roulacolle (ToyRenderer).
//
// Une image : 1) les ombres ; 2) les objets, un tracé par sorte ; la paroi et le bord du trou ; le sol, percé ; le ciel, les
// taches au sol, les particules ; puis, du plus loin au plus près, les grands objets transparents qui cachaient le trou ; 3) flou de profondeur, halo, image finale. Aucune allocation par image.
// ===========================================================================
internal class HoleRenderer(private val stage: HoleStage) : ToyRenderer("HoleGl") {
    companion object {
        @Volatile private var warm = false
        /** Prépare les modèles pendant que l'écran s'ouvre. */
        fun prewarm() { Thread({ HoleKinds.build(); noise.capacity(); warm = true; HoleKinds.refine() }, "hole-prewarm").apply { priority = Thread.NORM_PRIORITY - 1 }.start() }
        private const val STONES = 24
        /** Triangles des pierres du bord, rangés avant ceux de la paroi. */
        private const val RIM = STONES * 10 * 8 * 6
        private val RIV = Array(3) { "uRiv[$it]" }
        private val CLOSE = floatArrayOf(9f, 0.30f, 0.19f, 0.15f)
    }
    private lateinit var pObj: Prog; private lateinit var pSee: Prog; private lateinit var pSh: Prog; private lateinit var pPit: Prog; private lateinit var pGround: Prog; private lateinit var pSpot: Prog; private lateinit var pFx: Prog; private lateinit var pSky: Prog
    private var pit: GpuMesh? = null
    /** Le modèle extra-fin de chaque sorte, et la taille à l'écran du plus gros exemplaire de l'image. */
    private var close = arrayOfNulls<GpuMesh>(0); private var top = FloatArray(0); private var fine = 0
    private val spots = FloatArray(1000 * INST); private var nDark = 0; private val fxArr = FloatArray((BallFx.N + 60) * INST); private var nFx = 0; private var nWave = 0
    private val sh = FloatArray(16); private val tq = FloatArray(4); private var shBias = 0.01f
    private var seeK = 1f
    /** À la fin : opacité de chaque objet (ce qui se dresse devant la scène s'efface). */
    private var clear = FloatArray(0); private var step = 0f
    override val busy get() = stage.scene != null

    // ------------------------------------------------------------------ création
    override fun prepare() {
        loader.clear(); swap.clear(); pit = null
        loader.add { pSky = link(BallShaders.QUAD_VS, BallShaders.skyFs()) }
        for (s in lit(tier >= 1)) loader.add(s)
        for (s in listOf<() -> Unit>({ pSh = link(BallShaders.shadowVs(), BallShaders.EMPTY_FS) }, { pSpot = link(HoleShaders.spotVs(), HoleShaders.spotFs()) }, { pFx = link(BallShaders.fxVs(), BallShaders.fxFs()) }, { pit = pitMesh() }) + lastPrograms()) loader.add(s)
    }
    private fun lit(soft: Boolean): List<() -> Unit> = listOf(
        { pObj = link(HoleShaders.objVs(), HoleShaders.objFs(soft, false)) }, { pSee = link(HoleShaders.objVs(), HoleShaders.objFs(soft, true)) },
        { pPit = link(HoleShaders.pitVs(), HoleShaders.pitFs(soft)) }, { pGround = link(BallShaders.groundVs(), HoleShaders.groundFs(soft)) }
    )
    override fun soften(soft: Boolean) {
        swap.clear(); val old = listOf(pObj, pSee, pPit, pGround); swap += lit(soft)
        swap += { for (p in old) if (p !== pObj && p !== pSee && p !== pPit && p !== pGround) GLES30.glDeleteProgram(p.id) }
    }
    override fun load(): Boolean {
        if (loader.step()) return true
        if (near.isNotEmpty()) return false
        if (warm) { close = arrayOfNulls(HoleKinds.ALL.size); top = FloatArray(close.size); fine = 0; upload(HoleKinds.ALL) }
        return true
    }

    /** Le bord et la paroi, pour un trou de rayon 1 : position, normale, (pierre, creux). */
    private fun pitMesh(): GpuMesh {
        val v = ArrayList<Float>(); val ix = ArrayList<Int>()
        fun vert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, a: Float, b: Float) { for (f in floatArrayOf(x, y, z, nx, ny, nz, a, b)) v.add(f) }
        // des pierres rondes, une par une, un peu inégales
        val pr = floatArrayOf(0.992f, 0.982f, 0.990f, 1.018f, 1.060f, 1.105f, 1.142f, 1.168f, 1.180f); val ph = floatArrayOf(-0.16f, -0.06f, 0.016f, 0.044f, 0.054f, 0.050f, 0.034f, 0.006f, -0.03f); val cols = 10
        for (s in 0 until STONES) {
            val a0 = s * TWO_PI / STONES; val w = TWO_PI / STONES; val big = 0.86f + 0.28f * ((s * 37) % 11) / 10f; val base = v.size / 8
            fun p(i: Int, u: Float, out: FloatArray): Float { val e = abs(2f * u - 1f); val b = sqrt(max(0f, 1f - e * e * e * e * e)); val a = a0 + w * u; val r = if (pr[i] > 1.02f) 1.02f + (pr[i] - 1.02f) * (0.78f + 0.22f * b) * big else pr[i]; val h = if (ph[i] > 0f) ph[i] * (0.30f + 0.70f * b) * big else ph[i]; out[0] = cos(a) * r; out[1] = h; out[2] = sin(a) * r; return 1f - b }
            val q = FloatArray(3); val q1 = FloatArray(3); val q2 = FloatArray(3); val q3 = FloatArray(3); val q4 = FloatArray(3)
            for (c in 0..cols) for (i in pr.indices) {
                val u = c.toFloat() / cols; val cr = p(i, u, q); p(i, max(0f, u - 0.04f), q1); p(i, min(1f, u + 0.04f), q2); p(max(0, i - 1), u, q3); p(min(pr.size - 1, i + 1), u, q4)
                val ax = q2[0] - q1[0]; val ay = q2[1] - q1[1]; val az = q2[2] - q1[2]; val bx = q4[0] - q3[0]; val by = q4[1] - q3[1]; val bz = q4[2] - q3[2]
                var nx = by * az - bz * ay; var ny = bz * ax - bx * az; var nz = bx * ay - by * ax; val l = 1f / sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-9f); nx *= l; ny *= l; nz *= l; if (ny < 0f && i > 1) { nx = -nx; ny = -ny; nz = -nz }
                vert(q[0], q[1], q[2], nx, ny, nz, s + 1f, cr)
            }
            for (c in 0 until cols) for (i in 0 until pr.size - 1) { val a = base + c * pr.size + i; val b = a + pr.size; for (k in intArrayOf(a, b, b + 1, a, b + 1, a + 1)) ix.add(k) }
        }
        val seg = 72; val deep = floatArrayOf(0.02f, 0.2f, 0.5f, 0.9f, 1.4f, 2.0f, 2.45f); val base = v.size / 8
        for (d in deep) for (j in 0..seg) { val a = j * TWO_PI / seg; vert(cos(a), -d, sin(a), -cos(a), 0f, -sin(a), 0f, 0f) }
        for (i in 0 until deep.size - 1) for (j in 0 until seg) { val a = base + i * (seg + 1) + j; val b = a + seg + 1; for (k in intArrayOf(a, b, b + 1, a, b + 1, a + 1)) ix.add(k) }
        val c = v.size / 8; vert(0f, -2.45f, 0f, 0.01f, 1f, 0f, 0f, 0f); val last = base + (deep.size - 1) * (seg + 1); for (j in 0 until seg) for (k in intArrayOf(c, last + j, last + j + 1)) ix.add(k)
        val vb = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); vb.put(v.toFloatArray()).position(0); val ib = ByteBuffer.allocateDirect(ix.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); ib.put(ShortArray(ix.size) { ix[it].toShort() }).position(0)
        val id = IntArray(2); GLES30.glGenBuffers(2, id, 0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, v.size * 4, vb, GLES30.GL_STATIC_DRAW); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, id[1]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, ix.size * 2, ib, GLES30.GL_STATIC_DRAW)
        return GpuMesh(id[0], id[1], ix.size)
    }

    override fun portrait(kind: Int) = close.getOrNull(kind) ?: super.portrait(kind)

    // ------------------------------------------------------------------ une image
    private val c0 = FloatArray(3); private val cSun = FloatArray(3); private val cSky = FloatArray(3); private val cGnd = FloatArray(3); private val cZen = FloatArray(3); private val cHor = FloatArray(3)
    private val rx = FloatArray(3)
    private val hole = floatArrayOf(1e4f, 1e4f, 0f, 1f)
    /** Les rivaux ouverts : x, z, rayon, 1 / rayon. */
    private val foes = FloatArray(12)
    private fun foes(p: Prog, on: Boolean) { for (i in 0..2) if (on) p.f4(RIV[i], foes[i * 4], foes[i * 4 + 1], foes[i * 4 + 2], foes[i * 4 + 3]) else p.f4(RIV[i], 1e4f, 1e4f, 0f, 1f) }

    private fun lights(p: Prog, m: BallMood) {
        p.use()
        p.f3("uSun", m.sunDir); p.f3("uSunC", cSun); p.f3("uSky", cSky); p.f3("uGnd", cGnd); p.f3("uZen", cZen); p.f3("uHor", cHor); p.f3("uEye", stage.eye)
        p.f4("uBall", stage.x, 0f, stage.z, stage.rad); p.f3("uBallC", 0f, 0f, 0f); p.f4("uFog", cHor[0], cHor[1], cHor[2], 190f)
        // peu de flou quand le trou est petit : on voit ce qu'on peut avaler
        val s = (1f - (stage.rad - 0.3f) / 2.2f).coerceIn(0f, 1f)
        p.f4("uFocus", stage.focus, 1.28f + 0.35f * s, 0.62f - 0.22f * s, 0.62f - 0.12f * s); p.f2("uLook", 1f, m.expo); p.f1("uSpace", 0f)
        p.f4("uShP", 1f / shSize, 0f, 0f, 0f); p.i1("uShT", 3); p.m4("uSh", sh); p.f1("uBias", shBias); p.m4("uVP", vp); p.f1("uNight", m.night); p.i1("uTex", 1); p.f4("uHole", hole[0], hole[1], hole[2], hole[3]); foes(p, true)
    }

    override fun frame(dt: Float) {
        stage.w = viewW.toFloat(); stage.h = viewH.toFloat(); stage.adopt(); stage.step(dt); step = dt
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texNoise); GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        pObj.use(); pObj.i1("uTex", 1); pObj.f4("uHole", 1e4f, 1e4f, 0f, 1f); foes(pObj, false); photos(HoleKinds, pObj)
        val s = stage.scene; if (s == null) { blank(); return }
        if (groundOf !== s) uploadGround(s)
        else if (HoleKinds.refined) repeat(3) { if (fine < close.size) { close[fine] = HoleKinds.close[fine]?.let { mesh(it) }; fine++ } }      // (trois par image, sans à-coup)
        val m = s.town.mood; val r = stage.rad
        if (r > 1e-3f) { hole[0] = stage.x; hole[1] = stage.z; hole[2] = r; hole[3] = 1f / r } else { hole[0] = 1e4f; hole[1] = 1e4f; hole[2] = 0f; hole[3] = 1f }
        for (i in 0..2) { val v = s.sim.rivals?.all?.getOrNull(i); val a = i * 4; val q = (v?.open ?: 0f) * stage.foes; if (v != null && q > 1e-3f) { foes[a] = v.x; foes[a + 1] = v.z; foes[a + 2] = q; foes[a + 3] = 1f / q } else { foes[a] = 1e4f; foes[a + 1] = 1e4f; foes[a + 2] = 0f; foes[a + 3] = 1f } }
        hex(m.sun, cSun, m.sunK); hex(m.sky, cSky, m.skyK); hex(m.gnd, cGnd, 0.62f); hex(m.zenith, cZen); hex(m.horizon, cHor)
        // ---- caméra
        val e = stage.eye; val l = stage.look; val dist = sqrt((l[0] - e[0]) * (l[0] - e[0]) + (l[1] - e[1]) * (l[1] - e[1]) + (l[2] - e[2]) * (l[2] - e[2])).coerceAtLeast(1e-3f)
        Matrix.perspectiveM(proj, 0, stage.fov, viewW.toFloat() / viewH, dist * 0.08f, max(420f, dist * 6f)); Matrix.setLookAtM(view, 0, e[0], e[1], e[2], l[0], l[1], l[2], 0f, 1f, 0f); Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        for (i in 0..2) for (j in 0..3) { planes[i * 8 + j] = vp[j * 4 + 3] + vp[j * 4 + i]; planes[i * 8 + 4 + j] = vp[j * 4 + 3] - vp[j * 4 + i] }
        for (i in 0..5) { val n = 1f / sqrt(planes[i * 4] * planes[i * 4] + planes[i * 4 + 1] * planes[i * 4 + 1] + planes[i * 4 + 2] * planes[i * 4 + 2]); for (j in 0..3) planes[i * 4 + j] *= n }
        val bw = vp[3] * stage.x + vp[11] * stage.z + vp[15]
        if (bw > 0f) { stage.holeSX = ((vp[0] * stage.x + vp[8] * stage.z + vp[12]) / bw * 0.5f + 0.5f) * viewW; stage.holeSY = (0.5f - (vp[1] * stage.x + vp[9] * stage.z + vp[13]) / bw * 0.5f) * viewH }
        // ---- ombres : un carré autour de ce qu'on voit
        val ld = m.sunDir; val span = min(80f, 1.12f.pow(kotlin.math.ceil(ln(stage.span) / ln(1.12f)))); val rn = 1f / sqrt(ld[2] * ld[2] + ld[0] * ld[0]); rx[0] = ld[2] * rn; rx[2] = -ld[0] * rn
        val ux = ld[1] * rx[2]; val uy = ld[2] * rx[0] - ld[0] * rx[2]; val uz = -ld[1] * rx[0]; val fx = stage.spanX; val fz = stage.spanZ; val texel = 2f * span / shSize
        val ca = floor((fx * rx[0] + fz * rx[2]) / texel) * texel; val cb = floor((fx * ux + fz * uz) / texel) * texel; val cd = fx * ld[0] + fz * ld[2]; val zr = span * 1.5f + 34f
        sh[0] = rx[0] / span; sh[4] = 0f; sh[8] = rx[2] / span; sh[12] = -ca / span; sh[1] = ux / span; sh[5] = uy / span; sh[9] = uz / span; sh[13] = -cb / span
        sh[2] = -ld[0] / zr; sh[6] = -ld[1] / zr; sh[10] = -ld[2] / zr; sh[14] = cd / zr; sh[3] = 0f; sh[7] = 0f; sh[11] = 0f; sh[15] = 1f; shBias = texel * 2.3f
        gather(s, r, span, dist)
        instBuf.position(0); instBuf.put(inst, 0, nVis * INST).position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, max(1, nVis) * INST * 4, instBuf, GLES30.GL_STREAM_DRAW)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glDepthMask(true); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(GLES30.GL_BACK); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glColorMask(true, true, true, true)
        for (i in 0..7) GLES30.glEnableVertexAttribArray(i); for (i in 4..7) GLES30.glVertexAttribDivisor(i, 1)
        // 1) ombres
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboShadow); GLES30.glViewport(0, 0, shSize, shSize); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(2f, 4f)
        pSh.use(); pSh.m4("uSh", sh); objects(true)
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        // 2) scène
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, if (fboMs != 0) fboMs else fboScene); GLES30.glViewport(0, 0, fbW, fbH); GLES30.glClearColor(cHor[0], cHor[1], cHor[2], 0f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texShadow); GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texNoise); GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        lights(pObj, m); objects(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE); drawPits(s, m); drawGround(s, m); drawSky(m)
        // taches au sol, particules : le canal de netteté n'est pas touché
        GLES30.glColorMask(true, true, true, false); GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA); GLES30.glDepthMask(false)
        for (i in 4..6) GLES30.glEnableVertexAttribArray(i); for (i in 1..3) GLES30.glDisableVertexAttribArray(i); GLES30.glDisableVertexAttribArray(7)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        pSpot.use(); pSpot.m4("uVP", vp); pSpot.f4("uHole", hole[0], hole[1], hole[2], hole[3]); foes(pSpot, true); quads(spots, 0, nDark)
        pFx.use(); pFx.m4("uVP", vp); pFx.f3("uRight", view[0], view[4], view[8]); pFx.f3("uUp", view[1], view[5], view[9]); quads(fxArr, 0, nFx); if (nWave > nFx) { pFx.f3("uRight", 1f, 0f, 0f); pFx.f3("uUp", 0f, 0f, -1f); quads(fxArr, nFx, nWave - nFx) }; GLES30.glDepthMask(true); if (nVeil > 0) { lights(pSee, m); pSee.f1("uSeeK", seeK); veils(pSee) }
        GLES30.glColorMask(true, true, true, true); GLES30.glDisable(GLES30.GL_BLEND)
        for (i in 4..7) { GLES30.glVertexAttribDivisor(i, 0); GLES30.glDisableVertexAttribArray(i) }
        if (fboMs != 0) {
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboMs); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fboScene); GLES30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST)
            GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, gone2, 0)
        } else GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, 1, gone1, 0)
        // 3) flou, halo, écran
        post(m.night, stage.white)
    }
    private val gone1 = intArrayOf(GLES30.GL_DEPTH_ATTACHMENT); private val gone2 = intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT)

    // ------------------------------------------------------------------ objets
    /** Choisit ce qui se voit, à quelle finesse, et range les exemplaires par sorte. */
    private fun gather(s: HoleScene, r: Float, span: Float, dist: Float) {
        nVis = 0; nDark = 0; nFx = 0; nVeil = 0; cnt.fill(0); top.fill(0f); val sim = s.sim; val o = sim.o; val e = stage.eye; val clock = stage.clock; val playing = stage.mode == HoleStage.Mode.PLAY; val hx = stage.x; val hz = stage.z; val rr0 = max(r, 0.2f)
        val px = 2f / tan(stage.fov * PI_F / 360f); val tiny = 0.0055f; val fine = NEAR[tier]; val lift = 0.0030f * dist; val back = stage.back
        // la ligne de vue vers le trou ; à la fin, vers le milieu de la scène
        val end = stage.mode == HoleStage.Mode.FINALE; val limit = rr0 * 1.1f; seeK = if (end) (1f - stage.t / 0.5f).coerceIn(0f, 1f) else 1f; if (!end) clear = FloatArray(0) else if (clear.size != o.n) clear = FloatArray(o.n) { 1f }
        val gx = (if (end) stage.look[0] else hx) - e[0]; val gy = (if (end) stage.look[1] else 0f) - e[1]; val gz = (if (end) stage.look[2] else hz) - e[2]; val al = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(1e-3f); val ball = stage.rad
        for (i in 0 until o.n) {
            val st = o.state[i]; if (st == BallObjects.GONE) continue
            val k = HoleKinds.ALL[o.kind[i]]; var sc = o.scale[i]; if (i < back.size) sc *= back[i]; if (sc <= 0f) continue
            val size = k.size * sc; var y = o.y[i]; val x = o.x[i]; val z = o.z[i]; val deco = st == BallObjects.DECO; val mode = sim.mode[i]
            val vx = e[0] - x; val vy = e[1] - y; val vz = e[2] - z; val d = sqrt(vx * vx + vy * vy + vz * vz); val scr = size / d * px
            if (scr < tiny) continue
            val fade = if (deco && size > 1f) 1f else ((scr - tiny) / tiny).coerceIn(0f, 1f); if (fade <= 0f) continue; sc *= fade
            // (une touffe d'herbe ne flotte pas au-dessus d'un rival)
            if (deco && size < 1f) { var bare = 1f; for (j in 0..2) { val a = j * 4; if (foes[a + 2] > 0f) { val ex = x - foes[a]; val ez = z - foes[a + 1]; bare = min(bare, (sqrt(ex * ex + ez * ez) * foes[a + 3] - 1.05f) / 0.25f) } }; if (bare <= 0f) continue; sc *= min(1f, bare) }
            val rr = k.reach * sc; val vis = seen(x, y + k.h * sc * 0.5f, z, rr)
            if (!vis && (deco || mode == HoleSim.EATEN || (x - stage.spanX) * (x - stage.spanX) + (z - stage.spanZ) * (z - stage.spanZ) > (span + rr) * (span + rr) || k.h * sc < rr0 * 0.5f)) continue      // (hors champ, mais son ombre peut se voir)
            var flash = 0f; var wob = o.wob[i]; val q4 = i * 4; val flat = abs(sim.q[q4]) + abs(sim.q[q4 + 2]) > 0.01f
            if (mode == HoleSim.REST && y == 0f) {
                if (o.hop[i] > 0f && o.hop[i] < 1f) { y += sin(o.hop[i] * PI_F) * size * (if (k.h * sc > 4f) 0.35f else 0.85f); wob += 0.12f * sin(o.hop[i] * TWO_PI) }
                // palier de taille : une vague part du trou et fait sauter tout ce qu'elle croise
                if (playing && stage.grown < 1.5f) { val u = 1f - abs(sqrt((x - hx) * (x - hx) + (z - hz) * (z - hz)) - stage.grown * r * 11f) / (r * 2.2f); if (u > 0f) { val h = u * u * (1f - stage.grown / 1.5f); y += min(size * 0.9f, r * 0.8f) * h; wob += 0.10f * h; flash = 0.14f * h } }
                if (playing && o.kind[i] == sim.quest) { val a = 0.5f + 0.5f * sin(clock * 5f + i); flash = 0.06f + 0.16f * a; y += size * 0.12f * a }
                if (playing && i == sim.hint) flash = 0.08f + 0.14f * (0.5f + 0.5f * sin(clock * 6f))
            }
            if (mode != HoleSim.REST || flat) { for (j in 0..3) tq[j] = sim.q[q4 + j] } else {
                val sy = sin(o.yaw[i] / 2f); val cy = cos(o.yaw[i] / 2f); val lx = sim.leanX[i]; val lz = sim.leanZ[i]
                if (lx == 0f && lz == 0f) { tq[0] = 0f; tq[1] = sy; tq[2] = 0f; tq[3] = cy } else { val n = 1f / sqrt(1f + (lx * lx + lz * lz) / 4f); mul(lz / 2f * n, 0f, -lx / 2f * n, n, 0f, sy, 0f, cy, tq) }
            }
            if (vis && scr > top[k.index]) top[k.index] = scr
            val lod = if (!vis) 2 else if (scr > fine || (scr > 0.022f && k.near.count < 3000)) 0 else if (scr > MINI) 1 else 2; var apart = 0f; val hy = k.h * sc
            if (vis && (end || !k.deco)) {
                // où il est sur la ligne de vue : [tc] de l'œil, [side] de côté
                val cx = -vx; val cy = hy * 0.5f - vy; val cz = -vz; val tc = (cx * gx + cy * gy + cz * gz) / al; val side = sqrt(max(0f, cx * cx + cy * cy + cz * cz - tc * tc)); var a = 1f
                if (end) {
                    // la fin : ce qui se dresse entre l'œil et la scène s'efface tout à fait
                    val out = i != sim.finalIndex && mode == HoleSim.REST && !flat && hy > 1.2f && tc < al * (if (clear[i] < 0.5f) 0.76f else 0.73f)
                    clear[i] = (clear[i] + (if (out) -step else step) / 0.45f).coerceIn(0f, 1f); a = clear[i]; a *= a * (3f - 2f * a); if (a < 0.01f) continue
                }
                // (ce qui bascule ou se mange reste toujours plein)
                val hides = !k.deco && seeK > 0f && hy > limit && mode == HoleSim.REST && !flat && sim.fit(i) >= rr0 && (tc - rr < al * 0.88f || (tc - rr < al - 0.4f * ball && side - rr < 3.2f * ball))
                if ((hides || a < 1f) && veil(k.index, lod, x, y, z, sc, tq, o.tint[i], wob, flash, a, tc)) apart = -1f
            }
            put(k.index, lod, x, y, z, sc, tq, o.tint[i], wob, flash, more = apart)
            if (deco || mode == HoleSim.EATEN || flat) continue
            // ombre de contact, douce, sous chaque objet
            if (vis && scr > 0.012f && nDark < 990) { val a = nDark * INST; val g = if (k.boxy) 1.36f else 1.22f; val up = y / (size + 1e-3f); val al = (0.46f - 0.4f * up) * fade; if (al < 0.03f) continue
                spots[a] = x; spots[a + 1] = lift; spots[a + 2] = z; spots[a + 3] = 1f; spots[a + 4] = k.hx * sc * g; spots[a + 5] = k.hz * sc * g; spots[a + 6] = cos(o.yaw[i]); spots[a + 7] = sin(o.yaw[i]); spots[a + 8] = 0f; spots[a + 9] = 0f; spots[a + 10] = 0f; spots[a + 11] = al; nDark++ }
        }
        // le monument appelle : une colonne de lumière
        if (playing && sim.beacon && sim.finalIndex >= 0 && sim.world(sim.finalIndex)) { val i = sim.finalIndex; for (j in 0..1) { val f = nFx * INST; fxArr[f] = sim.midX(i); fxArr[f + 1] = 18f; fxArr[f + 2] = sim.midZ(i); fxArr[f + 3] = 34f; fxArr[f + 4] = 5f; fxArr[f + 5] = 0f; fxArr[f + 6] = 0.10f + 0.10f * j; fxArr[f + 7] = 0f; stage.fx.color(fxArr, f + 8, 0xFFD65A, 0.36f + 0.12f * sin(clock * 4f)); nFx++ } }
        nFx = stage.fx.fill(fxArr, nFx, BallFx.N + 10); nWave = stage.waves.fill(fxArr, nFx, BallFx.N + 50)
        pack()
    }

    override fun model(k: Int, l: Int) = if (l == 0 && top[k] > CLOSE[tier]) close[k] ?: near[k]!! else super.model(k, l)

    /** [shadow] : silhouettes légères. */
    private fun objects(shadow: Boolean) {
        for (k in HoleKinds.ALL) {
            val b = k.index * 3; val all = cnt[b] + cnt[b + 1] + cnt[b + 2]; if (all == 0) continue
            if (shadow) { if (k.id == "cloud") continue; val g = (if (tier >= 2 && top[k.index] > 0.13f) far else mini)[k.index]!!; attribs(g, start[b]); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0, all); continue }
            for (l in 0..2) { val n = cnt[b + l]; if (n == 0) continue; val g = model(k.index, l); attribs(g, start[b + l]); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0, n) }
        }
    }

    // ------------------------------------------------------------------ le trou, le sol, le ciel
    /** Le trou de l'enfant, puis les rivaux qui se voient ; les pierres d'un rival avalé s'arrachent et tournent jusque dans le trou de l'enfant, dont le bord prend un moment sa couleur. */
    private fun drawPits(s: HoleScene, m: BallMood) {
        val g = pit ?: return; val p = pPit; lights(p, m); foes(p, false); p.f3("uTurf", hex(m.grass1, c0)); p.f4("uTear", 0f, 0f, 1f, -1f); p.f2("uJig", 0f, 0f); p.f1("uLit", 0f)
        for (i in 3..7) GLES30.glDisableVertexAttribArray(i); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 32, 0); GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 32, 12); GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, 32, 24)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo)
        if (hole[2] > 0f) { hex(m.ball0, c0); val dye = stage.dye; if (dye > 0.01f) { hex(HoleStage.RIMS[stage.dyeSlot % 3], cRim); for (i in 0..2) c0[i] += (cRim[i] - c0[i]) * dye }; p.f3("uStone", c0); p.f1("uLit", 0.30f * dye * dye); p.f4("uAt", hole[0], 0f, hole[1], hole[2]); GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0) }
        val all = s.sim.rivals?.all ?: return
        for (v in all) {
            val a = v.slot * 4; val q = foes[a + 2]; hex(HoleStage.RIMS[v.slot], c0)
            if (v.out && v.since < Rival.TEAR && hole[2] > 0f) {
                p.f3("uStone", c0); p.f4("uHole", hole[0], hole[1], hole[2], hole[3]); p.f4("uAt", v.x, 0f, v.z, v.rv); p.f4("uTear", hole[0], hole[1], hole[2], v.since / Rival.TEAR); p.f2("uJig", 0f, 0f); p.f1("uLit", 0.22f)
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, RIM, GLES30.GL_UNSIGNED_SHORT, 0); p.f4("uTear", 0f, 0f, 1f, -1f)
            }
            if (q <= 0f || !seen(v.x, 0f, v.z, 1.3f * q)) continue
            // à avaler : ses pierres sautillent et virent à l'or, puis reviennent à leur couleur
            val lure = v.prey && !v.out && stage.mode == HoleStage.Mode.PLAY; val b = if (lure) 0.5f + 0.5f * sin(stage.clock * 8f) else 0f; hex(0xFFD98A, cRim); for (i in 0..2) c0[i] += (cRim[i] - c0[i]) * 0.95f * b
            p.f3("uStone", c0); p.f4("uHole", v.x, v.z, q, foes[a + 3]); p.f4("uAt", v.x, 0f, v.z, q); p.f2("uJig", if (lure) 0.17f else 0f, stage.clock * 13f); p.f1("uLit", 0.34f * b)
            if (v.out) GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count - RIM, GLES30.GL_UNSIGNED_SHORT, RIM * 2) else GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0)
        }
    }
    private val cRim = FloatArray(3)
    private fun drawGround(s: HoleScene, m: BallMood) {
        val g = ground ?: return; val p = pGround; lights(p, m); val playing = stage.mode == HoleStage.Mode.PLAY && !s.sim.beacon
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texMap); p.i1("uMap", 0); p.f1("uSpan", s.span); p.f1("uTime", stage.clock); p.f4("uRing", s.sim.fill.coerceIn(0f, 1f), if (playing) min(1f, stage.t * 2f) else 0f, 0f, 0f)
        p.f3("uG0", hex(m.grass0, c0)); p.f3("uG1", hex(m.grass1, c0)); p.f3("uP0", hex(m.pave0, c0)); p.f3("uP1", hex(m.pave1, c0)); p.f3("uRd", hex(m.road, c0)); p.f3("uMk", hex(m.mark, c0)); p.f3("uCb", hex(m.curb, c0)); p.f3("uS0", hex(m.spot0, c0)); p.f3("uS1", hex(m.spot1, c0)); p.f3("uHill", hex(m.hill, c0)); p.f3("uFour", hex(m.ball1, c0)); p.f2("uKind", s.town.ground.toFloat(), s.town.radius)
        for (i in 2..7) GLES30.glDisableVertexAttribArray(i); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0); GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0)
    }
    private fun drawSky(m: BallMood) {
        val p = pSky; p.use(); for (i in 1..7) GLES30.glDisableVertexAttribArray(i); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        val t = tan(stage.fov * PI_F / 360f); p.f3("uFw", -view[2], -view[6], -view[10]); p.f3("uRt", view[0], view[4], view[8]); p.f3("uUp", view[1], view[5], view[9]); p.f2("uTan", t * viewW / viewH, t)
        p.f3("uSun", m.sunDir); p.f3("uZen", cZen); p.f3("uHor", cHor); p.f3("uGlow", hex(m.glow, c0)); p.f1("uSpace", 0f); p.f1("uNight", m.night); p.f1("uTime", stage.clock); p.f1("uBlur", 0.3f)
        GLES30.glDepthRangef(1f, 1f); GLES30.glDepthMask(false); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4); GLES30.glDepthMask(true); GLES30.glDepthRangef(0f, 1f)
    }
}
