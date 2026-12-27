package com.goodbrainrot.app.ui.boat

import com.goodbrainrot.app.ui.Quality
import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// « Turbo Glisse » (démo) — rendu OpenGL ES 2.0.
//
// Une image :
//   1) la carte d'écume (512², 128 m autour du bateau) : l'ancienne est recopiée décalée, étalée et
//      atténuée, puis on y dépose l'écume fraîche (sillage, gerbes, anneaux de retombée) ;
//   2) la scène dans une texture (échelle réglée selon l'appareil, tampon de profondeur 24 bits si possible) :
//      îles et décor, bateau, eau, ciel au fond, puis les gouttes ;
//   3) la recopie à l'écran, avec les filets de vitesse du turbo et l'éclair de palier.
// Aucune allocation par image. Si un shader ou un tampon est refusé, [failed] passe à vrai.
// ===========================================================================
internal class BoatGlView(ctx: Context, val renderer: BoatRenderer) : com.goodbrainrot.app.ui.PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)   // même configuration que les autres jeux GL de l'appli
        setPreserveEGLContextOnPause(true)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
}

internal class BoatRenderer(private val world: BoatWorld) : GLSurfaceView.Renderer {
    @Volatile var failed = false
        private set
    /** Échelle de rendu en cours (affichée dans le panneau de test). */
    @Volatile var scale = 1f
        private set
    /** Temps de calcul mesuré d'une image (processeur + carte graphique), affiché dans le panneau de test. */
    @Volatile var workMs = 0f
        private set
    /** Décalage de l'image (en demi-écrans) : garde le bateau visible quand le panneau de test est ouvert. */
    @Volatile var shiftX = 0f
    @Volatile var shiftY = 0f
    private var curSx = 0f; private var curSy = 0f

    companion object {
        const val TAG = "BoatGl"
        const val RINGS = 120
        const val SEGS = 108
        const val FOAM_N = 512
        const val FOAM_SIZE = 128f
        const val NEAR = 0.6f
        const val FAR = 1500f
        const val DET_N = 256
        const val STRIDE = BoatMeshBuilder.PACKED
        // géométrie construite une seule fois par processus (elle survit à une perte de contexte GL) ; celle du circuit, à chaque changement de circuit
        val boatData: FloatArray by lazy { BoatMeshes.boat() }
        val starData: FloatArray by lazy { BoatMeshes.starfish() }
        val boltData: FloatArray by lazy { BoatMeshes.bolt() }
        val sphereData: FloatArray by lazy { BoatMeshes.sphere() }
        val whaleData: FloatArray by lazy { BoatSeaLife.whale }
        val detailPixels: ByteArray by lazy { BoatMaps.detail(DET_N) }
        @Volatile private var place: Place? = null

        /** Ce qui dépend du circuit : décor, carte du relief, vie marine. */
        class Place(val course: BoatCourse) {
            val scenery: BoatChunks
            /** Relief vu de dessus : ombres portées et reflets des berges. */
            val relief: ByteArray
            init { val mesh = BoatMeshes.scenery(); relief = BoatMaps.relief(mesh, course.look.sun); scenery = BoatChunks(mesh) }
            val ground = BoatMaps.ground()
            // (la vie sous-marine appartient au lagon)
            val sea = if (course === BoatCourses.LAGOON) BoatSeaLife.small() else FloatArray(0)
        }

        /**
         * Prépare la géométrie sur un fil à part dès l'ouverture de l'écran (le fil de rendu compile les shaders pendant ce temps).
         * Le verrou de BoatTrack empêche de changer de circuit au milieu du travail.
         */
        fun prewarm(c: BoatCourse) {
            if (place?.course === c || BoatTrack.course !== c) return
            place = null
            Thread({
                detailPixels.size; boatData.size; starData.size; boltData.size; sphereData.size; whaleData.size; BoatProps.meshes.size
                synchronized(BoatTrack) { if (BoatTrack.course === c && place?.course !== c) { BoatTrack.ensure(); BoatPickups.ensure(); BoatItems.ensure(); place = Place(c) } }
            }, "boat-prewarm").apply { priority = Thread.NORM_PRIORITY - 1 }.start()
        }
    }

    /** Lumière du circuit : écrite dans les shaders quand on les compile. */
    private val course = BoatTrack.course
    private val look = course.look
    private var viewW = 1; private var viewH = 1
    private var fbW = 1; private var fbH = 1
    private var sceneFbo = 0; private var sceneTex = 0; private var sceneDepth = 0
    private val foamFbo = IntArray(2); private val foamTex = IntArray(2)
    private var foamSrc = 0; private var foamOx = 0f; private var foamOz = 0f; private var foamInit = false
    private var detailTex = 0; private var groundTex = 0; private var reliefTex = 0; private var fanVbo = 0; private var fanCount = 0
    private var waterVbo = 0; private var waterIbo = 0; private var waterCount = 0
    private var sceneryVbo = 0; private var sceneryCount = 0
    private var boatVbo = 0; private var boatCount = 0
    private var starVbo = 0; private var starCount = 0; private var boltVbo = 0; private var boltCount = 0; private var sphereVbo = 0; private var sphereCount = 0
    private var quadVbo = 0
    private val propVbo = IntArray(BoatProps.COUNT); private val propCount = IntArray(BoatProps.COUNT); private val shade = FloatArray(if (BoatTrack.course.look.lava) 32 else 16); private val stone = FloatArray(3)
    private var seaVbo = 0; private var seaCount = 0; private var whaleVbo = 0; private var whaleCount = 0

    // programmes et emplacements
    private var pWater = 0; private var wPos = 0; private var wVP = 0; private var wCamXZ = 0; private var wRight = 0; private var wFwd = 0
    private var wTime = 0; private var wDetail = 0; private var wGround = 0; private var wFoam = 0; private var wCam = 0; private var wRelief = 0
    /** Eau avec le reflet des berges ; l'autre, plus légère, prend le relais quand l'appareil peine. */
    private var rich = true; private var pRich = 0; private var pPlain = 0
    private var wGMap = 0; private var wFMap = 0; private var wBoat = 0
    private var pSky = 0; private var sPos = 0; private var sRight = 0; private var sUp = 0; private var sFwd = 0; private var sTan = 0
    private var sDetail = 0; private var sTime = 0; private var sShift = 0
    private var pLit = 0; private var lPos = 0; private var lNrm = 0; private var lCol = 0; private var lAnc = 0; private var lVP = 0
    private var lModel = 0; private var lTime = 0; private var lDetail = 0; private var lRelief = 0; private var lGMap = 0; private var lCam = 0; private var lMat = 0; private var lGlow = 0; private var lBurst = 0
    private var pBub = 0; private var buPos = 0; private var buVP = 0; private var buBub = 0; private var buCam = 0; private var buSun = 0; private var buTime = 0; private var buFade = 0
    private var pPart = 0; private var ptPos = 0; private var ptSize = 0; private var ptCol = 0; private var ptVP = 0; private var ptPx = 0; private var ptKs = 0; private var ptDetail = 0
    private var pFade = 0; private var fPos = 0; private var fTex = 0; private var fShift = 0; private var fPar = 0; private var fTexel = 0
    private var pStamp = 0; private var stPos = 0; private var stUv = 0; private var stPar = 0
    private var pSea = 0; private var sePos = 0; private var seNrm = 0; private var seCol = 0; private var seOrb = 0; private var seMov = 0
    private var seVP = 0; private var seWhale = 0; private var seTime = 0; private var seCam = 0; private var seUnder = 0; private var seDetail = 0
    private val whalePose = FloatArray(5); private val whaleM = FloatArray(32)
    private var pBlit = 0; private var bPos = 0; private var bTex = 0; private var bDetail = 0; private var bFx = 0; private var bTint = 0; private var bAspect = 0; private var bCenter = 0

    private val proj = FloatArray(16); private val view = FloatArray(16); private val vp = FloatArray(16)
    private val model = FloatArray(16); private val ident = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private val partBuf: FloatBuffer = ByteBuffer.allocateDirect(BoatWorld.MAXP * 10 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val partArr = FloatArray(BoatWorld.MAXP * 10)
    private val stampBuf: FloatBuffer = ByteBuffer.allocateDirect(BoatWorld.MAXS * 6 * 6 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val stampArr = FloatArray(BoatWorld.MAXS * 6 * 6)

    private var lastNs = 0L
    private var frameNo = 0; private var slowN = 0; private var fastN = 0; private var skip = true; private var ups = 0; private var startScale = 1f
    private var workAcc = 0f; private var workN = 0
    private var depth24 = false

    // ------------------------------------------------------------------ création
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        failed = false; foamInit = false; sceneFbo = 0; lastNs = 0L
        depth24 = (GLES20.glGetString(GLES20.GL_EXTENSIONS) ?: "").contains("GL_OES_depth24")
        loader.clear(); programs(); shapesAsked = false
    }
    /** Tout se prépare un petit pas par image (voir GlLoader) ; la course attend. */
    private val loader = com.goodbrainrot.app.ui.GlLoader(TAG)
    private var shapesAsked = false
    private var scenery: BoatChunks? = null
    /** Images et maillages, une fois calculés par [prewarm] : les attendre ici figerait l'appli si l'enfant repart. Vrai quand tout est demandé. */
    private fun shapes(): Boolean {
        if (shapesAsked) return true
        val pl = place ?: return false
        shapesAsked = true
        scenery = pl.scenery
        loader.add { detailTex = buildDetail() }
        loader.add { groundTex = buildGround(pl.ground) }
        loader.add { reliefTex = buildRelief(pl.relief) }
        loader.add { val d = BoatFleet.fan(); fanVbo = packedVbo(BoatMeshBuilder.packed(d)); fanCount = d.size / BoatMeshBuilder.STRIDE }
        loader.add { buildWater() }
        // (le décor est gros : par morceaux)
        val all = pl.scenery.data.capacity(); val part = 2 shl 20
        loader.add { sceneryVbo = emptyVbo(all); sceneryCount = pl.scenery.vertices }
        for (at in 0 until all step part) loader.add { fill(sceneryVbo, pl.scenery.data, at, min(part, all - at)) }
        loader.add { boatVbo = packedVbo(BoatMeshBuilder.packed(boatData)); boatCount = boatData.size / BoatMeshBuilder.STRIDE }
        for (k in 0 until BoatProps.COUNT) loader.add { val d = BoatProps.meshes[k]; propVbo[k] = packedVbo(BoatMeshBuilder.packed(d)); propCount[k] = d.size / BoatMeshBuilder.STRIDE }
        loader.add { starVbo = packedVbo(BoatMeshBuilder.packed(starData)); starCount = starData.size / BoatMeshBuilder.STRIDE }
        loader.add { boltVbo = packedVbo(BoatMeshBuilder.packed(boltData)); boltCount = boltData.size / BoatMeshBuilder.STRIDE }
        loader.add { sphereVbo = packedVbo(BoatMeshBuilder.packed(sphereData)); sphereCount = sphereData.size / BoatMeshBuilder.STRIDE }
        loader.add { seaVbo = staticVbo(pl.sea); seaCount = pl.sea.size / BoatSeaLife.STRIDE }
        loader.add { whaleVbo = staticVbo(whaleData); whaleCount = whaleData.size / BoatSeaLife.STRIDE }
        loader.add { quadVbo = staticVbo(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, -1f, 1f, 1f, -1f, 1f)); buildFoam() }
        return false
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
        val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) { val log = GLES20.glGetShaderInfoLog(s); GLES20.glDeleteShader(s); throw RuntimeException("shader: $log") }
        return s
    }

    private fun link(vs: String, fs: String): Int {
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vs)); GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) throw RuntimeException("link: " + GLES20.glGetProgramInfoLog(p))
        return p
    }

    private fun u(p: Int, n: String) = GLES20.glGetUniformLocation(p, n)
    private fun a(p: Int, n: String) = GLES20.glGetAttribLocation(p, n)

    /** Prend l'eau riche ou légère, et relit ses emplacements. */
    private fun waterProgram() {
        pWater = if (rich) pRich else pPlain
        wPos = a(pWater, "aLocal"); wVP = u(pWater, "uVP"); wCamXZ = u(pWater, "uCamXZ"); wRight = u(pWater, "uRight"); wFwd = u(pWater, "uFwd")
        wTime = u(pWater, "uTime"); wDetail = u(pWater, "uDetail"); wGround = u(pWater, "uGround"); wFoam = u(pWater, "uFoam"); wCam = u(pWater, "uCam")
        wRelief = u(pWater, "uRelief"); wGMap = u(pWater, "uGMap"); wFMap = u(pWater, "uFMap"); wBoat = u(pWater, "uBoat")
    }

    private fun programs() {
        loader.add {
            pRich = link(BoatShaders.waterVs(look), BoatShaders.waterFs(look, true))
        }
        loader.add { pPlain = link(BoatShaders.waterVs(look), BoatShaders.waterFs(look, false)); rich = !Quality.light; waterProgram() }
        loader.add {
            pSky = link(BoatShaders.SKY_VS, BoatShaders.skyFs(look))
            sPos = a(pSky, "aPos"); sRight = u(pSky, "uRightV"); sUp = u(pSky, "uUpV"); sFwd = u(pSky, "uFwdV"); sTan = u(pSky, "uTan")
            sDetail = u(pSky, "uDetail"); sTime = u(pSky, "uTime"); sShift = u(pSky, "uShift")
        }
        loader.add {
            pLit = link(BoatShaders.litVs(look), BoatShaders.litFs(look))
            lPos = a(pLit, "aPos"); lNrm = a(pLit, "aNrm"); lCol = a(pLit, "aCol"); lAnc = a(pLit, "aAnc"); lVP = u(pLit, "uVP")
            lModel = u(pLit, "uModel"); lTime = u(pLit, "uTime"); lDetail = u(pLit, "uDetail"); lRelief = u(pLit, "uRelief"); lGMap = u(pLit, "uGMap"); lCam = u(pLit, "uCam"); lMat = u(pLit, "uMat"); lGlow = u(pLit, "uGlow"); if (look.lava) lBurst = u(pLit, "uBurst")
        }
        loader.add {
            pBub = link(BoatShaders.BUBBLE_VS, BoatShaders.BUBBLE_FS)
            buPos = a(pBub, "aPos"); buVP = u(pBub, "uVP"); buBub = u(pBub, "uBub"); buCam = u(pBub, "uCam"); buSun = u(pBub, "uSun"); buTime = u(pBub, "uTime"); buFade = u(pBub, "uFade")
        }
        loader.add {
            pPart = link(BoatShaders.PART_VS, BoatShaders.PART_FS)
            ptPos = a(pPart, "aPos"); ptSize = a(pPart, "aSize"); ptCol = a(pPart, "aCol"); ptVP = u(pPart, "uVP"); ptPx = u(pPart, "uPx"); ptKs = a(pPart, "aKs"); ptDetail = u(pPart, "uDetail")
        }
        loader.add {
            pFade = link(BoatShaders.QUAD_VS, BoatShaders.FOAM_FADE_FS)
            fPos = a(pFade, "aPos"); fTex = u(pFade, "uTex"); fShift = u(pFade, "uShift"); fPar = u(pFade, "uPar"); fTexel = u(pFade, "uTexel")
        }
        loader.add {
            pStamp = link(BoatShaders.STAMP_VS, BoatShaders.STAMP_FS)
            stPos = a(pStamp, "aPos"); stUv = a(pStamp, "aUv"); stPar = a(pStamp, "aPar")
        }
        loader.add {
            pSea = link(BoatShaders.SEA_VS, BoatShaders.seaFs(look))
            sePos = a(pSea, "aPos"); seNrm = a(pSea, "aNrm"); seCol = a(pSea, "aCol"); seOrb = a(pSea, "aOrb"); seMov = a(pSea, "aMov")
            seVP = u(pSea, "uVP"); seWhale = u(pSea, "uWhale"); seTime = u(pSea, "uTime"); seCam = u(pSea, "uCam"); seUnder = u(pSea, "uUnder"); seDetail = u(pSea, "uDetail")
        }
        loader.add {
            pBlit = link(BoatShaders.QUAD_VS, BoatShaders.BLIT_FS)
            bPos = a(pBlit, "aPos"); bTex = u(pBlit, "uTex"); bDetail = u(pBlit, "uDetail"); bFx = u(pBlit, "uFx"); bTint = u(pBlit, "uTint"); bAspect = u(pBlit, "uAspect"); bCenter = u(pBlit, "uCenter")
        }
    }

    private fun staticVbo(data: FloatArray): Int {
        val id = IntArray(1); GLES20.glGenBuffers(1, id, 0)
        val fb = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fb.put(data).position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, fb, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        return id[0]
    }

    private fun packedVbo(data: ByteBuffer): Int {
        val id = IntArray(1); GLES20.glGenBuffers(1, id, 0)
        data.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.capacity(), data, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        return id[0]
    }

    private fun emptyVbo(size: Int): Int {
        val id = IntArray(1); GLES20.glGenBuffers(1, id, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id[0]); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, size, null, GLES20.GL_STATIC_DRAW); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        return id[0]
    }
    private fun fill(vbo: Int, data: ByteBuffer, at: Int, size: Int) {
        data.position(at); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo); GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, at, size, data); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0); data.position(0)
    }

    /** Attributs du programme éclairé, pour le tampon lié (sommets compacts de BoatMeshBuilder.pack). */
    private fun litAttribs() {
        GLES20.glEnableVertexAttribArray(lPos); GLES20.glVertexAttribPointer(lPos, 3, GLES20.GL_FLOAT, false, STRIDE, 0)
        GLES20.glEnableVertexAttribArray(lNrm); GLES20.glVertexAttribPointer(lNrm, 4, GLES20.GL_BYTE, true, STRIDE, 12)
        GLES20.glEnableVertexAttribArray(lCol); GLES20.glVertexAttribPointer(lCol, 3, GLES20.GL_UNSIGNED_BYTE, true, STRIDE, 16)
        GLES20.glEnableVertexAttribArray(lAnc); GLES20.glVertexAttribPointer(lAnc, 2, GLES20.GL_FLOAT, false, STRIDE, 20)
    }

    /** Maillage de l'eau : éventail d'anneaux autour de la caméra, serrés près d'elle, de plus en plus larges vers l'horizon. */
    private fun buildWater() {
        val nv = (RINGS + 1) * (SEGS + 1)
        val v = FloatArray(nv * 2)
        var o = 0
        for (i in 0..RINGS) {
            val r = 1.2f * (1400f / 1.2f).pow(i.toFloat() / RINGS)
            for (j in 0..SEGS) {
                val ang = (-118f + 236f * j / SEGS) * PI.toFloat() / 180f
                v[o++] = sin(ang) * r; v[o++] = cos(ang) * r
            }
        }
        waterVbo = staticVbo(v)
        val idx = ShortArray(RINGS * SEGS * 6)
        o = 0
        for (i in 0 until RINGS) for (j in 0 until SEGS) {
            val a0 = i * (SEGS + 1) + j; val a1 = a0 + 1; val b0 = a0 + SEGS + 1; val b1 = b0 + 1
            idx[o++] = a0.toShort(); idx[o++] = b0.toShort(); idx[o++] = b1.toShort()
            idx[o++] = a0.toShort(); idx[o++] = b1.toShort(); idx[o++] = a1.toShort()
        }
        waterCount = idx.size
        val sb: ShortBuffer = ByteBuffer.allocateDirect(idx.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        sb.put(idx).position(0)
        val id = IntArray(1); GLES20.glGenBuffers(1, id, 0); waterIbo = id[0]
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, waterIbo)
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, idx.size * 2, sb, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun tex(n: Int, data: ByteBuffer?, repeat: Boolean, mip: Boolean): Int {
        val id = IntArray(1); GLES20.glGenTextures(1, id, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0])
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, n, n, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, data)
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, if (mip) GLES20.GL_LINEAR_MIPMAP_LINEAR else GLES20.GL_LINEAR)
        if (mip) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        return id[0]
    }

    private fun buildDetail(): Int {
        val buf = ByteBuffer.allocateDirect(detailPixels.size)
        buf.put(detailPixels).position(0)
        return tex(DET_N, buf, true, true)
    }

    private fun buildGround(px: ByteArray): Int {
        val buf = ByteBuffer.allocateDirect(px.size)
        buf.put(px).position(0)
        return tex(BoatTrack.MAP_N, buf, false, false)
    }

    /** Relief : deux octets par case (altitude de l'ombre, hauteur du sol). */
    private fun buildRelief(px: ByteArray): Int {
        val buf = ByteBuffer.allocateDirect(px.size); buf.put(px).position(0)
        val id = IntArray(1); GLES20.glGenTextures(1, id, 0); val n = BoatTrack.MAP_N
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0])
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE_ALPHA, n, n, 0, GLES20.GL_LUMINANCE_ALPHA, GLES20.GL_UNSIGNED_BYTE, buf)
        for (w in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, w, GLES20.GL_CLAMP_TO_EDGE)
        for (f in intArrayOf(GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_TEXTURE_MIN_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, f, GLES20.GL_LINEAR)
        return id[0]
    }

    private fun buildFoam() {
        GLES20.glGenFramebuffers(2, foamFbo, 0)
        for (i in 0 until 2) {
            foamTex[i] = tex(FOAM_N, null, false, false)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, foamFbo[i])
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, foamTex[i], 0)
            if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) throw RuntimeException("foam fbo")
            GLES20.glClearColor(0f, 0f, 0f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        viewW = max(w, 1); viewH = max(h, 1); world.aspect = viewW.toFloat() / viewH
        // échelle de départ : plein écran jusqu'à ~1,6 Mpx, sinon 3/4 (l'adaptation fait le reste)
        scale = if (Quality.light) 0.625f else if (viewW.toLong() * viewH > 1_700_000L && !Quality.fine) 0.75f else 1f
        startScale = scale; skip = true; ups = 0; workAcc = 0f; workN = 0; slowN = 0; fastN = 0
        if (!failed) try { sceneTarget() } catch (e: Throwable) { Log.e(TAG, "target", e); sceneFbo = 0 }
    }

    private fun sceneTarget() {
        if (sceneFbo != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(sceneFbo), 0); GLES20.glDeleteTextures(1, intArrayOf(sceneTex), 0)
            GLES20.glDeleteRenderbuffers(1, intArrayOf(sceneDepth), 0); sceneFbo = 0
        }
        fbW = max((viewW * scale).toInt(), 16); fbH = max((viewH * scale).toInt(), 16)
        val id = IntArray(1)
        GLES20.glGenTextures(1, id, 0); sceneTex = id[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneTex)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, fbW, fbH, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glGenFramebuffers(1, id, 0); val fbo = id[0]
        GLES20.glGenRenderbuffers(1, id, 0); sceneDepth = id[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, sceneTex, 0)
        var ok = false
        // profondeur 24 bits si l'appareil la propose (l'horizon est à plus d'un kilomètre), sinon 16
        for (fmt in if (depth24) intArrayOf(0x81A6, GLES20.GL_DEPTH_COMPONENT16) else intArrayOf(GLES20.GL_DEPTH_COMPONENT16)) {
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, sceneDepth)
            GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, fmt, fbW, fbH)
            GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, sceneDepth)
            GLES20.glGetError()
            if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE) { ok = true; break }
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (ok) sceneFbo = fbo else { fbW = viewW; fbH = viewH; Log.w(TAG, "scene target refused: direct rendering") }
    }

    // ------------------------------------------------------------------ une image
    override fun onDrawFrame(gl: GL10?) {
        if (!failed) try {
            if (loader.step() || !shapes()) { lastNs = 0L; GLES20.glClearColor(0.76f, 0.91f, 0.98f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); return }
        } catch (e: Throwable) { Log.e(TAG, "init", e); failed = true }
        val now = com.goodbrainrot.app.ui.FramePacer.playTime()
        val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0.001f, 0.1f)
        lastNs = now
        world.step(dt)
        if (failed) { GLES20.glClearColor(0.1f, 0.45f, 0.6f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); return }
        // une image sur vingt est chronométrée pour de bon (processeur + carte graphique, travail terminé)
        val sample = ++frameNo % 20 == 0
        var t0 = 0L
        if (sample) { GLES20.glFinish(); t0 = System.nanoTime() }
        try { frame(dt) } catch (e: Throwable) { Log.e(TAG, "frame", e); failed = true }
        if (sample) {
            GLES20.glFinish()
            adapt((System.nanoTime() - t0) / 1e6f)
        }
    }

    /**
     * Qualité adaptative. On juge sur le temps de calcul mesuré d'une image, pas sur la cadence : un à-coup
     * du système ou une autre appli gourmande ne doit pas dégrader l'image. Huit mesures de suite trop
     * longues : l'échelle de rendu descend d'un cran ; huit mesures très courtes : elle remonte (deux fois au plus).
     */
    private fun adapt(ms: Float) {
        val forced = BoatTuning.renderScale.let { if (it < 0.45f) 0f else (it * 8f + 0.5f).toInt() / 8f }
        if (forced > 0f) {
            if (forced != scale && sceneFbo != 0) { scale = forced; try { sceneTarget() } catch (e: Throwable) { sceneFbo = 0 } }
        }
        if (world.paused) return
        workAcc += ms; workN++
        if (ms > 12.5f) slowN++
        if (ms < 5.5f) fastN++
        if (workN < 8) return
        workMs = workAcc / workN
        Log.i(TAG, "frame work ${"%.1f".format(java.util.Locale.US, workMs)} ms, scale $scale, ${fbW}x$fbH")
        val slow = slowN >= 6; val fast = fastN == 8
        workAcc = 0f; workN = 0; slowN = 0; fastN = 0
        if (forced > 0f || sceneFbo == 0 || skip) { skip = false; return }
        // (d'abord le reflet des berges, ensuite seulement la finesse de l'image)
        if (slow && rich && !Quality.fine) { rich = false; waterProgram(); skip = true; return }
        if (slow && scale > 0.5f && !Quality.fine) scale = max(0.5f, scale - 0.125f)
        else if (fast && scale < startScale && ups < 2) { scale = min(startScale, scale + 0.125f); ups++ }
        else return
        try { sceneTarget() } catch (e: Throwable) { sceneFbo = 0 }
        skip = true
    }

    private fun frame(dt: Float) {
        val w = world
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        foamPass(dt)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sceneFbo)
        GLES20.glViewport(0, 0, fbW, fbH)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthFunc(GLES20.GL_LEQUAL); GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
        // (alpha 0 : la passe sous-marine y écrit la part de chaque pixel qui transparaît à travers l'eau)
        GLES20.glClearColor(look.fog[0], look.fog[1], look.fog[2], 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // caméra
        val aspect = fbW.toFloat() / fbH
        val fovy = (if (aspect < 1f) 66f else 50f) + w.camFov
        Matrix.perspectiveM(proj, 0, fovy, aspect, NEAR, FAR)
        val ks = min(1f, dt * 6f)
        curSx += (shiftX - curSx) * ks; curSy += (shiftY - curSy) * ks
        proj[8] = -curSx; proj[9] = -curSy
        var fx = w.tgtX - w.camX; var fy = w.tgtY - w.camY; var fz = w.tgtZ - w.camZ
        val fl = max(sqrt(fx * fx + fy * fy + fz * fz), 1e-5f); fx /= fl; fy /= fl; fz /= fl
        var rx = -fz; var rz = fx
        val rl = max(sqrt(rx * rx + rz * rz), 1e-5f); rx /= rl; rz /= rl
        // haut = droite × avant, puis roulis de la caméra
        var ux = -rz * fy; var uy = rz * fx - rx * fz; var uz = rx * fy
        val cr = cos(w.camRoll); val sr = sin(w.camRoll)
        val r2x = rx * cr - ux * sr; val r2y = -uy * sr; val r2z = rz * cr - uz * sr
        ux = ux * cr + rx * sr; uy = uy * cr; uz = uz * cr + rz * sr
        Matrix.setLookAtM(view, 0, w.camX, w.camY, w.camZ, w.camX + fx, w.camY + fy, w.camZ + fz, ux, uy, uz)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        val th = tan(fovy * PI.toFloat() / 360f)

        // --- la vie sous l'eau d'abord, puis on oublie sa profondeur : l'eau la recouvrira en transparence
        if (course === BoatCourses.LAGOON) seaLife(true, fx, fz)
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)

        // --- décor puis bateau
        GLES20.glUseProgram(pLit)
        GLES20.glUniformMatrix4fv(lVP, 1, false, vp, 0)
        GLES20.glUniform1f(lTime, w.time)
        GLES20.glUniform4f(lGMap, BoatTrack.mapX0, BoatTrack.mapZ0, 1f / BoatTrack.mapSize, 0f)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, reliefTex); GLES20.glUniform1i(lRelief, 3)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, detailTex); GLES20.glUniform1i(lDetail, 0)
        GLES20.glUniform3f(lCam, w.camX, w.camY, w.camZ)
        GLES20.glUniformMatrix4fv(lModel, 1, false, ident, 0)
        GLES20.glUniform2f(lMat, 0f, 1f)
        if (look.lava) GLES20.glUniform1f(lBurst, w.burstGlow)
        GLES20.glUniform3f(lGlow, 0f, 0f, 0f)
        sceneryDraw()
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, w.x, w.y + 0.07f, w.z)
        Matrix.rotateM(model, 0, w.yaw * 57.29578f, 0f, 1f, 0f)
        Matrix.rotateM(model, 0, -w.pitch * 57.29578f, 1f, 0f, 0f)
        Matrix.rotateM(model, 0, w.roll * 57.29578f, 0f, 0f, 1f)
        GLES20.glUniformMatrix4fv(lModel, 1, false, model, 0)
        GLES20.glUniform2f(lMat, 0.55f, 0f); warm(w.glow)
        litMesh(boatVbo, boatCount)
        w.race?.let { race(it, fx, fz) }
        if (!w.podium.on) pickups(fx, fz)
        GLES20.glDisableVertexAttribArray(lPos); GLES20.glDisableVertexAttribArray(lNrm); GLES20.glDisableVertexAttribArray(lCol); GLES20.glDisableVertexAttribArray(lAnc)

        // --- eau
        GLES20.glUseProgram(pWater)
        GLES20.glUniformMatrix4fv(wVP, 1, false, vp, 0)
        GLES20.glUniform2f(wCamXZ, w.camX, w.camZ)
        GLES20.glUniform2f(wRight, rx, rz)
        GLES20.glUniform2f(wFwd, rz, -rx)
        GLES20.glUniform1f(wTime, w.time)
        GLES20.glUniform3f(wCam, w.camX, w.camY, w.camZ)
        GLES20.glUniform4f(wGMap, BoatTrack.mapX0, BoatTrack.mapZ0, 1f / BoatTrack.mapSize, 0f)
        GLES20.glUniform4f(wFMap, foamOx, foamOz, 1f / FOAM_SIZE, 0f)
        shade.fill(0f); shade[0] = w.x; shade[1] = w.z; shade[2] = if (w.airborne) 0.55f else 1f
        w.race?.rivals?.let { rs -> for (k in rs.indices) { val r = rs[k]; shade[k * 4 + 4] = r.x; shade[k * 4 + 5] = r.z; shade[k * 4 + 6] = if (r.airborne) 0.55f else 1f } }
        w.bombs?.let { v -> for (k in 0 until BoatBombs.MAX) { val o = 16 + k * 4; shade[o] = v.x[k]; shade[o + 1] = v.z[k]; shade[o + 2] = v.shade(k); shade[o + 3] = max(v.ring(k), 0.1f) } }
        GLES20.glUniform4fv(wBoat, shade.size / 4, shade, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, detailTex); GLES20.glUniform1i(wDetail, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, groundTex); GLES20.glUniform1i(wGround, 1)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, foamTex[foamSrc]); GLES20.glUniform1i(wFoam, 2)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, reliefTex); GLES20.glUniform1i(wRelief, 3)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, waterVbo)
        GLES20.glEnableVertexAttribArray(wPos)
        GLES20.glVertexAttribPointer(wPos, 2, GLES20.GL_FLOAT, false, 8, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, waterIbo)
        // l'eau couvre ce qui est dessous selon l'alpha déjà écrit (0 partout, sauf sur la vie marine)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE_MINUS_DST_ALPHA, GLES20.GL_DST_ALPHA)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, waterCount, GLES20.GL_UNSIGNED_SHORT, 0)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES20.glDisableVertexAttribArray(wPos)
        // dos et queue des baleines qui sortent de l'eau
        if (course === BoatCourses.LAGOON) seaLife(false, fx, fz)

        // --- ciel, tout au fond
        GLES20.glUseProgram(pSky)
        GLES20.glUniform3f(sRight, r2x, r2y, r2z); GLES20.glUniform3f(sUp, ux, uy, uz); GLES20.glUniform3f(sFwd, fx, fy, fz)
        GLES20.glUniform2f(sTan, th * aspect, th)
        GLES20.glUniform2f(sShift, curSx, curSy)
        GLES20.glUniform1f(sTime, w.time)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, detailTex); GLES20.glUniform1i(sDetail, 0)
        GLES20.glDepthMask(false)
        quad(sPos)
        // --- bulles turbo (transparentes), puis gouttes
        if (!w.podium.on) bubbles()
        particles(th)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDisable(GLES20.GL_BLEND)

        // --- à l'écran
        if (sceneFbo != 0) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, viewW, viewH)
            GLES20.glUseProgram(pBlit)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, detailTex); GLES20.glUniform1i(bDetail, 1)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneTex); GLES20.glUniform1i(bTex, 0)
            GLES20.glUniform4f(bFx, w.boost, w.time, w.flash, 0f)
            val lv = (if (w.flash > 0f) w.flashLevel else w.boostLevel).coerceIn(0, 3) * 3
            GLES20.glUniform3f(bTint, BoatWorld.LEVEL_COL[lv], BoatWorld.LEVEL_COL[lv + 1], BoatWorld.LEVEL_COL[lv + 2])
            GLES20.glUniform1f(bAspect, viewW.toFloat() / viewH)
            GLES20.glUniform2f(bCenter, 0.5f + curSx * 0.5f, 0.42f + curSy * 0.5f)
            quad(bPos)
        }
    }

    // ------------------------------------------------------------------ la course
    private val hull = FloatArray(16); private val part = FloatArray(16); private val local = FloatArray(16)
    private fun prop(k: Int, m: FloatArray) { GLES20.glUniformMatrix4fv(lModel, 1, false, m, 0); litMesh(propVbo[k], propCount[k]) }

    /** Adversaires, caisses et bonus en cours (programme éclairé déjà actif ; [model] : la pose du bateau de l'enfant). */
    private fun race(race: BoatRace, fx: Float, fz: Float) {
        val w = world; val t = w.time
        val show = w.podium.on
        System.arraycopy(model, 0, hull, 0, 16); if (!show) gear(race.me, t)
        for (r in race.rivals) {
            val dx = r.x - w.camX; val dz = r.z - w.camZ
            // (juste contre la caméra, il boucherait la vue)
            if (dx * dx + dz * dz < 3f * 3f || !visible(r.x, r.z, fx, fz, 420f)) continue
            Matrix.setIdentityM(hull, 0); Matrix.translateM(hull, 0, r.x, r.y + 0.07f, r.z)
            Matrix.rotateM(hull, 0, r.yaw * 57.29578f, 0f, 1f, 0f); Matrix.rotateM(hull, 0, -r.pitch * 57.29578f, 1f, 0f, 0f); Matrix.rotateM(hull, 0, r.roll * 57.29578f, 0f, 0f, 1f)
            if (look.lava) warm(BoatLava.glowAt(r.x, r.z))
            GLES20.glUniform2f(lMat, 0.40f, 0f); prop(r.number, hull)
            // l'hélice de l'aéroglisseur, plus vive en plein élan
            if (r.number == 0) {
                Matrix.translateM(part, 0, hull, 0, 0f, BoatFleet.FAN_Y, BoatFleet.FAN_Z); Matrix.rotateM(part, 0, (t * 1100f) % 360f, 0f, 0f, 1f)
                GLES20.glUniformMatrix4fv(lModel, 1, false, part, 0); litMesh(fanVbo, fanCount)
            }
            if (!show) gear(r, t)
        }
        if (look.lava) GLES20.glUniform3f(lGlow, 0f, 0f, 0f)
        if (show) { podium(w.podium, t); return }
        w.bombs?.let { v ->
            for (k in 0 until BoatBombs.MAX) if (v.t[k] >= 0f) {
                v.pose(k, stone); Matrix.setIdentityM(part, 0); Matrix.translateM(part, 0, stone[0], stone[1], stone[2])
                Matrix.rotateM(part, 0, t * 210f + k * 80f, 0.6f, 0.3f, 0.74f); Matrix.scaleM(part, 0, BoatBombs.SIZE, BoatBombs.SIZE, BoatBombs.SIZE); prop(BoatProps.STONE, part)
            }
        }
        GLES20.glUniform2f(lMat, 0.12f, 0f)
        for (k in 0 until BoatItems.n) {
            val back = race.crateWait[k]; if (back > 0.35f) continue
            val x = BoatItems.cx[k]; val z = BoatItems.cz[k]; if (!visible(x, z, fx, fz, 190f)) continue
            val s = 1f - back / 0.35f
            Matrix.setIdentityM(part, 0); Matrix.translateM(part, 0, x, BoatWaves.height(x, z, t) * 0.95f + 0.22f, z)
            Matrix.rotateM(part, 0, 6f * sin(t * 1.5f + k), 0f, 0f, 1f); Matrix.rotateM(part, 0, t * 26f + k * 37f, 0f, 1f, 0f); Matrix.scaleM(part, 0, s * 1.12f, s * 1.12f, s * 1.12f)
            prop(BoatProps.CRATE, part)
        }
        for (k in 0 until BoatItems.SOAP_MAX) {
            val left = race.soapT[k]; if (left <= 0f || !visible(race.soapX[k], race.soapZ[k], fx, fz, 190f)) continue
            val s = min(1f, min((BoatItems.SOAP_T - left) * 4f + 0.2f, left * 1.5f)) * (1f + 0.03f * sin(t * 3f + k))
            Matrix.setIdentityM(part, 0); Matrix.translateM(part, 0, race.soapX[k], BoatWaves.height(race.soapX[k], race.soapZ[k], t) - 0.02f, race.soapZ[k]); Matrix.scaleM(part, 0, s, s, s)
            prop(BoatProps.SUDS, part)
        }
        GLES20.glUniform2f(lMat, 0.45f, 0f)
        for (k in 0 until BoatItems.WAVE_MAX) {
            val left = race.waveT[k]; if (left <= 0f) continue
            val i = BoatTrack.at(race.waveM[k]); val x = BoatTrack.px[i] - BoatTrack.tz[i] * race.waveLat[k]; val z = BoatTrack.pz[i] + BoatTrack.tx[i] * race.waveLat[k]
            val s = min(1f, min((BoatItems.WAVE_T - left) * 3f, left * 2f))
            Matrix.setIdentityM(part, 0); Matrix.translateM(part, 0, x, 0.05f, z); Matrix.rotateM(part, 0, BoatTrack.heading(i) * 57.29578f, 0f, 1f, 0f); Matrix.scaleM(part, 0, 1f, max(s, 0.05f), 1f)
            prop(BoatProps.WAVE, part)
        }
    }

    /** Lueur orangée de la lave toute proche sur une coque. */
    private fun warm(g: Float) { if (look.lava) GLES20.glUniform3f(lGlow, 0.34f * g, 0.12f * g, 0.02f * g) }

    /** Le quai du podium, ses drapeaux, et les dauphins qui saluent le quatrième quand c'est l'enfant. */
    private fun podium(p: BoatPodium, t: Float) {
        GLES20.glUniform2f(lMat, 0.05f, 1f)
        Matrix.setIdentityM(hull, 0); Matrix.translateM(hull, 0, p.ox, 0f, p.oz); Matrix.rotateM(hull, 0, p.face * 57.29578f, 0f, 1f, 0f)
        val g = p.plan; prop(if (g === BoatPodium.TALL) BoatProps.PODIUM_TALL else BoatProps.PODIUM, hull)
        GLES20.glUniform2f(lMat, 0.05f, 0f)
        val q = g.poles
        for (i in q.indices step 3) {
            Matrix.translateM(part, 0, hull, 0, q[i], q[i + 2] - 0.04f, q[i + 1])
            Matrix.rotateM(part, 0, -24f + 14f * sin(t * 2.6f + i) + 6f * sin(t * 5.7f + i * 2f), 0f, 1f, 0f)
            Matrix.scaleM(part, 0, 1f, 1f, 1f + 0.8f * sin(t * 4.3f + i)); prop(BoatProps.FLAG, part)
        }
        if (p.child != 3) return
        GLES20.glUniform2f(lMat, 0.22f, 0f)
        for (e in -1..1 step 2) {
            // deux dauphins bondissent en arc, l'un après l'autre, de part et d'autre du bateau de l'enfant
            val u = (t * 0.72f + (if (e > 0) 0.5f else 0f)) % 1f; val a = u * 1.6f; if (a >= 1f) continue
            val lx = e * (if (g === BoatPodium.TALL) 4.3f - 1.9f * a else 5.6f - 2.6f * a); val lz = 7.2f; val x = p.wx(lx, lz); val z = p.wz(lx, lz)
            Matrix.setIdentityM(part, 0); Matrix.translateM(part, 0, x, -0.9f + 9.2f * a * (1f - a), z)
            Matrix.rotateM(part, 0, p.face * 57.29578f - e * 90f, 0f, 1f, 0f); Matrix.rotateM(part, 0, -62f + 124f * a, 1f, 0f, 0f)
            prop(BoatProps.DOLPHIN, part)
        }
    }

    /** Ce qu'un bateau porte en ce moment : grande bouée, ventilateur, dauphins ([hull] : sa pose). */
    private fun gear(b: BoatRacer, t: Float) {
        GLES20.glUniform2f(lMat, 0.22f, 0f)
        if (b.shield > 0f && (b.shield > 1.5f || (b.shield * 7f).toInt() % 2 == 0)) {
            val s = min(1f, (BoatItems.RING_T - b.shield) * 5f + 0.3f)
            Matrix.translateM(part, 0, hull, 0, 0f, 0.20f, 0.05f); Matrix.scaleM(part, 0, s, s, s); prop(BoatProps.FLOAT, part)
        }
        if (b.fan > 0f) {
            val s = min(1f, min((BoatItems.FAN_T - b.fan) * 6f + 0.2f, b.fan * 5f))
            Matrix.translateM(part, 0, hull, 0, 0f, 1.42f, -1.02f); Matrix.scaleM(part, 0, s, s, s); prop(BoatProps.STAND, part)
            Matrix.rotateM(part, 0, (t * 1300f) % 360f, 0f, 0f, 1f); prop(BoatProps.BLADES, part)
        }
        if (b.tow > 0f) for (e in -1..1 step 2) {
            // ils bondent en cadence devant l'étrave, dans l'axe de la route
            val u = t * 5.2f + (if (e > 0) 1.3f else 0f); val h = sin(u); val go = min(1f, min((BoatItems.TOW_T - b.tow) * 3f, b.tow * 3f))
            val fx = sin(b.vHead); val fz = cos(b.vHead); val ahead = 2.6f + 3.2f * go; val side = 1.25f * e
            val x = b.x + fx * ahead - fz * side; val z = b.z + fz * ahead + fx * side; val y = BoatWaves.height(x, z, t) - 0.30f + 0.85f * h
            Matrix.setIdentityM(part, 0); Matrix.translateM(part, 0, x, y, z); Matrix.rotateM(part, 0, b.vHead * 57.29578f, 0f, 1f, 0f); Matrix.rotateM(part, 0, -34f * cos(u), 1f, 0f, 0f)
            prop(BoatProps.DOLPHIN, part)
            // la corde, de l'étrave au dauphin
            val ax = b.x + fx * 1.7f; val az = b.z + fz * 1.7f; val ay = BoatWaves.height(b.x, b.z, t) + 0.75f; val dx = x - ax; val dy = y + 0.25f - ay; val dz = z - az; val l = max(sqrt(dx * dx + dy * dy + dz * dz), 0.1f)
            Matrix.setIdentityM(local, 0); Matrix.translateM(local, 0, ax, ay, az); Matrix.rotateM(local, 0, kotlin.math.atan2(dx, dz) * 57.29578f, 0f, 1f, 0f); Matrix.rotateM(local, 0, -kotlin.math.asin(dy / l) * 57.29578f, 1f, 0f, 0f); Matrix.scaleM(local, 0, 1f, 1f, l)
            prop(BoatProps.ROPE, local)
        }
    }

    // ------------------------------------------------------------------ à ramasser
    /** Étoiles de mer et éclairs des bulles (programme éclairé déjà actif). [fx], [fz] : regard de la caméra. */
    private fun pickups(fx: Float, fz: Float) {
        val w = world; val pk = BoatPickups; val t = w.time
        GLES20.glUniform2f(lMat, 0.95f, 0f)
        GLES20.glUniform3f(lGlow, 0.22f, 0.14f, 0.02f)
        for (i in 0 until pk.starN) {
            val on = w.starOn[i]
            val u = if (on) 0f else (t - w.starPopT[i]) / 0.32f
            if (u >= 1f) continue
            val x = pk.sx[i]; val z = pk.sz[i]
            if (!visible(x, z, fx, fz, 170f)) continue
            var s = BoatPickups.STAR_SIZE * (1f + 0.5f * u) * (1f - u * u)
            if (s < 0.01f) s = 0.01f
            val y = BoatWaves.height(x, z, t) + 0.05f + 2.4f * u
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, x, y, z)
            Matrix.rotateM(model, 0, t * 55f + i * 47f + u * 400f, 0f, 1f, 0f)
            Matrix.rotateM(model, 0, 7f * sin(t * 1.3f + i), 1f, 0f, 0f)
            Matrix.scaleM(model, 0, s, s, s)
            GLES20.glUniformMatrix4fv(lModel, 1, false, model, 0)
            litMesh(starVbo, starCount)
        }
        GLES20.glUniform3f(lGlow, 0.30f, 0.24f, 0.02f)
        for (i in 0 until pk.bubN) {
            if (w.bubWait[i] > 0f) continue
            val x = pk.bx[i]; val z = pk.bz[i]
            if (!visible(x, z, fx, fz, 200f)) continue
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, x, bubbleY(i, x, z, t), z)
            Matrix.rotateM(model, 0, t * 95f, 0f, 1f, 0f)
            Matrix.scaleM(model, 0, 0.95f, 0.95f, 0.95f)
            GLES20.glUniformMatrix4fv(lModel, 1, false, model, 0)
            litMesh(boltVbo, boltCount)
        }
        GLES20.glUniform3f(lGlow, 0f, 0f, 0f)
    }

    /**
     * [under] : tout le petit peuple + les baleines, avec leur part de transparence en alpha (passe dessinée en premier).
     * Sinon : seulement ce qui dépasse de la surface (baleines qui remontent), opaque, après l'eau.
     */
    private fun seaLife(under: Boolean, fx: Float, fz: Float) {
        val w = world; val t = w.time
        var whales = 0
        for (k in 0 until 2) {
            BoatSeaLife.whalePose(k, t, whalePose)
            val dx = whalePose[0] - w.camX; val dz = whalePose[2] - w.camZ
            if (dx * dx + dz * dz > 380f * 380f || dx * fx + dz * fz < -20f) continue
            if (!under && whalePose[1] < -2.3f && whalePose[4] < 0.2f) continue
            val m = k * 16
            Matrix.setIdentityM(whaleM, m)
            Matrix.translateM(whaleM, m, whalePose[0], whalePose[1], whalePose[2])
            Matrix.rotateM(whaleM, m, whalePose[3] * 57.29578f, 0f, 1f, 0f)
            Matrix.rotateM(whaleM, m, whalePose[4] * 57.29578f, 1f, 0f, 0f)
            whales = whales or (1 shl k)
        }
        if (!under && whales == 0) return
        GLES20.glUseProgram(pSea)
        GLES20.glUniformMatrix4fv(seVP, 1, false, vp, 0)
        GLES20.glUniform1f(seTime, t)
        GLES20.glUniform3f(seCam, w.camX, w.camY, w.camZ)
        GLES20.glUniform1f(seUnder, if (under) 1f else 0f)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, detailTex); GLES20.glUniform1i(seDetail, 0)
        GLES20.glEnableVertexAttribArray(sePos); GLES20.glEnableVertexAttribArray(seNrm); GLES20.glEnableVertexAttribArray(seCol)
        GLES20.glEnableVertexAttribArray(seOrb); GLES20.glEnableVertexAttribArray(seMov)
        if (under) {
            GLES20.glUniformMatrix4fv(seWhale, 1, false, ident, 0)
            seaMesh(seaVbo); GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, seaCount)
        }
        if (whales != 0) {
            seaMesh(whaleVbo)
            for (k in 0 until 2) {
                if (whales and (1 shl k) == 0) continue
                GLES20.glUniformMatrix4fv(seWhale, 1, false, whaleM, k * 16)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, whaleCount)
            }
        }
        GLES20.glDisableVertexAttribArray(sePos); GLES20.glDisableVertexAttribArray(seNrm); GLES20.glDisableVertexAttribArray(seCol)
        GLES20.glDisableVertexAttribArray(seOrb); GLES20.glDisableVertexAttribArray(seMov)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun seaMesh(vbo: Int) {
        val st = BoatSeaLife.STRIDE * 4
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glVertexAttribPointer(sePos, 3, GLES20.GL_FLOAT, false, st, 0)
        GLES20.glVertexAttribPointer(seNrm, 3, GLES20.GL_FLOAT, false, st, 12)
        GLES20.glVertexAttribPointer(seCol, 3, GLES20.GL_FLOAT, false, st, 24)
        GLES20.glVertexAttribPointer(seOrb, 4, GLES20.GL_FLOAT, false, st, 36)
        GLES20.glVertexAttribPointer(seMov, 4, GLES20.GL_FLOAT, false, st, 52)
    }

    private fun bubbleY(i: Int, x: Float, z: Float, t: Float): Float =
        BoatWaves.height(x, z, t) * 0.6f + BoatPickups.BUB_Y + 0.18f * sin(t * 2.1f + i * 1.7f)

    private fun visible(x: Float, z: Float, fx: Float, fz: Float, far: Float): Boolean {
        val dx = x - world.camX; val dz = z - world.camZ
        if (dx * dx + dz * dz > far * far) return false
        return dx * fx + dz * fz > -4f
    }

    /** Film des bulles turbo : après le ciel, mélangé, sans écrire la profondeur. */
    private fun bubbles() {
        val w = world; val pk = BoatPickups; val t = w.time
        var first = true
        for (i in 0 until pk.bubN) {
            val pop = t - w.bubPopT[i]
            val present = w.bubWait[i] <= 0f
            if (!present && pop > 0.2f) continue
            val x = pk.bx[i]; val z = pk.bz[i]
            val dx = x - w.camX; val dz = z - w.camZ
            if (dx * dx + dz * dz > 200f * 200f) continue
            if (first) {
                first = false
                GLES20.glUseProgram(pBub)
                GLES20.glUniformMatrix4fv(buVP, 1, false, vp, 0)
                GLES20.glUniform3f(buCam, w.camX, w.camY, w.camZ)
                GLES20.glUniform3f(buSun, look.sun[0], look.sun[1], look.sun[2])
                GLES20.glUniform1f(buTime, t)
                GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, sphereVbo)
                GLES20.glEnableVertexAttribArray(buPos); GLES20.glVertexAttribPointer(buPos, 3, GLES20.GL_FLOAT, false, STRIDE, 0)
            }
            val u = if (present) 0f else pop / 0.2f
            // (petite respiration : le film n'est jamais parfaitement rond)
            val r = BoatPickups.BUB_SIZE * (1f + 0.035f * sin(t * 3.3f + i)) * (1f + 0.6f * u)
            GLES20.glUniform4f(buBub, x, bubbleY(i, x, z, t), z, r)
            GLES20.glUniform1f(buFade, 1f - u)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, sphereCount)
        }
        if (!first) {
            GLES20.glDisableVertexAttribArray(buPos)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
            GLES20.glDisable(GLES20.GL_BLEND)
        }
    }

    private fun litMesh(vbo: Int, count: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        litAttribs()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private val planes = FloatArray(20)

    /** Le lagon : seulement les carrés qui touchent le champ de la caméra (plans tirés de la matrice), voisins regroupés. */
    private fun sceneryDraw() {
        val ch = scenery ?: return
        for (k in 0 until 5) {            // gauche, droite, bas, haut, près
            val row = k / 2; val sg = if (k % 2 == 0) 1f else -1f
            val a = vp[3] + sg * vp[row]; val b = vp[7] + sg * vp[4 + row]; val c = vp[11] + sg * vp[8 + row]; val d = vp[15] + sg * vp[12 + row]
            val l = max(sqrt(a * a + b * b + c * c), 1e-6f)
            planes[k * 4] = a / l; planes[k * 4 + 1] = b / l; planes[k * 4 + 2] = c / l; planes[k * 4 + 3] = d / l
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, sceneryVbo)
        litAttribs()
        var from = -1; var to = 0
        for (i in 0 until ch.n) {
            var seen = true
            for (k in 0 until 5) {
                val a = planes[k * 4]; val b = planes[k * 4 + 1]; val c = planes[k * 4 + 2]
                if (a * ch.cx[i] + b * ch.cy[i] + c * ch.cz[i] + planes[k * 4 + 3] < -(abs(a) * ch.hx[i] + abs(b) * ch.hy[i] + abs(c) * ch.hz[i])) { seen = false; break }
            }
            if (seen) { if (from < 0) from = ch.first[i]; to = ch.first[i] + ch.count[i] }
            else if (from >= 0) { GLES20.glDrawArrays(GLES20.GL_TRIANGLES, from, to - from); from = -1 }
        }
        if (from >= 0) GLES20.glDrawArrays(GLES20.GL_TRIANGLES, from, to - from)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun quad(attr: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVbo)
        GLES20.glEnableVertexAttribArray(attr)
        GLES20.glVertexAttribPointer(attr, 2, GLES20.GL_FLOAT, false, 8, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glDisableVertexAttribArray(attr)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun particles(tanHalf: Float) {
        val w = world
        var n = 0; var o = 0
        for (i in 0 until BoatWorld.MAXP) {
            val ttl = w.pTtl[i]
            if (w.pLife[i] >= ttl) continue
            val u = w.pLife[i] / ttl
            val kind = w.pGlow[i]
            val puff = kind > 1.5f
            partArr[o++] = w.pX[i]; partArr[o++] = w.pY[i]; partArr[o++] = w.pZ[i]
            partArr[o++] = w.pSize[i] * (if (puff) 0.8f + 1.9f * u else if (kind > 0.5f) 2.6f - 1.2f * u else if (kind == BoatWorld.PAPER) 1f else 1f - 0.4f * u)
            partArr[o++] = w.pR[i]; partArr[o++] = w.pG[i]; partArr[o++] = w.pB[i]
            val paper = kind == BoatWorld.PAPER
            partArr[o++] = if (puff) (1f - u) * min(1f, u * 6f) * 0.50f else if (paper) min(1f, (1f - u) * 5f) else 0.30f + 0.70f * (1f - u * u)
            partArr[o++] = kind; partArr[o++] = if (paper) i * 1.7f + w.pLife[i] * (3f + i % 5) else (i * 0.61803f) % 1f
            n++
        }
        if (n == 0) return
        partBuf.position(0); partBuf.put(partArr, 0, o)
        GLES20.glUseProgram(pPart)
        GLES20.glUniformMatrix4fv(ptVP, 1, false, vp, 0)
        GLES20.glUniform1f(ptPx, fbH / (2f * tanHalf))
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, detailTex); GLES20.glUniform1i(ptDetail, 0)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        partBuf.position(0); GLES20.glEnableVertexAttribArray(ptPos); GLES20.glVertexAttribPointer(ptPos, 3, GLES20.GL_FLOAT, false, 40, partBuf)
        partBuf.position(3); GLES20.glEnableVertexAttribArray(ptSize); GLES20.glVertexAttribPointer(ptSize, 1, GLES20.GL_FLOAT, false, 40, partBuf)
        partBuf.position(4); GLES20.glEnableVertexAttribArray(ptCol); GLES20.glVertexAttribPointer(ptCol, 4, GLES20.GL_FLOAT, false, 40, partBuf)
        partBuf.position(8); GLES20.glEnableVertexAttribArray(ptKs); GLES20.glVertexAttribPointer(ptKs, 2, GLES20.GL_FLOAT, false, 40, partBuf)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, n)
        GLES20.glDisableVertexAttribArray(ptPos); GLES20.glDisableVertexAttribArray(ptSize); GLES20.glDisableVertexAttribArray(ptCol); GLES20.glDisableVertexAttribArray(ptKs)
    }

    /** Fait vivre la carte d'écume : recopie décalée + étalement + extinction, puis dépôt de l'écume fraîche. */
    private fun foamPass(dt: Float) {
        val w = world
        val texel = FOAM_SIZE / FOAM_N
        val ox = floor((w.x - FOAM_SIZE / 2f) / texel) * texel
        val oz = floor((w.z - FOAM_SIZE / 2f) / texel) * texel
        if (!foamInit) { foamOx = ox; foamOz = oz; foamInit = true }
        val dst = 1 - foamSrc
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, foamFbo[dst])
        GLES20.glViewport(0, 0, FOAM_N, FOAM_N)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(pFade)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, foamTex[foamSrc]); GLES20.glUniform1i(fTex, 0)
        GLES20.glUniform2f(fShift, (ox - foamOx) / FOAM_SIZE, (oz - foamOz) / FOAM_SIZE)
        val live = if (w.paused) 0f else dt
        GLES20.glUniform3f(fPar, live, 0f, min(live * 7f, 0.5f))
        GLES20.glUniform1f(fTexel, 1f / FOAM_N)
        quad(fPos)
        foamOx = ox; foamOz = oz; foamSrc = dst
        val n = w.stampN
        if (n > 0) {
            var o = 0
            for (i in 0 until n) {
                val cx = (w.sX[i] - ox) / FOAM_SIZE * 2f - 1f; val cy = (w.sZ[i] - oz) / FOAM_SIZE * 2f - 1f
                val r = w.sR[i] / FOAM_SIZE * 2f; val a = w.sA[i]; val k = w.sRing[i]
                o = sv(o, cx - r, cy - r, -1f, -1f, a, k); o = sv(o, cx + r, cy - r, 1f, -1f, a, k); o = sv(o, cx + r, cy + r, 1f, 1f, a, k)
                o = sv(o, cx - r, cy - r, -1f, -1f, a, k); o = sv(o, cx + r, cy + r, 1f, 1f, a, k); o = sv(o, cx - r, cy + r, -1f, 1f, a, k)
            }
            stampBuf.position(0); stampBuf.put(stampArr, 0, o)
            GLES20.glUseProgram(pStamp)
            GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
            stampBuf.position(0); GLES20.glEnableVertexAttribArray(stPos); GLES20.glVertexAttribPointer(stPos, 2, GLES20.GL_FLOAT, false, 24, stampBuf)
            stampBuf.position(2); GLES20.glEnableVertexAttribArray(stUv); GLES20.glVertexAttribPointer(stUv, 2, GLES20.GL_FLOAT, false, 24, stampBuf)
            stampBuf.position(4); GLES20.glEnableVertexAttribArray(stPar); GLES20.glVertexAttribPointer(stPar, 2, GLES20.GL_FLOAT, false, 24, stampBuf)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, n * 6)
            GLES20.glDisableVertexAttribArray(stPos); GLES20.glDisableVertexAttribArray(stUv); GLES20.glDisableVertexAttribArray(stPar)
            GLES20.glDisable(GLES20.GL_BLEND)
        }
    }

    private fun sv(o0: Int, x: Float, y: Float, u: Float, v: Float, a: Float, k: Float): Int {
        var o = o0
        stampArr[o++] = x; stampArr[o++] = y; stampArr[o++] = u; stampArr[o++] = v; stampArr[o++] = a; stampArr[o++] = k
        return o
    }
}
