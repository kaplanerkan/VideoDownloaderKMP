package com.videodownloader.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.videodownloader.model.DownloadItem
import com.videodownloader.model.DownloadState
import com.videodownloader.model.MimeType
import com.videodownloader.repository.DownloadRepository
import com.videodownloader.repository.JvmDownloadRepository
import kotlinx.coroutines.launch
import java.awt.Desktop
import java.io.File

private fun openInSystemPlayer(file: File) {
    if (!file.exists()) return
    runCatching {
        if (Desktop.isDesktopSupported()) {
            val desktop = Desktop.getDesktop()
            if (desktop.isSupported(Desktop.Action.OPEN)) {
                desktop.open(file)
                return
            }
        }
        // Fallback for Linux environments without AWT Desktop action support
        val openers = listOf("xdg-open", "gio", "gnome-open", "kde-open")
        for (opener in openers) {
            runCatching {
                ProcessBuilder(opener, file.absolutePath).inheritIO().start()
                return
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesktopDownloadsScreen(repository: JvmDownloadRepository) {
    val downloads by repository.getAllDownloadsFlow().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var urlInput by remember { mutableStateOf("") }
    var titleInput by remember { mutableStateOf("") }

    Scaffold(
        topBar = { TopAppBar(title = { Text("VideoDownloader") }) }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("New Download", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Video URL (MP4 / HLS)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Title") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Button(
                        onClick = {
                            if (urlInput.isNotBlank()) {
                                val item = DownloadItem(
                                    id = urlInput.hashCode().toString(),
                                    url = urlInput.trim(),
                                    title = titleInput.ifBlank { urlInput },
                                )
                                scope.launch { repository.startProgressiveDownload(item) }
                                urlInput = ""
                                titleInput = ""
                            }
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Icon(Icons.Default.CloudDownload, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Download")
                    }
                }
            }

            if (downloads.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Default.CloudDownload, null, modifier = Modifier.height(64.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("No downloads yet", style = MaterialTheme.typography.titleMedium)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(downloads, key = { it.videoId }) { dl ->
                        DesktopDownloadCard(
                            videoId = dl.videoId,
                            title = dl.videoId,
                            repository = repository,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopDownloadCard(
    videoId: String,
    title: String,
    repository: JvmDownloadRepository,
) {
    val download by repository.getDownloadFlow(videoId).collectAsState(initial = null)
    val progress by repository.getDownloadProgressFlow(videoId).collectAsState(initial = null)
    val d = download ?: return
    val scope = rememberCoroutineScope()

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        when (d.state) {
                            DownloadState.DOWNLOADING -> "${progress?.formattedPercent ?: "0%"} — ${progress?.formattedSize ?: ""}"
                            DownloadState.QUEUED -> "Queued"
                            DownloadState.PAUSED -> "Paused — ${d.percentDownloaded.toInt()}%"
                            DownloadState.COMPLETED -> "Completed • ${d.formattedSize}"
                            DownloadState.FAILED -> "Failed"
                            else -> d.state.name
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when (d.state) {
                    DownloadState.DOWNLOADING -> IconButton(onClick = { scope.launch { repository.pauseDownload(videoId) } }) {
                        Icon(Icons.Default.Pause, null)
                    }
                    DownloadState.PAUSED -> IconButton(onClick = { scope.launch { repository.resumeDownload(videoId) } }) {
                        Icon(Icons.Default.PlayArrow, null)
                    }
                    DownloadState.COMPLETED -> IconButton(onClick = {
                        repository.getDownloadedFile(videoId)?.let(::openInSystemPlayer)
                    }) {
                        Icon(Icons.Default.Movie, contentDescription = "Play")
                    }
                    else -> {}
                }
                IconButton(onClick = { scope.launch { repository.removeDownload(videoId) } }) {
                    Icon(Icons.Default.Delete, null)
                }
            }
            if (d.state == DownloadState.DOWNLOADING || d.state == DownloadState.PAUSED) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { (progress?.percentDownloaded ?: d.percentDownloaded) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
