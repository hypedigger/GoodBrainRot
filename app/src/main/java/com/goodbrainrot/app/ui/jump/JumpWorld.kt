package com.goodbrainrot.app.ui.jump

import com.goodbrainrot.app.data.AgeRules
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Saut vers les étoiles — les règles, sans aucun dessin (vérifiées par JumpWorldTest).
// La grenouille rebondit toute seule ; l'enfant montre du doigt où elle doit aller. Les nuages portent les nombres dans
// l'ordre. Qui tombe est rattrapé par la montgolfière et repart du dernier nuage atteint.
// ===========================================================================

internal enum class CloudKind { PLAIN, WIDE, MOVING, MELTING, SPRING, MOON }

/** Un nuage. [step] : son rang dans l'ascension ; [number] : ce qui est écrit dessus. [right] faux : le mauvais nombre d'une fourche. */
internal class Cloud(val step: Int, val number: Int, val x0: Float, val y: Float, val kind: CloudKind, val right: Boolean, val half: Float, val phase: Float) {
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
    /** Posée sur un nuage ; [fresh] : jamais atteint avant. */
    class Land(val cloud: Cloud, val fresh: Boolean) : JumpEvent
    /** Nuage au mauvais nombre : il s'évapore. */
    class Wrong(val cloud: Cloud) : JumpEvent
    class Star(val x: Float, val y: Float) : JumpEvent
    class Spring(val cloud: Cloud) : JumpEvent
    class Station(val cloud: Cloud) : JumpEvent
    /** La montgolfière arrive ; [left] rattrapages restants (-1 : sans limite). */
    class Caught(val left: Int) : JumpEvent
    class Over(val moon: Boolean) : JumpEvent
}

internal enum class JumpPhase { READY, PLAY, RIDE, OVER }

internal class JumpWorld(val rules: AgeRules.Jump, val count: Int = 1, seed: Long = 1L) {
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
    var saves = rules.saves; private set
    var rideT = 0f; private set
    var overT = 0f; private set
    var clock = 0f; private set
    private var rideX = 0f; private var rideY = 0f
    private var home: Cloud
    private var built = 0
    private var lastX = 0f
    /** Où aller : le dernier endroit montré, oublié dès qu'on y est, qu'on se pose plus haut ou que la montgolfière passe. */
    private var target = Float.NaN
    /** Doigt resté posé pendant le rattrapage : il ne compte plus tant qu'il n'a pas bougé ou quitté l'écran. */
    private var stale = Float.NaN

    init {
        home = Cloud(0, 0, 0f, 0f, CloudKind.WIDE, true, 2.4f, 0f).also { it.visited = true }
        clouds.add(home); grow(8)
    }

    /** Le plus haut nuage atteint : c'est de là qu'on repart. */
    val homeCloud: Cloud get() = home
    /** Le prochain nuage à atteindre (celui du bon nombre). */
    val next: Cloud? get() = clouds.firstOrNull { it.step == best + 1 && it.right && it.solid }
    fun yOf(step: Int) = step * rules.gap

    private fun grow(upTo: Int) {
        while (built < upTo) {
            if (rules.goal > 0 && built >= rules.goal) return
            val s = ++built; val y = yOf(s)
            if (s % STATION == 0) {
                val moon = s == MOON_STEP
                clouds.add(Cloud(s, s * count, 0f, y, if (moon) CloudKind.MOON else CloudKind.WIDE, true, 2.1f, 0f)); lastX = 0f
                continue
            }
            val hard = min(1f, s / 60f)
            val half = rules.half * (1f - 0.22f * hard)
            // jamais plus loin que ce qu'un bond permet, jamais tout à fait au-dessus du précédent
            val reach = 1.5f + 1.1f * hard + (if (rules.magnet >= 1f) 0f else 0.3f)
            var nx = lastX + (if (rnd.nextBoolean()) 1 else -1) * (0.9f + rnd.nextFloat() * (reach - 0.9f))
            if (abs(nx) > FIELD) nx = lastX - (nx - lastX)
            nx = nx.coerceIn(-FIELD, FIELD)
            val fork = rules.forks && s > 4 && s % STATION != 1 && s % 4 == 2
            if (fork) {
                val side = if (rnd.nextBoolean()) 1 else -1
                val wrong = s * count + (if (rnd.nextBoolean()) 1 else -1) * (if (count == 1) 2 + rnd.nextInt(2) else 1)
                clouds.add(Cloud(s, s * count, side * FORK, y, CloudKind.PLAIN, true, half, rnd.nextFloat()))
                clouds.add(Cloud(s, max(0, wrong), -side * FORK, y, CloudKind.PLAIN, false, half, rnd.nextFloat()))
                lastX = side * FORK
                continue
            }
            val kind = when {
                s > 5 && s % 9 == 4 && s % 4 != 0 -> CloudKind.SPRING      // (jamais deux rangs sous une fourche : on y retomberait à l'aveugle)
                rules.tricks && s > 6 && rnd.nextFloat() < 0.16f + 0.2f * hard -> CloudKind.MOVING
                rules.tricks && s > 12 && rnd.nextFloat() < 0.14f + 0.16f * hard -> CloudKind.MELTING
                else -> CloudKind.PLAIN
            }
            clouds.add(Cloud(s, s * count, nx, y, kind, true, half, rnd.nextFloat()))
            if (rnd.nextFloat() < 0.6f) stars.add(StarBit((lastX + nx) / 2f + (rnd.nextFloat() - 0.5f) * 0.6f, y - rules.gap * 0.5f + 1.1f))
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
        since += h
        if (finger.isNaN() || abs(finger - stale) > 0.7f) stale = Float.NaN
        when (phase) {
            JumpPhase.READY -> {}
            JumpPhase.PLAY -> play(h, finger)
            JumpPhase.RIDE -> ride(h)
            JumpPhase.OVER -> { overT += h; settle(h) }
        }
    }

    private fun play(h: Float, finger: Float) {
        if (!finger.isNaN() && stale.isNaN()) target = finger
        steer(h)
        vy -= G * h
        val before = y
        y += vy * h
        for (s in stars) if (s.taken < 0f && abs(s.x - x) < 0.75f && abs(s.y - (y + 0.8f)) < 0.95f) { s.taken = 0f; starCount++; events.addLast(JumpEvent.Star(s.x, s.y)) }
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
        y = c.y; c.hit = 0f
        if (!c.right) { c.gone = 0f; bounce(rules.gap * 0.62f); events.addLast(JumpEvent.Wrong(c)); return }
        val fresh = c.step > best
        if (fresh || abs(x - target) < 0.6f) target = Float.NaN      // arrivée : la suite attend un nouveau geste (un doigt resté posé le redonne aussitôt)
        c.visited = true
        if (fresh) {
            best = c.step; home = c
            // les fausses pistes déjà dépassées s'en vont
            for (d in clouds) if (!d.right && d.step <= best && d.solid) d.gone = 0f
            grow(best + 9)
            clouds.removeAll { it.y < c.y - 16f }; stars.removeAll { it.y < c.y - 16f }
        }
        events.addLast(JumpEvent.Land(c, fresh))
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
    }
}
