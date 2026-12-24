package com.goodbrainrot.app.ui.arena

import android.opengl.Matrix
import com.goodbrainrot.app.ui.toy.ToyScene
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Ressort amorti : la valeur court après [to], dépasse un peu, revient. */
internal class Spring(var k: Float, var damp: Float, var v: Float = 0f) {
    var d = 0f; var to = v
    fun step(dt: Float): Float { var left = dt; while (left > 0f) { val h = minOf(left, 0.008f); d += ((to - v) * k - d * damp) * h; v += d * h; left -= h }; return v }
    fun set(x: Float) { v = x; to = x; d = 0f }
}

/**
 * La posture d'un compagnon. Repère : il regarde +z, sa gauche est +x ; [hs] dit de quel côté est la main qui tient la mousse
 * (celle qu'on voit le mieux). Les « visées » (…To) sont suivies en souplesse à la vitesse [quick] ; la tête, les oreilles et la
 * queue traînent derrière d'elles-mêmes.
 */
internal class Rig(val hs: Int) {
    // ---- placement direct
    var x = 0f; var y = 0f; var z = 0f; var yaw = 0f
    var size = 1f; var headSize = 1f
    /** Pirouettes autour du ventre (degrés) : en avant, sur le côté, en toupie. */
    var flip = 0f; var wheel = 0f; var spin = 0f
    // ---- visées
    var leanTo = 0f; var twistTo = 0f; var rollTo = 0f; var squashTo = 1f
    var hx = 0.40f; var hy = 0.52f; var hz = 0.24f; var ha = 30f; var hout = 12f      // main armée ; angle de la mousse (0 en l'air, 90 devant), écart
    var ox = 0.38f; var oy = 0.44f; var oz = 0.22f                                       // l'autre main
    var headTurn = 0f; var headNod = 0f; var headTilt = 0f
    var gazeX = 0f; var gazeY = 0f; var eyeWide = 1f; var talk = 0f
    var stepL = 0f; var stepR = 0f; var tuck = 0f; var spread = 0f
    var mood = Mood.CALM; var quick = 14f
    var armed = true; var visible = true
    /** Gonflement des joues et du corps (grand cri, géant). */
    var puff = 1f
    // ---- états souples
    private var lean = 0f; private var twist = 0f; private var roll = 0f
    val squash = Spring(420f, 15f, 1f)
    private val lagX = Spring(170f, 11f); private val lagZ = Spring(170f, 11f); private val lagY = Spring(230f, 12f); private val swing = Spring(120f, 7f); private val wag = Spring(90f, 6f)
    private val h = floatArrayOf(0.40f, 0.52f, 0.24f); private val o = floatArrayOf(0.38f, 0.44f, 0.22f); private var a = 30f; private var out = 12f
    private var turn = 0f; private var nod = 0f; private var tilt = 0f; private var gx = 0f; private var gy = 0f; private var wide = 1f; private var mouth = 0f
    private var blinkIn = 1.5f; private var blink = 1f
    private var px = 0f; private var py = 0f; private var pz = 0f; private var first = true
    val root = FloatArray(16); val body = FloatArray(16); val head = FloatArray(16); private val m = FloatArray(16)
    /** Bout de la mousse, dans le monde (traînée, éclats). */
    val tip = FloatArray(3); val chest = FloatArray(3); val top = FloatArray(3)

    /** Remet les visées au repos ; chaque image les règle à neuf. */
    fun rest(t: Float) {
        val b = sin(t * 3.1f + hs)
        leanTo = 4f; twistTo = 0f; rollTo = 0f; squashTo = 1f + 0.018f * b
        hx = 0.42f; hy = 0.50f + 0.02f * b; hz = 0.24f; ha = 26f + 5f * b; hout = 14f; ox = 0.40f; oy = 0.44f - 0.02f * b; oz = 0.20f
        headTurn = 0f; headNod = 0f; headTilt = 2f * b; gazeX = 0f; gazeY = 0f; eyeWide = 1f; talk = 0f
        stepL = 0f; stepR = 0f; tuck = 0f; spread = 0f; mood = Mood.CALM; quick = 14f; armed = true; puff = 1f; size = 1f; headSize = 1f; flip = 0f; wheel = 0f; spin = 0f
    }
    fun bump(v: Float) { squash.d += v }

    private fun go(c: Float, t: Float, dt: Float, k: Float = quick) = c + (t - c) * (1f - exp(-k * dt))
    private val sh = FloatArray(3); private val el = FloatArray(3); private val od = FloatArray(3); private val p = FloatArray(4); private val q = FloatArray(4)
    fun point(mat: FloatArray, ax: Float, ay: Float, az: Float, r: FloatArray) { p[0] = ax; p[1] = ay; p[2] = az; p[3] = 1f; Matrix.multiplyMV(q, 0, mat, 0, p, 0); r[0] = q[0]; r[1] = q[1]; r[2] = q[2] }

    fun solve(n: Toon, dt: Float) {
        val s = size * (0.90f + 0.055f * n.growth)
        // la tête, les oreilles et la queue accusent le mouvement avec un temps de retard
        if (first || dt <= 0f) { px = x; py = y; pz = z; first = false }
        val inv = if (dt > 0f) 1f / max(dt, 0.004f) else 0f
        val vx = ((x - px) * inv).coerceIn(-9f, 9f); val vy = ((y - py) * inv).coerceIn(-9f, 9f); val vz = ((z - pz) * inv).coerceIn(-9f, 9f); px = x; py = y; pz = z
        val cy = Math.toRadians(yaw.toDouble()); val c = kotlin.math.cos(cy).toFloat(); val sn = sin(cy).toFloat()
        val fwd = vx * sn + vz * c; val sideV = vx * c - vz * sn
        lagZ.to = -fwd * 0.030f; lagX.to = -sideV * 0.030f; lagY.to = -vy * 0.022f; lagZ.step(dt); lagX.step(dt); lagY.step(dt)
        swing.to = (vy * 6f + abs(fwd) * 3f).coerceIn(-40f, 50f); swing.step(dt); wag.to = (sideV * 0.12f + sin(px * 5f + py * 7f) * 0.1f).coerceIn(-0.8f, 0.8f) + if (mood == Mood.GLAD || mood == Mood.LAUGH) 0.6f * sin(System.nanoTime() / 6.0e7f % 6.2831853f) else 0f; wag.step(dt)
        squash.to = squashTo; squash.step(dt); val sq = squash.v.coerceIn(0.45f, 1.7f); val wd = 1f / sqrt(sq)
        lean = go(lean, leanTo, dt); twist = go(twist, twistTo, dt); roll = go(roll, rollTo, dt)
        h[0] = go(h[0], hx, dt); h[1] = go(h[1], hy, dt); h[2] = go(h[2], hz, dt); a = go(a, ha, dt); out = go(out, hout, dt)
        o[0] = go(o[0], ox, dt); o[1] = go(o[1], oy, dt); o[2] = go(o[2], oz, dt)
        turn = go(turn, headTurn, dt); nod = go(nod, headNod, dt); tilt = go(tilt, headTilt, dt); gx = go(gx, gazeX, dt, 18f); gy = go(gy, gazeY, dt, 18f); wide = go(wide, eyeWide, dt, 22f); mouth = go(mouth, talk, dt, 24f)
        blinkIn -= dt; if (blinkIn < 0f) blinkIn = 1.6f + 2.4f * abs(sin(px * 31f + blinkIn * 17f + lean)); blink = if (blinkIn < 0.12f) abs(blinkIn - 0.06f) / 0.06f else 1f

        Matrix.setIdentityM(root, 0); Matrix.translateM(root, 0, x, y, z); Matrix.rotateM(root, 0, yaw + spin, 0f, 1f, 0f); Matrix.scaleM(root, 0, s, s, s)
        if (flip != 0f || wheel != 0f) { Matrix.translateM(root, 0, 0f, 0.62f, 0f); if (wheel != 0f) Matrix.rotateM(root, 0, wheel, 0f, 0f, 1f); if (flip != 0f) Matrix.rotateM(root, 0, flip, 1f, 0f, 0f); Matrix.translateM(root, 0, 0f, -0.62f, 0f) }
        Matrix.scaleM(root, 0, wd, sq, wd)
        System.arraycopy(root, 0, body, 0, 16)
        Matrix.translateM(body, 0, 0f, 0.14f, 0f); Matrix.rotateM(body, 0, lean, 1f, 0f, 0f); Matrix.rotateM(body, 0, roll, 0f, 0f, 1f); Matrix.rotateM(body, 0, twist, 0f, 1f, 0f); Matrix.translateM(body, 0, 0f, -0.14f, 0f)
        if (puff != 1f) Matrix.scaleM(body, 0, puff, 1f + (puff - 1f) * 0.25f, puff)
        System.arraycopy(body, 0, head, 0, 16)
        Matrix.translateM(head, 0, lagX.v, 0.76f + lagY.v, 0.02f + lagZ.v)
        // la tête s'écrase deux fois moins que le corps : le visage reste lisible
        val hq = sqrt(sq); val hw = 1f / sqrt(hq); Matrix.scaleM(head, 0, hw / wd, hq / sq, hw / wd)
        if (puff != 1f) { val u = 1f / puff; Matrix.scaleM(head, 0, u, u, u) }
        Matrix.rotateM(head, 0, turn - twist * 0.6f, 0f, 1f, 0f); Matrix.rotateM(head, 0, nod - lean * 0.7f - lagZ.v * 160f, 1f, 0f, 0f); Matrix.rotateM(head, 0, tilt - roll * 0.4f + lagX.v * 120f, 0f, 0f, 1f)
        val big = headSize * (1.05f - 0.018f * n.growth); Matrix.scaleM(head, 0, big, big, big); Matrix.translateM(head, 0, 0f, n.ry * 0.84f, 0.02f)
        point(body, 0f, 0.42f, 0f, chest); point(head, 0f, n.ry, 0f, top)
    }

    private fun local(l: Float, px: Float, py: Float, pz: Float) { System.arraycopy(head, 0, m, 0, 16); Matrix.translateM(m, 0, l * px, py, pz) }

    /** Ajoute le compagnon à l'image ; [tint] le teinte (doubles, mousse…), [alpha] sous 1 le rend translucide. */
    fun draw(g: ToyScene, n: Toon, tint: FloatArray? = null, alpha: Float = 1f) {
        if (!visible) return
        val s = size * (0.90f + 0.055f * n.growth)
        fun put(mesh: com.goodbrainrot.app.ui.garden.SMesh, mm: FloatArray, sss: Float = 0.45f, casts: Boolean = true) { val i = g.put(mesh, mm, sss, casts, false); if (tint != null) for (k in 0..2) i.tint[k] = tint[k]; i.tint[3] = alpha }
        put(n.body, body); put(n.head, head, 0.5f)
        // oreilles, crête, chapeau
        n.ear?.let { for (k in intArrayOf(-1, 1)) {
            val w = swing.v
            when (n.kind) {
                Kind.TUFT -> { local(k.toFloat(), 0.30f, 0.27f, -0.02f); Matrix.rotateM(m, 0, -k * (40f + w * 0.25f), 0f, 0f, 1f) }
                Kind.PRANCE -> { local(k.toFloat(), 0.265f, 0.25f, 0f); Matrix.rotateM(m, 0, -k * (22f + w * 0.4f), 0f, 0f, 1f); Matrix.rotateM(m, 0, k * 12f, 0f, 1f, 0f) }
                Kind.FLOP -> { local(k.toFloat(), 0.24f, 0.30f, -0.03f); Matrix.rotateM(m, 0, -k * (118f - w * 1.7f).coerceIn(8f, 150f), 0f, 0f, 1f); Matrix.rotateM(m, 0, k * 14f, 0f, 1f, 0f) }
                Kind.CLOUD -> { local(k.toFloat(), 0.40f, 0.06f, 0.10f); Matrix.rotateM(m, 0, -k * (112f - w * 0.9f), 0f, 0f, 1f) }
                Kind.DROP -> { local(k.toFloat(), 0.40f, -0.04f, -0.05f); Matrix.rotateM(m, 0, -k * (82f - w * 0.5f), 0f, 0f, 1f) }
                Kind.CYCLO -> { local(k.toFloat(), 0.23f, 0.33f, 0f); Matrix.rotateM(m, 0, -k * 26f, 0f, 0f, 1f) }
                else -> { local(k.toFloat(), 0.17f, 0.31f, 0f); Matrix.rotateM(m, 0, -k * (10f + w * 0.6f), 0f, 0f, 1f) }
            }
            Matrix.scaleM(m, 0, k.toFloat(), 1f, 1f); put(it, m, 0.6f)
        } }
        val covered = n.look.hat != Hat.NONE && n.look.hat != Hat.GLASSES && n.look.hat != Hat.PHONES && n.look.hat != Hat.BOW && n.look.hat != Hat.FLOWER
        val cr = 1f + 0.10f * (n.growth - 1)
        if (n.crest != null && !(covered && n.kind != Kind.PLATES && n.kind != Kind.DROP)) { local(1f, 0f, n.ry * 0.97f, if (n.kind == Kind.PLATES) -0.01f else 0f); Matrix.rotateM(m, 0, -swing.v * 0.5f - lagZ.v * 200f, 1f, 0f, 0f); Matrix.rotateM(m, 0, lagX.v * 200f, 0f, 0f, 1f); Matrix.scaleM(m, 0, cr, cr, cr); put(n.crest, m, 0.5f) }
        n.hat?.let {
            when (n.look.hat) {
                Hat.GLASSES, Hat.PHONES -> put(it, head)
                Hat.BOW, Hat.FLOWER -> { val fx = n.rx * 0.62f; val fy = n.ry * 0.70f; local(-hs.toFloat(), fx, fy, n.surf(fx, fy) * 0.9f); Matrix.rotateM(m, 0, hs * 26f, 0f, 0f, 1f); Matrix.rotateM(m, 0, -hs * 30f, 0f, 1f, 0f); Matrix.scaleM(m, 0, 0.92f, 0.92f, 0.92f); put(it, m) }
                else -> { val low = when (n.look.hat) { Hat.CAP -> 0.80f; Hat.WIZARD -> 0.80f; Hat.COOK -> 0.90f; else -> 0.93f }; local(1f, 0f, n.ry * low, -0.02f); Matrix.rotateM(m, 0, -hs * 6f + lagX.v * 130f, 0f, 0f, 1f); Matrix.rotateM(m, 0, -5f - lagZ.v * 130f - swing.v * 0.15f, 1f, 0f, 0f); if (n.look.hat == Hat.CAP) { val w = n.rx / 0.36f; Matrix.scaleM(m, 0, w, 1f, w) }; put(it, m) }
            }
        }
        face(n) { q, mm, sss, _ -> put(q, mm, sss, false) }      // yeux et bouche : leur ombre ne se voit pas
        // bras : une courbe souple de l'épaule à la main
        val lim = n.limb
        for (k in 0..1) {
            val sd = if (k == 0) hs.toFloat() else -hs.toFloat(); val t = if (k == 0) h else o
            point(body, sd * 0.20f, 0.64f, 0.03f, sh); point(root, sd * t[0], t[1], t[2], od)
            val dx = od[0] - sh[0]; val dy = od[1] - sh[1]; val dz = od[2] - sh[2]; val d = sqrt(dx * dx + dy * dy + dz * dz); val len = 0.44f * s; val slack = sqrt(max(0.003f, len * len - d * d)) * 0.55f
            point(root, sd * 0.85f, 0.05f, -0.10f, el); val ex = el[0] - sh[0]; val ey = el[1] - sh[1]; val ez = el[2] - sh[2]; val l = sqrt(ex * ex + ey * ey + ez * ez).coerceAtLeast(1e-4f)
            val i = g.hose(sh[0], sh[1], sh[2], (sh[0] + od[0]) / 2f + ex / l * slack, (sh[1] + od[1]) / 2f + ey / l * slack, (sh[2] + od[2]) / 2f + ez / l * slack, od[0], od[1], od[2], 0.094f * s, 0.066f * s, lim, 0.6f, false)
            i.tint[3] = alpha; if (tint != null) for (c in 0..2) i.tint[c] = lim[c] * tint[c]
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, sh[0], sh[1], sh[2]); Matrix.scaleM(m, 0, s, s, s); put(n.joint, m)
            // la main garde la taille du corps, sans subir l'écrasement ; la mousse prolonge le bras
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, od[0], od[1], od[2]); Matrix.rotateM(m, 0, yaw + spin, 0f, 1f, 0f)
            if (wheel != 0f) Matrix.rotateM(m, 0, wheel, 0f, 0f, 1f); if (flip != 0f) Matrix.rotateM(m, 0, flip, 1f, 0f, 0f)
            if (k == 0) { Matrix.rotateM(m, 0, -sd * out, 0f, 0f, 1f); Matrix.rotateM(m, 0, a, 1f, 0f, 0f) }
            Matrix.scaleM(m, 0, s, s, s); put(n.hand, m)
            if (k == 0) { point(m, 0f, 0.62f, 0f, tip); if (armed) put(n.foam, m, 0.5f) }
        }
        // jambes : pieds au sol tant qu'il ne saute pas
        for (k in intArrayOf(-1, 1)) {
            val st = if (k < 0) stepL else stepR; val fx = k * (0.145f + spread); val fy = max(0f, st) * 0.16f + tuck * 0.12f; val fz = 0.02f + tuck * 0.12f + st * 0.10f
            point(body, k * 0.13f, 0.21f, 0f, sh); point(root, fx, fy + 0.10f, fz + 0.03f, el); point(root, fx, fy + 0.07f, fz, od)
            val i = g.hose(sh[0], sh[1], sh[2], el[0], el[1], el[2], od[0], od[1], od[2], 0.108f * s, 0.082f * s, n.legCol, 0.6f, false); i.tint[3] = alpha
            System.arraycopy(root, 0, m, 0, 16); Matrix.translateM(m, 0, fx, fy, fz); Matrix.rotateM(m, 0, k * 14f, 0f, 1f, 0f); Matrix.rotateM(m, 0, tuck * 34f - st * 18f, 1f, 0f, 0f); put(n.foot, m)
        }
        // queue
        val w = wag.v
        if (n.kind == Kind.PLATES || n.kind == Kind.CYCLO || n.kind == Kind.PRANCE || n.kind == Kind.DROP || n.kind == Kind.ASTRO) {
            val long = n.kind == Kind.PRANCE || n.kind == Kind.CYCLO
            point(body, 0f, 0.24f, -0.20f, sh); point(body, 0.10f * w, 0.12f, if (long) -0.52f else -0.40f, el); point(body, 0.32f * w, if (long) 0.50f else 0.20f, if (long) -0.58f else -0.56f, od)
            val i = g.hose(sh[0], sh[1], sh[2], el[0], el[1], el[2], od[0], od[1], od[2], (if (long) 0.07f else 0.14f) * s, (if (long) 0.05f else 0.035f) * s, n.main, 0.6f, false); i.tint[3] = alpha
            n.tail?.let { System.arraycopy(root, 0, m, 0, 16); m[12] = od[0]; m[13] = od[1]; m[14] = od[2]; Matrix.rotateM(m, 0, -w * 26f, 0f, 0f, 1f); put(it, m) }
        } else n.tail?.let { System.arraycopy(body, 0, m, 0, 16); Matrix.translateM(m, 0, 0.04f * w, if (n.kind == Kind.CREST) 0.30f else 0.27f, -0.32f); Matrix.rotateM(m, 0, w * 24f, 0f, 0f, 1f); put(it, m) }
    }

    private inline fun face(n: Toon, put: (com.goodbrainrot.app.ui.garden.SMesh, FloatArray, Float, Boolean) -> Unit) {
        val shut = mood == Mood.LAUGH || mood == Mood.OUCH || mood == Mood.SLEEP || mood == Mood.DIZZY
        val es = n.eyeS * wide
        for (k in if (n.one) ONE else TWO) {
            val ex = k * n.eyeX; val ez = n.surf(ex, n.eyeY)
            System.arraycopy(head, 0, m, 0, 16); Matrix.translateM(m, 0, ex, n.eyeY, ez - 0.012f); Matrix.rotateM(m, 0, k * 21f, 0f, 1f, 0f); Matrix.scaleM(m, 0, es, es, 1f)
            when {
                mood == Mood.LAUGH -> put(n.arc, m, 0f, false)
                mood == Mood.SLEEP -> { Matrix.scaleM(m, 0, 1f, -0.8f, 1f); put(n.arc, m, 0f, false) }
                mood == Mood.OUCH -> { if (k > 0) Matrix.scaleM(m, 0, -1f, 1f, 1f); Matrix.scaleM(m, 0, -1f, 1f, 1f); put(n.squeeze, m, 0f, false) }
                mood == Mood.DIZZY -> { Matrix.scaleM(m, 0, 1f, 1f, 0.5f); put(n.ball, m, 0f, false); Matrix.scaleM(m, 0, 1f, 1f, 2f); Matrix.translateM(m, 0, 0f, 0f, 0.018f); Matrix.rotateM(m, 0, (System.nanoTime() / 1_000_000L % 900L) * -0.4f, 0f, 0f, 1f); put(n.spiral, m, 0f, false) }
                else -> { Matrix.scaleM(m, 0, 1f, max(0.07f, blink), 1f); put(n.ball, m, 0f, false)
                    val small = if (mood == Mood.WOW) 0.72f else 1f
                    Matrix.translateM(m, 0, gx * 0.026f - k * 0.010f, gy * 0.026f, 0.036f); Matrix.scaleM(m, 0, small, small, 1f); put(n.pupil, m, 0f, false) }
            }
            if (!shut && (mood == Mood.FIERCE || mood == Mood.WOW)) {
                val by = n.eyeY + (if (mood == Mood.FIERCE) 0.112f else 0.185f) * es; System.arraycopy(head, 0, m, 0, 16)
                Matrix.translateM(m, 0, ex * 1.02f, by, n.surf(ex, by.coerceAtMost(n.ry * 0.8f)) + 0.028f); Matrix.rotateM(m, 0, k * 21f, 0f, 1f, 0f); Matrix.rotateM(m, 0, if (mood == Mood.FIERCE) k * 20f else -k * 10f, 0f, 0f, 1f); val bs = if (n.one) 1.5f else 1.08f; Matrix.scaleM(m, 0, bs, bs, 1f); put(n.brow, m, 0f, false)
            }
        }
        val gape = when (mood) { Mood.LAUGH -> 1.12f; Mood.GLAD -> 0.92f; Mood.WOW -> 1.2f; Mood.OUCH -> 0.9f; Mood.DIZZY -> 0.6f; Mood.SLEEP -> 0.55f; Mood.FIERCE -> 0.42f; Mood.CALM -> 0f }
        val g = max(gape, mouth * 1.5f); System.arraycopy(head, 0, m, 0, 16); Matrix.translateM(m, 0, 0f, n.mouthY + if (n.kind == Kind.PLATES) -0.01f else 0f, n.surf(0f, n.mouthY) + if (n.kind == Kind.PLATES) 0.068f else 0f)
        if (g < 0.08f) { Matrix.scaleM(m, 0, 1.1f, 1.1f, 1f); put(n.smile, m, 0f, false) }
        else if (mood == Mood.WOW || mood == Mood.SLEEP || mood == Mood.OUCH) { Matrix.scaleM(m, 0, g, g, 1f); put(n.ooh, m, 0.2f, false) }
        else { val laugh = if (mood == Mood.LAUGH) 0.12f * sin((System.nanoTime() / 1_000_000L % 180L) / 180f * 6.2831853f) else 0f; Matrix.scaleM(m, 0, 0.82f + 0.2f * g, g + laugh, 1f); put(n.open, m, 0.2f, false) }
    }

    private companion object { val ONE = intArrayOf(0); val TWO = intArrayOf(-1, 1) }
}
