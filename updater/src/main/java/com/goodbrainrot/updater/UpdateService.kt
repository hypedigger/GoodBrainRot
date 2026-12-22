package com.goodbrainrot.updater

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.text.format.Formatter
import android.util.Log

/**
 * Garde [Engine] au travail quand l'écran s'éteint ou que l'Updater passe en arrière-plan : sans service au premier plan,
 * Android coupe le réseau puis gèle le processus. Vit du début du téléchargement à la fin de la reconstruction.
 */
class UpdateService : Service() {
    private lateinit var manager: NotificationManager
    private var cpu: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null
    private var shownAt = 0L
    private var shownPhase: Phase? = null
    private var shownWaiting = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val s = running()
        if (s == null) { stopSelf(); return START_NOT_STICKY }      // déjà fini (échec immédiat)
        manager = getSystemService(NotificationManager::class.java)
        channels()
        manager.cancel(RESULT)
        try {
            startForeground(PROGRESS, progress(s), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } catch (e: Exception) {
            // l'écran a été quitté dans l'instant : le téléchargement continue comme il peut
            Log.w("Updater", "no foreground service", e)
            stopSelf()
            return START_NOT_STICKY
        }
        hold()
        Engine.watcher = ::follow
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        Engine.watcher = null
        cpu?.let { if (it.isHeld) it.release() }
        wifi?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    /** Android 15 : six heures de transfert par jour au plus. Ce qui est reçu est gardé. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        Engine.pause()
        stopSelf()
    }

    private fun running() = (Engine.state as? State.Working)?.takeIf { it.phase != Phase.INSTALL }

    @Suppress("DEPRECATION")        // le remplaçant (LOW_LATENCY) n'agit que l'écran allumé
    private fun hold() {
        if (cpu != null) return
        cpu = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Updater:download")
            .apply { setReferenceCounted(false); acquire(6 * 3_600_000L) }
        wifi = getSystemService(WifiManager::class.java)?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Updater:download")
            ?.apply { setReferenceCounted(false); acquire() }
    }

    private fun follow() {
        val s = running()
        if (s != null) {
            val now = SystemClock.uptimeMillis()
            // Android ignore les notifications trop fréquentes
            if (now - shownAt < 1000 && s.phase == shownPhase && s.waiting == shownWaiting) return
            manager.notify(PROGRESS, progress(s))
            return
        }
        if (Engine.listener == null) when (val end = Engine.state) {
            is State.Working -> result(R.string.notif_ready, R.string.notif_ready_body)
            is State.Failed -> result(R.string.notif_failed, if (end.offer != null) R.string.notif_failed_resume else R.string.notif_failed_open)
            else -> {}
        }
        Engine.watcher = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun channels() {
        manager.createNotificationChannel(NotificationChannel(PROGRESS_CHANNEL, getString(R.string.notif_channel_progress), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        manager.createNotificationChannel(NotificationChannel(RESULT_CHANNEL, getString(R.string.notif_channel_result), NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun base(channel: String) = Notification.Builder(this, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(getColor(R.color.pink))
        .setContentIntent(PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE))

    private fun progress(s: State.Working): Notification {
        shownAt = SystemClock.uptimeMillis(); shownPhase = s.phase; shownWaiting = s.waiting
        val text = when {
            s.phase == Phase.REBUILD -> getString(R.string.progress_rebuild)
            s.waiting -> getString(R.string.progress_waiting)
            else -> getString(R.string.progress_download, Formatter.formatShortFileSize(this, s.done), Formatter.formatShortFileSize(this, s.total))
        }
        val percent = if (s.total > 0) (s.done * 100 / s.total).toInt().coerceIn(0, 100) else 0
        return base(PROGRESS_CHANNEL).setContentTitle(getString(R.string.title_working)).setContentText(text)
            .setProgress(100, percent, s.waiting).setOngoing(true).setOnlyAlertOnce(true).build()
    }

    private fun result(title: Int, text: Int) = manager.notify(RESULT,
        base(RESULT_CHANNEL).setContentTitle(getString(title)).setContentText(getString(text)).setAutoCancel(true).build())

    companion object {
        private const val PROGRESS = 1
        private const val RESULT = 2
        private const val PROGRESS_CHANNEL = "progress"
        private const val RESULT_CHANNEL = "result"

        /** À appeler écran visible : Android refuse de lancer un service depuis l'arrière-plan. */
        fun start(ctx: Context) {
            try { ctx.startService(Intent(ctx, UpdateService::class.java)) } catch (e: IllegalStateException) { Log.w("Updater", "service refused", e) }
        }

        fun clearResult(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).cancel(RESULT)
    }
}
