package com.goodbrainrot.app.ui.hunt

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.Surface
import android.view.TextureView
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Lit la couleur au milieu du rond, d'image en image, en se souvenant de la lumière de la pièce. */
internal class Watcher {
    private var light: Light? = null; private var lastRound = 0L
    @Volatile var seen: Reading? = null; private set
    @Volatile var round = false; private set
    /** On cherche quelque chose de rond : il faut alors aussi découper l'objet, trois fois par seconde. */
    @Volatile var wantsRound = false
    @Volatile var lamp: Light = Light.NONE; private set

    fun look(p: Photo, ax: Float, ay: Float, ar: Float) {
        val now = Lamp.guess(p, ax, ay, ar)
        // une image sans rien de blanc n'apprend presque rien sur la lumière : l'ancienne reste
        val l = Lamp.blend(light, now, if (now.doubt > 0.5f) 0.03f else 0.18f); light = l; lamp = l
        seen = Names.read(p, ax, ay, ar, l)
        if (!wantsRound) round = false
        else { val t = System.nanoTime(); if (t - lastRound > 320_000_000L) { round = Scissors.round(p, ax, ay, ar); lastRound = System.nanoTime() } }
    }
    fun forget() { light = null; seen = null; round = false }
}

/**
 * La caméra arrière : une image à l'écran, et la même, lue en mémoire. Rien n'est enregistré ni envoyé, chaque image remplace la
 * précédente ; seul l'autocollant découpé quand l'enfant a trouvé la couleur est gardé (voir HuntFinds).
 */
internal class HuntCamera(context: Context, private val id: String?, private val watcher: Watcher) {
    private val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val info = id?.let { try { manager.getCameraCharacteristics(it) } catch (_: Exception) { null } }
    private val turn = info?.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
    private val shown: Size; private val read: Size
    @Volatile var live = false; private set
    @Volatile var failed = false; private set
    /** L'écran : son rapport largeur / hauteur, sa rotation, et le rayon du viseur en part de son petit côté. */
    @Volatile var aspect = 0.5f; @Volatile var rotation = 0; @Volatile var radius = 0.1f
    /** Le rond, en part de la hauteur de l'écran : au milieu de ce que la demande et les gouttes laissent libre. */
    @Volatile var middle = 0.5f
    @Volatile private var want: ((Photo, Float, Float, Float) -> Unit)? = null

    init {
        val map = info?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP); fun wide(s: Size) = abs(s.width * 3 - s.height * 4) <= 8
        shown = map?.getOutputSizes(SurfaceTexture::class.java)?.filter { wide(it) && it.width in 640..1500 }?.maxByOrNull { it.width } ?: Size(640, 480)
        read = map?.getOutputSizes(ImageFormat.YUV_420_888)?.filter { wide(it) && it.width in 640..1300 }?.maxByOrNull { it.width } ?: Size(640, 480)
    }

    // ------------------------------------------------------------------ l'image à l'écran
    private var target: Surface? = null; private val lock = Any()
    fun plug(v: TextureView) {
        v.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) { t.setDefaultBufferSize(shown.width, shown.height); fit(v); synchronized(lock) { shut(); target = Surface(t) }; if (wanted) launch() }
            override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) { t.setDefaultBufferSize(shown.width, shown.height); fit(v) }
            override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean { synchronized(lock) { shut(); target?.release(); target = null }; return true }
            override fun onSurfaceTextureUpdated(t: SurfaceTexture) {}
        }
    }
    /** L'image du capteur est droite quand le téléphone est debout : on la retourne avec l'écran, et elle le remplit. */
    fun fit(v: TextureView) {
        val vw = v.width.toFloat(); val vh = v.height.toFloat(); if (vw < 1f || vh < 1f) return
        @Suppress("DEPRECATION") val r = v.display?.rotation ?: 0; rotation = r; aspect = vw / vh
        val side = turn % 180 == 90; val nw = (if (side) shown.height else shown.width).toFloat(); val nh = (if (side) shown.width else shown.height).toFloat(); val cx = vw / 2f; val cy = vh / 2f
        val m = Matrix(); m.setRectToRect(RectF(0f, 0f, vw, vh), RectF(cx - nw / 2f, cy - nh / 2f, cx + nw / 2f, cy + nh / 2f), Matrix.ScaleToFit.FILL)
        val odd = r == Surface.ROTATION_90 || r == Surface.ROTATION_270; val s = max(vw / (if (odd) nh else nw), vh / (if (odd) nw else nh))
        m.postRotate(-90f * r, cx, cy); m.postScale(s, s, cx, cy); v.setTransform(m)
    }

    /** La prochaine image entière (la partie visible à l'écran), avec le viseur dedans ; appelé sur le fil de la caméra. */
    fun grab(done: (Photo, Float, Float, Float) -> Unit) { want = done }

    // ------------------------------------------------------------------ la caméra
    @Volatile private var wanted = false; private var thread: HandlerThread? = null
    private var device: CameraDevice? = null; private var session: CameraCaptureSession? = null; private var reader: ImageReader? = null; private var no = 0; private var tries = 0
    fun open() { wanted = true; failed = false; tries = 0; launch() }
    fun close() { wanted = false; synchronized(lock) { shut() } }
    private fun shut() {
        no++; live = false; want = null
        try { session?.close() } catch (_: Exception) {}; try { device?.close() } catch (_: Exception) {}; try { reader?.close() } catch (_: Exception) {}
        session = null; device = null; reader = null; thread?.quitSafely(); thread = null
    }
    private fun fail(why: String, k: Int) { synchronized(lock) { if (k != no) return; Log.w("HuntCamera", why); shut(); again(no) } }
    /** Prise ailleurs un instant (un autre jeu qui se ferme, l'appareil qui s'éveille) : deux nouveaux essais avant de renoncer. */
    private fun again(no: Int) { if (wanted && tries < 2) { tries++; Handler(Looper.getMainLooper()).postDelayed({ if (wanted && no == this.no) launch() }, 1100) } else failed = true }

    @SuppressLint("MissingPermission")      // (l'écran n'ouvre la caméra qu'une fois la permission donnée)
    private fun launch() = synchronized(lock) {
        val out = target; val cam = id
        if (cam == null) { failed = true; return@synchronized }
        if (out == null || thread != null) return@synchronized
        val t = HandlerThread("hunt-camera").also { it.start(); thread = it }; val h = Handler(t.looper); val k = ++no
        val r = ImageReader.newInstance(read.width, read.height, ImageFormat.YUV_420_888, 3); reader = r; r.setOnImageAvailableListener({ image(it) }, h)
        try {
            manager.openCamera(cam, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) { synchronized(lock) { if (k != no) { d.close(); return }; device = d }; begin(d, out, r, h, k) }
                override fun onDisconnected(d: CameraDevice) { d.close(); fail("disconnected", k) }
                override fun onError(d: CameraDevice, e: Int) { d.close(); fail("error $e", k) }
            }, h)
        } catch (e: Exception) { Log.w("HuntCamera", "open", e); shut(); again(no) }
    }
    private fun begin(d: CameraDevice, out: Surface, r: ImageReader, h: Handler, k: Int) {
        try {
            d.createCaptureSession(SessionConfiguration(SessionConfiguration.SESSION_REGULAR, listOf(OutputConfiguration(out), OutputConfiguration(r.surface)), { h.post(it) }, object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    synchronized(lock) { if (k != no) { s.close(); return }; session = s }
                    try {
                        val q = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                            addTarget(out); addTarget(r.surface)
                            if (info?.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE) == true) set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                            set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
                        }
                        s.setRepeatingRequest(q.build(), null, h)
                    } catch (e: Exception) { fail("request: $e", k) }
                }
                override fun onConfigureFailed(s: CameraCaptureSession) = fail("configure", k)
            }))
        } catch (e: Exception) { fail("session: $e", k) }
    }

    private var last = 0L
    private fun image(r: ImageReader) {
        val im: Image = try { r.acquireLatestImage() } catch (_: Exception) { null } ?: return
        try {
            val now = SystemClock.elapsedRealtime(); val w = want; if (w == null && now - last < 60) return; last = now
            val v = View(im, ((turn - 90 * rotation) % 360 + 360) % 360, aspect)
            if (w != null) { want = null; val p = v.photo(1); w(p, p.w / 2f, p.h * middle, min(p.w, p.h) * radius) }
            else { val p = v.photo(max(1, min(v.w, v.h) / 120)); watcher.look(p, p.w / 2f, p.h * middle, min(p.w, p.h) * radius); live = true; tries = 0 }
        } catch (e: Exception) { Log.w("HuntCamera", "image", e) } finally { im.close() }
    }

    /** La partie de l'image du capteur que montre l'écran, remise droite. */
    private class View(im: Image, private val deg: Int, aspect: Float) {
        private val iw = im.width; private val ih = im.height
        private val y: ByteBuffer = im.planes[0].buffer; private val u: ByteBuffer = im.planes[1].buffer; private val v: ByteBuffer = im.planes[2].buffer
        private val ys = im.planes[0].rowStride; private val cs = im.planes[1].rowStride; private val cp = im.planes[1].pixelStride
        private val fw = if (deg % 180 == 90) ih else iw; private val fh = if (deg % 180 == 90) iw else ih
        val w: Int = if (aspect < fw / fh.toFloat()) (fh * aspect).toInt().coerceIn(16, fw) else fw
        val h: Int = if (aspect < fw / fh.toFloat()) fh else (fw / aspect).toInt().coerceIn(16, fh)
        private val x0 = (fw - w) / 2; private val y0 = (fh - h) / 2
        /** Réduite [k] fois ; chaque point est la moyenne de quelques autres, ce qui efface le grain. */
        fun photo(k: Int): Photo {
            val p = Photo(w / k, h / k); val n = if (k >= 3) 3 else 1; val nn = n * n
            for (j in 0 until p.h) for (i in 0 until p.w) {
                var a = 0; var b = 0; var c = 0
                for (q in 0 until n) for (m in 0 until n) {
                    val ux = x0 + i * k + (2 * m + 1) * k / (2 * n); val uy = y0 + j * k + (2 * q + 1) * k / (2 * n)
                    val sx: Int; val sy: Int
                    when (deg) { 90 -> { sx = uy; sy = ih - 1 - ux }; 180 -> { sx = iw - 1 - ux; sy = ih - 1 - uy }; 270 -> { sx = iw - 1 - uy; sy = ux }; else -> { sx = ux; sy = uy } }
                    val o = (sy shr 1) * cs + (sx shr 1) * cp; a += y.get(sy * ys + sx).toInt() and 255; b += (u.get(o).toInt() and 255) - 128; c += (v.get(o).toInt() and 255) - 128
                }
                val l = a.toFloat() / nn; val cb = b.toFloat() / nn; val cr = c.toFloat() / nn
                p.px[j * p.w + i] = (255 shl 24) or ((l + 1.402f * cr + 0.5f).toInt().coerceIn(0, 255) shl 16) or ((l - 0.344f * cb - 0.714f * cr + 0.5f).toInt().coerceIn(0, 255) shl 8) or (l + 1.772f * cb + 0.5f).toInt().coerceIn(0, 255)
            }
            return p
        }
    }
}
