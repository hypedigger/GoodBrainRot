package com.goodbrainrot.app.ui.body

import com.goodbrainrot.app.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// « Le voyage dans le corps » : le chemin et les étapes. Aucun dessin ici.
// Tout le corps est un seul long couloir : [s] est la distance parcourue depuis les dents de devant. L'ordre est le vrai
// (bouche, œsophage, estomac, intestin, sang, cœur, poumons, puis le sang neuf jusqu'au cerveau) ; les longueurs et les
// tailles sont celles d'un jouet.
// ===========================================================================

/** Les étapes. [s] : où s'arrête le sous-marin ; [note] : la petite note du lieu. */
internal enum class Place(val s: Float, val note: Double, val nameRes: Int, val sayRes: Int) {
    MOUTH(5.0f, 523.25, R.string.body_mouth, R.string.body_say_mouth),
    THROAT(27f, 587.33, R.string.body_throat, R.string.body_say_throat),
    STOMACH(57f, 329.63, R.string.body_stomach, R.string.body_say_stomach),
    INTESTINE(93f, 392.0, R.string.body_intestine, R.string.body_say_intestine),
    BLOOD(131f, 659.26, R.string.body_blood, R.string.body_say_blood),
    HEART(162f, 196.0, R.string.body_heart, R.string.body_say_heart),
    LUNGS(222f, 440.0, R.string.body_lungs, R.string.body_say_lungs),
    BRAIN(276f, 783.99, R.string.body_brain, R.string.body_say_brain);
    val next: Place get() = entries[(ordinal + 1) % entries.size]
}

internal object BodyTrip {
    // ---- limites des lieux, le long du chemin (les mêmes que dans BodyShaders)
    const val HEART_S = 178f
    /** Entrée du cœur : le couloir s'y resserre. */
    const val DOOR = 182f
    const val VALVE = 204f
    /** Le cerveau entier, au milieu de la tête ; on le regarde depuis l'étape. */
    const val BRAIN_S = 290f
    const val END = 300f

    fun cx(s: Float) = 2.2f * sin(s * 0.045f) + 1.1f * sin(s * 0.11f + 1.3f)
    fun cy(s: Float) = 1.6f * sin(s * 0.037f + 0.7f) + 0.8f * sin(s * 0.093f)
    private fun step(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
    fun bell(s: Float, a: Float, b: Float, k: Float) = step(a - k, a + k, s) * (1 - step(b - k, b + k, s))

    /** Parts des lieux en [s] : bouche, œsophage, estomac, intestin, sang, poitrine, cœur, poumons, cerveau. */
    fun zones(s: Float, o: FloatArray) {
        o[0] = 1 - step(13f, 19f, s); o[1] = bell(s, 16f, 50f, 3f); o[2] = bell(s, 50f, 80f, 4f); o[3] = bell(s, 80f, 122f, 3f)
        o[4] = bell(s, 122f, 152f, 2.5f) + bell(s, 206f, 216f, 3f) + bell(s, 246f, 266f, 3f) + step(333f, 339f, s)
        o[5] = bell(s, 152f, 182f, 1.2f) ; o[6] = bell(s, 183f, 205f, 2f); o[7] = bell(s, 216f, 246f, 3f); o[8] = bell(s, 266f, 336f, 3f)
    }
    private val WIDTH = floatArrayOf(4.4f, 2.5f, 7.2f, 3.3f, 3.6f, 10.5f, 5.6f, 6.2f, 8.2f)
    /** Largeur moyenne du couloir, sans plis ni vagues. */
    fun radius(s: Float): Float { val z = FloatArray(9); zones(s, z); var a = 0f; var b = 0f; for (i in 0..8) { a += z[i] * WIDTH[i]; b += z[i] }; return a / b.coerceAtLeast(1e-3f) * (1 - 0.62f * bell(s, 181.2f, 184f, 0.9f)) }

    /** Repère du chemin en [s] : centre, direction, haut, droite (12 nombres). */
    fun frame(s: Float, o: FloatArray) {
        val e = 0.05f; var tx = cx(s + e) - cx(s - e); var ty = cy(s + e) - cy(s - e); var tz = -2 * e; val l = sqrt(tx * tx + ty * ty + tz * tz); tx /= l; ty /= l; tz /= l
        var ux = -tx * ty; var uy = 1 - ty * ty; var uz = -tz * ty; val m = sqrt(ux * ux + uy * uy + uz * uz); ux /= m; uy /= m; uz /= m
        o[0] = cx(s); o[1] = cy(s); o[2] = -s; o[3] = tx; o[4] = ty; o[5] = tz; o[6] = ux; o[7] = uy; o[8] = uz
        o[9] = ty * uz - tz * uy; o[10] = tz * ux - tx * uz; o[11] = tx * uy - ty * ux
    }

    /** Le voyage de [a] à [b], à l'instant [u] (0..1) : départ et arrivée en douceur, vitesse presque égale entre les deux. */
    fun ride(a: Float, b: Float, u: Float): Float { val t = u.coerceIn(0f, 1f); val k = t * t * t * (t * (t * 6 - 15) + 10); return a + (b - a) * (0.35f * k + 0.65f * step(0f, 1f, t)) }
    fun seconds(a: Float, b: Float) = (3.2f + kotlin.math.abs(b - a) * 0.13f).coerceAtMost(12f)

    /** Le battement à l'instant [t] (en battements) : « boum-boum », 0 au repos, 1 bien serré. */
    fun beat(t: Float): Float { val x = t - kotlin.math.floor(t); fun hump(c: Float, w: Float): Float { val d = (x - c) / w; return if (d > -1f && d < 1f) 0.5f + 0.5f * cos(d * PI.toFloat()) else 0f }
        return (hump(0.16f, 0.15f) + 0.55f * hump(0.42f, 0.15f)).coerceAtMost(1f) }

    /** Les deux bruits du cœur, au début de chaque contraction (en battements). */
    const val LUB = 0.05f; const val DUB = 0.33f
    /** Le battement est-il passé par [mark] entre [a] et [b] ? */
    fun struck(a: Float, b: Float, mark: Float) = kotlin.math.floor(b - mark) > kotlin.math.floor(a - mark)

    /** Sang sombre avant les poumons, vermeil après : 0 → 1. */
    fun fresh(s: Float) = step(222f, 240f, s)
    fun complete(seen: Set<String>) = Place.entries.all { it.name in seen }
}
