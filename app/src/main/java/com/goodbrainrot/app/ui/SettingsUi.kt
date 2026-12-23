package com.goodbrainrot.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.ui.theme.InkColor

// Pages des grands (options, espace parents, crédits) : des feuilles de papier posées sur le décor de l'accueil,
// sur une colonne en portrait, sur deux dès que la place le permet (téléphone couché, tablette).

/** Rouge et vert des boutons à texte blanc : assez foncés pour se lire (contraste supérieur à 4,5). */
internal val DangerRed = Color(0xFFB4304A)
internal val GoGreen = Color(0xFF23774A)
internal val AccentPink = Color(0xFFB93A73)

/** Une page : titre, onglets éventuels, puis [cards] ; les [left] premières vont dans la colonne de gauche. */
@Composable
internal fun SettingsPage(
    title: String, onBack: () -> Unit, iconRes: Int? = null, left: Int = 0, scrollKey: Any? = null,
    header: (@Composable () -> Unit)? = null, cards: List<@Composable ColumnScope.() -> Unit>
) = PaperScenery(MenuTheme.HOME) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val two = maxWidth >= 640.dp && cards.size > 1
        val inline = maxWidth >= 560.dp          // les onglets tiennent à côté du titre
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack = onBack)
                Row(Modifier.heightIn(min = 40.dp).menuGlass(14.dp).padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (iconRes != null) Image(painterResource(iconRes), null, Modifier.padding(end = 8.dp).size(28.dp))
                    Text(title, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = InkColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                }
                if (inline && header != null) Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) { header() }
            }
            if (!inline && header != null) header()
            val scroll = androidx.compose.runtime.key(scrollKey) { rememberScrollState() }
            Column(Modifier.bleed(bottomOnly = true).fillMaxSize().verticalScroll(scroll).padding(bottom = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()), horizontalAlignment = Alignment.CenterHorizontally) {
                val gap = Arrangement.spacedBy(12.dp)
                val pad = Modifier.widthIn(max = if (two) 1080.dp else 640.dp).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 20.dp)
                if (two) Row(pad, horizontalArrangement = gap) {
                    val n = if (left > 0) left else (cards.size + 1) / 2
                    Column(Modifier.weight(1f), verticalArrangement = gap) { cards.take(n).forEachIndexed { i, c -> Sheet(i, c) } }
                    Column(Modifier.weight(1f), verticalArrangement = gap) { cards.drop(n).forEachIndexed { i, c -> Sheet(i + n, c) } }
                } else Column(pad, verticalArrangement = gap) { cards.forEachIndexed { i, c -> Sheet(i, c) } }
            }
        }
    }
}

@Composable
private fun Sheet(seed: Int, content: @Composable ColumnScope.() -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides InkColor) {
        Column(Modifier.fillMaxWidth().quizPaper(seed * 5 + 2, 22.dp, lift = 4.dp).padding(horizontal = 18.dp, vertical = 15.dp), content = content)
    }

/** Titre d'une feuille. */
@Composable
internal fun SheetTitle(text: String, iconRes: Int? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
        if (iconRes != null) Image(painterResource(iconRes), null, Modifier.padding(end = 8.dp).size(26.dp))
        Text(text, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = InkColor, modifier = Modifier.semantics { heading() })
    }
}

/** Onglets : l'actif est plein, les autres se lisent aussi bien. */
@Composable
internal fun SettingsTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Row(
                Modifier.menuGlass(14.dp).then(if (on) Modifier.background(AccentPink) else Modifier)
                    .selectable(on, role = Role.Tab) { onSelect(i) }.heightIn(min = 44.dp).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else InkColor, maxLines = 1) }
        }
    }
}

/** Bouton plein à texte blanc. */
@Composable
internal fun SolidButton(text: String, color: Color, modifier: Modifier = Modifier, iconRes: Int? = null, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(color).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconRes != null) Image(painterResource(iconRes), null, Modifier.padding(end = 8.dp).size(20.dp))
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp)
    }
}
