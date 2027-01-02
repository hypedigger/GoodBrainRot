package com.goodbrainrot.app.ui.run

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import com.goodbrainrot.app.ui.Quality
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min

/** La course dans une vue Android : l'horloge, les gestes, et la qualité qui suit ce que l'appareil sait faire. */
internal class RunGlView(ctx: Context, renderer: RunRenderer) : PacedGlView(ctx) {
    init { setEGLContextClientVersion(3); setEGLConfigChooser(8, 8, 8, 8, 0, 0); setPreserveEGLContextOnPause(true); setRenderer(renderer); renderMode = RENDERMODE_CONTINUOUSLY }
}

/** Les parties avancent sur le fil de rendu ; l'écran lit les compteurs et [heard], et pose ses gestes dans une file. */
internal class RunRenderer(ctx: Context, private val mode: RunMode) : GLSurfaceView.Renderer {
    @Volatile var failed = false; private set
    @Volatile var shown = false; private set
    @Volatile var score = 0; private set
    @Volatile var coins = 0; private set
    @Volatile var mult = 1; private set
    @Volatile var metres = 0; private set
    @Volatile var caught = false; private set
    /** Le pouvoir en cours (-1 : aucun) et ce qu'il en reste ; le geste à montrer. */
    @Volatile var power = -1; private set
    @Volatile var share = 0f; private set
    @Volatile var hint = 0; private set
    val heard = ConcurrentLinkedQueue<Cue>(); private val jobs = ConcurrentLinkedQueue<(RunSim) -> Unit>()
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "run-mine").apply { priority = Thread.NORM_PRIORITY - 1; isDaemon = true } }
    private val engine = RunEngine { Log.i(TAG, it) }; private val prefs = ctx.getSharedPreferences("run_gl", Context.MODE_PRIVATE)
    private class Game(val sim: RunSim, val stage: RunStage, val live: Boolean)
    @Volatile private var next: Game? = null; private var now: Game? = null
    private var lastNs = 0L; private var frame = 0; private var slow = 0; private var quick = 0; private var ups = 0; private var veil = 1f; private var cost = 0f; private var aspect = 1f

    init { start(SHOW, false) }
    /** Une nouvelle partie ; [live] : c'est l'enfant qui joue, sinon la démonstration. */
    fun start(seed: Int, live: Boolean) { val sim = RunSim(seed, mode, true); sim.pilot = !live; caught = false; power = -1; hint = 0; score = 0; coins = 0; mult = 1; metres = 0; heard.clear(); jobs.clear(); next = Game(sim, RunStage(sim, worker) { engine.drop(it) }, live) }
    fun act(a: (RunSim) -> Unit) { jobs.add(a) }
    @Volatile private var howl = false
    fun roar() { howl = true }
    fun close() { worker.shutdown() }

    override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) { failed = false; shown = false; lastNs = 0L; try { engine.create(Quality.tier(prefs.getInt("tier", 2))) } catch (e: Throwable) { Log.e(TAG, "create", e); failed = true } }
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { aspect = max(1, w) / max(1, h).toFloat(); if (!failed) try { engine.resize(w, h) } catch (e: Throwable) { Log.e(TAG, "targets", e); failed = true } }
    override fun onDrawFrame(gl: GL10?) {
        val t = FramePacer.glTime(); val dt = if (lastNs == 0L) 0.016f else ((t - lastNs) / 1e9f).coerceIn(0f, 0.05f); lastNs = t
        if (failed) { night(); return }
        try {
            val more = engine.load(); next?.let { n -> n.stage.prepare(); if (!more && n.stage.ready() && engine.heroReady(n.stage.hero.m)) { next = null; now?.stage?.close(); now = n; n.sim.running = true; veil = 1f } }
            val g = now; if (g == null || more) { night(); return }
            val sample = shown && ++frame % 20 == 0; var t0 = 0L; if (sample) { GLES30.glFinish(); t0 = System.nanoTime() }
            while (true) { val j = jobs.poll() ?: break; if (g.live) j(g.sim) }
            if (howl) { howl = false; g.stage.roar() }; g.sim.update(dt); g.stage.frame(dt, aspect); if (g.live && next == null) { heard.addAll(g.sim.cues); if (g.stage.step) heard.add(Cue.STEP); heard.addAll(g.stage.extra); val p = g.sim.power; share = g.sim.share; power = p?.ordinal ?: -1; hint = g.sim.hint(); score = g.sim.score.toInt(); coins = g.sim.coins; mult = g.sim.mult; metres = g.sim.s.toInt(); caught = g.sim.over }; g.sim.cues.clear(); g.stage.extra.clear()
            veil = max(0f, veil - dt * 1.8f); g.stage.shot.fade = min(1f, veil); engine.draw(g.stage.shot); shown = true
            if (sample) { GLES30.glFinish(); adapt((System.nanoTime() - t0) / 1e6f, g) }
        } catch (e: Throwable) { Log.e(TAG, "frame", e); failed = true }
    }
    private fun night() { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glClearColor(0.02f, 0.035f, 0.043f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT) }
    /** Temps d'une image, mesuré de temps en temps : la qualité descend vite, remonte prudemment. */
    private fun adapt(ms: Float, g: Game) {
        cost = if (cost == 0f) ms else cost * 0.9f + ms * 0.1f; if (frame % 100 == 0) Log.i(TAG, "%d m: frame %.1f ms, mean %.1f, tier %d, %d triangles, %d draws".format(g.sim.s.toInt(), ms, cost, engine.tier, engine.tris, engine.calls))
        if (ms > 13.5f) { slow++; quick = 0 } else if (ms < 6.0f) { quick++; slow = 0 } else { slow = max(0, slow - 1); quick = 0 }
        val to = if (slow >= 4 && engine.tier > 0) engine.tier - 1 else if (quick >= 12 && engine.tier < 3 && ups < 1) { ups++; engine.tier + 1 } else return
        if (!Quality.allows(to)) return
        slow = 0; quick = 0; cost = 0f; Log.i(TAG, "quality ${engine.tier} -> $to ($ms ms)"); engine.quality(to); if (Quality.auto) prefs.edit().putInt("tier", to).apply()
    }
    companion object {
        const val TAG = "RunView"; private const val SHOW = 5
        /** Prépare les matières et les modèles pendant que l'écran s'ouvre. */
        fun prewarm() { Thread({ RunTextures.build(); RunProps.build(); RunDino.build() }, "run-prewarm").apply { priority = Thread.NORM_PRIORITY - 1 }.start() }
    }
}
