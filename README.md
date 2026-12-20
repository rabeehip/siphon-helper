# Siphon Helper

Native Android runtime engine for **[Siphon](https://github.com/rabeehip/siphon)** — bundling **yt-dlp**, **Python**, **QuickJS**, **FFmpeg**, and **aria2c** into clean modular Android libraries.

## Modules

| Module | Package | Description |
| :--- | :--- | :--- |
| `:common` | `com.rabeehip.siphon.helper.common` | Shared preferences helper and safe zip/symlink extraction utilities |
| `:library` | `com.rabeehip.siphon.helper` | Core `SiphonHelper` runtime wrapping bundled Python, QuickJS, and `yt-dlp` with live progress parsing and self-updating |
| `:ffmpeg` | `com.rabeehip.siphon.helper.ffmpeg` | `SiphonFFmpeg` native `ffmpeg` and `ffprobe` binaries for audio/video muxing and conversion |
| `:aria2c` | `com.rabeehip.siphon.helper.aria2c` | `SiphonAria2c` multi-connection external downloader (`libaria2c.so`) |
| `:app` | `com.rabeehip.siphon.helper.sample` | Minimal sample app demonstrating downloads, streaming info, custom CLI commands, and engine updates |

## Installation

### JitPack (Gradle Kotlin DSL)

Add JitPack to your `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
```

Then include the modules you need in your app's `build.gradle.kts`:

```kotlin
val siphonHelperVersion = "1.3.0"

dependencies {
    implementation("com.github.rabeehip.siphon-helper:library:$siphonHelperVersion")
    implementation("com.github.rabeehip.siphon-helper:ffmpeg:$siphonHelperVersion")
    implementation("com.github.rabeehip.siphon-helper:aria2c:$siphonHelperVersion") // optional
}
```

### Android Manifest & Packaging Notes

- Enable legacy JNI packaging in `app/build.gradle.kts` so Android extracts the bundled native binaries on install:
  ```kotlin
  packaging {
      jniLibs {
          useLegacyPackaging = true
      }
  }
  ```
- Configure ABI filters (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) or ABI splits to keep APK sizes compact.
- On Android 10 (API 29), set `android:requestLegacyExternalStorage="true"` if writing directly to shared storage. On Android 11+ (API 30+), write downloads to `Download/` or `Documents/` or use Scoped Storage / MediaStore.

## Usage

### Initialize the Runtime

Initialize `SiphonHelper` (and optionally `SiphonFFmpeg` and `SiphonAria2c`) in your `Application.onCreate()` on a background thread:

```kotlin
try {
    SiphonHelper.getInstance().init(this)
    SiphonFFmpeg.getInstance().init(this)
    SiphonAria2c.getInstance().init(this)
} catch (e: SiphonHelperException) {
    Log.e("Siphon", "Failed to initialize Siphon Helper", e)
}
```

### Download Media with Progress

```kotlin
val outputDir = File(
    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
    "Siphon"
)
val request = SiphonRequest("https://example.com/video").apply {
    addOption("-o", "${outputDir.absolutePath}/%(title)s.%(ext)s")
    addOption("--downloader", "libaria2c.so") // optional aria2c acceleration
}

val response = SiphonHelper.getInstance().execute(request, processId = "job-1") { progress, etaInSeconds, line ->
    Log.d("Siphon", "$progress% (ETA ${etaInSeconds}s) | $line")
}
```

### Cancel an Active Process

```kotlin
SiphonHelper.getInstance().destroyProcessById("job-1")
```

### Fetch Media Metadata (`--dump-json`)

```kotlin
val info = SiphonHelper.getInstance().getInfo("https://example.com/video")
Log.d("Siphon", "Title: ${info.title}")
```

### Update Bundled `yt-dlp` Engine

```kotlin
val status = SiphonHelper.getInstance().updateEngine(
    appContext = applicationContext,
    updateChannel = SiphonHelper.UpdateChannel.STABLE // STABLE, NIGHTLY, or MASTER
)
```

## Building Native Binaries

- Python build notes: [`BUILD_PYTHON.md`](BUILD_PYTHON.md)
- FFmpeg build notes: [`BUILD_FFMPEG.md`](BUILD_FFMPEG.md)

## Credits & License

**Siphon Helper** is a rebranded derivative of [youtubedl-android](https://github.com/yausername/youtubedl-android) (originally adapted from [youtubedl-java](https://github.com/sapher/youtubedl-java)), customized and maintained for the [Siphon](https://github.com/rabeehip/siphon) ecosystem.

Licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [`LICENSE`](LICENSE) for full terms.
