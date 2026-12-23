package com.goodbrainrot.app.ui

import androidx.compose.ui.platform.LocalConfiguration
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Instruments
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.ui.theme.InkColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Son des écrans d'apprentissage : le vrai piano / le xylophone choisi dans l'écran libre (bois ou jouet). */
internal object LearnSound {
    /** Charge les échantillons et attend qu'ils soient décodés (borné : au pire on joue en synthèse). */
    suspend fun prepare(context: Context, inst: LearnInstrument) {
        val sampler = if (inst == LearnInstrument.PIANO) Instruments.piano else Instruments.xylophone
        withContext(Dispatchers.IO) { sampler.preload(context) }
        var waited = 0
        while (!sampler.isReady && waited < 4000) { delay(40); waited += 40 }
    }

    fun play(inst: LearnInstrument, midi: Int) {
        val f = learnFreq(inst, midi)
        if (inst == LearnInstrument.PIANO) {
            if (!Instruments.piano.play(f)) SoundEngine.playToyPiano(f)
        } else if (!(Settings.xylophoneReal.value && Instruments.xylophone.play(f))) {
            SoundEngine.playXylo(f)
        }
    }
}

/** Couleurs des boutons « écouter » (une par ligne, dans l'ordre) — celles des découpes du menu. */
private val ListenColors = listOf(
    Color(0xFFFF8FA8), Color(0xFFFFB27A), Color(0xFFFFC83D),
    Color(0xFF6FDB9C), Color(0xFF5ECFC7), Color(0xFF7FB3FF)
)
private val RowPaper = Color(0xFFFFFDF6)
internal val LearnDoneGreen = Color(0xFF43A047)

/** Niveau de difficulté : couleur (vert, orange, rouge) et libellé. */
private val LevelColors = listOf(Color(0xFF3DA35D), Color(0xFFF08C1A), Color(0xFFE0443E))
private val LevelLabels = listOf(R.string.learn_level_easy, R.string.learn_level_medium, R.string.learn_level_hard)

/**
 * Liste des morceaux d'un instrument, du plus facile au plus difficile : à gauche « écouter » (le morceau entier ;
 * retaper arrête), au milieu le titre, son niveau (pastille verte / orange / rouge, 1 à 3 points) et une coche
 * verte quand ce profil l'a appris, à droite « apprendre » (ouvre la leçon).
 */
@Composable
fun LearnListScreen(inst: LearnInstrument, onOpenLesson: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val learned = Settings.learnedSongs()
    // selon l'âge du profil, seulement les morceaux faciles ; un morceau déjà appris ne disparaît jamais
    val profileVersion by Profiles.version
    val maxLevel = remember(profileVersion) { Profiles.current().let { AgeRules.maxSongLevel(it.age, it.allowed) } }
    val songs = learnSongs(inst).filter { it.level <= maxLevel || "${inst.key}:${it.id}" in learned }
    val scope = rememberCoroutineScope()
    var playing by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    val job = remember { arrayOfNulls<Job>(1) }

    fun stop() {
        job[0]?.cancel(); job[0] = null
        playing = null
    }
    LaunchedEffect(inst) { LearnSound.prepare(context, inst) }
    StopInstrumentSoundsOnLeave(onStop = { stop() })

    fun listen(song: LearnSong) {
        val again = playing == song.id
        stop()
        SoundEngine.stopAll()
        if (again) return
        playing = song.id
        progress = 0f
        job[0] = scope.launch {
            LearnSound.prepare(context, inst)
            val total = song.beats.sum()
            var done = 0f
            for (i in 0 until song.size) {
                LearnSound.play(inst, song.notes[i])
                done += song.beats[i]
                progress = done / total
                delay(song.noteMs(i))
            }
            delay(500)
            playing = null
        }
    }

    MenuBackdrop(MenuTheme.MUSIC) {
        Column(modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                BackButton(onBack = { stop(); onBack() })
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 2.dp).heightIn(min = 40.dp).menuGlass(14.dp)
                        .padding(start = 8.dp, end = 16.dp, top = 2.dp, bottom = 2.dp)
                ) {
                    Image(painterResource(inst.iconRes), contentDescription = null, modifier = Modifier.size(34.dp))
                    Text(
                        text = stringResource(inst.titleRes), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                        color = InkColor, maxLines = 1, modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) 252.dp else 320.dp),
                modifier = Modifier.fillMaxSize().padding(top = 10.dp),
                contentPadding = PaddingValues(bottom = 20.dp, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(songs, key = { _, s -> s.id }) { index, song ->
                    SongRow(
                        song = song,
                        index = index,
                        learned = "${inst.key}:${song.id}" in learned,
                        playing = playing == song.id,
                        progress = if (playing == song.id) progress else 0f,
                        onListen = { listen(song) },
                        onLearn = { stop(); SoundEngine.stopAll(); onOpenLesson(song.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SongRow(
    song: LearnSong,
    index: Int,
    learned: Boolean,
    playing: Boolean,
    progress: Float,
    onListen: () -> Unit,
    onLearn: () -> Unit
) {
    val color = ListenColors[index % ListenColors.size]
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(40L * index.coerceAtMost(8))
        appear.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 260f))
    }
    val shown by animateFloatAsState(progress, tween(260), label = "progress")
    val bg by animateColorAsState(if (playing) lerp(RowPaper, color, 0.22f) else RowPaper, label = "rowBg")
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(82.dp)
            .graphicsLayer {
                val s = 0.85f + 0.15f * appear.value
                scaleX = s; scaleY = s
                alpha = appear.value.coerceIn(0f, 1f)
            }
            .shadow(5.dp, shape, clip = false, ambientColor = Color(0x553C2814), spotColor = Color(0x553C2814))
            .clip(shape)
            .background(bg)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
            val listenLabel = stringResource(if (playing) R.string.learn_stop else R.string.learn_listen)
            PressBox(onClick = onListen, modifier = Modifier.size(56.dp).semantics { contentDescription = listenLabel }) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .shadow(3.dp, CircleShape, clip = false)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.25f), color)))
                        .border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                ) {
                    Canvas(Modifier.size(22.dp)) {
                        val w = size.width; val h = size.height
                        if (playing) {
                            drawRoundRect(Color.White, Offset(w * 0.12f, h * 0.12f), Size(w * 0.76f, h * 0.76f), CornerRadius(w * 0.14f))
                        } else {
                            val p = Path()
                            p.moveTo(w * 0.22f, h * 0.08f); p.lineTo(w * 0.94f, h * 0.5f); p.lineTo(w * 0.22f, h * 0.92f); p.close()
                            drawPath(p, Color.White)
                            drawPath(p, Color.White, style = Stroke(width = w * 0.12f, join = StrokeJoin.Round))
                        }
                    }
                }
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    var k by remember(song.id) { mutableStateOf(1f) }        // (un long titre rétrécit au lieu d'être coupé)
                    Text(
                        text = stringResource(song.titleRes), fontSize = 17.sp * k, lineHeight = 19.sp * k,
                        onTextLayout = { if (it.hasVisualOverflow && k > 0.65f) k *= 0.93f },
                        fontWeight = FontWeight.Bold, color = InkColor, maxLines = 2,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (learned) {
                        val learnedLabel = stringResource(R.string.learn_learned)
                        CheckBadge(Modifier.padding(start = 6.dp).size(22.dp).semantics { contentDescription = learnedLabel })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 5.dp)) {
                    LevelPill(song.level)
                    // le morceau avance pendant l'écoute
                    if (playing) {
                        Box(
                            modifier = Modifier.padding(start = 8.dp).weight(1f).height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(InkColor.copy(alpha = 0.12f))
                        ) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(shown.coerceIn(0f, 1f)).background(lerp(color, InkColor, 0.25f)))
                        }
                    }
                }
            }
            val learnLabel = stringResource(R.string.learn_start)
            PressBox(onClick = onLearn, modifier = Modifier.width(64.dp).height(58.dp).semantics { contentDescription = learnLabel }) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .shadow(3.dp, RoundedCornerShape(18.dp), clip = false)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFFFFF4C9), Color(0xFFFFE08A))))
                        .border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(18.dp))
                ) {
                    Image(painterResource(R.drawable.ic_learn), contentDescription = null, modifier = Modifier.size(46.dp))
                }
            }
        }
    }
}

/** Pastille de niveau : 1 à 3 points pleins (lisible sans les couleurs) et le mot Facile / Moyen / Difficile. */
@Composable
private fun LevelPill(level: Int) {
    val l = (level - 1).coerceIn(0, 2)
    val c = LevelColors[l]
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.copy(alpha = 0.14f))
            .border(1.dp, c.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .padding(start = 6.dp, end = 8.dp, top = 1.dp, bottom = 1.dp)
    ) {
        Canvas(Modifier.size(width = 26.dp, height = 8.dp)) {
            val r = size.height / 2f
            for (k in 0 until 3) {
                val center = Offset(r + k * (size.width - 2 * r) / 2f, r)
                if (k <= l) drawCircle(c, r, center)
                else drawCircle(c.copy(alpha = 0.55f), r - 0.6.dp.toPx(), center, style = Stroke(1.2.dp.toPx()))
            }
        }
        Text(
            text = stringResource(LevelLabels[l]), fontSize = 12.sp, lineHeight = 14.sp,
            fontWeight = FontWeight.Bold, color = lerp(c, InkColor, 0.35f), maxLines = 1,
            modifier = Modifier.padding(start = 5.dp)
        )
    }
}

/** Bouton qui s'enfonce sous le doigt (même ressort que les découpes du menu). */
@Composable
private fun PressBox(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "press")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer { scaleX = press; scaleY = press }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
    ) { content() }
}

/** Pastille verte cochée : morceau appris. */
@Composable
internal fun CheckBadge(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        drawCircle(LearnDoneGreen)
        drawCircle(Color.White.copy(alpha = 0.7f), radius = w / 2f, style = Stroke(w * 0.08f))
        val p = Path()
        p.moveTo(w * 0.27f, w * 0.52f); p.lineTo(w * 0.44f, w * 0.68f); p.lineTo(w * 0.74f, w * 0.34f)
        drawPath(p, Color.White, style = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Icône « réécouter » : une flèche qui fait le tour. */
@Composable
internal fun ReplayIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val stroke = w * 0.13f
        val r = w * 0.33f
        drawArc(
            color, startAngle = -50f, sweepAngle = 285f, useCenter = false,
            topLeft = Offset(w / 2f - r, w / 2f - r), size = Size(r * 2, r * 2),
            style = Stroke(stroke, cap = StrokeCap.Round)
        )
        // pointe de flèche au bout de l'arc (en haut à gauche), dans le sens du tour
        val a = Math.toRadians(235.0)
        val tx = (w / 2f + r * kotlin.math.cos(a)).toFloat()
        val ty = (w / 2f + r * kotlin.math.sin(a)).toFloat()
        val dx = (-kotlin.math.sin(a)).toFloat(); val dy = kotlin.math.cos(a).toFloat()   // tangente (sens horaire)
        val arm = w * 0.22f
        fun rot(x: Float, y: Float, deg: Double): Pair<Float, Float> {
            val c = kotlin.math.cos(Math.toRadians(deg)).toFloat(); val s = kotlin.math.sin(Math.toRadians(deg)).toFloat()
            return Pair(x * c - y * s, x * s + y * c)
        }
        val (ax, ay) = rot(-dx, -dy, 38.0)
        val (bx, by) = rot(-dx, -dy, -38.0)
        val p = Path()
        p.moveTo(tx + ax * arm, ty + ay * arm); p.lineTo(tx + dx * w * 0.04f, ty + dy * w * 0.04f); p.lineTo(tx + bx * arm, ty + by * arm)
        drawPath(p, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
