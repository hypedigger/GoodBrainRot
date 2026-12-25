package com.goodbrainrot.app.ui.dino

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * De combien le téléphone s'est-il déplacé ? On connaît déjà son orientation (capteurs) ; et le sol est un plan. Une image
 * suffit alors à dire où tombe chaque point du tapis, et l'image suivante ne peut avoir changé que par trois nombres : les
 * trois composantes du déplacement. On les cherche en faisant coïncider les deux images du sol (moindres carrés, du flou au
 * net), par rapport à une image de référence gardée tant qu'elle reste assez visible : immobile, le téléphone ne dérive pas.
 *
 * Ce que ça vaut : très bien sur un tapis, un parquet, un carrelage ; rien du tout sur un sol uni et brillant ou dans le
 * noir ([trust] tombe alors à zéro et l'on ne bouge plus). La hauteur de départ est supposée ([START]) : si elle est
 * fausse, tout le monde est agrandi ou rétréci du même facteur, sans que rien ne glisse. Aucune image n'est gardée.
 *
 * Kotlin pur, testé avec un sol de synthèse (FloorTrackerTest).
 */
internal class FloorTracker(val w: Int, val h: Int, private val focal: Float) {
    var x = 0f; private set
    var y = START; private set
    var z = 0f; private set
    var trust = 0f; private set
    private var vx = 0f; private var vy = 0f; private var vz = 0f

    /** Une image réduite trois fois : 0 nette, 2 floue. */
    private class Shot(w: Int, h: Int) { val l = Array(3) { FloatArray((w shr it) * (h shr it)) }; val m = FloatArray(9); var x = 0f; var y = 0f; var z = 0f }
    private var key = Shot(w, h); private var now = Shot(w, h); private var hasKey = false
    private val px = FloatArray(MAX); private val pz = FloatArray(MAX); private val kv = Array(3) { FloatArray(MAX) }; private var count = 0
    private val iv = FloatArray(MAX); private val jx = FloatArray(MAX); private val jy = FloatArray(MAX); private val jz = FloatArray(MAX); private val rs = FloatArray(MAX); private val ok = IntArray(MAX)
    private var seen = 0f; private var match = 0f; private var texture = 0f

    /**
     * Rien n'est encore posé : la hauteur reste celle de départ, car c'est elle qui donne l'échelle de tout le reste. Dès que
     * l'œuf est au sol, elle suit le téléphone (un enfant s'accroupit), à condition que l'on voie vraiment le sol.
     */
    fun hold(free: Boolean) { if (free == this.free) return; this.free = free; if (!free) { y = START; vy = 0f; hasKey = false } }
    private var free = false; private var reach = 0.2f; private var rise = 0.06f

    fun reset() { x = 0f; y = START; z = 0f; vx = 0f; vy = 0f; vz = 0f; hasKey = false; trust = 0f }

    /**
     * Nouvelle image : [lum] luminances (0..255, w x h), [m] rotation image -> monde (3x3 en lignes ; image : x à droite, y en
     * bas, z devant), [dt] secondes depuis la précédente.
     */
    fun feed(lum: FloatArray, m: FloatArray, dt: Float) {
        System.arraycopy(m, 0, now.m, 0, 9); blur(lum, now.l[0]); half(now.l[0], w, h, now.l[1]); half(now.l[1], w shr 1, h shr 1, now.l[2])
        if (!hasKey) { keep(); return }
        val gx = x + vx * dt; val gy = y + vy * dt; val gz = z + vz * dt
        // un téléphone lent donne peu d'images : entre deux, on a le droit d'avoir avancé davantage
        reach = (0.20f + 1.6f * max(0f, dt - 0.033f)).coerceAtMost(0.50f); rise = 0.03f + 0.9f * dt
        var good = solve(gx, gy, gz)
        // perdu en prédisant : on réessaie depuis la dernière position sûre
        if (!good) good = solve(x, y, z)
        if (good) {
            val nx = sol[0]; val ny = sol[1]; val nz = sol[2]; val k = 1f / max(dt, 0.008f)
            vx += ((nx - x) * k - vx) * 0.45f; vy += ((ny - y) * k - vy) * 0.45f; vz += ((nz - z) * k - vz) * 0.45f
            x = nx; y = ny; z = nz
            trust += (min(1f, (match - 0.45f) / 0.35f) * min(1f, texture / 5f) - trust) * 0.2f
        } else { vx *= 0.6f; vy *= 0.6f; vz *= 0.6f; trust *= 0.88f
            // perdu : la hauteur revient doucement à l'ordinaire, pour que l'animal garde sa vraie taille
            y += (START - y) * min(1f, dt * 1.5f) }
        val dx = x - key.x; val dz = z - key.z
        if (!good || seen < 0.62f || match < 0.72f || dx * dx + dz * dz > 0.30f * 0.30f * (y * y)) keep()
    }

    /** L'image actuelle devient la référence : on note où tombent ses points sur le sol. */
    private fun keep() {
        val t = key; key = now; now = t; key.x = x; key.y = y; key.z = z; lay()
    }
    /** Où les points de la référence tombent sur le sol. */
    private fun lay() {
        count = 0; val m = key.m; val x = key.x; val y = key.y; val z = key.z; var sum = 0f; var sq = 0f
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            val u = (c + 0.5f) / COLS * w; val v = (r + 0.5f) / ROWS * h; val a = u - w * 0.5f; val b = v - h * 0.5f
            val dx = m[0] * a + m[1] * b + m[2] * focal; val dy = m[3] * a + m[4] * b + m[5] * focal; val dz = m[6] * a + m[7] * b + m[8] * focal; val l = sqrt(dx * dx + dy * dy + dz * dz)
            if (dy > -0.20f * l) continue                         // trop rasant, ou au-dessus de l'horizon
            val s = -y / dy; if (s * l > 3.4f * max(1f, y)) continue
            px[count] = x + dx * s; pz[count] = z + dz * s; var fine = 0f
            for (q in 0..2) { val p = sample(key.l[q], w shr q, h shr q, u / (1 shl q), v / (1 shl q)); kv[q][count] = p; if (q == 0) fine = p }
            sum += fine; sq += fine * fine; count++
        }
        texture = if (count > 40) sqrt(max(0f, sq / count - (sum / count) * (sum / count))) else 0f; hasKey = true
    }

    // ------------------------------------------------------------------ sans gyroscope : la rotation aussi vient de l'image
    /** La rotation image -> monde trouvée par [loose]. */
    val turn = FloatArray(9)
    private val am6 = Array(6) { FloatArray(7) }; private val j6 = FloatArray(6); private val mean6 = FloatArray(6); private val rk = FloatArray(MAX * 6); private val best = FloatArray(3); private val try6 = FloatArray(9); private val e6 = FloatArray(9)
    /**
     * Comme [feed], mais l'orientation n'est qu'une idée de départ ([a], et une seconde, [b]) : on cherche la rotation et le
     * déplacement ensemble. Vu de haut, un tapis les distingue bien : en tournant, le lointain bouge plus que le proche.
     */
    fun loose(lum: FloatArray, a: FloatArray, b: FloatArray?, dt: Float): Boolean {
        System.arraycopy(a, 0, now.m, 0, 9); System.arraycopy(a, 0, turn, 0, 9); blur(lum, now.l[0]); half(now.l[0], w, h, now.l[1]); half(now.l[1], w shr 1, h shr 1, now.l[2])
        if (!hasKey) { keep(); return false }
        reach = (0.20f + 1.6f * max(0f, dt - 0.033f)).coerceAtMost(0.50f); rise = 0.03f + 0.9f * dt
        var good = solve6(x + vx * dt, y + vy * dt, z + vz * dt, a); var m1 = match; var s1 = seen
        if (good) { sol.copyInto(best); try6.copyInto(turn) }
        if ((!good || m1 < 0.90f) && b != null && solve6(x, y, z, b) && (!good || match > m1)) { good = true; m1 = match; s1 = seen; sol.copyInto(best); try6.copyInto(turn) }
        match = m1; seen = s1
        if (good) {
            val k = 1f / max(dt, 0.008f); vx += ((best[0] - x) * k - vx) * 0.45f; vy += ((best[1] - y) * k - vy) * 0.45f; vz += ((best[2] - z) * k - vz) * 0.45f
            x = best[0]; y = best[1]; z = best[2]; trust += (min(1f, (match - 0.45f) / 0.35f) * min(1f, texture / 5f) - trust) * 0.2f
        } else { vx *= 0.6f; vy *= 0.6f; vz *= 0.6f; trust *= 0.88f; y += (START - y) * min(1f, dt * 1.5f) }
        System.arraycopy(turn, 0, now.m, 0, 9); val dx = x - key.x; val dz = z - key.z
        fresh = good && (seen < 0.62f || match < 0.72f || dx * dx + dz * dz > 0.30f * 0.30f * (y * y))
        return good
    }
    private var fresh = false
    /**
     * Le monde se redresse de [c], autour du sol que l'on regarde : ce qui est posé là ne bouge pas dans l'image, c'est l'œil qui
     * change un peu de place. [m] : la rotation finale de l'image ; [lost] : tout reprendre d'ici.
     */
    fun tip(c: FloatArray, m: FloatArray, lost: Boolean) {
        if (!lost) {
            val s = if (turn[5] < -0.25f) -y / turn[5] else 0f; val ox = x + turn[2] * s; val oz = z + turn[8] * s; val oy = y + turn[5] * s
            val dx = x - ox; val dy = y - oy; val dz = z - oz; x = ox + c[0] * dx + c[1] * dy + c[2] * dz; z = oz + c[6] * dx + c[7] * dy + c[8] * dz; y = if (free) (oy + c[3] * dx + c[4] * dy + c[5] * dz).coerceIn(LOW, HIGH) else START
            val ex = key.x - ox; val ey = key.y - oy; val ez = key.z - oz; key.x = ox + c[0] * ex + c[1] * ey + c[2] * ez; key.z = oz + c[6] * ex + c[7] * ey + c[8] * ez; if (free) key.y = oy + c[3] * ex + c[4] * ey + c[5] * ez
        }
        System.arraycopy(m, 0, now.m, 0, 9)
        if (lost || fresh) keep() else { Spin.mul(c, key.m, e6); e6.copyInto(key.m); Spin.tidy(key.m); lay() }
        fresh = false
    }
    /** [solve], avec trois inconnues de plus : une petite rotation du monde autour de l'œil. */
    private fun solve6(x0: Float, y0: Float, z0: Float, start: FloatArray): Boolean {
        val share = count.toFloat() / MAX; if (share < 0.18f || texture < 1.6f) return false
        val lift = free && share > 0.35f; val m = try6; start.copyInto(m); val f = focal; var cx = x0; var cy = y0; var cz = z0; var tx = 0f; var tz = 0f; var ty = 0f
        for (level in 2 downTo 0) {
            val s = 1f / (1 shl level); val lw = w shr level; val lh = h shr level; val img = now.l[level]; val kk = kv[level]
            for (iter in 0 until (if (level == 2) 10 else 5)) {
                var n = 0; var mi = 0f; var mk = 0f; java.util.Arrays.fill(mean6, 0f)
                for (i in 0 until count) {
                    val dx = px[i] - cx; val dy = -cy; val dz = pz[i] - cz
                    val ex = m[0] * dx + m[3] * dy + m[6] * dz; val ey = m[1] * dx + m[4] * dy + m[7] * dz; val ez = m[2] * dx + m[5] * dy + m[8] * dz
                    if (ez < 0.05f) continue
                    val u = (f * ex / ez + w * 0.5f) * s; val v = (f * ey / ez + h * 0.5f) * s
                    if (u < 1.5f || v < 1.5f || u > lw - 2.5f || v > lh - 2.5f) continue
                    val value = sample2(img, lw, u, v); val g = f * s / ez; val ax = gx * g; val ay = gy * g; val az = -(gx * ex + gy * ey) * g / ez
                    // la pente, dans le monde ; puis son effet quand l'œil avance, et quand le monde tourne autour de lui
                    val a = ax * m[0] + ay * m[1] + az * m[2]; val b = ax * m[3] + ay * m[4] + az * m[5]; val c = ax * m[6] + ay * m[7] + az * m[8]; val o = n * 6
                    rk[o] = -a; rk[o + 1] = -b; rk[o + 2] = -c; rk[o + 3] = b * dz - c * dy; rk[o + 4] = c * dx - a * dz; rk[o + 5] = a * dy - b * dx
                    for (q in 0..5) mean6[q] += rk[o + q]; iv[n] = value; ok[n] = i; n++; mi += value; mk += kk[i]
                }
                seen = n.toFloat() / count; if (n < 50 || seen < 0.25f) return false
                mi /= n; mk /= n; for (q in 0..5) mean6[q] /= n.toFloat(); var si = 0f; var sk = 0f; var ik = 0f
                for (q in 0 until n) { val a = iv[q] - mi; val b = kk[ok[q]] - mk; si += a * a; sk += b * b; ik += a * b }
                if (si < 1e-3f || sk < 1e-3f) return false
                match = ik / sqrt(si * sk); val gain = sqrt(sk / si).coerceIn(0.6f, 1.7f); var mean = 0f
                for (q in 0 until n) { val r = gain * (iv[q] - mi) - (kk[ok[q]] - mk); rs[q] = r; mean += abs(r) }
                val hub = 1.4f * mean / n + 0.4f; for (r in am6) java.util.Arrays.fill(r, 0f)
                for (q in 0 until n) {
                    val r = rs[q]; val wt = if (abs(r) <= hub) 1f else hub / abs(r); for (c in 0..5) j6[c] = gain * (rk[q * 6 + c] - mean6[c])
                    for (a in 0..5) { val k = wt * j6[a]; val row = am6[a]; for (b in a..5) row[b] += k * j6[b]; row[6] -= k * r }
                }
                for (a in 1..5) for (b in 0 until a) am6[a][b] = am6[b][a]
                val soft = n * 2f; am6[0][0] += soft; am6[1][1] += soft * 3f; am6[2][2] += soft
                // l'inclinaison de départ vient du mouvement et de la pesanteur : on ne la quitte que si l'image l'exige
                val stiff = n * STIFF; am6[3][3] += stiff; am6[5][5] += stiff; am6[4][4] += stiff * 0.2f; am6[3][6] -= stiff * tx; am6[4][6] -= stiff * 0.2f * ty; am6[5][6] -= stiff * tz
                if (!lift) { for (q in 0..5) { am6[1][q] = 0f; am6[q][1] = 0f }; am6[1][1] = 1f; am6[1][6] = 0f }
                if (!PicturePose.solve(am6, 6)) return false
                cx += am6[0][6].coerceIn(-0.12f, 0.12f); cy = (cy + am6[1][6].coerceIn(-0.08f, 0.08f)).coerceIn(LOW, HIGH); cz += am6[2][6].coerceIn(-0.12f, 0.12f)
                val a = am6[3][6].coerceIn(-0.1f, 0.1f); val b = am6[4][6].coerceIn(-0.1f, 0.1f); val c = am6[5][6].coerceIn(-0.1f, 0.1f); tx += a; ty += b; tz += c
                Spin.exp(a, b, c, e6); Spin.mul(e6, m, r6); r6.copyInto(m)
                var all = 0f; for (q in 0..5) all += abs(am6[q][6]); if (all < 0.0006f) break
            }
        }
        sol[0] = cx; sol[1] = cy; sol[2] = cz; val jump = (cx - x) * (cx - x) + (cy - y) * (cy - y) + (cz - z) * (cz - z)
        return match > 0.55f && jump < reach * reach && abs(cy - y) < rise && abs(tx) + abs(ty) + abs(tz) < 0.35f
    }
    private val r6 = FloatArray(9)

    private val sol = FloatArray(3); private val am = Array(3) { FloatArray(4) }; private var gx = 0f; private var gy = 0f
    /** Fait coïncider l'image actuelle avec la référence, en partant de cette position. */
    private fun solve(x0: Float, y0: Float, z0: Float): Boolean {
        // trop peu de sol dans l'image : ce que l'on voit est un mur ou un meuble, mieux vaut ne pas bouger
        val share = count.toFloat() / MAX; if (share < 0.18f || texture < 1.6f) return false
        val lift = free && share > 0.35f
        var cx = x0; var cy = y0; var cz = z0; val m = now.m; val f = focal
        for (level in 2 downTo 0) {
            val s = 1f / (1 shl level); val lw = w shr level; val lh = h shr level; val img = now.l[level]; val kk = kv[level]
            for (iter in 0 until (if (level == 2) 8 else 5)) {
                var n = 0; var mi = 0f; var mk = 0f; var ma = 0f; var mb = 0f; var mc = 0f
                for (i in 0 until count) {
                    val dx = px[i] - cx; val dy = -cy; val dz = pz[i] - cz
                    val ex = m[0] * dx + m[3] * dy + m[6] * dz; val ey = m[1] * dx + m[4] * dy + m[7] * dz; val ez = m[2] * dx + m[5] * dy + m[8] * dz
                    if (ez < 0.05f) continue
                    val u = (f * ex / ez + w * 0.5f) * s; val v = (f * ey / ez + h * 0.5f) * s
                    if (u < 1.5f || v < 1.5f || u > lw - 2.5f || v > lh - 2.5f) continue
                    val value = sample2(img, lw, u, v)
                    // d(u, v) / d(position), par la perspective, puis par la rotation
                    val g = f * s / ez; val ax = gx * g; val ay = gy * g; val az = -(gx * ex + gy * ey) * g / ez
                    val a = -(ax * m[0] + ay * m[1] + az * m[2]); val b = -(ax * m[3] + ay * m[4] + az * m[5]); val c = -(ax * m[6] + ay * m[7] + az * m[8])
                    iv[n] = value; jx[n] = a; jy[n] = b; jz[n] = c; ok[n] = i; n++; mi += value; mk += kk[i]; ma += a; mb += b; mc += c
                }
                seen = n.toFloat() / count; if (n < 50 || seen < 0.25f) return false
                mi /= n; mk /= n; ma /= n; mb /= n; mc /= n; var si = 0f; var sk = 0f; var ik = 0f
                for (q in 0 until n) { val a = iv[q] - mi; val b = kk[ok[q]] - mk; si += a * a; sk += b * b; ik += a * b }
                if (si < 1e-3f || sk < 1e-3f) return false
                match = ik / sqrt(si * sk); val gain = sqrt(sk / si).coerceIn(0.6f, 1.7f); var mean = 0f
                for (q in 0 until n) { val r = gain * (iv[q] - mi) - (kk[ok[q]] - mk); rs[q] = r; mean += abs(r) }
                val hub = 1.4f * mean / n + 0.4f
                for (r in am) java.util.Arrays.fill(r, 0f)
                for (q in 0 until n) {
                    val r = rs[q]; val wt = if (abs(r) <= hub) 1f else hub / abs(r); val a = gain * (jx[q] - ma); val b = gain * (jy[q] - mb); val c = gain * (jz[q] - mc)
                    am[0][0] += wt * a * a; am[0][1] += wt * a * b; am[0][2] += wt * a * c; am[1][1] += wt * b * b; am[1][2] += wt * b * c; am[2][2] += wt * c * c; am[0][3] -= wt * a * r; am[1][3] -= wt * b * r; am[2][3] -= wt * c * r
                }
                am[1][0] = am[0][1]; am[2][0] = am[0][2]; am[2][1] = am[1][2]
                // la hauteur change peu : elle ne bouge que si l'image l'exige vraiment
                val soft = n * 2f; am[0][0] += soft; am[2][2] += soft; am[1][1] += soft * 3f; if (!lift) { am[0][1] = 0f; am[1][0] = 0f; am[1][2] = 0f; am[2][1] = 0f; am[1][3] = 0f }
                if (!gauss()) return false
                cx += am[0][3].coerceIn(-0.12f, 0.12f); cy = (cy + am[1][3].coerceIn(-0.08f, 0.08f)).coerceIn(LOW, HIGH); cz += am[2][3].coerceIn(-0.12f, 0.12f)
                if (abs(am[0][3]) + abs(am[1][3]) + abs(am[2][3]) < 0.0004f) break
            }
        }
        sol[0] = cx; sol[1] = cy; sol[2] = cz
        val jump = (cx - x) * (cx - x) + (cy - y) * (cy - y) + (cz - z) * (cz - z)
        return match > 0.5f && jump < reach * reach && abs(cy - y) < rise
    }
    private fun gauss(): Boolean {
        for (i in 0..2) {
            var p = i; for (r in i + 1..2) if (abs(am[r][i]) > abs(am[p][i])) p = r
            if (abs(am[p][i]) < 1e-6f) return false
            if (p != i) { val t = am[p]; am[p] = am[i]; am[i] = t }
            for (r in 0..2) if (r != i) { val k = am[r][i] / am[i][i]; for (c in i..3) am[r][c] -= k * am[i][c] }
        }
        for (i in 0..2) am[i][3] /= am[i][i]
        return true
    }

    private fun sample(a: FloatArray, lw: Int, lh: Int, u: Float, v: Float): Float {
        val x = (u - 0.5f).coerceIn(0f, lw - 1.001f); val y = (v - 0.5f).coerceIn(0f, lh - 1.001f); val i = x.toInt(); val j = y.toInt(); val fx = x - i; val fy = y - j; val o = j * lw + i
        return (a[o] * (1 - fx) + a[o + 1] * fx) * (1 - fy) + (a[o + lw] * (1 - fx) + a[o + lw + 1] * fx) * fy
    }
    /** Valeur et pente ([gx], [gy]) de l'image à cet endroit. */
    private fun sample2(a: FloatArray, lw: Int, u: Float, v: Float): Float {
        val x = u - 0.5f; val y = v - 0.5f; val i = x.toInt(); val j = y.toInt(); val fx = x - i; val fy = y - j; val o = j * lw + i
        val p = a[o]; val q = a[o + 1]; val r = a[o + lw]; val s = a[o + lw + 1]
        gx = (q - p) * (1 - fy) + (s - r) * fy; gy = (r - p) * (1 - fx) + (s - q) * fx
        return (p * (1 - fx) + q * fx) * (1 - fy) + (r * (1 - fx) + s * fx) * fy
    }
    private fun blur(a: FloatArray, out: FloatArray) {
        for (j in 0 until h) { val u = max(0, j - 1) * w; val c = j * w; val d = min(h - 1, j + 1) * w
            for (i in 0 until w) { val l = max(0, i - 1); val r = min(w - 1, i + 1)
                out[c + i] = (a[u + l] + a[u + r] + a[d + l] + a[d + r] + 2f * (a[u + i] + a[d + i] + a[c + l] + a[c + r]) + 4f * a[c + i]) / 16f } }
    }
    private fun half(a: FloatArray, lw: Int, lh: Int, out: FloatArray) {
        val hw = lw shr 1; for (j in 0 until (lh shr 1)) for (i in 0 until hw) { val o = j * 2 * lw + i * 2; out[j * hw + i] = (a[o] + a[o + 1] + a[o + lw] + a[o + lw + 1]) * 0.25f }
    }

    companion object {
        /** Hauteur supposée du téléphone dans les mains d'un enfant debout. */
        const val START = 1.05f
        /** Accroupi, ou bras levés : au-delà, c'est la mesure qui se trompe. */
        private const val LOW = 0.50f; private const val HIGH = 1.65f
        private const val STIFF = 40f
        private const val COLS = 32; private const val ROWS = 26; private const val MAX = COLS * ROWS
    }
}
