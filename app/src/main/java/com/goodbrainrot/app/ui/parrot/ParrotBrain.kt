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
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.FunPlayer
import com.goodbrainrot.app.audio.MicEar
import com.goodbrainrot.app.audio.PcmDecoder
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.audio.VoiceFx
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
 * Ce qui se passe dans la tête du perroquet : il écoute, puis répète avec la voix de l'enfant, sans la changer. La dernière phrase
 * reste en mémoire vive tant que l'écran est là (pour la redire), puis elle est effacée. Aucun fichier, aucun envoi.
 */
internal class ParrotBrain(context: Context) {
    private class Phrase(val x: FloatArray, val rate: Int, val mine: Boolean)

    private val app = context.applicationContext
    init { MascotMeshes.store = File(app.cacheDir, "mascot_${BuildConfig.VERSION_NAME}_3") }
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "parrot-fx").apply { isDaemon = true } }
    @Volatile private var turn = 0
    @Volatile private var busyUntil = 0L
    private var phrase: Phrase? = null
    private var line: VoiceFx.Line? = null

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
    fun noise(ms: Long) { busyUntil = max(busyUntil, SystemClock.uptimeMillis() + ms); ear.deaf = true }

    fun again() { phrase?.let { speak(it) } }

    /** Une phrase toute prête de l'appli. */
    fun sample(lines: IntArray = SAMPLES) {
        if (Settings.babyMode.value && !Settings.mascotTalksToBaby.value) return
        say(app.getString(MascotLines.pick(lines)))
    }
    private fun say(text: String) { val f = Tts.softClip(text); if (f != null) asset(f) else Tts.speak(text) }

    /** Le cri de [a] (ou son nom), pour l'imiter. */
    fun animal(a: Animal, cry: Boolean) { if (cry) asset("sounds/${a.key}.ogg") else say(app.getString(a.nameRes)) }

    private fun asset(path: String) {
        val t = ++turn; FunPlayer.stop(); noise(2_500)
        worker.execute {
            val p = try {
                val pcm = PcmDecoder.decodeAsset(app, path).mono(); val n = min(pcm.data.size, pcm.sr * 4)
                Phrase(FloatArray(n) { pcm.data[it] / 32768f }, pcm.sr, false)
            } catch (e: Exception) { Log.w("Parrot", path, e); null }
            main.post { if (t == turn && !closed) { if (p != null) speak(p) else busyUntil = 0L } }
        }
    }

    private fun speak(p: Phrase) {
        val t = ++turn
        FunPlayer.stop(); Tts.stop(); AnimalSoundPlayer.stop(); noise(4_000)
        if (p !== phrase) { if (phrase?.mine == true) phrase?.x?.fill(0f); line = null }
        phrase = p; canRepeat = true
        val kept = line
        worker.execute {
            val l = kept ?: try { VoiceFx.speak(p.x, p.rate, p.mine) } catch (e: Exception) { Log.w("Parrot", "voice", e); null }
            main.post {
                if (t == turn && !closed) {
                    if (l != null) { line = l; FunPlayer.play(l); if (p.mine) repeated++ }
                    busyUntil = SystemClock.uptimeMillis() + 250
                }
            }
        }
    }

    fun hush() { turn++; FunPlayer.stop(); busyUntil = 0L }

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
