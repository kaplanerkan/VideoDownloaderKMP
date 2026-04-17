package com.videodownloader.repository

import android.content.Context
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import com.videodownloader.android.DownloadStarter
import com.videodownloader.android.DownloadUtil
import com.videodownloader.android.HlsDownloadPreparer
import com.videodownloader.android.StorageAnalyzer
import com.videodownloader.model.DownloadItem
import com.videodownloader.model.DownloadProgress
import com.videodownloader.model.DownloadState
import com.videodownloader.model.QualityOption
import com.videodownloader.model.StorageStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

class AndroidDownloadRepository(
    private val context: Context,
    private val serviceClass: Class<out DownloadService>,
) : DownloadRepository {

    private val downloadManager: DownloadManager
        get() = DownloadUtil.getDownloadManager(context)

    override fun getAllDownloadsFlow(): Flow<List<DownloadProgress>> = callbackFlow {
        trySend(loadCurrentDownloads())

        val listener = object : DownloadManager.Listener {
            override fun onInitialized(downloadManager: DownloadManager) {
                trySend(loadCurrentDownloads())
            }
            override fun onDownloadChanged(
                downloadManager: DownloadManager,
                download: Download,
                finalException: Exception?,
            ) { trySend(loadCurrentDownloads()) }

            override fun onDownloadRemoved(
                downloadManager: DownloadManager,
                download: Download,
            ) { trySend(loadCurrentDownloads()) }
        }
        downloadManager.addListener(listener)
        awaitClose { downloadManager.removeListener(listener) }
    }.flowOn(Dispatchers.IO)

    override fun getDownloadFlow(videoId: String): Flow<DownloadProgress?> = callbackFlow {
        trySend(getDownload(videoId))
        val listener = object : DownloadManager.Listener {
            override fun onDownloadChanged(
                downloadManager: DownloadManager,
                download: Download,
                finalException: Exception?,
            ) { if (download.request.id == videoId) trySend(download.toProgress()) }

            override fun onDownloadRemoved(
                downloadManager: DownloadManager,
                download: Download,
            ) { if (download.request.id == videoId) trySend(null) }
        }
        downloadManager.addListener(listener)
        awaitClose { downloadManager.removeListener(listener) }
    }.flowOn(Dispatchers.IO)

    override fun getDownloadProgressFlow(videoId: String): Flow<DownloadProgress?> = flow {
        while (true) {
            val download = getDownload(videoId)
            emit(download)
            if (download?.state != DownloadState.DOWNLOADING) break
            delay(500)
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun startProgressiveDownload(item: DownloadItem) {
        DownloadStarter.startProgressiveDownload(context, item.url, item.id, item.title, serviceClass)
    }

    override suspend fun startHlsDownload(item: DownloadItem, quality: QualityOption) {
        suspendCoroutine { cont ->
            HlsDownloadPreparer(context, serviceClass).prepareDownload(
                videoUrl = item.url,
                videoId = item.id,
                videoTitle = item.title,
                onReady = { helper, _ ->
                    HlsDownloadPreparer(context, serviceClass).startDownload(helper, item.id, item.title, quality)
                    cont.resume(Unit)
                },
                onError = { cont.resumeWithException(it) },
            )
        }
    }

    override suspend fun prepareHlsQualities(item: DownloadItem): List<QualityOption> =
        suspendCoroutine { cont ->
            HlsDownloadPreparer(context, serviceClass).prepareDownload(
                videoUrl = item.url,
                videoId = item.id,
                videoTitle = item.title,
                onReady = { helper, qualities ->
                    helper.release()
                    cont.resume(qualities)
                },
                onError = { cont.resumeWithException(it) },
            )
        }

    override suspend fun pauseDownload(videoId: String) =
        DownloadStarter.pauseDownload(context, videoId, serviceClass)

    override suspend fun resumeDownload(videoId: String) =
        DownloadStarter.resumeDownload(context, videoId, serviceClass)

    override suspend fun removeDownload(videoId: String) =
        DownloadStarter.removeDownload(context, videoId, serviceClass)

    override suspend fun pauseAllDownloads() = DownloadStarter.pauseAllDownloads(context, serviceClass)

    override suspend fun resumeAllDownloads() = DownloadStarter.resumeAllDownloads(context, serviceClass)

    override suspend fun removeAllDownloads() = DownloadStarter.removeAllDownloads(context, serviceClass)

    override fun isDownloaded(videoId: String): Boolean =
        downloadManager.downloadIndex.getDownload(videoId)?.state == Download.STATE_COMPLETED

    override fun getDownloadedBytes(): Long {
        val cursor = downloadManager.downloadIndex.getDownloads()
        var total = 0L
        while (cursor.moveToNext()) total += cursor.download.bytesDownloaded
        cursor.close()
        return total
    }

    override suspend fun getStorageStats(): StorageStats =
        StorageAnalyzer(context, serviceClass).analyze()

    override suspend fun enforceStorageLimit(maxBytes: Long) =
        StorageAnalyzer(context, serviceClass).enforceStorageLimit(maxBytes)

    private fun loadCurrentDownloads(): List<DownloadProgress> {
        val cursor = downloadManager.downloadIndex.getDownloads()
        val downloads = mutableListOf<DownloadProgress>()
        while (cursor.moveToNext()) downloads.add(cursor.download.toProgress())
        cursor.close()
        return downloads
    }

    private fun getDownload(videoId: String): DownloadProgress? =
        downloadManager.downloadIndex.getDownload(videoId)?.toProgress()

    private fun Download.toProgress() = DownloadProgress(
        videoId = request.id,
        state = state.toDownloadState(),
        percentDownloaded = percentDownloaded,
        bytesDownloaded = bytesDownloaded,
        contentLength = contentLength,
    )

    private fun Int.toDownloadState(): DownloadState = when (this) {
        Download.STATE_QUEUED -> DownloadState.QUEUED
        Download.STATE_DOWNLOADING -> DownloadState.DOWNLOADING
        Download.STATE_STOPPED -> DownloadState.PAUSED
        Download.STATE_COMPLETED -> DownloadState.COMPLETED
        Download.STATE_FAILED -> DownloadState.FAILED
        Download.STATE_REMOVING -> DownloadState.REMOVING
        Download.STATE_RESTARTING -> DownloadState.RESTARTING
        else -> DownloadState.UNKNOWN
    }
}
