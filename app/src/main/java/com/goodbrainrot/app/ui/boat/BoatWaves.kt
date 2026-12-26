package com.goodbrainrot.app.ui.boat

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * La houle du lagon : somme de vagues de Gerstner. Les MÊMES constantes servent au shader de l'eau
 * (le texte GLSL est généré ici) et à la simulation, pour que le bateau, les bouées et l'écume montent et
 * descendent exactement avec la surface dessinée.
 */
internal object BoatWaves {
    // longueur d'onde (m), amplitude (m), direction (degrés)
    private val DEF = floatArrayOf(
        27f, 0.30f, 20f,
        16f, 0.19f, 115f,
        9.2f, 0.105f, -48f,
        5.1f, 0.056f, 200f,
        3.1f, 0.028f, 75f
    )
    const val N = 5
    /** Cambrure totale (crêtes pincées, creux arrondis). */
    private const val STEEP = 0.62f
    private const val SPEED = 0.85f   // houle un peu ralentie : lagon calme

    /** Force de la houle du circuit en cours (1 = lagon) : la même pour la simulation et pour l'eau dessinée. */
    @Volatile var swell = 1f

    private val kx = FloatArray(N); private val kz = FloatArray(N)
    private val amp = FloatArray(N); private val om = FloatArray(N)
    private val qax = FloatArray(N); private val qaz = FloatArray(N)

    init {
        for (i in 0 until N) {
            val l = DEF[i * 3]; val a = DEF[i * 3 + 1]; val d = DEF[i * 3 + 2] * PI.toFloat() / 180f
            val k = 2f * PI.toFloat() / l
            kx[i] = k * cos(d); kz[i] = k * sin(d)
            amp[i] = a; om[i] = sqrt(9.81f * k) * SPEED
            val qa = STEEP / (k * N)           // Q·A
            qax[i] = qa * cos(d); qaz[i] = qa * sin(d)
        }
    }

    /** Hauteur de l'eau en (x, z) à l'instant t. */
    fun height(x: Float, z: Float, t: Float): Float {
        var h = 0f
        for (i in 0 until N) h += amp[i] * sin(kx[i] * x + kz[i] * z - om[i] * t)
        return h * swell
    }

    /** Pente de l'eau : dh/dx. */
    fun slopeX(x: Float, z: Float, t: Float): Float {
        var g = 0f
        for (i in 0 until N) g += kx[i] * amp[i] * cos(kx[i] * x + kz[i] * z - om[i] * t)
        return g * swell
    }

    /** Pente de l'eau : dh/dz. */
    fun slopeZ(x: Float, z: Float, t: Float): Float {
        var g = 0f
        for (i in 0 until N) g += kz[i] * amp[i] * cos(kx[i] * x + kz[i] * z - om[i] * t)
        return g * swell
    }

    private fun f(v: Float): String = String.format(java.util.Locale.US, "%.6f", v)

    /** Fonction GLSL « vec3 gbrWave(vec2 p, float fade, out vec3 n) » : déplacement + normale (uTime requis). */
    fun glsl(swell: Float = 1f): String {
        val sb = StringBuilder()
        sb.append("vec3 gbrWave(vec2 p, float fade, out vec3 n) {\n")
        sb.append("  fade *= ${f(swell)};\n")
        sb.append("  vec3 d = vec3(0.0); vec2 g = vec2(0.0); float ny = 0.0; float ph; float s; float c;\n")
        for (i in 0 until N) {
            sb.append("  ph = dot(p, vec2(${f(kx[i])}, ${f(kz[i])})) - ${f(om[i])} * uTime; s = sin(ph); c = cos(ph);\n")
            sb.append("  d += vec3(${f(qax[i])} * c, ${f(amp[i])} * s, ${f(qaz[i])} * c); g += vec2(${f(kx[i] * amp[i])}, ${f(kz[i] * amp[i])}) * c; ny += ${f(STEEP / N)} * s;\n")
        }
        sb.append("  d *= fade; n = normalize(vec3(-g.x * fade, 1.0 - ny * fade, -g.y * fade));\n  return d;\n}\n")
        return sb.toString()
    }
}
