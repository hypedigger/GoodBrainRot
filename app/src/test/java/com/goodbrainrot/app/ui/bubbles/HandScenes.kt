package com.goodbrainrot.app.ui.bubbles

import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Un salon de synthèse filmé par une caméra médiocre : décor fixe, silhouette d'enfant aux bras articulés, parent qui passe
 * derrière, bruit du capteur (grain et marbrures), flou de bougé, exposition qui hésite, téléphone bousculé. Coordonnées de la
 * scène : largeur 1 (ou hauteur 1 en portrait), le grand côté de l'image vaut 1.
 */
internal class HandScenes(val land: Boolean, val fps: Int = 30, val light: Float = 1f, seed: Long = 7) {
    val gw = if (land) 80 else 60; val gh = if (land) 60 else 80; private val sub = 3
    private val w = gw * sub; private val h = gh * sub; val sw = if (land) 1f else 0.75f; val sh = if (land) 0.75f else 1f
    private val rnd = Random(seed)

    // ---- ce qui se passe, réglé par chaque essai
    /** Mains (x, y) à l'instant t (s) : gauche, droite. */
    var hands: (Float) -> FloatArray = { floatArrayOf(sw * 0.5f - 0.13f, sh * 0.80f, sw * 0.5f + 0.13f, sh * 0.80f) }
    var child = true; var sway = 0.004f; var childX: (Float) -> Float = { sw * 0.5f }
    /** Abscisse du parent, ou NaN ; [parentH] : sa taille à l'image. */
    var parent: (Float) -> Float = { Float.NaN }; var parentH = 0.62f
    /** Décalage du téléphone (x, y, angle). */
    var phone: (Float) -> FloatArray = { STILL }
    /** Lumière de la pièce (1 = ordinaire). */
    var lamp: (Float) -> Float = { 1f }
    var tv = false
    /** Le téléphone a un accéléromètre. */
    var feels = false
    /** Manches et pull de la couleur du mur. */
    var camouflage = false
    val grain = 2.2f + 3.2f * (1f - light); val blotch = 0.35f + 1.3f * (1f - light)

    private companion object { val STILL = FloatArray(3) }
    private class Box(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val c: FloatArray)
    private fun yuv(r: Int, g: Int, b: Int) = floatArrayOf(0.299f * r + 0.587f * g + 0.114f * b, 128 - 0.169f * r - 0.331f * g + 0.5f * b, 128 + 0.5f * r - 0.419f * g - 0.081f * b)
    private val wall = yuv(196, 186, 170); private val floor = yuv(132, 98, 70); private val skin = yuv(214, 164, 136); private val hair = yuv(70, 48, 36)
    private val shirt = yuv(200, 90, 70); private val coat = yuv(74, 84, 110); private val jeans = yuv(60, 74, 104)
    private val things = ArrayList<Box>()
    init {
        things += Box(0f, sh * 0.80f, sw, sh, floor)
        things += Box(sw * 0.02f, sh * 0.10f, sw * 0.20f, sh * 0.72f, yuv(120, 84, 56))
        for (j in 0 until 4) { var x = sw * 0.03f; while (x < sw * 0.185f) { val e = 0.008f + rnd.nextFloat() * 0.012f; things += Box(x, sh * (0.13f + 0.145f * j), min(x + e, sw * 0.19f), sh * (0.23f + 0.145f * j), yuv(60 + rnd.nextInt(170), 50 + rnd.nextInt(150), 50 + rnd.nextInt(150))); x += e + 0.002f } }
        things += Box(sw * 0.66f, sh * 0.14f, sw * 0.86f, sh * 0.36f, yuv(80, 72, 60)); things += Box(sw * 0.68f, sh * 0.16f, sw * 0.84f, sh * 0.34f, yuv(150, 176, 190))
        things += Box(sw * 0.30f, sh * 0.62f, sw * 0.97f, sh * 0.86f, yuv(112, 128, 118)); things += Box(sw * 0.72f, sh * 0.56f, sw * 0.84f, sh * 0.70f, yuv(206, 170, 84))
        things += Box(sw * 0.90f, sh * 0.30f, sw * 0.915f, sh * 0.80f, yuv(60, 56, 52)); things += Box(sw * 0.865f, sh * 0.20f, sw * 0.95f, sh * 0.31f, yuv(250, 238, 200))
    }
    private val tex = FloatArray(4096) { rnd.nextFloat() }
    private fun rough(x: Float, y: Float): Float { val i = floor(x * 40).toInt() and 63; val j = floor(y * 40).toInt() and 63; return tex[j * 64 + i] * 9f - 4.5f }

    private val room = Array(3) { FloatArray(0) }; private val rw = 2 * w; private val rh = 2 * h
    private fun paintRoom() {
        for (k in 0..2) room[k] = FloatArray(rw * rh)
        for (j in 0 until rh) for (i in 0 until rw) {
            // (un peu plus grand que le cadre : le téléphone peut bouger)
            val x = (i + 0.5f) / rw * sw * 1.3f - sw * 0.15f; val y = (j + 0.5f) / rh * sh * 1.3f - sh * 0.15f
            var c = wall; for (b in things) if (x >= b.x0 && x < b.x1 && y >= b.y0 && y < b.y1) c = b.c
            val shade = 0.80f + 0.30f * exp(-hypot(x - sw * 0.9f, y - sh * 0.25f) * 1.6f)
            room[0][j * rw + i] = c[0] * shade + rough(x, y); room[1][j * rw + i] = c[1]; room[2][j * rw + i] = c[2]
        }
    }
    private fun roomAt(k: Int, x: Float, y: Float): Float {
        val fx = ((x + sw * 0.15f) / (sw * 1.3f) * rw - 0.5f).coerceIn(0f, rw - 1.01f); val fy = ((y + sh * 0.15f) / (sh * 1.3f) * rh - 0.5f).coerceIn(0f, rh - 1.01f)
        val i = fx.toInt(); val j = fy.toInt(); val a = fx - i; val b = fy - j; val r = room[k]; val o = j * rw + i
        return (r[o] * (1 - a) + r[o + 1] * a) * (1 - b) + (r[o + rw] * (1 - a) + r[o + rw + 1] * a) * b
    }

    /** Une forme : capsule de (x0, y0) à (x1, y1), rayon r. */
    private class Limb(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val r: Float, val c: FloatArray)
    private fun Limb.has(x: Float, y: Float): Boolean { val dx = x1 - x0; val dy = y1 - y0; val l = dx * dx + dy * dy; val k = if (l < 1e-9f) 0f else (((x - x0) * dx + (y - y0) * dy) / l).coerceIn(0f, 1f); val ex = x - x0 - k * dx; val ey = y - y0 - k * dy; return ex * ex + ey * ey <= r * r }

    private fun figures(t: Float): List<Limb> {
        val l = ArrayList<Limb>()
        val px = parent(t)
        if (!px.isNaN()) {
            val s = parentH; val foot = sh * 0.86f; val step = t * 2f * PI.toFloat() * 0.95f; val y = foot - s + 0.006f * sin(step * 2f)
            for (k in -1..1 step 2) { val a = sin(step) * k * 0.09f * s; l += Limb(px, y + s * 0.52f, px + a, y + s, 0.055f * s, jeans) }
            for (k in -1..1 step 2) { val a = -sin(step) * k * 0.13f * s; l += Limb(px + 0.02f * k * s, y + s * 0.22f, px + a, y + s * 0.52f, 0.032f * s, coat); l += Limb(px + a, y + s * 0.53f, px + a, y + s * 0.55f, 0.03f * s, skin) }
            l += Limb(px, y + s * 0.24f, px, y + s * 0.50f, 0.095f * s, coat); l += Limb(px, y + s * 0.07f, px, y + s * 0.09f, 0.062f * s, skin); l += Limb(px, y + s * 0.04f, px, y + s * 0.05f, 0.062f * s, hair)
        }
        if (child) {
            val x = childX(t) + sway * sin(t * 1.9f) + sway * 0.5f * sin(t * 4.3f); val top = sh * 0.34f + sway * 0.4f * sin(t * 1.3f); val c = if (camouflage) wall else shirt; val e = hands(t)
            l += Limb(x, top + 0.24f, x, sh * 1.05f, 0.105f, c); l += Limb(x, top + 0.02f, x, top + 0.06f, 0.062f, skin); l += Limb(x, top - 0.02f, x, top, 0.064f, hair); l += Limb(x, top + 0.10f, x, top + 0.15f, 0.03f, skin)
            for (k in 0..1) {
                val s = if (k == 0) -1f else 1f; val ax = x + s * 0.085f; val ay = top + 0.185f; val hx = e[k * 2]; val hy = e[k * 2 + 1]
                val d = hypot(hx - ax, hy - ay); val seg = 0.16f; val lift = sqrt(max(0f, seg * seg - d * d / 4f)); val nx = if (d > 0.001f) -(hy - ay) / d else 0f; val ny = if (d > 0.001f) (hx - ax) / d else 1f
                val o = if (ny * 0.4f + nx * s >= 0f) 1f else -1f; val ex = (ax + hx) / 2f + nx * lift * o; val ey = (ay + hy) / 2f + ny * lift * o
                l += Limb(ax, ay, ex, ey, 0.030f, c); l += Limb(ex, ey, hx, hy, 0.025f, c); l += Limb(hx, hy, hx, hy - 0.012f, 0.033f, skin)
            }
        }
        return l
    }

    /** Les deux mains, puis des points des bras : (x, y, rayon). */
    fun arms(t: Float): FloatArray { if (!child) return FloatArray(0); val f = figures(t); val l = f.subList(f.size - 6, f.size); val o = ArrayList<Float>(); for (m in listOf(l[2], l[5])) { o += m.x0; o += m.y0; o += m.r }; for (m in listOf(l[0], l[1], l[3], l[4])) for (k in 0..3) { val q = k / 3f; o += m.x0 + (m.x1 - m.x0) * q; o += m.y0 + (m.y1 - m.y0) * q; o += m.r }; return o.toFloatArray() }

    val y = FloatArray(gw * gh); val u = FloatArray(gw * gh); val v = FloatArray(gw * gh)
    private val fine = Array(3) { FloatArray(w * h) }; private val now = Array(3) { FloatArray(w * h) }; private val still = Array(3) { FloatArray(w * h) }
    /** Les marbrures : bruit lissé sur 8 pixels, neuf à chaque image. */
    private fun blot(): FloatArray { val bw = w / 8 + 2; val bh = h / 8 + 2; val g = FloatArray(bw * bh) { rnd.nextGaussian().toFloat() }; return FloatArray(w * h) { o -> val fx = (o % w) / 8f; val fy = (o / w) / 8f; val i = fx.toInt(); val j = fy.toInt(); val a = fx - i; val b = fy - j; (g[j * bw + i] * (1 - a) + g[j * bw + i + 1] * a) * (1 - b) + (g[(j + 1) * bw + i] * (1 - a) + g[(j + 1) * bw + i + 1] * a) * b } }

    /** Peint l'image de l'instant [t] dans [y], [u], [v] : la moyenne du temps de pose, puis le bruit, puis la petite grille. */
    fun shoot(t: Float) {
        if (room[0].isEmpty()) { paintRoom(); for (k in 0..2) for (o in 0 until w * h) still[k][o] = roomAt(k, (o % w + 0.5f) / w * sw, (o / w + 0.5f) / h * sh) }
        val open = min(0.9f / fps, if (light < 0.6f) 0.060f else 0.016f); val steps = 4; for (f in fine) f.fill(0f)
        for (q in 0 until steps) {
            val tt = t - open * (q + 0.5f) / steps; val p = phone(tt); val moved = p[0] != 0f || p[1] != 0f || p[2] != 0f; val ca = cos(p[2]); val sa = sin(p[2])
            val glare = if (tv) 40f + 60f * tex[(tt * 6f).toInt() and 4095] else 0f
            for (j in 0 until h) for (i in 0 until w) {
                val o = j * w + i; var x = (i + 0.5f) / w * sw; var yy = (j + 0.5f) / h * sh
                if (moved) { val cx = x - sw / 2f; val cy = yy - sh / 2f; x = cx * ca - cy * sa + sw / 2f + p[0]; yy = cx * sa + cy * ca + sh / 2f + p[1]; for (k in 0..2) now[k][o] = roomAt(k, x, yy) } else for (k in 0..2) now[k][o] = still[k][o]
                if (tv && x > sw * 0.69f && x < sw * 0.83f && yy > sh * 0.17f && yy < sh * 0.33f) now[0][o] = glare + 60f * tex[((tt * 3f).toInt() * 7 + (x * 60).toInt()) and 4095]
            }
            // les silhouettes, l'une par-dessus l'autre, chacune dans son petit rectangle
            for (m in figures(tt)) {
                val pad = m.r + if (moved) 0.12f else 0f; val i0 = max(0, ((min(m.x0, m.x1) - pad) / sw * w).toInt()); val i1 = min(w - 1, ((max(m.x0, m.x1) + pad) / sw * w).toInt()); val j0 = max(0, ((min(m.y0, m.y1) - pad) / sh * h).toInt()); val j1 = min(h - 1, ((max(m.y0, m.y1) + pad) / sh * h).toInt())
                for (j in j0..j1) for (i in i0..i1) {
                    var x = (i + 0.5f) / w * sw; var yy = (j + 0.5f) / h * sh; if (moved) { val cx = x - sw / 2f; val cy = yy - sh / 2f; x = cx * ca - cy * sa + sw / 2f + p[0]; yy = cx * sa + cy * ca + sh / 2f + p[1] }
                    if (m.has(x, yy)) { val o = j * w + i; now[0][o] = m.c[0] + rough(x * 1.7f, yy * 1.7f); now[1][o] = m.c[1]; now[2][o] = m.c[2] }
                }
            }
            for (k in 0..2) { val f = fine[k]; val g = now[k]; for (o in f.indices) f[o] += g[o] }
        }
        val b0 = blot(); val b1 = blot(); val b2 = blot(); val k = lamp(t) * (0.45f + 0.55f * light) * (1f + 0.006f * rnd.nextGaussian().toFloat()); val area = sub * sub
        y.fill(0f); u.fill(0f); v.fill(0f)
        for (j in 0 until h) for (i in 0 until w) {
            val o = j * w + i; val c = (j / sub) * gw + i / sub; val sat = 0.5f + 0.5f * light
            // (le grain d'un vrai pixel est deux à trois fois plus fin : ici chaque point en vaut déjà plusieurs)
            y[c] += (fine[0][o] / steps * k + (rnd.nextGaussian() * grain).toFloat() + b0[o] * blotch).coerceIn(0f, 255f) / area
            u[c] += (128f + (fine[1][o] / steps - 128f) * sat + (rnd.nextGaussian() * grain * 0.7).toFloat() + b1[o] * blotch * 0.8f) / area; v[c] += (128f + (fine[2][o] / steps - 128f) * sat + (rnd.nextGaussian() * grain * 0.7).toFloat() + b2[o] * blotch * 0.8f) / area
        }
    }
}

/** Des bulles qui montent, comme dans le jeu, et ce que les mains en font. */
internal class HandTrial(val scene: HandScenes, val seconds: Float, seed: Long = 3) {
    class Ball(var x: Float, var y: Float, val r: Float, val v: Float, var inAt: Float = -1f, var counted: Boolean = false)
    private val rnd = Random(seed); private val grab = HandGrab()
    val motion = HandMotion(scene.gw, scene.gh); var pops = 0; var reached = 0; var caught = 0; var delays = 0f; var frozen = 0; var frames = 0; var passer = 0; var wrong = 0; val when0 = ArrayList<Float>()
    private val out = HashMap<Int, Boolean>()
    // la partie de l'image visible à l'écran : téléphone couché 20:9, debout 9:20
    private val vw = if (scene.land) 1f else 0.45f; private val vh = if (scene.land) 0.45f else 1f; private val x0 = (scene.sw - vw) / 2f; private val y0 = (scene.sh - vh) / 2f
    private fun born(scatter: Boolean): Ball { val unit = min(vw, vh); val r = unit * (if (rnd.nextFloat() < 0.14f) 0.21f else 0.08f + 0.065f * rnd.nextFloat()); return Ball(x0 + r + (vw - 2 * r) * rnd.nextFloat(), if (scatter) y0 + vh * rnd.nextFloat() else y0 + vh + r, r, vh / (4.2f + 3.6f * rnd.nextFloat())) }
    fun run(trace: ((Float) -> Unit)? = null): HandTrial {
        val balls = Array(7) { born(true) }; val dt = 1f / scene.fps; var t = 1.2f + 0f; var warm = 0f
        while (warm < 1.2f) { scene.shoot(warm); motion.push(scene.y, scene.u, scene.v, (warm * 1000).toLong()); warm += dt }
        t = warm
        while (t < seconds + 1.2f) {
            // (l'accéléromètre, quand il y en a un, sent le choc avant l'image)
            if (scene.feels) { val p = scene.phone(t); val q = scene.phone(t - dt); if (hypot(p[0] - q[0], p[1] - q[1]) + kotlin.math.abs(p[2] - q[2]) > 0.0025f) motion.nudged((t * 1000).toLong()) }
            scene.shoot(t); motion.push(scene.y, scene.u, scene.v, (t * 1000).toLong()); frames++; if (motion.state != HandMotion.CALM) frozen++; if (motion.passer) passer++
            trace?.invoke(t)
            val arms = scene.arms(t); val before = scene.arms(t - 0.1f); val old = scene.arms(t - 0.2f)
            for (i in balls.indices) {
                val b = balls[i]; b.y -= b.v * dt
                // une main ou un bras en mouvement est-il sur la bulle ? la main est-elle bien dedans ?
                var near = false; var inside = false
                for (k in arms.indices step 3) { val moved = hypot(arms[k] - before[k], arms[k + 1] - before[k + 1]) > 0.006f; if (!moved) continue
                    for (q in listOf(arms, before, old)) if (hypot(q[k] - b.x, q[k + 1] - b.y) < b.r + q[k + 2] + 0.03f) near = true
                    if (k < 6 && hypot(arms[k] - b.x, arms[k + 1] - b.y) < b.r * 0.8f && b.y in y0..(y0 + vh) && b.x in x0..(x0 + vw)) inside = true }
                if (inside && b.inAt < 0f) b.inAt = t
                if (b.inAt >= 0f && !b.counted && t - b.inAt > 0.35f) { b.counted = true; reached++ }        // (manquée)
                val hit = b.y - b.r < y0 + vh && grab.hit(motion, i, b.x / scene.sw * scene.gw, b.y / scene.sh * scene.gh, b.r / scene.sw * scene.gw, (t * 1000).toLong())
                if (hit) { pops++; when0 += t; if (near) { if (!b.counted) { reached++; caught++; if (b.inAt >= 0f) delays += t - b.inAt } } else wrong++ }
                if (hit || b.y < y0 - b.r) { balls[i] = born(false); grab.forget(i) }
            }
            t += dt
        }
        return this
    }
}
