package com.goodbrainrot.app.ui.museum

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Un objet posé dans le décor ; les distances sont comptées en « tailles de l'animal ». */
internal class Spot(val x: Float, val z: Float, val size: Float, val turn: Float = 0f, val y: Float = 0f) { fun scaled(u: Float) = Spot(x * u, z * u, size * u, turn, y * u) }

/** L'herbe : [count] touffes de [blades] brins, hautes de [tall] mètres, entre deux couleurs ; jamais trop près du chemin. */
internal class Grass(val count: Int, val tall: Float, val low: Long, val high: Long, val blades: Int = 7, val spread: Float = 0.45f, val lean: Float = 0.55f, val width: Float = 0.035f, val reach: Float = 3.2f, val clear: Float = 0.5f) {
    /** x, z, taille, tour, puis teinte. */
    fun sow(u: Float, circle: Float): FloatArray {
        val r = java.util.Random(21); val o = FloatArray(count * 8); val rgb = { c: Long, s: Int -> ((c shr s) and 255) / 255f }
        for (i in 0 until count) { val d = u * reach * sqrt(r.nextFloat()).let { it * (0.45f + 0.55f * it) }; val a = r.nextFloat() * 2 * PI.toFloat(); val x = d * cos(a); val z = d * sin(a)
            // plus ras là où l'animal passe
            val gap = kotlin.math.abs(d - circle) / u; val k = (0.35f + 0.65f * ((gap - clear * 0.4f) / clear).coerceIn(0f, 1f)) * (0.6f + 0.7f * r.nextFloat()) * (0.75f + 0.5f * sin(x * 0.7f) * sin(z * 0.6f + 1f)); val t = r.nextFloat(); val o0 = i * 8
            o[o0] = x; o[o0 + 1] = z; o[o0 + 2] = tall * k; o[o0 + 3] = a * 7f; for (c in 0..2) o[o0 + 4 + c] = rgb(low, 16 - c * 8) + (rgb(high, 16 - c * 8) - rgb(low, 16 - c * 8)) * t }
        return o
    }
}
/** Feuillages découpés : quatre plantes côte à côte dans une image ; hautes de [tall] tailles, posées en couronne. */
internal class Cards(val count: Int, val tall: Float, val from: Float, val to: Float, val picks: IntArray = intArrayOf(0, 1, 2, 3), val ratio: Float = 1f) {
    fun sow(u: Float): FloatArray { val r = java.util.Random(33); val o = FloatArray(count * 8)
        for (i in 0 until count) { val a = 2 * PI.toFloat() * (i + 0.7f * r.nextFloat()) / count; val d = u * (from + (to - from) * r.nextFloat()); val o0 = i * 8; o[o0] = d * cos(a); o[o0 + 1] = d * sin(a); o[o0 + 2] = tall * u * (0.7f + 0.6f * r.nextFloat()); o[o0 + 3] = -a + PI.toFloat() / 2 + PI.toFloat() + 0.5f * (r.nextFloat() - 0.5f); o[o0 + 4] = 0.25f * picks[(r.nextFloat() * picks.size).toInt().coerceAtMost(picks.size - 1)]; o[o0 + 5] = 0f; o[o0 + 6] = -0.02f * u; o[o0 + 7] = ratio }
        return o }
}

/**
 * Un morceau de pays : son panorama, son sol, son soleil. Les distances ([edge], décor) se comptent en tailles d'animal, pour
 * que le manchot et l'éléphant aient chacun un décor à leur mesure. [air] : couleur et épaisseur de l'air.
 */
internal class Place(
    val pano: String, val ground: String?, val horizon: Float, val sunTurn: Float, val sunUp: Float, val sunCol: FloatArray, val sky: Float, val expo: Float, val air: FloatArray,
    val tiles: Float = 3f, val relief: Float = 2.2f, val wet: Float = 0f, val tint: FloatArray = floatArrayOf(1f, 1f, 1f), val edge: Float = 6f, val bumps: Float = 0.05f, val water: Boolean = false, val blur: Float = 1.6f,
    val grass: Grass? = null, val things: List<Pair<String, List<Spot>>> = emptyList(), val card: String? = null, val cards: Cards? = null,
    val motes: Float = 0f, val moteSize: Float = 0.004f, val moteCol: FloatArray = floatArrayOf(1f, 0.9f, 0.7f), val drift: FloatArray = floatArrayOf(0.004f, 0.002f, 0f)
) {
    companion object {
        val SAVANNA = Place("p_savanna", "g_savanna", 0.5f, 0.9f, 0.62f, floatArrayOf(2.7f, 2.25f, 1.65f), 0.85f, 0.92f, floatArrayOf(0.62f, 0.52f, 0.38f, 0.035f), tiles = 2.4f, grass = Grass(9000, 0.40f, 0x8A6A2C, 0xD9B262), motes = 0.5f)
        val HALL = Place("p_hall", "g_hall", 0.5f, 0.6f, 0.95f, floatArrayOf(2.2f, 2.1f, 1.95f), 1.15f, 0.62f, floatArrayOf(0.6f, 0.58f, 0.55f, 0.002f), tiles = 2f, relief = 0.6f, wet = 0.5f, bumps = 0f, edge = 9f, blur = 2.4f)
    }
}
