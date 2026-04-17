package com.videodownloader.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.videodownloader.android.HlsDownloadPreparer
import com.videodownloader.model.DownloadItem
import com.videodownloader.model.QualityOption

@Composable
fun DownloadQualityPickerDialog(
    item: DownloadItem,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var qualities by remember { mutableStateOf<List<QualityOption>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var downloadHelper by remember { mutableStateOf<androidx.media3.exoplayer.offline.DownloadHelper?>(null) }

    LaunchedEffect(item.url) {
        val preparer = HlsDownloadPreparer(context, com.videodownloader.android.MyDownloadService::class.java)
        preparer.prepareDownload(
            videoUrl = item.url,
            videoId = item.id,
            videoTitle = item.title,
            onReady = { helper, options ->
                downloadHelper = helper
                qualities = options
                loading = false
            },
            onError = { e ->
                error = e.message
                loading = false
            },
        )
    }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { downloadHelper?.release() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Download Quality") },
        text = {
            when {
                loading -> Box(
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(16.dp))
                        Text("Analyzing video...", style = MaterialTheme.typography.bodySmall)
                    }
                }
                error != null -> Text("Failed: $error", color = MaterialTheme.colorScheme.error)
                else -> Column {
                    Text(
                        "Choose download quality. Higher quality uses more storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    qualities.forEach { quality ->
                        QualityOptionRow(quality = quality) {
                            downloadHelper?.let { helper ->
                                HlsDownloadPreparer(context, com.videodownloader.android.MyDownloadService::class.java).startDownload(
                                    helper, item.id, item.title, quality,
                                )
                            }
                            onDismiss()
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun QualityOptionRow(quality: QualityOption, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(quality.label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
            Text(quality.sizeLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.CloudDownload, contentDescription = "Download", tint = MaterialTheme.colorScheme.primary)
    }
}
