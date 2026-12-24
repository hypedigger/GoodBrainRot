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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.goodbrainrot.app.audio.Instruments
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.GuitarTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.pow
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
    val scope = rememberCoroutineScope()
    val fx = remember { GuitarFx() }
    val geom = remember { GuitarGeom() }

    val sampleSet = remember(type.sampleSet) { Instruments.guitarSet(type.sampleSet) }
    // Les échantillons sont chargés AVANT d'autoriser le jeu : sinon les premières notes sortaient
    // en synthèse, puis le timbre changeait d'un coup une fois le décodage terminé.
    val samplesReady = remember(type.sampleSet) { mutableStateOf(sampleSet.isReady) }
    LaunchedEffect(type.sampleSet) {
        withContext(Dispatchers.IO) { sampleSet.preload(context) }
        var waited = 0
        while (!sampleSet.isReady && waited < 4000) {   // borné : au pire on joue quand même
            delay(40)
            waited += 40
        }
        samplesReady.value = true
    }
    val loading = realistic && !samplesReady.value
    // changement de style ou de réglage : plus rien ne vibre ni ne brille de l'instrument précédent
    LaunchedEffect(type.id, strings, frets) { fx.reset() }

    // Notes coupées en quittant l'écran ou l'app (les échantillons durent jusqu'à 18 s).
    StopInstrumentSoundsOnLeave { scope.coroutineContext.cancelChildren() }

    fun freqAt(fretRow: Int, stringCol: Int): Double =
        openFreqs[stringCol] * 2.0.pow(fretRow / 12.0)

    fun pluck(freq: Double) {
        if (realistic && sampleSet.play(freq)) {
            // l'écho du style psyché s'applique aussi aux échantillons (comme en synthèse)
            if (type.timbre.echo) {
                scope.launch {
                    delay(190); sampleSet.play(freq, 0.5f)
                    delay(190); sampleSet.play(freq, 0.28f)
                }
            }
        } else {
            SoundEngine.playGuitar(freq, type.timbre)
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
                    .pointerInput(strings, frets, type.id) {
                        val ids = LongArray(GUITAR_MAX_FINGERS) { Long.MIN_VALUE }
                        val cells = IntArray(GUITAR_MAX_FINGERS) { -1 }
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
                                                pluck(freqAt(row, c))
                                                val node = if (row == 0) geom.uNut else geom.fretU(row + 1)
                                                fx.pluck(geom, c, node, u, geom.stringV(c, u))
                                                if (c == col) break
                                                c += step
                                            }
                                            Haptics.tap(context)
                                        }
                                        fx.finger(slot, col, zone, u, v, fresh)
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
                    look = look, typeId = type.id, strings = strings, frets = frets, fx = fx, geom = geom,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (smashing) 0.22f else 1f }
                )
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
