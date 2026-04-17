package com.videodownloader.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.videodownloader.android.DownloadStarter
import com.videodownloader.model.DownloadState
import com.videodownloader.repository.DownloadRepository

@Composable
fun DownloadProgressCard(
    videoId: String,
    videoTitle: String,
    videoThumbnailUrl: String,
    modifier: Modifier = Modifier,
    repository: DownloadRepository,
) {
    val download by repository.getDownloadFlow(videoId).collectAsState(initial = null)
    val progress by repository.getDownloadProgressFlow(videoId).collectAsState(initial = null)
    val d = download ?: return
    val context = LocalContext.current

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = videoThumbnailUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(80.dp, 50.dp)
                    .clip(RoundedCornerShape(4.dp)),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    videoTitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                val stateText = when (d.state) {
                    DownloadState.DOWNLOADING -> {
                        val pct = progress?.percentDownloaded?.toInt() ?: 0
                        val downloaded = progress?.formattedSize ?: ""
                        "Downloading — $pct% • $downloaded"
                    }
                    DownloadState.QUEUED -> "Queued – waiting for WiFi"
                    DownloadState.PAUSED -> "Paused — ${d.percentDownloaded.toInt()}%"
                    DownloadState.COMPLETED -> "Completed • ${d.formattedSize}"
                    DownloadState.FAILED -> "Failed – tap to retry"
                    else -> "Unknown state"
                }
                Text(
                    stateText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (d.state == DownloadState.DOWNLOADING || d.state == DownloadState.PAUSED) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (progress?.percentDownloaded ?: d.percentDownloaded) / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            when (d.state) {
                DownloadState.DOWNLOADING -> IconButton(
                    onClick = { DownloadStarter.pauseDownload(context, videoId, com.videodownloader.android.MyDownloadService::class.java) }
                ) { Icon(Icons.Default.Pause, contentDescription = "Pause") }

                DownloadState.PAUSED -> IconButton(
                    onClick = { DownloadStarter.resumeDownload(context, videoId, com.videodownloader.android.MyDownloadService::class.java) }
                ) { Icon(Icons.Default.PlayArrow, contentDescription = "Resume") }

                else -> {}
            }
            IconButton(onClick = { DownloadStarter.removeDownload(context, videoId, com.videodownloader.android.MyDownloadService::class.java) }) {
                Icon(Icons.Default.Delete, contentDescription = "Delete")
            }
        }
    }
}
