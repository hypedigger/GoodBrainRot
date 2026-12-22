package com.goodbrainrot.app.ui.boat

import kotlin.math.max
import kotlin.math.min

// ===========================================================================
// « Turbo Glisse » — la glissade dirigée (commandes « manette »), sans rien d'Android : testée dans BoatDriftTest.
//
// Tant que Glisser est tenu, le côté de la glissade est verrouillé. La croix dose l'arc en continu :
//   vers l'intérieur : arc serré · rien : arc moyen · vers l'extérieur : arc très large, presque une ligne droite.
// On interpole la COURBURE (1 / rayon), pas le rayon : c'est ce qu'on ressent (vitesse à laquelle le nez tourne). Elle garde
// toujours le signe du côté choisi, donc la glissade ne peut pas s'inverser. L'arc ne se resserre pas avec le temps :
// une même position de la croix donne toujours le même arc, et on peut tenir la glissade aussi longtemps qu'on veut.
// ===========================================================================
internal object BoatDrift {
    /** Temps pour passer de neutre à plein côté (s) ; deux fois plus d'un côté à l'autre. */
    const val RAMP = 0.17f
    /** Charge du turbo : part gagnée (ou perdue) quand on resserre (ou élargit). */
    const val CHARGE_STEER = 0.25f

    /** Avance la commande [s] (-1 extérieur … +1 intérieur) vers [target], à vitesse constante : réponse dès la première image. */
    fun ramp(s: Float, target: Float, dt: Float): Float {
        val step = dt / RAMP
        return if (s < target) min(target, s + step) else max(target, s - step)
    }

    /** Courbure de l'arc (1/m, toujours > 0) pour la commande [s] ; [r0] : rayon au neutre, [kIn] et [kOut] : courbure à fond, en part du neutre. */
    fun curvature(s: Float, r0: Float, kIn: Float, kOut: Float): Float =
        (if (s >= 0f) 1f + (kIn - 1f) * s else 1f + (1f - kOut) * s).coerceAtLeast(0.02f) / r0

    /** Paliers de turbo gagnés par seconde ([levelT] : durée d'un palier au neutre). */
    fun chargeRate(s: Float, levelT: Float): Float = (1f + CHARGE_STEER * s) / max(levelT, 0.1f)

    /** Angle de travers (part de l'angle réglé) : le bateau se met plus en travers quand on resserre. */
    fun slewK(s: Float): Float = if (s >= 0f) 1f + 0.45f * s else 1f + 0.50f * s

    /**
     * Garde-fou : au-delà de ~50° de travers par rapport au chenal du côté de la glissade, la rotation se fond dans celle
     * du chenal (à ~83° elle la suit exactement). On ne part jamais à contresens, et la glissade n'est JAMAIS coupée.
     * [turnedIn] : angle déjà pris vers l'intérieur par rapport au chenal (rad). Rend la part de rotation à remplacer.
     */
    fun guard(turnedIn: Float): Float {
        val t = ((turnedIn - 0.90f) / 0.55f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
