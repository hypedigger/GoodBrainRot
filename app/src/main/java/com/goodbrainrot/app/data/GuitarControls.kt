package com.goodbrainrot.app.data

import com.goodbrainrot.app.audio.AmpEffect

/** Un bouton dessiné sur la caisse : son effet, et sa position quand l'enfant n'y a pas encore touché. */
class GuitarKnob(val effect: AmpEffect, val start: Float)

/** Ce qui se tourne et se bascule sur chaque guitare. Sans micro, pas de bouton : la folk et le ukulélé n'en ont pas. */
class GuitarControls(val knobs: List<GuitarKnob>, val lever: Boolean) {
    companion object {
        private val NONE = GuitarControls(emptyList(), false)
        private val ALL = mapOf(
            "pop" to GuitarControls(listOf(GuitarKnob(AmpEffect.SHINE, 0.45f), GuitarKnob(AmpEffect.ECHO, 0f)), true),
            "blues" to GuitarControls(listOf(GuitarKnob(AmpEffect.TREMOLO, 0f), GuitarKnob(AmpEffect.DRIVE, 0.30f)), false),
            "rock" to GuitarControls(listOf(GuitarKnob(AmpEffect.DRIVE, 0.55f), GuitarKnob(AmpEffect.WAH, 0f)), true),
            "metal" to GuitarControls(listOf(GuitarKnob(AmpEffect.DRIVE, 0.90f)), false),
            "psyche" to GuitarControls(listOf(GuitarKnob(AmpEffect.SWIRL, 0.60f), GuitarKnob(AmpEffect.ECHO, 0.50f)), true),
            "bass" to GuitarControls(listOf(GuitarKnob(AmpEffect.DRIVE, 0f), GuitarKnob(AmpEffect.WAH, 0f)), false)
        )
        fun of(typeId: String): GuitarControls = ALL[typeId] ?: NONE
    }
}
