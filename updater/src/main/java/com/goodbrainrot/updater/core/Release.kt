package com.goodbrainrot.updater.core

import org.json.JSONObject
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream

/** Format des manifestes écrits par scripts/make_update_manifest.py. */
const val MANIFEST_FORMAT = 1

/** Le manifeste a été écrit pour un Updater plus récent. */
class UnsupportedFormat : Exception()

/** Un fichier reçu ne correspond pas à ce qu'annonce le manifeste (nouvelle version publiée entre-temps, fichier abîmé). */
class ContentMismatch(message: String) : Exception(message)

class RemoteFile(val name: String, val size: Long, val sha256: String)

/** En-tête d'une version publiée : `<nom>.json`. */
class Release(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val minSdk: Int,
    val certSha256: String,
    val apk: RemoteFile,
    val segments: RemoteFile,
    val notes: String,
    /** Nouveautés dans d'autres langues (code → texte) ; [notes] sert de repli. */
    val notesIn: Map<String, String> = emptyMap(),
) {
    companion object {
        private val SAFE_NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,99}")
        private const val MAX_APK = 2_000_000_000L

        fun parse(text: String): Release {
            val o = JSONObject(text)
            if (o.getInt("format") > MANIFEST_FORMAT) throw UnsupportedFormat()
            fun file(key: String, max: Long): RemoteFile {
                val f = o.getJSONObject(key)
                // un simple nom de fichier : le manifeste ne peut pas envoyer l'appli vers une autre adresse
                val name = f.getString("file").also { require(SAFE_NAME.matches(it)) { "file name" } }
                val size = f.getLong("size").also { require(it in 1..max) { "file size" } }
                return RemoteFile(name, size, f.getString("sha256").lowercase())
            }
            return Release(
                packageName = o.getString("package"),
                versionCode = o.getLong("versionCode"),
                versionName = o.getString("versionName"),
                minSdk = o.optInt("minSdk", 1),
                certSha256 = o.optString("certSha256").lowercase(),
                apk = file("apk", MAX_APK),
                segments = file("segments", 32_000_000L),
                notes = o.optString("notes"),
                notesIn = o.optJSONObject("notesIn")?.let { m -> m.keys().asSequence().associateWith { m.getString(it) } }.orEmpty(),
            )
        }
    }
}

/** Un morceau de l'APK : repéré par son empreinte, ou (hash == null) fourni par [ApkMap.small]. */
class Segment(val offset: Long, val length: Int, val hash: String?, val smallAt: Int) {
    val end get() = offset + length
}

/** La carte de l'APK : segments dans l'ordre, couvrant tous ses octets. */
class ApkMap(val size: Long, val cut: Int, val segments: List<Segment>, val small: ByteArray) {
    companion object {
        private const val MAX_TEXT = 64_000_000
        private const val MAX_SMALL = 32_000_000
        private const val MAX_CUT = 4 * 1024 * 1024

        /** Lit `<nom>.segments.gz` et vérifie sa cohérence avec l'APK annoncé. */
        fun parse(packed: ByteArray, apkSize: Long): ApkMap {
            val o = JSONObject(String(readAtMost(GZIPInputStream(packed.inputStream()), MAX_TEXT), Charsets.UTF_8))
            if (o.getInt("format") > MANIFEST_FORMAT) throw UnsupportedFormat()
            val cut = o.getInt("cut").also { require(it in 1024..MAX_CUT) { "cut" } }
            val small = readAtMost(InflaterInputStream(Base64.getDecoder().decode(o.getString("small")).inputStream()), MAX_SMALL)
            val list = o.getJSONArray("segments")
            var at = 0L
            var smallAt = 0
            val out = ArrayList<Segment>(list.length())
            for (i in 0 until list.length()) {
                val s = list.getJSONArray(i)
                val length = s.getInt(0).also { require(it > 0) { "segment length" } }
                if (s.length() > 1) {
                    require(length <= cut) { "segment longer than the cut" }
                    out += Segment(at, length, s.getString(1), -1)
                } else {
                    out += Segment(at, length, null, smallAt)
                    smallAt += length
                }
                at += length
            }
            if (at != apkSize || smallAt != small.size) throw ContentMismatch("segments do not cover the APK")
            return ApkMap(apkSize, cut, out, small)
        }

        private fun readAtMost(input: java.io.InputStream, max: Int): ByteArray = input.use {
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = it.read(buf)
                if (n < 0) break
                require(out.size() + n <= max) { "manifest too large" }
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    }
}
