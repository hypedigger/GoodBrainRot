package com.goodbrainrot.app.ui.marble

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ===========================================================================
// « La machine à billes » — le panneau et ses pièces : poser, aimanter, tourner, enlever, annuler, enregistrer.
// Rien n'est jamais « impossible à poser » : [settle] trouve toujours la place libre la plus proche du doigt.
// ===========================================================================
internal class Board(val w: Int = W, val h: Int = H) {
    val pieces = ArrayList<Piece>()
    /** Change à chaque modification. */
    var stamp = 0; private set
    private val past = ArrayDeque<String>(); private val next = ArrayDeque<String>()
    val canUndo get() = past.isNotEmpty(); val canRedo get() = next.isNotEmpty()

    /** Le résultat d'un placement : la pièce, et les raccords qui se touchent (x, y à la suite). */
    class Spot(val piece: Piece, val joints: FloatArray) { val joined get() = joints.isNotEmpty() }

    fun touch() { stamp++ }
    fun remember() { past.addLast(encode()); if (past.size > 60) past.removeFirst(); next.clear() }
    fun undo(): Boolean { val s = past.removeLastOrNull() ?: return false; next.addLast(encode()); read(s); return true }
    fun redo(): Boolean { val s = next.removeLastOrNull() ?: return false; past.addLast(encode()); read(s); return true }
    fun forget() { past.clear(); next.clear() }
    fun add(p: Piece) { pieces += p; stamp++ }
    fun remove(p: Piece) { pieces.remove(p); stamp++ }

    fun encode() = pieces.filter { !it.fixed }.joinToString(";")
    private fun read(s: String) { pieces.retainAll { it.fixed }; for (t in s.split(';')) if (t.isNotEmpty()) Piece.parse(t)?.let { pieces += it }; stamp++ }

    // ------------------------------------------------------------------ place libre
    fun inside(p: Piece): Boolean {
        val b = p.plan; val x0 = if (p.m > 0) p.x + b.x0 else p.x - b.x1; val x1 = if (p.m > 0) p.x + b.x1 else p.x - b.x0
        return x0 >= -0.06f && x1 <= w + 0.06f && p.y + b.y0 >= -0.02f && p.y + b.y1 <= h + 0.02f
    }
    fun clash(a: Piece, b: Piece): Boolean {
        val p = a.plan; val q = b.plan
        val ax0 = if (a.m > 0) a.x + p.x0 else a.x - p.x1; val ax1 = if (a.m > 0) a.x + p.x1 else a.x - p.x0; val bx0 = if (b.m > 0) b.x + q.x0 else b.x - q.x1; val bx1 = if (b.m > 0) b.x + q.x1 else b.x - q.x0
        if (ax0 > bx1 || bx0 > ax1 || a.y + p.y0 > b.y + q.y1 || b.y + q.y0 > a.y + p.y1) return false
        for (i in p.body.indices step 3) { val x = a.wx(p.body[i]); val y = a.wy(p.body[i + 1]); val r = p.body[i + 2] - 0.02f; for (j in q.body.indices step 3) { val dx = x - b.wx(q.body[j]); val dy = y - b.wy(q.body[j + 1]); val s = r + q.body[j + 2]; if (dx * dx + dy * dy < s * s) return true } }
        return false
    }
    fun free(p: Piece, but: Piece? = null) = inside(p) && pieces.none { it !== but && clash(p, it) }

    /** Raccords (x, y à la suite) où [p] touche une autre pièce dans le bon sens. */
    fun joints(p: Piece, but: Piece? = null): FloatArray {
        val o = ArrayList<Float>()
        for (a in p.plan.ports) for (q in pieces) if (q !== but && q !== p) for (b in q.plan.ports) if (meets(p, a, q, b) && near(p.wx(a.x), q.wx(b.x), 0.13f) && near(p.wy(a.y), q.wy(b.y), 0.13f)) { o += p.wx(a.x); o += p.wy(a.y) }
        return o.toFloatArray()
    }
    private fun meets(p: Piece, a: Port, q: Piece, b: Port) = a.out != b.out && a.dir * p.m == b.dir * q.m

    /**
     * La meilleure place pour une pièce tenue en ([x], [y]) : un raccord ouvert à moins de [reach], sinon la grille, sinon la
     * place libre la plus proche. [flips] : la pièce peut aussi se retourner toute seule pour s'accrocher.
     */
    fun settle(p: Piece, x: Float, y: Float, reach: Float, flips: Boolean, but: Piece? = null): Spot? {
        var best: Piece? = null; var cost = 9e9f
        fun offer(c: Piece, k: Float) { if (k < cost && free(c, but)) { cost = k; best = c } }
        val turns = if (flips) (0 until p.part.turns).toList() else listOf(p.turn)
        for (t in turns) {
            val c = p.copy(turn = t); val more = if (t == p.turn) 0f else 0.15f
            for (a in c.plan.ports) for (q in pieces) if (q !== but) for (b in q.plan.ports) if (meets(c, a, q, b)) {
                val px = q.wx(b.x) - c.m * a.x; val py = q.wy(b.y) - a.y; val d = hypot(px - x, py - y); if (d > reach || taken(q, b, but)) continue
                offer(c.copy(x8 = (px * 8).roundToInt(), y8 = (py * 8).roundToInt()), d * 0.4f + more)
            }
        }
        // la cloche et le moulin se posent juste au-dessus d'un rail
        val lift = hover(p.part)
        if (lift > 0f) for (q in pieces) { if (q === but || !q.part.rail) continue; val r = q.plan.line ?: continue; var i = 0; while (i < r.n) { val px = q.wx(r.p[i * 3]); val py = q.wy(r.p[i * 3 + 1]) + lift; val d = hypot(px - x, py - y); if (d < reach) offer(p.copy(x8 = (px * 8).roundToInt(), y8 = (py * 8).roundToInt()), d * 0.4f); i += 2 } }
        val gx = (x * 2).roundToInt(); val gy = (y * 2).roundToInt()
        offer(p.copy(x8 = gx * 4, y8 = gy * 4), hypot(gx / 2f - x, gy / 2f - y) + reach * 0.42f)
        if (best == null) {
            var ring = 1
            while (ring < 40 && best == null) { for (i in -ring..ring) for (j in -ring..ring) if (max(abs(i), abs(j)) == ring) offer(p.copy(x8 = (gx + i) * 4, y8 = (gy + j) * 4), hypot((gx + i) / 2f - x, (gy + j) / 2f - y) + 1f); ring++ }
        }
        return best?.let { Spot(it, joints(it, but)) }
    }
    private fun taken(q: Piece, b: Port, but: Piece?): Boolean { for (o in pieces) if (o !== q && o !== but) for (a in o.plan.ports) if (meets(o, a, q, b) && near(o.wx(a.x), q.wx(b.x), 0.13f) && near(o.wy(a.y), q.wy(b.y), 0.13f)) return true; return false }

    /** Où poser une pièce simplement touchée dans la boîte : au bout de la dernière pièce, sinon près de ([x], [y]). */
    fun follow(p: Piece, x: Float, y: Float): Spot? {
        if (p.plan.ports.any { !it.out }) for (q in pieces.asReversed()) for (b in q.plan.ports) if (b.out && !taken(q, b, null)) for (t in 0 until p.part.turns) {
            val c = p.copy(turn = t); for (a in c.plan.ports) if (meets(c, a, q, b)) { val s = c.copy(x8 = ((q.wx(b.x) - c.m * a.x) * 8).roundToInt(), y8 = ((q.wy(b.y) - a.y) * 8).roundToInt()); if (free(s)) return Spot(s, joints(s)) }
        }
        val lift = hover(p.part)
        if (lift > 0f) for (q in pieces.asReversed()) if (q.part.rail && q.part != Part.START) q.plan.line?.let { r -> for (k in intArrayOf(5, 3, 7, 2, 8)) { val i = r.n * k / 10; val s = p.copy(x8 = (q.wx(r.p[i * 3]) * 8).roundToInt(), y8 = ((q.wy(r.p[i * 3 + 1]) + lift) * 8).roundToInt()); if (free(s)) return Spot(s, joints(s)) } }
        return settle(p, x, y, 1f, true)
    }
    companion object {
        const val W = 14; const val H = 18
        /** Hauteur au-dessus du rail des pièces que la bille frôle. */
        fun hover(p: Part) = when (p) { Part.BELL -> 0.95f; Part.MILL -> 1.04f; else -> 0f }
        fun decode(s: String, w: Int = W, h: Int = H) = Board(w, h).apply { for (t in s.split(';')) if (t.isNotEmpty()) Piece.parse(t)?.let { pieces += it } }
        /** Le panneau d'une nouvelle machine : une réserve de billes en haut, un seau en bas. */
        fun fresh() = Board().apply { add(Piece(Part.START, 20, 120)); add(Piece(Part.BUCKET, 88, 11)) }
        fun span(b: Float, a: Float, c: Float) = min(c, max(a, b))
    }
}
