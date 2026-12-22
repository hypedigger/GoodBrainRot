package com.goodbrainrot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.goodbrainrot.app.R
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.ChildProfile
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.shows
import com.goodbrainrot.app.ui.theme.InkColor

// ===========================================================================
// Âge d'un profil : choix de la tranche (gâteaux à 3, 5 ou 7 bougies) et réglages du parent.
// Ce que l'âge change vraiment est dans data/AgeRules.kt.
// ===========================================================================

private val AgePaper = Color(0xFFFFFDF6)
private val AgeGreen = Color(0xFF9BD3A0)

private fun ageColor(band: AgeBand): Color = when (band) {
    AgeBand.AGE_3_4 -> Color(0xFFFF8FA8)
    AgeBand.AGE_5_6 -> Color(0xFFFFB27A)
    AgeBand.AGE_7_PLUS -> Color(0xFF5ECFC7)
    AgeBand.UNSET -> Color(0xFFCBBFD6)
}

private fun candles(band: AgeBand): Int = when (band) {
    AgeBand.AGE_3_4 -> 3; AgeBand.AGE_5_6 -> 5; AgeBand.AGE_7_PLUS -> 7; AgeBand.UNSET -> 0
}

@Composable
fun ageLabel(band: AgeBand): String = stringResource(
    when (band) {
        AgeBand.AGE_3_4 -> R.string.age_3_4
        AgeBand.AGE_5_6 -> R.string.age_5_6
        AgeBand.AGE_7_PLUS -> R.string.age_7_plus
        AgeBand.UNSET -> R.string.age_unset
    }
)

/** Ce que la tranche d'âge change, en une phrase pour les parents. */
@Composable
fun ageEffect(band: AgeBand): String = stringResource(
    when (band) {
        AgeBand.AGE_3_4 -> R.string.age_effect_3_4
        AgeBand.AGE_5_6 -> R.string.age_effect_5_6
        AgeBand.AGE_7_PLUS -> R.string.age_effect_7_plus
        AgeBand.UNSET -> R.string.age_effect_unset
    }
)

/** Gâteau d'anniversaire dessiné, avec autant de bougies que l'âge du bas de la tranche. */
@Composable
fun AgeCake(band: AgeBand, modifier: Modifier = Modifier) {
    val color = ageColor(band)
    val n = candles(band)
    Canvas(modifier) {
        val w = size.width; val h = size.height
        // assiette, puis gâteau
        drawOval(Color(0xFFDDD3E6), Offset(w * 0.04f, h * 0.84f), Size(w * 0.92f, h * 0.14f))
        drawRoundRect(lerp(color, Color.White, 0.45f), Offset(w * 0.13f, h * 0.48f), Size(w * 0.74f, h * 0.43f), CornerRadius(w * 0.09f))
        drawRoundRect(color, Offset(w * 0.13f, h * 0.70f), Size(w * 0.74f, h * 0.065f))
        // glaçage qui coule
        val cream = Color(0xFFFFFFFF)
        drawRoundRect(color, Offset(w * 0.10f, h * 0.42f), Size(w * 0.80f, h * 0.15f), CornerRadius(w * 0.075f))
        for (k in 0 until 5) {
            val x = w * (0.20f + 0.15f * k)
            drawLine(color, Offset(x, h * 0.52f), Offset(x, h * (if (k % 2 == 0) 0.62f else 0.57f)), w * 0.10f, StrokeCap.Round)
        }
        drawLine(cream.copy(alpha = 0.6f), Offset(w * 0.18f, h * 0.465f), Offset(w * 0.50f, h * 0.465f), h * 0.025f, StrokeCap.Round)
        // bougies et flammes
        for (k in 0 until n) {
            val x = if (n == 1) w * 0.5f else w * (0.19f + 0.62f * k / (n - 1))
            val top = h * (if (k % 2 == 0) 0.22f else 0.26f)
            val cw = w * 0.052f
            drawLine(if (k % 2 == 0) Color(0xFF7FB3FF) else Color(0xFFB79AE8), Offset(x, top + cw / 2f), Offset(x, h * 0.42f), cw, StrokeCap.Round)
            drawOval(Color(0xFFFFA63D), Offset(x - w * 0.034f, top - h * 0.155f), Size(w * 0.068f, h * 0.14f))
            drawOval(Color(0xFFFFE27A), Offset(x - w * 0.018f, top - h * 0.095f), Size(w * 0.036f, h * 0.075f))
        }
    }
}

/** Les trois tranches d'âge, en grands boutons dessinés de même hauteur. */
@Composable
fun AgePicker(selected: AgeBand, onSelect: (AgeBand) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AgeBand.CHOICES.forEach { band ->
            val on = band == selected
            val shape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .weight(1f).fillMaxHeight()
                    .clip(shape)
                    .background(if (on) lerp(AgePaper, ageColor(band), 0.28f) else AgePaper)
                    .border(if (on) 3.dp else 1.dp, if (on) ageColor(band) else Color(0x33000000), shape)
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(band) }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)
                ) {
                    AgeCake(band, Modifier.size(width = 58.dp, height = 54.dp))
                    Text(
                        ageLabel(band), fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = InkColor,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp)
                    )
                }
                if (on) CheckBadge(Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp))
            }
        }
    }
}

/** Pastille « 5-6 ans » à côté d'un prénom. */
@Composable
fun AgeBadge(band: AgeBand, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(lerp(AgePaper, ageColor(band), 0.18f))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        if (band != AgeBand.UNSET) AgeCake(band, Modifier.padding(end = 4.dp).size(17.dp))
        Text(ageLabel(band), fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = InkColor)
    }
}

/** Bouton qu'il faut TOUJOURS maintenir 3 secondes (mode bébé ou non) : un enfant ne change pas son âge tout seul. */
@Composable
fun AgeHoldButton(text: String, onActivate: () -> Unit, modifier: Modifier = Modifier) {
    HoldGate(
        requireHold = true, hint = stringResource(R.string.age_hold_hint), onActivate = onActivate,
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFFFFE08A)).heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = InkColor, textAlign = TextAlign.Center)
            Text(stringResource(R.string.age_hold_short), fontSize = 11.sp, lineHeight = 14.sp, color = InkColor.copy(alpha = 0.75f), textAlign = TextAlign.Center)
        }
    }
}

/** Une activité masquée à un certain âge : son nom et son icône pour la liste des parents. */
private fun hiddenLabel(id: String): Pair<Int, Int> =
    if (id == AgeRules.HARD_SONGS) R.string.age_hard_songs to R.drawable.ic_learn
    else ALL_HUB_ENTRIES.first { it.route == id }.let { it.labelRes to (it.iconRes ?: R.drawable.ic_star) }

private val ALL_HUB_ENTRIES by lazy { TOP_HUBS.flatMap { hubChildren(it.route) } }

/** « Masqués : Crimson Sky, Drapeaux » — null si rien n'est masqué pour ce profil. */
@Composable
fun hiddenSummary(child: ChildProfile): String? {
    val names = AgeRules.of(child.age).hidden.filter { !child.shows(it) }.map { stringResource(hiddenLabel(it).first) }
    return if (names.isEmpty()) null else stringResource(R.string.age_hidden_list, names.joinToString(", "))
}

/**
 * Réglage de l'âge d'un profil par un parent, ouvert derrière [AgeHoldButton] : la tranche, ce qu'elle change, et les
 * activités masquées à cet âge, que l'on peut réafficher une par une. Tout s'applique tout de suite.
 */
@Composable
fun AgeSettingsDialog(childId: String, onDismiss: () -> Unit) {
    val v by Profiles.version
    val child = remember(v) { Profiles.list.firstOrNull { it.id == childId } } ?: return
    Dialog(onDismissRequest = onDismiss) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AvatarIcon(child.avatar, size = 38.dp)
                    Text(
                        stringResource(R.string.age_question_named, child.name),
                        fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, color = InkColor,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
                AgePicker(child.age, { Profiles.setAge(child.id, it) }, Modifier.padding(top = 12.dp))
                Text(
                    ageEffect(child.age), fontSize = 14.sp, lineHeight = 19.sp, color = InkColor,
                    modifier = Modifier.padding(top = 10.dp)
                )
                val hidden = AgeRules.of(child.age).hidden
                if (hidden.isNotEmpty()) {
                    Text(
                        stringResource(R.string.age_hidden_title), fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold,
                        color = InkColor, modifier = Modifier.padding(top = 14.dp)
                    )
                    Text(
                        stringResource(R.string.age_hidden_hint), fontSize = 13.sp, lineHeight = 17.sp,
                        color = InkColor.copy(alpha = 0.75f), modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                    )
                    hidden.forEach { id ->
                        val (label, icon) = hiddenLabel(id)
                        val on = child.shows(id)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth().padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(14.dp)).background(AgePaper)
                                .toggleable(value = on, role = Role.Switch) { Profiles.setAllowed(child.id, id, it) }
                                .padding(horizontal = 10.dp, vertical = 3.dp).heightIn(min = 48.dp)
                        ) {
                            Image(painterResource(icon), contentDescription = null, modifier = Modifier.size(32.dp))
                            Text(
                                stringResource(label), fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = InkColor,
                                modifier = Modifier.weight(1f).padding(horizontal = 10.dp)
                            )
                            Switch(checked = on, onCheckedChange = null)
                        }
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth().padding(top = 14.dp)
                        .clip(RoundedCornerShape(16.dp)).background(AgeGreen)
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .heightIn(min = 48.dp).padding(horizontal = 24.dp, vertical = 12.dp)
                ) { Text(stringResource(R.string.age_done), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                if (child.age != AgeBand.UNSET) TextButton(
                    onClick = { Profiles.setAge(child.id, AgeBand.UNSET) },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) { Text(stringResource(R.string.age_remove), fontSize = 14.sp, color = InkColor, textAlign = TextAlign.Center) }
            }
        }
    }
}

/**
 * L'âge du profil en cours, pour un parent : sa tranche, ce qu'elle change, et le bouton à maintenir pour la changer.
 * [onEdit] ouvre [AgeSettingsDialog], tenu par l'écran appelant (la carte disparaît dès qu'un âge est choisi).
 * [offer] (liste des profils) : seulement la proposition « quel âge ? », qui se ferme pour de bon avec « Non merci ».
 */
@Composable
fun AgeCard(child: ChildProfile, offer: Boolean, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(AgePaper)
            .border(1.dp, Color(0x22000000), RoundedCornerShape(18.dp)).padding(12.dp)
    ) {
        Text(
            if (offer) stringResource(R.string.age_offer, child.name) else ageEffect(child.age),
            fontSize = 14.sp, lineHeight = 19.sp, color = InkColor, modifier = Modifier.fillMaxWidth()
        )
        if (!offer) hiddenSummary(child)?.let {
            Text(it, fontSize = 13.sp, lineHeight = 17.sp, color = InkColor.copy(alpha = 0.75f), modifier = Modifier.fillMaxWidth().padding(top = 3.dp))
        }
        AgeHoldButton(
            stringResource(if (child.age == AgeBand.UNSET) R.string.age_choose else R.string.age_change),
            onActivate = onEdit, modifier = Modifier.padding(top = 8.dp)
        )
        if (offer) TextButton(onClick = { Profiles.setAgeAsked(child.id) }) {
            Text(stringResource(R.string.age_no_thanks), fontSize = 14.sp, color = InkColor)
        }
    }
}
