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

/** Une patte levée par un geste : [w] 0 au sol, 1 en l'air (voir [DinoBody.lift]). */
internal class Paw { var w = 0f; var x = 0f; var y = 0f; var z = 0f; var pitch = 0f }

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
    /** Yeux plissés de plaisir 0..1 : deux petits arcs. */
    var squint = 0f
    /** Tête : baissée en plus (degrés), penchée sur le côté ; corps : appuyé d'un côté, écrasé (1 = normal), en l'air. */
    var nod = 0f; var tilt = 0f; var lean = 0f; var squash = 1f; var hop = 0f
    /** Taille (il sort petit de l'œuf) ; ébrouement 0..1. */
    var size = 1f; var shake = 0f
    // ---- pour les compagnons à poil et à plumes (0 : rien) ; les dinosaures ne s'en servent pas
    /** Tapi 0..1 ; assis 0..1 ; étiré : l'avant s'abaisse de tant de degrés, l'arrière reste haut. */
    var crouch = 0f; var sit = 0f; var bow = 0f
    /** Les pattes quittent le sol et suivent le corps 0..1 ; en plein bond, tendues devant et derrière 0..1 ; repliées en l'air 0..1. */
    var loose = 0f; var leap = 0f; var curl = 0f
    /** Le corps entier : roulé sur le côté, basculé vers l'avant (degrés). Il touche alors toujours le sol, jamais dessous. */
    var roll3 = 0f; var tip = 0f
    /** Oreilles couchées 0..1 ; ailerons écartés (degrés) ; il accélère plus fort. */
    var earBack = 0f; var flap = 0f; var dash = 1f
    // ---- les gestes nouveaux
    /** Dressé sur son derrière 0..1 (il fait le beau ; à combiner avec [sit]). */
    var rear = 0f
    /** Une patte levée, dans la pose de repos de son corps : de combien elle s'écarte, monte, avance, se plie ; 0 : au sol. */
    val paw = Array(4) { Paw() }
    /** Les bras d'un petit bonhomme, gauche puis droit : écart, vers l'avant, coude, et la main qui s'agite (degrés). */
    val arm = Array(2) { FloatArray(4) }
    /** Le dos ploie de côté (degrés à chaque étage) ; de quel côté il est courbé au repos (-1..1). */
    var waist = 0f; var bow3 = 1f
    /** Ailes : levées de tant de degrés, déployées 0..1. */
    var wing = 0f; var spread = 0f
    /** Sourcils : penchés (radians, + : fâchés), haussés (0..1), l'un plus que l'autre. */
    var browTilt = 0f; var browUp = 0f; var browOdd = 0f
    /** La queue s'enroule d'un côté (degrés par morceau). */
    var coil = 0f
    /** Remet au repos ce que chaque geste redemande à chaque image. */
    fun calm() { rear = 0f; for (p in paw) p.w = 0f; for (a in arm) a.fill(0f); waist = 0f; bow3 = 1f; coil = 0f; wing = 0f; spread = 0f; browTilt = 0f; browUp = 0f; browOdd = 0f }
    /** Lève la patte [i] (0 avant gauche, 1 avant droite, 2 arrière gauche, 3 arrière droite). */
    fun lift(i: Int, w: Float, x: Float, y: Float, z: Float, pitch: Float = 0f) { val p = paw[i]; p.w = w; p.x = x; p.y = y; p.z = z; p.pitch = pitch }
    /** Rappelé quand un pied se pose : x, z, force. */
    var onStep: (Float, Float, Float) -> Unit = { _, _, _ -> }
    /** De combien le sol est plus haut, là (un tapis) ; null : il est plat. */
    var under: ((Float, Float) -> Float)? = null

    // ---- état
    var x = 0f; var z = 0f; var yaw = 0f; var speed = 0f; private set
    var turn = 0f; private set
    val feet = arrayOf(Foot(true, true), Foot(true, false), Foot(false, true), Foot(false, false))
    private var phase = 0f; private var t = 0f; private var gait = 0f
    private val headYaw = Spring(0f, 1.5f, 0.85f); private val headPitch = Spring(0f, 1.6f, 0.9f); private val roll = Spring(0f, 2.2f, 0.7f); private val down = Spring(0f, 1.6f, 0.9f)
    private val nodS = Spring(0f, 1.8f, 0.85f); private val tiltS = Spring(0f, 1.6f, 0.6f); private val leanS = Spring(0f, 1.4f, 0.6f); private val jawS = Spring(0f, 5f, 0.8f); private val bend = Spring(0f, 1.6f, 0.8f)
    private val tailYaw = Array(4) { Spring(0f, 1.9f - it * 0.22f, 0.45f) }; private val tailPitch = Array(4) { Spring(0f, 1.8f - it * 0.2f, 0.5f) }
    private val crouchS = Spring(0f, 2.6f, 0.9f); private val sitS = Spring(0f, 1.7f, 0.85f); private val bowS = Spring(0f, 1.5f, 0.85f); private val flapS = Spring(0f, 3f, 0.5f); private val curlS = Spring(0f, 2.2f, 0.8f); private val napS = Spring(0f, 1.1f, 1f)
    private val earOut = Array(2) { Spring(0f, 3.2f, 0.32f) }; private val earAlong = Array(2) { Spring(0f, 2.6f, 0.35f) }; private val endOut = Spring(0f, 1.7f, 0.35f); private val endAlong = Spring(0f, 1.6f, 0.4f)
    private val rearS = Spring(0f, 1.7f, 0.8f); private val swingS = Spring(0f, 2.4f, 0.6f); private val arcS = Spring(1f, 1.4f, 0.55f); private val armS = Array(8) { Spring(0f, 3.1f, 0.65f) }; private val sailS = Spring(0f, 7f, 0.8f); private val spreadS = Spring(0f, 2.6f, 0.75f); private val tipLag = Spring(0f, 3.6f, 0.6f); private val browS = Array(3) { Spring(0f, 3.4f, 0.7f) }
    private var headY = Float.NaN; private var twitchAt = 2f; private var twitch = 0f; private var twitchSide = 0; private val chance = Random(11)
    private val rig = plan.rig; private val legs = if (rig.biped) 2..3 else 0..3; private val swing = if (rig.biped) 0.40f else if (rig.trot) 0.44f else 0.36f; private val offset = if (rig.biped) PAIR else if (rig.trot) TROT else OFFSET
    private var blinkAt = 1.5f; private var blink = 0f; private var lid = 0f; private var arc = 0f; private var gx = 0f; private var gy = 0f; private var gazeAt = 0f; private var driftX = 0f; private var driftY = 0f; private var wag = 0f

    val bones = FloatArray(16 * Bones.COUNT)
    private val root = FloatArray(16); private val hips = FloatArray(16); private val chest = FloatArray(16); private val neck = Array(3) { FloatArray(16) }; val head = FloatArray(16); private val tail = Array(4) { FloatArray(16) }
    private val a = FloatArray(16); private val b = FloatArray(16); private val c = FloatArray(16); private val u = FloatArray(3); private val q = FloatArray(3); private val k = FloatArray(3)
    private val hipPivot = plan.rig.hips ?: floatArrayOf(0f, plan.body[0].b + 0.02f, -0.28f); private val chestPivot = plan.rig.chest ?: floatArrayOf(0f, plan.body[0].b + 0.03f, 0.04f)
    private val jawPivot = plan.rig.hinge ?: floatArrayOf(0f, plan.face.mouth[1] + 0.05f, plan.face.mouth[0] - 0.06f)
    /** Des points utiles, dans le monde : centre du corps, bout du museau, sommet de la tête. */
    val belly = FloatArray(3); val snout = FloatArray(3); val crown = FloatArray(3)

    /** Pose l'animal ici, à l'arrêt, les quatre pieds sous lui. */
    fun place(px: Float, pz: Float, deg: Float) {
        x = px; z = pz; yaw = deg; wantYaw = deg; speed = 0f; wantSpeed = 0f; turn = 0f; gait = 0f
        for (f in feet) { home(f, 0f, u); f.x = u[0]; f.y = 0f; f.z = u[2]; f.yaw = deg; f.pitch = 0f; f.step = -1f }
    }

    /** À l'arrêt, tout de suite. */
    fun halt() { speed = 0f; wantSpeed = 0f; turn = 0f }

    /** Où ce pied devrait être, si le corps se trouvait [ahead] secondes plus loin. */
    private fun home(f: Foot, ahead: Float, out: FloatArray) {
        val r = if (f.front) plan.front[2] else plan.rear[2]; val yw = yaw + turn * ahead; val s = sin(yw * RAD); val c = cos(yw * RAD)
        // couché : les pattes avant s'allongent devant, les pattes arrière s'écartent
        val hx = (if (f.left) r[0] else -r[0]) * (1f + 0.28f * lie + (if (f.front) 0f else 0.30f * sitS.x)) * size; val hz = (r[2] + lie * (if (f.front) 0.15f else 0.06f) + (if (f.front) 0.0052f * bowS.x else 0.15f * sitS.x)) * size
        out[0] = x + s * speed * ahead + hx * c + hz * s; out[1] = 0f; out[2] = z + c * speed * ahead - hx * s + hz * c
    }

    fun update(dt: Float) {
        t += dt
        move(dt); walk(dt); mood(dt); solve(dt)
    }

    private fun move(dt: Float) {
        val off = wrap(wantYaw - yaw); val brake = if (abs(off) > 70f) 0.15f else if (abs(off) > 30f) 0.55f else 1f
        val goal = wantSpeed * brake; val rate = (if (goal > speed) 1.5f else 2.6f) * dash
        speed += (goal - speed).coerceIn(-rate * dt, rate * dt); if (abs(speed) < 0.004f && goal == 0f) speed = 0f
        val still = lie > 0.05f; val tg = if (still) 0f else (off * 2.6f).coerceIn(-turnMax, turnMax) * (if (abs(off) < 1.5f) 0f else 1f)
        turn += (tg - turn) * ease(7f, dt); if (abs(turn) < 0.5f && tg == 0f) turn = 0f
        yaw = wrap(yaw + turn * dt); x += sin(yaw * RAD) * speed * dt; z += cos(yaw * RAD) * speed * dt
    }

    private fun walk(dt: Float) {
        val v = abs(speed) + abs(turn) * RAD * 0.30f; val going = v > 0.05f && lie < 0.05f && loose < 0.02f
        gait += ((if (going) 1f else 0f) - gait) * ease(6f, dt)
        // le pas s'allonge et s'accélère à la fois avec la vitesse ; une patte reste au sol 64 % du temps
        val freq = (1.05f + 0.85f * v) * plan.pace * rig.quick / sqrt(size.coerceAtLeast(0.4f))
        if (going) {
            val before = phase; phase += dt * freq
            for (i in legs) {
                val f = feet[i]; val o = offset[i]; val was = frac(before + o); val now = frac(phase + o)
                if (now < was && f.down) begin(f, swing / freq, 0.05f + 0.05f * min(1f, v))
            }
            if (phase > 1000f) phase -= 1000f
        } else if (loose > 0.02f) {
            // en l'air ou sur le dos : la place au sol suit le corps, prête pour la réception
            for (i in legs) { val f = feet[i]; home(f, 0f, u); val k = ease(14f * loose, dt); f.step = -1f; f.x += (u[0] - f.x) * k; f.z += (u[2] - f.z) * k; f.yaw += wrap(yaw - f.yaw) * k }
        } else if (feet.all { it.down }) {
            // à l'arrêt, un pied mal placé fait un petit pas de plus, un seul à la fois
            var worst: Foot? = null; var far = 0.055f * size
            for (i in legs) { val f = feet[i]; home(f, 0f, u); val d = sqrt((u[0] - f.x) * (u[0] - f.x) + (u[2] - f.z) * (u[2] - f.z)) + abs(wrap(yaw - f.yaw)) * 0.002f; if (d > far) { far = d; worst = f } }
            worst?.let { begin(it, 0.24f, 0.05f) }
        }
        for (i in legs) {
            val f = feet[i]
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
        lid += (max(drowsy, squint) - lid) * ease(7f, dt); arc += ((if (squint > drowsy) smooth(0.1f, 0.6f, squint) else 0f) - arc) * ease(9f, dt)
        lidNow = max(lid, b).coerceIn(0f, 1f); joy += (happy - joy) * ease(6f, dt)
        gazeAt -= dt; if (gazeAt < 0f) { gazeAt = 0.5f + rnd.nextFloat() * 1.8f; driftX = (rnd.nextFloat() - 0.5f) * 7f; driftY = (rnd.nextFloat() - 0.5f) * 5f }
    }
    private var lidNow = 0f; private var joy = 0f
    /** Le visage, pour le nuanceur : paupières, yeux en arc, bouche, sourcils ; regard x, y, joie. */
    val face = FloatArray(8)

    private fun skin(bone: Int, m: FloatArray, p: FloatArray, sc: Float = 1f, sy: Float = sc) { M4.copy(m, b); if (sc != 1f || sy != 1f) M4.size(b, sc, sy, sc); M4.move(b, -p[0], -p[1], -p[2]); System.arraycopy(b, 0, bones, bone * 16, 16) }
    private fun child(out: FloatArray, parent: FloatArray, from: FloatArray, to: FloatArray) { M4.copy(parent, out); M4.move(out, to[0] - from[0], to[1] - from[1], to[2] - from[2]) }

    private fun solve(dt: Float) {
        val beat = phase * 2f * PI.toFloat(); val w = gait * min(1f, 0.35f + speed); val sleepy = lie * drowsy
        val br = sin(t * (if (sleepy > 0.5f) 1.35f else 2.1f)); val breath = br * (0.010f + 0.014f * sleepy)
        val drop = down.to(lie, dt); val sh = if (shake > 0f) sin(t * 46f) * shake else 0f
        curlS.to(curl, dt)
        // endormi, l'animal à poil se pose pour de bon : le ventre au sol, la queue enroulée contre lui
        val nap = if (rig.nap != null) napS.to(drop * drowsy, dt).coerceIn(0f, 1f) else 0f; var laidBy = 0f
        // ---- bassin : monte et descend deux fois par foulée, roule vers la patte d'appui
        M4.id(root); M4.move(root, x, hop, z); M4.ry(root, yaw); val rolled = abs(wrap(roll3)); val free = rolled > 0.01f || tip != 0f || loose > 0f; if (free) { val c0 = plan.body[0].b * size; M4.move(root, 0f, c0, 0f); M4.rx(root, tip); M4.rz(root, roll3); M4.move(root, 0f, -c0, 0f) }
        M4.size(root, size * (1f / sqrt(squash)), size * squash, size * (1f / sqrt(squash)))
        M4.copy(root, hips); val cr = crouchS.to(crouch, dt); val si = sitS.to(sit, dt); val bo = bowS.to(bow, dt); val re = rearS.to(rear, dt).coerceAtLeast(0f); val sw = swingS.to(waist, dt); val curve = if (rig.arc != 0f) arcS.to(bow3, dt) * rig.arc else 0f; val lift = (0.011f * rig.bob * cos(beat * 2f) - 0.018f) * w - (if (plan.body[0].ball) plan.body[0].b - plan.body[0].e - 0.045f else 0.02f) * drop - 0.034f * nap - rig.low * cr - (hipPivot[1] - 0.215f) * si
        M4.move(hips, 0.012f * sin(beat) * w + leanS.x * 0.0016f, hipPivot[1] + lift, hipPivot[2])
        M4.ry(hips, 3.6f * sin(beat + 0.6f) * w); M4.rx(hips, 1.2f * sin(beat * 2f + 0.5f) * w - 2f * drop + bo * 0.72f - 36f * si - 30f * re); M4.rz(hips, -1.5f * curve - sw * 0.6f + roll.to(3.4f * rig.sway * sin(beat) * w - turn * 0.035f, dt) + leanS.to(lean, dt) + sh * 6f)
        skin(Bones.HIPS, hips, hipPivot, 1f + breath * 0.5f)
        // ---- poitrine : se courbe dans les virages
        child(chest, hips, hipPivot, chestPivot); M4.ry(chest, bend.to((turn * 0.16f).coerceIn(-15f, 15f), dt) - 5.5f * sin(beat + 0.6f) * w); M4.rx(chest, -1.4f * sin(beat * 2f + 0.5f) * w + bo * 0.45f + 6f * si - 6f * re); M4.rz(chest, -4.5f * sin(beat) * w - sh * 9f + curve + sw)
        skin(Bones.CHEST, chest, chestPivot, 1f + breath, 1f + breath * 0.8f)

        // ---- cou et tête : ce qu'il regarde, vu de sa poitrine
        val n = plan.neck; M4.local(chest, lookX, lookY, lookZ, u); val nb = plan.pivot
        val dx = u[0]; val dy = u[1] - (nb[1] - chestPivot[1]) - 0.12f; val dz = u[2] - (nb[2] - chestPivot[2]); val flat = sqrt(dx * dx + dz * dz)
        val ty = if (look > 0f) (atan2(dx, dz) / RAD).coerceIn(-rig.twist, rig.twist) else 0f; val tp = if (look > 0f) (-atan2(dy, max(flat, 0.25f)) / RAD).coerceIn(-min(42f, rig.twist * 0.5f), min(40f, rig.twist * 0.5f)) else 0f
        val hy = headYaw.to(ty * look + bend.x + drop * drowsy * 34f, dt); val hp = headPitch.to(tp * look, dt); val nd = nodS.to(nod + drop * drowsy * (if (n.size > 1) 95f else 24f), dt); val tl = tiltS.to(tilt, dt)
        val still = -(1.2f * sin(beat * 2f + 0.5f) - 1.4f * sin(beat * 2f + 0.5f)) * w; val nn = n.size
        for (i in 0 until nn) {
            child(neck[i], if (i == 0) chest else neck[i - 1], if (i == 0) chestPivot else n[i - 1], n[i])
            val f = if (nn == 1) 0.40f else 0.21f; val g = if (nn == 1) 0.62f else 0.36f - i * 0.05f
            M4.ry(neck[i], hy * f); M4.rx(neck[i], hp * f * 0.8f + nd * g + still + (if (nn > 1) 2.4f * sin(t * 0.9f - i * 0.7f) + 2f * sin(beat * 2f - i) * w else 0f)); M4.rz(neck[i], tl * 0.25f + (curve + sw) / nn)
            skin(Bones.NECK + i, neck[i], n[i])
        }
        for (i in nn..2) System.arraycopy(bones, (Bones.NECK + nn - 1) * 16, bones, (Bones.NECK + i) * 16, 16)
        val rest = 1f - (if (nn == 1) 0.40f else 0.63f); val restP = 1f - (if (nn == 1) 0.32f else 0.50f)
        child(head, neck[nn - 1], n[nn - 1], nb); M4.ry(head, hy * rest + sh * 16f); M4.rx(head, hp * restP + nd * (if (nn == 1) 0.38f else -0.12f) + 1.6f * sin(beat * 2f + 1.2f) * w + br * 0.8f); M4.rz(head, tl * 0.75f + 4f * sin(beat) * w * 0.5f + sh * 10f + curve + sw)
        val hs = plan.headSize; skin(Bones.HEAD, head, nb, hs)
        M4.copy(head, a); M4.size(a, hs)
        M4.copy(a, c); M4.move(c, jawPivot[0] - nb[0], jawPivot[1] - nb[1], jawPivot[2] - nb[2]); val op = jawS.to(jaw, dt).coerceIn(0f, 1.1f); M4.rx(c, plan.face.open[1] * op); skin(Bones.JAW, c, jawPivot)
        eyes(a, dt); face[0] = lidNow; face[1] = arc; face[2] = op; face[3] = max(joy * 0.8f, op * 0.7f) * (1f - drowsy); face[4] = gx; face[5] = gy; face[6] = joy; if (rig.arms) { tiltNow = browS[0].to(browTilt, dt); face[3] = max(joy * 0.5f, op * 0.5f) * (1f - drowsy) + browS[1].to(browUp, dt); face[7] = browS[2].to(browOdd, dt) }
        val fc = plan.face; M4.point(a, 0f, fc.mouth[1] + 0.02f - nb[1], fc.nose[2] - nb[2] + 0.05f, snout); M4.point(a, 0f, fc.eye[1] + 0.22f - nb[1], fc.eye[2] - 0.12f - nb[2], crown)

        // ---- queue : chaque morceau suit le précédent avec un peu de retard
        val wg = max(happy, 0.15f + 0.25f * w) * (1f - 0.85f * drowsy); wag += dt * (4.2f + 6.5f * happy) * rig.wag; val tj = plan.tail
        for (i in 0..3) {
            child(tail[i], if (i == 0) hips else tail[i - 1], if (i == 0) hipPivot else tj[i - 1], tj[i])
            val yg = sin(wag - i * 0.75f) * (5f + 13f * happy) * wg - turn * 0.10f - 3f * sin(beat + 0.6f - i * 0.5f) * w + (drop * drowsy - nap) * 24f + coil
            val up = 2.5f * sin(t * 1.3f - i * 0.6f) + 1.5f * sin(beat * 2f - i * 0.6f) * w + happy * 4f - drop * 2f - 26f * curlS.x * min(1f, rolled / 60f)
            // la queue de l'endormi : elle tourne autour de la verticale, à plat sur le sol
            rig.nap?.let { M4.ry(tail[i], nap * NAP * cos(laidBy * RAD)); M4.rz(tail[i], nap * NAP * sin(laidBy * RAD)); M4.rx(tail[i], -nap * it[i]); laidBy += nap * it[i] }
            M4.ry(tail[i], tailYaw[i].to(yg, dt)); M4.rx(tail[i], tailPitch[i].to(up, dt) + sh * 4f); skin(Bones.TAIL + i, tail[i], tj[i])
        }
        if (plan.coat != null || free) { extras(dt, w, beat, sh); if (free) land() }
        for (i in legs) leg(i)
        M4.point(hips, 0f, 0f, 0.28f, belly)
    }

    /** Oreilles, ailerons, bout d'écharpe : tout ce qui suit le mouvement avec un temps de retard. */
    private fun extras(dt: Float, w: Float, beat: Float, sh: Float) {
        val fall = if (headY.isNaN()) 0f else ((head[13] - headY) / max(dt, 0.001f)).coerceIn(-3f, 3f); headY = head[13]; val nb = plan.pivot; val over = max(abs(wrap(roll3)) / 180f, max(tip, -tip - 30f) / 90f).coerceIn(0f, 1f)
        rig.ear?.let { e ->
            twitchAt -= dt; if (twitchAt < 0f) { twitchAt = 1.6f + chance.nextFloat() * 4f; twitch = 1f; twitchSide = chance.nextInt(2) }; twitch = max(0f, twitch - dt / 0.28f)
            for (i in 0..1) { val s = if (i == 0) 1f else -1f; e.copyInto(q); q[0] *= s; M4.copy(a, c); M4.move(c, q[0] - nb[0], q[1] - nb[1], q[2] - nb[2])
                if (rig.flop) { val o = earOut[i].to((-fall * 20f + abs(sh) * 34f).coerceIn(-4f, 38f) + 20f * over, dt); val l = earAlong[i].to((headPitch.v * 0.10f - speed * 9f).coerceIn(-26f, 26f), dt); M4.rz(c, s * max(o, -3f)); M4.rx(c, -l * 0.6f) }
                else { val tw = if (twitchSide == i) sin(PI.toFloat() * twitch) else 0f; val k = earOut[i].to(earBack + 0.35f * tw, dt); M4.rx(c, earAlong[i].to(-fall * 5f, dt) - 16f * k + sh * 12f); M4.rz(c, -s * 20f * k); M4.ry(c, s * 16f * k) }
                skin(Bones.EAR + i, c, q) }
        }
        rig.wing?.let { e ->
            // l'aile : le bras se lève, la main suit en retard ; au repos, elle est rangée le long du dos
            val up = sailS.to(wing, dt); val open = spreadS.to(spread, dt).coerceIn(0f, 1.1f); val fold = 1f - open; val late = tipLag.to(sailS.v * 0.045f, dt).coerceIn(-34f, 34f)
            for (i in 0..1) { val s = if (i == 0) 1f else -1f; e[0].copyInto(q); q[0] *= s; child(c, chest, chestPivot, q); M4.ry(c, s * 52f * fold); M4.rz(c, s * (up - 6f * fold + 2f * sin(t * 1.9f) * fold - 14f * over)); M4.rx(c, 10f * fold); skin(Bones.WING + i, c, q)
                q.copyInto(k3); e[1].copyInto(q); q[0] *= s; M4.move(c, q[0] - k3[0], q[1] - k3[1], q[2] - k3[2]); M4.ry(c, s * 38f * fold); M4.rz(c, s * (-late - 16f * fold)); skin(Bones.TIP + i, c, q) }
        }
        if (rig.arms) {
            val r = plan.front
            for (i in 0..1) { val s = if (i == 0) 1f else -1f
                fun at(k: Int) = armS[i * 4 + k].to(arm[i][k], dt)
                val step = sin(beat + i * PI.toFloat()) * w
                r[0].copyInto(q); q[0] *= s; child(c, chest, chestPivot, q); M4.rx(c, -at(1) - 24f * step); M4.rz(c, s * (at(0) + 3f * sin(t * 1.6f + i) + 4f * w)); skin(Bones.leg(i, 0), c, q)
                q.copyInto(k3); r[1].copyInto(q); q[0] *= s; M4.move(c, q[0] - k3[0], q[1] - k3[1], q[2] - k3[2]); M4.rx(c, -at(2) - 12f * w); M4.rz(c, s * at(3)); skin(Bones.leg(i, 1), c, q)
                q.copyInto(k3); r[2].copyInto(q); q[0] *= s; M4.move(c, q[0] - k3[0], q[1] - k3[1], q[2] - k3[2]); M4.rz(c, s * arm[i][3] * 0.35f); skin(Bones.leg(i, 2), c, q) }
        } else if (rig.biped) {
            val f = flapS.to(flap, dt); val r = plan.front
            for (i in 0..1) { val s = if (i == 0) 1f else -1f; val out = 5f + 9f * w + f + 2.5f * sin(t * 1.7f + i) + 5f * sin(beat + i * PI.toFloat()) * w
                r[0].copyInto(q); q[0] *= s; child(c, chest, chestPivot, q); M4.rx(c, 34f * over + 6f * w); M4.rz(c, s * out); skin(Bones.leg(i, 0), c, q)
                q.copyInto(k3); r[1].copyInto(q); q[0] *= s; M4.move(c, q[0] - k3[0], q[1] - k3[1], q[2] - k3[2]); M4.rz(c, s * (f * 0.22f + 4f * w)); M4.ry(c, s * 6f * w); skin(Bones.leg(i, 1), c, q); skin(Bones.leg(i, 2), c, q) }
        }
        rig.loose?.let { e -> child(c, chest, chestPivot, e); val al = endAlong.to((-3f - 9f * w - fall * 9f).coerceIn(-55f, 1f) * (1f - over), dt); val ou = endOut.to((-roll.x * 0.9f + 1.5f * sin(t * 1.4f)) * (1f - over) + 96f * over, dt); M4.rz(c, ou); M4.rx(c, al); skin(Bones.LOOSE, c, e) }
    }
    private val k3 = FloatArray(3)
    /** Pente des sourcils, en plus de celle du visage (radians). */
    var tiltNow = 0f; private set

    /** Couché, roulé ou basculé : le point le plus bas du corps et de la tête touche le sol ; en plein bond, il ne passe pas dessous. */
    private fun land() {
        val rest = (max(abs(wrap(roll3)) / 40f, max(tip, -tip - 30f) / 40f)).coerceIn(0f, 1f); lowest()
        // sur le dos, la grosse tête touche avant la croupe : tout le corps s'incline jusqu'à poser les deux
        var turned = 0f
        if (rest > 0f) for (again in 0..3) {
            val dx = lowAt[4] - lowAt[2]; val dz = lowAt[5] - lowAt[3]; val l = sqrt(dx * dx + dz * dz).coerceAtLeast(0.2f); val ux = dx / l; val uz = dz / l; val a = max(kotlin.math.atan((lowAt[1] - lowAt[0]) / l) * rest, -turned); if (abs(a) < 0.003f) break; turned += a; val c0 = cos(a); val s0 = sin(a); val px = lowAt[2]; val py = lowAt[0]; val pz = lowAt[3]
            fun turn(m: FloatArray, o: Int, w: Float) { val x0 = m[o] - w * px; val y0 = m[o + 1] - w * py; val z0 = m[o + 2] - w * pz; val f = x0 * ux + z0 * uz; val g = f * c0 + y0 * s0 - f; m[o] += g * ux; m[o + 2] += g * uz; m[o + 1] = y0 * c0 - f * s0 + w * py }
            for (b in 0 until Bones.COUNT) for (c in 0..3) turn(bones, b * 16 + c * 4, if (c == 3) 1f else 0f)
            for (m in arrayOf(hips, chest, head)) for (c in 0..3) turn(m, c * 4, if (c == 3) 1f else 0f)
            turn(snout, 0, 1f); turn(crown, 0, 1f); lowest()
        }
        // tombé sur le dos ([tip] négatif) : il pèse, le tapis s'enfonce un peu sous lui ; s'il rebondit, [hop] est la hauteur sous son dos
        val low = min(lowAt[0], min(lowAt[1], lowAt[6])); val flat = ((-tip - 30f) / 40f).coerceIn(0f, 1f); val floor = 0.012f - 0.030f * flat
        val up = if (flat > 0f) max((floor + hop - low) * flat, floor - low) else if (low < 0.012f) 0.012f - low else (0.012f - low) * rest * (if (hop > 0.02f) 0f else 1f)
        for (b in 0 until Bones.COUNT) bones[b * 16 + 13] += up
        for (m in arrayOf(hips, chest, head)) m[13] += up
        snout[1] += up; crown[1] += up
    }
    /** Les points les plus bas : de la tête, de la croupe (hauteurs, puis x et z de chacun), et la hauteur du reste. */
    private val lowAt = FloatArray(7)
    private fun lowest() {
        lowAt[0] = 9f; lowAt[1] = 9f; lowAt[6] = 9f
        for (h in 0..1) for (p in if (h == 0) plan.skull else plan.body) { if (p.cut || p.bone >= Bones.TAIL) continue; val o = p.bone * 16
            fun at(px: Float, py: Float, pz: Float, rx: Float, ry: Float, rz: Float) { val m0 = bones[o + 1]; val m1 = bones[o + 5]; val m2 = bones[o + 9]; val y = m0 * px + m1 * py + m2 * pz + bones[o + 13] - sqrt(m0 * m0 * rx * rx + m1 * m1 * ry * ry + m2 * m2 * rz * rz)
                if (h == 1 && p.bone != Bones.HIPS) lowAt[6] = min(lowAt[6], y) else if (y < lowAt[h]) { lowAt[h] = y; lowAt[2 + h * 2] = bones[o] * px + bones[o + 4] * py + bones[o + 8] * pz + bones[o + 12]; lowAt[3 + h * 2] = bones[o + 2] * px + bones[o + 6] * py + bones[o + 10] * pz + bones[o + 14] } }
            for (s in 0..1) { val g = if (s == 0) 1f else -1f; if (p.ball) at(p.a * g, p.b, p.c, p.d, p.e, p.f) else { at(p.a * g, p.b, p.c, p.r0, p.r0, p.r0); at(p.d * g, p.e, p.f, p.r1, p.r1, p.r1) } } }
    }

    // ---- le doigt : où touche-t-il sa peau ?
    /** Une boule du corps, posée par son os : de quel côté elle se trouve. */
    private class Lump(val p: Prim, val bone: Int, val side: Float)
    private val lumps by lazy { (plan.body + plan.skull).filter { !it.cut }.flatMap { p -> val o = Bones.other(p.bone); if (o == p.bone) listOf(Lump(p, o, 0f)) else listOf(Lump(p, p.bone, 1f), Lump(p, o, -1f)) } }
    private val at = FloatArray(3); private val bm = FloatArray(16); private val memo = FloatArray(3 * Bones.COUNT); private val fresh = BooleanArray(Bones.COUNT)
    private var nearest = 0
    /** Distance de ce point du monde à la peau, telle que les os la portent. */
    private fun off(x: Float, y: Float, z: Float): Float {
        java.util.Arrays.fill(fresh, false); var d = 9f; var best = 9f
        for (l in lumps) { val o = l.bone * 16
            if (!fresh[l.bone]) { fresh[l.bone] = true; System.arraycopy(bones, o, bm, 0, 16); M4.local(bm, x, y, z, at); at.copyInto(memo, l.bone * 3) }
            val sc = sqrt(bones[o] * bones[o] + bones[o + 1] * bones[o + 1] + bones[o + 2] * bones[o + 2]); val px = memo[l.bone * 3]; val e = l.p.dist(if (l.side == 0f) abs(px) else px * l.side, memo[l.bone * 3 + 1], memo[l.bone * 3 + 2]) * sc
            if (e < best) { best = e; nearest = l.bone }; d = smin(d, e, 0.04f) }
        return d - (if (plan.coat != null) 0.018f else 0f)
    }
    /**
     * Le rayon parti de l'œil touche-t-il sa peau ? [out] : le point, la normale (monde), puis le même point dans la pose de repos. Rend l'os touché, ou -1.
     */
    fun hit(e: FloatArray, r: FloatArray, out: FloatArray): Int {
        val bx = belly[0] - e[0]; val by = belly[1] - e[1]; val bz = belly[2] - e[2]; var u = max(0.05f, bx * r[0] + by * r[1] + bz * r[2] - 1.9f); val end = u + 3.8f; var n = 0
        while (u < end && n++ < 70) { val d = off(e[0] + r[0] * u, e[1] + r[1] * u, e[2] + r[2] * u)
            if (d < 0.004f) { val x = e[0] + r[0] * u; val y = e[1] + r[1] * u; val z = e[2] + r[2] * u; val b = nearest; for (i in 0..2) out[6 + i] = memo[b * 3 + i]
                val h = 0.012f; var nx = off(x + h, y, z) - off(x - h, y, z); var ny = off(x, y + h, z) - off(x, y - h, z); var nz = off(x, y, z + h) - off(x, y, z - h); val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f); nx /= l; ny /= l; nz /= l
                out[0] = x; out[1] = y; out[2] = z; out[3] = nx; out[4] = ny; out[5] = nz; return b }
            u += max(0.006f, d * 0.85f) }
        return -1
    }

    /** Quelle partie de lui est touchée : l'os et le point de repos rendus par [hit]. */
    fun zone(bone: Int, x: Float, y: Float, z: Float): Zone { val f = plan.face
        if (rig.arms) return if (y > f.mouth[1] + 0.02f && bone == Bones.HEAD) Zone.HEAD else Zone.BELLY
        return when (bone) {
            Bones.HEAD, Bones.JAW, Bones.EAR, Bones.EAR + 1 -> if (y < f.mouth[1] - 0.005f) Zone.CHIN else Zone.HEAD
            in Bones.TAIL..Bones.TAIL + 3 -> Zone.TAIL
            in Bones.NECK..Bones.NECK + 2 -> if (z > plan.pivot[2] - 0.04f) Zone.CHIN else Zone.BACK
            in Bones.LEG..Bones.LEG + 11 -> Zone.BELLY
            else -> if (rig.biped) (if (z > 0f) Zone.BELLY else Zone.BACK) else if (y > hipPivot[1] - 0.02f + 0.05f * (1f - min(1f, abs(x) / 0.2f))) Zone.BACK else Zone.BELLY } }

    /** L'œil part le premier, la tête le rattrape ; en rêvant, il glisse un peu. Regard : -1..1 à droite, en haut. */
    private fun eyes(headM: FloatArray, dt: Float) {
        M4.local(headM, lookX, lookY, lookZ, u); val nb = plan.pivot; val e = plan.face.eye; val dz = max(0.2f, u[2] - (e[2] - nb[2]))
        val yw = if (look > 0f) (atan2(u[0], dz) / RAD / 17f).coerceIn(-1f, 1f) else 0f; val pt = if (look > 0f) (atan2(u[1] - (e[1] - nb[1]), sqrt(dz * dz + u[0] * u[0])) / RAD / 14f).coerceIn(-1f, 1f) else 0f
        gx += (yw + driftX / 17f - gx) * ease(16f, dt); gy += (pt + driftY / 14f - gy) * ease(16f, dt)
    }

    /** Hanche, genou, cheville : la patte va du corps jusqu'au pied, qui ne bouge pas tant qu'il est posé. */
    private fun leg(i: Int) {
        val f = feet[i]; val r = if (f.front) plan.front else plan.rear; val s = if (f.left) 1f else -1f; val body = if (f.front) chest else hips; val bp = if (f.front) chestPivot else hipPivot
        // le pied
        M4.id(c); M4.move(c, f.x, f.y + hop + (under?.invoke(f.x, f.z) ?: 0f), f.z); M4.ry(c, f.yaw + s * (4f + 10f * lie)); M4.rx(c, f.pitch); M4.size(c, size); u[0] = r[2][0] * s; u[1] = 0f; u[2] = r[2][2]
        if (loose > 0f) {
            // la patte suit le corps : tendue dans le bond, repliée sur le dos
            val fr = if (f.front) 1f else -1f; val cu = curlS.x; M4.copy(body, a); M4.move(a, r[2][0] * s * (1f + 0.12f * cu) - bp[0], leap * 0.07f + cu * (0.085f + 0.022f * sin(t * 8f + i * 1.9f)) - bp[1], r[2][2] + fr * (0.17f * leap - 0.02f * cu) + cu * 0.035f * sin(t * 6.3f + i * 2.4f) - bp[2])
            M4.rx(a, if (rig.biped) 74f * (tip / 80f).coerceIn(0f, 1f) else 30f * cu + 34f * leap * fr); M4.blend(c, a, smooth(0f, 1f, loose), size)
        }
        val p = paw[i]; val lifted = if (p.w > 0f) p.w else if (f.front) rearS.x.coerceIn(0f, 1f) else 0f
        if (lifted > 0.001f) {
            // un geste : la patte quitte le sol et suit le corps ; dressé, les pattes de devant se replient d'elles-mêmes
            val own = p.w > 0f; M4.copy(body, a); M4.move(a, (r[2][0] + (if (own) p.x else -0.02f)) * s - bp[0], (if (own) p.y else 0.15f) - bp[1], r[2][2] + (if (own) p.z else 0.07f) - bp[2]); M4.rx(a, if (own) p.pitch else 58f); M4.blend(c, a, smooth(0f, 1f, lifted), size)
        }
        run {
            // jamais plus loin que la patte n'est longue
            M4.point(c, 0f, r[2][1], 0f, k); val tx = k[0]; val ty = k[1]; val tz = k[2]; M4.point(body, r[0][0] * s - bp[0], r[0][1] - bp[1], r[0][2] - bp[2], k); val ex = tx - k[0]; val ey = ty - k[1]; val ez = tz - k[2]; val e = sqrt(ex * ex + ey * ey + ez * ez)
            fun part(o: FloatArray, p2: FloatArray) = sqrt((o[0] - p2[0]) * (o[0] - p2[0]) + (o[1] - p2[1]) * (o[1] - p2[1]) + (o[2] - p2[2]) * (o[2] - p2[2]))
            val most = (part(r[0], r[1]) + part(r[1], r[2])) * size * (if (lifted > 0.001f || gait < 0.3f) 0.985f else 1.10f); if (e > most) { val g = most / e - 1f; c[12] += ex * g; c[13] += ey * g; c[14] += ez * g }
        }
        skin(Bones.leg(i, 2), c, u)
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
            var px = sy * fw + cy * o; var py = 0.15f * lie; var pz = cy * fw - sy * o
            if (loose > 0f) { val n = 1f / size; px = (body[8] * fw + body[0] * o) * n; py = (body[9] * fw + body[1] * o) * n; pz = (body[10] * fw + body[2] * o) * n }
             val dt = px * dx + py * dy + pz * dz; px -= dx * dt; py -= dy * dt; pz -= dz * dt; val pl = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-4f)
            kx = hx + dx * m + px / pl * h; ky = hy + dy * m + py / pl * h; kz = hz + dz * m + pz / pl * h
        }
        fun bone(part: Int, ox: Float, oy: Float, oz: Float, tx: Float, ty: Float, tz: Float) {
            M4.copy(body, c); c[12] = ox; c[13] = oy; c[14] = oz; M4.local(c, tx, ty, tz, u); val p = r[part]; val n = r[part + 1]
            M4.aim(c, (n[0] - p[0]) * s, n[1] - p[1], n[2] - p[2], u[0], u[1], u[2]); u[0] = p[0] * s; u[1] = p[1]; u[2] = p[2]; skin(Bones.leg(i, part), c, u)
        }
        bone(0, hx, hy, hz, kx, ky, kz); bone(1, kx, ky, kz, ax, ay, az)
    }

    private companion object {
        /** De combien chaque morceau de la queue s'enroule, en dormant. */
        const val NAP = 34f
        /** Amble tranquille : arrière gauche, avant gauche, arrière droite, avant droite. */
        val OFFSET = floatArrayOf(0.75f, 0.25f, 0f, 0.5f)
        /** Trot : les pattes en diagonale ; à deux pattes : l'une, puis l'autre. */
        val TROT = floatArrayOf(0f, 0.5f, 0.5f, 0f); val PAIR = floatArrayOf(0f, 0f, 0f, 0.5f)
        fun frac(v: Float) = v - kotlin.math.floor(v)
    }
}
