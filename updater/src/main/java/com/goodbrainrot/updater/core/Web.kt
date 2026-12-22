package com.goodbrainrot.updater.core

import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** Réponse HTTP autre que le fichier demandé. */
class HttpError(val code: Int) : IOException("HTTP $code")

/** Les fichiers d'une source ([base] se termine par « / »). En HTTPS, aucune redirection vers HTTP n'est suivie. */
class Web(private val base: String) {
    private val secureOnly = base.startsWith("https://")
    private val resolved = HashMap<String, URL>()      // adresse finale de chaque fichier (GitHub redirige deux fois)
    @Volatile private var current: HttpURLConnection? = null

    /** Un petit fichier entier. Deux nouveaux essais en cas de coupure (réseau ou VPN qui se réveille). */
    fun get(name: String, max: Long): ByteArray {
        repeat(2) {
            try { return getOnce(name, max) } catch (e: HttpError) { throw e } catch (_: IOException) { Thread.sleep(700) }
        }
        return getOnce(name, max)
    }

    private fun getOnce(name: String, max: Long): ByteArray {
        val c = connect(name, null)
        c.inputStream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (out.size() + n > max) throw ContentMismatch("$name is too large")
                out.write(buf, 0, n)
            }
            if (c.contentLengthLong >= 0 && out.size().toLong() != c.contentLengthLong) throw IOException("connection closed early")
            return out.toByteArray()
        }
    }

    /** L'APK par intervalles. [onWholeFile] est appelé si le serveur ignore Range et renvoie tout. */
    fun ranges(file: RemoteFile, onWholeFile: () -> Unit) = RangeSource { span ->
        val c = connect(file.name, span)
        if (c.responseCode == HttpURLConnection.HTTP_PARTIAL) {
            val m = Regex("bytes (\\d+)-(\\d+)/(\\d+|\\*)").find(c.getHeaderField("Content-Range") ?: "")
            val start = m?.groupValues?.get(1)?.toLongOrNull() ?: throw IOException("206 without Content-Range")
            val total = m.groupValues[3].toLongOrNull()
            if (total != null && total != file.size) throw ContentMismatch("the APK changed on the server")
            RangeReply(c.inputStream, start)
        } else {
            if (c.contentLengthLong >= 0 && c.contentLengthLong != file.size) throw ContentMismatch("the APK changed on the server")
            onWholeFile()
            RangeReply(c.inputStream, 0)
        }
    }

    /** Coupe la connexion en cours, depuis n'importe quel fil (pause). */
    fun abort() { current?.disconnect() }

    private fun connect(name: String, span: ByteSpan?): HttpURLConnection {
        val known = resolved[name]
        if (known != null) {
            // l'adresse finale de GitHub expire : au moindre refus on repart de l'adresse d'origine
            try { return follow(name, known, span) } catch (_: HttpError) { resolved.remove(name) }
        }
        return follow(name, URL(base + name), span)
    }

    private fun follow(name: String, from: URL, span: ByteSpan?): HttpURLConnection {
        var url = from
        repeat(6) {
            if (url.protocol != "https" && (secureOnly || url.protocol != "http")) throw IOException("insecure redirect")
            val c = url.openConnection() as HttpURLConnection
            current = c
            // redirections suivies ici, pour renvoyer Range à chaque étape et retenir l'adresse finale
            c.instanceFollowRedirects = false
            c.connectTimeout = 12_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "GoodBrainRot-Updater")
            c.setRequestProperty("Accept-Encoding", "identity")    // une réponse gzip fausserait les positions
            c.setRequestProperty("Cache-Control", "no-cache")
            if (span != null) c.setRequestProperty("Range", "bytes=${span.start}-${span.end - 1}")
            when (val code = c.responseCode) {
                HttpURLConnection.HTTP_OK, HttpURLConnection.HTTP_PARTIAL -> {
                    resolved[name] = url
                    return c
                }
                301, 302, 303, 307, 308 -> {
                    val to = c.getHeaderField("Location") ?: throw IOException("redirect without Location")
                    c.discard()
                    url = URL(url, to)
                }
                else -> { c.discard(); throw HttpError(code) }
            }
        }
        throw IOException("too many redirects")
    }

    private fun HttpURLConnection.discard() {
        val s: InputStream? = try { errorStream ?: inputStream } catch (_: IOException) { null }
        try { s?.close() } catch (_: IOException) {}
        disconnect()
    }

    companion object {
        const val PC_PORT = 8765

        /** Adresse tapée par l'utilisateur (« nom », « nom:port », « http://… ») -> base de la source PC, ou null. */
        fun pcBase(typed: String): String? {
            val t = typed.trim()
            if (t.isEmpty()) return null
            return try {
                val u = URI(if ("://" in t) t else "http://$t")
                val host = u.host ?: return null
                if (u.scheme != "http" && u.scheme != "https" || u.userInfo != null) return null
                val port = if (u.port > 0) u.port else if (u.scheme == "http") PC_PORT else 443
                "${u.scheme}://$host:$port/update/"
            } catch (_: Exception) { null }
        }
    }
}
