package com.goodbrainrot.app.ui.village

import android.content.Context
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.ui.dino.FriendSounds
import com.goodbrainrot.app.ui.dino.Species
import kotlin.random.Random

/** Les sons du village : rien que des enregistrements que l'appli a déjà. Le chiot de la maison prête sa voix aux cerbères, un peu plus grave. */
internal class VillageSounds(private val context: Context) {
    private val pup = FriendSounds(context).also { it.load(Species.PUP) }
    init { Sfx.prefer("rl_wood", "mi_soft", "mi_hard", "gt_leaf", "vv_thud"); SoundEngine.warmJingles() }
    fun release() = pup.release()

    private fun any(key: String, n: Int, v: Float, r: Float = 1f) { Sfx.play("${key}_${1 + Random.nextInt(n)}", v, r * (0.94f + 0.12f * Random.nextFloat())) }
    fun put(p: Piece) { Haptics.tap(context); when (p) {
        Piece.GRASS, Piece.BUSH -> Sfx.play("gt_leaf", 0.7f, 0.95f + 0.1f * Random.nextFloat())
        Piece.TREE -> { pup.play("all_leaves", 0.8f); any("rl_wood", 3, 0.45f, 0.9f) }
        Piece.DOG -> pup.play("pup_bark", 0.9f, 0.9f)
        else -> { any("mi_hard", 2, 0.45f, 0.85f); any("rl_wood", 3, 0.6f, 0.8f) }
    } }
    /** Une fusion : la matière qui se tasse, et une note qui monte avec la beauté de ce qui naît et avec la chaîne. */
    fun merge(p: Piece, chain: Int) {
        Haptics.tap(context); if (p <= Piece.TREE) pup.play("all_leaves", 0.9f) else { any("mi_soft", 3, 0.7f, 0.9f); any("rl_wood", 3, 0.8f, 0.75f) }
        if (p == Piece.GUARDIAN) pup.play("pup_bark", 1f, 0.7f)
        val rank = if (p <= Piece.PALACE) p.ordinal else if (p == Piece.KENNEL) 4 else 7; val i = (rank - 2 + chain).coerceIn(0, SCALE.size - 3); SoundEngine.playXylo(SCALE[i], 380, 0.42f); if (rank >= 4) SoundEngine.playXylo(SCALE[i + 2], 520, 0.36f)
    }
    fun step() { pup.play("all_steppaw", 0.35f, 1f, 60) }
    fun yawn() { pup.play("pup_yawn", 0.5f, 0.92f, 5000) }
    fun sleep(bone: Boolean) { if (bone) pup.play("all_crunch", 0.9f); pup.play("pup_whine", 0.45f, 0.9f, 500) }
    fun snore() { pup.play("all_snore", 0.25f, 1.1f, 4000) }
    fun grumble() { pup.play("pup_growl", 0.4f, 1.05f, 1500) }
    fun no() { Sfx.play("vv_thud", 0.35f, 1.25f) }
    fun swap() = any("rl_wood", 3, 0.5f, 1.15f)
    private companion object { val SCALE = doubleArrayOf(392.0, 440.0, 523.25, 587.33, 659.26, 783.99, 880.0, 1046.5, 1174.66, 1318.51, 1567.98) }
}
