package com.videodownloader.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import com.videodownloader.android.DownloadStarter
import com.videodownloader.model.DownloadState
import com.videodownloader.repository.DownloadRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    onPlayOffline: (String) -> Unit,
    repository: DownloadRepository,
) {
    val downloads by repository.getAllDownloadsFlow().collectAsState(initial = emptyList())
    val context = LocalContext.current

    val totalStorage = remember(downloads) { downloads.sumOf { it.bytesDownloaded } }
    val activeDownloads = downloads.filter { it.state.isActive }
    val completedDownloads = downloads.filter { it.state == DownloadState.COMPLETED }
    val failedDownloads = downloads.filter { it.state == DownloadState.FAILED }

    var menuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Downloads") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (downloads.isNotEmpty()) {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            if (activeDownloads.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Pause all") },
                                    onClick = {
                                        DownloadStarter.pauseAllDownloads(context, com.videodownloader.android.MyDownloadService::class.java)
                                        menuExpanded = false
                                    },
                                    leadingIcon = { Icon(Icons.Default.Pause, null) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Resume all") },
                                    onClick = {
                                        DownloadStarter.resumeAllDownloads(context, com.videodownloader.android.MyDownloadService::class.java)
                                        menuExpanded = false
                                    },
                                    leadingIcon = { Icon(Icons.Default.PlayArrow, null) },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Delete all") },
                                onClick = {
                                    DownloadStarter.removeAllDownloads(context, com.videodownloader.android.MyDownloadService::class.java)
                                    menuExpanded = false
                                },
                                leadingIcon = { Icon(Icons.Default.DeleteForever, null) },
                            )
                        }
                    }
                },
            )
        }
    ) { padding ->
        if (downloads.isEmpty()) {
            EmptyDownloadsState(modifier = Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                item {
                    StorageSummaryCard(
                        totalBytes = totalStorage,
                        downloadCount = completedDownloads.size,
                    )
                }
                if (activeDownloads.isNotEmpty()) {
                    item { SectionHeader("Active", activeDownloads.size) }
                    items(activeDownloads, key = { it.videoId }) { download ->
                        DownloadProgressCard(
                            videoId = download.videoId,
                            videoTitle = download.videoId,
                            videoThumbnailUrl = "",
                            repository = repository,
                        )
                    }
                }
                if (failedDownloads.isNotEmpty()) {
                    item { SectionHeader("Failed", failedDownloads.size) }
                    items(failedDownloads, key = { it.videoId }) { download ->
                        DownloadProgressCard(
                            videoId = download.videoId,
                            videoTitle = download.videoId,
                            videoThumbnailUrl = "",
                            repository = repository,
                        )
                    }
                }
                if (completedDownloads.isNotEmpty()) {
                    item { SectionHeader("Downloaded", completedDownloads.size) }
                    items(completedDownloads, key = { it.videoId }) { download ->
                        CompletedDownloadCard(
                            videoId = download.videoId,
                            videoTitle = download.videoId,
                            bytesDownloaded = download.bytesDownloaded,
                            onPlay = { onPlayOffline(download.videoId) },
                            onDelete = { DownloadStarter.removeDownload(context, download.videoId, com.videodownloader.android.MyDownloadService::class.java) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Text(
        "$title ($count)",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

@Composable
private fun StorageSummaryCard(totalBytes: Long, downloadCount: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Storage,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "$downloadCount items • ${formatBytes(totalBytes)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    "Downloaded videos on this device",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CompletedDownloadCard(
    videoId: String,
    videoTitle: String,
    bytesDownloaded: Long,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onPlay,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = "Play",
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(videoTitle, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(formatBytes(bytesDownloaded), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Options")
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        onClick = { onDelete(); showMenu = false },
                        leadingIcon = { Icon(Icons.Default.DeleteForever, null) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyDownloadsState(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Icon(
                Icons.Default.CloudDownload,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            )
            Spacer(Modifier.height(16.dp))
            Text("No downloads", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                "Download videos to watch them offline",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1_000_000_000.0)
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1_000_000.0)
    bytes >= 1_000 -> "%.0f KB".format(bytes / 1_000.0)
    else -> "$bytes B"
}
