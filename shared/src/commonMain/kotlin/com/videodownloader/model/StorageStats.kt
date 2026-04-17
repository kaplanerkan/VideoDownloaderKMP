package com.videodownloader.model

import kotlin.math.round

data class StorageStats(
    val totalDownloads: Int,
    val totalBytes: Long,
    val availableBytes: Long,
    val largestDownloads: List<DownloadStats>,
    val oldestDownloads: List<DownloadStats>,
)

data class DownloadStats(
    val videoId: String,
    val title: String,
    val bytes: Long,
    val completedAt: Long,
) {
    val formattedSize: String get() = when {
        bytes >= 1_000_000_000 -> "${formatOneDecimal(bytes / 1_000_000_000.0)} GB"
        bytes >= 1_000_000 -> "${formatOneDecimal(bytes / 1_000_000.0)} MB"
        else -> "${round(bytes / 1_000.0).toLong()} KB"
    }
}

private fun formatOneDecimal(value: Double): String {
    val rounded = round(value * 10.0) / 10.0
    val whole = rounded.toLong()
    val frac = round((rounded - whole) * 10.0).toInt()
    return "$whole.$frac"
}
