package com.goodbrainrot.app.ui

import com.goodbrainrot.app.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Instruments
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.ui.mascot.DancingMascot
import com.goodbrainrot.app.ui.mascot.danceSize
import com.goodbrainrot.app.ui.mascot.rememberMascotDance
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
 * - jouet : lames laquées de couleur, son synthétisé ;
 * - vrai : lames en bois, son enregistré.
 *
 * L'instrument est dessiné en volume dans un décor de crépuscule ([XyloInstrument], [XyloBackdrop]) ;
 * chaque frappe y déclenche son petit feu d'artifice ([XyloFx]). En paysage les lames sont côte à côte,
 * en portrait elles s'empilent (la plus longue en haut, comme avant).
 */
@Composable
fun XylophoneScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val frequencies = remember { SoundEngine.whiteKeyFrequencies(15).drop(7) } // Do5→Do6
    val real by Settings.xylophoneReal
    val fx = remember { XyloFx() }
    fx.real = real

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

    val dance = rememberMascotDance()
    fun strike(freq: Double) {
        if (!(Settings.xylophoneReal.value && Instruments.xylophone.play(freq))) {
            SoundEngine.playXylo(freq)
        }
    }

    DarkEdges()
    Box(modifier = Modifier.fillMaxSize()) {
        XyloBackdrop(fx, real, Modifier.bleed().fillMaxSize().clipToBounds())
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().zIndex(1f).padding(end = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BackButton(onBack = { SoundEngine.stopAll(); onBack() })
                DancingMascot(dance, danceSize(LocalConfiguration.current.screenWidthDp.dp, LocalConfiguration.current.screenHeightDp.dp))
                // bascule jouet / vrai xylophone : l'icône montre celui qu'on obtiendra
                val target = stringResource(if (real) R.string.inst_opt_sound_toy else R.string.inst_opt_sound_real)
                GlassButton(
                    modifier = Modifier.semantics { contentDescription = target },
                    onClick = { SoundEngine.stopAll(); fx.reset(); Settings.setXylophoneReal(!real) }
                ) { XyloIcon(wood = !real) }
            }
            // Toute la zone sous l'en-tête joue : les marges et les interstices appartiennent à la lame la plus proche.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            val pointerToBar = HashMap<PointerId, Int>()
                            val pointerSlot = HashMap<PointerId, Int>()
                            while (true) {
                                val event = awaitPointerEvent()
                                fx.layout(size.width.toFloat(), size.height.toFloat(), density)
                                // échantillons pas encore prêts : on attend (voir samplesReady)
                                if (Settings.xylophoneReal.value && !samplesReady.value) continue
                                for (change in event.changes) {
                                    if (change.pressed) {
                                        val x = change.position.x
                                        val y = change.position.y
                                        val b = fx.lay.barAt(x, y)
                                        val before = pointerToBar[change.id]
                                        var slot = pointerSlot[change.id]
                                        if (slot == null) {
                                            slot = 0
                                            while (slot < XY_FINGERS - 1 && pointerSlot.containsValue(slot)) slot++
                                            pointerSlot[change.id] = slot
                                            fx.fingerDown(slot)
                                        }
                                        if (before != b) {
                                            if (before != null) fx.release(before)
                                            pointerToBar[change.id] = b
                                            // le son d'abord, au contact ; l'image suit dans la même trame
                                            strike(frequencies[b])
                                            dance.note(b / 7f, if (before == null) 0.7f else 0.45f)
                                            fx.strike(b, x, y, slide = before != null, finger = slot)
                                            // vibration à la frappe seulement, pas à chaque lame d'un glissando
                                            if (before == null) Haptics.tap(context)
                                        }
                                        fx.fingerMove(slot, x, y)
                                    } else {
                                        pointerToBar.remove(change.id)?.let { fx.release(it) }
                                        pointerSlot.remove(change.id)
                                    }
                                }
                            }
                        }
                    }
            ) {
                XyloInstrument(fx, real, if (loading) Modifier.fillMaxSize().alpha(0.4f) else Modifier.fillMaxSize())
                if (loading) {
                    // court état de chargement des échantillons : instrument estompé et inactif
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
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
