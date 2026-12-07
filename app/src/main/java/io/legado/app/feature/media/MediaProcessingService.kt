package io.legado.app.feature.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import io.legado.app.App
import io.legado.app.R
import io.legado.app.ui.main.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

internal class MediaProcessingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val runtime get() = (application as App).media
    private lateinit var manager: NotificationManager
    private var started = false

    override fun onCreate() {
        super.onCreate()
        manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.media_notice_channel), NotificationManager.IMPORTANCE_LOW))
    }

    private fun notification(job: MediaJob?, style: ProgressStyle): Notification {
        val tap = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val title = getString(R.string.media_notice_running)
        val progress = job?.progress
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText(job?.source?.name)
            .setContentIntent(tap)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (Build.VERSION.SDK_INT >= 36 && style == ProgressStyle.LIVE && job != null && manager.canPostPromotedNotifications()) {
            val progressStyle = NotificationCompat.ProgressStyle()
                .addProgressSegment(NotificationCompat.ProgressStyle.Segment(100))
                .setProgressIndeterminate(progress == null)
            if (progress != null) {
                progressStyle.setProgress(progress)
                builder.setShortCriticalText("$progress%")
            }
            builder.setStyle(progressStyle).setRequestPromotedOngoing(true)
        } else {
            builder.setProgress(100, progress ?: 0, progress == null)
        }
        return builder.build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!started) {
            val type = if (Build.VERSION.SDK_INT >= 35) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING else
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
            started = runCatching {
                val notification = notification(null, ProgressStyle.NORMAL)
                if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION, notification, type)
                else startForeground(NOTIFICATION, notification)
            }.onFailure { android.util.Log.w("MediaRuntime", "Could not start media processing service", it) }.isSuccess
            if (!started) {
                runtime.serviceStopped()
                stopSelf()
                return START_NOT_STICKY
            }
            runtime.serviceStarted()
            scope.launch {
                runtime.jobs.combine(runtime.preferences) { jobs, settings ->
                    jobs.firstOrNull { it.status == JobStatus.RUNNING } to settings.notificationStyle
                }.distinctUntilChanged().collect { (job, style) ->
                    if (job != null) manager.notify(NOTIFICATION, notification(job, style))
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        runtime.interruptActive()
        stopSelf(startId)
    }

    override fun onDestroy() {
        scope.cancel()
        runtime.serviceStopped()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val CHANNEL = "media_processing"
        const val NOTIFICATION = 1001
    }
}
