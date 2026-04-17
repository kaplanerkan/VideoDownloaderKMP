package com.videodownloader.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.videodownloader.android.ui.DownloadsScreen
import com.videodownloader.android.ui.OfflinePlayerScreen
import com.videodownloader.android.ui.StorageSettingsScreen
import com.videodownloader.android.ui.theme.VideoDownloaderTheme
import com.videodownloader.repository.AndroidDownloadRepository

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            VideoDownloaderTheme {
                val navController = rememberNavController()
                val repository = remember { AndroidDownloadRepository(applicationContext, MyDownloadService::class.java) }

                NavHost(navController = navController, startDestination = "downloads") {
                    composable("downloads") {
                        DownloadsScreen(
                            onBack = { finish() },
                            onPlayOffline = { videoId -> navController.navigate("player/$videoId") },
                            repository = repository,
                        )
                    }
                    composable("player/{videoId}") { back ->
                        val videoId = back.arguments?.getString("videoId") ?: return@composable
                        OfflinePlayerScreen(
                            videoId = videoId,
                            onBack = navController::navigateUp,
                            repository = repository,
                        )
                    }
                    composable("storage") {
                        StorageSettingsScreen(onBack = navController::navigateUp)
                    }
                }
            }
        }
    }
}
