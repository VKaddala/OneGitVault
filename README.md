# OneGitVault

<p align="center">
  <img src="assets/icons/onegitvault.png" alt="OneGitVault Logo" width="112" height="112" />
</p>

<p align="center">
  <strong>GitHub Explorer · Reels-Style Spotlight · Verified Free Android APK Store · Living Vault · AI Lab</strong><br />
  <em>Discover open-source projects faster, stream verified APK builds directly from GitHub Releases, test AI endpoints, and sync your personal &amp; shared vaults across Android and Windows.</em>
</p>

<p align="center">
  <a href="https://github.com/VKaddala/OneGitVault/releases/latest"><img src="https://img.shields.io/badge/Android-v3.1.0_(Compose_%2B_Rust)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android v3.1.0" /></a>
  <a href="https://github.com/VKaddala/OneGitVault/releases"><img src="https://img.shields.io/badge/Windows-v2.3.0_(Electron_%2B_React)-0078D6?style=for-the-badge&logo=windows&logoColor=white" alt="Windows v2.3.0" /></a>
  <img src="https://img.shields.io/badge/Rust-Native_JNI_%2B_Protobuf-000000?style=for-the-badge&logo=rust&logoColor=white" alt="Rust Core" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-PolyForm_Noncommercial_1.0.0-FD746C?style=for-the-badge" alt="License" /></a>
</p>

---

## Downloads

| Platform | Current Version | Artifact | Minimum Requirements |
| :--- | :--- | :--- | :--- |
| **Android Mobile** | **v3.1.1** | [`OneGitVault-Android-3.1.1.apk`](release/OneGitVault-Android-3.1.1.apk) | Android 7.0+ (API 24–35), `arm64-v8a` / `armeabi-v7a` / `x86_64` |
| **Windows Desktop** | **v2.3.0** | `OneGitVault-Setup-2.3.0.exe` / Unpacked x64 | Windows 10/11 (x64) |

---

## Why OneGitVault?

Traditional GitHub browsing breaks down quickly on everyday developer workflows:
- Searching GitHub leaves you buried in dozens of tabs and long READMEs just to understand what a repo actually builds.
- Mobile discovery mixes libraries and documentation lists alongside real apps, making it frustrating to find repositories that actually ship installable `.apk` releases.
- Bookmarks end up forgotten, foreign-language documentation slows down evaluation, and transferring mobile discoveries back to your laptop IDE takes extra steps.

**OneGitVault** unifies five tools into one dual-platform workspace — **GitHub Explorer**, **Spotlight** (vertical short-form repo discovery), **Verified Free App & APK Installer**, **Living Vault** (with Desktop Handoff & PIN-based Co-Watch Rooms), and **AI Lab** (MCP + Red-Team Eval Studio) — backed by zero third-party databases.

---

## Platform Feature Matrix

| Capability | Android (`v3.1.1`) | Windows Desktop (`v2.3.0`) |
| :--- | :--- | :--- |
| **GitHub Repository Explorer** | Explore tab (**Android**, **Global**, **Trending** modes) | Multi-column Explore grid/list + filters & infinite scroll |
| **Intelligent & Entity Search** | Global GitHub Best Match search (Explore auto-switches to Global), `@user`, `owner/repo`, `0 ms` local index pre-fill | `Ctrl+K` / `Cmd+K` frosted Command Palette + topic chips |
| **Trending Feeds** | Integrated Trending mode (Daily/Weekly/Monthly, APK or All scope) | Dedicated In-App Trending modal/view + filter retention |
| **Verified Free Android APK Store** | Dedicated **Apps** tab filtering exclusively verified `.apk` releases + `0 ms` local category switching | Release asset inspector & download manager |
| **APK Security & Permission Guard** | ABI check, SHA-256 & APK header verification, signer diff, `REQUEST_INSTALL_PACKAGES` flow | — |
| **Spotlight Feed** | 120Hz vertical pager, UCB Bandit Smart Shuffle, "What It Is & Solves" summary, double-tap save | — |
| **README Inspector & Translation** | Native Markdown renderer (`10s` non-blocking fetch + parallel fallbacks) + batch English translation | GFM + DOMPurify sanitizer + parallel batch English translation |
| **Self-Learning Cache Engine** | Protobuf `RepoCorpus` + 256-dim `TasteVector`, single-flight `Condvar`, HTTP `ETag 304`, inverted index & habit prefetch | Three-tier TTL cache + SWR background revalidation |
| **Living Vault & Gist Sync** | Folders, notes/tags, Watch/Release Radar, Installed App matcher, `WorkManager` + Widgets | Bookmarks, Starred viewer, bidirectional secret Gist backup |
| **Friends Co-Watch Rooms** | Gist-backed rooms with **6-digit random numeric Room PIN** (`@handle#PIN`) | Gist-backed Shared Rooms (`onegitvault-shared-room.json`) |
| **Desktop Handoff Kit** | Laptop queue generating `git clone` Bash/PowerShell scripts & QR handoff | Receives starred/vaulted repos synced via GitHub Gist |
| **AI Lab Studio** | MCP catalog & FastMCP/config builder + Synthetic safety suite + Endpoint probe | MCP catalog & config generator + Edge-case suite + Endpoint prober |
| **Auto-Update & Security** | Formatted Markdown release notes dialog + launch pill + Hardware Keystore AES-256-GCM + OAuth Device Flow | Silent Inno Setup updater + Windows Git Credential Manager detection |

---

## Android Companion (`v3.1.1` — Kotlin Compose + Rust Core)

Engineered with **Jetpack Compose (Material 3)** on top of a compiled **Rust (`onegitvault_core`)** backend communicating over JNI + Protobuf (`prost`).

### 1. Explore — Unified Android, Global & Trending Hub
- **Unified Top Bar Modes**: Switch effortlessly between **Android**, **Global**, and **Trending** straight from the top capsule without extra toolbar clutter.
- **Broad Android & Mobile Categories**: Browse **Android** (`topic:android`), **APK**, **Android App**, **Mobile App**, **Mobile**, **Media & Streaming**, **Tools & System**, **Privacy & Security**, **Launchers & UI**, and **AI & Productivity** — showing the full ecosystem of apps, libraries, tools, and SDKs on Explore.
- **Global GitHub Search & Controllable History**: Queries pass cleanly to GitHub Search API sorted by native **Best Match** relevance, support explicit `@username` profile and `owner/repo` lookups, automatically switch **Explore** to unfiltered Global search so active filters never hide results, store recent searches locally in `SecurePrefs`, and let you remove individual search chips (`×`) or clear history cleanly.
- **3-Stage Cache Brain (`cache_brain.rs` + Protobuf)**:
  - **Stage A (Stability & Request Reduction)**: Single-flight `GET` coalescing (`Condvar`) eliminates concurrent duplicate calls, conditional **HTTP `ETag` (`If-None-Match` -> `304 Not Modified`)** saves GitHub Core quota, and a normalized binary **Protobuf `RepoCorpusStore`** (`ogv_corpus_v1.pb`, up to 1,200 repos + value-based LRFU eviction) replaces redundant XML payloads with adaptive volatility TTLs.
  - **Stage B (Self-Indexing Corpus)**: An on-device Rust inverted keyword/tag index pre-fills Explore & Apps searches (`0 ms` while live results stream), accelerates `Apps` category switches, and serves offline/rate-limited fallbacks from local history.
  - **Stage C (Self-Learning Taste Model)**: A compact 256-dim hashed `f32` **Taste Vector** (`ogv_taste_v1.pb`, daily decay `0.96`) learns silently from APK installs, stars, bookmarks, dwell, translations, and quick skips to personalize feeds via a **UCB Bandit** re-ranker and habit-ordered background prefetching (inspectable under **Settings -> Storage & App Engine**).
- **Zero-Spinner SWR & Look-Ahead Paging**: Paints persisted snapshots immediately at launch, silently revalidates in background, pre-warms adjacent tabs (`beyondViewportPageCount = 1`), triggers **50% viewport look-ahead** pagination with Coil app-icon preloading, and guards detail README loads with a 10s detached timeout + inline retry.

### 2. Apps — Strict Verified Free `.apk` Store & Safe Installer
- **Fast Two-Stage Progressive Verification**: Immediately verifies the first batch of uncached candidates (Wave 1) and fills remaining verified `.apk` releases silently in Wave 2 without blocking the screen. Uses single-request **GitHub GraphQL batching** when signed in, or a zero-quota **`HEAD` redirect + compact `expanded_assets` HTML** path across a **10-worker** pool backed by persistent `SecurePrefs` APK caching (`ogv_apk_release_cache_v1`) and negative non-APK caching.
- **Only Verified `.apk` Releases Shown**: Searches across `Android`, `APK`, `Android App`, `Mobile App`, `Mobile`, and focused categories, strictly displaying cards if and only if a device-compatible `.apk` binary exists. Checksums, desktop archives, source-only libraries, and non-installable `.aab` play bundles are excluded automatically.
- **Zero-Noise Storefront Cards**: Cards show **only** the app icon/name, release version tag + compatible `.apk` download buttons, and a direct **`Info`** action button.
- **Download Manager, Signer Audit & Permission Guard**:
  - Streams `.apk` binaries over HTTPS from trusted GitHub release hosts directly into public system `Downloads` with live MB/percentage progress.
  - Verifies ZIP/APK magic bytes, SHA-256 digests, requested Android permissions, and certificate signer fingerprints against currently installed packages (`ApkInstaller.kt`).
  - Checks `canRequestPackageInstalls()` (`REQUEST_INSTALL_PACKAGES`) before launching the system installer and automatically resumes installation when permission is granted.

### 3. Spotlight — Vertical "Reels for Developers"
- **120Hz Vertical Swipe Discovery**: Swipe smoothly through repositories in a full-height `VerticalPager` with quick topic pills.
- **5-Second Elevator Pitch**: Rust parses README files into a concise **"What It Is & Solves"** summary with preview hero media.
- **Smart Shuffle & Gestures**: Smart Shuffle deprioritizes previously seen repositories; double-tapping a card triggers haptic feedback and saves it straight to your Vault.
- **One-Tap Card Translation**: Translate non-English summaries and descriptions directly from the card or detail screen while keeping code blocks untouched.

### 4. The Living Vault, Widgets & Friends Co-Watch Rooms
- **Vault Sub-Tabs (`Saved`, `History`, `Starred`, `Watch`, `Friends`)**: Organize bookmarks into custom **Vault Folders**, filter live by `#tag` or personal annotations, search recently viewed repos, sync GitHub stars, and generate Awesome Lists to Public Gists.
- **On-Device App Scanner & Release Radar**: Scans installed Android packages to match them to open-source GitHub repositories, tracks new release tags in background every 6 hours via `WorkManager` (`VaultReleaseWorker`), and updates Home Screen Widgets (`TrendingWidgetProvider` and `VaultReleaseWidgetProvider`).
- **Desktop Handoff Queue**: Queue mobile discoveries for your workstation to generate copyable/QR-shareable Bash & PowerShell `git clone` bundles and `mcp.json` configurations.
- **Serverless Co-Watch Rooms via Random Room PIN**: Collaborate on shared repo watchlists stored exclusively in GitHub Gists (`onegitvault-shared-room.json`). Auto-generates a **6-digit random numeric Room PIN** (`#482915` / `@handle#482915` + copyable room token), automatically links joining partners via Gist comments on sync, highlights multi-member consensus repos, and supports 1-tap saving to Vault.

### 5. AI Lab — MCP Builder & Red-Team Safety Evals
- **MCP Ecosystem & Boilerplate Generator**: Browse Model Context Protocol servers (`database`, `hardware`, `crm`, `figma`, `fastmcp`) and generate ready-to-use `mcp.json`, Python, or TypeScript boilerplate.
- **Deterministic Synthetic Safety Generator**: Build custom red-team suites (`prompt-injection`, `hallucination-trap`, `multilingual-bidi`, `format-boundary`, `tool-abuse`) for domains like RAG, Coding, Finance/Health, or Agents, with formula-injection neutralization and **JSONL / CSV / Promptfoo YAML** exports.
- **Direct Endpoint Probing**: Test OpenAI-compatible or local LLM endpoints (SSRF-guarded host validation) right from your phone.

### 6. Themes, Dev DNA & Auth
- **Obsidian Slate & Dusk Coral Design**: Calm Obsidian Slate dark theme (`#0E131B` -> `#171F2C` with Dusk Coral `#FD746C` and Soft Amber `#FF9A5A` accents), pure **AMOLED** (`#000000`), Light mode, and optional Material You **System Colors** toggle.
- **Dev DNA**: Track daily discovery streaks and export high-DPI OLED social share cards.
- **Secure Auth & Auto-Update**: Sign in with a Classic PAT or **OAuth Device Flow** (stored encrypted via Android Keystore AES-256-GCM in `SecurePrefs`), plus automatic launch update badge detection in the top search bar.

---

## Windows Desktop Observatory (`v2.3.0` — Electron + React + TypeScript)

For desktop workstations, OneGitVault provides a frameless, high-throughput multi-column GitHub command center.

### Visual Preview

<p align="center">
  <img src="assets/screenshots/01-dashboard-4col.png" alt="Desktop Multi-Column Dashboard" width="48%" />
  <img src="assets/screenshots/09-readme-inspector.png" alt="Desktop README & Releases Inspector" width="48%" />
</p>
<p align="center">
  <img src="assets/screenshots/02-search-flyout.png" alt="Ctrl+K Search Flyout" width="48%" />
  <img src="assets/screenshots/04-trending-modal.png" alt="In-App Trending Explorer" width="48%" />
</p>

### Desktop Highlights
- **Frameless Window & Command Search (`Ctrl+K` / `Cmd+K`)**: Custom `TitleBar` with window controls, global command search flyout, quick topic tags, `@user` / `owner/repo` lookup, and `Esc` dismissal.
- **Multi-Column Streaming & Filtering**: Responsive grid/list cards with language filters, star threshold presets (`0+` to `100,000+`), sort controls, 1-click `git clone` copy, and infinite scroll pagination.
- **In-App Trending Explorer**: Daily, Weekly, and Monthly GitHub Trending view with language filters and state-preserving navigation back from repo details.
- **GFM Markdown + DOMPurify README Inspector & Translation**: Renders full repository documentation safely with `marked` + `DOMPurify`, interactive Releases asset browser (download `.exe`, `.zip`, `.tar.gz`, `.apk`), and parallel English README translation (`translateService.ts`).
- **Desktop Vault, Starred Sync & Shared Rooms**: Local bookmarks + secret Gist backup (`onegitvault-bookmarks.json`), live Starred viewer, and Shared Rooms (`onegitvault-shared-room.json`).
- **AI Lab Workstation View**: Full-screen MCP server discovery, MCP blueprint generator, synthetic red-team generator (JSONL / CSV / Promptfoo YAML), and live local/remote endpoint prober (e.g., Ollama on `http://localhost:11434`).
- **5 Pluggable Themes + Silent Upgrades**: Dynamic theme engine (`Prometheus Dark`, `GitHub Dark`, `Ambient Twilight`, `GitHub Light`, `Sand Light`) with OS `prefers-color-scheme` sync, Windows **Git Credential Manager** auto-token lookup (`git credential fill`), and silent **Inno Setup** background updater (`/VERYSILENT /FORCECLOSEAPPLICATIONS`).

---

## Architecture & Repository Layout

```text
OneGitVault/
├── android/
│   ├── android/                         # Android Kotlin + Jetpack Compose app (AGP 8.13, Kotlin 2.0.21, API 24–35)
│   │   ├── app/src/main/java/io/onegitvault/app/
│   │   │   ├── MainActivity.kt          # Root Pager, SearchTopBar pill, FloatingBottomNav
│   │   │   ├── data/                    # ApkInstaller, Models, SecurePrefs, ShareHelper, VaultUtils, QrCodeUtil
│   │   │   ├── rust/                    # RustCore JNI & NativeRepository cache/bridge layer
│   │   │   ├── ui/                      # MainViewModel, Theme, components (Markdown, Shared, VaultDialogs), screens
│   │   │   └── *WidgetProvider / Worker # Trending & Vault Release widgets + 6h WorkManager radar
│   │   └── app/src/main/jniLibs/        # Compiled libonegitvault_core.so (arm64-v8a, armeabi-v7a, x86_64)
│   └── rust-core/                       # Native Rust engine (Edition 2021, ureq, prost Protobuf, jni)
│       ├── proto/                       # JNI & RepoCorpusStore / TasteModelState Protobuf schemas
│       └── src/                         # github_client, cache_brain, curated, shared_vault, ai_lab, readme_parser, habit, models
├── electron/
│   ├── main.cjs                         # Electron 33 Main Process: frameless window, Git Credential Manager, silent updater
│   └── preload.cjs                      # Context-isolated electronAPI bridge
├── src/                                 # Windows Desktop React 18 + TypeScript 5 + Tailwind CSS 3 UI
│   ├── components/                      # TitleBar, SideNav, ProjectCard, RepoDetailView, TrendingView, VaultView, AiLabView, SettingsView
│   ├── context/ThemeContext.tsx         # Dynamic theme provider
│   ├── data/curatedProjects.ts          # Curated categories & offline resilience snapshots
│   ├── hooks/                           # useRepositories, useBookmarks, useGitHubStars
│   ├── services/                        # githubApi, aiLabEngine, gistSync, sharedVault, rateLimit, translateService, updateService
│   └── themes/                          # Prometheus Dark, GitHub Dark, Ambient Twilight, GitHub Light, Sand Light
├── assets/                              # App icons & desktop screenshots
├── OneGitVault.iss                      # Windows Inno Setup installer definition
├── SETUP_ANDROID.md                     # Detailed Android toolchain & build guide
└── LICENSE                              # PolyForm Noncommercial License 1.0.0
```

### Tech Stack Summary
- **Android Mobile:** Kotlin `2.0.21`, Jetpack Compose (Material 3), Coroutines & `StateFlow`, `WorkManager`, Coil, Protobuf (`prost` `0.14.6`), Rust Edition 2021 (`ureq`, `serde`, `jni`) cross-compiled with `cargo-ndk`.
- **Windows Desktop:** Electron `33.2.1`, React `18.3`, TypeScript `5.6`, Vite `5.4`, Tailwind CSS `3.4`, `marked` + `dompurify`, `electron-builder` + Inno Setup 6.

---

## Development & Building from Source

### 1. Clone the Repository
```bash
git clone https://github.com/VKaddala/OneGitVault.git
cd OneGitVault
```

### 2. Run & Package Windows Desktop
Requires **Node.js 18+ / 20+ LTS**.
```bash
npm install
npm start          # Build & launch Electron desktop app locally
npm run dev        # Run Vite frontend dev server
npm run installer  # Package Windows x64 installer (electron-builder)
```

### 3. Test & Build Android Native (Rust + Kotlin)
See [SETUP_ANDROID.md](SETUP_ANDROID.md) for full SDK/NDK setup. Requires **JDK 17**, **Android SDK (API 35)**, **Android NDK**, **Rust**, and **`cargo-ndk`**.
```powershell
# 1. Run Rust tests & build native .so libraries into jniLibs
cd android/rust-core
cargo test
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o ..\android\app\src\main\jniLibs build --release

# 2. Run Android unit tests, lint, and build release APK
cd ../android
.\gradlew.bat testDebugUnitTest lintDebug assembleRelease
```

---

## GitHub Authentication & Rate Limits

OneGitVault works immediately in **Guest Mode** (`60 req/hr` Core REST, `10 req/min` Search) and automatically uses zero-API-quota fallbacks (`github.com/{slug}/releases` HTML + `raw.githubusercontent.com/.../HEAD/README.md`) to conserve quota while browsing APKs and READMEs.

To unlock **5,000 requests/hour**, GitHub **Star/Watch sync**, **Vault Gist Cloud Sync**, and **Co-Watch Rooms**:
1. Connect inside **Settings / Auth** via **OAuth Device Flow**, or generate a [GitHub Personal Access Token (Classic)](https://github.com/settings/tokens/new?description=OneGitVault&scopes=public_repo,gist) with `public_repo` and `gist` scopes.
2. **Android** encrypts your token inside the Android Hardware Keystore (`AES-256-GCM`); **Windows Desktop** can also auto-detect credentials from your local Windows **Git Credential Manager** (`git credential fill`).

---

## License

Copyright © 2026 **VKaddala**.  
Licensed under the **[PolyForm Noncommercial License 1.0.0](LICENSE)**.

- **Permitted:** Inspecting, learning from, compiling, and modifying OneGitVault for personal, educational, or non-commercial use.
- **Not Permitted:** Commercial exploitation, monetization, or redistributing compiled store clones without written permission from the author.
