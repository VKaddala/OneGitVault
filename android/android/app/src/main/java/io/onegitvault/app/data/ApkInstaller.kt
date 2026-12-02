package io.onegitvault.app.data

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.coroutineContext

data class MobileAssetCompatibility(
    val isAndroidPackage: Boolean,
    val isCompatible: Boolean,
    val abiLabel: String? = null,
    val statusBadge: String,
)

object ApkInstaller {

    private val ARM64_REGEX = Regex("(?:^|[^a-z0-9])(arm64[-_]?v8a|aarch64|arm64|v8a)(?:$|[^a-z0-9])")
    private val ARMEABI_V7A_REGEX = Regex("(?:^|[^a-z0-9])(armeabi[-_]?v7a|arm[-_]?v7a?|armv7[a-z]?|arm32|v7a)(?:$|[^a-z0-9])")
    private val X86_64_REGEX = Regex("(?:^|[^a-z0-9])(x86[-_]?64|amd64)(?:$|[^a-z0-9])")
    private val X86_REGEX = Regex("(?:^|[^a-z0-9])(x86(?![-_]?64)|i[36]86)(?:$|[^a-z0-9])")
    private val ARMEABI_REGEX = Regex("(?:^|[^a-z0-9])armeabi(?:$|[^a-z0-9])")
    private val UNIVERSAL_REGEX = Regex("(?:^|[^a-z0-9])(universal|fat)(?:$|[^a-z0-9])|[-_]all(?:[-_.]|$)")

    fun deviceSupportedAbis(): List<String> {
        return runCatching { Build.SUPPORTED_ABIS?.toList().orEmpty() }
            .getOrDefault(emptyList())
            .filter { it.isNotBlank() }
    }

    /**
     * Classifies a GitHub release asset and determines whether it is directly downloadable and
     * installable on this Android device based on package format and CPU ABI compatibility.
     */
    fun detectMobileAsset(
        filename: String,
        contentType: String = "",
        supportedAbis: List<String> = deviceSupportedAbis(),
    ): MobileAssetCompatibility {
        val lower = filename.trim().lowercase(Locale.ROOT)
        val mime = contentType.trim().lowercase(Locale.ROOT)

        return when {
            lower.endsWith(".sha256") || lower.endsWith(".sha512") || lower.endsWith(".sha1") ||
                lower.endsWith(".md5") || lower.endsWith(".sig") || lower.endsWith(".asc") ||
                lower.endsWith(".minisig") || lower.endsWith(".txt") || lower.endsWith(".json") ||
                lower.endsWith(".yml") || lower.endsWith(".yaml") || lower.endsWith(".blockmap") ||
                lower.endsWith(".sbom") || lower.endsWith(".pem") ->
                MobileAssetCompatibility(false, false, null, "Checksum")

            lower.endsWith(".aab") ->
                MobileAssetCompatibility(true, false, null, "Play Bundle")

            lower.endsWith(".xapk") || lower.endsWith(".apks") || lower.endsWith(".apkm") ->
                MobileAssetCompatibility(true, false, null, "Split APK")

            lower.endsWith(".exe") || lower.endsWith(".msi") || lower.endsWith(".msix") ||
                lower.endsWith(".appx") || lower.endsWith(".appxbundle") ->
                MobileAssetCompatibility(false, false, null, "Windows")

            lower.endsWith(".app.tar.gz") || lower.endsWith(".app.zip") ||
                lower.endsWith(".dmg") || lower.endsWith(".pkg") ->
                MobileAssetCompatibility(false, false, null, "macOS")

            lower.endsWith(".pkg.tar.zst") || lower.endsWith(".pkg.tar.xz") ||
                lower.endsWith(".deb") || lower.endsWith(".rpm") || lower.endsWith(".appimage") ||
                lower.endsWith(".flatpak") || lower.endsWith(".snap") ->
                MobileAssetCompatibility(false, false, null, "Linux")

            lower.endsWith(".ipa") ->
                MobileAssetCompatibility(false, false, null, "iOS")

            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") || lower.endsWith(".tar.xz") ||
                lower.endsWith(".tar.bz2") || lower.endsWith(".tar.zst") || lower.endsWith(".tar.lz") ||
                lower.endsWith(".tar") || lower.endsWith(".zip") || lower.endsWith(".7z") ||
                lower.endsWith(".rar") || lower.endsWith(".bz2") || lower.endsWith(".xz") ||
                lower.endsWith(".gz") ->
                MobileAssetCompatibility(false, false, null, "Archive")

            lower.endsWith(".apk") || mime == "application/vnd.android.package-archive" -> {
                val abiLabel = when {
                    UNIVERSAL_REGEX.containsMatchIn(lower) -> "universal"
                    ARM64_REGEX.containsMatchIn(lower) -> "arm64-v8a"
                    ARMEABI_V7A_REGEX.containsMatchIn(lower) -> "armeabi-v7a"
                    X86_64_REGEX.containsMatchIn(lower) -> "x86_64"
                    X86_REGEX.containsMatchIn(lower) -> "x86"
                    ARMEABI_REGEX.containsMatchIn(lower) -> "armeabi"
                    else -> null
                }
                val isCompatible = when {
                    abiLabel == null || abiLabel == "universal" -> true
                    supportedAbis.isEmpty() -> abiLabel != "x86_64" && abiLabel != "x86"
                    else -> supportedAbis.any { it.equals(abiLabel, ignoreCase = true) }
                }
                val badge = when {
                    abiLabel == "universal" -> "Universal APK"
                    abiLabel == null -> "APK"
                    isCompatible -> abiLabel
                    else -> "$abiLabel Only"
                }
                MobileAssetCompatibility(
                    isAndroidPackage = true,
                    isCompatible = isCompatible,
                    abiLabel = abiLabel,
                    statusBadge = badge,
                )
            }

            else -> {
                val hint = when {
                    lower.contains("windows") || lower.contains("win64") || lower.contains("win32") -> "Windows"
                    lower.contains("darwin") || lower.contains("macos") || lower.contains("osx") -> "macOS"
                    lower.contains("linux") -> "Linux"
                    lower.contains("ios") -> "iOS"
                    else -> "Non-Mobile"
                }
                MobileAssetCompatibility(false, false, null, hint)
            }
        }
    }

    fun filterCompatibleMobileApks(
        assets: List<ReleaseAsset>,
        supportedAbis: List<String> = deviceSupportedAbis(),
    ): List<ReleaseAsset> {
        return assets
            .mapNotNull { asset ->
                if (asset.browserDownloadUrl.isBlank()) return@mapNotNull null
                val compat = detectMobileAsset(asset.name, asset.contentType, supportedAbis)
                if (!compat.isCompatible) return@mapNotNull null
                val score = when (val abi = compat.abiLabel) {
                    null -> 50
                    "universal" -> 40
                    else -> {
                        val idx = supportedAbis.indexOfFirst { it.equals(abi, ignoreCase = true) }
                        if (idx >= 0) 100 - idx else 10
                    }
                }
                asset to score
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    fun pickBestMobileApk(
        assets: List<ReleaseAsset>,
        supportedAbis: List<String> = deviceSupportedAbis(),
    ): ReleaseAsset? = filterCompatibleMobileApks(assets, supportedAbis).firstOrNull()

    fun isTrustedDownloadUrl(rawUrl: String): Boolean {
        return try {
            val parsed = URL(rawUrl.trim())
            if (!parsed.protocol.equals("https", ignoreCase = true)) return false
            val host = parsed.host.lowercase(Locale.ROOT)
            host == "github.com" ||
                host == "objects.githubusercontent.com" ||
                host == "release-assets.githubusercontent.com" ||
                host == "github-releases.githubusercontent.com"
        } catch (_: Exception) {
            false
        }
    }

    fun sanitizeApkFilename(raw: String): String {
        val base = File(raw).name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val safe = if (base.isBlank()) "app_release.apk" else base
        return if (safe.lowercase(Locale.ROOT).endsWith(".apk")) safe else "$safe.apk"
    }

    data class DownloadedApkResult(
        val file: File,
        val archiveInfo: InstalledAppSummary?,
        val audit: ApkSecurityAudit,
        val savedToSystemDownloads: Boolean,
    )

    private fun isTrustedRedirectUrl(rawUrl: String): Boolean {
        return try {
            val parsed = URL(rawUrl.trim())
            if (!parsed.protocol.equals("https", ignoreCase = true)) return false
            val host = parsed.host.lowercase(Locale.ROOT)
            host == "github.com" ||
                host.endsWith(".github.com") ||
                host.endsWith(".githubusercontent.com") ||
                host.endsWith(".s3.amazonaws.com") ||
                host == "s3.amazonaws.com"
        } catch (_: Exception) {
            false
        }
    }

    suspend fun downloadApkDirect(
        context: Context,
        downloadUrl: String,
        filename: String,
        expectedSha256: String? = null,
        onProgress: (downloadedBytes: Long, totalBytes: Long, statusText: String) -> Unit = { _, _, _ -> },
    ): Result<DownloadedApkResult> = withContext(Dispatchers.IO) {
        if (!isTrustedDownloadUrl(downloadUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Blocked untrusted download host."))
        }
        val compat = detectMobileAsset(filename)
        if (!compat.isCompatible) {
            val reason = if (compat.abiLabel != null) {
                "Incompatible ABI (${compat.abiLabel}) for this device."
            } else {
                "Download disabled: only mobile-compatible Android APKs are supported."
            }
            return@withContext Result.failure(IllegalArgumentException(reason))
        }

        val appCtx = context.applicationContext
        val cleanName = sanitizeApkFilename(filename)
        val outDir = File(appCtx.cacheDir, "apk_downloads").apply { mkdirs() }
        val partFile = File(outDir, "$cleanName.part")
        val finalFile = File(outDir, cleanName)
        runCatching { partFile.delete() }

        var conn: HttpURLConnection? = null
        try {
            var curUrl = downloadUrl.trim()
            var redirectCount = 0
            while (redirectCount < 6) {
                coroutineContext.ensureActive()
                onProgress(0L, -1L, if (redirectCount == 0) "Connecting to GitHub..." else "Following CDN mirror...")
                val urlObj = URL(curUrl)
                val nextConn = (urlObj.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 12_000
                    readTimeout = 25_000
                    setRequestProperty("User-Agent", "OneGitVault-Android/3.0.1")
                    setRequestProperty("Accept", "*/*")
                    setRequestProperty("Accept-Encoding", "identity")
                }
                val code = nextConn.responseCode
                if (code in setOf(301, 302, 303, 307, 308)) {
                    val loc = nextConn.getHeaderField("Location")?.trim()
                    nextConn.disconnect()
                    if (loc.isNullOrBlank()) {
                        return@withContext Result.failure(IllegalStateException("Redirect location missing (HTTP $code)."))
                    }
                    val resolved = URL(urlObj, loc).toString()
                    if (!isTrustedRedirectUrl(resolved)) {
                        return@withContext Result.failure(SecurityException("Blocked untrusted redirect host."))
                    }
                    curUrl = resolved
                    redirectCount++
                    continue
                }
                conn = nextConn
                break
            }

            val activeConn = conn ?: return@withContext Result.failure(IllegalStateException("Too many redirects."))
            val statusCode = activeConn.responseCode
            if (statusCode !in 200..299) {
                return@withContext Result.failure(IllegalStateException("Download failed (HTTP $statusCode)."))
            }
            val respMime = activeConn.contentType.orEmpty().lowercase(Locale.ROOT)
            if (respMime.contains("text/html")) {
                return@withContext Result.failure(IllegalStateException("Download aborted: server returned a web page instead of an APK file."))
            }

            val totalBytes = activeConn.contentLengthLong
            var downloaded = 0L
            var lastNotifyMs = 0L

            BufferedInputStream(activeConn.inputStream, 64 * 1024).use { input ->
                BufferedOutputStream(FileOutputStream(partFile), 64 * 1024).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        downloaded += n
                        val now = System.currentTimeMillis()
                        if (now - lastNotifyMs >= 100L) {
                            lastNotifyMs = now
                            onProgress(downloaded, totalBytes, "Downloading APK...")
                        }
                    }
                    output.flush()
                }
            }

            if (downloaded <= 0L || !partFile.exists()) {
                return@withContext Result.failure(IllegalStateException("Downloaded APK file is empty."))
            }
            if (!isValidApkZipHeader(partFile)) {
                runCatching { partFile.delete() }
                return@withContext Result.failure(IllegalStateException("Downloaded file is not a valid Android APK archive."))
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            if (!expectedSha256.isNullOrBlank()) {
                onProgress(downloaded, totalBytes, "Verifying SHA-256...")
                val actual = computeSha256(finalFile)
                val expectedHex = expectedSha256.removePrefix("sha256:").trim().lowercase(Locale.ROOT)
                if (actual == null || actual != expectedHex) {
                    finalFile.delete()
                    return@withContext Result.failure(SecurityException("Security abort: APK SHA-256 checksum mismatch!"))
                }
            }

            onProgress(downloaded, totalBytes, "Saving to Downloads & inspecting...")
            val savedPublic = exportApkToSystemDownloads(appCtx, finalFile, cleanName)
            val archiveInfo = inspectApkArchive(appCtx, finalFile)
            val audit = auditApkSecurity(appCtx, finalFile)

            Result.success(
                DownloadedApkResult(
                    file = finalFile,
                    archiveInfo = archiveInfo,
                    audit = audit,
                    savedToSystemDownloads = savedPublic,
                ),
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            runCatching { partFile.delete() }
            throw e
        } catch (e: Exception) {
            runCatching { partFile.delete() }
            Result.failure(e)
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun exportApkToSystemDownloads(context: Context, sourceFile: File, displayName: String): Boolean {
        if (!sourceFile.exists()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: return false
                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(itemUri, doneValues, null, null)
                true
            }.getOrDefault(false)
        } else {
            runCatching {
                @Suppress("DEPRECATION")
                val pubDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (pubDir != null) {
                    pubDir.mkdirs()
                    val dest = File(pubDir, displayName)
                    sourceFile.copyTo(dest, overwrite = true)
                    true
                } else false
            }.getOrDefault(false)
        }
    }

    private val fallbackDownloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun startApkDownload(
        context: Context,
        downloadUrl: String,
        filename: String,
        expectedSha256: String? = null,
        onApkPackageDetected: ((packageName: String, versionName: String) -> Unit)? = null,
        onSecurityAuditReady: ((file: File, audit: ApkSecurityAudit) -> Unit)? = null,
    ): Boolean {
        if (!isTrustedDownloadUrl(downloadUrl)) {
            Toast.makeText(context, "Blocked untrusted download host.", Toast.LENGTH_LONG).show()
            return false
        }
        val compat = detectMobileAsset(filename)
        if (!compat.isCompatible) {
            val reason = if (compat.abiLabel != null) {
                "Incompatible ABI (${compat.abiLabel}) for this device."
            } else {
                "Download disabled: only mobile-compatible Android APKs are supported."
            }
            Toast.makeText(context, reason, Toast.LENGTH_LONG).show()
            return false
        }
        val appCtx = context.applicationContext
        val cleanName = sanitizeApkFilename(filename)
        Toast.makeText(appCtx, "Downloading $cleanName...", Toast.LENGTH_SHORT).show()
        fallbackDownloadScope.launch {
            val res = downloadApkDirect(appCtx, downloadUrl, filename, expectedSha256)
            withContext(Dispatchers.Main) {
                res.onSuccess { done ->
                    done.archiveInfo?.let { info ->
                        onApkPackageDetected?.invoke(info.packageName, info.versionName)
                    }
                    if (onSecurityAuditReady != null) {
                        onSecurityAuditReady.invoke(done.file, done.audit)
                    } else {
                        promptInstallApk(appCtx, done.file)
                    }
                }.onFailure { err ->
                    Toast.makeText(appCtx, err.message ?: "Download failed", Toast.LENGTH_LONG).show()
                }
            }
        }
        return true
    }

    private fun computeSha256(file: File): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { fis ->
                val buf = ByteArray(8192)
                var read = fis.read(buf)
                while (read != -1) {
                    digest.update(buf, 0, read)
                    read = fis.read(buf)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun isValidApkZipHeader(file: File): Boolean {
        return runCatching {
            if (file.length() < 4L) return false
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                fis.read(header) == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }

    fun canInstallPackages(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    }

    fun buildUnknownAppsPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        )
    }

    fun openUnknownAppsPermissionSettings(context: Context): Boolean {
        val primary = buildUnknownAppsPermissionIntent(context).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(primary)
            true
        }.getOrElse {
            val fallback = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }

    fun promptInstallApk(context: Context, apkFile: File): Result<Unit> {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return Result.failure(IllegalStateException("Downloaded APK file is missing or empty."))
        }
        return try {
            if (!canInstallPackages(context)) {
                openUnknownAppsPermissionSettings(context)
                return Result.failure(
                    SecurityException("Permission required: Allow 'Install unknown apps' for OneGitVault."),
                )
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                clipData = ClipData.newRawUri("APK package", apkUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(viewIntent)
                Result.success(Unit)
            } catch (_: Exception) {
                @Suppress("DEPRECATION")
                val fallbackInstall = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                    data = apkUri
                    clipData = ClipData.newRawUri("APK package", apkUri)
                    putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                    putExtra(Intent.EXTRA_RETURN_RESULT, false)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallbackInstall)
                Result.success(Unit)
            }
        } catch (e: Exception) {
            val msg = e.message ?: "Could not launch Android package installer"
            Toast.makeText(context, "Install failed: $msg", Toast.LENGTH_LONG).show()
            Result.failure(e)
        }
    }

    fun estimateCacheMb(context: Context): String {
        val cacheBytes = dirSize(context.cacheDir) + dirSize(context.externalCacheDir) +
            dirSize(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS))
        val mb = cacheBytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }

    fun clearDownloadedApksAndCache(context: Context): Long {
        var cleared = 0L
        context.cacheDir?.let { cleared += clearDir(it) }
        context.externalCacheDir?.let { cleared += clearDir(it) }
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { dlDir ->
            dlDir.listFiles()?.forEach { f ->
                if (f.name.lowercase(Locale.ROOT).endsWith(".apk")) {
                    cleared += f.length()
                    f.delete()
                }
            }
        }
        return cleared
    }

    private fun dirSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var sum = 0L
        dir.listFiles()?.forEach { f ->
            sum += if (f.isDirectory) dirSize(f) else f.length()
        }
        return sum
    }

    private fun clearDir(dir: File): Long {
        var freed = 0L
        dir.listFiles()?.forEach { f ->
            freed += if (f.isDirectory) clearDir(f) else f.length()
            f.delete()
        }
        return freed
    }

    fun inspectApkArchive(context: Context, apkFile: File): InstalledAppSummary? {
        if (!apkFile.exists()) return null
        return runCatching {
            val pm = context.packageManager
            val info: PackageInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
            val pkg = info?.packageName?.takeIf { it.isNotBlank() } ?: return@runCatching null
            val ver = info.versionName.orEmpty().trim()
            val label = info.applicationInfo?.loadLabel(pm)?.toString().orEmpty().ifBlank { pkg }
            InstalledAppSummary(packageName = pkg, appLabel = label, versionName = ver)
        }.getOrNull()
    }

    fun getInstalledAppVersion(context: Context, packageName: String): String? {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isEmpty()) return null
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(cleanPkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(cleanPkg, 0)
            }
            info.versionName?.trim()
        }.getOrNull()
    }

    fun listInstalledLaunchableApps(context: Context): List<InstalledAppSummary> {
        return runCatching {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }
            val seen = HashSet<String>()
            resolved.mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                if (!seen.add(pkg) || pkg == context.packageName) return@mapNotNull null
                val appInfo = ri.activityInfo?.applicationInfo
                val isSys = appInfo != null &&
                    (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                val installer = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        pm.getInstallSourceInfo(pkg).installingPackageName
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getInstallerPackageName(pkg)
                    }
                }.getOrNull()
                val isSideloaded = !isSys && (installer.isNullOrBlank() || installer != "com.android.vending")
                val ver = getInstalledAppVersion(context, pkg).orEmpty()
                val label = ri.loadLabel(pm)?.toString().orEmpty().ifBlank { pkg }
                InstalledAppSummary(
                    packageName = pkg,
                    appLabel = label,
                    versionName = ver,
                    isSystemApp = isSys,
                    isSideloaded = isSideloaded,
                )
            }.sortedBy { it.appLabel.lowercase(Locale.ROOT) }
        }.getOrDefault(emptyList())
    }

    @Suppress("DEPRECATION")
    private fun extractPrimarySignerSha256(info: PackageInfo?): String? {
        if (info == null) return null
        val sig: Signature? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.firstOrNull()
                ?: info.signingInfo?.signingCertificateHistory?.firstOrNull()
        } else {
            info.signatures?.firstOrNull()
        }
        val bytes = sig?.toByteArray() ?: return null
        return runCatching {
            MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun auditFlags(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNATURES
    }

    private fun friendlyPermissionHighlight(perm: String): PermissionHighlight {
        val short = perm.substringAfterLast('.')
        return when {
            perm.contains("BIND_ACCESSIBILITY_SERVICE") -> PermissionHighlight(perm, "Accessibility Service", true)
            perm.contains("SYSTEM_ALERT_WINDOW") -> PermissionHighlight(perm, "Display Over Apps", true)
            perm.contains("REQUEST_INSTALL_PACKAGES") -> PermissionHighlight(perm, "Install Other APKs", true)
            perm.contains("MANAGE_EXTERNAL_STORAGE") -> PermissionHighlight(perm, "All Files Access", true)
            perm.contains("READ_CONTACTS") || perm.contains("WRITE_CONTACTS") -> PermissionHighlight(perm, "Contacts Access", true)
            perm.contains("ACCESS_FINE_LOCATION") || perm.contains("ACCESS_BACKGROUND_LOCATION") -> PermissionHighlight(perm, "Precise / Background Location", true)
            perm.contains("CAMERA") -> PermissionHighlight(perm, "Camera", true)
            perm.contains("RECORD_AUDIO") -> PermissionHighlight(perm, "Microphone", true)
            perm.contains("READ_SMS") || perm.contains("RECEIVE_SMS") -> PermissionHighlight(perm, "SMS Messages", true)
            perm.contains("READ_CALL_LOG") -> PermissionHighlight(perm, "Call Logs", true)
            perm.contains("QUERY_ALL_PACKAGES") -> PermissionHighlight(perm, "Query All Installed Apps", true)
            perm.endsWith(".INTERNET") -> PermissionHighlight(perm, "Network Access", false)
            perm.contains("POST_NOTIFICATIONS") -> PermissionHighlight(perm, "Notifications", false)
            perm.contains("RECEIVE_BOOT_COMPLETED") -> PermissionHighlight(perm, "Run at Startup", false)
            else -> PermissionHighlight(
                perm,
                short.replace('_', ' ').lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() },
                false,
            )
        }
    }

    fun auditApkSecurity(context: Context, apkFile: File): ApkSecurityAudit {
        val pm = context.packageManager
        val flags = auditFlags()
        val archiveInfo: PackageInfo? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            }
        }.getOrNull()

        val pkg = archiveInfo?.packageName.orEmpty().ifBlank { apkFile.nameWithoutExtension }
        val appLabel = archiveInfo?.applicationInfo?.let { ai ->
            ai.sourceDir = apkFile.absolutePath
            ai.publicSourceDir = apkFile.absolutePath
            ai.loadLabel(pm)?.toString()
        }.orEmpty().ifBlank { pkg }
        val apkVer = archiveInfo?.versionName.orEmpty().trim()
        val apkSigner = extractPrimarySignerSha256(archiveInfo)
        val apkPerms = archiveInfo?.requestedPermissions?.toList().orEmpty().distinct()

        val installedInfo: PackageInfo? = if (archiveInfo?.packageName != null) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, flags)
                }
            }.getOrNull()
        } else null

        val installedSigner = extractPrimarySignerSha256(installedInfo)
        val installedVer = installedInfo?.versionName?.trim()
        val installedPerms = installedInfo?.requestedPermissions?.toSet().orEmpty()

        val signerStatus = when {
            installedInfo == null -> SignerMatchStatus.NEW_INSTALL
            apkSigner != null && installedSigner != null && apkSigner.equals(installedSigner, ignoreCase = true) -> SignerMatchStatus.MATCHED
            apkSigner != null && installedSigner != null -> SignerMatchStatus.MISMATCH
            else -> SignerMatchStatus.UNKNOWN
        }

        val diffPerms = if (installedInfo != null) {
            apkPerms.filterNot { installedPerms.contains(it) }
        } else {
            apkPerms
        }.map { friendlyPermissionHighlight(it) }
            .sortedByDescending { it.isSensitive }

        return ApkSecurityAudit(
            packageName = pkg,
            appLabel = appLabel,
            apkVersionName = apkVer,
            installedVersionName = installedVer,
            apkSignerSha256 = apkSigner,
            installedSignerSha256 = installedSigner,
            signerMatchStatus = signerStatus,
            requestedPermissions = apkPerms,
            newPermissions = diffPerms,
        )
    }

    fun findBestMatchingInstalledApp(
        repo: Repository,
        installedApps: List<InstalledAppSummary>,
    ): InstalledAppSummary? {
        if (installedApps.isEmpty()) return null
        val normName = repo.name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        val normOwner = repo.owner.login.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        if (normName.length < 3) return null
        return installedApps.maxByOrNull { app ->
            val pkg = app.packageName.lowercase(Locale.ROOT)
            val labelNorm = app.appLabel.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            var score = 0
            if (labelNorm == normName) score += 80
            else if (labelNorm.contains(normName)) score += 35
            if (pkg.endsWith(".$normName") || pkg.contains(".$normName.")) score += 60
            else if (pkg.contains(normName)) score += 25
            if (normOwner.length >= 3 && pkg.contains(normOwner)) score += 30
            score
        }?.takeIf { candidate ->
            val pkg = candidate.packageName.lowercase(Locale.ROOT)
            val labelNorm = candidate.appLabel.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            labelNorm == normName || pkg.endsWith(".$normName") || pkg.contains(".$normName.")
        }
    }
}
