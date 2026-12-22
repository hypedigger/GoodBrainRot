package com.goodbrainrot.updater.core

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Base64

/** Empreinte d'un segment : 12 premiers octets du SHA-256, en base64 (16 caractères). */
fun shortHash(digest: MessageDigest): String = Base64.getEncoder().encodeToString(digest.digest().copyOf(12))

fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

fun sha256Hex(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(256 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().toHex()
}

fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

/** L'APK déjà installé, vu comme une réserve de morceaux : empreinte -> position dans [file]. */
class LocalApk(val file: File, private val blocks: Map<String, Long>) {
    fun find(hash: String): Long? = blocks[hash]
    val blockCount get() = blocks.size

    companion object {
        /**
         * Découpe [file] comme le fait make_update_manifest.py (contenu de chaque entrée, coupé tous les [ApkMap.cut]
         * octets) et ne garde que les morceaux utiles à [map]. Un fichier illisible donne une réserve vide : tout sera
         * téléchargé.
         */
        fun index(file: File, map: ApkMap): LocalApk {
            val wantedHashes = HashSet<String>()
            val wantedLengths = HashSet<Int>()
            for (s in map.segments) if (s.hash != null) { wantedHashes += s.hash; wantedLengths += s.length }
            val blocks = HashMap<String, Long>()
            try {
                RandomAccessFile(file, "r").use { raf ->
                    val md = MessageDigest.getInstance("SHA-256")
                    val buf = ByteArray(map.cut)
                    for ((start, length) in entryData(raf)) {
                        var at = start
                        val end = start + length
                        while (at < end) {
                            val n = minOf(map.cut.toLong(), end - at).toInt()
                            if (n in wantedLengths) {
                                raf.seek(at)
                                raf.readFully(buf, 0, n)
                                md.update(buf, 0, n)
                                val h = shortHash(md)
                                if (h in wantedHashes) blocks.putIfAbsent(h, at)
                            }
                            at += n
                        }
                    }
                }
            } catch (_: Exception) {
                // fichier tronqué ou inattendu : on garde ce qui a été trouvé, l'empreinte finale tranche
            }
            return LocalApk(file, blocks)
        }

        /** (position, longueur) du contenu de chaque entrée zip. */
        private fun entryData(raf: RandomAccessFile): List<Pair<Long, Long>> {
            val size = raf.length()
            val tail = ByteArray(minOf(size, 65_557L).toInt())
            raf.seek(size - tail.size)
            raf.readFully(tail)
            val eocd = (tail.size - 22 downTo 0).firstOrNull { tail.u32(it) == 0x06054b50L } ?: error("not a zip file")
            val directory = ByteArray(tail.u32(eocd + 12).also { require(it <= size) }.toInt())
            raf.seek(tail.u32(eocd + 16))
            raf.readFully(directory)
            val out = ArrayList<Pair<Long, Long>>()
            val head = ByteArray(30)
            var p = 0
            repeat(tail.u16(eocd + 10)) {
                check(directory.u32(p) == 0x02014b50L) { "bad central directory" }
                val local = directory.u32(p + 42)
                raf.seek(local)
                raf.readFully(head)
                out += (local + 30 + head.u16(26) + head.u16(28)) to directory.u32(p + 20)
                p += 46 + directory.u16(p + 28) + directory.u16(p + 30) + directory.u16(p + 32)
            }
            return out.sortedBy { it.first }
        }

        private fun ByteArray.u16(at: Int) = (this[at].toInt() and 0xff) or ((this[at + 1].toInt() and 0xff) shl 8)
        private fun ByteArray.u32(at: Int) = u16(at).toLong() or (u16(at + 2).toLong() shl 16)
    }
}
