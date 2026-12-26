package com.goodbrainrot.app.ui.dragon

import com.goodbrainrot.app.ui.Quality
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
    /** Le pays vraiment dessiné à l'écran (-1 : aucun encore). */
    @Volatile var place = -1; private set
    private val prefs = ctx.getSharedPreferences("wing_gl", Context.MODE_PRIVATE); private val engine: WingEngine; private var lastNs = 0L; private var frame = 0; private var slow = 0; private var quick = 0; private var ups = 0
    init { WingEngine.goodTier = Quality.tier(prefs.getInt("tier2", 2)); engine = WingEngine(stage, WingAssets(ctx.applicationContext)) }

    override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) { failed = false; shown = false; place = -1; lastNs = 0L; try { engine.create() } catch (e: Throwable) { Log.e(TAG, "create", e); failed = true } }
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { stage.aspect = w / max(1, h).toFloat(); px = w.toLong() * h; if (!failed) try { engine.resize(w, h) } catch (e: Throwable) { Log.e(TAG, "targets", e); failed = true } }
    private var px = 1L
    override fun onDrawFrame(gl: GL10?) {
        val now = FramePacer.glTime(); val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1e9f).coerceIn(0.001f, 0.07f); lastNs = now
        if (failed) { GLES30.glClearColor(0.62f, 0.72f, 0.84f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        // la toute première fois, on mesure quelques images derrière la photo du pays et on choisit le palier avant de rien montrer
        val probing = probe in 0..PROBE && stage.covered && engine.landed; val sample = probing || (shown && ++frame % 20 == 0); var t0 = 0L; if (sample) { GLES30.glFinish(); t0 = System.nanoTime() }
        try { stage.hold = engine.busy; stage.update(dt); val t1 = System.nanoTime(); if (engine.draw()) { shown = true; if (probe !in 0..PROBE) place = stage.sim?.index ?: -1 }; if (sample) { GLES30.glFinish(); val e = System.nanoTime(); if (probing) probed((e - t0) / 1e6f) else adapt((e - t0) / 1e6f, (t1 - t0) / 1e6f) } } catch (e: Throwable) { Log.e(TAG, "frame", e); failed = true }
    }
    private var probe = if (prefs.contains("tier2") || !Quality.auto) -1 else 0; private val costs = ArrayList<Float>()
    private fun probed(ms: Float) {
        if (probe++ >= 4) costs += ms; if (probe <= PROBE) return; val m = costs.sorted()[costs.size / 2 - 1] /* (une image freinée par autre chose ne compte pas) */; val to = if (m > 24f) 0 else if (m > 14f) 1 else if (m > 6.5f) 2 else 3; Log.i(TAG, "first measure $m ms at tier ${engine.tier} -> $to"); probe = -1; keep(to)
    }
    private fun keep(t: Int) { if (!Quality.allows(t)) return; engine.want = t; if (Quality.auto) prefs.edit().putInt("tier2", t).apply() }
    /** Temps d'une image, mesuré de temps en temps. La finesse glisse par pas de quelques pour cent, sans qu'on le voie ; quand cela ne suffit plus, le palier change au prochain passage caché. */
    private fun adapt(ms: Float, own: Float) {
        if (stage.fade > 0.01f) return; if (frame % 200 == 0) Log.i(TAG, "frame ${"%.1f".format(ms)} ms, own ${"%.1f".format(own)}, tier ${engine.tier}, zoom ${"%.2f".format(engine.zoom)}, ${stage.land?.plan?.id}")
        if (Quality.fine) return
        if (ms > 13.0f) { slow++; quick = 0 } else if (ms < 7.5f) { quick++; slow = 0 } else { slow = max(0, slow - 1); quick = 0 }
        if (slow >= 2) { slow = 0; if (engine.zoom > 0.86f || engine.tier == 0) engine.zoom(engine.zoom * (if (ms > 20f) 0.93f else 0.96f)) else { engine.zoom(engine.zoom * 0.96f); if (engine.want == engine.tier) keep(engine.tier - 1) } }
        else if (quick >= 8 && engine.zoom < 1f) { quick = 5; engine.zoom(engine.zoom * 1.03f) } else if (quick >= 14 && engine.tier < 3 && engine.want == engine.tier && ups < 1) { ups++; quick = 0; keep(engine.tier + 1) }
    }
    companion object { const val TAG = "WingView"; const val PROBE = 9 }
}
