package com.goodbrainrot.app.ui

import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch
import kotlin.math.max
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

    Column(
        modifier = Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF17152B), Color(0xFF0C0B17)))
        )
    ) {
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
        // nombre de coups par pad : relance l'animation de frappe du pad
        val hits = remember(kit) { mutableStateListOf<Int>().apply { repeat(pads.size) { add(0) } } }
        val rows = pads.size / 4
        val fx = remember(kit) { PadFxState(cols = 4, rows = rows) }
        val hit: (Int) -> Unit = { idx ->
            if (kitReady.value) {
                Haptics.tap(context)
                // premier fichier du kit disponible, sinon synthèse : jamais de pad muet
                if (pads[idx].files.none { SampleEngine.play(folder, it) }) SoundEngine.playDrum(pads[idx].kind)
                hits[idx] = hits[idx] + 1
                val k = pads[idx].kind
                val big = k == DrumKind.KICK || k == DrumKind.BASS || k == DrumKind.SNARE ||
                    k == DrumKind.CLAP || k == DrumKind.CRASH
                fx.hit(idx, padColorFor(idx), if (big) 1f else 0.65f, bass = k == DrumKind.KICK || k == DrumKind.BASS)
            }
        }
        val currentHit by rememberUpdatedState(hit)
        val density = LocalDensity.current
        val gapPx = with(density) { PadGap.toPx() }
        val insetPx = with(density) { PadInset.toPx() }
        Box(modifier = Modifier.fillMaxSize()) {
            // halo coloré + onde de basse, derrière les pads
            PadGlowLayer(fx, gapPx, insetPx)
            // Grille de pads (5 rangées de 4) qui remplit la hauteur restante.
            // Les doigts sont suivis sur toute la grille, comme au piano : poser un doigt joue le pad,
            // glisser sur un autre pad le joue à son tour ; plusieurs doigts à la fois.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(PadInset)
                    .graphicsLayer { alpha = if (loading) 0.4f else 1f }
                    .pointerInput(kit) {
                        val gap = PadGap.toPx()
                        val step = 3.dp.toPx()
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
                                        fx.up(id)
                                        continue
                                    }
                                    val at = padAt(change.position)
                                    // traînée lumineuse sous le doigt (repère du canevas = grille + marge)
                                    val trailPad = if (at >= 0) at else before
                                    if (trailPad >= 0 && kitReady.value) {
                                        fx.move(id, change.position + Offset(insetPx, insetPx), padColorFor(trailPad), step)
                                    }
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
                verticalArrangement = Arrangement.spacedBy(PadGap)
            ) {
                for (rowStart in 0 until pads.size step 4) {
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(PadGap)
                    ) {
                        for (col in 0 until 4) {
                            val idx = rowStart + col
                            PadButton(
                                pad = pads[idx],
                                color = padColorFor(idx),
                                pressed = held[idx] > 0,
                                hitCount = hits[idx],
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    }
                }
            }
            // onde de choc, étincelles et traînées, au-dessus des pads (ne capte aucun toucher)
            PadFxLayer(fx, gapPx, insetPx)
        }
    }
}

private val PadGap = 10.dp
private val PadInset = 10.dp

// Couleur unique par pad (20 teintes) pour différencier même les emojis répétés.
private fun padColorFor(index: Int): Color {
    val hue = (index * 360f / 20f) % 360f
    return Color.hsv(hue, 0.72f, 1f)
}

/**
 * Pad façon boîte à rythmes : caoutchouc sombre teinté de sa couleur, liseré lumineux, reflet en haut.
 * Frappé, il s'illumine entièrement de sa couleur puis retombe ; tenu, il reste éclairé.
 */
@Composable
private fun PadButton(pad: Pad, color: Color, pressed: Boolean, hitCount: Int, modifier: Modifier = Modifier) {
    val dip = remember { Animatable(0f) }     // écrasement du pad
    val flash = remember { Animatable(0f) }   // illumination
    val pop = remember { Animatable(0f) }     // rebond de l'icône
    LaunchedEffect(hitCount) {
        if (hitCount == 0) return@LaunchedEffect
        launch { dip.snapTo(0.085f); dip.animateTo(0f, spring(dampingRatio = 0.33f, stiffness = 520f)) }
        launch { flash.snapTo(1f); flash.animateTo(0f, tween(520, easing = LinearOutSlowInEasing)) }
        launch { pop.snapTo(1f); pop.animateTo(0f, spring(dampingRatio = 0.28f, stiffness = 360f)) }
    }
    val hold by animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 60 else 260), label = "hold")
    val tilt = if (hitCount % 2 == 0) 1f else -1f
    val shape = RoundedCornerShape(18.dp)
    val body0 = lerp(Color(0xFF14122A), color, 0.24f)
    val body1 = lerp(Color(0xFF0E0C1C), color, 0.12f)
    val bright = lerp(color, Color.White, 0.22f)
    Box(
        modifier = modifier
            .graphicsLayer {
                val base = 1f - 0.04f * hold
                scaleX = base - dip.value * 0.8f
                scaleY = base - dip.value
            }
            .drawBehind {
                // lueur autour du pad quand il est éclairé
                val lit = max(flash.value, hold * 0.7f)
                if (lit > 0.01f) {
                    for (i in 1..3) {
                        val g = i * 5.dp.toPx()
                        drawRoundRect(
                            color.copy(alpha = 0.16f * lit / i),
                            topLeft = Offset(-g, -g), size = Size(size.width + 2 * g, size.height + 2 * g),
                            cornerRadius = CornerRadius(18.dp.toPx() + g)
                        )
                    }
                }
            }
            .clip(shape)
            .drawWithContent {
                val r = CornerRadius(18.dp.toPx())
                val lit = max(flash.value, hold * 0.7f)
                // corps : caoutchouc sombre teinté
                drawRect(Brush.verticalGradient(listOf(body0, body1)))
                // cœur rétroéclairé au repos
                drawRect(
                    Brush.radialGradient(
                        listOf(color.copy(alpha = 0.30f), Color.Transparent),
                        center = Offset(size.width / 2f, size.height * 0.55f),
                        radius = size.maxDimension * 0.62f
                    )
                )
                // illumination complète à la frappe
                if (lit > 0.01f) {
                    drawRect(Brush.verticalGradient(listOf(bright, color)), alpha = lit)
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.55f * flash.value), Color.Transparent),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = size.maxDimension * 0.6f
                        )
                    )
                }
                // reflet en haut
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.13f), 0.35f to Color.Transparent,
                        endY = size.height
                    )
                )
                drawContent()
                // liseré lumineux (plus clair en haut, comme éclairé par-dessus)
                val sw = 2.dp.toPx()
                drawRoundRect(
                    Brush.verticalGradient(
                        listOf(lerp(color, Color.White, 0.35f).copy(alpha = 0.95f), color.copy(alpha = 0.45f))
                    ),
                    topLeft = Offset(sw / 2, sw / 2), size = Size(size.width - sw, size.height - sw),
                    cornerRadius = CornerRadius(r.x - sw / 2), style = Stroke(sw)
                )
                // fin trait sombre intérieur : donne l'épaisseur du pad
                drawRoundRect(
                    Color.Black.copy(alpha = 0.35f),
                    topLeft = Offset(sw * 1.5f, sw * 1.5f), size = Size(size.width - sw * 3, size.height - sw * 3),
                    cornerRadius = CornerRadius(r.x - sw * 1.5f), style = Stroke(sw * 0.6f)
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Icône IA du sample (ic_pad_<sample>) ; fallback emoji si absente.
        val context = LocalContext.current
        val iconRes = remember(pad.sample) {
            context.resources.getIdentifier("ic_pad_${pad.sample}", "drawable", context.packageName)
        }
        val iconMod = Modifier
            .fillMaxSize(0.56f)
            .graphicsLayer {
                val s = 1f + 0.20f * pop.value
                scaleX = s; scaleY = s
                rotationZ = 9f * pop.value * tilt
            }
        if (iconRes != 0) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(iconRes),
                contentDescription = pad.sample,
                modifier = iconMod
            )
        } else {
            Box(iconMod, contentAlignment = Alignment.Center) {
                Text(text = pad.emoji, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
