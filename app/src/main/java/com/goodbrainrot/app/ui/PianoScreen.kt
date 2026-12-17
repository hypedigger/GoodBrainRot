package com.goodbrainrot.app.ui

import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Instruments
import com.goodbrainrot.app.audio.SoundEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.pow

/** Les enregistrements du piano couvrent do1 → do7 : 43 touches blanches au plus. */
private const val MAX_WHITE_KEYS = 43
private val WHITE_OFFSETS = intArrayOf(0, 2, 4, 5, 7, 9, 11)

/** Une touche noire suit-elle la touche blanche n° [w] (0 = do) ? Oui après do, ré, fa, sol, la. */
private fun blackAfter(w: Int): Boolean = w >= 0 && (w % 7).let { it == 0 || it == 1 || it == 3 || it == 4 || it == 5 }
private fun whiteMidi(start: Int, w: Int): Int = start + (w / 7) * 12 + WHITE_OFFSETS[w % 7]
private fun midiToFreq(midi: Int) = 440.0 * 2.0.pow((midi - 69) / 12.0)

/**
 * Premier do du clavier : on descend d'une octave à mesure qu'il y a plus de touches, sans jamais
 * dépasser do7 (vrai piano) ou do8 ([toy]). Le piano jouet commence une octave plus haut : un jouet
 * n'a pas de grave, et ces notes-là sortent mal d'un haut-parleur de téléphone.
 */
private fun pianoStartMidi(whiteKeys: Int, toy: Boolean): Int = if (toy) when {
    whiteKeys <= 29 -> 60 // do4
    whiteKeys <= 36 -> 48 // do3
    else -> 36            // do2
} else when {
    whiteKeys <= 15 -> 60 // do4
    whiteKeys <= 29 -> 48 // do3
    whiteKeys <= 36 -> 36 // do2
    else -> 24            // do1
}

/** Une couleur par note (do = rouge … si = violet) : la même note a toujours la même teinte. */
private val NOTE_COLORS = listOf(
    Color(0xFFFF4D6D), // do  framboise
    Color(0xFFFF8A3D), // ré  orange
    Color(0xFFFFC93C), // mi  soleil
    Color(0xFF5FD068), // fa  vert pomme
    Color(0xFF22C7B8), // sol turquoise
    Color(0xFF4D96FF), // la  bleu
    Color(0xFFA66CFF)  // si  violet
)

/** Teinte de la touche blanche n° [w] : la couleur vive de sa note, qui s'éclaircit d'octave en octave vers l'aigu. */
private fun rainbowColor(w: Int, totalWhites: Int): Color {
    val octaves = (totalWhites + 6) / 7
    val step = if (octaves > 1) min(0.22f, 0.5f / (octaves - 1)) else 0f
    return lerp(NOTE_COLORS[w % 7], Color.White, (w / 7) * step)
}

/** Bornes des réglages : au plus [MAX_WHITE_KEYS] touches blanches au total. */
internal fun pianoRowRange(landscape: Boolean, keysPerRow: Int): IntRange =
    1..min(if (landscape) 3 else 5, MAX_WHITE_KEYS / keysPerRow.coerceAtLeast(1)).coerceAtLeast(1)

internal fun pianoKeyRange(landscape: Boolean, rows: Int): IntRange {
    val low = if (landscape) 5 else 3
    return low..min(if (landscape) 15 else 10, MAX_WHITE_KEYS / rows.coerceAtLeast(1)).coerceAtLeast(low)
}

/**
 * Piano en deux claviers, chacun avec SES réglages (rangées, touches, son) retrouvés à chaque bascule :
 * - Arc-en-ciel : touches bonbon, une couleur par note, multi-touch et glissando — piano jouet par défaut ;
 * - Classique : de vraies touches blanches et noires, une rangée de clavier par ligne — vrai piano par défaut.
 * Hors mode bébé, la roue dentée ouvre les réglages SUR l'écran (clavier, rangées, touches, son).
 */
@Composable
fun PianoScreen(onBack: () -> Unit) {
    val babyMode by Settings.babyMode
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val classicMode by Settings.pianoClassic
    val keyboard = Settings.pianoKeyboard(classicMode)
    val keysPerRow = keyboard.keys(isLandscape).intValue.coerceIn(pianoKeyRange(isLandscape, 1))
    val rows = keyboard.rows(isLandscape).intValue.coerceIn(pianoRowRange(isLandscape, keysPerRow))
    val total = rows * keysPerRow
    val toy = !keyboard.realSound.value
    val startMidi = pianoStartMidi(total, toy)

    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Instruments.piano.preload(context) } }
    // piano jouet : les notes du clavier affiché sont synthétisées d'avance → aucune latence au premier appui
    LaunchedEffect(toy, startMidi, total) {
        if (toy) withContext(Dispatchers.Default) {
            SoundEngine.prepareToyPiano((startMidi..whiteMidi(startMidi, total - 1)).map { midiToFreq(it) })
        }
    }
    // les notes longues sont coupées en quittant l'écran ou l'appli
    StopInstrumentSoundsOnLeave()

    var showOptions by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(emptySet<Int>()) } // notes MIDI enfoncées

    // [slide] : note déclenchée en glissant le doigt d'une touche à l'autre → pas de vibration
    // (le moteur du téléphone qui claque à chaque touche s'entendait par-dessus le glissando)
    fun strike(midi: Int, slide: Boolean) {
        val freq = midiToFreq(midi)
        if (toy || !Instruments.piano.play(freq)) SoundEngine.playToyPiano(freq)
        if (!slide) Haptics.tap(context)
    }

    Box(Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BackButton(onBack = onBack)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // bascule arc-en-ciel / classique : l'icône montre le clavier qu'on obtiendra
                    GlassIconButton(
                        iconRes = if (classicMode) R.drawable.ic_rainbow else R.drawable.ic_piano,
                        description = stringResource(if (classicMode) R.string.piano_opt_rainbow else R.string.piano_opt_classic)
                    ) { Settings.setPianoClassic(!classicMode) }
                    if (!babyMode) {
                        GlassIconButton(R.drawable.ic_gear, stringResource(R.string.piano_opt_title)) { showOptions = !showOptions }
                    }
                }
            }

            // Un seul gestionnaire tactile pour tout le clavier : plusieurs doigts, et glisser d'une touche à l'autre
            val keyboardModifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                .pointerInput(rows, keysPerRow, startMidi, classicMode, toy) {
                    fun midiAt(x: Float, y: Float): Int {
                        val rowH = size.height.toFloat() / rows
                        val r = (y / rowH).toInt().coerceIn(0, rows - 1)
                        val wkw = size.width.toFloat() / keysPerRow
                        if (classicMode && y - r * rowH < rowH * BLACK_HEIGHT) {
                            for (b in blackKeys(r, rows, keysPerRow, wkw, startMidi)) {
                                if (x >= b.left && x <= b.right) return b.midi
                            }
                        }
                        val j = (x / wkw).toInt().coerceIn(0, keysPerRow - 1)
                        return whiteMidi(startMidi, r * keysPerRow + j)
                    }
                    val pointerToMidi = HashMap<PointerId, Int>()
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            for (change in event.changes) {
                                if (change.pressed) {
                                    val midi = midiAt(change.position.x, change.position.y)
                                    val before = pointerToMidi[change.id]
                                    if (before != midi) {
                                        pointerToMidi[change.id] = midi
                                        strike(midi, slide = before != null)
                                    }
                                } else {
                                    pointerToMidi.remove(change.id)
                                }
                            }
                            pressed = pointerToMidi.values.toSet()
                        }
                    }
                }

            Column(modifier = keyboardModifier, verticalArrangement = Arrangement.spacedBy(if (classicMode) 8.dp else 6.dp)) {
                repeat(rows) { r ->
                    if (classicMode) {
                        ClassicRow(
                            row = r, rows = rows, whites = keysPerRow, startMidi = startMidi, pressedMidis = pressed,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            repeat(keysPerRow) { col ->
                                val w = r * keysPerRow + col
                                RainbowKey(
                                    color = rainbowColor(w, total),
                                    pressed = whiteMidi(startMidi, w) in pressed,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }
                }
            }
        }

        InstrumentOptionsOverlay(visible = showOptions && !babyMode, onDismiss = { showOptions = false }) { m ->
            PianoOptionsPanel(landscape = isLandscape, modifier = m, onClose = { showOptions = false })
        }
    }
}

/**
 * Réglages du piano : choix du clavier puis, pour le clavier choisi, deux compteurs (rangées, touches par
 * rangée — pour l'orientation [landscape]) et le son.
 */
@Composable
fun PianoOptionsPanel(
    landscape: Boolean,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null
) {
    val classic by Settings.pianoClassic
    // tout ce qui suit le choix du clavier règle CE clavier-là, et lui seul
    val keyboard = Settings.pianoKeyboard(classic)
    val keys = keyboard.keys(landscape).intValue.coerceIn(pianoKeyRange(landscape, 1))
    val rows = keyboard.rows(landscape).intValue.coerceIn(pianoRowRange(landscape, keys))
    OptPanel(
        modifier = modifier,
        title = stringResource(R.string.piano_opt_title),
        onClose = onClose
    ) {
        OptLabel(stringResource(R.string.piano_opt_keyboard))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OptTile(stringResource(R.string.piano_opt_rainbow), R.drawable.ic_rainbow, !classic, Modifier.weight(1f)) { Settings.setPianoClassic(false) }
            OptTile(stringResource(R.string.piano_opt_classic), R.drawable.ic_piano, classic, Modifier.weight(1f)) { Settings.setPianoClassic(true) }
        }
        OptLabel(stringResource(if (landscape) R.string.piano_opt_size_landscape else R.string.piano_opt_size_portrait))
        OptCounter(stringResource(R.string.piano_opt_rows), rows, pianoRowRange(landscape, keys)) { keyboard.setRows(landscape, it) }
        OptCounter(stringResource(R.string.piano_opt_keys), keys, pianoKeyRange(landscape, rows)) { keyboard.setKeys(landscape, it) }
        OptSoundChoice(real = keyboard.realSound.value) { keyboard.setRealSound(it) }
    }
}

// ---------------------------------------------------------------------------------------------
// Clavier arc-en-ciel
// ---------------------------------------------------------------------------------------------

/** Touche « bonbon » : dégradé, reflet, tranche plus sombre qui s'écrase sous le doigt, éclat blanc à la frappe. */
@Composable
private fun RainbowKey(color: Color, pressed: Boolean, modifier: Modifier = Modifier) {
    val depth by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 900f),
        label = "keyDepth"
    )
    val flash = remember { Animatable(0f) }
    // L'effet redémarre quand le doigt se lève : l'éclat doit alors CONTINUER jusqu'à zéro
    // (s'il s'arrêtait là, l'anneau et le voile restaient figés sur chaque touche jouée).
    LaunchedEffect(pressed) {
        if (pressed) flash.snapTo(1f)
        flash.animateTo(0f, tween((420 * flash.value).toInt().coerceAtLeast(1)))
    }
    Canvas(modifier = modifier) {
        val lip = min(7.dp.toPx(), size.height * 0.12f)            // épaisseur de la tranche
        val radius = min(min(size.width, size.height) * 0.26f, 20.dp.toPx())
        val corner = CornerRadius(radius, radius)
        val sink = lip * 0.8f * depth.coerceIn(0f, 1.2f)            // la touche descend vers sa tranche
        val body = Size(size.width, size.height - lip)
        // tranche (reste en place)
        drawRoundRect(lerp(color, Color.Black, 0.30f), Offset(0f, lip), body, corner)
        // dessus
        drawRoundRect(
            brush = Brush.verticalGradient(
                0f to lerp(color, Color.White, 0.20f), 0.22f to color, 0.8f to color, 1f to lerp(color, Color.Black, 0.10f),
                startY = sink, endY = sink + body.height
            ),
            topLeft = Offset(0f, sink), size = body, cornerRadius = corner
        )
        // reflet « bonbon » : une pastille claire en haut de la touche
        val inset = size.width * 0.16f
        val shineH = min(body.height * 0.20f, size.width * 0.9f)
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.62f), Color.White.copy(alpha = 0.10f)),
                startY = sink + inset * 0.7f, endY = sink + inset * 0.7f + shineH
            ),
            topLeft = Offset(inset, sink + inset * 0.7f),
            size = Size(size.width - inset * 2f, shineH),
            cornerRadius = CornerRadius(radius * 0.55f, radius * 0.55f)
        )
        // éclat de la frappe : voile blanc + anneau qui s'élargit, puis tout s'efface (rien ne reste sur la touche)
        val f = flash.value
        if (f > 0.01f) {
            drawRoundRect(Color.White.copy(alpha = 0.42f * f), Offset(0f, sink), body, corner)
            val c = Offset(size.width / 2f, sink + body.height / 2f)
            drawCircle(
                color = Color.White.copy(alpha = 0.85f * f),
                radius = min(size.width, body.height) * (0.16f + 0.34f * (1f - f)),
                center = c,
                style = Stroke(width = 3.dp.toPx() * (0.4f + f))
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Clavier classique
// ---------------------------------------------------------------------------------------------

private const val BLACK_HEIGHT = 0.60f // hauteur d'une noire, en fraction de la rangée
private const val BLACK_WIDTH = 0.58f  // largeur d'une noire, en fraction d'une blanche

private class BlackKey(val left: Float, val right: Float, val midi: Int)

/**
 * Touches noires de la rangée [row] (géométrie commune au dessin et au toucher). Une noire est centrée
 * sur la jointure de ses deux blanches. Quand cette jointure tombe entre deux rangées, la noire est
 * coupée en deux moitiés : une au bord droit de la rangée, l'autre au bord gauche de la suivante.
 */
private fun blackKeys(row: Int, rows: Int, whites: Int, wkw: Float, startMidi: Int): List<BlackKey> {
    val first = row * whites
    val bkw = wkw * BLACK_WIDTH
    val width = wkw * whites
    val out = ArrayList<BlackKey>(whites + 1)
    if (row > 0 && blackAfter(first - 1)) out.add(BlackKey(0f, bkw / 2f, whiteMidi(startMidi, first - 1) + 1))
    for (j in 0 until whites) {
        val w = first + j
        if (!blackAfter(w)) continue
        val midi = whiteMidi(startMidi, w) + 1
        if (j < whites - 1) out.add(BlackKey((j + 1) * wkw - bkw / 2f, (j + 1) * wkw + bkw / 2f, midi))
        else if (row < rows - 1) out.add(BlackKey(width - bkw / 2f, width, midi)) // le clavier se termine sur une blanche
    }
    return out
}

/** Une rangée de clavier : [whites] touches blanches à partir de la blanche n° [row] × [whites], et leurs noires. */
@Composable
private fun ClassicRow(row: Int, rows: Int, whites: Int, startMidi: Int, pressedMidis: Set<Int>, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF2A2230))
    ) {
        val wkw = size.width / whites
        val bkh = size.height * BLACK_HEIGHT
        val gap = 1.2.dp.toPx()
        val felt = 3.dp.toPx()
        val bottomR = min(wkw * 0.16f, 7.dp.toPx())
        for (j in 0 until whites) {
            val w = row * whites + j
            val midi = whiteMidi(startMidi, w)
            val down = midi in pressedMidis
            val x = j * wkw
            val note = NOTE_COLORS[w % 7]
            // ivoire ; enfoncée, la touche prend la couleur de sa note (la même que sur le clavier arc-en-ciel)
            val top = if (down) lerp(Color.White, note, 0.38f) else Color(0xFFFFFFFF)
            val bottom = if (down) lerp(Color.White, note, 0.62f) else Color(0xFFEDE9E1)
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(top, bottom)),
                topLeft = Offset(x + gap, felt), size = Size(wkw - gap * 2f, size.height - felt - gap),
                cornerRadius = CornerRadius(bottomR, bottomR)
            )
            // repère des do : une pastille, framboise pour le do du milieu
            if (w % 7 == 0) {
                drawCircle(
                    color = if (midi == 60) NOTE_COLORS[0] else Color(0x55000000),
                    radius = min(wkw * 0.11f, 6.dp.toPx()),
                    center = Offset(x + wkw / 2f, size.height - min(wkw * 0.34f, 20.dp.toPx()))
                )
            }
        }
        // feutre rouge au ras des touches, comme sur un vrai piano
        drawRect(Color(0xFFB23A48), Offset(0f, 0f), Size(size.width, felt))
        for (b in blackKeys(row, rows, whites, wkw, startMidi)) drawBlackKey(b, bkh, b.midi in pressedMidis)
    }
}

private fun DrawScope.drawBlackKey(b: BlackKey, height: Float, down: Boolean) {
    val w = b.right - b.left
    val r = min(w * 0.22f, 5.dp.toPx())
    val h = if (down) height * 0.985f else height
    drawRoundRect(Color(0x55000000), Offset(b.left - 1.dp.toPx(), 0f), Size(w + 2.dp.toPx(), h + 2.dp.toPx()), CornerRadius(r, r))
    drawRoundRect(
        brush = Brush.verticalGradient(
            if (down) listOf(Color(0xFF3B3350), Color(0xFF241D33)) else listOf(Color(0xFF3A3540), Color(0xFF121014)),
            startY = 0f, endY = h
        ),
        topLeft = Offset(b.left, 0f), size = Size(w, h), cornerRadius = CornerRadius(r, r)
    )
    // reflet sur le dessus de la touche
    drawRoundRect(
        color = Color.White.copy(alpha = if (down) 0.10f else 0.20f),
        topLeft = Offset(b.left + w * 0.16f, h * 0.05f), size = Size(w * 0.68f, h * 0.62f),
        cornerRadius = CornerRadius(r * 0.7f, r * 0.7f)
    )
}
