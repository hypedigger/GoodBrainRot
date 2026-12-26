package com.goodbrainrot.app.ui.ball

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Particules du jeu : bassin fixe, aucune allocation par image. Tout est à l'échelle de la boule, qui change sans arrêt. */
internal class BallFx {
    companion object {
        const val N = 1500
        const val PUFF = 0; const val SPARK = 1; const val RING = 2; const val CONFETTI = 3; const val FLAKE = 4; const val GLOW = 5
        val PARTY = intArrayOf(0xFF4D5E, 0xFFC92E, 0x2FB8FF, 0x41CF6B, 0xFF7AB8, 0xA66BFF)
        val BRIGHT = intArrayOf(0xFF6A7A, 0xFFD65A, 0x63D0FF, 0x7CF09A, 0xFF9AD0, 0xC39BFF)
        val SHELL = intArrayOf(0xFF3355, 0xFFB020, 0x2FA6FF, 0x35E072, 0xFF4FB4, 0x9A58FF)
    }
    private val x = FloatArray(N); private val y = FloatArray(N); private val z = FloatArray(N)
    private val vx = FloatArray(N); private val vy = FloatArray(N); private val vz = FloatArray(N)
    private val life = FloatArray(N); private val full = FloatArray(N); private val s0 = FloatArray(N); private val s1 = FloatArray(N)
    private val rot = FloatArray(N); private val spin = FloatArray(N); private val col = IntArray(N); private val al = FloatArray(N)
    private val grav = FloatArray(N); private val drag = FloatArray(N); private val kind = IntArray(N); private val floor = BooleanArray(N)
    private var at = 0
    val rnd = Random(11)
    private fun f() = rnd.nextFloat(); private fun u() = rnd.nextFloat() * 2f - 1f

    fun clear() { life.fill(0f) }
    fun add(k: Int, px: Float, py: Float, pz: Float, ax: Float, ay: Float, az: Float, t: Float, a: Float, b: Float, c: Int, alpha: Float, g: Float, d: Float, ground: Boolean = false) {
        var i = at; var n = 0; while (life[i] > 0f && n < 40) { i = (i + 1) % N; n++ }
        at = (i + 1) % N; kind[i] = k; x[i] = px; y[i] = py; z[i] = pz; vx[i] = ax; vy[i] = ay; vz[i] = az; life[i] = t; full[i] = t; s0[i] = a; s1[i] = b
        rot[i] = f() * TWO_PI; spin[i] = u() * 7f; col[i] = c; al[i] = alpha; grav[i] = g; drag[i] = d; floor[i] = ground
    }

    private var shine = 0f
    /** Les trouvailles qu'on n'a pas encore scintillent de loin. */
    fun twinkle(o: BallObjects, town: ToyPlan, dt: Float) {
        shine -= dt; if (shine > 0f) return; shine = 0.16f
        for (i in town.rares) {
            if (i < 0 || o.state[i] != BallObjects.WORLD) continue
            val k = town.book.ALL[o.kind[i]]; val s = o.scale[i]; val a = f() * TWO_PI; val w = max(k.hx, k.hz) * s * (0.5f + 0.6f * f()); val y = k.h * s * (0.25f + 0.85f * f()); val b = 0.10f + 0.10f * k.size * s
            add(SPARK, o.x[i] + cos(a) * w, y, o.z[i] + sin(a) * w, 0f, b * 1.4f, 0f, 0.95f, b * 0.35f, b * 1.5f, if (f() < 0.5f) 0xFFE9A0 else 0xFFFFFF, 1f, 0f, 0.4f)
        }
    }

    fun step(dt: Float) {
        for (i in 0 until N) {
            if (life[i] <= 0f) continue
            life[i] -= dt; val k = exp(-drag[i] * dt)
            vx[i] *= k; vz[i] *= k; vy[i] = vy[i] * k - grav[i] * dt
            x[i] += vx[i] * dt; y[i] += vy[i] * dt; z[i] += vz[i] * dt; rot[i] += spin[i] * dt
            if (floor[i] && y[i] < s0[i]) { y[i] = s0[i]; vy[i] = -vy[i] * 0.35f; vx[i] *= 0.6f; vz[i] *= 0.6f }
        }
    }

    /** Remplit [out] (12 flottants par particule) ; renvoie leur nombre. */
    fun fill(out: FloatArray, from: Int, cap: Int): Int {
        var n = from
        for (i in 0 until N) {
            if (life[i] <= 0f || n >= cap) continue
            val t = 1f - life[i] / full[i]; val o = n * 12
            out[o] = x[i]; out[o + 1] = y[i]; out[o + 2] = z[i]; out[o + 3] = s0[i] + (s1[i] - s0[i]) * (1f - (1f - t) * (1f - t))
            out[o + 4] = kind[i].toFloat(); out[o + 5] = if (kind[i] == SPARK || kind[i] == RING) rot[i] * 0.2f else rot[i]
            out[o + 6] = if (kind[i] == CONFETTI) 0.15f + 0.85f * kotlin.math.abs(cos(rot[i] * 2.3f)) else 1f; out[o + 7] = 0f
            color(out, o + 8, col[i], al[i] * min(1f, life[i] / full[i] * 2.2f) * min(1f, t * 12f + 0.3f)); n++
        }
        return n
    }
    fun color(out: FloatArray, o: Int, c: Int, a: Float) { out[o] = ((c shr 16) and 255) / 255f; out[o + 1] = ((c shr 8) and 255) / 255f; out[o + 2] = (c and 255) / 255f; out[o + 3] = a }

    // ------------------------------------------------------------------ recettes ([r] : rayon de la boule)
    /** Quelque chose se colle en (px, py, pz) : petites étoiles et pépites de sa couleur. */
    fun pop(px: Float, py: Float, pz: Float, r: Float, size: Float, c: Int) {
        val k = max(size, r * 0.12f); val n = if (size > 0.3f * r) 9 else 4
        for (i in 0 until n) add(if (i % 3 == 0) SPARK else FLAKE, px, py, pz, u() * 5f * k, (0.6f + f()) * 5f * k, u() * 5f * k, 0.35f + 0.3f * f(), k * (if (i % 3 == 0) 0.55f else 0.13f), k * 0.05f, if (i % 3 == 0) 0xFFF1B0 else c, 1f, 12f * k, 1.5f)
        if (size > 0.35f * r) add(RING, px, py, pz, 0f, 0f, 0f, 0.35f, k * 0.4f, k * 2.2f, 0xFFF3C4, 0.55f, 0f, 0f)
    }
    /** Poussière que la boule soulève en roulant. */
    fun dust(px: Float, pz: Float, r: Float, c: Int) = add(PUFF, px + u() * r * 0.4f, r * 0.12f, pz + u() * r * 0.4f, u() * r * 0.5f, r * (0.2f + 0.3f * f()), u() * r * 0.5f, 0.5f + 0.4f * f(), r * 0.10f, r * 0.42f, c, 0.22f, 0f, 1.5f)
    fun bump(px: Float, py: Float, pz: Float, r: Float) { for (i in 0..5) add(SPARK, px, py, pz, u() * 3f * r, f() * 3f * r, u() * 3f * r, 0.35f, r * 0.28f, r * 0.05f, 0xFFFFFF, 0.9f, 4f * r, 1f) }
    /** Un palier de taille : un grand anneau et une gerbe. */
    fun grow(px: Float, py: Float, pz: Float, r: Float) {
        for (k in 0..1) add(RING, px, py, pz, 0f, 0f, 0f, 0.7f + 0.25f * k, r * 0.9f, r * (3.2f + k), if (k == 0) 0xFFE9A0 else 0x9BE8FF, 0.7f, 0f, 0f)
        for (i in 0 until 34) { val a = f() * TWO_PI; val e = f() * 1.4f; val v = r * (5f + 4f * f()); add(if (i % 2 == 0) CONFETTI else SPARK, px, py, pz, cos(a) * cos(e) * v, sin(e) * v + r * 2f, sin(a) * cos(e) * v, 0.9f + 0.6f * f(), r * (if (i % 2 == 0) 0.085f else 0.32f), r * 0.05f, PARTY[i % 6], 1f, 9f * r, 1.3f) }
    }
    fun confetti(px: Float, py: Float, pz: Float, r: Float, n: Int) { for (i in 0 until n) add(CONFETTI, px + u() * r * 3f, py + f() * r, pz + u() * r * 3f, u() * r, -r * (0.2f + 0.4f * f()), u() * r, 3f + 2f * f(), r * 0.075f, r * 0.075f, PARTY[i % 6], 1f, 0.5f * r, 0.9f) }
    fun snow(px: Float, py: Float, pz: Float, r: Float, n: Int) { for (i in 0 until n) add(FLAKE, px + u() * r * 5f, py + r * 3f * f(), pz + u() * r * 5f, u() * r * 0.4f, -r * (0.7f + 0.5f * f()), u() * r * 0.4f, 4f, r * (0.02f + 0.035f * f()), r * 0.03f, 0xFFFFFF, 0.9f, 0f, 0f) }
    fun snowBurst(px: Float, py: Float, pz: Float, r: Float) { for (i in 0 until 46) { val a = f() * TWO_PI; val v = r * (2.5f + 3f * f()); add(if (i % 4 == 0) PUFF else FLAKE, px + cos(a) * r * 0.7f, py, pz + sin(a) * r * 0.7f, cos(a) * v, r * (0.8f + 2.2f * f()), sin(a) * v, 0.7f + 0.6f * f(), r * (if (i % 4 == 0) 0.25f else 0.05f), r * (if (i % 4 == 0) 0.9f else 0.04f), 0xFFFFFF, if (i % 4 == 0) 0.4f else 1f, 6f * r, 1f) } }

    /** Une fusée qui éclate : sphère, cœur ou étoile d'étincelles, face à la caméra ([rx, rz] : sa droite). */
    fun shell(px: Float, py: Float, pz: Float, r: Float, shape: Int, c: Int, rx: Float, rz: Float) {
        val c2 = SHELL[rnd.nextInt(6)]; val n = 96
        add(GLOW, px, py, pz, 0f, 0f, 0f, 0.55f, r * 1.6f, r * 0.4f, 0xFFFFFF, 0.9f, 0f, 0f)
        for (i in 0 until n) {
            val a = i * TWO_PI / n; val v = r * 2.7f
            if (shape == 0) { val t = 1f - 2f * (i + 0.5f) / n; val q = sqrt(1f - t * t); val b = i * 2.4f; val w = v * (0.9f + 0.15f * f()); add(GLOW, px, py, pz, cos(b) * q * w, t * w, sin(b) * q * w, 1.5f + 0.7f * f(), r * 0.21f, r * 0.08f, if (i % 3 == 0) c2 else c, 1f, r * 0.7f, 2.0f); if (i % 2 == 0) add(GLOW, px, py, pz, cos(b) * q * w * 0.62f, t * w * 0.62f, sin(b) * q * w * 0.62f, 1.1f + 0.5f * f(), r * 0.15f, r * 0.05f, c2, 0.9f, r * 0.7f, 2.0f) }
            else {
                var hx: Float; var hy: Float
                if (shape == 1) { val s = sin(a); hx = s * s * s; hy = (13f * cos(a) - 5f * cos(2 * a) - 2f * cos(3 * a) - cos(4 * a)) / 16f }
                else { val p = a / TWO_PI * 5f; val k = p - p.toInt(); val i0 = p.toInt(); val a0 = i0 * TWO_PI / 5f; val m = if (k < 0.5f) k * 2f else 2f - k * 2f; val a1 = if (k < 0.5f) a0 else a0 + TWO_PI / 5f; val am = a0 + TWO_PI / 10f; hx = sin(a1) * (1f - m) + sin(am) * 0.45f * m; hy = cos(a1) * (1f - m) + cos(am) * 0.45f * m }
                add(GLOW, px, py, pz, hx * v * rx, hy * v, hx * v * rz, 1.7f + 0.3f * f(), r * 0.21f, r * 0.08f, if (i % 6 == 0) 0xFFFFFF else c, 1f, r * 0.55f, 2.0f); if (i % 2 == 0) add(GLOW, px, py, pz, hx * v * rx * 0.72f, hy * v * 0.72f, hx * v * rz * 0.72f, 1.3f + 0.4f * f(), r * 0.14f, r * 0.04f, c2, 0.8f, r * 0.55f, 2.0f)
            }
        }
    }
}
