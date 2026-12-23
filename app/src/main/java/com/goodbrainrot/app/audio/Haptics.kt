package com.goodbrainrot.app.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Vibrations (retour haptique) pour les impacts du jeu. Sans effet si l'appareil ne vibre pas. */
object Haptics {
    private var vib: Vibrator? = null

    fun init(context: Context) {
        vib = try {
            if (Build.VERSION.SDK_INT >= 31) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) { null }
    }

    private fun buzz(ms: Long, amplitude: Int) {
        val v = vib ?: return
        try {
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createOneShot(ms, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION") v.vibrate(ms)
            }
        } catch (_: Exception) {}
    }

    /** Motif de vibration (timings + amplitudes) pour un retour distinct. */
    private fun pattern(timings: LongArray, amplitudes: IntArray) {
        val v = vib ?: return
        try {
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION") v.vibrate(timings, -1)
            }
        } catch (_: Exception) {}
    }

    fun light() = buzz(18, 90)
    fun medium() = buzz(35, 160)
    fun heavy() = buzz(75, 255)

    /** Tape sur un objet flottant des menus : petit tic, un peu plus appuyé à mesure que l'objet se charge ([level] 0..1). */
    fun tap(level: Float) = buzz((10 + 14 * level).toLong(), (50 + 150 * level).toInt())

    /** Explosion d'un objet flottant : gros coup suivi de deux répliques qui s'éteignent. */
    fun boom() = pattern(longArrayOf(0, 70, 45, 55, 60, 35), intArrayOf(0, 255, 0, 170, 0, 90))

    /**
     * La fête des récompenses (ui/fx) : -1 = une pièce qui touche le sol ou la bourse, 0 = le coffre se pose, puis
     * l'ouverture, de plus en plus riche avec la taille (1 à 4).
     */
    fun party(level: Int) = when (level) {
        -1 -> buzz(9, 55)
        0 -> pattern(longArrayOf(0, 38, 90, 14, 30, 14, 30, 14), intArrayOf(0, 190, 0, 60, 0, 80, 0, 110))
        1 -> pattern(longArrayOf(0, 30), intArrayOf(0, 130))
        2 -> pattern(longArrayOf(0, 45, 40, 30), intArrayOf(0, 190, 0, 100))
        3 -> pattern(longArrayOf(0, 60, 40, 40, 50, 25), intArrayOf(0, 235, 0, 150, 0, 80))
        else -> pattern(longArrayOf(0, 85, 40, 55, 50, 40, 60, 25), intArrayOf(0, 255, 0, 190, 0, 120, 0, 70))
    }

    /** Perte d'une vie : DEUX coups nets rapprochés (distinct des autres vibrations). */
    fun hit() = pattern(longArrayOf(0, 45, 55, 90), intArrayOf(0, 255, 0, 255))
}
