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
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.onegitvault.app.data.ReleaseAsset
import io.onegitvault.app.data.Repository
import io.onegitvault.app.ui.MainUiState
import io.onegitvault.app.ui.components.MorningBriefBanner
import io.onegitvault.app.ui.components.RepoCard
import io.onegitvault.app.ui.components.ScrollToTopFab
import io.onegitvault.app.ui.theme.OgvColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    state: MainUiState,
    onSelectMode: (String) -> Unit = {},
    onSelectCategory: (String) -> Unit,
    onSelectSort: (String) -> Unit,
    onSelectPeriod: (String) -> Unit,
    onSelectMinStars: (Long) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSetTrendingFilter: (scope: String, period: String, language: String) -> Unit = { _, _, _ -> },
    onClearSearch: () -> Unit,
    onRefresh: () -> Unit,
    onRefreshTrending: () -> Unit = {},
    onLoadMore: () -> Unit,
    onOpenRepo: (Repository) -> Unit,
    onToggleBookmark: (Repository) -> Unit,
    onQuickDownloadApk: (ReleaseAsset) -> Unit,
    onOpenSpotlight: () -> Unit,
    onOpenDevDna: () -> Unit,
    onDismissBrief: () -> Unit,
) {
    val isTrendingMode = state.discoverMode == "trending" && state.discoverSearchQuery.isBlank()
    val categories = if (state.isApkScope) state.meta.apkCategories else state.meta.exploreCategories
    val activeCategory = categories.find { it.id == state.discoverCategory } ?: categories.firstOrNull()
    val bookmarkedIds = remember(state.bookmarks) { state.bookmarks.map { it.id }.toHashSet() }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val showScrollTop by remember { derivedStateOf { gridState.firstVisibleItemIndex >= 2 } }
    val activeRepos = if (isTrendingMode) state.trendingRepos else state.discoverRepos
    val activeLoading = if (isTrendingMode) state.trendingLoading else state.discoverLoading

    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    val shouldLoadMore by remember(
        isTrendingMode,
        state.discoverHasMore,
        state.discoverLoading,
        state.discoverLoadingMore,
        state.discoverRepos.size,
    ) {
        derivedStateOf {
            val info = gridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = info.totalItemsCount
            !isTrendingMode &&
                state.discoverHasMore &&
                !state.discoverLoading &&
                !state.discoverLoadingMore &&
                state.discoverRepos.size >= 8 &&
                gridState.canScrollForward &&
                total > 0 &&
                (gridState.firstVisibleItemIndex > 0 || lastVisible >= 6) &&
                lastVisible >= (total / 2).coerceAtLeast(1)
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) currentOnLoadMore()
    }

    var catExpanded by remember { mutableStateOf(false) }
    var periodExpanded by remember { mutableStateOf(false) }
    var sortExpanded by remember { mutableStateOf(false) }
    var starsExpanded by remember { mutableStateOf(false) }
    var langExpanded by remember { mutableStateOf(false) }
    var trendingLangExpanded by remember { mutableStateOf(false) }

    val periodLabel = when (state.discoverPeriod) {
        "week" -> "This Week"
        "month" -> "This Month"
        "all" -> "All Time"
        else -> "Today"
    }
    val sortLabel = when (state.discoverSort) {
        "forks" -> "Most Forks"
        "updated" -> "Updated"
        "newest" -> "Newest"
        else -> "Most Stars"
    }
    val starsLabel = when (state.discoverMinStars) {
        1000L -> "1k+ ★"
        10000L -> "10k+ ★"
        50000L -> "50k+ ★"
        else -> "All Stars"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Slim Contextual Filter Chip Strip (Android / Global / Trending selected from top bar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.discoverSearchQuery.isNotBlank()) {
                InputChip(
                    selected = true,
                    onClick = onClearSearch,
                    leadingIcon = { Icon(Icons.Rounded.Public, null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Global Search: \"${state.discoverSearchQuery}\"") },
                    trailingIcon = { Icon(Icons.Rounded.Close, "Clear search", modifier = Modifier.size(15.dp)) },
                )
                AssistChip(
                    onClick = onClearSearch,
                    leadingIcon = { Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Back to Global") },
                )
            } else if (isTrendingMode) {
                FilterChip(
                    selected = state.trendingScope == "apk",
                    onClick = { onSetTrendingFilter("apk", state.trendingPeriod, state.trendingLanguage) },
                    leadingIcon = { Icon(Icons.Rounded.Android, null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Android APKs", maxLines = 1) },
                )
                FilterChip(
                    selected = state.trendingScope == "all",
                    onClick = { onSetTrendingFilter("all", state.trendingPeriod, state.trendingLanguage) },
                    leadingIcon = { Icon(Icons.Rounded.Public, null, modifier = Modifier.size(15.dp)) },
                    label = { Text("All Repos", maxLines = 1) },
                )
                listOf(
                    Triple("daily", "Today", Icons.Rounded.Today),
                    Triple("weekly", "Week", Icons.Rounded.DateRange),
                    Triple("monthly", "Month", Icons.Rounded.CalendarMonth),
                ).forEach { (key, label, icon) ->
                    FilterChip(
                        selected = state.trendingPeriod == key,
                        onClick = { onSetTrendingFilter(state.trendingScope, key, state.trendingLanguage) },
                        leadingIcon = { Icon(icon, null, modifier = Modifier.size(15.dp)) },
                        label = { Text(label, maxLines = 1) },
                    )
                }
                Box {
                    FilterChip(
                        selected = state.trendingLanguage.isNotEmpty(),
                        onClick = { trendingLangExpanded = true },
                        leadingIcon = { Icon(Icons.Rounded.Code, null, modifier = Modifier.size(15.dp)) },
                        label = { Text(state.trendingLanguage.ifBlank { "Language" }, maxLines = 1) },
                        trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(17.dp)) },
                    )
                    DropdownMenu(expanded = trendingLangExpanded, onDismissRequest = { trendingLangExpanded = false }) {
                        listOf("", "Kotlin", "Rust", "Python", "TypeScript", "Go", "C++", "Java", "Swift", "Dart").forEach { lang ->
                            DropdownMenuItem(
                                text = { Text(lang.ifBlank { "All Languages" }) },
                                onClick = {
                                    trendingLangExpanded = false
                                    onSetTrendingFilter(state.trendingScope, state.trendingPeriod, lang)
                                },
                                trailingIcon = if (state.trendingLanguage.equals(lang, ignoreCase = true)) {
                                    { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                                } else null,
                            )
                        }
                    }
                }
            } else {
                Box {
                    FilterChip(
                        selected = state.discoverPeriod == "today",
                        onClick = { periodExpanded = true },
                        leadingIcon = { Icon(Icons.Rounded.Today, null, modifier = Modifier.size(15.dp)) },
                        label = { Text(periodLabel, maxLines = 1) },
                        trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(17.dp)) },
                    )
                    DropdownMenu(expanded = periodExpanded, onDismissRequest = { periodExpanded = false }) {
                        listOf("today" to "Today", "week" to "This Week", "month" to "This Month", "all" to "All Time").forEach { (id, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    periodExpanded = false
                                    onSelectPeriod(id)
                                },
                                trailingIcon = if (state.discoverPeriod == id) {
                                    { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                                } else null,
                            )
                        }
                    }
                }

                Box {
                    FilterChip(
                        selected = true,
                        onClick = { catExpanded = true },
                        leadingIcon = { Icon(Icons.Rounded.Category, null, modifier = Modifier.size(16.dp)) },
                        label = { Text(activeCategory?.label ?: "Category", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                                trailingIcon = if (cat.id == state.discoverCategory) {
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
                        leadingIcon = { Icon(Icons.Rounded.Star, null, modifier = Modifier.size(15.dp)) },
                        label = { Text(sortLabel, maxLines = 1) },
                        trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(17.dp)) },
                    )
                    DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                        listOf("stars" to "Most Stars", "forks" to "Most Forks", "updated" to "Updated", "newest" to "Newest").forEach { (id, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    sortExpanded = false
                                    onSelectSort(id)
                                },
                                trailingIcon = if (state.discoverSort == id) {
                                    { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                                } else null,
                            )
                        }
                    }
                }

                Box {
                    FilterChip(
                        selected = state.discoverMinStars > 0,
                        onClick = { starsExpanded = true },
                        leadingIcon = { Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(15.dp)) },
                        label = { Text(starsLabel, maxLines = 1) },
                        trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(17.dp)) },
                    )
                    DropdownMenu(expanded = starsExpanded, onDismissRequest = { starsExpanded = false }) {
                        listOf(0L to "All Stars", 1000L to "1k+ ★", 10000L to "10k+ ★", 50000L to "50k+ ★").forEach { (stars, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    starsExpanded = false
                                    onSelectMinStars(stars)
                                },
                                trailingIcon = if (state.discoverMinStars == stars) {
                                    { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                                } else null,
                            )
                        }
                    }
                }

                Box {
                    FilterChip(
                        selected = state.discoverLanguage.isNotEmpty(),
                        onClick = { langExpanded = true },
                        leadingIcon = { Icon(Icons.Rounded.Code, null, modifier = Modifier.size(15.dp)) },
                        label = { Text(state.discoverLanguage.ifBlank { "Language" }, maxLines = 1) },
                        trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(17.dp)) },
                    )
                    DropdownMenu(expanded = langExpanded, onDismissRequest = { langExpanded = false }) {
                        listOf("", "Kotlin", "Rust", "Python", "TypeScript", "Go", "C++", "Java", "Swift", "Dart").forEach { lang ->
                            DropdownMenuItem(
                                text = { Text(lang.ifBlank { "All Languages" }) },
                                onClick = {
                                    langExpanded = false
                                    onSelectLanguage(lang)
                                },
                                trailingIcon = if (state.discoverLanguage.equals(lang, ignoreCase = true)) {
                                    { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                                } else null,
                            )
                        }
                    }
                }

                if (state.discoverPeriod != "today" || state.discoverSort != "stars" || state.discoverMinStars > 0L || state.discoverLanguage.isNotEmpty()) {
                    AssistChip(
                        onClick = {
                            onSelectPeriod("today")
                            onSelectSort("stars")
                            onSelectMinStars(0L)
                            onSelectLanguage("")
                        },
                        leadingIcon = { Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(15.dp)) },
                        label = { Text("Reset") },
                    )
                }
            }
        }

        var pullTriggered by remember { mutableStateOf(false) }
        LaunchedEffect(activeLoading) {
            if (!activeLoading) pullTriggered = false
        }

        Box(modifier = Modifier.weight(1f)) {
            PullToRefreshBox(
                isRefreshing = pullTriggered && activeLoading,
                onRefresh = {
                    pullTriggered = true
                    if (isTrendingMode) onRefreshTrending() else onRefresh()
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                if (activeRepos.isEmpty() && !activeLoading) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(
                                imageVector = if (isTrendingMode) Icons.Rounded.Whatshot else Icons.Rounded.SearchOff,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                if (isTrendingMode) "No trending repositories right now" else "No matching repositories found",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            FilledTonalButton(
                                onClick = {
                                    when {
                                        isTrendingMode -> onRefreshTrending()
                                        state.discoverSearchQuery.isNotBlank() -> onClearSearch()
                                        else -> {
                                            onSelectPeriod("today")
                                            onSelectSort("stars")
                                            onSelectMinStars(0L)
                                        }
                                    }
                                },
                            ) {
                                Text(
                                    when {
                                        isTrendingMode -> "Refresh Trending"
                                        state.discoverSearchQuery.isNotBlank() -> "Clear Search"
                                        else -> "Reset Filters"
                                    },
                                )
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
                        if (!state.morningBriefDismissedToday && !isTrendingMode) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                MorningBriefBanner(
                                    dna = state.habitSnapshot,
                                    onOpenSpotlight = onOpenSpotlight,
                                    onOpenDevDna = onOpenDevDna,
                                    onDismiss = onDismissBrief,
                                )
                            }
                        }

                        itemsIndexed(
                            items = activeRepos,
                            key = { _, item -> item.id },
                        ) { _, item ->
                            RepoCard(
                                repo = item,
                                isBookmarked = bookmarkedIds.contains(item.id),
                                isWatching = state.annotations[item.id.toString()]?.watchReleases == true,
                                compact = state.compactCards,
                                onClick = { onOpenRepo(item) },
                                onToggleBookmark = { onToggleBookmark(item) },
                                onQuickInstallApk = onQuickDownloadApk,
                            )
                        }

                        if (!isTrendingMode && state.discoverLoadingMore) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                }
                            }
                        } else if (!isTrendingMode && !state.discoverLoading && !state.discoverHasMore && state.discoverRepos.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (state.discoverIsCached) {
                                        Text(
                                            "Showing offline / cached repos · ",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        TextButton(onClick = onRefresh) {
                                            Text("Retry Live")
                                        }
                                    } else if (state.discoverPeriod == "today") {
                                        Text(
                                            "End of Today's feed · ",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        TextButton(onClick = { onSelectPeriod("week") }) {
                                            Text("View This Week")
                                        }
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
