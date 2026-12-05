package io.onegitvault.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import io.onegitvault.app.data.ApkInstaller
import io.onegitvault.app.data.ReleaseAsset
import io.onegitvault.app.data.Repository
import io.onegitvault.app.ui.MainUiState
import io.onegitvault.app.ui.components.ScrollToTopFab
import io.onegitvault.app.ui.theme.OgvColors
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AndroidAppsScreen(
    state: MainUiState,
    onSelectCategory: (String) -> Unit,
    onSelectSort: (String) -> Unit,
    onSelectLanguage: (String) -> Unit,
    @Suppress("UNUSED_PARAMETER") onToggleOnlyReadyApks: () -> Unit,
    onClearSearch: () -> Unit,
    onSearchAllGitHub: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenRepo: (Repository) -> Unit,
    @Suppress("UNUSED_PARAMETER") onToggleBookmark: (Repository) -> Unit,
    onQuickDownloadApk: (ReleaseAsset, Repository) -> Unit,
) {
    val categories = state.meta.apkCategories
    val activeCategory = categories.find { it.id == state.androidCategory } ?: categories.firstOrNull()
    val context = LocalContext.current
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val showScrollTop by remember { derivedStateOf { gridState.firstVisibleItemIndex >= 2 } }

    // Enforce strictly verified mobile APK availability before rendering any card
    val displayedRepos = remember(state.androidRepos) {
        state.androidRepos.filter { r ->
            ApkInstaller.filterCompatibleMobileApks(r.latestRelease?.assets.orEmpty()).isNotEmpty()
        }
    }

    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    val shouldLoadMore by remember(
        displayedRepos.size,
        state.androidHasMore,
        state.androidLoading,
        state.androidLoadingMore,
    ) {
        derivedStateOf {
            val info = gridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = info.totalItemsCount
            state.androidHasMore &&
                !state.androidLoading &&
                !state.androidLoadingMore &&
                displayedRepos.size >= 6 &&
                gridState.canScrollForward &&
                total > 0 &&
                (gridState.firstVisibleItemIndex > 0 || lastVisible >= 6) &&
                lastVisible >= (total / 2).coerceAtLeast(1)
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) currentOnLoadMore()
    }

    LaunchedEffect(gridState, displayedRepos.size) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        }.collect { lastVisible ->
            // Preload next 6 app icons ahead of viewport scroll
            if (lastVisible >= 0 && displayedRepos.isNotEmpty()) {
                val repoStart = (lastVisible - 1).coerceAtLeast(0)
                val endIdx = (repoStart + 6).coerceAtMost(displayedRepos.lastIndex)
                for (i in repoStart..endIdx) {
                    val avatarUrl = displayedRepos[i].owner.avatarUrl
                    if (avatarUrl.isNotBlank()) {
                        context.imageLoader.enqueue(
                            ImageRequest.Builder(context)
                                .data(avatarUrl)
                                .build()
                        )
                    }
                }
            }
        }
    }

    var catExpanded by remember { mutableStateOf(false) }
    var sortExpanded by remember { mutableStateOf(false) }
    var langExpanded by remember { mutableStateOf(false) }

    val sortLabel = when (state.androidSort) {
        "updated" -> "Recent"
        "forks" -> "Most Forks"
        else -> "Top Rated"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.androidSearchQuery.isNotBlank()) {
                InputChip(
                    selected = true,
                    onClick = onClearSearch,
                    leadingIcon = { Icon(Icons.Rounded.Android, null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Apps: \"${state.androidSearchQuery}\"") },
                    trailingIcon = { Icon(Icons.Rounded.Close, "Clear search", modifier = Modifier.size(15.dp)) },
                )
                AssistChip(
                    onClick = { onSearchAllGitHub(state.androidSearchQuery) },
                    leadingIcon = { Icon(Icons.Rounded.Public, null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Search All GitHub") },
                )
            } else {
                Box {
                    FilterChip(
                        selected = true,
                        onClick = { catExpanded = true },
                        leadingIcon = { Icon(Icons.Rounded.Apps, null, modifier = Modifier.size(15.dp)) },
                        label = { Text(activeCategory?.label ?: "All APKs", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(17.dp)) },
                    )
                    DropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.label) },
                                onClick = {
                                    catExpanded = false
                                    onSelectCategory(cat.id)
                                },
                                trailingIcon = if (cat.id == state.androidCategory) {
                                    { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                                } else null,
                            )
                        }
                    }
                }

                Box {
                    FilterChip(
                        selected = false,
                        onClick = { sortExpanded = true },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, null, modifier = Modifier.size(15.dp)) },
                        label = { Text(sortLabel, maxLines = 1) },
                        trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(17.dp)) },
                    )
                    DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                        listOf("stars" to "Top Rated", "updated" to "Recent Releases", "forks" to "Most Forks").forEach { (id, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    sortExpanded = false
                                    onSelectSort(id)
                                },
                                trailingIcon = if (state.androidSort == id) {
                                    { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                                } else null,
                            )
                        }
                    }
                }

                Box {
                    FilterChip(
                        selected = state.androidLanguage.isNotEmpty(),
                        onClick = { langExpanded = true },
                        leadingIcon = { Icon(Icons.Rounded.Code, null, modifier = Modifier.size(15.dp)) },
                        label = { Text(state.androidLanguage.ifBlank { "Language" }, maxLines = 1) },
                        trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(17.dp)) },
                    )
                    DropdownMenu(expanded = langExpanded, onDismissRequest = { langExpanded = false }) {
                        listOf("", "Kotlin", "Java", "Flutter", "Dart", "Rust", "C++").forEach { lang ->
                            DropdownMenuItem(
                                text = { Text(lang.ifBlank { "All Languages" }) },
                                onClick = {
                                    langExpanded = false
                                    onSelectLanguage(lang)
                                },
                                trailingIcon = if (state.androidLanguage.equals(lang, ignoreCase = true)) {
                                    { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                                } else null,
                            )
                        }
                    }
                }
            }
        }

        var pullTriggered by remember { mutableStateOf(false) }
        LaunchedEffect(state.androidLoading) {
            if (!state.androidLoading) pullTriggered = false
        }

        Box(modifier = Modifier.weight(1f)) {
            PullToRefreshBox(
                isRefreshing = pullTriggered && state.androidLoading,
                onRefresh = {
                    pullTriggered = true
                    onRefresh()
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                if (displayedRepos.isEmpty() && state.androidLoading) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp))
                            Text(
                                "Scanning GitHub releases for verified .apk installers...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else if (displayedRepos.isEmpty() && !state.androidLoading) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Android, null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "No verified .apk releases matched",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "Only repositories with real downloadable Android .apk releases appear here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (state.androidSearchQuery.isNotBlank()) {
                                    FilledTonalButton(onClick = { onSearchAllGitHub(state.androidSearchQuery) }) {
                                        Text("Search All GitHub")
                                    }
                                }
                                Button(onClick = onRefresh) {
                                    Text("Refresh APKs")
                                }
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = 330.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .background(Brush.horizontalGradient(OgvColors.SunsetGradient)),
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.InstallMobile,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Text(
                                            "Verified Direct APKs (${displayedRepos.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }

                        itemsIndexed(
                            items = displayedRepos,
                            key = { _, item -> item.id },
                        ) { _, item ->
                            VerifiedApkCard(
                                repo = item,
                                onOpenInfo = { onOpenRepo(item) },
                                onDownloadApk = { asset -> onQuickDownloadApk(asset, item) },
                            )
                        }

                        if (state.androidLoadingMore) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                }
                            }
                        } else if (state.androidHasMore && !state.androidLoading && displayedRepos.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    OutlinedButton(onClick = onLoadMore) {
                                        Icon(Icons.Rounded.ExpandMore, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Load More Verified APKs")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ScrollToTopFab(
                visible = showScrollTop,
                onClick = { scope.launch { gridState.animateScrollToItem(0) } },
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }
    }
}

@Composable
private fun VerifiedApkCard(
    repo: Repository,
    onOpenInfo: () -> Unit,
    onDownloadApk: (ReleaseAsset) -> Unit,
) {
    val release = repo.latestRelease ?: return
    val compatibleApks = remember(release.assets) {
        ApkInstaller.filterCompatibleMobileApks(release.assets)
    }
    if (compatibleApks.isEmpty()) return

    val avatarUrl = remember(repo.owner.avatarUrl, repo.owner.login) {
        repo.owner.avatarUrl.takeIf { it.isNotBlank() }
            ?: "https://github.com/${repo.owner.login}.png?size=84"
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // App Identity + Dedicated Info Tab/Screen Action ONLY
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = repo.name,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentScale = ContentScale.Crop,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = repo.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "@${repo.owner.login}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalButton(
                    onClick = onOpenInfo,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Info", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            }

            // Releases & Direct APK Download Rows
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                Icons.Rounded.NewReleases,
                                contentDescription = null,
                                tint = OgvColors.Emerald,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = release.tagName.ifBlank { "Latest Release" },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = OgvColors.Emerald,
                            )
                        }
                        Text(
                            text = "${compatibleApks.size} APK${if (compatibleApks.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    compatibleApks.take(2).forEach { asset ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = asset.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (asset.size > 0L) {
                                    val mb = asset.size / (1024.0 * 1024.0)
                                    Text(
                                        text = String.format(Locale.US, "%.1f MB", mb),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Button(
                                onClick = { onDownloadApk(asset) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp),
                            ) {
                                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("APK", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (compatibleApks.size > 2) {
                        Text(
                            text = "+${compatibleApks.size - 2} more APK variants in Info",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable(onClick = onOpenInfo),
                        )
                    }
                }
            }
        }
    }
}
