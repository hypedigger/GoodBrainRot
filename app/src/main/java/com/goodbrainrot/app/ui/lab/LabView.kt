package com.goodbrainrot.app.ui.lab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max

// ===========================================================================
// Le moteur ([LabEngine]) dans une vue Android : fichiers, horloge, et la qualité qui suit ce que l'appareil sait faire.
// ===========================================================================
internal class LabAssets(private val ctx: Context) : LabFiles {
    override fun get(name: String): Pic {
        val b = ctx.assets.open("lab/$name.jpg").use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inPremultiplied = false }) } ?: throw RuntimeException("image $name")
        val w = b.width; val h = b.height; val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h); b.recycle(); val a = ByteArray(px.size * 3); var o = 0
        for (c in px) { a[o++] = (c shr 16).toByte(); a[o++] = (c shr 8).toByte(); a[o++] = c.toByte() }
        return Pic(w, h, ByteBuffer.allocateDirect(a.size).order(ByteOrder.nativeOrder()).put(a).also { it.position(0) })
    }
}

internal class LabGlView(ctx: Context, val renderer: LabRenderer) : PacedGlView(ctx) {
    init { setEGLContextClientVersion(3); setEGLConfigChooser(8, 8, 8, 8, 0, 0); setPreserveEGLContextOnPause(true); setRenderer(renderer); renderMode = RENDERMODE_CONTINUOUSLY }
}

internal class LabRenderer(ctx: Context, val stage: LabStage) : GLSurfaceView.Renderer {
    @Volatile var failed = false; private set
    /** Une première image de l'établi est à l'écran. */
    @Volatile var shown = false; private set
    private val prefs = ctx.getSharedPreferences("lab_gl", Context.MODE_PRIVATE); private val engine = LabEngine(LabAssets(ctx.applicationContext)) { Log.i(TAG, it) }; private var tier = prefs.getInt("tier", 2).coerceIn(0, 3)
    private var lastNs = 0L; private var frame = 0; private var slow = 0; private var quick = 0; private var ups = 0; private var warm = 0; private var sum = 0f; private var worst = 0f; private var step = 0f; private var count = 0

    override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) { failed = false; shown = false; lastNs = 0L; val t0 = System.nanoTime(); try { Props.warm(); val t1 = System.nanoTime(); engine.create(tier, LabRoom()); Log.i(TAG, "warm ${(t1 - t0) / 1000000} ms, create ${(System.nanoTime() - t1) / 1000000} ms") } catch (e: Throwable) { Log.e(TAG, "create", e); failed = true } }
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { stage.aspect = w / max(1, h).toFloat(); if (!failed) try { engine.resize(w, h) } catch (e: Throwable) { Log.e(TAG, "targets", e); failed = true } }
    override fun onDrawFrame(gl: GL10?) {
        val now = FramePacer.glTime(); val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0.001f, 0.05f); lastNs = now
        if (failed) { GLES30.glClearColor(0.16f, 0.09f, 0.06f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        val sample = shown && ++frame % 20 == 0; var t0 = 0L; if (sample) { GLES30.glFinish(); t0 = System.nanoTime() }
        try { stage.update(dt); if (sample) step = (System.nanoTime() - t0) / 1e6f; engine.draw(stage.shot); if (++warm > 3) shown = true } catch (e: Throwable) { Log.e(TAG, "frame", e); failed = true }
        if (sample) { GLES30.glFinish(); adapt((System.nanoTime() - t0) / 1e6f) }
    }
    /** Temps d'une image, mesuré de temps en temps : la qualité descend vite, remonte prudemment. */
    private fun adapt(ms: Float) {
        sum += ms; worst = max(worst, ms); if (++count == 10) { Log.i(TAG, "frame %.1f ms (worst %.1f, scene %.1f), tier %d, %s, %d triangles, top %.3f bottom %.3f".format(sum / 10, worst, step, tier, stage.lab, engine.tris, stage.top, stage.bottom)); sum = 0f; worst = 0f; count = 0 }
        if (ms > 13.5f) { slow++; quick = 0 } else if (ms < 6.0f) { quick++; slow = 0 } else { slow = max(0, slow - 1); quick = 0 }
        val to = if (slow >= 4 && tier > 0) tier - 1 else if (quick >= 12 && tier < 3 && ups < 1) { ups++; tier + 1 } else return
        slow = 0; quick = 0; Log.i(TAG, "quality $tier -> $to ($ms ms)"); tier = to; engine.quality(to); prefs.edit().putInt("tier", to).apply()
    }
    private companion object { const val TAG = "LabView" }
}
