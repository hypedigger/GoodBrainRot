package com.goodbrainrot.app.ui.mirror

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.util.Range
import android.view.Surface
import kotlin.math.abs

/**
 * La caméra de devant, lue image par image sur son propre fil : chaque image est changée en quelques nombres (la bouche, les
 * yeux, la tête), puis écrasée par la suivante. Elle n'est jamais montrée, jamais enregistrée, jamais envoyée.
 */
internal class MirrorCamera(context: Context) {
    private val app = context.applicationContext
    private val manager = app.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val id: String? = try { manager.cameraIdList.firstOrNull { manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT } } catch (_: Exception) { null }
    /** Il y a une caméra devant. */
    val exists get() = id != null

    private val lock = Any()
    private val shown = FloatArray(FaceMood.COUNT); private var seenAt = 0L
    /** La caméra tourne et les images arrivent. */
    @Volatile var open = false; private set
    /** Elle n'a pas pu démarrer (prise par une autre appli, processeur non pris en charge…). */
    @Volatile var failed = false; private set
    @Volatile private var degrees = 0
    private var run: Run? = null

    /** [rotation] : celle de l'écran (Surface.ROTATION_…), à redonner quand l'appareil tourne. */
    fun turned(rotation: Int) { degrees = when (rotation) { Surface.ROTATION_90 -> 90; Surface.ROTATION_180 -> 180; Surface.ROTATION_270 -> 270; else -> 0 } }

    /** Copie le dernier visage vu dans [to] ; faux si personne n'a été vu depuis un instant. */
    fun face(to: FloatArray): Boolean = synchronized(lock) { if (SystemClock.uptimeMillis() - seenAt > 350) false else { shown.copyInto(to); true } }

    fun start() { if (run == null && id != null) { failed = false; run = Run(id).also { it.begin() } } }
    fun stop() { run?.end(); run = null; open = false; synchronized(lock) { shown.fill(0f); seenAt = 0L } }

    /** Publie ce que [reader] vient de lire. */
    private fun publish(m: FloatArray) = synchronized(lock) { m.copyInto(shown); seenAt = SystemClock.uptimeMillis() }

    private inner class Run(val cam: String) {
        private val thread = HandlerThread("mirror-eye").apply { start() }; private val on = Handler(thread.looper)
        private var device: CameraDevice? = null; private var session: CameraCaptureSession? = null; private var images: ImageReader? = null
        private var reader: FaceReader? = null; private val frame = Frame(); private var over = false; private var sensor = 0; private var count = 0

        fun begin() = on.post { try { open() } catch (e: Throwable) { fail(e) } }
        /** Tout s'arrête sur le fil de la caméra, dans l'ordre ; les images sont effacées. */
        fun end() = on.post {
            over = true
            try { session?.close() } catch (_: Exception) { }
            try { device?.close() } catch (_: Exception) { }
            try { images?.close() } catch (_: Exception) { }
            try { reader?.close() } catch (_: Exception) { }
            frame.wipe(); thread.quitSafely()
        }
        // (Throwable : sur un processeur sans bibliothèque LiteRT, c'est une UnsatisfiedLinkError ; le jeu continue sans caméra)
        private fun fail(e: Throwable?) { if (over) return; Log.w("Mirror", "camera", e); failed = true; this@MirrorCamera.open = false }

        @SuppressLint("MissingPermission")          // (l'écran ne démarre la caméra qu'une fois autorisée)
        private fun open() {
            if (over) return
            reader = FaceReader(app)
            val c = manager.getCameraCharacteristics(cam); sensor = c.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 270
            val sizes = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!.getOutputSizes(ImageFormat.YUV_420_888)
            val s = sizes.minBy { abs(it.width * it.height - 640 * 480) + (if (it.width * 3 == it.height * 4) 0 else 40_000) }
            val r = ImageReader.newInstance(s.width, s.height, ImageFormat.YUV_420_888, 2); images = r
            r.setOnImageAvailableListener({ look(it) }, on)
            val rates = c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            manager.openCamera(cam, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) {
                    if (over) { d.close(); return }
                    device = d
                    try { shoot(d, r, rates) } catch (e: Exception) { fail(e) }
                }
                override fun onDisconnected(d: CameraDevice) { d.close(); device = null; fail(null) }
                override fun onError(d: CameraDevice, error: Int) { d.close(); device = null; fail(IllegalStateException("error $error")) }
            }, on)
        }

        @Suppress("DEPRECATION")                    // (la forme récente demande Android 9 et un exécuteur : même effet)
        private fun shoot(d: CameraDevice, r: ImageReader, rates: Array<Range<Int>>?) {
            d.createCaptureSession(listOf(r.surface), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    if (over) return
                    session = s
                    try {
                        val q = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW); q.addTarget(r.surface)
                        // (dans une chambre sombre, mieux vaut moins d'images que des images noires)
                        rates?.filter { it.upper in 24..30 }?.minByOrNull { it.lower }?.let { q.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                        s.setRepeatingRequest(q.build(), null, on)
                    } catch (e: Exception) { fail(e) }
                }
                override fun onConfigureFailed(s: CameraCaptureSession) = fail(IllegalStateException("session"))
            }, on)
        }

        private fun look(r: ImageReader) {
            if (over) return
            val i = try { r.acquireLatestImage() } catch (_: Exception) { null } ?: return
            try { copy(i) } finally { i.close() }
            frame.turn = (sensor + degrees) % 360
            this@MirrorCamera.open = true
            try { reader?.let { if (it.read(frame)) publish(it.mood.now); if (++count == 60) Log.i("Mirror", "reading ${it.cost.toInt()} ms") } } catch (e: Exception) { fail(e); end() }
        }

        private fun copy(i: Image) {
            frame.size(i.width and 1.inv(), i.height and 1.inv())
            val p = i.planes; plane(p[0], frame.y, frame.w, frame.h); plane(p[1], frame.u, frame.w / 2, frame.h / 2); plane(p[2], frame.v, frame.w / 2, frame.h / 2)
        }
        private var line = ByteArray(0)
        private fun plane(p: Image.Plane, to: ByteArray, w: Int, h: Int) {
            val b = p.buffer; val step = p.pixelStride; val need = (w - 1) * step + 1; if (line.size < need) line = ByteArray(need)
            for (y in 0 until h) {
                b.position(y * p.rowStride)
                if (step == 1) b.get(to, y * w, w) else { b.get(line, 0, need); for (x in 0 until w) to[y * w + x] = line[x * step] }
            }
        }
    }
}
