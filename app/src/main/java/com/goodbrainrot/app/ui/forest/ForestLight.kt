package com.goodbrainrot.app.ui.forest

import com.goodbrainrot.app.ui.toy.ToyLight

/** Les heures du jour dans la forêt. À poser à chaque image, avant la caméra d'ombre (shadowBox). [away] : distance de l'œil au sujet. */
internal object ForestLight {
    /** Fin d'après-midi : un soleil bas et doré passe entre les troncs ; l'ombre est fraîche, un peu verte. */
    fun golden(l: ToyLight, away: Float) {
        l.set(l.keyDir, -0.62f, 0.62f, 0.34f); l.set(l.keyCol, 3.30f, 2.42f, 1.50f); l.set(l.sky, 0.36f, 0.54f, 0.62f); l.set(l.ground, 0.26f, 0.19f, 0.12f); l.set(l.rim, 4.4f, 2.9f, 1.5f); l.set(l.fog, 0.040f, 0.090f, 0.095f); l.fogK = 0.15f; l.fogStart = away + 2.2f; l.expo = 0.62f
        l.grade[0] = 0.55f; l.grade[1] = 0.34f; l.grade[2] = 1.06f; l.spotCol.fill(0f); l.set(l.fade, 0.16f, 0.22f, 0.17f)
    }
    /** Le jour s'en va : le ciel est violet, les lanternes prennent le relais (la scène place les siennes avec light.spot). */
    fun dusk(l: ToyLight, away: Float) {
        golden(l, away); l.set(l.keyDir, -0.50f, 0.68f, 0.44f); l.set(l.keyCol, 2.35f, 1.44f, 0.80f); l.set(l.sky, 0.25f, 0.24f, 0.46f); l.set(l.ground, 0.17f, 0.11f, 0.17f); l.set(l.rim, 1.7f, 1.5f, 3.9f); l.set(l.fog, 0.050f, 0.040f, 0.115f); l.fogK = 0.17f; l.expo = 0.66f
    }
    /** Couleur d'une lanterne de papier, pour light.spot. */
    val LANTERN = floatArrayOf(3.0f, 1.45f, 0.48f)
    /** Dans une maison de bois : le jour entre par la fenêtre, à gauche ; [lamp] de 0 (éteinte) à 1. */
    fun indoor(l: ToyLight, away: Float, lamp: Float) {
        golden(l, away); l.set(l.keyDir, -0.60f, 0.60f, 0.53f); l.set(l.keyCol, 2.20f, 1.66f, 1.14f); l.set(l.sky, 0.30f, 0.30f, 0.42f); l.set(l.ground, 0.26f, 0.16f, 0.12f); l.set(l.rim, 0.55f, 0.44f, 0.40f); l.fogK = 0f; l.expo = 0.60f; l.grade[2] = 0.98f; l.grade[1] = 0.42f
        val q = 0.20f + 0.80f * lamp; for (i in 0..2) { l.keyCol[i] *= q; l.sky[i] *= q * (if (i == 2) 1f + 0.35f * (1f - lamp) else 1f); l.ground[i] *= q; l.rim[i] *= q }
    }
}
