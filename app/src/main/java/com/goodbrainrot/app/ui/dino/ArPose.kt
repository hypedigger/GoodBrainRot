package com.goodbrainrot.app.ui.dino

/**
 * D'où vient la position de la caméra. Toute la scène ne connaît que ceci : on peut brancher une autre source (un kit de
 * réalité augmentée, par exemple) sans rien changer d'autre.
 *
 * Repère : mètres, sol à y = 0, y vers le haut. Tout est lu et appelé sur le fil de rendu, sauf [start] et [stop].
 *
 * Pourquoi pas ARCore (étude de décembre 2026) : son kit est facultatif et marche en gros sans réseau, mais ses binaires ne
 * sont pas libres et, d'après sa propre page « Data safety », il relève TOUJOURS des identifiants et des données d'usage,
 * sans réglage pour l'empêcher. L'appli promet l'inverse. [SensorPose] n'utilise que le téléphone lui-même.
 */
internal interface ArPose {
    fun start()
    fun stop()
    /** Quelque chose est-il posé au sol ? (tant que non, la source peut remettre son échelle à neuf) */
    fun hold(placed: Boolean) {}
    /** Met à jour [view], [eye] et [fov] pour l'image à dessiner, dans une vue de [w] x [h] points. Faux : pas encore prêt. */
    fun update(dt: Float, w: Int, h: Int): Boolean
    /** Monde -> œil (4x4, colonnes à la suite) ; position de l'œil ; ouverture verticale en degrés. */
    val view: FloatArray
    val eye: FloatArray
    val fov: Float
    /** Confiance dans les déplacements, 0..1 (0 : on ne sait que tourner la tête). */
    val trust: Float
    /** Lumière de la pièce : rouge, vert, bleu (1 = jour ordinaire) ; puis la couleur moyenne du sol. */
    val light: FloatArray
}

/** Où le rayon qui passe par ce point de l'écran (0..1, y vers le bas) touche le plan de hauteur [level]. Faux : jamais. */
internal fun touch(view: FloatArray, eye: FloatArray, fov: Float, aspect: Float, sx: Float, sy: Float, level: Float, out: FloatArray): Boolean {
    ray(view, fov, aspect, sx, sy, out); if (out[1] > -0.02f && eye[1] > level) return false
    val t = (level - eye[1]) / out[1]; if (t <= 0f || t.isNaN()) return false
    out[0] = eye[0] + out[0] * t; out[1] = level; out[2] = eye[2] + out[2] * t; return true
}
/** Direction (normée) du rayon qui passe par ce point de l'écran. */
internal fun ray(view: FloatArray, fov: Float, aspect: Float, sx: Float, sy: Float, out: FloatArray) {
    val k = kotlin.math.tan(fov * 0.5f * RAD); val x = (sx * 2f - 1f) * k * aspect; val y = (1f - sy * 2f) * k; val l = kotlin.math.sqrt(x * x + y * y + 1f)
    // (les lignes de la vue sont les axes de l'œil)
    for (i in 0..2) out[i] = (view[i * 4] * x + view[i * 4 + 1] * y - view[i * 4 + 2]) / l
}
