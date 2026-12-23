package com.goodbrainrot.app.ui.sling

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import java.util.Random

// ===========================================================================
// Le lance-pastèque — gouttes de jus, éclats, confettis, poussière, étincelles, flocons. Un seul tableau, dessiné en un
// appel (voir SlingGl). Aucune allocation après la construction. Le hasard d'ici ne touche jamais au moteur.
// ===========================================================================
internal class SlingFx {
    companion object {
        const val MAX = 420
        const val DECALS = 28
        /** Par vignette : centre(3) taille(1) axe(3) angle(1) couleur(4) sorte(1). */
        const val STRIDE = 13
        const val DROP = 0f; const val PUFF = 1f; const val SPARK = 2f; const val CARD = 3f; const val RING = 4f; const val SPLAT = 5f
        const val STREAK = 6f; const val DOT = 7f; const val FLAKE = 8f; const val TARGET = 9f; const val CHIP = 10f
    }

    private val rnd = Random(7)
    private val k = FloatArray(MAX); private val x = FloatArray(MAX); private val y = FloatArray(MAX); private val z = FloatArray(MAX)
    private val vx = FloatArray(MAX); private val vy = FloatArray(MAX); private val vz = FloatArray(MAX)
    private val s0 = FloatArray(MAX); private val s1 = FloatArray(MAX); private val life = FloatArray(MAX); private val age = FloatArray(MAX)
    private val r = FloatArray(MAX); private val g = FloatArray(MAX); private val b = FloatArray(MAX); private val a = FloatArray(MAX)
    private val ang = FloatArray(MAX); private val spin = FloatArray(MAX); private val grav = FloatArray(MAX); private val drag = FloatArray(MAX)
    private var n = 0
    // taches de jus au sol : les plus anciennes s'effacent
    private val dx = FloatArray(DECALS); private val dz = FloatArray(DECALS); private val ds = FloatArray(DECALS); private val da = FloatArray(DECALS); private val dr = FloatArray(DECALS)
    private val dc = IntArray(DECALS); private var dn = 0

    /** Vignettes prêtes à dessiner. */
    val out = FloatArray((MAX + 120) * STRIDE); var outN = 0; private set
    val decal = FloatArray(DECALS * STRIDE); var decalN = 0; private set

    /** Le sol reçoit les taches jusqu'à cette distance du centre (île volante). */
    var groundR = 1e9f

    fun clear() { n = 0; dn = 0; da.fill(0f) }
    fun f() = rnd.nextFloat()
    fun s() = rnd.nextFloat() * 2f - 1f

    fun emit(kind: Float, px: Float, py: Float, pz: Float, ux: Float, uy: Float, uz: Float, size: Float, size1: Float, sec: Float, col: Int, alpha: Float, gravity: Float, dragK: Float) {
        // plein : la plus ancienne vignette cède sa place
        val i = if (n < MAX) n++ else rnd.nextInt(MAX)
        k[i] = kind; x[i] = px; y[i] = py; z[i] = pz; vx[i] = ux; vy[i] = uy; vz[i] = uz; s0[i] = size; s1[i] = size1; life[i] = sec; age[i] = 0f
        r[i] = ((col shr 16) and 255) / 255f; g[i] = ((col shr 8) and 255) / 255f; b[i] = (col and 255) / 255f; a[i] = alpha
        ang[i] = f() * 6.28f; spin[i] = s() * 9f; grav[i] = gravity; drag[i] = dragK
    }

    /** Gerbe de gouttes brillantes. */
    fun juice(px: Float, py: Float, pz: Float, col: Int, count: Int, speed: Float, ux: Float = 0f, uy: Float = 0f, uz: Float = 0f) {
        repeat(count) {
            val q = speed * (0.35f + 0.65f * f())
            emit(DROP, px + s() * 0.2f, py + s() * 0.2f, pz + s() * 0.2f, ux + s() * q, uy + (0.2f + f()) * q, uz + s() * q, 0.05f + 0.11f * f() * f(), 0.03f, 0.7f + 0.7f * f(), col, 1f, 12f, 0.3f)
        }
    }

    fun puff(px: Float, py: Float, pz: Float, col: Int, count: Int, size: Float, alpha: Float = 0.5f) {
        repeat(count) { emit(PUFF, px + s() * size * 0.5f, py + f() * size * 0.3f, pz + s() * size * 0.5f, s() * 1.6f, 0.4f + f() * 1.1f, s() * 1.6f, size * 0.5f, size * (1f + f() * 0.6f), 0.7f + 0.5f * f(), col, alpha, -0.3f, 1.8f) }
    }

    fun confetti(px: Float, py: Float, pz: Float, count: Int, speed: Float) {
        repeat(count) { i -> emit(CARD, px + s() * 0.4f, py + s() * 0.4f, pz + s() * 0.4f, s() * speed, (0.35f + f()) * speed, s() * speed, 0.11f + 0.08f * f(), 0.11f, 1.9f + 1.2f * f(), CONFETTI[i % CONFETTI.size], 1f, 5f, 1.5f) }
    }

    fun chips(px: Float, py: Float, pz: Float, col: Int, count: Int, speed: Float, size: Float = 0.12f) {
        repeat(count) { emit(CHIP, px + s() * 0.4f, py + s() * 0.4f, pz + s() * 0.4f, s() * speed, (0.1f + f()) * speed, s() * speed, size * (0.5f + f()), size * 0.3f, 0.7f + 0.6f * f(), col, 1f, 13f, 0.4f) }
    }

    fun sparks(px: Float, py: Float, pz: Float, col: Int, count: Int, speed: Float, size: Float = 0.3f) {
        repeat(count) { emit(SPARK, px + s() * 0.3f, py + s() * 0.3f, pz + s() * 0.3f, s() * speed, s() * speed + 0.5f, s() * speed, size * (0.5f + 0.7f * f()), 0f, 0.35f + 0.4f * f(), col, 0.9f, 1f, 2.2f) }
    }

    fun ring(px: Float, py: Float, pz: Float, col: Int, size: Float, sec: Float = 0.45f, alpha: Float = 0.7f) = emit(RING, px, py, pz, 0f, 0f, 0f, size * 0.15f, size, sec, col, alpha, 0f, 0f)

    fun splat(px: Float, pz: Float, col: Int, size: Float) {
        if (px * px + pz * pz > groundR * groundR) return
        val i = dn++ % DECALS
        dx[i] = px; dz[i] = pz; ds[i] = size; da[i] = 1f; dr[i] = f() * 6.28f; dc[i] = col
    }

    /** Vignette d'une seule image (points de visée, traînée, anneau de cible…), à ajouter après [update]. */
    fun once(kind: Float, px: Float, py: Float, pz: Float, size: Float, ax: Float, ay: Float, az: Float, angle: Float, cr: Float, cg: Float, cb: Float, ca: Float) {
        if (outN * STRIDE + STRIDE > out.size) return
        put(out, outN++, kind, px, py, pz, size, ax, ay, az, angle, cr, cg, cb, ca)
    }

    private fun put(d: FloatArray, i: Int, kind: Float, px: Float, py: Float, pz: Float, size: Float, ax: Float, ay: Float, az: Float, angle: Float, cr: Float, cg: Float, cb: Float, ca: Float) {
        val o = i * STRIDE
        d[o] = px; d[o + 1] = py; d[o + 2] = pz; d[o + 3] = size; d[o + 4] = ax; d[o + 5] = ay; d[o + 6] = az; d[o + 7] = angle
        d[o + 8] = cr; d[o + 9] = cg; d[o + 10] = cb; d[o + 11] = ca; d[o + 12] = kind
    }

    /** [dt] : temps du jeu (ralenti compris). */
    fun update(dt: Float) {
        var i = 0
        while (i < n) {
            age[i] += dt
            val dead = age[i] >= life[i]
            if (!dead) {
                val q = 1f / (1f + drag[i] * dt)
                vx[i] *= q; vz[i] *= q; vy[i] = (vy[i] - grav[i] * dt) * q
                x[i] += vx[i] * dt; y[i] += vy[i] * dt; z[i] += vz[i] * dt; ang[i] += spin[i] * dt
                if (y[i] < 0.03f && vy[i] < 0f && k[i] != PUFF && x[i] * x[i] + z[i] * z[i] < groundR * groundR) {
                    // une grosse goutte fait une petite tache ; le reste s'arrête là
                    if (k[i] == DROP && s0[i] > 0.1f) { splat(x[i], z[i], color(i), s0[i] * 3.2f); age[i] = life[i] }
                    else if (k[i] == CHIP) { vy[i] = -vy[i] * 0.35f; vx[i] *= 0.5f; vz[i] *= 0.5f; y[i] = 0.03f }
                    else { vx[i] = 0f; vy[i] = 0f; vz[i] = 0f; spin[i] = 0f; y[i] = 0.03f }
                }
            }
            if (age[i] >= life[i]) {
                val m = --n
                if (m != i) {
                    k[i] = k[m]; x[i] = x[m]; y[i] = y[m]; z[i] = z[m]; vx[i] = vx[m]; vy[i] = vy[m]; vz[i] = vz[m]; s0[i] = s0[m]; s1[i] = s1[m]; life[i] = life[m]; age[i] = age[m]
                    r[i] = r[m]; g[i] = g[m]; b[i] = b[m]; a[i] = a[m]; ang[i] = ang[m]; spin[i] = spin[m]; grav[i] = grav[m]; drag[i] = drag[m]
                }
            } else i++
        }
        outN = 0
        for (j in 0 until n) {
            val t = age[j] / life[j]
            val size = s0[j] + (s1[j] - s0[j]) * (if (k[j] == RING || k[j] == PUFF) 1f - (1f - t) * (1f - t) else t)
            val fade = when (k[j]) { DROP, CHIP -> 1f; CARD -> if (t > 0.8f) (1f - t) * 5f else 1f; PUFF -> (1f - t) * minOf(t * 8f, 1f); else -> 1f - t }
            var ax = 0f; var ay = 1f; var az = 0f
            if (k[j] == CARD || k[j] == CHIP) { ax = sin(ang[j]); ay = cos(ang[j] * 0.7f); az = cos(ang[j]) }
            else if (k[j] == DROP) { ax = vx[j]; ay = vy[j]; az = vz[j] }
            put(out, outN++, k[j], x[j], y[j], z[j], size, ax, ay, az, ang[j], r[j], g[j], b[j], a[j] * fade)
        }
        decalN = 0
        for (j in 0 until DECALS) if (da[j] > 0f) {
            da[j] -= dt * 0.035f
            val c = dc[j]
            put(decal, decalN++, SPLAT, dx[j], 0.02f + j * 0.0006f, dz[j], ds[j], 0f, 1f, 0f, dr[j], ((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f, minOf(da[j] * 2f, 0.72f))
        }
    }

    private fun color(i: Int) = ((r[i] * 255f).toInt() shl 16) or ((g[i] * 255f).toInt() shl 8) or (b[i] * 255f).toInt()
    private val CONFETTI = intArrayOf(0xFF4D5E, 0xFFC93C, 0x3DBB6C, 0x3E8BFF, 0xFF8A2B, 0xB65CFF, 0xFF7EC2, 0xFFFFFF)
}

internal fun len3(x: Float, y: Float, z: Float) = sqrt(x * x + y * y + z * z)
