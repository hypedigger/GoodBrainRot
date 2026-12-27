package com.goodbrainrot.app.ui.bubbles

import com.goodbrainrot.app.ui.Quality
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
import kotlin.math.sqrt

// ===========================================================================
// « Les bulles » — rendu OpenGL ES 2.0.
//
// Une image = 1) le décor du niveau dessiné à résolution réduite dans une texture (ou, au menu,
// le fond + les trois cartes-décors), 2) cette texture recopiée à l'écran, 3) toutes les bulles en
// un seul appel de dessin (tampon de sommets dynamique), 4) toutes les particules en un seul appel.
// Mélange en alpha pré-multiplié partout (ONE, ONE_MINUS_SRC_ALPHA). Aucune allocation par image.
// À deux, chaque moitié d'écran est un monde à part (voir Pane) : mêmes étapes, mêmes textures, deux fois moins de pixels chacun.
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
        val uWon = GLES20.glGetUniformLocation(id, "uWon")
        val uFlip = GLES20.glGetUniformLocation(id, "uFlip")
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
        /** Couleur de chaque côté (voir SideColors), et sa force. */
        val SIDE_TINTS = SideColors.map { floatArrayOf(it.red, it.green, it.blue, 1f) }
    }

    private var viewW = 1; private var viewH = 1
    private var fbW = 1; private var fbH = 1; private var fbScale = 0.6f
    private var fbo = 0; private var fbTex = 0; private var noiseTex = 0
    private val scenes = arrayOfNulls<SceneProg>(BubblesWorld.SCENES + 1)
    private var blitProg = 0; private var blitPos = 0; private var blitTex = 0; private var blitNoise = 0; private var blitFx = 0
    private var blitUv = 0; private var blitSide = 0
    /** Le shader des bulles, dans l'habillage d'un monde. */
    private class BubProg(val id: Int) {
        val aCenter = GLES20.glGetAttribLocation(id, "aCenter"); val aCorner = GLES20.glGetAttribLocation(id, "aCorner")
        val aPar = GLES20.glGetAttribLocation(id, "aPar"); val aFx = GLES20.glGetAttribLocation(id, "aFx"); val aTap = GLES20.glGetAttribLocation(id, "aTap")
        val uRes = GLES20.glGetUniformLocation(id, "uResV"); val uBg = GLES20.glGetUniformLocation(id, "uBg")
        val uNoise = GLES20.glGetUniformLocation(id, "uNoise"); val uInvRes = GLES20.glGetUniformLocation(id, "uInvRes")
        val uTime = GLES20.glGetUniformLocation(id, "uTimeF"); val uFlip = GLES20.glGetUniformLocation(id, "uFlip")
        val uBgR = GLES20.glGetUniformLocation(id, "uBgR"); val uTint = GLES20.glGetUniformLocation(id, "uTint")
    }
    /** Un par monde, compilé à la première image qui en a besoin, ou un par un pendant que le menu est affiché. */
    private val bubProgs = arrayOfNulls<BubProg>(BubblesWorld.SCENES)
    private val bubTried = BooleanArray(BubblesWorld.SCENES)
    // surprises des autres mondes (papillon, manchot, bonbon, fusée)
    private var petProg = 0; private var ePos = 0; private var eRes = 0; private var eCtr = 0; private var eAx = 0; private var eDk = 0; private var eDa = 0
    private var eKd = 0; private var eTk = 0; private var eFlip = 0
    private var partProg = 0; private var pPos = 0; private var pQ = 0; private var pCol = 0; private var pKp = 0; private var pRes = 0; private var pFlip = 0
    private var quadVbo = 0; private var ibo = 0
    // bulle surprise : couronne / rayons, et canard (même rectangle orienté pour les deux)
    private var crownProg = 0; private var cPos = 0; private var cRes = 0; private var cCtr = 0; private var cAx = 0; private var cCr = 0; private var cCt = 0; private var cFlip = 0
    private var duckProg = 0; private var dPos = 0; private var dRes = 0; private var dCtr = 0; private var dAx = 0; private var dDk = 0; private var dDa = 0; private var dFlip = 0
    private var decoOk = false
    // visiteurs du décor (poissons, oiseaux, lanternes…) ; refusés par le pilote : le décor s'en passe
    private var guestProg = 0; private var gPos = 0; private var gRes = 0; private var gCtr = 0; private var gAx = 0; private var gGu = 0; private var gGp = 0
    private var gFlip = 0
    /** Partie sans les mains sur l'écran : l'image de la caméra, dessinée dans le décor ; null d'ordinaire. */
    @Volatile var hands: HandsImage? = null
    @Volatile var handsLook = HandsLook.GLASS
    private val glass = HandsGlass(::program)
    private var lastNs = 0L
    private var slowT = 0f; private var frames = 0

    /**
     * Un monde et le rectangle d'écran où il se joue : tout l'écran d'ordinaire, une moitié chacun à deux. [flip] = -1 :
     * côté retourné, pour l'enfant assis en face. Chacun a ses tampons et sa copie de l'état de son monde.
     */
    private inner class Pane(val world: BubblesWorld, val tint: FloatArray) {
        var x0 = 0f; var y0 = 0f; var w = 1f; var h = 1f; var flip = 1f
        var onW = 0f; var onH = 0f
        private var nb = 0; private var np = 0
        private var sVeil = 0f
        var bubVbo = 0; var partVbo = 0

        fun place(x: Float, y: Float, nw: Float, nh: Float, f: Float) { x0 = x; y0 = y; w = nw; h = nh; flip = f }

        /** Contexte GL neuf : les tampons de sommets sont à refaire. */
        fun makeBuffers() {
            val ids = IntArray(2); GLES20.glGenBuffers(2, ids, 0)
            bubVbo = ids[0]; partVbo = ids[1]
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, bubVbo)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, bubArr.size * 4, null, GLES20.GL_DYNAMIC_DRAW)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, partVbo)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, partArr.size * 4, null, GLES20.GL_DYNAMIC_DRAW)
        }

        val bubArr = FloatArray(MAX_BQ * 4 * B_STRIDE)
        val partArr = FloatArray(MAX_PQ * 4 * P_STRIDE)
        val bubBuf: FloatBuffer = ByteBuffer.allocateDirect(bubArr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        val partBuf: FloatBuffer = ByteBuffer.allocateDirect(partArr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

        // copie de l'état du monde, prise sous verrou une fois par image
        var sMode = 0; var sScene = 0; var sTime = 0f
        var sFlash = 0f; var sUrgent = 0f; var sDim = 0f; var sJpDim = 0f
        var sTrans = 1f; var sTransCard = -1; var sMenuFade = 0f
        val sCards = FloatArray(BubblesWorld.CARDS * 4)
        val sCardScene = IntArray(BubblesWorld.CARDS); val sCardWonder = FloatArray(BubblesWorld.CARDS)
        var sSkin = 0
        var sTreasure = false; var sTx = 0f; var sTy = 0f; var sTr = 0f
        var sThits = 0f; var sTpulse = 0f; var sTinvite = -1f
        var sDuck = 0; var sDx = 0f; var sDy = 0f; var sDs = 0f; var sDrot = 0f; var sDsq = 0f
        var sDface = 1f; var sDbeak = 0f; var sDhappy = 0f; var sDblink = 0f; var sDwing = 0f
        var sDalpha = 1f; var sDrays = 0f
        var sWonder = 0f
        val sGuests = FloatArray(BubblesWorld.MAX_GUESTS * 8); var nGuests = 0
        var nbBase = 0                       // nombre de bulles dessinées avant la bulle surprise
        var nbStage = 0                      // ... et avant les bulles de l'écran de fin
        var sStageRays = 0f; var sSx = 0f; var sSy = 0f; var sSr = 0f

        /** Avance le monde et copie, sous verrou, ce qu'il faut pour le dessiner. */
        fun step(dt: Float) {
            synchronized(world) {
                if (world.w != w || world.h != h) world.resize(w, h)
                world.update(dt)
                sVeil = world.veil; sMode = world.mode; sScene = world.scene; sTime = world.time
                sFlash = world.flash; sUrgent = world.urgentAmt; sDim = world.dim; sJpDim = world.jpDim
                sTrans = world.trans; sTransCard = world.transCard; sMenuFade = world.menuFade
                System.arraycopy(world.cards, 0, sCards, 0, sCards.size)
                System.arraycopy(world.cardScene, 0, sCardScene, 0, sCardScene.size)
                System.arraycopy(world.cardWonder, 0, sCardWonder, 0, sCardWonder.size)
                sSkin = world.skin
                val tb = world.tb
                sTreasure = decoOk && world.tState != BubblesWorld.T_OFF && tb.active
                sTx = tb.x; sTy = tb.y; sTr = tb.drawR(); sThits = tb.hits.toFloat(); sTpulse = world.tSegPulse
                sTinvite = if (tb.hits == 0 && world.tState == BubblesWorld.T_HOVER) world.tInvite else -1f
                sDuck = if (decoOk) world.duck else BubblesWorld.DUCK_NONE
                sDx = world.duckX; sDy = world.duckY; sDs = world.duckS; sDrot = world.duckRot; sDsq = world.duckSq
                sDface = world.duckFace; sDbeak = world.duckBeak; sDhappy = world.duckHappy; sDblink = world.duckBlink
                sDwing = world.duckWing; sDalpha = world.duckAlpha; sDrays = world.duckRays
                sStageRays = world.stageRaysAmt; sSx = world.stX[0]; sSy = world.stY[0]; sSr = world.stageDrawR(0)
                sWonder = world.wonder
                fillGuests()
                nb = fillBubbles()
                np = fillParticles()
            }
        }

        /** Le décor, dans sa part de la texture de rendu (déjà active). */
        fun drawBackdrop() {
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVbo)
            val opening = sMode != BubblesWorld.MODE_MENU && sTrans < 1f && sTransCard >= 0
            if (sMode == BubblesWorld.MODE_MENU || opening) {
                drawScene(BubblesWorld.SCENE_MENU, 0f, 0f, w, h, 0f, 0f, 1f)
                val dp = world.dp
                val e = if (opening) ease(sTrans) else 0f
                for (i in 0 until BubblesWorld.CARDS) {
                    val l = sCards[i * 4]; val t = sCards[i * 4 + 1]; val r = sCards[i * 4 + 2]; val b = sCards[i * 4 + 3]
                    if (r - l <= 1f) continue
                    // les trois premières : cartes des niveaux ; les autres : les bulles des mondes, toutes rondes
                    val level = i < 3
                    val rad = if (level) CARD_RADIUS_DP * dp else (r - l) * 0.5f
                    val shadow = if (level) CARD_SHADOW_DP * dp else 7f * dp
                    if (opening && i != sTransCard) {
                        val a = 1f - min(1f, sTrans * 3f)
                        if (a > 0f) drawScene(sCardScene[i], l, t, r, b, rad, shadow, a, sCardWonder[i])
                    } else if (!opening) {
                        drawScene(sCardScene[i], l, t, r, b, rad, shadow, if (level) sMenuFade else 1f, sCardWonder[i])
                    }
                }
                if (opening) {
                    // la carte choisie grandit jusqu'à remplir l'écran
                    val i = sTransCard
                    drawScene(sScene, lerp(sCards[i * 4], 0f, e), lerp(sCards[i * 4 + 1], 0f, e), lerp(sCards[i * 4 + 2], w, e),
                        lerp(sCards[i * 4 + 3], h, e), CARD_RADIUS_DP * dp * (1f - e), CARD_SHADOW_DP * dp * (1f - e), 1f, sCardWonder[i] * (1f - e))
                }
            } else {
                drawScene(sScene, 0f, 0f, w, h, 0f, 0f, 1f, sWonder)
                drawGuests()
                val im = hands
                if (im != null) { GLES20.glViewport(0, 0, fbW, fbH); glass.draw(im, handsLook, sScene, w, h, sTime, 1f) }
            }
        }

        /** La texture recopiée à l'écran, puis les bulles, la surprise et les particules. */
        fun drawFront() {
            GLES20.glViewport(x0.roundToInt(), (viewH - y0 - h).roundToInt(), w.roundToInt(), h.roundToInt())
            GLES20.glUseProgram(blitProg)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fbTex)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, noiseTex)
            GLES20.glUniform1i(blitTex, 0); GLES20.glUniform1i(blitNoise, 1)
            val pulse = sUrgent * (0.55f + 0.45f * sin(sTime * 12.566f))   // 2 battements par seconde, comme l'ancien clignotement
            GLES20.glUniform4f(blitFx, sFlash, pulse, max(sDim, sJpDim * 0.55f), sVeil)   // (le décor s'assombrit aussi pendant le jackpot)
            GLES20.glUniform4f(blitUv, x0 / viewW, (viewH - y0 - h) / viewH, w / viewW, h / viewH)
            GLES20.glUniform4f(blitSide, tint[0], tint[1], tint[2], tint[3])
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
                GLES20.glUniform2f(pRes, w, h); GLES20.glUniform1f(pFlip, flip)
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
        }

        /** Dessine [count] bulles à partir de la [first]-ième du tampon (déjà envoyé). */
        private fun drawBubbles(first: Int, count: Int) {
            if (count <= 0) return
            val bp = bubbleProgram(sSkin) ?: bubbleProgram(0) ?: return
            GLES20.glUseProgram(bp.id)
            GLES20.glUniform1i(bp.uBg, 0); GLES20.glUniform1i(bp.uNoise, 1)
            GLES20.glUniform2f(bp.uRes, w, h); GLES20.glUniform1f(bp.uFlip, flip)
            GLES20.glUniform2f(bp.uInvRes, 1f / viewW, 1f / viewH)
            GLES20.glUniform1f(bp.uTime, sTime)
            GLES20.glUniform4f(bp.uBgR, (x0 + w / 2f) / viewW, 1f - (y0 + h / 2f) / viewH, 0.5f * w / viewW * flip, 0.5f * h / viewH * flip)
            GLES20.glUniform4f(bp.uTint, tint[0], tint[1], tint[2], tint[3])
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, bubVbo)
            val st = B_STRIDE * 4
            GLES20.glEnableVertexAttribArray(bp.aCenter); GLES20.glVertexAttribPointer(bp.aCenter, 2, GLES20.GL_FLOAT, false, st, 0)
            GLES20.glEnableVertexAttribArray(bp.aCorner); GLES20.glVertexAttribPointer(bp.aCorner, 2, GLES20.GL_FLOAT, false, st, 8)
            GLES20.glEnableVertexAttribArray(bp.aPar); GLES20.glVertexAttribPointer(bp.aPar, 4, GLES20.GL_FLOAT, false, st, 16)
            GLES20.glEnableVertexAttribArray(bp.aFx); GLES20.glVertexAttribPointer(bp.aFx, 4, GLES20.GL_FLOAT, false, st, 32)
            GLES20.glEnableVertexAttribArray(bp.aTap); GLES20.glVertexAttribPointer(bp.aTap, 4, GLES20.GL_FLOAT, false, st, 48)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, count * 6, GLES20.GL_UNSIGNED_SHORT, first * 12)
            GLES20.glDisableVertexAttribArray(bp.aCenter); GLES20.glDisableVertexAttribArray(bp.aCorner)
            GLES20.glDisableVertexAttribArray(bp.aPar); GLES20.glDisableVertexAttribArray(bp.aFx); GLES20.glDisableVertexAttribArray(bp.aTap)
        }

        /**
         * Couronne de perles autour de la bulle surprise ([mode] 0 ; [aux] = taille d'un pixel dans le repère du shader),
         * ou rayons de fête derrière le canard libéré ([mode] 1 ; [aux] = intensité). [half] : demi-côté du carré, en pixels.
         */
        private fun drawCrown(x: Float, y: Float, half: Float, hits: Float, pulse: Float, invite: Float, mode: Float, aux: Float) {
            GLES20.glUseProgram(crownProg)
            GLES20.glUniform2f(cRes, w, h); GLES20.glUniform1f(cFlip, flip)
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
            val pet = sScene > 0 && petProg != 0
            if (pet) {
                GLES20.glUseProgram(petProg)
                GLES20.glUniform2f(eRes, w, h); GLES20.glUniform1f(eFlip, flip)
                GLES20.glUniform2f(eCtr, sDx, sDy)
                GLES20.glUniform4f(eAx, c * kx, -s * kx, -s * ky, -c * ky)
                GLES20.glUniform4f(eDk, sDbeak, sDhappy, if (sDblink > 0f) 1f else 0f, sDwing)
                GLES20.glUniform2f(eDa, sDalpha, 1.5f / half * 1.1f)
                GLES20.glUniform1f(eKd, sScene.toFloat()); GLES20.glUniform1f(eTk, sTime)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVbo)
                GLES20.glEnableVertexAttribArray(ePos)
                GLES20.glVertexAttribPointer(ePos, 2, GLES20.GL_FLOAT, false, 8, 0)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GLES20.glDisableVertexAttribArray(ePos)
                return
            }
            GLES20.glUseProgram(duckProg)
            GLES20.glUniform2f(dRes, w, h); GLES20.glUniform1f(dFlip, flip)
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

        /**
         * Dessine le décor [index] dans le rectangle écran (l, t, r, b) de la texture de rendu.
         * [radius] / [shadow] (px écran) : coins arrondis et ombre des cartes du menu ; 0 en plein écran.
         */
        private fun drawScene(index: Int, l: Float, t: Float, r: Float, b: Float, radius: Float, shadow: Float, alpha: Float, wonder: Float = 0f) {
            val sp = scenes[index] ?: return
            val s = fbScale
            val m = shadow * 2.2f                         // marge autour de la carte, pour l'ombre
            val vx = ((x0 + l - m) * s).roundToInt(); val vy = ((viewH - y0 - b - m) * s).roundToInt()
            val vw = max(1, ((r - l + 2f * m) * s).roundToInt()); val vh = max(1, ((b - t + 2f * m) * s).roundToInt())
            GLES20.glViewport(vx, vy, vw, vh)
            GLES20.glUseProgram(sp.id)
            GLES20.glUniform1i(sp.uNoise, 0)
            GLES20.glUniform1f(sp.uTime, sTime)
            val iw = (r - l) * s; val ih = (b - t) * s
            GLES20.glUniform2f(sp.uSize, iw, ih)
            GLES20.glUniform2f(sp.uInset, m * s / vw, m * s / vh)
            GLES20.glUniform3f(sp.uCard, radius * s, shadow * s, alpha)
            GLES20.glUniform1f(sp.uWon, wonder); GLES20.glUniform1f(sp.uFlip, flip)
            GLES20.glEnableVertexAttribArray(sp.aPos)
            GLES20.glVertexAttribPointer(sp.aPos, 2, GLES20.GL_FLOAT, false, 8, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDisableVertexAttribArray(sp.aPos)
        }

        /** Les visiteurs, dessinés dans la texture du décor : les bulles les reflètent et les déforment. */
        private fun drawGuests() {
            if (guestProg == 0 || nGuests == 0) return
            GLES20.glViewport((x0 * fbScale).roundToInt(), ((viewH - y0 - h) * fbScale).roundToInt(), (w * fbScale).roundToInt(), (h * fbScale).roundToInt())
            GLES20.glUseProgram(guestProg)
            GLES20.glUniform2f(gRes, w, h); GLES20.glUniform1f(gFlip, flip)
            GLES20.glEnableVertexAttribArray(gPos)
            GLES20.glVertexAttribPointer(gPos, 2, GLES20.GL_FLOAT, false, 8, 0)
            for (i in 0 until nGuests) {
                val o = i * 8
                val s = sGuests[o + 2]; val face = sGuests[o + 3]; val rot = sGuests[o + 4]
                val c = cos(rot) * s; val n = sin(rot) * s
                GLES20.glUniform2f(gCtr, sGuests[o], sGuests[o + 1])
                GLES20.glUniform4f(gAx, c * face, n * face, n, -c)
                GLES20.glUniform4f(gGu, sGuests[o + 5], sGuests[o + 6], sGuests[o + 7], 1f)
                GLES20.glUniform1f(gGp, 1.3f / (s * fbScale))
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            }
            GLES20.glDisableVertexAttribArray(gPos)
        }

        private fun fillGuests() {
            nGuests = 0
            for (g in world.guests) {
                if (!g.active || g.delay > 0f) continue
                val o = nGuests++ * 8
                val rises = g.vy < 0f
                val sway = sin(g.t * 1.3f + g.phase) * g.bob
                sGuests[o] = g.x + (if (rises) sway else 0f); sGuests[o + 1] = g.y + (if (rises) 0f else sway)
                sGuests[o + 2] = g.s
                sGuests[o + 3] = if (!rises && g.vx < 0f) -1f else 1f
                sGuests[o + 4] = g.rot + (if (rises) 0.09f * cos(g.t * 1.3f + g.phase) else 0f)
                sGuests[o + 5] = g.kind.toFloat(); sGuests[o + 6] = g.t + g.phase; sGuests[o + 7] = g.hue
            }
        }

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
                    if (b.y < -b.r * 1.3f || b.y > h + b.r * 1.3f) continue
                    val a = b.alpha * b.fade
                    if (a <= 0.003f) continue
                    putBubble(n++, b.x, b.y, b.drawR(), b.seed, b.hue, a, 0.013f + b.wob, b.blur, -1f, if (b.giant) 1f else 0f,
                        0f, 0f, (b.x + b.y * 1.7f) * shiftK, b.glint)
                }
            }
            nbBase = n
            // la bulle surprise, devant les autres (son canard et sa couronne sont dessinés juste avant elle)
            val tb = world.tb
            if (sTreasure && tb.y > -tb.r * 1.6f && tb.y < h + tb.r * 1.6f) {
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
            for (k in 0 until world.ambShown) {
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
    }

    private val whole = Pane(world, floatArrayOf(0f, 0f, 0f, 0f))
    /** Les deux côtés d'une partie à deux ; null : un seul monde, plein écran. */
    @Volatile var sides: List<BubblesWorld>? = null
    private var halves: List<Pane> = emptyList()

    /** Les panneaux de cette image, placés : à deux, l'un au-dessus de l'autre (face à face) ou côte à côte en paysage. */
    private fun panes(): List<Pane> {
        val s = sides
        val vw = viewW.toFloat(); val vh = viewH.toFloat()
        if (s == null) { whole.place(0f, 0f, vw, vh, 1f); return single }
        if (halves.isEmpty() || halves[0].world !== s[0]) halves = s.mapIndexed { i, w -> Pane(w, SIDE_TINTS[i]) }
        for (i in halves.indices) {
            val p = halves[i]
            if (p.bubVbo == 0) p.makeBuffers()
            // (la place ne change que si l'écran tourne)
            if (p.onW != vw || p.onH != vh) { val r = halfOf(i, vw, vh); p.place(r[0], r[1], r[2], r[3], r[4]); p.onW = vw; p.onH = vh }
        }
        return halves
    }
    private val single = listOf(whole)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        fbo = 0; fbTex = 0; lastNs = 0L; failed = false; decoOk = false
        java.util.Arrays.fill(bubProgs, null); java.util.Arrays.fill(bubTried, false)
        for (p in halves) p.bubVbo = 0
        val srcs = arrayOf(BubblesShaders.LAGOON_FS, BubblesShaders.SUNSET_FS, BubblesShaders.AURORA_FS,
            BubblesWorldsArt.CANDY_FS, BubblesWorldsArt.SPACE_FS, BubblesShaders.MENU_FS)
        loader.clear()
        for (i in srcs.indices) loader.add { scenes[i] = SceneProg(needed(program(BubblesShaders.SCENE_VS, srcs[i]))) }
        loader.add { blitProg = needed(program(BubblesShaders.BLIT_VS, BubblesShaders.BLIT_FS)) }
        loader.add { needed(bubbleProgram(0)?.id ?: 0) }
        loader.add { partProg = needed(program(BubblesShaders.PART_VS, BubblesShaders.PART_FS)) }
        // la bulle surprise a ses deux shaders à elle ; si le pilote les refuse, le jeu continue simplement sans elle
        loader.add { crownProg = program(BubblesShaders.DECO_VS, BubblesShaders.CROWN_FS) }
        loader.add { duckProg = program(BubblesShaders.DECO_VS, BubblesShaders.DUCK_FS) }
        loader.add { petProg = program(BubblesShaders.DECO_VS, BubblesWorldsArt.PET_FS) }       // (refusé : le canard vient partout)
        loader.add { guestProg = program(BubblesShaders.DECO_VS, BubblesArt.GUEST_FS) }
        loader.add { glass.load() }
        loader.add { noiseTex = makeNoise() }
        loader.add { places(); buffers() }
        GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
    }
    /** Tout se prépare un petit pas par image (voir GlLoader) ; les mondes attendent. */
    private val loader = com.goodbrainrot.app.ui.GlLoader(TAG)
    /** Un programme sans lequel il n'y a pas de jeu (refusé : l'écran revient au dessin simple). */
    private fun needed(id: Int): Int { if (id == 0) throw RuntimeException("shader refused"); return id }

    /** Emplacements des attributs et des réglages. */
    private fun places() {
        decoOk = crownProg != 0 && duckProg != 0
        world.noTreasure = !decoOk
        if (petProg != 0) {
            eFlip = GLES20.glGetUniformLocation(petProg, "uFlip")
            ePos = GLES20.glGetAttribLocation(petProg, "aPos"); eRes = GLES20.glGetUniformLocation(petProg, "uResD")
            eCtr = GLES20.glGetUniformLocation(petProg, "uCtr"); eAx = GLES20.glGetUniformLocation(petProg, "uAx")
            eDk = GLES20.glGetUniformLocation(petProg, "uDk"); eDa = GLES20.glGetUniformLocation(petProg, "uDa")
            eKd = GLES20.glGetUniformLocation(petProg, "uKd"); eTk = GLES20.glGetUniformLocation(petProg, "uTk")
        }
        if (decoOk) {
            cFlip = GLES20.glGetUniformLocation(crownProg, "uFlip"); dFlip = GLES20.glGetUniformLocation(duckProg, "uFlip")
            cPos = GLES20.glGetAttribLocation(crownProg, "aPos"); cRes = GLES20.glGetUniformLocation(crownProg, "uResD")
            cCtr = GLES20.glGetUniformLocation(crownProg, "uCtr"); cAx = GLES20.glGetUniformLocation(crownProg, "uAx")
            cCr = GLES20.glGetUniformLocation(crownProg, "uCr"); cCt = GLES20.glGetUniformLocation(crownProg, "uCt")
            dPos = GLES20.glGetAttribLocation(duckProg, "aPos"); dRes = GLES20.glGetUniformLocation(duckProg, "uResD")
            dCtr = GLES20.glGetUniformLocation(duckProg, "uCtr"); dAx = GLES20.glGetUniformLocation(duckProg, "uAx")
            dDk = GLES20.glGetUniformLocation(duckProg, "uDk"); dDa = GLES20.glGetUniformLocation(duckProg, "uDa")
        }

        if (guestProg != 0) {
            gFlip = GLES20.glGetUniformLocation(guestProg, "uFlip")
            gPos = GLES20.glGetAttribLocation(guestProg, "aPos"); gRes = GLES20.glGetUniformLocation(guestProg, "uResD")
            gCtr = GLES20.glGetUniformLocation(guestProg, "uCtr"); gAx = GLES20.glGetUniformLocation(guestProg, "uAx")
            gGu = GLES20.glGetUniformLocation(guestProg, "uGu"); gGp = GLES20.glGetUniformLocation(guestProg, "uGp")
        }

        blitPos = GLES20.glGetAttribLocation(blitProg, "aPos")
        blitTex = GLES20.glGetUniformLocation(blitProg, "uTex"); blitNoise = GLES20.glGetUniformLocation(blitProg, "uNoise")
        blitFx = GLES20.glGetUniformLocation(blitProg, "uFx"); blitUv = GLES20.glGetUniformLocation(blitProg, "uUv")
        blitSide = GLES20.glGetUniformLocation(blitProg, "uSide")
        pPos = GLES20.glGetAttribLocation(partProg, "aPosP"); pQ = GLES20.glGetAttribLocation(partProg, "aQ")
        pCol = GLES20.glGetAttribLocation(partProg, "aCol"); pKp = GLES20.glGetAttribLocation(partProg, "aKp")
        pRes = GLES20.glGetUniformLocation(partProg, "uResP"); pFlip = GLES20.glGetUniformLocation(partProg, "uFlip")

    }
    private fun buffers() {
        val ids = IntArray(2); GLES20.glGenBuffers(2, ids, 0)
        quadVbo = ids[0]; ibo = ids[1]
        whole.makeBuffers()
        val quad = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val qb = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().put(quad).also { it.position(0) }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, 32, qb, GLES20.GL_STATIC_DRAW)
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
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewW = max(1, width); viewH = max(1, height)
        if (sides == null) synchronized(world) { world.resize(viewW.toFloat(), viewH.toFloat()) }
        if (failed) return
        // décor à ~650 px de petit côté : bien assez pour des ciels et de l'eau, et 3 à 4 fois moins de pixels à calculer
        fbScale = (sqrt(Quality.pixels(650f * 650f)) / min(viewW, viewH)).coerceIn(if (Quality.light) 0.35f else 0.5f, 1f)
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
        if (!failed) try {
            if (loader.step()) { lastNs = 0L; GLES20.glClearColor(0.05f, 0.30f, 0.52f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); return }
        } catch (e: Throwable) { android.util.Log.e(TAG, "init", e); failed = true }
        val now = com.goodbrainrot.app.ui.FramePacer.glTime()
        val rawDt = if (lastNs == 0L) 0f else (now - lastNs) / 1_000_000_000f
        val dt = rawDt.coerceIn(0f, 0.05f)
        lastNs = now
        val panes = panes()
        if (failed) {
            for (p in panes) synchronized(p.world) { if (p.world.w != p.w || p.world.h != p.h) p.world.resize(p.w, p.h); p.world.update(dt) }
            GLES20.glClearColor(0.05f, 0.30f, 0.52f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            return
        }
        // téléphone à la peine (moins de ~45 images/s pendant plus de 2 s) : on calcule le décor plus petit
        // (pas en cadence calme : là, 30 images/s sont voulues)
        if (++frames > 30 && rawDt < 0.2f && !com.goodbrainrot.app.ui.FramePacer.calm) {
            slowT = if (rawDt > 0.022f) slowT + rawDt else max(0f, slowT - rawDt * 2f)
            if (slowT > 2f && fbScale > 0.34f && !Quality.fine) {
                fbScale = max(0.33f, fbScale * 0.75f); slowT = 0f; frames = 0
                makeTarget()
                if (failed) return
            }
        }
        // pendant le menu, on prépare les bulles des autres mondes, une à la fois : rien n'accroche au lancement
        if (panes[0].sMode == BubblesWorld.MODE_MENU && frames % 25 == 24) for (k in 0 until BubblesWorld.SCENES) if (!bubTried[k]) { bubbleProgram(k); break }
        for (p in panes) p.step(dt)
        // tous les décors d'abord, puis l'écran : on ne quitte la texture qu'une fois par image
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, noiseTex)
        for (p in panes) p.drawBackdrop()
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        for (p in panes) p.drawFront()
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    /** Le shader des bulles du monde [skin], compilé à la demande ; null si le pilote le refuse. */
    private fun bubbleProgram(skin: Int): BubProg? {
        if (!bubTried[skin]) {
            bubTried[skin] = true
            val id = program(BubblesShaders.BUBBLE_VS, "#define SKIN " + skin + "\n" + BubblesShaders.BUBBLE_FS)
            bubProgs[skin] = if (id == 0) null else BubProg(id)
        }
        return bubProgs[skin]
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun ease(t: Float): Float { val u = 1f - t; return 1f - u * u * u }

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
