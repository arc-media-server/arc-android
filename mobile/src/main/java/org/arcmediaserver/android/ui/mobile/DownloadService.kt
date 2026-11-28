package org.arcmediaserver.android.ui.mobile

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.arcmediaserver.android.ArcApplication
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.downloads.DownloadState

/**
 * Keeps the app running while a download is being worked on, so it carries on with the phone
 * locked or another app open (Android stops apps in the background otherwise). Its notification
 * says what's downloading and how far it's got; it goes when nothing is left to do.
 */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watching: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val downloads = (application as ArcApplication).container.downloads
        channel(this)
        val started = runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION, notification(null, null), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        }
        if (started.isFailure) {
            ArcLog.Android.warn("downloads: the notification couldn't start (${started.exceptionOrNull()?.javaClass?.simpleName})")
            stopSelf()
            return START_NOT_STICKY
        }
        if (watching == null) watching = scope.launch {
            combine(downloads.busy, downloads.running, downloads.all) { busy, key, all -> Now(busy, all.firstOrNull { it.key == key }) }
                .distinctUntilChanged()
                .collect { now ->
                    if (!now.busy) {
                        stop()
                        return@collect
                    }
                    val d = now.download
                    val title = d?.let { if (it.isEpisode) listOfNotNull(it.seriesTitle, it.title).joinToString(" · ") else it.title }
                    getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION, notification(title, d))
                }
        }
        return START_NOT_STICKY
    }

    private fun stop() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // Android 15 limits how long this kind of service runs; downloading stops until the app is opened.
    override fun onTimeout(startId: Int, fgsType: Int) {
        ArcLog.Android.info("downloads: Android ended the background time; they carry on when Arc is opened")
        stop()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(title: String?, d: org.arcmediaserver.android.downloads.LocalDownload?): Notification {
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.arc_mark)
            .setContentTitle(
                when {
                    title == null -> getString(R.string.notification_downloads)
                    d?.state == DownloadState.Preparing -> getString(R.string.notification_preparing, title)
                    else -> getString(R.string.notification_downloading, title)
                },
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(open)
        val fraction = d?.let(::downloadFraction)
        if (fraction != null) b.setProgress(1000, (fraction * 1000).toInt(), false) else b.setProgress(0, 0, true)
        return b.build()
    }

    private data class Now(val busy: Boolean, val download: org.arcmediaserver.android.downloads.LocalDownload?)

    companion object {
        private const val CHANNEL = "downloads"
        private const val NOTIFICATION = 7

        private fun channel(context: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.notification_downloads), NotificationManager.IMPORTANCE_LOW))
        }

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java)) }
                .onFailure { ArcLog.Android.debug("downloads: the background service didn't start (${it.javaClass.simpleName})") }
        }
    }
}

/** Starts [DownloadService] whenever downloads have work, while the app is open. */
@Composable
fun KeepDownloading() {
    val context = LocalContext.current
    val downloads = (context.applicationContext as ArcApplication).container.downloads
    LaunchedEffect(downloads) {
        downloads.busy.collect { busy -> if (busy) DownloadService.start(context.applicationContext) }
    }
}
