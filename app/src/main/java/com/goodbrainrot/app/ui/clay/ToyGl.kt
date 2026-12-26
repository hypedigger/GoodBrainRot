package com.goodbrainrot.app.ui.clay

import com.goodbrainrot.app.ui.Quality
import android.content.Context
import android.opengl.GLES20
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotEgl
import com.goodbrainrot.app.ui.mascot.MascotGeo
import com.goodbrainrot.app.ui.mascot.MascotGl
import com.goodbrainrot.app.ui.mascot.MascotMesh
import com.goodbrainrot.app.ui.mascot.MascotMeshes
import com.goodbrainrot.app.ui.mascot.MascotSink
import com.goodbrainrot.app.ui.mascot.Thrift
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Un jouet : son nom (unique) et la façon de le modeler. */
internal class Toy(val name: String, val make: () -> MascotMesh) {
    /** Demi-dimensions et centre, connus dès que le maillage est prêt. */
    @Volatile var box: FloatArray? = null; private set
    internal fun build(): MascotMesh { val m = make(); val lo = floatArrayOf(1e3f, 1e3f, 1e3f); val hi = floatArrayOf(-1e3f, -1e3f, -1e3f)
        for (i in m.v.indices step MascotMesh.STRIDE) for (k in 0..2) { lo[k] = min(lo[k], m.v[i + k]); hi[k] = max(hi[k], m.v[i + k]) }
        box = floatArrayOf(lo[0], lo[1], lo[2], hi[0], hi[1], hi[2]); return m }
    /** Le même en environ quatre fois moins de triangles, pour les vues d'ensemble ([ToyDraw.coarse]). */
    val small: Toy by lazy { Toy("${name}_s") { MascotGeo.thin(ToyMeshes.keep(this)) } }
}

/** Les maillages des jouets, modelés une seule fois, hors du fil de l'interface. */
internal object ToyMeshes {
    private val ready = ConcurrentHashMap<String, MascotMesh>()
    private val asked = ConcurrentHashMap.newKeySet<String>()
    private val workers = Executors.newFixedThreadPool(2) { r -> Thread(r, "toy-mesh").apply { priority = Thread.NORM_PRIORITY - 1; isDaemon = true } }
    fun ready(name: String): MascotMesh? = ready[name]
    /** Le maillage d'un jouet, tout de suite (hors du fil de l'interface). */
    internal fun keep(t: Toy): MascotMesh = ready[t.name] ?: t.build().also { ready[t.name] = it }
    fun has(t: Toy): Boolean {
        if (ready.containsKey(t.name)) return true
        if (asked.add(t.name)) workers.execute { try { ready[t.name] = t.build() } catch (e: Throwable) { Log.w("Toy", "mesh ${t.name}", e) } }
        return false
    }
}

/** Ce qu'une scène de jouets sait dessiner, en plus de la mascotte. */
internal interface ToySink : MascotSink {
    /** [n] petites images de [ToySprites]. */
    fun sprites(v: FloatArray, n: Int)
    fun has(t: Toy): Boolean
    /** La mascotte est-elle prête (de près, avec son corps détaillé) ? */
    fun ready(c: Mascot, fine: Boolean): Boolean
    fun sharp(): Boolean
    /** Ne dessine plus que dans ce cadre (parts de la vue, depuis le haut à gauche), comme par une fenêtre ; (0, 0, 1, 1) : partout. La profondeur y repart de zéro. */
    fun window(left: Float, top: Float, right: Float, bottom: Float) {}
    /** Un animal à poil est-il sculpté ? Son dessin, dans la pose [bones], avec [layers] couches de poils (programme [FUR], déjà réglé). */
    fun has(f: Fur): Boolean = false
    fun fur(f: Fur, bones: FloatArray, face: FloatArray, layers: Int, alpha: Float) {}

    companion object { const val TOY = 3; const val DECAL = 4; const val BACK = 5; const val SPRITE = 6; const val CLEAR = 7
        /** Une vitre ou de l'eau : un rectangle, voir [ToyShaders.PANE_FRAG]. */
        const val PANE = 8
        /** Un animal à poil, voir [FurShaders]. */
        const val FUR = 9 }
}

/** Une scène, sans rien savoir d'OpenGL. */
internal interface ToyScene {
    /** Forme de la vue : largeur / hauteur, et sa hauteur en points. */
    fun shape(aspect: Float, height: Int)
    fun update(dt: Float)
    fun draw(s: ToySink)
}

/** Aides de dessin communes aux scènes : poser un jouet, une ombre, la mascotte. Aucun objet créé pendant le dessin. */
internal class ToyDraw {
    val vp = FloatArray(16); val eye = FloatArray(3); var px = 0.01f
    val m = FloatArray(16); private val vp2 = FloatArray(16); private val lamp = FloatArray(8)
    private var sx = 1f; private var sy = 1f; private var sz = 1f
    private val mascot = MascotDraw()

    /** Prépare la matrice du prochain objet : place, tour, bascule, échelle. */
    fun at(x: Float, y: Float, z: Float, yaw: Float = 0f, scale: Float = 1f, roll: Float = 0f, pitch: Float = 0f, squash: Float = 1f): ToyDraw {
        MascotDraw.id(m); MascotDraw.translate(m, x, y, z)
        if (yaw != 0f) MascotDraw.rotY(m, yaw); if (roll != 0f) MascotDraw.rotZ(m, roll); if (pitch != 0f) MascotDraw.rotX(m, pitch)
        sy = scale * squash; sx = scale / sqrt(max(0.2f, squash)); sz = sx
        for (i in 0..2) { m[i] *= sx; m[4 + i] *= sy; m[8 + i] *= sz }
        return this
    }
    fun begin(s: ToySink, kind: Int) {
        s.program(kind); s.mat("uVP", vp); s.vec("uEye", eye[0], eye[1], eye[2]); s.vec("uAlpha", 1f); s.vec("uTint", 1f, 1f, 1f, 0f)
        s.vec("uPat", 0f); s.vec("uHot", 0f); s.vec("uRoomH", 0f); s.vec("uLampA", 0f); s.vec("uLampB", 0f); s.vec("uLampC", 0f)
    }
    /** Vue de loin : les jouets allégés ([Toy.small]) ; l'autre finesse les remplace tant qu'elle seule est prête. */
    var coarse = false
    fun toy(s: ToySink, toy: Toy, pal: FloatArray): Boolean {
        val a = if (coarse) toy.small else toy; val t = if (s.has(a)) a else { val b = if (coarse) toy else toy.small; if (b.box != null && s.has(b)) b else return false }
        s.mat("uM", m); s.vec("uInv", 1f / (sx * sx), 1f / (sy * sy), 1f / (sz * sz)); s.palette(pal); s.draw(t.name); return true
    }
    /** Ombre (ou lumière si [add]) de demi-côtés [a] × [c], aux bords flous de [soft]. */
    fun decal(s: ToySink, x: Float, y: Float, z: Float, a: Float, c: Float, soft: Float, round: Float, rgb: Int, force: Float, yaw: Float = 0f, add: Boolean = false) {
        at(x, y, z, yaw); s.mat("uM", m); s.vec("uSize", a, c, soft, round); s.vec("uAdd", if (add) 1f else 0f)
        s.vec("uShade", (rgb shr 16 and 255) / 255f, (rgb shr 8 and 255) / 255f, (rgb and 255) / 255f, force); s.draw(MascotDraw.QUAD)
    }
    /** La mascotte debout en (x, y, z). [lx]… : une lampe proche, dans la scène. */
    fun mascot(s: ToySink, c: Mascot, x: Float, y: Float, z: Float, yaw: Float, scale: Float, fine: Boolean, tint: Int = 0xFFFFFF, tintForce: Float = 0f,
               lx: Float = 0f, ly: Float = 0f, lz: Float = 0f, reach: Float = 0f, rgb: Int = 0xFFC070, force: Float = 0f) {
        at(x, y, z, yaw, scale); MascotDraw.mul(vp2, vp, m)
        val co = kotlin.math.cos(yaw); val si = kotlin.math.sin(yaw)
        fun back(px: Float, py: Float, pz: Float, o: FloatArray) { val a = px - x; val b = pz - z; o[0] = (co * a - si * b) / scale; o[1] = (py - y) / scale; o[2] = (si * a + co * b) / scale }
        val e = FloatArray(3); back(eye[0], eye[1], eye[2], e)
        back(lx, ly, lz, lamp); lamp[3] = reach / scale; lamp[4] = (rgb shr 16 and 255) / 255f; lamp[5] = (rgb shr 8 and 255) / 255f; lamp[6] = (rgb and 255) / 255f; lamp[7] = force
        mascot.draw(c, s, vp2, e[0], e[1], e[2], px / scale, fine && s.sharp(), tint, tintForce, lamp)
    }
    /** La mascotte à bord du dernier objet posé ([at]) : assise en (0, [y], [z]) de cet objet, elle penche avec lui ; [yaw] la tourne sur son siège. */
    fun aboard(s: ToySink, c: Mascot, y: Float, z: Float, yaw: Float, scale: Float, fine: Boolean, tint: Int = 0xFFFFFF, tintForce: Float = 0f) {
        MascotDraw.translate(m, 0f, y, z); if (yaw != 0f) MascotDraw.rotY(m, yaw); for (i in 0..11) m[i] *= scale
        MascotDraw.mul(vp2, vp, m); val k = sx * scale; val dx = eye[0] - m[12]; val dy = eye[1] - m[13]; val dz = eye[2] - m[14]
        fun back(i: Int) = (m[i] * dx + m[i + 1] * dy + m[i + 2] * dz) / (k * k)
        java.util.Arrays.fill(lamp, 0f); mascot.draw(c, s, vp2, back(0), back(4), back(8), px / k, fine && s.sharp(), tint, tintForce, lamp)
    }
    /** Où tombe ce point sur l'écran : 0 à 1 vers la droite et vers le bas ; renvoie la taille d'une unité (en hauteurs d'écran). */
    fun project(x: Float, y: Float, z: Float, o: FloatArray): Float {
        val w = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]
        o[0] = 0.5f + 0.5f * (vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / w; o[1] = 0.5f - 0.5f * (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / w
        return 0.5f * sqrt(vp[1] * vp[1] + vp[5] * vp[5] + vp[9] * vp[9]) / w
    }
}

/** Petites images : douze nombres par coin (place, coin et genre, réglages, couleur). */
internal class ToySprites(max: Int) {
    val v = FloatArray(max * 4 * STRIDE); var n = 0; private set
    private val room = max
    /** Droite et haut de l'écran, dans la scène. */
    private val rx = FloatArray(3); private val uy = FloatArray(3)
    fun clear(vp: FloatArray) { n = 0
        var l = sqrt(vp[0] * vp[0] + vp[4] * vp[4] + vp[8] * vp[8]); rx[0] = vp[0] / l; rx[1] = vp[4] / l; rx[2] = vp[8] / l
        l = sqrt(vp[1] * vp[1] + vp[5] * vp[5] + vp[9] * vp[9]); uy[0] = vp[1] / l; uy[1] = vp[5] / l; uy[2] = vp[9] / l }
    private fun corner(i: Int, x: Float, y: Float, z: Float, u: Float, w: Float, kind: Int, p: Float, q: Float, rgb: Int, a: Float) {
        val o = (n * 4 + i) * STRIDE; v[o] = x; v[o + 1] = y; v[o + 2] = z; v[o + 3] = u; v[o + 4] = w; v[o + 5] = kind.toFloat(); v[o + 6] = p; v[o + 7] = q
        v[o + 8] = (rgb shr 16 and 255) / 255f; v[o + 9] = (rgb shr 8 and 255) / 255f; v[o + 10] = (rgb and 255) / 255f; v[o + 11] = a
    }
    /** Face à l'enfant, de demi-largeur [a] et demi-hauteur [b], penchée de [turn] ; le haut est poussé de [lean]. */
    fun add(kind: Int, x: Float, y: Float, z: Float, a: Float, b: Float, rgb: Int, alpha: Float, turn: Float = 0f, p: Float = 0f, q: Float = 0f, lean: Float = 0f) {
        if (n >= room || alpha <= 0.004f) return
        val c = kotlin.math.cos(turn); val s = kotlin.math.sin(turn)
        for (i in 0..3) { val u = if (i == 0 || i == 3) -1f else 1f; val w = if (i < 2) -1f else 1f
            val h0 = u * a + (if (w > 0f) lean else 0f); val h1 = w * b; val e = c * h0 - s * h1; val f = s * h0 + c * h1
            corner(i, x + rx[0] * e + uy[0] * f, y + rx[1] * e + uy[1] * f, z + rx[2] * e + uy[2] * f, u, w, kind, p, q, rgb, alpha) }
        n++
    }
    /** Un bout de papier qui tourne sur lui-même dans l'espace. */
    fun paper(x: Float, y: Float, z: Float, a: Float, b: Float, t: Float, w: Float, rgb: Int, alpha: Float) {
        if (n >= room || alpha <= 0.004f) return
        val c1 = kotlin.math.cos(t); val s1 = kotlin.math.sin(t); val c2 = kotlin.math.cos(w); val s2 = kotlin.math.sin(w)
        val ax = c2; val ay = s2 * s1; val az = -s2 * c1; val by = c1; val bz = s1
        val nx = ay * bz - az * by; val nz = ax * by; val light = 0.78f + 0.30f * kotlin.math.abs(0.4f * nx - 0.7f * ax * bz + 0.6f * nz)
        for (i in 0..3) { val u = (if (i == 0 || i == 3) -1f else 1f) * a; val q = (if (i < 2) -1f else 1f) * b
            corner(i, x + ax * u, y + ay * u + by * q, z + az * u + bz * q, u, q, CONFETTI, light, 0f, rgb, alpha) }
        n++
    }
    companion object {
        const val STRIDE = 12
        const val GLOW = 0; const val FLAME = 1; const val CONFETTI = 2; const val SMOKE = 3; const val BLUR = 4; const val SPARK = 5; const val HEART = 6; const val NOTE = 7
    }
}

/** Le dessin OpenGL d'une scène de jouets : celui de la mascotte, avec quelques programmes de plus. */
internal class ToyGl : MascotGl(), ToySink {
    private var buf: java.nio.FloatBuffer? = null; private val vbo = IntArray(2); private var quads = 0
    init { inScene = true }

    override fun programs() = super.programs() + listOf(
        Triple(ToySink.TOY, ToyShaders.VERT, ToyShaders.FRAG), Triple(ToySink.DECAL, ToyShaders.DECAL_VERT, ToyShaders.DECAL_FRAG),
        Triple(ToySink.BACK, ToyShaders.BACK_VERT, ToyShaders.BACK_FRAG), Triple(ToySink.SPRITE, ToyShaders.SPRITE_VERT, ToyShaders.SPRITE_FRAG), Triple(ToySink.PANE, ToyShaders.PANE_VERT, ToyShaders.PANE_FRAG), Triple(ToySink.FUR, FurShaders.VERT, FurShaders.FRAG)
    )
    override fun same(kind: Int) = if (kind == ToySink.CLEAR) ToySink.TOY else kind
    override fun create() { super.create(); quads = 0; buf = null; furs.clear() }
    private val furs = FurGl()
    override fun has(f: Fur) = f.ready()
    override fun fur(f: Fur, bones: FloatArray, face: FloatArray, layers: Int, alpha: Float) { unbind(); furs.draw(f, bones, face, layers, alpha) { place(it) } }
    override fun mesh(name: String): MascotMesh? = ToyMeshes.ready(name) ?: super.mesh(name)
    override fun has(t: Toy) = ToyMeshes.has(t)
    override fun ready(c: Mascot, fine: Boolean) = super<MascotGl>.ready(c, fine)
    override fun sharp() = Thrift.fine && MascotMeshes.get(MascotDraw.BODY) != null

    /** Taille de la vue, en points. */
    var width = 1; var height = 1
    override fun window(left: Float, top: Float, right: Float, bottom: Float) {
        val all = left <= 0f && top <= 0f && right >= 1f && bottom >= 1f; GLES20.glDepthMask(true)
        if (!all) { val x = (left * width).toInt().coerceIn(0, width); val y = ((1f - bottom) * height).toInt().coerceIn(0, height); GLES20.glEnable(GLES20.GL_SCISSOR_TEST); GLES20.glScissor(x, y, max(0, (right * width).toInt() - x), max(0, ((1f - top) * height).toInt() - y)) }
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT); if (all) GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
    }

    override fun state(kind: Int) {
        if (kind < ToySink.TOY) { super.state(kind); return }
        if (kind == ToySink.BACK) GLES20.glDisable(GLES20.GL_DEPTH_TEST) else GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(kind == ToySink.TOY || kind == ToySink.FUR)
        if (kind == ToySink.DECAL) { GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL); GLES20.glPolygonOffset(-2f, -4f) } else GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
    }

    override fun sprites(v: FloatArray, n: Int) {
        if (n <= 0) return
        val room = v.size / ToySprites.STRIDE / 4
        if (quads < room) {
            quads = room; GLES20.glGenBuffers(2, vbo, 0)
            buf = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            val ix = ByteBuffer.allocateDirect(room * 12).order(ByteOrder.nativeOrder()).asShortBuffer()
            for (k in 0 until room) for (o in intArrayOf(0, 1, 2, 0, 2, 3)) ix.put((k * 4 + o).toShort()); ix.position(0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, vbo[1]); GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, room * 12, ix, GLES20.GL_STATIC_DRAW)
        }
        val b = buf!!; b.position(0); b.put(v, 0, n * 4 * ToySprites.STRIDE); b.position(0); unbind()
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo[0]); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, n * 4 * ToySprites.STRIDE * 4, b, GLES20.GL_STREAM_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, vbo[1]); GLES20.glEnableVertexAttribArray(3)
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 48, 0); GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, 48, 12)
        GLES20.glVertexAttribPointer(2, 2, GLES20.GL_FLOAT, false, 48, 24); GLES20.glVertexAttribPointer(3, 4, GLES20.GL_FLOAT, false, 48, 32)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, n * 6, GLES20.GL_UNSIGNED_SHORT, 0); GLES20.glDisableVertexAttribArray(3)
    }
}

/**
 * Une scène de jouets plein écran, sous l'interface. Sa finesse s'adapte : si l'appareil ne tient pas la cadence, elle
 * calcule un peu moins de points, sans que l'enfant ne voie rien d'autre qu'une image fluide.
 */
internal class ToyView(ctx: Context, private val scene: ToyScene) : PacedGlView(ctx) {
    /** Une image a été dessinée. */
    @Volatile var shown = false; private set

    init {
        setEGLContextClientVersion(2); setEGLConfigChooser(MascotEgl { })
        setPreserveEGLContextOnPause(true); setRenderer(Loop()); renderMode = RENDERMODE_CONTINUOUSLY
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { super.onSizeChanged(w, h, oldw, oldh); fit() }
    private fun fit() {
        if (width <= 0 || height <= 0) return
        val k = min(Thrift.scale, sqrt(Quality.pixels(MAX_PX) / (width.toFloat() * height)))
        holder.setFixedSize(max(1, (width * k).toInt()), max(1, (height * k).toInt()))
    }

    private inner class Loop : Renderer {
        private val gl = ToyGl(); private var last = 0L; private val thrift = Thrift(); private var w = 1; private var h = 1
        override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) { gl.create(); last = 0L }
        override fun onSurfaceChanged(g: GL10?, width: Int, height: Int) { w = max(1, width); h = max(1, height); GLES20.glViewport(0, 0, w, h); gl.width = w; gl.height = h; scene.shape(w.toFloat() / h, h) }
        override fun onDrawFrame(g: GL10?) {
            val now = FramePacer.glTime(); val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0f, 0.05f); val real = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtLeast(0f); last = now
            GLES20.glDepthMask(true); GLES20.glClearColor(0f, 0f, 0f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            scene.update(dt)
            if (!gl.failed) gl.frame { scene.draw(gl) }
            shown = true
            if (real > 0f && thrift.tick(real, FramePacer.calm)) post { fit() }
        }
    }
    private companion object { const val MAX_PX = 2_600_000f }
}
