package com.videodownloader.model

data class QualityOption(
    val width: Int,
    val height: Int,
    val bitrate: Int,
    val frameRate: Float,
    val estimatedSizeBytes: Long,
) {
    val label: String get() = when {
        height >= 2160 -> "4K (${bitrate / 1_000_000} Mbps)"
        height >= 1080 -> "1080p (${bitrate / 1_000_000} Mbps)"
        height >= 720 -> "720p (${bitrate / 1_000_000} Mbps)"
        height >= 480 -> "480p (${bitrate / 1_000} kbps)"
        else -> "${height}p"
    }

    val sizeLabel: String get() = when {
        estimatedSizeBytes > 1_000_000_000 -> "~${estimatedSizeBytes / 1_000_000_000} GB"
        estimatedSizeBytes > 1_000_000 -> "~${estimatedSizeBytes / 1_000_000} MB"
        else -> "~${estimatedSizeBytes / 1_000} KB"
    }
}
