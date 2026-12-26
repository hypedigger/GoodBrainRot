package com.goodbrainrot.app.ui.mascot

import com.goodbrainrot.app.ui.Quality

/**
 * L'économie des téléphones modestes : si l'image n'arrive pas à suivre pendant plus d'une seconde, la 3D calcule moins de
 * points, puis se contente du corps simple. Le palier atteint vaut pour toutes les vues, jusqu'à la fermeture de l'appli :
 * l'écran suivant part tout de suite à la bonne taille. Un à-coup isolé ne change rien.
 */
internal class Thrift {
    private var slow = 0f; private var count = -WARM

    /** Une image de plus, [real] secondes après la précédente ; vrai si le palier vient de changer. */
    fun tick(real: Float, calm: Boolean): Boolean {
        val normal = if (calm) 1f / 30f else 1f / 60f
        if (++count <= 0) { slow = normal; return false }                  // (les premières images, pendant que tout se prépare)
        slow += (real.coerceAtMost(normal * 4f) - slow) * 0.05f
        if (count < PATIENCE || slow < normal * 1.35f || level >= SCALE.lastIndex || Quality.fine) return false
        level++; count = -WARM; return true
    }

    companion object {
        private const val WARM = 40; private const val PATIENCE = 75
        /** Points calculés par point d'écran, dans chaque sens, à chaque palier. */
        private val SCALE = floatArrayOf(1f, 0.8f, 0.65f, 0.52f)
        @Volatile var level = 0
        val scale: Float get() = SCALE[Quality.level(level, SCALE.lastIndex, 1)]
        /** Le corps détaillé, seulement si l'appareil le porte. */
        val fine: Boolean get() = Quality.level(level, SCALE.lastIndex, 1) < 2
    }
}
