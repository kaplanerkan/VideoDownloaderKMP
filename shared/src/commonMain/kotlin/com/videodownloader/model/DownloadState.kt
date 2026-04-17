package com.videodownloader.model

enum class DownloadState {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    REMOVING,
    RESTARTING,
    UNKNOWN;

    val isActive: Boolean get() = this == QUEUED || this == DOWNLOADING || this == RESTARTING
    val isTerminal: Boolean get() = this == COMPLETED || this == FAILED
}
