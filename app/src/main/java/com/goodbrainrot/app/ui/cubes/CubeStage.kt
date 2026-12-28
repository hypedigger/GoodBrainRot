package com.goodbrainrot.app.ui.cubes

import android.opengl.Matrix
import com.goodbrainrot.app.ui.ball.BallFx
import com.goodbrainrot.app.ui.ball.BallMesh
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// « Cubidou » — ce qui se passe : la main de l'enfant, la caméra, la promenade, les animaux, les plans. Tout vit sur le fil
// de rendu ; l'écran envoie des ordres ([post]) et relève ce qui s'est passé ([events]).
// ===========================================================================

/** Ce que la carte graphique doit recevoir d'un monde ; calculé hors du fil de rendu. */
internal class CubeBaked(val version: Int, val skip: Set<Int>) {
    val faces = CubeFaces(); val water = CubeWaterMesh(); val air = CubeAir(); val flow = CubeWorld.Water(); val born = FloatArray(CubeWorld.CELLS)
    var roof: BallMesh? = null; var code = ""; lateinit var world: CubeWorld
    /** Objets posés (arbres, lampes, portes…) puis petites herbes : case, et ce qu'il y a dessous ou autour. */
    var props = IntArray(0); var tufts = IntArray(0)

    /** [was] : l'eau d'avant (null : tout est déjà en place) ; [front] : où en est l'horloge de l'eau. */
    fun bake(w: CubeWorld, was: CubeBaked?, front: Float): CubeBaked {
        world = w; faces.build(w, skip); w.flow(flow); air.build(w); code = w.encode(); roof = CubeRoof.build(w, skip)
        if (was == null) born.fill(-1e4f) else {
            var first = Int.MAX_VALUE; for (i in 0 until CubeWorld.CELLS) if (flow.depth[i] > 0f && was.flow.depth[i] <= 0f) first = min(first, flow.step[i].toInt())
            for (i in 0 until CubeWorld.CELLS) born[i] = if (flow.depth[i] <= 0f) -1e4f else if (was.flow.depth[i] > 0f) was.born[i] else front + flow.step[i] - first
        }
        water.build(w, flow, born)
        val p = ArrayList<Int>(); val t = ArrayList<Int>()
        for (i in 0 until CubeWorld.CELLS) { val k = w.at(i); if (k.soft) p.add(i); if ((k == Cube.GRASS || k == Cube.SAND || k == Cube.SNOW) && CubeWorld.y(i) + 1 < CubeWorld.H && w.at(i + CubeWorld.N * CubeWorld.N) == Cube.AIR && flow.depth[i + CubeWorld.N * CubeWorld.N] <= 0f && i !in skip) { if (CubeWorld.hash(CubeWorld.x(i), 3, CubeWorld.z(i)) < 0.30f) t.add(i) } }
        props = p.toIntArray(); tufts = t.toIntArray()
        return this
    }
}

internal class CubeEvent(val type: Int, val a: Int = 0, val b: Int = 0) {
    companion object { const val PLACE = 0; const val REMOVE = 1; const val TOCK = 2; const val DOOR = 3; const val CRY = 4; const val STEP = 5; const val HOP = 6; const val LAND = 7; const val SPLASH = 8; const val UNDO = 9; const val PLAN_GOOD = 10; const val PLAN_TINT = 11; const val PLAN_DONE = 12; const val COUNT = 13; const val PLAN_END = 14; const val COUNTED = 15; const val WALK = 16 }
}

internal class CubeStage {
    enum class Mode { SHOW, BUILD, WALK }
    companion object {
        const val PI_F = PI.toFloat(); const val WATER_SPEED = 9f
        private val PETS = arrayOf("sheep", "hen", "rabbit", "duckling", "cat", "dog", "penguin", "reindeer")
        fun petId(i: Int) = PETS[i]
    }

    // ------------------------------------------------------------------ échanges avec l'écran
    private val orders = ConcurrentLinkedQueue<() -> Unit>()
    val events = ConcurrentLinkedQueue<CubeEvent>()
    fun post(o: () -> Unit) { orders.add(o) }
    private fun say(type: Int, a: Int = 0, b: Int = 0) { events.add(CubeEvent(type, a, b)) }

    @Volatile var mode = Mode.SHOW; private set
    /** Le monde affiché, tel qu'il s'enregistre ; et à qui il appartient (0..2, ou -1 pour un plan). D'un seul bloc : lus séparément pendant un changement d'île, l'une s'enregistrerait à la place de l'autre. */
    class Saved(val slot: Int, val code: String)
    @Volatile var saved = Saved(-2, ""); private set
    val slot get() = saved.slot
    @Volatile var canUndo = false; private set
    @Volatile var canRedo = false; private set
    @Volatile var filled = 0; private set
    @Volatile var ghosts = false; private set

    // ------------------------------------------------------------------ état (fil de rendu)
    var world: CubeWorld? = null; private set
    @Volatile var baked: CubeBaked? = null; private set
    private val baker = Executors.newSingleThreadExecutor { r -> Thread(r, "cube-bake").apply { isDaemon = true; priority = Thread.NORM_PRIORITY } }
    private val busy = AtomicBoolean(false); private var epoch = 0
    val fx = BallFx(); var clock = 0f; private set
    /** Horloge de l'eau, en pas ; remise à zéro de temps en temps serait visible : elle avance seulement. */
    val front get() = clock * WATER_SPEED
    var tool = Cube.RED; var taking = false
    var night = 0f; private set; private var nightTo = 0f
    var w = 1f; var h = 1f
    /** Part de l'écran prise par les boutons (en bas, à droite) : l'île se centre dans ce qui reste. */
    var padBottom = 0f; var padRight = 0f; private var shX = 0f; private var shY = 0f

    fun close() { baker.shutdown() }

    // ------------------------------------------------------------------ cubes en train de bouger
    class Actor(val cell: Int, val kind: Cube, val type: Int) { var t = 0f; var glow = 0f; val pop = FloatArray(4)
        val over get() = type != KEEP && t >= (if (type == IN) 0.55f else 0.22f)
        companion object { const val IN = 0; const val OUT = 1; const val KEEP = 2 } }
    val actors = ArrayList<Actor>()
    /** Moment où chaque objet a été posé (il pousse) ; ouverture de chaque porte. */
    val popAt = FloatArray(CubeWorld.CELLS) { -99f }; val door = FloatArray(CubeWorld.CELLS); private val doorTo = BooleanArray(CubeWorld.CELLS)
    val shock = FloatArray(12); private val shockT = FloatArray(3) { 9f }; private val shockK = FloatArray(3); private var shockAt = 0

    private fun jolt(i: Int, k: Float) { val s = shockAt; shockAt = (shockAt + 1) % 3; shock[s * 4] = cx(i); shock[s * 4 + 1] = cy(i); shock[s * 4 + 2] = cz(i); shockT[s] = 0f; shockK[s] = k }
    fun cx(i: Int) = CubeWorld.OX + CubeWorld.x(i) + 0.5f
    fun cy(i: Int) = CubeWorld.OY + CubeWorld.y(i) + 0.5f
    fun cz(i: Int) = CubeWorld.OX + CubeWorld.z(i) + 0.5f

    // ------------------------------------------------------------------ ouvrir un monde
    private var cutIn = 0f
    /** [who] : numéro du monde, -1 pour un plan ; [m] : ce qu'on y fait. */
    fun open(nw: CubeWorld, who: Int, m: Mode, p: CubePlan? = null, showGhosts: Boolean = true) {
        world = nw; plan = p; mode = m; epoch++; asked = -1; actors.clear(); fx.clear(); popAt.fill(-99f); door.fill(0f); doorTo.fill(false); mark = -1; knobAt = -1; hero = null; taking = false; ghosts = p != null && showGhosts; idle = 0f; planOver = 0; counted.clear(); counting = -1f; saved = Saved(who, nw.encode())
        // le premier état se calcule d'un coup, avant de montrer quoi que ce soit
        if (p != null && p.kind == PlanKind.COUNT) for ((i, k) in p.cells) actors.add(Actor(i, k, Actor.KEEP))
        baked = null; herd(nw); flags(); request(nw); cutIn = if (m == Mode.SHOW) 0f else 1f; if (m != Mode.SHOW) home(true)
    }
    fun show() { mode = Mode.SHOW; hero = null; mark = -1 }

    private var asked = -1; private var askedSkip: Set<Int> = emptySet()
    /** Refait les maillages, sauf les cubes de [skip] (ils bougent encore, et se dessinent à part). */
    private fun request(cw: CubeWorld, skip: Set<Int> = actors.filter { it.type != Actor.OUT }.map { it.cell }.toSet()) {
        if (asked == cw.version && askedSkip == skip) return
        if (!busy.compareAndSet(false, true)) return
        asked = cw.version; askedSkip = skip
        val copy = CubeWorld(cw.land); System.arraycopy(cw.c, 0, copy.c, 0, cw.c.size); val was = baked; val ep = epoch; val at = front; val v = cw.version
        try { baker.execute { try { val b = CubeBaked(v, skip).bake(copy, was, at); post { if (ep == epoch) baked = b } } catch (e: Throwable) { android.util.Log.e("CubeStage", "bake", e) } finally { busy.set(false) } } } catch (_: Exception) { busy.set(false) }
    }
    private fun flags() { val cw = world; canUndo = cw?.canUndo == true; canRedo = cw?.canRedo == true; plan?.let { p -> cw?.let { c -> filled = p.size - p.missing(c).size } } }

    fun day(dark: Boolean, now: Boolean = false) { nightTo = if (dark) 1f else 0f; if (now) night = nightTo }

    // ------------------------------------------------------------------ poser et enlever
    private val hit = CubeWorld.Hit(); private val o = FloatArray(3); private val d = FloatArray(3)
    /** Face visée tant que le doigt est posé (case et face), -1 sinon. */
    var mark = -1; private set; var markFace = 2; private set
    var press = false

    private fun aim(x: Float, y: Float): Boolean {
        val cw = world ?: return false; ray(x, y)
        return cw.ray(o[0], o[1], o[2], d[0], d[1], d[2], hit, if (taking) baked?.flow else null, if (plan != null && ghosts && !taking) ghostSet() else null)
    }
    private fun ghostSet(): Set<Int> { val p = plan ?: return emptySet(); val cw = world ?: return emptySet(); return p.cells.keys.filter { cw.at(it) == Cube.AIR }.toSet() }
    /** Où irait le cube si l'enfant levait le doigt maintenant. */
    private fun spot(): Int {
        val cw = world ?: return -1; val i = hit.i; if (i < 0) return -1; val x = CubeWorld.x(i); val y = CubeWorld.y(i); val z = CubeWorld.z(i); val k = cw.at(i)
        if (k == Cube.AIR || k == Cube.FLOWER) return i
        val f = hit.face; return if (CubeWorld.inside(x + CubeWorld.DX[f], y + CubeWorld.DY[f], z + CubeWorld.DZ[f])) CubeWorld.ix(x + CubeWorld.DX[f], y + CubeWorld.DY[f], z + CubeWorld.DZ[f]) else -1
    }
    fun point(x: Float, y: Float) { idle = 0f; mark = -1; if (mode != Mode.BUILD || plan?.kind == PlanKind.COUNT || !aim(x, y)) return; if (taking) { mark = hit.i; markFace = -1 } else { mark = hit.i; markFace = hit.face } }
    fun unpoint() { mark = -1 }

    fun tap(x: Float, y: Float) {
        mark = -1; idle = 0f; val cw = world ?: return; if (planOver > 0) return
        val any = aim(x, y); val pet = petAt(if (any) hit.t else 1e9f)
        if (pet != null) { pet.happy(); say(CubeEvent.CRY, pet.kind); return }
        if (mode != Mode.BUILD || !any) return
        val i = hit.i; val hx = CubeWorld.x(i); val hy = CubeWorld.y(i); val hz = CubeWorld.z(i); val k = cw.at(i); val p = plan
        if (p?.kind == PlanKind.COUNT) { countTap(i); return }
        if (taking) {
            if (k == Cube.AIR) { val f = baked?.flow ?: return; if (f.depth[i] <= 0f) return; val s = f.src[i]; take(cw, CubeWorld.x(s), CubeWorld.y(s), CubeWorld.z(s)); return }
            if (p != null && i !in p.cells) { tock(i); return }
            take(cw, hx, hy, hz); return
        }
        if (k == Cube.DOOR && tool == Cube.DOOR) { knobAt = i; turnDoor(); return }
        if (k == Cube.DOOR) { knob(i); doorTo[i] = !doorTo[i]; say(CubeEvent.DOOR, if (doorTo[i]) 1 else 0); return }
        if (p != null) { planPut(cw, p, i, k); return }
        // une porte se glisse dans un mur
        if (tool == Cube.DOOR && k.solid && k != Cube.ROOF && hit.face != 2 && hit.face != 3 && hy > CubeWorld.GROUND && k != Cube.DOOR) { val e = cw.swap(tool, hx, hy, hz, if (hit.face < 2) 1 else 0); if (e != null) { done(e, i, false); return } }
        val s = spot(); if (s < 0) { tock(i); return }
        val e = cw.place(tool, CubeWorld.x(s), CubeWorld.y(s), CubeWorld.z(s), doorWay(cw, s)); if (e == null) { tock(i); return }
        done(e, e.at[0], false)
    }
    /** Sens d'une porte posée en visant la case [s] (elle descend jusqu'au sol). */
    private fun doorWay(cw: CubeWorld, s: Int): Int { if (tool != Cube.DOOR) return -1; val l = cw.landing(tool, CubeWorld.x(s), CubeWorld.y(s), CubeWorld.z(s)); val i = if (l >= 0) l else s; return cw.facing(CubeWorld.x(i), CubeWorld.y(i), CubeWorld.z(i), eye[0] - cx(i), eye[2] - cz(i)) }

    // ------------------------------------------------------------------ tourner une porte
    /** La porte qu'on vient de poser ou de toucher : un bouton la tourne, le temps d'y penser. */
    private var knobAt = -1; private var knobEnd = 0f
    private fun knob(i: Int) { knobAt = i; knobEnd = clock + 9f }
    /** Où est ce bouton à l'écran, en pixels ; null : pas de bouton. */
    class Knob(val x: Float, val y: Float)
    @Volatile var turning: Knob? = null; private set
    fun turnDoor() { idle = 0f; val cw = world ?: return; val i = knobAt; if (i < 0 || planOver > 0) return; val e = cw.turn(i) ?: return; done(e, i, false) }
    private fun placeKnob(cw: CubeWorld?) {
        val i = knobAt; if (i < 0) { turning = null; return }
        if (cw == null || mode != Mode.BUILD || taking || planOver > 0 || clock > knobEnd || cw.at(i) != Cube.DOOR) { knobAt = -1; turning = null; return }
        tmp4[0] = cx(i); tmp4[1] = cy(i) + 0.72f; tmp4[2] = cz(i); tmp4[3] = 1f; Matrix.multiplyMV(out4, 0, vp, 0, tmp4, 0)
        turning = if (out4[3] < 0.3f) null else Knob((out4[0] / out4[3] * 0.5f + 0.5f) * w, (0.5f - out4[1] / out4[3] * 0.5f) * h)
    }
    private fun take(cw: CubeWorld, x: Int, y: Int, z: Int) { val e = cw.remove(x, y, z); if (e == null) tock(CubeWorld.ix(x, y, z)) else done(e, CubeWorld.ix(x, y, z), true) }
    private fun tock(i: Int) { jolt(i, 0.05f); say(CubeEvent.TOCK, i) }

    /** Ce qui se voit et s'entend d'un changement. */
    private fun done(e: CubeWorld.Edit, main: Int, away: Boolean) {
        val cw = world ?: return
        for (j in e.at.indices) {
            val i = e.at[j]; val was = Cube.of(e.was[j].toInt()); val now = Cube.of(e.now[j].toInt()); actors.removeAll { it.cell == i && it.type != Actor.KEEP }
            if (now != Cube.AIR) { popAt[i] = clock; if (now.full) actors.add(Actor(i, now, Actor.IN)) } else if (was.full) actors.add(Actor(i, was, Actor.OUT))
            if (now == Cube.DOOR) { door[i] = 0f; doorTo[i] = false; knob(i) } else if (j == 0) knobAt = -1
            val c = if (now != Cube.AIR) color(now) else color(was); if (j < 24) fx.pop(cx(i), cy(i) - (if (now != Cube.AIR) 0.35f else 0f), cz(i), 1f, 0.34f, c)
            if (now != Cube.AIR && j < 12) for (q in 0..5) { val a = q * 1.047f; fx.add(BallFx.PUFF, cx(i) + cos(a) * 0.45f, cy(i) - 0.45f, cz(i) + sin(a) * 0.45f, cos(a) * 1.1f, 0.15f, sin(a) * 1.1f, 0.45f, 0.14f, 0.34f, 0xFFFFFF, 0.35f, 0f, 2.5f) }
        }
        jolt(main, if (away) -0.10f else 0.13f); if (away) say(CubeEvent.REMOVE, cw.at(main).code, e.was.firstOrNull { it.toInt() != 0 }?.toInt() ?: 0) else say(CubeEvent.PLACE, cw.at(main).code, CubeWorld.y(main) - CubeWorld.GROUND)
        saved = Saved(slot, cw.encode())          // (tout de suite : quitter avant la fin des maillages ne perd pas ce cube)
        for (a in pets) a.free(cw); flags(); request(cw)
    }
    fun undo() { idle = 0f; val cw = world ?: return; if (planOver > 0) return; val e = cw.undo() ?: return; done(e, e.at[0], cw.at(e.at[0]) == Cube.AIR); say(CubeEvent.UNDO) }
    fun redo() { idle = 0f; val cw = world ?: return; if (planOver > 0) return; val e = cw.redo() ?: return; done(e, e.at[0], cw.at(e.at[0]) == Cube.AIR); say(CubeEvent.UNDO, 1) }
    private fun color(k: Cube) = if (k.plain) k.tint else when (k) { Cube.GRASS, Cube.TREE, Cube.FIR -> 0x8FD850; Cube.SAND -> 0xFFE2A2; Cube.WOOD, Cube.DOOR, Cube.FENCE -> 0xE0A566; Cube.BRICK, Cube.ROOF -> 0xF0704E; Cube.WATER -> 0x7FD6FF; Cube.LAMP -> 0xFFD978; Cube.FLOWER -> 0xFF9CC4; else -> 0xE8ECF4 }

    // ------------------------------------------------------------------ les plans
    var plan: CubePlan? = null; private set
    /** 0 : on construit ; 1 : c'est réussi, on compte ; 2 : la fête ; 3 : fini. */
    var planOver = 0; private set; private var overT = 0f; private var counting = -1f; private var countN = 0
    val counted = LinkedHashSet<Int>(); private var idle = 0f; var hintAfter = 0f

    private fun planPut(cw: CubeWorld, p: CubePlan, i: Int, k: Cube) {
        // le cube visé, s'il attend une autre couleur, en change ; sinon la case devant la face touchée, ou la plus proche qui manque
        var s = if (i in p.cells && k != Cube.AIR && k != p.cells[i] && tool != k) i else spot()
        if (s >= 0 && tool.soft) cw.landing(tool, CubeWorld.x(s), CubeWorld.y(s), CubeWorld.z(s)).let { if (it >= 0) s = it }
        if (s !in p.cells || (cw.at(s) == p.cells[s])) { ghosts = true; tock(i); return }
        val e = (if (cw.at(s) == Cube.AIR) cw.place(tool, CubeWorld.x(s), CubeWorld.y(s), CubeWorld.z(s), doorWay(cw, s)) else cw.swap(tool, CubeWorld.x(s), CubeWorld.y(s), CubeWorld.z(s))) ?: run { tock(i); return }
        done(e, e.at[0], false); val at = e.at[0]
        if (p.done(cw)) { planOver = 1; overT = 0f; counting = -1f; countN = 0; say(CubeEvent.PLAN_DONE) } else if (p.cells[at] == cw.at(at)) say(CubeEvent.PLAN_GOOD, filled) else { ghosts = true; say(CubeEvent.PLAN_TINT, p.cells[at]!!.code) }
    }
    private fun countTap(i: Int) { val p = plan ?: return; if (counting >= 0f) return; if (i !in p.cells) { tock(i); return }; val a = actors.firstOrNull { it.cell == i } ?: return; a.t = 0f; if (counted.add(i)) { a.glow = 1f; say(CubeEvent.COUNT, counted.size) } else say(CubeEvent.TOCK, i) }
    /** Tous les cubes se comptent, l'un après l'autre ; [win] : la réponse était la bonne. */
    fun countAll(win: Boolean) { if (plan == null || planOver > 0) return; for (a in actors) a.glow = 0f; counted.clear(); counting = 0f; countN = 0; if (win) { planOver = 1; overT = 0f; say(CubeEvent.PLAN_DONE) } else fit() }

    private fun stepPlan(dt: Float) {
        val p = plan ?: return; val cw = world ?: return; idle += dt
        if (planOver == 0 && p.kind != PlanKind.COUNT && hintAfter > 0f && idle > hintAfter) ghosts = true
        if (planOver == 1) { overT += dt; if (counting < 0f && overT > 0.9f) { counting = 0f; countN = 0; for (i in p.order) { actors.removeAll { it.cell == i }; if (cw.at(i).full) actors.add(Actor(i, cw.at(i), Actor.KEEP)) }; request(cw) } }
        if (counting >= 0f) {
            counting += dt; val pace = if (p.size > 8) 0.46f else 0.60f
            if (countN < p.size) { if (counting > countN * pace) { val i = p.order[countN++]; counted.add(i); val a = actors.firstOrNull { it.cell == i && it.type == Actor.KEEP }; if (a != null) { a.t = 0f; a.glow = 1f } else popAt[i] = clock; fx.pop(cx(i), cy(i) + 0.4f, cz(i), 1f, 0.4f, color(p.cells[i]!!)); say(CubeEvent.COUNT, countN, 1) } }
            else if (counting > p.size * pace + 0.55f) {
                counting = -1f; if (planOver == 1) { planOver = 2; overT = 0f; say(CubeEvent.PLAN_END); for (i in p.cells.keys) fx.grow(cx(i), cy(i), cz(i), 0.22f) } else { counted.clear(); for (a in actors) a.glow = 0f; say(CubeEvent.COUNTED) }
            }
        }
        if (planOver == 2) { overT += dt; camYawV = 0.35f; if (fx.rnd.nextFloat() < dt * 14f) fx.confetti(0f, 6f, 0f, 2.2f, 2) }
    }

    // ------------------------------------------------------------------ la caméra
    val eye = FloatArray(3); val look = FloatArray(3); var fov = 34f; private set; val proj = FloatArray(16); val view = FloatArray(16); val vp = FloatArray(16); private val inv = FloatArray(16)
    private var yaw = 0.62f; private var pitch = 0.60f; private var dist = 30f; private var distTo = 30f; private val aimAt = floatArrayOf(0f, 0.8f, 0f)
    private var camYawV = 0f; private var camPitchV = 0f; private var held = false; private val pinch = FloatArray(3); private var pinching = false
    private val tmp4 = FloatArray(4); private val out4 = FloatArray(4)
    private fun radius() = if (world?.land == Land.PLAN) 5.4f else 9.3f
    private fun full(): Float { fov = if (w < h) 44f else 32f; val free = ((w * (1f - padRight)) / (h * (1f - padBottom))); return radius() / (tan(fov * PI_F / 360f) * (1f - padBottom) * min(free * 1.04f, 1.35f)) }

    /** Revient à une belle vue de toute l'île. */
    fun home(now: Boolean) { distTo = full(); aimTo[0] = 0f; aimTo[1] = if (world?.land == Land.PLAN) 1.1f else 0.6f; aimTo[2] = 0f; if (now) { yaw = 0.42f; pitch = 0.56f; dist = distTo * 1.45f; for (i in 0..2) aimAt[i] = aimTo[i] } }
    private fun fit() { distTo = full(); aimTo[0] = 0f; aimTo[1] = 1.1f; aimTo[2] = 0f }
    private val aimTo = floatArrayOf(0f, 0.8f, 0f)
    fun hold(on: Boolean) { held = on; if (on) { camYawV = 0f; camPitchV = 0f } else pinching = false }
    fun drag(dx: Float, dy: Float, dt: Float) {
        idle = 0f; val u = min(w, h); val a = -dx / u * 3.4f; val b = dy / u * 2.4f; yaw += a; pitch = (pitch + b).coerceIn(-0.12f, 1.42f)
        val k = 1f / max(dt, 0.004f); camYawV += (a * k - camYawV) * 0.4f; camPitchV += (b * k - camPitchV) * 0.4f
    }
    fun zoom(x: Float, y: Float, s: Float) {
        idle = 0f; if (!pinching) { pinching = true; if (aim(x, y)) { pinch[0] = hit.px; pinch[1] = hit.py; pinch[2] = hit.pz } else { pinch[0] = 0f; pinch[1] = 0.8f; pinch[2] = 0f } }
        val far = full() * 1.25f; val was = distTo; distTo = (distTo / s).coerceIn(5.5f, far); val k = 1f - distTo / was
        if (k > 0f) for (i in 0..2) aimTo[i] += (pinch[i] - aimTo[i]) * min(1f, k * 1.25f) else { val z = min(1f, -k * 2.2f); aimTo[0] -= aimTo[0] * z; aimTo[1] += (0.7f - aimTo[1]) * z; aimTo[2] -= aimTo[2] * z }
    }

    private fun camera(dt: Float) {
        val q = 1f - exp(-dt * 9f); val hh = hero
        val wantX = padRight; val wantY = padBottom; val e = 1f - exp(-dt * 6f); shX += (wantX - shX) * e; shY += (wantY - shY) * e
        if (mode == Mode.WALK && hh != null) {
            // derrière l'enfant, d'assez haut ; elle tourne lentement, et jamais quand le doigt la tient
            if (hh.moving && !held) { var a = hh.yaw + PI_F - yaw; while (a > PI_F) a -= 2 * PI_F; while (a < -PI_F) a += 2 * PI_F; val away = abs(a); if (away in 0.25f..2.7f) yaw += (a * 0.7f * dt).coerceIn(-0.55f * dt, 0.55f * dt) }
            fov += ((if (w < h) 50f else 38f) - fov) * q; val g = 1f - exp(-dt * 4.5f); aimAt[0] += (hh.x - aimAt[0]) * g; aimAt[2] += (hh.z - aimAt[2]) * g; aimAt[1] += (hh.y + 0.75f - aimAt[1]) * (1f - exp(-dt * 2.6f)); dist += (distTo - dist) * (1f - exp(-dt * 2.2f)); pitch += (pitch.coerceIn(0.36f, 0.85f) - pitch) * q
        } else {
            val f = if (w < h) 44f else 32f; if (mode == Mode.SHOW) { full(); distTo = full() * (if (w < h) 1.02f else 1.0f); aimTo[0] = 0f; aimTo[1] = 0.3f; aimTo[2] = 0f; pitch += (0.42f - pitch) * q * 0.4f; camYawV = 0.13f } else fov += (f - fov) * q
            dist += (distTo - dist) * (1f - exp(-dt * (if (cutIn > 0f) 2.6f else 10f))); cutIn = max(0f, cutIn - dt * 0.7f); for (i in 0..2) aimAt[i] += (aimTo[i] - aimAt[i]) * q
        }
        if (!held) { yaw += camYawV * dt; pitch = (pitch + camPitchV * dt).coerceIn(-0.12f, 1.42f); if (mode != Mode.SHOW && planOver < 2) camYawV *= exp(-dt * 3.2f); camPitchV *= exp(-dt * 5f) }
        aimCam(yaw, pitch, dist, aimAt[0], aimAt[1], aimAt[2], fov, w / h, shX, shY)
    }
    private fun aimCam(ya: Float, pi: Float, di: Float, x: Float, y: Float, z: Float, fv: Float, aspect: Float, sx: Float, sy: Float) {
        look[0] = x; look[1] = y; look[2] = z; eye[0] = x + sin(ya) * cos(pi) * di; eye[1] = y + sin(pi) * di; eye[2] = z + cos(ya) * cos(pi) * di
        Matrix.perspectiveM(proj, 0, fv, aspect, 0.3f, 260f); proj[8] += sx; proj[9] -= sy        // (l'île au milieu de la place libre)
        Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], x, y, z, 0f, 1f, 0f); Matrix.multiplyMM(vp, 0, proj, 0, view, 0); Matrix.invertM(inv, 0, vp, 0)
    }
    /** La vue des petites photos ; [again] remet ensuite la caméra de l'enfant. */
    fun photoCam(aspect: Float) { val f = 30f; val fit = 8.4f / tan(f * PI_F / 360f) / min(1f, aspect); aimCam(0.55f, 0.50f, fit, 0f, 0.1f, 0f, f, aspect, 0f, 0f) }
    val sightDist get() = sqrt((look[0] - eye[0]) * (look[0] - eye[0]) + (look[1] - eye[1]) * (look[1] - eye[1]) + (look[2] - eye[2]) * (look[2] - eye[2]))

    private fun ray(x: Float, y: Float) {
        fun un(zz: Float, r: FloatArray) { tmp4[0] = x / w * 2f - 1f; tmp4[1] = 1f - y / h * 2f; tmp4[2] = zz; tmp4[3] = 1f; Matrix.multiplyMV(out4, 0, inv, 0, tmp4, 0); for (i in 0..2) r[i] = out4[i] / out4[3] }
        un(-1f, o); un(1f, d); var n = 0f; for (i in 0..2) { d[i] -= o[i]; n += d[i] * d[i] }; n = 1f / sqrt(n); for (i in 0..2) d[i] *= n
    }

    // ------------------------------------------------------------------ quelqu'un qui marche
    open inner class Walker(var cell: Int, val speed: Float, val spring: Float) {
        var x = cx(cell); var z = cz(cell); var y = CubeWorld.OY + CubeWorld.y(cell).toFloat(); var yaw = 0f; private var yawTo = 0f; var path = IntArray(0); private var at = 0; private var from = cell; var t = 1f; private var len = 0.4f; var up = 0; var stride = 0f; var wob = 0f; var swim = 0f; var walk = 0f
        val moving get() = t < 1f || at < path.size
        fun go(p: IntArray) { path = p; at = 0 }
        open fun arrived(jump: Boolean) {}
        open fun leap() {}
        fun step(dt: Float, cw: CubeWorld) {
            wob += (0f - wob) * (1f - exp(-dt * 9f))
            if (t >= 1f && at < path.size) {
                val n = path[at++]; if (!cw.stand(CubeWorld.x(n), CubeWorld.y(n), CubeWorld.z(n))) { path = IntArray(0); at = 0 } else {
                    from = cell; cell = n; up = CubeWorld.y(n) - CubeWorld.y(from); val far = if (CubeWorld.x(n) != CubeWorld.x(from) && CubeWorld.z(n) != CubeWorld.z(from)) 1.414f else 1f
                    len = far / speed * (if (up > 0) 1.25f else if (up < 0) 1.1f + 0.12f * -up else 1f); t = 0f; yawTo = atan2(cx(n) - cx(from), cz(n) - cz(from)); if (up != 0) leap() } }
            var a = yawTo - yaw; while (a > PI_F) a -= 2 * PI_F; while (a < -PI_F) a += 2 * PI_F; yaw += a * (1f - exp(-dt * 11f))
            val busy = t < 1f; walk += ((if (busy && up == 0) 1f else 0f) - walk) * (1f - exp(-dt * 12f))
            if (busy) { t = min(1f, t + dt / len); stride += dt * speed; x = cx(from) + (cx(cell) - cx(from)) * t; z = cz(from) + (cz(cell) - cz(from)) * t }
            val fl = cw.flowDepth(cell); val sw = if (fl > 0.3f) fl - 0.42f else 0f; swim += (sw - swim) * (1f - exp(-dt * 6f))
            val y0 = cw.floorAt(cx(from), CubeWorld.y(from), cz(from)); val y1 = cw.floorAt(cx(cell), CubeWorld.y(cell), cz(cell))
            y = swim + if (!busy) y1 else if (up == 0) { val u = if (t < 0.5f) from else cell; cw.floorAt(x, CubeWorld.y(u), z) + spring * abs(sin(t * PI_F)) } else if (up > 0) y0 + (y1 - y0) * (1f - (1f - min(1f, t * 1.45f)).let { it * it }) + 0.32f * sin(min(1f, t * 1.05f) * PI_F) else y0 + (y1 - y0) * t * t + 0.30f * sin(t * PI_F) * (1f - t * 0.4f)
            if (busy && t >= 1f) { if (up != 0) wob = -0.22f; arrived(up != 0) }
        }
        /** Un cube est arrivé là où il se tenait : il se retrouve dessus. */
        fun free(cw: CubeWorld) { if (cw.stand(CubeWorld.x(cell), CubeWorld.y(cell), CubeWorld.z(cell))) return; path = IntArray(0); at = 0; val x0 = CubeWorld.x(cell); val z0 = CubeWorld.z(cell); var n = -1; for (yy in CubeWorld.y(cell) until CubeWorld.H) if (cw.stand(x0, yy, z0)) { n = CubeWorld.ix(x0, yy, z0); break }; if (n < 0) n = cw.drop(x0, CubeWorld.y(cell), z0); if (n < 0) n = cw.near(x0, z0); if (n < 0) return; from = cell; cell = n; up = 1; t = 0f; len = 0.45f }
    }
    private fun CubeWorld.flowDepth(i: Int) = baked?.flow?.depth?.get(i) ?: 0f

    inner class Pet(c: Int, val kind: Int, val size: Float) : Walker(c, if (kind == 0 || kind == 7) 1.1f else 1.6f, if (kind == 2 || kind == 1) 0.22f else 0.07f) {
        private var wait = 1f + fx.rnd.nextFloat() * 5f; private var joy = 0f; var lift = 0f; val tint = 0xFFFFFF
        fun happy() { joy = 1f; wob = -0.25f; path = IntArray(0); wait = 2.5f; for (i in 0..4) fx.add(BallFx.SPARK, x, y + size * 0.8f, z, (fx.rnd.nextFloat() - 0.5f) * 2f, 1.5f + fx.rnd.nextFloat(), (fx.rnd.nextFloat() - 0.5f) * 2f, 0.6f, 0.22f, 0.04f, 0xFFF1B0, 1f, 3f, 1f) }
        fun live(dt: Float, cw: CubeWorld) {
            step(dt, cw); joy = max(0f, joy - dt * 1.1f); lift = if (joy > 0f) 0.45f * abs(sin((1f - joy) * 2f * PI_F)) * joy else 0f
            if (moving) return; wait -= dt; if (wait > 0f) return; wait = 1.5f + fx.rnd.nextFloat() * 6f
            // une petite balade à côté, jamais dans l'eau ni dans une maison fermée
            repeat(6) { val a = CubeWorld.x(cell) + fx.rnd.nextInt(5) - 2; val b = CubeWorld.z(cell) + fx.rnd.nextInt(5) - 2; val yy = CubeWorld.y(cell)
                if (cw.stand(a, yy, b) && cw.at(a, yy, b) == Cube.AIR && cw.flowDepth(CubeWorld.ix(a, yy, b)) <= 0f && pets.none { it !== this && it.cell == CubeWorld.ix(a, yy, b) }) { val p = cw.path(cell, CubeWorld.ix(a, yy, b)); if (p.size in 1..5 && p.all { CubeWorld.y(it) == yy && cw.at(it) == Cube.AIR && cw.flowDepth(it) <= 0f }) { go(p); return } } }
        }
    }
    val pets = ArrayList<Pet>()
    private fun herd(cw: CubeWorld) {
        pets.clear(); val list = CubeModels.HERDS.getValue(cw.land); val f = cw.flow(CubeWorld.Water())
        for ((n, e) in list.withIndex()) { val a = n * 2.4f + 2.2f; val r = if (cw.land == Land.PLAN) 4.2f else 5.8f; val c = meadow(cw, f, (10 + cos(a) * r).toInt(), (10 + sin(a) * r).toInt()); if (c >= 0) pets.add(Pet(c, PETS.indexOf(e.first), e.second).also { it.yaw = a }) }
    }
    /** Un coin de sol libre, au ras de l'île, le plus près possible. */
    private fun meadow(cw: CubeWorld, f: CubeWorld.Water, x: Int, z: Int): Int {
        val y = CubeWorld.GROUND + 1; var best = -1; var bd = 1e9f
        for (b in 0 until CubeWorld.N) for (a in 0 until CubeWorld.N) { val i = CubeWorld.ix(a, y, b); if (!cw.stand(a, y, b) || cw.at(i) != Cube.AIR || f.depth[i] > 0f || pets.any { it.cell == i }) continue; val d2 = ((a - x) * (a - x) + (b - z) * (b - z)).toFloat(); if (d2 < bd) { bd = d2; best = i } }
        return best
    }
    private fun petAt(limit: Float): Pet? {
        var best: Pet? = null; var bt = limit
        for (p in pets) { val r = 0.42f + 0.2f * p.size; val vx = p.x - o[0]; val vy = p.y + 0.4f * p.size - o[1]; val vz = p.z - o[2]; val m = vx * d[0] + vy * d[1] + vz * d[2]; val q = vx * vx + vy * vy + vz * vz - m * m; if (m > 0f && q < r * r && m - r < bt) { bt = m; best = p } }
        return best
    }

    // ------------------------------------------------------------------ la promenade
    inner class Hero(c: Int) : Walker(c, 3.1f, 0.03f) {
        private var foot = 0
        override fun arrived(jump: Boolean) { if (jump) { say(CubeEvent.LAND); for (i in 0..5) { val a = i * 1.05f; fx.add(BallFx.PUFF, x, y + 0.05f, z, cos(a), 0.3f, sin(a), 0.4f, 0.10f, 0.26f, 0xFFFFFF, 0.4f, 0f, 2f) } } else if (++foot % 2 == 0) say(CubeEvent.STEP, world?.at(cell - CubeWorld.N * CubeWorld.N)?.code ?: 0); if (swim > 0.1f) say(CubeEvent.SPLASH) }
        override fun leap() { say(CubeEvent.HOP) }
    }
    var hero: Hero? = null; private set
    /** Là où l'enfant a montré du doigt : un rond au sol. */
    val goal = FloatArray(4); private var goalCell = -1; private var fingerX = -1f; private var fingerY = 0f; private var reAim = 0f

    fun walk() {
        val cw = world ?: return; mark = -1; val c = cw.near(10, 15); if (c < 0) return
        hero = Hero(c).also { it.yaw = yaw; it.wob = -0.3f }; mode = Mode.WALK; goalCell = -1; goal[3] = 0f; distTo = if (w < h) 10f else 8.4f; pitch = pitch.coerceIn(0.3f, 0.9f); fx.grow(cx(c), cy(c), cz(c), 0.25f); say(CubeEvent.WALK, 1)
    }
    fun build() { if (hero == null) return; hero = null; mode = Mode.BUILD; doorTo.fill(false); goal[3] = 0f; fingerX = -1f; home(false); say(CubeEvent.WALK, 0) }
    /** Le doigt montre où aller. */
    fun lead(x: Float, y: Float) { fingerX = x; fingerY = y; leaving = false; if (!led) { led = true; reAim = 0f } }
    /** Le doigt est levé : on va jusqu'où il montrait. */
    fun arrive() { leaving = true; led = false }
    /** Deux doigts : on s'arrête, c'est la caméra qui bouge. */
    fun stay() { fingerX = -1f; led = false }
    private var led = false; private var leaving = false
    fun poke(x: Float, y: Float): Boolean { val any = aim(x, y); val p = petAt(if (any) hit.t + 0.5f else 1e9f) ?: return false; p.happy(); say(CubeEvent.CRY, p.kind); return true }
    private fun stepWalk(dt: Float, cw: CubeWorld) {
        val a = hero ?: return
        if (fingerX >= 0f) { reAim -= dt; if (reAim <= 0f) { reAim = 0.12f; if (aim(fingerX, fingerY)) {
            val i = hit.i; val f = hit.face; var gx = CubeWorld.x(i); var gy = CubeWorld.y(i) + 1; var gz = CubeWorld.z(i); val k = cw.at(i)
            if (!k.solid) gy-- else if (f != 2 && !cw.stand(gx, gy, gz)) { gx += CubeWorld.DX[f]; gy -= 1; gz += CubeWorld.DZ[f] }
            val to = if (!CubeWorld.inside(gx, gy, gz)) -1 else if (cw.stand(gx, gy, gz)) CubeWorld.ix(gx, gy, gz) else cw.drop(gx, gy, gz)
            if (to >= 0 && to != goalCell) { goalCell = to; val p = cw.path(a.cell, to); a.go(p); val e = if (p.isEmpty()) a.cell else p.last(); goal[0] = cx(e); goal[1] = cw.floorAt(cx(e), CubeWorld.y(e), cz(e)); goal[2] = cz(e); goal[3] = 1f } } }; if (leaving) { fingerX = -1f; leaving = false } }
        a.step(dt, cw); if (!a.moving) { goal[3] = max(0f, goal[3] - dt * 3f); if (fingerX < 0f) goalCell = -1 }
        if (a.swim > 0.1f && a.moving && fx.rnd.nextFloat() < dt * 12f) fx.add(BallFx.RING, a.x, a.y + 0.40f, a.z, 0f, 0f, 0f, 0.6f, 0.1f, 0.5f, 0xE8FBFF, 0.5f, 0f, 0f)
    }

    // ------------------------------------------------------------------ une image
    fun step(dt: Float) {
        while (true) (orders.poll() ?: break)()
        clock += dt; night += (nightTo - night) * (1f - exp(-dt * 2.2f)); if (abs(nightTo - night) < 0.002f) night = nightTo
        val cw = world; fx.step(dt)
        for (s in 0..2) { shockT[s] += dt; val t = shockT[s]; shock[s * 4 + 3] = if (t > 0.8f) 0f else shockK[s] * exp(-t * 6f) * cos(t * 22f) }
        if (cw != null) {
            for (a in actors) { a.t += dt; pose(a) }
            // un cube arrivé rejoint les autres : les maillages se refont avec lui, puis il s'efface
            var j = 0; while (j < actors.size) { val a = actors[j]; if (a.over && (a.type == Actor.OUT || (baked?.version == cw.version && baked?.skip?.contains(a.cell) == false))) actors.removeAt(j) else j++ }
            if (!busy.get()) request(cw, if (actors.isEmpty()) emptySet() else actors.filter { it.type == Actor.KEEP || (it.type == Actor.IN && !it.over) }.map { it.cell }.toSet())
            for (p in pets) p.live(dt, cw); if (mode == Mode.WALK) stepWalk(dt, cw); stepPlan(dt); doors(dt, cw); water(dt)
        }
        camera(dt); placeKnob(cw)
    }
    /** Taille, écrasement et saut d'un cube qui arrive, s'en va, ou se fait compter. */
    private fun pose(a: Actor) { val t = a.t; when (a.type) {
        Actor.IN -> { val u = min(1f, t / 0.16f); a.pop[0] = 0.35f + 0.65f * (1f - (1f - u) * (1f - u)) + 0.10f * exp(-t * 7f) * sin(t * 24f) * (if (t > 0.1f) 1f else 0f); a.pop[1] = if (t < 0.12f) 0f else -0.30f * exp(-(t - 0.12f) * 8f) * cos((t - 0.12f) * 26f); a.pop[2] = 0.75f * (1f - u) * (1f - u) }
        Actor.OUT -> { val u = min(1f, t / 0.22f); a.pop[0] = (1f + 0.35f * sin(u * PI_F * 0.6f)) * (1f - u * u); a.pop[1] = 0.25f * u; a.pop[2] = 0.35f * u }
        else -> { val u = t / 0.42f; a.pop[0] = 1f; a.pop[2] = if (u < 1f) 0.42f * sin(u * PI_F) else 0f; a.pop[1] = if (u in 1f..2f) -0.18f * exp(-(u - 1f) * 5f) * cos((u - 1f) * 9f) else if (u < 1f) 0.12f * sin(u * PI_F) else 0f }
    } }
    private fun doors(dt: Float, cw: CubeWorld) {
        val b = baked ?: return
        for (i in b.props) { if (cw.at(i) != Cube.DOOR) continue; val a = hero; var open = doorTo[i]
            if (a != null) { val dx = a.x - cx(i); val dz = a.z - cz(i); if (dx * dx + dz * dz < 2.0f && abs(a.y + 0.5f - cy(i)) < 1.2f) open = true }
            val was = door[i]; door[i] += ((if (open) 1f else 0f) - was) * (1f - exp(-dt * 8f)); if (a != null && was < 0.08f && door[i] >= 0.08f) say(CubeEvent.DOOR, 1) }
    }
    private fun water(dt: Float) {
        // de l'écume au pied des cascades, et la brume sous l'île
        val b = baked ?: return; if (b.water.ni == 0) return; val n = CubeWorld.N * CubeWorld.N; val f = b.flow
        for (q in 0..5) { if (fx.rnd.nextFloat() > dt * 16f) continue; val i = splash(b) ; if (i < 0) return; if (front < b.born[i] + 1f || f.depth[i] <= 0f || i + n >= CubeWorld.CELLS) continue
            val u = fx.rnd.nextFloat() - 0.5f; val v = fx.rnd.nextFloat() - 0.5f; fx.add(BallFx.FLAKE, cx(i) + u, cy(i) + 0.25f, cz(i) + v, u * 1.6f, 1.1f + fx.rnd.nextFloat(), v * 1.6f, 0.5f, 0.045f, 0.02f, 0xF2FCFF, 0.9f, 6f, 0.5f); fx.add(BallFx.PUFF, cx(i) + u, cy(i) + 0.2f, cz(i) + v, u * 0.5f, 0.35f, v * 0.5f, 0.9f, 0.14f, 0.42f, 0xFFFFFF, 0.28f, 0f, 1f) }
        if (f.void.isNotEmpty() && fx.rnd.nextFloat() < dt * 7f) { val c = f.void.elementAt(fx.rnd.nextInt(f.void.size)); if (front > b.born[c] + 5f) fx.add(BallFx.PUFF, CubeWorld.OX + c % CubeWorld.N + 0.5f, CubeWorld.OY - 5.5f - 2f * fx.rnd.nextFloat(), CubeWorld.OX + c / CubeWorld.N + 0.5f, (fx.rnd.nextFloat() - 0.5f) * 0.8f, 0.25f, (fx.rnd.nextFloat() - 0.5f) * 0.8f, 2.4f, 0.6f, 1.9f, 0xFFFFFF, 0.16f, 0f, 0.4f) }
    }
    private var splashOf: CubeBaked? = null; private var splashAt = IntArray(0)
    private fun splash(b: CubeBaked): Int { if (splashOf !== b) { splashOf = b; val n = CubeWorld.N * CubeWorld.N; splashAt = (n until CubeWorld.CELLS - n).filter { b.flow.fall[it] && b.flow.depth[it - n] <= 0f || (b.flow.fall[it] && !b.flow.fall[it - n]) }.toIntArray() }; return if (splashAt.isEmpty()) -1 else splashAt[fx.rnd.nextInt(splashAt.size)] }
}
