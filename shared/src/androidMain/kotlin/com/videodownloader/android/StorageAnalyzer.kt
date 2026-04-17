package com.videodownloader.android

import android.content.Context
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadService
import com.videodownloader.model.DownloadStats
import com.videodownloader.model.StorageStats

class StorageAnalyzer(
    private val context: Context,
    private val serviceClass: Class<out DownloadService>,
) {

    fun analyze(): StorageStats {
        val downloadManager = DownloadUtil.getDownloadManager(context)
        val cursor = downloadManager.downloadIndex.getDownloads()
        val allDownloads = mutableListOf<DownloadStats>()

        while (cursor.moveToNext()) {
            val d = cursor.download
            if (d.state == Download.STATE_COMPLETED) {
                allDownloads.add(
                    DownloadStats(
                        videoId = d.request.id,
                        title = Util.fromUtf8Bytes(d.request.data),
                        bytes = d.bytesDownloaded,
                        completedAt = d.updateTimeMs,
                    )
                )
            }
        }
        cursor.close()

        val totalBytes = allDownloads.sumOf { it.bytes }
        val downloadDir = DownloadUtil.getDownloadDirectory(context)
        val availableBytes = downloadDir.usableSpace

        return StorageStats(
            totalDownloads = allDownloads.size,
            totalBytes = totalBytes,
            availableBytes = availableBytes,
            largestDownloads = allDownloads.sortedByDescending { it.bytes }.take(5),
            oldestDownloads = allDownloads.sortedBy { it.completedAt }.take(5),
        )
    }

    fun enforceStorageLimit(maxBytes: Long) {
        val stats = analyze()
        if (stats.totalBytes <= maxBytes) return
        var bytesToFree = stats.totalBytes - maxBytes
        for (download in stats.oldestDownloads) {
            if (bytesToFree <= 0) break
            DownloadStarter.removeDownload(context, download.videoId, serviceClass)
            bytesToFree -= download.bytes
        }
    }
}
