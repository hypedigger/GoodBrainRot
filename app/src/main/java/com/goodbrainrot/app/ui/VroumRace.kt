package com.goodbrainrot.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------------------------------------------------------------
// Course à POSITIONS : pastille de place en course, tableau de classement (course et championnat). Le podium d'arrivée
// est dans VroumPodium.kt.
// ---------------------------------------------------------------------------------------------------------------------

/** « 1er », « 2nd », « 3º »… : (nombre, suffixe) dans la langue de l'appli. */
internal fun vroumOrdinal(n: Int, lang: String): Pair<String, String> = when (lang) {
    "fr" -> "$n" to (if (n == 1) "er" else "e")
    "it" -> "$n" to "º"
    "es" -> "$n" to ".º"
    "ru" -> "$n" to "-й"
    else -> "$n" to (when { n % 100 in 11..13 -> "th"; n % 10 == 1 -> "st"; n % 10 == 2 -> "nd"; n % 10 == 3 -> "rd"; else -> "th" })
}

@Composable
internal fun vroumLang(): String = LocalConfiguration.current.locales[0].language

/** Couleur d'une place : or, argent, bronze, puis blanc. */
internal fun placeColor(place: Int): Color = when (place) { 1 -> V_GOLD; 2 -> Color(0xFFDDE4F0); 3 -> Color(0xFFFFA566); else -> Color.White }

/** Note d'une coupe selon le rang final au classement : vainqueur = 3 étoiles, podium = 2, sinon 1. */
internal fun cupRankStars(rank: Int): Int = when { rank <= 1 -> 3; rank <= 3 -> 2; else -> 1 }

/** Une ligne de classement : [gain] = points de la course qui vient de finir (0 = on ne l'affiche pas). */
internal class VStandRow(val veh: Int, val me: Boolean, val gain: Int, val total: Int, val rival: Boolean = false)

/**
 * Classement du championnat après une course : [pts] = totaux AVANT la course (indices 0..6 = concurrents par force,
 * 7 = joueur) ; [results] = ordre d'arrivée. Renvoie les lignes triées (le joueur gagne les égalités) et met [pts] à jour.
 */
internal fun cupStandings(pts: IntArray, cast: IntArray, vehicle: Int, results: List<VResult>?): List<VStandRow> {
    val gain = IntArray(8)
    results?.forEachIndexed { i, r -> val k = if (r.me) 7 else r.rank; if (k in 0..7) gain[k] = VROUM_POINTS.getOrElse(i) { 0 } }
    for (k in 0..7) pts[k] += gain[k]
    val rows = ArrayList<VStandRow>()
    for (k in 0 until minOf(7, cast.size)) rows.add(VStandRow(cast[k], false, gain[k], pts[k], rival = k == 0))
    rows.add(VStandRow(vehicle, true, gain[7], pts[7]))
    return rows.sortedWith(compareByDescending<VStandRow> { it.total }.thenByDescending { it.me })
}

/** Pastille de place en course : « 3e / 8 ». Elle saute et se teinte (vert = on double, rouge = on est doublé). */
@Composable
internal fun PlaceBadge(g: VroumGame, frame: Int, modifier: Modifier = Modifier) {
    @Suppress("UNUSED_EXPRESSION") frame
    val place = g.place.coerceAtLeast(1)
    val (num, suf) = vroumOrdinal(place, vroumLang())
    val pop = g.placePop
    val base = placeColor(place)
    val tint = if (g.placeDir > 0) Color(0xFF1FA85A) else Color(0xFFD63A3A)
    val sh = Shadow(Color(0xAA000000), Offset(0f, 3f), 6f)
    Row(modifier.graphicsLayer { val k = 1f + 0.42f * pop; scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 0f) }
        .clip(RoundedCornerShape(16.dp)).background(lerp(Color(0x88000000), tint, (pop * 0.9f).coerceIn(0f, 1f)))
        .border(2.dp, base.copy(alpha = 0.75f), RoundedCornerShape(16.dp)).padding(start = 12.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(num, color = base, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = 34.sp, lineHeight = 40.sp, maxLines = 1, style = TextStyle(fontFamily = VROUM_FONT, shadow = sh))
        Text(suf, color = base, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = 17.sp, maxLines = 1, modifier = Modifier.padding(top = 9.dp), style = TextStyle(fontFamily = VROUM_FONT, shadow = sh))
        Text("  / ${g.fieldSize}", color = Color.White.copy(alpha = 0.75f), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, modifier = Modifier.padding(top = 9.dp), style = TextStyle(fontFamily = VROUM_FONT))
    }
}
