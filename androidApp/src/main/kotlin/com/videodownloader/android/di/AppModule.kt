package com.videodownloader.android.di

import com.videodownloader.android.MyDownloadService
import com.videodownloader.android.ScheduledDownloadWorker
import com.videodownloader.repository.AndroidDownloadRepository
import com.videodownloader.repository.DownloadRepository
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.dsl.worker
import org.koin.dsl.module

val appModule = module {
    single<DownloadRepository> { AndroidDownloadRepository(androidContext(), MyDownloadService::class.java) }
    worker { ScheduledDownloadWorker(get(), get()) }
}
