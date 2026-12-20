package com.goodbrainrot.app.audio

import kotlin.math.pow
import kotlin.random.Random

/**
 * Sons des petits objets qui flottent dans les menus (voir MenuBackdrop) : chaque thème a sa palette
 * (enregistrements libres CC0 + synthèse maison, scripts/make_menu_sfx.py ; détail dans CREDITS-ASSETS.md).
 *
 * - accueil (ballons) : pop caoutchouc avec un souffle d'air ;
 * - musique (notes) : vibraphone doux, gamme pentatonique — les tapes successives se promènent dans la gamme
 *   et forment une petite mélodie ;
 * - reconnais (papillons) : trille de clochettes et battement d'ailes ;
 * - devine (cubes) : toc de bloc de bois + note de xylophone ;
 * - écoute (oiseaux) : gazouillis ;
 * - jeux (étoiles) : scintillement « 8 bits » adouci ;
 * - créer (crayons) : « bloup » de goutte de peinture.
 *
 * À force de taper le même objet, il se charge puis explose ([boom]) : les dernières tapes montent d'un demi-ton
 * chacune (la musique, elle, grimpe sa gamme) pour qu'on entende la pression monter.
 * Volume volontairement sous celui des sons de jeu : ce sont des sons de décor.
 */
object MenuSfx {
    private const val VOL = 0.8f
    /** À partir de cette tape sur le même objet, chaque tape monte d'un cran. */
    const val CHARGE_FROM = 8
    /** Nombre de variantes par thème (fichiers sfx_mn_<thème>_1..n). */
    private val VARIANTS = mapOf("home" to 4, "music" to 7, "recog" to 4, "devine" to 4, "listen" to 4, "games" to 4, "create" to 4)
    private val last = HashMap<String, Int>()
    private var walk = 3   // position dans la gamme du thème musique (note du milieu au départ)

    /** Tape sur un objet flottant du thème [theme] (clé « home », « music »…) ; [hits] = n° de la tape sur cet objet. */
    fun tap(theme: String, hits: Int = 1) {
        val n = VARIANTS[theme] ?: return
        val climb = hits - CHARGE_FROM   // >= 0 : l'objet se charge
        val i: Int
        var rate: Float
        if (theme == "music") {
            if (climb >= 0) {
                // montée de la gamme, puis la même une octave au-dessus
                i = climb % n
                rate = if (climb >= n) 2f else 1f
                walk = i
            } else {
                // promenade mélodique : petit pas vers le haut ou le bas, rebond aux bords de la gamme
                var step = intArrayOf(-2, -1, -1, 1, 1, 2)[Random.nextInt(6)]
                if (walk + step !in 0 until n) step = -step
                walk = (walk + step).coerceIn(0, n - 1)
                i = walk
                rate = 1f   // les notes restent justes
            }
        } else {
            // variante au hasard, jamais deux fois la même de suite
            val prev = last[theme] ?: -1
            var k = Random.nextInt(if (prev in 0 until n) n - 1 else n)
            if (prev in 0 until n && k >= prev) k++
            last[theme] = k
            i = k
            rate = 0.95f + Random.nextFloat() * 0.1f
            if (climb >= 0) rate = 2.0.pow((climb + 1) / 12.0).toFloat()   // un demi-ton de plus à chaque tape
        }
        val vol = if (climb >= 0) (VOL + 0.02f * climb).coerceAtMost(1f) else VOL
        Sfx.play("mn_${theme}_${i + 1}", vol, rate)
    }

    /** L'objet explose (20e tape) : gros « pouf » doux + la signature du thème (pluie de notes, de gouttes…). */
    fun boom(theme: String) {
        Sfx.playEx("mn_boom_$theme", 1f, 0.97f + Random.nextFloat() * 0.06f, priority = 2)
    }
}
