package com.goodbrainrot.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Pluie d'étoiles — la SUPER ÉTOILE : un vrai volume taillé comme un cristal
// (60 facettes : une pyramide à cinq branches de chaque côté, biseautée),
// éclairé à chaque image (lumière principale, reflet, liseré), aux couleurs
// d'arc-en-ciel qui tournent autour de ses branches. Elle bascule doucement,
// fait un tour complet de temps en temps, traîne une queue de comète et deux
// anneaux d'étincelles qui passent derrière puis devant elle.
// Au toucher : elle se contracte, s'emballe et blanchit (le reste du ciel
// ralentit), puis vole en éclats — les 60 facettes partent en tournoyant, une
// onde arc-en-ciel balaie l'écran et fait éclater les autres étoiles sur son
// passage, une pluie d'étincelles retombe, et dix-huit petites étoiles filent
// une à une vers le score.
// Tout est dessiné dans le Canvas (triangles à couleurs par sommet), sans
// image ni allocation par image.
// ===========================================================================

/** Horloge commune (secondes) : l'étoile en vol et son éclatement tournent au même rythme, sans à-coup au toucher. */
internal object SuperStarClock {
    private val t0 = System.nanoTime()
    fun now(): Float = ((System.nanoTime() - t0) / 1_000_000L) / 1000f
}

/**
 * Lien entre le terrain et la super étoile : où sont les étoiles en vol (remplis par chaque emplacement), le ralenti
 * du ciel pendant l'élan, et la demande d'éclatement d'un emplacement donné quand l'onde l'atteint.
 */
internal class StarField(val n: Int) {
    val cx = FloatArray(n); val cy = FloatArray(n); val size = FloatArray(n)
    val variant = IntArray(n); val live = BooleanArray(n)
    /** Incrémenté pour faire repartir l'emplacement de zéro (son étoile vient d'être soufflée). */
    val popReq = IntArray(n)
    /** Vitesse de chute des étoiles (1 = normale). */
    var timeScale = 1f
}

/** Maillage de l'étoile et son éclairage. Les tampons sont réutilisés d'une image à l'autre. */
internal class SuperStarModel {
    companion object {
        const val NV = 32
        const val NT = 60
        private const val CAM = 4.2f                     // distance de l'œil, en rayons d'étoile
        // lumière principale (en haut à gauche, devant) et demi-vecteur vers l'œil
        private const val LX = -0.3986f; private const val LY = 0.6178f; private const val LZ = 0.6776f
        private const val HX = -0.2176f; private const val HY = 0.3373f; private const val HZ = 0.9159f
        // arc-en-ciel « bonbon » (rose, orange, jaune, menthe, ciel, lilas) : toutes les teintes restent lumineuses
        private val PAL = floatArrayOf(1f, 0.36f, 0.66f, 1f, 0.60f, 0.22f, 1f, 0.87f, 0.26f, 0.34f, 0.93f, 0.60f, 0.28f, 0.83f, 1f, 0.70f, 0.48f, 1f)
    }

    private val vx = FloatArray(NV); private val vy = FloatArray(NV); private val vz = FloatArray(NV)
    /** 0 = sommet central, 1 = couronne, 2 = pointe, 3 = creux. */
    private val kind = IntArray(NV)
    private val tri = IntArray(NT * 3)
    private val tnx = FloatArray(NT); private val tny = FloatArray(NT); private val tnz = FloatArray(NT)
    /** Centre de chaque facette et sa teinte (l'arc-en-ciel fait le tour des branches). */
    val gx = FloatArray(NT); val gy = FloatArray(NT); val gz = FloatArray(NT)
    private val hue = FloatArray(NT)

    // tampons de l'image en cours
    private val m = FloatArray(9)
    private val rx = FloatArray(NV); private val ry = FloatArray(NV); private val rz = FloatArray(NV)
    /** Sommets projetés à l'écran (pour poser les éclats de lumière sur les pointes). */
    val sx = FloatArray(NV); val sy = FloatArray(NV)
    private val order = IntArray(NT); private val depth = FloatArray(NT)
    private val verts = FloatArray(NT * 6)
    private val cols = IntArray(NT * 6)                   // (deux fois le nécessaire : certaines versions d'Android le vérifient ainsi)
    private val lines = FloatArray(NT * 12)
    private val w3 = FloatArray(9)

    init {
        for (i in 0 until 5) {
            val a = (PI / 2 + i * 2 * PI / 5).toFloat(); val b = a + (PI / 5).toFloat()
            put(i * 2, cos(a), sin(a), 0f, 2); put(i * 2 + 1, 0.50f * cos(b), 0.50f * sin(b), 0f, 3)
            for (s in 0..1) {
                val z = if (s == 0) 1f else -1f
                put(10 + s * 10 + i * 2, 0.60f * cos(a), 0.60f * sin(a), 0.24f * z, 1)
                put(10 + s * 10 + i * 2 + 1, 0.33f * cos(b), 0.33f * sin(b), 0.30f * z, 1)
            }
        }
        put(30, 0f, 0f, 0.50f, 0); put(31, 0f, 0f, -0.50f, 0)
        var t = 0
        for (s in 0..1) {
            val rb = 10 + s * 10; val ap = 30 + s
            for (i in 0 until 5) {
                val j = (i + 1) % 5
                val tp = i * 2; val no = i * 2 + 1; val tn = j * 2
                val tr = rb + i * 2; val nr = rb + i * 2 + 1; val trn = rb + j * 2
                t = face(t, ap, tr, nr); t = face(t, ap, nr, trn)
                t = face(t, tr, tp, no); t = face(t, tr, no, nr)
                t = face(t, nr, no, tn); t = face(t, nr, tn, trn)
            }
        }
    }

    private fun put(i: Int, x: Float, y: Float, z: Float, k: Int) { vx[i] = x; vy[i] = y; vz[i] = z; kind[i] = k }

    private fun face(t: Int, a: Int, b: Int, c: Int): Int {
        var i1 = b; var i2 = c
        val ux = vx[b] - vx[a]; val uy = vy[b] - vy[a]; val uz = vz[b] - vz[a]
        val wx = vx[c] - vx[a]; val wy = vy[c] - vy[a]; val wz = vz[c] - vz[a]
        var nx = uy * wz - uz * wy; var ny = uz * wx - ux * wz; var nz = ux * wy - uy * wx
        val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f); nx /= l; ny /= l; nz /= l
        val cx = (vx[a] + vx[b] + vx[c]) / 3f; val cy = (vy[a] + vy[b] + vy[c]) / 3f; val cz = (vz[a] + vz[b] + vz[c]) / 3f
        // normale vers l'extérieur (le devant regarde vers +z, le dos vers -z)
        if (nx * cx + ny * cy + nz * (cz + (if (cz >= 0f) 0.6f else -0.6f)) < 0f) { nx = -nx; ny = -ny; nz = -nz; i1 = c; i2 = b }
        tri[t * 3] = a; tri[t * 3 + 1] = i1; tri[t * 3 + 2] = i2
        tnx[t] = nx; tny[t] = ny; tnz[t] = nz; gx[t] = cx; gy[t] = cy; gz[t] = cz
        hue[t] = (Math.atan2(cy.toDouble(), cx.toDouble()) / (2 * PI)).toFloat() + (if (cz < 0f) 0.5f else 0f)
        return t + 1
    }

    /** Orientation : lacet (autour de la verticale), tangage, roulis — en radians. */
    fun orient(yaw: Float, pitch: Float, roll: Float) {
        val cy = cos(yaw); val sy = sin(yaw); val cp = cos(pitch); val sp = sin(pitch); val cr = cos(roll); val sr = sin(roll)
        // R = Rz(roulis) · Rx(tangage) · Ry(lacet)
        val a0 = cy; val a2 = sy
        val b0 = sp * sy; val b1 = cp; val b2 = -sp * cy
        val c0 = -cp * sy; val c1 = sp; val c2 = cp * cy
        m[0] = cr * a0 - sr * b0; m[1] = -sr * b1; m[2] = cr * a2 - sr * b2
        m[3] = sr * a0 + cr * b0; m[4] = cr * b1; m[5] = sr * a2 + cr * b2
        m[6] = c0; m[7] = c1; m[8] = c2
    }

    /** Copie de l'orientation courante (les éclats partent de là). */
    fun copyOrientation(out: FloatArray) { System.arraycopy(m, 0, out, 0, 9) }

    private fun shade(nx: Float, ny: Float, nz: Float, h: Float, sat: Float, lift: Float, white: Float, alpha: Float): Int {
        val d = 0.66f + 0.34f * max(0f, nx * LX + ny * LY + nz * LZ)
        var sp = max(0f, nx * HX + ny * HY + nz * HZ); sp *= sp; sp *= sp; sp *= sp; sp *= sp; sp *= 0.85f
        val fr = 1f - max(0f, nz); val rim = fr * fr * 0.30f
        val h6 = (h - floor(h)) * 6f; val hi = h6.toInt().coerceIn(0, 5); val f = h6 - hi
        val i0 = hi * 3; val i1 = ((hi + 1) % 6) * 3
        // teinte de la palette, blanchie de (1 - sat)
        var r = 1f - sat * (1f - (PAL[i0] + (PAL[i1] - PAL[i0]) * f))
        var g = 1f - sat * (1f - (PAL[i0 + 1] + (PAL[i1 + 1] - PAL[i0 + 1]) * f))
        var b = 1f - sat * (1f - (PAL[i0 + 2] + (PAL[i1 + 2] - PAL[i0 + 2]) * f))
        val k = d * lift
        r = r * k + sp + rim; g = g * k + sp + rim; b = b * k + sp + rim
        r += (1f - r) * white; g += (1f - g) * white; b += (1f - b) * white
        val ri = (r.coerceIn(0f, 1f) * 255f).toInt(); val gi = (g.coerceIn(0f, 1f) * 255f).toInt(); val bi = (b.coerceIn(0f, 1f) * 255f).toInt()
        return ((alpha.coerceIn(0f, 1f) * 255f).toInt() shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    private fun sortVisible(n: Int) {
        for (i in 1 until n) {
            val o = order[i]; val d = depth[i]
            var j = i - 1
            while (j >= 0 && depth[j] > d) { order[j + 1] = order[j]; depth[j + 1] = depth[j]; j-- }
            order[j + 1] = o; depth[j + 1] = d
        }
    }

    /**
     * Dessine l'étoile entière, centrée en ([cx], [cy]), de rayon [r] pixels, dans l'orientation fixée par [orient].
     * [time] fait tourner l'arc-en-ciel, [white] la chauffe à blanc (0..1), [glowIn] allume son cœur.
     */
    fun draw(c: Canvas, g: SuperStarGfx, cx: Float, cy: Float, r: Float, time: Float, white: Float, glowIn: Float, dp: Float) {
        for (i in 0 until NV) {
            val x = m[0] * vx[i] + m[1] * vy[i] + m[2] * vz[i]; val y = m[3] * vx[i] + m[4] * vy[i] + m[5] * vz[i]; val z = m[6] * vx[i] + m[7] * vy[i] + m[8] * vz[i]
            rx[i] = x; ry[i] = y; rz[i] = z
            val k = CAM / (CAM - z)
            sx[i] = cx + x * r * k; sy[i] = cy - y * r * k
        }
        var n = 0
        for (t in 0 until NT) {
            val nx = m[0] * tnx[t] + m[1] * tny[t] + m[2] * tnz[t]; val ny = m[3] * tnx[t] + m[4] * tny[t] + m[5] * tnz[t]; val nz = m[6] * tnx[t] + m[7] * tny[t] + m[8] * tnz[t]
            val a = tri[t * 3]
            // facette tournée vers l'œil ?
            if (nz * CAM - (nx * rx[a] + ny * ry[a] + nz * rz[a]) <= 0f) continue
            order[n] = t; depth[n] = (rz[a] + rz[tri[t * 3 + 1]] + rz[tri[t * 3 + 2]]) / 3f; n++
        }
        if (n == 0) return
        sortVisible(n)
        var o = 0; var l = 0
        for (i in 0 until n) {
            val t = order[i]
            val nx = m[0] * tnx[t] + m[1] * tny[t] + m[2] * tnz[t]; val ny = m[3] * tnx[t] + m[4] * tny[t] + m[5] * tnz[t]; val nz = m[6] * tnx[t] + m[7] * tny[t] + m[8] * tnz[t]
            val a = tri[t * 3]; val b = tri[t * 3 + 1]; val d = tri[t * 3 + 2]
            val gcx = (rx[a] + rx[b] + rx[d]) / 3f; val gcy = (ry[a] + ry[b] + ry[d]) / 3f; val gcz = (rz[a] + rz[b] + rz[d]) / 3f
            val h = hue[t] + time * 0.16f + nx * 0.10f
            for (k in 0..2) {
                val v = tri[t * 3 + k]
                // normale un peu penchée vers le sommet : dégradé dans la facette, reflets qui glissent
                var bx = nx + 0.55f * (rx[v] - gcx); var by = ny + 0.55f * (ry[v] - gcy); var bz = nz + 0.55f * (rz[v] - gcz)
                val bl = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(1e-6f); bx /= bl; by /= bl; bz /= bl
                val kd = kind[v]
                val sat = when (kd) { 0 -> 0.34f - 0.20f * glowIn; 1 -> 0.90f; 2 -> 1f; else -> 1f }
                val lift = when (kd) { 0 -> 1.12f + 0.20f * glowIn; 1 -> 1.04f; 2 -> 1f; else -> 0.84f }
                verts[o * 2] = sx[v]; verts[o * 2 + 1] = sy[v]
                cols[o] = shade(bx, by, bz, h, sat.coerceAtLeast(0f), lift, white, 1f)
                o++
            }
            lines[l] = sx[a]; lines[l + 1] = sy[a]; lines[l + 2] = sx[b]; lines[l + 3] = sy[b]
            lines[l + 4] = sx[b]; lines[l + 5] = sy[b]; lines[l + 6] = sx[d]; lines[l + 7] = sy[d]
            lines[l + 8] = sx[d]; lines[l + 9] = sy[d]; lines[l + 10] = sx[a]; lines[l + 11] = sy[a]
            l += 12
        }
        // contour sombre (traits épais, lissés), facettes, puis arêtes claires
        g.outline.strokeWidth = r * 0.13f
        c.drawLines(lines, 0, l, g.outline)
        c.drawVertices(Canvas.VertexMode.TRIANGLES, o * 2, verts, 0, null, 0, cols, 0, null, 0, 0, g.fill)
        g.edge.strokeWidth = 1.1f * dp; g.edge.alpha = (90 + 120 * white).toInt().coerceAtMost(255)
        c.drawLines(lines, 0, l, g.edge)
    }

    /**
     * Les facettes devenues éclats : chacune part du centre ([cx], [cy]) le long de sa direction, en tournant sur
     * elle-même. [s] = secondes depuis l'explosion ; [o0] = orientation de l'étoile à cet instant.
     */
    fun drawShards(c: Canvas, g: SuperStarGfx, b: SuperStarBurst, cx: Float, cy: Float, r: Float, s: Float, time: Float, dp: Float) {
        val o0 = b.o0
        var n = 0
        for (t in 0 until NT) {
            if (s >= b.shLife[t]) continue
            order[n] = t
            // centre de l'éclat : frein de l'air puis chute lente
            val kd = (1f - exp(-2.6f * s)) / 2.6f
            depth[n] = b.shZ[t] * r + b.shVz[t] * kd
            n++
        }
        if (n == 0) return
        sortVisible(n)
        var o = 0; var l = 0
        val cam = CAM * r
        for (i in 0 until n) {
            val t = order[i]
            val life = b.shLife[t]
            val kd = (1f - exp(-2.6f * s)) / 2.6f
            val px = b.shX[t] * r + b.shVx[t] * kd; val py = b.shY[t] * r + b.shVy[t] * kd - 0.5f * b.grav * s * s; val pz = depth[i]
            // rotation propre (axe, angle) composée avec l'orientation de départ
            val ang = b.shW[t] * s
            rot(b.shAx[t], b.shAy[t], b.shAz[t], ang, w3)
            val u = s / life
            val sc = r * 1.5f * (1f - u * u * u)
            val alpha = min(1f, (life - s) / 0.28f)
            var nx = o0[0] * tnx[t] + o0[1] * tny[t] + o0[2] * tnz[t]; var ny = o0[3] * tnx[t] + o0[4] * tny[t] + o0[5] * tnz[t]; var nz = o0[6] * tnx[t] + o0[7] * tny[t] + o0[8] * tnz[t]
            val qx = w3[0] * nx + w3[1] * ny + w3[2] * nz; val qy = w3[3] * nx + w3[4] * ny + w3[5] * nz; val qz = w3[6] * nx + w3[7] * ny + w3[8] * nz
            nx = qx; ny = qy; nz = qz
            if (nz < 0f) { nx = -nx; ny = -ny; nz = -nz }                     // un éclat se voit des deux côtés
            val white = (1f - s / 0.12f).coerceIn(0f, 1f) * 0.7f
            val h = hue[t] + time * 0.16f + nx * 0.10f
            var sp = max(0f, nx * HX + ny * HY + nz * HZ); sp *= sp; sp *= sp; sp *= sp; sp *= sp
            var ax0 = 0f; var ay0 = 0f
            for (k in 0..2) {
                val v = tri[t * 3 + k]
                // sommet par rapport au centre de la facette, dans l'orientation de départ, puis rotation propre
                val lx = vx[v] - gx[t]; val ly = vy[v] - gy[t]; val lz = vz[v] - gz[t]
                val wx = o0[0] * lx + o0[1] * ly + o0[2] * lz; val wy = o0[3] * lx + o0[4] * ly + o0[5] * lz; val wz = o0[6] * lx + o0[7] * ly + o0[8] * lz
                val ex = (w3[0] * wx + w3[1] * wy + w3[2] * wz) * sc; val ey = (w3[3] * wx + w3[4] * wy + w3[5] * wz) * sc; val ez = (w3[6] * wx + w3[7] * wy + w3[8] * wz) * sc
                val pk = cam / (cam - (pz + ez)).coerceAtLeast(cam * 0.5f)
                val x2 = cx + (px + ex) * pk; val y2 = cy - (py + ey) * pk
                verts[o * 2] = x2; verts[o * 2 + 1] = y2
                val kdv = kind[v]
                cols[o] = shade(nx, ny, nz, h, if (kdv == 0) 0.35f else if (kdv == 1) 0.8f else 1f, if (kdv == 0) 1.12f else 1f, white, alpha)
                if (k == 0) { ax0 = x2; ay0 = y2 }
                lines[l + k * 4] = x2; lines[l + k * 4 + 1] = y2
                if (k > 0) { lines[l + k * 4 - 2] = x2; lines[l + k * 4 - 1] = y2 }
                o++
            }
            lines[l + 10] = ax0; lines[l + 11] = ay0
            l += 12
            // l'éclat accroche la lumière : petit éclair en croix
            if (sp > 0.45f && alpha > 0.3f) {
                val pk = cam / (cam - pz).coerceAtLeast(cam * 0.5f)
                g.spark(c, cx + px * pk, cy - py * pk, r * 0.34f * sp * (1f - u), 0f, 0xFFFFFFFF.toInt(), alpha * sp, true)
            }
        }
        c.drawVertices(Canvas.VertexMode.TRIANGLES, o * 2, verts, 0, null, 0, cols, 0, null, 0, 0, g.fill)
        g.edge.strokeWidth = 1f * dp; g.edge.alpha = 110
        c.drawLines(lines, 0, l, g.edge)
    }

    /** Matrice de rotation d'angle [a] autour de l'axe unitaire ([x], [y], [z]). */
    private fun rot(x: Float, y: Float, z: Float, a: Float, out: FloatArray) {
        val c = cos(a); val s = sin(a); val k = 1f - c
        out[0] = c + x * x * k; out[1] = x * y * k - z * s; out[2] = x * z * k + y * s
        out[3] = y * x * k + z * s; out[4] = c + y * y * k; out[5] = y * z * k - x * s
        out[6] = z * x * k - y * s; out[7] = z * y * k + x * s; out[8] = c + z * z * k
    }
}

/** Pinceaux, dégradés et tracés de la super étoile, créés une fois. */
internal class SuperStarGfx {
    val fill = Paint()
    val ang = FloatArray(3)
    val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = 0xFF2B1560.toInt() }
    val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = 0xFFFFFFFF.toInt() }
    private val add = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val solid = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    // bandes de l'onde, de l'extérieur vers l'intérieur
    private val bands = intArrayOf(0xFFFF5C8D.toInt(), 0xFFFF9A3D.toInt(), 0xFFFFE04A.toInt(), 0xFF5DEB9A.toInt(), 0xFF4FD4FF.toInt(), 0xFFB07CFF.toInt())
    private val vig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0x00100630, 0x00100630, 0xFF100630.toInt()), floatArrayOf(0f, 0.16f, 1f), Shader.TileMode.CLAMP)
    }
    val glowWhite: Shader = RadialGradient(0f, 0f, 1f, intArrayOf(0xFFFFFFFF.toInt(), 0x80FFFFFF.toInt(), 0x00FFFFFF), floatArrayOf(0f, 0.38f, 1f), Shader.TileMode.CLAMP)
    val glowWarm: Shader = RadialGradient(0f, 0f, 1f, intArrayOf(0xFFFFF6C8.toInt(), 0x70FFD86A, 0x00FFC84A), floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP)
    val glowPink: Shader = RadialGradient(0f, 0f, 1f, intArrayOf(0xFFFFC8F0.toInt(), 0x66FF8AD8, 0x00C97CFF), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
    /** Étincelle à quatre branches, rayon 1. */
    private val sparkPath = Path().apply {
        for (k in 0 until 8) {
            val a = k * PI / 4; val rr = if (k % 2 == 0) 1f else 0.17f
            val x = (rr * cos(a)).toFloat(); val y = (rr * sin(a)).toFloat()
            if (k == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    /** Rayon de lumière : pointe en (1, 0), base de largeur 2 à l'origine. */
    private val rayPath = Path().apply { moveTo(0f, -1f); lineTo(1f, 0f); lineTo(0f, 1f); close() }
    /** Petite étoile dodue à cinq branches, rayon 1. */
    private val miniPath = Path().apply {
        for (k in 0 until 10) {
            val a = -PI / 2 + k * PI / 5; val rr = if (k % 2 == 0) 1f else 0.52f
            val x = (rr * cos(a)).toFloat(); val y = (rr * sin(a)).toFloat()
            if (k == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    /** Halo rond en lumière ajoutée. */
    fun glow(c: Canvas, x: Float, y: Float, r: Float, shader: Shader, alpha: Float) {
        if (r <= 0.5f || alpha <= 0.004f) return
        add.shader = shader; add.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.save(); c.translate(x, y); c.scale(r, r); c.drawCircle(0f, 0f, 1f, add); c.restore()
    }
    /** Étincelle à quatre branches ([additive] = lumière ajoutée). */
    fun spark(c: Canvas, x: Float, y: Float, r: Float, deg: Float, color: Int, alpha: Float, additive: Boolean) {
        if (r <= 0.6f || alpha <= 0.004f) return
        val p = if (additive) add else solid
        p.shader = null; p.color = color; p.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.save(); c.translate(x, y); c.rotate(deg); c.scale(r, r); c.drawPath(sparkPath, p); c.restore()
    }
    /** Rayon de lumière partant de (x, y), d'angle [deg], long de [len], large de [wid] à la base. */
    fun ray(c: Canvas, x: Float, y: Float, deg: Float, len: Float, wid: Float, shader: Shader, alpha: Float) {
        if (len <= 1f || alpha <= 0.004f) return
        add.shader = shader; add.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.save(); c.translate(x, y); c.rotate(deg); c.scale(len, wid); c.drawPath(rayPath, add); c.restore()
    }
    /** Onde de choc : anneau arc-en-ciel de rayon [r], d'épaisseur totale [w] (six bandes concentriques). */
    fun rainbowRing(c: Canvas, x: Float, y: Float, r: Float, w: Float, alpha: Float) {
        if (r <= 1f || alpha <= 0.004f) return
        val bw = w / bands.size
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        ring.strokeWidth = bw * 1.06f
        for (i in bands.indices) {
            val rr = r - (i - 2.5f) * bw
            if (rr <= bw) continue
            ring.color = bands[i]; ring.alpha = a
            c.drawCircle(x, y, rr, ring)
        }
    }
    fun whiteRing(c: Canvas, x: Float, y: Float, r: Float, w: Float, alpha: Float) {
        if (r <= 1f || alpha <= 0.004f) return
        edge.strokeWidth = w; edge.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.drawCircle(x, y, r, edge)
    }
    /** Pénombre autour du point (x, y) : le regard se pose sur l'étoile. */
    fun vignette(c: Canvas, x: Float, y: Float, r: Float, alpha: Float) {
        if (alpha <= 0.004f) return
        vig.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.save(); c.translate(x, y); c.scale(r, r); c.drawCircle(0f, 0f, 1f, vig); c.restore()
    }
    fun flash(c: Canvas, w: Float, h: Float, alpha: Float) {
        if (alpha <= 0.004f) return
        solid.shader = null; solid.color = 0xFFFFFFFF.toInt(); solid.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.drawRect(0f, 0f, w, h, solid)
    }
    /** Petite étoile d'or (celles qui filent vers le score). */
    fun mini(c: Canvas, x: Float, y: Float, r: Float, deg: Float, alpha: Float) {
        if (r <= 0.6f || alpha <= 0.004f) return
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.save(); c.translate(x, y); c.rotate(deg); c.scale(r, r)
        solid.shader = null
        solid.color = 0xFF8A4B00.toInt(); solid.alpha = a; c.save(); c.scale(1.28f, 1.28f); c.drawPath(miniPath, solid); c.restore()
        solid.color = 0xFFFFD23F.toInt(); solid.alpha = a; c.drawPath(miniPath, solid)
        solid.color = 0xFFFFF6C0.toInt(); solid.alpha = a; c.save(); c.translate(-0.10f, -0.14f); c.scale(0.50f, 0.50f); c.drawPath(miniPath, solid); c.restore()
        c.restore()
    }
}

/** Balancement de l'étoile en vol à l'instant [t] : elle penche, se redresse, et fait un tour complet de temps en temps. */
private fun superStarAngles(t: Float, out: FloatArray) {
    val cyc = t / 3.4f; val ph = (cyc - floor(cyc)) * 3.4f
    val flip = if (ph < 0.95f) { val u = ph / 0.95f; (u * u * (3f - 2f * u)) * (2f * PI.toFloat()) } else 0f
    out[0] = 0.62f * sin(t * 1.9f) + flip; out[1] = 0.30f * sin(t * 1.35f + 1f); out[2] = 0.20f * sin(t * 1.05f + 0.4f)
}

/** Rayon de l'étoile, en fraction de la taille de son emplacement. */
private const val STAR_R = 0.44f

private fun easeOut3(x: Float): Float { val k = 1f - x.coerceIn(0f, 1f); return 1f - k * k * k }
private fun smooth(x: Float): Float { val k = x.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }

/** Deux anneaux d'étincelles autour de l'étoile ; [front] = la moitié qui passe devant elle. */
private fun drawOrbits(c: Canvas, g: SuperStarGfx, cx: Float, cy: Float, size: Float, t: Float, front: Boolean, k: Float) {
    for (j in 0..1) {
        val tilt = if (j == 0) -0.50f else 0.62f
        val dir = if (j == 0) 1f else -1f
        val ct = cos(tilt); val st = sin(tilt)
        for (i in 0 until 3) {
            for (m in 3 downTo 0) {
                val th = (t * 2.5f + j * 1.3f) * dir + i * 2.0944f - m * 0.15f * dir
                val z = sin(th)
                if ((z >= 0f) != front) continue
                val ax = cos(th) * size * 0.62f; val ay = z * size * 0.62f * 0.30f
                val x = cx + ax * ct - ay * st; val y = cy + ax * st + ay * ct
                val r = size * 0.058f * (1f + 0.35f * z) * (1f - m * 0.22f) * k
                if (m == 0) {
                    g.glow(c, x, y, r * 2.2f, g.glowWhite, 0.55f * k)
                    g.spark(c, x, y, r, t * 140f * dir, if (j == 0) 0xFFFFF3B0.toInt() else 0xFFC8F4FF.toInt(), 1f, false)
                } else g.glow(c, x, y, r * 1.3f, if (j == 0) g.glowWarm else g.glowWhite, 0.42f - m * 0.10f)
            }
        }
    }
}

/** L'étoile en vol : traîne de comète, rayons, halo, anneaux d'étincelles, le cristal lui-même, éclats sur ses pointes. */
private fun drawSuperStarIdle(c: Canvas, g: SuperStarGfx, model: SuperStarModel, cx: Float, cy: Float, size: Float, t: Float, age: Float, dp: Float) {
    // elle arrive en gonflant, avec un petit rebond
    val a = (age / 0.55f).coerceIn(0f, 1f)
    val appear = if (a >= 1f) 1f else 1f - exp(-6f * a) * cos(a * 10f)
    val beat = 1f + 0.035f * sin(t * 4.2f)
    val r = size * STAR_R * appear * beat
    // traîne : elle tombe, la queue reste au-dessus d'elle
    g.ray(c, cx, cy, -90f, size * 2.1f, size * 0.36f, g.glowPink, 0.50f * appear)
    g.ray(c, cx, cy, -90f, size * 1.55f, size * 0.16f, g.glowWhite, 0.55f * appear)
    for (k in 0 until 9) {
        val f = t * 0.85f + k / 9f; val ph = f - floor(f)
        val x = cx + sin(k * 2.4f + ph * 3.2f) * size * 0.20f * (1f - ph * 0.6f); val y = cy - size * (0.30f + 1.55f * ph)
        val tw = 0.55f + 0.45f * sin(t * 13f + k * 1.7f)
        g.spark(c, x, y, size * 0.075f * (1f - ph) * tw * appear, k * 40f + t * 60f, if (k % 3 == 0) 0xFFFFE08A.toInt() else if (k % 3 == 1) 0xFFFFFFFF.toInt() else 0xFFFFB8EC.toInt(), 1f - ph, true)
    }
    // rayons qui tournent lentement derrière elle
    for (k in 0 until 10) {
        val len = size * (0.92f + 0.14f * sin(t * 2.6f + k * 1.3f)) * appear
        g.ray(c, cx, cy, t * 20f + k * 36f, len, size * (if (k % 2 == 0) 0.085f else 0.05f), g.glowWarm, 0.34f)
    }
    g.glow(c, cx, cy, size * (1.02f + 0.06f * sin(t * 4.2f)) * appear, g.glowPink, 0.50f)
    g.glow(c, cx, cy, size * 0.74f * appear, g.glowWhite, 0.62f)
    drawOrbits(c, g, cx, cy, size, t, false, appear)
    superStarAngles(t, g.ang); model.orient(g.ang[0], g.ang[1], g.ang[2])
    model.draw(c, g, cx, cy, r, t, 0f, 0.5f + 0.5f * sin(t * 4.2f), dp)
    // éclats de lumière : sur les pointes à tour de rôle, et un reflet fixe en haut à gauche
    for (i in 0 until 5) {
        var tw = max(0f, sin(t * 3.3f + i * 1.9f)); tw *= tw; tw *= tw; tw *= tw
        if (tw > 0.02f) {
            g.glow(c, model.sx[i * 2], model.sy[i * 2], size * 0.16f * tw, g.glowWhite, 0.9f * tw)
            g.spark(c, model.sx[i * 2], model.sy[i * 2], size * 0.20f * tw, t * 30f, 0xFFFFFFFF.toInt(), tw, true)
        }
    }
    val gl = 0.6f + 0.4f * sin(t * 5.1f)
    g.spark(c, cx - r * 0.30f, cy - r * 0.34f, size * 0.10f * gl, 12f, 0xFFFFFFFF.toInt(), 0.9f, true)
    drawOrbits(c, g, cx, cy, size, t, true, appear)
}

/** La super étoile dans son emplacement (elle déborde volontairement : halo, traîne). */
@Composable
internal fun SuperStarView() {
    val model = remember { SuperStarModel() }
    val gfx = remember { SuperStarGfx() }
    val born = remember { SuperStarClock.now() }
    val frame = remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { frame.intValue++ } }
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        @Suppress("UNUSED_VARIABLE") val f = frame.intValue        // lu ici : seul le dessin est refait à chaque image
        val t = SuperStarClock.now()
        drawIntoCanvas { drawSuperStarIdle(it.nativeCanvas, gfx, model, size.width / 2f, size.height / 2f, size.minDimension, t, t - born, density) }
    }
}

/**
 * L'éclatement de la super étoile, du toucher jusqu'à la dernière étincelle. Tout est tiré au sort une fois, au
 * toucher ; le dessin ne fait ensuite que lire ces tableaux.
 */
internal class SuperStarBurst {
    companion object {
        const val T_ANT = 0.33f          // élan avant l'explosion (calé sur la montée du jingle)
        const val DUR = 2.50f
        const val N_DUST = 96
        const val N_COMET = 18           // une petite étoile par point de bonus
        const val N_RAY = 12
        private const val WAVE_S = 0.85f
        private val DUST_COL = intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFE98A.toInt(), 0xFFFFB0E0.toInt(), 0xFF9BEAFF.toInt(), 0xFFB9FFCB.toInt(), 0xFFD9C2FF.toInt())
        // gamme qui monte pour les étoiles qui arrivent au score
        private val NOTES = doubleArrayOf(1046.5, 1174.66, 1318.51, 1567.98, 1760.0, 2093.0, 2349.32, 2637.02, 3135.96)
    }

    var token by mutableIntStateOf(0); private set
    var active by mutableStateOf(false); private set
    /** Secondes de JEU écoulées depuis le toucher (rien n'avance en pause). */
    private var t = 0f
    private var lastNs = 0L
    var ox = 0f; private set
    var oy = 0f; private set
    var size = 1f; private set
    private var tapT = 0f
    // orientation de l'étoile au toucher (lacet ramené entre -π et π) : elle revient de face pendant l'élan
    private var yaw0 = 0f; private var pitch0 = 0f; private var roll0 = 0f
    private val ang = FloatArray(3)
    val o0 = FloatArray(9)
    private var exploded = false
    // éclats (un par facette) : position de départ (en rayons), vitesse (px/s), axe et vitesse de rotation, durée
    val shX = FloatArray(SuperStarModel.NT); val shY = FloatArray(SuperStarModel.NT); val shZ = FloatArray(SuperStarModel.NT)
    val shVx = FloatArray(SuperStarModel.NT); val shVy = FloatArray(SuperStarModel.NT); val shVz = FloatArray(SuperStarModel.NT)
    val shAx = FloatArray(SuperStarModel.NT); val shAy = FloatArray(SuperStarModel.NT); val shAz = FloatArray(SuperStarModel.NT)
    val shW = FloatArray(SuperStarModel.NT); val shLife = FloatArray(SuperStarModel.NT)
    var grav = 0f; private set
    // poussière d'étoiles
    private val duA = FloatArray(N_DUST); private val duV = FloatArray(N_DUST); private val duL = FloatArray(N_DUST); private val duS = FloatArray(N_DUST)
    private val duP = FloatArray(N_DUST); private val duC = IntArray(N_DUST)
    // étoiles du score : écart de départ, bosse de la trajectoire, arrivée
    private val coA = FloatArray(N_COMET); private val coD = FloatArray(N_COMET); private val coB = FloatArray(N_COMET); private val coDone = BooleanArray(N_COMET)
    private val rayA = FloatArray(N_RAY); private val rayL = FloatArray(N_RAY)
    /** Points de bonus pas encore versés au score. */
    private var pending = 0
    private var comets = false
    private var arrived = 0
    private var chipPulse = 0f
    private var maxR = 1f
    private val popAt = FloatArray(16)

    /** Le joueur vient de toucher la super étoile en ([center]), de taille [sizePx]. [bonus] points seront versés. */
    fun start(center: Offset, sizePx: Float, bonus: Int, controller: ArcadeController) {
        flush(controller)
        ox = center.x; oy = center.y; size = sizePx
        t = 0f; lastNs = 0L; tapT = SuperStarClock.now()
        superStarAngles(tapT, ang)
        val tau = 2f * PI.toFloat()
        yaw0 = ang[0] - tau * floor(ang[0] / tau + 0.5f); pitch0 = ang[1]; roll0 = ang[2]
        exploded = false; arrived = 0; chipPulse = 0f
        pending = bonus
        for (i in 0 until N_COMET) coDone[i] = false
        for (i in popAt.indices) popAt[i] = -1f
        val rnd = Random(System.nanoTime())
        for (i in 0 until N_DUST) {
            duA[i] = rnd.nextFloat() * 6.2832f; duV[i] = 0.7f + 3.6f * sqrt(rnd.nextFloat()); duL[i] = 1.0f + 1.1f * rnd.nextFloat()
            duS[i] = 0.028f + 0.05f * rnd.nextFloat(); duP[i] = rnd.nextFloat() * 6.28f; duC[i] = DUST_COL[rnd.nextInt(DUST_COL.size)]
        }
        for (i in 0 until N_COMET) { coA[i] = i * 6.2832f / N_COMET + (rnd.nextFloat() - 0.5f) * 0.25f; coD[i] = 0.55f + 0.55f * rnd.nextFloat(); coB[i] = (rnd.nextFloat() - 0.5f) * 1.1f }
        for (i in 0 until N_RAY) { rayA[i] = i * 30f + (rnd.nextFloat() - 0.5f) * 14f; rayL[i] = 0.7f + 0.3f * rnd.nextFloat() }
        for (i in 0 until SuperStarModel.NT) {
            var ax = rnd.nextFloat() - 0.5f; var ay = rnd.nextFloat() - 0.5f; var az = rnd.nextFloat() - 0.5f
            val l = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(1e-3f); ax /= l; ay /= l; az /= l
            shAx[i] = ax; shAy[i] = ay; shAz[i] = az
            shW[i] = (4f + 8f * rnd.nextFloat()) * (if (rnd.nextBoolean()) 1f else -1f)
            shLife[i] = 0.95f + 0.75f * rnd.nextFloat()
            shVx[i] = 2.0f + 3.4f * rnd.nextFloat()                              // (vitesse : multipliée par la direction à l'explosion)
        }
        active = true
        token++
    }

    /** Arrête tout de suite (nouvelle partie) ; le bonus restant est versé. */
    fun cancel(controller: ArcadeController) { flush(controller); active = false }

    /** Verse d'un coup le bonus encore en route (fin de partie imminente, animation interrompue). */
    fun flush(controller: ArcadeController) {
        if (pending > 0) { controller.addPoints(pending); pending = 0 }
    }

    /** Position de l'étoile du score n° [i] à [s] secondes de l'explosion ; renvoie l'avancement de son vol (≥ 1 = arrivée). */
    private fun cometAt(i: Int, s: Float, ax: Float, ay: Float, out: FloatArray): Float {
        val p0x = ox + cos(coA[i]) * size * coD[i] * easeOut3(s / 0.30f); val p0y = oy + sin(coA[i]) * size * coD[i] * easeOut3(s / 0.30f) + sin(s * 6f + i) * size * 0.02f
        val dep = 0.34f + i * 0.045f
        val u = (s - dep) / 0.55f
        if (u <= 0f) { out[0] = p0x; out[1] = p0y; return u }
        val e = u.coerceAtMost(1f); val k = e * e * (0.6f + 0.4f * e)                 // elle démarre doucement puis file
        val dx = ax - p0x; val dy = ay - p0y
        val qx = p0x + dx * 0.45f - dy * coB[i] * 0.45f; val qy = p0y + dy * 0.45f + dx * coB[i] * 0.45f
        val w = 1f - k
        out[0] = w * w * p0x + 2f * w * k * qx + k * k * ax; out[1] = w * w * p0y + 2f * w * k * qy + k * k * ay
        return u
    }
    private val cp = FloatArray(2)

    /**
     * Avance d'une image : ralenti du ciel, explosion, étoiles soufflées par l'onde, points versés à l'arrivée de chaque
     * petite étoile. [anchor] = position du score dans ce calque (non spécifiée = pas de score affiché).
     */
    fun step(nowNs: Long, context: Context, controller: ArcadeController, field: StarField, model: SuperStarModel, anchor: Offset, w: Float, h: Float, onSweep: (Int) -> Unit) {
        if (!active) return
        val dt = if (lastNs == 0L) 0f else ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastNs = nowNs
        if (controller.phase != ArcadePhase.PLAYING) { flush(controller); field.timeScale = 1f; active = false; return }
        if (controller.paused || w <= 0f) return
        t += dt
        // la partie se termine : tout ce qui est encore en route est versé avant le décompte final
        if (controller.timeLeftMs < 260L) flush(controller)
        // le ciel ralentit pendant l'élan, puis reprend sa vitesse
        field.timeScale = if (t < T_ANT) 1f - 0.88f * smooth(t / 0.10f) else 0.12f + 0.88f * smooth((t - T_ANT) / 0.55f)
        if (!exploded && t >= T_ANT) {
            exploded = true
            Haptics.success(context)
            // les éclats partent de la position qu'avaient les facettes à cet instant
            windUp(model, 1f)
            model.copyOrientation(o0)
            grav = size * 2.6f
            for (i in 0 until SuperStarModel.NT) {
                val x = o0[0] * model.gx[i] + o0[1] * model.gy[i] + o0[2] * model.gz[i]; val y = o0[3] * model.gx[i] + o0[4] * model.gy[i] + o0[5] * model.gz[i]; val z = o0[6] * model.gx[i] + o0[7] * model.gy[i] + o0[8] * model.gz[i]
                shX[i] = x * 1.25f; shY[i] = y * 1.25f; shZ[i] = z * 1.25f
                val l = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-3f)
                val v = shVx[i] * size
                shVx[i] = x / l * v; shVy[i] = y / l * v + size * 0.9f; shVz[i] = z / l * v * 0.5f
            }
            maxR = max(max(dist(0f, 0f), dist(w, 0f)), max(dist(0f, h), dist(w, h)))
            comets = controller.scored && anchor.isSpecified && controller.timeLeftMs > 2600L
            if (!comets) flush(controller)
            // chaque étoile en vol éclatera quand l'onde passera sur elle
            for (i in 0 until min(field.n, popAt.size)) {
                popAt[i] = -1f
                if (!field.live[i]) continue
                val x = field.cx[i]; val y = field.cy[i]; val half = field.size[i] / 2f
                if (x < -half || x > w + half || y < -half || y > h + half) continue
                val d = (dist(x, y) - size * 0.3f).coerceAtLeast(0f) / maxR
                // rayon de l'onde = maxR · easeOut3(s / WAVE_S) : on inverse pour trouver l'instant du passage
                val k = 1f - Math.cbrt((1f - d.coerceAtMost(0.999f)).toDouble()).toFloat()
                popAt[i] = T_ANT + k * WAVE_S
            }
        }
        if (exploded) {
            for (i in 0 until min(field.n, popAt.size)) if (popAt[i] >= 0f && t >= popAt[i]) { popAt[i] = -1f; onSweep(i) }
            val s = t - T_ANT
            if (comets) {
                var landed = false
                for (i in 0 until N_COMET) {
                    if (coDone[i]) continue
                    if (cometAt(i, s, anchor.x, anchor.y, cp) >= 1f) {
                        coDone[i] = true; chipPulse = 1f; landed = true; arrived++
                        if (pending > 0) { pending--; controller.addPoints(1) }
                    }
                }
                // un tintement par arrivée, de plus en plus aigu (le score « se compte »)
                if (landed) SoundEngine.playXylo(NOTES[(arrived - 1) % NOTES.size], 110, 0.26f)
            }
        }
        chipPulse = max(0f, chipPulse - dt * 5f)
        if (t >= DUR) { flush(controller); field.timeScale = 1f; active = false }
    }

    private fun dist(x: Float, y: Float): Float { val dx = x - ox; val dy = y - oy; return sqrt(dx * dx + dy * dy) }
    /**
     * Pose pendant l'élan ([u] de 0 à 1) : elle se remet de face, puis s'emballe comme une toupie (un tour et un
     * cinquième : elle finit droite, pointe en haut), toujours bien lisible.
     */
    private fun windUp(model: SuperStarModel, u: Float) {
        val k = 1f - smooth(u * 2.2f)
        model.orient(yaw0 * k, pitch0 * k, roll0 * k - 2.4f * PI.toFloat() * u * u * u)
    }

    fun draw(c: Canvas, g: SuperStarGfx, model: SuperStarModel, w: Float, h: Float, anchor: Offset, dp: Float) {
        if (!active) return
        val t = this.t
        val diag = sqrt(w * w + h * h)
        if (t < T_ANT || !exploded) {
            // ---------------- 1) l'élan : elle se contracte, s'emballe, chauffe à blanc ; le ciel s'assombrit autour d'elle
            val u = (t / T_ANT).coerceIn(0f, 1f)
            g.vignette(c, ox, oy, diag, 0.42f * smooth(u * 1.6f))
            val sc = if (u < 0.35f) 1f - 0.20f * easeOut3(u / 0.35f) else 0.80f + 0.56f * ((u - 0.35f) / 0.65f) * ((u - 0.35f) / 0.65f)
            val jx = sin(t * 190f) * size * 0.022f * u; val jy = cos(t * 163f) * size * 0.022f * u
            val cx = ox + jx; val cy = oy + jy
            for (k in 0 until 10) g.ray(c, cx, cy, tapT * 20f + k * 36f + u * 50f, size * (0.95f + 1.5f * u * u), size * 0.07f * (1f + u), g.glowWarm, 0.34f + 0.5f * u)
            g.glow(c, cx, cy, size * (1.0f + 0.8f * u), g.glowPink, 0.5f + 0.4f * u)
            g.glow(c, cx, cy, size * (0.74f + 0.45f * u * u), g.glowWhite, 0.62f + 0.30f * u)
            windUp(model, u)
            model.draw(c, g, cx, cy, size * STAR_R * sc, tapT + t, 0.85f * u * u * u, 1f, dp)
            // la lumière fuse entre les facettes
            for (k in 0 until 10) g.ray(c, cx, cy, k * 36f + 18f - u * 90f, size * (0.3f + 1.9f * u * u), size * 0.022f, g.glowWhite, u)
            g.glow(c, cx, cy, size * 0.5f * u * u, g.glowWhite, u)
            return
        }
        val s = t - T_ANT
        // ---------------- 2) l'explosion
        g.vignette(c, ox, oy, diag, 0.42f * (1f - smooth(s / 0.6f)))
        // rayons qui jaillissent
        if (s < 0.6f) {
            val reach = min(w, h) * (0.25f + 0.85f * easeOut3(s / 0.35f))
            for (k in 0 until N_RAY) g.ray(c, ox, oy, rayA[k] + s * 30f, reach * rayL[k], size * (0.09f + 0.05f * (k % 3)), if (k % 2 == 0) g.glowWarm else g.glowWhite, 0.60f * (1f - s / 0.6f))
        }
        // ondes de choc : l'arc-en-ciel qui balaie l'écran, doublé d'un fin anneau blanc
        val u1 = s / WAVE_S
        if (u1 < 1f) {
            val r1 = maxR * easeOut3(u1) + size * 0.3f
            val a1 = (1f - u1); val al = a1 * sqrt(a1)
            val rw = size * (0.30f * (1f - u1) + 0.07f)
            g.rainbowRing(c, ox, oy, r1, rw, al)
            g.whiteRing(c, ox, oy, r1 + rw * 0.5f + size * 0.012f, size * 0.024f, al)
        }
        val u2 = (s - 0.13f) / 0.95f
        if (u2 > 0f && u2 < 1f) g.whiteRing(c, ox, oy, maxR * 0.8f * easeOut3(u2) + size * 0.2f, size * 0.04f * (1f - u2) + dp, 0.55f * (1f - u2))
        // cœur de lumière
        if (s < 0.5f) {
            val kc = 1f - s / 0.5f
            g.glow(c, ox, oy, size * (0.8f + 1.7f * easeOut3(s / 0.42f)), g.glowWarm, 0.80f * kc * kc)
            g.glow(c, ox, oy, size * (0.6f + 0.9f * easeOut3(s / 0.25f)), g.glowWhite, (1f - s / 0.26f).coerceAtLeast(0f))
        }
        // ---------------- 3) la retombée : poussière d'étoiles
        for (i in 0 until N_DUST) {
            val life = duL[i]
            if (s >= life) continue
            val kd = (1f - exp(-3.0f * s)) / 3.0f
            val d = duV[i] * size * kd
            val x = ox + cos(duA[i]) * d; val y = oy + sin(duA[i]) * d + size * 0.55f * s * s
            val f = 1f - s / life
            val tw = 0.45f + 0.55f * abs(sin(s * 11f + duP[i]))
            val r = size * duS[i] * tw * (0.4f + 0.6f * f) * min(1f, 0.30f + s * 2.4f)      // (fines au départ : pas de paquet blanc)
            val a = f * min(1f, 0.25f + s * 2.5f)
            if (i % 3 == 0) g.glow(c, x, y, r * 1.5f, g.glowWhite, a)
            else g.spark(c, x, y, r * 1.6f, duP[i] * 57f + s * 90f, duC[i], a, true)
        }
        // les 60 facettes, devenues éclats
        model.drawShards(c, g, this, ox, oy, size * STAR_R, s, tapT + t, dp)
        // étoiles du score : elles jaillissent, hésitent, puis filent une à une vers le compteur
        if (comets) {
            for (i in 0 until N_COMET) {
                if (coDone[i]) continue
                for (m in 3 downTo 0) {
                    val u = cometAt(i, s - m * 0.028f, anchor.x, anchor.y, cp)
                    val born = easeOut3((s - 0.06f) / 0.24f)
                    val r = size * 0.085f * born * (1f - 0.30f * u.coerceIn(0f, 1f))
                    if (m == 0) {
                        g.glow(c, cp[0], cp[1], r * 2.3f, g.glowWarm, 0.5f * born)
                        g.mini(c, cp[0], cp[1], r, s * 320f + i * 40f, 1f)
                    } else if (u > 0f) g.glow(c, cp[0], cp[1], r * (1.9f - m * 0.3f), g.glowWarm, 0.45f - m * 0.11f)
                }
            }
            if (chipPulse > 0.01f) {
                g.glow(c, anchor.x, anchor.y, size * (0.22f + 0.22f * chipPulse), g.glowWarm, 0.85f * chipPulse)
                g.spark(c, anchor.x, anchor.y, size * 0.30f * chipPulse, s * 200f, 0xFFFFFFFF.toInt(), chipPulse, true)
            }
        }
        if (!comets) {
            // pas de score à l'écran (niveau bébé, ou fin de partie toute proche) : les petites étoiles s'envolent et s'effacent
            val fade = 1f - smooth((s - 0.75f) / 0.65f)
            if (fade > 0.01f) {
                val e = easeOut3(s / 0.30f); val up = max(0f, s - 0.30f)
                val r = size * 0.085f * easeOut3((s - 0.06f) / 0.24f)
                for (i in 0 until N_COMET) {
                    val x = ox + cos(coA[i]) * size * coD[i] * (e + 0.25f * up); val y = oy + sin(coA[i]) * size * coD[i] * (e + 0.25f * up) - size * 0.9f * up * up
                    g.glow(c, x, y, r * 2.3f, g.glowWarm, 0.5f * fade)
                    g.mini(c, x, y, r, s * 320f + i * 40f, fade)
                }
            }
        }
        // éclair blanc, très bref
        if (s < 0.18f) { val k = 1f - s / 0.18f; g.flash(c, w, h, 0.50f * k * k) }
    }
}

/**
 * Calque de l'éclatement, posé sur tout le terrain. [onSweep] est appelé quand l'onde atteint l'étoile d'un emplacement.
 */
@Composable
internal fun SuperStarBurstLayer(burst: SuperStarBurst, controller: ArcadeController, field: StarField, onSweep: (Int) -> Unit) {
    val context = LocalContext.current
    val model = remember { SuperStarModel() }
    val gfx = remember { SuperStarGfx() }
    val frame = remember { mutableIntStateOf(0) }
    var layerPos by remember { mutableStateOf(Offset.Zero) }
    var layerW by remember { mutableStateOf(0f) }
    var layerH by remember { mutableStateOf(0f) }
    val sweep by androidx.compose.runtime.rememberUpdatedState(onSweep)
    LaunchedEffect(burst.token) {
        if (burst.token == 0) return@LaunchedEffect
        val mine = burst.token
        try {
            val onStar: (Int) -> Unit = { sweep(it) }
            while (burst.active) withFrameNanos { now ->
                val a = controller.scoreAnchor
                burst.step(now, context, controller, field, model, if (a.isSpecified) a - layerPos else Offset.Unspecified, layerW, layerH, onStar)
                frame.intValue++
            }
        } finally {
            // (calque retiré en cours de route : le ciel reprend sa vitesse, le bonus restant est versé —
            // sauf si une autre super étoile vient d'être touchée : son bonus à elle est encore en route)
            if (burst.token == mine) {
                field.timeScale = 1f
                burst.flush(controller)
            }
        }
    }
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize().onGloballyPositioned { layerPos = it.positionInRoot(); layerW = it.size.width.toFloat(); layerH = it.size.height.toFloat() }) {
        @Suppress("UNUSED_VARIABLE") val f = frame.intValue
        if (!burst.active) return@Canvas
        val a = controller.scoreAnchor
        drawIntoCanvas { burst.draw(it.nativeCanvas, gfx, model, size.width, size.height, if (a.isSpecified) a - layerPos else Offset.Unspecified, density) }
    }
}
