package com.videodownloader.viewmodel

import com.videodownloader.model.StorageStats
import com.videodownloader.repository.DownloadRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class StorageViewModel(private val repository: DownloadRepository) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _storageStats = MutableStateFlow<StorageStats?>(null)
    val storageStats: StateFlow<StorageStats?> = _storageStats.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _maxStorageGb = MutableStateFlow(10)
    val maxStorageGb: StateFlow<Int> = _maxStorageGb.asStateFlow()

    fun loadStats() {
        scope.launch(Dispatchers.Default) {
            _isLoading.value = true
            _storageStats.value = runCatching { repository.getStorageStats() }.getOrNull()
            _isLoading.value = false
        }
    }

    fun setMaxStorage(gb: Int) { _maxStorageGb.value = gb }

    fun enforceStorageLimit() {
        scope.launch(Dispatchers.Default) {
            repository.enforceStorageLimit(_maxStorageGb.value * 1_000_000_000L)
            loadStats()
        }
    }

    fun deleteDownload(videoId: String) {
        scope.launch {
            repository.removeDownload(videoId)
            loadStats()
        }
    }
}
