package com.goodbrainrot.app.ui.alive

/** La naissance d'une créature, toujours la même : elle ouvre l'œil, se découpe, tire sur le papier, se lève et salue. */
internal class Birth(private val scene: AliveScene) {
    var t = 0f; private set
    /** Elle est debout et a fini de saluer. */
    val over get() = t > END
    fun step(l: Life, dt: Float) {
        val was = t; t += dt; val at = { s: Float -> was < s && t >= s }
        if (at(0.7f)) l.lookAt(0f, 0f)
        if (at(1.5f)) l.lookAt(0.9f, 0.1f); if (at(2.0f)) l.lookAt(-0.9f, 0.1f); if (at(2.5f)) l.lookAt(0f, -0.3f)
        scene.cut = ((t - 1.6f) / 1.2f).coerceIn(0f, 1f)
        if (at(2.9f)) l.tug(); if (at(4.0f)) { l.rise(); l.lookFree() }
        scene.low = ((t - 3.4f) / 2.8f).coerceIn(0f, 1f); scene.follow = 1f
        if (at(6.9f)) { l.lookAt(0f, 0.1f); l.wave(true) }; if (at(8.4f)) { l.wave(false); l.lookFree() }
    }
    companion object { const val END = 8.8f }
}
