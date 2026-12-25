package com.goodbrainrot.app.ui.museum

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Ce que l'animal fait quand on le touche. */
internal enum class Act { CALL, EARS, TRUNK, TAIL, HEAD, LOOK, STOMP, NECK, MANE, BELLY, WALK, WING, FIN, ROLL, BLINK, ARMS }
internal enum class Form { WALKER, BIPED, BIRD, FISH, WHALE, TURTLE, FLYER }

/**
 * Les manières d'une espèce, en mètres et secondes. [stride] longueur d'un cycle de pas ; [speed] allure ; [lift] hauteur du pied ;
 * [flexF], [flexH] pliure du bas de patte devant et derrière ; [bendF], [bendH] côté où plie une patte droite ; [circle] rayon du
 * chemin ; [breath] secondes par souffle ; [puff] ampleur du souffle ; [look] angles que la tête s'autorise (côté, haut).
 */
internal class Manner(
    val form: Form, val stride: Float = 1f, val speed: Float = 0.8f, val lift: Float = 0.12f, val duty: Float = 0.66f, val flexF: Float = 0.7f, val flexH: Float = 0.5f,
    val bendF: Float = 1f, val bendH: Float = 1f, val circle: Float = 5f, val breath: Float = 4f, val puff: Float = 0.02f, val lookY: Float = 0.7f, val lookX: Float = 0.3f,
    val steps: Float = 3f, val beat: Float = 1f, val wave: Float = 0.1f, val sway: Float = 1f
)

/**
 * L'animal vivant : il respire, cligne des yeux, regarde, remue la queue et les oreilles, fait quelques pas sur un grand cercle,
 * et répond quand on le touche. Aucune image enregistrée : chaque pose est calculée, les pieds posés ne glissent jamais.
 */
internal class Life(val m: Model, val k: Manner, seed: Int = 7) {
    val rig = Rig(m)
    private var rnd = seed * 7919 + 13
    private fun dice(): Float { rnd = rnd * 1103515245 + 12345; return ((rnd ushr 8) and 0xFFFF) / 65535f }

    private val root = m.bone("root"); private val hips = m.bone("hips"); private val chest = m.bone("chest"); private val head = m.bone("head"); private val jaw = m.bone("jaw")
    private val neck = m.chain("neck"); private val tail = m.chain("tail"); private val trunk = m.chain("trunk"); private val spine = m.chain("spine")
    private val earL = m.bone("earL"); private val earR = m.bone("earR"); private val earL1 = m.bone("earL1"); private val earR1 = m.bone("earR1")
    private val wingL = m.chain("wingL"); private val wingR = m.chain("wingR"); private val finL = m.chain("finL"); private val finR = m.chain("finR"); private val paddL = m.bone("padL"); private val paddR = m.bone("padR")
    /** Pattes : avant gauche, avant droite, arrière gauche, arrière droite (ou seulement les deux de derrière). */
    private val legs: List<IntArray> = listOf("fl", "fr", "hl", "hr").map { m.chain(it) }.filter { it.size == 4 || it.size == 5 }
    private val two = legs.size == 2
    /** Une queue portée à l'horizontale balaie de côté ; une queue pendante se balance. */
    private val level = tail.size > 1 && abs(m.pivot[tail.last() * 3 + 2] - m.pivot[tail[0] * 3 + 2]) > abs(m.pivot[tail.last() * 3 + 1] - m.pivot[tail[0] * 3 + 1])
    /** Mesures au repos, en mètres : hauteur, plus grande dimension, demi-longueur, largeur, milieu (avant-arrière et en hauteur). */
    val height: Float; val size: Float; val half: Float; val wide: Float; val mid: Float; val midY: Float
    val grounded = k.form in WALKS
    /** La tête et le milieu du corps, dans le monde. */
    val headAt = FloatArray(3); val centre = FloatArray(3)

    // ---- sorties
    /** Souffle (0 à 1), regard (x, y), paupière (0 ouverte, 1 fermée). */
    var breath = 0f; var gazeX = 0f; var gazeY = 0f; var lid = 0f
    /** Où est le corps, et vers où il va. */
    val pos = FloatArray(3); var yaw = 0f; var speed = 0f
    /** Contacts avec le sol, pour les ombres : x, y, z, rayon. */
    val feet = FloatArray(16)
    var clock = 0f; private set
    var gait = false; private set

    // ---- marche
    private var path = 0f; private var goal = 0f; private var cycle = 0f
    private val foot = FloatArray(12); private val from = FloatArray(12); private val swing = FloatArray(4) { -1f }; private val dur = FloatArray(4) { 1f }; private val high = FloatArray(4); private val old = FloatArray(4)
    private val flex = FloatArray(4); private val phase0: FloatArray
    private val tmp = FloatArray(3); private val tmq = FloatArray(4)

    // ---- gestes en cours
    private val since = FloatArray(Act.entries.size) { 99f }; private val last = FloatArray(Act.entries.size) { 4f }
    private var nextBlink = 1.5f; private var blink = 9f
    private var lookX = 0f; private var lookY = 0f; private var wantX = 0f; private var wantY = 0f; private var nextLook = 2f
    private var nextWalk = 5f + 3f * dice(); private var nextIdle = 3f
    /** Où regarder (dans le monde), ou NaN : ce qu'il veut. */
    var watch = floatArrayOf(Float.NaN, 0f, 0f)
    /** La visite de comparaison : il reste sur place, tourné comme on le pose. */
    var still = false
    /** Hauteur où flotte un nageur ou un oiseau, posé dans la galerie. */
    var lifted = 0f

    init {
        var lo = 1e9f; var hi = -1e9f; var a = 1e9f; var b = -1e9f; var e = -1e9f; var f = 1e9f
        for (v in 0 until m.nv step 3) { val y = m.at(v, 1); lo = min(lo, y); hi = max(hi, y); val z = m.at(v, 2); a = min(a, z); b = max(b, z); val x = m.at(v, 0); e = max(e, x); f = min(f, x) }
        height = hi - lo; wide = e - f; half = (b - a) / 2; mid = (a + b) / 2; midY = (hi + lo) / 2; size = max(height, max(b - a, wide))
        phase0 = if (two) floatArrayOf(0f, 0.5f) else floatArrayOf(0.25f, 0.75f, 0f, 0.5f)
        place(0f)
        for (i in legs.indices) { rest(i, 0f, tmp); for (j in 0..2) { foot[i * 3 + j] = tmp[j]; from[i * 3 + j] = tmp[j] } }
    }

    private fun place(s: Float) { if (still || k.form !in WALKS) { return }; val f = s / k.circle; pos[0] = k.circle * cos(f); pos[2] = k.circle * sin(f); yaw = -f }
    /** Où serait le pied [i] au repos, le corps ayant avancé de [ahead]. */
    private fun rest(i: Int, ahead: Float, o: FloatArray) {
        val p = legs[i].last() * 3; val f = (path + ahead) / k.circle; val walk = k.form in WALKS && !still
        val y = if (walk) -f else yaw; val c = cos(y); val s = sin(y); val x = m.pivot[p]; val z = m.pivot[p + 2]
        o[0] = (if (walk) k.circle * cos(f) else pos[0]) + c * x + s * z; o[1] = m.pivot[p + 1]; o[2] = (if (walk) k.circle * sin(f) else pos[2]) - s * x + c * z
    }
    fun stand(x: Float, z: Float, turn: Float) { still = true; pos[0] = x; pos[1] = 0f; pos[2] = z; yaw = turn; for (i in legs.indices) { rest(i, 0f, tmp); for (j in 0..2) foot[i * 3 + j] = tmp[j]; swing[i] = -1f } }

    /** Le toucher : un geste, tout de suite. */
    fun play(a: Act, seconds: Float = SECONDS[a.ordinal]) {
        if (a == Act.WALK) { stroll(k.steps); return }
        if (a == Act.STOMP) { val i = if (two) 0 else (dice() * 1.99f).toInt(); if (speed < 0.02f && i < legs.size && swing[i] < 0f) lift(i, 0.85f, 2.2f); return }
        since[a.ordinal] = 0f; last[a.ordinal] = seconds; nextIdle = max(nextIdle, seconds + 1.5f)
    }
    private fun act(a: Act): Float { val t = since[a.ordinal] / last[a.ordinal]; return if (t < 1f) t else -1f }
    val calling get() = act(Act.CALL) >= 0f
    fun stroll(d: Float) { if (still || k.form !in WALKS) return; goal = max(goal, path) + d; nextWalk = d / k.speed + 7f + 6f * dice() }
    private fun lift(i: Int, seconds: Float, h: Float) { swing[i] = 0f; dur[i] = seconds; high[i] = h; for (j in 0..2) from[i * 3 + j] = foot[i * 3 + j] }

    fun step(dt0: Float) {
        val dt = dt0.coerceIn(0f, 0.05f); clock += dt; for (i in since.indices) since[i] += dt
        idle(dt); walk(dt); breathe(); gaze(dt); pose(dt)
    }

    private fun idle(dt: Float) {
        nextBlink -= dt; blink += dt; if (nextBlink < 0f) { blink = 0f; nextBlink = 2.2f + 4.5f * dice(); if (dice() < 0.2f) nextBlink = 0.35f }
        nextIdle -= dt; if (nextIdle < 0f) { nextIdle = 3.5f + 4f * dice(); val a = IDLE[k.form.ordinal]; val g = a[(dice() * a.size).toInt().coerceAtMost(a.size - 1)]; if (g != Act.STOMP || speed < 0.02f) play(g) }
        nextWalk -= dt; if (nextWalk < 0f && !still) stroll(k.steps * (0.7f + 0.6f * dice()))
    }

    private fun walk(dt: Float) {
        if (k.form !in WALKS) return
        val left = goal - path; val want = if (left > 0.02f && !still) k.speed * min(1f, 0.25f + left / (k.stride * 0.7f)) else 0f
        speed = if (want > speed) min(want, speed + k.speed * dt / 0.9f) else max(want, speed - k.speed * dt / 0.5f); if (want == 0f && speed < 0.02f) speed = 0f
        gait = speed > 0.03f; path += speed * dt; place(path)
        val period = k.stride / max(speed, 0.12f * k.speed)
        if (gait) { val was = cycle; cycle += dt / period
            for (i in legs.indices) { val p = wrapped(cycle + phase0[i]); val q = wrapped(was + phase0[i]); if (p >= k.duty && q < k.duty && swing[i] < 0f) lift(i, (1f - k.duty) * period, 1f) } }
        var busy = 0; for (i in legs.indices) if (swing[i] >= 0f) busy++
        for (i in legs.indices) {
            if (swing[i] < 0f) {
                // arrêté, un pied resté loin de sa place y revient, un seul à la fois
                if (!gait && busy == 0) { rest(i, 0f, tmp); val e = dist(tmp, i); if (e > 0.06f * m.pivot[legs[i][0] * 3 + 1]) { lift(i, 0.5f, 0.6f); busy++ } }
                flex[i] = chase(flex[i], 0f, 14f, dt); continue
            }
            swing[i] += dt / dur[i]; val t = min(1f, swing[i]); val ahead = if (gait) speed * ((1f - t) * dur[i] + k.duty * period * 0.5f) else 0f
            rest(i, min(ahead, max(0f, goal - path) + 0.02f), tmp); val e = ease(t)
            for (j in intArrayOf(0, 2)) foot[i * 3 + j] = mixf(from[i * 3 + j], tmp[j], e)
            val up = sin(PI.toFloat() * min(1f, t * 1.08f)).coerceAtLeast(0f); foot[i * 3 + 1] = m.pivot[legs[i].last() * 3 + 1] + k.lift * high[i] * up * up.coerceAtLeast(0.3f)
            flex[i] = (if (i < 2 && !two) k.flexF else k.flexH) * min(1.25f, high[i]) * sin(PI.toFloat() * min(1f, t * 1.25f)).coerceAtLeast(0f)
            if (t >= 1f) { swing[i] = -1f; foot[i * 3 + 1] = m.pivot[legs[i].last() * 3 + 1] }
        }
    }
    private fun wrapped(a: Float) = a - kotlin.math.floor(a)
    private fun dist(a: FloatArray, i: Int): Float { val x = a[0] - foot[i * 3]; val z = a[2] - foot[i * 3 + 2]; return sqrt(x * x + z * z) }

    private fun breathe() {
        val t = wrapped(clock / k.breath); val b = act(Act.BELLY); val c = act(Act.CALL)
        breath = 0.5f - 0.5f * cos(6.2832f * (if (t < 0.42f) t / 0.84f else 0.5f + (t - 0.42f) / 1.16f)); if (b >= 0f) breath += 2.2f * swell(b, 0.35f, 0.4f); if (c >= 0f) breath += 1.3f * swell(c, 0.15f, 0.6f)
        val s = if (blink < 0.32f) sin(PI.toFloat() * blink / 0.32f) else 0f; val h = act(Act.BLINK); lid = max(s, if (h >= 0f) swell(h, 0.2f, 0.25f) else 0f).coerceIn(0f, 1f)
    }

    private fun gaze(dt: Float) {
        nextLook -= dt; if (nextLook < 0f) { nextLook = 2.5f + 4f * dice(); wantY = (dice() * 2f - 1f) * k.lookY * 0.75f; wantX = (dice() * 1.4f - 0.7f) * k.lookX }
        val l = act(Act.LOOK); var y = wantY; var x = wantX
        if (l >= 0f && !watch[0].isNaN()) {
            val a = wrap(atan2(watch[0] - pos[0], watch[2] - pos[2]) - yaw); y = a.coerceIn(-k.lookY, k.lookY); if (abs(a) > 2.4f) y = 0f
            val hy = if (head >= 0) m.pivot[head * 3 + 1] else 1f; val dx = watch[0] - pos[0]; val dz = watch[2] - pos[2]; x = (-atan2(watch[1] - hy, sqrt(dx * dx + dz * dz))).coerceIn(-k.lookX, k.lookX)
        }
        if (speed > 0.05f && l < 0f) { y *= 0.35f; x *= 0.5f }
        lookY = chase(lookY, y, 2.6f, dt); lookX = chase(lookX, x, 2.6f, dt)
        gazeX = chase(gazeX, ((y - lookY) * 0.9f).coerceIn(-0.32f, 0.32f), 9f, dt); gazeY = chase(gazeY, (-(x - lookX) * 0.8f).coerceIn(-0.22f, 0.22f), 9f, dt)
    }

    private fun pose(dt: Float) {
        rig.rest()
        when (k.form) { Form.WALKER -> walker(); Form.BIPED -> biped(); Form.BIRD -> bird(); Form.FISH -> fish(); Form.WHALE -> whale(); Form.TURTLE -> turtle(); Form.FLYER -> flyer() }
        rig.solve()
        for (i in legs.indices) { rig.reach(legs[i], foot[i * 3], foot[i * 3 + 1], foot[i * 3 + 2], flex[i], if (two || i > 1) k.bendH else k.bendF)
            for (j in 0..2) feet[i * 4 + j] = foot[i * 3 + j]; feet[i * 4 + 3] = m.pivot[legs[i][0] * 3 + 1] * 0.22f }
        marks()
    }

    private fun marks() {
        val c = cos(yaw); val s = sin(yaw); centre[0] = pos[0] + s * mid; centre[1] = pos[1] + midY; centre[2] = pos[2] + c * mid
        if (head >= 0) rig.pivotAt(head, headAt) else System.arraycopy(centre, 0, headAt, 0, 3)
    }

    /** Le corps posé dans le monde, avec le balancement du pas. */
    private fun carry(bob: Float, roll: Float) {
        if (root < 0) return
        val p = root * 3; val c = cos(yaw); val s = sin(yaw); val x = m.pivot[p]; val z = m.pivot[p + 2]
        rig.move[p] = pos[0] + c * x + s * z - x; rig.move[p + 1] = pos[1] + bob; rig.move[p + 2] = pos[2] - s * x + c * z - z
        rig.turn(root, 0f, yaw); rig.turn(root, 0f, 0f, roll)
    }
    private val moving get() = min(1f, speed / k.speed)
    private fun nod() { val n = neck.size + 1f; val h = act(Act.HEAD); val y = lookY; var x = lookX
        val shake = if (h >= 0f) swell(h, 0.1f, 0.3f) * sin(h * 26f) * 0.16f else 0f
        val c = act(Act.CALL); if (c >= 0f) x -= 0.30f * k.lookX / 0.3f * swell(c, 0.18f, 0.35f)
        for (i in neck) rig.turn(i, x / n + 0.012f * sin(clock * 0.9f), y / n); rig.turn(head, x / n + 0.03f * moving * sin(cycle * 12.566f + 1f), y / n + shake, shake * 0.6f)
    }
    private fun ears(calm: Float) {
        val e = act(Act.EARS); val c = act(Act.CALL); val fan = calm * (0.5f + 0.5f * sin(clock * 0.31f))
        fun ear(b: Int, b1: Int, s: Float, ph: Float) { if (b < 0) return
            var y = fan * (0.5f + 0.5f * sin(clock * 1.9f + ph)); if (e >= 0f) y = mixf(y, 0.5f + 0.5f * sin(e * 6.2832f * 4f - 1.57f), swell(e, 0.08f, 0.15f)) ; if (c >= 0f) y = mixf(y, 0.9f, swell(c, 0.15f, 0.3f))
            // vers l'avant : l'oreille s'écarte de la tête
            rig.turn(b, 0f, -s * y * EAR_SWING, 0f); rig.turn(b1, 0f, -s * EAR_SWING * 0.6f * (y - 0.4f) * if (e >= 0f) 1f else 0.5f, 0f) }
        ear(earL, earL1, 1f, 0f); ear(earR, earR1, -1f, 0.5f)
    }
    private fun swish(amp: Float) { val t = act(Act.TAIL); val n = tail.size.coerceAtLeast(1); val g = if (t >= 0f) swell(t, 0.1f, 0.25f) else 0f
        for ((j, b) in tail.withIndex()) { val a = (j + 1f) / n; rig.turn(b, -0.10f * g / n, 0f, 0f); val w = amp * (0.35f + 0.65f * (0.5f + 0.5f * sin(clock * 0.37f))) * sin(clock * 1.5f - j * 0.55f) + g * 0.95f * sin(clock * 6.4f - j * 0.6f); if (level) rig.turn(b, 0f, w * a * 1.1f / n * 2f + 0.05f * moving * sin(cycle * 6.2832f - j * 0.6f), 0f) else rig.turn(b, 0f, 0f, w * a * 1.1f / n * 2f) } }
    private fun proboscis() {
        if (trunk.isEmpty()) return
        val n = trunk.size; val t = act(Act.TRUNK); val c = act(Act.CALL); val g = if (t >= 0f) swell(t, 0.25f, 0.3f) else 0f; val u = if (c >= 0f) swell(c, 0.22f, 0.35f) else 0f
        for ((j, b) in trunk.withIndex()) { val a = j / (n - 1f)
            var x = 0.055f * sin(clock * 0.8f - j * 0.55f) - 0.02f; var z = 0.060f * sin(clock * 0.62f - j * 0.45f)
            x += moving * 0.03f * sin(cycle * 12.566f - j * 0.5f)
            // il la tend vers l'enfant et en remue le bout
            if (g > 0f) { x += g * (if (a < 0.45f) -0.30f else 0.10f - 0.30f * a + 0.22f * sin(clock * 3.1f - j * 0.7f)); z += g * 0.10f * sin(clock * 2.3f - j * 0.8f) }
            // il la lève en barrissant : la base monte, le bout se recourbe
            if (u > 0f) { x = mixf(x, if (a < 0.4f) -0.42f else -0.16f - 0.36f * a, u); z += u * 0.03f * sin(clock * 21f) }
            rig.turn(b, x, 0f, z) }
    }

    private fun walker() {
        val s2 = sin(cycle * 12.566f); val s1 = sin(cycle * 6.2832f); val mv = moving; val idle = sin(clock * 0.45f) * (1f - mv) * k.sway
        carry(-0.012f * height * 0.3f * mv + 0.006f * height * s2 * mv, 0.018f * s1 * mv + 0.010f * idle)
        rig.turn(hips, 0f, 0.025f * s1 * mv, -0.02f * s1 * mv); rig.turn(chest, 0.012f * s2 * mv, -0.03f * s1 * mv + 0.05f * lookY * (1 - mv), 0f)
        val nk = act(Act.NECK); val mn = act(Act.MANE); val c = act(Act.CALL)
        if (nk >= 0f) for (b in neck) rig.turn(b, 0.55f / neck.size * swell(nk, 0.35f, 0.4f), 0f)
        nod(); if (mn >= 0f) { val g = swell(mn, 0.12f, 0.25f) * sin(mn * 40f); for (b in neck) rig.turn(b, 0f, 0.10f * g, 0.16f * g); rig.turn(head, 0f, 0.08f * g, 0.24f * g) }
        if (c >= 0f) rig.turn(jaw, JAW_OPEN * swell(c, 0.15f, 0.3f) * (0.9f + 0.1f * sin(clock * 30f)))
        ears(if (trunk.isEmpty()) 0.25f else 0.8f); proboscis(); swish(if (trunk.isEmpty()) 0.30f else 0.22f)
    }
    private fun biped() {
        val s1 = sin(cycle * 6.2832f); val s2 = sin(cycle * 12.566f); val mv = moving; carry(-0.012f * height * mv + 0.010f * height * s2 * mv, 0.03f * s1 * mv); val c = act(Act.CALL)
        rig.turn(hips, 0f, 0.05f * s1 * mv); rig.turn(chest, 0.02f * sin(clock * 0.7f), -0.06f * s1 * mv); nod()
        val a = act(Act.ARMS); for ((b, s) in listOf(finL to 1f, finR to -1f)) if (b.isNotEmpty()) { val g = if (a >= 0f) swell(a, 0.1f, 0.2f) * sin(a * 30f) else 0.15f * sin(clock * 0.9f); rig.turn(b[0], -0.45f * g, 0f, s * 0.1f * g) }
        if (c >= 0f) rig.turn(jaw, JAW_OPEN * swell(c, 0.2f, 0.3f))
        val t = act(Act.TAIL); val g = if (t >= 0f) swell(t, 0.15f, 0.3f) else 0f; for ((j, b) in tail.withIndex()) rig.turn(b, 0.012f * sin(clock * 0.8f - j * 0.4f), (0.035f * sin(clock * 0.75f - j * 0.45f) - 0.04f * s1 * mv + 0.13f * g * sin(clock * 3.2f - j * 0.5f)))
    }
    private fun bird() {
        val s1 = sin(cycle * 6.2832f); val mv = moving; carry(0.01f * height * abs(s1) * mv, 0.13f * s1 * mv + 0.012f * sin(clock * 0.6f)); rig.turn(hips, 0f, 0.10f * s1 * mv)
        val c = act(Act.CALL); val n = act(Act.NECK); for (b in neck) rig.turn(b, (if (n >= 0f) 0.55f * swell(n, 0.3f, 0.35f) else 0f) / neck.size); nod(); if (c >= 0f) { for (b in neck) rig.turn(b, -0.25f * swell(c, 0.3f, 0.3f) / neck.size); rig.turn(jaw, 0.3f * swell(c, 0.2f, 0.3f) * (0.5f + 0.5f * sin(clock * 25f))) }
        val w = act(Act.WING); for ((b, s) in listOf(wingL to 1f, wingR to -1f)) if (b.isNotEmpty()) { val g = 0.10f + 0.07f * sin(clock * 0.8f) + 0.18f * mv + if (w >= 0f) swell(w, 0.1f, 0.2f) * (0.75f + 0.45f * sin(w * 44f)) else 0f; rig.turn(b[0], 0f, 0f, s * g); if (b.size > 1) rig.turn(b[1], 0f, 0f, s * g * 0.25f) }
        swish(0.1f)
    }
    private fun float(k1: Float, r: Float) { pos[1] = lifted + k1 * size * sin(clock * 0.5f); carry(0f, r * sin(clock * 0.37f)) }
    private fun fish() {
        val r = act(Act.ROLL); float(0.012f, 0.03f); if (r >= 0f) rig.turn(root, 0f, 0f, 0.55f * swell(r, 0.35f, 0.4f) * sin(r * 6.2832f))
        val t = act(Act.TAIL); val g = 1f + if (t >= 0f) 1.1f * swell(t, 0.15f, 0.3f) else 0f; val w = clock * 6.2832f * 0.42f * k.beat; val n = spine.size
        rig.turn(root, 0f, -0.35f * k.wave * sin(w + 0.5f)); for ((j, b) in spine.withIndex()) { val a = (j + 1f) / n; rig.turn(b, 0f, k.wave * a * a * 1.5f * g * sin(w - j * 0.62f)) }
        rig.turn(head, 0f, -0.25f * k.wave * sin(w + 1.1f) + 0.12f * lookY); val c = act(Act.CALL); rig.turn(jaw, if (c >= 0f) JAW_OPEN * 0.8f * swell(c, 0.3f, 0.4f) else 0f); fins(0.10f, 0.7f)
    }
    private fun fins(rest: Float, f: Float) { val a = act(Act.FIN); for ((b, s) in listOf(finL to 1f, finR to -1f)) if (b.isNotEmpty()) { val g = if (a >= 0f) swell(a, 0.15f, 0.25f) else 0f; val z = rest * sin(clock * f + s) + g * 0.55f * sin(a * 19f); rig.turn(b[0], 0.25f * g * cos(a * 19f), 0f, s * z); if (b.size > 1) rig.turn(b[1], 0f, 0f, s * z * 0.8f) } }
    private fun whale() {
        val r = act(Act.ROLL); float(0.010f, 0.025f); if (r >= 0f) rig.turn(root, 0f, 0f, 0.6f * swell(r, 0.35f, 0.4f))
        val t = act(Act.TAIL); val g = 1f + if (t >= 0f) 0.9f * swell(t, 0.2f, 0.3f) else 0f; val w = clock * 6.2832f * 0.14f * k.beat; val n = spine.size
        rig.turn(root, 0.25f * k.wave * sin(w + 0.6f)); for ((j, b) in spine.withIndex()) { val a = (j + 1f) / n; rig.turn(b, k.wave * a * 1.35f * g * sin(w - j * 0.55f)) }
        val c = act(Act.CALL); rig.turn(jaw, if (c >= 0f) 0.10f * swell(c, 0.3f, 0.4f) else 0f); rig.turn(head, 0.04f * sin(w), 0.10f * lookY); fins(0.09f, 0.45f)
    }
    private fun turtle() {
        float(0.03f, 0.05f); val a = act(Act.FIN); val w = clock * 6.2832f * 0.26f * k.beat * 1f; val g = 1f + if (a >= 0f) 0.55f * swell(a, 0.2f, 0.3f) else 0f; rig.turn(root, 0.05f * sin(w + 0.7f)); val r = act(Act.ROLL); if (r >= 0f) rig.turn(root, 0f, 0f, 0.5f * swell(r, 0.3f, 0.4f) * sin(r * 6.2832f))
        for ((b, s) in listOf(finL to 1f, finR to -1f)) for ((j, i) in b.withIndex()) { rig.turn(i, 0f, 0f, s * g * (if (j == 0) 0.42f else 0.30f) * sin(w - j * 0.7f)); rig.turn(i, 0.22f * g * cos(w - j * 0.5f), s * 0.10f * cos(w)) }
        rig.turn(paddL, 0f, 0.16f * sin(w * 0.5f), 0.10f * sin(w)); rig.turn(paddR, 0f, -0.16f * sin(w * 0.5f + 1f), -0.10f * sin(w)); nod(); swish(0.1f)
    }
    private fun flyer() {
        // il plane ; de temps en temps, quelques grands coups d'aile
        val w = act(Act.WING); val cyc = wrapped(clock / 9f); val own = if (cyc < 0.30f) swell(cyc / 0.30f, 0.2f, 0.25f) else 0f; val g = max(own, if (w >= 0f) swell(w, 0.12f, 0.2f) else 0f); val f = clock * 6.2832f * 1.15f * k.beat
        pos[1] = lifted + size * (0.02f * sin(clock * 0.6f) - 0.018f * g * sin(f)); carry(0f, 0.09f * sin(clock * 0.33f)); rig.turn(root, -0.05f * g + 0.02f * sin(clock * 0.6f)); val r = act(Act.ROLL); if (r >= 0f) rig.turn(root, 0f, 0f, 0.6f * swell(r, 0.3f, 0.4f) * sin(r * 6.2832f))
        for ((b, s) in listOf(wingL to 1f, wingR to -1f)) for ((j, i) in b.withIndex()) { val a = (if (j == 0) 0.52f else if (j == 1) 0.34f else 0.30f) * g * sin(f - j * 0.75f) + 0.02f * sin(clock * 1.3f + j + s) + (if (j == 0) 0.05f else 0.015f); rig.turn(i, 0f, 0f, s * a); if (j > 0) rig.turn(i, 0f, s * 0.10f * g * (0.5f - 0.5f * sin(f)), 0f) }
        nod(); val c = act(Act.CALL); if (c >= 0f) rig.turn(jaw, 0.35f * swell(c, 0.15f, 0.3f)); for (b in tail) rig.turn(b, 0.05f * sin(clock * 0.9f) + 0.08f * g, 0.04f * sin(clock * 0.7f), 0.12f * sin(clock * 0.33f + 0.5f))
    }

    /** Pour les essais : écart entre un pied et le sol, et si un pied posé a bougé. */
    internal fun planted(i: Int) = swing[i] < 0f
    internal fun footAt(i: Int, o: FloatArray) { for (j in 0..2) o[j] = foot[i * 3 + j] }
    internal val legCount get() = legs.size

    companion object {
        private val WALKS = setOf(Form.WALKER, Form.BIPED, Form.BIRD)
        const val EAR_SWING = 0.55f; const val JAW_OPEN = 0.42f
        private val SECONDS = FloatArray(Act.entries.size) { when (Act.entries[it]) { Act.CALL -> 3.2f; Act.EARS -> 3f; Act.TRUNK -> 4.5f; Act.TAIL -> 3f; Act.HEAD -> 1.8f; Act.LOOK -> 4.5f; Act.NECK -> 4.5f; Act.MANE -> 1.9f; Act.BELLY -> 3.4f; Act.WING -> 3.2f; Act.FIN -> 3.4f; Act.ROLL -> 5f; Act.BLINK -> 1.3f; Act.ARMS -> 2.6f; else -> 2f } }
        private val IDLE = Array(Form.entries.size) { when (Form.entries[it]) { Form.WALKER -> arrayOf(Act.EARS, Act.TAIL, Act.LOOK, Act.TRUNK, Act.STOMP, Act.HEAD); Form.BIPED -> arrayOf(Act.TAIL, Act.LOOK, Act.ARMS, Act.HEAD); Form.BIRD -> arrayOf(Act.WING, Act.LOOK, Act.NECK, Act.HEAD); Form.FISH -> arrayOf(Act.ROLL, Act.TAIL); Form.WHALE -> arrayOf(Act.FIN, Act.TAIL); Form.TURTLE -> arrayOf(Act.LOOK, Act.ROLL); Form.FLYER -> arrayOf(Act.LOOK, Act.ROLL) } }
    }
}
