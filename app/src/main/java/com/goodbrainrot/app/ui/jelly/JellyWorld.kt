package com.goodbrainrot.app.ui.jelly

import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Animaux en gelée — le monde animé. Il joue à l'écran ce que les règles (JellyBoard) décident : chaque gelée est un
// petit ressort (écrasement, penché, onde), les cascades s'enchaînent, les éclats volent. Avancé par le fil de rendu ;
// l'interface lui parle sous verrou (synchronized(world)) et lit ses évènements dans [events].
// ===========================================================================

/** Ce que l'écran doit faire entendre, dire ou afficher. */
internal class JEvent(val type: Int, val a: Int = 0, val b: Int = 0) {
    companion object {
        const val GRAB = 0; const val SWAP = 1; const val REFUSE = 2; const val BURST = 3; const val COMBO = 4; const val BORN = 5; const val BLAST = 6
        const val ICE = 7; const val HONEY = 8; const val BALLOON = 9; const val EGG = 10; const val GOAL_TICK = 11; const val GOAL_DONE = 12
        const val COUNT = 13; const val WON = 14; const val SHUFFLE = 15; const val POKE = 16; const val NODE = 17; const val LOCKED = 18; const val LAND = 19
        const val PARTY = 20; const val CRY = 21; const val READY = 22
    }
}

/** Une gelée à l'écran. Position en cases (plateau) ou en pixels (scènes). */
internal class JActor(val id: Int, var kind: Int, var power: Int) {
    var cell = -1
    var x = 0f; var y = 0f; var vx = 0f; var vy = 0f; var tx = 0f; var ty = 0f
    var falling = false; var wait = 0f; var topY = -99f
    var sq = 1f; var sqv = 0f; var sh = 0f; var shv = 0f; var wob = 0f; var wobP = 0f
    var yaw = 0f; var yawT = 0f; var pitch = 0f; var roll = 0f; var rollV = 0f
    var size = 1f; var sizeT = 1f; var sizeV = 0f
    var blink = 1f; var blinkT = 1f + Random.nextFloat() * 4f; var mouth = 0.18f; var mouthT = 0.18f
    var lookX = 0f; var lookY = 0f; var lookTX = 0f; var lookTY = 0f
    var glow = 0f; var white = 0f; val phase = Random.nextFloat() * 6.28f
    var merge = false; var dead = false; var held = false; var mood = 0f

    fun poke(k: Float) { sqv -= 5.5f * k; wob = min(0.06f, wob + 0.03f * k); mood = max(mood, 0.5f) }
}

/** Un petit animal (ou une étincelle) qui vole vers son but. */
private class Flyer(val kind: Int, val goal: Int, val x0: Float, val y0: Float, val bend: Float, val dur: Float, val s0: Float) { var t = 0f }
private class Timed(var t: Float, val run: () -> Unit)

/** Liste de dessins 3D, remplie sous verrou puis dessinée hors verrou. */
internal class JDrawList(cap: Int) {
    val f = FloatArray(cap * N); var n = 0; private val max = cap
    fun add(mesh: Int, x: Float, y: Float, size: Float, depth: Float, flags: Int = 0): Int {
        if (n >= max || size < 0.5f) return -1
        val o = n++ * N
        java.util.Arrays.fill(f, o, o + N, 0f)
        f[o] = mesh.toFloat(); f[o + 1] = x; f[o + 2] = y; f[o + 3] = size; f[o + 4] = depth; f[o + 5] = 1f; f[o + 9] = 1f; f[o + 10] = 0.18f; f[o + 14] = 1f
        f[o + 20] = 1f; f[o + 22] = 1f; f[o + 23] = 1f; f[o + 24] = 1f; f[o + 25] = flags.toFloat()
        return o
    }
    fun copyFrom(s: JDrawList) { n = s.n; System.arraycopy(s.f, 0, f, 0, n * N) }
    companion object {
        /** maille x y taille profondeur | écrasement penchéX penchéZ onde | yeux bouche regardX regardY | phase gonflement | lacet tangage roulis | lueur blanc opacité givre | teinte rvb | drapeaux */
        const val N = 26
        const val ICE = 1; const val MIRROR = 2
        const val M_STAR = 8; const val M_EGG = 7; const val M_ICE = 9; const val M_BALLOON = 10; const val M_BASKET = 11; const val M_RING = 12; const val M_PUCK = 13; const val M_DROP = 14
    }
}

/** Lot de rectangles d'effets (voir FX_FS). */
internal class JFxList(cap: Int) {
    val f = FloatArray(cap * N); var n = 0; private val max = cap
    fun add(kind: Int, p: Float, x: Float, y: Float, w: Float, h: Float, rot: Float, r: Float, g: Float, b: Float, a: Float) {
        if (n >= max || a <= 0.004f) return
        val o = n++ * N
        f[o] = kind.toFloat(); f[o + 1] = p; f[o + 2] = x; f[o + 3] = y; f[o + 4] = w; f[o + 5] = h; f[o + 6] = rot; f[o + 7] = r; f[o + 8] = g; f[o + 9] = b; f[o + 10] = a
    }
    fun copyFrom(s: JFxList) { n = s.n; System.arraycopy(s.f, 0, f, 0, n * N) }
    companion object {
        const val N = 11
        const val SOFT = 0; const val GLOW = 1; const val TWINKLE = 2; const val RING = 3; const val SHARD = 4; const val PAPER = 5; const val BEAM = 6; const val STAR = 7; const val DIGIT = 8
    }
}

/** Couleurs d'un monde : haut et bas du mur, sol, humeur (arc-en-ciel, teinte des jouets, lueur, graine), verre du plateau. */
internal class JPalette(val top: FloatArray, val low: FloatArray, val floor: FloatArray, val mood: FloatArray, val glass: FloatArray, val puck: FloatArray)

internal class JellyWorld {
    companion object {
        const val MAP = 0; const val PLAY = 1; const val END = 2
        const val P_INTRO = 0; const val P_IDLE = 1; const val P_BUSY = 2; const val P_WIN = 3
        private const val MAX_PARTS = 620
        private const val UNIT = 0.050f            // secondes par case pour une onde qui court
        private const val G = 46f                  // chute (cases/s²)
        private fun c(r: Float, g: Float, b: Float) = floatArrayOf(r, g, b)
        val PALETTES = arrayOf(
            JPalette(c(.36f, .24f, .52f), c(.60f, .42f, .74f), c(.86f, .66f, .90f), floatArrayOf(1f, .95f, .35f, .2f), c(.36f, .24f, .55f), c(1f, .48f, .72f)),
            JPalette(c(.10f, .32f, .62f), c(.45f, .78f, .95f), c(.80f, .93f, 1f), floatArrayOf(.75f, .5f, .3f, .6f), c(.10f, .32f, .58f), c(.36f, .80f, 1f)),
            JPalette(c(.62f, .26f, .06f), c(1f, .70f, .22f), c(1f, .86f, .48f), floatArrayOf(.7f, .1f, .35f, .4f), c(.50f, .22f, .08f), c(1f, .70f, .10f)),
            JPalette(c(.16f, .50f, .90f), c(.70f, .90f, 1f), c(1f, .86f, .92f), floatArrayOf(1f, .3f, .3f, .8f), c(.16f, .36f, .72f), c(1f, .42f, .42f)),
            JPalette(c(.20f, .48f, .30f), c(.72f, .90f, .55f), c(.98f, .93f, .70f), floatArrayOf(.8f, .7f, .3f, .33f), c(.16f, .38f, .28f), c(.45f, .85f, .35f)),
            JPalette(c(.12f, .08f, .34f), c(.46f, .18f, .60f), c(.62f, .36f, .86f), floatArrayOf(1f, 0f, .4f, .7f), c(.18f, .11f, .42f), c(.70f, .45f, 1f)),
        )
        private val BALLOONS = arrayOf(c(1f, .28f, .45f), c(.30f, .68f, 1f), c(1f, .80f, .15f), c(.45f, .85f, .40f), c(.72f, .45f, 1f))
        private const val TAU = 6.2831855f
    }

    val events = ConcurrentLinkedQueue<JEvent>()
    private fun say(t: Int, a: Int = 0, b: Int = 0) { events.add(JEvent(t, a, b)) }

    var lay = JellyLayout(1080f, 2000f, 3f, 0f, 0f, 0f, 0f)
    var mode = MAP; private set
    var phase = P_INTRO; private set
    var time = 0f; private set
    /** 0 : tout ; 1 : téléphone à la peine (moins d'éclats). */
    var quality = 0
    private val rnd = Random(System.nanoTime())

    // décor : le monde affiché et celui d'où l'on vient
    var room = 0; private set
    var roomFrom = 0; private set
    var roomMix = 1f; private set
    var pan = 0f; private set
    var flash = 0f; private set
    var dim = 0f; private set
    private var shake = 0f; private var punch = 0f; private var punchV = 0f

    val draws = JDrawList(260); val under = JFxList(420); val over = JFxList(1100)

    // =========================================================================== partie
    var board: JellyBoard? = null; private set
    var levelNo = 0; private set                    // 0 : mode calme
    private var tune = AgeRules.of(AgeBand.UNSET).jelly
    private val actors = ArrayList<JActor>()
    private val byId = HashMap<Int, JActor>()
    private val timed = ArrayList<Timed>()
    private val flyers = ArrayList<Flyer>()
    private var goalActors = ArrayList<JActor>()
    /** Compteurs affichés : ils montent quand l'animal arrive, pas avant. */
    val shown = IntArray(4)
    private val goalPop = FloatArray(4)
    val cellGlow = FloatArray(81); val iceCrack = FloatArray(81); private val icePop = FloatArray(81)
    val honeyShow = FloatArray(81)
    private val balloonShow = BooleanArray(81); private val balloonV = FloatArray(81)
    val iceShow = IntArray(81)
    /** Niveau de zoom d'arrivée du plateau (0 → 1). */
    var boardIn = 0f; private set
    private var introT = 0f; private var settleT = 0f; private var idleT = 0f
    private var hint: JMove? = null; private var hintT = 0f
    var hintsShown = 0; private set
    private var counted = false; private var comboNow = 0
    private var selected = -1
    private var liveScore = 0
    /** Compteur de cascade au milieu de l'écran : « ×3 ». */
    private var comboShow = 0; private var comboT = 9f; private var comboX = 0f; private var comboY = 0f

    // doigt
    private var held: JActor? = null; private var hx = 0f; private var hy = 0f; private var fx = 0f; private var fy = 0f; private var fingerIn = false
    private var other: JActor? = null; private var dragDist = 0f; private var heldT = 0f
    private var queueA = -1; private var queueB = -1

    fun startLevel(number: Int, band: AgeBand, seed: Long) {
        val b = if (number > 0) JellyLevels.of(number).build(band, seed) else JellyLevels.calm(band, seed)
        tune = AgeRules.of(band).jelly
        setBoard(b, number)
        goRoom(if (number > 0) (number - 1) / JellyLevels.PER_WORLD else 5)
    }

    private fun setBoard(b: JellyBoard, number: Int) {
        board = b; levelNo = number; mode = PLAY; phase = P_INTRO
        actors.clear(); byId.clear(); timed.clear(); flyers.clear(); goalActors.clear(); shown.fill(0); goalPop.fill(0f)
        cellGlow.fill(0f); iceCrack.fill(0f); icePop.fill(0f); held = null; other = null; queueA = -1; hint = null; selected = -1
        boardIn = 0f; introT = 0f; settleT = 0f; idleT = 0f; comboT = 9f; hintsShown = 0; liveScore = 0; dim = 0f; partsClear()
        lay.board(b.w, b.h, b.goals.size, b.goals.any { it.type == JGoalType.EGG })
        for (c in 0 until b.n) {
            iceShow[c] = b.ice[c]; honeyShow[c] = b.honey[c].toFloat(); balloonShow[c] = b.balloon[c]; balloonV[c] = 0f
            val p = b.cells[c] ?: continue
            val a = actor(p.id, p.kind, p.power, c)
            // les animaux pleuvent, colonne après colonne
            a.topY = topRow(b.cx(c)); a.y = a.topY - 1.4f; a.falling = true
            a.wait = 0.55f + (b.h - 1 - b.cy(c)) * 0.075f + b.cx(c) * 0.045f + rnd.nextFloat() * 0.03f
            if (b.ice[c] > 0) { a.y = b.cy(c).toFloat(); a.falling = false; a.wait = 0f; a.size = 0f }
        }
        b.goals.forEachIndexed { i, g ->
            val a = JActor(-10 - i, when (g.type) { JGoalType.ANIMAL -> g.kind; JGoalType.EGG -> JKind.EGG; JGoalType.POWER -> JKind.STAR; JGoalType.ICE -> 20; JGoalType.HONEY -> 21; else -> 22 }, 0)
            a.size = 0f; a.sizeT = 1f; goalActors.add(a)
        }
    }

    private fun topRow(x: Int): Float { val b = board!!; for (y in 0 until b.h) if (b.open[b.at(x, y)]) return y.toFloat(); return 0f }
    private fun actor(id: Int, kind: Int, power: Int, c: Int): JActor {
        val b = board!!; val a = JActor(id, kind, power)
        a.cell = c; a.tx = b.cx(c).toFloat(); a.ty = b.cy(c).toFloat(); a.x = a.tx; a.y = a.ty
        actors.add(a); byId[id] = a; return a
    }
    private fun after(t: Float, run: () -> Unit) { timed.add(Timed(t, run)) }
    private fun at(c: Int): JActor? { val p = board?.cells?.getOrNull(c) ?: return null; return byId[p.id] }

    /** Nouvelle taille d'écran (rotation, fenêtre) : tout se replace, la partie continue. */
    fun relayout(l: JellyLayout) {
        lay = l
        board?.let { b -> l.board(b.w, b.h, b.goals.size, b.goals.any { it.type == JGoalType.EGG }) }
        if (mode == MAP) clampScroll()
    }

    // ------------------------------------------------------------------ doigt
    private fun toX(px: Float) = (px - lay.bx) / lay.cell - 0.5f
    private fun toY(py: Float) = (py - lay.by) / lay.cell - 0.5f

    fun down(px: Float, py: Float) {
        fingerIn = true; fx = px; fy = py
        when (mode) { MAP -> mapDown(px, py); END -> endTap(px, py); else -> playDown(px, py) }
    }
    fun move(px: Float, py: Float) {
        fx = px; fy = py
        when (mode) { MAP -> mapMove(px, py); PLAY -> playMove() }
    }
    fun up(px: Float, py: Float, cancel: Boolean = false) {
        fingerIn = false; fx = px; fy = py
        when (mode) { MAP -> mapUp(cancel); PLAY -> playUp(cancel) }
    }

    private fun playDown(px: Float, py: Float) {
        if (phase == P_INTRO && introT < 1.6f) { introT = 1.6f; return }         // un toucher abrège la présentation
        for (i in goalActors.indices) if (abs(px - lay.goalX[i]) < lay.goalS * 0.6f && abs(py - lay.goalY[i]) < lay.goalS * 0.7f) {
            goalActors[i].poke(1.2f); say(JEvent.POKE, goalActors[i].kind, 1); return
        }
        if (phase == P_WIN) return
        val x = toX(px); val y = toY(py)
        // la gelée la plus proche du doigt : un petit doigt vise rarement juste
        var best: JActor? = null; var bd = 0.80f
        for (a in actors) { if (a.dead || a.merge) continue; val dx = a.x - x; val dy = a.y - y; val d = sqrt(dx * dx + dy * dy); if (d < bd) { bd = d; best = a } }
        val a = best ?: return
        if (a.falling) return
        idleT = 0f
        val b = board!!
        hint?.let { free(at(it.a)); if (it.b >= 0) free(at(it.b)) }; hint = null
        if (!b.movable(a.cell)) { a.poke(0.6f); iceCrack[a.cell] = max(iceCrack[a.cell], 0.25f); say(JEvent.REFUSE); return }
        held = a; a.held = true; hx = x; hy = y; dragDist = 0f; heldT = 0f
        a.sizeT = 1.15f; a.sqv += 3.2f; a.mouthT = 0.9f; a.wob = 0.03f
        say(JEvent.GRAB, a.kind)
    }

    private fun playMove() {
        val a = held ?: return
        val b = board!!; val dx = toX(fx) - hx; val dy = toY(fy) - hy
        dragDist = max(dragDist, max(abs(dx), abs(dy)))
        val hor = abs(dx) >= abs(dy); val main = if (hor) dx else dy
        if (abs(main) < 0.10f) { follow(a, dx, dy); free(other); other = null; return }
        val c = a.cell; val x = b.cx(c) + (if (hor) sign(dx).toInt() else 0); val y = b.cy(c) + (if (hor) 0 else sign(dy).toInt())
        val q = b.at(x, y); val o = if (q >= 0 && b.movable(q)) at(q) else null
        if (o !== other) { free(other); other = o }
        val works = o != null && !o.falling && (phase == P_BUSY || b.swapWorks(c, q))
        val m = min(abs(main), 1f)
        // possible : les deux gelées glissent l'une autour de l'autre ; sinon elle résiste comme un élastique
        val go = if (works) m else 0.34f * (1f - exp(-m * 2.4f))
        val sx = if (hor) sign(dx) * go else dx.coerceIn(-0.10f, 0.10f); val sy = if (hor) dy.coerceIn(-0.10f, 0.10f) else sign(dy) * go
        follow(a, sx, sy)
        if (o != null) { val k = if (works) go else go * 0.35f; o.tx = b.cx(q) - (if (hor) sign(dx) * k else 0f); o.ty = b.cy(q) - (if (hor) 0f else sign(dy) * k); o.lookTX = -sign(dx); o.mouthT = 0.6f }
        if (works && m > 0.52f) commit(a, o!!)
    }
    private fun follow(a: JActor, dx: Float, dy: Float) { val b = board!!; a.tx = b.cx(a.cell) + dx; a.ty = b.cy(a.cell) + dy }
    private fun free(a: JActor?) { if (a != null) { val b = board!!; a.tx = b.cx(a.cell).toFloat(); a.ty = b.cy(a.cell).toFloat(); a.mouthT = 0.18f } }
    private fun release() { held?.let { it.held = false; it.sizeT = 1f; it.mouthT = 0.18f }; held = null; other = null }

    private fun commit(a: JActor, o: JActor) {
        val ca = a.cell; val cb = o.cell
        release()
        if (phase != P_IDLE) {            // cascade en cours : le geste part dès qu'elle se calme
            free(a); free(o); queueA = a.id; queueB = o.id; a.glow = 0.4f; return
        }
        swap(a, o, ca, cb)
    }

    private fun swap(a: JActor, o: JActor, ca: Int, cb: Int): Boolean {
        val b = board!!
        if (!b.trySwap(ca, cb)) { free(a); free(o); a.rollV += 7f; o.rollV -= 5f; say(JEvent.REFUSE); return false }
        a.cell = cb; o.cell = ca; free(a); free(o)
        a.wob = 0.035f; o.wob = 0.035f
        selected = -1; busy(0.09f); say(JEvent.SWAP)
        return true
    }
    private fun busy(t: Float) { phase = P_BUSY; settleT = t; idleT = 0f; hint = null; counted = false }

    private fun playUp(cancel: Boolean) {
        val a = held ?: return; val o = other; val b = board!!
        val dx = toX(fx) - hx; val dy = toY(fy) - hy
        release(); free(a); free(o)
        if (cancel) return
        if (dragDist < 0.22f) {
            // un simple toucher : un pouvoir part, sinon on choisit la gelée (puis sa voisine)
            if (phase == P_IDLE && b.tryFire(a.cell)) { a.poke(1.5f); busy(0.06f); selected = -1; return }
            val s = selected
            if (phase == P_IDLE && s >= 0 && s != a.cell && b.adjacent(s, a.cell)) { val f = at(s); selected = -1; if (f != null) { swap(f, a, s, a.cell); return } }
            selected = if (s == a.cell) -1 else a.cell
            a.poke(1.3f); say(JEvent.POKE, a.kind, 0)
        } else if (o != null && max(abs(dx), abs(dy)) > 0.26f) {
            // un petit coup de doigt suffit
            if (phase == P_IDLE) swap(a, o, a.cell, o.cell) else { queueA = a.id; queueB = o.id }
        } else { a.rollV += 5f; say(JEvent.REFUSE) }
    }

    // ------------------------------------------------------------------ déroulement
    private fun updatePlay(dt: Float) {
        val b = board ?: return
        introT += dt
        boardIn = min(1f, boardIn + dt * 2.6f)
        if (phase == P_INTRO) {
            dim += ((if (introT < 1.75f && b.goals.isNotEmpty()) 0.45f else 0f) - dim) * min(1f, dt * 7f)
            if (introT > 1.75f && actors.none { it.falling }) { phase = P_IDLE; dim = 0f; idleT = 0f; say(JEvent.READY) }
        } else dim = max(0f, dim - dt * 2f)
        // actions prévues
        var i = 0
        while (i < timed.size) { val t = timed[i]; t.t -= dt; if (t.t <= 0f) { timed.removeAt(i); t.run() } else i++ }
        flyers.removeAll { f ->
            f.t += dt / f.dur
            if (f.t >= 1f) { arrive(f); true } else { if (rnd.nextFloat() < dt * 30f) { flyPos(f); part(JFxList.TWINKLE, 0f, px, py, 0f, 0f, 0.35f, lay.cell * 0.16f, 0f, JellyGeo.TINT[min(f.kind, 8)], 0f, 0f) }; false }
        }
        if (phase == P_BUSY) {
            if (timed.isEmpty() && actors.none { it.falling }) {
                settleT -= dt
                if (settleT <= 0f) { val s = b.step(); if (s != null) playStep(s) else settled() }
            }
        } else if (phase == P_IDLE) {
            idleT += dt
            if (queueA >= 0) { val x = byId[queueA]; val y = byId[queueB]; queueA = -1; if (x != null && y != null && !x.dead && !y.dead && b.adjacent(x.cell, y.cell)) swap(x, y, x.cell, y.cell) }
            if (held == null && idleT > tune.hint && phase == P_IDLE) {
                if (hint == null) { hint = b.bestMove(); hintT = 0f; hintsShown++ }
                hintT += dt; showHint(b, dt)
            }
            if (rnd.nextFloat() < dt * 1.6f && actors.isNotEmpty()) { val a = actors[rnd.nextInt(actors.size)]; if (!a.held) when (rnd.nextInt(4)) { 0 -> a.sqv += 3f; 1 -> a.yawT = (rnd.nextFloat() - 0.5f) * 1.1f; 2 -> { a.lookTX = rnd.nextFloat() * 2f - 1f; a.lookTY = rnd.nextFloat() - 0.5f }; else -> { a.yawT = 0f; a.lookTX = 0f; a.lookTY = 0f; a.poke(0.4f) } } }
        }
        heldT += dt
        if (comboT < 9f) comboT += dt
        for (c in 0 until b.n) {
            cellGlow[c] = max(0f, cellGlow[c] - dt * 2.8f)
            icePop[c] = max(0f, icePop[c] - dt * 4f)
            honeyShow[c] += (b.honey[c] - honeyShow[c]) * min(1f, dt * (if (honeyGo[c]) 9f else 0f))
            if (balloonShow[c]) balloonV[c] += dt
        }
        if (selected >= 0) { cellGlow[selected] = max(cellGlow[selected], 0.55f + 0.2f * sin(time * 7f)); if (at(selected) == null) selected = -1 }
        for (g in goalPop.indices) goalPop[g] = max(0f, goalPop[g] - dt * 3f)
        var k = 0; while (k < actors.size) { if (actors[k].dead) { byId.remove(actors[k].id, actors[k]); actors.removeAt(k) } else { actorStep(actors[k], dt); k++ } }
        for (a in goalActors) spring(a, dt)
    }
    private val honeyGo = BooleanArray(81)

    private fun showHint(b: JellyBoard, dt: Float) {
        val m = hint ?: return; val p = at(m.a) ?: return
        val beat = (hintT % 1.5f)
        cellGlow[m.a] = max(cellGlow[m.a], 0.35f + 0.35f * sin(hintT * 5f).coerceAtLeast(0f))
        if (m.b >= 0) {
            cellGlow[m.b] = max(cellGlow[m.b], 0.35f + 0.35f * sin(hintT * 5f).coerceAtLeast(0f))
            val q = at(m.b) ?: return
            // les deux gelées se penchent l'une vers l'autre
            val k = if (beat < 0.7f) sin(beat / 0.7f * PI.toFloat()) * 0.24f else 0f
            val dx = b.cx(m.b) - b.cx(m.a); val dy = b.cy(m.b) - b.cy(m.a)
            p.tx = b.cx(m.a) + dx * k; p.ty = b.cy(m.a) + dy * k; q.tx = b.cx(m.b) - dx * k; q.ty = b.cy(m.b) - dy * k
            p.lookTX = dx.toFloat(); q.lookTX = -dx.toFloat()
        } else if (beat < dt * 1.5f) p.sqv += 5f
        if (beat < dt * 1.5f) { p.mouthT = 0.7f } else if (beat > 0.8f) p.mouthT = 0.18f
    }
    /** Le geste montré, en pixels (pour la main des premiers niveaux) ; null si rien n'est montré. */
    fun hintLine(out: FloatArray): Boolean {
        val m = hint ?: return false; val b = board ?: return false
        if (phase != P_IDLE || mode != PLAY) return false
        out[0] = lay.bx + (b.cx(m.a) + 0.5f) * lay.cell; out[1] = lay.by + (b.cy(m.a) + 0.5f) * lay.cell
        val e = if (m.b >= 0) m.b else m.a
        out[2] = lay.bx + (b.cx(e) + 0.5f) * lay.cell; out[3] = lay.by + (b.cy(e) + 0.5f) * lay.cell; out[4] = hintT
        return true
    }

    private fun playStep(s: JStep) {
        val b = board!!
        comboNow = s.combo
        val base = if (s.combo == 1) 0.10f else 0.15f
        var last = 0f
        if (s.combo >= 2) { say(JEvent.COMBO, s.combo); comboShow = s.combo; comboT = 0f; var sx = 0f; var sy = 0f; for (q in s.clears) { sx += b.cx(q.cell); sy += b.cy(q.cell) }
            val n = max(1, s.clears.size); comboX = (sx / n + 0.5f); comboY = (sy / n + 0.5f) }
        val merging = HashMap<Int, Int>(); for (n in s.born) for (c in n.from) merging[c] = n.cell
        for (q in s.clears) {
            val a = byId[q.id] ?: continue
            a.falling = false; a.glow = 0.55f
            val into = merging[q.cell]
            if (into != null && q.power == 0) {
                // quatre ou cinq alignés : ils se fondent en une seule gelée à pouvoir
                a.merge = true; a.tx = b.cx(into).toFloat(); a.ty = b.cy(into).toFloat(); a.sizeT = 0.55f
                after(base + 0.10f) { a.dead = true; crumbs(a, 4); collect(q, a) }
                last = max(last, 0.12f)
            } else {
                a.sizeT = 1.18f; a.mouthT = 1f
                after(base + q.delay * UNIT) { burst(a, s.combo); collect(q, a); a.dead = true }
                last = max(last, q.delay * UNIT)
            }
        }
        for (x in s.blasts) { after(base + x.delay * UNIT) { blast(x) }; last = max(last, x.delay * UNIT + 0.08f) }
        for (x in s.hits) { after(base + x.delay * UNIT) { obstacle(x) }; last = max(last, x.delay * UNIT) }
        for (n in s.born) after(base + 0.11f) {
            val a = actor(n.id, n.kind, n.power, n.cell); a.size = 0.3f; a.sizeV = 9f; a.white = 1f; a.wob = 0.06f; a.mood = 1f
            val x = pxX(a.x); val y = pxY(a.y); val c = JellyGeo.TINT[n.kind]
            ring(x, y, lay.cell * 1.3f, c); sparkle(x, y, 12, c); cellGlow[n.cell] = 1f; say(JEvent.BORN, n.power)
            goalOf(JGoalType.POWER)?.let { fly(JKind.STAR, it, x, y) }
        }
        for (e in s.eggs) { val a = byId[e.id] ?: continue
            a.merge = true; a.tx = a.cell % b.w + 0f; a.ty = b.h - 0.42f; a.cell = -1
            after(0.16f) { a.sqv = -6f; say(JEvent.EGG); sparkle(pxX(a.x), pxY(b.h - 0.3f), 10, JellyGeo.TINT[JKind.EGG]) }
            after(0.38f) { a.dead = true; goalOf(JGoalType.EGG)?.let { fly(JKind.EGG, it, pxX(a.x), pxY(a.y)) } }
            last = max(last, 0.30f) }
        after(base + last + 0.05f) { fall(s) }
        settleT = 0.05f
    }

    private fun fall(s: JStep) {
        val b = board!!
        for (f in s.falls) { val a = byId[f.id] ?: continue; a.cell = f.to; a.tx = b.cx(f.to).toFloat(); a.ty = b.cy(f.to).toFloat(); a.falling = true; a.vy = 0f; a.wait = (b.h - 1 - b.cy(f.to)) * 0.016f }
        for (n in s.spawns) {
            val a = actor(n.id, n.kind, 0, n.cell)
            if (n.above > 0) { a.topY = topRow(b.cx(n.cell)); a.y = a.topY - n.above - 0.15f; a.falling = true; a.wait = (b.h - 1 - b.cy(n.cell)) * 0.016f + 0.03f }
            else { a.size = 0f; a.sizeV = 5f; a.wob = 0.05f }
        }
    }

    private fun settled() {
        val b = board!!
        if (!counted) {                  // fin de la cascade : on dit où en est le compte
            counted = true
            val g = b.goals.indexOfFirst { it.type == JGoalType.ANIMAL && !it.complete }
            if (g >= 0 && b.goals[g].done > 0 && lastCount != b.goals[g].done) { lastCount = b.goals[g].done; after(0.25f) { say(JEvent.COUNT, lastCount) } }
        }
        if (b.won) { if (flyers.isEmpty() && timed.isEmpty()) win() ; return }
        if (levelNo == 0) liveScore = b.score
        if (!b.hasMove()) {
            say(JEvent.SHUFFLE)
            for (f in b.reshuffle()) { val a = byId[f.id] ?: continue; a.cell = f.to; a.tx = b.cx(f.to).toFloat(); a.ty = b.cy(f.to).toFloat(); a.rollV = 14f; a.sqv = 4f; val p = b.cells[f.to]; if (p != null) { a.kind = p.kind; a.power = p.power } }
            settleT = 0.55f
            return
        }
        phase = P_IDLE; idleT = 0f; hint = null; comboNow = 0
    }
    private var lastCount = 0

    private fun win() {
        phase = P_WIN; selected = -1; release()
        say(JEvent.PARTY)
        val b = board!!
        // tout le monde saute de joie, quelques gelées éclatent en feu d'artifice
        for (a in actors) { a.mouthT = 1f; a.mood = 3f; val d = a.x * 0.05f + rnd.nextFloat() * 0.08f; after(d) { a.sqv = 8f }; after(d + 0.5f) { a.sqv = 8f } }
        val pop = actors.shuffled(rnd).take(9)
        pop.forEachIndexed { i, a -> after(0.45f + i * 0.11f) { burst(a, 2 + i); a.dead = true } }
        after(1.75f) { say(JEvent.WON, b.moves, b.bestCombo) }
    }

    private fun goalOf(t: JGoalType, kind: Int = -1): Int? = board!!.goals.indexOfFirst { it.type == t && (kind < 0 || it.kind == kind) }.takeIf { it >= 0 }
    private fun collect(q: JClear, a: JActor) { if (q.collected) goalOf(JGoalType.ANIMAL, q.kind)?.let { fly(q.kind, it, pxX(a.x), pxY(a.y)) } }
    private fun fly(kind: Int, goal: Int, x: Float, y: Float) {
        val dx = lay.goalX[goal] - x; val dy = lay.goalY[goal] - y; val d = sqrt(dx * dx + dy * dy)
        flyers.add(Flyer(kind, goal, x, y, (rnd.nextFloat() - 0.5f) * 0.9f, 0.42f + d / (lay.cell * 26f) + rnd.nextFloat() * 0.10f, lay.cell * 0.72f))
    }
    private var px = 0f; private var py = 0f; private var ps = 0f
    private fun flyPos(f: Flyer) {
        val t = f.t * f.t * (2.2f - 1.2f * f.t); val gx = lay.goalX[f.goal]; val gy = lay.goalY[f.goal]
        val dx = gx - f.x0; val dy = gy - f.y0; val k = sin(f.t * PI.toFloat()) * f.bend
        px = f.x0 + dx * t - dy * k * 0.45f; py = f.y0 + dy * t + dx * k * 0.45f - sin(min(1f, f.t * 2.2f) * PI.toFloat()) * lay.cell * 0.4f
        ps = f.s0 + (lay.goalS * 0.42f - f.s0) * t
    }
    private fun arrive(f: Flyer) {
        val g = f.goal; val goal = board!!.goals[g]
        if (shown[g] < goal.count) shown[g]++
        goalPop[g] = 1f; goalActors.getOrNull(g)?.let { it.poke(0.9f); it.mouthT = 0.9f; it.mood = 0.6f }
        sparkle(lay.goalX[g], lay.goalY[g], 4, JellyGeo.TINT[min(f.kind, 8)])
        if (shown[g] >= goal.count) { say(JEvent.GOAL_DONE, g, goalActors[g].kind); ring(lay.goalX[g], lay.goalY[g], lay.goalS * 1.1f, JellyGeo.TINT[JKind.STAR]); goalActors[g].sqv = 8f; goalActors[g].mood = 4f }
        else say(JEvent.GOAL_TICK, shown[g], goal.count)
    }

    // ------------------------------------------------------------------ effets
    private fun pxX(x: Float) = lay.bx + (x + 0.5f) * lay.cell
    private fun pxY(y: Float) = lay.by + (y + 0.5f) * lay.cell

    private fun burst(a: JActor, combo: Int) {
        val x = pxX(a.x); val y = pxY(a.y); val c = JellyGeo.TINT[a.kind]; val s = lay.cell
        val many = (if (quality > 0) 5 else 8) + min(combo, 5)
        for (i in 0 until many) {
            val ang = rnd.nextFloat() * TAU; val v = s * (2.2f + rnd.nextFloat() * (3.6f + combo * 0.5f)); val k = 0.85f + rnd.nextFloat() * 0.3f
            part(JFxList.SHARD, rnd.nextInt(4).toFloat(), x + cos(ang) * s * 0.18f, y + sin(ang) * s * 0.18f, cos(ang) * v, sin(ang) * v - s * 2.6f, 0.75f + rnd.nextFloat() * 0.5f, s * (0.09f + rnd.nextFloat() * 0.11f), rnd.nextFloat() * TAU,
                c, s * 15f, 0.8f, k, (rnd.nextFloat() - 0.5f) * 16f)
        }
        part(JFxList.GLOW, 0f, x, y, 0f, 0f, 0.28f, s * (0.95f + 0.1f * combo), 0f, c, 0f, 0f)
        ring(x, y, s * (0.80f + 0.06f * combo), c); sparkle(x, y, 3 + min(combo, 4), c)
        if (a.cell in cellGlow.indices) cellGlow[a.cell] = 1f
        punchV += 0.10f; if (combo >= 3) shake = max(shake, 0.05f + 0.012f * combo)
        say(JEvent.BURST, combo, a.kind)
    }
    private fun crumbs(a: JActor, n: Int) { val c = JellyGeo.TINT[a.kind]; repeat(n) { val an = rnd.nextFloat() * TAU; val v = lay.cell * 3f; part(JFxList.SHARD, 2f, pxX(a.x), pxY(a.y), cos(an) * v, sin(an) * v - v * 0.5f, 0.5f, lay.cell * 0.08f, 0f, c, lay.cell * 14f, 1f) } }
    private fun ring(x: Float, y: Float, s: Float, c: FloatArray) = part(JFxList.RING, 0.22f, x, y, 0f, 0f, 0.34f, s, 0f, c, 0f, 0f)
    private fun sparkle(x: Float, y: Float, n: Int, c: FloatArray) {
        repeat(n) { val a = rnd.nextFloat() * TAU; val v = lay.cell * (0.8f + rnd.nextFloat() * 3.6f)
            part(JFxList.TWINKLE, 0f, x, y, cos(a) * v, sin(a) * v, 0.45f + rnd.nextFloat() * 0.45f, lay.cell * (0.10f + rnd.nextFloat() * 0.16f), rnd.nextFloat(), c, 0f, 3.2f, 0.4f) }
    }
    private fun blast(x: JBlast) {
        val b = board!!; val s = lay.cell; val cx = pxX(b.cx(x.cell).toFloat()); val cy = pxY(b.cy(x.cell).toFloat()); val c = JellyGeo.TINT[if (x.kind in 0..8) x.kind else 8]
        when (x.power) {
            JPower.ROW -> { val mid = pxX((b.w - 1) / 2f); for (r in -x.reach..x.reach) beam(mid, cy + r * s, b.w * s * 0.62f, 0f, c) }
            JPower.COL -> { val mid = pxY((b.h - 1) / 2f); for (r in -x.reach..x.reach) beam(cx + r * s, mid, b.h * s * 0.62f, PI.toFloat() / 2f, c) }
            JPower.PUFF -> { ring(cx, cy, s * (2.3f + x.reach), c); ring(cx, cy, s * (1.4f + x.reach), JellyGeo.TINT[JKind.STAR]); part(JFxList.GLOW, 0f, cx, cy, 0f, 0f, 0.42f, s * (2.4f + x.reach), 0f, c, 0f, 0f); sparkle(cx, cy, 16, c) }
            JPower.STAR -> {
                part(JFxList.GLOW, 0f, cx, cy, 0f, 0f, 0.7f, s * 3.4f, 0f, JellyGeo.TINT[8], 0f, 0f); sparkle(cx, cy, 22, JellyGeo.TINT[8]); flash = max(flash, 0.35f)
                // un fil de lumière vers chaque animal visé
                for (q in actors) if (!q.dead && (x.kind < 0 || q.kind == x.kind)) { val dx = pxX(q.x) - cx; val dy = pxY(q.y) - cy; val d = sqrt(dx * dx + dy * dy)
                    if (d > 1f) beam(cx + dx / 2f, cy + dy / 2f, d * 0.52f, kotlin.math.atan2(dy, dx), JellyGeo.TINT[q.kind], 0.16f) }
            }
        }
        for (q in actors) { if (q.dead || q.cell < 0) continue; val dx = q.x - b.cx(x.cell); val dy = q.y - b.cy(x.cell); val d = sqrt(dx * dx + dy * dy) + 0.4f; q.shv += dx / d / d * 3f; q.wob = max(q.wob, 0.05f / d) }
        shake = max(shake, 0.09f); punchV += 0.5f; say(JEvent.BLAST, x.power)
    }
    private fun beam(x: Float, y: Float, len: Float, rot: Float, c: FloatArray, thick: Float = 0.42f) = part(JFxList.BEAM, 0f, x, y, 0f, 0f, 0.36f, len, rot, c, 0f, 0f, 1f, 0f, lay.cell * thick)

    private fun obstacle(x: JHit) {
        val b = board!!; val px0 = pxX(b.cx(x.cell).toFloat()); val py0 = pxY(b.cy(x.cell).toFloat()); val s = lay.cell
        when (x.type) {
            JGoalType.ICE -> {
                iceShow[x.cell] = x.left; icePop[x.cell] = 1f; iceCrack[x.cell] = 1f
                val ice = floatArrayOf(0.72f, 0.92f, 1f)
                repeat(if (x.left == 0) 12 else 5) { val a = rnd.nextFloat() * TAU; val v = s * (1.5f + rnd.nextFloat() * 4f); part(JFxList.SHARD, 0f, px0 + cos(a) * s * 0.3f, py0 + sin(a) * s * 0.3f, cos(a) * v, sin(a) * v - s * 2f, 0.8f, s * (0.07f + rnd.nextFloat() * 0.10f), a, ice, s * 16f, 0.5f) }
                sparkle(px0, py0, 6, ice)
                if (x.left == 0) { at(x.cell)?.let { it.sqv = 8f; it.mouthT = 1f; it.mood = 1.5f }; goalOf(JGoalType.ICE)?.let { fly(20, it, px0, py0) } }
                say(JEvent.ICE, x.left)
            }
            JGoalType.HONEY -> {
                honeyGo[x.cell] = true; val hc = floatArrayOf(1f, 0.68f, 0.08f)
                repeat(8) { val a = rnd.nextFloat() * TAU; val v = s * (1f + rnd.nextFloat() * 3f); part(JFxList.SHARD, 2f, px0, py0 + s * 0.2f, cos(a) * v, sin(a) * v - s * 2.4f, 0.8f, s * (0.05f + rnd.nextFloat() * 0.08f), 0f, hc, s * 15f, 0.6f) }
                if (x.left == 0) goalOf(JGoalType.HONEY)?.let { fly(21, it, px0, py0) }
                say(JEvent.HONEY)
            }
            else -> {
                balloonShow[x.cell] = false; val c = BALLOONS[x.cell % BALLOONS.size]
                repeat(12) { val a = rnd.nextFloat() * TAU; val v = s * (3f + rnd.nextFloat() * 5f); part(JFxList.PAPER, 0f, px0, py0, cos(a) * v, sin(a) * v, 0.9f, s * (0.05f + rnd.nextFloat() * 0.05f), a, if (it % 3 == 0) JellyGeo.TINT[it % 7] else c, s * 9f, 2.2f, 1f, (rnd.nextFloat() - 0.5f) * 18f) }
                ring(px0, py0, s * 0.9f, c); goalOf(JGoalType.BALLOON)?.let { fly(22, it, px0, py0) }
                say(JEvent.BALLOON)
            }
        }
    }

    // particules : x y vx vy | vie durée taille rotation | r g b gravité | frein genre p vitesse de rotation | hauteur
    private val pf = Array(17) { FloatArray(MAX_PARTS) }
    private var pn = 0
    private fun partsClear() { pn = 0 }
    private fun part(kind: Int, p: Float, x: Float, y: Float, vx: Float, vy: Float, life: Float, size: Float, rot: Float, c: FloatArray, grav: Float, drag: Float, tone: Float = 1f, spin: Float = 0f, h: Float = 0f) {
        val i = if (pn < MAX_PARTS) pn++ else rnd.nextInt(MAX_PARTS)
        pf[0][i] = x; pf[1][i] = y; pf[2][i] = vx; pf[3][i] = vy; pf[4][i] = life; pf[5][i] = life; pf[6][i] = size; pf[7][i] = rot
        pf[8][i] = c[0] * tone; pf[9][i] = c[1] * tone; pf[10][i] = c[2] * tone; pf[11][i] = grav; pf[12][i] = drag; pf[13][i] = kind.toFloat(); pf[14][i] = p; pf[15][i] = spin; pf[16][i] = h
    }
    private fun partsStep(dt: Float) {
        var i = 0
        while (i < pn) {
            pf[4][i] -= dt
            if (pf[4][i] <= 0f || pf[1][i] > lay.h * 1.1f) { pn--; for (a in pf) a[i] = a[pn]; continue }
            val k = 1f - min(1f, pf[12][i] * dt)
            pf[2][i] *= k; pf[3][i] = pf[3][i] * k + pf[11][i] * dt
            pf[0][i] += pf[2][i] * dt; pf[1][i] += pf[3][i] * dt; pf[7][i] += pf[15][i] * dt; i++
        }
    }
    private fun partsDraw() {
        for (i in 0 until pn) {
            val t = pf[4][i] / pf[5][i]; val s = pf[6][i]; val r = pf[8][i]; val g = pf[9][i]; val b = pf[10][i]
            when (val k = pf[13][i].toInt()) {
                JFxList.SHARD -> { val z = min(1f, t * 3f); over.add(k, pf[14][i], pf[0][i], pf[1][i], s * z, s * z * (0.55f + 0.45f * abs(cos(pf[7][i] * 0.7f + i))), pf[7][i], r, g, b, 1f) }
                JFxList.PAPER -> over.add(k, 0f, pf[0][i], pf[1][i], s, s * (0.15f + 0.85f * abs(cos(pf[7][i] * 1.3f + i))), pf[7][i], r, g, b, min(1f, t * 3f))
                JFxList.TWINKLE -> over.add(k, 0f, pf[0][i], pf[1][i], s, s, pf[7][i], 0.5f + r * 0.5f, 0.5f + g * 0.5f, 0.5f + b * 0.5f, sin(t * PI.toFloat()) * (0.8f + 0.2f * sin(time * 40f + i)))
                JFxList.RING -> { val e = 1f - t; val q = s * (0.35f + 0.65f * (1f - (1f - e) * (1f - e))); over.add(k, 0.30f * t + 0.04f, pf[0][i], pf[1][i], q, q, 0f, 0.4f + r * 0.6f, 0.4f + g * 0.6f, 0.4f + b * 0.6f, t) }
                JFxList.BEAM -> { val e = min(1f, (1f - t) * 5f); over.add(k, 0f, pf[0][i], pf[1][i], s * e, pf[16][i] * (0.35f + 0.65f * t), pf[7][i], 0.3f + r * 0.7f, 0.3f + g * 0.7f, 0.3f + b * 0.7f, min(1f, t * 1.6f)) }
                JFxList.GLOW -> over.add(k, 0f, pf[0][i], pf[1][i], s * (1.3f - 0.3f * t), s * (1.3f - 0.3f * t), 0f, r, g, b, t * t * 0.9f)
                else -> over.add(k, pf[14][i], pf[0][i], pf[1][i], s, s, pf[7][i], r, g, b, t)
            }
        }
    }

    // ------------------------------------------------------------------ une gelée
    /** Les ressorts propres à la matière : écrasement, penché, onde, paupières, regard. */
    private fun spring(a: JActor, dt: Float) {
        a.sqv += (-430f * (a.sq - 1f) - 10.5f * a.sqv) * dt; a.sq = (a.sq + a.sqv * dt).coerceIn(0.55f, 1.55f)
        a.shv += (-330f * a.sh - 9.5f * a.shv) * dt; a.sh = (a.sh + a.shv * dt).coerceIn(-0.55f, 0.55f)
        a.rollV += (-260f * a.roll - 9f * a.rollV) * dt; a.roll += a.rollV * dt
        a.wob *= exp(-3.2f * dt); a.wobP += dt * 26f
        a.sizeV += (320f * (a.sizeT - a.size) - 19f * a.sizeV) * dt; a.size = max(0f, a.size + a.sizeV * dt)
        a.yaw += (a.yawT - a.yaw) * min(1f, dt * 7f)
        a.mouth += (a.mouthT - a.mouth) * min(1f, dt * 16f)
        a.lookX += (a.lookTX - a.lookX) * min(1f, dt * 12f); a.lookY += (a.lookTY - a.lookY) * min(1f, dt * 12f)
        a.glow = max(0f, a.glow - dt * 1.6f); a.white = max(0f, a.white - dt * 5f)
        if (a.mood > 0f) { a.mood -= dt; if (a.mood <= 0f) a.mouthT = 0.18f }
        a.blinkT -= dt; if (a.blinkT < 0f) a.blinkT = 2f + rnd.nextFloat() * 5f
        val lid = if (a.blinkT < 0.13f) 0.08f else 1f
        a.blink += (lid - a.blink) * min(1f, dt * 38f)
    }

    private fun actorStep(a: JActor, dt: Float) {
        val ovx = a.vx
        if (a.falling) {
            if (a.wait > 0f) { a.wait -= dt } else {
                a.vy = min(a.vy + G * dt, 22f); a.y += a.vy * dt; a.sq += (1f + min(a.vy * 0.012f, 0.22f) - a.sq) * min(1f, dt * 14f)
                if (a.y >= a.ty) {
                    // l'atterrissage : la gelée s'écrase, puis tremble
                    a.y = a.ty; val hit = a.vy; a.falling = false; a.topY = -99f; a.vy = 0f
                    a.sqv = -hit * 0.55f; a.wob = max(a.wob, min(0.055f, hit * 0.004f)); a.shv += (rnd.nextFloat() - 0.5f) * hit * 0.10f
                    if (hit > 7f) say(JEvent.LAND)
                }
            }
            a.x += (a.tx - a.x) * min(1f, dt * 12f)
        } else if (a.held) {
            val nx = a.x + (a.tx - a.x) * min(1f, dt * 38f); val ny = a.y + (a.ty - a.y) * min(1f, dt * 38f)
            if (dt > 0f) { a.vx = (nx - a.x) / dt; a.vy = (ny - a.y) / dt }
            a.x = nx; a.y = ny
        } else {
            val k = if (a.merge) 900f else 560f; val d = if (a.merge) 44f else 27f
            a.vx += (k * (a.tx - a.x) - d * a.vx) * dt; a.vy += (k * (a.ty - a.y) - d * a.vy) * dt
            a.x += a.vx * dt; a.y += a.vy * dt
        }
        a.shv -= (a.vx - ovx).coerceIn(-12f, 12f) * 0.42f
        if (fingerIn && held !== a) { val dx = toX(fx) - a.x; val dy = toY(fy) - a.y; val d = sqrt(dx * dx + dy * dy) + 0.6f; a.lookTX = dx / d; a.lookTY = -dy / d; a.yawT = dx / d * 0.30f }
        else if (!fingerIn && idleT < 0.1f && phase == P_IDLE) { a.lookTX = 0f; a.lookTY = 0f; a.yawT = 0f }
        spring(a, dt)
    }

    // =========================================================================== dessin
    fun goRoom(r: Int) { if (r == room) return; roomFrom = room; room = r; roomMix = 0f }

    fun update(dt: Float) {
        time += dt
        roomMix = min(1f, roomMix + dt * 2.2f); flash = max(0f, flash - dt * 1.8f); shake = max(0f, shake - dt * 0.35f)
        punchV += (-300f * punch - 18f * punchV) * dt; punch += punchV * dt
        when (mode) { PLAY -> updatePlay(dt); MAP -> updateMap(dt); END -> updateEnd(dt) }
        partsStep(dt)
        draws.n = 0; under.n = 0; over.n = 0
        when (mode) { PLAY -> drawPlay(); MAP -> drawMap(); END -> drawEnd() }
        partsDraw()
    }

    /** Déplacement du plateau par la secousse et l'à-coup (pixels, zoom). */
    val shakeX: Float get() = sin(time * 71f) * shake * lay.cell
    val shakeY: Float get() = cos(time * 83f) * shake * lay.cell + (1f - easeOut(boardIn)) * lay.h * 0.25f
    val zoom: Float get() = 1f + punch * 0.022f
    private fun easeOut(t: Float): Float { val u = 1f - t; return 1f - u * u * u }

    private fun shadow(x: Float, y: Float, s: Float, kind: Int, k: Float = 1f) {
        val c = JellyGeo.TINT[kind]
        under.add(JFxList.SOFT, 0.1f, x, y + s * 0.42f, s * 0.42f, s * 0.13f, 0f, 0f, 0f, 0f, 0.42f * k)
        under.add(JFxList.GLOW, 0f, x + s * 0.05f, y + s * 0.41f, s * 0.36f, s * 0.14f, 0f, c[0], c[1], c[2], 0.60f * k)
    }

    /** Dessine une gelée [a] centrée en ([x], [y]) à la taille [s] ; rend l'adresse de ses réglages. */
    private fun put(a: JActor, x: Float, y: Float, s: Float, depth: Float, flags: Int = 0): Int {
        val breathe = 1f + 0.018f * sin(time * 2.6f + a.phase)
        val o = draws.add(a.kind.coerceAtMost(8), x, y, s, depth, flags); if (o < 0) return o
        val f = draws.f
        f[o + 5] = a.sq * breathe; f[o + 6] = a.sh; f[o + 7] = 0f; f[o + 8] = a.wob; f[o + 9] = a.blink; f[o + 10] = a.mouth; f[o + 11] = a.lookX; f[o + 12] = a.lookY; f[o + 13] = a.wobP
        f[o + 15] = a.yaw; f[o + 16] = 0.06f + a.pitch; f[o + 17] = a.roll
        f[o + 18] = a.glow; f[o + 19] = a.white
        if (a.kind == JKind.STAR) { f[o + 15] = sin(time * 1.7f + a.phase) * 0.55f; f[o + 17] = a.roll + sin(time * 1.1f + a.phase) * 0.16f; f[o + 18] = a.glow + 0.16f + 0.10f * sin(time * 4f) }
        return o
    }

    private fun drawPlay() {
        val b = board ?: return; val cs = lay.cell; val ox = shakeX; val oy = shakeY; val z = zoom
        val mx = lay.bx + b.w * cs / 2f; val my = lay.by + b.h * cs / 2f
        fun X(x: Float) = mx + (pxX(x) - mx) * z + ox
        fun Y(y: Float) = my + (pxY(y) - my) * z + oy
        for (c in 0 until b.n) {
            val x = X(b.cx(c).toFloat()); val y = Y(b.cy(c).toFloat())
            if (balloonShow[c]) {
                val sway = sin(time * 1.6f + c) * 0.10f; val pop = easeOut(min(1f, balloonV[c] * 1.4f)); val k = BALLOONS[c % BALLOONS.size]
                shadow(x, y, cs * pop, JKind.EGG, 0.7f)
                val o = draws.add(JDrawList.M_BALLOON, x + sway * cs * 0.12f, y - cs * 0.03f + sin(time * 2.1f + c * 1.7f) * cs * 0.025f, cs * 1.10f * pop, 0.30f)
                if (o >= 0) { val f = draws.f; f[o + 17] = sway; f[o + 16] = 0.05f; f[o + 22] = k[0]; f[o + 23] = k[1]; f[o + 24] = k[2] }
            }
        }
        for (a in actors) {
            if (a.dead) continue
            var s = cs * 1.02f * a.size
            if (a.topY > -90f) { val k = ((a.y - (a.topY - 0.95f)) / 0.65f).coerceIn(0f, 1f); s *= k * k * (3f - 2f * k) }
            if (s < 1f) continue
            val x = X(a.x); val y = Y(a.y); val lift = if (a.held) cs * 0.07f else 0f
            shadow(x, y, s * (if (a.held) 1.1f else 1f), a.kind)
            if (a.power == JPower.PUFF) {
                // le ballon de gelée : tout rond, il respire et pétille
                val p = 1.05f + 0.05f * sin(time * 5f + a.phase); val o = put(a, x, y - lift, s, if (a.held) -0.35f else 0.25f)
                if (o >= 0) { draws.f[o + 14] = p; draws.f[o + 18] = a.glow + 0.22f + 0.14f * sin(time * 5f + a.phase) }
                val c = JellyGeo.TINT[a.kind]; over.add(JFxList.RING, 0.16f, x, y, s * (0.60f + 0.03f * sin(time * 5f + a.phase)), s * (0.60f + 0.03f * sin(time * 5f + a.phase)), 0f, 0.5f + c[0] * 0.5f, 0.5f + c[1] * 0.5f, 0.5f + c[2] * 0.5f, 0.55f)
                for (i in 0 until 5) { val an = time * 1.8f + i * TAU / 5f; over.add(JFxList.TWINKLE, 0f, x + cos(an) * s * 0.52f, y + sin(an) * s * 0.52f, s * 0.17f, s * 0.17f, 0f, 1f, 1f, 0.85f, 0.9f) }
            } else {
                put(a, x, y - lift, s, if (a.held) -0.35f else 0.25f)
                if (a.power == JPower.ROW || a.power == JPower.COL) {
                    // l'anneau de lumière : couché il balaiera la ligne, debout la colonne
                    val c = JellyGeo.TINT[a.kind]; val row = a.power == JPower.ROW
                    val o = draws.add(JDrawList.M_RING, x, y - lift + (if (row) s * 0.06f else 0f), s * 1.02f, if (a.held) -0.35f else 0.25f)
                    if (o >= 0) { val f = draws.f; f[o + 16] = 0.34f + 0.05f * sin(time * 3f); f[o + 17] = if (row) a.roll + sin(time * 2.2f) * 0.05f else PI.toFloat() / 2f + a.roll; f[o + 18] = 0.55f + 0.25f * sin(time * 6f); f[o + 19] = 0.25f; f[o + 22] = 0.55f + c[0] * 0.45f; f[o + 23] = 0.55f + c[1] * 0.45f; f[o + 24] = 0.55f + c[2] * 0.45f }
                    val q = sin(time * 3.4f + a.phase); val dx = if (row) q * s * 0.50f else 0f; val dy = if (row) 0f else q * s * 0.50f
                    over.add(JFxList.TWINKLE, 0f, x + dx, y + dy - lift, s * 0.26f, s * 0.26f, 0f, 1f, 1f, 0.9f, 1f)
                    over.add(JFxList.BEAM, 0f, x, y - lift, s * (0.60f + 0.10f * abs(q)), s * 0.10f, if (row) 0f else PI.toFloat() / 2f, 0.6f + c[0] * 0.4f, 0.6f + c[1] * 0.4f, 0.6f + c[2] * 0.4f, 0.35f)
                }
            }
        }
        for (c in 0 until b.n) if (iceShow[c] > 0 && boardIn > 0.3f) {
            val o = draws.add(JDrawList.M_ICE, X(b.cx(c).toFloat()), Y(b.cy(c).toFloat()), cs * (1f + 0.10f * icePop[c]) * easeOut(boardIn), 0.05f, JDrawList.ICE)
            if (o >= 0) { val f = draws.f; f[o + 16] = 0.05f; f[o + 17] = icePop[c] * 0.12f * sin(time * 50f); f[o + 18] = iceCrack[c]; f[o + 19] = icePop[c] * 0.5f; f[o + 21] = if (iceShow[c] > 1) 1f else 0.5f }
        }
        if (b.goals.any { it.type == JGoalType.EGG }) for (x in 0 until b.w) {
            val low = (b.h - 1 downTo 0).firstOrNull { b.open[b.at(x, it)] } ?: continue
            val o = draws.add(JDrawList.M_BASKET, X(x.toFloat()), Y(low + 0.80f), cs * 0.92f * easeOut(boardIn), 0.20f); if (o >= 0) draws.f[o + 16] = 0.28f
        }
        for (f in flyers) { flyPos(f); flyer(f.kind, px, py, ps, f.t) }
        drawGoals(b)
        if (comboT < 1.1f) {
            // « ×3 » qui jaillit de la cascade
            val t = comboT; val k = if (t < 0.18f) t / 0.18f * 1.25f else 1f + 0.25f * exp(-(t - 0.18f) * 12f); val h = cs * (0.86f + 0.08f * min(comboShow, 8)) * k
            text("×$comboShow", lay.bx + comboX.coerceIn(1f, b.w - 1f) * cs + ox, lay.by + comboY.coerceIn(0.8f, b.h - 0.6f) * cs - t * cs * 0.55f + oy, h, 1f, 0.90f - 0.05f * min(comboShow, 8), 0.30f, ((1.1f - t) * 4f).coerceIn(0f, 1f))
        }
        if (levelNo == 0) { val k = if (lay.land) lay.l + (lay.bx - lay.l) * 0.5f else lay.w / 2f; text(b.score.toString(), k, lay.t + lay.bar + 22f * lay.u, 34f * lay.u, 1f, 0.94f, 0.62f, 1f) }
    }

    private fun flyer(kind: Int, x: Float, y: Float, s: Float, t: Float) {
        when {
            kind <= 8 -> { val o = draws.add(kind, x, y, s, -0.6f); if (o >= 0) { draws.f[o + 10] = 1f; draws.f[o + 15] = t * TAU; draws.f[o + 18] = 0.25f } }
            else -> icon(kind, x, y, s * 0.8f, -0.6f, 1f, null)
        }
        over.add(JFxList.GLOW, 0f, x, y, s * 0.8f, s * 0.8f, 0f, 1f, 0.9f, 0.6f, 0.30f)
    }

    /** Dessin des buts qui ne sont pas des animaux : glaçon, goutte de miel, ballon. */
    private fun icon(kind: Int, x: Float, y: Float, s: Float, depth: Float, sq: Float, a: JActor?) {
        when (kind) {
            20 -> { val o = draws.add(JDrawList.M_ICE, x, y, s * 0.86f, depth, JDrawList.ICE); if (o >= 0) { val f = draws.f; f[o + 5] = sq; f[o + 15] = 0.35f + 0.15f * sin(time * 1.3f); f[o + 16] = 0.25f; f[o + 18] = 0f; f[o + 21] = 1f } }
            21 -> { val o = draws.add(JDrawList.M_DROP, x, y, s * 1.02f, depth); if (o >= 0) { val f = draws.f; f[o + 5] = sq * (1f + 0.05f * sin(time * 3f)); f[o + 15] = sin(time * 1.3f) * 0.3f; f[o + 18] = 0.12f } }
            else -> { val o = draws.add(JDrawList.M_BALLOON, x, y, s, depth); if (o >= 0) { val f = draws.f; f[o + 5] = sq; f[o + 17] = sin(time * 1.6f) * 0.12f; f[o + 22] = 1f; f[o + 23] = 0.28f; f[o + 24] = 0.45f } }
        }
        if (a != null && a.white > 0f) over.add(JFxList.GLOW, 0f, x, y, s, s, 0f, 1f, 1f, 1f, a.white)
    }

    private fun drawGoals(b: JellyBoard) {
        val n = b.goals.size
        for (i in 0 until n) {
            val g = b.goals[i]; val a = goalActors[i]
            // présentation : le but arrive en grand au milieu, puis file à sa place
            val t = ((introT - 1.45f - i * 0.08f) / 0.45f).coerceIn(0f, 1f); val e = t * t * (3f - 2f * t)
            val bigS = min(lay.w, lay.h) * (if (n == 1) 0.46f else 0.80f / (n + 0.7f)) * (if (lay.land) 0.9f else 1f)
            val cx = lay.w / 2f + (i - (n - 1) / 2f) * bigS * 1.12f; val cy = lay.h * (if (lay.land) 0.42f else 0.42f)
            val s = (bigS + (lay.goalS - bigS) * e) * a.size * (1f + goalPop[i] * 0.10f)
            val x = cx + (lay.goalX[i] - cx) * e; val y = cy + (lay.goalY[i] - cy) * e - sin(e * PI.toFloat()) * lay.cell
            if (s < 2f) continue
            val done = shown[i] >= g.count
            val depth = -0.5f
            if (e > 0.6f) over0(x, y, s, done)
            if (a.kind <= 8) { under.add(JFxList.SOFT, 0.1f, x, y + s * 0.42f, s * 0.36f, s * 0.09f, 0f, 0f, 0f, 0f, 0.30f); put(a, x, y - (if (done) abs(sin(time * 5f + i)) * s * 0.10f else 0f), s, depth) } else icon(a.kind, x, y, s, depth, a.sq, a)
            // le compte : arrivés / demandés
            val left = shown[i]; val txt = if (e < 0.5f) "${g.count}" else "$left/${g.count}"
            val h = if (e < 0.5f) s * 0.40f else s * 0.34f * (1f + goalPop[i] * 0.22f)
            val tx = if (lay.land && e >= 0.5f) x + s * 0.55f + width(txt, h) / 2f else x; val ty = if (lay.land && e >= 0.5f) y + s * 0.05f else y + s * 0.68f
            if (done) text(txt, tx, ty, h, 0.62f, 1f, 0.55f, 1f) else text(txt, tx, ty, h, 1f, 1f, 1f, 1f)
        }
    }
    private fun over0(x: Float, y: Float, s: Float, done: Boolean) {
        under.add(JFxList.GLOW, 0f, x, y, s * 0.86f, s * 0.86f, 0f, if (done) 0.55f else 0.75f, if (done) 1f else 0.75f, if (done) 0.5f else 0.95f, if (done) 0.60f else 0.32f)
        if (done && rnd.nextFloat() < 0.04f) sparkle(x, y, 1, JellyGeo.TINT[8])
    }

    // ------------------------------------------------------------------ chiffres (police de l'appli, dans une texture)
    /** Largeur de chaque signe rapportée à la hauteur d'une case de l'atlas ; remplie par le rendu. */
    val glyphW = FloatArray(GLYPHS.length) { 0.6f }
    private fun width(s: String, h: Float): Float { var w = 0f; for (ch in s) { val i = GLYPHS.indexOf(ch); if (i >= 0) w += glyphW[i] * h }; return w }
    /** Texte centré en (x, y), hauteur [h] : contour sombre puis remplissage. [p] du lot : numéro du signe (+ 32 pour le contour). */
    private fun text(s: String, x: Float, y: Float, h: Float, r: Float, g: Float, b: Float, a: Float) {
        for (pass in 0..1) {
            var cx = x - width(s, h) / 2f
            for (ch in s) { val i = GLYPHS.indexOf(ch); if (i < 0) continue; val w = glyphW[i] * h
                if (pass == 0) over.add(JFxList.DIGIT, i + 32f, cx + w / 2f, y + h * 0.03f, h * 0.75f, h * 0.75f, 0f, 0.20f, 0.07f, 0.26f, a * 0.92f)
                else over.add(JFxList.DIGIT, i.toFloat(), cx + w / 2f, y, h * 0.75f, h * 0.75f, 0f, r, g, b, a)
                cx += w }
        }
    }

    // =========================================================================== chemin
    /** Étoiles gagnées par niveau (0 : pas encore fini) ; [open] : dernier niveau ouvert. */
    var starsOf = IntArray(JellyLevels.COUNT); var open = 1
    var scroll = 0f; private set
    private var scrollV = 0f; private var dragS = 0f; private var dragStart = 0f; private var dragging = false; private var dragMoved = 0f; private var lastMove = 0f; private var lastT = 0f
    private var nodeShake = -1; private var nodeShakeT = 0f
    private val guide = JActor(-1, JKind.LION, 0)
    private var guideAt = -1f; private var hopT = 1f; private var hopFrom = 0f
    private val crowd = Array(JellyLevels.COUNT / 3) { JActor(-100 - it, (it * 3 + 1) % JKind.ANIMALS, 0) }

    fun toMap(stars: IntArray, open: Int, jump: Boolean) {
        mode = MAP; starsOf = stars; val old = guideAt; this.open = open; partsClear(); dim = 0f; board = null
        // après une victoire, l'animal saute du galet précédent au suivant
        if (jump && old >= 0f && open - 1f > old) { hopFrom = old; hopT = 0f } else hopT = 1f
        guideAt = open - 1f; scroll = if (hopT < 1f) hopFrom else guideAt; scrollV = 0f; clampScroll()
        goRoom(((scroll + 0.5f).toInt() / JellyLevels.PER_WORLD).coerceIn(0, JellyLevels.WORLDS - 1))
    }
    private fun clampScroll() { val m = 1.2f; scroll = scroll.coerceIn(min(m, JellyLevels.COUNT - 1f), JellyLevels.COUNT - 1f - m) }

    private fun along(px: Float, py: Float) = if (lay.land) -px else py
    private fun mapDown(px: Float, py: Float) { dragging = true; dragMoved = 0f; dragStart = along(px, py); dragS = scroll; scrollV = 0f; lastMove = dragStart; lastT = time }
    private fun mapMove(px: Float, py: Float) {
        if (!dragging) return
        val a = along(px, py); dragMoved = max(dragMoved, abs(a - dragStart)); scroll = dragS + (a - dragStart) / lay.spacing
        val dt = time - lastT; if (dt > 0.008f) { scrollV = scrollV * 0.4f + (a - lastMove) / lay.spacing / dt * 0.6f; lastMove = a; lastT = time }
        clampScroll()
    }
    private fun mapUp(cancel: Boolean) {
        dragging = false
        if (time - lastT > 0.09f) scrollV = 0f
        if (cancel || dragMoved > 12f * lay.dp) return
        scrollV = 0f
        for (i in max(0, (scroll - lay.reach).toInt())..min(JellyLevels.COUNT - 1, (scroll + lay.reach).toInt())) {
            val dx = lay.nodeX(i.toFloat(), scroll) - fx; val dy = lay.nodeY(i.toFloat(), scroll) - fy
            if (dx * dx + dy * dy < lay.nodeR * lay.nodeR * 1.7f) { if (i < open) say(JEvent.NODE, i + 1) else { nodeShake = i; nodeShakeT = 0.5f; say(JEvent.LOCKED) }; return }
        }
        // un animal du bord du chemin : il saute et crie
        for (k in crowd.indices) { crowdPos(k); val dx = px - fx; val dy = py - fy; if (dx * dx + dy * dy < ps * ps * 0.25f) { crowd[k].sqv = 7f; crowd[k].mouthT = 1f; crowd[k].mood = 1f; sparkle(px, py, 6, JellyGeo.TINT[crowd[k].kind]); say(JEvent.CRY, crowd[k].kind); return } }
    }
    private fun crowdPos(k: Int) {
        val i = k * 3f + (if (lay.land) 1.62f else 1.4f); val side = if (sin(i * 0.92f) > 0f) -1f else 1f; val s = lay.nodeR * (if (lay.land) 2.3f else 3.1f)
        // couché : entre le bandeau du haut et les boutons du bas, jamais dessous
        if (lay.land) { px = lay.nodeX(i, scroll); py = (lay.nodeY(i, scroll) + side * lay.spacing * 0.98f).coerceIn(lay.t + lay.bar + s * 0.5f, max(lay.t + lay.bar + s * 0.5f, lay.h - lay.b - 88f * lay.u - s * 0.46f)) } else { px = lay.w / 2f + side * min(lay.w * 0.33f, lay.spacing * 2.6f); py = lay.nodeY(i, scroll) }
        ps = s
    }

    private fun updateMap(dt: Float) {
        if (!dragging) { scroll += scrollV * dt; scrollV *= exp(-2.6f * dt); clampScroll() }
        if (hopT < 1f) { hopT = min(1f, hopT + dt * 1.3f); scroll += (guideAt - scroll) * min(1f, dt * 4f); clampScroll(); if (hopT >= 1f) { guide.sqv = -9f; say(JEvent.LAND); val x = lay.nodeX(guideAt, scroll); val y = lay.nodeY(guideAt, scroll); ring(x, y, lay.nodeR * 2f, JellyGeo.TINT[8]); sparkle(x, y, 14, JellyGeo.TINT[8]) } }
        nodeShakeT = max(0f, nodeShakeT - dt)
        goRoom(((scroll + 0.5f).toInt() / JellyLevels.PER_WORLD).coerceIn(0, JellyLevels.WORLDS - 1)); pan = scroll * 0.02f
        guide.kind = (open - 1) / 3 % JKind.ANIMALS
        if (hopT >= 1f && rnd.nextFloat() < dt * 0.9f) guide.sqv += 6f
        spring(guide, dt); for (a in crowd) { spring(a, dt); if (rnd.nextFloat() < dt * 0.25f) { a.sqv += 4f; a.yawT = (rnd.nextFloat() - 0.5f) } }
    }

    private fun drawMap() {
        val r = lay.nodeR
        val first = max(0, (scroll - lay.reach).toInt()); val last = min(JellyLevels.COUNT - 1, (scroll + lay.reach).toInt() + 1)
        // les petits galets entre deux niveaux
        for (i in first until last) for (k in 1..3) { val t = i + k / 4f; val x = lay.nodeX(t, scroll); val y = lay.nodeY(t, scroll); val on = i + 1 < open
            under.add(JFxList.SOFT, 0.2f, x, y + r * 0.10f, r * 0.24f, r * 0.17f, 0f, 0f, 0f, 0f, 0.30f)
            under.add(JFxList.SHARD, 2f, x, y, r * 0.22f, r * 0.19f, 0f, if (on) 1f else 0.72f, if (on) 0.90f else 0.70f, if (on) 0.55f else 0.80f, if (on) 1f else 0.75f) }
        for (k in crowd.indices) {
            crowdPos(k); val a = crowd[k]; if (py < -ps || py > lay.h + ps || px < -ps || px > lay.w + ps) continue
            val here = k * 3 + 1 < open; val world = (k * 3 + 1) / JellyLevels.PER_WORLD
            shadow(px, py, ps, a.kind)
            put(a, px, py, ps, 0.4f)
            // chaque monde a son décor : glace, miel, ballons, œufs…
            when (world) {
                1 -> if (!here) { val o = draws.add(JDrawList.M_ICE, px, py, ps * 1.02f, 0.3f, JDrawList.ICE); if (o >= 0) draws.f[o + 21] = 0.7f }
                3 -> { val c = BALLOONS[k % BALLOONS.size]; val o = draws.add(JDrawList.M_BALLOON, px + ps * 0.42f, py - ps * 0.45f + sin(time * 1.8f + k) * ps * 0.05f, ps * 0.62f, 0.45f); if (o >= 0) { val f = draws.f; f[o + 17] = 0.2f + sin(time + k) * 0.1f; f[o + 22] = c[0]; f[o + 23] = c[1]; f[o + 24] = c[2] } }
                4 -> { val o = draws.add(JDrawList.M_BASKET, px + ps * 0.36f, py + ps * 0.34f, ps * 0.62f, 0.2f); if (o >= 0) draws.f[o + 16] = 0.3f; draws.add(JKind.EGG, px + ps * 0.36f, py + ps * 0.12f, ps * 0.42f, 0.28f) }
                5 -> { val o = draws.add(JDrawList.M_STAR, px + ps * 0.40f, py - ps * 0.36f, ps * 0.44f, 0.2f); if (o >= 0) { draws.f[o + 15] = sin(time * 1.5f + k) * 0.6f; draws.f[o + 18] = 0.2f } }
            }
        }
        for (i in first..last) {
            val x = lay.nodeX(i.toFloat(), scroll) + (if (i == nodeShake) sin(nodeShakeT * 50f) * nodeShakeT * r * 0.3f else 0f); val y = lay.nodeY(i.toFloat(), scroll)
            val on = i < open; val now = i == open - 1; val c = PALETTES[i / JellyLevels.PER_WORLD].puck
            under.add(JFxList.SOFT, 0.35f, x, y + r * 0.30f, r * 1.12f, r * 0.95f, 0f, 0f, 0f, 0f, 0.38f)
            if (now) under.add(JFxList.GLOW, 0f, x, y, r * (2.5f + 0.25f * sin(time * 4f)), r * (2.5f + 0.25f * sin(time * 4f)), 0f, 1f, 0.92f, 0.55f, 0.75f)
            val o = draws.add(JDrawList.M_PUCK, x, y, r * 2.35f * (if (now) 1.08f + 0.04f * sin(time * 4f) else 1f), 0.35f)
            if (o >= 0) { val f = draws.f; f[o + 16] = -0.16f; f[o + 18] = if (now) 0.18f else 0f; f[o + 22] = if (on) c[0] else 0.72f; f[o + 23] = if (on) c[1] else 0.70f; f[o + 24] = if (on) c[2] else 0.80f }
            if (on) text("${i + 1}", x, y, r * 0.92f, 1f, 1f, 1f, 1f) else text("${i + 1}", x, y, r * 0.80f, 0.93f, 0.91f, 0.97f, 0.75f)
            val st = starsOf[i]
            if (st > 0) for (k in 0 until 3) { val sx = x + (k - 1) * r * 0.60f; val sy = y + r * (if (k == 1) 1.14f else 1.02f)
                over.add(JFxList.STAR, 0f, sx, sy, r * 0.40f, r * 0.40f, 0f, 0.28f, 0.10f, 0.30f, 0.9f)
                if (k < st) over.add(JFxList.STAR, 0f, sx, sy, r * 0.32f, r * 0.32f, 0f, 1f, 0.80f, 0.14f, 1f) else over.add(JFxList.STAR, 0f, sx, sy, r * 0.30f, r * 0.30f, 0f, 0.60f, 0.52f, 0.68f, 0.9f) }
        }
        // l'animal qui montre où l'on en est
        val t = hopT; val from = if (t < 1f) hopFrom + (guideAt - hopFrom) * (t * t * (3f - 2f * t)) else guideAt
        val hop = if (t < 1f) sin(t * PI.toFloat()) * lay.spacing * 0.9f else 0f
        val gx = lay.nodeX(from, scroll); val gy = lay.nodeY(from, scroll) - r * 1.45f - hop - abs(sin(time * 2.4f)) * r * 0.10f
        guide.mouthT = if (t < 1f) 1f else 0.45f; put(guide, gx, gy, r * 2.3f, -0.3f)
    }

    // =========================================================================== fête de fin
    private val stage = ArrayList<JActor>(); private var endT = 0f; private var confetti = 0f
    var hero = 0; private set

    fun toEnd(heroKind: Int, happy: Int) {
        mode = END; endT = 0f; confetti = 1.6f + happy * 0.8f; stage.clear(); actors.clear(); byId.clear(); flyers.clear(); timed.clear(); dim = 0f; hero = heroKind
        // l'invité d'honneur au milieu, les six autres en rang
        val others = (0 until JKind.ANIMALS).filter { it != heroKind }
        for (k in others.indices) { val a = JActor(-200 - k, others[k], 0); a.size = 0f; a.sizeT = 1f; stage.add(a) }
        stage.add(JActor(-300, heroKind, 0).also { it.size = 0f })
    }
    private fun stagePos(i: Int) {
        val s = lay.heroS
        if (i == 6) { px = lay.stageX; py = lay.stageY; ps = s; return }
        val side = if (i % 2 == 0) -1f else 1f; val rank = i / 2; val o = s * 0.50f + s * 0.34f * rank
        val k = min(1f, (lay.stageW * 0.5f - s * 0.22f) / (s * 0.50f + s * 0.68f))
        px = lay.stageX + side * o * k; py = lay.stageY + s * (0.13f - 0.045f * rank); ps = s * (0.62f - 0.07f * rank)
    }
    private fun endTap(x: Float, y: Float) {
        for (i in stage.indices.reversed()) { stagePos(i); if (abs(x - px) < ps * 0.40f && abs(y - py) < ps * 0.5f) { val a = stage[i]; a.sqv = 9f; a.wob = 0.06f; a.mouthT = 1f; a.mood = 1.2f; sparkle(px, py, 10, JellyGeo.TINT[a.kind]); say(JEvent.CRY, a.kind); return } }
    }
    private fun updateEnd(dt: Float) {
        endT += dt
        for (i in stage.indices) {
            val a = stage[i]; val at = if (i == 6) 0.05f else 0.20f + i * 0.07f
            if (endT < at) { a.size = 0f; a.sizeV = 0f; continue }
            // ils dansent en mesure, chacun son tour
            val beat = endT * 2.1f + (if (i == 6) 0f else 0.5f + (i / 2) * 0.12f); if (beat % 1f < dt * 2.1f) { a.sqv += if (i == 6) 5.5f else 4.2f; if (a.mood <= 0f) a.mouthT = if (rnd.nextInt(3) == 0) 1f else 0.4f }
            a.yawT = sin(endT * 2.1f * PI.toFloat() + i) * 0.28f; spring(a, dt)
        }
        if (confetti > 0f) {
            confetti -= dt; val n = if (quality > 0) 22f else 46f
            if (rnd.nextFloat() < dt * n) { val c = JellyGeo.TINT[rnd.nextInt(7)]; val u = lay.u
                if (rnd.nextInt(3) == 0) part(JFxList.SHARD, rnd.nextInt(4).toFloat(), rnd.nextFloat() * lay.w, -20f * u, (rnd.nextFloat() - 0.5f) * 90f * u, 120f * u, 4.5f, (7f + rnd.nextFloat() * 8f) * u, rnd.nextFloat() * TAU, c, 160f * u, 0.7f, 1f, (rnd.nextFloat() - 0.5f) * 8f)
                else part(JFxList.PAPER, 0f, rnd.nextFloat() * lay.w, -20f * u, (rnd.nextFloat() - 0.5f) * 120f * u, 110f * u, 4.5f, (5f + rnd.nextFloat() * 5f) * u, rnd.nextFloat() * TAU, c, 90f * u, 0.8f, 1f, (rnd.nextFloat() - 0.5f) * 12f) }
        }
        if (rnd.nextFloat() < dt * 5f) { val c = JellyGeo.TINT[8]; part(JFxList.TWINKLE, 0f, lay.stageX + (rnd.nextFloat() - 0.5f) * lay.stageW, lay.stageY - rnd.nextFloat() * lay.heroS, 0f, 0f, 0.9f, lay.heroS * (0.05f + rnd.nextFloat() * 0.07f), 0f, c, 0f, 0f) }
    }
    private fun drawEnd() {
        val s0 = lay.heroS; val c0 = JellyGeo.TINT[hero]
        under.add(JFxList.GLOW, 0f, lay.stageX, lay.stageY, s0 * 1.5f, s0 * 1.5f, 0f, 1f, 0.92f, 0.95f, 0.55f); under.add(JFxList.GLOW, 0f, lay.stageX, lay.stageY + s0 * 0.45f, s0 * 1.2f, s0 * 0.4f, 0f, c0[0], c0[1], c0[2], 0.6f)
        for (i in stage.indices) {
            stagePos(i); val a = stage[i]; val s = ps * a.size; if (s < 2f) continue
            val hop = max(0f, sin((endT * 2.1f + (if (i == 6) 0f else 0.5f + (i / 2) * 0.12f)) * PI.toFloat() * 2f)) * ps * 0.07f
            shadow(px, py, s, a.kind)
            // le reflet dans le sol brillant
            val m = put(a, px, py + s * 0.90f + hop, s, 0.7f, JDrawList.MIRROR); if (m >= 0) draws.f[m + 20] = 0.16f
            put(a, px, py - hop, s, if (i == 6) -0.2f else 0.1f + 0.05f * (i / 2))
        }
    }
}
internal const val GLYPHS = "0123456789×/+"
