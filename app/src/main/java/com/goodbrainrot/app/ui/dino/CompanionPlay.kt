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

/** Une balle ou une pelote : elle vole, rebondit et roule. [size] : 0 rangée, 1 sortie ; [turn] : comment elle est tournée. */
internal class Toy {
    var x = 0f; var y = RADIUS; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var size = 0f
    /** Tenue dans la gueule : elle ne tombe plus. */
    var held = false
    val turn = FloatArray(16).also { M4.id(it) }; private val m = FloatArray(16); private val o = FloatArray(16)
    val rolling get() = vx * vx + vz * vz > 0.01f || y > RADIUS + 0.02f

    /** Lancée d'ici vers là, en [time] secondes. */
    fun toss(ax: Float, ay: Float, az: Float, bx: Float, bz: Float, time: Float) { x = ax; y = ay; z = az; vx = (bx - ax) / time; vz = (bz - az) / time; vy = (RADIUS - ay) / time + 0.5f * FALL * time; held = false; size = 1f }
    /** Avance ; vrai quand elle vient de taper le sol. */
    fun update(dt: Float): Boolean {
        if (held) { vx = 0f; vy = 0f; vz = 0f; return false }
        var hit = false; vy -= FALL * dt; x += vx * dt; y += vy * dt; z += vz * dt
        if (y < RADIUS) { y = RADIUS; hit = vy < -0.9f; vy = if (hit) -vy * 0.52f else 0f; if (hit) { vx *= 0.72f; vz *= 0.72f } }
        val v = sqrt(vx * vx + vz * vz)
        if (y < RADIUS + 0.01f) { val k = max(0f, 1f - dt * 1.1f - 0.25f * dt / max(v, 0.02f)); vx *= k; vz *= k }
        if (v > 0.01f) { val a = v * dt / RADIUS; val ax = vz / v; val az = -vx / v; val c = cos(a); val s = sin(a); val k = 1f - c
            M4.id(m); m[0] = c + ax * ax * k; m[1] = az * s; m[2] = ax * az * k; m[4] = -az * s; m[5] = c; m[6] = ax * s; m[8] = ax * az * k; m[9] = -ax * s; m[10] = c + az * az * k; M4.mul(o, 0, m, turn); M4.copy(o, turn) }
        return hit
    }
    /** Il ne sort pas du coin de sol (centre, rayon) : passé le bord, il freine. */
    fun fence(hx: Float, hz: Float, r: Float, dt: Float) { val dx = x - hx; val dz = z - hz; val d = sqrt(dx * dx + dz * dz); if (held || d < r) return; val out = (vx * dx + vz * dz) / d; if (out > 0f) { val k = out * min(1f, dt * (4f + 30f * (d - r))) / d; vx -= dx * k; vz -= dz * k } }
    companion object { const val RADIUS = 0.115f; const val FALL = 7f }
}

/**
 * À chacun son jeu : le chiot court après la balle et la rapporte, le chat guette la pelote et bondit, le tigre rampe puis se
 * roule sur le dos, le manchot prend son élan et glisse sur le ventre. Tout se passe dans le coin de sol où il se promène.
 */
internal open class CompanionPlay(protected val mind: DinoMind, protected val rnd: Random) {
    protected val b = mind.body; protected val kind = b.plan.species; val toy = Toy()
    protected var step = 0; protected var t = 0f; protected var ax = 0f; protected var az = 0f; protected var bx = 0f; protected var bz = 0f; private var turns = 0; protected var v = 0f; protected var side = 1f; private var told = false; private var dip = 0f
    /** En l'air, sur le dos ou sur le ventre : on le laisse finir avant de passer à autre chose. */
    var locked = false; protected set

    open fun start() { step = 0; dip = 0f; t = 0f; turns = 0; locked = false; told = false; toy.held = false; side = if (rnd.nextBoolean()) 1f else -1f }
    protected fun next(s: Int = step + 1) { step = s; t = 0f; told = false }
    protected fun once(c: Cue) { if (!told) { told = true; mind.cue(c) } }

    /** Un point du sol de son coin, à [far] unités de lui à peu près. */
    protected fun around(far: Float, face: Float = 0.4f) {
        var best = -9f
        repeat(14) { val a = rnd.nextFloat() * 2f * PI.toFloat(); val x = b.x + sin(a) * far; val z = b.z + cos(a) * far; val dx = x - mind.homeX; val dz = z - mind.homeZ; val out = max(0f, sqrt(dx * dx + dz * dz) - mind.roam * 0.9f)
            // plutôt de profil, vu de l'enfant : c'est là qu'on voit le mieux ce qu'il fait
            val w = wrap(a / RAD - mind.toChild(b.x, b.z)) * RAD; val q = abs(sin(w)) * 0.6f + cos(w) * face - out * 3f; if (q > best) { best = q; bx = x; bz = z } }
    }

    /** Une image de jeu ; rend sa joie (0..1), ou une valeur négative quand c'est fini. */
    open fun update(dt: Float): Float { t += dt; return when (kind) { Species.PUP -> fetch(false); Species.CAT -> pounce(dt); Species.TIG -> roll(dt); else -> slide(dt) } }
    /** Le jouet vit sa vie même quand on ne joue plus : il roule encore un peu, puis disparaît. */
    open fun toy(dt: Float, playing: Boolean) { if (toy.size <= 0f) return; if (!playing) { toy.held = false; toy.size = max(0f, toy.size - dt * 1.6f) }; toy.fence(mind.homeX, mind.homeZ, mind.roam * 0.85f, dt); if (toy.update(dt)) mind.cue(Cue.BOUNCE) }

    private fun watch() { b.lookX = toy.x; b.lookY = toy.y; b.lookZ = toy.z }

    // ------------------------------------------------------------------------------------------------------------- le chiot
    /** [gift] : pas de balle lancée, mais un beau caillou qu'il va chercher pour l'enfant. */
    protected fun fetch(gift: Boolean): Float {
        val grab = if (kind == Species.PUP) GRAB else if (b.plan.rig.biped) 0.46f else 0.86f * b.plan.rig.reach; val biped = b.plan.rig.biped
        when (step) {
            0 -> if (gift) { b.jaw = 0.3f; b.flap = flutter(t); if (toy.size <= 0f) { around(1.35f); toy.toss(bx, 0.5f, bz, bx, bz, 0.4f) }; watch(); b.tilt = 14f * bump(t, 1.2f); if (t > 1.3f) next() } else { // l'invitation : l'avant couché, la queue en fête
                b.wantYaw = mind.toChild(b.x, b.z); b.bow = 24f * smooth(0f, 0.3f, t); b.jaw = 0.5f; once(Cue.CRY)
                if (t > 1.1f) { around(1.35f); val l = sqrt((mind.childX - b.x) * (mind.childX - b.x) + (mind.childZ - b.z) * (mind.childZ - b.z)).coerceAtLeast(0.1f); val k = min(1f, 2.4f / l)
                    toy.toss(b.x + (mind.childX - b.x) * k, min(1.5f, mind.childY), b.z + (mind.childZ - b.z) * k, bx, bz, 0.85f); mind.cue(Cue.THROW); next() }
            }
            1 -> { watch(); b.dash = 2f; if (t > 0.35f) { val d = mind.head(toy.x, toy.z, if (gift) 1f else 1.55f, grab); if (d < grab + 0.06f && !toy.rolling && abs(b.speed) < 0.12f) next() else if (t > 7f) return -1f } else b.wantYaw = atan2(toy.x - b.x, toy.z - b.z) / RAD; b.jaw = 0.25f }
            2 -> { // il baisse la tête et la prend
                watch(); b.wantYaw = atan2(toy.x - b.x, toy.z - b.z) / RAD; val k = smooth(0f, 0.40f, t); b.bow = 22f * k; b.crouch = 0.6f * k; b.nod = 20f * k + reachDown(k); if (biped) { b.loose = 0f; b.tip = 0f }; b.jaw = 0.75f * smooth(0.1f, 0.35f, t)
                if (t > (if (kind == Species.PUP) 0.42f else 0.75f)) { ax = toy.x; az = toy.z; v = toy.y; toy.held = true; next(); mind.cue(Cue.SNIFF) }
            }
            3 -> { carry(smooth(0f, 0.16f, t)); b.nod = dip * (1f - smooth(0f, 0.4f, t)); mind.spot(PLACE); b.dash = 1.6f; val d = if (t > 0.25f) mind.head(PLACE[0], PLACE[1], 1.3f, 0.12f) else 9f; b.lookY = mind.childY; if (d < 0.2f || t > 7f) next() }
            4 -> { carry(1f); b.wantYaw = mind.toChild(b.x, b.z); b.turnMax = 200f; if (abs(wrap(b.wantYaw - b.yaw)) < 12f && t > 0.25f || t > 2.5f) next() }
            5 -> { // il la pose aux pieds de l'enfant et s'assied, tout fier
                val k = smooth(0f, 0.3f, t); if (t < 0.32f) { carry(1f); b.nod = 26f * k; b.bow = 12f * k + (if (gift) 10f * k else 0f) } else { if (toy.held) { toy.held = false; toy.vx = sin(b.yaw * RAD) * 0.7f; toy.vz = cos(b.yaw * RAD) * 0.7f; toy.vy = 0f }; b.sit = smooth(0.4f, 0.7f, t); if (t > 0.8f) once(Cue.CRY); b.jaw = if (t in 0.8f..1.05f) 0.9f else 0.45f }
                if (t > 2.6f) return -1f
            }
        }
        return 1f
    }
    /** Ceux qui ont le cou long ou la tête haute se penchent plus : jusqu'à ce que le museau arrive à la balle. */
    private fun reachDown(k: Float): Float { if (kind == Species.PUP) return 0f; val gap = b.snout[1] - toy.y - 0.10f; dip = (dip + gap * 2.6f).coerceIn(0f, 78f); return dip * k }
    /** La balle dans la gueule ; [k] : 0 encore au sol, 1 bien tenue. */
    private fun carry(k: Float) {
        val s = sin(b.yaw * RAD); val c = cos(b.yaw * RAD); val p = b.snout; val x = p[0] + s * 0.035f; val y = p[1] - 0.075f; val z = p[2] + c * 0.035f
        toy.x = ax + (x - ax) * k; toy.y = v + (y - v) * k; toy.z = az + (z - az) * k; b.jaw = 0.62f
    }

    // -------------------------------------------------------------------------------------------------------------- le chat
    protected fun pounce(dt: Float): Float {
        when (step) {
            0 -> { // la pelote arrive en roulant
                if (toy.size <= 0f || t <= dt) { around(1.45f, 1f); val c = mind.toChild(bx, bz) * RAD; val s = if (rnd.nextBoolean()) 1.3f else -1.3f; toy.toss(bx + cos(c) * s, Toy.RADIUS + 0.02f, bz - sin(c) * s, bx, bz, 1f); toy.vy = 0f; toy.vx *= 1.55f; toy.vz *= 1.55f; mind.cue(Cue.THROW) }
                watch(); b.crouch = 0.4f * smooth(0.2f, 0.6f, t); b.wantYaw = atan2(toy.x - b.x, toy.z - b.z) / RAD; if (t > 1.0f) next()
            }
            1 -> { // il rampe jusqu'à bonne distance
                watch(); b.crouch = 0.85f; b.earBack = 0.35f; val d = mind.head(toy.x, toy.z, 0.55f, 1.25f); if (d < 1.35f || t > 3f) next()
            }
            2 -> { // tapi, il remue l'arrière-train
                watch(); b.crouch = 1f; b.earBack = 0.35f; b.nod = 5f; b.lean = 6f * sin(t * 15f) * smooth(0.15f, 0.4f, t); b.wantYaw = atan2(toy.x - b.x, toy.z - b.z) / RAD
                if (t > 1.15f) { jump(0.50f); next() }
            }
            3 -> { watch(); if (leap(0.46f, 0.34f)) { val s = b.yaw * RAD; toy.vx = sin(s + side * 0.5f) * (if (turns == 0) 1.5f else 0.12f); toy.vz = cos(s + side * 0.5f) * (if (turns == 0) 1.5f else 0.12f); mind.cue(Cue.BOUNCE); turns++; next() } }
            4 -> { settle(); watch(); b.crouch = 0.7f; b.wantYaw = atan2(toy.x - b.x, toy.z - b.z) / RAD; b.nod = 10f * bump(t, 0.7f); if (t > 0.7f) next(if (turns < 2) 1 else 5) }
            5 -> { // attrapée : couché, la pelote entre les pattes
                val d = mind.head(toy.x, toy.z, 0.4f, 0.50f); if (d < 0.56f || t > 1.5f) next() else watch() }
            6 -> { b.lie = smooth(0f, 0.6f, t) * (1f - smooth(2.4f, 2.9f, t)); b.squint = smooth(0.8f, 1.2f, t) * (1f - smooth(2.1f, 2.4f, t)); if (t > 0.9f) once(Cue.COO); if (t > 3f) next() }
            7 -> { stretch(t); if (t > 2.3f) return -1f }
        }
        return if (step in 1..2) 0.1f else 0.7f
    }
    /** S'étirer : l'avant très bas, l'arrière en l'air, un bâillement. */
    fun stretch(t: Float) { val k = bump(t, 2.2f); b.bow = 30f * k; b.nod = -16f * k; b.jaw = bump(t - 0.5f, 1.2f); b.squint = bump(t - 0.4f, 1.4f) }
    protected fun bump(t: Float, len: Float) = smooth(0f, 0.35f, t) * (1f - smooth(len - 0.4f, len, t))

    /** Prépare un bond qui retombe à [short] du jouet. */
    private fun jump(short: Float) { ax = b.x; az = b.z; val dx = toy.x - ax; val dz = toy.z - az; val l = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f); val d = (l - short).coerceIn(0.15f, 1.3f); bx = ax + dx / l * d; bz = az + dz / l * d; b.wantYaw = b.yaw; mind.cue(Cue.HOP) }
    /** Le bond lui-même ; vrai à la réception. */
    protected fun leap(time: Float, high: Float): Boolean {
        val u = min(1f, t / time); locked = true; b.loose = smooth(0f, 0.18f, u) * (1f - 0.6f * smooth(0.85f, 1f, u)); b.leap = sin(PI.toFloat() * u).coerceAtLeast(0f); b.hop = high * 4f * u * (1f - u); b.tip = -15f * cos(PI.toFloat() * u) * sin(PI.toFloat() * u).coerceAtLeast(0f) * 1.6f
        b.x = ax + (bx - ax) * u; b.z = az + (bz - az) * u; b.wantYaw = b.yaw; b.crouch = 1f - smooth(0f, 0.3f, u) + 0.5f * smooth(0.8f, 1f, u); return u >= 1f
    }
    /** Juste après : les pattes reprennent leur appui. */
    protected fun settle() { b.loose = 0.4f * (1f - smooth(0f, 0.14f, t)); locked = b.loose > 0.01f }

    // ------------------------------------------------------------------------------------------------------------- le tigre
    protected fun roll(dt: Float): Float {
        when (step) {
            0 -> { if (t <= dt) { around(1.25f); toy.size = 0f }; val d = mind.head(bx, bz, 0.52f, 0.25f); b.crouch = 0.85f; b.earBack = 0.6f; b.nod = 4f; if (d < 0.3f && t > 0.9f || t > 4f) next() }
            1 -> { b.crouch = 1f; b.earBack = 0.4f; b.lean = 4f * sin(t * 14f) * smooth(0.1f, 0.3f, t); if (t > 0.7f) { ax = b.x; az = b.z; bx = ax + sin(b.yaw * RAD) * 0.5f; bz = az + cos(b.yaw * RAD) * 0.5f; mind.cue(Cue.HOP); next() } }
            2 -> if (leap(0.42f, 0.24f)) { mind.cue(Cue.BOUNCE); next() }
            3 -> { settle(); b.crouch = 0.6f; b.wantYaw = mind.toChild(b.x, b.z) + side * 78f; b.turnMax = 220f; if (abs(wrap(b.wantYaw - b.yaw)) < 14f && t > 0.4f || t > 1.8f) { b.wantYaw = b.yaw; next() } }
            4 -> { // il se couche sur le flanc, puis sur le dos, le ventre vers l'enfant
                locked = true; b.wantYaw = b.yaw; b.loose = smooth(0f, 0.35f, t); b.curl = smooth(0f, 0.4f, t); b.lie = 0f; b.crouch = 1f - smooth(0.1f, 0.5f, t); val k = smooth(0.15f, 1.15f, t); b.roll3 = -side * 180f * k; drift(dt, k); b.nod = 30f * k; if (t > 1.2f) next() }
            5 -> { locked = true; b.wantYaw = b.yaw; b.loose = 1f; b.curl = 1f; b.roll3 = -side * (180f + 20f * sin(t * 5.2f) * bump(t, 2.4f)); b.nod = 30f; b.squint = bump(t - 0.3f, 1.8f); b.tilt = 9f * sin(t * 5.2f + 0.6f); if (t > 0.4f) once(Cue.COO); if (t > 2.4f) next() }
            6 -> { locked = true; b.wantYaw = b.yaw; val k = smooth(0f, 0.95f, t); b.loose = 1f - smooth(0.80f, 1.15f, t); b.curl = 1f - smooth(0.6f, 1.05f, t); b.roll3 = -side * (180f + 180f * k); drift(dt, k); b.nod = 30f * (1f - k); if (t > 1.2f) { locked = false; next() } }
            7 -> { b.shake = bump(t, 0.9f); if (t > 0.1f) once(Cue.SHAKE); if (t > 1f) next() }
            8 -> { b.wantYaw = mind.toChild(b.x, b.z); once(Cue.CRY); b.jaw = bump(t, 0.9f); b.nod = -8f * b.jaw; if (t > 1f) return -1f }
        }
        return if (step < 2) 0.1f else 0.8f
    }
    private var was = 0f
    /** En roulant, il se déplace d'autant sur le côté. */
    private fun drift(dt: Float, k: Float) { if (t <= dt * 1.5f) was = 0f; val d = side * (k - was) * 0.42f; was = k; b.x += cos(b.yaw * RAD) * d; b.z -= sin(b.yaw * RAD) * d }

    // ----------------------------------------------------------------------------------------------------------- le manchot
    protected fun slide(dt: Float): Float {
        when (step) {
            0 -> { // il vise l'autre bout de son coin de sol
                if (t <= dt) { toy.size = 0f; around(2.1f) }
                b.wantYaw = atan2(bx - b.x, bz - b.z) / RAD; b.turnMax = 160f; b.flap = 30f * smooth(0f, 0.3f, t); if (abs(wrap(b.wantYaw - b.yaw)) < 10f && t > 0.4f || t > 2.5f) next()
            }
            1 -> { mind.head(bx, bz, 1.5f, 0.1f); b.dash = 2f; b.flap = 46f + 14f * sin(t * 22f); if (t > 0.75f) { v = 2.1f; b.wantYaw = b.yaw; mind.cue(Cue.HOP); next() } }
            2 -> { // le plongeon, puis la glissade qui s'épuise en tournant
                locked = true; val k = smooth(0f, 0.42f, t); b.loose = smooth(0f, 0.16f, t); b.hop = 0.10f * 4f * (t / 0.42f) * (1f - t / 0.42f).coerceAtLeast(0f); b.tip = 82f * k; b.nod = -60f * k; b.flap = 46f - 16f * k + 5f * sin(t * 9f); if (t > 0.40f) once(Cue.SLIDE)
                val dx = b.x - mind.homeX; val dz = b.z - mind.homeZ; val out = sqrt(dx * dx + dz * dz); v = max(0f, v - dt * ((if (t > 0.4f) 0.95f else 0f) + 5f * smooth(mind.roam * 0.95f, mind.roam * 1.5f, out)))
                // près du bord, il vire vers le milieu et freine
                val home = wrap(atan2(-dx, -dz) / RAD - b.yaw); val bend = side * 26f + home.coerceIn(-60f, 60f) * 1.6f * smooth(mind.roam * 0.55f, mind.roam * 1.05f, out); b.yaw = wrap(b.yaw + bend * min(1f, v) * dt); b.wantYaw = b.yaw; b.tilt = side * 5f
                b.x += sin(b.yaw * RAD) * v * dt; b.z += cos(b.yaw * RAD) * v * dt; if (v < 0.05f) next()
            }
            3 -> { locked = true; b.loose = 1f; b.tip = 82f; b.nod = -60f; b.flap = 30f + 26f * sin(t * 16f); b.wantYaw = b.yaw; if (t > 0.55f) next() }
            4 -> { val k = 1f - smooth(0f, 0.65f, t); locked = k > 0f || t < 0.8f; b.loose = 1f - smooth(0.45f, 0.8f, t); b.tip = 82f * k; b.nod = -60f * k; b.flap = 30f + 25f * k; b.wantYaw = b.yaw; if (t > 0.85f) { locked = false; next() } }
            5 -> { b.wantYaw = mind.toChild(b.x, b.z); b.flap = flutter(t); b.jaw = bump(t, 0.9f); once(Cue.CRY); if (t > 1.2f) return -1f }
        }
        return 0.9f
    }
    fun flutter(t: Float) = bump(t, 1.3f) * (44f + 26f * sin(t * 24f))

    private companion object { /** Du milieu du chiot à la balle, quand il va la prendre ; où il la rapporte. */ const val GRAB = 0.80f; val PLACE = FloatArray(2) }
}
