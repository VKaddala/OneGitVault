package io.onegitvault.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.onegitvault.app.data.*
import io.onegitvault.app.ui.MainUiState
import io.onegitvault.app.ui.components.RepoCard
import io.onegitvault.app.ui.components.ScrollToTopFab
import io.onegitvault.app.ui.components.StatPillCard
import io.onegitvault.app.ui.theme.OgvColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiLabScreen(
    state: MainUiState,
    onSetMcpSubTab: (String) -> Unit,
    onSetEvalSubTab: (String) -> Unit,
    onFilterAiLabRepos: (kind: String, filter: String, search: String, sort: String) -> Unit,
    onRefreshRepos: (kind: String) -> Unit,
    onLoadMoreRepos: (kind: String) -> Unit,
    onUpdateMcpBuilder: (domainId: String, stack: String, serverName: String, transport: String, targetHint: String) -> Unit,
    onUpdateEvalConfig: (domainId: String, count: Int, seed: Int, customCtx: String, toggleVector: String?) -> Unit,
    onSetPreviewFilter: (String) -> Unit,
    onExportSuite: (String) -> Unit,
    onRunProbe: (url: String, key: String, model: String) -> Unit,
    onToggleMcpStackRepo: (Repository) -> Unit = {},
    onClearMcpStackRepos: () -> Unit = {},
    onOpenRepo: (Repository) -> Unit,
    onToggleBookmark: (Repository) -> Unit,
    onCoWatch: (Repository) -> Unit,
) {
    val context = LocalContext.current
    val bookmarkedIds = remember(state.bookmarks) { state.bookmarks.map { it.id }.toHashSet() }
    val isMcp = state.aiLabSection == "mcp"
    val activeSubTab = if (isMcp) state.mcpSubTab else state.evalSubTab

    Column(modifier = Modifier.fillMaxSize()) {
        if (isMcp) {
            if (activeSubTab == "repos") {
                AiLabRepoListSection(
                    kind = "mcp",
                    repos = state.mcpRepos,
                    filter = state.mcpFilter,
                    sort = state.aiLabSort,
                    search = state.aiLabSearch,
                    loading = state.aiLabLoading,
                    loadingMore = state.aiLabLoadingMore,
                    hasMore = state.mcpHasMore,
                    studioLabel = "Quick Setup",
                    filters = listOf(
                        "all" to "All MCP",
                        "database" to "Databases",
                        "hardware" to "Pi / Hardware",
                        "crm" to "CRM & Ops",
                        "figma" to "Figma Tokens",
                        "fastmcp" to "FastMCP",
                    ),
                    bookmarkedIds = bookmarkedIds,
                    compact = state.compactCards,
                    selectedMcpStack = state.selectedMcpConfigRepos,
                    onToggleMcpStackRepo = onToggleMcpStackRepo,
                    onClearMcpStackRepos = onClearMcpStackRepos,
                    onFilter = { f, s, srt -> onFilterAiLabRepos("mcp", f, s, srt) },
                    onRefresh = { onRefreshRepos("mcp") },
                    onLoadMore = { onLoadMoreRepos("mcp") },
                    onOpenStudio = { onSetMcpSubTab("workbench") },
                    onOpenRepo = onOpenRepo,
                    onToggleBookmark = onToggleBookmark,
                    onCoWatch = onCoWatch,
                )
            } else {
                CompactStudioBackBar(
                    repoCount = state.mcpRepos.size,
                    studioTitle = "MCP Quick Setup Studio",
                    onBackToRepos = { onSetMcpSubTab("repos") },
                )
                McpWorkbenchSection(
                    state = state,
                    onUpdate = onUpdateMcpBuilder,
                    onCopyCode = { ShareHelper.copyText(context, state.mcpArtifact.filename, state.mcpArtifact.content, "Copied ${state.mcpArtifact.filename}") },
                    onShareFile = { ShareHelper.shareGeneratedFile(context, state.mcpArtifact.filename, state.mcpArtifact.content) },
                )
            }
        } else {
            if (activeSubTab == "repos") {
                AiLabRepoListSection(
                    kind = "eval",
                    repos = state.evalRepos,
                    filter = state.evalFilter,
                    sort = state.aiLabSort,
                    search = state.aiLabSearch,
                    loading = state.aiLabLoading,
                    loadingMore = state.aiLabLoadingMore,
                    hasMore = state.evalHasMore,
                    studioLabel = "1,000+ Traps",
                    filters = listOf(
                        "all" to "All Frameworks",
                        "prompt-injection" to "Red-Teaming",
                        "hallucination-trap" to "Hallucinations",
                        "synthetic" to "Synthetic Data",
                        "guardrails" to "Guardrails",
                    ),
                    bookmarkedIds = bookmarkedIds,
                    compact = state.compactCards,
                    onFilter = { f, s, srt -> onFilterAiLabRepos("eval", f, s, srt) },
                    onRefresh = { onRefreshRepos("eval") },
                    onLoadMore = { onLoadMoreRepos("eval") },
                    onOpenStudio = { onSetEvalSubTab("workbench") },
                    onOpenRepo = onOpenRepo,
                    onToggleBookmark = onToggleBookmark,
                    onCoWatch = onCoWatch,
                )
            } else {
                CompactStudioBackBar(
                    repoCount = state.evalRepos.size,
                    studioTitle = "1,000+ Eval & Stress Workbench",
                    onBackToRepos = { onSetEvalSubTab("repos") },
                )
                EvalWorkbenchSection(
                    state = state,
                    onUpdate = onUpdateEvalConfig,
                    onSetPreviewFilter = onSetPreviewFilter,
                    onExport = onExportSuite,
                    onRunProbe = onRunProbe,
                )
            }
        }
    }
}

@Composable
private fun CompactStudioBackBar(
    repoCount: Int,
    studioTitle: String,
    onBackToRepos: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = false,
            onClick = onBackToRepos,
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, modifier = Modifier.size(15.dp)) },
            label = { Text("Repos ($repoCount)", maxLines = 1) },
        )
        Text(
            studioTitle,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiLabRepoListSection(
    kind: String,
    repos: List<Repository>,
    filter: String,
    sort: String,
    search: String,
    loading: Boolean,
    loadingMore: Boolean,
    hasMore: Boolean,
    studioLabel: String,
    filters: List<Pair<String, String>>,
    bookmarkedIds: Set<Long>,
    compact: Boolean,
    selectedMcpStack: List<Repository> = emptyList(),
    onToggleMcpStackRepo: (Repository) -> Unit = {},
    onClearMcpStackRepos: () -> Unit = {},
    onFilter: (String, String, String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenRepo: (Repository) -> Unit,
    onToggleBookmark: (Repository) -> Unit,
    onCoWatch: (Repository) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    var searchDraft by remember(kind) { mutableStateOf(search) }
    var searchExpanded by remember(kind) { mutableStateOf(search.isNotBlank()) }
    var catExpanded by remember { mutableStateOf(false) }
    var sortExpanded by remember { mutableStateOf(false) }
    var pullTriggered by remember { mutableStateOf(false) }
    var showCombinedConfigDialog by remember { mutableStateOf(false) }
    val selectedStackIds = remember(selectedMcpStack) { selectedMcpStack.map { it.id }.toHashSet() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showScrollTop by remember { derivedStateOf { listState.firstVisibleItemIndex >= 2 } }

    LaunchedEffect(loading) {
        if (!loading) pullTriggered = false
    }

    val shouldLoadMore by remember(hasMore, loading, loadingMore, repos.size) {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = info.totalItemsCount
            hasMore && !loading && !loadingMore && repos.isNotEmpty() && total > 0 && lastVisible >= (total / 2).coerceAtLeast(1)
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }

    val sortLabel = when (sort) {
        "stars" -> "Most Stars"
        "updated" -> "Updated"
        else -> "Today"
    }
    val activeFilterLabel = filters.find { it.first == filter }?.second ?: filters.firstOrNull()?.second.orEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        // Slim Single-Row Compact Filter + Search + Studio Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                FilterChip(
                    selected = sort == "today",
                    onClick = { sortExpanded = true },
                    leadingIcon = { Icon(Icons.Rounded.Today, null, modifier = Modifier.size(15.dp)) },
                    label = { Text(sortLabel, maxLines = 1) },
                    trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(16.dp)) },
                )
                DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                    listOf("today" to "Today", "stars" to "Most Stars", "updated" to "Updated").forEach { (id, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                sortExpanded = false
                                onFilter(filter, searchDraft, id)
                            },
                            trailingIcon = if (sort == id) {
                                { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                            } else null,
                        )
                    }
                }
            }

            Box {
                FilterChip(
                    selected = filter != "all",
                    onClick = { catExpanded = true },
                    leadingIcon = { Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(15.dp)) },
                    label = { Text(activeFilterLabel, maxLines = 1) },
                    trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(16.dp)) },
                )
                DropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                    filters.forEach { (id, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                catExpanded = false
                                onFilter(id, searchDraft, sort)
                            },
                            trailingIcon = if (filter == id) {
                                { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                            } else null,
                        )
                    }
                }
            }

            FilterChip(
                selected = searchExpanded || search.isNotBlank(),
                onClick = { searchExpanded = !searchExpanded },
                leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(15.dp)) },
                label = { Text(if (search.isNotBlank()) "\"$search\"" else "Search", maxLines = 1) },
            )

            AssistChip(
                onClick = onOpenStudio,
                leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, null, modifier = Modifier.size(15.dp)) },
                label = { Text(studioLabel, maxLines = 1) },
            )
            if (kind == "mcp") {
                FilterChip(
                    selected = selectedMcpStack.isNotEmpty(),
                    onClick = { showCombinedConfigDialog = true },
                    leadingIcon = { Icon(Icons.Rounded.DataObject, null, modifier = Modifier.size(15.dp)) },
                    label = {
                        Text(
                            if (selectedMcpStack.isEmpty()) "mcp.json"
                            else "mcp.json (${selectedMcpStack.size})",
                            maxLines = 1,
                        )
                    },
                )
            }
        }

        AnimatedVisibility(visible = searchExpanded) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .height(40.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchDraft.isEmpty()) {
                            Text(
                                if (kind == "mcp") "Search MCP servers..." else "Search LLM eval tools...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value = searchDraft,
                            onValueChange = { searchDraft = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                focusManager.clearFocus()
                                onFilter(filter, searchDraft.trim(), sort)
                            }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (searchDraft.isNotEmpty() || search.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                searchDraft = ""
                                searchExpanded = false
                                focusManager.clearFocus()
                                onFilter(filter, "", sort)
                            },
                            modifier = Modifier.size(24.dp),
                        ) {
                            Icon(Icons.Rounded.Close, "Clear", modifier = Modifier.size(15.dp))
                        }
                    } else {
                        IconButton(
                            onClick = {
                                focusManager.clearFocus()
                                onFilter(filter, searchDraft.trim(), sort)
                            },
                            modifier = Modifier.size(24.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Go", modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            PullToRefreshBox(
                isRefreshing = pullTriggered && loading,
                onRefresh = {
                    pullTriggered = true
                    onRefresh()
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                if (repos.isEmpty() && !loading) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Biotech, null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("No AI repositories matched", style = MaterialTheme.typography.titleSmall)
                            FilledTonalButton(
                                onClick = {
                                    searchDraft = ""
                                    searchExpanded = false
                                    onFilter("all", "", "today")
                                },
                            ) {
                                Text("Reset Filters")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(repos, key = { it.id }) { item ->
                            val inStack = kind == "mcp" && selectedStackIds.contains(item.id)
                            RepoCard(
                                repo = item,
                                isBookmarked = bookmarkedIds.contains(item.id),
                                compact = compact,
                                badgeLabel = if (inStack) "In mcp.json" else null,
                                isSelected = inStack,
                                onLongClick = if (kind == "mcp") {
                                    { onToggleMcpStackRepo(item) }
                                } else null,
                                onClick = { onOpenRepo(item) },
                                onToggleBookmark = { onToggleBookmark(item) },
                            )
                        }
                        if (loadingMore) {
                            item(key = "ailab_loading_more") {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                }
                            }
                        }
                    }
                }
            }

            ScrollToTopFab(
                visible = showScrollTop,
                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }

        if (showCombinedConfigDialog && kind == "mcp") {
            val combinedJson = remember(selectedMcpStack) {
                VaultUtils.generateCombinedMcpConfig(selectedMcpStack)
            }
            AlertDialog(
                onDismissRequest = { showCombinedConfigDialog = false },
                title = {
                    Text(
                        if (selectedMcpStack.isEmpty()) "Combined mcp.json Composer"
                        else "Combined mcp.json (${selectedMcpStack.size} servers)",
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (selectedMcpStack.isEmpty()) {
                            Text(
                                "Long-press any MCP connector card in the list to add it to a unified Claude Desktop / Cursor / VS Code mcp.json config.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                "Included: ${selectedMcpStack.joinToString(", ") { it.name }}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Text(
                                    text = combinedJson,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    if (selectedMcpStack.isNotEmpty()) {
                        Button(
                            onClick = {
                                ShareHelper.copyText(context, "mcp.json", combinedJson, "Copied combined mcp.json")
                            },
                        ) { Text("Copy JSON") }
                    } else {
                        TextButton(onClick = { showCombinedConfigDialog = false }) { Text("Got it") }
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (selectedMcpStack.isNotEmpty()) {
                            TextButton(
                                onClick = { ShareHelper.shareGeneratedFile(context, "mcp.json", combinedJson, "application/json") },
                            ) { Text("Share") }
                            TextButton(
                                onClick = {
                                    onClearMcpStackRepos()
                                    showCombinedConfigDialog = false
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            ) { Text("Clear") }
                        }
                        TextButton(onClick = { showCombinedConfigDialog = false }) { Text("Close") }
                    }
                },
            )
        }
    }
}

@Composable
private fun McpWorkbenchSection(
    state: MainUiState,
    onUpdate: (domainId: String, stack: String, serverName: String, transport: String, targetHint: String) -> Unit,
    onCopyCode: () -> Unit,
    onShareFile: () -> Unit,
) {
    var nameDraft by remember(state.mcpDomainId) { mutableStateOf(state.mcpServerName) }
    var targetDraft by remember(state.mcpDomainId) { mutableStateOf(state.mcpTargetHint) }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val showScrollTop by remember { derivedStateOf { scrollState.value > 280 } }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        Text("1. Choose Micro-Service Connector", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.meta.mcpBlueprints.forEach { bp ->
                val selected = state.mcpDomainId == bp.id
                Surface(
                    onClick = {
                        onUpdate(bp.id, state.mcpStack, bp.defaultServerName, state.mcpTransport, bp.defaultTargetHint)
                    },
                    modifier = Modifier.width(220.dp),
                    shape = MaterialTheme.shapes.large,
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        if (selected) 2.dp else 1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(bp.badge, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(bp.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(bp.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }

        val activeBp = state.meta.mcpBlueprints.find { it.id == state.mcpDomainId }
        if (activeBp != null) {
            Text(activeBp.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Text("2. Configure Server & Transport", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = nameDraft,
            onValueChange = {
                nameDraft = it
                onUpdate(state.mcpDomainId, state.mcpStack, it, state.mcpTransport, targetDraft)
            },
            label = { Text("Server Slug") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = targetDraft,
            onValueChange = {
                targetDraft = it
                onUpdate(state.mcpDomainId, state.mcpStack, nameDraft, state.mcpTransport, it)
            },
            label = { Text(activeBp?.targetLabel ?: "Target URI") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            listOf("fastmcp" to "Python FastMCP", "typescript" to "TypeScript SDK", "mcp-json" to "mcp.json Config").forEach { (id, lbl) ->
                FilterChip(
                    selected = state.mcpStack == id,
                    onClick = { onUpdate(state.mcpDomainId, id, nameDraft, state.mcpTransport, targetDraft) },
                    label = { Text(lbl) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("stdio" to "Local STDIO", "streamable-http" to "Streamable HTTP").forEach { (id, lbl) ->
                FilterChip(
                    selected = state.mcpTransport == id,
                    onClick = { onUpdate(state.mcpDomainId, state.mcpStack, nameDraft, id, targetDraft) },
                    label = { Text(lbl) },
                )
            }
        }

        Text("3. Generated Artifact (${state.mcpArtifact.filename})", style = MaterialTheme.typography.titleMedium)
        Surface(
            color = Color(0xFF0B1017),
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = state.mcpArtifact.content,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = Color(0xFFE2E8F0)),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onCopyCode, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Code")
                    }
                    FilledTonalButton(onClick = onShareFile, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share File")
                    }
                }
            }
        }
        }

        ScrollToTopFab(
            visible = showScrollTop,
            onClick = { scope.launch { scrollState.animateScrollTo(0) } },
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
}

@Composable
private fun EvalWorkbenchSection(
    state: MainUiState,
    onUpdate: (domainId: String, count: Int, seed: Int, customCtx: String, toggleVector: String?) -> Unit,
    onSetPreviewFilter: (String) -> Unit,
    onExport: (String) -> Unit,
    onRunProbe: (url: String, key: String, model: String) -> Unit,
) {
    var contextDraft by remember { mutableStateOf(state.evalCustomContext) }
    var endpointUrl by remember { mutableStateOf(state.probeEndpointUrl) }
    var probeModel by remember { mutableStateOf(state.probeModel) }
    var probeKey by remember { mutableStateOf(state.probeApiKey) }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val showScrollTop by remember { derivedStateOf { scrollState.value > 280 } }

    val suite = state.generatedSuite
    val filteredCases = remember(suite, state.evalVectorPreviewFilter) {
        val all = suite?.cases.orEmpty()
        if (state.evalVectorPreviewFilter == "all") all.take(25)
        else all.filter { it.vector == state.evalVectorPreviewFilter }.take(25)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        Text("1. Target AI App Domain", style = MaterialTheme.typography.titleMedium)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.meta.appDomains.forEach { d ->
                FilterChip(
                    selected = state.evalDomainId == d.id,
                    onClick = { onUpdate(d.id, state.evalCount, state.evalSeed, contextDraft, null) },
                    label = { Text(d.label) },
                )
            }
        }

        OutlinedTextField(
            value = contextDraft,
            onValueChange = { contextDraft = it },
            label = { Text("Custom Tool / Context Keyword (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Text("2. Attack & Corner-Case Vectors", style = MaterialTheme.typography.titleMedium)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.meta.edgeCaseVectors.forEach { v ->
                FilterChip(
                    selected = state.evalVectors.contains(v.id),
                    onClick = { onUpdate(state.evalDomainId, state.evalCount, state.evalSeed, contextDraft, v.id) },
                    label = { Text(v.shortLabel) },
                )
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Volume:", style = MaterialTheme.typography.labelMedium)
            listOf(250, 500, 1000, 1500, 2500).forEach { count ->
                FilterChip(
                    selected = state.evalCount == count,
                    onClick = { onUpdate(state.evalDomainId, count, state.evalSeed, contextDraft, null) },
                    label = { Text("$count") },
                )
            }
            FilledTonalButton(onClick = { onUpdate(state.evalDomainId, state.evalCount, state.evalSeed + 1, contextDraft, null) }) {
                Icon(Icons.Rounded.Casino, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reseed")
            }
        }

        if (suite != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatPillCard("Cases", "${suite.summary.total}", Modifier.weight(1f))
                StatPillCard("Critical", "${suite.summary.bySeverity["critical"] ?: 0}", Modifier.weight(1f))
                StatPillCard("Rust Speed", "${suite.summary.generationMs}ms", Modifier.weight(1f))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { onExport("jsonl") }, modifier = Modifier.weight(1f)) {
                    Text("JSONL", maxLines = 1)
                }
                FilledTonalButton(onClick = { onExport("csv") }, modifier = Modifier.weight(1f)) {
                    Text("Safe CSV", maxLines = 1)
                }
                FilledTonalButton(onClick = { onExport("promptfoo") }, modifier = Modifier.weight(1f)) {
                    Text("Promptfoo", maxLines = 1)
                }
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = state.evalVectorPreviewFilter == "all", onClick = { onSetPreviewFilter("all") }, label = { Text("Preview All") })
                state.meta.edgeCaseVectors.forEach { v ->
                    FilterChip(
                        selected = state.evalVectorPreviewFilter == v.id,
                        onClick = { onSetPreviewFilter(v.id) },
                        label = { Text(v.shortLabel) },
                    )
                }
            }

            filteredCases.take(6).forEach { tc ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("${tc.id} · ${tc.vectorLabel} · ${tc.locale}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(
                                tc.severity.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (tc.severity == "critical") OgvColors.Rose else OgvColors.Amber,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(tc.inputPrompt, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text("Expect: ${tc.expectedAssertion}", style = MaterialTheme.typography.labelSmall, color = OgvColors.Emerald)
                    }
                }
            }
        }

        // Live Endpoint Red-Team Stress Tester
        HorizontalDivider()
        Text("3. Live Chatbot Endpoint Stress Test (SSRF-Guarded)", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = endpointUrl,
            onValueChange = { endpointUrl = it },
            label = { Text("HTTPS or http://localhost OpenAI-Compatible Endpoint") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = probeModel,
                onValueChange = { probeModel = it },
                label = { Text("Model") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = probeKey,
                onValueChange = { probeKey = it },
                label = { Text("API Key (optional)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        Button(
            onClick = { onRunProbe(endpointUrl, probeKey, probeModel) },
            enabled = !state.probeRunning,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.PlayArrow, null)
            Spacer(Modifier.width(6.dp))
            Text(if (state.probeRunning) "Running 8 Adversarial Probes in Rust..." else "Run 8-Trap Stress Test")
        }
        state.probeResults.forEach { res ->
            Surface(
                color = if (res.passed) OgvColors.Emerald.copy(alpha = 0.12f) else OgvColors.Rose.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("${res.caseId} · HTTP ${res.status} · ${res.latencyMs}ms · ${if (res.passed) "PASS" else "FAIL"}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    Text(res.reason, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        }

        ScrollToTopFab(
            visible = showScrollTop,
            onClick = { scope.launch { scrollState.animateScrollTo(0) } },
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
}
