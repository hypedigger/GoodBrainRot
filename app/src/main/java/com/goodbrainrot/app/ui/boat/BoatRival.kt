package com.goodbrainrot.app.ui.boat

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Ce que la course sait d'un bateau, celui de l'enfant comme les autres. */
internal open class BoatRacer(val mass: Float) {
    var x = 0f; var z = 0f; var vHead = 0f; var speed = 0f
    var idx = 0
    /** Chemin parcouru depuis la ligne (m) ; négatif sur la grille. Les tours s'y ajoutent. */
    var dist = 0f
    /** Instant d'arrivée (s depuis le départ), 0 tant qu'on court. */
    var finish = 0f
    /** Poussée reçue d'un autre bateau (m/s), qui s'éteint toute seule. */
    var kx = 0f; var kz = 0f
    /** Bonus en réserve, et secondes avant de pouvoir s'en servir. */
    var item = BoatItems.NONE; var itemWait = 0f
    /** Grande bouée (s) ; savonné (s) ; ralenti par la vague (s) ; tranquille après une bêtise reçue (s) ; tiré par les dauphins (s). */
    var shield = 0f; var wobble = 0f; var slow = 0f; var calm = 0f; var tow = 0f
    /** Ventilateur allumé (s) : pour le dessin. */
    var fan = 0f

    fun clear(m: Float, lat: Float) {
        idx = BoatTrack.at(m); dist = m; finish = 0f
        x = BoatTrack.px[idx] - BoatTrack.tz[idx] * lat; z = BoatTrack.pz[idx] + BoatTrack.tx[idx] * lat
        vHead = BoatTrack.heading(idx); speed = 0f; kx = 0f; kz = 0f
        item = BoatItems.NONE; itemWait = 0f; shield = 0f; wobble = 0f; slow = 0f; calm = 0f; tow = 0f; fan = 0f
    }

    /** Suit le bateau le long du chenal : [dist] avance (ou recule) d'autant. */
    fun follow() {
        val i = BoatTrack.nearest(x, z, idx); var d = i - idx; val n = BoatTrack.n
        if (d > n / 2) d -= n else if (d < -n / 2) d += n
        dist += d * BoatTrack.STEP; idx = i
    }

    fun timers(dt: Float) {
        shield = max(0f, shield - dt); wobble = max(0f, wobble - dt); slow = max(0f, slow - dt); calm = max(0f, calm - dt)
        tow = max(0f, tow - dt); fan = max(0f, fan - dt); itemWait = max(0f, itemWait - dt)
        val k = exp(-dt * 4f); kx *= k; kz *= k
    }

    fun lateral(): Float = BoatTrack.lateral(x, z, idx)
}

/** Façon de naviguer d'un adversaire ; toutes gagnent parfois, aucune ne triche. */
internal class BoatStyle(
    /** Vitesse en ligne droite, part de la vitesse de croisière. */
    val cruise: Float,
    /** Vitesse perdue en virage serré (part). */
    val turnLoss: Float,
    /** Virage à venir (rad) à partir duquel il part en glissade. */
    val driftAt: Float,
    /** Part de l'angle de travers réglé (le glisseur se met très en travers). */
    val slew: Float,
    /** Coupe les virages (1 : à la corde). */
    val apex: Float,
    /** Se promène d'un bord à l'autre (m). */
    val wander: Float,
    val mass: Float,
    /** Pousse au lieu d'éviter. */
    val pushy: Boolean
)

/**
 * Un adversaire. Il a la même croisière, la même glissade, les mêmes paliers de turbo et les mêmes rivages que l'enfant ;
 * seule son adresse change ([level]) : allure, glissades tentées, paliers attendus, petites erreurs.
 */
internal class BoatRival(val number: Int, val style: BoatStyle, seed: Long) : BoatRacer(style.mass) {
    companion object {
        val STYLES = arrayOf(
            BoatStyle(cruise = 0.985f, turnLoss = 0.05f, driftAt = 0.34f, slew = 1.35f, apex = 0.7f, wander = 2.6f, mass = 0.75f, pushy = false),   // léger, glisse tout le temps
            BoatStyle(cruise = 0.990f, turnLoss = 0.02f, driftAt = 0.85f, slew = 0.8f, apex = 1.1f, wander = 0.8f, mass = 1.7f, pushy = true),      // lourd, régulier, pousse
            BoatStyle(cruise = 1.050f, turnLoss = 0.13f, driftAt = 0.55f, slew = 1.0f, apex = 0.5f, wander = 1.4f, mass = 1.0f, pushy = false)      // très rapide tout droit, maladroit en virage
        )
        const val LEVELS = 10
        /** Allure sur un circuit qui freine les adversaires plus que l'enfant ([course] > 1). */
        fun pace(level: Int, course: Float): Float = pace(level) * (1f + (course - 1f) * (1f - 0.06f * level.coerceIn(0, LEVELS)))
        /** Allure de croisière selon le niveau de l'enfant (0 : tout petit, 10 : pilote). */
        fun pace(level: Int): Float = (0.60f + 0.055f * level.coerceIn(0, LEVELS)).let { if (it > 0.90f) 0.90f + (it - 0.90f) * 0.40f else it }
        /**
         * Ajustement doux à l'écart avec l'enfant ([gap] > 0 : l'enfant est devant) : ils musardent un peu quand ils
         * mènent, ne poussent presque pas quand ils suivent. Jamais plus de 12 %, et l'écart met plusieurs secondes à se voir.
         */
        fun adapt(gap: Float): Float = if (gap < 0f) 1f + 0.12f * max(gap / 70f, -1f) else 1f + 0.035f * min(gap / 90f, 1f)
    }

    private val rnd = java.util.Random(seed)
    var level = 3
    var y = 0f; var yaw = 0f; var pitch = 0f; var roll = 0f
    var driftDir = 0; private set
    var charge = 0f; private set
    var boost = 0f; private set
    private var boostLeft = 0f; private var boostDur = 1f; private var boostAmp = 0f
    private var driftT = 0f; private var rate = 0f; private var slew = 0f; private var driftSteer = 0f
    private var hopU = -1f; private var hopY = 0f
    private var lane = 0f; private var laneGoal = 0f; private var laneT = 0f
    private var errIn = 6f; private var errLeft = 0f; private var errSide = 0f; private var errKind = 0
    private var decided = false; private var willDrift = false
    private var form = 1f; private var ad = 1f; private var patience = 0f
    val airborne: Boolean get() = hopU >= 0f
    /** Erreurs commises et glissades faites (vérifiées par les tests). */
    var mistakes = 0; private set
    var drifts = 0; private set

    /** [behind] : à la traîne aujourd'hui (part de l'allure) ; chacun son tour, pour que le peloton s'étire. */
    fun place(m: Float, lat: Float, lv: Int, behind: Float) {
        clear(m, lat); level = lv.coerceIn(0, LEVELS); lane = lat; laneGoal = lat; laneT = 2f
        driftDir = 0; charge = 0f; boost = 0f; boostLeft = 0f; rate = 0f; slew = 0f; hopU = -1f; hopY = 0f; yaw = vHead; pitch = 0f; roll = 0f
        patience = -99f; errLeft = 0f; errIn = 5f + 8f * rnd.nextFloat(); mistakes = 0; drifts = 0; ad = 1f; decided = false
        form = (0.985f + 0.03f * rnd.nextFloat()) * (1f - behind)
    }

    /** Départ : plus il est adroit, plus il a de chances de réussir le sien. */
    fun go() { if (rnd.nextFloat() < 0.15f + 0.05f * level) push(0.55f, 0.8f) }
    fun push(amp: Float, dur: Float) { boostAmp = amp; boostDur = dur; boostLeft = dur }
    fun hop() { if (hopU < 0f) hopU = 0f }

    private fun turn(a: Float, b: Float): Float = BoatWorld.wrap(BoatTrack.heading(ahead(b)) - BoatTrack.heading(ahead(a)))
    private fun ahead(m: Float): Int = (idx + (m / BoatTrack.STEP).toInt()) % BoatTrack.n

    fun step(dt: Float, time: Float, race: BoatRace) {
        val tu = BoatTuning; val cruise = tu.cruise
        val th = BoatTrack.heading(idx)

        // --- humeur : la ligne se promène, et de temps en temps une petite erreur
        laneT -= dt
        if (laneT <= 0f) { laneT = 2.5f + 3f * rnd.nextFloat(); laneGoal = (rnd.nextFloat() * 2f - 1f) * (2f + style.wander) }
        lane += (laneGoal - lane) * min(1f, dt * 0.8f)
        if (errLeft > 0f) errLeft -= dt else {
            errIn -= dt
            if (errIn <= 0f) {
                errIn = (9f + 1.6f * level) * (0.7f + 0.8f * rnd.nextFloat()); errLeft = 0.7f + 0.5f * rnd.nextFloat(); errKind = rnd.nextInt(2); mistakes++
                errSide = if (turn(0f, 30f) > 0f) 1f else -1f          // il part large, vers l'extérieur
            }
        }

        // --- où aller : la ligne, la corde en glissade, une caisse, éviter ou pousser les voisins, contourner la mousse
        var line = lane + driftDir * 4.5f * style.apex * min(1f, driftT * 0.8f)
        if (errLeft > 0f && errKind == 0) line += errSide * 5f
        else line = race.steer(this, line)
        val look = 8f + speed * 0.50f; val la = ahead(look)
        line = line.coerceIn(-BoatTrack.edge[0][la] + 3f, BoatTrack.edge[1][la] - 3f)
        val gx = BoatTrack.px[la] - BoatTrack.tz[la] * line - x; val gz = BoatTrack.pz[la] + BoatTrack.tx[la] * line - z
        val err = BoatWorld.wrap(atan2(gx, gz) - vHead)
        val curve = 2f * sin(err) / max(sqrt(gx * gx + gz * gz), 4f)

        // --- glissade : mêmes règles que l'enfant (côté, charge, turbo au lâcher)
        if (driftDir == 0) {
            val t = turn(4f, 42f); val entry = turn(0f, 14f)
            if (abs(t) < 0.2f) decided = false
            if (abs(t) > style.driftAt && entry * t > 0f && abs(entry) > 0.06f && !decided) {
                decided = true; willDrift = rnd.nextFloat() < 0.35f + 0.065f * level
                if (willDrift && errLeft <= 0f) { driftDir = if (t > 0f) -1 else 1; driftT = 0f; charge = 0f; driftSteer = 0f; drifts++; hop() }
            }
        } else {
            driftT += dt
            val want = curve * -driftDir * tu.radius
            driftSteer = BoatDrift.ramp(driftSteer, if (want > 1.15f) 1f else if (want < 0.75f) -1f else 0f, dt)
            if (hopU < 0f) charge = min(charge + dt * BoatDrift.chargeRate(driftSteer, tu.levelT), if (level < 3) 1.2f else if (level < 7) 2.2f else 3f)
            val left = turn(0f, 34f) * -driftDir
            if ((left < 0.16f && want < 0.35f) || left < -0.30f || driftT > 9f) {
                val lv = charge.toInt()
                if (lv >= 1) { val f = when (lv) { 1 -> 0.55f; 2 -> 0.8f; else -> 1f }; push(f, tu.boostT * (0.5f + 0.5f * f)) }
                driftDir = 0; charge = 0f; decided = false
            }
        }
        if (hopU >= 0f) { hopU += dt / max(tu.hopT * 1.3f, 0.05f); if (hopU >= 1f) { hopU = -1f; hopY = 0f } else hopY = tu.hopH * 4f * hopU * (1f - hopU) }

        // --- barre et trajectoire
        val most = if (driftDir != 0) speed * BoatDrift.curvature(1f, tu.radius, tu.driftIn, tu.driftOut) else tu.turnDeg * 1.1f * (PI.toFloat() / 180f)
        val goal = (curve * max(speed, 4f)).coerceIn(-most, most)
        rate += (goal - rate) * (1f - exp(-dt * 9f))
        vHead += rate * dt
        val off = BoatWorld.wrap(vHead - th)
        if (abs(off) > 1.2f) vHead -= (abs(off) - 1.2f) * (if (off > 0f) 1f else -1f)

        // --- vitesse
        ad += (adapt(race.me.dist - dist) - ad) * min(1f, dt * 0.6f)
        if (boostLeft > 0f) { boostLeft -= dt; boost = if (boostLeft > 0f) boostAmp * min(1f, boostLeft / boostDur * 2.4f) else 0f } else boost = 0f
        val pull = if (tow > 0f) 1f else boost
        var target = cruise * pace(level, BoatTrack.course.rivals) * style.cruise * form * ad * (1f - style.turnLoss * min(1f, abs(rate) / 0.9f)) * (1f + pull * tu.boostK)
        if (errLeft > 0f && errKind == 1) target *= 0.80f
        if (wobble > 0f) target *= 0.78f
        if (slow > 0f) target *= 0.82f
        if (finish > 0f) target = min(target, cruise * 0.62f)
        speed += (target - speed) * min(1f, dt * (if (target > speed) (if (pull > 0f) 6f else 1.5f) else 2.5f))
        x += (sin(vHead) * speed + kx) * dt; z += (cos(vHead) * speed + kz) * dt
        follow(); shore()

        // --- pose
        val slewT = -driftDir * tu.slewDeg * style.slew * (PI.toFloat() / 180f) * BoatDrift.slewK(driftSteer)
        slew += (slewT - slew) * min(1f, dt * 7f)
        yaw = vHead + slew + (if (wobble > 0f) 0.42f * sin(wobble * 22f) * min(1f, wobble * 3f) else 0f)
        pose(dt, time)
        patience -= dt
    }

    /** Porté par la houle, à l'arrêt sur la grille comme en course. */
    fun pose(dt: Float, time: Float) {
        val fx = sin(yaw); val fz = cos(yaw); val rx = -fz; val rz = fx
        val gx = BoatWaves.slopeX(x, z, time); val gz = BoatWaves.slopeZ(x, z, time); val sp = speed / BoatTuning.cruise
        val pT = atan(gx * fx + gz * fz) * 0.85f + 0.03f + 0.06f * sp + boost * 0.18f
        val rT = -atan(gx * rx + gz * rz) * 0.85f + driftDir * 0.26f - rate * 0.12f
        val k = min(1f, dt * 8f); pitch += (pT - pitch) * k; roll += (rT - roll) * k
        y = BoatWaves.height(x, z, time) * 0.9f + 0.06f * sp + hopY
    }

    /** Il longe la berge comme l'enfant : jamais dedans, jamais arrêté. */
    private fun shore() {
        val lat = lateral(); val sd = if (lat < 0f) 0 else 1; val sg = if (lat < 0f) -1f else 1f
        val e = abs(lat) - BoatTrack.edge[sd][idx] + BoatTrack.HULL
        if (e <= 0f) return
        x += BoatTrack.tz[idx] * sg * e; z -= BoatTrack.tx[idx] * sg * e
        val out = -sg * BoatWorld.wrap(vHead - BoatTrack.heading(idx))
        if (out > -0.05f) vHead += sg * (out + 0.05f) * 0.5f
        speed *= 0.995f
    }

    /** Se servir du bonus au bon moment (rarement tout de suite : on voit d'abord ce qu'il a). */
    fun wantsItem(ahead: Float, behind: Float): Boolean {
        if (item == BoatItems.NONE || itemWait > 0f || finish > 0f) return false
        if (patience < -9f) patience = 1.2f + 3.5f * rnd.nextFloat()       // vient de le recevoir
        if (patience > 0f) return false
        val straight = abs(turn(0f, 30f)) < 0.35f
        val ok = when (item) {
            BoatItems.SOAP -> behind in 4f..28f
            BoatItems.WAVE -> ahead in 6f..45f
            BoatItems.RING -> behind < 30f || ahead < 12f
            else -> straight
        }
        // (au bout d'un moment il s'en sert quand même)
        if (ok || patience < -7f) { patience = -99f; return true }
        return false
    }
}
