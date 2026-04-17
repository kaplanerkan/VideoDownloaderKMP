package com.videodownloader.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.videodownloader.android.DownloadStarter
import com.videodownloader.model.DownloadState
import com.videodownloader.repository.DownloadRepository

@Composable
fun DownloadButton(
    videoId: String,
    videoUrl: String,
    videoTitle: String,
    modifier: Modifier = Modifier,
    repository: DownloadRepository,
    onShowQualityPicker: () -> Unit = {},
) {
    val download by repository.getDownloadFlow(videoId).collectAsState(initial = null)
    val progress by repository.getDownloadProgressFlow(videoId).collectAsState(initial = null)
    val context = LocalContext.current
    var showDeleteConfirm by remember { mutableStateOf(false) }

    when (download?.state) {
        null -> IconButton(onClick = onShowQualityPicker, modifier = modifier) {
            Icon(Icons.Default.CloudDownload, contentDescription = "Download")
        }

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
            IconButton(onClick = { DownloadStarter.pauseDownload(context, videoId, com.videodownloader.android.MyDownloadService::class.java) }) {
                Icon(Icons.Default.Pause, contentDescription = "Pause", modifier = Modifier.size(20.dp))
            }
        }

        DownloadState.PAUSED -> IconButton(
            onClick = { DownloadStarter.resumeDownload(context, videoId, com.videodownloader.android.MyDownloadService::class.java) },
            modifier = modifier,
        ) { Icon(Icons.Default.PlayArrow, contentDescription = "Resume") }

        DownloadState.QUEUED -> Box(
            modifier = modifier.size(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Schedule,
                contentDescription = "Queued",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        DownloadState.COMPLETED -> IconButton(
            onClick = { showDeleteConfirm = true },
            modifier = modifier,
        ) {
            Icon(
                Icons.Default.Done,
                contentDescription = "Downloaded – tap to delete",
                tint = MaterialTheme.colorScheme.primary,
            )
        }

        DownloadState.FAILED -> IconButton(onClick = onShowQualityPicker, modifier = modifier) {
            Icon(
                Icons.Default.ErrorOutline,
                contentDescription = "Failed – tap to retry",
                tint = MaterialTheme.colorScheme.error,
            )
        }

        else -> {}
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete download?") },
            text = { Text("Remove \"$videoTitle\" from your device?") },
            confirmButton = {
                TextButton(onClick = {
                    DownloadStarter.removeDownload(context, videoId, com.videodownloader.android.MyDownloadService::class.java)
                    showDeleteConfirm = false
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }
}
