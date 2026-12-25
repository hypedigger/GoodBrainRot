package com.goodbrainrot.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/** Place d'une tuile de l'accueil, en fractions de la zone (0..1). */
internal class HomePlace(val x: Float, val y: Float, val w: Float, val h: Float)

/**
 * Disposition « les jeux en vedette » : une très grande tuile pour les jeux, les autres en mosaïque à côté (écran couché)
 * ou dessous (écran debout), en rangées de deux ou trois. La première place est celle des jeux ; [rest] : les autres tuiles.
 * [flat] : écran couché très bas (un téléphone), deux rangées seulement, pour des tuiles bien hautes.
 */
internal fun homePlaces(rest: Int, wide: Boolean, flat: Boolean = false): List<HomePlace> {
    // 7 tuiles : 2 + 3 + 2 ; le jour de l'anniversaire, le gâteau entre dans la première rangée
    val rows = when { wide && flat && rest > 3 -> listOf(rest / 2, rest - rest / 2); rest <= 3 -> listOf(rest); rest <= 5 -> listOf(2, rest - 2); rest == 6 -> listOf(2, 2, 2); rest == 7 -> listOf(2, 3, 2); rest == 8 -> listOf(3, 3, 2); else -> List((rest + 2) / 3) { i -> minOf(3, rest - i * 3) } }.filter { it > 0 }
    val out = ArrayList<HomePlace>()
    if (wide) out += HomePlace(0f, 0f, 0.40f, 1f) else out += HomePlace(0f, 0f, 1f, 0.325f)
    val x0 = if (wide) 0.40f else 0f; val y0 = if (wide) 0f else 0.325f
    // une rangée de trois a des tuiles plus étroites : un peu moins haute, pour qu'elles ne soient pas en longueur
    val weights = rows.map { if (it >= 3 && !wide) 0.88f else 1f }; val sum = weights.sum()
    var y = y0
    rows.forEachIndexed { r, n ->
        val h = (1f - y0) * weights[r] / sum
        for (k in 0 until n) out += HomePlace(x0 + (1f - x0) * k / n, y, (1f - x0) / n, h)
        y += h
    }
    return out
}

/**
 * Les tuiles de l'accueil. [hubs] garde l'ordre des menus (il donne aussi à chacun sa couleur) ; [star] est la grande tuile, où
 * se tient la mascotte, dessinée par [mascot] à la taille qu'on lui donne. [arriving] / [onPlace] : voir [MenuGrid].
 */
@Composable
internal fun HomeTiles(
    hubs: List<MenuEntry>, star: String, modifier: Modifier = Modifier, arriving: String? = null, onPlace: (Rect) -> Unit = {},
    mascot: @Composable (Dp, Modifier) -> Unit, onOpen: (String) -> Unit
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val wide = maxWidth > maxHeight
        // les tuiles restent proches du carré : sur une tablette, la mosaïque se resserre au milieu au lieu de s'étirer
        val w = minOf(maxWidth, if (wide) maxHeight * 2.5f else maxHeight * 0.72f)
        val h = minOf(maxHeight, if (wide) maxWidth * 0.62f else maxWidth * 1.9f)
        val gap = if (minOf(maxWidth, maxHeight) < 330.dp) 6.dp else 10.dp
        val order = hubs.filter { it.route == star } + hubs.filter { it.route != star }
        val places = homePlaces(order.size - 1, wide, flat = h < 420.dp)
        Box(Modifier.size(w, h)) {
            order.forEachIndexed { i, hub ->
                val p = places[i]; val big = i == 0
                val tw = w * p.w - gap; val th = h * p.h - gap
                val color = hubs.filter { it.route != Routes.PARTY }.indexOf(hub).let { if (it < 0) 2 else it }      // (sa couleur ne change pas le jour du gâteau)
                val side = minOf(tw, th)
                val scale = (side / 143.dp).coerceIn(0.5f, 1.9f)
                val label = if (big) menuTileLabel(minOf(side / 143.dp, 2.8f) * 1.1f) else menuTileLabel(minOf(scale * 1.05f, tw / 128.dp))
                val room = th - label.value.dp * 0.9f        // la découpe de papier, sans la moitié d'étiquette qui dépasse
                val icon = when { big && wide -> minOf(tw * 0.80f, room * 0.62f); big -> minOf(tw * 0.50f, room * 1.02f); else -> minOf(tw * 0.92f, room * 0.92f) }
                MenuCard(
                    entry = hub, color = Color.Unspecified, index = color, iconSize = icon, labelSize = label,
                    iconShift = if (!big) DpOffset.Zero else if (wide) DpOffset(0.dp, -room * 0.17f) else DpOffset(-tw * 0.21f, 0.dp),
                    modifier = (if (hub.route == arriving) Modifier.onGloballyPositioned { onPlace(it.boundsInRoot()) }.graphicsLayer { alpha = 0f } else Modifier)
                        .offset(w * p.x + gap / 2, h * p.y + gap / 2).size(tw, th)
                ) { onOpen(hub.route) }
                if (big) {
                    val m = if (wide) minOf(tw * 0.46f, room * 0.36f) else minOf(tw * 0.36f, room * 0.66f)
                    val cx = w * p.x + gap / 2 + tw * (if (wide) 0.5f else 0.72f)
                    val foot = h * p.y + gap / 2 + room * (if (wide) 0.92f else 0.87f)
                    mascot(m, Modifier.offset(cx - m / 2, foot - m))
                }
            }
        }
    }
}
