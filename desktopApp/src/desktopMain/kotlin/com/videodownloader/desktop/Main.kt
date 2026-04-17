package com.videodownloader.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.unit.dp
import com.videodownloader.desktop.ui.DesktopDownloadsScreen
import com.videodownloader.desktop.ui.theme.VideoDownloaderDesktopTheme
import com.videodownloader.repository.JvmDownloadRepository

fun main() = application {
    val repository = JvmDownloadRepository()

    Window(
        onCloseRequest = ::exitApplication,
        title = "VideoDownloader",
        state = rememberWindowState(width = 800.dp, height = 600.dp),
    ) {
        VideoDownloaderDesktopTheme {
            DesktopDownloadsScreen(repository = repository)
        }
    }
}
