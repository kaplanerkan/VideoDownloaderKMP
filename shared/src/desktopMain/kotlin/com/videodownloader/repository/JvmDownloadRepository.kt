package com.videodownloader.repository

import com.videodownloader.model.DownloadItem
import com.videodownloader.model.DownloadProgress
import com.videodownloader.model.DownloadState
import com.videodownloader.model.DownloadStats
import com.videodownloader.model.QualityOption
import com.videodownloader.model.StorageStats
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths

class JvmDownloadRepository(
    private val downloadDir: File = File(System.getProperty("user.home"), "VideoDownloads"),
) : DownloadRepository {

    private val client = HttpClient(CIO) {
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000
            requestTimeoutMillis = Long.MAX_VALUE
        }
    }

    private val progressMap = mutableMapOf<String, MutableStateFlow<DownloadProgress?>>()
    private val allDownloadsFlow = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())

    init { downloadDir.mkdirs() }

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
        updateProgress(DownloadProgress(item.id, DownloadState.QUEUED, 0f, 0L, 0L))
        withContext(Dispatchers.IO) {
            val file = File(downloadDir, "${item.id}.mp4")
            runCatching {
                client.prepareGet(item.url).execute { response ->
                    val contentLength = response.headers["Content-Length"]?.toLongOrNull() ?: -1L
                    val channel = response.bodyAsChannel()
                    val buffer = ByteArray(8 * 1024)
                    var bytesRead = 0L
                    file.outputStream().use { out ->
                        while (!channel.isClosedForRead) {
                            val read = channel.readAvailable(buffer)
                            if (read <= 0) continue
                            out.write(buffer, 0, read)
                            bytesRead += read
                            val percent = if (contentLength > 0) (bytesRead * 100f / contentLength) else 0f
                            updateProgress(DownloadProgress(item.id, DownloadState.DOWNLOADING, percent, bytesRead, contentLength))
                        }
                    }
                    updateProgress(DownloadProgress(item.id, DownloadState.COMPLETED, 100f, bytesRead, bytesRead))
                }
            }.onFailure {
                updateProgress(DownloadProgress(item.id, DownloadState.FAILED, 0f, 0L, 0L))
                file.delete()
            }
        }
    }

    override suspend fun startHlsDownload(item: DownloadItem, quality: QualityOption) {
        startProgressiveDownload(item)
    }

    override suspend fun prepareHlsQualities(item: DownloadItem): List<QualityOption> = emptyList()

    override suspend fun pauseDownload(videoId: String) {
        val current = getOrCreateProgress(videoId).value ?: return
        updateProgress(current.copy(state = DownloadState.PAUSED))
    }

    override suspend fun resumeDownload(videoId: String) {
        val current = getOrCreateProgress(videoId).value ?: return
        updateProgress(current.copy(state = DownloadState.QUEUED))
    }

    override suspend fun removeDownload(videoId: String) {
        updateProgress(DownloadProgress(videoId, DownloadState.REMOVING, 0f, 0L, 0L))
        withContext(Dispatchers.IO) {
            downloadDir.listFiles { f -> f.nameWithoutExtension == videoId }?.forEach { it.delete() }
        }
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

    override fun isDownloaded(videoId: String): Boolean =
        downloadDir.listFiles { f -> f.nameWithoutExtension == videoId }?.isNotEmpty() == true

    override fun getDownloadedBytes(): Long =
        downloadDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    override suspend fun getStorageStats(): StorageStats = withContext(Dispatchers.IO) {
        val files = downloadDir.listFiles()?.filter { it.isFile } ?: emptyList()
        val stats = files.map { f ->
            DownloadStats(
                videoId = f.nameWithoutExtension,
                title = f.nameWithoutExtension,
                bytes = f.length(),
                completedAt = f.lastModified(),
            )
        }
        val available = downloadDir.usableSpace
        StorageStats(
            totalDownloads = stats.size,
            totalBytes = stats.sumOf { it.bytes },
            availableBytes = available,
            largestDownloads = stats.sortedByDescending { it.bytes }.take(5),
            oldestDownloads = stats.sortedBy { it.completedAt }.take(5),
        )
    }

    override suspend fun enforceStorageLimit(maxBytes: Long) {
        val stats = getStorageStats()
        if (stats.totalBytes <= maxBytes) return
        var bytesToFree = stats.totalBytes - maxBytes
        for (download in stats.oldestDownloads) {
            if (bytesToFree <= 0) break
            removeDownload(download.videoId)
            bytesToFree -= download.bytes
        }
    }
}
