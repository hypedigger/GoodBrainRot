package com.goodbrainrot.app.ui

import com.goodbrainrot.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.min
import kotlin.random.Random
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Instruments
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.ui.theme.PastelRainbow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * À poser dans chaque écran d'instrument : coupe toutes les notes en cours
 * ([SoundEngine.stopAll] : synthèse + échantillons) quand l'écran est quitté ou que l'app
 * passe en arrière-plan. Sans ça, les échantillons (jusqu'à 18 s) continuaient de sonner
 * après « Accueil » ou après le retour au menu. [onStop] : pour annuler ses propres sons
 * différés (écho…).
 */
@Composable
fun StopInstrumentSoundsOnLeave(onStop: () -> Unit = {}) {
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val currentOnStop by rememberUpdatedState(onStop)
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE || e == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                currentOnStop()
                SoundEngine.stopAll()
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            currentOnStop()
            SoundEngine.stopAll()
        }
    }
}

/**
 * Xylophone : 8 lames (Do5→Do6). On tape une lame ou on **glisse** le doigt d'une lame à
 * l'autre (glissando), multi-touch. Deux xylophones, un bouton d'en-tête passe de l'un à l'autre :
 * - jouet : lames de couleur, son synthétisé ;
 * - vrai : lames en bois sur leur cadre, son enregistré.
 */
@Composable
fun XylophoneScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val frequencies = remember { SoundEngine.whiteKeyFrequencies(15).drop(7) } // Do5→Do6
    val count = frequencies.size
    val pressed = remember { mutableStateOf(emptySet<Int>()) }
    // frappes du xylophone coloré : un compteur par lame (relance l'éclat) et l'endroit touché (0..1 le long de la lame)
    val strikeTicks = remember { androidx.compose.runtime.mutableStateListOf<Int>().apply { repeat(count) { add(0) } } }
    val strikeAt = remember { FloatArray(count) { 0.5f } }
    val real by Settings.xylophoneReal

    // Les échantillons sont chargés AVANT d'autoriser le jeu : sinon les premières lames sortaient
    // en synthèse, puis le timbre changeait d'un coup une fois le décodage terminé.
    val samplesReady = remember { mutableStateOf(Instruments.xylophone.isReady) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { Instruments.xylophone.preload(context) }
        var waited = 0
        while (!Instruments.xylophone.isReady && waited < 4000) {   // borné : au pire on joue quand même
            delay(40)
            waited += 40
        }
        samplesReady.value = true
    }
    val loading = real && !samplesReady.value

    StopInstrumentSoundsOnLeave()

    fun strike(freq: Double) {
        if (!(Settings.xylophoneReal.value && Instruments.xylophone.play(freq))) {
            SoundEngine.playXylo(freq)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BackButton(onBack = { SoundEngine.stopAll(); onBack() })
            // bascule jouet / vrai xylophone : l'icône montre celui qu'on obtiendra
            val target = stringResource(if (real) R.string.inst_opt_sound_toy else R.string.inst_opt_sound_real)
            GlassButton(
                modifier = Modifier.semantics { contentDescription = target },
                onClick = { SoundEngine.stopAll(); Settings.setXylophoneReal(!real) }
            ) { XyloIcon(wood = !real) }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                .pointerInput(count) {
                    awaitPointerEventScope {
                        val pointerToBar = HashMap<PointerId, Int>()
                        fun barAt(y: Float): Int =
                            (y / size.height * count).toInt().coerceIn(0, count - 1)
                        while (true) {
                            val event = awaitPointerEvent()
                            // échantillons pas encore prêts : on attend (voir samplesReady)
                            if (Settings.xylophoneReal.value && !samplesReady.value) continue
                            for (change in event.changes) {
                                if (change.pressed) {
                                    val b = barAt(change.position.y)
                                    val before = pointerToBar[change.id]
                                    if (before != b) {
                                        pointerToBar[change.id] = b
                                        strike(frequencies[b])
                                        val barW = size.width * barWidth(b)
                                        strikeAt[b] = ((change.position.x - (size.width - barW) / 2f) / barW).coerceIn(0f, 1f)
                                        strikeTicks[b] = strikeTicks[b] + 1
                                        // vibration à la frappe seulement, pas à chaque lame d'un glissando
                                        if (before == null) Haptics.tap(context)
                                    }
                                } else {
                                    pointerToBar.remove(change.id)
                                }
                            }
                            pressed.value = pointerToBar.values.toSet()
                        }
                    }
                }
        ) {
            // vrai xylophone : les deux montants du cadre, sous les lames
            if (real) {
                Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = if (loading) 0.4f else 1f }) {
                    val rail = Color(0xFF5B3A24)
                    val w = 13.dp.toPx()
                    val cx = size.width / 2f
                    val top = size.width * barWidth(0) * (0.5f - HOLE_INSET)
                    val bottom = size.width * barWidth(count - 1) * (0.5f - HOLE_INSET)
                    for (side in listOf(-1f, 1f)) {
                        drawLine(rail, Offset(cx + side * top, w / 2f), Offset(cx + side * bottom, size.height - w / 2f), w, StrokeCap.Round)
                        drawLine(
                            Color.White.copy(alpha = 0.16f),
                            Offset(cx + side * top - w * 0.2f, w / 2f), Offset(cx + side * bottom - w * 0.2f, size.height - w / 2f),
                            w * 0.22f, StrokeCap.Round
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (loading) 0.4f else 1f },
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                frequencies.forEachIndexed { index, _ ->
                    val isOn = index in pressed.value
                    val barModifier = Modifier
                        .fillMaxWidth(barWidth(index))
                        .weight(1f)
                        .graphicsLayer {
                            scaleX = if (isOn) 0.97f else 1f
                            scaleY = if (isOn) 0.9f else 1f
                        }
                    if (real) {
                        WoodBar(index = index, pressed = isOn, modifier = barModifier)
                    } else {
                        ToyBar(
                            color = PastelRainbow[index % PastelRainbow.size],
                            strikeTick = strikeTicks[index], strikeAt = strikeAt[index], modifier = barModifier
                        )
                    }
                }
            }
            if (loading) {
                // court état de chargement des échantillons : lames estompées et inactives
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}

/**
 * Lame du xylophone coloré. À chaque frappe : un voile blanc et une onde qui part de l'endroit touché et
 * court le long de la lame, puis tout s'efface. L'éclat est lancé par la frappe (pas par l'appui) : il
 * va toujours jusqu'au bout, que le doigt reste posé ou non.
 */
@Composable
private fun ToyBar(color: Color, strikeTick: Int, strikeAt: Float, modifier: Modifier = Modifier) {
    val flash = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(strikeTick) {
        if (strikeTick > 0) {
            flash.snapTo(1f)
            flash.animateTo(0f, androidx.compose.animation.core.tween(520, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
        }
    }
    Canvas(modifier = modifier.clip(RoundedCornerShape(16.dp)).background(color)) {
        val f = flash.value
        if (f > 0.01f) {
            val p = 1f - f
            drawRect(Color.White.copy(alpha = 0.40f * f))
            val c = Offset(size.width * strikeAt, size.height / 2f)
            // l'anneau dépasse vite la hauteur de la lame : on en voit deux arcs qui filent vers les bouts
            val r = size.height * (0.30f + 3.2f * p)
            drawCircle(Color.White.copy(alpha = 0.85f * f), r, c, style = Stroke(width = 3.dp.toPx() * (0.5f + f)))
            drawCircle(Color.White.copy(alpha = 0.40f * f), r * 0.62f, c, style = Stroke(width = 2.dp.toPx()))
        }
    }
}

/** Largeur de la lame n° [index] (fraction de l'écran) : de plus en plus courte vers l'aigu. */
private fun barWidth(index: Int): Float = 1f - index * 0.055f

/** Position des trous de cordelette, en fraction de la longueur de la lame depuis chaque bout. */
private const val HOLE_INSET = 0.085f

private val WoodTones = listOf(Color(0xFFC58A4E), Color(0xFFB57840), Color(0xFFCB9558), Color(0xFFAD6F3A))

/** Lame de bois : veinage, tranche plus sombre, deux trous de cordelette posés sur les montants du cadre. */
@Composable
private fun WoodBar(index: Int, pressed: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val base = WoodTones[index % WoodTones.size]
        val lip = min(6.dp.toPx(), size.height * 0.12f)
        val r = min(size.height * 0.22f, 12.dp.toPx())
        val corner = CornerRadius(r, r)
        val top = Size(size.width, size.height - lip)
        // tranche
        drawRoundRect(lerp(base, Color.Black, 0.38f), Offset(0f, lip), top, corner)
        // dessus
        drawRoundRect(
            brush = Brush.verticalGradient(
                0f to lerp(base, Color.White, 0.22f), 0.25f to base, 1f to lerp(base, Color.Black, 0.10f),
                startY = 0f, endY = top.height
            ),
            topLeft = Offset.Zero, size = top, cornerRadius = corner
        )
        // veines du bois : quelques lignes ondulées, toujours les mêmes pour une lame donnée
        val rnd = Random(index * 31 + 7)
        val veins = 5
        for (v in 0 until veins) {
            val y = top.height * (0.16f + 0.68f * (v + rnd.nextFloat() * 0.6f) / veins)
            val wave = top.height * (0.03f + rnd.nextFloat() * 0.05f) * (if (rnd.nextBoolean()) 1f else -1f)
            val path = Path().apply {
                moveTo(r, y)
                cubicTo(size.width * 0.3f, y + wave, size.width * 0.65f, y - wave, size.width - r, y + wave * 0.4f)
            }
            drawPath(path, lerp(base, Color.Black, 0.45f).copy(alpha = 0.16f + rnd.nextFloat() * 0.14f), style = Stroke(width = (0.8f + rnd.nextFloat()).dp.toPx(), cap = StrokeCap.Round))
        }
        // trous de cordelette
        val hole = min(top.height * 0.13f, 7.dp.toPx())
        for (x in listOf(size.width * HOLE_INSET, size.width * (1f - HOLE_INSET))) {
            val c = Offset(x, top.height / 2f)
            drawCircle(Color.White.copy(alpha = 0.22f), hole * 1.25f, Offset(c.x, c.y + hole * 0.25f))
            drawCircle(Color(0xFF3A2416), hole, c)
        }
        // frappe : la lame s'éclaire
        if (pressed) drawRoundRect(Color.White.copy(alpha = 0.30f), Offset.Zero, top, corner)
    }
}

/** Icône du bouton de bascule : trois petites lames, en bois ([wood]) ou en couleurs. */
@Composable
private fun XyloIcon(wood: Boolean) {
    Canvas(Modifier.size(25.dp)) {
        val colors = if (wood) listOf(Color(0xFFC58A4E), Color(0xFFB07238), Color(0xFF96592A))
        else listOf(Color(0xFFFF4D6D), Color(0xFFFFC93C), Color(0xFF4D96FF))
        val h = size.height * 0.24f
        val gap = (size.height - 3 * h) / 2f
        for (i in 0 until 3) {
            val w = size.width * (1f - i * 0.18f)
            val x = (size.width - w) / 2f
            val y = i * (h + gap)
            drawRoundRect(colors[i], Offset(x, y), Size(w, h), CornerRadius(h * 0.4f, h * 0.4f))
            if (wood) {
                drawCircle(Color(0xFF3A2416), h * 0.17f, Offset(x + w * 0.14f, y + h / 2f))
                drawCircle(Color(0xFF3A2416), h * 0.17f, Offset(x + w * 0.86f, y + h / 2f))
            }
        }
    }
}
