package com.goodbrainrot.app.ui.boa

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import com.goodbrainrot.app.ui.Quality
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min

// ===========================================================================
// « Boa glouton » — le moteur ([BoaEngine]) dans une vue Android : l'horloge, le doigt, et la qualité qui suit ce que l'appareil sait
// faire. La partie avance sur le fil de rendu ; l'écran lit [heard] et les compteurs.
// ===========================================================================
internal class BoaGlView(ctx: Context, renderer: BoaRenderer) : PacedGlView(ctx) {
    init { setEGLContextClientVersion(3); setEGLConfigChooser(8, 8, 8, 8, 0, 0); setPreserveEGLContextOnPause(true); setRenderer(renderer); renderMode = RENDERMODE_CONTINUOUSLY }
}

internal class BoaRenderer(ctx: Context, private val mode: BoaMode) : GLSurfaceView.Renderer {
    class Heard(val ev: BoaSim.Ev, val run: Int, val n: Int)
    @Volatile var failed = false; private set
    @Volatile var shown = false; private set
    /** Direction du doigt sur le sol, et s'il en donne une. */
    @Volatile var aim = 0f
    @Volatile var led = false
    /** Démonstration : le boa se promène et mange tout seul. */
    @Volatile var demo = true
    val heard = ConcurrentLinkedQueue<Heard>(); private val jobs = ConcurrentLinkedQueue<() -> Unit>()
    // ce que l'écran affiche
    @Volatile var score = 0; private set
    @Volatile var mult = 1; private set
    @Volatile var chain = 0f; private set
    @Volatile var run = 0; private set
    /** À quelle allure il glisse : 0 à l'arrêt, en l'air ou noué, 1 en pleine course. */
    @Volatile var glide = 0f; private set
    private var sim: BoaSim? = null; private var stage: BoaStage? = null; private var engine: BoaEngine? = null; private val prefs = ctx.getSharedPreferences("boa_gl", Context.MODE_PRIVATE)
    private var lastNs = 0L; private var frame = 0; private var slow = 0; private var quick = 0; private var ups = 0; private var veil = 1f; private var cost = 0f; private var w = 1; private var h = 1; private var made = false

    /** Une nouvelle partie. */
    fun start(demo: Boolean) { val n = ++run; heard.clear(); this.demo = demo; led = false; jobs.add { if (n == run) fresh() } }
    private fun fresh() { trip = 0; enter(scene ?: return, null) }
    /** Dans le jardin [sc] : une partie toute neuve, ou la suite de [from], qui sort du portail. */
    private fun enter(sc: BoaScene, from: BoaSim?) {
        engine?.place(sc); val s = BoaSim(sc.garden, mode, (System.nanoTime() and 0xFFFFF).toInt(), from); val st = stage ?: BoaStage(s, sc).also { stage = it }; val mine = run
        s.heard = { e, x, z -> st.show(e, x, z); if (e == BoaSim.Ev.GATE) ahead(trip + 1); if (!demo) heard.add(Heard(e, mine, if (e == BoaSim.Ev.BITE) s.mult else s.score)) }; st.scene = sc; st.sim = s; st.reset(); sim = s; veil = 1f; shut = false
    }
    /** Combien de portails franchis ; le jardin d'après, planté d'avance dès que le portail s'ouvre ; [shut] : l'écran se voile. */
    private var trip = 0; @Volatile private var next: BoaScene? = null; @Volatile private var sowing = -1; private var shut = false
    private fun ahead(n: Int) { val p = BoaPlace.ALL[n % BoaPlace.ALL.size]; if (next?.place === p || p === BoaPlace.SAND || sowing == n % BoaPlace.ALL.size) return; sowing = n % BoaPlace.ALL.size; val k = sowing
        Thread({ try { val s = BoaScene(p).warm(); if (sowing == k) next = s } catch (e: Throwable) { Log.e(TAG, "garden", e); failed = true }; if (sowing == k) sowing = -1 }, "boa-garden").apply { priority = Thread.NORM_PRIORITY - 1; start() } }
    /** Il a franchi le portail : l'écran se voile, puis s'ouvre sur le jardin suivant. */
    private fun travel(s: BoaSim, dt: Float) {
        if (!shut) { veil = max(0f, veil - dt * 2.0f); if (s.gone) shut = true; return }; veil = min(1f, veil + dt * 3.4f); if (veil < 1f) return
        val p = BoaPlace.ALL[(trip + 1) % BoaPlace.ALL.size]; val sc = if (p === BoaPlace.SAND) scene else next?.takeIf { it.place === p }; if (sc == null) { ahead(trip + 1); return }; trip++; enter(sc, s)
    }

    override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) { failed = false; shown = false; lastNs = 0L; engine = null; made = false }
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { this.w = max(1, w); this.h = max(1, h); if (made && !failed) try { engine?.resize(w, h) } catch (e: Throwable) { Log.e(TAG, "targets", e); failed = true } }
    override fun onDrawFrame(gl: GL10?) {
        val now = FramePacer.glTime(); val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0f, 0.05f); lastNs = now
        if (failed) { dusk(); return }
        try {
            // le jardin se plante hors du fil de rendu ; le moteur attend qu'il soit prêt
            val sc = scene; if (sc == null) { dusk(); return }
            val e = engine ?: BoaEngine(sc) { Log.i(TAG, it) }.also { it.create(Quality.tier(prefs.getInt("tier", 2))); it.resize(w, h); engine = it; made = true }
            if (e.load()) { dusk(); return }; if (sim == null) fresh(); while (true) (jobs.poll() ?: break)()
            val s = sim!!; val st = stage!!; if (!shown && !e.heroReady(st.hero.m)) { dusk(); return }
            val sample = shown && ++frame % 20 == 0; var t0 = 0L; if (sample) { GLES30.glFinish(); t0 = System.nanoTime() }
            if (demo) { s.pilot(); if (s.over && s.knot > 2.5f) fresh() } else { s.led = led; if (led) s.aim = aim }
            if (veil < 1f || !shut) { s.step(dt); st.step(dt) }; glide = if (demo || s.over || s.air > 0.3f) 0f else (s.speed / mode.most).coerceIn(0f, 1f); score = s.score; mult = s.mult; chain = if (s.mult > 1) (s.chain / mode.chain).coerceIn(0f, 1f) else 0f; travel(s, dt); if (sim !== s) return; st.fill(dt, w / h.toFloat()); st.shot.fade = min(1f, veil); e.draw(st.shot); shown = true
            if (sample) { GLES30.glFinish(); adapt((System.nanoTime() - t0) / 1e6f, e) }
        } catch (e: Throwable) { Log.e(TAG, "frame", e); failed = true }
    }
    private fun dusk() { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glClearColor(0.169f, 0.125f, 0.094f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT) }
    /** Temps d'une image, mesuré de temps en temps : la qualité descend vite, remonte prudemment. */
    private fun adapt(ms: Float, e: BoaEngine) {
        cost = if (cost == 0f) ms else cost * 0.9f + ms * 0.1f; if (frame % 100 == 0) Log.i(TAG, "len %.1f: frame %.1f ms, mean %.1f, tier %d, %d triangles, %d calls".format(sim?.len ?: 0f, ms, cost, e.tier, e.tris, e.calls))
        if (ms > 13.5f) { slow++; quick = 0 } else if (ms < 6.0f) { quick++; slow = 0 } else { slow = max(0, slow - 1); quick = 0 }
        val to = if (slow >= 4 && e.tier > 0) e.tier - 1 else if (quick >= 12 && e.tier < 3 && ups < 1) { ups++; e.tier + 1 } else return
        if (!Quality.allows(to)) return
        slow = 0; quick = 0; cost = 0f; Log.i(TAG, "quality ${e.tier} -> $to ($ms ms)"); e.quality(to); if (Quality.auto) prefs.edit().putInt("tier", to).apply()
    }
    companion object {
        const val TAG = "BoaView"
        /** Le jardin planté : gardé d'une ouverture à l'autre. */
        @Volatile private var scene: BoaScene? = null
        /** Prépare les matières, les modèles et le jardin pendant que l'écran s'ouvre. */
        fun prewarm() { Thread({ BoaTextures.build(); BoaProps.build(); if (scene == null) scene = BoaScene(BoaPlace.SAND).warm() }, "boa-prewarm").apply { priority = Thread.NORM_PRIORITY - 1 }.start() }
    }
}
