package com.videodownloader.repository

import com.videodownloader.model.DownloadItem
import com.videodownloader.model.DownloadProgress
import com.videodownloader.model.DownloadState
import com.videodownloader.model.QualityOption
import com.videodownloader.model.StorageStats
import kotlinx.coroutines.flow.Flow

interface DownloadRepository {

    fun getAllDownloadsFlow(): Flow<List<DownloadProgress>>

    fun getDownloadFlow(videoId: String): Flow<DownloadProgress?>

    fun getDownloadProgressFlow(videoId: String): Flow<DownloadProgress?>

    suspend fun startProgressiveDownload(item: DownloadItem)

    suspend fun startHlsDownload(item: DownloadItem, quality: QualityOption)

    suspend fun prepareHlsQualities(item: DownloadItem): List<QualityOption>

    suspend fun pauseDownload(videoId: String)

    suspend fun resumeDownload(videoId: String)

    suspend fun removeDownload(videoId: String)

    suspend fun pauseAllDownloads()

    suspend fun resumeAllDownloads()

    suspend fun removeAllDownloads()

    fun isDownloaded(videoId: String): Boolean

    fun getDownloadedBytes(): Long

    suspend fun getStorageStats(): StorageStats

    suspend fun enforceStorageLimit(maxBytes: Long)
}
