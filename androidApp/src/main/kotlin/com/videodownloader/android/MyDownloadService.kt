package com.videodownloader.android

import android.app.Notification
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import com.videodownloader.android.R

class MyDownloadService : DownloadService(
    FOREGROUND_NOTIFICATION_ID,
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    DOWNLOAD_CHANNEL_ID,
    R.string.download_channel_name,
    R.string.download_channel_description,
) {
    companion object {
        private const val FOREGROUND_NOTIFICATION_ID = 1
        private const val DOWNLOAD_CHANNEL_ID = "download_channel"
        private const val JOB_ID = 1
    }

    override fun getDownloadManager(): DownloadManager {
        val downloadManager = DownloadUtil.getDownloadManager(this)
        val notificationHelper = DownloadUtil.getDownloadNotificationHelper(this)
        downloadManager.addListener(
            TerminalStateNotificationHelper(
                context = this,
                notificationHelper = notificationHelper,
                firstNotificationId = FOREGROUND_NOTIFICATION_ID + 1,
            )
        )
        return downloadManager
    }

    override fun getScheduler(): Scheduler? =
        if (android.os.Build.VERSION.SDK_INT < 31) PlatformScheduler(this, JOB_ID) else null

    override fun getForegroundNotification(
        downloads: MutableList<Download>,
        notMetRequirements: Int,
    ): Notification = DownloadUtil.getDownloadNotificationHelper(this)
        .buildProgressNotification(
            this,
            android.R.drawable.stat_sys_download,
            null,
            if (downloads.isEmpty()) null else buildContentText(downloads),
            downloads,
            notMetRequirements,
        )

    private fun buildContentText(downloads: List<Download>): String {
        val downloadingCount = downloads.count { it.state == Download.STATE_DOWNLOADING }
        val queuedCount = downloads.count { it.state == Download.STATE_QUEUED }
        return "Downloading: $downloadingCount • Queued: $queuedCount"
    }
}

class TerminalStateNotificationHelper(
    private val context: android.content.Context,
    private val notificationHelper: DownloadNotificationHelper,
    private val firstNotificationId: Int,
) : DownloadManager.Listener {

    private var nextNotificationId = firstNotificationId

    override fun onDownloadChanged(
        downloadManager: DownloadManager,
        download: Download,
        finalException: Exception?,
    ) {
        val notification = when (download.state) {
            Download.STATE_COMPLETED -> notificationHelper.buildDownloadCompletedNotification(
                context,
                android.R.drawable.stat_sys_download_done,
                null,
                androidx.media3.common.util.Util.fromUtf8Bytes(download.request.data),
            )
            Download.STATE_FAILED -> notificationHelper.buildDownloadFailedNotification(
                context,
                android.R.drawable.stat_notify_error,
                null,
                androidx.media3.common.util.Util.fromUtf8Bytes(download.request.data),
            )
            else -> return
        }
        androidx.core.app.NotificationManagerCompat.from(context)
            .notify(nextNotificationId++, notification)
    }
}
