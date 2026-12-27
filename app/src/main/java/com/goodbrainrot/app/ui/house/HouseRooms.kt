package com.goodbrainrot.app.ui.house

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Mesures de ce qui dépasse des pièces ordinaires. */
internal object HouseRooms {
    /** Le bassin : ses deux bords, son fond, et le niveau de l'eau. */
    const val BASIN_L = 10.86f; const val BASIN_R = 13.96f; const val BASIN_Y = -1.34f; const val WATER = -0.14f
    /** Demi-largeur de la terrasse en bois ; du plancher de la cabane. */
    const val DECK_W = 1.03f; const val PERCH_W = 2.24f
    /** Ce que montre la vue d'ensemble, de la pelouse de gauche au bord de la piscine, et du sous-sol au drapeau. */
    const val LEFT = -14.3f; const val RIGHT = 15.0f; const val LOW = -3.25f; const val HIGH = 10.75f
    /** Là où le jardin s'arrête quand on regarde de près : [Room] du bas, puis autres. */
    const val DOOR_X = -12.95f
}

/**
 * Les pièces de la maison, vues en coupe. [col] et [row] : leur place dans la grille (la rangée 0 est au niveau du jardin) ;
 * ([x], [y]) le milieu de leur sol ; [hw], [hh], [hd] demi-largeur, hauteur, demi-profondeur. [walls] : a un papier peint.
 * [lo] et [hi] : jusqu'où la mascotte marche, depuis le milieu ; [home] : où elle arrive.
 * L'ordre des quatre premières ne change jamais : leurs papiers peints sont gardés dans cet ordre.
 */
internal enum class Room(val col: Int, val row: Int, val x: Float, val y: Float, val hw: Float = HouseToys.HW, val hh: Float = HouseToys.HH, val hd: Float = HouseToys.HD, val walls: Boolean = true, val paper: Int = 0, val lo: Float = -hw + 0.45f, val hi: Float = hw - 0.45f, val home: Float = 0.1f, val lane: Float = HouseToys.LANE) {
    KITCHEN(0, 0, -2.15f, 0f, paper = 0), LIVING(1, 0, 2.15f, 0f, paper = 1), BEDROOM(0, 1, -2.15f, HouseToys.STOREY, paper = 2), BATH(1, 1, 2.15f, HouseToys.STOREY, paper = 3),
    /** La salle de jeux : une seule grande pièce, qu'on regarde en deux fois. */
    GAMES(0, -1, -2.15f, -HouseToys.STOREY, paper = 5, lo = -0.75f), ARCADE(1, -1, 2.15f, -HouseToys.STOREY, paper = 5),
    VERANDA(2, 0, 6.50f, 0f, walls = false), POOL(3, 0, 11.38f, 0f, hw = 2.68f, walls = false, lo = -2.2f, hi = -1.00f, home = -1.25f, lane = 0.46f),
    GARAGE(-1, 0, -6.50f, 0f, paper = 6, home = 1.65f), STAND(-2, 0, -10.80f, 0f, paper = 6, hi = 1.95f, home = 1.95f),
    CABIN(0, 2, 0f, 7.52f, hw = 2.32f, hh = 2.10f, hd = 0.86f, walls = false, lo = -1.10f, hi = 1.10f, lane = 0.34f),
    /** L'héliport, posé au-dessus du toit du garage. */
    PAD(-1, 1, -9.0f, HouseToys.STOREY + 0.80f, hw = HousePadToys.W, hh = 2.20f, walls = false, lo = -2.45f, hi = 2.40f, home = -1.14f, lane = 0.74f);

    /** L'autre moitié de la même salle : elles ont le même papier peint. */
    val twin: Room? get() = when (this) { GAMES -> ARCADE; ARCADE -> GAMES; GARAGE -> STAND; STAND -> GARAGE; else -> null }

    companion object {
        /** La pièce d'à côté : [dx] vers la droite, [dy] vers le haut ; null s'il n'y en a pas. La cabane est au-dessus des deux chambres, l'héliport au-dessus de tout le garage. */
        fun beside(r: Room, dx: Int, dy: Int): Room? {
            if (r == CABIN) return if (dy < 0) BEDROOM else null
            if (r == STAND && dy > 0) return PAD
            if (dy > 0 && r.row == 1) return if (r == PAD) null else CABIN
            return entries.firstOrNull { it != CABIN && it.col == r.col + dx && it.row == r.row + dy }
        }
        /** Celle où l'on est, à cet étage, à cette abscisse. */
        fun at(row: Int, x: Float): Room = entries.filter { it.row == row }.minByOrNull { max(0f, abs(x - it.x) - it.hw) + 0.001f * abs(x - it.x) }!!
    }
}

/** Le trajet d'une voiture : elle déboîte de sa place, passe devant les autres et sort par la gauche ; puis revient en marche arrière. */
internal object HouseRoad {
    const val SLOT = -0.50f; const val OUT = 0.50f; private const val R = 1f
    private val turn = kotlin.math.acos(1f - (OUT - SLOT) / (2f * R)); private val bend = 2f * R * turn
    /** À [s] de sa place [x0] : o = (x, z, tour). */
    fun at(x0: Float, s: Float, o: FloatArray) {
        val a = when { s <= 0f -> 0f; s < bend / 2f -> s / R; s < bend -> (bend - s) / R; else -> 0f }
        val half = kotlin.math.sin(turn) * R
        if (s < bend / 2f) { o[0] = x0 - R * kotlin.math.sin(a); o[1] = SLOT + R * (1f - kotlin.math.cos(a)) }
        else if (s < bend) { o[0] = x0 - 2f * half + R * kotlin.math.sin(a); o[1] = OUT - R * (1f - kotlin.math.cos(a)) }
        else { o[0] = x0 - 2f * half - (s - bend); o[1] = OUT }
        o[2] = a
    }
    /** Assez loin pour être dehors, tout entière. */
    fun far(x0: Float): Float = bend + (x0 - 2f * kotlin.math.sin(turn) * R) - (HouseRooms.DOOR_X - 2.6f)
    /** Où elle en est après [t] secondes, sur un trajet de [far] ; négatif : c'est fini. */
    fun trip(t: Float, far: Float): Float {
        val d = far / SPEED + 0.5f; val e = min(t, 2f * d + PAUSE - t); if (e < 0f) return -1f
        val k = (min(e, d) / d).coerceIn(0f, 1f); return far * k * k * (3f - 2f * k)
    }
    const val PAUSE = 1.1f; private const val SPEED = 3.6f
}
