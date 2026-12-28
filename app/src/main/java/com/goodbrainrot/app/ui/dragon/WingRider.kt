package com.goodbrainrot.app.ui.dragon

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Le cavalier : ses formes viennent de scripts/make_dragon_riders.py ; ici, sa façon de se tenir en selle, ses bras qui gardent les
// rênes, ses cheveux dans le vent et sa cape, une vraie étoffe tirée par l'air. Tout est calculé à chaque image, sans rien allouer.
// ===========================================================================
internal object Riders {
    /** Qui monte le dragon : 0 l'ancien enfant (dans dragon.bin), 1 le chevalier du ciel, 2 le cavalier du nord, 3 le cavalier des runes. */
    const val CHOICE = 3
    /** Pour les essais : `adb shell setprop log.tag.WingRider2 VERBOSE` met le cavalier 2 en selle (relancer l'appli). */
    val which: Int by lazy { (1..3).firstOrNull { android.util.Log.isLoggable("WingRider$it", android.util.Log.VERBOSE) } ?: CHOICE }

    private fun pal(vararg c: Int) = FloatArray(64).also { a -> for (i in c.indices) { val q = lin(c[i]); for (k in 0..2) a[i * 4 + k] = q[k] } }
    // peau, cheveux, métal, garniture, cuir, second cuir, étoffe, fourrure, corne, iris, cape, lumière, seconde étoffe, sombre, plaque gravée, bout des poils
    val COATS: List<FloatArray> = listOf(
        pal(0xE0A680, 0x7A4524, 0x98A4B2, 0xD8A548, 0x4A3022, 0x6E472B, 0x27324E, 0xB9A58C, 0xF3EDDE, 0x3E7FA8, 0xA32B22, 0x7FE4FF, 0x7A1E1E, 0x120D0B, 0x9FAAB8, 0x6A5644),
        pal(0xE2A883, 0xC4682A, 0x858C94, 0xB98A4A, 0x5A3823, 0x7A5030, 0x5C6660, 0xB6A78E, 0xE9DDC2, 0x4E8A5C, 0xC8B794, 0xFFC873, 0x7C3B26, 0x120D0B, 0x8E959C, 0x5C4A3A),
        pal(0xD9A98C, 0xDCD6E4, 0xC9D2DE, 0xC8D4E4, 0x3C3448, 0x54486A, 0x3B4F78, 0xB9A58C, 0xEDEAF2, 0x7A5CC0, 0x3A2F7A, 0x7CF2FF, 0x2C2A58, 0x120D14, 0xA6D2EC, 0x6A5644))
    /** Les teintes de la cape selon la couleur du dragon : toujours détachées de son dos. Fond, puis doublure ou second ton. */
    private val CLOAKS = arrayOf(
        intArrayOf(0x8E1C1C, 0xD8A548, 0x2A5A9C, 0xE0B25A, 0xA0283A, 0xE8C878, 0xC98A1E, 0x7A2A20, 0x23607A, 0xE8D8A8),
        intArrayOf(0xCDBB98, 0x8A2A1E, 0xD8CDB4, 0x2F5D7E, 0xB4552C, 0xF0E0C0, 0xDCC898, 0x8E3A2A, 0x4A6650, 0xEAD9B0),
        intArrayOf(0x34286E, 0xC9BCE8, 0x1F4A66, 0xBFE4E6, 0x4A2A70, 0xE6D0F0, 0xB9B4DC, 0x6A7CC8, 0x2C3A7A, 0xCBD6F4))
    private val cape = FloatArray(8)
    fun cape(kind: Int, look: Int): FloatArray { val c = CLOAKS[kind - 1]; for (j in 0..1) { val v = c[(look % 5) * 2 + j]; for (k in 0..2) { val q = ((v shr (16 - 8 * k)) and 255) / 255f; cape[j * 4 + k] = q * q * (0.7f + 0.3f * q) } }; return cape }
}

/** Les os du cavalier, dans l'ordre du fichier : d'abord six os du dragon, que le harnais suit. */
internal object K {
    const val DRAGON = 6; const val TORSO = 6; const val BUST = 7; const val HEAD = 8; const val ARM = 9; const val FORE = 10; const val HAND = 11; const val LEFT = 3; const val HAIR = 15; const val SEW = 23; const val GRIP = 33; const val COUNT = 35
    /** La cape : cinq points de large, huit de long, et un rang de plus tout autour pour que la surface passe par les bords. */
    const val NU = 5; const val NV = 8; const val SHEET = COUNT * 3; const val ALL = SHEET + (NU + 2) * (NV + 2)
    val FROM = intArrayOf(B.CHEST, B.HIPS, B.NECK, B.NECK + 1, B.SIDE + B.ARM, B.SIDE + B.PER + B.ARM)
}

/** La coupe d'une cape : longueur, demi-largeur en haut et en bas, poids (0 : plume, 1 : laine épaisse), plis. */
internal class Cut(val long: Float, val top: Float, val hem: Float, val heavy: Float, val folds: Float, val depth: Float)

internal class Rider(val m: Beast, val kind: Int) {
    val cut = CUTS[kind - 1]; val bones = Bones(m); /** Os et cape, trois ou une ligne de quatre nombres chacun, dans le monde pour les os, dans la selle pour la cape. */
    val out = FloatArray(K.ALL * 4)
    private val loc = FloatArray(m.bones * 12); private val sx = FloatArray(4); private val sy = FloatArray(4); private var py = 0f; private var pp = 0f; private var clock = 0f; private var wind = 0f; private var first = true; private var one = 0f; private var both = 0f; private var side = 0
    private val p = FloatArray(N * 3); private val o = FloatArray(N * 3); private val was = FloatArray(12); private var vx = 0f; private var vy = 0f; private var vz = 0f; private val still = floatArrayOf(0f, 0f, 0f, 1f)
    private val rowLen = cut.long / (K.NV - 1); private val half = FloatArray(K.NV) { val v = it / (K.NV - 1f); mix(cut.top, cut.hem, kotlin.math.sqrt(v) * 0.55f + v * 0.45f) }

    /** Une image : [d] a déjà pris sa pose. [speed] : mètres par seconde. */
    fun step(d: Flight, speed: Float, dt: Float) {
        clock += dt; if (first) { py = d.yaw; pp = d.pitch; wind = sat(speed / 24f) }; val blow = sat(speed / 24f) * (1f - 0.8f * d.perch); wind = approach(wind, blow, 2.2f, dt)
        var yw = d.yaw - py; while (yw > PI_F) yw -= TAU_F; while (yw < -PI_F) yw += TAU_F; val ry = (yw / max(dt, 1e-3f)).coerceIn(-2.5f, 2.5f); val rp = ((d.pitch - pp) / max(dt, 1e-3f)).coerceIn(-2.5f, 2.5f); py = d.yaw; pp = d.pitch
        for (i in 0..3) { sx[i] = approach(sx[i], if (i == 0) ry * 0.22f + d.roll * 0.20f else sx[i - 1], 9f, dt); sy[i] = approach(sy[i], if (i == 0) -rp * 0.16f - d.push * 0.09f * cos(d.phase) else sy[i - 1], 9f, dt) }
        // un anneau : le poing levé, d'un côté puis de l'autre ; la fête : les deux bras
        val full = d.joy > 0.9f; if (d.arms < 0.02f && one < 0.02f) side = 1 - side; one = approach(one, if (full) 0f else d.arms, 12f, dt); both = approach(both, if (full) d.arms else 0f, 12f, dt)
        pose(d); val n = m.bones; val b = d.bones.out; val a = bones.out
        for (i in 0 until K.DRAGON) System.arraycopy(b, K.FROM[i] * 12, out, i * 12, 12)
        for (i in K.DRAGON until n) if (i < K.SEW || i >= K.GRIP) under(b, a, i * 12, out, i * 12)
        cloth(d, dt); first = false
    }

    private fun pose(d: Flight) {
        val b = bones; b.rest(); val a = d.push; val beat = sin(d.phase - 0.75f); val s1 = sin(d.phase); val arms = max(one, both); val breath = sin(clock * 1.7f); val fast = wind * (1f - d.perch)
        // le dos absorbe les battements ; en piqué et en virage, il se penche ; posé, il se redresse
        b.turn(K.TORSO, 1f, 0f, 0f, 0.05f * beat * a - 0.20f * d.lean - 0.05f * fast + 0.10f * d.perch + 0.05f * arms); b.turn(K.TORSO, 0f, 0f, 1f, -d.roll * 0.16f); b.turn(K.TORSO, 0f, 1f, 0f, -d.turn * 0.22f)
        b.turn(K.BUST, 1f, 0f, 0f, -0.05f * s1 * a - 0.14f * d.lean + 0.05f * arms + 0.012f * breath); b.turn(K.BUST, 0f, 0f, 1f, -d.roll * 0.14f + (if (side == 0) 0.07f else -0.07f) * one); b.turn(K.BUST, 0f, 1f, 0f, -d.turn * 0.50f)
        b.turn(K.HEAD, 1f, 0f, 0f, 0.22f * d.lean + 0.14f * arms + d.lookY * 0.15f - 0.02f * beat * a); b.turn(K.HEAD, 0f, 1f, 0f, -d.turn * 0.95f - d.gaze * 0.45f * (1f - abs(d.turn))); b.turn(K.HEAD, 0f, 0f, 1f, -d.roll * 0.12f + 0.03f * sin(clock * 0.8f))
        for (k in 0..1) for (i in 0..3) { val q = K.HAIR + k * 4 + i; val w = 0.35f + 0.65f * wind; b.turn(q, 0f, 1f, 0f, sx[i] * 0.55f + (0.05f + 0.035f * i) * w * sin(clock * (2.4f + 1.5f * wind) - i * 1.1f + k * 1.9f)); b.turn(q, 1f, 0f, 0f, sy[i] * 0.6f + (0.05f + 0.035f * i) * w * sin(clock * (3.1f + 2f * wind) - i * 1.3f + k * 0.8f) + (1f - wind) * (if (i == 0) 0.42f else 0.24f)) }
        b.solve(0f, 0f, 0f, still, 1f)
        for (k in 0..1) arm(k, d, max(both, if (side == k) one else 0f))
    }

    // ------------------------------------------------------------------ bras : l'épaule suit le buste, la main tient la rêne, le coude trouve sa place
    private val f0 = FloatArray(9); private val f1 = FloatArray(9); private val t3 = FloatArray(3)
    private fun frame(ax: Float, ay: Float, az: Float, nx: Float, ny: Float, nz: Float, o: FloatArray) { o[0] = ax; o[1] = ay; o[2] = az; o[3] = nx; o[4] = ny; o[5] = nz; o[6] = ay * nz - az * ny; o[7] = az * nx - ax * nz; o[8] = ax * ny - ay * nx }
    /** L'os [i] va de l'orientation f0 à f1 en amenant l'articulation [j] en (x, y, z). */
    private fun put(i: Int, x: Float, y: Float, z: Float) { val r = i * 12; val a = bones.out; val j = m.joint; for (u in 0..2) { for (v in 0..2) a[r + u * 4 + v] = f1[u] * f0[v] + f1[3 + u] * f0[3 + v] + f1[6 + u] * f0[6 + v]; a[r + u * 4 + 3] = (if (u == 0) x else if (u == 1) y else z) - (a[r + u * 4] * j[i * 3] + a[r + u * 4 + 1] * j[i * 3 + 1] + a[r + u * 4 + 2] * j[i * 3 + 2]) } }
    private fun at(i: Int, x: Float, y: Float, z: Float) { val r = i * 12; val a = bones.out; for (u in 0..2) t3[u] = a[r + u * 4] * x + a[r + u * 4 + 1] * y + a[r + u * 4 + 2] * z + a[r + u * 4 + 3] }
    private fun arm(k: Int, d: Flight, up: Float) {
        val g = if (k == 0) 1f else -1f; val a = K.ARM + k * K.LEFT; val j = m.joint; val s = a * 3; val e = s + 3; val h = s + 6
        val ux = j[e] - j[s]; val uy = j[e + 1] - j[s + 1]; val uz = j[e + 2] - j[s + 2]; val l1 = sqrt(ux * ux + uy * uy + uz * uz); val wx = j[h] - j[e]; val wy = j[h + 1] - j[e + 1]; val wz = j[h + 2] - j[e + 2]; val l2 = sqrt(wx * wx + wy * wy + wz * wz)
        at(K.BUST, j[s], j[s + 1], j[s + 2]); val px = t3[0]; val py = t3[1]; val pz = t3[2]
        // la main : sur la rêne (elle tire du côté du virage), ou levée
        val hx0 = j[h]; val hy0 = j[h + 1] + 0.012f * sin(clock * 2.1f + k); val hz0 = j[h + 2] + d.roll * g * 0.07f - 0.03f * d.lean; val wave = sin(clock * 7f + k * 1.7f); at(K.BUST, j[s] + g * (0.16f + 0.03f * wave), j[s + 1] + 0.57f, j[s + 2] - 0.06f + 0.02f * wave); val u = up * up * (3f - 2f * up); val arc = sin(u * PI_F)
        val tx = mix(hx0, t3[0], u) + g * 0.16f * arc; val ty = mix(hy0, t3[1], u); val tz = mix(hz0, t3[2], u) - 0.14f * arc
        var dx = tx - px; var dy = ty - py; var dz = tz - pz; val l = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.05f); val r = min(l, (l1 + l2) * 0.985f); dx /= l; dy /= l; dz /= l
        val c = ((l1 * l1 + r * r - l2 * l2) / (2f * l1 * r)).coerceIn(-1f, 1f); val q = sqrt(1f - c * c) * l1; var ox = g * mix(0.75f, 0.90f, u); var oy = mix(-0.55f, -0.10f, u); var oz = mix(0.25f, 0.30f, u); val f = ox * dx + oy * dy + oz * dz; ox -= f * dx; oy -= f * dy; oz -= f * dz; val n = 1f / sqrt(ox * ox + oy * oy + oz * oz).coerceAtLeast(1e-4f); ox *= n; oy *= n; oz *= n
        val ex = px + dx * c * l1 + ox * q; val ey = py + dy * c * l1 + oy * q; val ez = pz + dz * c * l1 + oz * q; val gx = px + dx * r; val gy = py + dy * r; val gz = pz + dz * r
        // la normale du plan du bras, au repos et maintenant
        fun un(x: Float, y: Float, z: Float) { val v = 1f / sqrt(x * x + y * y + z * z).coerceAtLeast(1e-6f); t3[0] = x * v; t3[1] = y * v; t3[2] = z * v }
        un(uy * wz - uz * wy, uz * wx - ux * wz, ux * wy - uy * wx); val n0x = t3[0]; val n0y = t3[1]; val n0z = t3[2]; val ax = (ex - px) / l1; val ay = (ey - py) / l1; val az = (ez - pz) / l1; val bx = (gx - ex) / l2; val by = (gy - ey) / l2; val bz = (gz - ez) / l2; un(ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx); val n1x = t3[0]; val n1y = t3[1]; val n1z = t3[2]
        frame(ux / l1, uy / l1, uz / l1, n0x, n0y, n0z, f0); frame(ax, ay, az, n1x, n1y, n1z, f1); put(a, px, py, pz)
        frame(wx / l2, wy / l2, wz / l2, n0x, n0y, n0z, f0); un(bx, by, bz); frame(t3[0], t3[1], t3[2], n1x, n1y, n1z, f1); put(a + 1, ex, ey, ez); put(a + 2, gx, gy, gz)
        // la rêne lâchée reste posée sur le pommeau
        val v = bones.out; val i = (K.GRIP + k) * 12; val w = (a + 2) * 12; val keep = sat(up * 2.2f); for (z in 0..11) v[i + z] = mix(v[w + z], if (z == 0 || z == 5 || z == 10) 1f else if (z == 3) -g * 0.03f else if (z == 7) -0.10f else 0f, keep)
    }

    // ------------------------------------------------------------------ cape
    private fun solid(i: Int, x: Float, y: Float, z: Float) { p[i] = x; p[i + 1] = y; p[i + 2] = z; o[i] = x; o[i + 1] = y; o[i + 2] = z }
    private fun cloth(d: Flight, dt: Float) {
        val c = d.bones.out; val j = m.joint
        for (r in 0..1) for (u in 0 until K.NU) { val i = (K.SEW + r * K.NU + u) * 3; at(K.BUST, j[i], j[i + 1], j[i + 2]); val q = (r * K.NU + u) * 3; if (first) solid(q, t3[0], t3[1], t3[2]) else { p[q] = t3[0]; p[q + 1] = t3[1]; p[q + 2] = t3[2] } }
        if (first) for (r in 2 until K.NV) for (u in 0 until K.NU) { val a = ((r - 1) * K.NU + u) * 3; solid(a + K.NU * 3, half[r] * (u / 2f - 1f), p[a + 1] - rowLen * 0.45f, p[a + 2] + rowLen * 0.89f) }
        else {
            // l'étoffe garde un peu de son élan quand le dragon tourne, monte ou bat des ailes
            val s = d.size; val ix = 1f / (s * s); val gx = c[3] - was[3]; val gy = c[7] - was[7]; val gz = c[11] - was[11]; val k = min(1f, 5f * dt); val h0 = max(dt, 1e-3f); val going = sqrt(gx * gx + gy * gy + gz * gz) / h0; val used = sqrt(vx * vx + vy * vy + vz * vz)
            // un arrêt sur image, un nouveau départ, un demi-tour d'un coup : ce n'est pas un coup de frein, l'étoffe suit sans élan
            val face = (was[0] * c[0] + was[4] * c[4] + was[8] * c[8] + was[1] * c[1] + was[5] * c[5] + was[9] * c[9] + was[2] * c[2] + was[6] * c[6] + was[10] * c[10]) * ix; val far = going > 90f || face < 2.7f || (used > 5f && going < used * 0.45f) || (going > 5f && used < going * 0.45f)
            if (far) { vx = gx / h0; vy = gy / h0; vz = gz / h0 }; var bx = gx - vx * dt; var by = gy - vy * dt; var bz = gz - vz * dt; val slip = sqrt(bx * bx + by * by + bz * bz); val most = 3.5f * dt; if (slip > most) { val q = most / slip; bx *= q; by *= q; bz *= q }; if (dt > 0f) { vx += (gx / dt - vx) * k; vy += (gy / dt - vy) * k; vz += (gz / dt - vz) * k }
            if (!far) for (i in 2 * K.NU until N) for (h in 0..1) { val a = if (h == 0) p else o; val q = i * 3; val x = a[q]; val y = a[q + 1]; val z = a[q + 2]
                // là où ce point serait resté dans le monde, moins l'allure
                val wx = was[0] * x + was[1] * y + was[2] * z + was[3] + (gx - bx * 0.7f) - c[3]; val wy = was[4] * x + was[5] * y + was[6] * z + was[7] + (gy - by * 0.7f) - c[7]; val wz = was[8] * x + was[9] * y + was[10] * z + was[11] + (gz - bz * 0.7f) - c[11]
                a[q] = mix(x, (c[0] * wx + c[4] * wy + c[8] * wz) * ix, 0.55f); a[q + 1] = mix(y, (c[1] * wx + c[5] * wy + c[9] * wz) * ix, 0.55f); a[q + 2] = mix(z, (c[2] * wx + c[6] * wy + c[10] * wz) * ix, 0.55f) }
            val n = ceil(dt / 0.0095f).toInt().coerceIn(1, 7); val h = dt / n; val gs = 9.8f * ix * s; for (q in 0 until n) { val now = clock - dt + h * (q + 1); pull(h, -c[4] * gs, -c[5] * gs, -c[6] * gs, now); hold() }; limit()
        }
        System.arraycopy(c, B.CHEST * 12, was, 0, 12); sheet()
    }
    private fun pull(h: Float, gx: Float, gy: Float, gz: Float, now: Float) {
        val w = wind; val air = (13.5f - 4.0f * cut.heavy) * w; val damp = exp(-(1.6f + 2.2f * w) * h); val hh = h * h
        for (r in 2 until K.NV) for (u in 0 until K.NU) { val q = (r * K.NU + u) * 3; val v = r / (K.NV - 1f); val a = u / 2f - 1f
            // l'air file vers l'arrière, soulève un peu, et court le long de l'étoffe en vagues
            val wave = sin(now * 8.5f - r * 1.05f + u * 0.8f) + 0.5f * sin(now * 13.1f - r * 1.5f - u * 1.3f); val slow = sin(now * 1.9f + u * 0.5f)
            val ax = gx + a * (3.0f * w) + (0.9f * slow + 1.2f * sin(now * 5.7f - r * 0.9f)) * w * v; val ay = gy + (2.0f - 1.2f * cut.heavy) * w + wave * 4.2f * w * v * (1.15f - 0.5f * cut.heavy); val az = gz + air * (1f + 0.12f * slow)
            val x = p[q]; val y = p[q + 1]; val z = p[q + 2]; p[q] = x + (x - o[q]) * damp + ax * hh; p[q + 1] = y + (y - o[q + 1]) * damp + ay * hh; p[q + 2] = z + (z - o[q + 2]) * damp + az * hh; o[q] = x; o[q + 1] = y; o[q + 2] = z }
    }
    /** Garde deux points à leur distance ; [soft] : 1 tout de suite, 0 jamais ; [push] : résiste aussi quand on les serre. */
    private fun tie(a: Int, b: Int, l: Float, soft: Float, push: Float) {
        val i = a * 3; val j = b * 3; val x = p[j] - p[i]; val y = p[j + 1] - p[i + 1]; val z = p[j + 2] - p[i + 2]; val d = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-5f); val e = (d - l) / d * soft * (if (d < l) push else 1f); val wa = if (a < 2 * K.NU) 0f else 1f; val wb = if (b < 2 * K.NU) 0f else 1f; if (wa + wb == 0f) return; val s = e / (wa + wb)
        p[i] += x * s * wa; p[i + 1] += y * s * wa; p[i + 2] += z * s * wa; p[j] -= x * s * wb; p[j + 1] -= y * s * wb; p[j + 2] -= z * s * wb
    }
    private fun hold() {
        val nu = K.NU; for (k in 0 until 3) {
            for (r in 1 until K.NV - 1) for (u in 0 until nu) { val a = r * nu + u; tie(a, a + nu, rowLen, 1f, 0.7f); if (r < K.NV - 2) tie(a, a + 2 * nu, rowLen * 1.92f, 0.25f, 0.9f) }
            for (r in 2 until K.NV) { val w = half[r] / 2f; for (u in 0 until nu - 1) { val a = r * nu + u; tie(a, a + 1, w, 0.8f, 0.8f); if (u < nu - 2) tie(a, a + 2, w * 1.94f, 0.4f, 1f); val g = sqrt(w * w + rowLen * rowLen); tie(a, a - nu + 1, g, 0.2f, 0.5f); tie(a + 1, a - nu, g, 0.2f, 0.5f) } }
            for (i in 2 * nu until N) clear(i * 3)
        }
    }
    /** Rien ne s'allonge de plus de [MOST] : on remonte des épaules à l'ourlet, chaque point suit celui du dessus. */
    private fun limit() {
        val far = rowLen * MOST; for (i in 2 * K.NU until N) { val q = i * 3; val a = q - K.NU * 3; val x = p[q] - p[a]; val y = p[q + 1] - p[a + 1]; val z = p[q + 2] - p[a + 2]; val d = sqrt(x * x + y * y + z * z); if (d > far) { val e = far / d; p[q] = p[a] + x * e; p[q + 1] = p[a + 1] + y * e; p[q + 2] = p[a + 2] + z * e } }
    }
    /** Jamais dans la selle, ni dans le dos du dragon, ni dans celui du cavalier. */
    private fun clear(q: Int) {
        val x = p[q]; var y = p[q + 1]; var z = p[q + 2]; val low = floor(x, z); if (y < low) { y = low; o[q + 1] = mix(o[q + 1], y, 0.6f); o[q] = mix(o[q], x, 0.15f); o[q + 2] = mix(o[q + 2], z, 0.15f) }
        at(K.BUST, 0f, 1.24f, -0.255f); val ax = t3[0]; val ay = t3[1]; val az = t3[2]; val dx = -ax; val dy = 0.74f - ay; val dz = -0.14f - az; val u = (((x - ax) * dx + (y - ay) * dy + (z - az) * dz) / (dx * dx + dy * dy + dz * dz)).coerceIn(0f, 1f); val ex = (x - ax - dx * u) * 0.80f; val ey = y - ay - dy * u; val ez = z - az - dz * u; val l = sqrt(ex * ex + ey * ey + ez * ez).coerceAtLeast(1e-4f); val r = 0.200f
        if (l < r) { z += (r - l) * (if (ez < 0.05f) 1f else ez / l); y += (r - l) * 0.3f * max(0f, ey / l) }; if (z < 0.02f && y < 1.25f) z = mix(z, 0.02f, 0.5f * sat((1.25f - y) * 3f)) /* peu à peu : un seuil net faisait trembler l'étoffe */
        // jamais devant les épaules
        val pin = p[(q / 3 % K.NU + K.NU) * 3 + 2] - 0.02f; if (z < pin) { z = pin; o[q + 2] = pin }
        p[q + 1] = y; p[q + 2] = z
    }
    private fun floor(x: Float, z: Float): Float { val a = abs(x); val side = 0.60f - 0.42f * max(0f, a - 0.22f); val seat = 1.06f - 0.9f * max(0f, a - 0.16f) - 3.0f * max(0f, abs(z - 0.13f) - 0.10f); val crest = 0.60f + 0.31f * exp(-a * a * 10f) * step01(0.10f, 0.45f, z); return max(max(side, crest), if (a < 0.30f) seat else 0f) + 0.05f }

    /** La grille complète, avec un rang prolongé de chaque côté. */
    private fun sheet() {
        val w = K.NU + 2; for (r in 0 until K.NV) for (u in 0 until K.NU) { val a = (K.SHEET + (r + 1) * w + u + 1) * 4; val q = (r * K.NU + u) * 3; out[a] = p[q]; out[a + 1] = p[q + 1]; out[a + 2] = p[q + 2] }
        fun ext(to: Int, a: Int, b: Int) { for (k in 0..2) out[(K.SHEET + to) * 4 + k] = 2f * out[(K.SHEET + a) * 4 + k] - out[(K.SHEET + b) * 4 + k] }
        for (r in 1..K.NV) { ext(r * w, r * w + 1, r * w + 2); ext(r * w + w - 1, r * w + w - 2, r * w + w - 3) }; for (u in 0 until w) { ext(u, w + u, 2 * w + u); ext((K.NV + 1) * w + u, K.NV * w + u, (K.NV - 1) * w + u) }
    }
    /** r = a × b, trois lignes de quatre nombres. */
    private fun under(a: FloatArray, b: FloatArray, i: Int, r: FloatArray, k: Int) { for (u in 0..2) { val x = a[u * 4]; val y = a[u * 4 + 1]; val z = a[u * 4 + 2]; for (v in 0..3) r[k + u * 4 + v] = x * b[i + v] + y * b[i + 4 + v] + z * b[i + 8 + v] + (if (v == 3) a[u * 4 + 3] else 0f) } }
    companion object {
        private const val N = K.NU * K.NV; private const val MOST = 1.15f
        val CUTS = listOf(Cut(1.76f, 0.26f, 0.61f, 0.55f, 4f, 0.032f), Cut(1.52f, 0.29f, 0.59f, 0.80f, 3f, 0.030f), Cut(2.00f, 0.26f, 0.57f, 0.20f, 3.5f, 0.036f))
    }
}
