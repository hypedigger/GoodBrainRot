package com.goodbrainrot.app.ui.run

import com.goodbrainrot.app.ui.broom.lerp

// ===========================================================================
// La course — LE réglage de la peur. Un seul nombre à changer : tout ce qui rend le dinosaure plus ou moins effrayant en découle.
// ===========================================================================
internal object RunFear {
    /** 0 : bourru, presque bonhomme. 0,6 : celui des images montrées. 1 : terrible. */
    const val LEVEL = 0.6f

    private fun of(calm: Float, shown: Float, fierce: Float) = if (LEVEL < 0.6f) lerp(calm, shown, LEVEL / 0.6f) else lerp(shown, fierce, (LEVEL - 0.6f) / 0.4f)
    /** La lueur des yeux dans le noir. */
    val glow = of(0.55f, 1f, 1.5f)
    /** Jusqu'où la gueule s'ouvre quand il mord. */
    val jaws = of(0.40f, 0.95f, 1.15f)
    /** Le temps entre deux morsures dans le vide (s). */
    val pause = of(11f, 4.5f, 3f)
    /** À quelle distance devant le coureur il se tient : 1, celle des images ; plus grand, plus loin. */
    val away = of(1.25f, 1f, 0.85f)
    /** Le poids de ses pas : la secousse de l'image et les cailloux qui tombent. */
    val weight = of(0.5f, 1f, 1.3f)
    /** L'arcade froncée : de combien les paupières mordent sur l'œil. */
    val frown = of(-0.30f, -0.13f, -0.06f)
}
