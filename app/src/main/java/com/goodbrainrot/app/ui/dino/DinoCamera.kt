package com.goodbrainrot.app.ui.dino

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * L'image du salon : la caméra arrière, vers une texture (le décor) et vers une toute petite image (déplacements et lumière).
 * Rien n'est enregistré ni envoyé : chaque image remplace la précédente en mémoire. La photo, elle, est prise à l'écran,
 * seulement quand l'enfant appuie (voir DinoAlbum).
 */
internal class DinoCamera(context: Context, private val id: String?) {
    private val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val info = id?.let { try { manager.getCameraCharacteristics(it) } catch (_: Exception) { null } }
    /** De combien tourner l'image du capteur pour qu'elle soit droite, téléphone dans son sens naturel. */
    val sensorTurn = info?.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
    private val size: Size; private val small: Size
    /** Taille de l'image droite, et distance focale en pixels de cette image. */
    val upW: Int; val upH: Int; val focal: Float
    /** Vrai dès la première image ; [failed] : la caméra n'a pas voulu (déjà prise, en panne). */
    @Volatile var live = false; private set
    @Volatile var failed = false; private set
    val light = floatArrayOf(1f, 1f, 1f, .6f, .55f, .5f)
    @Volatile var onImage: ((FloatArray, Int, Int, Float, Long) -> Unit)? = null
    private val realtime = info?.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE) == CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME

    init {
        val map = info?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        fun wide(s: Size) = abs(s.width * 3 - s.height * 4) <= 8
        size = map?.getOutputSizes(SurfaceTexture::class.java)?.filter { wide(it) && it.width in 960..1500 }?.maxByOrNull { it.width } ?: Size(640, 480)
        small = map?.getOutputSizes(ImageFormat.YUV_420_888)?.filter { wide(it) && it.width >= 320 }?.minByOrNull { it.width } ?: Size(640, 480)
        val active = info?.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE); val pixels = info?.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE); val phys = info?.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val mm = info?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: 0f
        var f = size.width * 0.80f
        if (active != null && pixels != null && phys != null && mm > 0f && phys.width > 0f && active.width() > 0) {
            // une image 4:3 garde toute la largeur du capteur, ou toute sa hauteur s'il est plus large que 4:3
            val aw = active.width().toFloat(); val ah = active.height().toFloat(); val used = min(aw, ah * size.width / size.height)
            f = mm / (phys.width * aw / pixels.width) * aw * size.width / used
        }
        // l'objectif principal d'un téléphone n'est jamais aussi large que certaines fiches le disent (l'émulateur annonce 104° et
        // en montre 64) : une valeur invraisemblable ferait glisser l'animal, mieux vaut l'objectif ordinaire
        if (f < size.width * 0.55f || f > size.width * 2.5f) f = size.width * 0.80f
        focal = f; val turned = sensorTurn % 180 == 90; upW = if (turned) size.height else size.width; upH = if (turned) size.width else size.height
    }

    // ---- côté OpenGL
    private var texture: SurfaceTexture? = null; private var target: Surface? = null; private val lock = Any()
    val matrix = FloatArray(16).also { M4.id(it) }
    /** Coordonnées de l'image pour (0, 0), (1, 0) et (0, 1) de l'écran : origine, puis les deux côtés. */
    val frame = FloatArray(6)
    /** Nouveau contexte OpenGL : la caméra dessinera dans cette texture. */
    fun attach(tex: Int) {
        synchronized(lock) { shut(); texture = SurfaceTexture(tex).also { it.setDefaultBufferSize(size.width, size.height); target = Surface(it) } }
        if (wanted) launch()
    }
    /** Prend la dernière image ; rend l'instant où elle a été vue (même horloge que les capteurs), ou 0. Sans [take], on garde celle d'avant. */
    fun shown(take: Boolean = true): Long {
        val t = texture ?: return 0L
        if (take) try { t.updateTexImage(); t.getTransformMatrix(matrix) } catch (_: Exception) { return 0L }
        return clock(t.timestamp)
    }
    private fun clock(t: Long): Long {
        if (t == 0L) return 0L
        val now = SystemClock.elapsedRealtimeNanos(); val s = if (realtime) t else t + (now - System.nanoTime())
        // une horloge farfelue (certains téléphones) : on suppose un retard ordinaire
        return if (abs(now - s) < 700_000_000L) s else now - 60_000_000L
    }
    /** Partie visible de l'image, large de [vw] et haute de [vh] pixels, pour un écran tourné de [d]. */
    fun frameFor(d: Int, vw: Float, vh: Float) {
        val rx = when (d) { Surface.ROTATION_180 -> -1f; Surface.ROTATION_90, Surface.ROTATION_270 -> 0f; else -> 1f }; val ry = when (d) { Surface.ROTATION_90 -> -1f; Surface.ROTATION_270 -> 1f; else -> 0f }
        val ux = -ry; val uy = rx
        val ax = vw * rx / upW; val ay = vw * ry / upH; val bx = vh * ux / upW; val by = vh * uy / upH
        frame[0] = 0.5f - (ax + bx) / 2f; frame[1] = 0.5f - (ay + by) / 2f; frame[2] = ax; frame[3] = ay; frame[4] = bx; frame[5] = by
    }

    // ---- la caméra
    @Volatile private var wanted = false; private var thread: HandlerThread? = null; private var handler: Handler? = null
    private var device: CameraDevice? = null; private var session: CameraCaptureSession? = null; private var reader: ImageReader? = null; private var turnNo = 0; private var tries = 0
    fun open() { wanted = true; failed = false; tries = 0; launch() }
    fun close() { wanted = false; synchronized(lock) { shut() } }
    private fun shut() {
        turnNo++; live = false
        try { session?.close() } catch (_: Exception) {}; try { device?.close() } catch (_: Exception) {}; try { reader?.close() } catch (_: Exception) {}
        session = null; device = null; reader = null; thread?.quitSafely(); thread = null; handler = null
    }
    private fun fail(why: String, no: Int) { synchronized(lock) { if (no != turnNo) return; Log.w("DinoCamera", why); shut(); again(turnNo) } }
    /** Prise ailleurs un instant (un autre jeu qui se ferme, l'appareil qui s'éveille) : deux nouveaux essais avant de renoncer. */
    private fun again(no: Int) { if (wanted && tries < 2) { tries++; Handler(Looper.getMainLooper()).postDelayed({ if (wanted && no == turnNo) launch() }, 1100) } else failed = true }

    @SuppressLint("MissingPermission")      // (l'écran n'ouvre la caméra qu'une fois la permission donnée)
    private fun launch() = synchronized(lock) {
        val out = target; val cam = id
        if (out == null || device != null || thread != null) return@synchronized
        if (cam == null) { failed = true; return@synchronized }
        val t = HandlerThread("dino-camera").also { it.start(); thread = it }; val h = Handler(t.looper); handler = h; val no = ++turnNo
        val r = ImageReader.newInstance(small.width, small.height, ImageFormat.YUV_420_888, 3); reader = r
        r.setOnImageAvailableListener({ read(it) }, h)
        try {
            manager.openCamera(cam, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) { synchronized(lock) { if (no != turnNo) { d.close(); return }; device = d }; begin(d, out, r, h, no) }
                override fun onDisconnected(d: CameraDevice) { d.close(); fail("disconnected", no) }
                override fun onError(d: CameraDevice, e: Int) { d.close(); fail("error $e", no) }
            }, h)
        } catch (e: Exception) { Log.w("DinoCamera", "open", e); shut(); again(turnNo) }
    }
    private fun begin(d: CameraDevice, out: Surface, r: ImageReader, h: Handler, no: Int) {
        try {
            val outs = listOf(OutputConfiguration(out), OutputConfiguration(r.surface))
            d.createCaptureSession(SessionConfiguration(SessionConfiguration.SESSION_REGULAR, outs, { h.post(it) }, object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    synchronized(lock) { if (no != turnNo) { s.close(); return }; session = s }
                    try {
                        val q = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                            addTarget(out); addTarget(r.surface)
                            // pas de stabilisation : l'image doit bouger exactement comme le téléphone
                            set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF)
                            if (info?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)?.contains(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF) == true) set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF)
                            val af = info?.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES); if (af?.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO) == true) set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                            info?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)?.filter { it.upper == 30 }?.maxByOrNull { if (it.lower in 14..24) 100 - it.lower else it.lower }?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                        }
                        s.setRepeatingRequest(q.build(), null, h)
                    } catch (e: Exception) { fail("request: $e", no) }
                }
                override fun onConfigureFailed(s: CameraCaptureSession) = fail("configure", no)
            }))
        } catch (e: Exception) { fail("session: $e", no) }
    }

    private var lum = FloatArray(0); private var row = ByteArray(0)
    private fun read(r: ImageReader) {
        val im: Image = try { r.acquireLatestImage() } catch (_: Exception) { null } ?: return
        try {
            val step = max(1, (im.width + 40) / 160); val w = (im.width / step) and -4; val h = (im.height / step) and -4; if (lum.size != w * h) lum = FloatArray(w * h)
            val y = im.planes[0]; val buf = y.buffer; val stride = y.rowStride; if (row.size < im.width) row = ByteArray(im.width); val ox = (im.width - w * step) / 2; val oy = (im.height - h * step) / 2
            var sum = 0f; val acc = lum; java.util.Arrays.fill(acc, 0f); val lines = if (step >= 4) 2 else step
            for (j in 0 until h) {
                for (q in 0 until lines) { buf.position((oy + j * step + q * step / lines) * stride); buf.get(row, 0, min(im.width, buf.remaining())); val o = j * w
                    for (i in 0 until w) { var s = 0; val b = ox + i * step; for (e in 0 until step) s += row[b + e].toInt() and 255; acc[o + i] += s.toFloat() } }
                val o = j * w; val k = 1f / (lines * step); for (i in 0 until w) { acc[o + i] *= k; sum += acc[o + i] }
            }
            fun chroma(p: Image.Plane): Float { val b = p.buffer; var s = 0; var n = 0; var j = im.height / 8; while (j < im.height * 3 / 8) { var i = im.width / 8; while (i < im.width * 3 / 8) { val at = j * p.rowStride + i * p.pixelStride; if (at < b.limit()) { s += (b.get(at).toInt() and 255) - 128; n++ }; i += 9 }; j += 7 }; return if (n > 0) s.toFloat() / n else 0f }
            shine(sum / (w * h), chroma(im.planes[1]), chroma(im.planes[2]))
            onImage?.invoke(acc, w, h, focal * im.width / size.width / step, clock(im.timestamp)); live = true; tries = 0
        } catch (e: Exception) { Log.w("DinoCamera", "image", e) } finally { im.close() }
    }
    /** Lumière de la pièce, d'après la clarté et la teinte moyennes de l'image ; elle change en douceur. */
    private fun shine(y: Float, u: Float, v: Float) {
        val b = (y / 118f).coerceIn(0.30f, 1.45f).pow(0.85f); val m = max(12f, y)
        for (i in 0..2) {
            val c = (m + (when (i) { 0 -> 1.402f * v; 1 -> -0.344f * u - 0.714f * v; else -> 1.772f * u })) / m; val tint = c.coerceIn(0.5f, 1.6f).pow(0.45f)
            light[i] += (b * tint - light[i]) * 0.06f; light[3 + i] += (b * c.coerceIn(0.4f, 1.8f).pow(0.9f) * 0.55f - light[3 + i]) * 0.06f
        }
    }
}
