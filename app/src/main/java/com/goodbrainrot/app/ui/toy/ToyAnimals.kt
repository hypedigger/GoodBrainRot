package com.goodbrainrot.app.ui.toy

import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.sstep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Les animaux-jouets : grosse tête, petit corps, bras et jambes souples. Tout est calculé ; un animal = une allure
// ([AnimalLook]), ses maillages ([ToyAnimal]) et, à chaque image, une posture ([Pose]).
// ===========================================================================

internal fun rgb(c: Long): FloatArray = floatArrayOf(((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f)
internal fun MB.paint(c: FloatArray, k: Float = 1f, ao: Float = 1f) = col(c[0] * k, c[1] * k, c[2] * k, ao)
internal fun MB.paintMix(a: FloatArray, b: FloatArray, t: Float, ao: Float = 1f) = col(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, ao)

/**
 * Galet : ellipsoïde un peu carré ([e] = 2 rond … 3 galbé), aminci vers le haut ([taper] 0..1) ; [color](dx, dy, dz) règle
 * la couleur courante selon la direction depuis le centre.
 */
internal fun MB.pebble(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, lat: Int = 16, lon: Int = 22, e: Float = 2.25f, taper: Float = 0f, color: ((Float, Float, Float) -> Unit)? = null) {
    val rows = lat + 1; val cols = lon + 1
    val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3)
    val cl = if (color != null) FloatArray(rows * cols * 4) else null
    for (i in 0 until rows) {
        val ph = i.toFloat() / lat * PI.toFloat()
        for (j in 0 until cols) {
            val th = j.toFloat() / lon * 2f * PI.toFloat()
            val dx = sin(ph) * cos(th); val dy = -cos(ph); val dz = sin(ph) * sin(th)
            val f = (abs(dx).pow(e) + abs(dy).pow(e) + abs(dz).pow(e)).pow(-1f / e)
            val w = 1f - taper * (dy * 0.5f + 0.5f)
            val k = i * cols + j
            p[k * 3] = cx + dx * f * rx * w; p[k * 3 + 1] = cy + dy * f * ry; p[k * 3 + 2] = cz + dz * f * rz * w
            ref[k * 3] = dx / rx; ref[k * 3 + 1] = dy / ry; ref[k * 3 + 2] = dz / rz
            if (cl != null) { color!!.invoke(dx, dy, dz); cl[k * 4] = cr; cl[k * 4 + 1] = cg; cl[k * 4 + 2] = cb; cl[k * 4 + 3] = ca }
        }
    }
    grid(rows, cols, p, uv, ref, cl, true)
}

/** Profil arrondi passant par ces points (Catmull-Rom), pour une révolution lisse. */
internal fun smoothProfile(ys: FloatArray, rs: FloatArray, n: Int): Pair<FloatArray, FloatArray> {
    val oy = FloatArray(n + 1); val or = FloatArray(n + 1); val last = ys.size - 1
    fun c(a: FloatArray, i: Int, t: Float): Float {
        val p0 = a[max(0, i - 1)]; val p1 = a[i]; val p2 = a[minOf(last, i + 1)]; val p3 = a[minOf(last, i + 2)]
        return 0.5f * (2f * p1 + (p2 - p0) * t + (2f * p0 - 5f * p1 + 4f * p2 - p3) * t * t + (3f * p1 - p0 - 3f * p2 + p3) * t * t * t)
    }
    for (k in 0..n) { val x = k.toFloat() / n * last; val i = minOf(last - 1, x.toInt()); oy[k] = c(ys, i, x - i); or[k] = max(0f, c(rs, i, x - i)) }
    return oy to or
}
/** Révolution lisse, couleur courante (ou [color](angle 0..1, hauteur 0..1)). */
internal fun MB.turned(ys: FloatArray, rs: FloatArray, seg: Int = 28, n: Int = 28, color: ((Float, Float) -> Unit)? = null) {
    val (y, r) = smoothProfile(ys, rs, n); lathe(y, r, seg, null, color)
}
/** Cylindre à bords adoucis, axe vertical, posé sur [y0]. */
internal fun MB.drum(cx: Float, y0: Float, cz: Float, r: Float, h: Float, bev: Float = 0.012f, seg: Int = 32, color: ((Float, Float) -> Unit)? = null) {
    push(); translate(cx, y0, cz)
    val b = minOf(bev, h * 0.45f, r * 0.45f)
    lathe(floatArrayOf(0f, 0f, b * 0.3f, b, h - b, h - b * 0.3f, h, h), floatArrayOf(0f, r - b, r - b * 0.3f, r, r, r - b * 0.3f, r - b, 0f), seg, null, color)
    pop()
}
/** Pavé à arêtes rondes (demi-dimensions). */
internal fun MB.brick(cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float, r: Float = 0.02f) {
    // six faces découpées en grille : les bords sont tirés sur une sphère de rayon r
    val b = minOf(r, hx * 0.95f, minOf(hy, hz) * 0.95f)
    for (f in 0 until 6) {
        val n = 7
        val p = FloatArray(n * n * 3); val uv = FloatArray(n * n * 2); val ref = FloatArray(n * n * 3)
        for (i in 0 until n) for (j in 0 until n) {
            fun g(k: Int) = floatArrayOf(-1f, -0.72f, -0.38f, 0f, 0.38f, 0.72f, 1f)[k]
            val a = g(i); val c = g(j)
            val v = when (f) { 0 -> floatArrayOf(1f, a, c); 1 -> floatArrayOf(-1f, a, c); 2 -> floatArrayOf(a, 1f, c); 3 -> floatArrayOf(a, -1f, c); 4 -> floatArrayOf(a, c, 1f); else -> floatArrayOf(a, c, -1f) }
            // les anneaux du bord (1 et 0,72) forment l'arrondi ; le reste est plat
            val h = floatArrayOf(hx, hy, hz); val q = FloatArray(3); val nn = FloatArray(3)
            for (k in 0..2) {
                val s = if (v[k] < 0f) -1f else 1f; val m = abs(v[k])
                val inner = h[k] - b
                val flat = when { m >= 0.999f -> 1f; m > 0.7f -> 0.45f; else -> 0f }
                q[k] = if (m > 0.7f) s * inner else v[k] / 0.72f * inner
                nn[k] = s * flat
            }
            val l = sqrt(nn[0] * nn[0] + nn[1] * nn[1] + nn[2] * nn[2]).coerceAtLeast(1e-5f)
            val o = (i * n + j) * 3
            for (k in 0..2) { p[o + k] = floatArrayOf(cx, cy, cz)[k] + q[k] + nn[k] / l * b; ref[o + k] = nn[k] / l }
        }
        grid(n, n, p, uv, ref, null, false)
    }
}

internal enum class Ears { ROUND, POINTY, LONG, FROG, SMALL }
internal enum class Mark { NONE, STRIPE, MASK, PATCHES }

/** L'allure d'un animal : pelage, seconde couleur (museau, ventre), vêtement, oreilles, marque, queue. */
internal class AnimalLook(
    val coat: Long, val face: Long, val ears: Ears, val mark: Mark = Mark.NONE, val shirt: Long = 0, val tail: Boolean = false, val tailTip: Long = 0,
    val inner: Long = 0xFFB7A8, val size: Float = 1f, val bow: Long = 0
)

internal class ToyAnimal(val look: AnimalLook, detail: Int = 2) {
    val coat = rgb(look.coat); val face = rgb(look.face)
    val sleeve = if (look.shirt != 0L) rgb(look.shirt) else coat
    val frog = look.ears == Ears.FROG
    val body: SMesh; val head: SMesh; val ear: SMesh; val eyes: SMesh; val happy: SMesh; val mouth: SMesh; val sing: SMesh; val hand: SMesh; val foot: SMesh; val tip: SMesh?
    /** Rayons de la tête ; hauteur des yeux ; attache des oreilles. */
    val hrx = if (frog) 0.47f else 0.44f; val hry = if (frog) 0.33f else 0.385f; val hrz = if (frog) 0.40f else 0.395f
    val eyeY = if (frog) 0.30f else 0.02f

    init {
        val b = MB()
        val blush = rgb(0xFF7F86); val ink = rgb(0x17121A); val white = floatArrayOf(1f, 1f, 1f); val k = if (detail >= 2) 1f else 0.5f
        // ---- corps : poire, ventre clair, pull
        b.mat(0.34f) {
            b.turned(floatArrayOf(0.10f, 0.12f, 0.22f, 0.38f, 0.54f, 0.68f, 0.80f, 0.84f), floatArrayOf(0f, 0.15f, 0.255f, 0.29f, 0.262f, 0.20f, 0.14f, 0f), (40 * k).toInt(), (34 * k).toInt()) { u, v ->
                val z = sin(u * 6.2831853f); val x = cos(u * 6.2831853f); val y = 0.10f + v * 0.74f
                val belly = sstep(0.35f, 0.62f, z) * (1f - sstep(0.24f, 0.34f, abs(y - 0.40f)))
                b.paintMix(coat, face, belly, 0.55f + 0.45f * sstep(0.02f, 0.30f, v) * (1f - 0.55f * sstep(0.80f, 1f, v)))
                if (look.shirt != 0L) {
                    val s = sleeve
                    if (v > 0.36f) b.paint(s, if (v < 0.40f || (v > 0.90f)) 0.80f else 1f, 1f - 0.5f * sstep(0.84f, 1f, v))
                }
                @Suppress("UNUSED_EXPRESSION") x
            }
        }
        if (look.bow != 0L) b.mat(0.6f) {
            val c = rgb(look.bow); b.paint(c)
            for (s in intArrayOf(-1, 1)) { b.push(); b.translate(s * 0.075f, 0.735f, 0.205f); b.rotate(s * 14f, 0f, 0f, 1f); b.pebble(0f, 0f, 0f, 0.072f, 0.052f, 0.03f, 10, 14); b.pop() }
            b.paint(c, 0.8f); b.pebble(0f, 0.735f, 0.222f, 0.026f, 0.028f, 0.026f, 8, 10)
        }
        body = b.build(); b.clear()

        // ---- tête, centrée à l'origine
        fun near(x: Float, y: Float, z: Float, cx: Float, cy: Float, cz: Float) = sqrt((x - cx).pow(2) + (y - cy).pow(2) + (z - cz).pow(2))
        b.mat(0.36f) {
            b.pebble(0f, 0f, 0f, hrx, hry, hrz, (52 * k).toInt(), (68 * k).toInt(), 2.3f) { x, y, z ->
                var t = 0f
                when (look.mark) {
                    Mark.STRIPE -> t = (1f - sstep(0.10f, 0.135f, abs(x) - 0.10f * max(0f, y))) * sstep(-0.05f, 0.1f, z + 0.9f * max(0f, y) - 0.2f)
                    Mark.MASK -> t = sstep(0.0f, 0.05f, -y - 0.02f + 0.24f * abs(x)) * sstep(0.0f, 0.10f, z + 0.10f)
                    Mark.PATCHES -> t = 1f - sstep(0.21f, 0.25f, near(abs(x), y * 0.85f, z, 0.42f, 0.02f, 0.88f))
                    Mark.NONE -> if (frog) t = sstep(0.0f, 0.12f, -y - 0.16f) * sstep(-0.3f, 0.1f, z)
                }
                val m = if (look.mark == Mark.PATCHES) rgb(0x3A3440) else face
                b.paintMix(coat, m, t, 1f - 0.35f * sstep(0.55f, 1f, -y))
                val c = 1f - sstep(0.05f, 0.19f, near(abs(x), y, z, 0.66f, -0.26f, 0.70f))
                if (c > 0f) b.col(b.cr + (blush[0] - b.cr) * c * 0.75f, b.cg + (blush[1] - b.cg) * c * 0.75f, b.cb + (blush[2] - b.cb) * c * 0.75f, b.ca)
            }
        }
        if (frog) b.mat(0.36f) { for (s in intArrayOf(-1, 1)) { b.paint(coat); b.pebble(s * 0.215f, 0.29f, 0.10f, 0.135f, 0.13f, 0.13f, 16, 20) } }
        else {
            b.mat(0.34f) { b.paint(face); b.pebble(0f, -0.115f, 0.315f, 0.175f, 0.125f, 0.115f, 18, 24, 2.2f) }
            b.mat(0.95f) { b.paint(ink, 1.6f); b.pebble(0f, -0.052f, 0.418f, 0.048f, 0.032f, 0.030f, 10, 14, 2.3f) }
        }
        head = b.build(); b.clear()

        // ---- yeux (pivot à leur hauteur : ils clignent en s'aplatissant)
        val ex = if (frog) 0.215f else 0.180f; val ez = if (frog) 0.218f else 0.352f
        fun eyeBase(s: Int) { b.push(); b.translate(s * ex, 0f, ez); if (!frog) b.rotate(s * 22f, 0f, 1f, 0f) }
        for (s in intArrayOf(-1, 1)) {
            eyeBase(s)
            if (frog) b.mat(0.8f) { b.paint(white); b.pebble(0f, 0f, 0f, 0.092f, 0.096f, 0.035f, 12, 18) }
            val z0 = if (frog) 0.022f else 0f
            b.mat(1f) { b.paint(ink); b.pebble(0f, 0f, z0, 0.056f, 0.072f, 0.034f, 14, 18) }
            b.mat(1f, 0.55f) { b.paint(white); b.pebble(0.017f - s * 0.004f, 0.027f, z0 + 0.027f, 0.018f, 0.020f, 0.009f, 8, 10); b.pebble(-0.019f, -0.024f, z0 + 0.027f, 0.009f, 0.010f, 0.006f, 6, 8) }
            b.pop()
        }
        eyes = b.build(); b.clear()
        // yeux qui rient : deux petits arcs
        for (s in intArrayOf(-1, 1)) {
            eyeBase(s)
            b.mat(0.9f) { b.paint(ink); for (q in 0 until 10) {
                fun a(i: Int) = PI.toFloat() * (0.08f + 0.84f * i / 10f)
                b.tube(cos(a(q)) * 0.062f, sin(a(q)) * 0.056f - 0.02f, 0.014f, cos(a(q + 1)) * 0.062f, sin(a(q + 1)) * 0.056f - 0.02f, 0.014f, 0.0135f, 0.0135f, 8) } }
            b.pop()
        }
        happy = b.build(); b.clear()

        // ---- bouches : sourire fermé, bouche qui chante (pivot sur sa lèvre du haut)
        val mz = if (frog) 0.395f else 0.424f; val my = if (frog) -0.07f else -0.112f; val mw = if (frog) 0.17f else 0.058f
        b.mat(0.7f) {
            b.paint(ink, 1.5f)
            if (frog) for (q in 0 until 12) {
                fun x(i: Int) = (i / 6f - 1f) * mw
                fun y(i: Int) = my - 0.055f * (1f - (i / 6f - 1f).pow(2))
                fun z(i: Int) = mz - 0.028f * (i / 6f - 1f).pow(2) * 2f
                b.tube(x(q), y(q), z(q), x(q + 1), y(q + 1), z(q + 1), 0.010f, 0.010f, 8) }
            else for (s in intArrayOf(-1, 1)) for (q in 0 until 7) {
                fun a(i: Int) = PI.toFloat() * (1f + i / 7f)
                fun x(i: Int) = s * (mw * 0.5f + cos(a(i)) * mw * 0.5f)
                fun y(i: Int) = my + sin(a(i)) * 0.034f
                b.tube(x(q), y(q), mz - abs(x(q)) * 0.12f, x(q + 1), y(q + 1), mz - abs(x(q + 1)) * 0.12f, 0.0095f, 0.0095f, 8) }
        }
        mouth = b.build(); b.clear()
        b.mat(0.6f) {
            val dark = rgb(0x8C2233); val tongue = rgb(0xFF7C88); val w = if (frog) 0.12f else 0.066f
            b.pebble(0f, -0.045f, 0f, w, 0.062f, 0.035f, 12, 18) { _, y, _ -> b.paintMix(dark, tongue, sstep(0.25f, 0.55f, -y)) }
        }
        sing = b.build(); b.clear()

        // ---- oreille (droite ; attache à l'origine)
        val inn = rgb(look.inner)
        b.mat(0.32f) {
            fun shade(x: Float, y: Float, z: Float, r: Float) { val t = sstep(0.35f, 0.5f, z) * (1f - sstep(r, r + 0.12f, sqrt(x * x + y * y))); b.paintMix(coat, inn, t, 0.75f + 0.25f * sstep(-0.8f, 0f, y)) }
            when (look.ears) {
                Ears.ROUND, Ears.FROG -> b.pebble(0f, 0.09f, 0f, 0.142f, 0.142f, 0.066f, 22, 30) { x, y, z -> shade(x, y, z, 0.62f) }
                Ears.SMALL -> b.pebble(0f, 0.06f, 0f, 0.09f, 0.10f, 0.05f, 18, 24) { x, y, z -> shade(x, y, z, 0.58f) }
                Ears.POINTY -> b.pebble(0f, 0.12f, 0f, 0.155f, 0.21f, 0.075f, 24, 30, 2.0f, 0.78f) { x, y, z -> shade(x, y * 0.8f, z, 0.60f); if (y > 0.62f) b.paintMix(floatArrayOf(b.cr, b.cg, b.cb), rgb(0x4A3036), sstep(0.62f, 0.8f, y), 1f) }
                Ears.LONG -> b.pebble(0f, 0.27f, 0f, 0.098f, 0.32f, 0.052f, 30, 26, 2.3f, 0.12f) { x, y, z -> shade(x * 1.1f, y * 0.72f, z, 0.60f) }
            }
        }
        ear = b.build(); b.clear()

        b.mat(0.34f) { b.paint(if (look.mark == Mark.MASK) rgb(0x4A3036) else if (look.mark == Mark.STRIPE) face else coat); b.pebble(0f, 0f, 0f, 0.090f, 0.084f, 0.088f, 14, 18) }
        hand = b.build(); b.clear()
        b.mat(0.34f) { b.paint(if (look.mark == Mark.MASK) rgb(0x4A3036) else coat, 1f, 0.8f); b.pebble(0f, 0.055f, 0.045f, 0.105f, 0.062f, 0.150f, 14, 20, 2.4f) }
        foot = b.build(); b.clear()
        tip = if (look.tail) { b.mat(0.3f) { b.paint(if (look.tailTip != 0L) rgb(look.tailTip) else coat); b.pebble(0f, 0f, 0f, 0.115f, 0.17f, 0.115f, 16, 20, 2.1f, 0.5f) }; b.build().also { b.clear() } } else null
    }
}

/** Posture d'un animal pour une image ; les mains visent un point du monde. */
internal class Pose {
    var x = 0f; var y = 0f; var z = 0f; var yaw = 0f; var size = 1f
    var lean = 0f; var roll = 0f; var squash = 1f; var hop = 0f
    var headYaw = 0f; var headPitch = 0f; var headRoll = 0f
    /** Yeux : 1 ouverts … 0 fermés ; rire ; bouche ouverte 0..1 ; oreilles rabattues par l'élan (degrés). */
    var blink = 1f; var happy = false; var sing = 0f; var earSwing = 0f; var tail = 0f
    val lh = FloatArray(3); val rh = FloatArray(3)          // main gauche (x négatif à l'écran quand il fait face), main droite
    var sit = false; var legs = true
    val root = FloatArray(16); val body = FloatArray(16); val head = FloatArray(16)
    private val m = FloatArray(16); private val a = FloatArray(4); private val c = FloatArray(4)

    /** Repère où tient l'animal (cabine, vaisseau), ou null : le monde. */
    var base: FloatArray? = null

    /** Calcule les repères (avant de viser avec les mains). */
    fun solve(h: ToyAnimal) {
        base?.let { System.arraycopy(it, 0, root, 0, 16) } ?: Matrix.setIdentityM(root, 0); Matrix.translateM(root, 0, x, y + hop, z); Matrix.rotateM(root, 0, yaw, 0f, 1f, 0f); Matrix.scaleM(root, 0, size, size, size)
        System.arraycopy(root, 0, body, 0, 16)
        Matrix.translateM(body, 0, 0f, 0.16f, 0f); Matrix.rotateM(body, 0, lean, 1f, 0f, 0f); Matrix.rotateM(body, 0, roll, 0f, 0f, 1f)
        val s = 1f / sqrt(squash); Matrix.scaleM(body, 0, s, squash, s); Matrix.translateM(body, 0, 0f, -0.16f, 0f)
        System.arraycopy(body, 0, head, 0, 16)
        Matrix.translateM(head, 0, 0f, 0.74f, 0.01f); Matrix.scaleM(head, 0, 1f / s, 1f / squash, 1f / s)
        Matrix.rotateM(head, 0, headYaw, 0f, 1f, 0f); Matrix.rotateM(head, 0, headPitch, 1f, 0f, 0f); Matrix.rotateM(head, 0, headRoll, 0f, 0f, 1f)
        Matrix.translateM(head, 0, 0f, if (h.frog) 0.29f else 0.33f, 0.02f)
    }
    fun point(mat: FloatArray, px: Float, py: Float, pz: Float, out: FloatArray) {
        a[0] = px; a[1] = py; a[2] = pz; a[3] = 1f; Matrix.multiplyMV(c, 0, mat, 0, a, 0); out[0] = c[0]; out[1] = c[1]; out[2] = c[2]
    }
    private val sh = FloatArray(3); private val el = FloatArray(3); private val od = FloatArray(3)

    /** Ajoute l'animal à l'image. [balls] : range deux boules d'ombre de contact à partir du rang [ball] (ou -1). [suit] : sa combinaison (tout sauf la tête). */
    fun draw(s: ToyScene, h: ToyAnimal, balls: FloatArray? = null, ball: Int = -1, mirrored: Boolean = true, suit: ToyAnimal = h) {
        s.put(suit.body, body, 0.45f, mirrored = mirrored); s.put(h.head, head, 0.5f, mirrored = mirrored)
        // oreilles
        for (k in intArrayOf(-1, 1)) {
            if (h.frog) break
            System.arraycopy(head, 0, m, 0, 16)
            when (h.look.ears) {
                Ears.LONG -> { Matrix.translateM(m, 0, k * 0.17f, 0.30f, -0.02f); Matrix.rotateM(m, 0, -k * (23f + earSwing * 0.9f), 0f, 0f, 1f); Matrix.rotateM(m, 0, -6f - earSwing * 0.8f, 1f, 0f, 0f) }
                Ears.POINTY -> { Matrix.translateM(m, 0, k * 0.27f, 0.24f, 0f); Matrix.rotateM(m, 0, -k * (20f + earSwing * 0.3f), 0f, 0f, 1f); Matrix.rotateM(m, 0, k * 10f, 0f, 1f, 0f) }
                else -> { Matrix.translateM(m, 0, k * 0.305f, 0.235f, -0.02f); Matrix.rotateM(m, 0, -k * (38f + earSwing * 0.3f), 0f, 0f, 1f) }
            }
            Matrix.scaleM(m, 0, k.toFloat(), 1f, 1f)
            s.put(h.ear, m, 0.7f, mirrored = mirrored)
        }
        // visage
        System.arraycopy(head, 0, m, 0, 16); Matrix.translateM(m, 0, 0f, h.eyeY, 0f)
        if (happy) s.put(h.happy, m, 0f, false, mirrored) else { Matrix.scaleM(m, 0, 1f, max(0.08f, blink), 1f); s.put(h.eyes, m, 0f, false, mirrored) }
        if (sing > 0.08f) {
            System.arraycopy(head, 0, m, 0, 16); Matrix.translateM(m, 0, 0f, if (h.frog) -0.06f else -0.112f, if (h.frog) 0.375f else 0.405f)
            Matrix.scaleM(m, 0, 0.8f + 0.25f * sing, sing, 1f); s.put(h.sing, m, 0.3f, false, mirrored)
        } else s.put(h.mouth, head, 0f, false, mirrored)
        // bras : une courbe souple de l'épaule à la main
        for (k in 0..1) {
            val sd = if (k == 0) -1f else 1f; val t = if (k == 0) lh else rh
            point(body, sd * 0.185f, 0.655f, 0.03f, sh)
            val dx = t[0] - sh[0]; val dy = t[1] - sh[1]; val dz = t[2] - sh[2]; val d = sqrt(dx * dx + dy * dy + dz * dz)
            val len = 0.50f * size; val slack = sqrt(max(0.004f, len * len - d * d)) * 0.62f
            // le coude tombe vers le bas et l'extérieur du corps
            point(body, sd * 0.80f, 0.10f, -0.15f, od); val ox = od[0] - sh[0]; val oy = od[1] - sh[1]; val oz = od[2] - sh[2]; val ol = sqrt(ox * ox + oy * oy + oz * oz)
            el[0] = (sh[0] + t[0]) / 2f + ox / ol * slack; el[1] = (sh[1] + t[1]) / 2f + oy / ol * slack; el[2] = (sh[2] + t[2]) / 2f + oz / ol * slack
            s.hose(sh[0], sh[1], sh[2], el[0], el[1], el[2], t[0], t[1], t[2], 0.088f * size, 0.064f * size, suit.sleeve, 0.34f, mirrored)
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, t[0], t[1], t[2]); Matrix.scaleM(m, 0, size, size, size); s.put(suit.hand, m, 0.5f, mirrored = mirrored)
        }
        // jambes et pieds
        if (legs) for (k in intArrayOf(-1, 1)) {
            point(body, k * 0.125f, 0.22f, 0f, sh)
            if (sit) { point(root, k * 0.19f, 0.10f, 0.34f, el); point(root, k * 0.20f, 0.02f, 0.33f, od) } else { point(root, k * 0.14f, 0.12f, 0.02f, el); point(root, k * 0.135f, 0.045f, 0.01f, od) }
            s.hose(sh[0], sh[1], sh[2], el[0], el[1], el[2], od[0], od[1] + 0.03f * size, od[2], 0.105f * size, 0.080f * size, suit.coat, 0.34f, mirrored)
            System.arraycopy(root, 0, m, 0, 16); Matrix.translateM(m, 0, k * (if (sit) 0.20f else 0.135f), -hop / size, if (sit) 0.33f else 0.0f); Matrix.rotateM(m, 0, k * 12f, 0f, 1f, 0f)
            s.put(suit.foot, m, 0.4f, mirrored = mirrored)
        }
        // queue
        h.tip?.let { mesh ->
            point(body, 0f, 0.24f, -0.24f, sh); point(body, 0.18f * tail, 0.20f, -0.52f, el); point(body, 0.42f * tail, 0.60f, -0.58f, od)
            s.hose(sh[0], sh[1], sh[2], el[0], el[1], el[2], od[0], od[1], od[2], 0.06f * size, 0.125f * size, h.coat, 0.3f, mirrored)
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, od[0], od[1], od[2]); Matrix.rotateM(m, 0, -tail * 25f, 0f, 0f, 1f); Matrix.scaleM(m, 0, size, size, size); s.put(mesh, m, 0.5f, mirrored = mirrored)
        }
        if (balls != null && ball >= 0) {
            point(body, 0f, 0.38f, 0f, sh); for (q in 0..2) balls[ball * 4 + q] = sh[q]; balls[ball * 4 + 3] = 0.27f * size
            point(head, 0f, 0f, 0f, sh); for (q in 0..2) balls[ball * 4 + 4 + q] = sh[q]; balls[ball * 4 + 7] = 0.39f * size
        }
    }
}
