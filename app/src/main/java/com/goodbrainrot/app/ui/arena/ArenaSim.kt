package com.goodbrainrot.app.ui.arena

import com.goodbrainrot.app.ui.forest.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

// ===========================================================================
// Un match, pas à pas (60 par seconde), sans Android ni dessin : la scène 3D ne fait que montrer ce qui se passe ici,
// et les tests en jouent des milliers. Les compagnons se débrouillent seuls ; l'enfant, lui, saute et lance les pouvoirs.
// ===========================================================================

internal enum class Act {
    READY, WINDUP, STRIKE, BACK,
    HOP, LAND,
    /** Touché ; a raté son coup et roule par terre ; fait son numéro ; subit celui de l'autre. */
    HIT, TUMBLE, CAST, TAKEN,
    /** Occupé après un pouvoir : danse, dodo, vertige… (voir [Fighter.held]). */
    HELD,
    OUT, CHEER
}

/** Justesse d'un geste. */
internal enum class Timing { AUTO, OK, GOOD, PERFECT }

internal class Fighter(val side: Int, val b: Boxer) {
    var act = Act.READY; var t = 0f
    /** Décalage le long du rond (m) et hauteur du saut ; [side] -1 à gauche, +1 à droite. */
    var x = 0f; var vx = 0f; var y = 0f
    var laugh = 0f; var energy = 0f
    /** Pouvoir en cours ou à venir. */
    var turn = 0
    val power: Power get() = b.powers[turn % b.powers.size].first
    val level: Int get() = b.powers[turn % b.powers.size].second
    var cast: Power = b.powers[0].first; var castLevel = 1; var timing = Timing.OK; var castHit = false
    /** Depuis quand le pouvoir est prêt (-1 : il ne l'est pas). */
    var ready = -1f
    var asked: Timing? = null
    var wait = 1f
    var held: Power? = null; var hold = 0f
    /** Sauts faits pour rien d'affilée : on s'essouffle. */
    var idle = 0
    var perfect = 0; var bonks = 0; var stars = 0
    /** Rival : quand il compte sauter (secondes avant le coup, ou -1). */
    var plan = -1f; var planFor = -1
    var landFor = 0.2f
    /** Vrai si le saut en cours a déjà évité quelque chose. */
    var saved = false
    /** Contre-attaque offerte par un saut réussi. */
    var bonus = 1f
    fun to(a: Act) { act = a; t = 0f }
    /** En l'air : rien ne le touche. */
    val safe: Boolean get() = act == Act.HOP && t in ArenaSim.AIR0..ArenaSim.AIR1
}

internal enum class Ev { WINDUP, SWING, BONK, DODGE, HOP, LAND, READY, CAST, POWER, SOFTENED, WAKE, FLAT, HELD, OUT, FAR }

internal class ArenaEvent(val type: Ev, val side: Int, val value: Float = 0f, val power: Power? = null, val timing: Timing = Timing.OK)

/**
 * [a] : le compagnon de l'enfant (à gauche) ; [b] : le rival. [window] élargit les fenêtres de justesse des petits.
 */
internal class ArenaSim(a: Boxer, b: Boxer, seed: Long, private val window: Float = 1f) {
    val me = Fighter(-1, a); val foe = Fighter(1, b)
    val both = arrayOf(me, foe)
    private val rnd = Random(seed)
    var time = 0f; private set
    /** Le premier qui s'envole ; null tant que le match dure. */
    var out: Fighter? = null; private set
    var after = 0f; private set
    val events = ArrayDeque<ArenaEvent>()
    private var strikes = 0

    init { me.wait = 0.9f + 0.5f * rnd.nextFloat(); foe.wait = 1.7f + 0.5f * rnd.nextFloat() }

    fun other(f: Fighter) = if (f === me) foe else me
    private fun say(e: Ev, f: Fighter, v: Float = 0f, p: Power? = null, t: Timing = Timing.OK) { events.addLast(ArenaEvent(e, f.side, v, p, t)) }

    // ------------------------------------------------------------------ ce que fait l'enfant
    /** Secondes avant le prochain contact qui menace [f], ou -1 : le coup du rival, ou son pouvoir. */
    fun threat(f: Fighter): Float {
        val o = other(f)
        return when {
            out != null -> -1f
            o.act == Act.WINDUP -> max(0f, o.b.windup - o.t) + REACH
            o.act == Act.STRIKE && o.t < REACH -> REACH - o.t
            o.act == Act.CAST && !o.castHit -> max(0f, o.cast.hit - o.t)
            else -> -1f
        }
    }
    fun canHop(f: Fighter) = out == null && (f.act == Act.READY || f.act == Act.BACK || f.act == Act.WINDUP || (f.act == Act.HIT && f.t > 0.25f))

    fun hop(f: Fighter = me): Boolean {
        if (!canHop(f)) return false
        val d = threat(f)
        if (d < 0f || d > HOPT * 1.6f) f.idle++ else f.idle = 0
        f.saved = false; f.to(Act.HOP); say(Ev.HOP, f); return true
    }

    /** Place de l'anneau qui se referme sur le bouton du pouvoir : 1 grand … 0 refermé (l'instant parfait). */
    fun ring(f: Fighter = me): Float = if (f.ready < 0f) 1f else 1f - (f.ready % RING) / RING
    fun timing(f: Fighter = me): Timing {
        val p = f.ready % RING; val d = min(p, RING - p).let { if (f.ready < RING / 2f) RING - p else it }
        return if (d < 0.13f * window) Timing.PERFECT else if (d < 0.30f * window) Timing.GOOD else Timing.OK
    }
    fun power(f: Fighter = me): Boolean {
        if (out != null || f.ready < 0f || f.asked != null) return false
        f.asked = timing(f); return true
    }
    /** Un seul gros bouton : il saute s'il y a danger, sinon il lance le pouvoir prêt. */
    fun act(): Boolean { val d = threat(me); return if (d in 0f..0.75f && canHop(me)) hop() else if (power()) true else d >= 0f && hop() }

    // ------------------------------------------------------------------ le temps passe
    fun step(dt: Float) {
        time += dt
        if (out != null) { after += dt; for (f in both) { f.t += dt; body(f, dt) }; return }
        for (f in both) { f.t += dt; gain(f, dt) }
        for (f in both) brain(f)
        for (f in both) if (out == null) act(f, dt)
        for (f in both) body(f, dt)
        // passé un bon moment, le fou rire gagne tout le monde : un match reste toujours sous la minute
        if (time > LATE && out == null) {
            for (f in both) f.laugh += dt * 0.022f * (1f + (time - LATE) * 0.16f)
            val f = if (me.laugh >= foe.laugh) me else foe
            if (f.laugh >= 1f) leave(f)
        }
    }

    private fun gain(f: Fighter, dt: Float) {
        if (f.act == Act.CAST || f.act == Act.HELD) return
        if (f.energy < 1f) {
            f.energy = min(1f, f.energy + dt * 0.078f * f.b.wit)
            if (f.energy >= 1f) { f.ready = 0f; say(Ev.READY, f) }
        } else if (f.act != Act.TAKEN && other(f).act != Act.CAST) f.ready += dt
        // l'enfant regarde sans toucher : le compagnon finit par se lancer tout seul, un peu moins fort
        if (f === me && f.ready > 3.6f && f.asked == null) f.asked = Timing.AUTO
    }
    private fun charge(f: Fighter, k: Float) { if (f.act != Act.CAST && f.energy < 1f) { f.energy = min(1f, f.energy + k * f.b.wit); if (f.energy >= 1f) { f.ready = 0f; say(Ev.READY, f) } } }

    /** Chacun saute parfois de lui-même au dernier moment ; le rival, lui, lance aussi ses pouvoirs, plus ou moins bien. */
    private fun brain(f: Fighter) {
        val d = threat(f)
        if (d >= 0f && f.planFor != strikes) { f.planFor = strikes; f.plan = if (rnd.nextFloat() < f.b.reflex) 0.12f + 0.22f * rnd.nextFloat() else -1f }
        if (f.plan > 0f && d in 0f..f.plan) { hop(f); f.plan = -1f }
        if (f === foe && f.ready >= 0f && f.asked == null && f.ready > 0.8f + (f.planFor % 3) * 0.5f) {
            val q = f.b.aim + 0.35f * (rnd.nextFloat() - 0.5f)
            f.asked = if (q > 0.80f) Timing.PERFECT else if (q > 0.45f) Timing.GOOD else Timing.OK
        }
    }

    private fun act(f: Fighter, dt: Float) {
        val o = other(f)
        when (f.act) {
            Act.READY -> {
                f.wait -= dt
                if (f.asked != null && free(o)) cast(f)
                else if (f.wait <= 0f && free(o) && o.asked == null) { strikes++; f.to(Act.WINDUP); say(Ev.WINDUP, f) }
            }
            Act.WINDUP -> if (f.t >= f.b.windup) { f.to(Act.STRIKE); f.castHit = false; say(Ev.SWING, f) }
            Act.STRIKE -> {
                if (!f.castHit && f.t >= REACH) { f.castHit = true; contact(f, o) }
                if (f.act == Act.STRIKE && f.t >= 0.40f) f.to(Act.BACK)
            }
            Act.BACK -> if (f.t >= 0.34f) rest(f)
            Act.HOP -> if (f.t >= HOPT) {
                say(Ev.LAND, f); f.landFor = if (f.saved) 0.06f else (0.14f + 0.16f * max(0, f.idle - 1)).coerceAtMost(0.46f); f.to(Act.LAND)
            }
            Act.LAND -> if (f.t >= f.landFor) f.to(Act.READY)
            Act.HIT -> if (f.t >= 0.46f) f.to(Act.READY)
            Act.TUMBLE -> if (f.t >= 1.05f) rest(f)
            Act.CAST -> {
                if (!f.castHit && f.t >= f.cast.hit) { f.castHit = true; land(f, o) }
                if (f.act == Act.CAST && f.t >= f.cast.dur) {
                    if (o.act == Act.TAKEN) { if (o.hold > 0f) { o.to(Act.HELD); say(Ev.HELD, o, o.hold, o.held) } else o.to(Act.READY) }
                    f.turn++; f.to(Act.READY); f.wait = 0.45f; o.wait = max(o.wait, 0.7f)
                }
            }
            Act.HELD -> if (f.t >= f.hold) wake(f)
            else -> {}
        }
    }
    private fun rest(f: Fighter) { f.to(Act.READY); f.bonus = 1f; f.wait = (1.15f + 0.75f * rnd.nextFloat()) / f.b.haste }
    /** L'autre peut recevoir un coup ou un numéro. */
    private fun free(o: Fighter) = o.act == Act.READY || o.act == Act.HOP || o.act == Act.LAND || o.act == Act.TUMBLE || o.act == Act.HELD || o.act == Act.HIT || o.act == Act.BACK
    private fun wake(f: Fighter) { say(Ev.WAKE, f, 0f, f.held); f.held = null; f.hold = 0f; f.to(Act.READY); f.wait = max(f.wait, 0.5f) }

    /** Celui qui rit déjà beaucoup est un peu épargné : les matchs restent serrés sans que la justesse perde son prix. */
    private fun fair(f: Fighter, o: Fighter) = 1f - 0.62f * (o.laugh - f.laugh).coerceIn(-0.6f, 0.6f)

    private fun contact(f: Fighter, o: Fighter) {
        if (o.safe) {
            // sauté ! l'attaquant part en roulade, l'autre prend de l'élan
            val just = o.t < 0.30f * window
            f.to(Act.TUMBLE); f.bonus = 1f; o.saved = true; o.idle = 0; o.perfect++; o.wait = 0.05f; o.bonus = if (just) 1.22f else 1.08f
            charge(o, if (just) 0.12f else 0.07f); say(Ev.DODGE, o, if (just) 1f else 0f); return
        }
        val k = BONK * f.b.punch / o.b.soft * f.bonus * fair(f, o) * (0.90f + 0.20f * rnd.nextFloat())
        f.bonks++; f.bonus = 1f; charge(f, 0.09f); charge(o, 0.075f)
        if (o.act == Act.HELD) wake(o)
        o.to(Act.HIT); o.vx += f.side * -1f * 1.5f; say(Ev.BONK, o, k); tickle(o, k)
    }

    private fun cast(f: Fighter) {
        f.timing = f.asked!!; f.asked = null; f.ready = -1f; f.energy = 0f; f.cast = f.power; f.castLevel = f.level; f.castHit = false
        if (f.timing == Timing.PERFECT) f.stars++
        strikes++; f.to(Act.CAST); say(Ev.CAST, f, 0f, f.cast, f.timing)
        val o = other(f); if (o.act == Act.HELD || o.act == Act.TUMBLE || o.act == Act.HIT || o.act == Act.BACK) { o.held = null; o.to(Act.READY) }
    }
    private fun land(f: Fighter, o: Fighter) {
        val q = when (f.timing) { Timing.PERFECT -> 1.32f; Timing.GOOD -> 1.12f; Timing.OK -> 0.92f; Timing.AUTO -> 0.96f }
        val dodged = o.safe
        if (dodged) { o.saved = true; o.idle = 0; o.perfect++ }
        val k = f.cast.laugh * q * (0.9f + 0.10f * f.castLevel) * (0.6f + 0.4f * f.b.punch) * fair(f, o) * (if (dodged) 0.45f else 1f)
        o.held = f.cast; o.hold = if (dodged) 0f else f.cast.hold
        f.laugh = max(0f, f.laugh - f.cast.calm * q)
        if (!dodged) { o.to(Act.TAKEN); charge(o, 0.10f) }
        say(Ev.POWER, o, k, f.cast, f.timing); if (dodged) say(Ev.SOFTENED, o)
        tickle(o, k)
    }
    private fun tickle(o: Fighter, k: Float) { o.laugh += k; if (o.laugh >= 1f) leave(o) }
    private fun leave(o: Fighter) { o.laugh = 1f; out = o; after = 0f; say(Ev.OUT, o); o.to(Act.OUT); val w = other(o); if (w.act != Act.CAST) w.to(Act.CHEER) }

    /** Position : un ressort ramène chacun à sa marque ; l'attaquant fonce jusqu'à l'autre. */
    private fun body(f: Fighter, dt: Float) {
        val dash = when (f.act) { Act.STRIKE -> if (f.t < 0.24f) 1f else 0.35f; Act.WINDUP -> -0.22f * min(1f, f.t * 4f); Act.TUMBLE -> max(0f, 0.9f - f.t * 0.9f); else -> 0f }
        val aim = -f.side * dash * DASH
        val stiff = if (f.act == Act.STRIKE) 420f else 60f
        f.vx += ((aim - f.x) * stiff - f.vx * (if (f.act == Act.STRIKE) 26f else 11f)) * dt; f.x += f.vx * dt
        f.x = f.x.coerceIn(-0.9f, 0.9f)
        f.y = if (f.act == Act.HOP) { val u = (f.t / HOPT).coerceIn(0f, 1f); 0.92f * 4f * u * (1f - u) } else 0f
    }

    val done: Boolean get() = out != null
    val won: Boolean get() = out === foe
    /** De combien l'enfant a gagné (0 : d'un cheveu … 1). */
    val margin: Float get() = abs(me.laugh - foe.laugh).coerceIn(0f, 1f)
    /** Les bravos du public : chaque beau geste compte, gagné ou perdu. */
    val bravos: Int get() = me.perfect * 10 + me.stars * 15 + me.bonks * 2 + (if (won) 25 else 10)

    companion object {
        const val STEP = 1f / 60f
        /** Durée du saut, et moments où l'on est vraiment en l'air. */
        const val HOPT = 0.62f; const val AIR0 = 0.05f; const val AIR1 = 0.52f
        /** Du début du coup au contact. */
        const val REACH = 0.17f
        const val RING = 1.35f
        const val BONK = 0.108f
        const val DASH = 0.62f
        /** Au-delà (s), le fou rire devient contagieux. */
        const val LATE = 27f
    }
}
