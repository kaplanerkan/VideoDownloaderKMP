# VideoDownloaderKMP

Kotlin Multiplatform video downloader for **Android**, **Desktop (JVM)**, and **iOS** (stub).
Built with Compose Multiplatform, Ktor, Media3/ExoPlayer, and Koin.

Supports progressive (MP4) and HLS downloads with quality selection, pause/resume, offline playback, and storage management.

---

## Features

- Progressive MP4 and HLS (`.m3u8`) downloads
- HLS quality picker (resolution, bitrate, frame rate, estimated size) — Android
- Pause / resume (HTTP Range on desktop, Media3 on Android)
- Offline playback with read-only cache (Android — ExoPlayer + `CacheDataSource`)
- Storage analyzer: size limits, largest/oldest download tracking
- Scheduled downloads via WorkManager (Android)
- Up to 3 parallel downloads; 15s connect / 30s read timeouts

## Platforms

| Platform | UI | Download engine |
|----------|----|-----------------|
| Android  | Jetpack Compose + Material3 | Media3 ExoPlayer `DownloadManager` |
| Desktop  | Compose Multiplatform | Ktor CIO + HTTP Range |
| iOS      | *(placeholder — no UI yet)* | NSURLSession |

## Project Structure

```
shared/      — KMP library: models, repository interface, ViewModels
androidApp/  — Android UI (Jetpack Compose + Media3/ExoPlayer)
desktopApp/  — Desktop UI (Compose Multiplatform, Ktor CIO)
iosApp/      — iOS placeholder
```

### Shared source sets

| Source set    | Content |
|---------------|---------|
| `commonMain`  | `DownloadRepository` interface, `DownloadViewModel`, `StorageViewModel`, data models |
| `androidMain` | `AndroidDownloadRepository` (Media3-based) |
| `desktopMain` | `JvmDownloadRepository` (Ktor HTTP + file I/O to `~/VideoDownloads`) |
| `iosMain`     | `IosDownloadRepository` (NSURLSession-based) |
| `desktopTest` | `JvmDownloadRepositoryTest` using `ktor-client-mock` |

> The JVM target is declared as `jvm("desktop")`, so Gradle source sets and tasks use the `desktop*` prefix (not `jvm*`).

## Architecture

```
Repository (platform impl)
      │  Flow<List<DownloadProgress>>
      ▼
  ViewModel (StateFlow)
      │  collectAsState()
      ▼
   Composable UI
```

- All download mutations are `suspend` functions called from the ViewModel's coroutine scope (`Main + SupervisorJob`).
- UI events are emitted through a `Channel<DownloadUiEvent>` (`Error`, `ShowQualityPicker`) and collected in Composables via `LaunchedEffect`.

### Key models

- `DownloadItem` — request payload (URL, videoId, title, format)
- `DownloadProgress` — live state per download (progress, speed, ETA, `DownloadState`)
- `DownloadState` — `QUEUED`, `DOWNLOADING`, `PAUSED`, `COMPLETED`, `FAILED`, `REMOVING`, `RESTARTING`, `UNKNOWN`
- `QualityOption` — HLS variant (width, height, bitrate, frameRate, estimated size)
- `StorageStats` — aggregate stats with largest/oldest download lists

## Requirements

- JDK **21**
- Android SDK with `compileSdk` / `targetSdk` **37**, `minSdk` **24**
- Gradle wrapper is included — no local Gradle install needed

## Getting Started

Clone and open in Android Studio (or IntelliJ IDEA for desktop-only work).

### Run the Android app

```bash
./gradlew androidApp:installDebug
```
Requires a connected device or running emulator.

### Run the Desktop app

```bash
./gradlew desktopApp:run
```

### Package the Desktop app

Produces a native installer for the current OS (`.deb` / `.msi` / `.dmg`):

```bash
./gradlew desktopApp:packageDistributionForCurrentOS
```

## Build & Test

```bash
# Build everything
./gradlew build

# Run all tests
./gradlew test

# Shared module tests (only desktopTest source set has tests)
./gradlew shared:desktopTest

# A single test class or method
./gradlew shared:desktopTest --tests "com.videodownloader.repository.JvmDownloadRepositoryTest"
./gradlew shared:desktopTest --tests "com.videodownloader.repository.JvmDownloadRepositoryTest.pause resumes from byte offset"

# Android lint
./gradlew androidApp:lint

# Clean
./gradlew clean
```

## Platform Details

### Android

- Downloads driven by the Media3 `DownloadManager` singleton in `DownloadUtil`
- `MyDownloadService` (extends `DownloadService`) runs as a foreground service
- `HlsDownloadPreparer` extracts HLS quality tracks via `DownloadHelper` → `MappedTrackInfo`
- `ScheduledDownloadWorker` runs a 24-hour WorkManager task (requires WiFi, charging, idle, battery > 15%)
- `OfflinePlayerFactory` creates an ExoPlayer with a read-only `CacheDataSource` for offline playback
- `StorageAnalyzer` scans completed downloads and enforces size limits (oldest-first removal)
- Koin DI: `AndroidDownloadRepository` injected as `single<DownloadRepository>`; `ScheduledDownloadWorker` via `KoinWorkerFactory`
- Compose Navigation with routes: `"downloads"`, `"player/{videoId}"`, `"storage"`

### Desktop

- No DI framework — `JvmDownloadRepository()` is instantiated directly in `Main.kt`
- Files saved to `~/VideoDownloads`
- Real pause/resume via HTTP `Range` headers
- HLS quality selection is **not yet implemented** (returns an empty list)
- Single-screen UI, no navigation

### iOS

- Placeholder target only — no UI.
- `IosDownloadRepository` provides an NSURLSession-based skeleton.

## Tech Stack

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

- Configuration cache, parallel builds, and build caching enabled
- Gradle JVM args: `-Xmx4g -XX:+UseParallelGC`
- Desktop distribution targets: Dmg (macOS), Msi (Windows), Deb (Linux) — version `1.0.0`
- Android release builds use R8 minification (`androidApp/proguard-rules.pro`)
- Max 3 parallel downloads; HTTP timeouts: 15s connect / 30s read

## License

Not yet specified.
