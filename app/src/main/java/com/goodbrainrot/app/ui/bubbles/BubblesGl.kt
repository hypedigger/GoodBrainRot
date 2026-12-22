package com.goodbrainrot.app.ui.bubbles

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.util.Random
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ===========================================================================
// « Les bulles » — rendu OpenGL ES 2.0.
//
// Une image = 1) le décor du niveau dessiné à résolution réduite dans une texture (ou, au menu,
// le fond + les trois cartes-décors), 2) cette texture recopiée à l'écran, 3) toutes les bulles en
// un seul appel de dessin (tampon de sommets dynamique), 4) toutes les particules en un seul appel.
// Mélange en alpha pré-multiplié partout (ONE, ONE_MINUS_SRC_ALPHA). Aucune allocation par image.
// La bulle surprise ajoute au plus trois petits rectangles (couronne de perles, canard, rayons de fête),
// glissés entre les bulles ordinaires et son propre film pour que le canard soit bien « dedans ».
// ===========================================================================

internal class BubblesGlView(ctx: Context, val renderer: BubblesRenderer) : com.goodbrainrot.app.ui.PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)   // même configuration que les autres jeux GL de l'appli
        setPreserveEGLContextOnPause(true)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
}

internal class BubblesRenderer(private val world: BubblesWorld) : GLSurfaceView.Renderer {
    /** Shader refusé par le pilote ou texture de rendu impossible : l'écran bascule sur un dessin de secours. */
    @Volatile var failed = false
        private set

    private class SceneProg(val id: Int) {
        val aPos = GLES20.glGetAttribLocation(id, "aPos")
        val uInset = GLES20.glGetUniformLocation(id, "uInset")
        val uNoise = GLES20.glGetUniformLocation(id, "uNoise")
        val uTime = GLES20.glGetUniformLocation(id, "uTime")
        val uSize = GLES20.glGetUniformLocation(id, "uSize")
        val uCard = GLES20.glGetUniformLocation(id, "uCard")
    }

    private companion object {
        const val TAG = "BubblesGl"
        const val EXT = 1.16f                       // marge du rectangle autour de la bulle (tremblement du contour)
        const val B_STRIDE = 16                     // floats par sommet de bulle
        const val P_STRIDE = 10                     // floats par sommet de particule
        const val MAX_BQ = BubblesWorld.MAX_BUBBLES + BubblesWorld.MAX_POPS + 1 + BubblesWorld.STAGE   // + la bulle surprise, + l'écran de fin
        const val MAX_PQ = BubblesWorld.MAX_PARTS + BubblesWorld.MAX_AMB + BubblesWorld.MAX_ORBS + 2   // + perles et onde du jackpot
        const val CARD_RADIUS_DP = 26f
        const val CARD_SHADOW_DP = 14f
    }

    private var viewW = 1; private var viewH = 1
    private var fbW = 1; private var fbH = 1; private var fbScale = 0.6f
    private var fbo = 0; private var fbTex = 0; private var noiseTex = 0
    private val scenes = arrayOfNulls<SceneProg>(4)
    private var blitProg = 0; private var blitPos = 0; private var blitTex = 0; private var blitNoise = 0; private var blitFx = 0
    private var bubProg = 0; private var bCenter = 0; private var bCorner = 0; private var bPar = 0; private var bFx = 0; private var bTap = 0
    private var bRes = 0; private var bBg = 0; private var bNoise = 0; private var bInvRes = 0; private var bTime = 0
    private var partProg = 0; private var pPos = 0; private var pQ = 0; private var pCol = 0; private var pKp = 0; private var pRes = 0
    private var quadVbo = 0; private var bubVbo = 0; private var partVbo = 0; private var ibo = 0
    // bulle surprise : couronne / rayons, et canard (même rectangle orienté pour les deux)
    private var crownProg = 0; private var cPos = 0; private var cRes = 0; private var cCtr = 0; private var cAx = 0; private var cCr = 0; private var cCt = 0
    private var duckProg = 0; private var dPos = 0; private var dRes = 0; private var dCtr = 0; private var dAx = 0; private var dDk = 0; private var dDa = 0
    private var decoOk = false
    private var lastNs = 0L
    private var slowT = 0f; private var frames = 0

    private val bubArr = FloatArray(MAX_BQ * 4 * B_STRIDE)
    private val partArr = FloatArray(MAX_PQ * 4 * P_STRIDE)
    private val bubBuf: FloatBuffer = ByteBuffer.allocateDirect(bubArr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val partBuf: FloatBuffer = ByteBuffer.allocateDirect(partArr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    // copie de l'état du monde, prise sous verrou une fois par image
    private var sMode = 0; private var sScene = 0; private var sTime = 0f
    private var sFlash = 0f; private var sUrgent = 0f; private var sDim = 0f; private var sJpDim = 0f
    private var sTrans = 1f; private var sTransCard = -1; private var sMenuFade = 0f
    private val sCards = FloatArray(12)
    private var sTreasure = false; private var sTx = 0f; private var sTy = 0f; private var sTr = 0f
    private var sThits = 0f; private var sTpulse = 0f; private var sTinvite = -1f
    private var sDuck = 0; private var sDx = 0f; private var sDy = 0f; private var sDs = 0f; private var sDrot = 0f; private var sDsq = 0f
    private var sDface = 1f; private var sDbeak = 0f; private var sDhappy = 0f; private var sDblink = 0f; private var sDwing = 0f
    private var sDalpha = 1f; private var sDrays = 0f
    private var nbBase = 0                       // nombre de bulles dessinées avant la bulle surprise
    private var nbStage = 0                      // ... et avant les bulles de l'écran de fin
    private var sStageRays = 0f; private var sSx = 0f; private var sSy = 0f; private var sSr = 0f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        fbo = 0; fbTex = 0; lastNs = 0L
        val srcs = arrayOf(BubblesShaders.LAGOON_FS, BubblesShaders.SUNSET_FS, BubblesShaders.AURORA_FS, BubblesShaders.MENU_FS)
        var ok = true
        for (i in 0 until 4) {
            val id = program(BubblesShaders.SCENE_VS, srcs[i])
            if (id == 0) { ok = false; scenes[i] = null } else scenes[i] = SceneProg(id)
        }
        blitProg = program(BubblesShaders.BLIT_VS, BubblesShaders.BLIT_FS)
        bubProg = program(BubblesShaders.BUBBLE_VS, BubblesShaders.BUBBLE_FS)
        partProg = program(BubblesShaders.PART_VS, BubblesShaders.PART_FS)
        if (!ok || blitProg == 0 || bubProg == 0 || partProg == 0) { failed = true; return }
        // la bulle surprise a ses deux shaders à elle ; si le pilote les refuse, le jeu continue simplement sans elle
        crownProg = program(BubblesShaders.DECO_VS, BubblesShaders.CROWN_FS)
        duckProg = program(BubblesShaders.DECO_VS, BubblesShaders.DUCK_FS)
        decoOk = crownProg != 0 && duckProg != 0
        world.noTreasure = !decoOk
        if (decoOk) {
            cPos = GLES20.glGetAttribLocation(crownProg, "aPos"); cRes = GLES20.glGetUniformLocation(crownProg, "uResD")
            cCtr = GLES20.glGetUniformLocation(crownProg, "uCtr"); cAx = GLES20.glGetUniformLocation(crownProg, "uAx")
            cCr = GLES20.glGetUniformLocation(crownProg, "uCr"); cCt = GLES20.glGetUniformLocation(crownProg, "uCt")
            dPos = GLES20.glGetAttribLocation(duckProg, "aPos"); dRes = GLES20.glGetUniformLocation(duckProg, "uResD")
            dCtr = GLES20.glGetUniformLocation(duckProg, "uCtr"); dAx = GLES20.glGetUniformLocation(duckProg, "uAx")
            dDk = GLES20.glGetUniformLocation(duckProg, "uDk"); dDa = GLES20.glGetUniformLocation(duckProg, "uDa")
        }

        blitPos = GLES20.glGetAttribLocation(blitProg, "aPos")
        blitTex = GLES20.glGetUniformLocation(blitProg, "uTex"); blitNoise = GLES20.glGetUniformLocation(blitProg, "uNoise")
        blitFx = GLES20.glGetUniformLocation(blitProg, "uFx")
        bCenter = GLES20.glGetAttribLocation(bubProg, "aCenter"); bCorner = GLES20.glGetAttribLocation(bubProg, "aCorner")
        bPar = GLES20.glGetAttribLocation(bubProg, "aPar"); bFx = GLES20.glGetAttribLocation(bubProg, "aFx"); bTap = GLES20.glGetAttribLocation(bubProg, "aTap")
        bRes = GLES20.glGetUniformLocation(bubProg, "uResV"); bBg = GLES20.glGetUniformLocation(bubProg, "uBg")
        bNoise = GLES20.glGetUniformLocation(bubProg, "uNoise"); bInvRes = GLES20.glGetUniformLocation(bubProg, "uInvRes")
        bTime = GLES20.glGetUniformLocation(bubProg, "uTimeF")
        pPos = GLES20.glGetAttribLocation(partProg, "aPosP"); pQ = GLES20.glGetAttribLocation(partProg, "aQ")
        pCol = GLES20.glGetAttribLocation(partProg, "aCol"); pKp = GLES20.glGetAttribLocation(partProg, "aKp")
        pRes = GLES20.glGetUniformLocation(partProg, "uResP")

        noiseTex = makeNoise()
        val ids = IntArray(4); GLES20.glGenBuffers(4, ids, 0)
        quadVbo = ids[0]; bubVbo = ids[1]; partVbo = ids[2]; ibo = ids[3]
        val quad = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val qb = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().put(quad).also { it.position(0) }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, 32, qb, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, bubVbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, bubArr.size * 4, null, GLES20.GL_DYNAMIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, partVbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, partArr.size * 4, null, GLES20.GL_DYNAMIC_DRAW)
        // indices communs : deux triangles par rectangle
        val nq = max(MAX_BQ, MAX_PQ)
        val sb: ShortBuffer = ByteBuffer.allocateDirect(nq * 6 * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        for (q in 0 until nq) {
            val v = q * 4
            sb.put(v.toShort()); sb.put((v + 1).toShort()); sb.put((v + 2).toShort())
            sb.put((v + 2).toShort()); sb.put((v + 1).toShort()); sb.put((v + 3).toShort())
        }
        sb.position(0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, nq * 12, sb, GLES20.GL_STATIC_DRAW)

        GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        failed = false
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewW = max(1, width); viewH = max(1, height)
        synchronized(world) { world.resize(viewW.toFloat(), viewH.toFloat()) }
        if (failed) return
        // décor à ~650 px de petit côté : bien assez pour des ciels et de l'eau, et 3 à 4 fois moins de pixels à calculer
        fbScale = (650f / min(viewW, viewH)).coerceIn(0.5f, 1f)
        slowT = 0f; frames = 0
        makeTarget()
    }

    /** (Re)crée la texture de rendu du décor à l'échelle [fbScale]. */
    private fun makeTarget() {
        fbW = max(2, (viewW * fbScale).roundToInt()); fbH = max(2, (viewH * fbScale).roundToInt())
        val ids = IntArray(1)
        if (fbTex != 0) { ids[0] = fbTex; GLES20.glDeleteTextures(1, ids, 0) }
        if (fbo != 0) { ids[0] = fbo; GLES20.glDeleteFramebuffers(1, ids, 0) }
        GLES20.glGenTextures(1, ids, 0); fbTex = ids[0]
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fbTex)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, fbW, fbH, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glGenFramebuffers(1, ids, 0); fbo = ids[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, fbTex, 0)
        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            android.util.Log.e(TAG, "framebuffer incomplete: $status")
            failed = true
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = com.goodbrainrot.app.ui.FramePacer.glTime()
        val rawDt = if (lastNs == 0L) 0f else (now - lastNs) / 1_000_000_000f
        val dt = rawDt.coerceIn(0f, 0.05f)
        lastNs = now
        if (failed) {
            synchronized(world) { world.update(dt) }
            GLES20.glClearColor(0.05f, 0.30f, 0.52f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            return
        }
        // téléphone à la peine (moins de ~45 images/s pendant plus de 2 s) : on calcule le décor plus petit
        // (pas en cadence calme : là, 30 images/s sont voulues)
        if (++frames > 30 && rawDt < 0.2f && !com.goodbrainrot.app.ui.FramePacer.calm) {
            slowT = if (rawDt > 0.022f) slowT + rawDt else max(0f, slowT - rawDt * 2f)
            if (slowT > 2f && fbScale > 0.34f) {
                fbScale = max(0.33f, fbScale * 0.75f); slowT = 0f; frames = 0
                makeTarget()
                if (failed) return
            }
        }
        var nb = 0; var np = 0
        synchronized(world) {
            world.update(dt)
            sMode = world.mode; sScene = world.scene; sTime = world.time
            sFlash = world.flash; sUrgent = world.urgentAmt; sDim = world.dim; sJpDim = world.jpDim
            sTrans = world.trans; sTransCard = world.transCard; sMenuFade = world.menuFade
            System.arraycopy(world.cards, 0, sCards, 0, 12)
            val tb = world.tb
            sTreasure = decoOk && world.tState != BubblesWorld.T_OFF && tb.active
            sTx = tb.x; sTy = tb.y; sTr = tb.drawR(); sThits = tb.hits.toFloat(); sTpulse = world.tSegPulse
            sTinvite = if (tb.hits == 0 && world.tState == BubblesWorld.T_HOVER) world.tInvite else -1f
            sDuck = if (decoOk) world.duck else BubblesWorld.DUCK_NONE
            sDx = world.duckX; sDy = world.duckY; sDs = world.duckS; sDrot = world.duckRot; sDsq = world.duckSq
            sDface = world.duckFace; sDbeak = world.duckBeak; sDhappy = world.duckHappy; sDblink = world.duckBlink
            sDwing = world.duckWing; sDalpha = world.duckAlpha; sDrays = world.duckRays
            sStageRays = world.stageRaysAmt; sSx = world.stX[0]; sSy = world.stY[0]; sSr = world.stageDrawR(0)
            nb = fillBubbles()
            np = fillParticles()
        }

        // ---- 1) décor dans la texture
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, noiseTex)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVbo)
        val opening = sMode != BubblesWorld.MODE_MENU && sTrans < 1f && sTransCard >= 0
        if (sMode == BubblesWorld.MODE_MENU || opening) {
            drawScene(3, 0f, 0f, viewW.toFloat(), viewH.toFloat(), 0f, 0f, 1f)
            val dp = world.dp
            val e = if (opening) ease(sTrans) else 0f
            for (i in 0 until 3) {
                val l = sCards[i * 4]; val t = sCards[i * 4 + 1]; val r = sCards[i * 4 + 2]; val b = sCards[i * 4 + 3]
                if (r - l <= 1f) continue
                if (opening && i != sTransCard) {
                    val a = 1f - min(1f, sTrans * 3f)
                    if (a > 0f) drawScene(i, l, t, r, b, CARD_RADIUS_DP * dp, CARD_SHADOW_DP * dp, a)
                } else if (!opening) {
                    drawScene(i, l, t, r, b, CARD_RADIUS_DP * dp, CARD_SHADOW_DP * dp, sMenuFade)
                }
            }
            if (opening) {
                // la carte choisie grandit jusqu'à remplir l'écran
                val i = sTransCard
                drawScene(i, lerp(sCards[i * 4], 0f, e), lerp(sCards[i * 4 + 1], 0f, e), lerp(sCards[i * 4 + 2], viewW.toFloat(), e),
                    lerp(sCards[i * 4 + 3], viewH.toFloat(), e), CARD_RADIUS_DP * dp * (1f - e), CARD_SHADOW_DP * dp * (1f - e), 1f)
            }
        } else {
            drawScene(sScene, 0f, 0f, viewW.toFloat(), viewH.toFloat(), 0f, 0f, 1f)
        }

        // ---- 2) recopie à l'écran
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, viewW, viewH)
        GLES20.glUseProgram(blitProg)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fbTex)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, noiseTex)
        GLES20.glUniform1i(blitTex, 0); GLES20.glUniform1i(blitNoise, 1)
        val pulse = sUrgent * (0.55f + 0.45f * sin(sTime * 12.566f))   // 2 battements par seconde, comme l'ancien clignotement
        GLES20.glUniform4f(blitFx, sFlash, pulse, max(sDim, sJpDim * 0.55f), 0f)   // (le décor s'assombrit aussi pendant le jackpot)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVbo)
        GLES20.glEnableVertexAttribArray(blitPos)
        GLES20.glVertexAttribPointer(blitPos, 2, GLES20.GL_FLOAT, false, 8, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(blitPos)

        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)

        // ---- 3) bulles (la texture du décor reste en unité 0, le bruit en unité 1)
        if (nb > 0) {
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, bubVbo)
            bubBuf.position(0); bubBuf.put(bubArr, 0, nb * 4 * B_STRIDE); bubBuf.position(0)
            GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, nb * 4 * B_STRIDE * 4, bubBuf)
        }
        val inside = sTreasure || sDuck == BubblesWorld.DUCK_IN
        if (!inside) {
            if (decoOk && sStageRays > 0.01f && nbStage < nb) {
                // écran de fin, record : les rayons de fête passent derrière la bulle du score
                drawBubbles(0, nbStage)
                drawCrown(sSx, sSy, sSr * 2.5f, 0f, 0f, -1f, 1f, sStageRays * 0.85f)
                drawBubbles(nbStage, nb - nbStage)
            } else {
                drawBubbles(0, nb)
            }
        } else {
            // les bulles ordinaires, puis la couronne et le canard, puis le film de la bulle surprise par-dessus
            drawBubbles(0, nbBase)
            if (sTreasure) drawCrown(sTx, sTy, sTr * 2f, sThits, sTpulse, sTinvite, 0f, 2f / (sTr * 2f) * 1.2f)
            if (sDuck == BubblesWorld.DUCK_IN) drawDuck()
            drawBubbles(nbBase, nb - nbBase)
        }
        // le canard libéré passe devant tout (sauf les étoiles et les confettis)
        if (sDuck == BubblesWorld.DUCK_PARTY || sDuck == BubblesWorld.DUCK_FLY || sDuck == BubblesWorld.DUCK_STAGE) {
            if (sDrays > 0.01f) drawCrown(sDx, sDy, sDs * 3.4f, 0f, 0f, -1f, 1f, sDrays)
            drawDuck()
        }

        // ---- 4) particules
        if (np > 0) {
            GLES20.glUseProgram(partProg)
            GLES20.glUniform2f(pRes, viewW.toFloat(), viewH.toFloat())
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, partVbo)
            partBuf.position(0); partBuf.put(partArr, 0, np * 4 * P_STRIDE); partBuf.position(0)
            GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, np * 4 * P_STRIDE * 4, partBuf)
            val st = P_STRIDE * 4
            GLES20.glEnableVertexAttribArray(pPos); GLES20.glVertexAttribPointer(pPos, 2, GLES20.GL_FLOAT, false, st, 0)
            GLES20.glEnableVertexAttribArray(pQ); GLES20.glVertexAttribPointer(pQ, 2, GLES20.GL_FLOAT, false, st, 8)
            GLES20.glEnableVertexAttribArray(pCol); GLES20.glVertexAttribPointer(pCol, 4, GLES20.GL_FLOAT, false, st, 16)
            GLES20.glEnableVertexAttribArray(pKp); GLES20.glVertexAttribPointer(pKp, 2, GLES20.GL_FLOAT, false, st, 32)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, np * 6, GLES20.GL_UNSIGNED_SHORT, 0)
            GLES20.glDisableVertexAttribArray(pPos); GLES20.glDisableVertexAttribArray(pQ)
            GLES20.glDisableVertexAttribArray(pCol); GLES20.glDisableVertexAttribArray(pKp)
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    /** Dessine [count] bulles à partir de la [first]-ième du tampon (déjà envoyé). */
    private fun drawBubbles(first: Int, count: Int) {
        if (count <= 0) return
        GLES20.glUseProgram(bubProg)
        GLES20.glUniform1i(bBg, 0); GLES20.glUniform1i(bNoise, 1)
        GLES20.glUniform2f(bRes, viewW.toFloat(), viewH.toFloat())
        GLES20.glUniform2f(bInvRes, 1f / viewW, 1f / viewH)
        GLES20.glUniform1f(bTime, sTime)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, bubVbo)
        val st = B_STRIDE * 4
        GLES20.glEnableVertexAttribArray(bCenter); GLES20.glVertexAttribPointer(bCenter, 2, GLES20.GL_FLOAT, false, st, 0)
        GLES20.glEnableVertexAttribArray(bCorner); GLES20.glVertexAttribPointer(bCorner, 2, GLES20.GL_FLOAT, false, st, 8)
        GLES20.glEnableVertexAttribArray(bPar); GLES20.glVertexAttribPointer(bPar, 4, GLES20.GL_FLOAT, false, st, 16)
        GLES20.glEnableVertexAttribArray(bFx); GLES20.glVertexAttribPointer(bFx, 4, GLES20.GL_FLOAT, false, st, 32)
        GLES20.glEnableVertexAttribArray(bTap); GLES20.glVertexAttribPointer(bTap, 4, GLES20.GL_FLOAT, false, st, 48)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, count * 6, GLES20.GL_UNSIGNED_SHORT, first * 12)
        GLES20.glDisableVertexAttribArray(bCenter); GLES20.glDisableVertexAttribArray(bCorner)
        GLES20.glDisableVertexAttribArray(bPar); GLES20.glDisableVertexAttribArray(bFx); GLES20.glDisableVertexAttribArray(bTap)
    }

    /**
     * Couronne de perles autour de la bulle surprise ([mode] 0 ; [aux] = taille d'un pixel dans le repère du shader),
     * ou rayons de fête derrière le canard libéré ([mode] 1 ; [aux] = intensité). [half] : demi-côté du carré, en pixels.
     */
    private fun drawCrown(x: Float, y: Float, half: Float, hits: Float, pulse: Float, invite: Float, mode: Float, aux: Float) {
        GLES20.glUseProgram(crownProg)
        GLES20.glUniform2f(cRes, viewW.toFloat(), viewH.toFloat())
        GLES20.glUniform2f(cCtr, x, y)
        GLES20.glUniform4f(cAx, half, 0f, 0f, -half)          // vQ.y vers le haut de l'écran
        GLES20.glUniform4f(cCr, hits, pulse, invite, mode)
        GLES20.glUniform2f(cCt, sTime, aux)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVbo)
        GLES20.glEnableVertexAttribArray(cPos)
        GLES20.glVertexAttribPointer(cPos, 2, GLES20.GL_FLOAT, false, 8, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(cPos)
    }

    /** Le canard, à sa pose du moment : tourné, penché, écrasé ou étiré (le volume est à peu près conservé). */
    private fun drawDuck() {
        val half = sDs * 1.5f
        if (half < 1f || sDalpha <= 0.003f) return
        val c = cos(sDrot); val s = sin(sDrot)
        val kx = half * (1f + 0.45f * sDsq) * sDface
        val ky = half * (1f - 0.45f * sDsq)
        GLES20.glUseProgram(duckProg)
        GLES20.glUniform2f(dRes, viewW.toFloat(), viewH.toFloat())
        GLES20.glUniform2f(dCtr, sDx, sDy)
        // axe x du canard (vers son bec) et axe y (vers le haut), tournés de sDrot dans le sens inverse des aiguilles
        GLES20.glUniform4f(dAx, c * kx, -s * kx, -s * ky, -c * ky)
        GLES20.glUniform4f(dDk, sDbeak, sDhappy, if (sDblink > 0f) 1f else 0f, sDwing)
        GLES20.glUniform2f(dDa, sDalpha, 1.5f / half * 1.1f)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVbo)
        GLES20.glEnableVertexAttribArray(dPos)
        GLES20.glVertexAttribPointer(dPos, 2, GLES20.GL_FLOAT, false, 8, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(dPos)
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun ease(t: Float): Float { val u = 1f - t; return 1f - u * u * u }

    /**
     * Dessine le décor [index] dans le rectangle écran (l, t, r, b) de la texture de rendu.
     * [radius] / [shadow] (px écran) : coins arrondis et ombre des cartes du menu ; 0 en plein écran.
     */
    private fun drawScene(index: Int, l: Float, t: Float, r: Float, b: Float, radius: Float, shadow: Float, alpha: Float) {
        val sp = scenes[index] ?: return
        val s = fbScale
        val m = shadow * 2.2f                         // marge autour de la carte, pour l'ombre
        val vx = ((l - m) * s).roundToInt(); val vy = ((viewH - b - m) * s).roundToInt()
        val vw = max(1, ((r - l + 2f * m) * s).roundToInt()); val vh = max(1, ((b - t + 2f * m) * s).roundToInt())
        GLES20.glViewport(vx, vy, vw, vh)
        GLES20.glUseProgram(sp.id)
        GLES20.glUniform1i(sp.uNoise, 0)
        GLES20.glUniform1f(sp.uTime, sTime)
        val iw = (r - l) * s; val ih = (b - t) * s
        GLES20.glUniform2f(sp.uSize, iw, ih)
        GLES20.glUniform2f(sp.uInset, m * s / vw, m * s / vh)
        GLES20.glUniform3f(sp.uCard, radius * s, shadow * s, alpha)
        GLES20.glEnableVertexAttribArray(sp.aPos)
        GLES20.glVertexAttribPointer(sp.aPos, 2, GLES20.GL_FLOAT, false, 8, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(sp.aPos)
    }

    // ------------------------------------------------------------------ remplissage des tampons (sous verrou)

    private fun fillBubbles(): Int {
        var n = 0
        val shiftK = 1f / (340f * world.dp)
        // du plus lointain au plus proche : fond flou, bulles « vitrine », bulles de jeu, puis films qui se déchirent
        for (pass in 0 until 3) {
            val from = when (pass) { 0 -> BubblesWorld.SLOTS; 1 -> BubblesWorld.SLOTS + BubblesWorld.FAR; else -> 0 }
            val to = when (pass) { 0 -> BubblesWorld.SLOTS + BubblesWorld.FAR; 1 -> BubblesWorld.MAX_BUBBLES; else -> BubblesWorld.SLOTS }
            for (i in from until to) {
                val b = world.bubbles[i]
                if (!b.active || b.r <= 0f || b.delayMs > 0f) continue
                if (b.y < -b.r * 1.3f || b.y > viewH + b.r * 1.3f) continue
                val a = b.alpha * b.fade
                if (a <= 0.003f) continue
                putBubble(n++, b.x, b.y, b.drawR(), b.seed, b.hue, a, 0.013f + b.wob, b.blur, -1f, if (b.giant) 1f else 0f,
                    0f, 0f, (b.x + b.y * 1.7f) * shiftK, b.glint)
            }
        }
        nbBase = n
        // la bulle surprise, devant les autres (son canard et sa couronne sont dessinés juste avant elle)
        val tb = world.tb
        if (sTreasure && tb.y > -tb.r * 1.6f && tb.y < viewH + tb.r * 1.6f) {
            putBubble(n++, tb.x, tb.y, tb.drawR(), tb.seed, tb.hue, 1f, 0.013f + tb.wob, 0f, -1f, 2f,
                tb.hits / BubblesWorld.TREASURE_HITS.toFloat(), world.tSegPulse, (tb.x + tb.y * 1.7f) * shiftK, tb.glint)
        }
        // écran de fin : bulles des meilleurs scores, puis celle du score
        nbStage = n
        if (world.mode == BubblesWorld.MODE_OVER) for (i in BubblesWorld.STAGE - 1 downTo 0) {
            val r = world.stageDrawR(i)
            if (r < 2f) continue
            putBubble(n++, world.stX[i], world.stY[i], r, world.stSeed[i], world.stHue[i], 1f, 0.013f + world.stWob[i], 0f, -1f, world.stKind[i],
                0f, 0f, (world.stX[i] + world.stY[i] * 1.7f) * shiftK, world.stGlint[i])
        }
        for (i in 0 until BubblesWorld.MAX_POPS) {
            val p = world.pops[i]
            if (!p.active) continue
            putBubble(n++, p.x, p.y, p.r * (1f + 0.10f * p.t), p.seed, p.hue, 1f, 0.010f + p.wob + 0.05f * p.t, 0f, p.t,
                if (p.treasure) 2f else if (p.giant) 1f else 0f, p.tapX, p.tapY, (p.x + p.y * 1.7f) * shiftK)
        }
        return n
    }

    private fun putBubble(q: Int, x: Float, y: Float, r: Float, seed: Float, hue: Float, alpha: Float, wob: Float, blur: Float,
                          pop: Float, giant: Float, tapX: Float, tapY: Float, shift: Float, glint: Float = 0f) {
        var o = q * 4 * B_STRIDE
        for (c in 0 until 4) {
            val cx = if (c and 1 == 0) -EXT else EXT
            val cy = if (c and 2 == 0) -EXT else EXT
            bubArr[o] = x; bubArr[o + 1] = y; bubArr[o + 2] = cx; bubArr[o + 3] = cy
            bubArr[o + 4] = r; bubArr[o + 5] = seed; bubArr[o + 6] = hue; bubArr[o + 7] = alpha
            bubArr[o + 8] = wob; bubArr[o + 9] = blur; bubArr[o + 10] = pop; bubArr[o + 11] = giant
            bubArr[o + 12] = tapX; bubArr[o + 13] = tapY; bubArr[o + 14] = shift; bubArr[o + 15] = glint
            o += B_STRIDE
        }
    }

    private fun fillParticles(): Int {
        var n = 0
        val t = world.time
        // poussières d'ambiance d'abord (elles passent sous les gouttes)
        for (k in 0 until world.aN) {
            val a = world.aAlpha[k] * (0.55f + 0.45f * sin(t * 1.3f + world.aPhase[k] * 6.28f))
            val s = world.aSize[k]
            putPart(n++, world.ax[k], world.ay[k], s, 0f, 0f, s, world.ambR, world.ambG, world.ambB, a, BubblesWorld.K_GLOW, 0f)
        }
        val dp = world.dp
        // onde irisée du jackpot (sous les gouttes) : un large anneau, et un plus fin qui le suit
        val wr = world.jpWaveR
        if (wr > 0f) {
            val wa = world.jpWaveA
            putPart(n++, world.jpOx, world.jpOy, wr, 0f, 0f, wr, 1f, 1f, 1f, wa, BubblesWorld.K_WAVE, min(0.5f, 30f * dp / wr))
            val w2 = wr * 0.84f
            if (w2 > 4f * dp) putPart(n++, world.jpOx, world.jpOy, w2, 0f, 0f, w2, 1f, 0.95f, 0.85f, wa * 0.45f, BubblesWorld.K_WAVE, min(0.5f, 12f * dp / w2))
        }
        for (i in 0 until world.pN) {
            val f = world.pLife[i] / world.pMax[i]
            val kind = world.pKind[i]
            val size = world.pSize[i]
            var a = world.pA[i]
            var ax = size; var ay = 0f; var bx = 0f; var by = size
            when (kind) {
                BubblesWorld.K_DROP -> {
                    a *= min(1f, f * 2.5f)
                    // goutte étirée dans le sens de sa course
                    val sp = world.partSpeed(i)
                    if (sp > 1f) {
                        val ux = world.pvx[i] / sp; val uy = world.pvy[i] / sp
                        val len = size * (1f + min(1.5f, sp / (700f * dp)))
                        ax = ux * len; ay = uy * len; bx = -uy * size; by = ux * size
                    }
                }
                BubblesWorld.K_RING -> a *= f * f
                BubblesWorld.K_CONF -> {
                    // confetti : il tournoie à plat et se retourne sur lui-même en tombant
                    a *= min(1f, f * 3f)
                    val pr = world.pParam[i]
                    val ang = pr * 6.28f + t * (4f + 7f * pr)
                    val flip = cos(t * (7f + 6f * pr) + pr * 20f)
                    val c = cos(ang); val s = sin(ang)
                    val hw = size; val hh = size * 0.62f * max(0.16f, kotlin.math.abs(flip))
                    putPart(n++, world.px[i], world.py[i], c * hw, s * hw, -s * hh, c * hh, world.pR[i], world.pG[i], world.pB[i], a, kind, flip)
                    continue
                }
                BubblesWorld.K_STAR -> {
                    a *= min(1f, f * 2.2f) * (0.65f + 0.35f * sin(t * 15f + world.pParam[i] * 40f))
                    val s2 = size * (0.55f + 0.45f * f)
                    val ang = world.pParam[i] * 6.28f + t * 2.2f * (world.pParam[i] - 0.5f)
                    val c = cos(ang); val s = sin(ang)
                    ax = c * s2; ay = s * s2; bx = -s * s2; by = c * s2
                }
                else -> a *= f
            }
            putPart(n++, world.px[i], world.py[i], ax, ay, bx, by, world.pR[i], world.pG[i], world.pB[i], a, kind, world.pParam[i])
        }
        // perles du jackpot, par-dessus tout
        if (world.jpOn) for (i in 0 until BubblesWorld.MAX_ORBS) {
            if (!world.oOn[i]) continue
            val s = world.oS[i]
            if (s < 0.5f) continue
            val tw = 0.5f + 0.5f * sin(t * 14f + world.oTw[i] * 40f)
            putPart(n++, world.oX[i], world.oY[i], s, 0f, 0f, s, world.oR[i], world.oG[i], world.oB[i], 1f, BubblesWorld.K_GEM, tw)
        }
        return n
    }

    /** Rectangle orienté : centre (x, y), demi-axes (ax, ay) et (bx, by). */
    private fun putPart(q: Int, x: Float, y: Float, ax: Float, ay: Float, bx: Float, by: Float,
                        r: Float, g: Float, b: Float, a: Float, kind: Float, param: Float) {
        var o = q * 4 * P_STRIDE
        for (c in 0 until 4) {
            val u = if (c and 1 == 0) -1f else 1f
            val v = if (c and 2 == 0) -1f else 1f
            partArr[o] = x + ax * u + bx * v; partArr[o + 1] = y + ay * u + by * v
            partArr[o + 2] = u; partArr[o + 3] = v
            partArr[o + 4] = r; partArr[o + 5] = g; partArr[o + 6] = b; partArr[o + 7] = a
            partArr[o + 8] = kind; partArr[o + 9] = param
            o += P_STRIDE
        }
    }

    // ------------------------------------------------------------------ outils GL

    private fun program(vs: String, fs: String): Int {
        val v = compile(GLES20.GL_VERTEX_SHADER, vs); val f = compile(GLES20.GL_FRAGMENT_SHADER, fs)
        if (v == 0 || f == 0) return 0
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, v); GLES20.glAttachShader(p, f); GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) {
            android.util.Log.e(TAG, "program link failed: " + GLES20.glGetProgramInfoLog(p))
            GLES20.glDeleteProgram(p); return 0
        }
        return p
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src.trimStart()); GLES20.glCompileShader(s)
        val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            android.util.Log.e(TAG, "shader compile failed: " + GLES20.glGetShaderInfoLog(s))
            GLES20.glDeleteShader(s); return 0
        }
        return s
    }

    /**
     * Texture de bruit 256 x 256 répétable. R, V : bruit de valeur lissé sur une grille de 16 mailles
     * (deux tirages indépendants) ; B, A : bruit blanc.
     */
    private fun makeNoise(): Int {
        val n = 256; val cells = 16; val step = n / cells
        val rnd = Random(20260417L)
        val la = FloatArray(cells * cells) { rnd.nextFloat() }
        val lb = FloatArray(cells * cells) { rnd.nextFloat() }
        val buf = ByteBuffer.allocateDirect(n * n * 4)
        for (y in 0 until n) for (x in 0 until n) {
            val gx = x / step; val gy = y / step
            var fx = (x % step) / step.toFloat(); var fy = (y % step) / step.toFloat()
            fx = fx * fx * (3f - 2f * fx); fy = fy * fy * (3f - 2f * fy)
            val x1 = (gx + 1) % cells; val y1 = (gy + 1) % cells
            val i00 = gy * cells + gx; val i10 = gy * cells + x1; val i01 = y1 * cells + gx; val i11 = y1 * cells + x1
            val a = (la[i00] * (1 - fx) + la[i10] * fx) * (1 - fy) + (la[i01] * (1 - fx) + la[i11] * fx) * fy
            val b = (lb[i00] * (1 - fx) + lb[i10] * fx) * (1 - fy) + (lb[i01] * (1 - fx) + lb[i11] * fx) * fy
            buf.put((a * 255f).toInt().toByte()); buf.put((b * 255f).toInt().toByte())
            buf.put(rnd.nextInt(256).toByte()); buf.put(rnd.nextInt(256).toByte())
        }
        buf.position(0)
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, n, n, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        return ids[0]
    }
}
