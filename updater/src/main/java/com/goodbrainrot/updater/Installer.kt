package com.goodbrainrot.updater

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import com.goodbrainrot.updater.core.sha256Hex
import java.io.File

/** Une appli installée sur l'appareil. */
class Installed(val versionCode: Long, val versionName: String, val certs: Set<String>, val apk: File, val updated: Long)

fun installed(ctx: Context, packageName: String): Installed? = try {
    val p = ctx.packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
    Installed(p.longVersionCode, p.versionName ?: "", certificates(p), File(p.applicationInfo!!.sourceDir), p.lastUpdateTime)
} catch (_: PackageManager.NameNotFoundException) { null }

private fun certificates(p: PackageInfo): Set<String> {
    val s = p.signingInfo
    @Suppress("DEPRECATION")
    val all = (if (s == null) p.signatures else if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory) ?: emptyArray()
    return all.mapTo(HashSet()) { sha256Hex(it.toByteArray()) }
}

/** Relit l'APK prêt à installer : bon paquet, bonne version, signé par [cert]. */
fun isExpectedApk(ctx: Context, file: File, packageName: String, versionCode: Long, cert: String): Boolean {
    // GET_SIGNATURES en plus : sans lui, Android 10 ne lit pas les certificats d'un fichier non installé
    @Suppress("DEPRECATION")
    val flags = PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
    val p = ctx.packageManager.getPackageArchiveInfo(file.path, flags) ?: return false
    return p.packageName == packageName && p.longVersionCode == versionCode && cert in certificates(p)
}

/** Confie [file] à l'installateur d'Android ; la suite arrive dans [InstallReceiver]. */
fun install(ctx: Context, file: File, packageName: String, onSession: (Int) -> Unit, progress: (Int) -> Unit) {
    val installer = ctx.packageManager.packageInstaller
    installer.mySessions.forEach { try { installer.abandonSession(it.sessionId) } catch (_: Exception) {} }
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
    params.setAppPackageName(packageName)
    params.setSize(file.length())
    val id = installer.createSession(params)
    onSession(id)
    try {
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, file.length()).use { out ->
                file.inputStream().use { input ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        progress(n)
                    }
                }
                session.fsync(out)
            }
            val callback = Intent(ctx, InstallReceiver::class.java)
            // modifiable : Android y ajoute le résultat
            val mutable = if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            session.commit(PendingIntent.getBroadcast(ctx, id, callback, PendingIntent.FLAG_UPDATE_CURRENT or mutable).intentSender)
        }
    } catch (e: Exception) {
        try { installer.abandonSession(id) } catch (_: Exception) {}
        throw e
    }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
            Engine.askConfirmation(confirm)
        } else {
            val id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
            Engine.installFinished(ctx.applicationContext, id, status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        }
    }
}
