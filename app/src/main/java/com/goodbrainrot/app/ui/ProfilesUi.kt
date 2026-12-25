package com.goodbrainrot.app.ui

import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.ui.theme.InkColor

private val MissingRed = Color(0xFFB23A4A)

/** Barre du profil enfant courant (avatar, prénom, niveau + barre d'XP). */
@Composable
fun ProfileBar(onClick: () -> Unit, modifier: Modifier = Modifier, large: Boolean = false) {
    val v by Profiles.version
    val p = remember(v) { Profiles.current() }
    val lvl = Profiles.level(p.xp)
    val frac = Profiles.xpInLevel(p.xp).toFloat() / Profiles.xpPerLevel()
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFFEDE3F2))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AvatarIcon(p.avatar, size = if (large) 48.dp else 34.dp)
        Column(modifier = Modifier.padding(start = 10.dp).weight(1f)) {
            Text(
                p.name, fontWeight = FontWeight.Bold, color = InkColor, fontSize = if (large) 21.sp else 15.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(stringResource(R.string.profile_level_short) + " $lvl", color = InkColor, fontSize = if (large) 16.sp else 12.sp, maxLines = 1, softWrap = false)
            LinearProgressIndicator(
                progress = { frac.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
                color = Color(0xFFE8A0C0),
                trackColor = Color(0x33000000)
            )
        }
        Text(" ▾", color = InkColor, fontSize = 14.sp)
    }
}

/**
 * Dialog « Qui joue ? » : sélection d'un profil + création.
 * La suppression passe par une confirmation explicite qui nomme le profil ; en baby mode (c'est
 * l'enfant qui a l'écran) on peut seulement choisir un profil : ni suppression, ni création, ni âge.
 * L'âge se demande à la création ; pour un profil qui n'en a pas, il est proposé une fois, sans insister.
 */
@Composable
fun ProfileDialog(onDismiss: () -> Unit) {
    val v by Profiles.version
    val children = remember(v) { Profiles.list.toList() }
    val babyMode by Settings.babyMode
    var newName by remember { mutableStateOf("") }
    var newAvatar by remember { mutableStateOf(Profiles.AVATARS.first()) }
    var newAge by remember { mutableStateOf(AgeBand.UNSET) }
    var ageOf by remember { mutableStateOf("") }       // profil dont un parent règle l'âge ("" = aucun)
    var missing by remember { mutableStateOf(false) }   // « Ajouter » touché sans prénom ou sans âge
    // Dès qu'un profil a un âge, en créer un autre demande un parent : sinon un enfant s'inventerait un profil plus grand.
    val holdToAdd = children.any { it.age != AgeBand.UNSET }
    // id du profil dont la suppression attend une confirmation ("" = aucune)
    var pendingDelete by remember { mutableStateOf("") }

    // (la fenêtre du dialogue commence après les barres du téléphone, mais se croit aussi grande que l'écran : on lui retire leur taille)
    val bars = WindowInsets.safeDrawing.asPaddingValues(); val dir = androidx.compose.ui.platform.LocalLayoutDirection.current
    val overX = bars.calculateLeftPadding(dir) + bars.calculateRightPadding(dir); val overY = bars.calculateTopPadding() + bars.calculateBottomPadding()
    Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.padding(end = overX, bottom = overY).padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        // téléphone couché, tablette : les enfants à gauche, l'âge et l'ajout à droite
        val two = maxWidth >= 560.dp && !babyMode
        val list: @Composable () -> Unit = {
                children.forEach { child ->
                    val sel = child.id == Profiles.currentId.value
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) Color(0xFFE8A0C0).copy(alpha = 0.3f) else Color.Transparent)
                            .clickable { Profiles.select(child.id); onDismiss() }
                            // marges réduites à droite/haut/bas : la corbeille y loge sa zone tactile de 48 dp
                            // sans changer la hauteur de la ligne ni la position de l'icône
                            .padding(start = 10.dp, top = 3.dp, bottom = 3.dp, end = if (babyMode) 10.dp else 3.dp)
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarIcon(child.avatar, size = 34.dp)
                        Column(modifier = Modifier.padding(start = 10.dp).weight(1f)) {
                            Text(
                                child.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = InkColor,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            if (child.age != AgeBand.UNSET) AgeBadge(child.age)
                        }
                        Text(
                            stringResource(R.string.profile_level_short) + " " + Profiles.level(child.xp),
                            fontSize = 13.sp, color = InkColor, maxLines = 1,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                        if (!babyMode) {
                            Box(
                                modifier = Modifier
                                    .padding(start = 1.dp)
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { pendingDelete = child.id },
                                contentAlignment = Alignment.Center
                            ) {
                                androidx.compose.foundation.Image(
                                    painter = androidx.compose.ui.res.painterResource(R.drawable.ic_trash),
                                    contentDescription = stringResource(R.string.profile_delete_cd, child.name),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
        }
        val age: @Composable () -> Unit = {
                    val current = children.firstOrNull { it.id == Profiles.currentId.value }
                    if (current != null && current.age == AgeBand.UNSET && !current.ageAsked) {
                        AgeCard(current, offer = true, onEdit = { ageOf = current.id }, modifier = Modifier.padding(top = 12.dp))
                    }
        }
        val add: @Composable () -> Unit = {
            Column {
                    Text(stringResource(R.string.profile_add), fontWeight = FontWeight.Bold, color = InkColor)
                    OutlinedTextField(
                        value = newName,
                        // prénom borné : un nom très long casse la barre de profil et la liste
                        onValueChange = { newName = com.goodbrainrot.app.data.cutName(it, Profiles.MAX_NAME_LENGTH) },
                        singleLine = true,
                        label = { Text(stringResource(R.string.profile_name_hint)) },
                        isError = missing && newName.isBlank(),
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Profiles.AVATARS.forEach { a ->
                            val sel = a == newAvatar
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (sel) Color(0xFFE8A0C0) else Color(0x22000000))
                                    .clickable { newAvatar = a },
                                contentAlignment = Alignment.Center
                            ) { AvatarIcon(a, size = 32.dp) }
                        }
                    }
                    Text(
                        stringResource(R.string.age_question), fontWeight = FontWeight.Bold, fontSize = 15.sp,
                        color = if (missing && newAge == AgeBand.UNSET) MissingRed else InkColor,
                        modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                    )
                    AgePicker(newAge, { newAge = it }, Modifier.padding(bottom = 12.dp))
                    val create = {
                        // relu au moment du tap : pas de création si le baby mode vient d'être activé
                        if (newName.isBlank() || newAge == AgeBand.UNSET) missing = true
                        else if (!Settings.babyMode.value) { Profiles.add(newName.trim(), newAvatar, age = newAge); onDismiss() }
                    }
                    val addLook = Modifier.clip(RoundedCornerShape(16.dp)).background(GoGreen)
                    val addPad = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                    val addContent: @Composable () -> Unit = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(R.drawable.ic_plus),
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp).size(20.dp)
                            )
                            Column {
                                Text(stringResource(R.string.profile_add), color = Color.White, fontWeight = FontWeight.Bold)
                                if (holdToAdd) Text(stringResource(R.string.age_hold_short), color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }
                    if (holdToAdd) HoldGate(
                        requireHold = true, hint = stringResource(R.string.age_hold_hint), onActivate = create, modifier = addLook.then(addPad)
                    ) { addContent() }
                    else Box(modifier = addLook.clickable { create() }.then(addPad)) { addContent() }
            }
        }
        Card(modifier = Modifier.widthIn(max = if (two) 760.dp else 420.dp).fillMaxWidth()) {
            Text(
                stringResource(R.string.profile_who_plays), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = InkColor,
                modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 10.dp)
            )
            // (chaque colonne défile : avec beaucoup de profils, ou le clavier ouvert, la carte dépasse l'écran)
            if (two) Row(Modifier.padding(start = 20.dp, end = 20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 18.dp)) { list(); age() }
                Column(Modifier.weight(1.1f).verticalScroll(rememberScrollState()).padding(bottom = 18.dp)) { add() }
            } else Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                list()
                if (babyMode) Text(
                    stringResource(R.string.profile_locked_baby_mode), fontSize = 13.sp, color = InkColor.copy(alpha = 0.8f),
                    modifier = Modifier.padding(top = 12.dp)
                ) else { age(); Box(modifier = Modifier.size(16.dp)); add() }
            }
        }
        }
    }

    if (ageOf.isNotEmpty() && !babyMode) AgeSettingsDialog(ageOf) { ageOf = "" }

    // Confirmation explicite, qui nomme le profil : la suppression efface aussi toute sa progression.
    val toDelete = children.firstOrNull { it.id == pendingDelete }
    if (toDelete != null && !babyMode) {
        AlertDialog(
            onDismissRequest = { pendingDelete = "" },
            title = { Text(stringResource(R.string.profile_delete_title, toDelete.name)) },
            text = { Text(stringResource(R.string.profile_delete_text, toDelete.name)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = ""
                    if (!Settings.babyMode.value) Profiles.delete(toDelete.id)
                }) { Text(stringResource(R.string.profile_delete_yes), color = Color(0xFFB23A4A), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = "" }) { Text(stringResource(R.string.shell_cancel)) }
            }
        )
    }
}
