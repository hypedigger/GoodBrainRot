package com.goodbrainrot.app.ui.garden

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Mini-moteur 3D OpenGL ES 2.0 pour « Jardinier Zen » : maillages éclairés
// (Lambert + ambiance), textures répétées, cartes alpha (feuillage), brouillard,
// caméra perspective avec projection / dé-projection écran <-> monde.
// ===========================================================================

internal class Vec3(var x: Float, var y: Float, var z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = Vec3(x * k, y * k, z * k)
    fun len() = sqrt(x * x + y * y + z * z)
    fun norm(): Vec3 { val l = len(); return if (l < 1e-6f) Vec3(0f, 1f, 0f) else Vec3(x / l, y / l, z / l) }
    fun lerp(o: Vec3, t: Float) = Vec3(x + (o.x - x) * t, y + (o.y - y) * t, z + (o.z - z) * t)
    fun copy() = Vec3(x, y, z)
}

/** Maillage statique en VBO : pos(3) nrm(3) uv(2). */
internal class GlMesh(data: FloatArray) {
    val count = data.size / 8
    private var vbo = 0
    private val buf: FloatBuffer = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(data).also { it.position(0) }
    fun upload() {
        if (vbo != 0) return
        val ids = IntArray(1); GLES20.glGenBuffers(1, ids, 0); vbo = ids[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        buf.position(0)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, buf.capacity() * 4, buf, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }
    fun bind(aPos: Int, aNrm: Int, aUV: Int) {
        upload()
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 32, 0)
        GLES20.glVertexAttribPointer(aNrm, 3, GLES20.GL_FLOAT, false, 32, 12)
        GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, 32, 24)
    }
    fun invalidate() { vbo = 0 }
}

/** Constructeurs de maillages (triangles, sens direct, normales lissées ou plates). */
internal object Meshes {
    private class B { val d = ArrayList<Float>(4096)
        fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, w: Float) { d.add(x); d.add(y); d.add(z); d.add(nx); d.add(ny); d.add(nz); d.add(u); d.add(w) }
        fun build() = GlMesh(d.toFloatArray()) }

    /** Cylindre unité : rayon 1 en bas (y=0) et rayon [topScale] en haut (y=1). */
    fun cylinder(seg: Int = 12, topScale: Float = 1f, capped: Boolean = true): GlMesh {
        val b = B()
        for (i in 0 until seg) {
            val a0 = i * 2f * PI.toFloat() / seg; val a1 = (i + 1) * 2f * PI.toFloat() / seg
            val c0 = cos(a0); val s0 = sin(a0); val c1 = cos(a1); val s1 = sin(a1)
            val u0 = i.toFloat() / seg; val u1 = (i + 1f) / seg
            b.v(c0, 0f, s0, c0, 0f, s0, u0, 1f); b.v(c1, 0f, s1, c1, 0f, s1, u1, 1f); b.v(c1 * topScale, 1f, s1 * topScale, c1, 0f, s1, u1, 0f)
            b.v(c0, 0f, s0, c0, 0f, s0, u0, 1f); b.v(c1 * topScale, 1f, s1 * topScale, c1, 0f, s1, u1, 0f); b.v(c0 * topScale, 1f, s0 * topScale, c0, 0f, s0, u0, 0f)
            if (capped) {
                b.v(0f, 1f, 0f, 0f, 1f, 0f, 0.5f, 0.5f); b.v(c1 * topScale, 1f, s1 * topScale, 0f, 1f, 0f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f); b.v(c0 * topScale, 1f, s0 * topScale, 0f, 1f, 0f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f)
                b.v(0f, 0f, 0f, 0f, -1f, 0f, 0.5f, 0.5f); b.v(c0, 0f, s0, 0f, -1f, 0f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f); b.v(c1, 0f, s1, 0f, -1f, 0f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f)
            }
        }
        return b.build()
    }

    fun sphere(lat: Int = 10, lon: Int = 14): GlMesh {
        val b = B()
        for (i in 0 until lat) {
            val t0 = PI.toFloat() * i / lat; val t1 = PI.toFloat() * (i + 1) / lat
            for (j in 0 until lon) {
                val p0 = 2f * PI.toFloat() * j / lon; val p1 = 2f * PI.toFloat() * (j + 1) / lon
                fun pt(t: Float, p: Float) = floatArrayOf(sin(t) * cos(p), cos(t), sin(t) * sin(p))
                val a = pt(t0, p0); val c = pt(t0, p1); val d = pt(t1, p1); val e = pt(t1, p0)
                fun put(q: FloatArray, u: Float, w: Float) = b.v(q[0], q[1], q[2], q[0], q[1], q[2], u, w)
                put(a, j / lon.toFloat(), i / lat.toFloat()); put(e, j / lon.toFloat(), (i + 1f) / lat); put(d, (j + 1f) / lon, (i + 1f) / lat)
                put(a, j / lon.toFloat(), i / lat.toFloat()); put(d, (j + 1f) / lon, (i + 1f) / lat); put(c, (j + 1f) / lon, i / lat.toFloat())
            }
        }
        return b.build()
    }

    /** Boîte centrée, dimensions 1. */
    fun box(): GlMesh {
        val b = B()
        fun face(nx: Float, ny: Float, nz: Float, ux: Float, uy: Float, uz: Float, vx: Float, vy: Float, vz: Float) {
            val cx = nx * 0.5f; val cy = ny * 0.5f; val cz = nz * 0.5f
            fun p(s: Float, t: Float) = floatArrayOf(cx + ux * s * 0.5f + vx * t * 0.5f, cy + uy * s * 0.5f + vy * t * 0.5f, cz + uz * s * 0.5f + vz * t * 0.5f)
            val a = p(-1f, -1f); val c = p(1f, -1f); val d = p(1f, 1f); val e = p(-1f, 1f)
            b.v(a[0], a[1], a[2], nx, ny, nz, 0f, 1f); b.v(c[0], c[1], c[2], nx, ny, nz, 1f, 1f); b.v(d[0], d[1], d[2], nx, ny, nz, 1f, 0f)
            b.v(a[0], a[1], a[2], nx, ny, nz, 0f, 1f); b.v(d[0], d[1], d[2], nx, ny, nz, 1f, 0f); b.v(e[0], e[1], e[2], nx, ny, nz, 0f, 0f)
        }
        face(0f, 0f, 1f, 1f, 0f, 0f, 0f, 1f, 0f); face(0f, 0f, -1f, -1f, 0f, 0f, 0f, 1f, 0f)
        face(1f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f); face(-1f, 0f, 0f, 0f, 0f, 1f, 0f, 1f, 0f)
        face(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, -1f); face(0f, -1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
        return b.build()
    }

    /** Carte verticale unité (largeur 1 centrée, hauteur 1 depuis y=0), face +z. */
    fun card(): GlMesh {
        val b = B()
        b.v(-0.5f, 0f, 0f, 0f, 0f, 1f, 0f, 1f); b.v(0.5f, 0f, 0f, 0f, 0f, 1f, 1f, 1f); b.v(0.5f, 1f, 0f, 0f, 0f, 1f, 1f, 0f)
        b.v(-0.5f, 0f, 0f, 0f, 0f, 1f, 0f, 1f); b.v(0.5f, 1f, 0f, 0f, 0f, 1f, 1f, 0f); b.v(-0.5f, 1f, 0f, 0f, 0f, 1f, 0f, 0f)
        return b.build()
    }

    /** Plan horizontal centré (taille 1) avec UV répétés [tile] fois, normale +y. */
    fun plane(tile: Float): GlMesh {
        val b = B()
        b.v(-0.5f, 0f, -0.5f, 0f, 1f, 0f, 0f, 0f); b.v(-0.5f, 0f, 0.5f, 0f, 1f, 0f, 0f, tile); b.v(0.5f, 0f, 0.5f, 0f, 1f, 0f, tile, tile)
        b.v(-0.5f, 0f, -0.5f, 0f, 1f, 0f, 0f, 0f); b.v(0.5f, 0f, 0.5f, 0f, 1f, 0f, tile, tile); b.v(0.5f, 0f, -0.5f, 0f, 1f, 0f, tile, 0f)
        return b.build()
    }

    /** Mur vertical (largeur 1 en x, hauteur 1 en y, face +z) avec UV répétés. */
    fun wall(tileX: Float, tileY: Float): GlMesh {
        val b = B()
        b.v(-0.5f, 0f, 0f, 0f, 0f, 1f, 0f, tileY); b.v(0.5f, 0f, 0f, 0f, 0f, 1f, tileX, tileY); b.v(0.5f, 1f, 0f, 0f, 0f, 1f, tileX, 0f)
        b.v(-0.5f, 0f, 0f, 0f, 0f, 1f, 0f, tileY); b.v(0.5f, 1f, 0f, 0f, 0f, 1f, tileX, 0f); b.v(-0.5f, 1f, 0f, 0f, 0f, 1f, 0f, 0f)
        return b.build()
    }
}

internal class GardenGlView(ctx: Context, val renderer: GardenRenderer) : com.goodbrainrot.app.ui.PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        // garde le contexte GL (donc la trentaine de textures déjà chargées) quand l'app passe en arrière-plan :
        // au retour, rien à recharger. Si l'appareil ne peut pas le garder, onSurfaceCreated recharge tout comme avant.
        setPreserveEGLContextOnPause(true)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
}

/**
 * Renderer générique : la scène est fournie par [onFrame] (appelé sur le thread GL avec dt),
 * qui utilise les primitives de dessin ci-dessous.
 */
internal class GardenRenderer(private val ctx: Context) : GLSurfaceView.Renderer {
    var onFrame: (GardenRenderer, Float) -> Unit = { _, _ -> }
    @Volatile var paused = false
    var viewW = 1; var viewH = 1
    private var program = 0
    private var aPos = 0; private var aNrm = 0; private var aUV = 0
    private var uMVP = 0; private var uModel = 0; private var uColor = 0; private var uTex = 0; private var uLight = 0
    private var uFog = 0; private var uFogColor = 0; private var uEye = 0; private var uAmbient = 0; private var uUvScale = 0; private var uUvOff = 0
    private var white = 0
    // second programme (haie du Rush) : occlusion par sommet, lumière enveloppante, rafales de vent
    private var folProgram = 0
    private var fMVP = 0; private var fModel = 0; private var fColor = 0; private var fTex = 0; private var fLight = 0
    private var fFog = 0; private var fFogColor = 0; private var fEye = 0; private var fUvScale = 0; private var fTime = 0
    /** Direction de la lumière normalisée (calculée une fois par image : pas d'allocation dans [draw]). */
    private var lnx = 0f; private var lny = 1f; private var lnz = 0f
    /** Incrémenté à chaque (re)création de la surface GL : les textures procédurales d'une scène sont à refaire. */
    var surfaceGen = 0; private set
    private val tex = HashMap<String, Int>()
    private val proj = FloatArray(16); private val view = FloatArray(16); private val vp = FloatArray(16)
    private val mvp = FloatArray(16); private val model = FloatArray(16); private val tmpM = FloatArray(16); private val invVp = FloatArray(16)
    private var lastNs = 0L
    var eye = Vec3(0f, 3f, 8f); var target = Vec3(0f, 1.5f, 0f)
    var fov = 55f
    var fogColor = floatArrayOf(0.85f, 0.92f, 1f); var fogStart = 40f; var fogEnd = 140f
    var lightDir = floatArrayOf(0.4f, 0.8f, 0.45f)
    var clearColor = floatArrayOf(0.62f, 0.80f, 0.95f)
    // maillages de base partagés
    lateinit var cyl: GlMesh; lateinit var cone: GlMesh; lateinit var sph: GlMesh; lateinit var box: GlMesh; lateinit var card: GlMesh
    lateinit var ground: GlMesh; lateinit var wall: GlMesh
    private val meshes = ArrayList<GlMesh>()
    var ready = false
    /** Shader non compilé / non lié : rien n'est dessiné (l'écran de jeu le détecte et revient au menu). */
    @Volatile var failed = false

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        ready = false; failed = false; loader.clear()
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        // bitmaps Android = pré-multipliés -> blending (1, 1-a) ; sinon franges grises sur les cartes (nuages…)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDisable(GLES20.GL_CULL_FACE)   // plans/cartes vus des deux côtés ; le z-buffer suffit
        loader.add { program = buildProgram(); if (program == 0) failed = true else places() }
        loader.add { textures() }
        loader.add { shapes() }
        loader.add { folProgram = buildFoliageProgram(); foliagePlaces() }
        loader.add { surfaceGen++; ready = true }
    }
    /** Ce qui se prépare un petit pas par image (voir GlLoader) ; les scènes y ajoutent leurs propres programmes. */
    val loader = com.goodbrainrot.app.ui.GlLoader("GardenGl")
    private fun places() {
        aPos = GLES20.glGetAttribLocation(program, "aPos"); aNrm = GLES20.glGetAttribLocation(program, "aNrm"); aUV = GLES20.glGetAttribLocation(program, "aUV")
        uMVP = loc("uMVP"); uModel = loc("uModel"); uColor = loc("uColor"); uTex = loc("uTex"); uLight = loc("uLight")
        uFog = loc("uFog"); uFogColor = loc("uFogColor"); uEye = loc("uEye"); uAmbient = loc("uAmbient"); uUvScale = loc("uUvScale"); uUvOff = loc("uUvOff")
    }
    private fun textures() {
        white = makeWhite()
        tex.clear()
        // (les trois modes ont maintenant leur jardin 3D procédural : plus aucune image « carte » à charger ici)
        tex["gz_disc"] = makeSoftDisc()
    }
    private fun shapes() {
        cyl = Meshes.cylinder(12, 1f); cone = Meshes.cylinder(12, 0.02f); sph = Meshes.sphere(); box = Meshes.box(); card = Meshes.card()
        ground = Meshes.plane(24f); wall = Meshes.wall(6f, 2f)
        for (m in listOf(cyl, cone, sph, box, card, ground, wall)) { m.invalidate(); m.upload() }
        for (m in meshes) { m.invalidate(); m.upload() }
    }
    private fun foliagePlaces() {
        if (folProgram != 0) {
            fMVP = GLES20.glGetUniformLocation(folProgram, "uMVP"); fModel = GLES20.glGetUniformLocation(folProgram, "uModel")
            fColor = GLES20.glGetUniformLocation(folProgram, "uColor"); fTex = GLES20.glGetUniformLocation(folProgram, "uTex")
            fLight = GLES20.glGetUniformLocation(folProgram, "uLight"); fFog = GLES20.glGetUniformLocation(folProgram, "uFog")
            fFogColor = GLES20.glGetUniformLocation(folProgram, "uFogColor"); fEye = GLES20.glGetUniformLocation(folProgram, "uEye")
            fUvScale = GLES20.glGetUniformLocation(folProgram, "uUvScale"); fTime = GLES20.glGetUniformLocation(folProgram, "uTime")
        }
    }
    private fun loc(n: String) = GLES20.glGetUniformLocation(program, n)

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height); viewW = width; viewH = height
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = com.goodbrainrot.app.ui.FramePacer.glTime()
        val dt = if (lastNs == 0L) 0f else ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastNs = now
        GLES20.glClearColor(clearColor[0], clearColor[1], clearColor[2], 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (failed) return   // pas de programme valide : on n'affiche que le fond, plutôt que n'importe quoi
        loader.step(); if (failed) return
        if (!ready) { lastNs = 0L; return }
        GLES20.glUseProgram(program)
        GLES20.glEnableVertexAttribArray(aPos); GLES20.glEnableVertexAttribArray(aNrm); GLES20.glEnableVertexAttribArray(aUV)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glUniform1i(uTex, 0)
        val ll = sqrt(lightDir[0] * lightDir[0] + lightDir[1] * lightDir[1] + lightDir[2] * lightDir[2]).coerceAtLeast(1e-6f)
        lnx = lightDir[0] / ll; lny = lightDir[1] / ll; lnz = lightDir[2] / ll
        GLES20.glUniform3f(uLight, lnx, lny, lnz)
        GLES20.glUniform3f(uFogColor, fogColor[0], fogColor[1], fogColor[2])
        GLES20.glUniform2f(uFog, fogStart, fogEnd)
        GLES20.glUniform1f(uAmbient, 0.42f)
        onFrame(this, if (paused) 0f else dt)
    }

    // ---------------------------------------------------------------- caméra
    fun setCamera() {
        Matrix.perspectiveM(proj, 0, fov, viewW.toFloat() / max(1, viewH), 0.2f, 400f)
        Matrix.setLookAtM(view, 0, eye.x, eye.y, eye.z, target.x, target.y, target.z, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        Matrix.invertM(invVp, 0, vp, 0)
        GLES20.glUniform3f(uEye, eye.x, eye.y, eye.z)
    }
    private val t4 = FloatArray(4); private val r4 = FloatArray(4)
    /** Monde -> écran (pixels). Renvoie null si derrière la caméra. */
    fun project(p: Vec3, out: FloatArray): Boolean {
        t4[0] = p.x; t4[1] = p.y; t4[2] = p.z; t4[3] = 1f
        Matrix.multiplyMV(r4, 0, vp, 0, t4, 0)
        if (r4[3] <= 1e-4f) return false
        out[0] = (r4[0] / r4[3] * 0.5f + 0.5f) * viewW; out[1] = (0.5f - r4[1] / r4[3] * 0.5f) * viewH
        return true
    }
    /** Écran -> rayon monde (origine = œil, direction normalisée). */
    fun unproject(sx: Float, sy: Float): Vec3 {
        val nx = sx / viewW * 2f - 1f; val ny = 1f - sy / viewH * 2f
        t4[0] = nx; t4[1] = ny; t4[2] = 1f; t4[3] = 1f
        Matrix.multiplyMV(r4, 0, invVp, 0, t4, 0)
        val far = Vec3(r4[0] / r4[3], r4[1] / r4[3], r4[2] / r4[3])
        return (far - eye).norm()
    }

    // ---------------------------------------------------------------- dessin
    fun texId(name: String): Int = tex[name] ?: white
    fun hasTex(name: String) = tex.containsKey(name)

    /** Dessine [mesh] avec la matrice modèle courante ([model]), teinte, texture. */
    fun draw(mesh: GlMesh, texName: String?, r: Float, g: Float, b: Float, a: Float = 1f, fog: Boolean = true, uvScale: Float = 1f, uvOffY: Float = 0f,
             @Suppress("UNUSED_PARAMETER") cull: Boolean = true, unlit: Boolean = false) {
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0)
        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, model, 0)
        GLES20.glUniform4f(uColor, r, g, b, a)
        GLES20.glUniform2f(uUvScale, uvScale, uvScale); GLES20.glUniform2f(uUvOff, 0f, uvOffY)
        if (!fog) GLES20.glUniform2f(uFog, 9999f, 10000f) else GLES20.glUniform2f(uFog, fogStart, fogEnd)
        if (unlit) { GLES20.glUniform1f(uAmbient, 1f); GLES20.glUniform3f(uLight, 0f, 0f, 0f) }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, if (texName == null) white else texId(texName))
        mesh.bind(aPos, aNrm, aUV)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.count)
        if (unlit) { GLES20.glUniform1f(uAmbient, 0.42f); GLES20.glUniform3f(uLight, lnx, lny, lnz) }
    }

    /** Vrai si le programme « feuillage » est disponible (sinon la scène retombe sur [draw]). */
    val hasFoliage: Boolean get() = folProgram != 0

    /**
     * Dessine un maillage de feuillage OPAQUE avec le programme dédié : la longueur de la normale du sommet
     * porte l'occlusion (creux sombres), la lumière est enveloppante (ombre froide, soleil chaud) et une
     * rafale de vent fait onduler la luminosité. [time] en secondes.
     */
    fun drawFoliage(mesh: GlMesh, texName: String, r: Float, g: Float, b: Float, uvScale: Float, time: Float) {
        if (folProgram == 0) { draw(mesh, texName, r, g, b, uvScale = uvScale); return }
        GLES20.glUseProgram(folProgram)
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0)
        GLES20.glUniformMatrix4fv(fMVP, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(fModel, 1, false, model, 0)
        GLES20.glUniform4f(fColor, r, g, b, 1f)
        GLES20.glUniform1i(fTex, 0)
        GLES20.glUniform3f(fLight, lnx, lny, lnz)
        GLES20.glUniform2f(fFog, fogStart, fogEnd)
        GLES20.glUniform3f(fFogColor, fogColor[0], fogColor[1], fogColor[2])
        GLES20.glUniform3f(fEye, eye.x, eye.y, eye.z)
        GLES20.glUniform2f(fUvScale, uvScale, uvScale)
        GLES20.glUniform1f(fTime, time)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId(texName))
        mesh.bind(aPos, aNrm, aUV)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.count)
        GLES20.glUseProgram(program)
    }

    /** Enregistre (ou remplace) une texture dessinée à la volée. Le bitmap est recyclé. À appeler sur le thread GL. */
    fun putTexture(name: String, bmp: Bitmap, repeat: Boolean = false) {
        tex[name]?.let { old -> GLES20.glDeleteTextures(1, intArrayOf(old), 0) }
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        bmp.recycle()
        tex[name] = ids[0]
    }

    // ---- variantes SANS allocation (flottants seuls) pour les scènes qui dessinent beaucoup d'objets par image
    /** Carte face caméra posée en (x, y, z) : largeur [w], hauteur [h] depuis son pied, penchée de [roll] degrés. */
    fun billboardF(x: Float, y: Float, z: Float, w: Float, h: Float, roll: Float = 0f) {
        identity(); translate(x, y, z)
        val yaw = Math.toDegrees(kotlin.math.atan2((eye.x - x).toDouble(), (eye.z - z).toDouble())).toFloat()
        rotate(yaw, 0f, 1f, 0f)
        if (roll != 0f) rotate(roll, 0f, 0f, 1f)
        scale(w, h, 1f)
    }
    /** Cylindre de (ax, ay, az) vers (bx, by, bz), rayon [radius] à la base (le maillage décide du sommet). */
    fun segmentF(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, radius: Float) {
        val dx = bx - ax; val dy = by - ay; val dz = bz - az
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        identity(); translate(ax, ay, az)
        if (len > 1e-6f) {
            val nx = dx / len; val ny = dy / len; val nz = dz / len
            val axLen = sqrt(nz * nz + nx * nx)
            if (axLen > 1e-5f) rotate(Math.toDegrees(kotlin.math.acos(ny.coerceIn(-1f, 1f)).toDouble()).toFloat(), nz / axLen, 0f, -nx / axLen)
            else if (ny < 0f) rotate(180f, 1f, 0f, 0f)
        }
        scale(radius, len, radius)
    }
    /** Écran -> direction monde normalisée depuis l'œil, écrite dans [out] (3 flottants), sans Vec3. */
    fun unprojectF(sx: Float, sy: Float, out: FloatArray) {
        t4[0] = sx / viewW * 2f - 1f; t4[1] = 1f - sy / viewH * 2f; t4[2] = 1f; t4[3] = 1f
        Matrix.multiplyMV(r4, 0, invVp, 0, t4, 0)
        val dx = r4[0] / r4[3] - eye.x; val dy = r4[1] / r4[3] - eye.y; val dz = r4[2] / r4[3] - eye.z
        val l = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
        out[0] = dx / l; out[1] = dy / l; out[2] = dz / l
    }
    /** Monde -> écran (pixels), sans Vec3. */
    fun projectF(x: Float, y: Float, z: Float, out: FloatArray): Boolean {
        t4[0] = x; t4[1] = y; t4[2] = z; t4[3] = 1f
        Matrix.multiplyMV(r4, 0, vp, 0, t4, 0)
        if (r4[3] <= 1e-4f) return false
        out[0] = (r4[0] / r4[3] * 0.5f + 0.5f) * viewW; out[1] = (0.5f - r4[1] / r4[3] * 0.5f) * viewH
        return true
    }
    fun identity() = Matrix.setIdentityM(model, 0)
    fun translate(x: Float, y: Float, z: Float) = Matrix.translateM(model, 0, x, y, z)
    fun scale(x: Float, y: Float, z: Float) = Matrix.scaleM(model, 0, x, y, z)
    fun rotate(deg: Float, x: Float, y: Float, z: Float) = Matrix.rotateM(model, 0, deg, x, y, z)
    fun setModel(m: FloatArray) = System.arraycopy(m, 0, model, 0, 16)
    fun getModel(out: FloatArray) = System.arraycopy(model, 0, out, 0, 16)

    /** Oriente le repère pour qu'y aille de [a] vers [b] (cylindre = branche). */
    fun modelSegment(a: Vec3, b: Vec3, radius: Float, radiusTop: Float = radius) {
        val d = b - a; val len = d.len()
        identity(); translate(a.x, a.y, a.z)
        val dn = d.norm()
        // rotation qui amène (0,1,0) sur dn
        val axX = dn.z; val axZ = -dn.x
        val axLen = sqrt(axX * axX + axZ * axZ)
        if (axLen > 1e-5f) {
            val ang = Math.toDegrees(kotlin.math.acos(dn.y.coerceIn(-1f, 1f)).toDouble()).toFloat()
            rotate(ang, axX / axLen, 0f, axZ / axLen)
        } else if (dn.y < 0f) rotate(180f, 1f, 0f, 0f)
        scale(radius, len, radius)
        @Suppress("UNUSED_VARIABLE") val rt = radiusTop
    }

    /** Carte (billboard) verticale face caméra en [p], largeur w, hauteur h. */
    fun modelBillboard(p: Vec3, w: Float, h: Float) {
        identity(); translate(p.x, p.y, p.z)
        val dx = eye.x - p.x; val dz = eye.z - p.z
        val yaw = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), dz.toDouble())).toFloat()
        rotate(yaw, 0f, 1f, 0f)
        scale(w, h, 1f)
    }

    /** Ciel : grand dôme (sphère inversée) texturé, suit la caméra. */
    fun drawSky() {
        GLES20.glDepthMask(false)
        identity(); translate(eye.x, eye.y - 20f, eye.z); scale(300f, 300f, 300f)
        draw(sph, if (hasTex("gz_sky")) "gz_sky" else null, if (hasTex("gz_sky")) 1f else 0.62f, if (hasTex("gz_sky")) 1f else 0.80f, if (hasTex("gz_sky")) 1f else 0.95f, 1f, fog = false, unlit = true)
        GLES20.glDepthMask(true)
    }
    fun depthMask(on: Boolean) = GLES20.glDepthMask(on)

    fun register(m: GlMesh) { meshes.add(m) }

    // ---------------------------------------------------------------- GL utils
    private fun buildProgram(): Int {
        val vs = """
            uniform mat4 uMVP; uniform mat4 uModel; uniform vec3 uEye; uniform vec2 uUvScale; uniform vec2 uUvOff;
            attribute vec3 aPos; attribute vec3 aNrm; attribute vec2 aUV;
            varying vec3 vNrm; varying vec2 vUV; varying vec3 vWp;
            void main() {
                gl_Position = uMVP * vec4(aPos, 1.0);
                vec4 wp = uModel * vec4(aPos, 1.0);
                vNrm = normalize(mat3(uModel) * aNrm);
                vUV = aUV * uUvScale + uUvOff;
                vWp = wp.xyz;
            }
        """.trimIndent()
        val fs = """
            precision mediump float;
            uniform sampler2D uTex; uniform vec4 uColor; uniform vec3 uLight; uniform vec2 uFog; uniform vec3 uFogColor; uniform float uAmbient; uniform vec3 uEye;
            varying vec3 vNrm; varying vec2 vUV; varying vec3 vWp;
            void main() {
                vec4 t = texture2D(uTex, vUV);
                float a = t.a * uColor.a;
                if (a < 0.08) discard;
                vec3 c = t.rgb * uColor.rgb * uColor.a;      // pré-multiplié
                float d = max(dot(normalize(vNrm), uLight), 0.0);
                float rim = 0.12 * (1.0 - abs(dot(normalize(vNrm), vec3(0.0, 0.0, 1.0))));
                vec3 lit = c * (uAmbient + 0.72 * d + rim);
                // brouillard PAR PIXEL (les grands plans n'ont que 4 sommets : par sommet, tout le sol serait « au loin »)
                float dist = length(vWp - uEye);
                float f = clamp((dist - uFog.x) / (uFog.y - uFog.x), 0.0, 1.0);
                gl_FragColor = vec4(mix(lit, uFogColor * a, f), a);
            }
        """.trimIndent()
        val v = compile(GLES20.GL_VERTEX_SHADER, vs); val f = compile(GLES20.GL_FRAGMENT_SHADER, fs)
        if (v == 0 || f == 0) return 0
        return link(v, f)
    }
    /** Lie un programme ; les attributs sont aux MÊMES emplacements (0, 1, 2) dans tous les programmes du moteur. */
    private fun link(v: Int, f: Int): Int {
        val p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, v); GLES20.glAttachShader(p, f)
        GLES20.glBindAttribLocation(p, 0, "aPos"); GLES20.glBindAttribLocation(p, 1, "aNrm"); GLES20.glBindAttribLocation(p, 2, "aUV")
        GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) {
            android.util.Log.e("GardenGl", "program link failed: " + GLES20.glGetProgramInfoLog(p))
            GLES20.glDeleteProgram(p); return 0
        }
        return p
    }
    /** Programme « feuillage » (haie du Rush). Renvoie 0 s'il ne compile pas : la scène utilise alors le programme de base. */
    private fun buildFoliageProgram(): Int {
        val vs = """
            uniform mat4 uMVP; uniform mat4 uModel; uniform vec2 uUvScale;
            attribute vec3 aPos; attribute vec3 aNrm; attribute vec2 aUV;
            varying vec3 vNrm; varying vec2 vUV; varying vec3 vWp; varying float vAo;
            void main() {
                gl_Position = uMVP * vec4(aPos, 1.0);
                vWp = (uModel * vec4(aPos, 1.0)).xyz;
                vAo = length(aNrm);
                vNrm = normalize(mat3(uModel) * aNrm);
                vUV = aUV * uUvScale;
            }
        """.trimIndent()
        val fs = """
            precision mediump float;
            uniform sampler2D uTex; uniform vec4 uColor; uniform vec3 uLight; uniform vec2 uFog; uniform vec3 uFogColor; uniform vec3 uEye; uniform float uTime;
            varying vec3 vNrm; varying vec2 vUV; varying vec3 vWp; varying float vAo;
            void main() {
                vec3 t = texture2D(uTex, vUV).rgb;
                vec3 n = normalize(vNrm);
                float w = clamp(dot(n, uLight) * 0.62 + 0.38, 0.0, 1.0);
                vec3 c = t * uColor.rgb * mix(vec3(0.24, 0.40, 0.40), vec3(1.22, 1.18, 0.74), w * w);
                float ao = mix(0.42, 1.0, clamp(vAo, 0.0, 1.0));
                float low = mix(0.50, 1.0, smoothstep(0.0, 1.4, vWp.y));
                float gust = sin(vWp.x * 0.9 + vWp.y * 0.6 - uTime * 1.4) * sin(vWp.x * 0.37 - uTime * 0.6);
                c *= ao * low * (1.0 + 0.08 * gust);
                c += vec3(0.34, 0.36, 0.10) * pow(max(n.y, 0.0), 3.0) * vAo * t.g;
                float dist = length(vWp - uEye);
                float f = clamp((dist - uFog.x) / (uFog.y - uFog.x), 0.0, 1.0);
                gl_FragColor = vec4(mix(c, uFogColor, f), 1.0);
            }
        """.trimIndent()
        val v = compile(GLES20.GL_VERTEX_SHADER, vs); val f = compile(GLES20.GL_FRAGMENT_SHADER, fs)
        if (v == 0 || f == 0) return 0
        return link(v, f)
    }
    /** Compile un shader ; renvoie 0 (et journalise l'erreur du pilote) en cas d'échec. */
    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
        val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            android.util.Log.e("GardenGl", "shader compile failed: " + GLES20.glGetShaderInfoLog(s))
            GLES20.glDeleteShader(s); return 0
        }
        return s
    }
    private fun makeWhite(): Int {
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        val bmp = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888); bmp.eraseColor(-1)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0); bmp.recycle()
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        return ids[0]
    }
    /** Disque blanc à bord doux (ombres, soleil, halos). */
    private fun makeSoftDisc(): Int {
        val n = 128
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val px = IntArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            val dx = (x + 0.5f) / n - 0.5f; val dy = (y + 0.5f) / n - 0.5f
            val d = sqrt(dx * dx + dy * dy) * 2f
            val a = ((1f - d) / 0.35f).coerceIn(0f, 1f)
            val aa = (a * a * 255f).toInt()
            px[y * n + x] = (aa shl 24) or 0xFFFFFF
        }
        bmp.setPixels(px, 0, n, 0, 0, n, n)
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0); bmp.recycle()
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }
    private fun loadTexture(name: String, repeat: Boolean): Int? {
        val id = ctx.resources.getIdentifier(name, "drawable", ctx.packageName)
        if (id == 0) return null
        val opts = BitmapFactory.Options().apply { inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val src = BitmapFactory.decodeResource(ctx.resources, id, opts) ?: return null
        var pot = 64; while (pot < max(src.width, src.height)) pot *= 2
        val bmp = if (src.width == pot && src.height == pot) src else Bitmap.createScaledBitmap(src, pot, pot, true)
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        if (bmp !== src) bmp.recycle(); src.recycle()
        return ids[0]
    }
}
