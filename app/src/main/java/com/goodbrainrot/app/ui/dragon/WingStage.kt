package com.goodbrainrot.app.ui.dragon

internal class WingStage {
    @Volatile var land: Land? = null
    val eye = Vec(); val look = Vec(); val up = Vec().set(0f, 1f, 0f); var fov = 55f
    var clock = 0f; var fade = 0f; var fadeTone = 1f
    val fires = FloatArray(32)
    val sprites = Sprites(1600)
    /** Éclair dans les nuages : couleur, force. */
    val flash = FloatArray(4)
    @Volatile var beast: Beast? = null; var dragon: Flight? = null; var look1 = 0
}
