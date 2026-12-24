package com.goodbrainrot.app.ui.marble

import kotlin.math.roundToInt

// ===========================================================================
// « La machine à billes » — les défis et les machines toutes faites.
//
// Une machine s'écrit comme on la construit, pièce après pièce : chaque lettre s'accroche au raccord de sortie de la
// précédente et suit son sens.
//   s@20,120,3   une pièce posée à un endroit précis (huitièmes d'unité) ; le dernier nombre est son réglage
//   l            une pièce accrochée ;  l3 : avec le réglage 3 ;  l! : c'est à l'enfant de la poser
//   b4:5         une cloche au-dessus de la dernière pièce, aux 4 dixièmes, note 5
//   ~k:8,-24     une pièce placée par rapport au dernier raccord (la bille tombe ou saute)
//   y … | …      l'aiguillage : d'abord ce qui suit à droite, puis, après « | », ce qui suit à gauche
// ===========================================================================
internal class Script(text: String) {
    /** Tout, dans l'ordre ; les pièces à poser par l'enfant ne sont pas fixes. */
    val all = ArrayList<Piece>()
    val given get() = all.filter { it.fixed }; val missing get() = all.filter { !it.fixed }
    private var cx = 0; private var cy = 0; private var dir = 1; private val side = ArrayDeque<IntArray>()

    init { for (tok in text.trim().split(Regex("\\s+"))) read(tok) }

    private fun read(tok: String) {
        if (tok == "|") { val s = side.removeLast(); cx = s[0]; cy = s[1]; dir = s[2]; return }
        val mine = tok.endsWith("!"); var t = tok.removeSuffix("!"); val loose = t.startsWith("~"); if (loose) t = t.substring(1); val p = Part.of(t[0])!!; val rest = t.substring(1)
        if (p == Part.BELL || p == Part.MILL) {
            if (rest.startsWith("@")) { val a = rest.substring(1).split(',').map { it.toInt() }; all += Piece(p, a[0], a[1], 0, a.getOrElse(2) { 0 }, !mine); return }
            val on = all.last { it.part.rail }; val r = on.plan.line!!; val a = rest.split(':'); val i = ((r.n - 1) * a[0].toFloat() / 10f).roundToInt(); all += Piece(p, (on.wx(r.p[i * 3]) * 8).roundToInt(), ((on.wy(r.p[i * 3 + 1]) + Board.hover(p)) * 8).roundToInt(), 0, a.getOrElse(1) { "0" }.toInt(), !mine); return
        }
        val c: Piece
        if (rest.startsWith("@")) { val a = rest.substring(1).split(',').map { it.toInt() }; c = Piece(p, a[0], a[1], a.getOrElse(2) { 0 }, a.getOrElse(3) { 0 }, !mine) }
        else if (loose) { val a = rest.removePrefix(":").split(',').map { it.toInt() }; c = Piece(p, cx + dir * a[0], cy + a[1], a.getOrElse(2) { if (dir < 0 && p.turns == 2) 1 else 0 }, a.getOrElse(3) { 0 }, !mine) }
        else {
            val turn = if (dir < 0 && p.turns == 2) 1 else 0; val dial = if (rest.isEmpty()) 0 else rest.toInt(); val b = Piece(p, 0, 0, turn, dial, !mine)
            val a = b.plan.ports.firstOrNull { !it.out && it.dir * b.m.toInt() == dir } ?: b.plan.ports.first { !it.out }; c = Piece(p, cx - (b.m * a.x * 8).roundToInt(), cy - (a.y * 8).roundToInt(), turn, dial, !mine)
        }
        all += c; val outs = c.plan.ports.filter { it.out }; fun spot(o: Port) = intArrayOf((c.wx(o.x) * 8).roundToInt(), (c.wy(o.y) * 8).roundToInt(), (o.dir * c.m).toInt())
        outs.getOrNull(1)?.let { side.addLast(spot(it)) }; outs.firstOrNull()?.let { val s = spot(it); cx = s[0]; cy = s[1]; dir = s[2] } ?: run { cx = c.x8; cy = c.y8 }
    }
}

/** Un défi : quelques pièces manquent. [extra] : pièces en trop dans la boîte ; [notes] : cloches et lames à faire sonner. */
internal class Puzzle(val stage: Int, val w: Int, val h: Int, private val text: String, private val extra: String = "", val notes: Int = 0) {
    val index: Int get() = Puzzles.ALL.indexOf(this)
    val script by lazy { Script(text) }
    /** Pièces de la boîte, avec leur nombre. */
    val box: List<Pair<Part, Int>> by lazy { val l = script.missing.map { it.part } + extra.mapNotNull { Part.of(it) }; l.distinct().sortedBy { it.ordinal }.map { p -> p to l.count { it == p } } }
    /** Réglage des pièces de la boîte. */
    fun dial(p: Part) = script.missing.firstOrNull { it.part == p }?.dial ?: 0
    fun board() = Board(w, h).apply { for (p in script.given) add(p); forget() }
    fun solved() = Board(w, h).apply { for (p in script.all) add(p) }
    fun won(s: MarbleSim) = s.home == s.balls.size && s.rung >= notes
}

internal object Puzzles {
    val ALL = listOf(
        // --- trois et quatre ans : une ou deux pièces, la bille roule
        Puzzle(0, 8, 8, "s@20,48 r! k"),
        Puzzle(0, 11, 8, "s@20,52 r l! k"),
        Puzzle(0, 9, 8, "s@20,52 r! r! k"),
        Puzzle(0, 10, 9, "s@52,56 u! l k"),
        Puzzle(0, 8, 9, "s@20,56 d! r k"),
        Puzzle(0, 9, 9, "s@20,56 z! r k"),
        Puzzle(0, 10, 11, "s@20,72 r t! u k"),
        Puzzle(0, 9, 9, "s@20,60 r v! ~k:0,-10"),
        // --- cinq et six ans : la hauteur donne de l'élan, une chose en entraîne une autre
        Puzzle(1, 11, 9, "s@20,56 d! o k", "r"),
        Puzzle(1, 11, 9, "s@28,60 l! u! l! k"),
        Puzzle(1, 12, 9, "s@20,56 l b2:0! b5:2! b8:4! r k", notes = 3),
        Puzzle(1, 11, 10, "s@52,40 r h! r k"),
        Puzzle(1, 11, 9, "s@20,56 c! c! k", notes = 10),
        Puzzle(1, 12, 8, "s@20,52 n! g r k"),
        Puzzle(1, 12, 9, "s@20,52,0,1 r w! r k"),
        Puzzle(1, 13, 9, "s@20,60 r p@56,28! k@90,36"),
        // --- sept et huit ans : on prévoit
        Puzzle(2, 12, 12, "s@28,72,0,1 v! ~y:0,-6! r k | r k"),
        Puzzle(2, 12, 10, "s@20,64 d! o! r k", "l"),
        Puzzle(2, 12, 11, "s@20,72 d! j! ~k:40,-8"),
        Puzzle(2, 12, 12, "s@20,80 d! o u! d! k"),
        Puzzle(2, 12, 12, "s@36,84 n! u! n! g k"),
        Puzzle(2, 12, 12, "s@20,80 r x@52,56! k@88,36!", notes = 1),
        Puzzle(2, 12, 13, "s@46,44 l h1! d o! k"),
        Puzzle(2, 12, 15, "s@24,100,0,1 d! o! u! z! r! k")
    )
    /** Défis montrés jusqu'à cet âge du jeu : tous restent ouverts à qui a fini les précédents. */
    fun from(stage: Int) = ALL.indexOfFirst { it.stage == stage }
}

/** Une machine toute faite. */
internal class Machine(val id: String, private val text: String) { fun board() = Board().apply { for (p in Script(text).all) add(p.copy(fixed = false)); forget() }; fun encode() = board().encode() }

internal object Machines {
    val ALL = listOf(
        Machine("descent", "s@20,112,0,1 l b3:0 b7:2 l b3:4 b7:5 u n z u l b5:7 r k"),
        Machine("chimes", "s@20,132 c101200 c112023 c149234 u c145432 c104543 c120999 u c104090 c140999 k"),
        Machine("dominoes", "s@20,112,0,1 n n u n l b3:4 b7:2 u n r b5:0 k"),
        Machine("loops", "s@20,124 d o r b5:4 u d o r b5:2 u n r b5:0 k"),
        Machine("endless", "h@84,16,0,1 z r u c r s@42,66,0,1"),
        Machine("fountain", "s@44,112,0,2 v ~y:0,-6 c u c k@54,38 | c u c")
    )
}
