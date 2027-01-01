package com.goodbrainrot.app.ui.dragon

import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// La règle du jeu, sans image ni son. Le dragon avance tout seul le long d'un chemin ; l'enfant choisit où, dans un large couloir.
// On ne perd jamais : un choc secoue et repousse, une perle manquée ne coûte rien.
// ===========================================================================

/** Ce que le jeu annonce à l'écran (sons, voix, repères). */
internal class WingEvent(val type: Int, val n: Int = 0, val v: Float = 0f) {
    companion object { const val ORB = 0; const val RING = 1; const val HARD = 2; const val BUMP = 3; const val LIGHT = 4; const val LIFT = 5; const val KITE = 6; const val FLOCK = 7; const val FRIEND = 9; const val MELT = 10; const val NEAR_PERCH = 11; const val LANDED = 12; const val BEACON = 13; const val DONE = 14; const val FIRE = 15; const val STROKE = 16; const val THUNDER = 17; const val RUMBLE = 18; const val MOMENT = 19; const val CAGE = 20; const val OVERTAKE = 21; const val PASSED = 22; const val RACE = 23; const val GIANT = 24; const val STOMP = 25; const val LAMP = 26; const val DODGE = 27; const val SOOTHED = 28; const val PRIZE = 29
        /** Le rival et le feu : couvert de suie, il tousse ; les deux flammes se rencontrent, il cède, ou une petite fumée ; sa queue brûle, un cerceau traversé, tous traversés. */
        const val SOOTY = 30; const val COUGH = 31; const val CLASH = 32; const val GAVE = 33; const val FIZZ = 34; const val SINGED = 35; const val HOOP = 36; const val TRAIL = 37
        /** La réserve de feu est vide ; une longue série de perles vient de donner la super flamme. */
        const val EMPTY = 38; const val SUPER = 39 }
}

/** Une perle de lumière ; [got] : 0 libre, sinon le temps depuis qu'elle file vers le dragon ([span] : combien elle met) ; [side] : elle mène à un trésor du bord. */
internal class Orb(val t: Float, val x: Float, val y: Float, val side: Boolean = false) { var got = 0f; var span = 0.26f; var taken = false; /** Laissée derrière. */ var told = false; var ax = x; var ay = y; var at = t; /** Lâchée par le rival : temps qu'il lui reste à tomber, et d'où elle part. */ var drop = 0f; var fall = 1f; var sx = 0f; var sy = 0f; var st = 0f }
internal class Hoop(val t: Float, val x: Float, val y: Float, val r: Float, val hard: Boolean) { var state = 0; var age = 0f }
internal class Draft(val t: Float, val x: Float, val y: Float, val r: Float) { var used = false }
/** À allumer, à faire fondre ou à libérer d'un souffle. */
internal class Target(val kind: Int, var t: Float, var x: Float, var y: Float, val r: Float, val id: Int) { var way: KiteWay? = null; var heat = 0f; var done = false; var age = 0f; var told = false; var row: Row? = null; var at = 0; var full = 1f
    companion object { const val TORCH = 0; const val ICE = 1; const val FRIEND = 2; const val KITE = 3; const val LAMP = 4; const val RIVAL = 5 } }
/** Comment vole un cerf-volant de fête, autour de ([ox], [oy]) sur le chemin : il se balance, tourne, monte et descend, ou file devant le dragon. */
internal class KiteWay(val flock: Int, val sort: Int, val t0: Float, val ox: Float, val oy: Float, val amp: Float, val rate: Float, val phase: Float, val hue: Int) { var ran = 0f; var lean = 0f; var popped = false
    companion object { const val SWAY = 0; const val ROUND = 1; const val RISE = 2; const val RUN = 3; const val HUES = 4 } }
/** Un obstacle debout : pilier, tronc, rocher (ovale vu de dessus) ou poutre. */
internal class Block(val t: Float, val x: Float, val y0: Float, val y1: Float, val rx: Float, val rt: Float)
private val AROUND = floatArrayOf(0f, 15f, -15f, 30f, -30f, 45f, -45f, 60f)
/** Le tracé d'un niveau : ce qu'il y a à prendre, à allumer, à éviter. */
internal class Course(val plan: WingPlan, val land: Land, val seed: Int = plan.seed) {
    val blocks = ArrayList<Block>(); val targets = ArrayList<Target>(); val drafts = ArrayList<Draft>(); val hoops = ArrayList<Hoop>(); val orbs = ArrayList<Orb>(); val prizes = ArrayList<Prize>(); /** Où le chemin s'ouvre. */ val forks = ArrayList<Float>(); val kites = ArrayList<Target>(); /** Là où le pays est bien dégagé. */ val openAt = ArrayList<Float>(); val moments = ArrayList<Float>()
    /** Le même pays, un autre vol : la ligne, les perles, les anneaux et les cerfs-volants changent avec [n]. */
    fun vary(n: Int): Course { val o = this; return Course(plan, land, n).also { c -> c.blocks += o.blocks; c.targets += o.targets; c.openAt += o.openAt; c.moments += o.moments; for ((i, d) in o.drafts.withIndex()) { val x = if (chance(i, n % 9973 + 50) < 0.5f) -d.x else d.x; c.drafts += Draft(d.t, if (free(d.t, x, 0f)) x else d.x, d.y, d.r) }; c.sow() } }
    /** Là où finit le vol libre : au pied de la grande créature, s'il y en a une. */
    val stop = plan.foe?.let { it.t - Foe.REACH } ?: plan.length; private val rest = if (plan.foe != null) stop + 105f else plan.length
    private val s1 = (seed % 97) * 0.7f; private val s2 = (seed % 97 + seed / 97 % 89) * 1.3f
    fun torch(t: Float, x: Float, y: Float, hearth: Int) { targets += Target(Target.TORCH, t, x, y, 2f, hearth) }
    /** Ce que le souffle fait disparaître : une cage, un mur de glace. */
    fun melt(kind: Int, t: Float, x: Float, y: Float, r: Float, row: Row, at: Int) { targets += Target(kind, t, x, y, r, -1).also { it.row = row; it.at = at; it.full = row.a[at * Row.N + 3] } }
    /** Ligne idéale : elle ondule dans le couloir et contourne ce qui dépasse. */
    fun lx(t: Float): Float { if (t > stop && plan.foe != null) return 4f * sin((t - stop) * 0.026f + s1) * step01(0f, 90f, t - stop); val w = plan.half(t) * 0.72f; val s = s1; var x = w * (0.62f * sin(t * 0.0151f + s) + 0.38f * sin(t * 0.0337f + s * 2.3f)); x *= calm(t) * Forks.calm(forks, t); return dodge(t, x) }
    fun ly(t: Float): Float { if (t > stop && plan.foe != null) return 3f * sin((t - stop) * 0.023f + s2) * step01(0f, 90f, t - stop); val h = plan.lift(t) * 0.70f; val s = s2; return h * (0.6f * sin(t * 0.0127f + s) + 0.4f * sin(t * 0.0263f + s * 1.7f)) * calm(t) }
    private fun calm(t: Float): Float { val k = step01(-10f, 120f, rest - 120f - t); return min(k, step01(20f, 120f, t)) }
    private fun dodge(t: Float, x0: Float): Float { var x = x0; val y = plan.py(t); for (b in blocks) { val d = abs(b.t - t); if (d > b.rt + 46f || b.y1 < y - plan.lift(t) - 3f || b.y0 > y + plan.lift(t) + 3f || b.rx > 60f) continue; val bx = b.x - plan.px(b.t); val need = b.rx + 5.5f; val k = 1f - step01(b.rt + 3f, b.rt + 46f, d); val e = x - bx; if (abs(e) < need) x += (if (e >= 0f) need - e else -need - e) * k }; val w = plan.half(t) * 0.95f; return x.coerceIn(-w, w) }
    /** Sème les trésors des bords, les cerfs-volants, les perles et les anneaux. */
    fun sow() {
        val s = seed % 9973; var t = 95f; var g = 0; val end = if (plan.foe != null) stop - 20f else plan.length - 175f; Forks.sow(this, s, end); flocks(s, end)
        while (t < end) {
            val n = 8 + (chance(g, s) * 5.9f).toInt(); val swirl = chance(g, s + 1) < 0.22f
            for (i in 0 until n) { val q = t + i * 6.6f; if (q > end) break
                if (swirl) { val a = i * 0.72f; val r = 3.6f; add(q, lx(q) + r * kotlin.math.cos(a), ly(q) + r * sin(a)) } else add(q, lx(q), ly(q)) }
            t += n * 6.6f + 9f
            if (chance(g, s + 2) < 0.62f && t + 10f < end) { var h = t + 9f; for (f in forks) if (h > f - 34f && h < f + 26f) { t += f + 26f - h; h = f + 26f }; hoops += Hoop(h, lx(h), ly(h), 5.6f, false); t += 24f } else t += 14f
            if (g % 4 == 2 && t < end) { for (o in AROUND) { val q = t - 30f + o; val w = plan.half(q) * 0.85f; val sx = if (lx(q) > 0f) -w else w; if (free(q, sx, 0f) && !Forks.quiet(forks, q, 42f, 42f)) { hoops += Hoop(q, sx, plan.lift(q) * 0.45f, 3.6f, true); break } } }
            g++
        }
        land.ring?.let { arc(it, s) }; orbs.sortBy { it.t }
    }
    /** Autour de la grande créature : des anneaux là où le tour est le plus droit, pour qu'on les voie venir en face, et des perles qui y mènent. */
    private fun arc(ring: Ring, s: Int) {
        val length = ring.length; val at = ArrayList<Float>(); var last = 20f
        while (last + 105f < length - 75f) { var best = 0f; var bv = 1e9f; var q = last + 105f; while (q < min(last + 215f, length - 75f)) { val v = ring.bend(q) + 0.0012f * (q - last) + 0.10f * chance(q.toInt(), s + 61); if (v < bv) { bv = v; best = q }; q += 5f }; at += best; last = best }
        for (h in at) hoops += Hoop(stop + h, lx(stop + h), ly(stop + h), 6.4f, false)
        var q = 60f; var g = 0; while (q < length - 70f) { val n = 7 + (chance(g, s + 60) * 4f).toInt(); for (i in 0 until n) { val u = q + i * 6.6f; val a = stop + u; if (u < length - 40f && at.none { abs(it - u) < 9f }) orbs += Orb(a, lx(a), ly(a)) }; q += n * 6.6f + 28f; g++ }
    }
    /** Six vols de cerfs-volants au plus, d'abord là où le pays est dégagé, jamais trop près l'un de l'autre. */
    private fun flocks(s: Int, end: Float) {
        val at = ArrayList<Float>(); fun ok(t: Float) = t > 230f && t < end - 70f && forks.none { it - t in -20f..60f } && at.none { abs(it - t) < 200f } && targets.none { it.kind != Target.TORCH && it.t - t in -60f..190f }
        for ((i, o) in openAt.withIndex()) { val t = o + 70f * (chance(i, s + 40) - 0.5f); if (ok(t)) at += t }; var k = 0; while (at.size < 6 && k < 60) { val t = 230f + (end - 300f) * chance(k++, s + 41); if (ok(t)) at += t }; at.sort(); var last = -1
        for ((f, t) in at.withIndex()) {
            val n = 2 + (chance(f, s + 43) * 2.99f).toInt(); var sort = (chance(f, s + 42) * 3.99f).toInt(); if (sort == last) sort = (sort + 1) % 4; if (sort == KiteWay.RUN && blocks.any { it.t - t in -30f..230f }) sort = KiteWay.SWAY; last = sort; val cx = lx(t); val cy = ly(t); val first = (chance(f, s + 44) * 3.99f).toInt()
            for (i in 0 until n) { val e = i - (n - 1) / 2f; val hue = (first + i) % KiteWay.HUES; val a = i * TAU_F / n
                val w = when (sort) { KiteWay.ROUND -> KiteWay(f, sort, t + i * 3f, cx, cy + 3.5f, 6.8f, 1.15f, a, hue); KiteWay.RISE -> KiteWay(f, sort, t + i * 9f, cx + e * 7.5f, cy + 2f, 5.5f, 1.35f, a, hue); KiteWay.RUN -> KiteWay(f, sort, t + i * 17f, cx, cy + 2.5f, 7f, 1.5f, i * 1.1f, hue); else -> KiteWay(f, sort, t + i * 13f, lx(t + i * 13f), cy + 2f + 2.5f * (i % 2), 8f, 1.2f, i * 1.7f, hue) }
                kites += Target(Target.KITE, w.t0, 0f, 0f, 3f, -1).also { it.way = w } }
        }
    }
    private fun add(t: Float, x: Float, y: Float) { val yy = max(y, land.at(plan.px(t) + x, t) + 4.5f - plan.py(t)); if (free(t, x, yy) && !Forks.quiet(forks, t)) orbs += Orb(t, x, yy) }
    fun free(t: Float, x: Float, y: Float, more: Float = 0f): Boolean = blocks.none { b -> abs(b.t - t) < b.rt + 2f + more && abs(b.x - plan.px(t) - x) < b.rx + 2.6f + more && plan.py(t) + y > b.y0 - 2.4f - more && plan.py(t) + y < b.y1 + 2.4f + more }
}

internal class WingSim(val plan: WingPlan, val land: Land, val band: Int, val show: Boolean, seed: Int, rivalLook: Int = -1, easy: Boolean = true) {
    val seedOf = seed % 9973
    enum class State { FLY, LAND, WAIT, FEAST }
    val course = if (show) land.course else land.course.vary(seed); var state = State.FLY; private set
    private val events = ConcurrentLinkedQueue<WingEvent>(); fun poll(): WingEvent? = events.poll()
    fun tell(type: Int, v: Float = 0f) = say(type, 0, v)
    fun tell(type: Int, v: Float = 0f, n: Int = 0) = say(type, n, v)
    private fun say(type: Int, n: Int = 0, v: Float = 0f) { if (!show) events.add(WingEvent(type, n, v)) }

    // dragon : [r] distance parcourue le long du tracé ; [t] où il se trouve dans le pays (la même chose, sauf autour de la grande créature)
    var r = 14f; var t = 14f; var ox = 0f; var oy = 0f; var vx = 0f; var vy = 0f; var speed = 0f; var boost = 0f; var shake = 0f; var fire = 0f; var time = 0f
    var x = 0f; var y = 0f; var beat = 0f; var fold = 0f; var landing = 0f; private var hitAt = -9f; private var fireAt = -9f; private var tapUp = 0f; private var idle = 0f; private var liftT = 0f
    /** Moment depuis le début de l'état présent. */
    var since = 0f; private set
    // doigt
    @Volatile var holding = false; @Volatile var fireHeld = false; private var wantX = 0f; private val dragQ = ConcurrentLinkedQueue<Float>(); private val liftQ = ConcurrentLinkedQueue<Float>(); @Volatile private var taps = 0; private var steered = 9f; private var guided = false; private var wantY = 0f; private var climbed = 0f
    /** Le doigt glisse : [dx] en largeurs d'écran, [dy] en hauteurs (vers le haut). */
    fun drag(dx: Float, dy: Float = 0f) { dragQ.add(dx); if (dy != 0f) liftQ.add(dy) }
    fun tap() { taps++ }
    fun release() { holding = false; fireHeld = false }

    val base = when (band) { 0 -> 21f; 1 -> 24f; else -> 27f }; private val help = if (show) 1f else when (band) { 0 -> 0.44f; 1 -> 0.30f; else -> 0.12f }; private val reach = when (band) { 0 -> 5.4f; 1 -> 4.4f; else -> 3.6f }
    /** Numéro du pays. */
    var index = -1
    val orbs = ArrayList((if (show) emptyList() else course.orbs).map { Orb(it.t, it.x, it.y, it.side) }); val prizes = (if (show) emptyList() else course.prizes).map { Prize(it.t, it.x, it.y, it.kind, it.fork) }; val hoops = (if (show) emptyList() else course.hoops).filter { band > 0 || !it.hard }.map { Hoop(it.t, it.x, it.y, it.r * (if (band == 0) 1.3f else if (band == 1 && it.t > course.stop) 1.12f else 1f), it.hard) }; val drafts = course.drafts.map { Draft(it.t, it.x, it.y, it.r) }; val targets = course.targets.map { q -> Target(q.kind, q.t, q.x, q.y, q.r, q.id).also { it.row = q.row; it.at = q.at; it.full = q.full } } + (if (show) emptyList() else course.kites)
    /** Où finit le vol libre ; après, le tour de la grande créature. */
    val stopAt = course.stop; val duel: Duel? = if (show) null else plan.foe?.let { Duel(this, it, land.ring!!) }; val rival: Rival? = if (show || rivalLook < 0) null else Rival(this, rivalLook); /** Ce que le feu fait au rival. */ val burn: Burn? = rival?.let { Burn(this, it) }
    /** Une place du tracé dans le monde : x, y, t. */
    fun route(q: Float, ax: Float, ay: Float, o: FloatArray) { val d = duel; if (d == null || q <= stopAt) { o[0] = plan.px(q) + ax; o[1] = plan.py(q) + ay; o[2] = q } else { val g = d.ring; val u = q - stopAt; val h = g.psi(u) * step01(0f, 60f, u); o[0] = g.x(u) + ax * kotlin.math.cos(h); o[1] = g.y(u) + ay; o[2] = g.t(u) - ax * sin(h) } }
    /** Cap du tracé (0 : droit devant). */
    fun heading(q: Float): Float = duel.let { if (it == null || q <= stopAt) atan2(plan.px(q + 6f) - plan.px(q - 6f), 12f) else it.ring.psi(q - stopAt) }
    val dueling: Boolean get() = duel != null && r > stopAt && state == State.FLY
    fun earn(n: Int) { score += n }
    /** L'enfant conduit en ce moment : ce que le dragon fait tout seul rapporte moins. */
    val active: Boolean get() = fireHeld || holding || steered < 3f
    /** Un élan, comme après un anneau. */
    fun surge(k: Float) { boost = max(boost, k) }
    /** Une pierre : on est secoué et repoussé, rien de plus. */
    fun knock(side: Float) { shake = 1f; bumps++; vx = 14f * side; hitAt = time; say(WingEvent.BUMP) }
    /** Un cerf-volant pris par le rival. */
    fun lost(q: Target) { q.done = true; q.told = true }
    var orbN = 0; private set
    var ringN = 0; private set
    var hardN = 0; private set
    /** Trésors des bords : combien de pris ; ce qui agit encore (secondes) : l'aimant, le très grand feu, le vent. */
    var prizeN = 0; private set
    var magnet = 0f; private set
    var blaze = 0f; private set
    var rush = 0f; private set
    /** Le feu à volonté (facile, ou chez les petits), sinon une réserve ([fuel], 1 : pleine) qui remonte doucement quand on ne souffle pas ; [dry] : vidée, il faut la laisser remonter un peu. */
    val endless = easy || band == 0 || show
    var fuel = 1f; private set
    var dry = false; private set
    private var rested = 9f; /** Perles prises de suite, sans en laisser passer. */ var row = 0; private set
    private val tank = if (band == 2) 3.0f else 3.6f
    /** La super flamme ([blaze] : secondes de souffle gagnées) est en train de sortir ; le bras de fer avec le rival se fait au feu ordinaire. */
    val strong: Boolean get() = blaze > 0f && fire > 0.3f && burn?.clashing != true
    private fun refuel(k: Float) { fuel = min(1f, fuel + k) }
    private fun supply(n: Int) { row += n; refuel(if (row >= 6) 0.045f else 0.015f); if (row >= SUPER_ROW) { row = 0; blaze = min(SUPER_MAX, blaze + SUPER_T); refuel(1f); say(WingEvent.SUPER) } }
    /** Le trésor vers lequel l'enfant se dirige : l'aide va avec lui, jamais contre lui. */
    var pick: Prize? = null; private set
    /** Le prochain anneau du tour de la créature, et le côté où l'enfant pousse en ce moment. */
    var goal: Hoop? = null; private set
    private var nudge = 0f; private var leaned = 0f; /** Temps depuis que l'enfant a tourné de lui-même. */ private var turned = 9f; private var wasX = 0f
    var lightN = 0; private set
    var kiteN = 0; private set
    /** Cerfs-volants embrasés à la suite, sans en laisser filer un (la série ne multiplie les points que si l'enfant pilote) ; et les points du vol. */
    var chain = 0; private set
    var score = 0; private set
    var bumps = 0; private set
    var friend = 0f; private set
    val hardAll = hoops.count { it.hard }; val lightAll = targets.count { it.kind == Target.TORCH }; val kiteAll = targets.count { it.kind == Target.KITE }
    /** Ce que vaut un vol sans rien manquer, à peu près (les anneaux bleus sont en plus). À chaque fourche, on ne compte qu'un trésor et ses trois perles ; ce que les pouvoirs rapportent est en plus. */
    val par = (orbs.count { !it.side } + (Prize.POINTS + 3) * prizes.map { it.fork }.distinct().size + 3 * hoops.count { !it.hard } + 5 * lightAll + 20 * kiteAll + (duel?.let { Duel.POINTS * it.lamps.size + Duel.GRAND } ?: 0)).coerceAtLeast(1)
    /** Perle la plus proche déjà passée : on ne reparcourt pas toute la liste. */
    private var iOrb = 0; private var moment = 0
    val perchT = plan.length; val perchY = plan.perchY()
    val stars: Int get() { val k = score / par.toFloat(); return if (k >= 0.75f) 3 else if (k >= 0.45f) 2 else 1 }
    private val p0 = FloatArray(6); private val spot = FloatArray(3)

    /** Faux pendant la vue de face du départ : le dragon se conduit tout seul. */
    @Volatile var hands = true
    init { speed = base; if (show) { r = plan.post[0]; t = r; speed = GLIDE; while (moment < course.moments.size && t > course.moments[moment]) moment++ }; place(); for (q in targets) if (q.way != null) drift(q, 0f) }
    private fun place() { route(r, ox, oy, spot); x = spot[0]; y = spot[1]; t = spot[2] }

    fun step(dt: Float) {
        time += dt; since += dt; shake = max(0f, shake - dt * 1.5f); boost = max(0f, boost - dt); magnet = max(0f, magnet - dt); rush = max(0f, rush - dt); if (burn?.clashing != true && (band == 0 || (fireHeld && fire > 0.4f))) blaze = max(0f, blaze - dt)
        when (state) { State.FLY -> fly(dt); State.LAND -> land(dt); else -> { vx = 0f; vy = 0f; if (state == State.WAIT) { if (fireHeld || taps > 0 || since > (if (band == 0) 4.5f else 9f)) { feast() } } else { fire = if (since < 1.5f) 1f else max(0f, fire - dt * 2f); if (since > 0.55f && since - dt <= 0.55f) say(WingEvent.BEACON); if (since > 6.2f && since - dt <= 6.2f) say(WingEvent.DONE) } } }
        taps = 0
    }
    private fun feast() { state = State.FEAST; since = 0f; fire = 1f; say(WingEvent.FIRE) }

    fun half(q: Float) = if (duel != null && q > stopAt) mix(plan.half(stopAt), Duel.HALF, step01(0f, 60f, q - stopAt)) else plan.half(q)
    fun lift(q: Float) = if (duel != null && q > stopAt) mix(plan.lift(stopAt), Duel.LIFT, step01(0f, 60f, q - stopAt)) else plan.lift(q)
    private fun fly(dt: Float) {
        val w = half(r); val h = lift(r); var gx = course.lx(r + 9f); var gy = course.ly(r + 9f); burn?.let { if (it.leads(r + 9f)) { gx = it.wayX(r + 9f); gy = it.wayY(r + 9f) } }
        // le doigt : glisser déplace, tenir fait monter, une tape donne un coup d'ailes
        steered += dt; var d = 0f; while (true) d += dragQ.poll() ?: break; if (!hands) d = 0f; if (d != 0f) { wantX = (wantX + d * w * 2.3f).coerceIn(-w, w); steered = 0f }; if (steered < 0.3f) leaned += d * w * 2.3f - (gx - wasX); wasX = gx; leaned -= leaned * dt * 0.8f; turned = if (d != 0f) 0f else turned + dt; if (d != 0f) pick = wish(gx); nudge = approach(nudge, d / dt, 5f, dt)
        // il va chercher un trésor du bord : l'aide y va aussi
        var lead = help; pick?.let { if (it.state != 0 || it.t < r) pick = null else { gx = it.x; gy = it.y; lead = when (band) { 0 -> 0.85f; 1 -> 0.55f; else -> 0.30f } } }
        if (taps > 0 && hands) tapUp = 0.45f; tapUp = max(0f, tapUp - dt); idle = if (holding || d != 0f) 0f else idle + dt
        val calm = if (pick != null) step01(0.05f, 0.4f, steered) else step01(0.4f, 2.2f, steered); wantX += (gx - wantX) * (1f - kotlin.math.exp(-dt * 2.6f * lead)) * calm
        // autour de la créature, le chemin tourne sans cesse : un coup de pouce vers l'anneau, tant que l'enfant ne s'en éloigne pas exprès
        val o = if (r > stopAt && !show) hoops.firstOrNull { it.state == 0 && it.t > r && it.t < r + 85f } else null; goal = o; val aid = if (o == null || nudge * (o.x - ox) < -0.12f) 0f else (when (band) { 0 -> 2.2f; 1 -> 1.5f; else -> 1.15f }) * step01(85f, 45f, o.t - r); if (o != null) wantX += (o.x - wantX) * (1f - kotlin.math.exp(-dt * aid))
        // un cerceau de flammes : le même coup de pouce, plus léger
        val hoop = burn?.goal; val tug = if (hoop == null || nudge * (hoop.x - ox) < -0.12f) 0f else when (band) { 0 -> 1.8f; 1 -> 1.3f; else -> 1.1f }; if (hoop != null) wantX += (hoop.x - wantX) * (1f - kotlin.math.exp(-dt * tug))
        vx = approach(vx, ((wantX - ox) * 3.0f + (if (r > stopAt) (duel?.breath ?: 0f) * 13f else plan.gust(r)) * (if (band == 0) 0.4f else 1f)).coerceIn(-19f, 19f), 5.5f, dt)
        // tenir fait monter ; si le doigt monte ou descend, le dragon le suit
        val hold = holding && hands; var e = 0f; while (true) e += liftQ.poll() ?: break; if (!hold) { guided = false; climbed = 0f } else { climbed += abs(e); if (!guided && climbed > 0.035f) { guided = true; wantY = oy }; if (guided) wantY = (wantY + e * h * 3.4f).coerceIn(-h, h) }; if (o != null) { wantY += (o.y - wantY) * (1f - kotlin.math.exp(-dt * aid)); if (aid > 0f) gy = o.y } else if (hoop != null && tug > 0f) gy = hoop.y
        val up = (hold && !guided) || tapUp > 0f; val own = if (guided) ((wantY - oy) * 3.2f).coerceIn(-13f, 13f) else if (up) (if (band == 0) ((gy + LEASH - oy) * 3f).coerceIn(-6f, 10.5f) else 10.5f) else -4.6f; val auto = ((gy - oy) * 1.5f).coerceIn(-8f, 9f); val k = max(if (up || guided) lead * 0.45f else lead, max(aid * 0.30f, tug * 0.45f)); var vt = mix(own, auto, k)
        // (un courant d'air n'arrache pas l'enfant aux cerceaux de flammes)
        if (burn?.leads(r) != true) for (q in drafts) if (abs(q.t - r) < q.r && abs(q.x - ox) < q.r) { liftT = 1.1f; if (!q.used) { q.used = true; say(WingEvent.LIFT) } }
        if (liftT > 0f) { liftT -= dt; vt = 15f }
        // le couloir a des bords mous
        val base0 = y - oy; route(r + 16f, ox, 0f, spot); val lo = max(-h, land.at(x, t) + 4.2f - base0).let { max(it, land.at(spot[0], spot[2]) + 4.2f - spot[1]) }.let { max(it, plan.water + 3f - base0) }
        if (oy > h) vt = min(vt, (h - oy) * 2f); if (oy < lo + 1.5f) vt = max(vt, (lo + 1.5f - oy) * 3.4f); vy = approach(vy, vt, 3.6f, dt)
        val push = max(if (boost > 0f) 15f * step01(0f, 0.7f, boost) else 0f, 27f * step01(0f, 0.7f, rush)); speed = if (show) GLIDE else approach(speed, base + push + (if (vy < -2f) 2f else if (vy > 5f) -1.5f else 0f) - 5f * shake, 2.6f, dt)
        ox += vx * dt; oy += vy * dt; val t0 = r; r += speed * dt; place(); ox = ox.coerceIn(-w - 3f, w + 3f)
        // battements : quand on monte ; sinon le dragon plane, avec un ou deux coups d'ailes de temps en temps
        beat = if (up || vy > 2.5f || liftT > 0f) 1f else if (boost > 0.4f) 0.8f else 0.42f * step01(0.55f, 0.95f, sin(time * 1.15f)); fold = if (boost > 1.2f) 0.35f else sat(-vy * 0.05f)
        rival?.step(dt); burn?.step(t0, dt); duel?.step(dt); hits(); grab(t0, dt); breath(dt)
        if (moment < course.moments.size && r > course.moments[moment]) { say(WingEvent.MOMENT, moment); moment++ }
        if (r > (duel?.end ?: (plan.length - 150f)) - 1f) { ox = x - plan.px(t); oy = y - plan.py(t); r = t; state = State.LAND; since = 0f; p0[0] = t; p0[1] = x; p0[2] = y; p0[3] = speed; p0[4] = plan.px(t + 5f) - plan.px(t); fire = 0f; say(WingEvent.NEAR_PERCH) }
    }
    /** Chez les 3-4 ans, un doigt qui reste posé ne monte pas au plafond : le dragon se tient un peu au-dessus de la ligne des perles, là où elles se ramassent encore. */
    private val LEASH = 2.4f
    val momentsDone: Int get() = moment

    private fun hits() {
        if (time - hitAt < 0.9f || r > stopAt) return
        for (b in course.blocks) {
            if (abs(b.t - t) > b.rt + 1.5f || y < b.y0 - 1.3f || y > b.y1 + 1.3f) continue; val dx = x - b.x; if (abs(dx) > b.rx + 1.7f) continue
            hitAt = time; shake = 1f; bumps++; val top = b.y1 + 1.3f - y; val bot = y - b.y0 + 1.3f; val side = b.rx + 1.7f - abs(dx)
            if (min(top, bot) < side) { if (top < bot) { vy = 9f; oy += min(1f, top) } else { vy = -9f; oy -= min(1f, bot) } } else { val s = if (dx >= 0f) 1f else -1f; vx = 15f * s; wantX = (b.x - plan.px(t) + s * (b.rx + 7f)).coerceIn(-plan.half(t), plan.half(t)); steered = 0f }
            say(WingEvent.BUMP); return
        }
    }
    /** Vers quel trésor l'enfant tourne : il s'est écarté de la ligne ([gx]) de son côté, ou il vient de pousser de ce côté plus que la ligne elle-même ([leaned]). */
    private fun wish(gx: Float): Prize? { val far = if (band == 0) 2.4f else 3.4f; for (q in prizes) { if (q.state != 0 || q.t < r + 1f) continue; if (q.t > r + 80f) break; val g = if (q.x > course.lx(q.t)) 1f else -1f; if (leaned * g > far || (wantX - gx) * g > far + 1f || (wantX - q.x) * g > -3f) return q }; return null }
    private fun take(q: Prize) {
        q.state = 1; prizeN++; score += if (q.kind == Prize.CHEST) Prize.GOLD else Prize.POINTS; say(WingEvent.PRIZE, q.kind); boost = max(boost, 1.2f)
        when (q.kind) { Prize.MAGNET -> { magnet = Prize.MAGNET_T; swarm() }; Prize.BLAZE -> { blaze = min(SUPER_MAX, blaze + Prize.BLAZE_T); refuel(1f) }; Prize.RUSH -> { rush = Prize.RUSH_T; boost = max(boost, Prize.RUSH_T) }; else -> { } }; refuel(0.35f)
    }
    /** L'aimant fait lever des perles dans tout le couloir : elles viennent toutes seules. */
    private fun swarm() {
        for (i in 0 until 20) { val q = r + 26f + i * 6.2f; if (q > stopAt - 20f) break; val a = (chance(i, seedOf + prizeN) - 0.5f) * 1.8f * plan.half(q); val b = max((chance(i, seedOf + prizeN + 40) - 0.4f) * plan.lift(q), max(land.at(plan.px(q) + a, q) + 5f, plan.water + 4f) - plan.py(q)); if (b < plan.lift(q) && course.free(q, a, b)) { val at = orbs.indexOfFirst { it.t > q }; orbs.add(if (at < 0) orbs.size else at, Orb(q, a, b, true)) } }
    }
    private fun grab(t0: Float, dt: Float) {
        val wide = when (band) { 0 -> 5.8f; 1 -> 4.8f; else -> 4.0f }; for (q in prizes) { if (q.state == 1) { q.age += dt; continue }; val d = q.t - r; if (d > 6f) break; if (d < -3f) continue; val dx = q.x - ox; val dy = (q.y - oy) * 0.72f; if (dx * dx + dy * dy < wide * wide && turned < 6f) take(q) }
        burn?.let { for (q in it.gifts) { if (q.state == 1) { q.age += dt; continue }; val d = q.t - r; if (q.state != 0 || q.drop > 0f || d > 6f || d < -3f) continue; val dx = q.x - ox; val dy = (q.y - oy) * 0.72f; if (dx * dx + dy * dy < wide * wide && turned < 6f) take(q) } }
        while (iOrb < orbs.size && orbs[iOrb].t < r - 40f) iOrb++
        for (i in iOrb until orbs.size) { val o = orbs[i]; if (o.t > max(r + 26f, if (magnet > 0f) r + 34f else 0f)) break; if (o.taken || o.drop > 0f || (o.side && o.got == 0f && turned > 6f && magnet <= 0f)) continue
            if (o.got > 0f) { o.got += dt; val k = sat(o.got / o.span); o.ax = mix(o.x, ox, k * k); o.ay = mix(o.y, oy, k * k); o.at = mix(o.t, r + 1.5f, k * k); if (k >= 1f) { o.taken = true; orbN++; score++; say(WingEvent.ORB, orbN); supply(1) }; continue }; if (!o.side && !o.told && o.t < r - 5f) { o.told = true; row = 0 }
            val dt2 = o.t - r; val dx = o.x - ox; val dy = o.y - oy; if (dt2 < 7f && dt2 > -4f && dx * dx + dy * dy < reach * reach) o.got = 0.001f else if (magnet > 0f && dt2 < 34f && dt2 > -6f) { o.got = 0.001f; o.span = 0.40f } }
        for (o in hoops) { if (o.state > 0) { o.age += dt; continue }; if (o.t in t0..r) { val dx = o.x - ox; val dy = o.y - oy; if (dx * dx + dy * dy < o.r * o.r * 1.1f) { o.state = 1; boost = max(boost, 1.7f); if (o.hard) { hardN++; score += 10; refuel(0.30f); say(WingEvent.HARD) } else { ringN++; score += 3; refuel(0.12f); say(WingEvent.RING) } } } }
    }
    /** Il y a quelque chose à allumer devant : le bouton de feu s'illumine. */
    var aim: Target? = null; private set
    private fun breath(dt: Float) {
        val far = if (blaze > 0f) 98f else 70f; var near: Target? = null; if (!show) for (q in targets) { if (q.way != null && q.t - t in -40f..460f) drift(q, dt); if (!q.done && q.t - t in 4f..far && faces(q) && (near == null || q.t < near.t)) near = q }; burn?.let { if (it.clashing || it.open) near = it.mark }; if (r > stopAt - 60f) near = duel?.aim() ?: near; aim = near
        for (q in targets) if (q.done) q.age += dt
        val a = aim; val auto = (band == 0 || show) && a != null && (a.kind == Target.LAMP || a.t - t < 48f); val clash = burn?.clashing == true
        if (!endless) {
            if (clash) dry = false else if (dry && (if (fireHeld) fuel >= 0.35f else fuel >= 0.20f)) dry = false
            if (fireHeld && !dry && !clash && blaze <= 0f) { rested = 0f; fuel -= dt / tank; if (fuel <= 0f) { fuel = 0f; dry = true; say(WingEvent.EMPTY) } } else { rested += dt; if (rested > 0.45f) refuel(dt / (if (r > stopAt) 5f else 9f)) }
        }
        val go = (fireHeld && !dry) || auto || (blaze > 0f && band == 0)
        if (go) { if (fire <= 0.05f && time - fireAt > 0.35f) { fireAt = time; say(WingEvent.FIRE) }; fire = 1f } else fire = max(0f, fire - dt * 2.4f)
        if (fire > 0.4f && a != null && a.kind == Target.LAMP) duel?.warm(a, dt)
        if (fire > 0.4f) burn?.warm(dt)
        if (fire > 0.4f) for (q in targets) { val d = q.t - t; if (q.done || d < 1f || d > (if (blaze > 0f) 96f else 64f) || !faces(q)) continue; q.heat += if (blaze > 0f) dt * 2f else dt; if (q.heat > (if (q.kind == Target.TORCH || q.kind == Target.KITE) 0.14f else 0.45f) + d / 95f) burn(q) }
        // la glace ou la cage sur le chemin finit toujours par céder
        for (q in targets) if (!q.done && (q.kind == Target.ICE || q.kind == Target.FRIEND) && t > q.t - 7f) { if (band > 0 && abs(q.x - x) < q.r + 1.5f) { shake = 0.8f; hitAt = time; say(WingEvent.BUMP) }; burn(q) }
        // un cerf-volant laissé derrière : la série repart de zéro
        for (q in targets) if (!q.done && !q.told && q.way != null && q.t < t - 3f) { q.told = true; chain = 0 }
        for (q in targets) if (!q.told && q.kind == Target.FRIEND && q.t - t < 150f) { q.told = true; say(WingEvent.CAGE) }
        if (friend > 0f) friend += dt
    }
    /** Le souffle peut-il l'atteindre ? Il s'ouvre en éventail ; un cerf-volant se vise, surtout chez les grands (chez les petits, le feu part tout seul). */
    private fun faces(q: Target): Boolean { val d = q.t - t; if (q.way == null) return abs(q.x - x) < 20f + d * 0.7f; val w = when (band) { 0 -> 7f + d * 0.22f; 1 -> 8f + d * 0.30f; else -> 5f + d * 0.17f } * (if (blaze > 0f) 1.8f else 1f); return abs(q.x - x) < w && abs((q.y - plan.py(q.t)) - (y - plan.py(t))) < w + 4f }
    private fun drift(q: Target, dt: Float) {
        val w = q.way ?: return; if (q.done) return; val a = time * w.rate + w.phase; val s = sin(a); val c = kotlin.math.cos(a)
        if (w.sort == KiteWay.RUN && q.t - t < 58f && w.ran < 190f) w.ran += speed * 0.62f * dt; val dx = when (w.sort) { KiteWay.ROUND -> w.amp * c; KiteWay.RISE -> 0.8f * c; else -> w.amp * s }; val dy = when (w.sort) { KiteWay.ROUND -> w.amp * 0.8f * s; KiteWay.RISE -> w.amp * s; else -> 1.3f * sin(a * 0.7f + 1f) }
        w.lean = w.rate * (when (w.sort) { KiteWay.ROUND -> -w.amp * s; KiteWay.RISE -> 0f; else -> w.amp * c }); q.t = w.t0 + w.ran; val h = plan.half(q.t); val l = plan.lift(q.t); q.x = plan.px(q.t) + (w.ox + dx).coerceIn(-h, h); q.y = max(plan.py(q.t) + (w.oy + dy).coerceIn(-l, l + 3f), max(land.at(q.x, q.t) + 7f, plan.water + 6f))
    }
    private fun burn(q: Target) { q.done = true; when (q.kind) { Target.KITE -> { kiteN++; chain++; score += 10 * (if (active) min(chain, 3) else 1); say(WingEvent.KITE, chain); if (targets.none { !it.done && it.way?.flock == q.way?.flock }) { boost = max(boost, 2.4f); say(WingEvent.FLOCK) } }; Target.TORCH -> { lightN++; score += 5; land.set.hearths.getOrNull(q.id)?.lit = 1f; say(WingEvent.LIGHT, lightN) }; Target.ICE -> say(WingEvent.MELT); else -> { friend = 0.01f; score += 20; say(WingEvent.FRIEND) } } }

    /** Le dragon plane jusqu'au perchoir et s'y pose. */
    private fun land(dt: Float) {
        val D = 5.2f; val u = sat(since / D); val e = u * u * (3f - 2f * u); val t1 = perchT - 1.5f; val a = t; val ox0 = x; val oy0 = y
        // courbe d'Hermite : la vitesse de départ, puis l'arrêt
        val h00 = 2f * u * u * u - 3f * u * u + 1f; val h10 = u * u * u - 2f * u * u + u; val h01 = 1f - h00; t = h00 * p0[0] + h10 * p0[3] * D + h01 * t1
        x = mix(plan.px(t) + (p0[1] - plan.px(p0[0])) * (1f - e), plan.px(perchT), e); y = mix(p0[2] + (plan.py(t) - plan.py(p0[0])) * 0.6f, perchY + PERCH_H, e) + 7f * sin(u * PI_F) * (0.4f + 0.6f * u)
        // toujours au-dessus du bord du perchoir, même quand on arrive du fond de la vallée
        val far = perchT - t; y = max(y, perchY + PERCH_H + 2.8f * step01(2f, 9f, far) - 0.55f * max(0f, far - 24f))
        ox = x - plan.px(t); oy = y - plan.py(t); r = t; vx = (x - ox0) / dt; vy = (y - oy0) / dt; speed = max(0.1f, (t - a) / dt); landing = step01(0.62f, 1f, u); beat = if (u > 0.55f && u < 0.98f) 1f else 0.15f; fold = 0f
        if (u >= 1f) { state = State.WAIT; since = 0f; vx = 0f; vy = 0f; speed = 0f; beat = 0f; say(WingEvent.LANDED) }
    }
    companion object { const val PERCH_H = 1.02f; const val GLIDE = 7f; /** Une super flamme toutes les tant de perles de suite ; ce qu'elle dure, et ce qu'on peut garder. */ const val SUPER_ROW = 40; const val SUPER_T = 4f; const val SUPER_MAX = 10f }
    /** Cap et assiette, d'après la vitesse. */
    fun yaw(): Float = if (state == State.WAIT || state == State.FEAST) 0f else if (dueling) -(heading(r + 3f) + atan2(vx * 0.8f, max(speed, 8f))) else -atan2(plan.px(t + 6f) - plan.px(t) + vx * 6f / max(speed, 8f) * 0.8f, 6f) * (1f - landing)
    private fun slope(): Float = if (dueling) duel!!.ring.let { (it.y(r - stopAt + 6f) - it.y(r - stopAt)) / 6f } else (plan.py(t + 6f) - plan.py(t)) / 6f
    fun pitch(): Float = if (state == State.WAIT || state == State.FEAST) 0f else (atan2(slope() * speed + vy, max(speed, 12f)) * 0.85f) * (1f - landing) + 0.30f * landing * (1f - step01(0.85f, 1f, landing))
    fun roll(): Float { val c = if (dueling) (heading(r + 9f) - heading(r + 1f)) / 8f else (plan.px(t + 14f) - 2f * plan.px(t + 7f) + plan.px(t)) / 49f; return (-vx * 0.042f - c * 22f).coerceIn(-0.85f, 0.85f) * (1f - landing) }
}
