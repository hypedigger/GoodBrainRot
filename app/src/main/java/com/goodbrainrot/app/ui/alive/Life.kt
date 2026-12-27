package com.goodbrainrot.app.ui.alive

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/**
 * Ce qui anime la marionnette : elle respire, cligne des yeux, se décolle, marche, saute, se retourne, fait signe. Aucune
 * animation n'est écrite d'avance pour un dessin donné : les jambes devinées portent, et le corps avance d'autant que le
 * pied posé recule sous lui (il ne glisse donc jamais) ; sans jambes, elle avance par petits bonds. Tout le reste — bras,
 * cornes, cheveux, queue — suit avec retard, comme du papier souple.
 *
 * Unités : la marionnette compte en points de la feuille ; ici aussi, y compris pour sa place [x], [z] sur la table.
 */
internal class Life(val puppet: Puppet, var eyes: List<Eye>, seed: Int = 7) {
    private val rnd = Random(seed); private val p = puppet; private val bones = p.bones.bones
    private val legs = p.legs; private val walks = legs.size >= 2

    /** De quel côté regarde un animal dessiné de profil : -1, 1, ou 0 s'il est de face. */
    val nose: Int = run {
        val profile = legs.size >= 3 && p.width > 1.05f * p.height; if (!profile || eyes.isEmpty()) return@run 0
        val e = (eyes.map { it.x }.average().toFloat() - (p.bones.left + p.bones.right) / 2) / p.width; if (abs(e) < 0.16f) 0 else sign(e).toInt()
    }

    // ---- où elle est
    var x = 0f; var z = 0f; var y = 0f; var yaw = 0f
    /** Hauteur au-dessus de la table pendant un saut. */
    private var air = 0f; private var vy = 0f; private var flying = false
    private var squash = 1f; private var squashV = 0f
    private var clock = 0f
    /** Vers où elle avance, le long de son papier : -1 à gauche, 1 à droite, 0 arrêtée. */
    var heading = 0f
    private var go = 0f; private var phase = 0f; private var vx = 0f; private var ax = 0f; private var ay = 0f
    private var yawTo = 0f
    private var tipX = FloatArray(legs.size); private var tipWas = false
    /** 0 collée à la feuille, 1 debout. */
    var up = 0f; private set
    private var rising = false; private var tug = 0f; private var tugging = false; private var wave = 0f; private var waving = false
    val standing get() = up >= 1f
    val airborne get() = flying
    /** Pendant une course, la hauteur du saut vient des règles du jeu (points de la feuille) ; NaN : elle saute d'elle-même. */
    var ride = Float.NaN
    /** Cadence des pas : 1 la sienne ; [stride], l'allure moyenne qu'elle lui donne, en points par seconde. */
    var pace = 1f; var stride = 0f; private set

    // ---- yeux
    /** Ouverture (1 grands ouverts, 0 fermés), regard (-1..1 dans les deux sens, vers la droite et vers le haut). */
    var open = 1f; private set
    var gazeX = 0f; private set
    var gazeY = 0f; private set
    private var blinkIn = 1.2f; private var blink = 1f; private var toX = 0f; private var toY = 0f; private var gazeIn = 0.5f
    private var look: FloatArray? = null
    /** Les yeux restent fermés tant qu'elle n'est qu'un dessin collé... sauf ceux de l'enfant, déjà ouverts. */
    var asleep = false

    private val spring = FloatArray(p.free.size); private val springV = FloatArray(p.free.size); private val off = FloatArray(p.free.size) { rnd.nextFloat() * 6.28f }
    private val legLen = legs.map { it.len }.average().toFloat().let { if (it.isNaN()) 1f else it }
    /** Le bras qui fait signe : le plus long, sinon ce qui dépasse le plus. */
    private val hand = p.free.indices.filter { p.free[it].role == Role.ARM }.maxByOrNull { p.free[it].len + 0.6f * (p.free[it].tipY - p.free[it].rootY) } ?: p.free.indices.maxByOrNull { p.free[it].len } ?: -1

    fun tug() { tugging = true }
    fun rise() { rising = true; tugging = false }
    fun jump(k: Float = 1f) { if (!flying && standing && crouch <= 0f) { crouch = 0.24f; power = k } }
    private var crouch = 0f; private var power = 1f
    /** Se retourne : on voit le dos du papier, puis de nouveau sa face si on le redemande. */
    fun turnAround() { yawTo += PI.toFloat(); if (!flying) { vy = 330f; flying = true } }
    fun face(a: Float) { yawTo = a }
    fun wave(on: Boolean) { waving = on }
    fun lookAt(gx: Float, gy: Float) { look = floatArrayOf(gx, gy) }
    fun lookFree() { look = null }
    /** Elle vient de se cogner : elle vacille un instant. */
    fun daze() { dizzy = 1f; squashV = -3.4f; blink = 0f }
    private var dizzy = 0f
    /** Debout tout de suite, tranquille, tournée vers nous. */
    fun settle() { up = 1f; rising = false; tugging = false; tug = 0f; air = 0f; vy = 0f; flying = false; crouch = 0f; yaw = 0f; yawTo = 0f; dizzy = 0f; stride = 0f }

    fun step(dt: Float) {
        clock += dt; val h = p.height
        // ---- se décoller
        tug += ((if (tugging) 1f else 0f) - tug) * (1f - exp(-dt * 5f))
        if (rising && up < 1f) { up = min(1f, up + dt / (if (up < 0.62f) 1.5f else 1.0f)); if (up >= 1f) { squashV = 3.2f; vy = 420f; flying = true } }
        // ---- marcher
        go += ((if (standing && (!flying || !ride.isNaN()) && crouch <= 0f) abs(heading) else 0f) - go) * (1f - exp(-dt * 7f)); if (go < 0.01f) go = 0f
        val dir = if (heading != 0f) sign(heading) else lastDir; lastDir = dir
        val reachA = (0.40f + 0.16f * exp(-legLen / (0.3f * h))) * if (legs.size >= 3) 0.82f else 1f
        val cadence = 7.2f * (1f + 0.5f * exp(-legLen / (0.22f * h)))
        if (go > 0f) phase += dt * cadence * pace * (0.55f + 0.45f * go)
        p.rest(); p.rise = up
        val breath = sin(clock * 2.3f)
        // ---- élan, étirement, atterrissage
        val a = (1f - squash) * 260f - squashV * 13f; squashV += a * dt; squash += squashV * dt; squash = squash.coerceIn(0.80f, 1.22f)
        if (crouch > 0f) { crouch -= dt; squashV -= 52f * dt; if (crouch <= 0f) { vy = 1150f * power; flying = true; squashV = 3.4f } }
        val was = vy
        if (flying) { vy -= G * dt; air += vy * dt; if (air <= 0f && vy < 0f) { air = 0f; flying = false; squashV = -min(4.2f, -vy / 330f); vy = 0f } }
        if (!ride.isNaN()) { val up = (ride - air) / max(dt, 1e-3f); val fly = ride > 0f; if (fly && !flying) squashV = 2.6f; if (!fly && flying) squashV = -min(3.4f, abs(vy) / 420f); vy = up; air = ride; flying = fly }
        ay = (vy - was) / max(dt, 1e-3f)
        val sq = squash * (1f + 0.012f * breath * up)
        p.tall = sq; p.wide = 1f / kotlin.math.sqrt(sq); p.plump = 7f + 2.2f * breath
        var hop = 0f; var step = 0f
        if (walks) {
            for ((i, l) in legs.withIndex()) {
                val f = phase + if (legs.size == 2) i * PI.toFloat() else i * PI.toFloat() + (i / 2) * 0.5f
                // (d'un pas égal : le pied posé recule à vitesse presque constante)
                val swing = 0.72f * kotlin.math.asin(0.97f * sin(f)); val lift = max(0f, cos(f)); val k = go * dir
                p.turn[l.bone] = k * reachA * swing + k * 0.22f * lift
                for (b in 1 until l.count) p.turn[l.bone + b] = -k * 0.42f * lift / (l.count - 1)
                for (b in 0 until l.count) p.reach[l.bone + b] = 1f - go * 0.13f * lift
            }
            p.lean = go * (0.045f * sin(phase + 0.6f) - 0.035f * dir)
        } else if (go > 0f) {
            // sans jambes : on se ramasse, on bondit, on retombe
            val u = (phase / 4.2f) % 1f; val f = ((u - 0.30f) / 0.52f).coerceIn(0f, 1f); hop = 4f * f * (1f - f) * 0.13f * h * go
            val c = if (u < 0.30f) sin(u / 0.30f * PI.toFloat()) else if (u > 0.82f) 0.7f * sin((u - 0.82f) / 0.18f * PI.toFloat()) else -0.5f * sin(f * PI.toFloat())
            p.tall *= 1f - 0.13f * go * c; p.wide *= 1f + 0.10f * go * c; p.lean = go * dir * (-0.10f * cos(f * PI.toFloat()) * (if (f > 0f && f < 1f) 1f else 0f) - 0.03f)
            if (f > 0f && f < 1f) step = dir * go * 0.30f * h * dt * cadence * pace / 4.2f / 0.52f
        }
        if (dizzy > 0f) { dizzy = max(0f, dizzy - dt * 1.1f); p.lean += 0.24f * dizzy * sin(clock * 19f) }
        // ---- ce qui suit : bras, cornes, cheveux, queue
        for ((i, l) in p.free.withIndex()) {
            val dx = l.tipX - l.rootX; val dy = l.tipY - l.rootY; val d = max(1f, kotlin.math.hypot(dx, dy)); val slim = (l.len / (2.2f * l.thick)).coerceIn(0.25f, 1f)
            var to = slim * 0.055f * sin(clock * 1.7f + off[i]) + slim * tug * 0.10f * sin(clock * 9f + off[i])
            when (l.role) {
                Role.ARM -> to += go * dir * 0.26f * slim * sin(phase + if (dx > 0f) 0f else PI.toFloat()) + (if (flying) 0.42f * slim * sign(dx) * (if (vy > 0f) -0.6f else 1f) else 0f)
                Role.TAIL -> to += 0.16f * sin(clock * 3.1f) + go * 0.14f * sin(phase * 2f)
                else -> to += go * 0.05f * sin(phase * 2f + off[i])
            }
            if (waving && i == hand) { val s = sign(if (abs(dx) < 1f) 1f else dx); to += s * ((1.15f - kotlin.math.atan2(dy, abs(dx))).coerceIn(-0.2f, 1.1f) + 0.34f * sin(clock * 10f)) }
            // l'inertie : ce que l'élan du corps leur fait faire
            val push = (dx * -(ay.coerceIn(-9000f, 9000f)) - dy * -ax) / d * 0.0052f * slim
            val stiff = 70f; springV[i] += ((to - spring[i]) * stiff - springV[i] * 8.5f + push * (if (up >= 1f) 1f else 0f)) * dt; spring[i] = (spring[i] + springV[i] * dt).coerceIn(-1.5f, 1.5f)
            val n = l.count; var sum = 0f; for (b in 0 until n) sum += 1f + 0.35f * b
            for (b in 0 until n) p.turn[l.bone + b] += spring[i] * (1f + 0.35f * b) / sum
            // collée, elle tire d'abord ses bouts hors de la feuille ; debout, un rien de courbe, comme un papier qui a été roulé
            val peel = tug * (0.55f + 0.25f * sin(clock * 6f + off[i])) * (1f - up) + 0.10f * up * slim
            for (b in 0 until n) p.fold[l.bone + b] += peel * (1f + b) / n * slim
        }
        if (up < 1f) for (l in legs) { val k = max(0f, sin(PI.toFloat() * min(1f, up / 0.9f))); for (b in 0 until l.count) p.fold[l.bone + b] += 0.04f * k * (1f + sin(clock * 8f + l.tipX)) }
        // ---- le regard et les paupières
        blinkIn -= dt; if (blinkIn < 0f) { blink = 0f; blinkIn = if (rnd.nextFloat() < 0.22f) 0.28f else 1.7f + rnd.nextFloat() * 2.8f }
        blink = min(1f, blink + dt / 0.20f); val lid = if (blink < 1f) abs(blink * 2f - 1f) else 1f; val want = if (asleep) 0f else lid; open += (want - open) * (1f - exp(-dt * if (asleep) 6f else 60f))
        gazeIn -= dt; if (gazeIn < 0f) { gazeIn = 0.7f + rnd.nextFloat() * 1.7f; toX = (rnd.nextFloat() * 2f - 1f) * 0.7f; toY = (rnd.nextFloat() * 2f - 1f) * 0.45f }
        val l = look; val gx = l?.get(0) ?: if (go > 0.3f) dir * 0.75f else toX; val gy = l?.get(1) ?: toY; val s = 1f - exp(-dt * 16f); gazeX += (gx - gazeX) * s; gazeY += (gy - gazeY) * s
        // ---- la pose, puis le sol : le point le plus bas touche la table, le pied posé ne bouge pas
        p.deform()
        var move = step
        if (walks) {
            var low = 1e9f; for (i in legs.indices) { p.tip(legs[i], t3); nowX[i] = t3[0]; nowY[i] = t3[1]; low = min(low, t3[1]) }
            if (tipWas && go > 0f && !flying) { var sw = 0f; var m = 0f; for (i in legs.indices) { val w = exp(-(nowY[i] - low) / (0.012f * h)); sw += w; m -= w * (nowX[i] - tipX[i]) }; move = m / sw; if (move * dir < 0f) move *= 0.25f }
            for (i in legs.indices) tipX[i] = nowX[i]; tipWas = true
        }
        val v = move / max(dt, 1e-3f); ax += ((v - vx) / max(dt, 1e-3f) - ax) * 0.25f; ax = ax.coerceIn(-6000f, 6000f); vx = v; if (!flying) stride += (abs(v) - stride) * min(1f, dt * 2.5f)
        // l'angle rattrape doucement celui qu'on lui demande
        yaw += (yawTo - yaw) * (1f - exp(-dt * 7.5f))
        x += move * cos(yaw); z -= move * sin(yaw)
        y = air + hop - p.lowest
    }
    private var lastDir = 1f; private val t3 = FloatArray(3); private val nowX = FloatArray(legs.size); private val nowY = FloatArray(legs.size)

    private companion object { const val G = 3600f }
}
