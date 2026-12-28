package com.goodbrainrot.app.ui.run

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Les glissés d'un doigt, reconnus en plein mouvement, dès [far] pixels. Un long glissé ne compte qu'une fois ; mais sans lever le doigt,
 * on peut tourner (à gauche puis en haut), revenir en arrière, ou s'arrêter un instant et recommencer.
 */
internal class Swipes(private val far: Float, private var ax: Float, private var ay: Float, val born: Long) {
    companion object { const val NONE = 0; const val UP = 1; const val DOWN = 2; const val LEFT = 3; const val RIGHT = 4; const val REST = 110L }
    private var last = NONE; private var px = ax; private var py = ay; private var still = born
    /** Ce doigt a déjà fait un geste : ce n'est plus une simple touche. */
    var used = false; private set

    fun move(x: Float, y: Float, now: Long): Int {
        val sx = x - px; val sy = y - py; px = x; py = y
        if (max(abs(sx), abs(sy)) > far * 0.06f) { if (now - still > REST) { last = NONE; ax = x - sx; ay = y - sy }; still = now }
        // le geste déjà compté continue : son point de départ avance avec le doigt
        when (last) { LEFT -> ax = min(ax, x); RIGHT -> ax = max(ax, x); UP -> ay = min(ay, y); DOWN -> ay = max(ay, y) }
        if (last >= LEFT && abs(sx) > abs(sy)) ay = y else if ((last == UP || last == DOWN) && abs(sy) > abs(sx)) ax = x
        val dx = x - ax; val dy = y - ay; if (max(abs(dx), abs(dy)) < far) return NONE
        last = if (abs(dx) > abs(dy)) (if (dx < 0f) LEFT else RIGHT) else if (dy < 0f) UP else DOWN; ax = x; ay = y; used = true; return last
    }
}
