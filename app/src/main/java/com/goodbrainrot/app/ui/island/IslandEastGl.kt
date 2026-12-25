package com.goodbrainrot.app.ui.island

import android.opengl.GLES20
import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.TAU
import com.goodbrainrot.app.ui.garden.mixf
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.island.EastWorld.Slot
import com.goodbrainrot.app.ui.island.IslandWorld.GRASS
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// L'île d'à côté — animation : chaque emplacement joue en boucle une petite scène
// de son jeu (voir EastWorld et EastModel). Tout dépend seulement du temps, sans
// aucune allocation par image. Toucher un lieu le fait rebondir et s'emballer.
// Les positions sont dans le repère de l'île ; [at] les pose dans le monde.
// ===========================================================================

internal class EastScene(val model: EastModel, private val sync: IslandSync) {
    private val day = sync.day
    private val base = FloatArray(16).also { Matrix.setIdentityM(it, 0); Matrix.translateM(it, 0, EastWorld.X, 0f, EastWorld.Z) }
    private val spot = Array(Slot.entries.size) { FloatArray(16) }
    private val a = FloatArray(16); private val b = FloatArray(16); private val c = FloatArray(16); private val roll = FloatArray(16).also { Matrix.setIdentityM(it, 0) }; private val tmp = FloatArray(16)
    private val pi = PI.toFloat()
    private fun has(s: Slot) = model.has(s)
    private var lastTap = 0L
    /** Horloge de chaque scène : elle s'accélère un instant quand on touche le lieu. */
    private val clock = FloatArray(Slot.entries.size) { it * 1.7f }
    private var drop = 0f

    /** Position d'une pièce qui porte une ombre douce (repère de l'île) : relevées par [draw], lues par [lights]. */
    private val shX = FloatArray(24); private val shY = FloatArray(24); private val shZ = FloatArray(24); private val shR = FloatArray(24); private val shA = FloatArray(24); private var shN = 0
    private fun shade(x: Float, y: Float, z: Float, r: Float, k: Float) { if (shN < shX.size) { shX[shN] = x; shY[shN] = y; shZ[shN] = z; shR[shN] = r; shA[shN] = k; shN++ } }

    // boules de neige, pastèque : passage d'une étape à l'autre (éclats une seule fois)
    private var snowHit = false; private var melonHit = false; private var frogHop = -1
    private var ballA = 0f
    private var snowX = 0f; private var snowY = 0f; private var snowZ = 0f
    private val brX = FloatArray(BRK); private val brY = FloatArray(BRK); private val brZ = FloatArray(BRK)

    private companion object {
        const val BRK = 9; const val SHOT = 7.2f; const val THROWN = 4.6f; const val HOP = 1.15f
        val RED = floatArrayOf(0.94f, 0.27f, 0.22f); val CYAN = floatArrayOf(0.2f, 0.72f, 0.95f); val ORANGE = floatArrayOf(1f, 0.55f, 0.2f)
        val COLORS = arrayOf(floatArrayOf(0.94f, 0.28f, 0.24f), floatArrayOf(0.24f, 0.56f, 0.94f), floatArrayOf(1f, 0.77f, 0.19f), floatArrayOf(0.27f, 0.76f, 0.35f))
        val ROPE = floatArrayOf(1f, 1f, 1f)
    }

    private fun step1(u: Float) = u.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    private fun burst(r: IslandRenderer, x: Float, y: Float, z: Float, n: Int, v: Float, cr: Float, cg: Float, cb: Float, s: Float) = r.burst(EastWorld.X + x, y, EastWorld.Z + z, n, v, cr, cg, cb, s)

    fun step(r: IslandRenderer, t: Float, dt: Float, now: Long) {
        val hit = sync.eastTapAt; val which = sync.eastTap
        val d = (now - hit) / 1000f
        for (s in Slot.entries) {
            val i = s.ordinal; val on = which == i && hit != 0L && d in 0f..1.4f
            clock[i] += dt * (if (on) 1f + 2.6f * (1f - d / 1.4f) else 1f)
            val m = spot[i]; System.arraycopy(base, 0, m, 0, 16)
            if (on) {
                val sy = 1f - 0.17f * sin(d * 22f) * exp(-d * 5f); val sx = 1f / sqrt(sy)
                val yb = if (s == Slot.CUBES) EastWorld.FL_Y else if (s == Slot.DRAGON || s == Slot.MARBLE) 0f else GRASS
                Matrix.translateM(m, 0, s.x, yb, s.z); Matrix.scaleM(m, 0, sx, sy, sx); Matrix.translateM(m, 0, -s.x, -yb, -s.z)
            }
        }
        if (hit != lastTap && which in Slot.entries.indices) {
            lastTap = hit; val s = Slot.entries[which]
            burst(r, s.x, s.tipY - 0.4f, s.z, 18, 1.6f, 1f, 0.92f, 0.55f, 0.16f); burst(r, s.x, s.tipY - 0.4f, s.z, 8, 1.1f, 1f, 1f, 1f, 0.12f)
        }
        // jet de la fontaine
        drop -= dt
        if (drop <= 0f && sync.trip > 0.4f) { drop = 0.07f; val q = r.rnd() * TAU; val v = 0.22f + 0.12f * r.rnd()
            r.emit(EastWorld.X, GRASS + 0.42f, EastWorld.Z + EastWorld.SQ_Z, cos(q) * v, 1.15f + 0.3f * r.rnd(), sin(q) * v, 0.75f, 0.045f, 0.55f, 0.8f, 0.85f, 0) }
        nowT = t
    }
    private var nowT = 0f

    /** Pose [m] dans le repère de l'emplacement [s] : position, cap (degrés, 0 = vers +z), échelle. */
    private fun place(m: FloatArray, s: Slot, x: Float, y: Float, z: Float, yaw: Float, k: Float) {
        Matrix.translateM(m, 0, spot[s.ordinal], 0, x, y, z); Matrix.rotateM(m, 0, yaw, 0f, 1f, 0f); Matrix.scaleM(m, 0, k, k, k)
    }
    /** Tige du point A au point B (élastique du lance-pierre). */
    private fun rod(r: IslandRenderer, p: GProg, s: Slot, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, th: Float) {
        val dx = x1 - x0; val dy = y1 - y0; val dz = z1 - z0; val h = sqrt(dx * dx + dz * dz); val l = sqrt(h * h + dy * dy)
        Matrix.translateM(c, 0, spot[s.ordinal], 0, x0, y0, z0); Matrix.rotateM(c, 0, r.alignDeg(dx, dz), 0f, 1f, 0f)
        Matrix.rotateM(c, 0, Math.toDegrees(atan2(dy, h).toDouble()).toFloat(), 0f, 0f, 1f); Matrix.scaleM(c, 0, l, th, th)
        r.drawLit(p, model.stick, c, 0f, nowT)
    }

    fun draw(r: IslandRenderer, p: GProg, t: Float, now: Long) {
        shN = 0
        val m = model
        r.seasoned(p, true)
        r.drawLit(p, m.ground, base, 0f, t); r.drawLit(p, m.bridge, base, 1f, t); r.drawLit(p, m.decor, base, 1f, t)
        for (s in Slot.entries) if (s != Slot.CUBES) m.still[s.ordinal]?.let { r.drawLit(p, it, spot[s.ordinal], 0.5f, t) }
        r.seasoned(p, false)
        if (has(Slot.THROW)) thrower(r, p, clock[Slot.THROW.ordinal])
        if (has(Slot.JUMP)) jumper(r, p, clock[Slot.JUMP.ordinal])
        if (has(Slot.ARENA)) fighters(r, p, clock[Slot.ARENA.ordinal])
        if (has(Slot.BALL)) roller(r, p, clock[Slot.BALL.ordinal])
        if (has(Slot.SLING)) shooter(r, p, clock[Slot.SLING.ordinal])
        if (has(Slot.CUBES)) floater(r, p, clock[Slot.CUBES.ordinal])
        if (has(Slot.DRAGON)) dragon(r, p, clock[Slot.DRAGON.ordinal])
        if (has(Slot.MARBLE)) descent(r, p, clock[Slot.MARBLE.ordinal])
        r.paint(p, ROPE)
    }

    // ------------------------------------------------------------------ yéti : il lance la boule en l'air, puis la frappe
    private fun thrower(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.THROW; val u = t % THROWN
        val yx = EastWorld.YETI[0]; val yz = EastWorld.YETI[1]; val gy = EastWorld.height(yx, yz, model.mask) - 0.03f
        // armé (0 → 1), coup (1,25 s), suite du geste, retour
        val wind = step1((u - 0.35f) / 0.7f); val hit = step1((u - 1.18f) / 0.16f); val back = step1((u - 2.1f) / 0.8f)
        val turn = -38f * wind * (1f - hit) + 62f * hit * (1f - back)
        val hop = 0.05f * abs(sin(u * 5f)) * step1((u - 2.2f) / 0.3f) * (1f - step1((u - 3.9f) / 0.4f))
        val sq = 1f + 0.02f * sin(t * 2.3f)
        place(a, s, yx, gy + hop, yz, -28f + turn, 1.02f); Matrix.scaleM(a, 0, 1f / sqrt(sq), sq, 1f / sqrt(sq))
        r.drawLit(p, model.yeti, a, 0f, nowT); shade(yx, gy + 0.1f, yz, 0.4f, 0.4f)
        System.arraycopy(a, 0, b, 0, 16); Matrix.translateM(b, 0, 0.2f, 0.47f, 0.32f)
        Matrix.rotateM(b, 0, -30f - 25f * wind * (1f - hit) + 70f * hit * (1f - back), 0f, 0f, 1f); Matrix.rotateM(b, 0, 48f, 1f, 0f, 0f)
        r.drawLit(p, model.club, b, 0f, nowT)
        // la boule : elle monte et redescend devant lui, part en cloche, et s'écrase sur le mur de glace
        val bx = yx - 0.42f; val bz = yz + 0.45f; val by = gy + 0.75f
        val tx = -2.8f; val tz = -2.7f
        when {
            u < 1.25f -> { val q = (u / 1.25f); snowX = bx; snowZ = bz; snowY = by + 0.55f * 4f * q * (1f - q); snowHit = false }
            u < 2.0f -> { val q = (u - 1.25f) / 0.75f; snowX = mixf(bx, tx, q); snowZ = mixf(bz, tz, q); snowY = mixf(by, GRASS + 0.25f, q) + 1.0f * 4f * q * (1f - q) }
            else -> { if (!snowHit) { snowHit = true; burst(r, tx, GRASS + 0.35f, tz, 16, 1.2f, 0.85f, 0.93f, 1f, 0.12f) }; snowX = bx; snowZ = bz; snowY = by }
        }
        val k = if (u < 2f) 0.145f else 0.145f * step1((u - 3.7f) / 0.6f)
        if (k > 0.005f) { place(a, s, snowX, snowY, snowZ, t * 200f % 360f, k); r.drawLit(p, model.snow, a, 0f, nowT); shade(snowX, snowY, snowZ, k * 0.9f, 0.3f) }
    }

    // ------------------------------------------------------------------ grenouille astronaute : de nuage en nuage, sous l'étoile
    private fun jumper(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.JUMP; val n = EastWorld.CLOUDS.size
        val f = t / HOP; val i = floor(f).toInt(); val u = f - i
        // aller et retour : 0 1 2 1 0 1 …
        fun at(k: Int): Int { val q = k % (2 * n - 2); return if (q < n) q else 2 * n - 2 - q }
        val from = at(i); val to = at(i + 1)
        val go = ((u - 0.28f) / 0.56f).coerceIn(0f, 1f); val land = if (u > 0.84f) (u - 0.84f) / 0.16f else 0f
        for (k in 0 until n) {
            val q = EastWorld.CLOUDS[k]; val dip = (if (k == to && u > 0.84f) 0.1f * sin(pi * land) else 0f) + (if (k == from && u < 0.28f) 0.05f * sin(pi * u / 0.28f) else 0f)
            place(a, s, q[0], q[1] + 0.045f * sin(t * 1.3f + k * 2f) - dip, q[2], 0f, 1f); r.drawLit(p, model.cloud, a, 0f, nowT); shade(q[0], q[1], q[2], 0.42f, 0.2f)
        }
        val c0 = EastWorld.CLOUDS[from]; val c1 = EastWorld.CLOUDS[to]; val e = go
        val x = mixf(c0[0], c1[0], e); val z = mixf(c0[2], c1[2], e) + 0.05f; val y = mixf(c0[1], c1[1], e) + 0.27f + 0.62f * 4f * e * (1f - e)
        val sq = when { u < 0.28f -> 1f - 0.24f * sin(pi * u / 0.28f); go < 1f -> 1f + 0.16f * sin(pi * go); else -> 1f - 0.22f * sin(pi * land) }
        place(a, s, x, y - 0.03f, z, (if (c1[0] > c0[0]) 34f else -34f) * sin(pi * go), 0.62f); Matrix.scaleM(a, 0, 1f / sqrt(sq), sq, 1f / sqrt(sq)); r.drawLit(p, model.frog, a, 0f, nowT)
        if (i != frogHop && u > 0.84f) { frogHop = i; burst(r, x, y, z, 7, 0.7f, 1f, 0.9f, 0.6f, 0.09f) }
        // étoile au sommet, trois petites qui tournent autour
        val ty = GRASS + EastWorld.TW_H + 0.78f + 0.04f * sin(t * 1.8f)
        place(a, s, EastWorld.TW_X, ty, EastWorld.TW_Z, t * 55f % 360f, 0.27f); r.drawLit(p, model.star, a, 0f, nowT, 0.35f + 0.5f * day.lamp)
        for (k in 0..2) { val q = t * 0.9f + k * TAU / 3f; place(a, s, EastWorld.TW_X + cos(q) * 0.62f, GRASS + EastWorld.TW_H + 0.12f + 0.1f * sin(q * 2f), EastWorld.TW_Z + sin(q) * 0.62f, t * 90f % 360f, 0.085f); r.drawLit(p, model.star, a, 0f, nowT, 0.35f + 0.6f * day.lamp) }
    }

    // ------------------------------------------------------------------ arène : les deux amis se tournent autour et se taquinent avec leurs battes en mousse
    private fun fighters(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.ARENA; val y0 = GRASS + 0.13f; val u = t % 3.4f; val spin = t * 0.45f
        val near = 0.45f - 0.13f * (step1((u - 0.5f) / 0.25f) - step1((u - 1.9f) / 0.5f))
        for (k in 0..1) {
            val q = spin + k * pi; val x = s.x + cos(q) * near; val z = s.z + sin(q) * near * 0.9f
            val mine = step1((u - 0.55f - 0.6f * k) / 0.13f) - step1((u - 0.8f - 0.6f * k) / 0.3f)
            val bump = if (u > 0.66f + 0.6f * (1 - k) && u < 1.1f + 0.6f * (1 - k)) sin(pi * (u - 0.66f - 0.6f * (1 - k)) / 0.44f) else 0f
            val hop = 0.05f * abs(sin(t * 6f + k * 1.5f)) + 0.12f * bump
            // (face à l'autre, un peu tourné vers nous)
            val face = Math.toDegrees(atan2(-cos(q), -sin(q) * 0.55f + 0.45f).toDouble()).toFloat()
            place(a, s, x, y0 + hop, z, face + 14f * bump, 0.74f); val sq = 1f - 0.12f * bump; Matrix.scaleM(a, 0, 1f / sqrt(sq), sq, 1f / sqrt(sq))
            r.drawLit(p, if (k == 0) model.bear else model.chick, a, 0f, nowT); shade(x, y0 + 0.02f, z, 0.22f, 0.36f)
            Matrix.translateM(b, 0, a, 0, 0.33f, 0.37f, 0.15f); Matrix.rotateM(b, 0, -18f + 12f * sin(t * 3f + k), 0f, 0f, 1f); Matrix.rotateM(b, 0, 12f + 92f * mine, 1f, 0f, 0f); Matrix.scaleM(b, 0, 1.25f, 1.25f, 1.25f)
            r.paint(p, if (k == 0) CYAN else ORANGE); r.drawLit(p, model.bat, b, 0f, nowT); r.paint(p, ROPE)
        }
        for (k in 0..1) { val h = 0.055f * abs(sin(t * 4.2f + k * pi / 2f)); Matrix.translateM(a, 0, spot[s.ordinal], 0, 0f, h, 0f); r.drawLit(p, if (k == 0) model.crowdA else model.crowdB, a, 0f, nowT) }
    }

    // ------------------------------------------------------------------ la boule fait le tour de la place
    private var lastRoll = 0f
    private fun roller(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.BALL; val q = t * 0.62f; val rr = EastWorld.RING_R; val br = EastWorld.BALL_R + 0.05f
        val x = s.x + cos(q) * rr; val z = s.z + sin(q) * rr; ballA = q
        // roulement accumulé : rotation autour de l'axe horizontal perpendiculaire à la marche
        val d = Math.toDegrees(((t - lastRoll) * 0.62f * rr / br).toDouble()).toFloat(); lastRoll = t
        if (d in 0f..60f) { Matrix.setRotateM(tmp, 0, d, cos(q), 0f, sin(q)); Matrix.multiplyMM(c, 0, tmp, 0, roll, 0); System.arraycopy(c, 0, roll, 0, 16) }
        Matrix.translateM(a, 0, spot[s.ordinal], 0, x, GRASS + 0.03f + br + 0.012f * abs(sin(t * 5f)), z); Matrix.multiplyMM(b, 0, a, 0, roll, 0)
        r.drawLit(p, model.sticky, b, 0f, nowT); shade(x, GRASS + 0.3f, z, 0.42f, 0.5f)
    }

    // ------------------------------------------------------------------ pastèque : on tire, elle vole, la tour s'écroule… puis se remonte
    private fun shooter(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.SLING; val u = t % SHOT
        val sx = EastWorld.SL_X; val sy = EastWorld.SL_Y; val sz = EastWorld.SL_Z; val tx = EastWorld.BK_X; val tz = EastWorld.BK_Z
        val pull = step1((u - 0.4f) / 1.1f); val fly = ((u - 1.62f) / 0.5f).coerceIn(0f, 1f); val fresh = step1((u - 5.9f) / 0.5f)
        val shake = if (u in 1.6f..2.6f) 0.1f * sin((u - 1.6f) * 38f) * exp(-(u - 1.6f) * 5f) else 0f
        // poche : au repos entre les branches, tirée en arrière, puis relâchée
        val px = sx + 0.04f - 0.55f * (if (u < 1.62f) pull else 0f) + shake; val py = sy - 0.06f - 0.3f * (if (u < 1.62f) pull else 0f); val pz = sz
        r.paint(p, ROPE); for (g in -1..1 step 2) rod(r, p, s, sx, sy, sz + g * 0.33f, px, py, pz + g * 0.1f, 0.024f)
        var mx = px; var my = py + 0.05f; var mz = pz; var mk = 1f; var spin = 0f
        val t2 = u - 2.12f
        when {
            u < 1.62f -> { spin = 6f * sin(u * 3f); melonHit = false }
            fly < 1f -> { val x0 = sx - 0.51f; val y0 = sy - 0.31f; mx = mixf(x0, tx, fly); mz = mixf(sz, tz, fly); my = mixf(y0, GRASS + 0.38f, fly) + 0.55f * 4f * fly * (1f - fly) + 0.18f * sin(pi * min(1f, fly * 2f)); spin = -420f * fly }
            t2 < 1.5f -> { mx = tx + 0.25f * t2; mz = tz + 0.5f * t2; my = max(GRASS + 0.15f, GRASS + 0.38f + 1.1f * t2 - 3.4f * t2 * t2) + 0.12f * abs(sin(t2 * 7f)) * exp(-t2 * 2f); spin = -420f - 160f * t2; mk = 1f - step1((t2 - 1.0f) / 0.4f) }
            else -> mk = fresh * (1f + 0.25f * sin(pi * fresh))
        }
        if (fly >= 1f && !melonHit) { melonHit = true; burst(r, tx, GRASS + 0.45f, tz, 16, 1.5f, 1f, 0.6f, 0.45f, 0.13f); burst(r, tx, GRASS + 0.5f, tz, 8, 1.2f, 1f, 1f, 0.9f, 0.12f) }
        if (mk > 0.02f) { place(a, s, mx, my, mz, 0f, mk); Matrix.rotateM(a, 0, spin, 0f, 0f, 1f); r.drawLit(p, model.melon, a, 0f, nowT); shade(mx, my, mz, 0.16f * mk, 0.34f) }
        // tour : trois colonnes de trois
        for (k in 0 until BRK) {
            val col = k % 2; val row = k / 2; val top = k == BRK - 1
            val x0 = tx + (if (top) 0f else (col - 0.5f) * 0.35f); val y0 = GRASS + 0.065f + 0.078f + 0.155f * row; val z0 = tz
            var x = x0; var y = y0; var z = z0; var ang = 0f; var kk = 1f
            if (t2 > 0f && t2 < 3.1f) {
                val h1 = hash01(k, 51); val h2 = hash01(k, 52); val vx = 0.35f + 0.55f * h1; val vz = (h2 - 0.5f) * 1.5f; val vy = 1.0f + 0.5f * row * 0.6f + 0.5f * h1
                val tf = (vy + sqrt(vy * vy + 2f * 5.5f * (y0 - GRASS - 0.075f))) / 5.5f; val q = min(t2, tf); val q2 = (t2 - tf).coerceAtLeast(0f)
                x = x0 + vx * q * 0.75f + 0.06f * (1f - exp(-q2 * 4f)); z = z0 + vz * q * 0.75f; y = y0 + vy * q - 2.75f * q * q + (if (q2 > 0f && q2 < 0.3f) 0.12f * sin(pi * q2 / 0.3f) else 0f); y = max(y, GRASS + 0.075f)
                ang = 300f * (h2 - 0.5f) * step1(q / tf); kk = 1f - step1((t2 - 2.75f + 0.1f * h1) / 0.3f)
            } else if (t2 >= 3.1f) { val q = ((t2 - 3.1f - 0.07f * k) / 0.32f).coerceIn(0f, 1f); kk = q * (1f + 0.5f * sin(pi * q)); y = y0 + 0.5f * (1f - q) * (1f - q) }
            else if (t2 > -0.5f) y = y0
            brX[k] = x; brY[k] = y; brZ[k] = z
            if (kk < 0.02f) continue
            place(a, s, x, y, z, 0f, kk); if (ang != 0f) { Matrix.rotateM(a, 0, ang, 0.3f, 1f, 0.2f) }
            r.paint(p, COLORS[(k * 3 + row) % 4]); r.drawLit(p, model.brick, a, 0f, nowT); shade(x, y, z, 0.15f * kk, 0.22f)
        }
        r.paint(p, ROPE)
    }

    // ------------------------------------------------------------------ îlot volant : il flotte, son moulin tourne, le mouton gambade
    private fun floater(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.CUBES; val y = 0.06f * sin(t * 0.9f)
        Matrix.translateM(b, 0, spot[s.ordinal], 0, s.x, y, s.z); Matrix.rotateM(b, 0, 2.2f * sin(t * 0.7f), 0f, 0f, 1f); Matrix.rotateM(b, 0, 5f * sin(t * 0.35f), 0f, 1f, 0f)
        Matrix.translateM(a, 0, b, 0, -s.x, 0f, -s.z); r.drawLit(p, model.still[s.ordinal]!!, a, 0.5f, nowT)
        val mi = EastWorld.MILL; Matrix.translateM(a, 0, b, 0, mi[0], EastWorld.FL_Y + mi[1], mi[2] + 0.0f); Matrix.rotateM(a, 0, -t * 48f % 360f, 0f, 0f, 1f); r.drawLit(p, model.sails, a, 0f, nowT)
        val q = t * 0.5f; val hop = 0.07f * abs(sin(t * 4.5f)); Matrix.translateM(a, 0, b, 0, -0.3f + 0.28f * cos(q), EastWorld.FL_Y + hop, 0.62f + 0.12f * sin(q)); Matrix.rotateM(a, 0, Math.toDegrees(atan2(-sin(q) * 0.28f, cos(q) * 0.12f).toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.scaleM(a, 0, 0.9f, 0.9f, 0.9f); r.drawLit(p, model.sheep, a, 0f, nowT)
        // gouttes de la cascade
        if (sync.trip > 0.4f && r.rnd() < 0.35f) r.emit(EastWorld.X + s.x + 0.14f + 0.2f * (r.rnd() - 0.5f), EastWorld.FL_Y - 0.5f + y, EastWorld.Z + s.z + 1.1f, 0f, -0.4f, 0.1f, 0.4f, 0.06f, 0.6f, 0.85f, 0.9f, 0)
    }

    // ------------------------------------------------------------------ le nid du dragon : il tourne autour de son rocher, plane puis bat des ailes
    private fun dragon(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.DRAGON; val q = t * 0.75f; val x = s.x + 1.0f * cos(q); val z = s.z + 0.62f * sin(q); val y = 1.62f + 0.16f * sin(q * 2f + 0.6f); val beat = step1(0.5f + 0.9f * sin(t * 0.8f)); val f = 26f * beat * sin(t * 8.5f) + 9f
        val yaw = Math.toDegrees(atan2(sin(q) * 1.0f, -cos(q) * 0.62f).toDouble()).toFloat()
        place(b, s, x, y + 0.02f * sin(t * 8.5f + 1.4f) * beat, z, yaw, 1.12f); Matrix.rotateM(b, 0, 17f, 0f, 0f, 1f); r.drawLit(p, model.wyrm, b, 0f, nowT)
        for (g in -1..1 step 2) { Matrix.translateM(a, 0, b, 0, g * 0.07f, 0.05f, -0.06f); Matrix.rotateM(a, 0, g * f, 0f, 0f, 1f); r.drawLit(p, if (g < 0) model.wingL else model.wingR, a, 0f, nowT) }
        shade(x, y, z, 0.34f, 0.24f); if (sync.trip > 0.4f && r.rnd() < 0.30f) r.emit(EastWorld.X + s.x + 0.12f * (r.rnd() - 0.5f), 1.28f, EastWorld.Z + s.z + 0.1f * (r.rnd() - 0.5f), 0f, 0.45f, 0f, 0.6f, 0.06f, 1f, 0.62f, 0.2f, 0)
    }

    // ------------------------------------------------------------------ tour à billes : trois billes se suivent sur le toboggan
    private fun descent(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.MARBLE; val w = EastWorld
        for (k in 0..2) {
            val u = (t / 5.4f + k / 3f) % 1f; val a = u * w.RUN_TURNS * TAU; val kk = step1(u / 0.03f) * step1((1f - u) / 0.02f); if (kk < 0.03f) continue
            Matrix.translateM(c, 0, spot[s.ordinal], 0, s.x + cos(a) * w.RUN_R, mixf(w.RUN_Y1, w.RUN_Y0, u) + 0.04f, s.z + sin(a) * w.RUN_R)
            Matrix.rotateM(c, 0, -Math.toDegrees(a.toDouble()).toFloat(), 0f, 1f, 0f); Matrix.rotateM(c, 0, u * w.RUN_TURNS * TAU * w.RUN_R / 0.075f * 57.3f % 360f, 1f, 0f, 0f); Matrix.scaleM(c, 0, kk, kk, kk)
            r.drawLit(p, model.marble, c, 0f, nowT)
        }
    }

    // ------------------------------------------------------------------ ombres mobiles, lueurs de nuit
    /** Lampes qui éclairent l'île la nuit (huit au plus ; de la 3e à la 5e, elles font aussi une traînée sur la mer). */
    fun lamps(r: IslandRenderer, t: Float) {
        fun l(x: Float, y: Float, z: Float, reach: Float, cr: Float, cg: Float, cb: Float) = r.lamp(EastWorld.X + x, y, EastWorld.Z + z, reach, cr, cg, cb)
        l(0f, GRASS + 0.75f, EastWorld.SQ_Z, 1.9f, 1.7f, 1.2f, 0.65f)
        if (has(Slot.JUMP)) l(EastWorld.TW_X, GRASS + 1.3f, EastWorld.TW_Z + 0.55f, 2.7f, 2.9f, 1.5f, 1.7f) else l(1.8f, 1.2f, -3.4f, 1.6f, 1.2f, 0.8f, 0.4f)
        l(EastWorld.BR_X1 + 0.1f, 1.0f, EastWorld.BR_Z, 2.2f, 2.3f, 1.4f, 0.58f)
        l(EastWorld.BR_X1 - 3.5f, 1.7f, EastWorld.BR_Z, 2.3f, 2.3f, 1.4f, 0.58f)
        l(EastWorld.BR_X1 - 7f, 1.7f, EastWorld.BR_Z, 2.3f, 2.3f, 1.4f, 0.58f)
        if (has(Slot.ARENA)) l(Slot.ARENA.x, GRASS + 1.15f, Slot.ARENA.z + 0.35f, 2.2f, 2.5f, 1.9f, 1.1f)
        if (has(Slot.BALL)) l(Slot.BALL.x, GRASS + 0.95f, Slot.BALL.z + 0.5f, 2.1f, 2.6f, 1.7f, 0.75f)
        if (has(Slot.CUBES)) l(Slot.CUBES.x, EastWorld.FL_Y + 0.85f, Slot.CUBES.z + 0.8f, 1.9f, 2.3f, 1.5f, 0.7f) else if (has(Slot.SLING)) l(Slot.SLING.x, GRASS + 0.9f, Slot.SLING.z + 0.4f, 1.9f, 1.9f, 1.3f, 0.65f)
    }

    fun lights(r: IslandRenderer, t: Float) {
        for (i in 0 until shN) {
            val gx = shX[i]; val gz = shZ[i]; var gy = ground(gx, gz)
            val k = ((shY[i] - gy) / IslandModel.LY).coerceAtLeast(0f); val x = gx - IslandModel.LX * k; val z = gz - IslandModel.LZ * k; gy = ground(x, z)
            val sp = 1f + (shY[i] - gy).coerceAtLeast(0f) * 0.35f; val al = shA[i] / (sp * sp) * (1f - 0.45f * day.lamp)
            r.shadowQuad(EastWorld.X + x, gy, EastWorld.Z + z, shR[i] * sp, al)
        }
        val k = day.lamp
        if (k > 0.02f) {
            val np = 9
            for (i in 0 until np) for (g in -1..1 step 2) {
                val x = mixf(EastWorld.BR_X0 + 0.12f, EastWorld.BR_X1 - 0.12f, i / (np - 1f)); val f = k * (0.9f + 0.1f * sin(t * 3.1f + i * 1.9f + g))
                r.glow(EastWorld.X + x, EastWorld.bridgeY(x) + 0.46f, EastWorld.Z + EastWorld.BR_Z + g * (EastWorld.BR_HW + 0.02f), 0.28f, 0.75f * f, 0.46f * f, 0.17f * f)
            }
            if (has(Slot.JUMP)) { for (i in 1..5) r.glow(EastWorld.X + EastWorld.TW_X, GRASS + 0.1f + (EastWorld.TW_H - 0.1f) * i / 5f, EastWorld.Z + EastWorld.TW_Z, 0.62f, 0.42f * k, 0.2f * k, 0.24f * k); r.glow(EastWorld.X + EastWorld.TW_X, GRASS + EastWorld.TW_H + 0.78f, EastWorld.Z + EastWorld.TW_Z, 0.75f, 0.6f * k, 0.45f * k, 0.15f * k) }
            if (has(Slot.DRAGON)) r.glow(EastWorld.X + Slot.DRAGON.x, 1.32f, EastWorld.Z + Slot.DRAGON.z, 0.6f, 0.9f * k, 0.5f * k, 0.16f * k)
            if (has(Slot.ARENA)) for (g in -1..1 step 2) r.glow(EastWorld.X + Slot.ARENA.x + g * 1.42f, GRASS + 0.98f, EastWorld.Z + Slot.ARENA.z + 0.05f, 0.42f, 0.6f * k, 0.42f * k, 0.15f * k)
            if (has(Slot.MARBLE)) { r.glow(EastWorld.X + Slot.MARBLE.x, 2.24f, EastWorld.Z + Slot.MARBLE.z, 0.6f, 0.8f * k, 0.55f * k, 0.22f * k); for (i in 0..5) { val u = (i + 0.5f) / 6f; val q = u * EastWorld.RUN_TURNS * TAU; r.glow(EastWorld.X + Slot.MARBLE.x + cos(q) * 0.58f, mixf(EastWorld.RUN_Y1, EastWorld.RUN_Y0, u) + 0.06f, EastWorld.Z + Slot.MARBLE.z + sin(q) * 0.58f, 0.2f, 0.7f * k, 0.46f * k, 0.18f * k) } }
            if (has(Slot.BALL)) for (g in -1..1 step 2) r.glow(EastWorld.X + Slot.BALL.x + g * 0.95f, GRASS + 0.57f, EastWorld.Z + Slot.BALL.z + 1.02f, 0.42f, 0.7f * k, 0.48f * k, 0.2f * k)
        }
        val fl = day.flies
        if (fl > 0.02f) for (i in 0 until 18) {
            val q = hash01(i, 5) * TAU; val d = 0.6f + 2.6f * hash01(i, 6); val x = cos(q) * d + 0.32f * sin(t * 0.37f + i); val z = 0.8f + sin(q) * d * 1.2f + 0.28f * cos(t * 0.31f + i * 1.7f)
            val y = GRASS + 0.38f + 0.2f * sin(t * 0.6f + i * 2.7f); val b = max(0f, sin(t * (0.9f + 0.5f * hash01(i, 8)) + i * 2.4f)); val f = b * b * fl; if (f < 0.02f) continue
            r.glow(EastWorld.X + x, y, EastWorld.Z + z, 0.24f, 0.42f * f, 0.5f * f, 0.12f * f); r.glow(EastWorld.X + x, y, EastWorld.Z + z, 0.07f, f, f, 0.6f * f)
        }
    }
    /** Dessus du sol où poser une ombre : pelouse, piste de l'arène, mer. */
    private fun ground(x: Float, z: Float): Float {
        var h = max(0f, EastWorld.height(x, z, model.mask)); val s = Slot.ARENA
        if (has(s) && (x - s.x) * (x - s.x) + (z - s.z) * (z - s.z) < EastWorld.ARENA_R * EastWorld.ARENA_R) h = GRASS + 0.134f
        val b = Slot.BALL; if (has(b)) { val d = sqrt((x - b.x) * (x - b.x) + (z - b.z) * (z - b.z)); if (abs(d - EastWorld.RING_R) < 0.33f) h = GRASS + 0.036f }
        return h + 0.008f
    }
}
