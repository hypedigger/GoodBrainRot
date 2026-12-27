package com.goodbrainrot.app.ui.island

import com.goodbrainrot.app.BuildConfig
import java.util.Calendar
import kotlin.math.sqrt

// ===========================================================================
// L'heure qu'il est sur l'île aux jeux : l'horloge du téléphone donne la
// lumière (soleil, ciel, mer), les fenêtres allumées, les étoiles, la brume du
// matin, les oiseaux et les lucioles. Quelques heures sont réglées à la main,
// les autres glissent en douceur de l'une à la suivante. En plein jour (de
// 9 h 12 à 16 h 48) l'île est exactement celle d'avant.
// ===========================================================================

internal class IslandDay {
    /** Heure montrée (0..24). */
    var hour = 12f; private set
    private val v = NOON.copyOf()

    /** Chaque île a son air : 0 = la lumière ordinaire, 1 = celle de l'île aux merveilles (ciel lavande, lumière abricot). */
    @Volatile var mood = 0f
    operator fun get(k: Int): Float { val m = mood; return if (m <= 0f || k >= MOOD.size) v[k] else v[k] * (1f + (MOOD[k] - 1f) * m) }
    /** 0 en plein jour, 1 quand tout est allumé. */
    val lamp get() = v[LAMP]
    val stars get() = v[STARS]
    val mist get() = v[MIST]
    val birds get() = v[BIRDS]
    val flies get() = v[FLIES]
    val sun get() = v[SUN]
    val moon get() = v[MOON]
    val expo get() = v[EXPO]
    val cloud get() = v[CLOUD]

    /** Direction de la lumière : plus rasante le soir et le matin (les ombres cuites, elles, ne bougent pas). */
    var lx = IslandModel.LX; private set
    var ly = IslandModel.LY; private set
    var lz = IslandModel.LZ; private set

    /** Teinte à multiplier sur une image ou une couleur de jour (blanc en plein jour). */
    fun shade(k: Float = 1f): androidx.compose.ui.graphics.Color {
        fun c(n: Int) = 1f + (sqrt((get(KEY + n) * 0.6f + get(SKY + n)).coerceAtMost(1f)) - 1f) * k
        return androidx.compose.ui.graphics.Color(c(0), c(1), c(2))
    }
    fun color(k: Int, alpha: Float = 1f) = androidx.compose.ui.graphics.Color(get(k).coerceIn(0f, 1f), get(k + 1).coerceIn(0f, 1f), get(k + 2).coerceIn(0f, 1f), alpha)

    fun set(h: Float) {
        hour = ((h % 24f) + 24f) % 24f
        var i = 0
        while (i < HOURS.size - 2 && hour >= HOURS[i + 1]) i++
        val u = ((hour - HOURS[i]) / (HOURS[i + 1] - HOURS[i])).coerceIn(0f, 1f)
        val k = u * u * (3f - 2f * u)
        val a = LOOKS[i]; val b = LOOKS[i + 1]
        for (n in 0 until SIZE) v[n] = a[n] + (b[n] - a[n]) * k
        val y = IslandModel.LY * (1f - 0.42f * v[LOW])
        val l = sqrt(IslandModel.LX * IslandModel.LX + y * y + IslandModel.LZ * IslandModel.LZ)
        lx = IslandModel.LX / l; ly = y / l; lz = IslandModel.LZ / l
    }

    companion object {
        /** L'air au point [trip] du voyage : celui de l'île aux merveilles autour de la troisième île, l'ordinaire partout ailleurs. */
        fun moodAt(trip: Float) = (1f - kotlin.math.abs(trip - 2f)).coerceIn(0f, 1f)
        /** Heure imposée pour les essais (négatif : l'horloge du téléphone). Sans effet dans l'appli publiée. */
        @Volatile var forced = -1f
        /** Essais : heures qui passent par seconde, à partir de l'heure imposée (pour voir défiler la journée). */
        @Volatile var speed = 0f
        private val start = System.nanoTime()
        val racing get() = BuildConfig.DEBUG && forced >= 0f && speed > 0f

        fun now(): Float {
            if (BuildConfig.DEBUG && forced >= 0f) return (forced + speed * ((System.nanoTime() - start) / 1e9f)) % 24f
            val c = Calendar.getInstance()
            return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f + c.get(Calendar.SECOND) / 3600f
        }

        // rangs des réglages (les couleurs en prennent trois)
        const val KEY = 0; const val SKY = 3; const val GND = 6; const val EXPO = 9; const val CLOUD = 10; const val LOW = 11
        const val SEA = 12; const val TINT = 15; const val WSKY = 18; const val GLINT = 21
        const val LAMP = 24; const val STARS = 25; const val MIST = 26; const val BIRDS = 27; const val FLIES = 28
        const val TOP = 29; const val MID = 32; const val HAZE = 35; const val SUN = 38; const val MOON = 39
        const val SIZE = 40

        /** L'air de l'île aux merveilles : ce qui multiplie chaque réglage (dans l'ordre des rangs, jusqu'à HAZE compris). */
        private val MOOD = FloatArray(38) { 1f }.also { m ->
            fun put(k: Int, r: Float, g: Float, b: Float) { m[k] = r; m[k + 1] = g; m[k + 2] = b }
            put(KEY, 1.05f, 0.96f, 0.94f); put(SKY, 1.14f, 0.96f, 1.16f); put(GND, 1.12f, 0.94f, 1.40f)
            put(SEA, 0.92f, 0.62f, 1.0f); put(WSKY, 1.22f, 0.94f, 1.18f)
            put(TOP, 1.15f, 0.83f, 1.0f); put(MID, 1.08f, 0.89f, 1.0f); put(HAZE, 1.06f, 0.91f, 0.98f)
        }

        private val NOON = floatArrayOf(
            1.08f, 1.0f, 0.88f, 0.40f, 0.52f, 0.64f, 0.30f, 0.33f, 0.22f, 1.55f, 0.2f, 0f,
            0.30f, 0.74f, 0.78f, 1f, 1f, 1f, 0.40f, 0.52f, 0.64f, 2.2f, 2.13f, 1.98f,
            0f, 0f, 0f, 1f, 0f,
            0.561f, 0.827f, 0.925f, 0.749f, 0.906f, 0.945f, 0.914f, 0.969f, 0.953f, 0f, 0f)
        private val NIGHT = floatArrayOf(
            0.125f, 0.195f, 0.43f, 0.055f, 0.09f, 0.22f, 0.035f, 0.05f, 0.10f, 1.55f, 0.1f, 0f,
            0.07f, 0.21f, 0.38f, 0.075f, 0.10f, 0.22f, 0.10f, 0.15f, 0.36f, 0.22f, 0.27f, 0.38f,
            1f, 1f, 0f, 0f, 1f,
            0.055f, 0.09f, 0.26f, 0.10f, 0.17f, 0.40f, 0.20f, 0.32f, 0.56f, 0f, 1f)
        private val DAWN = floatArrayOf(
            0.60f, 0.46f, 0.50f, 0.27f, 0.31f, 0.48f, 0.17f, 0.18f, 0.20f, 1.55f, 0.12f, 1f,
            0.32f, 0.52f, 0.64f, 0.52f, 0.52f, 0.62f, 0.62f, 0.45f, 0.50f, 1.5f, 1.0f, 0.9f,
            0.55f, 0.25f, 0.75f, 0.4f, 0.1f,
            0.38f, 0.48f, 0.72f, 0.80f, 0.68f, 0.76f, 0.99f, 0.84f, 0.76f, 0.7f, 0.25f)
        private val MORNING = floatArrayOf(
            1.10f, 0.86f, 0.64f, 0.42f, 0.50f, 0.62f, 0.29f, 0.30f, 0.23f, 1.55f, 0.14f, 0.7f,
            0.36f, 0.70f, 0.75f, 0.92f, 0.90f, 0.90f, 0.66f, 0.62f, 0.60f, 2.4f, 1.9f, 1.4f,
            0f, 0f, 1f, 1f, 0f,
            0.55f, 0.76f, 0.90f, 0.88f, 0.88f, 0.87f, 1f, 0.94f, 0.85f, 0.7f, 0f)
        private val GOLD = floatArrayOf(
            1.32f, 0.86f, 0.46f, 0.42f, 0.44f, 0.54f, 0.32f, 0.27f, 0.19f, 1.5f, 0.18f, 0.8f,
            0.38f, 0.66f, 0.68f, 1.0f, 0.86f, 0.76f, 0.80f, 0.55f, 0.42f, 3.2f, 2.0f, 1.0f,
            0.12f, 0f, 0f, 1f, 0f,
            0.47f, 0.66f, 0.84f, 0.98f, 0.80f, 0.62f, 1f, 0.88f, 0.68f, 1f, 0f)
        private val SUNSET = floatArrayOf(
            1.12f, 0.50f, 0.30f, 0.36f, 0.31f, 0.50f, 0.25f, 0.18f, 0.21f, 1.5f, 0.14f, 1f,
            0.36f, 0.46f, 0.58f, 0.74f, 0.54f, 0.60f, 0.85f, 0.42f, 0.40f, 3.4f, 1.5f, 0.7f,
            0.65f, 0.05f, 0f, 0.7f, 0.25f,
            0.35f, 0.36f, 0.66f, 0.93f, 0.52f, 0.50f, 1f, 0.72f, 0.48f, 1f, 0f)
        private val DUSK = floatArrayOf(
            0.42f, 0.30f, 0.46f, 0.18f, 0.18f, 0.38f, 0.11f, 0.10f, 0.17f, 1.55f, 0.1f, 0.6f,
            0.20f, 0.32f, 0.50f, 0.30f, 0.27f, 0.42f, 0.36f, 0.24f, 0.42f, 1.0f, 0.7f, 0.7f,
            0.95f, 0.5f, 0f, 0.1f, 0.8f,
            0.15f, 0.18f, 0.44f, 0.42f, 0.30f, 0.54f, 0.78f, 0.48f, 0.56f, 0.15f, 0.5f)

        private val HOURS = floatArrayOf(0f, 5.2f, 6.3f, 7.4f, 9.2f, 16.8f, 18.4f, 19.5f, 20.4f, 21.3f, 24f)
        private val LOOKS = arrayOf(NIGHT, NIGHT, DAWN, MORNING, NOON, NOON, GOLD, SUNSET, DUSK, NIGHT, NIGHT)
    }
}
