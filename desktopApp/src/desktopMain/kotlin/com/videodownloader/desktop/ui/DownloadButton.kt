package com.videodownloader.desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.videodownloader.model.DownloadItem
import com.videodownloader.model.DownloadState
import com.videodownloader.repository.DownloadRepository
import kotlinx.coroutines.launch

@Composable
fun DesktopDownloadButton(
    item: DownloadItem,
    modifier: Modifier = Modifier,
    repository: DownloadRepository,
) {
    val download by repository.getDownloadFlow(item.id).collectAsState(initial = null)
    val progress by repository.getDownloadProgressFlow(item.id).collectAsState(initial = null)
    val scope = rememberCoroutineScope()

    when (download?.state) {
        null -> IconButton(
            onClick = { scope.launch { repository.startProgressiveDownload(item) } },
            modifier = modifier,
        ) { Icon(Icons.Default.CloudDownload, contentDescription = "Download") }

        DownloadState.DOWNLOADING -> Box(
            modifier = modifier.size(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                progress = { (progress?.percentDownloaded ?: 0f) / 100f },
                modifier = Modifier.size(40.dp),
                strokeWidth = 3.dp,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            IconButton(onClick = { scope.launch { repository.pauseDownload(item.id) } }) {
                Icon(Icons.Default.Pause, contentDescription = "Pause", modifier = Modifier.size(20.dp))
            }
        }

        DownloadState.PAUSED -> IconButton(
            onClick = { scope.launch { repository.resumeDownload(item.id) } },
            modifier = modifier,
        ) { Icon(Icons.Default.PlayArrow, contentDescription = "Resume") }

        DownloadState.QUEUED -> Box(
            modifier = modifier.size(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Schedule, contentDescription = "Queued", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        DownloadState.COMPLETED -> IconButton(
            onClick = { scope.launch { repository.removeDownload(item.id) } },
            modifier = modifier,
        ) {
            Icon(Icons.Default.Done, contentDescription = "Downloaded – click to delete", tint = MaterialTheme.colorScheme.primary)
        }

        DownloadState.FAILED -> IconButton(
            onClick = { scope.launch { repository.startProgressiveDownload(item) } },
            modifier = modifier,
        ) {
            Icon(Icons.Default.ErrorOutline, contentDescription = "Failed – click to retry", tint = MaterialTheme.colorScheme.error)
        }

        else -> {}
    }
}
