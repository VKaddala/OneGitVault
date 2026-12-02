package io.onegitvault.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.onegitvault.app.data.*
import io.onegitvault.app.ui.MainUiState
import io.onegitvault.app.ui.components.*
import io.onegitvault.app.ui.theme.OgvColors
import io.onegitvault.app.ui.theme.formatCompactCount
import io.onegitvault.app.ui.theme.languageDotColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    state: MainUiState,
    onSelectFolder: (String?) -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onClearVaultSearch: () -> Unit,
    onClearHistory: () -> Unit,
    onRefreshInstalledApps: () -> Unit,
    onRemoveBookmarksBatch: (Set<Long>) -> Unit,
    onMoveReposToFolderBatch: (Set<Long>, String, String?) -> Unit,
    onCreateFolderAndMoveRepos: (String, Set<Long>, String?) -> Unit,
    onRemoveReposFromFolderBatch: (Set<Long>, String) -> Unit,
    onPushVaultToGist: () -> Unit = {},
    onPullVaultFromGist: () -> Unit = {},
    onRefreshRadar: () -> Unit,
    onRefreshWatched: () -> Unit,
    onToggleWatch: (Repository) -> Unit,
    onOpenRepo: (Repository) -> Unit,
    onToggleBookmark: (Repository) -> Unit,
    onQuickDownloadApk: (ReleaseAsset) -> Unit,
    onOpenAuth: () -> Unit,
    onSelectRoom: (String) -> Unit,
    onCreateRoom: (String) -> Unit,
    onJoinFriendRoom: (String) -> Unit,
    onPairFriendCode: (String) -> Unit,
    onSyncActiveRoom: () -> Unit,
    onDiscoverRooms: () -> Unit,
    onAddSlugToRoom: (String, String) -> Unit,
    onAddRepoToRoom: (Repository, String, String, String?) -> Unit,
    onRemoveRepoFromRoom: (String) -> Unit,
    onDeleteRoom: (String) -> Unit,
    onToggleDesktopQueueFilter: (Boolean) -> Unit = {},
    onAddBatchToDesktopQueue: (Set<Long>) -> Unit = {},
    onClearDesktopQueue: () -> Unit = {},
    onPublishAwesomeList: (String, String, List<Repository>) -> Unit = { _, _, _ -> },
    onClearPublishedAwesomeUrl: () -> Unit = {},
    onScanInstalledApps: (Boolean) -> Unit = {},
    onTrackDiscoveredApps: (List<InstalledAppRepoMatch>) -> Unit = {},
    onRemovePartnerFromRoom: (String) -> Unit = {},
) {
    val bookmarkedIds = remember(state.bookmarks) { state.bookmarks.map { it.id }.toHashSet() }
    val context = LocalContext.current
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showGistSyncDialog by remember { mutableStateOf(false) }
    var managingFolder by remember { mutableStateOf<VaultFolder?>(null) }
    var comparePair by remember { mutableStateOf<Pair<Repository, Repository>?>(null) }
    var showDesktopHandoffDialog by remember { mutableStateOf(false) }
    var awesomeTargetPair by remember { mutableStateOf<Pair<String, List<Repository>>?>(null) }
    var showAppDiscoveryDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val queuedRepos = remember(state.bookmarks, state.annotations) {
        state.bookmarks.filter { state.annotations[it.id.toString()]?.inDesktopQueue == true }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        when (state.vaultSubTab) {
            "saved" -> {
                val activeFolder = if (state.desktopQueueFilter) null else state.folders.find { it.id == state.selectedFolderId }
                val folderFiltered = when {
                    state.desktopQueueFilter -> queuedRepos
                    activeFolder != null -> state.bookmarks.filter { activeFolder.repoIds.contains(it.id) }
                    else -> state.bookmarks
                }
                val filtered = remember(folderFiltered, state.annotations, state.vaultSearchQuery) {
                    folderFiltered.filter { r ->
                        VaultUtils.matchesVaultQuery(r, state.annotations[r.id.toString()], state.vaultSearchQuery)
                    }
                }
                val savedListState = rememberLazyListState()
                val showSavedTop by remember { derivedStateOf { savedListState.firstVisibleItemIndex >= 2 } }
                var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
                var showMoveFolderDialog by remember { mutableStateOf(false) }
                var showConfirmUnbookmarkDialog by remember { mutableStateOf(false) }
                val selectionMode = selectedIds.isNotEmpty()

                LaunchedEffect(state.vaultSubTab, state.selectedFolderId) {
                    selectedIds = emptySet()
                }
                LaunchedEffect(filtered) {
                    val visibleIds = filtered.mapTo(HashSet()) { it.id }
                    val pruned = selectedIds.intersect(visibleIds)
                    if (pruned.size != selectedIds.size) selectedIds = pruned
                }
                BackHandler(enabled = state.vaultSubTab == "saved" && selectionMode) {
                    selectedIds = emptySet()
                }

                if (selectionMode) {
                    val allSelected = filtered.isNotEmpty() && selectedIds.size == filtered.size
                    val selectedList = filtered.filter { selectedIds.contains(it.id) }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(
                                onClick = { selectedIds = emptySet() },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear selection", modifier = Modifier.size(19.dp))
                            }
                            Text(
                                text = "${selectedIds.size} selected",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (selectedList.size == 2) {
                                IconButton(
                                    onClick = { comparePair = selectedList[0] to selectedList[1] },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
                                        contentDescription = "Compare 2 repositories",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    selectedIds = if (allSelected) emptySet()
                                    else filtered.mapTo(LinkedHashSet()) { it.id }
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DoneAll,
                                    contentDescription = if (allSelected) "Deselect all" else "Select all",
                                    tint = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    onAddBatchToDesktopQueue(selectedIds)
                                    selectedIds = emptySet()
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LaptopMac,
                                    contentDescription = "Queue for Laptop Handoff",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            FilledTonalButton(
                                onClick = { showMoveFolderDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp),
                            ) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Move", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                            IconButton(
                                onClick = { showConfirmUnbookmarkDialog = true },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkRemove,
                                    contentDescription = "Unbookmark selected",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.vaultSearchQuery.isNotBlank()) {
                            InputChip(
                                selected = true,
                                onClick = onClearVaultSearch,
                                label = { Text("\"${state.vaultSearchQuery}\"") },
                                trailingIcon = { Icon(Icons.Rounded.Close, "Clear Vault filter", modifier = Modifier.size(15.dp)) },
                            )
                        }
                        FilterChip(
                            selected = !state.desktopQueueFilter && state.selectedFolderId == null,
                            onClick = { onSelectFolder(null) },
                            label = { Text("All (${state.bookmarks.size})") },
                        )
                        FilterChip(
                            selected = state.desktopQueueFilter,
                            onClick = { onToggleDesktopQueueFilter(!state.desktopQueueFilter) },
                            leadingIcon = { Icon(Icons.Rounded.LaptopMac, null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Laptop (${queuedRepos.size})") },
                        )
                        state.folders.forEach { f ->
                            val isSel = !state.desktopQueueFilter && state.selectedFolderId == f.id
                            FilterChip(
                                selected = isSel,
                                onClick = { onSelectFolder(f.id) },
                                label = { Text("${f.name} (${f.repoIds.size})") },
                                trailingIcon = if (isSel) {
                                    {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "Manage folder",
                                            modifier = Modifier
                                                .size(15.dp)
                                                .clickable { managingFolder = f },
                                        )
                                    }
                                } else null,
                            )
                        }
                        AssistChip(
                            onClick = { showNewFolderDialog = true },
                            label = { Text("New Folder") },
                            leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null, modifier = Modifier.size(16.dp)) },
                        )
                        AssistChip(
                            onClick = {
                                onClearPublishedAwesomeUrl()
                                val targetTitle = activeFolder?.name ?: "My GitHub Vault"
                                awesomeTargetPair = targetTitle to folderFiltered
                            },
                            label = { Text("Awesome-List") },
                            leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp)) },
                        )
                        AssistChip(
                            onClick = { showGistSyncDialog = true },
                            label = { Text(if (state.gistSyncing) "Syncing..." else "Push Gist") },
                            leadingIcon = { Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(16.dp)) },
                        )
                    }
                }

                if (state.desktopQueueFilter && queuedRepos.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showDesktopHandoffDialog = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.Terminal, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Desktop Handoff Kit Ready (${queuedRepos.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text("Tap for Bash/PowerShell clone scripts, mcp.json & QR", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.QrCode2, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            when {
                                state.vaultSearchQuery.isNotBlank() ->
                                    "No saved repositories matched \"${state.vaultSearchQuery}\"."
                                state.desktopQueueFilter ->
                                    "No repositories in Laptop Queue yet. Long-press cards in All or tap 'Laptop' inside any repo."
                                activeFolder != null ->
                                    "No saved repositories in \"${activeFolder.name}\" yet. Long-press cards in All to move them here."
                                else ->
                                    "Your Vault is empty. Tap Bookmark on any repository or double-tap cards in Spotlight!"
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Box(modifier = Modifier.weight(1f)) {
                        LazyColumn(
                            state = savedListState,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(filtered, key = { it.id }) { item ->
                                val isSelected = selectedIds.contains(item.id)
                                RepoCard(
                                    repo = item,
                                    isBookmarked = true,
                                    isWatching = state.annotations[item.id.toString()]?.watchReleases == true,
                                    compact = state.compactCards,
                                    isSelected = isSelected,
                                    selectionMode = selectionMode,
                                    onLongClick = {
                                        selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                    },
                                    onClick = {
                                        if (selectionMode) {
                                            selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                        } else {
                                            onOpenRepo(item)
                                        }
                                    },
                                    onToggleBookmark = { onToggleBookmark(item) },
                                    onQuickInstallApk = onQuickDownloadApk,
                                )
                            }
                        }
                        ScrollToTopFab(
                            visible = showSavedTop,
                            onClick = { scope.launch { savedListState.animateScrollToItem(0) } },
                            modifier = Modifier.align(Alignment.BottomEnd),
                        )
                    }
                }

                if (showMoveFolderDialog && selectionMode) {
                    var newFolderName by remember { mutableStateOf("") }
                    AlertDialog(
                        onDismissRequest = { showMoveFolderDialog = false },
                        title = {
                            Text("Move ${selectedIds.size} ${if (selectedIds.size == 1) "repo" else "repos"} to Folder")
                        },
                        text = {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (state.folders.isEmpty()) {
                                    Text(
                                        "No folders yet. Create one below to organize your selection.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    state.folders.forEach { folder ->
                                        val isCurrentFolder = folder.id == activeFolder?.id
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isCurrentFolder) {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainer
                                            },
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable(enabled = !isCurrentFolder) {
                                                    onMoveReposToFolderBatch(selectedIds, folder.id, state.selectedFolderId)
                                                    selectedIds = emptySet()
                                                    showMoveFolderDialog = false
                                                },
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Folder,
                                                    contentDescription = null,
                                                    tint = if (isCurrentFolder) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Text(
                                                    text = folder.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Text(
                                                    text = if (isCurrentFolder) "Current" else "${folder.repoIds.size}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }

                                if (activeFolder != null) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                onRemoveReposFromFolderBatch(selectedIds, activeFolder.id)
                                                selectedIds = emptySet()
                                                showMoveFolderDialog = false
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.FolderOff,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "Remove from \"${activeFolder.name}\"",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                Text(
                                                    "Keep bookmarked in All",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                                OutlinedTextField(
                                    value = newFolderName,
                                    onValueChange = { newFolderName = it },
                                    label = { Text("New folder name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                FilledTonalButton(
                                    onClick = {
                                        onCreateFolderAndMoveRepos(newFolderName, selectedIds, state.selectedFolderId)
                                        selectedIds = emptySet()
                                        showMoveFolderDialog = false
                                    },
                                    enabled = newFolderName.trim().isNotEmpty(),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Create Folder & Move")
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showMoveFolderDialog = false }) { Text("Cancel") }
                        },
                    )
                }

                if (showConfirmUnbookmarkDialog && selectionMode) {
                    AlertDialog(
                        onDismissRequest = { showConfirmUnbookmarkDialog = false },
                        title = {
                            Text("Unbookmark ${selectedIds.size} ${if (selectedIds.size == 1) "repository" else "repositories"}?")
                        },
                        text = {
                            Text("Selected repositories will be removed from Saved and any Vault folders.")
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    onRemoveBookmarksBatch(selectedIds)
                                    selectedIds = emptySet()
                                    showConfirmUnbookmarkDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            ) {
                                Text("Unbookmark")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showConfirmUnbookmarkDialog = false }) { Text("Cancel") }
                        },
                    )
                }
            }

            "recent" -> {
                val historyList = remember(state.viewHistory, state.annotations, state.vaultSearchQuery) {
                    state.viewHistory.filter { r ->
                        VaultUtils.matchesVaultQuery(r, state.annotations[r.id.toString()], state.vaultSearchQuery)
                    }
                }
                val historyListState = rememberLazyListState()
                val showHistoryTop by remember { derivedStateOf { historyListState.firstVisibleItemIndex >= 2 } }

                Column(modifier = Modifier.fillMaxSize()) {
                    if (state.viewHistory.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${historyList.size} recently viewed",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = onClearHistory) {
                                Icon(Icons.Rounded.HistoryToggleOff, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear History")
                            }
                        }
                    }

                    if (historyList.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(
                                "Repositories you view or swipe through in Spotlight appear here for quick recall.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Box(modifier = Modifier.weight(1f)) {
                            LazyColumn(
                                state = historyListState,
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(historyList, key = { it.id }) { item ->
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
                            ScrollToTopFab(
                                visible = showHistoryTop,
                                onClick = { scope.launch { historyListState.animateScrollToItem(0) } },
                                modifier = Modifier.align(Alignment.BottomEnd),
                            )
                        }
                    }
                }
            }

            "starred" -> {
                if (!state.isSignedIn) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Sign in with GitHub to manage and sync your starred repositories.", style = MaterialTheme.typography.bodyLarge)
                            Button(onClick = onOpenAuth) { Text("Connect GitHub Account") }
                        }
                    }
                } else {
                    val starredFiltered = remember(state.starredRepos, state.annotations, state.vaultSearchQuery) {
                        state.starredRepos.filter { r ->
                            VaultUtils.matchesVaultQuery(r, state.annotations[r.id.toString()], state.vaultSearchQuery)
                        }
                    }
                    val starredListState = rememberLazyListState()
                    val showStarredTop by remember { derivedStateOf { starredListState.firstVisibleItemIndex >= 2 } }
                    if (state.starredLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Box(modifier = Modifier.weight(1f)) {
                        LazyColumn(
                            state = starredListState,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(starredFiltered, key = { it.id }) { item ->
                                RepoCard(
                                    repo = item,
                                    isBookmarked = bookmarkedIds.contains(item.id),
                                    compact = state.compactCards,
                                    onClick = { onOpenRepo(item) },
                                    onToggleBookmark = { onToggleBookmark(item) },
                                    onQuickInstallApk = onQuickDownloadApk,
                                )
                            }
                        }
                        ScrollToTopFab(
                            visible = showStarredTop,
                            onClick = { scope.launch { starredListState.animateScrollToItem(0) } },
                            modifier = Modifier.align(Alignment.BottomEnd),
                        )
                    }
                }
            }

            "watch" -> {
                val localWatched = state.bookmarks.filter { state.annotations[it.id.toString()]?.watchReleases == true }
                val combinedWatchRepos = remember(localWatched, state.watchedRepos, state.annotations, state.vaultSearchQuery) {
                    (localWatched + state.watchedRepos)
                        .distinctBy { it.id }
                        .filter { VaultUtils.matchesVaultQuery(it, state.annotations[it.id.toString()], state.vaultSearchQuery) }
                }
                val installedByPkg = remember(state.installedApps) { state.installedApps.associateBy { it.packageName } }
                var updatesOnly by remember { mutableStateOf(false) }

                val watchEntries = remember(combinedWatchRepos, state.annotations, state.radarTags, installedByPkg, state.installedApps) {
                    combinedWatchRepos.map { item ->
                        val ann = state.annotations[item.id.toString()]
                        val linkedApp = ann?.installedPackage?.let { installedByPkg[it] }
                            ?: ApkInstaller.findBestMatchingInstalledApp(item, state.installedApps)
                        val installedVer = linkedApp?.versionName?.takeIf { it.isNotBlank() } ?: ann?.installedVersion
                        val radar = state.radarTags[item.fullName.lowercase()]
                        val tagLabel = radar?.first ?: item.latestRelease?.tagName
                        val status = VaultUtils.compareReleaseVersions(installedVer, tagLabel)
                        Triple(item, installedVer, status to tagLabel)
                    }
                }
                val updatesCount = watchEntries.count { it.third.first == ReleaseVersionStatus.UPDATE_AVAILABLE }
                val displayedEntries = if (updatesOnly && updatesCount > 0) {
                    watchEntries.filter { it.third.first == ReleaseVersionStatus.UPDATE_AVAILABLE }
                } else {
                    watchEntries
                }
                val watchListState = rememberLazyListState()
                val showWatchTop by remember { derivedStateOf { watchListState.firstVisibleItemIndex >= 2 } }

                Box(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    onRefreshRadar()
                                    onRefreshInstalledApps()
                                    if (state.isSignedIn) onRefreshWatched()
                                },
                                enabled = !state.radarChecking && !state.watchedLoading,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Rounded.Radar, null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (state.radarChecking || state.watchedLoading) "Scanning..." else "Scan Radar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalButton(
                                onClick = {
                                    showAppDiscoveryDialog = true
                                    onScanInstalledApps(false)
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Rounded.AppShortcut, null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Phone Apps", maxLines = 1)
                            }
                            if (!state.isSignedIn) {
                                IconButton(onClick = onOpenAuth) {
                                    Icon(Icons.Rounded.Key, "Sign in with GitHub")
                                }
                            }
                        }

                        if (updatesCount > 0 || updatesOnly) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = updatesOnly,
                                    onClick = { updatesOnly = !updatesOnly },
                                    leadingIcon = { Icon(Icons.Rounded.SystemUpdate, null, modifier = Modifier.size(15.dp)) },
                                    label = { Text("Updates Ready ($updatesCount)") },
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        if (displayedEntries.isEmpty()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(20.dp),
                                ) {
                                    Icon(Icons.Rounded.NotificationsNone, null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("No Watched Repositories Yet", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Open any repository and tap 'Watch', or auto-discover installed FOSS apps on your phone to track updates here.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            showAppDiscoveryDialog = true
                                            onScanInstalledApps(false)
                                        },
                                    ) {
                                        Icon(Icons.Rounded.AppShortcut, null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Discover Phone Apps")
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                state = watchListState,
                                contentPadding = PaddingValues(bottom = 112.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(displayedEntries, key = { it.first.id }) { (item, installedVer, tagPair) ->
                                    val (verStatus, tagLabel) = tagPair
                                    val radar = state.radarTags[item.fullName.lowercase()]
                                    val badge = when {
                                        verStatus == ReleaseVersionStatus.UPDATE_AVAILABLE && !installedVer.isNullOrBlank() && !tagLabel.isNullOrBlank() ->
                                            "Update ${VaultUtils.formatCleanVersion(installedVer)} → ${VaultUtils.formatCleanVersion(tagLabel)}"
                                        verStatus == ReleaseVersionStatus.UP_TO_DATE && !installedVer.isNullOrBlank() ->
                                            "Installed v${VaultUtils.formatCleanVersion(installedVer)}"
                                        tagLabel != null && radar?.second == true -> "$tagLabel · APK"
                                        tagLabel != null -> tagLabel
                                        else -> "Watching"
                                    }
                                    RepoCard(
                                        repo = item,
                                        isBookmarked = bookmarkedIds.contains(item.id),
                                        isWatching = true,
                                        compact = state.compactCards,
                                        badgeLabel = badge,
                                        onClick = { onOpenRepo(item) },
                                        onToggleBookmark = { onToggleBookmark(item) },
                                        onQuickInstallApk = onQuickDownloadApk,
                                    )
                                }
                            }
                        }
                    }

                    ScrollToTopFab(
                        visible = showWatchTop,
                        onClick = { scope.launch { watchListState.animateScrollToItem(0) } },
                        modifier = Modifier.align(Alignment.BottomEnd),
                    )
                }
            }

            else -> {
                FriendsSharedRoomsTab(
                    state = state,
                    onSelectRoom = onSelectRoom,
                    onCreateRoom = onCreateRoom,
                    onJoinFriendRoom = onJoinFriendRoom,
                    onPairFriendCode = onPairFriendCode,
                    onRemovePartner = onRemovePartnerFromRoom,
                    onSyncActiveRoom = onSyncActiveRoom,
                    onDiscoverRooms = onDiscoverRooms,
                    onAddSlugToRoom = onAddSlugToRoom,
                    onAddRepoToRoom = onAddRepoToRoom,
                    onRemoveRepoFromRoom = onRemoveRepoFromRoom,
                    onDeleteRoom = onDeleteRoom,
                    onOpenRepo = onOpenRepo,
                )
            }
        }
    }

    if (showNewFolderDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Create Vault Folder") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Folder Name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    onCreateFolder(name)
                    showNewFolderDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showGistSyncDialog) {
        val gistUrl = state.personalGistId.takeIf { it.isNotBlank() }?.let { "https://gist.github.com/$it" }
        AlertDialog(
            onDismissRequest = { showGistSyncDialog = false },
            title = { Text("GitHub Vault Gist Sync") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Push your ${state.bookmarks.size} bookmarked repositories, ${state.folders.size} folders, notes, and tags as a Secret GitHub Gist (`onegitvault-bookmarks.json`), or pull bookmarks from another device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!state.isSignedIn) {
                        OutlinedButton(
                            onClick = {
                                showGistSyncDialog = false
                                onOpenAuth()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Key, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign in with GitHub ('gist' scope)")
                        }
                    }
                    if (gistUrl != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = gistUrl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { ShareHelper.copyText(context, "Gist URL", gistUrl, "Copied secret Gist URL") },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, "Copy Gist URL", modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = { ShareHelper.openExternalUrl(context, gistUrl) },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open Gist on GitHub", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { onPushVaultToGist() },
                        enabled = !state.gistSyncing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.gistSyncing) "Syncing Gist..." else "Push Vault as Secret Gist")
                    }
                    OutlinedButton(
                        onClick = { onPullVaultFromGist() },
                        enabled = !state.gistSyncing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pull & Merge from Gist")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGistSyncDialog = false }) { Text("Close") }
            },
        )
    }

    managingFolder?.let { folder ->
        var editedName by remember(folder.id) { mutableStateOf(folder.name) }
        AlertDialog(
            onDismissRequest = { managingFolder = null },
            title = { Text("Manage Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = editedName,
                        onValueChange = { editedName = it },
                        label = { Text("Folder Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FilledTonalButton(
                        onClick = {
                            val folderRepos = state.bookmarks.filter { folder.repoIds.contains(it.id) }
                            managingFolder = null
                            onClearPublishedAwesomeUrl()
                            awesomeTargetPair = folder.name to folderRepos
                        },
                        enabled = folder.repoIds.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Publish Folder as Awesome-List")
                    }
                    Text(
                        "Deleting a folder keeps all bookmarked repositories safely in All.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameFolder(folder.id, editedName)
                        managingFolder = null
                    },
                    enabled = editedName.trim().isNotEmpty(),
                ) { Text("Rename") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            onDeleteFolder(folder.id)
                            managingFolder = null
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Delete") }
                    TextButton(onClick = { managingFolder = null }) { Text("Cancel") }
                }
            },
        )
    }

    comparePair?.let { (left, right) ->
        RepoCompareDialog(
            left = left,
            right = right,
            annotations = state.annotations,
            onOpenRepo = onOpenRepo,
            onDismiss = { comparePair = null },
        )
    }

    if (showDesktopHandoffDialog) {
        DesktopHandoffDialog(
            repos = queuedRepos,
            personalGistId = state.personalGistId,
            onClearQueue = onClearDesktopQueue,
            onDismiss = { showDesktopHandoffDialog = false },
        )
    }

    awesomeTargetPair?.let { (title, targetRepos) ->
        AwesomeListPublishDialog(
            initialTitle = title,
            repos = targetRepos,
            annotations = state.annotations,
            isSignedIn = state.isSignedIn,
            publishing = state.publishingAwesome,
            publishedUrl = state.publishedAwesomeUrl,
            onOpenAuth = {
                awesomeTargetPair = null
                onOpenAuth()
            },
            onPublishPublicGist = onPublishAwesomeList,
            onDismiss = { awesomeTargetPair = null },
        )
    }

    if (showAppDiscoveryDialog) {
        InstalledAppsDiscoveryDialog(
            matches = state.appDiscoverMatches,
            scanning = state.appDiscoverScanning,
            onRescan = { deep -> onScanInstalledApps(deep) },
            onTrackSelected = onTrackDiscoveredApps,
            onDismiss = { showAppDiscoveryDialog = false },
        )
    }
}

@Composable
private fun FriendsSharedRoomsTab(
    state: MainUiState,
    onSelectRoom: (String) -> Unit,
    onCreateRoom: (String) -> Unit,
    onJoinFriendRoom: (String) -> Unit,
    onPairFriendCode: (String) -> Unit,
    onRemovePartner: (String) -> Unit,
    onSyncActiveRoom: () -> Unit,
    onDiscoverRooms: () -> Unit,
    onAddSlugToRoom: (String, String) -> Unit,
    onAddRepoToRoom: (Repository, String, String, String?) -> Unit,
    onRemoveRepoFromRoom: (String) -> Unit,
    onDeleteRoom: (String) -> Unit,
    onOpenRepo: (Repository) -> Unit,
) {
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showInvitePairDialog by remember { mutableStateOf(false) }
    var showAddSlugDialog by remember { mutableStateOf(false) }
    var showVaultPickDialog by remember { mutableStateOf(false) }
    var feedFilter by remember { mutableStateOf("all") } // "all" | "both" | "mine" | "friend"

    val activeRoom = state.sharedRooms.find { it.id == state.selectedRoomId }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val showScrollTop by remember { derivedStateOf { scrollState.value > 260 } }

    val filteredFeed = remember(state.mergedRoomRepos, feedFilter) {
        when (feedFilter) {
            "both" -> state.mergedRoomRepos.filter { it.status == "both" || it.contributorCount >= 2 }
            "mine" -> state.mergedRoomRepos.filter { it.inMine }
            "friend" -> state.mergedRoomRepos.filter { it.inFriend }
            else -> state.mergedRoomRepos
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Compact Top Room Switcher + Actions Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                state.sharedRooms.forEach { r ->
                    FilterChip(
                        selected = r.id == state.selectedRoomId,
                        onClick = { onSelectRoom(r.id) },
                        leadingIcon = { Icon(Icons.Rounded.Group, null, modifier = Modifier.size(15.dp)) },
                        label = { Text(r.roomName, maxLines = 1) },
                    )
                }
                AssistChip(
                    onClick = { showCreateDialog = true },
                    leadingIcon = { Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("New Room") },
                )
                AssistChip(
                    onClick = { showJoinDialog = true },
                    leadingIcon = { Icon(Icons.Rounded.GroupAdd, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Join Code") },
                )
                AssistChip(
                    onClick = onDiscoverRooms,
                    leadingIcon = { Icon(Icons.Rounded.CloudSync, null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Recover") },
                )
            }

            if (state.sharedRoomLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape),
                )
            }

            if (state.sharedRoomStatus.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(state.sharedRoomStatus, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (activeRoom == null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Groups, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        }
                        Text(
                            "Co-Watch Repositories Together",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Share curated repos & notes peer-to-peer with a friend using unlisted Secret GitHub Gists — zero third-party servers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { showCreateDialog = true },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Create Room")
                            }
                            FilledTonalButton(
                                onClick = { showJoinDialog = true },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.GroupAdd, null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Join Room")
                            }
                        }
                    }
                }
            } else {
                // Slim Modern Active Room Card
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Groups, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    activeRoom.roomName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val linkedPartners = remember(activeRoom) {
                                    val list = activeRoom.partners.toMutableList()
                                    if (activeRoom.friendGistId != null && list.none { it.gistId == activeRoom.friendGistId }) {
                                        list.add(0, SharedRoomPartner(activeRoom.friendGistId, activeRoom.friendLabel, activeRoom.friendItems))
                                    }
                                    list
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                                        Text("${activeRoom.myLabel} (${activeRoom.myItems.size})", style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (linkedPartners.isEmpty()) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline))
                                            Text("No friends linked yet", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    } else {
                                        linkedPartners.forEach { partner ->
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(OgvColors.Violet))
                                                Text("${partner.label} (${partner.items.size})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                            FilledTonalIconButton(
                                onClick = onSyncActiveRoom,
                                enabled = !state.sharedRoomLoading,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Rounded.Sync, "Sync room", modifier = Modifier.size(18.dp))
                            }
                            FilledTonalIconButton(
                                onClick = { showInvitePairDialog = true },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCode2,
                                    contentDescription = "QR Invite & Add Friends",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { onDeleteRoom(activeRoom.id) },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, "Remove room", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { showAddSlugDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.AddLink, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add URL / Slug", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showVaultPickDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Bookmarks, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pick Vault", maxLines = 1)
                            }
                        }
                    }
                }

                // Merged Feed Filter Strip + Feed Cards
                if (state.mergedRoomRepos.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(
                            "all" to "All (${state.mergedRoomRepos.size})",
                            "both" to "Consensus (${state.mergedRoomRepos.count { it.status == "both" || it.contributorCount >= 2 }})",
                            "mine" to "Yours (${state.mergedRoomRepos.count { it.inMine }})",
                            "friend" to "Friends (${state.mergedRoomRepos.count { it.inFriend }})",
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = feedFilter == key,
                                onClick = { feedFilter = key },
                                label = { Text(label, maxLines = 1) },
                            )
                        }
                    }
                }

                if (filteredFeed.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
                            Text(
                                if (state.mergedRoomRepos.isEmpty()) "No repositories in this room yet"
                                else "No items match this filter",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                "Tap 'Add URL / Slug', 'Pick Vault', or use Co-Watch on any repository card.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    filteredFeed.forEach { entry ->
                        val cardShape = RoundedCornerShape(18.dp)
                        val avatarUrl = entry.repo.owner.avatarUrl.ifEmpty {
                            "https://github.com/${entry.repo.owner.login}.png?size=80"
                        }
                        Surface(
                            onClick = { onOpenRepo(entry.repo) },
                            shape = cardShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AsyncImage(
                                        model = avatarUrl,
                                        contentDescription = entry.repo.owner.login,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        contentScale = ContentScale.Crop,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            entry.repo.fullName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Icon(Icons.Rounded.Star, null, tint = OgvColors.Amber, modifier = Modifier.size(13.dp))
                                                Text(formatCompactCount(entry.repo.stargazersCount), style = MaterialTheme.typography.labelSmall)
                                            }
                                            if (!entry.repo.language.isNullOrBlank()) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(languageDotColor(entry.repo.language)))
                                                    Text(entry.repo.language, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                    val (badgeText, badgeColor) = when (entry.status) {
                                        "both" -> "Both" to OgvColors.Emerald
                                        "mine" -> "Yours" to MaterialTheme.colorScheme.primary
                                        else -> "@${activeRoom.friendLabel}" to OgvColors.Violet
                                    }
                                    Surface(color = badgeColor.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            badgeText,
                                            color = badgeColor,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                    if (entry.inMine) {
                                        IconButton(
                                            onClick = { onRemoveRepoFromRoom(entry.repo.fullName) },
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            Icon(Icons.Rounded.Close, "Remove from my half", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(17.dp))
                                        }
                                    }
                                }

                                entry.repo.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                    Text(
                                        desc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                val reactions = remember(entry) {
                                    (listOfNotNull(entry.myItem?.reaction) + entry.partnerItems.mapNotNull { it.reaction })
                                        .distinct()
                                }
                                if (reactions.isNotEmpty() || entry.contributorLabels.size > 1) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    ) {
                                        if (entry.contributorLabels.size > 1) {
                                            Surface(
                                                color = OgvColors.Emerald.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(8.dp),
                                            ) {
                                                Text(
                                                    "${entry.contributorLabels.size} watching: ${entry.contributorLabels.joinToString(" · ")}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = OgvColors.Emerald,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
                                        reactions.forEach { rx ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                                shape = RoundedCornerShape(8.dp),
                                            ) {
                                                Text(rx, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                            }
                                        }
                                    }
                                }
                                if (!entry.myItem?.note.isNullOrBlank()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            "You: ${entry.myItem?.note}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                                entry.partnerItems.filter { !it.note.isNullOrBlank() }.ifEmpty {
                                    listOfNotNull(entry.friendItem).filter { !it.note.isNullOrBlank() }
                                }.forEach { pi ->
                                    Surface(
                                        color = OgvColors.Violet.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            "@${pi.addedBy}: ${pi.note}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = OgvColors.Violet,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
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
            onClick = { scope.launch { scrollState.animateScrollTo(0) } },
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }

    if (showInvitePairDialog && activeRoom != null) {
        val myGid = activeRoom.myGistId
        val myCode = myGid?.let { "ogv-room:v1:$it" }
        val deepLink = myGid?.let { "ogv://room/$it" }
        var pairCodeDraft by remember(activeRoom.id) { mutableStateOf("") }
        val linkedPartners = remember(activeRoom) {
            val list = activeRoom.partners.toMutableList()
            if (activeRoom.friendGistId != null && list.none { it.gistId == activeRoom.friendGistId }) {
                list.add(0, SharedRoomPartner(activeRoom.friendGistId, activeRoom.friendLabel, activeRoom.friendItems))
            }
            list
        }
        AlertDialog(
            onDismissRequest = { showInvitePairDialog = false },
            title = { Text("Group Invite, QR & Members") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (myCode != null && deepLink != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            QrCodeMatrixView(
                                data = deepLink,
                                modifier = Modifier.size(104.dp),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Scan to Join Instantly", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(myCode, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    FilledTonalButton(
                                        onClick = { ShareHelper.copyText(context, "Room Link", deepLink, "Copied deep link!") },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp),
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy", style = MaterialTheme.typography.labelSmall)
                                    }
                                    FilledTonalButton(
                                        onClick = { ShareHelper.shareQrInviteImage(context, activeRoom.roomName, deepLink, myCode) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp),
                                    ) {
                                        Icon(Icons.Rounded.QrCode2, null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share QR", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            "Sign in with GitHub ('gist' scope) to publish your half and generate an invite QR & link.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (linkedPartners.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Group Members (${linkedPartners.size + 1})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        ) {
                            linkedPartners.forEach { p ->
                                InputChip(
                                    selected = true,
                                    onClick = { onRemovePartner(p.gistId) },
                                    label = { Text("@${p.label} (${p.items.size})", maxLines = 1) },
                                    trailingIcon = { Icon(Icons.Rounded.Close, "Remove member", modifier = Modifier.size(14.dp)) },
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    OutlinedTextField(
                        value = pairCodeDraft,
                        onValueChange = { pairCodeDraft = it },
                        label = { Text("Add Friend's Code / ogv:// Link") },
                        placeholder = { Text("ogv-room:v1:... or ogv://room/...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                    val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString()
                                    val normalized = VaultUtils.extractRoomCodeFromDeepLink(clip) ?: clip
                                    if (!normalized.isNullOrBlank()) pairCodeDraft = normalized
                                },
                            ) {
                                Icon(Icons.Rounded.ContentPaste, "Paste from clipboard", modifier = Modifier.size(18.dp))
                            }
                        },
                    )
                    Button(
                        onClick = {
                            onPairFriendCode(pairCodeDraft)
                            showInvitePairDialog = false
                        },
                        enabled = pairCodeDraft.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Add Friend to Room")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showInvitePairDialog = false }) { Text("Close") }
            },
        )
    }

    if (showAddSlugDialog && activeRoom != null) {
        var repoSlugDraft by remember { mutableStateOf("") }
        var repoNoteDraft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSlugDialog = false },
            title = { Text("Add Repo to ${activeRoom.roomName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = repoSlugDraft,
                        onValueChange = { repoSlugDraft = it },
                        label = { Text("owner/repo or github.com URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = repoNoteDraft,
                        onValueChange = { repoNoteDraft = it },
                        label = { Text("Optional note for partner") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddSlugToRoom(repoSlugDraft, repoNoteDraft)
                        showAddSlugDialog = false
                    },
                    enabled = repoSlugDraft.isNotBlank(),
                ) { Text("Add Repo") }
            },
            dismissButton = { TextButton(onClick = { showAddSlugDialog = false }) { Text("Cancel") } },
        )
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("Weekend Dev Stack") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Shared Watch Room") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Room Name") }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    onCreateRoom(name)
                    showCreateDialog = false
                }) { Text("Create & Publish Gist") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } },
        )
    }

    if (showJoinDialog) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            title = { Text("Join Friend's Watch Room") },
            text = {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("ogv-room:v1:..., ogv://room/..., or Gist URL") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString()
                                val normalized = VaultUtils.extractRoomCodeFromDeepLink(clip) ?: clip
                                if (!normalized.isNullOrBlank()) code = normalized
                            },
                        ) {
                            Icon(Icons.Rounded.ContentPaste, "Paste room link or code", modifier = Modifier.size(18.dp))
                        }
                    },
                )
            },
            confirmButton = {
                Button(onClick = {
                    onJoinFriendRoom(code)
                    showJoinDialog = false
                }) { Text("Join Room") }
            },
            dismissButton = { TextButton(onClick = { showJoinDialog = false }) { Text("Cancel") } },
        )
    }

    if (showVaultPickDialog && activeRoom != null) {
        AlertDialog(
            onDismissRequest = { showVaultPickDialog = false },
            title = { Text("Pick from Saved Vault") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.bookmarks.isEmpty()) {
                        Text("Bookmark a repository first to pick it here.")
                    } else {
                        state.bookmarks.take(20).forEach { b ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddRepoToRoom(b, activeRoom.id, "", null)
                                        showVaultPickDialog = false
                                    },
                            ) {
                                Text(b.fullName, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showVaultPickDialog = false }) { Text("Close") } },
        )
    }
}
