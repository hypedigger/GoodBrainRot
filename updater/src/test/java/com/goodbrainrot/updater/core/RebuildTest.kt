package com.goodbrainrot.updater.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.Base64
import java.util.Random
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread

private const val CUT = 4096

/** Découpe, reprise des morceaux locaux, téléchargement et reconstruction, sur de petits zips fabriqués ici. */
class RebuildTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun noise(seed: Int, size: Int) = ByteArray(size).also { Random(seed.toLong()).nextBytes(it) }

    /** Zip aux entrées non compressées, comme les sons et images d'un APK. */
    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((name, data) in entries) z.run {
                putNextEntry(ZipEntry(name).apply {
                    method = ZipEntry.STORED; size = data.size.toLong(); compressedSize = size
                    crc = CRC32().apply { update(data) }.value; time = 0
                })
                write(data)
                closeEntry()
            }
        }
        return out.toByteArray()
    }

    /** Le même découpage que scripts/make_update_manifest.py, puis passage par le vrai format de fichier. */
    private fun mapOf(apk: ByteArray): ApkMap {
        fun u16(p: Int) = (apk[p].toInt() and 0xff) or ((apk[p + 1].toInt() and 0xff) shl 8)
        fun u32(p: Int) = u16(p) or (u16(p + 2) shl 16)
        val eocd = apk.size - 22
        val spans = ArrayList<IntRange>()
        var p = u32(eocd + 16)
        repeat(u16(eocd + 10)) {
            val lho = u32(p + 42)
            val data = lho + 30 + u16(lho + 26) + u16(lho + 28)
            spans += data until data + u32(p + 20)
            p += 46 + u16(p + 28) + u16(p + 30) + u16(p + 32)
        }
        val list = JSONArray()
        val small = ByteArrayOutputStream()
        var done = 0
        fun join(upto: Int) {
            if (upto > done) { list.put(JSONArray().put(upto - done)); small.write(apk, done, upto - done); done = upto }
        }
        for (s in spans) {
            join(s.first)
            while (done <= s.last) {
                val n = minOf(CUT, s.last + 1 - done)
                val md = MessageDigest.getInstance("SHA-256").apply { update(apk, done, n) }
                list.put(JSONArray().put(n).put(shortHash(md)))
                done += n
            }
        }
        join(apk.size)
        val packedSmall = ByteArrayOutputStream().also { o -> DeflaterOutputStream(o).use { it.write(small.toByteArray()) } }.toByteArray()
        val json = JSONObject().put("format", 1).put("cut", CUT).put("segments", list)
            .put("small", Base64.getEncoder().encodeToString(packedSmall))
        val gz = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(json.toString().toByteArray()) } }.toByteArray()
        return ApkMap.parse(gz, apk.size.toLong())
    }

    private fun file(name: String, bytes: ByteArray) = File(tmp.root, name).apply { writeBytes(bytes) }

    /** Un serveur en mémoire, qui compte ce qu'il envoie et peut couper après [cutAfter] octets. */
    private class Memory(val apk: ByteArray, val cutAfter: Int = Int.MAX_VALUE) : RangeSource {
        var sent = 0
        val spans = ArrayList<ByteSpan>()
        override fun open(span: ByteSpan): RangeReply {
            spans += span
            val inner = apk.inputStream(span.start.toInt(), span.length.toInt())
            var left = cutAfter
            return RangeReply(object : java.io.InputStream() {
                override fun read(): Int = throw UnsupportedOperationException()
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (left <= 0) throw IOException("cut")
                    val n = inner.read(b, off, minOf(len, left, 1000))
                    if (n > 0) { sent += n; left -= n }
                    return n
                }
            }, span.start)
        }
    }

    private val a = noise(1, 30_000)
    private val b = noise(2, 90_000)
    private val c = noise(3, 70_000)
    private val d = noise(4, 60_000)
    private val target get() = File(tmp.root, "new.apk")

    private fun update(old: ByteArray?, new: ByteArray, source: Memory = Memory(new)): Memory {
        val map = mapOf(new)
        val r = Rebuild(map, old?.let { LocalApk.index(file("old.apk", it), map) }, target)
        r.download(source)
        assertEquals(0L, r.missingBytes())
        r.assemble(sha256Hex(new))
        assertArrayEquals(new, target.readBytes())
        return source
    }

    @Test fun `identical apk downloads nothing`() {
        val apk = zip("a" to a, "b" to b)
        assertEquals(0, update(apk, apk).sent)
    }

    @Test fun `moved entries are found wherever they are`() {
        assertEquals(0, update(zip("a" to a, "b" to b, "c" to c), zip("c" to c, "renamed/a" to a, "b" to b)).sent)
    }

    @Test fun `only changed entries are downloaded`() {
        val source = update(zip("a" to a, "b" to b, "c" to c), zip("a" to a, "b" to b, "new" to d, "c" to c))
        assertEquals(d.size, source.sent)
        assertEquals(1, source.spans.size)
    }

    @Test fun `only the changed blocks of a big entry are downloaded`() {
        val b2 = b.clone().also { it[50_000] = (it[50_000] + 1).toByte() }
        assertEquals(CUT, update(zip("b" to b), zip("b" to b2)).sent)
    }

    @Test fun `close gaps are fetched in one request and far ones apart`() {
        val far = noise(9, 200_000)
        val source = update(zip("a" to a, "far" to far), zip("x" to noise(5, 900), "a" to a, "y" to noise(6, 900), "far" to far, "z" to noise(7, 900)))
        assertEquals(2, source.spans.size)
    }

    @Test fun `first install downloads the whole apk`() {
        val apk = zip("a" to a, "b" to b)
        assertTrue(update(null, apk).sent <= apk.size)
    }

    @Test fun `truncated or damaged installed apk still gives the right result`() {
        val new = zip("a" to a, "b" to b, "c" to c)
        update(new.copyOf(new.size / 2), new)
        update(ByteArray(0), new)
        update(noise(8, 50_000), new)
    }

    @Test fun `an interrupted download resumes where it stopped`() {
        val new = zip("a" to a, "b" to b, "c" to c)
        val first = Memory(new, cutAfter = 100_000)
        try { Rebuild(mapOf(new), null, target).download(first); fail("should be cut") } catch (_: IOException) {}
        // nouvel objet : comme après la mort du processus, seul le fichier partiel reste
        val second = update(null, new)
        assertTrue("${first.sent} + ${second.sent}", first.sent + second.sent <= new.size + CUT)
        assertTrue(second.spans.first().start > 0)
    }

    @Test fun `a leftover from another version is not mistaken for this one`() {
        target.writeBytes(noise(11, 400_000))
        update(null, zip("a" to a, "b" to b))
    }

    @Test fun `wrong bytes from the server are refused`() {
        val new = zip("a" to a, "b" to b)
        val bad = new.clone().also { it[60_000] = (it[60_000] + 1).toByte() }
        try { Rebuild(mapOf(new), null, target).download(Memory(bad)); fail() } catch (_: ContentMismatch) {}
    }

    @Test fun `a result that does not match the full hash is deleted`() {
        val new = zip("a" to a)
        val r = Rebuild(mapOf(new), null, target)
        r.download(Memory(new))
        try { r.assemble("0".repeat(64)); fail() } catch (_: ContentMismatch) {}
        assertFalse(target.exists())
    }

    @Test fun `a map that does not cover the apk is refused`() {
        val json = """{"format":1,"cut":4096,"segments":[[10,"AAAAAAAAAAAAAAAA"]],"small":"eNoDAAAAAAE="}"""
        val gz = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(json.toByteArray()) } }.toByteArray()
        try { ApkMap.parse(gz, 11); fail() } catch (_: ContentMismatch) {}
        assertEquals(1, ApkMap.parse(gz, 10).segments.size)
    }

    @Test fun `manifest rejects paths and newer formats`() {
        fun head(file: String, format: Int = 1) = """{"format":$format,"package":"p","versionCode":2,"versionName":"1",
            "certSha256":"AB","apk":{"file":"$file","size":5,"sha256":"x"},"segments":{"file":"s.gz","size":5,"sha256":"y"}}"""
        assertEquals("ab", Release.parse(head("app.apk")).certSha256)
        for (bad in listOf("../app.apk", "http://elsewhere/app.apk", "a/b.apk", "")) {
            try { Release.parse(head(bad)); fail(bad) } catch (_: IllegalArgumentException) {}
        }
        try { Release.parse(head("app.apk", 2)); fail() } catch (_: UnsupportedFormat) {}
    }

    // --- HTTP ---

    private class Reply(val code: Int, val body: ByteArray = ByteArray(0), val header: String? = null)

    /** Mini serveur : chemin et en-tête Range -> réponse, une requête par connexion. */
    private val routes = HashMap<String, (range: String?) -> Reply>()
    private val socket = ServerSocket(0)
    private val base get() = "http://localhost:${socket.localPort}/"

    @Before fun startServer() {
        thread(isDaemon = true) {
            while (!socket.isClosed) try {
                socket.accept().use { c ->
                    val head = c.getInputStream().bufferedReader().let { r -> generateSequence { r.readLine() }.takeWhile { it.isNotEmpty() }.toList() }
                    val path = head.first().split(" ")[1].drop(1)
                    val range = head.firstOrNull { it.startsWith("Range: ") }?.removePrefix("Range: ")
                    val r = routes[path]?.invoke(range) ?: Reply(404)
                    val extra = r.header?.let { "$it\r\n" } ?: ""
                    c.getOutputStream().write("HTTP/1.1 ${r.code} X\r\nContent-Length: ${r.body.size}\r\n${extra}Connection: close\r\n\r\n".toByteArray() + r.body)
                }
            } catch (_: IOException) {}
        }
    }

    @After fun stopServer() = socket.close()

    private fun part(apk: ByteArray, range: String?): Reply {
        val (from, to) = Regex("bytes=(\\d+)-(\\d+)").matchEntire(range!!)!!.destructured
        return Reply(206, apk.copyOfRange(from.toInt(), to.toInt() + 1), "Content-Range: bytes $from-$to/${apk.size}")
    }

    private fun overHttp(web: Web, old: ByteArray?, new: ByteArray): Boolean {
        val map = mapOf(new)
        val r = Rebuild(map, old?.let { LocalApk.index(file("old.apk", it), map) }, target)
        var whole = false
        r.download(web.ranges(RemoteFile("app.apk", new.size.toLong(), "")) { whole = true })
        r.assemble(sha256Hex(new))
        assertArrayEquals(new, target.readBytes())
        return whole
    }

    @Test fun `range survives redirects and an expired address is asked again`() {
        val new = zip("a" to a, "b" to b, "x" to noise(21, 60_000), "c" to c)
        val old = zip("b" to b)
        var asked = 0
        routes["app.apk"] = { asked++; Reply(302, header = "Location: /hop") }
        routes["hop"] = {
            var used = false
            routes["signed$asked"] = { range -> if (used) Reply(403) else { used = true; part(new, range) } }     // adresse valable une seule fois
            Reply(302, header = "Location: /signed$asked")
        }
        assertFalse(overHttp(Web(base), old, new))
        assertEquals(2, asked)
    }

    @Test fun `a server without ranges still works`() {
        val new = zip("a" to a, "b" to b, "x" to noise(21, 60_000))
        routes["app.apk"] = { Reply(200, new) }
        assertTrue(overHttp(Web(base), zip("b" to b), new))
    }

    @Test fun `an apk of another size means the version changed`() {
        val new = zip("a" to a)
        routes["app.apk"] = { Reply(200, new + 1) }
        try { overHttp(Web(base), null, new); fail() } catch (_: ContentMismatch) {}
    }

    @Test fun `missing file gives a 404`() {
        try { Web(base).get("nothing.json", 100); fail() } catch (e: HttpError) { assertEquals(404, e.code) }
    }

    @Test fun `pc address`() {
        assertEquals("http://my-pc:8765/update/", Web.pcBase(" my-pc "))
        assertEquals("http://my-pc:9000/update/", Web.pcBase("http://my-pc:9000/"))
        assertEquals("https://my-pc:443/update/", Web.pcBase("https://my-pc"))
        for (bad in listOf("", "  ", "ftp://x", "a b", "http://", "user@host")) assertNull(bad, Web.pcBase(bad))
    }
}
