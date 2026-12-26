package com.goodbrainrot.app.ui.matter

import com.goodbrainrot.app.ui.Quality
import android.content.Context
import android.opengl.GLES30 as G
import android.opengl.GLSurfaceView
import android.os.SystemClock
import android.util.Log
import com.goodbrainrot.app.ui.PacedGlView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// La boîte à matières — rendu OpenGL ES 3.0.
//
// Une image : la grille avance (sur ce fil, jamais celui de l'interface), passe en textures, puis 1) la table, le sable, les
// objets ; 2) cette image sert de fond à l'eau, qui la déforme et la teinte ; 3) filets, particules, vitre de devant ;
// 4) recopie à l'écran avec un halo autour de ce qui brille. Les programmes se préparent un par image : ni l'interface ni
// une rotation n'attendent plus longtemps qu'un seul. Finesse de la grille et de l'image s'adaptent au temps mesuré.
// ===========================================================================

/** Ce que l'écran et le rendu se disent, d'un fil à l'autre. */
internal class MatterLink {
    class Touch(val finger: Int, val what: Int, val x: Float, val y: Float, val tool: Matter)
    val touches = ConcurrentLinkedQueue<Touch>()
    val orders = ConcurrentLinkedQueue<Int>()
    /** Place libre pour la boîte, en pixels de la vue. */
    @Volatile var region = floatArrayOf(0f, 0f, 1f, 1f)
    // --- du rendu vers l'écran
    @Volatile var box: MatterBox? = null
    @Volatile var ready = false
    @Volatile var failed = false
    @Volatile var undos = 0
    @Volatile var draining = false
    @Volatile var ink = 0
    @Volatile var hue = 0f
    /** Défis remplis en ce moment (un bit chacun). */
    @Volatile var met = 0
    @Volatile var metKnown = false
    /** Évènements à faire entendre : [MatterSim] BLOOM, HISS… */
    val heard = ConcurrentLinkedQueue<Int>()
    /** Matières qui coulent en ce moment (un bit chacune), pour le son continu. */
    @Volatile var flowing = 0
    /** Mesures : pas de simulation, travail du fil de rendu et intervalle entre images, en ms ; finesse. */
    @Volatile var stats = ""
    var save: ((ByteArray) -> Unit)? = null

    companion object { const val DOWN = 0; const val MOVE = 1; const val UP = 2; const val EMPTY = 1; const val UNDO = 2; const val CHEER = 3 }
}

internal class MatterGlView(ctx: Context, val renderer: MatterRenderer) : PacedGlView(ctx) {
    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 0, 0, 0)
        setPreserveEGLContextOnPause(true)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
}

private class Prog(val id: Int) {
    private val loc = HashMap<String, Int>()
    fun u(name: String): Int = loc.getOrPut(name) { G.glGetUniformLocation(id, name) }
    fun use() = G.glUseProgram(id)
    fun f(n: String, a: Float) = G.glUniform1f(u(n), a)
    fun f(n: String, a: Float, b: Float) = G.glUniform2f(u(n), a, b)
    fun f(n: String, v: FloatArray) = when (v.size) { 2 -> G.glUniform2f(u(n), v[0], v[1]); 3 -> G.glUniform3f(u(n), v[0], v[1], v[2]); else -> G.glUniformMatrix4fv(u(n), 1, false, v, 0) }
    fun t(n: String, unit: Int) = G.glUniform1i(u(n), unit)
}

/** Un filet qui coule d'un doigt, et qui finit de tomber quand le doigt se lève. */
private class Stream {
    var alive = false; var tool = Matter.SAND; var finger = -1; var x = 0f; var z = 0f; var y = 0f; var age = 0f; var cut = -1f; val col = FloatArray(3); var seed = 0f
}

internal class MatterRenderer(private val link: MatterLink, private val lowEnd: Boolean) : GLSurfaceView.Renderer {
    private val cam = MatterCam()
    private var w = 1; private var h = 1
    private var stage = 0
    private val progs = arrayOfNulls<Prog>(SOURCES.size)
    private var field: MatterField? = null
    private val meshes = MeshSet()
    @Volatile private var meshData: Array<MeshData>? = null
    @Volatile private var noise: ByteArray? = null
    private val bits = MatterBits()
    private val streams = Array(12) { Stream() }

    // --- objets GL
    private val tex = IntArray(TEX_COUNT)
    private var gridNx = 0
    private var gridVao = 0; private var gridCount = 0; private var skirtVao = 0; private var skirtCount = 0; private var glassVao = 0; private var tableVao = 0; private var stripVao = 0; private var fullVao = 0
    private var fbo = 0; private var colorRb = 0; private var depthRb = 0; private var sceneFbo = 0; private var sceneTex = 0; private var fw = 0; private var fh = 0
    private var strataSeen = -1; private var strataNx = 0
    private var hbuf: FloatBuffer? = null; private var bbuf: ByteBuffer? = null

    // --- qualité
    private var samples = 4; private var maxPx = Quality.pixels(if (lowEnd && !Quality.fine) 900_000f else 1_900_000f)
    private var simNs = 0L; private var fieldNs = 0L; private var drawNs = 0L; private var frames = 0; private var since = 0L; private var slow = 0; private var ticksDone = 0; private var settle = 0
    private var last = 0L; private var lag = 0f; private var t = 0f; private var drainSwirl = 0f; private var glint = 0f
    private var turns = 0; private var good = 0; private var fell = 0
    private var lastSave = 0L; private var check = 0
    private val fires = FloatArray(16); private val hit = FloatArray(2)
    private var regionSeen: FloatArray? = null

    init {
        link.failed = false      // (la boîte survit à l'écran ; un échec de la fois d'avant ne condamne pas ce nouvel essai)
        Thread({
            try { meshData = MatterMeshes.build(); noise = matterNoise(256) } catch (e: Throwable) { Log.e(TAG, "assets", e); link.failed = true }
        }, "matter-assets").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1; start() }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        progs.fill(null); stage = 0; gridNx = 0; strataSeen = -1; fw = 0; fbo = 0; link.ready = false; regionSeen = null
        last = 0L
    }
    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) { w = max(1, width); h = max(1, height); regionSeen = null; settle = 0 }

    override fun onDrawFrame(gl: GL10?) {
        val box = link.box
        if (stage < SOURCES.size || box == null || noise == null || meshData == null || link.failed) {
            G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0); G.glClearColor(0.62f, 0.45f, 0.66f, 1f); G.glClear(G.GL_COLOR_BUFFER_BIT)
            if (stage < SOURCES.size && !link.failed) {
                val s = SOURCES[stage]
                progs[stage] = link(s.first, s.second) ?: run { link.failed = true; null }
                stage++
            }
            return
        }
        if (tex[0] == 0 || !G.glIsTexture(tex[0])) create()
        val now = SystemClock.uptimeMillis()
        val dt = if (last == 0L) 0.016f else ((now - last) / 1000f).coerceIn(0f, 0.05f); val gap = now - last; last = now
        t += dt
        val t0 = System.nanoTime()
        val r = link.region
        if (r !== regionSeen) { cam.fit(w.toFloat(), h.toFloat(), r); regionSeen = r }
        input(box)
        lag += dt; var k = 0
        while (lag >= MatterSim.STEP && k < 3) { box.tick(); lag -= MatterSim.STEP; k++; ticksDone++ }
        if (k == 3) lag = 0f
        val t1 = System.nanoTime()
        effects(box, dt)
        // la grille change de finesse sans que le contenu change
        var f = field
        if (f == null || f.nx != box.sim.nx) { f = MatterField(box.sim.nx, box.sim.nz); field = f; gridNx = 0 }
        f.fill(box, cam.sun, if (gridNx == 0) -1 else (turns++ and 1))
        val t2 = System.nanoTime()
        upload(box, f)
        draw(box)
        val t3 = System.nanoTime()
        if (!link.ready) { link.ready = true }
        report(box)
        simNs += t1 - t0; fieldNs += t2 - t1; drawNs += t3 - t2; frames++
        if (settle < 30) { settle++; if (settle == 30) { simNs = 0; fieldNs = 0; drawNs = 0; frames = 0; since = now; ticksDone = 0 } } else if (gap < 200 && frames >= 90) measure(box, now)
    }

    // ------------------------------------------------------------------ doigts et ordres
    private fun input(box: MatterBox) {
        while (true) {
            val e = link.touches.poll() ?: break
            if (e.what == MatterLink.UP) { box.release(e.finger); continue }
            val s = box.sim
            // un jouet se prend par son corps, pas seulement par ses pieds
            var hx = e.x; var hy = e.y
            val inside = cam.pick(hx, hy, hit) { x, z -> s.sample(x, z) { s.top(it) } }
            if (e.what == MatterLink.DOWN) {
                if (!inside) continue
                val toy = toyUnder(box, e.x, e.y)
                if (toy != null) { box.press(e.finger, e.tool, toy.x, toy.z); box.drag(e.finger, toy.x, toy.z) } else box.press(e.finger, e.tool, hit[0], hit[1])
            } else box.drag(e.finger, hit[0], hit[1])
        }
        while (true) {
            when (link.orders.poll() ?: break) {
                MatterLink.EMPTY -> box.empty()
                MatterLink.UNDO -> box.undo()
                MatterLink.CHEER -> cheer()
            }
        }
    }
    private val scr = FloatArray(4)
    private fun toScreen(x: Float, y: Float, z: Float): FloatArray {
        val m = cam.vp; val q = 1f / (m[3] * x + m[7] * y + m[11] * z + m[15])
        scr[0] = (m[0] * x + m[4] * y + m[8] * z + m[12]) * q; scr[1] = (m[1] * x + m[5] * y + m[9] * z + m[13]) * q
        return scr
    }
    private fun toyUnder(box: MatterBox, x: Float, y: Float): Toy? = box.toys.firstOrNull { o ->
        val a = toScreen(o.x, o.y + 0.2f, o.z); val ax = a[0]; val ay = a[1]; val b = toScreen(o.x, o.y + 0.44f, o.z)
        val rad = max(0.05f, sqrt((b[0] - ax) * (b[0] - ax) * w * w / h / h + (b[1] - ay) * (b[1] - ay)) * 1.05f)
        val dx = (x - ax) * w / h; val dy = y - ay; dx * dx + dy * dy < rad * rad
    }

    private fun report(box: MatterBox) {
        link.undos = box.undoCount; link.draining = box.drain > 0f; link.ink = box.ink; link.hue = box.hue
        var m = 0; for (p in box.pours) if (p.on && p.toy < 0) m = m or (1 shl p.tool.ordinal); link.flowing = m
        if (++check >= 20) { check = 0; var b = 0; for (x in Wonder.entries) if (box.done(x)) b = b or (1 shl x.ordinal); link.met = b; link.metKnown = true }
        val now = SystemClock.uptimeMillis()
        if (box.dirty && box.drain == 0f && now - lastSave > 8000 && box.pours.none { it.on }) { lastSave = now; box.dirty = false; link.save?.invoke(MatterCodec.pack(box)) }
    }

    /** Toutes les 90 images : la grille, puis l'image, s'allègent si le téléphone peine. */
    private fun measure(box: MatterBox, now: Long) {
        val sim = simNs / 1e6f / max(1, ticksDone); val cpu = (simNs + fieldNs + drawNs) / 1e6f / frames; val gap = (now - since) / frames.toFloat()
        link.stats = "grid ${box.sim.nx}x${box.sim.nz} sim %.2f ms, field %.2f ms, gl %.2f ms, frame every %.1f ms, %dx%d x%d".format(sim, fieldNs / 1e6f / frames, drawNs / 1e6f / frames, gap, fw, fh, samples)
        Log.i(TAG, link.stats)
        val g = MATTER_GRIDS.indexOfFirst { it.first == box.sim.nx }
        val work = (simNs + fieldNs) / 1e6f / frames
        if (work > 8f && g > 0) { box.resize(MATTER_GRIDS[g - 1].first, MATTER_GRIDS[g - 1].second); slow = 0; good = 0; fell++ }
        // de la marge plusieurs fois de suite : on affine (de moins en moins volontiers si l'on a déjà dû revenir)
        else if (work < 3.2f && gap < 19f && g < MATTER_GRIDS.size - (if (lowEnd) 2 else 1) && ++good >= (3 shl min(fell, 4))) { good = 0; box.resize(MATTER_GRIDS[g + 1].first, MATTER_GRIDS[g + 1].second) }
        else if (gap > 21f && cpu < 40f) { if (++slow >= 3) { slow = 0; if (Quality.fine) Unit else if (samples > 2) samples = 2 else if (maxPx > 700_000f) maxPx *= 0.72f else if (g > 0) box.resize(MATTER_GRIDS[g - 1].first, MATTER_GRIDS[g - 1].second); fw = 0 } } else slow = 0
        simNs = 0; fieldNs = 0; drawNs = 0; frames = 0; ticksDone = 0; since = now
    }

    // ------------------------------------------------------------------ étincelles, gouttes, vapeur
    private fun rnd() = Random.nextFloat()
    private fun floorOf(s: MatterSim, x: Float, z: Float): Float = if (x in 0f..BOX_W && z in 0f..BOX_D) s.top(s.at(x, z)) else 0f

    private var steam = 0f
    private fun effects(box: MatterBox, dt: Float) {
        val s = box.sim
        if (box.drain > 0f) drainSwirl += (3.4f * sin(box.drain * PI.toFloat()) - drainSwirl) * 0.08f else drainSwirl *= 0.85f
        if (drainSwirl < 0.01f) drainSwirl = 0f
        steam = min(8f, steam + dt * 13f)
        box.takeEvents { k, x, z ->
            val y = floorOf(s, x, z)
            when (k) {
                MatterSim.SPLASH, MatterSim.PLOP -> if (s.water[s.at(x, z)] > 0.02f) {
                    bits.add(Bit.RING, x, y + 0.012f, z, 0f, 0f, 0f, 0.6f, 0.06f, 0.9f, 1f, 1f, 0.55f, 0f, 0.55f)
                    bits.burst(if (k == MatterSim.SPLASH) 14 else 5) { a, b, c -> bits.add(Bit.DROP, x + a * 0.05f, y, z + b * 0.05f, a * 0.7f, 1.0f + c * 1.3f, b * 0.7f, 0.9f, 0.012f + 0.014f * c, 0.55f, 0.93f, 0.97f, 0.95f, 6f) }
                } else if (k == MatterSim.PLOP) bits.burst(9) { a, b, c -> bits.add(Bit.GRAIN, x + a * 0.07f, y + 0.02f, z + b * 0.07f, a * 0.7f, 0.5f + c * 0.8f, b * 0.7f, 0.7f, 0.009f, s.cr[s.at(x, z)], s.cg[s.at(x, z)], s.cb[s.at(x, z)], 1f, 6f) }
                MatterSim.STEAM, MatterSim.HISS -> { puff(x, y + 0.03f, z, 0.13f, 0.34f); if (k == MatterSim.HISS && rnd() < 0.15f) bits.add(Bit.DROP, x, y, z, (rnd() - 0.5f) * 0.8f, 1.4f, (rnd() - 0.5f) * 0.8f, 0.6f, 0.014f, 0.7f, 0.95f, 1f, 1f, 6f) }
                MatterSim.DOUSE -> repeat(7) { puff(x + (rnd() - 0.5f) * 0.16f, y + 0.05f, z + (rnd() - 0.5f) * 0.16f, 0.12f, 0.55f) }
                MatterSim.CRACK -> bits.burst(5) { a, b, c -> bits.add(Bit.DROP, x + a * 0.05f, y + 0.02f, z + b * 0.05f, a, 0.8f + c, b, 0.7f, 0.016f + 0.012f * c, 0.88f, 0.97f, 1f, 1f, 6f) }
                MatterSim.BLOOM, MatterSim.LILY -> joy(x, y + 0.24f, z, 12, 0.7f)
                MatterSim.GLASS -> if (t - glint > 0.5f) { glint = t; joy(x, y + 0.04f, z, 7, 0.5f) }
                MatterSim.PETALS -> bits.burst(12) { a, b, c -> val p = box.plants.firstOrNull(); bits.add(Bit.PETAL, x + a * 0.05f, y + 0.18f, z + b * 0.05f, a * 0.6f, 0.7f + c * 0.7f, b * 0.6f, 2.2f, 0.026f, p?.ir ?: 1f, p?.ig ?: 0.6f, p?.ib ?: 0.7f, 1f, 0.9f, 0f, 1.6f) }
                MatterSim.HOP -> bits.burst(6) { a, b, c -> bits.add(Bit.GRAIN, x + a * 0.08f, y + 0.02f, z + b * 0.08f, a * 0.6f, 0.4f + c * 0.6f, b * 0.6f, 0.6f, 0.009f, s.cr[s.at(x, z)], s.cg[s.at(x, z)], s.cb[s.at(x, z)], 1f, 6f) }
            }
            if (link.heard.size < 24) link.heard.add(k)
        }

        // --- filets et poudres sous les doigts
        for (f in box.pours.indices) {
            val p = box.pours[f]
            var st = streams.firstOrNull { it.alive && it.finger == f && it.cut < 0f }
            val ribbon = p.on && p.toy < 0 && (p.tool == Matter.SAND || p.tool == Matter.RAINBOW || p.tool == Matter.WATER || p.tool == Matter.LAVA)
            if (st != null && (!ribbon || st.tool != p.tool)) { st.cut = 0f; st = null }
            if (ribbon && st == null) streams.firstOrNull { !it.alive }?.let { st = it; it.alive = true; it.finger = f; it.tool = p.tool; it.age = 0f; it.cut = -1f; it.seed = rnd() * 9f }
            st?.let { q ->
                q.x = p.x; q.z = p.z; q.y = floorOf(s, p.x, p.z)
                if (p.tool == Matter.RAINBOW) MatterBox.rainbow(box.hue, q.col) else { q.col[0] = MatterBox.SAND_R; q.col[1] = MatterBox.SAND_G; q.col[2] = MatterBox.SAND_B }
            }
            if (p.on && p.toy < 0) sprinkle(box, p)
        }
        for (q in streams) if (q.alive) { q.age += dt; if (q.cut >= 0f) { q.cut += dt; if (0.5f * DROP_G * q.cut * q.cut > POUR_H) q.alive = false } }

        // --- feux, nuage, lave
        for (f in box.flames) {
            val e = f.size
            if (rnd() < 0.20f * e) bits.add(Bit.SPARK, f.x + (rnd() - 0.5f) * 0.12f, f.y + 0.12f, f.z + (rnd() - 0.5f) * 0.12f, (rnd() - 0.5f) * 0.25f, 0.6f + rnd() * 0.6f, (rnd() - 0.5f) * 0.25f, 0.9f, 0.012f, 1f, 0.62f, 0.18f, 1f, -0.1f, 0f, 0.6f)
            if (rnd() < 0.05f * e) bits.add(Bit.STEAM, f.x, f.y + 0.42f, f.z, (rnd() - 0.5f) * 0.06f, 0.30f, (rnd() - 0.5f) * 0.06f, 1.6f, 0.05f, 0.62f, 0.56f, 0.66f, 0.16f, 0f, 0.09f)
        }
        if (s.anyLava) repeat(3) { val i = Random.nextInt(s.n); if (s.lava[i] > 0.01f && s.hot[i] > 0.5f) bits.add(Bit.SPARK, s.xOf(i), s.top(i), s.zOf(i), (rnd() - 0.5f) * 0.3f, 0.5f + rnd() * 0.7f, (rnd() - 0.5f) * 0.3f, 0.9f, 0.014f, 1f, 0.45f, 0.08f, 1f, 0.6f) }
        if (box.raining) repeat(3) {
            val x = box.cloudX + (rnd() - 0.5f) * 1.05f; val z = box.cloudZ + (rnd() - 0.5f) * 1.05f; val y = floorOf(s, x, z)
            bits.add(Bit.RAIN, x, CLOUD_Y - 0.1f, z, 0f, -3.4f, 0f, (CLOUD_Y - y) / 3.4f, 0.075f, 0.8f, 0.95f, 1f, 0.75f)
            if (rnd() < 0.5f) bits.add(Bit.RING, x, y + 0.01f, z, 0f, 0f, 0f, 0.5f, 0.012f, 0.9f, 1f, 1f, 0.42f, 0f, 0.15f)
        }
        bits.step(dt) { x, z -> floorOf(s, x, z) }
    }

    /** La vapeur arrive de cent colonnes à la fois : on n'en montre que quelques bouffées, sinon elle cache tout. */
    private fun puff(x: Float, y: Float, z: Float, size: Float, alpha: Float) {
        if (steam < 1f) return
        steam -= 1f
        bits.add(Bit.STEAM, x, y, z, (rnd() - 0.5f) * 0.16f, 0.38f + rnd() * 0.25f, (rnd() - 0.5f) * 0.16f, 1.5f + rnd() * 0.7f, size * (0.5f + 0.4f * rnd()), 0.97f, 0.96f, 1f, alpha, -0.05f, size * 0.9f, 0.4f)
    }
    private fun joy(x: Float, y: Float, z: Float, n: Int, speed: Float) = bits.burst(n) { a, b, c -> val q = JOY[Random.nextInt(JOY.size)]; bits.add(Bit.JOY, x + a * 0.05f, y, z + b * 0.05f, a * speed, 0.35f + c * speed, b * speed, 0.8f + 0.5f * c, 0.045f + 0.04f * c, q[0], q[1], q[2], 1f, 0.7f, 0f, 1.2f) }
    /** Un défi réussi : la boîte pétille. */
    private fun cheer() { repeat(9) { joy(0.3f + rnd() * 2.4f, 0.4f + rnd() * 0.4f, 0.3f + rnd() * 3.4f, 9, 1.1f) } }

    /** Ce qui tombe en grains, flocons ou gouttes : même quand il y a un filet, quelques éclats l'accompagnent. */
    private fun sprinkle(box: MatterBox, p: Pour) {
        val s = box.sim; val y = floorOf(s, p.x, p.z); val top = y + POUR_H; val lands = p.age > MatterBox.FALL
        when (p.tool) {
            Matter.SAND, Matter.RAINBOW -> {
                val q = streams.firstOrNull { it.alive && it.finger >= 0 && box.pours[it.finger] === p } ?: return
                if (lands) repeat(4) { val a = rnd() * 6.28f; val v = 0.25f + rnd() * 0.55f; val l = 0.75f + rnd() * 0.5f; bits.add(Bit.GRAIN, p.x + cos(a) * 0.05f, y + 0.015f, p.z + sin(a) * 0.05f, cos(a) * v, 0.25f + rnd() * 0.75f, sin(a) * v, 0.8f, 0.007f + rnd() * 0.005f, q.col[0] * l, q.col[1] * l, q.col[2] * l, 1f, 5f) }
                bits.add(Bit.GRAIN, p.x + (rnd() - 0.5f) * 0.12f, top - 0.2f - rnd() * 0.3f, p.z + (rnd() - 0.5f) * 0.12f, 0f, -1.5f, 0f, 0.8f, 0.008f, q.col[0], q.col[1], q.col[2], 1f, 9f)
            }
            Matter.WATER -> if (lands && rnd() < 0.75f) { val a = rnd() * 6.28f; val v = 0.35f + rnd() * 0.65f; bits.add(Bit.DROP, p.x + cos(a) * 0.05f, y + 0.02f, p.z + sin(a) * 0.05f, cos(a) * v, 0.7f + rnd() * 1.1f, sin(a) * v, 0.9f, 0.010f + rnd() * 0.014f, 0.50f, 0.93f, 0.95f, 0.95f, 6f) }
            Matter.LAVA -> if (lands && rnd() < 0.35f) { val a = rnd() * 6.28f; bits.add(Bit.SPARK, p.x, y + 0.03f, p.z, cos(a) * 0.6f, 0.7f + rnd(), sin(a) * 0.6f, 0.8f, 0.018f, 1f, 0.5f, 0.10f, 1f, 4f) }
            Matter.SNOW -> repeat(4) { val a = rnd() * 6.28f; val d = 0.30f * sqrt(rnd()); bits.add(Bit.FLAKE, p.x + cos(a) * d, y + 0.75f + rnd() * 0.25f, p.z + sin(a) * d, (rnd() - 0.5f) * 0.25f, -0.75f - rnd() * 0.5f, (rnd() - 0.5f) * 0.25f, 1.6f, 0.014f + rnd() * 0.018f, 1f, 1f, 1f, 0.95f, 0.02f) }
            Matter.SEEDS -> if (rnd() < 0.5f) bits.add(Bit.GRAIN, p.x + (rnd() - 0.5f) * 0.3f, top - 0.2f, p.z + (rnd() - 0.5f) * 0.3f, 0f, -1.5f, 0f, 0.9f, 0.015f, 0.62f, 0.40f, 0.22f, 1f, 9f)
            Matter.DYE -> { val c = MatterBox.INKS[p.ink]; if (rnd() < 0.18f) bits.add(Bit.DROP, p.x, top - 0.15f, p.z, 0f, -1.2f, 0f, 0.9f, 0.034f, 1f - 0.9f * c[0], 1f - 0.9f * c[1], 1f - 0.9f * c[2], 1f, 9f) }
            Matter.FROST -> repeat(3) { val a = rnd() * 6.28f; val d = 0.36f * sqrt(rnd()); if (rnd() < 0.5f) bits.add(Bit.STEAM, p.x + cos(a) * d, y + 0.16f, p.z + sin(a) * d, cos(a) * 0.25f, -0.03f, sin(a) * 0.25f, 0.9f, 0.10f, 0.80f, 0.92f, 1f, 0.13f, 0f, 0.10f); bits.add(Bit.JOY, p.x + cos(a) * d, y + 0.10f + rnd() * 0.25f, p.z + sin(a) * d, 0f, -0.10f, 0f, 0.7f, 0.024f, 0.55f, 0.80f, 1f, 0.8f) }
            Matter.FIRE -> repeat(2) { bits.add(Bit.SPARK, p.x + (rnd() - 0.5f) * 0.1f, y + 0.35f + rnd() * 0.3f, p.z + (rnd() - 0.5f) * 0.1f, (rnd() - 0.5f) * 0.2f, -0.6f, (rnd() - 0.5f) * 0.2f, 0.6f, 0.020f, 1f, 0.6f, 0.16f, 1f, 1f) }
            Matter.SPOON -> repeat(3) { val i = s.at(p.x, p.z); val a = rnd() * 6.28f; bits.add(Bit.GRAIN, p.x + cos(a) * 0.12f, y + 0.03f, p.z + sin(a) * 0.12f, cos(a) * 0.6f, 0.5f + rnd() * 0.8f, sin(a) * 0.6f, 0.8f, 0.010f, s.cr[i], s.cg[i], s.cb[i], 1f, 5f) }
            Matter.STONES -> {}
        }
    }

    // ------------------------------------------------------------------ création
    private fun create() {
        G.glGenTextures(TEX_COUNT, tex, 0)
        val n = 256; val b = ByteBuffer.allocateDirect(n * n * 4).order(ByteOrder.nativeOrder()); b.put(noise!!); b.position(0)
        G.glBindTexture(G.GL_TEXTURE_2D, tex[T_NOISE]); G.glTexImage2D(G.GL_TEXTURE_2D, 0, G.GL_RGBA8, n, n, 0, G.GL_RGBA, G.GL_UNSIGNED_BYTE, b); G.glGenerateMipmap(G.GL_TEXTURE_2D)
        param(G.GL_LINEAR_MIPMAP_LINEAR, G.GL_REPEAT)
        meshes.create(meshData!!); bits.create()
        tableVao = vao(floatArrayOf(-14f, -0.07f, -14f, 0f, 1f, 0f, 17f, -0.07f, -14f, 0f, 1f, 0f, 17f, -0.07f, 18f, 0f, 1f, 0f, -14f, -0.07f, 18f, 0f, 1f, 0f), intArrayOf(3, 3), intArrayOf(0, 1, 2, 0, 2, 3)).first
        glassVao = walls()
        val s = FloatArray(STRIP * 2 * 2); for (i in 0 until STRIP) for (k in 0..1) { s[(i * 2 + k) * 2] = k * 2f - 1f; s[(i * 2 + k) * 2 + 1] = i / (STRIP - 1f) }
        stripVao = vao(s, intArrayOf(2), null).first
        fullVao = vao(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f), intArrayOf(2), null).first
    }
    private fun param(min: Int, wrap: Int) {
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MIN_FILTER, min); G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MAG_FILTER, G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_S, wrap); G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_T, wrap)
    }

    /** Les quatre parois, chacune une dalle : 0 = devant (z), 1 = derrière, 2 = gauche (x), 3 = droite. */
    private fun walls(): Int {
        val v = ArrayList<Float>(); val e = 0.055f; val y0 = -0.06f
        fun quad(p: FloatArray, n: FloatArray) { for (i in intArrayOf(0, 1, 2, 0, 2, 3)) { v.add(p[i * 3]); v.add(p[i * 3 + 1]); v.add(p[i * 3 + 2]); n.forEach { v.add(it) } } }
        fun slab(x0: Float, z0: Float, x1: Float, z1: Float) {
            val h = BOX_H
            quad(floatArrayOf(x0, y0, z1, x1, y0, z1, x1, h, z1, x0, h, z1), floatArrayOf(0f, 0f, 1f)); quad(floatArrayOf(x0, y0, z0, x1, y0, z0, x1, h, z0, x0, h, z0), floatArrayOf(0f, 0f, -1f))
            quad(floatArrayOf(x0, y0, z0, x0, y0, z1, x0, h, z1, x0, h, z0), floatArrayOf(-1f, 0f, 0f)); quad(floatArrayOf(x1, y0, z0, x1, y0, z1, x1, h, z1, x1, h, z0), floatArrayOf(1f, 0f, 0f))
            quad(floatArrayOf(x0, h, z0, x1, h, z0, x1, h, z1, x0, h, z1), floatArrayOf(0f, 1f, 0f))
        }
        val g = 0.004f
        slab(-e - g, BOX_D + g, BOX_W + e + g, BOX_D + e + g); slab(-e - g, -e - g, BOX_W + e + g, -g); slab(-e - g, -g, -g, BOX_D + g); slab(BOX_W + g, -g, BOX_W + e + g, BOX_D + g)
        return vao(v.toFloatArray(), intArrayOf(3, 3), null).first
    }

    /** Un maillage fixe ; [sizes] : nombre de valeurs de chaque attribut. Renvoie l'objet et son nombre d'indices. */
    private fun vao(v: FloatArray, sizes: IntArray, ix: IntArray?): Pair<Int, Int> {
        val id = IntArray(3); G.glGenVertexArrays(1, id, 0); G.glBindVertexArray(id[0]); G.glGenBuffers(2, id, 1)
        val fb = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); fb.put(v); fb.position(0)
        G.glBindBuffer(G.GL_ARRAY_BUFFER, id[1]); G.glBufferData(G.GL_ARRAY_BUFFER, v.size * 4, fb, G.GL_STATIC_DRAW)
        val stride = sizes.sum() * 4; var o = 0
        for (k in sizes.indices) { G.glEnableVertexAttribArray(k); G.glVertexAttribPointer(k, sizes[k], G.GL_FLOAT, false, stride, o); o += sizes[k] * 4 }
        if (ix != null) { val ib = ByteBuffer.allocateDirect(ix.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer(); ib.put(ix); ib.position(0); G.glBindBuffer(G.GL_ELEMENT_ARRAY_BUFFER, id[2]); G.glBufferData(G.GL_ELEMENT_ARRAY_BUFFER, ix.size * 4, ib, G.GL_STATIC_DRAW) }
        G.glBindVertexArray(0)
        return id[0] to (ix?.size ?: 0)
    }

    private fun grid(s: MatterSim) {
        val nx = s.nx; val nz = s.nz
        if (gridVao != 0 && G.glIsVertexArray(gridVao)) G.glDeleteVertexArrays(2, intArrayOf(gridVao, skirtVao), 0)
        val v = FloatArray((nx + 1) * (nz + 1) * 2); var o = 0
        for (k in 0..nz) for (i in 0..nx) { v[o++] = i / nx.toFloat(); v[o++] = k / nz.toFloat() }
        val ix = IntArray(nx * nz * 6); o = 0
        for (k in 0 until nz) for (i in 0 until nx) { val a = k * (nx + 1) + i; val b = a + nx + 1; ix[o++] = a; ix[o++] = b; ix[o++] = a + 1; ix[o++] = a + 1; ix[o++] = b; ix[o++] = b + 1 }
        vao(v, intArrayOf(2), ix).let { gridVao = it.first; gridCount = it.second }
        // la tranche : un ruban par paroi, x, z, place dans les couches, bas ou haut, normale
        val r = ArrayList<Float>(); val ri = ArrayList<Int>()
        for (side in 0..3) {
            val n = if (side < 2) nx else nz; val first = r.size / 6; val base = intArrayOf(0, nx, 2 * nx, 2 * nx + nz)[side]
            for (i in 0..n) for (t in 0..1) {
                val a = i / n.toFloat()
                r.add(if (side == 2) 0f else if (side == 3) BOX_W else a * BOX_W); r.add(if (side == 0) BOX_D else if (side == 1) 0f else a * BOX_D)
                r.add((base + (a * n).coerceIn(0.5f, n - 0.5f)) / s.rim); r.add(t.toFloat())
                r.add(if (side == 2) -1f else if (side == 3) 1f else 0f); r.add(if (side == 0) 1f else if (side == 1) -1f else 0f)
            }
            for (i in 0 until n) { val a = first + i * 2; ri.add(a); ri.add(a + 2); ri.add(a + 1); ri.add(a + 1); ri.add(a + 2); ri.add(a + 3) }
        }
        vao(r.toFloatArray(), intArrayOf(4, 2), ri.toIntArray()).let { skirtVao = it.first; skirtCount = it.second }
        for (k in intArrayOf(T_H, T_L)) { G.glBindTexture(G.GL_TEXTURE_2D, tex[k]); G.glTexImage2D(G.GL_TEXTURE_2D, 0, G.GL_RGBA16F, nx, nz, 0, G.GL_RGBA, G.GL_FLOAT, null); param(G.GL_LINEAR, G.GL_CLAMP_TO_EDGE) }
        for (k in intArrayOf(T_C, T_D, T_S, T_M)) { G.glBindTexture(G.GL_TEXTURE_2D, tex[k]); G.glTexImage2D(G.GL_TEXTURE_2D, 0, G.GL_RGBA8, nx, nz, 0, G.GL_RGBA, G.GL_UNSIGNED_BYTE, null); param(G.GL_LINEAR, G.GL_CLAMP_TO_EDGE) }
        G.glBindTexture(G.GL_TEXTURE_2D, tex[T_Y]); G.glTexImage2D(G.GL_TEXTURE_2D, 0, G.GL_RGBA8, s.rim, MatterSim.LEVELS, 0, G.GL_RGBA, G.GL_UNSIGNED_BYTE, null); param(G.GL_LINEAR, G.GL_CLAMP_TO_EDGE)
        hbuf = ByteBuffer.allocateDirect(s.n * 16).order(ByteOrder.nativeOrder()).asFloatBuffer(); bbuf = ByteBuffer.allocateDirect(max(s.n * 4, s.strata.size)).order(ByteOrder.nativeOrder())
        gridNx = nx; strataSeen = -1
    }

    private fun upload(box: MatterBox, f: MatterField) {
        val s = box.sim
        if (gridNx != s.nx) grid(s)
        val fb = hbuf!!; val bb = bbuf!!
        fun floats(k: Int, a: FloatArray) { fb.position(0); fb.put(a); fb.position(0); G.glBindTexture(G.GL_TEXTURE_2D, tex[k]); G.glTexSubImage2D(G.GL_TEXTURE_2D, 0, 0, 0, s.nx, s.nz, G.GL_RGBA, G.GL_FLOAT, fb) }
        fun bytes(k: Int, a: ByteArray, x: Int = s.nx, z: Int = s.nz) { bb.position(0); bb.put(a); bb.position(0); G.glBindTexture(G.GL_TEXTURE_2D, tex[k]); G.glTexSubImage2D(G.GL_TEXTURE_2D, 0, 0, 0, x, z, G.GL_RGBA, G.GL_UNSIGNED_BYTE, bb) }
        G.glActiveTexture(G.GL_TEXTURE0)
        floats(T_H, f.h); floats(T_L, f.l)
        if (f.part != 1) { bytes(T_C, f.c); bytes(T_D, f.d); bytes(T_M, f.m) }
        if (f.part != 0) bytes(T_S, f.s)
        if (strataSeen != s.strataVersion) { strataSeen = s.strataVersion; bytes(T_Y, s.strata, s.rim, MatterSim.LEVELS) }
    }

    /** L'image de travail : multi-échantillons, plafonnée en pixels ; et sa copie, que l'eau déforme. */
    private fun target() {
        val k = min(1f, sqrt(maxPx / (w.toFloat() * h))); val nw = max(1, (w * k).toInt()); val nh = max(1, (h * k).toInt())
        if (nw == fw && nh == fh) return
        if (fbo != 0 && G.glIsFramebuffer(fbo)) { G.glDeleteFramebuffers(2, intArrayOf(fbo, sceneFbo), 0); G.glDeleteRenderbuffers(2, intArrayOf(colorRb, depthRb), 0); G.glDeleteTextures(1, intArrayOf(sceneTex), 0) }
        fw = nw; fh = nh
        val id = IntArray(2)
        val most = IntArray(1); G.glGetIntegerv(G.GL_MAX_SAMPLES, most, 0); val sm = min(samples, most[0])
        G.glGenRenderbuffers(2, id, 0); colorRb = id[0]; depthRb = id[1]
        G.glBindRenderbuffer(G.GL_RENDERBUFFER, colorRb); G.glRenderbufferStorageMultisample(G.GL_RENDERBUFFER, sm, G.GL_RGBA8, fw, fh)
        G.glBindRenderbuffer(G.GL_RENDERBUFFER, depthRb); G.glRenderbufferStorageMultisample(G.GL_RENDERBUFFER, sm, G.GL_DEPTH_COMPONENT24, fw, fh)
        G.glGenFramebuffers(2, id, 0); fbo = id[0]; sceneFbo = id[1]
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, fbo)
        G.glFramebufferRenderbuffer(G.GL_FRAMEBUFFER, G.GL_COLOR_ATTACHMENT0, G.GL_RENDERBUFFER, colorRb); G.glFramebufferRenderbuffer(G.GL_FRAMEBUFFER, G.GL_DEPTH_ATTACHMENT, G.GL_RENDERBUFFER, depthRb)
        val a = G.glCheckFramebufferStatus(G.GL_FRAMEBUFFER)
        G.glGenTextures(1, id, 0); sceneTex = id[0]; G.glActiveTexture(G.GL_TEXTURE0); G.glBindTexture(G.GL_TEXTURE_2D, sceneTex)
        G.glTexStorage2D(G.GL_TEXTURE_2D, 6, G.GL_RGBA8, fw, fh); param(G.GL_LINEAR_MIPMAP_LINEAR, G.GL_CLAMP_TO_EDGE)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, sceneFbo); G.glFramebufferTexture2D(G.GL_FRAMEBUFFER, G.GL_COLOR_ATTACHMENT0, G.GL_TEXTURE_2D, sceneTex, 0)
        val b = G.glCheckFramebufferStatus(G.GL_FRAMEBUFFER)
        if (a != G.GL_FRAMEBUFFER_COMPLETE || b != G.GL_FRAMEBUFFER_COMPLETE) { Log.e(TAG, "framebuffer $a $b"); link.failed = true }
    }
    private fun resolve() {
        G.glBindFramebuffer(G.GL_READ_FRAMEBUFFER, fbo); G.glBindFramebuffer(G.GL_DRAW_FRAMEBUFFER, sceneFbo)
        G.glBlitFramebuffer(0, 0, fw, fh, 0, 0, fw, fh, G.GL_COLOR_BUFFER_BIT, G.GL_NEAREST)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, fbo)
    }

    // ------------------------------------------------------------------ dessin
    private fun common(i: Int): Prog = progs[i]!!.also { p ->
        p.use(); p.f("uVP", cam.vp); p.f("uEye", cam.eye); p.f("uSun", cam.sun); p.f("uSunR", cam.sunR); p.f("uSunU", cam.sunU); p.f("uT", t); G.glUniform4fv(p.u("uFire"), 4, fires, 0)
        p.t("uH", T_H); p.t("uL", T_L); p.t("uC", T_C); p.t("uD", T_D); p.t("uS", T_S); p.t("uM", T_M); p.t("uN", T_NOISE); p.t("uY", T_Y); p.t("uScene", UNIT_SCENE)
        p.f("uTx", 1f / gridNx, 1f / field!!.nz); p.f("uDx", BOX_W / gridNx); p.f("uRes", fw.toFloat(), fh.toFloat()); p.f("uRight", cam.right); p.f("uUp", cam.up)
    }

    private fun draw(box: MatterBox) {
        target(); if (link.failed) return
        val s = box.sim
        fires.fill(0f)
        for ((i, f) in box.flames.sortedByDescending { it.size }.take(4).withIndex()) { fires[i * 4] = f.x; fires[i * 4 + 1] = f.y + 0.20f; fires[i * 4 + 2] = f.z; fires[i * 4 + 3] = f.size * (0.85f + 0.10f * sin(t * 11f + i * 2f) + 0.06f * sin(t * 23f + i)) }
        for (k in 0 until TEX_COUNT) { G.glActiveTexture(G.GL_TEXTURE0 + k); G.glBindTexture(G.GL_TEXTURE_2D, tex[k]) }
        G.glActiveTexture(G.GL_TEXTURE0 + UNIT_SCENE); G.glBindTexture(G.GL_TEXTURE_2D, sceneTex)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, fbo); G.glViewport(0, 0, fw, fh)
        G.glEnable(G.GL_DEPTH_TEST); G.glDepthFunc(G.GL_LEQUAL); G.glDepthMask(true); G.glDisable(G.GL_BLEND); G.glDisable(G.GL_CULL_FACE)
        G.glClearColor(0.2f, 0.14f, 0.3f, 1f); G.glClear(G.GL_COLOR_BUFFER_BIT or G.GL_DEPTH_BUFFER_BIT)

        // --- 1. ce qui est opaque
        common(P_TABLE).f("uAway", cam.away); G.glBindVertexArray(tableVao); G.glDrawElements(G.GL_TRIANGLES, 6, G.GL_UNSIGNED_INT, 0)
        common(P_SKIRT).f("uWet", 0f); G.glBindVertexArray(skirtVao); G.glDrawElements(G.GL_TRIANGLES, skirtCount, G.GL_UNSIGNED_INT, 0)
        common(P_GROUND).f("uSwirl", drainSwirl); G.glBindVertexArray(gridVao); G.glDrawElements(G.GL_TRIANGLES, gridCount, G.GL_UNSIGNED_INT, 0)
        things(box)
        G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_ALPHA)
        val front = if (cam.away[1] < 0f) 0 else 3
        G.glDepthMask(false); common(P_GLASS); G.glBindVertexArray(glassVao); for (k in 0..3) if (k != front) G.glDrawArrays(G.GL_TRIANGLES, k * 30, 30); G.glDepthMask(true)

        // --- 2. l'eau, sur une copie de tout cela
        resolve()
        if (s.anyWater || s.anySnow) {
            common(P_WATER); G.glBindVertexArray(gridVao); G.glDrawElements(G.GL_TRIANGLES, gridCount, G.GL_UNSIGNED_INT, 0)
            common(P_SKIRT_WATER).f("uWet", 1f); G.glBindVertexArray(skirtVao); G.glDrawElements(G.GL_TRIANGLES, skirtCount, G.GL_UNSIGNED_INT, 0)
        }

        // --- 3. filets, particules, vitre de devant
        G.glDepthMask(false)
        for (q in streams) if (q.alive) ribbon(q)
        for (f in box.flames) flame(f)
        cloud(box)
        bits.gather()
        common(P_BIT); bits.draw()
        common(P_GLASS); G.glBindVertexArray(glassVao); G.glDrawArrays(G.GL_TRIANGLES, front * 30, 30)
        G.glDepthMask(true); G.glDisable(G.GL_BLEND); G.glDisable(G.GL_DEPTH_TEST)

        // --- 4. à l'écran
        resolve()
        G.glInvalidateFramebuffer(G.GL_FRAMEBUFFER, 2, intArrayOf(G.GL_COLOR_ATTACHMENT0, G.GL_DEPTH_ATTACHMENT), 0)
        G.glActiveTexture(G.GL_TEXTURE0 + UNIT_SCENE); G.glGenerateMipmap(G.GL_TEXTURE_2D)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0); G.glViewport(0, 0, w, h)
        progs[P_POST]!!.run { use(); t("uScene", UNIT_SCENE); f("uRes", fw.toFloat(), fh.toFloat()); f("uGlow", 1f) }
        G.glBindVertexArray(fullVao); G.glDrawArrays(G.GL_TRIANGLES, 0, 3); G.glBindVertexArray(0)
    }

    private fun ribbon(q: Stream) {
        // la tête tombe, puis la queue quand le doigt se lève
        val top = q.y + POUR_H; val lo = max(q.y, top - 0.12f - 0.5f * DROP_G * q.age * q.age); val hi = if (q.cut >= 0f) top - 0.5f * DROP_G * q.cut * q.cut else top
        if (hi - lo < 0.02f) return
        val p = common(P_STREAM)
        val kind = when (q.tool) { Matter.WATER -> 0f; Matter.LAVA -> 2f; else -> 1f }
        val grow = min(1f, 0.35f + q.age * 5f)
        G.glUniform4f(p.u("uA"), q.x, q.z, lo, hi)
        G.glUniform4f(p.u("uB"), (if (kind == 0f) 0.082f else if (kind == 1f) 0.066f else 0.074f) * grow, (if (kind == 0f) 0.135f else 0.125f) * grow, if (lo <= q.y + 0.001f) (if (kind == 0f) 0.9f else 0.7f) else 0f, q.seed)
        p.f("uKind", kind); p.f("uCol", q.col); p.f("uFade", 1f)
        G.glBindVertexArray(stripVao); G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, STRIP * 2)
    }

    private fun flame(f: Flame) {
        val e = f.size * (0.94f + 0.06f * sin(t * 9f + f.x * 9f))
        bits.quad(Bit.GLOW, f.x, f.y + 0.14f, f.z, 0.52f * e, 1f, 0.45f, 0.12f, 0.42f, 0f)
        for (k in 0..2) { val a = k * 2.1f + f.x * 7f; val d = if (k == 0) 0f else 0.045f; bits.quad(Bit.FLAME, f.x + cos(a) * d, f.y + 0.022f, f.z + sin(a) * d, (if (k == 0) 0.235f else 0.155f) * e, 1f, 1f, 1f, 1f, (f.x * 3.7f + f.z * 1.9f + k * 0.37f) % 1f) }
    }

    private fun cloud(box: MatterBox) {
        val c = box.cloud; if (c < 0.02f) return
        val dark = if (box.raining) 0.90f else 1f
        for (k in PUFFS.indices) { val p = PUFFS[k]; val b = 0.02f * sin(t * 0.9f + k * 1.7f)
            bits.quad(Bit.PUFF, box.cloudX + p[0] * c, CLOUD_Y + p[1] * c + b, box.cloudZ + p[2] * c, p[3] * c, dark, dark, min(1f, dark + 0.06f), min(1f, c * 1.6f) * 0.86f, k * 0.17f) }
    }

    // --- objets en série
    private val inst = FloatArray(16 * 220); private var instN = 0
    private fun put(x: Float, y: Float, z: Float, yaw: Float, sx: Float, sy: Float, open: Float, plant: Float, r: Float, g: Float, b: Float, cap: Float, tx: Float, tz: Float, gloss: Float, thin: Float) {
        if (instN >= 220) return
        val o = instN++ * 16
        inst[o] = x; inst[o + 1] = y; inst[o + 2] = z; inst[o + 3] = yaw; inst[o + 4] = sx; inst[o + 5] = sy; inst[o + 6] = open; inst[o + 7] = plant
        inst[o + 8] = r; inst[o + 9] = g; inst[o + 10] = b; inst[o + 11] = cap; inst[o + 12] = tx; inst[o + 13] = tz; inst[o + 14] = gloss; inst[o + 15] = thin
    }
    private fun things(box: MatterBox) {
        val s = box.sim
        common(P_THING); instN = 0; meshes.begin()
        fun batch(mesh: Int, fill: () -> Unit) { val from = instN; fill(); meshes.note(mesh, from, instN - from) }
        for (o in box.toys) batch(o.kind) { val q = 1f - 0.16f * o.squash; put(o.x, o.y - 0.006f, o.z, o.yaw + faceTurn(), 1.06f / sqrt(q), 1.06f * q, 1f, 0f, 1f, 1f, 1f, o.cap, o.tiltX, o.tiltZ, 1f, 0f) }
        for (k in 0..4) batch(MatterMeshes.FLOWER + k) {
            for (p in box.plants) if (p.kind == k && p.grow > 0.02f) {
                val g = p.grow; val e = g * g * (3f - 2f * g); val open = ((g - 0.55f) / 0.45f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) } * (1f - 0.92f * p.sleep)
                // éclosion : un petit rebond
                val b = if (g > 0.9f && g < 1f) 1f + 0.10f * sin((g - 0.9f) * 31.4f) else 1f
                put(p.x, p.y - 0.008f, p.z, p.turn, p.size * (0.10f + 1.12f * e) * b * (1f - 0.45f * p.sleep), p.size * (0.08f + 1.18f * e) * b * (1f - 0.55f * p.sleep), open, 1f, p.ir, p.ig, p.ib, p.sleep * 0.8f, 0f, 0f, 0.22f, 1f)
            }
        }
        batch(MatterMeshes.SEED) { for (p in box.plants) if (p.grow < 0.16f) put(p.x, p.y - 0.002f, p.z, p.turn, 1f, 1f, 1f, 0f, 1f, 1f, 1f, 0f, 0.2f, 0.3f, 0.5f, 0f) }
        batch(MatterMeshes.PEBBLE) {
            for (p in box.pebbles) { val c = STONE_TONES[(p.tone * STONE_TONES.size).toInt().coerceIn(0, STONE_TONES.size - 1)]; val f = 1f - p.fall; val i = s.at(p.x, p.z)
                put(p.x, (if (p.fall < 1f) s.ground(i) - p.r * 0.1f else p.y) + f * (2f - f) * POUR_H, p.z, p.turn, p.r * 1.12f, p.r * 1.12f, 1f, 0f, c[0], c[1], c[2], if (s.snow[i] > 0.01f) min(1f, s.snow[i] * 20f) else 0f, 0f, 0f, 0.55f, 0f) }
        }
        batch(MatterMeshes.CAMP) { for (f in box.flames) if (f.size > 0.02f) { val e = min(1f, f.size * 1.5f); put(f.x, f.y - 0.004f, f.z, f.x * 9f, e * 1.05f, e * 1.05f, 1f, 0f, 1f, 1f, 1f, 0f, 0f, 0f, 0.2f, 0f) } }
        meshes.draw(inst, instN)
    }
    /** Les jouets regardent vers nous, quel que soit le côté d'où l'on voit la boîte. */
    private fun faceTurn() = if (cam.away[1] < 0f) 0f else PI.toFloat() / 2f

    /** Tous les modèles dans deux tampons ; un appel de dessin par modèle présent. */
    private class MeshSet {
        private var vao = 0; private var ivbo = 0
        private val first = IntArray(MatterMeshes.COUNT); private val count = IntArray(MatterMeshes.COUNT)
        private val nm = IntArray(16); private val nf = IntArray(16); private val nc = IntArray(16); private var n = 0
        private val fb = ByteBuffer.allocateDirect(220 * 64).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fun create(d: Array<MeshData>) {
            val vb = ByteBuffer.allocateDirect(d.sumOf { it.v.size } * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); val ib = ByteBuffer.allocateDirect(d.sumOf { it.ix.size } * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
            var base = 0; var o = 0
            for ((k, m) in d.withIndex()) { vb.put(m.v); first[k] = o; count[k] = m.ix.size; for (i in m.ix) ib.put(base + (i.toInt() and 0xFFFF)); base += m.v.size / MESH_STRIDE; o += m.ix.size }
            vb.position(0); ib.position(0)
            val id = IntArray(4); G.glGenVertexArrays(1, id, 0); G.glGenBuffers(3, id, 1); vao = id[0]; ivbo = id[3]
            G.glBindVertexArray(vao); G.glBindBuffer(G.GL_ARRAY_BUFFER, id[1]); G.glBufferData(G.GL_ARRAY_BUFFER, vb.capacity() * 4, vb, G.GL_STATIC_DRAW)
            var off = 0; for ((k, c) in intArrayOf(3, 3, 3, 4).withIndex()) { G.glEnableVertexAttribArray(k); G.glVertexAttribPointer(k, c, G.GL_FLOAT, false, MESH_STRIDE * 4, off); off += c * 4 }
            G.glBindBuffer(G.GL_ELEMENT_ARRAY_BUFFER, id[2]); G.glBufferData(G.GL_ELEMENT_ARRAY_BUFFER, ib.capacity() * 4, ib, G.GL_STATIC_DRAW)
            G.glBindBuffer(G.GL_ARRAY_BUFFER, ivbo); G.glBufferData(G.GL_ARRAY_BUFFER, 220 * 64, null, G.GL_DYNAMIC_DRAW)
            for (k in 4..7) { G.glEnableVertexAttribArray(k); G.glVertexAttribDivisor(k, 1) }
            G.glBindVertexArray(0)
        }
        fun begin() { n = 0 }
        fun note(mesh: Int, from: Int, c: Int) { if (c > 0 && n < 16) { nm[n] = mesh; nf[n] = from; nc[n] = c; n++ } }
        fun draw(a: FloatArray, total: Int) {
            if (n == 0) return
            fb.position(0); fb.put(a, 0, total * 16); fb.position(0)
            G.glBindVertexArray(vao); G.glBindBuffer(G.GL_ARRAY_BUFFER, ivbo); G.glBufferData(G.GL_ARRAY_BUFFER, 220 * 64, null, G.GL_DYNAMIC_DRAW); G.glBufferSubData(G.GL_ARRAY_BUFFER, 0, total * 64, fb)
            for (k in 0 until n) {
                for (q in 0..3) G.glVertexAttribPointer(4 + q, 4, G.GL_FLOAT, false, 64, nf[k] * 64 + q * 16)
                G.glDrawElementsInstanced(G.GL_TRIANGLES, count[nm[k]], G.GL_UNSIGNED_INT, first[nm[k]] * 4, nc[k])
            }
            G.glBindVertexArray(0)
        }
    }

    // ------------------------------------------------------------------ programmes
    private fun shader(type: Int, src: String): Int {
        val s = G.glCreateShader(type); G.glShaderSource(s, src); G.glCompileShader(s)
        val ok = IntArray(1); G.glGetShaderiv(s, G.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) { Log.e(TAG, "shader: " + G.glGetShaderInfoLog(s)); G.glDeleteShader(s); return 0 }
        return s
    }
    private fun link(vs: String, fs: String): Prog? {
        val v = shader(G.GL_VERTEX_SHADER, vs); val f = shader(G.GL_FRAGMENT_SHADER, fs); if (v == 0 || f == 0) return null
        val p = G.glCreateProgram(); G.glAttachShader(p, v); G.glAttachShader(p, f); G.glLinkProgram(p); G.glDeleteShader(v); G.glDeleteShader(f)
        val ok = IntArray(1); G.glGetProgramiv(p, G.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) { Log.e(TAG, "link: " + G.glGetProgramInfoLog(p)); return null }
        return Prog(p)
    }

    companion object {
        const val TAG = "Matter"
        /** Hauteur d'où la matière tombe, au-dessus de ce qu'elle touche. */
        const val POUR_H = 1.05f
        private const val DROP_G = 42f
        private const val CLOUD_Y = 1.42f
        private const val STRIP = 40
        private const val T_H = 0; private const val T_L = 1; private const val T_C = 2; private const val T_D = 3; private const val T_S = 4; private const val T_M = 5; private const val T_NOISE = 6; private const val T_Y = 7
        private const val TEX_COUNT = 8; private const val UNIT_SCENE = 8
        private const val P_TABLE = 0; private const val P_GROUND = 1; private const val P_SKIRT = 2; private const val P_THING = 3; private const val P_WATER = 4; private const val P_SKIRT_WATER = 5; private const val P_STREAM = 6; private const val P_BIT = 7; private const val P_GLASS = 8; private const val P_POST = 9
        private val SOURCES = MatterShaders.run {
            listOf(GLASS_VS to TABLE_FS, GROUND_VS to GROUND_FS, SKIRT_VS to SKIRT_FS, THING_VS to THING_FS, WATER_VS to WATER_FS, SKIRT_VS to SKIRT_WATER_FS, STREAM_VS to STREAM_FS, BIT_VS to BIT_FS, GLASS_VS to GLASS_FS, FULL_VS to POST_FS)
        }
        private val JOY = arrayOf(floatArrayOf(1f, 0.85f, 0.35f), floatArrayOf(1f, 0.55f, 0.75f), floatArrayOf(0.5f, 0.85f, 1f), floatArrayOf(0.8f, 0.65f, 1f))
        private val PUFFS = arrayOf(floatArrayOf(0f, 0f, 0f, 0.36f), floatArrayOf(-0.34f, -0.03f, 0.06f, 0.27f), floatArrayOf(0.34f, -0.04f, 0.04f, 0.28f), floatArrayOf(-0.15f, 0.13f, -0.10f, 0.28f), floatArrayOf(0.18f, 0.12f, -0.12f, 0.26f), floatArrayOf(0.05f, -0.06f, 0.32f, 0.27f), floatArrayOf(-0.05f, -0.03f, -0.34f, 0.26f), floatArrayOf(-0.52f, -0.08f, -0.03f, 0.17f), floatArrayOf(0.53f, -0.09f, 0.08f, 0.17f))
        private val STONE_TONES = arrayOf(floatArrayOf(0.62f, 0.60f, 0.70f), floatArrayOf(0.80f, 0.72f, 0.66f), floatArrayOf(0.52f, 0.62f, 0.72f), floatArrayOf(0.88f, 0.86f, 0.88f), floatArrayOf(0.70f, 0.55f, 0.58f))
    }
}
