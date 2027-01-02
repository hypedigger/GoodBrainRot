package com.goodbrainrot.app.ui.island

import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.TAU
import com.goodbrainrot.app.ui.garden.mixf
import com.goodbrainrot.app.ui.island.AmberWorld.Slot
import com.goodbrainrot.app.ui.island.IslandWorld.GRASS
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// L'île aux aventures — animation : un wagonnet de citrouilles va et vient sur le
// viaduc, le dinosaure sort la tête de sa galerie quand il approche, le boa se
// balance et goûte l'air, le cerbère dort, le Goulu grignote. Tout dépend seulement
// du temps, sans aucune allocation par image. Positions dans le repère de l'île.
// ===========================================================================

internal class AmberScene(override val model: AmberModel, private val sync: IslandSync) : IsleScene {
    private val day = sync.day
    private val base = FloatArray(16).also { Matrix.setIdentityM(it, 0); Matrix.translateM(it, 0, AmberWorld.X, 0f, AmberWorld.Z) }
    private val spot = Array(Slot.entries.size) { FloatArray(16) }
    private val a = FloatArray(16); private val b = FloatArray(16)
    private fun has(s: Slot) = model.has(s)
    private var lastTap = 0L
    /** Horloge de chaque scène : elle s'accélère un instant quand on touche le lieu. */
    private val clock = FloatArray(Slot.entries.size) { it * 1.9f }
    private val poke = FloatArray(Slot.entries.size) { 99f }
    private val seen = LongArray(AmberWorld.TAPS.size)
    private var nowT = 0f; private var ride = 6f; private var duckT = 0f; private var duckV = 1f
    /** Le dinosaure : 0 = tapi dans le noir, 1 = la tête dehors. */
    private var out = 0.6f; private val head = FloatArray(16)

    private companion object {
        val WHITE = floatArrayOf(1f, 1f, 1f)
        val LEAVES = arrayOf(floatArrayOf(0.90f, 0.54f, 0.21f), floatArrayOf(0.85f, 0.38f, 0.23f), floatArrayOf(0.94f, 0.70f, 0.24f), floatArrayOf(0.79f, 0.31f, 0.20f))
        const val DRIFT = 7; const val TRIP = 46f; const val MOTES = 12; const val DINO_K = 0.50f; const val HOP = 0.42f; const val ROUND = 5.2f
    }

    private fun step1(u: Float) = u.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    private fun burst(r: IslandRenderer, x: Float, y: Float, z: Float, n: Int, v: Float, cr: Float, cg: Float, cb: Float, s: Float) = r.burst(AmberWorld.X + x, y, AmberWorld.Z + z, n, v, cr, cg, cb, s)
    private fun age(k: Int, now: Long): Float { val at = sync.amberAt[k]; return if (at == 0L) 99f else ((now - at) / 1000f).coerceAtLeast(0f) }
    /** Vrai une seule fois après chaque tape sur l'élément [k]. */
    private fun fresh(k: Int): Boolean { val at = sync.amberAt[k]; if (at == seen[k]) return false; seen[k] = at; return at != 0L }
    private val near get() = sync.trip > 2.4f

    /** Où en est le wagonnet : 0 sur la rive des merveilles, 1 devant la galerie (il s'arrête un moment à chaque bout). */
    private fun along(): Float { val u = (ride / TRIP) % 1f; return if (u < 0.42f) step1(u / 0.42f) else if (u < 0.55f) 1f else if (u < 0.95f) 1f - step1((u - 0.55f) / 0.40f) else 0f }

    override fun step(r: IslandRenderer, t: Float, dt: Float, now: Long) {
        nowT = t; ride += dt
        val hit = sync.amberTapAt; val which = sync.amberTap; val d = (now - hit) / 1000f
        for (s in Slot.entries) {
            val i = s.ordinal; val on = which == i && hit != 0L && d in 0f..1.4f; poke[i] = if (which == i && hit != 0L) d else 99f
            clock[i] += dt * (if (on) 1f + 2.6f * (1f - d / 1.4f) else 1f)
            val m = spot[i]; System.arraycopy(base, 0, m, 0, 16)
            if (on) { val sy = 1f - 0.17f * sin(d * 22f) * exp(-d * 5f); val sx = 1f / sqrt(sy); Matrix.translateM(m, 0, s.x, GRASS, s.z); Matrix.scaleM(m, 0, sx, sy, sx); Matrix.translateM(m, 0, -s.x, -GRASS, -s.z) }
        }
        if (hit != lastTap && which in Slot.entries.indices) {
            lastTap = hit; val s = Slot.entries[which]
            burst(r, s.x, s.tipY - 0.4f, s.z, 18, 1.6f, 1f, 0.92f, 0.55f, 0.16f); burst(r, s.x, s.tipY - 0.4f, s.z, 8, 1.1f, 1f, 1f, 1f, 0.12f)
        }
        // il sort la tête quand le wagonnet arrive, sinon il guette, en rentrant de temps en temps dans le noir
        val c = clock[Slot.RUN.ordinal]; val near = along() > 0.86f; val hide = step1((sin(c * 0.45f) - 0.90f) / 0.06f)
        val want = if (poke[Slot.RUN.ordinal] < 1.2f) 1.15f else if (near) 1f else 0.88f - 1.0f * hide; out += (want - out) * (1f - exp(-dt * (if (want > out) 5f else 3f)))
        // décor touché
        if (fresh(0)) for (k in 0 until 10) { val h = r.rnd() * TAU; val p = LEAVES[k % 4]; r.emit(AmberWorld.X + AmberWorld.OAK_X + 0.6f * cos(h), GRASS + 1.5f + 0.4f * r.rnd(), AmberWorld.Z + AmberWorld.OAK_Z + 0.5f * sin(h), 0.5f * cos(h), 0.3f, 0.5f * sin(h), 1.0f, 0.06f, p[0] * 0.6f, p[1] * 0.6f, p[2] * 0.6f, 0) }
        for (i in AmberWorld.PUMPKINS.indices) if (fresh(1 + i)) { val q = AmberWorld.PUMPKINS[i]; burst(r, q[0], GRASS + 0.4f * q[2], q[1], 12, 1.1f, 1f, 0.72f, 0.3f, 0.10f) }
        for (i in AmberWorld.SUNFLOWERS.indices) if (fresh(1 + model.pumpkins.size + i)) { val q = AmberWorld.SUNFLOWERS[i]; burst(r, q[0], GRASS + 0.95f * q[2], q[1], 14, 1.0f, 1f, 0.85f, 0.35f, 0.09f) }
        val kd = AmberWorld.TAPS.size - 1; val dd = age(kd, now); if (fresh(kd)) r.ring(AmberWorld.X + AmberWorld.DU_X, AmberWorld.Z + AmberWorld.DU_Z, 0.9f, t)
        duckV = 1f + 5f * step1(dd / 0.2f) * (1f - step1((dd - 0.5f) / 1.6f)) * (if (dd < 3f) 1f else 0f); duckT += dt * duckV
    }

    /** Pose [m] dans le repère de l'emplacement [s] : position depuis son centre, cap (degrés, 0 = vers +z), échelle. */
    private fun place(m: FloatArray, s: Slot, x: Float, y: Float, z: Float, yaw: Float, k: Float) { Matrix.translateM(m, 0, spot[s.ordinal], 0, s.x + x, GRASS + y, s.z + z); Matrix.rotateM(m, 0, yaw, 0f, 1f, 0f); Matrix.scaleM(m, 0, k, k, k) }

    override fun draw(r: IslandRenderer, p: GProg, t: Float, now: Long) {
        val m = model
        r.seasoned(p, true)
        r.drawLit(p, m.ground, base, 0f, t); r.drawLit(p, m.decor, base, 1f, t); r.drawLit(p, m.link, base, 0f, t)
        for (s in Slot.entries) m.still[s.ordinal]?.let { val own = s == Slot.BOA; if (own) r.seasoned(p, false); r.drawLit(p, it, spot[s.ordinal], 0.5f, t); if (own) r.seasoned(p, true) }
        val o = age(0, now); squash(AmberWorld.OAK_X, AmberWorld.OAK_Z, if (o < 1.6f) 0.10f * sin(o * 17f) * exp(-o * 3f) else 0f); r.drawLit(p, m.oak, a, 1f, t)
        r.seasoned(p, false); m.treats?.let { r.drawLit(p, it, spot[Slot.WORDS.ordinal], 0f, t) }
        for (i in m.pumpkins.indices) { val q = AmberWorld.PUMPKINS[i]; val d = age(1 + i, now); val hop = if (d < 0.55f) 0.30f * sin(d / 0.55f * 3.1416f) else 0f; squash(q[0], q[1], if (d < 1.4f) 0.26f * sin(d * 15f) * exp(-d * 3.6f) else 0f, hop); r.drawLit(p, m.pumpkins[i], a, 0f, t) }
        for (i in m.sunflowers.indices) { val q = AmberWorld.SUNFLOWERS[i]; val d = age(1 + m.pumpkins.size + i, now); squash(q[0], q[1], if (d < 1.6f) 0.16f * sin(d * 12f) * exp(-d * 2.6f) else 0f); if (d < 1.8f) { Matrix.translateM(a, 0, q[0], GRASS, q[1]); Matrix.rotateM(a, 0, 9f * sin(d * 8f) * exp(-d * 2f), 0f, 0f, 1f); Matrix.translateM(a, 0, -q[0], -GRASS, -q[1]) }; r.drawLit(p, m.sunflowers[i], a, 1f, t) }
        wagon(r, p); ducks(r, p); falling(r, p, o)
        if (has(Slot.RUN)) tyrant(r, p, clock[Slot.RUN.ordinal])
        if (has(Slot.BOA)) boa(r, p, clock[Slot.BOA.ordinal])
        if (has(Slot.VILLAGE)) hound(r, p, clock[Slot.VILLAGE.ordinal])
        if (has(Slot.WORDS)) gobbler(r, p, clock[Slot.WORDS.ordinal])
        if (has(Slot.PEGS)) pearls(r, p, clock[Slot.PEGS.ordinal])
        r.paint(p, WHITE)
    }
    private fun squash(x: Float, z: Float, k: Float, up: Float = 0f) {
        val y = AmberWorld.height(x, z); val sy = 1f - k; val sx = 1f / sqrt(sy)
        Matrix.translateM(a, 0, base, 0, x, y + up, z); Matrix.scaleM(a, 0, sx, sy, sx); Matrix.translateM(a, 0, -x, -y, -z)
    }

    // ------------------------------------------------------------------ le wagonnet : le viaduc, puis la courbe jusqu'à la galerie
    private var wx = 0f; private var wy = 0f; private var wz = 0f
    private val stop = if (has(Slot.RUN)) 0.62f else 0f
    /** Point de la voie à la distance [u] (0..1) : la rive est aux trois quarts du trajet. */
    private fun rail(u: Float) {
        val shore = if (stop > 0f) 0.80f else 1f
        if (u < shore) { wx = mixf(AmberWorld.LK_X0 + 0.4f, AmberWorld.LK_X1 - (if (stop > 0f) 0f else 0.25f), u / shore); wz = AmberWorld.linkZ(wx); wy = AmberWorld.linkY(wx) + 0.055f }
        else { val v = (u - shore) / (1f - shore) * stop; wx = AmberWorld.railX(v); wz = AmberWorld.railZ(v); wy = GRASS + 0.055f }
    }
    private fun wagon(r: IslandRenderer, p: GProg) {
        val u = along(); val e = 0.006f; rail((u + e).coerceAtMost(1f)); val x1 = wx; val y1 = wy; val z1 = wz; rail((u - e).coerceAtLeast(0f)); val dx = x1 - wx; val dy = y1 - wy; val dz = z1 - wz; rail(u)
        Matrix.translateM(b, 0, base, 0, wx, wy + 0.004f * sin(u * 900f), wz); Matrix.rotateM(b, 0, Math.toDegrees(atan2(dx, dz).toDouble()).toFloat(), 0f, 1f, 0f); Matrix.rotateM(b, 0, -Math.toDegrees(atan2(dy, sqrt(dx * dx + dz * dz)).toDouble()).toFloat(), 1f, 0f, 0f)
        r.drawLit(p, model.cart, b, 0f, nowT)
    }

    // ------------------------------------------------------------------ la cane et ses trois petits, à la queue leu leu
    private fun duckX(q: Float) = AmberWorld.DU_X + AmberWorld.DU_RX * cos(q)
    private fun duckZ(q: Float) = AmberWorld.DU_Z + AmberWorld.DU_RZ * sin(q)
    private fun lag(k: Int) = if (k == 0) 0f else 0.22f + 0.36f * k
    private fun ducks(r: IslandRenderer, p: GProg) {
        for (k in 0..3) {
            val q = duckT * 0.22f - lag(k); val x = duckX(q); val z = duckZ(q); val yaw = Math.toDegrees(atan2(-sin(q) * AmberWorld.DU_RX, cos(q) * AmberWorld.DU_RZ).toDouble()).toFloat()
            val f = nowT * 2.1f + k * 1.4f; Matrix.translateM(b, 0, base, 0, x, 0.0f + 0.010f * sin(f), z); Matrix.rotateM(b, 0, yaw, 0f, 1f, 0f); Matrix.rotateM(b, 0, 4f * sin(f * (if (duckV > 1.5f) 4f else 1f)), 0f, 0f, 1f)
            r.drawLit(p, if (k == 0) model.duck else model.duckling, b, 0f, nowT)
        }
    }

    // ------------------------------------------------------------------ les feuilles du chêne : quelques-unes tombent toujours, une brassée quand on le secoue
    private fun falling(r: IslandRenderer, p: GProg, shake: Float) {
        if (!near) return
        val n = if (shake < 2.4f) DRIFT * 2 else DRIFT
        for (i in 0 until n) {
            val u = if (i < DRIFT) (nowT * (0.11f + 0.05f * hash01(i, 41)) + hash01(i, 42)) % 1f else shake / (1.5f + 0.7f * hash01(i, 41))
            if (u >= 1f) continue
            val h = hash01(i, 43) * TAU; val d = 0.35f + 0.45f * hash01(i, 44) + 0.35f * u; val y = mixf(GRASS + 1.35f, GRASS + 0.02f, u); val k = step1(u / 0.08f) * step1((1f - u) / 0.12f); if (k < 0.03f) continue
            Matrix.translateM(b, 0, base, 0, AmberWorld.OAK_X + cos(h) * d + 0.10f * sin(nowT * 1.7f + i), y, AmberWorld.OAK_Z + sin(h) * d * 0.95f + 0.08f * cos(nowT * 1.3f + i * 2f)); Matrix.rotateM(b, 0, nowT * 70f + i * 53f, 0f, 1f, 0f); Matrix.rotateM(b, 0, 38f * sin(nowT * 2.6f + i), 1f, 0f, 0f); Matrix.scaleM(b, 0, k, k, k)
            r.paint(p, LEAVES[i % 4]); r.drawLit(p, model.leaf, b, 0f, nowT)
        }
        r.paint(p, WHITE)
    }

    // ------------------------------------------------------------------ le dinosaure qui guette
    private fun tyrant(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.RUN; val z = -0.55f + 1.15f * out; val look = 10f * sin(t * 0.62f) * out; val y = AmberWorld.DINO_Y + 0.02f * sin(t * 1.4f)
        place(b, s, 0.05f * sin(t * 0.62f), y, z, look, DINO_K); Matrix.rotateM(b, 0, 3f * sin(t * 0.9f + 1f) - 12f, 1f, 0f, 0f)
        System.arraycopy(b, 0, head, 0, 16); r.drawLit(p, model.dino, b, 0f, nowT)
        val snap = poke[s.ordinal]; val open = 7f + 3f * sin(t * 1.4f) + (if (along() > 0.86f) 9f * abs(sin(t * 3.2f)) else 0f) + (if (snap < 1f) 20f * abs(sin(snap * 9f)) else 0f)
        Matrix.rotateM(a, 0, b, 0, open, 1f, 0f, 0f); r.drawLit(p, model.dinoJaw, a, 0f, nowT)
    }

    // ------------------------------------------------------------------ le boa : la tête se balance, la langue goûte l'air
    private fun boa(r: IslandRenderer, p: GProg, t: Float) {
        place(b, Slot.BOA, AmberWorld.BOA_HX, AmberWorld.BOA_HY + 0.008f * sin(t * 1.3f), AmberWorld.BOA_HZ, -8f + 15f * sin(t * 0.7f), 1f); Matrix.rotateM(b, 0, -13f + 4f * sin(t * 0.9f), 1f, 0f, 0f); Matrix.rotateM(b, 0, 5f * sin(t * 0.7f + 0.8f), 0f, 0f, 1f); r.drawLit(p, model.boaHead, b, 0f, nowT)
        val f = step1((sin(t * 1.1f) - 0.35f) / 0.3f); if (f > 0.02f) { Matrix.translateM(a, 0, b, 0, 0f, -0.03f, 0.29f); Matrix.rotateM(a, 0, 14f * sin(t * 21f), 1f, 0f, 0f); Matrix.scaleM(a, 0, 1f, 1f, f); r.drawLit(p, model.tongue, a, 0f, nowT) }
    }

    // ------------------------------------------------------------------ le cerbère : il dort ; touché, la tête du milieu ouvre les yeux
    private fun hound(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.VILLAGE; val br = 0.02f * sin(t * 1.5f); place(b, s, AmberWorld.DOG_X, 0.14f, AmberWorld.DOG_Z, 10f, 1.12f); System.arraycopy(b, 0, a, 0, 16); Matrix.scaleM(a, 0, 1f + br * 0.5f, 1f + br, 1f); r.drawLit(p, model.dog, a, 0f, nowT)
        val up = if (poke[s.ordinal] < 2.2f) step1(poke[s.ordinal] / 0.2f) * (1f - step1((poke[s.ordinal] - 1.7f) / 0.5f)) else step1((sin(t * 0.23f) - 0.93f) / 0.03f)
        for (k in -1..1) {
            val e = if (k == 0) up else 0f; Matrix.translateM(a, 0, b, 0, k * 0.215f, (if (k == 0) 0.215f else 0.115f) + 0.010f * sin(t * 1.5f + k * 0.7f) + 0.05f * e, (if (k == 0) 0.09f else 0.15f)); Matrix.rotateM(a, 0, k * 20f, 0f, 1f, 0f); Matrix.rotateM(a, 0, (if (k == 0) 4f else 10f) - 16f * e, 1f, 0f, 0f); Matrix.rotateM(a, 0, k * -9f, 0f, 0f, 1f)
            r.drawLit(p, if (e > 0.4f) model.dogAwake else model.dogHead, a, 0f, nowT)
        }
    }

    // ------------------------------------------------------------------ le Goulu : il grignote une lettre près de l'étal
    private fun gobbler(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.WORDS; val chew = abs(sin(t * 5.2f)) * step1((sin(t * 0.8f) + 0.35f) / 0.3f)
        place(b, s, AmberWorld.GOB_X, 0.0f, AmberWorld.GOB_Z, -14f + 8f * sin(t * 0.6f), 1.25f); Matrix.rotateM(b, 0, -20f, 1f, 0f, 0f); Matrix.scaleM(b, 0, 1f + 0.05f * chew, 1f - 0.06f * chew, 1f + 0.05f * chew); r.drawLit(p, model.gobbler, b, 0f, nowT)
        Matrix.translateM(a, 0, b, 0, 0f, 0.150f + 0.03f * chew, 0.262f); Matrix.rotateM(a, 0, -20f, 1f, 0f, 0f); Matrix.rotateM(a, 0, 8f * sin(t * 1.7f), 0f, 0f, 1f); r.drawLit(p, model.cookie, a, 0f, nowT)
    }

    // ------------------------------------------------------------------ Mille ricochets : la bille tombe du bec, rebondit de perle en perle et finit dans le panier qui va et vient
    private val face = FloatArray(16); private var ballX = 0f; private var ballY = 0f; private var ballOn = false
    /** Trois tirs qui se suivent : les perles touchées, puis l'endroit où la bille tombe. */
    private val shots = arrayOf(intArrayOf(3, 8, 13, 19, 23, 28), intArrayOf(2, 7, 11, 17, 22, 30), intArrayOf(3, 9, 15, 20, 24, 31))
    private fun hopX(q: IntArray, k: Int) = if (k < 0) 0f else if (k < q.size) AmberWorld.PEG_DOTS[q[k]][0] else AmberWorld.PEG_DOTS[q[k - 1]][0] * 0.4f
    private fun hopY(q: IntArray, k: Int) = if (k < 0) 0.66f else if (k < q.size) AmberWorld.PEG_DOTS[q[k]][1] + 0.065f else -0.585f
    private fun hopAt(k: Int) = 0.8f + k * HOP
    private fun pearls(r: IslandRenderer, p: GProg, t: Float) {
        val s = Slot.PEGS; Matrix.translateM(face, 0, spot[s.ordinal], 0, s.x, GRASS + AmberWorld.PEG_Y, s.z); Matrix.rotateM(face, 0, AmberWorld.PEG_TILT, 1f, 0f, 0f)
        val q = shots[((t / ROUND).toInt()) % shots.size]; val u = t % ROUND; val land = hopAt(q.size)
        // le bec vise la première perle et recule un peu au départ
        val aim = Math.toDegrees(atan2(hopX(q, 0), 0.66f - hopY(q, 0)).toDouble()).toFloat(); val kick = 0.03f * exp(-abs(u - 0.45f) * 14f)
        Matrix.translateM(b, 0, face, 0, 0f, 0.80f + kick, 0.13f); Matrix.rotateM(b, 0, aim * step1(u / 0.4f), 0f, 0f, 1f); r.drawLit(p, model.spout, b, 0f, nowT)
        // le panier est au rendez-vous
        val bx = hopX(q, q.size) + 0.34f * sin((u - land) * 1.5f) * step1(abs(u - land) / 0.5f); val dip = if (u > land) 0.05f * sin((u - land) * 16f) * exp(-(u - land) * 5f) else 0f
        Matrix.translateM(b, 0, face, 0, bx, -0.60f - dip, 0.12f); r.drawLit(p, model.scoop, b, 0f, nowT)
        ballOn = u in 0.45f..land
        if (ballOn) {
            val k = if (u < 0.8f) -1 else ((u - 0.8f) / HOP).toInt(); val v = if (k < 0) (u - 0.45f) / 0.35f else ((u - 0.8f) / HOP) % 1f
            val x0 = hopX(q, k); val y0 = hopY(q, k); val x1 = hopX(q, k + 1); val y1 = hopY(q, k + 1); val up = if (k < 0) 0f else 0.10f
            ballX = mixf(x0, x1, v); ballY = (if (k < 0) mixf(y0, y1, v * v) else mixf(y0, y1, v) + 4f * up * v * (1f - v)); Matrix.translateM(b, 0, face, 0, ballX, ballY, AmberWorld.PEG_FACE + 0.01f); r.drawLit(p, model.marble, b, 0f, nowT)
        }
    }
    /** La lueur des perles touchées : elles restent allumées jusqu'à ce que la bille soit dans le panier. */
    private fun sparks(r: IslandRenderer, t: Float) {
        fun g(x: Float, y: Float, z: Float, s: Float, k: Float, cg: Float, cb: Float) = r.glow(face[0] * x + face[4] * y + face[8] * z + face[12], face[1] * x + face[5] * y + face[9] * z + face[13], face[2] * x + face[6] * y + face[10] * z + face[14], s, k, cg * k, cb * k)
        val q = shots[((t / ROUND).toInt()) % shots.size]; val u = t % ROUND; val out = 1f - step1((u - hopAt(q.size) - 0.5f) / 0.5f)
        for (i in q.indices) { val d = u - hopAt(i); if (d > 0f && out > 0.02f) { val o = AmberWorld.PEG_DOTS[q[i]]; val k = (0.75f + 0.9f * exp(-d * 7f)) * out; g(o[0], o[1], 0.11f, 0.17f + 0.16f * exp(-d * 6f), k, 0.66f, 0.26f); g(o[0], o[1], 0.11f, 0.07f, k, 0.92f, 0.70f) } }
        if (ballOn) g(ballX, ballY, 0.12f, 0.13f, 0.40f, 0.95f, 0.85f)
        // les huit lampes de la nuit sont prises : ce plateau-là s'éclaire par ses propres perles
        if (day.lamp > 0.02f) for (i in AmberWorld.PEG_DOTS.indices step 2) { val o = AmberWorld.PEG_DOTS[i]; g(o[0], o[1], 0.11f, 0.10f, day.lamp * (0.30f + 0.10f * sin(t * 2f + i)), 0.66f, 0.28f) }
    }

    // ------------------------------------------------------------------ ombres mobiles, lueurs de nuit
    /** Lampes qui éclairent l'île la nuit (huit au plus ; les trois premières font aussi une traînée sur la mer). */
    override fun lamps(r: IslandRenderer, t: Float) {
        fun l(x: Float, y: Float, z: Float, reach: Float, cr: Float, cg: Float, cb: Float) = r.lamp(AmberWorld.X + x, y, AmberWorld.Z + z, reach, cr, cg, cb)
        fun link(k: Int) { val x = post(k); l(x + 0.1f, AmberWorld.linkY(x) + 0.3f, AmberWorld.linkZ(x) - 0.31f, 1.9f, 2.2f, 1.35f, 0.55f) }
        link(6); link(4); l(AmberWorld.pierX(AmberWorld.PIER_LAMP, 0.17f), 0.80f, AmberWorld.pierZ(AmberWorld.PIER_LAMP, 0.17f), 1.8f, 1.9f, 1.15f, 0.48f)
        l(AmberWorld.OAK_X, GRASS + 1.0f, AmberWorld.OAK_Z + 0.75f, 2.3f, 2.0f, 1.35f, 0.62f)
        if (has(Slot.RUN)) l(Slot.RUN.x, GRASS + 0.95f, Slot.RUN.z + 0.95f, 2.0f, 2.7f, 1.6f, 0.62f)
        if (has(Slot.VILLAGE)) l(Slot.VILLAGE.x, GRASS + 0.95f, Slot.VILLAGE.z + 0.55f, 2.2f, 2.5f, 1.6f, 0.75f)
        if (has(Slot.WORDS)) l(Slot.WORDS.x + 0.1f, GRASS + 0.95f, Slot.WORDS.z + 0.75f, 2.0f, 2.7f, 1.75f, 0.8f)
        if (has(Slot.BOA)) l(Slot.BOA.x - 0.55f, GRASS + 0.85f, Slot.BOA.z - 0.30f, 2.0f, 2.4f, 1.5f, 0.65f)
    }
    private fun post(k: Int) = mixf(AmberWorld.LK_X0 + 0.75f, AmberWorld.LK_X1 - 0.75f, k / 6f)

    private fun shade(r: IslandRenderer, x: Float, y: Float, z: Float, rad: Float, k: Float) { val gy = max(0f, AmberWorld.height(x, z)) + 0.012f; val h = ((y - gy) / IslandModel.LY).coerceAtLeast(0f); val sp = 1f + (y - gy).coerceAtLeast(0f) * 0.35f; r.shadowQuad(AmberWorld.X + x - IslandModel.LX * h, gy, AmberWorld.Z + z - IslandModel.LZ * h, rad * sp, k / (sp * sp) * (1f - 0.45f * day.lamp)) }
    private fun halo(r: IslandRenderer, x: Float, y: Float, z: Float, s: Float, k: Float) = r.glow(AmberWorld.X + x, y, AmberWorld.Z + z, s, 0.80f * k, 0.50f * k, 0.18f * k)
    override fun lights(r: IslandRenderer, t: Float) {
        if (along() > 0.8f) shade(r, wx, GRASS + 0.12f, wz, 0.24f, 0.42f)
        for (k in 0..3) { val q = duckT * 0.22f - lag(k); r.shadowQuad(AmberWorld.X + duckX(q) + 0.04f, 0.012f, AmberWorld.Z + duckZ(q) + 0.03f, if (k == 0) 0.24f else 0.15f, 0.22f) }
        if (has(Slot.WORDS)) shade(r, Slot.WORDS.x + AmberWorld.GOB_X, GRASS + 0.05f, Slot.WORDS.z + AmberWorld.GOB_Z, 0.27f, 0.40f)
        if (has(Slot.RUN)) shade(r, Slot.RUN.x, GRASS + 0.25f, Slot.RUN.z + 0.55f + 0.42f * out, 0.34f, 0.45f)
        if (has(Slot.PEGS)) sparks(r, clock[Slot.PEGS.ordinal])
        // ses yeux luisent : le soir, et le jour quand il est tapi dans le noir
        if (has(Slot.RUN)) {
            val hid = step1((0.42f - out) / 0.3f); val e = max(hid, 0.85f * day.lamp) * (if (sin(t * 0.9f) > 0.985f) 0.15f else 1f)
            if (e > 0.02f) for (g in -1..1 step 2) {
                val x: Float; val y: Float; val z: Float
                if (hid > 0.5f) { x = Slot.RUN.x + 0.05f * sin(t * 0.62f) + 0.20f * g; y = GRASS + 0.66f; z = Slot.RUN.z + 0.47f }
                else { val q = IslandHeads.EYE; val ex = q[0] * 1.12f * g; val ey = q[1]; val ez = q[2] + 0.17f; x = head[0] * ex + head[4] * ey + head[8] * ez + head[12] - AmberWorld.X; y = head[1] * ex + head[5] * ey + head[9] * ez + head[13]; z = head[2] * ex + head[6] * ey + head[10] * ez + head[14] - AmberWorld.Z }
                r.glow(AmberWorld.X + x, y, AmberWorld.Z + z, 0.15f, 0.95f * e, 0.55f * e, 0.10f * e); r.glow(AmberWorld.X + x, y, AmberWorld.Z + z, 0.055f, e, 0.85f * e, 0.40f * e)
            }
        }
        val k = day.lamp
        if (k > 0.02f) {
            for (i in 0..6 step 2) { val x = post(i); halo(r, x + 0.10f, AmberWorld.linkY(x) + 0.28f, AmberWorld.linkZ(x) - 0.31f, 0.36f, k * (0.9f + 0.1f * sin(t * 2.3f + i))) }
            halo(r, AmberWorld.pierX(AmberWorld.PIER_LAMP, 0.17f), 0.72f, AmberWorld.pierZ(AmberWorld.PIER_LAMP, 0.17f), 0.36f, k)
            if (has(Slot.RUN)) for (g in -1..1 step 2) halo(r, Slot.RUN.x + 0.60f * g, GRASS + 0.84f, Slot.RUN.z + 0.77f, 0.46f, k * (0.92f + 0.08f * sin(t * 2.7f + g)))
            if (has(Slot.BOA)) halo(r, Slot.BOA.x - 0.84f, GRASS + 0.50f, Slot.BOA.z - 0.68f, 0.44f, k)
            if (has(Slot.WORDS)) { halo(r, Slot.WORDS.x + 0.88f, GRASS + 0.70f, Slot.WORDS.z + 0.24f, 0.36f, k); halo(r, Slot.WORDS.x - 0.24f, GRASS + 0.50f, Slot.WORDS.z + 0.24f, 0.60f, 0.7f * k) }
            if (has(Slot.VILLAGE)) { halo(r, Slot.VILLAGE.x + 0.16f, GRASS + 0.72f, Slot.VILLAGE.z - 0.30f, 0.55f, 0.65f * k); halo(r, Slot.VILLAGE.x - 0.80f, GRASS + 0.30f, Slot.VILLAGE.z + 0.24f, 0.30f, 0.6f * k) }
            // lucioles dans l'herbe
            if (near) for (i in 0 until MOTES) { val f = sin(t * (0.8f + 0.5f * hash01(i, 8)) + i * 2.4f).coerceAtLeast(0f); val q = hash01(i, 5) * TAU; val d = 1.3f + 2.4f * hash01(i, 6); val x = cos(q) * d + 0.4f * sin(t * 0.37f + i); val z = sin(q) * d * 1.3f + 0.3f * cos(t * 0.31f + i * 1.7f); val e = f * f * k; r.glow(AmberWorld.X + x, GRASS + 0.35f + 0.25f * sin(t * 0.6f + i), AmberWorld.Z + z, 0.10f, 0.75f * e, 0.80f * e, 0.25f * e) }
        }
    }
}
