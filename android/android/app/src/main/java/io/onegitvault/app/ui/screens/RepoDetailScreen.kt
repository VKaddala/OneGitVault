package io.onegitvault.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.onegitvault.app.data.*
import io.onegitvault.app.ui.components.MarkdownLazyViewer
import io.onegitvault.app.ui.components.MarkdownRenderer
import io.onegitvault.app.ui.components.RepoCompareDialog
import io.onegitvault.app.ui.components.ZoomableImageViewerDialog
import io.onegitvault.app.ui.theme.OgvColors
import io.onegitvault.app.ui.theme.formatCompactCount
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.floor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RepoDetailScreen(
    repo: Repository,
    bundle: RepoDetailBundle?,
    loading: Boolean,
    isOfflineSnapshot: Boolean = false,
    isBookmarked: Boolean,
    isWatching: Boolean,
    annotation: VaultAnnotation?,
    installedApps: List<InstalledAppSummary> = emptyList(),
    vaultBookmarks: List<Repository> = emptyList(),
    annotations: Map<String, VaultAnnotation> = emptyMap(),
    translatedMarkdown: String?,
    isTranslated: Boolean,
    isTranslating: Boolean,
    onDismiss: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleStar: () -> Unit,
    onToggleWatch: () -> Unit,
    onCoWatch: () -> Unit,
    onToggleTranslate: () -> Unit,
    onRetryLoad: () -> Unit = {},
    onToggleDesktopQueue: () -> Unit = {},
    onSaveAnnotation: (note: String, tags: List<String>) -> Unit,
    onLinkInstalledApp: (packageName: String, installedVersion: String) -> Unit = { _, _ -> },
    onOpenRepo: (Repository) -> Unit = {},
    onDownloadApk: (ReleaseAsset) -> Unit,
) {
    val context = LocalContext.current
    var activeSection by remember(repo.id) { mutableIntStateOf(0) }
    val effectiveWatching = isWatching || bundle?.viewerIsWatching == true
    val starred = bundle?.viewerHasStarred == true

    val releasesList = remember(bundle, repo.latestRelease) {
        bundle?.releases?.ifEmpty { listOfNotNull(repo.latestRelease) }
            ?: listOfNotNull(repo.latestRelease)
    }
    val deviceAbis = remember { ApkInstaller.deviceSupportedAbis() }
    val apkAssets = remember(bundle, releasesList, deviceAbis) {
        val raw = bundle?.apkAssets?.ifEmpty {
            releasesList.flatMap { it.assets }
        } ?: releasesList.flatMap { it.assets }
        ApkInstaller.filterCompatibleMobileApks(raw, deviceAbis)
    }
    val totalReleaseDownloads = remember(releasesList) {
        releasesList.sumOf { rel -> rel.assets.sumOf { it.downloadCount } }
    }
    val releaseCount = releasesList.size

    BackHandler { onDismiss() }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Scaffold(
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                val avatarReq = remember(repo.owner.avatarUrl, repo.owner.login) {
                                    ImageRequest.Builder(context)
                                        .data(repo.owner.avatarUrl.ifEmpty { "https://github.com/${repo.owner.login}.png?size=80" })
                                        .size(84, 84)
                                        .crossfade(false)
                                        .build()
                                }
                                AsyncImage(
                                    model = avatarReq,
                                    contentDescription = repo.owner.login,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        repo.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (isOfflineSnapshot) {
                                            "by ${repo.owner.login.ifBlank { repo.fullName.substringBefore('/') }} · Offline copy"
                                        } else {
                                            "by ${repo.owner.login.ifBlank { repo.fullName.substringBefore('/') }}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOfflineSnapshot) OgvColors.Amber else MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        },
                        actions = {
                            val canTranslate = !bundle?.readmeMarkdown.isNullOrBlank() || !repo.description.isNullOrBlank()
                            FilledTonalIconButton(
                                onClick = {
                                    if (activeSection != 1) activeSection = 1
                                    onToggleTranslate()
                                },
                                enabled = !isTranslating && canTranslate,
                                modifier = Modifier.size(38.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = if (isTranslated) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent,
                                    contentColor = if (isTranslated) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    disabledContainerColor = Color.Transparent,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Translate,
                                    contentDescription = when {
                                        isTranslating -> "Translating to English"
                                        isTranslated -> "Show original README"
                                        else -> "Translate to English"
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    ShareHelper.shareText(context, repo.fullName, "${repo.fullName} — ${repo.htmlUrl}")
                                },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share", modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = { ShareHelper.openExternalUrl(context, repo.htmlUrl) },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open on GitHub", modifier = Modifier.size(20.dp))
                            }
                        },
                    )
                    // Single top global loading progress indicator for detail & translation
                    if (loading || isTranslating) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp),
                        )
                    }
                }
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                // Clean Borderless Tonal Action Bar + Balanced Segmented Section Switcher
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val inQueue = annotation?.inDesktopQueue == true
                    val headerActions = listOf(
                        HeaderActionSpec(if (starred) "Starred" else "Star", Icons.Rounded.Star, starred, onToggleStar),
                        HeaderActionSpec(if (isBookmarked) "Saved" else "Save", Icons.Rounded.Bookmark, isBookmarked, onToggleBookmark),
                        HeaderActionSpec(if (effectiveWatching) "Watching" else "Watch", Icons.Rounded.NotificationsActive, effectiveWatching, onToggleWatch),
                        HeaderActionSpec("Room", Icons.Rounded.GroupAdd, false, onCoWatch),
                        HeaderActionSpec(if (inQueue) "Queued" else "Laptop", Icons.Rounded.LaptopMac, inQueue, onToggleDesktopQueue),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        headerActions.forEach { act ->
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = act.onClick),
                                shape = RoundedCornerShape(12.dp),
                                color = if (act.selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = act.icon,
                                        contentDescription = act.label,
                                        tint = if (act.selected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = act.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (act.selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (act.selected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        listOf("Overview", "README", "Releases ($releaseCount)").forEachIndexed { idx, label ->
                            SegmentedButton(
                                selected = activeSection == idx,
                                onClick = { activeSection = idx },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                                icon = {},
                            ) {
                                Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                when (activeSection) {
                    0 -> RepoOverviewTab(
                        repo = repo,
                        bundle = bundle,
                        apkAssets = apkAssets,
                        releaseCount = releaseCount,
                        totalReleaseDownloads = totalReleaseDownloads,
                        starred = starred,
                        isBookmarked = isBookmarked,
                        annotation = annotation,
                        installedApps = installedApps,
                        vaultBookmarks = vaultBookmarks,
                        annotations = annotations,
                        onToggleStar = onToggleStar,
                        onToggleBookmark = onToggleBookmark,
                        onOpenReadmeTab = { activeSection = 1 },
                        onOpenReleasesTab = { activeSection = 2 },
                        onDownloadApk = onDownloadApk,
                        onSaveAnnotation = onSaveAnnotation,
                        onLinkInstalledApp = onLinkInstalledApp,
                        onOpenRepo = onOpenRepo,
                        modifier = Modifier.weight(1f),
                    )

                    1 -> {
                        val rawMd = bundle?.readmeMarkdown?.trim().orEmpty()
                        val displayMd = if (isTranslated && !translatedMarkdown.isNullOrBlank()) {
                            translatedMarkdown
                        } else {
                            rawMd.ifBlank { repo.description ?: "No README found." }
                        }
                        when {
                            loading && rawMd.isEmpty() -> {
                                var showSlowRetry by remember(repo.id, loading) { mutableStateOf(false) }
                                LaunchedEffect(repo.id, loading) {
                                    if (loading) {
                                        kotlinx.coroutines.delay(3_500L)
                                        showSlowRetry = true
                                    }
                                }
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(30.dp))
                                        Text(
                                            "Loading README...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (showSlowRetry) {
                                            OutlinedButton(
                                                onClick = onRetryLoad,
                                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                            ) {
                                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Retry", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }
                                }
                            }
                            else -> {
                                val fallbackOnly = !loading && (bundle == null || rawMd.isEmpty() || rawMd == repo.description.orEmpty().trim())
                                MarkdownLazyViewer(
                                    markdown = displayMd,
                                    repoFullName = repo.fullName,
                                    defaultBranch = repo.defaultBranch,
                                    modifier = Modifier.weight(1f),
                                    headerContent = if (fallbackOnly) {
                                        {
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Icon(Icons.Rounded.Description, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                                    Text(
                                                        if (bundle == null) "README couldn't load — tap Retry."
                                                        else "Showing repository overview (no standalone README file).",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    FilledTonalButton(
                                                        onClick = onRetryLoad,
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                        modifier = Modifier.height(30.dp),
                                                    ) {
                                                        Text("Retry", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                            }
                                        }
                                    } else null,
                                )
                            }
                        }
                    }

                    else -> RepoReleasesTab(
                        repo = repo,
                        releasesList = releasesList,
                        onDownloadApk = onDownloadApk,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepoOverviewTab(
    repo: Repository,
    bundle: RepoDetailBundle?,
    apkAssets: List<ReleaseAsset>,
    releaseCount: Int,
    totalReleaseDownloads: Long,
    starred: Boolean,
    isBookmarked: Boolean,
    annotation: VaultAnnotation?,
    installedApps: List<InstalledAppSummary>,
    vaultBookmarks: List<Repository>,
    annotations: Map<String, VaultAnnotation>,
    onToggleStar: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenReadmeTab: () -> Unit,
    onOpenReleasesTab: () -> Unit,
    onDownloadApk: (ReleaseAsset) -> Unit,
    onSaveAnnotation: (note: String, tags: List<String>) -> Unit,
    onLinkInstalledApp: (packageName: String, installedVersion: String) -> Unit,
    onOpenRepo: (Repository) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var isEditingNote by remember(repo.id) { mutableStateOf(false) }
    var noteDraft by remember(repo.id, annotation?.note) { mutableStateOf(annotation?.note.orEmpty()) }
    var isAddingTag by remember(repo.id) { mutableStateOf(false) }
    var tagDraft by remember(repo.id) { mutableStateOf("") }
    var copiedClone by remember(repo.id) { mutableStateOf(false) }
    var zoomHeroUrl by remember(repo.id) { mutableStateOf<String?>(null) }
    var showAppPicker by remember(repo.id) { mutableStateOf(false) }
    var showComparePicker by remember(repo.id) { mutableStateOf(false) }
    var compareTarget by remember(repo.id) { mutableStateOf<Repository?>(null) }

    val cloneCmd = "git clone ${repo.cloneUrl.ifBlank { "https://github.com/${repo.fullName}.git" }}"
    val ghCloneCmd = "gh repo clone ${repo.fullName}"
    val matchedApp = remember(repo.id, annotation?.installedPackage, installedApps) {
        val byPkg = annotation?.installedPackage?.let { pkg -> installedApps.find { it.packageName == pkg } }
        byPkg ?: ApkInstaller.findBestMatchingInstalledApp(repo, installedApps)
    }
    val effectivePkg = annotation?.installedPackage ?: matchedApp?.packageName
    val effectiveInstalledVer = matchedApp?.versionName?.takeIf { it.isNotBlank() } ?: annotation?.installedVersion
    val latestReleaseTag = bundle?.releases?.firstOrNull()?.tagName ?: repo.latestRelease?.tagName
    val versionStatus = remember(effectiveInstalledVer, latestReleaseTag) {
        VaultUtils.compareReleaseVersions(effectiveInstalledVer, latestReleaseTag)
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Description + Status Badges Card
        item(key = "desc_card") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = repo.description?.takeIf { it.isNotBlank() } ?: "Open-source GitHub repository.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        repo.language?.takeIf { it.isNotBlank() }?.let { lang ->
                            SuggestionChip(onClick = {}, label = { Text(lang) })
                        }
                        if (apkAssets.isNotEmpty() || repo.hasApks) {
                            SuggestionChip(
                                onClick = onOpenReleasesTab,
                                icon = { Icon(Icons.Rounded.Android, null, tint = OgvColors.Emerald, modifier = Modifier.size(15.dp)) },
                                label = { Text(if (apkAssets.isNotEmpty()) "${apkAssets.size} APK(s)" else "APK Ready") },
                            )
                        }
                        repo.license?.let { lic ->
                            val label = lic.spdxId.ifBlank { lic.name }
                            if (label.isNotBlank()) {
                                SuggestionChip(
                                    onClick = {},
                                    icon = { Icon(Icons.Rounded.Gavel, null, modifier = Modifier.size(14.dp)) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. 6-Metric Key Stats Grid (2x3)
        item(key = "metrics_grid") {
            val metrics = listOf(
                Triple("Stars", formatCompactCount(repo.stargazersCount + if (starred) 1 else 0), Icons.Rounded.Star),
                Triple("Forks", formatCompactCount(repo.forksCount), Icons.AutoMirrored.Rounded.CallSplit),
                Triple("Watchers", formatCompactCount(if (repo.watchersCount > 0) repo.watchersCount else repo.stargazersCount), Icons.Rounded.Visibility),
                Triple("Issues", formatCompactCount(repo.openIssuesCount), Icons.Rounded.BugReport),
                Triple("Language", repo.language ?: "Docs", Icons.Rounded.Code),
                Triple("License", repo.license?.spdxId?.ifBlank { repo.license.name } ?: "Open Source", Icons.Rounded.Gavel),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                metrics.chunked(2).forEachIndexed { rowIdx, pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEachIndexed { colIdx, (label, valText, icon) ->
                            val isStarTile = rowIdx == 0 && colIdx == 0
                            OverviewMetricTile(
                                label = label,
                                value = valText,
                                icon = icon,
                                highlighted = isStarTile && starred,
                                onClick = if (isStarTile) onToggleStar else null,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // 3. Android APK & Releases Highlight Card
        if (apkAssets.isNotEmpty() || releaseCount > 0) {
            item(key = "release_highlight") {
                val topApk = apkAssets.firstOrNull()
                val topCompat = remember(topApk) {
                    topApk?.let { ApkInstaller.detectMobileAsset(it.name, it.contentType) }
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (topApk != null) OgvColors.Emerald.copy(alpha = 0.08f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (topApk != null) OgvColors.Emerald.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (topApk != null && topCompat != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.Android, null, tint = OgvColors.Emerald, modifier = Modifier.size(24.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Compatible APK Available (${topCompat.statusBadge})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = OgvColors.Emerald,
                                    )
                                    val mb = topApk.size / (1024.0 * 1024.0)
                                    Text(
                                        String.format(Locale.US, "%s · %.1f MB", topApk.name, mb),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Button(
                                    onClick = { onDownloadApk(topApk) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Install")
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.DesktopWindows,
                                    null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "No Mobile-Compatible APK",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        "Downloads are disabled for desktop or incompatible ABI assets.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "$releaseCount release(s) · ${formatCompactCount(totalReleaseDownloads)} asset downloads",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onOpenReleasesTab) {
                                Text("View Releases →")
                            }
                        }
                    }
                }
            }
        }

        // 4. README Highlights & Preview Card
        val heroUrl = bundle?.summary?.heroMediaUrl
        val highlights = bundle?.summary?.highlights.orEmpty()
        if (!heroUrl.isNullOrBlank() || highlights.isNotEmpty()) {
            item(key = "highlights_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("README Highlights", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            TextButton(onClick = onOpenReadmeTab) {
                                Text("Full README →")
                            }
                        }
                        if (!heroUrl.isNullOrBlank()) {
                            var heroFailed by remember(heroUrl) { mutableStateOf(false) }
                            if (!heroFailed) {
                                val heroReq = remember(heroUrl) {
                                    ImageRequest.Builder(context)
                                        .data(heroUrl)
                                        .size(720, 400)
                                        .allowHardware(false)
                                        .crossfade(false)
                                        .build()
                                }
                                AsyncImage(
                                    model = heroReq,
                                    contentDescription = "Repository preview",
                                    onError = { heroFailed = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 200.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { zoomHeroUrl = heroUrl },
                                    contentScale = ContentScale.Fit,
                                )
                            }
                        }
                        highlights.take(4).forEach { hl ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("•", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                Text(hl, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        // 5. Repository Specifications & Activity Card
        item(key = "specs_card") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Storage, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Text("Repository Specifications", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    SpecRow("Default Branch", repo.defaultBranch.ifBlank { "main" }, monospace = true)
                    if (repo.createdAt.isNotBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SpecRow("Created", formatIsoDate(repo.createdAt))
                    }
                    if (repo.pushedAt.isNotBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SpecRow("Last Commit (Pushed)", "${formatIsoDate(repo.pushedAt)} (${formatRelativeDays(repo.pushedAt)})")
                    }
                    if (repo.updatedAt.isNotBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SpecRow("Last Updated", "${formatIsoDate(repo.updatedAt)} (${formatRelativeDays(repo.updatedAt)})")
                    }
                }
            }
        }

        // 6. Author / Organization Card
        item(key = "author_card") {
            val ownerLogin = repo.owner.login.ifBlank { repo.fullName.substringBefore('/') }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AsyncImage(
                        model = repo.owner.avatarUrl.ifEmpty { "https://github.com/$ownerLogin.png?size=80" },
                        contentDescription = ownerLogin,
                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Author / Organization", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(ownerLogin, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(onClick = {
                        ShareHelper.openExternalUrl(context, repo.owner.htmlUrl.ifBlank { "https://github.com/$ownerLogin" })
                    }) {
                        Text("Profile")
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        // 7. Quick Developer Tools (git clone, gh cli, Installed APK Tracker, Compare)
        item(key = "git_clone_card") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.Terminal, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(
                                cloneCmd,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    copiedClone = true
                                    ShareHelper.copyText(context, "git clone", cloneCmd, "Copied git clone command")
                                },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    if (copiedClone) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy git clone",
                                    tint = if (copiedClone) OgvColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AssistChip(
                                onClick = { ShareHelper.copyText(context, "gh cli", ghCloneCmd, "Copied: $ghCloneCmd") },
                                leadingIcon = { Icon(Icons.Rounded.Code, null, modifier = Modifier.size(15.dp)) },
                                label = { Text("Copy gh cli") },
                            )
                            if (apkAssets.isNotEmpty() || repo.hasApks || effectivePkg != null) {
                                AssistChip(
                                    onClick = { showAppPicker = true },
                                    leadingIcon = { Icon(Icons.Rounded.Android, null, tint = if (effectivePkg != null) OgvColors.Emerald else MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp)) },
                                    label = {
                                        Text(
                                            when {
                                                versionStatus == ReleaseVersionStatus.UPDATE_AVAILABLE && !effectiveInstalledVer.isNullOrBlank() ->
                                                    "Installed v${VaultUtils.formatCleanVersion(effectiveInstalledVer)} (Update)"
                                                !effectiveInstalledVer.isNullOrBlank() ->
                                                    "Installed v${VaultUtils.formatCleanVersion(effectiveInstalledVer)}"
                                                effectivePkg != null -> "Linked: $effectivePkg"
                                                else -> "Link Installed App"
                                            },
                                        )
                                    },
                                )
                            }
                            if (vaultBookmarks.any { it.id != repo.id }) {
                                AssistChip(
                                    onClick = { showComparePicker = true },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.CompareArrows, null, modifier = Modifier.size(15.dp)) },
                                    label = { Text("Compare") },
                                )
                            }
                        }
                    }
                }
            }
        }

        // 8. Personal Notes & Custom Workflow Tags (Persisted locally in VaultAnnotation)
        item(key = "notes_tags_card") {
            val savedTags = annotation?.tags.orEmpty()
            val savedNote = annotation?.note.orEmpty()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.EditNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                        Text("Personal Notes & Tags", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }

                    if (isEditingNote) {
                        OutlinedTextField(
                            value = noteDraft,
                            onValueChange = { noteDraft = it },
                            placeholder = { Text("Add private note (use cases, setup tips, TODOs)...") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { isEditingNote = false }) { Text("Cancel") }
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = {
                                onSaveAnnotation(noteDraft, savedTags)
                                isEditingNote = false
                            }) { Text("Save Note") }
                        }
                    } else if (savedNote.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth().clickable {
                                noteDraft = savedNote
                                isEditingNote = true
                            },
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("\"$savedNote\"", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic)
                                Text("Tap to edit note", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    } else {
                        TextButton(
                            onClick = {
                                noteDraft = ""
                                isEditingNote = true
                            },
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            Text("+ Add private note...")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        savedTags.forEach { tag ->
                            InputChip(
                                selected = false,
                                onClick = { onSaveAnnotation(savedNote, savedTags - tag) },
                                label = { Text("#$tag") },
                                trailingIcon = { Icon(Icons.Rounded.Close, "Remove tag", modifier = Modifier.size(14.dp)) },
                            )
                        }
                        if (isAddingTag) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = tagDraft,
                                    onValueChange = { tagDraft = it },
                                    placeholder = { Text("tag") },
                                    singleLine = true,
                                    modifier = Modifier.width(120.dp),
                                )
                                FilledTonalButton(onClick = {
                                    if (tagDraft.isNotBlank()) {
                                        onSaveAnnotation(savedNote, savedTags + tagDraft.trim())
                                    }
                                    tagDraft = ""
                                    isAddingTag = false
                                }) { Text("Add") }
                            }
                        } else {
                            AssistChip(
                                onClick = { isAddingTag = true },
                                leadingIcon = { Icon(Icons.Rounded.Add, null, modifier = Modifier.size(14.dp)) },
                                label = { Text("Tag") },
                            )
                        }
                    }
                }
            }
        }

        // 9. Topics & Keywords Card
        if (repo.topics.isNotEmpty()) {
            item(key = "topics_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Topics & Keywords (${repo.topics.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            repo.topics.forEach { topic ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                ) {
                                    Text(
                                        "#$topic",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (zoomHeroUrl != null) {
        ZoomableImageViewerDialog(
            imageUrl = zoomHeroUrl.orEmpty(),
            title = repo.name,
            onDismiss = { zoomHeroUrl = null },
        )
    }

    if (showAppPicker) {
        var filterDraft by remember { mutableStateOf("") }
        val filteredApps = remember(filterDraft, installedApps) {
            val q = filterDraft.trim().lowercase(Locale.ROOT)
            val list = if (q.isEmpty()) installedApps
            else installedApps.filter {
                it.appLabel.lowercase(Locale.ROOT).contains(q) || it.packageName.lowercase(Locale.ROOT).contains(q)
            }
            list.take(60)
        }
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            title = { Text("Link Installed Android App") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = filterDraft,
                        onValueChange = { filterDraft = it },
                        label = { Text("Filter installed apps or package ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Column(
                        modifier = Modifier
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (filteredApps.isEmpty()) {
                            Text(
                                "No matching installed apps found. Installing an APK from OneGitVault also links automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            filteredApps.forEach { app ->
                                val isLinked = app.packageName == effectivePkg
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isLinked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            onLinkInstalledApp(app.packageName, app.versionName)
                                            showAppPicker = false
                                        },
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Text(
                                            "${app.appLabel}${if (app.versionName.isNotBlank()) " · v${VaultUtils.formatCleanVersion(app.versionName)}" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            app.packageName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (annotation?.installedPackage != null) {
                    TextButton(
                        onClick = {
                            onLinkInstalledApp("", "")
                            showAppPicker = false
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Unlink") }
                }
                TextButton(onClick = { showAppPicker = false }) { Text("Close") }
            },
        )
    }

    if (showComparePicker) {
        val candidates = remember(vaultBookmarks, repo.id) {
            vaultBookmarks.filter { it.id != repo.id }.take(25)
        }
        AlertDialog(
            onDismissRequest = { showComparePicker = false },
            title = { Text("Compare ${repo.name} with...") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    candidates.forEach { other ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    compareTarget = other
                                    showComparePicker = false
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(other.fullName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("★ ${formatCompactCount(other.stargazersCount)}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showComparePicker = false }) { Text("Cancel") } },
        )
    }

    compareTarget?.let { other ->
        RepoCompareDialog(
            left = repo,
            right = other,
            annotations = annotations,
            onOpenRepo = onOpenRepo,
            onDismiss = { compareTarget = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RepoReleasesTab(
    repo: Repository,
    releasesList: List<LatestRelease>,
    onDownloadApk: (ReleaseAsset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var selectedReleaseKey by remember(repo.id) { mutableStateOf<String?>(null) }
    val selectedRelease = remember(selectedReleaseKey, releasesList) {
        val key = selectedReleaseKey ?: return@remember null
        releasesList.firstOrNull { (it.tagName.ifBlank { it.name }) == key }
    }

    if (releasesList.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("No published GitHub releases found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 36.dp),
    ) {
        items(releasesList) { rel ->
            val relDownloads = remember(rel.assets) { rel.assets.sumOf { it.downloadCount } }
            Surface(
                onClick = { selectedReleaseKey = rel.tagName.ifBlank { rel.name } },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                rel.name.ifBlank { rel.tagName },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val dateMeta = if (rel.publishedAt.isNotBlank()) {
                                "${formatIsoDate(rel.publishedAt)} (${formatRelativeDays(rel.publishedAt)})"
                            } else "GitHub Release"
                            Text(
                                "$dateMeta · ${rel.assets.size} asset(s) · ${formatCompactCount(relDownloads)} downloads",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                rel.tagName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    if (rel.assets.isEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Tap card to view release notes & details", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Release info", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        rel.assets.take(3).forEach { asset ->
                            ReleaseAssetRow(
                                asset = asset,
                                onDownloadApk = onDownloadApk,
                                onInspectOnly = { selectedReleaseKey = rel.tagName.ifBlank { rel.name } },
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (rel.assets.size > 3) "+${rel.assets.size - 3} more asset(s) · Tap card for full info"
                                else "Tap card for full release notes & details",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Release info", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    selectedRelease?.let { rel ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selectedReleaseKey = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.86f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            rel.name.ifBlank { rel.tagName },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    rel.tagName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            if (rel.publishedAt.isNotBlank()) {
                                Text(
                                    "Published ${formatIsoDate(rel.publishedAt)} (${formatRelativeDays(rel.publishedAt)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    rel.htmlUrl?.let { url ->
                        IconButton(onClick = { ShareHelper.openExternalUrl(context, url) }) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open release on GitHub")
                        }
                    }
                }

                val compatibleCount = remember(rel.assets) {
                    ApkInstaller.filterCompatibleMobileApks(rel.assets).size
                }
                var sheetTab by remember(rel.tagName) { mutableIntStateOf(0) }
                val tabTitles = listOf("Release Notes", "Assets (${rel.assets.size})")
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                ) {
                    tabTitles.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = sheetTab == idx,
                            onClick = { sheetTab = idx },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabTitles.size),
                        ) {
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                if (sheetTab == 0) {
                    val notes = rel.body?.trim().orEmpty()
                    if (notes.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                        ) {
                            Text(
                                "No release notes published for ${rel.tagName}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        MarkdownLazyViewer(
                            markdown = notes,
                            repoFullName = repo.fullName,
                            defaultBranch = repo.defaultBranch,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 32.dp),
                    ) {
                        if (rel.assets.isEmpty()) {
                            item(key = "rel_assets_empty") {
                                Text(
                                    "No binary assets attached to ${rel.tagName}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            item(key = "rel_assets_hdr") {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Downloadable Packages", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (compatibleCount > 0) {
                                            "$compatibleCount mobile-compatible APK(s) enabled · non-mobile downloads disabled"
                                        } else {
                                            "No mobile-compatible APK in this release · downloads disabled"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            items(rel.assets) { asset ->
                                ReleaseAssetRow(asset = asset, onDownloadApk = onDownloadApk)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseAssetRow(
    asset: ReleaseAsset,
    onDownloadApk: (ReleaseAsset) -> Unit,
    onInspectOnly: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val compat = remember(asset.name, asset.contentType) {
        ApkInstaller.detectMobileAsset(asset.name, asset.contentType)
    }
    val rowModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(
            if (compat.isCompatible) MaterialTheme.colorScheme.surfaceContainerHigh
            else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.56f),
        )
        .let { base ->
            // Clicking the card/row always opens release info/notes; only the download button starts download.
            if (onInspectOnly != null) base.clickable { onInspectOnly() }
            else base
        }
        .padding(horizontal = 12.dp, vertical = 10.dp)

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val leadingIcon = when {
            compat.isAndroidPackage -> Icons.Rounded.Android
            compat.statusBadge in setOf("Windows", "macOS", "Linux", "Non-Mobile") -> Icons.Rounded.DesktopWindows
            else -> Icons.Rounded.Description
        }
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = if (compat.isCompatible) OgvColors.Emerald
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                asset.name,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (compat.isCompatible) FontWeight.Bold else FontWeight.Medium,
                color = if (compat.isCompatible) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                val mb = asset.size / (1024.0 * 1024.0)
                Text(
                    String.format(Locale.US, "%.1f MB · %s downloads", mb, formatCompactCount(asset.downloadCount)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (compat.isCompatible) 1f else 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Surface(
                    color = if (compat.isCompatible) OgvColors.Emerald.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        compat.statusBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (compat.isCompatible) OgvColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        if (compat.isCompatible) {
            if (!asset.digest.isNullOrBlank()) {
                IconButton(
                    onClick = {
                        ShareHelper.copyText(context, "SHA-256", asset.digest, "Copied asset SHA-256 digest")
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = "Copy SHA-256 digest",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            FilledTonalIconButton(
                onClick = { onDownloadApk(asset) },
                modifier = Modifier.size(36.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = OgvColors.Emerald.copy(alpha = 0.16f),
                    contentColor = OgvColors.Emerald,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.InstallMobile,
                    contentDescription = "Download compatible APK",
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            IconButton(
                onClick = {},
                enabled = false,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Download disabled for non-mobile or incompatible asset",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private data class HeaderActionSpec(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun OverviewMetricTile(
    label: String,
    value: String,
    icon: ImageVector,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val surfaceShape = RoundedCornerShape(14.dp)
    val surfaceColor = if (highlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    else MaterialTheme.colorScheme.surfaceContainer
    val surfaceBorder = BorderStroke(
        1.dp,
        if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.outlineVariant,
    )
    val tileContent: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = surfaceShape,
            color = surfaceColor,
            border = surfaceBorder,
            modifier = modifier,
            content = tileContent,
        )
    } else {
        Surface(
            shape = surfaceShape,
            color = surfaceColor,
            border = surfaceBorder,
            modifier = modifier,
            content = tileContent,
        )
    }
}

@Composable
private fun SpecRow(label: String, value: String, monospace: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = if (monospace) MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            else MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun parseIsoDateMillis(iso: String): Long? {
    if (iso.isBlank()) return null
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd")
    for (pat in patterns) {
        try {
            val fmt = SimpleDateFormat(pat, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            return fmt.parse(iso)?.time
        } catch (_: Exception) {
        }
    }
    return null
}

private fun formatIsoDate(iso: String): String {
    val ms = parseIsoDateMillis(iso) ?: return iso
    return SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(ms))
}

private fun formatRelativeDays(iso: String): String {
    val ms = parseIsoDateMillis(iso) ?: return ""
    val days = floor((System.currentTimeMillis() - ms) / 86_400_000.0).toLong()
    return when {
        days <= 0L -> "Today"
        days == 1L -> "Yesterday"
        days < 30L -> "${days}d ago"
        days < 365L -> "${days / 30}mo ago"
        else -> "${days / 365}y ago"
    }
}
