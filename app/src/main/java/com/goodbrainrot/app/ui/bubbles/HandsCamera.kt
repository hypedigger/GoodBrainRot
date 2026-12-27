package com.goodbrainrot.app.ui.bubbles

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.util.Range
import android.view.Surface
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Une image du capteur remise droite et en miroir : l'enfant lève la main droite, elle se lève à droite. */
internal object HandsUpright {
    /** Largeur et hauteur une fois droite, pour un capteur [w] × [h] à tourner de [turn] degrés (sens des aiguilles). */
    fun width(w: Int, h: Int, turn: Int) = if (turn % 180 == 0) w else h
    /** Recopie [from] ([w] × [h] points de [step] octets) dans [to], droite et en miroir. */
    fun turn(from: ByteArray, w: Int, h: Int, turn: Int, to: ByteArray, step: Int = 1) {
        val uw = width(w, h, turn); val uh = w * h / uw
        for (y in 0 until uh) {
            // (premier point de la ligne dans le capteur, puis le pas d'un point au suivant)
            var at: Int; val go: Int
            when (turn) { 90 -> { at = y; go = w }; 180 -> { at = (h - 1 - y) * w; go = 1 }; 270 -> { at = (h - 1) * w + (w - 1 - y); go = -w }; else -> { at = y * w + w - 1; go = -1 } }
            var o = y * uw * step; if (step == 1) for (x in 0 until uw) { to[o++] = from[at]; at += go } else for (x in 0 until uw) { for (k in 0 until step) to[o++] = from[at * step + k]; at += go }
        }
    }
    /** Réduit [from] ([w] × [h], points de [step] octets, l'octet [k]) à la grille [gw] × [gh], par moyenne. */
    fun shrink(from: ByteArray, w: Int, h: Int, to: FloatArray, gw: Int, gh: Int, step: Int = 1, k: Int = 0) {
        for (j in 0 until gh) for (i in 0 until gw) {
            val x0 = i * w / gw; val x1 = max(x0 + 1, (i + 1) * w / gw); val y0 = j * h / gh; val y1 = max(y0 + 1, (j + 1) * h / gh); var s = 0
            for (y in y0 until y1) { var o = (y * w + x0) * step + k; for (x in x0 until x1) { s += from[o].toInt() and 255; o += step } }
            to[j * gw + i] = s.toFloat() / ((x1 - x0) * (y1 - y0))
        }
    }
}

/**
 * La caméra de devant pendant « les bulles sans toucher » : chaque image sert à voir ce qui bouge (HandMotion) et à montrer à l'enfant son
 * reflet, puis la suivante l'écrase. Rien n'est enregistré ni envoyé. Le téléphone posé, son accéléromètre dit s'il a été bousculé.
 */
internal class HandsCamera(context: Context, private val id: String?) {
    private val app = context.applicationContext; private val manager = app.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val exists get() = id != null
    val image = HandsImage()
    /** Appelé sur le fil de la caméra après chaque image étudiée ; le mouvement et l'instant (ms). */
    @Volatile var onLook: ((HandMotion, Long) -> Unit)? = null
    @Volatile var open = false; private set
    @Volatile var failed = false; private set
    /** Clarté moyenne de la pièce (0..1), et depuis combien de temps le téléphone n'est pas tranquille (s). */
    @Volatile var clarity = 0.5f; private set
    @Volatile var restless = 0f; private set
    @Volatile private var degrees = 0
    private var run: Run? = null

    fun turned(rotation: Int) { degrees = when (rotation) { Surface.ROTATION_90 -> 90; Surface.ROTATION_180 -> 180; Surface.ROTATION_270 -> 270; else -> 0 } }
    fun start() { if (run == null && id != null) { failed = false; run = Run(id).also { it.begin() } } }
    fun stop() { run?.end(); run = null; open = false; failed = false; restless = 0f; synchronized(image) { image.wipe() } }

    private inner class Run(val cam: String) : SensorEventListener {
        private val thread = HandlerThread("hands-eye").apply { start() }; private val on = Handler(thread.looper)
        private var device: CameraDevice? = null; private var session: CameraCaptureSession? = null; private var images: ImageReader? = null; private var over = false; private var sensor = 0
        private var motion: HandMotion? = null; private var gy = FloatArray(0); private var gu = FloatArray(0); private var gv = FloatArray(0)
        private var raw = ByteArray(0); private var rawC = ByteArray(0); private var up = ByteArray(0); private var upC = ByteArray(0); private var glow = ByteArray(0); private var line = ByteArray(0)
        private val bars = IntArray(64); private var last = 0L; private var count = 0; private var cost = 0f
        private val rest = FloatArray(3); private var felt = 0; private val sensors = app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

        fun begin() = on.post { try { open() } catch (e: Throwable) { fail(e) } }
        fun end() = on.post {
            over = true; sensors?.unregisterListener(this)
            try { session?.close() } catch (_: Exception) { }; try { device?.close() } catch (_: Exception) { }; try { images?.close() } catch (_: Exception) { }
            for (a in listOf(raw, rawC, up, upC, glow, line)) a.fill(0); motion?.reset(); thread.quitSafely()
        }
        private fun fail(e: Throwable?) { if (over) return; Log.w("Hands", "camera", e); failed = true; this@HandsCamera.open = false }

        @SuppressLint("MissingPermission")          // (l'écran ne démarre la caméra qu'une fois autorisée)
        private fun open() {
            if (over) return
            sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME, on) }
            val c = manager.getCameraCharacteristics(cam); sensor = c.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 270
            val s = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!.getOutputSizes(ImageFormat.YUV_420_888).minBy { abs(it.width * it.height - 640 * 480) + (if (it.width * 3 == it.height * 4) 0 else 60_000) }
            val r = ImageReader.newInstance(s.width, s.height, ImageFormat.YUV_420_888, 2); images = r; r.setOnImageAvailableListener({ look(it) }, on)
            val rates = c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            manager.openCamera(cam, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) { if (over) { d.close(); return }; device = d; try { shoot(d, r, rates) } catch (e: Exception) { fail(e) } }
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
                        // (le soir, 15 images nettes valent mieux que 30 noires, mais pas moins : le geste se perdrait)
                        rates?.filter { it.upper in 24..30 }?.minByOrNull { abs(it.lower - 15) }?.let { q.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                        s.setRepeatingRequest(q.build(), null, on)
                    } catch (e: Exception) { fail(e) }
                }
                override fun onConfigureFailed(s: CameraCaptureSession) = fail(IllegalStateException("session"))
            }, on)
        }

        private fun look(r: ImageReader) {
            if (over) return
            val i = try { r.acquireLatestImage() } catch (_: Exception) { null } ?: return
            val t0 = System.nanoTime()
            try { try { copy(i) } finally { i.close() } } catch (e: Exception) { fail(e); return }
            this@HandsCamera.open = true; cost += (System.nanoTime() - t0) / 1e6f; if (++count == 90) Log.i("Hands", "frame ${"%.1f".format(cost / count)} ms")
        }
        private fun copy(i: Image) {
            val w = i.width and 1.inv(); val h = i.height and 1.inv(); val turn = (sensor + degrees) % 360; val p = i.planes; val t = i.timestamp / 1_000_000L
            if (raw.size != w * h) { raw = ByteArray(w * h); up = ByteArray(w * h); rawC = ByteArray(w * h / 2); upC = ByteArray(w * h / 2) }
            plane(p[0], raw, w, h, 1, 0); plane(p[1], rawC, w / 2, h / 2, 2, 0); plane(p[2], rawC, w / 2, h / 2, 2, 1)
            val uw = HandsUpright.width(w, h, turn); val uh = w * h / uw; HandsUpright.turn(raw, w, h, turn, up); HandsUpright.turn(rawC, w / 2, h / 2, turn, upC, 2)
            val gw = if (uw > uh) 80 else 60; val gh = if (uw > uh) 60 else 80
            var m = motion; if (m == null || m.w != gw) { m = HandMotion(gw, gh); motion = m; gy = FloatArray(gw * gh); gu = FloatArray(gw * gh); gv = FloatArray(gw * gh); glow = ByteArray(gw * gh) }
            HandsUpright.shrink(up, uw, uh, gy, gw, gh); HandsUpright.shrink(upC, uw / 2, uh / 2, gu, gw, gh, 2, 0); HandsUpright.shrink(upC, uw / 2, uh / 2, gv, gw, gh, 2, 1)
            m.push(gy, gu, gv, t); onLook?.invoke(m, t)
            val dt = if (last == 0L) 0f else ((t - last) / 1000f).coerceIn(0f, 0.3f); last = t; restless = if (m.state == HandMotion.SHAKEN) restless + dt else max(0f, restless - dt * 0.5f)
            // clartés utiles de l'image : les plus sombres et les plus vives, sans les extrêmes
            bars.fill(0); var o = 0; while (o < up.size) { bars[(up[o].toInt() and 255) shr 2]++; o += 5 }; val all = up.size / 5; var s = 0; var lo = 0; while (lo < 63 && s + bars[lo] < all * 0.03f) s += bars[lo++]; s = 0; var hi = 63; while (hi > 0 && s + bars[hi] < all * 0.03f) s += bars[hi--]
            clarity += (gy.average().toFloat() / 255f - clarity) * 0.1f
            for (k in glow.indices) glow[k] = (m.glow[k] * 255f).toInt().toByte()
            synchronized(image) {
                image.size(uw, uh, gw, gh); image.luma.position(0); image.luma.put(up); image.chroma.position(0); image.chroma.put(upC); image.glow.position(0); image.glow.put(glow)
                image.dark += (lo / 63f - image.dark) * 0.06f; image.bright += (max(hi, lo + 8) / 63f - image.bright) * 0.06f; image.filled()
            }
        }
        private fun plane(p: Image.Plane, to: ByteArray, w: Int, h: Int, step: Int, k: Int) {
            val b = p.buffer; val ps = p.pixelStride; val need = (w - 1) * ps + 1; if (line.size < need) line = ByteArray(need)
            for (y in 0 until h) { b.position(y * p.rowStride); b.get(line, 0, need); var o = y * w * step + k; var a = 0; for (x in 0 until w) { to[o] = line[a]; o += step; a += ps } }
        }

        // ---- posé sur une table, le téléphone sent les chocs avant l'image
        override fun onSensorChanged(e: SensorEvent) {
            var d = 0f; for (k in 0..2) { if (felt == 0) rest[k] = e.values[k]; val x = e.values[k] - rest[k]; d += x * x; rest[k] += x * 0.12f }
            if (++felt > 20 && sqrt(d) > SHOCK) motion?.nudged(last)
        }
        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    }
    private companion object { /** Secousse (m/s²) au-delà de laquelle le téléphone a bougé ; ses propres haut-parleurs restent bien en dessous. */ const val SHOCK = 0.9f }
}

/** Les bulles et les mains : quelle bulle est touchée, quelle touche est agitée. Tout est en pixels de l'écran [vw] × [vh]. */
internal class HandsReach {
    private val grab = HandGrab(); private val crop = FloatArray(4); private val seeds = FloatArray(16)
    /** Pour chaque bulle touchée à cet instant : [hit] (x, y). */
    fun touch(m: HandMotion, world: BubblesWorld, t: Long, hit: (Float, Float) -> Unit) {
        if (world.w <= 0f || world.mode != BubblesWorld.MODE_PLAY || world.paused) return
        HandsImage.crop(m.w, m.h, world.w, world.h, crop)
        for (i in 0 until BubblesWorld.SLOTS + 1) {
            val treasure = i == BubblesWorld.SLOTS; val b = if (treasure) world.tb else world.bubbles[i]
            // (une nouvelle bulle a pris la place de l'ancienne : elle n'hérite pas de sa touche)
            if (seeds[i] != b.seed) { seeds[i] = b.seed; grab.forget(i) }
            if (!b.active || b.r <= 0f || b.delayMs > 0f || b.doom || treasure && (world.tState == BubblesWorld.T_OFF || world.tState == BubblesWorld.T_WIND) || b.y - b.r * 0.6f > world.h || b.y + b.r * 0.6f < 0f) continue
            val cx = (crop[0] + b.x / world.w * crop[2]) * m.w; val cy = (crop[1] + b.y / world.h * crop[3]) * m.h; val r = b.drawR() / world.w * crop[2] * m.w
            if (!grab.hit(m, i, cx, cy, r, t)) continue
            // le film se déchire du côté de la main
            m.centre(cx, cy, r, seeds2); val px = (seeds2[0] / m.w - crop[0]) / crop[2] * world.w; val py = (seeds2[1] / m.h - crop[1]) / crop[3] * world.h
            hit(b.x + (px - b.x) * 0.6f, b.y + (py - b.y) * 0.6f)
        }
    }
    private val seeds2 = FloatArray(2)
    /** Part du rectangle (px) où des mains s'agitent. */
    fun over(m: HandMotion, l: Float, t: Float, r: Float, b: Float, vw: Float, vh: Float): Float {
        HandsImage.crop(m.w, m.h, vw, vh, crop); var c = 0; var n = 0
        for (y in 0 until m.h) for (x in 0 until m.w) { val px = ((x + 0.5f) / m.w - crop[0]) / crop[2] * vw; val py = ((y + 0.5f) / m.h - crop[1]) / crop[3] * vh; if (px < l || px > r || py < t || py > b) continue; n++; if (m.hands[y * m.w + x] > 0f) c++ }
        return if (n == 0) 0f else c.toFloat() / n
    }
    /** Quelques étoiles se détachent des mains. */
    fun dust(m: HandMotion, world: BubblesWorld, rnd: java.util.Random) {
        HandsImage.crop(m.w, m.h, world.w, world.h, crop); var left = 2
        repeat(60) { val o = rnd.nextInt(m.w * m.h); if (left > 0 && m.hands[o] > 0f) { left--; world.dust(((o % m.w + rnd.nextFloat()) / m.w - crop[0]) / crop[2] * world.w, ((o / m.w + rnd.nextFloat()) / m.h - crop[1]) / crop[3] * world.h) } }
    }
}
