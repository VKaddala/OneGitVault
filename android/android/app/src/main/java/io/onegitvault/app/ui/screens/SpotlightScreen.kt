package io.onegitvault.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.onegitvault.app.data.ReadmeSummary
import io.onegitvault.app.data.Repository
import io.onegitvault.app.data.ShareHelper
import io.onegitvault.app.ui.MainUiState
import io.onegitvault.app.ui.components.ZoomableImageViewerDialog
import io.onegitvault.app.ui.theme.OgvColors
import io.onegitvault.app.ui.theme.formatCompactCount
import io.onegitvault.app.ui.theme.languageDotColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpotlightScreen(
    state: MainUiState,
    isActiveTab: Boolean,
    onSelectKeyword: (String) -> Unit,
    onPageSettled: (Int) -> Unit,
    onOpenRepo: (Repository) -> Unit,
    onToggleBookmark: (Repository) -> Unit,
    onToggleStar: (Repository) -> Unit,
    onCoWatch: (Repository) -> Unit,
    onSmartShuffle: () -> Unit = {},
    onToggleTranslateCard: (Repository) -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val repos = state.spotlightRepos
    val bookmarkedIds = remember(state.bookmarks) { state.bookmarks.map { it.id }.toHashSet() }

    val pagerState = rememberPagerState(pageCount = { repos.size.coerceAtLeast(1) })
    val scope = rememberCoroutineScope()
    var zoomImageUrl by remember { mutableStateOf<String?>(null) }
    var actionsExpanded by remember { mutableStateOf(false) }
    var lastSettledPage by remember(repos.firstOrNull()?.id) { mutableStateOf(-1) }

    // Fire ONLY when tab is visible and paging settles -> 120fps swipes with zero mid-drag stutters
    LaunchedEffect(isActiveTab, pagerState, repos.size) {
        if (!isActiveTab) return@LaunchedEffect
        snapshotFlow { pagerState.settledPage }
            .collect { settled ->
                actionsExpanded = false
                if (settled != lastSettledPage) {
                    lastSettledPage = settled
                    if (repos.isNotEmpty() && settled in repos.indices) {
                        onPageSettled(settled)
                    }
                }
            }
    }

    // Auto-close vertical bar immediately the moment the user begins scrolling/swiping
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling && actionsExpanded) {
                    actionsExpanded = false
                }
            }
    }

    // Reset to first card only when a fresh Spotlight query/sort feed replaces the first repo
    LaunchedEffect(state.spotlightKeyword, state.spotlightSort, repos.firstOrNull()?.id) {
        if (repos.isNotEmpty() && pagerState.currentPage != 0) {
            pagerState.scrollToPage(0)
        }
    }

    val activeRepo = repos.getOrNull(pagerState.currentPage)
    val activeIsBookmarked = activeRepo != null && bookmarkedIds.contains(activeRepo.id)

    Box(modifier = Modifier.fillMaxSize()) {
        // ─── Butter-Smooth Full-Height VerticalPager below Unified Global SearchTopBar ───
        if (state.spotlightLoading && repos.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (repos.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("No repositories matched in Spotlight.", style = MaterialTheme.typography.titleSmall)
                    FilledTonalButton(onClick = { onSelectKeyword("") }) {
                        Text("Reset Spotlight")
                    }
                }
            }
        } else {
            VerticalPager(
                state = pagerState,
                key = { idx -> repos.getOrNull(idx)?.id ?: -idx },
                beyondViewportPageCount = 1,
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapPositionalThreshold = 0.28f,
                ),
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val repo = repos.getOrNull(page) ?: return@VerticalPager
                val isRepoBookmarked = bookmarkedIds.contains(repo.id)
                val isCardTranslated = state.spotlightTranslatedIds.contains(repo.id)
                val isCardTranslating = state.translatingSpotlightId == repo.id
                val effectiveSummary = if (isCardTranslated) {
                    state.translatedSpotlightSummaries[repo.id] ?: state.readmeSummaries[repo.fullName]
                } else {
                    state.readmeSummaries[repo.fullName]
                }
                SpotlightReelCard(
                    repo = repo,
                    summary = effectiveSummary,
                    isTranslated = isCardTranslated,
                    isTranslating = isCardTranslating,
                    onToggleTranslate = { onToggleTranslateCard(repo) },
                    onOpenRepo = { onOpenRepo(repo) },
                    onDoubleTapAddVault = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (!isRepoBookmarked) onToggleBookmark(repo)
                    },
                    onZoomImage = { zoomImageUrl = it },
                )
            }
        }

        // ─── Dismiss Dock When Clicking Outside or Pressing Back ───
        LaunchedEffect(isActiveTab) {
            if (!isActiveTab && actionsExpanded) {
                actionsExpanded = false
            }
        }
        BackHandler(enabled = isActiveTab && actionsExpanded) {
            actionsExpanded = false
        }
        if (actionsExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        actionsExpanded = false
                    },
            )
        }

        // ─── Visually Aligned Modern Quick-Actions Dock & Toggle Button (Fixed Center Axis) ───
        if (activeRepo != null && !state.spotlightLoading) {
            val toggleRotation by animateFloatAsState(
                targetValue = if (actionsExpanded) 180f else 0f,
                label = "spotlight_dock_toggle_rotation",
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 10.dp, bottom = 78.dp)
                    .width(66.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedVisibility(
                    visible = actionsExpanded,
                    enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(31.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        shadowElevation = 10.dp,
                        tonalElevation = 6.dp,
                        modifier = Modifier.width(66.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 440.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 5.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (pagerState.currentPage > 0) {
                                QuickDockButton(
                                    icon = Icons.Rounded.VerticalAlignTop,
                                    label = "Top",
                                    tintPrimary = true,
                                    onClick = {
                                        actionsExpanded = false
                                        scope.launch { pagerState.animateScrollToPage(0) }
                                    },
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                )
                            }
                            QuickDockButton(
                                icon = Icons.Rounded.Casino,
                                label = "Shuffle",
                                tintPrimary = true,
                                onClick = {
                                    actionsExpanded = false
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSmartShuffle()
                                },
                            )
                            QuickDockButton(
                                icon = Icons.Rounded.StarOutline,
                                label = formatCompactCount(activeRepo.stargazersCount),
                                onClick = {
                                    actionsExpanded = false
                                    onToggleStar(activeRepo)
                                },
                            )
                            QuickDockButton(
                                icon = if (activeIsBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                label = "Vault",
                                tintPrimary = activeIsBookmarked,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleBookmark(activeRepo)
                                },
                            )
                            QuickDockButton(
                                icon = Icons.Rounded.GroupAdd,
                                label = "Co-Watch",
                                onClick = {
                                    actionsExpanded = false
                                    onCoWatch(activeRepo)
                                },
                            )
                            QuickDockButton(
                                icon = Icons.AutoMirrored.Rounded.MenuBook,
                                label = "Readme",
                                onClick = {
                                    actionsExpanded = false
                                    onOpenRepo(activeRepo)
                                },
                            )
                            QuickDockButton(
                                icon = Icons.Rounded.Image,
                                label = "Card",
                                onClick = {
                                    actionsExpanded = false
                                    ShareHelper.shareRepoCardImage(
                                        context = context,
                                        repo = activeRepo,
                                        summary = state.readmeSummaries[activeRepo.fullName],
                                    )
                                },
                            )
                            QuickDockButton(
                                icon = Icons.Rounded.Share,
                                label = "Share",
                                onClick = {
                                    actionsExpanded = false
                                    ShareHelper.shareText(context, activeRepo.fullName, "${activeRepo.fullName} — ${activeRepo.htmlUrl}")
                                },
                            )
                            QuickDockButton(
                                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                label = "GitHub",
                                onClick = {
                                    actionsExpanded = false
                                    ShareHelper.openExternalUrl(context, activeRepo.htmlUrl)
                                },
                            )
                        }
                    }
                }

                // Cohesive Circular Toggle FAB aligned cleanly on the exact vertical axis below the dock
                Surface(
                    shape = CircleShape,
                    color = if (actionsExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (actionsExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    ),
                    shadowElevation = 8.dp,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            actionsExpanded = !actionsExpanded
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Quick Actions",
                            tint = if (actionsExpanded) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(24.dp)
                                .graphicsLayer { rotationZ = toggleRotation },
                        )
                    }
                }
            }
        }
    }

    if (zoomImageUrl != null) {
        ZoomableImageViewerDialog(
            imageUrl = zoomImageUrl.orEmpty(),
            title = activeRepo?.name ?: "Preview",
            onDismiss = { zoomImageUrl = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpotlightReelCard(
    repo: Repository,
    summary: ReadmeSummary?,
    isTranslated: Boolean,
    isTranslating: Boolean,
    onToggleTranslate: () -> Unit,
    onOpenRepo: () -> Unit,
    onDoubleTapAddVault: () -> Unit,
    onZoomImage: (String) -> Unit,
) {
    val context = LocalContext.current
    val langColor = remember(repo.language) { languageDotColor(repo.language) }
    var heroFailed by remember(summary?.heroMediaUrl) { mutableStateOf(false) }
    var showVaultBurst by remember { mutableStateOf(false) }

    LaunchedEffect(showVaultBurst) {
        if (showVaultBurst) {
            delay(650)
            showVaultBurst = false
        }
    }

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
    val heroUrl = summary?.heroMediaUrl
    val heroRequest = remember(heroUrl) {
        if (heroUrl.isNullOrBlank()) null
        else ImageRequest.Builder(context)
            .data(heroUrl)
            .size(720, 360)
            .allowHardware(false)
            .crossfade(false)
            .build()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 74.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                    onDoubleClick = {
                        onDoubleTapAddVault()
                        showVaultBurst = true
                    },
                ),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Accent Stripe
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    langColor,
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary,
                                ),
                            ),
                        ),
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Section 1: Owner + Repo Title + Pills
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenRepo),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AsyncImage(
                                model = avatarRequest,
                                contentDescription = repo.owner.login,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                            Text(
                                text = "@${repo.owner.login.ifBlank { repo.fullName.substringBefore('/') }}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Surface(
                                onClick = onToggleTranslate,
                                enabled = !isTranslating,
                                shape = CircleShape,
                                color = if (isTranslated) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isTranslated) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier.size(30.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isTranslating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 1.8.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Translate,
                                            contentDescription = if (isTranslated) "Show original card" else "Translate card",
                                            tint = if (isTranslated) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Details ›",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        Text(
                            text = repo.name,
                            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 23.sp, fontWeight = FontWeight.Black),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!repo.language.isNullOrBlank()) {
                                Surface(
                                    color = langColor.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, langColor.copy(alpha = 0.35f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(langColor))
                                        Text(repo.language, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Surface(
                                color = OgvColors.Amber.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, OgvColors.Amber.copy(alpha = 0.3f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Rounded.Star, null, tint = OgvColors.Amber, modifier = Modifier.size(14.dp))
                                    Text("${formatCompactCount(repo.stargazersCount)} stars", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Section 2: Hero Media (Size-bounded async decode -> zero frame drop!)
                    if (heroRequest != null && !heroFailed && !heroUrl.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 150.dp)
                                .clickable { onZoomImage(heroUrl) },
                        ) {
                            AsyncImage(
                                model = heroRequest,
                                contentDescription = "${repo.name} preview",
                                onError = { heroFailed = true },
                                modifier = Modifier.fillMaxWidth().padding(6.dp),
                                contentScale = ContentScale.Fit,
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Section 3: WHAT IT IS & SOLVES
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Lightbulb, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text(
                                "WHAT IT IS & SOLVES",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = summary?.headline ?: repo.description ?: "Open-source project built for developers on GitHub.",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // Section 4: KEY HIGHLIGHTS
                    val highlights = summary?.highlights.orEmpty()
                    if (highlights.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.RocketLaunch, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                Text(
                                    "KEY HIGHLIGHTS",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                            highlights.take(3).forEachIndexed { idx, hl ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(
                                        Icons.Rounded.AutoAwesome,
                                        null,
                                        tint = if (idx % 2 == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(14.dp).padding(top = 2.dp),
                                    )
                                    Text(hl, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showVaultBurst,
                enter = scaleIn() + fadeIn(),
                exit = scaleOut() + fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Icon(
                    Icons.Rounded.BookmarkAdded,
                    contentDescription = "Saved to Vault",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(84.dp),
                )
            }
        }
    }
}

@Composable
private fun QuickDockButton(
    icon: ImageVector,
    label: String,
    tintPrimary: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (tintPrimary) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
        modifier = Modifier
            .width(56.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (tintPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                fontWeight = if (tintPrimary) FontWeight.Bold else FontWeight.Medium,
                color = if (tintPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
