package com.videodownloader.android

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.offline.DownloadHelper
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.videodownloader.model.QualityOption
import java.io.IOException

class HlsDownloadPreparer(
    private val context: Context,
    private val serviceClass: Class<out DownloadService>,
) {

    fun prepareDownload(
        videoUrl: String,
        videoId: String,
        videoTitle: String,
        onReady: (DownloadHelper, List<QualityOption>) -> Unit,
        onError: (Exception) -> Unit,
    ) {
        val mediaItem = MediaItem.Builder()
            .setUri(videoUrl)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .build()

        val downloadHelper = DownloadHelper.Factory()
            .setRenderersFactory(androidx.media3.exoplayer.DefaultRenderersFactory(context))
            .setDataSourceFactory(DownloadUtil.getHttpDataSourceFactory(context))
            .create(mediaItem)

        downloadHelper.prepare(object : DownloadHelper.Callback {
            override fun onPrepared(helper: DownloadHelper, isContentTimeSplittingAllowed: Boolean) {
                val qualities = extractQualityOptions(helper)
                onReady(helper, qualities)
            }

            override fun onPrepareError(helper: DownloadHelper, e: IOException) {
                helper.release()
                onError(e)
            }
        })
    }

    fun startDownload(
        helper: DownloadHelper,
        videoId: String,
        videoTitle: String,
        selectedQuality: QualityOption,
    ) {
        helper.clearTrackSelections(0)
        helper.addTrackSelectionForSingleRenderer(
            0,
            0,
            DefaultTrackSelector.Parameters.Builder()
                .setMaxVideoBitrate(selectedQuality.bitrate)
                .setMaxVideoSize(selectedQuality.width, selectedQuality.height)
                .build(),
            emptyList(),
        )
        val request = helper.getDownloadRequest(
            videoId,
            videoTitle.toByteArray(Charsets.UTF_8),
        )
        DownloadService.sendAddDownload(context, serviceClass, request, false)
        helper.release()
    }

    private fun extractQualityOptions(helper: DownloadHelper): List<QualityOption> {
        val qualities = mutableListOf<QualityOption>()
        for (periodIndex in 0 until helper.periodCount) {
            val mappedTrackInfo = helper.getMappedTrackInfo(periodIndex)
            for (rendererIndex in 0 until mappedTrackInfo.rendererCount) {
                if (mappedTrackInfo.getRendererType(rendererIndex) != C.TRACK_TYPE_VIDEO) continue
                val trackGroups = mappedTrackInfo.getTrackGroups(rendererIndex)
                for (groupIndex in 0 until trackGroups.length) {
                    val trackGroup = trackGroups[groupIndex]
                    for (trackIndex in 0 until trackGroup.length) {
                        val format = trackGroup.getFormat(trackIndex)
                        qualities.add(
                            QualityOption(
                                width = format.width,
                                height = format.height,
                                bitrate = format.bitrate,
                                frameRate = format.frameRate,
                                estimatedSizeBytes = estimateSize(format),
                            )
                        )
                    }
                }
            }
        }
        return qualities
            .distinctBy { "${it.width}x${it.height}_${it.bitrate}" }
            .sortedByDescending { it.height }
    }

    private fun estimateSize(format: androidx.media3.common.Format): Long {
        if (format.bitrate <= 0) return 0L
        return format.bitrate.toLong() * 3600L / 8L
    }
}
