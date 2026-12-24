package com.goodbrainrot.app.ui.concert

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import com.goodbrainrot.app.audio.PcmDecoder
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.VorbisDecoder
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
    private var rest: kotlinx.coroutines.Job? = null

    fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "Concert-audio").apply { isDaemon = true; start() }
    }
    fun stop() { running = false; thread = null; rest?.cancel() }

    private fun loop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val fmt = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
        val floor = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(fmt).setTransferMode(AudioTrack.MODE_STREAM).setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setBufferSizeInBytes(max(floor, BLOCK * 8 * 3) * 3).build()
        } catch (t: Throwable) { Log.e("Concert", "audio track", t); null }
        if (track == null) {
            // pas de piste : le concert avance quand même, en silence
            val b = FloatArray(BLOCK * 2)
            while (running) { if (!idle()) band.render(b, BLOCK); Thread.sleep(BLOCK * 1000L / rate) }
            return
        }
        val b = FloatArray(BLOCK * 2)
        var gain = 0f; var busy = 0L; var blocks = 0; var worst = 0L; var holes = 0; val when0 = StringBuilder()
        try {
            // l'attente la plus courte possible ; elle ne s'allonge que si le téléphone n'arrive pas à suivre
            var ahead = track.setBufferSizeInFrames(max(floor / 8, BLOCK * 3)); val burst = max(BLOCK, floor / 16)
            track.play()
            while (running) {
                if (idle()) {
                    if (gain > 0f) { ramp(b, gain, 0f); band.render(b, BLOCK); ramp(b, gain, 0f); track.write(b, 0, b.size, AudioTrack.WRITE_BLOCKING); gain = 0f; track.pause() }
                    Thread.sleep(20); continue
                }
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
                val t0 = System.nanoTime(); band.render(b, BLOCK); val spent = System.nanoTime() - t0; busy += spent; blocks++; worst = max(worst, spent)
                val to = if (SoundEngine.muted) 0f else 1f
                if (gain != 1f || to != 1f) ramp(b, gain, to)
                gain = to
                if (track.write(b, 0, b.size, AudioTrack.WRITE_BLOCKING) < 0) break
                val h = track.underrunCount
                if (h > holes) { holes = h; when0.append(" ").append(blocks * BLOCK / rate).append("s"); ahead = track.setBufferSizeInFrames(max(ahead, BLOCK * 3) + burst) }
            }
            // sortie en douceur : quelques blocs qui s'éteignent
            for (k in 0 until 12) { band.render(b, BLOCK); ramp(b, gain * (1f - k / 12f), gain * (1f - (k + 1) / 12f)); track.write(b, 0, b.size, AudioTrack.WRITE_BLOCKING) }
            Log.i("Concert", "played ${blocks * BLOCK / rate} s, mixing takes ${busy * rate / 10_000_000 / max(1, blocks) / BLOCK} % of the time (worst block ${worst / 1000} us), ${track.underrunCount} underruns$when0, $ahead frames ahead")
            track.stop()
        } catch (t: Throwable) { Log.e("Concert", "audio loop", t) } finally { track.release() }
    }
    private fun idle() = paused || SoundEngine.appPaused
    private fun ramp(b: FloatArray, from: Float, to: Float) { for (i in 0 until BLOCK) { val g = from + (to - from) * i / BLOCK; b[i * 2] *= g; b[i * 2 + 1] *= g } }

    companion object {
        private const val BLOCK = 192
        /** Sons déjà décodés, tant que la mémoire le permet : rejouer ou changer de morceau ne fait plus attendre. */
        private val kept = java.util.concurrent.ConcurrentHashMap<String, java.lang.ref.SoftReference<Pcm>>()
        private const val ROOT = "concert"

        /** Prépare d'avance les sons de ces morceaux, l'un après l'autre : pendant le choix de l'affiche, ou la fin d'une leçon. */
        suspend fun warm(ctx: Context, songs: List<Pair<LearnInstrument, LearnSong>>) = withContext(few) {
            for ((i, s) in songs) { ensureActive(); decode(ctx, takes(ctx, ConcertScore(s, i == LearnInstrument.XYLOPHONE), OPENING)) }
        }

        /**
         * Charge les sons du morceau, hors du fil principal : d'abord ceux de l'introduction et des premières notes, le
         * rideau n'attend qu'eux. Les autres rejoignent l'orchestre dans l'ordre où le morceau en a besoin.
         */
        suspend fun load(ctx: Context, inst: LearnInstrument, song: LearnSong): ConcertAudio = withContext(Dispatchers.Default) {
            val t0 = System.nanoTime(); fun ms() = (System.nanoTime() - t0) / 1_000_000
            val score = ConcertScore(song, inst == LearnInstrument.XYLOPHONE)
            val rate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC).coerceIn(22050, 48000)
            val all = takes(ctx, score); val names = takes(ctx, score, OPENING).map { it.path }.toSet(); val (head, tail) = all.partition { it.path in names }
            val got = ArrayList(decode(ctx, head))
            val sounds = ConcertSounds.of(got, null, all)
            Log.i("Concert", "${song.id}: ready in ${ms()} ms, ${head.size} of ${all.size} sounds, $rate Hz")
            ConcertAudio(ConcertBand(score, sounds, rate), rate).also { audio ->
                audio.rest = later.launch(few) {
                    try {
                        for (part in tail.chunked(12)) { got += decode(ctx, part); sounds.fill(got) }
                        sounds.applause = pcm(ctx, "$ROOT/drums/applause_1_1.ogg")
                        Log.i("Concert", "${song.id}: every sound in ${ms()} ms, ${got.sumOf { it.second.pcm.data.size.toLong() * 2 } / 1_000_000} MB")
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (t: Throwable) { Log.e("Concert", "other sounds", t) }
                }
            }
        }

        /** Les premières notes de l'enfant dont les sons sont prêts au lever de rideau. */
        private const val OPENING = 6
        private val Take.path get() = "$ROOT/$folder/$name"
        /** Les enregistrements utiles au morceau ; sur un téléphone à court de mémoire, une seule prise de chaque son. */
        private fun takes(ctx: Context, score: ConcertScore, notes: Int = score.notes.size): List<Take> {
            val small = (ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).let { it.isLowRamDevice || it.memoryClass < 192 }
            return ConcertBand.takes(score, if (small) 1 else 9, notes) { (ctx.assets.list("$ROOT/$it") ?: emptyArray()).toList() }
        }
        private suspend fun decode(ctx: Context, takes: List<Take>): List<Pair<Take, Zone>> = coroutineScope {
            takes.map { t -> async { t to Zone(t.note, t.layer, t.turn, pcm(ctx, t.path)) } }.awaitAll()
        }
        /** Ce qui n'est pas pressé ne prend que deux fils : l'image et le son passent d'abord. */
        private val few = Dispatchers.Default.limitedParallelism(2)
        private val later = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val locks = java.util.concurrent.ConcurrentHashMap<String, Any>()
        private fun read(ctx: Context, asset: String): PcmDecoder.Pcm = try { VorbisDecoder.decode(ctx.assets.open(asset).use { it.readBytes() }) }
            catch (e: VorbisDecoder.Unsupported) { Log.w("Concert", "$asset: ${e.message}"); PcmDecoder.decodeAsset(ctx, asset) }
        /** Jamais deux fois le même décodage, même si la préparation et le concert le demandent ensemble. */
        private fun pcm(ctx: Context, asset: String): Pcm = kept[asset]?.get() ?: synchronized(locks.getOrPut(asset) { Any() }) {
            kept[asset]?.get() ?: read(ctx, asset).let { Pcm(it.data, it.sr, it.ch) }.also { kept[asset] = java.lang.ref.SoftReference(it) }
        }
    }
}
