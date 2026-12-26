package com.goodbrainrot.app.ui.lab

import com.goodbrainrot.app.ui.Quality
import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.EGL14
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min

// ===========================================================================
// Le moteur ([LabEngine]) dans une vue Android : fichiers, horloge, et la qualité qui suit ce que l'appareil sait faire.
// ===========================================================================
internal class LabAssets(private val ctx: Context) : LabFiles {
    override fun get(name: String): Pic {
        val b = ctx.assets.open("lab/$name.jpg").use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inPremultiplied = false }) } ?: throw RuntimeException("image $name")
        // par bandes, et toujours dans le même tampon : décoder d'un bloc demandait 20 Mo d'un coup, pour chaque grande image
        val w = b.width; val h = b.height; val n = w * h * 3; val out = room?.takeIf { it.capacity() >= n } ?: ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder()).also { room = it }; out.clear(); val band = 32; val px = IntArray(w * band); val a = ByteArray(w * band * 3); var y = 0
        while (y < h) { val k = min(band, h - y); b.getPixels(px, 0, w, 0, y, w, k); var o = 0; for (i in 0 until w * k) { val c = px[i]; a[o++] = (c shr 16).toByte(); a[o++] = (c shr 8).toByte(); a[o++] = c.toByte() }; out.put(a, 0, o); y += k }
        b.recycle(); out.flip(); return Pic(w, h, out)
    }
    /** Une image à la fois : la suivante écrase la précédente, déjà partie sur la carte. */
    private var room: ByteBuffer? = null
    fun free() { room = null }
}

internal class LabGlView(ctx: Context, val renderer: LabRenderer) : PacedGlView(ctx) {
    init { setEGLContextClientVersion(3); setEGLConfigChooser(8, 8, 8, 8, 0, 0); setPreserveEGLContextOnPause(true); setRenderer(renderer); renderMode = RENDERMODE_CONTINUOUSLY }
    /** On quitte le laboratoire : le fil de l'image rend ses objets avant de s'arrêter. */
    override fun onDetachedFromWindow() { val done = CountDownLatch(1); queueEvent { renderer.release(); done.countDown() }; done.await(300, TimeUnit.MILLISECONDS); super.onDetachedFromWindow() }
}

internal class LabRenderer(ctx: Context, private val stage: Filmed, private val room: () -> LabRoom = { LabRoom() }, private val props: () -> Unit = { Props.warm() }) : GLSurfaceView.Renderer {
    @Volatile var failed = false; private set
    private var gone = false
    /** Une première image de l'établi est à l'écran. */
    @Volatile var shown = false; private set
    private val prefs = ctx.getSharedPreferences("lab_gl", Context.MODE_PRIVATE); private val files = LabAssets(ctx.applicationContext); private val engine = LabEngine(files) { Log.i(TAG, it) }; private var tier = Quality.tier(prefs.getInt("tier", if (modest(ctx)) 1 else 2).coerceIn(0, 3))
    private var lastNs = 0L; private var frame = 0; private var slow = 0; private var quick = 0; private var ups = 0; private var warm = 0; private var sum = 0f; private var worst = 0f; private var step = 0f; private var count = 0

    override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) { failed = false; gone = false; display = EGL14.eglGetCurrentDisplay(); context = EGL14.eglGetCurrentContext(); shown = false; lastNs = 0L; val t0 = System.nanoTime(); try { props(); val t1 = System.nanoTime(); engine.create(tier, room()); files.free(); Log.i(TAG, "warm ${(t1 - t0) / 1000000} ms, create ${(System.nanoTime() - t1) / 1000000} ms") } catch (e: Throwable) { Log.e(TAG, "create", e); failed = true } }
    private var display = EGL14.EGL_NO_DISPLAY; private var context = EGL14.EGL_NO_CONTEXT
    /** La surface est déjà partie quand on quitte l'écran : le contexte est repris sans elle, juste le temps de tout rendre. */
    fun release() {
        if (gone || failed || context == EGL14.EGL_NO_CONTEXT) return; gone = true; val bare = EGL14.eglGetCurrentContext() == EGL14.EGL_NO_CONTEXT; val none = EGL14.EGL_NO_SURFACE
        if (bare && !EGL14.eglMakeCurrent(display, none, none, context)) { Log.i(TAG, "context gone before release"); return }
        engine.release(); GLES30.glFlush(); if (bare) EGL14.eglMakeCurrent(display, none, none, EGL14.EGL_NO_CONTEXT); context = EGL14.EGL_NO_CONTEXT; Log.i(TAG, "released, surface gone: $bare")
    }
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { stage.aspect = w / max(1, h).toFloat(); if (!failed) try { engine.resize(w, h) } catch (e: Throwable) { Log.e(TAG, "targets", e); failed = true } }
    override fun onDrawFrame(gl: GL10?) {
        val now = FramePacer.glTime(); val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0.001f, 0.05f); lastNs = now
        if (gone) return
        if (failed) { GLES30.glClearColor(0.16f, 0.09f, 0.06f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        val sample = shown && ++frame % 20 == 0; var t0 = 0L; if (sample) { GLES30.glFinish(); t0 = System.nanoTime() }
        try { stage.update(dt); if (sample) step = (System.nanoTime() - t0) / 1e6f; engine.draw(stage.shot); if (++warm > 3) shown = true } catch (e: Throwable) { Log.e(TAG, "frame", e); failed = true }
        if (sample) { GLES30.glFinish(); adapt((System.nanoTime() - t0) / 1e6f) }
    }
    /** Temps d'une image, mesuré de temps en temps : la qualité descend vite, remonte prudemment. */
    private fun adapt(ms: Float) {
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "at ${stage.label}")      // (setprop log.tag.LabView DEBUG : pour les essais)
        sum += ms; worst = max(worst, ms); if (++count == 10) { Log.i(TAG, "frame %.1f ms (worst %.1f, scene %.1f), tier %d, %s, %d triangles, top %.3f bottom %.3f".format(sum / 10, worst, step, tier, stage.label, engine.tris, stage.top, stage.bottom)); sum = 0f; worst = 0f; count = 0 }
        if (ms > 13.5f) { slow++; quick = 0 } else if (ms < 6.0f) { quick++; slow = 0 } else { slow = max(0, slow - 1); quick = 0 }
        val to = if (slow >= 4 && tier > 0) tier - 1 else if (quick >= 12 && tier < 3 && ups < 1) { ups++; tier + 1 } else return
        if (!Quality.allows(to)) return
        slow = 0; quick = 0; Log.i(TAG, "quality $tier -> $to ($ms ms)"); tier = to; engine.quality(to); if (Quality.auto) prefs.edit().putInt("tier", to).apply()
    }
    private companion object {
        const val TAG = "LabView"
        /** Peu de mémoire (3 Go ou moins) : on commence un cran plus bas. */
        fun modest(ctx: Context): Boolean { val a = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false; val i = ActivityManager.MemoryInfo(); a.getMemoryInfo(i); return a.isLowRamDevice || i.totalMem < 3_300_000_000L }
    }
}
