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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.random.Random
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
    onCreateRoom: (String, String, Boolean) -> Unit,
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
    onAddBatchToRoom: (List<Repository>, String, String) -> Unit = { _, _, _ -> },
    onSaveAllRoomReposToVault: () -> Unit = {},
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
                    onOpenAuth = onOpenAuth,
                    onSelectRoom = onSelectRoom,
                    onCreateRoom = onCreateRoom,
                    onJoinFriendRoom = onJoinFriendRoom,
                    onPairFriendCode = onPairFriendCode,
                    onRemovePartner = onRemovePartnerFromRoom,
                    onSyncActiveRoom = onSyncActiveRoom,
                    onDiscoverRooms = onDiscoverRooms,
                    onAddSlugToRoom = onAddSlugToRoom,
                    onAddBatchToRoom = onAddBatchToRoom,
                    onRemoveRepoFromRoom = onRemoveRepoFromRoom,
                    onSaveAllToVault = onSaveAllRoomReposToVault,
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
    onOpenAuth: () -> Unit,
    onSelectRoom: (String) -> Unit,
    onCreateRoom: (String, String, Boolean) -> Unit,
    onJoinFriendRoom: (String) -> Unit,
    onPairFriendCode: (String) -> Unit,
    onRemovePartner: (String) -> Unit,
    onSyncActiveRoom: () -> Unit,
    onDiscoverRooms: () -> Unit,
    onAddSlugToRoom: (String, String) -> Unit,
    onAddBatchToRoom: (List<Repository>, String, String) -> Unit,
    onRemoveRepoFromRoom: (String) -> Unit,
    onSaveAllToVault: () -> Unit,
    onDeleteRoom: (String) -> Unit,
    onOpenRepo: (Repository) -> Unit,
) {
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showInvitePairDialog by remember { mutableStateOf(false) }
    var showUnifiedAddDialog by remember { mutableStateOf(false) }
    var showRoomMenu by remember { mutableStateOf(false) }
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
            if (!state.isSignedIn) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.VpnKey, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                        Text(
                            "Connect GitHub so friends automatically see everything you add.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalButton(
                            onClick = onOpenAuth,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Text("Sign In", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Streamlined Room Switcher + Create/Join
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
                    label = { Text("Create") },
                )
                AssistChip(
                    onClick = { showJoinDialog = true },
                    leadingIcon = { Icon(Icons.Rounded.GroupAdd, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Join") },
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
                            "Create one room and share its QR or link. Anyone who joins auto-links seamlessly — zero back-and-forth code pasting!",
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
                                Text("Join Link / QR")
                            }
                        }
                        if (state.isSignedIn) {
                            TextButton(onClick = onDiscoverRooms) {
                                Icon(Icons.Rounded.CloudSync, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Recover Past Gist Rooms")
                            }
                        }
                    }
                }
            } else {
                // Simplified Active Room Card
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
                                        Text(
                                            text = activeRoom.roomPin?.let { "Room PIN: #$it" } ?: "Tap Room PIN to invite friends",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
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
                            Box {
                                IconButton(
                                    onClick = { showRoomMenu = true },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(Icons.Rounded.MoreVert, "Room options", modifier = Modifier.size(18.dp))
                                }
                                DropdownMenu(expanded = showRoomMenu, onDismissRequest = { showRoomMenu = false }) {
                                    if (state.mergedRoomRepos.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text("Save All to Vault") },
                                            leadingIcon = { Icon(Icons.Rounded.BookmarkAdd, null) },
                                            onClick = {
                                                showRoomMenu = false
                                                onSaveAllToVault()
                                            },
                                        )
                                    }
                                    if (state.isSignedIn) {
                                        DropdownMenuItem(
                                            text = { Text("Recover Past Gists") },
                                            leadingIcon = { Icon(Icons.Rounded.CloudSync, null) },
                                            onClick = {
                                                showRoomMenu = false
                                                onDiscoverRooms()
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Remove Room", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            showRoomMenu = false
                                            onDeleteRoom(activeRoom.id)
                                        },
                                    )
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showUnifiedAddDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.PlaylistAdd, null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Repos", maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = { showInvitePairDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Pin, null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Room PIN", maxLines = 1)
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
                                "Tap 'Add Repos' above to batch-pick from Vault or paste a GitHub link.",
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
                                    val (badgeText, badgeColor) = when {
                                        entry.status == "both" || entry.contributorCount >= 2 ->
                                            "Match (${entry.contributorCount})" to OgvColors.Emerald
                                        entry.inMine -> "You" to MaterialTheme.colorScheme.primary
                                        else -> {
                                            val friendName = entry.contributorLabels.firstOrNull { !it.equals(activeRoom.myLabel, true) }
                                                ?: activeRoom.friendLabel.ifBlank { "Friend" }
                                            "@$friendName" to OgvColors.Violet
                                        }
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
        val roomPin = activeRoom.roomPin?.takeIf { it.isNotBlank() }
        val handlePin = roomPin?.let { pin ->
            val cleanHandle = activeRoom.myLabel.trim().trimStart('@')
            if (activeRoom.publicPin && cleanHandle.isNotBlank() && !cleanHandle.equals("You", ignoreCase = true)) {
                "@$cleanHandle#$pin"
            } else {
                pin
            }
        }
        var pairCodeDraft by remember(activeRoom.id) { mutableStateOf("") }
        var showManualPair by remember(activeRoom.id) { mutableStateOf(false) }
        val linkedPartners = remember(activeRoom) {
            val list = activeRoom.partners.toMutableList()
            if (activeRoom.friendGistId != null && list.none { it.gistId == activeRoom.friendGistId }) {
                list.add(0, SharedRoomPartner(activeRoom.friendGistId, activeRoom.friendLabel, activeRoom.friendItems))
            }
            list
        }
        AlertDialog(
            onDismissRequest = { showInvitePairDialog = false },
            title = { Text("Room PIN & Members") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (myCode != null || roomPin != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("Random Room PIN", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = if (roomPin != null) "#$roomPin" else "Sync room to assign PIN",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (handlePin != null && handlePin != roomPin) {
                                    Text(
                                        text = "Quick Join ID: $handlePin",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Text(
                                    text = "Share this number (or @handle#PIN). Friends type it in Join Room to sync live.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (handlePin != null) {
                                        FilledTonalButton(
                                            onClick = { ShareHelper.copyText(context, "Room PIN", handlePin, "Copied $handlePin!") },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.height(34.dp),
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Copy PIN", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    if (myCode != null) {
                                        OutlinedButton(
                                            onClick = { ShareHelper.copyText(context, "Room Token", myCode, "Copied room token!") },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.height(34.dp),
                                        ) {
                                            Icon(Icons.Rounded.Key, null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Copy Token", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            "Sign in with GitHub ('gist' scope) to publish this room and generate a live Room PIN.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (linkedPartners.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Members (${linkedPartners.size + 1})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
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

                    TextButton(
                        onClick = { showManualPair = !showManualPair },
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Text(if (showManualPair) "Hide Enter PIN / Code" else "Enter Friend's Room PIN...")
                    }

                    if (showManualPair) {
                        OutlinedTextField(
                            value = pairCodeDraft,
                            onValueChange = { pairCodeDraft = it },
                            label = { Text("Friend's PIN / @user#PIN / Token") },
                            placeholder = { Text("482915, @friend#482915, or ogv-room:v1:...") },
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
                            Text("Link Friend")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showInvitePairDialog = false }) { Text("Done") }
            },
        )
    }

    // Unified Single-Dialog "Add Repos" (Batch pick from Vault OR GitHub URL/slug)
    if (showUnifiedAddDialog && activeRoom != null) {
        var modeTab by remember { mutableIntStateOf(if (state.bookmarks.isNotEmpty()) 0 else 1) }
        var selectedVaultIds by remember { mutableStateOf(setOf<Long>()) }
        var repoSlugDraft by remember { mutableStateOf("") }
        var sharedNoteDraft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showUnifiedAddDialog = false },
            title = { Text("Add to ${activeRoom.roomName}") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = modeTab == 0,
                            onClick = { modeTab = 0 },
                            label = { Text("From Vault (${state.bookmarks.size})") },
                        )
                        FilterChip(
                            selected = modeTab == 1,
                            onClick = { modeTab = 1 },
                            label = { Text("URL / Slug") },
                        )
                    }

                    OutlinedTextField(
                        value = sharedNoteDraft,
                        onValueChange = { sharedNoteDraft = it },
                        label = { Text("Optional note for friends") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (modeTab == 0) {
                        if (state.bookmarks.isEmpty()) {
                            Text("No bookmarks in Vault yet. Use URL / Slug tab or bookmark any repo first.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            Column(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                state.bookmarks.take(30).forEach { b ->
                                    val checked = selectedVaultIds.contains(b.id)
                                    Surface(
                                        color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            1.dp,
                                            if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedVaultIds = if (checked) selectedVaultIds - b.id else selectedVaultIds + b.id
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Checkbox(checked = checked, onCheckedChange = null)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(b.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                b.language?.takeIf { it.isNotBlank() }?.let {
                                                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = repoSlugDraft,
                            onValueChange = { repoSlugDraft = it },
                            label = { Text("owner/repo or github.com URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                if (modeTab == 0) {
                    val picked = state.bookmarks.filter { selectedVaultIds.contains(it.id) }
                    Button(
                        onClick = {
                            onAddBatchToRoom(picked, activeRoom.id, sharedNoteDraft)
                            showUnifiedAddDialog = false
                        },
                        enabled = picked.isNotEmpty(),
                    ) {
                        Text("Add (${picked.size})")
                    }
                } else {
                    Button(
                        onClick = {
                            onAddSlugToRoom(repoSlugDraft, sharedNoteDraft)
                            showUnifiedAddDialog = false
                        },
                        enabled = repoSlugDraft.isNotBlank(),
                    ) {
                        Text("Add Repo")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnifiedAddDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showCreateDialog) {
        var name by remember(showCreateDialog) { mutableStateOf("Weekend Dev Stack") }
        var roomPin by remember(showCreateDialog) { mutableStateOf(Random.nextInt(100_000, 1_000_000).toString()) }
        var publicPin by remember(showCreateDialog) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Watch Room") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Room Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = roomPin,
                        onValueChange = { raw ->
                            roomPin = raw.filter { ch -> ch.isDigit() }.take(8)
                        },
                        label = { Text("Random Room PIN") },
                        placeholder = { Text("6-digit number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            IconButton(
                                onClick = { roomPin = Random.nextInt(100_000, 1_000_000).toString() },
                            ) {
                                Icon(Icons.Rounded.Refresh, "Generate new random PIN", modifier = Modifier.size(18.dp))
                            }
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Allow Join by Room PIN", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Friends type #$roomPin or @handle#$roomPin in Join Room",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = publicPin, onCheckedChange = { publicPin = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalPin = if (roomPin.length >= 4) roomPin else Random.nextInt(100_000, 1_000_000).toString()
                        onCreateRoom(name, finalPin, publicPin)
                        showCreateDialog = false
                    },
                ) { Text("Create Room") }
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text("Enter Room PIN or Token") },
                        placeholder = { Text("482915 or @friend#482915") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                    val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString()
                                    val normalized = VaultUtils.extractRoomCodeFromDeepLink(clip) ?: clip
                                    if (!normalized.isNullOrBlank()) code = normalized
                                },
                            ) {
                                Icon(Icons.Rounded.ContentPaste, "Paste Room PIN or code", modifier = Modifier.size(18.dp))
                            }
                        },
                    )
                    Text(
                        text = "Supports 6-digit PIN (e.g. 482915), @handle#482915, or full room token.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onJoinFriendRoom(code)
                        showJoinDialog = false
                    },
                    enabled = code.isNotBlank(),
                ) { Text("Join & Sync") }
            },
            dismissButton = { TextButton(onClick = { showJoinDialog = false }) { Text("Cancel") } },
        )
    }
}
