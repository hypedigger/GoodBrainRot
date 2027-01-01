package com.goodbrainrot.app.ui.marble

import com.goodbrainrot.app.ui.Quality
import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max

// ===========================================================================
// « La machine à billes » — le moteur ([MarbleEngine]) dans une vue Android : l'horloge, les petites images des pièces et des
// machines, et la qualité qui suit ce que l'appareil sait faire.
// ===========================================================================
internal class MarbleGlView(ctx: Context, val renderer: MarbleRenderer) : PacedGlView(ctx) {
    init { setEGLContextClientVersion(3); setEGLConfigChooser(8, 8, 8, 8, 0, 0); setPreserveEGLContextOnPause(true); setRenderer(renderer); renderMode = RENDERMODE_CONTINUOUSLY }
}

internal class MarbleRenderer(ctx: Context, val stage: MarbleStage) : GLSurfaceView.Renderer {
    @Volatile var failed = false; private set
    /** Une première image est à l'écran. */
    @Volatile var shown = false; private set
    /** Une image demandée est prête : son nom, et elle. (Appelé sur le fil de rendu.) */
    @Volatile var onPicture: ((String, Bitmap) -> Unit)? = null
    private class Want(val key: String, val part: Part?, val dial: Int, val board: Board?)
    private val wants = ConcurrentLinkedQueue<Want>()
    fun icon(p: Part, dial: Int) { wants.add(Want("i${p.code}", p, dial, null)) }
    fun photo(key: String, b: Board) { wants.add(Want(key, null, 0, b)) }
    /** Les images qui restent à faire ne servent plus : on a changé d'écran. */
    fun forgetPhotos() { wants.removeAll { it.board != null } }

    private val prefs = ctx.getSharedPreferences("marble_gl", Context.MODE_PRIVATE); private val engine = MarbleEngine { Log.i(TAG, it) }
    private var lastNs = 0L; private var frame = 0; private var slow = 0; private var quick = 0; private var ups = 0; private var pace = 0

    override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) { failed = false; shown = false; lastNs = 0L; try { engine.create(Quality.tier(prefs.getInt("tier", 2))) } catch (e: Throwable) { Log.e(TAG, "create", e); failed = true } }
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { stage.w = max(1, w).toFloat(); stage.h = max(1, h).toFloat(); stage.post { stage.refit() }; if (!failed) try { engine.resize(w, h) } catch (e: Throwable) { Log.e(TAG, "targets", e); failed = true } }
    override fun onDrawFrame(gl: GL10?) {
        val now = FramePacer.glTime(); val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0.001f, 0.07f); lastNs = now
        if (failed) { GLES30.glClearColor(0.80f, 0.77f, 0.70f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        try {
            if (engine.load()) { GLES30.glClearColor(0.957f, 0.914f, 0.839f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
            val busy = ++pace % 2 == 0 && picture(); stage.tier = engine.tier; val sample = shown && !busy && !stage.raining && ++frame % 20 == 0; var t0 = 0L; if (sample) { GLES30.glFinish(); t0 = System.nanoTime() }
            stage.update(dt); engine.draw(stage.frame); shown = true
            if (sample) { GLES30.glFinish(); adapt((System.nanoTime() - t0) / 1e6f) }
        } catch (e: Throwable) { Log.e(TAG, "frame", e); failed = true }
    }
    private fun picture(): Boolean {
        val w = wants.poll() ?: return false; val s = if (w.part != null) 224 else 320; val f = if (w.part != null) MarbleStage.portrait(w.part, w.dial) else MarbleStage.photo(w.board!!); val px = engine.picture(f, s, s, w.part != null)
        engine.restore()
        // l'image arrive à l'envers ; pour une machine entière, sa transparence sert à la mise au point : elle est opaque
        val row = ByteArray(s * 4); val o = java.nio.ByteBuffer.allocateDirect(s * s * 4); for (y in s - 1 downTo 0) { px.position(y * s * 4); px.get(row); if (w.part == null) for (x in 3 until row.size step 4) row[x] = -1; o.put(row) }
        o.position(0); val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); b.copyPixelsFromBuffer(o); onPicture?.invoke(w.key, b); return true
    }
    /** Temps d'une image, mesuré de temps en temps : la qualité descend vite, remonte prudemment. */
    private fun adapt(ms: Float) {
        if (frame % 200 == 0) Log.i(TAG, "frame $ms ms, tier ${engine.tier}")
        if (ms > 13.5f) { slow++; quick = 0 } else if (ms < 6.0f) { quick++; slow = 0 } else { slow = max(0, slow - 1); quick = 0 }
        val to = if (slow >= 4 && engine.tier > 0) engine.tier - 1 else if (quick >= 12 && engine.tier < 3 && ups < 1) { ups++; engine.tier + 1 } else return
        if (!Quality.allows(to)) return
        slow = 0; quick = 0; Log.i(TAG, "quality ${engine.tier} -> $to ($ms ms)"); engine.quality(to); if (Quality.auto) prefs.edit().putInt("tier", to).apply()
    }
    companion object {
        const val TAG = "MarbleView"
        /** Prépare les bois et les pièces pendant que l'écran s'ouvre. */
        fun prewarm() { Thread({ MarbleTextures.build(); for (p in Part.entries) Looks.of(p, 0) }, "marble-prewarm").apply { priority = Thread.NORM_PRIORITY - 1 }.start() }
    }
}
