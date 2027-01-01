package com.goodbrainrot.app.ui.marble

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// « La machine à billes » — la course. Pas fixe de 1/240 s, sans hasard : la même machine donne toujours la même course.
//
// Une bille est libre (elle roule et rebondit contre les segments des pièces, avec un vrai moment d'inertie : elle prend la
// vitesse de 5/7 de la pente), ou guidée le long d'un chemin dans l'espace (virage, spirale, looping, tube, aiguillage, vis),
// ou dans l'entonnoir. Dans le looping, elle décolle si elle va trop doucement, et retombe dedans. Une bille qui ne bouge
// plus saute gentiment devant la machine et finit sur la table.
// ===========================================================================
internal enum class Ev { ROLL_HIT, NOTE, CLICK, DOMINO, DOMINO_END, TRAMP, SPLIT, FUNNEL_IN, FUNNEL_OUT, GUIDE_IN, BUCKET, RELEASE, WAKE, HOP, LOOP_OK, DONE }
internal class Event(val ev: Ev, val piece: Int, val a: Int, val force: Float, val x: Float, val y: Float, val stuff: Stuff = Stuff.WOOD, val ball: Int = 0)

internal class Marble(val id: Int, val look: Int) {
    enum class Mode { HELD, FREE, GUIDE, FUNNEL, WAIT, BUCKET, REST }
    var mode = Mode.HELD; var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f
    /** Vitesse de la surface par rapport au centre : égale à la vitesse le long du rail quand la bille roule sans glisser. */
    var roll = 0f
    val q = floatArrayOf(0f, 0f, 0f, 1f)
    var piece = -1; var way = 0; var s = 0f; var sv = 0f; var loose = false; var passed = false
    var rho = 0f; var phi = 0f; var spin = 0f; var blend = 0f
    /** Dernier appui : normale, matière, il y a combien de temps. */
    var nx = 0f; var ny = 1f; var air = 1f; var on = Stuff.WOOD; var onPiece = -1
    var still = 0f; var born = 0f; var hop = false; var slot = 0; var mx0 = 0f; var mx1 = 0f; var my0 = 0f; var my1 = 0f; var span = 0f; var tour = 0f; var tx0 = 0f; var tx1 = 0f; var ty0 = 0f; var ty1 = 0f
    var px = 0f; var py = 0f; var pz = 0f; var far = 0f
    /** Bille de la pluie : pas encore posée ([fresh]), en train de disparaître ([fade], 0..1), partie ([out]). */
    var rain = false; var fresh = false; var fade = 0f; var out = false
    val speed get() = sqrt(vx * vx + vy * vy + vz * vz)
    val moving get() = mode == Mode.FREE || mode == Mode.GUIDE || mode == Mode.FUNNEL
    fun turn(ax: Float, ay: Float, az: Float) {
        val a = sqrt(ax * ax + ay * ay + az * az); if (a < 1e-7f) return; val h = a * 0.5f; val s = (h - h * h * h / 6f) / a; val c = 1f - h * h / 2f; val bx = ax * s; val by = ay * s; val bz = az * s
        val x = c * q[0] + bx * q[3] + by * q[2] - bz * q[1]; val y = c * q[1] - bx * q[2] + by * q[3] + bz * q[0]; val z = c * q[2] + bx * q[1] - by * q[0] + bz * q[3]; val w = c * q[3] - bx * q[0] - by * q[1] - bz * q[2]
        val l = 1f / sqrt(x * x + y * y + z * z + w * w); q[0] = x * l; q[1] = y * l; q[2] = z * l; q[3] = w * l
    }
}

/** Un plateau ou un moulin : il tourne autour d'un axe et pousse les billes. */
internal class Rotor(val piece: Int, val cx: Float, val cy: Float, val inertia: Float, val lo: Float, val hi: Float, val rest: Float, val pull: Float, val drag: Float, val seg: FloatArray) {
    var a = rest; var w = 0f; var hit = 0f
}

/** Une rangée de dominos. */
internal class Row(val piece: Int, val m: Float, val x: Float, val y: Float) {
    val a = FloatArray(Blueprints.DOMINOS); val w = FloatArray(Blueprints.DOMINOS); val struck = BooleanArray(Blueprints.DOMINOS); var on = false; var ended = false
    /** Se redresse (1 → 0), depuis la position [low]. */
    var rise = 0f; val low = FloatArray(Blueprints.DOMINOS)
    fun bx(i: Int) = x + m * (Blueprints.DOM_X + i * Blueprints.DOM_GAP)
    fun by(i: Int) = y - (Blueprints.DOM_X + i * Blueprints.DOM_GAP) * SLOPE
}

internal class MarbleSim(val board: Board) {
    private class Seg(val ax: Float, val ay: Float, val bx: Float, val by: Float, val stuff: Stuff, val piece: Int, val note: Int, val back: Float) { val x0 = min(ax, bx) - 0.4f; val x1 = max(ax, bx) + 0.4f; val y0 = min(ay, by) - 0.4f; val y1 = max(ay, by) + 0.4f }
    private class Gate(val piece: Int, val x: Float, val y: Float, val dir: Int, val way: Int, val end: Boolean)
    private class Pit(val piece: Int, val x: Float, val y: Float)

    val pieces: List<Piece> = board.pieces.toList()
    /** La pluie en ajoute pendant que le son, sur un autre fil, parcourt la liste : elle se copie à chaque ajout. */
    val balls = java.util.concurrent.CopyOnWriteArrayList<Marble>(); val rotors = ArrayList<Rotor>(); val rows = ArrayList<Row>()
    val flap = IntArray(pieces.size); val swing = FloatArray(pieces.size); val swingV = FloatArray(pieces.size)
    /** Billes arrivées dans chaque seau, et en tout. */
    val inBucket = IntArray(pieces.size); var home = 0; private set; var rung = 0; private set
    val events = ArrayList<Event>(); var t = 0f; private set; var over = false; private set
    private val segs = ArrayList<Seg>(); private val gates = ArrayList<Gate>(); private val funnels = ArrayList<Pit>(); private val buckets = ArrayList<Pit>(); private val grid: Array<IntArray>; private val gw = board.w + 3; private val gh = board.h + 4
    private class Pipe(val piece: Int, val left: ArrayDeque<Marble>, var wait: Float); private val pipes = ArrayList<Pipe>()
    private val onto = pieces.indices.filter { pieces[it].part.let { q -> q == Part.LOOP || q == Part.TURN || q == Part.SPIRAL } }.toIntArray()
    private val rung0 = HashMap<Long, Float>(); private var carry = 0f; private var quiet = 0f

    init {
        for ((i, p) in pieces.withIndex()) {
            val b = p.plan; val c = cs(p.tilt); val s = sn(p.tilt); val under = if (p.part.rail && p.part != Part.CHIMES) 0.13f else if (p.part == Part.CHIMES || p.part == Part.BAR || p.part == Part.TRAMP) 0.05f else 0f
            for (ch in b.chains) for (k in 0 until ch.xs.size - 1) {
                fun x(j: Int) = p.x + p.m * (ch.xs[j] * c - ch.ys[j] * s)
                fun y(j: Int) = p.y + ch.xs[j] * s + ch.ys[j] * c
                // toujours de gauche à droite pour l'œil : le dessus est du même côté
                val a = if (p.m > 0) k else k + 1; val e = if (p.m > 0) k + 1 else k; segs += Seg(x(a), y(a), x(e), y(e), ch.stuff, i, ch.note, under)
            }
            if (b.guides.isNotEmpty()) {
                if (p.part == Part.SPLIT) gates += Gate(i, p.x, p.y, 0, 0, false)
                else for (q in b.ports) gates += Gate(i, p.wx(q.x), p.wy(q.y), (q.dir * p.m).toInt(), 0, q.out)
            }
            when (p.part) {
                Part.FUNNEL -> funnels += Pit(i, p.x + Blueprints.FUNNEL_R, p.y)
                Part.BUCKET -> buckets += Pit(i, p.x, p.y)
                Part.SEESAW -> { val a = Blueprints.SAW_REST; val h = Blueprints.SAW; val cx = p.wx(h * cs(a)); val cy = p.wy(h * sn(a)); if (p.m > 0) rotors += Rotor(i, cx, cy, 0.5f, Blueprints.SAW_LOW, a, a, 14f, 3.5f, floatArrayOf(-h, 0f, h, 0f)) else rotors += Rotor(i, cx, cy, 0.5f, -a, -Blueprints.SAW_LOW, -a, 14f, 3.5f, floatArrayOf(-h, 0f, h, 0f)) }
                Part.MILL -> { val r = Blueprints.MILL_R; rotors += Rotor(i, p.x, p.y, 0.10f, -9e9f, 9e9f, 0.4f, 0f, 0.55f, floatArrayOf(0f, 0f, r, 0f, 0f, 0f, 0f, r, 0f, 0f, -r, 0f, 0f, 0f, 0f, -r)) }
                Part.DOMINO -> rows += Row(i, p.m, p.x, p.y)
                Part.GATE -> { val m = Marble(balls.size, balls.size % LOOKS); m.x = p.wx(GATE_X); m.y = p.wy(-GATE_X * SLOPE) + BR * 1.03f; m.mode = Marble.Mode.WAIT; m.piece = i; balls += m }
                else -> {}
            }
        }
        for ((i, p) in pieces.withIndex()) if (p.part == Part.START) { val l = ArrayDeque<Marble>(); repeat(Blueprints.COUNTS[p.dial]) { k -> val m = Marble(balls.size, balls.size % LOOKS); m.x = p.wx(START_X); m.y = p.wy(-START_X * SLOPE) + BR + 0.02f + k * (2f * BR + 0.005f); m.piece = i; balls += m; l += m }; pipes += Pipe(i, l, 0.25f + pipes.size * 0.35f) }
        // la table, et les deux joues du cadre
        segs += Seg(-2.4f, 0f, board.w + 2.4f, 0f, Stuff.TABLE, -1, -1, 0f); segs += Seg(-0.35f, board.h + 2f, -0.35f, 0f, Stuff.WOOD, -1, -1, 0f); segs += Seg(board.w + 0.35f, 0f, board.w + 0.35f, board.h + 2f, Stuff.WOOD, -1, -1, 0f)
        val cells = Array(gw * gh) { ArrayList<Int>(4) }
        for ((k, s) in segs.withIndex()) for (gx in (s.x0 + 1f).toInt().coerceIn(0, gw - 1)..(s.x1 + 1f).toInt().coerceIn(0, gw - 1)) for (gy in (s.y0 + 1f).toInt().coerceIn(0, gh - 1)..(s.y1 + 1f).toInt().coerceIn(0, gh - 1)) cells[gy * gw + gx] += k
        grid = Array(cells.size) { cells[it].toIntArray() }
        for (m in balls) { m.px = m.x; m.py = m.y; m.pz = m.z; m.q[0] = sn(m.id * 1.3f) * 0.6f; m.q[1] = sn(m.id * 2.1f + 1f) * 0.6f; m.turn(0.4f, 0.2f * m.id, 0.3f) }
    }

    /** Avance de [dt] secondes. Renvoie la part de pas entamée, pour lisser l'image. */
    fun advance(dt: Float): Float { carry += min(dt, 0.1f); while (carry >= DT) { carry -= DT; tick() }; return carry / DT }

    private fun emit(e: Ev, piece: Int, a: Int, force: Float, x: Float, y: Float, stuff: Stuff = Stuff.WOOD, ball: Int = 0) { if (events.size < 400) events += Event(e, piece, a, force, x, y, stuff, ball) }

    fun tick() {
        t += DT
        for (p in pipes) release(p)
        for (r in rotors) spin(r)
        if (raining) shower()
        for (r in rows) if (r.rise > 0f) stand(r) else fall(r)
        for (i in pieces.indices) if (pieces[i].part == Part.BELL) { swingV[i] += (-90f * swing[i] - 1.6f * swingV[i]) * DT; swing[i] += swingV[i] * DT }
        for (m in balls) { m.px = m.x; m.py = m.y; m.pz = m.z; m.air += DT; when (m.mode) { Marble.Mode.FREE -> free(m); Marble.Mode.GUIDE -> guide(m); Marble.Mode.FUNNEL -> swirl(m); Marble.Mode.BUCKET -> pile(m); else -> {} } }
        pairs()
        for (m in balls) if (m.moving) { bells(m); watch(m); m.far += hypot(m.x - m.px, m.y - m.py) }
        val alive = pipes.any { it.left.isNotEmpty() } || balls.any { it.moving } || rows.any { it.on && !it.ended }
        if (alive) quiet = 0f else quiet += DT; if (!over && !raining && quiet > 0.5f) { over = true; emit(Ev.DONE, -1, home, 0f, 0f, 0f) }
    }

    // ------------------------------------------------------------------ départ
    private fun release(p: Pipe) {
        val at = pieces[p.piece]
        for ((k, m) in p.left.withIndex()) { val y = at.wy(-START_X * SLOPE) + BR + 0.02f + k * (2f * BR + 0.005f); if (m.y > y) { m.vy -= G * DT; m.y = max(y, m.y + m.vy * DT); if (m.y == y) m.vy = 0f } }
        p.wait -= DT; if (p.wait > 0f) return; val m = p.left.firstOrNull() ?: return; if (m.vy != 0f) return
        p.left.removeFirst(); p.wait = 1.15f; m.mode = Marble.Mode.FREE; m.vx = at.m * 1.1f; m.vy = -at.m * m.vx * SLOPE; m.vy = -1.1f * SLOPE; m.roll = m.vx; m.air = 0f; m.born = t; reset(m); tour(m); emit(Ev.RELEASE, p.piece, p.left.size, 1f, m.x, m.y, ball = m.id)
    }
    private fun reset(m: Marble) { m.still = 0f; m.span = 0f; m.mx0 = m.x; m.mx1 = m.x; m.my0 = m.y; m.my1 = m.y }
    private fun tour(m: Marble) { m.tour = 0f; m.tx0 = m.x; m.tx1 = m.x; m.ty0 = m.y; m.ty1 = m.y }

    // ------------------------------------------------------------------ bille libre
    private fun free(m: Marble) {
        val v0x = m.vx; val v0y = m.vy; val was = m.air < 0.02f
        m.vy -= G * DT; val sp = hypot(m.vx, m.vy); val k = 1f - 0.006f * sp * DT; m.vx *= k; m.vy *= k; m.x += m.vx * DT; m.y += m.vy * DT
        if (m.hop) { if (m.rain) strewn(m) else hopping(m); return }
        if (m.fresh) m.vy = max(m.vy, -FALL)
        val gx = (m.x + 1f).toInt(); val gy = (m.y + 1f).toInt()
        if (gx in 0 until gw && gy in 0 until gh) for (k2 in grid[gy * gw + gx]) { val s = segs[k2]; if (m.x < s.x0 || m.x > s.x1 || m.y < s.y0 || m.y > s.y1) continue; touch(m, s, v0x, v0y, was) }
        if (m.rain && m.air == 0f && m.on == Stuff.TABLE && m.y < BR + 0.05f) { strew(m, 0.9f + 1.8f * rnd(), 0f); return }
        if (was && m.air > 0f && m.onPiece >= 0 && pieces[m.onPiece].let { it.part.rail || it.plan.guides.isNotEmpty() }) cling(m)
        for (r in rotors) if (abs(m.x - r.cx) < 1.9f && abs(m.y - r.cy) < 1.9f) paddle(m, r)
        if (m.y < BR - 0.05f) { m.y = BR; if (m.vy < 0f) m.vy = 0f }
        m.z *= 1f - 6f * DT; m.turn(0f, 0f, -m.roll / BR * DT)
        for (g in gates) if (enter(m, g)) return
        for (i in onto) if (alight(m, i)) return
        for (f in funnels) if (m.y < f.y + BR * 0.9f && m.y > f.y - 0.5f && abs(m.x - f.x) < 1.02f && m.vy < 1f && !(m.rain && crowded(m, f))) { drop(m, f); return }
        for (b in buckets) {
            val dx = m.x - b.x; val dy = m.y - b.y
            if (abs(dx) < Blueprints.BUCKET_W && dy < 0.8f && dy > -Blueprints.BUCKET_H && m.vy < 2f) { 
                if (m.rain && inBucket[b.piece] >= HEAP) { if (dy < 0.36f) { emit(Ev.ROLL_HIT, b.piece, 1, m.speed, m.x, m.y, Stuff.GLASS, m.id); strew(m, 2.1f + 0.7f * rnd(), 3.6f); return } }
                else { m.vx -= m.vx * 11f * DT; if (dy < (if (raining) max(-0.62f, heap(inBucket[b.piece]) + 0.28f) else -0.62f)) { land(m, b); return } }
            }
        }
        if (m.x < -1.5f || m.x > board.w + 1.5f || !(m.y > -2f)) { if (m.rain) m.out = true;  m.mode = Marble.Mode.REST; m.x = m.x.coerceIn(0f, board.w.toFloat()); m.y = BR; m.vx = 0f; m.vy = 0f }
    }
    /** Les rails sont creusés : en haut d'une descente, la bille lancée suit le creux au lieu de s'envoler. */
    private fun cling(m: Marble) {
        val gx = (m.x + 1f).toInt(); val gy = (m.y + 1f).toInt(); if (gx !in 0 until gw || gy !in 0 until gh) return; var best: Seg? = null; var bd = BR + 0.14f; var bx = 0f; var by = 0f
        for (k in grid[gy * gw + gx]) { val s = segs[k]; if (s.back <= 0f || s.stuff != Stuff.WOOD) continue; val ex = s.bx - s.ax; val ey = s.by - s.ay; val l2 = ex * ex + ey * ey; val f = (((m.x - s.ax) * ex + (m.y - s.ay) * ey) / l2).coerceIn(0f, 1f); val dx = m.x - s.ax - f * ex; val dy = m.y - s.ay - f * ey
            if (ex * dy - ey * dx <= 0f) continue; val d = hypot(dx, dy); if (d < bd && abs(dx * ex + dy * ey) / sqrt(l2) < 0.03f) { bd = d; best = s; bx = dx / d; by = dy / d } }
        if (best == null) return; m.x -= bx * (bd - BR); m.y -= by * (bd - BR); val sp = hypot(m.vx, m.vy); val vt = m.vx * by - m.vy * bx; val v = if (vt < 0f) -sp else sp; m.vx = v * by; m.vy = -v * bx; m.roll = v; m.air = 0f; m.nx = bx; m.ny = by
    }
    private fun touch(m: Marble, s: Seg, v0x: Float, v0y: Float, was: Boolean) {
        val ex = s.bx - s.ax; val ey = s.by - s.ay; val l2 = ex * ex + ey * ey; val f = (((m.x - s.ax) * ex + (m.y - s.ay) * ey) / l2).coerceIn(0f, 1f); val dx = m.x - s.ax - f * ex; val dy = m.y - s.ay - f * ey; val d2 = dx * dx + dy * dy
        // dessous d'un rail : il a une épaisseur
        val below = s.back > 0f && ex * dy - ey * dx < 0f; val r = if (below) BR + s.back else BR; if (d2 >= r * r || d2 < 1e-9f) return
        val d = sqrt(d2); val nx = dx / d; val ny = dy / d; m.x += nx * (r - d); m.y += ny * (r - d)
        if (s.stuff == Stuff.RUBBER && s.piece >= 0 && pieces[s.piece].part == Part.TRAMP && !below) {
            val vn = m.vx * nx + m.vy * ny; if (vn < 0f) { val up = min(9.5f, max(-vn * 0.96f, 6.2f)); m.vx += (up - vn) * nx; m.vy += (up - vn) * ny; swing[s.piece] = 1f; emit(Ev.TRAMP, s.piece, 0, up, m.x, m.y, Stuff.RUBBER, m.id); m.air = 0.05f }
            return
        }
        push(m, nx, ny, 0f, 0f, 0f, 1f, s.stuff, s.piece, s.note, v0x, v0y, was)
    }
    /** Choc ou appui : [wx], [wy] vitesse de la surface, [give] part de l'élan que la bille garde (1 : surface immobile). Renvoie l'élan échangé. */
    private fun push(m: Marble, nx: Float, ny: Float, wx: Float, wy: Float, load: Float, give: Float, stuff: Stuff, piece: Int, note: Int, v0x: Float, v0y: Float, was: Boolean): Float {
        val vn = (m.vx - wx) * nx + (m.vy - wy) * ny; if (vn >= 0f) { if (vn < 0.2f) { m.air = 0f; m.nx = nx; m.ny = ny }; return 0f }
        val tx = ny; val ty = -nx; var vt = (m.vx - wx) * tx + (m.vy - wy) * ty; val into = -(v0x * nx + v0y * ny); val sp = hypot(v0x, v0y)
        val ladder = piece >= 0 && pieces[piece].part == Part.CHIMES; var out = 0f; val rolling = load == 0f && (if (was) into < 0.34f * sp + 0.05f else stuff != Stuff.METAL && into < 0.30f * sp)
        // le long d'une courbe, la bille change de direction sans perdre d'élan
        if (rolling) { if (into > 0f) vt = (if (vt < 0f) -1f else 1f) * sqrt(vt * vt + into * into) }
        else if (-vn > 0.9f) out = -vn * (if (m.fresh) 0.12f else if (ladder) 0.10f else if (note >= 0) 0.55f else stuff.bounce)
        val jn = (out - vn) * give
        val slip = vt - m.roll; val grip = min(1f, 0.55f * jn / max(1e-6f, abs(slip) * 2f / 7f)); vt -= slip * 2f / 7f * grip; m.roll += slip * 5f / 7f * grip
        val drag = ((if (stuff == Stuff.TABLE) 0.10f else 0.008f) * G + 0.010f * vt * vt) * DT; vt = if (abs(vt) < drag) 0f else vt - drag * (if (vt < 0f) -1f else 1f)
        if (ladder && abs(vt) > 1.7f) { vt -= (vt - (if (vt < 0f) -1.7f else 1.7f)) * 16f * DT; m.roll = vt }
        val nv = vn + jn; m.vx = wx + nv * nx + vt * tx; m.vy = wy + nv * ny + vt * ty
        if (-vn > 0.7f && !rolling) { if (note >= 0) { ring(piece, note, -vn, m) } else emit(Ev.ROLL_HIT, piece, 0, -vn, m.x, m.y, stuff, m.id) } else if (note >= 0 && (m.onPiece != piece || m.on != stuff || lastNote[m.id % 64] != note)) ring(piece, note, max(1.5f, abs(vt)), m)
        m.fresh = false; m.air = 0f; m.nx = nx; m.ny = ny; m.on = stuff; m.onPiece = piece; lastNote[m.id % 64] = note
        return jn
    }
    private val lastNote = IntArray(64) { -1 }
    private fun ring(piece: Int, note: Int, force: Float, m: Marble) { val k = piece * 100000L + note * 1000L + m.id; if (t - (rung0[k] ?: -9f) < 0.16f) return; rung0[k] = t; if (note > 8) return; if (!m.rain) rung++; swing[piece] = 1f; emit(Ev.NOTE, piece, note, force, m.x, m.y, Stuff.METAL, m.id) }

    /** Une bille qui a sauté devant la machine : elle retombe sur la table. */
    private fun hopping(m: Marble) {
        m.z += m.vz * DT; if (m.z > 1.35f) { m.z = 1.35f; m.vz = 0f }; m.turn(m.vz / BR * DT * 0.3f, 0f, -m.vx / BR * DT)
        if (m.y < BR) { m.y = BR; if (m.vy < -0.8f) { emit(Ev.ROLL_HIT, -1, 0, -m.vy, m.x, m.y, Stuff.TABLE, m.id); m.vy = -m.vy * 0.3f } else m.vy = 0f; m.vx *= 1f - 1.5f * DT; m.air = 0f; m.on = Stuff.TABLE; m.onPiece = -1; if (m.vy == 0f) m.vx *= 1f - 2f * DT }
        val w = board.w + 0.1f; if (m.x < -0.1f) { m.x = -0.1f; m.vx = abs(m.vx) * 0.4f }; if (m.x > w) { m.x = w; m.vx = -abs(m.vx) * 0.4f }
    }

    // ------------------------------------------------------------------ balançoire et moulin
    private fun spin(r: Rotor) {
        r.w += (-r.pull * (r.a - r.rest) * 4f - r.drag * r.w) * DT; r.a += r.w * DT; r.hit -= DT
        if (r.a > r.hi) { r.a = r.hi; stop(r) }; if (r.a < r.lo) { r.a = r.lo; stop(r) }
    }
    private fun stop(r: Rotor) { if (abs(r.w) > 0.9f && r.hit <= 0f) { r.hit = 0.15f; emit(Ev.CLICK, r.piece, 0, abs(r.w), r.cx, r.cy) }; r.w = if (abs(r.w) > 1.2f) -r.w * 0.2f else 0f }
    private fun paddle(m: Marble, r: Rotor) {
        val c = cs(r.a); val s = sn(r.a); val saw = pieces[r.piece].part == Part.SEESAW
        for (k in r.seg.indices step 4) {
            val ax = r.cx + r.seg[k] * c - r.seg[k + 1] * s; val ay = r.cy + r.seg[k] * s + r.seg[k + 1] * c; val bx = r.cx + r.seg[k + 2] * c - r.seg[k + 3] * s; val by = r.cy + r.seg[k + 2] * s + r.seg[k + 3] * c
            val ex = bx - ax; val ey = by - ay; val f = (((m.x - ax) * ex + (m.y - ay) * ey) / (ex * ex + ey * ey)).coerceIn(0f, 1f); val qx = ax + f * ex; val qy = ay + f * ey; val dx = m.x - qx; val dy = m.y - qy; val d2 = dx * dx + dy * dy; val rr = if (saw) BR else BR + 0.04f; if (d2 >= rr * rr || d2 < 1e-9f) continue
            val d = sqrt(d2); val nx = dx / d; val ny = dy / d; m.x += nx * (rr - d); m.y += ny * (rr - d); val rx = qx - r.cx; val ry = qy - r.cy; val wx = -r.w * ry; val wy = r.w * rx; val arm = rx * ny - ry * nx
            val lock = (arm > 0f && r.a <= r.lo) || (arm < 0f && r.a >= r.hi); val inv = if (lock) 0f else arm * arm / r.inertia; val give = 1f / (1f + inv)
            val v0 = hypot(m.vx, m.vy); val j = push(m, nx, ny, wx, wy, if (saw) 0f else 1f, give, Stuff.WOOD, r.piece, -1, m.vx - wx, m.vy + G * DT - wy, saw && m.air < 0.03f); if (!lock) r.w -= arm * j / r.inertia
            if (!saw && r.hit <= 0f && v0 > 1f) { r.hit = 0.12f; emit(Ev.CLICK, r.piece, 1, v0, m.x, m.y, ball = m.id) }
        }
    }

    // ------------------------------------------------------------------ chemins guidés
    private fun enter(m: Marble, g: Gate): Boolean {
        val dx = m.x - g.x; val dy = m.y - g.y - BR; if (abs(dx) > 0.6f || abs(dy) > 0.6f) return false; val p = pieces[g.piece]
        if (g.dir == 0) { if (abs(dx) > 0.5f || dy > 0.05f - BR || dy < -0.5f || m.vy > 0f) return false; m.way = flap[g.piece]; flap[g.piece] = 1 - flap[g.piece]; emit(Ev.SPLIT, g.piece, m.way, 1f, m.x, m.y, ball = m.id); start(m, g.piece, 0f, max(1f, -m.vy)); return true }
        val a = dx * g.dir; val v = m.vx * g.dir; val r = p.plan.guides[0]
        if (!g.end) { if (a < -0.03f || a > 0.32f || dy < -0.22f || dy > 0.45f || v < -0.4f || (v < 0.05f && m.air < 0.05f)) return false; m.way = 0; if (m.rain && full(m, g.piece, max(0f, a))) { bounceOut(m, g.piece); return true }; start(m, g.piece, max(0f, a), max(0.5f, m.vx * r.t[0] * p.m + m.vy * r.t[1])); return true }
        // à contresens, par la sortie : la bille remonte autant que son élan le permet
        if (p.part == Part.LIFT || a > 0.03f || a < -0.32f || dy < -0.22f || dy > 0.45f || v > -0.3f) return false
        m.way = 0; val k = r.n * 3 - 3; start(m, g.piece, r.length, min(-0.3f, m.vx * r.t[k] * p.m + m.vy * r.t[k + 1])); return true
    }
    /** La place est prise : pendant la pluie, la bille de trop rebondit hors de la machine au lieu de se poser dans une autre. */
    private fun bounceOut(m: Marble, piece: Int) { emit(Ev.ROLL_HIT, piece, 1, m.speed, m.x, m.y, Stuff.GLASS, m.id); strew(m, 2.1f + 0.7f * rnd(), 3.2f) }
    private fun full(m: Marble, piece: Int, s: Float): Boolean { for (o in balls) if (o !== m && o.mode == Marble.Mode.GUIDE && o.piece == piece && o.way == m.way && abs(o.s - s) < 1.7f * BR) return true; return false }
    /** Une bille qui tombe du ciel sur un virage ou un looping se pose dans la gouttière, au lieu de passer au travers. */
    private fun alight(m: Marble, i: Int): Boolean {
        val p = pieces[i]; val b = p.plan; if (m.x < p.x - 5f || m.x > p.x + 5f || m.y < p.y - 5f || m.y > p.y + 5f) return false; val r = b.guides[0]; var best = -1; var bd = 0.20f * 0.20f
        for (k in 1 until r.n - 1) { val j = k * 3; if (r.up[j + 1] < 0.6f || abs(r.c[j + 2] - m.z) > 0.38f) continue; val dx = m.x - p.wx(r.c[j]); val dy = m.y - p.wy(r.c[j + 1]); val d = dx * dx + dy * dy; if (d < bd) { bd = d; best = k } }
        if (best < 2 || best > r.n - 3) return false; val j = best * 3; val ux = r.up[j] * p.m; val uy = r.up[j + 1]; val h = (m.x - p.wx(r.c[j])) * ux + (m.y - p.wy(r.c[j + 1])) * uy; val vn = m.vx * ux + m.vy * uy; if (vn >= -0.05f || h > 0.03f) return false; m.way = 0; if (m.rain && full(m, i, best * r.step)) { bounceOut(m, i); return true }
        val v = m.vx * r.t[j] * p.m + m.vy * r.t[j + 1]; if (-vn > 0.7f) emit(Ev.ROLL_HIT, i, 0, -vn, m.x, m.y, Stuff.WOOD, m.id); m.way = 0; start(m, i, best * r.step, v); if (b.ring != null && m.s > (b.ring[0] + b.ring[1]) / 2f) m.passed = true; return true
    }
    private fun start(m: Marble, piece: Int, s: Float, v: Float) { m.mode = Marble.Mode.GUIDE; m.piece = piece; m.s = s; m.sv = v; m.loose = false; m.passed = false; m.blend = 1f; val r = pieces[piece].plan.guides[m.way]; m.rho = m.x - pieces[piece].wx(r.at(r.c, s, 0)); m.phi = m.y - pieces[piece].wy(r.at(r.c, s, 1)); m.spin = m.z - r.at(r.c, s, 2); emit(Ev.GUIDE_IN, piece, 0, abs(v), m.x, m.y, if (pieces[piece].part == Part.TUBE) Stuff.GLASS else Stuff.WOOD, m.id); follow(m) }
    private fun guide(m: Marble) {
        val p = pieces[m.piece]; val b = p.plan; val r = b.guides[m.way]; val ring = b.ring
        if (m.loose && ring != null) { tumble(m, p, r, ring); return }
        val ty = r.at(r.t, m.s, 1); m.sv += -G * ty * 5f / 7f * DT; val drag = (0.008f * G + 0.009f * m.sv * m.sv + (if (p.part == Part.TUBE) 0.10f * m.sv * m.sv else 0f)) * DT; m.sv = if (abs(m.sv) < drag) 0f else m.sv - drag * (if (m.sv < 0f) -1f else 1f)
        b.climb?.let { c ->
            if (m.s >= c[1]) m.sv = max(m.sv, 0.7f) else if (m.s < c[0]) m.sv = max(m.sv, 0.4f)
            else if (m.passed) m.sv = CLIMB
            else { // la bille attend que la pale passe sous elle
                val k = (r.at(r.c, m.s, 1) - BR - 0.03f - SCREW_Y) / PITCH - t * CLIMB / PITCH; val f = k - kotlin.math.floor(k); m.sv = 0f; if (f < 0.03f && ahead(m) > 0.7f) { m.passed = true; m.sv = CLIMB }
            }
        }
        m.s += m.sv * DT
        if (ring != null && m.s > ring[0] && m.s < ring[1]) {
            // trop lente en haut : le rail ne la porte plus, elle tombe
            val uy = r.at(r.up, m.s, 1); val hold = m.sv * m.sv / ring[4] + G * uy * 0.45f; if (uy < 0f && hold < 0f) { m.loose = true; m.vx = m.sv * r.at(r.t, m.s, 0) * p.m; m.vy = m.sv * r.at(r.t, m.s, 1); follow(m, true); return }
            if (!m.passed && m.s > (ring[0] + ring[1]) / 2f) { m.passed = true; emit(Ev.LOOP_OK, m.piece, 0, m.sv, m.x, m.y, ball = m.id) }
        }
        if (m.s >= r.length && m.sv > 0f) { leave(m, p, r, r.length); return }
        if (m.s <= 0f && m.sv < 0f) { if (p.part == Part.SPLIT || p.part == Part.LIFT) { m.s = 0f; m.sv = 0.2f } else { leave(m, p, r, 0f); return } }
        m.s = m.s.coerceIn(0f, r.length); follow(m); m.air = 0f; m.on = if (p.part == Part.TUBE) Stuff.GLASS else Stuff.WOOD; m.onPiece = m.piece
    }
    private fun ahead(m: Marble): Float { var g = 9f; for (o in balls) if (o !== m && o.mode == Marble.Mode.GUIDE && o.piece == m.piece && o.s > m.s) g = min(g, o.s - m.s); return g }
    /** Met la bille à sa place sur le chemin, et la fait tourner. */
    private fun follow(m: Marble, keep: Boolean = false) {
        val p = pieces[m.piece]; val r = p.plan.guides[m.way]; val ox = m.x; val oy = m.y; val oz = m.z; var x = p.wx(r.at(r.c, m.s, 0)); var y = p.wy(r.at(r.c, m.s, 1)); var z = r.at(r.c, m.s, 2)
        if (m.blend > 0f) { val k = ez(m.blend); if (abs(m.rho) < 0.8f && abs(m.phi) < 0.8f) { y += m.phi * k; z += m.spin * k; if (p.part == Part.SPLIT) x += m.rho * k }; m.blend -= DT * 7f }
        m.x = x; m.y = y; m.z = z; val tx = r.at(r.t, m.s, 0) * p.m; val ty = r.at(r.t, m.s, 1); val tz = r.at(r.t, m.s, 2); val ux = r.at(r.up, m.s, 0) * p.m; val uy = r.at(r.up, m.s, 1); val uz = r.at(r.up, m.s, 2)
        if (!keep) { m.vx = tx * m.sv; m.vy = ty * m.sv; m.vz = tz * m.sv }; m.nx = ux; m.ny = uy; val w = m.sv / BR * DT; m.turn((uy * tz - uz * ty) * w, (uz * tx - ux * tz) * w, (ux * ty - uy * tx) * w)
        if (ox == m.x && oy == m.y && oz == m.z) return
    }
    private fun leave(m: Marble, p: Piece, r: Rail3, s: Float) { m.s = s; follow(m); m.mode = Marble.Mode.FREE; m.vx = r.at(r.t, s, 0) * p.m * m.sv; m.vy = r.at(r.t, s, 1) * m.sv; m.vz = 0f; m.roll = if (m.vx < 0f) -abs(m.sv) else abs(m.sv); if (p.part == Part.TUBE) m.roll = m.vx; m.air = 0f; m.onPiece = m.piece; m.piece = -1; m.still = 0f }
    /** Dans le looping, décollée : chute libre jusqu'à retrouver le rail. */
    private fun tumble(m: Marble, p: Piece, r: Rail3, ring: FloatArray) {
        m.vy -= G * DT; m.x += m.vx * DT; m.y += m.vy * DT; val cx = p.wx(ring[2]); val cy = p.wy(ring[3]); val dx = (m.x - cx) * p.m; val dy = m.y - cy; val d = hypot(dx, dy); var a = at2(dx, -dy); if (a < 0f) a += 2f * PIF
        val f = a / (2f * PIF); val to = r.at(r.c, mixf(ring[0], ring[1], f), 2); m.z += (to - m.z) * min(1f, 10f * DT); m.turn(0f, 0f, -m.roll / BR * DT)
        if (d >= ring[4]) { val s = mixf(ring[0], ring[1], f); val v = (m.vx * p.m * r.at(r.t, s, 0) + m.vy * r.at(r.t, s, 1)); if (-(m.vx * p.m * dx + m.vy * dy) / d < 0f) { emit(Ev.ROLL_HIT, m.piece, 0, hypot(m.vx, m.vy), m.x, m.y, Stuff.WOOD, m.id); m.s = s; m.sv = v * 0.9f; m.loose = false; m.blend = 0f; follow(m) } }
    }

    // ------------------------------------------------------------------ entonnoir et seau
    private fun drop(m: Marble, f: Pit) {
        val dx = m.x - f.x; m.mode = Marble.Mode.FUNNEL; m.piece = f.piece; m.rho = abs(dx).coerceIn(0.25f, FUN_IN); m.phi = if (dx < 0f) PIF else 0f; val v = hypot(m.vx, m.vy).coerceIn(2.4f, 5.2f)
        m.spin = (if (m.vx < 0f || (m.vx == 0f && dx > 0f)) -1f else 1f) * (if (dx < 0f) 1f else -1f) * v * m.rho; m.sv = m.vx; m.s = m.y - bowl(m.rho); m.blend = 1f; emit(Ev.FUNNEL_IN, f.piece, 0, v, m.x, m.y, Stuff.METAL, m.id)
    }
    /** Hauteur du centre de la bille dans l'entonnoir, au rayon [rho], par rapport au bord. */
    private fun bowl(rho: Float): Float { val k = (rho / FUN_IN).coerceIn(0f, 1f); return -1.75f * (1f - k) * (1f - k * 0.45f) + 0.10f }
    private fun swirl(m: Marble) {
        val f = pieces[m.piece]; val cx = f.x + Blueprints.FUNNEL_R; val w = m.spin / (m.rho * m.rho); m.phi += w.coerceIn(-26f, 26f) * DT; m.spin *= 1f - 0.55f * DT; m.rho -= (0.24f + 0.16f / max(0.2f, m.rho)) * DT; if (m.blend > 0f) { m.blend -= DT * 3.5f }
        val k = ez(m.blend); val ox = m.x; val oy = m.y; val oz = m.z; val gx = cx + m.rho * cs(m.phi); val gy = f.y + bowl(m.rho); val gz = m.rho * sn(m.phi); m.x = gx; m.y = gy + (m.s - f.y) * k; m.z = gz
        m.vx = (m.x - ox) / DT; m.vy = (m.y - oy) / DT; m.vz = (m.z - oz) / DT; m.nx = -cs(m.phi) * 0.7f; m.ny = 0.7f; m.turn(m.vz / BR * DT * 0.8f, 0f, -m.vx / BR * DT * 0.8f); m.air = 0f; m.on = Stuff.METAL; m.onPiece = m.piece
        if (m.rho < 0.10f) { m.mode = Marble.Mode.FREE; m.x = cx; m.y = f.y - 1.75f; m.z = 0f; m.vx = 0f; m.vz = 0f; m.vy = -2.4f; m.roll = 0f; m.air = 1f; emit(Ev.FUNNEL_OUT, m.piece, 0, 2.4f, m.x, m.y, Stuff.METAL, m.id); m.piece = -1; reset(m) }
    }
    private fun land(m: Marble, b: Pit) { m.mode = Marble.Mode.BUCKET; m.piece = b.piece; m.slot = inBucket[b.piece]++; if (!m.rain) home++; m.vz = 0f; emit(Ev.BUCKET, b.piece, m.slot, m.speed, m.x, m.y, Stuff.METAL, m.id) }
    /** Dans le seau : la bille rejoint sa place dans le tas. */
    private fun pile(m: Marble) {
        val b = pieces[m.piece]; val k = m.slot; val lay = k / 5; val a = (k % 5) * 2f * PIF / 5f + lay * 0.6f; val r = if (k % 5 == 4 && lay > 0) 0f else 0.36f - lay * 0.02f; val tx = b.x + r * cs(a); val tz = r * sn(a); val ty = b.y - Blueprints.BUCKET_H + 0.12f + BR + min(lay, 3) * 0.38f
        if (raining) { heaped(m, b); return }
        val f = min(1f, 9f * DT); m.vy -= G * DT; m.y += m.vy * DT; if (m.y < ty) { m.y = ty; if (m.vy < -1.2f) { emit(Ev.ROLL_HIT, m.piece, 1, -m.vy, m.x, m.y, Stuff.GLASS, m.id); m.vy = -m.vy * 0.28f } else m.vy = 0f }
        val ox = m.x; m.x += (tx - m.x) * f; m.z += (tz - m.z) * f; m.turn(0f, 0f, -(m.x - ox) / BR); m.vx = 0f
    }

    // ------------------------------------------------------------------ dominos, cloches, billes entre elles
    private fun fall(r: Row) {
        val n = Blueprints.DOMINOS; val h = Blueprints.DOM_H; if (!r.on) { for (m in balls) if (m.moving && !m.hop && !m.fresh) { val d = (m.x - r.bx(0)) * r.m; if (d > -0.12f && d < 0.3f && m.vx * r.m > 0f && abs(m.y - r.by(0) - BR) < 0.35f) { tip(r); break } }; return }
        for (i in 0 until n) {
            if (r.w[i] == 0f && r.a[i] == 0f) continue
            r.w[i] += (1.5f * G / h * sn(r.a[i]) - 0.4f * r.w[i]) * DT; r.a[i] += r.w[i] * DT
        }
        for (i in n - 1 downTo 0) {
            val top = if (i == n - 1) 1.32f else { val b = r.a[i + 1]; b + StrictMath.asin(((Blueprints.DOM_GAP * cs(b) - Blueprints.DOM_T) / h).toDouble()).toFloat() }
            if (r.a[i] >= top) {
                if (i < n - 1 && !r.struck[i]) { r.struck[i] = true; r.w[i + 1] = max(r.w[i + 1], r.w[i] * 0.72f + 0.35f); r.a[i + 1] += 0.001f; emit(Ev.DOMINO, r.piece, i, r.w[i], r.bx(i + 1), r.by(i) + h * 0.8f) }
                if (i == n - 1 && !r.ended && r.w[i] > 0f) { r.ended = true; emit(Ev.DOMINO_END, r.piece, i, r.w[i], r.bx(i) + r.m * h, r.by(i)); finish(r) }
                r.a[i] = top; r.w[i] = if (i < n - 1) min(r.w[i], r.w[i + 1]) else 0f; if (i == n - 1 && r.a[i] >= top) r.w[i] = 1e-4f
            }
        }
    }
    private fun tip(r: Row) { r.on = true; r.a[0] = 0.02f; r.w[0] = 1.6f; emit(Ev.DOMINO, r.piece, 0, 1f, r.bx(0), r.by(0) + 0.6f) }
    /** Le dernier domino est tombé : il réveille ce qui est juste après. */
    private fun finish(r: Row) {
        val ex = r.x + r.m * 4f; val ey = r.y - 1f
        for (o in rows) if (!o.on && o.m == r.m && hypot(o.x - ex, o.y - ey) < 1.1f) tip(o)
        for (m in balls) if (m.mode == Marble.Mode.WAIT && (m.x - ex) * r.m > -0.3f && hypot(m.x - ex, m.y - ey) < 1.7f) wake(m, r.m * 1.4f)
        for ((i, p) in pieces.withIndex()) if (p.part == Part.BELL && hypot(p.x - ex, p.y - ey - 0.5f) < 1.1f) strike(i, p, 2.5f, 0)
    }
    private fun wake(m: Marble, v: Float) { m.mode = Marble.Mode.FREE; m.vx = v; m.vy = 0f; m.roll = v; m.air = 0f; m.born = t; val p = m.piece; m.piece = -1; reset(m); tour(m); emit(Ev.WAKE, p, 0, abs(v), m.x, m.y, ball = m.id) }
    private fun bells(m: Marble) { if (m.hop) return; for ((i, p) in pieces.withIndex()) if (p.part == Part.BELL && abs(m.x - p.x) < 0.5f && abs(m.y - p.y) < 0.9f && hypot(m.x - p.x, (m.y - p.y) * 0.62f) < 0.53f) strike(i, p, max(1f, m.speed), m.id, if (m.vx < 0f) -1f else 1f) }
    private fun strike(i: Int, p: Piece, force: Float, ball: Int, way: Float = 1f) { val k = i * 1000L + ball + 7_000_000_000L; val fresh = t - (rung0[k] ?: -9f) > 0.6f; rung0[k] = t; if (!fresh) return; if (!raining) rung++; swingV[i] = way * min(7f, 2f + force); emit(Ev.NOTE, i, p.dial, force, p.x, p.y, Stuff.METAL, ball) }

    private fun pairs() {
        for (i in balls.indices) { val a = balls[i]; if (a.out || (a.hop && !raining) || (!a.moving && a.mode != Marble.Mode.WAIT && a.mode != Marble.Mode.REST && !(raining && a.mode == Marble.Mode.BUCKET))) continue
            for (j in i + 1 until balls.size) { val b = balls[j]; if (b.out || (b.hop && !raining) || (!b.moving && b.mode != Marble.Mode.WAIT && b.mode != Marble.Mode.REST && !(raining && b.mode == Marble.Mode.BUCKET)) || (!a.moving && !b.moving)) continue
                val dx = b.x - a.x; if (abs(dx) > 2f * BR) continue; val dy = b.y - a.y; if (abs(dy) > 2f * BR) continue; val dz = b.z - a.z; val d2 = dx * dx + dy * dy + dz * dz; if (d2 >= 4f * BR * BR || d2 < 1e-9f) continue
                if (a.mode == Marble.Mode.WAIT) { wake(a, if (dx > 0) -0.2f else 0.2f) }; if (b.mode == Marble.Mode.WAIT) wake(b, if (dx > 0) 0.2f else -0.2f)
                // une bille posée ne se réveille que si on la pousse vraiment
                if (a.speed + b.speed > 0.15f) { if (a.mode == Marble.Mode.REST) { a.mode = Marble.Mode.FREE; reset(a) }; if (b.mode == Marble.Mode.REST) { b.mode = Marble.Mode.FREE; reset(b) } }
                if (a.mode == Marble.Mode.FUNNEL && b.mode == Marble.Mode.FUNNEL) { if (raining && a.piece == b.piece) jostle(a, b, 2f * BR - sqrt(d2)); continue }; if (!raining && (a.mode == Marble.Mode.FUNNEL || b.mode == Marble.Mode.FUNNEL)) continue
                val d = sqrt(d2); val nx = dx / d; val ny = dy / d; val nz = dz / d; val deep = 2f * BR - d; val ka = ease(a, nx, ny, nz); val kb = ease(b, nx, ny, nz); val sum = ka + kb; if (sum < 1e-4f) continue
                shift(a, nx, ny, nz, -deep * ka / sum); shift(b, nx, ny, nz, deep * kb / sum)
                val v = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny + (b.vz - a.vz) * nz; if (v >= 0f) continue
                val jn = -(1f + (if (v < -0.5f) 0.72f else 0f)) * v / sum; kick(a, nx, ny, nz, -jn); kick(b, nx, ny, nz, jn); if (v < -0.5f) emit(Ev.ROLL_HIT, -1, 2, -v, (a.x + b.x) / 2f, (a.y + b.y) / 2f, Stuff.GLASS, a.id)
            }
        }
    }
    /** Combien une bille cède dans une direction : une bille guidée ne bouge que le long de son chemin. */
    private fun ease(m: Marble, nx: Float, ny: Float, nz: Float): Float { if (m.mode == Marble.Mode.FUNNEL || m.mode == Marble.Mode.BUCKET) return 0f; if (m.mode != Marble.Mode.GUIDE) return 1f; if (m.loose) return 1f; val c = along(m, nx, ny, nz); return c * c }
    private fun along(m: Marble, nx: Float, ny: Float, nz: Float): Float { val p = pieces[m.piece]; val r = p.plan.guides[m.way]; return r.at(r.t, m.s, 0) * p.m * nx + r.at(r.t, m.s, 1) * ny + r.at(r.t, m.s, 2) * nz }
    private fun shift(m: Marble, nx: Float, ny: Float, nz: Float, d: Float) { if (m.mode == Marble.Mode.GUIDE && !m.loose) { val c = along(m, nx, ny, nz); if (abs(c) > 0.05f) m.s = (m.s + d / c * c * c).coerceIn(0f, pieces[m.piece].plan.guides[m.way].length) } else if (m.mode != Marble.Mode.FUNNEL && m.mode != Marble.Mode.BUCKET) { m.x += nx * d; m.y += ny * d; if (m.hop && m.rain) m.z += nz * d } }
    private fun kick(m: Marble, nx: Float, ny: Float, nz: Float, j: Float) { if (m.mode == Marble.Mode.GUIDE && !m.loose) { val c = along(m, nx, ny, nz); m.sv += j * c; if (pieces[m.piece].part == Part.LIFT && m.sv < 0f) m.sv = 0f } else if (m.mode != Marble.Mode.FUNNEL && m.mode != Marble.Mode.BUCKET) { m.fresh = false; m.vx += nx * j; m.vy += ny * j; if (m.hop && m.rain) m.vz += nz * j } }

    // ------------------------------------------------------------------ jamais coincée
    private fun watch(m: Marble) {
        if (m.rain && (m.hop || m.fresh)) return
        if (m.mode == Marble.Mode.FUNNEL || (m.mode == Marble.Mode.GUIDE && pieces[m.piece].part == Part.LIFT)) { reset(m); if (m.mode == Marble.Mode.GUIDE) tour(m); return }
        val slow = hypot(m.vx, m.vy) < 0.10f; if (slow) m.still += DT else m.still = max(0f, m.still - 2f * DT)
        val floor = m.y < BR + 0.03f && (m.hop || m.mode == Marble.Mode.FREE)
        if (floor && m.still > 0.35f) { m.mode = Marble.Mode.REST; m.vx = 0f; m.vy = 0f; m.vz = 0f; return }
        // sur un tour plus long : elle saute sur place entre un trampoline et une rampe
        m.tour += DT; m.tx0 = min(m.tx0, m.x); m.tx1 = max(m.tx1, m.x); m.ty0 = min(m.ty0, m.y); m.ty1 = max(m.ty1, m.y)
        m.span += DT; m.mx0 = min(m.mx0, m.x); m.mx1 = max(m.mx1, m.x); m.my0 = min(m.my0, m.y); m.my1 = max(m.my1, m.y); val wide = m.mx1 - m.mx0
        val stuck = m.still > 1.1f || (m.span > 5f && wide < 1.1f && m.my1 - m.my0 < 2.6f) || (m.span > 11f && wide < 2.6f) || (m.tour > 20f && m.tx1 - m.tx0 < 5f && m.ty1 - m.ty0 < 5f)
        if (m.tour > 20f && !stuck) tour(m)
        if (m.span > 11f || (m.span > 5f && wide >= 2.6f)) { if (!stuck) reset(m) }
        if (stuck && !floor && !m.hop) { emit(Ev.HOP, m.onPiece, 0, 1f, m.x, m.y, ball = m.id); m.mode = Marble.Mode.FREE; m.piece = -1; m.loose = false; m.hop = true; m.vx *= 0.2f; m.vy = 2.6f; m.vz = 3.2f; reset(m); tour(m) } else if (stuck && floor) { m.vx *= 0.98f }
    }

    // ------------------------------------------------------------------ la pluie de billes, une fois la course gagnée
    /**
     * Des billes tombent du ciel sur tout ce qui est à découvert, surtout en haut, et courent dans la machine. Elles ne comptent
     * pas : ni [home] ni [rung] ne changent. Les dominos se relèvent d'abord ; au bout de [RAIN_MAX] secondes, tout est fini.
     */
    var raining = false; private set; var rained = false; private set
    /** Temps depuis la première goutte (négatif : on se prépare). */
    var rainT = 0f; private set
    /** Hauteur d'où elles tombent : au-dessus de ce qu'on voit. */
    var sky = board.h + 2.5f
    private class Spot(val x: Float, val y: Float, val w: Float) { var last = -9f }
    private var spots = emptyList<Spot>(); private var fadeAt = 0f; private var left = 0; private var every = 0.1f; private var due = 0f; private var seed = 20261
    private fun rnd(): Float { seed = seed * 1103515245 + 12345; return ((seed ushr 16) and 0x7FFF) / 32768f }

    /** [stay] : à la fin, celles qui courent encore finissent leur chemin (l'écran de fin est devant) au lieu de disparaître. */
    fun pour(n: Int, stay: Boolean = false) {
        if (raining) return; raining = true; fadeAt = if (stay) 20f else RAIN_MAX - 0.5f; rainT = -LEAD; left = n; every = POUR / n; due = 0f; spots = open()
        for (r in rows) if (r.on) { r.a.copyInto(r.low); r.rise = 1f }
    }
    /** Les endroits où une bille peut tomber droit sur un rail ou dans un entonnoir, sans rien traverser. */
    private fun open(): List<Spot> {
        val o = ArrayList<FloatArray>()
        for ((i, p) in pieces.withIndex()) {
            if (p.part == Part.FUNNEL) { for (k in -1..1) { val x = p.x + Blueprints.FUNNEL_R + k * 0.6f; if (clear(x, p.y, i)) o += floatArrayOf(x, p.y) }; continue }
            if (!p.part.rail) continue; val r = p.plan.line ?: continue; val x0 = min(p.wx(r.p[0]), p.wx(r.p[r.n * 3 - 3])) + 0.3f; val x1 = max(p.wx(r.p[0]), p.wx(r.p[r.n * 3 - 3])) - 0.3f; var was = -9f
            for (k in 0 until r.n) { val x = p.wx(r.p[k * 3]); val y = p.wy(r.p[k * 3 + 1]); if (x < x0 || x > x1 || abs(x - was) < 0.2f || !clear(x, y, i)) continue; was = x; o += floatArrayOf(x, y) }
        }
        if (o.isEmpty()) for ((i, p) in pieces.withIndex()) if (p.part == Part.BUCKET && clear(p.x, p.y, i)) o += floatArrayOf(p.x, p.y)
        val lo = o.minOfOrNull { it[1] } ?: 0f; val hi = o.maxOfOrNull { it[1] } ?: 1f
        return o.map { val k = (it[1] - lo) / max(0.5f, hi - lo); Spot(it[0], it[1], 0.12f + k * k) }
    }
    private fun clear(x: Float, y: Float, own: Int): Boolean {
        for ((i, p) in pieces.withIndex()) { if (i == own && p.part != Part.START) continue; val b = p.plan.body; for (k in b.indices step 3) if (p.wy(b[k + 1]) > y + 0.2f && abs(p.wx(b[k]) - x) < b[k + 2] + BR + 0.06f) return false }
        return true
    }
    private fun shower() {
        rainT += DT
        if (!rained && rainT >= 0f && left > 0) { due -= DT; if (due <= 0f && drip()) { left--; due = every * (0.6f + 0.8f * rnd()) }; if (rainT > POUR + 1f) left = 0 }
        val late = rainT > fadeAt; var busy = false
        for (m in balls) { if (!m.rain || m.out) continue; val gone = m.hop && m.on == Stuff.TABLE; if (m.moving && !gone) busy = true; if (late && m.moving && !gone) m.fade = max(m.fade, 0.001f); if (m.fade > 0f) { m.fade += DT / 0.4f; if (m.fade >= 1f) { m.fade = 1f; m.out = true; m.mode = Marble.Mode.REST } } }
        if (!rained && (rainT > 0.5f && left == 0 && !busy || rainT >= RAIN_MAX)) { left = 0; rained = true; for (m in balls) if (m.fade > 0f) { m.out = true; m.mode = Marble.Mode.REST } }
    }
    /** Une goutte, si une place est libre dans la colonne. */
    private fun drip(): Boolean {
        var sum = 0f; for (s in spots) if (rainT - s.last > 0.24f) sum += s.w; if (sum <= 0f) { if (spots.isEmpty()) left = 1; return spots.isEmpty() }
        var k = rnd() * sum; val s = spots.firstOrNull { if (rainT - it.last > 0.24f) { k -= it.w; k <= 0f } else false } ?: return false
        for (o in spots) if (abs(o.x - s.x) < 0.56f) o.last = rainT
        val m = Marble(balls.size, (balls.size * 5 + (rnd() * 3f).toInt()) % ALL_LOOKS); m.rain = true; m.fresh = true; m.mode = Marble.Mode.FREE; m.x = s.x; m.y = max(sky, s.y + 1.5f); m.vy = -5f; m.air = 1f; m.born = t; m.px = m.x; m.py = m.y; m.turn(rnd() * 3f, rnd() * 3f, rnd() * 3f); reset(m); tour(m); balls += m; return true
    }
    private fun stand(r: Row) { r.rise -= DT / 0.6f; if (r.rise > 0f) { val k = ez(r.rise); for (i in r.a.indices) r.a[i] = r.low[i] * k; return }; r.rise = 0f; r.a.fill(0f); r.w.fill(0f); r.struck.fill(false); r.on = false; r.ended = false }
    /** Elle quitte la machine par devant, et roule sur l'établi. */
    private fun strew(m: Marble, out: Float, up: Float) { m.mode = Marble.Mode.FREE; m.piece = -1; m.loose = false; m.fresh = false; m.hop = true; m.vx = m.vx * 0.5f + (rnd() - 0.5f) * 1.6f; if (up > 0f) m.vy = up; m.vz = out }
    private fun strewn(m: Marble) {
        m.z += m.vz * DT; if (m.z < 1.15f && m.vz < 0.9f) m.vz = 0.9f
        if (m.y < BR) { m.y = BR; if (m.vy < -0.8f) { emit(Ev.ROLL_HIT, -1, 0, -m.vy, m.x, m.y, Stuff.TABLE, m.id); m.vy = -m.vy * 0.3f } else m.vy = 0f; m.air = 0f; m.on = Stuff.TABLE; m.onPiece = -1 }
        if (m.air < 0.02f) { val v = hypot(m.vx, m.vz); val k = max(0f, 1f - 2.4f * DT / max(v, 1e-4f)); m.vx *= k; m.vz *= k; if (v < 0.03f && m.vy == 0f && m.z >= 1.15f) { m.mode = Marble.Mode.REST; m.vx = 0f; m.vz = 0f } }
        m.turn(m.vz / BR * DT, 0f, -m.vx / BR * DT); if (m.z > 6.8f) m.fade = max(m.fade, 0.001f)
    }
    /** Hauteur (depuis le bord) de la place [k] d'un seau bien rempli : trois étages de cinq, en quinconce. */
    private fun heap(k: Int) = -Blueprints.BUCKET_H + 0.12f + BR + (k / 5) * 0.41f
    private fun heaped(m: Marble, b: Piece) {
        val a = (m.slot % 5) * 2f * PIF / 5f + (m.slot / 5) * PIF / 5f; val r = 0.42f; val tx = b.x + r * cs(a); val tz = r * sn(a); val ty = b.y + heap(min(m.slot, HEAP - 1)); val f = min(1f, 14f * DT)
        m.vy -= G * DT; m.y += m.vy * DT; if (m.y < ty) { m.y = ty; if (m.vy < -1.2f) { emit(Ev.ROLL_HIT, m.piece, 1, -m.vy, m.x, m.y, Stuff.GLASS, m.id); m.vy = -m.vy * 0.28f } else m.vy = 0f }
        val ox = m.x; m.x += (tx - m.x) * f; m.z += (tz - m.z) * f; m.turn(0f, 0f, -(m.x - ox) / BR); m.vx = 0f
    }
    private fun crowded(m: Marble, f: Pit) = balls.any { it.mode == Marble.Mode.FUNNEL && it.piece == f.piece && (it.x - m.x) * (it.x - m.x) + (it.y - m.y) * (it.y - m.y) + it.z * it.z < 4f * BR * BR }
    /** Deux billes qui se gênent dans l'entonnoir : celle du dehors attend, et tourne dans le même sens que l'autre. */
    private fun jostle(a: Marble, b: Marble, deep: Float) { val o = if (a.rho >= b.rho) a else b; val i = if (o === a) b else a; if (o.spin * i.spin < 0f) o.spin = -o.spin; o.rho = min(FUN_IN, o.rho + deep * 0.6f); o.phi -= (if (o.spin < 0f) -1f else 1f) * deep * 0.5f / max(0.3f, o.rho) }

    companion object {
        /** La pluie : temps pour se préparer, temps où il pleut, temps en tout ; places d'un seau ; vitesse de chute ; sortes de billes. */
        const val LEAD = 0.8f; const val POUR = 4.6f; const val RAIN_MAX = 9.2f; const val HEAP = 15; const val FALL = 9f; const val ALL_LOOKS = 14
        const val DT = 1f / 240f; const val G = 15f; const val LOOKS = 8; const val GATE_X = 0.5f; const val START_X = -1.15f; const val CLIMB = 1.8f; const val PITCH = 0.9f
        /** Pied de la vis, dans le repère de la pièce. */
        const val SCREW_Y = -0.30f; private const val FUN_IN = 0.92f
    }
}
