package com.goodbrainrot.app.ui.marble

import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// « La machine à billes » — le metteur en scène : ce que l'enfant tient, la course en cours, et la caméra.
//
// Tout se passe sur le fil de rendu ([update]) ; l'écran envoie des demandes par [post] et lit les nouvelles dans [news].
// ===========================================================================
internal enum class News { PICK, SNAP, DROP, GONE, TURN, DIAL, SELECT, UNSELECT, CHANGED, STARTED, OVER, SIM }
/** Une machine à enregistrer, et le nom sous lequel elle a été ouverte. */
internal class Saved(val key: String, val code: String)
internal class Told(val what: News, val a: Int = 0, val part: Part? = null, val e: Event? = null)

internal class MarbleStage {
    enum class Mode { SHOW, BUILD, RUN }
    private val asks = ConcurrentLinkedQueue<() -> Unit>(); val news = ConcurrentLinkedQueue<Told>()
    fun post(f: () -> Unit) { asks.add(f) }

    val frame = Frame(); @Volatile var mode = Mode.SHOW; private set
    var board = Board(); private set; var sim: MarbleSim? = null; private set
    /** Taille de l'écran, et bords cachés par les boutons (en fraction). */
    @Volatile var w = 1f; @Volatile var h = 1f; @Volatile var padL = 0f; @Volatile var padT = 0f; @Volatile var padR = 0f; @Volatile var padB = 0f
    /** Aimants larges et pièces qui se retournent seules, pour les petits. */
    @Volatile var helpful = false; @Volatile var closer = 1f
    /** Où sont les boutons de la pièce choisie (en pixels), et ce qu'elle est. */
    @Volatile var chosenX = 0f; private set; @Volatile var chosenY = 0f; private set; @Volatile var chosenPart: Part? = null; private set
    /** Ce qu'il faut enregistrer : la machine ouverte sous ce nom, une fois changée. */
    @Volatile var saved: Saved? = null; private set; @Volatile var canUndo = false; private set; @Volatile var canRedo = false; private set; @Volatile var wide = false; private set; @Volatile var follow = -1; private set
    @Volatile var holding = false; private set
    /** Silhouettes à remplir (défis). */
    @Volatile var hints: List<Piece> = emptyList(); private var hintK = 0f

    private var held: Piece? = null; private var spot: Board.Spot? = null; private var from: Piece? = null; private var hx = 0f; private var hy = 0f; private var sx = 0f; private var sy = 0f; private var out = false; private var chosen: Piece? = null; private var stampSaved = -1; private var name = ""
    private var t = 0f; private var runT = 0f; private var frac = 0f; private var orbit = 0f
    // caméra : ce qu'on vise, à quelle distance, et les ressorts qui l'y mènent
    private var cx = 7f; private var cy = 9f; private var span = 1f; private val eye = floatArrayOf(7f, 10f, 26f); private val at = floatArrayOf(7f, 9f, 0f); private var fov = 32f; private var dirX = 1f; private var dirY = 0f; private var cut = true; private var lost = 0f; private var fadeIn = 1f
    private val kick = HashMap<Int, FloatArray>(); private val flapA = HashMap<Int, Float>()
    private class Bit(var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float, val rgb: Int, val kind: Float, val size: Float, val life: Float) { var age = 0f; var a = 0f }
    private val bits = ArrayList<Bit>(); private var seed = 7

    // ------------------------------------------------------------------ demandes de l'écran
    fun open(b: Board, m: Mode, ghosts: List<Piece> = emptyList(), key: String = "") { board = b; board.forget(); hints = ghosts; hintK = 0f; sim = null; mode = m; dry(); held = null; chosen = null; chosenPart = null; from = null; bits.clear(); kick.clear(); flapA.clear(); follow = -1; wide = false; cut = true; fadeIn = 1f; cx = b.w / 2f; cy = b.h / 2f; span = 1f; if (m == Mode.BUILD && closer > 1f) { span = closer; val s = b.pieces.firstOrNull { it.part == Part.START }; cx = (s?.x ?: 3f) + 2f; cy = (s?.y ?: 12f) - 1f }; stampSaved = b.stamp; saved = null; name = key; holding = false; canUndo = false; canRedo = false; fitIt = m == Mode.BUILD && closer <= 1f; if (m == Mode.SHOW) { sim = MarbleSim(b); runT = 0f } }

    /** Point du panneau sous un pixel (dans le plan des billes). */
    fun aim(px: Float, py: Float): FloatArray {
        val e = eye; val fx = at[0] - e[0]; val fy = at[1] - e[1]; val fz = at[2] - e[2]; val l = sqrt(fx * fx + fy * fy + fz * fz); val f = floatArrayOf(fx / l, fy / l, fz / l); val r = floatArrayOf(-f[2], 0f, f[0]).let { val q = hypot(it[0], it[2]); floatArrayOf(it[0] / q, 0f, it[2] / q) }; val u = floatArrayOf(r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0])
        val th = half(); val nx = ((px / w) * 2f - 1f + frame.shiftX * -2f) * th * w / h; val ny = (1f - (py / h) * 2f - frame.shiftY * 2f) * th; val d = FloatArray(3) { f[it] + r[it] * nx + u[it] * ny }; val k = if (abs(d[2]) < 1e-4f) 0f else -e[2] / d[2]; return floatArrayOf(e[0] + d[0] * k, e[1] + d[1] * k)
    }
    /** Où un point du panneau tombe à l'écran, en pixels. */
    fun project(x: Float, y: Float, z: Float = 0f): FloatArray {
        val e = eye; val fx = at[0] - e[0]; val fy = at[1] - e[1]; val fz = at[2] - e[2]; val l = sqrt(fx * fx + fy * fy + fz * fz); val f = floatArrayOf(fx / l, fy / l, fz / l); val q = hypot(f[0], f[2]); val r = floatArrayOf(-f[2] / q, 0f, f[0] / q); val u = floatArrayOf(r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0])
        val dx = x - e[0]; val dy = y - e[1]; val dz = z - e[2]; val d = max(0.1f, dx * f[0] + dy * f[1] + dz * f[2]); val th = half(); val nx = (dx * r[0] + dz * r[2]) / d / (th * w / h) + frame.shiftX * 2f; val ny = (dx * u[0] + dy * u[1] + dz * u[2]) / d / th + frame.shiftY * 2f; return floatArrayOf((nx + 1f) / 2f * w, (1f - ny) / 2f * h)
    }
    private fun half() = tan(fov * 0.5f * PIF / 180f)

    fun under(px: Float, py: Float): Piece? { val a = aim(px, py); var best: Piece? = null; var d = 0.42f; for (p in board.pieces) { val b = p.plan.body; for (i in b.indices step 3) { val e = hypot(p.wx(b[i]) - a[0], p.wy(b[i + 1]) - a[1]) - b[i + 2]; if (e < d) { d = e; best = p } } }; return best }
    /** Une pièce sort de la boîte. */
    fun take(p: Part, dial: Int, px: Float, py: Float) { if (mode != Mode.BUILD) return; unselect(); grab(Piece(p, 0, 0, if (p.turns == 2 && lastTurn[p] == 1) 1 else 0, dial), null, px, py) }
    private val lastTurn = HashMap<Part, Int>()
    /** On soulève une pièce posée. Faux : rien à prendre là. */
    fun lift(px: Float, py: Float): Boolean { if (mode != Mode.BUILD) return false; val p = under(px, py) ?: return false; if (p.fixed) return false; unselect(); board.remember(); board.remove(p); grab(p, p, px, py); return true }
    private fun grab(p: Piece, was: Piece?, px: Float, py: Float) { held = p; from = was; holding = true; out = false; val a = aim(px, py); if (was != null) { gx = was.x - a[0]; gy = was.y - a[1]; sx = was.x; sy = was.y } else { val b = p.plan; gx = -p.m * (b.x0 + b.x1) / 2f; gy = -(b.y0 + b.y1) / 2f; sx = a[0] + gx; sy = a[1] + gy }; spot = null; lifted = if (was != null) 0f else 1f; news.add(Told(News.PICK, part = p.part)); drag(px, py, false) }
    private var gx = 0f; private var gy = 0f; private var lifted = 0f
    /** Le doigt bouge ; [bin] : il est au-dessus de la boîte. La pièce flotte un peu au-dessus du doigt pour rester visible. */
    fun drag(px: Float, py: Float, bin: Boolean) {
        val p = held ?: return; val a = aim(px, py); hx = a[0] + gx; hy = a[1] + gy + 0.9f * lifted / max(1f, span * 0.8f); out = bin; if (bin) { spot = null; return }
        val s = board.settle(p, hx, hy, if (helpful) 2.3f else 1.25f, helpful); val old = spot; spot = s
        if (s != null && s.joined && (old == null || !old.piece.same(s.piece))) { news.add(Told(News.SNAP, part = p.part)); for (i in s.joints.indices step 2) puff(s.joints[i], s.joints[i + 1] + 0.1f) }
        edge(px, py)
    }
    private var pushX = 0f; private var pushY = 0f
    /** Près du bord, le panneau défile tout seul. */
    private fun edge(px: Float, py: Float) { val x = px / w; val y = py / h; val m = 0.09f; pushX = if (x < padL + m) -1f else if (x > 1f - padR - m) 1f else 0f; pushY = if (y < padT + m) 1f else if (y > 1f - padB - m * 0.6f) -1f else 0f }
    fun drop() {
        val p = held ?: return; held = null; holding = false; pushX = 0f; pushY = 0f; val s = spot
        if (s == null) { if (from != null) { board.touch(); news.add(Told(News.GONE, part = p.part)); news.add(Told(News.CHANGED)) } else news.add(Told(News.GONE, part = p.part)); from = null; return }
        if (from == null) board.remember(); board.add(s.piece); if (p.part.turns == 2) lastTurn[p.part] = s.piece.turn; news.add(Told(News.DROP, if (s.joined) 1 else 0, p.part)); news.add(Told(News.CHANGED)); kick[board.pieces.size - 1] = floatArrayOf(0f, 0f); if (s.joined) for (i in s.joints.indices step 2) puff(s.joints[i], s.joints[i + 1] + 0.1f, 9); from = null; if (!helpful || p.part.dials > 1) select(s.piece, false)
    }
    /** Le geste est annulé : la pièce retourne d'où elle vient. */
    fun cancel() { val p = held ?: return; held = null; holding = false; pushX = 0f; pushY = 0f; from?.let { board.add(it) }; from = null; news.add(Told(News.GONE, 1, p.part)) }
    /** Une pièce simplement touchée dans la boîte se pose toute seule au bout de la machine. */
    fun auto(p: Part, dial: Int) { if (mode != Mode.BUILD) return; val s = board.follow(Piece(p, 0, 0, lastTurn[p] ?: 0, dial), cx, cy) ?: return; unselect(); board.remember(); board.add(s.piece); news.add(Told(News.DROP, if (s.joined) 1 else 0, p)); news.add(Told(News.CHANGED)); for (i in s.joints.indices step 2) puff(s.joints[i], s.joints[i + 1] + 0.1f, 9); see(s.piece); select(s.piece, false) }
    private fun see(p: Piece) { val b = p.plan; val x = p.wx((b.x0 + b.x1) / 2f); val y = p.wy((b.y0 + b.y1) / 2f); val q = project(x, y); if (q[0] < w * (padL + 0.12f) || q[0] > w * (0.88f - padR) || q[1] < h * (padT + 0.1f) || q[1] > h * (0.9f - padB)) { cx = x; cy = y } }

    fun tap(px: Float, py: Float) {
        if (raining) { if ((sim?.rainT ?: 0f) > 0.2f) skip = true; return }
        if (mode == Mode.RUN) { val a = sim ?: return; var best = -1; var d = 70f * h / 1000f; for (m in a.balls) { val q = project(m.x, m.y, m.z); val e = hypot(q[0] - px, q[1] - py); if (e < d && m.mode != Marble.Mode.HELD) { d = e; best = m.id } }; if (best >= 0) { follow = best; wide = false; lost = 0f }; return }
        if (mode != Mode.BUILD) return; val p = under(px, py); if (p == null) { unselect(); return }
        if (p.fixed) { unselect(); news.add(Told(News.SELECT, 0, p.part)); return }
        if (p === chosen) { turn(); return }; if (helpful && p.part.turns > 1) { select(p, false); turn() } else select(p, true)
    }
    private fun select(p: Piece, tell: Boolean) { chosen = p; chosenPart = p.part; if (tell) news.add(Told(News.SELECT, p.dial, p.part)) }
    fun unselect() { if (chosen != null) news.add(Told(News.UNSELECT)); chosen = null; chosenPart = null }
    /** Retourne la pièce choisie, sur place si c'est libre, sinon juste à côté. */
    fun turn() { val p = chosen ?: return; if (p.part.turns < 2) return; change(p, p.copy(turn = (p.turn + 1) % p.part.turns), News.TURN) }
    fun dial() { val p = chosen ?: return; if (p.part.dials < 2) return; val n = if (p.dial >= p.part.dials) 0 else (p.dial + 1) % p.part.dials; change(p, p.copy(dial = n), News.DIAL) }
    private fun change(p: Piece, q: Piece, what: News) {
        // une pièce qui se retourne reste où on la voyait : son milieu ne bouge pas
        val b = p.plan; val mid = (b.x0 + b.x1) / 2f; val nx = if (what == News.TURN && p.part != Part.TRAMP) p.x + p.m * mid - q.m * mid else p.x; board.remember(); board.remove(p)
        val exact = q.copy(x8 = Math.round(nx * 2f) * 4, y8 = q.y8); val s = if (what == News.DIAL && board.free(q)) Board.Spot(q, board.joints(q)) else board.settle(q, nx, q.y, if (helpful) 1.2f else 0.8f, false) ?: Board.Spot(if (board.free(exact)) exact else p, FloatArray(0))
        board.add(s.piece); if (what == News.TURN && p.part.turns == 2) lastTurn[p.part] = s.piece.turn; chosen = s.piece; news.add(Told(what, s.piece.dial, p.part)); news.add(Told(News.CHANGED)); for (i in s.joints.indices step 2) puff(s.joints[i], s.joints[i + 1] + 0.1f)
    }
    fun bin() { val p = chosen ?: return; board.remember(); board.remove(p); val b = p.plan; for (k in 0 until 8) spark(p.wx(mixf(b.x0, b.x1, rnd())), p.wy(mixf(b.y0, b.y1, rnd())), 0.3f, 0xF6E3BF, 0f); chosen = null; chosenPart = null; news.add(Told(News.GONE, part = p.part)); news.add(Told(News.CHANGED)) }
    fun undo(back: Boolean) { if (mode != Mode.BUILD) return; unselect(); if (if (back) board.undo() else board.redo()) news.add(Told(News.CHANGED)) }
    fun pan(dx: Float, dy: Float) { if (mode == Mode.RUN) { wide = true; return }; val a = aim(w / 2, h / 2); val b = aim(w / 2 + dx, h / 2 + dy); cx -= b[0] - a[0]; cy -= b[1] - a[1]; clampView() }
    fun zoom(k: Float) { if (mode == Mode.BUILD) { span = (span * k).coerceIn(1f, 3.2f); clampView() } }
    private fun clampView() { val mx = board.w / 2f * (1f - 1f / span) + 0.8f; val my = board.h / 2f * (1f - 1f / span) + 0.8f; cx = cx.coerceIn(board.w / 2f - mx, board.w / 2f + mx); cy = cy.coerceIn(board.h / 2f - my, board.h / 2f + my) }

    fun start() { if (mode != Mode.BUILD) return; cancel(); unselect(); sim = MarbleSim(board); mode = Mode.RUN; runT = 0f; follow = -1; lost = 0f; wide = false; kick.clear(); told = false; dry(); news.add(Told(News.STARTED)) }
    fun stop() { if (mode != Mode.RUN) return; sim = null; mode = Mode.BUILD; kick.clear(); bits.clear(); dry(); clampView() }
    /** La pluie de billes : elle tombe, elle est finie, un doigt veut passer à la suite. [tier] : la qualité de l'image (0..3). */
    @Volatile var raining = false; private set; @Volatile var rained = false; private set; @Volatile var skip = false; private set; @Volatile var tier = 2
    private fun dry() { raining = false; rained = false; skip = false }
    fun rain(stay: Boolean) { val s = sim ?: return; if (mode != Mode.RUN || raining) return; s.pour(DROPS[tier.coerceIn(0, 3)], stay); raining = true; wide = true; lost = 0f }
    private var told = false
    fun view(all: Boolean) { wide = all; lost = 0f }
    fun next() { val s = sim ?: return; val l = s.balls.filter { it.moving }.ifEmpty { s.balls.filter { it.mode != Marble.Mode.HELD } }; if (l.isEmpty()) return; val i = l.indexOfFirst { it.id > follow }; follow = l[if (i < 0) 0 else i].id; wide = false; lost = 0f }

    // ------------------------------------------------------------------ une image
    fun update(dt: Float) {
        while (true) (asks.poll() ?: break)(); t += dt; fadeIn = max(0f, fadeIn - dt * 2.2f); hintK = min(1f, hintK + dt)
        val s = sim; if (s != null) { runT += dt; if (raining) { s.sky = max(board.h * 0.5f, aim(w / 2f, 0f)[1]) + 0.6f; rained = s.rained }; frac = s.advance(dt); for (e in s.events) { react(e); if (mode == Mode.RUN) news.add(Told(News.SIM, e = e)) }; s.events.clear(); if (s.over && !told && mode == Mode.RUN && runT > 0.5f) { told = true; news.add(Told(News.OVER, s.home)) }; if (mode == Mode.SHOW && s.over && s.t > 4f) { sim = MarbleSim(board); follow = -1 } }
        for ((k, v) in kick) { v[1] += (-260f * v[0] - 13f * v[1]) * dt; v[0] += v[1] * dt; if (k < 0) continue }
        var i = 0; while (i < bits.size) { val b = bits[i]; b.age += dt; if (b.age < 0f) { i++; continue }; if (b.age > b.life) { bits[i] = bits[bits.size - 1]; bits.removeAt(bits.size - 1); continue }; if (b.kind == 2f) { b.vy -= 5.5f * dt; b.vx *= 1f - 1.6f * dt; b.vy *= 1f - 1.4f * dt; b.a += dt * 5f } else if (b.kind != 1f) { b.vx *= 1f - 2.5f * dt; b.vy *= 1f - 2.5f * dt }; b.x += b.vx * dt; b.y += b.vy * dt; b.z += b.vz * dt; i++ }
        if (held != null) { if (pushX != 0f || pushY != 0f) { cx += pushX * dt * 3f; cy += pushY * dt * 3f; clampView() }; val g = spot?.piece; val tx = g?.x ?: hx; val ty = g?.y ?: hy; val f = 1f - exp(-dt * 22f); sx += (tx - sx) * f; sy += (ty - sy) * f }
        camera(dt, s); if (board.stamp != stampSaved && held == null) { stampSaved = board.stamp; saved = Saved(name, board.encode()) }; canUndo = board.canUndo; canRedo = board.canRedo
        chosen?.let { p -> val b = p.plan; val q = project(p.wx((b.x0 + b.x1) / 2f), p.wy(b.y0) - 0.15f); val q2 = project(p.wx((b.x0 + b.x1) / 2f), p.wy(b.y1) + 0.2f); chosenX = q[0]; chosenY = if (q[1] > h * (1f - padB) - h * 0.13f) -q2[1] else q[1] }
        fill(s)
    }

    private fun react(e: Event) {
        when (e.ev) {
            Ev.NOTE -> { val p = sim!!.pieces[e.piece]; val c = Looks.NOTE[e.a.coerceIn(0, 7)]; if (p.part != Part.BELL) hit(e.piece * 16 + slotOf(p, e), 1.4f); for (k in 0 until 5) spark(e.x, e.y + 0.1f, 0.2f, c, 3f); bits += Bit(e.x, e.y + 0.25f, 0.1f, 0f, 0.5f, 0f, c, 0f, 0.38f, 0.4f) }
            Ev.TRAMP -> hit(e.piece * 16, 2.6f)
            Ev.BUCKET -> { for (k in 0 until 9) spark(e.x, e.y + 0.4f, 0.3f, 0xFFE6A8, 3f) }
            Ev.WAKE, Ev.LOOP_OK -> for (k in 0 until 7) spark(e.x, e.y, 0.3f, 0xFFE6A8, 3f)
            Ev.ROLL_HIT -> if (e.force > 5f && e.stuff != Stuff.GLASS) for (k in 0 until 4) bits += Bit(e.x, e.y - BR, 0.1f, (rnd() - 0.5f) * 1.6f, 0.4f * rnd(), rnd() * 0.5f, 0xE8D9BE, 0f, 0.16f + 0.1f * rnd(), 0.5f)
            else -> {}
        }
    }
    private fun slotOf(p: Piece, e: Event): Int = if (p.part == Part.CHIMES) (abs(e.x - p.x) / 0.6f).toInt().coerceIn(0, 4) else 0
    private fun hit(k: Int, v: Float) { val a = kick.getOrPut(k) { FloatArray(2) }; a[1] = -v }
    private fun rnd(): Float { seed = seed * 1103515245 + 12345; return ((seed ushr 16) and 0x7FFF) / 32767f }
    private fun spark(x: Float, y: Float, z: Float, rgb: Int, kind: Float) { if (bits.size > 260) return; val a = rnd() * 2f * PIF; val v = 0.7f + 1.4f * rnd(); bits += Bit(x, y, z, sn(a) * v, cs(a) * v + 0.4f, 0.4f * rnd(), rgb, kind, 0.10f + 0.10f * rnd(), 0.45f + 0.35f * rnd()) }
    private fun puff(x: Float, y: Float, n: Int = 5) { bits += Bit(x, y, 0.45f, 0f, 0f, 0f, 0xFFE9B0, 1f, 0.55f, 0.35f); for (k in 0 until n) spark(x, y, 0.4f, 0xFFE9B0, 3f) }
    /** La fête : des papiers de couleur tombent devant la machine. */
    fun party() { val s = sim; val b = s?.pieces?.firstOrNull { it.part == Part.BUCKET }; val x = b?.x ?: at[0]; val y = (b?.y ?: at[1]) + 0.12f; for (k in 0 until 90) {
        // en gerbe, tout de suite ouverte : chaque papier part d'un point déjà avancé sur sa route, et pas tous à la fois
        val a = (rnd() - 0.5f) * 2.3f; val v = 3.2f + 6.2f * rnd(); val go = 0.10f + 0.95f * rnd(); bits += Bit(x + sn(a) * go + (rnd() - 0.5f) * 0.6f, y + cs(a) * go, 0.4f + 0.4f * rnd(), sn(a) * v, cs(a) * v, 0.6f + 1.5f * rnd(), Looks.NOTE[k % 8], 2f, 0.045f + 0.035f * rnd(), 2.2f + rnd()).also { it.age = -0.32f * k / 90f; it.a = 6f * rnd() } }
    }

    // ------------------------------------------------------------------ caméra
    /** Distance pour voir [ww] sur [hh] unités dans la partie libre de l'écran. */
    private fun fit(ww: Float, hh: Float): Float { val asp = w / h; val th = half(); val fw = max(0.25f, 1f - padL - padR); val fh = max(0.25f, 1f - padT - padB); return max(hh / (2f * th * fh), ww / (2f * th * asp * fw)) }
    /** L'écran a changé de taille : on recadre. */
    fun refit() { cut = true; if (mode == Mode.BUILD && closer <= 1f) fitIt = true }
    private var fitIt = false; private val box = FloatArray(4); private var boxOf = -1; private var boxBoard: Board? = null
    /** Place occupée par la machine : x0, y0, x1, y1. */
    private fun extent(): FloatArray {
        if (boxOf == board.stamp && boxBoard === board) return box; boxOf = board.stamp; boxBoard = board; var x0 = 99f; var y0 = 99f; var x1 = -99f; var y1 = -99f
        for (p in board.pieces + hints) { val b = p.plan; x0 = min(x0, min(p.wx(b.x0), p.wx(b.x1))); x1 = max(x1, max(p.wx(b.x0), p.wx(b.x1))); y0 = min(y0, p.wy(b.y0)); y1 = max(y1, p.wy(b.y1)) }
        if (x0 > x1) { x0 = 0f; y0 = 0f; x1 = board.w.toFloat(); y1 = board.h.toFloat() }; box[0] = x0; box[1] = y0; box[2] = x1; box[3] = y1; return box
    }
    private fun camera(dt: Float, s: MarbleSim?) {
        val ex: Float; val ey: Float; val ezz: Float; val lx: Float; val ly: Float; val lz: Float; var kE = 7f; var kL = 9f; val portrait = h > w; val f0: Float; val b = if (mode == Mode.RUN && s != null) target(s, dt) else null
        frame.shiftX = 0f; frame.shiftY = 0f
        if (mode == Mode.RUN && !wide && b != null && runT > 0.15f) {
            // tout contre la bille, un peu en arrière, à hauteur de jouet
            f0 = if (portrait) 46f else 36f; val sp = hypot(b.vx, b.vy); if (sp > 0.6f && !b.hop) { val k = 1f - exp(-dt * (if (b.mode == Marble.Mode.GUIDE || b.mode == Marble.Mode.FUNNEL) 1.4f else 3.2f)); dirX += (b.vx / sp - dirX) * k; dirY += (b.vy / sp - dirY) * k }
            val x = mixf(b.px, b.x, frac); val y = mixf(b.py, b.y, frac); val z = mixf(b.pz, b.z, frac); val far = (if (portrait) 3.3f else 2.9f) + 0.13f * min(10f, sp) + (if (b.mode == Marble.Mode.GUIDE && b.piece >= 0 && s!!.pieces[b.piece].part == Part.LOOP) 1.1f else 0f) + (if (b.mode == Marble.Mode.FUNNEL) 0.6f else 0f)
            ex = x - dirX * 1.6f; ey = y + 0.85f - dirY * 1.0f; ezz = z * 0.4f + far; lx = x + dirX * (0.35f + 0.05f * sp); ly = y + dirY * 0.35f - 0.05f; lz = z * 0.6f; kE = 4.2f; kL = 11f
        } else {
            f0 = 32f; val show = mode == Mode.SHOW; val q = extent(); fov = f0; val all = fit(board.w + 1.5f, board.h + 1.4f); val tight = fit(max(6f, q[2] - q[0] + 0.9f), max(5f, q[3] - q[1] + 1.9f))
            if (fitIt) { fitIt = false; span = (all / min(all, fit(max(8f, q[2] - q[0] + 2.6f), max(7f, q[3] - q[1] + 2.4f)))).coerceIn(1f, 2.4f); cx = (q[0] + q[2]) / 2f; cy = (q[1] + q[3]) / 2f; clampView() }
            val d = if (mode == Mode.BUILD) all / span else if (raining) tight * 1.07f else tight; val sway = if (show) sn(t * 0.13f) * 0.16f else if (raining && s != null) sn(max(0f, s.rainT) * 0.5f) * 0.10f else 0f; val x = if (mode == Mode.BUILD) cx else (q[0] + q[2]) / 2f; val y = if (mode == Mode.BUILD) cy else (q[1] + q[3]) / 2f + 0.15f
            val d2 = d; frame.shiftX = (padL - padR) / 2f; frame.shiftY = (padB - padT) / 2f; ex = x + d2 * (sway - 0.045f); ey = y + d2 * 0.17f; ezz = d2 * 0.97f; lx = x; ly = y; lz = 0f; if (mode == Mode.RUN) { kE = 2.6f; kL = 3.2f }
        }
        val a = if (cut) 1f else 1f - exp(-dt * kE); val c = if (cut) 1f else 1f - exp(-dt * kL); cut = false
        eye[0] += (ex - eye[0]) * a; eye[1] += (max(0.5f, ey) - eye[1]) * a; eye[2] += (ezz - eye[2]) * a; at[0] += (lx - at[0]) * c; at[1] += (ly - at[1]) * c; at[2] += (lz - at[2]) * c; fov += (f0 - fov) * a
    }
    private fun target(s: MarbleSim, dt: Float): Marble? {
        var b = s.balls.getOrNull(follow); if (b == null || b.mode == Marble.Mode.HELD) b = null
        if (b == null) { b = s.balls.firstOrNull { it.moving }; if (b != null) { follow = b.id; lost = 0f; dirX = if (b.vx < 0) -1f else 1f; dirY = 0f } }
        if (b != null && !b.moving) { lost += dt; if (lost > 0.9f) { val n = s.balls.filter { it.moving }.minByOrNull { hypot(it.x - b!!.x, it.y - b!!.y) }; if (n != null) { follow = n.id; lost = 0f; b = n } } }; return b
    }

    // ------------------------------------------------------------------ ce qu'on voit
    private fun mat(m: FloatArray, x: Float, y: Float, z: Float, ang: Float, mir: Float, k: Float = 1f) { val c = cs(ang) * k; val s = sn(ang) * k; m.fill(0f); m[0] = mir * c; m[1] = s; m[4] = -mir * s; m[5] = c; m[10] = k; m[12] = x; m[13] = y; m[14] = z; m[15] = 1f }
    private fun fill(s: MarbleSim?) {
        val f = frame; f.ni = 0; f.nb = 0; f.nf = 0; f.many = raining; f.bw = board.w; f.bh = board.h; f.fade = ez(fadeIn); for (k in 0..2) { f.eye[k] = eye[k]; f.look[k] = at[k] }; f.fov = fov; val run = mode == Mode.RUN && !wide && follow >= 0
        val d = sqrt((eye[0] - at[0]).let { it * it } + (eye[1] - at[1]).let { it * it } + (eye[2] - at[2]).let { it * it }); f.focus = d
        // de loin, tout le panneau est net et le mur s'adoucit à peine ; de près, seule la bille et ce qui l'entoure le sont
        val close = 1f - ez((d - 5f) / 9f); f.free = mixf(3.0f, 0.75f, close); f.blur = mixf(0.05f, 0.26f, close); val ht = d * half(); f.shR = max(6.5f, max(ht, ht * min(1.3f, w / h)) * 1.25f + 1.5f).coerceAtMost(13.5f); f.shAt[0] = at[0]; f.shAt[1] = at[1]; f.shAt[2] = 0f
        val pulse = 0.5f + 0.5f * sn(t * 4.2f); val list = s?.pieces ?: board.pieces
        for ((i, p) in list.withIndex()) { val g = if (p === chosen) 0.55f + 0.25f * pulse else 0f; piece(p, i, s, p.x, p.y, 0f, g, 0xFFE2A0, 1f, 1f) }
        held?.let { p -> val q = spot?.piece ?: p; val joined = spot?.joined == true; val k = if (out) 0.7f else 1f; piece(q, -1, null, sx, sy, if (spot == null) 0.5f else 0.12f, if (joined) 0.75f else 0.35f, if (joined) 0xFFE08A else 0xFFF4DC, 1f, k); magnets(p, pulse) }
        if (mode == Mode.BUILD) for (h0 in hints) if (board.pieces.none { it.same(h0) }) piece(h0, -1, null, h0.x, h0.y, 0f, 0.35f + 0.25f * pulse, 0xFFF0C8, 0.30f * ez(hintK) + 0.12f * pulse, 1f)
        if (s != null) for (m in s.balls) { if (m.out) continue; val b = f.ball(); b.r = BR * (1f - ez(m.fade)); b.x = mixf(m.px, m.x, frac); b.y = mixf(m.py, m.y, frac); b.z = mixf(m.pz, m.z, frac); m.q.copyInto(b.q); b.look = m.look }
        else { var n = 0; for (p in board.pieces) if (p.part == Part.GATE) { still(f, p.wx(MarbleSim.GATE_X), p.wy(-MarbleSim.GATE_X * SLOPE) + BR, n++) }; for (p in board.pieces) if (p.part == Part.START) repeat(Blueprints.COUNTS[p.dial]) { k -> still(f, p.wx(MarbleSim.START_X), p.wy(-MarbleSim.START_X * SLOPE) + BR + 0.02f + k * (2f * BR + 0.005f), n++) } }
        // la poussière dans le soleil
        for (k in 0 until 26) { val u = k * 0.618034f % 1f; val v = k * 0.754877f % 1f; val x = u * board.w + sn(t * 0.21f + k) * 0.5f; val y = ((v * board.h + t * 0.10f + k) % board.h); val z = 0.6f + 1.8f * ((k * 0.37f) % 1f)
            val far = ((kotlin.math.sqrt((x - f.eye[0]) * (x - f.eye[0]) + (y - f.eye[1]) * (y - f.eye[1]) + (z - f.eye[2]) * (z - f.eye[2])) - 3f) / 3f).coerceIn(0f, 1f); if (far > 0f) f.spark(x, y, z, 0.03f, 0xFFF1CF, 0.35f * far * (0.5f + 0.5f * sn(t * 0.7f + k * 2f)), 0f) }  // (trop près de l'œil, un grain ferait une grosse tache)
        for (b in bits) { if (b.age < 0f) continue; val q = b.age / b.life; val al = when (b.kind) { 1f -> (1f - q) * 0.9f; 2f -> min(1f, (1f - q) * 4f); else -> (1f - q) }; val sz = when (b.kind) { 1f -> b.size * (0.5f + 0.9f * q); 0f -> b.size * (0.7f + 0.8f * q); else -> b.size }; f.spark(b.x, b.y, b.z, sz, b.rgb, al, b.kind, if (b.kind == 2f) b.a + b.size * 90f else 0f, if (b.kind == 2f) abs(sn(b.a * 1.3f + b.size * 50f)) * 0.8f + 0.2f else 1f) }
        if (run) Unit
    }
    private fun still(f: Frame, x: Float, y: Float, n: Int) { val b = f.ball(); b.x = x; b.y = y; b.z = 0f; b.look = n % MarbleSim.LOOKS; val a = 0.6f + n * 0.9f; b.q[0] = sn(a) * 0.5f; b.q[1] = sn(a * 1.7f) * 0.5f; b.q[2] = cs(a) * 0.4f; b.q[3] = sqrt(max(0f, 1f - b.q[0] * b.q[0] - b.q[1] * b.q[1] - b.q[2] * b.q[2])) }
    /** Les raccords qui attendent la pièce tenue brillent doucement. */
    private fun magnets(p: Piece, pulse: Float) {
        val a = 0.55f + 0.35f * pulse; if (Board.hover(p.part) > 0f) { for (q in board.pieces) if (q.part.rail && q.part != Part.START) { val r = q.plan.line ?: continue; val i = r.n / 2 * 3; frame.spark(q.wx(r.p[i]), q.wy(r.p[i + 1]) + Board.hover(p.part), 0.2f, 0.42f, 0xFFE9B0, a * 0.7f, 1f) }; return }
        for (q in board.pieces) for (b in q.plan.ports) { if (p.plan.ports.none { it.out != b.out && (it.dir == 0) == (b.dir == 0) }) continue; val x = q.wx(b.x); val y = q.wy(b.y) + 0.1f; if (board.pieces.any { o -> o !== q && o.plan.ports.any { it.out != b.out && near(o.wx(it.x), x, 0.13f) && near(o.wy(it.y) + 0.1f, y, 0.13f) } }) continue; frame.spark(x, y, 0.42f, 0.40f, 0xFFE9B0, a, 1f) }
    }

    /** Une pièce et ce qui bouge dessus. [i] : son numéro dans la course, ou -1. */
    fun piece(p: Piece, i: Int, s: MarbleSim?, x: Float, y: Float, z: Float, glow: Float, rgb: Int, alpha: Float, k: Float) {
        val l = Looks.of(p.part, p.dial); val b = p.plan; val mx = x + p.m * (b.x0 + b.x1) / 2f; val my = y + (b.y0 + b.y1) / 2f; val r = hypot(b.x1 - b.x0, b.y1 - b.y0) / 2f + 0.6f
        fun put(what: Int): Frame.Item { val q = frame.item(l, what); q.cx = mx; q.cy = my; q.r = r; q.alpha = alpha; q.glow[0] = (rgb shr 16 and 255) / 255f; q.glow[1] = (rgb shr 8 and 255) / 255f; q.glow[2] = (rgb and 255) / 255f; q.glow[3] = glow; return q }
        mat(put(0).m, x, y, z, p.tilt, p.m, k); if (l.part == null) return; val run = s != null && i >= 0
        fun at(lx: Float, ly: Float, lz: Float, ang: Float, mir: Float = p.m): Frame.Item { val q = put(1); mat(q.m, x + p.m * lx * k, y + ly * k, z + lz, ang, mir, k); return q }
        when (p.part) {
            Part.SEESAW -> { val a = Blueprints.SAW_REST; at(Blueprints.SAW * cs(a), Blueprints.SAW * sn(a), 0f, if (run) s!!.rotors.first { it.piece == i }.a else p.m * a, 1f) }
            Part.MILL -> at(0f, 0f, 0f, if (run) s!!.rotors.first { it.piece == i }.a else 0.4f, 1f)
            Part.BELL -> at(0f, 0.30f, 0f, if (run) s!!.swing[i].coerceIn(-0.9f, 0.9f) else 0f, 1f).tint = Looks.NOTE[p.dial]
            Part.SPLIT -> { val want = if (run && s!!.flap[i] == 1) -0.5f else 0.5f; val c = flapA.getOrPut(i) { want }; val n = c + (want - c) * 0.25f; flapA[i] = n; at(0f, -0.78f, 0f, n, 1f) }
            Part.TRAMP -> { val q = put(1); val dy = kick[i * 16]?.get(0) ?: 0f; mat(q.m, x - p.m * sn(p.tilt) * dy, y + dy, z, p.tilt, 1f, k) }
            Part.BAR -> { val q = at(0f, kick[i * 16]?.get(0) ?: 0f, 0f, p.m * -0.16f, 1f); q.tint = Looks.NOTE[p.dial]; q.glow[3] = max(glow, flash(i * 16)) }
            Part.CHIMES -> { val notes = Blueprints.tune(p.dial); for (j in 0 until 5) { val q = at((j + 0.5f) * 0.6f, -(j + 0.5f) * 0.6f * SLOPE - j * 0.15f + (kick[i * 16 + j]?.get(0) ?: 0f), 0f, p.m * -SLOPE_A, 1f); q.tint = if (notes[j] > 7) 0xD9C3A0 else Looks.NOTE[notes[j]]; q.glow[3] = max(glow, flash(i * 16 + j)) } }
            Part.LIFT -> { val q = put(1); q.m.fill(0f); val a = (if (run) s!!.t else 0f) * MarbleSim.CLIMB / MarbleSim.PITCH * 2f * PIF; val c = cs(a) * k; val n = sn(a) * k; q.m[0] = c; q.m[2] = n; q.m[5] = k; q.m[8] = -n; q.m[10] = c; q.m[12] = x + p.m * 0.95f * k; q.m[13] = y; q.m[14] = z - 0.36f; q.m[15] = 1f }
            Part.DOMINO -> { val row = if (run) s!!.rows.first { it.piece == i } else null; for (j in 0 until Blueprints.DOMINOS) { val bx = Blueprints.DOM_X + j * Blueprints.DOM_GAP; val a = row?.a?.get(j) ?: 0f; val q = at(bx + Blueprints.DOM_T / 2f * (1f - cs(a)), -bx * SLOPE - 0.02f + sn(a) * Blueprints.DOM_T / 2f, -0.68f, -p.m * a, 1f); q.tint = DOMS[j % DOMS.size] } }
            else -> at(0f, 0f, 0f, 0f)
        }
    }
    private fun flash(k: Int): Float { val a = kick[k] ?: return 0f; return min(0.8f, hypot(a[0] * 14f, a[1] * 0.7f)) }

    companion object {
        /** Billes de la pluie selon la qualité de l'image. */
        val DROPS = intArrayOf(25, 29, 34, 40)
        private val SLOPE_A = atan(SLOPE); private val DOMS = intArrayOf(0xD8573B, 0xE27A2F, 0xE7A72E, 0x8DAE46, 0x3C9A6B, 0x23858A, 0x3868B4, 0x6E57B0, 0xA84C82)
        /** Image d'une pièce seule, pour la boîte. */
        fun portrait(p: Part, dial: Int): Frame { val st = MarbleStage(); val q = Piece(p, 0, 0, 0, dial); st.piece(q, -1, null, 0f, 0f, 0f, 0f, 0, 1f, 1f); val b = q.plan; val f = st.frame; val x = (b.x0 + b.x1) / 2f; val top = b.y1 - (if (p == Part.BUCKET) 0f else if (p == Part.RAIL || p == Part.LONG || p == Part.RAMP || p == Part.JUMP) 0.28f else 0f); val y = (b.y0 + top) / 2f; val r = max(if (p == Part.BELL) 1.0f else if (p == Part.MILL) 1.7f else b.x1 - b.x0, top - b.y0) / 2f + 0.16f; f.fov = 24f; val d = r / tan(12f * PIF / 180f) * 1.04f + 0.6f; f.look[0] = x; f.look[1] = y; f.look[2] = -0.1f; f.eye[0] = x - d * 0.16f; f.eye[1] = y + d * 0.34f; f.eye[2] = d * 0.93f; f.room = false; f.shAt[0] = x; f.shAt[1] = y; f.shAt[2] = 0f; f.shR = r * 1.6f + 1f; f.focus = d
            if (p == Part.START) { val m = MarbleSim(Board().apply { add(Piece(p, 40, 40, 0, dial)) }); for (z in m.balls) { val o = f.ball(); o.x = z.x - 5f; o.y = z.y - 5f; o.look = z.look } }; if (p == Part.GATE) { val o = f.ball(); o.x = MarbleSim.GATE_X; o.y = -o.x * SLOPE + BR; o.look = 1 }; f.bw = 0; f.bh = 0; return f }
        /** Image d'une machine entière. */
        fun photo(b: Board): Frame { val st = MarbleStage(); st.w = 400f; st.h = 400f; st.open(b, Mode.BUILD); st.fadeIn = 0f; st.span = 1f; var x0 = 99f; var x1 = 0f; var y0 = 99f; var y1 = 0f; for (p in b.pieces) { val q = p.plan; x0 = min(x0, min(p.wx(q.x0), p.wx(q.x1))); x1 = max(x1, max(p.wx(q.x0), p.wx(q.x1))); y0 = min(y0, p.wy(q.y0)); y1 = max(y1, p.wy(q.y1)) }; st.cx = (x0 + x1) / 2f; st.cy = (y0 + y1) / 2f; st.span = min(b.w + 1.5f, b.h + 1.4f) / max(4f, max(x1 - x0, y1 - y0) + 0.8f); st.span = max(st.span, 0.8f); st.update(0.001f); st.frame.fade = 0f; return st.frame }
    }
}
