# OneGitVault

<p align="center">
  <img src="assets/icons/onegitvault.png" alt="OneGitVault Logo" width="112" height="112" />
</p>

<p align="center">
  <strong>OneGitVault is a Spotlighter for Developers — Like Reels & Shorts Scroll for Open-Source Repositories.</strong><br>
  <em>Discover high-impact repositories in seconds, co-watch with friends, generate AI synthetic data, and install APKs securely.</em>
</p>

<p align="center">
  <a href="SETUP_ANDROID.md"><img src="https://img.shields.io/badge/Android-Native_Compose-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android Native Compose" /></a>
  <img src="https://img.shields.io/badge/Rust-Native_Core-000000?style=for-the-badge&logo=rust&logoColor=white" alt="Rust Native Core" />
  <a href="https://github.com/VKaddala/OneGitVault"><img src="https://img.shields.io/badge/Windows-v2.3.0-0078D6?style=for-the-badge&logo=windows&logoColor=white" alt="Windows v2.3.0" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-PolyForm--Noncommercial-blue?style=for-the-badge" alt="License" /></a>
</p>

---

### 📥 Downloads & Releases

| Platform | Latest Version | Package | Download Link |
| :--- | :--- | :--- | :--- |
| **Android Mobile** | **v3.0.1** 🚀 *(Patch & Fix Update)* | `OneGitVault-Android-3.0.1.apk` | [**Download Android APK**](https://github.com/VKaddala/OneGitVault/releases/latest) |
| **Windows Desktop** | **v2.3.0** | `OneGitVault-Setup-2.3.0.exe` (~98 MB) | [**Download Windows Installer**](https://github.com/VKaddala/OneGitVault/releases/tag/v2.3.0) |

---

## 🌟 The Narrative: Why OneGitVault?

> **The way developers discover open source is broken.**  
> We search GitHub, star five interesting libraries at midnight, and promptly forget them forever. We drown in 10,000-word README files just to find out whether a library actually solves our problem.  
> 
> **OneGitVault is a spotlighter for developers — something like an Instagram Reels and YouTube Shorts scroll for open-source repositories.**  
> Swipe up through the world's most exciting repositories, digest 5-second elevator pitches ("What It Is & Solves"), test-drive preview media, and save projects to a **Living Vault**. 

But OneGitVault goes beyond discovery. It includes an **AI Lab** for Model Context Protocol (MCP) and Synthetic Data generation, a **Direct APK Installer** for open-source Android apps, and **Shared Rooms** for collaborative peer-to-peer repository discovery. 

All powered by a blazing-fast **Native Android (Jetpack Compose)** UI and an ultra-performant **Native Rust Core** via JNI & Protobuf on mobile, paired with a heavy-duty **Electron** observatory for Windows.

---

## 📱 OneGitVault for Android — Native Core (v3.0.1)

### 🎬 1. Spotlight Feed — "Reels for Developers"
- **Infinite Vertical Discovery**: Effortlessly swipe through trending repositories like an Instagram or TikTok reel, optimized for 120Hz high-refresh mobile screens.
- **Smart Elevator Pitches**: Say goodbye to endless scrolling. OneGitVault parses complex READMEs and summarizes each project into a **"What It Is & Solves"** executive brief.
- **Smart Shuffle Algorithm**: Seamlessly randomizes the feed while intelligently deduplicating against your recently viewed history to prevent repetitive scrolls.
- **Double-Tap to Vault**: Double-tap any card on screen for an instant haptic tick and glowing animated bookmarking gesture.

### 🧪 2. AI Lab: MCP & Safety Evaluation
- **Model Context Protocol (MCP)**: Discover, filter, and build MCP connectors (Database, Hardware, CRM, Figma). Generate instant FastMCP Python/TypeScript artifacts.
- **Synthetic Data Generator**: Generate bulk test cases for AI red-teaming (Prompt Injection, Hallucination Traps, Format Boundaries) and export as JSONL, CSV, or Promptfoo YAML.
- **Endpoint Stress Test**: Direct-probe local or remote LLM endpoints (e.g., Ollama, OpenAI) with generated edge cases directly from your phone.

### 🤝 3. Collaborative Co-Watch (Shared Rooms)
- **Peer-to-Peer Discovery**: Share curated repositories and notes with friends securely.
- **Secret Gist Backend**: Shared rooms are backed entirely by unlisted Secret GitHub Gists — absolutely zero third-party servers or databases.
- **Instant Join**: Invite friends via dynamic QR codes or deep links (`ogv://room/...`).
- **Conflict-Free Merging**: Seamlessly merge "Your" picks and "Friend's" picks into a unified consensus feed.

### 📦 4. Direct APK Downloader, Permission Guard & Security Auditor
- **Direct HTTPS Streaming & Public Downloads**: Streams `.apk` assets directly from trusted GitHub/CDN URLs with a live MB/percentage progress card, ZIP/APK header & SHA-256 verification, and reliable saving into your device's system `Downloads` folder.
- **Interactive Install Permission & Auto-Resume**: Guides you through Android's `"Install unknown apps"` permission (`REQUEST_INSTALL_PACKAGES`) before launching the installer and automatically resumes installation once granted.
- **Launch Update Badge in Search Bar**: Checks GitHub Releases on launch and surfaces an actionable update pill directly inside the top search bar.
- **Security Auditor & Release Radar**: Analyzes requested APK permissions, verifies cryptographic signer fingerprints against installed apps, and tracks updates for your installed GitHub APKs.

### 🛡️ 5. The Living Vault & Desktop Handoff
- **Local-First Folders**: Organize your saved repositories into custom Vault Folders.
- **Desktop Handoff Queue**: Queue repositories on your phone while commuting, and pull the "Laptop Handoff" list when you get to your IDE.
- **Private Gist Sync**: Back up your entire Vault (bookmarks, folders, annotations, and history) to a private GitHub Gist for cross-device syncing.

### 🧬 6. Habit Tracking & Dev DNA Cards
- **Developer Streaks**: Track your daily repo discovery streaks and rank up (e.g., "Stack Tinkerer" -> "Vault Legend").
- **Pure OLED Social Cards**: Generate stunning, high-DPI social media share cards for your Dev DNA or specific repositories.
- **Fast Spotlight & README Translation**: Tap the symbol-only translate button directly on any Spotlight card (`Translate`) or in README details powered by the Rust `translate_batch` parallel translator, preserving fenced code blocks.

---

## 💻 OneGitVault for Windows — Standalone Desktop Observatory (v2.3.0)

For desktop workstations, OneGitVault delivers an ultra-fast, native command center engineered with **Electron**, **React**, **TypeScript**, and **Tailwind CSS** that eliminates dozens of open browser tabs.

### 🚀 1. Real-Time Repository Streaming & Live Telemetry
- **Infinite Auto-Streaming**: Search and stream through hundreds of millions of open-source projects across GitHub with zero pagination friction or lag.
- **Instant `git clone` Copy**: Single-click clone URL copy with animated visual checkmark feedback.
- **Live Metadata Telemetry**: Color-coded language dots, official SPDX license tags, real-time calendar update timestamps, and compact Star/Fork telemetry.

### 🔥 2. In-App GitHub Trending Explorer
- **Native In-App Modal**: Explore GitHub's trending open-source projects without leaving the desktop workspace.
- **State-Preserving Back Navigation**: Click any trending repository to preview its live documentation and release assets. Press `Esc` to return to your exact trending list, preserving your scroll position and language filters.

### 🔍 3. Global Command Palette (`Ctrl+K` / `Cmd+K`) Search Flyout
- **Instant Hotkey Access**: Press `Ctrl+K` / `Cmd+K` anywhere to reveal a floating, frosted search flyout with instant `Esc` dismissal.
- **Topic & Entity Search**: Search across keywords, curated topics, `owner/repo` identifiers, and `@user` developer handles.

### 📑 4. Markdown Documentation & README Inspector
- **GitHub Flavored Markdown (GFM) Engine**: Renders complete project documentation with code syntax highlighting, responsive tables, callout blocks, and directory trees.
- **DOMPurify Security Sanitization**: Every README is strictly sanitized through DOMPurify to neutralize script injection and malicious payloads in external repositories.

### 📦 5. Official Release Binaries Downloader
- **Direct Asset Inspection**: Dedicated inspector tab to browse official GitHub release tags, version notes, and attached artifacts.
- **One-Click Downloads**: Download executable binaries and release archives (`.exe`, `.zip`, `.tar.gz`, `.apk`) directly to your machine.

---

## 🏗️ Architecture & Technology Stack

OneGitVault is engineered as a unified dual-platform ecosystem: an ultra-responsive native **Android Mobile Companion** paired with a heavy-duty **Windows Desktop Workstation Observatory**.

```text
OneGitVault/
├── android/                 # Android Native Companion 
│   ├── android/app/src/     # Native Android App (Jetpack Compose, Kotlin 2.0+)
│   │   ├── java/.../app/    # Activities, ViewModels, UI Screens, Background Workers
│   │   └── res/layout/      # AppWidgetProvider RemoteViews Layouts
│   └── rust-core/           # Rust Native Engine (JNI, Protobuf)
│       ├── src/             # GitHub API, AI Lab MCP generation, Markdown Parsing, Security
│       └── proto/           # Protobuf definitions for Android <-> Rust JNI bridge
├── electron/                # Desktop Shell (IPC, Window Lifecycle, Silent Updater)
│   ├── main.js              # Main Process: Window lifecycle, native menu, shell IPC
│   └── preload.js           # Preload Bridge: Context-isolated electronAPI bridge
├── src/                     # Desktop React + Tailwind Architecture
│   ├── components/          # TitleBar, CategoryNav, FilterBar, ProjectCard, Modals
│   ├── hooks/               # useRepositories, useBookmarks, useGitHubStars
│   └── services/            # githubApi, rateLimit, gistSync, updateService
└── SETUP_ANDROID.md         # Comprehensive Android Build & Run Guide
```

### 📱 Android Mobile Tech Stack (Mobile Companion)
- **Frontend Architecture**: **Jetpack Compose** (Material 3) with **Kotlin 2.0+**
- **Concurrency & State**: Kotlin Coroutines & Flow (`StateFlow` / `SharedFlow`)
- **Native Rust Core (JNI)**: **Rust (Edition 2021)** engine powering backend APIs, GitHub crawling, Markdown translation, and AI Lab tasks.
- **JNI Communication**: Migrated to **Protobuf (`prost`)** for zero-copy byte array serialization, drastically reducing JNI overhead.
- **Android Native Services**: `AppWidgetProvider` for home screen widgets and `WorkManager` for background Release Radar scanning.
- **Visual Card Export Engine**: Canvas/Bitmap-based rendering engine for generating pure OLED social cards.

### 🖥️ Desktop Application Tech Stack (Windows)
- **Runtime & Desktop Shell**: **Electron 31** (Node.js 20 LTS + Chromium)
- **Frontend Architecture**: **React 18** with **TypeScript 5**
- **Styling & Design System**: **Tailwind CSS 3** with custom GitHub Dark / Light high-contrast tokens
- **Build System & Bundler**: **Vite 5** (Lightning-fast HMR and tree-shaken production bundles)
- **Packaging & Distribution**: **electron-builder** with **Inno Setup 6** (Generates production `.exe` installer with `/VERYSILENT` automated background upgrade support).

---

## 🚀 Quick Setup & Installation

### Option 1: Android Native APK (Recommended for Mobile)
1. Download **`OneGitVault-Android-3.0.1.apk`** from [GitHub Releases](https://github.com/VKaddala/OneGitVault/releases/latest).
2. Install the `.apk` on any device running **Android 8.0 or higher**.
3. Add the **Trending Repo** or **Vault Release Tracker** widget to your home screen!

### Option 2: Windows Installer (Recommended for Desktop)
1. Download **`OneGitVault-Setup-2.3.0.exe`** from [GitHub Releases](https://github.com/VKaddala/OneGitVault/releases/tag/v2.3.0).
2. Run the setup wizard to install with automatic desktop shortcuts.

### Option 3: Run from Source (Development)
```bash
# Clone the repository
git clone https://github.com/VKaddala/OneGitVault.git
cd OneGitVault

# Install Desktop Dependencies & Run
npm install
npm start

# Build & Run Android Companion
# Open the /android/android project in Android Studio (Ladybug or higher)
# Ensure NDK & Rust are installed for JNI compilation.
```

---

## 🔑 GitHub Personal Access Token (Optional)

OneGitVault functions out-of-the-box with unauthenticated public API access (60 requests/hr). To unlock **5,000 requests/hour**, direct **Starring**, and **Cloud Gist Sync**:

1. Generate a [GitHub Personal Access Token (Classic)](https://github.com/settings/tokens/new?description=OneGitVault&scopes=public_repo,gist) with `public_repo` and `gist` scopes.
2. In OneGitVault, tap the **Key / Token** icon in the header or drawer.
3. Paste your token and save. Your token is stored securely in encrypted local storage and communicated strictly with official `api.github.com` endpoints.

---

## 📜 License
Copyright (c) 2026 VKaddala.

This project is licensed under the **PolyForm Noncommercial License 1.0.0** — see the [LICENSE](LICENSE) file for details.

- ✅ **Allowed**: Viewing the source code, opening issues/discussions, and using or modifying the code for personal, educational, or non-commercial purposes.
- ❌ **Not Allowed**: Commercial use, monetization, or publishing compiled builds/clones on the Google Play Store or other app stores without explicit written permission from the author.

Designed and engineered with passion for open source by [VKaddala](https://github.com/VKaddala).
