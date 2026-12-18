package com.goodbrainrot.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.audio.DrumKind
import com.goodbrainrot.app.audio.SampleEngine
import com.goodbrainrot.app.audio.SoundEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * [sample] : nom du pad (icône ic_pad_<sample> + fichier du kit par défaut).
 * [files] : fichiers du kit essayés dans l'ordre, le premier présent gagne ; si aucun
 * n'existe (dossier kits/ absent d'un clone propre), le pad joue la synthèse de [kind] :
 * un pad n'est jamais muet.
 */
private data class Pad(
    val emoji: String,
    val sample: String,
    val kind: DrumKind,
    val color: Color,
    val files: List<String> = listOf(sample)
)

private val PadColorsNeon = listOf(
    Color(0xFFFF5DA2), Color(0xFF49E0FF), Color(0xFF6BFF8F), Color(0xFFFFE94A)
)

private fun c(i: Int) = PadColorsNeon[i % PadColorsNeon.size]

// 20 pads (5x4) — kit hip-hop (boom-bap / 808)
// shaker / claves n'ont pas de fichier dans le kit : synthèse. Le pad woodblock prend perc.wav
// (présent dans le kit mais jamais utilisé avant).
private fun hiphopPads() = listOf(
    Pad("🥁", "kick", DrumKind.KICK, c(0)), Pad("👏", "clap", DrumKind.CLAP, c(1)),
    Pad("🎩", "hat", DrumKind.HAT, c(2)), Pad("🔓", "openhat", DrumKind.OPENHAT, c(3)),
    Pad("🥁", "snare", DrumKind.SNARE, c(1)), Pad("🟫", "rim", DrumKind.RIM, c(2)),
    Pad("🛢️", "tom", DrumKind.TOM, c(3)), Pad("🔔", "cowbell", DrumKind.COWBELL, c(0)),
    Pad("🔊", "808", DrumKind.BASS, c(2)), Pad("🥁", "kick", DrumKind.KICK, c(3)),
    Pad("👏", "clap", DrumKind.CLAP, c(0)), Pad("🎩", "hat", DrumKind.HAT, c(1)),
    Pad("🎹", "stab", DrumKind.STAB, c(3)), Pad("✨", "blip", DrumKind.BLIP, c(0)),
    Pad("🥽", "ride", DrumKind.RIDE, c(1)), Pad("💥", "crash", DrumKind.CRASH, c(2)),
    Pad("🎶", "shaker", DrumKind.SHAKER, c(1)), Pad("🪵", "woodblock", DrumKind.WOODBLOCK, c(2), listOf("woodblock", "perc")),
    Pad("🥢", "claves", DrumKind.CLAVES, c(3)), Pad("🔓", "openhat", DrumKind.OPENHAT, c(0))
)

// 20 pads — kit electro / techno
// vinyl n'a pas de fichier dans le kit : synthèse. Le pad 808 prend bass.wav (jamais utilisé
// avant) : 808.wav est le même fichier que kick.wav, le pad doublait donc la grosse caisse.
private fun electroPads() = listOf(
    Pad("🥁", "kick", DrumKind.KICK, c(1)), Pad("👏", "clap", DrumKind.CLAP, c(2)),
    Pad("🎩", "hat", DrumKind.HAT, c(3)), Pad("🔓", "openhat", DrumKind.OPENHAT, c(0)),
    Pad("🔊", "808", DrumKind.BASS, c(2), listOf("bass", "808")), Pad("🥁", "snare", DrumKind.SNARE, c(3)),
    Pad("⚡", "zap", DrumKind.ZAP, c(0)), Pad("🌊", "sweep", DrumKind.SWEEP, c(1)),
    Pad("🔫", "laser", DrumKind.LASER, c(2)), Pad("🎹", "stab", DrumKind.STAB, c(3)),
    Pad("🔔", "cowbell", DrumKind.COWBELL, c(0)), Pad("✨", "blip", DrumKind.BLIP, c(1)),
    Pad("🥁", "kick", DrumKind.KICK, c(2)), Pad("👏", "clap", DrumKind.CLAP, c(3)),
    Pad("💥", "crash", DrumKind.CRASH, c(0)), Pad("🎩", "hat", DrumKind.HAT, c(1)),
    Pad("💿", "vinyl", DrumKind.VINYL, c(2)), Pad("⚡", "zap", DrumKind.ZAP, c(3)),
    Pad("🌀", "sweep", DrumKind.SWEEP, c(0)), Pad("🔫", "laser", DrumKind.LASER, c(1))
)

/**
 * MPC : grille 4×4 de pads remplissant tout l'écran. Joue un sample du kit s'il
 * est présent (assets/kits/<kit>/), sinon la batterie 808/909 synthétisée.
 */
@Composable
fun MpcScreen(kit: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val folder = "kits/$kit"
    val pads = remember(kit) { if (kit == "electro") electroPads() else hiphopPads() }

    // Le kit est chargé AVANT d'autoriser le jeu : sinon les premiers coups sortaient en
    // synthèse, puis le son changeait une fois les samples décodés.
    val kitReady = remember(kit) { mutableStateOf(SampleEngine.isReady(folder)) }
    LaunchedEffect(kit) {
        withContext(Dispatchers.IO) { SampleEngine.preload(context, folder) }
        var waited = 0
        while (!SampleEngine.isReady(folder) && waited < 4000) {   // borné : au pire on joue quand même
            delay(40)
            waited += 40
        }
        kitReady.value = true
    }
    val loading = !kitReady.value

    StopInstrumentSoundsOnLeave()

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF121225))) {
        Box(modifier = Modifier.fillMaxWidth()) {
            BackButton(onBack = { SoundEngine.stopAll(); onBack() })
            if (loading) {
                // court état de chargement du kit (pads estompés et inactifs en attendant)
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center).size(28.dp),
                    color = Color.White
                )
            }
        }
        // Un pad sous chaque doigt : nombre de doigts posés sur chaque pad (allume le pad)
        val held = remember(kit) { mutableStateListOf<Int>().apply { repeat(pads.size) { add(0) } } }
        val hit: (Int) -> Unit = { idx ->
            if (kitReady.value) {
                Haptics.tap(context)
                // premier fichier du kit disponible, sinon synthèse : jamais de pad muet
                if (pads[idx].files.none { SampleEngine.play(folder, it) }) SoundEngine.playDrum(pads[idx].kind)
            }
        }
        val currentHit by rememberUpdatedState(hit)
        val rows = pads.size / 4
        // Grille de pads (5 rangées de 4) qui remplit la hauteur restante.
        // Les doigts sont suivis sur toute la grille, comme au piano : poser un doigt joue le pad,
        // glisser sur un autre pad le joue à son tour ; plusieurs doigts à la fois.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
                .graphicsLayer { alpha = if (loading) 0.4f else 1f }
                .pointerInput(kit) {
                    val gap = 8.dp.toPx()
                    fun padAt(p: Offset): Int {
                        val cw = (size.width - gap * 3) / 4f
                        val ch = (size.height - gap * (rows - 1)) / rows
                        if (p.x < 0f || p.y < 0f || p.x >= size.width || p.y >= size.height) return -1
                        val col = (p.x / (cw + gap)).toInt().coerceIn(0, 3)
                        val row = (p.y / (ch + gap)).toInt().coerceIn(0, rows - 1)
                        // dans l'espace entre deux pads : on reste sur le pad courant (pas de son)
                        if (p.x - col * (cw + gap) > cw || p.y - row * (ch + gap) > ch) return -2
                        return row * 4 + col
                    }
                    val onPad = HashMap<Long, Int>()
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            for (change in event.changes) {
                                val id = change.id.value
                                val before = onPad[id] ?: -1
                                if (!change.pressed) {
                                    if (before >= 0) held[before] = (held[before] - 1).coerceAtLeast(0)
                                    onPad.remove(id)
                                    continue
                                }
                                val at = padAt(change.position)
                                if (at == -2) continue                    // dans un interstice
                                if (change.changedToDown() || at != before) {
                                    if (before >= 0) held[before] = (held[before] - 1).coerceAtLeast(0)
                                    if (at >= 0) { held[at] = held[at] + 1; currentHit(at) }
                                    onPad[id] = at
                                }
                                change.consume()
                            }
                        }
                    }
                },
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (rowStart in 0 until pads.size step 4) {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (col in 0 until 4) {
                        val idx = rowStart + col
                        val pad = pads[idx]
                        PadButton(
                            pad = pad,
                            color = padColorFor(idx),
                            pressed = held[idx] > 0,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

// Couleur unique par pad (20 teintes) pour différencier même les emojis répétés.
private fun padColorFor(index: Int): Color {
    val hue = (index * 360f / 20f) % 360f
    return Color.hsv(hue, 0.55f, 0.95f)
}

@Composable
private fun PadButton(pad: Pad, color: Color, pressed: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .scale(if (pressed) 0.92f else 1f)
            .clip(RoundedCornerShape(16.dp))
            .background(color.copy(alpha = if (pressed) 1f else 0.85f)),
        contentAlignment = Alignment.Center
    ) {
        // Icône IA du sample (ic_pad_<sample>) ; fallback emoji si absente.
        val context = LocalContext.current
        val iconRes = remember(pad.sample) {
            context.resources.getIdentifier("ic_pad_${pad.sample}", "drawable", context.packageName)
        }
        if (iconRes != 0) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(iconRes),
                contentDescription = pad.sample,
                modifier = Modifier.fillMaxSize(0.55f)
            )
        } else {
            Text(text = pad.emoji, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
    }
}
