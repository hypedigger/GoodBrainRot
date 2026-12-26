package com.goodbrainrot.app.ui.mascot

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.audio.VoiceMeter
import com.goodbrainrot.app.data.AnimalSoundPlayer

/**
 * La voix de la mascotte : celle de toute l'appli. Ses lèvres suivent TOUT ce que l'appli dit pendant qu'elle est là (le nom
 * d'une image touchée, par exemple) ; mais quand c'est elle qui prend la parole, elle attend son tour.
 */
internal object MascotVoice : Mascot.Voice {
    /** Une autre voix ou un cri en cours : elle ne parle jamais par-dessus. Muette en mode bébé si un parent l'a voulu. */
    override fun say(text: String): Boolean {
        if (Settings.babyMode.value && !Settings.mascotTalksToBaby.value) return false
        if (Tts.isSpeaking || AnimalSoundPlayer.isPlaying) return false
        return Tts.speak(text, Tts.Voice.SOFT) || Tts.speak(text)
    }
    override fun read(m: Mascot.Mouth): Boolean { val on = VoiceMeter.read(); m.open = VoiceMeter.open; m.wide = VoiceMeter.wide; return on }
}

/** Ses phrases, par occasion. Jamais deux fois la même de suite. */
internal object MascotLines {
    val HELLO = intArrayOf(R.string.mascot_say_hello1, R.string.mascot_say_hello2, R.string.mascot_say_hello3)
    val TOUCH = intArrayOf(R.string.mascot_say_touch1, R.string.mascot_say_touch2, R.string.mascot_say_touch3)
    val STARS_3 = intArrayOf(R.string.mascot_say_three1, R.string.mascot_say_three2)
    val STARS_2 = intArrayOf(R.string.mascot_say_two1, R.string.mascot_say_two2)
    val STARS_1 = intArrayOf(R.string.mascot_say_one1, R.string.mascot_say_one2)
    val SONG = intArrayOf(R.string.mascot_say_song1, R.string.mascot_say_song2)
    val EVENING = intArrayOf(R.string.mascot_say_evening1)
    val WAKE = intArrayOf(R.string.mascot_say_wake)
    val BORED = intArrayOf(R.string.mascot_say_bored)
    val COSTUME = intArrayOf(R.string.mascot_say_costume1, R.string.mascot_say_costume2)
    val COSTUME_NEW = intArrayOf(R.string.mascot_say_costume_new)
    val DANCE = intArrayOf(R.string.mascot_say_dance1, R.string.mascot_say_dance2)
    val PARTY_DAY = intArrayOf(R.string.mascot_say_party_day)
    val PARTY_TRY = intArrayOf(R.string.mascot_say_party_try)
    val PARTY_BLOW = intArrayOf(R.string.mascot_say_party_blow)
    val PARTY_FINGER = intArrayOf(R.string.mascot_say_party_finger)
    val PARTY_OUT = intArrayOf(R.string.mascot_say_party_out)
    val HOUSE_HELLO = intArrayOf(R.string.mascot_say_house_hello)
    val HOUSE_THANKS = intArrayOf(R.string.mascot_say_house_thanks1, R.string.mascot_say_house_thanks2)
    val HOUSE_MORE = intArrayOf(R.string.mascot_say_house_more)
    private var last = 0
    @StringRes fun pick(from: IntArray): Int { val l = from.filter { it != last }.ifEmpty { from.toList() }; return l.random().also { last = it } }
}

internal fun Mascot.say(context: Context, lines: IntArray): Boolean = say(context.getString(MascotLines.pick(lines)))

/** Une mascotte pour cet écran, avec la voix de l'appli. */
@Composable
internal fun rememberMascot(mood: Mascot.Mood = Mascot.Mood.HAPPY): Mascot = remember { Mascot().also { it.voice = MascotVoice; it.mood = mood } }

/**
 * La mascotte posée dans l'écran, au bas d'une place de [size] ; la vue déborde un peu (transparente) pour les sauts et les
 * bras levés. Elle surgit quand l'écran est là, rentre dès qu'on le quitte, suit le doigt des yeux.
 * [onTouch] : on l'a touchée ; vrai quand on la chatouille (le doigt frotte, ou tapote vite).
 */
@Composable
internal fun MascotStage(mascot: Mascot, size: Dp, modifier: Modifier = Modifier, followFinger: Boolean = true, onPress: (() -> Unit)? = null, onTouch: ((tickled: Boolean) -> Unit)? = null) {
    Box(modifier.size(size)) {
        Box(Modifier.fillMaxSize().zIndex(-1f).wrapContentSize(Alignment.BottomCenter, unbounded = true).size(size * 2f, size * 1.55f)) { MascotSurface(mascot, Modifier.fillMaxSize(), STAGE, followFinger) }
        if (onTouch != null) MascotTouch(mascot, Modifier.fillMaxSize(), onPress, onTouch)
    }
}

/** De la place au-dessus pour les sauts et les chapeaux, sur les côtés pour les costumes larges qui dansent. */
private val STAGE = MascotFrame(height = 3.64f, width = 4.69f, floor = 0.045f)

/** La vue 3D seule : pour un écran où la mascotte occupe la place qu'on lui donne. */
@Composable
internal fun MascotSurface(mascot: Mascot, modifier: Modifier, frame: MascotFrame = MascotFrame(), followFinger: Boolean = true) {
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val view = remember(mascot) { MascotGlView(context, mascot, frame) }
    view.followFinger = followFinger
    DisposableEffect(view, owner) {
        // L'écran qu'on quitte n'est plus « au premier plan » dès le début du fondu : c'est là qu'elle rentre.
        val watch = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> view.onResume()
                Lifecycle.Event.ON_RESUME -> mascot.enter()
                Lifecycle.Event.ON_PAUSE -> mascot.leave()
                Lifecycle.Event.ON_STOP -> view.onPause()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch); mascot.leave(); view.onPause() }
    }
    AndroidView(factory = { view }, modifier = modifier.onGloballyPositioned { val p = it.positionInWindow(); view.left0 = p.x; view.top0 = p.y })
}

/** Toucher la mascotte : elle s'enfonce sous le doigt ; frotter ou tapoter la fait rire. */
@Composable
internal fun MascotTouch(mascot: Mascot, modifier: Modifier, onPress: (() -> Unit)? = null, onTouch: (tickled: Boolean) -> Unit) {
    val context = LocalContext.current
    val told by rememberUpdatedState(onTouch); val pressed by rememberUpdatedState(onPress)
    val label = stringResource(R.string.mascot_name)
    Box(modifier.semantics { contentDescription = label }.pointerInput(mascot) {
        var lastTap = 0L; var quick = 0
        val rub = 14.dp.toPx()
        awaitEachGesture {
            val d = awaitFirstDown()
            val k = this.size.height * 0.95f
            mascot.poke((d.position.x - this.size.width / 2f) / k, (this.size.height * 0.45f - d.position.y) / k)
            Haptics.tap(context)
            quick = if (d.uptimeMillis - lastTap < 450L) quick + 1 else 0; lastTap = d.uptimeMillis
            var tickled = quick >= 2
            if (tickled && !mascot.undead && pressed == null) mascot.tickle(1.2f)
            // (un écran qui compte les tapes reçoit chacune d'elles ; pour lui, seul le doigt qui frotte chatouille)
            pressed?.let { tickled = false; it() } ?: told(tickled)
            var from = d.position; var way = 0f
            while (true) {
                val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break
                if (!c.pressed) break
                val step = (c.position - from).getDistance()
                if (step > rub) {
                    from = c.position; way += step; mascot.tickle(0.35f)
                    if (!tickled && way > rub * 3) { tickled = true; told(true) }
                    c.consume()
                }
            }
        }
    })
}
