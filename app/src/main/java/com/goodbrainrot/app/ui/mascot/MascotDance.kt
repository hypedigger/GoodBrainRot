package com.goodbrainrot.app.ui.mascot

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * La danse sur la musique de l'enfant : l'instrument annonce chaque note ([note]), la mascotte en fait un pas.
 * Rien n'est alloué ni recomposé pendant qu'on joue : la note passe directement à la mascotte.
 */
internal class MascotDance(val mascot: Mascot) {
    @Volatile internal var notes = 0
    @Volatile internal var last = 0L

    /** [pitch] 0 (grave) .. 1 (aigu) ; [force] 0 .. 1 (un coup de grosse caisse : 1). */
    fun note(pitch: Float, force: Float = 0.7f) {
        notes++; last = SystemClock.uptimeMillis()
        if (mascot.mood != Mascot.Mood.HAPPY) mascot.mood = Mascot.Mood.HAPPY
        mascot.dance(pitch, force)
    }
}

/** Vrai quand la musique est finie : assez de notes jouées, puis un vrai silence. */
internal fun danceOver(notes: Int, silentMs: Long): Boolean = notes >= 12 && silentMs in 2_600L..60_000L

@Composable
internal fun rememberMascotDance(): MascotDance {
    val m = rememberMascot()
    return remember(m) { MascotDance(m) }
}

/**
 * La mascotte d'un écran d'instrument : elle attend la musique, danse dessus, salue quand elle s'arrête et le dit
 * une seule fois par visite, dans un silence. Sans musique, elle fait ses petits gestes ; elle ne réclame rien.
 */
@Composable
internal fun DancingMascot(dance: MascotDance, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current; val m = dance.mascot
    LaunchedEffect(m) {
        m.costume = Wardrobe.worn
        delay(600); if (dance.notes == 0) m.act(Mascot.Act.WAVE)
        var told = false; var idle = 0L
        while (true) {
            delay(400)
            if (m.dancing) { idle = 0L; continue }
            idle += 400
            if (!told && danceOver(dance.notes, SystemClock.uptimeMillis() - dance.last)) told = m.say(context, MascotLines.DANCE)
            else if (idle >= 11_000L) { idle = 0L; m.act(listOf(Mascot.Act.TAP_FOOT, Mascot.Act.LOOK_AROUND, Mascot.Act.HOP).random()) }
        }
    }
    MascotStage(m, size, modifier) { }
}

/** Sa taille sur un écran d'instrument : debout sur le haut du clavier, jamais sur les touches. */
internal fun danceSize(width: Dp, height: Dp): Dp = when {
    minOf(width, height) >= 600.dp -> if (height > width) 170.dp else 128.dp
    height > width -> 104.dp
    else -> 68.dp
}
