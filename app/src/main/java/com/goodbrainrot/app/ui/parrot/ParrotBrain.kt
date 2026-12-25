package com.goodbrainrot.app.ui.parrot

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.goodbrainrot.app.BuildConfig
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.FunPlayer
import com.goodbrainrot.app.audio.MicEar
import com.goodbrainrot.app.audio.PcmDecoder
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.audio.VoiceFx
import com.goodbrainrot.app.audio.VoiceMask
import com.goodbrainrot.app.data.Animal
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.mascot.MascotLines
import com.goodbrainrot.app.ui.mascot.MascotMeshes
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/**
 * Ce qui se passe dans la tête du perroquet : il écoute, puis répète avec la voix de l'enfant : la sienne, ou un déguisement choisi. La dernière phrase
 * reste en mémoire vive tant que l'écran est là (pour la redire), puis elle est effacée. Aucun fichier, aucun envoi.
 */
internal class ParrotBrain(context: Context) {
    /** [model] : un cri ou un nom à imiter ; il se dit toujours sans déguisement. */
    private class Phrase(val x: FloatArray, val rate: Int, val mine: Boolean, val model: Boolean = false)

    private val app = context.applicationContext
    init { MascotMeshes.store = File(app.cacheDir, "mascot_${BuildConfig.VERSION_NAME}_3") }
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "parrot-fx").apply { isDaemon = true } }
    @Volatile private var turn = 0
    @Volatile private var busyUntil = 0L
    private var phrase: Phrase? = null
    private var line: VoiceFx.Line? = null
    private var lineMask = VoiceMask.PLAIN
    /** La voix du perroquet ; chaque visite commence par celle de l'enfant. */
    var mask by mutableStateOf(VoiceMask.PLAIN); private set

    val stage = ParrotStage()
    val ear = MicEar { x, rate -> main.post { if (!closed) speak(Phrase(x, rate, true)) else x.fill(0f) } }
    private var closed = false

    /** Il y a quelque chose à redire. */
    var canRepeat by mutableStateOf(false); private set
    /** Combien de phrases de l'enfant il a répétées. */
    var repeated by mutableStateOf(0); private set
    /** La dernière chose dite venait de l'enfant (et non de l'appli). */
    val lastWasChild: Boolean get() = phrase?.mine == true

    /** Il parle, ou prépare sa phrase, ou l'appli fait du bruit : il ne doit pas s'écouter lui-même. */
    val busy: Boolean get() = SystemClock.uptimeMillis() < busyUntil || FunPlayer.playing || Tts.isSpeaking || AnimalSoundPlayer.isPlaying
    @Volatile private var thinking = false
    /** C'est à elle : elle prépare sa phrase, ou quelque chose se dit. Le reste du temps, la parole est à l'enfant. */
    val herTurn: Boolean get() = thinking || FunPlayer.playing || Tts.isSpeaking || AnimalSoundPlayer.isPlaying
    /** « À toi ! », dit à voix haute pour qui ne lit pas ; seulement si nos voix l'ont, jamais celle du téléphone. */
    fun invite() {
        val text = app.getString(R.string.parrot_say_turn)
        if (busy || !Tts.recorded(text) || Settings.babyMode.value && !Settings.mascotTalksToBaby.value) return
        noise(400); Tts.speak(text, Tts.Voice.SOFT)
    }
    fun noise(ms: Long) { busyUntil = max(busyUntil, SystemClock.uptimeMillis() + ms); ear.deaf = true }

    fun again() { phrase?.let { speak(it) } }

    /** La voix suivante, aussitôt entendue : sur la dernière phrase, sinon sur une phrase de l'appli. */
    fun nextMask() {
        mask = mask.next()
        val p = phrase; if (p != null && !p.model) speak(p) else sample()
    }

    /** Une phrase toute prête de l'appli. */
    fun sample(lines: IntArray = SAMPLES) {
        if (Settings.babyMode.value && !Settings.mascotTalksToBaby.value) return
        say(app.getString(MascotLines.pick(lines)))
    }
    private fun say(text: String, model: Boolean = false) { val f = Tts.softClip(text); if (f != null) asset(f, model) else Tts.speak(text) }

    /** Le cri de [a] (ou son nom), pour l'imiter. */
    fun animal(a: Animal, cry: Boolean) { if (cry) asset("sounds/${a.key}.ogg", true) else say(app.getString(a.nameRes), true) }

    private fun asset(path: String, model: Boolean) {
        val t = ++turn; FunPlayer.stop(); noise(2_500); thinking = true
        worker.execute {
            val p = try {
                val pcm = PcmDecoder.decodeAsset(app, path).mono(); val n = min(pcm.data.size, pcm.sr * 4)
                Phrase(FloatArray(n) { pcm.data[it] / 32768f }, pcm.sr, false, model)
            } catch (e: Exception) { Log.w("Parrot", path, e); null }
            main.post { if (t == turn && !closed) { if (p != null) speak(p) else { busyUntil = 0L; thinking = false } } }
        }
    }

    private fun speak(p: Phrase) {
        val t = ++turn
        FunPlayer.stop(); Tts.stop(); AnimalSoundPlayer.stop(); noise(4_000); thinking = true
        if (p !== phrase) { if (phrase?.mine == true) phrase?.x?.fill(0f); line = null }
        phrase = p; canRepeat = true
        val m = if (p.model) VoiceMask.PLAIN else mask
        val kept = line?.takeIf { lineMask == m }
        worker.execute {
            val l = kept ?: try { VoiceFx.speak(p.x, p.rate, p.mine, m) } catch (e: Exception) { Log.w("Parrot", "voice", e); null }
            main.post {
                if (t == turn && !closed) {
                    if (l != null) { line = l; lineMask = m; FunPlayer.play(l); if (p.mine) repeated++ }
                    busyUntil = SystemClock.uptimeMillis() + 250; thinking = false
                }
            }
        }
    }

    fun hush() { turn++; FunPlayer.stop(); busyUntil = 0L; thinking = false }

    /** On quitte l'écran : tout ce qui a été entendu est effacé. */
    fun close() {
        closed = true; hush(); ear.stop(); main.removeCallbacksAndMessages(null)
        val p = phrase; val l = line; phrase = null; line = null
        worker.execute { p?.x?.fill(0f); l?.pcm?.fill(0f) }
        worker.shutdown()
    }

    companion object {
        /** Des phrases que l'appli sait déjà dire, dans les cinq langues. */
        private val SAMPLES = MascotLines.HELLO + MascotLines.TOUCH + MascotLines.DANCE
        val FACES = listOf(Mascot.Act.TONGUE, Mascot.Act.PUFF, Mascot.Act.WINK)
    }
}
