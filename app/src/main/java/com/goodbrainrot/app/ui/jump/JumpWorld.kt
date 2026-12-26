package com.goodbrainrot.app.ui.jump

import com.goodbrainrot.app.data.AgeRules
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Saut vers les étoiles — les règles, sans aucun dessin (vérifiées par JumpWorldTest).
// La grenouille rebondit toute seule ; l'enfant montre du doigt où elle doit aller. Elle gobe les étoiles d'un coup de langue ;
// à la cinquième, son sac à dos s'allume et la fusée l'emporte huit nuages plus haut. Qui tombe est rattrapé par la montgolfière et repart du dernier nuage atteint.
// ===========================================================================

internal enum class CloudKind { PLAIN, WIDE, MOVING, MELTING, SPRING, MOON }

/** Un nuage. [step] : son rang dans l'ascension (deux nuages du même rang : un chemin facile, un autre plein d'étoiles). */
internal class Cloud(val step: Int, val x0: Float, val y: Float, val kind: CloudKind, val half: Float, val phase: Float) {
    var x = x0
    /** Secondes depuis le dernier rebond (pour le tassement) et depuis la disparition ; négatif = jamais. */
    var hit = -1f; var gone = -1f
    var visited = false
    /** Pour le dessin : recul du nuage quand la grenouille le traverse par-dessous, de 0 à 1. */
    var back = 0f
    val solid: Boolean get() = gone < 0f
}

internal class StarBit(val x: Float, val y: Float) { var taken = -1f }

internal sealed interface JumpEvent {
    /** Posée sur un nuage ; [fresh] : jamais atteint avant ; [speed] : vitesse de la chute ; [off] : écart au milieu du nuage (0) vers son bord (1). */
    class Land(val cloud: Cloud, val fresh: Boolean, val speed: Float, val off: Float) : JumpEvent
    /** Une étoile gobée. */
    class Star(val x: Float, val y: Float) : JumpEvent
    /** Cinq étoiles : la fusée part. */
    data object Blast : JumpEvent
    /** La fusée dépasse le nuage [step]. */
    class Zoom(val step: Int) : JumpEvent
    class Spring(val cloud: Cloud) : JumpEvent
    class Station(val cloud: Cloud) : JumpEvent
    /** La montgolfière arrive ; [left] rattrapages restants (-1 : sans limite). */
    class Caught(val left: Int) : JumpEvent
    class Over(val moon: Boolean) : JumpEvent
}

internal enum class JumpPhase { READY, PLAY, ZOOM, RIDE, OVER }

internal class JumpWorld(val rules: AgeRules.Jump, seed: Long = 1L) {
    private val rnd = java.util.Random(seed)
    val clouds = ArrayList<Cloud>(); val stars = ArrayList<StarBit>()
    val events = ArrayDeque<JumpEvent>()
    var phase = JumpPhase.READY; private set

    // la grenouille (x, y = plante des pieds)
    var x = 0f; private set
    var y = 0f; private set
    var vx = 0f; private set
    var vy = 0f; private set
    /** Secondes depuis le dernier rebond. */
    var since = 0f; private set
    var best = 0; private set
    var starCount = 0; private set
    /** Étoiles dans le réservoir de la fusée, sur [FUEL]. */
    var fuel = 0; private set
    var saves = rules.saves; private set
    var zoomT = 0f; private set
    /** Rang du dernier nuage touché : retombée plus bas, c'est de là qu'elle repart. */
    private var stood = 0
    private var zoomX = 0f; private var zoomY = 0f; private var zoomTo: Cloud? = null
    /** L'étoile au bout de la langue, et depuis quand elle est sortie. */
    var licked: StarBit? = null; private set
    var lick = 9f; private set
    var rideT = 0f; private set
    var overT = 0f; private set
    var clock = 0f; private set
    private var rideX = 0f; private var rideY = 0f
    private var home: Cloud
    private var built = 0
    private var lastX = 0f; private var forked = false
    /** Où aller : le dernier endroit montré, oublié dès qu'on y est, qu'on se pose plus haut ou que la montgolfière passe. */
    private var target = Float.NaN
    /** Doigt resté posé pendant le rattrapage : il ne compte plus tant qu'il n'a pas bougé ou quitté l'écran. */
    private var stale = Float.NaN

    init {
        home = Cloud(0, 0f, 0f, CloudKind.WIDE, 2.4f, 0f).also { it.visited = true }
        clouds.add(home); grow(8)
    }

    /** Le plus haut nuage atteint : c'est de là qu'on repart. */
    val homeCloud: Cloud get() = home
    /** Le prochain nuage à atteindre ; à une fourche, le plus proche de ce que l'enfant montre. */
    val next: Cloud? get() { val to = if (target.isNaN()) x else target; return clouds.filter { it.step == stood + 1 && it.solid }.minByOrNull { abs(it.x - to) } }
    fun yOf(step: Int) = step * rules.gap

    private fun grow(upTo: Int) {
        while (built < upTo) {
            if (rules.goal > 0 && built >= rules.goal) return
            val s = ++built; val y = yOf(s)
            if (s % STATION == 0) {
                val moon = s == MOON_STEP
                clouds.add(Cloud(s, 0f, y, if (moon) CloudKind.MOON else CloudKind.WIDE, 2.1f, 0f)); lastX = 0f
                continue
            }
            val hard = min(1f, s / 60f)
            val half = rules.half * (1f - 0.22f * hard)
            // jamais plus loin que ce qu'un bond permet, jamais tout à fait au-dessus du précédent
            val reach = 1.5f + 1.1f * hard + (if (rules.magnet >= 1f) 0f else 0.3f)
            var nx = lastX + (if (rnd.nextBoolean()) 1 else -1) * (0.9f + rnd.nextFloat() * (reach - 0.9f))
            if (abs(nx) > FIELD) nx = lastX - (nx - lastX)
            nx = nx.coerceIn(-FIELD, FIELD)
            // avant et après une fourche, au milieu : les deux chemins sont à portée
            if (forked || rules.forks && s > 4 && s % 4 == 1) { nx = (rnd.nextFloat() - 0.5f) * 1.1f; forked = false }
            val fork = rules.forks && s > 4 && s % STATION != 1 && s % 4 == 2
            if (fork) {
                val side = if (rnd.nextBoolean()) 1 else -1
                clouds.add(Cloud(s, side * FORK, y, CloudKind.PLAIN, half, rnd.nextFloat()))
                clouds.add(Cloud(s, -side * FORK, y, CloudKind.PLAIN, half * 0.86f, rnd.nextFloat()))
                // le trésor : trois étoiles en grappe au-dessus du nuage le plus étroit
                for (k in -1..1) stars.add(StarBit((-side * FORK + k * 0.62f).coerceIn(-FIELD, FIELD), y + 1.75f + (if (k == 0) 0.45f else 0f)))
                lastX = side * FORK; forked = true
                continue
            }
            val kind = when {
                s > 5 && s % 9 == 4 && s % 4 != 0 -> CloudKind.SPRING      // (jamais deux rangs sous une fourche : on y retomberait à l'aveugle)
                rules.tricks && s > 6 && rnd.nextFloat() < 0.16f + 0.2f * hard -> CloudKind.MOVING
                rules.tricks && s > 12 && rnd.nextFloat() < 0.14f + 0.16f * hard -> CloudKind.MELTING
                else -> CloudKind.PLAIN
            }
            clouds.add(Cloud(s, nx, y, kind, half, rnd.nextFloat()))
            if (rnd.nextFloat() < 0.5f) stars.add(StarBit((lastX + nx) / 2f + (rnd.nextFloat() - 0.5f) * 0.6f, y - rules.gap * 0.5f + 1.1f))
            lastX = nx
        }
    }

    fun start() { if (phase == JumpPhase.READY) { phase = JumpPhase.PLAY; bounce(rules.gap * HOP) } }
    private fun bounce(height: Float) { vy = sqrt(2f * G * height); since = 0f }

    /** Avance de [dt] secondes ; [finger] : où l'enfant montre (NaN : le doigt est levé). */
    fun step(dt: Float, finger: Float) {
        var left = dt.coerceIn(0f, 0.1f)
        while (left > 0f) { val h = min(left, 1f / 120f); tick(h, finger); left -= h }
    }

    private fun tick(h: Float, finger: Float) {
        clock += h
        for (c in clouds) {
            if (c.hit >= 0f) c.hit += h
            if (c.gone >= 0f) c.gone += h
            if (c.kind == CloudKind.MOVING) c.x = (c.x0 + sin(clock * 1.1f + c.phase * 6.28f) * 1.1f).coerceIn(-FIELD, FIELD)
        }
        for (s in stars) if (s.taken >= 0f) s.taken += h
        since += h; lick += h
        if (finger.isNaN() || abs(finger - stale) > 0.7f) stale = Float.NaN
        when (phase) {
            JumpPhase.READY -> {}
            JumpPhase.PLAY -> play(h, finger)
            JumpPhase.ZOOM -> zoom(h)
            JumpPhase.RIDE -> ride(h)
            JumpPhase.OVER -> { overT += h; settle(h) }
        }
    }

    private fun play(h: Float, finger: Float) {
        if (!finger.isNaN() && stale.isNaN()) target = finger
        zoomTo?.let { target = it.x }                    // en sortant de la fusée, elle se pose toujours sur son nuage
        steer(h)
        vy -= G * h
        val before = y
        y += vy * h
        // la langue part toute seule, une étoile à la fois, à bonne distance
        if (lick >= LICK) stars.filter { it.taken < 0f && abs(it.x - x) < 1.5f && abs(it.y - (y + 1.2f)) < 1.45f }.minByOrNull { abs(it.x - x) + abs(it.y - y - 1.2f) }?.let { take(it); lick = 0f; licked = it; if (fuel < FUEL) fuel++ }
        if (fuel >= FUEL && lick >= LICK && vy > 0f && blast()) return
        if (vy < 0f) for (i in clouds.indices) {
            val c = clouds[i]
            if (!c.solid || before < c.y || y > c.y || abs(x - c.x) > c.half) continue
            land(c); break
        }
        if (y < home.y - FALL) {
            if (saves == 0) { over(false); return }
            if (saves > 0) saves--
            events.addLast(JumpEvent.Caught(saves)); phase = JumpPhase.RIDE; rideT = 0f; rideX = x; rideY = y; vx = 0f; vy = 0f
            target = Float.NaN; stale = finger
        }
    }

    private fun take(s: StarBit) { s.taken = 0f; starCount++; events.addLast(JumpEvent.Star(s.x, s.y)) }

    /** La fusée s'allume, si la route est assez longue devant (jamais plus haut que l'avant-dernier nuage d'une ascension qui finit). */
    private fun blast(): Boolean {
        val top = if (rules.goal > 0) min(best + ZOOM_STEPS, rules.goal - 1) else best + ZOOM_STEPS
        if (top - best < 3) return false
        grow(top + 9); zoomTo = clouds.first { it.step == top }; zoomT = 0f; zoomX = x; zoomY = y; fuel = 0; target = Float.NaN; phase = JumpPhase.ZOOM; events.addLast(JumpEvent.Blast); return true
    }
    private fun zoom(h: Float) {
        zoomT += h; val to = zoomTo!!; val t = (zoomT / ZOOM).coerceIn(0f, 1f); val e = t * t * (3f - 2f * t); val ox = x; val oy = y
        x = zoomX + (to.x - zoomX) * e + 0.7f * sin(t * 12.566f) * (1f - t); y = zoomY + (to.y + 0.7f - zoomY) * e; vx = (x - ox) / h; vy = (y - oy) / h
        for (s in stars) if (s.taken < 0f && s.y < y + 1.6f && s.y > y - 0.6f && abs(s.x - x) < 2.4f) take(s)
        // (le nuage d'arrivée reste à gagner : elle s'y pose pour de bon)
        while (best < to.step - 1 && y > yOf(best + 1)) { best++; home = clouds.first { it.step == best }; home.visited = true; events.addLast(JumpEvent.Zoom(best)) }
        if (t >= 1f) { while (best < to.step - 1) { best++; home = clouds.first { it.step == best } }; phase = JumpPhase.PLAY; vx = 0f; vy = 1.2f; x = to.x; sweep() }
    }
    private fun sweep() { clouds.removeAll { it.y < home.y - 16f }; stars.removeAll { it.y < home.y - 16f } }

    private fun steer(h: Float) {
        // rien de montré : la grenouille rebondit au milieu de son nuage, même s'il voyage
        var goal = if (target.isNaN()) home.x else target
        val n = next
        if (n != null && !target.isNaN()) {
            // le doigt près du bon nuage suffit : la grenouille se recentre dessus, d'autant plus que l'enfant est petit
            val near = (1f - abs(target - n.x) / 2.2f).coerceIn(0f, 1f); goal += (n.x - goal) * near * rules.magnet
        }
        goal = goal.coerceIn(-FIELD - 0.4f, FIELD + 0.4f)
        val want = ((goal - x) * PULL).coerceIn(-MAX_VX, MAX_VX)
        vx += (want - vx) * min(1f, h * GRIP)
        x += vx * h
    }

    private fun land(c: Cloud) {
        stood = c.step; if (zoomTo != null) { zoomTo = null; target = Float.NaN }
        y = c.y; c.hit = 0f
        val fresh = c.step > best
        if (fresh || abs(x - target) < 0.6f) target = Float.NaN      // arrivée : la suite attend un nouveau geste (un doigt resté posé le redonne aussitôt)
        c.visited = true
        if (fresh) {
            best = c.step; home = c
            grow(best + 9); sweep()
        }
        events.addLast(JumpEvent.Land(c, fresh, -vy, abs(x - c.x) / c.half))
        if (rules.goal > 0 && c.step >= rules.goal) { over(true); return }
        if (fresh && c.step % STATION == 0) events.addLast(JumpEvent.Station(c))
        if (c.kind == CloudKind.SPRING && fresh) { events.addLast(JumpEvent.Spring(c)); bounce(rules.gap * 2.45f) }
        else bounce(rules.gap * HOP)
        if (c.kind == CloudKind.MELTING && c.step < best) c.gone = 0f
    }

    /** La montgolfière remonte la grenouille au-dessus du dernier nuage atteint, et la dépose. */
    private fun ride(h: Float) {
        rideT += h
        val t = (rideT / RIDE).coerceIn(0f, 1f); val e = t * t * (3f - 2f * t)
        x = rideX + (home.x - rideX) * e; y = rideY + (home.y + 1.5f - rideY) * e
        vx = 0f
        if (t >= 1f) { phase = JumpPhase.PLAY; vy = 0f; home.gone = -1f }
    }

    private fun over(moon: Boolean) { phase = JumpPhase.OVER; overT = 0f; vx = 0f; if (moon) bounce(0.5f); events.addLast(JumpEvent.Over(moon)) }

    /** Après la fin : petits sauts de joie sur la lune, ou descente tranquille sous le parachute. */
    private fun settle(h: Float) {
        if (rules.goal in 1..best) {
            vy -= G * h; y += vy * h
            if (y < home.y) { y = home.y; bounce(0.55f) }
            x += (home.x - x) * min(1f, h * 5f)
        } else { vy = -0.9f; y += vy * h; x += sin(overT * 1.6f) * 0.5f * h }
    }

    companion object {
        const val G = 14f
        /** Hauteur d'un bond, en écarts entre deux nuages. */
        const val HOP = 1.42f
        const val FIELD = 2.1f
        const val FORK = 1.5f
        /** Vitesse de côté la plus grande, rappel vers l'endroit montré, et promptitude : assez pour le nuage le plus loin, sans à-coup. */
        const val MAX_VX = 4.2f
        const val PULL = 4f
        const val GRIP = 7f
        const val FALL = 3.6f
        const val RIDE = 1.5f
        const val STATION = 10
        const val MOON_STEP = 20
        /** Étoiles pour allumer la fusée, nuages qu'elle dépasse, secondes de vol. */
        const val FUEL = 5; const val ZOOM_STEPS = 8; const val ZOOM = 2.1f
        /** Un aller-retour de langue. */
        const val LICK = 0.26f
    }
}
