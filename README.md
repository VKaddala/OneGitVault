# OneGitVault

<p align="center">
  <img src="assets/icons/onegitvault.png" alt="OneGitVault Logo" width="112" height="112" />
</p>

<p align="center">
  <strong>OneGitVault is a Spotlighter for Developers — Like Reels & Shorts Scroll for Open-Source Repositories.</strong><br>
  <em>Discover high-impact repositories in seconds, co-watch with friends, generate AI synthetic data, and install APKs securely.</em>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-Native_Compose-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android Native Compose" />
  <img src="https://img.shields.io/badge/Rust-Native_Core-000000?style=for-the-badge&logo=rust&logoColor=white" alt="Rust Native Core" />
  <a href="https://github.com/VKaddala/OneGitVault"><img src="https://img.shields.io/badge/Version-v2.0.2-blue?style=for-the-badge" alt="Version 2.0.2" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-PolyForm--Noncommercial-blue?style=for-the-badge" alt="License" /></a>
</p>

---

## 🌟 The Narrative: Why OneGitVault?

> **The way developers discover open source is broken.**  
> We search GitHub, star five interesting libraries at midnight, and promptly forget them forever. We drown in 10,000-word README files just to find out whether a library actually solves our problem.  
> 
> **OneGitVault is a spotlighter for developers — something like an Instagram Reels and YouTube Shorts scroll for open-source repositories.**  
> Swipe up through the world's most exciting repositories, digest 5-second elevator pitches ("What It Is & Solves"), test-drive preview media, and save projects to a **Living Vault**. 

But OneGitVault goes beyond discovery. It includes an **AI Lab** for Model Context Protocol (MCP) and Synthetic Data generation, a **Direct APK Installer** for open-source Android apps, and **Shared Rooms** for collaborative peer-to-peer repository discovery. 

All powered by a blazing-fast **Native Android (Jetpack Compose)** UI and an ultra-performant **Native Rust Core** via JNI & Protobuf.

---

## 🚀 Core Features (v2.0.2)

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

### 📦 4. Native APK Installer & Security Auditor
- **Direct GitHub Releases**: Download `.apk` release assets directly from GitHub.
- **SHA-256 Checksums**: Validates download integrity against developer-provided digests.
- **Security Auditor**: Before installing, the app analyzes the APK's requested permissions, highlights sensitive capabilities (e.g., "Accessibility Service", "Display Over Apps"), and verifies the cryptographic signer against existing installed versions.
- **Release Radar**: Automatically tracks installed GitHub apps and notifies you when a new release tag drops.

### 🛡️ 5. The Living Vault & Desktop Handoff
- **Local-First Folders**: Organize your saved repositories into custom Vault Folders.
- **Desktop Handoff Queue**: Queue repositories on your phone while commuting, and pull the "Laptop Handoff" list when you get to your IDE.
- **Private Gist Sync**: Back up your entire Vault (bookmarks, folders, annotations, and history) to a private GitHub Gist for cross-device syncing.

### 🧬 6. Habit Tracking & Dev DNA Cards
- **Developer Streaks**: Track your daily repo discovery streaks and rank up (e.g., "Stack Tinkerer" -> "Vault Legend").
- **Pure OLED Social Cards**: Generate stunning, high-DPI social media share cards for your Dev DNA or specific repositories.
- **Smart Translation**: Automatically detects foreign language READMEs (CJK/European) and seamlessly translates them to English in the background without destroying fenced code blocks.

---

## 🏗️ Architecture & Technology Stack

OneGitVault v2 has been completely re-architected from the ground up as a **100% Native Application**.

### 📱 Android Frontend
- **Language**: Kotlin 2.0+
- **UI Toolkit**: Jetpack Compose (Material 3) with dynamic coloring, edge-to-edge rendering, and custom snap-scroll Pager layouts.
- **Concurrency**: Kotlin Coroutines & Flow (`StateFlow` / `SharedFlow`).
- **Image Loading**: Coil (with SVG and GIF decoders).

### 🦀 Rust Native Core (JNI)
- **Language**: Rust (Edition 2021)
- **Bridge**: `jni` crate with a robust `std::panic::catch_unwind` safety boundary.
- **Serialization**: Migrated from JSON overhead to **Protobuf (`prost`)** payloads for high-bandwidth API bridging (zero-copy byte arrays).
- **Networking**: `ureq` (TLS-enabled) for synchronous, lightweight HTTP requests to the GitHub API.
- **Features**: SemVer parsing, Markdown parsing, concurrent GitHub API scatter-gather routines, and OAuth Device Flow polling.

---

## 🔑 GitHub Authentication

OneGitVault functions out-of-the-box with unauthenticated public API access (60 requests/hr). To unlock **5,000 requests/hour**, direct **Starring**, and **Cloud Gist Sync**:

1. Log in securely via the **GitHub OAuth Device Flow** directly inside the app.
2. Alternatively, generate a [GitHub Personal Access Token (Classic)](https://github.com/settings/tokens/new?description=OneGitVault&scopes=public_repo,gist) with `public_repo` and `gist` scopes and paste it into the Auth modal.
3. Your token is stored securely in encrypted local storage and communicated strictly with official `api.github.com` endpoints.

---

## 📜 License
Copyright (c) 2026 VKaddala.

This project is licensed under the **PolyForm Noncommercial License 1.0.0** — see the [LICENSE](LICENSE) file for details.

- ✅ **Allowed**: Viewing the source code, opening issues/discussions, and using or modifying the code for personal, educational, or non-commercial purposes.
- ❌ **Not Allowed**: Commercial use, monetization, or publishing compiled builds/clones on the Google Play Store or other app stores without explicit written permission from the author.

Designed and engineered with passion for open source by [VKaddala](https://github.com/VKaddala).
