package com.goodbrainrot.app.ui.alive

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Ce qui se dresse sur la table : un crayon qui roule vers la créature, une gomme, trois crayons en tas. */
internal enum class Bump(val half: Float, val high: Float) { CRAYON(0.14f, 0.28f), RUBBER(0.24f, 0.38f), PILE(0.27f, 0.50f) }

/** Un obstacle, à [x] ; une étoile de papier, à [x] et à la hauteur [y]. */
internal class Block(val kind: Bump, var x: Float, val tint: Int) { var turn = 0f; var knocked = 0f }
internal class PaperStar(val x: Float, val y: Float) { var taken = -1f; var passed = false }

internal sealed interface DashEvent {
    data class Jump(val high: Boolean) : DashEvent
    data object Land : DashEvent
    data class Star(val stars: Int, val run: Int) : DashEvent
    data class Hit(val left: Int) : DashEvent
    data object Over : DashEvent
}

/**
 * La course sur la table : la créature court toute seule, un doigt la fait sauter (plus haut si l'on garde le doigt posé).
 * Trois maladresses et la course s'arrête ; le score, ce sont les étoiles de papier attrapées. Toutes les créatures sautent
 * pareil, quels que soient leur taille et leurs pieds : un gribouillis a les mêmes chances qu'un monstre à six jambes.
 *
 * Rien d'Android ici. Une unité vaut environ la hauteur d'une petite créature ; [level] : 0 les plus petits, 1, 2.
 */
internal class Dash(val level: Int, seed: Long) {
    private val rnd = Random(seed)
    private val slow = floatArrayOf(1.9f, 2.3f, 2.6f)[level.coerceIn(0, 2)]; private val fast = floatArrayOf(2.7f, 4.0f, 5.0f)[level.coerceIn(0, 2)]
    /** Les petits planent un peu plus longtemps : un doigt posé trop tôt passe quand même. */
    private val fall = if (level == 0) 15f else G
    var x = 0f; private set
    var y = 0f; private set
    var vy = 0f; private set
    /** Vitesse voulue à cet instant ; après une maladresse, elle se relance doucement. */
    var speed = 0f; private set
    var stars = 0; private set
    var left = LIVES; private set
    var over = false; private set
    /** Secondes pendant lesquelles rien ne peut plus la faire trébucher. */
    var safe = 0f; private set
    val blocks = ArrayList<Block>(); val loot = ArrayList<PaperStar>()
    val heard = ArrayDeque<DashEvent>()
    private var held = false; private var asked = 0f; private var hold = 0f; private var next = 7.5f; private var laid = 0; private var run = 0
    val grounded get() = y <= 0f && vy <= 0f

    /** Le doigt se pose (vrai) ou se lève. Posé un peu trop tôt, le saut part dès qu'elle retouche la table. */
    fun press(on: Boolean) { if (on && !held) asked = BUFFER; held = on }

    /** Un pas de temps long (téléphone chargé) se découpe : on ne traverse jamais un obstacle sans le voir. */
    fun step(dt: Float) { var t = min(dt, 0.1f); while (t > 0f && !over) { tick(min(t, 1f / 120f)); t -= 1f / 120f } }

    private fun tick(dt: Float) {
        asked -= dt; safe -= dt
        val cruise = fast - (fast - slow) * (1f / (1f + x / 90f)); speed += (cruise - speed) * min(1f, dt * 2.2f)
        x += speed * dt
        if (grounded && asked > 0f) { asked = 0f; vy = PUSH; hold = HOLD; heard.add(DashEvent.Jump(false)) }
        if (!grounded || vy > 0f) {
            val g = if (vy > 0f && held && hold > 0f) { hold -= dt; SOFT } else fall
            vy -= g * dt; y += vy * dt
            if (y <= 0f && vy < 0f) { y = 0f; vy = 0f; heard.add(DashEvent.Land) }
        }
        while (next < x + AHEAD) lay()
        for (b in blocks) {
            if (b.kind == Bump.CRAYON && b.knocked <= 0f && b.x - x < ROLL_AT) { b.x -= ROLL * dt; b.turn += ROLL * dt / (b.kind.high / 2) }
            if (b.knocked > 0f) { b.knocked += dt; continue }
            if (safe <= 0f && abs(b.x - x) < b.kind.half + HALF && y < b.kind.high * FORGIVE) {
                b.knocked = 1e-3f; safe = SAFE; left--; run = 0; speed *= 0.45f; heard.add(DashEvent.Hit(left))
                if (left <= 0) { over = true; heard.add(DashEvent.Over); return }
            }
        }
        for (s in loot) {
            if (s.taken >= 0f) { s.taken += dt; continue }
            if (abs(s.x - x) < 0.34f && s.y - y > -0.35f && s.y - y < 1.05f) { s.taken = 0f; stars++; run++; heard.add(DashEvent.Star(stars, run)) }
            else if (!s.passed && s.x < x - 0.5f) { s.passed = true; run = 0 }
        }
        blocks.removeAll { it.x < x - BEHIND }; loot.removeAll { it.x < x - BEHIND || it.taken > 0.6f }
    }

    /** Pose le prochain obstacle et ses étoiles, assez loin du précédent pour retomber, regarder et repartir. */
    private fun lay() {
        val v = max(speed, slow); val easy = laid < 3
        val kind = if (easy) Bump.CRAYON else when (rnd.nextInt(10)) { in 0..3 -> Bump.CRAYON; in 4..6 -> Bump.RUBBER; else -> if (level == 0) Bump.CRAYON else Bump.PILE }
        val at = next + if (kind == Bump.CRAYON) ROLL_AT * ROLL / (v + ROLL) else 0f
        blocks.add(Block(kind, at, rnd.nextInt(4)))
        // au-dessus d'un obstacle, trois étoiles dessinent le saut à faire ; plus loin, une ligne à ramasser en courant
        val top = if (kind == Bump.CRAYON) at - ROLL_AT * ROLL / (v + ROLL) else at; val wide = v * 0.16f
        for (k in -1..1) loot.add(PaperStar(top + k * wide, kind.high + if (k == 0) 1.15f else 0.95f))
        val gap = v * (if (level == 0) 2.3f else 1.55f + rnd.nextFloat() * 0.9f) + 0.9f
        if (rnd.nextFloat() < 0.65f) { val n = 2 + rnd.nextInt(3); for (k in 0 until n) loot.add(PaperStar(top + gap * 0.52f + (k - (n - 1) / 2f) * 0.42f, 0.45f)) }
        next += gap; laid++
    }

    companion object {
        const val LIVES = 3
        private const val PUSH = 5.8f; private const val G = 20f; private const val SOFT = 10f; private const val HOLD = 0.24f; private const val BUFFER = 0.16f
        /** Demi-largeur qui compte vraiment, et part de la hauteur : on pardonne ce qui n'a fait qu'effleurer. */
        private const val HALF = 0.13f; private const val FORGIVE = 0.78f
        private const val ROLL = 0.75f; private const val ROLL_AT = 4.2f; private const val SAFE = 1.5f; private const val AHEAD = 11f; private const val BEHIND = 5f
    }
}
