package com.goodbrainrot.app.ui.sleuth

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar

@DrawableRes
private fun photo(a: Affair): Int = when (a) {
    Affair.CAKE -> R.drawable.sleuth_c_cake; Affair.CARROTS -> R.drawable.sleuth_c_carrots; Affair.SCARF -> R.drawable.sleuth_c_scarf; Affair.TEDDY -> R.drawable.sleuth_c_teddy
    Affair.BELL -> R.drawable.sleuth_c_bell; Affair.LANTERNS -> R.drawable.sleuth_c_lanterns; Affair.SNOWMAN -> R.drawable.sleuth_c_snowman; Affair.GHOST -> R.drawable.sleuth_c_ghost
    Affair.LETTER -> R.drawable.sleuth_c_letter; Affair.LIBRARY -> R.drawable.sleuth_c_library; Affair.SOCKS -> R.drawable.sleuth_c_socks; Affair.PARTY -> R.drawable.sleuth_c_party }
private val GEAR = intArrayOf(R.drawable.sleuth_g_glass, R.drawable.sleuth_g_hat, R.drawable.sleuth_g_badge); private val GEAR_NAME = intArrayOf(R.string.sleuth_gift_glass, R.string.sleuth_gift_hat, R.string.sleuth_gift_badge)

/** Le tableau des enquêtes, posé sur la table : une photo par affaire, son titre à lire, et la récompense au bout du chapitre. */
@Composable
internal fun Board(talk: Speech, reader: Reader, colours: Boolean, wide: Boolean, big: Boolean, low: Boolean, small: Boolean, onOpen: (Affair) -> Unit) {
    val scroll: ScrollState = rememberScrollState(); val next = SleuthProgress.next; val gap = if (big) 18.dp else 10.dp; var goal by remember { mutableIntStateOf(-1) }
    val top = if (low) 8.dp else 58.dp; val clear = with(LocalDensity.current) { top.roundToPx() }
    // le tableau s'ouvre sur le chapitre en cours, son titre sous les boutons du haut
    LaunchedEffect(goal) { if (goal > clear) scroll.scrollTo(goal - clear) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = if (wide && low) 58.dp else if (big) 28.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(top))
        for (ch in 0 until 3) Column(Modifier.widthIn(max = if (wide) 1180.dp else 720.dp).fillMaxWidth().onGloballyPositioned { if (goal < 0 && (next ?: Affair.CAKE).chapter == ch) goal = it.positionInParent().y.toInt() }.padding(bottom = if (big) 26.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
            Header(ch, big, low)
            val all = Affair.entries.filter { it.chapter == ch }; val cols = if (wide) 4 else 2
            for (line in all.chunked(cols)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) { for (a in line) Card(a, a == next, talk, reader, colours, big, small || low, Modifier.weight(1f), onOpen) }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/** Le chapitre : ses quatre étapes, et ce qu'on gagne au bout. */
@Composable
private fun Header(ch: Int, big: Boolean, low: Boolean) {
    val won = SleuthProgress.won(ch); val side = if (big) 88.dp else if (low) 54.dp else 62.dp; val prize = stringResource(GEAR_NAME[ch])
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Row(Modifier.quizPaper(251 + ch, 18.dp, color = Color(0xFFFBF1DA), lift = 5.dp).padding(start = if (big) 24.dp else 16.dp, end = if (big) 40.dp else 32.dp, top = if (low) 4.dp else 8.dp, bottom = if (low) 4.dp else 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (big) 18.dp else 11.dp)) {
            Text(stringResource(R.string.sleuth_chapter, ch + 1), fontFamily = SchoolFont, fontSize = (if (big) 32 else 22).sp, color = ReadInk, maxLines = 1, softWrap = false)
            for (a in Affair.entries) if (a.chapter == ch) Canvas(Modifier.size(if (big) 26.dp else 17.dp)) { val on = SleuthProgress.done(a); drawCircle(if (on) Color(0xFFD9962B) else Color(0x33806040)); if (on) drawCircle(Color(0xFFF4C766), size.width * 0.30f, Offset(size.width * 0.44f, size.height * 0.42f)) }
        }
        Box(Modifier.offset(x = (-14).dp).size(side).graphicsLayer { rotationZ = 5f }.shadow(5.dp, RoundedCornerShape(6.dp)).background(Color(0xFFFFFBEF), RoundedCornerShape(6.dp)).padding(if (big) 6.dp else 4.dp).semantics { if (won) contentDescription = prize }, contentAlignment = Alignment.Center) {
            if (won) Image(painterResource(GEAR[ch]), null, Modifier.fillMaxSize().clip(RoundedCornerShape(3.dp)), contentScale = ContentScale.Crop) else Secret(Modifier.fillMaxSize())
        }
    }
}

/** Ce qu'on ne connaît pas encore : du papier brun et un point d'interrogation. */
@Composable
private fun Secret(m: Modifier) = Box(m.clip(RoundedCornerShape(3.dp)).background(Brush.linearGradient(listOf(Color(0xFFB99B72), Color(0xFF97784F)))), contentAlignment = Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) { for (k in 0 until 9) drawLine(Color(0x14000000), Offset(0f, size.height * (k + 0.5f) / 9f), Offset(size.width, size.height * (k + 0.2f) / 9f), 1.5f) }
    Text("?", fontFamily = SchoolFont, fontSize = 34.sp, color = Color(0xCCFFF3D8)) }

/** Une photo d'affaire et son titre. */
@Composable
private fun Card(a: Affair, fresh: Boolean, talk: Speech, reader: Reader, colours: Boolean, big: Boolean, tight: Boolean, m: Modifier, onOpen: (Affair) -> Unit) {
    val open = SleuthProgress.open(a) || everything; val title = talk.title(a); val lean = floatArrayOf(-1.3f, 0.9f, -0.7f, 1.4f)[a.ordinal % 4]; val locked = stringResource(R.string.sleuth_locked); val context = LocalContext.current
    val beat = if (fresh) rememberInfiniteTransition(label = "suite").animateFloat(0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "suite").value else 0f
    Column(m.graphicsLayer { rotationZ = lean; val k = 1f + 0.014f * beat; scaleX = k; scaleY = k }.shadow(if (open) 8.dp else 3.dp, RoundedCornerShape(8.dp)).background(if (open) Color(0xFFFFFBEF) else Color(0xFFE2D3B4), RoundedCornerShape(8.dp)).then(if (fresh) Modifier.border(3.dp, Color(0xFFE0A02E).copy(alpha = 0.55f + 0.45f * beat), RoundedCornerShape(8.dp)) else Modifier)
        .clickable(remember { MutableInteractionSource() }, null, enabled = open, role = Role.Button) { Haptics.tap(context); Sfx.play("rl_paper_1", 0.7f); onOpen(a) }.semantics { contentDescription = if (open) title else locked; if (!open) disabled() }.padding(if (big) 9.dp else 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.42f)) {
            if (open) Image(painterResource(photo(a)), null, Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)), contentScale = ContentScale.Crop) else Secret(Modifier.fillMaxSize())
            val n = SleuthProgress.stars(a); if (n > 0) Row(Modifier.align(Alignment.BottomEnd).padding(4.dp).background(Color(0xE6FFFBEF), RoundedCornerShape(50)).padding(horizontal = 6.dp, vertical = 2.dp)) { for (k in 0 until 3) Canvas(Modifier.size(if (big) 28.dp else 19.dp)) { if (k < n) quizStar(center, size.width * 0.46f, true) else drawCircle(Color(0x33806040), size.width * 0.12f) } }
            if (open) SayButton(if (big) 46.dp else 34.dp, stringResource(R.string.sleuth_listen), Modifier.align(Alignment.TopEnd).padding(4.dp)) { reader.line(title) }
        }
        Box(Modifier.fillMaxWidth().height(if (big) 88.dp else 58.dp).padding(horizontal = 2.dp), contentAlignment = Alignment.Center) { if (open) ReadText(title, reader, colours, if (big) 31f else 21f, Modifier.fillMaxWidth(), if (big) 25f else 17f, 2, align = TextAlign.Center, tappable = false) else Canvas(Modifier.size(44.dp, 12.dp)) { for (k in 0..2) drawCircle(Color(0x40806040), size.height * 0.28f, Offset(size.width * (0.2f + 0.3f * k), size.height / 2f)) } }
    }
}
