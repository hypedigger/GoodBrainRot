package com.goodbrainrot.app.ui.alive

import android.opengl.GLES20
import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.STex
import com.goodbrainrot.app.ui.toy.ToyProg
import com.goodbrainrot.app.ui.toy.ToyScene
import com.goodbrainrot.app.ui.toy.ToyShaders
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Une feuille à animer : ses points (ARGB non pré-multiplié, transparent là où le papier est nu) et sa taille. */
internal class Sheet(val px: IntArray, val w: Int, val h: Int)

/** Où l'on en est : la feuille à plat (on choisit, on pose les yeux), la naissance, la promenade sur la table, la course. */
internal enum class Act { SHEET, BIRTH, STROLL, DASH }

/**
 * Le dessin sur la table : la feuille en haut de son bloc, la créature qu'on y découpe, puis qui se lève et s'en va.
 * [Life] décide de ce qu'elle fait, [Dash] des règles de la course ; ici, on les montre. Une unité du monde vaut [PX]
 * points de la feuille. Tout ce que l'écran demande passe par [post] et s'exécute sur le fil du dessin.
 */
internal class AliveScene(private val sheet: Sheet, private val tap: FloatArray? = null) : ToyScene("Alive") {
    val life: Life? get() = cast?.life
    /** Rien à découper sur cette feuille. */
    @Volatile var empty = false; private set
    @Volatile var act = Act.BIRTH; private set
    /** La course en cours ; [heard] : ce qu'elle a à raconter à l'écran. */
    @Volatile var dash: Dash? = null; private set
    val heard = ConcurrentLinkedQueue<DashEvent>()
    /** Vrai : tout s'arrête (menu de pause). */
    @Volatile var still = false
    /** Ce que la scène fait à chaque image, avant de bouger la créature (la naissance, la visite guidée). */
    var script: ((Life, Float) -> Unit)? = null
    /** Découpe : 0 rien … 1 tout le tour. */
    var cut = 0f
    /** Caméra : 0 au-dessus de la feuille, 1 devant la table ; et ce qu'elle suit. */
    var low = 0f; var follow = 0f

    /** Une créature et tout ce qu'il faut pour la montrer. */
    private inner class Cast(p: Puppet) {
        private val art = EyeArt.of(sheet.px, sheet.w, sheet.h, EyeFinder.find(p.cut, p.bones, sheet.px, sheet.w).ifEmpty { EyeFinder.rings(p.cut, p.bones) }.ifEmpty { EyeFinder.offer(p.bones) })
        val eyes = art.eyes
        val draw = STex.of(sheet.w, sheet.h, art.drawing, false); val eyeTex = STex.of(EyeArt.W, EyeArt.H, art.atlas, false)
        val fields = p.cut.let { c -> val fw = c.w - 2 * RIM; val fh = c.h - 2 * RIM
            STex.of(fw, fh, IntArray(fw * fh) { val v = (c.field[(it / fw + RIM) * c.w + it % fw + RIM] * 4f + 128.5f).toInt().coerceIn(0, 255); 255 shl 24 or (v shl 16) or (v shl 8) or v }, false, false) }
        val heartX = p.bones.coreX; val heartY = -p.bones.coreY
        val life = Life(p, eyes).also { it.x = p.ox - sheet.w / 2f; it.z = p.oy - sheet.h / 2f }
        val paper = Paper(p, life, sheet.w, sheet.h)
        /** Sa taille pendant la course : toutes ont à peu près la même. */
        val fit = 1.30f * PX / max(p.height, 0.80f * p.width)
        fun free(g: Int) { paper.free(g); draw.free(g); fields.free(g); eyeTex.free(g) }
    }
    @Volatile private var cast: Cast? = null
    private lateinit var things: DeskThings; private lateinit var bare: STex; private lateinit var none: STex
    private val todo = ConcurrentLinkedQueue<() -> Unit>()
    private var camX = 0f; private var camZ = 0f; private var veil = 0f; private var veilTo = 0f; private var behind: (() -> Unit)? = null; private var swing = 0; private var lift = 0f
    private val errand = Errand(); private var birth: Birth? = null; private var size = 1f; private val m = FloatArray(16); @Volatile private var looking = false

    init { load() }

    override val sources get() = listOf(AliveShaders.PAPER_VS to AliveShaders.PAPER_FS, ToyShaders.LIT_VS to AliveShaders.DESK_FS, AliveShaders.PAPER_VS to AliveShaders.EYE_FS, AliveShaders.DEPTH_VS to ToyShaders.DEPTH_FS)

    override fun build() {
        things = DeskThings(sheet.w / PX, sheet.h / PX, PAD)
        val p = Puppet.of(sheet.px, sheet.w, sheet.h, tap)
        bare = if (p == null) STex.of(sheet.w, sheet.h, sheet.px, false) else STex.of(1, 1, intArrayOf(0), false, false); none = STex.of(1, 1, intArrayOf(255 shl 24), false, false)
        if (p == null) empty = true else cast = Cast(p).also { camX = it.life.x / PX }
    }

    // ------------------------------------------------------------------ ce que l'écran demande
    fun post(what: () -> Unit) { todo.add(what) }
    /** La feuille à plat, avant toute chose : on montre qui va se lever. */
    fun lay() { act = Act.SHEET; low = 0f; follow = 0f; cut = 0f }

    /** L'enfant montre un autre morceau de sa feuille, en ([x], [y]) ; [done] dit s'il y avait bien quelque chose. */
    fun choose(x: Float, y: Float, done: (Boolean) -> Unit) {
        if (looking || act != Act.SHEET) return
        if (!inked(x, y) && !inside(x, y)) { done(false); return }
        looking = true
        Thread({
            val next = try { Puppet.of(sheet.px, sheet.w, sheet.h, floatArrayOf(x, y))?.let { Cast(it) } } catch (_: OutOfMemoryError) { null }
            post { looking = false; val old = cast; if (next != null && act == Act.SHEET) { cast = next; old?.free(gen) }; done(next != null) }
        }, "alive-cut").start()
    }
    /** Au milieu d'une tête vide : de l'encre des quatre côtés. */
    private fun inside(x: Float, y: Float): Boolean {
        val a = x.toInt(); val b = y.toInt(); if (a !in 0 until sheet.w || b !in 0 until sheet.h) return false
        fun ink(i: Int, j: Int) = sheet.px[j * sheet.w + i] ushr 24 > 90
        return (0..a).any { ink(it, b) } && (a until sheet.w).any { ink(it, b) } && (0..b).any { ink(a, it) } && (b until sheet.h).any { ink(a, it) }
    }
    private fun inked(x: Float, y: Float): Boolean { var dy = -48; while (dy <= 48) { var dx = -48; while (dx <= 48) { val a = x.toInt() + dx; val b = y.toInt() + dy; if (a in 0 until sheet.w && b in 0 until sheet.h && sheet.px[b * sheet.w + a] ushr 24 > 90) return true; dx += 6 }; dy += 6 }; return false }

    /** L'œil collé le plus proche de ce point de la feuille, à portée de doigt ; -1 : aucun. */
    fun eyeNear(x: Float, y: Float): Int { val l = life ?: return -1; var b = -1; var d = 95f; for ((i, e) in l.eyes.withIndex()) if (!e.drawn) { val q = hypot(e.x - x, e.y - y); if (q < d) { d = q; b = i } }; return b }
    /** Pose l'œil [i] là ; il reste sur la créature. */
    fun moveEye(i: Int, x: Float, y: Float) = post {
        val l = cast?.life ?: return@post; val e = l.eyes.getOrNull(i) ?: return@post
        if (act == Act.SHEET && l.puppet.cut.at(x, y) > e.rx * 0.45f) l.eyes = l.eyes.mapIndexed { k, o -> if (k == i) Eye(x, y, o.rx, o.ry, x, y, o.pr, false) else o }
    }

    fun wake() = post { val l = cast?.life ?: return@post; if (act != Act.SHEET) return@post; val b = Birth(this); birth = b; act = Act.BIRTH; script = { _, dt -> b.step(l, dt); if (b.over) { act = Act.STROLL; script = null; errand.stop(l) } } }

    /** Un doigt sur la table, en promenade : elle y va ; sur elle : une cabriole, chaque fois une autre. Rend vrai si c'était elle. */
    fun touch(fx: Float, fy: Float, done: (Boolean) -> Unit) = post {
        val l = cast?.life ?: return@post; if (act != Act.STROLL) return@post
        val p = FloatArray(2); val h = l.puppet.height / PX; project(vp, l.x / PX, h * 0.5f, l.z / PX, p); val a = p[0]; val b = p[1]; project(vp, l.x / PX, 0f, l.z / PX, p); val tall = abs(p[1] - b) * 2f
        val wide = tall * l.puppet.width / l.puppet.height * viewH / viewW
        if (abs(fx - a) < wide * 0.55f + 0.03f && abs(fy - b) < tall * 0.55f + 0.02f) { errand.stop(l); when (swing++ % 3) { 0 -> l.jump(); 1 -> l.turnAround(); else -> l.jump(1.25f) }; done(true); return@post }
        val q = onTable(fx, fy) ?: return@post
        // (à gauche de la feuille, il y a les crayons : on ne passe que devant)
        val z = q[1].coerceIn(-sheet.h / 2f - 120f, sheet.h / 2f + 330f); errand.go(q[0].coerceIn(-sheet.w / 2f - if (z > 640f) 700f else 20f, sheet.w / 2f + 900f), z); done(false)
    }

    /** Le point de l'écran (fractions, y vers le bas) sur la table, en points de la feuille depuis son milieu ; null : au-dessus de l'horizon. */
    fun onTable(fx: Float, fy: Float): FloatArray? {
        val inv = FloatArray(16); if (!Matrix.invertM(inv, 0, vp, 0)) return null
        val a = FloatArray(4); val b = FloatArray(4); val x = fx * 2f - 1f; val y = 1f - fy * 2f
        Matrix.multiplyMV(a, 0, inv, 0, floatArrayOf(x, y, -1f, 1f), 0); Matrix.multiplyMV(b, 0, inv, 0, floatArrayOf(x, y, 1f, 1f), 0)
        val y0 = a[1] / a[3]; val y1 = b[1] / b[3]; if (y1 >= 0f || y0 <= 0f) return null
        val t = y0 / (y0 - y1); val x0 = a[0] / a[3]; val z0 = a[2] / a[3]; return floatArrayOf((x0 + (b[0] / b[3] - x0) * t) * PX, (z0 + (b[2] / b[3] - z0) * t) * PX)
    }

    /** Une course neuve, derrière un voile ; elle court du côté où elle regarde. */
    fun race(level: Int, seed: Long) = post { heard.clear(); dim {
        val c = cast ?: return@dim; val l = c.life; val d = Dash(level, seed); dash = d; act = Act.DASH; script = null; cut = 1f; low = 1f; follow = 1f
        errand.stop(l); l.settle(); l.wave(false); l.lookFree(); size = c.fit; l.z = sheet.h / 2f + 260f; l.x = 0f; camX = side(l) * 1.2f; camZ = l.z / PX
    } }
    /** Retour à la promenade, à côté de sa feuille. */
    fun rest() = post { dim { val l = cast?.life ?: return@dim; dash = null; act = Act.STROLL; l.ride = Float.NaN; l.pace = 1f; l.heading = 0f; size = 1f; l.x = 0f; l.z = sheet.h * 0.1f; camX = 0f; camZ = 0f } }
    fun press(on: Boolean) = post { dash?.press(on) }
    private fun dim(then: () -> Unit) { behind = then; veilTo = 1f }
    private fun side(l: Life) = if (l.nose < 0) -1f else 1f

    // ------------------------------------------------------------------ l'image
    // (un dessin dont les pieds touchent le bas de la feuille est encore dessus : on ne descend qu'une fois le bord passé)
    private fun ground(x: Float, z: Float): Float { if (act == Act.DASH) return 0f; val d = max(abs(x) - sheet.w / 2f, abs(z) - sheet.h / 2f); return PAD * PX * (1f - ((d - 16f) / 40f).coerceIn(0f, 1f)) }

    override fun frame(dt: Float) {
        while (true) (todo.poll() ?: break)()
        veil += ((veilTo - veil) * (1f - exp(-dt * 11f))); if (veilTo > 0f && veil > 0.97f) { behind?.invoke(); behind = null; veilTo = 0f }
        val step = if (still) 0f else dt; val c = cast; val l = c?.life
        if (c != null && l != null && step > 0f) {
            script?.invoke(l, step); if (act == Act.STROLL) errand.step(l, step)
            val d = dash; if (act == Act.DASH && d != null) run(d, l, step)
            l.step(step)
            if (act == Act.DASH && d != null) l.x = side(l) * d.x * PX
            c.paper.fill(size, ground(l.x, l.z))
        }
        val li = light; li.set(li.keyDir, -0.46f, 0.70f, 0.56f); li.set(li.keyCol, 2.10f, 1.84f, 1.50f); li.set(li.sky, 0.42f, 0.47f, 0.60f); li.set(li.ground, 0.30f, 0.23f, 0.18f); li.set(li.rim, 0.05f, 0.05f, 0.06f)
        li.set(li.fog, 0.26f, 0.165f, 0.115f); li.fogK = 0.11f; li.expo = 0.92f; li.grade[0] = 0f; li.grade[1] = 0.20f; li.grade[2] = 1.10f; li.grade[3] = veil; li.set(li.fade, 0.22f, 0.15f, 0.11f); li.balls.fill(0f)
        if (act == Act.DASH) sideOn(step, l) else overIt(dt, l)
        things.show(this, m, camX, act == Act.DASH, dash, if (l == null) 1f else side(l), (l?.z ?: 0f) / PX)
    }

    /** La course fait avancer les règles ; les jambes prennent la cadence qui va avec la vitesse. */
    private fun run(d: Dash, l: Life, dt: Float) {
        if (veilTo <= 0f) d.step(dt)
        while (true) { val e = d.heard.removeFirstOrNull() ?: break; if (e is DashEvent.Hit) l.daze(); heard.add(e) }
        l.ride = d.y * PX / size; l.face(0f); l.heading = if (d.over) 0f else side(l)
        val want = d.speed * PX / size; if (l.stride > 1f && want > 1f) l.pace = (l.pace * (1f + (want / l.stride - 1f) * min(1f, dt * 2f))).coerceIn(0.5f, 3.2f)
    }

    /** Caméra de la feuille et de la promenade : d'abord vue de dessus, puis on descend au niveau de la table. */
    private fun overIt(dt: Float, l: Life?) {
        val asp = viewW.toFloat() / viewH; val e = low * low * (3f - 2f * low); val tx = if (l == null) 0f else l.x / PX; val tz = if (l == null) 0f else l.z / PX
        val s = 1f - exp(-dt * 3.4f); camX += (tx * follow - camX) * s; camZ += (tz * follow * 0.6f - camZ) * s
        val tall = (l?.puppet?.height ?: 900f) / PX; val half = kotlin.math.tan(FOV * 0.5f * 0.01745f)
        val h0 = max(sheet.h / PX * 0.56f / half, sheet.w / PX * 0.60f / half / asp); val broad = (l?.puppet?.width ?: 700f) / PX
        val d1 = max((max(tall, 1.3f) * 0.66f + 0.36f) / half, max(1.25f, broad * 0.75f) / half / asp)
        val ex = 0f + (camX + 0.35f * min(1f, asp)) * e; val ey = h0 + (tall * 0.62f + d1 * 0.20f - h0) * e; val ez = 0.10f * h0 * (1f - e) + (camZ + d1 * 0.96f) * e
        val ty = (tall * 0.50f) * e; camera(ex, ey, ez, camX * e, ty, 0.02f * (1f - e) + camZ * e, FOV, 0.5f, 60f)
        shadowBox(camX * e, 0.4f, camZ * e, 3.6f)
        sharp(sqrt((ex - tx) * (ex - tx) + (ey - ty) * (ey - ty) + (ez - tz) * (ez - tz)), e)
    }
    /** Caméra de la course : de côté, un peu haute, la créature au premier tiers pour voir venir. */
    private fun sideOn(dt: Float, l: Life?) {
        val asp = viewW.toFloat() / viewH; val half = kotlin.math.tan(FOV * 0.5f * 0.01745f); val wide = max(4.0f, 3.5f * asp); val over = 0.20f + 0.30f * (1f - asp).coerceIn(0f, 0.6f); val d = wide / asp / 2f / half
        val z = (l?.z ?: 0f) / PX; val go = if (l == null) 1f else side(l); val tx = (l?.x ?: 0f) / PX + go * wide * 0.27f
        camX += (tx - camX) * (1f - exp(-dt * 9f)); lift += ((dash?.y ?: 0f) - lift) * (1f - exp(-dt * 6f)); val ty = 0.62f + 0.05f * d + 0.30f * lift
        camera(camX - go * 0.04f * d, ty + d * over, z + d * (1.02f - over * 0.25f), camX, ty, z, FOV, 0.5f, 60f)
        shadowBox(camX, 0.4f, z, min(5.2f, max(3.2f, wide * 0.62f))); sharp(d, 1f)
    }
    private fun sharp(d: Float, e: Float) { val li = light; li.fogStart = d + 2.2f; li.focusNear = 0f; li.focusFar = d + 1.6f + 6f * (1f - e); li.blurNear = 0f; li.blurFar = 0.07f * e; li.blurMax = 0.45f }

    override fun casts(sunVP: FloatArray) {
        val c = cast ?: return; if (cut < 1f) return
        val p = extra[3]; p.use(); GLES20.glUniformMatrix4fv(p.u("uVP"), 1, false, sunVP, 0); c.paper.bind(gen); c.paper.draw()
    }

    override fun solids() {
        val c = cast; val l = c?.life
        val d = extra[1]; lights(d, vp, eye[1]); textures(d, c); GLES20.glUniform4f(d.u("uTint"), 1f, 1f, 1f, 1f); GLES20.glUniform2f(d.u("uHeart"), c?.heartX ?: 0f, c?.heartY ?: 0f)
        GLES20.glUniform3f(d.u("uCut"), if (cut > 0f) cut.coerceAtMost(1f) else -1f, if (c != null && cut >= 1f) 1f else 0f, if (act == Act.SHEET && c != null) 1f else 0f)
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, camX, 0f, 0f)
        for (k in 0..3) { GLES20.glUniform4f(d.u("uMat"), k.toFloat(), 0f, 1f / PX, 0f); plain(d, things.plane(k), if (k == 0 || k == 3) m else IDENT) }
        if (c == null || l == null) return
        val p = extra[0]
        if (cut >= 1f) { lights(p, vp, eye[1]); textures(p, c); GLES20.glUniform4f(p.u("uMat"), 0f, ground(l.x, l.z) / PX, 0f, 0f); c.paper.bind(gen); c.paper.draw() }
        // les yeux, posés sur le recto, et au verso comme si l'encre avait traversé
        val y = extra[2]; lights(y, vp, eye[1]); c.eyeTex.bind(gen, 1); GLES20.glUniform1i(y.u("uEyes"), 1); GLES20.glUniform3f(y.u("uLid"), 0.16f, 0.14f, 0.21f)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE); GLES20.glDepthMask(false)
        c.paper.eyes(gen) { i ->
            val e = l.eyes[i]; val dot = e.drawn && e.pr <= 0f; val r = min(e.rx, e.ry)
            GLES20.glUniform4f(y.u("uEyeA"), i.toFloat(), l.open, 1f, (if (dot && e.ry < 40f) 0.16f else 3.6f / e.ry).coerceIn(0.05f, 0.22f))
            if (dot) GLES20.glUniform4f(y.u("uEyeB"), 0f, 0f, 0f, 0f)
            else { val roam = max(0f, r * 0.80f - e.pr); val dx = e.px - e.x; val dy = e.py - e.y
                GLES20.glUniform4f(y.u("uEyeB"), (dx * 0.35f + l.gazeX * roam) / (e.rx * EyeArt.GLOBE), (dy * 0.35f - l.gazeY * roam) / (e.ry * EyeArt.GLOBE), e.pr * EyeArt.PUPIL / (e.rx * EyeArt.GLOBE), e.pr * EyeArt.PUPIL / (e.ry * EyeArt.GLOBE)) }
        }
        GLES20.glDepthMask(true); GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun textures(p: ToyProg, c: Cast?) { (c?.draw ?: bare).bind(gen, 1); (c?.fields ?: none).bind(gen, 2); GLES20.glUniform1i(p.u("uDraw"), 1); GLES20.glUniform1i(p.u("uField"), 2); GLES20.glUniform2f(p.u("uSheet"), sheet.w.toFloat(), sheet.h.toFloat()) }

    /** Le maillage de la créature, recalculé à chaque image : recto, verso, tranche, puis un carré par œil et par face. */
    private inner class Paper(private val p: Puppet, private val l: Life, w: Int, h: Int) {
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
        /** Le point du maillage qui porte chaque œil. */
        private var eyeAt = IntArray(0); private var seen: List<Eye>? = null
        /** [size] : sa taille sur la table, 1 comme sur la feuille ; [floor] : la hauteur de ce qui la porte, en points. */
        fun fill(size: Float, floor: Float) {
            if (seen !== l.eyes) { seen = l.eyes; eyeAt = IntArray(l.eyes.size) { p.nearest(l.eyes[it].x, l.eyes[it].y) } }
            val c = cos(l.yaw) * size; val s = sin(l.yaw) * size; val k = 1f / PX; val y0 = l.y * size + floor + 1.2f; val cn = cos(l.yaw); val sn = sin(l.yaw)
            fun put(i: Int, x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) { val o = i * 6
                v[o] = (l.x + x * c + z * s) * k; v[o + 1] = (y0 + y * size) * k; v[o + 2] = (l.z - x * s + z * c) * k; v[o + 3] = nx * cn + nz * sn; v[o + 4] = ny; v[o + 5] = nz * cn - nx * sn }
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
        /** Rend sa place au processeur graphique : une autre créature la remplace. */
        fun free(g: Int) { if (at == g) GLES20.glDeleteBuffers(3, intArrayOf(vbo, sbo, ibo), 0); at = -1 }
        fun draw() = GLES20.glDrawElements(GLES20.GL_TRIANGLES, body, GLES20.GL_UNSIGNED_SHORT, 0)
        inline fun eyes(g: Int, each: (Int) -> Unit) { bind(g); GLES20.glEnable(GLES20.GL_CULL_FACE); for (i in 0 until min(EyeArt.MOST, l.eyes.size)) { each(i); GLES20.glCullFace(GLES20.GL_BACK); quad(i * 2); if (cut >= 1f) { GLES20.glCullFace(GLES20.GL_FRONT); quad(i * 2 + 1) } }; GLES20.glCullFace(GLES20.GL_BACK); GLES20.glDisable(GLES20.GL_CULL_FACE) }
        fun quad(k: Int) = GLES20.glDrawElements(GLES20.GL_TRIANGLES, 6, GLES20.GL_UNSIGNED_SHORT, (body + k * 6) * 2)
    }

    companion object {
        /** Points de la feuille par unité du monde ; épaisseur de la créature, en points ; hauteur du bloc de papier. */
        const val PX = 450f
        private const val THICK = 8f
        private const val PAD = 0.045f
        private const val FOV = 34f
    }
}

/** Une promenade : aller jusqu'au point montré, en tournant un peu le papier pour s'éloigner ou s'approcher. */
internal class Errand {
    private var tx = 0f; private var tz = 0f; private var on = false; private var way = 0f; private var time = 0f
    val busy get() = on
    fun go(x: Float, z: Float) { tx = x; tz = z; on = true; time = 0f; way = 0f }
    fun stop(l: Life) { on = false; l.heading = 0f; l.face(turns(l, 0f)) }
    fun step(l: Life, dt: Float) {
        if (!on) return
        time += dt; val dx = tx - l.x; val dz = tz - l.z
        if (way == 0f) way = if (dx < 0f) -1f else 1f else if (dx * way < -200f) way = -way          // dépassé d'un pas : on revient
        if (abs(dx) < 70f && abs(dz) < 90f || time > 9f) { on = false; l.heading = 0f; l.face(turns(l, if (l.nose != 0 && way != l.nose.toFloat()) PI else 0f)); return }
        val tilt = kotlin.math.atan2(dz, max(abs(dx), 60f)).coerceIn(-0.85f, 0.85f)
        // un animal de profil montre son dos plutôt que de marcher à reculons
        if (l.nose != 0) { val back = way != l.nose.toFloat(); l.heading = l.nose.toFloat(); l.face(turns(l, if (back) PI + l.heading * tilt else -l.heading * tilt)) } else { l.heading = way; l.face(turns(l, -way * tilt)) }
    }
    /** Le même angle, au tour près, au plus court depuis celui où elle est. */
    private fun turns(l: Life, a: Float) = a + 2f * PI * kotlin.math.round((l.yaw - a) / (2f * PI))
    private companion object { const val PI = 3.1415927f }
}
