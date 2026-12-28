package com.goodbrainrot.app.ui.run

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// ===========================================================================
// La course — les règles : où est le héros, ce qu'il touche, ce qu'il gagne. Du calcul pur, à pas fixe (1/90 s), sans image ni son.
// ===========================================================================
internal enum class Cue { JUMP, SLIDE, LANE, TURN, LAND, NUGGET, HIT, FALL, NEAR, CAUGHT, MULT, STEP, POWER, CLANG, SMASH, RIDE, OFF, HOME, LICK, GULP, ROAR, GROWL }

internal class RunSim(val seed: Int, val mode: RunMode, show: Boolean = false) {
    val course = RunCourse(seed, mode, show).also { it.grow(170f) }; val path = RunPath(course)
    /** Distance courue, écart à la ligne, hauteur ; tout en mètres. */
    var s = 0f; private set
    var side = 0f; private set
    var y = 0f; private set
    var lane = 0; private set
    var speed = 0f; private set
    var time = 0f; private set
    private var air = -1f; private var airLen = RunCourse.AIR; private var airTop = RunCourse.JUMP; private var slide = 0f; private var hurt = 0f; private var wantJump = 0f; private var wantSlide = 0f; private var own = 0f; private var strikeAt = -99f; private var chain = 0
    /** Où en est le saut : 1 en montant, -1 en retombant. */
    val rise get() = if (air < 0f) 0f else 1f - 2f * air / airLen
    val jumping get() = air >= 0f; val sliding get() = slide > 0f; val stumbling get() = hurt > 0f
    var score = 0f; private set
    var coins = 0; private set
    var mult = 1; private set
    /** À quel point le dinosaure est sur ses talons (0 à 1). */
    var heels = 0f; private set
    var caught = false; private set
    /** Les plus petits sont arrivés : la partie finit aussi, par la même grande léchouille. */
    var home = false; private set
    val over get() = caught || home
    /** Le pouvoir du moment, et ce qu'il en reste (1 à 0). */
    var power: Power? = null; private set
    private var left = 0f; private var rideTo = 0f; private var safe = 0f
    val share get() = power?.let { (left / it.secs).coerceIn(0f, 1f) } ?: 0f
    val riding get() = power == Power.RIDE
    /** Combien de blocs et de barrières le dinosaure a mis en miettes. */
    var smashed = 0; private set
    var running = false
    /** Joue tout seul : la démonstration, et les essais. */
    var pilot = false
    val cues = ArrayDeque<Cue>()
    private var acc = 0f

    // ------------------------------------------------------------------ gestes
    /** Le prochain virage à portée de geste. */
    fun turnNear(): Piece? { val v = max(speed, mode.v0); for (p in course.pieces) if (p.place == Place.TURN && p.taken == 0 && s > p.at - v * 1.15f && s < p.at + 3.5f) return p; return null }
    fun steer(d: Int) {
        if (over) return; val t = turnNear()
        if (t != null && !auto(t)) { if ((t.bend > 0f) == (d > 0)) { t.taken = 1; cues += Cue.TURN; score += 25 * mult; return } }
        if (!pilot) own = OWN; val l = (lane + d).coerceIn(-1, 1); if (l != lane) { lane = l; cues += Cue.LANE }
    }
    /** Un geste fait un peu trop tôt n'est pas perdu : il attend la fin du saut ou du faux pas. */
    fun jump() { if (!over) { wantJump = PATIENCE; wantSlide = 0f } }
    fun slide() { if (!over) { wantSlide = PATIENCE; wantJump = 0f } }
    private fun auto(p: Piece) = mode.auto || p.at < mode.autoTurn

    // ------------------------------------------------------------------ le temps
    fun update(dt: Float) { acc = min(acc + dt, 0.12f); while (acc >= H) { acc -= H; step() } }
    /** Le reste du pas en cours, pour un mouvement sans à-coups. */
    val ahead get() = if (running && !over) acc * speed else 0f
    /** Le geste à faire tout de suite : 0 rien, 1 en haut, 2 en bas, 3 à gauche, 4 à droite. */
    fun hint(): Int { if (!running || over || riding) return 0; val v = max(speed, 1f); turnNear()?.let { if (!auto(it) && s > it.at - v) return if (it.bend > 0f) 4 else 3 }; val k = course.ranks.firstOrNull { !it.passed && it.end > s } ?: return 0; if ((k.at - s) / v > 1.25f || jumping || sliding) return 0
        return when (k.lanes[lane + 1]) { Bar.LOW -> 1; Bar.HIGH -> 2; Bar.FULL -> { val to = (0..2).filter { k.lanes[it] != Bar.FULL }.minBy { abs(it - 1 - lane) } - 1; if (to < lane) 3 else 4 }; else -> 0 } }

    private fun step() {
        time += H; if (!running || over) { speed -= speed * min(1f, H * 5f); return }
        val aim = mode.speed(s) * (if (riding) 1.18f else 1f) * (if (hurt > 0f) 0.55f else 1f); speed += (aim - speed) * min(1f, H * (if (hurt > 0f) 9f else 2.6f)); s += speed * H; score += speed * H * mult
        if (course.end < s + 170f) { course.grow(s + 170f); path.extend(); course.forget(s) }
        hurt = max(0f, hurt - H); slide = max(0f, slide - H); wantJump = max(0f, wantJump - H); if (air < 0f) wantSlide = max(0f, wantSlide - H); own = max(0f, own - H); heels += ((if (time - strikeAt < MEMORY) 1f else 0f) - heels) * H * 1.2f
        safe = max(0f, safe - H); power?.let { left -= H; if (left <= 0f || (it == Power.RIDE && s > rideTo)) drop() }; if (mode.goal > 0f && s > mode.goal && !riding && !pilot) { home = true; cues += Cue.HOME; return }
        if (mode.auto || pilot) guide()
        // le corps
        val to = lane * RunCourse.LANE; val d = to - side; val m = H * (6.4f + 0.35f * speed); side += d.coerceIn(-m, m)
        if (riding) { wantJump = 0f; wantSlide = 0f }; if (wantJump > 0f && air < 0f && hurt < 0.3f) { air = 0f; wantJump = 0f; slide = 0f; cues += Cue.JUMP }
        if (wantSlide > 0f) { if (air >= 0f) air = min(airLen, air + H * 3f) else { if (slide <= 0f) cues += Cue.SLIDE; slide = RunCourse.SLIDE; wantSlide = 0f } }
        if (air >= 0f) { air += H; if (air >= airLen) { air = -1f; cues += Cue.LAND } }; y = if (air < 0f) 0f else { val u = air / airLen; airTop * 4f * u * (1f - u) }
        // les virages
        for (p in course.pieces) if (p.place == Place.TURN && p.taken == 0) { if (auto(p) && s > p.at) p.taken = 2 else if (s > p.at + 3.5f) { p.taken = -1; strike() } }
        meet(); pick()
    }
    private fun laneNow() = Math.round(side / RunCourse.LANE).coerceIn(-1, 1) + 1
    private fun meet() {
        for (k in course.ranks) {
            if (k.passed || k.at > s) continue
            if (riding || safe > 0f) { if (s < k.end) continue; k.passed = true; if (riding && k.gap == 0f) { k.hit = time; smashed++; score += 40 * mult; cues += Cue.SMASH }; continue }
            val what = k.lanes[laneNow()]
            if (k.gap > 0f) { if (y < 0.05f && s < k.end - 0.35f) { if (s < k.at + speed * 0.10f) continue; k.passed = true; if (shield()) { s = max(s, k.end + 0.2f); continue }; k.hit = time; cues += Cue.FALL; strike(); s = max(s, k.end + 0.2f); continue }; if (s < k.end - 0.35f) continue }
            else { val ok = when (what) { Bar.LOW -> y > 0.38f; Bar.HIGH -> slide > 0f && y < 0.3f; Bar.FULL -> false; else -> true }; if (!ok) { k.passed = true; if (shield()) { k.hit = time; continue }; k.hit = time; strike(); continue } }
            k.passed = true; chain++; score += 15 * mult; val was = mult; mult = (1 + chain / 6).coerceAtMost(5); if (mult > was) cues += Cue.MULT
        }
    }
    /** Le casque prend le choc à la place du héros. */
    private fun shield(): Boolean { if (power != Power.HELMET) return false; power = null; safe = 0.5f; cues += Cue.CLANG; return true }
    /** La fin d'un pouvoir ; en descendant du dinosaure, le héros retombe en sautant, et rien ne l'arrête un instant. */
    private fun drop() { if (riding) { safe = 1.1f; air = 0f; slide = 0f; cues += Cue.OFF }; power = null }
    private fun take(g: Gift) { if (riding) drop(); g.got = time; power = g.power; left = g.power.secs; score += 50 * mult; cues += Cue.POWER; if (g.power == Power.RIDE) { rideTo = course.clear(s) - speed * 0.9f; slide = 0f; air = -1f; cues += Cue.RIDE } }
    private fun strike() { chain = 0; mult = 1; hurt = 0.75f; slide = 0f; air = -1f; val twice = mode.lives > 0 && heels > 0.05f && time - strikeAt < MEMORY; strikeAt = time; if (twice && !pilot) { caught = true; cues += Cue.CAUGHT } else cues += Cue.HIT }
    private fun pick() { val wide = riding || power == Power.MAGNET; val worth = if (power == Power.GOLD) 2 else 1
        for (n in course.nuggets) if (n.got < 0f && abs(n.at - s) < 0.75f && (wide || (abs(n.lane * RunCourse.LANE - side) < 0.72f && abs(n.y - y - 0.45f) < 0.85f))) { n.got = time; coins += worth; score += 10 * mult * worth; cues += Cue.NUGGET }
        for (g in course.gifts) if (g.got < 0f && abs(g.at - s) < 0.8f && abs(g.lane * RunCourse.LANE - side) < 0.95f && !riding) { take(g); break } }

    /** Le guide : fait le bon geste au bon moment (les tout-petits, la démonstration). */
    private fun guide() {
        val v = max(speed, 1f); turnNear()?.let { if (!auto(it) && s > it.at - v * 0.45f) steer(if (it.bend > 0f) 1 else -1) }
        if (riding) return; val k = course.ranks.firstOrNull { !it.passed && it.end > s - 0.2f } ?: return; val eta = (k.at - s) / v
        if (eta < 1.1f && k.lanes[lane + 1] == Bar.FULL) { val to = (0..2).filter { k.lanes[it] != Bar.FULL }.minBy { abs(it - 1 - lane) } - 1; val l = lane + (if (to > lane) 1 else -1); if (l != lane) { lane = l; cues += Cue.LANE } }
        val what = k.lanes[lane + 1]; if (what == Bar.LOW && air < 0f && (if (k.gap > 0f) max(0.06f, (airLen - k.gap / v) * 0.45f) else airLen * 0.5f) > eta && eta > -0.02f) jump(); if (what == Bar.HIGH && slide <= 0f && eta < 0.24f && eta > -0.02f) slide()
        // les pépites, quand rien ne presse, et jamais contre l'enfant qui vient de choisir sa voie
        if (own > 0f) return
        if (eta > 0.5f) course.gifts.firstOrNull { it.got < 0f && it.at > s && it.at < s + v * 0.9f && it.at < k.at }?.let { val l = Math.round(it.lane); if (l != lane) { lane += if (l > lane) 1 else -1; cues += Cue.LANE }; return }
        if (eta > 1.3f) course.nuggets.firstOrNull { it.got < 0f && it.at > s + 1f && it.at < s + v * 0.8f }?.let { val l = Math.round(it.lane); if (l != lane) { lane += if (l > lane) 1 else -1; cues += Cue.LANE } }
    }
    companion object { const val H = 1f / 90f; const val MEMORY = 10f; const val PATIENCE = 0.34f; const val OWN = 2.5f }
}
