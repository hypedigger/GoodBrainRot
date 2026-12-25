package com.goodbrainrot.app.ui.island

import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.TAU
import com.goodbrainrot.app.ui.garden.mixf
import com.goodbrainrot.app.ui.island.IslandWorld.GRASS
import com.goodbrainrot.app.ui.island.WonderWorld.Slot
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// L'île aux merveilles — animation : les anneaux d'or tournent autour de la pierre
// de lune, chaque emplacement joue une petite scène de son jeu, le décor répond au
// doigt (champignons, cristaux, anneaux, tortue). Tout dépend seulement du temps,
// sans aucune allocation par image. Positions dans le repère de l'île.
// ===========================================================================

internal class WonderScene(override val model: WonderModel, private val sync: IslandSync) : IsleScene {
    private val day = sync.day
    private val base = FloatArray(16).also { Matrix.setIdentityM(it, 0); Matrix.translateM(it, 0, WonderWorld.X, 0f, WonderWorld.Z) }
    private val spot = Array(Slot.entries.size) { FloatArray(16) }
    private val a = FloatArray(16); private val b = FloatArray(16); private val c = FloatArray(16)
    private fun has(s: Slot) = model.has(s)
    private var lastTap = 0L
    /** Horloge de chaque scène : elle s'accélère un instant quand on touche le lieu ; celle des anneaux aussi. */
    private val clock = FloatArray(Slot.entries.size) { it * 1.7f }
    private var gears = 0f; private var gearV = 1f; private var turtleT = 0f
    private val seen = LongArray(WonderWorld.TAPS.size); private var dive = 0
    private var nowT = 0f

    /** Pièces qui portent une ombre douce (repère de l'île) : relevées par [draw], lues par [lights]. */
    private val shX = FloatArray(12); private val shY = FloatArray(12); private val shZ = FloatArray(12); private val shR = FloatArray(12); private val shA = FloatArray(12); private var shN = 0
    private fun shade(x: Float, y: Float, z: Float, r: Float, k: Float) { if (shN < shX.size) { shX[shN] = x; shY[shN] = y; shZ[shN] = z; shR[shN] = r; shA[shN] = k; shN++ } }

    private companion object {
        val WHITE = floatArrayOf(1f, 1f, 1f)
        val BEADS = arrayOf(floatArrayOf(0.87f, 0.42f, 0.36f), floatArrayOf(0.30f, 0.66f, 0.64f), floatArrayOf(0.66f, 0.52f, 0.86f))
        val COOL = arrayOf(floatArrayOf(0.62f, 0.5f, 1f), floatArrayOf(0.4f, 0.75f, 1f), floatArrayOf(1f, 0.55f, 0.8f))
        val SPORE = arrayOf(floatArrayOf(1f, 0.75f, 0.6f), floatArrayOf(0.85f, 0.7f, 1f), floatArrayOf(0.65f, 0.95f, 0.9f))
        const val MOTES = 16
    }

    private fun step1(u: Float) = u.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    private fun burst(r: IslandRenderer, x: Float, y: Float, z: Float, n: Int, v: Float, cr: Float, cg: Float, cb: Float, s: Float) = r.burst(WonderWorld.X + x, y, WonderWorld.Z + z, n, v, cr, cg, cb, s)
    private fun age(k: Int, now: Long): Float { val at = sync.wonderAt[k]; return if (at == 0L) 99f else ((now - at) / 1000f).coerceAtLeast(0f) }
    /** Vrai une seule fois après chaque tape sur l'élément [k]. */
    private fun fresh(k: Int): Boolean { val at = sync.wonderAt[k]; if (at == seen[k]) return false; seen[k] = at; return at != 0L }
    private val near get() = sync.trip > 1.4f

    override fun step(r: IslandRenderer, t: Float, dt: Float, now: Long) {
        nowT = t
        val hit = sync.wonderTapAt; val which = sync.wonderTap
        val d = (now - hit) / 1000f
        for (s in Slot.entries) {
            val i = s.ordinal; val on = which == i && hit != 0L && d in 0f..1.4f
            clock[i] += dt * (if (on) 1f + 2.6f * (1f - d / 1.4f) else 1f)
            val m = spot[i]; System.arraycopy(base, 0, m, 0, 16)
            if (on) {
                val sy = 1f - 0.17f * sin(d * 22f) * exp(-d * 5f); val sx = 1f / sqrt(sy)
                Matrix.translateM(m, 0, s.x, GRASS, s.z); Matrix.scaleM(m, 0, sx, sy, sx); Matrix.translateM(m, 0, -s.x, -GRASS, -s.z)
            }
        }
        if (hit != lastTap && which in Slot.entries.indices) {
            lastTap = hit; val s = Slot.entries[which]
            burst(r, s.x, s.tipY - 0.4f, s.z, 18, 1.6f, 1f, 0.92f, 0.55f, 0.16f); burst(r, s.x, s.tipY - 0.4f, s.z, 8, 1.1f, 1f, 1f, 1f, 0.12f)
        }
        // les anneaux s'emballent, puis reprennent leur train
        val g = age(0, now); gearV = 1f + 6f * step1(g / 0.25f) * (1f - step1((g - 0.7f) / 1.8f)) * (if (g < 3f) 1f else 0f); gears += dt * gearV
        if (fresh(0)) { burst(r, WonderWorld.OR_X, WonderWorld.OR_Y, WonderWorld.OR_Z, 20, 1.9f, 1f, 0.86f, 0.5f, 0.13f); burst(r, WonderWorld.OR_X, WonderWorld.OR_Y, WonderWorld.OR_Z, 10, 1.3f, 0.85f, 0.75f, 1f, 0.12f) }
        for (i in WonderWorld.SHROOMS.indices) if (fresh(1 + i)) { val q = WonderWorld.SHROOMS[i]; val p = SPORE[i % 3]
            for (k in 0 until 14) { val h = r.rnd() * TAU; val v = 0.25f + 0.35f * r.rnd(); r.emit(WonderWorld.X + q[0] + 0.15f * cos(h), GRASS + 0.75f * q[2], WonderWorld.Z + q[1] + 0.15f * sin(h), cos(h) * v, 0.9f + 0.7f * r.rnd(), sin(h) * v, 1.1f + 0.5f * r.rnd(), 0.07f, p[0] * 0.8f, p[1] * 0.8f, p[2] * 0.8f, 0) } }
        for (i in WonderWorld.CRYSTALS.indices) if (fresh(1 + WonderWorld.SHROOMS.size + i)) { val q = WonderWorld.CRYSTALS[i]; val p = COOL[i % 3]; burst(r, q[0], GRASS + 0.75f * q[2], q[1], 14, 1.2f, p[0], p[1], p[2], 0.13f) }
        turtleT += dt
    }

    /** Pose [m] dans le repère de l'emplacement [s] : position, cap (degrés, 0 = vers +z), échelle. */
    private fun place(m: FloatArray, s: Slot, x: Float, y: Float, z: Float, yaw: Float, k: Float) {
        Matrix.translateM(m, 0, spot[s.ordinal], 0, x, y, z); Matrix.rotateM(m, 0, yaw, 0f, 1f, 0f); Matrix.scaleM(m, 0, k, k, k)
    }

    override fun draw(r: IslandRenderer, p: GProg, t: Float, now: Long) {
        shN = 0
        val m = model
        r.seasoned(p, true)
        r.drawLit(p, m.ground, base, 0f, t); r.drawLit(p, m.decor, base, 1f, t); r.drawLit(p, m.link, base, 2.4f, t)
        // (la table, la tour à billes et le trou gardent leurs couleurs sous la neige : blancs, on ne les reconnaît plus)
        for (s in Slot.entries) m.still[s.ordinal]?.let { val own = s == Slot.DUEL || s == Slot.MARBLE || s == Slot.HOLE || s == Slot.MINE; if (own) r.seasoned(p, false); r.drawLit(p, it, spot[s.ordinal], 0.5f, t); if (own) r.seasoned(p, true) }
        r.seasoned(p, false)
        for (i in m.shrooms.indices) { val q = WonderWorld.SHROOMS[i]; val d = age(1 + i, now); squash(q[0], q[1], if (d < 1.4f) 0.30f * sin(d * 15f) * exp(-d * 3.6f) else 0f); r.drawLit(p, m.shrooms[i], a, 0f, t) }
        for (i in m.crystals.indices) { val q = WonderWorld.CRYSTALS[i]; val d = age(1 + m.shrooms.size + i, now); val g = if (d < 1.8f) step1(d / 0.12f) * (1f - step1((d - 0.3f) / 1.5f)) else 0f
            squash(q[0], q[1], -0.07f * g); r.drawLit(p, m.crystals[i], a, 0f, t, 0.10f + 0.28f * day.lamp + 0.9f * g) }
        orrery(r, p)
        turtle(r, p, now)
        if (has(Slot.DRAGON)) dragon(r, p, clock[Slot.DRAGON.ordinal])
        if (has(Slot.BROOM)) broom(r, p, clock[Slot.BROOM.ordinal])
        if (has(Slot.MARBLE)) descent(r, p, clock[Slot.MARBLE.ordinal])
        r.paint(p, WHITE)
    }
    private fun squash(x: Float, z: Float, k: Float) {
        val y = WonderWorld.height(x, z); val sy = 1f - k; val sx = 1f / sqrt(sy)
        Matrix.translateM(a, 0, base, 0, x, y, z); Matrix.scaleM(a, 0, sx, sy, sx); Matrix.translateM(a, 0, -x, -y, -z)
    }

    // ------------------------------------------------------------------ la sphère d'anneaux
    private fun orrery(r: IslandRenderer, p: GProg) {
        val g = gears; val y = WonderWorld.OR_Y + 0.025f * sin(nowT * 1.1f)
        Matrix.translateM(b, 0, base, 0, WonderWorld.OR_X, y, WonderWorld.OR_Z)
        for (k in 0..2) {
            System.arraycopy(b, 0, a, 0, 16)
            when (k) {
                0 -> { Matrix.rotateM(a, 0, g * 17f % 360f, 0f, 1f, 0f); Matrix.rotateM(a, 0, 74f, 1f, 0f, 0f) }
                1 -> { Matrix.rotateM(a, 0, -g * 25f % 360f, 0f, 1f, 0f); Matrix.rotateM(a, 0, 48f, 0f, 0f, 1f) }
                else -> { Matrix.rotateM(a, 0, g * 36f % 360f, 0f, 1f, 0f); Matrix.rotateM(a, 0, 24f, 1f, 0f, 0f) }
            }
            r.drawLit(p, model.rings[k], a, 0f, nowT, 0.22f * day.lamp)
            val rr = 0.90f - 0.165f * k; val q = g * (0.7f + 0.25f * k) + k * 2.1f
            Matrix.translateM(c, 0, a, 0, cos(q) * rr, 0f, sin(q) * rr); val s = 0.085f - 0.012f * k; Matrix.scaleM(c, 0, s, s, s)
            r.paint(p, BEADS[k]); r.drawLit(p, model.ball, c, 0f, nowT); r.paint(p, WHITE)
        }
        Matrix.rotateM(b, 0, nowT * 9f % 360f, 0.1f, 1f, 0f); r.drawLit(p, model.moon, b, 0f, nowT, 0.18f + 0.5f * day.lamp + 0.12f * (gearV - 1f))
        shade(WonderWorld.OR_X, WonderWorld.OR_Y, WonderWorld.OR_Z, 0.75f, 0.2f)
    }

    // ------------------------------------------------------------------ la tortue : elle nage en rond ; touchée, elle plonge et remonte plus loin
    private fun turtle(r: IslandRenderer, p: GProg, now: Long) {
        val k = WonderWorld.TAPS.size - 1; val d = age(k, now); val q = turtleT * 0.32f + (if (d < 2.6f) 0f else 0f)
        val x = WonderWorld.TU_X + WonderWorld.TU_RX * cos(q); val z = WonderWorld.TU_Z + WonderWorld.TU_RZ * sin(q); val yaw = Math.toDegrees(atan2(-sin(q) * WonderWorld.TU_RX, cos(q) * WonderWorld.TU_RZ).toDouble()).toFloat()
        val under = if (d < 2.4f) step1(d / 0.45f) * (1f - step1((d - 1.5f) / 0.6f)) else 0f
        if (fresh(k)) { dive = 1; r.ring(WonderWorld.X + x, WonderWorld.Z + z, 0.7f, nowT) }
        if (dive == 1 && d > 1.55f) { dive = 0; r.ring(WonderWorld.X + x, WonderWorld.Z + z, 0.85f, nowT); burst(r, x, 0.1f, z, 12, 1.0f, 0.75f, 0.9f, 1f, 0.09f) }
        if (under > 0.5f && r.rnd() < 0.2f) r.emit(WonderWorld.X + x, 0.02f, WonderWorld.Z + z, 0f, 0.3f, 0f, 0.5f, 0.05f, 0.7f, 0.9f, 1f, 0)
        Matrix.translateM(b, 0, base, 0, x, 0.015f + 0.012f * sin(nowT * 1.7f) - 0.42f * under, z); Matrix.rotateM(b, 0, yaw, 0f, 1f, 0f); Matrix.rotateM(b, 0, 24f * under * (if (d < 1.2f) 1f else -1f), 1f, 0f, 0f)
        r.drawLit(p, model.turtle, b, 0f, nowT)
        for (g in -1..1 step 2) { Matrix.translateM(a, 0, b, 0, g * 0.16f, 0f, 0.14f); if (g < 0) Matrix.rotateM(a, 0, 180f, 0f, 0f, 1f); Matrix.rotateM(a, 0, g * -22f * sin(nowT * 2.4f), 0f, 1f, 0f); Matrix.rotateM(a, 0, 12f * sin(nowT * 2.4f + 1f), 0f, 0f, 1f); r.drawLit(p, model.flipper, a, 0f, nowT) }
    }

    // ------------------------------------------------------------------ le nid du dragon : il tourne autour de son rocher, plane puis bat des ailes
    private fun dragon(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.DRAGON; val q = t * 0.75f; val x = s.x + 1.0f * cos(q); val z = s.z + 0.62f * sin(q); val y = WonderWorld.foot(s) + 1.62f + 0.16f * sin(q * 2f + 0.6f); val beat = step1(0.5f + 0.9f * sin(t * 0.8f)); val f = 26f * beat * sin(t * 8.5f) + 9f
        val yaw = Math.toDegrees(atan2(sin(q) * 1.0f, -cos(q) * 0.62f).toDouble()).toFloat()
        place(b, s, x, y + 0.02f * sin(t * 8.5f + 1.4f) * beat, z, yaw, 1.12f); Matrix.rotateM(b, 0, 17f, 0f, 0f, 1f); r.drawLit(p, model.wyrm, b, 0f, nowT)
        for (g in -1..1 step 2) { Matrix.translateM(a, 0, b, 0, g * 0.07f, 0.05f, -0.06f); Matrix.rotateM(a, 0, g * f, 0f, 0f, 1f); r.drawLit(p, if (g < 0) model.wingL else model.wingR, a, 0f, nowT) }
        shade(x, y, z, 0.34f, 0.24f); if (near && r.rnd() < 0.30f) r.emit(WonderWorld.X + s.x + 0.12f * (r.rnd() - 0.5f), WonderWorld.foot(s) + 1.28f, WonderWorld.Z + s.z + 0.1f * (r.rnd() - 0.5f), 0f, 0.45f, 0f, 0.6f, 0.06f, 1f, 0.62f, 0.2f, 0)
    }

    // ------------------------------------------------------------------ la vieille tour : le petit sorcier en fait le tour sur son balai
    private fun broom(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.BROOM; val q = t * 0.85f; val x = s.x + 0.98f * cos(q); val z = s.z + 0.74f * sin(q); val y = WonderWorld.foot(s) + 1.32f + 0.26f * sin(q * 2f + 0.8f); val up = cos(q * 2f + 0.8f)
        val yaw = Math.toDegrees(atan2(-sin(q) * 0.98f, cos(q) * 0.74f).toDouble()).toFloat()
        place(b, s, x, y, z, yaw, 1.45f); Matrix.rotateM(b, 0, -16f * up, 1f, 0f, 0f); Matrix.rotateM(b, 0, 14f, 0f, 0f, 1f); r.drawLit(p, model.flyer, b, 0f, nowT)
        shade(x, y, z, 0.26f, 0.22f); if (near && r.rnd() < 0.35f) r.emit(WonderWorld.X + x - 0.40f * -sin(q), y + 0.03f, WonderWorld.Z + z - 0.36f * cos(q), 0f, -0.10f, 0f, 0.8f, 0.05f, 1f, 0.88f, 0.45f, 0)
    }

    // ------------------------------------------------------------------ tour à billes : trois billes se suivent sur le toboggan
    private fun descent(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.MARBLE; val w = WonderWorld
        for (k in 0..2) {
            val u = (t / 5.4f + k / 3f) % 1f; val a = u * w.RUN_TURNS * TAU; val kk = step1(u / 0.03f) * step1((1f - u) / 0.02f); if (kk < 0.03f) continue
            Matrix.translateM(c, 0, spot[s.ordinal], 0, s.x + cos(a) * w.RUN_R, mixf(w.RUN_Y1, w.RUN_Y0, u) + 0.04f + WonderWorld.foot(s), s.z + sin(a) * w.RUN_R)
            Matrix.rotateM(c, 0, -Math.toDegrees(a.toDouble()).toFloat(), 0f, 1f, 0f); Matrix.rotateM(c, 0, u * w.RUN_TURNS * TAU * w.RUN_R / 0.075f * 57.3f % 360f, 1f, 0f, 0f); Matrix.scaleM(c, 0, kk, kk, kk)
            r.drawLit(p, model.marble, c, 0f, nowT)
        }
    }

    // ------------------------------------------------------------------ ombres mobiles, lueurs de nuit
    /** Lampes qui éclairent l'île la nuit (huit au plus ; les trois premières font aussi une traînée sur la mer). */
    override fun lamps(r: IslandRenderer, t: Float) {
        fun l(x: Float, y: Float, z: Float, reach: Float, cr: Float, cg: Float, cb: Float) = r.lamp(WonderWorld.X + x, y, WonderWorld.Z + z, reach, cr, cg, cb)
        fun link(x: Float) = l(x, WonderWorld.linkY(x) + 0.5f, WonderWorld.linkZ(x), 2.1f, 0.6f, 1.3f, 1.9f)
        l(WonderWorld.OR_X, WonderWorld.OR_Y + 0.25f, WonderWorld.OR_Z + 0.4f, 3.3f, 2.3f, 1.9f, 1.7f)
        if (has(Slot.BROOM)) l(Slot.BROOM.x - 0.1f, 1.5f, Slot.BROOM.z + 0.75f, 2.1f, 2.5f, 1.5f, 0.65f) else l(1.9f, 1.2f, -3.2f, 1.6f, 1.0f, 0.8f, 1.4f)
        link(WonderWorld.LK_X1 - 0.4f)
        link(WonderWorld.LK_X1 - 5.1f)
        if (has(Slot.DUEL)) l(Slot.DUEL.x, GRASS + 1.15f, Slot.DUEL.z + 0.4f, 2.0f, 2.3f, 1.7f, 0.9f) else l(0f, 1.2f, 4.6f, 1.6f, 1.0f, 0.8f, 1.4f)
        if (has(Slot.DRAGON)) l(Slot.DRAGON.x, WonderWorld.foot(Slot.DRAGON) + 1.7f, Slot.DRAGON.z + 0.35f, 2.3f, 2.9f, 1.4f, 0.5f)
        if (has(Slot.MARBLE)) l(Slot.MARBLE.x, 2.0f, Slot.MARBLE.z + 0.7f, 2.1f, 2.4f, 1.6f, 0.75f) else l(Slot.MARBLE.x, 1.4f, Slot.MARBLE.z + 0.3f, 1.9f, 1.1f, 0.9f, 2.1f)
        if (has(Slot.HOLE)) l(Slot.HOLE.x, GRASS + 1.0f, Slot.HOLE.z + 0.4f, 1.8f, 2.0f, 1.4f, 0.8f) else l(Slot.HOLE.x, 1.3f, Slot.HOLE.z + 0.3f, 1.8f, 1.6f, 1.0f, 1.3f)
    }

    override fun lights(r: IslandRenderer, t: Float) {
        for (i in 0 until shN) {
            val gx = shX[i]; val gz = shZ[i]; var gy = ground(gx, gz)
            val k = ((shY[i] - gy) / IslandModel.LY).coerceAtLeast(0f); val x = gx - IslandModel.LX * k; val z = gz - IslandModel.LZ * k; gy = ground(x, z)
            val sp = 1f + (shY[i] - gy).coerceAtLeast(0f) * 0.35f; val al = shA[i] / (sp * sp) * (1f - 0.45f * day.lamp)
            r.shadowQuad(WonderWorld.X + x, gy, WonderWorld.Z + z, shR[i] * sp, al)
        }
        // halo de la pierre de lune, plus franc quand les anneaux s'emballent
        val halo = 0.14f + 0.38f * day.lamp + 0.05f * (gearV - 1f)
        r.glow(WonderWorld.X + WonderWorld.OR_X, WonderWorld.OR_Y, WonderWorld.Z + WonderWorld.OR_Z, 0.8f, halo, halo * 0.9f, halo * 0.85f)
        val k = day.lamp
        if (k > 0.02f) {
            for (i in 0 until WonderWorld.LK_N step 4) { val x = mixf(WonderWorld.LK_X0, WonderWorld.LK_X1, i / (WonderWorld.LK_N - 1f)); val f = k * (0.85f + 0.15f * sin(t * 2.1f + i))
                r.glow(WonderWorld.X + x, WonderWorld.linkY(x) + 0.14f, WonderWorld.Z + WonderWorld.linkZ(x) - 0.36f, 0.34f, 0.25f * f, 0.55f * f, 0.75f * f) }
            for (i in WonderWorld.CRYSTALS.indices) { val q = WonderWorld.CRYSTALS[i]; val p = COOL[i % 3]; val f = k * (0.4f + 0.08f * sin(t * 1.7f + i * 2f)); r.glow(WonderWorld.X + q[0], GRASS + 0.45f * q[2], WonderWorld.Z + q[1], 0.75f * q[2], p[0] * f, p[1] * f, p[2] * f) }
            if (!has(Slot.MARBLE)) r.glow(WonderWorld.X + Slot.MARBLE.x, GRASS + 0.6f, WonderWorld.Z + Slot.MARBLE.z - 0.2f, 1.0f, 0.26f * k, 0.22f * k, 0.45f * k)
            if (has(Slot.DRAGON)) r.glow(WonderWorld.X + Slot.DRAGON.x, WonderWorld.foot(Slot.DRAGON) + 1.32f, WonderWorld.Z + Slot.DRAGON.z, 0.6f, 0.9f * k, 0.5f * k, 0.16f * k)
            if (has(Slot.BROOM)) for (h in 0..1) r.glow(WonderWorld.X + Slot.BROOM.x, WonderWorld.foot(Slot.BROOM) + 1.05f + 0.62f * h, WonderWorld.Z + Slot.BROOM.z + 0.35f, 0.55f, 0.6f * k, 0.38f * k, 0.13f * k)
            if (has(Slot.MARBLE)) { val f = WonderWorld.foot(Slot.MARBLE); r.glow(WonderWorld.X + Slot.MARBLE.x, 2.24f + f, WonderWorld.Z + Slot.MARBLE.z, 0.6f, 0.8f * k, 0.55f * k, 0.22f * k)
                for (i in 0..5) { val u = (i + 0.5f) / 6f; val q = u * WonderWorld.RUN_TURNS * TAU; r.glow(WonderWorld.X + Slot.MARBLE.x + cos(q) * 0.58f, mixf(WonderWorld.RUN_Y1, WonderWorld.RUN_Y0, u) + 0.06f + f, WonderWorld.Z + Slot.MARBLE.z + sin(q) * 0.58f, 0.2f, 0.7f * k, 0.46f * k, 0.18f * k) } }
        }
        // poussières de lumière : elles montent doucement de la mousse, le jour à peine, la nuit franchement
        if (near) for (i in 0 until MOTES) {
            val u = (t * (0.05f + 0.03f * hash01(i, 8)) + hash01(i, 9)) % 1f; val q = hash01(i, 5) * TAU; val d = 0.9f + 3.0f * hash01(i, 6)
            val x = cos(q) * d + 0.3f * sin(t * 0.4f + i); val z = sin(q) * d * 1.15f + 0.25f * cos(t * 0.33f + i * 1.7f); val f = sin(u * 3.1416f) * (0.30f + 0.5f * day.lamp); val p = COOL[i % 3]
            val y = GRASS + 0.2f + 2.1f * u; r.glow(WonderWorld.X + x, y, WonderWorld.Z + z, 0.13f, p[0] * f * 0.8f, p[1] * f * 0.8f, p[2] * f * 0.8f); r.glow(WonderWorld.X + x, y, WonderWorld.Z + z, 0.045f, f, f, f)
        }
    }
    /** Dessus du sol où poser une ombre : mousse, marches rondes, mer. */
    private fun ground(x: Float, z: Float): Float {
        val d = sqrt((x - WonderWorld.OR_X) * (x - WonderWorld.OR_X) + (z - WonderWorld.OR_Z) * (z - WonderWorld.OR_Z))
        return max(0f, WonderWorld.height(x, z)) + (if (d < 0.74f) 0.226f else if (d < 0.94f) 0.151f else if (d < 1.14f) 0.076f else 0f) + 0.008f
    }
}
