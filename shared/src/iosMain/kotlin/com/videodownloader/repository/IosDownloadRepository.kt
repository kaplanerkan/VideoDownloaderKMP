package com.videodownloader.repository

import com.videodownloader.model.DownloadItem
import com.videodownloader.model.DownloadProgress
import com.videodownloader.model.DownloadState
import com.videodownloader.model.DownloadStats
import com.videodownloader.model.QualityOption
import com.videodownloader.model.StorageStats
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDownloadDelegateProtocol
import platform.Foundation.NSURLSessionDownloadTask
import platform.Foundation.NSURLSessionTask
import platform.Foundation.NSUserDomainMask
import platform.darwin.NSObject

@OptIn(ExperimentalForeignApi::class)
class IosDownloadRepository : DownloadRepository {

    private val progressMap = mutableMapOf<String, MutableStateFlow<DownloadProgress?>>()
    private val allDownloadsFlow = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    private val taskToVideoId = mutableMapOf<NSURLSessionDownloadTask, String>()

    private val downloadDir: NSURL by lazy {
        val docs = NSFileManager.defaultManager.URLsForDirectory(
            NSDocumentDirectory, NSUserDomainMask
        ).last() as NSURL
        docs.URLByAppendingPathComponent("downloads")!!.also {
            NSFileManager.defaultManager.createDirectoryAtURL(it, true, null, null)
        }
    }

    private val session: NSURLSession by lazy {
        val config = NSURLSessionConfiguration.backgroundSessionConfigurationWithIdentifier(
            "com.videodownloader.background"
        )
        config.discretionary = false
        config.sessionSendsLaunchEvents = true
        NSURLSession.sessionWithConfiguration(config, delegate = Delegate(), delegateQueue = null)
    }

    private fun getOrCreateProgress(videoId: String): MutableStateFlow<DownloadProgress?> =
        progressMap.getOrPut(videoId) { MutableStateFlow(null) }

    private fun updateProgress(progress: DownloadProgress) {
        getOrCreateProgress(progress.videoId).value = progress
        allDownloadsFlow.value = allDownloadsFlow.value + (progress.videoId to progress)
    }

    override fun getAllDownloadsFlow(): Flow<List<DownloadProgress>> =
        allDownloadsFlow.map { it.values.toList() }

    override fun getDownloadFlow(videoId: String): Flow<DownloadProgress?> =
        getOrCreateProgress(videoId).asStateFlow()

    override fun getDownloadProgressFlow(videoId: String): Flow<DownloadProgress?> =
        getOrCreateProgress(videoId).asStateFlow()

    override suspend fun startProgressiveDownload(item: DownloadItem) {
        val url = NSURL.URLWithString(item.url) ?: return
        val request = NSURLRequest.requestWithURL(url)
        updateProgress(DownloadProgress(item.id, DownloadState.QUEUED, 0f, 0L, 0L))
        val task = session.downloadTaskWithRequest(request)
        taskToVideoId[task] = item.id
        task.resume()
    }

    override suspend fun startHlsDownload(item: DownloadItem, quality: QualityOption) {
        startProgressiveDownload(item)
    }

    override suspend fun prepareHlsQualities(item: DownloadItem): List<QualityOption> = emptyList()

    override suspend fun pauseDownload(videoId: String) {
        taskToVideoId.entries.find { it.value == videoId }?.key?.suspend()
        val current = getOrCreateProgress(videoId).value ?: return
        updateProgress(current.copy(state = DownloadState.PAUSED))
    }

    override suspend fun resumeDownload(videoId: String) {
        taskToVideoId.entries.find { it.value == videoId }?.key?.resume()
        val current = getOrCreateProgress(videoId).value ?: return
        updateProgress(current.copy(state = DownloadState.DOWNLOADING))
    }

    override suspend fun removeDownload(videoId: String) {
        taskToVideoId.entries.find { it.value == videoId }?.key?.cancel()
        val file = downloadDir.URLByAppendingPathComponent("$videoId.mp4")
        if (file != null) NSFileManager.defaultManager.removeItemAtURL(file, null)
        progressMap.remove(videoId)
        allDownloadsFlow.value = allDownloadsFlow.value - videoId
    }

    override suspend fun pauseAllDownloads() {
        allDownloadsFlow.value.keys.forEach { pauseDownload(it) }
    }

    override suspend fun resumeAllDownloads() {
        allDownloadsFlow.value.keys.forEach { resumeDownload(it) }
    }

    override suspend fun removeAllDownloads() {
        allDownloadsFlow.value.keys.toList().forEach { removeDownload(it) }
    }

    override fun isDownloaded(videoId: String): Boolean {
        val file = downloadDir.URLByAppendingPathComponent("$videoId.mp4") ?: return false
        return NSFileManager.defaultManager.fileExistsAtPath(file.path ?: return false)
    }

    override fun getDownloadedBytes(): Long {
        val enumerator = NSFileManager.defaultManager
            .enumeratorAtURL(downloadDir, null, 0uL, null) ?: return 0L
        var total = 0L
        while (true) {
            val url = enumerator.nextObject() as? NSURL ?: break
            val path = url.path ?: continue
            val attrs = NSFileManager.defaultManager.attributesOfItemAtPath(path, null)
            total += (attrs?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L
        }
        return total
    }

    override suspend fun getStorageStats(): StorageStats {
        val contents = NSFileManager.defaultManager
            .contentsOfDirectoryAtURL(downloadDir, null, 0uL, null)
            ?: emptyList<Any>()
        val stats = contents.mapNotNull { it as? NSURL }.mapNotNull { url ->
            val path = url.path ?: return@mapNotNull null
            val attrs = NSFileManager.defaultManager.attributesOfItemAtPath(path, null)
            val size = (attrs?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L
            val modifiedMs = ((attrs?.get(NSFileModificationDate) as? NSDate)
                ?.timeIntervalSinceReferenceDate
                ?.let { ((it + 978307200.0) * 1000).toLong() }) ?: 0L
            DownloadStats(
                videoId = url.lastPathComponent?.removeSuffix(".mp4") ?: "",
                title = url.lastPathComponent?.removeSuffix(".mp4") ?: "",
                bytes = size,
                completedAt = modifiedMs,
            )
        }
        return StorageStats(
            totalDownloads = stats.size,
            totalBytes = stats.sumOf { it.bytes },
            availableBytes = 0L,
            largestDownloads = stats.sortedByDescending { it.bytes }.take(5),
            oldestDownloads = stats.sortedBy { it.completedAt }.take(5),
        )
    }

    override suspend fun enforceStorageLimit(maxBytes: Long) {
        val s = getStorageStats()
        if (s.totalBytes <= maxBytes) return
        var toFree = s.totalBytes - maxBytes
        for (d in s.oldestDownloads) {
            if (toFree <= 0) break
            removeDownload(d.videoId)
            toFree -= d.bytes
        }
    }

    private inner class Delegate : NSObject(), NSURLSessionDownloadDelegateProtocol {

        override fun URLSession(
            session: NSURLSession,
            downloadTask: NSURLSessionDownloadTask,
            didWriteData: Long,
            totalBytesWritten: Long,
            totalBytesExpectedToWrite: Long,
        ) {
            val videoId = taskToVideoId[downloadTask] ?: return
            val percent = if (totalBytesExpectedToWrite > 0)
                totalBytesWritten * 100f / totalBytesExpectedToWrite else 0f
            updateProgress(DownloadProgress(videoId, DownloadState.DOWNLOADING, percent, totalBytesWritten, totalBytesExpectedToWrite))
        }

        override fun URLSession(
            session: NSURLSession,
            downloadTask: NSURLSessionDownloadTask,
            didFinishDownloadingToURL: NSURL,
        ) {
            val videoId = taskToVideoId[downloadTask] ?: return
            val dest = downloadDir.URLByAppendingPathComponent("$videoId.mp4")
            if (dest != null) {
                NSFileManager.defaultManager.moveItemAtURL(didFinishDownloadingToURL, toURL = dest, error = null)
            }
            val bytes = downloadTask.countOfBytesReceived
            updateProgress(DownloadProgress(videoId, DownloadState.COMPLETED, 100f, bytes, bytes))
            taskToVideoId.remove(downloadTask)
        }

        override fun URLSession(
            session: NSURLSession,
            task: NSURLSessionTask,
            didCompleteWithError: platform.Foundation.NSError?,
        ) {
            val downloadTask = task as? NSURLSessionDownloadTask ?: return
            val videoId = taskToVideoId[downloadTask] ?: return
            if (didCompleteWithError != null) {
                updateProgress(DownloadProgress(videoId, DownloadState.FAILED, 0f, 0L, 0L))
                taskToVideoId.remove(downloadTask)
            }
        }
    }
}
