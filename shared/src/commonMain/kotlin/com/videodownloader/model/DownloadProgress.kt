package com.videodownloader.model

import kotlin.math.round

data class DownloadProgress(
    val videoId: String,
    val state: DownloadState,
    val percentDownloaded: Float,
    val bytesDownloaded: Long,
    val contentLength: Long,
) {
    val formattedPercent: String get() = "${percentDownloaded.toInt()}%"

    val formattedSize: String get() = when {
        bytesDownloaded >= 1_000_000_000 -> "${formatOneDecimal(bytesDownloaded / 1_000_000_000.0)} GB"
        bytesDownloaded >= 1_000_000 -> "${formatOneDecimal(bytesDownloaded / 1_000_000.0)} MB"
        bytesDownloaded >= 1_000 -> "${round(bytesDownloaded / 1_000.0).toLong()} KB"
        else -> "$bytesDownloaded B"
    }
}

private fun formatOneDecimal(value: Double): String {
    val rounded = round(value * 10.0) / 10.0
    val whole = rounded.toLong()
    val frac = round((rounded - whole) * 10.0).toInt()
    return "$whole.$frac"
}
