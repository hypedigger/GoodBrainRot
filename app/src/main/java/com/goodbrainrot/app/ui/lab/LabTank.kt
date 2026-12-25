package com.goodbrainrot.app.ui.lab

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Ce qu'on plonge. [density] : par rapport à l'eau (en dessous de 1, ça flotte). */
internal enum class Stuff(val density: Float) { CORK(0.24f), WOOD(0.62f), APPLE(0.82f), PEBBLE(2.6f), KEY(7.8f), MARBLE(2.5f), CLAY(1.7f); val floats: Boolean get() = density < 1f }

/** La flottaison, en calcul pur : l'eau pousse vers le haut autant que pèse l'eau dont on prend la place. */
internal object Buoy {
    const val G = 30f
    /** Part du volume sous l'eau pour une chose ronde de hauteur [tall] dont le bas est à [deep] sous la surface. */
    fun under(deep: Float, tall: Float): Float { val d = sat(deep / tall); return d * d * (3f - 2f * d) }
    /** Accélération vers le haut d'une chose de densité [density] dont la part [under] est dans l'eau et qui bouge à [v] (l'eau freine et se laisse entraîner). */
    fun push(density: Float, under: Float, v: Float): Float { val lift = under / density; return (G * (lift - 1f) - (3.5f * v + 8f * v * abs(v)) * lift) / (1f + 0.5f * lift) }

    // ---- la pâte à modeler en bateau : la même pâte (poids 1), mais un creux plein d'air
    const val CLAY = 1f; const val MARBLE = 0.45f; /** Ce que la coque peut porter quand l'eau arrive au bord. */ const val HULL = 2.20f; const val DEEP = 0.34f
    /** Eau repoussée quand la coque s'enfonce de [deep] ; [full] : l'eau est entrée, il ne reste que la place de la pâte. */
    fun hull(deep: Float, full: Boolean = false) = if (deep <= 0f) 0f else if (full) CLAY / Stuff.CLAY.density else if (deep >= DEEP) HULL else HULL * Math.pow((deep / DEEP).toDouble(), 1.3).toFloat()
    fun boatFloats(marbles: Int) = CLAY + marbles * MARBLE < HULL
    /** Même chose que [push], pour la coque et ce qu'elle porte. */
    fun boat(marbles: Int, deep: Float, v: Float, full: Boolean = false): Float { val w = CLAY + marbles * MARBLE; val lift = hull(deep, full) / w; return (G * (lift - 1f) - (3.0f * v + 1.5f * v * abs(v)) * lift) / (1f + 0.5f * lift) }
}

/** Une chose qu'on peut plonger. [tall] : sa hauteur dans l'eau ; [r] : sa place au sol. */
internal class Bather(val what: Stuff, val hx: Float, val hz: Float, val tall: Float, val r: Float, val rest: FloatArray, val wet: FloatArray, val volume: Float) {
    enum class At { HOME, HAND, FALL, WATER, BACK, ABOARD }
    var at = At.HOME; var x = hx; var y = 0f; var z = hz; var vx = 0f; var vy = 0f; var vz = 0f; val q = rest.clone(); var t = 0f; var calm = 0f; var seat = 0; var tried = false; private var sx = 0f; private var sy = 0f; private var sz = 0f; private var span = 0.6f
    /** Pour la pâte : boule ou bateau, et combien de billes à bord. */
    var boat = false; var cargo = 0; /** Le bateau a pris l'eau : trop chargé, ou façonné sous l'eau. */ var full = false; /** Dans l'eau depuis (secondes). */ var wetFor = 0f
    val low: Float get() = y
    /** Retour à sa place, en cloche. */
    fun home() { if (at == At.HOME || at == At.BACK) return; at = At.BACK; t = 0f; sx = x; sy = y; sz = z; span = 0.45f + 0.10f * sqrt((hx - x) * (hx - x) + (hz - z) * (hz - z)); calm = 0f; vx = 0f; vy = 0f; vz = 0f; cargo = 0; full = false }
    fun back(dt: Float): Boolean { t += dt / span; val k = min(1f, t); x = mixf(sx, hx, k); z = mixf(sz, hz, k); y = max(0f, mixf(sy, 0f, k) + 4f * 1.35f * k * (1 - k)); Q.turn(q, rest, 1f - Math.exp(-9.0 * dt).toFloat()); if (t < 1f) return false; at = At.HOME; y = 0f; return true }
    fun release() { at = At.FALL; vx = 0f; vy = 0f; vz = 0f; calm = 0f; full = false; wetFor = 0f }
    /** Chute puis eau : [level] la surface, [floor] le fond. Rend la force du plouf quand elle touche l'eau. */
    fun swim(level: Float, floor: Float, dt: Float): Float {
        var plop = 0f; val deep = level - y; if (at == At.FALL && deep > 0f) { at = At.WATER; plop = min(1f, -vy / 7f) }
        // par petits pas : l'eau freine fort à l'entrée
        for (k in 0 until 6) { val d = level - y; val a = if (d <= 0f) -Buoy.G else if (boat) Buoy.boat(cargo, d, vy, full) else Buoy.push(what.density, Buoy.under(d, tall), vy); vy += a * dt / 6f; y += vy * dt / 6f }
        if (y < floor) { y = floor; vy = if (vy < -1.2f) -vy * 0.15f else 0f; vx *= 0.8f; vz *= 0.8f }
        val drag = 1f - min(1f, dt * (if (deep > 0f) 1.6f else 0f)); vx *= drag; vz *= drag; x += vx * dt; z += vz * dt; if (boat && deep >= Buoy.DEEP && !Buoy.boatFloats(cargo)) full = true; Q.turn(q, wet, 1f - Math.exp(-3.5 * dt).toFloat())
        if (at == At.WATER) wetFor += dt; calm = if (at == At.WATER && abs(vy) < 0.10f) calm + dt else 0f; return plop
    }
    /** Flotte-t-elle, une fois calmée ? */
    fun afloat(level: Float) = !(boat && full) && level - y < (if (boat) Buoy.DEEP else tall) * 0.995f
}
