package com.goodbrainrot.app.audio

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/**
 * Décode un fichier audio de l'appli en PCM 16 bits entrelacé, d'un bloc : [VorbisDecoder] pour l'Ogg Vorbis, MediaCodec pour le reste.
 * Partagé par la musique des jeux ([GameMusic]), la guitare, le bateau et le perroquet.
 */
internal object PcmDecoder {
    class Pcm(val data: ShortArray, val sr: Int, val ch: Int) {
        /** Version mono (moyenne des canaux) ; renvoie this si déjà mono. */
        fun mono(): Pcm {
            if (ch <= 1) return this
            val n = data.size / ch
            val out = ShortArray(n)
            for (i in 0 until n) {
                var s = 0
                for (c in 0 until ch) s += data[i * ch + c]
                out[i] = (s / ch).toShort()
            }
            return Pcm(out, sr, 1)
        }
    }

    fun decode(ctx: Context, resId: Int): Pcm = decode(ctx.resources.openRawResourceFd(resId))
    /** Un fichier de assets/. */
    fun decodeAsset(ctx: Context, path: String): Pcm = decode(ctx.assets.openFd(path))

    /** Un fichier des assets, dont on ne garde que les [maxSeconds] premières secondes. */
    fun decode(ctx: Context, asset: String, maxSeconds: Float): Pcm = decode(ctx.assets.openFd(asset), maxSeconds)

    /** Nos .ogg passent par le décodeur maison : MediaCodec met plusieurs millisecondes par paquet, la guitare attendait dix secondes. */
    private fun decode(afd: AssetFileDescriptor, maxSeconds: Float = Float.MAX_VALUE): Pcm {
        val file = try { afd.createInputStream().use { it.readBytes() } } finally { afd.close() }
        return try { VorbisDecoder.decode(file, maxSeconds) } catch (e: Exception) { system(file, maxSeconds) }
    }

    /** Tout autre format, par les services du téléphone. */
    private fun system(file: ByteArray, maxSeconds: Float): Pcm {
        val ex = MediaExtractor()
        ex.setDataSource(object : MediaDataSource() {
            override fun getSize() = file.size.toLong()
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                if (position >= file.size) return -1
                val n = min(size, file.size - position.toInt()); System.arraycopy(file, position.toInt(), buffer, offset, n); return n
            }
            override fun close() {}
        })
        var trackIdx = -1
        var fmt: MediaFormat? = null
        for (i in 0 until ex.trackCount) {
            val f = ex.getTrackFormat(i)
            if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { trackIdx = i; fmt = f; break }
        }
        ex.selectTrack(trackIdx)
        val mime = fmt!!.getString(MediaFormat.KEY_MIME)!!
        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(fmt, null, null, 0)
        codec.start()
        val out = ByteArrayOutputStream()
        val info = MediaCodec.BufferInfo()
        var sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var inEos = false; var outEos = false
        while (!outEos) {
            // toutes les cases libres d'un coup : un paquet Vorbis est minuscule, attendre la sortie après chacun coûtait des secondes
            while (!inEos) {
                val inIdx = codec.dequeueInputBuffer(0)
                if (inIdx < 0) break
                val ib = codec.getInputBuffer(inIdx)!!
                val sz = ex.readSampleData(ib, 0)
                if (sz < 0) {
                    codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inEos = true
                } else {
                    codec.queueInputBuffer(inIdx, 0, sz, ex.sampleTime, 0)
                    ex.advance()
                }
            }
            val outIdx = codec.dequeueOutputBuffer(info, 10000)
            if (outIdx >= 0) {
                if (info.size > 0) {
                    val ob = codec.getOutputBuffer(outIdx)!!
                    ob.position(info.offset)
                    ob.limit(info.offset + info.size)
                    val chunk = ByteArray(info.size)
                    ob.get(chunk)
                    out.write(chunk)
                }
                codec.releaseOutputBuffer(outIdx, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outEos = true
                if (out.size() / 2f / max(1, ch) / sr >= maxSeconds) outEos = true
            } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val of = codec.outputFormat
                sr = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            }
        }
        codec.stop(); codec.release(); ex.release()
        val bytes = out.toByteArray()
        val shorts = ShortArray(bytes.size / 2)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
        return Pcm(shorts, sr, if (ch < 1) 1 else ch)
    }
}
