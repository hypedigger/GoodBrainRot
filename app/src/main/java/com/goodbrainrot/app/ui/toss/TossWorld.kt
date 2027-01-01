package com.goodbrainrot.app.ui.toss

import com.goodbrainrot.app.data.AgeRules
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// ===========================================================================
// Le grand lancer — les règles, sans aucun dessin (vérifiées par TossWorldTest).
// Un petit tremplin lance une boule de neige en l'air ; un toucher au bon moment et le yéti la frappe. Elle vole, rebondit, roule et
// grossit. Trois lancers, que l'enfant compare. Rien ne presse : sans toucher, la boule retombe et repart.
// ===========================================================================

/** BACK : l'image revient au yéti, la boule attend sur son tremplin ; elle ne saute qu'une fois tout en place. */
internal enum class TossPhase { READY, BACK, WIND, SWING, FLY, STOP, DONE }
internal enum class SpotKind { DRUM, ICE, DRIFT }
/** Quelque chose sur la piste, de [x] à [x] + [len]. */
internal class Spot(val kind: SpotKind, val x: Float, val len: Float) { var hit = -1f }

internal sealed interface TossEvent {
    /** [quality] de 0 à 1 : 1 au moment parfait. */
    class Hit(val quality: Float) : TossEvent
    data object Whiff : TossEvent
    class Bounce(val x: Float, val y: Float, val force: Float) : TossEvent
    class Drum(val spot: Spot) : TossEvent
    class Drift(val spot: Spot) : TossEvent
    data object Puff : TossEvent
    /** La boule dépasse le panneau [number]. */
    class Post(val number: Int) : TossEvent
    class Stop(val number: Int, val farthest: Boolean) : TossEvent
    data object Done : TossEvent
}

/**
 * Passe-plat entre l'écran, qui demande une partie, et le fil de dessin, qui la joue. Chaque partie a son numéro : un
 * départ ne peut pas tomber sur l'ancienne, et ce que l'ancienne raconte encore se reconnaît et s'ignore.
 */
internal class TossDesk {
    private class Ticket(val world: TossWorld, val run: Int)
    private val next = java.util.concurrent.atomic.AtomicReference<Ticket?>()
    /** Dernière partie demandée. */
    @Volatile var asked = 0; private set
    @Volatile private var started = -1
    /** Partie en cours de dessin (fil de dessin). */
    @Volatile var playing = 0; private set

    /** (écran) Nouvelle partie ; [now] : elle part tout de suite, sans l'accueil. */
    fun load(w: TossWorld, now: Boolean) { val run = asked + 1; asked = run; if (now) started = run; next.set(Ticket(w, run)) }
    /** (écran) Fait partir la dernière partie demandée. */
    fun play() { started = asked }
    /** (dessin) La nouvelle partie, s'il y en a une. */
    fun take(): TossWorld? = next.getAndSet(null)?.let { playing = it.run; it.world }
    /** (dessin) La partie en cours a-t-elle reçu son départ ? */
    val go: Boolean get() = started == playing
}

internal class TossWorld(val rules: AgeRules.Toss, seed: Long = 1L, val place: TossPlace = TossPlace.SNOW) {
    private val g = place.g
    val events = ArrayDeque<TossEvent>()
    val throws = ArrayList<Int>()
    /** Où chaque boule s'est arrêtée (un fanion y reste planté). */
    val marks = ArrayList<Float>()
    val spots = ArrayList<Spot>()
    var phase = TossPhase.READY; private set
    /** Secondes dans la phase ; en [TossPhase.WIND], l'instant du lancer en l'air. */
    var t = 0f; private set
    var clock = 0f; private set
    var x = START_X; private set
    var y = BASE_Y; private set
    var vx = 0f; private set
    var vy = 0f; private set
    var radius = R0; private set
    var spin = 0f; private set
    var puffs = 0; private set
    /** Combien de fois la boule a jailli du tremplin ; elle roule : 0 non, 1 sur la neige, 2 sur la glace. */
    var pops = 0; private set
    var rolling = 0; private set
    var quality = 0f; private set
    /** Secondes depuis un coup dans le vide ; négatif = aucun. */
    var whiff = -1f; private set
    private var asked = false
    private var since = 0f
    /** Où en est le retour de l'image au yéti : 0 au départ, 1 arrivée. */
    val travel: Float get() = if (phase == TossPhase.BACK) ((t - since) / (TRAVEL - since)).coerceIn(0f, 1f) else 1f
    private var lastPost = 0
    private var flight = 0f; private var drums = 0

    init {
        val r = java.util.Random(seed); var at = 13f + r.nextFloat() * 3f
        // des trampolines partout : au moins un obstacle sur deux, et toujours le premier
        while (at < place.long) {
            val k = if (!rules.tricks || spots.lastOrNull()?.kind != SpotKind.DRUM || r.nextFloat() < 0.4f) SpotKind.DRUM else if (r.nextBoolean()) SpotKind.ICE else SpotKind.DRIFT
            val len = when (k) { SpotKind.DRUM -> 2.2f; SpotKind.ICE -> 6f; SpotKind.DRIFT -> 2.4f }
            spots.add(Spot(k, at, len)); at += len + 2.6f + r.nextFloat() * 3.4f
        }
    }

    val sweet: Float get() = rules.period * 0.70f
    /** Hauteur de la boule qui jaillit du tremplin, monte et retombe ; à [HIT_Y] pile au bon moment. */
    fun airY(s: Float): Float { val rise = HIT_Y + APEX - BASE_Y; val up = sweet / (1f + kotlin.math.sqrt(APEX / rise)); val k = (s - up) / up; return max(BASE_Y, BASE_Y + rise * (1f - k * k)) }
    /** Personne ne l'a frappée : la boule est retombée sur son tremplin. */
    val down: Boolean get() = phase == TossPhase.WIND && t > 0.3f && y <= BASE_Y + 0.02f
    /** De 1 (loin du bon moment) à 0 (maintenant) : l'anneau qui se referme. */
    val closing: Float get() = ((sweet - t) / sweet).coerceIn(0f, 1f)
    fun distance(): Int = max(1, ((x - START_X) / rules.metre).toInt())

    fun start() { if (phase == TossPhase.READY) { rest(); phase = TossPhase.BACK; t = TRAVEL - 0.7f; since = t } }
    private fun back() { rest(); phase = TossPhase.BACK; t = 0f; since = 0f }
    private fun wind() { rest(); phase = TossPhase.WIND; t = 0f; pops++ }
    private fun rest() { asked = false; whiff = -1f; x = START_X; y = BASE_Y; vx = 0f; vy = 0f; radius = R0; spin = 0f; rolling = 0; puffs = rules.puffs; lastPost = 0; flight = 0f; drums = 0; for (s in spots) s.hit = -1f }

    /** L'enfant touche l'écran. */
    fun tap() {
        when (phase) {
            TossPhase.WIND -> if (whiff < 0f) {
                val e = t - sweet
                if (abs(e) <= rules.window) swing(1f - (abs(e) / rules.window).pow(1.6f) * (1f - rules.floor))
                else if (rules.patient) asked = true                 // trop tôt chez les petits : le yéti attend le bon moment
                else if (t > 0.15f) { whiff = 0f; events.addLast(TossEvent.Whiff) }
            }
            TossPhase.FLY -> if (puffs > 0 && flight > 0.25f && y > ground(x) + radius + 0.25f) {
                puffs--; vy = max(vy, 0f) * 0.5f + 6.6f; vx += 2.2f; events.addLast(TossEvent.Puff)
            }
            else -> {}
        }
    }
    private fun swing(q: Float) { quality = q.coerceIn(0f, 1f); phase = TossPhase.SWING; t = 0f }

    fun step(dt: Float) { var left = dt.coerceIn(0f, 0.1f); while (left > 0f) { val h = min(left, 1f / 120f); tick(h); left -= h } }

    private fun tick(h: Float) {
        clock += h; t += h; for (s in spots) if (s.hit >= 0f) s.hit += h
        when (phase) {
            TossPhase.READY, TossPhase.DONE -> {}
            TossPhase.BACK -> { spin += h; if (t >= TRAVEL + SETTLE) wind() }
            TossPhase.WIND -> {
                y = airY(t); spin += h * 2f
                if (whiff >= 0f) { whiff += h; if (whiff > 1.3f) wind(); return }
                if (asked && t >= sweet - rules.window * 0.5f) { swing(rules.floor + (1f - rules.floor) * 0.4f); return }
                if (t > rules.period) wind()
            }
            TossPhase.SWING -> { val k = min(1f, t / SWING); y += (HIT_Y - y) * k; if (t >= SWING) launch() }
            TossPhase.FLY -> fly(h)
            TossPhase.STOP -> if (t > PAUSE) { if (throws.size >= rules.throws) { phase = TossPhase.DONE; t = 0f; events.addLast(TossEvent.Done) } else back() }
        }
    }
    private fun launch() {
        val v = SPEED * (0.56f + 0.44f * quality); val a = 44f * PI.toFloat() / 180f
        x = START_X; y = HIT_Y; vx = v * cos(a); vy = v * sin(a); phase = TossPhase.FLY; t = 0f; flight = 0f; events.addLast(TossEvent.Hit(quality))
    }

    private fun fly(h: Float) {
        flight += h; rolling = 0; x += vx * h; vy -= g * h; y += vy * h; spin += vx * h / radius
        val base = ground(x); val slope = (ground(x + 0.1f) - ground(x - 0.1f)) / 0.2f; val floor = base + radius * 0.86f
        val on = spots.firstOrNull { val m = if (it.kind == SpotKind.DRUM) GRACE else 0f; x >= it.x - m && x <= it.x + it.len + m }
        if (y <= floor) {
            y = floor; val into = slope * vx - vy                         // vitesse d'enfoncement
            if (on?.kind == SpotKind.DRUM && on.hit !in 0f..0.6f && vx > 1.2f && drums < 3) {
                // trois grands rebonds au plus : sinon la boule irait de trampoline en trampoline jusqu'au bout du monde
                on.hit = 0f; vy = when (drums) { 0 -> max(9.4f, into * 0.85f); 1 -> max(7.6f, into * 0.65f); else -> max(6.2f, into * 0.5f) }; if (drums == 0) vx += 1.2f; drums++; events.addLast(TossEvent.Drum(on)); return }
            if (on?.kind == SpotKind.DRIFT && on.hit < 0f) { on.hit = 0f; vx *= 0.55f; events.addLast(TossEvent.Drift(on)) }
            if (into > 2.2f) { vy = slope * vx + into * 0.50f; vx *= 0.86f; radius = min(R1, radius + 0.07f); events.addLast(TossEvent.Bounce(x, base, min(1f, into / 11f))) }
            else {
                // elle roule, grossit, et finit toujours par s'arrêter
                rolling = if (on?.kind == SpotKind.ICE) 2 else 1
                vy = slope * vx; val drag = if (on?.kind == SpotKind.ICE) 0.5f else 2.6f + 0.6f * max(0f, flight - 8f)
                vx -= (drag + g * 0.35f * slope) * h; radius = min(R1, radius + vx * h * 0.014f)
                if (vx < 0.25f) { vx = 0f; vy = 0f; rolling = 0; stop(); return }
            }
        }
        val n = distance() / rules.posts * rules.posts
        if (n > lastPost) { var p = lastPost + rules.posts; while (p <= n) { events.addLast(TossEvent.Post(p)); p += rules.posts }; lastPost = n }
    }
    private fun stop() {
        val n = distance(); val far = throws.isNotEmpty() && n > throws.max(); throws.add(n); marks.add(x); phase = TossPhase.STOP; t = 0f; events.addLast(TossEvent.Stop(n, far))
    }

    companion object {
        const val SPEED = 17.5f; const val START_X = 1.35f; const val HIT_Y = 1.25f; const val APEX = 2.4f; const val BASE_Y = 0.55f
        const val R0 = 0.42f; const val R1 = 1.25f; const val SWING = 0.13f; const val PAUSE = 2.2f
        /** Retour de l'image au yéti, puis un temps de repos avant que la boule ne saute. */
        const val TRAVEL = 1.25f; const val SETTLE = 0.55f
        /** Le bord d'un trampoline renvoie aussi. */
        const val GRACE = 0.45f
        const val PERIOD_X = 48f
        /** Relief de la piste, plat aux pieds du yéti, et qui se répète tous les [PERIOD_X]. */
        fun ground(x: Float): Float { val a = x * 2f * PI.toFloat() / PERIOD_X; return 0.42f * (1f - cos(a * 2f)) - 0.20f * (1f - cos(a * 5f)) + 0.12f * (1f - cos(a * 3f)) }
    }
}
