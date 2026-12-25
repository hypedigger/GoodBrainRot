package com.goodbrainrot.app.audio

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.lang.ref.SoftReference
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.ln

/** Le son de l'écran guitare : les cordes enregistrées (ou fabriquées) passent dans [amp], l'ampli que règlent les boutons. */
class GuitarSound {
    private class Take(val freq: Double, val data: ShortArray, val sr: Int)

    val amp = GuitarAmp(LiveOut.nativeRate())
    private val out = LiveOut("Guitar-audio", LiveOut.nativeRate(), { amp.sounding || playing }, { b, n -> amp.render(b, n) })
    /** Un air se joue : la sortie reste ouverte, même pendant ses silences. */
    @Volatile var playing = false
        set(value) { field = value; if (value) out.wake() }
    @Volatile private var takes: List<Take> = emptyList()

    /** Charge les cordes enregistrées de [set] ; celles d'avant restent jouables jusque-là. */
    suspend fun load(context: Context, set: String) { takes = read(context, set) }

    /** Prépare [set] d'avance, sans l'utiliser. */
    suspend fun warm(context: Context, set: String) { read(context, set) }

    private suspend fun read(context: Context, set: String): List<Take> = kept[set]?.get() ?: withContext(Dispatchers.Default) {
        val t0 = System.nanoTime()
        val names = context.assets.list("instruments/$set").orEmpty().filter { it.substringBeforeLast('.').toIntOrNull() != null }
        val gate = Semaphore(3)
        val loaded = coroutineScope {
            names.map { f -> async { gate.withPermit { runCatching {
                val pcm = PcmDecoder.decode(context, "instruments/$set/$f", KEEP_S).mono()
                Take(instrumentFrequency(set, f.substringBeforeLast('.').toInt()), trimmed(pcm.data, pcm.sr), pcm.sr)
            }.getOrNull() } } }.awaitAll().filterNotNull().sortedBy { it.freq }
        }
        if (loaded.isNotEmpty()) kept[set] = SoftReference(loaded)
        Log.i("Guitar", "$set: ${loaded.size} strings in ${(System.nanoTime() - t0) / 1_000_000} ms")
        loaded
    }

    /** Pince une corde. [at] : date dans le temps de l'ampli (en échantillons), ou tout de suite ; [hold] : durée tenue, en secondes. */
    fun pluck(string: Int, freq: Double, timbre: GuitarTimbre, real: Boolean, gain: Float = 1f, at: Long = -1L, hold: Double = -1.0) {
        if (SoundEngine.muted || SoundEngine.appPaused) return
        val take = if (real) takes.minByOrNull { abs(ln(it.freq / freq)) } else null
        if (take != null) amp.pluck(string, take.data, take.sr, freq / take.freq, gain, at, hold)
        else SoundEngine.withGuitarString(freq, timbre) { amp.pluck(string, it, 44100, 1.0, gain, at, hold); out.wake() }
        out.wake()
    }

    fun silence() = amp.silence()
    fun close() { playing = false; amp.silence(); out.close() }

    /** L'attaque tout de suite : les fichiers commencent par 30 à 60 ms de silence. */
    private fun trimmed(d: ShortArray, sr: Int): ShortArray {
        var peak = 0
        for (s in d) peak = max(peak, abs(s.toInt()))
        var i = 0
        while (i < d.size && abs(d[i].toInt()) < peak * 0.1f) i++
        return d.copyOfRange(max(0, i - sr * 4 / 1000).coerceAtMost(d.size), d.size)
    }

    private companion object {
        /** Une corde ne s'entend plus guère au-delà : inutile de garder les 18 secondes de certains fichiers. */
        const val KEEP_S = 6.5f
        val kept = ConcurrentHashMap<String, SoftReference<List<Take>>>()
    }
}
