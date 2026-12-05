package io.onegitvault.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import io.onegitvault.app.data.SecurePrefs
import coil.Coil
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import io.onegitvault.app.data.ApkInstaller
import io.onegitvault.app.data.MainTab
import io.onegitvault.app.data.ShareHelper
import io.onegitvault.app.data.VaultUtils
import io.onegitvault.app.ui.MainViewModel
import io.onegitvault.app.ui.components.*
import io.onegitvault.app.ui.screens.*
import io.onegitvault.app.ui.theme.OneGitVaultTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val canInstallUnknownAppsState = mutableStateOf(false)

    private val notifPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    companion object {
        @Volatile
        private var crashHandlerInstalled = false

        @Volatile
        private var activeVmRef: java.lang.ref.WeakReference<MainViewModel>? = null

        @Volatile
        private var previousDefaultHandler: Thread.UncaughtExceptionHandler? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        installGlobalCrashSafeguard()
        enableEdgeToEdge()
        enableHighRefreshRate()
        configureCoilImageLoader()
        canInstallUnknownAppsState.value = ApkInstaller.canInstallPackages(this)

        scheduleVaultReleaseWorker()
        requestNotificationPermissionIfNeeded()
        handleWidgetDeepLink(intent)

        setContent {
            val state by viewModel.ui.collectAsState()
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(state.toastMsg, state.streakMilestoneMsg) {
                val msg = state.streakMilestoneMsg ?: state.toastMsg
                if (!msg.isNullOrBlank()) {
                    snackbarHostState.showSnackbar(msg)
                    viewModel.consumeToast()
                }
            }

            OneGitVaultTheme(
                themeMode = state.themeMode,
                dynamicColor = state.dynamicColor,
            ) {
                OneGitVaultRoot(
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState,
                    hasInstallPermission = canInstallUnknownAppsState.value,
                    onRefreshInstallPermission = {
                        canInstallUnknownAppsState.value = ApkInstaller.canInstallPackages(this)
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableHighRefreshRate()
        canInstallUnknownAppsState.value = ApkInstaller.canInstallPackages(this)
    }

    private fun installGlobalCrashSafeguard() {
        activeVmRef = java.lang.ref.WeakReference(viewModel)
        if (crashHandlerInstalled) return
        crashHandlerInstalled = true
        val appCtx = applicationContext
        previousDefaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val summary = buildString {
                append("${throwable::class.java.simpleName}: ${throwable.message ?: "Unexpected error"}")
                append("\nThread: ${thread.name}")
                val trace = throwable.stackTrace
                    .filter { it.className.startsWith("io.onegitvault") || it.className.contains("compose") || it.className.contains("coil") }
                    .ifEmpty { throwable.stackTrace.take(5).toList() }
                    .take(6)
                trace.forEach { el ->
                    append("\n  at ${el.className}.${el.methodName}(${el.fileName}:${el.lineNumber})")
                }
            }
            SecurePrefs(appCtx).saveCrashReportSync(summary)
            val isMainThread = thread == Looper.getMainLooper().thread
            val vm = activeVmRef?.get()
            if (!isMainThread && vm != null) {
                Handler(Looper.getMainLooper()).post {
                    vm.showRuntimeWarning("Background Action Failed", summary)
                }
            } else {
                previousDefaultHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    private fun configureCoilImageLoader() {
        val appCtx = applicationContext
        val loader = ImageLoader.Builder(appCtx)
            .memoryCache {
                MemoryCache.Builder(appCtx)
                    .maxSizePercent(0.14)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(appCtx.cacheDir.resolve("image_cache"))
                    .maxSizeBytes(32L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .components {
                add(SvgDecoder.Factory())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .crossfade(false)
            .build()
        Coil.setImageLoader(loader)
    }

    private fun enableHighRefreshRate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return
            val curMode = activeDisplay.mode
            val bestMode = activeDisplay.supportedModes
                .filter { it.physicalWidth == curMode.physicalWidth && it.physicalHeight == curMode.physicalHeight }
                .maxByOrNull { it.refreshRate }
            if (bestMode != null && window.attributes.preferredDisplayModeId != bestMode.modeId) {
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = bestMode.modeId
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetDeepLink(intent)
    }

    private fun handleWidgetDeepLink(intent: Intent?) {
        if (intent == null) return
        val tab = intent.getStringExtra("targetTab")
        var repo = intent.getStringExtra("targetRepo")
        val sharedText = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        }
        val roomCode = VaultUtils.extractRoomCodeFromDeepLink(sharedText)
        if (repo.isNullOrBlank()) {
            repo = VaultUtils.extractGitHubRepoSlug(sharedText)
        }
        if (tab != null || !repo.isNullOrBlank() || !roomCode.isNullOrBlank()) {
            viewModel.handleDeepLink(tab, repo, roomCode ?: sharedText)
        }
    }

    private fun scheduleVaultReleaseWorker() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val req = PeriodicWorkRequestBuilder<VaultReleaseWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(applicationContext).enqueueUniquePeriodicWork(
            "ogv_vault_release_checker",
            ExistingPeriodicWorkPolicy.UPDATE,
            req,
        )
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OneGitVaultRoot(
    viewModel: MainViewModel,
    snackbarHostState: SnackbarHostState,
    hasInstallPermission: Boolean,
    onRefreshInstallPermission: () -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val state by viewModel.ui.collectAsState()
    val installPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        onRefreshInstallPermission()
        viewModel.onInstallPermissionSettingsReturned(context)
    }
    val bookmarkedIds = remember(state.bookmarks) { state.bookmarks.map { it.id }.toHashSet() }

    val tabs = MainTab.entries
    val tabPagerState = rememberPagerState(
        initialPage = tabs.indexOf(state.activeTab).coerceAtLeast(0),
        pageCount = { tabs.size },
    )
    val activePageTab = tabs.getOrElse(tabPagerState.currentPage) { MainTab.DISCOVER }
    val isRefreshingAny = state.detailRepo == null && when (activePageTab) {
        MainTab.DISCOVER -> if (state.discoverMode == "trending") state.trendingLoading else state.discoverLoading
        MainTab.ANDROID_APPS -> state.androidLoading
        MainTab.SPOTLIGHT -> state.spotlightLoading
        MainTab.AI_LAB -> state.aiLabLoading
        MainTab.VAULT -> false
    }
    val isAndroidAppsActive = activePageTab == MainTab.ANDROID_APPS
    val isSpotlightActive = activePageTab == MainTab.SPOTLIGHT
    val isVaultActive = activePageTab == MainTab.VAULT
    val vaultTagSuggestions = remember(state.annotations) {
        state.annotations.values
            .flatMap { it.tags }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(8)
            .map { it.key }
    }
    var programmaticTargetPage by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(tabPagerState) {
        snapshotFlow { Triple(tabPagerState.settledPage, tabPagerState.currentPage, tabPagerState.isScrollInProgress) }
            .distinctUntilChanged()
            .collect { (settled, current, scrolling) ->
                val pending = programmaticTargetPage
                if (pending != null) {
                    if (!scrolling && settled == pending && current == pending) {
                        programmaticTargetPage = null
                    }
                    return@collect
                }
                if (!scrolling && settled == current) {
                    val target = tabs.getOrNull(settled) ?: return@collect
                    if (target != viewModel.ui.value.activeTab) {
                        viewModel.selectTab(target)
                    }
                }
            }
    }

    LaunchedEffect(state.activeTab) {
        focusManager.clearFocus()
        val targetIdx = tabs.indexOf(state.activeTab).coerceAtLeast(0)
        if (tabPagerState.currentPage != targetIdx || tabPagerState.settledPage != targetIdx) {
            programmaticTargetPage = targetIdx
            try {
                if (kotlin.math.abs(tabPagerState.currentPage - targetIdx) > 1) {
                    tabPagerState.scrollToPage(targetIdx)
                } else {
                    tabPagerState.animateScrollToPage(targetIdx)
                }
            } finally {
                programmaticTargetPage = null
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                val (modeOptions, selectedModeId, onSelectMode) = when (state.activeTab) {
                    MainTab.DISCOVER -> Triple(
                        listOf(
                            TopBarModeOption("apk", "Android", "Android APKs", Icons.Rounded.Android),
                            TopBarModeOption("global", "Global", "Global Repos", Icons.Rounded.Public),
                            TopBarModeOption("trending", "Trending", "Trending Repos", Icons.Rounded.Whatshot),
                        ),
                        state.discoverMode,
                        viewModel::setDiscoverMode,
                    )
                    MainTab.ANDROID_APPS -> Triple(
                        listOf(
                            TopBarModeOption("stars", "Top APKs", "Top Verified APKs", Icons.Rounded.Star),
                            TopBarModeOption("updated", "Recent", "Recent APK Releases", Icons.Rounded.Update),
                        ),
                        if (state.androidSort == "updated") "updated" else "stars",
                        viewModel::setAndroidSort,
                    )
                    MainTab.SPOTLIGHT -> Triple(
                        listOf(
                            TopBarModeOption("today", "Today", "Today", Icons.Rounded.Today),
                            TopBarModeOption("stars", "Stars", "Most Starred", Icons.Rounded.Star),
                            TopBarModeOption("updated", "Recent", "Recently Updated", Icons.Rounded.Update),
                        ),
                        state.spotlightSort,
                        viewModel::setSpotlightSort,
                    )
                    MainTab.AI_LAB -> Triple(
                        listOf(
                            TopBarModeOption("mcp", "MCP", "MCP Connectors", Icons.Rounded.Hub),
                            TopBarModeOption("eval", "Eval", "AI Safety & Eval", Icons.Rounded.Security),
                        ),
                        state.aiLabSection,
                        viewModel::setAiLabSection,
                    )
                    MainTab.VAULT -> Triple(
                        listOf(
                            TopBarModeOption("saved", "Saved", "Saved (${state.bookmarks.size})", Icons.Rounded.Bookmarks),
                            TopBarModeOption("recent", "History", "History (${state.viewHistory.size})", Icons.Rounded.History),
                            TopBarModeOption("starred", "Starred", "Starred", Icons.Rounded.Star),
                            TopBarModeOption("watch", "Watch", "Watch & Radar", Icons.Rounded.NotificationsActive),
                            TopBarModeOption("friends", "Friends", "Friends Co-Watch", Icons.Rounded.Group),
                        ),
                        state.vaultSubTab,
                        viewModel::setVaultSubTab,
                    )
                }
                SearchTopBar(
                    activeSearchQuery = when {
                        isSpotlightActive -> state.spotlightKeyword
                        isVaultActive -> state.vaultSearchQuery
                        isAndroidAppsActive -> state.androidSearchQuery
                        else -> state.discoverSearchQuery
                    },
                    placeholderText = when {
                        isSpotlightActive -> "Search Spotlight..."
                        isVaultActive -> "Filter Vault, notes, #tags..."
                        isAndroidAppsActive -> "Search verified Android APKs..."
                        else -> "Search GitHub globally, owner/repo, or @user..."
                    },
                    isSpotlight = isSpotlightActive,
                    isVault = isVaultActive,
                    spotlightKeywords = state.meta.spotlightKeywords,
                    vaultTagSuggestions = vaultTagSuggestions,
                    searchHistory = state.searchHistory,
                    onRemoveSearchHistory = viewModel::removeSearchHistoryItem,
                    onClearSearchHistory = viewModel::clearSearchHistory,
                    modeOptions = modeOptions,
                    selectedModeId = selectedModeId,
                    onSelectMode = onSelectMode,
                    isRefreshing = isRefreshingAny,
                    isSignedIn = state.isSignedIn,
                    user = state.user,
                    dna = state.habitSnapshot,
                    hasUpdate = state.updateInfo?.hasUpdate == true,
                    updateInfo = state.updateInfo,
                    onOpenUpdate = { viewModel.setUpdateDialog(true) },
                    onLiveQueryChange = if (isVaultActive) viewModel::setVaultSearchQuery else null,
                    onSearchGitHubFallback = if (isVaultActive) {
                        { q -> viewModel.setDiscoverSearch(q, navigateToDiscover = true) }
                    } else null,
                    onSubmitSearch = { q ->
                        when {
                            isSpotlightActive -> viewModel.selectSpotlightKeyword(q)
                            isVaultActive -> viewModel.setVaultSearchQuery(q)
                            isAndroidAppsActive -> viewModel.setAndroidSearch(q)
                            else -> viewModel.setDiscoverSearch(q, navigateToDiscover = true)
                        }
                    },
                    onClearSearch = {
                        when {
                            isSpotlightActive -> viewModel.selectSpotlightKeyword("")
                            isVaultActive -> viewModel.setVaultSearchQuery("")
                            isAndroidAppsActive -> viewModel.setAndroidSearch("")
                            else -> viewModel.setDiscoverSearch("", navigateToDiscover = state.activeTab == MainTab.DISCOVER)
                        }
                    },
                    onOpenDevDna = { viewModel.setDevDnaDialog(true) },
                    onOpenSettings = { viewModel.setSettingsDialog(true) },
                )
            },
        ) { innerPadding ->
            val downloadApkGuarded: (io.onegitvault.app.data.ReleaseAsset, io.onegitvault.app.data.Repository?) -> Unit = { asset, repoOwner ->
                viewModel.downloadApkWithProgress(asset, repoOwner)
            }

            HorizontalPager(
                state = tabPagerState,
                key = { tabs[it].name },
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding()),
            ) { page ->
                when (tabs[page]) {
                    MainTab.DISCOVER -> DiscoverScreen(
                        state = state,
                        onSelectMode = viewModel::setDiscoverMode,
                        onSelectCategory = viewModel::setDiscoverCategory,
                        onSelectSort = viewModel::setDiscoverSort,
                        onSelectPeriod = viewModel::setDiscoverPeriod,
                        onSelectMinStars = viewModel::setDiscoverMinStars,
                        onSelectLanguage = viewModel::setDiscoverLanguage,
                        onSetTrendingFilter = { s, p, l -> viewModel.setTrendingFilter(s, p, l) },
                        onClearSearch = { viewModel.setDiscoverSearch("") },
                        onRefresh = { viewModel.loadDiscoverFeed(reset = true, forceRefresh = true) },
                        onRefreshTrending = { viewModel.loadTrendingFeed(forceRefresh = true) },
                        onLoadMore = { viewModel.loadDiscoverFeed(reset = false) },
                        onOpenRepo = viewModel::openRepoDetail,
                        onToggleBookmark = viewModel::toggleBookmark,
                        onQuickDownloadApk = { asset -> downloadApkGuarded(asset, null) },
                        onOpenSpotlight = { viewModel.selectTab(MainTab.SPOTLIGHT) },
                        onOpenDevDna = { viewModel.setDevDnaDialog(true) },
                        onDismissBrief = viewModel::dismissMorningBrief,
                    )

                    MainTab.ANDROID_APPS -> AndroidAppsScreen(
                        state = state,
                        onSelectCategory = viewModel::setAndroidCategory,
                        onSelectSort = viewModel::setAndroidSort,
                        onSelectLanguage = viewModel::setAndroidLanguage,
                        onToggleOnlyReadyApks = viewModel::toggleAndroidOnlyReadyApks,
                        onClearSearch = { viewModel.setAndroidSearch("") },
                        onSearchAllGitHub = { q -> viewModel.setDiscoverSearch(q, navigateToDiscover = true) },
                        onRefresh = { viewModel.loadAndroidAppsFeed(reset = true, forceRefresh = true) },
                        onLoadMore = { viewModel.loadAndroidAppsFeed(reset = false) },
                        onOpenRepo = viewModel::openRepoDetail,
                        onToggleBookmark = viewModel::toggleBookmark,
                        onQuickDownloadApk = { asset, repoOwner -> downloadApkGuarded(asset, repoOwner) },
                    )

                    MainTab.SPOTLIGHT -> SpotlightScreen(
                        state = state,
                        isActiveTab = state.activeTab == MainTab.SPOTLIGHT && state.detailRepo == null,
                        onSelectKeyword = { viewModel.selectSpotlightKeyword(it) },
                        onPageSettled = viewModel::onSpotlightPageVisible,
                        onOpenRepo = viewModel::openRepoDetail,
                        onToggleBookmark = viewModel::toggleBookmark,
                        onToggleStar = viewModel::toggleStar,
                        onCoWatch = viewModel::openCoWatchPicker,
                        onSmartShuffle = viewModel::smartShuffleSpotlight,
                        onToggleTranslateCard = viewModel::toggleSpotlightCardTranslate,
                    )

                    MainTab.AI_LAB -> AiLabScreen(
                        state = state,
                        onSetMcpSubTab = viewModel::setMcpSubTab,
                        onSetEvalSubTab = viewModel::setEvalSubTab,
                        onFilterAiLabRepos = { k, f, s, srt -> viewModel.loadAiLabRepos(kind = k, filter = f, search = s, sort = srt, reset = true) },
                        onRefreshRepos = { k -> viewModel.loadAiLabRepos(kind = k, reset = true, forceRefresh = true) },
                        onLoadMoreRepos = { k -> viewModel.loadAiLabRepos(kind = k, reset = false) },
                        onUpdateMcpBuilder = { d, st, n, t, h -> viewModel.updateMcpBuilder(d, st, n, t, h) },
                        onUpdateEvalConfig = { d, c, s, ctx, tv -> viewModel.updateEvalConfig(d, c, s, ctx, tv) },
                        onSetPreviewFilter = viewModel::setEvalVectorPreviewFilter,
                        onExportSuite = viewModel::exportSyntheticSuite,
                        onRunProbe = viewModel::runEndpointStressTest,
                        onToggleMcpStackRepo = viewModel::toggleMcpStackRepo,
                        onClearMcpStackRepos = viewModel::clearMcpStackRepos,
                        onOpenRepo = viewModel::openRepoDetail,
                        onToggleBookmark = viewModel::toggleBookmark,
                        onCoWatch = viewModel::openCoWatchPicker,
                    )

                    MainTab.VAULT -> VaultScreen(
                        state = state,
                        onSelectFolder = viewModel::selectFolderFilter,
                        onCreateFolder = viewModel::createVaultFolder,
                        onRenameFolder = viewModel::renameVaultFolder,
                        onDeleteFolder = viewModel::deleteVaultFolder,
                        onClearVaultSearch = { viewModel.setVaultSearchQuery("") },
                        onClearHistory = viewModel::clearViewHistory,
                        onRefreshInstalledApps = viewModel::refreshInstalledApps,
                        onRemoveBookmarksBatch = viewModel::removeBookmarksBatch,
                        onMoveReposToFolderBatch = viewModel::moveReposToFolderBatch,
                        onCreateFolderAndMoveRepos = viewModel::createFolderAndMoveRepos,
                        onRemoveReposFromFolderBatch = viewModel::removeReposFromFolderBatch,
                        onPushVaultToGist = viewModel::pushVaultToGist,
                        onPullVaultFromGist = viewModel::pullVaultFromGist,
                        onRefreshRadar = viewModel::refreshReleaseRadar,
                        onRefreshWatched = viewModel::loadWatchedRepos,
                        onToggleWatch = viewModel::toggleWatchReleases,
                        onOpenRepo = viewModel::openRepoDetail,
                        onToggleBookmark = viewModel::toggleBookmark,
                        onQuickDownloadApk = { asset -> downloadApkGuarded(asset, null) },
                        onOpenAuth = { viewModel.setAuthDialog(true) },
                        onSelectRoom = viewModel::selectSharedRoom,
                        onCreateRoom = { name, pin, pub -> viewModel.createSharedRoom(name, pin, pub) },
                        onJoinFriendRoom = viewModel::joinFriendSharedRoom,
                        onPairFriendCode = viewModel::pairFriendCodeToCurrentRoom,
                        onSyncActiveRoom = viewModel::syncActiveSharedRoom,
                        onDiscoverRooms = viewModel::discoverSharedRoomsFromGists,
                        onAddSlugToRoom = viewModel::addRepoSlugToActiveRoom,
                        onAddRepoToRoom = { r, rid, note, rx -> viewModel.addRepoToSharedRoom(r, rid, note, rx) },
                        onRemoveRepoFromRoom = viewModel::removeRepoFromActiveRoom,
                        onDeleteRoom = viewModel::deleteRoomLocal,
                        onToggleDesktopQueueFilter = viewModel::setDesktopQueueFilter,
                        onAddBatchToDesktopQueue = viewModel::addBatchToDesktopQueue,
                        onClearDesktopQueue = viewModel::clearDesktopQueue,
                        onPublishAwesomeList = viewModel::publishAwesomeListGist,
                        onClearPublishedAwesomeUrl = viewModel::clearPublishedAwesomeUrl,
                        onScanInstalledApps = { deep -> viewModel.scanInstalledAppsForGitHubRepos(deep) },
                        onTrackDiscoveredApps = viewModel::trackDiscoveredAppsBatch,
                        onRemovePartnerFromRoom = viewModel::removePartnerFromActiveRoom,
                        onAddBatchToRoom = { list, rid, note -> viewModel.addBatchToSharedRoom(list, rid, note) },
                        onSaveAllRoomReposToVault = viewModel::saveAllRoomReposToVault,
                    )
                }
            }
        }

        // ─── Floating Capsule Bottom Bar ───
        FloatingBottomNav(
            activeTab = state.activeTab,
            vaultCount = state.bookmarks.size,
            onSelectTab = viewModel::selectTab,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // ─── Full-Screen Native Settings Overlay ───
        if (state.showSettingsDialog) {
            SettingsScreen(
                state = state,
                onClose = { viewModel.setSettingsDialog(false) },
                onOpenAuth = { viewModel.setAuthDialog(true) },
                onSetTheme = viewModel::setThemeMode,
                onSetDynamicColor = viewModel::setDynamicColor,
                onSetCompactCards = viewModel::setCompactCards,
                onSaveInterests = viewModel::saveInterests,
                onCheckUpdates = viewModel::checkAppUpdates,
                onInstallUpdate = viewModel::installSelfUpdateApk,
                onClearCache = { viewModel.clearCacheStorage() },
                onRefreshFeeds = {
                    viewModel.loadDiscoverFeed(reset = true, forceRefresh = true)
                    viewModel.loadAndroidAppsFeed(reset = true, forceRefresh = true)
                    if (state.discoverMode == "trending") viewModel.loadTrendingFeed(forceRefresh = true)
                    viewModel.checkUserStatus(showFeedback = true)
                },
                onBuildBackupJson = viewModel::buildBackupJson,
                onBuildMarkdownExport = viewModel::buildMarkdownExport,
                onImportBackupJson = viewModel::importBackupJson,
                onPushVaultToGist = viewModel::pushVaultToGist,
                onPullVaultFromGist = viewModel::pullVaultFromGist,
            )
        }

        // ─── Full-Screen Native GitHub Token & Quota Management Overlay ───
        if (state.showAuthDialog) {
            GitHubAuthScreen(
                isSignedIn = state.isSignedIn,
                user = state.user,
                rateLimit = state.rateLimit,
                oauthClientId = state.oauthClientId,
                deviceSession = state.deviceSession,
                authStatusMsg = state.authStatusMsg,
                onSavePat = viewModel::saveManualToken,
                onStartDeviceFlow = viewModel::startOAuthDeviceFlow,
                onSignOut = viewModel::signOutGitHub,
                onRefreshQuota = { viewModel.checkUserStatus(showFeedback = true) },
                onClose = { viewModel.setAuthDialog(false) },
            )
        }
        // ─── Full-Screen Native Repo Detail, README (+ Translate) & Releases Overlay ───
        state.detailRepo?.let { detail ->
            RepoDetailScreen(
                repo = detail,
                bundle = state.detailBundle,
                loading = state.detailLoading,
                isOfflineSnapshot = state.detailIsOfflineSnapshot,
                isBookmarked = bookmarkedIds.contains(detail.id),
                isWatching = state.annotations[detail.id.toString()]?.watchReleases == true,
                annotation = state.annotations[detail.id.toString()],
                installedApps = state.installedApps,
                vaultBookmarks = state.bookmarks,
                annotations = state.annotations,
                translatedMarkdown = state.translatedReadmes[detail.fullName],
                isTranslated = state.showTranslatedReadme,
                isTranslating = state.translatingReadme,
                onDismiss = viewModel::closeRepoDetail,
                onToggleBookmark = { viewModel.toggleBookmark(detail) },
                onToggleStar = { viewModel.toggleStar(detail) },
                onToggleWatch = { viewModel.toggleWatchReleases(detail) },
                onCoWatch = { viewModel.openCoWatchPicker(detail) },
                onToggleTranslate = viewModel::toggleTranslateReadme,
                onRetryLoad = viewModel::retryRepoDetail,
                onToggleDesktopQueue = { viewModel.toggleDesktopQueue(detail) },
                onSaveAnnotation = { note, tags -> viewModel.saveRepoAnnotation(detail, note, tags) },
                onLinkInstalledApp = { pkg, ver -> viewModel.linkInstalledPackage(detail, pkg, ver) },
                onOpenRepo = viewModel::openRepoDetail,
                onDownloadApk = { asset ->
                    viewModel.downloadApkWithProgress(asset, detail)
                },
            )
        }

        // Top-level APK download progress overlay & SnackbarHost render cleanly above overlays
        val hasOverlay = state.detailRepo != null || state.showSettingsDialog || state.showAuthDialog
        state.apkDownloadState?.let { dl ->
            ApkDownloadProgressCard(
                downloadState = dl,
                onCancel = viewModel::cancelApkDownload,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (hasOverlay) 20.dp else 90.dp),
            )
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    bottom = when {
                        state.apkDownloadState != null -> if (hasOverlay) 96.dp else 166.dp
                        hasOverlay -> 20.dp
                        else -> 88.dp
                    },
                ),
        )
    }

    // ─── Sheets & Dialogs ───

    state.pendingApkInstall?.let { (_, audit) ->
        ApkSecurityAuditDialog(
            audit = audit,
            hasInstallPermission = hasInstallPermission,
            onConfirmInstall = {
                if (ApkInstaller.canInstallPackages(context)) {
                    onRefreshInstallPermission()
                    viewModel.confirmPendingApkInstall(context)
                } else {
                    runCatching {
                        installPermissionLauncher.launch(ApkInstaller.buildUnknownAppsPermissionIntent(context))
                    }.onFailure {
                        viewModel.confirmPendingApkInstall(context)
                    }
                }
            },
            onDismiss = viewModel::dismissPendingApkInstall,
        )
    }

    state.coWatchTargetRepo?.let { target ->
        CoWatchPickerDialog(
            targetRepo = target,
            rooms = state.sharedRooms,
            onPickRoom = { rid, note, rx -> viewModel.addRepoToSharedRoom(target, rid, note, rx) },
            onDismiss = viewModel::dismissCoWatchPicker,
        )
    }

    if (state.showDevDnaDialog) {
        DevDnaDialog(
            dna = state.habitSnapshot,
            userHandle = state.user?.login.orEmpty(),
            topVaultRepos = state.bookmarks.take(3).map { it.fullName },
            onDismiss = { viewModel.setDevDnaDialog(false) },
        )
    }

    val updateInfo = state.updateInfo
    if (state.showUpdateDialog && updateInfo != null && updateInfo.hasUpdate) {
        AppUpdateReadyDialog(
            updateInfo = updateInfo,
            onDownloadAndInstall = { viewModel.installSelfUpdateApk(updateInfo) },
            onOpenGitHub = {
                viewModel.setUpdateDialog(false)
                if (updateInfo.releaseUrl.isNotBlank()) {
                    ShareHelper.openExternalUrl(context, updateInfo.releaseUrl)
                }
            },
            onDismiss = { viewModel.setUpdateDialog(false) },
        )
    }

    val warningBody = state.runtimeWarningBody
    if (warningBody != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissRuntimeWarning,
            icon = { Icon(Icons.Rounded.WarningAmber, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(state.runtimeWarningTitle ?: "Unexpected Error") },
            text = {
                Text(
                    text = warningBody,
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissRuntimeWarning) {
                    Text("Dismiss")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    ShareHelper.copyText(context, "OneGitVault Error", warningBody, "Error details copied")
                    viewModel.dismissRuntimeWarning()
                }) {
                    Text("Copy Details")
                }
            },
        )
    }
}
