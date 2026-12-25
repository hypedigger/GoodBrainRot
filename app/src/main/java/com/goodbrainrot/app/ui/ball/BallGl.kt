package com.goodbrainrot.app.ui.ball

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.goodbrainrot.app.ui.PacedGlView
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// La boule qui ramasse tout — rendu OpenGL ES 3.0.
//
// Une image : 1) les ombres (carte centrée sur la boule, à son échelle) ; 2) la scène, anticrénelée : un seul tracé par sorte
// d'objet, quel que soit le nombre d'exemplaires (instances), la boule, le sol, les taches au sol, le ciel, les
// particules ; 3) flou de profondeur, halo et netteté finale. La qualité s'adapte au temps de calcul mesuré.
// Aucune allocation par image.
// ===========================================================================
internal class BallGlView(ctx: Context, val renderer: ToyRenderer) : PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        setPreserveEGLContextOnPause(true)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
}

internal class BallRenderer(private val stage: BallStage) : ToyRenderer(TAG) {
    companion object {
        const val TAG = "BallGl"
        /** Modèles et matière du sol calculés (hors du fil de rendu). */
        @Volatile private var warm = false
        /** Prépare les modèles pendant que l'écran s'ouvre. */
        fun prewarm() { Thread({ BallKinds.build(); noise.capacity(); warm = true }, "ball-prewarm").apply { priority = Thread.NORM_PRIORITY - 1 }.start() }
    }

    private lateinit var pObj: Prog; private lateinit var pSee: Prog; private lateinit var pSh: Prog; private lateinit var pBall: Prog; private lateinit var pGround: Prog
    private lateinit var pSpot: Prog; private lateinit var pFx: Prog; private lateinit var pSky: Prog
    private val spots = FloatArray(1300 * INST); private var nDark = 0; private var nGlow = 0; private val fxArr = FloatArray((BallFx.N + 140) * INST); private var nFx = 0
    private val sh = FloatArray(16); private val tq = FloatArray(4); private val tv = FloatArray(3)
    override val busy get() = stage.scene != null

    // ------------------------------------------------------------------ création
    override fun prepare() {
        loader.clear(); swap.clear()
        loader.add { pSky = link(BallShaders.QUAD_VS, BallShaders.skyFs()) }
        for (s in lit(tier >= 1)) loader.add(s)
        for (s in listOf<() -> Unit>(
            { pSh = link(BallShaders.shadowVs(), BallShaders.EMPTY_FS) }, { pSpot = link(BallShaders.spotVs(), BallShaders.spotFs()) }, { pFx = link(BallShaders.fxVs(), BallShaders.fxFs()) }
        ) + lastPrograms()) loader.add(s)
    }
    /** Les quatre programmes éclairés, avec ou sans ombres douces. */
    private fun lit(soft: Boolean): List<() -> Unit> = listOf(
        { pObj = link(BallShaders.objVs(), BallShaders.objFs(soft, false)) }, { pSee = link(BallShaders.objVs(), BallShaders.objFs(soft, true)) },
        { pBall = link(BallShaders.ballVs(), BallShaders.ballFs(soft)) }, { pGround = link(BallShaders.groundVs(), BallShaders.groundFs(soft)) }
    )
    /** Change les ombres sans arrêter le jeu : un programme par image. */
    override fun soften(soft: Boolean) {
        swap.clear(); val old = listOf(pObj, pSee, pBall, pGround); swap += lit(soft)
        swap += { for (p in old) if (p !== pObj && p !== pSee && p !== pBall && p !== pGround) GLES30.glDeleteProgram(p.id) }
    }
    override fun load(): Boolean {
        if (loader.step()) return true
        if (near.isNotEmpty()) return false
        if (!warm) return true
        // les modèles calculés : la matière du sol, puis les objets par petits paquets
        upload(BallKinds.ALL)
        return true
    }

    // ------------------------------------------------------------------ une image
    private val c0 = FloatArray(3); private val cSun = FloatArray(3); private val cSky = FloatArray(3); private val cGnd = FloatArray(3); private val cZen = FloatArray(3); private val cHor = FloatArray(3); private val cBall = FloatArray(3)

    private fun lights(p: Prog, m: BallMood, r: Float, focus: Float) {
        p.use(); val a = stage.at
        p.f3("uSun", m.sunDir); p.f3("uSunC", cSun); p.f3("uSky", cSky); p.f3("uGnd", cGnd); p.f3("uZen", cZen); p.f3("uHor", cHor); p.f3("uEye", stage.eye)
        p.f4("uBall", a[0], a[1], a[2], if (stage.showBall) r else 0f); p.f3("uBallC", cBall); p.f4("uFog", cHor[0], cHor[1], cHor[2], if (m.night > 0.5f) 150f else 175f)
        // la boule minuscule du début garde une grande zone nette : on voit ce qu'on peut attraper
        val macro = 1f / (1f + max(r, 2.2f) * 0.35f); val s = (1f - (r - 0.3f) / 1.9f).coerceIn(0f, 1f)
        p.f4("uFocus", focus, 1.35f + 1.05f * s, (0.55f + 0.35f * macro) * (1f - 0.25f * s) * stage.focusK, 0.50f - 0.18f * s); p.f2("uLook", 1f, m.expo); p.f1("uSpace", stage.space)
        p.f4("uShP", 1f / shSize, 0f, 0f, 0f); p.i1("uShT", 3); p.m4("uSh", sh); p.f1("uBias", shBias); p.m4("uVP", vp); p.f1("uNight", m.night)
    }
    private var shBias = 0.01f

    override fun frame(dt: Float) {
        stage.w = viewW.toFloat(); stage.h = viewH.toFloat()
        stage.adopt(); stage.step(dt)
        photos(BallKinds, pObj)
        val s = stage.scene; if (s == null) { blank(); return }
        if (groundOf !== s) uploadGround(s)
        val m = s.town.mood; val r = stage.rad
        hex(m.sun, cSun, m.sunK * (1f - 0.25f * stage.space)); hex(m.sky, cSky, m.skyK); hex(m.gnd, cGnd, 0.62f); hex(m.zenith, cZen); hex(m.horizon, cHor); hex(m.ball0, cBall)
        if (stage.space > 0f) { val k = stage.space; for (i in 0..2) { cHor[i] = cHor[i] * (1f - k) + k * floatArrayOf(0.10f, 0.07f, 0.24f)[i]; cZen[i] = cZen[i] * (1f - k) + k * 0.05f; cGnd[i] *= 1f - 0.6f * k; cSun[i] = cSun[i] * (1f - k) + k * 2.5f } }
        // ---- caméra
        val e = stage.eye; val l = stage.look; val dist = sqrt((l[0] - e[0]) * (l[0] - e[0]) + (l[1] - e[1]) * (l[1] - e[1]) + (l[2] - e[2]) * (l[2] - e[2])).coerceAtLeast(1e-3f)
        Matrix.perspectiveM(proj, 0, stage.fov, viewW.toFloat() / viewH, dist * 0.06f, max(420f, dist * 6f)); Matrix.setLookAtM(view, 0, e[0], e[1], e[2], l[0], l[1], l[2], 0f, 1f, 0f); Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        for (i in 0..2) for (j in 0..3) { planes[i * 8 + j] = vp[j * 4 + 3] + vp[j * 4 + i]; planes[i * 8 + 4 + j] = vp[j * 4 + 3] - vp[j * 4 + i] }
        for (i in 0..5) { val n = 1f / sqrt(planes[i * 4] * planes[i * 4] + planes[i * 4 + 1] * planes[i * 4 + 1] + planes[i * 4 + 2] * planes[i * 4 + 2]); for (j in 0..3) planes[i * 4 + j] *= n }
        val b = stage.at; val bw = vp[3] * b[0] + vp[7] * b[1] + vp[11] * b[2] + vp[15]
        if (bw > 0f) { stage.ballSX = ((vp[0] * b[0] + vp[4] * b[1] + vp[8] * b[2] + vp[12]) / bw * 0.5f + 0.5f) * viewW; stage.ballSY = (0.5f - (vp[1] * b[0] + vp[5] * b[1] + vp[9] * b[2] + vp[13]) / bw * 0.5f) * viewH }
        // ---- ombres : un carré autour de la boule, à son échelle
        val ld = m.sunDir; val span0 = if (stage.mode == BallStage.Mode.INTRO) max(r * 14f, dist * 1.5f) else r * (if (stage.mode == BallStage.Mode.SHOW) 17f else 14f)
        val span = min(80f, 1.12f.pow(kotlin.math.ceil(ln(span0) / ln(1.12f)))); val rx = floatArrayOf(ld[2], 0f, -ld[0]).also { val n = 1f / sqrt(it[0] * it[0] + it[2] * it[2]); it[0] *= n; it[2] *= n }
        val ux = ld[1] * rx[2]; val uy = ld[2] * rx[0] - ld[0] * rx[2]; val uz = -ld[1] * rx[0]
        val inFx = if (stage.mode == BallStage.Mode.INTRO) l[0] else b[0] + (l[0] - e[0]) / dist * r * 3f; val inFz = if (stage.mode == BallStage.Mode.INTRO) l[2] else b[2] + (l[2] - e[2]) / dist * r * 3f; val texel = 2f * span / shSize; val cyy = if (stage.showTown) 0f else b[1]
        val ca = kotlin.math.floor((inFx * rx[0] + inFz * rx[2]) / texel) * texel; val cb = kotlin.math.floor((inFx * ux + cyy * uy + inFz * uz) / texel) * texel; val cd = inFx * ld[0] + cyy * ld[1] + inFz * ld[2]; val zr = span * 1.5f + 34f
        sh[0] = rx[0] / span; sh[4] = 0f; sh[8] = rx[2] / span; sh[12] = -ca / span; sh[1] = ux / span; sh[5] = uy / span; sh[9] = uz / span; sh[13] = -cb / span
        sh[2] = -ld[0] / zr; sh[6] = -ld[1] / zr; sh[10] = -ld[2] / zr; sh[14] = cd / zr; sh[3] = 0f; sh[7] = 0f; sh[11] = 0f; sh[15] = 1f; shBias = texel * 1.6f
        gather(s, r, span)
        instBuf.position(0); instBuf.put(inst, 0, nVis * INST).position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, instVbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, max(1, nVis) * INST * 4, instBuf, GLES30.GL_STREAM_DRAW)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glDepthMask(true); GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(GLES30.GL_BACK); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glColorMask(true, true, true, true)
        for (i in 0..7) GLES30.glEnableVertexAttribArray(i); for (i in 4..7) GLES30.glVertexAttribDivisor(i, 1)
        // 1) ombres
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboShadow); GLES30.glViewport(0, 0, shSize, shSize); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(1.6f, 3f)
        pSh.use(); pSh.m4("uSh", sh); objects(true); if (stage.showBall) ballShadow(r)
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        // 2) scène
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, if (fboMs != 0) fboMs else fboScene); GLES30.glViewport(0, 0, fbW, fbH); GLES30.glClearColor(cHor[0], cHor[1], cHor[2], 0f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texShadow); GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texNoise); GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        val focus = sqrt((b[0] - e[0]) * (b[0] - e[0]) + (b[1] - e[1]) * (b[1] - e[1]) + (b[2] - e[2]) * (b[2] - e[2])).let { if (stage.mode == BallStage.Mode.INTRO) dist else it }
        lights(pBall, m, r, focus); drawBalls(m, r)
        lights(pObj, m, r, focus); objects(false)
        if (stage.showTown) { drawGround(s, m, r, focus) }
        drawSky(m, stage.space)
        // taches au sol, particules : le canal de netteté n'est pas touché
        GLES30.glColorMask(true, true, true, false); GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA); GLES30.glDepthMask(false); GLES30.glDisable(GLES30.GL_CULL_FACE)
        for (i in 1..3) GLES30.glDisableVertexAttribArray(i); GLES30.glDisableVertexAttribArray(7)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        if (stage.showTown) { pSpot.use(); pSpot.m4("uVP", vp); pSpot.f1("uAdd", 0f); quads(spots, 0, nDark); if (nGlow > 0) { pSpot.f1("uAdd", 1f); quads(spots, nDark, nGlow) } }
        pFx.use(); pFx.m4("uVP", vp); pFx.f3("uRight", view[0], view[4], view[8]); pFx.f3("uUp", view[1], view[5], view[9]); quads(fxArr, 0, nFx)
        GLES30.glDepthMask(true); if (nVeil > 0) { lights(pSee, m, r, focus); veils(pSee) }
        GLES30.glColorMask(true, true, true, true); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDepthMask(true)
        for (i in 4..7) { GLES30.glVertexAttribDivisor(i, 0); GLES30.glDisableVertexAttribArray(i) }
        if (fboMs != 0) {
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboMs); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fboScene); GLES30.glBlitFramebuffer(0, 0, fbW, fbH, 0, 0, fbW, fbH, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST)
            GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT), 0)
        } else GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, 1, intArrayOf(GLES30.GL_DEPTH_ATTACHMENT), 0)
        // 3) flou, halo, écran
        post(m.night, stage.white)
    }

    // ------------------------------------------------------------------ objets
    /** Choisit ce qui se voit, à quelle finesse, et range les exemplaires par sorte. */
    private fun gather(s: BallScene, r: Float, span: Float) {
        nVis = 0; nDark = 0; nGlow = 0; nFx = 0; nVeil = 0; cnt.fill(0); val sim = s.sim; val o = sim.o; val m = s.town.mood; val e = stage.eye; val at = stage.at; val bq = stage.q; val clock = stage.clock; val playing = stage.mode == BallStage.Mode.PLAY
        val px = 2f / tan(stage.fov * PI_F / 360f); val tiny = 0.0055f; val fine = NEAR[tier]
        val spotLift = 0.0035f * sqrt((at[0] - e[0]) * (at[0] - e[0]) + (at[1] - e[1]) * (at[1] - e[1]) + (at[2] - e[2]) * (at[2] - e[2]))
        // la ligne de vue vers la boule : ce qui la cache se dessine à part, transparent
        val gx = at[0] - e[0]; val gy = at[1] - e[1]; val gz = at[2] - e[2]; val al = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(1e-3f); val limit = r * 1.6f
        for (i in 0 until o.n) {
            val st = o.state[i]; if (st == BallObjects.GONE) continue
            val k = BallKinds.ALL[o.kind[i]]; var sc = o.scale[i]; val size = k.size * sc
            if (st == BallObjects.STUCK) {
                if (!stage.showBall && stage.burst < 0f) continue
                val rel = size / r; val fade = ((rel - 0.022f) / 0.02f).coerceIn(0f, 1f); if (fade <= 0f) continue; sc *= 1f - stage.tidy * ((rel - 0.18f) / 0.35f).coerceIn(0f, 1f)
                val t = o.t[i]; val q4 = i * 4
                rot(bq, o.dx[i], o.dy[i], o.dz[i], tv); val sq = if (o.off[i] > 0f) 0f else stage.squash
                var ox = tv[0] * (r + o.off[i]); var oy = tv[1] * (r + o.off[i]) * (1f + sq); var oz = tv[2] * (r + o.off[i]); val dx = tv[0]; val dy = tv[1]; val dz = tv[2]
                mul(bq[0], bq[1], bq[2], bq[3], o.q[q4], o.q[q4 + 1], o.q[q4 + 2], o.q[q4 + 3], tq); var wob = 0f
                if (stage.burst >= 0f) {
                    // le bouquet : tout s'envole, tournoie et retombe en douceur
                    val u = stage.burst; val v = r * (3.2f + 3.4f * ((i * 37) % 100) / 100f); val go = v * (1f - kotlin.math.exp(-1.6f * u)); ox = dx * (r * 0.5f + go); oy = dy * (r * 0.5f + go) + r * 1.2f * u - r * 0.62f * u * u; oz = dz * (r * 0.5f + go)
                    val a = u * (2f + (i % 5)) * 0.5f; mul(dz * sin(a), 0f, -dx * sin(a), cos(a), tq[0], tq[1], tq[2], tq[3], tq); val n = 1f / sqrt(tq[0] * tq[0] + tq[1] * tq[1] + tq[2] * tq[2] + tq[3] * tq[3]); for (j in 0..3) tq[j] *= n
                    sc *= (1f - (u - 3.4f) / 1.2f).coerceIn(0f, 1f); if (sc <= 0f) continue
                } else if (t < 1f) {
                    val a = 1f - (1f - t) * (1f - t) * (1f - t); rot(bq, o.sx[i], o.sy[i], o.sz[i], tv); ox = tv[0] + (ox - tv[0]) * a; oy = tv[1] + (oy - tv[1]) * a; oz = tv[2] + (oz - tv[2]) * a
                    mul(bq[0], bq[1], bq[2], bq[3], o.sq[q4], o.sq[q4 + 1], o.sq[q4 + 2], o.sq[q4 + 3], q2); val dot = tq[0] * q2[0] + tq[1] * q2[1] + tq[2] * q2[2] + tq[3] * q2[3]; val g = if (dot < 0f) -1f else 1f
                    var n = 0f; for (j in 0..3) { tq[j] = q2[j] * g * (1f - a) + tq[j] * a; n += tq[j] * tq[j] }; n = 1f / sqrt(n); for (j in 0..3) tq[j] *= n
                    sc *= 1f + 0.30f * sin(t * PI_F) * (1f - t); wob = -0.22f * sin(t * 9f) * (1f - t)
                }
                val x = at[0] + ox; val y = at[1] + oy; val z = at[2] + oz; val vx = e[0] - x; val vy = e[1] - y; val vz = e[2] - z; val d = sqrt(vx * vx + vy * vy + vz * vz)
                if (stage.burst < 0f && (vx * dx + vy * dy + vz * dz) / d < -0.30f - rel * 0.8f) continue             // (de l'autre côté de la boule)
                val rr = k.reach * sc; if (!seen(x, y, z, rr)) continue
                val scr = size / d * px; if (scr < tiny) continue
                put(k.index, if (scr > fine) 0 else if (scr > MINI) 1 else 2, x, y, z, sc * fade, tq, o.tint[i], wob, if (t < 0.5f) 0.35f * (1f - 2f * t) else 0f); continue
            }
            if (!stage.showTown) continue
            var y = o.y[i]; val x = o.x[i]; val z = o.z[i]; val deco = st == BallObjects.DECO
            val vx = e[0] - x; val vy = e[1] - y; val vz = e[2] - z; val d = sqrt(vx * vx + vy * vy + vz * vz); val scr = size / d * px
            if (scr < tiny) continue
            val fade = if (deco && size > 1f) 1f else ((size / r - 0.03f) / 0.025f).coerceIn(0f, 1f) * ((scr - tiny) / tiny).coerceIn(0f, 1f); if (fade <= 0f) continue; sc *= fade
            val rr = k.reach * sc; val vis = seen(x, y + k.h * sc * 0.5f, z, rr)
            if (!vis && (deco || (x - at[0]) * (x - at[0]) + (z - at[2]) * (z - at[2]) > (span + rr) * (span + rr) || k.h * sc < r * 0.5f)) continue   // (hors champ, mais son ombre peut se voir)
            var flash = 0f; var wob = o.wob[i]
            if (o.hop[i] > 0f && o.hop[i] < 1f) { y += sin(o.hop[i] * PI_F) * size * (if (k.h * sc > 4f) 0.35f else 0.85f); wob += 0.12f * sin(o.hop[i] * TWO_PI) }
            // palier de taille : une vague part de la boule et fait sauter tout ce qu'elle croise
            if (playing && stage.grown < 1.5f) { val u = 1f - abs(sqrt((x - at[0]) * (x - at[0]) + (z - at[2]) * (z - at[2])) - stage.grown * r * 15f) / (r * 2.4f); if (u > 0f) { val h = u * u * (1f - stage.grown / 1.5f); y += min(size * 0.9f, r * 0.8f) * h; wob += 0.10f * h; flash = 0.22f * h } }
            if (playing && o.kind[i] == sim.quest) { val a = 0.5f + 0.5f * sin(clock * 5f + i); flash = 0.10f + 0.22f * a; y += size * 0.12f * a }
            if (playing && (i == sim.hint || (sim.beacon && i == sim.finalIndex))) flash = 0.12f + 0.18f * (0.5f + 0.5f * sin(clock * 6f))
            tq[0] = 0f; tq[2] = 0f; tq[1] = sin(o.yaw[i] / 2f); tq[3] = cos(o.yaw[i] / 2f)
            val lod = if (!vis) 2 else if (scr > fine) 0 else if (scr > MINI) 1 else 2; var apart = 0f; val hy = k.h * sc
            if (vis && stage.showBall && !k.deco && hy > limit) {
                // où il est sur la ligne de vue : [tc] de l'œil, [side] de côté
                val cx = -vx; val cy = hy * 0.5f - vy; val cz = -vz; val tc = (cx * gx + cy * gy + cz * gz) / al; val side = sqrt(max(0f, cx * cx + cy * cy + cz * cz - tc * tc))
                if ((tc - rr < al * 0.62f || (tc - rr < al - 0.4f * r && side - rr < 1.9f * r)) && veil(k.index, lod, x, y, z, sc, tq, o.tint[i], wob, flash, 1f, tc)) apart = -1f
            }
            put(k.index, lod, x, y, z, sc, tq, o.tint[i], wob, flash, apart)
            if (deco) continue
            // ombre de contact, douce, sous chaque objet
            if (vis && scr > 0.012f && nDark < 900) { val a = nDark * INST; val c = cos(o.yaw[i]); val n = sin(o.yaw[i]); val g = if (k.boxy) 1.42f else 1.25f; val lift = (o.y[i] - y) / (size + 1e-3f)
                spots[a] = x; spots[a + 1] = spotLift; spots[a + 2] = z; spots[a + 3] = 1f; spots[a + 4] = k.hx * sc * g; spots[a + 5] = k.hz * sc * g; spots[a + 6] = c; spots[a + 7] = n; spots[a + 8] = 0.08f; spots[a + 9] = 0.05f; spots[a + 10] = 0.10f; spots[a + 11] = (0.50f + 0.4f * lift).coerceIn(0.1f, 0.5f) * fade; nDark++ }
        }
        // lumières de la nuit : une flaque au sol, une lueur en l'air
        if (m.night > 0f && stage.showTown) for (i in 0 until o.n) {
            if (o.state[i] != BallObjects.WORLD) continue; val k = BallKinds.ALL[o.kind[i]]; if (k.glow == 0 || k.size * o.scale[i] < 0.05f * r) continue
            val x = o.x[i]; val z = o.z[i]; val rr = k.glowR * o.scale[i]; if (!seen(x, 0f, z, rr) || nDark + nGlow >= 1290) continue
            val a = (nDark + nGlow) * INST; spots[a] = x; spots[a + 1] = spotLift; spots[a + 2] = z; spots[a + 3] = 1f; spots[a + 4] = rr; spots[a + 5] = rr; spots[a + 6] = 1f; spots[a + 7] = 0f; stage.fx.color(spots, a + 8, k.glow, 0.42f * m.night); nGlow++
            if (nFx < 120) { val f = nFx * INST; fxArr[f] = x; fxArr[f + 1] = k.glowY * o.scale[i]; fxArr[f + 2] = z; fxArr[f + 3] = rr * 0.42f; fxArr[f + 4] = 0f; fxArr[f + 5] = 0f; fxArr[f + 6] = 1f; fxArr[f + 7] = 0f; stage.fx.color(fxArr, f + 8, k.glow, 0.20f * m.night); nFx++ }
        }
        if (playing && sim.beacon && sim.finalIndex >= 0 && o.state[sim.finalIndex] == BallObjects.WORLD) { val i = sim.finalIndex; for (j in 0..1) { val f = nFx * INST; fxArr[f] = o.x[i]; fxArr[f + 1] = 18f; fxArr[f + 2] = o.z[i]; fxArr[f + 3] = 34f; fxArr[f + 4] = 5f; fxArr[f + 5] = 0f; fxArr[f + 6] = 0.10f + 0.10f * j; fxArr[f + 7] = 0f; stage.fx.color(fxArr, f + 8, 0xFFD65A, 0.45f + 0.15f * sin(clock * 4f)); nFx++ } }
        for (p in stage.props) if (p.s > 0f) put(p.kind.index, 0, p.p[0], p.p[1], p.p[2], p.s, p.q, p.tint, 0f, 0f)
        nFx = stage.fx.fill(fxArr, nFx, BallFx.N + 130)
        pack()
    }
    private val q2 = FloatArray(4)

    /** [shadow] : silhouettes légères. */
    private fun objects(shadow: Boolean) {
        for (k in BallKinds.ALL) {
            val b = k.index * 3; val all = cnt[b] + cnt[b + 1] + cnt[b + 2]; if (all == 0) continue
            if (shadow) { if (k.id == "cloud") continue; val g = mini[k.index]!!; attribs(g, start[b]); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0, all); continue }
            for (l in 0..2) { val n = cnt[b + l]; if (n == 0) continue; val g = model(k.index, l); attribs(g, start[b + l]); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0, n) }
        }
    }

    // ------------------------------------------------------------------ boule, sol, ciel
    private val sphere = BallKinds["sphere"].index
    private fun bindSphere(fine: Boolean): GpuMesh { val g = (if (fine) near else far)[sphere]!!; for (i in 1..7) GLES30.glDisableVertexAttribArray(i); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, BallMesh.STRIDE, 0); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo); return g }
    private fun unbindSphere() { for (i in 1..7) GLES30.glEnableVertexAttribArray(i) }

    private fun ballShadow(r: Float) {
        val g = bindSphere(true); val a = stage.at
        for (i in 0..stage.extras) { if (i == 0) GLES30.glVertexAttrib4f(4, a[0], a[1], a[2], r) else { val o = (i - 1) * 5; GLES30.glVertexAttrib4f(4, stage.extra[o], stage.extra[o + 1], stage.extra[o + 2], stage.extra[o + 3]) }; GLES30.glVertexAttrib4f(5, 0f, 0f, 0f, 1f); GLES30.glVertexAttrib4f(7, 0f, 0f, 0f, 0f); GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0) }
        unbindSphere()
    }
    private fun drawBalls(m: BallMood, r: Float) {
        if (!stage.showBall) return
        val g = bindSphere(true); val p = pBall; val a = stage.at; val q = stage.q
        p.f3("uC0", hex(m.ball0, c0)); p.f3("uC1", hex(m.ball1, c0)); p.i1("uTex", 1)
        p.f4("uQ", q[0], q[1], q[2], q[3]); p.f4("uAt", a[0], a[1], a[2], r); p.f1("uSquash", stage.squash); p.f2("uMorph", stage.planet, stage.snow); GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0)
        for (i in 0 until stage.extras) { val o = i * 5; val e = stage.extra; p.f4("uQ", 0f, 0.6f * i, 0f, 0.8f); p.f4("uAt", e[o], e[o + 1], e[o + 2], e[o + 3]); p.f1("uSquash", e[o + 4]); p.f2("uMorph", 0f, 2f); p.f4("uBall", e[o], e[o + 1] - e[o + 3] * 0.2f, e[o + 2], e[o + 3]); GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0) }
        unbindSphere()
    }

    private fun drawGround(s: BallScene, m: BallMood, r: Float, focus: Float) {
        val g = ground ?: return; val p = pGround; lights(p, m, r, focus)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texMap); p.i1("uMap", 0); p.i1("uTex", 1); p.f1("uSpan", s.span)
        p.f3("uG0", hex(m.grass0, c0)); p.f3("uG1", hex(m.grass1, c0)); p.f3("uP0", hex(m.pave0, c0)); p.f3("uP1", hex(m.pave1, c0)); p.f3("uRd", hex(m.road, c0)); p.f3("uMk", hex(m.mark, c0)); p.f3("uCb", hex(m.curb, c0)); p.f3("uS0", hex(m.spot0, c0)); p.f3("uS1", hex(m.spot1, c0)); p.f3("uHill", hex(m.hill, c0)); p.f2("uKind", m.sparkle, s.town.radius)
        for (i in 2..7) GLES30.glDisableVertexAttribArray(i); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0); GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo)
        GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_SHORT, 0); GLES30.glEnable(GLES30.GL_CULL_FACE); for (i in 2..7) GLES30.glEnableVertexAttribArray(i)
    }

    private fun drawSky(m: BallMood, space: Float) {
        val p = pSky; p.use(); for (i in 1..7) GLES30.glDisableVertexAttribArray(i); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quad); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        val tv1 = tan(stage.fov * PI_F / 360f); p.f3("uFw", -view[2], -view[6], -view[10]); p.f3("uRt", view[0], view[4], view[8]); p.f3("uUp", view[1], view[5], view[9]); p.f2("uTan", tv1 * viewW / viewH, tv1)
        p.f3("uSun", m.sunDir); p.f3("uZen", cZen); p.f3("uHor", cHor); p.f3("uGlow", hex(m.glow, c0)); p.f1("uSpace", space); p.f1("uNight", m.night); p.f1("uTime", stage.clock); p.f1("uBlur", 0.3f * (1f - space) * (1f - m.night))
        // le ciel se dessine derrière tout : à la profondeur du fond
        GLES30.glDepthRangef(1f, 1f); GLES30.glDepthMask(false); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4); GLES30.glDepthMask(true); GLES30.glDepthRangef(0f, 1f); for (i in 1..7) GLES30.glEnableVertexAttribArray(i)
    }
}
