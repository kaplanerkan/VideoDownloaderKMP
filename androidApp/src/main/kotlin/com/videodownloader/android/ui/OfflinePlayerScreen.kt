package com.videodownloader.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.videodownloader.android.OfflinePlayerFactory
import com.videodownloader.repository.DownloadRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflinePlayerScreen(
    videoId: String,
    onBack: () -> Unit,
    repository: DownloadRepository,
) {
    val context = LocalContext.current
    val download by repository.getDownloadFlow(videoId).collectAsState(initial = null)
    val player = remember { OfflinePlayerFactory.createHybridPlayer(context) }

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    LaunchedEffect(videoId) {
        val d = download ?: return@LaunchedEffect
        val mediaItem = androidx.media3.common.MediaItem.fromUri(d.videoId)
        player.setMediaItem(mediaItem)
        player.prepare()
        player.playWhenReady = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Playing offline") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply { this.player = player }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
            )
        }
    }
}
