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
        val far = u * reach * 1.15f + circle * 0.5f
        for (i in 0 until count) { val d = far * sqrt(r.nextFloat()).let { it * (0.72f + 0.28f * it) }; val a = r.nextFloat() * 2 * PI.toFloat(); val x = d * cos(a); val z = d * sin(a)
            // plus ras là où l'animal passe
            // et de plus en plus court et clairsemé au loin, sur un bord irrégulier : on ne voit jamais où l'herbe s'arrête
            val edge = 0.80f + 0.12f * sin(a * 3f + 1f) + 0.08f * sin(a * 7f + 2f); val fade = ((edge - d / far) / 0.42f).coerceIn(0f, 1f)
            val gap = kotlin.math.abs(d - circle) / u; val k = (if (fade < r.nextFloat() * 0.8f) 0f else 0.35f + 0.65f * fade) * (0.35f + 0.65f * ((gap - clear * 0.4f) / clear).coerceIn(0f, 1f)) * (0.6f + 0.7f * r.nextFloat()) * (0.85f + 0.35f * sin(x * 0.7f) * sin(z * 0.6f + 1f)); val t = r.nextFloat(); val o0 = i * 8
            o[o0] = x; o[o0 + 1] = z; o[o0 + 2] = tall * k; o[o0 + 3] = a * 7f; for (c in 0..2) o[o0 + 4 + c] = rgb(low, 16 - c * 8) + (rgb(high, 16 - c * 8) - rgb(low, 16 - c * 8)) * t }
        return o
    }
}
/** Arbres découpés : [kinds] plantes côte à côte dans une image, une sur deux retournée ; hautes de [tall] tailles, posées en couronne. */
internal class Cards(val count: Int, val tall: Float, val from: Float, val to: Float, val kinds: Int = 2, val ratio: Float = 1f) {
    fun sow(u: Float): FloatArray { val r = java.util.Random(33); val o = FloatArray(count * 8)
        for (i in 0 until count) { val a = 2 * PI.toFloat() * (i + 0.7f * r.nextFloat()) / count; val d = u * (from + (to - from) * r.nextFloat()); val o0 = i * 8; o[o0] = d * cos(a); o[o0 + 1] = d * sin(a); o[o0 + 2] = tall * u * (0.7f + 0.6f * r.nextFloat()); o[o0 + 3] = -a + PI.toFloat() / 2 + PI.toFloat() + 0.5f * (r.nextFloat() - 0.5f); o[o0 + 4] = (i % kinds).toFloat(); o[o0 + 5] = 0f; o[o0 + 6] = -0.02f * u; o[o0 + 7] = if (i % 4 < 2) ratio else -ratio }
        return o }
}

/**
 * Un morceau de pays : son panorama, son sol, son soleil. Les distances ([edge], décor) se comptent en tailles d'animal, pour
 * que le manchot et l'éléphant aient chacun un décor à leur mesure. [air] : couleur et épaisseur de l'air.
 */
internal class Place(
    val pano: String, val ground: String?, val horizon: Float, val sunTurn: Float, val sunUp: Float, val sunCol: FloatArray, val sky: Float, val expo: Float, val air: FloatArray,
    val tiles: Float = 3f, val relief: Float = 2.2f, val wet: Float = 0f, val tint: FloatArray = floatArrayOf(1f, 1f, 1f), val edge: Float = 6f, val bumps: Float = 0.05f, val water: Boolean = false, val blur: Float = 0.8f,
    val grass: Grass? = null, val things: List<Pair<String, List<Spot>>> = emptyList(), val card: String? = null, val cards: Cards? = null,
    val motes: Float = 0f, val moteSize: Float = 0.004f, val moteCol: FloatArray = floatArrayOf(1f, 0.9f, 0.7f), val drift: FloatArray = floatArrayOf(0.004f, 0.002f, 0f)
) {
    companion object {
        private fun rgb(r: Float, g: Float, b: Float) = floatArrayOf(r, g, b)
        private fun air(r: Float, g: Float, b: Float, d: Float) = floatArrayOf(r, g, b, d)
        val SAVANNA = Place("p_savanna", "g_savanna", 0.65f, 0.9f, 0.62f, rgb(2.6f, 2.25f, 1.75f), 1.0f, 0.92f, air(0.62f, 0.62f, 0.58f, 0.011f), tiles = 1.7f, relief = 1.4f, tint = rgb(0.76f, 0.75f, 0.72f), grass = Grass(12000, 0.32f, 0x7A7440, 0xC9B67E, blades = 15, spread = 1.7f, width = 0.022f), card = "c_acacia", cards = Cards(5, 1.7f, 4.1f, 5.4f), motes = 0.4f)
        val KOPJE = Place("p_kopje", "g_savanna", 0.68f, 0.95f, 0.55f, rgb(2.35f, 2.0f, 1.55f), 0.95f, 0.88f, air(0.62f, 0.60f, 0.55f, 0.012f), tiles = 1.9f, relief = 1.4f, tint = rgb(0.80f, 0.78f, 0.74f), grass = Grass(12000, 0.18f, 0x7A7240, 0xC9B47A, blades = 15, spread = 1.7f, width = 0.024f), motes = 0.5f)
        val ICE = Place("p_ice", "g_ice", 0.58f, 0.8f, 0.42f, rgb(1.9f, 1.6f, 1.45f), 0.95f, 0.88f, air(0.72f, 0.74f, 0.86f, 0.05f), tiles = 2.2f, relief = 2.6f, bumps = 0.035f, motes = 0.8f, moteSize = 0.005f, moteCol = rgb(1f, 1f, 1f), drift = floatArrayOf(0.03f, -0.02f, 0.01f))
        val ANTARCTIC = Place("p_antarctic", "g_antarctic", 0.57f, 0.9f, 0.55f, rgb(2.1f, 1.95f, 1.75f), 0.90f, 0.86f, air(0.60f, 0.70f, 0.84f, 0.04f), tiles = 2.2f, relief = 2.6f, bumps = 0.035f, motes = 0.5f, moteSize = 0.004f, moteCol = rgb(1f, 1f, 1f), drift = floatArrayOf(0.05f, -0.01f, 0.01f))
        val JUNGLE = Place("p_jungle", "g_jungle", 0.68f, 0.7f, 1.0f, rgb(2.0f, 1.9f, 1.5f), 1.45f, 1.0f, air(0.44f, 0.52f, 0.44f, 0.035f), tiles = 2.2f, relief = 1.8f, wet = 0.08f, tint = rgb(0.62f, 0.68f, 0.60f), grass = Grass(9000, 0.22f, 0x2C4A1C, 0x6F8E40, blades = 13, spread = 1.6f, width = 0.035f, clear = 0.9f), motes = 0.6f)
        val RIVER = Place("p_river", "g_river", 0.59f, 0.7f, 0.75f, rgb(2.5f, 2.15f, 1.65f), 0.85f, 0.92f, air(0.62f, 0.62f, 0.58f, 0.012f), tiles = 1.6f, relief = 3.2f, wet = 0.12f, tint = rgb(0.74f, 0.72f, 0.68f), bumps = 0.02f, edge = 3.4f, grass = Grass(5200, 0.26f, 0x59622E, 0xA8A35C, blades = 14, spread = 1.1f, width = 0.026f, clear = 1.3f), motes = 0.4f)
        val MEADOW = Place("p_meadow", "g_meadow", 0.46f, 0.8f, 0.80f, rgb(2.4f, 2.2f, 1.75f), 0.90f, 0.90f, air(0.55f, 0.64f, 0.70f, 0.012f), tiles = 2.4f, tint = rgb(0.86f, 0.80f, 0.92f), grass = Grass(14000, 0.19f, 0x46591F, 0x97A45A, blades = 15, spread = 1.8f, width = 0.024f), motes = 0.5f)
        val CRETACEOUS = Place("p_cretaceous", "g_cretaceous", 0.63f, 0.8f, 0.62f, rgb(2.5f, 2.15f, 1.6f), 0.85f, 0.90f, air(0.64f, 0.64f, 0.60f, 0.016f), tiles = 2.4f, relief = 2.6f, grass = Grass(9500, 0.50f, 0x46561F, 0x8FA04A, blades = 14, spread = 1.7f, width = 0.05f, lean = 0.9f, clear = 0.7f), motes = 0.5f)
        val AERIAL = Place("p_aerial", null, 0.5f, 0.7f, 0.80f, rgb(2.5f, 2.3f, 1.95f), 1.0f, 0.90f, air(0.6f, 0.7f, 0.82f, 0.01f), blur = 0.5f)
        val OCEAN = Place("p_ocean", null, 0.45f, 0.35f, 1.15f, rgb(1.0f, 1.75f, 2.0f), 2.1f, 1.0f, air(0.01f, 0.11f, 0.28f, 0.14f), water = true, blur = 0.3f, motes = 0.8f, moteSize = 0.004f, moteCol = rgb(0.6f, 0.85f, 0.95f), drift = floatArrayOf(0.004f, -0.006f, 0.002f))
        val REEF = Place("p_reef", "g_reef", 0.42f, 0.4f, 1.1f, rgb(1.7f, 1.9f, 1.75f), 0.8f, 0.86f, air(0.10f, 0.48f, 0.55f, 0.045f), tiles = 2.6f, tint = rgb(0.60f, 0.63f, 0.64f), relief = 2.4f, bumps = 0.06f, water = true, blur = 0.3f, motes = 0.6f, moteSize = 0.004f, moteCol = rgb(0.8f, 0.95f, 0.95f), drift = floatArrayOf(0.005f, -0.005f, 0.002f))
        val HALL = Place("p_hall", "g_hall", 0.6f, 0.6f, 0.95f, rgb(2.2f, 2.1f, 1.95f), 1.15f, 0.78f, air(0.6f, 0.58f, 0.55f, 0.002f), tiles = 0.45f, relief = 0.12f, wet = 0.5f, bumps = 0f, edge = 9f, blur = 0.5f)
    }
}
