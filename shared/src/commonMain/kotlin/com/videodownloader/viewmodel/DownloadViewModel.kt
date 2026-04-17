package com.videodownloader.viewmodel

import com.videodownloader.model.DownloadItem
import com.videodownloader.model.DownloadProgress
import com.videodownloader.model.QualityOption
import com.videodownloader.repository.DownloadRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DownloadViewModel(private val repository: DownloadRepository) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val allDownloads: StateFlow<List<DownloadProgress>> = repository
        .getAllDownloadsFlow()
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiEvent = MutableStateFlow<DownloadUiEvent?>(null)
    val uiEvent: StateFlow<DownloadUiEvent?> = _uiEvent.asStateFlow()

    private val _qualityOptions = MutableStateFlow<List<QualityOption>>(emptyList())
    val qualityOptions: StateFlow<List<QualityOption>> = _qualityOptions.asStateFlow()

    private val _isLoadingQualities = MutableStateFlow(false)
    val isLoadingQualities: StateFlow<Boolean> = _isLoadingQualities.asStateFlow()

    fun startProgressiveDownload(item: DownloadItem) {
        scope.launch {
            runCatching { repository.startProgressiveDownload(item) }
                .onFailure { _uiEvent.value = DownloadUiEvent.Error(it.message ?: "Download failed") }
        }
    }

    fun loadQualities(item: DownloadItem) {
        scope.launch {
            _isLoadingQualities.value = true
            runCatching { repository.prepareHlsQualities(item) }
                .onSuccess { _qualityOptions.value = it }
                .onFailure { _uiEvent.value = DownloadUiEvent.Error(it.message ?: "Failed to load qualities") }
            _isLoadingQualities.value = false
        }
    }

    fun startHlsDownload(item: DownloadItem, quality: QualityOption) {
        scope.launch {
            runCatching { repository.startHlsDownload(item, quality) }
                .onFailure { _uiEvent.value = DownloadUiEvent.Error(it.message ?: "Download failed") }
        }
    }

    fun pauseDownload(videoId: String) { scope.launch { repository.pauseDownload(videoId) } }
    fun resumeDownload(videoId: String) { scope.launch { repository.resumeDownload(videoId) } }
    fun removeDownload(videoId: String) { scope.launch { repository.removeDownload(videoId) } }
    fun pauseAllDownloads() { scope.launch { repository.pauseAllDownloads() } }
    fun resumeAllDownloads() { scope.launch { repository.resumeAllDownloads() } }
    fun removeAllDownloads() { scope.launch { repository.removeAllDownloads() } }

    fun getDownloadFlow(videoId: String) = repository.getDownloadFlow(videoId)
    fun getProgressFlow(videoId: String) = repository.getDownloadProgressFlow(videoId)

    fun isDownloaded(videoId: String) = repository.isDownloaded(videoId)

    fun consumeEvent() { _uiEvent.value = null }

    fun onCleared() { scope.cancel() }
}

sealed class DownloadUiEvent {
    data class Error(val message: String) : DownloadUiEvent()
    data object ShowQualityPicker : DownloadUiEvent()
}
