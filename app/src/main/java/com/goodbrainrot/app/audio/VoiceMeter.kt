package com.goodbrainrot.app.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import java.nio.ByteOrder
import java.util.concurrent.Executors

/**
 * Ce que fait la voix de l'appli À L'INSTANT où on l'entend, pour les lèvres de la mascotte.
 *
 *  - un enregistrement : le même fichier est décodé à côté (bien plus vite qu'il ne se joue), et suivi à la position réelle
 *    du lecteur ;
 *  - la voix du téléphone : Android donne le son au fur et à mesure qu'il le fabrique ; à défaut, le début de chaque mot.
 *
 * Rien n'est enregistré ni gardé : seulement une force et une couleur toutes les 12 ms.
 */
internal object VoiceMeter {
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "voice-meter").apply { priority = Thread.NORM_PRIORITY; isDaemon = true } }

    // ---- la phrase en cours (une seule voix à la fois dans l'appli)
    @Volatile private var turn = 0
    @Volatile private var shape: VoiceShape? = null
    @Volatile private var player: MediaPlayer? = null
    @Volatile private var startNs = 0L                      // 0 : pas encore audible
    @Volatile private var speaking = false
    @Volatile private var wordNs = 0L; @Volatile private var wordMs = 0f
    private var syncNs = 0L

    // ------------------------------------------------------------------ enregistrements
    /** Un enregistrement va être joué par [mp] : on commence à le mesurer. */
    fun prepare(context: Context, asset: String, mp: MediaPlayer) {
        val t = ++turn
        speaking = false; startNs = 0L; wordNs = 0L; shape = null; player = mp
        val app = context.applicationContext
        worker.execute { if (t == turn) try { decode(app, asset, t) } catch (_: Exception) { } }
    }

    fun started(mp: MediaPlayer) { if (player === mp) { startNs = System.nanoTime(); syncNs = 0L; speaking = true } }
    fun finished(mp: MediaPlayer) { if (player === mp) { speaking = false; player = null; shape = null; turn++ } }

    private fun decode(context: Context, asset: String, t: Int) {
        val ex = MediaExtractor(); var codec: MediaCodec? = null
        try {
            context.assets.openFd(asset).use { ex.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return
            val format = ex.getTrackFormat(track); ex.selectTrack(track)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0); codec.start()
            var s: VoiceShape? = null
            val info = MediaCodec.BufferInfo(); var fed = false
            while (t == turn) {
                if (!fed) {
                    val i = codec.dequeueInputBuffer(2_000)
                    if (i >= 0) {
                        val n = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                        if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true }
                        else { codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 2_000)
                if (o < 0) continue
                if (info.size > 0) {
                    val f = codec.outputFormat
                    val m = s ?: VoiceShape(f.getInteger(MediaFormat.KEY_SAMPLE_RATE), f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)).also { s = it; if (t == turn) shape = it }
                    val b = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                    b.position(info.offset); b.limit(info.offset + info.size)
                    val pcm = b.asShortBuffer(); while (pcm.hasRemaining()) m.add(pcm.get() / 32768f)
                }
                codec.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        } finally {
            try { codec?.stop() } catch (_: Exception) { }
            codec?.release(); ex.release()
        }
    }

    // ------------------------------------------------------------------ voix du téléphone
    private var bits = AudioFormat.ENCODING_PCM_16BIT

    fun synthBegins(rate: Int, encoding: Int, channels: Int) {
        turn++; player = null; bits = encoding; wordNs = 0L
        shape = if (rate > 0) VoiceShape(rate, max1(channels)) else null
    }
    fun synthAudio(a: ByteArray) {
        val s = shape ?: return
        when (bits) {
            AudioFormat.ENCODING_PCM_16BIT -> { var i = 0; while (i + 1 < a.size) { s.add(((a[i].toInt() and 255) or (a[i + 1].toInt() shl 8)) / 32768f); i += 2 } }
            AudioFormat.ENCODING_PCM_8BIT -> for (b in a) s.add(((b.toInt() and 255) - 128) / 128f)
            AudioFormat.ENCODING_PCM_FLOAT -> { val f = java.nio.ByteBuffer.wrap(a).order(ByteOrder.nativeOrder()).asFloatBuffer(); while (f.hasRemaining()) s.add(f.get()) }
        }
    }
    fun synthStarted() { if (player == null) { startNs = System.nanoTime(); speaking = true } }
    /** Un mot commence (moteurs qui ne donnent pas leur son) : une ouverture par syllabe, à peu près. */
    fun synthWord(letters: Int) { if (player == null) { wordNs = System.nanoTime(); wordMs = 90f + 62f * letters } }
    fun synthDone() { if (player == null) { speaking = false; shape = null } }

    private fun max1(x: Int) = if (x < 1) 1 else x

    // ------------------------------------------------------------------ lecture (fil de rendu)
    @Volatile var open = 0f; private set
    @Volatile var wide = 0f; private set

    /** Met à jour [open] et [wide] ; faux quand on n'entend personne. */
    fun read(): Boolean {
        if (!speaking || startNs == 0L) { open = 0f; wide = 0f; return false }
        val now = System.nanoTime()
        // la position vraie du lecteur, reprise dix fois par seconde ; entre-temps, l'horloge
        val mp = player
        if (mp != null && now - syncNs > 100_000_000L) {
            syncNs = now
            try { mp.timestamp?.let { if (it.mediaClockRate > 0f && it.anchorSystemNanoTime > 0L) {
                val at = it.anchorSystemNanoTime - it.anchorMediaTimeUs * 1000L
                if (kotlin.math.abs(at - startNs) < 600_000_000L) startNs = at
            } } } catch (_: Exception) { }
        }
        // (la bouche se prépare un peu avant le son, comme une vraie)
        val ms = (now - startNs) / 1e6f + LEAD_MS
        val s = shape
        if (s != null && s.count > 0) { open = s.openAt(ms); wide = s.wideAt(ms); return true }
        if (wordNs != 0L) {
            val w = (now - wordNs) / 1e6f
            open = if (w < wordMs) 0.25f + 0.55f * kotlin.math.abs(kotlin.math.sin(w / 150f * Math.PI.toFloat())) else 0f
            wide = kotlin.math.sin(w / 210f)
            return true
        }
        // une voix sans aucune mesure : la bouche bouge quand même, doucement
        open = 0.12f + 0.40f * kotlin.math.abs(kotlin.math.sin(ms / 170f)) * (0.6f + 0.4f * kotlin.math.sin(ms / 390f)); wide = 0.6f * kotlin.math.sin(ms / 260f)
        return true
    }
    private const val LEAD_MS = 35f
}
