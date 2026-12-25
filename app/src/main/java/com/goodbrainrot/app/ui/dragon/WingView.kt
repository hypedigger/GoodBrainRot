package com.goodbrainrot.app.ui.dragon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import androidx.core.content.res.ResourcesCompat
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.PacedGlView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// Le moteur ([WingEngine]) dans une vue Android : fichiers, horloge, et la qualité qui suit ce que l'appareil sait faire.
// ===========================================================================
internal class WingAssets(private val ctx: Context) : WingFiles {
    private fun direct(n: Int) = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())
    override fun rgb(name: String): ByteBuffer {
        val b = ctx.assets.open("dragon/$name.jpg").use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inPremultiplied = false }) } ?: throw RuntimeException("image $name")
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); b.recycle(); val a = ByteArray(px.size * 3); var o = 0; for (c in px) { a[o++] = (c shr 16).toByte(); a[o++] = (c shr 8).toByte(); a[o++] = c.toByte() }
        return direct(a.size).put(a).also { it.position(0) }
    }
    override fun raw(name: String): ByteBuffer { val a = ctx.assets.open("dragon/$name").use { it.readBytes() }; return direct(a.size).put(a).also { it.position(0) } }
    override fun runes(): ByteBuffer {
        val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ALPHA_8); val c = Canvas(bmp); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 46f; textAlign = Paint.Align.CENTER; typeface = ResourcesCompat.getFont(ctx, R.font.rubik_bold) }
        for ((i, ch) in WingRunes.ALL.withIndex()) c.drawText("$ch", (i % 8) * 64f + 32f, (i / 8) * 64f + 48f, p)
        val b = ByteBuffer.allocate(bmp.rowBytes * 512); bmp.copyPixelsToBuffer(b); val r = b.array(); val a = ByteArray(512 * 512) { r[(it / 512) * bmp.rowBytes + it % 512] }; bmp.recycle(); return direct(512 * 512).put(WingRunes.halo(a)).also { it.position(0) }
    }
}

internal class WingGlView(ctx: Context, val renderer: WingRenderer) : PacedGlView(ctx) {
    init { setEGLContextClientVersion(3); setEGLConfigChooser(8, 8, 8, 8, 0, 0); setPreserveEGLContextOnPause(true); setRenderer(renderer); renderMode = RENDERMODE_CONTINUOUSLY }
}

internal class WingRenderer(ctx: Context, val stage: WingStage) : GLSurfaceView.Renderer {
    @Volatile var failed = false; private set
    /** Une première image du pays est à l'écran. */
    @Volatile var shown = false; private set
    private val prefs = ctx.getSharedPreferences("wing_gl", Context.MODE_PRIVATE); private val engine: WingEngine; private var lastNs = 0L; private var frame = 0; private var slow = 0; private var quick = 0; private var ups = 0
    init { WingEngine.goodTier = prefs.getInt("tier", 2); engine = WingEngine(stage, WingAssets(ctx.applicationContext)) }

    override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) { failed = false; shown = false; lastNs = 0L; try { engine.create() } catch (e: Throwable) { Log.e(TAG, "create", e); failed = true } }
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { stage.aspect = w / max(1, h).toFloat(); px = w.toLong() * h; if (!failed) try { engine.resize(w, h) } catch (e: Throwable) { Log.e(TAG, "targets", e); failed = true } }
    private var px = 1L
    override fun onDrawFrame(gl: GL10?) {
        val now = FramePacer.glTime(); val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0.001f, 0.07f); lastNs = now
        if (failed) { GLES30.glClearColor(0.62f, 0.72f, 0.84f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        val sample = shown && ++frame % 20 == 0; var t0 = 0L; if (sample) { GLES30.glFinish(); t0 = System.nanoTime() }
        try { stage.update(dt); if (engine.draw()) shown = true } catch (e: Throwable) { Log.e(TAG, "frame", e); failed = true }
        if (sample) { GLES30.glFinish(); adapt((System.nanoTime() - t0) / 1e6f) }
    }
    /** Temps d'une image, mesuré de temps en temps : la qualité descend vite, remonte prudemment. */
    private fun adapt(ms: Float) {
        if (stage.fade > 0.01f) return; if (frame % 200 == 0) Log.i(TAG, "frame $ms ms, tier ${engine.tier}, ${stage.land?.plan?.id}")
        if (ms > 13.5f) { slow++; quick = 0 } else if (ms < 6.0f) { quick++; slow = 0 } else { slow = max(0, slow - 1); quick = 0 }
        val to = if (slow >= 4 && engine.tier > 0) engine.tier - 1 else if (quick >= 12 && engine.tier < 3 && ups < 1) { ups++; engine.tier + 1 } else return
        slow = 0; quick = 0; Log.i(TAG, "quality ${engine.tier} -> $to ($ms ms)"); engine.quality(to); prefs.edit().putInt("tier", to).apply()
    }
    companion object { const val TAG = "WingView" }
}
