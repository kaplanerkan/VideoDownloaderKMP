package com.videodownloader.android

import android.content.Context
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import java.io.File
import java.net.CookieHandler
import java.net.CookieManager
import java.net.CookiePolicy
import java.util.concurrent.Executors

object DownloadUtil {

    private const val DOWNLOAD_CONTENT_DIRECTORY = "downloads"
    private const val MAX_PARALLEL_DOWNLOADS = 3

    private var databaseProvider: StandaloneDatabaseProvider? = null
    private var downloadDirectory: File? = null
    private var downloadCache: SimpleCache? = null
    private var downloadManager: DownloadManager? = null
    private var downloadNotificationHelper: DownloadNotificationHelper? = null
    private var httpDataSourceFactory: DefaultHttpDataSource.Factory? = null

    @Synchronized
    fun getHttpDataSourceFactory(context: Context): DefaultHttpDataSource.Factory {
        if (httpDataSourceFactory == null) {
            val cookieManager = CookieManager().apply {
                setCookiePolicy(CookiePolicy.ACCEPT_ORIGINAL_SERVER)
            }
            CookieHandler.setDefault(cookieManager)
            httpDataSourceFactory = DefaultHttpDataSource.Factory()
                .setUserAgent("VideoDownloaderKMP/1.0")
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(30_000)
                .setAllowCrossProtocolRedirects(true)
        }
        return httpDataSourceFactory!!
    }

    @Synchronized
    fun getDatabaseProvider(context: Context): StandaloneDatabaseProvider {
        if (databaseProvider == null) {
            databaseProvider = StandaloneDatabaseProvider(context)
        }
        return databaseProvider!!
    }

    @Synchronized
    fun getDownloadDirectory(context: Context): File {
        if (downloadDirectory == null) {
            downloadDirectory = File(
                context.getExternalFilesDir(null) ?: context.filesDir,
                DOWNLOAD_CONTENT_DIRECTORY
            )
        }
        return downloadDirectory!!
    }

    @Synchronized
    fun getDownloadCache(context: Context): SimpleCache {
        if (downloadCache == null) {
            val downloadContentDirectory = File(getDownloadDirectory(context), "content")
            downloadCache = SimpleCache(
                downloadContentDirectory,
                NoOpCacheEvictor(),
                getDatabaseProvider(context)
            )
        }
        return downloadCache!!
    }

    @Synchronized
    fun getDownloadManager(context: Context): DownloadManager {
        if (downloadManager == null) {
            val appContext = context.applicationContext
            downloadManager = DownloadManager(
                appContext,
                getDatabaseProvider(appContext),
                getDownloadCache(appContext),
                getHttpDataSourceFactory(appContext),
                Executors.newFixedThreadPool(MAX_PARALLEL_DOWNLOADS)
            ).apply {
                maxParallelDownloads = MAX_PARALLEL_DOWNLOADS
                requirements = androidx.media3.exoplayer.scheduler.Requirements(
                    androidx.media3.exoplayer.scheduler.Requirements.NETWORK_UNMETERED
                )
            }
        }
        return downloadManager!!
    }

    @Synchronized
    fun getDownloadNotificationHelper(context: Context): DownloadNotificationHelper {
        if (downloadNotificationHelper == null) {
            downloadNotificationHelper = DownloadNotificationHelper(context, "download_channel")
        }
        return downloadNotificationHelper!!
    }

    fun getReadOnlyCacheDataSourceFactory(context: Context): androidx.media3.datasource.cache.CacheDataSource.Factory {
        val upstreamFactory = androidx.media3.datasource.DefaultDataSource.Factory(
            context,
            getHttpDataSourceFactory(context)
        )
        return androidx.media3.datasource.cache.CacheDataSource.Factory()
            .setCache(getDownloadCache(context))
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setCacheWriteDataSinkFactory(null)
            .setFlags(androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }
}
