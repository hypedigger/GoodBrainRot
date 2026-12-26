package com.goodbrainrot.app.ui

import kotlin.math.max
import kotlin.math.min

/**
 * La finesse de l'image choisie dans les options, lue par tous les jeux en 3D.
 * Mollo : un peu moins fin et moins d'effets, tout de suite, pour une tablette lente. Normal : chaque jeu s'adapte à l'appareil.
 * HD : tout au maximum, et rien ne redescend. Ce que l'appareil a appris de lui-même n'est gardé qu'en Normal.
 */
internal object Quality {
    const val LIGHT = 0; const val NORMAL = 1; const val FINE = 2
    @Volatile var choice = NORMAL
    val auto: Boolean get() = choice == NORMAL
    val fine: Boolean get() = choice == FINE
    val light: Boolean get() = choice == LIGHT

    /** Palier d'un moteur dont [top] est le plus beau et 0 le plus léger. */
    fun tier(own: Int, top: Int = 3): Int = when (choice) { LIGHT -> min(own, 1); FINE -> top; else -> own }
    fun allows(tier: Int, top: Int = 3): Boolean = tier(tier, top) == tier
    /** Même chose quand 0 est le plus beau et [last] le plus léger ; [light] est le plus beau permis en Mollo. */
    fun level(own: Int, last: Int, light: Int = (last + 1) / 2): Int = when (choice) { LIGHT -> max(own, light); FINE -> 0; else -> own }
    /** Nombre de points calculés au plus, à partir de celui prévu pour Normal. */
    fun pixels(normal: Float): Float = when (choice) { LIGHT -> normal * 0.55f; FINE -> normal * 1.8f; else -> normal }
}
