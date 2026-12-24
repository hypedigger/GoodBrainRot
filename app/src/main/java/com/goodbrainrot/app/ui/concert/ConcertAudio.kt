package com.goodbrainrot.app.ui.concert

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.PcmDecoder
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.ui.LearnInstrument
import com.goodbrainrot.app.ui.LearnSong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Le son du concert sur le téléphone : charge les seuls échantillons utiles au morceau, puis un fil écrit le mélange
 * ([ConcertBand]) dans une piste à faible latence, par petits blocs — la touche de l'enfant sonne tout de suite.
 */
class ConcertAudio(val band: ConcertBand, private val rate: Int) {
    @Volatile private var running = false
    @Volatile var paused = false
    private var thread: Thread? = null

    fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "Concert-audio").apply { isDaemon = true; start() }
    }
    fun stop() { running = false; thread = null }

    private fun loop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val fmt = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
        val floor = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(fmt).setTransferMode(AudioTrack.MODE_STREAM).setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setBufferSizeInBytes(max(floor, BLOCK * 8 * 3)).build()
        } catch (t: Throwable) { Log.e("Concert", "audio track", t); null }
        if (track == null) {
            // pas de piste : le concert avance quand même, en silence
            val b = FloatArray(BLOCK * 2)
            while (running) { if (!idle()) band.render(b, BLOCK); Thread.sleep(BLOCK * 1000L / rate) }
            return
        }
        val b = FloatArray(BLOCK * 2)
        var gain = 0f
        try {
            track.play()
            while (running) {
                if (idle()) {
                    if (gain > 0f) { ramp(b, gain, 0f); band.render(b, BLOCK); ramp(b, gain, 0f); track.write(b, 0, b.size, AudioTrack.WRITE_BLOCKING); gain = 0f; track.pause() }
                    Thread.sleep(20); continue
                }
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
                band.render(b, BLOCK)
                val to = if (SoundEngine.muted) 0f else 1f
                if (gain != 1f || to != 1f) ramp(b, gain, to)
                gain = to
                if (track.write(b, 0, b.size, AudioTrack.WRITE_BLOCKING) < 0) break
            }
            // sortie en douceur : quelques blocs qui s'éteignent
            for (k in 0 until 12) { band.render(b, BLOCK); ramp(b, gain * (1f - k / 12f), gain * (1f - (k + 1) / 12f)); track.write(b, 0, b.size, AudioTrack.WRITE_BLOCKING) }
            track.stop()
        } catch (t: Throwable) { Log.e("Concert", "audio loop", t) } finally { track.release() }
    }
    private fun idle() = paused || SoundEngine.appPaused
    private fun ramp(b: FloatArray, from: Float, to: Float) { for (i in 0 until BLOCK) { val g = from + (to - from) * i / BLOCK; b[i * 2] *= g; b[i * 2 + 1] *= g } }

    companion object {
        private const val BLOCK = 192
        /** Durée gardée de chaque son : au-delà, une corde pincée ne s'entend plus sous la musique. */
        private const val NOTE_S = 3.6f; private const val DRUM_S = 2.2f
        /** Sons déjà décodés, tant que la mémoire le permet : rejouer ou changer de morceau ne fait plus attendre. */
        private val kept = java.util.concurrent.ConcurrentHashMap<String, java.lang.ref.SoftReference<Pcm>>()

        /** Prépare d'avance les sons de ces morceaux, l'un après l'autre : pendant le choix de l'affiche, ou la fin d'une leçon. */
        suspend fun warm(ctx: Context, songs: List<Pair<LearnInstrument, LearnSong>>) = withContext(Dispatchers.Default) {
            for (f in ConcertBand.DRUM_FILES.values) { ensureActive(); runCatching { pcm(ctx, f, DRUM_S) } }
            for ((i, s) in songs) { ensureActive(); sounds(ctx, i, ConcertScore(s)) }
        }

        /** Charge les sons du morceau (hors du fil principal, plusieurs à la fois). */
        suspend fun load(ctx: Context, inst: LearnInstrument, song: LearnSong): ConcertAudio = withContext(Dispatchers.Default) {
            val t0 = System.nanoTime()
            val score = ConcertScore(song)
            val rate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC).coerceIn(22050, 48000)
            val sounds = sounds(ctx, inst, score)
            Log.i("Concert", "${song.id}: sounds in ${(System.nanoTime() - t0) / 1_000_000} ms (${kept.size} files kept) at $rate Hz")
            later.launch { runCatching { sounds.applause = once("applause") { PcmDecoder.decode(ctx, R.raw.sfx_vv_applause) } } }
            ConcertAudio(ConcertBand(score, sounds, rate, inst == LearnInstrument.XYLOPHONE), rate)
        }

        private suspend fun sounds(ctx: Context, inst: LearnInstrument, score: ConcertScore): ConcertSounds {
            val xylo = inst == LearnInstrument.XYLOPHONE
            // le nom du fichier est sa note (sauf la corde aiguë du nylon, un demi-ton plus haut qu'écrit : voir SampleInstrument)
            fun files(f: String): Map<Int, String> = (ctx.assets.list("instruments/$f") ?: emptyArray()).mapNotNull { n ->
                n.substringBeforeLast('.').toIntOrNull()?.let { (if (f == "nylon" && it == 74) 75 else it) to "instruments/$f/$n" } }.toMap()
            fun part(p: Part) = score.events.filter { it.part == p }.map { it.note }
            return coroutineScope {
                suspend fun set(f: String, wanted: Collection<Int>): Map<Int, Pcm> {
                    val have = files(f)
                    return ConcertBand.needed(have.keys.toList(), wanted).map { k -> async { k to pcm(ctx, have.getValue(k), NOTE_S) } }.awaitAll().toMap()
                }
                val notes = score.notes.toSet()
                // la main de l'enfant : toutes les touches utiles, plus la doublure à l'octave
                val double = async { set("piano", if (xylo) notes else notes + notes.map { it + 12 }) }
                val melody = if (xylo) async { set("xylophone", notes.map { it + 12 }) } else double
                val bass = async { set("bass", part(Part.BASS)) }
                // (l'attente fait sonner des notes d'accord entre sol2 et sol#4)
                val guitar = async { set("nylon", part(Part.GUITAR) + (43..68 step 3)) }
                val drums = ConcertBand.DRUM_FILES.map { (d, f) -> async { d to pcm(ctx, f, DRUM_S) } }
                ConcertSounds(melody.await(), double.await(), bass.await(), guitar.await(), drums.awaitAll().toMap(), null)
            }
        }
        private val later = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val locks = java.util.concurrent.ConcurrentHashMap<String, Any>()
        /** Jamais deux fois le même décodage, même si la préparation et le concert le demandent ensemble. */
        private fun once(key: String, decode: () -> PcmDecoder.Pcm): Pcm = kept[key]?.get() ?: synchronized(locks.getOrPut(key) { Any() }) {
            kept[key]?.get() ?: decode().mono().let { Pcm(it.data, it.sr) }.also { kept[key] = java.lang.ref.SoftReference(it) }
        }
        private fun pcm(ctx: Context, asset: String, max: Float): Pcm = once(asset) { PcmDecoder.decode(ctx, asset, max) }
    }
}
