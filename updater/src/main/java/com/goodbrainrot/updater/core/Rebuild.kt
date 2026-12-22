package com.goodbrainrot.updater.core

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

/** Un intervalle d'octets [start, end[ de l'APK à télécharger. */
data class ByteSpan(val start: Long, val end: Long) { val length get() = end - start }

/** Réponse à une demande d'intervalle : le flux commence à l'octet [start] de l'APK (0 si le serveur ignore Range). */
class RangeReply(val stream: InputStream, val start: Long)

fun interface RangeSource {
    /** Ouvre [span] ; un serveur sans Range peut renvoyer tout le fichier (start = 0). */
    @Throws(IOException::class) fun open(span: ByteSpan): RangeReply
}

/** L'utilisateur a mis en pause. */
class Paused : Exception()

/**
 * Reconstruit un APK à l'octet près dans [target], à partir de l'appli installée et des morceaux téléchargés.
 *
 * Les morceaux téléchargés sont écrits directement à leur place définitive. Il n'y a pas de journal : à la reprise
 * (coupure, appli tuée), l'empreinte de chaque morceau déjà présent dans [target] dit s'il est bon.
 */
class Rebuild(private val map: ApkMap, private val local: LocalApk?, private val target: File) {
    private val ready = BooleanArray(map.segments.size)      // déjà à sa place dans target

    init {
        if (target.exists()) RandomAccessFile(target, "r").use { raf ->
            val buf = ByteArray(map.cut)
            val md = MessageDigest.getInstance("SHA-256")
            val size = raf.length()
            map.segments.forEachIndexed { i, s ->
                if (s.hash != null && s.end <= size && source(s) == null) {
                    raf.seek(s.offset)
                    raf.readFully(buf, 0, s.length)
                    md.update(buf, 0, s.length)
                    ready[i] = shortHash(md) == s.hash
                }
            }
        }
    }

    private fun source(s: Segment): Long? = s.hash?.let { local?.find(it) }

    /** Ce qu'il reste à télécharger ; deux morceaux proches sont pris d'un coup (moins cher qu'une requête de plus). */
    fun missing(): List<ByteSpan> {
        val out = ArrayList<ByteSpan>()
        map.segments.forEachIndexed { i, s ->
            if (s.hash == null || ready[i] || source(s) != null) return@forEachIndexed
            val last = out.lastOrNull()
            if (last != null && s.offset - last.end <= MERGE_GAP) out[out.size - 1] = ByteSpan(last.start, s.end)
            else out += ByteSpan(s.offset, s.end)
        }
        return out
    }

    fun missingBytes(): Long = missing().sumOf { it.length }

    /**
     * Télécharge tout ce qui manque. [progress] reçoit le nombre d'octets de chaque lecture. Une IOException laisse
     * l'état utilisable : il suffit de rappeler download().
     */
    fun download(source: RangeSource, paused: () -> Boolean = { false }, progress: (Int) -> Unit = {}) {
        target.parentFile?.mkdirs()
        RandomAccessFile(target, "rw").use { raf ->
            if (raf.length() != map.size) raf.setLength(map.size)
            while (true) {
                val span = missing().firstOrNull() ?: return
                val reply = source.open(span)
                reply.stream.use { receive(it, if (reply.start == 0L) ByteSpan(0, map.size) else span, reply.start, raf, paused, progress) }
            }
        }
    }

    private fun receive(input: InputStream, span: ByteSpan, start: Long, raf: RandomAccessFile, paused: () -> Boolean, progress: (Int) -> Unit) {
        if (start != span.start) throw ContentMismatch("the server sent another range")
        val buf = ByteArray(64 * 1024)
        val md = MessageDigest.getInstance("SHA-256")
        var i = map.segments.indexOfFirst { it.offset == span.start }
        val end = minOf(span.end, missing().last().end)       // fichier entier reçu : inutile de lire après le dernier manque
        while (i < map.segments.size && map.segments[i].offset < end) {
            val s = map.segments[i]
            raf.seek(s.offset)
            var left = s.length
            while (left > 0) {
                if (paused()) throw Paused()
                val n = input.read(buf, 0, minOf(left, buf.size))
                if (n < 0) throw IOException("connection closed early")
                raf.write(buf, 0, n)
                md.update(buf, 0, n)
                left -= n
                progress(n)
            }
            val h = shortHash(md)
            if (s.hash != null) {
                if (h != s.hash) throw ContentMismatch("segment ${s.offset}")
                ready[i] = true
            }
            i++
        }
    }

    /**
     * Place les morceaux repris de l'appli installée et les petits morceaux du manifeste, puis vérifie l'empreinte du
     * fichier entier. En cas d'écart, [target] est supprimé et ContentMismatch est levée.
     */
    fun assemble(sha256: String, paused: () -> Boolean = { false }, progress: (Int) -> Unit = {}) {
        val whole = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(map.cut)
        val old = local?.let { RandomAccessFile(it.file, "r") }
        try {
            RandomAccessFile(target, "rw").use { out ->
                if (out.length() != map.size) out.setLength(map.size)
                map.segments.forEachIndexed { i, s ->
                    if (paused()) throw Paused()
                    if (s.hash == null) {
                        out.seek(s.offset)
                        out.write(map.small, s.smallAt, s.length)
                        whole.update(map.small, s.smallAt, s.length)
                    } else {
                        val from = source(s)
                        if (!ready[i] && from != null && old != null) {
                            old.seek(from)
                            old.readFully(buf, 0, s.length)
                            out.seek(s.offset)
                            out.write(buf, 0, s.length)
                        } else {
                            out.seek(s.offset)
                            out.readFully(buf, 0, s.length)
                        }
                        whole.update(buf, 0, s.length)
                    }
                    progress(s.length)
                }
                out.fd.sync()
            }
        } finally {
            old?.close()
        }
        if (whole.digest().toHex() != sha256) {
            target.delete()
            throw ContentMismatch("the rebuilt APK does not match")
        }
    }

    companion object { const val MERGE_GAP = 48 * 1024L }
}
