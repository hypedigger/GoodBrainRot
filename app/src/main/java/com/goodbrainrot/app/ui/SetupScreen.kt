package com.goodbrainrot.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.ui.party.Birthday
import com.goodbrainrot.app.ui.theme.InkColor
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

private val Paper = Color(0xFFFFFDF6)
private val Go = Color(0xFF3C9A62)
private val Candy = listOf(Color(0xFFFF8FA8), Color(0xFFFFB27A), Color(0xFFFFD84A), Color(0xFF9BD3A0), Color(0xFF7CC4F5), Color(0xFFC3A6F0))
/** Les âges proposés tout de suite ; les autres sont derrière « 13 ans et plus ». */
private const val CHILD_AGES = 12
/** Les âges de la dizaine [tens] (10 : 13 à 19 ans, 20 : 20 à 29…). */
internal fun agesOf(tens: Int): IntRange = maxOf(tens, CHILD_AGES + 1)..tens + 9

/**
 * Tant que personne n'a d'âge : l'âge (1 à 12 ans d'un toucher ; au-delà, la dizaine puis l'âge, jusqu'à 99 ans), puis
 * l'anniversaire (le mois, le jour). On ne peut pas passer, seulement
 * revenir d'une question. L'année de naissance se déduit de l'âge ; la date ne sert qu'à la fête d'anniversaire.
 */
@Composable
internal fun SetupScreen(onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var age by rememberSaveable { mutableIntStateOf(0) }
    var month by rememberSaveable { mutableIntStateOf(0) }
    var day by rememberSaveable { mutableIntStateOf(0) }
    val today = remember { LocalDate.now() }
    val locale = Tts.currentLocale()
    // 0 : les âges des enfants ; -1 : les dizaines ; 10 à 90 : les âges de cette dizaine
    var tens by rememberSaveable { mutableIntStateOf(0) }
    val back: () -> Unit = { if (step > 0) step -= 1 else tens = if (tens > 0) -1 else 0 }
    val canBack = step > 0 || tens != 0
    BackHandler { back() }

    MenuBackdrop(MenuTheme.HOME) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
            val land = maxWidth > maxHeight
            val big = minOf(maxWidth, maxHeight) >= 600.dp
            val low = maxHeight < 420.dp
            Column(Modifier.widthIn(max = if (land) 1100.dp else 860.dp).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (canBack) Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) { BackButton(back) }
                    Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(when (step) { 0 -> R.string.age_question; 1 -> R.string.setup_month; 2 -> R.string.setup_day; else -> R.string.setup_check }),
                            fontSize = if (big) 38.sp else 22.sp, lineHeight = if (big) 44.sp else 26.sp, fontWeight = FontWeight.Bold, color = InkColor, textAlign = TextAlign.Center,
                            modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Paper.copy(alpha = 0.94f)).padding(horizontal = 18.dp, vertical = 8.dp)
                        )
                    }
                    if (canBack) Box(Modifier.size(56.dp))
                }
                Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = if (low) 6.dp else 14.dp), contentAlignment = Alignment.Center) {
                    when (step) {
                        0 -> when {
                            tens == 0 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.weight(1f, fill = false), contentAlignment = Alignment.Center) { Tiles((1..CHILD_AGES).map { "$it" }, if (land) 6 else 3, age - 1, if (big) 60.sp else 32.sp, big) { age = it + 1; step = 1 } }
                                val shape = RoundedCornerShape(20.dp)
                                Box(
                                    Modifier.padding(top = if (big) 20.dp else 10.dp).shadow(3.dp, shape).clip(shape).background(lerp(Color.White, Candy[4], if (age > CHILD_AGES) 0.85f else 0.5f)).border(3.dp, if (age > CHILD_AGES) InkColor else Color.White, shape)
                                        .clickable(role = Role.Button) { tens = -1 }.heightIn(min = if (big) 84.dp else if (low) 48.dp else 60.dp).padding(horizontal = if (big) 48.dp else 28.dp), contentAlignment = Alignment.Center
                                ) { Text(stringResource(R.string.setup_older), fontSize = if (big) 34.sp else 20.sp, fontWeight = FontWeight.Bold, color = InkColor, textAlign = TextAlign.Center) }
                            }
                            tens < 0 -> Tiles((1..9).map { val r = agesOf(it * 10); "${r.first}-${r.last}" }, if (land) 5 else 3, if (age > CHILD_AGES) age / 10 - 1 else -1, if (big) 44.sp else 24.sp, big) { tens = (it + 1) * 10 }
                            else -> agesOf(tens).toList().let { ages -> Tiles(ages.map { "$it" }, if (land) 5 else 3, ages.indexOf(age), if (big) 60.sp else 32.sp, big) { age = ages[it]; step = 1 } }
                        }
                        1 -> Tiles(Month.entries.map { it.getDisplayName(TextStyle.FULL_STANDALONE, locale) }, if (land) 4 else 3, month - 1, if (big) 34.sp else 17.sp, big) { month = it + 1; day = 0; step = 2 }
                        2 -> Tiles((1..Birthday.lastDay(age, month, today)).map { "$it" }, if (land) 8 else 5, day - 1, if (big) 40.sp else 20.sp, big) { day = it + 1; step = 3 }
                        else -> Birthday.birthOf(age, month, day, today)?.let { birth ->
                            Column(
                                Modifier.widthIn(max = if (big) 720.dp else 460.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Paper).padding(horizontal = if (big) 40.dp else 20.dp, vertical = if (low) 8.dp else if (big) 40.dp else 22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                val band = AgeBand.ofYears(age); val me = stringResource(R.string.setup_me)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AgeCake(band, Modifier.size(if (low) 44.dp else if (big) 170.dp else 84.dp))
                                    Text(pluralStringResource(R.plurals.setup_years, age, age), fontSize = if (low) 24.sp else if (big) 54.sp else 30.sp, fontWeight = FontWeight.Bold, color = InkColor, modifier = Modifier.padding(start = 16.dp))
                                }
                                Text(
                                    stringResource(R.string.setup_birth, birth.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)).replace(' ', '\u00A0')),
                                    fontSize = if (low) 16.sp else if (big) 28.sp else 18.sp, lineHeight = if (low) 20.sp else if (big) 36.sp else 24.sp, color = InkColor, textAlign = TextAlign.Center, modifier = Modifier.padding(top = if (low) 4.dp else if (big) 22.dp else 10.dp)
                                )
                                Box(
                                    Modifier.fillMaxWidth().padding(top = if (low) 6.dp else if (big) 30.dp else 18.dp).clip(RoundedCornerShape(18.dp)).background(Go).clickable(role = Role.Button) {
                                        // la date d'abord : dès que l'âge est là, le profil existe pour de bon
                                        Birthday.set(birth); Profiles.setAge(Profiles.current().id, band); if (age > CHILD_AGES) Profiles.nameGrownUp(Profiles.current().id, me); onDone()
                                    }.heightIn(min = if (big) 84.dp else if (low) 48.dp else 56.dp).padding(if (low) 6.dp else 12.dp), contentAlignment = Alignment.Center
                                ) { Text(stringResource(R.string.setup_start), fontSize = if (big) 32.sp else 21.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center) }
                            }
                        }
                    }
                }
                // à quoi sert la date : dit dès qu'on la demande
                if (step > 0) Text(
                    stringResource(R.string.setup_why), style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading), fontSize = if (big) 22.sp else 14.sp, lineHeight = if (big) 29.sp else 18.sp, color = InkColor, textAlign = TextAlign.Center,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Paper.copy(alpha = 0.94f)).padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
}

/** Des tuiles de papier qui remplissent la place, sans jamais défiler. */
@Composable
private fun Tiles(labels: List<String>, columns: Int, chosen: Int, text: TextUnit, big: Boolean, onPick: (Int) -> Unit) = BoxWithConstraints(contentAlignment = Alignment.Center) {
    val gap = if (big) 14.dp else 8.dp; val rows = (labels.size + columns - 1) / columns
    val h: Dp = min((maxHeight - gap * (rows - 1)) / rows, if (big) 168.dp else 104.dp)
    val w: Dp = min((maxWidth - gap * (columns - 1)) / columns, if (big) 280.dp else 190.dp)
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        for (r in 0 until rows) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (c in 0 until columns) {
                val i = r * columns + c
                if (i >= labels.size) { Box(Modifier.size(w, h)); continue }
                val on = i == chosen; val shape = RoundedCornerShape(min(20.dp, h / 3)); val tint = Candy[(c + r * (if (columns % 6 == 0) 1 else 2)) % Candy.size]
                Box(
                    Modifier.size(w, h).shadow(3.dp, shape).clip(shape).background(lerp(Color.White, tint, if (on) 0.85f else 0.5f)).border(3.dp, if (on) InkColor else Color.White, shape)
                        .clickable(role = Role.Button) { onPick(i) }, contentAlignment = Alignment.Center
                ) { Text(labels[i], fontSize = text, fontWeight = FontWeight.Bold, color = InkColor, textAlign = TextAlign.Center, maxLines = 1) }
            }
        }
    }
}
