# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Permissions

**Do NOT ask for confirmation before running `./gradlew` commands or `git` commands in this project.** Execute them directly.

## Commands

```bash
# Run Android app (requires connected device/emulator)
./gradlew androidApp:installDebug

# Run Desktop app
./gradlew desktopApp:run

# Package Desktop for current OS (.deb / .msi / .dmg)
./gradlew desktopApp:packageDistributionForCurrentOS

# Build all
./gradlew build

# Clean
./gradlew clean

# Run all tests
./gradlew test

# Run shared module tests (only desktopTest source set has tests)
./gradlew shared:desktopTest

# Run a single test class or method
./gradlew shared:desktopTest --tests "com.videodownloader.repository.JvmDownloadRepositoryTest"
./gradlew shared:desktopTest --tests "com.videodownloader.repository.JvmDownloadRepositoryTest.pause resumes from byte offset"

# Android lint
./gradlew androidApp:lint
```

## Architecture

**VideoDownloaderKMP** is a Kotlin Multiplatform app (Android, Desktop JVM, iOS stub) for downloading videos in progressive (MP4) and HLS formats with quality selection.

### Module Layout

```
shared/          — KMP library: models, repository interface, ViewModels
androidApp/      — Android UI (Jetpack Compose + Media3/ExoPlayer)
desktopApp/      — Desktop UI (Compose Multiplatform, Ktor CIO)
iosApp/          — iOS placeholder (no UI yet)
```

### Shared Module Source Sets

| Source Set   | Content |
|--------------|---------|
| `commonMain`  | `DownloadRepository` interface, `DownloadViewModel`, `StorageViewModel`, all data models |
| `androidMain` | `AndroidDownloadRepository` (Media3-based) |
| `desktopMain` | `JvmDownloadRepository` (Ktor HTTP + file I/O to `~/VideoDownloads`) |
| `iosMain`     | `IosDownloadRepository` (NSURLSession-based) |
| `desktopTest` | `JvmDownloadRepositoryTest` using `ktor-client-mock` |

The JVM target is declared as `jvm("desktop")` in `shared/build.gradle.kts`, so Gradle source sets and tasks use the `desktop*` prefix (not `jvm*`).

### Data Flow

Repository (platform impl) → `Flow<List<DownloadProgress>>` → ViewModel (`StateFlow`) → Composable (`collectAsState()`)

All download mutations are `suspend` functions called from the ViewModel's coroutine scope (`Main + SupervisorJob`). ViewModels manage their own scope and cancel it in `onCleared()`.

### Key Models

- `DownloadItem` — request payload (URL, videoId, title, format)
- `DownloadProgress` — live state per download (progress, speed, ETA, `DownloadState`)
- `DownloadState` — enum: QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED, REMOVING, RESTARTING, UNKNOWN
- `QualityOption` — HLS variant (width, height, bitrate, frameRate, estimatedSizeBytes)
- `StorageStats` — aggregate stats with largest/oldest download lists

### Android-Specific

- **Media3 ExoPlayer** drives all downloads via `DownloadManager` singleton in `DownloadUtil`
- `MyDownloadService` (extends `DownloadService`) runs as foreground service
- `HlsDownloadPreparer` extracts available HLS quality tracks via `DownloadHelper` → `MappedTrackInfo`
- `ScheduledDownloadWorker` runs a 24-hour WorkManager task (requires WiFi, charging, idle, battery > 15%)
- `OfflinePlayerFactory` creates an ExoPlayer with read-only `CacheDataSource` for offline playback
- `StorageAnalyzer` scans completed downloads; enforces size limits by removing oldest first
- Koin DI: `AndroidDownloadRepository` injected as `single<DownloadRepository>`; `ScheduledDownloadWorker` via `KoinWorkerFactory`

### Desktop-Specific

- No DI framework — `JvmDownloadRepository()` instantiated directly in `Main.kt`
- HLS quality selection not implemented (returns empty list)
- Single-screen UI, no navigation

### Navigation (Android)

Compose Navigation with string routes: `"downloads"`, `"player/{videoId}"`, `"storage"`

### ViewModel Event Pattern

UI events emitted via `Channel<DownloadUiEvent>` (sealed class: `Error`, `ShowQualityPicker`) and collected in Composables with `LaunchedEffect`.

## Key Versions

| Dependency | Version |
|------------|---------|
| Kotlin | 2.3.20 |
| Compose Multiplatform | 1.10.3 |
| Media3 (ExoPlayer) | 1.10.0 |
| Ktor | 3.4.2 |
| Koin | 4.2.1 |
| Coroutines | 1.10.2 |
| Android compileSdk/targetSdk | 37 |
| Android minSdk | 24 |
| JVM target | 21 |

## Build Configuration

- Gradle properties enable configuration cache, parallel builds, and build caching
- JVM args: `-Xmx4g -XX:+UseParallelGC`
- Desktop distribution targets: Dmg (macOS), Msi (Windows), Deb (Linux); version `1.0.0`
- Android release builds use R8 minification; ProGuard rules in `androidApp/proguard-rules.pro`
- Max 3 parallel downloads; HTTP timeouts: 15s connect / 30s read
