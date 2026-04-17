package com.videodownloader.android

import android.content.Context
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService

object DownloadStarter {

    fun startProgressiveDownload(
        context: Context,
        videoUrl: String,
        videoId: String,
        videoTitle: String,
        serviceClass: Class<out DownloadService>,
    ) {
        val downloadRequest = DownloadRequest.Builder(videoId, android.net.Uri.parse(videoUrl))
            .setData(videoTitle.toByteArray(Charsets.UTF_8))
            .build()
        DownloadService.sendAddDownload(context, serviceClass, downloadRequest, false)
    }

    fun removeDownload(context: Context, videoId: String, serviceClass: Class<out DownloadService>) {
        DownloadService.sendRemoveDownload(context, serviceClass, videoId, false)
    }

    fun removeAllDownloads(context: Context, serviceClass: Class<out DownloadService>) {
        DownloadService.sendRemoveAllDownloads(context, serviceClass, false)
    }

    fun pauseDownload(context: Context, videoId: String, serviceClass: Class<out DownloadService>) {
        DownloadService.sendSetStopReason(context, serviceClass, videoId, 1, false)
    }

    fun resumeDownload(context: Context, videoId: String, serviceClass: Class<out DownloadService>) {
        DownloadService.sendSetStopReason(
            context, serviceClass, videoId, Download.STOP_REASON_NONE, false
        )
    }

    fun pauseAllDownloads(context: Context, serviceClass: Class<out DownloadService>) {
        DownloadService.sendPauseDownloads(context, serviceClass, false)
    }

    fun resumeAllDownloads(context: Context, serviceClass: Class<out DownloadService>) {
        DownloadService.sendResumeDownloads(context, serviceClass, false)
    }
}
