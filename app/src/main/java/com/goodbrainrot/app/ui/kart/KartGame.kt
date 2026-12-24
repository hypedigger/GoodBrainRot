package com.goodbrainrot.app.ui.kart

import com.goodbrainrot.app.ui.VResult
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

// ===========================================================================
// Vroum 3D — LES RÈGLES (aucune dépendance Android : KartGameTest joue des centaines de courses sur JVM).
//
// Mêmes habitudes que les courses de Vroum : trois voies, une tape ou un glissement pour changer, BOOST, SAUT, des boîtes
// « ? » dont la roulette s'arrête sur un objet. Ici l'objet attend dans sa case et se LANCE d'une tape ; en Facile il part
// tout seul au bout d'un moment, et un pilote automatique discret évite les obstacles quand l'enfant ne touche à rien.
// Tout le hasard vient de [seed] : même graine, mêmes gestes, même course.
// ===========================================================================

/** Ce que donnent les boîtes. */
internal enum class KItem { NONE, BALL, JELLY, BUBBLE, MAGNET, STAR }

/** Réglages d'un niveau. [spin] : durée d'une toupie ; [assist] : pilotage aidé ; [hit] : les rivaux visent aussi l'enfant. */
internal class KTune(val speed: Float, val skill: Float, val spread: Float, val spin: Float, val assist: Boolean, val hit: Float, val gums: Int, val catchUp: Float, val wait: Float)
internal val KTUNES = listOf(
    KTune(18.5f, 0.975f, 0.05f, 0.7f, true, 0f, 4, 0.14f, 0.20f),
    KTune(22.5f, 1.00f, 0.05f, 1.0f, false, 0.35f, 7, 0.11f, 0.10f),
    KTune(26.5f, 1.04f, 0.045f, 1.2f, false, 0.8f, 10, 0.08f, 0.05f),
)

/** Un concurrent. [veh] = indice dans VEHICLES ; [animal] = pilote (KartModels). */
internal class Kart(val id: Int, val veh: Int, val animal: Int, val top: Float, val accel: Float, val weight: Float) {
    val me: Boolean get() = id == 0
    /** mètres parcourus depuis la ligne (négatif sur la grille), écart latéral, hauteur au-dessus de la route */
    var s = 0f; var lat = 0f; var h = 0f
    var v = 0f; var latV = 0f; var vh = 0f
    var lane = 1
    /** boost : [boost] niveaux pleins (0..3), [boostT] temps de feu restant, [padT] élan d'un accélérateur */
    var boost = 1f; var boostT = 0f; var padT = 0f
    var spinT = 0f; var spinMax = 1f; var bubbleT = 0f; var starT = 0f; var magnetT = 0f
    var item = KItem.NONE; var itemT = 0f; var roulette = 0f; var next = KItem.NONE
    /** figure en l'air (tour complet), glissade dans les virages (-1..1), écrasement à l'atterrissage : pour l'image */
    var trick = 0f; var trickOn = false; var drift = 0f; var squash = 0f; var bump = 0f
    var place = 1; var time = 0f
    internal var think = 0f; internal var burstIn = 3f; internal var useIn = 0f; internal var aim = 0f
    val air: Boolean get() = h > 0.02f
    val fast: Boolean get() = boostT > 0f || padT > 0f || starT > 0f
    val spinning: Boolean get() = spinT > 0f
}

/** Une chose posée sur la piste (même endroit à chaque tour). [off] > 0 : prise, elle revient dans autant de secondes. */
internal class KObj(val kind: Int, val s: Float, val lat: Float, val h: Float, var off: Float = 0f, var gone: Boolean = false) {
    companion object { const val COIN = 0; const val BOX = 1; const val GUM = 2; const val PAD = 3; const val RAMP = 4; const val JELLY = 5 }
    var pop = 0f
}

/** Balle lancée : file sur la route, vire de voie vers sa cible, et éclate en confettis. */
internal class KBall(val from: Int, var s: Float, var lat: Float, var target: Int, var t: Float) { var h = 0.6f }

internal enum class KEvent { COUNT, GO, COIN, BOX, ITEM, THROW, HIT, POP, BUMP, JUMP, LAND, TRICK, BOOST, PAD, STAR, LAP, FINAL, UP, FINISH, ROCKET, EMPTY, MAGNET }

internal class KartGame(val track: KartTrack, vehicle: Int, val diff: Int, seed: Long, specs: List<IntArray> = emptyList()) {
    companion object {
        const val KARTS = 8
        const val SEG = 4                    // niveaux de la jauge de boost
        const val BOOST_S = 2.0f; const val BOOST_MUL = 1.38f
        const val COUNT_S = 3.6f
        const val ROCKET_WINDOW = 0.8f
        const val GRAV = 21f
        const val STAR_S = 6f; const val MAGNET_S = 8f; const val BUBBLE_S = 14f
        private const val HALF_LEN = 1.35f
    }
    private val rnd = Random(seed)
    val tune = KTUNES[diff.coerceIn(0, 2)]
    val laps = track.layout.laps
    val goal = track.length * laps
    val karts: List<Kart>
    val me: Kart get() = karts[0]
    val objs = ArrayList<KObj>()
    val balls = ArrayList<KBall>()

    /** décompte avant le départ, puis temps de course */
    var countT = COUNT_S; var raceT = 0f; var clock = 0f
    val started: Boolean get() = countT <= 0f
    var finished = false; var overT = 0f
    var coins = 0; var hits = 0; var bestPlace = KARTS; var rocket = false; var tricks = 0
    val lap: Int get() = (max(0f, me.s) / track.length).toInt().coerceAtMost(laps - 1)
    val place: Int get() = me.place
    val results = ArrayList<VResult>()

    @Volatile var paused = false
    private val inbox = ArrayDeque<Int>()                     // gestes venus de l'interface
    private val outbox = ArrayDeque<Pair<KEvent, Int>>()      // événements pour les sons et les messages
    fun moveLane(d: Int) = send(if (d < 0) 0 else 1)
    fun tapBoost() = send(2)
    fun tapJump() = send(3)
    fun tapItem() = send(4)
    private fun send(a: Int) { synchronized(inbox) { if (inbox.size < 8) inbox.addLast(a) } }
    fun poll(): Pair<KEvent, Int>? = synchronized(outbox) { outbox.removeFirstOrNull() }
    private fun ev(e: KEvent, n: Int = 0) { synchronized(outbox) { if (outbox.size < 60) outbox.addLast(e to n) } }

    private var lastCount = 4; private var pressedAt = -9f; private var lateT = 0f; private var handsOff = 9f; private var lastPlace = KARTS; private var slowT = 0f

    init {
        // la grille : l'enfant part de la quatrième ligne, au milieu (il a tout le monde à doubler, et rien derrière qui pousse)
        val others = (0 until 12).filter { it != vehicle }.shuffled(rnd)
        val order = (1 until KARTS).toList()
        karts = List(KARTS) { i ->
            val sp = specs.getOrNull(if (i == 0) vehicle else others[i - 1])
            val veh = if (i == 0) vehicle else others[i - 1]
            // les écarts entre bolides comptent, sans jamais condamner un choix : ± 3 % de vitesse
            val own = if (sp == null) 0f else (sp[0] - 3) * 0.013f
            val top = if (i == 0) tune.speed * (1f + own) else tune.speed * (tune.skill + (order.indexOf(i) / 6f - 0.5f) * 2f * tune.spread)
            Kart(i, veh, 0, top, if (sp == null) 1f else 0.85f + sp[1] * 0.05f, if (sp == null) 3f else sp[2].toFloat())
        }
        for (k in karts) {
            val slot = if (k.me) KARTS - 1 else order.reversed().indexOf(k.id)      // les plus rapides partent devant
            k.lane = if (k.me) 1 else (slot * 2 + slot / 3) % 3
            k.s = -4f - slot * 3.1f; k.lat = latOf(k.lane); k.place = slot + 1
            k.burstIn = 4f + rnd.nextFloat() * 7f; k.think = rnd.nextFloat()
        }
        place()
        rank()
    }

    fun latOf(lane: Int) = (lane - 1) * KartTrack.LANE

    /** Pose la piste : d'abord ce que dit le circuit, puis des files de pièces et les bonbons à éviter. */
    private fun place() {
        val used = ArrayList<IntRange>()
        for (f in track.layout.feats.split(" ")) {
            if (f.isEmpty()) continue
            val at = f.substring(1).toFloat()
            when (f[0]) {
                '?' -> { for (l in 0..2) objs.add(KObj(KObj.BOX, at, latOf(l), 0.95f)); used.add(at.toInt() - 8..at.toInt() + 6) }
                'T' -> { objs.add(KObj(KObj.PAD, at, latOf(rnd.nextInt(3)), 0f)); used.add(at.toInt() - 12..at.toInt() + 8) }
                'R' -> { val lane = rnd.nextInt(3); objs.add(KObj(KObj.RAMP, at, latOf(lane), 0f)); used.add(at.toInt() - 14..at.toInt() + 34)
                    for (k in 0 until 5) { val u = k / 4f; objs.add(KObj(KObj.COIN, at + 5f + k * 4.6f, latOf(lane), 1.6f + 2.4f * 4f * u * (1f - u) * 0.62f)) } }
            }
        }
        fun clear(a: Int, b: Int) = used.none { it.first <= b && it.last >= a } && (a..b).none { track.freeAt(it.toFloat()) }
        // bonbons : jamais dans un looping, ni près d'autre chose ; une seule voie prise à la fois
        var n = 0; var tries = 0
        while (n < tune.gums && tries++ < 400) {
            val at = 60 + rnd.nextInt(max(1, track.n - 80))
            if (!clear(at - 11, at + 11)) continue
            objs.add(KObj(KObj.GUM, at.toFloat(), latOf(rnd.nextInt(3)), 0f)); used.add(at - 11..at + 11); n++
        }
        // pièces : des files de cinq ou six, parfois en diagonale d'une voie à l'autre ; elles passent dans les loopings
        var at = 34
        while (at < track.n - 20) {
            val len = 5 + rnd.nextInt(2); val end = at + (len - 1) * 3
            if (used.none { it.first <= end && it.last >= at }) {
                val l0 = rnd.nextInt(3); val l1 = if (rnd.nextInt(3) == 0) (l0 + (if (rnd.nextBoolean()) 1 else -1)).coerceIn(0, 2) else l0
                for (k in 0 until len) { val u = k / (len - 1f); val e = u * u * (3f - 2f * u); objs.add(KObj(KObj.COIN, at + k * 3f, latOf(l0) + (latOf(l1) - latOf(l0)) * e, 0.95f)) }
                at = end + 32 + rnd.nextInt(24)
            } else at += 6
        }
    }

    // ------------------------------------------------------------------ une image de jeu
    fun update(dt0: Float) {
        val dt = dt0.coerceIn(0f, 0.05f)
        if (paused || dt <= 0f) return
        clock += dt
        if (!started) {
            val before = countT; countT -= dt
            val c = kotlin.math.ceil(countT.coerceAtLeast(0f)).toInt()
            if (c in 1..3 && c < lastCount) { lastCount = c; ev(KEvent.COUNT, c) }
            gestures()
            if (countT <= 0f && before > 0f) { ev(KEvent.GO); if (clock - pressedAt < ROCKET_WINDOW) rocketGo() else lateT = 0.35f }
        } else {
            raceT += dt; lateT -= dt
            gestures()
        }
        handsOff += dt
        for (o in objs) { if (o.off > 0f) { o.off -= dt; if (o.off <= 0f) o.pop = 1f }; if (o.pop > 0f) o.pop = max(0f, o.pop - dt * 3f) }
        if (started) {
            for (k in karts) { if (!k.me || finished) think(k, dt) else if (tune.assist) assist(k, dt); drive(k, dt) }
            touch(dt); fly(dt); rank()
        }
        if (finished) overT += dt
    }

    private fun rocketGo() { if (rocket) return; rocket = true; me.boostT = 1.6f; me.v = me.top * 0.9f; ev(KEvent.ROCKET) }

    private fun gestures() {
        while (true) {
            val a = synchronized(inbox) { inbox.removeFirstOrNull() } ?: break
            if (finished) continue
            val k = me
            when (a) {
                0, 1 -> { val l = (k.lane + (if (a == 0) -1 else 1)).coerceIn(0, 2); if (l != k.lane) k.lane = l else k.bump = 0.35f; handsOff = 0f }
                2 -> if (!started) pressedAt = clock else if (lateT > 0f && !rocket) rocketGo() else fire(k)
                3 -> if (started) jump(k)
                4 -> if (started) use(k)
            }
        }
    }

    private fun fire(k: Kart) {
        if (k.boostT > 0.25f || k.spinning) return
        if (k.boost < 1f) { if (k.me) ev(KEvent.EMPTY); return }
        k.boost -= 1f; k.boostT = BOOST_S
        if (k.me) ev(KEvent.BOOST)
    }

    private fun jump(k: Kart) {
        // (dans un looping on reste collé à la route)
        if (k.air || k.spinning || track.freeAt(k.s)) return
        k.vh = 7.4f; k.h = 0.03f; k.trickOn = false
        if (k.me) ev(KEvent.JUMP)
    }

    fun use(k: Kart) {
        val it = k.item
        if (it == KItem.NONE || k.spinning) return
        k.item = KItem.NONE; k.itemT = 0f
        when (it) {
            KItem.BALL -> { val t = karts.filter { o -> o.id != k.id && o.s > k.s && o.s - k.s < 90f && (tune.hit > 0f || !o.me) }.minByOrNull { o -> o.s - k.s }
                balls.add(KBall(k.id, k.s + 2.2f, k.lat, t?.id ?: -1, 4.5f)); if (k.me) ev(KEvent.THROW) }
            KItem.JELLY -> { objs.add(KObj(KObj.JELLY, Math.floorMod((k.s - 3.4f).toInt(), track.n).toFloat(), k.lat, k.id.toFloat()).also { o -> o.pop = 1f }); if (k.me) ev(KEvent.THROW) }
            KItem.BUBBLE -> { k.bubbleT = BUBBLE_S; if (k.me) ev(KEvent.ITEM, it.ordinal) }
            KItem.MAGNET -> { k.magnetT = MAGNET_S; if (k.me) ev(KEvent.MAGNET) }
            KItem.STAR -> { k.starT = STAR_S; if (k.me) ev(KEvent.STAR) }
            KItem.NONE -> {}
        }
    }

    // ------------------------------------------------------------------ les pilotes
    /** Danger d'une voie devant [k] : 0 = libre … 1 = juste devant. */
    private fun danger(k: Kart, lane: Int, reach: Float): Float {
        val x = latOf(lane); var worst = 0f
        for (o in objs) {
            if ((o.kind != KObj.GUM && o.kind != KObj.JELLY) || o.off > 0f || abs(o.lat - x) > 1.7f) continue
            val d = ahead(k.s, o.s); if (d in 0f..reach) worst = max(worst, 1f - d / reach * 0.6f)
        }
        for (o in karts) { if (o === k || abs(o.lat - x) > 1.7f) continue; val d = o.s - k.s
            if (d in 0f..min(reach, 14f) && o.v < k.v - 0.4f) worst = max(worst, 0.55f) else if (abs(d) < 3.2f && lane != k.lane) worst = max(worst, 0.8f) }
        return worst
    }
    /** mètres jusqu'à [o] (place sur le tour) devant [s], toujours positif */
    private fun ahead(s: Float, o: Float): Float { var d = (o - s) % track.n; if (d < 0f) d += track.n; return d }

    private fun attract(k: Kart, lane: Int): Float {
        val x = latOf(lane); var w = 0f
        for (o in objs) { if (o.off > 0f || abs(o.lat - x) > 0.7f) continue
            val d = ahead(k.s, o.s); if (d > 34f) continue
            w += when (o.kind) { KObj.BOX -> if (k.item == KItem.NONE && k.roulette <= 0f) 0.5f else 0f; KObj.PAD -> 0.9f; KObj.RAMP -> 0.5f; KObj.COIN -> if (k.me) 0.12f else 0.02f; else -> 0f } }
        return w
    }

    private fun think(k: Kart, dt: Float) {
        k.think -= dt; k.burstIn -= dt
        if (k.think <= 0f) {
            k.think = 0.35f + rnd.nextFloat() * 0.5f
            var best = k.lane; var bs = -9f
            for (l in max(0, k.lane - 1)..min(2, k.lane + 1)) {
                val sc = -danger(k, l, 24f) * 3f + attract(k, l) * 0.5f + (if (l == k.lane) 0.35f else 0f) + rnd.nextFloat() * 0.3f
                if (sc > bs) { bs = sc; best = l }
            }
            // une faute de temps en temps : les rivaux aussi roulent dans les bonbons
            if (rnd.nextFloat() > 0.12f) k.lane = best
        }
        if (k.burstIn <= 0f && !finished) { k.burstIn = 7f + rnd.nextFloat() * 8f; if (k.boost >= 1f) fire(k) }
        if (k.item != KItem.NONE) { k.useIn -= dt; if (k.useIn <= 0f) use(k) }
    }

    /** Facile : quand l'enfant n'a rien touché depuis un moment, le kart évite les bonbons, va vers les boîtes, et utilise ce qu'il a. */
    private fun assist(k: Kart, dt: Float) {
        k.think -= dt
        if (k.think <= 0f) {
            k.think = 0.25f
            val now = danger(k, k.lane, 15f)
            if (now > 0.5f || handsOff > 1.6f) {
                var best = k.lane; var bs = -9f
                for (l in max(0, k.lane - 1)..min(2, k.lane + 1)) { val sc = -danger(k, l, 20f) * 3f + (if (handsOff > 1.6f) attract(k, l) else 0f) + (if (l == k.lane) 0.3f else 0f); if (sc > bs) { bs = sc; best = l } }
                k.lane = best
            }
        }
        if (k.item != KItem.NONE && k.itemT > 4f) use(k)
        // la jauge pleine depuis longtemps finit par partir toute seule
        if (k.boost >= SEG - 0.01f) { k.aim += dt; if (k.aim > 6f) { k.aim = 0f; fire(k) } } else k.aim = 0f
    }

    // ------------------------------------------------------------------ la conduite
    private fun drive(k: Kart, dt: Float) {
        k.boostT = max(0f, k.boostT - dt); k.padT = max(0f, k.padT - dt); k.bubbleT = max(0f, k.bubbleT - dt); k.starT = max(0f, k.starT - dt); k.magnetT = max(0f, k.magnetT - dt)
        k.bump = max(0f, k.bump - dt); k.squash *= exp(-7f * dt)
        if (k.spinT > 0f) k.spinT = max(0f, k.spinT - dt)
        if (k.roulette > 0f) { k.roulette -= dt; if (k.roulette <= 0f) { k.item = k.next; k.itemT = 0f; k.useIn = 1f + rnd.nextFloat() * 4f; if (k.me) ev(KEvent.ITEM, k.item.ordinal) } }
        else if (k.item != KItem.NONE) k.itemT += dt
        // vitesse visée : le bolide, le boost, la pente, et l'élastique qui garde la course serrée
        var top = k.top
        if (k.starT > 0f) top *= 1.32f else if (k.boostT > 0f) top *= BOOST_MUL else if (k.padT > 0f) top *= 1.3f
        top *= 1f - track.slopeAt(k.s) * 0.10f
        if (!k.me) {
            val gap = k.s - me.s                                // > 0 : devant l'enfant
            top *= if (gap > 0f) 1f - tune.wait * (gap / 70f).coerceAtMost(1f) else 1f + tune.catchUp * (-gap / 90f).coerceAtMost(1f)
        } else if (tune.assist && k.place > 3) top *= 1.05f
        if (finished && k.me) top = k.top * 0.8f
        // dans un looping, tout le monde ralentit un peu : le monde qui tourne doit rester doux à regarder
        if (track.freeAt(k.s + 6f)) top = min(top, 24f)
        if (k.spinT > 0f) top *= 0.35f
        val acc = if (k.v < top) (if (k.fast) 26f else 11f) * k.accel else if (k.spinT > 0f) 34f else 9f
        k.v += (top - k.v).coerceIn(-acc * dt, acc * dt)
        k.s += k.v * dt
        // latéral : ressort amorti vers la voie, plus vif à grande vitesse
        val aimLat = latOf(k.lane) + (if (k.bump > 0f && k.me) sin(k.bump * 30f) * 0.12f else 0f)
        val w = 6.2f + k.v * 0.05f
        k.latV += ((aimLat - k.lat) * w * w - 2f * 0.92f * w * k.latV) * dt
        k.lat = (k.lat + k.latV * dt).coerceIn(-KartTrack.EDGE, KartTrack.EDGE)
        // en l'air
        if (k.h > 0f) {
            k.vh -= GRAV * dt; k.h += k.vh * dt
            if (k.trickOn) k.trick = min(1f, k.trick + dt / 0.95f)
            if (k.h <= 0f) {
                k.h = 0f; k.vh = 0f; k.squash = 1f
                if (k.trickOn) { k.boost = min(SEG.toFloat(), k.boost + 0.5f); k.padT = max(k.padT, 0.7f); if (k.me) { tricks++; ev(KEvent.TRICK) } } else if (k.me) ev(KEvent.LAND)
                k.trickOn = false; k.trick = 0f
            }
        }
        // les virages serrés font glisser l'arrière, et la glissade remplit la jauge
        val c = track.curvAt(k.s + 2f)
        val want = if (k.air || track.freeAt(k.s)) 0f else ((abs(c) - 0.012f) / 0.026f).coerceIn(0f, 1f) * sign(c)
        k.drift += (want - k.drift) * min(1f, dt * 4f)
        k.boost = min(SEG.toFloat(), k.boost + dt * (0.055f + 0.10f * abs(k.drift)))
        // la ligne
        if (k.me && !finished) {
            val l = (k.s / track.length).toInt(); val lb = ((k.s - k.v * dt) / track.length).toInt()
            if (l > lb && k.s < goal && k.s > 0f) ev(if (l == laps - 1) KEvent.FINAL else KEvent.LAP, l + 1)
        }
        if (k.time == 0f && k.s >= goal) { k.time = raceT; if (k.me) finish() }
    }

    private fun finish() {
        rank()
        // d'abord les arrivés, à leur heure (un rival passé avant peut s'être fait doubler après la ligne) ; ceux qui roulent encore
        // arrivent à l'allure où ils sont, dans l'ordre où ils sont
        var last = raceT
        val (home, away) = karts.sortedBy { it.place }.partition { it.time > 0f }
        for ((i, k) in (home.sortedBy { it.time } + away).withIndex()) {
            k.place = i + 1
            if (k.time == 0f) k.time = max(last + 0.12f, raceT + (goal - k.s) / max(8f, k.top)); last = k.time
            results.add(VResult(k.veh, k.me, k.time, if (k.me) -1 else k.id))
        }
        finished = true                      // (en dernier : l'écran qui voit la fin trouve le classement complet)
        ev(KEvent.FINISH, me.place)
    }

    /** Une toupie : on perd de l'allure un court instant, jamais ses pièces. */
    private fun spin(k: Kart, soft: Float = 1f): Boolean {
        if (k.starT > 0f || k.spinT > 0f) return false
        if (k.bubbleT > 0f) { k.bubbleT = 0f; if (k.me) ev(KEvent.POP); return false }
        k.spinMax = tune.spin * soft; k.spinT = k.spinMax; k.boostT = 0f; k.padT = 0f; k.trickOn = false
        if (k.me) { hits++; ev(KEvent.HIT) }
        return true
    }

    // ------------------------------------------------------------------ rencontres
    private fun touch(dt: Float) {
        var i = 0
        while (i < objs.size) {
            val o = objs[i]
            if (o.gone) { objs.removeAt(i); continue }
            i++
            if (o.off > 0f) continue
            for (k in karts) {
                var d = ahead(k.s, o.s); if (d > track.n / 2f) d -= track.n
                if (o.kind == KObj.COIN) {
                    if (!k.me || finished) continue
                    val pull = k.magnetT > 0f && d in -2f..13f
                    if (!pull && (abs(d) > 1.3f || abs(k.lat - o.lat) > 1.45f || abs(k.h + 0.95f - o.h) > 1.7f)) continue
                    if (pull && d > 4f && abs(k.lat - o.lat) > 0.6f && d > 9f) continue
                    o.off = 9f; coins++; k.boost = min(SEG.toFloat(), k.boost + 0.06f); ev(KEvent.COIN, coins); break
                }
                if (abs(d) > HALF_LEN + 0.2f || abs(k.lat - o.lat) > 1.55f) continue
                when (o.kind) {
                    KObj.BOX -> if (k.h < 1.6f) { o.off = 3.5f; if (k.item == KItem.NONE && k.roulette <= 0f && !(k.me && finished)) { k.next = draw(k); k.roulette = 1.1f; if (k.me) ev(KEvent.BOX) }; break }
                    KObj.PAD -> if (!k.air && k.padT < 0.9f) { k.padT = 1.3f; if (k.me) ev(KEvent.PAD) }
                    KObj.RAMP -> if (!k.air && d < 0.9f) { k.vh = 11.5f; k.h = 0.6f; k.trickOn = true; k.trick = 0f; if (k.me) ev(KEvent.JUMP, 1) }
                    KObj.GUM -> if (k.h < 0.85f && k.spinT <= 0f) { o.off = 5f; if (k.fast) { if (k.me) ev(KEvent.POP) } else spin(k); break }
                    KObj.JELLY -> if (k.h < 0.6f && (k.id != o.h.toInt() || o.pop <= 0f) && k.spinT <= 0f && (!k.me || tune.hit > 0f || o.h.toInt() == 0)) { o.gone = true
                        if (spin(k) && o.h.toInt() == 0 && !k.me) ev(KEvent.BUMP, 2); break }
                }
            }
        }
        // carrosseries : on se pousse gentiment ; lancé à fond (boost, étoile), on envoie l'autre en toupie
        for (a in 0 until karts.size) for (b in a + 1 until karts.size) {
            val p = karts[a]; val q = karts[b]
            val ds = p.s - q.s; val dl = p.lat - q.lat
            if (abs(ds) > HALF_LEN * 2f || abs(dl) > 1.95f || abs(p.h - q.h) > 1.2f) continue
            val side = if (dl == 0f) 1f else sign(dl)
            val total = p.weight + q.weight
            if (abs(ds) < 2.1f) { p.lat += side * dt * 5f * q.weight / total * 2f; q.lat -= side * dt * 5f * p.weight / total * 2f }
            val back = if (ds < 0f) p else q; val front = if (ds < 0f) q else p
            if (back.v > front.v) {
                val ram = back.boostT > 0f || back.starT > 0f
                if (ram && !front.spinning && (!front.me || back.starT > 0f && tune.hit > 0f)) { if (spin(front, 0.8f) && back.me) ev(KEvent.BUMP, 1) }
                else if (!ram && abs(dl) < 1.5f) { back.v = min(back.v, front.v + 1.5f); if (back.me && clock - slowT > 0.8f) { slowT = clock; ev(KEvent.BUMP) } }
            }
        }
    }

    /** Tirage d'une boîte : devant, de quoi se protéger ; derrière, de quoi revenir. */
    private fun draw(k: Kart): KItem {
        val r = rnd.nextFloat()
        return if (k.place <= 2) when { r < 0.34f -> KItem.JELLY; r < 0.68f -> KItem.BUBBLE; r < 0.88f -> if (k.me) KItem.MAGNET else KItem.JELLY; else -> KItem.BALL }
        else if (k.place <= 5) when { r < 0.42f -> KItem.BALL; r < 0.58f -> KItem.JELLY; r < 0.72f -> KItem.BUBBLE; r < 0.86f -> if (k.me) KItem.MAGNET else KItem.BALL; else -> KItem.STAR }
        else when { r < 0.45f -> KItem.BALL; r < 0.60f -> if (k.me) KItem.MAGNET else KItem.BUBBLE; else -> if (k.me || r > 0.85f) KItem.STAR else KItem.BALL }
    }

    private fun fly(dt: Float) {
        var i = 0
        while (i < balls.size) {
            val b = balls[i]; b.t -= dt; b.s += (karts[b.from].top * 1.35f + 15f) * dt; b.h = 0.62f + abs(sin(b.t * 9f)) * 0.5f
            karts.getOrNull(b.target)?.let { t -> if (t.s - b.s < 26f) b.lat += (t.lat - b.lat).coerceIn(-9f * dt, 9f * dt) }
            var done = b.t <= 0f
            for (k in karts) if (k.id != b.from && abs(k.s - b.s) < 1.7f && abs(k.lat - b.lat) < 1.5f && k.h < 1.8f) {
                // (les rivaux ratent souvent l'enfant : la balle passe à côté)
                if (k.me && rnd.nextFloat() > tune.hit) { b.target = -1; b.lat += if (b.lat > 0f) -2.6f else 2.6f; continue }
                val got = spin(k); if (karts[b.from].me && got) ev(KEvent.BUMP, 2); done = true; break
            }
            if (done) balls.removeAt(i) else i++
        }
    }

    private fun rank() {
        if (finished) return
        for (k in karts) { var p = 1; for (o in karts) if (o !== k && (o.s > k.s || o.s == k.s && o.id < k.id)) p++; k.place = p }
        if (started && raceT > 2f && me.place < bestPlace) bestPlace = me.place
        if (raceT > 2f && me.place < lastPlace) ev(KEvent.UP, me.place)
        lastPlace = me.place
    }
}
