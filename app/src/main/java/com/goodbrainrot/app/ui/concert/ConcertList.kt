package com.goodbrainrot.app.ui.concert

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.LearnInstrument
import com.goodbrainrot.app.ui.LearnSong
import com.goodbrainrot.app.ui.MenuBackdrop
import com.goodbrainrot.app.ui.MenuTheme
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.QuizTileContent
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.learnSongs
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.songSticker
import kotlinx.coroutines.delay

private class Bill(val inst: LearnInstrument, val song: LearnSong, val known: Boolean)

/**
 * Musique › Le concert : une affiche par morceau. Ceux que l'enfant sait jouer ouvrent la scène ; les autres ouvrent leur
 * leçon (rien n'est fermé). Les siens d'abord.
 */
@Composable
fun ConcertListScreen(onPlay: (LearnInstrument, String) -> Unit, onLearn: (LearnInstrument, String) -> Unit, onBack: () -> Unit) {
    val version by Profiles.version
    val context = androidx.compose.ui.platform.LocalContext.current
    val learned = Settings.learnedSongs()
    val bills = remember(version, learned) {
        val top = Profiles.current().let { AgeRules.maxSongLevel(it.age, it.allowed) }
        LearnInstrument.entries.flatMap { i -> learnSongs(i).map { s -> Bill(i, s, "${i.key}:${s.id}" in learned) } }.filter { it.known || it.song.level <= top }.sortedBy { it.song.level }
    }
    val mine = bills.filter { it.known }; val others = bills.filter { !it.known }
    LaunchedEffect(mine) { ConcertAudio.warm(context, mine.take(6).map { it.inst to it.song }) }
    val big = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
    MenuBackdrop(MenuTheme.MUSIC) {
        Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack = onBack)
                Box(Modifier.padding(start = 2.dp).heightIn(min = 40.dp).menuGlass(14.dp).padding(horizontal = 16.dp, vertical = 5.dp), contentAlignment = Alignment.Center) { QuizText(stringResource(R.string.activity_concert), maxSp = 22f) }
            }
            LazyVerticalGrid(
                GridCells.Adaptive(if (big) 210.dp else 148.dp), Modifier.bleed(bottomOnly = true).fillMaxSize().padding(top = 6.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 22.dp + WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                for ((title, list) in listOf(R.string.concert_ready to mine, R.string.concert_to_learn to others)) {
                    if (list.isEmpty()) continue
                    item(span = { GridItemSpan(maxLineSpan) }, key = "h$title") { Row { Box(Modifier.menuGlass(12.dp).padding(horizontal = 14.dp, vertical = 4.dp)) { QuizText(stringResource(title), maxSp = 17f) } } }
                    itemsIndexed(list, key = { _, b -> "${b.inst.key}:${b.song.id}" }) { i, b -> Poster(b, i) { if (b.known) onPlay(b.inst, b.song.id) else onLearn(b.inst, b.song.id) } }
                }
            }
        }
    }
}

private val PosterInks = listOf(Color(0xFFE4506A), Color(0xFF4C7BE0), Color(0xFF38A67A), Color(0xFFEE8A2B), Color(0xFF8B62D8))

/** Affiche de concert : rayons de projecteur, l'image du morceau, son titre ; en bas à droite, « jouer » ou « apprendre ». */
@Composable
private fun Poster(b: Bill, index: Int, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.93f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "press")
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(45L * index.coerceAtMost(8)); appear.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 250f)) }
    val ink = PosterInks[index % PosterInks.size]; val tilt = floatArrayOf(-1.4f, 1.1f, -0.7f, 1.6f)[index % 4]
    Box(
        Modifier.fillMaxWidth().aspectRatio(0.86f)
            .graphicsLayer { val s = press * (0.6f + 0.4f * appear.value); scaleX = s; scaleY = s; rotationZ = tilt; alpha = appear.value.coerceIn(0f, 1f) }
            .quizPaper(index * 3 + 5, 14.dp).clickable(source, null, role = Role.Button, onClick = onClick).padding(8.dp)
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().weight(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val dull = if (b.known) 1f else 0.45f
                    drawRect(Brush.verticalGradient(listOf(ink, androidx.compose.ui.graphics.lerp(ink, Color.Black, 0.28f))), alpha = dull)
                    val c = Offset(size.width / 2f, size.height * 0.52f)
                    for (k in 0 until 12) { val a = k * 30f; val p = Path().apply { moveTo(c.x, c.y); val r = size.width; 
                        fun q(d: Float) = Offset(c.x + r * kotlin.math.cos(Math.toRadians(d.toDouble())).toFloat(), c.y + r * kotlin.math.sin(Math.toRadians(d.toDouble())).toFloat())
                        lineTo(q(a - 7f).x, q(a - 7f).y); lineTo(q(a + 7f).x, q(a + 7f).y); close() }; drawPath(p, Color.White.copy(alpha = 0.16f)) }
                    drawCircle(Color(0xFFFFFBEF), size.minDimension * 0.38f, c)
                }
                QuizTileContent(songSticker(b.song), Modifier.fillMaxSize(0.62f))
            }
            QuizText(stringResource(b.song.titleRes), maxSp = 15.5f, minSp = 9f, maxLines = 2, modifier = Modifier.fillMaxWidth().height(40.dp).padding(top = 3.dp, end = 39.dp))
        }
        Image(painterResource(b.inst.iconRes), null, Modifier.align(Alignment.TopStart).size(34.dp).clip(CircleShape).background(Color(0xE6FFFFFF)).padding(3.dp))
        val badge = Modifier.align(Alignment.BottomEnd).size(38.dp).shadow(3.dp, CircleShape).clip(CircleShape)
        if (b.known) Canvas(badge.background(Brush.verticalGradient(listOf(Color(0xFFFFD45E), Color(0xFFF2A01E))))) {
            val w = size.width; val p = Path().apply { moveTo(w * 0.40f, w * 0.29f); lineTo(w * 0.72f, w * 0.5f); lineTo(w * 0.40f, w * 0.71f); close() }
            drawPath(p, Color.White); drawPath(p, Color.White, style = Stroke(w * 0.10f, join = StrokeJoin.Round))
        } else Image(painterResource(R.drawable.ic_learn), stringResource(R.string.learn_start), badge.background(Color(0xFFFFF1BF)).padding(4.dp))
    }
}
