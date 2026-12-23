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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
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
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.audio.DrumKind
import com.goodbrainrot.app.audio.SampleEngine
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.ui.mascot.DancingMascot
import com.goodbrainrot.app.ui.mascot.danceSize
import com.goodbrainrot.app.ui.mascot.rememberMascotDance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * [sample] : fichier du kit (assets/kits/<kit>/<sample>.ogg).
 * [icon] : icône ic_pad_<icon> (fallback [emoji]).
 * [level] : 1..4 pour les pads accordés d'une même rangée (basses, accords) : petites marches
 * dessinées dans le coin, pour distinguer des pads qui partagent la même icône. 0 = aucune.
 * [kind] : synthèse de secours si le fichier manque : un pad n'est jamais muet.
 */
private data class Pad(
    val emoji: String,
    val sample: String,
    val kind: DrumKind,
    val icon: String = sample,
    val level: Int = 0
)

// 24 pads (6 rangées de 4) — kit hip-hop boom-bap, en do mineur. Une rangée = une famille :
// batterie, batterie bis, basses 808 (do, mi♭, fa, sol), piano/cuivres, platine, voix et effets.
// Sons : scripts/build_mpc_kits.py (CC0 + synthèse maison), détail dans CREDITS-ASSETS.md.
private fun hiphopPads() = listOf(
    Pad("🥁", "kick", DrumKind.KICK), Pad("🥁", "snare", DrumKind.SNARE),
    Pad("👏", "clap", DrumKind.CLAP), Pad("🎩", "hat", DrumKind.HAT),
    Pad("🥁", "kick2", DrumKind.KICK, icon = "kick"), Pad("🟫", "rim", DrumKind.RIM),
    Pad("🔓", "openhat", DrumKind.OPENHAT), Pad("🎶", "shaker", DrumKind.SHAKER),
    Pad("🔊", "808_c", DrumKind.BASS, icon = "808", level = 1),
    Pad("🔊", "808_eb", DrumKind.BASS, icon = "808", level = 2),
    Pad("🔊", "808_f", DrumKind.BASS, icon = "808", level = 3),
    Pad("🔊", "808_g", DrumKind.BASS, icon = "808", level = 4),
    Pad("🎹", "piano_cm", DrumKind.STAB, icon = "stab", level = 1),
    Pad("🎹", "piano_ab", DrumKind.STAB, icon = "stab", level = 2),
    Pad("🎺", "horn", DrumKind.STAB), Pad("💥", "crash", DrumKind.CRASH),
    Pad("💿", "scratch", DrumKind.VINYL), Pad("💿", "scratch2", DrumKind.VINYL, icon = "vinyl"),
    Pad("⏪", "vinylstop", DrumKind.VINYL, icon = "rewind"), Pad("🎻", "orchhit", DrumKind.STAB),
    Pad("🎤", "yeah", DrumKind.BLIP, icon = "mic"), Pad("📣", "hey", DrumKind.CLAP, icon = "shout"),
    Pad("🫰", "snap", DrumKind.CLAVES, icon = "claves"), Pad("📯", "airhorn", DrumKind.SWEEP)
)

// 24 pads — kit électro / house, en la mineur : batterie 909, cymbales, basses (la, do, fa, sol),
// accords (la m, fa, do, sol : la suite des basses), effets, voix et percussions rigolotes.
private fun electroPads() = listOf(
    Pad("🥁", "kick", DrumKind.KICK), Pad("👏", "clap", DrumKind.CLAP),
    Pad("🥁", "snare", DrumKind.SNARE), Pad("🎩", "hat", DrumKind.HAT),
    Pad("🥁", "kick2", DrumKind.KICK, icon = "kick"), Pad("🔓", "openhat", DrumKind.OPENHAT),
    Pad("🥽", "ride", DrumKind.RIDE), Pad("💥", "crash", DrumKind.CRASH),
    Pad("🔊", "bass_a", DrumKind.BASS, icon = "808", level = 1),
    Pad("🔊", "bass_c", DrumKind.BASS, icon = "808", level = 2),
    Pad("🔊", "bass_f", DrumKind.BASS, icon = "808", level = 3),
    Pad("🔊", "bass_g", DrumKind.BASS, icon = "808", level = 4),
    Pad("🎹", "chord_am", DrumKind.STAB, icon = "synth", level = 1),
    Pad("🎹", "chord_f", DrumKind.STAB, icon = "synth", level = 2),
    Pad("🎹", "chord_c", DrumKind.STAB, icon = "synth", level = 3),
    Pad("🎹", "chord_g", DrumKind.STAB, icon = "synth", level = 4),
    Pad("🔫", "laser", DrumKind.LASER), Pad("⚡", "zap", DrumKind.ZAP),
    Pad("🌊", "riser", DrumKind.SWEEP, icon = "sweep"), Pad("💥", "boom", DrumKind.KICK, icon = "tom"),
    Pad("🤖", "robot", DrumKind.BLIP, icon = "shout"), Pad("🎤", "hey", DrumKind.CLAP, icon = "mic"),
    Pad("✨", "blip", DrumKind.BLIP), Pad("🔔", "cowbell", DrumKind.COWBELL)
)

/**
 * MPC : 24 pads remplissant tout l'écran — 6 rangées de 4 en portrait, 3 rangées de 8 en paysage
 * (chaque rangée paysage = deux rangées portrait côte à côte, même ordre). Joue le sample du kit
 * (assets/kits/<kit>/), sinon la batterie synthétisée.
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
    val dance = rememberMascotDance()
    val room = LocalConfiguration.current
    val danceDp = danceSize(room.screenWidthDp.dp, room.screenHeightDp.dp)

    DarkEdges()
    // couché, le bouton retour passe à gauche des pads : ils prennent toute la hauteur
    val lying = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val head: @Composable (Modifier) -> Unit = { m ->
        Box(modifier = m) {
            BackButton(onBack = { SoundEngine.stopAll(); onBack() })
            if (loading) {
                // court état de chargement du kit (pads estompés et inactifs en attendant)
                CircularProgressIndicator(
                    modifier = Modifier.align(if (lying) Alignment.Center else Alignment.CenterEnd).padding(end = if (lying) 0.dp else 16.dp).size(28.dp),
                    color = Color.White
                )
            }
        }
    }
    val board: @Composable () -> Unit = {
        // Un pad sous chaque doigt : nombre de doigts posés sur chaque pad (allume le pad)
        val held = remember(kit) { mutableStateListOf<Int>().apply { repeat(pads.size) { add(0) } } }
        // nombre de coups par pad : relance l'animation de frappe du pad
        val hits = remember(kit) { mutableStateListOf<Int>().apply { repeat(pads.size) { add(0) } } }
        val density = LocalDensity.current
        val gapPx = with(density) { PadGap.toPx() }
        val insetPx = with(density) { PadInset.toPx() }
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Paysage : 3 rangées de 8 (des pads presque carrés au lieu de 6 rangées écrasées)
        val cols = if (maxWidth > maxHeight * 1.2f) 8 else 4
        val rows = pads.size / cols
        val fx = remember(kit, cols) { PadFxState(cols = cols, rows = rows) }
        val hit: (Int) -> Unit = { idx ->
            if (kitReady.value) {
                Haptics.tap(context)
                // sample du kit, sinon synthèse : jamais de pad muet
                if (!SampleEngine.play(folder, pads[idx].sample)) SoundEngine.playDrum(pads[idx].kind)
                hits[idx] = hits[idx] + 1
                val k = pads[idx].kind
                dance.note(padPitch(k, pads[idx].level), if (k == DrumKind.KICK || k == DrumKind.BASS || k == DrumKind.CRASH) 1f else 0.7f)
                val big = k == DrumKind.KICK || k == DrumKind.BASS || k == DrumKind.SNARE ||
                    k == DrumKind.CLAP || k == DrumKind.CRASH
                fx.hit(idx, padColorFor(idx, pads.size), if (big) 1f else 0.65f, bass = k == DrumKind.KICK || k == DrumKind.BASS)
            }
        }
        val currentHit by rememberUpdatedState(hit)
        Box(modifier = Modifier.fillMaxSize()) {
            // halo coloré + onde de basse, derrière les pads
            PadGlowLayer(fx, gapPx, insetPx)
            // Grille de pads (6×4 ou 3×8) qui remplit la place restante.
            // Les doigts sont suivis sur toute la grille, comme au piano : poser un doigt joue le pad,
            // glisser sur un autre pad le joue à son tour ; plusieurs doigts à la fois.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(PadInset)
                    .graphicsLayer { alpha = if (loading) 0.4f else 1f }
                    .pointerInput(kit, cols) {
                        val gap = PadGap.toPx()
                        val step = 3.dp.toPx()
                        fun padAt(p: Offset): Int {
                            val cw = (size.width - gap * (cols - 1)) / cols
                            val ch = (size.height - gap * (rows - 1)) / rows
                            if (p.x < 0f || p.y < 0f || p.x >= size.width || p.y >= size.height) return -1
                            val col = (p.x / (cw + gap)).toInt().coerceIn(0, cols - 1)
                            val row = (p.y / (ch + gap)).toInt().coerceIn(0, rows - 1)
                            // dans l'espace entre deux pads : on reste sur le pad courant (pas de son)
                            if (p.x - col * (cw + gap) > cw || p.y - row * (ch + gap) > ch) return -2
                            return row * cols + col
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
                                        fx.move(id, change.position + Offset(insetPx, insetPx), padColorFor(trailPad, pads.size), step)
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
                for (rowStart in 0 until pads.size step cols) {
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(PadGap)
                    ) {
                        for (col in 0 until cols) {
                            val idx = rowStart + col
                            PadButton(
                                pad = pads[idx],
                                color = padColorFor(idx, pads.size),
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
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF17152B), Color(0xFF0C0B17)))))
        if (lying) Row(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxHeight().zIndex(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                head(Modifier)
                DancingMascot(dance, danceDp + 16.dp, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp))
            }
            Box(Modifier.weight(1f)) { board() }
        } else Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().zIndex(1f)) { head(Modifier.fillMaxWidth()); DancingMascot(dance, danceDp, Modifier.align(Alignment.BottomCenter)) }
            Box(Modifier.weight(1f)) { board() }
        }
    }
}

/** Hauteur du son d'un pad, 0 (grosse caisse) .. 1 (cymbales, petits bruits) : ce que danse la mascotte. */
private fun padPitch(k: DrumKind, level: Int): Float = when (k) {
    DrumKind.KICK -> 0f
    DrumKind.BASS -> 0.08f + 0.06f * level
    DrumKind.SNARE, DrumKind.CLAP, DrumKind.RIM, DrumKind.VINYL -> 0.5f
    DrumKind.STAB -> 0.4f + 0.1f * level
    else -> 0.85f
}

private val PadGap = 10.dp
private val PadInset = 10.dp

// Couleur unique par pad (arc-en-ciel sur toute la grille) pour différencier même les icônes répétées.
private fun padColorFor(index: Int, count: Int): Color {
    val hue = (index * 360f / count) % 360f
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
                // pads accordés : petites marches qui montent (1 à 4) dans le coin bas-droit
                if (pad.level > 0) {
                    val bw = 4.dp.toPx(); val bg = 2.5.dp.toPx(); val bh = 4.dp.toPx()
                    val right = size.width - 9.dp.toPx(); val bottom = size.height - 8.dp.toPx()
                    for (i in 0 until 4) {
                        val h = bh * (i + 1)
                        drawRoundRect(
                            if (i < pad.level) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.18f),
                            topLeft = Offset(right - (4 - i) * (bw + bg) + bg, bottom - h),
                            size = Size(bw, h), cornerRadius = CornerRadius(bw / 2)
                        )
                    }
                }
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
        // Icône IA du pad (ic_pad_<icon>) ; fallback emoji si absente.
        val context = LocalContext.current
        val iconRes = remember(pad.icon) {
            context.resources.getIdentifier("ic_pad_${pad.icon}", "drawable", context.packageName)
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
