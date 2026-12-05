package io.onegitvault.app.ui.components

import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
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
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import io.onegitvault.app.data.*
import io.onegitvault.app.ui.theme.OgvColors
import io.onegitvault.app.ui.theme.formatCompactCount
import io.onegitvault.app.ui.theme.languageDotColor

@Immutable
data class TopBarModeOption(
    val id: String,
    val shortLabel: String,
    val label: String,
    val icon: ImageVector,
)

// ─── Unified Inline Search Pill Top Bar (Direct input + per-tab mode capsule across all tabs) ───
@Composable
fun SearchTopBar(
    activeSearchQuery: String,
    placeholderText: String = "Search repos...",
    isSpotlight: Boolean = false,
    isVault: Boolean = false,
    spotlightKeywords: List<SpotlightKeyword> = emptyList(),
    vaultTagSuggestions: List<String> = emptyList(),
    searchHistory: List<String> = emptyList(),
    onRemoveSearchHistory: (String) -> Unit = {},
    onClearSearchHistory: () -> Unit = {},
    modeOptions: List<TopBarModeOption> = emptyList(),
    selectedModeId: String = "",
    onSelectMode: (String) -> Unit = {},
    isRefreshing: Boolean,
    isSignedIn: Boolean,
    user: GitHubUserProfile?,
    dna: DevDnaSnapshot,
    hasUpdate: Boolean,
    updateInfo: AppUpdateInfo? = null,
    onOpenUpdate: () -> Unit = {},
    onLiveQueryChange: ((String) -> Unit)? = null,
    onSearchGitHubFallback: ((String) -> Unit)? = null,
    onSubmitSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onOpenDevDna: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var modeMenuExpanded by remember { mutableStateOf(false) }
    var draftQuery by remember(activeSearchQuery, isSpotlight, isVault) { mutableStateOf(activeSearchQuery) }
    var isFocused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val activeMode = remember(modeOptions, selectedModeId) {
        modeOptions.find { it.id == selectedModeId } ?: modeOptions.firstOrNull()
    }

    fun dismissFocus(restoreDraft: Boolean) {
        if (restoreDraft) draftQuery = activeSearchQuery
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    fun submitQuery(raw: String) {
        val clean = raw.trim()
        draftQuery = clean
        dismissFocus(restoreDraft = false)
        if (clean.isEmpty()) onClearSearch() else onSubmitSearch(clean)
    }

    BackHandler(enabled = isFocused) {
        dismissFocus(restoreDraft = true)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
            .statusBarsPadding()
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Pill 1: Dedicated Search Pill
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    width = if (isFocused) 1.5.dp else 1.dp,
                    color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                tonalElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 6.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = {
                            if (isFocused) dismissFocus(restoreDraft = true)
                            else focusRequester.requestFocus()
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = if (isFocused) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Search,
                            contentDescription = if (isFocused) "Close search" else "Search",
                            tint = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                focusRequester.requestFocus()
                            },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicTextField(
                            value = draftQuery,
                            onValueChange = { next ->
                                draftQuery = next
                                onLiveQueryChange?.invoke(next)
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (draftQuery.isBlank()) FontWeight.Medium else FontWeight.SemiBold,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submitQuery(draftQuery) }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onFocusChanged { fs ->
                                    val nowFocused = fs.isFocused
                                    if (nowFocused != isFocused) {
                                        isFocused = nowFocused
                                        if (!nowFocused && draftQuery.trim() != activeSearchQuery) {
                                            draftQuery = activeSearchQuery
                                        }
                                    }
                                },
                            decorationBox = { innerTextField ->
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (draftQuery.isEmpty()) {
                                        Text(
                                            text = placeholderText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                        )
                    }

                    if (draftQuery.isNotEmpty() || (!isFocused && activeSearchQuery.isNotBlank())) {
                        IconButton(
                            onClick = {
                                if (isFocused) {
                                    draftQuery = ""
                                    onLiveQueryChange?.invoke("")
                                } else {
                                    draftQuery = ""
                                    onClearSearch()
                                }
                            },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(Icons.Rounded.Close, "Clear search", modifier = Modifier.size(16.dp))
                        }
                    }

                    val showUpdatePill = !isFocused && activeSearchQuery.isBlank() && (hasUpdate || updateInfo?.hasUpdate == true)
                    if (showUpdatePill) {
                        Surface(
                            onClick = onOpenUpdate,
                            shape = CircleShape,
                            color = OgvColors.Emerald.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, OgvColors.Emerald.copy(alpha = 0.55f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SystemUpdate,
                                    contentDescription = "Update available",
                                    tint = OgvColors.Emerald,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = updateInfo?.latestVersion?.takeIf { it.isNotBlank() }?.let { "v$it" } ?: "Update",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = OgvColors.Emerald,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    if (isFocused) {
                        FilledTonalIconButton(
                            onClick = { submitQuery(draftQuery) },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Run search",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // Pill 2: Grouped Action Pill (Mode Icon + Dev DNA + Profile Avatar)
            if (!isFocused) {
                Surface(
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    tonalElevation = 2.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (activeMode != null) {
                            Box {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable { modeMenuExpanded = true },
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxSize(),
                                    ) {
                                        Icon(
                                            imageVector = activeMode.icon,
                                            contentDescription = activeMode.label,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = modeMenuExpanded,
                                    onDismissRequest = { modeMenuExpanded = false },
                                ) {
                                    modeOptions.forEach { opt ->
                                        DropdownMenuItem(
                                            text = { Text(opt.label) },
                                            onClick = {
                                                modeMenuExpanded = false
                                                onSelectMode(opt.id)
                                            },
                                            leadingIcon = { Icon(opt.icon, contentDescription = null) },
                                            trailingIcon = if (opt.id == activeMode.id) {
                                                { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                        )
                                    }
                                }
                            }
                        }

                        // Daily 5 streak capsule
                        Surface(
                            shape = CircleShape,
                            color = OgvColors.Amber.copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, OgvColors.Amber.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onOpenDevDna),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(Icons.Rounded.LocalFireDepartment, "Dev DNA", tint = OgvColors.Amber, modifier = Modifier.size(14.dp))
                                Text("${dna.todayCount}/${dna.dailyGoal}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Profile / Preferences Trigger (with compact update dot when update exists)
                        Box(modifier = Modifier.size(34.dp)) {
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                if (isSignedIn && user?.avatarUrl != null) {
                                    AsyncImage(
                                        model = user.avatarUrl,
                                        contentDescription = "Settings",
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else if (isSignedIn && !user?.login.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            user?.login?.take(2)?.uppercase().orEmpty(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Person,
                                            contentDescription = "Settings & Account",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                            }
                            if (hasUpdate) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(1.dp)
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Inline lightweight quick-suggestion chips shown only while search field is focused (no modal popup)
        AnimatedVisibility(
            visible = isFocused,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isSpotlight && spotlightKeywords.isNotEmpty()) {
                    spotlightKeywords.forEach { kw ->
                        val selected = activeSearchQuery == kw.query
                        FilterChip(
                            selected = selected,
                            onClick = { submitQuery(if (selected) "" else kw.query) },
                            label = { Text(kw.label) },
                        )
                    }
                } else if (isVault) {
                    if (draftQuery.isNotBlank() && onSearchGitHubFallback != null) {
                        AssistChip(
                            onClick = {
                                val q = draftQuery.trim()
                                dismissFocus(restoreDraft = false)
                                onSearchGitHubFallback(q)
                            },
                            leadingIcon = { Icon(Icons.Rounded.Public, null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Search GitHub for \"${draftQuery.trim()}\"") },
                        )
                    }
                    vaultTagSuggestions.forEach { tag ->
                        val tagToken = "#$tag"
                        val selected = activeSearchQuery.equals(tagToken, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = { submitQuery(if (selected) "" else tagToken) },
                            label = { Text(tagToken) },
                        )
                    }
                    if (vaultTagSuggestions.isEmpty() && draftQuery.isBlank()) {
                        Text(
                            "Type name, note text, or #tag to filter Vault instantly",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                } else if (searchHistory.isNotEmpty()) {
                    AssistChip(
                        onClick = onClearSearchHistory,
                        leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null, modifier = Modifier.size(15.dp)) },
                        label = { Text("Clear") },
                    )
                    searchHistory.forEach { term ->
                        InputChip(
                            selected = activeSearchQuery.equals(term, ignoreCase = true),
                            onClick = { submitQuery(term) },
                            leadingIcon = { Icon(Icons.Rounded.History, null, modifier = Modifier.size(14.dp)) },
                            label = { Text(term, maxLines = 1) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove $term",
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clickable { onRemoveSearchHistory(term) },
                                )
                            },
                        )
                    }
                } else {
                    Text(
                        text = "Recent searches appear here — type a repo name, topic, or @user",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 5.dp, start = 14.dp, end = 14.dp)
                .height(2.5.dp),
        ) {
            if (isRefreshing) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                )
            }
        }
    }
}

// ─── Floating Capsule Bottom Bar (Matches reference BottomNav.tsx) ───
@Composable
fun FloatingBottomNav(
    activeTab: MainTab,
    vaultCount: Int,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val tabs = listOf(
        Triple(MainTab.DISCOVER, "Explore", Icons.Rounded.Explore),
        Triple(MainTab.ANDROID_APPS, "Apps", Icons.Rounded.Android),
        Triple(MainTab.SPOTLIGHT, "Spotlight", Icons.Rounded.AutoAwesome),
        Triple(MainTab.AI_LAB, "AI Lab", Icons.Rounded.Biotech),
        Triple(MainTab.VAULT, "Vault", Icons.Rounded.Bookmarks),
    )
    val activeIndex = tabs.indexOfFirst { it.first == activeTab }.coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .height(62.dp),
            shape = RoundedCornerShape(31.dp),
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            shadowElevation = 14.dp,
            tonalElevation = 6.dp,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                val tabWidth = maxWidth / tabs.size.toFloat()
                val indicatorX by animateDpAsState(
                    targetValue = tabWidth * activeIndex,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessHigh,
                    ),
                    label = "floating_tab_capsule",
                )

                // Sliding Liquid Pill Indicator
                Box(
                    modifier = Modifier
                        .offset(x = indicatorX)
                        .width(tabWidth)
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                                ),
                            ),
                        ),
                )

                Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    tabs.forEach { (tab, label, icon) ->
                        val selected = tab == activeTab
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(26.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectTab(tab)
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                if (tab == MainTab.VAULT && vaultCount > 0) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.offset(x = 10.dp, y = (-4).dp),
                                    ) {
                                        Text(
                                            text = if (vaultCount > 99) "99+" else "$vaultCount",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 4.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─── Shared Floating Move-to-Top Button (Consistent across Discover, Trending, AI Lab & Vault) ───
@Composable
fun ScrollToTopFab(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.85f),
        exit = fadeOut() + scaleOut(targetScale = 0.85f),
        modifier = modifier,
    ) {
        FloatingActionButton(
            onClick = onClick,
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.primary,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
            modifier = Modifier
                .navigationBarsPadding()
                .padding(end = 18.dp, bottom = 82.dp)
                .size(44.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = "Move to top",
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

// ─── Uniform Material 3 RepoCard (Matches RepoCard.tsx symmetry & visual hierarchy) ───
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RepoCard(
    repo: Repository,
    isBookmarked: Boolean,
    isWatching: Boolean = false,
    compact: Boolean = false,
    badgeLabel: String? = null,
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    onToggleBookmark: () -> Unit,
    onQuickInstallApk: ((ReleaseAsset) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val avatarUrl = remember(repo.owner.avatarUrl, repo.owner.login) {
        repo.owner.avatarUrl.ifEmpty { "https://github.com/${repo.owner.login}.png?size=80" }
    }
    val avatarRequest = remember(avatarUrl) {
        ImageRequest.Builder(context)
            .data(avatarUrl)
            .size(96, 96)
            .crossfade(false)
            .build()
    }
    val releaseAssets = repo.latestRelease?.assets.orEmpty()
    val bestMobileApk = remember(releaseAssets) {
        ApkInstaller.pickBestMobileApk(releaseAssets)
    }
    val hasAnyAndroidMeta = repo.hasApks || bestMobileApk != null || repo.topics.any {
        it.equals("apk", true) || it.equals("android", true) || it.equals("android-app", true)
    }
    val cardShape = RoundedCornerShape(if (compact) 16.dp else 20.dp)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        onClick = onClick,
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongClick()
                        },
                    )
                } else {
                    Modifier.clickable(onClick = onClick)
                },
            ),
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 14.dp else 18.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
        ) {
            // Header Row: Square-Rounded Avatar + Owner/Name | Right: Selection Badge OR APK Action & Bookmark
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = avatarRequest,
                    contentDescription = repo.owner.login,
                    modifier = Modifier
                        .size(if (compact) 34.dp else 40.dp)
                        .clip(RoundedCornerShape(if (compact) 10.dp else 12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentScale = ContentScale.Crop,
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = repo.owner.login.ifBlank { repo.fullName.substringBefore('/') },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = repo.name,
                        style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (selectionMode) {
                    Surface(
                        shape = CircleShape,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        border = BorderStroke(
                            width = 2.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier.size(26.dp),
                    ) {
                        if (isSelected) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                } else {
                    if (bestMobileApk != null && onQuickInstallApk != null) {
                        val mb = (bestMobileApk.size / (1024.0 * 1024.0)).toInt().coerceAtLeast(1)
                        FilledTonalButton(
                            onClick = { onQuickInstallApk(bestMobileApk) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(30.dp),
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("APK (${mb}M)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    } else if (releaseAssets.isEmpty() && hasAnyAndroidMeta) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(Icons.Rounded.Android, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                                Text("APK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleBookmark()
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "Save to Vault",
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Fixed-Line Description so every card in grid/list keeps crisp height alignment
            Text(
                text = repo.description?.takeIf { it.isNotBlank() } ?: "No description provided.",
                style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                minLines = if (compact) 1 else 2,
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )

            // Uniform Bottom Metadata Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.Star, null, tint = OgvColors.Amber, modifier = Modifier.size(15.dp))
                        Text(formatCompactCount(repo.stargazersCount), style = MaterialTheme.typography.labelMedium)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.CallSplit, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                        Text(formatCompactCount(repo.forksCount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!repo.language.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(languageDotColor(repo.language)),
                            )
                            Text(
                                repo.language,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (!badgeLabel.isNullOrBlank()) {
                    Surface(
                        color = OgvColors.Emerald.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            badgeLabel,
                            color = OgvColors.Emerald,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                } else if (isWatching) {
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        contentDescription = "Watching",
                        tint = OgvColors.Sky,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun MorningBriefBanner(
    dna: DevDnaSnapshot,
    onOpenSpotlight: () -> Unit,
    onOpenDevDna: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = (dna.todayCount.toFloat() / dna.dailyGoal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    Surface(
        onClick = onOpenDevDna,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = OgvColors.Amber, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (dna.dailyCompleted) "Daily 5 Complete · ${dna.streakDays}d Streak"
                        else "Daily 5 (${dna.todayCount}/${dna.dailyGoal}) · ${dna.rank.title}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                AssistChip(
                    onClick = onOpenSpotlight,
                    label = { Text(if (dna.dailyCompleted) "DNA" else "Open", style = MaterialTheme.typography.labelSmall) },
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, "Dismiss banner", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = if (dna.dailyCompleted) OgvColors.Emerald else OgvColors.Amber,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
        }
    }
}

@Composable
fun StatPillCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun DevDnaDialog(
    dna: DevDnaSnapshot,
    userHandle: String = "",
    topVaultRepos: List<String> = emptyList(),
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = OgvColors.Sky)
                Text(if (userHandle.isNotBlank()) "Dev DNA · @$userHandle" else "Your Dev DNA")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Text(dna.rank.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(dna.personaHeadline, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (dna.progressPct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            dna.rank.nextTitle?.let { "Next rank: $it (${dna.progressPct}%)" } ?: "Max Explorer Rank Reached!",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatPillCard("Streak (Best ${dna.bestStreak}d)", "${dna.streakDays}d", Modifier.weight(1f))
                    StatPillCard("Explored", "${dna.totalReviewed}", Modifier.weight(1f))
                    StatPillCard("Saved", "${dna.totalSaved}", Modifier.weight(1f))
                }
                if (dna.topLanguages.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        dna.topLanguages.forEach { lang ->
                            AssistChip(onClick = {}, label = { Text(lang) })
                        }
                    }
                }
                if (topVaultRepos.isNotEmpty()) {
                    Text(
                        "Pinned Picks: ${topVaultRepos.take(3).joinToString(" · ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { ShareHelper.shareDevDnaCardImage(context, dna, userHandle, topVaultRepos) }) {
                Icon(Icons.Rounded.Image, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share Card PNG")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun CoWatchPickerDialog(
    targetRepo: Repository,
    rooms: List<SharedVaultRoom>,
    onPickRoom: (roomId: String?, note: String, reaction: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var note by remember { mutableStateOf("") }
    var selectedReaction by remember { mutableStateOf<String?>(null) }
    val reactionChoices = listOf("🔥 Must Try", "🛠 Using", "👀 Watching", "⚡ Fast")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Co-Watch ${targetRepo.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Send ${targetRepo.fullName} into a Friend Watch Room to collaborate via synced Secret Gists.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Optional note for your friends") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    reactionChoices.forEach { tag ->
                        val sel = selectedReaction == tag
                        FilterChip(
                            selected = sel,
                            onClick = { selectedReaction = if (sel) null else tag },
                            label = { Text(tag, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                if (rooms.isEmpty()) {
                    Text(
                        "No rooms yet — tapping Create & Add starts a fresh Shared Room automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    rooms.forEach { r ->
                        val partnerCount = r.partners.size.coerceAtLeast(if (r.friendGistId != null) 1 else 0)
                        Surface(
                            onClick = { onPickRoom(r.id, note, selectedReaction) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(r.roomName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${r.myItems.size} yours · $partnerCount friend(s) linked",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                Icon(Icons.Rounded.ChevronRight, null)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (rooms.isEmpty()) {
                Button(onClick = { onPickRoom(null, note, selectedReaction) }) {
                    Text("Create Room & Add")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun AuthDialog(
    isSignedIn: Boolean,
    user: GitHubUserProfile?,
    oauthClientId: String,
    deviceSession: DeviceCodeSession?,
    authStatusMsg: String,
    onSavePat: (String) -> Unit,
    onStartDeviceFlow: (String) -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var patInput by remember { mutableStateOf("") }
    var clientIdInput by remember { mutableStateOf(oauthClientId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSignedIn) "GitHub Account" else "Sign In to GitHub") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isSignedIn) {
                    Text("Signed in as @${user?.login ?: "GitHub User"} (5,000 req/hr quota + Secret Gist Sync).")
                    Button(
                        onClick = onSignOut,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Sign Out & Wipe Keystore")
                    }
                } else {
                    Text("Store a classic PAT in Android Hardware Keystore for starring, watching repos, higher quota, and Shared Friend Watch Rooms:", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        onClick = {
                            ShareHelper.openExternalUrl(
                                context,
                                "https://github.com/settings/tokens/new?description=OneGitVault-Android&scopes=public_repo,gist",
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create GitHub Token in Browser")
                    }
                    OutlinedTextField(
                        value = patInput,
                        onValueChange = { patInput = it },
                        label = { Text("Paste GitHub Token (ghp_...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onSavePat(patInput) },
                        enabled = patInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Save Token to Encrypted Keystore")
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("Or OAuth Device Flow (OAuth App Client ID)", style = MaterialTheme.typography.labelMedium)
                    OutlinedTextField(
                        value = clientIdInput,
                        onValueChange = { clientIdInput = it },
                        label = { Text("Client ID (Ov23li...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (deviceSession != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Enter Code on GitHub:", style = MaterialTheme.typography.bodySmall)
                                Text(deviceSession.userCode, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                TextButton(onClick = {
                                    ShareHelper.copyText(context, "GitHub Code", deviceSession.userCode)
                                    ShareHelper.openExternalUrl(context, deviceSession.verificationUri)
                                }) {
                                    Text("Copy Code & Open GitHub")
                                }
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onStartDeviceFlow(clientIdInput) },
                            enabled = clientIdInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Start Device Flow Login")
                        }
                    }
                }
                if (authStatusMsg.isNotEmpty()) {
                    Text(authStatusMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
fun ZoomableImageViewerDialog(
    imageUrl: String,
    title: String = "Image Preview",
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var scale by remember(imageUrl) { mutableFloatStateOf(1f) }
    var offsetX by remember(imageUrl) { mutableFloatStateOf(0f) }
    var offsetY by remember(imageUrl) { mutableFloatStateOf(0f) }
    var loadError by remember(imageUrl) { mutableStateOf(false) }

    val fullResRequest = remember(imageUrl) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .size(2048, 2048)
            .allowHardware(false)
            .crossfade(false)
            .build()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true,
        ),
    ) {
        val view = LocalView.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { win ->
                win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                win.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
                WindowCompat.setDecorFitsSystemWindows(win, true)
            }
        }
        BackHandler { onDismiss() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(imageUrl) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = nextScale
                            if (nextScale > 1f) {
                                val maxX = (nextScale - 1f) * size.width * 0.5f
                                val maxY = (nextScale - 1f) * size.height * 0.5f
                                offsetX = (offsetX + pan.x).coerceIn(-maxX, maxX)
                                offsetY = (offsetY + pan.y).coerceIn(-maxY, maxY)
                            } else {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        }
                    }
                    .pointerInput(imageUrl) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offsetX = 0f
                                    offsetY = 0f
                                } else {
                                    scale = 2.5f
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (loadError) {
                    Text("Unable to preview image", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
                } else {
                    AsyncImage(
                        model = fullResRequest,
                        contentDescription = title,
                        onError = { loadError = true },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 68.dp)
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY,
                            ),
                        contentScale = ContentScale.Fit,
                    )
                }
            }

            // Top Viewer Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                ) {
                    Text(
                        text = title.ifBlank { "Image Preview" },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 220.dp)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalIconButton(
                        onClick = { ShareHelper.openExternalUrl(context, imageUrl) },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.65f),
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open image in browser")
                    }
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.65f),
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(Icons.Rounded.Close, "Close")
                    }
                }
            }

            // Bottom Zoom Controls
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp),
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(
                        onClick = {
                            val next = (scale - 0.5f).coerceAtLeast(1f)
                            scale = next
                            if (next == 1f) {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        },
                        enabled = scale > 1f,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            Icons.Rounded.ZoomOut,
                            "Zoom out",
                            tint = Color.White.copy(alpha = if (scale > 1f) 1f else 0.4f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    TextButton(
                        onClick = {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        },
                    ) {
                        Text("${(scale * 100).toInt()}%", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(
                        onClick = { scale = (scale + 0.5f).coerceAtMost(5f) },
                        enabled = scale < 5f,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            Icons.Rounded.ZoomIn,
                            "Zoom in",
                            tint = Color.White.copy(alpha = if (scale < 5f) 1f else 0.4f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RepoCompareDialog(
    left: Repository,
    right: Repository,
    annotations: Map<String, VaultAnnotation>,
    onOpenRepo: (Repository) -> Unit,
    onDismiss: () -> Unit,
) {
    val leftApk = remember(left.id) { ApkInstaller.pickBestMobileApk(left.latestRelease?.assets.orEmpty()) }
    val rightApk = remember(right.id) { ApkInstaller.pickBestMobileApk(right.latestRelease?.assets.orEmpty()) }
    val rows = listOf(
        Triple("Stars", formatCompactCount(left.stargazersCount), formatCompactCount(right.stargazersCount)),
        Triple("Forks", formatCompactCount(left.forksCount), formatCompactCount(right.forksCount)),
        Triple("Open Issues", formatCompactCount(left.openIssuesCount), formatCompactCount(right.openIssuesCount)),
        Triple("Language", left.language ?: "Docs", right.language ?: "Docs"),
        Triple(
            "License",
            left.license?.spdxId?.ifBlank { left.license.name } ?: "—",
            right.license?.spdxId?.ifBlank { right.license.name } ?: "—",
        ),
        Triple(
            "Latest Tag",
            left.latestRelease?.tagName?.ifBlank { "—" } ?: "—",
            right.latestRelease?.tagName?.ifBlank { "—" } ?: "—",
        ),
        Triple(
            "Mobile APK",
            leftApk?.let { "${(it.size / (1024 * 1024)).coerceAtLeast(1)} MB" } ?: if (left.hasApks) "Meta" else "None",
            rightApk?.let { "${(it.size / (1024 * 1024)).coerceAtLeast(1)} MB" } ?: if (right.hasApks) "Meta" else "None",
        ),
        Triple(
            "Watch Status",
            if (annotations[left.id.toString()]?.watchReleases == true) "Watching" else "Saved",
            if (annotations[right.id.toString()]?.watchReleases == true) "Watching" else "Saved",
        ),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compare Repositories", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(left, right).forEach { r ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onDismiss()
                                    onOpenRepo(r)
                                },
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(r.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("@${r.owner.login}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                rows.forEach { (metric, lVal, rVal) ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(metric, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(lVal, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(rVal, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
