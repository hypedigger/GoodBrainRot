package com.goodbrainrot.app.ui.broom

import com.goodbrainrot.app.ui.Quality
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min

// ===========================================================================
// « Balai volant » — le moteur ([BroomEngine]) dans une vue Android : l'horloge, le doigt, la question des arches, et la qualité
// qui suit ce que l'appareil sait faire. Le vol avance sur le fil de rendu ; l'écran lit [heard] et les compteurs.
// ===========================================================================
internal class BroomGlView(ctx: Context, renderer: BroomRenderer) : PacedGlView(ctx) {
    init { setEGLContextClientVersion(3); setEGLConfigChooser(8, 8, 8, 8, 0, 0); setPreserveEGLContextOnPause(true); setRenderer(renderer); renderMode = RENDERMODE_CONTINUOUSLY }
}

internal class BroomRenderer(ctx: Context, first: BroomFlight, private val face: Typeface) : GLSurfaceView.Renderer {
    class Heard(val ev: BroomFlight.Ev, val run: Int, val n: Int)
    @Volatile var failed = false; private set
    @Volatile var shown = false; private set
    /** Le doigt est posé. */
    @Volatile var hold = false
    /** Démonstration : le balai suit tout seul le bon chemin. */
    @Volatile var demo = true
    @Volatile var ask: BroomAsk? = null
    val heard = ConcurrentLinkedQueue<Heard>(); private val jobs = ConcurrentLinkedQueue<() -> Unit>()
    // ce que l'écran affiche
    @Volatile var stars = 0; @Volatile var metres = 0; @Volatile var spell: Spell? = null; @Volatile var left = 0f; @Volatile var run = 0; private set; @Volatile var home = false; private set
    /** Une question attend sa réponse. */
    @Volatile var asking = false; private set
    private var flight = first; private val stage = BroomStage(first); private val shot = Shot(); private val engine = BroomEngine { Log.i(TAG, it) }; private val prefs = ctx.getSharedPreferences("broom_gl", Context.MODE_PRIVATE)
    private var lastNs = 0L; private var frame = 0; private var slow = 0; private var quick = 0; private var ups = 0; private var veil = 1f; private var cost = 0f

    init { listen(first) }
    /** Un nouveau vol ; l'image s'éclaire depuis le bleu nuit. */
    fun start(f: BroomFlight, demo: Boolean) { val n = ++run; heard.clear(); this.demo = demo; hold = false; jobs.add { if (n == run) { flight = f; asking = false; listen(f); stage.flight = f; stage.reset(); veil = 1f } } }
    private fun listen(f: BroomFlight) { val mine = run; f.heard = { e, x, y -> stage.show(e, x, y); if (e == BroomFlight.Ev.ASK) question(f, x); if (!demo) heard.add(Heard(e, mine, when (e) { BroomFlight.Ev.STAR -> f.got; BroomFlight.Ev.PLACE -> f.course.place(f.x); else -> f.lastLost })) } }
    private fun question(f: BroomFlight, x: Float) { val q = f.course.arches.firstOrNull { it.x == x } ?: return; val a = ask ?: return; q.good = a.good; asking = true; engine.signs(signs(a.signs), CELL * 3, CELL) }

    /** Les signes, en grosses lettres rondes : le trait dans le rouge, son halo dans le vert. */
    private fun signs(t: List<String>): ByteBuffer {
        val b = Bitmap.createBitmap(CELL * 3, CELL, Bitmap.Config.ARGB_8888); val g = Bitmap.createBitmap(CELL * 3, CELL, Bitmap.Config.ARGB_8888); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; color = -1; textAlign = Paint.Align.CENTER }
        for (pass in 0..1) { val c = Canvas(if (pass == 0) b else g); p.maskFilter = if (pass == 0) null else BlurMaskFilter(CELL * 0.09f, BlurMaskFilter.Blur.NORMAL); t.forEachIndexed { i, s -> p.textSize = CELL * 0.86f; val w = p.measureText(s); if (w > CELL * 0.86f) p.textSize *= CELL * 0.86f / w; c.drawText(s, CELL * (i + 0.5f), CELL * 0.5f - (p.ascent() + p.descent()) * 0.5f, p) } }
        val n = CELL * 3 * CELL; val x = IntArray(n); val y = IntArray(n); b.getPixels(x, 0, CELL * 3, 0, 0, CELL * 3, CELL); g.getPixels(y, 0, CELL * 3, 0, 0, CELL * 3, CELL); b.recycle(); g.recycle()
        val o = ByteBuffer.allocateDirect(n * 4); for (i in 0 until n) { o.put((x[i] ushr 24).toByte()); o.put((y[i] ushr 24).toByte()); o.put(0); o.put(-1) }; o.position(0); return o
    }

    override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) { failed = false; shown = false; lastNs = 0L; try { engine.create(Quality.tier(prefs.getInt("tier", 2))) } catch (e: Throwable) { Log.e(TAG, "create", e); failed = true } }
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { stage.asp = max(1, w) / max(1, h).toFloat(); if (!failed) try { engine.resize(w, h) } catch (e: Throwable) { Log.e(TAG, "targets", e); failed = true } }
    override fun onDrawFrame(gl: GL10?) {
        val now = FramePacer.glTime(); val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0.0005f, 0.07f); lastNs = now
        if (failed) { night(); return }
        try {
            while (true) (jobs.poll() ?: break)(); if (engine.load()) { night(); return }; engine.trickle()
            val f = flight; val sample = shown && ++frame % 20 == 0; var t0 = 0L; if (sample) { GLES30.glFinish(); t0 = System.nanoTime() }
            f.hold = if (demo) f.course.path(f.x + f.speed * 0.30f + 0.3f) > f.mid + f.vy * 0.20f else hold; if (demo) f.stars = 5
            f.step(dt); stage.step(dt); if (frame % 240 == 0) f.course.forget(f.x); stars = f.stars; metres = f.x.toInt(); spell = f.spell; left = f.left; home = f.home
            if (asking && f.course.arches.none { it.good >= 0 && it.chosen == -2 }) asking = false
            veil = max(0f, veil - dt * 1.8f); stage.fill(shot); shot.fade = min(1f, veil); engine.draw(shot); shown = true
            if (sample) { GLES30.glFinish(); adapt((System.nanoTime() - t0) / 1e6f) }
        } catch (e: Throwable) { Log.e(TAG, "frame", e); failed = true }
    }
    private fun night() { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glClearColor(0.043f, 0.063f, 0.149f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT) }
    /** Temps d'une image, mesuré de temps en temps : la qualité descend vite, remonte prudemment. */
    private fun adapt(ms: Float) {
        cost = if (cost == 0f) ms else cost * 0.9f + ms * 0.1f; if (frame % 100 == 0) Log.i(TAG, "%d m: frame %.1f ms, mean %.1f, tier %d, %d triangles".format(flight.x.toInt(), ms, cost, engine.tier, engine.tris))
        if (ms > 13.5f) { slow++; quick = 0 } else if (ms < 6.0f) { quick++; slow = 0 } else { slow = max(0, slow - 1); quick = 0 }
        val to = if (slow >= 4 && engine.tier > 0) engine.tier - 1 else if (quick >= 12 && engine.tier < 3 && ups < 1) { ups++; engine.tier + 1 } else return
        if (!Quality.allows(to)) return
        slow = 0; quick = 0; cost = 0f; Log.i(TAG, "quality ${engine.tier} -> $to ($ms ms)"); engine.quality(to); if (Quality.auto) prefs.edit().putInt("tier", to).apply()
    }
    companion object {
        const val TAG = "BroomView"; private const val CELL = 192
        /** Prépare les matières et les modèles pendant que l'écran s'ouvre. */
        fun prewarm() { Thread({ BroomTextures.build(); Props.build() }, "broom-prewarm").apply { priority = Thread.NORM_PRIORITY - 1 }.start() }
    }
}
