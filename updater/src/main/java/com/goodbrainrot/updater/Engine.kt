package com.goodbrainrot.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.goodbrainrot.updater.core.ApkMap
import com.goodbrainrot.updater.core.ContentMismatch
import com.goodbrainrot.updater.core.HttpError
import com.goodbrainrot.updater.core.LocalApk
import com.goodbrainrot.updater.core.Paused
import com.goodbrainrot.updater.core.Rebuild
import com.goodbrainrot.updater.core.Release
import com.goodbrainrot.updater.core.UnsupportedFormat
import com.goodbrainrot.updater.core.Web
import com.goodbrainrot.updater.core.sha256Hex
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

const val APP_PACKAGE = "com.goodbrainrot.app"
private const val APP_FILE = "GoodBrainRot.json"
private const val TAG = "Updater"
private const val SELF_FILE = "GoodBrainRot-Updater.json"
/** Empreinte SHA-256 du certificat « CN=hypedigger » qui signe les versions publiées. */
private const val OFFICIAL_CERT = "70d31d41add6a36cd6a1fcb945fd31fb25cc3dd3e192222d92515d7ab9618c86"

enum class Status { INSTALL, UPDATE, REBUILT, CURRENT, NEWER_INSTALLED, OTHER_SOURCE, ANDROID_TOO_OLD }

/** Ce que la source propose, comparé à ce qui est installé. [bytes] : à télécharger pour y arriver. */
class Offer(
    val release: Release, val installed: Installed?, val status: Status,
    internal val web: Web, internal val rebuild: Rebuild?, val bytes: Long,
) {
    val actionable get() = status == Status.INSTALL || status == Status.UPDATE || status == Status.REBUILT
}

enum class Failure { NETWORK, PC_UNREACHABLE, PC_NO_FILE, SERVER, CHANGED, NO_SPACE, UPDATER_TOO_OLD, BAD_APK, INSTALL }
enum class Phase { DOWNLOAD, REBUILD, INSTALL }

sealed interface State {
    data object NeedAddress : State
    data object Checking : State
    data object NothingPublished : State
    class Ready(val offer: Offer) : State
    /** [waiting] : connexion perdue, nouvel essai dans un instant. */
    class Working(val offer: Offer, val phase: Phase, val done: Long, val total: Long, val waiting: Boolean = false) : State
    class Failed(val why: Failure, val detail: String?, val offer: Offer?) : State
}

/**
 * Vérification, téléchargement, reconstruction et installation, sur un seul fil en arrière-plan. Vit avec le processus :
 * l'écran peut être recréé (rotation, langue) sans rien interrompre. [state] et [selfOffer] se lisent sur le fil principal.
 */
object Engine {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var turn = 0              // une nouvelle vérification rend caducs les résultats de la précédente
    @Volatile private var pause = false
    @Volatile private var activeWeb: Web? = null
    @Volatile private var session = -1
    private var confirmation: Intent? = null

    var state: State = State.Checking; private set
    /** Nouvelle version de l'Updater lui-même, si la source en a une. */
    var selfOffer: Offer? = null; private set
    /** L'écran, tant qu'il est visible. */
    @Volatile var listener: (() -> Unit)? = null
    /** [UpdateService], pendant un téléchargement. */
    var watcher: (() -> Unit)? = null
    /** Appelé quand Android veut montrer sa fenêtre de confirmation ; null tant que l'écran n'est pas visible. */
    var onConfirmation: ((Intent) -> Unit)? = null
        set(v) { field = v; confirmation?.let { c -> if (v != null) { confirmation = null; v(c) } } }

    val busy get() = state is State.Working

    /** L'écran a été quitté (autrement que par une rotation) depuis la dernière ouverture. */
    var away = true
    /** Le dernier état affiché : un échec survenu écran éteint doit d'abord être lu. */
    var seen: State? = null

    private fun changed() { listener?.invoke(); watcher?.invoke() }

    private fun publish(mine: Int, s: State, self: Offer? = selfOffer) = main.post {
        if (mine == turn) { state = s; selfOffer = self; changed() }
    }

    /** L'écran vient d'être ouvert. */
    fun opened(ctx: Context) {
        val s = state
        if (s is State.Failed && s.offer != null && s !== seen) return
        check(ctx)
    }

    fun check(ctx: Context) {
        if (busy) return
        val app = ctx.applicationContext
        val mine = ++turn
        val base = Prefs.base(app)
        state = if (base == null) State.NeedAddress else State.Checking
        selfOffer = null
        changed()
        if (base == null) return
        val pc = Prefs.usePc(app)
        worker.execute {
            val web = Web(base)
            try {
                val offer = look(app, web, APP_FILE, APP_PACKAGE, pc)
                val self = try {
                    look(app, web, SELF_FILE, app.packageName, false).takeIf { it.status == Status.UPDATE }
                } catch (_: Exception) { null }
                publish(mine, State.Ready(offer), self)
            } catch (e: Exception) {
                Log.w(TAG, "check failed", e)
                publish(mine, checkFailure(e, pc))
            }
        }
    }

    private fun checkFailure(e: Exception, pc: Boolean): State = when {
        e is HttpError && e.code == 404 -> if (pc) State.Failed(Failure.PC_NO_FILE, null, null) else State.NothingPublished
        e is HttpError -> State.Failed(Failure.SERVER, e.message, null)
        e is IOException -> State.Failed(if (pc) Failure.PC_UNREACHABLE else Failure.NETWORK, null, null)
        e is UnsupportedFormat -> State.Failed(Failure.UPDATER_TOO_OLD, null, null)
        // manifeste illisible : page inattendue, ou publication en cours
        else -> State.Failed(if (pc) Failure.PC_NO_FILE else Failure.SERVER, null, null)
    }

    private fun look(ctx: Context, web: Web, manifest: String, packageName: String, sameVersionToo: Boolean): Offer {
        val r = Release.parse(String(web.get(manifest, 1_000_000), Charsets.UTF_8))
        if (r.packageName != packageName) throw ContentMismatch("unexpected package")
        // GitHub : seule la clé officielle est admise, même pour une première installation (rien à quoi comparer sinon)
        if (!Prefs.usePc(ctx) && r.certSha256 != OFFICIAL_CERT) throw ContentMismatch("not the official signature")
        val here = installed(ctx, packageName)
        val status = when {
            r.minSdk > Build.VERSION.SDK_INT -> Status.ANDROID_TOO_OLD
            here == null -> Status.INSTALL
            r.certSha256 !in here.certs -> Status.OTHER_SOURCE
            r.versionCode > here.versionCode -> Status.UPDATE
            r.versionCode < here.versionCode -> Status.NEWER_INSTALLED
            // source PC : la même version peut avoir été recompilée
            sameVersionToo && (here.apk.length() != r.apk.size || sha256Hex(here.apk) != r.apk.sha256) -> Status.REBUILT
            else -> Status.CURRENT
        }
        val file = workFile(ctx, packageName)
        if (status != Status.INSTALL && status != Status.UPDATE && status != Status.REBUILT) {
            file.delete()
            return Offer(r, here, status, web, null, 0)
        }
        val packed = web.get(r.segments.name, r.segments.size)
        if (sha256Hex(packed) != r.segments.sha256) throw ContentMismatch("map does not match the manifest")
        val map = ApkMap.parse(packed, r.apk.size)
        val rebuild = Rebuild(map, here?.let { LocalApk.index(it.apk, map) }, file)
        return Offer(r, here, status, web, rebuild, rebuild.missingBytes())
    }

    /** Hors sauvegarde, et pas dans le cache qu'Android peut vider pendant une pause. */
    private fun workFile(ctx: Context, packageName: String) = File(ctx.noBackupFilesDir, "$packageName.apk")

    fun pause() {
        pause = true
        val web = activeWeb
        Thread { web?.abort() }.start()     // fermer une connexion est interdit sur le fil principal
    }

    /** Revient à l'offre (l'autorisation d'installer manque encore). */
    fun offerAgain(offer: Offer) { if (!busy) state = State.Ready(offer) }

    fun start(ctx: Context, offer: Offer) {
        if (state.let { it is State.Working && it.phase != Phase.INSTALL } || !offer.actionable) return
        val app = ctx.applicationContext
        val mine = ++turn
        pause = false
        state = State.Working(offer, Phase.DOWNLOAD, 0, offer.bytes)
        changed()
        UpdateService.start(app)
        worker.execute {
            try {
                run(app, offer, mine)
            } catch (_: Paused) {
                publish(mine, State.Ready(refreshed(offer)))
            } catch (e: ContentMismatch) {
                publish(mine, State.Failed(Failure.CHANGED, null, null))
            } catch (e: HttpError) {
                publish(mine, State.Failed(Failure.SERVER, e.message, null))
            } catch (e: IOException) {
                val full = e.message?.contains("ENOSPC") == true
                publish(mine, State.Failed(if (full) Failure.NO_SPACE else Failure.NETWORK, null, refreshed(offer)))
            } catch (e: Exception) {
                Log.w(TAG, "installation failed", e)
                publish(mine, State.Failed(Failure.INSTALL, e.message, refreshed(offer)))
            }
        }
    }

    private fun refreshed(o: Offer) = Offer(o.release, o.installed, o.status, o.web, o.rebuild, o.rebuild!!.missingBytes())

    private fun run(ctx: Context, offer: Offer, mine: Int) {
        val r = offer.release
        val rebuild = offer.rebuild!!
        val file = workFile(ctx, r.packageName)

        // l'APK en cours, plus sa copie chez l'installateur
        val missing = rebuild.missingBytes()
        val needed = r.apk.size + (if (file.exists()) missing else r.apk.size) + 20_000_000
        if (ctx.noBackupFilesDir.usableSpace < needed) {
            publish(mine, State.Failed(Failure.NO_SPACE, null, offer))
            return
        }

        var done = 0L
        var total = missing
        var shown = 0L
        fun show(phase: Phase, force: Boolean = false, waiting: Boolean = false) {
            val now = SystemClock.uptimeMillis()
            if (force || now - shown > 80) { shown = now; publish(mine, State.Working(offer, phase, done, total, waiting)) }
        }

        activeWeb = offer.web
        val source = offer.web.ranges(r.apk) { done = 0; total = r.apk.size }     // serveur sans Range : tout le fichier
        var tries = 0
        var doneAtFailure = -1L
        while (true) {
            try {
                rebuild.download(source, { pause }) { n -> done += n; show(Phase.DOWNLOAD) }
                break
            } catch (e: IOException) {
                if (pause) throw Paused()
                Log.w(TAG, "download interrupted", e)
                if (e is HttpError && e.code in 400..499 || e.message?.contains("ENOSPC") == true) throw e
                if (done > doneAtFailure) tries = 0
                doneAtFailure = done
                // écran éteint, personne ne peut toucher « Réessayer » : on insiste environ cinq minutes
                if (++tries > (if (listener == null) 20 else 5)) throw e
                total = done + rebuild.missingBytes()
                show(Phase.DOWNLOAD, force = true, waiting = true)
                val until = SystemClock.uptimeMillis() + minOf(1000L shl tries, 15_000L)
                while (SystemClock.uptimeMillis() < until) { if (pause) throw Paused(); Thread.sleep(100) }
            }
        }
        activeWeb = null

        done = 0; total = r.apk.size * 2
        show(Phase.REBUILD, force = true)
        try {
            rebuild.assemble(r.apk.sha256, { pause }) { n -> done += n; show(Phase.REBUILD) }
        } catch (e: IOException) {
            // l'appli installée a changé entre-temps : on repart d'une nouvelle vérification
            if (e.message?.contains("ENOSPC") == true) throw e else throw ContentMismatch("installed app changed")
        }
        if (!isExpectedApk(ctx, file, r.packageName, r.versionCode, r.certSha256)) {
            file.delete()
            publish(mine, State.Failed(Failure.BAD_APK, null, null))
            return
        }
        install(ctx, file, r.packageName, { session = it }) { n -> done += n; show(Phase.REBUILD) }
        done = total
        show(Phase.INSTALL, force = true)
    }

    // --- retours de l'installateur (fil principal) ---

    fun askConfirmation(intent: Intent) {
        val open = onConfirmation
        if (open != null) open(intent) else confirmation = intent
    }

    fun installFinished(ctx: Context, id: Int, status: Int, message: String?) {
        if (id != session) return       // une ancienne session, remplacée depuis
        confirmation = null
        val working = state as? State.Working ?: return
        turn++
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> {
                state = State.Checking
                check(ctx)
            }
            // l'utilisateur a refusé, ou la session a été remplacée : tout est prêt pour recommencer
            PackageInstaller.STATUS_FAILURE_ABORTED -> { state = State.Ready(refreshed(working.offer)); changed() }
            PackageInstaller.STATUS_FAILURE_STORAGE -> { state = State.Failed(Failure.NO_SPACE, null, working.offer); changed() }
            else -> { state = State.Failed(Failure.INSTALL, message, working.offer); changed() }
        }
    }
}
