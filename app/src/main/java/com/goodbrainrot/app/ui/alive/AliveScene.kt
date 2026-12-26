package com.goodbrainrot.app.ui.alive

import android.opengl.GLES20
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.STex
import com.goodbrainrot.app.ui.toy.ToyProg
import com.goodbrainrot.app.ui.toy.ToyScene
import com.goodbrainrot.app.ui.toy.ToyShaders
import com.goodbrainrot.app.ui.toy.mat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Une feuille à animer : ses points (ARGB non pré-multiplié, transparent là où le papier est nu) et sa taille. */
internal class Sheet(val px: IntArray, val w: Int, val h: Int)

/**
 * Le dessin sur la table : la feuille en haut de son bloc, la créature qu'on y découpe, puis qui se lève et s'en va.
 * [Life] décide de ce qu'elle fait ; ici, on la montre. Une unité du monde vaut [PX] points de la feuille.
 */
internal class AliveScene(private val sheet: Sheet, private val tap: FloatArray? = null) : ToyScene("Alive") {
    @Volatile var life: Life? = null; private set
    /** Rien à découper sur cette feuille. */
    @Volatile var empty = false; private set
    /** Ce que la scène fait à chaque image, avant de bouger la créature (la visite guidée, le doigt de l'enfant). */
    var script: ((Life, Float) -> Unit)? = null
    /** Découpe : 0 rien … 1 tout le tour. */
    var cut = 0f
    /** Caméra : 0 au-dessus de la feuille, 1 devant la table ; et ce qu'elle suit. */
    var low = 0f; var follow = 0f

    private lateinit var paper: Paper; private lateinit var desk: SMesh; private lateinit var top: SMesh; private lateinit var block: SMesh; private lateinit var wall: SMesh; private lateinit var crayons: SMesh
    private lateinit var draw: STex; private lateinit var fields: STex; private lateinit var eyeTex: STex; private var heartX = 0f; private var heartY = 0f
    private var eyeAt = IntArray(0); private var camX = 0f; private var camZ = 0f

    init { load() }

    override val sources get() = listOf(AliveShaders.PAPER_VS to AliveShaders.PAPER_FS, ToyShaders.LIT_VS to AliveShaders.DESK_FS, AliveShaders.PAPER_VS to AliveShaders.EYE_FS, AliveShaders.DEPTH_VS to ToyShaders.DEPTH_FS)

    override fun build() {
        val p = Puppet.of(sheet.px, sheet.w, sheet.h, tap); val b = MB(); val w = sheet.w / PX; val h = sheet.h / PX
        b.col(1f, 1f, 1f); val a0 = b.vtx(-40f, 0f, -40f, 0f, 1f, 0f, 0f, 0f); b.vtx(-40f, 0f, 14f, 0f, 1f, 0f, 0f, 1f); b.vtx(40f, 0f, 14f, 0f, 1f, 0f, 1f, 1f); b.vtx(40f, 0f, -40f, 0f, 1f, 0f, 1f, 0f); b.tri(a0, a0 + 1, a0 + 2); b.tri(a0, a0 + 2, a0 + 3); desk = b.build(); b.clear()
        val a2 = b.vtx(-60f, -5f, -39f, 0f, 0f, 1f, 0f, 0f); b.vtx(60f, -5f, -39f, 0f, 0f, 1f, 0f, 0f); b.vtx(60f, 50f, -39f, 0f, 0f, 1f, 0f, 0f); b.vtx(-60f, 50f, -39f, 0f, 0f, 1f, 0f, 0f); b.tri(a2, a2 + 1, a2 + 2); b.tri(a2, a2 + 2, a2 + 3); wall = b.build(); b.clear()
        val x = w / 2; val z = h / 2; b.col(1f, 1f, 1f); val a1 = b.vtx(-x, PAD, -z, 0f, 1f, 0f, 0f, 0f); b.vtx(-x, PAD, z, 0f, 1f, 0f, 0f, 1f); b.vtx(x, PAD, z, 0f, 1f, 0f, 1f, 1f); b.vtx(x, PAD, -z, 0f, 1f, 0f, 1f, 0f); b.tri(a1, a1 + 1, a1 + 2); b.tri(a1, a1 + 2, a1 + 3); top = b.build(); b.clear()
        b.col(1f, 1f, 1f, 0.85f); for (s in 0..3) { val nx = floatArrayOf(0f, 1f, 0f, -1f)[s]; val nz = floatArrayOf(1f, 0f, -1f, 0f)[s]; val tx = nz; val tz = -nx; val cx = nx * x; val cz = nz * z; val l = if (nx == 0f) x else z
            val o = b.vtx(cx - tx * l, 0f, cz - tz * l, nx, 0f, nz, 0f, 0f); b.vtx(cx + tx * l, 0f, cz + tz * l, nx, 0f, nz, 1f, 0f); b.vtx(cx + tx * l, PAD, cz + tz * l, nx, 0f, nz, 1f, 1f); b.vtx(cx - tx * l, PAD, cz - tz * l, nx, 0f, nz, 0f, 1f); b.tri(o, o + 1, o + 2); b.tri(o, o + 2, o + 3) }
        block = b.build(); b.clear()
        for ((k, c) in listOf(floatArrayOf(-x - 0.95f, -0.75f, 72f, 0.86f, 0.30f, 0.24f), floatArrayOf(-x - 0.62f, 0.55f, 104f, 0.25f, 0.50f, 0.80f), floatArrayOf(-x - 1.42f, 0.70f, 38f, 0.95f, 0.72f, 0.22f), floatArrayOf(x + 1.5f, -2.0f, 128f, 0.36f, 0.66f, 0.38f)).withIndex()) crayon(b, c, k)
        crayons = b.build(); b.clear()
        if (p == null) { empty = true; draw = STex.of(sheet.w, sheet.h, sheet.px, false); fields = STex.of(1, 1, intArrayOf(255 shl 24), false, false); eyeTex = STex.of(1, 1, intArrayOf(0), false, false); return }
        val eyes = EyeFinder.find(p.cut, p.bones).ifEmpty { EyeFinder.offer(p.bones) }; val art = EyeArt.of(sheet.px, sheet.w, sheet.h, eyes)
        draw = STex.of(sheet.w, sheet.h, art.drawing, false); eyeTex = STex.of(EyeArt.W, EyeArt.H, art.atlas, false)
        val c = p.cut; val fw = c.w - 2 * RIM; val fh = c.h - 2 * RIM
        fields = STex.of(fw, fh, IntArray(fw * fh) { val v = (c.field[(it / fw + RIM) * c.w + it % fw + RIM] * 4f + 128.5f).toInt().coerceIn(0, 255); 255 shl 24 or (v shl 16) or (v shl 8) or v }, false, false)
        heartX = p.bones.coreX; heartY = -p.bones.coreY; eyeAt = IntArray(eyes.size) { p.nearest(eyes[it].x, eyes[it].y) }
        paper = Paper(p, sheet.w, sheet.h)
        life = Life(p, eyes).also { it.x = p.ox - sheet.w / 2f; it.z = p.oy - sheet.h / 2f; camX = it.x / PX }
    }

    /** Un crayon gras couché sur la table : bout taillé, papier mat autour. */
    private fun crayon(b: MB, c: FloatArray, seed: Int) {
        val r = 0.105f; val l = 1.35f; b.push(); b.translate(c[0], r, c[1]); b.rotate(c[2], 0f, 1f, 0f); b.rotate(seed * 40f, 1f, 0f, 0f)
        // (abscisse, rayon, clarté) d'un bout à l'autre
        val prof = arrayOf(floatArrayOf(0f, 0f, 1f), floatArrayOf(0f, 0.96f, 1f), floatArrayOf(0.02f, 1f, 1f), floatArrayOf(0.10f, 1f, 1f), floatArrayOf(0.10f, 1.05f, 0.72f), floatArrayOf(0.16f, 1.05f, 0.72f), floatArrayOf(0.16f, 1.05f, 1.12f), floatArrayOf(0.72f, 1.05f, 1.12f), floatArrayOf(0.72f, 1.05f, 0.72f), floatArrayOf(0.78f, 1.05f, 0.72f), floatArrayOf(0.78f, 1f, 1f), floatArrayOf(0.84f, 1f, 1f), floatArrayOf(0.985f, 0.36f, 1f), floatArrayOf(1f, 0.24f, 1f), floatArrayOf(1.004f, 0f, 1f))
        b.mat(0.03f) { val seg = 20
            for (k in 0 until prof.size - 1) { val p = prof[k]; val q = prof[k + 1]; if (p[0] == q[0] && p[1] == q[1]) continue; val dx = (q[0] - p[0]) * l; val dr = (q[1] - p[1]) * r; val n = max(1e-5f, sqrt(dx * dx + dr * dr)); val nx = -dr / n; val nr = dx / n; val base = b.nv
                for (e in 0..1) { val t = if (e == 0) p else q; b.col(min(1f, c[3] * t[2]), min(1f, c[4] * t[2]), min(1f, c[5] * t[2])); for (j in 0..seg) { val a = j * 6.2831853f / seg; b.vtx((t[0] - 0.5f) * l, cos(a) * t[1] * r, sin(a) * t[1] * r, nx, cos(a) * nr, sin(a) * nr, 0f, 0f) } }
                for (j in 0 until seg) { val a = base + j; val d = a + seg + 1; b.tri(a, d, a + 1); b.tri(a + 1, d, d + 1) } } }
        b.pop()
    }

    private fun ground(x: Float, z: Float): Float { val d = max(abs(x) - sheet.w / 2f, abs(z) - sheet.h / 2f); return PAD * PX * (1f - ((d + 30f) / 50f).coerceIn(0f, 1f)) }

    override fun frame(dt: Float) {
        val l = life; if (l != null) { script?.invoke(l, dt); l.step(dt); paper.fill(l, ground(l.x, l.z)) }
        val li = light; li.set(li.keyDir, -0.46f, 0.70f, 0.56f); li.set(li.keyCol, 2.10f, 1.84f, 1.50f); li.set(li.sky, 0.42f, 0.47f, 0.60f); li.set(li.ground, 0.30f, 0.23f, 0.18f); li.set(li.rim, 0.05f, 0.05f, 0.06f)
        li.set(li.fog, 0.26f, 0.165f, 0.115f); li.fogK = 0.11f; li.expo = 0.92f; li.grade[0] = 0f; li.grade[1] = 0.20f; li.grade[2] = 1.10f; li.balls.fill(0f)
        // ---- la caméra : d'abord la feuille vue de dessus, puis on descend au niveau de la table
        val asp = viewW.toFloat() / viewH; val e = low * low * (3f - 2f * low); val tx = if (l == null) 0f else l.x / PX; val tz = if (l == null) 0f else l.z / PX
        val s = 1f - exp(-dt * 3.4f); camX += (tx * follow - camX) * s; camZ += (tz * follow * 0.6f - camZ) * s
        val tall = (l?.puppet?.height ?: 900f) / PX; val fov = 34f; val half = kotlin.math.tan(fov * 0.5f * 0.01745f)
        val h0 = max(sheet.h / PX * 0.56f / half, sheet.w / PX * 0.60f / half / asp); val broad = (l?.puppet?.width ?: 700f) / PX
        val d1 = max((max(tall, 1.3f) * 0.66f + 0.36f) / half, max(1.25f, broad * 0.75f) / half / asp)
        val ex = 0f + (camX + 0.35f * min(1f, asp)) * e; val ey = h0 + (tall * 0.62f + d1 * 0.20f - h0) * e; val ez = 0.10f * h0 * (1f - e) + (camZ + d1 * 0.96f) * e
        val ty = (tall * 0.50f) * e; camera(ex, ey, ez, camX * e, ty, 0.02f * (1f - e) + camZ * e, fov, 0.5f, 60f)
        shadowBox(camX * e, 0.4f, camZ * e, 3.6f)
        val dist = sqrt((ex - tx) * (ex - tx) + (ey - ty) * (ey - ty) + (ez - tz) * (ez - tz)); li.fogStart = dist + 2.2f; li.focusNear = 0f; li.focusFar = dist + 1.6f + 6f * (1f - e); li.blurNear = 0f; li.blurFar = 0.07f * e; li.blurMax = 0.45f
        put(crayons, IDENT, sss = 0.1f)
    }

    override fun casts(sunVP: FloatArray) {
        if (life == null || cut < 1f) return
        val p = extra[3]; p.use(); GLES20.glUniformMatrix4fv(p.u("uVP"), 1, false, sunVP, 0); paper.bind(gen); paper.draw()
    }

    override fun solids() {
        val l = life
        val d = extra[1]; lights(d, vp, eye[1]); textures(d); GLES20.glUniform4f(d.u("uTint"), 1f, 1f, 1f, 1f); GLES20.glUniform3f(d.u("uCut"), if (cut > 0f) cut.coerceAtMost(1f) else -1f, if (l != null && cut >= 1f) 1f else 0f, 0f); GLES20.glUniform2f(d.u("uHeart"), heartX, heartY)
        for ((k, m) in arrayOf(desk, top, block, wall).withIndex()) { GLES20.glUniform4f(d.u("uMat"), k.toFloat(), 0f, 1f / PX, 0f); plain(d, m, IDENT) }
        if (l == null) return
        val p = extra[0]
        if (cut >= 1f) { lights(p, vp, eye[1]); textures(p); GLES20.glUniform4f(p.u("uMat"), 0f, ground(l.x, l.z) / PX, 0f, 0f); paper.bind(gen); paper.draw() }
        // les yeux, posés sur le recto, et au verso comme si l'encre avait traversé
        val y = extra[2]; lights(y, vp, eye[1]); eyeTex.bind(gen, 1); GLES20.glUniform1i(y.u("uEyes"), 1); GLES20.glUniform3f(y.u("uLid"), 0.16f, 0.14f, 0.21f)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE); GLES20.glDepthMask(false)
        paper.eyes(gen) { i ->
            val e = l.eyes[i]; val dot = e.drawn && e.pr <= 0f; val r = min(e.rx, e.ry)
            GLES20.glUniform4f(y.u("uEyeA"), i.toFloat(), l.open, 1f, (if (dot) 0.20f else 3.6f / e.ry).coerceIn(0.05f, 0.22f))
            if (dot) GLES20.glUniform4f(y.u("uEyeB"), 0f, 0f, 0f, 0f)
            else { val roam = max(0f, r * 0.80f - e.pr); val dx = e.px - e.x; val dy = e.py - e.y
                GLES20.glUniform4f(y.u("uEyeB"), (dx * 0.35f + l.gazeX * roam) / (e.rx * EyeArt.GLOBE), (dy * 0.35f - l.gazeY * roam) / (e.ry * EyeArt.GLOBE), e.pr * EyeArt.PUPIL / (e.rx * EyeArt.GLOBE), e.pr * EyeArt.PUPIL / (e.ry * EyeArt.GLOBE)) }
        }
        GLES20.glDepthMask(true); GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun textures(p: ToyProg) { draw.bind(gen, 1); fields.bind(gen, 2); GLES20.glUniform1i(p.u("uDraw"), 1); GLES20.glUniform1i(p.u("uField"), 2); GLES20.glUniform2f(p.u("uSheet"), sheet.w.toFloat(), sheet.h.toFloat()) }

    /** Le maillage de la créature, recalculé à chaque image : recto, verso, tranche, puis un carré par œil et par face. */
    private inner class Paper(private val p: Puppet, w: Int, h: Int) {
        private val n = p.mesh.n; private val e = p.mesh.edge; private val ne = e.size / 2; private val eyesFrom = 2 * n + 4 * ne; private val slots = EyeArt.MOST * 2; private val total = eyesFrom + slots * 4
        private val v = FloatArray(total * 6); private val fb = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        private val st = FloatArray(total * 4); private val ix = ShortArray(p.mesh.tri.size * 2 + ne * 6 + slots * 6); private val body = p.mesh.tri.size * 2 + ne * 6
        private var vbo = 0; private var sbo = 0; private var ibo = 0; private var at = -1; private var fresh = false
        init {
            for (i in 0 until n) for (k in 0..1) { val o = (i + k * n) * 4; st[o] = p.mesh.x[i] / w; st[o + 1] = p.mesh.y[i] / h; st[o + 2] = k.toFloat() }
            var q = 0; val t = p.mesh.tri
            for (i in t.indices step 3) { ix[q++] = t[i].toShort(); ix[q++] = t[i + 1].toShort(); ix[q++] = t[i + 2].toShort() }
            for (i in t.indices step 3) { ix[q++] = (t[i] + n).toShort(); ix[q++] = (t[i + 2] + n).toShort(); ix[q++] = (t[i + 1] + n).toShort() }
            for (i in 0 until ne) { val o = 2 * n + i * 4; for (k in 0..3) { val a = e[i * 2 + k % 2]; st[(o + k) * 4] = p.mesh.x[a] / w; st[(o + k) * 4 + 1] = p.mesh.y[a] / h; st[(o + k) * 4 + 2] = 2f }
                for (k in intArrayOf(0, 2, 1, 1, 2, 3)) ix[q++] = (o + k).toShort() }
            for (i in 0 until slots) { val o = eyesFrom + i * 4; for (k in 0..3) { st[(o + k) * 4] = if (k % 2 == 0) -1f else 1f; st[(o + k) * 4 + 1] = if (k < 2) -1f else 1f }
                for (k in intArrayOf(0, 2, 1, 1, 2, 3)) ix[q++] = (o + k).toShort() }
        }
        private val t3 = FloatArray(4)
        fun fill(l: Life, floor: Float) {
            val c = cos(l.yaw); val s = sin(l.yaw); val k = 1f / PX; val y0 = l.y + floor + 1.2f
            fun put(i: Int, x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) { val o = i * 6
                v[o] = (l.x + x * c + z * s) * k; v[o + 1] = (y0 + y) * k; v[o + 2] = (l.z - x * s + z * c) * k; v[o + 3] = nx * c + nz * s; v[o + 4] = ny; v[o + 5] = nz * c - nx * s }
            val a = p.pos; val b = p.nrm
            for (i in 0 until n) { val o = i * 3; put(i, a[o], a[o + 1], a[o + 2], b[o], b[o + 1], b[o + 2]); put(i + n, a[o] - b[o] * THICK, a[o + 1] - b[o + 1] * THICK, a[o + 2] - b[o + 2] * THICK, -b[o], -b[o + 1], -b[o + 2]) }
            for (i in 0 until ne) { val p0 = e[i * 2] * 3; val p1 = e[i * 2 + 1] * 3; val tx = a[p1] - a[p0]; val ty = a[p1 + 1] - a[p0 + 1]; val tz = a[p1 + 2] - a[p0 + 2]; val nx = b[p0]; val ny = b[p0 + 1]; val nz = b[p0 + 2]
                var x = ty * nz - tz * ny; var y = tz * nx - tx * nz; var z = tx * ny - ty * nx; val d = max(1e-4f, sqrt(x * x + y * y + z * z)); x /= d; y /= d; z /= d; val o = 2 * n + i * 4
                for (j in 0..3) { val q = if (j % 2 == 0) p0 else p1; val h = if (j < 2) 0f else THICK; put(o + j, a[q] - b[q] * h, a[q + 1] - b[q + 1] * h, a[q + 2] - b[q + 2] * h, x, y, z) } }
            for ((i, g) in l.eyes.take(EyeArt.MOST).withIndex()) for (f in 0..1) for (j in 0..3) {
                val at = eyeAt[i]; val u = if (j % 2 == 0) -1f else 1f; val w = if (j < 2) 1f else -1f; val o = eyesFrom + (i * 2 + f) * 4 + j
                p.place(g.x + u * g.rx * EyeArt.GLOBE - p.ox, p.oy - g.y + w * g.ry * EyeArt.GLOBE, if (f == 0) p.plump + 2.5f else -THICK - 2.5f, at, t3); val x = t3[0]; val y = t3[1]; val z = t3[2]; val m = at * 3; val sg = if (f == 0) 1f else -1f
                put(o, x, y, z, b[m] * sg, b[m + 1] * sg, b[m + 2] * sg) }
            fresh = true
        }
        fun bind(g: Int) {
            if (at != g) { at = g; val id = IntArray(3); GLES20.glGenBuffers(3, id, 0); vbo = id[0]; sbo = id[1]; ibo = id[2]; fresh = true
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, sbo); val b = ByteBuffer.allocateDirect(st.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); b.put(st).position(0); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, st.size * 4, b, GLES20.GL_STATIC_DRAW)
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo); val s = ByteBuffer.allocateDirect(ix.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); s.put(ix).position(0); GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, ix.size * 2, s, GLES20.GL_STATIC_DRAW) }
            for (i in 0..3) GLES20.glEnableVertexAttribArray(i)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, sbo); GLES20.glVertexAttribPointer(2, 2, GLES20.GL_FLOAT, false, 16, 0); GLES20.glVertexAttribPointer(3, 2, GLES20.GL_FLOAT, false, 16, 8)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            if (fresh) { fresh = false; fb.position(0); fb.put(v).position(0); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, v.size * 4, fb, GLES20.GL_STREAM_DRAW) }
            GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 24, 0); GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, 24, 12)
        }
        fun draw() = GLES20.glDrawElements(GLES20.GL_TRIANGLES, body, GLES20.GL_UNSIGNED_SHORT, 0)
        inline fun eyes(g: Int, each: (Int) -> Unit) { val l = life ?: return; bind(g); GLES20.glEnable(GLES20.GL_CULL_FACE); for (i in 0 until min(EyeArt.MOST, l.eyes.size)) { each(i); GLES20.glCullFace(GLES20.GL_BACK); quad(i * 2); if (cut >= 1f) { GLES20.glCullFace(GLES20.GL_FRONT); quad(i * 2 + 1) } }; GLES20.glCullFace(GLES20.GL_BACK); GLES20.glDisable(GLES20.GL_CULL_FACE) }
        fun quad(k: Int) = GLES20.glDrawElements(GLES20.GL_TRIANGLES, 6, GLES20.GL_UNSIGNED_SHORT, (body + k * 6) * 2)
    }

    companion object {
        /** Points de la feuille par unité du monde ; épaisseur de la créature, en points ; hauteur du bloc de papier. */
        const val PX = 450f
        private const val THICK = 8f
        private const val PAD = 0.045f
    }
}
