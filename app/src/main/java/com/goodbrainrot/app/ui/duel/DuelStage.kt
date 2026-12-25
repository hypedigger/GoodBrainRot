package com.goodbrainrot.app.ui.duel

import com.goodbrainrot.app.ui.FramePacer
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** Ce que fait un champion. */
internal enum class DuelMood { IDLE, READY, SEND, HIT, JOY, CHEER }

/** Une bulle à éclater : elle flotte doucement autour de sa place ; la même formule sert au dessin, au chiffre et au doigt. */
internal class DuelBubble {
    @Volatile var on = false
    var x = 0f; var y = 0f; var r = 0f; var seed = 0f; var red = 1f; var green = 1f; var blue = 1f
    /** Instants (secondes de [DuelStage.now]) : apparition, éclatement, et petit refus. */
    @Volatile var born = 0f; @Volatile var burst = NONE; @Volatile var nope = NONE
    fun dx(t: Float) = r * (0.11f * sin(t * 0.9f + seed * 6.3f) + 0.05f * sin(t * 2.1f + seed * 11f)) + shiver(t)
    fun dy(t: Float) = r * (0.12f * sin(t * 1.15f + seed * 4.1f) + 0.04f * sin(t * 2.7f + seed * 9f))
    private fun shiver(t: Float): Float { val a = t - nope; return if (nope == NONE || a > 0.6f) 0f else r * 0.20f * sin(a * 34f) * exp(-a * 6f) }
    /** Taille : elle gonfle avec un petit rebond, puis disparaît en éclatant. */
    fun size(t: Float): Float {
        if (!on || t < born) return 0f
        if (burst != NONE) { val k = (t - burst) / 0.09f; return if (k >= 1f) 0f else 1f + 0.18f * k }
        val u = min(1f, (t - born) / 0.45f) - 1f; return (1f + 2.70158f * u * u * u + 1.70158f * u * u) * (1f + 0.018f * sin(t * 2.4f + seed * 5f))
    }
    companion object { const val NONE = -1e6f }
}

/**
 * La scène partagée entre l'écran (Compose) et le rendu. Les places sont en points de la TABLE : x de gauche à droite et
 * y de haut en bas pour le joueur du soleil ([w] × [h]) ; la lune y est à l'envers.
 */
internal class DuelStage {
    @Volatile var w = 1f; @Volatile var h = 1f; @Volatile var dp = 1f
    /** Quarts de tour du dessin par rapport à la fenêtre (degrés, sens des aiguilles). */
    @Volatile var turn = 0
    /** Terrain gagné, de -1 (tout à la lune) à 1 (tout au soleil). */
    @Volatile var lead = 0f
    @Volatile var power = 0f
    @Volatile var golden = false
    /** 1 pendant qu'on cherche : le décor se fait plus doux derrière les réponses. */
    @Volatile var focus = 0f
    /** Qui dit la demande (sa bouche bouge), ou -1. */
    @Volatile var talker = -1
    /** Champions : centre et rayon (points de la table), humeur et depuis quand ; récompense tenue (0 rien, 1 coupe, 2 médaille). */
    val ax = FloatArray(2); val ay = FloatArray(2); val ar = FloatArray(2); val mood = Array(2) { DuelMood.IDLE }; val moodAt = FloatArray(2); val prize = IntArray(2)
    val bubbles = Array(2) { Array(8) { DuelBubble() } }

    private val t0 = FramePacer.playTime()
    /** L'heure de la scène, en secondes ; arrêtée pendant la pause. */
    fun now(): Float = (FramePacer.playTime() - t0) / 1e9f
    fun gl(): Float = (FramePacer.glTime() - t0) / 1e9f

    fun feel(side: Int, m: DuelMood) { mood[side] = m; moodAt[side] = now() }

    // ---- la vague en cours
    @Volatile var waveFrom = -1; @Volatile var waveAt = -100f
    /** Secousse reçue par chaque côté. */
    private val hitAt = floatArrayOf(-100f, -100f); private val hitBy = FloatArray(2)
    fun send(from: Int) { waveFrom = from; waveAt = now(); feel(from, DuelMood.SEND); hit(1 - from, 1f, TRAVEL); feel(1 - from, DuelMood.HIT); moodAt[1 - from] += TRAVEL }
    fun hit(side: Int, force: Float, after: Float = 0f) { hitAt[side] = now() + after; hitBy[side] = force }
    /** Décalage du camp [side] à l'instant [t], en points de table (la même secousse pour le décor et les cartes). */
    fun shake(side: Int, t: Float, out: FloatArray) {
        val a = t - hitAt[side]; if (a < 0f || a > 0.9f) { out[0] = 0f; out[1] = 0f; return }
        val e = exp(-a * 5.2f) * hitBy[side] * dp; val push = if (side == SUN) 1f else -1f
        out[0] = e * 9f * sin(a * 41f); out[1] = e * (push * 13f * exp(-a * 7f) * min(1f, a * 30f) + 6f * sin(a * 33f + 1f))
    }
    fun gust(side: Int, t: Float): Float = t - hitAt[side]

    // ---- éclats demandés par l'écran
    class Burst(val kind: Int, val x: Float, val y: Float, val r: Float, val red: Float, val green: Float, val blue: Float, val side: Int)
    val bursts = ConcurrentLinkedQueue<Burst>()
    /** [kind] : 0 bulle qui éclate, 1 bonne réponse, 2 les deux ensemble, 3 confettis d'un côté, 4 étoile gagnée. */
    fun burst(kind: Int, side: Int, x: Float, y: Float, r: Float, red: Float = 1f, green: Float = 1f, blue: Float = 1f) { bursts.add(Burst(kind, x, y, r, red, green, blue, side)) }

    /** Moitié d'écran d'un point de la table, et son point dans le repère du joueur (y vers le bas depuis le milieu). */
    fun toTable(side: Int, x: Float, y: Float, out: FloatArray) { if (side == SUN) { out[0] = x; out[1] = h / 2f + y } else { out[0] = w - x; out[1] = h / 2f - y } }

    fun clear() { for (s in bubbles) for (b in s) b.on = false }

    companion object {
        /** Temps que met la vague à atteindre l'autre camp. */
        const val TRAVEL = 0.20f
        /** Part de l'écran que la frontière peut gagner de chaque côté. */
        const val REACH = 0.078f
        /** Hauteur de chaque demi-monde calculé (part de l'écran) : la moitié, plus ce que la frontière peut découvrir. */
        const val SPAN = 0.62f
        val SUN_COLOR = floatArrayOf(1.0f, 0.66f, 0.24f); val MOON_COLOR = floatArrayOf(0.42f, 0.70f, 1.0f)
        fun near(a: Float, b: Float, e: Float) = abs(a - b) < e
    }
}
