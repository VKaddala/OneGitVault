package io.onegitvault.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.onegitvault.app.data.ReleaseAsset
import io.onegitvault.app.data.Repository
import io.onegitvault.app.ui.MainUiState
import io.onegitvault.app.ui.components.RepoCard
import io.onegitvault.app.ui.components.ScrollToTopFab
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrendingScreen(
    state: MainUiState,
    onSetFilter: (scope: String, period: String, language: String) -> Unit,
    onRefresh: () -> Unit,
    onOpenRepo: (Repository) -> Unit,
    onToggleBookmark: (Repository) -> Unit,
    onCoWatch: (Repository) -> Unit,
    onQuickDownloadApk: (ReleaseAsset) -> Unit,
) {
    val bookmarkedIds = remember(state.bookmarks) { state.bookmarks.map { it.id }.toHashSet() }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val showScrollTop by remember { derivedStateOf { gridState.firstVisibleItemIndex >= 2 } }
    var langExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Slim 1-tap Period + Language Filter Strip (Scope moved cleanly into SearchTopBar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                Triple("daily", "Today", Icons.Rounded.Today),
                Triple("weekly", "This Week", Icons.Rounded.DateRange),
                Triple("monthly", "This Month", Icons.Rounded.CalendarMonth),
            ).forEach { (key, label, icon) ->
                FilterChip(
                    selected = state.trendingPeriod == key,
                    onClick = { onSetFilter(state.trendingScope, key, state.trendingLanguage) },
                    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    label = { Text(label, maxLines = 1) },
                )
            }
            Box {
                FilterChip(
                    selected = state.trendingLanguage.isNotEmpty(),
                    onClick = { langExpanded = true },
                    leadingIcon = { Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    label = { Text(state.trendingLanguage.ifBlank { "Language" }, maxLines = 1) },
                    trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(17.dp)) },
                )
                DropdownMenu(expanded = langExpanded, onDismissRequest = { langExpanded = false }) {
                    listOf("", "Kotlin", "Rust", "Python", "TypeScript", "Go", "C++", "Java", "Swift", "Dart").forEach { lang ->
                        DropdownMenuItem(
                            text = { Text(lang.ifBlank { "All Languages" }) },
                            onClick = {
                                langExpanded = false
                                onSetFilter(state.trendingScope, state.trendingPeriod, lang)
                            },
                            trailingIcon = if (state.trendingLanguage.equals(lang, ignoreCase = true)) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                        )
                    }
                }
            }
        }

        var pullTriggered by remember { mutableStateOf(false) }
        LaunchedEffect(state.trendingLoading) {
            if (!state.trendingLoading) pullTriggered = false
        }

        Box(modifier = Modifier.weight(1f)) {
            PullToRefreshBox(
                isRefreshing = pullTriggered && state.trendingLoading,
                onRefresh = {
                    pullTriggered = true
                    onRefresh()
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                if (state.trendingRepos.isEmpty() && !state.trendingLoading) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Whatshot, null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("No trending repositories right now", style = MaterialTheme.typography.titleSmall)
                            FilledTonalButton(onClick = onRefresh) {
                                Text("Refresh")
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
                        items(
                            items = state.trendingRepos,
                            key = { it.id },
                        ) { item ->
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
