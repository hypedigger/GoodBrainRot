package com.goodbrainrot.app.ui.dino

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Une patte : où le pied est posé (repère du monde), et le pas en cours. */
internal class Foot(val front: Boolean, val left: Boolean) {
    var x = 0f; var y = 0f; var z = 0f; var yaw = 0f; var pitch = 0f
    var step = -1f                       // -1 : posé ; sinon avancement du pas, 0..1
    var dur = 0.3f; var fx = 0f; var fz = 0f; var fyaw = 0f; var high = 0.09f
    val down get() = step < 0f
}

/**
 * Le corps vivant. L'esprit ([DinoMind]) dit où aller, quoi regarder et dans quel état il est ; ici tout devient mouvement :
 * marche à quatre temps dont les pieds posés ne glissent jamais, dos et tête qui compensent, queue qui traîne derrière,
 * respiration, clignements, regard qui précède la tête. Résultat : [bones], les matrices de la peau.
 */
internal class DinoBody(val plan: Plan, private val rnd: Random = Random(7)) {
    // ---- consignes
    /** Vitesse voulue (unités/s) et cap voulu (degrés) ; [turnMax] : rotation la plus vive. */
    var wantSpeed = 0f; var wantYaw = 0f; var turnMax = 95f
    var lookX = 0f; var lookY = 1f; var lookZ = 3f; var look = 0f
    /** Couché 0..1 ; paupières baissées 0..1 ; joie 0..1 (yeux rieurs, queue) ; gueule ouverte 0..1. */
    var lie = 0f; var drowsy = 0f; var happy = 0f; var jaw = 0f
    /** Tête : baissée en plus (degrés), penchée sur le côté ; corps : appuyé d'un côté, écrasé (1 = normal), en l'air. */
    var nod = 0f; var tilt = 0f; var lean = 0f; var squash = 1f; var hop = 0f
    /** Taille (il sort petit de l'œuf) ; ébrouement 0..1. */
    var size = 1f; var shake = 0f
    /** Rappelé quand un pied se pose : x, z, force. */
    var onStep: (Float, Float, Float) -> Unit = { _, _, _ -> }

    // ---- état
    var x = 0f; var z = 0f; var yaw = 0f; var speed = 0f; private set
    var turn = 0f; private set
    val feet = arrayOf(Foot(true, true), Foot(true, false), Foot(false, true), Foot(false, false))
    private var phase = 0f; private var t = 0f; private var gait = 0f
    private val headYaw = Spring(0f, 1.5f, 0.85f); private val headPitch = Spring(0f, 1.6f, 0.9f); private val roll = Spring(0f, 2.2f, 0.7f); private val down = Spring(0f, 1.6f, 0.9f)
    private val nodS = Spring(0f, 1.8f, 0.85f); private val tiltS = Spring(0f, 1.6f, 0.6f); private val leanS = Spring(0f, 1.4f, 0.6f); private val jawS = Spring(0f, 5f, 0.8f); private val bend = Spring(0f, 1.6f, 0.8f)
    private val tailYaw = Array(4) { Spring(0f, 1.9f - it * 0.22f, 0.45f) }; private val tailPitch = Array(4) { Spring(0f, 1.8f - it * 0.2f, 0.5f) }
    private var blinkAt = 1.5f; private var blink = 0f; private var lid = 0f; private var low = 0f; private var gx = 0f; private var gy = 0f; private var gazeAt = 0f; private var driftX = 0f; private var driftY = 0f; private var wag = 0f

    val bones = FloatArray(16 * Bones.COUNT)
    private val root = FloatArray(16); private val hips = FloatArray(16); private val chest = FloatArray(16); private val neck = Array(3) { FloatArray(16) }; val head = FloatArray(16); private val tail = Array(4) { FloatArray(16) }
    private val a = FloatArray(16); private val b = FloatArray(16); private val c = FloatArray(16); private val u = FloatArray(3); private val q = FloatArray(3); private val k = FloatArray(3)
    private val hipPivot = floatArrayOf(0f, plan.body[0].b + 0.02f, -0.28f); private val chestPivot = floatArrayOf(0f, plan.body[0].b + 0.03f, 0.04f)
    private val jawPivot = floatArrayOf(0f, plan.mouth[0] + 0.05f, plan.mouth2[0] - 0.09f)
    /** Des points utiles, dans le monde : centre du corps, bout du museau, sommet de la tête. */
    val belly = FloatArray(3); val snout = FloatArray(3); val crown = FloatArray(3)

    /** Pose l'animal ici, à l'arrêt, les quatre pieds sous lui. */
    fun place(px: Float, pz: Float, deg: Float) {
        x = px; z = pz; yaw = deg; wantYaw = deg; speed = 0f; wantSpeed = 0f; turn = 0f; gait = 0f
        for (f in feet) { home(f, 0f, u); f.x = u[0]; f.y = 0f; f.z = u[2]; f.yaw = deg; f.pitch = 0f; f.step = -1f }
    }

    /** Où ce pied devrait être, si le corps se trouvait [ahead] secondes plus loin. */
    private fun home(f: Foot, ahead: Float, out: FloatArray) {
        val r = if (f.front) plan.front[2] else plan.rear[2]; val yw = yaw + turn * ahead; val s = sin(yw * RAD); val c = cos(yw * RAD)
        // couché : les pattes avant s'allongent devant, les pattes arrière s'écartent
        val hx = (if (f.left) r[0] else -r[0]) * (1f + 0.28f * lie) * size; val hz = (r[2] + lie * (if (f.front) 0.15f else 0.06f)) * size
        out[0] = x + s * speed * ahead + hx * c + hz * s; out[1] = 0f; out[2] = z + c * speed * ahead - hx * s + hz * c
    }

    fun update(dt: Float) {
        t += dt
        move(dt); walk(dt); mood(dt); solve(dt)
    }

    private fun move(dt: Float) {
        val off = wrap(wantYaw - yaw); val brake = if (abs(off) > 70f) 0.15f else if (abs(off) > 30f) 0.55f else 1f
        val goal = wantSpeed * brake; val rate = if (goal > speed) 1.5f else 2.6f
        speed += (goal - speed).coerceIn(-rate * dt, rate * dt); if (abs(speed) < 0.004f && goal == 0f) speed = 0f
        val still = lie > 0.05f; val tg = if (still) 0f else (off * 2.6f).coerceIn(-turnMax, turnMax) * (if (abs(off) < 1.5f) 0f else 1f)
        turn += (tg - turn) * ease(7f, dt); if (abs(turn) < 0.5f && tg == 0f) turn = 0f
        yaw = wrap(yaw + turn * dt); x += sin(yaw * RAD) * speed * dt; z += cos(yaw * RAD) * speed * dt
    }

    private fun walk(dt: Float) {
        val v = abs(speed) + abs(turn) * RAD * 0.30f; val going = v > 0.05f && lie < 0.05f
        gait += ((if (going) 1f else 0f) - gait) * ease(6f, dt)
        // le pas s'allonge et s'accélère à la fois avec la vitesse ; une patte reste au sol 64 % du temps
        val freq = (1.05f + 0.85f * v) * plan.pace / sqrt(size.coerceAtLeast(0.4f)); val swing = 0.36f
        if (going) {
            val before = phase; phase += dt * freq
            for ((i, f) in feet.withIndex()) {
                val o = OFFSET[i]; val was = frac(before + o); val now = frac(phase + o)
                if (now < was && f.down) begin(f, swing / freq, 0.05f + 0.05f * min(1f, v))
            }
            if (phase > 1000f) phase -= 1000f
        } else if (feet.all { it.down }) {
            // à l'arrêt, un pied mal placé fait un petit pas de plus, un seul à la fois
            var worst: Foot? = null; var far = 0.055f * size
            for (f in feet) { home(f, 0f, u); val d = sqrt((u[0] - f.x) * (u[0] - f.x) + (u[2] - f.z) * (u[2] - f.z)) + abs(wrap(yaw - f.yaw)) * 0.002f; if (d > far) { far = d; worst = f } }
            worst?.let { begin(it, 0.24f, 0.05f) }
        }
        for (f in feet) {
            if (f.down) { f.y = 0f; f.pitch = 0f; continue }
            f.step += dt / f.dur; val s = min(1f, f.step)
            // le pied vise l'endroit où il sera au milieu de son prochain appui
            home(f, (1f - s) * f.dur + (if (going) (1f - swing) / freq * 0.5f else 0f), u)
            val e = s * s * (3f - 2f * s); f.x = f.fx + (u[0] - f.fx) * e; f.z = f.fz + (u[2] - f.fz) * e; f.y = f.high * sin(PI.toFloat() * min(1f, s * 1.05f)).coerceAtLeast(0f) * size; f.yaw = f.fyaw + wrap(yaw - f.fyaw) * e
            f.pitch = 26f * sin(PI.toFloat() * min(1f, s * 1.6f)) * (1f - s) - 12f * sin(PI.toFloat() * s) * s
            if (f.step >= 1f) { f.step = -1f; f.y = 0f; f.pitch = 0f; onStep(f.x, f.z, min(1f, v)) }
        }
    }
    private fun begin(f: Foot, dur: Float, high: Float) { f.step = 0f; f.dur = dur; f.fx = f.x; f.fz = f.z; f.fyaw = f.yaw; f.high = high }

    private fun mood(dt: Float) {
        blinkAt -= dt; if (blinkAt < 0f) { blink = 1f; blinkAt = if (rnd.nextFloat() < 0.2f) 0.28f else 2f + rnd.nextFloat() * 3.5f }
        blink = max(0f, blink - dt / 0.17f); val b = if (blink > 0f) sin(PI.toFloat() * blink) else 0f
        lid += ((max(drowsy, happy * 0.04f)) - lid) * ease(5f, dt); low += (max(happy, drowsy * 0.7f) - low) * ease(6f, dt)
        lidNow = max(lid, b); lowNow = max(low, b * 0.62f)
        gazeAt -= dt; if (gazeAt < 0f) { gazeAt = 0.5f + rnd.nextFloat() * 1.8f; driftX = (rnd.nextFloat() - 0.5f) * 7f; driftY = (rnd.nextFloat() - 0.5f) * 5f }
    }
    private var lidNow = 0f; private var lowNow = 0f

    private fun skin(bone: Int, m: FloatArray, p: FloatArray, sc: Float = 1f, sy: Float = sc) { M4.copy(m, b); if (sc != 1f || sy != 1f) M4.size(b, sc, sy, sc); M4.move(b, -p[0], -p[1], -p[2]); System.arraycopy(b, 0, bones, bone * 16, 16) }
    private fun child(out: FloatArray, parent: FloatArray, from: FloatArray, to: FloatArray) { M4.copy(parent, out); M4.move(out, to[0] - from[0], to[1] - from[1], to[2] - from[2]) }

    private fun solve(dt: Float) {
        val beat = phase * 2f * PI.toFloat(); val w = gait * min(1f, 0.35f + speed); val sleepy = lie * drowsy
        val br = sin(t * (if (sleepy > 0.5f) 1.35f else 2.1f)); val breath = br * (0.010f + 0.014f * sleepy)
        val drop = down.to(lie, dt); val sh = if (shake > 0f) sin(t * 46f) * shake else 0f
        // ---- bassin : monte et descend deux fois par foulée, roule vers la patte d'appui
        M4.id(root); M4.move(root, x, hop, z); M4.ry(root, yaw); M4.size(root, size * (1f / sqrt(squash)), size * squash, size * (1f / sqrt(squash)))
        M4.copy(root, hips); val lift = (0.011f * cos(beat * 2f) - 0.018f) * w - (plan.body[0].b - plan.body[0].e - 0.045f) * drop
        M4.move(hips, 0.012f * sin(beat) * w + leanS.x * 0.0016f, hipPivot[1] + lift, hipPivot[2])
        M4.ry(hips, 3.6f * sin(beat + 0.6f) * w); M4.rx(hips, 1.2f * sin(beat * 2f + 0.5f) * w - 2f * drop); M4.rz(hips, roll.to(3.4f * sin(beat) * w - turn * 0.035f, dt) + leanS.to(lean, dt) + sh * 6f)
        skin(Bones.HIPS, hips, hipPivot, 1f + breath * 0.5f)
        // ---- poitrine : se courbe dans les virages
        child(chest, hips, hipPivot, chestPivot); M4.ry(chest, bend.to((turn * 0.16f).coerceIn(-15f, 15f), dt) - 5.5f * sin(beat + 0.6f) * w); M4.rx(chest, -1.4f * sin(beat * 2f + 0.5f) * w); M4.rz(chest, -4.5f * sin(beat) * w - sh * 9f)
        skin(Bones.CHEST, chest, chestPivot, 1f + breath, 1f + breath * 0.8f)

        // ---- cou et tête : ce qu'il regarde, vu de sa poitrine
        val n = plan.neck; M4.local(chest, lookX, lookY, lookZ, u); val nb = plan.pivot
        val dx = u[0]; val dy = u[1] - (nb[1] - chestPivot[1]) - 0.12f; val dz = u[2] - (nb[2] - chestPivot[2]); val flat = sqrt(dx * dx + dz * dz)
        val ty = if (look > 0f) (atan2(dx, dz) / RAD).coerceIn(-78f, 78f) else 0f; val tp = if (look > 0f) (-atan2(dy, max(flat, 0.25f)) / RAD).coerceIn(-42f, 40f) else 0f
        val hy = headYaw.to(ty * look + bend.x + drop * drowsy * 34f, dt); val hp = headPitch.to(tp * look, dt); val nd = nodS.to(nod + drop * drowsy * (if (n.size > 1) 95f else 24f), dt); val tl = tiltS.to(tilt, dt)
        val still = -(1.2f * sin(beat * 2f + 0.5f) - 1.4f * sin(beat * 2f + 0.5f)) * w; val nn = n.size
        for (i in 0 until nn) {
            child(neck[i], if (i == 0) chest else neck[i - 1], if (i == 0) chestPivot else n[i - 1], n[i])
            val f = if (nn == 1) 0.40f else 0.21f; val g = if (nn == 1) 0.62f else 0.36f - i * 0.05f
            M4.ry(neck[i], hy * f); M4.rx(neck[i], hp * f * 0.8f + nd * g + still + (if (nn > 1) 2.4f * sin(t * 0.9f - i * 0.7f) + 2f * sin(beat * 2f - i) * w else 0f)); M4.rz(neck[i], tl * 0.25f)
            skin(Bones.NECK + i, neck[i], n[i])
        }
        for (i in nn..2) System.arraycopy(bones, (Bones.NECK + nn - 1) * 16, bones, (Bones.NECK + i) * 16, 16)
        val rest = 1f - (if (nn == 1) 0.40f else 0.63f); val restP = 1f - (if (nn == 1) 0.32f else 0.50f)
        child(head, neck[nn - 1], n[nn - 1], nb); M4.ry(head, hy * rest + sh * 16f); M4.rx(head, hp * restP + nd * (if (nn == 1) 0.38f else -0.12f) + 1.6f * sin(beat * 2f + 1.2f) * w + br * 0.8f); M4.rz(head, tl * 0.75f + 4f * sin(beat) * w * 0.5f + sh * 10f)
        val hs = plan.headSize; skin(Bones.HEAD, head, nb, hs)
        M4.copy(head, a); M4.size(a, hs)
        M4.copy(a, c); M4.move(c, jawPivot[0] - nb[0], jawPivot[1] - nb[1], jawPivot[2] - nb[2]); M4.rx(c, 25f * jawS.to(jaw, dt).coerceIn(-0.02f, 1.2f)); skin(Bones.JAW, c, jawPivot)
        eyes(a, dt)
        M4.point(a, plan.nostril[0] * 0f, plan.mouth[0] + 0.02f - nb[1], plan.nostril[2] - nb[2] + 0.05f, snout); M4.point(a, 0f, plan.eye[1] + 0.22f - nb[1], plan.eye[2] - 0.12f - nb[2], crown)

        // ---- queue : chaque morceau suit le précédent avec un peu de retard
        val wg = max(happy, 0.15f + 0.25f * w) * (1f - 0.85f * drowsy); wag += dt * (4.2f + 6.5f * happy); val tj = plan.tail
        for (i in 0..3) {
            child(tail[i], if (i == 0) hips else tail[i - 1], if (i == 0) hipPivot else tj[i - 1], tj[i])
            val yg = sin(wag - i * 0.75f) * (5f + 13f * happy) * wg - turn * 0.10f - 3f * sin(beat + 0.6f - i * 0.5f) * w + drop * drowsy * 24f
            val up = 2.5f * sin(t * 1.3f - i * 0.6f) + 1.5f * sin(beat * 2f - i * 0.6f) * w + happy * 4f - drop * 2f
            M4.ry(tail[i], tailYaw[i].to(yg, dt)); M4.rx(tail[i], tailPitch[i].to(up, dt) + sh * 4f); skin(Bones.TAIL + i, tail[i], tj[i])
        }
        for (i in 0..3) leg(i)
        M4.point(hips, 0f, 0f, 0.28f, belly)
    }

    private fun eyes(headM: FloatArray, dt: Float) {
        // l'œil part le premier, la tête le rattrape ; en rêvant, il glisse un peu
        M4.local(headM, lookX, lookY, lookZ, u); val nb = plan.pivot; val e = plan.eye
        val dz = max(0.2f, u[2] - (e[2] - nb[2])); val yw = if (look > 0f) (atan2(u[0], dz) / RAD).coerceIn(-17f, 17f) else 0f; val pt = if (look > 0f) (-atan2(u[1] - (e[1] - nb[1]), sqrt(dz * dz + u[0] * u[0])) / RAD).coerceIn(-14f, 12f) else 0f
        gx += (yw + driftX - gx) * ease(16f, dt); gy += (pt + driftY - gy) * ease(16f, dt)
        for (side in 0..1) {
            val s = if (side == 0) 1f else -1f; q[0] = e[0] * s; q[1] = e[1]; q[2] = e[2]
            M4.copy(headM, c); M4.move(c, q[0] - nb[0], q[1] - nb[1], q[2] - nb[2])
            M4.copy(c, a2); M4.ry(a2, gx); M4.rx(a2, gy); skin(Bones.EYE + side, a2, q)
            lidTurn(Bones.LID + side, s, -150f + 96f * lidNow, -20f * s * (1f - lidNow)); lidTurn(Bones.LOW + side, s, 152f - 50f * lowNow, 0f)
        }
    }
    private val a2 = FloatArray(16)
    /** Fait tourner une paupière autour de l'axe horizontal de l'œil : 0 = bien en face, négatif = remontée dans l'arcade. */
    private fun lidTurn(bone: Int, s: Float, deg: Float, roll: Float) {
        val lx = DinoMesh.LOOK[0] * s; val lz = DinoMesh.LOOK[2]; val l = sqrt(lx * lx + lz * lz); val az = atan2(lx / l, lz / l) / RAD
        M4.copy(c, a2); M4.ry(a2, az); M4.rz(a2, roll); M4.rx(a2, deg); M4.rz(a2, -roll); M4.ry(a2, -az); skin(bone, a2, q)
    }

    /** Hanche, genou, cheville : la patte va du corps jusqu'au pied, qui ne bouge pas tant qu'il est posé. */
    private fun leg(i: Int) {
        val f = feet[i]; val r = if (f.front) plan.front else plan.rear; val s = if (f.left) 1f else -1f; val body = if (f.front) chest else hips; val bp = if (f.front) chestPivot else hipPivot
        // le pied
        M4.id(c); M4.move(c, f.x, f.y + hop, f.z); M4.ry(c, f.yaw + s * (4f + 10f * lie)); M4.rx(c, f.pitch); M4.size(c, size); u[0] = r[2][0] * s; u[1] = 0f; u[2] = r[2][2]; skin(Bones.leg(i, 2), c, u)
        M4.point(c, 0f, r[2][1], 0f, k)
        val ax = k[0]; val ay = k[1]; val az = k[2]
        M4.point(body, r[0][0] * s - bp[0], r[0][1] - bp[1], r[0][2] - bp[2], k); val hx = k[0]; val hy = k[1]; val hz = k[2]
        fun len(p: FloatArray, o: FloatArray) = sqrt((p[0] - o[0]) * (p[0] - o[0]) + (p[1] - o[1]) * (p[1] - o[1]) + (p[2] - o[2]) * (p[2] - o[2])) * size
        val l1 = len(r[0], r[1]); val l2 = len(r[1], r[2]); var dx = ax - hx; var dy = ay - hy; var dz = az - hz; val d = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f); dx /= d; dy /= d; dz /= d
        val kx: Float; val ky: Float; val kz: Float
        if (d >= l1 + l2 - 1e-4f) { val m = d * l1 / (l1 + l2); kx = hx + dx * m; ky = hy + dy * m; kz = hz + dz * m }
        else {
            val m = ((d * d + l1 * l1 - l2 * l2) / (2f * d)).coerceIn(-l1, l1); val h = sqrt(max(0f, l1 * l1 - m * m))
            // le coude plie vers l'arrière, le genou vers l'avant, tous deux un peu vers l'extérieur
            val sy = sin(yaw * RAD); val cy = cos(yaw * RAD); val fw = if (f.front) -0.8f else 0.9f; val o = s * (0.35f + 0.75f * lie)
            var px = sy * fw + cy * o; var py = 0.15f * lie; var pz = cy * fw - sy * o; val dt = px * dx + py * dy + pz * dz; px -= dx * dt; py -= dy * dt; pz -= dz * dt; val pl = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-4f)
            kx = hx + dx * m + px / pl * h; ky = hy + dy * m + py / pl * h; kz = hz + dz * m + pz / pl * h
        }
        fun bone(part: Int, ox: Float, oy: Float, oz: Float, tx: Float, ty: Float, tz: Float) {
            M4.copy(body, c); c[12] = ox; c[13] = oy; c[14] = oz; M4.local(c, tx, ty, tz, u); val p = r[part]; val n = r[part + 1]
            M4.aim(c, (n[0] - p[0]) * s, n[1] - p[1], n[2] - p[2], u[0], u[1], u[2]); u[0] = p[0] * s; u[1] = p[1]; u[2] = p[2]; skin(Bones.leg(i, part), c, u)
        }
        bone(0, hx, hy, hz, kx, ky, kz); bone(1, kx, ky, kz, ax, ay, az)
    }

    private companion object {
        /** Amble tranquille : arrière gauche, avant gauche, arrière droite, avant droite. */
        val OFFSET = floatArrayOf(0.75f, 0.25f, 0f, 0.5f)
        fun frac(v: Float) = v - kotlin.math.floor(v)
    }
}
