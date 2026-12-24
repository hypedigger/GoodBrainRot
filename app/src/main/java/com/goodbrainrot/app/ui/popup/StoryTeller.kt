package com.goodbrainrot.app.ui.popup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts

// ===========================================================================
// Le conteur : dit les phrases d'une page l'une après l'autre et sait à tout moment quel mot est prononcé.
// ===========================================================================

/** Les mots d'une phrase, et le moment où chacun est dit (sa longueur, plus la pause de la ponctuation). */
internal class WordClock(val text: String) {
    /** Début et fin (exclue) de chaque mot. */
    val starts: IntArray; val ends: IntArray
    private val until: FloatArray
    init {
        val a = ArrayList<Int>(); val b = ArrayList<Int>(); var i = 0
        while (i < text.length) { while (i < text.length && text[i] == ' ') i++; if (i >= text.length) break; val s = i; while (i < text.length && text[i] != ' ') i++; a.add(s); b.add(i) }
        starts = a.toIntArray(); ends = b.toIntArray(); until = FloatArray(a.size); var sum = 0f
        for (w in a.indices) { var k = 1.2f; for (c in text.substring(a[w], b[w])) k += when { c.isLetterOrDigit() -> 1f; c in ".!?…" -> if (w == a.lastIndex) 0f else 6f; c in ",:;" -> 3.5f; else -> 0f }; sum += k; until[w] = sum }
        for (w in until.indices) until[w] /= sum.coerceAtLeast(1f)
    }
    val count get() = starts.size
    /** Mot où tombe la lettre [c]. */
    fun wordAt(c: Int): Int { for (w in starts.indices) if (c < ends[w]) return w; return count - 1 }
    /** Mot dit quand la part [f] de la phrase est passée. */
    fun wordAtPart(f: Float): Int { for (w in until.indices) if (f < until[w]) return w; return count - 1 }
    /** Durée estimée (secondes) à la vitesse normale. */
    val seconds get() = 0.5f + text.length / 13.5f
}

internal class Teller {
    /** Phrase et mot en cours (-1 : rien). */
    var line by mutableIntStateOf(-1); private set
    var word by mutableIntStateOf(-1); private set
    /** Toute la page a été lue. */
    var over by mutableStateOf(false); private set
    private var clocks: List<WordClock> = emptyList(); private var said: Tts.Narration? = null
    private var t = 0f; private var wait = 0f; private var next = -1; private var silent = false
    private var hushed = false; private var clip = false; private var cut = 0f
    private var rate: (Int) -> Float = { 1f }; private var volume: (Int) -> Float = { 1f }; private var rest: (Int) -> Float = { 0.55f }

    /** Lit [lines] après [delay] secondes ; [rate], [volume] et [rest] (silence qui suit) par phrase. */
    fun read(lines: List<String>, delay: Float = 0.3f, rate: (Int) -> Float = { 1f }, volume: (Int) -> Float = { 1f }, rest: (Int) -> Float = { 0.55f }) {
        stop(); clocks = lines.map { WordClock(it) }; this.rate = rate; this.volume = volume; this.rest = rest; over = false; next = 0; wait = delay
    }
    fun stop() { if (said != null) Tts.stop(); said = null; line = -1; word = -1; next = -1; over = false }

    /** Reprend la phrase au début : la voix a été coupée en route (l'appli a quitté l'écran). */
    private fun again() { next = line; line = -1; word = -1; said = null; wait = 0.3f }

    /** À appeler à chaque image. */
    fun step(dt: Float) {
        if (next >= 0 && line < 0) {
            wait -= dt; if (wait > 0f) return
            line = next; t = 0f; word = -1; silent = false; clip = false; cut = 0f; hushed = SoundEngine.appPaused
            said = Tts.narrate(clocks[line].text, rate(line), volume(line)); if (said == null) silent = true
            return
        }
        if (line < 0) return
        if (hushed && !SoundEngine.appPaused) { again(); return }
        val c = clocks[line]; val n = said; t += dt
        val length = c.seconds / (0.92f * rate(line))
        // une voix qui n'arrive pas (moteur du téléphone absent ou en panne) : la page se lit en silence, au même rythme
        if (n != null && !silent && !n.started && t > 5f) { Tts.stop(); silent = true; t = 0f }
        val end: Boolean
        if (silent || n == null) { word = c.wordAtPart(t / length); end = t > length }
        else {
            if (!n.started && !n.done) return
            val p = n.played(); if (p >= 0f) clip = true
            // un enregistrement arrêté par quelqu'un d'autre ne dira jamais qu'il est fini
            cut = if (clip && p < 0f && !n.done && !SoundEngine.appPaused && !Tts.isSpeaking) cut + dt else 0f
            if (cut > 0.25f) { again(); return }
            word = if (p >= 0f) c.wordAtPart(p * 1.02f) else if (n.at >= 0) c.wordAt(n.at) else c.wordAtPart(t / length)
            end = n.done || t > length * 3f + 8f
        }
        if (end) { wait = rest(line); word = -1; said = null; if (line + 1 < clocks.size) next = line + 1 else { next = -1; over = true }; line = -1 }
    }
}

/** Les sons du livre : tous déjà dans l'appli. */
internal object StorySounds {
    private val scale = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.5)
    private var turn = 0
    /** [soft] : histoire du soir, tout est feutré. */
    fun play(id: Int, volume: Float, pitch: Float, soft: Boolean = false) {
        val v = volume * (if (soft) 0.35f else 0.8f)
        when (id) {
            Snd.PAPER -> Sfx.play("gz_swish", 0.40f * v, 0.72f * pitch)
            Snd.SOFT -> Sfx.play("gt_leaf", 0.32f * v, 0.8f * pitch)
            Snd.LEAF -> Sfx.play("gt_leaf_2", 0.7f * v, pitch)
            Snd.WOOD -> Sfx.play("gz_bamboo", 0.35f * v, 1.15f * pitch)
            Snd.WATER -> Sfx.play("vv_splash", 0.22f * v, 1.3f * pitch)
            Snd.BUBBLE -> SoundEngine.playBubblePop()
            Snd.CHIME -> SoundEngine.playXylo(scale[turn++ % scale.size] * 1.0, 700, 0.35f * v)
            Snd.BELL -> { SoundEngine.playXylo(1046.5, 900, 0.32f * v); SoundEngine.playXylo(1318.5, 900, 0.22f * v) }
            Snd.POP -> SoundEngine.playXylo(scale[turn++ % scale.size], 320, 0.38f * v)
        }
    }
}
