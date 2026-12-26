package com.goodbrainrot.app.ui.mascot

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.BrainRotSfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.ui.QuizInk
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.ZombieState
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.party.rememberPartyDay
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.random.Random

/** Tapes de suite pour changer BrainRot en zombie, et pour la guérir. */
private const val ZOMBIE_TAPS = 7

/** Bonjour déjà dit depuis l'ouverture de l'appli : ensuite, elle se contente d'un signe. */
internal var greeted = false

/** Le soir (de 20 h à 6 h), elle a sommeil. */
internal object MascotClock {
    fun evening(hour: Int): Boolean = hour >= 20 || hour < 6
    fun evening(): Boolean = evening(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))

    /** Son humeur quand personne ne l'a touchée depuis [idleMs]. */
    fun mood(evening: Boolean, idleMs: Long): Mascot.Mood = when {
        evening && idleMs > 30_000L || idleMs > 150_000L -> Mascot.Mood.ASLEEP
        evening -> Mascot.Mood.SLEEPY
        idleMs > 40_000L -> Mascot.Mood.BORED
        else -> Mascot.Mood.HAPPY
    }
}

/** Dit une de ces phrases dès que la voix est libre, pendant [patience] ms au plus ; faux si elle a dû se taire. */
internal suspend fun Mascot.sayWhenQuiet(context: Context, lines: IntArray, patience: Long = 2500L): Boolean {
    var left = patience
    while (true) {
        if (say(context, lines)) return true
        if (left <= 0) return false
        delay(250); left -= 250
    }
}

/**
 * Sa vie quand on ne s'occupe pas d'elle : de petits gestes, l'ennui, le sommeil ; un toucher n'importe où la ranime.
 * [talks] : elle peut appeler l'enfant, une seule fois par visite, quand elle s'ennuie.
 */
@Composable
internal fun MascotMoods(m: Mascot, talks: Boolean) {
    val context = LocalContext.current
    LaunchedEffect(m) {
        val since = android.os.SystemClock.uptimeMillis()
        var next = 8_000L; var called = false
        while (true) {
            delay(500)
            val idle = minOf(MascotFinger.idle(), android.os.SystemClock.uptimeMillis() - since)
            val before = m.mood; val now = MascotClock.mood(MascotClock.evening(), idle)
            if (before != now) {
                m.mood = now
                if (before == Mascot.Mood.ASLEEP) { m.act(Mascot.Act.STRETCH); if (talks) m.say(context, MascotLines.WAKE) }
                else if (now == Mascot.Mood.ASLEEP) m.act(Mascot.Act.YAWN)
                else if (now == Mascot.Mood.BORED && talks && !called) called = m.say(context, MascotLines.BORED)
            }
            next -= 500
            if (next <= 0) {
                next = Random.nextLong(9_000, 17_000)
                when (now) {
                    Mascot.Mood.ASLEEP -> Unit
                    Mascot.Mood.SLEEPY -> m.act(if (Random.nextBoolean()) Mascot.Act.YAWN else Mascot.Act.STRETCH)
                    Mascot.Mood.BORED -> m.act(listOf(Mascot.Act.LOOK_AROUND, Mascot.Act.TAP_FOOT).random())
                    else -> m.act(listOf(Mascot.Act.LOOK_AROUND, Mascot.Act.HOP, Mascot.Act.TAP_FOOT, Mascot.Act.THINK, Mascot.Act.STRETCH).random())
                }
            }
        }
    }
}

/**
 * La mascotte de l'accueil : elle accueille l'enfant d'un signe (et d'un mot à l'ouverture de l'appli), suit son doigt,
 * réagit quand on la touche, et s'occupe toute seule le reste du temps. [quiet] : une fenêtre est ouverte, elle attend.
 * La toucher la presse comme une balle, de plus en plus aigu ; [ZOMBIE_TAPS] tapes de suite la changent en zombie, puis chaque tape
 * fait un bruit, et autant de tapes la guérissent. La frotter la fait rire. Le bouton au cintre, à côté d'elle, ouvre sa garde-robe
 * ([onDress]), avec une pastille quand un costume l'attend.
 */
@Composable
internal fun HomeMascot(size: Dp, quiet: Boolean, modifier: Modifier = Modifier, onDress: () -> Unit) {
    val context = LocalContext.current
    val m = rememberMascot(if (MascotClock.evening()) Mascot.Mood.SLEEPY else Mascot.Mood.HAPPY)
    var spoke by remember { mutableLongStateOf(0L) }
    val profile by Profiles.version; val stats = Stats.version.intValue; val change = Wardrobe.version.intValue
    val party = rememberPartyDay()
    LaunchedEffect(profile, stats, change, party) { m.costume = if (party) Costume.PARTY else Wardrobe.worn }
    LaunchedEffect(quiet) {
        if (quiet) return@LaunchedEffect
        delay(700)
        m.act(Mascot.Act.WAVE)
        // (la voix du téléphone met parfois quelques secondes à se réveiller)
        if (!greeted) greeted = m.sayWhenQuiet(context, if (party) MascotLines.PARTY_DAY else if (MascotClock.evening()) MascotLines.EVENING else MascotLines.HELLO, patience = 8_000L)
    }
    if (!quiet) MascotMoods(m, talks = true)
    val fresh = remember(profile, stats, change) { Wardrobe.fresh().isNotEmpty() }
    val zombie by ZombieState.active
    LaunchedEffect(zombie) { m.undead = zombie }
    var taps by remember { mutableIntStateOf(0) }; var tapAt by remember { mutableLongStateOf(0L) }
    Box(modifier) {
    MascotStage(m, size, onPress = {
        val now = System.currentTimeMillis()
        taps = if (now - tapAt < 2_500L) taps + 1 else 1; tapAt = now
        when {
            taps >= ZOMBIE_TAPS -> { taps = 0; Tts.stop(); if (zombie) SoundEngine.playVictory() else BrainRotSfx.zombify(); ZombieState.active.value = !zombie }
            zombie -> { BrainRotSfx.fart(); if (taps % 3 == 0) m.act(Mascot.Act.HOP) }
            else -> { BrainRotSfx.squeeze(taps); if (taps == 1) m.act(Mascot.Act.HOP) }
        }
    }) { tickled ->
        // un mot de temps en temps, quand le doigt la frotte
        val now = System.currentTimeMillis()
        if (tickled && !zombie && now - spoke > 5_000L && m.say(context, MascotLines.TOUCH)) spoke = now
    }
        // à côté d'elle, jamais dessus : la vue 3D passe devant tout le reste
        val d = maxOf(size * 0.32f, 44.dp); val dress = stringResource(R.string.wardrobe_open)
        Box(Modifier.align(Alignment.TopEnd).offset(d * 0.72f, -d * 0.30f).semantics { contentDescription = dress }.clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { BrainRotSfx.squeeze(1); onDress() }) {
            Canvas(Modifier.size(d)) { drawCircle(androidx.compose.ui.graphics.Color(0xF2FFFFFF)); inset(this.size.width * 0.17f) { hanger(QuizInk) } }
            if (fresh) Canvas(Modifier.align(Alignment.TopEnd).offset(3.dp, (-3).dp).size(15.dp)) { newDot() }
        }
    }
}

/**
 * La mascotte d'un écran de fin (quiz, leçon) : elle surgit, fait son geste au bout de [at] ms, puis félicite avec l'une
 * de ces phrases dès que la musique de fin est passée ([sayAt]). Un doigt sur une image la fait taire : le nom passe avant.
 * Si l'enfant vient de gagner un costume, elle l'enfile sous ses yeux.
 */
@Composable
internal fun CheerMascot(size: Dp, act: Mascot.Act, lines: IntArray, at: Long, sayAt: Long, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val m = rememberMascot()
    LaunchedEffect(Unit) {
        m.costume = Wardrobe.worn
        delay(at); m.act(act)
        delay((sayAt - at).coerceAtLeast(0L))
        val won = Wardrobe.fresh()
        if (won.isEmpty()) m.sayWhenQuiet(context, lines)
        else {
            val c = won.last(); Wardrobe.markSeen(listOf(c)); Wardrobe.worn = c
            m.costume = c; m.act(Mascot.Act.SHOW_OFF)
            m.sayWhenQuiet(context, MascotLines.COSTUME_NEW)
        }
        while (true) { delay(Random.nextLong(6_000, 11_000)); m.act(listOf(Mascot.Act.HOP, Mascot.Act.CLAP, Mascot.Act.LOOK_AROUND, Mascot.Act.WAVE).random()) }
    }
    MascotStage(m, size, modifier) { tickled -> if (!tickled && !Tts.isSpeaking) BrainRotSfx.squeeze(1) }
}
