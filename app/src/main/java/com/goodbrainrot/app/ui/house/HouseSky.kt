package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.ui.mascot.MascotGeo.smooth
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Le tour de la maison par les airs : la machine monte au-dessus de sa place, passe devant la maison, revient par derrière et
 * se repose exactement d'où elle est partie. Du calcul pur ; les trois machines suivent le même chemin.
 */
internal object HouseSky {
    const val RISE = 1.7f; const val LOOP = 13f; const val LAND = 2.0f; const val TOTAL = RISE + LOOP + LAND
    private const val P = PI.toFloat()
    /** Le milieu de la boucle, sa demi-largeur ; à quelle distance elle passe devant et derrière la maison. */
    private const val CX = 0.3f; private const val WIDE = 9.2f; private const val FRONT = 3.0f; private const val BACK = 3.4f
    /** Ce qu'elle monte au-dessus de sa place, puis encore, en chemin. */
    const val UP = 1.25f; const val MORE = 1.9f

    /**
     * Après [t] secondes, partie de ([x0], [y0], [z0]) où elle regarde vers [rest] (radians ; 0 vers la droite, sens inverse des
     * aiguilles vu d'en haut) : o = x, y, z, cap, élan (0 à 1). Faux quand c'est fini.
     */
    fun at(t: Float, x0: Float, y0: Float, z0: Float, rest: Float, o: FloatArray): Boolean {
        if (t < 0f || t >= TOTAL) { o[0] = x0; o[1] = y0; o[2] = z0; o[3] = rest; o[4] = 0f; return false }
        val s = ((t - RISE) / LOOP).coerceIn(0f, 1f); val a = 2f * P * s - 0.8f * sin(2f * P * s); val sn = sin(a); val cs = cos(a)
        // près de sa place, elle suit la boucle de loin ; ailleurs, la boucle seule
        val w = 1f - smooth(s / 0.16f) + smooth((s - 0.84f) / 0.16f); val deep = if (sn > 0f) FRONT else BACK
        val lx = CX - WIDE * cs; val lz = deep * sn
        o[0] = lx + (x0 - lx) * w; o[2] = lz + (z0 - lz) * w
        o[1] = y0 + UP * smooth(t / RISE) * smooth((TOTAL - t) / LAND) + MORE * (0.5f - 0.5f * cs)
        // elle regarde où elle va ; un tour complet la ramène dans sa première position
        var h = atan2(-deep * cs, WIDE * sn); if (a > P && h < 0f) h += 2f * P
        val home = if (s < 0.5f) rest else rest + 2f * P
        o[3] = h + (home - h) * w; o[4] = smooth(s / 0.14f) * smooth((1f - s) / 0.14f)
        return true
    }
}
