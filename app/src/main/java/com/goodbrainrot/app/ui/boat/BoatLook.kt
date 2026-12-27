package com.goodbrainrot.app.ui.boat

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * La lumière d'un circuit : un seul soleil chaud, des ombres fraîches, un ciel, une eau et des sols. Les couleurs sont
 * écrites en dur dans les shaders du circuit au moment où on les compile : rien de plus à calculer par image.
 */
internal class BoatLook(
    /** Direction du soleil : cap (degrés, 0 = +Z, 90 = +X) et hauteur au-dessus de l'horizon. */
    azimuth: Float, elevation: Float,
    val sunCol: FloatArray, val ambLow: FloatArray, val ambHigh: FloatArray,
    val skyLow: FloatArray, val skyHigh: FloatArray, val glow: FloatArray, val cloud: FloatArray, val cloudShade: FloatArray,
    val fog: FloatArray, val fogK: Float,
    val deep: FloatArray, val mid: FloatArray, val shallow: FloatArray, val bottom: FloatArray,
    /** Couleur moyenne des berges, pour leur reflet dans l'eau. */
    val bank: FloatArray,
    val sand: FloatArray, val grass: FloatArray, val rock: FloatArray,
    /** Hauteur de la houle, 1 = lagon. */
    val swell: Float = 1f,
    /** Lave : matières qui rougeoient, lumière orangée sur l'eau (écrites dans les shaders de ce circuit seulement). */
    val lava: Boolean = false
) {
    val sun = FloatArray(3).also {
        val a = azimuth * PI.toFloat() / 180f; val e = elevation * PI.toFloat() / 180f
        it[0] = sin(a) * cos(e); it[1] = sin(e); it[2] = cos(a) * cos(e)
    }
    companion object {
        fun c(r: Float, g: Float, b: Float) = floatArrayOf(r, g, b)
        fun glsl(v: FloatArray): String = String.format(java.util.Locale.US, "vec3(%.4f, %.4f, %.4f)", v[0], v[1], v[2])
        fun glsl(v: Float): String = String.format(java.util.Locale.US, "%.5f", v)

        /** Lagon : fin de matinée, lumière dorée, eau turquoise. */
        val LAGOON = BoatLook(
            48f, 38f, c(1.42f, 1.16f, 0.80f), c(0.38f, 0.42f, 0.44f), c(0.44f, 0.54f, 0.68f),
            c(0.90f, 0.92f, 0.90f), c(0.20f, 0.49f, 0.82f), c(1.0f, 0.88f, 0.62f), c(1.0f, 0.97f, 0.91f), c(0.76f, 0.81f, 0.89f),
            c(0.84f, 0.88f, 0.88f), 0.0017f,
            c(0.02f, 0.20f, 0.36f), c(0.02f, 0.41f, 0.55f), c(0.20f, 0.70f, 0.68f), c(0.93f, 0.85f, 0.66f),
            c(0.36f, 0.42f, 0.24f),
            c(0.94f, 0.80f, 0.56f), c(0.38f, 0.52f, 0.20f), c(0.58f, 0.56f, 0.52f)
        )
        /** Gorges : fin d'après-midi, soleil bas et cuivré, ombres violettes, eau vert de rivière. */
        val CANYON = BoatLook(
            118f, 33f, c(1.48f, 1.04f, 0.68f), c(0.40f, 0.35f, 0.40f), c(0.46f, 0.52f, 0.68f),
            c(0.98f, 0.86f, 0.68f), c(0.28f, 0.50f, 0.76f), c(1.0f, 0.74f, 0.42f), c(1.0f, 0.90f, 0.76f), c(0.80f, 0.66f, 0.66f),
            c(0.90f, 0.74f, 0.58f), 0.0024f,
            c(0.03f, 0.17f, 0.17f), c(0.06f, 0.33f, 0.30f), c(0.34f, 0.54f, 0.40f), c(0.78f, 0.60f, 0.40f),
            c(0.60f, 0.33f, 0.19f),
            c(0.82f, 0.62f, 0.42f), c(0.44f, 0.46f, 0.20f), c(0.72f, 0.46f, 0.31f), 0.62f
        )
        /** Glaces : aube polaire, soleil rose au ras de l'horizon, ombres bleues, eau pétrole. */
        val ICE = BoatLook(
            35f, 19f, c(1.36f, 0.88f, 0.70f), c(0.34f, 0.42f, 0.56f), c(0.46f, 0.56f, 0.78f),
            c(0.99f, 0.76f, 0.64f), c(0.30f, 0.45f, 0.72f), c(1.0f, 0.66f, 0.46f), c(1.0f, 0.82f, 0.78f), c(0.60f, 0.62f, 0.80f),
            c(0.86f, 0.74f, 0.76f), 0.0019f,
            c(0.02f, 0.13f, 0.24f), c(0.03f, 0.27f, 0.38f), c(0.22f, 0.56f, 0.64f), c(0.66f, 0.80f, 0.84f),
            c(0.62f, 0.68f, 0.80f),
            c(0.93f, 0.95f, 0.98f), c(0.95f, 0.97f, 1.0f), c(0.44f, 0.45f, 0.50f), 1.45f
        )
        /** Volcan : soir de cendre, soleil bas derrière la brume, eau bleu nuit, basalte mauve et noir. */
        val LAVA = BoatLook(
            282f, 27f, c(1.40f, 0.98f, 0.70f), c(0.42f, 0.36f, 0.40f), c(0.46f, 0.50f, 0.66f),
            c(0.84f, 0.60f, 0.53f), c(0.19f, 0.24f, 0.40f), c(1.0f, 0.62f, 0.38f), c(0.84f, 0.62f, 0.56f), c(0.36f, 0.32f, 0.42f),
            c(0.64f, 0.50f, 0.50f), 0.0019f,
            c(0.02f, 0.10f, 0.17f), c(0.04f, 0.22f, 0.30f), c(0.16f, 0.42f, 0.46f), c(0.36f, 0.33f, 0.33f),
            c(0.22f, 0.18f, 0.19f),
            c(0.17f, 0.16f, 0.175f), c(0.21f, 0.195f, 0.205f), c(0.25f, 0.235f, 0.26f), 1.0f, true
        )
    }
}
