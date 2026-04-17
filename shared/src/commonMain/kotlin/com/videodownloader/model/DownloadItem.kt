package com.videodownloader.model

import kotlinx.serialization.Serializable

@Serializable
data class DownloadItem(
    val id: String,
    val url: String,
    val title: String,
    val thumbnailUrl: String = "",
    val mimeType: String = MimeType.MP4,
    val durationMs: Long = 0L,
)

object MimeType {
    const val MP4 = "video/mp4"
    const val HLS = "application/x-mpegURL"
    const val DASH = "application/dash+xml"
}
