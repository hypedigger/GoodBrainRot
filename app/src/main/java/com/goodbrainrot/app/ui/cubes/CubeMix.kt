package com.goodbrainrot.app.ui.cubes

import com.goodbrainrot.app.audio.Mixer
import com.goodbrainrot.app.audio.Voices
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/**
 * Qui sonne dans Cubidou. On pose des centaines de cubes : la matière parle d'abord (courte, ronde, jamais deux fois la même
 * prise), et une petite lame de bois monte avec la hauteur, plus discrète quand on reste au même étage. Dans un plan, c'est
 * chaque bon cube qui la fait monter. Sons : scripts/make_cube_sounds.py (« cu_… »).
 */
internal class CubeMix(out: Voices, rnd: Random = Random.Default) : Mixer(PREFIX, out, rnd, 0.95f) {
    companion object {
        const val PREFIX = "cu_"
        /** Gamme de cinq sons sur deux octaves (demi-tons), et les quatre hauteurs enregistrées. */
        private val SEMI = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16, 19, 21); private val ZONE = intArrayOf(0, 7, 14, 21)
        /** La hauteur enregistrée (0..3) et la vitesse de lecture qui donnent le barreau [n] (à partir de 1) de l'échelle. */
        fun zone(n: Int): Pair<Int, Float> { val s = SEMI[(n - 1).coerceIn(0, 9)]; val z = ZONE.indices.minByOrNull { kotlin.math.abs(ZONE[it] - s) }!!; return z to 2f.pow((s - ZONE[z]) / 12f) }
        /** Famille de sons et nombre de prises d'une matière qu'on pose. */
        fun matter(k: Cube): Pair<String, Int> = when (k) {
            Cube.GRASS, Cube.EARTH -> "earth" to 4; Cube.SAND -> "sand" to 3; Cube.SNOW -> "snow" to 3
            Cube.STONE, Cube.ROCK -> "stone" to 4; Cube.BRICK, Cube.ROOF -> "tile" to 4
            Cube.WOOD, Cube.DOOR, Cube.FENCE -> "plank" to 4; Cube.GLASS -> "glass" to 3; Cube.LAMP -> "lamp" to 2
            Cube.TREE, Cube.FIR -> "tree" to 4; Cube.FLOWER -> "flower" to 3; Cube.WATER -> "water" to 3
            else -> "block" to 6
        }
        /** Ce qu'on a sous les pieds. */
        fun ground(k: Cube): Pair<String, Int> = when (k) {
            Cube.SAND -> "beach" to 3; Cube.SNOW -> "crisp" to 3; Cube.GRASS, Cube.EARTH, Cube.AIR, Cube.WATER -> "grass" to 4
            Cube.STONE, Cube.ROCK, Cube.BRICK, Cube.GLASS -> "hard" to 4; else -> "wooden" to 4
        }
        /** Le bruit de l'eau selon le nombre de cases où elle tombe : une petite cascade s'entend déjà, une grande ne couvre rien. */
        fun stream(falls: Int) = if (falls <= 0) 0f else 0.16f + 0.24f * min(1f, falls / 40f).pow(0.6f)
    }
    private val river = Follow(0.6f, 0.4f); private var side = false; private var rung = 0; private var rungAt = -10000L

    /** À chaque image : [water], le niveau du ruisseau (0 : pas d'eau qui tombe). */
    fun frame(now: Long, water: Float) { val dt = tick(now); river.to("stream", water, 1f, dt) }
    fun quiet() { river.hush(); forget() }

    private fun note(now: Long, n: Int, v: Float, late: Long = 0) { val (z, r) = zone(n); side = !side; val key = "note_${z + 1}${if (side) 'a' else 'b'}"; if (late > 0) after(now, late, key, v, r, P_MID) else shot(now, key, v, r, P_MID) }

    /** Un cube posé à l'étage [level] (0 : pas de note, c'est le plan qui la donne). */
    fun place(now: Long, k: Cube, level: Int) {
        if (!gap("place", now, 45)) return
        val (f, n) = matter(k); shot(now, pick(f, n), 0.86f, near(0.035f), P_BIG)
        if (level > 0) { val again = level == rung && now - rungAt < 2500; note(now, level, if (again) 0.17f else 0.32f); rung = level; rungAt = now }
    }
    /** Il se décolle, avec un reste de sa matière. */
    fun remove(now: Long, k: Cube) { if (!gap("remove", now, 45)) return; shot(now, pick("off", 4), 0.80f, near(0.05f), P_BIG); if (k != Cube.AIR && k != Cube.WATER) { val (f, n) = matter(k); shot(now, pick(f, n), 0.26f, 1.18f * near(), P_LOW) } }
    fun undo(now: Long, back: Boolean) { if (gap("undo", now, 45)) shot(now, if (back) "undo" else "redo", 0.55f, near(0.02f), P_MID) }
    fun nope(now: Long) { if (gap("nope", now, 90)) shot(now, pick("nope", 3), 0.85f, near(), P_MID) }
    fun door(now: Long, open: Boolean) { if (gap("door", now, 60)) shot(now, pick(if (open) "open" else "close", 2), 0.80f, near(), P_MID) }

    fun step(now: Long, k: Cube) { if (gap("step", now, 120)) { val (f, n) = ground(k); shot(now, pick(f, n), 0.62f, near(0.05f), P_LOW) } }
    fun hop(now: Long) { if (gap("hop", now, 160)) shot(now, pick("hop", 2), 0.62f, near(), P_LOW) }
    fun land(now: Long) { if (gap("land", now, 160)) shot(now, pick("land", 3), 0.66f, near(), P_MID) }
    fun splash(now: Long) { if (gap("splash", now, 620)) shot(now, pick("splash", 3), 0.66f, near(0.06f), P_MID) }

    /** Un bon cube du plan : la lame monte d'un barreau à chaque fois. */
    fun fits(now: Long, filled: Int) = note(now, filled, 0.36f, 60)
    fun count(now: Long, n: Int) { shot(now, pick("block", 6), 0.30f, 1.12f * near(), P_LOW); note(now, n, 0.62f) }
    fun good(now: Long) { shot(now, "good", 0.78f, 1f, P_BIG) }
    fun win(now: Long) { shot(now, "win", 0.88f, 1f, P_BIG) }
    fun night(now: Long, on: Boolean) { shot(now, if (on) "night" else "day", 0.80f, 1f, P_MID) }
    fun ui(now: Long) { if (gap("ui", now, 40)) shot(now, "ui", 0.70f, near(), P_MID) }
}
