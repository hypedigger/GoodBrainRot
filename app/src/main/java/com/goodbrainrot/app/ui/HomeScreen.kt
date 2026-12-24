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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.goodbrainrot.app.MainActivity
import com.goodbrainrot.app.R
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.applyBabyMode
import com.goodbrainrot.app.audio.BrainRotSfx
import com.goodbrainrot.app.findActivity
import com.goodbrainrot.app.ui.theme.CreepsterFamily
import com.goodbrainrot.app.ui.theme.DeepRainbow
import kotlinx.coroutines.TimeoutCancellationException
import com.goodbrainrot.app.ui.mascot.HomeMascot
import com.goodbrainrot.app.ui.party.Birthday
import com.goodbrainrot.app.ui.party.PartyReveal
import com.goodbrainrot.app.ui.mascot.WardrobeButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

@Composable
fun HomeScreen(onOpenActivity: (String) -> Unit, onOpenOptions: () -> Unit) {
    val babyMode by Settings.babyMode
    val activity = LocalContext.current.findActivity()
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
    val gear: @Composable () -> Unit = {
        HoldGate(
            requireHold = babyMode,
            hint = stringResource(R.string.parent_gate_hint),
            onActivate = onOpenOptions,
            modifier = Modifier.size(48.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_gear),
                contentDescription = stringResource(R.string.options),
                modifier = Modifier.size(34.dp)
            )
        }
    }
    // Espace parents (partie à part) : icône à droite du titre
    val parents: @Composable () -> Unit = {
        HoldGate(
            requireHold = babyMode,
            hint = stringResource(R.string.parent_gate_hint_parents),
            onActivate = { onOpenActivity(Routes.PARENTS) },
            modifier = Modifier.size(48.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_chart),
                contentDescription = stringResource(R.string.parents_title),
                modifier = Modifier.size(34.dp)
            )
        }
    }
    // Interrupteur baby mode (tap pour activer, appui long 3 s pour désactiver).
    // Zone tactile de 48 dp de haut (l'interrupteur seul n'en fait que 32).
    val babySwitch: @Composable (Modifier, Boolean) -> Unit = { m, showLabel ->
        HoldGate(
            requireHold = babyMode,
            hint = stringResource(R.string.baby_mode_off_hint),
            onActivate = {
                val newValue = !Settings.babyMode.value
                val main = activity as? MainActivity
                if (main != null) {
                    // l'activité suit l'épinglage réel et prévient si la demande n'aboutit pas
                    main.setBabyModeFromUi(newValue)
                } else {
                    Settings.setBabyMode(newValue)
                    activity?.applyBabyMode(newValue)
                }
            },
            modifier = m.heightIn(min = 48.dp)
        ) {
            val zombie by ZombieState.active
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(if (zombie) R.drawable.zombie_brain else R.drawable.ic_baby),
                    contentDescription = if (showLabel) null else stringResource(R.string.baby_mode_label),
                    modifier = Modifier.padding(end = 6.dp).size(26.dp)
                )
                if (showLabel) Text(
                    text = stringResource(R.string.baby_mode_label), maxLines = 1,
                    fontSize = if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 370) 14.sp else 18.sp     // petit téléphone : le russe est long
                )
                Switch(
                    checked = babyMode,
                    onCheckedChange = null,
                    modifier = Modifier.padding(start = if (showLabel) 12.dp else 4.dp)
                )
            }
        }
    }
    // Numéro de version, sur l'écran de démarrage (pour vérifier la version installée).
    val version: @Composable (Modifier) -> Unit = { m ->
        Text(
            text = "v${com.goodbrainrot.app.BuildConfig.VERSION_NAME}",
            fontSize = 12.sp / LocalDensity.current.fontScale,   // un repère, pas un texte à lire : il ne grandit pas avec la police
            color = Color(0xFF7A7286),
            maxLines = 1, softWrap = false,
            modifier = m
        )
    }

    // Décor du matin au crayon + ballons qui montent (on peut les éclater) : voir MenuBackdrop.
    MenuBackdrop(MenuTheme.HOME) { BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = minOf(maxWidth, maxHeight) < 370.dp   // petit téléphone
        val wide = maxWidth > maxHeight && maxWidth >= 900.dp   // tablette couchée : la mascotte dans la marge, à gauche des tuiles
        val large = maxWidth >= 600.dp      // tablette : les tuiles au milieu de l'écran
        if (maxWidth > maxHeight && maxHeight < 500.dp) {
            // Téléphone tenu en paysage : tout l'en-tête sur UNE ligne (réglages, titre, profil, mode bébé, parents),
            // pour laisser la hauteur aux six tuiles (empilé comme en portrait, il n'en restait que des bandes).
            // Le prénom de l'enfant garde toujours sa place : « Mode bébé » se réduit d'abord à son dessin, puis le titre au logo.
            val showTitle = maxWidth >= 690.dp
            val showLabel = maxWidth >= 860.dp
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).menuGlass(20.dp).padding(horizontal = 6.dp, vertical = 2.dp)) {
                    gear()
                    BrainHeader(modifier = Modifier.padding(start = 4.dp), showTitle = showTitle)
                    ProfileBar(onClick = { showProfile = true }, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    PurseChip(Modifier.padding(horizontal = 10.dp)) { onOpenActivity(Routes.album()) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        babySwitch(Modifier, showLabel)
                        version(Modifier)
                    }
                    parents()
                }
                Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.Bottom) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = 10.dp)) {
                        // (assez haut pour le chapeau le plus grand : l'image 3D passe devant les boutons)
                        WardrobeButton(Modifier.padding(bottom = if (compact) 40.dp else 56.dp)) { onOpenActivity(Routes.WARDROBE) }
                        HomeMascot(size = if (compact) 92.dp else 112.dp, quiet = quiet)
                    }
                    MenuGrid(
                        entries = hubs, centerLastRow = true,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        centerVertically = true,
                        arriving = if (docked) null else Routes.PARTY, onPlace = { place = it },
                        onOpen = onOpenActivity
                    )
                }
            }
        } else Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .menuGlass(20.dp)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Box(Modifier.align(Alignment.CenterStart)) { gear() }
                BrainHeader(modifier = Modifier.align(Alignment.Center))
                Box(Modifier.align(Alignment.CenterEnd)) { parents() }
            }

            // l'enfant qui joue, et sa bourse à côté de son prénom (elle ouvre l'album)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                ProfileBar(onClick = { showProfile = true }, modifier = Modifier.weight(1f))
                PurseChip(Modifier.padding(start = 10.dp), height = 56.dp) { onOpenActivity(Routes.album()) }
            }

            // Les six tuiles tiennent toujours au-dessus de la barre du bas : elles rétrécissent
            // au lieu de défiler quand la hauteur manque (petit écran, grande police).
            MenuGrid(
                entries = hubs, centerLastRow = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(start = if (wide) 205.dp else 0.dp),     // tablette couchée : la mascotte garde sa marge, elle ne couvre aucune tuile
                centerVertically = large,
                arriving = if (docked) null else Routes.PARTY, onPlace = { place = it },
                onOpen = onOpenActivity
            )

            // la mascotte, debout à côté de la barre du bas (elle ne couvre rien)
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp)) {
                if (!wide) HomeMascot(size = if (large) 150.dp else if (compact) 88.dp else 104.dp, quiet = quiet, modifier = Modifier.padding(end = 12.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.zIndex(1f)) {
                    if (!wide) WardrobeButton { onOpenActivity(Routes.WARDROBE) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.menuGlass(24.dp).padding(horizontal = 14.dp).padding(bottom = 5.dp)) {
                        babySwitch(Modifier, true)
                        version(Modifier)
                    }
                }
            }
        }
        if (wide && maxHeight >= 500.dp) Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.align(Alignment.BottomStart).padding(start = 30.dp, bottom = 12.dp)) {
            WardrobeButton(Modifier.padding(bottom = 88.dp)) { onOpenActivity(Routes.WARDROBE) }
            HomeMascot(size = 190.dp, quiet = quiet)
        }
        if (reveal) PartyReveal(hubs.first(), { place }, onDock = { docked = true }, onDone = { Birthday.seen(); reveal = false })
    } }
}

/** Logo + titre, avec l'easter egg « zombie » au bout de 10 tapes. */
@Composable
private fun BrainHeader(modifier: Modifier = Modifier, showTitle: Boolean = true) {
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
