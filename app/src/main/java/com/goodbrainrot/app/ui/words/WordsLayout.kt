package com.goodbrainrot.app.ui.words

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Un rectangle de l'écran, en pixels. */
internal class Zone(val x: Float, val y: Float, val w: Float, val h: Float) { val right get() = x + w; val bottom get() = y + h; val cx get() = x + w / 2; val cy get() = y + h / 2 }

/**
 * Où va chaque chose, pour toutes les formes d'écran : debout, BrainRot est perché au-dessus de la plaque ; couché, il est à gauche
 * et la plaque tient toute la hauteur à droite. Calcul pur, en pixels ; [l], [t], [r], [b] : les bords à éviter ; [d] : pixels par dp.
 *
 * Le plateau se compte en rayons de biscuit, le zéro au milieu, y vers le haut (les mêmes unités que scripts/make_words_art.py).
 */
internal class WordsLayout(val w: Float, val h: Float, val l: Float, val t: Float, val r: Float, val b: Float, val d: Float) {
    val wide = w > h
    /** Taille des boutons et des textes : 1 sur un téléphone ordinaire. */
    val u = (min(w - l - r, h - t - b) / d / 384f).coerceIn(0.80f, 1.7f)
    val bar = 58f * u * d
    val foot = 70f * u * d
    /** La plaque entière, cadre compris. */
    val tray: Zone
    /** La place de BrainRot : ses pieds sont au bas, sa hauteur est celle de la zone. */
    val hero: Zone
    /** Pixels par unité du plateau. */
    val k: Float

    init {
        val iw = w - l - r; val ih = h - t - b
        if (wide) {
            val th = min(ih * 0.985f, iw * 0.50f / ASPECT); val tw = th * ASPECT; k = tw / WIDE
            val side = (iw - tw) * 0.04f + 6f * d
            tray = Zone(w - r - tw - side, t + (ih - th) / 2, tw, th)
            val left = tray.x - l; val hh = min(ih - bar - foot - 14f * d, left * 0.62f)
            hero = Zone(l + left * 0.60f - hh * 0.55f, h - b - foot - 14f * d - hh, hh * 1.1f, hh)
        } else {
            // la plaque aussi grande que possible, en gardant à BrainRot au moins un sixième de l'écran
            val free = ih - bar - foot - 14f * d; val th = min(min(iw * 0.985f, 760f * d * max(1f, u * 0.8f)) / ASPECT, free - max(92f * d, ih * 0.165f)); val tw = th * ASPECT; k = tw / WIDE
            val rest = free - th; val hh = min(rest * 1.02f, min(iw * 0.52f, 300f * u * d)); val gap = max(0f, rest - hh) * 0.30f
            val top = t + bar + 4f * d + (rest - gap)
            tray = Zone(l + (iw - tw) / 2, top, tw, th)
            hero = Zone(l + iw * 0.70f - hh * 0.55f, top + th * RIM - hh, hh * 1.1f, hh)
        }
    }

    /** Le bas du titre de l'écran de fin (mêmes mesures que WordsEnd). */
    val endTitle = (72f * min(w - l - r, h - t - b) / d / 400f).coerceIn(56f, 104f).let { if (wide) 4f + 0.95f * it else 50f + 1.05f * it } * d

    /** BrainRot au menu et à la fin : entre le titre et les cartes debout, à gauche des cartes couché ; [cards] : la hauteur des cartes, [title] : le bas du titre. */
    fun alone(cards: Float, title: Float = 0f): Zone {
        val iw = w - l - r; val ih = h - t - b
        if (wide) { val left = iw - min(iw * 0.50f, 560f * u * d) - 30f * d; val hh = min(min(ih * 0.74f, left * 0.72f), if (title > 0f) ih * 0.93f - title - 12f * d else ih); return Zone(l + left / 2 - hh * 0.55f, h - b - ih * 0.07f - hh, hh * 1.1f, hh) }
        val under = max(100f * u * d, title + 4f * d); val top = t + under; val free = max(90f * d, ih - under - cards - 26f * d); val hh = min(free * 0.94f, iw * 0.66f)
        return Zone(l + iw / 2 - hh * 0.55f, top + (free - hh) * 0.62f, hh * 1.1f, hh)
    }

    /** La largeur de la ligne du haut, après le bouton retour ; la toque de BrainRot reste dessous. */
    val head = (if (wide) tray.x - l else w - l - r) - 74f * d
    /** La jauge du ventre, en dp : plus courte quand la ligne est serrée. */
    val belly = u * (if (head < 270f * u * d) 46f else 64f)

    // ---- du plateau à l'écran, et retour
    fun sx(x: Float) = tray.cx + x * k
    fun sy(y: Float) = tray.cy - (y - MID) * k
    fun bx(px: Float) = (px - tray.cx) / k
    fun by(py: Float) = MID - (py - tray.cy) / k

    companion object {
        private val H3 = sqrt(3f)
        const val WIDE = 10.75f
        private val TOP = H3 * 3.5f - 0.43f + 1.05f; private val BOT = -H3 * 3f - 0.43f - 0.95f
        val TALL = TOP - BOT + 1.6f
        val MID = (TOP + BOT) / 2f - 0.32f
        val ASPECT = WIDE / TALL
        /** Le bord du haut de l'image n'est pas tout à fait celui du cadre. */
        const val RIM = 0.020f
        /** Les bords intérieurs du cadre. */
        val INNER_TOP = TOP + 0.06f; val INNER_LOW = BOT - 0.68f; const val INNER_SIDE = 4.90f

        fun cx(c: Int) = 1.5f * (c - (WordBoard.COLS - 1) / 2f)
        fun cy(c: Int, row: Int) = H3 * (row - (WordBoard.ROWS - 1) / 2f + (if (c % 2 == 1) 0.5f else 0f)) - 0.43f
        /** Le bloc de glace d'une colonne : son milieu et sa hauteur. */
        fun iceLow() = BOT - 0.62f
        fun iceHigh(c: Int) = cy(c, 0) - 0.90f

        /** La case sous le doigt, ou -1 ; [reach] : jusqu'où autour du centre (1 : le bord du biscuit). */
        fun hit(x: Float, y: Float, reach: Float): Int {
            var best = -1; var near = reach * reach
            for (c in 0 until WordBoard.COLS) for (q in 0 until WordBoard.ROWS) { val dx = x - cx(c); val dy = y - cy(c, q); val e = dx * dx + dy * dy; if (e < near) { near = e; best = c * WordBoard.ROWS + q } }
            return best
        }
    }
}
