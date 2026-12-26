package com.goodbrainrot.app.ui.dino

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Ce qu'on peut lui demander, un bouton chacun. */
internal enum class Act { BALL, ROLL, DIG, TAIL, BEG, SCRATCH, YARN, BOX, LASER, BATH, SLIDE, DANCE, PEBBLE, ROAR, FLY, PUFF, SLIP, WAVE, HUG }

/** Les tours de chacun. Les dinosaures et le dragon jouent comme un chiot ou un chat : ce sont ces gestes-là qu'on reconnaît. */
internal val Species.acts: List<Act> get() = when (this) {
    Species.TRI -> listOf(Act.BALL, Act.ROLL, Act.DIG, Act.BEG)
    Species.DIP -> listOf(Act.BALL, Act.TAIL, Act.BATH, Act.BEG)
    Species.PUP -> listOf(Act.BALL, Act.ROLL, Act.DIG, Act.TAIL)
    Species.CAT -> listOf(Act.YARN, Act.LASER, Act.BOX, Act.SCRATCH)
    Species.PEN -> listOf(Act.SLIDE, Act.BATH, Act.DANCE, Act.PEBBLE)
    Species.TIG -> listOf(Act.ROLL, Act.BATH, Act.ROAR, Act.YARN)
    Species.DRA -> listOf(Act.FLY, Act.PUFF, Act.BALL, Act.ROLL)
    Species.BAN -> listOf(Act.DANCE, Act.SLIP, Act.WAVE, Act.HUG)
}

/** Un objet qui sert à un tour : le tas de feuilles, le carton où se cacher, le baquet, le point rouge. */
internal enum class Thing { LEAVES, BOX, TUB, DOT }

/**
 * Les nouveaux tours. Chacun est une petite scène : une envie, le geste, une surprise, et il est content. On ne perd jamais, rien
 * n'est compté ; un ordre donné en route est suivi dès qu'il a les pattes au sol.
 */
internal class FriendActs(mind: DinoMind, rnd: Random) : CompanionPlay(mind, rnd) {
    private var act: Act? = null; private var wanted: Act? = null
    /** L'objet du tour : lequel, où, tourné comment ; [show] : 0 rangé, 1 sorti ; [left] : ce qu'il reste du tas ; [stir] : il remue 0..1. */
    var thing: Thing? = null; private set
    var thingX = 0f; private set; var thingZ = 0f; private set; var thingYaw = 0f; private set; var show = 0f; private set; var left = 1f; private set; var stir = 0f; private set
    /** Une feuille sur le nez ; de la mousse sur la tête 0..1. */
    var leafy = false; private set
    var foam = 0f; private set
    private var beat = 0; private var spun = 0f; private var dotX = 0f; private var dotZ = 0f

    /** Le prochain [start] jouera ce tour. */
    fun want(a: Act) { wanted = a }
    val doing get() = act
    override fun start() { act = wanted; wanted = null; super.start(); beat = 0; spun = 0f; leafy = false; foam = 0f; left = 1f; stir = 0f; if (act != null) { show = 0f; thing = null }; if (act == Act.ROLL && kind != Species.TIG) next(3) }

    override fun update(dt: Float): Float {
        val a = act ?: return super.update(dt); t += dt; stir = max(0f, stir - dt * 1.8f)
        return when (a) {
            Act.BALL -> fetch(false); Act.PEBBLE -> fetch(true); Act.YARN -> pounce(dt); Act.ROLL -> roll(dt); Act.SLIDE -> slide(dt)
            Act.DIG -> dig(); Act.TAIL -> chase(dt); Act.BEG -> beg(); Act.SCRATCH -> scratch(); Act.BOX -> hide(); Act.LASER -> laser(dt); Act.BATH -> bath(dt)
            Act.DANCE -> if (b.plan.rig.arms) jig() else waddle(); Act.ROAR -> roar(); Act.FLY -> fly(dt); Act.PUFF -> puff(); Act.SLIP -> slip(); Act.WAVE -> wave(); Act.HUG -> hug()
        }
    }
    override fun toy(dt: Float, playing: Boolean) {
        super.toy(dt, playing); if (thing == null) return
        if (playing && act != null) show = min(1f, show + dt * 3.2f) else { show = max(0f, show - dt * 2.6f); leafy = false; foam = 0f; if (show <= 0f) thing = null }
    }

    private fun bring(k: Thing) { thing = k; thingX = bx; thingZ = bz; thingYaw = mind.toChild(bx, bz); show = 0f }
    private fun away() = sqrt((thingX - b.x) * (thingX - b.x) + (thingZ - b.z) * (thingZ - b.z))
    private fun to() = atan2(thingX - b.x, thingZ - b.z) / RAD
    private fun regard(h: Float) { b.lookX = thingX; b.lookY = h; b.lookZ = thingZ }
    private fun facing() = mind.toChild(b.x, b.z)
    /** Il se tourne vers l'enfant ; vrai quand c'est fait. */
    private fun turned(): Boolean { b.wantYaw = facing(); b.turnMax = 200f; return abs(wrap(b.wantYaw - b.yaw)) < 12f && t > 0.3f || t > 2.2f }
    private val long get() = b.plan.rig.reach / 0.93f

    // ------------------------------------------------------------------------------------------ creuser dans un tas de feuilles
    private fun dig(): Float {
        when (step) {
            0 -> { if (thing == null) { around(1.45f * long, 0.2f); bring(Thing.LEAVES); mind.cue(Cue.LEAVES) }; regard(0.25f); b.wantYaw = to(); b.bow = 14f * smooth(0.2f, 0.5f, t); b.jaw = 0.4f; if (t > 0.8f) next() }
            1 -> { regard(0.2f); b.dash = 1.6f; val stop = 0.86f * long; val d = mind.head(thingX, thingZ, 1.1f, stop); b.jaw = 0.3f; if (d < stop + 0.07f && t > 0.2f || t > 5f) next() }
            2 -> { // les deux pattes de devant à tour de rôle, les feuilles volent derrière lui
                regard(0.1f); b.wantYaw = to(); val k = smooth(0f, 0.25f, t) * (1f - smooth(2.5f, 2.8f, t)); b.bow = 13f * k; b.nod = (16f + 5f * sin(t * 20f)) * k; b.lean = 5f * sin(t * 10f) * k; b.crouch = 0.35f * k; b.jaw = 0.25f; b.happy = 1f
                for (i in 0..1) { val u = frac(t * 3.2f + i * 0.5f); b.lift(i, k, 0.01f, 0.095f + 0.13f * sin(PI.toFloat() * u), 0.15f - 0.27f * smooth(0.35f, 1f, u) + 0.05f * u, 40f * u) }
                val n = (t * 3.2f * 2f).toInt(); if (n > beat && k > 0.5f) { beat = n; stir = 1f; mind.cue(Cue.DIG) }; left = 1f - 0.45f * min(1f, t / 2.6f); if (t > 2.8f) next()
            }
            3 -> { // le nez dedans, jusqu'aux yeux
                regard(0.05f); val k = bump(t, 1.2f); b.bow = 20f * k; b.nod = 34f * k; b.crouch = 0.5f * k; if (t > 0.35f) once(Cue.SNIFF); stir = max(stir, 0.6f * k); if (t > 0.95f) leafy = true; if (t > 1.2f) next() }
            4 -> { // il ressort, une feuille sur le nez : il louche dessus
                val p = b.snout; b.lookX = p[0] + sin(b.yaw * RAD) * 0.25f; b.lookY = p[1] + 0.1f; b.lookZ = p[2] + cos(b.yaw * RAD) * 0.25f; b.wantYaw = facing(); b.turnMax = 160f; b.nod = -8f; b.tilt = 16f * sin(t * 4.2f); if (t > 0.9f) once(Cue.HAPPY); if (t > 1.7f) next() }
            5 -> { b.shake = bump(t, 1f); once(Cue.SHAKE); if (leafy && t > 0.4f) { leafy = false; mind.cue(Cue.DIG) }; if (t > 1.1f) return -1f }
        }
        return if (step == 4) 0.3f else 0.85f
    }

    // ------------------------------------------------------------------------------------------------ courir après sa queue
    private fun chase(dt: Float): Float {
        val s = side; val back = (b.yaw + s * 140f) * RAD
        when (step) {
            0 -> { b.lookX = b.x + sin(back) * 1.2f; b.lookY = 0.35f; b.lookZ = b.z + cos(back) * 1.2f; b.tilt = -s * 14f * smooth(0.1f, 0.5f, t); b.coil = s * 12f; if (t > 0.9f) next() }
            1 -> { // il tourne, tourne : la queue file toujours devant son nez
                b.lookX = b.x + sin(back); b.lookY = 0.3f; b.lookZ = b.z + cos(back); b.turnMax = 330f * smooth(0f, 0.6f, t) + 40f; b.wantYaw = wrap(b.yaw + s * 150f); b.wantSpeed = 1.5f; b.coil = s * 26f; b.lean = -s * 7f; b.jaw = 0.55f; b.nod = 8f; spun += abs(b.turn) * dt
                if (t > 0.5f) once(Cue.HAPPY); if (spun > 1050f || t > 5.5f) { b.wantYaw = b.yaw; next() } }
            2 -> { // tout étourdi, il s'assied, la tête fait encore un tour
                b.wantYaw = b.yaw; b.sit = smooth(0.1f, 0.6f, t) * (1f - smooth(2.0f, 2.4f, t)); val k = 1f - smooth(0.6f, 2f, t); b.tilt = 20f * sin(t * 6.5f) * k; b.nod = 12f * cos(t * 6.5f) * k; b.squint = 0.5f * k; b.jaw = 0.35f; if (t > 1.7f) once(Cue.CRY); if (t > 2.5f) next() }
            3 -> if (turned()) return -1f
        }
        return if (step == 0) 0.4f else 0.9f
    }

    // --------------------------------------------------------------------------------------------------------- faire le beau
    private fun beg(): Float {
        when (step) {
            0 -> if (turned()) next()
            1 -> { val k = smooth(0.35f, 0.9f, t) * (1f - smooth(3.0f, 3.5f, t)); b.sit = smooth(0f, 0.4f, t) * (1f - smooth(3.3f, 3.8f, t)); b.rear = k * (if (kind == Species.DIP) 0.75f else 1f); b.lean = 4f * sin(t * 3.4f) * k; b.tilt = 9f * sin(t * 1.9f) * k; b.jaw = 0.45f * k; b.nod = 14f * k
                // les pattes de devant demandent : encore, encore
                val u = smooth(1.0f, 1.3f, t) * (1f - smooth(2.7f, 3f, t)); if (u > 0f) for (i in 0..1) b.lift(i, k, -0.02f, 0.17f + 0.045f * u * sin(t * 13f), 0.09f, 58f + 14f * u * sin(t * 13f))
                if (t > 1.0f) once(Cue.CRY); if (t > 3.9f) next() }
            2 -> { val u = min(1f, t / 0.4f); b.hop = 0.07f * sin(PI.toFloat() * u); once(Cue.HOP); if (t > 0.6f) return -1f }
        }
        return 0.85f
    }

    // ----------------------------------------------------------------------------------------- se gratter, puis se débarbouiller
    private fun scratch(): Float {
        when (step) {
            0 -> { b.sit = smooth(0f, 0.5f, t); if (turned() && t > 0.6f) next() }
            1, 2 -> { val s = if (step == 1) side else -side; val k = bump(t, 1.9f); b.sit = 1f; b.tilt = -s * 30f * k; b.lean = -s * 5f * k; b.nod = 22f * k; b.squint = 0.95f * k; b.earBack = 0.5f * k
                b.lift(if (s > 0f) 2 else 3, k, 0.05f, 0.44f + 0.045f * sin(t * 52f), 0.17f + 0.03f * sin(t * 52f), 34f + 16f * sin(t * 52f))
                val n = ((t - 0.35f) * 3.2f).toInt() + 1; if (t in 0.35f..1.5f && n > beat) { beat = n; mind.cue(Cue.SCRATCH) }; if (t > 1.95f) { beat = 0; next() } }
            3 -> { // une patte léchée, passée derrière l'oreille
                val k = bump(t, 2.6f); val s = if (side > 0f) 0 else 1; val lick = t < 1.3f; b.sit = 1f; b.squint = 0.9f * k; b.nod = (if (lick) 26f + 7f * sin(t * 11f) else 18f) * k; b.tilt = (if (lick) 0f else (if (s == 0) -20f else 20f)) * k; b.jaw = if (lick) 0.18f * k else 0f
                b.lift(s, k, -0.06f, if (lick) 0.46f else 0.50f + 0.04f * sin(t * 11f), 0.18f, -30f); if (t > 0.3f) once(Cue.LAP); if (t > 2.7f) next() }
            4 -> { b.sit = 1f - smooth(0.7f, 1.1f, t); once(Cue.PURR); b.squint = 0.8f * bump(t, 1f); if (t > 1.2f) return -1f }
        }
        return 0.6f
    }

    // --------------------------------------------------------------------------------------------------------------- le carton
    private fun hide(): Float {
        when (step) {
            0 -> { if (thing == null) { around(1.75f, 0.5f); bring(Thing.BOX) }; regard(0.4f); b.wantYaw = to(); if (t > 0.30f) once(Cue.BOX); b.earBack = 0.7f * bump(t - 0.25f, 0.7f); b.tilt = 12f * smooth(0.7f, 1f, t); if (t > 1.3f) next() }
            1 -> { regard(0.5f); val d = mind.head(thingX, thingZ, 0.8f, 1.12f); if (d < 1.2f && t > 0.2f || t > 4f) next() }
            2 -> { regard(0.6f); b.wantYaw = to(); b.crouch = 1f; b.lean = 6f * sin(t * 15f) * smooth(0.15f, 0.4f, t); if (t > 0.85f) { aim(thingX, thingZ); next() } }
            3 -> if (leap(0.55f, 0.62f)) { stir = 1f; mind.cue(Cue.RUSTLE); next() }
            4 -> { settle(); b.wantYaw = facing(); b.turnMax = 260f; if (t > 0.9f) next() }
            5, 7 -> { // tout au fond : on ne voit plus que les oreilles
                b.wantYaw = facing(); val k = smooth(0f, 0.35f, t); b.lie = k; b.nod = 20f * k; b.earBack = 0.3f; b.wantSpeed = 0f; if (t > 0.7f) stir = max(stir, 0.35f * bump(t - 0.7f, 0.8f)); if (t > 0.8f) once(Cue.RUSTLE); if (t > (if (step == 5) 1.7f else 1.2f)) next() }
            6, 8 -> { // coucou !
                b.wantYaw = facing(); val u = min(1f, t / 0.35f); b.hop = 0.13f * sin(PI.toFloat() * u); b.jaw = 0.8f * bump(t, 0.9f); b.tilt = (if (step == 6) 14f else -14f) * smooth(0.2f, 0.5f, t); if (t > 0.08f) once(Cue.CRY); if (t < 0.1f) stir = 1f; if (t > 1.3f) next() }
            9 -> { b.crouch = 0.9f; val a = facing() * RAD; b.wantYaw = facing(); if (t > 0.4f) { aim(b.x + sin(a) * 1.15f, b.z + cos(a) * 1.15f); next() } }
            10 -> if (leap(0.55f, 0.60f)) { mind.cue(Cue.LAND); next() }
            11 -> { settle(); if (t > 0.4f) return -1f }
        }
        return if (step == 6 || step == 8) 1f else 0.35f
    }
    private fun aim(x: Float, z: Float) { ax = b.x; az = b.z; bx = x; bz = z; b.wantYaw = b.yaw; mind.cue(Cue.HOP) }

    // --------------------------------------------------------------------------------------------------------- le point rouge
    private fun laser(dt: Float): Float {
        // le point glisse d'un coup jusqu'à sa nouvelle place, puis tremblote
        if (thing == Thing.DOT) { val k = 1f - kotlin.math.exp(-dt * 11f); thingX += (dotX + 0.012f * sin(t * 31f) - thingX) * k; thingZ += (dotZ + 0.012f * cos(t * 27f) - thingZ) * k; regard(0f) }
        fun hopTo() { around(1.35f, 0.3f); dotX = bx; dotZ = bz; mind.cue(Cue.DOT) }
        when (step) {
            0 -> { if (thing == null) { around(1.3f, 0.3f); bring(Thing.DOT); dotX = bx; dotZ = bz; mind.cue(Cue.DOT) }; b.wantYaw = to(); b.crouch = 0.8f * smooth(0.2f, 0.6f, t); b.tilt = 10f * bump(t, 0.9f); if (t > 1f) next() }
            1 -> { b.dash = 3f; b.turnMax = 260f; b.earBack = 0.25f; val d = mind.head(thingX, thingZ, 1.7f, 0.74f); if (d < 0.86f && t > 0.25f || t > 2.4f) { beat++; if (beat >= 4) next() else { hopTo(); t = 0f } } }
            2 -> { b.crouch = 1f; b.earBack = 0.35f; b.wantYaw = to(); b.lean = 6f * sin(t * 15f) * smooth(0.1f, 0.3f, t); if (t > 0.9f) { val dx = thingX - b.x; val dz = thingZ - b.z; val l = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f); val g = (l - 0.42f).coerceIn(0.1f, 1.2f); aim(b.x + dx / l * g, b.z + dz / l * g); next() } }
            3 -> if (leap(0.42f, 0.30f)) { mind.cue(Cue.LAND); show = 0f; thing = null; next() }
            4 -> { settle(); b.crouch = 0.8f; b.nod = 20f * smooth(0.1f, 0.4f, t); if (t > 0.7f) next() }
            5 -> { // il soulève une patte, puis l'autre : plus rien ?
                val i = if (t < 0.9f) 0 else 1; b.crouch = 0.3f; b.nod = 26f; b.tilt = if (i == 0) 12f else -12f; b.lookX = b.x + sin(b.yaw * RAD) * 0.6f; b.lookY = 0f; b.lookZ = b.z + cos(b.yaw * RAD) * 0.6f; b.lift(i, bump(t - i * 0.9f, 0.85f), 0.02f, 0.26f, 0.10f, 30f); if (t > 1.9f) next() }
            6 -> { val ok = turned(); b.sit = smooth(0f, 0.5f, t); b.tilt = 14f * smooth(0.2f, 0.6f, t); if (ok) once(Cue.CRY); if (t > 1.6f && ok) return -1f }
        }
        return if (step == 5) 0.2f else 0.5f
    }

    // --------------------------------------------------------------------------------------------------------------- le bain
    private fun bath(dt: Float): Float {
        when (step) {
            0 -> { if (thing == null) { around(1.75f, 0.5f); bring(Thing.TUB) }; regard(0.3f); b.wantYaw = to(); if (t > 0.30f) once(Cue.THUD); b.jaw = 0.4f * smooth(0.5f, 0.8f, t); b.flap = flutter(t - 0.5f); if (t > 1.2f) next() }
            1 -> { regard(0.4f); b.dash = 1.6f; val d = mind.head(thingX, thingZ, 1.0f, 1.32f); if (d < 1.40f && t > 0.2f || t > 4f) next() }
            2 -> { regard(0.3f); b.wantYaw = to(); b.crouch = smooth(0f, 0.3f, t); b.lean = 4f * sin(t * 14f); if (t > 0.6f) { aim(thingX, thingZ); next() } }
            3 -> if (leap(0.58f, 0.52f)) { stir = 1f; mind.cue(Cue.SPLASHBIG); next() }
            4 -> { settle(); b.wantYaw = facing(); b.turnMax = 200f; b.crouch = 0.5f; if (t > 1.0f) next() }
            5 -> { // il patauge, la mousse monte
                b.wantYaw = facing(); foam = min(1f, foam + dt * 0.45f); val k = bump(t, 3.4f); b.crouch = 0.6f; b.jaw = 0.55f * k; b.lean = 5f * sin(t * 7f) * k; b.flap = 40f * abs(sin(t * 7f)) * k; b.nod = 6f * sin(t * 3.5f) * k; b.hop = 0.05f * abs(sin(t * 7f)) * k
                if (!b.plan.rig.biped) for (i in 0..1) { val u = max(0f, sin(t * 7f + i * PI.toFloat())); if (u > 0f) b.lift(i, k * smooth(0f, 0.3f, u), 0.02f, 0.10f + 0.20f * u, 0.12f, 20f) }
                val n = (t * 7f / PI.toFloat()).toInt(); if (n > beat && k > 0.4f) { beat = n; stir = 1f; mind.cue(if (n % 3 == 0) Cue.FOAM else Cue.SPLASH) }; if (t > 3.5f) next() }
            6 -> { b.wantYaw = facing(); b.crouch = 0.8f; val k = bump(t, 1.7f); b.squint = k; b.tilt = side * 12f * k; b.nod = -8f * k; if (t > 0.3f) once(Cue.COO); if (t > 1.8f) { val a = facing() * RAD; aim(b.x + sin(a) * 1.35f, b.z + cos(a) * 1.35f); foam = 0.6f; next() } }
            7 -> if (leap(0.58f, 0.50f)) { stir = 1f; mind.cue(Cue.DRIP); next() }
            8 -> { settle(); b.shake = bump(t - 0.35f, 1.1f); if (t > 0.4f) once(Cue.WET); foam = max(0f, foam - dt * 0.7f * smooth(0.4f, 0.7f, t)); if (t > 1.7f) return -1f }
        }
        return 0.9f
    }

    // --------------------------------------------------------------------------------------------------------------- les danses
    /** Le manchot : d'un pied sur l'autre, un tour sur lui-même, les ailerons en l'air. */
    private fun waddle(): Float {
        if (step == 0) { if (turned()) next(); return 0.7f }
        val n = t / 0.5f; val s = sin(PI.toFloat() * n); val k = smooth(0f, 0.4f, t) * (1f - smooth(7.4f, 7.9f, t)); val bar = (n / 4f).toInt(); tick(n, k)
        when (bar) { 1 -> { b.wantYaw = wrap(b.yaw + side * 100f); b.turnMax = 200f } else -> { b.wantYaw = facing(); b.turnMax = 200f } }
        b.lean = 11f * s * k; b.tilt = -13f * s * k; b.hop = 0.055f * abs(s) * k; b.squash = 1f + 0.05f * (abs(s) - 0.5f) * k; b.flap = (if (bar == 2) 62f + 22f * sin(t * 24f) else 18f + 34f * abs(s)) * k; b.jaw = 0.4f * k; b.nod = if (bar == 2) -14f * k else 0f
        if (t > 8f) return -1f; return 1f
    }
    /** La banane : les hanches, les bras au ciel, un tour, et la pose. */
    private fun jig(): Float {
        if (step == 0) { b.browUp = 0.8f; if (turned()) next(); return 0.7f }
        val n = t / 0.5f; val s = sin(PI.toFloat() * n); val a = abs(s); val k = smooth(0f, 0.3f, t) * (1f - smooth(9.2f, 9.6f, t)); val bar = (n / 4f).toInt(); tick(n, k)
        b.wantYaw = if (bar == 2) wrap(b.yaw + side * 100f) else facing(); b.turnMax = if (bar == 2) 215f else 200f; b.jaw = (0.35f + 0.25f * a) * k; b.hop = 0.06f * a * k; b.squash = 1f + 0.06f * (a - 0.5f) * k; b.bow3 = 1f - k + k * s * 1.2f; b.browUp = 0.5f * a * k; b.tilt = -8f * s * k
        when (bar) {
            0, 3 -> { b.waist = 7f * s * k; pose(0, k, 40f + 95f * max(0f, s), 10f, 55f, 25f); pose(1, k, 40f + 95f * max(0f, -s), 10f, 55f, 25f) }     // un bras, puis l'autre
            1 -> { b.waist = 9f * s * k; for (i in 0..1) pose(i, k, 12f, 48f + 26f * (if (i == 0) s else -s), 84f, 0f) }                                       // les poings qui tournent devant
            2 -> for (i in 0..1) pose(i, k, 88f, 0f, 0f, 14f * s)
            else -> { b.waist = 6f * sin(PI.toFloat() * n * 2f) * k; for (i in 0..1) pose(i, k, 142f, 0f, 0f, 24f * sin(t * 14f)); b.squint = 0.8f * k }
        }
        if (t > 9.7f) return -1f; return 1f
    }
    private fun tick(n: Float, k: Float) { val q = n.toInt(); if (q > beat && k > 0.5f) { beat = q; mind.cue(Cue.BEAT) }; if (t > 0.3f) once(Cue.HUM) }
    private fun pose(i: Int, k: Float, out: Float, fwd: Float, elbow: Float, hand: Float) { val a = b.arm[i]; a[0] = out * k; a[1] = fwd * k; a[2] = elbow * k; a[3] = hand * k }

    // ---------------------------------------------------------------------------------------------------------------- rugir
    private fun roar(): Float {
        when (step) {
            0 -> { if (turned()) next() }
            1 -> { val k = smooth(0f, 0.7f, t); b.nod = -18f * k; b.squash = 1f + 0.05f * k; b.squint = 0.4f * k; b.crouch = 0.2f * k; if (t > 0.8f) next() }
            2 -> { once(Cue.ROAR); val k = bump(t + 0.2f, 2.1f); b.jaw = 1.05f * k; b.nod = (-10f + 14f * smooth(0.1f, 1.4f, t) + 1.4f * sin(t * 60f)) * k; b.bow = 9f * k; b.earBack = 0.8f * k; b.lean = 1.2f * sin(t * 55f) * k; b.squint = 0.55f * k; if (t > 1.9f) next() }
            3 -> { // tout surpris d'avoir fait si grand bruit
                b.tilt = side * 16f * bump(t, 1.4f); b.sit = smooth(0.1f, 0.5f, t); if (t > 0.9f) once(Cue.HAPPY); if (t > 1.7f) return -1f }
        }
        return if (step == 3) 0.9f else 0.25f
    }

    // --------------------------------------------------------------------------------------------------------------- s'envoler
    private fun fly(dt: Float): Float {
        fun beatWings(rate: Float, amp: Float) { b.spread = 1f; b.wing = 18f + amp * sin(t * rate * 2f * PI.toFloat()); val n = (t * rate + 0.25f).toInt(); if (n > beat) { beat = n; mind.cue(Cue.FLAP) } }
        when (step) {
            0 -> { if (t <= dt) mind.cue(Cue.HAPPY); b.wantYaw = facing(); b.spread = smooth(0f, 0.4f, t); b.wing = 40f * smooth(0.1f, 0.5f, t); b.crouch = smooth(0.4f, 0.8f, t); if (t > 1f) { beat = 0; v = 0f; next() } }
            1 -> { // il décolle à grands coups d'ailes et fait le tour du tapis, un peu de travers
                locked = true; b.loose = smooth(0f, 0.2f, t); val up = smooth(0f, 0.9f, t); beatWings(2.6f, 44f); b.hop = 0.62f * up + 0.055f * sin(t * 2.6f * 2f * PI.toFloat() + 2.2f) * up; b.curl = 0.25f * up; b.tip = 9f * up + 5f * sin(t * 2.1f); b.roll3 = -side * 9f * up + 5f * sin(t * 1.7f); b.jaw = 0.5f; b.nod = -8f * up
                v += (1.15f * up - v) * min(1f, dt * 2f); val dx = b.x - mind.homeX; val dz = b.z - mind.homeZ; val out = sqrt(dx * dx + dz * dz); val home = wrap(atan2(-dx, -dz) / RAD - b.yaw); val bend = side * 62f + home.coerceIn(-90f, 90f) * 1.7f * smooth(mind.roam * 0.4f, mind.roam * 0.95f, out)
                b.yaw = wrap(b.yaw + bend * dt); b.wantYaw = b.yaw; b.x += sin(b.yaw * RAD) * v * dt; b.z += cos(b.yaw * RAD) * v * dt; if (t > 4.6f) next() }
            2 -> { locked = true; val k = 1f - smooth(0f, 0.75f, t); if (t <= dt) beat = 0; b.loose = 1f - smooth(0.62f, 0.8f, t); beatWings(4f, 34f); b.hop = 0.62f * k; b.curl = 0.25f * k; b.tip = -14f * bump(t, 0.75f); b.roll3 = 0f; b.wantYaw = b.yaw; if (t > 0.82f) { locked = false; mind.cue(Cue.LAND); next() } }
            3 -> { b.crouch = 0.8f * (1f - smooth(0f, 0.35f, t)); b.spread = 1f - smooth(0.5f, 0.9f, t); b.shake = 0.7f * bump(t - 0.2f, 0.9f); b.wantYaw = facing(); if (t > 0.9f) once(Cue.CRY); if (t > 1.5f) return -1f }
        }
        return 1f
    }

    // ------------------------------------------------------------------------------------------------- souffler un petit nuage
    private fun puff(): Float {
        when (step) {
            0 -> { if (turned()) next() }
            1 -> { val k = smooth(0f, 1f, t); b.nod = -15f * k; b.squash = 1f + 0.06f * k; b.squint = 0.6f * k; b.spread = 0.5f * k; b.wing = 22f * k; b.lean = 1.5f * sin(t * 30f) * k; if (t > 1.15f) next() }
            2 -> { if (t > 0.16f) once(Cue.PUFF); val k = bump(t + 0.25f, 0.9f); b.nod = 13f * k; b.jaw = 0.75f * k; b.bow = 8f * k; b.squash = 1f - 0.05f * k; b.spread = 0.8f * k; b.wing = 30f * k; if (t > 0.7f) next() }
            3 -> { // il regarde son nuage monter
                val p = b.snout; b.lookX = p[0]; b.lookY = p[1] + 0.12f + 0.32f * t; b.lookZ = p[2]; b.tilt = side * 13f * bump(t, 1.5f); b.earBack = 0.6f * (1f - smooth(0.2f, 0.7f, t)); if (t > 1.5f) next() }
            4 -> { // un hoquet, et des étincelles
                val u = min(1f, t / 0.3f); b.hop = 0.08f * sin(PI.toFloat() * u); b.jaw = 0.5f * bump(t + 0.25f, 0.7f); b.spread = bump(t, 0.8f); b.wing = 26f; if (t > 0.08f) once(Cue.SPARKLE); if (t > 1f) return -1f }
        }
        return if (step in 1..2) 0.1f else 0.9f
    }

    // ------------------------------------------------------------------------------------------------- la banane fait la banane
    private fun slip(): Float {
        when (step) {
            0 -> { if (t <= 0.02f) around(1.3f, -0.1f); mind.head(bx, bz, 1.0f, 0.1f); b.browUp = 0.4f; b.jaw = 0.3f; if (t > 1.3f) next() }
            1 -> { // les deux pieds partent devant : il monte à peine, puis tombe de tout son poids
                once(Cue.OH); val u = min(1f, t / 0.50f); locked = true; b.wantYaw = b.yaw; b.loose = smooth(0f, 0.2f, u); b.leap = 1f; b.tip = -84f * (1f - (1f - u) * (1f - u)); b.hop = 0.30f * 4f * u * (1f - u); b.squash = 1f + 0.05f * u; b.jaw = 0.9f; b.browUp = 1f
                val w = sin(t * 34f); pose(0, 1f, 120f + 20f * w, 0f, 0f, 0f); pose(1, 1f, 120f - 20f * w, 0f, 0f, 0f); b.x -= sin(b.yaw * RAD) * 0.012f; b.z -= cos(b.yaw * RAD) * 0.012f; if (u >= 1f) { mind.cue(Cue.THUD); next() } }
            2 -> { // il touche, s'écrase un peu, rebondit une fois et demie ; les bras suivent avec un temps de retard
                flat(); val p = t / 0.30f; val q = (t - 0.30f) / 0.17f; b.hop = if (p < 1f) 0.30f * p * (1f - p) else if (q < 1f) 0.072f * q * (1f - q) else 0f; if (p >= 1f) once(Cue.LAND)
                fun hit(s: Float) = if (s < 0f) 0f else exp(-s * 17f)
                val press = hit(t) + 0.45f * hit(t - 0.30f); b.squash = 1f + 0.11f * press; b.browUp = 1f; b.browOdd = 0.6f; b.jaw = 0.25f + 0.35f * press; b.nod = -9f * hit(t - 0.05f)
                val arms = if (p < 1f) 46f * sin(PI.toFloat() * p.coerceAtLeast(0f)) else if (q < 1f) 14f * sin(PI.toFloat() * q) else 0f; for (i in 0..1) pose(i, 1f, 92f, 0.6f * arms, 0f, 0.5f * arms); if (t > 1.05f) next() }
            3 -> { flat(); once(Cue.GIGGLE); val k = bump(t, 1.7f); b.squint = 0.95f * k; b.jaw = (0.6f + 0.2f * sin(t * 24f)) * k; b.lean = 3f * sin(t * 24f) * k; b.curl = 0.6f * k; for (i in 0..1) pose(i, 1f, 50f + 42f * (1f - k), 50f * k, 70f * k, 0f); if (t > 1.8f) next() }
            4 -> { val k = 1f - smooth(0.1f, 0.65f, t); locked = t < 0.8f; b.loose = 1f - smooth(0.45f, 0.8f, t); b.leap = k; b.tip = -84f * k; b.hop = 0.10f * bump(t, 0.7f); b.wantYaw = b.yaw; for (i in 0..1) pose(i, k, 92f, 0f, 0f, 0f); if (t > 0.95f) { locked = false; next() } }
            5 -> { b.wantYaw = facing(); b.turnMax = 200f; val k = bump(t, 1.3f); for (i in 0..1) pose(i, k, 78f, 24f, 40f, -30f); b.browUp = k; b.browOdd = 0.8f * k; b.tilt = 12f * k; b.waist = 4f * k; if (t > 1.4f) return -1f }                 // « même pas mal ! »
        }
        return if (step == 1 || step == 2) 0f else 0.95f
    }
    private fun flat() { locked = true; b.wantYaw = b.yaw; b.loose = 1f; b.leap = 1f; b.tip = -84f }

    private fun wave(): Float {
        when (step) {
            0 -> { b.browUp = 0.8f; if (turned()) next() }
            1 -> { once(Cue.CRY); val k = bump(t, 2.1f); pose(0, k, 138f, 10f, 0f, 34f * sin(t * 12f)); pose(1, k, 34f, 0f, 62f, -46f); b.waist = -5f * k; b.jaw = 0.65f * k; b.browUp = 0.9f * k; b.tilt = 9f * k; b.hop = 0.05f * abs(sin(t * 6f)) * k; if (t > 2.2f) next() }
            2 -> { val k = bump(t, 1.7f); for (i in 0..1) pose(i, k, 146f, 0f, 0f, 30f * sin(t * 13f + i)); b.hop = 0.12f * abs(sin(t * 6.6f)) * k; b.jaw = 0.75f * k; b.browUp = k; b.squint = 0.8f * k; val n = (t * 6.6f / PI.toFloat()).toInt(); if (n > beat) { beat = n; mind.cue(Cue.HOP) }; if (t > 1.8f) return -1f }
        }
        return 1f
    }
    private fun hug(): Float {
        when (step) {
            0 -> { b.browUp = 0.7f; if (turned()) next() }
            1 -> { val k = smooth(0f, 0.4f, t); for (i in 0..1) pose(i, k, 78f, 26f, 0f, 16f); b.jaw = 0.55f * k; b.browUp = 0.8f; b.squash = 1f + 0.04f * k; if (t > 1f) next() }
            2 -> { // il se serre bien fort, en se balançant
                val k = smooth(0f, 0.35f, t) * (1f - smooth(2.6f, 3f, t)); for (i in 0..1) pose(i, 1f, 78f * (1f - k) + 8f * k, 26f + 48f * k, 34f * k, 16f - 92f * k); b.waist = 6f * sin(t * 3f) * k; b.lean = 3f * sin(t * 3f) * k; b.squint = 0.95f * k; b.tilt = 12f * k; b.nod = 6f * k; b.squash = 1f - 0.05f * k; b.browTilt = -0.12f * k; b.browUp = 0.5f * k; if (t > 0.35f) once(Cue.COO); if (t > 3f) next() }
            3 -> { val k = bump(t, 1f); for (i in 0..1) pose(i, k, 78f, 26f, 0f, 16f); if (t > 0.1f) once(Cue.HAPPY); b.jaw = 0.5f * k; if (t > 1.1f) return -1f }
        }
        return 1f
    }
    private fun frac(v: Float) = v - kotlin.math.floor(v)
}
