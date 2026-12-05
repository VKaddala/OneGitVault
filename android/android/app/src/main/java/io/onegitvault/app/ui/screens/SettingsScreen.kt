package io.onegitvault.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.onegitvault.app.BuildConfig
import io.onegitvault.app.data.*
import io.onegitvault.app.ui.MainUiState
import io.onegitvault.app.ui.components.MarkdownRenderer
import io.onegitvault.app.ui.theme.OgvColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: MainUiState,
    onClose: () -> Unit,
    onOpenAuth: () -> Unit,
    onSetTheme: (AppThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSetCompactCards: (Boolean) -> Unit,
    onSaveInterests: (List<String>) -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: (AppUpdateInfo) -> Unit,
    onClearCache: () -> Unit,
    onRefreshFeeds: () -> Unit,
    onBuildBackupJson: () -> String = { "{}" },
    onBuildMarkdownExport: () -> String = { "" },
    onImportBackupJson: (String) -> Unit = {},
    onPushVaultToGist: () -> Unit = {},
    onPullVaultFromGist: () -> Unit = {},
) {
    val context = LocalContext.current
    var cacheText by remember { mutableStateOf(ApkInstaller.estimateCacheMb(context)) }
    var canInstallUnknownApps by remember { mutableStateOf(ApkInstaller.canInstallPackages(context)) }
    val installPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        canInstallUnknownApps = ApkInstaller.canInstallPackages(context)
    }
    val allTopicChoices = listOf("android", "ai", "rust", "kotlin", "python", "typescript", "self-hosted", "security", "mcp")
    var showInterestsPicker by remember { mutableStateOf(false) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(onBuildBackupJson().toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                android.widget.Toast.makeText(context, "Exported Vault backup JSON", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportMdLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(onBuildMarkdownExport().toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                android.widget.Toast.makeText(context, "Exported Vault Markdown", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { raw ->
                onImportBackupJson(raw)
            }
        }
    }

    BackHandler { onClose() }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                        }
                    },
                    title = { Text("Settings", fontWeight = FontWeight.Bold) },
                    actions = {
                        IconButton(onClick = onRefreshFeeds) {
                            Icon(Icons.Rounded.Refresh, "Refresh feeds & quota")
                        }
                    },
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // ─── Section 1: Account & GitHub API Quota Card ───
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (state.user?.avatarUrl != null) {
                                AsyncImage(
                                    model = state.user.avatarUrl,
                                    contentDescription = state.user.login,
                                    modifier = Modifier.size(54.dp).clip(CircleShape),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.VpnKey, null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.isSignedIn) "@${state.user?.login ?: "Authenticated"}" else "Guest Access (Public API)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (state.isSignedIn) "Keystore-encrypted GitHub token active" else "Sign in for 5,000 req/hr & Gist Watch Sync",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        val coreRatio = if (state.rateLimit.coreLimit > 0) {
                            (state.rateLimit.coreRemaining.toFloat() / state.rateLimit.coreLimit.toFloat()).coerceIn(0f, 1f)
                        } else 1f
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Core API Quota", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    "${state.rateLimit.coreRemaining} / ${state.rateLimit.coreLimit} left",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { coreRatio },
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                            )
                        }

                        Button(onClick = onOpenAuth, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Key, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (state.isSignedIn) "Manage GitHub Token / Sign Out" else "Connect GitHub Account")
                        }
                    }
                }

                // ─── Section 2: Appearance & Material You ───
                Text("Appearance & Feed Layout", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Theme Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        val themeItems = listOf(
                            Triple(AppThemeMode.DARK, "Dark", Icons.Rounded.DarkMode),
                            Triple(AppThemeMode.AMOLED, "AMOLED", Icons.Rounded.Contrast),
                            Triple(AppThemeMode.LIGHT, "Light", Icons.Rounded.LightMode),
                            Triple(AppThemeMode.SYSTEM, "Auto", Icons.Rounded.BrightnessAuto),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            themeItems.forEach { (mode, title, icon) ->
                                val selected = state.themeMode == mode
                                Surface(
                                    onClick = { onSetTheme(mode) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(
                                        if (selected) 1.5.dp else 1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = title,
                                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("System Colors", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    if (state.dynamicColor) "Using Android wallpaper colors (Material You)" else "Using Dusk Coral & Obsidian Slate theme colors",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = state.dynamicColor, onCheckedChange = onSetDynamicColor)
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Compact Repository Cards", style = MaterialTheme.typography.bodyLarge)
                                Text("Denser cards in Discover, Trending & Vault lists", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = state.compactCards, onCheckedChange = onSetCompactCards)
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showInterestsPicker = true }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Spotlight Interests", style = MaterialTheme.typography.bodyLarge)
                                Text(state.interests.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Icon(Icons.Rounded.ChevronRight, null)
                        }
                    }
                }

                // ─── Section 3: Data, Backup & Export ───
                Text("Vault Backup & Export", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Export or restore ${state.bookmarks.size} bookmarks, ${state.folders.size} folders, notes, tags, and history locally.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                                    exportJsonLauncher.launch("onegitvault-backup-$date.json")
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Export JSON")
                            }
                            OutlinedButton(
                                onClick = { importJsonLauncher.launch(arrayOf("application/json", "text/*")) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Import JSON")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                                exportMdLauncher.launch("onegitvault-bookmarks-$date.md")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Description, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export Vault as Markdown (.md)")
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("GitHub Secret Gist Sync", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (state.personalGistId.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        ShareHelper.openExternalUrl(context, "https://gist.github.com/${state.personalGistId}")
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text("Open Gist", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = onPushVaultToGist,
                                enabled = !state.gistSyncing,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (state.gistSyncing) "Syncing..." else "Push Gist")
                            }
                            OutlinedButton(
                                onClick = onPullVaultFromGist,
                                enabled = !state.gistSyncing,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Pull Gist")
                            }
                        }
                    }
                }

                // ─── Section 4: Storage & Native Engine ───
                Text("Storage & App Engine", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("APK Downloads & Cache", style = MaterialTheme.typography.bodyLarge)
                                Text("Currently using $cacheText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            FilledTonalButton(onClick = {
                                onClearCache()
                                cacheText = ApkInstaller.estimateCacheMb(context)
                            }) {
                                Icon(Icons.Rounded.DeleteSweep, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Clear")
                            }
                        }

                        HorizontalDivider()

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val stats = state.cacheBrainStats
                            Text("Self-Learning Cache Engine (Protobuf)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Indexed ${stats.corpusRepos} repos · ${stats.indexedTokens} index tokens · ${stats.verifiedApkRepos} verified APKs · ${stats.pinnedRepos} pinned",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "Saved ${stats.totalEtagsSaved} requests via ETag 304 · ${stats.totalCoalescedHits} coalesced hits · ${stats.totalEvents} taste updates",
                                style = MaterialTheme.typography.bodySmall,
                                color = OgvColors.Emerald,
                            )
                            if (stats.topLanguages.isNotEmpty() || stats.topTopics.isNotEmpty()) {
                                val learned = (stats.topLanguages + stats.topTopics).distinct().take(5).joinToString(" · ")
                                Text(
                                    "Learned affinities: $learned",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Install Unknown Apps", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    if (canInstallUnknownApps) {
                                        "Allowed — OneGitVault can launch Android APK installs directly."
                                    } else {
                                        "Required once to install downloaded APKs directly."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (canInstallUnknownApps) {
                                Surface(
                                    color = OgvColors.Emerald.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        "ALLOWED",
                                        color = OgvColors.Emerald,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = {
                                        runCatching {
                                            installPermLauncher.launch(ApkInstaller.buildUnknownAppsPermissionIntent(context))
                                        }.onFailure {
                                            ApkInstaller.openUnknownAppsPermissionSettings(context)
                                        }
                                    },
                                ) {
                                    Icon(Icons.Rounded.Security, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Allow")
                                }
                            }
                        }

                        HorizontalDivider()

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("OneGitVault v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
                                    Text("Native Kotlin + Jetpack Compose + Rust Core", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Surface(
                                    color = OgvColors.Emerald.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text("NATIVE", color = OgvColors.Emerald, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }

                            if (state.updateInfo?.hasUpdate == true) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Update v${state.updateInfo.latestVersion} Ready", style = MaterialTheme.typography.titleSmall, color = OgvColors.Emerald)
                                        if (state.updateInfo.releaseBody.isNotBlank()) {
                                            val previewMd = remember(state.updateInfo.releaseBody) {
                                                state.updateInfo.releaseBody
                                                    .trim()
                                                    .lines()
                                                    .take(8)
                                                    .joinToString("\n")
                                            }
                                            MarkdownRenderer(
                                                markdown = previewMd,
                                                repoFullName = "VKaddala/OneGitVault",
                                                defaultBranch = "main",
                                            )
                                        }
                                        Button(onClick = { onInstallUpdate(state.updateInfo) }, modifier = Modifier.fillMaxWidth()) {
                                            Icon(Icons.Rounded.SystemUpdate, null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Download & Verify APK")
                                        }
                                    }
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onCheckUpdates,
                                    enabled = !state.checkingUpdate,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(if (state.checkingUpdate) "Checking GitHub Releases..." else "Check for Updates")
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showInterestsPicker) {
        var picked by remember { mutableStateOf(state.interests.toSet()) }
        AlertDialog(
            onDismissRequest = { showInterestsPicker = false },
            title = { Text("Spotlight Interests") },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    allTopicChoices.forEach { tag ->
                        FilterChip(
                            selected = picked.contains(tag),
                            onClick = {
                                picked = if (picked.contains(tag) && picked.size > 1) picked - tag else picked + tag
                            },
                            label = { Text(tag) },
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveInterests(picked.toList())
                    showInterestsPicker = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showInterestsPicker = false }) { Text("Cancel") } },
        )
    }
}
