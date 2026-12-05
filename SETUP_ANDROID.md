# OneGitVault for Android — Setup & Build Guide

<p align="center">
  <img src="assets/icons/onegitvault.png" alt="OneGitVault Logo" width="88" height="88" />
</p>

<p align="center">
  <strong>Complete setup, native Rust cross-compilation, testing, and release build guide for OneGitVault Android (<code>v3.1.0</code>)</strong>
</p>

---

## 📱 Architecture Overview

OneGitVault for Android (`io.onegitvault.app`, `v3.1.0` / `versionCode 12`) is built with **native Kotlin + Jetpack Compose (Material 3)** backed by a **compiled Rust engine (`libonegitvault_core.so`)** communicating over JNI (`RustCore.invoke` / `RustCore.invokeProto`) and Protobuf (`prost` + `protobuf-kotlin-lite`).

### Key Engineering Highlights
- **Native Rust Core (`android/rust-core`)**:
  - Handles GitHub REST (direct Best Match global search & `@handle`-only user lookup), GraphQL batch verification, unauthenticated web HTML fallbacks (`HEAD` redirect -> `/expanded_assets/{tag}`, raw READMEs with parallel fallbacks), deterministic README parsing (`readme_parser.rs`), Co-Watch Gist room merging (`shared_vault.rs`), AI Lab suite/boilerplate generation (`ai_lab.rs`), curated category pools (`curated.rs`), and Dev DNA streaks (`habit.rs`).
  - **Self-Learning Cache Engine (`cache_brain.rs`)**:
    - **Stage A — Stability & Half the Requests**: Single-flight `GET` request coalescing (`Condvar`), persistent HTTP `ETag` (`If-None-Match` -> `304 Not Modified`), adaptive volatility TTLs (`12m` search, `20m` default, `45m` all-time Explore, `2h` verified APKs), and normalized Protobuf stores (`ogv_corpus_v1.pb`, `ogv_taste_v1.pb`) with atomic writes and value-based LRFU eviction (preserving pinned/vaulted repos).
    - **Stage B — Self-Indexing**: In-memory inverted keyword/tag index (`InvertedIndex`) delivering `0 ms` pre-fill for Search and Apps category switches plus offline/rate-limited fallback ahead of curated pools.
    - **Stage C — Self-Learning Model**: 256-dim hashed `f32` Taste Vector (`0.96`/day decay) trained on implicit UI signals (`skip`, `view`, `detail_open`, `translate`, `save`, `star`, `apk_download`, `cowatch`), powering UCB Bandit re-ranking on Spotlight & Explore feeds, owner diversity guards, and habit-ordered idle tab prefetching.
  - Compiled with LTO & symbol stripping (`opt-level = "z"`) for `arm64-v8a`, `armeabi-v7a`, and `x86_64`.
- **Fast, Low-Spinner Compose UI (`android/android`)**:
  - Persistent Stale-While-Revalidate (`SWR`) feed snapshots (`ogv_feed_cache_v1`), verified APK disk cache (`ogv_apk_release_cache_v1`), and the Rust Protobuf corpus warmed on startup.
  - Auto-switching Explore searches to unfiltered **Global** mode, `10s` non-blocking README timeout with delayed `Retry`, formatted `MarkdownRenderer` release-notes dialog, and live Cache Engine telemetry inside **Settings -> Storage & App Engine**.
  - Quota-aware habit-ordered idle tab pre-warming, active-tab-scoped progress indicators, `HorizontalPager(beyondViewportPageCount = 1)`, 50% scroll look-ahead pagination, and Coil app-icon preloading.
  - Two-stage progressive `Apps` store verification (Wave 1 fast render + silent Wave 2 fill), streaming HTTPS `.apk` downloads to system `Downloads`, pre-install SHA-256 & APK signer audit, and automatic `REQUEST_INSTALL_PACKAGES` permission resume (`ApkInstaller.kt`).
  - Edge-to-edge Material 3 theming (`Obsidian Slate`, `AMOLED`, `Light`, Material You dynamic colors), encrypted PAT storage (Android Keystore AES-256-GCM), `WorkManager` 6-hour Release Radar, and Home Screen Widgets.

---

## 🛠️ Prerequisites

Ensure the following tools are installed on your workstation *(Node.js / Capacitor / external `protoc` binaries are **not** required to build the native Android app)*:

| Tool | Version / Spec | Notes / Verification |
|---|---|---|
| **JDK** | **Java 17** or **Java 21 LTS** | Gradle `8.14.3` + AGP `8.13.0` (`jvmTarget = '17'`). Verify with `java -version` |
| **Android SDK** | **Compile/Target SDK 35**, Min SDK 24 (Android 7.0+) | SDK Platform 35 & Platform-Tools (`adb --version`) |
| **Android NDK** | Side-by-side NDK via Android SDK Manager | Auto-discovered by `cargo-ndk` under `$ANDROID_HOME/ndk/` |
| **Rust Toolchain** | `rustc` + `cargo` (Edition 2021) | `rustc --version` |
| **Rust Android Targets** | `aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android` | `rustup target list --installed` |
| **`cargo-ndk`** | `v4.x` (`cargo-ndk 4.1.2` tested) | `cargo install cargo-ndk` (`cargo ndk --version`) |

> Protobuf schemas (`onegitvault.proto`) compile automatically during builds via `protoc-bin-vendored` (Rust `prost-build`) and Gradle's `com.google.protobuf` plugin (`0.9.4`).

---

## 🌐 Environment & Target Setup

### 1. Add Rust Cross-Compile Targets (One-Time)
```bash
cargo install cargo-ndk
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
```

### 2. Configure Environment Variables

#### Windows (PowerShell)
```powershell
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-21.0.13.1-hotspot" # or JDK 17
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:PATH = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:ANDROID_HOME\cmdline-tools\latest\bin;$env:PATH"
```

#### macOS / Linux (Bash or Zsh)
```bash
export JAVA_HOME="/usr/lib/jvm/java-17-openjdk" # or Temurin 17/21 path
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
```

Verify your Gradle local SDK path in `android/android/local.properties` if not already set by Android Studio:
```properties
sdk.dir=C\:\\Users\\<your-user>\\AppData\\Local\\Android\\Sdk
```

---

## 🚀 Step-by-Step Build & Verification

### 1. Run Rust Unit Tests & Build Native `.so` Libraries
Compile `libonegitvault_core.so` for all supported Android ABIs into `android/android/app/src/main/jniLibs/`:

**Windows (PowerShell):**
```powershell
cd android/rust-core
cargo test -- --nocapture
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o ..\android\app\src\main\jniLibs build --release
```

**macOS / Linux:**
```bash
cd android/rust-core
cargo test -- --nocapture
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o ../android/app/src/main/jniLibs build --release
```

> Re-run `cargo ndk` whenever you edit Rust code under `android/rust-core/src/` or `onegitvault.proto`.

---

### 2. Test, Lint & Build Android APK

**Windows (PowerShell):**
```powershell
cd ../android
.\gradlew.bat testDebugUnitTest lintDebug assembleRelease --console=plain
```

**macOS / Linux:**
```bash
cd ../android
chmod +x ./gradlew
./gradlew testDebugUnitTest lintDebug assembleRelease --console=plain
```

To build a faster debug APK during local iteration:
```powershell
.\gradlew.bat assembleDebug
```

**Generated Outputs:**
- **Debug APK**: `android/android/app/build/outputs/apk/debug/app-debug.apk`
- **Release APK** *(R8-minified + resource-shrunk)*: `android/android/app/build/outputs/apk/release/app-release.apk`

> Note: `build.gradle` signs `release` builds with `signingConfigs.debug` for local development unless you supply your own release keystore configuration.

---

## 📲 Installing on an Android Device

### Option A: Install via ADB
1. Enable **Developer Options** and **USB Debugging** on your Android device (Android 7.0+ / API 24+).
2. Verify device connection:
   ```bash
   adb devices
   ```
3. Install the compiled APK:
   ```bash
   adb install -r android/android/app/build/outputs/apk/release/app-release.apk
   ```

### Option B: Sideload Release Build
Download the latest release APK from [GitHub Releases](https://github.com/VKaddala/OneGitVault/releases/latest) or copy `app-release.apk` to your device and install. When installing apps downloaded inside OneGitVault for the first time, grant **Install unknown apps** when prompted (`REQUEST_INSTALL_PACKAGES` auto-resumes upon return).

---

## 📦 Staging & Publishing a Release (Maintainers)

From the repository root, stage the built release APK under `release/setup/` (matching `versionName` in `android/android/app/build.gradle`) and run the Node release script (reads credentials via `git credential fill` or `GITHUB_TOKEN`):

```powershell
Copy-Item "android\android\app\build\outputs\apk\release\app-release.apk" "release\setup\OneGitVault-Android-3.1.0.apk" -Force
node scripts/publish-release.cjs --android
```

---

## 🏛️ Project Structure

```text
OneGitVault/
├── android/
│   ├── rust-core/                                  # Native Rust engine (Edition 2021)
│   │   ├── proto/onegitvault.proto                 # JNI / Protobuf schemas (DTOs + RepoCorpusStore / TasteModelState)
│   │   ├── Cargo.toml                              # prost, ureq, serde, jni, protoc-bin-vendored
│   │   ├── build.rs                                # Rust Protobuf codegen
│   │   └── src/
│   │       ├── lib.rs                              # JNI entrypoints (invoke / invokeProto), action router & tests
│   │       ├── github_client.rs                    # Single-flight + ETag REST, GraphQL batching, Best Match search, web fallbacks
│   │       ├── cache_brain.rs                      # Stage A/B/C Protobuf corpus, inverted index, 256-dim Taste Vector & UCB Bandit
│   │       ├── curated.rs                          # Android/APK/Explore/AI category metadata & offline curated pools
│   │       ├── shared_vault.rs                     # PIN-based Co-Watch Gist room sync & merge
│   │       ├── ai_lab.rs                           # MCP artifact generator, red-team suite generator & SSRF probe validator
│   │       ├── readme_parser.rs                    # Elevator-pitch summary & markdown media parser
│   │       ├── habit.rs                            # Daily streak & Dev DNA rank logic
│   │       └── models.rs                           # Rust DTOs matching Kotlin serialization
│   └── android/                                    # Gradle / Jetpack Compose project (AGP 8.13.0, Gradle 8.14.3)
│       ├── build.gradle & variables.gradle         # SDK 24..35, Kotlin 2.0.21, Protobuf plugin 0.9.4
│       └── app/
│           ├── build.gradle                        # Compose, Coil 2.7, WorkManager, Serialization, R8 & ABI filters
│           └── src/
│               ├── test/java/io/onegitvault/app/   # NativeUnitTest & ExampleUnitTest
│               └── main/
│                   ├── AndroidManifest.xml         # Permissions (INTERNET, REQUEST_INSTALL_PACKAGES), widgets, cutouts
│                   ├── jniLibs/{arm64-v8a,armeabi-v7a,x86_64}/libonegitvault_core.so
│                   └── java/io/onegitvault/app/
│                       ├── MainActivity.kt         # Single-activity Compose host, HorizontalPager, SearchTopBar
│                       ├── TrendingWidgetProvider.kt / VaultReleaseWidgetProvider.kt
│                       ├── VaultReleaseWorker.kt   # 6-hour WorkManager release radar check
│                       ├── data/                   # ApkInstaller, Models, QrCodeUtil, SecurePrefs, ShareHelper, VaultUtils
│                       ├── rust/                   # RustCore (JNI bindings) & NativeRepository (adaptive SWR & CacheBrain bridge)
│                       └── ui/
│                           ├── MainViewModel.kt    # StateFlow store, SWR hydration, 0ms local pre-fill, Bandit & habit prefetch
│                           ├── theme/Theme.kt      # Obsidian Slate, Dusk Coral, AMOLED, Light & Material You themes
│                           ├── components/         # MarkdownRenderer (12KB split), SharedComponents, VaultDialogs (Markdown update notes)
│                           └── screens/            # Discover, AndroidApps, Trending, Spotlight, AiLab, Vault, RepoDetail, Settings (Cache Engine telemetry), GitHubAuth
├── scripts/publish-release.cjs                     # GitHub release creator & asset uploader
└── README.md
```

---

## ❓ Troubleshooting & FAQs

### Q: `cargo ndk` cannot locate the Android NDK
Open **Android Studio -> SDK Manager -> SDK Tools**, install **NDK (Side by side)**, and make sure `ANDROID_HOME` points to your SDK root (or set `ANDROID_NDK_HOME` explicitly to `$ANDROID_HOME/ndk/<version>`).

### Q: Rust compilation fails with `can't find crate for 'core'` or missing target
Install all three Android targets before running `cargo ndk`:
```bash
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
```

### Q: Gradle fails due to Java version incompatibility
Set `JAVA_HOME` to **JDK 17** or **JDK 21 LTS** (the project configures `sourceCompatibility = VERSION_17`, `targetCompatibility = VERSION_17`, and `jvmTarget = '17'`).

### Q: Android SDK licenses are not accepted
Accept pending SDK licenses before running Gradle:
```powershell
& "$env:ANDROID_HOME\cmdline-tools\latest\bin\sdkmanager.bat" --licenses
```

### Q: Device is not listed by `adb devices`
1. Use a data-capable USB cable and enable **Developer Options -> USB Debugging**.
2. Accept the RSA debugging fingerprint prompt on your phone screen.
