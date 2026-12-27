package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.audio.Sfx

/** Les bruits des gestes dans la maison, choisis à l'oreille avec le propriétaire : un souffle d'air doux d'une pièce à l'autre, un petit coup de bois sous le doigt. */
internal object HouseSounds {
    const val AIR = "sl_swoosh_1"
    val WOOD = arrayOf("ma_wood_1", "ma_wood_2", "ma_wood_3")
    private var turn = 0
    /** Ces sons viennent d'autres jeux : ils se préparent à l'ouverture de la maison. */
    fun load() = Sfx.ready(AIR, *WOOD)
    fun move() { Sfx.play(AIR, 0.45f, 0.8f) }
    fun touch() { Sfx.play(WOOD[turn], 0.6f); turn = (turn + 1) % WOOD.size }
}
