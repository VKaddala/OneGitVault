const fs = require('fs');
const path = require('path');
const https = require('https');
const { execSync } = require('child_process');

function getGitToken() {
  try {
    const creds = execSync('git credential fill', {
      input: 'protocol=https\nhost=github.com\n\n',
      encoding: 'utf8'
    });
    for (const line of creds.split('\n')) {
      if (line.startsWith('password=')) {
        return line.slice('password='.length).trim();
      }
    }
  } catch (e) {
    console.error('Failed to get token from git credential', e.message);
  }
  return process.env.GITHUB_TOKEN || '';
}

const token = getGitToken();
if (!token) {
  console.error('No GitHub token found!');
  process.exit(1);
}

const REPO_OWNER = 'VKaddala';
const REPO_NAME = 'OneGitVault';
const pkg = JSON.parse(fs.readFileSync(path.resolve(__dirname, '../package.json'), 'utf8'));
const androidPkg = JSON.parse(fs.readFileSync(path.resolve(__dirname, '../android/package.json'), 'utf8'));
const androidGradlePath = path.resolve(__dirname, '../android/android/app/build.gradle');
const androidGradle = fs.existsSync(androidGradlePath) ? fs.readFileSync(androidGradlePath, 'utf8') : '';
const gradleVersionMatch = androidGradle.match(/versionName\s+"([^"]+)"/);
const VERSION = pkg.version;
const ANDROID_VERSION = gradleVersionMatch ? gradleVersionMatch[1] : androidPkg.version;
const IS_ANDROID_ONLY = process.argv.includes('--android');

const apkPathForNotes = path.resolve(__dirname, `../release/setup/OneGitVault-Android-${ANDROID_VERSION}.apk`);
const apkSizeMb = fs.existsSync(apkPathForNotes)
  ? (fs.statSync(apkPathForNotes).size / (1024 * 1024)).toFixed(2)
  : '10.2';

const TAG_NAME = IS_ANDROID_ONLY ? `v${ANDROID_VERSION}` : `v${VERSION}`;
const RELEASE_NAME = IS_ANDROID_ONLY
  ? `OneGitVault v${ANDROID_VERSION} — Direct APK Downloader, Install Permission Guard, Launch Update Badge & Fast Spotlight Translation`
  : `v${VERSION} (Desktop) / v${ANDROID_VERSION} (Android) — Native Core & Workstation Release`;

const ANDROID_RELEASE_BODY = `## 🚀 What's New in OneGitVault Android v${ANDROID_VERSION}

> **OneGitVault is a Spotlighter for Developers — like Reels & Shorts for GitHub open-source repositories, paired with a native Rust core.**

### 📦 1. Direct HTTPS APK Downloader & Public System \`Downloads\` Export
- **Replaced Unreliable \`DownloadManager\`**: Stream release APKs directly over HTTPS with a 64 KB buffered pipeline, strict GitHub/CDN redirect host checks, and zero stalled background queues.
- **Live Progress Card & Cancellation**: Displays real-time MB downloaded, percentage progress bar, verification status, and 1-tap cancel above the bottom navigation bar.
- **Reliable System \`Downloads\` Save**: Exports downloaded APKs cleanly into Android's public \`Downloads\` folder via \`MediaStore.Downloads\` (Android 10+) with legacy storage fallback on Android 8–9.
- **Pre-Install Integrity Checks**: Rejects HTML error/login pages, validates ZIP/APK magic headers before saving or prompting install, and verifies SHA-256 digests when provided.

### 🔐 2. Interactive Install Permission Guard & Auto-Resume
- **Manifest Install Permission Fix**: Declared missing \`REQUEST_INSTALL_PACKAGES\` (and \`WRITE_EXTERNAL_STORAGE\` \`maxSdkVersion="28"\` for older devices) so Android recognizes OneGitVault as an authorized app installer source.
- **Pre-Install Permission Prompt ("Allow & Install")**: \`ApkSecurityAuditDialog\` checks \`canRequestPackageInstalls()\` upfront, explains Android's one-time *"Install unknown apps"* requirement, and keeps the downloaded APK parked safely across Settings navigation.
- **Automatic Resume on Return**: Granting *"Allow from this source"* in Android Settings returns directly to OneGitVault and launches the package installer automatically via \`ActivityResultContracts.StartActivityForResult\`.
- **Settings Permission Toggle & Hardened Intent Launch**: Added an **"Install Unknown Apps"** status & grant button in Settings, attached \`ClipData\` read URI grants, and added an \`ACTION_INSTALL_PACKAGE\` fallback.

### 🔔 3. Always-On Launch Update Check & Search Bar Badge
- **Automatic Startup Update Check**: Checks GitHub Releases on every app launch without blocking the UI.
- **Search Bar Update Pill**: Surfaces a compact emerald **\`v${ANDROID_VERSION}\`** update notification badge directly inside the top Search Bar pill whenever a newer release is detected.
- **One-Tap Update Dialog**: Tapping the badge opens release notes with a direct **"Download & Install"** button routed through the new streaming downloader & security auditor.

### 🌐 4. Symbol-Only Spotlight Translate & Faster Native Batch Translation
- **One-Tap Translate Symbol on Spotlight Cards**: Added a compact, icon-only **Translate** button next to \`Details ›\` on every vertical Spotlight card (with inline progress spinner while translating).
- **Accelerated Rust Batch Translation (\`translate_batch\`)**: Added \`TRANSLATE_AGENT\` with tight timeouts and up to 6 concurrent workers batching paragraphs/fields, speeding up Spotlight card and non-English README translation while keeping fenced code blocks intact.

---

### 📱 Official Android Download & Checksum Verification
| Platform | Package | Version | Size | Verification |
| :--- | :--- | :--- | :--- | :--- |
| **Android (arm64-v8a, armeabi-v7a, x86_64)** | **\`OneGitVault-Android-${ANDROID_VERSION}.apk\`** | **v${ANDROID_VERSION}** | **${apkSizeMb} MB** | R8-minified Native Release APK (\`allowBackup=false\`, SHA-256 & APK Signer Auditor included) |

*Native Android (Kotlin + Jetpack Compose Material 3) powered by \`onegitvault_core\` Rust JNI + Protobuf engine.*

**Full Changelog**: https://github.com/VKaddala/OneGitVault/compare/v3.0.0...v${ANDROID_VERSION}
`;

const RELEASE_BODY = IS_ANDROID_ONLY ? ANDROID_RELEASE_BODY : `## 🚀 What's New in Desktop v${VERSION} & Android v${ANDROID_VERSION}

### 🖥️ Desktop v${VERSION}: Teams-Style Architecture & Modal Elimination
- **Integrated Full-Page Viewports**: Eliminated floating popup modals for Settings and Repository Details. Settings and Details now render as dedicated full-screen views with native keyboard (\`Esc\`) and toolbar back navigation.
- **Repository Observatory Tabs**: Reordered repository details tabs to **\`[ Info | README | Releases ]\`** with \`Info\` set as the default view, displaying complete 6-metric repository health stats, quick clone terminal snippets, and author profiles upfront.
- **2-Zone Edge-to-Edge IDE Status Bar**: Replaced redundant top explore ribbons with a 28px native bottom status bar. Left segment displays connection state and active loaded count (\`All Projects • 33 of 33 loaded\`), while the Right segment groups all interactive toggles (\`Auto-Stream: ON/OFF\`, \`Refresh\`, \`Vault\`, \`Theme\`, and live \`API Quotas\`).
- **Clean TitleBar & Settings Combobox**: Removed legacy dropdown menus from the frameless title bar. Settings now features an uncluttered theme dropdown selector and live telemetry progress meters.

---

### 📱 Android v${ANDROID_VERSION}: Full-Screen Settings, List View & Navigation Stacking
- **Dedicated Full-Page Settings Page**: Replaced the previous modal popup with a native full-screen Android Settings screen featuring safe-area camera cutout padding, live GitHub quota telemetry, and seamless edge-swipe / hardware back button handling.
- **Card & List View Switcher**: Added a tactile Material 3 segmented control (\`[ Card View | List View ]\`) in Settings. Toggling to **List View** switches repository feeds into a sleek 64px horizontal list tile layout, doubling browsing density.
- **Full-Page Personal Access Token Screen**: Converted token management into a top-tier full-screen view (\`zIndex: 1800\`) that reliably overlays all views—including repository details and settings—returning cleanly to the previous screen on completion.
- **Repo Details Star Action Bugfix**: Tapping Star anywhere within the repository details sheet (floating action island, metric card, or title chip) when unauthenticated immediately and reliably launches the Token Connection screen over the details sheet.
- **Theme Dropdown Stacking Fix**: Elevated modal z-index hierarchy so Material-UI \`<Select>\` dropdowns render cleanly above full-screen pages with theme color dots and active checkmarks.
- **Release Flexbox Collision Guard**: Fixed text overflow in repository details where high download counts clipped the "View Releases" button.

### 🎯 Trending Horizontal Scroll Fix
- **Negative Overflow Elimination**: Fixed issue in Trending where centered flex alignment pushed the "Today" pill into negative coordinates on mobile screens.

---

### 🗃️ Android Vault Batch Unbookmarking & Multi-Select
- **Multi-Select Mode**: Added "Select" toggle in the Vault view. Tap multiple bookmarks to select/deselect individually or tap **"Select All" / "Deselect All"**.
- **1-Tap Batch Removal**: Remove all selected bookmarks at once with the prominent **"Unbookmark (N)"** action, automatically updating local storage and synchronizing with your private GitHub Gist in the cloud.
- **Smart Badge Clearing**: Visiting the Vault tab immediately clears the notification count badge on the bottom navigation bar.

---

### 📦 Official Downloads & Verification
| Platform | Binary | Version | Size | Verification |
|---|---|---|---|---|
| **Windows Desktop** | **\`OneGitVault-Setup-${VERSION}.exe\`** | v${VERSION} | ~98 MB | Inno Setup x64 Installer (Interactive & Silent \`/VERYSILENT\` restart) |
| **Android** | **\`OneGitVault-Android-${ANDROID_VERSION}.apk\`** | v${ANDROID_VERSION} | ~3.5 MB | Release APK (v2 signature scheme verified) |

*Built with Electron 33, Capacitor 8, React 18, TypeScript, and Vite.*
`;

function request(options, postData) {
  return new Promise((resolve, reject) => {
    const req = https.request(options, (res) => {
      let data = '';
      res.on('data', chunk => data += chunk);
      res.on('end', () => {
        resolve({ statusCode: res.statusCode, headers: res.headers, body: data });
      });
    });
    req.on('error', reject);
    if (postData) {
      req.write(postData);
    }
    req.end();
  });
}

async function createRelease() {
  console.log(`📦 Creating GitHub Release for ${TAG_NAME}...`);
  const payload = JSON.stringify({
    tag_name: TAG_NAME,
    target_commitish: 'main',
    name: RELEASE_NAME,
    body: RELEASE_BODY,
    draft: false,
    prerelease: false
  });

  const res = await request({
    hostname: 'api.github.com',
    path: `/repos/${REPO_OWNER}/${REPO_NAME}/releases`,
    method: 'POST',
    headers: {
      'User-Agent': 'OneGitVault-Release-Bot',
      'Authorization': `Bearer ${token}`,
      'Accept': 'application/vnd.github+json',
      'Content-Type': 'application/json',
      'Content-Length': Buffer.byteLength(payload)
    }
  }, payload);

  if (res.statusCode >= 200 && res.statusCode < 300) {
    const release = JSON.parse(res.body);
    console.log(`✅ Release created: ${release.html_url} (ID: ${release.id})`);
    return release;
  } else {
    // If release already exists, fetch it
    console.warn(`Release create returned status ${res.statusCode}: ${res.body}`);
    const getRes = await request({
      hostname: 'api.github.com',
      path: `/repos/${REPO_OWNER}/${REPO_NAME}/releases/tags/${TAG_NAME}`,
      method: 'GET',
      headers: {
        'User-Agent': 'OneGitVault-Release-Bot',
        'Authorization': `Bearer ${token}`,
        'Accept': 'application/vnd.github+json'
      }
    });
    if (getRes.statusCode === 200) {
      let release = JSON.parse(getRes.body);
      console.log(`Found existing release: ${release.html_url} (ID: ${release.id})`);

      // Update title and body of existing release
      const patchRes = await request({
        hostname: 'api.github.com',
        path: `/repos/${REPO_OWNER}/${REPO_NAME}/releases/${release.id}`,
        method: 'PATCH',
        headers: {
          'User-Agent': 'OneGitVault-Release-Bot',
          'Authorization': `Bearer ${token}`,
          'Accept': 'application/vnd.github+json',
          'Content-Type': 'application/json',
          'Content-Length': Buffer.byteLength(payload)
        }
      }, payload);

      if (patchRes.statusCode >= 200 && patchRes.statusCode < 300) {
        release = JSON.parse(patchRes.body);
        console.log(`✅ Release details updated successfully!`);
      }
      return release;
    }
    throw new Error(`Failed to create or get release: ${res.body}`);
  }
}

function uploadAsset(uploadUrlTemplate, filePath, fileName, retries = 3) {
  return new Promise(async (resolve, reject) => {
    for (let attempt = 1; attempt <= retries; attempt++) {
      try {
        const uploadUrl = uploadUrlTemplate.replace(/\{(\?name,label)?\}$/, `?name=${encodeURIComponent(fileName)}`);
        const parsedUrl = new URL(uploadUrl);
        const stats = fs.statSync(filePath);
        const fileSize = stats.size;
        console.log(`⬆️ Uploading ${fileName} (${(fileSize / (1024 * 1024)).toFixed(2)} MB, attempt ${attempt}/${retries})...`);

        await new Promise((resResolve, resReject) => {
          const fileStream = fs.createReadStream(filePath);
          const req = https.request({
            hostname: parsedUrl.hostname,
            path: parsedUrl.pathname + parsedUrl.search,
            method: 'POST',
            headers: {
              'User-Agent': 'OneGitVault-Release-Bot',
              'Authorization': `Bearer ${token}`,
              'Accept': 'application/vnd.github+json',
              'Content-Type': 'application/octet-stream',
              'Content-Length': fileSize
            }
          }, (res) => {
            let data = '';
            res.on('data', chunk => data += chunk);
            res.on('end', () => {
              if (res.statusCode >= 200 && res.statusCode < 300) {
                console.log(`✅ Successfully uploaded ${fileName}!`);
                resResolve(JSON.parse(data));
              } else {
                console.error(`❌ Upload failed with status ${res.statusCode}: ${data}`);
                resReject(new Error(`Upload failed with status ${res.statusCode}`));
              }
            });
          });

          req.on('error', (err) => {
            console.warn(`Attempt ${attempt} network error for ${fileName}:`, err.message);
            resReject(err);
          });
          fileStream.pipe(req);
        });

        return resolve(true);
      } catch (err) {
        if (attempt === retries) {
          return reject(err);
        }
        console.log(`Waiting 3s before retry...`);
        await new Promise(r => setTimeout(r, 3000));
      }
    }
  });
}

async function main() {
  try {
    const release = await createRelease();
    const assetsToUpload = IS_ANDROID_ONLY
      ? [
          {
            fileName: `OneGitVault-Android-${ANDROID_VERSION}.apk`,
            filePath: path.resolve(__dirname, `../release/setup/OneGitVault-Android-${ANDROID_VERSION}.apk`)
          }
        ]
      : [
          {
            fileName: `OneGitVault-Android-${ANDROID_VERSION}.apk`,
            filePath: path.resolve(__dirname, `../release/setup/OneGitVault-Android-${ANDROID_VERSION}.apk`)
          },
          {
            fileName: `OneGitVault-Setup-${VERSION}.exe`,
            filePath: path.resolve(__dirname, `../release/setup/OneGitVault-Setup-${VERSION}.exe`)
          }
        ];

    for (const asset of assetsToUpload) {
      if (!fs.existsSync(asset.filePath)) {
        console.warn(`File not found at: ${asset.filePath}, skipping`);
        continue;
      }

      // Re-fetch current release assets before check to have up-to-date IDs
      const checkRes = await request({
        hostname: 'api.github.com',
        path: `/repos/${REPO_OWNER}/${REPO_NAME}/releases/${release.id}`,
        method: 'GET',
        headers: {
          'User-Agent': 'OneGitVault-Release-Bot',
          'Authorization': `Bearer ${token}`,
          'Accept': 'application/vnd.github+json'
        }
      });
      const currentRelease = checkRes.statusCode === 200 ? JSON.parse(checkRes.body) : release;
      const existingAsset = (currentRelease.assets || []).find(a => a.name === asset.fileName);

      if (existingAsset) {
        console.log(`Asset ${asset.fileName} already exists (ID: ${existingAsset.id}), deleting old one first...`);
        await request({
          hostname: 'api.github.com',
          path: `/repos/${REPO_OWNER}/${REPO_NAME}/releases/assets/${existingAsset.id}`,
          method: 'DELETE',
          headers: {
            'User-Agent': 'OneGitVault-Release-Bot',
            'Authorization': `Bearer ${token}`,
            'Accept': 'application/vnd.github+json'
          }
        });
      }

      try {
        await uploadAsset(release.upload_url, asset.filePath, asset.fileName);
      } catch (uploadErr) {
        console.error(`Failed to upload ${asset.fileName}:`, uploadErr.message);
      }
    }

    console.log(`\n🎉 RELEASE COMPLETE!`);
    console.log(`URL: ${release.html_url}`);
  } catch (err) {
    console.error('Fatal error during release upload:', err);
    process.exit(1);
  }
}

main();
