package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.ui.dino.M4
import com.goodbrainrot.app.ui.dino.smooth
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Par où passent les animaux : cinq niveaux l'un au-dessus de l'autre, reliés chacun au suivant par un seul chemin. Ils longent le
 * bord des pièces, devant la mascotte, et ne s'en écartent que pour passer sous une arche.
 */
internal object HouseTrail {
    /** Un sol : sa hauteur, d'où à où l'on y marche, et ses arches. [row] : la rangée de pièces, ou 9. */
    class Level(val y: Float, val lo: Float, val hi: Float, val row: Int, vararg val gates: Float)
    const val PLANK = 2 * HouseToys.STOREY + 0.04f; const val PLANK_Z = 1.42f
    val LEVELS = arrayOf(
        Level(-HouseToys.STOREY, -3.00f, 3.80f, -1), Level(0f, -12.1f, 10.3f, 0, -4.25f, 0f, 4.25f, 8.68f), Level(HouseToys.STOREY, -3.80f, 3.80f, 1, 0f),
        Level(PLANK, -0.75f, -0.45f, 9), Level(Room.CABIN.y, -1.15f, 1.15f, 2))
    const val CELLAR = 0; const val GROUND = 1; const val UP = 2; const val EAVE = 3; const val CABIN = 4

    /**
     * De quoi monter du niveau [a] au suivant : une pente qui passe par (x, [oy], [oz]) et monte de ([dy], [dz]) par unité, empruntée
     * de [s0] à [s1]. Au pied et en haut : où l'on se tient avant de sauter dessus ; [sided] : d'un côté ou de l'autre. [head] : on redescend la tête la première.
     */
    class Link(val a: Int, val x: Float, val oy: Float, val oz: Float, val dy: Float, val dz: Float, val s0: Float, val s1: Float, val footX: Float, val footZ: Float, val topX: Float, val topZ: Float, val sided: Boolean, val head: Boolean, val dog: Boolean, val out: Float) {
        /** Le repère de la pente : on y avance le long de z, le dos vers y. */
        val frame = FloatArray(16).also { it[0] = -1f; it[5] = -dz; it[6] = dy; it[9] = dy; it[10] = dz; it[12] = x; it[13] = oy; it[14] = oz; it[15] = 1f }
    }
    private const val STRIP_Z = HouseToys.HD + 0.06f + 0.045f
    val LINKS = arrayOf(
        // l'escalier de meunier, par la trappe ; le poteau à griffer, en deux fois ; l'échelle de la cabane
        Link(CELLAR, HouseWings.HOLE_X, -HouseToys.STOREY + 0.24f, 1.072f, 0.9076f, -0.4199f, 0.40f, 2.02f, 0.74f, 1.05f, 0.78f, 0.52f, false, true, true, 0.22f),
        Link(GROUND, 0f, 0f, STRIP_Z, 1f, 0f, 0.55f, HouseToys.STOREY + 0.34f, 0.62f, 0.95f, 0.62f, 0.95f, true, false, false, 0.16f),
        Link(UP, 0f, 0f, STRIP_Z, 1f, 0f, HouseToys.STOREY + 0.55f, PLANK - 0.18f, 0.62f, 0.95f, -0.62f, PLANK_Z, true, false, false, 0.10f),
        Link(EAVE, HouseWings.LADDER_X, PLANK, PLANK_Z + 0.015f, 0.99790f, -0.06475f, 0.40f, 2.02f, 0.52f, PLANK_Z, 0.62f, 0.72f, false, false, false, 0.10f))

    /** À quelle profondeur longer le bord, à cette abscisse : [own] sa voie, sauf sous une arche. */
    fun lane(l: Level, x: Float, own: Float): Float { var z = own; for (g in l.gates) z += (GATE_Z - z) * (1f - smooth(0.34f, 0.72f, abs(x - g))); return z }
    const val GATE_Z = 0.80f

    // ------------------------------------------------------------------------------- passer d'une pose à une autre, en tournant au plus court
    fun quat(m: FloatArray, q: FloatArray) {
        val t = m[0] + m[5] + m[10]
        if (t > 0f) { val s = sqrt(t + 1f) * 2f; q[3] = s / 4f; q[0] = (m[6] - m[9]) / s; q[1] = (m[8] - m[2]) / s; q[2] = (m[1] - m[4]) / s }
        else if (m[0] > m[5] && m[0] > m[10]) { val s = sqrt(1f + m[0] - m[5] - m[10]) * 2f; q[3] = (m[6] - m[9]) / s; q[0] = s / 4f; q[1] = (m[4] + m[1]) / s; q[2] = (m[8] + m[2]) / s }
        else if (m[5] > m[10]) { val s = sqrt(1f + m[5] - m[0] - m[10]) * 2f; q[3] = (m[8] - m[2]) / s; q[0] = (m[4] + m[1]) / s; q[1] = s / 4f; q[2] = (m[9] + m[6]) / s }
        else { val s = sqrt(1f + m[10] - m[0] - m[5]) * 2f; q[3] = (m[1] - m[4]) / s; q[0] = (m[8] + m[2]) / s; q[1] = (m[9] + m[6]) / s; q[2] = s / 4f }
    }
    /** out : la rotation à [t] entre [a] et [b] ; la place n'est pas touchée. */
    fun turn(a: FloatArray, b: FloatArray, t: Float, out: FloatArray) {
        var d = a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3]; val g = if (d < 0f) -1f else 1f; d = abs(d).coerceAtMost(1f)
        val o = acos(d); val s = sin(o); val u = if (s < 1e-3f) 1f - t else sin((1f - t) * o) / s; val v = (if (s < 1e-3f) t else sin(t * o) / s) * g
        var x = a[0] * u + b[0] * v; var y = a[1] * u + b[1] * v; var z = a[2] * u + b[2] * v; var w = a[3] * u + b[3] * v; val l = sqrt(x * x + y * y + z * z + w * w); x /= l; y /= l; z /= l; w /= l
        out[0] = 1f - 2f * (y * y + z * z); out[1] = 2f * (x * y + z * w); out[2] = 2f * (x * z - y * w); out[4] = 2f * (x * y - z * w); out[5] = 1f - 2f * (x * x + z * z); out[6] = 2f * (y * z + x * w); out[8] = 2f * (x * z + y * w); out[9] = 2f * (y * z - x * w); out[10] = 1f - 2f * (x * x + y * y)
        out[3] = 0f; out[7] = 0f; out[11] = 0f; out[15] = 1f
    }
    /** Debout en (x, y, z), tourné de [deg]. */
    fun stand(m: FloatArray, x: Float, y: Float, z: Float, deg: Float) { M4.id(m); M4.move(m, x, y, z); M4.ry(m, deg) }
}
