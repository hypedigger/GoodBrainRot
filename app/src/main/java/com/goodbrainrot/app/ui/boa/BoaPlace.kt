package com.goodbrainrot.app.ui.boa

import com.goodbrainrot.app.ui.broom.Kind

/**
 * Un lieu du voyage : la lumière, la couleur du sol, ce qui pousse et ce qui tombe du ciel. Couleurs de lumière en linéaire.
 * [sand] : ce que devient la couleur du sable ; [snow] : part de neige (sur tout ce qui regarde le ciel) ; [lamp] : couleur des lanternes ;
 * [lit] : lanternes allumées ; [hi] : teinte des clairs dans l'image finale ; [moss] : teinte de la mousse et des herbes.
 */
internal class BoaPlace(
    val id: String, val garden: () -> Garden, val key: FloatArray, val keyC: FloatArray, val sky: FloatArray, val gnd: FloatArray, val sand: FloatArray, val snow: Float, val lamp: FloatArray, val lit: Boolean, val hi: FloatArray, val bg: FloatArray, val fade: Int, val moss: Int,
    /** Le feuillage de l'arbre (rien : branches nues), les feuilles au sol et dans l'air, leurs couleurs. */
    val crown: Kind?, val fall: Kind?, val tints: IntArray, val leafSize: Float, val thick: Float, val litter: Int, val bushes: IntArray, val flies: Int, val flakes: Int) {
    companion object {
        private fun f(vararg v: Float) = v
        /** Le jardin de sable, soleil bas d'automne. */
        val SAND = BoaPlace("sand", Garden::first, f(-0.60f, 0.72f, -0.36f), f(2.30f, 1.90f, 1.42f), f(0.34f, 0.36f, 0.43f), f(0.24f, 0.18f, 0.13f), f(1f, 1f, 1f), 0f, f(1.5f, 0.78f, 0.30f), false, f(1.04f, 1f, 0.93f), f(0.10f, 0.09f, 0.06f), 0x2B2018, 0xFFFFFF,
            BoaProps.leaf, BoaProps.leaf, BoaScene.REDS, 1f, 1f, 150, intArrayOf(0x333C22, 0x4E5030), 0, 0)
        /** La bambouseraie, au petit matin : un jour vert et doux, le sol humide. */
        val BAMBOO = BoaPlace("bamboo", Garden::bamboo, f(0.50f, 0.78f, -0.34f), f(2.20f, 2.04f, 1.56f), f(0.38f, 0.46f, 0.45f), f(0.17f, 0.18f, 0.12f), f(0.72f, 0.74f, 0.72f), 0f, f(1.5f, 0.82f, 0.32f), false, f(1.02f, 1.01f, 0.94f), f(0.05f, 0.08f, 0.04f), 0x1C2616, 0xD8F4C8,
            null, BoaProps.blade, intArrayOf(0x9C9A50, 0xB4A25A, 0x848A48, 0xC0A868), 1f, 1f, 170, intArrayOf(0x2C4420, 0x4A6430), 0, 0)
        /** La nuit : la lune bleue, un cerisier en fleur, les lanternes allumées. */
        val NIGHT = BoaPlace("night", Garden::night, f(-0.42f, 0.80f, -0.44f), f(0.66f, 0.84f, 1.28f), f(0.18f, 0.23f, 0.40f), f(0.10f, 0.12f, 0.20f), f(0.86f, 0.92f, 1.10f), 0f, f(2.5f, 1.18f, 0.40f), true, f(1.03f, 1f, 0.98f), f(0.02f, 0.03f, 0.07f), 0x0B1024, 0xB8C8E0,
            BoaProps.blossom, BoaProps.petal, intArrayOf(0xF6C6D2, 0xF2AFC2, 0xFADCE2, 0xEE9DB6), 0.80f, 1.5f, 260, intArrayOf(0x1E2A30, 0x2E3A3C), 14, 0)
        /** La neige : un soleil d'hiver, des ombres bleues, les derniers kakis sur l'arbre nu. */
        val SNOW = BoaPlace("snow", Garden::snow, f(-0.66f, 0.62f, -0.30f), f(1.12f, 0.95f, 0.78f), f(0.29f, 0.37f, 0.54f), f(0.22f, 0.26f, 0.34f), f(1f, 1f, 1f), 1f, f(0.75f, 0.34f, 0.10f), true, f(1.01f, 1f, 0.98f), f(0.20f, 0.24f, 0.32f), 0x3A4456, 0xE8DCC0,
            null, null, intArrayOf(0xB04A2A), 1f, 1f, 0, intArrayOf(0x2E3A2C, 0x46503C), 0, 120)
        val ALL = listOf(SAND, BAMBOO, NIGHT, SNOW)
    }
}
