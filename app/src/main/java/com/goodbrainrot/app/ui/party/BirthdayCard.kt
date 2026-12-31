package com.goodbrainrot.app.ui.party

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.ui.theme.InkColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

/** Espace parents : la date d'anniversaire de l'enfant (facultative), et la répétition de la fête. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BirthdayCard(onParty: () -> Unit) {
    val v = Birthday.version.intValue; val p by Profiles.version
    val date = remember(v, p) { Birthday.date() }
    var edit by remember { mutableStateOf(false) }
    if (edit) BirthdayDialog(date) { edit = false }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.padding(end = 8.dp).size(24.dp)) { candle() }
        Text(stringResource(R.string.birthday_title) + (date?.let { " · " + it.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Tts.currentLocale())) } ?: ""), fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, color = InkColor)
    }
    Text(stringResource(R.string.birthday_text), fontSize = 14.sp, lineHeight = 19.sp, color = InkColor, modifier = Modifier.padding(top = 6.dp))
    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(stringResource(if (date == null) R.string.birthday_set else R.string.birthday_change), Color(0xFFFFE08A), InkColor) { edit = true }
        Pill(stringResource(R.string.birthday_rehearse), Color(0xFFFFC7D8), InkColor, onParty)
    }
}

@Composable
private fun Pill(text: String, back: Color, ink: Color, onClick: () -> Unit) = Box(
    Modifier.clip(RoundedCornerShape(14.dp)).background(back).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center
) { Text(text, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = ink, textAlign = TextAlign.Center) }

@Composable
private fun BirthdayDialog(date: LocalDate?, onDismiss: () -> Unit) {
    val now = remember { LocalDate.now() }
    var d by remember { mutableStateOf(date ?: now.minusYears(5)) }
    fun move(day: Int, month: Int, year: Int) { val y = year.coerceIn(now.year - 100, now.year); val n = Birthday.safe(day, month, y); d = if (n.isAfter(now)) now else n }
    Dialog(onDismissRequest = onDismiss) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.birthday_title), fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, color = InkColor)
                val last = d.lengthOfMonth()
                Stepper(stringResource(R.string.birthday_day), "${d.dayOfMonth}", { move(if (d.dayOfMonth == 1) last else d.dayOfMonth - 1, d.monthValue, d.year) }) { move(if (d.dayOfMonth == last) 1 else d.dayOfMonth + 1, d.monthValue, d.year) }
                Stepper(stringResource(R.string.birthday_month), d.month.getDisplayName(TextStyle.FULL_STANDALONE, Tts.currentLocale()), { move(d.dayOfMonth, if (d.monthValue == 1) 12 else d.monthValue - 1, d.year) }) { move(d.dayOfMonth, d.monthValue % 12 + 1, d.year) }
                Stepper(stringResource(R.string.birthday_year), "${d.year}", { move(d.dayOfMonth, d.monthValue, d.year - 1) }, tens = { move(d.dayOfMonth, d.monthValue, d.year + it) }) { move(d.dayOfMonth, d.monthValue, d.year + 1) }
                Box(
                    Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF3C9A62)).clickable(role = Role.Button) { Birthday.set(d); onDismiss() }.heightIn(min = 48.dp).padding(12.dp), contentAlignment = Alignment.Center
                ) { Text(stringResource(R.string.age_done), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                TextButton(onClick = { if (date != null) Birthday.set(null); onDismiss() }) { Text(stringResource(if (date != null) R.string.birthday_remove else R.string.shell_cancel), fontSize = 14.sp, color = InkColor, textAlign = TextAlign.Center) }
            }
        }
    }
}

/** Une valeur entre un « moins » et un « plus » ; [tens] ajoute les pas de dix (l'année d'un adulte). */
@Composable
private fun Stepper(label: String, value: String, onLess: () -> Unit, tens: ((Int) -> Unit)? = null, onMore: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 13.sp, color = InkColor.copy(alpha = 0.8f))
        Row(Modifier.fillMaxWidth().padding(top = 2.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFF6E3)), verticalAlignment = Alignment.CenterVertically) {
            @Composable fun key(plus: Boolean, onClick: () -> Unit) = Box(Modifier.clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "$label ${if (plus) "+" else "−"}" }.size(56.dp, 48.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(18.dp)) { val c = size.height / 2; drawLine(InkColor, androidx.compose.ui.geometry.Offset(0f, c), androidx.compose.ui.geometry.Offset(size.width, c), 3.dp.toPx(), StrokeCap.Round); if (plus) drawLine(InkColor, androidx.compose.ui.geometry.Offset(c, 0f), androidx.compose.ui.geometry.Offset(c, size.height), 3.dp.toPx(), StrokeCap.Round) } }
            @Composable fun ten(n: Int) { if (tens != null) Box(Modifier.clickable(role = Role.Button) { tens(n) }.semantics { contentDescription = "$label ${if (n > 0) "+10" else "−10"}" }.size(48.dp), contentAlignment = Alignment.Center) { Text(if (n > 0) "+10" else "−10", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = InkColor, maxLines = 1) } }
            ten(-10); key(false, onLess)
            Text(value, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = InkColor, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
            key(true, onMore); ten(10)
        }
    }
}
