package com.goodbrainrot.app.ui

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.BrainRotSfx
import com.goodbrainrot.app.ui.theme.CreepsterFamily
import com.goodbrainrot.app.ui.theme.DeepRainbow
import kotlinx.coroutines.TimeoutCancellationException
import com.goodbrainrot.app.ui.mascot.HomeMascot
import com.goodbrainrot.app.ui.party.Birthday
import com.goodbrainrot.app.ui.party.PartyReveal
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

@Composable
fun HomeScreen(onOpenActivity: (String) -> Unit, onOpenOptions: () -> Unit) {
    val babyMode by Settings.babyMode
    var showProfile by remember { mutableStateOf(false) }
    val profileVersion by Profiles.version
    val party = com.goodbrainrot.app.ui.party.rememberPartyDay()      // son anniversaire : le gâteau passe devant tout
    val hubs = remember(profileVersion, party) { (if (party) listOf(MenuEntry(Routes.PARTY, "", R.string.party_open, iconRes = R.drawable.ic_cake)) else emptyList()) + homeHubs(Profiles.current().age) }

    // la première fois ce jour-là, la tuile du gâteau arrive sous les yeux de l'enfant
    var reveal by remember(party, Profiles.currentId.value) { mutableStateOf(party && Birthday.unseen()) }
    var docked by remember(reveal) { mutableStateOf(!reveal) }
    var place by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

    if (showProfile) ProfileDialog(onDismiss = { showProfile = false })

    // Rappel de soutien (Ko-fi) : peu après l'affichage de l'accueil, jamais en baby mode (c'est l'enfant qui a l'écran).
    val supportDue by Settings.supportPromptDue
    var showSupport by remember { mutableStateOf(false) }
    LaunchedEffect(supportDue, babyMode, showProfile, reveal) {
        if (supportDue && !babyMode && !showProfile && !reveal) { delay(900); showSupport = true }
    }
    // l'accueil est posé : les fichiers de l'album se lisent en tâche de fond, il s'ouvrira déjà rempli
    val context = LocalContext.current
    LaunchedEffect(Unit) { delay(3000); AlbumFiles.load(context) }
    val quiet = showProfile || showSupport || reveal          // une fenêtre par-dessus : la mascotte se tait
    if (showSupport) SupportDialog(onClose = { optOut -> showSupport = false; Settings.dismissSupportPrompt(optOut) })

    // Morceaux communs aux deux dispositions (portrait / téléphone en paysage)
    val gear: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { size ->
        HoldGate(
            requireHold = babyMode,
            hint = stringResource(R.string.parent_gate_hint),
            onActivate = onOpenOptions,
            modifier = Modifier.size(size)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_gear),
                contentDescription = stringResource(R.string.options),
                modifier = Modifier.size(size * 0.7f)
            )
        }
    }
    // Décor du matin au crayon + ballons qui montent (on peut les éclater) : voir MenuBackdrop.
    MenuBackdrop(MenuTheme.HOME, Modifier.zombieTint()) { BoxWithConstraints(Modifier.fillMaxSize()) {
        // Une seule ligne en haut (l'enfant, sa bourse, le rouage), et toute la place aux tuiles. Le mode bébé et l'espace
        // parents sont dans les réglages ; la garde-robe s'ouvre par le bouton au cintre, à côté de la mascotte.
        val roomy = maxWidth >= 760.dp      // le titre de l'appli, quand il y a la place
        val large = minOf(maxWidth, maxHeight) >= 600.dp
        val edge = if (large) 24.dp else if (maxHeight < 370.dp) 8.dp else 14.dp
        Column(Modifier.fillMaxSize().padding(horizontal = edge, vertical = if (maxWidth > maxHeight && !large) 6.dp else edge)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = if (large) 14.dp else 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    ProfileBar(onClick = { showProfile = true }, modifier = Modifier.weight(1f, fill = false).widthIn(max = if (large) 320.dp else 240.dp), large = large)
                    PurseChip(height = if (large) 68.dp else 50.dp) { onOpenActivity(Routes.album()) }
                }
                if (roomy) BrainHeader()
                Box(Modifier.menuGlass(34.dp)) { gear(if (large) 64.dp else 48.dp) }
            }
            HomeTiles(
                hubs = hubs, star = Routes.HUB_GAMES, modifier = Modifier.fillMaxWidth().weight(1f),
                arriving = if (docked) null else Routes.PARTY, onPlace = { place = it },
                mascot = { size, m -> HomeMascot(size = size, quiet = quiet, modifier = m) { onOpenActivity(Routes.WARDROBE) } },
                onOpen = onOpenActivity
            )
        }
        if (reveal) PartyReveal(hubs.first(), { place }, onDock = { docked = true }, onDone = { Birthday.seen(); reveal = false })
    } }
}

/** Logo + titre, avec l'easter egg « zombie » au bout de 10 tapes. */
@Composable
internal fun BrainHeader(modifier: Modifier = Modifier, showTitle: Boolean = true) {
    val zombie by ZombieState.active
    var taps by remember { mutableIntStateOf(0) }
    val shrink by animateFloatAsState(
        targetValue = if (zombie) 1f else (1f - taps * 0.07f).coerceAtLeast(0.25f),
        label = "shrink"
    )

    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        if (!zombie) {
            Image(
                painter = painterResource(R.drawable.logo_brain),
                contentDescription = null,
                modifier = Modifier
                    .size(56.dp)
                    .scale(shrink)
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = {
                            taps++
                            if (taps >= 10) {
                                BrainRotSfx.zombify()
                                ZombieState.active.value = true
                            } else BrainRotSfx.squeeze(taps)
                        })
                    }
            )
            if (showTitle) Text(
                text = buildAnnotatedString {
                    "GoodBrainRot".forEachIndexed { index, char ->
                        withStyle(SpanStyle(color = DeepRainbow[index % DeepRainbow.size])) {
                            append(char)
                        }
                    }
                },
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold
            )
        } else {
            Image(
                painter = painterResource(R.drawable.zombie_brain),
                contentDescription = null,
                modifier = Modifier
                    .size(60.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = {
                            BrainRotSfx.fart()
                        })
                    }
            )
            Text(
                text = "BrainRot",
                fontFamily = CreepsterFamily,
                fontSize = 40.sp,
                color = Color(0xFF8FB36B)
            )
            // Numéro de version, gris, discret, sous le titre
            Text(
                text = "v${com.goodbrainrot.app.BuildConfig.VERSION_NAME}",
                fontSize = 11.sp,
                color = Color(0xFF9A9A9A)
            )
        }
    }
}

/**
 * Zone cliquable avec « parent gate » optionnel : si [requireHold] est vrai,
 * il faut maintenir l'appui 3 secondes pour déclencher [onActivate] ; un tap
 * court affiche seulement [hint]. Sinon, simple tap. [hintOnCancel] à false : pas de
 * message quand l'appui est interrompu (le doigt fait défiler une liste).
 */
@Composable
fun HoldGate(
    requireHold: Boolean,
    hint: String,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
    hintOnCancel: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    // le geste reste en place d'un affichage à l'autre : toujours l'action et le message du moment (l'enfant a pu changer)
    val activate by rememberUpdatedState(onActivate)
    val message by rememberUpdatedState(hint)
    Box(
        modifier = modifier.pointerInput(requireHold) {
            detectTapGestures(
                onPress = {
                    if (requireHold) {
                        var heldLongEnough = false
                        var released = false
                        try {
                            released = withTimeout(3000) { tryAwaitRelease() }
                        } catch (e: TimeoutCancellationException) {
                            heldLongEnough = true
                        }
                        if (heldLongEnough) activate()
                        else if (released || hintOnCancel) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                },
                onTap = { if (!requireHold) activate() }
            )
        },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
