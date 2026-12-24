package com.goodbrainrot.app.ui.mirror

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import com.goodbrainrot.app.ui.mascot.MascotDraw
import com.goodbrainrot.app.ui.mascot.MascotFinger
import com.goodbrainrot.app.ui.mascot.MascotGl
import com.goodbrainrot.app.ui.mascot.MascotMeshes
import com.goodbrainrot.app.ui.parrot.ParrotGlView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

/** Ce que l'écran demande à la scène, et ce qu'elle lui répond. */
internal class MirrorStage {
    @Volatile var kind = Beast.LION
    /** Le visage de l'enfant, copié dans le tableau ; faux si on ne le voit pas. */
    @Volatile var face: (FloatArray) -> Boolean = { false }
    /** La place laissée libre par les boutons : gauche, haut, droite, bas (0..1). */
    @Volatile var free = floatArrayOf(0f, 0f, 1f, 1f)
    @Volatile var left0 = 0f; @Volatile var top0 = 0f
    /** Reconnu sur le visage de l'enfant (appelé depuis le fil du dessin). */
    @Volatile var onMade: (Funny) -> Unit = {}
    /** Les images des boutons, une par une (même fil). */
    @Volatile var onPicture: (Beast, Funny, Bitmap) -> Unit = { _, _, _ -> }

    private val asked = java.util.concurrent.ConcurrentLinkedQueue<(BeastMotion) -> Unit>()
    fun show(f: Funny) = ask { it.show(f); it.poke() }
    fun poke() = ask { it.poke() }
    fun party(hops: Int) { stars = hops * 9; ask { it.party(hops) } }
    private fun ask(what: (BeastMotion) -> Unit) { asked.add(what) }
    internal fun run(m: BeastMotion) { while (true) (asked.poll() ?: return)(m) }
    @Volatile internal var stars = 0

    companion object {
        fun tall(aspect: Float) = max(TALL, WIDE / aspect)
        const val TALL = 3.62f; const val WIDE = 3.05f
        fun floor(tall: Float) = 0.080f + 0.16f * ((tall - TALL) / tall).coerceIn(0f, 0.5f)
    }
}

/** Le miroir magique : une ronde de verre dans un cadre d'or, et devant, l'animal qui fait comme l'enfant. */
internal class MirrorGlView(ctx: Context, private val stage: MirrorStage) : PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(2); setEGLConfigChooser(ParrotGlView.Smooth()); setPreserveEGLContextOnPause(true)
        setRenderer(Scene()); renderMode = RENDERMODE_CONTINUOUSLY
        keepScreenOn = true                      // (on y joue sans toucher l'écran)
    }

    private class Prog(val id: Int) { private val loc = HashMap<String, Int>(); fun u(n: String) = loc.getOrPut(n) { GLES20.glGetUniformLocation(id, n) } }
    private class Buf(val v: Int, val i: Int, val n: Int)
    private class Spark { var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var life = 0f; var turn = 0f }

    private inner class Scene : Renderer {
        private val gl = MascotGl(); private var wall: Prog? = null; private var skin: Prog? = null
        private val heads = HashMap<String, Buf>(); private var quad = 0
        private val vp = FloatArray(16); private val b = FloatArray(16); private val h = FloatArray(16); private val m = FloatArray(16)
        private var w = 1; private var hgt = 1; private var last = 0L; private var time = 0f; private var ex = 0f; private var ey = 0f; private var ez = 1f; private var tall = 4f; private var seen: FloatArray? = null
        private val moves = Beast.entries.associateWith { BeastMotion(3 + it.ordinal) }; private var kind: Beast? = null
        private val face = FloatArray(FaceMood.COUNT); private val held = FloatArray(Funny.entries.size); private val latched = BooleanArray(Funny.entries.size)
        private val sparks = Array(18) { Spark() }; private val rnd = Random(5); private var decor = 0f
        private var shots = 0; private val shotVp = FloatArray(16); private var tilt = 0f; private var frames = 0

        override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) {
            gl.create(); last = 0L; heads.clear(); seen = null
            try { wall = link(WALL_V, WALL_F); skin = link(BeastShaders.VERT, BeastShaders.FRAG) } catch (e: Exception) { Log.w("Mirror", "shader", e); wall = null; skin = null }
            val id = IntArray(1); GLES20.glGenBuffers(1, id, 0); quad = id[0]; val q = ByteBuffer.allocateDirect(48).order(ByteOrder.nativeOrder()); q.asFloatBuffer().put(floatArrayOf(-1f, -1f, 0f, 1f, -1f, 0f, -1f, 1f, 0f, 1f, 1f, 0f))
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, 48, q, GLES20.GL_STATIC_DRAW); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        }
        override fun onSurfaceChanged(g: GL10?, width: Int, height: Int) { w = max(1, width); hgt = max(1, height); GLES20.glViewport(0, 0, w, hgt); seen = null }

        /** La caméra cadre la place libre ; le décor, lui, remplit toute la vue. */
        private fun aim() {
            val f = stage.free; if (f === seen) return
            seen = f; val sx = (f[2] - f[0]).coerceAtLeast(0.1f); val sy = (f[3] - f[1]).coerceAtLeast(0.1f)
            val aspect = sx * w / (sy * hgt); tall = MirrorStage.tall(aspect); val fov = 0.40f; val d = tall / 2f / tan(fov / 2f); val mid = tall / 2f - MirrorStage.floor(tall) * tall
            ex = 0f; ey = mid + d * 0.10f; ez = d; MascotDraw.camera(vp, fov, aspect, ex, ey, ez, 0f, mid, 0f)
            val cx = f[0] + f[2] - 1f; val cy = 1f - f[1] - f[3]
            for (c in 0..3) { val k = vp[c * 4 + 3]; vp[c * 4] = vp[c * 4] * sx + cx * k; vp[c * 4 + 1] = vp[c * 4 + 1] * sy + cy * k }
        }

        override fun onDrawFrame(g: GL10?) {
            val now = FramePacer.glTime(); val dt = if (last == 0L) 0.016f else min(0.05f, (now - last) / 1e9f); last = now; time += dt; frames++
            aim()
            // ---- l'animal voulu d'abord, le décor ensuite, l'autre animal en dernier
            val order = listOf(stage.kind) + Beast.entries.filter { it != stage.kind }
            var all = MascotMeshes.get(MascotDraw.QUAD) != null
            for (n in order[0].meshes + BeastGeo.TONGUE + BeastGeo.DECOR + order[1].meshes) if (MascotMeshes.get(n) == null) all = false
            live(dt)
            if (all && shots < 12 && frames % 3 == 0) shoot(order[shots / 6], Funny.entries[shots % 6]).also { shots++ }
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); GLES20.glViewport(0, 0, w, hgt)
            GLES20.glDepthMask(true); GLES20.glClearColor(0.20f, 0.14f, 0.36f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            backdrop()
            decor += ((if (BeastGeo.DECOR.all { MascotMeshes.get(it) != null }) 1f else 0f) - decor) * (1f - exp(-dt * 6f))
            if (decor > 0.01f) scenery()
            val px = tall / ((stage.free[3] - stage.free[1]) * hgt) * 1.25f
            for (k in Beast.entries) { val mo = moves.getValue(k); if (mo.presence > 0.02f && ready(k)) animal(k, mo, vp, ex, ey, ez, px, true) }
        }
        private fun ready(k: Beast) = k.meshes.all { MascotMeshes.get(it) != null } && MascotMeshes.get(BeastGeo.TONGUE) != null && MascotMeshes.get(MascotDraw.QUAD) != null

        /** Fait avancer tout ce qui bouge. */
        private fun live(dt: Float) {
            val k = stage.kind
            if (k != kind && ready(k)) { kind?.let { moves.getValue(it).leave() }; kind = k }
            val mo = moves.getValue(kind ?: return)
            // (le nouveau n'arrive que lorsque l'ancien a disparu)
            if (mo.presence < 0.02f && Beast.entries.all { it == kind || moves.getValue(it).presence < 0.25f } && !entered) { mo.enter(); entered = true; mo.party(1) }
            if (kind != lastKind) { entered = false; lastKind = kind }
            stage.run(mo)
            val on = stage.face(face)
            if (MascotFinger.recent()) {
                val f = stage.free; val u = (f[3] - f[1]) * height / tall; val fx = stage.left0 + (f[0] + f[2]) / 2f * width; val fy = stage.top0 + f[3] * height - (MirrorStage.floor(tall) * tall + 1.8f) * u
                mo.look((MascotFinger.x - fx) / (1.7f * u), (fy - MascotFinger.y) / (1.7f * u))
            }
            for (x in Beast.entries) { val o = moves.getValue(x); if (x == kind) { if (entered) o.update(dt, if (on) face else null) } else if (o.presence > 0.01f) o.update(dt, null) }
            tilt += ((if (on) face[FaceMood.X] * 0.6f + face[FaceMood.YAW] else 0.25f * sin(time * 0.4f)) - tilt) * (1f - exp(-dt * 5f))
            // ---- une grimace tenue un petit instant est reconnue ; il faut la relâcher avant de la refaire
            for (f in Funny.entries) {
                val i = f.ordinal; val here = on && f.seen(face)
                held[i] = if (here) held[i] + dt else max(0f, held[i] - dt * 2f)
                if (held[i] > 0.24f && !latched[i]) { latched[i] = true; stage.onMade(f) }
                if (held[i] <= 0f) latched[i] = false; held[i] = min(held[i], 0.6f)
            }
            // ---- les étoiles qui jaillissent
            var n = stage.stars; if (n > 0) { stage.stars = 0; for (s in sparks) if (n > 0 && s.life <= 0f) { n--
                val a = rnd.nextFloat() * 2f * PI.toFloat(); val v = 1.1f + rnd.nextFloat() * 1.2f; s.x = cos(a) * 0.7f; s.y = 1.8f + sin(a) * 0.7f; s.z = 0.25f; s.vx = cos(a) * v; s.vy = sin(a) * v + 1.7f; s.vz = 0.5f + rnd.nextFloat() * 0.9f; s.life = 1.25f + rnd.nextFloat() * 0.5f; s.turn = rnd.nextFloat() * 6f } }
            for (s in sparks) if (s.life > 0f) { s.life -= dt; s.vy -= 3.6f * dt; s.x += s.vx * dt; s.y += s.vy * dt; s.z += s.vz * dt; s.turn += dt * 5f }
        }
        private var lastKind: Beast? = null; private var entered = false

        // ------------------------------------------------------------------ l'animal
        private fun squash(m: FloatArray, s: Float) { val o = 1f / sqrt(s); for (i in 0..2) { m[i] *= o; m[4 + i] *= s; m[8 + i] *= o } }
        private fun turnHead(o: FloatArray, yaw: Float, pitch: Float, roll: Float, squash: Float, size: Float) {
            System.arraycopy(b, 0, o, 0, 16); MascotDraw.translate(o, 0f, BeastGeo.NECK * squash, 0f)
            MascotDraw.rotZ(o, roll * 0.95f); MascotDraw.rotY(o, yaw * 1.05f); MascotDraw.rotX(o, pitch); MascotDraw.translate(o, 0f, BeastGeo.HEAD, 0f); MascotDraw.scale(o, size)
        }
        private fun animal(k: Beast, mo: BeastMotion, vp: FloatArray, ex: Float, ey: Float, ez: Float, px: Float, whole: Boolean) {
            val c = mo.cur; val pal = BeastGeo.palette(k); val near = mo.presence; val sq = mo.squash
            val bx = 0.30f * c[FaceMood.X].coerceIn(-1f, 1f) * mo.live; val bz = ((c[FaceMood.SIZE] - 0.55f) * 1.0f).coerceIn(-0.35f, 0.45f) * mo.live
            MascotDraw.id(b); MascotDraw.translate(b, bx, mo.hop * 0.55f, bz); MascotDraw.scale(b, near); MascotDraw.rotY(b, mo.spin + 0.22f * c[FaceMood.YAW]); MascotDraw.rotZ(b, 0.10f * c[FaceMood.ROLL] - 0.10f * bx)
            if (whole) {
                val far = 1f / (1f + mo.hop * 1.6f); gl.shadow(bx + 0.04f, bz + 0.03f, 0.95f * near, 0.66f * near, 0.55f * far * near, vp)
                System.arraycopy(b, 0, m, 0, 16); squash(m, sq); gl.prop(k.body, m, pal, vp, ex, ey, ez)
                System.arraycopy(b, 0, m, 0, 16); MascotDraw.translate(m, 0.05f, 0.40f * sq, -0.30f); MascotDraw.rotY(m, 0.30f + mo.tail); MascotDraw.rotZ(m, 0.35f * mo.tail); gl.prop(k.tail, m, pal, vp, ex, ey, ez)
                for (s in SIDES) {
                    val up = (if (s < 0f) mo.armL else mo.armR); System.arraycopy(b, 0, m, 0, 16); MascotDraw.translate(m, s * BeastGeo.SHOULDER_X, BeastGeo.SHOULDER_Y * sq, 0.08f)
                    for (i in 0..2) m[i] *= s                                // (le même bras, en miroir)
                    MascotDraw.rotZ(m, -(2.74f - 1.87f * up)); MascotDraw.rotX(m, 0.22f + 0.20f * up); gl.prop(k.arm, m, pal, vp, ex, ey, ez)
                }
            }
            if (k.mane != null) { turnHead(m, mo.lag[0], mo.lag[1], mo.lag[2], sq, 1f + 0.012f * sin(mo.time * 2.1f) + 0.03f * c[FaceMood.OPEN]); gl.prop(k.mane, m, BeastGeo.MANE_COLORS, vp, ex, ey, ez) }
            turnHead(h, c[FaceMood.YAW], c[FaceMood.PITCH], c[FaceMood.ROLL], sq, 1f); head(k, c, pal, vp, ex, ey, ez, px)
            val t = c[FaceMood.TONGUE]
            if (t > 0.03f) { val p = BeastGeo.plan(k); System.arraycopy(h, 0, m, 0, 16); MascotDraw.translate(m, 0f, p.mouthY - 0.035f - 0.21f * c[FaceMood.OPEN] * 0.75f, p.mouthZ - 0.155f)
                MascotDraw.rotY(m, 0.10f * sin(mo.time * 9f) * t); MascotDraw.scale(m, 0.35f + 0.65f * t); for (i in 8..10) m[i] *= min(1f, t * 1.1f); gl.prop(BeastGeo.TONGUE, m, BeastGeo.TONGUE_COLORS, vp, ex, ey, ez) }
        }
        private fun head(k: Beast, c: FloatArray, pal: FloatArray, vp: FloatArray, ex: Float, ey: Float, ez: Float, px: Float) {
            val p = skin ?: return; val f = BeastGeo.plan(k); val b = heads[k.head] ?: upload(k.head) ?: return
            GLES20.glDisable(GLES20.GL_BLEND); GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(true); GLES20.glUseProgram(p.id)
            GLES20.glUniformMatrix4fv(p.u("uVP"), 1, false, vp, 0); GLES20.glUniformMatrix4fv(p.u("uM"), 1, false, h, 0); GLES20.glUniform4fv(p.u("uPal"), 8, pal, 0)
            GLES20.glUniform3f(p.u("uEye"), ex, ey, ez); GLES20.glUniform1f(p.u("uPx"), px); GLES20.glUniform1f(p.u("uFace"), 1f)
            GLES20.glUniform4f(p.u("uMouth"), c[FaceMood.OPEN], c[FaceMood.SMILE], c[FaceMood.KISS].coerceIn(0f, 1f), c[FaceMood.TONGUE])
            GLES20.glUniform4f(p.u("uAtMouth"), f.mouthY, f.mouthW, f.noseY, f.whiskers); GLES20.glUniform4f(p.u("uAtEye"), f.eyeX, f.eyeY, f.eyeRX, f.eyeRY)
            GLES20.glUniform4f(p.u("uLids"), (1f - c[FaceMood.BLINK_L]).coerceIn(0f, 1f), (1f - c[FaceMood.BLINK_R]).coerceIn(0f, 1f), (c[FaceMood.SMILE] * 1.3f).coerceIn(0f, 1f), c[FaceMood.BROW_UP])
            GLES20.glUniform4f(p.u("uGaze"), c[FaceMood.LOOK_X], c[FaceMood.LOOK_Y], 0f, 0f); GLES20.glUniform4f(p.u("uBrow"), f.browX, f.browY, c[FaceMood.BROW_UP], c[FaceMood.BROW_DOWN]); GLES20.glUniform3f(p.u("uBrowInk"), f.brow[0], f.brow[1], f.brow[2])
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, b.v); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, b.i)
            for (a in 0..2) GLES20.glEnableVertexAttribArray(a)
            GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 32, 0); GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, 32, 12); GLES20.glVertexAttribPointer(2, 2, GLES20.GL_FLOAT, false, 32, 24)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, b.n, GLES20.GL_UNSIGNED_SHORT, 0)
            for (a in 0..2) GLES20.glDisableVertexAttribArray(a)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        }
        private fun upload(name: String): Buf? {
            val q = MascotMeshes.get(name) ?: return null; val ids = IntArray(2); GLES20.glGenBuffers(2, ids, 0)
            val v = ByteBuffer.allocateDirect(q.v.size * 4).order(ByteOrder.nativeOrder()); v.asFloatBuffer().put(q.v); val i = ByteBuffer.allocateDirect(q.idx.size * 2).order(ByteOrder.nativeOrder()); i.asShortBuffer().put(q.idx)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0]); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, q.v.size * 4, v, GLES20.GL_STATIC_DRAW)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ids[1]); GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, q.idx.size * 2, i, GLES20.GL_STATIC_DRAW)
            return Buf(ids[0], ids[1], q.idx.size).also { heads[name] = it }
        }

        // ------------------------------------------------------------------ le décor
        private fun put(x: Float, y: Float, z: Float, k: Float) { MascotDraw.id(m); MascotDraw.translate(m, x, y, z); MascotDraw.scale(m, k) }
        private fun scenery() {
            val k = decor; val side = -tilt * 0.10f
            put(0f, 0f, 0f, k); gl.prop(BeastGeo.STAGE, m, BeastGeo.GOLD, vp, ex, ey, ez)
            put(0f, BeastGeo.RING_Y, RING_Z, k); gl.prop(BeastGeo.FRAME, m, BeastGeo.GOLD, vp, ex, ey, ez)
            for ((i, s) in STARS.withIndex()) { put(s[0] + side * (1f + i % 3), s[1] + 0.05f * sin(time * 0.9f + i * 1.7f), s[2], s[3] * k); MascotDraw.rotZ(m, 0.25f * sin(time * 0.6f + i)); MascotDraw.rotY(m, 0.7f * sin(time * 0.8f + i * 2.1f)); gl.prop(BeastGeo.STAR, m, BeastGeo.STAR_COLORS, vp, ex, ey, ez) }
            for ((i, s) in FEATHERS.withIndex()) { put(s[0] + side * 1.6f, s[1] + 0.08f * sin(time * 0.6f + i * 2.4f), s[2], s[3] * k); MascotDraw.rotZ(m, s[4] + 0.12f * sin(time * 0.7f + i)); MascotDraw.rotY(m, 0.35f + 0.4f * sin(time * 0.5f + i * 1.3f)); gl.prop(BeastGeo.FEATHER, m, BeastGeo.FEATHER_COLORS, vp, ex, ey, ez) }
            for (s in sparks) if (s.life > 0f) { put(s.x, s.y, s.z, 0.15f * min(1f, s.life * 2.2f)); MascotDraw.rotZ(m, s.turn * 0.5f); MascotDraw.rotY(m, s.turn); gl.prop(BeastGeo.STAR, m, BeastGeo.STAR_COLORS, vp, ex, ey, ez) }
        }
        private var px0 = 0f
        private fun project(x: Float, y: Float, z: Float): Float { val q = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]; px0 = (vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / q; return (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / q }
        private fun backdrop() {
            val p = wall ?: return; GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(false); GLES20.glDisable(GLES20.GL_BLEND); GLES20.glUseProgram(p.id)
            val fy = project(0f, 0f, 0f); val fx = px0; val unit = project(0f, 1f, 0f) - fy; val hy = project(0f, -0.2f, -4.5f); val aspect = w.toFloat() / hgt
            val cy = project(0f, BeastGeo.RING_Y, RING_Z); val top = project(0f, BeastGeo.RING_Y + BeastGeo.RING, RING_Z)
            GLES20.glUniform4f(p.u("uAt"), fx, fy, hy, unit); GLES20.glUniform4f(p.u("uLook"), aspect, time, tilt, 0f); GLES20.glUniform4f(p.u("uRing"), 0f, (cy - fy) / unit, (top - cy) / unit, 0f)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad); GLES20.glEnableVertexAttribArray(0); GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 12, 0); GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDisableVertexAttribArray(0); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0); GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(true)
        }

        // ------------------------------------------------------------------ les images des boutons : la tête seule, par le même rendu
        private fun shoot(k: Beast, f: Funny) {
            val ids = IntArray(3); val n = SHOT * 2
            GLES20.glGenFramebuffers(1, ids, 0); GLES20.glGenTextures(1, ids, 1); GLES20.glGenRenderbuffers(1, ids, 2)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[1]); GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, n, n, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, ids[2]); GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, n, n)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, ids[0]); GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, ids[1], 0); GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, ids[2])
            if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE) {
                GLES20.glViewport(0, 0, n, n); GLES20.glDepthMask(true); GLES20.glClearColor(0f, 0f, 0f, 0f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
                val mid = BeastGeo.NECK + BeastGeo.HEAD + (if (k == Beast.LION) 0.02f else 0.16f); val t = if (k == Beast.LION) 2.44f else 2.02f; val d = t / 2f / tan(0.2f)
                MascotDraw.camera(shotVp, 0.40f, 1f, -d * 0.10f, mid + d * 0.04f, d, 0f, mid, 0f)
                val mo = BeastMotion(1); mo.still(f); animal(k, mo, shotVp, -d * 0.10f, mid + d * 0.04f, d, t / n * 1.25f, false)
                val buf = ByteBuffer.allocateDirect(n * n * 4).order(ByteOrder.nativeOrder()); GLES20.glReadPixels(0, 0, n, n, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
                // ligne du bas en premier : on retourne ; les couleurs sont déjà multipliées par leur transparence
                val row = n * 4; val a = ByteArray(row); val up = ByteBuffer.allocate(row * n); for (y in n - 1 downTo 0) { buf.position(y * row); buf.get(a); up.put(a) }; up.position(0)
                val big = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); big.copyPixelsFromBuffer(up); stage.onPicture(k, f, Bitmap.createScaledBitmap(big, SHOT, SHOT, true))
            }
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); GLES20.glDeleteFramebuffers(1, ids, 0); GLES20.glDeleteTextures(1, ids, 1); GLES20.glDeleteRenderbuffers(1, ids, 2)
        }

        private fun link(vs: String, fs: String): Prog {
            val p = GLES20.glCreateProgram(); val st = IntArray(1)
            for ((t, src) in listOf(GLES20.GL_VERTEX_SHADER to vs, GLES20.GL_FRAGMENT_SHADER to fs)) {
                val s = GLES20.glCreateShader(t); GLES20.glShaderSource(s, src.trim()); GLES20.glCompileShader(s); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, st, 0)
                if (st[0] == 0) throw IllegalStateException(GLES20.glGetShaderInfoLog(s)); GLES20.glAttachShader(p, s)
            }
            GLES20.glBindAttribLocation(p, 0, "aP"); GLES20.glBindAttribLocation(p, 1, "aN"); GLES20.glBindAttribLocation(p, 2, "aX"); GLES20.glLinkProgram(p); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, st, 0)
            if (st[0] == 0) throw IllegalStateException(GLES20.glGetProgramInfoLog(p))
            return Prog(p)
        }
    }

    private companion object {
        const val RING_Z = -1.02f; const val SHOT = 256
        val SIDES = floatArrayOf(-1f, 1f)
        /** Étoiles : place, taille. Plumes : place, taille, inclinaison. */
        val STARS = arrayOf(floatArrayOf(-1.22f, 2.72f, -0.55f, 0.105f), floatArrayOf(1.18f, 2.86f, -0.60f, 0.135f), floatArrayOf(-1.36f, 1.02f, -0.35f, 0.125f), floatArrayOf(1.42f, 1.62f, -0.45f, 0.110f), floatArrayOf(0.52f, 3.12f, -0.75f, 0.070f))
        val FEATHERS = arrayOf(floatArrayOf(-1.40f, 1.98f, -0.40f, 0.36f, 0.45f), floatArrayOf(1.34f, 2.30f, -0.50f, 0.40f, -0.50f), floatArrayOf(-0.78f, 3.02f, -0.75f, 0.28f, -0.75f))

        const val WALL_V = """
attribute vec3 aP; varying vec2 vQ;
void main() { vQ = aP.xy; gl_Position = vec4(aP.xy, 0.0, 1.0); }
"""
        /** La chambre floue, et le verre du miroir : ses reflets glissent quand l'enfant bouge la tête. */
        const val WALL_F = """
precision highp float;
varying vec2 vQ;
uniform vec4 uAt;      // pieds x, y ; horizon ; une unite de scene
uniform vec4 uLook;    // largeur / hauteur, temps, tete
uniform vec4 uRing;    // centre du miroir, rayon
float spot(vec2 p, vec2 c, float r, float soft) { return 1.0 - smoothstep(r - soft, r + soft, length(p - c)); }
void main() {
  vec2 p = vec2((vQ.x - uAt.x) * uLook.x, vQ.y - uAt.y) / uAt.w; float up = p.y - (uAt.z - uAt.y) / uAt.w; float t = uLook.y * 0.25;
  vec3 wall = mix(vec3(0.43, 0.27, 0.56), vec3(0.17, 0.12, 0.34), smoothstep(0.0, 4.6, up));
  wall += vec3(0.30, 0.13, 0.22) * exp(-pow(length(p - vec2(-2.6, 1.2)), 2.0) * 0.35) + vec3(0.10, 0.10, 0.28) * exp(-pow(length(p - vec2(2.7, 2.4)), 2.0) * 0.30);
  wall += vec3(1.00, 0.76, 0.46) * 0.20 * spot(p, vec2(-2.15 + 0.04 * sin(t), 3.35), 0.30, 0.06); wall += vec3(0.62, 0.60, 1.00) * 0.17 * spot(p, vec2(2.35, 3.75 + 0.05 * sin(t * 1.3)), 0.44, 0.07);
  wall += vec3(1.00, 0.62, 0.74) * 0.17 * spot(p, vec2(-2.55, 2.05 + 0.04 * sin(t * 0.8)), 0.40, 0.07); wall += vec3(0.50, 0.86, 1.00) * 0.13 * spot(p, vec2(2.75, 1.65), 0.26, 0.05);
  wall += vec3(1.00, 0.80, 0.52) * 0.15 * spot(p, vec2(0.95, 4.35 + 0.04 * sin(t)), 0.36, 0.06); wall += vec3(0.80, 0.66, 1.00) * 0.12 * spot(p, vec2(-1.05, 4.75), 0.26, 0.05); wall += vec3(1.0, 0.70, 0.55) * 0.12 * spot(p, vec2(1.9, 5.5), 0.42, 0.07);
  float down = max(-up, 0.0);
  vec3 fl = mix(vec3(0.56, 0.34, 0.60), vec3(0.34, 0.20, 0.47), smoothstep(0.0, 2.8, down)); fl += vec3(0.30, 0.17, 0.10) * exp(-dot(p * vec2(0.55, 1.5), p * vec2(0.55, 1.5)));
  vec3 c = mix(fl, wall, smoothstep(-0.10, 0.10, up));
  // le verre
  vec2 g = (p - uRing.xy) / uRing.z; float r = length(g);
  vec3 glass = mix(vec3(0.36, 0.30, 0.62), vec3(0.13, 0.17, 0.42), smoothstep(-0.9, 0.9, g.y)); glass += vec3(0.22, 0.30, 0.52) * exp(-dot(g - vec2(0.0, 0.05), g - vec2(0.0, 0.05)) * 2.2);
  float dg = g.x * 0.80 + g.y * 0.60 - 0.22 * uLook.z; glass += vec3(0.60, 0.70, 1.0) * (0.11 * (1.0 - smoothstep(0.10, 0.15, abs(dg - 0.42))) + 0.08 * (1.0 - smoothstep(0.03, 0.06, abs(dg - 0.66))) + 0.05 * (1.0 - smoothstep(0.16, 0.24, abs(dg + 0.55))));
  glass *= 1.0 - 0.45 * smoothstep(0.80, 1.0, r);
  c = mix(c, glass, 1.0 - smoothstep(0.985, 1.0, r)); c *= 1.0 - 0.42 * exp(-max(r - 1.04, 0.0) * 9.0) * step(1.0, r);
  c *= 1.0 - 0.10 * dot(vQ, vQ);
  float grain = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5; gl_FragColor = vec4(c + grain * 0.010, 1.0);
}
"""
    }
}
