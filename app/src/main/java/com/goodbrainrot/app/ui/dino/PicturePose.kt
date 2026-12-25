package com.goodbrainrot.app.ui.dino

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Petites rotations, matrices 3x3 en lignes. */
internal object Spin {
    fun mul(a: FloatArray, b: FloatArray, out: FloatArray) { for (r in 0..2) for (c in 0..2) out[r * 3 + c] = a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c] }
    /** a x (b retournée) : le retour d'une rotation est sa transposée. */
    fun mulT(a: FloatArray, b: FloatArray, out: FloatArray) { for (r in 0..2) for (c in 0..2) out[r * 3 + c] = a[r * 3] * b[c * 3] + a[r * 3 + 1] * b[c * 3 + 1] + a[r * 3 + 2] * b[c * 3 + 2] }
    fun tMul(a: FloatArray, b: FloatArray, out: FloatArray) { for (r in 0..2) for (c in 0..2) out[r * 3 + c] = a[r] * b[c] + a[3 + r] * b[3 + c] + a[6 + r] * b[6 + c] }
    /** La rotation de l'angle |(x, y, z)| autour de cet axe. */
    fun exp(x: Float, y: Float, z: Float, out: FloatArray) {
        val t = sqrt(x * x + y * y + z * z); val s = if (t < 1e-5f) 1f else sin(t) / t; val k = if (t < 1e-3f) 0.5f else (1f - cos(t)) / (t * t)
        out[0] = 1f - k * (y * y + z * z); out[1] = k * x * y - s * z; out[2] = k * x * z + s * y
        out[3] = k * x * y + s * z; out[4] = 1f - k * (x * x + z * z); out[5] = k * y * z - s * x
        out[6] = k * x * z - s * y; out[7] = k * y * z + s * x; out[8] = 1f - k * (x * x + y * y)
    }
    /** L'inverse de [exp], jusqu'à un quart de tour. */
    fun log(m: FloatArray, out: FloatArray) {
        val x = (m[7] - m[5]) * 0.5f; val y = (m[2] - m[6]) * 0.5f; val z = (m[3] - m[1]) * 0.5f; val s = sqrt(x * x + y * y + z * z); val k = if (s < 1e-4f) 1f else asin(min(1f, s)) / s
        out[0] = x * k; out[1] = y * k; out[2] = z * k
    }
    /** Efface les erreurs d'arrondi accumulées. */
    fun tidy(m: FloatArray) {
        var l = 1f / sqrt(m[3] * m[3] + m[4] * m[4] + m[5] * m[5]); for (i in 3..5) m[i] *= l
        val d = m[0] * m[3] + m[1] * m[4] + m[2] * m[5]; for (i in 0..2) m[i] -= d * m[3 + i]; l = 1f / sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]); for (i in 0..2) m[i] *= l
        m[6] = m[1] * m[5] - m[2] * m[4]; m[7] = m[2] * m[3] - m[0] * m[5]; m[8] = m[0] * m[4] - m[1] * m[3]
    }
}

/**
 * Le fil à plomb : où est le haut, d'après le seul accéléromètre. Il ne bouge pas quand la tablette est tenue tranquille, suit
 * vite un vrai mouvement, et se méfie des secousses. Chaque réponse garde son instant, pour aller avec la bonne image.
 */
internal class Plumb {
    private val times = LongArray(N); private val ups = FloatArray(N * 4); private var last = -1; private var filled = 0
    private val quick = FloatArray(3); private val up = FloatArray(3); private var calm = 0f

    @Synchronized fun clear() { last = -1; filled = 0; calm = 0f }
    @Synchronized fun feed(t: Long, ax: Float, ay: Float, az: Float) {
        val g = sqrt(ax * ax + ay * ay + az * az); if (g < 2f || g.isNaN()) return
        if (filled == 0) { quick[0] = ax / g; quick[1] = ay / g; quick[2] = az / g; quick.copyInto(up) }
        else {
            val dt = ((t - times[last]) / 1e9f).coerceIn(0.001f, 0.1f); val q = 1f - exp(-dt / 0.06f)
            quick[0] += (ax / g - quick[0]) * q; quick[1] += (ay / g - quick[1]) * q; quick[2] += (az / g - quick[2]) * q
            val l = 1f / max(0.1f, sqrt(quick[0] * quick[0] + quick[1] * quick[1] + quick[2] * quick[2])); var off = 0f; for (i in 0..2) { val d = quick[i] * l - up[i]; off += d * d }; off = sqrt(off) / RAD
            // secoué : ce que l'on mesure n'est plus seulement la pesanteur
            val shake = (g - 9.81f) / 1.3f; val sure = exp(-shake * shake)
            val rate = (1.2f + 13f * (off / 3f).coerceIn(0f, 1f)) * min(1f, (off / 0.5f) * (off / 0.5f)) * (0.15f + 0.85f * sure); val k = 1f - exp(-dt * rate)
            for (i in 0..2) up[i] += (quick[i] * l - up[i]) * k
            val n = 1f / sqrt(up[0] * up[0] + up[1] * up[1] + up[2] * up[2]); for (i in 0..2) up[i] *= n
            calm += (sure * (1f - off / 4f).coerceIn(0f, 1f) - calm) * (1f - exp(-dt / 0.25f))
        }
        last = (last + 1) % N; times[last] = t; ups[last * 4] = up[0]; ups[last * 4 + 1] = up[1]; ups[last * 4 + 2] = up[2]; ups[last * 4 + 3] = calm; if (filled < N) filled++
    }
    /** Le haut à l'instant [t] (axes du téléphone), puis sa sûreté, 0..1. Faux : rien n'est encore mesuré. */
    @Synchronized fun at(t: Long, out: FloatArray): Boolean {
        if (filled == 0) return false
        var b = last; var a = last; var n = 0; while (n < filled - 1 && times[a] > t) { b = a; a = (a - 1 + N) % N; n++ }
        val k = if (times[b] > times[a]) ((t - times[a]).toFloat() / (times[b] - times[a])).coerceIn(0f, 1f) else 0f
        for (i in 0..3) out[i] = ups[a * 4 + i] * (1f - k) + ups[b * 4 + i] * k
        return true
    }
    private companion object { const val N = 128 }
}

/**
 * Où est la caméra, sans gyroscope (la plupart des tablettes). L'image sert de gyroscope : d'une vue à l'autre, on cherche la
 * rotation ET le déplacement qui font coïncider les deux images du sol ([FloorTracker.loose]) ; ce qui est posé sur le tapis y
 * reste donc collé par construction. Le fil à plomb ([Plumb]) corrige lentement ce qui dérive. Quand on ne voit pas de sol,
 * l'image entière dit de combien on a tourné ; quand elle est toute unie, on ne tourne plus à plat, et seule la pesanteur parle.
 *
 * Kotlin pur, testé avec un sol de synthèse (DinoTest). Même repère que le reste : mètres, sol à y = 0, y vers le haut.
 */
internal class PicturePose(val w: Int, val h: Int, private val focal: Float) {
    private val floor = FloorTracker(w, h, focal); val trust get() = floor.trust
    /** Nombre d'images lues. */
    @Volatile var count = 0; private set
    private val m = FloatArray(9); private val before = FloatArray(9); private val guess = FloatArray(9); private val wide = FloatArray(9); private val t0 = FloatArray(9); private val t1 = FloatArray(9)
    private val speed = FloatArray(3); private val step = FloatArray(3); private var seenAt = 0L

    // ---- les positions récentes, chacune avec l'instant de son image
    private val times = LongArray(N); private val rots = FloatArray(N * 9); private val eyes = FloatArray(N * 3); private var last = -1; private var filled = 0
    private val ra = FloatArray(9); private val rb = FloatArray(9); private val rl = FloatArray(3)
    private fun note(t: Long) = synchronized(times) { last = (last + 1) % N; times[last] = t; m.copyInto(rots, last * 9); eyes[last * 3] = floor.x; eyes[last * 3 + 1] = floor.y; eyes[last * 3 + 2] = floor.z; if (filled < N) filled++; count++ }
    /** Rotation image -> monde et position de l'œil à l'instant [t], prolongées d'un vingtième de seconde au plus. */
    fun at(t: Long, rot: FloatArray, eye: FloatArray): Boolean = synchronized(times) {
        if (filled == 0) return false
        var b = last; var a = last; var n = 0; while (n < filled - 1 && (a == b || times[a] > t)) { b = a; a = (a - 1 + N) % N; n++ }
        val gap = times[b] - times[a]; val k = if (gap <= 0L) 0f else (min(t, times[b] + 50_000_000L) - times[a]).toFloat().div(gap).coerceIn(0f, 2f)
        for (i in 0..8) { ra[i] = rots[a * 9 + i]; rb[i] = rots[b * 9 + i] }
        Spin.tMul(ra, rb, rot); Spin.log(rot, rl); Spin.exp(rl[0] * k, rl[1] * k, rl[2] * k, rb); Spin.mul(ra, rb, rot)
        for (i in 0..2) eye[i] = eyes[a * 3 + i] + (eyes[b * 3 + i] - eyes[a * 3 + i]) * k
        return true
    }

    /**
     * Nouvelle image vue à l'instant [time] : [up] le haut dans les axes de l'image (x à droite, y en bas, z devant), [sure] sa
     * sûreté (0..1 ; négative : personne ne le mesure, c'est l'inclinaison habituelle).
     */
    fun feed(lum: FloatArray, up: FloatArray, sure: Float, time: Long, placed: Boolean) {
        val dt = if (seenAt == 0L) 0.033f else ((time - seenAt) / 1e9f).coerceIn(0.005f, 0.25f); val first = seenAt == 0L; seenAt = time
        glance.look(lum); floor.hold(placed)
        if (first) { stand(up, m); floor.loose(lum, m, null, dt); m.copyInto(before); note(time); return }
        m.copyInto(before)
        // deux idées de départ : le mouvement continue ; ou bien l'image entière a tourné
        Spin.exp(-speed[0] * dt, -speed[1] * dt, -speed[2] * dt, t0); Spin.mul(before, t0, guess)
        for (i in 0..2) step[i] = speed[i] * dt
        val turned = glance.turn(step); if (turned) { Spin.exp(-step[0], -step[1], -step[2], t0); Spin.mul(before, t0, wide) }
        var good = floor.loose(lum, guess, if (turned) wide else null, dt)
        if (good) { floor.turn.copyInto(m); if (sure >= 0f && lean(up) > (if (sure > 0.6f) 7f else 14f)) good = false }
        if (!good) (if (turned) wide else before).copyInto(m)
        Spin.tidy(m)
        // la vitesse de rotation, vue de l'image
        Spin.tMul(m, before, t1); Spin.log(t1, rl2); val q = if (good || turned) 0.55f else 0.4f; for (i in 0..2) speed[i] += ((if (good || turned) rl2[i] / dt else 0f) - speed[i]) * q
        // le fil à plomb : tout doucement tant que le sol nous tient, vite sinon
        val off = lean(up); val rate = if (sure < 0f) (if (good) 0.1f else 0.8f) else if (good) 0.10f + 0.55f * sure else 9f; var k = min(1f, dt * rate); if (off > 25f) k = 1f else if (good) k = min(k, 4f * dt / max(0.01f, off))
        Spin.exp(ax[0] * k, ax[1] * k, ax[2] * k, t0); Spin.mul(t0, m, t1); t1.copyInto(m); Spin.tidy(m); floor.tip(t0, m, !good)
        note(time)
    }
    private val rl2 = FloatArray(3); private val ax = FloatArray(3)
    /** De combien de degrés notre haut s'écarte de celui-ci ; [ax] : la rotation du monde qui le redresse. */
    private fun lean(up: FloatArray): Float {
        val x = m[0] * up[0] + m[1] * up[1] + m[2] * up[2]; val y = m[3] * up[0] + m[4] * up[1] + m[5] * up[2]; val z = m[6] * up[0] + m[7] * up[1] + m[8] * up[2]
        // (x, y, z) doit devenir (0, 1, 0)
        val s = sqrt(x * x + z * z); val a = kotlin.math.atan2(s, y); val k = if (s < 1e-5f) 0f else a / s; ax[0] = -z * k; ax[1] = 0f; ax[2] = x * k
        return a / RAD
    }
    /** Debout pour la première fois : le haut est connu, et « devant » est là où l'on regarde. */
    private fun stand(up: FloatArray, out: FloatArray) {
        val flat = 1f - up[2] * up[2] > 0.02f; var x = if (flat) -up[0] * up[2] else up[0] * up[1]; var y = if (flat) -up[1] * up[2] else up[1] * up[1] - 1f; var z = if (flat) 1f - up[2] * up[2] else up[2] * up[1]
        val l = 1f / sqrt(x * x + y * y + z * z); x *= l; y *= l; z *= l
        for (i in 0..2) out[3 + i] = up[i]; out[6] = -x; out[7] = -y; out[8] = -z
        out[0] = out[4] * out[8] - out[5] * out[7]; out[1] = out[5] * out[6] - out[3] * out[8]; out[2] = out[3] * out[7] - out[4] * out[6]
    }

    private val glance = Glance(w, h, focal)
    /** L'image entière, très réduite : de combien a-t-elle tourné depuis la précédente ? */
    private class Glance(private val w: Int, private val h: Int, private val focal: Float) {
        private var now = Array(2) { FloatArray((w shr (it + 2)) * (h shr (it + 2))) }; private var old = Array(2) { FloatArray(now[it].size) }; private var seen = 0
        private val a = Array(3) { FloatArray(4) }
        fun look(lum: FloatArray) {
            val t = old; old = now; now = t; seen++
            for (q in 0..1) { val s = 4 shl q; val lw = w / s; val o = now[q]; if (q == 0) for (j in 0 until h / s) for (i in 0 until lw) { var v = 0f; for (b in 0 until s) for (c in 0 until s) v += lum[(j * s + b) * w + i * s + c]; o[j * lw + i] = v / (s * s) }
                else { val p = now[0]; val pw = w / 4; for (j in 0 until h / s) for (i in 0 until lw) { val e = j * 2 * pw + i * 2; o[j * lw + i] = (p[e] + p[e + 1] + p[e + pw] + p[e + pw + 1]) * 0.25f } } }
        }
        /** Affine [t] (rotation, vue de l'image : ancien -> nouveau). Faux : l'image est unie, ou n'a plus rien à voir. */
        fun turn(t: FloatArray): Boolean {
            if (seen < 2) return false
            var match = 0f; val r = FloatArray(9); val e = FloatArray(9)
            for (q in 1 downTo 0) { val s = 4 shl q; val lw = w / s; val lh = h / s; val img = now[q]; val ref = old[q]; val f = focal / s
                for (iter in 0 until (if (q == 1) 10 else 6)) {
                    Spin.exp(t[0], t[1], t[2], r); var n = 0; var mi = 0f; var mk = 0f; var si = 0f; var sk = 0f; var ik = 0f
                    for (pass in 0..1) {
                        if (pass == 1) { if (n < lw * lh / 3) return false; mi /= n; mk /= n; for (c in a) java.util.Arrays.fill(c, 0f) }
                        for (j in 0 until lh) for (i in 0 until lw) {
                            val dx = i + 0.5f - lw * 0.5f; val dy = j + 0.5f - lh * 0.5f
                            val ex = r[0] * dx + r[1] * dy + r[2] * f; val ey = r[3] * dx + r[4] * dy + r[5] * f; val ez = r[6] * dx + r[7] * dy + r[8] * f; if (ez < 0.2f * f) continue
                            val x = f * ex / ez + lw * 0.5f - 0.5f; val y = f * ey / ez + lh * 0.5f - 0.5f; if (x < 0f || y < 0f || x > lw - 1.01f || y > lh - 1.01f) continue
                            val u = x.toInt(); val v = y.toInt(); val fx = x - u; val fy = y - v; val o = v * lw + u; val p0 = img[o]; val p1 = img[o + 1]; val p2 = img[o + lw]; val p3 = img[o + lw + 1]
                            val value = (p0 * (1 - fx) + p1 * fx) * (1 - fy) + (p2 * (1 - fx) + p3 * fx) * fy; val k = ref[j * lw + i]
                            if (pass == 0) { n++; mi += value; mk += k; continue }
                            val gx = (p1 - p0) * (1 - fy) + (p3 - p2) * fy; val gy = (p2 - p0) * (1 - fx) + (p3 - p1) * fx
                            val g = f / ez; val vx = gx * g; val vy = gy * g; val vz = -(vx * ex + vy * ey) / ez
                            val j0 = ey * vz - ez * vy; val j1 = ez * vx - ex * vz; val j2 = ex * vy - ey * vx
                            val da = value - mi; val db = k - mk; si += da * da; sk += db * db; ik += da * db; val d = da - db; val wt = if (abs(d) < 8f) 1f else 8f / abs(d)
                            a[0][0] += wt * j0 * j0; a[0][1] += wt * j0 * j1; a[0][2] += wt * j0 * j2; a[1][1] += wt * j1 * j1; a[1][2] += wt * j1 * j2; a[2][2] += wt * j2 * j2; a[0][3] -= wt * j0 * d; a[1][3] -= wt * j1 * d; a[2][3] -= wt * j2 * d
                        }
                    }
                    if (sk < n * 2.2f || si < n * 2.2f) return false
                    match = ik / sqrt(si * sk); a[1][0] = a[0][1]; a[2][0] = a[0][2]; a[2][1] = a[1][2]; for (c in 0..2) a[c][c] += n * 1f
                    if (!solve(a, 3)) return false
                    // la nouvelle correction s'ajoute après la rotation déjà trouvée
                    Spin.exp(a[0][3].coerceIn(-0.12f, 0.12f), a[1][3].coerceIn(-0.12f, 0.12f), a[2][3].coerceIn(-0.12f, 0.12f), e); val c = FloatArray(9); Spin.mul(e, r, c); Spin.log(c, t)
                    if (abs(a[0][3]) + abs(a[1][3]) + abs(a[2][3]) < 0.0004f) break
                }
            }
            return match > 0.6f
        }
    }

    companion object {
        private const val N = 24
        /** Système de [n] équations : la solution dans la dernière colonne. */
        fun solve(a: Array<FloatArray>, n: Int): Boolean {
            for (i in 0 until n) {
                var p = i; for (r in i + 1 until n) if (abs(a[r][i]) > abs(a[p][i])) p = r
                if (abs(a[p][i]) < 1e-6f) return false
                if (p != i) { val t = a[p]; a[p] = a[i]; a[i] = t }
                for (r in 0 until n) if (r != i) { val k = a[r][i] / a[i][i]; for (c in i..n) a[r][c] -= k * a[i][c] }
            }
            for (i in 0 until n) a[i][n] /= a[i][i]
            return true
        }
    }
}
