package com.goodbrainrot.app.ui

import com.goodbrainrot.app.R
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GuitarSound
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.GuitarTune
import com.goodbrainrot.app.data.GuitarTunes
import com.goodbrainrot.app.data.GuitarType
import com.goodbrainrot.app.data.GuitarTypes
import com.goodbrainrot.app.data.TuneFingering
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Guitare / basse : un véritable instrument dessiné (tête, manche, caisse), propre à chaque style.
 * En portrait le manche est vertical, tête en haut ; en paysage l'instrument est couché, tête à
 * gauche. On joue plusieurs cases (accords), on glisse le doigt en travers des cordes pour gratter,
 * et la caisse joue les cordes à vide — ou à la case tenue par un autre doigt, comme sur une vraie
 * guitare. Son réaliste (échantillons) ou synthétisé selon le réglage.
 */
@Composable
fun GuitarScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val typeIndex by Settings.guitarTypeIndex
    val type = remember(typeIndex) { GuitarTypes.byIndex(typeIndex) }
    val look = remember(type.id) { guitarLook(type.id) }
    val strings = Settings.guitarStrings.intValue.coerceIn(4, 6)
    val frets = Settings.guitarFrets.intValue.coerceIn(6, 20)
    val openFreqs = remember(type.id, strings) { type.stringFrequencies(strings) }
    val realistic by Settings.realisticInstruments
    val fx = remember { GuitarFx() }
    val geom = remember { GuitarGeom() }

    val sound = remember { GuitarSound() }
    // ce que l'enfant a réglé sur CETTE guitare ; l'ampli le suit à chaque changement de style
    val panel = remember(type.id) { GuitarPanel(type.id) }
    LaunchedEffect(panel) { panel.apply(sound.amp) }
    // Les échantillons sont chargés AVANT d'autoriser le jeu : sinon les premières notes sortaient
    // en synthèse, puis le timbre changeait d'un coup une fois le décodage terminé.
    val samplesReady = remember(type.sampleSet) { mutableStateOf(false) }
    LaunchedEffect(type.sampleSet) {
        sound.silence()
        sound.load(context, type.sampleSet)
        samplesReady.value = true
        // puis les cordes des autres guitares, sans attendre : changer de modèle ne fait plus patienter
        for (other in GuitarTypes.ALL) sound.warm(context, other.sampleSet)
    }
    val loading = realistic && !samplesReady.value
    // changement de style ou de réglage : plus rien ne vibre ni ne brille de l'instrument précédent
    LaunchedEffect(type.id, strings, frets) { fx.reset() }

    // l'air qui se joue tout seul (-1 = aucun), et le chemin parcouru
    val tunes = remember(type.id) { GuitarTunes.of(type.id) }
    var tune by remember(type.id) { mutableIntStateOf(-1) }
    val tuneProgress = remember { mutableFloatStateOf(0f) }

    // Notes coupées en quittant l'écran ou l'app.
    StopInstrumentSoundsOnLeave { tune = -1; sound.silence() }
    DisposableEffect(Unit) { onDispose { sound.close() } }

    fun freqAt(fretRow: Int, stringCol: Int): Double =
        openFreqs[stringCol] * 2.0.pow(fretRow / 12.0)

    fun pluck(string: Int, freq: Double) = sound.pluck(string, freq, type.timbre, realistic)

    LaunchedEffect(tune, strings, frets, realistic) {
        val t = tunes.getOrNull(tune) ?: return@LaunchedEffect
        while (realistic && !samplesReady.value || geom.n != strings || geom.frets != frets) delay(30)
        playTune(t, TuneFingering(t, type.stringNotes(strings), frets - 1), sound, type, realistic, geom, fx) { tuneProgress.floatValue = it }
        tune = -1
    }

    /** Un bouton tourné dans le silence : un accord, pour entendre ce qu'il fait. */
    fun showOff() {
        if (sound.amp.sounding || realistic && !samplesReady.value) return
        val shape = when { strings == 6 && type.intervals.size == 5 -> intArrayOf(0, 2, 2, 1, 0, 0); type.id == "bass" -> intArrayOf(0); else -> intArrayOf(0, 2, 2) }
        for (c in shape.indices) {
            if (c >= strings) break
            sound.pluck(c, freqAt(shape[c], c), type.timbre, realistic, 0.85f, sound.amp.time + (c * 0.022 * sound.amp.rate).toLong())
            fx.pluck(geom, c, if (shape[c] == 0) geom.uNut else geom.fretU(shape[c] + 1), geom.uBridge, geom.stringV(c, geom.uBridge))
        }
    }

    // Smash : un mouvement brusque du téléphone casse le manche
    var smashToken by remember { mutableStateOf(0) }
    var smashing by remember { mutableStateOf(false) }
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
            ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val isLinear = sensor?.type == Sensor.TYPE_LINEAR_ACCELERATION
        val threshold = if (isLinear) 24f else 30f
        var lastTrigger = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val mag = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
                val now = System.currentTimeMillis()
                if (mag > threshold && now - lastTrigger > 2500 && !smashing) {
                    lastTrigger = now
                    smashToken++
                    SoundEngine.playSmash()
                    Haptics.success(context)
                }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        // le capteur ne tourne que devant l'enfant : appli en arrière-plan, il s'éteint
        val watch = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { if (sensor != null) sm?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME) }
            else if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) sm?.unregisterListener(listener)
        }
        lifecycle.addObserver(watch)
        onDispose { lifecycle.removeObserver(watch); sm?.unregisterListener(listener) }
    }
    LaunchedEffect(smashToken) {
        if (smashToken > 0) {
            smashing = true
            kotlinx.coroutines.delay(1050)
            smashing = false
        }
    }

    val babyMode by Settings.babyMode
    var showOptions by remember { mutableStateOf(false) }
    // la barre du haut prolonge le décor de la scène (même teinte que le haut du dégradé)
    val barColor = lerp(look.bg1, Color.Black, 0.25f)

    DarkEdges()
    Box(modifier = Modifier.fillMaxSize()) {
        Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(listOf(barColor, look.bg1))))
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack = { SoundEngine.stopAll(); onBack() })
                // Rangée de styles défilante : pastilles de 48 dp de haut (cible tactile), libellés
                // jamais tronqués, et un fondu sur les bords pour montrer qu'il y a une suite.
                // le style choisi doit être visible en arrivant (ex. Basse, tout au bout de la rangée)
                val chips = rememberLazyListState(
                    initialFirstVisibleItemIndex = typeIndex.coerceIn(0, GuitarTypes.ALL.size - 1)
                )
                Box(modifier = Modifier.weight(1f)) {
                    LazyRow(
                        state = chips,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        itemsIndexed(GuitarTypes.ALL) { i, gt ->
                            GuitarChip(gt.id, stringResource(gt.labelRes), i == typeIndex) { Settings.setGuitarTypeIndex(i) }
                        }
                    }
                    if (chips.canScrollBackward) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(24.dp)
                                .height(48.dp)
                                .background(Brush.horizontalGradient(listOf(barColor, barColor.copy(alpha = 0f))))
                        )
                    }
                    if (chips.canScrollForward) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(24.dp)
                                .height(48.dp)
                                .background(Brush.horizontalGradient(listOf(barColor.copy(alpha = 0f), barColor)))
                        )
                    }
                }
                if (!babyMode) {
                    GlassIconButton(R.drawable.ic_gear, stringResource(R.string.inst_opt_settings)) { showOptions = !showOptions }
                }
            }

            // L'instrument occupe tout le reste de l'écran, et tout l'écran joue : à côté du manche,
            // c'est la corde la plus proche qui sonne.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(strings, frets, type.id, realistic) {
                        val ids = LongArray(GUITAR_TOUCHES) { Long.MIN_VALUE }
                        val cells = IntArray(GUITAR_TOUCHES) { -1 }
                        // doigts posés sur un bouton : lequel, d'où il est parti, s'il a bougé
                        val held = IntArray(GUITAR_TOUCHES) { -1 }
                        val fromX = FloatArray(GUITAR_TOUCHES); val fromY = FloatArray(GUITAR_TOUCHES); val from = FloatArray(GUITAR_TOUCHES)
                        val turned = BooleanArray(GUITAR_TOUCHES)
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                // échantillons pas encore prêts : on attend (voir samplesReady)
                                if (realistic && !samplesReady.value) continue
                                if (geom.frets != frets || geom.n != strings) continue   // pas encore dessiné
                                val changes = event.changes
                                for (k in changes.indices) {
                                    val change = changes[k]
                                    val pid = change.id.value
                                    var slot = -1
                                    for (s in ids.indices) if (ids[s] == pid) { slot = s; break }
                                    if (change.pressed) {
                                        val fresh = slot < 0
                                        if (fresh) {
                                            for (s in ids.indices) if (ids[s] == Long.MIN_VALUE) { slot = s; break }
                                            if (slot < 0) continue
                                            ids[slot] = pid
                                            cells[slot] = -1
                                        }
                                        val u = geom.uOf(change.position.x, change.position.y)
                                        val v = geom.vOf(change.position.x, change.position.y)
                                        if (fresh) {
                                            held[slot] = geom.panel.at(geom, u, v)
                                            val k = held[slot]
                                            if (k >= 0) {
                                                fromX[slot] = change.position.x; fromY[slot] = change.position.y; turned[slot] = false
                                                if (k == GuitarPanelPlace.LEVER) { panel.flip(sound.amp); Haptics.tap(context); showOff() } else from[slot] = panel.value(k)
                                            }
                                        }
                                        if (held[slot] >= 0) {
                                            val k = held[slot]
                                            if (k < GuitarPanelPlace.LEVER) {
                                                // vers le haut ou la droite : plus fort
                                                val go = (change.position.x - fromX[slot]) - (change.position.y - fromY[slot])
                                                if (abs(go) > 9f * density) turned[slot] = true
                                                if (turned[slot]) {
                                                    val before = (panel.value(k) * 8).roundToInt()
                                                    panel.set(k, from[slot] + go / (130f * density), sound.amp)
                                                    if ((panel.value(k) * 8).roundToInt() != before) { Haptics.tap(context); showOff() }
                                                }
                                            }
                                            continue
                                        }
                                        val col = geom.colAt(u, v)
                                        val zone = geom.zoneAt(u)
                                        val id = zone * strings + col
                                        val prev = cells[slot]
                                        if (prev != id) {
                                            cells[slot] = id
                                            // Strum = le doigt balaie les cordes : chaque corde traversée sonne, y
                                            // compris celles sautées entre deux événements d'un geste rapide, avec
                                            // le même son que les notes simples.
                                            val prevCol = if (prev >= 0) prev % strings else col
                                            val step = if (col >= prevCol) 1 else -1
                                            var c = if (prevCol != col) prevCol + step else col
                                            while (true) {
                                                var row = zone
                                                if (zone >= frets) {
                                                    // sur la caisse : la corde sonne à la case la plus haute qu'un
                                                    // autre doigt tient sur le manche, sinon à vide
                                                    row = 0
                                                    for (s in cells.indices) {
                                                        val cs = cells[s]
                                                        if (s != slot && cs >= 0 && cs % strings == c && cs / strings < frets) row = max(row, cs / strings)
                                                    }
                                                }
                                                pluck(c, freqAt(row, c))
                                                val node = if (row == 0) geom.uNut else geom.fretU(row + 1)
                                                fx.pluck(geom, c, node, u, geom.stringV(c, u))
                                                if (c == col) break
                                                c += step
                                            }
                                            Haptics.tap(context)
                                        }
                                        fx.finger(slot, col, zone, u, v, fresh)
                                    } else if (slot >= 0 && held[slot] >= 0) {
                                        val k = held[slot]
                                        if (k < GuitarPanelPlace.LEVER) {
                                            if (!turned[slot]) { panel.next(k, sound.amp); Haptics.tap(context); showOff() }
                                            panel.save()
                                        }
                                        held[slot] = -1; ids[slot] = Long.MIN_VALUE
                                    } else if (slot >= 0) {
                                        ids[slot] = Long.MIN_VALUE
                                        cells[slot] = -1
                                        fx.lift(slot)
                                    }
                                }
                            }
                        }
                    }
            ) {
                GuitarStage(
                    look = look, typeId = type.id, strings = strings, frets = frets, fx = fx, geom = geom, panel = panel,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (smashing) 0.22f else 1f }
                )
                if (!smashing) GuitarTuneButtons(tunes, look, tune, { tuneProgress.floatValue }) { i ->
                    Haptics.tap(context)
                    tuneProgress.floatValue = 0f
                    if (tune == i) { tune = -1; sound.silence() } else { if (tune >= 0) sound.silence(); tune = i }
                }
                if (smashing) {
                    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val wide = maxWidth > maxHeight
                        Box(if (wide) Modifier.fillMaxWidth().fillMaxHeight(look.jointW) else Modifier.fillMaxHeight().fillMaxWidth(look.jointW)) {
                            NeckShards(neck = look.board, token = smashToken, wide = wide)
                        }
                    }
                }
                if (loading) {
                    // court état de chargement des échantillons : instrument assombri et inactif
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color(0x99000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = Color(0xFFF0E6DA))
                    }
                }
            }
        }
        // réglages sur l'écran (hors mode bébé) : cordes, frettes, son réel ou jouet
        InstrumentOptionsOverlay(visible = showOptions && !babyMode, onDismiss = { showOptions = false }) { m ->
            OptPanel(modifier = m, title = stringResource(R.string.activity_guitar), onClose = { showOptions = false }) {
                OptCounter(stringResource(R.string.guitar_strings_label), strings, 4..6) { Settings.setGuitarStrings(it) }
                OptCounter(stringResource(R.string.guitar_frets_label), frets, 6..20) { Settings.setGuitarFrets(it) }
                OptSoundChoice(real = realistic) { Settings.setRealisticInstruments(it) }
            }
        }
    }
}

/**
 * Joue [tune] : les notes partent un peu en avance dans l'ampli, à l'échantillon près ; les doigts et les cordes
 * s'allument sur le manche au moment où on les entend, pour que l'enfant puisse les refaire.
 */
private suspend fun playTune(
    tune: GuitarTune, fingers: TuneFingering, sound: GuitarSound, type: GuitarType, real: Boolean,
    geom: GuitarGeom, fx: GuitarFx, onProgress: (Float) -> Unit
) {
    val notes = tune.notes
    val rate = sound.amp.rate.toDouble()
    // un accord s'égrène du grave à l'aigu, d'un geste
    val at = DoubleArray(notes.size) { i -> tune.seconds(notes[i].beat) + notes.count { it.beat == notes[i].beat && it.midi < notes[i].midi } * 0.012 }
    val order = notes.indices.sortedBy { at[it] }
    val until = DoubleArray(GUITAR_MAX_STRINGS) { -1.0 }
    val total = tune.seconds(tune.length)
    val start = sound.amp.time + (0.15 * rate).toLong()
    var sent = 0; var shown = 0
    sound.playing = true
    try {
        while (true) {
            val now = (sound.amp.time - start) / rate
            while (sent < order.size && at[order[sent]] < now + 0.20) {
                val i = order[sent++]; val n = notes[i]
                sound.pluck(fingers.string[i], 440.0 * 2.0.pow((n.midi - 69) / 12.0), type.timbre, real, n.gain, start + (at[i] * rate).toLong(), tune.seconds(n.beats))
            }
            for (s in until.indices) if (until[s] >= 0 && now > until[s]) { until[s] = -1.0; fx.lift(GUITAR_TOUCHES + s) }
            while (shown < order.size && at[order[shown]] <= now) {
                val i = order[shown++]; val s = fingers.string[i]; val f = fingers.fret[i]
                val u = if (f < 0) geom.uBridge else geom.fretU(f) + geom.fretH * 0.5f
                fx.pluck(geom, s, if (f <= 0) geom.uNut else geom.fretU(f + 1), u, geom.stringV(s, u), light = true)
                if (f >= 0) { fx.lift(GUITAR_TOUCHES + s); fx.finger(GUITAR_TOUCHES + s, s, f, u, geom.stringV(s, u), true); until[s] = at[i] + max(0.16, tune.seconds(notes[i].beats) * 0.8) }
            }
            onProgress((now / total).toFloat())
            if (now > total + 0.4) break
            withFrameNanos { }
        }
    } finally {
        sound.playing = false
        for (s in 0 until GUITAR_MAX_STRINGS) fx.lift(GUITAR_TOUCHES + s)
    }
}

/** Pastille d'un style : un médiator à la couleur de la guitare, puis son nom. */
@Composable
private fun GuitarChip(typeId: String, label: String, selected: Boolean, onClick: () -> Unit) {
    val look = remember(typeId) { guitarLook(typeId) }
    val shape = RoundedCornerShape(24.dp)
    Box(modifier = Modifier.heightIn(min = 48.dp).clickableNoRipple(onClick), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .height(40.dp)
                .clip(shape)
                .background(
                    if (selected) Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE9E4F2)))
                    else Brush.verticalGradient(listOf(Color(0x2EFFFFFF), Color(0x1AFFFFFF)))
                )
                .border(if (selected) 2.dp else 1.dp, if (selected) look.accent else Color(0x40FFFFFF), shape)
                .padding(start = 9.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Canvas(Modifier.size(20.dp)) {
                val w = size.width
                val h = size.height
                val p = Path()
                p.moveTo(w * 0.50f, h * 0.96f)
                p.cubicTo(w * 0.30f, h * 0.80f, w * 0.02f, h * 0.44f, w * 0.10f, h * 0.20f)
                p.cubicTo(w * 0.18f, h * 0.02f, w * 0.82f, h * 0.02f, w * 0.90f, h * 0.20f)
                p.cubicTo(w * 0.98f, h * 0.44f, w * 0.70f, h * 0.80f, w * 0.50f, h * 0.96f)
                p.close()
                drawPath(p, Brush.linearGradient(listOf(look.top1, look.top2, look.top3), Offset(w * 0.2f, 0f), Offset(w * 0.8f, h)))
                drawPath(p, Color.White.copy(alpha = 0.30f), style = Stroke(w * 0.07f))
                drawPath(p, Color.Black.copy(alpha = if (selected) 0.45f else 0.25f), style = Stroke(w * 0.035f))
                drawCircle(Color.White.copy(alpha = 0.75f), w * 0.09f, Offset(w * 0.36f, h * 0.26f))
            }
            Text(
                text = label,
                modifier = Modifier.padding(start = 7.dp),
                color = if (selected) Color(0xFF2A2233) else Color(0xFFF3ECE2),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 15.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/** Le manche éclate en morceaux qui partent vers le bas/les côtés, puis disparaît. */
@Composable
private fun NeckShards(neck: Color, token: Int, wide: Boolean = false) {
    val cols = if (wide) 7 else 3
    val rows = if (wide) 3 else 7
    val progress = remember(token) { Animatable(0f) }
    LaunchedEffect(token) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(1000, easing = FastOutLinearInEasing))
    }
    val darker = Color(neck.red * 0.82f, neck.green * 0.82f, neck.blue * 0.82f, 1f)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val cw = maxWidth / cols
        val ch = maxHeight / rows
        val t = progress.value
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val centerFrac = (c + 0.5f) / cols - 0.5f       // -0.5..0.5
                val dx = centerFrac * 760f * t                  // écartement latéral
                val dy = 560f * t * t + 260f * t                // chute (gravité)
                val rot = (((r + c) % 2) * 2 - 1) * 460f * t     // rotation alternée
                Box(
                    modifier = Modifier
                        .offset(x = cw * c + dx.dp, y = ch * r + dy.dp)
                        .size(width = cw - 3.dp, height = ch - 3.dp)
                        .graphicsLayer {
                            rotationZ = rot
                            alpha = (1f - t).coerceIn(0f, 1f)
                        }
                        .clip(RoundedCornerShape(3.dp))
                        .background(if ((r + c) % 2 == 0) neck else darker)
                )
            }
        }
    }
}
