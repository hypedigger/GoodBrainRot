package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.audio.Sfx
import kotlin.random.Random

/**
 * La voix des animaux de la maison, de VRAIS enregistrements choisis un par un avec le propriétaire
 * (scripts/make_house_sounds.py, crédits dans CREDITS-ASSETS.md) : miaulements, ronrons, aboiements, halètements.
 */
internal object HousePetSounds {
    fun hello(cat: Boolean, volume: Float = 0.65f): Boolean = if (cat) Sfx.play(pick("hs_cat_hello", 2), volume) else bark(false, volume)
    fun meow(small: Boolean, volume: Float = 0.6f): Boolean = Sfx.play(if (small) "hs_cat_meow_small" else "hs_cat_meow", volume)
    fun purr(volume: Float = 0.4f): Boolean = Sfx.play(pick("hs_cat_purr", 3), volume)
    fun bark(two: Boolean, volume: Float = 0.7f): Boolean = Sfx.play(if (two) "hs_dog_bark_2" else "hs_dog_bark", volume)
    fun pant(volume: Float = 0.35f): Boolean = Sfx.play(pick("hs_dog_pant", 2), volume)
    fun sniff(volume: Float = 0.5f): Boolean = Sfx.play("hs_dog_sniff", volume)
    /** « clé », « clé_2 », « clé_3 »… au hasard. */
    private fun pick(base: String, n: Int): String { val k = Random.nextInt(n); return if (k == 0) base else "${base}_${k + 1}" }
}
