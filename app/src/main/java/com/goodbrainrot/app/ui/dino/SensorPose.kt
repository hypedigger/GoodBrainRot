package com.goodbrainrot.app.ui.dino

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.Surface
import com.goodbrainrot.app.BuildConfig
import com.goodbrainrot.app.findActivity
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.max
import kotlin.math.sqrt

/**
 * La position sans aucune bibliothèque : l'orientation vient des capteurs de mouvement (gyroscope et pesanteur, sans
 * boussole), les déplacements du sol que voit la caméra ([FloorTracker]). On dessine toujours l'animal tel qu'il était à
 * l'instant de l'image affichée : c'est ce qui le tient collé au tapis.
 *
 * Beaucoup de tablettes n'ont pas de gyroscope : l'image le remplace ([PicturePose]), et l'accéléromètre donne le haut
 * ([Plumb]). Sans accéléromètre non plus, on suppose la tablette penchée comme on la tient d'habitude.
 */
internal class SensorPose(context: Context, private val camera: DinoCamera, private val turn: () -> Int) : ArPose, SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? = if (BuildConfig.DEBUG && context.findActivity()?.intent?.hasExtra("nogyro") == true) null else manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    // sans gyroscope
    private val weight: Sensor? = if (sensor == null) manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: manager.getDefaultSensor(Sensor.TYPE_GRAVITY) else null
    private val plumb = Plumb(); @Volatile private var picture: PicturePose? = null; private val up = FloatArray(4); private val upIm = FloatArray(3)
    private var thread: HandlerThread? = null

    override val view = FloatArray(16).also { M4.id(it) }
    override val eye = floatArrayOf(0f, FloorTracker.START, 0f)
    override var fov = 60f; private set
    @Volatile private var placed = false
    override fun hold(placed: Boolean) { this.placed = placed }
    override val trust get() = picture?.trust ?: tracker?.trust ?: 0f
    override val light get() = camera.light

    // ---- orientations récentes (quaternions), pour retrouver celle d'un instant passé
    private val times = LongArray(N); private val qs = FloatArray(N * 4); private var last = -1; private var filled = 0
    private val tmp = FloatArray(4)
    override fun onSensorChanged(e: SensorEvent) {
        if (sensor == null) { plumb.feed(e.timestamp, e.values[0], e.values[1], e.values[2]); return }
        SensorManager.getQuaternionFromVector(tmp, e.values)
        synchronized(times) { last = (last + 1) % N; times[last] = e.timestamp; System.arraycopy(tmp, 0, qs, last * 4, 4); if (filled < N) filled++ }
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    /** Rotation téléphone -> monde (3x3 en lignes, monde y en haut) à l'instant [t]. */
    private fun rotation(t: Long, out: FloatArray): Boolean {
        val q = FloatArray(4)
        synchronized(times) {
            if (filled < 2) return false
            var b = last; var a = last; var n = 0
            while (n < filled - 1 && times[a] > t) { b = a; a = (a - 1 + N) % N; n++ }
            val k = if (times[b] > times[a]) ((t - times[a]).toFloat() / (times[b] - times[a])).coerceIn(0f, 1f) else 0f
            var dot = 0f; for (i in 0..3) dot += qs[a * 4 + i] * qs[b * 4 + i]; val s = if (dot < 0f) -1f else 1f
            for (i in 0..3) q[i] = qs[a * 4 + i] * (1f - k) + s * qs[b * 4 + i] * k
        }
        val l = 1f / sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]); val w = q[0] * l; val x = q[1] * l; val y = q[2] * l; val z = q[3] * l
        // capteurs : z vers le ciel ; ici y vers le ciel : (x, y, z) -> (x, z, -y)
        out[0] = 1 - 2 * (y * y + z * z); out[1] = 2 * (x * y - w * z); out[2] = 2 * (x * z + w * y)
        out[6] = -(2 * (x * y + w * z)); out[7] = -(1 - 2 * (x * x + z * z)); out[8] = -(2 * (y * z - w * x))
        out[3] = 2 * (x * z - w * y); out[4] = 2 * (y * z + w * x); out[5] = 1 - 2 * (x * x + y * y)
        return true
    }

    // ---- images : le déplacement
    private var tracker: FloorTracker? = null; private val rot = FloatArray(9); private val im = FloatArray(9); private var seenAt = 0L
    private val fix = Any(); private var fx = 0f; private var fy = FloorTracker.START; private var fz = 0f; private var sx = 0f; private var sy = 0f; private var sz = 0f; private var fixAt = 0L
    private fun image(lum: FloatArray, w: Int, h: Int, focal: Float, time: Long) {
        if (sensor == null) { still(lum, w, h, focal, time); return }
        if (!rotation(time, rot)) return
        val tr = tracker?.takeIf { it.w == w && it.h == h } ?: FloorTracker(w, h, focal).also { tracker = it }
        // image du capteur (x à droite, y en bas, z devant) -> téléphone (x à droite, y en haut, z vers soi)
        val s = camera.sensorTurn
        for (r in 0..2) {
            val dx = rot[r * 3]; val dy = rot[r * 3 + 1]; val dz = rot[r * 3 + 2]
            when (s) { 90 -> { im[r * 3] = -dy; im[r * 3 + 1] = -dx }; 180 -> { im[r * 3] = -dx; im[r * 3 + 1] = dy }; 270 -> { im[r * 3] = dy; im[r * 3 + 1] = dx }; else -> { im[r * 3] = dx; im[r * 3 + 1] = -dy } }
            im[r * 3 + 2] = -dz
        }
        val dt = if (seenAt == 0L) 0.033f else ((time - seenAt) / 1e9f).coerceIn(0.005f, 0.25f); seenAt = time
        val ox = tr.x; val oy = tr.y; val oz = tr.z; tr.hold(placed); tr.feed(lum, im, dt)
        synchronized(fix) { fx = tr.x; fy = tr.y; fz = tr.z; sx = (tr.x - ox) / dt; sy = (tr.y - oy) / dt; sz = (tr.z - oz) / dt; fixAt = time }
    }

    /** L'image, quand aucun gyroscope ne dit où l'on est tourné. */
    private fun still(lum: FloatArray, w: Int, h: Int, focal: Float, time: Long) {
        if (weight != null) { if (!plumb.at(time, up)) return }
        else { val d = turn(); up[0] = when (d) { Surface.ROTATION_90 -> 1f; Surface.ROTATION_270 -> -1f; else -> 0f } * USUAL_UP; up[1] = when (d) { Surface.ROTATION_0 -> 1f; Surface.ROTATION_180 -> -1f; else -> 0f } * USUAL_UP; up[2] = USUAL_OUT; up[3] = -1f }
        // téléphone (x à droite, y en haut, z vers soi) -> image du capteur (x à droite, y en bas, z devant)
        when (camera.sensorTurn) { 90 -> { upIm[0] = -up[1]; upIm[1] = -up[0] }; 180 -> { upIm[0] = -up[0]; upIm[1] = up[1] }; 270 -> { upIm[0] = up[1]; upIm[1] = up[0] }; else -> { upIm[0] = up[0]; upIm[1] = -up[1] } }
        upIm[2] = -up[2]
        val p = picture?.takeIf { it.w == w && it.h == h } ?: PicturePose(w, h, focal).also { picture = it }
        p.feed(lum, upIm, up[3], time, placed)
    }
    private var taken = -1; private var tookAt = 0L
    /** On n'affiche une image qu'une fois sa position trouvée (quelques millièmes) : l'ami ne court jamais après son tapis. */
    private fun pictureUpdate(): Boolean {
        val p = picture; val now = SystemClock.uptimeMillis(); val n = p?.count ?: 0; val take = n != taken || now - tookAt > 120; if (take) { taken = n; tookAt = now }
        val time = camera.shown(take); if (!camera.live || time == 0L || p == null || !p.at(time, im2, eye)) return false
        for (r in 0..2) { val a = im2[r * 3]; val b = im2[r * 3 + 1]
            when (camera.sensorTurn) { 90 -> { rv[r * 3] = -b; rv[r * 3 + 1] = -a }; 180 -> { rv[r * 3] = -a; rv[r * 3 + 1] = b }; 270 -> { rv[r * 3] = b; rv[r * 3 + 1] = a }; else -> { rv[r * 3] = a; rv[r * 3 + 1] = -b } }
            rv[r * 3 + 2] = -im2[r * 3 + 2] }
        return true
    }
    private val im2 = FloatArray(9)

    override fun start() {
        if (thread != null) return
        val t = HandlerThread("dino-pose").also { it.start(); thread = it }
        sensor?.let { manager.registerListener(this, it, 8_000, Handler(t.looper)) }
        weight?.let { manager.registerListener(this, it, 10_000, Handler(t.looper)) }
        camera.onImage = ::image; seenAt = 0L; camera.open()
    }
    override fun stop() { manager.unregisterListener(this); camera.close(); camera.onImage = null; thread?.quitSafely(); thread = null; synchronized(times) { filled = 0; last = -1 }; plumb.clear() }

    private val rv = FloatArray(9); private var ready = false
    override fun update(dt: Float, w: Int, h: Int): Boolean {
        var time = 0L
        if (sensor == null) { if (!pictureUpdate()) return ready && camera.live }
        else { time = camera.shown(); if (!camera.live || time == 0L) return ready && camera.live
            if (!rotation(time, rv)) return false }
        val d = turn()
        // axes de l'écran, vus du téléphone : droite et haut
        val rx = when (d) { Surface.ROTATION_90 -> 0f; Surface.ROTATION_180 -> -1f; Surface.ROTATION_270 -> 0f; else -> 1f }; val ry = when (d) { Surface.ROTATION_90 -> -1f; Surface.ROTATION_270 -> 1f; else -> 0f }
        val ux = when (d) { Surface.ROTATION_90 -> 1f; Surface.ROTATION_270 -> -1f; else -> 0f }; val uy = when (d) { Surface.ROTATION_90, Surface.ROTATION_270 -> 0f; Surface.ROTATION_180 -> -1f; else -> 1f }
        // la position suit celle de l'image, un peu adoucie ; elle est prolongée des quelques millièmes qui manquent
        if (sensor != null) synchronized(fix) {
            val e = ((time - fixAt) / 1e9f).coerceIn(-0.05f, 0.05f); val k = if (ready) ease(22f, dt) else 1f
            eye[0] += (fx + sx * e - eye[0]) * k; eye[1] += (fy + sy * e - eye[1]) * k; eye[2] += (fz + sz * e - eye[2]) * k
        }
        for (r in 0..2) {
            view[r * 4] = rv[r * 3] * rx + rv[r * 3 + 1] * ry; view[r * 4 + 1] = rv[r * 3] * ux + rv[r * 3 + 1] * uy; view[r * 4 + 2] = rv[r * 3 + 2]; view[r * 4 + 3] = 0f
        }
        for (c in 0..2) view[12 + c] = -(view[c] * eye[0] + view[4 + c] * eye[1] + view[8 + c] * eye[2]); view[15] = 1f
        // l'image couvre toute la vue : l'ouverture dépend du bord rogné
        val side = d == Surface.ROTATION_90 || d == Surface.ROTATION_270
        val iw = if (side) camera.upH else camera.upW; val ih = if (side) camera.upW else camera.upH
        val s = max(w.toFloat() / iw, h.toFloat() / ih); fov = 2f * atan(h * 0.5f / (camera.focal * s)) / RAD
        camera.frameFor(d, w / s, h / s)
        if (!ready && abs(view[5]) <= 1.01f) ready = true
        return ready
    }

    companion object {
        private const val N = 160
        /** Penchée d'une quarantaine de degrés vers le sol : comme un enfant tient une tablette. */
        private const val USUAL_UP = 0.77f; private const val USUAL_OUT = 0.64f
        fun now() = SystemClock.elapsedRealtimeNanos()
    }
}
