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
import io.ktor.client.request.headers
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class JvmDownloadRepository(
    private val downloadDir: File = File(System.getProperty("user.home"), "VideoDownloads"),
    private val client: HttpClient = defaultClient(),
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DownloadRepository {

    private val progressMap = mutableMapOf<String, MutableStateFlow<DownloadProgress?>>()
    private val allDownloadsFlow = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    private val activeJobs = mutableMapOf<String, Job>()
    private val items = mutableMapOf<String, DownloadItem>()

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
        items[item.id] = item
        val existing = fileFor(item.id).takeIf { it.exists() }?.length() ?: 0L
        launchDownload(item, resumeFromBytes = existing)
    }

    private fun launchDownload(item: DownloadItem, resumeFromBytes: Long) {
        activeJobs[item.id]?.cancel()
        val file = fileFor(item.id)
        updateProgress(
            DownloadProgress(
                videoId = item.id,
                state = DownloadState.QUEUED,
                percentDownloaded = 0f,
                bytesDownloaded = resumeFromBytes,
                contentLength = progressMap[item.id]?.value?.contentLength ?: 0L,
            )
        )
        activeJobs[item.id] = scope.launch(ioDispatcher) {
            try {
                client.prepareGet(item.url) {
                    if (resumeFromBytes > 0) {
                        headers { append("Range", "bytes=$resumeFromBytes-") }
                    }
                }.execute { response ->
                    val headerLen = response.headers["Content-Length"]?.toLongOrNull() ?: -1L
                    val isPartial = response.status == HttpStatusCode.PartialContent
                    val totalSize = when {
                        isPartial && headerLen > 0 -> resumeFromBytes + headerLen
                        headerLen > 0 -> headerLen
                        else -> 0L
                    }
                    val append = isPartial && resumeFromBytes > 0
                    if (!append && file.exists()) file.delete()
                    val channel = response.bodyAsChannel()
                    val buffer = ByteArray(8 * 1024)
                    var bytesRead = if (append) resumeFromBytes else 0L
                    FileOutputStream(file, append).use { out ->
                        while (!channel.isClosedForRead && isActive) {
                            val read = channel.readAvailable(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            out.write(buffer, 0, read)
                            bytesRead += read
                            val percent = if (totalSize > 0) (bytesRead * 100f / totalSize) else 0f
                            updateProgress(
                                DownloadProgress(
                                    videoId = item.id,
                                    state = DownloadState.DOWNLOADING,
                                    percentDownloaded = percent,
                                    bytesDownloaded = bytesRead,
                                    contentLength = totalSize,
                                )
                            )
                        }
                    }
                    if (isActive) {
                        updateProgress(
                            DownloadProgress(
                                videoId = item.id,
                                state = DownloadState.COMPLETED,
                                percentDownloaded = 100f,
                                bytesDownloaded = bytesRead,
                                contentLength = bytesRead,
                            )
                        )
                        activeJobs.remove(item.id)
                    }
                }
            } catch (_: CancellationException) {
                // Pause path — caller already set state to PAUSED; keep partial file for resume
            } catch (_: Throwable) {
                updateProgress(
                    DownloadProgress(
                        videoId = item.id,
                        state = DownloadState.FAILED,
                        percentDownloaded = 0f,
                        bytesDownloaded = 0L,
                        contentLength = 0L,
                    )
                )
                file.delete()
                activeJobs.remove(item.id)
            }
        }
    }

    override suspend fun startHlsDownload(item: DownloadItem, quality: QualityOption) {
        startProgressiveDownload(item)
    }

    override suspend fun prepareHlsQualities(item: DownloadItem): List<QualityOption> = emptyList()

    override suspend fun pauseDownload(videoId: String) {
        val current = getOrCreateProgress(videoId).value ?: return
        activeJobs.remove(videoId)?.cancel()
        updateProgress(current.copy(state = DownloadState.PAUSED))
    }

    override suspend fun resumeDownload(videoId: String) {
        val current = getOrCreateProgress(videoId).value ?: return
        if (current.state != DownloadState.PAUSED) return
        val item = items[videoId] ?: return
        launchDownload(item, resumeFromBytes = current.bytesDownloaded)
    }

    override suspend fun removeDownload(videoId: String) {
        activeJobs.remove(videoId)?.cancel()
        updateProgress(DownloadProgress(videoId, DownloadState.REMOVING, 0f, 0L, 0L))
        withContext(ioDispatcher) {
            downloadDir.listFiles { f -> f.nameWithoutExtension == videoId }?.forEach { it.delete() }
        }
        progressMap.remove(videoId)
        items.remove(videoId)
        allDownloadsFlow.value = allDownloadsFlow.value - videoId
    }

    override suspend fun pauseAllDownloads() {
        allDownloadsFlow.value.keys.toList().forEach { pauseDownload(it) }
    }

    override suspend fun resumeAllDownloads() {
        allDownloadsFlow.value.keys.toList().forEach { resumeDownload(it) }
    }

    override suspend fun removeAllDownloads() {
        allDownloadsFlow.value.keys.toList().forEach { removeDownload(it) }
    }

    override fun isDownloaded(videoId: String): Boolean =
        downloadDir.listFiles { f -> f.nameWithoutExtension == videoId }?.isNotEmpty() == true

    override fun getDownloadedBytes(): Long =
        downloadDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    override suspend fun getStorageStats(): StorageStats = withContext(ioDispatcher) {
        val files = downloadDir.listFiles()?.filter { it.isFile } ?: emptyList()
        val stats = files.map { f ->
            DownloadStats(
                videoId = f.nameWithoutExtension,
                title = f.nameWithoutExtension,
                bytes = f.length(),
                completedAt = f.lastModified(),
            )
        }
        StorageStats(
            totalDownloads = stats.size,
            totalBytes = stats.sumOf { it.bytes },
            availableBytes = downloadDir.usableSpace,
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

    private fun fileFor(videoId: String): File = File(downloadDir, "$videoId.mp4")

    fun getDownloadedFile(videoId: String): File? = fileFor(videoId).takeIf { it.exists() }

    companion object {
        private fun defaultClient(): HttpClient = HttpClient(CIO) {
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                requestTimeoutMillis = Long.MAX_VALUE
            }
        }
    }
}
