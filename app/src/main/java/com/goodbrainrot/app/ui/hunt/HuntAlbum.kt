package com.goodbrainrot.app.ui.hunt

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.DangerRed
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.SolidButton
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.theme.InkColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** « Mes trouvailles » : les autocollants rangés par couleur. Un toucher en montre un en grand ; effacer demande d'appuyer longtemps. */
@Composable
internal fun HuntAlbum(full: Boolean, onChange: () -> Unit, onClose: () -> Unit) {
    var all by remember { mutableStateOf(HuntFinds.list()) }; var open by remember { mutableStateOf<Find?>(null) }
    val back = { if (open != null) open = null else onClose() }; BackHandler { back() }
    Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFFFF6E4), Color(0xFFF3DDBD)))).clickable(remember { MutableInteractionSource() }, null) { })
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) { BackButton(onBack = back); QuizText(stringResource(R.string.hunt_finds), 25f, Modifier.weight(1f, fill = false), color = INK) }
        val f = open
        if (f != null) Big(f) { if (f.file.delete()) { all = HuntFinds.list(); onChange(); open = null } }
        else if (all.isEmpty()) Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { QuizText(stringResource(R.string.hunt_empty), 23f, maxLines = 3, color = INK) }
        else {
            val rows = remember(all) { (Hue.entries + null).map { h -> h to all.filter { it.hue == h } }.filter { it.second.isNotEmpty() } }
            LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (full) item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.fillMaxWidth().quizPaper(9, 18.dp, color = Color(0xFFFFE9A8), lift = 2.dp).padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) { QuizText(stringResource(R.string.hunt_full), 17f, maxLines = 4, weight = FontWeight.Bold, color = INK) } }
                for ((h, l) in rows) {
                    item(key = h?.key ?: "round", span = { GridItemSpan(maxLineSpan) }) { Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Row(Modifier.quizPaper(h?.ordinal ?: 11, 18.dp, color = lerp(paint(h), Color(0xFFFFFBF2), 0.74f), lift = 2.dp).padding(start = 8.dp, end = 14.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Canvas(Modifier.size(30.dp)) { if (h == null) hoop() else drop(h.color) }; QuizText(stringResource(h?.label ?: R.string.hunt_round), 19f, color = INK); QuizText("${l.size}", 17f, color = INK.copy(alpha = 0.75f)) } } }
                    items(l, key = { it.key }) { p -> val name = stringResource(p.hue?.label ?: R.string.hunt_round)
                        Box(Modifier.aspectRatio(1f).graphicsLayer { rotationZ = (p.key.hashCode() and 7) - 3.5f }.clickable(remember { MutableInteractionSource() }, null, role = Role.Image) { SoundEngine.playUi(); open = p }.semantics { contentDescription = name }) { picture(p.file, true)?.let { Image(it, null, Modifier.fillMaxSize()) } } }
                }
            }
        }
    }
}
@Composable
private fun Big(f: Find, onDelete: () -> Unit) {
    val name = stringResource(f.hue?.label ?: R.string.hunt_round); val pop = remember { Animatable(0.6f) }; LaunchedEffect(f) { pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 320f)) }
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
        val art: @Composable (Modifier) -> Unit = { m -> Box(m.clickable(remember { MutableInteractionSource() }, null) { if (f.hue != null) Tts.speak(name); Sfx.play("vv_pick1", 0.4f) }, contentAlignment = Alignment.Center) { picture(f.file, false)?.let { Image(it, name, Modifier.aspectRatio(1f, matchHeightConstraintsFirst = true).graphicsLayer { scaleX = pop.value; scaleY = pop.value }) } } }
        val tag: @Composable () -> Unit = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Canvas(Modifier.size(40.dp)) { if (f.hue == null) hoop() else drop(f.hue.color) }; QuizText(name, 28f, color = INK) } }
        if (maxWidth > maxHeight) Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) { art(Modifier.weight(1f)); Column(Modifier.weight(0.8f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) { tag(); Hold(stringResource(R.string.dino_hold), onDelete) } }
        else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { art(Modifier.weight(1f).fillMaxWidth()); tag(); Hold(stringResource(R.string.dino_hold), onDelete) }
    }
}
@Composable
internal fun picture(f: File, small: Boolean): ImageBitmap? = produceState<ImageBitmap?>(null, f, small) { value = withContext(Dispatchers.IO) { HuntFinds.load(f, small)?.asImageBitmap() } }.value

/** Effacer demande de garder le doigt posé une seconde : jamais par accident. */
@Composable
private fun Hold(label: String, onDone: () -> Unit) {
    val k = remember { Animatable(0f) }; val scope = rememberCoroutineScope()
    Row(Modifier.quizPaper(17, 22.dp, color = Color(0xFFFFE3DC)).semantics { contentDescription = label }.pointerInput(Unit) { detectTapGestures(onPress = { val j = scope.launch { k.animateTo(1f, tween(1100)); onDone() }; tryAwaitRelease(); j.cancel(); k.snapTo(0f) }) }.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(Modifier.size(34.dp)) { bin(); drawArc(Color(0xFFE5533D), -90f, 360f * k.value, false, style = Stroke(size.width * 0.1f, cap = StrokeCap.Round)) }; QuizText(label, 17f, Modifier.weight(1f, fill = false), maxLines = 2, color = INK)
    }
}

/** Espace parents : ce que fait la caméra, et tout effacer. */
@Composable
internal fun HuntCard(child: String) {
    var n by remember(child) { mutableIntStateOf(HuntFinds.list().size) }; var sure by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) { Canvas(Modifier.padding(end = 8.dp).size(24.dp)) { drop(Hue.PURPLE.color) }; Text(stringResource(R.string.activity_hunt), fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold) }
    Text(stringResource(R.string.hunt_parent), fontSize = 14.sp, lineHeight = 19.sp, color = InkColor, modifier = Modifier.padding(top = 6.dp))
    if (n > 0) { Text(stringResource(R.string.hunt_count, n), fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, color = InkColor, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp)); SolidButton(stringResource(R.string.hunt_delete), DangerRed, iconRes = R.drawable.ic_trash) { sure = true } }
    if (sure) AlertDialog(onDismissRequest = { sure = false }, title = { Text(stringResource(R.string.hunt_delete)) }, text = { Text(stringResource(R.string.hunt_delete_text, child)) },
        confirmButton = { TextButton(onClick = { sure = false; HuntFinds.clear(); n = HuntFinds.list().size }) { Text(stringResource(R.string.scores_reset_yes), color = Color(0xFFB23A4A), fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { sure = false }) { Text(stringResource(R.string.shell_cancel)) } })
}
